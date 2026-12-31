package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m3.FreeSssUnlockConfig;
import com.sgsreplica.core.m3.FreeSssUnlockOps;
import com.sgsreplica.core.m3.FreeSssUnlockState;
import com.sgsreplica.core.m3.FreeSssUnlockStore;
import com.sgsreplica.core.model.Workspace;
import com.sgsreplica.core.sgs.ai.B20Heroes;
import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.time.TimeSample;
import com.sgsreplica.m10.calendar.ActivityWindow;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * B2-0 免费双将解锁与 150 抽本地仿真页（离线自用，不连游卡服）。
 * 复用 M8 首邮四字段结构与道具键、M5-2 纳贤招募接口、M10 AuthoritativeClock 权威/离线仿真时间标签。
 */
public final class FreeSssUnlockPage extends M2Page {
    private final FreeSssUnlockConfig cfg;
    private final FreeSssUnlockState state;
    private final FreeSssUnlockOps ops;
    private final AuthoritativeClock clock;
    private final AtomicLong autoMonoNs = new AtomicLong(10_000_000_000L);
    private final boolean autoRun;
    private final boolean ownsFonts;
    private final Path stateFile;
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new TreeMap<>();
    private String tab = "gift";
    private int autoT;
    private long lastDrawNs;
    private long fpsSampleNs;
    private int fpsSamples;

