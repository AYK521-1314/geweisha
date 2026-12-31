package com.sgsreplica.core.m12;

import java.util.List;
import java.util.TreeSet;

/** M12-1 新手引导全量状态：分步防重、五虎首发、150 抽不重复、七日自选与传说皮肤，全部进 stateTrace()。 */
public final class M12GuideState {
    public static final List<String> STEPS = List.of(
            "WELCOME", "STARTUP_MAIL", "FIVE_TIGERS", "NEW150",
            "PERMANENT_HUANGGAI", "SEVEN_DAY", "DIAOCHAN_LEGEND", "READY");

    /** 官方渠道应用介绍口径；客户端 Lua/实机新手流程未复核，标「口径待核」。 */
    public static final List<Integer> FIVE_TIGERS = List.of(2, 3, 5, 6, 27);
    public static final int PERMANENT_HUANGGAI_CID = 1682;
    public static final int SEVEN_DAY_SHEN_LIUBEI_CID = 209;
    /** skin_ui.tsv 中貂蝉传说档皮肤 itemId；具体礼包明细标「口径待核」。 */
    public static final String DIAOCHAN_LEGEND_SKIN = "40250100";

    public long seed;
    public int dayIndex;
    public int stepIndex;
    public boolean guideDone;
    public long lastGuideMs = -1L;
    public int drawsRemaining = 150;
    public String pendingSevenDayChoice = "";
    public String lastAction = "INIT";

    public final TreeSet<String> claimedSteps = new TreeSet<>();
    public final TreeSet<Integer> newbieDrawCids = new TreeSet<>();

    public M12GuideState(long seed, int dayIndex) {
        this.seed = seed;
        this.dayIndex = dayIndex;
    }

    public boolean claimStep(String step) {
        if (claimedSteps.contains(step) || !STEPS.contains(step)) {
            return false;
        }
        claimedSteps.add(step);
        int idx = STEPS.indexOf(step);
        if (idx >= stepIndex) {
            stepIndex = idx + 1;
        }
        lastAction = "m12_guide_" + step;
        return true;
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M12GUIDE|seed=").append(seed)
                .append(",day=").append(dayIndex).append(",step=").append(stepIndex)
                .append(",done=").append(guideDone).append(",lastMs=").append(lastGuideMs)
                .append(",drawsLeft=").append(drawsRemaining)
                .append(",sevenDay=").append(pendingSevenDayChoice)
                .append(",lastAction=").append(lastAction)
                .append("|claimed=").append(claimedSteps)
                .append("|drawCids=").append(newbieDrawCids);
        return sb.toString();
    }
}
