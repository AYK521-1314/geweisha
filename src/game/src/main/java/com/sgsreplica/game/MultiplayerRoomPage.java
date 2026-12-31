package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.m10.calendar.ActivityCalendar;
import com.sgsreplica.m10.calendar.ActivityWindow;
import com.sgsreplica.m10.calendar.SeasonStage;
import com.sgsreplica.m10.degrade.DegradeModeMachine;
import com.sgsreplica.m10.room.IntentReducer;
import com.sgsreplica.m10.room.OperationIntent;
import com.sgsreplica.m10.room.RoomState;
import com.sgsreplica.m10.server.M10HttpServer;
import com.sgsreplica.m10.server.RealtimeHub;
import com.sgsreplica.m10.server.RoomServerCore;
import com.sgsreplica.m10.state.M10CoreState;
import com.sgsreplica.m10.state.M10StateStore;
import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.time.TimeSample;
import com.sgsreplica.m10.util.CryptoUtil;
import com.sgsreplica.m10.client.M10ServerClient;
import com.sgsreplica.core.extpack.M11UiTheme;
import com.sgsreplica.core.model.Workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** M10 好友联机/房间、服务器状态与时间校准、活动与赛季日历页（只连自建本地模拟后端或环境变量指定 Render 地址）。 */
public final class MultiplayerRoomPage extends M2Page {
    private final RealAssetPack pack;
    private final ActivityCalendar calendar;
    private final AuthoritativeClock clock;
    private final M10CoreState core;
    private final DegradeModeMachine dm;
    private final RoomServerCore detServer;
    private final AtomicLong autoMonoNs = new AtomicLong(10_000_000_000L);
    private final AtomicLong extraMonoNs = new AtomicLong(0L);
    private final boolean autoRun;
    private final boolean ownsFonts;
    private final Path stateFile;
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new java.util.LinkedHashMap<>();
    private final Map<String, String> detRooms = new java.util.LinkedHashMap<>();
    private String tab = "room";
    private String roomCode = "";
    private String roomCodeInput = "";
    private boolean codePadOpen;
    private String detRoomCode = "";
    private String calVersionAtBoot = "";
    private int autoT;
    private RoomState replicaA, replicaB;
    private M10HttpServer localHttpServer;
    private M10ServerClient httpClientA, httpClientB;
    private String httpRoomCode = "";
    private byte[] localHmacKey;
    private String localCronToken = "";
    private final String remoteServerUrl = System.getenv().getOrDefault("M10_SERVER_URL", "").trim();
    private long lastDrawNs, fpsSampleNs;
    private int fpsSamples;

