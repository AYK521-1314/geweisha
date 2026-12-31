package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.skill.DamageContext;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-2B 武将技能交互与硬约束钉死单测（鬼才×铁骑/洛神/天妒、空城×决斗、激将×南蛮、HP_LOSE×四将技能等）。 */
class GeneralInteractionM32BTest {

    @Test
    void guicaiChangesTieQiJudgeResult() {
        GameEngine e = GeneralSkillTestSupport.clean(71001L, Phase.PLAY);
        Player mc = GeneralSkillTestSupport.current(e);
        Player sm = GeneralSkillTestSupport.other(mc, e);
        GeneralSkillTestSupport.attach(e, mc.getSeatId(), 38);
        GeneralSkillTestSupport.attach(e, sm.getSeatId(), 48);
        e.setController(mc.getSeatId(), GeneralSkillTestSupport.confirmPurposes("tieqi"));
        Card redHand = GeneralSkillTestSupport.give(sm, 71001, "桃", Suit.HEART, 5);
        e.setController(sm.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM
                    && "guicai".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "guicai_card".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(redHand.getUid());
            }
            return RequestDecision.pass();
        });
        Player target = GeneralSkillTestSupport.other(mc, 2, e);
        assertTrue(target != sm, "目标与鬼才持有者座位错开");
        GeneralSkillTestSupport.weapon(mc, 71000, "青釭剑", 25, 3, Suit.SPADE);
        e.getSkillEngine().syncEquipmentSkills();
        Card shan = GeneralSkillTestSupport.give(target, 71002, "闪", Suit.DIAMOND, 4);
        e.setController(target.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        Card blackInit = Card.of(71003, "判定", Suit.SPADE, 10);
        GeneralSkillTestSupport.putJudgeSequence(e, blackInit);
        long flips = GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        Card sha = GeneralSkillTestSupport.give(mc, 71004, "杀", Suit.CLUB, 2);
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        e.drainResolutionStack();
        assertEquals(7, target.getHp(), "铁骑原翻黑被鬼才改红后禁闪命中");
        assertTrue(target.getHand().contains(shan), "禁闪未消耗目标闪");
        assertFalse(sm.getHand().contains(redHand), "鬼才打出红桃手牌已移出手牌区");
        assertEquals(1, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP) - flips,
                "铁骑判定全程只翻 1 次牌（改判不重翻）");
    }

    @Test
    void kongChengCannotBeTargetedByShaOrDuel() {
        GameEngine e = GeneralSkillTestSupport.clean(71005L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player kc = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, kc.getSeatId(), 36);
        Card sha = GeneralSkillTestSupport.give(atk, 71010, "杀", Suit.HEART, 5);
        Card duel = GeneralSkillTestSupport.give(atk, 71011, "决斗", Suit.CLUB, 8);
        assertThrows(IllegalStateException.class,
                () -> e.playCard(sha.getUid(), List.of(kc.getSeatId())), "空城不可被【杀】指定");
        assertThrows(IllegalStateException.class,
                () -> e.playCard(duel.getUid(), List.of(kc.getSeatId())), "空城不可被【决斗】指定");
        assertEquals(2, atk.getHand().size(), "两张进攻牌均未被消耗");
        GeneralSkillTestSupport.give(kc, 71012, "桃", Suit.HEART, 2);
        e.playCard(duel.getUid(), List.of(kc.getSeatId()));
        e.drainResolutionStack();
        assertFalse(atk.getHand().contains(duel), "获得手牌后空城解除，决斗可正常打出");
    }

    @Test
    void jijiangShuAllyRespondsWeiAllyIgnored() {
        int[] countries = {2, 2, 2, 1, 2};
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            heroes.add(new Hero(300 + i, "将" + i, 4, List.of(), 1, countries[i]));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(71020L));
        e.initGame(heroes, TestSupport.mixedDeck(200));
        GeneralSkillTestSupport.passAll(e);
        Player lord = null;
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.setMaxHp(8);
            p.setHp(8);
            if (p.getIdentity() == Identity.LORD) {
                lord = p;
            }
        }
        GeneralSkillTestSupport.attach(e, lord.getSeatId(), 32);
        Player shuMate = null;
        Player weiMate = null;
        for (Player p : e.getState().getSeats()) {
            if (p == lord) {
                continue;
            }
            if (p.getCountry() == 2 && shuMate == null) {
                shuMate = p;
            } else if (p.getCountry() == 1) {
                weiMate = p;
            }
        }
        assertTrue(shuMate != null && weiMate != null);
        Card shuSha = GeneralSkillTestSupport.give(shuMate, 71021, "杀", Suit.SPADE, 4);
        Card weiSha = GeneralSkillTestSupport.give(weiMate, 71022, "杀", Suit.HEART, 6);
        AtomicInteger weiReqs = new AtomicInteger();
        e.setController(shuMate.getSeatId(), (st, req) -> req.getType() == RequestType.SHA
                ? RequestDecision.ofCard(shuSha.getUid()) : RequestDecision.pass());
        e.setController(weiMate.getSeatId(), (st, req) -> {
            weiReqs.incrementAndGet();
            return RequestDecision.pass();
        });
        // 让其他非主公角色都不在响应里干扰：南蛮由座位列表另一名反贼/敌对阵营发起 —— 直接由非 lord 座位使用
        Player user = GeneralSkillTestSupport.other(lord, e);
        if (user == shuMate || user == weiMate) {
            for (Player p : e.getState().getSeats()) {
                if (p != lord && p != shuMate && p != weiMate) {
                    user = p;
                    break;
                }
            }
        }
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(user));
        e.getState().setPhase(Phase.PLAY);
        // user 本身会参与南蛮响应，给其 1 张杀保证自身不掉血即可，不影响对 lord 的断言
        GeneralSkillTestSupport.give(user, 71023, "杀", Suit.CLUB, 8);
        Card nanman = GeneralSkillTestSupport.give(user, 71024, "南蛮入侵", Suit.SPADE, 13);
        e.playCard(nanman.getUid(), List.of(lord.getSeatId()));
        e.drainResolutionStack();
        assertEquals(8, lord.getHp(), "主公空手牌被南蛮指定，蜀队友激将代打杀成功免伤");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, shuSha.getUid()), "蜀队友代打杀入弃牌堆");
        assertEquals(0, weiReqs.get(), "魏势力 country=1 队友未被询问激将（甚至未收到南蛮目标询问）");
        assertTrue(weiMate.getHand().contains(weiSha), "魏队友手牌未被扣除");
    }

    @Test
    void paoXiaoPlusLianNuBothUnlimited() {
        GameEngine e = GeneralSkillTestSupport.clean(71030L, Phase.PLAY);
        Player zf = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, zf.getSeatId(), 34);
        GeneralSkillTestSupport.weapon(zf, 71031, "诸葛连弩", 23, 1, Suit.CLUB);
        e.getSkillEngine().syncEquipmentSkills();
        long generalLimitBindings = e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> b.getSkill().id().equals("general-34")).count();
        assertEquals(1, generalLimitBindings, "咆哮以 GENERAL 来源独立绑定挂载");
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(zf,
                Card.of(71032, "杀", Suit.SPADE, 3), 1));

        // 连弩在场与咆哮共存；卸掉连弩后咆哮自身依然无限（验证两个来源互不覆盖）
        zf.unequip(EquipSlot.WEAPON);
        e.getSkillEngine().syncEquipmentSkills();
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(zf,
                Card.of(71033, "杀", Suit.SPADE, 4), 1), "咆哮不依赖连弩装备槽单独生效");
    }

    @Test
    void wushengRedCardConversionPathArmorCheck() {
        GameEngine e = GeneralSkillTestSupport.clean(71040L, Phase.PLAY);
        Player gy = GeneralSkillTestSupport.current(e);
        Player t = GeneralSkillTestSupport.other(gy, e);
        GeneralSkillTestSupport.attach(e, gy.getSeatId(), 33);
        GeneralSkillTestSupport.armor(t, 71041, "仁王盾", 200, Suit.SPADE);
        e.getSkillEngine().syncEquipmentSkills();
        Card redShan = GeneralSkillTestSupport.give(gy, 71042, "闪", Suit.HEART, 2);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(redShan.getUid()), List.of(t.getSeatId())));
        e.playConvertedCard(Card.SPELL_SHA, List.of(redShan.getUid()), List.of(t.getSeatId()));
        assertEquals(7, t.getHp(), "红桃牌转化的杀按原牌花色判为非黑，不被仁王盾挡下");
        assertFalse(redShan.hasConvertView(), "转化视图已清理");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, redShan.getUid()));

        // 对照：真正的黑色杀被仁王盾免疫不掉血
        gy.getTurnFlags().setShaUsed(0);
        Card blackSha = GeneralSkillTestSupport.give(gy, 71043, "杀", Suit.CLUB, 6);
        e.playCard(blackSha.getUid(), List.of(t.getSeatId()));
        e.drainResolutionStack();
        assertEquals(7, t.getHp(), "对照黑杀被仁王盾挡下");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, blackSha.getUid()));
    }

    @Test
    void tianduGainsJudgeCardAfterGuicaiReplace() {
        GameEngine e = GeneralSkillTestSupport.clean(71050L, Phase.PLAY);
        Player gj = GeneralSkillTestSupport.current(e);
        Player sm = GeneralSkillTestSupport.other(gj, e);
        GeneralSkillTestSupport.attach(e, gj.getSeatId(), 51);
        GeneralSkillTestSupport.attach(e, sm.getSeatId(), 48);
        e.setController(gj.getSeatId(), GeneralSkillTestSupport.confirmPurposes("tiandu"));
        List<Integer> smCards = new ArrayList<>();
        Card r1 = GeneralSkillTestSupport.give(sm, 71051, "桃", Suit.HEART, 3);
        Card r2 = GeneralSkillTestSupport.give(sm, 71052, "闪", Suit.DIAMOND, 4);
        smCards.add(r1.getUid());
        smCards.add(r2.getUid());
        int[] pickIdx = {0};
        e.setController(sm.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "guicai_card".equals(req.getContext().get("purpose"))) {
                int uid = pickIdx[0] < smCards.size() ? smCards.get(pickIdx[0]) : smCards.get(0);
                pickIdx[0]++;
                return RequestDecision.ofCard(uid);
            }
            return RequestDecision.pass();
        });
        Card b1 = Card.of(71053, "判黑1", Suit.SPADE, 5);
        Card b2 = Card.of(71054, "判黑2", Suit.CLUB, 7);
        GeneralSkillTestSupport.putJudgeSequence(e, b1, b2);
        long flips = GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        e.runSkillJudge(gj, null, "j1", (c, p) -> c.isRed());
        e.runSkillJudge(gj, null, "j2", (c, p) -> c.isRed());
        assertTrue(gj.getHand().contains(r1) && gj.getHand().contains(r2), "两次判定郭嘉各拿改判后的牌");
        assertFalse(gj.getHand().contains(b1) && gj.getHand().contains(b2));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, b1.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, b2.getUid()));
        assertEquals(2, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP) - flips,
                "两次判定各翻 1 张共 2 次翻牌（无重翻无复制）");
    }

    @Test
    void qicaiShunshouBeyondOneSeatDistance() {
        GameEngine e = GeneralSkillTestSupport.clean(71060L, Phase.PLAY);
        Player hy = GeneralSkillTestSupport.current(e);
        int maxD = GameConfig.standard5(71060L).getShunshouMaxDistance();
        Player farTarget = null;
        for (Player p : e.getState().getSeats()) {
            int dis = DistanceRules.seatDistance(e.getState(), hy, p, true, false, 0, 0).dis();
            if (p != hy && dis > maxD) {
                farTarget = p;
                break;
            }
        }
        assertTrue(farTarget != null);
        final Player far = farTarget;
        Card victimCard = GeneralSkillTestSupport.give(farTarget, 71061, "桃", Suit.HEART, 7);
        Card ss1 = GeneralSkillTestSupport.give(hy, 71062, "顺手牵羊", Suit.CLUB, 11);
        assertThrows(IllegalStateException.class,
                () -> e.playCard(ss1.getUid(), List.of(far.getSeatId())));
        hy.getHand().remove(ss1);

        GeneralSkillTestSupport.attach(e, hy.getSeatId(), 40);
        Card ss2 = GeneralSkillTestSupport.give(hy, 71063, "顺手牵羊", Suit.HEART, 3);
        e.playCard(ss2.getUid(), List.of(far.getSeatId()));
        assertTrue(hy.getHand().contains(victimCard), "奇才支持超距离顺手牵羊并获得目标原牌");
        assertFalse(farTarget.getHand().contains(victimCard));
    }

    @Test
    void yijiGanglieFeedbackDamageAfterOrderNoCrossTalk() {
        GameEngine e = GeneralSkillTestSupport.clean(71070L, Phase.PLAY);
        Player gj = GeneralSkillTestSupport.current(e);
        Player xl = GeneralSkillTestSupport.other(gj, e);
        Player sm = GeneralSkillTestSupport.other(gj, 2, e);
        Player src = GeneralSkillTestSupport.other(gj, 3, e);
        GeneralSkillTestSupport.attach(e, gj.getSeatId(), 52);
        GeneralSkillTestSupport.attach(e, xl.getSeatId(), 49);
        GeneralSkillTestSupport.attach(e, sm.getSeatId(), 47);

        e.setController(gj.getSeatId(), GeneralSkillTestSupport.confirmPurposes("yiji"));
        e.setController(xl.getSeatId(), GeneralSkillTestSupport.confirmPurposes("ganglie"));
        e.setController(sm.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "fankui".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        for (int i = 0; i < 5; i++) {
            GeneralSkillTestSupport.give(src, 71071 + i, "闪", Suit.CLUB, i + 1);
        }
        e.setController(src.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "ganglie".equals(req.getContext().get("purpose"))
                    && req.getCandidates().size() >= 2) {
                List<Integer> two = List.of(req.getCandidates().get(0).getUid(),
                        req.getCandidates().get(1).getUid());
                return new RequestDecision(two, List.of(), "ganglie_discard");
            }
            return RequestDecision.pass();
        });

        // 1) 郭嘉受 1 点伤：只触发遗计（牌堆 -2），刚烈判定翻牌 0，来源手牌不变
        int pile0 = e.getState().getDrawPile().size();
        int flips0 = (int) GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        e.dealDamage(gj, src, 1, "normal", Card.of(71080, "杀", Suit.SPADE, 3));
        assertEquals(pile0 - 2, e.getState().getDrawPile().size(), "1 点伤害遗计看 2 张分配，牌堆 -2");
        assertEquals(flips0, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP),
                "郭嘉受伤不触发夏侯惇刚烈判定");
        assertEquals(5, src.getHand().size(), "郭嘉受伤不触发反馈也不触发刚烈弃牌");
        assertEquals(1, gj.getHand().size(), "遗计 2 张一张给自己一张给下家，郭嘉手牌净增 1");

        // 2) 夏侯惇受伤：刚烈判 1 次（牌堆 -1），来源手牌弃 2（反馈未多拿），郭嘉遗计不再看牌
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(71081, "判定", Suit.SPADE, 9));
        int gjHandBefore = gj.getHand().size();
        e.dealDamage(xl, src, 1, "normal", null);
        assertEquals(3, src.getHand().size(), "刚烈来源恰弃 2 张（未被反馈额外拿走）");
        assertEquals(gjHandBefore, gj.getHand().size(), "夏侯惇受伤不再触发郭嘉遗计");

        // 3) 司马懿受伤：反馈拿来源 1 张，不再触发刚烈判定或遗计翻牌
        flips0 = (int) GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        pile0 = e.getState().getDrawPile().size();
        e.dealDamage(sm, src, 1, "normal", null);
        assertEquals(2, src.getHand().size(), "反馈恰拿走来源 1 张手牌");
        assertEquals(flips0, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP), "反馈不触发刚烈判定");
        assertEquals(pile0, e.getState().getDrawPile().size(), "反馈不触发遗计摸牌");
    }

    @Test
    void luoshenStopsWhenGuicaiTurnsRed() {
        GameEngine e = GeneralSkillTestSupport.clean(71090L, Phase.PREPARE);
        Player zb = GeneralSkillTestSupport.current(e);
        Player sm = GeneralSkillTestSupport.other(zb, e);
        GeneralSkillTestSupport.attach(e, zb.getSeatId(), 45);
        GeneralSkillTestSupport.attach(e, sm.getSeatId(), 48);
        e.setController(zb.getSeatId(), GeneralSkillTestSupport.confirmPurposes("luoshen"));
        Card redRep = GeneralSkillTestSupport.give(sm, 71091, "闪", Suit.HEART, 9);
        e.setController(sm.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM
                    && "guicai".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "guicai_card".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(redRep.getUid());
            }
            return RequestDecision.pass();
        });
        Card blackInit = Card.of(71092, "初判黑", Suit.SPADE, 2);
        GeneralSkillTestSupport.putJudgeSequence(e, blackInit);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(zb).setTarget(zb).setPhase(Phase.PREPARE));
        assertEquals(0, zb.getHand().size(), "首翻黑但鬼才改红后洛神立即停止且拿不到黑牌");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, blackInit.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, redRep.getUid()));
        assertEquals(1L, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP), "仅翻 1 次牌即终止洛神");
    }

    @Test
    void loseHpCostTriggersNoneOfJianXiongFanKuiYijiGanglie() {
        GameEngine e = GeneralSkillTestSupport.clean(71100L, Phase.PLAY);
        Player victim = GeneralSkillTestSupport.current(e);
        Player src = GeneralSkillTestSupport.other(victim, e);
        for (int skillId : new int[]{42, 47, 52, 49}) {
            GeneralSkillTestSupport.attach(e, victim.getSeatId(), skillId);
        }
        for (int i = 0; i < 4; i++) {
            GeneralSkillTestSupport.give(src, 71100 + i, "杀", Suit.CLUB, i + 2);
        }
        AtomicInteger victimConfirms = new AtomicInteger();
        AtomicInteger victimRequests = new AtomicInteger();
        e.setController(victim.getSeatId(), (st, req) -> {
            victimRequests.incrementAndGet();
            if (req.getType() == RequestType.CONFIRM) {
                victimConfirms.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        e.setController(src.getSeatId(), (st, req) -> RequestDecision.pass());
        long dmgEvents0 = GeneralSkillTestSupport.countEvents(e, EventType.DAMAGE);
        int victimHand0 = victim.getHand().size();
        int srcHp0 = src.getHp();

        e.loseHp(victim, 1, "kurou_cost");
        assertEquals(7, victim.getHp(), "苦肉类失去体力扣 1 血");
        assertEquals(0, victimConfirms.get(), "奸雄/反馈/遗计/刚烈四个真实技能 CONFIRM 全为 0");
        assertEquals(0, victimRequests.get(), "遗计分配/刚烈选牌等后续请求也全为 0");
        assertEquals(victimHand0, victim.getHand().size(), "手牌无任何遗计/奸雄/反馈增量");
        assertEquals(srcHp0, src.getHp(), "刚烈未反弹伤害");
        assertEquals(dmgEvents0, GeneralSkillTestSupport.countEvents(e, EventType.DAMAGE), "零 DAMAGE 事件");
        assertEquals(0L, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP), "零刚烈判定");

        // 正对照：真实伤害流程下这些技能挂接有效（出现 CONFIRM 询问或伤害事件增加）
        e.dealDamage(victim, src, 1, "normal", Card.of(71109, "杀", Suit.SPADE, 7));
        e.drainResolutionStack();
        assertEquals(dmgEvents0 + 1, GeneralSkillTestSupport.countEvents(e, EventType.DAMAGE),
                "真实伤害产生 DAMAGE 事件（与 loseHp 严格分离）");
    }

    @Test
    void luoYiPlusGuDingPlusTengJiaStackStillAdditive() {
        GameEngine e = GeneralSkillTestSupport.clean(71110L, Phase.PLAY);
        Player xu = GeneralSkillTestSupport.current(e);
        Player t = GeneralSkillTestSupport.other(xu, e);
        GeneralSkillTestSupport.attach(e, xu.getSeatId(), 50);
        e.setController(xu.getSeatId(), GeneralSkillTestSupport.confirmPurposes("luoyi"));
        GeneralSkillTestSupport.weapon(xu, 71111, "古锭刀", 86, 2, Suit.SPADE);
        GeneralSkillTestSupport.armor(t, 71112, "藤甲", 88, Suit.CLUB);
        e.getSkillEngine().syncEquipmentSkills();
        t.getHand().clear();
        Card fireSha = Card.of(71113, "火杀", Suit.HEART, 4).withNature("fire");

        // 未激活裸衣：基础 1 + 古锭刀 1 + 藤甲火伤 1 = 3
        e.dealDamage(new DamageContext(t, xu, 1, "fire", fireSha));
        assertEquals(5, t.getHp(), "未裸衣时古锭刀+藤甲叠加伤害为 3");

        // 激活裸衣后再来一张火杀：再 +1 = 4
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START, new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                .setActor(xu).setTarget(xu).setPhase(Phase.DRAW));
        e.dealDamage(new DamageContext(t, xu, 1, "fire", fireSha));
        assertEquals(1, t.getHp(), "裸衣+古锭刀+藤甲三重加伤叠加（4 点伤害）");
    }

    @Test
    void wushengRedResponseDuelPath() {
        GameEngine e = GeneralSkillTestSupport.clean(71120L, Phase.PLAY);
        Player gy = GeneralSkillTestSupport.other(GeneralSkillTestSupport.current(e), e);
        Player duelUser = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, gy.getSeatId(), 33);
        Card redCard = GeneralSkillTestSupport.give(gy, 71121, "闪", Suit.HEART, 11);
        e.setController(gy.getSeatId(), (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.endsWith("_convert") && !req.getCandidates().isEmpty()) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "convert");
            }
            return RequestDecision.pass();
        });
        Card duel = GeneralSkillTestSupport.give(duelUser, 71122, "决斗", Suit.SPADE, 1);
        int gyHp = gy.getHp();
        e.playCard(duel.getUid(), List.of(gy.getSeatId()));
        e.drainResolutionStack();
        assertEquals(gyHp, gy.getHp(), "关羽武圣红牌当杀打出响应决斗获胜不掉血");
        assertEquals(7, duelUser.getHp(), "决斗发起者无杀可跟受 1 伤");
        assertEquals(Suit.HEART, redCard.getSuit());
        assertEquals(11, redCard.getNumber());
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, redCard.getUid()),
                "武圣响应转化红牌原实例入弃牌堆一次");
        assertFalse(redCard.hasConvertView());
    }
}
