package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.eq;
import static com.sgsreplica.core.sgs.skill.B2P06TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P06 cid 1721–1735 逐将单测（怀刃伍孚~舒劭二号，正向＋边界/否定）。 */
class B2Pack6Heroes1721to1735Test {
    @Test
    void huaiRenWuFuArmsWithLastEquipAndGainsBonus() {
        GameEngine e = scene(1721, 172101L);
        Player o = me(e);
        for (EquipSlot slot : new java.util.ArrayList<>(o.getEquipmentSlots().keySet())) {
            o.unequip(slot);
        }
        wear(e, o, eq(172100, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_huaren6",
                List.of(at(e, 1).getSeatId()), List.of()), "怀刃可发动");
        assertEquals(1, mark(e, B2P06Support.key(2862) + "armed:" + o.getSeatId()));
        assertTrue(o.getEquipmentSlots().isEmpty(), "装备被弃置");
    }

    @Test
    void chiZeiDoesNotTriggerWithEmptyHand() {
        GameEngine e = scene(1721, 172102L);
        Player o = me(e);
        assertTrue(o.getHand().isEmpty());
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setDamage(new DamageContext(o, at(e, 1), 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertFalse(ctx.getBoolean("prohibited"), "无手牌不可拼点，斥贼不触发");
        assertEquals(0, mark(e, B2P06Support.key(2863) + "wins:" + o.getSeatId()));
    }

    @Test
    void qiaoLueGainsFirstHandOfTarget() {
        GameEngine e = scene(1722, 172201L);
        Player o = me(e), t = at(e, 1);
        Card stolen = c(172200, "闪", Suit.HEART, 4);
        t.getHand().add(stolen);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t).setCard(c(172201, "杀", Suit.SPADE, 3));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(1, mark(e, B2P06Support.key(2871) + "gain"), "趫掠获得目标手牌");
        assertTrue(o.getHand().contains(stolen));
        assertFalse(t.getHand().contains(stolen));
    }

    @Test
    void hanJieDiscardsBlackCardAtOthersTurnStart() {
        GameEngine e = scene(1722, 172202L);
        Player o = me(e), cur = at(e, 1);
        e.getState().setCurrentPlayerIndex(1);
        Card black = c(172202, "杀", Suit.SPADE, 3);
        o.getHand().add(black);
        emit(e, TriggerTiming.TURN_START, cur, cur, null, Phase.PREPARE);
        assertFalse(o.getHand().contains(black), "悍捷弃置黑牌");
    }

    @Test
    void zhongEGongAdjustsHandToMaxHp() {
        GameEngine e = scene(1724, 172401L);
        Player o = me(e);
        o.getHand().add(c(172400, "杀", Suit.SPADE, 3));
        script(e, o.getSeatId(), map("sn_opt:b2p2_zhonge6_opt", act("draw")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_zhonge6",
                List.of(at(e, 1).getSeatId()), List.of()), "忠锷可发动");
        assertEquals(o.getMaxHp() + 1, o.getHand().size(), "调至体力上限后双方摸牌");
    }

    @Test
    void jueKaiIsLimitedOncePerGame() {
        GameEngine e = scene(1724, 172402L);
        Player o = me(e);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_juekai6",
                List.of(), List.of()), "绝忾首次可发动");
        assertEquals(1, mark(e, B2P06Support.key(2865) + "lock:" + o.getSeatId()));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_juekai6",
                List.of(), List.of()), "限定技不可二次发动");
    }

    @Test
    void yiJuDiscardsFirstFieldCardWhenSingleTargeted() {
        GameEngine e = scene(1725, 172501L);
        Player o = me(e), src = at(e, 1);
        Card drop = c(172500, "杀", Suit.SPADE, 3);
        o.getHand().add(drop);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(src).setTarget(o).setCard(c(172501, "杀", Suit.SPADE, 4))
                .setTargetSeatIds(new java.util.ArrayList<>(List.of(o.getSeatId())));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(1, mark(e, B2P06Support.key(3708) + "drop"), "义拒弃置区域牌");
        assertFalse(o.getHand().contains(drop));
    }

    @Test
    void shuGuoDrawsUpToFiveFromDiscardedBatch() {
        GameEngine e = scene(1725, 172502L);
        Player o = me(e);
        SkillContext batch = new SkillContext(e, TriggerTiming.B2_CARD_TO_DISCARD_BATCH)
                .setActor(o).setCards(new java.util.ArrayList<>(List.of(
                        c(172502, "杀", Suit.SPADE, 3), c(172503, "闪", Suit.HEART, 4))));
        e.getSkillEngine().emit(TriggerTiming.B2_CARD_TO_DISCARD_BATCH, batch);
        assertEquals(2, mark(e, B2P06Support.key(3709) + "discarded:" + o.getSeatId()));
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.TURN_END, o, o, null, Phase.PLAY);
        assertEquals(h0 + 2, o.getHand().size(), "回合结束按已弃数摸牌");
        assertEquals(2, mark(e, B2P06Support.key(3709) + "draw"));
    }

    @Test
    void bianCaiRevealsTopCardAtTurnStart() {
        GameEngine e = scene(1726, 172601L);
        Player o = me(e);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.TURN_START, o, o, null, Phase.PREPARE);
        assertTrue(o.getHand().size() > h0, "辨材展示并拿走牌堆顶牌");
    }

    @Test
    void cuiRenInstallsWeaponAndMarksUnlimitedDistance() {
        GameEngine e = scene(1726, 172602L);
        Player o = me(e);
        wear(e, o, eq(172600, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_cuiren6",
                List.of(), List.of(172600)), "淬刃可发动");
        assertEquals(1, mark(e, B2P06Support.key(3509) + "weapon:" + o.getSeatId()));
        assertTrue(o.getEquipmentSlots().isEmpty(), "武器被弃置");
    }

    @Test
    void huanLingRecastsAndSummonsSeed() {
        GameEngine e = scene(1727, 172701L);
        Player o = me(e);
        Card seed = c(172700, "杀", Suit.SPADE, 3);
        o.getHand().add(seed);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_huanling6",
                List.of(at(e, 1).getSeatId()), List.of(seed.getUid())), "唤灵可发动");
        assertEquals(1, mark(e, B2P06Support.key(3511) + "summon"));
        assertFalse(o.getHand().contains(seed), "种子牌被弃置");
    }

    @Test
    void shenDuanArmorRaisesMaxHpAndHeals() {
        GameEngine e = scene(1727, 172702L);
        Player o = me(e);
        int max0 = o.getMaxHp();
        o.setHp(max0 - 1);
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, null,
                eq(172701, "八卦阵", Suit.HEART, 2, EquipSlot.ARMOR), Phase.PLAY);
        assertEquals(max0 + 1, o.getMaxHp(), "神锻防具体力上限+1");
        assertEquals(max0, o.getHp(), "神锻回复1点");
    }

    @Test
    void diYinDrawsForSameHpVictimOnDamageAfter() {
        GameEngine e = scene(1729, 172901L);
        Player o = me(e);
        int h0 = o.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setDamage(new DamageContext(o, at(e, 1), 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(1, mark(e, B2P06Support.key(3600) + "healDraw"));
        assertTrue(o.getHand().size() > h0, "同体力角色摸牌");
    }

    @Test
    void boQiaRecastsThreeAndMarksUse() {
        GameEngine e = scene(1729, 172902L);
        Player o = me(e);
        Card a = c(172900, "杀", Suit.SPADE, 3);
        Card b = c(172901, "闪", Suit.HEART, 4);
        Card d = c(172902, "桃", Suit.CLUB, 5);
        o.getHand().add(a);
        o.getHand().add(b);
        o.getHand().add(d);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_boqia6",
                List.of(), List.of(a.getUid(), b.getUid(), d.getUid())), "博洽可发动");
        assertEquals(1, mark(e, B2P06Support.key(3601) + "n:" + o.getSeatId()));
        assertFalse(o.getHand().contains(a) || o.getHand().contains(b) || o.getHand().contains(d));
    }

    @Test
    void kanLvGivesDistinctSuitCardOnDamageAfter() {
        GameEngine e = scene(1730, 173001L);
        Player o = me(e);
        o.getHand().add(c(173000, "杀", Suit.SPADE, 3));
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setDamage(new DamageContext(o, at(e, 1), 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(1, mark(e, B2P06Support.key(3602) + "used"), "勘律触发");
    }

    @Test
    void shenWeiDiscardsForPeachWhenDying() {
        GameEngine e = scene(1730, 173002L);
        Player o = me(e);
        o.getHand().add(c(173001, "杀", Suit.SPADE, 3));
        o.setHp(1);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DYING).setActor(o).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.DYING, ctx);
        assertEquals(1, mark(e, B2P06Support.key(3603) + "peach"), "慎微濒死自救");
        assertEquals(2, o.getHp());
    }

    @Test
    void jianLeiAddsAttackRangeAndDistance() {
        GameEngine e = scene(1732, 173201L);
        Player o = me(e);
        SkillContext atk = new SkillContext(e, TriggerTiming.ATTACK_RANGE_CALC).setActor(o);
        e.getSkillEngine().emit(TriggerTiming.ATTACK_RANGE_CALC, atk);
        assertEquals(0, atk.getNumeric("attackRange", 0), "无装备时不加攻击范围");
        wear(e, o, eq(173200, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        SkillContext atk2 = new SkillContext(e, TriggerTiming.ATTACK_RANGE_CALC).setActor(o);
        e.getSkillEngine().emit(TriggerTiming.ATTACK_RANGE_CALC, atk2);
        assertEquals(1, atk2.getNumeric("attackRange", 0), "装备花色计入攻击范围");
    }

    @Test
    void juZhiInstallsSuitAndMarksTarget() {
        GameEngine e = scene(1732, 173202L);
        Player o = me(e), t = at(e, 1);
        Card mat = c(173201, "杀", Suit.SPADE, 3);
        o.getHand().add(mat);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_juzhi6",
                List.of(t.getSeatId()), List.of(mat.getUid())), "踞峙可发动");
        assertEquals(t.getSeatId(), mark(e, B2P06Support.key(3951) + "target:" + o.getSeatId()));
        assertTrue(mark(e, B2P06Support.key(3951) + "suit:" + o.getSeatId() + ":" + Suit.SPADE.ordinal()) > 0);
    }

    @Test
    void gongJunDropsTargetCardAndGainsBottom() {
        GameEngine e = scene(1733, 173301L);
        Player o = me(e), t = at(e, 1);
        Card drop = c(173300, "杀", Suit.SPADE, 3);
        t.getHand().add(drop);
        int h0 = o.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t).setCard(c(173301, "杀", Suit.HEART, 4));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertFalse(t.getHand().contains(drop), "攻郡令目标弃牌");
        assertEquals(h0 + 1, o.getHand().size(), "攻郡从牌堆底摸1");
        assertTrue(mark(e, B2P06Support.key(3952) + "suits:" + o.getSeatId()) > 0);
    }

    @Test
    void zhuZhaiAwakensWithFourSuitBits() {
        GameEngine e = scene(1733, 173302L);
        Player o = me(e);
        B2P06Support.addMark(e.getState(), B2P06Support.key(3952) + "suits:" + o.getSeatId(), 15);
        emit(e, TriggerTiming.TURN_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P06Support.key(3953) + "awake:" + o.getSeatId()), "四花色集齐觉醒");
    }

    @Test
    void jingXunOneProhibitsAdjacentDamage() {
        GameEngine e = scene(1734, 173401L);
        Player o = me(e), v = at(e, 1);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setDamage(new DamageContext(v, at(e, 2), 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertTrue(ctx.getBoolean("prohibited"), "竞殉阻止相邻角色受伤");
        assertEquals(1, mark(e, B2P06Support.key(3984) + "used"));
        assertEquals(1, mark(e, B2P06Support.key(3984) + "heal:" + o.getSeatId()));
    }

    @Test
    void yinSiSavesDyingAndDrawsCards() {
        GameEngine e = scene(1734, 173402L);
        Player o = me(e);
        o.setHp(1);
        int h0 = o.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.DYING).setActor(o).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.DYING, ctx);
        assertEquals(1, mark(e, B2P06Support.key(3985) + "saved"), "荫嗣救回濒死角色");
        assertEquals(2, o.getHp());
        assertTrue(o.getHand().size() > h0, "荫嗣摸牌");
    }

    @Test
    void jingXunTwoHealsDyingOnFirstTrigger() {
        GameEngine e = scene(1735, 173501L);
        Player o = me(e);
        o.setHp(1);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DYING).setActor(o).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.DYING, ctx);
        assertEquals(1, mark(e, B2P06Support.key(3986) + "saved"), "竞殉救回濒死角色");
        assertTrue(o.getHp() > 0, "竞殉结算后存活");
    }

    @Test
    void zhenMinGivesCardOnCardGained() {
        GameEngine e = scene(1735, 173502L);
        Player o = me(e);
        Card given = c(173500, "杀", Suit.SPADE, 3);
        o.getHand().add(given);
        emit(e, TriggerTiming.CARD_GAINED, o, o, given, Phase.PLAY);
        assertEquals(1, mark(e, B2P06Support.key(3987) + "given"), "赈民赠牌标记");
        assertFalse(o.getHand().contains(given), "赠出首张手牌");
    }
}
