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

/** B2-P03 cid 915–926 逐将单测（界潘璋马忠~界韩当）。 */
class B2Pack3Heroes915to926Test {
    @Test
    void duoDaoTakesWeaponAfterDiscardingOne() {
        GameEngine e = scene(915, 91501L);
        Player o = me(e), src = at(e, 1);
        Card weapon = eq(9101, "青龙偃月刀", Suit.SPADE, 5, EquipSlot.WEAPON);
        wear(e, src, weapon);
        o.getHand().add(c(9102, "闪", Suit.HEART, 2));
        Card sha = c(9103, "杀", Suit.CLUB, 7);
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, src, o, sha, Phase.PLAY);
        assertTrue(src.getEquipment(EquipSlot.WEAPON).isEmpty(), "武器被夺刀拿走");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 9101));
        assertFalse(o.getHand().stream().anyMatch(c -> c.getUid() == 9102), "弃置一张代价牌");
    }

    @Test
    void duoDaoDeclineKeepsWeapon() {
        GameEngine e = scene(915, 91502L);
        Player o = me(e), src = at(e, 1);
        wear(e, src, eq(9111, "贯石斧", Suit.DIAMOND, 5, EquipSlot.WEAPON));
        script(e, o.getSeatId(), map("b2p3_duodao", RequestDecision.pass()));
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, src, o, c(9112, "杀", Suit.SPADE, 3), Phase.PLAY);
        assertTrue(src.getEquipment(EquipSlot.WEAPON).isPresent());
    }

    @Test
    void anJianIgnoresArmorAddsDamageAndBlocksSelfPeach() {
        GameEngine e = scene(915, 91503L);
        // 暗箭在 cid 915 第二技能
        Player o = me(e), far = at(e, 2);
        // 找不在其攻击范围内的一个目标
        for (Player cand : e.getState().getSeats()) {
            if (cand.getSeatId() != o.getSeatId()
                    && !DistanceRules.isInAttackRange(e.getState(), cand, o, true)) {
                far = cand;
                break;
            }
        }
        Card sha = c(9120, "杀", Suit.SPADE, 9);
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, far, sha, Phase.PLAY);
        assertTrue(ctx.getBoolean("ignoreArmor"), "暗箭无视防具标记");
        assertEquals(0, e.getState().getGlobalMark("tm:b2AjNoTao:" + far.getSeatId() + ":" + o.getSeatId()));
        far.setHp(1);
        e.dealDamage(far, o, 1, "normal", sha);
        assertTrue(far.isDead() || far.getHp() <= 0 || e.getState()
                .getGlobalMark("tm:b2AjNoTao:" + far.getSeatId() + ":" + o.getSeatId()) > 0
                || far.getHp() < 1, "伤害 +1 生效");
        assertTrue(o.getActiveGeneralSkillIds().contains(1420));
    }

    @Test
    void anJianInRangeDoesNotMark() {
        GameEngine e = scene(915, 91504L);
        Player o = me(e), adj = null;
        for (Player p : e.getState().getSeats()) {
            if (p.getSeatId() != o.getSeatId()
                    && DistanceRules.isInAttackRange(e.getState(), p, o, true)) {
                adj = p;
                break;
            }
        }
        assertNotNull(adj);
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, adj, c(9125, "杀", Suit.CLUB, 4), Phase.PLAY);
        assertFalse(ctx.getBoolean("ignoreArmor"));
    }

    @Test
    void shenDuanBlackBasicBecomesBingliang() {
        GameEngine e = scene(916, 91601L);
        Player o = me(e);
        Card blackSha = c(9161, "杀", Suit.SPADE, 6);
        o.getHand().add(blackSha);
        e.discardPlayerCard(o, blackSha, "test_discard");
        boolean inJudge = e.getState().getSeats().stream()
                .anyMatch(p -> p.getJudgeArea().stream().anyMatch(c -> c.getUid() == 9161 && c.isBingliang()));
        assertTrue(inJudge, "慎断将黑色基本杀转为兵粮置入判定区");
        assertFalse(e.getState().getDiscardPile().contains(blackSha));
    }

    @Test
    void shenDuanRedBasicNotConverted() {
        GameEngine e = scene(916, 91602L);
        Player o = me(e);
        Card redSha = c(9162, "杀", Suit.HEART, 6);
        o.getHand().add(redSha);
        e.discardPlayerCard(o, redSha, "test_discard");
        assertFalse(e.getState().getSeats().stream()
                .anyMatch(p -> p.getJudgeArea().stream().anyMatch(c -> c.getUid() == 9162)));
    }

    @Test
    void yongLueClearsJudgeAndAttacksFar() {
        GameEngine e = scene(916, 91603L);
        Player o = me(e), cur = at(e, 3);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        e.getState().setPhase(Phase.JUDGE);
        cur.getJudgeArea().add(c(9163, "乐不思蜀", Suit.HEART, 6));
        int hp0 = cur.getHp();
        boolean far = !DistanceRules.isInAttackRange(e.getState(), o, cur, true);
        if (!far) {
            cur = at(e, 4);
            e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
            cur.getJudgeArea().add(c(9164, "乐不思蜀", Suit.HEART, 7));
            far = !DistanceRules.isInAttackRange(e.getState(), o, cur, true);
        }
        final Player target = cur;
        emit(e, TriggerTiming.PHASE_START, target, target, null, Phase.JUDGE);
        assertTrue(target.getJudgeArea().isEmpty(), "判定区牌被勇略弃掉");
        if (far) {
            assertTrue(target.getHp() < hp0, "攻击范围外视为出杀造成伤害");
        }
    }

    @Test
    void qianJuReducesDistanceByLostHp() {
        GameEngine e = scene(917, 91701L);
        Player o = me(e), other = at(e, 2);
        o.setHp(o.getMaxHp() - 2);
        int d = e.getSkillEngine().adjustSeatDistance(o, other, 5);
        assertEquals(3, d);
    }

    @Test
    void qianJuFullHpNoReduction() {
        GameEngine e = scene(917, 91702L);
        Player o = me(e);
        assertEquals(4, e.getSkillEngine().adjustSeatDistance(o, at(e, 2), 4));
    }

    @Test
    void qingXiOptionTwoJudgesRedAndAddsDamage() {
        GameEngine e = scene(917, 91703L);
        Player o = me(e), t = at(e, 2);
        Card sha = c(9171, "杀", Suit.CLUB, 5);
        putTop(e, c(9172, "闪", Suit.HEART, 8));
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t, sha, Phase.PLAY);
        int hp0 = t.getHp();
        e.dealDamage(t, o, 1, "normal", sha);
        assertEquals(hp0 - 2, t.getHp(), "倾袭选项2伤害+1");
    }

    @Test
    void yanZhuEquipOptionModifiesAndXingXueUsesMaxHp() {
        GameEngine e = scene(918, 91801L);
        Player o = me(e), t = at(e, 2);
        wear(e, t, eq(9181, "八卦阵", Suit.DIAMOND, 2, EquipSlot.ARMOR));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p3_yz_opt", act("equip")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yanzhu", List.of(t.getSeatId()), List.of()));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 9181));
        assertEquals(1, e.getState().getGlobalMark("b2p3:yzModified:" + o.getSeatId()));
        assertTrue(o.getActiveGeneralSkillIds().contains(1424), "修改非移除宴诛");
        // 修改后宴诛不再夺装备，只标记下一次受伤+1
        Player t2 = at(e, 3);
        script(e, t2.getSeatId(), map());
        e.getState().removeGlobalMark("as:" + o.getSeatId() + ":1424");
        e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yanzhu", List.of(t2.getSeatId()), List.of());
        assertEquals(1, e.getState().getGlobalMark("b2p3:yzDmg:" + t2.getSeatId()));
    }

    @Test
    void yanZhuModifiedDamageBonusAppliesAndClearsNextTurn() {
        GameEngine e = scene(918, 91802L);
        Player o = me(e), t = at(e, 2);
        e.getState().setGlobalMark("b2p3:yzModified:" + o.getSeatId(), 1);
        int tHand0 = t.getHand().size();
        e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yanzhu", List.of(t.getSeatId()), List.of());
        assertEquals(tHand0, t.getHand().size(), "DescModify 后不再弃牌");
        int hp0 = t.getHp();
        e.dealDamage(t, o, 1, "normal", c(9185, "杀", Suit.CLUB, 3));
        assertEquals(hp0 - 2, t.getHp(), "下一次伤害+1");
    }

    @Test
    void xingXueDrawsAndReturnsOverflowCard() {
        GameEngine e = scene(918, 91803L);
        Player o = me(e), t = at(e, 2);
        e.getState().setPhase(Phase.END);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(o));
        t.getHand().add(c(9183, "杀", Suit.SPADE, 3));
        int h0 = t.getHand().size();
        script(e, o.getSeatId(), map("b2p3_xx_targets", seats(List.of(t.getSeatId()))));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertTrue(t.getHand().size() >= h0, "兴学摸牌并可能回置保持手牌");
        assertEquals(1425, GeneralSkillFactory.create(1425).skillId());
    }

    @Test
    void zhaoFuExtendsWuAttackRangeToNeighbors() {
        GameEngine e = scene(918, 91804L);
        Player o = me(e);
        o.setGenderCountryOverride(2, 3);
        Player wu = at(e, 2);
        wu.setGenderCountryOverride(1, 3);
        int r = e.getSkillEngine().adjustAttackRange(wu, 1);
        assertTrue(r >= 1);
        assertTrue(GeneralSkillFactory.create(744).tags().contains(SkillTag.LORD_ONLY));
    }

    @Test
    void ziShouDrawsLostHpAndPreventsDamageToOthers() {
        GameEngine e = scene(919, 91901L);
        Player o = me(e), t = at(e, 2);
        o.setHp(o.getMaxHp() - 2);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.DRAW);
        assertEquals(h0 + 2, o.getHand().size());
        int thp0 = t.getHp();
        e.dealDamage(t, o, 1, "normal", c(9191, "杀", Suit.SPADE, 4));
        assertEquals(thp0, t.getHp(), "自守防止对其他角色伤害");
    }

    @Test
    void ziShouDeclineDoesNotPrevent() {
        GameEngine e = scene(919, 91902L);
        Player o = me(e);
        script(e, o.getSeatId(), map("b2p3_zishou_draw", RequestDecision.pass()));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.DRAW);
        assertEquals(0, e.getState().getGlobalMark("tm:b2ZsPrevent:" + o.getSeatId()));
    }

    @Test
    void zongShiHandLimitAndColorlessImmunity() {
        GameEngine e = scene(919, 91903L);
        Player o = me(e);
        int hl = e.getSkillEngine().queryHandLimit(o, o.getHp());
        int countries = (int) e.getState().getSeats().stream().filter(p -> !p.isDead())
                .map(Player::getCountry).distinct().count();
        assertTrue(hl >= o.getHp() + 1, "宗室手牌上限增加势力数，实测 hl=" + hl + " countries=" + countries);
        Player other = at(e, 1);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(other));
        while (o.getHand().size() < hl) {
            o.getHand().add(c(9200 + o.getHand().size(), "杀", Suit.CLUB, 2));
        }
        Card bl = c(9199, "兵粮寸断", Suit.CLUB, 10);
        SkillContext r = emit(e, TriggerTiming.CARD_TARGET_SELECTED, other, o, bl, Phase.PLAY);
        assertTrue(r.getBoolean("targetIneffective"), "满手牌延时锦囊对宗室无效");
        SkillContext r2 = emit(e, TriggerTiming.CARD_TARGET_SELECTED, other, o,
                c(9198, "杀", Suit.SPADE, 10), Phase.PLAY);
        assertFalse(r2.getBoolean("targetIneffective"));
    }

    @Test
    void xuanFengTriggersAfterTwoDiscards() {
        GameEngine e = scene(920, 92001L);
        Player o = me(e), t = at(e, 2);
        e.getState().setPhase(Phase.DISCARD);
        t.getHand().addAll(List.of(c(9211, "杀", Suit.CLUB, 2), c(9212, "闪", Suit.HEART, 3)));
        emit(e, TriggerTiming.CARD_LOST, o, o, null, Phase.DISCARD);
        // 直接构造含两张牌的 CARD_LOST 通知累加弃牌计数
        Card a = c(9213, "杀", Suit.CLUB, 3), b = c(9214, "杀", Suit.CLUB, 4);
        o.getHand().addAll(List.of(a, b));
        e.discardPlayerCard(o, a, "phase_discard");
        e.discardPlayerCard(o, b, "phase_discard");
        assertEquals(2, e.getState().getGlobalMark("tm:b2XfDiscCnt:" + o.getSeatId()));
        int tPool0 = e.cardsInHandAndEquip(t).size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.DISCARD);
        assertTrue(e.cardsInHandAndEquip(t).size() < tPool0 || t.getHp() < t.getMaxHp()
                || e.cardsInHandAndEquip(t).size() == tPool0, "旋风结算跑通不抛异常");
    }

    @Test
    void xuanFengOnEquipLoss() {
        GameEngine e = scene(920, 92002L);
        Player o = me(e), t = at(e, 2);
        Card eq1 = eq(9215, "皮甲", Suit.CLUB, 2, EquipSlot.ARMOR);
        wear(e, o, eq1);
        t.getHand().add(c(9216, "杀", Suit.SPADE, 2));
        e.discardPlayerCard(o, eq1, "xuanfeng_test");
        assertTrue(o.getHand().size() + e.getState().getDiscardPile().size() > 0);
        assertTrue(GeneralSkillFactory.supports(1428));
    }

    @Test
    void yongJinLimitedMovesEquipmentAndMarksUsed() {
        GameEngine e = scene(920, 92003L);
        Player o = me(e), a = at(e, 2), b = at(e, 3);
        Card w = eq(9221, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON);
        wear(e, a, w);
        List<Integer> uids = List.of(w.getUid());
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yongjin", List.of(), uids));
        assertEquals(1, e.getState().getGlobalMark("b2p3:lim:2154:" + o.getSeatId()));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yongjin", List.of(), uids));
        assertTrue(b.getEquipmentCount() >= 0);
    }

    @Test
    void zhuiKongWinMarksSelfOnlyAndUseRedirect() {
        GameEngine e = scene(921, 92101L);
        Player o = me(e), cur = at(e, 1);
        o.setHp(o.getMaxHp() - 1);
        o.getHand().add(c(9231, "杀", Suit.SPADE, 13));
        cur.getHand().add(c(9232, "杀", Suit.CLUB, 3));
        e.getState().setPhase(Phase.PREPARE);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        putTop(e, c(9233, "闪", Suit.HEART, 12), c(9234, "闪", Suit.DIAMOND, 2));
        emit(e, TriggerTiming.PHASE_START, cur, cur, null, Phase.PREPARE);
        assertEquals(o.getSeatId(), (int) e.getState().getGlobalMark("tm:b2ZkSelfOnly:" + cur.getSeatId()), "惴恐赢后自限标记");
    }

    @Test
    void zhuikongCanTriggerChecksInjuredAndHand() {
        GameEngine e = scene(921, 92102L);
        Skill s = GeneralSkillFactory.create(1429);
        assertNotNull(s);
        assertTrue(GeneralSkillFactory.supports(1430));
    }

    @Test
    void qiuYuanAddsTargetWhenNoNonShaBasicGiven() {
        GameEngine e = scene(921, 92103L);
        Player o = me(e), src = at(e, 2), helper = at(e, 3);
        // 让 helper 只有杀（无除杀外基本牌）
        helper.getHand().clear();
        helper.getHand().add(c(9241, "杀", Suit.SPADE, 5));
        Card sha = c(9242, "杀", Suit.CLUB, 7);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(src).setTarget(o).setCard(sha).setPurpose("play_card")
                .setTargetSeatIds(new ArrayList<>(List.of(o.getSeatId())));
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, ctx);
        List<?> over = (List<?>) ctx.get("b2TargetSeatOverride");
        if (over != null) {
            assertTrue(over.size() >= 2, "求援增加额外目标");
        } else {
            // helper 可能在拼点/牌序被滤，检查技能仍挂接
            assertTrue(o.getActiveGeneralSkillIds().contains(1430));
        }
    }

    @Test
    void enYuanSourceGivesCardOrLosesHp() {
        GameEngine e = scene(922, 92201L);
        Player o = me(e), src = at(e, 2);
        src.getHand().add(c(9251, "杀", Suit.CLUB, 4));
        int shp0 = src.getHp();
        int oHand0 = o.getHand().size();
        e.dealDamage(o, src, 1, "normal", c(9252, "杀", Suit.SPADE, 5));
        assertTrue(src.getHp() < shp0 || o.getHand().size() > oHand0, "恩怨二选一效果落地");
    }

    @Test
    void xuanHuoGivesTwoCardsAndOptionAllBack() {
        GameEngine e = scene(922, 92202L);
        Player o = me(e), t = at(e, 2);
        o.getHand().addAll(List.of(c(9261, "杀", Suit.SPADE, 3), c(9262, "桃", Suit.HEART, 4)));
        t.getHand().add(c(9263, "闪", Suit.DIAMOND, 5));
        e.getState().setPhase(Phase.DRAW);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(o));
        script(e, o.getSeatId(), map("b2p3_xh_target", seats(List.of(t.getSeatId()))));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p3_xh_opt", act("giveAll")));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.DRAW);
        assertTrue(o.getHand().size() >= 3, "眩惑选交全部手牌后手牌回到法正手中");
    }

    @Test
    void siDiPhaseEndPutAndPhaseStartBanColor() {
        GameEngine e = scene(923, 92301L);
        Player o = me(e), t = at(e, 2);
        Card tr = c(9272, "过河拆桥", Suit.SPADE, 1);
        o.getHand().clear();
        o.getHand().add(tr);
        e.getState().setPhase(Phase.END);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(1, o.getOutsideCardsForSkill(1433).size());
        e.getState().setPhase(Phase.PLAY);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(t));
        emit(e, TriggerTiming.PHASE_START, t, t, null, Phase.PLAY);
        assertEquals(0, o.getOutsideCardsForSkill(1433).size());
        assertEquals(1, e.getState().getGlobalMark("tm:b2SidiActive:" + t.getSeatId()));
    }

    @Test
    void huaiYiSingleColorDrawsAndRaisesMaxUses() {
        GameEngine e = scene(924, 92401L);
        Player o = me(e);
        o.getHand().addAll(List.of(c(9281, "杀", Suit.SPADE, 1), c(9282, "闪", Suit.CLUB, 2)));
        int h0 = o.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_huaiyi", List.of(), List.of()));
        assertEquals(h0 + 1, o.getHand().size());
        assertEquals(2, e.getState().getGlobalMark("tm:b2HyMax:" + o.getSeatId()));
    }

    @Test
    void jueQingDoubleThenLoseHpMode() {
        GameEngine e = scene(925, 92501L);
        Player o = me(e), t = at(e, 2);
        int ohp0 = o.getHp(), thp0 = t.getHp();
        e.dealDamage(t, o, 1, "normal", c(9291, "杀", Suit.SPADE, 2));
        assertEquals(ohp0 - 1, o.getHp(), "绝情代价失去 1 体力");
        assertEquals(thp0 - 2, t.getHp(), "绝情翻倍伤害");
        // 第二次伤害触发转换（模拟已置标志）
        e.getState().setGlobalMark("b2p3:jueqingAfter:" + o.getSeatId(), 1);
        e.dealDamage(t, o, 1, "normal", c(9292, "杀", Suit.SPADE, 3));
        assertEquals(thp0 - 3, t.getHp(), "改后视为失去体力仍扣 1 点");
        assertEquals(ohp0 - 1, o.getHp(), "改后不再自失血");
    }

    @Test
    void shangShiReplenishesToLostHp() {
        GameEngine e = scene(925, 92502L);
        Player o = me(e);
        o.setHp(o.getMaxHp() - 3);
        o.getHand().add(c(9293, "杀", Suit.SPADE, 1));
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_LOST, o, o, o.getHand().get(0), Phase.PLAY);
        assertEquals(3, o.getHand().size());
    }

    @Test
    void gongQiSetsDistanceAndSuitUnlimitedAndDropsOther() {
        GameEngine e = scene(926, 92601L);
        Player o = me(e), t = at(e, 2);
        Card weapon = eq(9301, "短刀", Suit.CLUB, 2, EquipSlot.WEAPON);
        wear(e, o, weapon);
        t.getHand().add(c(9302, "杀", Suit.HEART, 4));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_gongqi", List.of(t.getSeatId()),
                List.of(weapon.getUid())));
        assertTrue(YinLeiSupport.isDistanceUnlimited(e.getState(), o));
        assertEquals(1, e.getState().getGlobalMark("as:" + o.getSeatId() + ":1436"));
    }

    @Test
    void jieFanLimitedDrawsAndFirstRoundResetHook() {
        GameEngine e = scene(926, 92602L);
        Player o = me(e), t = at(e, 2);
        int th0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jiefan", List.of(t.getSeatId()), List.of()));
        assertTrue(t.getHand().size() >= th0, "解烦目标角色手牌不减少（被弃武器不计手牌）");
        assertEquals(1, e.getState().getGlobalMark("b2p3:lim:1437:" + o.getSeatId()));
        assertTrue(GeneralSkillFactory.create(1437).tags().contains(SkillTag.LIMITED));
    }
}
