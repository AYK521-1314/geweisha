package com.sgsreplica.core.m13;

import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritOps;
import com.sgsreplica.core.m7.SpiritState;

/** M13-2 将灵官方对标操作：在 M7 已有 57 将灵基础上接出征/聚宝盆/唤灵宝箱/转生/元素碎屑与 PVE 特权。 */
public final class M13SpiritExpansionOps {
    public static final int DAILY_DISPATCH_LIMIT = 3;
    public static final int DISPATCH_MINUTES = 120;
    public static final int SHARDS_PER_DISPATCH = 5;

    public final M13SpiritExpansionState state;
    public final SpiritState spiritState;
    public final SpiritOps spiritOps;

    public M13SpiritExpansionOps(M13SpiritExpansionState state, SpiritState spiritState, SpiritOps spiritOps) {
        this.state = state;
        this.spiritState = spiritState;
        this.spiritOps = spiritOps;
    }

    public boolean dispatch(int uid, long nowMinute) {
        if (state.dispatchToday >= DAILY_DISPATCH_LIMIT
                || spiritState.spirits.stream().noneMatch(x -> x.uid == uid)) {
            return false;
        }
        state.dispatchToday++;
        state.dispatchCount++;
        state.dispatchedSpiritUids.add(uid);
        state.dispatchEndMinute.put(uid, nowMinute + DISPATCH_MINUTES);
        state.lastAction = "m13_dispatch_" + uid + "_" + nowMinute;
        return true;
    }

    public boolean claimDispatch(int uid, long nowMinute) {
        Long end = state.dispatchEndMinute.get(uid);
        String key = "dispatch_" + uid + "_" + end;
        if (end == null || nowMinute < end || !state.claimedDispatchRewards.add(key)) {
            return false;
        }
        state.elementShards += SHARDS_PER_DISPATCH;
        spiritState.addItem("jiang_fu", 10);
        state.lastAction = "m13_dispatch_claim_" + uid;
        return true;
    }

    public long collectCornucopia(int uid, long nowMinute) {
        return spiritOps.collectCornucopia(uid, nowMinute);
    }

    public int openHuanLingBox() {
        String key = SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX);
        if (spiritState.itemCount(key) <= 0) {
            return -1;
        }
        int drawn = spiritOps.huanlingDraw(1);
        state.huanLingBoxOpened++;
        state.lastAction = "m13_huanling_box_" + drawn;
        return drawn;
    }

    /** 转生丹/高级转生丹：委托 M7 SpiritOps.rebirth，高级转生另记计数。 */
    public int rebirth(int sourceUid, boolean seniorDan) {
        String danKey = SpiritConfig.itemKey(
                seniorDan ? SpiritConfig.ID_HIGH_TURNSHENG_DAN : SpiritConfig.ID_TURNSHENG_DAN);
        if (spiritState.itemCount(danKey) <= 0) {
            return -1;
        }
        if (seniorDan) {
            state.seniorRebirthCount++;
        }
        int uid = spiritOps.rebirth(sourceUid, seniorDan);
        state.lastAction = "m13_rebirth_" + sourceUid + "_senior_" + seniorDan + "_" + uid;
        return uid;
    }

    public boolean addElementShards(int amount) {
        if (amount <= 0) {
            return false;
        }
        state.elementShards += amount;
        state.lastAction = "m13_shards_" + amount;
        return true;
    }

    public boolean synthesizeSAFromShards(int requiredShards) {
        if (requiredShards <= 0 || state.elementShards < requiredShards) {
            return false;
        }
        state.elementShards -= requiredShards;
        state.lastAction = "m13_sa_synth_" + requiredShards;
        return true;
    }

    /** PVE 内将灵特权：复用 M7 privilegeTier，影响 PVE 击杀回血效果。 */
    public int pvePrivilegeTier(int uid) {
        return spiritOps.privilegeTier(uid);
    }

    public void nextDay() {
        state.dayIndex++;
        state.dispatchToday = 0;
        state.lastAction = "m13_spirit_next_day_" + state.dayIndex;
    }
}
