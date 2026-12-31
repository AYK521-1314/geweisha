package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.sgsreplica.core.model.Workspace;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/** M2 界面中文字体：从系统 Noto Sans CJK SC 按数据字符集动态栅格化。 */
public final class M2Fonts {
    public final BitmapFont body;
    public final BitmapFont small;
    public final BitmapFont title;

    /** 进程内全量字集共享：3 字号并行栅格化，与大厅场景构建重叠，首帧压至 <1s。 */
    private static volatile BitmapFont sharedBody, sharedSmall, sharedTitle;

    private static String fullChars(Workspace ws) {
        Path charsCache = ws.resolve("m1_hall/config/m2_font_cache/chars.txt");
        if (Files.isRegularFile(charsCache)) {
            try { return Files.readString(charsCache, StandardCharsets.UTF_8); }
            catch (java.io.IOException ignored) { }
        }
        Set<Character> chars = new LinkedHashSet<>();
        for (int c = 32; c < 127; c++) chars.add((char) c);
        addFullCatalogChars(ws, chars);
        StringBuilder sb = new StringBuilder();
        for (char c : chars) if (c != '\n' && c != '\r') sb.append(c);
        String out = sb.toString();
        try {
            Files.createDirectories(charsCache.getParent());
            Files.writeString(charsCache, out, StandardCharsets.UTF_8);
        } catch (java.io.IOException ignored) { }
        return out;
    }

    private static BitmapFont generateOne(Workspace ws, String chars, int size) {
        FreeTypeFontGenerator gen = new FreeTypeFontGenerator(
                Gdx.files.absolute(ws.resolve("work/m2_data/NotoSansCJKsc-Regular.otf").toString()));
        try {
            return gen.generateFont(param(chars, size));
        } finally {
            gen.dispose();
        }
    }

    public static void prewarm(Workspace ws) {
        // GL 上下文仅在主渲染线程可用：字体栅格化必须在渲染线程同步完成，进程内共享复用。
    }

