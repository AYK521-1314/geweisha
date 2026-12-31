package com.sgsreplica.game;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * LayaAir .sk (LAYAANIMATION:1.6.0) B2 采样器：纯 Java/JSON 计算，不依赖 OpenGL。
 * 公式与网页运行库 laya.ani 对齐：Transform.getMatrix、Matrix.mul、_calculateKeyFrame/getOriginalData、
 * 附件控制第 0 列 -2 沿用上一附件、alpha 第 1 列。
 */
public final class SkAnimator {
    private static final float RAD = (float) (Math.PI / 180.0);

    /** 2D 仿射矩阵（与 Laya transformPoint 一致）：x'=a*x+c*y+tx, y'=b*x+d*y+ty。 */
    public static final class Affine {
        public float a = 1, b, c, d = 1, tx, ty;

        public Affine() {
        }

        public Affine(float a, float b, float c, float d, float tx, float ty) {
            this.a = a; this.b = b; this.c = c; this.d = d; this.tx = tx; this.ty = ty;
        }

        public Affine copy() {
            return new Affine(a, b, c, d, tx, ty);
        }

        public float x(float x, float y) { return a * x + c * y + tx; }
        public float y(float x, float y) { return b * x + d * y + ty; }

        /** 对应运行库 Matrix.mul(local, parent, out) 的结果 = parent * local。 */
        public static Affine mul(Affine parent, Affine local) {
            return new Affine(
                    parent.a * local.a + parent.c * local.b,
                    parent.b * local.a + parent.d * local.b,
                    parent.a * local.c + parent.c * local.d,
                    parent.b * local.c + parent.d * local.d,
                    parent.a * local.tx + parent.c * local.ty + parent.tx,
                    parent.b * local.tx + parent.d * local.ty + parent.ty);
        }

        public boolean isFinite() {
            return Float.isFinite(a) && Float.isFinite(b) && Float.isFinite(c)
                    && Float.isFinite(d) && Float.isFinite(tx) && Float.isFinite(ty);
        }
    }

    public static final class SubTexture {
        public int index;
        public String name;
        public String textureFile;
        public float x, y, w, h;       // rect：图集像素裁剪矩形（左上原点）
        public float fx, fy, fw, fh;   // frame：原始画框与偏移
    }

    public static final class DisplayDef {
        public String name;
        public String attachmentName;
        public float scX, skX, skY, scY, x, y; // 磁盘顺序 scX, skX, skY, scY, x, y
        public float width, height;
        public int type;
        public int subTextureIndex;
        public float[] uvs = new float[0];     // type=0 的 8 个 UV（按 q0..q3 配对）
        public Affine localMatrix;
        public float[] fallbackUV;             // 非四边形 UV 时按子图 rect 构造的 Laya UV 序

        public Affine local() {
            if (localMatrix == null) {
                localMatrix = transformMatrix(scX, skX, scY, x, y, 0, 0);
            }
            return localMatrix;
        }
    }

    public static final class SkinSlot {
        public String name;
        public final List<DisplayDef> displays = new ArrayList<>();
        public final Map<String, Integer> byAttachmentName = new HashMap<>();

        public int findByAttachmentName(String name) {
            Integer v = byAttachmentName.get(name);
            return v == null ? -1 : v;
        }
    }

    public static final class BoneDef {
        public int index;
        public String name;
        public int parent;
        public float length;
        public float scX, skX, skY, scY, x, y, skewX, skewY;

        public Affine localWithDelta(float[] k) {
            return transformMatrix(scX * k[0], skX + k[1], scY * k[3], x + k[4], y + k[5],
                    skewX + k[6], skewY + k[7]);
        }
    }

    public static final class SlotDef {
        public int index;
        public String name;
        public String bone;
        public int boneIndex;
        public String attachmentName;
        public int displayIndex;
        public int blendType;
        public float alpha;
        public int initialDisplayIndex; // 已按运行库 showSkinByIndex 规则解析
    }

