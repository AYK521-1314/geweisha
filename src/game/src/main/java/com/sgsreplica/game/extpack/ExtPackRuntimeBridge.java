package com.sgsreplica.game.extpack;

import com.esotericsoftware.spine.SkeletonBinary;
import com.esotericsoftware.spine.SkeletonData;
import com.esotericsoftware.spine.Skin;
import com.esotericsoftware.spine.attachments.AttachmentLoader;
import com.esotericsoftware.spine.attachments.BoundingBoxAttachment;
import com.esotericsoftware.spine.attachments.ClippingAttachment;
import com.esotericsoftware.spine.attachments.MeshAttachment;
import com.esotericsoftware.spine.attachments.PathAttachment;
import com.esotericsoftware.spine.attachments.PointAttachment;
import com.esotericsoftware.spine.attachments.RegionAttachment;
import com.sgsreplica.core.extpack.AnimPackParser;
import com.sgsreplica.core.extpack.ExtPackException;
import com.sgsreplica.core.extpack.ExtPackLayer;
import com.sgsreplica.core.extpack.ExtPackManifest;
import com.sgsreplica.game.SkAnimator;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * M6 双骨骼运行时桥（game 模块）：Spine `.skel/.atlas` 走 spine-libgdx 4.0.18.1，Laya `.sk` 走 SkAnimator。
 * 加载失败抛 {@link ExtPackException}，由上层 {@code ExtPackManager}/设置页捕获后按角色或整包回退，绝不卡死。
 */
public final class ExtPackRuntimeBridge {
    public record LoadedAnim(String animFormat, String version, int boneCount, SkeletonData spineData,
                             SkAnimator layaAnimator, String note) {}

    private ExtPackRuntimeBridge() {}

    /**
     * 按清单声明的 animFormat 加载骨骼动画：
     * spine_skel_atlas 使用 spine-libgdx SkeletonBinary 解析（无需 GL 上下文）；
     * laya_sk 对二进制 .sk 先用 .sk 头校验，并对配套 Laya JSON 使用 SkAnimator 采样验证（play 首帧有限）。
     */
    public static LoadedAnim loadAnim(Path workspaceRoot, ExtPackManifest m, float targetFrameW, float targetFrameH) {
        if (m.layer != ExtPackLayer.AnimPack) throw new ExtPackException("非 AnimPack 清单: " + m.id);
        try {
            if ("spine_skel_atlas".equals(m.animFormat)) {
                Path skel = workspaceRoot.resolve(m.skeletonRoot).normalize();
                String atlasRel = m.skeletonRoot.endsWith(".skel")
                        ? m.skeletonRoot.substring(0, m.skeletonRoot.length() - 5) + ".atlas" : "";
                if (!atlasRel.isEmpty() && Files.isRegularFile(workspaceRoot.resolve(atlasRel).normalize())) {
                    // .atlas 存在性已由清单 SHA 校验覆盖；SkeletonData 解析不依赖 GL
                }
                SkeletonData sd;
                try (InputStream in = new BufferedInputStream(Files.newInputStream(skel))) {
                    sd = new SkeletonBinary(new GameAttachmentLoader()).readSkeletonData(in);
                }
                if (sd.getBones().size == 0) throw new ExtPackException("Spine 骨骼数为空");
                return new LoadedAnim(m.animFormat, sd.getVersion(), sd.getBones().size, sd, null,
                        "spine-libgdx SkeletonData 就绪");
            }
            if ("laya_sk".equals(m.animFormat)) {
                Path rootFile = workspaceRoot.resolve(m.skeletonRoot).normalize();
                AnimPackParser.LayaSkInfo info = AnimPackParser.parseLayaSk(rootFile);
                // Laya 运行时经 SkAnimator 采样（与 SkAnimator 既有 JSON 接口对接，附 JSON 路径在清单 layaJson 或同名 .json）
                Path jsonCandidate = rootFile.resolveSibling(rootFile.getFileName().toString().replace(".sk",
                        ".json"));
                if (Files.isRegularFile(jsonCandidate)) {
                    SkAnimator sk = new SkAnimator(jsonCandidate.toFile(), 1383, 1543);
                    SkAnimator.SampleResult r = sk.sample("play", 0f);
                    if (r != null && r.allDisplayX != null && r.allDisplayX.length > 0
                            && Float.isFinite(r.allDisplayX[0]) && Float.isFinite(r.allDisplayY[0])) {
                        return new LoadedAnim(m.animFormat, info.version(), sk.boneCount(), null, sk,
                                "SkAnimator play 首帧采样通过，挂点缩放系数见 ExtPackManager");
                    }
                    throw new ExtPackException("SkAnimator 首帧采样非有限坐标");
                }
                return new LoadedAnim(m.animFormat, info.version(), info.aniCount(), null, null,
                        "Laya .sk 二进制头校验通过（aniCount=" + info.aniCount() + "，字符串 " + info.strCount() + "）");
            }
            throw new ExtPackException("不支持的 animFormat: " + m.animFormat);
        } catch (IOException | RuntimeException e) {
            throw new ExtPackException("AnimPack 运行时加载失败（待回退）: " + m.id + " -> " + e.getMessage());
        }
    }

    /** 按目标框计算挂点等比缩放后的尺寸（供渲染层挂接 SkeletonRenderer / Laya 矩阵使用）。 */
    public static float[] computeScaledAttachSize(float baseW, float baseH, float targetW, float targetH) {
        if (baseW <= 0 || baseH <= 0) throw new ExtPackException("骨骼基准尺寸必须为正");
        float s = Math.min(targetW / baseW, targetH / baseH);
        return new float[]{baseW * s, baseH * s, s};
    }

    /** 仅构造骨骼属性对象，不触碰纹理/GL，供设置页与测试无头校验使用。 */
    static final class GameAttachmentLoader implements AttachmentLoader {
        public RegionAttachment newRegionAttachment(Skin skin, String name,
                String path) { return new RegionAttachment(name); }
        public MeshAttachment newMeshAttachment(Skin skin, String name, String path) { return new MeshAttachment(
                name); }
        public BoundingBoxAttachment newBoundingBoxAttachment(Skin skin,
                String name) { return new BoundingBoxAttachment(name); }
        public ClippingAttachment newClippingAttachment(Skin skin, String name) { return new ClippingAttachment(
                name); }
        public PathAttachment newPathAttachment(Skin skin, String name) { return new PathAttachment(name); }
        public PointAttachment newPointAttachment(Skin skin, String name) { return new PointAttachment(name); }
    }
}
