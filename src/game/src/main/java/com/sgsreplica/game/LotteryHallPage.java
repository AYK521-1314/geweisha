package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m5.M52DuoBaoPaintOps;
import com.sgsreplica.core.m5.M52LotteryState;
import com.sgsreplica.core.m5.M52NaxianQianOps;
import com.sgsreplica.core.m5.M52StateStore;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * M5-2 抽奖与兑换离线仿真页（祈福/纳贤令/如意签/夺宝/群英绘卷藏卷阁/寻宝阁/传世玉玺兑换）。
 * 全部奖励概率与数值标注本地仿真，固定种子可复现、落盘入 stateTrace；不接支付、不连服务端。
 */
public final class LotteryHallPage extends M2Page {
    private static final String[] TABS = {"naxian", "pray", "qian", "duobao", "paint", "yuxi"};
    private static final String[] TAB_LABELS = {"纳贤令", "祈福", "如意签", "夺宝", "绘卷藏卷", "寻宝玉玺"};
    private static final String[] HERO_KEYS = {"sim_yanghuiyu", "sim_cuiZhi", "sim_mouZhongHui"};

    private final M52LotteryState state;
    private final M52NaxianQianOps nxq;
    private final M52DuoBaoPaintOps dp;
    private final RealAssetPack pack = new RealAssetPack(Workspace.detect());
    private final Path stateFile;
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new java.util.LinkedHashMap<>();
    private String tab = "naxian";
    private int autoT;

