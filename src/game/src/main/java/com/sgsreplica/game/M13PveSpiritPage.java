package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m12.M12AcquisitionOps;
import com.sgsreplica.core.m12.M12AcquisitionState;
import com.sgsreplica.core.m12.M12OwnershipState;
import com.sgsreplica.core.m13.M13PveOps;
import com.sgsreplica.core.m13.M13PveState;
import com.sgsreplica.core.m13.M13SpiritExpansionOps;
import com.sgsreplica.core.m13.M13SpiritExpansionState;
import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritOps;
import com.sgsreplica.core.m7.SpiritState;
import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.core.m8.VoucherIncomeConfig;
import com.sgsreplica.core.m8.VoucherMailConfig;
import com.sgsreplica.core.m8.VoucherState;
import com.sgsreplica.core.model.Workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** M13 PVE 活动场与将灵官方对标页面：复用 M7/M8/M10 状态机与权威时钟，全部进 stateTrace() 落盘。 */
public final class M13PveSpiritPage extends BasePlayablePage {
    private final boolean ownsFonts;
    private final boolean autoRun;
    private final Path stateFile;
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new TreeMap<>();
    private final VoucherEconomy wallet;
    private final M13PveState pveState;
    private final M13PveOps pveOps;
    private final M12AcquisitionOps acquisitionOps;
    private final SpiritState spiritState;
    private final SpiritOps spiritOps;
    private final M13SpiritExpansionState expansionState;
    private final M13SpiritExpansionOps expansionOps;
    private String tab = "pve";
    private int autoT;
    private long lastDrawNs;
    private long fpsSampleNs;
    private int fpsSamples;

