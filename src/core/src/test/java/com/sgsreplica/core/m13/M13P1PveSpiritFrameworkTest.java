package com.sgsreplica.core.m13;

import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritInstance;
import com.sgsreplica.core.m7.SpiritOps;
import com.sgsreplica.core.m7.SpiritState;
import com.sgsreplica.core.m12.M12AcquisitionOps;
import com.sgsreplica.core.m12.M12AcquisitionState;
import com.sgsreplica.core.m12.M12OwnershipState;
import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.core.m8.VoucherIncomeConfig;
import com.sgsreplica.core.m8.VoucherMailConfig;
import com.sgsreplica.core.m8.VoucherState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** P1 框架：M13 PVE 活动场与将灵扩展状态机，全部进 stateTrace()。 */
class M13P1PveSpiritFrameworkTest {
    private static VoucherEconomy wallet(long seed) {
        VoucherState vs = new VoucherState(seed, 1, new java.util.TreeMap<>());
        VoucherEconomy w = new VoucherEconomy(vs, new VoucherMailConfig(), new VoucherIncomeConfig());
        w.claimStartupMail();
        return w;
    }

    @Test
    void pveDailyRewardLimitAndBannedGeneral() {
        M13PveState st = new M13PveState(1L, 1);
        M13PveOps ops = new M13PveOps(st, wallet(1L));
        st.bannedGenerals.add(1682);
        assertFalse(ops.enter(M13PveState.MODE_TEAM, List.of(1682), 0, 0));
        assertTrue(ops.enter(M13PveState.MODE_TEAM, List.of(2, 3, 5), 1, 1));
        assertEquals("HEAL", ops.killEffect("heal"));
        assertEquals(2, st.lastKillHeal);
        assertEquals("DRAW", ops.killEffect("draw"));
        assertEquals(3, st.lastKillDraw);
        assertTrue(ops.clearStage("普通", 1000L).contains("recruit_ticket"));
        assertTrue(ops.clearStage("普通", 2000L).contains("jiang_fu"));
        assertEquals("NO_REWARD_LEFT", ops.clearStage("普通", 3000L));
        assertFalse(ops.enter(M13PveState.MODE_SOLO, List.of(2), 0, 0));
    }

    @Test
    void pveNextDayRefillsDailyRewardsUsingAuthoritativeDay() {
        M13PveState st = new M13PveState(2L, 1);
        M13PveOps ops = new M13PveOps(st, wallet(2L));
        assertTrue(ops.enter(M13PveState.MODE_SOLO, List.of(2), 0, 0));
        assertTrue(ops.nextDay(100));
        ops.clearStage("困难", 1000L);
        ops.clearStage("困难", 1001L);
        assertTrue(st.stateTrace().contains("rewardsLeft=0"));
        assertFalse(ops.nextDay(100));
        assertTrue(ops.nextDay(101));
        assertEquals(2, st.dailyRewardLeft);
        assertTrue(st.stateTrace().contains("resetDay=101"));
    }

    @Test
    void pveExchangeGoesThroughVoucherLedger() {
        VoucherEconomy w = wallet(3L);
        M13PveState st = new M13PveState(3L, 1);
        M13PveOps ops = new M13PveOps(st, w);
        M12AcquisitionState a = new M12AcquisitionState(3L, 1, w.state.items);
        M12AcquisitionOps acq = new M12AcquisitionOps(a, new M12OwnershipState(3L, 1), w);
        long before = w.balance();
        assertTrue(ops.exchange("rebirth_dan", 300L, acq));
        assertEquals(before - 300L, w.balance());
        assertEquals("PVE", w.state.ledger.get(w.state.ledger.size() - 1).category());
    }

    @Test
    void spiritDispatchCornucopiaBoxAndRebirth() {
        SpiritState ss = new SpiritState(4L, 1, new java.util.TreeMap<>());
        SpiritOps so = new SpiritOps(ss, new SpiritConfig());
        int baseId = SpiritConfig.SPIRITS.keySet().iterator().next();
        int uid = so.grantSpiritInstance(baseId);
        assertTrue(uid > 0);
        M13SpiritExpansionState es = new M13SpiritExpansionState(4L, 1);
        M13SpiritExpansionOps ops = new M13SpiritExpansionOps(es, ss, so);
        assertTrue(ops.dispatch(uid, 100L));
        assertFalse(ops.claimDispatch(uid, 150L));
        assertTrue(ops.claimDispatch(uid, 220L));
        assertFalse(ops.claimDispatch(uid, 230L));
        assertEquals(5, es.elementShards);
        assertTrue(es.stateTrace().contains("elementShards=5"));
        assertTrue(ops.addElementShards(5));
        assertTrue(ops.synthesizeSAFromShards(10));
        assertTrue(ops.pvePrivilegeTier(uid) >= 0);
        ops.nextDay();
        assertEquals(0, es.dispatchToday);
    }

    @Test
    void spiritHuanLingBoxAndSeniorRebirthNeedItems() {
        SpiritState ss = new SpiritState(5L, 1, new java.util.TreeMap<>());
        SpiritOps so = new SpiritOps(ss, new SpiritConfig());
        int baseId = SpiritConfig.SPIRITS.keySet().iterator().next();
        int uid = so.grantSpiritInstance(baseId);
        M13SpiritExpansionOps ops = new M13SpiritExpansionOps(
                new M13SpiritExpansionState(5L, 1), ss, so);
        ss.items.remove(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX));
        assertEquals(-1, ops.openHuanLingBox());
        ss.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 1);
        assertTrue(ops.openHuanLingBox() > 0);
        ss.items.remove(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN));
        assertEquals(-1, ops.rebirth(uid, true));
        ss.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN), 1);
        SpiritInstance inst = ss.findSpirit(uid);
        if (inst != null) {
            inst.level = 100;
        }
        assertTrue(ops.rebirth(uid, true) >= 0);
    }

    @Test
    void pveAndSpiritTracesDeterministicForTwoRuns() {
        assertEquals(runTrace(6L), runTrace(6L));
    }

    private static String runTrace(long seed) {
        VoucherEconomy w = wallet(seed);
        M13PveState ps = new M13PveState(seed, 1);
        M13PveOps po = new M13PveOps(ps, w);
        po.enter(M13PveState.MODE_TEAM, List.of(2, 3, 5), 1, 1);
        po.clearStage("普通", 1000L);
        SpiritState ss = new SpiritState(seed, 1, new java.util.TreeMap<>());
        SpiritOps so = new SpiritOps(ss, new SpiritConfig());
        int baseId = SpiritConfig.SPIRITS.keySet().iterator().next();
        int uid = so.grantSpiritInstance(baseId);
        M13SpiritExpansionState es = new M13SpiritExpansionState(seed, 1);
        M13SpiritExpansionOps eo = new M13SpiritExpansionOps(es, ss, so);
        eo.dispatch(uid, 100L);
        return ps.stateTrace() + "|" + es.stateTrace() + "|" + w.state.stateTrace();
    }
}
