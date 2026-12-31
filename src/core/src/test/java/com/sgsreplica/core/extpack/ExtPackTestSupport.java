package com.sgsreplica.core.extpack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** 测试辅助：解析工作区根目录（无硬编码绝对路径），构造最小临时包夹具。 */
final class ExtPackTestSupport {
    private ExtPackTestSupport() {}

    static Path wsRoot() {
        String dp = System.getProperty("sgs.datapack.dir");
        if (dp != null && !dp.isBlank()) {
            Path config = Path.of(dp).toAbsolutePath().normalize();
            Path root = config.getParent().getParent().getParent();
            if (Files.isDirectory(root.resolve("data/datapack"))) return root;
        }
        throw new IllegalStateException("无法定位工作区根目录");
    }

    static Path write(Path dir, String name, byte[] content) throws IOException {
        Path p = dir.resolve(name);
        Files.createDirectories(p.getParent());
        Files.write(p, content);
        return p;
    }

    static Path write(Path dir, String name, String content) throws IOException {
        return write(dir, name, content.getBytes(StandardCharsets.UTF_8));
    }

    /** 造一个带真实文件与正确 sha256/size 的单文件包清单。 */
    static ExtPackManifest.Builder basicBuilder(String id, ExtPackLayer layer, Path root,
            String file) throws IOException {
        Path p = write(root, file, "payload-" + id + "-" + file);
        return ExtPackManifest.builder(id, layer)
                .version("1.2.0")
                .addFile(file, Files.size(p), ExtPackValidator.sha256Hex(p));
    }
}