    private static final class KeyFrame {
        float timeMs, durationMs;
        float[] data;
        float[] interData; // lerpType==2 展开后的控制字数组；其他类型为 null
    }

    private static final class TrackNode {
        String name;
        String trackType;
        int lerpType;
        int width;
        int[] interpIds;
        KeyFrame[] keyframes;
    }

    private static final class AnimationDef {
        String name;
        float durationMs;
        final List<TrackNode> boneNodes = new ArrayList<>();
        final Map<String, List<TrackNode>> slotNodesByName = new HashMap<>();
    }

    public static final class SampleResult {
        public String animationName;
        public float timeMs;
        /** 每个 SlotDef 当前生效的 skin display 下标，-1 表示隐藏。 */
        public int[] activeDisplay;
        public float[] slotAlpha;
        /** 全部 Display（skin slots 顺序展开，共 120 个）在 libGDX 世界坐标系下的原点位置。 */
        public float[] allDisplayX;
        public float[] allDisplayY;
        public Affine[] allDisplayWorld;
        public Affine[] boneWorld;
    }

    private final List<BoneDef> bones = new ArrayList<>();
    private final List<SlotDef> slots = new ArrayList<>();
    private final Map<String, SlotDef> slotByName = new HashMap<>();
    private final List<SubTexture> subTextures = new ArrayList<>();
    private final Map<String, SkinSlot> skinSlots = new HashMap<>();
    private final List<DisplayDef> flatDisplays = new ArrayList<>();
    private final List<String> displayLabels = new ArrayList<>();
    private final List<AnimationDef> animations = new ArrayList<>();
    private final Map<String, AnimationDef> animByName = new HashMap<>();
    private final List<String> attachmentNames = new ArrayList<>();
    private Affine rootParentMatrix = new Affine();
    private final int texWidth, texHeight;

    /** 运行过程中实际遇到但本实现未识别的补间编号（正常应为空，绝不静默忽略）。 */
    public final Set<Integer> unsupportedTweens = new LinkedHashSet<>();
    public long unsupportedCalls;
    public int subTextureSkipCount;

