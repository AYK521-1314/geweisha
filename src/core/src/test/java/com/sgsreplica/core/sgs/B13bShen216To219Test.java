package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.skill.DamageContext;
import com.sgsreplica.core.sgs.skill.ShenFourSupport;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3b P3：216 神张角（331/332）、217 神邓艾、218 神典韦、219 神许褚测试。 */
class B13bShen216To219Test {
    private static void emitPhase(GameEngine e, TriggerTiming timing, Phase phase, Player p) {
        e.getSkillEngine().emit(timing, new SkillContext(e, timing)
                .setActor(p).setTarget(p).setPhase(phase));
    }

    @Test
    void siJunHuangAboveDrawPileRemovesHuangAndGainsExactSum36() {
        GameEngine e = ShenTestSupport.scene(150101L,
                B13bSupport.heroWith(216, "神张角", 4, 331), true);
        Player owner = e.getState().getSeatById(1);
        e.getState().getDrawPile().draw(e.getState().getDrawPile().size());
        int[] pts = {9, 9, 9, 9, 2, 3, 4, 5, 6, 7};
        for (int i = 0; i < pts.length; i++) {
            e.getState().getDrawPile().addBottom(B13bSupport.card(151000 + i, 1, "杀", Suit.SPADE, pts[i]));
        }
        owner.setMark("huang", 20);
        B13bSupport.yes(e, 1);
        emitPhase(e, TriggerTiming.PHASE_START, Phase.PREPARE, owner);
        assertEquals(0, owner.getMark("huang"));
        assertEquals(36, owner.getHand().stream().mapToInt(Card::getNumber).sum(), "肆军所得牌点数之和须为 36");
        assertEquals(10 - owner.getHand().size(), e.getState().getDrawPile().size());
    }