    public M13PveSpiritPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                            M2PageHost host) {
        this(ws, fonts, white, images, host, false);
    }

    public M13PveSpiritPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                            M2PageHost host, boolean ownsFonts) {
        super(ws, fonts, white, images, host);
        this.ownsFonts = ownsFonts;
        this.autoRun = host.autoDir() != null;
        this.stateFile = autoRun ? host.autoDir().resolve("m13_state.properties")
                : ws.resolve("m1_hall/config/m13_state.properties");
        VoucherState vs = new VoucherState(20261230L, 1, new TreeMap<>());
        this.wallet = new VoucherEconomy(vs, new VoucherMailConfig(), new VoucherIncomeConfig());
        wallet.claimStartupMail();
        this.pveState = new M13PveState(20261230L, 1);
        this.pveOps = new M13PveOps(pveState, wallet);
        this.acquisitionOps = new M12AcquisitionOps(
                new M12AcquisitionState(20261230L, 1, vs.items),
                new M12OwnershipState(20261230L, 1), wallet);
        this.spiritState = new SpiritState(20261230L, 1, vs.items);
        this.spiritOps = new SpiritOps(spiritState, new SpiritConfig());
        this.expansionState = new M13SpiritExpansionState(20261230L, 1);
        this.expansionOps = new M13SpiritExpansionOps(expansionState, spiritState, spiritOps);
        status = autoRun ? "自动验收演示" : "就绪";
    }

    @Override
    public String pageId() {
        return "m13";
    }

    @Override
    public void drawPage(Batch batch) {
        pheader(batch, "M13 PVE 活动场与将灵对标", "3 人组队 / 休闲单人 / 出征聚宝盆 · " + status);
        pbtn(batch, "tab_pve", "PVE 活动场", 36, 106, 160, 42, tab.equals("pve"), true);
        pbtn(batch, "tab_spirit", "将灵对标", 206, 106, 160, 42, tab.equals("spirit"), true);
        if ("spirit".equals(tab)) {
            drawSpirit(batch);
        } else {
            drawPve(batch);
        }
        M2Draw.textScaled(batch, pfonts.small, "已通关 " + pveState.totalClears
                + " · 每日奖励剩余 " + pveState.dailyRewardLeft
                + " · 元素碎屑 " + expansionState.elementShards
                + " · 代金券 " + wallet.balance(), 36, 812, M2Draw.MUTED, 0.84f);
        sampleFps();
    }

    private void drawPve(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "官方口径：每日奖励次数 2 次 · 武将与将灵特权生效 · 禁用武将列表",
                36, 174, M2Draw.GOLD, 0.96f);
        pbtn(b, "p_team", "3 人组队闯关", 36, 226, 240, 46, false, true);
        pbtn(b, "p_solo", "休闲单人", 296, 226, 220, 46, false, true);
        pbtn(b, "p_heal", "击杀回血", 536, 226, 200, 46, false, true);
        pbtn(b, "p_draw", "击杀摸 2 张", 756, 226, 200, 46, false, true);
        pbtn(b, "p_clear", "通关结算", 976, 226, 220, 46, true, pveState.dailyRewardLeft > 0);
        pbtn(b, "p_exchange", "兑换招募令", 1216, 226, 220, 46, false, true);
        pbtn(b, "p_next", "跨日重置（权威时钟）", 36, 296, 280, 46, false, true);
        M2Draw.textScaled(b, pfonts.small, "关卡进度：" + pveState.stageIndex + "/" + M13PveState.STAGE_COUNT
                + " · 战令经验：" + pveState.bpExpGained
                + " · 武将特权：" + pveState.generalPrivilegeTier
                + " · 将灵特权：" + pveState.spiritPrivilegeTier
                + "\n禁将：" + pveState.bannedGenerals + " · 兑换：" + pveState.exchangedRewards,
                36, 372, M2Draw.MUTED, 0.84f);
    }

    private void drawSpirit(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "M7 已有 57 将灵基础上补齐：出征 / 聚宝盆 / 唤灵宝箱 / 转生丹 / 元素碎屑",
                36, 174, M2Draw.GOLD, 0.92f);
        pbtn(b, "s_dispatch", "将灵出征 120 分", 36, 226, 240, 46, false, true);
        pbtn(b, "s_claim", "领出征碎屑", 296, 226, 220, 46, false, !expansionState.dispatchEndMinute.isEmpty());
        pbtn(b, "s_corn", "聚宝盆收取", 536, 226, 220, 46, false, !spiritState.spirits.isEmpty());
        pbtn(b, "s_box", "开唤灵宝箱", 776, 226, 220, 46, false, true);
        pbtn(b, "s_rebirth", "高级转生丹转生", 1016, 226, 240, 46, false, true);
        M2Draw.textScaled(b, pfonts.small, "将灵数：" + spiritState.spirits.size()
                + " · 出征次数：" + expansionState.dispatchCount
                + " · 元素碎屑：" + expansionState.elementShards
                + " · 高级转生：" + expansionState.seniorRebirthCount
                + "\n唤灵宝箱：" + expansionState.huanLingBoxOpened
                + " · 出征中：" + expansionState.dispatchedSpiritUids.size(),
                36, 304, M2Draw.MUTED, 0.84f);
    }

    @Override
    public void onButton(String id) {
        long nowMinute = 1000L + autoT * 60L;
        switch (id) {
            case "tab_pve", "tab_spirit" -> tab = id.substring(4);
            case "p_team" -> pveOps.enter(M13PveState.MODE_TEAM, List.of(2, 3, 5),
                    pveState.generalPrivilegeTier + 1, pveState.spiritPrivilegeTier);
            case "p_solo" -> pveOps.enter(M13PveState.MODE_SOLO, List.of(2, 3),
                    pveState.generalPrivilegeTier, pveState.spiritPrivilegeTier);
            case "p_heal" -> pveOps.killEffect("heal");
            case "p_draw" -> pveOps.killEffect("draw");
            case "p_clear" -> pveOps.clearStage("普通", nowMinute);
            case "p_exchange" -> pveOps.exchange("recruit_ticket", 200L, acquisitionOps);
            case "p_next" -> pveOps.nextDay(100 + autoT);
            case "s_dispatch" -> dispatchFirst(nowMinute);
            case "s_claim" -> claimFirst(nowMinute);
            case "s_corn" -> { if (!spiritState.spirits.isEmpty()) {
                expansionOps.collectCornucopia(spiritState.spirits.get(0).uid, nowMinute);
            } }
            case "s_box" -> expansionOps.openHuanLingBox();
            case "s_rebirth" -> rebirthFirst();
            default -> { return; }
        }
        persistTrace();
    }

    private void dispatchFirst(long nowMinute) {
        if (!spiritState.spirits.isEmpty()) {
            expansionOps.dispatch(spiritState.spirits.get(0).uid, nowMinute);
        }
    }

    private void claimFirst(long nowMinute) {
        if (!spiritState.spirits.isEmpty()) {
            expansionOps.claimDispatch(spiritState.spirits.get(0).uid, nowMinute);
        }
    }

    private void rebirthFirst() {
        if (!spiritState.spirits.isEmpty()) {
            spiritState.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN), 1);
            expansionOps.rebirth(spiritState.spirits.get(0).uid, true);
        }
    }

    private String fullTrace() {
        return pveState.stateTrace() + "\n" + expansionState.stateTrace() + "\n"
                + spiritState.stateTrace() + "\n" + wallet.state.stateTrace();
    }

    private void persistTrace() {
        try {
            Files.createDirectories(stateFile.getParent());
            Files.writeString(stateFile, fullTrace(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            status = "stateTrace 落盘失败";
        }
    }

    private void sampleFps() {
        long now = System.nanoTime();
        if (lastDrawNs > 0L) {
            long dt = now - lastDrawNs;
            if (dt <= 50_000_000L) {
                fpsSamples++;
                fpsSampleNs += dt;
            }
        }
        lastDrawNs = now;
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoT++;
        if (autoT == 1) {
            pveState.bannedGenerals.add(1682);
            pveOps.enter(M13PveState.MODE_TEAM, List.of(2, 3, 5), 1, 1);
            pveOps.killEffect("heal");
            pveOps.killEffect("draw");
            checks.put("pveEnterAndPrivileges", String.valueOf(pveState.generalPrivilegeTier == 1
                    && pveState.spiritPrivilegeTier == 1));
            return autoShot("m13_01_pve_enter.png");
        }
        if (autoT == 3) {
            pveOps.clearStage("普通", 1000L);
            pveOps.clearStage("普通", 2000L);
            checks.put("pveDailyLimitTwo", String.valueOf(pveState.dailyRewardLeft == 0
                    && "NO_REWARD_LEFT".equals(pveOps.clearStage("普通", 3000L))));
            pveOps.nextDay(101);
            checks.put("pveCrossDayReset", String.valueOf(pveState.dailyRewardLeft == 2));
            return autoShot("m13_02_pve_clear.png");
        }
        return autoSpirit();
    }

    private Map<String, Object> autoSpirit() {
        if (autoT == 5) {
            tab = "spirit";
            int baseId = SpiritConfig.SPIRITS.keySet().iterator().next();
            int uid = spiritOps.grantSpiritInstance(baseId);
            expansionOps.dispatch(uid, 1000L);
            checks.put("spiritDispatch", String.valueOf(expansionState.dispatchCount == 1));
            return autoShot("m13_03_spirit_dispatch.png");
        }
        if (autoT == 7) {
            expansionOps.claimDispatch(spiritState.spirits.get(0).uid, 1120L);
            checks.put("elementShardsFromDispatch",
                    String.valueOf(expansionState.elementShards >= 5));
            return autoShot("m13_04_spirit_rewards.png");
        }
        if (autoT == 10) {
            persistTrace();
            lastMetrics = baseResult(checks.values().stream().allMatch("true"::equals));
            lastMetrics.put("checks", checks);
            lastMetrics.put("stateTraceSha256", sha256Hex(fullTrace()));
            lastMetrics.put("avgFps", fpsSampleNs <= 0L ? 0d
                    : Math.round(fpsSamples * 1e9 / fpsSampleNs * 100d) / 100d);
            lastMetrics.put("screenshots", screenshots);
            return lastMetrics;
        }
        return null;
    }

    private Map<String, Object> autoShot(String name) {
        screenshots.add(name);
        if (host.autoDir() != null) {
            super.shot(name);
        }
        return null;
    }

    private static String sha256Hex(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) {
                sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            return "NO_SHA256";
        }
    }

    @Override
    public void disposePage() {
        pfonts.dispose();
        if (ownsFonts) {
            fonts.dispose();
        }
    }
}
