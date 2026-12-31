package com.sgsreplica.core.m12;

import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.core.m8.VoucherIncomeConfig;
import com.sgsreplica.core.m8.VoucherMailConfig;
import com.sgsreplica.core.m8.VoucherState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/** M12 P2 验收：引导防重、拥有权、招募纳贤保底、祈福概率、代金券 1:1 与双线素材。 */
class M12P2AcceptanceTest {
    private static final List<Integer> POOL = List.of(2, 3, 5, 6, 27, 25, 1682, 209, 1, 4, 7, 8);

    private static VoucherEconomy wallet(long seed) {
        VoucherState vs = new VoucherState(seed, 1, new TreeMap<>());
        VoucherEconomy w = new VoucherEconomy(vs, new VoucherMailConfig(), new VoucherIncomeConfig());
        w.claimStartupMail();
        return w;
    }

    private static Bundle bundle(long seed) {
        VoucherEconomy w = wallet(seed);
        M12OwnershipState o = new M12OwnershipState(seed, 1);
        M12AcquisitionState a = new M12AcquisitionState(seed, 1, w.state.items);
        M12GuideState g = new M12GuideState(seed, 1);
        return new Bundle(w, o, a, g, new M12GuideOps(g, o, a, w), new M12AcquisitionOps(a, o, w));
    }

    private record Bundle(VoucherEconomy w, M12OwnershipState o, M12AcquisitionState a,
                          M12GuideState g, M12GuideOps guideOps, M12AcquisitionOps acqOps) {
    }

    @Test
    void welcomeAndMailStepsAreIdempotent() {
        Bundle b = bundle(101L);
        assertTrue(b.guideOps.begin(1000L));
        assertFalse(b.guideOps.begin(1000L));
        assertTrue(b.guideOps.claimStartupMail(1000L));
        assertFalse(b.guideOps.claimStartupMail(1000L));
        assertEquals(10_000L, b.w.balance());
        assertEquals(2, b.g.claimedSteps.size());
    }

    @Test
    void fiveTigersGrantExactlyFiveStandardCids() {
        Bundle b = bundle(102L);
        assertEquals(5, b.guideOps.claimFiveTigers(POOL, 1000L));
        assertTrue(b.o.ownedGenerals.containsAll(M12GuideState.FIVE_TIGERS));
        assertEquals(0, b.guideOps.claimFiveTigers(POOL, 1000L));
    }

    @Test
    void newbieHundredFiftyDrawsNoDuplicateAndNeverTouchesOwned() {
        Bundle b = bundle(103L);
        b.guideOps.claimFiveTigers(POOL, 1000L);
        int n = 0;
        int last;
        while ((last = b.guideOps.drawNewbieOne(POOL, 1000L)) >= 0) {
            assertTrue(b.o.owns(last));
            assertTrue(b.g.newbieDrawCids.contains(last));
            n++;
        }
        assertEquals(7, n);
        assertTrue(b.g.newbieDrawCids.stream().noneMatch(M12GuideState.FIVE_TIGERS::contains));
        assertEquals(143, b.g.drawsRemaining);
    }

    @Test
    void permanentHuangGaiAndSevenDayAndSkinClaimOnce() {
        Bundle b = bundle(104L);
        assertTrue(b.guideOps.claimPermanentHuangGai(1000L));
        assertFalse(b.guideOps.claimPermanentHuangGai(1000L));
        assertTrue(b.o.owns(1682));
        assertEquals(209, b.guideOps.claimSevenDay("神刘备", POOL, 1000L));
        assertEquals(-1, b.guideOps.claimSevenDay("神刘备", POOL, 1000L));
        assertTrue(b.guideOps.claimDiaochanLegendSkin(1000L));
        assertFalse(b.guideOps.claimDiaochanLegendSkin(1000L));
        assertTrue(b.a.ownedSkins.contains(M12GuideState.DIAOCHAN_LEGEND_SKIN));
    }

    @Test
    void guideFinishRequiresWelcomeMailTigersAndHuangGai() {
        Bundle b = bundle(105L);
        assertFalse(b.guideOps.finishGuide(1000L));
        b.guideOps.begin(1000L);
        b.guideOps.claimStartupMail(1000L);
        b.guideOps.claimFiveTigers(POOL, 1000L);
        assertFalse(b.guideOps.finishGuide(1000L));
        b.guideOps.claimPermanentHuangGai(1000L);
        assertTrue(b.guideOps.finishGuide(1000L));
        assertFalse(b.guideOps.finishGuide(1000L));
        assertTrue(b.g.guideDone);
    }

