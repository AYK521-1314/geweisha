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
import static com.sgsreplica.core.sgs.skill.B2P07TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P07 cid 430/431/1994 逐将单测（SP黄月英、SP太史慈、步骘变体，正向＋边界）。 */
class B2Pack7Heroes430to1994Test {
    @Test
    void spHuangYueYingJiQiaoDiscardsEquipAndGainsTricks() {
        GameEngine e = scene(430, 43001L);
        Player o = me(e);
        Card weapon = eq(430100, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON);
        Card armor = eq(430105, "八卦阵", Suit.SPADE, 2, EquipSlot.ARMOR);
        wear(e, o, weapon);
        wear(e, o, armor);
        putTop(e, c(430101, "杀", Suit.SPADE, 3), c(430102, "无中生有", Suit.HEART, 8),
                c(430103, "闪", Suit.DIAMOND, 4), c(430104, "过河拆桥", Suit.CLUB, 5));
        script(e, o.getSeatId(), map("b2p7_jiqiao_cost", uids(weapon.getUid(), armor.getUid())));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(2, mark(e, B2P07Support.key(271) + "gain"));
        assertTrue(o.getEquipment(EquipSlot.WEAPON).isEmpty());
    }

    @Test
    void spHuangYueYingLingLongAddsHandLimitWhenNoMount() {
        GameEngine e = scene(430, 43002L);
        Player o = me(e);
        emit(e, TriggerTiming.GAME_START, null, null, null, Phase.PREPARE);
        assertTrue((B2P07Support.mark(e.getState(), B2P07Support.key(272) + "active:" + o.getSeatId()) & 2) != 0);
        SkillContext limit = new SkillContext(e, TriggerTiming.B2_HAND_LIMIT_COUNT).setActor(o).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.B2_HAND_LIMIT_COUNT, limit);
        assertEquals(1, limit.getNumeric("countedHand", 0));
    }

    @Test
    void spTaiShiCiJiXuGuessesAndDiscardsWhenNoSha() {
        GameEngine e = scene(431, 43101L);
        Player o = me(e), t = at(e, 1);
        t.setHp(o.getHp());
        t.getHand().add(c(431100, "闪", Suit.HEART, 4));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jixu7", List.of(), List.of()));
        assertEquals(1, mark(e, B2P07Support.key(811) + "drop"));
        assertTrue(mark(e, B2P07Support.key(811) + "draw") >= 1, "猜错摸牌");
    }

    @Test
    void spTaiShiCiJiXuWithShaRecordsExtraTargets() {
        GameEngine e = scene(431, 43102L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(431110, "杀", Suit.SPADE, 7));
        t.setHp(o.getHp());
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jixu7", List.of(), List.of()));
        assertEquals(1, mark(e, B2P07Support.key(811) + "hasSha"));
        assertEquals(1, mark(e, B2P07Support.key(811) + "endPlay"), "无人猜错结束出牌阶段");
    }

    @Test
    void buZhi1994DingPanVariantUsesEquippedTarget() {
        GameEngine e = scene(1994, 199401L);
        Player o = me(e), t = at(e, 1);
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_dingpan1994",
                List.of(t.getSeatId()), List.of()));
        wear(e, t, eq(199410, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_dingpan1994",
                List.of(t.getSeatId()), List.of()));
        assertEquals(1, mark(e, B2P07Support.key(2536) + "use:" + o.getSeatId()));
    }

    @Test
    void buZhi1994HongDeSharesFactory288() {
        GameEngine e = scene(1994, 199402L);
        Player o = me(e), t = at(e, 1);
        int before = t.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED,
                new SkillContext(e, TriggerTiming.CARD_GAINED).setActor(o).setTarget(o)
                        .setCards(List.of(c(199411, "杀", Suit.SPADE, 3), c(199412, "闪", Suit.HEART, 4))));
        assertEquals(1, mark(e, B2P07Support.key(288) + "draw"));
        assertEquals(before + 1, t.getHand().size());
    }
}
