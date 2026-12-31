package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.CardFrame;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.SkillOrigin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** M3-2C 测试辅助：按指定性别/势力/技能列表构造干净 5 人栈对局与常用卡牌/计数工具。 */
final class M32CSupport {
    private M32CSupport() {
    }

    static GameEngine game(long seed, Phase phase, List<List<Integer>> skills,
                           int[] genders, int[] countries, int maxHp) {
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            int gender = genders != null ? genders[i] : 1;
            int country = countries != null ? countries[i] : 4;
            heroes.add(new Hero(300 + i, "测试将" + i, maxHp, skills.get(i), gender, country));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, TestSupport.mixedDeck(260));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.getJudgeArea().clear();
            p.setMaxHp(maxHp);
            p.setHp(maxHp);
            p.setIdentity(Identity.REBEL);
            p.setChained(false);
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setPhase(phase);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        return e;
    }

    static GameEngine simple(long seed, Phase phase, List<Integer> ownerSkills, int ownerGender) {
        return game(seed, phase, List.of(ownerSkills, List.of(), List.of(), List.of(), List.of()),
                new int[]{ownerGender, 1, 1, 1, 1}, new int[]{4, 4, 4, 4, 4}, 8);
    }

    static Player seat(GameEngine e, int idx) {
        return e.getState().getSeats().get(idx);
    }

    static void makeLord(GameEngine e, Player lord) {
        for (Player p : e.getState().getSeats()) {
            p.setIdentity(p.getSeatId() == lord.getSeatId() ? Identity.LORD : Identity.REBEL);
        }
    }

    static Card give(Player p, int uid, String name, Suit suit, int num) {
        Card c = Card.of(uid, name, suit, num);
        p.getHand().add(c);
        return c;
    }

    static Card handEquip(Player p, int uid, String name, int spellId, int typeId, Suit suit) {
        Card c = new Card(uid, uid, spellId, name, suit, 5, typeId, 0, false, null);
        p.getHand().add(c);
        return c;
    }

    static Card weapon(Player p, int uid, String name, int spellId, int range, Suit suit) {
        Card c = new Card(uid, uid, spellId, name, suit, 5, 3, 0, false, null);
        p.equip(Equipment.weapon(c, range));
        return c;
    }

    static Card horseMinus(Player p, int uid, String name, int spellId, Suit suit) {
        Card c = new Card(uid, uid, spellId, name, suit, 5, 5, 0, false, null);
        p.equip(Equipment.horseMinus(c));
        return c;
    }

    static Card armor(GameEngine e, Player p, int uid, String name, int spellId, Suit suit) {
        Card c = new Card(uid, uid, spellId, name, suit, 5, 4, 0, false, null);
        p.equip(Equipment.simple(c, EquipSlot.ARMOR));
        e.getSkillEngine().syncEquipmentSkills();
        return c;
    }

    static void setAi(GameEngine e) {
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), com.sgsreplica.core.sgs.ai.AiPlayerController.SHARED);
        }
    }

    static void attach(GameEngine e, int seatId, int skillId) {
        e.getSkillEngine().registerSkill(seatId, GeneralSkillFactory.create(skillId), SkillOrigin.GENERAL);
    }

    static void playShaDirect(GameEngine e, Player from, Player to, Card sha) {
        from.getHand().remove(sha);
        e.getResolutionStack().push(new CardFrame(sha, from.getSeatId(), List.of(to.getSeatId()), 0, -1));
        e.drainResolutionStack();
    }

    static long countEvent(GameEngine e, EventType type) {
        long n = 0;
        for (GameEvent ev : e.getEventBus().getHistory()) {
            if (ev.getType() == type) {
                n++;
            }
        }
        return n;
    }

    static long countAttr(GameEngine e, EventType type, String key, String value) {
        long n = 0;
        for (GameEvent ev : e.getEventBus().getHistory()) {
            if (ev.getType() == type && value.equals(ev.getAttributes().get(key))) {
                n++;
            }
        }
        return n;
    }

    static RequestDecision chooseFrom(Request req, java.util.function.Predicate<Card> pred) {
        for (Card c : req.getCandidates()) {
            if (pred.test(c)) {
                return RequestDecision.ofCard(c.getUid());
            }
        }
        return RequestDecision.pass();
    }

    static void onConfirmOnly(GameEngine e, Player p, String purpose, boolean alsoPlaySha) {
        e.setController(p.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM
                    && purpose.equals(req.getContext().get("purpose")) && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (alsoPlaySha && req.getType() == RequestType.SHA && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
    }

    static Map<String, String> attrsOfLast(GameEngine e, EventType type) {
        List<GameEvent> hist = e.getEventBus().getHistory();
        for (int i = hist.size() - 1; i >= 0; i--) {
            if (hist.get(i).getType() == type) {
                return hist.get(i).getAttributes();
            }
        }
        return Map.of();
    }

    static Request rawReq(Player self, String purpose) {
        return Request.of(RequestType.CONFIRM, self.getSeatId(), self.getSeatId(), self.getSeatId(),
                List.of(), 0, 1, Map.of("purpose", purpose));
    }
}
