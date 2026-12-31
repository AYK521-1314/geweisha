package com.sgsreplica.game;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/** 对局界面中文字体集（15/19/26 三档字号）：覆盖牌名、技能名、武将名与战报词库，避免缺字方框。 */
public final class MatchFontSet {
    private static final java.util.logging.Logger LOG = java.util.logging.Logger
            .getLogger(MatchFontSet.class.getName());
    public final BitmapFont small;
    public final BitmapFont body;
    public final BitmapFont title;

    public MatchFontSet(Workspace ws) {
        Set<Character> chars = new LinkedHashSet<>();
        for (int c = 32; c < 127; c++) {
            chars.add((char) c);
        }
        String extra = "♠♥♣♦●◆■□→←·—【】（）《》〈〉「」『』！？；：，。、％×" +
                "出牌确定取消结束阶段身份暗置主公忠臣反贼内奸魏蜀吴群体力量生命手牌装备判定区牌堆弃牌回合准备摸牌结束" +
                "胜利失败平局胜利方阵营揭示返回大厅重新开局再来一局人数种子选将开局随机选择座位武将配置身份局已选剩余补满" +
                "反间花色黑桃红桃梅花方块耀武回血摸牌武圣转化奇袭国色激将护驾救援制衡结姻青囊离间苦肉克己连营枭姬谦逊" +
                "无双闭月急救倾国龙胆铁骑马术集智奇才观星空城裸衣突袭奸雄反馈鬼才刚烈天妒遗计洛神仁德咆哮烈弓直击乱击" +
                "攻击距离锦囊杀闪桃酒无懈可击决斗南蛮入侵万箭齐发过河拆桥顺手牵羊无中生有桃园结义五谷丰登铁索连环" +
                "兵粮寸断乐不思蜀闪电借刀杀人诸葛连弩雌雄双股剑青釭剑青龙偃月刀丈八蛇矛贯石斧方天画戟麒麟弓八卦阵" +
                "仁王盾藤甲白银狮子寒冰剑古锭刀朱雀羽扇的卢赤兔紫骍骅骝大宛绝影爪黄飞电木牛流马响应对打出使用发动" +
                "技能放弃跳过成功失败救回阵亡伤害来源受到点数量张剩余上限保护自动演示暂停继续手动键盘鼠标快捷右键" +
                "第轮当前行动你的体力上限未知选中目标弃置回复失去切换点击按钮界面回退精确命中占位贴图缓存非法应答" +
                "游戏结束阵营全知暗置对局测试耗时毫秒秒帧率界面版本完整胜利";
        for (char c : extra.toCharArray()) {
            chars.add(c);
        }
        for (String rel : new String[]{"work/m2_data/general_catalog.tsv",
                "data/datapack/config/app.config.spell_desc.json",
                "data/datapack/config/app.config.character.json"}) {
            try {
                Path p = ws.resolve(rel);
                if (Files.isRegularFile(p)) {
                    for (char c : Files.readString(p).toCharArray()) {
                        if (c >= 32 && c != '\r' && c != '\n' && c != '\t') {
                            chars.add(c);
                        }
                    }
                }
            } catch (Exception e) {
                LOG.info("[MATCH-FONT] 字符集补充跳过 " + rel + ": " + e.getMessage());
            }
        }
        StringBuilder sb = new StringBuilder();
        for (char c : chars) {
            sb.append(c);
        }
        // V7：字库磁盘缓存（与 M2Fonts 同机制），冷启动免重复 FreeType 栅格化
        Path cacheDir = null;
        BitmapFont[] hit = null;
        try {
            String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8))).substring(0, 16);
            cacheDir = ws.resolve("m1_hall/config/m2_font_cache/mf_" + hash);
            if (java.nio.file.Files.isRegularFile(cacheDir.resolve("meta.txt"))) {
                hit = new BitmapFont[]{
                        new BitmapFont(com.badlogic.gdx.Gdx.files.absolute(cacheDir.resolve("f0.fnt").toString())),
                        new BitmapFont(com.badlogic.gdx.Gdx.files.absolute(cacheDir.resolve("f1.fnt").toString())),
                        new BitmapFont(com.badlogic.gdx.Gdx.files.absolute(cacheDir.resolve("f2.fnt").toString()))};
            }
        } catch (Exception e) {
            hit = null;
        }
        if (hit != null) {
            small = hit[0]; body = hit[1]; title = hit[2];
            LOG.info("[MATCH-FONT] uniqueChars=" + sb.length() + " (cache hit)");
            return;
        }
        Path regular = ws.resolve("work/m2_data/NotoSansCJKsc-Regular.otf");
        FileHandle fontFile = Files.isRegularFile(regular)
                ? com.badlogic.gdx.Gdx.files.absolute(regular.toString())
                : com.badlogic.gdx.Gdx.files.classpath("font/NotoSansCJKsc-M1.otf");
        FreeTypeFontGenerator gen = new FreeTypeFontGenerator(fontFile);
        try {
            small = gen.generateFont(param(sb.toString(), 15));
            body = gen.generateFont(param(sb.toString(), 19));
            title = gen.generateFont(param(sb.toString(), 26));
        } finally {
            gen.dispose();
        }
        try {
            java.nio.file.Files.createDirectories(cacheDir);
            BitmapFont[] all = {small, body, title};
            for (int i = 0; i < 3; i++) M2Fonts.saveBmFont(all[i], cacheDir.resolve("f" + i + ".fnt"));
            java.nio.file.Files.writeString(cacheDir.resolve("meta.txt"), "ok",
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // 缓存写失败不影响运行
        }
        LOG.info("[MATCH-FONT] uniqueChars=" + sb.length());
    }

    private static FreeTypeFontParameter param(String chars, int size) {
        FreeTypeFontParameter p = new FreeTypeFontParameter();
        p.size = size;
        p.characters = chars;
        p.color = Color.WHITE;
        p.magFilter = Texture.TextureFilter.Linear;
        p.minFilter = Texture.TextureFilter.Linear;
        return p;
    }

    public void dispose() {
        small.dispose();
        body.dispose();
        title.dispose();
    }
}
