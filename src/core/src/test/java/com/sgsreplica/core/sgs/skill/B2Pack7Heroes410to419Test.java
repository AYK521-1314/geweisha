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

/** B2-P07 cid 410–419 逐将单测（严畯~潘濬，正向＋边界/否定）。 */
class B2Pack7Heroes410to419Test {
    @Test
    void yanJunGuanChaoDrawsOnAscendingPoint() {
        GameEngine e = scene(410, 41001L);
        Player o = me(e);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_guanchao7", List.of(), List.of()));
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, null, c(410100, "杀", Suit.SPADE, 3), Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(797) + "draw"));
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, null, c(410101, "杀", Suit.SPADE, 2), Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(797) + "draw"), "非递增不摸牌");
    }

    @Test
    void yanJunXunXianGivesDiscardToHigherHp() {
        GameEngine e = scene(410, 41002L);
        Player o = me(e), t = at(e, 1);
        o.setHp(1);
        t.setHp(4);
        Card sha = c(410110, "杀", Suit.SPADE, 3);
        e.getState().getDiscardPile().add(sha);
        int h0 = t.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.B2_CARD_TO_DISCARD_BATCH,
                new SkillContext(e, TriggerTiming.B2_CARD_TO_DISCARD_BATCH).setActor(o).setTarget(o)
                        .setCards(List.of(sha)));
        assertEquals(1, mark(e, B2P07Support.key(2706) + "give"));
        assertEquals(h0 + 1, t.getHand().size());
    }

    @Test
    void liDianXunXunReordersTopFour() {
        GameEngine e = scene(411, 41101L);
        Player o = me(e);
        Card a = c(411100, "杀", Suit.SPADE, 3), b = c(411101, "杀", Suit.SPADE, 4);
        Card x = c(411102, "闪", Suit.HEART, 5), y = c(411103, "闪", Suit.HEART, 6);
        putTop(e, a, b, x, y);
        emit(e, TriggerTiming.PHASE_DRAW_START, o, o, null, Phase.DRAW);
        assertEquals(1, mark(e, B2P07Support.key(725) + "reorder"));
        List<Card> top = B2P07Support.peekTop(e, 2);
        assertEquals(a.getUid(), top.get(0).getUid());
        assertEquals(b.getUid(), top.get(1).getUid());
    }

    @Test
    void liDianWangXiDrawsTwoAndGivesOne() {
        GameEngine e = scene(411, 41102L);
        Player o = me(e), t = at(e, 1);
        int beforeO = o.getHand().size(), beforeT = t.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(t).setTarget(t).setDamage(new DamageContext(o, t, 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(2, mark(e, B2P07Support.key(2704) + "draw"));
        assertEquals(beforeO + 1, o.getHand().size(), "摸2交1净+1");
        assertEquals(beforeT + 1, t.getHand().size());
    }

    @Test
    void siMaLangJunBingExchangesAllHand() {
        GameEngine e = scene(412, 41201L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(412100, "闪", Suit.HEART, 8));
        t.getHand().add(c(412101, "杀", Suit.SPADE, 3));
        emit(e, TriggerTiming.PHASE_END, t, t, null, Phase.PLAY);
        assertEquals(2, mark(e, B2P07Support.key(269) + "exchange"), "郡兵摸1后交出2张并收回等量2张");
        assertTrue(t.getHand().size() >= 1, "郡兵交还等量牌");
    }

    @Test
    void siMaLangQuJiHealsAndCostsHpForBlackDiscard() {
        GameEngine e = scene(412, 41202L);
        Player o = me(e), t = at(e, 1);
        o.setHp(2);
        t.setHp(2);
        Card black = c(412110, "杀", Suit.SPADE, 4);
        o.getHand().add(black);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_quji7",
                List.of(t.getSeatId()), List.of(black.getUid())));
        assertEquals(1, mark(e, B2P07Support.key(270) + "heal"));
        assertEquals(1, mark(e, B2P07Support.key(270) + "blackCost"));
        assertEquals(3, t.getHp());
    }

    @Test
    void duJiAnDongPreventsDamageAndExemptsHearts() {
        GameEngine e = scene(413, 41301L);
        Player o = me(e), src = at(e, 1);
        o.getHand().add(c(413100, "闪", Suit.HEART, 6));
        DamageContext d = new DamageContext(o, src, 2, "normal", null);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setActor(src).setTarget(o).setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertTrue(d.isPrevented(), "安东防止伤害");
        assertEquals(1, mark(e, B2P07Support.key(799) + "heart:" + o.getSeatId()));
        SkillContext limit = new SkillContext(e, TriggerTiming.B2_HAND_LIMIT_COUNT).setActor(o).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.B2_HAND_LIMIT_COUNT, limit);
        assertTrue(limit.getNumeric("countedHand", 0) < 0, "红桃不计入手牌上限");
    }

    @Test
    void duJiYingShiPutsHeartsAndClaimsOnDeath() {
        GameEngine e = scene(413, 41302L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(413110, "桃", Suit.HEART, 9));
        o.getHand().add(c(413111, "桃", Suit.HEART, 8));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(2, mark(e, B2P07Support.key(800) + "put"));
        assertEquals(2, B2P07Support.outsideOf(t, 800).size());
        assertTrue(e.getState().getDiscardPile().isEmpty(), "应势酬牌入外挂区而不入弃牌堆");
        emit(e, TriggerTiming.PLAYER_DEATH, null, t, null, Phase.PLAY);
        assertEquals(2, mark(e, B2P07Support.key(800) + "claim"));
        assertEquals(2, o.getHand().size(), "酬角色死亡时杜畿收回所有酬");
    }

    @Test
    void liuYanTuSheDrawsWhenNoBasicInHand() {
        GameEngine e = scene(414, 41401L);
        Player o = me(e), t = at(e, 1);
        Card trick = c(414100, "过河拆桥", Suit.HEART, 3);
        o.getHand().add(trick);
        int before = o.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t).setCard(trick).setTargetSeatIds(List.of(t.getSeatId()));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(1, mark(e, B2P07Support.key(801) + "draw"));
        assertEquals(before + 1, o.getHand().size());
    }

    @Test
    void liuYanLiMuPlacesVirtualLeBuAndGrantsUnlimitedSha() {
        GameEngine e = scene(414, 41402L);
        Player o = me(e);
        Card diamond = c(414110, "闪", Suit.DIAMOND, 5);
        o.getHand().add(diamond);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_limu7", List.of(), List.of(diamond.getUid())));
        assertEquals(1, mark(e, B2P07Support.key(802) + "use"));
        assertFalse(o.getJudgeArea().isEmpty(), "判定区有乐不思蜀");
        SkillContext limit = new SkillContext(e, TriggerTiming.CARD_LIMIT)
                .setActor(o).setTarget(o).setPurpose("sha_limit");
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, limit);
        assertTrue(limit.getBoolean("unlimitedSha"));
    }

    @Test
    void zhangLuYiShePutsRiceAndHealsOnLastRemoved() {
        GameEngine e = scene(415, 41501L);
        Player o = me(e);
        o.setHp(1);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(2, mark(e, B2P07Support.key(259) + "put"));
        assertEquals(2, B2P07Support.outsideOf(o, 259).size());
        for (Card c : new java.util.ArrayList<>(B2P07Support.outsideOf(o, 259))) {
            B2P07Support.removeOutside(o, 259, c);
        }
        SkillContext out = new SkillContext(e, TriggerTiming.CARD_OUTSIDE_CHANGE)
                .setActor(o).setTarget(o).setPurpose("out");
        e.getSkillEngine().emit(TriggerTiming.CARD_OUTSIDE_CHANGE, out);
        assertEquals(1, mark(e, B2P07Support.key(259) + "heal"));
    }

    @Test
    void zhangLuBuShiAndMiDaoConsumeRice() {
        GameEngine e = scene(415, 41502L);
        Player o = me(e), t = at(e, 1);
        Card rice1 = c(415100, "杀", Suit.SPADE, 4);
        B2P07Support.putOutside(o, 259, rice1);
        SkillContext dmg = new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(t).setTarget(o).setDamage(new DamageContext(o, t, 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, dmg);
        assertEquals(1, mark(e, B2P07Support.key(260) + "take"));
        Card rice2 = c(415101, "闪", Suit.HEART, 4);
        B2P07Support.putOutside(o, 259, rice2);
        JudgeContext jc = new JudgeContext(o, null, c(415102, "杀", Suit.SPADE, 8), "skill");
        SkillContext rep = new SkillContext(e, TriggerTiming.JUDGE_REPLACE)
                .setActor(o).setTarget(o).setJudge(jc);
        e.getSkillEngine().emit(TriggerTiming.JUDGE_REPLACE, rep);
        assertTrue(jc.isReplaced(), "米道改判生效");
        assertEquals(1, mark(e, B2P07Support.key(261) + "replace"));
    }

    @Test
    void sunQianQianYaGivesHandOnTrickTarget() {
        GameEngine e = scene(416, 41601L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(416100, "闪", Suit.HEART, 4));
        int before = t.getHand().size();
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, t, o,
                c(416101, "过河拆桥", Suit.HEART, 3), Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(378) + "give"));
        assertEquals(before + 1, t.getHand().size());
    }

    @Test
    void sunQianShuiMengPindianAtPhaseEnd() {
        GameEngine e = scene(416, 41602L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(416110, "杀", Suit.SPADE, 9));
        t.getHand().add(c(416111, "杀", Suit.CLUB, 3));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(mark(e, B2P07Support.key(379) + "win") + mark(e, B2P07Support.key(379) + "lose") == 1,
                "说盟拼点产出胜负标记");
    }

    @Test
    void qinMiJianZhengRedirectsNonBlackSha() {
        GameEngine e = scene(417, 41701L);
        Player o = me(e), src = at(e, 1), victim = at(e, 2);
        o.getHand().add(c(417100, "闪", Suit.HEART, 4));
        wear(e, src, eq(417101, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(src).setTarget(victim).setCard(c(417102, "杀", Suit.HEART, 7));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(1, mark(e, B2P07Support.key(790) + "cancel"));
        assertEquals(1, mark(e, B2P07Support.key(790) + "redirect"));
        assertEquals(o.getSeatId(), ctx.getTargetSeatIds().get(0));
    }

    @Test
    void qinMiTianBianTreatsHeartAsKing() {
        GameEngine e = scene(417, 41702L);
        Player o = me(e);
        Card heart = c(417110, "杀", Suit.HEART, 2);
        SkillContext ctx = new SkillContext(e, TriggerTiming.B2_PINDIAN_REVEAL)
                .setActor(o).setTarget(o).setCard(heart).setNumeric("initiatorPoint", 2);
        e.getSkillEngine().emit(TriggerTiming.B2_PINDIAN_REVEAL, ctx);
        assertEquals(13, ctx.getNumeric("initiatorPoint", 0), "红桃视为K");
        assertEquals(1, mark(e, B2P07Support.key(792) + "heartK"));
    }

    @Test
    void xueZongFuNanTakesResponseCard() {
        GameEngine e = scene(418, 41801L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(418100, "闪", Suit.HEART, 4));
        int before = o.getHand().size();
        emit(e, TriggerTiming.TARGET_RESPONSE, t, o, c(418101, "杀", Suit.SPADE, 5), Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(793) + "take"));
        assertEquals(before + 1, o.getHand().size());
    }

    @Test
    void xueZongJieXunIncrementsCastTimes() {
        GameEngine e = scene(418, 41802L);
        Player o = me(e);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(794) + "times:" + o.getSeatId()));
    }

    @Test
    void panJunGuanWeiSchedulesExtraTurn() {
        GameEngine e = scene(419, 41901L);
        Player o = me(e);
        o.getHand().add(c(419100, "杀", Suit.SPADE, 3));
        o.recordTurnUsedCard("basic");
        o.recordTurnUsedCard("basic");
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(803) + "extra"));
    }

    @Test
    void panJunGongQingCapsAndBoostsDamageByRange() {
        GameEngine e = scene(419, 41902L);
        Player o = me(e), src = at(e, 1);
        DamageContext low = new DamageContext(o, src, 2, "normal", null);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setActor(src).setTarget(o).setDamage(low));
        assertEquals(1, low.getAmount());
        assertEquals(1, mark(e, B2P07Support.key(804) + "cap"));
        com.sgsreplica.core.sgs.model.Equipment weapon = new com.sgsreplica.core.sgs.model.Equipment(
                eq(419110, "青龙偃月刀", Suit.SPADE, 5, EquipSlot.WEAPON), EquipSlot.WEAPON, 5, 0, 0);
        src.equip(weapon);
        e.getSkillEngine().syncEquipmentSkills();
        DamageContext high = new DamageContext(o, src, 1, "normal", null);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setActor(src).setTarget(o).setDamage(high));
        assertEquals(2, high.getAmount());
        assertEquals(1, mark(e, B2P07Support.key(804) + "plus"));
    }
}
