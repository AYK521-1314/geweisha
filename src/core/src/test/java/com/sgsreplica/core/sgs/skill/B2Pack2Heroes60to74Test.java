package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.sgsreplica.core.sgs.skill.B2P02TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2 第 2 包 cid 60~74（界刘备~界孙尚香）逐将单测。 */
class B2Pack2Heroes60to74Test {
    private static void emitPhase(GameEngine e, Phase ph, Player actor, TriggerTiming timing) {
        e.getSkillEngine().emit(timing, new SkillContext(e, timing).setActor(actor).setTarget(actor).setPhase(ph));
    }

    // ---------- 60 界刘备 ----------
    @Test
    void renDeTwoCardsGivenCanUseVirtualBasicAndPerTargetOnce() {
        GameEngine e = scene(60, 6001L);
        Player o = p(e, 1), t = p(e, 2);
        o.getHand().addAll(List.of(c(101, "杀", Suit.HEART, 5), c(102, "闪", Suit.DIAMOND, 6),
                c(103, "桃", Suit.HEART, 7)));
        script(e, 1, map("sn_opt:b2p2_rende_basic", new RequestDecision(List.of(), List.of(), "sha")));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_rende", List.of(2), List.of(101, 102)));
        assertEquals(2, t.getHand().size(), "给出两张牌到目标手牌");
        assertEquals(1, e.getState().getGlobalMark("tm:b2RdTo:1:2"));
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_rende", List.of(2), List.of(103)),
                "每人限一次：本回合不能再次给同一角色");
    }

    @Test
    void renDeRejectsEquipOnlyAndCanGiveDifferentTargetsInSequence() {
        GameEngine e = scene(60, 6002L);
        Player o = p(e, 1);
        Card weapon = eq(110, "连弩", Suit.DIAMOND, 1, EquipSlot.WEAPON);
        o.equip(weapon, EquipSlot.WEAPON, 1);
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_rende", List.of(2), List.of(110)),
                "FAQ：仁德只能给出自己手牌区内的牌");
        o.getHand().add(c(101, "杀", Suit.HEART, 5));
        o.getHand().add(c(102, "桃", Suit.HEART, 6));
        script(e, 1, map("b2_rende_virt_ask", RequestDecision.pass()));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_rende", List.of(2), List.of(101)));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_rende", List.of(3), List.of(102)),
                "分两次给不同目标合法");
        assertEquals(2, e.getState().getGlobalMark("tm:b2RdCnt:1"));
    }

    @Test
    void pack60AttributesAndJiJiangReuseRegistered() {
        assertEquals(4, hero(60).getHpLimit());
        assertEquals(2, hero(60).getCountry());
        assertEquals(List.of(699, 32), hero(60).getSkillIds());
        assertTrue(GeneralSkillFactory.supports(32));
    }

    // ---------- 61 界关羽 ----------
    @Test
    void wuShengConvertsRedToNormalShaAndDiamondUnlimitedDistance() {
        GameEngine e = scene(61, 6101L);
        Player o = p(e, 1);
        Card red = c(101, "杀", Suit.HEART, 8).withNature("fire");
        Card diamond = c(102, "杀", Suit.DIAMOND, 9);
        o.getHand().addAll(List.of(red, diamond));
        List<ConversionRule> rules = e.getSkillEngine().queryConversionRules(o, Card.SPELL_SHA, "play");
        ConversionRule ws = rules.stream().filter(r -> r.getSkillId() == 685).findFirst().orElseThrow();
        assertEquals("normal", ws.getNature(), "FAQ：红色火杀当武圣后无火属性");
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(101), List.of(2)));
        Card dSha = c(103, "杀", Suit.DIAMOND, 7);
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(o, dSha), "方片杀无距离限制");
    }

    @Test
    void yiJueBlackDisablesNonLockedAndHandAndBoostsHeartSha() {
        GameEngine e = scene(61, 6102L);
        Player o = p(e, 1), t = p(e, 2);
        Card cost = c(101, "杀", Suit.CLUB, 3);
        Card heartSha = c(102, "杀", Suit.HEART, 5);
        o.getHand().addAll(List.of(cost, heartSha));
        Card tBlack = c(201, "闪", Suit.SPADE, 9);
        t.getHand().add(tBlack);
        e.getSkillEngine().grantGeneralSkill(2, 53);
        e.getSkillEngine().grantGeneralSkill(2, 70);
        script(e, 2, map("b2_yijue_show", RequestDecision.ofCard(201)));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_yijue", List.of(2), List.of(101)));
        assertTrue(e.getSkillEngine().isHandUseBanned(2), "黑色展示后本回合不能使用或打出手牌");
        boolean vetoNonLocked = e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> b.getOwnerSeatId() == 2 && b.getSkill().skillId() == 53)
                .anyMatch(b -> e.getSkillEngine().isSkillVetoed(b));
        boolean vetoLocked = e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> b.getOwnerSeatId() == 2 && b.getSkill().skillId() == 70)
                .anyMatch(b -> e.getSkillEngine().isSkillVetoed(b));
        assertTrue(vetoNonLocked && !vetoLocked, "非锁定技失效而锁定技马术不受影响");
        int hpBefore = t.getHp();
        e.dealDamage(t, o, 1, "normal", heartSha);
        assertEquals(2, hpBefore - t.getHp(), "对展示黑色目标使用红桃杀伤害+1");
    }

    @Test
    void yiJueRedMustGainAndCanHealTarget() {
        GameEngine e = scene(61, 6103L);
        Player o = p(e, 1), t = p(e, 2);
        o.getHand().add(c(101, "杀", Suit.CLUB, 3));
        Card redShow = c(201, "桃", Suit.HEART, 2);
        t.getHand().add(redShow);
        t.setHp(t.getMaxHp() - 2);
        int hpBefore = t.getHp();
        script(e, 2, map("b2_yijue_show", RequestDecision.ofCard(201)));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_yijue", List.of(2), List.of(101)));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 201), "红色展示牌必须归你获得（FAQ）");
        assertEquals(hpBefore + 1, t.getHp(), "目标回复 1 点体力");
        assertFalse(e.getSkillEngine().isHandUseBanned(2));
    }

    // ---------- 62 界张飞 ----------
    @Test
    void paoXiaoJieUnlimitedAndDodgedBoostsNextShaDamage() {
        GameEngine e = scene(62, 6201L);
        Player o = p(e, 1), t = p(e, 2);
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(o, c(900, "杀", Suit.CLUB, 5), 1));
        Card sha = c(101, "杀", Suit.CLUB, 7);
        e.getSkillEngine().emit(TriggerTiming.CARD_DODGED, new SkillContext(e, TriggerTiming.CARD_DODGED)
                .setActor(o).setTarget(t).setCard(sha));
        assertEquals(1, o.getTurnFlags().getShaDamageBonus());
        e.dealDamage(t, o, 1 + o.getTurnFlags().consumeShaDamageBonus(), "normal", sha);
        assertEquals(2, t.getHp(), "基础 1 + 加成 1 实际扣 2 血（4→2）");
    }

    @Test
    void paoXiaoDodgedBonusConsumedByPlayCardOnce() {
        GameEngine e = scene(62, 6202L);
        Player o = p(e, 1), t = p(e, 2);
        Card sha = c(101, "杀", Suit.HEART, 7);
        o.getHand().add(sha);
        o.getTurnFlags().setShaDamageBonus(1);
        e.playCard(sha.getUid(), List.of(2));
        assertEquals(2, t.getHp(), "下次杀伤害+1 后 4→2");
        assertEquals(0, o.getTurnFlags().getShaDamageBonus(), "加成用后清零");
    }

    @Test
    void tiShenLimitedPrepareHealsAllDrawsRecoveredOnce() {
        GameEngine e = scene(62, 6203L);
        Player o = p(e, 1);
        o.setHp(1);
        o.getHand().clear();
        emitPhase(e, Phase.PREPARE, o, TriggerTiming.PHASE_START);
        assertEquals(4, o.getHp(), "回复至满体力 4");
        assertEquals(3, o.getHand().size(), "摸 X=回复的 3 点体力等量牌");
        o.setHp(1);
        emitPhase(e, Phase.PREPARE, o, TriggerTiming.PHASE_START);
        assertEquals(1, o.getHp(), "限定技第二次不发动");
    }

    // ---------- 63 界诸葛亮 ----------
    @Test
    void guanXingJieFiveCardsAndBottomChoiceReorder() {
        GameEngine e = scene(63, 6301L);
        Player o = p(e, 1);
        List<Card> orig = e.peekDrawPileTop(5);
        List<Integer> allUids = orig.stream().map(Card::getUid).toList();
        script(e, 1, map("b2_guanxing_bottom", RequestDecision.ofCards(List.of(allUids.get(0)), List.of())));
        emitPhase(e, Phase.PREPARE, o, TriggerTiming.PHASE_START);
        assertEquals(orig.get(1).getUid(), e.peekDrawPileTop(1).get(0).getUid(),
                "第一张放底后第二张成为新顶");
        assertEquals(0, e.getState().getGlobalMark("tm:b2GxEnd:1"));
    }

    @Test
    void guanXingJieAllBottomGrantsEndPhaseReObservation() {
        GameEngine e = scene(63, 6302L);
        Player o = p(e, 1);
        // 用自定义 controller 把全部 viewed 放底
        e.setController(1, (st, req) -> {
            if ("b2_guanxing_bottom".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCards(req.getCandidates().stream().map(Card::getUid).toList(), List.of());
            }
            return defaultDecision(req);
        });
        emitPhase(e, Phase.PREPARE, o, TriggerTiming.PHASE_START);
        assertEquals(1, e.getState().getGlobalMark("tm:b2GxEnd:1"), "全部放底获得结束阶段再观星标记");
        e.setController(1, (st, req) -> defaultDecision(req));
        e.setController(1, (st, req) -> {
            if ("b2_guanxing_bottom".equals(req.getContext().get("purpose"))) {
                return RequestDecision.pass();
            }
            return defaultDecision(req);
        });
        emitPhase(e, Phase.END, o, TriggerTiming.PHASE_START);
        assertEquals(0, e.getState().getGlobalMark("tm:b2GxEnd:1"), "第二次未全放底清除二次标记");
    }

    @Test
    void kongChengReusedBlocksShaAndDuelOnlyWhenHandEmpty() {
        GameEngine e = scene(63, 6303L);
        Player o = p(e, 1), s = p(e, 2);
        assertTrue(e.isTargetProhibited(s, o, c(901, "杀", Suit.HEART, 5)));
        assertTrue(e.isTargetProhibited(s, o, c(902, "决斗", Suit.SPADE, 1)));
        o.getHand().add(c(101, "闪", Suit.DIAMOND, 2));
        assertFalse(e.isTargetProhibited(s, o, c(901, "杀", Suit.HEART, 5)));
    }

    // ---------- 64 界赵云 ----------
    @Test
    void longDanReuseConvertsShanToShaInPlay() {
        GameEngine e = scene(64, 6401L);
        Player o = p(e, 1);
        Card shan = c(101, "闪", Suit.HEART, 8);
        o.getHand().add(shan);
        assertTrue(e.queryConvertibleMaterials(o, Card.SPELL_SHA, "play").stream()
                .anyMatch(c -> c.getUid() == 101));
    }

    @Test
    void yaJiaoOutsideTurnUseAndPlayDifferentCategoryDiscards() {
        GameEngine e = scene(64, 6402L);
        e.getState().setCurrentPlayerIndex(1);
        Player o = p(e, 1), to = p(e, 2);
        Card played = c(101, "闪", Suit.DIAMOND, 8);
        Card remain = c(102, "杀", Suit.CLUB, 4);
        o.getHand().addAll(List.of(played, remain));
        Card topTrick = c(301, "无中生有", Suit.HEART, 6);
        o.getHand().remove(played);
        putTop(e, topTrick);
        script(e, 1, map("b2_yajiao_target", new RequestDecision(List.of(), List.of(2), "2")));
        e.getSkillEngine().emit(TriggerTiming.B2_CARD_USE_OR_PLAY,
                new SkillContext(e, TriggerTiming.B2_CARD_USE_OR_PLAY).setActor(o).setTarget(o)
                        .setCard(played).setPurpose("respond_shan"));
        assertTrue(to.getHand().stream().anyMatch(c -> c.getUid() == 301), "亮出的牌交给指定角色");
        assertFalse(o.getHand().stream().anyMatch(c -> c.getUid() == 102 || c.getUid() == 101),
                "类别不同自己弃置剩余牌");
    }

    @Test
    void yaJiaoSameCategoryNoDiscardAndOwnTurnNotTrigger() {
        GameEngine e = scene(64, 6403L);
        e.getState().setCurrentPlayerIndex(1);
        Player o = p(e, 1);
        Card used = c(101, "杀", Suit.HEART, 7);
        o.getHand().addAll(List.of(used, c(102, "桃", Suit.HEART, 6)));
        putTop(e, c(301, "杀", Suit.CLUB, 9));
        script(e, 1, map("b2_yajiao_target", new RequestDecision(List.of(), List.of(3), "3")));
        e.getSkillEngine().emit(TriggerTiming.B2_CARD_USE_OR_PLAY,
                new SkillContext(e, TriggerTiming.B2_CARD_USE_OR_PLAY).setActor(o).setTarget(o)
                        .setCard(used).setPurpose("respond_sha"));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 102), "同类别不弃自己的牌");
        e.getState().setCurrentPlayerIndex(0);
        o.getHand().add(c(103, "杀", Suit.HEART, 3));
        e.getSkillEngine().emit(TriggerTiming.B2_CARD_USE_OR_PLAY,
                new SkillContext(e, TriggerTiming.B2_CARD_USE_OR_PLAY).setActor(o).setTarget(o)
                        .setCard(used).setPurpose("respond_sha"));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 103), "自己回合内不触发涯角");
    }

    // ---------- 65 界马超 ----------
    @Test
    void maShuReusedReducesSeatDistance() {
        GameEngine e = scene(65, 6501L);
        Player o = p(e, 1), t = p(e, 4);
        int adj = e.getSkillEngine().adjustSeatDistance(o, t, 4);
        assertEquals(3, adj, "马术锁定距离-1");
    }

    @Test
    void tieJiJieTargetNoMatchingDiscardForbidsShan() {
        GameEngine e = scene(65, 6502L);
        Player o = p(e, 1), t = p(e, 2);
        Card sha = c(101, "杀", Suit.CLUB, 7);
        putTop(e, c(500, "闪", Suit.HEART, 3));
        t.getHand().add(c(201, "杀", Suit.SPADE, 4));
        script(e, 2, map("b2_tieji_discard", RequestDecision.pass()));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t).setCard(sha).setTargetSeatIds(List.of(2)));
        assertEquals(1, e.getState().getGlobalMark("tm:b2NlVeto:2"));
        SkillContext ready = new SkillContext(e, TriggerTiming.CARD_RESPONSE_READY)
                .setActor(o).setTarget(t).setCard(sha);
        e.getSkillEngine().emit(TriggerTiming.CARD_RESPONSE_READY, ready);
        assertTrue(ready.getBoolean("forbidShan"), "未弃同花色牌则不能使用闪");
    }

    @Test
    void tieJiJieDiscardingMatchingSuitAllowsShanAndNonLockedTag() {
        GameEngine e = scene(65, 6503L);
        Player o = p(e, 1), t = p(e, 2);
        Card sha = c(101, "杀", Suit.CLUB, 7);
        putTop(e, c(500, "闪", Suit.HEART, 3));
        Card match = c(201, "杀", Suit.HEART, 4);
        t.getHand().add(match);
        script(e, 2, map("b2_tieji_discard", RequestDecision.ofCard(201)));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t).setCard(sha).setTargetSeatIds(List.of(2)));
        SkillContext ready = new SkillContext(e, TriggerTiming.CARD_RESPONSE_READY)
                .setActor(o).setTarget(t).setCard(sha);
        e.getSkillEngine().emit(TriggerTiming.CARD_RESPONSE_READY, ready);
        assertFalse(ready.getBoolean("forbidShan"), "弃置同花色牌后可以用闪");
        assertFalse(GeneralSkillFactory.create(704).tags().contains(SkillTag.LOCKED));
    }

    // ---------- 66 界黄月英 ----------
    @Test
    void jiZhiJieNormalTrickDrawsAndOwnTurnBasicDiscardBoostsLimit() {
        GameEngine e = scene(66, 6601L);
        Player o = p(e, 1);
        putTop(e, c(501, "桃", Suit.HEART, 3));
        int baseLimit = e.getHandLimit(o);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(c(601, "无中生有", Suit.HEART, 7)));
        assertEquals(baseLimit + 1, e.getHandLimit(o), "摸基本牌且在回合内弃之令本回合手牌上限+1");
        assertFalse(o.getHand().stream().anyMatch(c -> c.getUid() == 501), "该基本牌已被弃置");
    }

    @Test
    void jiZhiJieDelayedTrickDoesNotTriggerAndOutsideTurnNoLimitBonus() {
        GameEngine e = scene(66, 6602L);
        Player o = p(e, 1);
        putTop(e, c(501, "杀", Suit.HEART, 3));
        int baseLimit = e.getHandLimit(o);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(c(601, "乐不思蜀", Suit.HEART, 7)));
        assertEquals(baseLimit, e.getHandLimit(o), "乐不思蜀等延时锦囊不触发集智（FAQ）");
        e.getState().setCurrentPlayerIndex(1);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(c(602, "无中生有", Suit.HEART, 7)));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 501), "回合外锦囊仍摸牌并保留该牌");
        assertEquals(baseLimit, e.getHandLimit(o));
    }

    @Test
    void qiCaiJieTrickNoDistanceAndProtectsArmorAndTreasureFromOthers() {
        GameEngine e = scene(66, 6603L);
        Player o = p(e, 1), other = p(e, 2);
        assertTrue(e.getSkillEngine().isTrickDistanceUnlimited(o, c(601, "顺手牵羊", Suit.HEART, 3)));
        Card armor = eq(110, "八卦阵", Suit.SPADE, 2, EquipSlot.ARMOR);
        Card treasure = eq(111, "宝物", Suit.DIAMOND, 2, EquipSlot.TREASURE);
        Card weapon = eq(112, "刀", Suit.CLUB, 2, EquipSlot.WEAPON);
        o.equip(armor, EquipSlot.ARMOR, 0);
        o.equip(treasure, EquipSlot.TREASURE, 0);
        o.equip(weapon, EquipSlot.WEAPON, 2);
        e.getSkillEngine().syncEquipmentSkills();
        assertFalse(e.discardPlayerCardBy(other, o, armor, "guohe"), "他人不能弃其装备区防具");
        assertFalse(e.discardPlayerCardBy(other, o, treasure, "guohe"), "他人不能弃其装备区宝物");
        assertTrue(e.discardPlayerCardBy(o, o, armor, "self_cost"), "自己弃置防具不受限");
        assertTrue(e.discardPlayerCardBy(other, o, weapon, "guohe"), "武器不在 688 防弃保护内");
    }

    // ---------- 67 界孙权 ----------
    @Test
    void zhiHengJieAllHandDiscardedDrawsExtraOneEquipOnlyDoesNot() {
        GameEngine e = scene(67, 6701L);
        Player o = p(e, 1);
        o.getHand().addAll(List.of(c(101, "杀", Suit.HEART, 3), c(102, "闪", Suit.DIAMOND, 4),
                c(103, "桃", Suit.HEART, 5)));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_zhiheng", List.of(), List.of(101, 102, 103)));
        assertEquals(4, o.getHand().size(), "弃 3 摸 3 并因弃光手牌额外摸 1");

        GameEngine e2 = scene(67, 6702L);
        Player o2 = p(e2, 1);
        o2.getHand().clear();
        Card w = eq(110, "刀", Suit.CLUB, 5, EquipSlot.WEAPON);
        o2.equip(w, EquipSlot.WEAPON, 2);
        e2.getSkillEngine().syncEquipmentSkills();
        assertTrue(e2.triggerActiveSkill(1, "sn_b2p2_zhiheng", List.of(), List.of(110)));
        assertEquals(1, o2.getHand().size(), "原本无手牌仅弃装备不多摸（FAQ）");
    }

    @Test
    void zhiHengDualWrapperRoutesJiLueAndStandaloneSeparately() {
        GameEngine e = scene(67, 6703L);
        Player o = p(e, 1);
        o.getActiveGeneralSkillIds().add(ShenSkillSupport.JI_LUE);
        e.getSkillEngine().grantGeneralSkill(1, 689);
        o.addMark(ShenSkillSupport.MARK_REN, 1);
        o.getHand().add(c(101, "杀", Suit.HEART, 3));
        e.triggerActiveSkill(1, "sn_jlzhiheng", List.of(), List.of());
        assertEquals(0, o.getMark(ShenSkillSupport.MARK_REN), "极略制衡仍扣 1 枚忍标记（旧路径无损）");

        GameEngine e2 = scene(67, 6704L);
        e2.getState().getSeatById(1).getHand().add(c(101, "杀", Suit.HEART, 3));
        assertFalse(e2.triggerActiveSkill(1, "sn_jlzhiheng", List.of(), List.of()),
                "非极略角色不能用极略动作键");
    }

    @Test
    void jiuYuanJieRedirectsWuTaoToWoundedLordWhenRescuerHigherHp() {
        GameEngine e = scene(67, 6705L);
        Player lord = p(e, 1), wu = p(e, 2);
        lord.setIdentity(Identity.LORD);
        lord.setHp(2);
        wu.setGenderCountryOverride(wu.getGender(), 3);
        wu.setHp(5);
        script(e, 2, map("b2_jiuyuan_redirect", RequestDecision.ofCard(201)));
        // confirm 用 anchor 为空时 candidates 非空处理
        wu.getHand().add(c(201, "杀", Suit.HEART, 5));
        int beforeLordHp = lord.getHp();
        int beforeWuHp = wu.getHp();
        e.recoverHp(wu, wu, 1, "tao_self");
        assertEquals(beforeWuHp, wu.getHp(), "原对自己用桃被改为令你回血（自己不再回）");
        assertEquals(beforeLordHp + 1, lord.getHp(), "孙权回复 1 点体力");
        assertEquals(2, wu.getHand().size(), "救援后吴角色摸 1 张牌");
    }

    // ---------- 68 界甘宁 ----------
    @Test
    void qiXiReuseSupportsBlackGuoheConversion() {
        GameEngine e = scene(68, 6801L);
        Player o = p(e, 1);
        o.getHand().add(c(101, "杀", Suit.SPADE, 7));
        assertFalse(e.queryConvertibleMaterials(o, Card.SPELL_GUOHE, "play").isEmpty());
    }

    @Test
    void fenWeiMultiTargetMakesChosenTargetsIneffectiveAndLimitedOnce() {
        GameEngine e = scene(68, 6802L);
        Player o = p(e, 1);
        Card aoe = c(9001, "南蛮入侵", Suit.CLUB, 7);
        script(e, 1, map("b2_fenwei_seats", new RequestDecision(List.of(), List.of(2, 3), "ok")));
        List<Integer> ts = List.of(1, 2, 3);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(p(e, 4)).setTarget(o).setCard(aoe).setTargetSeatIds(ts));
        SkillContext s2 = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(p(e, 4)).setTarget(p(e, 2)).setCard(aoe).setTargetSeatIds(ts);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, s2);
        assertTrue(s2.getBoolean("targetIneffective"));
        SkillContext s1 = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(p(e, 4)).setTarget(o).setCard(aoe).setTargetSeatIds(ts);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, s1);
        assertFalse(s1.getBoolean("targetIneffective"));
        assertEquals(1, e.getState().getGlobalMark("lim:708:1"));
        Card aoe2 = c(9002, "万箭齐发", Suit.HEART, 1);
        SkillContext again = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(p(e, 4)).setTarget(o).setCard(aoe2).setTargetSeatIds(ts);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, again);
        assertFalse(again.getBoolean("targetIneffective"), "限定技整局限一次");
    }

    @Test
    void fenWeiSingleTargetDoesNotConsumeLimited() {
        GameEngine e = scene(68, 6803L);
        Player o = p(e, 1);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(p(e, 4)).setTarget(o).setCard(c(9005, "决斗", Suit.CLUB, 1)).setTargetSeatIds(List.of(1)));
        assertEquals(0, e.getState().getGlobalMark("lim:708:1"));
    }

    // ---------- 69 界吕蒙 ----------
    @Test
    void keJiReuseSkipsDiscardOnlyWhenNoShaUsedOrPlayed() {
        GameEngine e = scene(69, 6901L);
        Player o = p(e, 1);
        SkillContext c1 = new SkillContext(e, TriggerTiming.PHASE_DISCARD_SKIP).setActor(o)
            .setTarget(o).setPhase(Phase.DISCARD);
        e.getSkillEngine().emit(TriggerTiming.PHASE_DISCARD_SKIP, c1);
        assertTrue(c1.getBoolean("skipPhase"));
        o.getTurnFlags().setShaUsedOrPlayed(true);
        SkillContext c2 = new SkillContext(e, TriggerTiming.PHASE_DISCARD_SKIP).setActor(o)
            .setTarget(o).setPhase(Phase.DISCARD);
        e.getSkillEngine().emit(TriggerTiming.PHASE_DISCARD_SKIP, c2);
        assertFalse(c2.getBoolean("skipPhase"), "决斗/杀等用过杀后不能克己");
    }

    @Test
    void qinXueAwakensReducesMaxHpAndGrantsGongXinOnce() {
        GameEngine e = scene(69, 6902L);
        Player o = p(e, 1);
        for (int i = 0; i < 5; i++) {
            o.getHand().add(c(100 + i, "杀", Suit.HEART, 3));
        }
        o.setHp(2);
        int maxBefore = o.getMaxHp();
        emitPhase(e, Phase.PREPARE, o, TriggerTiming.PHASE_START);
        assertEquals(maxBefore - 1, o.getMaxHp(), "勤学减 1 体力上限");
        assertTrue(o.getActiveGeneralSkillIds().contains(304), "获得攻心(304)");
        emitPhase(e, Phase.PREPARE, o, TriggerTiming.PHASE_START);
        assertEquals(maxBefore - 1, o.getMaxHp(), "觉醒技只触发一次");
    }

    @Test
    void qinXueThresholdNeedsThreeDiffInFivePlayerGame() {
        GameEngine e = scene(69, 6903L);
        Player o = p(e, 1);
        for (int i = 0; i < 4; i++) {
            o.getHand().add(c(100 + i, "杀", Suit.HEART, 3));
        }
        o.setHp(2);
        int maxBefore = o.getMaxHp();
        emitPhase(e, Phase.PREPARE, o, TriggerTiming.PHASE_START);
        assertEquals(maxBefore, o.getMaxHp(), "手牌-体力=2 < 3 时不觉醒（5 人局阈值 3）");
    }

    // ---------- 70 界黄盖 ----------
    @Test
    void kuRouJieDiscardsThenLosesHpTriggersZhaXiangDrawThree() {
        GameEngine e = scene(70, 7001L);
        Player o = p(e, 1);
        o.getHand().add(c(101, "杀", Suit.HEART, 3));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_kurou", List.of(), List.of(101)));
        assertEquals(3, o.getHp(), "失去 1 点体力而非伤害");
        assertEquals(3, o.getHand().size(), "苦肉弃 1 后失体触发诈降摸 3");
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_kurou", List.of(), List.of()), "苦肉限一次");
    }

    @Test
    void zhaXiangRedShaUnlimitedAndForbidShanOnlyInPlayPhase() {
        GameEngine e = scene(70, 7002L);
        Player o = p(e, 1);
        e.loseHp(o, 1, "test_hp_lose");
        Card redSha = c(102, "杀", Suit.HEART, 5);
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(o, redSha));
        SkillContext ready = new SkillContext(e, TriggerTiming.CARD_RESPONSE_READY)
                .setActor(o).setTarget(p(e, 2)).setCard(redSha);
        e.getSkillEngine().emit(TriggerTiming.CARD_RESPONSE_READY, ready);
        assertTrue(ready.getBoolean("forbidShan"), "红色杀不能被闪响应");
        assertTrue(e.getSkillEngine().queryShaLimit(o, redSha, 1) > 1, "次数+1");
    }

    @Test
    void kuRouCanDiscardEquippedCard() {
        GameEngine e = scene(70, 7003L);
        Player o = p(e, 1);
        Card armor = eq(110, "藤甲", Suit.CLUB, 2, EquipSlot.ARMOR);
        o.equip(armor, EquipSlot.ARMOR, 0);
        e.getSkillEngine().syncEquipmentSkills();
        int hpBeforeKuRou = o.getHp();
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_kurou", List.of(), List.of(110)));
        assertTrue(o.getEquipment(EquipSlot.ARMOR).isEmpty(), "可弃装备区牌发动苦肉（FAQ）");
        assertEquals(hpBeforeKuRou - 1, o.getHp());
    }

    // ---------- 71 界周瑜 ----------
    @Test
    void yingZiLockedDrawsPlusOneAndHandLimitEqualsMaxHp() {
        GameEngine e = scene(71, 7101L);
        Player o = p(e, 1);
        e.getState().setPhase(Phase.DRAW);
        o.setHp(2);
        List<Card> drawn = e.drawCards(o, 2);
        assertEquals(3, drawn.size(), "摸牌阶段多摸 1");
        assertEquals(o.getMaxHp(), e.getHandLimit(o), "手牌上限等于体力上限");
    }

    @Test
    void fanJianJieOptionDiscardSuitRemovesHandAndEquipSameSuit() {
        GameEngine e = scene(71, 7102L);
        Player o = p(e, 1), t = p(e, 2);
        o.getHand().add(c(101, "杀", Suit.SPADE, 7));
        Card tSameHand = c(201, "闪", Suit.SPADE, 3);
        Card tKeep = c(202, "桃", Suit.HEART, 3);
        t.getHand().addAll(List.of(tSameHand, tKeep));
        Card tArmor = eq(203, "八卦阵", Suit.SPADE, 2, EquipSlot.ARMOR);
        t.equip(tArmor, EquipSlot.ARMOR, 0);
        e.getSkillEngine().syncEquipmentSkills();
        script(e, 2, map("sn_opt:b2p2_fanjian_opt", new RequestDecision(List.of(), List.of(), "discard_suit")));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_fanjian", List.of(2), List.of(101)));
        assertTrue(t.getHand().contains(tKeep), "非同花色保留");
        assertFalse(t.getHand().contains(tSameHand) || t.getHand().stream().anyMatch(c -> c.getUid() == 101),
                "手牌同花色全弃（含刚获得的展示牌）");
        assertTrue(t.getEquipment(EquipSlot.ARMOR).isEmpty(), "FAQ：装备区同花色八卦也要弃");
    }

    @Test
    void fanJianJieLoseHpOptionOnEmptyHandTargetAllowed() {
        GameEngine e = scene(71, 7103L);
        Player o = p(e, 1), t = p(e, 2);
        o.getHand().add(c(101, "杀", Suit.SPADE, 7));
        t.getHand().clear();
        script(e, 2, map("sn_opt:b2p2_fanjian_opt", new RequestDecision(List.of(), List.of(), "lose_hp")));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_fanjian", List.of(2), List.of(101)),
                "FAQ：可对没有手牌的角色反间");
        assertEquals(3, t.getHp(), "失去 1 点体力");
        assertTrue(t.getHand().stream().anyMatch(c -> c.getUid() == 101), "交给目标的牌留在其手牌");
    }

    // ---------- 72 界大乔 ----------
    @Test
    void guoSeJieDiamondAsLebuPlacesOriginalDiamondCardAndDraws() {
        GameEngine e = scene(72, 7201L);
        Player o = p(e, 1), t = p(e, 2);
        Card dia = c(101, "闪", Suit.DIAMOND, 5);
        o.getHand().add(dia);
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_guose", List.of(2), List.of(101)));
        assertEquals(1, t.getJudgeArea().size());
        Card inJudge = t.getJudgeArea().get(0);
        assertTrue(inJudge.isLebu());
        assertEquals(101, inJudge.getUid(), "放入的是原实体方块牌（顺手获得后仍是原牌）");
        assertEquals(1, o.getHand().size(), "国色后摸 1 张牌");
    }

    @Test
    void guoSeJieSecondOptionStripsFieldLebuAndDraws() {
        GameEngine e = scene(72, 7202L);
        Player o = p(e, 1), t3 = p(e, 3);
        o.getHand().add(c(101, "闪", Suit.DIAMOND, 5));
        Card lebu = c(301, "乐不思蜀", Suit.HEART, 6);
        t3.getJudgeArea().add(lebu);
        script(e, 1, map("sn_opt:b2p2_guose_mode", new RequestDecision(List.of(), List.of(), "strip_lebu")));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_guose", List.of(3), List.of(101)));
        assertTrue(t3.getJudgeArea().isEmpty(), "场上乐不思蜀被弃置");
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == 301));
        assertEquals(1, o.getHand().size(), "选项二后同样摸 1");
    }

    @Test
    void liuLiReuseRedirectsShaAwayFromDaqiao() {
        GameEngine e = scene(72, 7203L);
        Player daqiao = p(e, 1), atk = p(e, 4);
        daqiao.getHand().add(c(101, "杀", Suit.HEART, 5));
        SkillContext ctx = new SkillContext(e, TriggerTiming.TARGET_MODIFY)
                .setActor(atk).setTarget(daqiao).setCard(c(900, "杀", Suit.CLUB, 3))
                .setPurpose("target_redirect").setTargetSeatIds(List.of(1));
        e.getSkillEngine().emit(TriggerTiming.TARGET_MODIFY, ctx);
        assertTrue(ctx.getNumeric("retargetSeatId", -1) > 0 && ctx.getNumeric("retargetSeatId", -1) != 1);
    }

    // ---------- 73 界陆逊 ----------
    @Test
    void qianXunMovesAllHandOutsideReturnsAtTurnEndAndEnablesLianYing() {
        GameEngine e = scene(73, 7301L);
        Player o = p(e, 1);
        Card h1 = c(101, "杀", Suit.HEART, 3), h2 = c(102, "桃", Suit.HEART, 6);
        o.getHand().addAll(List.of(h1, h2));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(p(e, 2)).setTarget(o).setCard(c(900, "过河拆桥", Suit.CLUB, 5))
                .setTargetSeatIds(List.of(1)));
        assertEquals(2, o.getOutsideCardsForSkill(715).size(), "全部手牌移出游戏至武将牌上");
        emitPhase(e, Phase.END, o, TriggerTiming.TURN_END);
        assertTrue(o.getOutsideCardsForSkill(715).isEmpty(), "回合结束归还");
        assertTrue(o.getHand().size() >= 2, "归还的两张原手牌均回到手牌（另含可能连营摸牌）");
    }

    @Test
    void qianXunNotTriggeredWhenNotUniqueOrUsedBySelf() {
        GameEngine e = scene(73, 7302L);
        Player o = p(e, 1);
        o.getHand().add(c(101, "杀", Suit.HEART, 3));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(p(e, 2)).setTarget(o).setCard(c(900, "铁索连环", Suit.CLUB, 5))
                .setTargetSeatIds(List.of(1, 2)));
        assertTrue(o.getOutsideCardsForSkill(715).isEmpty(), "非唯一目标不移出");
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(o).setTarget(o).setCard(c(901, "无中生有", Suit.HEART, 7))
                .setTargetSeatIds(List.of(1)));
        assertTrue(o.getOutsideCardsForSkill(715).isEmpty(), "自己使用的锦囊不触发谦逊");
    }

    @Test
    void lianYingJieDrawsUpToXChosenSeatsOnlyWhenLastHandLost() {
        GameEngine e = scene(73, 7303L);
        Player o = p(e, 1), t2 = p(e, 2), t3 = p(e, 3);
        Card a = c(101, "杀", Suit.HEART, 3), b = c(102, "桃", Suit.HEART, 6);
        o.getHand().addAll(List.of(a, b));
        script(e, 1, map("b2_lianying_seats", new RequestDecision(List.of(), List.of(2, 3), "ok")));
        e.getSkillEngine().notifyCardLost(o, List.of(a), "partial", true);
        assertEquals(0, t2.getHand().size(), "未失去最后手牌不发动");
        o.getHand().clear();
        e.getSkillEngine().notifyCardLost(o, List.of(a, b), "last", true);
        assertEquals(1, t2.getHand().size(), "至多 X 名角色选择 2 名各摸 1");
        assertEquals(1, t3.getHand().size());
    }

    // ---------- 74 界孙尚香 ----------
    @Test
    void jieYinJieDiscardHandHigherDrawsLowerHealsAndTieNothing() {
        GameEngine e = scene(74, 7401L);
        Player o = p(e, 1), male = p(e, 2);
        male.setGenderCountryOverride(1, male.getCountry());
        o.setHp(1);
        o.setMaxHp(3);
        male.setHp(3);
        o.getHand().add(c(101, "杀", Suit.HEART, 3));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_jieyin", List.of(2), List.of(101)));
        assertEquals(2, o.getHp(), "体力较低者（孙尚香）回复 1");
        assertEquals(1, male.getHand().size(), "体力较高者（男性目标）摸 1");
        o.setHp(2);
        male.setHp(2);
        male.getHand().clear();
        o.getHand().add(c(102, "闪", Suit.HEART, 4));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_jieyin", List.of(2), List.of(102)) == false,
                "出牌阶段限 1 次第二次拒绝");
    }

    @Test
    void jieYinJieEqualHpDoesNothingAndMoveOwnEquipWorks() {
        GameEngine e = scene(74, 7402L);
        Player o = p(e, 1), male = p(e, 2);
        male.setGenderCountryOverride(1, male.getCountry());
        o.setHp(2);
        male.setHp(2);
        Card w = eq(110, "刀", Suit.CLUB, 5, EquipSlot.WEAPON);
        o.equip(w, EquipSlot.WEAPON, 2);
        e.getSkillEngine().syncEquipmentSkills();
        script(e, 1, map("sn_opt:b2p2_jieyin_cost", new RequestDecision(List.of(), List.of(), "give_equip")));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_jieyin", List.of(2), List.of()));
        assertTrue(o.getEquipment(EquipSlot.WEAPON).isEmpty(), "自己武器区牌移给目标");
        assertTrue(male.getEquipment(EquipSlot.WEAPON).isPresent(), "目标空装备栏获得武器");
        assertEquals(2, o.getHp(), "体力相等回血/摸牌无额外增益（仅枭姬可摸牌）");
        assertEquals(2, male.getHp());
    }

    @Test
    void xiaoJiReuseDrawsTwoWhenEquipmentLost() {
        GameEngine e = scene(74, 7403L);
        Player o = p(e, 1);
        Card armor = eq(110, "防具", Suit.CLUB, 2, EquipSlot.ARMOR);
        o.equip(armor, EquipSlot.ARMOR, 0);
        e.getSkillEngine().syncEquipmentSkills();
        int h = o.getHand().size();
        e.removeEquipment(o, EquipSlot.ARMOR, "test", EquipDest.DISCARD, null);
        assertEquals(h + 2, o.getHand().size(), "枭姬失去装备摸 2");
    }
}
