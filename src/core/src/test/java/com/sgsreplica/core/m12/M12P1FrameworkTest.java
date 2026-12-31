package com.sgsreplica.core.m12;

import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.core.m8.VoucherIncomeConfig;
import com.sgsreplica.core.m8.VoucherMailConfig;
import com.sgsreplica.core.m8.VoucherState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** P1 框架：M12 拥有权、新手引导与招募经济状态机，全部进 stateTrace()。 */
class M12P1FrameworkTest {
    private static final List<Integer> POOL = List.of(2, 3, 5, 6, 27, 25, 1682, 209, 1, 4, 7, 8);

    private static VoucherEconomy wallet(long seed) {
        VoucherState vs = new VoucherState(seed, 1, new java.util.TreeMap<>());
        return new VoucherEconomy(vs, new VoucherMailConfig(), new VoucherIncomeConfig());
    }

    private static M12AcquisitionState acqState(long seed, VoucherEconomy w) {
        return new M12AcquisitionState(seed, 1, w.state.items);
    }

    @Test
    void ownershipStrictModesOnlyAllowOwnedAndPracticeMarksTrial() {
        M12OwnershipState o = new M12OwnershipState(7L, 1);
        assertFalse(o.canDeploy(2, M12OwnershipState.MODE_IDENTITY));
        o.grantOwned(2);
        assertTrue(o.canDeploy(2, M12OwnershipState.MODE_IDENTITY));
        assertEquals(M12OwnershipState.LABEL_OWNED, o.deployLabel(2, "身份"));
        assertEquals(M12OwnershipState.LABEL_LOCKED, o.deployLabel(3, "身份"));
        assertTrue(o.addTrial(3));
        assertFalse(o.canDeploy(3, M12OwnershipState.MODE_RANK));
        assertTrue(o.canDeploy(3, M12OwnershipState.MODE_PRACTICE));
        assertEquals(M12OwnershipState.LABEL_TRIAL, o.deployLabel(3, "练习"));
        assertTrue(o.stateTrace().contains("owned=[2]"));
    }

    @Test
    void levelFreeAndMemberTrialNeverEnterOwned() {
        VoucherEconomy w = wallet(11L);
        w.claimStartupMail();
        M12OwnershipState o = new M12OwnershipState(11L, 1);
        o.setPlayerLevel(45);
        assertTrue(o.levelFreeGenerals.contains(5));
        assertFalse(o.owns(5));
        assertEquals(M12OwnershipState.LABEL_LEVEL_FREE, o.deployLabel(5, "练习"));
        assertTrue(o.activateMember(1, M12AcquisitionCatalog.PRICE_MEMBER, w));
        assertTrue(o.memberTrialGenerals.contains(209));
        assertFalse(o.owns(209));
        assertEquals(M12OwnershipState.LABEL_MEMBER_TRIAL, o.deployLabel(209, "练习"));
        assertTrue(o.recordMemberLogin(1));
        assertFalse(o.recordMemberLogin(1));
    }

    @Test
    void guideClaimOnceAndHundredFiftyDrawsNoDuplicate() {
        VoucherEconomy w = wallet(21L);
        M12OwnershipState o = new M12OwnershipState(21L, 1);
        M12AcquisitionState a = acqState(21L, w);
        M12GuideOps g = new M12GuideOps(new M12GuideState(21L, 1), o, a, w);
        assertTrue(g.begin(1000L));
        assertFalse(g.begin(1000L));
        assertTrue(g.claimStartupMail(1000L));
        assertEquals(10_000L, w.balance());
        assertFalse(g.claimStartupMail(1000L));
        assertEquals(5, g.claimFiveTigers(POOL, 1000L));
        assertEquals(5, o.ownedSnapshot().size());
        int n = 0;
        while (g.drawNewbieOne(POOL, 1000L) >= 0) {
            n++;
        }
        assertEquals(7, n);
        assertEquals(143, g.state.drawsRemaining);
        assertEquals(7, g.state.newbieDrawCids.size());
        assertTrue(g.state.stateTrace().contains("drawsLeft=143"));
    }

    @Test
    void guidePermanentHuangGaiSevenDaySkinAndFinishGuard() {
        VoucherEconomy w = wallet(31L);
        M12OwnershipState o = new M12OwnershipState(31L, 1);
        M12AcquisitionState a = acqState(31L, w);
        M12GuideOps g = new M12GuideOps(new M12GuideState(31L, 1), o, a, w);
        assertFalse(g.finishGuide(1000L));
        assertTrue(g.begin(1000L));
        assertTrue(g.claimStartupMail(1000L));
        assertEquals(5, g.claimFiveTigers(POOL, 1000L));
        assertTrue(g.claimPermanentHuangGai(1000L));
        assertTrue(o.owns(1682));
        assertEquals(209, g.claimSevenDay("神刘备", POOL, 1000L));
        assertTrue(g.claimDiaochanLegendSkin(1000L));
        assertTrue(a.ownedSkins.contains(M12GuideState.DIAOCHAN_LEGEND_SKIN));
        assertTrue(g.finishGuide(1000L));
        assertFalse(g.finishGuide(1000L));
        assertTrue(g.state.guideDone);
    }

