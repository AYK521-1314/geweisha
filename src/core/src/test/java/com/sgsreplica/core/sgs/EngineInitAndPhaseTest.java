package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EngineInitAndPhaseTest {
    @Test
    void initAssignsIdentityHandsAndLordHp() {
        GameEngine engine = TestSupport.newGame(42L);
        List<Player> seats = engine.getState().getSeats();
        assertEquals(5, seats.size());
        assertEquals(Phase.PREPARE, engine.getState().getPhase());
        assertEquals(1, engine.getState().getRound());

        List<Identity> identities = seats.stream().map(Player::getIdentity).sorted().toList();
        List<Identity> expected = List.of(Identity.LORD, Identity.LOYALIST, Identity.REBEL,
                Identity.REBEL, Identity.TRAITOR).stream().sorted().toList();
        assertEquals(expected, identities);
        for (Player p : seats) {
            assertEquals(4, p.getHand().size(), "初始手牌应为 4");
            int expectedMax = p.getIdentity() == Identity.LORD ? 5 : 4;
            assertEquals(expectedMax, p.getMaxHp());
            assertEquals(expectedMax, p.getHp());
            assertEquals(0, p.getTurnFlags().getShaUsed());
        }
        assertEquals(100 - 20, engine.getState().getDrawPile().size());
        assertTrue(engine.getEventBus().getHistory().stream().anyMatch(e -> e.getType() == EventType.GAME_INIT));
    }

    @Test
    void sameSeedInitReproducibleAndDifferentSeedDiffers() {
        GameEngine a = TestSupport.newGame(999L);
        GameEngine b = TestSupport.newGame(999L);
        GameEngine c = TestSupport.newGame(1000L);
        assertEquals(a.getState().toTraceString(), b.getState().toTraceString());
        assertEquals(a.getEventBus().getTraceLines(), b.getEventBus().getTraceLines());
        assertNotEquals(a.getState().toTraceString(), c.getState().toTraceString());
    }

    private static void stepAutoDiscard(GameEngine engine) {
        if (engine.getState().getPhase() == Phase.DISCARD) {
            Player cur = engine.getState().getCurrentPlayer();
            while (cur.getHand().size() > cur.getHp()) {
                engine.discard(List.of(cur.getHand().get(0).getUid()));
            }
        }
        engine.step();
    }

    @Test
    void phaseCycleSixStepsAndTurnRotation() {
        GameEngine engine = TestSupport.newGame(7L);
        Phase[] expectedAfterStep = {Phase.JUDGE, Phase.DRAW, Phase.PLAY, Phase.DISCARD, Phase.END, Phase.PREPARE};
        for (int i = 0; i < expectedAfterStep.length; i++) {
            stepAutoDiscard(engine);
            assertEquals(expectedAfterStep[i], engine.getState().getPhase(), "第 " + (i + 1) + " 次推进后阶段");
        }
        assertEquals(1, engine.getState().getCurrentPlayerIndex(), "应轮到座位下标 1");
        assertEquals(1, engine.getState().getRound());
        for (int i = 0; i < 24; i++) {
            stepAutoDiscard(engine);
        }
        assertEquals(0, engine.getState().getCurrentPlayerIndex(), "30 步后回到首座");
        assertEquals(2, engine.getState().getRound(), "环绕一圈后进入第 2 轮");
    }

    @Test
    void turnFlagsResetAtTurnStartAndSkipPhaseConsumedOnce() {
        GameEngine engine = TestSupport.newGame(11L);
        Player first = engine.getState().getCurrentPlayer();
        first.getTurnFlags().setShaUsed(3);
        first.getTurnFlags().setJiuUsed(2);
        engine.step();
        assertEquals(Phase.JUDGE, engine.getState().getPhase());
        assertEquals(3, first.getTurnFlags().getShaUsed(), "非回合开始不清零计数");

        first.getTurnFlags().skipPhase(Phase.DRAW);
        int handBefore = first.getHand().size();
        engine.step();
        assertEquals(Phase.PLAY, engine.getState().getPhase(), "DRAW 被跳过后直接落到 PLAY");
        assertEquals(handBefore, first.getHand().size(), "跳过摸牌阶段不摸牌");
        assertFalse(first.getTurnFlags().isPhaseSkipped(Phase.DRAW), "skipPhase 消费一次后移除");
        assertTrue(engine.getEventBus().getTraceLines().stream()
                .anyMatch(s -> s.contains("PHASE_START") && s.contains("DRAW") && s.contains("skipped=true")));

        Player next = engine.getState().getSeats().get(1);
        next.getTurnFlags().setShaUsed(5);
        while (!(engine.getState().getPhase() == Phase.PREPARE && engine.getState().getCurrentPlayer() == next)) {
            if (engine.getState().getPhase() == Phase.DISCARD) {
                Player cur = engine.getState().getCurrentPlayer();
                while (cur.getHand().size() > cur.getHp()) {
                    int uid = cur.getHand().get(0).getUid();
                    engine.discard(List.of(uid));
                }
            }
            engine.step();
        }
        assertEquals(0, next.getTurnFlags().getShaUsed(), "新回合开始 shaUsed 清零");
        assertEquals(0, next.getTurnFlags().getJiuUsed(), "新回合开始 jiuUsed 清零");
        assertEquals(3, first.getTurnFlags().getShaUsed(), "未开始回合的玩家计数不提前清零");
    }

    @Test
    void drawPhaseDrawsTwoAndEmptyDeckReshufflesDiscard() {
        GameConfig cfg = new GameConfig(4, List.of(Identity.LORD, Identity.LOYALIST, Identity.REBEL, Identity.TRAITOR),
                1, 1, 2, 1, 5L);
        GameEngine engine = new GameEngine(cfg);
        engine.initGame(TestSupport.heroes(4, 4), TestSupport.mixedDeck(12));
        Player cur = engine.getState().getCurrentPlayer();
        assertEquals(1, cur.getHand().size());
        TestSupport.advanceToPhase(engine, Phase.PLAY);
        assertEquals(3, cur.getHand().size(), "初始 1 张 + 摸牌阶段 2 张");

        int drawSize = engine.getState().getDrawPile().size();
        engine.drawCards(cur, drawSize);
        assertTrue(engine.getState().getDrawPile().isEmpty(), "摸空牌堆");
        for (int i = 0; i < 3; i++) {
            engine.getState().getDiscardPile().add(Card.of(9000 + i, "杀", com.sgsreplica.core.sgs.model.Suit.SPADE, 7));
        }
        int handBefore = cur.getHand().size();
        List<Card> drawn = engine.drawCards(cur, 3);
        assertEquals(3, drawn.size(), "牌堆摸空后洗回弃牌堆再摸");
        assertTrue(engine.getState().getDiscardPile().isEmpty());
        assertEquals(handBefore + 3, cur.getHand().size());
    }

    @Test
    void discardPhaseLimitEnforcedAndDiscardMovesCards() {
        GameEngine engine = TestSupport.newGame(21L);
        TestSupport.advanceToPhase(engine, Phase.DISCARD);
        Player cur = engine.getState().getCurrentPlayer();
        while (cur.getHand().size() <= cur.getHp()) {
            cur.getHand().add(Card.of(9500 + cur.getHand().size(), "杀",
                    com.sgsreplica.core.sgs.model.Suit.CLUB, 5));
        }
        assertThrows(IllegalStateException.class, engine::step, "手牌超过体力时不得离开弃牌阶段");
        assertEquals(Phase.DISCARD, engine.getState().getPhase());

        int excess = cur.getHand().size() - cur.getHp();
        List<Integer> uids = cur.getHand().stream().limit(excess).map(Card::getUid).collect(Collectors.toList());
        int discardBefore = engine.getState().getDiscardPile().size();
        assertEquals(excess, engine.discard(uids));
        assertEquals(cur.getHp(), cur.getHand().size());
        assertEquals(discardBefore + excess, engine.getState().getDiscardPile().size());
        assertEquals(Phase.END, engine.step());
    }
}
