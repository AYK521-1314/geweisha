package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.ConversionRule;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** M3-2B P1 五项框架能力单测：定向交牌、观星重排、原实例转化、非伤害失去体力、决斗 RESPONSE_LIMIT。 */
class FrameworkP1M32BTest {

    @Test
    void giveCardsMultiTargetTraceAndThresholdHeal() {
        GameEngine e = M31Support.cleanStackGame(31001L, Phase.PLAY);
        passAll(e);
        Player a = e.getState().getCurrentPlayer();
        Player t1 = other(a, 1, e);
        Player t2 = other(a, 2, e);
        a.getHand().clear();
        Card c1 = M31Support.give(a, 41001, "桃", Suit.HEART, 3);
        Card c2 = M31Support.give(a, 41002, "闪", Suit.DIAMOND, 5);
        Card c3 = M31Support.give(a, 41003, "杀", Suit.SPADE, 7);
        Card c4 = M31Support.give(a, 41004, "杀", Suit.CLUB, 8);
        AtomicInteger lostCalls = new AtomicInteger();
        AtomicInteger gainCalls = new AtomicInteger();
        AtomicInteger giveHookCalls = new AtomicInteger();
        AtomicInteger healAfterGiveCount = new AtomicInteger();
        e.getSkillEngine().registerSkill(a.getSeatId(), new AbstractSkill("give-lost", "lost-a", 997,
                Set.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_LOST) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getActor() == a;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                lostCalls.incrementAndGet();
            }
        });
        e.getSkillEngine().registerSkill(t1.getSeatId(),
                new AbstractSkill("give-gain", "gain-t1", 998, Set.of(SkillTag.TRIGGERED), 20,
                        TriggerTiming.CARD_GAINED) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getTarget() == t1 || t1.getHand().contains(ctx.getCard());
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        if (ctx.getActor() == t1) {
                            gainCalls.incrementAndGet();
                        }
                    }
                });
        e.getSkillEngine().registerSkill(a.getSeatId(),
                new AbstractSkill("give-hook", "交牌后钩子", 31, Set.of(SkillTag.TRIGGERED), 20,
                        TriggerTiming.CARD_GIVE) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getActor() == a && !ctx.getCards().isEmpty();
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        giveHookCalls.incrementAndGet();
                        int total = ctx.getSkillState().addCounter("turn:giveTotal", ctx.getCards().size());
                        if (total >= 2 && ctx.getSkillState().getCounter("turn:healed", 0) == 0) {
                            ctx.getSkillState().setCounter("turn:healed", 1);
                            ctx.getEngine().healPlayer(a, 1);
                            healAfterGiveCount.incrementAndGet();
                        }
                    }
                });
        a.setHp(a.getMaxHp() - 1);
        int hpBefore = a.getHp();
        int n1 = e.giveCards(a, Map.of(t1.getSeatId(), List.of(c1.getUid())), "rende");
        assertEquals(1, n1, "首次给 1 张成功");
        assertEquals(hpBefore, a.getHp(), "仅 1 张未达回复阈值");
        Map<Integer, List<Integer>> multi = new java.util.LinkedHashMap<>();
        multi.put(t2.getSeatId(), List.of(c3.getUid()));
        multi.put(t1.getSeatId(), List.of(c2.getUid()));
        int n2 = e.giveCards(a, multi, "rende");
        assertEquals(2, n2, "第二次给 2 张（跨两名接收者）");
        assertEquals(hpBefore + 1, a.getHp(), "累计首次达到 2 张触发回复 1");
        assertEquals(1, healAfterGiveCount.get());
        assertTrue(t1.getHand().stream().anyMatch(x -> x.getUid() == c1.getUid()));
        assertTrue(t1.getHand().stream().anyMatch(x -> x.getUid() == c2.getUid()));
        assertTrue(t2.getHand().stream().anyMatch(x -> x.getUid() == c3.getUid()));
        assertEquals(2, lostCalls.get(), "两批交牌各触发 1 次批次 CARD_LOST");
        assertEquals(2, gainCalls.get(), "t1 两次收到牌各触发一次批次 CARD_GAINED");
        assertEquals(2, giveHookCalls.get());
        e.giveCards(a, Map.of(t1.getSeatId(), List.of(c4.getUid())), "rende");
        assertEquals(1, healAfterGiveCount.get(), "同阶段累计超过 2 后再次给出不重复回血");
        long giveEvents = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_GIVE).count();
        assertEquals(3L, giveEvents, "CARD_GIVE 事件进事件历史与 trace");
        String stateTrace1 = e.getState().toTraceString();
        assertTrue(stateTrace1.contains("41001") || stateTrace1.contains("桃"), "手牌牌面摘要进 stateTrace");
        // 同种子同样操作序列两次结果全等（可复现）
        GameEngine e2 = buildSameGiveScenario(31001L);
        String stateTrace2 = e2.getState().toTraceString();
        assertEquals(stateTrace1, stateTrace2, "交牌进入 stateTrace 且同种子两次全等");
    }

    private GameEngine buildSameGiveScenario(long seed) {
        GameEngine e = M31Support.cleanStackGame(seed, Phase.PLAY);
        passAll(e);
        Player a = e.getState().getCurrentPlayer();
        Player t1 = other(a, 1, e);
        Player t2 = other(a, 2, e);
        a.getHand().clear();
        Card c1 = M31Support.give(a, 41001, "桃", Suit.HEART, 3);
        Card c2 = M31Support.give(a, 41002, "闪", Suit.DIAMOND, 5);
        Card c3 = M31Support.give(a, 41003, "杀", Suit.SPADE, 7);
        Map<Integer, List<Integer>> first = new java.util.LinkedHashMap<>();
        first.put(t1.getSeatId(), List.of(c1.getUid()));
        e.giveCards(a, first, "rende");
        Map<Integer, List<Integer>> second = new java.util.LinkedHashMap<>();
        second.put(t2.getSeatId(), List.of(c3.getUid()));
        second.put(t1.getSeatId(), List.of(c2.getUid()));
        e.giveCards(a, second, "rende");
        Card c4 = M31Support.give(a, 41004, "杀", Suit.CLUB, 8);
        e.giveCards(a, Map.of(t1.getSeatId(), List.of(c4.getUid())), "rende");
        return e;
    }

    @Test
    void guanXingReorderDeterministicAndBottom() {
        GameEngine e = new GameEngine(GameConfig.standard5(31002L));
        e.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(200));
        passAll(e);
        Player cur = e.getState().getCurrentPlayer();
        List<Card> viewed = e.peekDrawPileTop(5);
        assertEquals(5, viewed.size());
        // 不改动牌堆顺序验证
        List<Card> viewedAgain = e.peekDrawPileTop(5);
        for (int i = 0; i < 5; i++) {
            assertEquals(viewed.get(i).getUid(), viewedAgain.get(i).getUid(), "查看牌堆顶无副作用");
        }
        List<Card> topOrder = List.of(viewed.get(3), viewed.get(0), viewed.get(2));
        List<Card> bottomOrder = List.of(viewed.get(1), viewed.get(4));
        e.reorderDrawPileTop(cur, viewed, topOrder, bottomOrder);
        List<Card> afterTop3 = e.peekDrawPileTop(3);
        assertEquals(topOrder.get(0).getUid(), afterTop3.get(0).getUid(), "观星放回顶首牌成为新堆顶");
        assertEquals(topOrder.get(1).getUid(), afterTop3.get(1).getUid());
        assertEquals(topOrder.get(2).getUid(), afterTop3.get(2).getUid());
        List<Card> snapshot = e.getState().getDrawPile().snapshot();
        assertEquals(bottomOrder.get(0).getUid(), snapshot.get(0).getUid(), "置底牌在牌堆最底端");
        assertEquals(bottomOrder.get(1).getUid(), snapshot.get(1).getUid());
        List<Integer> beforeInvalid = snapshot.stream().map(Card::getUid).toList();
        assertThrows(IllegalArgumentException.class, () -> e.reorderDrawPileTop(cur, viewed,
                List.of(viewed.get(0), viewed.get(0)), List.of(viewed.get(1))));
        assertEquals(beforeInvalid, e.getState().getDrawPile().snapshot().stream()
                .map(Card::getUid).toList(), "非法重排零副作用");

        GameEngine e2 = new GameEngine(GameConfig.standard5(31002L));
        e2.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(200));
        e2.reorderDrawPileTop(cur.getSeatId() == 0 ? null : e2.getState().getCurrentPlayer(),
                e2.peekDrawPileTop(5), topOrderView(e2), bottomOrderView(e2));
        assertEquals(e.getState().getDrawPile().snapshot().stream().map(Card::getUid).toList(),
                e2.getState().getDrawPile().snapshot().stream().map(Card::getUid).toList(),
                "同种子执行相同观星重排后整副牌堆顺序全等（确定性不破坏）");
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_REORDER));
    }

    private List<Card> topOrderView(GameEngine e) {
        List<Card> v = e.peekDrawPileTop(5);
        return List.of(v.get(3), v.get(0), v.get(2));
    }

    private List<Card> bottomOrderView(GameEngine e) {
        List<Card> v = e.peekDrawPileTop(5);
        return List.of(v.get(1), v.get(4));
    }

    @Test
    void conversionPlayKeepsSuitNumberAndMaterials() {
        GameEngine e = M31Support.cleanStackGame(31003L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = other(actor, 1, e);
        target.getHand().clear();
        actor.getHand().clear();
        registerRuleSkill(e, actor.getSeatId(), 33, "wusheng", Card.SPELL_SHA, true, "red", null);
        registerRuleSkill(e, actor.getSeatId(), 37, "longdan_sha", Card.SPELL_SHA, false, null, "shan");

        Card redShan = M31Support.give(actor, 43001, "闪", Suit.HEART, 7);
        assertEquals(1, e.queryConvertibleMaterials(actor, Card.SPELL_SHA, "play").size());
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(redShan.getUid()), List.of(target.getSeatId())));
        int hpBefore = target.getHp();
        e.playConvertedCard(Card.SPELL_SHA, List.of(redShan.getUid()), List.of(target.getSeatId()));
        assertEquals(hpBefore - 1, target.getHp(), "红牌转化为杀命中扣 1 血");
        assertEquals(Suit.HEART, redShan.getSuit(), "原牌实例花色未变");
        assertEquals(7, redShan.getNumber(), "原牌实例点数未变");
        assertEquals(Card.SPELL_SHAN, redShan.getOriginalSpellId(), "原 spellId 保留为闪");
        assertFalse(redShan.hasConvertView(), "结算后原牌视图已清理");
        assertEquals(1, countUidInDiscard(e, redShan.getUid()), "原牌实例只入弃牌堆一次");
        assertTrue(e.getState().getDiscardPile().contains(redShan), "入弃牌堆的是原 Card 实例本身");
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_USE
                && "true".equals(ev.getAttributes().get("converted"))
                && "HEART".equals(ev.getAttributes().get("suit"))
                && "7".equals(ev.getAttributes().get("number"))), "转化杀原花色点数进事件 trace");

        actor.getTurnFlags().setShaUsed(0);
        Card anotherShan = M31Support.give(actor, 43002, "闪", Suit.CLUB, 9);
        int hp2 = target.getHp();
        e.playConvertedCard(Card.SPELL_SHA, List.of(anotherShan.getUid()), List.of(target.getSeatId()));
        assertEquals(hp2 - 1, target.getHp(), "龙胆式闪转杀主动出牌路径同样生效");
        assertEquals(1, countUidInDiscard(e, anotherShan.getUid()));
    }

    @Test
    void conversionResponseShanAndShaOnceDiscard() {
        // A. 龙胆杀当闪响应杀
        GameEngine e = M31Support.cleanStackGame(31004L, Phase.PLAY);
        passAll(e);
        Player attacker = e.getState().getCurrentPlayer();
        Player defender = other(attacker, 1, e);
        attacker.getHand().clear();
        defender.getHand().clear();
        registerRuleSkill(e, defender.getSeatId(), 37, "longdan_shan", Card.SPELL_SHAN, false, null, "sha");
        e.setController(defender.getSeatId(), convertOnRequest());
        Card shaMat = M31Support.give(defender, 44001, "杀", Suit.DIAMOND, 6);
        Card atkSha = M31Support.give(attacker, 44002, "杀", Suit.SPADE, 5);
        int hpDef = defender.getHp();
        e.playCard(atkSha.getUid(), List.of(defender.getSeatId()));
        assertEquals(hpDef, defender.getHp(), "杀转化的闪抵消了杀");
        assertEquals(1, countUidInDiscard(e, shaMat.getUid()), "响应打出的材料杀入弃牌堆恰一次");
        assertTrue(e.getState().getDiscardPile().contains(shaMat));
        assertFalse(shaMat.hasConvertView());
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_PLAY
                && "true".equals(ev.getAttributes().get("converted"))
                && "DIAMOND".equals(ev.getAttributes().get("suit"))
                && "6".equals(ev.getAttributes().get("number"))), "杀当闪响应 trace 含原花色点数");

        // B. 龙胆闪当杀响应南蛮：持有者只有闪，通过转化杀存活不掉血
        GameEngine e2 = M31Support.cleanStackGame(31005L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player holder = other(a2, 1, e2);
        a2.getHand().clear();
        holder.getHand().clear();
        for (Player p : e2.getState().getSeats()) {
            if (p != a2 && p != holder) {
                p.getHand().clear();
                M31Support.give(p, 44100 + p.getSeatId(), "杀", Suit.SPADE, 3);
            }
        }
        registerRuleSkill(e2, holder.getSeatId(), 37, "longdan_to_sha", Card.SPELL_SHA, false, null, "shan");
        e2.setController(holder.getSeatId(), convertOnRequest());
        Card shanMat = M31Support.give(holder, 44011, "闪", Suit.HEART, 2);
        Card nanman = M31Support.give(a2, 44012, "南蛮入侵", Suit.SPADE, 13);
        List<Integer> aoeTargets = new ArrayList<>();
        for (Player p : e2.getState().getSeats()) {
            if (p != a2) {
                aoeTargets.add(p.getSeatId());
            }
        }
        int hpHolder = holder.getHp();
        e2.playCard(nanman.getUid(), aoeTargets);
        assertEquals(hpHolder, holder.getHp(), "龙胆闪转杀成功响应南蛮不掉血");
        assertEquals(1, countUidInDiscard(e2, shanMat.getUid()), "响应南蛮的闪材料入弃牌堆一次");
        assertTrue(e2.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_PLAY
                && "nanman".equals(ev.getAttributes().get("respond"))
                && "true".equals(ev.getAttributes().get("converted"))
                && "2".equals(ev.getAttributes().get("number"))), "南蛮响应转化记录原点数");

        // C. 龙胆闪当杀响应决斗
        GameEngine e3 = M31Support.cleanStackGame(31006L, Phase.PLAY);
        passAll(e3);
        Player duelA = e3.getState().getCurrentPlayer();
        Player duelB = other(duelA, 1, e3);
        duelA.getHand().clear();
        duelB.getHand().clear();
        registerRuleSkill(e3, duelB.getSeatId(), 37, "longdan_duel_sha", Card.SPELL_SHA, false, null, "shan");
        e3.setController(duelB.getSeatId(), convertOnRequest());
        Card duelShan = M31Support.give(duelB, 44021, "闪", Suit.DIAMOND, 11);
        Card juedou = M31Support.give(duelA, 44022, "决斗", Suit.SPADE, 1);
        e3.playCard(juedou.getUid(), List.of(duelB.getSeatId()));
        assertTrue(e3.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_PLAY
                && "juedou".equals(ev.getAttributes().get("respond"))
                && "true".equals(ev.getAttributes().get("converted"))
                && "11".equals(ev.getAttributes().get("number"))), "决斗响应龙胆闪当杀进 trace");
        assertEquals(1, countUidInDiscard(e3, duelShan.getUid()), "决斗打出的转化牌恰入弃牌堆一次");
        assertEquals(1, countUidInDiscard(e3, juedou.getUid()), "决斗本体入弃牌堆一次");
    }

    @Test
    void wushengEquipRedCardTriggersArmorLose() {
        GameEngine e = M31Support.cleanStackGame(31007L, Phase.PLAY);
        passAll(e);
        Player owner = e.getState().getCurrentPlayer();
        Player target = other(owner, 1, e);
        owner.getHand().clear();
        target.getHand().clear();
        Card redWeapon = new Card(45001, 45001, 26, "青龙偃月刀", Suit.HEART, 5, 3, 0, false, null);
        owner.equip(redWeapon, EquipSlot.WEAPON, 3);
        e.getSkillEngine().syncEquipmentSkills();
        registerRuleSkill(e, owner.getSeatId(), 33, "wusheng_eq", Card.SPELL_SHA, true, "red", null);
        assertTrue(e.queryConvertibleMaterials(owner, Card.SPELL_SHA, "play").stream()
                .anyMatch(c -> c.getUid() == 45001), "武圣规则允许红色装备牌参与转化");
        AtomicInteger equipLose = new AtomicInteger();
        e.getSkillEngine().registerSkill(owner.getSeatId(), spySkill("eq-lose-spy", TriggerTiming.EQUIP_LOSE,
                ctx -> equipLose.incrementAndGet()));
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(45001), List.of(target.getSeatId())));
        e.playConvertedCard(Card.SPELL_SHA, List.of(45001), List.of(target.getSeatId()));
        assertTrue(owner.getEquipment(EquipSlot.WEAPON).isEmpty(), "装备红牌转化为杀后装备槽清空");
        assertEquals(1, equipLose.get(), "装备离场触发 EQUIP_LOSE 钩子");
        assertEquals(1, countUidInDiscard(e, 45001), "装备原牌恰入弃牌堆一次");
        assertTrue(e.getState().getDiscardPile().contains(redWeapon), "弃牌堆中是原装备 Card 实例");
    }

    @Test
    void loseHpCostNoDamageAfterOrJianXiongTrigger() {
        GameEngine e = M31Support.cleanStackGame(31008L, Phase.PLAY);
        passAll(e);
        Player p = e.getState().getCurrentPlayer();
        AtomicInteger hpLoseNonDamage = new AtomicInteger();
        AtomicInteger damageBefore = new AtomicInteger();
        AtomicInteger damageAfter = new AtomicInteger();
        for (String key : List.of("jianxiong", "fankui", "yiji", "ganglie")) {
            e.getSkillEngine().registerSkill(p.getSeatId(), spySkill(key, TriggerTiming.DAMAGE_AFTER,
                    ctx -> damageAfter.incrementAndGet()));
        }
        e.getSkillEngine().registerSkill(p.getSeatId(), spySkill("dmg-before", TriggerTiming.DAMAGE_BEFORE,
                ctx -> damageBefore.incrementAndGet()));
        e.getSkillEngine().registerSkill(p.getSeatId(), new AbstractSkill("hp-lose-spy", "体力流失侦测", 62,
                Set.of(SkillTag.TRIGGERED), 20, TriggerTiming.HP_LOSE) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getTarget() == p && ctx.getBoolean("nonDamage");
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                hpLoseNonDamage.incrementAndGet();
            }
        });
        long damageEventsBefore = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.DAMAGE).count();
        int hp0 = p.getHp();
        e.loseHp(p, 1, "kurou_cost");
        assertEquals(hp0 - 1, p.getHp(), "非伤害失去体力直接扣 1");
        assertEquals(1, hpLoseNonDamage.get(), "非伤害失去体力触发 HP_LOSE(nonDamage)");
        assertEquals(damageEventsBefore, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.DAMAGE).count(), "不产生任何 DAMAGE 事件");
        assertEquals(0, damageBefore.get(), "不触发 DAMAGE_BEFORE");
        assertEquals(0, damageAfter.get(), "奸雄/反馈/遗计/刚烈等 DAMAGE_AFTER 技能零触发");
    }

    @Test
    void duelResponseLimitTwoShaRequiredAndPassFails() {
        // 场景 1：需 2 杀，只打出 1 张 -> 仍受伤且该 1 杀已打出消耗
        GameEngine e = M31Support.cleanStackGame(31009L, Phase.PLAY);
        passAll(e);
        Player a = e.getState().getCurrentPlayer();
        Player b = other(a, 1, e);
        a.getHand().clear();
        b.getHand().clear();
        registerWushuangLimit(e, 2);
        M31Support.give(b, 46001, "杀", Suit.SPADE, 7);
        Card duel = M31Support.give(a, 46002, "决斗", Suit.HEART, 1);
        // 用脚本控制器：只给 1 张杀（之后无杀自动 pass）
        e.setController(b.getSeatId(), (st, req) -> req.getType() == RequestType.SHA
                && req.getCandidates().isEmpty() ? RequestDecision.pass()
                : (req.getType() == RequestType.SHA ? RequestDecision.ofCard(req.getCandidates().get(0).getUid())
                : RequestDecision.pass()));
        int hpB = b.getHp();
        e.playCard(duel.getUid(), List.of(b.getSeatId()));
        assertEquals(hpB - 1, b.getHp(), "无双式需 2 杀只出 1 张仍受 1 伤");

        // 场景 2：需 2 杀且备足 2 张 -> 轮次回到对方，对方无杀受伤
        GameEngine e2 = M31Support.cleanStackGame(31010L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player b2 = other(a2, 1, e2);
        a2.getHand().clear();
        b2.getHand().clear();
        registerWushuangLimit(e2, 2);
        M31Support.give(b2, 46011, "杀", Suit.SPADE, 7);
        M31Support.give(b2, 46012, "杀", Suit.CLUB, 8);
        Card duel2 = M31Support.give(a2, 46013, "决斗", Suit.HEART, 1);
        e2.setController(b2.getSeatId(), (st, req) -> req.getType() == RequestType.SHA
                && !req.getCandidates().isEmpty()
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        int hpB2 = b2.getHp();
        int hpA2 = a2.getHp();
        e2.playCard(duel2.getUid(), List.of(b2.getSeatId()));
        assertEquals(hpB2, b2.getHp(), "凑齐 2 杀则自身不受伤");
        assertEquals(hpA2 - 1, a2.getHp(), "决斗方无法跟进双杀受到 1 伤");

        // 场景 3：有 2 杀但控制器全部 pass -> 不消耗手牌且受伤
        GameEngine e3 = M31Support.cleanStackGame(31011L, Phase.PLAY);
        passAll(e3);
        Player a3 = e3.getState().getCurrentPlayer();
        Player b3 = other(a3, 1, e3);
        a3.getHand().clear();
        b3.getHand().clear();
        registerWushuangLimit(e3, 2);
        M31Support.give(b3, 46021, "杀", Suit.SPADE, 7);
        M31Support.give(b3, 46022, "杀", Suit.CLUB, 8);
        Card duel3 = M31Support.give(a3, 46023, "决斗", Suit.HEART, 1);
        int hpB3 = b3.getHp();
        e3.playCard(duel3.getUid(), List.of(b3.getSeatId()));
        assertEquals(hpB3 - 1, b3.getHp(), "pass 不出杀则受伤");
        assertEquals(2, b3.getHand().size(), "pass 未消耗手牌杀");
    }

    @Test
    void conversionAiRawUidAlwaysFromCandidates() {
        GameEngine e = M31Support.cleanStackGame(31012L, Phase.PLAY);
        passAll(e);
        Player me = e.getState().getCurrentPlayer();
        me.getHand().clear();
        M31Support.give(me, 47001, "杀", Suit.SPADE, 4);
        M31Support.give(me, 47002, "闪", Suit.DIAMOND, 8);
        M31Support.give(me, 47003, "桃", Suit.HEART, 6);
        registerRuleSkill(e, me.getSeatId(), 37, "longdan_shan_ai", Card.SPELL_SHAN, false, null, "sha");
        List<Card> pool = e.queryConvertibleMaterials(me, Card.SPELL_SHAN, "sha_shan");
        assertEquals(1, pool.size(), "只有杀可转闪，桃/闪本身不是转化源");

        List<Request> requests = new ArrayList<>();
        for (RequestType type : List.of(RequestType.SHAN, RequestType.SHA)) {
            String purpose = type == RequestType.SHAN ? "sha_shan_convert" : "juedou_convert";
            Request req = Request.of(type, me.getSeatId(), me.getSeatId(), me.getSeatId(), pool, 0,
                    Math.min(2, pool.size()), java.util.Map.of("purpose", purpose, "needCount", "1"));
            RequestDecision raw = AiPlayerController.SHARED.respond(e.getState(), req);
            requests.add(req);
            assertFalse(raw.getSelectedCardUids().isEmpty());
            Set<Integer> seen = new HashSet<>();
            for (Integer uid : raw.getSelectedCardUids()) {
                assertTrue(req.getCandidates().stream().anyMatch(c -> c.getUid() == uid),
                        "AI 原始返回 uid 必须属于 candidates");
                assertTrue(seen.add(uid), "无重复 uid");
            }
            assertTrue(raw.getSelectedCardUids().size() <= req.getMaxCount(), "不超过 maxCount");
            assertEquals("convert", raw.getAction());
        }
        // 经过引擎 askController 全链路 + 实战响应各验证一次
        GameEngine e2 = M31Support.cleanStackGame(31013L, Phase.PLAY);
        Player atk = e2.getState().getCurrentPlayer();
        Player def = other(atk, 1, e2);
        atk.getHand().clear();
        def.getHand().clear();
        registerRuleSkill(e2, def.getSeatId(), 37, "longdan_shan_live", Card.SPELL_SHAN, false, null, "sha");
        M31Support.give(def, 47011, "杀", Suit.DIAMOND, 3);
        AiPlayerController aiShared = AiPlayerController.SHARED;
        AtomicInteger aiCalls = new AtomicInteger();
        e2.setController(def.getSeatId(), (st, req) -> {
            RequestDecision raw = aiShared.respond(st, req);
            for (Integer uid : raw.getSelectedCardUids()) {
                assertTrue(req.getCandidates().stream().anyMatch(c -> c.getUid() == uid),
                        "实战链路 AI 返回 uid 也全部属于 candidates");
            }
            aiCalls.incrementAndGet();
            return raw;
        });
        Card realSha = M31Support.give(atk, 47012, "杀", Suit.SPADE, 6);
        int hpDef = def.getHp();
        e2.playCard(realSha.getUid(), List.of(def.getSeatId()));
        assertEquals(hpDef, def.getHp(), "AI 用龙胆转化杀为闪成功闪避");
        assertTrue(aiCalls.get() >= 1, "转化响应经过了 AI 控制器");
        assertNotNull(requests.get(0));
    }

    // ---------- helpers ----------

    private static void registerRuleSkill(GameEngine e, int ownerSeat, int skillId, String key,
                                          int targetSpellId, boolean allowEquip, String color, String kind) {
        e.getSkillEngine().registerSkill(ownerSeat, new AbstractSkill(key + ":" + ownerSeat, key, skillId,
                Set.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getNumeric("convertSpellId", targetSpellId) == targetSpellId;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                Object raw = ctx.get("conversionRules");
                List<ConversionRule> list = new ArrayList<>();
                if (raw instanceof List<?> r) {
                    for (Object o : r) {
                        if (o instanceof ConversionRule cr) {
                            list.add(cr);
                        }
                    }
                }
                list.add(new ConversionRule(skillId, key, ownerSeat, targetSpellId,
                        targetSpellId == Card.SPELL_SHAN ? "闪" : "杀", "normal",
                        allowEquip, color, kind, 1));
                ctx.put("conversionRules", list);
            }
        });
    }

    private static void registerWushuangLimit(GameEngine e, int count) {
        e.getSkillEngine().registerSkill(999, new AbstractSkill("wushuang-test", "无双替身", 66,
                Set.of(SkillTag.LOCKED), 10, TriggerTiming.RESPONSE_LIMIT) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return "juedou_sha".equals(ctx.getPurpose());
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                ctx.setNumeric("responseCount", count);
            }
        });
    }

    private static AbstractSkill spySkill(String id, TriggerTiming timing,
                                          java.util.function.Consumer<SkillContext> fn) {
        return new AbstractSkill(id, id, 999, Set.of(SkillTag.TRIGGERED), 20, timing) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                fn.accept(ctx);
            }
        };
    }

    private static void passAll(GameEngine e) {
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
    }

    private static Player other(Player self, int offset, GameEngine e) {
        List<Player> seats = e.getState().getSeats();
        int idx = seats.indexOf(self);
        for (int step = 1; step < seats.size(); step++) {
            Player cand = seats.get((idx + offset * step) % seats.size());
            if (!cand.isDead()) {
                return cand;
            }
        }
        return self;
    }


    private static com.sgsreplica.core.sgs.resolution.PlayerController convertOnRequest() {
        return (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.endsWith("_convert") && !req.getCandidates().isEmpty()) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()),
                        List.of(), "convert");
            }
            return RequestDecision.pass();
        };
    }

    private static int countUidInDiscard(GameEngine e, int uid) {
        int n = 0;
        for (Card c : e.getState().getDiscardPile()) {
            if (c.getUid() == uid) {
                n++;
            }
        }
        return n;
    }
}
