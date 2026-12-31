package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;

import java.util.ArrayList;
import java.util.List;

/** B1-3a 神将单测公共脚手架：主将放 1 号座，其余 4 席为无技能测试将，牌堆固定 160 张。 */
final class ShenTestSupport {
    private ShenTestSupport() {
    }

    static Hero hero(int id, String name, int hp, int initialHp, Integer... skills) {
        return new Hero(id, name, hp, List.of(skills), 1, 5, initialHp);
    }

    static GameEngine scene(long seed, Hero main, boolean clearHands) {
        List<Hero> heroes = new ArrayList<>();
        heroes.add(main);
        for (int i = 0; i < 4; i++) {
            heroes.add(new Hero(600 + i, "将" + i, 4, List.of(), 1, 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, TestSupport.mixedDeck(160));
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        if (clearHands) {
            for (Player p : e.getState().getSeats()) {
                p.getHand().clear();
                p.getJudgeArea().clear();
                p.getTurnFlags().clearAll();
                if (p.getSeatId() != 1) {
                    p.setHp(p.getMaxHp());
                }
            }
            e.getState().setPhase(Phase.PLAY);
        }
        return e;
    }

    static Card card(int uid, int spell, String name, Suit suit) {
        return new Card(uid, uid, spell, name, suit, 5);
    }

    static Card equip(int uid, int typeId, String name, Suit suit) {
        return new Card(uid, uid, 300 + typeId, name, suit, 5, typeId, 0, false, null);
    }

    static String traceOf(GameEngine e) {
        return e.getState().toTraceString() + "\n===\n" + String.join("\n", e.getEventBus().getTraceLines());
    }
}
