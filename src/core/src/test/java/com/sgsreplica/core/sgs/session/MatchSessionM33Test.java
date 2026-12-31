package com.sgsreplica.core.sgs.session;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-3 T1/T3/T4 单测：统一操作意图、UiPlayerController 桥接、可选人数选将、暗置快照与暗置 AI 不读身份。 */
class MatchSessionM33Test {

    private static java.util.concurrent.ThreadPoolExecutor newPool() {
        return new java.util.concurrent.ThreadPoolExecutor(1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
                new java.util.concurrent.LinkedBlockingQueue<>());
    }

    private static List<com.sgsreplica.core.sgs.model.Hero> localHeroes() {
        List<com.sgsreplica.core.sgs.model.Hero> out = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            out.add(new com.sgsreplica.core.sgs.model.Hero(i, "武将" + i, 4, List.of()));
        }
        return out;
    }

    private static List<Card> localDeck(int n) {
        List<Card> out = new ArrayList<>();
        String[] names = {"杀", "闪", "桃", "过河拆桥"};
        Suit[] suits = {Suit.HEART, Suit.DIAMOND, Suit.SPADE, Suit.CLUB};
        for (int i = 0; i < n; i++) {
            out.add(Card.of(3000 + i, names[i % names.length], suits[i % 4], (i % 13) + 1));
        }
        return out;
    }

    private static Request req(RequestType type, List<Card> cands, int min, int max, String purpose,
                               Map<String, String> extra) {
        Map<String, String> attrs = new java.util.LinkedHashMap<>(extra);
        attrs.put("purpose", purpose);
        return Request.of(type, 1, 2, 1, cands, min, max, attrs);
    }

    private static List<Card> cards() {
        return List.of(Card.of(9001, "杀", Suit.CLUB, 3), Card.of(9002, "闪", Suit.HEART, 5),
                Card.of(9003, "桃", Suit.HEART, 6));
    }

    // ---------- T3 操作意图状态机 ----------

    @Test
    void intentSelectCardToggleAndMaxCountClamp() {
        IntentMachine m = new IntentMachine();
        List<Card> cs = cards();
        Request r = req(RequestType.SHAN, cs, 0, 2, "sha", Map.of());
        assertNull(m.apply(OperationIntent.selectCard(9001), r));
        assertNull(m.apply(OperationIntent.selectCard(9002), r));
        assertEquals(List.of(9001, 9002), m.getDraftCardUids());
        // 达到 maxCount=2 后再选第三张，替换最早选中项，总数不超上限
        m.apply(OperationIntent.selectCard(9003), r);
        assertEquals(2, m.getDraftCardUids().size());
        assertEquals(List.of(9002, 9003), m.getDraftCardUids());
        // 再点一次取消选中
        m.apply(OperationIntent.selectCard(9002), r);
        assertEquals(List.of(9003), m.getDraftCardUids());
        // 非候选 uid 不可选
        m.apply(OperationIntent.selectCard(99999), r);
        assertEquals(List.of(9003), m.getDraftCardUids());
    }

    @Test
    void intentRespondCardSubmitsImmediatelyWithOption() {
        IntentMachine m = new IntentMachine();
        List<Card> cs = cards();
        Request r = req(RequestType.SHA, cs, 0, 1, "sha", Map.of());
        RequestDecision d = m.apply(OperationIntent.respondCard(9001), r);
        assertNotNull(d, "响应出牌意图应立即形成决策");
        assertEquals(List.of(9001), d.getSelectedCardUids());
        assertEquals("use", d.getAction());
        assertTrue(m.getDraftCardUids().isEmpty(), "提交后草稿清空");
    }

    @Test
    void intentCancelConfirmEndPhaseSemanticsByRequestType() {
        IntentMachine m = new IntentMachine();
        List<Card> cs = cards();
        Request play = req(RequestType.PLAY, cs, 0, 4, "play", Map.of());
        m.apply(OperationIntent.selectCard(9001), play);
        // 取消在 PLAY 阶段只清草稿，返回 null 不结束出牌
        assertNull(m.apply(OperationIntent.cancel(), play));
        assertTrue(m.getDraftCardUids().isEmpty());
        assertTrue(m.apply(OperationIntent.endPhase(), play).isPass());

        Request shan = req(RequestType.SHAN, cs, 0, 1, "sha", Map.of());
        assertTrue(m.apply(OperationIntent.cancel(), shan).isPass(), "响应请求中取消表示放弃响应");
        // 响应类无草稿点确定（minCount=0）也返回 pass，不空转卡死
        assertTrue(m.apply(OperationIntent.confirm(), shan).isPass());
    }

    @Test
    void intentConfirmPlayRequiresCardUnlessSkillAction() {
        IntentMachine m = new IntentMachine();
        List<Card> cs = cards();
        Request play = req(RequestType.PLAY, cs, 0, 4, "play", Map.of());
        assertNull(m.apply(OperationIntent.confirm(), play), "出牌阶段未选牌点出牌不提交");
        assertFalse(m.getNotice().isEmpty(), "未选牌给出中文提示");
        m.apply(OperationIntent.selectCard(9001), play);
        m.apply(OperationIntent.selectTarget(2), play);
        RequestDecision d = m.apply(OperationIntent.confirm(), play);
        assertNotNull(d);
        assertEquals(List.of(9001), d.getSelectedCardUids());
        assertEquals(List.of(2), d.getTargetSeatIds());
        // 主动技无牌代价动作（苦肉）可直接确认
        RequestDecision kr = m.apply(OperationIntent.confirmOption("kuRou"), play);
        assertNotNull(kr);
        assertEquals("kuRou", kr.getAction());
    }

    @Test
    void intentChooseCardsMinCountGuardAndBatchSubmit() {
        IntentMachine m = new IntentMachine();
        List<Card> cs = cards();
        Request r = req(RequestType.CHOOSE_CARDS, cs, 2, 2, "discard", Map.of());
        m.apply(OperationIntent.selectCard(9001), r);
        assertNull(m.apply(OperationIntent.confirm(), r), "不足 minCount=2 时不提交弃牌");
        RequestDecision ok = m.apply(OperationIntent.submit(List.of(9001, 9002), List.of(), null), r);
        assertNotNull(ok);
        assertEquals(2, ok.getSelectedCardUids().size());
    }

    @Test
    void intentNonCardOptionPromptsForFanJianYaoWuLiuLi() {
        IntentMachine m = new IntentMachine();
        Request fj = req(RequestType.CONFIRM, List.of(), 0, 1, "fanjian_suit", Map.of());
        RequestDecision d1 = m.apply(OperationIntent.confirmOption("HEART"), fj);
        assertEquals("HEART", d1.getAction());
        Request yw = req(RequestType.CONFIRM, List.of(), 0, 1, "yaoWu_choice", Map.of());
        assertEquals("heal", m.apply(OperationIntent.confirmOption("heal"), yw).getAction());
        Request ll = req(RequestType.CONFIRM, List.of(), 0, 1, "liuli_target", Map.of("candidateSeats", "2,4"));
        assertNull(m.apply(OperationIntent.confirm(), ll), "流离未点目标座位时不提交");
        m.apply(OperationIntent.selectTarget(4), ll);
        RequestDecision dl = m.apply(OperationIntent.confirm(), ll);
        assertEquals(List.of(4), dl.getTargetSeatIds());
    }

    // ---------- T3 UiPlayerController 实现 core PlayerController ----------

    @Test
    void uiPlayerControllerBridgesWorkerThreadViaIntentsOnly() throws Exception {
        UiPlayerController ctrl = new UiPlayerController();
        GameEngine e = new GameEngine(GameConfig.standard5(1234L));
        e.initGame(localHeroes(),
                localDeck(80));
        Request r = req(RequestType.SHA, cards(), 0, 1, "juedou", Map.of());
        AtomicReference<RequestDecision> out = new AtomicReference<>();
        CountDownLatch started = new CountDownLatch(1);
        java.util.concurrent.ThreadPoolExecutor pool = newPool();
        pool.submit(() -> {
            started.countDown();
            out.set(ctrl.respond(e.getState(), r));
        });
        assertTrue(started.await(2, TimeUnit.SECONDS));
        Thread.sleep(80L); // 让 worker 进入 poll 等待意图
        assertNull(out.get(), "未投递意图时 worker 必须挂起等待，不擅自出牌");
        ctrl.submitIntent(OperationIntent.selectCard(9001));
        Thread.sleep(60L);
        assertNull(out.get(), "只选牌未确认时不返回决策");
        ctrl.submitIntent(OperationIntent.confirm());
        long deadline = System.currentTimeMillis() + 3000L;
        while (out.get() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        pool.shutdownNow();
        assertNotNull(out.get(), "投递确认意图后 worker 被唤醒返回");
        assertEquals(List.of(9001), out.get().getSelectedCardUids());
    }

    @Test
    void uiPlayerControllerCloseUnblocksWithoutHang() throws Exception {
        UiPlayerController ctrl = new UiPlayerController();
        GameEngine e = new GameEngine(GameConfig.standard5(1235L));
        e.initGame(localHeroes(),
                localDeck(80));
        AtomicReference<RequestDecision> out = new AtomicReference<>();
        java.util.concurrent.ThreadPoolExecutor pool = newPool();
        java.util.concurrent.Future<?> future = pool.submit(() -> out.set(ctrl.respond(e.getState(),
                req(RequestType.PEACH, cards(), 0, 1, "dying", Map.of()))));
        Thread.sleep(80L);
        ctrl.close();
        future.get(2, TimeUnit.SECONDS);
        pool.shutdownNow();
        assertNotNull(out.get());
        assertTrue(out.get().isPass());
    }

    // ---------- T4 暗置 AI 不读身份与暗置快照 ----------

    @Test
    void fogAiDecisionsUnchangedWhenOthersIdentitiesPermuted() {
        GameEngine e = new GameEngine(GameConfig.standard5(4242L));
        e.initGame(localHeroes(),
                localDeck(100));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
        }
        Player me = e.getState().getSeats().get(0);
        me.getHand().add(Card.of(9101, "杀", Suit.CLUB, 4));
        me.getHand().add(Card.of(9102, "闪", Suit.DIAMOND, 6));
        me.getHand().add(Card.of(9103, "桃", Suit.HEART, 7));
        me.getHand().add(Card.of(9104, "桃", Suit.HEART, 8));
        me.getHand().add(Card.of(9105, "无懈可击", Suit.SPADE, 9));
        AiPlayerController fog = new AiPlayerController(true);
        assertTrue(fog.isHiddenIdentity());
        assertFalse(new AiPlayerController().isHiddenIdentity(), "默认构造保持原全知 AI 不变");

        List<Request> probes = List.of(
                req(RequestType.PLAY, me.getHand(), 0, 4, "play",
                        Map.of("shaTargetSeats", "2,3,4", "canZhiHeng", "false", "canQingNang", "true",
                                "qingNangTargetSeats", "1,3")),
                req(RequestType.SHAN, List.of(me.getHand().get(1)), 0, 1, "hujia", Map.of("lordSeat", "2")),
                req(RequestType.SHA, List.of(me.getHand().get(0)), 0, 1, "jijiang", Map.of("lordSeat", "3")),
                req(RequestType.PEACH, List.of(me.getHand().get(2)), 0, 1, "peach", Map.of("canUseJiu", "false")),
                req(RequestType.CONFIRM, me.getHand(), 0, 1, "liuli_target", Map.of("candidateSeats", "2,3"))
        );
        // 修正 PEACH targetSeatId 由请求者自身判断，把 PEACH 改为他人濒死座位 2
        Request otherDying = Request.of(RequestType.PEACH, 1, 1, 2,
                List.of(me.getHand().get(2)), 0, 1, Map.of("canUseJiu", "false"));

        List<List<String>> baseline = new ArrayList<>();
        for (Request r : probes) {
            baseline.add(sig(fog.respond(e.getState(), r)));
        }
        baseline.add(sig(fog.respond(e.getState(), otherDying)));

        Identity[] cycle = {Identity.TRAITOR, Identity.LORD, Identity.REBEL, Identity.LOYALIST, Identity.TRAITOR};
        for (int perm = 1; perm <= 4; perm++) {
            for (int i = 1; i < e.getState().getSeats().size(); i++) {
                e.getState().getSeats().get(i).setIdentity(cycle[(i + perm) % cycle.length]);
            }
            int idx = 0;
            for (Request r : probes) {
                assertEquals(baseline.get(idx++), sig(fog.respond(e.getState(), r)),
                        "暗置 AI 决策在他人身份排列改变时必须完全不变");
            }
            assertEquals(baseline.get(idx), sig(fog.respond(e.getState(), otherDying)),
                    "暗置求桃决策同样不受他人身份字段变化影响");
        }
    }

    private static List<String> sig(RequestDecision d) {
        return List.of(String.valueOf(d.getSelectedCardUids()), String.valueOf(d.getTargetSeatIds()),
                String.valueOf(d.getAction()));
    }

    @Test
    void sessionSnapshotHidesOthersIdentityAndHandsUntilGameOver() throws Exception {
        MatchSetup setup = MatchSetup.defaults().withSeed(95001L).withPlayerCount(5)
                .withSelectedGeneralIds(List.of(16, 8, 23, 24, 14));
        MatchSession session = new MatchSession(setup);
        // 未开局推进前：viewer 身份可见，其余身份与手牌牌面隐藏
        MatchSnapshot init = session.getSnapshot();
        assertFalse(init.gameOver);
        for (MatchSnapshot.SeatView s : init.seats) {
            if (s.seatId == init.viewerSeatId) {
                assertFalse(s.identityHidden);
                assertNotNull(s.identity);
            } else {
                assertTrue(s.identityHidden);
                assertNull(s.identity);
                assertEquals("暗置", s.identityText());
                assertTrue(s.handCards.isEmpty(), "他人手牌牌面不进入 UI 快照");
                assertTrue(s.handCount >= 4, "他人手牌张数公开可见");
            }
        }
        session.setAutoPlay(true);
        session.startAsync();
        assertTrue(session.awaitFinished(30_000L), "后台会话在 30s 内打完一局");
        MatchSnapshot end = session.getSnapshot();
        assertTrue(end.gameOver, "所选种子正常分出胜负");
        for (MatchSnapshot.SeatView s : end.seats) {
            assertFalse(s.identityHidden, "结算页身份全部揭示");
            assertNotNull(s.identity);
            assertNotEquals("暗置", s.identityText());
        }
        session.close();
    }

    // ---------- T1 可选人数与选将落位 ----------

    @Test
    void playerCountPresetsAndHeroSelectionDeterministic() {
        assertEquals(5, MatchSetup.defaults().getPlayerCount(), "默认 5 人身份局");
        for (int n : new int[]{4, 5, 6, 8}) {
            GameConfig cfg = MatchSetup.gameConfig(n, 77L);
            assertEquals(n, cfg.getPlayerCount());
            assertEquals(n, cfg.getIdentityPreset().size());
            assertEquals(1, cfg.getIdentityPreset().stream().filter(i -> i == Identity.LORD).count(),
                    "每种人数配置恰有 1 个主公身份");
        }
        assertThrows(IllegalArgumentException.class, () -> MatchSetup.gameConfig(3, 1L));
        assertThrows(IllegalArgumentException.class, () -> new MatchSetup(7, 1L, List.of(), 0, true));

        List<com.sgsreplica.core.sgs.model.Hero> h1 = MatchSetup.resolveHeroes(List.of(24, 8), 6, 12345L);
        List<com.sgsreplica.core.sgs.model.Hero> h2 = MatchSetup.resolveHeroes(List.of(24, 8), 6, 12345L);
        assertEquals(6, h1.size());
        assertEquals(h1.get(0).getGeneralId(), h2.get(0).getGeneralId());
        assertEquals(24, h1.get(0).getGeneralId());
        assertEquals(8, h1.get(1).getGeneralId());
        for (int i = 0; i < h1.size(); i++) {
            assertEquals(h1.get(i).getGeneralId(), h2.get(i).getGeneralId(), "同种子补满选将顺序完全可复现");
        }
    }

    @Test
    void pickedHeroPlacedAtViewerSeatIndex() {
        MatchSetup setup = MatchSetup.defaults().withPlayerCount(5).withViewerSeatIndex(2)
                .withSelectedGeneralIds(List.of(24)).withSeed(555L);
        MatchSession session = new MatchSession(setup);
        MatchSnapshot snap = session.getSnapshot();
        assertEquals(24, snap.seats.get(2).generalId, "玩家所选吕布落在真人座位 index=2");
        assertEquals(snap.viewerSeatId, snap.seats.get(2).seatId);
        session.close();
    }

    // ---------- T3/T4 完整打完一局与同种子复现 ----------

    @Test
    void autoIntentSessionCompletesAllSupportedPlayerCounts() {
        int[][] seeds = {{4, 95000}, {5, 95001}, {6, 95002}, {8, 95003}};
        for (int[] row : seeds) {
            int players = row[0];
            long seed = row[1];
            List<Integer> picks = List.of(16, 8, 23, 24, 14, 18, 3, 25).subList(0, players);
            MatchSetup setup = MatchSetup.defaults().withPlayerCount(players).withSeed(seed)
                    .withSelectedGeneralIds(picks);
            MatchSession s = new MatchSession(setup);
            s.setAutoPlay(true);
            s.runToCompletionSync();
            MatchSnapshot snap = s.getSnapshot();
            assertTrue(snap.gameOver, players + " 人配置 seed=" + seed + " 应正常分出胜负，finishNote=" + snap.finishNote);
            assertEquals(0, snap.illegalAiAttempts, "AI 不出非法应答");
            assertEquals(players, snap.seats.size());
            assertNotNull(snap.winner);
            assertFalse(snap.logLines.isEmpty(), "战报日志非空");
            s.close();
        }
    }

    @Test
    void sameSeedAutoIntentSessionReproducesIdenticalFinalState() {
        List<String> traces = new ArrayList<>();
        for (int run = 0; run < 2; run++) {
            MatchSetup setup = MatchSetup.defaults().withPlayerCount(5).withSeed(95002L)
                    .withSelectedGeneralIds(List.of(16, 8, 23, 24, 14));
            MatchSession s = new MatchSession(setup);
            s.setAutoPlay(true);
            s.runToCompletionSync();
            traces.add(s.diagnosticEngine().getState().toTraceString() + "|"
                    + s.diagnosticEngine().getEventBus().getTraceLines().size());
            s.close();
        }
        assertEquals(traces.get(0), traces.get(1), "同种子同自动意图序列两次完整对局状态 trace 完全一致");
    }


    @Test
    void uiControllerWorksThroughRealEngineAskRawAndAsk() throws Exception {
        GameEngine e = new GameEngine(GameConfig.standard5(5678L));
        e.initGame(localHeroes(), localDeck(80));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
        }
        Player p1 = e.getState().getSeats().get(0);
        Card shan = Card.of(95001, "闪", Suit.DIAMOND, 2);
        p1.getHand().add(shan);
        UiPlayerController ui = new UiPlayerController();
        e.setController(p1.getSeatId(), ui);

        Request rawReq = Request.of(RequestType.CONFIRM, p1.getSeatId(), p1.getSeatId(), p1.getSeatId(),
                List.of(), 0, 1, Map.of("purpose", "yaoWu_choice"));
        AtomicReference<RequestDecision> r1 = new AtomicReference<>();
        java.util.concurrent.ThreadPoolExecutor pool = newPool();
        pool.submit(() -> r1.set(e.askRawDecision(p1.getSeatId(), rawReq)));
        Thread.sleep(100L);
        ui.submitIntent(OperationIntent.confirmOption("heal"));
        long dl1 = System.currentTimeMillis() + 3000L;
        while (r1.get() == null && System.currentTimeMillis() < dl1) {
            Thread.sleep(20L);
        }
        assertNotNull(r1.get());
        assertEquals("heal", r1.get().getAction(), "askRawDecision 直通意图动作选项（耀武回血）");

        Request shanReq = Request.of(RequestType.SHAN, p1.getSeatId(), 2, p1.getSeatId(),
                List.of(shan), 0, 1, Map.of("purpose", "sha"));
        AtomicReference<RequestDecision> r2 = new AtomicReference<>();
        pool.submit(() -> r2.set(e.askController(p1.getSeatId(), shanReq)));
        Thread.sleep(100L);
        ui.submitIntent(OperationIntent.respondCard(shan.getUid()));
        long dl2 = System.currentTimeMillis() + 3000L;
        while (r2.get() == null && System.currentTimeMillis() < dl2) {
            Thread.sleep(20L);
        }
        pool.shutdownNow();
        assertNotNull(r2.get());
        assertEquals(List.of(shan.getUid()), r2.get().getSelectedCardUids(),
                "askController 真实链路接收 respondCard 意图所选闪");
        ui.close();
    }

    @Test
    void fogAiProxyHelpUsesPublicCountryOnly() {
        AiPlayerController fog = new AiPlayerController(true);
        for (int mateCountry : new int[]{3, 4}) {
            GameEngine e = new GameEngine(GameConfig.standard5(5679L));
            List<com.sgsreplica.core.sgs.model.Hero> heroes = new ArrayList<>();
            for (int i = 1; i <= 5; i++) {
                heroes.add(new com.sgsreplica.core.sgs.model.Hero(i, "将" + i, 4, List.of(),
                        1, i == 2 ? mateCountry : 3));
            }
            e.initGame(heroes, localDeck(80));
            for (Player p : e.getState().getSeats()) {
                p.getHand().clear();
            }
            Player me = e.getState().getSeats().get(0);
            Card shan = Card.of(96001 + mateCountry, "闪", Suit.HEART, 2);
            me.getHand().add(shan);
            e.getState().getSeats().get(1).setIdentity(Identity.LORD);
            Request hujia = Request.of(RequestType.SHAN, me.getSeatId(), 2, 2,
                    List.of(shan), 0, 1, Map.of("purpose", "hujia", "lordSeat", "2"));
            if (mateCountry == me.getCountry()) {
                assertFalse(fog.respond(e.getState(), hujia).isPass(), "同公开势力配合护驾");
            } else {
                assertTrue(fog.respond(e.getState(), hujia).isPass(), "不同公开势力不配合（即便对方身份是主公）");
            }
        }
    }
}