    @Test
    void recruitAlwaysGrantsUnownedAndVoucherSpendIsOneToOne() {
        VoucherEconomy w = wallet(41L);
        w.claimStartupMail();
        M12OwnershipState o = new M12OwnershipState(41L, 1);
        M12AcquisitionState a = acqState(41L, w);
        M12AcquisitionOps ops = new M12AcquisitionOps(a, o, w);
        w.state.items.remove("recruit_ticket");
        long before = w.balance();
        int cid = ops.recruit(POOL);
        assertTrue(cid >= 0);
        assertTrue(o.owns(cid));
        assertEquals(before - M12AcquisitionCatalog.PRICE_RECRUIT_TICKET, w.balance());
        assertEquals("武将招募", w.state.ledger.get(w.state.ledger.size() - 1).category());
    }

    @Test
    void naxianProgressIndependentAndPityAtTarget() {
        VoucherEconomy w = wallet(51L);
        w.claimStartupMail();
        M12OwnershipState o = new M12OwnershipState(51L, 1);
        M12AcquisitionState a = acqState(51L, w);
        M12AcquisitionOps ops = new M12AcquisitionOps(a, o, w);
        w.state.balance += 100_000L;
        for (int day = 0; day < 12; day++) {
            ops.naxianDraw(25, 10, POOL);
            a.nextDay();
        }
        assertEquals(120, a.naxianProgressById.get(25));
        assertTrue(o.owns(25));
        assertEquals(0, a.naxianProgressById.getOrDefault(1, 0));
        assertFalse(ops.naxianDraw(1, 10, POOL).startsWith("DAILY_LIMIT"));
        assertEquals("DAILY_LIMIT", ops.naxianDraw(1, 10, POOL));
    }

    @Test
    void prayerPublicitySumsToOfficialHundredPercent() {
        assertEquals(100.0, M12AcquisitionCatalog.prayerProbabilitySum(), 1e-9);
        assertEquals(10, M12AcquisitionCatalog.PRAY_PUBLICITY.size());
    }

    @Test
    void memberFreePrayRespectsTwentyFourHourCooldown() {
        VoucherEconomy w = wallet(61L);
        w.claimStartupMail();
        M12OwnershipState o = new M12OwnershipState(61L, 1);
        assertTrue(o.activateMember(1, M12AcquisitionCatalog.PRICE_MEMBER, w));
        M12AcquisitionState a = acqState(61L, w);
        M12AcquisitionOps ops = new M12AcquisitionOps(a, o, w);
        assertTrue(ops.pray(POOL, List.of("40250100"), 1000L).startsWith("FREE|"));
        String second = ops.pray(POOL, List.of("40250100"), 1000L);
        assertFalse(second.startsWith("FREE|"));
        a.nextDay();
        assertTrue(ops.pray(POOL, List.of("40250100"), 1000L + M12AcquisitionCatalog.PRAY_MEMBER_CD_MS)
                .startsWith("FREE|"));
        assertEquals(3, a.prayResults.size());
    }

    @Test
    void acquisitionStateTraceIsDeterministicForTwoRuns() {
        String t1 = runAcqTrace(71L);
        String t2 = runAcqTrace(71L);
        assertEquals(t1, t2);
        assertTrue(t1.startsWith("M12ACQ"));
    }

    private static String runAcqTrace(long seed) {
        VoucherEconomy w = wallet(seed);
        w.claimStartupMail();
        M12OwnershipState o = new M12OwnershipState(seed, 1);
        M12AcquisitionState a = acqState(seed, w);
        M12AcquisitionOps ops = new M12AcquisitionOps(a, o, w);
        ops.recruit(POOL);
        ops.naxianDraw(25, 1, POOL);
        ops.pray(POOL, List.of("40250100"), 1000L);
        ops.claimRankReward("校尉");
        ops.claimPassBox(POOL);
        return a.stateTrace() + "|" + o.stateTrace() + "|" + w.state.stateTrace();
    }

    @Test
    void rankRewardNeverGrantsPermanentGeneral() {
        VoucherEconomy w = wallet(81L);
        w.claimStartupMail();
        M12OwnershipState o = new M12OwnershipState(81L, 1);
        M12AcquisitionState a = acqState(81L, w);
        M12AcquisitionOps ops = new M12AcquisitionOps(a, o, w);
        int before = a.items.getOrDefault("recruit_ticket", 0);
        assertTrue(ops.claimRankReward("国都护"));
        assertFalse(ops.claimRankReward("国都护"));
        assertTrue(o.ownedGenerals.isEmpty());
        assertEquals(before + 3, a.items.getOrDefault("recruit_ticket", 0));
    }

    @Test
    void acquisitionCatalogChannelsCoverOfficialList() {
        assertTrue(M12AcquisitionCatalog.ACQUISITION_CHANNELS.containsAll(
                List.of("招募令", "纳贤令", "祈福", "将符商店", "神奇黄豆", "战令宝箱",
                        "月卡宝箱", "官阶奖励", "等级限免", "会员福利", "牌局掉落", "PVE兑换")));
        assertTrue(M12AcquisitionCatalog.RANK_REWARDS.keySet().containsAll(
                List.of("校尉", "将军", "国都护")));
    }
}
