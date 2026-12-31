package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.sgsreplica.core.sgs.skill.B2P02TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2 第 2 包 cid 901~914（界廖化~界简雍）逐将单测。 */
class B2Pack2Heroes901to914Test {
    private static void emitPhase(GameEngine e, Phase ph, Player actor, TriggerTiming timing) {
        e.getSkillEngine().emit(timing, new SkillContext(e, timing).setActor(actor).setTarget(actor).setPhase(ph));
    }

    private static DamageContext synthDmg(Player src, Player victim, int amount, Card card) {
        return new DamageContext(victim, src, amount, "normal", card);
    }

    // ---------- 901 界廖化 ----------
    @Test
    void dangXianLosesOneHpTakesShaFromDiscardAndRunsExtraPlayPhase() {
        GameEngine e = scene(901, 90101L);
        Player o = p(e, 1);
        o.setMaxHp(4);
        o.setHp(4);
        o.getHand().clear();
        Card sha = c(950, "杀", Suit.HEART, 5);
        e.getState().getDiscardPile().add(sha);
        Phase beforePhase = e.getState().getPhase();
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(o).setTarget(o));
        assertEquals(3, o.getHp(), "当先锁定失去 1 点体力（FAQ：无杀也失去）");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 950), "从弃牌堆获得一张杀");
        assertEquals(beforePhase, e.getState().getPhase(), "额外阶段结束后恢复原阶段");
        assertEquals(1, e.getState().getGlobalMark("tm:b2DxDone:1"));
    }

    @Test
    void dangXianAfterFuLiLoseHpOptionalStillRunsExtraPhase() {
        GameEngine e = scene(901, 90102L);
        Player o = p(e, 1);
        o.setMaxHp(4);
        o.setHp(4);
        e.getState().setGlobalMark("lim:1402:1", 1);
        e.setController(1, (st, req) -> "b2_dangxian_cost_opt".equals(req.getContext().get("purpose"))
                ? RequestDecision.pass() : defaultDecision(req));
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(o).setTarget(o));
        assertEquals(4, o.getHp(), "伏枥修改后可以不失去体力（DescModify）");
        assertEquals(1, e.getState().getGlobalMark("tm:b2DxDone:1"), "额外阶段主体仍执行");
    }

    @Test
    void fuLiDyingRescuesToXCountriesDrawsToXFlipsWhenX3AndLimitedOnce() {
        GameEngine e = scene(901, 90103L);
        Player o = p(e, 1);
        o.setMaxHp(4);
        o.setHp(0);
        int[] countries = {2, 1, 3, 1, 1};
        for (int i = 0; i < 5; i++) {
            Player pl = p(e, i + 1);
            pl.setGenderCountryOverride(pl.getGender(), countries[i]);
        }
        e.getSkillEngine().emit(TriggerTiming.DYING,
                new SkillContext(e, TriggerTiming.DYING).setActor(o).setTarget(o).setPurpose("dying"));
        assertEquals(3, o.getHp(), "回复至 X=全场势力数 3");
        assertEquals(3, o.getHand().size(), "手牌摸至 X=3 张");
        assertTrue(o.isFaceDown(), "X>=3 翻面");
        assertEquals(1, e.getState().getGlobalMark("lim:1402:1"));
        o.setHp(0);
        e.getSkillEngine().emit(TriggerTiming.DYING,
                new SkillContext(e, TriggerTiming.DYING).setActor(o).setTarget(o).setPurpose("dying"));
        assertEquals(0, o.getHp(), "限定技伏枥只发动一次");
    }

    // ---------- 902 界郭淮 ----------
    @Test
    void jingCeCountMeetsHpSingleChoiceExtraDraw() {
        GameEngine e = scene(902, 90201L);
        Player o = p(e, 1);
        o.setHp(2);
        o.getHand().clear();
        for (int i = 0; i < 2; i++) {
            Card c = c(100 + i, "杀", Suit.HEART, 3 + i);
            o.recordTurnUsedCard("BASIC");
            e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                    new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o).setCard(c));
        }
        e.setController(1, (st, req) -> "sn_opt:b2p2_jingce_mode".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(), "draw") : defaultDecision(req));
        e.getState().setPhase(Phase.END);
        emitPhase(e, Phase.END, o, TriggerTiming.PHASE_START);
        assertEquals(2, o.getHand().size(), "精策额外摸牌阶段摸 2 张");
        assertEquals(Phase.END, e.getState().getPhase(), "额外阶段后恢复原阶段");
        assertEquals(1, e.getState().getGlobalMark("tm:b2JcDone:1"));
    }

    @Test
    void jingCeSuitCountAlsoMeetsHpRunsBothDrawAndPlay() {
        GameEngine e = scene(902, 90202L);
        Player o = p(e, 1);
        o.setHp(2);
        o.getHand().clear();
        Card a = c(100, "杀", Suit.HEART, 3), b = c(101, "决斗", Suit.SPADE, 4);
        o.recordTurnUsedCard("BASIC");
        o.recordTurnUsedCard("TRICK");
        for (Card c : List.of(a, b)) {
            e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                    new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o).setCard(c));
        }
        e.getState().setPhase(Phase.END);
        emitPhase(e, Phase.END, o, TriggerTiming.PHASE_START);
        assertEquals(2, o.getHand().size(), "花色数也达标自动执行摸牌+出牌（摸牌主体+2）");
        assertEquals(Phase.END, e.getState().getPhase());
    }

    @Test
    void jingCeBelowUsedCardCountNotTrigger() {
        GameEngine e = scene(902, 90203L);
        Player o = p(e, 1);
        o.setHp(3);
        o.recordTurnUsedCard("BASIC");
        e.getState().setPhase(Phase.END);
        emitPhase(e, Phase.END, o, TriggerTiming.PHASE_START);
        assertEquals(0, o.getHand().size());
        assertEquals(0, e.getState().getGlobalMark("tm:b2JcDone:1"));
    }

    // ---------- 903 界吴懿 ----------
    @Test
    void benXiAccumulatesDistanceMinusOneEachTurnCardUse() {
        GameEngine e = scene(903, 90301L);
        Player o = p(e, 1), t4 = p(e, 4);
        Card c1 = c(100, "杀", Suit.HEART, 3), c2 = c(101, "闪", Suit.DIAMOND, 4);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(c1).setTargetSeatIds(List.of(2)).setPurpose("play_card"));
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(c2).setTargetSeatIds(List.of(2)).setPurpose("play_card"));
        assertEquals(2, e.getState().getGlobalMark("tm:bxDis:1"), "回合内使用 2 张牌累计距离 -2");
        assertEquals(2, e.getSkillEngine().adjustSeatDistance(o, t4, 4), "原距离 4 经两次 -1 后为 2");
    }

    @Test
    void benXiOptionsAddTargetAndIgnoreArmorAppliedToCard() {
        GameEngine e = scene(903, 90302L);
        Player o = p(e, 1);
        Card first = c(100, "杀", Suit.HEART, 5);
        // 先用一张牌叠一层距离-1 使环上距离 2 的角色也归 1
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(first).setTargetSeatIds(List.of(2)).setPurpose("play_card"));
        e.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if (p0.startsWith("sn_opt:b2p2_benxi_pick_0")) {
                return new RequestDecision(List.of(), List.of(), "addTarget");
            }
            if (p0.startsWith("sn_opt:b2p2_benxi_pick_1")) {
                return new RequestDecision(List.of(), List.of(), "ignoreArmor");
            }
            return defaultDecision(req);
        });
        Card second = c(101, "杀", Suit.CLUB, 6);
        SkillContext c2 = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o)
                .setCard(second).setTargetSeatIds(List.of(2)).setPurpose("play_card");
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, c2);
        assertTrue(c2.get("b2TargetSeatOverride") instanceof List<?> l && l.size() == 2,
                "奔袭选 1 目标+1 后目标表覆盖为 2 人");
        assertEquals(1, e.getState().getGlobalMark("tm:b2BxArmor:" + second.getUid()));
        SkillContext sel = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(o)
                .setTarget(p(e, 2)).setCard(second);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, sel);
        assertTrue(sel.getBoolean("ignoreArmor"), "无视防具选项在目标结算时置 ignoreArmor");
    }

    @Test
    void benXiNoOffsetAndDrawDmgOptionsWorkAndOutsideTurnNotCount() {
        GameEngine e = scene(903, 90303L);
        Player o = p(e, 1);
        // 先叠距离到 1
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(c(100, "杀", Suit.HEART, 5)).setTargetSeatIds(List
                    .of(2)).setPurpose("play_card"));
        e.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if (p0.startsWith("sn_opt:b2p2_benxi_pick_0")) {
                return new RequestDecision(List.of(), List.of(), "noOffset");
            }
            if (p0.startsWith("sn_opt:b2p2_benxi_pick_1")) {
                return new RequestDecision(List.of(), List.of(), "drawDmg");
            }
            return defaultDecision(req);
        });
        Card sha = c(101, "杀", Suit.HEART, 6);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(sha).setTargetSeatIds(List.of(2)).setPurpose("play_card"));
        assertTrue(e.getSkillEngine().isResponseForbidden(sha), "不能被抵消标记生效");
        int hBefore = o.getHand().size();
        DamageContext dc = synthDmg(o, p(e, 2), 1, sha);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(o).setTarget(p(e, 2)).setDamage(dc).setCard(sha));
        assertEquals(hBefore + 1, o.getHand().size(), "造成伤害时摸 1 选项摸 1 张");

        e.getState().setCurrentPlayerIndex(1);
        int beforeBx = e.getState().getGlobalMark("tm:bxDis:1");
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(o).setTarget(o).setCard(c(102, "杀", Suit.CLUB, 4)).setTargetSeatIds(List
                    .of(2)).setPurpose("play_card"));
        assertEquals(beforeBx, e.getState().getGlobalMark("tm:bxDis:1"), "非自己回合内用牌不加奔袭距离标记");
    }

    // ---------- 904 界全琮 ----------
    @Test
    void yaoMingThreeOptionsEachOncePerTurn() {
        GameEngine e = scene(904, 90401L);
        Player o = p(e, 1), t = p(e, 2);
        t.getHand().addAll(List.of(c(201, "杀", Suit.HEART, 3), c(202, "杀", Suit.CLUB, 4), c(203, "闪",
            Suit.SPADE, 5)));
        AtomicInteger seq = new AtomicInteger();
        String[] opts = {"opt1", "opt2", "opt3"};
        e.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if ("sn_opt:b2p2_yaoming_opt".equals(p0)) {
                return new RequestDecision(List.of(), List.of(), opts[seq.getAndIncrement() % 3]);
            }
            return defaultDecision(req);
        });
        Card dummy = c(900, "杀", Suit.CLUB, 3);
        for (int i = 0; i < 3; i++) {
            e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                    .setActor(o).setTarget(t).setDamage(synthDmg(o, t, 1, dummy)));
        }
        assertEquals(1, e.getState().getGlobalMark("tm:b2YmOpt:1:1"));
        assertEquals(1, e.getState().getGlobalMark("tm:b2YmOpt:1:2"));
        assertEquals(1, e.getState().getGlobalMark("tm:b2YmOpt:1:3"));
        int tHandAfterThree = t.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(o).setTarget(t).setDamage(synthDmg(o, t, 1, dummy)));
        assertEquals(tHandAfterThree, t.getHand().size(), "三个选项都用过后再受伤不再触发");
    }

    @Test
    void yaoMingOpt3TargetSelfDiscardsUpToTwoDrawsEqual() {
        GameEngine e = scene(904, 90402L);
        Player o = p(e, 1), t = p(e, 3);
        t.getHand().clear();
        t.getHand().addAll(List.of(c(301, "杀", Suit.HEART, 3), c(302, "闪", Suit.CLUB, 4),
                c(303, "桃", Suit.HEART, 5), c(304, "杀", Suit.SPADE, 6)));
        script(e, 1, map("sn_opt:b2p2_yaoming_opt", new RequestDecision(List.of(), List.of(), "opt3"),
                "b2_ym3_target", new RequestDecision(List.of(), List.of(3), "3")));
        script(e, 3, map("b2_ym3_self_drop", RequestDecision.ofCards(List.of(301, 302), List.of())));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(p(e, 2)).setTarget(o).setDamage(synthDmg(p(e, 2), o, 1, c(900, "杀", Suit.CLUB, 3))));
        assertTrue(t.getHand().stream().noneMatch(c -> c.getUid() == 301 || c.getUid() == 302),
                "由目标自己弃置所选 2 张牌（FAQ）");
        assertEquals(4, t.getHand().size(), "弃 2 后摸回等量 2 张");
        assertEquals(1, e.getState().getGlobalMark("tm:b2YmOpt:1:3"));
    }

    @Test
    void yaoMingOptionMarksClearedAtTurnEnd() {
        GameEngine e = scene(904, 90403L);
        e.getState().setGlobalMark("tm:b2YmOpt:1:1", 1);
        e.getSkillEngine().onTurnEnded(p(e, 1));
        assertEquals(0, e.getState().getGlobalMark("tm:b2YmOpt:1:1"), "tm: 前缀每回合结束清除");
    }

    // ---------- 905 界于禁 ----------
    @Test
    void zhenJunNoEquipDiscardedCanChooseTargetDrawBackEqual() {
        GameEngine e = scene(905, 90501L);
        Player o = p(e, 1), t = p(e, 2);
        t.setHp(2);
        t.getHand().clear();
        for (int i = 0; i < 5; i++) {
            t.getHand().add(c(200 + i, "杀", Suit.HEART, 3 + i));
        }
        e.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if ("b2_zhenjun_target".equals(p0)) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if ("b2_zhenjun_drop".equals(p0)) {
                return RequestDecision.ofCards(req.getCandidates().stream().limit(3).map(Card::getUid)
                    .toList(), List.of());
            }
            if ("sn_opt:b2p2_zhenjun_follow".equals(p0)) {
                return new RequestDecision(List.of(), List.of(), "target_draw");
            }
            return defaultDecision(req);
        });
        emitPhase(e, Phase.PREPARE, o, TriggerTiming.PHASE_START);
        assertEquals(5, t.getHand().size(), "X=5-2=3 弃 3 后因无装备牌选目标摸等量 3 张回到 5");
        assertEquals(5, t.getHand().size(), "弃 3 摸回 3 后手牌仍 5");
        assertTrue(t.getHand().stream().noneMatch(c -> c.getUid() >= 200 && c.getUid() <= 202), "被弃的 3 张不在手牌");
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == 200));
    }

    @Test
    void zhenJunWithEquipDiscardedSkipsFollowUpAndSelfDiscardOptionWorks() {
        GameEngine e = scene(905, 90502L);
        Player o = p(e, 1), t = p(e, 2);
        t.setHp(1);
        t.getHand().addAll(List.of(c(201, "杀", Suit.HEART, 3), c(202, "闪", Suit.HEART, 4), c(204, "桃",
            Suit.HEART, 5)));
        Card armor = eq(211, "防具", Suit.CLUB, 5, EquipSlot.ARMOR);
        t.equip(armor, EquipSlot.ARMOR, 0);
        e.getSkillEngine().syncEquipmentSkills();
        AtomicInteger followAsked = new AtomicInteger();
        e.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if ("b2_zhenjun_target".equals(p0)) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if ("b2_zhenjun_drop".equals(p0)) {
                return RequestDecision.ofCards(List.of(211, 201), List.of());
            }
            if ("sn_opt:b2p2_zhenjun_follow".equals(p0)) {
                followAsked.incrementAndGet();
                return new RequestDecision(List.of(), List.of(), "target_draw");
            }
            return defaultDecision(req);
        });
        e.getState().setPhase(Phase.END);
        emitPhase(e, Phase.END, o, TriggerTiming.PHASE_START);
        assertEquals(0, followAsked.get(), "其中有装备牌则不进入后续选项");
        assertEquals(2, t.getHand().size(), "X=手牌3-体力1=2 弃 2 张后手牌剩 2 且无摸回");

        GameEngine e2 = scene(905, 90503L);
        Player o2 = p(e2, 1), t2 = p(e2, 2);
        t2.setHp(1);
        t2.getHand().add(c(201, "杀", Suit.HEART, 3));
        o2.getHand().add(c(101, "杀", Suit.CLUB, 4));
        e2.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if ("b2_zhenjun_target".equals(p0)) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if ("sn_opt:b2p2_zhenjun_follow".equals(p0)) {
                return new RequestDecision(List.of(), List.of(), "self_discard");
            }
            return defaultDecision(req);
        });
        emitPhase(e2, Phase.PREPARE, o2, TriggerTiming.PHASE_START);
        assertEquals(0, o2.getHand().size(), "选项 1：镇军使用者自己弃一张牌");
        assertEquals(0, t2.getHand().size(), "目标被弃 X=1 后不摸牌剩 0 张");
    }

    @Test
    void zhenJunMinXOneWhenHandLessThanHpAndOnlyPrepEndPhases() {
        GameEngine e = scene(905, 90504L);
        Player o = p(e, 1), t = p(e, 2);
        t.setHp(4);
        t.getHand().add(c(201, "杀", Suit.HEART, 3));
        emitPhase(e, Phase.PLAY, o, TriggerTiming.PHASE_START);
        assertEquals(1, t.getHand().size(), "出牌阶段不触发镇军");
        e.setController(1, (st, req) -> "b2_zhenjun_target".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(2), "2") : defaultDecision(req));
        e.getState().setPhase(Phase.END);
        emitPhase(e, Phase.END, o, TriggerTiming.PHASE_START);
        assertEquals(0, t.getHand().size(), "手牌少于体力时 X 至少为 1 弃 1");
    }

    // ---------- 906 界朱然 ----------
    @Test
    void danShouDeclineEarlyDrawLaterAtCountXThenOncePerTurn() {
        GameEngine e = scene(906, 90601L);
        Player o = p(e, 1), attacker = p(e, 2);
        AtomicInteger ask = new AtomicInteger();
        e.setController(1, (st, req) -> {
            if ("b2_danshou_draw".equals(req.getContext().get("purpose"))) {
                int call = ask.getAndIncrement();
                if (call == 0) {
                    return RequestDecision.pass();
                }
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return defaultDecision(req);
        });
        for (int i = 0; i < 3; i++) {
            e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                    new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(attacker).setTarget(o)
                            .setCard(c(800 + i, "杀", Suit.CLUB, 3 + i)));
        }
        assertEquals(2, o.getHand().size(), "第 1 次放弃，第 2 次目标次数 X=2 摸 2 张");
        assertEquals(1, e.getState().getGlobalMark("tm:b2DsDrew:1"), "本回合胆守摸牌已用标记");
    }

    @Test
    void danShouEndStrikeDiscardsEqualToCurrentHandAndDealsOne() {
        GameEngine e = scene(906, 90602L);
        e.getState().setCurrentPlayerIndex(1);
        Player o = p(e, 1), cur = p(e, 2);
        cur.getHand().clear();
        cur.getHand().addAll(List.of(c(201, "杀", Suit.HEART, 3), c(202, "桃", Suit.HEART, 4)));
        o.getHand().addAll(List.of(c(101, "杀", Suit.CLUB, 3), c(102, "杀", Suit.CLUB, 4), c(103, "杀", Suit.CLUB, 5)));
        int curHp0 = cur.getHp();
        script(e, 1, map("b2_danshou_drop", RequestDecision.ofCards(List.of(101, 102), List.of())));
        emitPhase(e, Phase.END, cur, TriggerTiming.PHASE_START);
        assertEquals(curHp0 - 1, cur.getHp(), "弃与其手牌数相同的 2 张牌后对其造成 1 点伤害");
        assertEquals(1, o.getHand().size(), "朱然付出 2 张手牌");
        assertEquals(1, e.getState().getGlobalMark("tm:b2DsStrike:1"));
    }

    @Test
    void danShouStrikeSkipsWhenAlreadyDrewAndZeroHandTargetFreeHit() {
        GameEngine e = scene(906, 90603L);
        e.getState().setCurrentPlayerIndex(1);
        Player o = p(e, 1), cur = p(e, 2);
        e.getState().setGlobalMark("tm:b2DsDrew:1", 1);
        int hp0 = cur.getHp();
        emitPhase(e, Phase.END, cur, TriggerTiming.PHASE_START);
        assertEquals(hp0, cur.getHp(), "本回合已用胆守摸牌则结束阶段不砸伤");

        GameEngine e2 = scene(906, 90604L);
        e2.getState().setCurrentPlayerIndex(1);
        Player cur2 = p(e2, 2);
        cur2.getHand().clear();
        emitPhase(e2, Phase.END, cur2, TriggerTiming.PHASE_START);
        assertEquals(hp0 - 1, cur2.getHp(), "FAQ：当前回合角色 0 手牌时不需弃牌直接受 1 点伤害");
    }

    // ---------- 907 界高顺 ----------
    private static void scriptPindianPick(GameEngine e, int seat, int uid) {
        script(e, seat, map("pindian_card", RequestDecision.ofCard(uid)));
    }

    @Test
    void xianZhenWinArmorIgnoreTargetUnlimitedAndCardNameOnceDamagePlus() {
        GameEngine e = scene(907, 90701L);
        Player o = p(e, 1), t = p(e, 2);
        o.getHand().addAll(List.of(c(101, "杀", Suit.HEART, 13), c(102, "桃", Suit.HEART, 4)));
        t.getHand().add(c(201, "杀", Suit.SPADE, 1));
        t.setMaxHp(10);
        t.setHp(10);
        scriptPindianPick(e, 1, 101);
        scriptPindianPick(e, 2, 201);
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_xianzhen", List.of(2), List.of()));
        assertEquals(2, e.getState().getGlobalMark("tm:b2XzTarget:1"));
        assertTrue(YinLeiSupport.isTargetUnlimited(e.getState(), o, t), "对其使用牌距离次数限制解除标记");
        e.dealDamage(t, o, 1, "normal", c(9001, "杀", Suit.HEART, 5));
        e.dealDamage(t, o, 1, "normal", c(9002, "杀", Suit.HEART, 6));
        e.dealDamage(t, o, 1, "normal", c(9003, "决斗", Suit.SPADE, 1));
        assertEquals(5, t.getHp(), "杀第一次 +1（扣2）、同名杀不再加（扣1）、新牌名决斗 +1（扣2）共扣5");
    }

    @Test
    void xianZhenLoseForbidsShaUseAndExcludesShaFromHandLimit() {
        GameEngine e = scene(907, 90702L);
        Player o = p(e, 1), t = p(e, 2);
        o.getHand().addAll(List.of(c(101, "杀", Suit.HEART, 1), c(102, "杀", Suit.CLUB, 7),
                c(103, "无中生有", Suit.HEART, 3)));
        t.getHand().add(c(201, "杀", Suit.SPADE, 13));
        scriptPindianPick(e, 1, 101);
        scriptPindianPick(e, 2, 201);
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_xianzhen", List.of(2), List.of()));
        assertEquals(1, e.getState().getGlobalMark("tm:b2NoShaUse:1"));
        long nonShaHand = o.getHand().stream().filter(c -> !c.isSha()).count();
        assertEquals((int) nonShaHand, e.countHandCardsForLimit(o), "没赢后【杀】不计入手牌上限");
        int anyShaUid = o.getHand().stream().filter(Card::isSha).findFirst().orElseThrow().getUid();
        assertThrows(IllegalStateException.class, () -> e.playCard(anyShaUid, List.of(2)), "没赢本回合不能用杀");
    }

    @Test
    void jinJiuJiuAsKPointShaAndOthersCannotUseJiuInGaoTurn() {
        GameEngine e = scene(907, 90703L);
        Player o = p(e, 1), other = p(e, 2);
        Card jiu = c(101, "酒", Suit.CLUB, 3);
        o.getHand().add(jiu);
        List<ConversionRule> rules = e.getSkillEngine().queryConversionRules(o, Card.SPELL_SHA, "play");
        ConversionRule jj = rules.stream().filter(r -> r.getSkillId() == 1461).findFirst().orElseThrow();
        assertTrue(jj.matches(jiu) && !jj.isAllowEquip(), "手牌酒可转化为杀");
        Card converted = jiu;
        converted.applyConvertView(Card.SPELL_SHA, "杀", "normal", "b2_jinjjiu");
        SkillContext pd = new SkillContext(e, TriggerTiming.B2_PINDIAN_REVEAL).setActor(o).setTarget(o)
                .setCard(converted).setNumeric("initiatorPoint", 7);
        e.getSkillEngine().emit(TriggerTiming.B2_PINDIAN_REVEAL, pd);
        assertEquals(13, pd.getNumeric("initiatorPoint", 0), "禁酒转化的杀点数视为 K=13");
        e.getState().setCurrentPlayerIndex(0);
        assertTrue(B2P02Support.isJiuUseBanned(e.getState(), other));
        assertTrue(e.getSkillEngine().isB2JiuUseBanned(other));
        assertFalse(B2P02Support.isJiuUseBanned(e.getState(), o), "高顺本人不在禁止之列");
    }

    // ---------- 908 界曹彰 ----------
    @Test
    void jiangChiDraw2NoShaBansUseAndPlayOnlyThisPlayPhase() {
        GameEngine e = scene(908, 90801L);
        Player o = p(e, 1);
        o.getHand().clear();
        e.setController(1, (st, req) -> "sn_opt:b2p2_jiangchi_opt".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(), "draw2_no_sha") : defaultDecision(req));
        emitPhase(e, Phase.PLAY, o, TriggerTiming.PHASE_START);
        assertEquals(2, o.getHand().size(), "将驰选项 1 摸 2");
        assertEquals(1, e.getState().getGlobalMark("tm:b2NoShaUse:1"));
        assertTrue(e.getSkillEngine().filterShaPlayCandidates(1, List.of(c(900, "杀", Suit.HEART, 3))).isEmpty(),
                "本阶段也不能打出杀");
        Card shaInHand = o.getHand().stream().filter(Card::isSha).findFirst()
                .orElseGet(() -> {
                    Card s = c(901, "杀", Suit.HEART, 5);
                    o.getHand().add(s);
                    return s;
                });
        final int uid = shaInHand.getUid();
        assertThrows(IllegalStateException.class, () -> e.playCard(uid, List.of(2)));
        emitPhase(e, Phase.PLAY, o, TriggerTiming.PHASE_END);
        assertEquals(0, e.getState().getGlobalMark("tm:b2NoShaUse:1"), "PLAY 阶段结束解除禁杀");
        assertTrue(e.getSkillEngine().filterShaPlayCandidates(1, List.of(shaInHand)).size() == 1);
    }

    @Test
    void jiangChiDraw1OptionNoBanOncePerTurn() {
        GameEngine e = scene(908, 90802L);
        Player o = p(e, 1);
        o.getHand().clear();
        e.setController(1, (st, req) -> "sn_opt:b2p2_jiangchi_opt".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(), "draw1") : defaultDecision(req));
        emitPhase(e, Phase.PLAY, o, TriggerTiming.PHASE_START);
        assertEquals(1, o.getHand().size());
        assertEquals(0, e.getState().getGlobalMark("tm:b2NoShaUse:1"));
        emitPhase(e, Phase.PLAY, o, TriggerTiming.PHASE_START);
        assertEquals(1, o.getHand().size(), "出牌阶段开始技能本阶段不重复触发");
    }

    @Test
    void jiangChiDiscardBoostGivesShaDistanceAndLimitPlusOne() {
        GameEngine e = scene(908, 90803L);
        Player o = p(e, 1);
        o.getHand().add(c(101, "闪", Suit.HEART, 3));
        e.setController(1, (st, req) -> "sn_opt:b2p2_jiangchi_opt".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(), "discard_boost") : defaultDecision(req));
        emitPhase(e, Phase.PLAY, o, TriggerTiming.PHASE_START);
        assertEquals(0, o.getHand().size(), "选项 3 弃 1 牌");
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(o, c(900, "杀", Suit.HEART, 5)));
        assertTrue(e.getSkillEngine().queryShaLimit(o, c(900, "杀", Suit.HEART, 5), 1) > 1, "次数 +1");
    }

    // ---------- 909 界张嶷 ----------
    @Test
    void wuRongMyShaHisNotShanDealsOneAndCardsStay() {
        GameEngine e = scene(909, 90901L);
        Player o = p(e, 1), t = p(e, 2);
        Card mine = c(101, "杀", Suit.HEART, 7), his = c(201, "桃", Suit.HEART, 3);
        o.getHand().add(mine);
        t.getHand().add(his);
        script(e, 1, map("b2_wurong_my_show", RequestDecision.ofCard(101)));
        script(e, 2, map("b2_wurong_his_show", RequestDecision.ofCard(201)));
        int hp0 = t.getHp();
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_wurong", List.of(2), List.of(101)));
        assertEquals(hp0 - 1, t.getHp(), "你杀对方非闪造成 1 点伤害");
        assertTrue(o.getHand().contains(mine) && t.getHand().contains(his), "展示的两牌均保留不弃");
    }

    @Test
    void wuRongMyNotShaHisShanGainsOneCardFromHandOrEquip() {
        GameEngine e = scene(909, 90902L);
        Player o = p(e, 1), t = p(e, 2);
        Card mine = c(101, "桃", Suit.HEART, 5), his = c(201, "闪", Suit.HEART, 3);
        Card hisOther = c(202, "刀", Suit.CLUB, 7);
        o.getHand().add(mine);
        t.getHand().addAll(List.of(his, hisOther));
        script(e, 1, map("b2_wurong_my_show", RequestDecision.ofCard(101),
                "b2_wurong_gain", RequestDecision.ofCard(202)));
        script(e, 2, map("b2_wurong_his_show", RequestDecision.ofCard(201)));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_wurong", List.of(2), List.of(101)));
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 202), "非杀对闪则获得其区域内 1 牌");
        assertFalse(t.getHand().contains(hisOther));
    }

    @Test
    void wuRongRejectsEmptyHandTargetAndNoMatchNoEffect() {
        GameEngine e = scene(909, 90903L);
        Player t = p(e, 2);
        t.getHand().clear();
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_wurong", List.of(2), List.of()), "FAQ：不能对无手牌角色怃戎");
        t.getHand().add(c(201, "闪", Suit.HEART, 3));
        p(e, 1).getHand().add(c(101, "杀", Suit.HEART, 7));
        script(e, 1, map("b2_wurong_my_show", RequestDecision.ofCard(101)));
        script(e, 2, map("b2_wurong_his_show", RequestDecision.ofCard(201)));
        int hp0 = t.getHp();
        e.triggerActiveSkill(1, "sn_b2p2_wurong", List.of(2), List.of(101));
        assertEquals(hp0, t.getHp(), "你杀对方也闪：不造成伤害也不获牌");
    }

    @Test
    void shiZhiAtOneHpShanToShaAndItsDamageHealsOne() {
        GameEngine e = scene(909, 90904L);
        Player o = p(e, 1), victim = p(e, 2);
        o.setMaxHp(5);
        o.setHp(1);
        Card shan = c(101, "闪", Suit.HEART, 8);
        o.getHand().add(shan);
        List<ConversionRule> rules = e.getSkillEngine().queryConversionRules(o, Card.SPELL_SHA, "play");
        assertTrue(rules.stream().anyMatch(r -> r.getSkillId() == 1439 && r.matches(shan)), "体力 1 闪视为杀");
        o.setHp(2);
        assertTrue(e.getSkillEngine().queryConversionRules(o, Card.SPELL_SHA, "play").stream()
                .noneMatch(r -> r.getSkillId() == 1439), "体力恢复 2 后不再转化");
        o.setHp(1);
        Card szSha = c(102, "杀", Suit.HEART, 8);
        szSha.applyConvertView(Card.SPELL_SHA, "杀", "normal", "b2_shizhi");
        e.dealDamage(victim, o, 1, "normal", szSha);
        assertEquals(2, o.getHp(), "此类杀造成伤害后回复 1 点体力");
    }

    // ---------- 910 界程普 ----------
    @Test
    void liHuoNormalShaConvertedFireDamagesThenLosesOneHpOnceAndFirstCardOutside() {
        GameEngine e = scene(910, 91001L);
        Player o = p(e, 1), victim = p(e, 2);
        o.setHp(4);
        Card sha = c(900, "杀", Suit.HEART, 7);
        SkillContext decl = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o)
                .setCard(sha).setTargetSeatIds(List.of(2)).setPurpose("play_card");
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, decl);
        assertEquals(1, e.getState().getGlobalMark("tm:b2LhFireSha:900"), "普通杀确认改为火杀标记");
        int vHp0 = victim.getHp();
        e.dealDamage(victim, o, 1, "normal", sha);
        assertEquals(vHp0 - 1, victim.getHp());
        e.getState().getDiscardPile().add(sha);
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(o).setTarget(o).setCard(sha));
        assertEquals(3, o.getHp(), "疠火转化火杀造成过伤害后失去 1 点体力（只失 1 次）");
        assertTrue(o.getOutsideCardsForSkill(839).stream().anyMatch(c -> c.getUid() == 900),
                "本回合第一张牌为杀结算后可置武将牌上（外挂 839 组）");
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(o).setTarget(o).setCard(sha));
        assertEquals(3, o.getHp(), "同一张杀不重复失去体力");
    }

    @Test
    void liHuoNaturalFireShaNoHpLossAndCanExtraTarget() {
        GameEngine e = scene(910, 91002L);
        Player o = p(e, 1);
        o.setHp(4);
        Card fireSha = c(901, "杀", Suit.HEART, 5).withNature("fire");
        SkillContext decl = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o)
                .setCard(fireSha).setTargetSeatIds(List.of(2)).setPurpose("play_card");
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, decl);
        assertEquals(0, e.getState().getGlobalMark("tm:b2LhFireSha:901"), "原生火杀不属疠火转化");
        assertTrue(decl.get("b2TargetSeatOverride") instanceof List<?> l && l.size() == 2,
                "火杀可以多选择一个目标");
        e.dealDamage(p(e, 2), o, 1, "fire", fireSha);
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(o).setTarget(o).setCard(fireSha));
        assertEquals(4, o.getHp(), "正常火杀造成伤害不失去体力（FAQ）");
    }

    @Test
    void chunLaoPutShasAsChunAndConsumeFireAndThunderBonuses() {
        GameEngine e = scene(910, 91003L);
        Player o = p(e, 1), victim = p(e, 2);
        o.setMaxHp(5);
        o.setHp(3);
        Card fireSha = c(101, "杀", Suit.HEART, 5).withNature("fire");
        Card thunderSha = c(102, "杀", Suit.SPADE, 6).withNature("thunder");
        o.getHand().addAll(List.of(fireSha, thunderSha));
        script(e, 1, map("b2_chunlao_pick", RequestDecision.ofCards(List.of(101, 102), List.of())));
        emitPhase(e, Phase.PLAY, o, TriggerTiming.PHASE_END);
        assertEquals(2, o.getOutsideCardsForSkill(1411).size(), "出牌阶段结束无醇可放 2 张杀为醇");
        o.getHand().clear();

        script(e, 1, map("b2_chunlao_use_pick", RequestDecision.ofCard(101)));
        victim.setHp(0);
        e.getSkillEngine().emit(TriggerTiming.DYING,
                new SkillContext(e, TriggerTiming.DYING).setActor(victim).setTarget(victim).setPurpose("dying"));
        assertEquals(1, victim.getHp(), "移去一张醇视为濒死角色使用酒回复 1");
        assertEquals(4, o.getHp(), "移去火杀醇你回复 1 点体力");

        int hBefore = o.getHand().size();
        script(e, 1, map("b2_chunlao_use_pick", RequestDecision.ofCard(102)));
        victim.setHp(0);
        e.getSkillEngine().emit(TriggerTiming.DYING,
                new SkillContext(e, TriggerTiming.DYING).setActor(victim).setTarget(victim).setPurpose("dying"));
        assertEquals(hBefore + 2, o.getHand().size(), "移去雷杀醇你摸两张牌");
        assertTrue(o.getOutsideCardsForSkill(1411).isEmpty());
    }

    // ---------- 911 界马谡 ----------
    @Test
    void sanYaoDiscardsKAndDamagesKMaxHpOthersWithoutZhiManSelfCancel() {
        GameEngine e = scene(911, 91101L);
        Player o = p(e, 1);
        for (int i = 2; i <= 5; i++) {
            Player pl = p(e, i);
            int hp = i == 2 || i == 3 ? 5 : (i == 4 ? 3 : 2);
            pl.setMaxHp(hp);
            pl.setHp(hp);
        }
        Card a = c(101, "杀", Suit.HEART, 3), b = c(102, "闪", Suit.CLUB, 4);
        o.getHand().addAll(List.of(a, b));
        e.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if ("b2_zhiman".equals(p0)) {
                return RequestDecision.pass();
            }
            if ("b2_sanyao_cost".equals(p0)) {
                return RequestDecision.ofCards(List.of(101, 102), List.of());
            }
            return defaultDecision(req);
        });
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_sanyao", List.of(), List.of()));
        assertEquals(8, p(e, 2).getHp() + p(e, 3).getHp(), "体力最多的 2 名各扣 1（5+5=10→8）");
        assertEquals(3, p(e, 4).getHp(), "非最高体力角色不受影响");
        assertEquals(2, p(e, 5).getHp());
        assertFalse(e.triggerActiveSkill(1, "sn_b2p2_sanyao", List.of(), List.of()), "出牌阶段限一次");
    }

    @Test
    void sanYaoSingleMaxTargetMustComeFromTopHpSet() {
        GameEngine e = scene(911, 91102L);
        Player o = p(e, 1);
        p(e, 2).setMaxHp(6);
        p(e, 2).setHp(6);
        Card a = c(101, "杀", Suit.HEART, 3);
        o.getHand().add(a);
        e.setController(1, (st, req) -> {
            String p0 = req.getContext().getOrDefault("purpose", "");
            if ("b2_zhiman".equals(p0)) {
                return RequestDecision.pass();
            }
            if ("b2_sanyao_targets".equals(p0)) {
                // 故意选低体力的 3 号：不在合法 top 集合内会被拒绝并兜底选 2 号
                return new RequestDecision(List.of(), List.of(3), "3");
            }
            return defaultDecision(req);
        });
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_sanyao", List.of(), List.of()));
        assertEquals(5, p(e, 2).getHp(), "体力唯一最高者被选为目标");
        assertEquals(4, p(e, 3).getHp(), "非法低血量选择不生效");
    }

    @Test
    void zhiManPreventsAllDamageAndGainsAreaCardOrNothingIfEmpty() {
        GameEngine e = scene(911, 91103L);
        Player o = p(e, 1), v = p(e, 2);
        Card c1 = c(201, "桃", Suit.HEART, 3);
        v.getHand().add(c1);
        o.getHand().clear();
        int vHp0 = v.getHp();
        e.dealDamage(v, o, 2, "normal", c(900, "杀", Suit.CLUB, 5));
        assertEquals(vHp0, v.getHp(), "制蛮防止本次全部 2 点伤害（FAQ）");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 201), "获得其区域内 1 张牌");

        GameEngine e2 = scene(911, 91104L);
        Player o2 = p(e2, 1), v2 = p(e2, 2);
        v2.getHand().clear();
        int v2Hp0 = v2.getHp();
        e2.dealDamage(v2, o2, 2, "normal", c(900, "杀", Suit.CLUB, 5));
        assertEquals(v2Hp0, v2.getHp(), "FAQ：无牌可拿时仍防止全部伤害");
        assertEquals(0, o2.getHand().size());
    }

    // ---------- 912 界孙鲁班 ----------
    @Test
    void zenHuiOptionGiveUserGainsCardAndSetsUserOverride() {
        GameEngine e = scene(912, 91201L);
        Player o = p(e, 1), origT = p(e, 2), z = p(e, 5);
        Card sha = c(100, "杀", Suit.HEART, 7);
        Card zGive = c(501, "桃", Suit.HEART, 4);
        o.getHand().add(sha);
        z.getHand().add(zGive);
        script(e, 1, map("b2_zenhui_z", new RequestDecision(List.of(), List.of(5), "5")));
        script(e, 5, map("sn_opt:b2p2_zenhui_choice", new RequestDecision(List.of(), List.of(), "give_user"),
                "b2_zenhui_give", RequestDecision.ofCard(501)));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o)
                .setCard(sha).setTargetSeatIds(List.of(2)).setPurpose("play_card");
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, ctx);
        assertEquals(Integer.valueOf(5), ctx.get("b2UserSeatOverride"), "选项 1 代替成为此牌使用者（5 号位）");
        assertTrue(o.getHand().contains(zGive), "孙鲁班获得对方交来的一张牌");
        assertEquals(1, ctx.getTargetSeatIds().size(), "原目标数不增加（仅选项 2 加目标）");
        assertTrue(ctx.get("b2TargetSeatOverride") == null);
    }

    @Test
    void zenHuiOptionBecomeTargetAddsExtraTargetAndDisablesThisTurn() {
        GameEngine e = scene(912, 91202L);
        Player o = p(e, 1), z = p(e, 5);
        script(e, 1, map("b2_zenhui_z", new RequestDecision(List.of(), List.of(5), "5")));
        script(e, 5, map("sn_opt:b2p2_zenhui_choice", new RequestDecision(List.of(), List.of(), "become_target")));
        SkillContext c1 = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o)
                .setCard(c(100, "杀", Suit.HEART, 7)).setTargetSeatIds(List.of(2)).setPurpose("play_card");
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, c1);
        assertTrue(c1.get("b2TargetSeatOverride") instanceof List<?> l && l.size() == 2 && l.contains(5),
                "选项 2 使另一角色也成为目标");
        assertEquals(1, e.getState().getGlobalMark("tm:b2ZhFail:1"), "本回合谮毁失效标记");
        SkillContext c2 = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o)
                .setCard(c(101, "杀", Suit.HEART, 8)).setTargetSeatIds(List.of(2)).setPurpose("play_card");
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, c2);
        assertTrue(c2.get("b2TargetSeatOverride") == null, "失效后同回合不再触发");
    }

    @Test
    void jiaoJinMaleUserDiscardEquipIneffectiveAndGainVsFemaleDisables() {
        GameEngine e = scene(912, 91203L);
        Player o = p(e, 1), male = p(e, 2);
        male.setGenderCountryOverride(1, 2);
        Card armor = eq(110, "防具", Suit.CLUB, 4, EquipSlot.ARMOR);
        o.equip(armor, EquipSlot.ARMOR, 0);
        e.getSkillEngine().syncEquipmentSkills();
        Card sha = c(600, "杀", Suit.HEART, 6);
        script(e, 1, map("b2_jiaojin_cost", RequestDecision.ofCard(110)));
        SkillContext c1 = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(male)
                .setTarget(o).setCard(sha);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, c1);
        assertTrue(c1.getBoolean("targetIneffective"), "此牌对你无效");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 600), "并获得此牌");
        assertFalse(o.getEquipment(EquipSlot.ARMOR).isPresent(), "装备牌成本已弃");

        GameEngine e2 = scene(912, 91204L);
        Player o2 = p(e2, 1), female = p(e2, 2), male2 = p(e2, 3);
        female.setGenderCountryOverride(2, 3);
        male2.setGenderCountryOverride(1, 1);
        SkillContext cf = new SkillContext(e2, TriggerTiming.CARD_TARGET_SELECTED).setActor(female)
                .setTarget(o2).setCard(c(601, "杀", Suit.HEART, 6));
        e2.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, cf);
        assertFalse(cf.getBoolean("targetIneffective"), "女性使用者的牌不触发防效");
        assertEquals(1, e2.getState().getGlobalMark("tm:b2JiaoFail:1"), "女性使用者导致本回合失效");
    }

    // ---------- 913 界徐盛 ----------
    @Test
    void poJunMovesOutDropsEquipDrawsForTrickReturnsRestAtTurnEnd() {
        GameEngine e = scene(913, 91301L);
        Player o = p(e, 1), t = p(e, 2);
        t.setHp(3);
        Card trick = c(201, "无中生有", Suit.HEART, 7);
        Card normal = c(202, "杀", Suit.CLUB, 4);
        Card armor = eq(203, "防具", Suit.SPADE, 2, EquipSlot.ARMOR);
        t.getHand().addAll(List.of(trick, normal));
        t.equip(armor, EquipSlot.ARMOR, 0);
        e.getSkillEngine().syncEquipmentSkills();
        o.getHand().clear();
        script(e, 1, map("b2_pojun_pick", RequestDecision.ofCards(List.of(201, 202, 203), List.of())));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t).setCard(c(900, "杀", Suit.HEART, 6)).setTargetSeatIds(List.of(2)));
        assertEquals(1, o.getHand().size(), "其中有锦囊牌你摸 1 张");
        assertEquals(2, t.getOutsideCardsForSkill(1416).size(), "3 张移出后其中装备牌被弃，剩 2 张在外挂区");
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == 203), "装备牌进入弃牌堆");
        assertTrue(t.getHand().isEmpty(), "移出期间不在手牌区");

        emitPhase(e, Phase.END, p(e, 3), TriggerTiming.TURN_END);
        assertTrue(t.getOutsideCardsForSkill(1416).isEmpty(), "回合结束全部归还");
        assertEquals(2, t.getHand().size(), "归还剩余两张（被弃装备不再回）");
        assertTrue(t.getHand().stream().anyMatch(c -> c.getUid() == 201)
                && t.getHand().stream().anyMatch(c -> c.getUid() == 202));
    }

    @Test
    void poJunBasicOnlyNoBonusDrawAndReturnsSameCount() {
        GameEngine e = scene(913, 91302L);
        Player o = p(e, 1), t = p(e, 2);
        t.setHp(2);
        t.getHand().addAll(List.of(c(201, "杀", Suit.HEART, 3), c(202, "闪", Suit.DIAMOND, 4)));
        o.getHand().clear();
        script(e, 1, map("b2_pojun_pick", RequestDecision.ofCard(201)));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t).setCard(c(900, "杀", Suit.HEART, 6)).setTargetSeatIds(List.of(2)));
        assertEquals(0, o.getHand().size(), "仅基本牌无额外摸牌");
        assertEquals(1, t.getOutsideCardsForSkill(1416).size());
        emitPhase(e, Phase.END, p(e, 4), TriggerTiming.TURN_END);
        assertEquals(2, t.getHand().size(), "回合结束原 2 张回手");
    }

    @Test
    void poJunDeclineConfirmOrNonShaDoesNotMoveCards() {
        GameEngine e = scene(913, 91303L);
        Player o = p(e, 1), t = p(e, 2);
        t.getHand().add(c(201, "杀", Suit.HEART, 3));
        e.setController(1, (st, req) -> "b2_pojun".equals(req.getContext().get("purpose"))
                ? RequestDecision.pass() : defaultDecision(req));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, new SkillContext(e, TriggerTiming
            .CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t).setCard(c(900, "杀", Suit.HEART, 6)).setTargetSeatIds(List.of(2)));
        assertEquals(1, t.getHand().size());
        assertTrue(t.getOutsideCardsForSkill(1416).isEmpty());
    }

    // ---------- 914 界简雍 ----------
    @Test
    void qiaoShuoWinPlusModifierAppliedToNextCardThenConsumed() {
        GameEngine e = scene(914, 91401L);
        Player o = p(e, 1), t = p(e, 2);
        o.getHand().add(c(101, "杀", Suit.HEART, 13));
        t.getHand().add(c(201, "杀", Suit.SPADE, 1));
        scriptPindianPick(e, 1, 101);
        scriptPindianPick(e, 2, 201);
        script(e, 1, map("sn_opt:b2p2_qiaoshuo_mode", new RequestDecision(List.of(), List.of(), "plus"),
                "pindian_card", RequestDecision.ofCard(101)));
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_qiaoshuo", List.of(2), List.of()));
        assertEquals(1, e.getState().getGlobalMark("tm:b2QsNext:1"));
        SkillContext next = new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(o).setTarget(o)
                .setCard(c(105, "无中生有", Suit.HEART, 5)).setTargetSeatIds(List.of(2)).setPurpose("play_card");
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, next);
        assertEquals(0, e.getState().getGlobalMark("tm:b2QsNext:1"), "下一张牌后标记消费");
        assertTrue(next.get("b2TargetSeatOverride") instanceof List<?> l && l.size() == 2, "下一张牌目标 +1");
    }

    @Test
    void qiaoShuoLoseEndsPlayEarlyAndTrickExemptHandLimit() {
        GameEngine e = scene(914, 91402L);
        Player o = p(e, 1), t = p(e, 2);
        o.getHand().addAll(List.of(c(101, "杀", Suit.HEART, 1), c(102, "过河拆桥", Suit.CLUB, 5)));
        t.getHand().add(c(201, "杀", Suit.SPADE, 13));
        scriptPindianPick(e, 1, 101);
        scriptPindianPick(e, 2, 201);
        assertTrue(e.triggerActiveSkill(1, "sn_b2p2_qiaoshuo", List.of(2), List.of()));
        assertEquals(1, e.getState().getGlobalMark("tm:b2QsNoTrickHl:1"));
        assertTrue(e.consumeEndPlayPhaseEarly(), "没赢提前结束出牌阶段标志置位");
        assertFalse(e.consumeEndPlayPhaseEarly(), "标志一次性消费");
        int trickLeft = (int) o.getHand().stream().filter(Card::isTrick).count();
        assertEquals(o.getHand().size() - trickLeft, e.countHandCardsForLimit(o), "本回合锦囊不计手牌上限");
    }

    @Test
    void zongShiWinTakesLowerPointCardAndNotWinTakesOwnCardEvenDraw() {
        GameEngine e = scene(914, 91403L);
        Player o = p(e, 1), t = p(e, 2);
        Card c1 = c(101, "杀", Suit.HEART, 10), c2 = c(201, "杀", Suit.SPADE, 4);
        o.getHand().add(c1);
        t.getHand().add(c2);
        scriptPindianPick(e, 1, 101);
        scriptPindianPick(e, 2, 201);
        e.runPindian(o, t, "zongshi_win_test");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 201),
                "拼点赢获得两张拼点牌中点数小的一张（对方 4 点牌）");
        assertTrue(o.getHand().stream().noneMatch(c -> c.getUid() == 101), "自己的 10 点牌未拿回");

        GameEngine e2 = scene(914, 91404L);
        Player o2 = p(e2, 1), t2 = p(e2, 2);
        Card d1 = c(111, "杀", Suit.HEART, 6), d2 = c(202, "杀", Suit.SPADE, 6);
        o2.getHand().add(d1);
        t2.getHand().add(d2);
        scriptPindianPick(e2, 1, 111);
        scriptPindianPick(e2, 2, 202);
        e2.runPindian(o2, t2, "zongshi_draw_test");
        assertTrue(o2.getHand().stream().anyMatch(c -> c.getUid() == 111), "点数相同算没赢拿回自己拼点牌（FAQ）");
        assertTrue(e2.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == 202), "对方牌仍在弃牌堆");
    }
}
