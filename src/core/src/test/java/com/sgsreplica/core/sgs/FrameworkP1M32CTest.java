package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.CardFrame;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-2C P1 框架能力单测：TARGET_MODIFY 改选、国色/奇袭/急救转化、护驾/激将/救援主公技与鬼才多人改判。 */
class FrameworkP1M32CTest {

    private static GameEngine clean(long seed, Phase phase) {
        return GeneralSkillTestSupport.clean(seed, phase);
    }

    private static GameEngine cleanCustom(long seed, int[] countries, Phase phase) {
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < countries.length; i++) {
            heroes.add(new Hero(200 + i, "自定义" + i, 4, List.of(), 1, countries[i]));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, TestSupport.mixedDeck(220));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.getJudgeArea().clear();
            p.setMaxHp(8);
            p.setHp(8);
            p.setIdentity(Identity.REBEL);
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setPhase(phase);
        return e;
    }

    private static Player seat(GameEngine e, int idx) {
        return e.getState().getSeats().get(idx);
    }

    private static void makeLord(GameEngine e, Player lord) {
        for (Player p : e.getState().getSeats()) {
            p.setIdentity(p.getSeatId() == lord.getSeatId() ? Identity.LORD : Identity.REBEL);
        }
    }

    private static int indexOf(GameEngine e, Player p) {
        return e.getState().getSeats().indexOf(p);
    }

    private static void playDirectSha(GameEngine e, Player from, Player to, Card sha) {
        from.getHand().remove(sha);
        e.getResolutionStack().push(new CardFrame(sha, from.getSeatId(), List.of(to.getSeatId()), 0, -1));
        e.drainResolutionStack();
    }

    private static long countEvent(GameEngine e, EventType type, String key, String value) {
        long n = 0;
        for (GameEvent ev : e.getEventBus().getHistory()) {
            if (ev.getType() == type && value.equals(ev.getAttributes().get(key))) {
                n++;
            }
        }
        return n;
    }

    private static AbstractSkill redirectSkill(String id, java.util.function.Function<SkillContext, Integer> fn) {
        return new AbstractSkill(id, "改选替身", 9601, Set.of(SkillTag.TRIGGERED), 20,
                TriggerTiming.TARGET_MODIFY) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return "target_redirect".equals(ctx.getPurpose()) && fn.apply(ctx) != null;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                Integer to = fn.apply(ctx);
                if (to != null) {
                    ctx.setNumeric("retargetSeatId", to);
                }
            }
        };
    }

    @Test
    void targetModifyTrickRedirectsBeforeWuxieWindow() {
        GameEngine e = clean(70001L, Phase.PLAY);
        Player me = GeneralSkillTestSupport.current(e);
        Player t1 = GeneralSkillTestSupport.other(me, 1, e);
        Player t2 = GeneralSkillTestSupport.other(me, 2, e);
        Player wuxer = GeneralSkillTestSupport.other(me, 3, e);
        Card c1 = GeneralSkillTestSupport.give(t1, 71001, "杀", Suit.SPADE, 3);
        Card c2 = GeneralSkillTestSupport.give(t2, 71002, "桃", Suit.HEART, 5);
        Card wuxie = GeneralSkillTestSupport.give(wuxer, 71003, "无懈可击", Suit.SPADE, 11);
        AtomicInteger redirects = new AtomicInteger();
        e.getSkillEngine().registerSkill(me.getSeatId(), new AbstractSkill(
                "tr-redir", "重定向替身", 9601, Set.of(SkillTag.TRIGGERED), 20,
                TriggerTiming.TARGET_MODIFY) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return "target_redirect".equals(ctx.getPurpose());
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                redirects.incrementAndGet();
                ctx.setNumeric("retargetSeatId", t2.getSeatId());
            }
        });
        e.setController(wuxer.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.NULLIFICATION
                    && Integer.parseInt(req.getContext().get("scopeTargetSeatId")) == t2.getSeatId()) {
                return RequestDecision.ofCard(wuxie.getUid());
            }
            return RequestDecision.pass();
        });
        Card guohe = GeneralSkillTestSupport.give(me, 71004, "过河拆桥", Suit.CLUB, 12);
        e.playCard(guohe.getUid(), List.of(t1.getSeatId()));
        assertTrue(t1.getHand().contains(c1), "原目标 t1 的牌不被拆");
        assertTrue(t2.getHand().contains(c2), "改选后的目标 t2 被无懈抵消后牌保留");
        assertEquals(1, redirects.get(), "同一游标槽位只询问一次改选");
        assertEquals(1, countEvent(e, EventType.CARD_TARGETED, "retarget", "true"));
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev ->
                ev.getType() == EventType.CARD_CANCELLED && ev.getTargetSeatId() == t2.getSeatId()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, guohe.getUid()));
    }

    @Test
    void targetModifyTrickRedirectWithoutWuxieSettlesOnlyNewTarget() {
        GameEngine e = clean(70002L, Phase.PLAY);
        Player me = GeneralSkillTestSupport.current(e);
        Player t1 = GeneralSkillTestSupport.other(me, 1, e);
        Player t2 = GeneralSkillTestSupport.other(me, 2, e);
        Card c1 = GeneralSkillTestSupport.give(t1, 71101, "杀", Suit.SPADE, 3);
        Card c2 = GeneralSkillTestSupport.give(t2, 71102, "桃", Suit.HEART, 5);
        e.getSkillEngine().registerSkill(me.getSeatId(),
                redirectSkill("tr-redir2", ctx -> ctx.getTarget().getSeatId() == t1.getSeatId()
                        ? t2.getSeatId() : null));
        Card guohe = GeneralSkillTestSupport.give(me, 71103, "过河拆桥", Suit.CLUB, 12);
        e.playCard(guohe.getUid(), List.of(t1.getSeatId()));
        assertTrue(t1.getHand().contains(c1), "原目标 t1 不受影响");
        assertFalse(t2.getHand().contains(c2), "新目标 t2 的牌被过河拆桥移除");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, c2.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, guohe.getUid()));
    }

    @Test
    void targetModifyMultiTargetPreservesEarlierSettledSlots() {
        GameEngine e = clean(70003L, Phase.PLAY);
        Player me = GeneralSkillTestSupport.current(e);
        Player t1 = GeneralSkillTestSupport.other(me, 1, e);
        Player t2 = GeneralSkillTestSupport.other(me, 2, e);
        Player t3 = GeneralSkillTestSupport.other(me, 3, e);
        Player t4 = GeneralSkillTestSupport.other(me, 4, e);
        AtomicInteger redirects = new AtomicInteger();
        e.getSkillEngine().registerSkill(me.getSeatId(), new AbstractSkill(
                "multi-redir", "多目标改选替身", 9601, Set.of(SkillTag.TRIGGERED), 20,
                TriggerTiming.TARGET_MODIFY) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return "target_redirect".equals(ctx.getPurpose())
                        && ctx.getTarget().getSeatId() == t2.getSeatId();
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                redirects.incrementAndGet();
                ctx.setNumeric("retargetSeatId", t4.getSeatId());
            }
        });
        Card nanman = GeneralSkillTestSupport.give(me, 71201, "南蛮入侵", Suit.SPADE, 7);
        e.playCard(nanman.getUid(), List.of(t1.getSeatId(), t2.getSeatId(), t3.getSeatId()));
        assertEquals(7, t1.getHp(), "游标之前已结算目标只扣 1 血不被重复结算");
        assertEquals(8, t2.getHp(), "被改走的原目标不结算");
        assertEquals(7, t4.getHp(), "新目标被正常结算一次扣 1 血");
        assertEquals(7, t3.getHp(), "后续目标继续正常结算");
        assertEquals(1, redirects.get(), "只有 t2 槽位触发一次改选");
    }

    @Test
    void targetModifyShaSkipsWuxieAndRunsShaResponseChain() {
        GameEngine e = clean(70004L, Phase.PLAY);
        Player me = GeneralSkillTestSupport.current(e);
        Player t1 = GeneralSkillTestSupport.other(me, 1, e);
        Player t2 = GeneralSkillTestSupport.other(me, 2, e);
        Player wuxer = GeneralSkillTestSupport.other(me, 3, e);
        AtomicInteger wuxieAsks = new AtomicInteger();
        GeneralSkillTestSupport.give(wuxer, 71301, "无懈可击", Suit.HEART, 12);
        e.setController(wuxer.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.NULLIFICATION) {
                wuxieAsks.incrementAndGet();
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        Card shan = GeneralSkillTestSupport.give(t2, 71302, "闪", Suit.DIAMOND, 8);
        e.setController(t2.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHAN && req.getCandidates().contains(shan)) {
                return RequestDecision.ofCard(shan.getUid());
            }
            return RequestDecision.pass();
        });
        Card sha = GeneralSkillTestSupport.give(me, 71303, "杀", Suit.SPADE, 7);
        e.getSkillEngine().registerSkill(me.getSeatId(), redirectSkill("sha-redir",
                ctx -> ctx.getCard() != null && ctx.getCard().isSha() ? t2.getSeatId() : null));
        int t1Hp = t1.getHp();
        e.playCard(sha.getUid(), List.of(t1.getSeatId()));
        assertEquals(0, wuxieAsks.get(), "杀不走无懈窗口");
        assertEquals(t1Hp, t1.getHp(), "原目标不受伤");
        assertEquals(8, t2.getHp(), "新目标出闪抵消杀不受伤");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, shan.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, sha.getUid()));
    }

    @Test
    void targetModifyTrickCannotLandOnProhibitedTarget() {
        GameEngine e = clean(70005L, Phase.PLAY);
        Player me = GeneralSkillTestSupport.current(e);
        Player t1 = GeneralSkillTestSupport.other(me, 1, e);
        Player t2 = GeneralSkillTestSupport.other(me, 2, e);
        Card c1 = GeneralSkillTestSupport.give(t1, 71401, "杀", Suit.SPADE, 3);
        Card c2 = GeneralSkillTestSupport.give(t2, 71402, "桃", Suit.HEART, 5);
        e.getSkillEngine().registerSkill(t2.getSeatId(), new AbstractSkill(
                "prot-stub", "禁选替身", 9602, Set.of(SkillTag.LOCKED), 20,
                TriggerTiming.TARGET_PROHIBIT) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getCard() != null && ctx.getCard().getSpellId() == Card.SPELL_GUOHE
                        && ctx.getTarget() != null && ctx.getTarget().getSeatId() == t2.getSeatId();
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                ctx.setFlag("prohibited", true);
            }
        });
        e.getSkillEngine().registerSkill(me.getSeatId(),
                redirectSkill("tr-redir3", ctx -> t2.getSeatId()));
        Card guohe = GeneralSkillTestSupport.give(me, 71403, "过河拆桥", Suit.CLUB, 12);
        e.playCard(guohe.getUid(), List.of(t1.getSeatId()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, c1.getUid()), "禁选新目标改选被拒绝，t1 正常结算");
        assertTrue(t2.getHand().contains(c2));
    }

    @Test
    void guoSeDiamondToLebuViewStaysUntilJudgeDone() {
        GameEngine e = clean(73001L, Phase.PLAY);
        Player dq = GeneralSkillTestSupport.current(e);
        Player target = GeneralSkillTestSupport.other(dq, 1, e);
        GeneralSkillTestSupport.attach(e, dq.getSeatId(), 60);
        Card dShan = GeneralSkillTestSupport.give(dq, 73001, "闪", Suit.DIAMOND, 8);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(dShan.getUid()),
                List.of(target.getSeatId())));
        e.playConvertedCard(Card.SPELL_LEBU, List.of(dShan.getUid()), List.of(target.getSeatId()));
        assertEquals(0, GeneralSkillTestSupport.countInDiscard(e, dShan.getUid()), "驻留判定区时不入弃牌堆");
        assertTrue(target.getJudgeArea().contains(dShan));
        assertTrue(dShan.isLebu() && dShan.hasConvertView(), "判定前保留乐不思蜀临时视图");
        assertEquals(dShan.getOriginalSpellId(), Card.SPELL_SHAN);

        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(73009, "判黑", Suit.SPADE, 5));
        e.getState().setCurrentPlayerIndex(indexOf(e, target));
        e.getState().setPhase(Phase.JUDGE);
        e.step();
        assertTrue(target.getTurnFlags().isPhaseSkipped(Phase.PLAY), "非红桃乐不思蜀判定成功跳过出牌");
        assertFalse(target.getJudgeArea().contains(dShan));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, dShan.getUid()));
        assertEquals(Card.SPELL_SHAN, dShan.getSpellId());
        assertFalse(dShan.hasConvertView(), "判定完成入弃牌后恢复原型");
    }

    @Test
    void guoSeWuxieCancelledBeforeJudgeRestoresOriginalInDiscard() {
        GameEngine e = clean(73002L, Phase.PLAY);
        Player dq = GeneralSkillTestSupport.current(e);
        Player target = GeneralSkillTestSupport.other(dq, 1, e);
        Player wuxer = GeneralSkillTestSupport.other(dq, 3, e);
        GeneralSkillTestSupport.attach(e, dq.getSeatId(), 60);
        Card dShan = GeneralSkillTestSupport.give(dq, 73101, "闪", Suit.DIAMOND, 8);
        Card wuxie = GeneralSkillTestSupport.give(wuxer, 73102, "无懈可击", Suit.HEART, 1);
        e.playConvertedCard(Card.SPELL_LEBU, List.of(dShan.getUid()), List.of(target.getSeatId()));
        e.setController(wuxer.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.NULLIFICATION
                    && "0".equals(req.getContext().get("chainDepth"))
                    && "乐不思蜀".equals(req.getContext().get("targetCardName"))) {
                return RequestDecision.ofCard(wuxie.getUid());
            }
            return RequestDecision.pass();
        });
        e.getState().setCurrentPlayerIndex(indexOf(e, target));
        e.getState().setPhase(Phase.JUDGE);
        e.step();
        assertFalse(target.getTurnFlags().isPhaseSkipped(Phase.PLAY), "被无懈抵消的乐不思蜀不跳过出牌");
        assertTrue(target.getJudgeArea().isEmpty());
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, dShan.getUid()));
        assertEquals(Card.SPELL_SHAN, dShan.getSpellId());
        assertEquals("闪", dShan.getName());
        assertFalse(dShan.hasConvertView());
    }

    @Test
    void guoSeRejectsNonDiamondAndDuplicateLebuAndShunshouRestoresOriginal() {
        GameEngine e = clean(73003L, Phase.PLAY);
        Player dq = GeneralSkillTestSupport.current(e);
        Player t1 = GeneralSkillTestSupport.other(dq, 1, e);
        Player stealer = GeneralSkillTestSupport.other(dq, 2, e);
        GeneralSkillTestSupport.attach(e, dq.getSeatId(), 60);
        Card redTao = GeneralSkillTestSupport.give(dq, 73201, "桃", Suit.HEART, 7);
        Card blackSha = GeneralSkillTestSupport.give(dq, 73202, "杀", Suit.SPADE, 9);
        assertFalse(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(redTao.getUid()), List.of(t1.getSeatId())));
        assertFalse(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(blackSha.getUid()), List.of(t1.getSeatId())));

        Card dupCard = GeneralSkillTestSupport.give(dq, 73203, "闪", Suit.DIAMOND, 2);
        t1.getJudgeArea().add(Card.of(73204, "乐不思蜀", Suit.HEART, 6));
        assertFalse(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(dupCard.getUid()),
                List.of(t1.getSeatId())), "目标判定区已有乐不思蜀不可再国色");
        t1.getJudgeArea().clear();

        Card dShan = GeneralSkillTestSupport.give(dq, 73205, "闪", Suit.DIAMOND, 4);
        e.playConvertedCard(Card.SPELL_LEBU, List.of(dShan.getUid()), List.of(t1.getSeatId()));
        assertEquals(1, t1.getJudgeArea().size());
        Card shunshou = GeneralSkillTestSupport.give(stealer, 73206, "顺手牵羊", Suit.HEART, 11);
        e.getState().setCurrentPlayerIndex(indexOf(e, stealer));
        e.getState().setPhase(Phase.PLAY);
        e.playCard(shunshou.getUid(), List.of(t1.getSeatId()));
        assertTrue(stealer.getHand().contains(dShan), "顺手牵羊拿到国色转化乐");
        assertEquals(Card.SPELL_SHAN, dShan.getSpellId(), "拿到手牌后恢复为原牌【闪】");
        assertEquals("闪", dShan.getName());
        assertFalse(dShan.hasConvertView());
        assertTrue(t1.getJudgeArea().isEmpty());
    }

    @Test
    void qiXiBlackHandAndBlackEquipConvertToGuohe() {
        GameEngine e = clean(74001L, Phase.PLAY);
        Player gn = GeneralSkillTestSupport.current(e);
        Player t1 = GeneralSkillTestSupport.other(gn, 1, e);
        Player t2 = GeneralSkillTestSupport.other(gn, 2, e);
        GeneralSkillTestSupport.attach(e, gn.getSeatId(), 57);
        Card t1Card = GeneralSkillTestSupport.give(t1, 74011, "桃", Suit.HEART, 3);
        Card bSha = GeneralSkillTestSupport.give(gn, 74001, "杀", Suit.SPADE, 7);
        e.playConvertedCard(Card.SPELL_GUOHE, List.of(bSha.getUid()), List.of(t1.getSeatId()));
        assertFalse(t1.getHand().contains(t1Card), "奇袭转化过河拆桥拆掉目标牌");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, bSha.getUid()));
        assertEquals("杀", bSha.getName());
        assertFalse(bSha.hasConvertView());
        GameEvent useEv = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_USE && ev.getCard() == bSha)
                .reduce((a, b) -> b).orElseThrow();
        assertEquals("true", useEv.getAttributes().get("converted"));
        assertEquals("qixi", useEv.getAttributes().get("skill"));
        assertEquals("SPADE", useEv.getAttributes().get("suit"));
        assertEquals("1", useEv.getAttributes().get("origSpellId"));

        Card bWeapon = new Card(74002, 74002, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null);
        gn.equip(bWeapon, EquipSlot.WEAPON, 3);
        GeneralSkillTestSupport.give(t2, 74012, "闪", Suit.DIAMOND, 5);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_GUOHE, List.of(bWeapon.getUid()),
                List.of(t2.getSeatId())));
        e.playConvertedCard(Card.SPELL_GUOHE, List.of(bWeapon.getUid()), List.of(t2.getSeatId()));
        assertTrue(gn.getEquipment(EquipSlot.WEAPON).isEmpty(), "黑色装备可作为奇袭代价离场");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, bWeapon.getUid()));
        assertTrue(t2.getHand().isEmpty());

        Card redShan = GeneralSkillTestSupport.give(gn, 74003, "闪", Suit.HEART, 2);
        assertFalse(e.canPlayConvertedCard(Card.SPELL_GUOHE, List.of(redShan.getUid()),
                List.of(t1.getSeatId())), "红色牌不可奇袭");
    }

    @Test
    void jiJiuOffTurnRedEquipAndHandSaveDying() {
        // A: 回合外红色手牌急救救队友
        GameEngine e = cleanCustom(75001L, new int[]{4, 4, 1, 2, 3}, Phase.PLAY);
        Player ht = seat(e, 1);
        Player victim = seat(e, 2);
        GeneralSkillTestSupport.attach(e, ht.getSeatId(), 64);
        e.getState().setCurrentPlayerIndex(0);
        Card redShan = GeneralSkillTestSupport.give(ht, 75011, "闪", Suit.HEART, 7);
        e.setController(ht.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(redShan.getUid());
            }
            return RequestDecision.pass();
        });
        victim.setHp(1);
        e.dealDamage(victim, seat(e, 4), 1, "normal", null);
        assertEquals(1, victim.getHp(), "华佗回合外红桃闪当桃救回濒死角色");
        assertFalse(ht.getHand().contains(redShan));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, redShan.getUid()));
        assertEquals(Card.SPELL_SHAN, redShan.getSpellId());
        assertFalse(redShan.hasConvertView());
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev ->
                ev.getType() == EventType.CARD_PLAY && "jijiu".equals(ev.getAttributes().get("skill"))));

        // B: 回合外红色装备急救自救
        GameEngine e2 = cleanCustom(75002L, new int[]{4, 4, 1, 2, 3}, Phase.PLAY);
        Player ht2 = seat(e2, 1);
        GeneralSkillTestSupport.attach(e2, ht2.getSeatId(), 64);
        e2.getState().setCurrentPlayerIndex(3);
        Card redHorse = new Card(75012, 75012, 17, "赤兔", Suit.DIAMOND, 5, 5, 0, false, null);
        ht2.equip(redHorse, EquipSlot.HORSE_MINUS, 0);
        e2.setController(ht2.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH
                    && req.getContext().get("convertTaoUids") != null
                    && req.getContext().get("convertTaoUids").contains(String.valueOf(redHorse.getUid()))) {
                return RequestDecision.ofCard(redHorse.getUid());
            }
            return RequestDecision.pass();
        });
        ht2.setHp(1);
        e2.dealDamage(ht2, seat(e2, 4), 1, "normal", null);
        assertEquals(1, ht2.getHp(), "华佗回合外红装备急救自救成功");
        assertTrue(ht2.getEquipment(EquipSlot.HORSE_MINUS).isEmpty());
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e2, redHorse.getUid()));
        assertEquals("赤兔", redHorse.getName());
    }

    @Test
    void jiJiuOwnTurnRejectedAndConvertPeachRequestWorks() {
        GameEngine e = cleanCustom(75003L, new int[]{4, 4, 1, 2, 3}, Phase.PLAY);
        Player ht = seat(e, 1);
        GeneralSkillTestSupport.attach(e, ht.getSeatId(), 64);
        Card redCard = GeneralSkillTestSupport.give(ht, 75021, "闪", Suit.HEART, 4);
        e.getState().setCurrentPlayerIndex(1);
        assertTrue(e.queryConvertibleMaterials(ht, Card.SPELL_TAO, "dying_peach").isEmpty(),
                "华佗自己回合内不可急救");
        assertFalse(e.canPlayConvertedCard(Card.SPELL_TAO, List.of(redCard.getUid()),
                List.of(ht.getSeatId())), "出牌阶段不可把红牌当桃主动吃");

        e.getState().setCurrentPlayerIndex(0);
        assertEquals(1, e.queryConvertibleMaterials(ht, Card.SPELL_TAO, "dying_peach").size());
        e.setController(ht.getSeatId(), (st, req) -> {
            assertEquals(RequestType.PEACH, req.getType(), "桃转化响应用 PEACH 请求类型");
            return RequestDecision.ofCard(redCard.getUid());
        });
        int used = e.respondWithConvertedCards(ht, seat(e, 0), Card.SPELL_TAO, "dying_peach", "ji_jiu_peach", 1);
        assertEquals(1, used);
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, redCard.getUid()));
        assertEquals("闪", redCard.getName());
    }

    @Test
    void huJiaWeiAllyProxyShanRespondsAndOtherCountryIgnored() {
        GameEngine e = cleanCustom(76001L, new int[]{1, 3, 1, 4, 2}, Phase.PLAY);
        Player lord = seat(e, 0);
        Player wuMate = seat(e, 1);
        Player weiMate = seat(e, 2);
        Player src = seat(e, 3);
        makeLord(e, lord);
        GeneralSkillTestSupport.attach(e, lord.getSeatId(), 43);
        Card wuShan = GeneralSkillTestSupport.give(wuMate, 76001, "闪", Suit.HEART, 2);
        Card weiShan = GeneralSkillTestSupport.give(weiMate, 76002, "闪", Suit.DIAMOND, 9);
        Card sha = GeneralSkillTestSupport.give(src, 76003, "杀", Suit.SPADE, 7);
        AtomicBoolean wuAsked = new AtomicBoolean(false);
        e.setController(wuMate.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHAN && "hujia".equals(req.getContext().get("purpose"))) {
                wuAsked.set(true);
                return RequestDecision.ofCard(wuShan.getUid());
            }
            return RequestDecision.pass();
        });
        e.setController(weiMate.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHAN && "hujia".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(weiShan.getUid());
            }
            return RequestDecision.pass();
        });
        int lordHp = lord.getHp();
        playDirectSha(e, src, lord, sha);
        assertEquals(lordHp, lord.getHp(), "护驾出闪抵消杀，曹操不掉血");
        assertFalse(wuAsked.get(), "非魏势力角色不被护驾询问");
        assertFalse(weiMate.getHand().contains(weiShan));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, weiShan.getUid()));
        assertTrue(wuMate.getHand().contains(wuShan));
        assertEquals(1, countEvent(e, EventType.CARD_PLAY, "proxy", "hujia"));
    }

    @Test
    void huJiaBeforeBaguaAndBaguaFallbackWhenNoWeiShan() {
        GameEngine e = cleanCustom(76002L, new int[]{1, 4, 1, 4, 2}, Phase.PLAY);
        Player lord = seat(e, 0);
        Player weiMate = seat(e, 2);
        Player src = seat(e, 3);
        makeLord(e, lord);
        GeneralSkillTestSupport.attach(e, lord.getSeatId(), 43);
        Card bg = new Card(76101, 76101, 16, "八卦阵", Suit.SPADE, 2, 4, 0, false, null);
        lord.equip(bg, EquipSlot.ARMOR, 0);
        e.getSkillEngine().syncEquipmentSkills();
        Card weiShan = GeneralSkillTestSupport.give(weiMate, 76102, "闪", Suit.DIAMOND, 9);
        e.setController(lord.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM && "bagua".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        AtomicBoolean weiOffer = new AtomicBoolean(true);
        e.setController(weiMate.getSeatId(), (st, req) -> {
            if (weiOffer.get() && req.getType() == RequestType.SHAN
                    && "hujia".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(weiShan.getUid());
            }
            return RequestDecision.pass();
        });
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(76999, "判红", Suit.HEART, 3));
        playDirectSha(e, src, lord, GeneralSkillTestSupport.give(src, 76103, "杀", Suit.SPADE, 5));
        assertEquals(0, countEvent(e, EventType.JUDGE_FLIP, "judgeKind", "bagua"), "护驾已供闪时不再判八卦");

        weiOffer.set(false);
        playDirectSha(e, src, lord, GeneralSkillTestSupport.give(src, 76104, "杀", Suit.SPADE, 6));
        assertEquals(1, countEvent(e, EventType.JUDGE_FLIP, "judgeKind", "bagua"),
                "护驾无人响应时曹操自己八卦阵兜底判定");
        assertEquals(lord.getMaxHp(), lord.getHp());
    }

    @Test
    void huJiaSkippedWhenRenWangBlocksBlackShaOrTieQiForbidsShan() {
        GameEngine e = cleanCustom(76003L, new int[]{1, 4, 1, 4, 2}, Phase.PLAY);
        Player lord = seat(e, 0);
        Player weiMate = seat(e, 2);
        Player src = seat(e, 3);
        makeLord(e, lord);
        GeneralSkillTestSupport.attach(e, lord.getSeatId(), 43);
        Card rw = new Card(76105, 76105, 200, "仁王盾", Suit.CLUB, 2, 4, 0, false, null);
        lord.equip(rw, EquipSlot.ARMOR, 0);
        e.getSkillEngine().syncEquipmentSkills();
        AtomicInteger hujiaAsks = new AtomicInteger();
        e.setController(weiMate.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHAN && "hujia".equals(req.getContext().get("purpose"))) {
                hujiaAsks.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        Card blackSha = GeneralSkillTestSupport.give(src, 76106, "杀", Suit.SPADE, 8);
        playDirectSha(e, src, lord, blackSha);
        assertEquals(0, hujiaAsks.get(), "仁王盾挡黑杀在护驾之前，不询问护驾");

        lord.unequip(EquipSlot.ARMOR);
        GeneralSkillTestSupport.give(src, 76107, "杀", Suit.HEART, 9);
        Card redSha = src.getHand().get(src.getHand().size() - 1);
        src.getHand().remove(redSha);
        e.getSkillEngine().registerSkill(src.getSeatId(), new AbstractSkill(
                "tieqi-stub", "铁骑禁闪替身", 9603, Set.of(SkillTag.TRIGGERED), 20,
                TriggerTiming.CARD_RESPONSE_READY) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getCard() != null && ctx.getCard().isSha();
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                ctx.setFlag("forbidShan", true);
            }
        });
        e.getResolutionStack().push(new CardFrame(redSha, src.getSeatId(), List.of(lord.getSeatId()), 0, -1));
        e.drainResolutionStack();
        assertEquals(0, hujiaAsks.get(), "铁骑禁闪在护驾之前，不询问护驾直接扣血");
        assertEquals(lord.getMaxHp() - 1, lord.getHp());
    }

    @Test
    void jiJiangActivePlayShaUsesLordShaUsedAndProxyCard() {
        GameEngine e = cleanCustom(77001L, new int[]{2, 1, 2, 4, 3}, Phase.PLAY);
        Player lord = seat(e, 0);
        Player wei = seat(e, 1);
        Player shu = seat(e, 2);
        Player target = seat(e, 4);
        makeLord(e, lord);
        GeneralSkillTestSupport.attach(e, lord.getSeatId(), 32);
        Card sword = new Card(77005, 77005, 30, "麒麟弓", Suit.HEART, 5, 3, 0, false, null);
        lord.equip(sword, EquipSlot.WEAPON, 5);
        Card weiSha = GeneralSkillTestSupport.give(wei, 77001, "杀", Suit.SPADE, 3);
        Card shuSha = GeneralSkillTestSupport.give(shu, 77002, "杀", Suit.DIAMOND, 6);
        AtomicBoolean weiAsked = new AtomicBoolean(false);
        e.setController(wei.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHA) {
                weiAsked.set(true);
                return RequestDecision.ofCard(weiSha.getUid());
            }
            return RequestDecision.pass();
        });
        e.setController(shu.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.SHA && "jijiang".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(shuSha.getUid());
            }
            return RequestDecision.pass();
        });
        e.playLordProxySha(List.of(target.getSeatId()));
        assertEquals(1, lord.getTurnFlags().getShaUsed(), "主动激将消耗的杀计入刘备 shaUsed");
        assertTrue(lord.getTurnFlags().isShaUsedOrPlayed());
        assertFalse(weiAsked.get(), "非蜀势力角色不被激将询问");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, shuSha.getUid()));
        assertTrue(wei.getHand().contains(weiSha));
        GameEvent useEv = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_USE && "jijiang".equals(ev.getAttributes().get("proxy")))
                .findFirst().orElseThrow();
        assertEquals(lord.getSeatId(), useEv.getActorSeatId(), "杀使用者归属刘备");
        assertEquals(String.valueOf(shu.getSeatId()), useEv.getAttributes().get("proxySeat"));
                assertEquals("DIAMOND", useEv.getAttributes().get("suit"), "原牌花色进 trace");
        assertEquals("1", useEv.getAttributes().get("origSpellId"));
        assertThrows(IllegalStateException.class, () -> e.playLordProxySha(List.of(target.getSeatId())),
                "出杀次数已达上限时不可再次主动激将");

        // 无盟友代打：try 返回 false 且零消耗
        GameEngine e2 = cleanCustom(77002L, new int[]{2, 4, 2, 4, 3}, Phase.PLAY);
        Player lord2 = seat(e2, 0);
        makeLord(e2, lord2);
        GeneralSkillTestSupport.attach(e2, lord2.getSeatId(), 32);
        lord2.equip(new Card(77006, 77006, 30, "麒麟弓", Suit.HEART, 5, 3, 0, false, null),
                EquipSlot.WEAPON, 5);
        Player shu2 = seat(e2, 2);
        GeneralSkillTestSupport.give(shu2, 77003, "杀", Suit.CLUB, 7);
        assertFalse(e2.tryPlayLordProxySha(List.of(seat(e2, 4).getSeatId())));
        assertEquals(0, lord2.getTurnFlags().getShaUsed());
        assertEquals(1, shu2.getHand().size(), "无盟友代打时蜀将手牌不损失");
    }

    @Test
    void jiuYuanWuCountryPeachOnDyingLordHealsExtraOneAndCapsMaxHp() {
        GameEngine e = cleanCustom(78001L, new int[]{3, 3, 2, 4, 1}, Phase.PLAY);
        Player lord = seat(e, 0);
        Player wuMate = seat(e, 1);
        makeLord(e, lord);
        GeneralSkillTestSupport.attach(e, lord.getSeatId(), 54);
        lord.setMaxHp(6);
        lord.setHp(1);
        Card tao = GeneralSkillTestSupport.give(wuMate, 78001, "桃", Suit.HEART, 3);
        e.setController(wuMate.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH && req.getCandidates().contains(tao)) {
                return RequestDecision.ofCard(tao.getUid());
            }
            return RequestDecision.pass();
        });
        e.getState().setCurrentPlayerIndex(3);
        e.dealDamage(lord, seat(e, 4), 1, "normal", null);
        assertEquals(2, lord.getHp(), "其他吴势力角色救濒死孙权回复体力+1（0->2）");

        // 上限截断：maxHp=1 时回复 2 只回到 1
        lord.setHp(0);
        lord.setMaxHp(1);
        assertEquals(1, e.recoverHp(lord, wuMate, 1, "dying_save"), "回复量不超过体力上限");
        assertEquals(1, lord.getHp());

        // 非吴势力只回 1；孙权自救（非其他角色）也不触发 +1
        GameEngine e2 = cleanCustom(78002L, new int[]{3, 2, 3, 4, 1}, Phase.PLAY);
        Player lord2 = seat(e2, 0);
        Player nonWu = seat(e2, 1);
        makeLord(e2, lord2);
        GeneralSkillTestSupport.attach(e2, lord2.getSeatId(), 54);
        lord2.setHp(1);
        lord2.setMaxHp(6);
        Card tao2 = GeneralSkillTestSupport.give(nonWu, 78002, "桃", Suit.HEART, 4);
        e2.setController(nonWu.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(tao2.getUid());
            }
            return RequestDecision.pass();
        });
        e2.getState().setCurrentPlayerIndex(3);
        e2.dealDamage(lord2, seat(e2, 4), 1, "normal", null);
        assertEquals(1, lord2.getHp(), "非吴势力角色用桃只回复 1 点");
        lord2.setHp(0);
        assertEquals(1, e2.recoverHp(lord2, lord2, 1, "dying_save"), "自救不享受其他吴势力加成");
    }

    @Test
    void guiCaiMultiReplacersEachOnceInTurnOrderAndIsReplacedKept() {
        GameEngine e = clean(79001L, Phase.PLAY);
        e.getState().setCurrentPlayerIndex(1);
        Player judgeOwner = seat(e, 1);
        Player r2 = seat(e, 2);
        Player r4 = seat(e, 4);
        Player r0 = seat(e, 0);
        GeneralSkillTestSupport.attach(e, r2.getSeatId(), 48);
        GeneralSkillTestSupport.attach(e, r4.getSeatId(), 48);
        GeneralSkillTestSupport.attach(e, r0.getSeatId(), 48);

        Card rep2 = GeneralSkillTestSupport.give(r2, 79101, "桃", Suit.HEART, 5);
        Card rep4 = GeneralSkillTestSupport.give(r4, 79102, "杀", Suit.SPADE, 9);
        Card rep0 = GeneralSkillTestSupport.give(r0, 79103, "闪", Suit.HEART, 12);
        Card spare2 = GeneralSkillTestSupport.give(r2, 79105, "杀", Suit.CLUB, 3);
        Card spare4 = GeneralSkillTestSupport.give(r4, 79106, "杀", Suit.CLUB, 4);
        Card decoy0 = GeneralSkillTestSupport.give(r0, 79104, "杀", Suit.CLUB, 5);
        List<Integer> visitOrder = new ArrayList<>();

        e.setController(r2.getSeatId(), guicaiController(2, rep2, visitOrder));
        e.setController(r4.getSeatId(), guicaiController(4, rep4, visitOrder));
        e.setController(r0.getSeatId(), guicaiController(0, rep0, visitOrder));

        Card init = Card.of(79109, "判黑", Suit.SPADE, 4);
        GeneralSkillTestSupport.putJudgeSequence(e, init);
        var r = e.runSkillJudge(judgeOwner, null, "guicai_multi", (c, p) -> c != null && c.isRed());
        assertTrue(r.success(), "最后改判的红心牌生效判定为红");
        assertTrue(r.replaced(), "isReplaced 保留全局改过标记");
        assertEquals(rep0.getUid(), r.effectiveFlipped().getUid(), "按当前回合角色起顺序最后一个改判者生效");
        assertEquals(List.of(2, 4, 0), visitOrder, "从当前回合角色(index=1)起按行动顺序依次询问每人一次");
        assertEquals(1, countEvent(e, EventType.JUDGE_FLIP, "judgeKind", "guicai_multi"), "只翻一次判定牌");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, init.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, rep2.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, rep4.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, rep0.getUid()));
        assertEquals(List.of(spare2), r2.getHand(), "第一次改判只用 1 张手牌");
        assertEquals(List.of(spare4), r4.getHand(), "第一次改判只用 1 张手牌");
        assertEquals(List.of(decoy0), r0.getHand(), "未选作改判的手牌保留不动");

        // 新的一次判定每人仍可再改判一次
        visitOrder.clear();
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(79110, "判黑2", Suit.SPADE, 7));
        e.runSkillJudge(judgeOwner, null, "guicai_multi", (c, p) -> c != null && c.isRed());
        assertEquals(List.of(2, 4, 0), visitOrder, "下一次新判定重新按顺序各可改一次");
        assertEquals(2, countEvent(e, EventType.JUDGE_FLIP, "judgeKind", "guicai_multi"));
        assertEquals(0, e.getEventBus().getHistory().stream().filter(ev ->
                ev.getType() == EventType.JUDGE_FLIP && "guicai_multi".equals(ev.getAttributes().get("judgeKind")))
                .count() - 2);
    }

    private static com.sgsreplica.core.sgs.resolution.PlayerController guicaiController(
            int idx, Card pick, List<Integer> visitOrder) {
        return (st, req) -> {
            if (req.getType() == RequestType.CONFIRM && "guicai".equals(req.getContext().get("purpose"))) {
                if (!visitOrder.contains(idx)) {
                    visitOrder.add(idx);
                }
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "guicai_card".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        };
    }
}