    public SkAnimator(File jsonFile, int texWidth, int texHeight) {
        this.texWidth = texWidth;
        this.texHeight = texHeight;
        JsonValue root = new JsonReader().parse(new com.badlogic.gdx.files.FileHandle(jsonFile));
        if (root == null) throw new IllegalStateException("sk_b1.json 解析失败: " + jsonFile);

        JsonValue hdr = root.get("header");
        if (hdr != null && hdr.getInt("yReverse", 0) == 1) {
            rootParentMatrix = new Affine(1, 0, 0, -1, 0, 0);
        }

        for (JsonValue b : root.get("bones")) {
            BoneDef bd = new BoneDef();
            bd.index = b.getInt("index");
            bd.name = b.getString("name");
            bd.parent = b.getInt("parent", -1);
            bd.length = b.getFloat("length", 0);
            JsonValue t = b.get("transform");
            bd.scX = t.getFloat("scaleX"); bd.skX = t.getFloat("skX"); bd.skY = t.getFloat("skY");
            bd.scY = t.getFloat("scaleY"); bd.x = t.getFloat("x"); bd.y = t.getFloat("y");
            bd.skewX = t.getFloat("skewX"); bd.skewY = t.getFloat("skewY");
            bones.add(bd);
        }

        for (JsonValue a : root.get("attachmentNames")) attachmentNames.add(a.asString());

        JsonValue skins = root.get("skins");
        if (skins == null || skins.size == 0) throw new IllegalStateException("skins 为空");
        JsonValue skin0 = skins.get(0);
        for (JsonValue st : skin0.get("subTextures")) {
            SubTexture s = new SubTexture();
            s.index = st.getInt("index");
            s.name = st.getString("name");
            s.textureFile = st.getString("textureFile");
            JsonValue r = st.get("rect");
            if (r == null) throw new IllegalStateException("subTextures 缺少 rect 字段");
            s.x = r.getFloat("x"); s.y = r.getFloat("y"); s.w = r.getFloat("w"); s.h = r.getFloat("h");
            JsonValue f = st.get("frame");
            if (f != null) {
                s.fx = f.getFloat("x"); s.fy = f.getFloat("y");
                s.fw = f.getFloat("w"); s.fh = f.getFloat("h");
            } else {
                s.fw = s.w; s.fh = s.h;
            }
            while (subTextures.size() <= s.index) subTextures.add(null);
            subTextures.set(s.index, s);
        }

        for (JsonValue ss : skin0.get("slots")) {
            SkinSlot skinSlot = new SkinSlot();
            skinSlot.name = ss.getString("name");
            for (JsonValue dv : ss.get("displays")) {
                DisplayDef d = new DisplayDef();
                d.name = dv.getString("name");
                d.attachmentName = dv.getString("attachmentName");
                JsonValue tr = dv.get("transform");
                d.scX = tr.getFloat(0); d.skX = tr.getFloat(1); d.skY = tr.getFloat(2);
                d.scY = tr.getFloat(3); d.x = tr.getFloat(4); d.y = tr.getFloat(5);
                d.width = dv.getFloat("width"); d.height = dv.getFloat("height");
                d.type = dv.getInt("type"); d.subTextureIndex = dv.getInt("subTextureIndex");
                JsonValue uv = dv.get("uvs");
                if (uv != null && uv.size > 0) {
                    d.uvs = new float[uv.size];
                    for (int i = 0; i < uv.size; i++) d.uvs[i] = uv.getFloat(i);
                }
                SubTexture st = subTextureFor(d);
                d.fallbackUV = fallbackUVs(st);
                skinSlot.displays.add(d);
                // Laya getDisplayByName 取第一个 attachmentName 相等的 display
                skinSlot.byAttachmentName.putIfAbsent(d.attachmentName, skinSlot.displays.size() - 1);
                flatDisplays.add(d);
                displayLabels.add(skinSlot.name + "/" + d.name);
            }
            skinSlots.put(skinSlot.name, skinSlot);
        }

        for (JsonValue sv : root.get("slots")) {
            SlotDef s = new SlotDef();
            s.index = sv.getInt("index");
            s.name = sv.getString("name");
            s.bone = sv.getString("bone");
            s.boneIndex = sv.getInt("boneIndex");
            s.attachmentName = sv.getString("attachmentName");
            s.displayIndex = sv.getInt("displayIndex");
            s.blendType = sv.getInt("blendType", 0);
            s.alpha = sv.getFloat("alpha", 1f);
            slots.add(s);
            slotByName.put(s.name, s);

            SkinSlot sks = skinSlots.get(s.name);
            int init = -1;
            // Laya: attachmentName != "undefined" && != "null" 时按名字找，否则按 displayIndex
            if (s.attachmentName != null && !"undefined".equals(s.attachmentName) && !"null".equals(s.attachmentName)) {
                init = sks != null ? sks.findByAttachmentName(s.attachmentName) : -1;
            } else if (sks != null && s.displayIndex >= 0 && s.displayIndex < sks.displays.size()) {
                init = s.displayIndex;
            }
            s.initialDisplayIndex = init;
        }

        for (JsonValue av : root.get("animations")) {
            AnimationDef ad = new AnimationDef();
            ad.name = av.getString("name");
            ad.durationMs = av.getFloat("durationMs");
            for (JsonValue nv : av.get("nodes")) {
                TrackNode tn = new TrackNode();
                tn.name = nv.getString("name");
                tn.trackType = nv.getString("trackType");
                tn.lerpType = nv.getInt("lerpType");
                tn.width = nv.getInt("keyframeWidth");
                JsonValue ids = nv.get("interpolationIds");
                tn.interpIds = new int[ids != null ? ids.size : 0];
                for (int i = 0; i < tn.interpIds.length; i++) tn.interpIds[i] = ids.getInt(i);
                JsonValue kfs = nv.get("keyframes");
                tn.keyframes = new KeyFrame[kfs.size];
                for (int k = 0; k < kfs.size; k++) {
                    JsonValue kv = kfs.get(k);
                    KeyFrame kf = new KeyFrame();
                    kf.timeMs = kv.getFloat("timeMs");
                    kf.durationMs = kv.getFloat("durationMs");
                    kf.data = new float[tn.width];
                    if (tn.width == 8 && kv.get("transform") != null) {
                        JsonValue tr = kv.get("transform");
                        kf.data[0] = tr.getFloat("scaleX");
                        kf.data[1] = tr.getFloat("skX");
                        kf.data[2] = tr.getFloat("skY");
                        kf.data[3] = tr.getFloat("scaleY");
                        kf.data[4] = tr.getFloat("x");
                        kf.data[5] = tr.getFloat("y");
                        kf.data[6] = tr.getFloat("skewX");
                        kf.data[7] = tr.getFloat("skewY");
                    } else {
                        kf.data[0] = kv.getFloat("attachmentIndexControl", 0f);
                        kf.data[1] = kv.getFloat("alpha", 1f);
                    }
                    if (tn.lerpType == 2) {
                        String tt = kv.getString("tweenType", "custom");
                        if ("Linear".equals(tt)) {
                            kf.interData = new float[tn.width]; // 全 0
                        } else if ("NoInterpolation".equals(tt)) {
                            kf.interData = new float[tn.width];
                            java.util.Arrays.fill(kf.interData, 5f);
                        } else {
                            JsonValue idv = kv.get("interData");
                            kf.interData = new float[idv != null ? idv.size : 0];
                            for (int q = 0; q < kf.interData.length; q++) kf.interData[q] = idv.getFloat(q);
                        }
                    }
                    tn.keyframes[k] = kf;
                }
                if ("bone".equals(tn.trackType)) ad.boneNodes.add(tn);
                else if ("slot".equals(tn.trackType)) {
                    ad.slotNodesByName.computeIfAbsent(tn.name, k -> new ArrayList<>()).add(tn);
                }
            }
            animations.add(ad);
            animByName.put(ad.name, ad);
        }
    }

