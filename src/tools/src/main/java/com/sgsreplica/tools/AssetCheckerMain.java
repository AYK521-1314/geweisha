package com.sgsreplica.tools;

import com.sgsreplica.core.model.HallControl;
import com.sgsreplica.core.model.HallLayout;
import com.sgsreplica.core.model.Workspace;
import com.sgsreplica.core.rule.AssetCheckRule;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 无窗口资源校验：列出 26 个节点、所需文件与 CRC32，缺失时打印 CDN URL 并以退出码 2 结束。
 * 用法：java -Dsgs.workspace=&lt;工作区&gt; -cp tools.jar com.sgsreplica.tools.AssetCheckerMain
 */
public final class AssetCheckerMain {
    public static void main(String[] args) throws IOException {
        Workspace ws = Workspace.detect();
        HallLayout layout = HallLayout.parse(ws.readText("data/hall_layout.json"), HallLayout.loadVersionHashes(ws.root));
        System.out.println("工作区: " + ws.root);
        System.out.println("设计分辨率 " + layout.designWidth + "x" + layout.designHeight + "，控件节点 " + layout.controls.size());

        List<HallLayout.RequiredFile> files = layout.requiredFiles();
        List<AssetCheckRule.Missing> missing = AssetCheckRule.check(ws, layout);
        int ok = 0;
        for (HallControl c : layout.controls) {
            String note;
            boolean good;
            if (c.resources.isEmpty()) {
                note = c.sizeSource;
                good = true;
            } else {
                List<String> bad = unresolvedSkins(ws, c, missing);
                note = bad.isEmpty() ? "首皮肤=" + c.firstSkin().skin : "皮肤未解析=" + bad;
                good = bad.isEmpty();
            }
            if (good) {
                ok++;
            }
            System.out.printf("  [%s] %-18s %-16s (%4d,%4d) %3dx%-3d %s%n", good ? "OK" : "FAIL", c.id, c.controlType,
                    c.absX, c.absY, c.w, c.h, note);
        }
        System.out.println("节点成功: " + ok + " / " + layout.controls.size());

        System.out.println("所需本地文件 " + files.size() + " 个:");
        for (HallLayout.RequiredFile f : files) {
            Path p = ws.resolve(f.localRel);
            String crc = AssetCheckRule.crc32Hex(p);
            String expected = layout.versionHashes.get(HallLayout.resPathOf(f.localRel));
            String verdict;
            if (crc == null) {
                verdict = "缺失";
            } else if (expected == null) {
                verdict = "无 version.json 记录(转换产物)";
            } else if (expected.endsWith(crc)) {
                verdict = "CRC32 与 version.json 一致";
            } else {
                verdict = "CRC32 不一致(期望 " + expected + ")";
            }
            System.out.printf("  %-56s %10d B  crc32=%-8s %s%n", f.localRel, crc == null ? 0 : Files.size(p),
                    crc == null ? "-" : crc, verdict);
        }
        if (missing.isEmpty()) {
            System.out.println("资源预检: 齐全");
            return;
        }
        System.out.println("缺失资源 " + missing.size() + " 个，按下列 URL 拉取（须带 Referer: https://web.sanguosha.com/10/pc/）:");
        for (AssetCheckRule.Missing m : missing) {
            System.out.println("  " + m);
        }
        System.exit(2);
    }

    /** 在 libGDX 图集文本中查找皮肤名行（格式为单独一行的帧名）。 */
    private static List<String> unresolvedSkins(Workspace ws, HallControl c, List<AssetCheckRule.Missing> missing) {
        List<String> bad = new ArrayList<>();
        for (HallControl.ResourceDetail r : c.resources) {
            String atlas = "assets/web/gdx/" + Path.of(r.atlasLocal).getFileName();
            boolean fileMissing = missing.stream().anyMatch(m -> m.localRel.equals(atlas) || m.localRel.equals(r.imageLocal));
            boolean found = false;
            if (!fileMissing) {
                try {
                    found = Files.readAllLines(ws.resolve(atlas)).stream().anyMatch(l -> l.equals(r.skin));
                } catch (IOException e) {
                    found = false;
                }
            }
            if (!found) {
                bad.add(r.skin);
            }
        }
        return bad;
    }


    private AssetCheckerMain() {
    }
}
