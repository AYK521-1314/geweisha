package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.List;

/** 测试夹具（非测试类）：构造确定性武将、牌堆与阶段推进辅助。 */
final class TestSupport {
    private TestSupport() {
    }

    static List<Hero> heroes(int count, int hp) {
        List<Hero> out = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            out.add(new Hero(i, "武将" + i, hp, List.of(100 + i)));
        }
        return out;
    }

    static List<Card> mixedDeck(int count) {
        String[] names = {"杀", "杀", "闪", "桃", "兵粮寸断", "闪电", "铁索连环"};
        Suit[] suits = {Suit.HEART, Suit.DIAMOND, Suit.SPADE, Suit.CLUB};
        List<Card> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String name = names[i % names.length];
            out.add(Card.of(1000 + i, name, suits[i % suits.length], (i % 13) + 1));
        }
        return out;
    }

    static List<Card> uniformDeck(int count, String name, Suit suit, int number) {
        List<Card> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(Card.of(2000 + i, name, suit, number));
        }
        return out;
    }

    static GameEngine newGame(long seed) {
        GameEngine engine = new GameEngine(GameConfig.standard5(seed));
        engine.initGame(heroes(5, 4), mixedDeck(100));
        return engine;
    }

    static void advanceToPhase(GameEngine engine, Phase target) {
        for (int i = 0; i < 12 && engine.getState().getPhase() != target; i++) {
            engine.step();
        }
        if (engine.getState().getPhase() != target) {
            throw new IllegalStateException("未能推进到目标阶段 " + target + ", 当前 " + engine.getState().getPhase());
        }
    }

    static Card addCard(Player player, int uid, String name, Suit suit, int number) {
        Card c = Card.of(uid, name, suit, number);
        player.getHand().add(c);
        return c;
    }

    static boolean hasCardInDiscard(GameEngine engine, int uid) {
        return engine.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == uid);
    }
}