    private SubTexture subTextureFor(DisplayDef d) {
        if (d.subTextureIndex >= 0 && d.subTextureIndex < subTextures.size() && subTextures.get(d.subTextureIndex) != null) {
            SubTexture st = subTextures.get(d.subTextureIndex);
            if (st.name.equals(d.attachmentName) || st.name.equals(d.name)) return st;
        }
        for (SubTexture st : subTextures) {
            if (st != null && (st.name.equals(d.attachmentName) || st.name.equals(d.name))) return st;
        }
        return null;
    }

    private float[] fallbackUVs(SubTexture st) {
        if (st == null || texWidth <= 0 || texHeight <= 0) return null;
        float u0 = st.x / texWidth, u1 = (st.x + st.w) / texWidth;
        float vTop = st.y / texHeight, vBot = (st.y + st.h) / texHeight;
        // 与 Laya 未旋转四边形 uvs 配对顺序一致：q0(左下UV), q1, q2, q3(左上UV)
        return new float[]{u0, vBot, u1, vBot, u1, vTop, u0, vTop};
    }

    /** 运行库 Transform.getMatrix() 的精确 2D 矩阵序列（scale -> skew -> rotate -> translate）。 */
    private static Affine transformMatrix(float scX, float skX, float scY, float x, float y, float skewX, float skewY) {
        float a = scX, b = 0, c = 0, d = scY, tx = 0, ty = 0;
        if (skewX != 0 || skewY != 0) {
            float snY = (float) Math.sin(skewY * RAD), csY = (float) Math.cos(skewY * RAD);
            float snX = (float) Math.sin(skewX * RAD), csX = (float) Math.cos(skewX * RAD);
            float a0 = a, b0 = b, c0 = c, d0 = d, tx0 = tx, ty0 = ty;
            a = a0 * csY - b0 * snY;
            b = a0 * snX + b0 * csY;
            c = c0 * csY - d0 * snY;
            d = c0 * snX + d0 * csY;
            tx = tx0 * csY - ty0 * snY;
            ty = tx0 * snX + ty0 * csY;
        }
        float r = skX * RAD, co = (float) Math.cos(r), si = (float) Math.sin(r);
        float a2 = a * co - b * si, b2 = a * si + b * co;
        float c2 = c * co - d * si, d2 = c * si + d * co;
        float tx2 = tx * co - ty * si, ty2 = tx * si + ty * co;
        return new Affine(a2, b2, c2, d2, tx2 + x, ty2 + y);
    }

