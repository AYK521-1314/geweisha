package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.sgsreplica.core.model.Workspace;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * M12/M11/M13 页面按需中文字体：三档位图字体只生成当前页面文案与武将名所需字符，
 * 兼具零缺字与首帧 <1s；不修改受保护的 M2Fonts.java / MatchFontSet.java。
 */
public final class PlayableFonts {
    public final BitmapFont body;
    public final BitmapFont small;
    public final BitmapFont title;

    public PlayableFonts(Workspace ws) {
        this(ws, readPageSources(ws));
    }

    private static String[] readPageSources(Workspace ws) {
        List<String> out = new ArrayList<>();
        for (String f : new String[]{"M12ProgressionPage.java", "M11VisualPage.java",
                "M13PveSpiritPage.java", "MatchSetupView.java"}) {
            try {
                out.add(Files.readString(ws.resolve("src/game/src/main/java/com/sgsreplica/game/" + f),
                        StandardCharsets.UTF_8));
            } catch (Exception ignored) {
                // 源码不可读时回退内置字集
            }
        }
        return out.toArray(new String[0]);
    }

    public PlayableFonts(Workspace ws, String... sources) {
        Set<Character> chars = new LinkedHashSet<>();
        for (int c = 32; c < 127; c++) {
            chars.add((char) c);
        }
        for (String s : sources) {
            if (s != null) {
                for (char c : s.toCharArray()) {
                    if (c >= 32) {
                        chars.add(c);
                    }
                }
            }
        }
        addCommonAndCatalog(ws, chars);
        String payload = buildPayload(chars);
        FreeTypeFontGenerator gen = new FreeTypeFontGenerator(
                com.badlogic.gdx.Gdx.files.absolute(
                        ws.resolve("work/m2_data/NotoSansCJKsc-Regular.otf").toString()));
        try {
            body = gen.generateFont(param(payload, 20));
            small = gen.generateFont(param(payload, 16));
            title = gen.generateFont(param(payload, 30));
        } finally {
            gen.dispose();
        }
    }

    private static void addCommonAndCatalog(Workspace ws, Set<Character> chars) {
        for (com.sgsreplica.core.sgs.model.Hero h
                : com.sgsreplica.core.sgs.ai.B2Pack9Heroes.mixedPool379()) {
            for (char c : h.getName().toCharArray()) {
                if (c >= 32) {
                    chars.add(c);
                }
            }
        }
        String punct = "·—！？；：，。、（）《》「」【】％×▲▼";
        for (char c : punct.toCharArray()) {
            chars.add(c);
        }
    }

    private static String buildPayload(Set<Character> chars) {
        StringBuilder sb = new StringBuilder(chars.size());
        for (char c : chars) {
            if (c != '\n' && c != '\r') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static FreeTypeFontGenerator.FreeTypeFontParameter param(String chars, int size) {
        FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();
        p.size = size;
        p.characters = chars;
        p.magFilter = Texture.TextureFilter.Linear;
        p.minFilter = Texture.TextureFilter.Linear;
        return p;
    }

    public void dispose() {
        body.dispose();
        small.dispose();
        title.dispose();
    }
}
