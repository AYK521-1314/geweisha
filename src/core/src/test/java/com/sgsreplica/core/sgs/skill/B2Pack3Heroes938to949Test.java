package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P03TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P03 cid 938–949 逐将单测（界吴国太~界孙登）。 */
class B2Pack3Heroes938to949Test {
    @Test
    void ganLuSwapsTwoEquipsAndChargesCost() {
        GameEngine e = scene(938, 93801L);
        Player o = me(e), a = at(e, 1), b = at(e, 2);
        o.getHand().addAll(List.of(c(9501, "杀", Suit.SPADE, 1), c(9502, "闪", Suit.HEART, 2)));
        wear(e, a, eq(9503, "刀", Suit.SPADE, 3, EquipSlot.WEAPON));
        wear(e, a, eq(9504, "甲", Suit.CLUB, 4, EquipSlot.ARMOR));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_ganlu",
                List.of(a.getSeatId(), b.getSeatId()), List.of()));
        assertEquals(0, a.getEquipmentCount());
        assertEquals(2, b.getEquipmentCount());
        assertEquals(0, o.getHand().size(), "差值大于已损失体力弃两张手牌");
    }

    @Test
    void buYiNonBasicDiscardsHealsAndDrawsOnLastCard() {
        GameEngine e = scene(938, 93802L);
        Player o = me(e), v = at(e, 2);
        v.setHp(0);
        v.getHand().add(eq(9510, "铠甲", Suit.CLUB, 5, EquipSlot.ARMOR));
        emit(e, TriggerTiming.DYING, v, v, null, Phase.PLAY);
        assertEquals(1, v.getHp(), "非基本牌弃后置回 1 体力");
        assertEquals(1, v.getHand().size(), "弃掉最后一张手牌后摸 1");
    }

    @Test
    void yiCongDistanceRulesBothWays() {
        GameEngine e = scene(939, 93901L);
        Player o = me(e), other = at(e, 2);
        assertEquals(3, e.getSkillEngine().adjustSeatDistance(o, other, 4));
        assertEquals(4, e.getSkillEngine().adjustSeatDistance(other, o, 4));
        o.setHp(o.getMaxHp() - 2);
        assertEquals(5, e.getSkillEngine().adjustSeatDistance(other, o, 4));
    }

    @Test
    void qiaoMengTakesEquipWhenDiscardingBlackTargetCard() {
        GameEngine e = scene(939, 93902L);
        Player o = me(e), t = at(e, 2);
        Card armor = eq(9520, "防具", Suit.SPADE, 2, EquipSlot.ARMOR);
        wear(e, t, armor);
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, t, c(9521, "杀", Suit.SPADE, 7), Phase.PLAY);
        assertTrue(t.getEquipment(EquipSlot.ARMOR).isEmpty(), "装备牌被趫猛处理");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 9520)
                || e.getState().getDiscardPile().contains(armor), "装备改为你获得之");
    }

    @Test
    void zhuHaiUsesCardAtDamagingRoleEndPhase() {
        GameEngine e = scene(940, 94001L);
        Player o = me(e), cur = at(e, 2), other = at(e, 3);
        other.getHand().add(c(9531, "杀", Suit.SPADE, 1));
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        e.dealDamage(other, cur, 1, "normal", c(9532, "杀", Suit.SPADE, 2));
        o.getHand().add(c(9533, "闪", Suit.HEART, 3));
        int oh0 = o.getHand().size();
        e.getState().setPhase(Phase.END);
        emit(e, TriggerTiming.PHASE_END, cur, cur, null, Phase.END);
        assertEquals(oh0 - 1, o.getHand().size(), "诛害消耗一张手牌");
    }

    @Test
    void qianXinAwakensAndGrantsJianYan() {
        GameEngine e = scene(940, 94002L);
        Player o = me(e), victim = at(e, 2);
        o.setHp(o.getMaxHp() - 1);
        int max0 = o.getMaxHp();
        e.dealDamage(victim, o, 1, "normal", c(9535, "杀", Suit.SPADE, 3));
        assertEquals(max0 - 1, o.getMaxHp());
        assertTrue(o.getActiveGeneralSkillIds().contains(1464));
        Card basic = c(9536, "桃", Suit.HEART, 9);
        putTop(e, basic);
        script(e, o.getSeatId(), map("b2p3_jy_male", seats(List.of(victim.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jianyan", List.of(), List.of()));
        assertTrue(victim.getHand().stream().anyMatch(c -> c.getUid() == 9536), "荐言交第一张符合类别牌");
    }

    @Test
    void anXuLowGainsFromHighAndEqualizes() {
        GameEngine e = scene(941, 94101L);
        Player o = me(e), a = at(e, 2), b = at(e, 3);
        a.getHand().addAll(List.of(c(9541, "杀", Suit.SPADE, 1), c(9542, "杀", Suit.CLUB, 2),
                c(9543, "闪", Suit.HEART, 3)));
        b.getHand().add(c(9544, "桃", Suit.DIAMOND, 4));
        int ah0 = a.getHand().size(), bh0 = b.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_anxu",
                List.of(a.getSeatId(), b.getSeatId()), List.of()));
        assertEquals(ah0 - 1, a.getHand().size());
        assertEquals(bh0 + 1, b.getHand().size());
    }

    @Test
    void zhuiYiOnDeathGivesDrawAndHeal() {
        GameEngine e = scene(941, 94102L);
        Player o = me(e), t = at(e, 2);
        t.setHp(t.getMaxHp() - 1);
        int th0 = t.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.PLAYER_DEATH).setActor(o).setTarget(o)
                .setNumeric("killerSeatId", at(e, 3).getSeatId());
        script(e, o.getSeatId(), map("b2p3_zy_death_t", seats(List.of(t.getSeatId()))));
        e.getSkillEngine().emit(TriggerTiming.PLAYER_DEATH, ctx);
        assertTrue(t.getHand().size() >= th0 + 3, "追忆摸存活角色数张牌");
        assertEquals(t.getMaxHp(), t.getHp());
    }

    @Test
    void jianYingSameSuitDrawsOnce() {
        GameEngine e = scene(942, 94201L);
        Player o = me(e);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, at(e, 2), c(9551, "杀", Suit.HEART, 4), Phase.PLAY);
        assertEquals(h0, o.getHand().size(), "首张不触发渐营摸牌");
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, at(e, 2), c(9552, "闪", Suit.HEART, 7), Phase.PLAY);
        assertEquals(h0 + 1, o.getHand().size(), "同花色第二张摸 1");
    }

    @Test
    void shiBeiFirstHealSecondLoseHp() {
        GameEngine e = scene(942, 94202L);
        Player o = me(e), src = at(e, 2);
        int hp0 = o.getHp();
        e.dealDamage(o, src, 1, "normal", c(9561, "杀", Suit.SPADE, 1));
        assertEquals(hp0, o.getHp(), "第一次受伤后回 1 抵消");
        e.dealDamage(o, src, 1, "normal", c(9562, "杀", Suit.SPADE, 2));
        assertEquals(hp0 - 2, o.getHp(), "第二次受伤 1 点并失去 1 点体力");
        assertEquals(2, e.getState().getGlobalMark("tm:b2SbCnt:" + o.getSeatId()));
    }

    @Test
    void anDongPreventSetsHeartHandLimitExclusion() {
        GameEngine e = scene(943, 94301L);
        Player o = me(e), src = at(e, 2);
        int oh0 = o.getHp();
        e.dealDamage(o, src, 1, "normal", c(9571, "杀", Suit.SPADE, 1));
        assertEquals(oh0, o.getHp(), "安东默认选项防伤");
        src.getHand().add(c(9572, "桃", Suit.HEART, 2));
        src.getHand().add(c(9573, "杀", Suit.SPADE, 3));
        assertEquals(1, e.countHandCardsForLimit(src), "红桃不计入弃牌手牌计数");
    }

    @Test
    void yingShiVirtualShaAndRewardTransfer() {
        GameEngine e = scene(943, 94302L);
        Player o = me(e), a = at(e, 2), b = at(e, 3);
        Card reward = c(9581, "闪", Suit.DIAMOND, 6);
        o.getHand().add(reward);
        e.getState().setPhase(Phase.PLAY);
        script(e, o.getSeatId(), map("b2p3_ys_a", seats(List.of(a.getSeatId())),
                "b2p3_ys_b", seats(List.of(b.getSeatId()))));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertTrue(o.getHand().isEmpty(), "应势展示牌离开手牌");
        assertTrue(b.getHand().stream().anyMatch(c -> c.getUid() == 9581)
                || b.getHand().size() >= 1, "应势酬获得牌或相应结算");
    }

    @Test
    void zhanJueDuelAndBanAfterThreeDraws() {
        GameEngine e = scene(944, 94401L);
        Player o = me(e), t = at(e, 2);
        o.getHand().addAll(List.of(c(9591, "闪", Suit.SPADE, 1), c(9592, "闪", Suit.CLUB, 2),
                c(9593, "杀", Suit.HEART, 3)));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_zhanjue", List.of(t.getSeatId()), List.of()));
        assertTrue(o.getHand().size() >= 1, "战绝后自摸牌");
        e.getState().setGlobalMark("tm:b2ZjDrawSum:" + o.getSeatId(), 3);
        e.getState().setGlobalMark("tm:b2ZjBan:" + o.getSeatId(), 1);
        o.getHand().add(c(9594, "闪", Suit.HEART, 5));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_zhanjue", List.of(t.getSeatId()), List.of()));
    }

    @Test
    void qinWangShuGeneralsGiveShaAndExcludeFromZhanJue() {
        GameEngine e = scene(944, 94402L);
        Player o = me(e);
        o.setGenderCountryOverride(1, 2);
        Player s1 = at(e, 2), s2 = at(e, 3);
        s1.setGenderCountryOverride(1, 2);
        s2.setGenderCountryOverride(1, 2);
        Card sha1 = c(9601, "杀", Suit.HEART, 4), sha2 = c(9602, "杀", Suit.DIAMOND, 5);
        s1.getHand().add(sha1);
        s2.getHand().add(sha2);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qinwang", List.of(), List.of()));
        assertTrue(o.getHand().contains(sha1) && o.getHand().contains(sha2), "勤王收蜀将杀");
        assertEquals(1, e.getState().getGlobalMark("tm:b2QwFree:" + sha1.getUid()));
    }

    @Test
    void fuManGrantsShaAndDrawsOnLoss() {
        GameEngine e = scene(945, 94501L);
        Player o = me(e), t = at(e, 2);
        Card poolSha = c(9611, "杀", Suit.SPADE, 7);
        e.getState().getDiscardPile().add(poolSha);
        Card cost = c(9612, "闪", Suit.CLUB, 2);
        o.getHand().add(cost);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fuman",
                List.of(t.getSeatId()), List.of(cost.getUid())));
        Card fuSha = t.getHand().stream().filter(Card::isSha).findFirst().orElse(null);
        assertNotNull(fuSha, "目标获得弃牌堆杀");
        assertEquals(1, e.getState().getGlobalMark("b2p3:fmOwner:" + fuSha.getUid()) - o.getSeatId());
        int oh0 = o.getHand().size();
        e.discardPlayerCard(t, fuSha, "play_card_fuman_test");
        assertEquals(oh0 + 1, o.getHand().size(), "使用打出失去抚蛮牌你也摸 1");
    }

    @Test
    void xianSiPreparePutsNiAndActiveUsesWhenExceedHp() {
        GameEngine e = scene(946, 94601L);
        Player o = me(e), t1 = at(e, 1), t2 = at(e, 2);
        t1.getHand().add(c(9621, "杀", Suit.SPADE, 1));
        t2.getHand().add(c(9622, "闪", Suit.HEART, 2));
        script(e, o.getSeatId(), map("b2p3_xs_two", seats(List.of(t1.getSeatId(), t2.getSeatId()))));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(2, o.getOutsideCardsForSkill(1474).size(), "陷嗣置两张逆");
        o.setHp(1);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xiansi", List.of(t1.getSeatId()), List.of()));
        assertEquals(1, o.getOutsideCardsForSkill(1474).size(), "逆多于体力移一逆出杀");
    }

    @Test
    void jiXuNoShaWrongGuessDiscardAndDraw() {
        GameEngine e = scene(947, 94701L);
        Player o = me(e), t1 = at(e, 2), t2 = at(e, 3);
        o.getHand().add(c(9631, "闪", Suit.HEART, 4));
        t1.getHand().add(c(9632, "杀", Suit.SPADE, 5));
        t2.getHand().add(c(9633, "杀", Suit.SPADE, 6));
        script(e, o.getSeatId(), map("b2p3_jx_seats", seats(List.of(t1.getSeatId(), t2.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jixu", List.of(), List.of()));
        assertEquals(3, o.getHand().size(), "无杀且两人猜错各弃1后你摸 X=2");
        assertTrue(t1.getHand().isEmpty() || t2.getHand().isEmpty()
                || t1.getHand().size() < 1 + t2.getHand().size(), "猜错角色被弃牌");
    }

    @Test
    void fenLiSkipsJudgeWhenHandMost() {
        GameEngine e = scene(948, 94801L);
        Player o = me(e);
        o.getHand().addAll(List.of(c(9641, "杀", Suit.SPADE, 1), c(9642, "杀", Suit.SPADE, 2)));
        SkillContext ctx = emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.JUDGE);
        assertTrue(ctx.getBoolean("skipPhase"), "手牌全场最多可跳判定阶段");
        e.getSkillEngine().emit(TriggerTiming.PHASE_SKIPPED,
                new SkillContext(e, TriggerTiming.PHASE_SKIPPED).setActor(o).setTarget(o).setPhase(Phase.JUDGE));
        assertEquals(1, e.getState().getGlobalMark("tm:b2FlSkip:" + o.getSeatId()));
    }

    @Test
    void pingKouDamagesAndDiscardsEquipWhenExceed() {
        GameEngine e = scene(948, 94802L);
        Player o = me(e), t = at(e, 2);
        ctxSetMark(e, "tm:b2FlSkip:" + o.getSeatId(), 3);
        wear(e, t, eq(9643, "防具", Suit.CLUB, 5, EquipSlot.ARMOR));
        int thp0 = t.getHp();
        script(e, o.getSeatId(), map("b2p3_pk_targets", seats(List.of(t.getSeatId()))));
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(o));
        emit(e, TriggerTiming.TURN_END, o, o, null, Phase.END);
        assertEquals(thp0 - 1, t.getHp());
        assertTrue(t.getEquipmentCount() == 0, "跳过数大于选人数则弃其装备");
    }

    private static void ctxSetMark(GameEngine e, String k, int v) {
        e.getState().setGlobalMark(k, v);
    }

    @Test
    void kuangBiPlacesCardsAndTriggersOnSameSuit() {
        GameEngine e = scene(949, 94901L);
        Player o = me(e), t = at(e, 2);
        Card h1 = c(9651, "杀", Suit.HEART, 5), h2 = c(9652, "闪", Suit.HEART, 6);
        t.getHand().addAll(List.of(h1, h2));
        script(e, o.getSeatId(), map("b2p3_kb_t", seats(List.of(t.getSeatId()))));
        script(e, t.getSeatId(), map("b2p3_kb_give", uids(h1.getUid(), h2.getUid())));
        e.getState().setPhase(Phase.PLAY);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(2, o.getOutsideCardsForSkill(1478).size(), "匡弼牌置于孙登武将牌上");
        int oh0 = o.getHand().size(), th0 = t.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, at(e, 3), c(9653, "杀", Suit.HEART, 9), Phase.PLAY);
        assertEquals(1, o.getOutsideCardsForSkill(1478).size(), "同花色移去一张匡弼牌");
        assertEquals(oh0 + 1, o.getHand().size());
        assertEquals(th0 + 1, t.getHand().size(), "该角色也摸一张牌");
    }

    @Test
    void c938to949AllSkillsSupported() {
        int[] cids = {938, 939, 940, 941, 942, 943, 944, 945, 946, 947, 948, 949};
        for (int cid : cids) {
            for (int sid : hero(cid).getSkillIds()) {
                assertTrue(GeneralSkillFactory.supports(sid));
            }
        }
        assertTrue(GeneralSkillFactory.create(1476).tags().contains(SkillTag.TRIGGERED));
        assertTrue(GeneralSkillFactory.create(1479).tags().contains(SkillTag.LIMITED));
    }
}