    public int boneCount() { return bones.size(); }
    public int slotCount() { return slots.size(); }
    public int displayCount() { return flatDisplays.size(); }
    public int subTextureCount() { return subTextures.size(); }

    public List<String> animationNames() {
        List<String> names = new ArrayList<>();
        for (AnimationDef a : animations) names.add(a.name);
        return names;
    }

    public float durationMs(String animName) {
        AnimationDef a = animByName.get(animName);
        if (a == null) throw new IllegalArgumentException("未知动画: " + animName);
        return a.durationMs;
    }

    public SlotDef slot(int i) { return slots.get(i); }

    public DisplayDef activeDisplayDef(int slotIndex, SampleResult r) {
        int di = r.activeDisplay[slotIndex];
        SkinSlot sks = skinSlots.get(slots.get(slotIndex).name);
        if (di < 0 || sks == null || di >= sks.displays.size()) return null;
        return sks.displays.get(di);
    }

    public String activeAttachmentName(int slotIndex, SampleResult r) {
        DisplayDef d = activeDisplayDef(slotIndex, r);
        return d == null ? null : d.attachmentName;
    }

    public DisplayDef findDisplay(String slotName, String attachmentName) {
        SkinSlot sks = skinSlots.get(slotName);
        if (sks == null) return null;
        int idx = sks.findByAttachmentName(attachmentName);
        return idx >= 0 ? sks.displays.get(idx) : null;
    }

