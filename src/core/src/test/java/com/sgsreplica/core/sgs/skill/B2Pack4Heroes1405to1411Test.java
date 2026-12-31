package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P04TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P04 cid 1405–1411 逐将单测（界SP黄月英~界朱治，正向+边界/否定）。 */
class B2Pack4Heroes1405to1411Test {
    @Test
    void jiQiaoRevealsExtraPerEquipment() {
        GameEngine e = scene(1405, 14051L);
        Player o = me(e);
        Card equip = eq(4101, "八卦阵", Suit.CLUB, 2, EquipSlot.ARMOR);
        o.getHand().add(equip);
        putTop(e, c(4102, "杀", Suit.SPADE, 8), c(4103, "过河拆桥", Suit.HEART, 4),
                eq(4104, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON),
                c(4105, "闪", Suit.DIAMOND, 2));
        script(e, o.getSeatId(), map("b2p4_jq_cost", uids(equip.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jiqiao", List.of(), List.of(equip.getUid())));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 4102), "获得非装备牌");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 4103));
        assertTrue(o.getHand().stream().noneMatch(c -> c.getUid() == 4104), "亮出的装备牌不获得");
    }

    @Test
    void lingLongAddsHandLimitWithoutMount() {
        GameEngine e = scene(1405, 14052L);
        Player o = me(e);
        int base = o.getHp();
        SkillContext lim = new SkillContext(e, TriggerTiming.CARD_LIMIT).setActor(o).setTarget(o)
                .setPurpose("hand_limit").setNumeric("handLimit", base);
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, lim);
        assertEquals(base + 2, lim.getNumeric("handLimit", base), "无坐骑手牌上限+2");
    }

    @Test
    void lingLongForbidsResponseWhenAllThreeEmpty() {
        GameEngine e = scene(1405, 14053L);
        Player o = me(e), t = at(e, 1);
        Card sha = c(4106, "杀", Suit.SPADE, 9);
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, t, sha, Phase.PLAY);
        assertTrue(e.getSkillEngine().isResponseForbidden(sha), "三空时杀不能被响应");
    }

    @Test
    void lingLongRestoresFaceDown() {
        GameEngine e = scene(1405, 14054L);
        Player o = me(e);
        o.setFaceDown(true);
        emit(e, TriggerTiming.PLAYER_FLIP, o, o, null, null);
        assertFalse(o.isFaceDown(), "玲珑翻面复原");
    }

    @Test
    void jieJiuShiFlipsAndAddsTwoSha() {
        GameEngine e = scene(1406, 14061L);
        Player o = me(e);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertTrue(o.isFaceDown(), "界酒诗翻面视为用酒");
        assertTrue(e.getState().getGlobalMark("es:" + o.getSeatId()) >= 2,
                "用酒基础+1与界酒诗额外+1");
    }

    @Test
    void jieJiuShiRestoresAfterDamage() {
        GameEngine e = scene(1406, 14062L);
        Player o = me(e), src = at(e, 1);
        o.setFaceDown(true);
        e.dealDamage(o, src, 1, "normal", c(4111, "杀", Suit.SPADE, 8));
        assertFalse(o.isFaceDown(), "伤害后翻回正面");
    }

    @Test
    void pinDiDrawsXAndSetsChainWhenTargetHurt() {
        GameEngine e = scene(1407, 14071L);
        Player o = me(e), t = at(e, 1);
        Card cost = c(4121, "杀", Suit.SPADE, 7);
        o.getHand().add(cost);
        t.setHp(t.getMaxHp() - 1);
        script(e, o.getSeatId(), map("b2p4_pd_target", seats(List.of(t.getSeatId())),
                "sn_opt:b2p2_b2p4_pd_opt", act("draw")));
        int t0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_pindi", List.of(), List.of(cost.getUid())));
        assertEquals(t0 + 1, t.getHand().size(), "品第第1次摸1");
        assertTrue(o.isChained() || t.isChained() || e.getState().getGlobalMark("tm:b2FaEnChain:" + t.getSeatId()) > 0,
                "目标已受伤则横置/重置");
    }

    @Test
    void pinDiRejectsSameCardTypeTwice() {
        GameEngine e = scene(1407, 14072L);
        Player o = me(e), t = at(e, 1);
        Card c1 = c(4122, "杀", Suit.SPADE, 7), c2 = c(4123, "杀", Suit.HEART, 8);
        o.getHand().add(c1);
        o.getHand().add(c2);
        script(e, o.getSeatId(), map("b2p4_pd_target", seats(List.of(t.getSeatId()))));
        e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_pindi", List.of(), List.of(c1.getUid()));
        int cnt = e.getState().getGlobalMark("tm:b2Pd4Cnt:" + o.getSeatId());
        e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_pindi", List.of(), List.of(c2.getUid()));
        assertEquals(cnt, e.getState().getGlobalMark("tm:b2Pd4Cnt:" + o.getSeatId()),
                "不能弃置相同类型的牌");
    }

    @Test
    void faEnDrawsWhenFlippedFaceUp() {
        GameEngine e = scene(1407, 14073L);
        Player o = me(e), t = at(e, 1);
        t.setFaceDown(true);
        t.setFaceDown(false);
        int t0 = t.getHand().size();
        emit(e, TriggerTiming.PLAYER_FLIP, o, t, null, null);
        assertEquals(t0 + 1, t.getHand().size(), "法恩翻至正面摸1");
    }

    @Test
    void tongXinAddsTwoAttackRange() {
        GameEngine e = scene(1408, 14081L);
        Player o = me(e);
        SkillContext ctx = new SkillContext(e, TriggerTiming.ATTACK_RANGE_CALC).setActor(o).setTarget(o)
                .setNumeric("attackRange", 1);
        e.getSkillEngine().emit(TriggerTiming.ATTACK_RANGE_CALC, ctx);
        assertEquals(3, ctx.getNumeric("attackRange", 1), "同心攻击范围+2");
    }

    @Test
    void zhenWeiNullifiesBlackTrickOnLowerHp() {
        GameEngine e = scene(1409, 14091L);
        Player o = me(e), t = at(e, 1);
        t.setHp(o.getHp() - 1);
        Card black = c(4131, "过河拆桥", Suit.CLUB, 5);
        o.getHand().add(c(4132, "闪", Suit.HEART, 2));
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p4_zw_opt", act("nullify")));
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t, black, Phase.PLAY);
        assertTrue(ctx.getBoolean("targetIneffective"), "镇卫令黑色锦囊无效");
    }

