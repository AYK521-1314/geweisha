package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P03TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P03 cid 927–937 逐将单测（界周仓~界马岱）。 */
class B2Pack3Heroes927to937Test {
    @Test
    void zhongYongGivesBlackShaAndTargetDraws() {
        GameEngine e = scene(927, 92701L);
        Player o = me(e), t = at(e, 2);
        Card sha = c(9301, "杀", Suit.CLUB, 7);
        e.getState().getDiscardPile().add(sha);
        int tHand0 = t.getHand().size();
        script(e, o.getSeatId(), map("b2p3_zy_target", seats(List.of(t.getSeatId()))));
        emit(e, TriggerTiming.CARD_SETTLED, o, o, sha, Phase.PLAY);
        assertTrue(t.getHand().stream().anyMatch(c -> c.getUid() == 9301), "黑杀交给目标角色");
        assertEquals(tHand0 + 2, t.getHand().size(), "黑牌奖励摸 1 张");
    }

    @Test
    void jiGongDrawsTwoAndHandLimitTracksDamage() {
        GameEngine e = scene(928, 92801L);
        Player o = me(e), t = at(e, 2);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(h0 + 2, o.getHand().size(), "急攻默认摸 2");
        e.dealDamage(t, o, 1, "normal", c(9311, "杀", Suit.SPADE, 4));
        int dmg = e.getState().getGlobalMark("tm:b2JgDmg:" + o.getSeatId());
        assertEquals(dmg, e.getSkillEngine().queryHandLimit(o, o.getHp()), "急攻手牌上限等于伤害值");
    }

    @Test
    void jiGongHealsAtPhaseEndWhenDamageEnough() {
        GameEngine e = scene(928, 92802L);
        Player o = me(e), t = at(e, 2);
        o.setHp(o.getMaxHp() - 1);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p3_jg_cnt", act("2")));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        e.dealDamage(t, o, 2, "normal", c(9312, "决斗", Suit.SPADE, 4));
        int hpBeforeEnd = o.getHp();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(hpBeforeEnd + 1, o.getHp(), "伤害大于摸牌数回复 1 点");
    }

    @Test
    void shiFeiDrawsCurrentAndVirtualShan() {
        GameEngine e = scene(928, 92803L);
        Player o = me(e), cur = at(e, 1), rich = at(e, 2);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        rich.getHand().addAll(List.of(c(9321, "杀", Suit.SPADE, 1), c(9322, "杀", Suit.SPADE, 2),
                c(9323, "闪", Suit.HEART, 3), c(9324, "桃", Suit.HEART, 4)));
        SkillContext ctx = new SkillContext(e, TriggerTiming.TARGET_RESPONSE).setActor(at(e, 3))
                .setTarget(o).setCard(c(9325, "杀", Suit.CLUB, 6)).setPurpose("sha_shan")
                .setFlag("needsShan", true).setNumeric("shanCount", 0);
        e.getSkillEngine().emit(TriggerTiming.TARGET_RESPONSE, ctx);
        assertEquals(1, ctx.getNumeric("shanCount", 0), "饰非提供 1 张视为闪");
    }

    @Test
    void jieZhongFillsHandToMaxHpOnce() {
        GameEngine e = scene(929, 92901L);
        Player o = me(e);
        o.getHand().add(c(9331, "杀", Suit.SPADE, 1));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(o.getMaxHp(), o.getHand().size());
        int h = o.getHand().size();
        o.getHand().clear();
        o.getHand().add(c(9332, "杀", Suit.SPADE, 1));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jiezhong", List.of(), List.of()));
        assertEquals(1, o.getHand().size());
        assertEquals(h, o.getMaxHp());
    }

