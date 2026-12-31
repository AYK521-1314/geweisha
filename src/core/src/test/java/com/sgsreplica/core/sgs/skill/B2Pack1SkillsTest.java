package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.m3.LimitedOnceGate;
import com.sgsreplica.core.m3.RingCircleModel;
import com.sgsreplica.core.sgs.ai.B2Pack1Heroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** B2 第 1 包王朗(280/281)、刘徽(1986/1987/1988) SkillEngine 钩子与跨回合/trace 测试。 */
class B2Pack1SkillsTest {
    private GameEngine scene(Hero main, long seed) {
        List<Hero> heroes = new ArrayList<>();
        heroes.add(main);
        for (int i = 0; i < 4; i++) {
            heroes.add(new Hero(7000 + i, "陪练" + i, 4, List.of(), 1, 1));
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

    private static Card card(int uid, int point, String name) {
        return new Card(uid, 9000 + (uid % 500), Card.SPELL_SHA, name, Suit.HEART, point);
    }

    private static Player seat(GameEngine e, int seatId) {
        return e.getState().getSeatById(seatId);
    }

    private static void setRing(GameState st, int seatId, List<Integer> order, boolean modified) {
        RingCircleModel m = new RingCircleModel(order, 0, 0, modified);
        m.saveToMarks(st, seatId);
        st.setGlobalMark("gyInit:" + seatId, 1);
    }

    private static int uidOfCardWithPoint(Player p, int point) {
        for (Card c : p.getHand()) {
            if (c.getNumber() == point) {
                return c.getUid();
            }
        }
        return -1;
    }

    @Test
    void pack1HeroesAttributesMatchClientAndDatapack() {
        Hero w = B2Pack1Heroes.wangLang();
        Hero l = B2Pack1Heroes.liuHui();
        assertEquals(508, w.getGeneralId());
        assertEquals("王朗", w.getName());
        assertEquals(3, w.getHpLimit());
        assertEquals(1, w.getCountry());
        assertEquals(List.of(280, 281), w.getSkillIds());
        assertEquals(565, l.getGeneralId());
        assertEquals(4, l.getHpLimit());
        assertEquals(4, l.getCountry());
        assertEquals(List.of(1986, 1987, 1988), l.getSkillIds());
    }

    @Test
    void guSheActiveAllThreeTargetsTieTriggersThreeOptionsEachAndThreeMarks() {
        GameEngine e = scene(B2Pack1Heroes.wangLang(), 101L);
        Player w = seat(e, 1);
        w.getHand().add(card(101, 5, "杀"));
        w.getHand().add(card(102, 7, "备牌1"));
        w.getHand().add(card(103, 8, "备牌2"));
        int[][] targetPts = {{5}, {5}, {5}};
        for (int i = 0; i < 3; i++) {
            for (int pt : targetPts[i]) {
                seat(e, i + 2).getHand().add(card(201 + i * 10 + pt, pt, "杀"));
            }
        }
        AtomicInteger targetOpt = new AtomicInteger();
        AtomicInteger wangOpt = new AtomicInteger();
        for (int i = 2; i <= 4; i++) {
            e.setController(i, (st, req) -> {
                String p = req.getContext().get("purpose");
                if ("pindian_card".equals(p)) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid(), List.of());
                }
                if ("gs_gushe_target_opt".equals(p)) {
                    targetOpt.incrementAndGet();
                    return new RequestDecision(List.of(), List.of(), "discard1");
                }
                return RequestDecision.pass();
            });
        }
        e.setController(1, (st, req) -> {
            String p = req.getContext().get("purpose");
            if ("gs_gushe_wang_unwon_opt".equals(p)) {
                wangOpt.incrementAndGet();
                return new RequestDecision(List.of(), List.of(), "selfDraw");
            }
            if (p != null && p.startsWith("pindian")) {
                return RequestDecision.pass();
            }
            return RequestDecision.pass();
        });
        int handBefore = w.getHand().size();
        assertTrue(e.triggerActiveSkill(1, "gs_gushe", List.of(2, 3, 4), List.of(101)));
        assertEquals(3, targetOpt.get(), "3 名没赢角色各选 1 次共 3 次（FAQ）");
        assertEquals(3, wangOpt.get(), "FAQ：王朗 3 次都没赢也选择 3 次");
        assertEquals(3, B2WangLangSkills.raoSheMarksOf(e.getState(), 1));
        assertEquals(handBefore - 1 + 3, w.getHand().size(), "王朗扣去拼点 1 张后选 selfDraw 摸 3 张，手牌 +2");
    }

