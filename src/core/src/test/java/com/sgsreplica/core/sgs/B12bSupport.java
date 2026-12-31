package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.ai.YinLeiHeroes;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.skill.DamageContext;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;

import java.util.ArrayList;
import java.util.List;

/** B1-2b 测试共用夹具：按 74 将池组局、真实军争牌原型、阶段与伤害事件简化触发入口。 */
final class B12bSupport {
    private static final List<Card> PROTOS = StandardDeck.buildWithJunZheng();
    private static int uidSeq = 950000;

    private B12bSupport() {
    }

    static int nextUid() {
        return ++uidSeq;
    }

    static Card c(int spellId, Suit suit) {
        return B12aSupport.c(nextUid(), spellId, suit);
    }

    static Card c(int uid, int spellId, Suit suit) {
        return B12aSupport.c(uid, spellId, suit);
    }

    static Card equip(EquipSlot slot, Suit suit) {
        for (Card p : PROTOS) {
            if (p.equipSlotOrNull() == slot) {
                return B12aSupport.cn(nextUid(), p.getSpellId(), suit == null ? p.getSuit() : suit, p.getNumber());
            }
        }
        throw new IllegalArgumentException("军争牌堆无装备槽原型: " + slot);
    }

    static GameEngine engine(long seed, Integer... generalIds) {
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Hero h = generalIds != null && i < generalIds.length && generalIds[i] != null
                    ? YinLeiHeroes.findPoolHeroById(generalIds[i]) : null;
            heroes.add(h != null ? h : new Hero(900 + i, "白板" + i, 4, List.of(), 1, 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, StandardDeck.buildWithJunZheng());
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.getJudgeArea().clear();
            p.setFaceDown(false);
            p.setChained(false);
            p.setHp(p.getMaxHp());
            p.getTurnFlags().clearAll();
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setRound(1);
        e.getState().setPhase(Phase.PREPARE);
        return e;
    }

    static Player seat(GameEngine e, int idx) {
        return e.getState().getSeats().get(idx);
    }

    static void hand(GameEngine e, Player p, Card... cards) {
        p.getHand().addAll(List.of(cards));
        e.getSkillEngine().notifyCardGained(p, List.of(cards), "test_setup");
    }

    static void equipOn(Player p, Card card) {
        p.equip(com.sgsreplica.core.sgs.rule.TrickRules.toEquipment(card));
    }

    /** 替换“任/荣”等外挂组首牌：旧牌退回牌堆底以保持牌数守恒。 */
    static void replaceOutside(GameEngine e, Player owner, int group, Card replacement) {
        List<Card> old = owner.removeOutsideGroup(group);
        e.getState().getDrawPile().addBottomAll(old);
        owner.getHand().add(replacement);
        e.putCardOutside(owner, group, replacement, "test_replace");
    }

    static void emitPhaseStart(GameEngine e, Player actor, Phase phase) {
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(actor).setTarget(actor).setPhase(phase));
    }

    static void emitPhaseEnd(GameEngine e, Player actor, Phase phase, List<Card> discarded) {
        e.getSkillEngine().emit(TriggerTiming.PHASE_END, new SkillContext(e, TriggerTiming.PHASE_END)
                .setActor(actor).setTarget(actor).setPhase(phase)
                .setCards(discarded == null ? List.of() : discarded));
    }

    static void emitDamageAfter(GameEngine e, Player victim, Player source, int amount) {
        e.fireDamageAfter(new DamageContext(victim, source, amount, "normal", null));
    }

    static void emitTargetSelected(GameEngine e, Player source, Player target, Card card,
                                   List<Integer> allTargets) {
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                        .setActor(source).setTarget(target).setCard(card)
                        .setPurpose("card_target").setTargetSeatIds(allTargets));
    }

    static void emitTurnEnd(GameEngine e, Player actor) {
        e.getSkillEngine().emit(TriggerTiming.TURN_END,
                new SkillContext(e, TriggerTiming.TURN_END).setActor(actor).setTarget(actor));
    }

    static boolean hasUid(List<Card> cards, int uid) {
        for (Card c : cards) {
            if (c.getUid() == uid) {
                return true;
            }
        }
        return false;
    }
}
