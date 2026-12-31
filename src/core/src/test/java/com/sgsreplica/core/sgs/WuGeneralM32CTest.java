package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** M3-2C 吴 8 将技能单测（孙权/甘宁/吕蒙/黄盖/周瑜/大乔/陆逊/孙尚香，每技能正负向与边界覆盖）。 */
class WuGeneralM32CTest {

    private static GameEngine oneSkill(long seed, Phase phase, int skillId) {
        return M32CSupport.simple(seed, phase, List.of(skillId), 1);
    }

    // ---------- 孙权 制衡(53) + 救援(54) ----------

    @Test
    void zhiHengDiscardsMixedCardsDrawsEqualAndOncePerTurn() {
        GameEngine e = oneSkill(70001L, Phase.PLAY, 53);
        Player sun = M32CSupport.seat(e, 0);
        Card h1 = M32CSupport.give(sun, 50101, "杀", Suit.CLUB, 7);
        Card h2 = M32CSupport.give(sun, 50102, "闪", Suit.DIAMOND, 2);
        Card w = M32CSupport.weapon(sun, 50103, "青釭剑", 25, 2, Suit.SPADE);
        assertTrue(e.triggerActiveSkill(sun.getSeatId(), "zhiHeng", List.of(), List.of(h1.getUid(), w.getUid())));
        assertFalse(sun.getEquipment(EquipSlot.WEAPON).isPresent(), "制衡弃装备后武器槽为空");
        assertEquals(3, sun.getHand().size(), "2 手牌弃 1 后剩 h2 一张，再摸 2 张共 3 张");
        assertEquals(1, sun.getHand().stream().filter(c -> c.getUid() == h2.getUid()).count());
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, h1.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, w.getUid()));
        int handAfter = sun.getHand().size();
        assertFalse(e.triggerActiveSkill(sun.getSeatId(), "zhiHeng", List.of(), List.of(h2.getUid())),
                "制衡出牌阶段限 1 次");
        assertEquals(handAfter, sun.getHand().size(), "第二次发动不摸牌");
    }

    @Test
    void zhiHengRejectsEmptyOrOutOfPlayPhase() {
        GameEngine e = oneSkill(70002L, Phase.PLAY, 53);
        Player sun = M32CSupport.seat(e, 0);
        assertFalse(e.triggerActiveSkill(sun.getSeatId(), "zhiHeng", List.of(), null), "空手牌无装备不可制衡");
        M32CSupport.give(sun, 50110, "杀", Suit.CLUB, 3);
        e.getState().setCurrentPlayerIndex(1);
        assertFalse(e.triggerActiveSkill(sun.getSeatId(), "zhiHeng", List.of(), null), "非本人回合不可制衡");
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.DRAW);
        assertFalse(e.triggerActiveSkill(sun.getSeatId(), "zhiHeng", List.of(), null), "非出牌阶段不可制衡");
    }

    @Test
    void zhiHengDiscardSilverLionTriggersEquipHeal() {
        GameEngine e = oneSkill(70003L, Phase.PLAY, 53);
        Player sun = M32CSupport.seat(e, 0);
        sun.setHp(5);
        Card lion = M32CSupport.armor(e, sun, 50120, "白银狮子", 89, Suit.CLUB);
        assertTrue(e.triggerActiveSkill(sun.getSeatId(), "zhiHeng", List.of(), List.of(lion.getUid())));
        assertEquals(6, sun.getHp(), "制衡弃白银狮子走装备离场回血 1");
        assertEquals(1, sun.getHand().size(), "制衡摸回 1 张牌");
    }

    @Test
    void jiuYuanCapsAtMaxHpAndNotOnNonDyingPurpose() {
        int[] countries = {3, 3, 1, 4, 2};
        GameEngine e = M32CSupport.game(70004L, Phase.PLAY,
                List.of(List.of(54), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, countries, 4);
        Player sun = M32CSupport.seat(e, 0);
        Player wu = M32CSupport.seat(e, 1);
        M32CSupport.makeLord(e, sun);
        assertEquals(3, wu.getCountry());
        sun.setHp(1);
        int healed = e.recoverHp(sun, wu, 1, "heal");
        assertEquals(1, healed, "非濒死求桃用途的回复不吃救援加成");
        sun.setHp(0);
        int dyingHeal = e.recoverHp(sun, wu, 1, "dying_save");
        assertEquals(2, dyingHeal, "濒死时其他吴势力桃回复+1（0+2=2）");
        assertEquals(2, sun.getHp());
        sun.setHp(3);
        assertEquals(1, e.recoverHp(sun, wu, 2, "dying_save"), "回复量截断 maxHp=4");
        assertEquals(4, sun.getHp());
    }

    // ---------- 甘宁 奇袭(57) ----------

    @Test
    void qiXiConvertsBlackWeaponToGuoHeWithOriginalTrace() {
        GameEngine e = oneSkill(70005L, Phase.PLAY, 57);
        Player gan = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        Card w = M32CSupport.weapon(gan, 50201, "青龙偃月刀", 26, 3, Suit.SPADE);
        Card victimCard = M32CSupport.give(target, 50202, "桃", Suit.HEART, 4);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_GUOHE, List.of(w.getUid()), List.of(target.getSeatId())));
        e.playConvertedCard(Card.SPELL_GUOHE, List.of(w.getUid()), List.of(target.getSeatId()));
        assertFalse(gan.getEquipment(EquipSlot.WEAPON).isPresent(), "奇袭用黑武器后装备槽清空");
        assertTrue(target.getHand().isEmpty(), "过河拆桥拆掉目标 1 张手牌");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, w.getUid()), "黑武器原实例入弃牌堆");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, victimCard.getUid()));
        Map<String, String> useAttrs = M32CSupport.attrsOfLast(e, EventType.CARD_USE);
        assertEquals("true", useAttrs.get("converted"));
        assertEquals("qixi", useAttrs.get("skill"));
        assertEquals(String.valueOf(w.getOriginalSpellId()), useAttrs.get("origSpellId"));
        assertEquals("SPADE", useAttrs.get("suit"));
        assertFalse(w.hasConvertView(), "结算入弃牌堆后视图已恢复");
    }

    @Test
    void qiXiRejectsRedCardsAndNeverConvertsTao() {
        GameEngine e = oneSkill(70006L, Phase.PLAY, 57);
        Player gan = M32CSupport.seat(e, 0);
        M32CSupport.give(gan, 50210, "杀", Suit.HEART, 3);
        M32CSupport.give(gan, 50211, "闪", Suit.DIAMOND, 5);
        assertTrue(e.queryConvertibleMaterials(gan, Card.SPELL_GUOHE, "play").isEmpty(), "红牌不可奇袭");
        M32CSupport.give(gan, 50212, "杀", Suit.CLUB, 9);
        assertFalse(e.queryConvertibleMaterials(gan, Card.SPELL_GUOHE, "play").isEmpty());
        e.getState().setCurrentPlayerIndex(1);
        assertTrue(e.queryConvertibleMaterials(gan, Card.SPELL_TAO, "dying_peach").isEmpty(), "黑牌不可急救当桃");
    }

    // ---------- 吕蒙 克己(63) ----------

    @Test
    void keJiSkipsDiscardPhaseWhenNoShaUsedOrPlayed() {
        GameEngine e = oneSkill(70007L, Phase.PLAY, 63);
        Player lv = M32CSupport.seat(e, 0);
        lv.setHp(2);
        for (int i = 0; i < 4; i++) {
            M32CSupport.give(lv, 50300 + i, "闪", Suit.DIAMOND, i + 1);
        }
        M32CSupport.onConfirmOnly(e, lv, "keji", false);
        long skipStart = M32CSupport.countAttr(e, EventType.PHASE_START, "skipped", "true");
        Phase next = e.step();
        assertEquals(Phase.END, next, "克己跳过弃牌阶段后直接进入结束阶段");
        assertEquals(4, lv.getHand().size(), "跳过弃牌后超体力手牌保留");
        assertTrue(M32CSupport.countAttr(e, EventType.PHASE_START, "skipped", "true") > skipStart);
    }

    @Test
    void keJiBlockedAfterRespondingShaInDuelDuringOwnTurn() {
        GameEngine e = oneSkill(70008L, Phase.PLAY, 63);
        Player lv = M32CSupport.seat(e, 0);
        Player enemy = M32CSupport.seat(e, 1);
        lv.setHp(8);
        Card sha1 = M32CSupport.give(lv, 50310, "杀", Suit.CLUB, 5);
        Card enemySha = M32CSupport.give(enemy, 50311, "杀", Suit.CLUB, 9);
        Card duel = M32CSupport.give(lv, 50312, "决斗", Suit.SPADE, 1);
        e.setController(lv.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHA) {
                for (Card c : req.getCandidates()) {
                    if (c.isSha()) {
                        return RequestDecision.ofCard(c.getUid());
                    }
                }
            }
            if (req.getType() == RequestType.CONFIRM && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        e.setController(enemy.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHA && req.getCandidates().contains(enemySha)) {
                return RequestDecision.ofCard(enemySha.getUid());
            }
            return RequestDecision.pass();
        });
        e.playCard(duel.getUid(), List.of(enemy.getSeatId()));
        assertTrue(lv.getTurnFlags().isShaUsedOrPlayed(), "决斗中打出杀计入 shaUsedOrPlayed");
        assertFalse(lv.getHand().contains(sha1), "决斗打出 1 张手牌杀");
        assertEquals(Phase.DISCARD, e.step(), "打出过杀不可跳过弃牌阶段，正常进入 DISCARD");
    }

    @Test
    void keJiDeclinedConfirmStillEntersDiscard() {
        GameEngine e = oneSkill(70009L, Phase.PLAY, 63);
        Player lv = M32CSupport.seat(e, 0);
        assertNotNull(lv);
        assertEquals(Phase.DISCARD, e.step(), "克己 confirm 拒绝时不跳过弃牌阶段");
    }

    // ---------- 黄盖 苦肉(62) ----------

    @Test
    void kuRouLosesHpNotDamageAndDrawsTwoUnlimited() {
        GameEngine e = oneSkill(70010L, Phase.PLAY, 62);
        Player hg = M32CSupport.seat(e, 0);
        AtomicInteger hpLose = new AtomicInteger();
        e.getSkillEngine().registerSkill(hg.getSeatId(),
                new AbstractSkill("probe_hp_lose", "体力流失探针", 99001, Set.of(SkillTag.TRIGGERED),
                        20, TriggerTiming.HP_LOSE) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getTarget() != null && ctx.getTarget().getSeatId() == hg.getSeatId();
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        hpLose.incrementAndGet();
                    }
                });
        assertTrue(e.triggerActiveSkill(hg.getSeatId(), "kuRou", List.of(), null));
        assertTrue(e.triggerActiveSkill(hg.getSeatId(), "kuRou", List.of(), null));
        assertEquals(6, hg.getHp(), "两次苦肉各失去 1 点体力（苦肉不限次）");
        assertEquals(4, hg.getHand().size(), "两次苦肉各摸 2 张共 4 张");
        assertEquals(2, hpLose.get(), "HP_LOSE 钩子触发 2 次");
        assertEquals(0, M32CSupport.countEvent(e, EventType.DAMAGE), "苦肉不产生 DAMAGE 事件");
    }

    @Test
    void kuRouDoesNotTriggerJianXiongFanKuiGangLieYiJi() {
        GameEngine e = M32CSupport.simple(70011L, Phase.PLAY, List.of(62, 42, 47, 49, 52), 1);
        Player hg = M32CSupport.seat(e, 0);
        Player other = M32CSupport.seat(e, 1);
        M32CSupport.give(other, 50401, "桃", Suit.HEART, 3);
        M32CSupport.give(hg, 50402, "杀", Suit.CLUB, 4);
        int otherHandBefore = other.getHand().size();
        assertTrue(e.triggerActiveSkill(hg.getSeatId(), "kuRou", List.of(), null));
        assertEquals(7, hg.getHp());
        assertEquals(otherHandBefore, other.getHand().size(), "反馈未触发夺取他人牌");
        assertEquals(3, hg.getHand().size(), "原 1 手牌 + 苦肉摸 2 = 3（奸雄/遗计未额外塞牌）");
        assertEquals(0, M32CSupport.countEvent(e, EventType.JUDGE_FLIP), "刚烈未判定");
    }

    @Test
    void kuRouAtOneHpSavedByPeachStillDrawsTwo() {
        GameEngine e = oneSkill(70012L, Phase.PLAY, 62);
        Player hg = M32CSupport.seat(e, 0);
        hg.setHp(1);
        Card tao = M32CSupport.give(hg, 50501, "桃", Suit.HEART, 3);
        e.setController(hg.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH) {
                return RequestDecision.ofCard(tao.getUid());
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(hg.getSeatId(), "kuRou", List.of(), null));
        assertFalse(hg.isDead(), "1 血苦肉靠桃救回不阵亡");
        assertEquals(1, hg.getHp());
        assertEquals(2, hg.getHand().size(), "濒死救回后仍摸 2 张牌（原桃已消耗）");
    }

    @Test
    void kuRouAtOneHpUnsavedDiesAndDoesNotDraw() {
        GameEngine e = oneSkill(70013L, Phase.PLAY, 62);
        Player hg = M32CSupport.seat(e, 0);
        hg.setHp(1);
        long drawsBefore = M32CSupport.countEvent(e, EventType.CARD_DRAW);
        assertTrue(e.triggerActiveSkill(hg.getSeatId(), "kuRou", List.of(), null));
        assertTrue(hg.isDead(), "1 血无人救苦肉阵亡");
        assertEquals(drawsBefore, M32CSupport.countEvent(e, EventType.CARD_DRAW), "阵亡黄盖不摸苦肉 2 张牌");
    }

    // ---------- 周瑜 英姿(55) + 反间(56) ----------

    @Test
    void yingZiDrawsThreeOnlyInDrawPhase() {
        GameEngine e = oneSkill(70014L, Phase.DRAW, 55);
        Player zhou = M32CSupport.seat(e, 0);
        M32CSupport.onConfirmOnly(e, zhou, "yingzi", false);
        Phase after = e.step();
        assertEquals(Phase.PLAY, after);
        assertEquals(3, zhou.getHand().size(), "英姿摸牌阶段共摸 3 张");
        e.drawCards(zhou, 2);
        assertEquals(5, zhou.getHand().size(), "英姿只加在摸牌阶段那一次摸牌，不多加后续摸牌");
    }

    @Test
    void yingZiNotDrawnOnOtherPlayerTurn() {
        GameEngine e = M32CSupport.game(70015L, Phase.DRAW,
                List.of(List.of(55), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        Player zhou = M32CSupport.seat(e, 0);
        Player cur = M32CSupport.seat(e, 1);
        e.getState().setCurrentPlayerIndex(1);
        M32CSupport.onConfirmOnly(e, zhou, "yingzi", false);
        e.step();
        assertEquals(0, zhou.getHand().size(), "非本人摸牌阶段周瑜不摸牌");
        assertEquals(2, cur.getHand().size(), "当前回合角色正常摸 2 张");
    }

    @Test
    void fanJianSameSuitGivesCardWithoutDamage() {
        GameEngine e = oneSkill(70016L, Phase.PLAY, 56);
        Player zhou = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        Card only = M32CSupport.give(zhou, 50601, "杀", Suit.SPADE, 7);
        e.setController(target.getSeatId(), (st, req) ->
                new RequestDecision(List.of(), List.of(), "SPADE"));
        assertTrue(e.triggerActiveSkill(zhou.getSeatId(), "fanJian", List.of(target.getSeatId()), null));
        assertTrue(zhou.getHand().isEmpty());
        assertTrue(target.getHand().contains(only), "目标获得周瑜那张手牌原实例");
        assertEquals(8, target.getHp(), "花色相同不造成伤害");
        assertEquals(1, M32CSupport.countAttr(e, EventType.CARD_REVEAL, "purpose", "fanjian"));
        assertEquals("SPADE", M32CSupport.attrsOfLast(e, EventType.CARD_REVEAL).get("actualSuit"));
    }

    @Test
    void fanJianDifferentSuitDealsDamageFromZhouYu() {
        GameEngine e = oneSkill(70017L, Phase.PLAY, 56);
        Player zhou = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        M32CSupport.give(zhou, 50610, "杀", Suit.SPADE, 7);
        e.setController(target.getSeatId(), (st, req) ->
                new RequestDecision(List.of(), List.of(), "HEART"));
        assertTrue(e.triggerActiveSkill(zhou.getSeatId(), "fanJian", List.of(target.getSeatId()), null));
        assertEquals(7, target.getHp(), "花色不同目标受到 1 点伤害");
        assertEquals(1, target.getHand().size(), "先获得手牌再展示并结算伤害");
        boolean sourceIsZhou = e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.DAMAGE
                        && ev.getActorSeatId() == zhou.getSeatId()
                        && ev.getTargetSeatId() == target.getSeatId() && ev.getValue() == 1);
        assertTrue(sourceIsZhou, "反间伤害来源为周瑜");
    }

    @Test
    void fanJianRandomPickReproducibleForSameSeed() {
        GameEngine e1 = fanJianRandomOnce(70018L);
        GameEngine e2 = fanJianRandomOnce(70018L);
        int uid1 = M32CSupport.seat(e1, 1).getHand().get(0).getUid();
        int uid2 = M32CSupport.seat(e2, 1).getHand().get(0).getUid();
        assertEquals(uid1, uid2, "同种子反间随机抽取的手牌可复现");
    }

    private static GameEngine fanJianRandomOnce(long seed) {
        GameEngine e = oneSkill(seed, Phase.PLAY, 56);
        Player zhou = M32CSupport.seat(e, 0);
        for (int i = 0; i < 5; i++) {
            M32CSupport.give(zhou, 50620 + i, "杀", Suit.values()[i % 4], i + 1);
        }
        e.setController(M32CSupport.seat(e, 1).getSeatId(), (st, req) ->
                new RequestDecision(List.of(), List.of(), "HEART"));
        e.triggerActiveSkill(zhou.getSeatId(), "fanJian",
                List.of(M32CSupport.seat(e, 1).getSeatId()), null);
        return e;
    }

    @Test
    void fanJianRejectsNoHandSelfTargetAndSecondTime() {
        GameEngine e = oneSkill(70019L, Phase.PLAY, 56);
        Player zhou = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        assertFalse(e.triggerActiveSkill(zhou.getSeatId(), "fanJian", List.of(target.getSeatId()), null),
                "周瑜无手牌不可发动反间");
        M32CSupport.give(zhou, 50630, "杀", Suit.CLUB, 4);
        assertFalse(e.triggerActiveSkill(zhou.getSeatId(), "fanJian", List.of(zhou.getSeatId()), null),
                "反间不能选自己");
        e.setController(target.getSeatId(), (st, req) -> new RequestDecision(List.of(), List.of(), "CLUB"));
        assertTrue(e.triggerActiveSkill(zhou.getSeatId(), "fanJian", List.of(target.getSeatId()), null));
        M32CSupport.give(zhou, 50631, "闪", Suit.DIAMOND, 2);
        assertFalse(e.triggerActiveSkill(zhou.getSeatId(), "fanJian", List.of(target.getSeatId()), null),
                "反间限 1 次/回合");
    }

    // ---------- 大乔 国色(60) + 流离(61) ----------

    @Test
    void guoSeOnlyDiamondAndEquipDiamondStaysWithViewInJudgeArea() {
        GameEngine e = oneSkill(70020L, Phase.PLAY, 60);
        Player dq = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        Card heartCard = M32CSupport.give(dq, 50701, "闪", Suit.HEART, 8);
        assertFalse(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(heartCard.getUid()),
                List.of(target.getSeatId())), "红桃非方块不可国色");
        Card diaWeapon = M32CSupport.weapon(dq, 50702, "方天画戟", 29, 4, Suit.DIAMOND);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(diaWeapon.getUid()),
                List.of(target.getSeatId())), "方块装备牌可国色");
        e.playConvertedCard(Card.SPELL_LEBU, List.of(diaWeapon.getUid()), List.of(target.getSeatId()));
        assertEquals(1, target.getJudgeArea().size());
        Card inJudge = target.getJudgeArea().get(0);
        assertEquals(diaWeapon.getUid(), inJudge.getUid(), "原装备实例驻留判定区");
        assertTrue(inJudge.hasConvertView() && inJudge.isLebu(), "判定区驻留期间保留乐视图");
        assertEquals(0, GeneralSkillTestSupport.countInDiscard(e, diaWeapon.getUid()),
                "判定区驻留乐不思蜀不提前重复入弃牌堆");
    }

    @Test
    void liuLiRedirectsShaAndNewTargetUsesShanWithoutWuxie() {
        GameEngine e = M32CSupport.game(70021L, Phase.PLAY,
                List.of(List.of(61), List.of(), List.of(), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dq = M32CSupport.seat(e, 0);
        Player attacker = M32CSupport.seat(e, 1);
        Player redirectTo = M32CSupport.seat(e, 4);
        e.getState().setCurrentPlayerIndex(1);
        Card cost = M32CSupport.give(dq, 50801, "闪", Suit.HEART, 2);
        Card sha = M32CSupport.give(attacker, 50802, "杀", Suit.SPADE, 7);
        Card shan = M32CSupport.give(redirectTo, 50803, "闪", Suit.HEART, 4);
        AtomicInteger wuxieAsks = new AtomicInteger();
        e.setController(dq.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.NULLIFICATION) {
                wuxieAsks.incrementAndGet();
            }
            if ("liuli_target".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(redirectTo.getSeatId()),
                        String.valueOf(redirectTo.getSeatId()));
            }
            return RequestDecision.pass();
        });
        e.setController(redirectTo.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHAN) {
                return RequestDecision.ofCard(shan.getUid());
            }
            if (req.getType() == RequestType.NULLIFICATION) {
                wuxieAsks.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        M32CSupport.playShaDirect(e, attacker, dq, sha);
        assertEquals(8, dq.getHp(), "大乔本人未受到伤害");
        assertEquals(8, redirectTo.getHp(), "新目标用闪抵消杀未掉血");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, cost.getUid()), "流离代价入弃牌堆");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, shan.getUid()), "新目标打出的闪入弃牌堆");
        assertEquals(1, M32CSupport.countAttr(e, EventType.CARD_TARGETED, "retarget", "true"));
        assertEquals(0, wuxieAsks.get(), "杀结算不发出无懈请求");
    }

    @Test
    void liuLiExcludesShaUserSelfAndKongChengInCandidatePool() {
        GameEngine e = M32CSupport.game(70022L, Phase.PLAY,
                List.of(List.of(61), List.of(), List.of(36), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dq = M32CSupport.seat(e, 0);
        Player attacker = M32CSupport.seat(e, 1);
        Player kongCheng = M32CSupport.seat(e, 2);
        M32CSupport.weapon(dq, 50810, "方天画戟", 29, 4, Suit.SPADE);
        kongCheng.getHand().clear();
        // 直接调 TARGET_MODIFY 并令代价唯一，验证内部合法候选列表与回退选择
        Card cost = M32CSupport.give(dq, 50811, "杀", Suit.CLUB, 2);
        Card sha = Card.of(50812, "杀", Suit.SPADE, 5);
        e.setController(dq.getSeatId(), (st, req) -> {
            if ("liuli_target".equals(req.getContext().get("purpose"))) {
                // 故意返回杀使用者座位 1（非法候选），技能应拒绝该座位并回退到候选首位
                return new RequestDecision(List.of(), List.of(attacker.getSeatId()),
                        String.valueOf(attacker.getSeatId()));
            }
            return RequestDecision.pass();
        });
        SkillContext ctx = new SkillContext(e, TriggerTiming.TARGET_MODIFY)
                .setActor(attacker).setTarget(dq).setCard(sha)
                .setPurpose("target_redirect").setTargetSeatIds(List.of(dq.getSeatId()));
        e.getSkillEngine().emit(TriggerTiming.TARGET_MODIFY, ctx);
        int to = ctx.getNumeric("retargetSeatId", -1);
        assertTrue(to != 1 && to != 0 && to != 2 && to != -1,
                "流离候选排除杀使用者(1)、自己(0)、空城(2)，实际改选座位=" + to);
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, cost.getUid()), "合法改选后弃 1 张代价牌");
    }

    @Test
    void liuLiWeaponCostShrinksRangeToOneWhileHandCostKeepsWeapon() {
        GameEngine e = M32CSupport.game(70023L, Phase.PLAY,
                List.of(List.of(61), List.of(), List.of(), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dq = M32CSupport.seat(e, 0);
        Player attacker = M32CSupport.seat(e, 1);
        Card weapon = M32CSupport.weapon(dq, 50820, "方天画戟", 29, 4, Suit.SPADE);
        Card handCost = M32CSupport.give(dq, 50822, "闪", Suit.HEART, 3);
        Card sha = Card.of(50821, "杀", Suit.SPADE, 5);
        // 座位 1 是杀使用者(排除)，弃武器后射程 1 只剩座位 4 为合法候选（座位 2/3 距离均 ≥2）
        int seat4Id = M32CSupport.seat(e, 4).getSeatId();
        int seat2Id = M32CSupport.seat(e, 2).getSeatId();
        e.setController(dq.getSeatId(), (st, req) -> {
            if ("liuli_target".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(seat2Id), String.valueOf(seat2Id));
            }
            return RequestDecision.pass();
        });
        SkillContext ctxW = new SkillContext(e, TriggerTiming.TARGET_MODIFY)
                .setActor(attacker).setTarget(dq).setCard(sha)
                .setPurpose("target_redirect").setTargetSeatIds(List.of(dq.getSeatId()))
                .put("activeCardUids", List.of(weapon.getUid()));
        e.getSkillEngine().emit(TriggerTiming.TARGET_MODIFY, ctxW);
        assertEquals(seat4Id, ctxW.getNumeric("retargetSeatId", -1),
                "弃武器作代价后射程降为 1，距离 2 的座位 2 不可选而相邻座位 4 可选");
        assertFalse(dq.getEquipment(EquipSlot.WEAPON).isPresent(), "武器代价已弃置");

        GameEngine e2 = M32CSupport.game(700230L, Phase.PLAY,
                List.of(List.of(61), List.of(), List.of(), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dq2 = M32CSupport.seat(e2, 0);
        M32CSupport.weapon(dq2, 50820, "方天画戟", 29, 4, Suit.SPADE);
        Card handCost2 = M32CSupport.give(dq2, 50822, "闪", Suit.HEART, 3);
        int seat2Id2 = M32CSupport.seat(e2, 2).getSeatId();
        e2.setController(dq2.getSeatId(), (st, req) -> {
            if ("liuli_target".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(seat2Id2), String.valueOf(seat2Id2));
            }
            return RequestDecision.pass();
        });
        SkillContext ctxH = new SkillContext(e2, TriggerTiming.TARGET_MODIFY)
                .setActor(M32CSupport.seat(e2, 1)).setTarget(dq2).setCard(sha)
                .setPurpose("target_redirect").setTargetSeatIds(List.of(dq2.getSeatId()))
                .put("activeCardUids", List.of(handCost2.getUid()));
        e2.getSkillEngine().emit(TriggerTiming.TARGET_MODIFY, ctxH);
        assertEquals(seat2Id2, ctxH.getNumeric("retargetSeatId", -1),
                "弃手牌代价保留武器射程 4，可流离给距离 2 的座位 2");
        assertTrue(dq2.getEquipment(EquipSlot.WEAPON).isPresent(), "武器保留未弃");
        assertNotNull(handCost);
    }

    @Test
    void liuLiNeverTriggersForTrickRedirectPurpose() {
        GameEngine e = oneSkill(70024L, Phase.PLAY, 61);
        Player dq = M32CSupport.seat(e, 0);
        M32CSupport.give(dq, 50830, "闪", Suit.HEART, 3);
        Card trick = Card.of(50831, "过河拆桥", Suit.CLUB, 4);
        SkillContext ctx = new SkillContext(e, TriggerTiming.TARGET_MODIFY)
                .setActor(M32CSupport.seat(e, 1)).setTarget(dq).setCard(trick)
                .setPurpose("target_redirect").setTargetSeatIds(List.of(dq.getSeatId()));
        e.getSkillEngine().emit(TriggerTiming.TARGET_MODIFY, ctx);
        assertEquals(-1, ctx.getNumeric("retargetSeatId", -1), "流离只转杀不转锦囊");
        assertEquals(1, dq.getHand().size(), "非杀不触发流离代价弃牌");
    }

    // ---------- 陆逊 谦逊(58) + 连营(59) ----------

    @Test
    void qianXunBlocksShunShouAndLeBuNotGuoHe() {
        GameEngine e = oneSkill(70025L, Phase.PLAY, 58);
        Player lx = M32CSupport.seat(e, 0);
        Player enemy = M32CSupport.seat(e, 1);
        e.getState().setCurrentPlayerIndex(1);
        Card ss = M32CSupport.give(enemy, 50901, "顺手牵羊", Suit.DIAMOND, 3);
        Card lb = M32CSupport.give(enemy, 50902, "乐不思蜀", Suit.HEART, 6);
        Card gh = M32CSupport.give(enemy, 50903, "过河拆桥", Suit.CLUB, 3);
        assertTrue(e.isTargetProhibited(enemy, lx, ss));
        assertTrue(e.isTargetProhibited(enemy, lx, lb));
        assertFalse(e.isTargetProhibited(enemy, lx, gh), "谦逊不禁过河拆桥");
        assertThrows(IllegalStateException.class, () -> e.playCard(ss.getUid(), List.of(lx.getSeatId())));
        assertThrows(IllegalStateException.class, () -> e.playCard(lb.getUid(), List.of(lx.getSeatId())));
    }

    @Test
    void qianXunBlocksGuoSeLeBuTargetToo() {
        GameEngine e = M32CSupport.game(70026L, Phase.PLAY,
                List.of(List.of(60), List.of(58), List.of(), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dq = M32CSupport.seat(e, 0);
        Player lx = M32CSupport.seat(e, 1);
        Card dia = M32CSupport.give(dq, 50910, "闪", Suit.DIAMOND, 6);
        assertFalse(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(dia.getUid()), List.of(lx.getSeatId())),
                "谦逊不能成为国色转化乐目标");
        assertTrue(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(dia.getUid()),
                List.of(M32CSupport.seat(e, 2).getSeatId())));
    }

    @Test
    void lianYingDrawsWhenLastHandPlayed() {
        GameEngine e = M32CSupport.game(70027L, Phase.PLAY,
                List.of(List.of(59), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        Player lx = M32CSupport.seat(e, 0);
        Card sha = M32CSupport.give(lx, 50920, "杀", Suit.CLUB, 4);
        M32CSupport.onConfirmOnly(e, lx, "lianying", false);
        e.playCard(sha.getUid(), List.of(M32CSupport.seat(e, 1).getSeatId()));
        assertEquals(1, lx.getHand().size(), "打出最后 1 张手牌后连营摸 1，手牌数为 1");
    }

    @Test
    void lianYingNotTriggeredWhenHandRemainsOrOnlyEquipLost() {
        GameEngine e = oneSkill(70028L, Phase.PLAY, 59);
        Player lx = M32CSupport.seat(e, 0);
        M32CSupport.give(lx, 50930, "杀", Suit.CLUB, 4);
        M32CSupport.weapon(lx, 50931, "青釭剑", 25, 2, Suit.SPADE);
        M32CSupport.onConfirmOnly(e, lx, "lianying", false);
        e.removeEquipment(lx, EquipSlot.WEAPON, "equip_only", EquipDest.DISCARD, null);
        assertEquals(1, lx.getHand().size(), "手牌未因装备失去而变化时不触发连营");
        e.discardPlayerCard(lx, lx.getHand().get(0), "drop_hand");
        assertEquals(1, lx.getHand().size(), "失去最后手牌时触发连营摸 1（打出弃牌后摸回 1 张）");
    }

    @Test
    void lianYingNotTriggeredOnEmptyHandEquipLossAndDecline() {
        GameEngine e2 = oneSkill(700280L, Phase.PLAY, 59);
        Player lx2 = M32CSupport.seat(e2, 0);
        M32CSupport.weapon(lx2, 50934, "青釭剑", 25, 2, Suit.SPADE);
        M32CSupport.onConfirmOnly(e2, lx2, "lianying", false);
        e2.removeEquipment(lx2, EquipSlot.WEAPON, "equip_only", EquipDest.DISCARD, null);
        assertEquals(0, lx2.getHand().size(), "空手牌仅失去装备不触发连营摸牌");
        GameEngine e3 = oneSkill(700281L, Phase.PLAY, 59);
        Player lx3 = M32CSupport.seat(e3, 0);
        Card c = M32CSupport.give(lx3, 50940, "闪", Suit.DIAMOND, 3);
        e3.discardPlayerCard(lx3, c, "test_decline");
        assertEquals(0, lx3.getHand().size(), "confirm 拒绝时连营不摸牌");
    }

    // ---------- 孙尚香 枭姬(41) + 结姻(69) ----------

    @Test
    void xiaoJiDrawsTwoPerEquipmentLostNotHandEquipment() {
        GameEngine e = oneSkill(70030L, Phase.PLAY, 41);
        Player sx = M32CSupport.seat(e, 0);
        M32CSupport.weapon(sx, 51001, "青釭剑", 25, 2, Suit.SPADE);
        M32CSupport.armor(e, sx, 51002, "八卦阵", 16, Suit.DIAMOND);
        M32CSupport.onConfirmOnly(e, sx, "xiaoji", false);
        e.removeEquipment(sx, EquipSlot.WEAPON, "x1", EquipDest.DISCARD, null);
        assertEquals(2, sx.getHand().size(), "失去 1 件装备摸 2");
        e.removeEquipment(sx, EquipSlot.ARMOR, "x2", EquipDest.DISCARD, null);
        assertEquals(4, sx.getHand().size(), "再失去 1 件防具再摸 2");
        Card handWeapon = M32CSupport.handEquip(sx, 51003, "青釭剑", 25, 3, Suit.SPADE);
        e.discardPlayerCard(sx, handWeapon, "discard_hand_equip");
        assertEquals(4, sx.getHand().size(), "弃置手牌里的装备牌不触发枭姬");
    }

    @Test
    void xiaoJiDeclinedNoDraw() {
        GameEngine e = oneSkill(70031L, Phase.PLAY, 41);
        Player sx = M32CSupport.seat(e, 0);
        M32CSupport.weapon(sx, 51010, "青釭剑", 25, 2, Suit.SPADE);
        e.removeEquipment(sx, EquipSlot.WEAPON, "no_confirm", EquipDest.DISCARD, null);
        assertEquals(0, sx.getHand().size(), "枭姬拒绝不摸牌");
    }

    @Test
    void jieYinCostsTwoHandCardsHealsBothOncePerTurn() {
        GameEngine e = M32CSupport.simple(70032L, Phase.PLAY, List.of(69), 2);
        Player sx = M32CSupport.seat(e, 0);
        Player male = M32CSupport.seat(e, 1);
        sx.setHp(5);
        male.setHp(5);
        Card c1 = M32CSupport.give(sx, 51101, "闪", Suit.DIAMOND, 2);
        Card c2 = M32CSupport.give(sx, 51102, "杀", Suit.CLUB, 7);
        assertTrue(e.triggerActiveSkill(sx.getSeatId(), "jieYin", List.of(male.getSeatId()),
                List.of(c1.getUid(), c2.getUid())));
        assertEquals(6, sx.getHp());
        assertEquals(6, male.getHp());
        assertEquals(0, sx.getHand().size(), "结姻弃 2 张手牌");
        M32CSupport.give(sx, 51103, "闪", Suit.DIAMOND, 4);
        M32CSupport.give(sx, 51104, "杀", Suit.SPADE, 8);
        assertFalse(e.triggerActiveSkill(sx.getSeatId(), "jieYin", List.of(male.getSeatId()), null),
                "结姻限 1 次/回合");
    }

    @Test
    void jieYinRejectsFemaleFullHpAndSelfTarget() {
        GameEngine ef = M32CSupport.game(700330L, Phase.PLAY,
                List.of(List.of(69), List.of(), List.of(), List.of(), List.of()),
                new int[]{2, 1, 2, 1, 1}, null, 8);
        Player sx2 = M32CSupport.seat(ef, 0);
        Player male2 = M32CSupport.seat(ef, 1);
        Player female = M32CSupport.seat(ef, 2);
        female.setHp(4);
        male2.setHp(8);
        M32CSupport.give(sx2, 51110, "闪", Suit.DIAMOND, 2);
        M32CSupport.give(sx2, 51111, "杀", Suit.CLUB, 7);
        assertFalse(ef.triggerActiveSkill(sx2.getSeatId(), "jieYin", List.of(female.getSeatId()), null),
                "结姻目标不能为女性");
        assertFalse(ef.triggerActiveSkill(sx2.getSeatId(), "jieYin", List.of(male2.getSeatId()), null),
                "结姻目标男性满血不可选");
        assertFalse(ef.triggerActiveSkill(sx2.getSeatId(), "jieYin", List.of(sx2.getSeatId()), null),
                "孙尚香不能选自己结姻");
        male2.setHp(6);
        assertTrue(ef.triggerActiveSkill(sx2.getSeatId(), "jieYin", List.of(male2.getSeatId()), null),
                "正常男性受伤目标可结姻");
    }

    @Test
    void jieYinNeedsTwoHandCardsNotEquipAndCapsOwnerAtMaxHp() {
        GameEngine e = M32CSupport.simple(70034L, Phase.PLAY, List.of(69), 2);
        Player sx = M32CSupport.seat(e, 0);
        Player male = M32CSupport.seat(e, 1);
        male.setHp(4);
        M32CSupport.give(sx, 51120, "闪", Suit.DIAMOND, 2);
        M32CSupport.weapon(sx, 51121, "青釭剑", 25, 2, Suit.SPADE);
        assertFalse(e.triggerActiveSkill(sx.getSeatId(), "jieYin", List.of(male.getSeatId()), null),
                "仅 1 张手牌+装备槽 1 件装备不够 2 张手牌代价（装备槽牌不可作结姻代价）");
        M32CSupport.give(sx, 51122, "杀", Suit.CLUB, 5);
        assertTrue(e.triggerActiveSkill(sx.getSeatId(), "jieYin", List.of(male.getSeatId()), null));
        assertEquals(8, sx.getHp(), "孙尚香满血发动只回目标，自身不超上限");
        assertEquals(5, male.getHp());
    }
}