    @Test
    void guSheWinningTargetsMakeTargetsDiscardOrLetWangDraw() {
        GameEngine e = scene(B2Pack1Heroes.wangLang(), 102L);
        Player w = seat(e, 1);
        w.getHand().add(card(110, 13, "杀"));
        seat(e, 2).getHand().add(card(201, 2, "杀"));
        e.setController(2, (st, req) -> {
            if ("pindian_card".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid(), List.of());
            }
            if ("gs_gushe_target_opt".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(), "letWangDraw");
            }
            return RequestDecision.pass();
        });
        int discardBefore = e.getState().getDiscardPile().size();
        assertTrue(e.triggerActiveSkill(1, "gs_gushe", List.of(2), List.of(110)));
        assertEquals(0, B2WangLangSkills.raoSheMarksOf(e.getState(), 1), "王朗赢不得饶舌标记");
        assertEquals(1, B2WangLangSkills.turnWinCountOf(e.getState(), 1));
        assertTrue(e.getState().getDiscardPile().size() >= discardBefore + 2, "两张拼点牌均入弃牌堆");
    }

    @Test
    void guSheSevenRaoSheMarksCausesDirectDeathWithoutPeachAndThresholdDisables() {
        GameEngine e = scene(B2Pack1Heroes.wangLang(), 103L);
        Player w = seat(e, 1);
        w.getHand().add(card(120, 2, "杀"));
        e.getState().setGlobalMark(B2WangLangSkills.raoSheKey(1), 6);
        seat(e, 2).getHand().add(card(202, 12, "杀"));
        e.setController(2, (st, req) -> {
            if ("pindian_card".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid(), List.of());
            }
            return RequestDecision.pass();
        });
        assertTrue(B2WangLangSkills.canActivateGuShe(e, w));
        assertTrue(e.triggerActiveSkill(1, "gs_gushe", List.of(2), List.of(120)));
        assertEquals(7, B2WangLangSkills.raoSheMarksOf(e.getState(), 1));
        assertTrue(w.isDead(), "满 7 饶舌标记跳过求桃直接死亡（官方 FAQ）");
        assertFalse(B2WangLangSkills.canActivateGuShe(e, w));
    }

    @Test
    void guSheTurnWinThresholdAndTurnStartReset() {
        GameEngine e = scene(B2Pack1Heroes.wangLang(), 104L);
        Player w = seat(e, 1);
        w.getHand().add(card(130, 13, "杀"));
        for (int i = 2; i <= 5; i++) {
            seat(e, i).getHand().add(card(300 + i, i, "杀"));
        }
        e.getState().setGlobalMark(B2WangLangSkills.raoSheKey(1), 2);
        e.getState().setGlobalMark(B2WangLangSkills.winCountKey(1), 4);
        // 阈值 = 7-2 = 5，已赢 4，仍可发动一次
        assertTrue(B2WangLangSkills.canActivateGuShe(e, w));
        e.getState().setGlobalMark(B2WangLangSkills.winCountKey(1), 5);
        assertFalse(B2WangLangSkills.canActivateGuShe(e, w), "达 7-X 阈值本回合鼓舌失效");
        // 跨回合 TURN_START 清零累计赢次（饶舌标记不清）
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(w).setTarget(w));
        assertEquals(0, B2WangLangSkills.turnWinCountOf(e.getState(), 1));
        assertEquals(2, B2WangLangSkills.raoSheMarksOf(e.getState(), 1));
        assertTrue(B2WangLangSkills.canActivateGuShe(e, w));
    }

    @Test
    void jiCiIsLockedAndBoostsPointWhenPointLeMarksAndGainsHighest() {
        GameEngine e = scene(B2Pack1Heroes.wangLang(), 105L);
        Player w = seat(e, 1);
        Skill jici = GeneralSkillFactory.create(281);
        assertTrue(jici.tags().contains(SkillTag.LOCKED), "激词客户端 JiCi.lua LOCK 锁定技");
        e.getState().setGlobalMark(B2WangLangSkills.raoSheKey(1), 2);
        Card wangC = card(141, 2, "杀");
        Card tgtC = card(241, 3, "杀");
        List<Card> all = List.of(wangC, tgtC);
        SkillContext ctx = new SkillContext(e, TriggerTiming.B2_PINDIAN_REVEAL)
                .setActor(w).setTarget(w).setCard(wangC).setCards(all)
                .setNumeric("initiatorPoint", 2).setNumeric("b2GainHighestUid", -1);
        e.getSkillEngine().emit(TriggerTiming.B2_PINDIAN_REVEAL, ctx);
        assertEquals(4, ctx.getNumeric("initiatorPoint", 0), "点数 2<=X2 加成到 4");
        assertEquals(wangC.getUid(), ctx.getNumeric("b2GainHighestUid", -1),
                "加成后 4 为本次最大点，指定获得王朗此牌 uid");

        // 反向：点数 5 > X2 不加点不拿牌
        e.getState().setGlobalMark(B2WangLangSkills.raoSheKey(1), 1);
        Card bigC = card(142, 5, "杀");
        SkillContext ctx2 = new SkillContext(e, TriggerTiming.B2_PINDIAN_REVEAL)
                .setActor(w).setTarget(w).setCard(bigC).setCards(List.of(bigC, tgtC))
                .setNumeric("initiatorPoint", 5).setNumeric("b2GainHighestUid", -1);
        e.getSkillEngine().emit(TriggerTiming.B2_PINDIAN_REVEAL, ctx2);
        assertEquals(5, ctx2.getNumeric("initiatorPoint", 0));
        assertEquals(-1, ctx2.getNumeric("b2GainHighestUid", -1));
    }

    @Test
    void jiCiDeathClauseKillerDiscardsSevenMinusXAndLosesOneHp() {
        GameEngine e = scene(B2Pack1Heroes.wangLang(), 106L);
        Player w = seat(e, 1);
        Player killer = seat(e, 2);
        for (int i = 0; i < 8; i++) {
            killer.getHand().add(card(400 + i, (i % 13) + 1, "杀"));
        }
        e.getState().setGlobalMark(B2WangLangSkills.raoSheKey(1), 2);
        int hp0 = killer.getHp();
        e.killPlayer(w, killer.getSeatId());
        assertTrue(w.isDead());
        assertEquals(hp0 - 1, killer.getHp(), "杀人者失去 1 点体力");
        int rebelBonus = w.getIdentity() == com.sgsreplica.core.sgs.model.Identity.REBEL ? 3 : 0;
        assertEquals(8 - 5 + rebelBonus, killer.getHand().size(), "杀手弃置 7-X=5 张牌（另计官方杀反贼摸 3 奖惩）");
    }

    @Test
    void geYuanGameStartInitializesRingAndSimultaneousBatchOnlyOneProgress() {
        GameEngine e = scene(B2Pack1Heroes.liuHui(), 201L);
        RingCircleModel m = B2LiuHuiSkills.ringOf(e.getState(), 1);
        assertEquals(13, m.size());
        assertEquals(13, new HashSet<>(m.order()).size(), "开局 A~K 13 个点数全排列");
        int p0 = m.currentProgressPoint();
        // 构造与当前进度同点的牌与另一点同时入弃牌堆（经真实 discardCardDirect 路径）
        Card match = card(501, p0, "杀");
        int otherPoint = p0 == 1 ? 2 : 1;
        Card other = card(502, otherPoint, "杀");
        seat(e, 2).getHand().add(match);
        seat(e, 2).getHand().add(other);
        // 同一批次直接触发专用批次钩子模拟同时入堆（FAQ 不连锁跳点）
        e.getSkillEngine().notifyB2DiscardBatch(List.of(match, other), seat(e, 2), "simultaneous_test");
        RingCircleModel after = B2LiuHuiSkills.ringOf(e.getState(), 1);
        assertTrue(after.isLit(p0), "当前进度点数被记录点亮");
        int litCount = 0;
        for (int p : after.order()) {
            if (after.isLit(p)) {
                litCount++;
            }
        }
        assertEquals(1, litCount, "同一批次只推进一个进度点");
    }

    @Test
    void geYuanRevealedCardToDiscardPileStacksProgressPer651Announcement() {
        GameEngine e = scene(B2Pack1Heroes.liuHui(), 202L);
        int prog = B2LiuHuiSkills.ringOf(e.getState(), 1).currentProgressPoint();
        Card shown = card(510, prog, "展示牌");
        // 走 GameEngine.discardCardDirect（展示后进入弃牌堆路径）
        e.discardCardDirect(shown, "reveal_to_discard");
        assertTrue(e.getState().getDiscardPile().contains(shown));
        assertTrue(B2LiuHuiSkills.ringOf(e.getState(), 1).isLit(prog),
                "6.3.4 公告：展示后进入弃牌堆正常叠加刘徽割圆进度");
    }

    @Test
    void geYuanCompletionGainsFirstAndLastPointCardsFromPileAndEquipAndShrinks() {
        GameEngine e = scene(B2Pack1Heroes.liuHui(), 203L);
        Player owner = seat(e, 1);
        List<Integer> ringPts = new ArrayList<>(List.of(7, 2, 4, 5, 6, 8, 9, 10, 11, 12, 13, 3, 1));
        setRing(e.getState(), 1, ringPts, false);
        int firstPt = ringPts.get(0);
        int lastPt = ringPts.get(ringPts.size() - 1);
        // 摸牌堆放两张 firstPt/lastPt 牌，另一玩家装备区放一张 firstPt 装备牌
        Card pileA = card(520, firstPt, "堆牌A");
        Card pileB = card(521, lastPt, "堆牌B");
        e.getState().getDrawPile().addTop(pileA);
        e.getState().getDrawPile().addTop(pileB);
        Card equipCard = card(522, firstPt, "装备牌");
        seat(e, 2).equip(new Equipment(equipCard, EquipSlot.WEAPON, 2, 2, 0));
        // 依次点亮全部 13 点完成圆环（最后一张通过入弃牌堆推进）
        for (int p : ringPts) {
            Card c = card(600 + p, p, "喂点");
            e.getSkillEngine().notifyB2DiscardBatch(List.of(c), seat(e, 2), "feed");
        }
        RingCircleModel after = B2LiuHuiSkills.ringOf(e.getState(), 1);
        assertEquals(11, after.size(), "13 点环完成后移除首尾两点剩 11");
        assertFalse(after.containsPoint(firstPt));
        assertFalse(after.containsPoint(lastPt));
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getUid() == pileA.getUid()));
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getUid() == pileB.getUid()));
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getUid() == equipCard.getUid()),
                "场上装备区首点牌被获得到手牌");
        assertEquals(0, seat(e, 2).getEquipmentSlots().size());
    }

    @Test
    void jieShuExemptsNonRingPointCardsFromHandLimitAndDrawsOnProgressUse() {
        GameEngine e = scene(B2Pack1Heroes.liuHui(), 204L);
        Player owner = seat(e, 1);
        setRing(e.getState(), 1, List.of(2, 3, 5), false);
        owner.getHand().add(card(701, 1, "非环1"));
        owner.getHand().add(card(702, 4, "非环4"));
        owner.getHand().add(card(703, 2, "环内2"));
        owner.getHand().add(card(704, 5, "环内5"));
        assertEquals(2, e.countHandCardsForLimit(owner), "非圆环内点数 1、4 两张不计入手牌上限");
        assertEquals(2, owner.getHand().size() - (4 - 2), "计上限 2 张、豁免 2 张");
        // 使用点数=当前进度 2 的牌摸 1 张
        Card play2 = card(705, 2, "使用2");
        owner.getHand().add(play2);
        int handBefore = owner.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(owner).setTarget(owner)
                        .setCard(play2).setCards(List.of(play2)).setPurpose("test_use"));
        assertEquals(handBefore + 1, owner.getHand().size(), "使用满足圆环进度点数牌摸一张牌");
        // 再重复同一实体牌事件不重复摸（防双钩子重入）
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(owner).setTarget(owner)
                        .setCard(play2).setCards(List.of(play2)).setPurpose("test_use_dup"));
        assertEquals(handBefore + 1, owner.getHand().size());
    }

    @Test
    void guSuanAwakensOnlyAtRingSizeThreeReducesMaxHpOnceAndModifiesGeYuan() {
        GameEngine e = scene(B2Pack1Heroes.liuHui(), 205L);
        Player owner = seat(e, 1);
        int max0 = owner.getMaxHp();
        setRing(e.getState(), 1, List.of(3, 7, 9, 12), false);
        e.getSkillEngine().emit(TriggerTiming.TURN_END,
                new SkillContext(e, TriggerTiming.TURN_END).setActor(seat(e, 2)).setTarget(seat(e, 2)));
        assertEquals(max0, owner.getMaxHp(), "圆环 4 点时不触发股算");

        setRing(e.getState(), 1, List.of(3, 7, 9), false);
        e.getSkillEngine().emit(TriggerTiming.TURN_END,
                new SkillContext(e, TriggerTiming.TURN_END).setActor(seat(e, 2)).setTarget(seat(e, 2)));
        assertEquals(max0 - 1, owner.getMaxHp(), "圆环剩 3 点时股算觉醒减 1 点体力上限");
        RingCircleModel m = B2LiuHuiSkills.ringOf(e.getState(), 1);
        assertTrue(m.isModified());
        // 再触发 TURN_END 不重复减上限
        e.getSkillEngine().emit(TriggerTiming.TURN_END,
                new SkillContext(e, TriggerTiming.TURN_END).setActor(seat(e, 2)).setTarget(seat(e, 2)));
        assertEquals(max0 - 1, owner.getMaxHp(), "觉醒技只生效一次");
    }

    @Test
    void modifiedGeYuanCompletionExecutesChosenTargetsDraw3AndSwapBottom5WithoutShrink() {
        GameEngine e = scene(B2Pack1Heroes.liuHui(), 206L);
        Player owner = seat(e, 1);
        setRing(e.getState(), 1, List.of(4, 8, 12), true);
        Player t1 = seat(e, 2);
        Player t2 = seat(e, 3);
        t1.getHand().add(card(801, 1, "t1"));
        for (int i = 0; i < 6; i++) {
            t2.getHand().add(card(810 + i, (i % 10) + 1, "t2"));
        }
        // 把牌堆底 5 张设为已知牌以便核对交换
        List<Card> snap = e.getState().getDrawPile().snapshot();
        List<Card> bottom5 = new ArrayList<>(snap.subList(0, 5));
        e.setController(1, (st, req) -> {
            if ("geyuan_mod_targets".equals(req.getContext().get("purpose"))) {
                return new RequestDecision(List.of(), List.of(2, 3), "ok");
            }
            return RequestDecision.pass();
        });
        for (Player p : List.of(t1, t2)) {
            e.setController(p.getSeatId(), (st, req) -> {
                String purpose = req.getContext().get("purpose");
                if ("geyuan_mod_opt".equals(purpose)) {
                    return new RequestDecision(List.of(), List.of(),
                            p.getSeatId() == 2 ? "draw3" : "swapBottom5");
                }
                if ("geyuan_discard4".equals(purpose)) {
                    return RequestDecision.pass();
                }
                return RequestDecision.pass();
            });
        }
        int t1Before = t1.getHand().size();
        List<Integer> expectedT2Hand = new ArrayList<>();
        for (Card c : bottom5) {
            expectedT2Hand.add(c.getUid());
        }
        for (int p : new int[]{4, 8, 12}) {
            e.getSkillEngine().notifyB2DiscardBatch(List.of(card(900 + p, p, "点亮")), owner, "feed");
        }
        assertEquals(t1Before + 3, t1.getHand().size(), "修改割圆选项1目标摸 3 张牌");
        List<Integer> t2Actual = new ArrayList<>();
        for (Card c : t2.getHand()) {
            t2Actual.add(c.getUid());
        }
        assertEquals(expectedT2Hand, t2Actual, "修改割圆选项3目标手牌与牌堆底 5 张精确交换");
        assertEquals(3, B2LiuHuiSkills.ringOf(e.getState(), 1).size(), "修改后圆环不删点仍 3 点");
        assertEquals(0, B2LiuHuiSkills.ringOf(e.getState(), 1).litMask(), "结算完成后重开圆环");
    }

    @Test
    void stateTraceTwoRunsEqualAndMarksPersistThroughPropertiesReload() {
        String t1 = scriptedRunTrace(307L);
        String t2 = scriptedRunTrace(307L);
        assertEquals(t1, t2, "相同种子与脚本两次运行 stateTrace 完全相等");

        // 落盘重读一致（Properties 持久化 globalMarks）
        GameEngine e = scene(B2Pack1Heroes.liuHui(), 308L);
        RingCircleModel before = B2LiuHuiSkills.ringOf(e.getState(), 1);
        Properties props = new Properties();
        for (var entry : e.getState().getGlobalMarks().entrySet()) {
            props.setProperty(entry.getKey(), String.valueOf(entry.getValue()));
        }
        GameState reloaded = new GameState(List.of(), e.getState().getDrawPile());
        for (String name : props.stringPropertyNames()) {
            reloaded.setGlobalMark(name, Integer.parseInt(props.getProperty(name)));
        }
        RingCircleModel after = RingCircleModel.loadFromMarks(reloaded, 1);
        assertEquals(before.stateTrace(), after.stateTrace(), "globalMarks 落盘重读后圆环 stateTrace 一致");
        assertTrue(LimitedOnceGate.tryConsume(reloaded, "b2lim:1988:1"));
        assertFalse(LimitedOnceGate.tryConsume(reloaded, "b2lim:1988:1"), "限定二次拒绝且标记进 globalMarks");
    }

    private String scriptedRunTrace(long seed) {
        GameEngine e = scene(B2Pack1Heroes.liuHui(), seed);
        for (int p = 1; p <= 13; p++) {
            e.discardCardDirect(card(1000 + p, p, "点" + p), "trace_script");
        }
        return e.getState().toTraceString() + "|" + B2LiuHuiSkills.ringOf(e.getState(), 1).stateTrace();
    }
}
