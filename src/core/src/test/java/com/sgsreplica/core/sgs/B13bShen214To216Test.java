package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.skill.DamageContext;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import com.sgsreplica.core.sgs.rule.TrickRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3b P3：214 神马超（325/326）、215 神张飞（327/328）、216 神张角（329/330）测试。 */
class B13bShen214To216Test {
    private static Card horse(int uid, EquipSlot slot, Suit suit) {
        int typeId = slot == EquipSlot.HORSE_MINUS ? 5 : 6;
        String name = slot == EquipSlot.HORSE_MINUS ? "赤兔进攻马" : "的卢防御马";
        return new Card(uid, uid, 300 + typeId, name, suit, 5, typeId, 0, false, null);
    }

    @Test
    void shouLiGameStartEquipsHorsesFromDrawPileInOrder() {
        GameEngine e = ShenTestSupport.scene(140101L,
                B13bSupport.heroWith(214, "神马超", 4, 325), true);
        Player owner = e.getState().getSeatById(1);
        e.getState().setGlobalMark("slInit:1", 0);
        for (Player p : e.getState().getSeats()) {
            p.unequip(EquipSlot.HORSE_MINUS);
            p.unequip(EquipSlot.HORSE_PLUS);
        }
        for (int i = 0; i < 4; i++) {
            e.getState().getDrawPile().addBottom(horse(140200 + i,
                    i % 2 == 0 ? EquipSlot.HORSE_MINUS : EquipSlot.HORSE_PLUS, Suit.SPADE));
        }
        e.getSkillEngine().emit(TriggerTiming.GAME_START, new SkillContext(e, TriggerTiming.GAME_START)
                .setActor(owner).setTarget(owner));
        int equippedHorses = 0;
        for (Player p : e.getState().getSeats()) {
            if (p.getEquipment(EquipSlot.HORSE_MINUS).isPresent()
                    || p.getEquipment(EquipSlot.HORSE_PLUS).isPresent()) {
                equippedHorses++;
            }
        }
        assertEquals(4, equippedHorses);
        assertEquals(1, e.getState().getGlobalMark("slInit:1"));
    }

    @Test
    void shouLiHorseMinusConvertsToShaAndNotOtherTrick() {
        GameEngine e = ShenTestSupport.scene(140102L,
                B13bSupport.heroWith(214, "神马超", 4, 325), true);
        Player owner = e.getState().getSeatById(1);
        Card h = horse(140301, EquipSlot.HORSE_MINUS, Suit.HEART);
        owner.equip(TrickRules.toEquipment(h));
        e.getSkillEngine().syncEquipmentSkills();
        assertTrue(e.queryConvertibleMaterials(owner, Card.SPELL_SHA, "play").stream()
                .anyMatch(c -> c.getUid() == h.getUid()));
        assertFalse(e.queryConvertibleMaterials(owner, Card.SPELL_SHAN, "shan").stream()
                .anyMatch(c -> c.getUid() == h.getUid()), "进攻马只能当杀不能当闪");
        assertFalse(e.queryConvertibleMaterials(owner, Card.SPELL_SHUNSHOU, "play").contains(h));
    }

