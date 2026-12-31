package com.sgsreplica.game;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** M2 离线本地设置存储（对应线上服务端设置/LocalStorage 的离线映射，每次修改立即写盘）。 */
public final class M2Settings {
    public static final String[][] DEFAULTS = {
        {"volume.master", "80"}, {"volume.music", "65"}, {"volume.sfx", "75"}, {"volume.voice", "85"},
        {"mute.master", "false"}, {"mute.music", "false"}, {"mute.sfx", "false"}, {"mute.voice", "false"},
        {"specialEffectsSwitch", "false"}, {"windowMode", "auto"}, {"openAntialias", "false"},
        {"smartBubble", "true"}, {"showFlower", "true"}, {"blockStrangerMsg", "false"},
        {"skillDescribeType", "SDTComplete"}, {"judgePopup", "true"}, {"aiHelp", "false"},
        {"dubbingStyle", "0"}, {"cardFace", "default"}, {"handCard", "default"}, {"hitEffect", "0"},
        {"seatLayout", "new"}, {"fpsModeLastApplied", "60"}
    };

    private final Path file;
    private final Properties props = new Properties();

    public M2Settings(Path file) {
        this.file = file;
        for (String[] d : DEFAULTS) props.setProperty(d[0], d[1]);
        if (Files.isRegularFile(file)) {
            try (var in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                props.load(in);
            } catch (IOException e) {
                throw new IllegalStateException("读取本地设置失败: " + file, e);
            }
        }
    }

    public String get(String key) { return props.getProperty(key); }
    public int getInt(String key) { return Integer.parseInt(get(key)); }
    public boolean getBool(String key) { return Boolean.parseBoolean(get(key)); }

    public void set(String key, String value) {
        props.setProperty(key, value);
        save();
    }

    public void set(String key, int value) { set(key, String.valueOf(value)); }
    public void set(String key, boolean value) { set(key, String.valueOf(value)); }

    public Path file() { return file; }

    public void save() {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (var out = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                props.store(out, "M2 offline local settings - local simulation, no server protocol");
            }
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("写入本地设置失败: " + file, e);
        }
    }
}