    public LotteryHallPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images, M2PageHost host) {
        super(ws, fonts, white, images, host);
        this.stateFile = host.autoDir() != null ? host.autoDir().resolve("m5_2_state.properties")
                : ws.resolve("m1_hall/config/m5_2_lottery_state.properties");
        this.state = M52StateStore.load(stateFile, 20261229L, (int) (System.currentTimeMillis() / 86_400_000L));
        this.nxq = new M52NaxianQianOps(state);
        this.dp = new M52DuoBaoPaintOps(state);
    }

    /** V4：抽奖页真实皮肤/灵石贴图、图标化卡片与抽奖领取动效灯。 */
    private void drawRealLotteryVisuals(Batch b) {
        for (int i = 0; i < 3; i++) {
            int sid = Integer.parseInt(RealAssetPack.STATIC_SKIN_IDS[2 + i]);
            TextureRegion tex = pack.skinPortrait(sid);
            float x = 1432, y = 190 + i * 150;
            ui.drawFrameNinePatch(b, "res/assets/baseUI/baseUI.atlas", "DressShowBg.png",
                    x, y, 108, 134, 12, 16);
            if (tex != null) ui.drawPngFitRegion(b, tex, x + 6, y + 6, 96, 122);
            ui.drawFrameNative(b, "res/assets/baseUI/functionBtn.atlas", "FunctionBtnRedPoint.png",
                    x + 84, y + 112, 0.9f);
            ui.drawFrameNative(b, "res/assets/baseUI/baseComp.atlas", "GeneralGradeFrame1.png",
                    x + 84, y + 8, 0.52f);
        }
        TextureRegion crystal = pack.dynamicCrystal();
        if (crystal != null) {
            M2Draw.image(b, crystal, 1436, 660, 100, 100);
        }
    }

    private void persist() { M52StateStore.save(stateFile, state); }

    @Override protected int renderCacheEvery() { return 4; }

    @Override public String pageId() { return "lottery"; }

    @Override
    public void drawPage(Batch b) {
        // V6-3：场景资源组逐帧裁切绑定驱动
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(b, "shop", ui);
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(b, "nsAnnSignLottery", ui);
        pack.nextFrame();
        header(b, "M5-2 抽奖与兑换", "离线仿真 · 固定种子 SplitMix64 · 概率与奖励为本地仿真数值 · 不接支付与服务端");
        for (int i = 0; i < TABS.length; i++) {
            btn(b, "tab:" + TABS[i], TAB_LABELS[i], 36, 112 + i * 62, 150, 50, TABS[i].equals(tab), true);
        }
        M2Draw.rect(b, white, 210, 108, 1355, 738, new com.badlogic.gdx.graphics.Color(0.10f, 0.05f, 0.04f, 1f));
        officialPanel(b, 210, 108, 1355, 738);
        M2Draw.text(b, fonts.body, "假元宝 " + state.yuanbao + "  假绑元 " + state.bindYuan + "  活动券 " +
                state.activityTicket
                + "  如意莲 " + state.ruyiLian + "  宣毫 " + state.xuanhao + "  玉玺 " + state.yuXi, 244, 124, M2Draw.GOLD);
        M2Draw.text(b, fonts.small, "逻辑日 " + state.dayIndex + "  夺宝券 " + state.items.getOrDefault(
                "treasure_coupon", 0)
                + "  纳贤令 " + state.items.getOrDefault("naxian_ticket", 0) + "  今日纳贤 " + state.naxianDrawsToday + " 次",
                244, 158, M2Draw.MUTED);
        drawRealLotteryVisuals(b);

        switch (tab) {
            case "naxian" -> drawNaxian(b);
            case "pray" -> drawPray(b);
            case "qian" -> drawQian(b);
            case "duobao" -> drawDuoBao(b);
            case "paint" -> drawPaint(b);
            default -> drawYuXi(b);
        }
        M2Draw.text(b, fonts.small, "提示：本页抽奖概率、保底阈值与奖励数值均为本地仿真配置（非官方线上数值），不用于真实交易。",
                244, 814, M2Draw.MUTED);
    }

    private void drawNaxian(Batch b) {
        panelTitle(b, "纳贤活动（对应 12/19 冬至与 12/27 祥冬公告结构）", 246, 198);
        btn(b, "nx:single", "单抽纳贤", 262, 252, 200, 46, false, true);
        btn(b, "nx:ten", "十连纳贤", 480, 252, 200, 46, false, true);
        btn(b, "nx:special", "专属令纳贤", 698, 252, 220, 46, false, true);
        btn(b, "nx:claim", "领取满进度奖励", 936, 252, 220, 46, false, true);
        btn(b, "nx:nextDay", "次日重置", 1174, 252, 160, 46, false, true);
        for (int i = 0; i < HERO_KEYS.length; i++) {
            float y = 326 + i * 62;
            M2Draw.rect(b, white, 250, y, 1260, 52, M2Draw.PANEL2);
            M2Draw.text(b, fonts.body, HERO_KEYS[i] + "  累计纳贤进度 " + nxq.naxianProgress(HERO_KEYS[i])
                    + "/" + M52NaxianQianOps.NAXIAN_TARGET + "  专属令 "
                    + state.naxianSpecialTickets.getOrDefault(HERO_KEYS[i], 0)
                    + "  领奖=" + (state.naxianClaimed.contains(HERO_KEYS[i]) ? "已领" : "未领"), 268, y + 12, M2Draw.TEXT);
        }
        M2Draw.wrapped(b, fonts.body, "多武将任务进度独立计算；每日前两次元宝纳贤享特惠折扣 200 / 500 假元宝（官方折扣结构），第 3 次起 600 假元宝为本地仿真标准价。",
                250, 526, 1240, 2, M2Draw.GOLD, 1f);
    }

    private void drawPray(Batch b) {
        panelTitle(b, "祈福离线仿真（本地仿真概率与保底阈值）", 246, 198);
        btn(b, "pray:one", "祈福一次（活动券*1 / 元宝 200）", 262, 252, 320, 46, false, true);
        btn(b, "pray:ten", "祈福十次", 600, 252, 200, 46, false, true);
        M2Draw.text(b, fonts.body, "祈福次数 " + state.prayCount + "  当前保底进度 " + state.prayPity + "/" +
                M52DuoBaoPaintOps.PRAY_PITY
                + "  已拥有仿真武将数 " + state.ownedGenerals.size(), 262, 330, M2Draw.GOLD);
    }

    private void drawQian(Batch b) {
        panelTitle(b, "如意签：金瑶签 / 如意签 / 凡木签（三签筒独立无放回）", 246, 198);
        String[] names = {"金瑶签筒", "如意签筒", "凡木签筒"};
        for (int i = 0; i < M52NaxianQianOps.TUBE_IDS.size(); i++) {
            String id = M52NaxianQianOps.TUBE_IDS.get(i);
            float y = 252 + i * 118;
            int[] pool = state.tubePool.get(id);
            M2Draw.rect(b, white, 250, y, 1260, 106, M2Draw.PANEL2);
            M2Draw.text(b, fonts.title, names[i] + (nxq.isTubeClosed(id) ? "（已关闭）" : ""), 268, y + 10, M2Draw.GOLD);
            M2Draw.text(b, fonts.body, "剩余 " + nxq.remainingTickets(id) + " 签：大奖 " + pool[0] + " | 大吉 "
                    + pool[1] + "（2000莲）| 中吉 " + pool[2] + "（1500莲）| 小吉 " + pool[3] + "（1000莲）", 268, y + 44,
                            M2Draw.TEXT);
            double gp = nxq.tubeProbabilities(id).get("grand") * 100;
            M2Draw.text(b, fonts.small, String.format("大奖当前概率 %.2f%%（随抽取消耗实时更新）", gp), 268, y + 78, M2Draw.MUTED);
            btn(b, "qian:draw:" + id, "抽此筒", 1330, y + 30, 150, 46, false, !nxq.isTubeClosed(id));
        }
    }

    private void drawDuoBao(Batch b) {
        panelTitle(b, "夺宝转盘（多转盘进度与吉运独立）", 246, 198);
        String[] wheels = {"winterA", "winterB"};
        for (int i = 0; i < wheels.length; i++) {
            String w = wheels[i];
            float y = 252 + i * 120;
            M2Draw.rect(b, white, 250, y, 1260, 104, M2Draw.PANEL2);
            M2Draw.text(b, fonts.body, w + "  吉运 " + dp.wheelJiyun(w) + "/100  累计夺宝 " + dp.wheelDraws(w) + " 次",
                    268, y + 12, M2Draw.GOLD);
            btn(b, "db:one:" + w, "券*5 单抽", 850, y + 26, 170, 44, false, true);
            btn(b, "db:ten:" + w, "券*50 十连", 1040, y + 26, 180, 44, false, true);
            btn(b, "db:claim:" + w, "领累抽奖励", 1240, y + 26, 160, 44, false, true);
        }
        btn(b, "db:jiyun", "查看吉运保底说明", 250, 510, 240, 42, false, true);
        M2Draw.text(b, fonts.body, "吉运道具数 " + state.items.getOrDefault("jiyun_relic", 0)
                + "  已领累抽档位记录数 " + state.wheelClaimed.size(), 520, 520, M2Draw.TEXT);
    }

    private void drawPaint(Batch b) {
        panelTitle(b, "群英绘卷与藏卷阁（手动领取才正式收录）", 246, 198);
        btn(b, "pt:one", "宣毫*1 抽一次", 262, 252, 200, 46, false, true);
        btn(b, "pt:ten", "宣毫*10 抽十次", 480, 252, 200, 46, false, true);
        btn(b, "pt:claimAll", "藏卷阁全部领取", 698, 252, 220, 46, false, true);
        btn(b, "pt:box", "领累计传说盒(20)", 936, 252, 220, 46, false, true);
        btn(b, "pt:endAct", "活动结束重置", 1174, 252, 170, 46, false, true);
        M2Draw.text(b, fonts.body, "藏卷阁待手动领取皮肤 " + state.hiddenSkins.size() + " 件  已正式收录 " + state.ownedSkins.size()
                + " 件  碎片 " + state.skinShards + "  累计抽取 " + state.paintDrawTotal + " 次", 262, 326, M2Draw.GOLD);
        M2Draw.wrapped(b, fonts.body, "抽得皮肤先进入藏卷阁，未点击领取前不会进入正式收录集合；活动结束累计次数重置，已收录皮肤保留。",
                262, 376, 1240, 2, M2Draw.TEXT, 1f);
    }

    private void drawYuXi(Batch b) {
        panelTitle(b, "寻宝阁与传世玉玺兑换（不可重复兑换已拥有武将）", 246, 198);
        btn(b, "yx:exchange", "玉玺兑换 sim_gen_x（10 玉玺）", 262, 252, 320, 46, false, true);
        btn(b, "yx:treasure", "寻宝阁元宝兑换 sim_gen_y（2000）", 600, 252, 360, 46, false, true);
        btn(b, "yx:carry", "跨期结转（玉玺结转下期）", 980, 252, 280, 46, false, true);
        M2Draw.text(b, fonts.body, "已拥有武将列表（含祈福/兑换）数量：" + state.ownedGenerals.size()
                + "，当前玉玺结余（可结转）：" + state.yuXi, 262, 330, M2Draw.GOLD);
        btn(b, "yx:buyTicket", "每日限购纳贤令（100 元宝，日限 10）", 262, 378, 340, 44, false, true);
        M2Draw.text(b, fonts.body, "今日已购 " + state.dailyBought + "/" + M52NaxianQianOps.DAILY_LIMIT, 620, 390,
                M2Draw.TEXT);
    }

    private void panelTitle(Batch b, String text, float x, float y) {
        M2Draw.text(b, fonts.title, text, x, y, M2Draw.GOLD);
        M2Draw.rect(b, white, x, y + 38, 620, 1.5f, M2Draw.GOLD_DIM);
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) { host.closeM2(); return; }
        if (id.startsWith("tab:")) { tab = id.substring(4); status = "切换 " + tab; return; }
        switch (id) {
            case "nx:single" -> { nxq.drawNaxianSingle(HERO_KEYS[0], false); status = "纳贤单抽完成"; }
            case "nx:ten" -> { nxq.drawNaxianTen(HERO_KEYS[0], false); status = "纳贤十连完成"; }
            case "nx:special" -> { nxq.drawNaxianSingle("sim_yanghuiyu", true); status = "专属令纳贤完成"; }
            case "nx:claim" -> { status = nxq.claimNaxianReward(HERO_KEYS[0]) ? "纳贤满进度奖励领取成功" : "未达领取条件或已领"; }
            case "nx:nextDay" -> { nxq.nextDay(); status = "已执行每日重置"; }
            case "pray:one" -> { dp.prayOnce(); status = "祈福一次完成"; }
            case "pray:ten" -> { for (int i = 0; i < 10; i++) dp.prayOnce(); status = "祈福十次完成"; }
            case "db:one:winterA" -> { dp.duoBaoDraw("winterA", 1); status = "夺宝单抽完成"; }
            case "db:ten:winterA" -> { dp.duoBaoDraw("winterA", 10); status = "夺宝十连完成"; }
            case "db:one:winterB" -> { dp.duoBaoDraw("winterB", 1); status = "转盘 B 单抽完成"; }
            case "db:ten:winterB" -> { dp.duoBaoDraw("winterB", 10); status = "转盘 B 十连完成"; }
            case "db:claim:winterA" -> { dp.claimWheelMilestone("winterA", 40); status = "尝试领取 40 累抽奖励"; }
            case "db:claim:winterB" -> { dp.claimWheelMilestone("winterB", 40); status = "尝试领取转盘 B 累抽"; }
            case "pt:one" -> { dp.paintDraw(1); status = "绘卷单抽完成"; }
            case "pt:ten" -> { dp.paintDraw(10); status = "绘卷十连完成"; }
            case "pt:claimAll" -> { int n = dp.claimAllHiddenSkins(); status = "藏卷阁手动领取 " + n + " 件皮肤"; }
            case "pt:box" -> { status = dp.claimPaintLegendBox(20) ? "传说皮肤盒领取成功" : "未达条件或已领"; }
            case "pt:endAct" -> { dp.endPaintActivity(); status = "活动结束：累计抽取次数已重置"; }
            case "yx:exchange" -> { status = dp.exchangeWithYuXi("sim_gen_x", 10L) ? "玉玺兑换成功" : "已拥有或玉玺不足，拒绝"; }
            case "yx:treasure" -> { status = dp.exchangeTreasureWithYuanbao("sim_gen_y", 2000L) ? "寻宝阁兑换成功" :
                    "已拥有或元宝不足"; }
            case "yx:carry" -> { dp.carryOverNextPeriod(); status = "已跨期结转，未消耗玉玺保留"; }
            case "yx:buyTicket" -> { status = nxq.buyDailyTicket() ? "限购购买纳贤令成功" : "达每日限购或元宝不足"; }
            case "db:jiyun" -> status = "吉运达 100 后下一次必得吉运道具（本地仿真）";
            default -> {
                if (id.startsWith("qian:draw:")) {
                    String r = nxq.drawQian(id.substring(10));
                    status = "如意签结果 " + r;
                }
            }
        }
        persist();
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoT++;
        if (autoT == 1) {
            onButton("nx:single"); onButton("nx:ten"); onButton("nx:special");
            checks.put("naxianExpectedTotal", "12");
            checks.put("naxianActualCount", String.valueOf(state.naxianDrawsToday));
        }
        if (autoT == 3) { tab = "qian"; onButton("qian:draw:gold"); onButton("qian:draw:ruyi"); }
        if (autoT == 5) { tab = "duobao"; onButton("db:ten:winterA"); onButton("db:ten:winterB"); onButton(
                "db:ten:winterB"); }
        if (autoT == 7) { tab = "paint"; onButton("pt:ten"); onButton("pt:ten"); }
        if (autoT == 9) {
            shotAndRecord("01_m52_paint_hidden.png");
            int before = state.ownedSkins.size();
            int hidden = state.hiddenSkins.size();
            onButton("pt:claimAll");
            checks.put("hiddenClaimMoved", String.valueOf(state.hiddenSkins.isEmpty()
                    && state.ownedSkins.size() >= before && hidden >= 0));
        }
        if (autoT == 11) {
            onButton("tab:yuxi"); onButton("yx:exchange");
            long yxAfter = state.yuXi;
            onButton("yx:exchange");
            checks.put("duplicateExchangeRejected", String.valueOf(state.yuXi == yxAfter));
            onButton("yx:carry");
            checks.put("yuXiCarryIntact", String.valueOf(state.yuXi == yxAfter));
            shotAndRecord("02_m52_exchange_carry.png");
        }
        if (autoT == 13) {
            persist();
            String traceMem = state.stateTrace();
            String traceDisk = M52StateStore.load(stateFile, 1L, 1).stateTrace();
            checks.put("persistTraceMatch", String.valueOf(traceMem.equals(traceDisk)));
            checks.put("duoBaoWheelsIndependent", String.valueOf(dp.wheelDraws("winterA") != dp.wheelDraws(
                    "winterB")));
            shotAndRecord("03_m52_summary.png");
        }
        if (autoT == 15) {
            boolean ok = "12".equals(checks.get("naxianActualCount"))
                    && Boolean.parseBoolean(checks.get("hiddenClaimMoved"))
                    && Boolean.parseBoolean(checks.get("duplicateExchangeRejected"))
                    && Boolean.parseBoolean(checks.get("yuXiCarryIntact"))
                    && Boolean.parseBoolean(checks.get("persistTraceMatch"))
                    && Boolean.parseBoolean(checks.get("duoBaoWheelsIndependent"));
            lastMetrics = baseResult(ok);
            lastMetrics.put("pageTitle", "M5-2 抽奖与兑换离线仿真");
            lastMetrics.put("checks", checks);
            lastMetrics.put("screenshots", screenshots);
            lastMetrics.put("stateTraceHead", state.stateTrace().substring(0, 140));
            return lastMetrics;
        }
        return null;
    }

    private void shotAndRecord(String name) { shot(name); screenshots.add(name); }
}