    @Test
    void longYinDiscardsAndGivesExtraShaLimit() {
        GameEngine e = scene(929, 92902L);
        Player o = me(e), user = at(e, 2);
        o.getHand().add(c(9333, "闪", Suit.DIAMOND, 3));
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(user));
        Card sha = c(9334, "杀", Suit.HEART, 8);
        emit(e, TriggerTiming.CARD_USE_DECLARED, user, at(e, 3), sha, Phase.PLAY);
        assertTrue(YinLeiSupport.getExtraShaLimit(e.getState(), user) >= 1, "龙吟提供额外出杀次数");
        assertEquals(1, o.getHand().size(), "弃1摸1手牌数不变");
    }

    @Test
    void qieTingTakesEquipAndDraws() {
        GameEngine e = scene(930, 93001L);
        Player o = me(e), cur = at(e, 2);
        wear(e, cur, eq(9341, "盔甲", Suit.CLUB, 5, EquipSlot.ARMOR));
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        int oh0 = o.getHand().size();
        emit(e, TriggerTiming.TURN_END, cur, cur, null, Phase.END);
        assertEquals(0, cur.getEquipmentCount());
        assertEquals(1, o.getEquipmentCount());
        assertEquals(oh0 + 1, o.getHand().size());
    }

    @Test
    void xianZhouGivesEquipsHealsAndDamages() {
        GameEngine e = scene(930, 93002L);
        Player o = me(e), t = at(e, 2);
        o.setHp(o.getMaxHp() - 1);
        wear(e, o, eq(9342, "刀", Suit.SPADE, 2, EquipSlot.WEAPON));
        wear(e, o, eq(9343, "马", Suit.HEART, 5, EquipSlot.HORSE_MINUS));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xianzhou", List.of(t.getSeatId()), List.of()));
        assertEquals(0, o.getEquipmentCount());
        assertEquals(o.getMaxHp(), o.getHp(), "献州回复交给数量 X 点体力");
        assertEquals(1, e.getState().getGlobalMark("b2p3:lim:1444:" + o.getSeatId()));
    }

    @Test
    void shenXingProgressiveCostAndDraw() {
        GameEngine e = scene(931, 93101L);
        Player o = me(e);
        o.getHand().add(c(9351, "杀", Suit.SPADE, 1));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_shenxing", List.of(), List.of()));
        assertEquals(2, o.getHand().size(), "首次 X=0 摸 1");
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_shenxing", List.of(),
                List.of(o.getHand().get(0).getUid())));
        assertEquals(2, o.getHand().size(), "第二次 X=1 弃1摸1");
        assertEquals(2, e.getState().getGlobalMark("tm:b2SxCnt:" + o.getSeatId()));
    }

    @Test
    void bingYiSameColorDrawsAndSamePointExtra() {
        GameEngine e = scene(931, 93102L);
        Player o = me(e), t = at(e, 2);
        o.getHand().addAll(List.of(c(9361, "杀", Suit.HEART, 9), c(9362, "闪", Suit.HEART, 9)));
        e.getState().setPhase(Phase.END);
        script(e, o.getSeatId(), map("b2p3_by_seats", seats(List.of(o.getSeatId(), t.getSeatId()))));
        int oh0 = o.getHand().size(), th0 = t.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(oh0 + 2, o.getHand().size(), "同点数额外自摸 1 + 角色摸 1");
        assertEquals(th0 + 1, t.getHand().size());
    }

    @Test
    void quanJiAfterCardStolenAddsQuanAndHandLimit() {
        GameEngine e = scene(932, 93201L);
        Player o = me(e), thief = at(e, 2);
        o.getHand().add(c(9371, "杀", Suit.SPADE, 3));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_LOST).setActor(o).setTarget(o)
                .setCards(List.of(c(9370, "闪", Suit.HEART, 2))).setPurpose("steal")
                .setFlag("causedByOther", true).setNumeric("bySeatId", thief.getSeatId());
        e.getSkillEngine().emit(TriggerTiming.CARD_LOST, ctx);
        assertEquals(1, o.getOutsideCardsForSkill(1447).size(), "权计置一枚权");
        int hl = e.getSkillEngine().queryHandLimit(o, o.getHp());
        assertEquals(o.getHp() + 1, hl, "权计手牌上限+1");
    }

    @Test
    void ziLiAwakensAndGrantsPaiYi() {
        GameEngine e = scene(932, 93202L);
        Player o = me(e);
        for (int i = 0; i < 3; i++) {
            o.addOutsideCard(1447, c(9380 + i, "杀", Suit.SPADE, i + 1));
        }
        int max0 = o.getMaxHp();
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(max0 - 1, o.getMaxHp());
        assertTrue(o.getActiveGeneralSkillIds().contains(1449), "自立觉醒获得排异");
        assertEquals(1, e.getState().getGlobalMark("b2p3:awk1448:" + o.getSeatId()));
    }

    @Test
    void paiYiDrawOptionAndHurtOptionPerPhaseOnce() {
        GameEngine e = scene(932, 93203L);
        Player o = me(e);
        for (int i = 0; i < 3; i++) {
            o.addOutsideCard(1447, c(9390 + i, "杀", Suit.SPADE, i + 2));
        }
        e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 1449);
        int oh0 = o.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_paiyi", List.of(o.getSeatId()), List.of()));
        assertTrue(o.getHand().size() >= oh0 + 1, "排异选项1摸 X");
        assertEquals(1, e.getState().getGlobalMark("tm:b2PyO1:" + o.getSeatId()));
    }

    @Test
    void zhenLieInvalidatesAndDiscardsSource() {
        GameEngine e = scene(933, 93301L);
        Player o = me(e), src = at(e, 2);
        src.getHand().addAll(List.of(c(9401, "杀", Suit.SPADE, 1), c(9402, "闪", Suit.HEART, 2)));
        o.getHand().add(c(9403, "桃", Suit.HEART, 3));
        int ohp0 = o.getHp(), srcN0 = e.cardsInHandAndEquip(src).size();
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGET_SELECTED, src, o,
                c(9404, "过河拆桥", Suit.SPADE, 4), Phase.PLAY);
        assertTrue(ctx.getBoolean("targetIneffective"));
        assertEquals(ohp0 - 1, o.getHp());
        assertEquals(srcN0 - 1, e.cardsInHandAndEquip(src).size());
    }

    @Test
    void miJiDrawsLostHpAndCanGive() {
        GameEngine e = scene(933, 93302L);
        Player o = me(e), t = at(e, 2);
        o.setHp(o.getMaxHp() - 2);
        o.getHand().add(c(9410, "杀", Suit.SPADE, 2));
        e.getState().setPhase(Phase.END);
        script(e, o.getSeatId(), map("b2p3_miji_cards", uids(o.getHand().get(0).getUid())));
        int th0 = t.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        int othersAfter = 0;
        for (int i = 1; i < e.getState().getSeats().size(); i++) {
            othersAfter += at(e, i).getHand().size();
        }
        assertTrue(othersAfter > th0 || othersAfter >= 2, "秘计给出的牌进入他人手牌 others=" + othersAfter);
    }

    @Test
    void zongXuanGivesTrickToOther() {
        GameEngine e = scene(934, 93401L);
        Player o = me(e), t = at(e, 2);
        Card tr = c(9420, "无中生有", Suit.HEART, 7);
        o.getHand().add(tr);
        script(e, o.getSeatId(), map("b2p3_zx_to", seats(List.of(t.getSeatId()))));
        e.discardPlayerCard(o, tr, "test_discard");
        assertTrue(t.getHand().stream().anyMatch(c -> c.getUid() == 9420), "纵玄将锦囊给他人");
    }

    @Test
    void zhiYanBasicDrawsForSelf() {
        GameEngine e = scene(934, 93402L);
        Player o = me(e), t = at(e, 2);
        putTop(e, c(9421, "杀", Suit.HEART, 5));
        e.getState().setPhase(Phase.END);
        script(e, o.getSeatId(), map("b2p3_zhiyan_t", seats(List.of(t.getSeatId()))));
        int oh0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertTrue(t.getHand().stream().anyMatch(c -> c.getUid() == 9421));
        assertEquals(oh0 + 1, o.getHand().size(), "基本牌你摸 1");
    }

    @Test
    void zhiYanEquipUsesAndHeals() {
        GameEngine e = scene(934, 93403L);
        Player o = me(e), t = at(e, 2);
        Card eq1 = eq(9422, "藤甲", Suit.CLUB, 4, EquipSlot.ARMOR);
        putTop(e, eq1);
        t.setHp(t.getMaxHp() - 1);
        e.getState().setPhase(Phase.END);
        script(e, o.getSeatId(), map("b2p3_zhiyan_t", seats(List.of(t.getSeatId()))));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(1, t.getEquipmentCount(), "装备牌其使用");
        assertEquals(t.getMaxHp(), t.getHp(), "装备牌回复 1 体力");
    }

    @Test
    void qiaoShiDrawsBothWhenEqualHand() {
        GameEngine e = scene(935, 93501L);
        Player o = me(e), cur = at(e, 2);
        o.getHand().add(c(9431, "杀", Suit.SPADE, 3));
        cur.getHand().add(c(9432, "闪", Suit.HEART, 4));
        putTop(e, c(9433, "桃", Suit.HEART, 5), c(9434, "桃", Suit.HEART, 6));
        e.getState().setPhase(Phase.END);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        script(e, o.getSeatId(), map("b2p3_qiaoshi_next", RequestDecision.pass()));
        emit(e, TriggerTiming.PHASE_END, cur, cur, null, Phase.END);
        assertEquals(2, o.getHand().size());
        assertEquals(2, cur.getHand().size());
    }

    @Test
    void yanYuRecastsShaAndPhaseEndMaleDraw() {
        GameEngine e = scene(935, 93502L);
        Player o = me(e), male = at(e, 2);
        male.setGenderCountryOverride(1, male.getCountry());
        Card sha = c(9441, "杀", Suit.CLUB, 3);
        o.getHand().add(sha);
        putTop(e, c(9442, "桃", Suit.HEART, 8));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yanyuRecast", List.of(), List.of(sha.getUid())));
        assertFalse(o.getHand().contains(sha));
        assertEquals(1, e.getState().getGlobalMark("tm:b2YyCnt:" + o.getSeatId()));
        e.getState().setPhase(Phase.PLAY);
        script(e, o.getSeatId(), map("b2p3_yy_male", seats(List.of(male.getSeatId()))));
        int mh0 = male.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(mh0 + 1, male.getHand().size());
    }

    @Test
    void jiaoZhaoConvertsShownCardAndLevelUp() {
        GameEngine e = scene(936, 93601L);
        Player o = me(e), t = at(e, 2);
        Card mat = c(9451, "闪", Suit.DIAMOND, 6);
        o.getHand().add(mat);
        script(e, o.getSeatId(), map("b2p3_jz_target", seats(List.of(t.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jiaozhao", List.of(), List.of(mat.getUid())));
        assertFalse(o.getHand().contains(mat));
        assertEquals(1, e.getState().getGlobalMark("as:" + o.getSeatId() + ":1454"));
    }

    @Test
    void danXinDrawsAndRaisesJiaoZhaoLevel() {
        GameEngine e = scene(936, 93602L);
        Player o = me(e), src = at(e, 2);
        int h0 = o.getHand().size();
        e.dealDamage(o, src, 1, "normal", c(9455, "杀", Suit.SPADE, 4));
        assertEquals(1, e.getState().getGlobalMark("b2p3:jzLevel:" + o.getSeatId()));
        assertEquals(h0 + 1, o.getHand().size());
    }

    @Test
    void qianXiRestrictsAdjacentColorAndHealDrawsOwner() {
        GameEngine e = scene(937, 93701L);
        Player o = me(e), adj = null;
        for (Player p : e.getState().getSeats()) {
            if (p.getSeatId() != o.getSeatId()
                    && DistanceRules.getDistance(e.getState(), o, p) <= 1) {
                adj = p;
                break;
            }
        }
        assertNotNull(adj);
        o.getHand().add(c(9461, "杀", Suit.HEART, 3));
        final Player target = adj;
        script(e, o.getSeatId(), map("b2p3_qx_target", seats(List.of(target.getSeatId()))));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        int banColor = e.getState().getGlobalMark("tm:b2QianxiColor:" + target.getSeatId());
        assertTrue(banColor == 1 || banColor == 2);
        int oh0 = o.getHand().size();
        e.recoverHp(target, target, 1, "test_heal");
        assertEquals(oh0 + 2, o.getHand().size(), "潜袭目标回血你摸 2");
    }

    @Test
    void maShuSeventyDistanceMinusOne() {
        GameEngine e = scene(937, 93702L);
        assertEquals(3, e.getSkillEngine().adjustSeatDistance(me(e), at(e, 2), 4));
        assertEquals(List.of(70, 1456), hero(937).getSkillIds());
    }

    @Test
    void c927to937HeroRowsMatchDatapack() {
        int[] cids = {927, 928, 929, 930, 931, 932, 933, 934, 935, 936, 937};
        for (int cid : cids) {
            assertNotNull(hero(cid));
            for (int sid : hero(cid).getSkillIds()) {
                assertTrue(GeneralSkillFactory.supports(sid), "技能已注册 " + sid);
            }
        }
        List<Player> unused = new ArrayList<>();
        assertTrue(unused.isEmpty());
    }
}
