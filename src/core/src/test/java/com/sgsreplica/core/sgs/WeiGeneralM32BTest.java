package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.DamageContext;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillOrigin;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-2B 魏 7 将（21 个技能槽中的魏将部分）技能单测：正向与边界/否定成对覆盖。 */
class WeiGeneralM32BTest {

    @Test
    void jianXiongGainCard() {
        GameEngine e = GeneralSkillTestSupport.clean(51001L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player cao = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, cao.getSeatId(), 42);
        e.setController(cao.getSeatId(), GeneralSkillTestSupport.confirmPurposes("jianxiong"));
        Card sha = GeneralSkillTestSupport.give(atk, 51001, "杀", Suit.SPADE, 7);
        e.playCard(sha.getUid(), List.of(cao.getSeatId()));
        e.drainResolutionStack();
        assertTrue(cao.getHand().contains(sha), "奸雄获得原杀 Card 实例");
        assertEquals(0, GeneralSkillTestSupport.countInDiscard(e, sha.getUid()), "被拿走的杀不重复留在弃牌堆");
    }

    @Test
    void jianXiongSkipNoCardOrDead() {
        GameEngine e = GeneralSkillTestSupport.clean(51002L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player cao = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, cao.getSeatId(), 42);
        AtomicInteger confirms = new AtomicInteger();
        e.setController(cao.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                confirms.incrementAndGet();
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        e.dealDamage(cao, atk, 1, "normal", null);
        assertEquals(0, confirms.get(), "无来源伤害牌不触发奸雄确认");
        assertEquals(0, cao.getHand().size(), "空手牌未无中生有");

        Card srcCard = Card.of(51009, "杀", Suit.CLUB, 3);
        e.getState().getDiscardPile().add(srcCard);
        cao.setHp(0);
        DamageContext dc = new DamageContext(cao, atk, 1, "normal", srcCard);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(atk).setTarget(cao).setDamage(dc));
        assertEquals(0, confirms.get(), "体力为 0 未脱离濒死不发动奸雄");
        assertTrue(e.getState().getDiscardPile().contains(srcCard), "未拿取伤害牌");
    }

    @Test
    void jianXiongZhangbaTwoMaterialsBothGainedOnce() {
        GameEngine e = GeneralSkillTestSupport.clean(51003L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player cao = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, cao.getSeatId(), 42);
        e.setController(cao.getSeatId(), GeneralSkillTestSupport.confirmPurposes("jianxiong"));
        GeneralSkillTestSupport.weapon(atk, 52000, "丈八蛇矛", 27, 3, Suit.SPADE);
        e.getSkillEngine().syncEquipmentSkills();
        Card m1 = GeneralSkillTestSupport.give(atk, 52001, "桃", Suit.HEART, 3);
        Card m2 = GeneralSkillTestSupport.give(atk, 52002, "闪", Suit.DIAMOND, 5);
        e.playVirtualSha(List.of(m1.getUid(), m2.getUid()), List.of(cao.getSeatId()));
        e.drainResolutionStack();
        assertTrue(cao.getHand().contains(m1) && cao.getHand().contains(m2), "丈八两材料均被奸雄收回");
        assertEquals(0, GeneralSkillTestSupport.countInDiscard(e, m1.getUid()));
        assertEquals(0, GeneralSkillTestSupport.countInDiscard(e, m2.getUid()));
    }

