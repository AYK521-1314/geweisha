package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m5.M5PlayModesOps;
import com.sgsreplica.core.m5.M5ShopOps;
import com.sgsreplica.core.m5.M5ShopState;
import com.sgsreplica.core.m5.M5ShopStateStore;
import com.sgsreplica.core.extpack.M11UiTheme;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * M5-3 大厅运营汇总页（商城/模拟充值/战令月卡/PVE 铜雀夺袍/武将练习/图鉴形态/公会包裹）。
 * 视觉对齐实机 6.5.1 截图：黄褐金棕古风面板 + 左侧分类竖列 + 中央卡片列表（参考 docs/realtime_6_5_1/screenshots/）。
 */
public final class LobbyOpsHubPage extends M2Page {
    private static final String[] TABS = {"mall", "bp", "pve", "practice", "guide", "guild"};
    private static final String[] TAB_LABELS = {"商城", "充值战令", "铜雀夺袍", "武将练习", "武将图鉴", "公会包裹"};
    private static final Color WOOD = new Color(0x4a / 255f, 0x32 / 255f, 0x1e / 255f, 0.98f);
    private static final Color BRONZE = new Color(0x8a / 255f, 0x62 / 255f, 0x34 / 255f, 1f);

    private final RealAssetPack pack = new RealAssetPack(Workspace.detect());
    private final M5ShopState state;
    private final M5ShopOps shop;
    private final M5PlayModesOps modes;
    private final Path stateFile;
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new java.util.LinkedHashMap<>();
    private String tab = "mall";
    private String selectedQuality = "传说";
    private int autoT;
    private boolean toolsOpen;