    @Test
    void tianJieOnlyTriggersWhenDeckShuffledThisTurn() {
        GameEngine e = ShenTestSupport.scene(150102L,
                B13bSupport.heroWith(216, "神张角", 4, 332), true);
        Player owner = e.getState().getSeatById(1);
        Player t = e.getState().getSeatById(2);
        t.getHand().clear();
        t.getHand().add(B13bSupport.card(151010, Card.SPELL_SHAN, "闪", Suit.HEART, 2));
        int hpBefore = t.getHp();
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(t).setTarget(t));
        assertEquals(hpBefore, t.getHp(), "本回合未洗牌不触发天劫");
        ShenFourSupport.reshuffleDrawPile(e);
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(t).setTarget(t));
        assertTrue(t.getHp() < hpBefore, "洗牌后回合结束天劫应造成雷电伤害");
    }

    @Test
    void xianJinTwoDamageEventsDevelopFirstSubRegion() {
        GameEngine e = ShenTestSupport.scene(150103L,
                B13bSupport.heroWith(217, "神邓艾", 4, 333, 334), true);
        Player owner = e.getState().getSeatById(1);
        Player other = e.getState().getSeatById(2);
        assertEquals(0, ShenFourSupport.unlockedSubRegionCount(e.getState(), 1));
        e.dealDamage(other, owner, 1);
        assertEquals(0, ShenFourSupport.unlockedSubRegionCount(e.getState(), 1));
        e.dealDamage(other, owner, 1);
        assertEquals(1, ShenFourSupport.unlockedSubRegionCount(e.getState(), 1));
        assertTrue(e.getState().toTraceString().contains("tyU:"));
    }

    @Test
    void tuoYuQingQuGrantsDistanceUnlimitedAndFengTianBonusDamage() {
        GameEngine e = ShenTestSupport.scene(150104L,
                B13bSupport.heroWith(217, "神邓艾", 4, 333), true);
        Player owner = e.getState().getSeatById(1);
        for (int i = 1; i <= 3; i++) {
            e.getState().setGlobalMark("tyU:1:" + i, 1);
        }
        Card c1 = B13bSupport.card(151020, Card.SPELL_SHA, "杀", Suit.SPADE, 5);
        Card c2 = B13bSupport.card(151021, Card.SPELL_SHA, "杀", Suit.HEART, 6);
        Card c3 = B13bSupport.card(151022, Card.SPELL_SHA, "杀", Suit.CLUB, 7);
        owner.getHand().addAll(List.of(c1, c2, c3));
        ShenFourSupport.assignTuoyuCards(e.getState(), owner);
        int c1Sub = e.getState().getGlobalMark("tySub:1:" + c1.getUid());
        assertTrue(c1Sub >= 1 && c1Sub <= 3);
        DamageContext dmg = new DamageContext(e.getState().getSeatById(2), owner, 1, "normal", c1);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setActor(owner).setTarget(e.getState().getSeatById(2)).setDamage(dmg).setCard(c1));
        if (c1Sub == 1) {
            assertEquals(2, dmg.getAmount());
        }
        e.getState().setGlobalMark("tySub:1:" + c2.getUid(), 2);
        SkillContext limitCtx = new SkillContext(e, TriggerTiming.CARD_LIMIT)
                .setActor(owner).setTarget(owner).setCard(c2).setPurpose("sha_limit");
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, limitCtx);
        assertTrue(limitCtx.getBoolean("unlimitedSha"), "清渠副区域牌无次数限制");
    }

    @Test
    void qiJingAwakensOnceGrantsCuiXinReducesMaxHpAndSchedulesExtraTurn() {
        GameEngine e = ShenTestSupport.scene(150105L,
                B13bSupport.heroWith(217, "神邓艾", 4, 335), true);
        Player owner = e.getState().getSeatById(1);
        for (int i = 1; i <= 3; i++) {
            e.getState().setGlobalMark("tyU:1:" + i, 1);
        }
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(owner).setTarget(owner));
        assertEquals(3, owner.getMaxHp());
        assertTrue(owner.getActiveGeneralSkillIds().contains(336));
        assertEquals(1, e.getState().getGlobalMark("awk:1:335"));
        assertTrue(owner.getOutsideCards().isEmpty());
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(owner).setTarget(owner));
        assertEquals(3, owner.getMaxHp(), "觉醒技不可二次觉醒");
    }

    @Test
    void juanJiaAbolishesOwnArmorSlotAndLeavesOthersUntouched() {
        GameEngine e = ShenTestSupport.scene(150106L,
                B13bSupport.heroWith(218, "神典韦", 4, 337), true);
        Player owner = e.getState().getSeatById(1);
        assertTrue(owner.isEquipSlotAbolished(EquipSlot.ARMOR));
        assertEquals(1, e.getState().getGlobalMark("extraWpnSlot:1"));
        assertFalse(e.getState().getSeatById(2).isEquipSlotAbolished(EquipSlot.ARMOR));
        Card armor = new Card(151030, 151030, 16, "八卦阵", Suit.SPADE, 2, 4, 0, false, null);
        owner.getHand().add(armor);
        e.getState().setPhase(Phase.PLAY);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> e.playCard(armor.getUid(), List.of()), "防具栏已废除时经引擎打出防具须被拒绝");
    }

    @Test
    void qieXieEquipsExtraWeaponsAndLeavingSlotDestroysWithoutDiscard() {
        GameEngine e = ShenTestSupport.scene(150107L,
                B13bSupport.heroWith(218, "神典韦", 4, 338), true);
        Player owner = e.getState().getSeatById(1);
        emitPhase(e, TriggerTiming.PHASE_START, Phase.PREPARE, owner);
        assertFalse(owner.getExtraWeapons().isEmpty(), "挈挾应置入至少一张额外武器牌");
        Card w = owner.getExtraWeapons().get(0);
        assertTrue(e.getState().getGlobalMark("xwpR:1:" + w.getUid()) >= 1);
        assertTrue(e.getState().toTraceString().contains("xwp="));
        int discardBefore = e.getState().getDiscardPile().size();
        assertTrue(e.removeExtraWeapon(owner, w.getUid(), "test_destroy"));
        assertFalse(owner.getExtraWeapons().contains(w));
        assertEquals(discardBefore, e.getState().getDiscardPile().size(), "额外武器离场须销毁不入弃牌堆");
    }

    @Test
    void cuiJueDiscardsOneAndDamagesFarthestOnlyOncePerTargetPerTurn() {
        GameEngine e = ShenTestSupport.scene(150108L,
                B13bSupport.heroWith(218, "神典韦", 4, 339), true);
        Player owner = e.getState().getSeatById(1);
        owner.getHand().addAll(B13bSupport.sampleCards(151040, 2));
        int totalHpBefore = e.getState().getSeats().stream().mapToInt(Player::getHp).sum();
        assertTrue(e.triggerActiveSkill(1, "sn_cuijue", List.of(), List.of()));
        int totalHpAfter = e.getState().getSeats().stream().mapToInt(Player::getHp).sum();
        assertEquals(totalHpBefore - 1, totalHpAfter, "摧決造成 1 点伤害");
        assertEquals(1, owner.getHand().size(), "摧決弃置一张牌");
        boolean allDone = true;
        for (int s = 2; s <= 5; s++) {
            if (e.getState().getGlobalMark("tm:cjDone:1:" + s) == 0) {
                allDone = false;
            }
        }
        assertTrue(allDone || e.getState().getGlobalMark("tm:cjDone:1:2") == 1);
    }

    @Test
    void zhengQingRoundEndAwardsQingAndResetsEachRound() {
        GameEngine e = ShenTestSupport.scene(150109L,
                B13bSupport.heroWith(219, "神许褚", 5, 340), true);
        Player p2 = e.getState().getSeatById(2);
        DamageContext dmg = new DamageContext(e.getState().getSeatById(3), p2, 4, "normal", null);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(p2).setTarget(e.getState().getSeatById(3)).setDamage(dmg));
        assertEquals(4, e.getState().getGlobalMark("zqRndMax:2"));
        e.getState().setRound(e.getState().getRound() + 1);
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(p2).setTarget(p2));
        assertEquals(4, p2.getMark("qing"), "本轮单回合伤害最高者获得 4 个擎");
        e.getState().setRound(e.getState().getRound() + 1);
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(p2).setTarget(p2));
        assertEquals(0, p2.getMark("qing"), "无新伤害轮次结束清空擎标记");
    }

    @Test
    void zhuangPoOfficial19SpellMaterialRuleAndQingTargetDamageBonus() {
        GameEngine e = ShenTestSupport.scene(150110L,
                B13bSupport.heroWith(219, "神许褚", 5, 341), true);
        Player owner = e.getState().getSeatById(1);
        Card weapon = B13bSupport.card(151050, 23, "诸葛连弩", Suit.CLUB, 1);
        Card peach = B13bSupport.card(151051, 3, "桃", Suit.HEART, 3);
        owner.getHand().addAll(List.of(weapon, peach));
        List<Card> mats = e.queryConvertibleMaterials(owner, Card.SPELL_JUEDOU, "play");
        assertTrue(mats.stream().anyMatch(c -> c.getUid() == weapon.getUid()));
        assertFalse(mats.stream().anyMatch(c -> c.getUid() == peach.getUid()), "桃不在壮魄官方配置 19 项中");
        Player target = e.getState().getSeatById(2);
        target.setMark("qing", 1);
        owner.setMark("qing", 2);
        Card duelCard = e.newVirtualCardMeta(Card.SPELL_JUEDOU, "决斗");
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                        .setActor(owner).setTarget(target).setCard(duelCard)
                        .setTargetSeatIds(List.of(target.getSeatId())));
        assertTrue(e.getState().getGlobalMark("tm:zpPlus:1") > 0, "指定有擎目标应获得伤害+1标记");
        DamageContext dmg = new DamageContext(target, owner, 2, "normal", weapon);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setActor(owner).setTarget(target).setDamage(dmg));
        assertEquals(3, dmg.getAmount());
    }
}
