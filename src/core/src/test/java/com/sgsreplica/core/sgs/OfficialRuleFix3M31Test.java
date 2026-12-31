package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.resolution.WuxieWindowFrame;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.rule.TrickRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-1 回修三轮：R1 按目标无懈、R2 判定区同名唯一、R3 借刀 B 口径、R4 顺序/区域/基本牌/翻牌后无懈核对。 */
class OfficialRuleFix3M31Test {

    @Test
    void nanmanWuxieOnOneTargetOnlyCancelsThatTarget() {
        GameEngine e = M31Support.cleanPlayGame(4101L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = ringFrom(e, actor, false);
        Player cancelled = others.get(0);
        Player noShaTarget = others.get(1);
        Player shaTarget = others.get(2);
        TestSupport.addCard(cancelled, 41011, "杀", Suit.SPADE, 7);
        TestSupport.addCard(shaTarget, 41012, "杀", Suit.CLUB, 8);
        Player wHolder = others.get(3);
        TestSupport.addCard(wHolder, 41013, "无懈可击", Suit.HEART, 1);
        int hpC = cancelled.getHp();
        int hpNo = noShaTarget.getHp();
        int hpS = shaTarget.getHp();
        Map<Integer, Integer> initialHp = snapshotHp(e);
        List<Integer> shaAsked = new ArrayList<>();
        Set<Integer> respondedScopes = new HashSet<>();

        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    int scope = scopeOf(req);
                    assertFalse(respondedScopes.contains(scope), "某目标已开始响应后不得再对其补无懈窗口");
                    assertEquals(initialHp.get(scope).intValue(), st.getSeatById(scope).getHp(),
                            "无懈窗口必须在目标扣血之前");
                    if ("0".equals(req.getContext().get("chainDepth")) && scope == cancelled.getSeatId()
                            && req.getRequesterSeatId() == wHolder.getSeatId()) {
                        return RequestDecision.ofCard(41013);
                    }
                    return RequestDecision.pass();
                }
                if (req.getType() == RequestType.SHA) {
                    shaAsked.add(req.getRequesterSeatId());
                    respondedScopes.add(req.getRequesterSeatId());
                    return req.getCandidates().isEmpty() ? RequestDecision.pass()
                            : RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        Card nm = TestSupport.addCard(actor, 41999, "南蛮入侵", Suit.CLUB, 9);
        e.playCard(nm.getUid());

        assertEquals(hpC, cancelled.getHp(), "被无懈的目标不受南蛮伤害");
        assertEquals(1, cancelled.getHand().size(), "被无懈目标甚至不被要求打出杀，手牌杀保留");
        assertEquals(hpNo - 1, noShaTarget.getHp(), "其余无杀目标照常受 1 点伤害");
        assertEquals(hpS, shaTarget.getHp(), "其余有杀目标照常出杀免疫伤害");
        assertTrue(TestSupport.hasCardInDiscard(e, 41012), "其余目标打出的杀入弃牌堆");
        assertEquals(List.of(shaTarget.getSeatId()), shaAsked, "被取消目标不触发南蛮杀响应询问");
        assertEquals(1, cardCancelCount(e, nm.getUid(), cancelled.getSeatId()));
        assertTrue(TestSupport.hasCardInDiscard(e, nm.getUid()) && TestSupport.hasCardInDiscard(e, 41013));
    }

    @Test
    void wanjianWuxieOnOneTargetOnlyCancelsThatTarget() {
        GameEngine e = M31Support.cleanPlayGame(4201L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = ringFrom(e, actor, false);
        Player cancelled = others.get(1);
        Player noShanTarget = others.get(0);
        Player shanTarget = others.get(2);
        TestSupport.addCard(cancelled, 42011, "闪", Suit.HEART, 2);
        TestSupport.addCard(shanTarget, 42012, "闪", Suit.DIAMOND, 3);
        Player wHolder = others.get(3);
        TestSupport.addCard(wHolder, 42013, "无懈可击", Suit.SPADE, 11);
        int hpC = cancelled.getHp();
        int hp0 = noShanTarget.getHp();
        int hpS = shanTarget.getHp();
        List<Integer> shanAsked = new ArrayList<>();

        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    int scope = scopeOf(req);
                    if ("0".equals(req.getContext().get("chainDepth")) && scope == cancelled.getSeatId()
                            && req.getRequesterSeatId() == wHolder.getSeatId()) {
                        return RequestDecision.ofCard(42013);
                    }
                    return RequestDecision.pass();
                }
                if (req.getType() == RequestType.SHAN) {
                    shanAsked.add(req.getRequesterSeatId());
                    return req.getCandidates().isEmpty() ? RequestDecision.pass()
                            : RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        Card wj = TestSupport.addCard(actor, 42999, "万箭齐发", Suit.HEART, 1);
        e.playCard(wj.getUid());

        assertEquals(hpC, cancelled.getHp());
        assertEquals(1, cancelled.getHand().size(), "被无懈目标不消耗也不打出自己的闪");
        assertEquals(hp0 - 1, noShanTarget.getHp(), "其余无闪目标照常掉 1 血");
        assertEquals(hpS, shanTarget.getHp(), "其余有闪目标照常出闪");
        assertEquals(List.of(shanTarget.getSeatId()), shanAsked);
        assertEquals(1, cardCancelCount(e, wj.getUid(), cancelled.getSeatId()));
        assertTrue(TestSupport.hasCardInDiscard(e, 42012) && TestSupport.hasCardInDiscard(e, wj.getUid()));
    }

    @Test
    void taoyuanWuxieOnOneTargetSkipsOnlyThatHeal() {
        GameEngine e = M31Support.cleanPlayGame(4301L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> ring = ringFrom(e, actor, true);
        for (Player p : ring) {
            p.setHp(p.getMaxHp() - 2);
        }
        Player cancelled = ring.get(2);
        Player wHolder = ring.get(4);
        TestSupport.addCard(wHolder, 43011, "无懈可击", Suit.CLUB, 3);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> req.getType() == RequestType.NULLIFICATION
                    && "0".equals(req.getContext().get("chainDepth")) && scopeOf(req) == cancelled.getSeatId()
                    && req.getRequesterSeatId() == wHolder.getSeatId()
                    ? RequestDecision.ofCard(43011) : RequestDecision.pass());
        }
        Card ty = TestSupport.addCard(actor, 43999, "桃园结义", Suit.HEART, 1);
        e.playCard(ty.getUid());

        List<Integer> expectedHealed = new ArrayList<>();
        for (Player p : ring) {
            if (p == cancelled) {
                assertEquals(p.getMaxHp() - 2, p.getHp(), "被无懈目标不回血");
            } else {
                assertEquals(p.getMaxHp() - 1, p.getHp(), "其余目标照常回 1 血");
                expectedHealed.add(p.getSeatId());
            }
        }
        List<Integer> healOrder = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.HP_CHANGE && ev.getAttributes().containsKey("heal"))
                .map(GameEvent::getTargetSeatId).toList();
        assertEquals(expectedHealed, healOrder);
        assertEquals(1, cardCancelCount(e, ty.getUid(), cancelled.getSeatId()));
        assertEquals(1, countEvent(e, EventType.CARD_RESOLVE, ty.getUid()));
    }