    public LobbyOpsHubPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images, M2PageHost host) {
        super(ws, fonts, white, images, host);
        this.stateFile = host.autoDir() != null ? host.autoDir().resolve("m5_3_state.properties")
                : ws.resolve("m1_hall/config/m5_3_shop_state.properties");
        this.state = M5ShopStateStore.load(stateFile, 20261229L, (int) (System.currentTimeMillis() / 86_400_000L));
        this.shop = new M5ShopOps(state);
        this.modes = new M5PlayModesOps(state);
        String arg = host.consumeOpenArg();
        if (arg != null && arg.startsWith("tab:")) {
            String want = arg.substring(4);
            for (String t : TABS) if (t.equals(want)) tab = t;
        }
    }

    private void persist() { M5ShopStateStore.save(stateFile, state); }

    @Override protected int renderCacheEvery() { return 6; }

    @Override public String pageId() { return "ops"; }

    @Override
    public void drawPage(Batch b) {
        // V6-3：场景资源组逐帧裁切绑定驱动
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(b, "storyPlot", ui);
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(b, "gameActivity", ui);
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(b, "welfare", ui);
        pack.nextFrame();
        // 黄褐金棕主框（实机 6.5.1 图鉴/活动页配色基调）
        M2Draw.rect(b, white, 0, 0, W, H, new Color(0x26 / 255f, 0x1d / 255f, 0x15 / 255f, 1f));
        M2Draw.rect(b, white, 0, 0, W, 80, WOOD);
        M2Draw.border(b, white, 0, 0, W, 80, BRONZE, 2f);
        M2Draw.text(b, fonts.title, "◀  M5-3 运营大厅", 28, 24, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "等级 " + state.playerLevel + "   元宝 " + state.yuanbao + "   绑元 " + state.bindYuan
                + "   黄豆 " + state.douPoints + "   荣耀 " + state.gloryPoints, 420, 30, M2Draw.TEXT);
        officialTag(b, "本地仿真", 1110, 26, 92, 28, false);
        btn(b, "tools:toggle", toolsOpen ? "收起测试工具" : "测试工具", 1212, 20, 176, 42, toolsOpen, true);
        btn(b, "__close", "返回 ESC", 1400, 20, 160, 42, false, true);

        for (int i = 0; i < TABS.length; i++) {
            float y = 104 + i * 72;
            btn(b, "tab:" + TABS[i], TAB_LABELS[i], 28, y, 190, 58, TABS[i].equals(tab), true);
        }
        M2Draw.rect(b, white, 240, 100, 1330, 750, WOOD);
        M2Draw.border(b, white, 240, 100, 1330, 750, BRONZE, 2f);
        switch (tab) {
            case "mall" -> drawMall(b);
            case "bp" -> drawBp(b);
            case "pve" -> drawPve(b);
            case "practice" -> drawPractice(b);
            case "guide" -> drawGuide(b);
            default -> drawGuild(b);
        }
        M2Draw.text(b, fonts.small, "本地仿真数值 · 概率公示与资源口径分离展示 · 不接服务端与真实支付。", 40, 868, M2Draw.MUTED);
        if (toolsOpen) {
            officialPanel(b, 1180, 720, 370, 120);
            btn(b, "pve:win", "模拟胜利结算", 1196, 734, 160, 40, false, true);
            btn(b, "pve:lose", "模拟失败结算", 1368, 734, 174, 40, false, true);
            btn(b, "pve:nextDay", "每日重置", 1196, 782, 160, 40, false, true);
            btn(b, "ops:nextDay", "跨日重置", 1368, 782, 174, 40, false, true);
        }
    }

    private void drawMall(Batch b) {
        title(b, "商城：钜惠商城 / 积惠特卖 / 限时秒杀·道具秒杀 / 先享购 / 庆典商城", 268, 118);
        String[] ids = {"mall_gift_a", "special_a", "flash_a", "item_flash_b", "cele_box"};
        for (int i = 0; i < ids.length; i++) {
            M5ShopOps.ShopItem it = M5ShopOps.findItem(ids[i]);
            float x = 268 + i * 252;
            M2Draw.rect(b, white, x, 176, 236, 150, new Color(0x30 / 255f, 0x24 / 255f, 0x1a / 255f, 1f));
            M2Draw.border(b, white, x, 176, 236, 150, BRONZE, 1f);
            M2Draw.text(b, fonts.body, it.channel(), x + 16, 188, M2Draw.GOLD);
            M2Draw.text(b, fonts.body, "日限购 " + it.dailyLimit() + " · 已购 " + state.dailyBought.getOrDefault(it.id(
                    ), 0), x + 16, 222, M2Draw.TEXT);
            btn(b, "mall:buy:" + it.id(), it.douCost() > 0 ? "黄豆兑换" : ("购 " + it.priceYuan() + "元宝"), x + 18, 268,
                    200, 40, false, true);
        }
        btn(b, "mall:instPay", "先享购付 1 期（600）", 268, 356, 260, 44, false, true);
        btn(b, "mall:instBail", "先享购元宝补齐（不计活动消费）", 546, 356, 330, 44, false, true);
        M2Draw.text(b, fonts.body, "先享购进度 " + state.installmentPaid.getOrDefault("m53_god_box", 0) + "/"
                + M5ShopOps.INSTALLMENT_PERIODS + " · 已付清=" + state.installmentDone.contains("m53_god_box")
                + " · 活动消费计数 " + state.activitySpend, 268, 424, M2Draw.TEXT);
    }

    private void drawBp(Batch b) {
        title(b, "商城与战令（本地仿真） / 月卡 / 荣耀商城入口", 268, 118);
        btn(b, "rc:t1", "本地仿真档1", 268, 172, 200, 44, false, true);
        btn(b, "rc:t2", "本地仿真档2", 486, 172, 200, 44, false, true);
        btn(b, "rc:t3", "本地仿真档3", 704, 172, 200, 44, false, true);
        M2Draw.text(b, fonts.body, "累计仿真入账记录：" + state.simRechargeTotalYuan, 940, 184, M2Draw.GOLD);

        btn(b, "bp:exp", "战令 +350 经验", 268, 244, 200, 44, false, true);
        btn(b, "bp:claim", "领取 3 级战令奖", 486, 244, 200, 44, false, true);
        btn(b, "bp:ex", "战令兑换清单首项", 704, 244, 220, 44, false, true);
        M2Draw.text(b, fonts.body, "战令等级 " + shop.bpLevel() + "（exp=" + state.bpExp + "）· 升级兑换券 " +
                state.upgradeCoupons
                + " · 兑换清单 " + M5ShopOps.BP_EXCHANGE_LIST.size() + " 项", 268, 312, M2Draw.TEXT);

        btn(b, "mc:buy", "开通月卡", 268, 356, 180, 44, false, true);
        btn(b, "mc:claim", "领月卡日奖", 466, 356, 180, 44, false, true);
        btn(b, "mc:ex", "月卡兑换清单", 664, 356, 180, 44, false, true);
        btn(b, "glory:ex", "荣耀商城兑换(50荣耀分)", 862, 356, 280, 44, false, true);
        M2Draw.text(b, fonts.body, "月卡到期日序号 " + state.monthCardExpireDay + " · 已兑清单数 " +
                state.monthExchangeDone.size(), 268, 422, M2Draw.TEXT);
    }

    private void drawPve(Batch b) {
        ui.drawFrameNinePatch(b, "res/assets/newStyleBaseUI/newStyleWindowCommon.atlas",
                "newStyleWindowCommonTitle.png", 268, 108, 780, 38, 30, 8);
        title(b, "PVE 铜雀夺袍（30 级解锁 · 每日 2 次奖励 · 胜利扣次 · 无需道具）", 268, 118);
        TextureRegion sceneBg = pack.region("res/assets/runtime/homebg/pc/SF_zhujiemian_eff_sunrulukang2.png");
        officialPanel(b, 268, 176, 1282, 574);
        // 正式资源与进度栏（调试按钮已移入默认隐藏「测试工具」，0「假」字）
        ui.drawFrameNative(b, "res/assets/baseUI/functionBtn.atlas", "TopFunctionBarBG2.png", 0, 190, 1f);
        M2Draw.textScaled(b, fonts.body, "等级 " + state.playerLevel + "（需≥30） · 剩余奖励次数 "
                + state.pveRewardLeft + "/2 · 总胜场 " + state.pveTotalWins + " · 铜雀袍 "
                + state.items.getOrDefault("pve_pao_reward", 0), 306, 202, M2Draw.GOLD, 0.95f);
        officialTag(b, "本地仿真", 1408, 199, 104, 28, false);

        float[][] nodes = {
                {360f, 580f}, {560f, 420f}, {760f, 580f},
                {960f, 420f}, {1160f, 580f}, {1360f, 420f}};
        String[] names = {"许昌", "官渡", "赤壁", "铜雀台", "邺城", "夺袍"};
        int cleared = Math.min(6, state.pveTotalWins);
        for (int i = 1; i < nodes.length; i++) {
            float x1 = nodes[i - 1][0], y1 = nodes[i - 1][1];
            float x2 = nodes[i][0], y2 = nodes[i][1];
            boolean lit = i <= cleared;
            Color lc = lit ? M2Draw.GOLD : new Color(0.58f, 0.46f, 0.30f, 0.55f);
            M11ThemeWidgets.glowLine(b, white, x1, y1, x2, y2, lit ? 3.2f : 2f, lc);
            if (lit) {
                float u = (float) ((ticks / 60f * 0.35f + i * 0.17f) % 1f);
                M11ThemeWidgets.dotAt(b, white, x1 + (x2 - x1) * u, y1 + (y2 - y1) * u,
                        3.4f, new Color(1f, 0.92f, 0.66f, 0.90f));
            }
        }
        for (int i = 0; i < 6; i++) {
            boolean unlocked = i <= cleared;
            ui.drawFrameNative(b, "res/assets/mode/yjMode.atlas",
                    unlocked ? "newMode_task_normal.png" : "newMode_task_over.png",
                    nodes[i][0] - 50f, nodes[i][1] - 50f, 1f);
            M2Draw.textScaled(b, fonts.small, "第" + (i + 1) + "关·" + names[i],
                    nodes[i][0] - 38f, nodes[i][1] + 54f, unlocked ? M2Draw.GOLD : M2Draw.MUTED, 0.90f);
            TextureRegion node = pack.skinPortrait(Integer.parseInt(RealAssetPack.STATIC_SKIN_IDS[i]));
            if (node != null) {
                float nx = nodes[i][0] - 26f, ny = nodes[i][1] + 68f;
                officialBadge(b, nx, ny, 52f);
                M2Draw.image(b, node, nx + 3, ny + 3, 46, 52);
                if (!unlocked) {
                    b.setColor(0.38f, 0.38f, 0.40f, 0.48f);
                    b.draw(white, nx + 3, M2Draw.H - (ny + 3) - 52, 46, 52);
                    b.setColor(Color.WHITE);
                }
            }
        }
        TextureRegion general = pack.skinPortrait(501202);
        if (general != null) {
            M2Draw.image(b, general, 292, 640, 96, 96);
        }
        TextureRegion rewardArt = pack.skinPortrait(600701);
        if (rewardArt != null) {
            M2Draw.image(b, rewardArt, 1408, 640, 96, 96);
        }
        if (state.pveTotalWins > 0) {
            // V5：移出第 5 关节点缩略图区域，避免九宫格透明中心透出节点图造成文字重叠
            officialPanel(b, 268, 750, 420, 66);
            M2Draw.text(b, fonts.title, "铜雀夺袍 · 胜利结算", 288, 767, M2Draw.GOLD);
        }
    }

    private void drawPractice(Batch b) {
        title(b, "武将练习（6.5.1：7 级解锁 · vs 3 AI 4人2v2 · 数据隔离无奖励）", 268, 118);
        btn(b, "pr:cfg", "设置下局 4 将与 30s", 268, 172, 240, 44, false, true);
        btn(b, "pr:start", "开始练习局", 526, 172, 200, 44, false, true);
        btn(b, "pr:swap", "首轮换手牌（免费无限）", 744, 172, 260, 44, false, true);
        btn(b, "pr:exit", "随时退出/结算", 1022, 172, 220, 44, false, true);
        M2Draw.text(b, fonts.body, "本局 4 将：" + String.join(",", state.practiceGenerals) + " · 出牌 "
                + state.practiceTimeSec + "s · 换手 " + state.practiceHandSwaps + " 次 · 对局中=" + state.practiceInGame,
                268, 242, M2Draw.GOLD);
        M2Draw.wrapped(b, fonts.body, "数据隔离确认：战绩胜场 " + state.playerWins + "、段位积分 " + state.rankPoints
                + "、任务进度 " + state.taskProgress + " 与假资产均不因练习改变。",
                268, 288, 1220, 2, M2Draw.TEXT, 1f);
    }

    private void drawGuide(Batch b) {
        title(b, "武将图鉴（五品质/性别/标签/攻略/列传神势力筛选 + 界限形态切换）", 268, 118);
        String[] qs = {"全部", "普通", "稀有", "史诗", "传说", "限定"};
        for (int i = 0; i < qs.length; i++) {
            String q = qs[i];
            btn(b, "guide:q:" + q, q, 268 + i * 132, 168, 118, 38, (q.equals("全部") ? selectedQuality.isEmpty() :
                    q.equals(selectedQuality)), true);
        }
        btn(b, "guide:god", "神势力+列传", 1060, 168, 180, 38, false, true);
        List<M5PlayModesOps.GuideEntry> list = selectedQuality.isEmpty()
                ? modes.filterGuides(null, null, null, null, false, false)
                : modes.filterGuides(selectedQuality, null, null, null, false, false);
        for (int i = 0; i < Math.min(list.size(), 5); i++) {
            var g = list.get(i);
            float x = 268 + i * 252;
            M2Draw.rect(b, white, x, 224, 236, 210, new Color(0x28 / 255f, 0x1e / 255f, 0x15 / 255f, 1f));
            M2Draw.border(b, white, x, 224, 236, 210, BRONZE, 1.5f);
            M2Draw.text(b, fonts.title, (modes.isJieForm(g.id()) ? "界" : "") + g.name(), x + 20, 240, M2Draw.GOLD);
            M2Draw.text(b, fonts.body, g.quality() + " · " + g.gender() + " · " + g.country(), x + 16, 290,
                    M2Draw.TEXT);
            btn(b, "guide:jie:" + g.id(), g.hasJieForm() ? "切换形态" : "无界限形态", x + 28, 370, 180, 38, modes.isJieForm(
                    g.id()), g.hasJieForm());
        }
        btn(b, "guide:wei", "威系列攻略筛选", 268, 466, 200, 40, false, true);
        M2Draw.text(b, fonts.body, "当前筛选结果 " + list.size() + " 条（全样本 " + M5PlayModesOps.GUIDE_SAMPLE.size() +
                " 条）", 490, 476, M2Draw.TEXT);
    }

    private void drawGuild(Batch b) {
        title(b, "公会重置与商店「已拥有」标识 / 包裹金票跳转", 268, 118);
        btn(b, "gd:reset", "公会界面重置", 268, 180, 200, 46, false, true);
        btn(b, "gd:buy", "购买公会商品 gp_a", 486, 180, 240, 46, false, true);
        M2Draw.text(b, fonts.body, "gp_a 角标：[" + modes.guildShopBadge("gp_a") + "]", 750, 192, M2Draw.GOLD);
        btn(b, "bag:gold", "包裹金票跳转兑换界面", 268, 256, 260, 46, false, true);
        M2Draw.text(b, fonts.body, "金票剩余 " + state.goldTickets + " · 跳转目标=" + modes.bagGoldTicketTarget(), 550,
                268, M2Draw.TEXT);
    }

    private void title(Batch b, String s, float x, float y) {
        M2Draw.text(b, fonts.title, s, x, y, M2Draw.GOLD);
        M2Draw.rect(b, white, x, y + 38, 800, 1.5f, BRONZE);
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) { host.closeM2(); return; }
        if (id.startsWith("tab:")) { tab = id.substring(4); status = "切换 " + tab; persist(); return; }
        if ("tools:toggle".equals(id)) { toolsOpen = !toolsOpen; return; }
        if ("ops:nextDay".equals(id)) { shop.nextDay(); modes.pveFinish(false); state.pveRewardLeft = 2; status =
                "已跨日重置限购与 PVE 次数"; }
        else if (id.startsWith("mall:buy:")) { status = shop.buyShopItem(id.substring(9)) ? "商城购买成功" :
                "购买拒绝（限购或余额）"; }
        else if ("mall:instPay".equals(id)) { shop.payInstallment("m53_god_box"); status = "先享购支付一期"; }
        else if ("mall:instBail".equals(id)) { shop.bailOutInstallment("m53_god_box"); status = "先享购已补齐交付"; }
        else if (id.startsWith("rc:t")) { shop.mockRecharge(Integer.parseInt(id.substring(4))); status =
                "本地仿真入账完成（仅元宝）"; }
        else if ("bp:exp".equals(id)) { shop.addBpExp(350); status = "战令经验 +350"; }
        else if ("bp:claim".equals(id)) { status = shop.claimBpReward(3) ? "战令奖励已领" : "战令奖励不可重复领取"; }
        else if ("bp:ex".equals(id)) { status = shop.exchangeBpHero(M5ShopOps.BP_EXCHANGE_LIST.get(0)) ? "战令兑换成功" :
                "券不足或已兑换"; }
        else if ("mc:buy".equals(id)) { status = shop.buyMonthCard() ? "假月卡已开通" : "开通失败"; }
        else if ("mc:claim".equals(id)) { status = shop.claimMonthCardDaily() ? "月卡日奖已领" : "今日已领或未开通"; }
        else if ("mc:ex".equals(id)) { status = shop.exchangeMonthList(M5ShopOps.MONTH_EXCHANGE_LIST.get(
                0)) ? "月卡清单兑换成功" : "已兑换"; }
        else if ("glory:ex".equals(id)) { status = shop.exchangeGlory("hub_glory_a", 50L) ? "荣耀商城兑换成功" :
                "荣耀分不足或已拥有"; }
        else if ("pve:win".equals(id)) { status = modes.pveFinish(true); }
        else if ("pve:lose".equals(id)) { status = modes.pveFinish(false); }
        else if ("pve:nextDay".equals(id)) { shop.nextDay(); state.pveRewardLeft = 2; status = "PVE 奖励次数重置为 2"; }
        else if ("pr:cfg".equals(id)) { modes.setPracticeConfig(List.of("pa", "pb", "pc", "pd"), 30); status =
                "练习设置已暂存（下局生效）"; }
        else if ("pr:start".equals(id)) { status = modes.startPracticeRound() ? "练习开局成功" : "开局失败（等级或重复将）"; }
        else if ("pr:swap".equals(id)) { status = modes.swapFirstRoundHand() ? "首轮换手成功（未耗手气卡）" : "当前不可换手"; }
        else if ("pr:exit".equals(id)) { modes.settlePracticeRound(true); status = "练习退出/结算完成（数据隔离无奖励）"; }
        else if (id.startsWith("guide:q:")) { String q = id.substring(8); selectedQuality = "全部".equals(q) ? "" : q; }
        else if ("guide:god".equals(id)) { selectedQuality = "限定"; }
        else if ("guide:wei".equals(id)) { status = "威系列攻略可筛选数量 " + modes.filterGuides(null, null, null, null,
                true, false).size(); }
        else if (id.startsWith("guide:jie:")) { modes.toggleJieForm(id.substring(10)); }
        else if ("gd:reset".equals(id)) { modes.resetGuildUi(); status = "公会界面已重置"; }
        else if ("gd:buy".equals(id)) { modes.buyGuildShopItem("gp_a"); status = "公会商品处理完成"; }
        else if ("bag:gold".equals(id)) { status = "金票跳转到 " + modes.bagGoldTicketTarget(); }
        persist();
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoT++;
        if (autoT == 1) { onButton("tab:mall"); onButton("mall:buy:mall_gift_a"); onButton(
                "mall:instPay"); onButton("mall:instBail"); }
        if (autoT == 3) { onButton("tab:bp"); onButton("rc:t1"); onButton("bp:exp"); onButton("bp:claim"); onButton(
                "mc:buy"); onButton("mc:claim"); }
        if (autoT == 5) { onButton("tab:pve"); onButton("pve:win"); }
        if (autoT == 7) {
            onButton("tab:practice");
            String guardBefore = state.isolatedGuardTrace();
            onButton("pr:cfg"); onButton("pr:start"); onButton("pr:swap"); onButton("pr:exit");
            checks.put("practiceIsolated", String.valueOf(guardBefore.equals(state.isolatedGuardTrace())));
        }
        if (autoT == 9) { shot("01_m53_practice_ui.png"); screenshots.add("01_m53_practice_ui.png"); onButton(
                "tab:guide"); onButton("guide:q:传说"); }
        if (autoT == 11) {
            shot("02_m53_guide_wood.png"); screenshots.add("02_m53_guide_wood.png");
            onButton("tab:guild"); onButton("gd:reset"); onButton("gd:buy");
            checks.put("guildOwnedBadge", modes.guildShopBadge("gp_a"));
            checks.put("pveLeftAfterOneWin", String.valueOf(state.pveRewardLeft));
            persist();
            checks.put("persistTraceMatch", String.valueOf(state.stateTrace()
                    .equals(M5ShopStateStore.load(stateFile, 1L, 1).stateTrace())));
        }
        if (autoT == 13) {
            boolean ok = Boolean.parseBoolean(checks.get("practiceIsolated"))
                    && "已拥有".equals(checks.get("guildOwnedBadge"))
                    && "1".equals(checks.get("pveLeftAfterOneWin"))
                    && Boolean.parseBoolean(checks.get("persistTraceMatch"));
            lastMetrics = baseResult(ok);
            lastMetrics.put("pageTitle", "M5-3 商城/PVE/练习/图鉴离线仿真");
            lastMetrics.put("checks", checks);
            lastMetrics.put("screenshots", screenshots);
            return lastMetrics;
        }
        return null;
    }
}
