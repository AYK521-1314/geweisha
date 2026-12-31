package com.sgsreplica.core.rule;

import com.sgsreplica.core.model.HallLayout;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/**
 * 资源预检规则：大厅所需文件是否齐全；缺失时给出可拉取的 CDN URL。
 */
public final class AssetCheckRule {
    /** 一条预检结果。 */
    public static final class Missing {
        public final String localRel;
        public final String cdnUrl;

        Missing(String localRel, String cdnUrl) {
            this.localRel = localRel;
            this.cdnUrl = cdnUrl;
        }

        @Override
        public String toString() {
            return localRel + "  →  " + cdnUrl;
        }
    }

    /** 返回缺失清单（空表示齐全）。 */
    public static List<Missing> check(Workspace ws, HallLayout layout) {
        List<Missing> missing = new ArrayList<>();
        for (HallLayout.RequiredFile f : layout.requiredFiles()) {
            Path p = ws.resolve(f.localRel);
            if (!Files.isRegularFile(p)) {
                missing.add(new Missing(f.localRel, layout.cdnUrlOf(f.localRel)));
            }
        }
        return missing;
    }

    /** 文件 CRC32（无符号 8 位 16 进制），文件不存在返回 null。 */
    public static String crc32Hex(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            CRC32 crc = new CRC32();
            crc.update(Files.readAllBytes(file));
            return String.format("%08x", crc.getValue());
        } catch (Exception e) {
            return null;
        }
    }

    private AssetCheckRule() {
    }
}