    @Test
    void wuguWuxieTargetCannotPickOthersPickInOrderAndLeftoversDiscarded() {
        GameEngine e = M31Support.cleanPlayGame(4401L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> ring = ringFrom(e, actor, true);
        Player cancelled = ring.get(1);
        Player wHolder = ring.get(3);
        TestSupport.addCard(wHolder, 44011, "无懈可击", Suit.SPADE, 12);
        List<Integer> pickers = new ArrayList<>();
        Set<Integer> pickedUids = new HashSet<>();
        List<Integer> revealedPool = new ArrayList<>();

        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    if ("0".equals(req.getContext().get("chainDepth")) && scopeOf(req) == cancelled.getSeatId()
                            && req.getRequesterSeatId() == wHolder.getSeatId()) {
                        return RequestDecision.ofCard(44011);
                    }
                    return RequestDecision.pass();
                }
                if (req.getType() == RequestType.CHOOSE_CARDS && "wugu".equals(req.getContext().get("purpose"))) {
                    assertFalse(req.getRequesterSeatId() == cancelled.getSeatId(), "被无懈角色不能获得五谷选牌请求");
                    pickers.add(req.getRequesterSeatId());
                    req.getCandidates().forEach(c -> {
                        if (!revealedPool.contains(c.getUid())) {
                            revealedPool.add(c.getUid());
                        }
                    });
                    Card pick = req.getCandidates().get(0);
                    assertTrue(pickedUids.add(pick.getUid()), "五谷同一张牌不可被拿两次");
                    return RequestDecision.ofCard(pick.getUid());
                }
                return RequestDecision.pass();
            });
        }
        Card wugu = TestSupport.addCard(actor, 44999, "五谷丰登", Suit.HEART, 3);
        e.playCard(wugu.getUid());

        List<Integer> expectedPickers = new ArrayList<>();
        for (Player p : ring) {
            if (p != cancelled) {
                expectedPickers.add(p.getSeatId());
            }
        }
        assertEquals(expectedPickers, pickers, "从使用者开始按座位序结算，跳过被无懈者");
        assertEquals(5, revealedPool.size());
        assertEquals(0, cancelled.getHand().size());
        assertEquals(4, pickedUids.size());
        long leftoversDiscarded = e.getState().getDiscardPile().stream()
                .filter(c -> revealedPool.contains(c.getUid()) && !pickedUids.contains(c.getUid())).count();
        assertEquals(1, leftoversDiscarded, "其余人拿完后五谷多余牌全部入弃牌堆");
        assertEquals(1, cardCancelCount(e, wugu.getUid(), cancelled.getSeatId()));
    }

    @Test
    void tiesuoMultipleTargetsWuxieOnlyCurrentTargetNotEarlierResolvedTarget() {
        GameEngine e = M31Support.cleanPlayGame(4501L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = ringFrom(e, actor, false);
        Player p1 = others.get(0);
        Player p2 = others.get(1);
        p1.setChained(false);
        p2.setChained(true);
        Player wHolder = others.get(2);
        TestSupport.addCard(wHolder, 45011, "无懈可击", Suit.CLUB, 11);
        List<Integer> wuxieScopes = new ArrayList<>();

        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    int scope = scopeOf(req);
                    wuxieScopes.add(scope);
                    if ("0".equals(req.getContext().get("chainDepth")) && scope == p2.getSeatId()
                            && req.getRequesterSeatId() == wHolder.getSeatId()) {
                        assertTrue(p1.isChained(), "结算到 p2 无懈窗口时 p1 横置已完成，不可对 p1 补无懈");
                        return RequestDecision.ofCard(45011);
                    }
                }
                return RequestDecision.pass();
            });
        }
        Card ts = TestSupport.addCard(actor, 45999, "铁索连环", Suit.SPADE, 1);
        e.playCard(ts.getUid(), List.of(p1.getSeatId(), p2.getSeatId()));

        assertTrue(p1.isChained(), "p1 未被无懈，正常横置");
        assertTrue(p2.isChained(), "p2 原为横置，被无懈后保持原状态不被重置");
        assertTrue(wuxieScopes.indexOf(p1.getSeatId()) >= 0
                && wuxieScopes.lastIndexOf(p1.getSeatId()) < wuxieScopes.indexOf(p2.getSeatId()),
                "p1 的无懈窗口整体早于 p2 窗口，不交错也不重开");
        assertEquals(1, cardCancelCount(e, ts.getUid(), p2.getSeatId()));
        assertEquals(0, cardCancelCount(e, ts.getUid(), p1.getSeatId()));
        assertTrue(TestSupport.hasCardInDiscard(e, ts.getUid()) && TestSupport.hasCardInDiscard(e, 45011));
    }

    @Test
    void wuxieChainsAreIndependentPerTargetForAoe() {
        GameEngine e = M31Support.cleanPlayGame(4601L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = ringFrom(e, actor, false);
        Player t1 = others.get(0);
        Player t2 = others.get(1);
        Player t3 = others.get(2);
        Player chainMate = others.get(3);
        TestSupport.addCard(actor, 46011, "无懈可击", Suit.HEART, 1);
        TestSupport.addCard(chainMate, 46012, "无懈可击", Suit.DIAMOND, 2);
        TestSupport.addCard(t2, 46013, "无懈可击", Suit.CLUB, 3);
        int hp1 = t1.getHp();
        int hp2 = t2.getHp();
        int hp3 = t3.getHp();

        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() != RequestType.NULLIFICATION) {
                    return RequestDecision.pass();
                }
                int scope = scopeOf(req);
                int depth = Integer.parseInt(req.getContext().get("chainDepth"));
                if (scope == t1.getSeatId() && depth == 0 && req.getRequesterSeatId() == actor.getSeatId()) {
                    return RequestDecision.ofCard(46011);
                }
                if (scope == t1.getSeatId() && depth == 1 && req.getRequesterSeatId() == chainMate.getSeatId()) {
                    return RequestDecision.ofCard(46012);
                }
                if (scope == t2.getSeatId() && depth == 0 && req.getRequesterSeatId() == t2.getSeatId()) {
                    return RequestDecision.ofCard(46013);
                }
                return RequestDecision.pass();
            });
        }
        Card nm = TestSupport.addCard(actor, 46999, "南蛮入侵", Suit.SPADE, 7);
        e.playCard(nm.getUid());

        assertEquals(hp1 - 1, t1.getHp(), "t1 无懈链长 2 为偶数，t1 不被抵消而掉 1 血");
        assertEquals(hp2, t2.getHp(), "t2 自己的无懈链长 1，仅 t2 被抵消不掉血");
        assertEquals(hp3 - 1, t3.getHp(), "t3 未出无懈照常掉 1 血");
        assertEquals(1, cardCancelCount(e, nm.getUid(), t2.getSeatId()));
        assertEquals(0, cardCancelCount(e, nm.getUid(), t1.getSeatId()));
        for (int uid : List.of(46011, 46012, 46013, 46999)) {
            assertTrue(TestSupport.hasCardInDiscard(e, uid), "cardUid 应在弃牌堆: " + uid);
        }
    }

    @Test
    void noWuxieWindowReopensAfterTargetShaResponseOrDamage() {
        GameEngine e = M31Support.cleanPlayGame(4701L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = ringFrom(e, actor, false);
        Player tSha = others.get(0);
        Player tDmg = others.get(1);
        TestSupport.addCard(tSha, 47011, "杀", Suit.CLUB, 5);
        Player lateHolder = others.get(2);
        TestSupport.addCard(lateHolder, 47012, "无懈可击", Suit.HEART, 1);

        List<Integer> windowScopes = new ArrayList<>();
        Set<Integer> closedScopes = new HashSet<>();
        Set<Integer> responseStarted = new HashSet<>();
        Map<Integer, Integer> initialHp = snapshotHp(e);
        final int[] currentScope = {-1};

        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    int scope = scopeOf(req);
                    if (currentScope[0] != scope) {
                        if (currentScope[0] >= 0) {
                            closedScopes.add(currentScope[0]);
                        }
                        currentScope[0] = scope;
                    }
                    assertFalse(closedScopes.contains(scope), "一个目标窗口结束后不得回头重开该目标窗口");
                    assertFalse(responseStarted.contains(scope), "已出杀/闪响应的目标不可再被无懈");
                    assertEquals(initialHp.get(scope).intValue(), st.getSeatById(scope).getHp(),
                            "已扣血目标不可再被无懈");
                    windowScopes.add(scope);
                    return RequestDecision.pass();
                }
                if (req.getType() == RequestType.SHA) {
                    responseStarted.add(req.getRequesterSeatId());
                    return req.getCandidates().isEmpty() ? RequestDecision.pass()
                            : RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        Card nm = TestSupport.addCard(actor, 47999, "南蛮入侵", Suit.CLUB, 7);
        e.playCard(nm.getUid());

        assertFalse(windowScopes.isEmpty());
        assertTrue(responseStarted.contains(tSha.getSeatId()));
        assertEquals(initialHp.get(tSha.getSeatId()).intValue(), tSha.getHp(), "tSha 正常打出杀不掉血");
        assertTrue(TestSupport.hasCardInDiscard(e, 47011));
        assertEquals(initialHp.get(tDmg.getSeatId()).intValue() - 1, tDmg.getHp());
        assertEquals(1, lateHolder.getHand().size(), "未被消耗的无懈保留在持有者手牌");
        assertFalse(TestSupport.hasCardInDiscard(e, 47012));
    }

    @Test
    void delayedTrickSameNameUniqueInJudgeAreaForHumanAndAi() {
        GameEngine e = M31Support.cleanPlayGame(4801L);
        Player actor = e.getState().getCurrentPlayer();
        Player target = ringFrom(e, actor, false).get(0);
        target.getJudgeArea().add(Card.of(48001, "乐不思蜀", Suit.HEART, 6));

        Card lebuDup = TestSupport.addCard(actor, 48002, "乐不思蜀", Suit.CLUB, 6);
        assertThrows(IllegalStateException.class, () -> e.playCard(lebuDup.getUid(), List.of(target.getSeatId())));
        assertTrue(actor.getHand().contains(lebuDup), "预检失败乐不思蜀留在手牌");

        Card blOk = TestSupport.addCard(actor, 48003, "兵粮寸断", Suit.SPADE, 10);
        e.playCard(blOk.getUid(), List.of(target.getSeatId()));
        assertEquals(2, target.getJudgeArea().size(), "不同名延时锦囊允许共存（乐+兵粮）");
        assertTrue(actor.getHand().contains(lebuDup));

        Card blDup = TestSupport.addCard(actor, 48004, "兵粮寸断", Suit.CLUB, 4);
        assertThrows(IllegalStateException.class, () -> e.playCard(blDup.getUid(), List.of(target.getSeatId())));
        assertTrue(target.getJudgeArea().stream().noneMatch(c -> c.getUid() == 48004));

        actor.getJudgeArea().add(Card.of(48005, "闪电", Suit.SPADE, 1));
        Card sdDup = TestSupport.addCard(actor, 48006, "闪电", Suit.HEART, 12);
        assertThrows(IllegalStateException.class, () -> e.playCard(sdDup.getUid()));
        assertTrue(actor.getHand().contains(sdDup) && actor.getJudgeArea().size() == 1);

        // AI：正对照先验证 AI 会出乐/兵粮，再把同名延时锦囊放满后验证 AI 不选重复目标
        GameEngine aiGame = M31Support.cleanPlayGame(4811L);
        Player ai = aiGame.getState().getCurrentPlayer();
        ai.setIdentity(Identity.LORD);
        for (Player p : aiGame.getState().getSeats()) {
            if (p != ai) {
                p.setIdentity(Identity.REBEL);
            }
        }
        Card aiLebu = TestSupport.addCard(ai, 48101, "乐不思蜀", Suit.CLUB, 6);
        RequestDecision first = decidePlayWith(aiGame, ai);
        assertFalse(first.isPass(), "正对照：存在合法无同名目标时 AI 会出乐不思蜀");
        assertEquals(aiLebu.getUid(), first.getSelectedCardUids().get(0));
        for (Player p : aiGame.getState().getSeats()) {
            if (p != ai) {
                p.getJudgeArea().add(Card.of(48100 + p.getSeatId(), "乐不思蜀", Suit.HEART, 6));
            }
        }
        assertTrue(decidePlayWith(aiGame, ai).isPass(), "所有敌方判定区已有乐时 AI 不再选乐不思蜀");

        ai.getHand().clear();
        Card aiBl = TestSupport.addCard(ai, 48102, "兵粮寸断", Suit.CLUB, 10);
        assertFalse(decidePlayWith(aiGame, ai).isPass(), "正对照：AI 初始愿意用兵粮寸断");
        for (Player p : aiGame.getState().getSeats()) {
            if (p != ai) {
                p.getJudgeArea().add(Card.of(48150 + p.getSeatId(), "兵粮寸断", Suit.SPADE, 10));
            }
        }
        RequestDecision blAi = decidePlayWith(aiGame, ai);
        assertTrue(blAi.isPass() || !blAi.getSelectedCardUids().contains(aiBl.getUid()),
                "AI 不可对判定区已有兵粮的目标用兵粮寸断");

        ai.getHand().clear();
        Card aiSd = TestSupport.addCard(ai, 48103, "闪电", Suit.SPADE, 1);
        if (ai.getJudgeArea().stream().noneMatch(Card::isLightning)) {
            ai.getJudgeArea().add(Card.of(48104, "闪电", Suit.HEART, 12));
        }
        RequestDecision sdAi = decidePlayWith(aiGame, ai);
        assertFalse(sdAi.getSelectedCardUids().contains(aiSd.getUid()), "AI 不可在已有闪电时选用闪电");
    }

    @Test
    void jieDaoBCannotBeHolderABCanBeBorrowerNotationLocked() {
        GameEngine e = M31Support.cleanPlayGame(4901L);
        Player borrower = e.getState().getCurrentPlayer();
        List<Player> seats = e.getState().getSeats();
        Player holderA = seats.get((e.getState().getCurrentPlayerIndex() + 1) % seats.size());
        holderA.equip(Equipment.weapon(new Card(49000, 49000, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null), 2));
        TestSupport.addCard(holderA, 49001, "杀", Suit.SPADE, 8);
        assertTrue(DistanceRules.isInAttackRange(e.getState(), holderA, borrower, true));

        Card jd1 = TestSupport.addCard(borrower, 49101, "借刀杀人", Suit.CLUB, 12);
        assertThrows(IllegalArgumentException.class,
                () -> e.playCard(jd1.getUid(), List.of(holderA.getSeatId(), holderA.getSeatId())));
        assertTrue(borrower.getHand().contains(jd1));
        assertTrue(holderA.getHand().stream().anyMatch(c -> c.getUid() == 49001));

        borrower.equip(Equipment.weapon(Card.of(49002, "诸葛连弩", Suit.DIAMOND, 1), 1));
        assertThrows(IllegalArgumentException.class,
                () -> e.playCard(jd1.getUid(), List.of(borrower.getSeatId(), holderA.getSeatId())));

        for (Player p : seats) {
            e.setController(p.getSeatId(), (st, req) -> req.getType() == RequestType.SHA
                    && "jiedao".equals(req.getContext().get("purpose"))
                    && req.getRequesterSeatId() == holderA.getSeatId()
                    ? RequestDecision.ofCard(49001) : RequestDecision.pass());
        }
        Card jd2 = TestSupport.addCard(borrower, 49102, "借刀杀人", Suit.CLUB, 13);
        int hpA = holderA.getHp();
        int hpB = borrower.getHp();
        e.playCard(jd2.getUid(), List.of(holderA.getSeatId(), borrower.getSeatId()));

        assertEquals(hpA, holderA.getHp(), "A 不掉血，杀的是 B=借刀使用者而非 A 自己");
        assertEquals(hpB - 1, borrower.getHp(), "A 的杀命中 B=借刀使用者");
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_PLAY
                && "jiedao".equals(ev.getAttributes().get("respond"))
                && ev.getActorSeatId() == holderA.getSeatId()
                && ev.getTargetSeatId() == borrower.getSeatId()));
        assertTrue(holderA.getEquipment(EquipSlot.WEAPON).isPresent());
        assertEquals(0, holderA.getTurnFlags().getShaUsed());
    }

    @Test
    void taoyuanAndWuguResolveFromUserInActionOrderAndWuguIncludesUser() {
        GameEngine tyGame = M31Support.cleanPlayGame(5001L);
        Player actor = tyGame.getState().getCurrentPlayer();
        List<Player> ring = ringFrom(tyGame, actor, true);
        for (Player p : ring) {
            p.setHp(p.getMaxHp() - 1);
        }
        for (Player p : tyGame.getState().getSeats()) {
            tyGame.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        List<Integer> reversed = new ArrayList<>(M31Support.seatIds(ring));
        Collections.reverse(reversed);
        Card ty = TestSupport.addCard(actor, 50011, "桃园结义", Suit.HEART, 1);
        tyGame.playCard(ty.getUid(), reversed);
        List<Integer> healTargets = tyGame.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.HP_CHANGE && ev.getAttributes().containsKey("heal"))
                .map(GameEvent::getTargetSeatId).toList();
        assertEquals(M31Support.seatIds(ring), healTargets, "桃园从使用者起按行动顺序结算");

        GameEngine wgGame = M31Support.cleanPlayGame(5002L);
        Player wActor = wgGame.getState().getCurrentPlayer();
        List<Integer> expectedRing = M31Support.seatIds(ringFrom(wgGame, wActor, true));
        List<Integer> pickerOrder = new ArrayList<>();
        for (Player p : wgGame.getState().getSeats()) {
            wgGame.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.CHOOSE_CARDS && "wugu".equals(req.getContext().get("purpose"))) {
                    pickerOrder.add(req.getRequesterSeatId());
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        Card wg = TestSupport.addCard(wActor, 50012, "五谷丰登", Suit.HEART, 4);
        wgGame.playCard(wg.getUid());
        assertEquals(expectedRing, pickerOrder, "五谷默认目标含使用者本人且使用者第一个拿牌");
        assertEquals(1, wActor.getHand().size());
    }

    @Test
    void guoheShunshouRequireNonEmptyAreaAndAiSkipsEmptyTarget() {
        GameEngine e = M31Support.cleanPlayGame(5101L);
        Player actor = e.getState().getCurrentPlayer();
        Player emptyTarget = null;
        for (Player p : e.getState().getSeats()) {
            if (p != actor && DistanceRules.seatDistance(e.getState(), actor, p, true, false, 0, 0).dis() <= 1) {
                emptyTarget = p;
                break;
            }
        }
        assertTrue(emptyTarget != null);
        Card guohe = TestSupport.addCard(actor, 51011, "过河拆桥", Suit.CLUB, 3);
        Card shunshou = TestSupport.addCard(actor, 51012, "顺手牵羊", Suit.DIAMOND, 4);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        Player finalEmpty = emptyTarget;
        assertThrows(IllegalStateException.class, () -> e.playCard(guohe.getUid(), List.of(finalEmpty.getSeatId())));
        assertThrows(IllegalStateException.class, () -> e.playCard(shunshou.getUid(), List.of(finalEmpty.getSeatId())));
        assertTrue(actor.getHand().contains(guohe) && actor.getHand().contains(shunshou));

        finalEmpty.getJudgeArea().add(Card.of(51013, "乐不思蜀", Suit.CLUB, 6));
        e.playCard(guohe.getUid(), List.of(finalEmpty.getSeatId()));
        assertTrue(finalEmpty.getJudgeArea().isEmpty() && TestSupport.hasCardInDiscard(e, 51013),
                "区域仅判定区有牌也属非空，可过河");

        GameEngine aiGame = M31Support.cleanPlayGame(5111L);
        Player ai = aiGame.getState().getCurrentPlayer();
        TestSupport.addCard(ai, 51101, "过河拆桥", Suit.SPADE, 4);
        assertTrue(decidePlayWith(aiGame, ai).isPass(), "全场区域无牌时 AI 不对空区域目标出过河");
    }

    @Test
    void wuxieCannotTargetBasicCardsShaShanTaoJiu() {
        assertFalse(TrickRules.canBeWuxieTarget(null));
        for (String basic : List.of("杀", "闪", "桃", "酒")) {
            assertFalse(TrickRules.canBeWuxieTarget(Card.of(52000, basic, Suit.HEART, 2)), basic + "不可被无懈");
        }
        assertTrue(TrickRules.canBeWuxieTarget(Card.of(52001, "南蛮入侵", Suit.SPADE, 7)));
        assertTrue(TrickRules.canBeWuxieTarget(Card.of(52002, "无懈可击", Suit.CLUB, 13)));

        GameEngine e = M31Support.cleanStackGame(5201L, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Player target = ringFrom(e, actor, false).get(0);
        Player wHolder = target;
        Card w1 = TestSupport.addCard(wHolder, 52011, "无懈可击", Suit.SPADE, 11);
        TestSupport.addCard(wHolder, 52012, "无懈可击", Suit.CLUB, 12);
        List<String> nullTargets = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    nullTargets.add(req.getContext().get("targetCardUid"));
                    return RequestDecision.ofCard(w1.getUid());
                }
                return RequestDecision.pass();
            });
        }
        int hpT = target.getHp();
        Card sha = TestSupport.addCard(actor, 52021, "杀", Suit.SPADE, 7);
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertEquals(hpT - 1, target.getHp());
        assertFalse(nullTargets.contains(String.valueOf(sha.getUid())), "杀不产生无懈窗口");

        actor.setHp(actor.getMaxHp() - 1);
        Card tao = TestSupport.addCard(actor, 52022, "桃", Suit.HEART, 7);
        e.playCard(tao.getUid());
        assertEquals(actor.getMaxHp(), actor.getHp(), "桃不被无懈，正常回血");

        Card jiu = TestSupport.addCard(actor, 52023, "酒", Suit.DIAMOND, 9);
        e.playCard(jiu.getUid());
        assertEquals(1, actor.getTurnFlags().getJiuUsed(), "酒不被无懈，正常使用");

        Card shan = TestSupport.addCard(actor, 52024, "闪", Suit.DIAMOND, 3);
        assertThrows(IllegalArgumentException.class, () -> e.playCard(shan.getUid(), List.of(target.getSeatId())));
        assertFalse(nullTargets.contains(String.valueOf(tao.getUid())));
        assertFalse(nullTargets.contains(String.valueOf(jiu.getUid())));
        assertEquals(2, wHolder.getHand().size(), "基本牌不会消耗任何人的无懈牌");

        final boolean[] basicOutcome = {true};
        e.getResolutionStack().push(new WuxieWindowFrame(sha, actor.getSeatId(), target.getSeatId(),
                c -> basicOutcome[0] = c));
        e.drainResolutionStack();
        assertFalse(basicOutcome[0]);
        assertTrue(nullTargets.isEmpty(), "全程无任何针对基本牌的无懈请求");

        // 真实锦囊窗口中塞入非候选的基本牌 UID 会被 askController 过滤
        GameEngine t2 = M31Support.cleanStackGame(5211L, Phase.PLAY);
        Player a2 = t2.getState().getCurrentPlayer();
        Player b2 = ringFrom(t2, a2, false).get(0);
        TestSupport.addCard(b2, 52101, "无懈可击", Suit.CLUB, 12);
        Card fakeBasic = TestSupport.addCard(b2, 52102, "杀", Suit.CLUB, 8);
        t2.setController(b2.getSeatId(), (st, req) -> req.getType() == RequestType.NULLIFICATION
                ? RequestDecision.ofCard(fakeBasic.getUid()) : RequestDecision.pass());
        Card wz = TestSupport.addCard(a2, 52103, "无中生有", Suit.HEART, 7);
        t2.playCard(wz.getUid());
        assertEquals(2, a2.getHand().size(), "无懈窗口返回基本牌 UID 被过滤，无中正常摸 2");
        assertEquals(2, b2.getHand().size(), "非候选基本牌与无懈均未被消耗");
    }

    @Test
    void wuxieOnlyBeforeJudgeFlipNeverAfterFlipForSameDelayedCard() {
        GameEngine e = M31Support.cleanStackGame(5301L, Phase.JUDGE);
        Player owner = e.getState().getCurrentPlayer();
        Card bl = Card.of(53011, "兵粮寸断", Suit.CLUB, 10);
        Card lebu = Card.of(53012, "乐不思蜀", Suit.HEART, 6);
        owner.getJudgeArea().add(bl);
        owner.getJudgeArea().add(lebu);
        Player wHolder = e.getState().getSeats().get(1);
        TestSupport.addCard(wHolder, 53013, "无懈可击", Suit.SPADE, 13);
        TestSupport.addCard(wHolder, 53014, "无懈可击", Suit.CLUB, 13);
        M31Support.setJudgeTop(e, Suit.HEART, 5);

        List<Integer> nullUids = new ArrayList<>();
        List<Integer> nullHistorySizes = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() != RequestType.NULLIFICATION) {
                    return RequestDecision.pass();
                }
                int targetUid = Integer.parseInt(req.getContext().get("targetCardUid"));
                assertEquals(-1, indexOfJudgeBefore(e, targetUid), "延时锦囊已开始判定后不得再开该牌无懈窗口");
                nullUids.add(targetUid);
                nullHistorySizes.add(e.getEventBus().getHistory().size());
                if (targetUid == bl.getUid() && "0".equals(req.getContext().get("chainDepth"))
                        && req.getRequesterSeatId() == wHolder.getSeatId()) {
                    return RequestDecision.ofCard(53013);
                }
                return RequestDecision.pass();
            });
        }
        e.step();

        int lebuBeforeIdx = indexOfJudgeBefore(e, lebu.getUid());
        int lebuFlipIdx = indexOfType(e, EventType.JUDGE_FLIP);
        assertTrue(lebuBeforeIdx >= 0 && lebuFlipIdx > lebuBeforeIdx, "乐不思蜀未被无懈，先 JUDGE_BEFORE 后翻判定牌");
        assertTrue(TestSupport.hasCardInDiscard(e, bl.getUid()), "后判定的兵粮在其判定前窗口被无懈入弃牌堆");
        assertEquals(0, cardCancelCount(e, lebu.getUid(), owner.getSeatId()));
        assertEquals(1, cardCancelCount(e, bl.getUid(), owner.getSeatId()));
        assertTrue(TestSupport.hasCardInDiscard(e, 53013));
        assertTrue(wHolder.getHand().stream().anyMatch(c -> c.getUid() == 53014), "第二张无懈未被翻牌后消耗");
        assertEquals(1, countEvent(e, EventType.JUDGE_FLIP, -1), "仅乐不思蜀翻开判定牌");

        boolean blWindowAfterLebuFlip = false;
        for (int i = 0; i < nullUids.size(); i++) {
            int uid = nullUids.get(i);
            int beforeIdx = indexOfJudgeBefore(e, uid);
            if (beforeIdx >= 0) {
                assertTrue(nullHistorySizes.get(i) <= beforeIdx + 1, "无懈请求发生在该延时锦囊 JUDGE_BEFORE 之前");
            }
            if (uid == lebu.getUid()) {
                assertTrue(nullHistorySizes.get(i) <= lebuFlipIdx, "乐不思蜀翻牌后不再有任何针对乐的无懈请求");
            }
            if (uid == bl.getUid() && nullHistorySizes.get(i) > lebuFlipIdx) {
                blWindowAfterLebuFlip = true;
            }
        }
        assertTrue(blWindowAfterLebuFlip, "下一张兵粮在自己的判定前仍正常开窗口（对照证明窗口未全局关闭）");
    }

    private static Map<Integer, Integer> snapshotHp(GameEngine e) {
        Map<Integer, Integer> map = new HashMap<>();
        for (Player p : e.getState().getSeats()) {
            map.put(p.getSeatId(), p.getHp());
        }
        return map;
    }

    private static int scopeOf(Request req) {
        return Integer.parseInt(req.getContext().getOrDefault("scopeTargetSeatId",
                String.valueOf(req.getTargetSeatId())));
    }

    private static int cardCancelCount(GameEngine e, int cardUid, int targetSeatId) {
        return (int) e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_CANCELLED && ev.getCard() != null
                        && ev.getCard().getUid() == cardUid && ev.getTargetSeatId() == targetSeatId)
                .count();
    }

    private static long countEvent(GameEngine e, EventType type, int cardUid) {
        return e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == type && (cardUid < 0
                        || (ev.getCard() != null && ev.getCard().getUid() == cardUid)))
                .count();
    }

    private static int indexOfJudgeBefore(GameEngine e, int judgeCardUid) {
        List<GameEvent> hist = e.getEventBus().getHistory();
        for (int i = 0; i < hist.size(); i++) {
            if (hist.get(i).getType() == EventType.JUDGE_BEFORE && hist.get(i).getCard() != null
                    && hist.get(i).getCard().getUid() == judgeCardUid) {
                return i;
            }
        }
        return -1;
    }

    private static int indexOfType(GameEngine e, EventType type) {
        List<GameEvent> hist = e.getEventBus().getHistory();
        for (int i = 0; i < hist.size(); i++) {
            if (hist.get(i).getType() == type) {
                return i;
            }
        }
        return -1;
    }

    private static RequestDecision decidePlayWith(GameEngine e, Player me) {
        Request req = Request.of(RequestType.PLAY, me.getSeatId(), me.getSeatId(), 0,
                new ArrayList<>(me.getHand()), 0, 1, Map.of());
        return AiPlayerController.SHARED.respond(e.getState(), req);
    }

    private static List<Player> ringFrom(GameEngine e, Player actor, boolean includeSelf) {
        List<Player> seats = e.getState().getSeats();
        List<Player> out = new ArrayList<>();
        int start = seats.indexOf(actor);
        for (int k = 0; k < seats.size(); k++) {
            Player p = seats.get((start + k) % seats.size());
            if (!p.isDead() && (includeSelf || p.getSeatId() != actor.getSeatId())) {
                out.add(p);
            }
        }
        return out;
    }
}