    @Test
    void strictModesRejectUnownedAndPracticeAcceptsTrial() {
        Bundle b = bundle(106L);
        b.guideOps.claimFiveTigers(POOL, 1000L);
        for (String mode : M12OwnershipState.STRICT_MODES) {
            assertTrue(b.o.canDeploy(2, mode));
            assertFalse(b.o.canDeploy(25, mode));
            assertEquals(M12OwnershipState.LABEL_LOCKED, b.o.deployLabel(25, mode));
        }
        assertTrue(b.o.addTrial(25));
        assertTrue(b.o.canDeploy(25, M12OwnershipState.MODE_PRACTICE));
        assertEquals(M12OwnershipState.LABEL_TRIAL, b.o.deployLabel(25, M12OwnershipState.MODE_PRACTICE));
    }

    @Test
    void levelFreePoolAtOfficialLevelsNeverWritesOwned() {
        Bundle b = bundle(107L);
        b.o.setPlayerLevel(15);
        assertTrue(b.o.levelFreeGenerals.contains(5));
        b.o.setPlayerLevel(35);
        assertTrue(b.o.levelFreeGenerals.contains(2));
        b.o.setPlayerLevel(45);
        assertTrue(b.o.levelFreeGenerals.contains(1682));
        b.o.setPlayerLevel(60);
        assertTrue(b.o.levelFreeGenerals.contains(209));
        b.o.setPlayerLevel(75);
        assertTrue(b.o.levelFreeGenerals.contains(27));
        b.o.setPlayerLevel(90);
        assertTrue(b.o.levelFreeGenerals.contains(209));
        assertTrue(b.o.ownedGenerals.isEmpty());
    }

    @Test
    void memberTrialNeverWritesOwned() {
        Bundle b = bundle(108L);
        assertTrue(b.o.activateMember(1, M12AcquisitionCatalog.PRICE_MEMBER, b.w));
        assertTrue(b.o.memberTrialGenerals.contains(209));
        assertFalse(b.o.owns(209));
        assertEquals(M12OwnershipState.LABEL_MEMBER_TRIAL, b.o.deployLabel(209, "练习"));
    }

    @Test
    void recruitVoucherPurchaseAndGuaranteedUnowned() {
        Bundle b = bundle(109L);
        b.w.state.items.remove("recruit_ticket");
        long before = b.w.balance();
        int cid = b.acqOps.recruit(POOL);
        assertTrue(cid >= 0);
        assertTrue(b.o.owns(cid));
        assertEquals(before - M12AcquisitionCatalog.PRICE_RECRUIT_TICKET, b.w.balance());
        assertEquals("武将招募", b.w.state.ledger.get(b.w.state.ledger.size() - 1).category());
    }

    @Test
    void recruitRefundWhenAllOwned() {
        Bundle b = bundle(110L);
        b.o.grantOwnedAll(POOL);
        int before = b.a.items.getOrDefault("recruit_ticket", 0);
        assertEquals(-1, b.acqOps.recruit(POOL));
        assertEquals(before, b.a.items.getOrDefault("recruit_ticket", 0));
    }

    @Test
    void naxianDailyFirstTwoDiscountsAndTenDrawCap() {
        Bundle b = bundle(111L);
        b.w.state.balance = 100_000L;
        String first = b.acqOps.naxianDraw(25, 10, POOL);
        assertTrue(first.startsWith("PROGRESS") || first.startsWith("NEW_GENERAL"));
        assertEquals(M12AcquisitionCatalog.NAXIAN_FIRST_DISCOUNT * 10,
                b.w.state.ledger.get(b.w.state.ledger.size() - 1).amount());
        assertEquals("DAILY_LIMIT", b.acqOps.naxianDraw(25, 1, POOL));
        b.a.nextDay();
        b.acqOps.naxianDraw(25, 1, POOL);
        assertEquals(M12AcquisitionCatalog.NAXIAN_FIRST_DISCOUNT,
                b.w.state.ledger.get(b.w.state.ledger.size() - 1).amount());
        b.acqOps.naxianDraw(25, 1, POOL);
        assertEquals(M12AcquisitionCatalog.NAXIAN_SECOND_DISCOUNT,
                b.w.state.ledger.get(b.w.state.ledger.size() - 1).amount());
    }

    @Test
    void naxianProgressIndependentPerGeneralAndPityAtTarget() {
        Bundle b = bundle(112L);
        b.w.state.balance = 1_000_000L;
        for (int day = 0; day < 12; day++) {
            b.acqOps.naxianDraw(25, 10, POOL);
            b.a.nextDay();
        }
        assertEquals(120, b.a.naxianProgressById.get(25));
        assertTrue(b.o.owns(25));
        assertEquals(0, b.a.naxianProgressById.getOrDefault(1, 0));
    }