    @Test
    void fanKuiTakeEquipOrHand() {
        GameEngine e = GeneralSkillTestSupport.clean(51004L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player sm = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, sm.getSeatId(), 47);
        Card w = GeneralSkillTestSupport.weapon(atk, 53001, "青釭剑", 25, 2, Suit.SPADE);
        Card hc = GeneralSkillTestSupport.give(atk, 53002, "桃", Suit.HEART, 2);
        int[] chosen = {w.getUid()};
        e.setController(sm.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "fankui".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(chosen[0]);
            }
            return RequestDecision.pass();
        });
        e.dealDamage(sm, atk, 1, "normal", null);
        assertTrue(atk.getEquipment(EquipSlot.WEAPON).isEmpty(), "反馈可拿装备区武器");
        assertTrue(sm.getHand().stream().anyMatch(c -> c.getUid() == w.getUid()), "装备进入司马懿手牌");
        chosen[0] = hc.getUid();
        e.dealDamage(sm, atk, 1, "normal", null);
        assertFalse(atk.getHand().contains(hc), "来源手牌被拿走");
        assertTrue(sm.getHand().contains(hc), "反馈手牌路径也生效");
    }

    @Test
    void fanKuiSkipEmptySource() {
        GameEngine e = GeneralSkillTestSupport.clean(51005L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player sm = GeneralSkillTestSupport.other(atk, e);
        Player third = GeneralSkillTestSupport.other(sm, e);
        GeneralSkillTestSupport.attach(e, sm.getSeatId(), 47);
        AtomicInteger confirms = new AtomicInteger();
        e.setController(sm.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                confirms.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        e.dealDamage(sm, atk, 1, "normal", null);
        assertEquals(0, confirms.get(), "来源无手牌无装备不可发动反馈");
        GeneralSkillTestSupport.give(atk, 53010, "桃", Suit.HEART, 4);
        e.dealDamage(third, atk, 1, "normal", null);
        assertEquals(0, confirms.get(), "他人受伤不触发司马懿反馈");
    }

    @Test
    void gangLieDiscardOrDamage() {
        GameEngine e = GeneralSkillTestSupport.clean(51006L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player xl = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, xl.getSeatId(), 49);
        e.setController(xl.getSeatId(), GeneralSkillTestSupport.confirmPurposes("ganglie"));
        Card c1 = GeneralSkillTestSupport.give(atk, 54001, "闪", Suit.DIAMOND, 2);
        Card c2 = GeneralSkillTestSupport.give(atk, 54002, "桃", Suit.HEART, 5);
        GeneralSkillTestSupport.give(atk, 54003, "闪", Suit.CLUB, 8);
        List<Integer> dropUids = List.of(c1.getUid(), c2.getUid());
        e.setController(atk.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "ganglie".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(dropUids, List.of(), "ganglie_discard");
            }
            return RequestDecision.pass();
        });
        GeneralSkillTestSupport.putJudgeSequence(e,
                Card.of(54901, "判定", Suit.SPADE, 9));
        long flipsBefore = GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        e.dealDamage(xl, atk, 1, "normal", Card.of(54910, "杀", Suit.SPADE, 7));
        assertEquals(1, atk.getHand().size(), "来源选择弃置 2 张手牌后只剩 1 张");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, c1.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, c2.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP) - flipsBefore);

        int atkHp = atk.getHp();
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(54902, "判定", Suit.CLUB, 11));
        e.dealDamage(xl, atk, 1, "normal", null);
        assertEquals(atkHp - 1, atk.getHp(), "手牌不足 2 张只能受到 1 点刚烈伤害");
    }

    @Test
    void gangLieHeartMiss() {
        GameEngine e = GeneralSkillTestSupport.clean(51007L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player xl = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, xl.getSeatId(), 49);
        e.setController(xl.getSeatId(), GeneralSkillTestSupport.confirmPurposes("ganglie"));
        GeneralSkillTestSupport.give(atk, 54011, "闪", Suit.DIAMOND, 2);
        GeneralSkillTestSupport.give(atk, 54012, "桃", Suit.HEART, 5);
        int hpBefore = atk.getHp();
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(54903, "判定", Suit.HEART, 1));
        e.dealDamage(xl, atk, 1, "normal", null);
        assertEquals(hpBefore, atk.getHp(), "红桃判定刚烈不生效");
        assertEquals(2, atk.getHand().size(), "来源不弃手牌");
        assertEquals(7, xl.getHp(), "夏侯惇仅受最初 1 伤，刚烈红桃未造成额外伤害");
    }

    @Test
    void tuXiStealSkipDraw() {
        GameEngine e = GeneralSkillTestSupport.clean(51008L, Phase.PLAY);
        Player zl = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, zl.getSeatId(), 44);
        e.setController(zl.getSeatId(), GeneralSkillTestSupport.confirmPurposes("tuxi"));
        for (Player p : e.getState().getSeats()) {
            if (p != zl) {
                GeneralSkillTestSupport.give(p, 54100 + p.getSeatId(), "桃", Suit.HEART, 4);
            }
        }
        SkillContext ctx = new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(zl).setTarget(zl).setPhase(Phase.DRAW);
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, ctx);
        assertTrue(ctx.getBoolean("skipDraw"), "突袭成功后放弃摸牌 skipDraw=true");
        assertEquals(2, zl.getHand().size(), "从至多两名角色各拿 1 张手牌");
        int lostOthers = 0;
        for (Player p : e.getState().getSeats()) {
            if (p != zl && p.getHand().isEmpty()) {
                lostOthers++;
            }
        }
        assertEquals(2, lostOthers, "恰有两名目标各失去 1 张手牌");
    }

    @Test
    void tuXiNoTargetNoSkip() {
        GameEngine e = GeneralSkillTestSupport.clean(51009L, Phase.PLAY);
        Player zl = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, zl.getSeatId(), 44);
        e.setController(zl.getSeatId(), GeneralSkillTestSupport.confirmPurposes("tuxi"));
        SkillContext ctx = new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(zl).setTarget(zl).setPhase(Phase.DRAW);
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, ctx);
        assertFalse(ctx.getBoolean("skipDraw"), "全场无人有手牌不能发动突袭");
        assertEquals(0, zl.getHand().size());

        Player otherTurn = GeneralSkillTestSupport.other(zl, e);
        GeneralSkillTestSupport.give(otherTurn, 54120, "桃", Suit.HEART, 2);
        SkillContext otherCtx = new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(otherTurn).setTarget(otherTurn).setPhase(Phase.DRAW);
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, otherCtx);
        assertFalse(otherCtx.getBoolean("skipDraw"), "他人摸牌阶段不触发张辽突袭");
        assertEquals(1, otherTurn.getHand().size(), "他人手牌不被偷");
    }

    @Test
    void luoYiDrawMinusBonusDamage() {
        GameEngine e = GeneralSkillTestSupport.clean(51010L, Phase.PLAY);
        Player xu = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, xu.getSeatId(), 50);
        e.setController(xu.getSeatId(), GeneralSkillTestSupport.confirmPurposes("luoyi"));
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(xu).setTarget(xu).setPhase(Phase.DRAW));
        List<Card> drawn = e.drawCards(xu, 2);
        assertEquals(1, drawn.size(), "裸衣摸牌数减 1（2 变 1）");
        Card sha = GeneralSkillTestSupport.give(xu, 55001, "杀", Suit.SPADE, 6);
        Player target = GeneralSkillTestSupport.other(xu, e);
        int hpBefore = target.getHp();
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        e.drainResolutionStack();
        assertEquals(hpBefore - 2, target.getHp(), "裸衣杀伤害 +1（基础 1 + 裸衣 1 = 2）");
    }

    @Test
    void luoYiTurnResetNoSelfDuelBonus() {
        GameEngine e = GeneralSkillTestSupport.clean(51011L, Phase.PLAY);
        Player xu = GeneralSkillTestSupport.current(e);
        Player enemy = GeneralSkillTestSupport.other(xu, e);
        GeneralSkillTestSupport.attach(e, xu.getSeatId(), 50);
        e.setController(xu.getSeatId(), GeneralSkillTestSupport.confirmPurposes("luoyi"));
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(xu).setTarget(xu).setPhase(Phase.DRAW));

        // 决斗失败：敌方作为来源对许褚造成的伤不加成
        Card duel = Card.of(55010, "决斗", Suit.SPADE, 1);
        int hpBefore = xu.getHp();
        e.dealDamage(xu, enemy, 1, "normal", duel);
        assertEquals(hpBefore - 1, xu.getHp(), "决斗失败受到对方伤害不加裸衣");

        // 回合切换后标记清除，杀伤害恢复 +0
        e.getSkillEngine().onTurnStarted(xu);
        Card sha = Card.of(55011, "杀", Suit.SPADE, 8);
        int enemyHp = enemy.getHp();
        e.dealDamage(enemy, xu, 1, "normal", sha);
        assertEquals(enemyHp - 1, enemy.getHp(), "turn 标记回合结束清理后不再加伤");

        // 他人摸牌阶段不触发许褚裸衣
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(enemy).setTarget(enemy).setPhase(Phase.DRAW));
        assertEquals(2, e.drawCards(enemy, 2).size(), "他人正常摸 2 张");
        assertEquals(2, enemy.getHand().size(), "他人摸牌不受裸衣干扰");
    }

    @Test
    void tianDuGainEffectiveAfterReplace() {
        GameEngine e = GeneralSkillTestSupport.clean(51012L, Phase.PLAY);
        Player gj = GeneralSkillTestSupport.current(e);
        Player sm = GeneralSkillTestSupport.other(gj, e);
        GeneralSkillTestSupport.attach(e, gj.getSeatId(), 51);
        GeneralSkillTestSupport.attach(e, sm.getSeatId(), 48);
        Card redRep = GeneralSkillTestSupport.give(sm, 56001, "桃", Suit.HEART, 6);
        e.setController(gj.getSeatId(), GeneralSkillTestSupport.confirmPurposes("tiandu"));
        e.setController(sm.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM
                    && "guicai".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS) {
                return RequestDecision.ofCard(redRep.getUid());
            }
            return RequestDecision.pass();
        });
        Card blackInit = Card.of(56002, "判定牌", Suit.SPADE, 7);
        GeneralSkillTestSupport.putJudgeSequence(e, blackInit);
        long flips = GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        var res = e.runSkillJudge(gj, null, "tiandu_test", (c, p) -> c.isBlack());
        assertTrue(res.replaced(), "鬼才已改判");
        assertEquals(redRep.getUid(), res.effectiveFlipped().getUid());
        assertTrue(gj.getHand().contains(redRep), "天妒拿改判后生效的牌");
        assertFalse(gj.getHand().contains(blackInit), "不拿最初翻出的牌");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, blackInit.getUid()), "原判定牌入弃牌堆一次");
        assertEquals(0, GeneralSkillTestSupport.countInDiscard(e, redRep.getUid()), "改后牌已被天妒收走");
        assertEquals(1, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP) - flips, "全程只翻 1 次牌");
    }

    @Test
    void tianDuSkipOtherOwnerJudge() {
        GameEngine e = GeneralSkillTestSupport.clean(51013L, Phase.PLAY);
        Player gj = GeneralSkillTestSupport.current(e);
        Player otherOwner = GeneralSkillTestSupport.other(gj, e);
        GeneralSkillTestSupport.attach(e, gj.getSeatId(), 51);
        AtomicInteger confirms = new AtomicInteger();
        e.setController(gj.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                confirms.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        e.runSkillJudge(otherOwner, null, "other_judge", (c, p) -> true);
        assertEquals(0, confirms.get(), "他人判定的牌不触发郭嘉天妒");
        e.runSkillJudge(gj, null, "self_judge", (c, p) -> true);
        assertEquals(1, confirms.get(), "自己判定询问 1 次");
        assertEquals(0, gj.getHand().size(), "放弃天妒则不获得牌");
        assertEquals(2L, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP), "两次判定各翻 1 次");
    }

    @Test
    void yiJiPerDamagePointDistribute() {
        GameEngine e = GeneralSkillTestSupport.clean(51014L, Phase.PLAY);
        Player gj = GeneralSkillTestSupport.current(e);
        Player atk = GeneralSkillTestSupport.other(gj, e);
        GeneralSkillTestSupport.attach(e, gj.getSeatId(), 52);
        e.setController(gj.getSeatId(), GeneralSkillTestSupport.confirmPurposes("yiji"));
        List<Integer> top4 = e.peekDrawPileTop(4).stream().map(Card::getUid).toList();
        e.dealDamage(gj, atk, 2, "normal", null);
        int holdersOfTop4 = 0;
        for (Player p : e.getState().getSeats()) {
            for (Card c : p.getHand()) {
                if (top4.contains(c.getUid())) {
                    holdersOfTop4++;
                }
            }
        }
        assertEquals(4, holdersOfTop4, "受 2 点伤害分 2 次共分配 4 张牌到角色手牌");
        assertTrue(gj.getHand().stream().anyMatch(c -> top4.contains(c.getUid())), "部分牌分配给郭嘉自己");
        for (Integer uid : top4) {
            assertEquals(0, GeneralSkillTestSupport.countInDiscard(e, uid), "分配牌不入弃牌堆 uid=" + uid);
        }
    }

    @Test
    void yiJiSkipWhenDeadNoDraw() {
        GameEngine e = GeneralSkillTestSupport.clean(51015L, Phase.PLAY);
        Player gj = GeneralSkillTestSupport.current(e);
        Player atk = GeneralSkillTestSupport.other(gj, e);
        GeneralSkillTestSupport.attach(e, gj.getSeatId(), 52);
        AtomicInteger confirms = new AtomicInteger();
        e.setController(gj.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                confirms.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        int pileBefore = e.getState().getDrawPile().size();
        gj.setHp(0);
        DamageContext dc = new DamageContext(gj, atk, 1, "normal", null);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(atk).setTarget(gj).setDamage(dc));
        assertEquals(0, confirms.get(), "体力 0 濒死中不询问遗计");
        assertEquals(pileBefore, e.getState().getDrawPile().size(), "未摸走牌堆顶两张牌");
    }

    @Test
    void qingGuoBlackHandShan() {
        GameEngine e = GeneralSkillTestSupport.clean(51016L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player zb = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, zb.getSeatId(), 46);
        e.setController(zb.getSeatId(), (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.endsWith("_convert") && !req.getCandidates().isEmpty()) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "convert");
            }
            return RequestDecision.pass();
        });
        Card black = GeneralSkillTestSupport.give(zb, 57001, "杀", Suit.SPADE, 5);
        assertTrue(e.queryConvertibleMaterials(zb, Card.SPELL_SHAN, "sha_shan").contains(black),
                "黑色手牌可当闪");
        Card atkSha = GeneralSkillTestSupport.give(atk, 57002, "杀", Suit.SPADE, 9);
        e.playCard(atkSha.getUid(), List.of(zb.getSeatId()));
        e.drainResolutionStack();
        assertEquals(8, zb.getHp(), "倾国黑牌当闪成功抵消杀");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, black.getUid()));
        assertEquals(Suit.SPADE, black.getSuit());
    }

    @Test
    void qingGuoBlackEquipNotAllowed() {
        GameEngine e = GeneralSkillTestSupport.clean(51017L, Phase.PLAY);
        Player zb = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, zb.getSeatId(), 46);
        Card bw = GeneralSkillTestSupport.weapon(zb, 57010, "青釭剑", 25, 2, Suit.SPADE);
        assertTrue(e.queryConvertibleMaterials(zb, Card.SPELL_SHAN, "sha_shan").isEmpty(),
                "装备区黑色装备不能倾国当闪");
        GeneralSkillTestSupport.give(zb, 57011, "桃", Suit.HEART, 3);
        assertTrue(e.queryConvertibleMaterials(zb, Card.SPELL_SHAN, "sha_shan").isEmpty(),
                "红色手牌不能倾国当闪");
        for (var rule : e.getSkillEngine().queryConversionRules(zb, Card.SPELL_SHAN, "play")) {
            if (rule.getSkillId() == 46) {
                assertFalse(rule.isAllowEquip(), "倾国规则 allowEquip=false");
            }
        }
        assertNotContainsUid(bw, e, zb);
    }

    private static void assertNotContainsUid(Card card, GameEngine e, Player p) {
        assertTrue(e.queryConvertibleMaterials(p, Card.SPELL_SHAN, "sha_shan").stream()
                .noneMatch(c -> c.getUid() == card.getUid()));
    }

    @Test
    void luoShenCollectEffectiveBlacks() {
        GameEngine e = GeneralSkillTestSupport.clean(51018L, Phase.PREPARE);
        Player zb = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, zb.getSeatId(), 45);
        e.setController(zb.getSeatId(), GeneralSkillTestSupport.confirmPurposes("luoshen"));
        Card b1 = Card.of(58001, "判1", Suit.SPADE, 4);
        Card b2 = Card.of(58002, "判2", Suit.CLUB, 9);
        Card r1 = Card.of(58003, "判3", Suit.HEART, 3);
        GeneralSkillTestSupport.putJudgeSequence(e, b1, b2, r1);
        long flips = GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(zb).setTarget(zb).setPhase(Phase.PREPARE));
        assertTrue(zb.getHand().contains(b1) && zb.getHand().contains(b2), "两张黑色生效判定牌收入手牌");
        assertFalse(zb.getHand().contains(r1), "红色判定牌不拿");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, r1.getUid()));
        assertEquals(3, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP) - flips, "黑黑红共判 3 次");
    }

    @Test
    void luoShenFirstRedNoCards() {
        GameEngine e = GeneralSkillTestSupport.clean(51019L, Phase.PREPARE);
        Player zb = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, zb.getSeatId(), 45);
        e.setController(zb.getSeatId(), GeneralSkillTestSupport.confirmPurposes("luoshen"));
        Card r1 = Card.of(58011, "判红", Suit.DIAMOND, 2);
        Card b1 = Card.of(58012, "判黑", Suit.SPADE, 7);
        GeneralSkillTestSupport.putJudgeSequence(e, r1, b1);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(zb).setTarget(zb).setPhase(Phase.PREPARE));
        assertEquals(0, zb.getHand().size(), "首判红则不拿任何牌也不继续判");
        assertEquals(1L, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP));
        assertEquals(0, GeneralSkillTestSupport.countInDiscard(e, b1.getUid()), "后续黑牌未被动翻");
    }

    @Test
    void guiCaiReplacesJudgeCardOnce() {
        GameEngine e = GeneralSkillTestSupport.clean(51020L, Phase.PLAY);
        Player sm = GeneralSkillTestSupport.other(GeneralSkillTestSupport.current(e), e);
        Player judgeOwner = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, sm.getSeatId(), 48);
        Card rep = GeneralSkillTestSupport.give(sm, 59001, "桃", Suit.HEART, 9);
        e.setController(sm.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "guicai_card".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(rep.getUid());
            }
            return RequestDecision.pass();
        });
        Card init = Card.of(59002, "判原", Suit.CLUB, 4);
        GeneralSkillTestSupport.putJudgeSequence(e, init);
        var r = e.runSkillJudge(judgeOwner, null, "guicai_unit", (c, p) -> c.isRed());
        assertTrue(r.success() && r.replaced(), "改判为红色手牌后判定结果为红");
        assertEquals(rep.getUid(), r.effectiveFlipped().getUid());
        assertFalse(sm.getHand().contains(rep), "打出的改判手牌已离开手牌区");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, init.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, rep.getUid()), "无天妒收走时改后牌入弃牌堆一次");
    }

    @Test
    void generalSkillsAutoSyncOnlyMountsGeneralSkillIds() {
        GameEngine e = new GameEngine(GameConfig.standard5(51021L));
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            List<Integer> ids = i == 0 ? List.of(42, 47) : (i == 1 ? List.of(99999) : List.of());
            heroes.add(new Hero(100 + i, "测试将" + i, 4, ids, 1, 1));
        }
        e.initGame(heroes, TestSupport.mixedDeck(120));
        e.getSkillEngine().syncGeneralSkills(e.getState());
        e.getSkillEngine().syncGeneralSkills(e.getState());
        long generalBinds = e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> b.getOrigin() == SkillOrigin.GENERAL).count();
        assertEquals(2, generalBinds, "按 hero.skillIds 幂等挂载 2 个武将技能（99999 未注册不挂）");
    }
}
