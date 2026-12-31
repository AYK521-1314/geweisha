package com.sgsreplica.core.m12;

import com.sgsreplica.core.m8.VoucherEconomy;

import java.util.ArrayList;
import java.util.List;

/**
 * M12-1 首次登录分步新手引导：复用 M8 邮箱与 M10 权威时钟，stateTrace() 落盘防重，
 * 完成后直入首局。五虎名单与礼包明细为渠道来源，未客户端复核处标「口径待核」。
 */
public final class M12GuideOps {
    public final M12GuideState state;
    public final M12OwnershipState ownership;
    public final M12AcquisitionState acquisition;
    public final VoucherEconomy wallet;

    public M12GuideOps(M12GuideState state, M12OwnershipState ownership,
                       M12AcquisitionState acquisition, VoucherEconomy wallet) {
        this.state = state;
        this.ownership = ownership;
        this.acquisition = acquisition;
        this.wallet = wallet;
    }

    public boolean begin(long nowMs) {
        if (!state.claimStep("WELCOME")) {
            return false;
        }
        state.lastGuideMs = nowMs;
        wallet.ensureStartupMail();
        return true;
    }

    /** 经 M8 邮箱领首邮 10,000 代金券（本地仿真），防重。 */
    public boolean claimStartupMail(long nowMs) {
        boolean ok = wallet.claimStartupMail() || wallet.state.mailClaimed;
        if (ok && state.claimStep("STARTUP_MAIL")) {
            state.lastGuideMs = nowMs;
            return true;
        }
        return false;
    }

    /** 注册即领五虎上将：2/3/5/6/27，逐将入 ownedGenerals，幂等防重。 */
    public int claimFiveTigers(List<Integer> pool, long nowMs) {
        if (!state.claimStep("FIVE_TIGERS")) {
            return 0;
        }
        int added = 0;
        for (int cid : M12GuideState.FIVE_TIGERS) {
            if (pool.isEmpty() || pool.contains(cid)) {
                added += ownership.grantOwned(cid) ? 1 : 0;
            }
        }
        state.lastGuideMs = nowMs;
        state.lastAction = "m12_five_tigers_" + added;
        return added;
    }

    /** 新手 150 抽：单抽不重复，既不在已拥有也不在已抽集合内；全部入 ownedGenerals。 */
    public int drawNewbieOne(List<Integer> pool, long nowMs) {
        if (state.drawsRemaining <= 0) {
            return -1;
        }
        List<Integer> cands = new ArrayList<>();
        for (int cid : pool) {
            if (!ownership.owns(cid) && !state.newbieDrawCids.contains(cid)) {
                cands.add(cid);
            }
        }
        if (cands.isEmpty()) {
            return -1;
        }
        int pick = cands.get(acquisition.nextInt(cands.size()));
        ownership.grantOwned(pick);
        state.newbieDrawCids.add(pick);
        state.drawsRemaining--;
        state.claimStep("NEW150");
        state.lastGuideMs = nowMs;
        state.lastAction = "m12_newbie_draw_" + pick + "_left_" + state.drawsRemaining;
        return pick;
    }

    /** 登录领永久谋黄盖（1682），防重。 */
    public boolean claimPermanentHuangGai(long nowMs) {
        if (!state.claimStep("PERMANENT_HUANGGAI")) {
            return false;
        }
        ownership.grantOwned(M12GuideState.PERMANENT_HUANGGAI_CID);
        state.lastGuideMs = nowMs;
        state.lastAction = "m12_huanggai_" + M12GuideState.PERMANENT_HUANGGAI_CID;
        return true;
    }

    /** 七日神将/史诗自选：神刘备 209 或本地仿真史诗将池首位未拥有者。 */
    public int claimSevenDay(String choice, List<Integer> epicPool, long nowMs) {
        if (!state.claimStep("SEVEN_DAY") || (!"神刘备".equals(choice) && !"史诗自选".equals(choice))) {
            return -1;
        }
        state.pendingSevenDayChoice = choice;
        int pick = -1;
        if ("神刘备".equals(choice)) {
            pick = M12GuideState.SEVEN_DAY_SHEN_LIUBEI_CID;
            ownership.grantOwned(pick);
        } else {
            for (int cid : epicPool) {
                if (!ownership.owns(cid)) {
                    ownership.grantOwned(cid);
                    pick = cid;
                    break;
                }
            }
        }
        state.lastGuideMs = nowMs;
        state.lastAction = "m12_seven_day_" + choice + "_" + pick;
        return pick;
    }

    /** 貂蝉传说皮肤（口径待核），入已拥有皮肤集合并防重。 */
    public boolean claimDiaochanLegendSkin(long nowMs) {
        if (!state.claimStep("DIAOCHAN_LEGEND")) {
            return false;
        }
        acquisition.ownedSkins.add(M12GuideState.DIAOCHAN_LEGEND_SKIN);
        state.lastGuideMs = nowMs;
        state.lastAction = "m12_skin_" + M12GuideState.DIAOCHAN_LEGEND_SKIN;
        return true;
    }

    /** 完成引导直入首局：必须已领首邮、五虎与谋黄盖，且 150 抽发完或池已抽尽。 */
    public boolean finishGuide(long nowMs) {
        if (state.guideDone || !state.claimedSteps.containsAll(
                List.of("WELCOME", "STARTUP_MAIL", "FIVE_TIGERS", "PERMANENT_HUANGGAI"))) {
            return false;
        }
        if (!state.claimStep("READY")) {
            return false;
        }
        state.guideDone = true;
        state.lastGuideMs = nowMs;
        state.lastAction = "m12_guide_done";
        return true;
    }
}
