package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.SkillOrigin;

import java.util.ArrayList;
import java.util.List;

/** M3-2B 武将技能测试公共夹具（非测试类）：干净场景、技能挂载、控制器与判定牌堆辅助。 */
final class GeneralSkillTestSupport {
    private GeneralSkillTestSupport() {
    }

    static GameEngine clean(long seed, com.sgsreplica.core.sgs.model.Phase phase) {
        GameEngine e = M31Support.cleanStackGame(seed, phase);
        for (Player p : e.getState().getSeats()) {
            p.setMaxHp(8);
            p.setHp(8);
            p.getJudgeArea().clear();
        }
        return e;
    }

    static com.sgsreplica.core.sgs.skill.SkillBinding attach(GameEngine e, int seatId, int skillId) {
        return e.getSkillEngine().registerSkill(seatId, GeneralSkillFactory.create(skillId), SkillOrigin.GENERAL);
    }

    static Player current(GameEngine e) {
        return e.getState().getCurrentPlayer();
    }

    static Player other(Player self, GameEngine e) {
        return other(self, 1, e);
    }

    static Player other(Player self, int kthOther, GameEngine e) {
        List<Player> seats = e.getState().getSeats();
        int idx = seats.indexOf(self);
        int seen = 0;
        for (int step = 1; step <= seats.size(); step++) {
            Player cand = seats.get((idx + step) % seats.size());
            if (!cand.isDead()) {
                seen++;
                if (seen == kthOther) {
                    return cand;
                }
            }
        }
        return self;
    }

    static Card give(Player p, int uid, String name, Suit suit, int num) {
        return M31Support.give(p, uid, name, suit, num);
    }

    static Card weapon(Player p, int uid, String name, int spellId, int range, Suit suit) {
        Card c = new Card(uid, uid, spellId, name, suit, 5, range, 0, false, null);
        p.equip(c, EquipSlot.WEAPON, range);
        return c;
    }

    static Card armor(Player p, int uid, String name, int spellId, Suit suit) {
        Card c = new Card(uid, uid, spellId, name, suit, 5, 0, 0, false, null);
        p.equip(c, EquipSlot.ARMOR, 0);
        return c;
    }

    static void passAll(GameEngine e) {
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
    }

    /** 自动确认 CONFIRM，其余请求 pass（可传入 purpose 白名单只确认指定技能）。 */
    static com.sgsreplica.core.sgs.resolution.PlayerController confirmPurposes(String... purposes) {
        List<String> allowed = List.of(purposes);
        return (st, req) -> {
            if (req.getType() == RequestType.CONFIRM && !req.getCandidates().isEmpty()) {
                String p = req.getContext().getOrDefault("purpose", "");
                if (allowed.isEmpty() || allowed.contains(p)) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
            }
            return RequestDecision.pass();
        };
    }

    static void putJudgeSequence(GameEngine e, Card... topFirst) {
        List<Card> cards = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            cards.add(Card.of(60000 + i, "杀", Suit.CLUB, 3));
        }
        for (int i = topFirst.length - 1; i >= 0; i--) {
            cards.add(topFirst[i]);
        }
        e.getState().setDrawPile(new com.sgsreplica.core.sgs.model.Deck(cards));
    }

    static int countInDiscard(GameEngine e, int uid) {
        int n = 0;
        for (Card c : e.getState().getDiscardPile()) {
            if (c.getUid() == uid) {
                n++;
            }
        }
        return n;
    }

    static long countEvents(GameEngine e, com.sgsreplica.core.sgs.event.EventType type) {
        return e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == type).count();
    }
}