    /** 运行库 AnimationTemplet.getNodeKeyFrame 的无状态等价版本（初始缓存下标 0）。 */
    private static int selectKeyframe(TrackNode n, float t) {
        KeyFrame[] ks = n.keyframes;
        if (ks.length == 0) return -1;
        KeyFrame f0 = ks[0];
        float m = t - f0.timeMs;
        if (m == 0f || (m > 0f && f0.durationMs > m)) return 0;
        if (m > 0f) {
            float tt = t + 0.01f;
            for (int h = 1; h < ks.length; h++) {
                KeyFrame k = ks[h];
                if (k.timeMs <= tt && k.timeMs + k.durationMs > tt) return h;
            }
            return ks.length - 1;
        }
        return 0;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    /** 三次贝塞尔曲线 (0,0),(x0,y0),(x1,y1),(1,1)：给定横坐标 t 求纵坐标（二分求参数 u）。 */
    private static float bezierRate(float t, float x0, float y0, float x1, float y1) {
        float target = clamp01(t);
        float lo = 0f, hi = 1f;
        for (int i = 0; i < 24; i++) {
            float m = (lo + hi) * 0.5f, im = 1f - m;
            float x = 3f * im * im * m * x0 + 3f * im * m * m * x1 + m * m * m;
            if (x < target) lo = m; else hi = m;
        }
        float s = (lo + hi) * 0.5f, ims = 1f - s;
        return 3f * ims * ims * s * y0 + 3f * ims * s * s * y1 + s * s * s;
    }

    private float linearAt(KeyFrame cur, KeyFrame nxt, int col, float dt) {
        if (cur.durationMs <= 0f) return cur.data[col]; // 末帧/0ms 帧防除零（对应 dData=0）
        return cur.data[col] + dt * ((nxt.data[col] - cur.data[col]) / cur.durationMs);
    }

    private void sampleTrack(TrackNode n, float t, float[] out) {
        int idx = selectKeyframe(n, t);
        if (idx < 0) {
            java.util.Arrays.fill(out, 0f);
            return;
        }
        KeyFrame cur = n.keyframes[idx];
        KeyFrame nxt = n.keyframes[(idx + 1) % n.keyframes.length];
        float dt = Math.max(0f, t - cur.timeMs);

        if (n.lerpType == 2) {
            float[] c = cur.interData != null ? cur.interData : new float[n.width];
            int j = 0, col = 0;
            while (j < c.length && col < n.width) {
                int type = Math.round(c[j]);
                switch (type) {
                    case 0:
                        out[col] = linearAt(cur, nxt, col, dt);
                        j += 1;
                        break;
                    case 5:
                        out[col] = cur.data[col];
                        j += 1;
                        break;
                    case 6:
                        if (j + 4 < c.length) {
                            float ratio = cur.durationMs > 0f ? clamp01(dt / cur.durationMs) : 0f;
                            float rate = bezierRate(ratio, c[j + 1], c[j + 2], c[j + 3], c[j + 4]);
                            out[col] = cur.data[col] + (nxt.data[col] - cur.data[col]) * rate;
                        } else {
                            out[col] = cur.data[col];
                        }
                        j += 5;
                        break;
                    case 7:
                        if (j + 8 < c.length && c[j + 8] != 0f) {
                            float rt = (0.001f * dt + c[j + 7]) / c[j + 8];
                            out[col] = c[j + 5] + c[j + 6] * bezierRate(rt, c[j + 1], c[j + 2], c[j + 3], c[j + 4]);
                        } else {
                            out[col] = cur.data[col];
                        }
                        j += 9;
                        break;
                    default:
                        unsupportedTweens.add(type);
                        unsupportedCalls++;
                        out[col] = linearAt(cur, nxt, col, dt); // 明确记录后的降级线性，不静默丢弃
                        j += 1;
                        break;
                }
                col++;
            }
            for (; col < n.width; col++) out[col] = cur.data[col];
        } else {
            for (int col = 0; col < n.width; col++) {
                int id = col < n.interpIds.length ? n.interpIds[col] : 0;
                if (id == 5) out[col] = cur.data[col];
                else if (id == 0) out[col] = linearAt(cur, nxt, col, dt);
                else {
                    unsupportedTweens.add(id);
                    unsupportedCalls++;
                    out[col] = linearAt(cur, nxt, col, dt);
                }
            }
        }
    }

    /** 给定动画名与 timeMs 采样（timeMs 超出 [0,duration] 时 clamp 到边界，不修改传入状态）。 */
    public SampleResult sample(String animName, float timeMs) {
        AnimationDef ad = animByName.get(animName);
        if (ad == null) throw new IllegalArgumentException("未知动画: " + animName);
        float dur = ad.durationMs;
        float t = Float.isNaN(timeMs) ? 0f : Math.max(0f, Math.min(timeMs, dur));

        SampleResult res = new SampleResult();
        res.animationName = animName;
        res.timeMs = t;

        // 1) 骨骼局部变换 -> 按 parent 链递归合成世界矩阵
        Affine[] local = new Affine[bones.size()];
        float[] vals = new float[8];
        for (int i = 0; i < bones.size(); i++) {
            float[] colVals = new float[8];
            if (i < ad.boneNodes.size()) {
                sampleTrack(ad.boneNodes.get(i), t, colVals);
            } else {
                colVals[0] = 1; colVals[3] = 1;
            }
            local[i] = bones.get(i).localWithDelta(colVals);
        }
        Affine[] world = new Affine[bones.size()];
        for (int i = 0; i < bones.size(); i++) boneWorldRec(i, local, world);
        res.boneWorld = world;

        // 2) 插槽轨道 -> alpha 与附件索引控制（-2 沿用语义）
        res.activeDisplay = new int[slots.size()];
        res.slotAlpha = new float[slots.size()];
        for (SlotDef s : slots) {
            res.activeDisplay[s.index] = s.initialDisplayIndex;
            res.slotAlpha[s.index] = 1f;
            List<TrackNode> trackNodes = ad.slotNodesByName.get(s.name);
            if (trackNodes != null) {
                for (TrackNode n : trackNodes) {
                    sampleTrack(n, t, vals); // 宽 6：vals[0] 控制值，vals[1] alpha
                    if (Float.isFinite(vals[1])) res.slotAlpha[s.index] = clamp01(vals[1]);
                    res.activeDisplay[s.index] = resolveEffectiveAttachment(n, t, s);
                }
            }
        }

        // 3) 所有 Display 的世界矩阵与原点世界坐标（供“任意时刻全部 display 无 NaN/无穷”核验）
        int nd = flatDisplays.size();
        res.allDisplayX = new float[nd];
        res.allDisplayY = new float[nd];
        res.allDisplayWorld = new Affine[nd];
        int k = 0;
        for (SlotDef s : slots) {
            SkinSlot sks = skinSlots.get(s.name);
            if (sks == null) continue;
            Affine bw = (s.boneIndex >= 0 && s.boneIndex < world.length) ? world[s.boneIndex] : new Affine();
            for (DisplayDef d : sks.displays) {
                Affine m = Affine.mul(bw, d.local());
                res.allDisplayWorld[k] = m;
                // Laya 舞台坐标 y 向下 -> libGDX 世界 y 向上：取 (lx, -ly)
                res.allDisplayX[k] = m.tx;
                res.allDisplayY[k] = -m.ty;
                k++;
            }
        }
        return res;
    }

    private int resolveEffectiveAttachment(TrackNode n, float t, SlotDef s) {
        // 从 t 所在帧向前遍历：找最后一个非 -2 控制关键帧（该列插值为 NoInterpolation）
        int idx = selectKeyframe(n, t);
        if (idx < 0) return s.initialDisplayIndex;
        for (int i = idx; i >= 0; i--) {
            float c = n.keyframes[i].data[0];
            if (c != -2f && !Float.isNaN(c)) return displayIndexForControl(s, c);
        }
        return s.initialDisplayIndex;
    }

    private int displayIndexForControl(SlotDef s, float ctrl) {
        int ci = Math.round(ctrl);
        if (ci < 0 || ci >= attachmentNames.size()) return -1;
        String name = attachmentNames.get(ci);
        SkinSlot sks = skinSlots.get(s.name);
        return sks != null ? sks.findByAttachmentName(name) : -1;
    }

    private Affine boneWorldRec(int i, Affine[] local, Affine[] world) {
        if (world[i] != null) return world[i];
        int p = bones.get(i).parent;
        Affine base = (p < 0 || p >= bones.size() || p == i) ? rootParentMatrix : boneWorldRec(p, local, world);
        world[i] = Affine.mul(base, local[i]);
        return world[i];
    }

    /** 活动显示项是否可切 TextureRegion/四边形绘制（含 subTextureIndex=-1 且宽高 0 跳过规则）。 */
    public boolean isDrawable(SlotDef slot, DisplayDef d, float alpha) {
        if (d == null || alpha < 0.01f) return false;
        if (d.subTextureIndex < 0 && d.width == 0f && d.height == 0f) return false;
        SubTexture st = subTextureFor(d);
        if (st == null || st.w <= 0.01f || st.h <= 0.01f) return false;
        if (d.type == 0 && d.uvs.length == 8) return d.width > 0f && d.height > 0f;
        // type=1 蒙皮附件在 B2 按要求近似为子图 TextureRegion 四边形
        return true;
    }

    /**
     * 计算活动显示项在 libGDX 世界坐标（Y 向上）下的四个角点与对应纹理 UV（q0..q3 顺序）。
     * outXY 8 个 float，outUV 8 个 float；返回是否应绘制。
     */
    public boolean buildQuad(int slotIndex, SampleResult res, float[] outXY, float[] outUV, boolean ignoreAlpha) {
        SlotDef s = slots.get(slotIndex);
        int di = res.activeDisplay[slotIndex];
        SkinSlot sks = skinSlots.get(s.name);
        if (di < 0 || sks == null || di >= sks.displays.size()) return false;
        DisplayDef d = sks.displays.get(di);
        float alpha = ignoreAlpha ? 1f : res.slotAlpha[slotIndex];
        if (!isDrawable(s, d, alpha)) return false;
        SubTexture st = subTextureFor(d);

        float qx, qy, qw, qh;
        float[] uv;
        if (d.type == 0 && d.uvs.length == 8) {
            boolean rotated = d.uvs[0] > d.uvs[4] && d.uvs[1] > d.uvs[5];
            float newTw = rotated ? st.h : st.w;
            float newTh = rotated ? st.w : st.h;
            float newSw = rotated ? st.fh : st.fw;
            float newSh = rotated ? st.fw : st.fh;
            if (newSw <= 0.01f || newSh <= 0.01f) return false;
            float us = d.width / newSw, vs = d.height / newSh;
            qw = newTw * us; qh = newTh * vs;
            qx = -d.width * 0.5f + st.fx * us;
            qy = -d.height * 0.5f + st.fy * vs;
            uv = d.uvs;
            if (qw <= 0.01f || qh <= 0.01f) return false;
        } else {
            qw = st.w; qh = st.h;
            qx = -qw * 0.5f; qy = -qh * 0.5f;
            uv = d.fallbackUV;
            if (uv == null) return false;
        }

        // 每个 Display 的世界矩阵 = 所属骨骼世界矩阵 * Display 局部矩阵
        Affine bw = res.boneWorld[s.boneIndex];
        Affine m = Affine.mul(bw, d.local());
        float[] lx = {qx, qx + qw, qx + qw, qx};
        float[] ly = {qy, qy, qy + qh, qy + qh};
        for (int i = 0; i < 4; i++) {
            float px = m.x(lx[i], ly[i]);
            float py = m.y(lx[i], ly[i]);
            outXY[i * 2] = px;
            outXY[i * 2 + 1] = -py; // Laya 舞台 Y 向下 -> libGDX 世界 Y 向上
            outUV[i * 2] = uv[i * 2];
            outUV[i * 2 + 1] = uv[i * 2 + 1];
        }
        return true;
    }

    /** 合并包围盒（libGDX 世界坐标），无活动绘制项时退回骨骼原点范围。 */
    public float[] mergedBounds(String animName, float[] timesMs, boolean ignoreAlpha) {
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float[] xy = new float[8], uv = new float[8];
        for (float t : timesMs) {
            SampleResult r = sample(animName, t);
            for (int s = 0; s < slots.size(); s++) {
                if (!buildQuad(s, r, xy, uv, ignoreAlpha)) continue;
                for (int i = 0; i < 8; i += 2) {
                    minX = Math.min(minX, xy[i]); maxX = Math.max(maxX, xy[i]);
                    minY = Math.min(minY, xy[i + 1]); maxY = Math.max(maxY, xy[i + 1]);
                }
            }
        }
        if (!Float.isFinite(minX)) return new float[]{-150, -150, 150, 150};
        return new float[]{minX, minY, maxX, maxY};
    }

    public SubTexture subTexture(int i) { return subTextures.get(i); }

    public String displayLabel(int i) { return displayLabels.get(i); }

    public String firstTenDisplayCoordsLine(SampleResult r) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(10, r.allDisplayX.length); i++) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(String.format(Locale.ROOT, "#%d=(%.3f,%.3f)", i, r.allDisplayX[i], r.allDisplayY[i]));
        }
        return sb.toString();
    }

}
