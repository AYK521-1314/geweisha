package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.sgsreplica.core.sgs.skill.B2P02TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2 第 2 包 cid 75~85（界曹操~界华雄）逐将单测。 */
class B2Pack2Heroes75to85Test {
    private static void emitPhase(GameEngine e, Phase ph, Player actor) {
        e.getSkillEngine().emit(TriggerTiming.PHASE_START,
                new SkillContext(e, TriggerTiming.PHASE_START).setActor(actor).setTarget(actor).setPhase(ph));
    }

    // ---------- 75 界曹操 ----------
    @Test
    void jianXiongJieDrawsOneAndGainsDamageCardTogether() {
        GameEngine e = scene(75, 7501L);
        Player o = p(e, 1), s = p(e, 2);
        o.setHp(o.getMaxHp());
        Card damageSha = c(301, "杀", Suit.HEART, 7);
        e.getState().getDiscardPile().add(damageSha);
        int handBefore = o.getHand().size();
        int hpBefore = o.getHp();
        e.dealDamage(o, s, 1, "normal", damageSha);
        assertEquals(hpBefore - 1, o.getHp());
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 301), "获得造成伤害的牌");
        assertEquals(handBefore + 2, o.getHand().size(), "摸 1 + 拿伤害牌 1 共 +2（FAQ 不可只拿不摸）");
        assertTrue(e.getState().getDiscardPile().stream().noneMatch(c -> c.getUid() == 301));
    }

    @Test
    void jianXiongJieDeclineConfirmDoesNothingAndOnlyWhenVictim() {
        GameEngine e = scene(75, 7502L);
        Player o = p(e, 1), s = p(e, 2);
        e.setController(1, (st, req) -> "b2_jianxiong".equals(req.getContext().get("purpose"))
                ? RequestDecision.pass() : defaultDecision(req));
        Card damageSha = c(301, "杀", Suit.HEART, 7);
        e.getState().getDiscardPile().add(damageSha);
        int handBefore = o.getHand().size();
        e.dealDamage(o, s, 1, "normal", damageSha);
        assertEquals(handBefore, o.getHand().size(), "拒绝发动则不摸也不拿");
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == 301));
        // 曹操作为来源伤害别人不触发
        e.setController(1, (st, req) -> defaultDecision(req));
        e.dealDamage(s, o, 1, "normal", c(302, "杀", Suit.CLUB, 5));
        assertEquals(handBefore, o.getHand().size());
    }

    @Test
    void pack75HasHuJiaLordSkillRegistered() {
        assertTrue(GeneralSkillFactory.supports(43));
        assertTrue(GeneralSkillFactory.create(43).tags().contains(SkillTag.LORD_ONLY));
        assertEquals(List.of(717, 43), hero(75).getSkillIds());
    }

    // ---------- 76 界司马懿 ----------
    @Test
    void fanKuiJieTwoDamagePointsTakesTwoCardsSequentially() {
        GameEngine e = scene(76, 7601L);
        Player o = p(e, 1), s = p(e, 2);
        o.setMaxHp(6);
        o.setHp(6);
        s.getHand().clear();
        s.getHand().addAll(List.of(c(201, "杀", Suit.HEART, 3), c(202, "桃", Suit.DIAMOND, 4)));
        int srcPoolBefore = e.cardsInHandAndEquip(s).size();
        int ownHandBefore = o.getHand().size();
        e.dealDamage(o, s, 2, "normal", c(301, "决斗", Suit.SPADE, 1));
        assertEquals(4, o.getHp());
        assertEquals(srcPoolBefore - 2, e.cardsInHandAndEquip(s).size(), "受 2 点伤害获得来源 2 张牌（每点 1 张）");
        assertEquals(ownHandBefore + 2, o.getHand().size());
    }

    @Test
    void guiCaiJieCanUseEquippedCardToReplaceJudgeCard() {
        GameEngine e = scene(76, 7602L);
        Player o = p(e, 1), judgeOwner = p(e, 3);
        o.getHand().clear();
        Card equipCard = eq(110, "红色武器", Suit.HEART, 9, EquipSlot.WEAPON);
        o.equip(equipCard, EquipSlot.WEAPON, 2);
        e.getSkillEngine().syncEquipmentSkills();
        putTop(e, c(901, "杀", Suit.SPADE, 5));
        script(e, 1, map("b2_guicai_card", RequestDecision.ofCard(110)));
        JudgeRunner.Result r = e.runSkillJudge(judgeOwner, c(950, "乐不思蜀", Suit.HEART, 6),
                "test_lebu", (flip, o1) -> flip != null && flip.isRed());
        assertTrue(r.replaced(), "判定被改判替换");
        assertEquals(110, r.effectiveFlipped().getUid(), "生效判定牌换成司马懿打出的装备牌");
        assertTrue(r.success(), "替换后红桃判定成功");
        assertTrue(o.getEquipment(EquipSlot.WEAPON).isEmpty(), "装备区被打出牌已离槽");
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == 110));
    }

    @Test
    void fanKuiJieCannotGainFromJudgeAreaOnlySource() {
        GameEngine e = scene(76, 7603L);
        Player o = p(e, 1), s = p(e, 2);
        o.setMaxHp(6);
        o.setHp(6);
        s.getHand().clear();
        s.getJudgeArea().add(c(211, "乐不思蜀", Suit.HEART, 6));
        int handBefore = o.getHand().size();
        e.dealDamage(o, s, 1, "normal", c(301, "杀", Suit.CLUB, 3));
        assertEquals(handBefore, o.getHand().size(), "FAQ：反馈不能获得对方判定区的牌");
        assertEquals(1, s.getJudgeArea().size());
    }

    // ---------- 77 界夏侯惇 ----------
    @Test
    void gangLieJieRedRetaliatesSourceOneDamage() {
        GameEngine e = scene(77, 7701L);
        Player o = p(e, 1), s = p(e, 2);
        o.setMaxHp(6);
        o.setHp(6);
        s.setHp(s.getMaxHp());
        putTop(e, c(901, "杀", Suit.HEART, 5));
        int srcHpBefore = s.getHp();
        e.dealDamage(o, s, 1, "normal", c(101, "杀", Suit.CLUB, 3));
        assertEquals(5, o.getHp());
        assertEquals(srcHpBefore - 1, s.getHp(), "判定红对伤害来源造成 1 点伤害");
    }

    @Test
    void gangLieJieBlackDiscardsSourceCardOrNothingWhenEmpty() {
        GameEngine e = scene(77, 7702L);
        Player o = p(e, 1), s = p(e, 2);
        o.setMaxHp(6);
        o.setHp(6);
        s.getHand().add(c(201, "闪", Suit.HEART, 2));
        int sHpBefore = s.getHp();
        putTop(e, c(901, "杀", Suit.SPADE, 5));
        e.dealDamage(o, s, 1, "normal", c(101, "杀", Suit.CLUB, 3));
        assertEquals(0, s.getHand().size(), "判定黑弃伤害来源 1 张牌");
        assertEquals(sHpBefore, s.getHp(), "黑色分支不对来源造成伤害");

        GameEngine e2 = scene(77, 7703L);
        Player o2 = p(e2, 1), s2 = p(e2, 2);
        o2.setMaxHp(6);
        o2.setHp(6);
        s2.getHand().clear();
        int s2HpBefore = s2.getHp();
        putTop(e2, c(901, "杀", Suit.SPADE, 5));
        e2.dealDamage(o2, s2, 1, "normal", c(101, "杀", Suit.CLUB, 3));
        assertEquals(s2HpBefore, s2.getHp(), "FAQ：来源无牌时黑色刚烈什么都不发生");
    }

    @Test
    void qingJianOutsideDrawPhaseGivesAndBoostsCurrentTurnPlayerLimit() {
        GameEngine e = scene(77, 7704L);
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        Player o = p(e, 1), curTurn = p(e, 2), receiver = p(e, 3);
        Card a = c(901, "杀", Suit.HEART, 3), b = c(902, "杀", Suit.CLUB, 4);
        o.getHand().addAll(List.of(a, b));
        int curLimitBefore = e.getHandLimit(curTurn);
        int ownLimitBefore = e.getHandLimit(o);
        e.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if ("b2_qingjian".equals(p0)) {
                return RequestDecision.ofCard(req.getCandidates().isEmpty() ? a.getUid() : req
                    .getCandidates().get(0).getUid());
            }
            if ("b2_qingjian_cards".equals(p0)) {
                return RequestDecision.ofCards(List.of(901, 902), List.of());
            }
            if ("b2_qingjian_target".equals(p0)) {
                return new RequestDecision(List.of(), List.of(3), "3");
            }
            return defaultDecision(req);
        });
        e.drawCards(o, 1);
        assertTrue(receiver.getHand().stream().anyMatch(c -> c.getUid() == 901)
                && receiver.getHand().stream().anyMatch(c -> c.getUid() == 902), "两张牌交给目标角色");
        assertEquals(curLimitBefore + 1, e.getHandLimit(curTurn), "当前回合角色（非夏侯惇）手牌上限按 1 种类别 +1");
        assertEquals(ownLimitBefore, e.getHandLimit(o), "夏侯惇自己手牌上限不变");
        assertEquals(1, e.getState().getGlobalMark("tm:b2QjUsed:1"));
    }

    // ---------- 78 界张辽 ----------
    @Test
    void tuXiJieTwoTargetsStealsTwoAndSkipsBothDraws() {
        GameEngine e = scene(78, 7801L);
        e.getState().setPhase(Phase.DRAW);
        Player o = p(e, 1), t2 = p(e, 2), t3 = p(e, 3);
        t2.getHand().add(c(201, "杀", Suit.HEART, 3));
        t3.getHand().add(c(202, "桃", Suit.DIAMOND, 4));
        script(e, 1, map("b2_tuxi_seats", new RequestDecision(List.of(), List.of(2, 3), "ok")));
        List<Card> drawn = e.drawCards(o, 2);
        assertEquals(0, drawn.size(), "少摸 2 张（实际摸牌堆抽 0 张）");
        assertEquals(2, o.getHand().size(), "手牌为偷来的 2 张");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 201)
                && o.getHand().stream().anyMatch(c -> c.getUid() == 202));
        assertTrue(t2.getHand().isEmpty() && t3.getHand().isEmpty());
    }

    @Test
    void tuXiJieOneTargetStealsOneDrawsOneLess() {
        GameEngine e = scene(78, 7802L);
        e.getState().setPhase(Phase.DRAW);
        Player o = p(e, 1), t2 = p(e, 2);
        t2.getHand().add(c(201, "闪", Suit.DIAMOND, 7));
        script(e, 1, map("b2_tuxi_seats", new RequestDecision(List.of(), List.of(2), "2")));
        List<Card> drawn = e.drawCards(o, 2);
        assertEquals(1, drawn.size(), "只偷 1 名则少摸 1（仍摸 1）");
        assertEquals(2, o.getHand().size());
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 201));
        assertTrue(t2.getHand().isEmpty());
    }

    @Test
    void tuXiJieNotTriggerOutsideDrawPhase() {
        GameEngine e = scene(78, 7803L);
        Player o = p(e, 1), t2 = p(e, 2);
        t2.getHand().add(c(201, "杀", Suit.HEART, 3));
        List<Card> drawn = e.drawCards(o, 2);
        assertEquals(2, drawn.size());
        assertEquals(1, t2.getHand().size(), "出牌阶段摸牌不触发突袭");
    }

    // ---------- 79 界许褚 ----------
    @Test
    void luoYiJieGainsBasicWeaponDuelAndBuffsShaDamage() {
        GameEngine e = scene(79, 7901L);
        Player o = p(e, 1), victim = p(e, 2);
        victim.setMaxHp(10);
        victim.setHp(10);
        Card weapon = eq(501, "武器牌", Suit.CLUB, 4, EquipSlot.WEAPON);
        putTop(e, c(500, "杀", Suit.HEART, 6), weapon, c(502, "无中生有", Suit.DIAMOND, 3));
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(o).setTarget(o).setPhase(Phase.DRAW));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 500)
                && o.getHand().stream().anyMatch(c -> c.getUid() == 501), "获得基本牌与武器牌");
        assertTrue(o.getHand().stream().noneMatch(c -> c.getUid() == 502)
                && e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == 502),
                "非基本/武器/决斗的锦囊进入弃牌堆");
        assertTrue(e.getState().getGlobalMark("b2LuoYi:1") > 0);
        int hpBefore = victim.getHp();
        e.dealDamage(victim, o, 1, "normal", c(900, "杀", Suit.CLUB, 2));
        assertEquals(hpBefore - 2, victim.getHp(), "裸衣状态下杀伤害+1");
    }

    @Test
    void luoYiBuffPersistsOverOtherTurnAndClearsOwnNextTurnStart() {
        GameEngine e = scene(79, 7902L);
        Player o = p(e, 1), victim = p(e, 2), other = p(e, 3);
        victim.setMaxHp(20);
        victim.setHp(20);
        putTop(e, c(500, "杀", Suit.HEART, 6), c(502, "闪", Suit.DIAMOND, 3), c(503, "闪", Suit.HEART, 4));
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(o).setTarget(o).setPhase(Phase.DRAW));
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(other).setTarget(other));
        assertTrue(e.getState().getGlobalMark("b2LuoYi:1") > 0, "他人回合开始不清除持续增益");
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(o).setTarget(o));
        assertEquals(0, e.getState().getGlobalMark("b2LuoYi:1"), "许褚下一回合开始清除");
        int hpBefore = victim.getHp();
        e.dealDamage(victim, o, 1, "normal", c(900, "杀", Suit.CLUB, 2));
        assertEquals(hpBefore - 1, victim.getHp(), "清除后恢复普通杀伤害");
    }

    @Test
    void luoYiDeclineHasNoBuffAndNoSkipDrawFlag() {
        GameEngine e = scene(79, 7903L);
        Player o = p(e, 1);
        e.setController(1, (st, req) -> "b2_luoyi".equals(req.getContext().get("purpose"))
                ? RequestDecision.pass() : defaultDecision(req));
        SkillContext ctx = new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(o).setTarget(o).setPhase(Phase.DRAW);
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, ctx);
        assertFalse(ctx.getBoolean("skipDraw"), "拒绝裸衣则正常摸牌");
        assertEquals(0, e.getState().getGlobalMark("b2LuoYi:1"));
    }

    // ---------- 80 界郭嘉 ----------
    @Test
    void tianDuReuseGainsEffectiveJudgeCard() {
        GameEngine e = scene(80, 8001L);
        Player o = p(e, 1);
        JudgeRunner.Result r = e.runSkillJudge(o, c(950, "乐不思蜀", Suit.HEART, 6),
                "tian_du_test", (flip, o1) -> false);
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == r.effectiveFlipped().getUid()),
                "天妒获得最终生效判定牌");
    }

    @Test
    void yiJiJieTwoDamagePointsDrawTwoEachAndDistributeCards() {
        GameEngine e = scene(80, 8002L);
        Player o = p(e, 1), s = p(e, 4);
        o.setMaxHp(6);
        o.setHp(6);
        o.getHand().clear();
        e.dealDamage(o, s, 2, "normal", c(900, "杀", Suit.CLUB, 4));
        assertEquals(4, o.getHp(), "受 2 点伤害扣 2 血并脱离濒死");
        // 精确核对：每次摸 2（共摸 4），默认选项每轮给出 1 张（共给出 2 张）→ 自己净 +2、他人净 +2
        assertEquals(2, o.getHand().size(), "两次遗计各摸 2 给 1 → 自己净增 2");
        assertEquals(2, othersHandSum(e, 1), "给出的 2 张牌进入其他角色手中");
    }

    @Test
    void yiJiJieDeclineOrDyingDoesNotTrigger() {
        GameEngine e = scene(80, 8003L);
        Player o = p(e, 1), s = p(e, 4);
        o.setMaxHp(6);
        o.setHp(6);
        e.setController(1, (st, req) -> "b2_yiji".equals(req.getContext().get("purpose"))
                ? RequestDecision.pass() : defaultDecision(req));
        e.dealDamage(o, s, 1, "normal", c(900, "杀", Suit.CLUB, 4));
        assertEquals(0, o.getHand().size(), "拒绝遗计不摸牌");
    }

    private static int othersHandSum(GameEngine e, int selfSeat) {
        int s = 0;
        for (Player p : e.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != selfSeat) {
                s += p.getHand().size();
            }
        }
        return s;
    }

    // ---------- 81 界甄姬 ----------
    @Test
    void luoShenJieBlackChainGainsCardsAndExemptsHandLimitThisTurn() {
        GameEngine e = scene(81, 8101L);
        Player o = p(e, 1);
        Card b1 = c(901, "杀", Suit.SPADE, 5), b2 = c(902, "杀", Suit.CLUB, 9), r = c(903, "杀", Suit.HEART, 7);
        putTop(e, b1, b2, r);
        emitPhase(e, Phase.PREPARE, o);
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 901)
                && o.getHand().stream().anyMatch(c -> c.getUid() == 902), "连续两张黑色判定牌归甄姬");
        assertEquals(2, o.getHand().size(), "红色出现后停止且红色牌不入甄姬手牌");
        assertEquals(0, e.countHandCardsForLimit(o), "本回合洛神获得的牌不计入手牌上限");
        e.getSkillEngine().onTurnEnded(o);
        assertEquals(2, e.countHandCardsForLimit(o), "下一回合恢复正常计入手牌上限");
    }

    @Test
    void luoShenJieRedFirstStopsImmediately() {
        GameEngine e = scene(81, 8102L);
        Player o = p(e, 1);
        putTop(e, c(901, "杀", Suit.HEART, 5), c(902, "杀", Suit.SPADE, 9));
        emitPhase(e, Phase.PREPARE, o);
        assertEquals(0, o.getHand().size(), "首张判定红即不获得不重复");
    }

    @Test
    void qingGuoReuseHandBlackAsShanOnlyRuleMetadata() {
        GameEngine e = scene(81, 8103L);
        Player o = p(e, 1);
        o.getHand().add(c(101, "杀", Suit.SPADE, 5));
        List<ConversionRule> rules = e.getSkillEngine().queryConversionRules(o, Card.SPELL_SHAN, "sha_shan");
        ConversionRule qg = rules.stream().filter(r -> r.getSkillId() == 46).findFirst().orElseThrow();
        assertFalse(qg.isAllowEquip(), "FAQ：倾国只能用手牌区牌（装备槽不可），手牌区黑装备仍可");
        assertEquals("black", qg.getRequiredColor());
    }

    // ---------- 82 界华佗 ----------
    @Test
    void jiJiuReuseRedAsTaoOnlyOutsideOwnTurn() {
        GameEngine e = scene(82, 8201L);
        Player o = p(e, 1);
        o.getHand().add(c(101, "杀", Suit.HEART, 5));
        e.getState().setCurrentPlayerIndex(1);
        List<ConversionRule> outTurn = e.getSkillEngine().queryConversionRules(o, Card.SPELL_TAO, "dying");
        assertTrue(outTurn.stream().anyMatch(r -> r.getSkillId() == 64), "回合外急救可提供桃转化");
        e.getState().setCurrentPlayerIndex(0);
        List<ConversionRule> inTurn = e.getSkillEngine().queryConversionRules(o, Card.SPELL_TAO, "dying");
        assertTrue(inTurn.stream().noneMatch(r -> r.getSkillId() == 64), "FAQ：华佗自己的回合内不能急救");
    }

    @Test
    void qingNangJieRedChainRepeatsAcrossDifferentTargetsAndHealsThree() {
        GameEngine e = scene(82, 8202L);
        Player o = p(e, 1), t2 = p(e, 2), t3 = p(e, 3);
        o.setHp(1);
        t2.setHp(2);
        t3.setHp(2);
        o.getHand().addAll(List.of(c(101, "杀", Suit.HEART, 3), c(102, "闪", Suit.DIAMOND, 4),
                c(103, "杀", Suit.SPADE, 7)));
        int hpSumBefore = o.getHp() + t2.getHp() + t3.getHp() + p(e, 4).getHp() + p(e, 5).getHp();
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_qingnang", List.of(2), List.of(101)));
        int hpSumAfter = o.getHp() + t2.getHp() + t3.getHp() + p(e, 4).getHp() + p(e, 5).getHp();
        assertEquals(3, hpSumAfter - hpSumBefore, "红-红-黑链式发动 3 次各回 1 共回 3 点");
        assertEquals(0, o.getHand().size(), "三张弃置成本全部离手");
        assertEquals(1, e.getState().getGlobalMark("tm:b2QnTgt:1:2"), "首轮指定目标 2 已被记录");
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_qingnang", List.of(), List.of()), "外部本回合不可重复触发同一青囊循环");
    }

    @Test
    void qingNangJieRejectsFullHpOnlyTargetsAndEquipOnlyCost() {
        GameEngine e = scene(82, 8203L);
        Player o = p(e, 1);
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_qingnang", List.of(2), List.of(101)),
                "FAQ：不能对满血角色青囊（此处全部满血）");
        o.getHand().clear();
        Card armor = eq(110, "防具", Suit.HEART, 2, EquipSlot.ARMOR);
        o.equip(armor, EquipSlot.ARMOR, 0);
        t2Hurt(e);
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_qingnang", List.of(2), List.of(110)),
                "青囊只能弃置手牌，不能弃装备区装备");
    }

    private static void t2Hurt(GameEngine e) {
        p(e, 2).setHp(1);
    }

    // ---------- 83 界吕布 ----------
    @Test
    void wuShuangReuseShaNeedsTwoShanAndJuedouTwoSha() {
        GameEngine e = scene(83, 8301L);
        Player o = p(e, 1), t = p(e, 2);
        assertEquals(2, e.getSkillEngine().queryResponseCount(t, o, c(900, "杀", Suit.HEART, 5), "sha_shan", 1));
        assertEquals(2, e.getSkillEngine().queryResponseCount(o, t, c(901, "决斗", Suit.SPADE, 1), "juedou_sha", 1));
    }

    @Test
    void liYuNonEquipGainMakesVictimDrawOne() {
        GameEngine e = scene(83, 8302L);
        Player o = p(e, 1), victim = p(e, 2);
        victim.setHp(victim.getMaxHp());
        victim.getHand().add(c(201, "桃", Suit.HEART, 5));
        e.dealDamage(victim, o, 1, "normal", c(900, "杀", Suit.HEART, 6));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 201), "吕布获得对方区域内的非装备牌");
        assertEquals(1, victim.getHand().size(), "受害者失去 1 后摸回 1 张（新牌来自牌堆）");
        assertTrue(victim.getHand().stream().noneMatch(c -> c.getUid() == 201));
    }

    @Test
    void liYuEquipGainRunsDesignatedVirtualDuelFromLuBu() {
        GameEngine e = scene(83, 8303L);
        Player o = p(e, 1), victim = p(e, 2), y = p(e, 3);
        victim.getHand().clear();
        Card weapon = eq(205, "刀", Suit.CLUB, 5, EquipSlot.WEAPON);
        victim.equip(weapon, EquipSlot.WEAPON, 2);
        e.getSkillEngine().syncEquipmentSkills();
        for (int i = 0; i < 4; i++) {
            o.getHand().add(c(100 + i, "杀", Suit.CLUB, 4 + i));
        }
        y.getHand().add(c(301, "杀", Suit.HEART, 3));
        script(e, 2, map("b2_liyu_duel_target", new RequestDecision(List.of(), List.of(3), "3")));
        int yHpBefore = y.getHp();
        e.dealDamage(victim, o, 1, "normal", c(900, "杀", Suit.HEART, 6));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 205), "获得装备牌 205");
        assertEquals(yHpBefore - 1, y.getHp(), "装备牌触发吕布对 Y 的决斗且 Y 败北扣 1 血");
    }

    // ---------- 84 界貂蝉 ----------
    @Test
    void liJianReuseLimitedOnceVirtualDuelBetweenTwoMales() {
        GameEngine e = scene(84, 8401L);
        Player o = p(e, 1);
        o.getHand().add(c(101, "杀", Suit.HEART, 5));
        p(e, 2).setGenderCountryOverride(1, 2);
        p(e, 3).setGenderCountryOverride(1, 4);
        assertTrue(e.triggerActiveSkill(1, "liJian", List.of(2, 3), List.of(101)));
        o.getHand().add(c(102, "杀", Suit.CLUB, 6));
        assertFalse(e.triggerActiveSkill(1, "liJian", List.of(2, 3), List.of(102)), "离间出牌阶段限一次");
    }

    @Test
    void biYueJieDrawsOneWithHandAndTwoWithEmptyHand() {
        GameEngine e = scene(84, 8402L);
        Player o = p(e, 1);
        o.getHand().add(c(101, "杀", Suit.HEART, 5));
        emitPhase(e, Phase.END, o);
        assertEquals(2, o.getHand().size(), "有手牌结束阶段闭月摸 1");

        GameEngine e2 = scene(84, 8403L);
        Player o2 = p(e2, 1);
        o2.getHand().clear();
        emitPhase(e2, Phase.END, o2);
        assertEquals(2, o2.getHand().size(), "无手牌结束阶段闭月改摸 2");
    }

    @Test
    void biYueJieCanDeclineByControllerPass() {
        GameEngine e = scene(84, 8404L);
        Player o = p(e, 1);
        o.getHand().clear();
        e.setController(1, (st, req) -> "b2_biyue".equals(req.getContext().get("purpose"))
                ? RequestDecision.pass() : defaultDecision(req));
        emitPhase(e, Phase.END, o);
        assertEquals(0, o.getHand().size(), "FAQ：可以不发动闭月");
    }

    // ---------- 85 界华雄 ----------
    @Test
    void yaoWuJieRedCardSourceDrawsNonRedOwnerDraws() {
        GameEngine e = scene(85, 8501L);
        Player o = p(e, 1), s = p(e, 2);
        o.setMaxHp(6);
        o.setHp(6);
        s.getHand().clear();
        o.getHand().clear();
        e.dealDamage(o, s, 1, "normal", c(900, "杀", Suit.HEART, 5));
        assertEquals(1, s.getHand().size(), "红色伤害牌让伤害来源摸 1（5.7.2 公告）");
        assertEquals(0, o.getHand().size(), "红色时不给自己摸");
        e.dealDamage(o, s, 1, "normal", c(901, "杀", Suit.SPADE, 5));
        assertEquals(1, o.getHand().size(), "非红色伤害牌让华雄自己摸 1");
        assertEquals(1, s.getHand().size(), "黑色时来源不摸");
        assertTrue(GeneralSkillFactory.create(696).tags().contains(SkillTag.LOCKED));
    }

    @Test
    void yaoWuJieMixedTwoMaterialsCountsNotRed() {
        GameEngine e = scene(85, 8502L);
        Player o = p(e, 1), s = p(e, 2);
        o.setMaxHp(6);
        o.setHp(6);
        o.getHand().clear();
        s.getHand().clear();
        Card redM = c(9001, "杀", Suit.HEART, 5), blackM = c(9002, "闪", Suit.SPADE, 8);
        DamageContext dc = new DamageContext(o, s, 1, "normal", redM, List.of(redM, blackM), false);
        e.dealDamage(dc);
        assertEquals(0, s.getHand().size(), "丈八两材一红一黑不算红牌来源摸");
        assertEquals(1, o.getHand().size(), "非全红则华雄摸 1（FAQ）");
    }

    @Test
    void shiZhanTwoTimesPerTurnLimitAndTargetDuelOwner() {
        GameEngine e = scene(85, 8503L);
        Player o = p(e, 1), t = p(e, 2);
        t.setHp(t.getMaxHp());
        for (int i = 0; i < 6; i++) {
            o.getHand().add(c(100 + i, "杀", Suit.CLUB, 2 + (i % 5)));
        }
        t.getHand().add(c(201, "杀", Suit.HEART, 3));
        int tHp0 = t.getHp();
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_shizhan", List.of(2), List.of()));
        assertEquals(1, e.getState().getGlobalMark("tm:b2ShizhanCnt:1"));
        assertTrue(t.getHp() < tHp0, "对方视为对势斩发动者使用决斗并败北扣血");
        t.getHand().add(c(202, "杀", Suit.HEART, 4));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_shizhan", List.of(2), List.of()));
        assertEquals(2, e.getState().getGlobalMark("tm:b2ShizhanCnt:1"));
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_shizhan", List.of(2), List.of()), "势斩每回合限两次，第三次拒绝");
    }
}
