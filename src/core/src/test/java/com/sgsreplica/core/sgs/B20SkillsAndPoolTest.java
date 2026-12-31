package com.sgsreplica.core.sgs;

import com.sgsreplica.core.m3.HandCardDamageBonus;
import com.sgsreplica.core.sgs.ai.B20Heroes;
import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.ShenHeroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.session.MatchPlaySupport;
import com.sgsreplica.core.sgs.skill.B20MouHuangGaiSkills;
import com.sgsreplica.core.sgs.skill.B20SkillIds;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** B2-0 P3 谋黄盖烈计/趋舟技能、AI 固定策略、100 池与神典韦/99 池守护测试。 */
class B20SkillsAndPoolTest {
    private static Hero mouhgHero() {
        return new Hero(1682, "谋黄盖", 4, List.of(2758, 2759), 1, 3, 0);
    }

    private GameEngine scene(long seed, Hero main) {
        List<Hero> heroes = new ArrayList<>();
        heroes.add(main);
        for (int i = 0; i < 4; i++) {
            heroes.add(new Hero(600 + i, "陪练" + i, 4, List.of(), 1, 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, StandardDeck.buildWithJunZheng());
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.setHp(p.getMaxHp());
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        return e;
    }

    private static Card putOnTop(GameEngine e, Card c) {
        e.getState().getDrawPile().removeCard(c);
        e.getState().getDrawPile().addTop(c);
        return c;
    }

    /** 自顶向下依次放置 cards[0], cards[1]...。 */
    private static void stackTopInOrder(GameEngine e, List<Card> cards) {
        for (int i = cards.size() - 1; i >= 0; i--) {
            putOnTop(e, cards.get(i));
        }
    }

    private static int firstOtherSeat(GameEngine e, Player self) {
        for (Player p : e.getState().getSeats()) {
            if (p.getSeatId() != self.getSeatId() && !p.isDead()) {
                return p.getSeatId();
            }
        }
        return -1;
    }

    @Test
    void liejiFactoryRegisteredAndTagsMatchClientBadge() {
        assertTrue(GeneralSkillFactory.supports(B20SkillIds.LIE_JI));
        assertTrue(GeneralSkillFactory.supports(B20SkillIds.QU_ZHOU));
        var lieji = GeneralSkillFactory.create(B20SkillIds.LIE_JI);
        var quzhou = GeneralSkillFactory.create(B20SkillIds.QU_ZHOU);
        assertEquals("烈计", lieji.name());
        assertEquals("趋舟", quzhou.name());
        assertTrue(lieji.tags().contains(SkillTag.TRIGGERED));
        assertFalse(lieji.tags().contains(SkillTag.LOCKED), "客户端烈计带「被」标且 ASK 询问，非锁定技");
        assertTrue(quzhou.tags().contains(SkillTag.ACTIVE), "客户端趋舟带「主」标，主动技");
        Hero h = B20Heroes.mouHuangGai();
        assertEquals(4, h.getHpLimit());
        assertEquals(3, h.getCountry());
        assertEquals(List.of(2758, 2759), h.getSkillIds());
    }

    @Test
    void liejiAfterTrickSettlementBuffsHandDamageCardAndBoostsRealDamage() {
        GameEngine e = scene(201L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        Card sha = new Card(90001, 6, 1, "杀", Suit.HEART, 5);
        Card wuzhong = new Card(90002, 33, 7, "无中生有", Suit.HEART, 7);
        Card shan = new Card(90003, 2, 2, "闪", Suit.CLUB, 4);
        owner.getHand().addAll(List.of(sha, wuzhong, shan));
        Player victim = e.getState().getSeats().get(1);
        victim.getHand().clear();
        e.setController(owner.getSeatId(), (st, req) -> {
            if ("b20_lieji".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "ok");
            }
            return RequestDecision.pass();
        });
        e.playCard(wuzhong.getUid(), List.of());
        assertEquals(1, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), sha),
                "使用锦囊结算后手中杀获得 1 层伤害加成");
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), shan));
        int bonusKeyCount = HandCardDamageBonus.snapshotForOwner(e.getState(), owner.getSeatId()).size();
        // 直接对无防具目标走统一伤害管线验证 +1 伤害生效（避免手牌抽到的随机杀干扰）
        int hpBefore = victim.getHp();
        e.dealDamage(victim, owner, 1, "normal", sha);
        assertEquals(2, hpBefore - victim.getHp(), "被烈计标记的杀造成伤害 +1");
        assertTrue(bonusKeyCount >= 1);
    }

    @Test
    void liejiBuffedBonusExpiresAtTurnEndAndDoesNotAffectNextTurn() {
        GameEngine e = scene(202L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        Card sha = new Card(90011, 6, 1, "杀", Suit.SPADE, 6);
        owner.getHand().add(sha);
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(owner).setTarget(owner).setCard(new Card(90012, 33, 7, "无中生有", Suit.HEART, 7)));
        // 默认 pass 控制器拒绝询问 -> 不加成；改为自动确认控制器再触发一次
        e.setController(owner.getSeatId(), (st, req) -> "b20_lieji".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(shaUid(req)), List.of(), "ok") : RequestDecision.pass());
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(owner).setTarget(owner).setCard(new Card(90013, 33, 7, "无中生有", Suit.HEART, 8)));
        assertEquals(1, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), sha));
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(owner).setTarget(owner));
        e.getSkillEngine().onTurnEnded(owner);
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), sha), "回合结束加成立即清除");
        Player victim = e.getState().getSeats().get(1);
        int hpBefore = victim.getHp();
        e.dealDamage(victim, owner, 1, "normal", sha);
        assertEquals(1, hpBefore - victim.getHp(), "下一回合普通杀恢复原伤害");
    }

    @Test
    void liejiOnlyOwnerTrickTriggersAndDeclinePathLeavesHandUnchanged() {
        GameEngine e = scene(203L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        Player opponent = e.getState().getSeats().get(1);
        Card sha = new Card(90021, 6, 1, "杀", Suit.CLUB, 3);
        owner.getHand().add(sha);
        e.setController(owner.getSeatId(), (st, req) -> "b20_lieji".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(shaUid(req)), List.of(), "ok") : RequestDecision.pass());
        // 他人用锦囊不触发本人烈计
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(opponent).setTarget(opponent).setCard(new Card(90022, 7, 7, "无中生有", Suit.HEART, 7)));
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), sha));
        // 非锦囊牌不触发
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(owner).setTarget(owner).setCard(new Card(90023, 2, 2, "闪", Suit.HEART, 2)));
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), sha));
        // 非锁定可选：控制器拒绝时（恢复 pass）无加成
        e.setController(owner.getSeatId(), (st, req) -> RequestDecision.pass());
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(owner).setTarget(owner).setCard(new Card(90024, 5, 5, "过河拆桥", Suit.HEART, 12)));
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), sha));
    }

    @Test
    void liejiStacksTwiceAcrossTwoTriggersOnFourClientDamageTypesOnly() {
        GameEngine e = scene(204L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        List<Card> dmg = List.of(
                new Card(90031, 6, 1, "杀", Suit.HEART, 5),
                new Card(90032, 1, 8, "决斗", Suit.SPADE, 1),
                new Card(90033, 72, 9, "南蛮入侵", Suit.SPADE, 7),
                new Card(90034, 27, 10, "万箭齐发", Suit.HEART, 1),
                new Card(90035, 110, 83, "火攻", Suit.HEART, 2));
        Card wz = new Card(90036, 33, 7, "无中生有", Suit.HEART, 7);
        owner.getHand().addAll(dmg);
        owner.getHand().add(wz);
        e.setController(owner.getSeatId(), (st, req) -> "b20_lieji".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(shaUid(req)), List.of(), "ok") : RequestDecision.pass());
        for (int i = 0; i < 2; i++) {
            e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                    .setActor(owner).setTarget(owner).setCard(new Card(90040 + i, 5, 5, "过河拆桥", Suit.SPADE, 3)));
        }
        for (Card c : dmg) {
            assertEquals(2, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), c));
        }
        assertEquals(0, HandCardDamageBonus.bonusOf(e.getState(), owner.getSeatId(), wz), "无中生有不在客户端五类伤害牌内");
        Player victim = e.getState().getSeats().get(1);
        int hp0 = victim.getHp();
        e.dealDamage(victim, owner, 1, "normal", dmg.get(0));
        assertEquals(3, hp0 - victim.getHp(), "叠加 2 层的杀基础 1 伤害变为 3");
    }

    private static int shaUid(com.sgsreplica.core.sgs.resolution.Request req) {
        return req.getCandidates().isEmpty() ? 0 : req.getCandidates().get(0).getUid();
    }

    @Test
    void quzhouNonShaOptionOneGainAllAndOncePerTurnLimit() {
        GameEngine e = scene(205L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        Card shan1 = new Card(90101, 2, 2, "闪", Suit.HEART, 2);
        Card tao1 = new Card(90102, 3, 3, "桃", Suit.HEART, 6);
        stackTopInOrder(e, List.of(shan1, tao1));
        int[] optCalls = {0};
        e.setController(owner.getSeatId(), (st, req) -> {
            if ("b20_quzhou_opt".equals(req.getContext().get("purpose"))) {
                optCalls[0]++;
                return new RequestDecision(List.of(), List.of(), optCalls[0] == 1 ? "reveal" : "gain");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), B20SkillIds.QU_ZHOU_ACTION, List.of(), null));
        assertEquals(2, optCalls[0], "第一次选再亮、第二次选获得共询问两次");
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getUid() == shan1.getUid()));
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getUid() == tao1.getUid()));
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), B20SkillIds.QU_ZHOU_ACTION, List.of(), null),
                "出牌阶段限一次，第二次发动被拒绝");
    }

    @Test
    void quzhouOptionTwoRepeatedRevealStopsAtAliveCountAndGainsAll() {
        GameEngine e = scene(206L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        int alive = e.getState().getAliveCount();
        assertEquals(5, alive);
        List<Card> nonSha = new ArrayList<>();
        for (int i = 0; i < alive + 3; i++) {
            nonSha.add(new Card(90200 + i, 2, 2, "闪", Suit.CLUB, i + 1));
        }
        stackTopInOrder(e, nonSha);
        int deckBefore = e.getState().getDrawPile().size();
        int handBefore = owner.getHand().size();
        e.setController(owner.getSeatId(), (st, req) -> {
            if ("b20_quzhou_opt".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(), "reveal");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), B20SkillIds.QU_ZHOU_ACTION, List.of(), null));
        assertEquals(handBefore + alive, owner.getHand().size(), "全部选择再亮时最多亮存活人数张并全部获得");
        assertEquals(deckBefore - alive, e.getState().getDrawPile().size(), "亮牌次数严格不超过存活人数");
    }

    @Test
    void quzhouFirstRevealedShaIsUsedAgainstLegalTarget() {
        GameEngine e = scene(207L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        int targetSeat = firstOtherSeat(e, owner);
        Player target = e.getState().getSeatById(targetSeat);
        target.getHand().clear();
        Card sha = new Card(90301, 6, 1, "杀", Suit.SPADE, 9);
        putOnTop(e, sha);
        int hpBefore = target.getHp();
        e.setController(owner.getSeatId(), (st, req) -> {
            if ("sn_seat:quzhou_sha".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(targetSeat), "ok");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), B20SkillIds.QU_ZHOU_ACTION, List.of(), null));
        assertFalse(owner.getHand().contains(sha), "亮出的杀直接结算使用而非留手");
        assertEquals(1, owner.getTurnFlags().getShaUsed());
        assertTrue(hpBefore - target.getHp() >= 1 || e.getState().isGameOver(), "目标未出闪则受到该杀伤害");
    }

    @Test
    void quzhouLaterShaDiscardsEarlierNonShaPerClientLuaAndUsesSha() {
        GameEngine e = scene(208L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        int targetSeat = firstOtherSeat(e, owner);
        e.getState().getSeatById(targetSeat).getHand().clear();
        Card nonSha = new Card(90401, 2, 2, "闪", Suit.HEART, 8);
        Card sha2 = new Card(90402, 6, 1, "雷杀", Suit.CLUB, 6);
        Card realSha2 = sha2.getSpellId() == 1 ? sha2 : new Card(90402, 6, 1, "杀", Suit.CLUB, 6);
        stackTopInOrder(e, List.of(nonSha, realSha2));
        e.setController(owner.getSeatId(), (st, req) -> {
            String p = req.getContext().get("purpose");
            if ("b20_quzhou_opt".equals(p)) {
                return new RequestDecision(List.of(), List.of(), "reveal");
            }
            if ("sn_seat:quzhou_sha".equals(p)) {
                return new RequestDecision(List.of(), List.of(targetSeat), "ok");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), B20SkillIds.QU_ZHOU_ACTION, List.of(), null));
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == nonSha.getUid()),
                "冲帆后续亮出杀时，此前亮出的非杀牌按客户端 Lua 说明弃置入弃牌堆");
        assertFalse(owner.getHand().stream().anyMatch(c -> c.getUid() == nonSha.getUid()));
        assertFalse(owner.getHand().stream().anyMatch(c -> c.getUid() == realSha2.getUid()));
    }

    @Test
    void quzhouShaNoLegalTargetFallbackGainsToHandAndOutsidePlayPhaseRejected() {
        GameEngine e = scene(209L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        e.getState().setPhase(Phase.PREPARE);
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), B20SkillIds.QU_ZHOU_ACTION, List.of(), null));
        assertFalse(B20MouHuangGaiSkills.canActivateQuZhou(e, owner));
        e.getState().setPhase(Phase.PLAY);
        Card sha = new Card(90501, 6, 1, "杀", Suit.HEART, 10);
        putOnTop(e, sha);
        owner.getTurnFlags().setShaUsed(99); // 模拟本回合出杀次数已达上限导致无合法目标
        e.setController(owner.getSeatId(), (st, req) -> {
            if ("b20_quzhou_opt".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(), "gain");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), B20SkillIds.QU_ZHOU_ACTION, List.of(), null));
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getUid() == sha.getUid()),
                "无合法杀目标时兜底将亮出牌收入手牌，不抛异常不丢牌");
    }

    @Test
    void aiFixedStrategyDecidesAndExecutesQuZhouOnceThenStops() {
        GameEngine e = scene(210L, mouhgHero());
        Player owner = e.getState().getCurrentPlayer();
        Map<String, String> attrs = new HashMap<>();
        Set<String> attempted = new HashSet<>();
        MatchPlaySupport.putB20ActiveAttrs(e, owner, attrs, attempted);
        assertEquals("true", attrs.get("b20QuZhou"));
        var req = com.sgsreplica.core.sgs.resolution.Request.of(
                com.sgsreplica.core.sgs.resolution.RequestType.PLAY, owner.getSeatId(), owner.getSeatId(), 0,
                List.of(), 0, 0, attrs);
        var decision = AiPlayerController.SHARED.respond(e.getState(), req);
        assertEquals(B20SkillIds.QU_ZHOU_ACTION, decision.getAction());
        String[] err = new String[1];
        assertTrue(MatchPlaySupport.executePlay(e, owner, decision, err), "AI 决策趋舟执行成功: " + err[0]);
        attempted.add(B20SkillIds.QU_ZHOU_ACTION);
        Map<String, String> attrs2 = new HashMap<>();
        MatchPlaySupport.putB20ActiveAttrs(e, owner, attrs2, attempted);
        assertEquals("false", attrs2.get("b20QuZhou"), "发动后预检关闭防止重复提议");
    }

    @Test
    void pool100HasExact100WithSingleMouhgAndSingleShenDianWeiAnd99Untouched() {
        List<Hero> p100 = B20Heroes.mixedPool100();
        assertEquals(100, p100.size());
        assertEquals(100, new HashSet<>(p100.stream().map(Hero::getGeneralId).toList()).size());
        assertEquals(99, ShenHeroes.mixedPool99().size(), "旧 99 池不受 B2-0 任何影响");
        long mhg = p100.stream().filter(h -> h.getGeneralId() == 1682).count();
        long sdw = p100.stream().filter(h -> h.getGeneralId() == 218).count();
        assertEquals(1, mhg);
        assertEquals(1, sdw, "神典韦 218 已在 99 池内，不重复添加");
        Hero sdwHero = p100.stream().filter(h -> h.getGeneralId() == 218).findFirst().orElseThrow();
        assertEquals(List.of(337, 338, 339), sdwHero.getSkillIds(), "神典韦技能列表零改动");
        assertEquals(5, sdwHero.getCountry());
        assertEquals(4, sdwHero.getHpLimit());
    }

    @Test
    void pool100TwentyGameSelfPlaySmokeZeroExceptionsAndIllegalAi() {
        var batch = SelfPlayRunner.runJunZhengBatch(20, 20261229L, B20Heroes.mixedPool100());
        assertEquals(0, batch.exceptionCount, batch.failureDetails.toString());
        assertEquals(0, batch.illegalAiAttemptsTotal);
        assertEquals(0, batch.maxStepsExceededCount);
    }

    @Test
    void shenDianWeiSkillIdsUnchangedInGeneralSkillFactory() {
        for (int sid : new int[]{337, 338, 339}) {
            assertTrue(GeneralSkillFactory.supports(sid));
        }
        Hero from99 = ShenHeroes.mixedPool99().stream().filter(h -> h.getGeneralId() == 218)
                .findFirst().orElseThrow();
        assertEquals(List.of(337, 338, 339), from99.getSkillIds());
    }

    @Test
    void deterministicTwoRunsOfSameGameStateTraceEqualWithLieJiAndQuZhou() {
        String[] traces = new String[2];
        for (int i = 0; i < 2; i++) {
            var r = SelfPlayRunner.runGame(GameConfig.standard5(20261228L), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B20Heroes.mixedPool100());
            traces[i] = r.stateTrace() + "|" + r.traceHash();
        }
        assertEquals(traces[0], traces[1]);
    }
}