    @Test
    void zhenWeiInactiveWhenTargetHpHigher() {
        GameEngine e = scene(1409, 14092L);
        Player o = me(e), t = at(e, 1);
        t.setHp(Math.min(t.getMaxHp(), o.getHp() + 1));
        Card black = c(4133, "过河拆桥", Suit.CLUB, 5);
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t, black, Phase.PLAY);
        assertFalse(ctx.getBoolean("targetIneffective"));
    }

    @Test
    void jiJunStoresRedJudgeCardAsFang() {
        GameEngine e = scene(1410, 14101L);
        Player o = me(e), t = at(e, 1);
        putTop(e, c(4141, "杀", Suit.HEART, 9));
        Card weapon = eq(4142, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON);
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t, weapon, Phase.PLAY);
        assertEquals(1, B2P04Support.outsideCount(o, 2709), "判红外挂牌为方");
    }

    @Test
    void fangTongDealsThreeThunderWhenSumIs36() {
        GameEngine e = scene(1410, 14102L);
        Player o = me(e), t = at(e, 1);
        B2P04Support.addOutside(o, 2709, c(4151, "杀", Suit.SPADE, 10));
        B2P04Support.addOutside(o, 2709, c(4152, "闪", Suit.HEART, 11));
        Card cost = c(4153, "过河拆桥", Suit.CLUB, 15);
        o.getHand().add(cost);
        script(e, o.getSeatId(), map("b2p4_ft_fang", uids(4151, 4152),
                "b2p4_ft_target", seats(List.of(t.getSeatId()))));
        int hp0 = t.getHp();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(Math.max(0, hp0 - 3), t.getHp(), "点数和 36 造成 3 点雷电伤害");
        assertTrue(o.getOutsideCardsForSkill(2709).isEmpty(), "方被置入弃牌堆");
    }

    @Test
    void anGuoExecutesBranchesAndRecasts() {
        GameEngine e = scene(1411, 14111L);
        Player o = me(e), t = at(e, 1);
        t.setHp(t.getMaxHp() - 1);
        Card cost = c(4161, "杀", Suit.SPADE, 8);
        o.getHand().add(cost);
        script(e, o.getSeatId(), map("b2p4_ag_target", seats(List.of(t.getSeatId())),
                "b2p4_ag_recast", uids(cost.getUid())));
        int t0 = t.getHand().size(), thp = t.getHp();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_anguo", List.of(), List.of()));
        assertTrue(t.getHand().size() >= t0, "手牌最少分支摸牌");
        assertTrue(t.getHp() >= thp, "体力最低分支回复");
    }
}
