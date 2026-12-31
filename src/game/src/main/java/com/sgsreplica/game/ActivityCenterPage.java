package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m5.LobbyOpsEngine;
import com.sgsreplica.core.m5.LobbySimState;
import com.sgsreplica.core.m5.LobbyStateStore;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * M5-1 大厅运营页：活动中心 / 签到登录福利 / 公告（NSActivityHallScene + NSActivityRoomScene 离线对应）。
 * 全部状态为本地离线仿真（假货币/假道具、固定种子 PRNG），持久化至独立本地 properties 文件，不入真实支付与服务端。
 */
public final class ActivityCenterPage extends M2Page {
    private static final List<String> NOTICE_IDS = List.of("notice-20261219-winter", "notice-20261227-xiangdong",
            "notice-m51-offline");
    private static final List<String> NOTICE_TITLES = List.of(
            "12.19-12.26 冬至活动（离线索引）", "12.27-12.31 祥冬活动（离线索引）", "M5-1 离线大厅运营公告");
    private static final String SIGNIN_RES_DIR = "assets/m5/res/assets/runtime/window/activity/signin/";

    private final LobbyOpsEngine engine;
    private final Path stateFile;
    private final boolean autoRun;
    private final List<TextureRegion> icons = new ArrayList<>();
    private final List<Texture> ownedTextures = new ArrayList<>();
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new java.util.LinkedHashMap<>();
    private String tab = "activity";
    private int autoT;
    private boolean sameDayRejected;
    private boolean milestoneDupRejected;

