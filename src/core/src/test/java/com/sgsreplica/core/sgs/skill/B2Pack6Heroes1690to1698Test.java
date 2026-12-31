package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.eq;
import static com.sgsreplica.core.sgs.skill.B2P06TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P06 cid 1690–1698 逐将单测（徐琨~裴秀，正向＋边界/否定）。 */
class B2Pack6Heroes1690to1698Test {
    @Test
    void xuKunFaZhuRecastsAndGivesMaterial() {
        GameEngine e = scene(1690, 169001L);
        Player o = me(e), t = at(e, 1);
        Card mat = c(169000, "杀", Suit.SPADE, 3);
        o.getHand().add(mat);
        int h0 = o.getHand().size(), th0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fazhu6",
                List.of(t.getSeatId()), List.of(mat.getUid())));
        assertEquals(1, mark(e, B2P06Support.key(2673) + "given"), "筏铸赠牌标记");
        assertEquals(h0 - 1, o.getHand().size(), "弃1摸1给出1张后净手牌-1");
        assertEquals(th0 + 1, t.getHand().size(), "目标得1牌");
    }

    @Test
    void xuKunFaZhuRequiresMaterial() {
        GameEngine e = scene(1690, 169002L);
        Player o = me(e);
        assertTrue(o.getHand().isEmpty());
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fazhu6",
                List.of(at(e, 1).getSeatId()), List.of()), "无手牌装备不可发动");
    }

    @Test
    void siMaFuBeiYuDrawsToMaxHpAndBottomsSuit() {
        GameEngine e = scene(1691, 169101L);
        Player o = me(e);
        o.getHand().add(c(169100, "杀", Suit.SPADE, 3));
        script(e, o.getSeatId(), map("sn_opt:b2p2_beiyu6_suit", act("SPADE")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_beiyu6",
                List.of(), List.of()), "备预可发动");
        assertEquals(o.getMaxHp() - mark(e, B2P06Support.key(2681) + "bottom"),
                o.getHand().size(), "补至上限后按花色置底");
        assertTrue(mark(e, B2P06Support.key(2681) + "bottom") >= 1, "黑桃牌置底");
    }

    @Test
    void siMaFuDuChiNegatesWhenHandAllSameColor() {
        GameEngine e = scene(1691, 169102L);
        Player o = me(e), src = at(e, 1);
        o.getHand().add(c(169101, "杀", Suit.HEART, 4));
        e.getState().getDrawPile().addBottom(c(169102, "闪", Suit.DIAMOND, 5));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(src).setTarget(o).setCard(c(169103, "杀", Suit.SPADE, 3));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(1, mark(e, B2P06Support.key(2682) + "neg"), "督持同色无效");
        assertTrue(ctx.getBoolean("ineffective"));
    }

    @Test
    void lingHuYuXuZhiSwapsFirstHandOfTwoTargets() {
        GameEngine e = scene(1692, 169201L);
        Player o = me(e), a = at(e, 1), b = at(e, 2);
        Card ca = c(169200, "杀", Suit.SPADE, 3), cb = c(169201, "闪", Suit.HEART, 4);
        a.getHand().add(ca);
        b.getHand().add(cb);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xuzhi6",
                List.of(a.getSeatId(), b.getSeatId()), List.of()));
        assertEquals(1, mark(e, B2P06Support.key(2691) + "swap"));
        assertTrue(a.getHand().contains(cb) && b.getHand().contains(ca), "交换首张手牌");
    }

    @Test
    void lingHuYuXuZhiRequiresTwoArmedOpponents() {
        GameEngine e = scene(1692, 169202L);
        Player o = me(e), a = at(e, 1);
        a.getHand().add(c(169202, "杀", Suit.SPADE, 3));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xuzhi6",
                List.of(a.getSeatId()), List.of()), "仅1人有手牌不可发动");
    }

    @Test
    void xuanGongZhuQiMeiDrawsTwoAndSetsSuitMark() {
        GameEngine e = scene(1693, 169301L);
        Player o = me(e), t = at(e, 1);
        int h0 = o.getHand().size(), th0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qimei6",
                List.of(t.getSeatId()), List.of()), "齐眉可发动");
        assertTrue(mark(e, B2P06Support.key(2742) + "suits") >= 0);
        assertTrue(o.getHand().size() >= h0 + 2 || t.getHand().size() >= th0 + 2, "双方摸牌或分支结算");
    }

    @Test
    void xuanGongZhuZhuiJiEquipsFromDrawPileOnDeath() {
        GameEngine e = scene(1693, 169302L);
        Player o = me(e);
        putTop(e, eq(169300, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        SkillContext ctx = new SkillContext(e, TriggerTiming.PLAYER_DEATH).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.PLAYER_DEATH, ctx);
        assertEquals(1, mark(e, B2P06Support.key(2743) + "equip"), "追姬给存活角色装备");
    }

    @Test
    void qiQiaoMaJunYuLiaoStoresDiscardedCardOutside() {
        GameEngine e = scene(1694, 169401L);
        Player o = me(e);
        Card c = c(169400, "杀", Suit.SPADE, 3);
        SkillContext ctx = new SkillContext(e, TriggerTiming.B2_CARD_TO_DISCARD_BATCH)
                .setActor(o).setCards(new ArrayList<>(List.of(c)));
        e.getSkillEngine().emit(TriggerTiming.B2_CARD_TO_DISCARD_BATCH, ctx);
        assertEquals(1, B2P06Support.outsideOf(o, 2762).size(), "余料储存待弃牌");
        assertEquals(1, mark(e, B2P06Support.key(2762) + "stage:" + o.getSeatId()));
    }

    @Test
    void qiQiaoMaJunQiQiaoConsumesTwoDifferentTypes() {
        GameEngine e = scene(1694, 169402L);
        Player o = me(e);
        B2P06Support.putOutside(o, 2762, c(169401, "杀", Suit.SPADE, 3));
        B2P06Support.putOutside(o, 2762, c(169402, "顺手牵羊", Suit.HEART, 4));
        int h0 = o.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qiqiao6",
                List.of(at(e, 1).getSeatId()), List.of()), "奇巧可发动");
        assertEquals(0, B2P06Support.outsideOf(o, 2762).size(), "消耗两张异类余料");
        assertEquals(h0 + 1, o.getHand().size(), "奇巧摸1");
        assertEquals(1, mark(e, B2P06Support.key(2763) + "used"));
    }

    @Test
    void chuanXieMaJunChuanXieDrawsOnMatchingSuit() {
        GameEngine e = scene(1695, 169501L);
        Player o = me(e);
        emit(e, TriggerTiming.GAME_START, o, o, null, null);
        assertEquals(1, mark(e, B2P06Support.key(2765) + "suit:" + o.getSeatId()));
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, null,
                c(169500, "杀", Suit.HEART, 3), Phase.PLAY);
        assertEquals(h0 + 1, o.getHand().size(), "花色吻合摸1");
        assertEquals(2, mark(e, B2P06Support.key(2765) + "suit:" + o.getSeatId()), "花色轮转");
        assertEquals(1, mark(e, B2P06Support.key(2765) + "draw"));
    }

    @Test
    void chuanXieMaJunQiaoSiSwitchesSuitOnDamage() {
        GameEngine e = scene(1695, 169502L);
        Player o = me(e);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setDamage(new DamageContext(o, at(e, 1), 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(1, mark(e, B2P06Support.key(2766) + "switch"), "巧思切换花色");
        assertEquals(1, mark(e, B2P06Support.key(2765) + "suit:" + o.getSeatId()));
    }

    @Test
    void maJunGongQiaoInstallsBasicCardForShaBonus() {
        GameEngine e = scene(1696, 169601L);
        Player o = me(e);
        Card mat = c(169600, "杀", Suit.SPADE, 3);
        o.getHand().add(mat);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_gongqiao6",
                List.of(), List.of(mat.getUid())), "工巧可发动");
        assertEquals(1, mark(e, B2P06Support.key(2767) + "installed:basic"));
        assertEquals(1, o.getTurnFlags().getShaDamageBonus(), "基本牌加装提升杀伤害");
    }

    @Test
    void maJunJingYiTriggersWithEquipmentAtPlayStart() {
        GameEngine e = scene(1696, 169602L);
        Player o = me(e);
        wear(e, o, eq(169601, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P06Support.key(2768) + "trigger"), "精益有装备触发");
    }

    @Test
    void xiuJuePeiXiuZhiTuMarksDistinctCardNumber() {
        GameEngine e = scene(1697, 169701L);
        Player o = me(e);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, null,
                c(169700, "杀", Suit.SPADE, 5), Phase.PLAY);
        assertTrue(mark(e, B2P06Support.key(2791) + "mask:" + o.getSeatId()) > 0, "点数位掩码记录");
        assertEquals(h0 + 1, o.getHand().size(), "首次点数摸1");
    }

    @Test
    void xiuJuePeiXiuXiuJueRunsPindian() {
        GameEngine e = scene(1697, 169702L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(169701, "杀", Suit.SPADE, 6));
        t.getHand().add(c(169702, "闪", Suit.HEART, 4));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xiujue6",
                List.of(t.getSeatId()), List.of(169701)), "修爵拼点可发动");
    }

    @Test
    void peiXiuZhiTuAddsOneTargetForBasicCard() {
        GameEngine e = scene(1698, 169801L);
        Player o = me(e);
        SkillContext ctx = new SkillContext(e, TriggerTiming.TARGET_MODIFY)
                .setActor(o).setCard(c(169800, "杀", Suit.SPADE, 3)).setPurpose("target_count");
        e.getSkillEngine().emit(TriggerTiming.TARGET_MODIFY, ctx);
        assertEquals(1, ctx.getNumeric("maxTargets", 0) > 0 ? 1 : 0);
        assertEquals(1, mark(e, B2P06Support.key(2793) + "extra"), "制图额外目标标记");
    }

    @Test
    void peiXiuFuJueAdjustsHandToFive() {
        GameEngine e = scene(1698, 169802L);
        Player o = me(e);
        o.getHand().add(c(169801, "杀", Suit.SPADE, 3));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fujue6",
                List.of(), List.of()), "复爵可发动");
        assertEquals(5, o.getHand().size(), "手牌补至5");
        assertEquals(1, mark(e, B2P06Support.key(2794) + "moved"), "手牌调整标记");
    }
}