    @Test
    void prayerPublicityMatchesOfficialTenItems() {
        Map<String, Double> p = M12AcquisitionCatalog.PRAY_PUBLICITY;
        assertEquals(10, p.size());
        assertEquals(0.10, p.get("祈福武将"));
        assertEquals(0.27, p.get("限定武将"));
        assertEquals(26.12, p.get("其他道具"));
        assertEquals(100.0, M12AcquisitionCatalog.prayerProbabilitySum(), 1e-9);
    }

    @Test
    void memberFreePrayOncePerDayWithTwentyFourHourCd() {
        Bundle b = bundle(113L);
        b.o.activateMember(1, M12AcquisitionCatalog.PRICE_MEMBER, b.w);
        assertTrue(b.acqOps.pray(POOL, List.of("40250100"), 1000L).startsWith("FREE|"));
        assertFalse(b.acqOps.pray(POOL, List.of("40250100"), 1000L).startsWith("FREE|"));
        b.a.nextDay();
        assertTrue(b.acqOps.pray(POOL, List.of("40250100"),
                1000L + M12AcquisitionCatalog.PRAY_MEMBER_CD_MS).startsWith("FREE|"));
    }

    @Test
    void voucherOneToOneExpenseCategoriesIncludeNewDestinations() {
        assertTrue(VoucherIncomeConfig.M12_EXPENSE_TARGETS.containsAll(
                List.of("武将招募", "纳贤", "祈福", "皮肤", "PVE")));
        Bundle b = bundle(114L);
        long before = b.w.balance();
        assertTrue(b.acqOps.buyTicket("pray_lamp"));
        assertEquals(before - M12AcquisitionCatalog.PRICE_PRAY_LAMP, b.w.balance());
        assertEquals("祈福", b.w.state.ledger.get(b.w.state.ledger.size() - 1).category());
    }

    @Test
    void rankRewardsNeverDirectlyGrantPermanentGeneral() {
        Bundle b = bundle(115L);
        assertTrue(b.acqOps.claimRankReward("校尉"));
        assertTrue(b.acqOps.claimRankReward("将军"));
        assertTrue(b.acqOps.claimRankReward("国都护"));
        assertFalse(b.acqOps.claimRankReward("国都护"));
        assertTrue(b.o.ownedGenerals.isEmpty());
        assertTrue(b.a.items.containsKey("skin_pack"));
    }

    @Test
    void passBoxMonthBoxJiangFuAndHuangDouCloseLoop() {
        Bundle b = bundle(116L);
        assertFalse(b.acqOps.claimPassBox(POOL).equals("ALREADY"));
        assertEquals("ALREADY", b.acqOps.claimPassBox(POOL));
        b.a.items.merge("month_card", 1, Integer::sum);
        assertTrue(b.acqOps.claimMonthBox(12, POOL) > 0);
        b.a.items.merge("jiang_fu", 100, Integer::sum);
        assertTrue(b.acqOps.exchangeJiangFu(25, 50, POOL));
        assertFalse(b.acqOps.exchangeJiangFu(6, 200, POOL));
        b.a.items.merge("magic_bean", 1, Integer::sum);
        assertTrue(b.acqOps.openHuangDou(POOL) >= 0);
    }

    @Test
    void memberLoginRewardsAndMatchDropUseAuthoritativeWallet() {
        Bundle b = bundle(117L);
        b.o.activateMember(1, M12AcquisitionCatalog.PRICE_MEMBER, b.w);
        b.o.recordMemberLogin(1);
        assertTrue(b.acqOps.claimMemberLogin(3));
        assertFalse(b.acqOps.claimMemberLogin(3));
        assertTrue(b.acqOps.claimMemberLogin(5));
        assertTrue(b.a.items.containsKey("rare_seal_box"));
        long before = b.w.balance();
        assertTrue(b.acqOps.recordMatchDrop("身份", true) > 0);
        assertTrue(b.w.balance() > before);
    }

    @Test
    void acquisitionAndOwnershipTracesDeterministicTwoRuns() {
        assertEquals(runTrace(118L), runTrace(118L));
    }

    private static String runTrace(long seed) {
        Bundle b = bundle(seed);
        b.guideOps.claimStartupMail(1000L);
        b.guideOps.claimFiveTigers(POOL, 1000L);
        b.acqOps.recruit(POOL);
        b.acqOps.naxianDraw(25, 10, POOL);
        b.acqOps.pray(POOL, List.of("40250100"), 1000L);
        return b.g.stateTrace() + "|" + b.o.stateTrace() + "|" + b.a.stateTrace()
                + "|" + b.w.state.stateTrace();
    }

    @Test
    void acquisitionCatalogChannelsAndAcquisitionLabel() {
        assertEquals(12, M12AcquisitionCatalog.ACQUISITION_CHANNELS.size());
        assertTrue(M12AcquisitionCatalog.ACQUISITION_CHANNELS.contains(
                M12AcquisitionCatalog.acquisitionLabelFor(2)));
    }
}