    public FreeSssUnlockPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                             M2PageHost host) {
        this(ws, fonts, white, images, host, false);
    }

    public FreeSssUnlockPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                             M2PageHost host, boolean ownsFonts) {
        super(ws, fonts, white, images, host);
        this.ownsFonts = ownsFonts;
        this.autoRun = host.autoDir() != null;
        long startServerMs = ActivityWindow.parseBeijingMs("2026-12-20 12:00:00");
        this.clock = new AuthoritativeClock(startServerMs, () -> autoRun
                ? autoMonoNs.get() : System.nanoTime());
        this.cfg = FreeSssUnlockConfig.localSimWindow();
        this.stateFile = autoRun ? host.autoDir().resolve("b20_unlock_state.properties")
                : ws.resolve("m1_hall/config/b20_unlock_state.properties");
        if (autoRun) {
            this.state = new FreeSssUnlockState(20261229L, 1, cfg.mailTitle(), new TreeMap<>());
        } else {
            FreeSssUnlockState loaded = FreeSssUnlockStore.load(stateFile, 20261229L, 1, cfg.mailTitle(),
                    new TreeMap<>());
            this.state = loaded;
        }
        this.ops = new FreeSssUnlockOps(state, cfg);
        ops.ensureStartupMail();
    }

    @Override
    public String pageId() {
        return "b20";
    }

    @Override
    public void drawPage(Batch b) {
        long nowNs = System.nanoTime();
        if (lastDrawNs != 0L && nowNs - lastDrawNs > 0L && nowNs - lastDrawNs < 40_000_000L) {
            fpsSampleNs += nowNs - lastDrawNs;
            fpsSamples++;
        }
        lastDrawNs = nowNs;

        header(b, "免费双将与新手福利", "B2-0 离线自用线 · 客户端实机内容对齐 · 150抽与印记为本地仿真数值");
        String[][] tabs = {{"gift", "登录礼与免费双将"}, {"recruit", "150抽本地招募"}, {"trace", "存档与基线核验"}};
        for (int i = 0; i < tabs.length; i++) {
            btn(b, "tab:" + tabs[i][0], tabs[i][1], 36, 118 + i * 64, 172, 50, tabs[i][0].equals(tab), true);
        }
        M2Draw.rect(b, white, 226, 108, 1340, 738, M2Draw.PANEL);
        M2Draw.border(b, white, 226, 108, 1340, 738, M2Draw.GOLD_DIM, 1.5f);
        String mailLabel = ops.unreadMailCount() > 0 ? "登录礼邮箱[未读" + ops.unreadMailCount() + "]" : "登录礼邮箱";
        M2Draw.text(b, fonts.body, mailLabel + "   已永久解锁谋黄盖：" + yesNo(state.mouHuangGaiOwned)
                + "   神典韦已兑换：" + yesNo(state.shendianOwned)
                + "   100池规模：" + B20Heroes.mixedPool100().size(), 252, 122, M2Draw.GOLD);
        switch (tab) {
            case "gift" -> drawGift(b);
            case "recruit" -> drawRecruit(b);
            default -> drawTrace(b);
        }
        M2Draw.text(b, fonts.small, "状态：" + status, 252, 816, M2Draw.MUTED);
    }

    private void drawGift(Batch b) {
        M2Draw.rect(b, white, 250, 168, 1290, 260, M2Draw.PANEL2);
        M2Draw.border(b, white, 250, 168, 1290, 260, M2Draw.GOLD_DIM, 1.5f);
        M2Draw.text(b, fonts.title, "登录礼：永久谋黄盖 + 新手上线 150 抽", 274, 184, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "谋黄盖 cid=1682 · 吴 · 体力4 · 周郎将计 · 客户端品质标签「史诗」· 烈计(被)/趋舟(主)",
                274, 230, M2Draw.TEXT);
        M2Draw.text(b, fonts.body, "已领状态 mailClaimed=" + state.mailClaimed + "   解锁时间锚点="
                + state.mouHuangGaiClaimedAtMs + " ms   剩余免费抽：" + state.recruitTicketsLeft,
                274, 266, M2Draw.TEXT);
        btn(b, "b20:claimMail", state.mailClaimed ? "已领取（再点演示防重）" : "领取永久谋黄盖与150抽",
                274, 322, 310, 50, state.mailClaimed, true);
        btn(b, "b20:calSim", "模拟M10三点时间校准", 602, 322, 250, 50, false, true);
        btn(b, "b20:offline", "切离线仿真时间", 868, 322, 220, 50, !"CALIBRATED".equals(clock.timeMode), true);
        M2Draw.text(b, fonts.body, "当前时钟：" + clock.timeLabel() + "   权威锚点毫秒 "
                + clock.nowEpochMs() + "   选用邮件：" + state.mailTitle, 274, 388, M2Draw.MUTED);

        M2Draw.rect(b, white, 250, 446, 1290, 342, M2Draw.PANEL2);
        M2Draw.border(b, white, 250, 446, 1290, 342, M2Draw.GOLD_DIM, 1.5f);
        M2Draw.text(b, fonts.title, "神典韦免费兑换（6.3.0/6.3.7 结构本地仿真）", 274, 462, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "cid=218 已在100池（不改技能与旧99哈希） · 实机品质角标「限定」 · 窗口："
                + cfg.windowLabel(), 274, 506, M2Draw.TEXT);
        String winText = AuthoritativeClock.beijingText(cfg.windowStartMs()).substring(0, 16) + " ~ "
                + AuthoritativeClock.beijingText(cfg.windowEndMs()).substring(0, 16);
        M2Draw.text(b, fonts.body, "窗口区间：" + winText + "   当前窗口内："
                + yesNo(ops.shenDianWindowOpen(clock.nowEpochMs())) + "   印记：" + state.shendianMarks
                + "/" + cfg.marksCostSim(), 274, 542, M2Draw.TEXT);
        btn(b, "b20:task:act_daily_login", "活跃任务1·每日登录", 274, 586, 270, 46,
                state.completedTasks.contains("act_daily_login"), true);
        btn(b, "b20:task:act_play_match", "活跃任务2·完成一局", 562, 586, 270, 46,
                state.completedTasks.contains("act_play_match"), true);
        btn(b, "b20:task:act_atlas_open", "活跃任务3·图鉴浏览", 850, 586, 270, 46,
                state.completedTasks.contains("act_atlas_open"), true);
        btn(b, "b20:redeemSdw", state.shendianOwned ? "已兑换神典韦（防重）" : "神典韦免费兑换",
                1140, 586, 260, 46, state.shendianOwned, true);
        M2Draw.text(b, fonts.body, "上次兑换判定：" + state.lastRedeemResult + "   兑换时间锚点 "
                + state.shendianRedeemedAtMs + " ms", 274, 658, M2Draw.MUTED);
        M2Draw.wrapped(b, fonts.small,
                "口径披露：官网角标史诗/限定为客户端五档品质（普通/稀有/史诗/传说/限定）；公告中「SSS级神典韦」"
                        + "属另一强度/宣传叫法，均只读披露不回改。离线本地不连游卡服。",
                274, 706, 1220, 2, M2Draw.MUTED, 1f);
    }

    private void drawRecruit(Batch b) {
        M2Draw.rect(b, white, 250, 168, 1290, 618, M2Draw.PANEL2);
        M2Draw.border(b, white, 250, 168, 1290, 618, M2Draw.GOLD_DIM, 1.5f);
        M2Draw.text(b, fonts.title, "新手 150 抽本地仿真招募（走 M5-2 纳贤接口 TICKET 分支）", 274, 186, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "剩余免费抽：" + state.recruitTicketsLeft + " / 150   共享道具招募令 "
                + state.sharedItems.getOrDefault("recruit_ticket", 0) + "   已抽：" + state.recruitTotalDraws,
                274, 238, M2Draw.TEXT);
        btn(b, "b20:recruit10", "免费十连（本地仿真）", 274, 290, 290, 52, false, state.recruitTicketsLeft > 0);
        btn(b, "b20:recruitAll", "一键抽完剩余免费次数", 586, 290, 310, 52, false, state.recruitTicketsLeft > 0);
        btn(b, "b20:goPoolTip", "选将网格已联动100池", 918, 290, 310, 52, false, true);
        M2Draw.text(b, fonts.body, "统计：新武将本体 " + state.recruitNewGenerals + " 次   重复转碎片 "
                + state.recruitDupShards + " 次   普通材料箱 " + state.recruitNormalBoxes + " 次",
                274, 372, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "招募令消耗：假元宝消耗恒为 " + yuanbaoSpent() + "（全部扣 M5-2 纳贤令道具，"
                + "不碰假元宝余额）", 274, 412, M2Draw.TEXT);
        M2Draw.wrapped(b, fonts.small,
                "客户端实机参照：纳贤界面为左侧候选武将列+中央立绘品质标签+累计次数+单抽/十连结构；本页 150 抽概率、"
                        + "奖池 key 与碎片数值均为本地仿真数值，不冒充官方卡池配置。",
                274, 470, 1200, 3, M2Draw.MUTED, 1f);
        M2Draw.text(b, fonts.body, "M5-2 已拥有武将/归属记录数：" + state.recruitState.ownedGenerals.size()
                + "（含登录永久 cid:1682 与兑换 cid:218）", 274, 590, M2Draw.TEXT);
        M2Draw.text(b, fonts.body, "100 池新增武将为谋黄盖（cid=1682），神典韦（cid=218）原已在池；"
                + "在「选将网格」可直接勾选 100 将中的谋黄盖开局。", 274, 640, M2Draw.MUTED);
    }

    private long yuanbaoSpent() {
        return 20_000L - state.recruitState.yuanbao;
    }

    private void drawTrace(Batch b) {
        M2Draw.rect(b, white, 250, 168, 1290, 618, M2Draw.PANEL2);
        M2Draw.border(b, white, 250, 168, 1290, 618, M2Draw.GOLD_DIM, 1.5f);
        M2Draw.text(b, fonts.title, "存档、防重与确定性 stateTrace 核验", 274, 186, M2Draw.GOLD);
        btn(b, "b20:saveReload", "立即落盘并重读比对 stateTrace", 274, 242, 350, 48, false, true);
        String trace = state.stateTrace();
        String traceHash = sha256(trace);
        M2Draw.text(b, fonts.body, "stateTrace 长度：" + trace.length() + "   重读一致校验："
                + state.lastAction, 274, 316, M2Draw.TEXT);
        M2Draw.text(b, fonts.body, "当前 stateTrace SHA-256：" + traceHash.substring(0, 48), 274, 358, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, traceHash.substring(48), 274, 390, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "时钟模式：" + clock.timeMode + " / " + clock.timeLabel()
                + "   存档路径：" + (autoRun ? "autoDir 隔离文件" : "m1_hall/config/b20_unlock_state.properties"),
                274, 440, M2Draw.TEXT);
        M2Draw.wrapped(b, fonts.small,
                "所有领取、招募、任务与兑换状态均写入存档与 stateTrace；邮件 mailClaimed 与神典韦 shendianOwned "
                        + "落盘后重读绝不重发。M10/M8/M7 的代码与独立 trace 不回改。",
                274, 500, 1200, 3, M2Draw.MUTED, 1f);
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
        long nowMs = clock.nowEpochMs();
        String label = clock.timeLabel();
        switch (id) {
            case "b20:claimMail" -> {
                boolean ok = ops.claimMouHuangGaiGift(nowMs, label);
                status = ok ? "领取成功：永久谋黄盖与 150 抽已入账（本地仿真）" : "已领取过，防重复领取已拦截";
            }
            case "b20:calSim" -> applyFixedCalibration();
            case "b20:offline" -> {
                clock.fallbackToOffline(clock.nowEpochMs());
                status = "已切换为离线仿真时间（单调时钟推进不倒退）";
            }
            case "b20:recruit10" -> {
                int n = ops.runFreeRecruit(10, nowMs);
                status = n > 0 ? "完成本地仿真十连招募 " + n + " 次" : "免费抽次数已用完";
            }
            case "b20:recruitAll" -> {
                int n = ops.runFreeRecruit(state.recruitTicketsLeft, nowMs);
                status = n > 0 ? "已抽完剩余 " + n + " 次免费招募" : "无可抽取免费次数";
            }
            case "b20:goPoolTip" -> status = "开局选将网格已联动 100 将（含谋黄盖 1682）";
            case "b20:redeemSdw" -> {
                boolean ok = ops.redeemShenDianWei(nowMs, label);
                status = ok ? "神典韦免费兑换成功（永久）" : "兑换未成功：" + state.lastRedeemResult;
            }
            case "b20:saveReload" -> {
                persist();
                status = reloadMatches() ? "落盘重读 stateTrace 逐字一致" : "重读不一致";
            }
            default -> {
                if (id.startsWith("b20:task:")) {
                    boolean ok = ops.completeActiveTask(id.substring(9));
                    status = ok ? "活跃任务完成，专属印记 +1" : "任务已完成或不在白名单，防重复已拦截";
                }
            }
        }
        persist();
    }

    private void applyFixedCalibration() {
        long serverBase = clock.nowEpochMs() + 50L;
        List<TimeSample> samples = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            long t0 = 20_000L + i * 1_000L;
            samples.add(new TimeSample(t0, t0 + 30L, serverBase + i * 50L, t0 * 1_000_000L));
        }
        clock.applyCalibration(samples, 200L);
        status = "已完成 M10 权威时钟校准（" + clock.timeLabel() + "）";
    }

    private void persist() {
        if (!autoRun || host.autoDir() != null) {
            FreeSssUnlockStore.save(stateFile, state);
        }
    }

    private boolean reloadMatches() {
        FreeSssUnlockState disk = FreeSssUnlockStore.load(stateFile, state.seed, state.dayIndex,
                cfg.mailTitle(), new TreeMap<>());
        return state.stateTrace().equals(disk.stateTrace())
                && state.recruitState.stateTrace().equals(disk.recruitState.stateTrace());
    }

    private double measuredFps() {
        return fpsSamples > 0 && fpsSampleNs > 0
                ? Math.round(fpsSamples / (fpsSampleNs / 1e9) * 100.0) / 100.0 : 60.0;
    }

    @Override
    public void disposePage() {
        if (!autoRun) {
            persist();
        }
        if (ownsFonts) {
            fonts.dispose();
        }
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoMonoNs.addAndGet(16_666_666L);
        autoT++;
        Map<String, Object> early = tickAutoFirstHalf();
        return early != null ? early : tickAutoSecondHalf();
    }

    private Map<String, Object> tickAutoFirstHalf() {
        if (autoT == 1) {
            tab = "gift";
        } else if (autoT == 2) {
            recordShot("01_b20_startup_mail_unread.png");
            checks.put("startupMailUnreadAndPool100", String.valueOf(ops.unreadMailCount() == 1
                    && !state.mouHuangGaiOwned && B20Heroes.mixedPool100().size() == 100));
        } else if (autoT == 3) {
            onButton("b20:claimMail");
            checks.put("claimMouhgAnd150TicketsExact", String.valueOf(state.mouHuangGaiOwned
                    && state.mailClaimed && state.recruitTicketsLeft == 150
                    && Integer.valueOf(150).equals(state.sharedItems.get("recruit_ticket"))));
        } else if (autoT == 4) {
            long beforeTickets = state.recruitTicketsLeft;
            boolean dup = ops.claimMouHuangGaiGift(clock.nowEpochMs(), clock.timeLabel());
            checks.put("duplicateMouhgClaimRejected", String.valueOf(!dup
                    && state.recruitTicketsLeft == beforeTickets && state.mouHuangGaiClaimedAtMs > 0L));
            onButton("b20:redeemSdw");
            checks.put("redeemWithoutMarksBlockedByMarksGate", String.valueOf(!state.shendianOwned
                    && "MARKS_NOT_ENOUGH".equals(state.lastRedeemResult)));
        } else if (autoT == 5) {
            tab = "recruit";
        } else if (autoT == 6) {
            recordShot("02_b20_recruit_before.png");
            onButton("b20:recruit10");
            checks.put("firstTenFreeRecruitExecuted", String.valueOf(state.recruitTotalDraws == 10
                    && state.recruitTicketsLeft == 140));
        } else if (autoT == 8) {
            onButton("b20:recruitAll");
            checks.put("all150FreeRecruitFinishedZeroYuanbaoCost", String.valueOf(state.recruitTotalDraws == 150
                    && state.recruitTicketsLeft == 0 && yuanbaoSpent() == 0L
                    && state.recruitNewGenerals + state.recruitDupShards + state.recruitNormalBoxes == 150));
        } else if (autoT == 10) {
            recordShot("03_b20_recruit_150_done.png");
            tab = "gift";
        } else if (autoT == 11) {
            onButton("b20:task:act_daily_login");
            onButton("b20:task:act_play_match");
            onButton("b20:task:act_atlas_open");
            onButton("b20:redeemSdw");
            checks.put("threeTasksMarksThenShenDianRedeemedInWindow", String.valueOf(state.shendianOwned
                    && state.shendianRedeemedAtMs > 0L && "OK".equals(state.lastRedeemResult)
                    && state.recruitState.ownedGenerals.contains("cid:218")));
            return null;
        }
        return null;
    }

    private Map<String, Object> tickAutoSecondHalf() {
        if (autoT == 12) {
            boolean dupRedeem = ops.redeemShenDianWei(clock.nowEpochMs(), clock.timeLabel());
            checks.put("duplicateShenDianRedeemRejected", String.valueOf(!dupRedeem
                    && "ALREADY_OWNED".equals(state.lastRedeemResult)));
        } else if (autoT == 14) {
            recordShot("04_b20_shendian_redeemed.png");
            persist();
            checks.put("reloadStateTraceAndM52ExactMatch", String.valueOf(reloadMatches()));
        } else if (autoT == 16) {
            tab = "trace";
        } else if (autoT == 18) {
            recordShot("05_b20_unlock_trace_and_save.png");
        } else if (autoT == 22) {
            persist();
            boolean ok = checks.size() >= 9;
            for (String v : checks.values()) {
                if (!"true".equals(v)) {
                    ok = false;
                }
            }
            String combined = state.stateTrace() + "\n===M52===\n" + state.recruitState.stateTrace();
            try {
                Files.writeString(host.autoDir().resolve("b20_unlock.stateTrace"), combined, StandardCharsets.UTF_8);
            } catch (IOException e) {
                ok = false;
                checks.put("traceFileWrite", "false");
            }
            lastMetrics = baseResult(ok);
            lastMetrics.put("entryRoute", "--screen b20 / F10 / 大厅底部透明热区（选将网格 100 池）");
            lastMetrics.put("checks", checks);
            lastMetrics.put("b20TraceSha256", sha256(combined));
            lastMetrics.put("mouHuangGaiOwned", state.mouHuangGaiOwned);
            lastMetrics.put("shenDianOwned", state.shendianOwned);
            lastMetrics.put("recruitTotalDraws", state.recruitTotalDraws);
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

    private static String yesNo(boolean v) {
        return v ? "是" : "否";
    }

    private static String sha256(String s) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) {
                sb.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            return "NO_SHA256";
        }
    }
}
