package com.sgsreplica.core.m3;

import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.skill.YinLeiSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/** B2-0 P1 框架先做先测：通用伤害加成/限量亮牌/外部实体牌接口与免费解锁状态机、落盘。 */
class B20P1FrameworkTest {
    @TempDir
    Path tempDir;

    private GameEngine newEngine(long seed) {
        List<Hero> heroes = new ArrayList<>();
        heroes.add(new Hero(1682, "谋黄盖", 4, List.of(), 1, 3));
        for (int i = 0; i < 4; i++) {
            heroes.add(new Hero(600 + i, "测试将" + i, 4, List.of(), 1, 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, StandardDeck.buildWithJunZheng());
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
            p.getHand().clear();
            p.setHp(p.getMaxHp());
        }
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        return e;
    }

    @Test
    void clientDamageCardSetMatchesLuaHurtSkillsExactFive() {
        assertTrue(HandCardDamageBonus.isClientDamageCard(new Card(1, 1, 1, "杀", Suit.HEART, 5)));
        assertTrue(HandCardDamageBonus.isClientDamageCard(new Card(2, 2, 8, "决斗", Suit.SPADE, 1)));
        assertTrue(HandCardDamageBonus.isClientDamageCard(new Card(3, 3, 9, "南蛮入侵", Suit.SPADE, 7)));
        assertTrue(HandCardDamageBonus.isClientDamageCard(new Card(4, 4, 10, "万箭齐发", Suit.HEART, 1)));
        assertTrue(HandCardDamageBonus.isClientDamageCard(new Card(5, 5, 83, "火攻", Suit.HEART, 2)));
        assertFalse(HandCardDamageBonus.isClientDamageCard(new Card(6, 6, 2, "闪", Suit.HEART, 2)));
        assertFalse(HandCardDamageBonus.isClientDamageCard(new Card(7, 7, 3, "桃", Suit.HEART, 7)));
        assertFalse(HandCardDamageBonus.isClientDamageCard(new Card(8, 8, 7, "无中生有", Suit.HEART, 7)));
        assertFalse(HandCardDamageBonus.isClientDamageCard(null));
    }

    @Test
    void handBonusStacksPerPhysicalUidAndSkipsNonDamageAndExcluded() {
        GameEngine e = newEngine(101L);
        Player p = e.getState().getCurrentPlayer();
        Card sha1 = new Card(501, 6, 1, "杀", Suit.HEART, 5);
        Card sha2 = new Card(502, 6, 1, "杀", Suit.SPADE, 8);
        Card duel = new Card(503, 1, 8, "决斗", Suit.SPADE, 1);
        Card shan = new Card(504, 2, 2, "闪", Suit.HEART, 2);
        p.getHand().addAll(List.of(sha1, sha2, duel, shan));
        assertEquals(3, HandCardDamageBonus.applyToHand(e.getState(), p.getSeatId(), p.getHand(), -1, 1));
        assertEquals(2, HandCardDamageBonus.applyToHand(e.getState(), p.getSeatId(), p.getHand(), sha1.getUid(), 1));
        assertEquals(1, HandCardDamageBonus.bonusOf(e.getState(), p.getSeatId(), sha1));
        assertEquals(2, HandCardDamageBonus.bonusOf(e.getState(), p.getSeatId(), duel));
        assertEquals(2, HandCardDamageBonus.bonusOf(e.getState(), p.getSeatId(), sha2));
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), p.getSeatId(), shan));
    }

    @Test
    void bonusIsHandSnapshotNotAppliedToCardsDrawnAfterTriggerAndClearsOnTurnEnd() {
        GameEngine e = newEngine(102L);
        Player p = e.getState().getCurrentPlayer();
        Card shaOld = new Card(511, 6, 1, "杀", Suit.HEART, 5);
        p.getHand().add(shaOld);
        HandCardDamageBonus.applyToHand(e.getState(), p.getSeatId(), p.getHand(), -1, 1);
        Card shaNew = new Card(512, 6, 1, "杀", Suit.SPADE, 9);
        p.getHand().add(shaNew);
        assertEquals(1, HandCardDamageBonus.bonusOf(e.getState(), p.getSeatId(), shaOld));
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), p.getSeatId(), shaNew));
        String traceBefore = e.getState().toTraceString();
        assertTrue(traceBefore.contains("tm:hdb:"), "加成缓存写入 globalMarks 从而进入牌局 stateTrace");
        YinLeiSupport.clearTurnRestrictions(e.getState());
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), p.getSeatId(), shaOld));
        assertFalse(e.getState().toTraceString().contains("tm:hdb:"));
    }

    @Test
    void bonusPerSeatIsolationAndClearOwnerOnlyRemovesTargetSeat() {
        GameEngine e = newEngine(103L);
        Player a = e.getState().getSeatById(e.getState().getSeats().get(0).getSeatId());
        Player b = e.getState().getSeats().get(1);
        Card x = new Card(521, 6, 1, "杀", Suit.CLUB, 3);
        HandCardDamageBonus.applyToHand(e.getState(), a.getSeatId(), List.of(x), -1, 1);
        HandCardDamageBonus.applyToHand(e.getState(), b.getSeatId(), List.of(x), -1, 2);
        assertEquals(1, HandCardDamageBonus.bonusOf(e.getState(), a.getSeatId(), x));
        assertEquals(2, HandCardDamageBonus.bonusOf(e.getState(), b.getSeatId(), x));
        HandCardDamageBonus.clearOwner(e.getState(), a.getSeatId());
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), a.getSeatId(), x));
        assertEquals(2, HandCardDamageBonus.bonusOf(e.getState(), b.getSeatId(), x));
    }

    @Test
    void deckTopRevealLimitCapsCountAndProducesDeterministicTrace() {
        GameEngine e = newEngine(104L);
        Player p = e.getState().getCurrentPlayer();
        int deckBefore = e.getState().getDrawPile().size();
        int handBefore = p.getHand().size();
        DeckTopRevealLimit s = new DeckTopRevealLimit(p.getSeatId(), 3);
        for (int i = 0; i < 3; i++) {
            assertNotNull(s.revealOne(e));
        }
        assertTrue(s.hasReachedLimit());
        assertNull(s.revealOne(e), "达到存活人数上限后不再亮牌");
        assertEquals(3, s.revealCount());
        assertEquals(deckBefore - 3, e.getState().getDrawPile().size());
        assertEquals(handBefore, p.getHand().size(), "亮牌不等于摸牌，不直接进手牌");
        assertTrue(s.stateTrace().contains("max=3,cnt=3"));
        s.finish("DONE_TEST");
        assertTrue(s.isFinished());
    }

    @Test
    void deckTopRevealZeroLimitAndEmptyDeckHandledSafely() {
        GameEngine e = newEngine(105L);
        DeckTopRevealLimit zero = new DeckTopRevealLimit(1, 0);
        assertTrue(zero.isFinished());
        assertNull(zero.revealOne(e));
        // 清空牌堆与弃牌堆测试 DECK_EMPTY 分支
        e.getState().getDrawPile().draw(e.getState().getDrawPile().size());
        e.getState().getDiscardPile().clear();
        DeckTopRevealLimit s = new DeckTopRevealLimit(1, 5);
        assertNull(s.revealOne(e));
        assertTrue(s.isFinished());
        assertEquals("DECK_EMPTY", s.finishReason());
    }

    @Test
    void legalExternalTargetsAndPlayExternalCardResolvesShaThroughStack() {
        GameEngine e = newEngine(106L);
        Player p = e.getState().getCurrentPlayer();
        Card sha = null;
        for (Card c : e.getState().getDrawPile().snapshot()) {
            if (c.isSha()) {
                sha = c;
                break;
            }
        }
        assertNotNull(sha);
        e.getState().getDrawPile().removeCard(sha);
        List<Integer> legal = e.legalTargetsForExternalCard(p, sha);
        assertFalse(legal.isEmpty());
        assertFalse(legal.contains(p.getSeatId()));
        final int shaUid = sha.getUid();
        assertFalse(e.playExternalCard(p, sha, List.of(p.getSeatId()), "quzhou_test"), "不能对自己使用杀，预检拒绝");
        assertFalse(p.getHand().contains(sha));
        assertTrue(e.playExternalCard(p, sha, List.of(legal.get(0)), "quzhou_test"));
        assertEquals(1, p.getTurnFlags().getShaUsed(), "趋舟使用杀走正式结算管线并计入出杀次数");
        boolean inDiscard = e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == shaUid);
        assertTrue(inDiscard, "结算完毕的实体杀进入弃牌堆");
    }

    @Test
    void mailFirstLoginDeliveredOnceAndClaimGrantsPermanentMouhgAnd150Tickets() {
        TreeMap<String, Integer> items = new TreeMap<>();
        FreeSssUnlockConfig cfg = FreeSssUnlockConfig.officialWindow();
        FreeSssUnlockState st = new FreeSssUnlockState(20261229L, 1, cfg.mailTitle(), items);
        FreeSssUnlockOps ops = new FreeSssUnlockOps(st, cfg);
        ops.ensureStartupMail();
        assertEquals(1, ops.unreadMailCount());
        assertTrue(ops.claimMouHuangGaiGift(1_777_597_200_000L, "权威时间"));
        assertFalse(ops.claimMouHuangGaiGift(1_777_597_200_001L, "权威时间"), "重复领取永久谋黄盖被拒");
        assertTrue(st.mailClaimed && st.mouHuangGaiOwned && !st.mailUnread);
        assertEquals(150, st.recruitTicketsLeft);
        assertEquals(Integer.valueOf(150), items.get("recruit_ticket"));
        assertTrue(st.recruitState.ownedGenerals.contains("cid:1682"));
        assertTrue(st.stateTrace().contains("mhg=true"));
        assertTrue(st.stateTrace().contains("权威时间"));
    }

    @Test
    void recruit150UsesM52TicketBranchWithoutSpendingYuanbaoAndCannotExceed150() {
        FreeSssUnlockConfig cfg = FreeSssUnlockConfig.officialWindow();
        FreeSssUnlockState st = new FreeSssUnlockState(77L, 1, cfg.mailTitle(), new TreeMap<>());
        FreeSssUnlockOps ops = new FreeSssUnlockOps(st, cfg);
        assertEquals(0, ops.runFreeRecruit(10, 1000L), "未领邮件无免费抽额度");
        ops.claimMouHuangGaiGift(1_777_597_200_000L, "权威时间");
        long yuanBefore = st.recruitState.yuanbao;
        assertEquals(60, ops.runFreeRecruit(60, 1001L));
        assertEquals(90, st.recruitTicketsLeft);
        assertEquals(0, ops.runFreeRecruit(0, 1002L));
        assertEquals(90, ops.runFreeRecruit(200, 1003L), "单次请求超过剩余额度时按剩余额度截断");
        assertEquals(0, ops.runFreeRecruit(1, 1004L));
        assertEquals(150, st.recruitTotalDraws);
        assertEquals(yuanBefore, st.recruitState.yuanbao, "M5-2 TICKET 分支零假元宝消耗");
        assertEquals(0, st.recruitState.naxianDiscountUsedToday);
        assertEquals(150, st.recruitNewGenerals + st.recruitDupShards + st.recruitNormalBoxes);
    }

    @Test
    void shenDianOfficialWindowBoundariesTasksDedupAndDuplicateRedeem() {
        FreeSssUnlockConfig cfg = FreeSssUnlockConfig.officialWindow();
        FreeSssUnlockState st = new FreeSssUnlockState(88L, 1, cfg.mailTitle(), new TreeMap<>());
        FreeSssUnlockOps ops = new FreeSssUnlockOps(st, cfg);
        long start = FreeSssUnlockConfig.SHEN_DIAN_637_START_MS;
        long end = FreeSssUnlockConfig.SHEN_DIAN_637_END_MS;
        assertFalse(ops.redeemShenDianWei(start - 1L, "离线仿真时间"));
        assertEquals("WINDOW_CLOSED", st.lastRedeemResult);
        assertFalse(ops.redeemShenDianWei(start, "离线仿真时间"));
        assertEquals("MARKS_NOT_ENOUGH", st.lastRedeemResult);
        assertTrue(ops.completeActiveTask("act_daily_login"));
        assertFalse(ops.completeActiveTask("act_daily_login"), "同活跃任务重复完成不重复发印记");
        assertFalse(ops.completeActiveTask("unknown_task"));
        ops.completeActiveTask("act_play_match");
        ops.completeActiveTask("act_atlas_open");
        assertEquals(3, st.shendianMarks);
        assertTrue(ops.redeemShenDianWei(end, "权威时间"), "窗口最后一毫秒含端点可兑换");
        assertTrue(st.shendianOwned);
        assertEquals(0, st.shendianMarks);
        assertFalse(ops.redeemShenDianWei(end - 100L, "权威时间"));
        assertEquals("ALREADY_OWNED", st.lastRedeemResult);
    }

    @Test
    void windowAfterEndRejectedAndLocalSimWindowCoversCurrentSimDate() {
        FreeSssUnlockConfig off = FreeSssUnlockConfig.officialWindow();
        FreeSssUnlockState st = new FreeSssUnlockState(1L, 1, off.mailTitle(), new TreeMap<>());
        FreeSssUnlockOps ops = new FreeSssUnlockOps(st, off);
        st.shendianMarks = 10;
        assertFalse(ops.redeemShenDianWei(FreeSssUnlockConfig.SHEN_DIAN_637_END_MS + 1L, "权威时间"));
        FreeSssUnlockConfig sim = FreeSssUnlockConfig.localSimWindow();
        assertEquals("2026-12-01 00:00:00", epochText(sim.windowStartMs()));
        assertEquals("2026-12-31 23:59:59", epochText(sim.windowEndMs()));
    }

    @Test
    void storeRoundTripPreservesExactStateTraceAndM52Trace() {
        FreeSssUnlockConfig cfg = FreeSssUnlockConfig.localSimWindow();
        TreeMap<String, Integer> items = new TreeMap<>();
        FreeSssUnlockState st = new FreeSssUnlockState(999L, 5, cfg.mailTitle(), items);
        FreeSssUnlockOps ops = new FreeSssUnlockOps(st, cfg);
        ops.claimMouHuangGaiGift(cfg.windowStartMs() + 1000L, "离线仿真时间");
        ops.runFreeRecruit(25, cfg.windowStartMs() + 2000L);
        ops.completeActiveTask("act_daily_login");
        Path f = tempDir.resolve("b20.properties");
        FreeSssUnlockStore.save(f, st);
        FreeSssUnlockState loaded = FreeSssUnlockStore.load(f, 1L, 1, cfg.mailTitle(), new TreeMap<>());
        assertEquals(st.stateTrace(), loaded.stateTrace());
        assertEquals(st.recruitState.stateTrace(), loaded.recruitState.stateTrace());
        // 重读后再重复领取与重复招募均幂等拒绝
        FreeSssUnlockOps ops2 = new FreeSssUnlockOps(loaded, cfg);
        assertFalse(ops2.claimMouHuangGaiGift(999L, "重读"));
        assertEquals(0, ops2.runFreeRecruit(0, 999L));
        assertFalse(ops2.completeActiveTask("act_daily_login"));
    }

    @Test
    void deterministicTwoRunsSameActionsProduceIdenticalUnlockTrace() {
        FreeSssUnlockConfig cfg = FreeSssUnlockConfig.localSimWindow();
        String[] runs = new String[2];
        for (int r = 0; r < 2; r++) {
            FreeSssUnlockState st = new FreeSssUnlockState(123456L, 3, cfg.mailTitle(), new TreeMap<>());
            FreeSssUnlockOps ops = new FreeSssUnlockOps(st, cfg);
            ops.claimMouHuangGaiGift(cfg.windowStartMs() + 50L, "离线仿真时间");
            ops.runFreeRecruit(150, cfg.windowStartMs() + 60L);
            ops.completeActiveTask("act_daily_login");
            ops.redeemShenDianWei(cfg.windowStartMs() + 100L, "离线仿真时间");
            runs[r] = st.stateTrace();
        }
        assertEquals(runs[0], runs[1]);
    }

    private static String epochText(long ms) {
        return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .withZone(java.time.ZoneId.of("Asia/Shanghai")).format(java.time.Instant.ofEpochMilli(ms));
    }
}