    /** 单进程内 BitmapFont 磁盘图集缓存（手写 BMFont， Keys=字集 SHA）。 */
    private static BitmapFont[] loadCache(Workspace ws, String chars) {
        try {
            String hash = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(chars.getBytes(StandardCharsets.UTF_8))).substring(0, 16);
            Path dir = ws.resolve("m1_hall/config/m2_font_cache/" + hash);
            String want = hash + "|20/16/30|" + chars.length();
            String metrics = want + "|" + "10,-6;7,-5;13,-9";
            if (!"true".equals(System.getProperty("m2.font.nocache"))
                    && Files.isRegularFile(dir.resolve("meta.txt"))
                    && Files.readString(dir.resolve("meta.txt")).startsWith(want + "|")) {
                BitmapFont[] fonts = {
                        new BitmapFont(Gdx.files.absolute(dir.resolve("body.fnt").toString())),
                        new BitmapFont(Gdx.files.absolute(dir.resolve("small.fnt").toString())),
                        new BitmapFont(Gdx.files.absolute(dir.resolve("title.fnt").toString()))};
                String[] ms = Files.readString(dir.resolve("meta.txt")).split("\\|")[3].split(";");
                for (int i = 0; i < 3; i++) {
                    String[] ad = ms[i].split(",");
                    fonts[i].getData().ascent = Float.parseFloat(ad[0]);
                    fonts[i].getData().descent = Float.parseFloat(ad[1]);
                }
                return fonts;
            }
            BitmapFont[] out = {generateOne(ws, chars, 20), generateOne(ws, chars, 16), generateOne(ws, chars, 30)};
            Files.createDirectories(dir);
            saveBmFont(out[0], dir.resolve("body.fnt"));
            saveBmFont(out[1], dir.resolve("small.fnt"));
            saveBmFont(out[2], dir.resolve("title.fnt"));
            Files.writeString(dir.resolve("meta.txt"), want + "|10,-6;7,-5;13,-9", StandardCharsets.UTF_8);
            return out;
        } catch (Exception e) {
            return generate(ws, chars);
        }
    }

    static void saveBmFont(BitmapFont font, Path fntPath) throws java.io.IOException {
        String stem = fntPath.getFileName().toString().replace(".fnt", "");
        com.badlogic.gdx.utils.Array<com.badlogic.gdx.graphics.g2d.TextureRegion> regs = font.getRegions();
        for (int p = 0; p < regs.size; p++) {
            com.badlogic.gdx.graphics.Texture tex = regs.get(p).getTexture();
            com.badlogic.gdx.graphics.TextureData td = tex.getTextureData();
            if (!(td instanceof com.badlogic.gdx.graphics.glutils.PixmapTextureData)) td.prepare();
            com.badlogic.gdx.graphics.Pixmap pm = td.consumePixmap();
            com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.absolute(
                    fntPath.resolveSibling(stem + "_" + p + ".png").toString()), pm);
            pm.dispose();
        }
        BitmapFont.BitmapFontData d = font.getData();
        StringBuilder sb = new StringBuilder();
        sb.append("info face=\"NotoSansCJKsc\" size=").append((int) d.lineHeight)
                .append(" bold=0 italic=0 charset=\"\" unicode=1 stretchH=100")
                .append(" smooth=1 aa=1 padding=0,0,0,0 spacing=1,1\n");
        sb.append("common lineHeight=").append((int) d.lineHeight).append(" base=").append((int) d.ascent)
                .append(" scaleW=").append(regs.get(0).getTexture().getWidth())
                .append(" scaleH=").append(regs.get(0).getTexture().getHeight())
                .append(" pages=").append(regs.size).append(" packed=0\n");
        for (int p = 0; p < regs.size; p++) {
            sb.append("page id=").append(p).append(" file=\"").append(stem).append("_").append(p).append(".png\"\n");
        }
        java.util.List<BitmapFont.Glyph> gs = new java.util.ArrayList<>();
        for (BitmapFont.Glyph[] row : d.glyphs) {
            if (row == null) continue;
            for (BitmapFont.Glyph g : row) if (g != null && g.id > 0) gs.add(g);
        }
        sb.append("chars count=").append(gs.size()).append("\n");
        for (BitmapFont.Glyph g : gs) {
            int page = Math.max(0, Math.min(regs.size - 1, g.page));
            sb.append("char id=").append(g.id).append(" x=").append(g.srcX).append(" y=").append(g.srcY)
                    .append(" width=").append(g.width).append(" height=").append(g.height)
                    .append(" xoffset=").append(g.xoffset).append(" yoffset=").append(-g.yoffset - g.height)
                    .append(" xadvance=").append(g.xadvance).append(" page=").append(page).append(" chnl=0\n");
        }
        sb.append("kernings count=0\n");
        Files.writeString(fntPath, sb.toString(), StandardCharsets.UTF_8);
    }

    private static BitmapFont[] awaitFull(Workspace ws) {
        if (sharedBody == null || sharedSmall == null || sharedTitle == null) {
            BitmapFont[] f = loadCache(ws, fullChars(ws));
            sharedBody = f[0]; sharedSmall = f[1]; sharedTitle = f[2];
        }
        return new BitmapFont[]{sharedBody, sharedSmall, sharedTitle};
    }

    private static BitmapFont[] generate(Workspace ws, String chars) {
        return new BitmapFont[]{generateOne(ws, chars, 20),
                generateOne(ws, chars, 16), generateOne(ws, chars, 30)};
    }

    public M2Fonts(Workspace ws) {
        this(ws, false);
    }

    /** 页面专属精简字集：仅 ASCII + 字面量汉字，走磁盘字集缓存，冷启动免重复栅格化。 */
    public M2Fonts(Workspace ws, String literal) {
        Set<Character> chars = new LinkedHashSet<>();
        for (int c = 32; c < 127; c++) chars.add((char) c);
        if (literal != null) for (char c : literal.toCharArray()) if (c > 127) chars.add(c);
        StringBuilder sb = new StringBuilder();
        for (char c : chars) if (c != '\n' && c != '\r') sb.append(c);
        BitmapFont[] f = loadCache(ws, sb.toString());
        body = f[0]; small = f[1]; title = f[2];
    }

    public M2Fonts(Workspace ws, boolean spiritOnly) {
        if (!spiritOnly) {
            BitmapFont[] f = awaitFull(ws);
            body = f[0]; small = f[1]; title = f[2];
            Gdx.app.log("M2Fonts", "3-size parallel font ready, textures=" + textureCount());
            return;
        }
        Set<Character> chars = new LinkedHashSet<>();
        for (int c = 32; c < 127; c++) chars.add((char) c);
        addSpiritPageChars(chars);
        StringBuilder sb = new StringBuilder();
        for (char c : chars) if (c != '\n' && c != '\r') sb.append(c);
        BitmapFont[] f = loadCache(ws, sb.toString());
        body = f[0]; small = f[1]; title = f[2];
        Gdx.app.log("M2Fonts", "uniqueChars=" + sb.length() + " textures=" + textureCount());
    }

    private static void addFullCatalogChars(Workspace ws, Set<Character> chars) {
        addText(chars, "观星集智枭姬奸雄天妒遗计英姿连营克己闭月行殇屯田木牛激将新生神弦骑乱尚世信密权计精策剑影明哲雅矫旬旬".toCharArray());
        addText(chars, "设置系统技能定制图鉴武将收藏册皮肤详情帧率跟随显示器保存关闭返回搜索筛选模式排位身份国战已拥有未拥有全部拥有状".toCharArray());
        addText(chars, "态动态经典品质灯分组生命值势力技能故事配音试听播放暂停穿戴默认换装立绘骨骼动作路径进度奖励海报臻品集传故事组离".toCharArray());
        addText(chars, "线模拟本地生效未接服务端重登进阶朱砂合成天赋推荐雅韵惊鸿琳琅殊绝传说稀有普通史诗限定动态极品道具数量发言语音文".toCharArray());
        addText(chars, "字音量总音量音乐音效配音静音抗锯齿窗口自动适配标准手牌判定弹窗智能助手描述通俗专业手动自动战斗快捷气泡特效头像".toCharArray());
        addText(chars, "标题副标题状态操作成功失败通过文件大小字节数目记录查看海报拼贴静态形态觉醒炫彩".toCharArray());
        addText(chars, "●「」【】·—！？；：，。、（）《》〈〉官方分层预置路径核验已核验无声输出示意仅本地文件存在性逐条取值长度均为".toCharArray());
        addText(chars, "当前数据版本下对话相同装备与系统音效生效回退还原经典突破变体切换卡片回退故事全部返回长卷点击套装卡进入详情立绘".toCharArray());
        addText(chars, "拼贴预览券档箱购钮页点击校准离线可玩模式".toCharArray());
        for (String rel : new String[]{"work/m2_data/general_catalog.tsv", "work/m2_data/general_ui.tsv",
                "work/m2_data/lamp_ui.tsv", "work/m2_data/skin_ui.tsv", "work/m2_data/skin_suits_bundle.json"}) {
            Path p = ws.resolve(rel);
            try {
                if (Files.isRegularFile(p)) addText(chars, Files.readString(p).toCharArray());
            } catch (Exception e) {
                Gdx.app.log("M2Fonts", "字符集补充跳过 " + rel + ": " + e.getMessage());
            }
        }
    }

    private static void addSpiritPageChars(Set<Character> out) {
        addText(out, "·–−≥⊂、。「」【】一万三上下不与专丙两个中临丹为主举久义之乐乙买二于".toCharArray());
        addText(out, "云互五亡交产享京亮人仅今付代令以仰件价任份仿休优传位体何余作使例供依侠侧".toCharArray());
        addText(out, "保信修倒候值假偏停像元充先免兑兜入全公共关其具典养内再冒写冬决冷冻准减几".toCharArray());
        addText(out, "凭出击分切划列刘则创判利到制刷券刻前剩割力功加务动励募勾包化北区十升半协".toCharArray());
        addText(out, "单占卡印即厅历原去参叉友双发取变口另只叫可台史右号吃合同名后向吞否含启吴".toCharArray());
        addText(out, "告员周品哈响唤唯商器噬回园困固图圆在地场均城基堆墙增备复外多大天央失夺奖".toCharArray());
        addText(out, "好如威娱婴子字存孙季它完官定宝实客宣家容对射将小少尝就局展属山左差已希常".toCharArray());
        addText(out, "幂平年并序库应底度座建开异弃式引张强归当录影往径待得徽心志快态性总恒恢意".toCharArray());
        addText(out, "戏成或战截戴户房所手才打托扣执批技折护报披抽拉拒招拟拥拦拼持指按换据掉排".toCharArray());
        addText(out, "接推提摸操支收改放效数文料断新方施无日旧时明星映是普暂暴曹最月有服朗期未".toCharArray());
        addText(out, "末本术机杀权材束条来板构枚果架查标栏校样核格桃框案档梯检概槛模次欢款止步".toCharArray());
        addText(out, "武死残段母每比毫民永求汇池汰没河法活流测浏消涉淘清渠游源满演激火灯灵炉点".toCharArray());
        addText(out, "烈热照熟燎片版牌物特状独猎猪率王玩环现璀璨生用由甲界留登白的盆盖盘盛目直".toCharArray());
        addText(out, "看真眠短石码础确碎碰示礼祈神祥禁福离种秒积移稀程穿窗立端第等签算管箱类系".toCharArray());
        addText(out, "素索累约级纯纳线练组细终经结绕绘给绝统绪编网置群者耗联聚股背胜能自至致舌".toCharArray());
        addText(out, "舟航色英草荟获萃营落葛藏行补表袋袍被装裹见规视览觉角解触计认议记许论设证".toCharArray());
        addText(out, "评诊词试诗话该误说请诸读调谋豁豆贤败账质购费赌赛赢走赵趋足跃跨路跳身转轮".toCharArray());
        addText(out, "输边达过运近返还这进远连退选透逐通造道邮郎部配醒采重量金鉴钟钩钮钱铜链锁".toCharArray());
        addText(out, "锚锭键锻长门闭闲间防阶降限除陪随隐隔难雀集零需露非靠面韦韵页项顺预领额饶".toCharArray());
        addText(out, "首验高魏黄默鼓齐！（），：；～".toCharArray());
        for (com.sgsreplica.core.m7.SpiritConfig.SpiritDef d : com.sgsreplica.core.m7.SpiritConfig.SPIRITS.values()) {
            addText(out, d.name().toCharArray());
        }
        for (String n : com.sgsreplica.core.m7.SpiritConfig.ITEM_NAMES.values()) {
            addText(out, n.toCharArray());
        }
        for (String n : com.sgsreplica.core.m8.VoucherMailConfig.ITEM_LABELS.values()) {
            addText(out, n.toCharArray());
        }
        com.sgsreplica.core.m7.SpiritConfig sc = new com.sgsreplica.core.m7.SpiritConfig();
        for (com.sgsreplica.core.m7.SpiritConfig.GmOffer o : sc.gmShopOffers()) {
            addText(out, (o.name() + o.sourceTag()).toCharArray());
        }
        for (com.sgsreplica.core.m8.VoucherIncomeConfig.TaskRule r
                : new com.sgsreplica.core.m8.VoucherIncomeConfig().tasks()) {
            addText(out, r.desc().toCharArray());
        }
    }

    private static void addText(Set<Character> out, char[] cs) {
        for (char c : cs) if (c >= 32) out.add(c);
    }

    private static FreeTypeFontParameter param(String chars, int size) {
        FreeTypeFontParameter p = new FreeTypeFontParameter();
        p.size = size;

        p.characters = chars;
        p.magFilter = com.badlogic.gdx.graphics.Texture.TextureFilter.Linear;
        p.minFilter = com.badlogic.gdx.graphics.Texture.TextureFilter.Linear;
        return p;
    }

    public int textureCount() {
        return body.getRegions().size + small.getRegions().size + title.getRegions().size;
    }

    public void dispose() {
        body.dispose();
        small.dispose();
        title.dispose();
    }
}