    public ActivityCenterPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
            M2PageHost host) {
        super(ws, fonts, white, images, host);
        this.autoRun = host.autoDir() != null;
        this.stateFile = autoRun ? host.autoDir().resolve("m5_1_state.properties")
                : ws.resolve("m1_hall/config/m5_1_lobby_state.properties");
        long epochDay = System.currentTimeMillis() / 86_400_000L;
        LobbySimState st = LobbyStateStore.load(stateFile, 20261229L, (int) epochDay);
        this.engine = new LobbyOpsEngine(st);
        loadSigninIcons();
    }

    private void loadSigninIcons() {
        Path dir = ws.resolve(SIGNIN_RES_DIR);
        if (!Files.isDirectory(dir)) return;
        try (var stream = Files.list(dir)) {
            List<Path> pngs = stream.filter(p -> p.getFileName().toString().endsWith(".png")).sorted().limit(
                    7).toList();
            for (Path p : pngs) {
                Texture t = new Texture(Gdx.files.absolute(p.toString()));
                ownedTextures.add(t);
                icons.add(new TextureRegion(t));
            }
        } catch (Exception ignored) {
            // 图标非业务关键，缺失时仅文字展示
        }
    }

    private void persist() { LobbyStateStore.save(stateFile, engine.state()); }

    @Override public String pageId() { return "activity"; }

    @Override
    public void drawPage(Batch b) {
        header(b, "活动中心", "M5-1 离线运营仿真 · 假货币/假道具 · 固定种子可复现 · 不接支付与服务端");
        btn(b, "tab:activity", "活动中心", 36, 112, 150, 52, "activity".equals(tab), true);
        btn(b, "tab:signin", "签到福利", 36, 174, 150, 52, "signin".equals(tab), true);
        btn(b, "tab:notice", "公告", 36, 236, 150, 52, "notice".equals(tab), true);

        M2Draw.rect(b, white, 210, 108, 1355, 738, new com.badlogic.gdx.graphics.Color(0.10f, 0.05f, 0.04f, 1f));
        officialPanel(b, 210, 108, 1355, 738);
        LobbySimState s = engine.state();
        M2Draw.text(b, fonts.body, "假元宝 " + s.yuanbao + "  假绑元 " + s.bindYuan + "  活动券 " + s.activityTicket
                + "  累计登录 " + s.totalLoginDays + " 天  逻辑日 " + s.dayIndex, 244, 126, M2Draw.GOLD);

        if ("activity".equals(tab)) drawActivityTab(b);
        else if ("signin".equals(tab)) drawSigninTab(b);
        else drawNoticeTab(b);
    }

    private void drawActivityTab(Batch b) {
        panelTitle(b, "活动总览（对应 NSActivityHallScene:253180）", 246, 180);
        btn(b, "act:toggle", engine.isActivityOpen() ? "活动面板：开启中（点击关闭）" : "活动面板：已关闭（点击开启）",
                262, 232, 360, 46, engine.isActivityOpen(), true);
        btn(b, "act:drawCoupon", "抽取假活动券（固定种子）", 646, 232, 300, 46, false, true);
        btn(b, "act:nextDay", "推进下一逻辑日（每日重置）", 966, 232, 300, 46, false, true);
        btn(b, "act:toSignin", "前往签到登录福利", 262, 296, 280, 44, false, true);
        btn(b, "act:toNotice", "前往公告", 560, 296, 200, 44, false, true);

        M2Draw.rect(b, white, 244, 366, 1280, 430, M2Draw.PANEL2);
        M2Draw.text(b, fonts.title, "签到与登录福利预览", 268, 384, M2Draw.GOLD);
        M2Draw.wrapped(b, fonts.body,
                "本页为 M5-1 离线仿真：假货币、假道具、签到、每日重置与累计登录奖励全部落盘本地并纳入 stateTrace，不连接服务端、不发生真实充值。上方按需拉取的官方签到图标共 "
                        + icons.size() + " 张已加载（全部 21 条 signin 子集已落盘并通过 CRC32 校验）。",
                268, 432, 1220, 4, M2Draw.TEXT, 1f);
        drawIconStrip(b, 268, 536);
        M2Draw.wrapped(b, fonts.small, "stateTrace 摘要：" + shorten(engine.state().stateTrace(), 150),
                268, 744, 1220, 2, M2Draw.MUTED, 1f);
    }

    private void drawSigninTab(Batch b) {
        panelTitle(b, "签到登录福利（离线累计与每日重置）", 246, 180);
        LobbySimState s = engine.state();
        for (int i = 0; i < 7; i++) {
            float x = 250 + i * 180;
            M2Draw.rect(b, white, x, 230, 166, 120, M2Draw.PANEL2);
            M2Draw.border(b, white, x, 230, 166, 120, M2Draw.GOLD_DIM, 1f);
            M2Draw.text(b, fonts.body, "第 " + (i + 1) + " 天", x + 42, 242, M2Draw.GOLD);
            if (i < icons.size()) M2Draw.image(b, icons.get(i), x + 53, 276, 60, 52);
        }
        btn(b, "sign:do", engine.signedToday() ? "今日已签到" : "今日签到", 262, 372, 220, 46, engine.signedToday(), true);
        btn(b, "sign:nextDay", "模拟次日重置", 502, 372, 200, 46, false, true);
        for (int m : LobbyOpsEngine.MILESTONES) {
            int idx = LobbyOpsEngine.MILESTONES.indexOf(m);
            boolean claimed = s.claimedMilestones.contains(m);
            btn(b, "sign:mile:" + m, "累计 " + m + " 天奖励" + (claimed ? "(已领)" : ""),
                    740 + idx * 260, 372, 240, 46, claimed, s.totalLoginDays >= m);
        }
        M2Draw.text(b, fonts.body, "今日状态：" + (engine.signedToday() ? "已签到" : "未签到")
                + " · 累计登录 " + s.totalLoginDays + " 天", 262, 448, M2Draw.GOLD);
        drawIconStrip(b, 262, 492);
        M2Draw.wrapped(b, fonts.body,
                "奖励说明：签到与累计奖励数值为本地离线仿真配置（假货币/假道具，非官方线上奖励数值，不冒充官方配置）。领取状态全部本地落盘并纳入 stateTrace。",
                262, 666, 1240, 3, M2Draw.MUTED, 1f);
    }

    private void drawNoticeTab(Batch b) {
        panelTitle(b, "官方活动公告索引与本地已读状态（NSActivityRoomScene:467082 对应）", 246, 180);
        for (int i = 0; i < NOTICE_IDS.size(); i++) {
            String id = NOTICE_IDS.get(i);
            float y = 232 + i * 74;
            M2Draw.rect(b, white, 250, y, 1250, 64, M2Draw.PANEL2);
            M2Draw.text(b, fonts.body, NOTICE_TITLES.get(i), 268, y + 10, M2Draw.GOLD);
            M2Draw.text(b, fonts.small, engine.isNoticeRead(id) ? "已读（本地记录）" : "未读 · 点击查看并标记已读", 268, y + 38,
                    M2Draw.MUTED);
            btn(b, "notice:read:" + i, engine.isNoticeRead(id) ? "已读" : "标记已读", 1310, y + 12, 160, 40,
                    engine.isNoticeRead(id), true);
        }
        btn(b, "notice:readAll", "全部标为已读", 250, 476, 200, 44, false, true);
        M2Draw.text(b, fonts.body, "未读公告数：" + engine.unreadCount(NOTICE_IDS), 470, 488, M2Draw.GOLD);
        M2Draw.wrapped(b, fonts.body, "来源链接：https://x.sanguosha.com/news/20261218_8832_5814.html 与 " +
                "https://x.sanguosha.com/news/20261225_7940_0812.html（一将成名官方公告，与 sanguosha.com OL 区分）。",
                250, 540, 1240, 2, M2Draw.MUTED, 1f);
    }

    private void drawIconStrip(Batch b, float x, float y) {
        for (int i = 0; i < icons.size(); i++) M2Draw.image(b, icons.get(i), x + i * 92, y, 80, 64);
    }

    private void panelTitle(Batch b, String text, float x, float y) {
        M2Draw.text(b, fonts.title, text, x, y, M2Draw.GOLD);
        M2Draw.rect(b, white, x, y + 38, 620, 1.5f, M2Draw.GOLD_DIM);
    }

    private static String shorten(String s, int max) { return s.length() <= max ? s : s.substring(0, max) + "…"; }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) { host.closeM2(); return; }
        if (id.startsWith("tab:")) { tab = id.substring(4); status = "切换至 " + tab; return; }
        if ("act:toggle".equals(id)) {
            if (engine.isActivityOpen()) engine.closeActivity(); else engine.openActivity();
            status = "活动面板开关切换为 " + engine.isActivityOpen();
        } else if ("act:drawCoupon".equals(id)) {
            long n = engine.drawCouponActivity();
            status = "固定种子抽取假活动券 +" + n;
        } else if ("act:nextDay".equals(id) || "sign:nextDay".equals(id)) {
            engine.nextDay();
            status = "已推进至下一逻辑日（每日重置）";
        } else if ("act:toSignin".equals(id)) {
            tab = "signin"; status = "跳转签到登录福利";
        } else if ("act:toNotice".equals(id)) {
            tab = "notice"; status = "跳转公告";
        } else if ("sign:do".equals(id)) {
            boolean ok = engine.signIn();
            status = ok ? "签到成功，已发放假奖励" : "今日已签到，重复操作已拒绝";
        } else if (id.startsWith("sign:mile:")) {
            int m = Integer.parseInt(id.substring(10));
            boolean ok = engine.claimMilestone(m);
            status = ok ? "领取累计 " + m + " 天奖励成功" : "累计奖励不可重复领取或未达标";
        } else if (id.startsWith("notice:read:")) {
            int idx = Integer.parseInt(id.substring(12));
            engine.markNoticeRead(NOTICE_IDS.get(idx));
            status = "公告已标记已读";
        } else if ("notice:readAll".equals(id)) {
            for (String nid : NOTICE_IDS) engine.markNoticeRead(nid);
            status = "全部公告已标记已读";
        }
        persist();
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoT++;
        if (autoT == 1) {
            engine.openActivity();
            shotAndRecord("01_activity_center_open.png");
            status = "已打开活动中心";
        }
        if (autoT == 3) {
            onButton("act:drawCoupon");
            checks.put("ticketAfterFirstDraw", String.valueOf(engine.state().activityTicket));
        }
        if (autoT == 5) {
            onButton("tab:signin");
            onButton("sign:do");
        }
        if (autoT == 7) {
            shotAndRecord("02_signin_done.png");
            checks.put("signInSuccess", String.valueOf(engine.state().totalLoginDays == 1));
        }
        if (autoT == 9) {
            long ybBefore = engine.state().yuanbao;
            boolean dup = engine.signIn();
            sameDayRejected = !dup && engine.state().yuanbao == ybBefore;
            checks.put("duplicateSignRejected", String.valueOf(sameDayRejected));
            // 连续补模拟前 3 天累计达到 3 天档位
            engine.nextDay(); engine.signIn();
            engine.nextDay(); engine.signIn();
        }
        if (autoT == 11) {
            onButton("sign:mile:3");
            checks.put("milestoneClaimed", String.valueOf(engine.state().claimedMilestones.contains(3)));
            long ybMile = engine.state().yuanbao;
            boolean again = engine.claimMilestone(3);
            milestoneDupRejected = !again && engine.state().yuanbao == ybMile;
            checks.put("milestoneDupRejected", String.valueOf(milestoneDupRejected));
            onButton("sign:nextDay");
            checks.put("afterNextDayUnlocked", String.valueOf(!engine.signedToday() && engine.state(
                    ).totalLoginDays == 3));
        }
        if (autoT == 13) {
            onButton("tab:notice");
            onButton("notice:read:0");
        }
        if (autoT == 15) {
            shotAndRecord("03_notice_read.png");
            checks.put("noticeRead", String.valueOf(engine.isNoticeRead(NOTICE_IDS.get(0))));
            persist();
            String traceMem = engine.state().stateTrace();
            String traceDisk = LobbyStateStore.load(stateFile, 1L, 0).stateTrace();
            checks.put("persistTraceMatch", String.valueOf(traceMem.equals(traceDisk)));
            checks.put("stateTrace", traceDisk);
        }
        if (autoT == 18) {
            boolean ok = Boolean.parseBoolean(checks.get("signInSuccess"))
                    && sameDayRejected && milestoneDupRejected
                    && Boolean.parseBoolean(checks.get("milestoneClaimed"))
                    && Boolean.parseBoolean(checks.get("afterNextDayUnlocked"))
                    && Boolean.parseBoolean(checks.get("noticeRead"))
                    && Boolean.parseBoolean(checks.get("persistTraceMatch"))
                    && icons.size() == 7;
            lastMetrics = baseResult(ok);
            lastMetrics.put("entryRoute", "openM2(\"activity\") / F5 / PlaceholderPanel activityEntryBtn");
            lastMetrics.put("iconsLoaded", icons.size());
            lastMetrics.put("screenStateFile", stateFile.toString());
            lastMetrics.put("checks", checks);
            lastMetrics.put("screenshots", screenshots);
            return lastMetrics;
        }
        return null;
    }

    private void shotAndRecord(String name) { shot(name); screenshots.add(name); }

    @Override
    public void disposePage() {
        for (Texture t : ownedTextures) t.dispose();
        ownedTextures.clear();
        icons.clear();
    }
}