    @Test
    void hengWuMissingHandSuitDrawsFieldSuitEquipCount() {
        GameEngine e = ShenTestSupport.scene(140103L,
                B13bSupport.heroWith(214, "神马超", 4, 326), true);
        Player owner = e.getState().getSeatById(1);
        e.getState().getSeatById(2).equip(TrickRules.toEquipment(
                horse(140310, EquipSlot.HORSE_PLUS, Suit.CLUB)));
        e.getState().getSeatById(3).equip(TrickRules.toEquipment(
                horse(140311, EquipSlot.HORSE_PLUS, Suit.CLUB)));
        owner.getHand().add(B13bSupport.card(140312, 1, "杀", Suit.HEART, 4));
        int before = owner.getHand().size();
        Card played = B13bSupport.card(140313, 1, "杀", Suit.CLUB, 6);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                        .setActor(owner).setTarget(owner).setCard(played));
        assertEquals(before + 2, owner.getHand().size(), "横骛摸场上梅花装备数 2 张");
    }

    @Test
    void hengWuHasSameSuitInHandBoundaryDoesNotDraw() {
        GameEngine e = ShenTestSupport.scene(140104L,
                B13bSupport.heroWith(214, "神马超", 4, 326), true);
        Player owner = e.getState().getSeatById(1);
        e.getState().getSeatById(2).equip(TrickRules.toEquipment(
                horse(140320, EquipSlot.HORSE_PLUS, Suit.CLUB)));
        owner.getHand().add(B13bSupport.card(140321, 2, "闪", Suit.CLUB, 9));
        int before = owner.getHand().size();
        Card played = B13bSupport.card(140322, 1, "杀", Suit.CLUB, 6);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                        .setActor(owner).setTarget(owner).setCard(played));
        assertEquals(before, owner.getHand().size());
    }

    @Test
    void shenCaiJudgeAssignsCorrespondingMarkOwnerGetsJudgeAndOnceLimit() {
        GameEngine e = ShenTestSupport.scene(140105L,
                B13bSupport.heroWith(215, "神张飞", 4, 327), true);
        Player owner = e.getState().getSeatById(1);
        Player target = e.getState().getSeatById(2);
        Card peach = B13bSupport.card(140330, Card.SPELL_TAO, "桃", Suit.HEART, 3);
        e.getState().getDrawPile().addTop(peach);
        int handBefore = owner.getHand().size();
        assertTrue(e.triggerActiveSkill(1, "sn_shencai", List.of(2), List.of()));
        assertEquals(1, target.getMark("scChi"), "桃应判为笞标记");
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getUid() == peach.getUid()),
                "判定牌应由神裁获得者获得");
        assertEquals(handBefore + 1, owner.getHand().size());
        assertFalse(e.triggerActiveSkill(1, "sn_shencai", List.of(2), List.of()),
                "基础神裁每回合限一次");
    }

    @Test
    void shenCaiSiMarkReducesHandLimitAndExceedsAliveDirectDeath() {
        GameEngine e = ShenTestSupport.scene(140106L,
                B13bSupport.heroWith(215, "神张飞", 4, 327), true);
        Player target = e.getState().getSeatById(2);
        int baseLimit = e.getHandLimit(target);
        target.setMark("scSi", 2);
        assertEquals(baseLimit - 2, e.getHandLimit(target));
        target.setMark("scSi", e.getState().getAliveCount() + 1);
        target.setHp(4);
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(target).setTarget(target));
        assertTrue(target.isDead(), "死标记大于存活人数回合结束直接死亡");
    }

    @Test
    void xunShiMultiTargetTrickBecomesColorlessShaAndBoostsShenCaiMod() {
        GameEngine e = ShenTestSupport.scene(140107L,
                B13bSupport.heroWith(215, "神张飞", 4, 328, 327), true);
        Player owner = e.getState().getSeatById(1);
        Card nanman = B13bSupport.card(140340, Card.SPELL_NANMAN, "南蛮入侵", Suit.SPADE, 7);
        owner.getHand().add(nanman);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                        .setActor(owner).setTarget(owner).setCard(nanman));
        assertEquals(Card.SPELL_SHA, nanman.getSpellId());
        assertEquals("xunshi", nanman.getConvertSkill());
        assertEquals(1, owner.getMark("scMod"));
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(owner, nanman));
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(owner, nanman, 1));
        nanman.clearConvertView();
    }

    @Test
    void yiZhaoTensDigitChangeDrawsPointCardAndTraceContainsHuang() {
        GameEngine e = ShenTestSupport.scene(140108L,
                B13bSupport.heroWith(216, "神张角", 4, 329), true);
        Player owner = e.getState().getSeatById(1);
        Card onePoint = B13bSupport.card(140350, Card.SPELL_TAO, "桃", Suit.HEART, 1);
        e.getState().getDrawPile().addBottom(onePoint);
        owner.setMark("huang", 8);
        Card used = B13bSupport.card(140351, Card.SPELL_SHA, "杀", Suit.SPADE, 4);
        e.getSkillEngine().emit(TriggerTiming.CARD_TO_DISCARD,
                new SkillContext(e, TriggerTiming.CARD_TO_DISCARD)
                        .setActor(owner).setTarget(owner).setCard(used).setPurpose("card_settled"));
        assertEquals(12, owner.getMark("huang"));
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getUid() == onePoint.getUid()));
        assertTrue(e.getState().toTraceString().contains("huang=12"));
    }

    @Test
    void yiZhaoBoundaryNoTensChangeNoPointCardDraw() {
        GameEngine e = ShenTestSupport.scene(140109L,
                B13bSupport.heroWith(216, "神张角", 4, 329), true);
        Player owner = e.getState().getSeatById(1);
        e.getState().getDrawPile().addBottom(B13bSupport.card(140360, Card.SPELL_TAO, "桃", Suit.HEART, 1));
        int handBefore = owner.getHand().size();
        Card used = B13bSupport.card(140361, Card.SPELL_SHA, "杀", Suit.SPADE, 3);
        e.getSkillEngine().emit(TriggerTiming.CARD_TO_DISCARD,
                new SkillContext(e, TriggerTiming.CARD_TO_DISCARD)
                        .setActor(owner).setTarget(owner).setCard(used).setPurpose("card_settled"));
        assertEquals(3, owner.getMark("huang"));
        assertEquals(handBefore, owner.getHand().size());
    }

    @Test
    void sanShouPreventsDamageOnUnusedTypeAndFailsWhenAllTypesUsed() {
        GameEngine e = ShenTestSupport.scene(140110L,
                B13bSupport.heroWith(216, "神张角", 4, 330), true);
        Player owner = e.getState().getSeatById(1);
        Player enemy = e.getState().getSeatById(2);
        B13bSupport.yes(e, 1);
        int hpBefore = owner.getHp();
        e.dealDamage(owner, enemy, 1);
        assertEquals(hpBefore, owner.getHp(), "本回合未用类型存在应防止伤害");
        e.getState().setGlobalMark("tm:ssType1", 1);
        e.getState().setGlobalMark("tm:ssType2", 1);
        e.getState().setGlobalMark("tm:ssType3", 1);
        e.dealDamage(owner, enemy, 1);
        assertEquals(hpBefore - 1, owner.getHp(), "三类均已使用则三首不能防伤");
    }
}