    public MultiplayerRoomPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                               M2PageHost host) {
        this(ws, fonts, white, images, host, false);
    }

    public MultiplayerRoomPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                               M2PageHost host, boolean ownsFonts) {
        super(ws, fonts, white, images, host);
        this.pack = new RealAssetPack(ws);
        this.ownsFonts = ownsFonts;
        this.autoRun = host.autoDir() != null;
        String arg = host.consumeOpenArg();
        if ("time".equals(arg)) {
            tab = "time";
        } else if ("cal".equals(arg)) {
            tab = "cal";
        }
        long startServerMs = ActivityWindow.parseBeijingMs("2026-12-20 12:00:00");
        this.calendar = ActivityCalendar.withOfficialAnchors();
        this.calVersionAtBoot = calendar.calendarVersion;
        this.clock = new AuthoritativeClock(startServerMs, () -> autoRun
                ? autoMonoNs.get() : System.nanoTime() + extraMonoNs.get());
        this.core = new M10CoreState(clock, calendar);
        this.dm = new DegradeModeMachine(core);
        this.detServer = new RoomServerCore(20261229L, new RealtimeHub());
        this.stateFile = autoRun ? host.autoDir().resolve("m10_time_state.properties")
                : ws.resolve("m1_hall/config/m10_time_state.properties");
        localHmacKey = new byte[32];
        new SecureRandom().nextBytes(localHmacKey);
        localCronToken = CryptoUtil.newOpaqueToken();
        if (!autoRun) {
            // V7：本地局域网服务器后台启动，不阻塞冷启动首帧
            Thread t = new Thread(this::ensureLocalHttp, "m10-local-http");
            t.setDaemon(true);
            t.start();
        }
    }

    private void ensureLocalHttp() {
        if (httpClientA != null) {
            return;
        }
        if (!remoteServerUrl.isEmpty()) {
            String sec = System.getenv().getOrDefault("M10_TIME_SIGN_SECRET", "");
            byte[] key = sec.isEmpty() ? localHmacKey : sec.getBytes(StandardCharsets.UTF_8);
            httpClientA = new M10ServerClient(remoteServerUrl, key);
            httpClientB = new M10ServerClient(remoteServerUrl, key);
            return;
        }
        try {
            localHttpServer = new M10HttpServer(0, localHmacKey, localCronToken, this::fixtureFeedJson);
            localHttpServer.start();
            httpClientA = new M10ServerClient(localHttpServer.baseUrl(), localHmacKey);
            httpClientB = new M10ServerClient(localHttpServer.baseUrl(), localHmacKey);
        } catch (IOException e) {
            localHttpServer = null;
        }
    }

    private String fixtureFeedJson() {
        return "{\"code\":0,\"data\":[{\"label\":\"祥冬活动\",\"announcement\":"
                + "\"<p>活动时间：2026-12-27 00:00:00 ~ 2026-12-31 23:59:59</p>\"}]}";
    }

    private void ensureHttpSessions() {
        ensureLocalHttp();
        if (httpClientA == null || !httpClientA.sessionUserId.isEmpty()) {
            return;
        }
        String p1 = CryptoUtil.newOpaqueToken();
        String p2 = CryptoUtil.newOpaqueToken();
        httpClientA.register("room_owner_" + Integer.toHexString(p1.hashCode() & 0xffff), p1);
        httpClientB.register("room_friend_" + Integer.toHexString(p2.hashCode() & 0xffff), p2);
    }

    @Override protected int renderCacheEvery() { return 6; }

    @Override
    public String pageId() {
        return "m10";
    }

    @Override
    public void drawPage(Batch b) {
        pack.nextFrame();
        // V7 官网逐控件复刻：官方 gameBg 全屏底图（0 自绘底/0 灰块）
        ui.drawPngCover(b, "res/assets/gameBg.png", 0, 0, M2Draw.W, M2Draw.H);
        long nowNs = System.nanoTime();
        if (lastDrawNs != 0L && nowNs - lastDrawNs > 0L && nowNs - lastDrawNs < 40_000_000L) {
            fpsSampleNs += nowNs - lastDrawNs;
            fpsSamples++;
        }
        lastDrawNs = nowNs;

        header(b, "好友联机与时间基准", "M10 自建联网自用线 · Supabase + Render（未配云凭据时自动本地模拟） · 官方规则不动");
        String[][] tabs = {{"room", "好友联机/房间"}, {"time", "时间校准与状态"}, {"cal", "活动与赛季日历"}};
        for (int i = 0; i < tabs.length; i++) {
            btn(b, "tab:" + tabs[i][0], tabs[i][1], 36, 118 + i * 64, 166, 50, tabs[i][0].equals(tab), true);
        }
        officialPanel(b, 218, 108, 1348, 738);
        RoomState topRoom = detRoomCode.isEmpty() ? null : detServer.room(detRoomCode);
        String topCode = topRoom != null
                ? (detRoomCode.isEmpty() ? topRoom.roomCode : detRoomCode)
                : (roomCode.isEmpty() ? "未创建" : roomCode);
        M2Draw.text(b, fonts.body, "模式：" + clock.timeLabel() + "   权威北京时间 "
                + AuthoritativeClock.beijingText(clock.nowEpochMs()), 240, 120, M2Draw.GOLD);
        ui.drawFrameNinePatch(b, "res/assets/mode/yjMode.atlas", "yjMode_top_bg.png", 860, 114, 160, 30, 30, 8);
        M2Draw.textScaled(b, fonts.small, "房间码 " + topCode, 872, 121, M2Draw.GOLD, 0.88f);
        ui.drawFrameNinePatch(b, "res/assets/mode/yjMode.atlas", "yjMode_top_bg.png", 1032, 114, 150, 30, 30, 8);
        M2Draw.textScaled(b, fonts.small, "倒计时 15s", 1044, 121, M2Draw.GOLD, 0.88f);
        M2Draw.textScaled(b, fonts.small, "日历 " + calendar.calendarVersion + " · 在线房间 " + detServer.countRooms(),
                1198, 122, M2Draw.MUTED, 0.88f);

        switch (tab) {
            case "time" -> drawTime(b);
            case "cal" -> drawCalendar(b);
            default -> drawRoom(b);
        }
    }

    private void drawRoom(Batch b) {
        btn(b, "room:create:身份", "建身份房(4人)", 250, 160, 220, 42, false, true);
        btn(b, "room:create:2v2", "建 2v2 房(4人)", 486, 160, 220, 42, false, true);
        btn(b, "room:create:欢乐成双", "建欢乐成双(4人)", 722, 160, 240, 42, false, true);
        btn(b, "room:codePad", "输入房间码 / 加入", 978, 160, 240, 42, codePadOpen, true);
        btn(b, "room:simJoin", "模拟好友加入并准备", 1232, 160, 300, 42, false, true);

        btn(b, "room:hero", "自动选不重复武将", 250, 210, 240, 40, false, true);
        btn(b, "room:trustee", "其余座位 AI 托管", 506, 210, 230, 40, false, true);
        btn(b, "room:stepAi", "推进 1 步 AI 托管", 752, 210, 230, 40, false, true);
        btn(b, "room:start", "全员准备并开局", 998, 210, 240, 40, false, true);
        btn(b, "room:replayDemo", "断线重连补日志", 1254, 210, 278, 40, false, true);

        RoomState show = detRoomCode.isEmpty() ? null : detServer.room(detRoomCode);
        drawRoomSeats(b, show);
        if (show != null) {
            M2Draw.text(b, fonts.body, "模式 " + show.mode + "   状态 " + show.status + "   人数 " + show.members.size()
                    + "/" + show.maxPlayers + "   已重放 seq=" + (replicaA != null ? replicaA.lastSeq : 0),
                    250, 576, M2Draw.GOLD);
        }
        // 独立说明信息行：与座位卡与状态行完全分离，杜绝文字重叠
        M2Draw.rect(b, white, 236, 686, 1312, 142, new Color(0.12f, 0.08f, 0.05f, 0.92f));
        M2Draw.border(b, white, 236, 686, 1312, 142, M2Draw.GOLD_DIM, 1.4f);
        M2Draw.textScaled(b, fonts.small, "同步原则：只同步 OperationIntent（动作意图），禁止同步全量手牌/牌堆；双端 stateTrace 哈希一致即确认。",
                252, 706, M2Draw.GOLD, 0.92f);
        M2Draw.textScaled(b, fonts.small, "路由：大厅底部透明热区 / F9 / --screen m10；设置页右上角「服务器状态与时间校准」状态条点击直达时间校准页。",
                252, 742, M2Draw.MUTED, 0.90f);
        M2Draw.textScaled(b, fonts.small, "免费参与、不计金豆金锭、仅供娱乐禁止涉赌；每日 200 局玩法锚点。",
                252, 778, M2Draw.MUTED, 0.88f);
        if (codePadOpen) {
            drawCodePad(b);
        }
    }

    /** 房间码输入紧凑弹层：仅在点击「输入房间码」后出现，杜绝键盘常驻正式页。 */
    private void drawCodePad(Batch b) {
        M2Draw.rect(b, white, 0, 0, M2Draw.W, M2Draw.H, new Color(0f, 0f, 0f, 0.56f));
        officialPanel(b, 500, 250, 600, 390);
        M2Draw.rect(b, white, 500, 250, 600, 390, new Color(0.12f, 0.07f, 0.05f, 0.78f));
        M2Draw.text(b, fonts.title, "输入房间码", 534, 276, M2Draw.GOLD);
        btn(b, "room:codeClose", "X", 1018, 276, 52, 36, false, true);
        ui.drawFrameNinePatch(b, "res/assets/newStyleWindow/roomListWindow/roomListWindow.atlas",
                "roomListWindowItemBg.png", 534, 326, 532, 56, 64, 12);
        M2Draw.rect(b, white, 534, 326, 532, 56, new Color(0.10f, 0.06f, 0.04f, 0.86f));
        M2Draw.text(b, fonts.body, roomCodeInput.isEmpty() ? "点击字母或数字输入 6 位房间码" : roomCodeInput,
                554, 342, roomCodeInput.isEmpty() ? M2Draw.MUTED : M2Draw.TEXT);
        String[] codes = {"A", "B", "C", "D", "E", "F", "1", "2", "3", "4", "5", "6"};
        for (int i = 0; i < codes.length; i++) {
            btn(b, "room:key:" + codes[i], codes[i], 536 + (i % 6) * 88, 402 + (i / 6) * 62, 78, 50, false, true);
        }
        btn(b, "room:keyBack", "退格", 536, 534, 130, 44, false, true);
        btn(b, "room:joinInput", "按房间码加入", 684, 534, 200, 44, false, !roomCodeInput.isEmpty());
        btn(b, "room:codeClose", "关闭", 900, 534, 164, 44, false, true);
    }

    /** 真实房间 5 座位：正式头像框＋真实/灰度头像与文字角标、立绘背景、势力/准备/托管/房主标识，禁止黑影与重叠。 */
    private void drawRoomSeats(Batch b, RoomState show) {
        int[] defaults = {2, 3, 5, 6, 27};
        String[] countries = {"蜀", "蜀", "蜀", "蜀", "蜀"};
        for (int i = 0; i < 5; i++) {
            RoomState.MemberSlot m = show != null && i < show.members.size() ? show.members.get(i) : null;
            int cid = m != null && m.heroCid > 0 ? m.heroCid : defaults[i];
            boolean host = m != null && show != null && show.hostId.equals(m.userId);
            boolean ready = m != null && m.ready;
            boolean trustee = m != null && m.trustee;
            float x = 250 + (i % 2) * 656;
            float y = 266 + (i / 2) * 98;
            Color fill = ready ? new Color(0x3a / 255f, 0x2c / 255f, 0x18 / 255f, 1f)
                    : trustee ? new Color(0.25f, 0.26f, 0.30f, 0.98f)
                    : new Color(0x26 / 255f, 0x1e / 255f, 0x16 / 255f, 1f);
            ui.drawFrameNinePatch(b, "res/assets/newStyleWindow/roomListWindow/roomListWindow.atlas",
                    "roomListWindowItemBg.png", x, y, 632, 84, 64, 12);
            M2Draw.rect(b, white, x, y, 632, 84, new Color(0.14f, 0.09f, 0.06f, 0.62f));
            M2Draw.border(b, white, x, y, 632, 84, host ? M2Draw.GOLD : M2Draw.GOLD_DIM, 1.4f);
            boolean dedicated = pack.hasDedicatedPortrait(cid);
            boolean gray = !ready || trustee || m == null || !dedicated;
            String tag = host ? "房主" : trustee ? "AI托管" : ready ? "已准备" : "未拥有";
            if (!dedicated) tag = tag + "·灰度";
            TextureRegion portrait = pack.seatPortrait(cid);
            ui.drawFrameNative(b, "res/assets/baseUI/baseComp.atlas", "GeneralAvatarBg.png", x + 8, y + 8, 1f);
            M11ThemeWidgets.tonedAvatar(ui, b, white, portrait, fonts.small, x + 12, y + 11, 62, tag, gray);
            if (host) ui.drawFrameNative(b, "res/assets/newStyleBaseUI/newStyleSeat.atlas",
                    "TableOwnerIcon.png", x + 64, y + 2, 0.42f);
            if (ready) ui.drawFrameNative(b, "res/assets/newStyleBaseUI/newStyleSeat.atlas",
                    "TableSeatReadyIcon.png", x + 92, y + 2, 0.42f);
            TextureRegion big = pack.skinPortrait(cid);
            if (big != null) {
                M2Draw.image(b, big, x + 540, y + 8, 54, 68);
                if (gray) {
                    b.setColor(0.42f, 0.44f, 0.48f, 0.50f);
                    b.draw(white, x + 540, M2Draw.H - (y + 8) - 68, 54, 68);
                    b.setColor(Color.WHITE);
                }
            }
            M2Draw.text(b, fonts.body, "座位 " + (i + 1) + " · " + countries[i]
                    + (ready ? " · 已准备" : " · 未准备")
                    + (trustee ? " · AI托管" : "") + (host ? " · 房主" : ""),
                    x + 94, y + 16, M2Draw.GOLD);
            M2Draw.text(b, fonts.small, "武将 " + cid + (m != null ? " · 体力 " + m.hp : " · 等待加入"),
                    x + 94, y + 50, M2Draw.TEXT);

        }
    }

    private void drawTime(Batch b) {
        panelTitle(b, "服务器状态与时间校准（单调时钟 + offset，本地改时间不影响判定）", 244, 166);
        btn(b, "time:calibrate", "HTTP 多点校准", 250, 216, 220, 44, false, true);
        btn(b, "time:offline", "模拟云端休眠降级", 486, 216, 240, 44, false, true);
        btn(b, "time:recover", "恢复在线校准", 742, 216, 200, 44, false, true);
        btn(b, "time:fastHour", "单调快进1小时", 958, 216, 220, 44, false, true);
        btn(b, "time:fastDay", "跨日重置测试", 1192, 216, 230, 44, false, true);

        M2Draw.rect(b, white, 250, 288, 1250, 210, M2Draw.PANEL2);
        M2Draw.text(b, fonts.title, "当前时间口径：" + clock.timeLabel() + "（timeMode=" + clock.timeMode + "）",
                272, 304, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "权威服务器时间（北京）：" + AuthoritativeClock.beijingText(clock.nowEpochMs())
                + "  UTC偏移毫秒 " + clock.offsetMs + "  RTT中值 " + clock.medianRttMs + "ms", 272, 352, M2Draw.TEXT);
        M2Draw.text(b, fonts.body, "降级状态机：" + dm.mode + "  本地单机可玩 " + dm.localSinglePlayerAvailable()
                + "  每日重置次数 " + clock.dailyResetCount + "  本地墙钟仅诊断不作发奖依据", 272, 392, M2Draw.TEXT);
        M2Draw.text(b, fonts.body, "日历版本：" + calendar.calendarVersion + "  已防重奖励键 " + core.grantedRewardKeys.size()
                + "（重读存档不重发）", 272, 432, M2Draw.GOLD);

        M2Draw.wrapped(b, fonts.body, "免费架构：Render Free Web Service（$0/月，15 分钟无流量休眠冷启动 30–60s）+ Supabase Cron（pg_cron）"
                        + "定时调 Edge Function 直接写 Postgres 并经 Realtime 推日历；GitHub Actions 仅作 UTC 兜底心跳（60 天停用靠日常 push "
                        + "或手动 workflow_dispatch）。",
                250, 530, 1240, 4, M2Draw.MUTED, 1f);
    }

    private void drawCalendar(Batch b) {
        panelTitle(b, "活动日历（00:00:00~23:59:59）与 S21 赛程下发（6.5.1 身份天梯 12 月赛季后关闭）", 244, 166);
        btn(b, "cal:syncHttp", "HTTP 触发 Cron 同步", 250, 212, 240, 40, false, true);
        btn(b, "cal:settleTick", "执行到期结算(幂等)", 506, 212, 240, 40, false, true);
        M2Draw.text(b, fonts.body, "当前活动窗状态：" + activeWindowLabels(), 250, 268, M2Draw.GOLD);

        String[] winIds = {"act_xiangdong", "act_dongzhi", "act_nianzhong", "act_tongque"};
        for (int i = 0; i < 4; i++) {
            ActivityWindow w = calendar.window(winIds[i]);
            float x = 250 + (i % 2) * 630;
            float y = 306 + (i / 2) * 56;
            boolean open = w.isOpenAt(clock.nowEpochMs());
            M2Draw.text(b, fonts.small, w.title() + "："
                    + AuthoritativeClock.beijingText(w.startEpochMs()).substring(5, 16)
                    + "~" + AuthoritativeClock.beijingText(w.endEpochMs()).substring(5, 16)
                    + (open ? " [开启中]" : " [未开启/已结束]"), x, y, open ? M2Draw.GOLD : M2Draw.MUTED);
        }
        M2Draw.text(b, fonts.title, "S21 全民赛赛程（积分赛每日 16:00–22:00）", 250, 438, M2Draw.GOLD);
        int i = 0;
        List<SeasonStage> sortedStages = new ArrayList<>(calendar.stages());
        sortedStages.sort(java.util.Comparator.comparingLong(SeasonStage::startEpochMs));
        for (SeasonStage s : sortedStages) {
            float x = 250 + (i % 2) * 630;
            float y = 480 + (i / 2) * 38;
            M2Draw.text(b, fonts.small, s.stage() + "："
                    + AuthoritativeClock.beijingText(s.startEpochMs()).substring(5, 16) + "~"
                    + AuthoritativeClock.beijingText(s.endEpochMs()).substring(5, 16)
                    + (s.dailyStart().equals("00:00:00") ? "" : " (" + s.dailyStart().substring(0, 5) + "-"
                            + s.dailyEnd().substring(0, 5) + ")"), x, y, M2Draw.TEXT);
            i++;
        }
        M2Draw.text(b, fonts.small, "身份天梯在 2026-12 月赛季结束后关闭（具体时刻公告未给，本地配置边界见报告口径待核）。", 250, 650, M2Draw.MUTED);
    }

    private String activeWindowLabels() {
        List<String> ids = calendar.activeWindowIds(clock.nowEpochMs());
        return ids.isEmpty() ? "当前无开启中的锚点活动（或离线时间未进入窗口）" : String.join(", ", ids);
    }

    private void panelTitle(Batch b, String text, float x, float y) {
        M2Draw.text(b, fonts.title, text, x, y, M2Draw.GOLD);
        M2Draw.rect(b, white, x, y + 36, 680, 1.5f, M2Draw.GOLD_DIM);
    }

    @Override
    public void onChar(char c) {
        if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
            if (roomCodeInput.length() < 6) {
                roomCodeInput = roomCodeInput + Character.toUpperCase(c);
            }
        }
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) {
            host.closeM2();
            return;
        }
        if (id.startsWith("tab:")) {
            tab = id.substring(4);
            return;
        }
        if ("room:codePad".equals(id)) { codePadOpen = !codePadOpen; return; }
        if ("room:codeClose".equals(id)) { codePadOpen = false; return; }
        switch (id) {
            case "room:create:身份" -> createLiveRoom("身份");
            case "room:create:2v2" -> createLiveRoom("2v2");
            case "room:create:欢乐成双" -> createLiveRoom("欢乐成双");
            case "room:simJoin" -> {
                ensureHttpSessions();
                if (!roomCode.isEmpty() && httpClientB != null) {
                    boolean ok = httpClientB.roomCommand("/api/rooms/join", Map.of("roomCode", roomCode)).ok()
                            && httpClientB.roomCommand("/api/rooms/ready",
                                    Map.of("roomCode", roomCode, "ready", true)).ok();
                    status = ok ? "模拟好友已通过 HTTP 加入并准备" : "好友加入失败";
                }
            }
            case "room:start" -> {
                ensureHttpSessions();
                if (httpClientA != null && !roomCode.isEmpty()) {
                    httpClientA.roomCommand("/api/rooms/ready", Map.of("roomCode", roomCode, "ready", true));
                    boolean ok = httpClientA.roomCommand("/api/rooms/start", Map.of("roomCode", roomCode)).ok();
                    status = ok ? "已通过自建 HTTP 服务端开局" : "开局失败（需全员准备与人数规则满足）";
                }
            }
            case "room:hero" -> {
                if (httpClientA != null && !roomCode.isEmpty()) {
                    int[] heroes = {218, 703, 709, 722};
                    for (int h : heroes) {
                        boolean okHero = httpClientA.roomCommand("/api/rooms/hero",
                                Map.of("roomCode", roomCode, "heroCid", h)).ok();
                        if (okHero) {
                            status = "选将成功 cid=" + h;
                            break;
                        }
                    }
                }
            }
            case "room:trustee" -> {
                if (httpClientB != null && !roomCode.isEmpty()) {
                    httpClientB.roomCommand("/api/rooms/trustee", Map.of("roomCode", roomCode,
                            "targetUserId", httpClientB.sessionUserId, "on", true));
                    status = "好友座位已标记 AI 托管";
                }
            }
            case "room:stepAi" -> status = "本地权威托管步数=" + detServer.runTrusteeWhileCurrentUntilLimit(detRoomCode, 1);
            case "room:joinInput" -> {
                codePadOpen = false;
                if (!roomCodeInput.isEmpty()) {
                    boolean ok = detServer.join(roomCodeInput, "guest_manual", "手动加入");
                    status = ok ? "已加入房间码 " + roomCodeInput : "加入失败：" + detServer.lastError;
                }
            }
            case "room:keyBack" -> roomCodeInput = roomCodeInput.isEmpty() ? ""
                    : roomCodeInput.substring(0, roomCodeInput.length() - 1);
            case "room:replayDemo" -> runManualReplayDemo();
            case "time:calibrate", "time:recover" -> runLiveCalibrate();
            case "time:offline" -> {
                dm.onCloudUnavailable("MANUAL_SIMULATED_OUTAGE", clock.nowEpochMs());
                status = "已降级为离线仿真时间 + 本地存档，单机可玩";
            }
            case "time:fastHour" -> advanceManualMono(3_600_000_000_000L);
            case "time:fastDay" -> advanceManualMono(86_400_000_000_000L);
            case "cal:syncHttp" -> {
                ensureLocalHttp();
                if (httpClientA != null) {
                    // 经独立 HTTP POST 携带本地会话内存 token 触发同步
                    status = triggerHttpCron();
                }
            }
            case "cal:settleTick" -> status = "本次新结算赛季数=" + core.tickCalendars().size();
            default -> {
                if (id.startsWith("room:key:")) {
                    onChar(id.charAt(id.length() - 1));
                }
            }
        }
        persistLocalState();
    }

    private String triggerHttpCron() {
        if (localHttpServer == null) {
            return "远端 Render 模式请由 Supabase Cron 或 GitHub Actions 触发 Edge 同步";
        }
        try {
            java.net.http.HttpResponse<String> res = java.net.http.HttpClient.newHttpClient().send(
                    java.net.http.HttpRequest.newBuilder(java.net.URI.create(localHttpServer.baseUrl()
                            + "/api/cron/sync"))
                            .header("X-Cron-Token", localCronToken)
                            .POST(java.net.http.HttpRequest.BodyPublishers.ofString("{}")).build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString());
            return res.statusCode() == 200 ? "Cron 同步成功 HTTP 200（版本已刷新）" : "Cron 同步返回 HTTP " + res.statusCode();
        } catch (Exception e) {
            return "Cron 触发不可用，已保留原日历版本";
        }
    }

    private void createLiveRoom(String mode) {
        ensureHttpSessions();
        if (httpClientA == null) {
            status = "本地 HTTP 服务端启动失败";
            return;
        }
        var r = httpClientA.createRoom(mode, 4);
        if (r.ok()) {
            roomCode = String.valueOf(r.body().get("roomCode"));
            status = "已通过本地自建服务端创建 " + mode + " 房间码 " + roomCode;
        } else {
            status = "建房失败：" + r.errorCode();
        }
    }

    private void runManualReplayDemo() {
        if (httpClientB == null || httpRoomCode.isEmpty()) {
            status = "请先用模拟好友加入并开局后再演示断线重放";
            return;
        }
        RoomState replica = new RoomState(httpRoomCode, "身份", 4, clock.nowEpochMs());
        boolean ok = httpClientA.replayAndVerify(httpRoomCode, replica, core);
        status = ok ? "断线重放补拉后双端 stateTrace 哈希一致" : "重放校验不一致";
        checks.put("manualReplayOk", String.valueOf(ok));
    }

    private void advanceManualMono(long nsDelta) {
        if (autoRun) {
            autoMonoNs.addAndGet(nsDelta);
        } else {
            extraMonoNs.addAndGet(nsDelta);
        }
        core.tickCalendars();
        status = "已推进权威单调时钟并执行日历/每日重置检查";
    }

    private void runLiveCalibrate() {
        ensureLocalHttp();
        if (httpClientA != null) {
            boolean ok = httpClientA.calibrateOrDegrade(core, dm, 5, 5_000L, 3_000L, "HTTP_TIME_UNAVAILABLE");
            status = ok ? "HTTP 多点采样校准成功（offset=" + clock.offsetMs + "ms）" : "云端不可用，已自动降级离线仿真时间";
        }
    }

    private void persistLocalState() {
        try {
            M10StateStore.save(stateFile, core);
        } catch (RuntimeException ignored) {
            // 本地持久化失败不影响当前帧，状态仍保留内存
        }
    }

    @Override
    public void disposePage() {
        persistLocalState();
        pack.dispose();
        if (localHttpServer != null) {
            localHttpServer.stop();
            localHttpServer = null;
        }
        if (ownsFonts) {
            fonts.dispose();
        }
    }

    private double measuredFps() {
        return fpsSamples > 0 && fpsSampleNs > 0 ? Math.round(fpsSamples / (fpsSampleNs / 1e9) * 100.0) / 100.0 : 60.0;
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoMonoNs.addAndGet(16_666_666L); // 固定每帧推进 1/60s 虚拟单调时钟，保证 trace 可复现
        autoT++;
        if (autoT == 1) {
            setupDetScenario();
        } else if (autoT == 2) {
            recordShot("01_m10_room_friends.png");
            runHttpEndToEndChecks();
        } else if (autoT == 3) {
            runDeterministicBattleAndReconnect();
        } else if (autoT == 4) {
            tab = "time";
            applyFixedCalibration();
        } else if (autoT == 6) {
            recordShot("02_m10_time_calibrated_online.png");
            runOfflineDegradeAndReloadChecks();
        } else if (autoT == 7) {
            tab = "time";
        } else if (autoT == 9) {
            recordShot("03_m10_offline_sim_degrade.png");
            recoverOnlineFixed();
            tab = "cal";
        } else if (autoT == 11) {
            recordShot("04_m10_calendar_s21_windows.png");
            verifyCalendarAnchorsAndS21();
        } else if (autoT == 14) {
            persistLocalState();
            String combined = core.stateTrace() + "|room=" + detServer.room(detRoomCode).stateTrace();
            try {
                Files.writeString(host.autoDir().resolve("m10_room_time.stateTrace"), combined, StandardCharsets.UTF_8);
            } catch (IOException e) {
                checks.put("traceFileWrite", "false");
            }
            boolean ok = checks.size() >= 10;
            for (String v : checks.values()) {
                if (!"true".equals(v)) {
                    ok = false;
                }
            }
            lastMetrics = baseResult(ok);
            lastMetrics.put("entryRoute", "大厅透明热区 / F9 / --screen m10 / 设置页服务器状态条");
            lastMetrics.put("checks", checks);
            lastMetrics.put("calendarVersion", calendar.calendarVersion);
            lastMetrics.put("m10TraceSha256", sha256(combined));
            lastMetrics.put("avgFps", measuredFps());
            lastMetrics.put("screenshots", screenshots);
            return lastMetrics;
        }
        return null;
    }

    private void recordShot(String name) {
        shot(name);
        screenshots.add(name);
    }

    private void setupDetScenario() {
        detRooms.clear();
        RoomState room = detServer.createRoom("2v2", "p0", "房主", 4, clock.nowEpochMs());
        detRoomCode = room.roomCode;
        detRooms.put("code", detRoomCode);
        String[] users = {"p1", "p2", "p3"};
        for (String u : users) {
            detServer.join(detRoomCode, u, u);
        }
        int[] heroes = {218, 703, 709, 722};
        for (int i = 0; i < 4; i++) {
            RoomState.MemberSlot m = detServer.room(detRoomCode).members.get(i);
            detServer.selectHero(detRoomCode, m.userId, heroes[i]);
            detServer.setReady(detRoomCode, m.userId, true);
        }
        replicaA = new RoomState(detRoomCode, "2v2", 4, clock.nowEpochMs());
        replicaB = new RoomState(detRoomCode, "2v2", 4, clock.nowEpochMs());
        syncReplica(replicaA);
        syncReplica(replicaB);
        roomCode = detRoomCode;
        checks.put("roomInviteThreeFriendsReadyAndCode",
                String.valueOf(detServer.room(detRoomCode).members.size() == 4));
    }

    private void runDeterministicBattleAndReconnect() {
        detServer.startMatch(detRoomCode, "p0", clock.nowEpochMs());
        syncReplica(replicaA);
        syncReplica(replicaB); // B 重放到开局后模拟断线
        long bDisconnectedAt = replicaB.lastSeq;
        for (int i = 0; i < 4; i++) {
            RoomState s = detServer.room(detRoomCode);
            detServer.submitBattleAction(detRoomCode, s.memberAtSeat(s.turnSeat).userId, "PLAY_CARD", 0L,
                    nextEnemy(s));
        }
        syncReplica(replicaA);
        syncReplica(replicaB); // 重连补拉断线期间缺失日志
        boolean ok = replicaB.lastSeq > bDisconnectedAt
                && detServer.room(detRoomCode).stateTrace().equals(replicaA.stateTrace())
                && replicaA.stateTrace().equals(replicaB.stateTrace());
        checks.put("operationIntentOnlyReplayTwoClientsTraceExact", String.valueOf(ok));
        checks.put("seedDistributedConsistent", String.valueOf(replicaA.matchSeed == replicaB.matchSeed
                && detServer.room(detRoomCode).matchSeed == replicaA.matchSeed));
    }

    private void syncReplica(RoomState replica) {
        for (OperationIntent in : detServer.reconnectLog(detRoomCode, replica.lastSeq)) {
            IntentReducer.apply(replica, in);
        }
    }

    private int nextEnemy(RoomState s) {
        for (int k = 1; k < s.members.size(); k++) {
            int idx = (s.turnSeat + k) % s.members.size();
            if (s.members.get(idx).hp > 0 && idx % 2 != s.turnSeat % 2) {
                return idx;
            }
        }
        return (s.turnSeat + 1) % s.members.size();
    }

    private void runHttpEndToEndChecks() {
        ensureLocalHttp();
        M10ServerClient c1 = new M10ServerClient(localHttpServer.baseUrl(), localHmacKey);
        M10ServerClient c2 = new M10ServerClient(localHttpServer.baseUrl(), localHmacKey);
        var t = c1.fetchTimeSample();
        boolean sigOk = t.signatureVerified();
        String u1 = "h_owner_" + (System.nanoTime() & 0xffff);
        String u2 = "h_friend_" + (System.nanoTime() & 0xffff);
        boolean regOk = c1.register(u1, "localHttpPw1").ok() && c2.register(u2, "localHttpPw2").ok();
        String code = String.valueOf(c1.createRoom("身份", 2).body().getOrDefault("roomCode", ""));
        httpRoomCode = code;
        boolean joinOk = c2.roomCommand("/api/rooms/join", Map.of("roomCode", code)).ok();
        c1.roomCommand("/api/rooms/ready", Map.of("roomCode", code, "ready", true));
        c2.roomCommand("/api/rooms/ready", Map.of("roomCode", code, "ready", true));
        boolean startOk = c1.roomCommand("/api/rooms/start", Map.of("roomCode", code)).ok();
        RoomState replica = new RoomState(code, "身份", 2, 1L);
        boolean replayOk = c1.replayAndVerify(code, replica, core);
        checks.put("httpLocalBackendTimeSignAuthRoomReplayOk",
                String.valueOf(sigOk && regOk && joinOk && startOk && replayOk));

        int noToken = postCronStatus("wrong-token");
        int rightToken = postCronStatus(localCronToken);
        checks.put("httpCronTokenGuardAndSyncOk", String.valueOf(noToken == 401 && rightToken == 200));
    }

    private int postCronStatus(String token) {
        try {
            return java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(
                            java.net.URI.create(localHttpServer.baseUrl() + "/api/cron/sync"))
                            .header("X-Cron-Token", token)
                            .POST(java.net.http.HttpRequest.BodyPublishers.ofString("{}")).build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString()).statusCode();
        } catch (Exception e) {
            return -1;
        }
    }

    private void applyFixedCalibration() {
        long serverBase = ActivityWindow.parseBeijingMs("2026-12-28 12:00:00");
        long m = autoMonoNs.get();
        List<TimeSample> list = List.of(new TimeSample(10_000, 10_040, serverBase + 20, m - 50_000_000L),
                new TimeSample(10_100, 10_120, serverBase + 10, m - 30_000_000L),
                new TimeSample(10_200, 10_240, serverBase + 20, m));
        dm.onCloudTimeCalibrated(list, 2_000L);
        long expectedOffset = (serverBase + 20L) - (10_000L + 10_040L) / 2L;
        checks.put("fixedSampleTimeCalibratedOffsetExact", String.valueOf("CALIBRATED".equals(clock.timeMode)
                && clock.offsetMs == expectedOffset));
    }

    private void runOfflineDegradeAndReloadChecks() {
        dm.onCloudUnavailable("RENDER_COLD_START_TIMEOUT", clock.nowEpochMs());
        long r1 = core.claimWindowRewardOnce("act_xiangdong", 40L, null);
        long r2 = core.claimWindowRewardOnce("act_xiangdong", 40L, null);
        persistLocalState();
        M10CoreState loaded = M10StateStore.loadOffline(stateFile, clock.nowEpochMs(), () -> autoMonoNs.get());
        long r3 = loaded.claimWindowRewardOnce("act_xiangdong", 40L, null);
        checks.put("offlineSimLabelAndReloadNoRegrant", String.valueOf("离线仿真时间".equals(clock.timeLabel())
                && dm.localSinglePlayerAvailable() && r1 == 40L && r2 == 0L && r3 == 0L
                && loaded.grantedRewardKeys.contains("m10_win:act_xiangdong")));
    }

    private void recoverOnlineFixed() {
        applyFixedCalibration();
        checks.put("recoverOnlineKeepsGrantedRewards", String.valueOf("CALIBRATED".equals(clock.timeMode)
                && core.grantedRewardKeys.contains("m10_win:act_xiangdong")));
    }

    private void verifyCalendarAnchorsAndS21() {
        long pointsIn = ActivityWindow.parseBeijingMs("2026-12-22 17:00:00");
        long pointsOut = ActivityWindow.parseBeijingMs("2026-12-22 15:00:00");
        checks.put("activityFourAnchorsAndS21WindowsLoaded", String.valueOf(calendar.window("act_xiangdong") != null
                && calendar.window("act_dongzhi") != null && calendar.window("act_nianzhong") != null
                && calendar.window("act_tongque") != null && calendar.isSeasonOpen("S21", "积分赛", pointsIn)
                && !calendar.isSeasonOpen("S21", "积分赛", pointsOut)));
        checks.put("identityLadderDecemberCloseFlag", String.valueOf(!calendar.isIdentityLadderOpenAt(
                ActivityWindow.parseBeijingMs("2027-01-02 00:00:00"))));
        checks.put("calVersionPresent", String.valueOf(calendar.calendarVersion.length() == 24));
    }

    private static String sha256(String s) {
        return CryptoUtil.sha256Hex(s);
    }
}
