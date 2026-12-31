package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.List;

/** M3-1 测试辅助：进入 PLAY 后清空手牌（牌堆剩余确定），按需发牌构造干净场景。 */
final class M31Support {
    private M31Support() {
    }

    static GameEngine cleanPlayGame(long seed) {
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(180));
        TestSupport.advanceToPhase(e, Phase.PLAY);
        for (Player p : e.getState().getSeats()) {
            e.getState().getDiscardPile().addAll(p.getHand());
            p.getHand().clear();
        }
        return e;
    }

    /** 初始 PREPARE 即挂全 pass 控制器并可直接设置阶段测试。 */
    static GameEngine cleanStackGame(long seed, Phase phase) {
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(200));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
        }
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> com.sgsreplica.core.sgs.resolution.RequestDecision.pass());
        }
        e.getState().setPhase(phase);
        return e;
    }

    static Card give(Player p, int uid, String name, Suit suit, int number) {
        Card c = Card.of(uid, name, suit, number);
        p.getHand().add(c);
        return c;
    }

    static Card equipCard(Player p, int uid, String name, int typeId, int spellId) {
        Card c = new Card(uid, uid, spellId, name, Suit.SPADE, 5, typeId, 0, false, null);
        p.getHand().add(c);
        return c;
    }

    /** 把 drawPile 替换为指定牌堆（最后一张为牌堆顶，摸牌从末尾取），便于精确控制判定牌。 */
    static void setJudgeTop(GameEngine e, Suit topSuit, int topNumber) {
        List<Card> cards = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            cards.add(Card.of(70000 + i, "杀", Suit.DIAMOND, (i % 10) + 1));
        }
        cards.add(Card.of(79999, "判定顶", topSuit, topNumber));
        e.getState().setDrawPile(new com.sgsreplica.core.sgs.model.Deck(cards));
    }

    static List<Integer> seatIds(List<Player> players) {
        List<Integer> out = new ArrayList<>();
        for (Player p : players) {
            out.add(p.getSeatId());
        }
        return out;
    }
}
