package com.sgsreplica.core.m3;

import java.util.List;
import java.util.Set;

/**
 * B2-0 两个免费武将本地解锁配置：官方活动窗口与公告锚点分离，模拟数值一律标「本地仿真数值」。
 */
public final class FreeSssUnlockConfig {
    public static final int MOU_HUANG_GAI_CID = 1682;
    public static final int SHEN_DIAN_WEI_CID = 218;
    public static final int FREE_RECRUIT_TOTAL = 150;

    /** 6.3.7 神典韦开黑季返场官方窗口（Asia/Shanghai 2026-05-01 09:00:00 ~ 2026-05-05 23:59:59）。 */
    public static final long SHEN_DIAN_637_START_MS = 1_777_597_200_000L;
    public static final long SHEN_DIAN_637_END_MS = 1_777_996_799_000L;
    /** 6.3.0 初兑官方公告「12月6日-12月8日」（日界按 00:00:00~23:59:59 本地口径）。 */
    public static final long SHEN_DIAN_630_START_MS = 1_764_950_400_000L;
    public static final long SHEN_DIAN_630_END_MS = 1_765_209_599_000L;

    public static final Set<String> ACTIVE_TASK_IDS = Set.of("act_daily_login", "act_play_match", "act_atlas_open");
    /** 本地仿真纳贤奖池 key（仅作本地招募归属与碎片演示，不冒充官方卡池配置）。 */
    public static final List<String> SIM_RECRUIT_KEYS = List.of(
            "sim_hg_wu", "sim_gu_wu", "sim_zs_wu", "sim_lx_wu", "sim_cj_wu", "sim_hq_wu", "sim_jy_wu", "sim_lb_wu");

    private final String mailTitle;
    private final long windowStartMs;
    private final long windowEndMs;
    private final String windowLabel;
    private final int marksCostSim;

    public FreeSssUnlockConfig(String mailTitle, long windowStartMs, long windowEndMs,
                               String windowLabel, int marksCostSim) {
        this.mailTitle = mailTitle;
        this.windowStartMs = windowStartMs;
        this.windowEndMs = windowEndMs;
        this.windowLabel = windowLabel;
        this.marksCostSim = Math.max(1, marksCostSim);
    }

    /** 官方 6.3.7 返场窗口（用于窗口边界严格测试与只读对照）。 */
    public static FreeSssUnlockConfig officialWindow() {
        return new FreeSssUnlockConfig("登录礼·永久谋黄盖", SHEN_DIAN_637_START_MS, SHEN_DIAN_637_END_MS,
                "官方6.3.7返场窗口", 3);
    }

    /** 本地仿真活动窗口（2026-12 月，覆盖当前离线仿真时钟便于自用线体验；明确标注本地仿真）。 */
    public static FreeSssUnlockConfig localSimWindow() {
        return new FreeSssUnlockConfig("登录礼·永久谋黄盖", 1_796_054_400_000L, 1_798_732_799_000L,
                "本地仿真活动窗口", 3);
    }

    public String mailTitle() {
        return mailTitle;
    }

    public long windowStartMs() {
        return windowStartMs;
    }

    public long windowEndMs() {
        return windowEndMs;
    }

    public String windowLabel() {
        return windowLabel;
    }

    public int marksCostSim() {
        return marksCostSim;
    }

    public String sourceTag() {
        return "本地仿真数值";
    }
}
