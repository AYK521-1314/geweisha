package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventBus;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.SkillCodes;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.CardRules;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JudgeVictoryEventM31Test {
    @Test
    void lebuJudgeSuitSkillBranchesAndPhaseSkip() {
        GameEngine dummy = M31Support.cleanPlayGame(1299L);
        Player p = dummy.getState().getSeats().get(0);
        assertFalse(CardRules.lebuJudgeSuccess(Card.of(1, "杀", Suit.HEART, 3), p), "红桃判定不生效");
        assertTrue(CardRules.lebuJudgeSuccess(Card.of(2, "杀", Suit.DIAMOND, 3), p));
        assertTrue(CardRules.lebuJudgeSuccess(Card.of(3, "杀", Suit.SPADE, 3), p));
        assertTrue(CardRules.lebuJudgeSuccess(Card.of(4, "杀", Suit.CLUB, 3), p));
        p.getSkills().add(SkillCodes.OU_XIANG_XIAO_LE);
        assertFalse(CardRules.lebuJudgeSuccess(Card.of(5, "杀", Suit.CLUB, 3), p), "藕香小乐优先使判定不生效");
        p.getSkills().add(SkillCodes.BOSS_YIN_SHOU);
        assertFalse(CardRules.lebuJudgeSuccess(Card.of(6, "杀", Suit.CLUB, 3), p), "藕香优先于 BOSS 反转");
        p.getSkills().remove(SkillCodes.OU_XIANG_XIAO_LE);
        assertTrue(CardRules.lebuJudgeSuccess(Card.of(7, "杀", Suit.HEART, 3), p), "BOSS 三兽反转一次红桃为生效");
        assertFalse(CardRules.lebuJudgeSuccess(Card.of(8, "杀", Suit.SPADE, 3), p), "BOSS 反转黑桃为不生效");

        GameEngine e = M31Support.cleanStackGame(1301L, Phase.JUDGE);
        Player cur = e.getState().getCurrentPlayer();
        Card lebu = Card.of(81001, "乐不思蜀", Suit.CLUB, 6);
        cur.getJudgeArea().add(lebu);
        M31Support.setJudgeTop(e, Suit.SPADE, 5);
        assertEquals(Phase.DRAW, e.step(), "判定阶段执行完进入 DRAW");
        assertTrue(cur.getTurnFlags().isPhaseSkipped(Phase.PLAY), "非红桃乐不思蜀写入 PLAY 跳过标记");
        assertEquals(Phase.DISCARD, e.step(), "下一次 step 跳过 PLAY 直达 DISCARD");
        assertEquals(2, cur.getHand().size(), "只摸了 DRAW 的 2 张牌，PLAY 被跳过");
        assertTrue(cur.getJudgeArea().isEmpty());
        assertTrue(TestSupport.hasCardInDiscard(e, 81001));
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.PHASE_START
                        && "PLAY".equals(ev.getAttributes().get("phase"))
                        && "true".equals(ev.getAttributes().get("skipped"))));

        GameEngine heartGame = M31Support.cleanStackGame(1302L, Phase.JUDGE);
        Card heartLebu = Card.of(81002, "乐不思蜀", Suit.HEART, 6);
        heartGame.getState().getCurrentPlayer().getJudgeArea().add(heartLebu);
        M31Support.setJudgeTop(heartGame, Suit.HEART, 8);
        heartGame.step();
        assertFalse(heartGame.getState().getCurrentPlayer().getTurnFlags().isPhaseSkipped(Phase.PLAY));
        assertEquals(Phase.PLAY, heartGame.step(), "红桃判定不生效，正常进入 PLAY");
    }

    @Test
    void bingliangR06ClubMissNonClubSkipAndDistancePrecheck() {
        GameEngine club = M31Support.cleanStackGame(1303L, Phase.JUDGE);
        club.getState().getCurrentPlayer().getJudgeArea().add(Card.of(82001, "兵粮寸断", Suit.CLUB, 1));
        M31Support.setJudgeTop(club, Suit.CLUB, 4);
        assertEquals(Phase.DRAW, club.step(), "梅花判定 R06 为 false，不跳过摸牌");

        GameEngine heart = M31Support.cleanStackGame(1304L, Phase.JUDGE);
        heart.getState().getCurrentPlayer().getJudgeArea().add(Card.of(82002, "兵粮寸断", Suit.CLUB, 1));
        M31Support.setJudgeTop(heart, Suit.HEART, 9);
        assertEquals(Phase.PLAY, heart.step(), "非梅花判定 R06 为 true，直接跳过 DRAW 进入 PLAY");
        assertEquals(0, heart.getState().getCurrentPlayer().getHand().size(), "跳过摸牌手牌数不增");

        GameEngine e = M31Support.cleanPlayGame(1305L);
        Player actor = e.getState().getCurrentPlayer();
        Player adjacent = e.getState().getSeats().get(1);
        assertTrue(adjacent != actor);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        Card bl1 = TestSupport.addCard(actor, 82101, "兵粮寸断", Suit.CLUB, 2);
        // 依官方规则更正：兵粮“距离为 1 以内”，无马邻座 dis=1<=1 直接可用
        e.playCard(bl1.getUid(), List.of(adjacent.getSeatId()));
        assertEquals(1, adjacent.getJudgeArea().size(), "依官方规则更正：无 -1 马邻座 dis=1 兵粮即可用");
        Card bl2 = TestSupport.addCard(actor, 82102, "兵粮寸断", Suit.CLUB, 3);
        assertThrows(IllegalStateException.class, () -> e.playCard(bl2.getUid(), List.of(adjacent.getSeatId())),
                "目标判定区已有兵粮时拒绝同名再放入");
        assertTrue(actor.getHand().stream().anyMatch(c -> c.getUid() == bl2.getUid()), "预检失败不移除手牌");
    }

    @Test
    void lightningMissTransfersToNextAliveAndHitDyingRescueJudgesOnce() {
        GameEngine miss = M31Support.cleanStackGame(1306L, Phase.JUDGE);
        Player owner = miss.getState().getCurrentPlayer();
        int ownerIdx = miss.getState().getCurrentPlayerIndex();
        Player nextSeat = miss.getState().getSeats().get((ownerIdx + 1) % miss.getState().getSeats().size());
        nextSeat.setDead(true);
        Player nextAlive = miss.getState().getSeats().get((ownerIdx + 2) % miss.getState().getSeats().size());
        Card sd = Card.of(83001, "闪电", Suit.SPADE, 2);
        owner.getJudgeArea().add(sd);
        M31Support.setJudgeTop(miss, Suit.HEART, 5);
        miss.step();

        assertTrue(owner.getJudgeArea().isEmpty());
        assertTrue(nextAlive.getJudgeArea().stream().anyMatch(c -> c.getUid() == 83001),
                "闪电未命中移至下一家存活角色判定区（跳过已死亡座位）");
        assertFalse(TestSupport.hasCardInDiscard(miss, 83001), "未命中传递的闪电不入弃牌堆");
        assertTrue(miss.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.JUDGE_CARD_TRANSFER
                        && ev.getTargetSeatId() == nextAlive.getSeatId()
                        && ev.getCard() != null && ev.getCard().getUid() == 83001));

        GameEngine hit = M31Support.cleanStackGame(1307L, Phase.JUDGE);
        Player victim = hit.getState().getCurrentPlayer();
        victim.setHp(3);
        Player helper = hit.getState().getSeats().get(1);
        TestSupport.addCard(helper, 83009, "桃", Suit.HEART, 4);
        hit.getState().getCurrentPlayer().getJudgeArea().add(Card.of(83002, "闪电", Suit.SPADE, 1));
        M31Support.setJudgeTop(hit, Suit.SPADE, 5);
        for (Player p : hit.getState().getSeats()) {
            hit.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.PEACH && req.getRequesterSeatId() == helper.getSeatId()
                        && !req.getCandidates().isEmpty()) {
                    return RequestDecision.ofCard(83009);
                }
                return RequestDecision.pass();
            });
        }
        hit.step();
        assertEquals(1, victim.getHp(), "闪电命中扣 3 血至 0 触发濒死，被 1 桃救回 HP=1");
        assertFalse(victim.isDead());
        assertEquals(1, hit.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count(),
                "濒死子帧弹栈后回到判定帧 stage=2 直接结束，绝不二次判定");
        List<GameEvent> dmg = hit.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.DAMAGE && ev.getTargetSeatId() == victim.getSeatId())
                .toList();
        assertEquals(1, dmg.size());
        assertEquals(3, dmg.get(0).getValue());
        assertEquals("thunder", dmg.get(0).getAttributes().get("nature"), "闪电伤害为雷电属性（spell_desc 3 点雷电伤害）");
        assertTrue(TestSupport.hasCardInDiscard(hit, 83002));
        assertEquals(1, hit.getState().getDiscardPile().stream().filter(c -> c.getUid() == 83002).count(),
                "闪电在弃牌堆中只出现一次");
        assertTrue(hit.getResolutionStack().isEmpty());
    }

    @Test
    void delayedTrickCancelledByWuxieBeforeJudgeFlip() {
        GameEngine e = M31Support.cleanStackGame(1308L, Phase.JUDGE);
        Player owner = e.getState().getCurrentPlayer();
        Player b = e.getState().getSeats().get(1);
        Card lebu = Card.of(84001, "乐不思蜀", Suit.CLUB, 7);
        owner.getJudgeArea().add(lebu);
        TestSupport.addCard(b, 84002, "无懈可击", Suit.SPADE, 11);
        M31Support.setJudgeTop(e, Suit.SPADE, 6);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION && req.getRequesterSeatId() == b.getSeatId()) {
                    return RequestDecision.ofCard(84002);
                }
                return RequestDecision.pass();
            });
        }
        e.step();
        assertFalse(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.JUDGE_FLIP),
                "判定前被无懈抵消则不翻判定牌（WuXieKeJi.lua 即将判定提示）");
        assertFalse(e.getState().getCurrentPlayer().getTurnFlags().isPhaseSkipped(Phase.PLAY));
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.CARD_CANCELLED
                        && "judge".equals(ev.getAttributes().get("scope"))));
        assertTrue(TestSupport.hasCardInDiscard(e, 84001) && TestSupport.hasCardInDiscard(e, 84002));
        assertTrue(owner.getJudgeArea().isEmpty());
    }

    @Test
    void lightningPlayCardPrecheckRejectsDuplicateInJudgeArea() {
        GameEngine e = M31Support.cleanPlayGame(1309L);
        Player actor = e.getState().getCurrentPlayer();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        actor.getJudgeArea().add(Card.of(85000, "闪电", Suit.SPADE, 1));
        Card sd = TestSupport.addCard(actor, 85001, "闪电", Suit.SPADE, 2);
        assertThrows(IllegalStateException.class, () -> e.playCard(sd.getUid()),
                "R04 shandianCanUse：判定区已有闪电时不能重复使用闪电");
        assertTrue(actor.getHand().stream().anyMatch(c -> c.getUid() == 85001), "预检失败牌仍在手牌");
        assertEquals(1, actor.getJudgeArea().size());
        assertTrue(e.getResolutionStack().isEmpty());
    }

    @Test
    void officialVictoryLordTraitorRebelBranches() {
        // 1) 反贼全灭但内奸存活不结束，内奸再死后主忠胜
        GameEngine e1 = M31Support.cleanPlayGame(1310L);
        List<Player> rebels = e1.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.REBEL).toList();
        Player traitor = e1.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.TRAITOR).findFirst().orElseThrow();
        assertEquals(2, rebels.size());
        e1.killPlayer(rebels.get(0));
        e1.killPlayer(rebels.get(1));
        assertFalse(e1.getState().isGameOver(), "反贼全灭但内奸仍存活：不触发主忠胜");
        e1.killPlayer(traitor);
        assertTrue(e1.getState().isGameOver());
        assertEquals(Identity.LORD, e1.getState().getWinner());

        // 2) 主公死亡时仅内奸存活 -> 内奸胜
        GameEngine e2 = M31Support.cleanPlayGame(1311L);
        Player lord2 = e2.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.LORD).findFirst().orElseThrow();
        for (Player p : e2.getState().getSeats()) {
            if (p.getIdentity() != Identity.LORD && p.getIdentity() != Identity.TRAITOR) {
                e2.killPlayer(p);
            }
        }
        assertFalse(e2.getState().isGameOver(), "内奸与主公对峙尚未结束");
        e2.killPlayer(lord2);
        assertTrue(e2.getState().isGameOver());
        assertEquals(Identity.TRAITOR, e2.getState().getWinner());

        // 3) 主公死亡时反贼仍存活 -> 反贼胜
        GameEngine e3 = M31Support.cleanPlayGame(1312L);
        Player lord3 = e3.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.LORD).findFirst().orElseThrow();
        e3.killPlayer(lord3);
        assertTrue(e3.getState().isGameOver());
        assertEquals(Identity.REBEL, e3.getState().getWinner());
        assertTrue(e1.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.GAME_OVER));
    }

    @Test
    void askControllerTimeoutDefaultAndMaliciousResponsesConverge() {
        GameEngine e = M31Support.cleanPlayGame(1313L);
        Player p = e.getState().getCurrentPlayer();
        List<Card> cands = List.of(Card.of(86001, "杀", Suit.SPADE, 1), Card.of(86002, "闪", Suit.HEART, 2),
                Card.of(86003, "桃", Suit.HEART, 3));
        Request req = Request.of(RequestType.CHOOSE_CARDS, p.getSeatId(), p.getSeatId(), p.getSeatId(),
                cands, 1, 2, Map.of("purpose", "test"));
        assertEquals(15000, req.getTimeoutMs(), "默认超时时间 15000ms");

        e.setController(p.getSeatId(), (st, r) -> null);
        assertEquals(List.of(86001), e.askController(p.getSeatId(), req).getSelectedCardUids(),
                "控制器返回 null 时采用超时默认（前 minCount 张）");

        e.setController(p.getSeatId(), (st, r) -> new RequestDecision(
                List.of(99999, 86002, 86002, 86001, 86003), List.of(), "use"));
        RequestDecision sanitized = e.askController(p.getSeatId(), req);
        assertEquals(List.of(86002, 86001), sanitized.getSelectedCardUids(),
                "非候选 uid 被剔除、重复 uid 去重、超过 maxCount 截断");

        e.setController(p.getSeatId(), (st, r) -> RequestDecision.pass());
        assertEquals(1, e.askController(p.getSeatId(), req).getSelectedCardUids().size(),
                "minCount=1 时恶意 pass 由引擎按候选顺序补足下限");
        assertThrows(UnsupportedOperationException.class, () -> req.getCandidates().clear());
        assertThrows(IllegalArgumentException.class, () -> Request.of(RequestType.PLAY, p.getSeatId(), 0, 0,
                cands, 3, 1, Map.of()));
    }

    @Test
    void eventBusNestedPublishDepthLimit64AndCustomLimitRecovery() {
        GameEngine e = TestSupport.newGame(1314L);
        EventBus defaultBus = new EventBus(e.getState());
        assertEquals(64, defaultBus.getMaxDepth());
        defaultBus.subscribe(EventType.CARD_DRAW, (ev, ctx) -> ctx.getEventBus().publish(
                GameEvent.of(EventType.CARD_DRAW, 1)));
        assertThrows(IllegalStateException.class, () -> defaultBus.publish(GameEvent.of(EventType.CARD_DRAW, 1)),
                "嵌套 publish 深度达 64 后第 65 层抛 IllegalStateException");
        assertEquals(64, defaultBus.getHistory().size(), "超限事件在写入 history 前被拦截");
        assertEquals(0, defaultBus.getCurrentDepth(), "异常沿 64 层 finally 回退后深度归零");
        defaultBus.publish(GameEvent.of(EventType.CARD_USE, 1));
        assertEquals(65, defaultBus.getHistory().size(), "总线异常恢复后可继续正常发布非递归事件");

        EventBus cleanEdge = new EventBus(e.getState(), 8);
        cleanEdge.subscribe(EventType.CARD_DRAW, (ev, ctx) -> {
            if (ctx.getEventBus().getCurrentDepth() < 8) {
                ctx.getEventBus().publish(GameEvent.of(EventType.CARD_DRAW, 1));
            }
        });
        cleanEdge.publish(GameEvent.of(EventType.CARD_DRAW, 1));
        assertEquals(8, cleanEdge.getHistory().size(), "恰好到达自定义深度上限 8 时不报错且可正常退出");
        assertEquals(0, cleanEdge.getCurrentDepth());

        EventBus custom = new EventBus(e.getState(), 3);
        custom.subscribe(EventType.CARD_DRAW, (ev, ctx) -> ctx.getEventBus().publish(
                GameEvent.of(EventType.CARD_DRAW, 1)));
        assertThrows(IllegalStateException.class, () -> custom.publish(GameEvent.of(EventType.CARD_DRAW, 1)));
        assertEquals(3, custom.getHistory().size());
        assertEquals(0, custom.getCurrentDepth());
    }

    @Test
    void currentPlayerDiesDuringOwnJudgeSkipsRemainingPhases() {
        GameEngine e = M31Support.cleanStackGame(1316L, Phase.JUDGE);
        Player cur = e.getState().getCurrentPlayer();
        cur.setIdentity(Identity.LOYALIST);
        cur.setHp(2);
        cur.getJudgeArea().add(Card.of(88001, "闪电", Suit.SPADE, 1));
        M31Support.setJudgeTop(e, Suit.SPADE, 5);
        e.step();
        assertTrue(cur.isDead(), "当前回合角色被自己判定区闪电扣 3 血（2->-1）无人救而死亡");
        assertEquals(-1, cur.getHp());
        assertFalse(e.getState().isGameOver(), "忠臣回合内死亡不结束全局");
        assertEquals(Phase.PREPARE, e.getState().getPhase(), "死亡后跳过其剩余阶段直接进入下一存活座位 PREPARE");
        assertFalse(e.getState().getCurrentPlayer().isDead(), "新当前回合角色必须存活");
        assertEquals(0, cur.getHand().size(), "死亡角色跳过 DRAW/PLAY/DISCARD，不会往已清空的手牌里摸牌");
    }

}
