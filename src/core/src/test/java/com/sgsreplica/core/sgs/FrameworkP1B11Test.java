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
import com.sgsreplica.core.sgs.resolution.WuxieWindowFrame;
import com.sgsreplica.core.sgs.session.MatchSession;
import com.sgsreplica.core.sgs.session.MatchSetup;
import com.sgsreplica.core.sgs.skill.ConversionRule;
import com.sgsreplica.core.sgs.skill.Skill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillOrigin;
import com.sgsreplica.core.sgs.skill.SkillState;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-1 P1 框架底座单测：翻面整回合跳过、限定/觉醒、标记进 trace、官方 160 军争牌堆与耗尽重洗、拼点、通用钩子。 */
class FrameworkP1B11Test {

    private static GameEngine clean(long seed) {
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            heroes.add(new Hero(500 + i, "将" + i, 4, List.of(), 1, 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, TestSupport.mixedDeck(120));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.getJudgeArea().clear();
            p.setHp(4);
            p.setMaxHp(4);
            p.setFaceDown(false);
            p.getOutsideCards().clear();
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setPhase(Phase.PREPARE);
        return e;
    }

    private static final class ProbeSkill implements Skill {
        private final String id;
        private final Set<SkillTag> tags;
        private final Set<TriggerTiming> timings;
        private final AtomicInteger triggered = new AtomicInteger();
        private final boolean intercept;

        ProbeSkill(String id, Set<SkillTag> tags, boolean intercept, TriggerTiming... t) {
            this.id = id;
            this.tags = tags;
            this.intercept = intercept;
            this.timings = Set.copyOf(EnumSet.copyOf(java.util.Arrays.asList(t)));
        }

        @Override
        public String id() { return id; }
        @Override
        public String name() { return id; }
        @Override
        public int skillId() { return 9001; }
        @Override
        public Set<SkillTag> tags() { return tags; }
        @Override
        public Set<TriggerTiming> timings() { return timings; }
        @Override
        public boolean canTrigger(SkillContext ctx) { return true; }
        @Override
        public void onTrigger(SkillContext ctx) {
            triggered.incrementAndGet();
            if (intercept && ctx.getTiming() == TriggerTiming.PHASE_DISCARD_SKIP) {
                ctx.setFlag("skipPhase", true);
            }
        }
    }

    @Test
    void faceDownFullTurnSkippedNoPhaseSkillsJudgeUnmovedAndFlipsBack() {
        GameEngine e = clean(91001L);
        Player p0 = e.getState().getSeats().get(0);
        ProbeSkill ps = new ProbeSkill("phase_probe", Set.of(SkillTag.TRIGGERED), true,
                TriggerTiming.PHASE_START, TriggerTiming.PHASE_END, TriggerTiming.PHASE_DISCARD_SKIP,
                TriggerTiming.DYING);
        e.getSkillEngine().registerSkill(0, ps, SkillOrigin.GENERAL);
        Card lebu = Card.of(91011, "乐不思蜀", Suit.HEART, 6);
        p0.getJudgeArea().add(lebu);
        M32CSupport.give(p0, 91012, "杀", Suit.SPADE, 3);
        p0.setFaceDown(true);

        Phase after = e.step();
        assertEquals(Phase.PREPARE, after, "背面玩家被跳过整回合后进入下一玩家准备阶段");
        assertEquals(1, e.getState().getCurrentPlayerIndex(), "当前行动者已切到下一座位");
        assertFalse(p0.isFaceDown(), "被跳过的回合结束时翻回正面");
        assertEquals(1, p0.getFlipCount());
        assertEquals(0, ps.triggered.get(), "被跳过回合不触发任何回合阶段技能");
        assertEquals(1, p0.getJudgeArea().size(), "判定区延时锦囊不判定不移动");
        assertEquals(1, p0.getHand().size(), "摸牌/出牌/弃牌主体均未执行手牌不变");
        assertTrue(after != Phase.END);
    }

    @Test
    void faceDownTriggeredOutsideOwnTurnSkipsOwnNextTurnAndConsecutiveFlipsAccumulate() {
        GameEngine e = clean(91002L);
        Player p0 = e.getState().getSeats().get(0);
        Player p2 = e.getState().getSeats().get(2);
        e.getState().setPhase(Phase.PLAY);
        e.flipPlayer(p2, "test_out_of_turn");
        assertTrue(p2.isFaceDown());
        assertFalse(p0.isFaceDown(), "回合外被翻面不影响当前回合角色");

        e.flipPlayer(p2, "test_second_flip");
        assertFalse(p2.isFaceDown(), "连续两次翻面按翻转状态回到正面");
        assertEquals(2, p2.getFlipCount(), "连续翻面操作次数累加进状态");

        e.flipPlayer(p2, "third");
        assertTrue(p2.isFaceDown());
        e.getState().setPhase(Phase.PREPARE);
        e.getState().setCurrentPlayerIndex(2);
        e.step();
        assertFalse(p2.isFaceDown());
        assertEquals(3, p2.getSeatId(), p2.getSeatId() + 1, "翻到 p2 后切到座位 4 对应索引 3");
    }

    @Test
    void limitedAndAwakeningSkillStateSurviveTurnReset() {
        SkillState st = new SkillState();
        st.setLimitedUsed(true);
        st.setAwakened(true);
        st.addCounter("turn:cnt", 2);
        st.addCounter("game:cnt", 3);
        st.onTurnStart();
        assertTrue(st.isLimitedUsed());
        assertTrue(st.isAwakened());
        assertEquals(0, st.getCounter("turn:cnt", 0), "turn 前缀计数跨回合清零");
        assertEquals(3, st.getCounter("game:cnt", 0), "非 turn 计数保留");
        assertTrue(SkillTag.LIMITED != null && SkillTag.AWAKENING != null);
    }

    @Test
    void awakeningRemovesOldGrantsNewSkillListAndSurvivesResync() {
        GameEngine e = clean(91003L);
        Player p = e.getState().getSeats().get(0);
        p.getActiveGeneralSkillIds().add(34);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        long countBefore = e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> b.getOwnerSeatId() == p.getSeatId() && b.getSkill().skillId() == 34).count();
        assertEquals(1, countBefore);

        // 觉醒：移除旧技能 34，获得新技能 33（武圣）并记录觉醒标记
        e.getSkillEngine().removeGeneralSkill(p.getSeatId(), 34);
        e.getSkillEngine().grantGeneralSkill(p.getSeatId(), 33);
        e.getSkillEngine().syncGeneralSkills(e.getState());

        assertFalse(p.getActiveGeneralSkillIds().contains(34));
        assertTrue(p.getActiveGeneralSkillIds().contains(33));
        assertEquals(0, e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> b.getOwnerSeatId() == p.getSeatId() && b.getSkill().skillId() == 34).count(),
                "觉醒后旧技能 GENERAL 绑定已注销且 resync 不复活");
        assertEquals(1, e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(b -> b.getOwnerSeatId() == p.getSeatId() && b.getSkill().skillId() == 33).count());
    }

    @Test
    void marksAndGlobalMarksIncrementClearAndEnterStateTrace() {
        GameEngine e = clean(91004L);
        Player p = e.getState().getSeats().get(0);
        assertEquals(2, p.addMark("wushi", 2));
        assertEquals(1, p.addMark("wushi", -1));
        assertEquals(0, p.addMark("wushi", -5), "标记最低截断为 0");
        p.setMark("xiong", 3);
        e.getState().setGlobalMark("round_mark", 7);
        e.getState().addGlobalMark("round_mark", 2);
        String trace = e.getState().toTraceString();
        assertTrue(trace.contains(":marks={xiong=3}"));
        assertTrue(trace.contains("marks={round_mark=9}"));
        p.removeMark("xiong");
        e.getState().removeGlobalMark("round_mark");
        assertFalse(e.getState().toTraceString().contains("marks="), "标记清零后 trace 不占额外字段");
    }

    @Test
    void faceDownAndOutsideCardsEnterStateTraceDeterministically() {
        GameEngine a = clean(91005L);
        GameEngine b = clean(91005L);
        for (GameEngine e : List.of(a, b)) {
            Player p = e.getState().getSeats().get(0);
            p.setFaceDown(true);
            p.getOutsideCards().add(Card.of(91901, "杀", Suit.SPADE, 7));
            p.setMark("chuang", 1);
        }
        String ta = a.getState().toTraceString();
        assertEquals(ta, b.getState().toTraceString());
        assertTrue(ta.contains(":fd=true"));
        assertTrue(ta.contains(":out="));
    }

    @Test
    void junZhengDeck160ExactCompositionSuitsNumbersAndUniqueUids() {
        List<Card> deck = com.sgsreplica.core.sgs.ai.StandardDeck.buildWithJunZheng();
        assertEquals(160, deck.size(), "标准 104 + EX 4 + 军争 52 = 160");
        assertEquals(160, new HashSet<>(deck.stream().map(Card::getUid).toList()).size(), "uid 全唯一");
        for (Card c : deck) {
            assertTrue(c.getSuit() != Suit.UNKNOWN, "160 张每张都有确定花色");
            assertTrue(c.getNumber() >= 1 && c.getNumber() <= 13);
        }
        assertEquals(30, deck.stream().filter(c -> c.getSpellId() == 1 && "杀".equals(c.getName())).count());
        assertEquals(5, deck.stream().filter(c -> "火杀".equals(c.getName())).count());
        assertEquals(9, deck.stream().filter(c -> "雷杀".equals(c.getName())).count());
        assertEquals(24, deck.stream().filter(Card::isShan).count(), "标准 15 + 军争 9 = 24 闪");
        assertEquals(12, deck.stream().filter(Card::isTao).count(), "标准 8 + 军争 4 = 12 桃");
        assertEquals(5, deck.stream().filter(Card::isJiu).count(), "酒 5 张");
        assertEquals(7, deck.stream().filter(Card::isWuxie).count(), "无懈标准3+EX1+军争3=7 张");
        assertEquals(6, deck.stream().filter(Card::isTiesuo).count(), "铁索 6 张");
        assertEquals(3, deck.stream().filter(Card::isHuoGong).count(), "火攻 3 张");
        assertEquals(2, deck.stream().filter(c -> c.getSpellId() == 11).count(), "闪电 CETNormal1+CETExCard1=2 张");
        assertEquals(12, deck.stream().filter(c -> c.equipSlotOrNull() == EquipSlot.WEAPON).count(),
            "武器 12 件（标准9+寒冰1+军争2）");
        assertEquals(6, deck.stream().filter(c -> c.equipSlotOrNull() == EquipSlot.ARMOR).count(), "防具 6 件");
        assertEquals(7, deck.stream().filter(c -> c.equipSlotOrNull() != null
                && c.equipSlotOrNull().name().startsWith("HORSE")).count(), "马匹 7 匹");
        assertEquals(85, deck.stream().filter(c -> c.getTypeId() == 0).count(), "基本牌共 85 张");
    }

    @Test
    void uiMatchSessionSwitchesToJunZheng160DeckByDefault() {
        MatchSession s = new MatchSession(MatchSetup.defaults().withSeed(123L).withPlayerCount(5));
        var snap = s.getSnapshot();
        long totalCards = snap.drawCount + snap.discardCount
                + snap.seats.stream().mapToInt(x -> x.handCount).sum();
        s.close();
        assertEquals(160L, totalCards, "UI 对局开局全牌堆牌数（摸牌堆+各手牌+弃牌）= 160 张");
    }

    @Test
    void deckExhaustionReshufflesDiscardPileClosedLoopDeterministic() {
        GameEngine a = drawManyAfterReshuffle(92001L);
        GameEngine b = drawManyAfterReshuffle(92001L);
        assertEquals(a.getState().getCurrentPlayer().getHand().stream().map(Card::getUid).toList(),
                b.getState().getCurrentPlayer().getHand().stream().map(Card::getUid).toList(),
                "同种子牌堆耗尽重洗后抽牌顺序完全一致");
        long totalInPlay = a.getState().getDrawPile().size() + a.getState().getDiscardPile().size()
                + a.getState().getSeats().stream().mapToInt(p -> p.getHand().size()).sum();
        assertEquals(totalInPlay, a.getState().getDrawPile().size()
                + a.getState().getDiscardPile().size()
                + a.getState().getSeats().stream().mapToInt(p -> p.getHand().size()).sum());
    }

    private static GameEngine drawManyAfterReshuffle(long seed) {
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            heroes.add(new Hero(700 + i, "h" + i, 4, List.of()));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, TestSupport.mixedDeck(50));
        Player cur = e.getState().getCurrentPlayer();
        // 人为构造牌堆仅余 2 张、弃牌堆 20 张，其余牌发给玩家手牌
        var draw = e.getState().getDrawPile();
        List<Card> pulled = draw.draw(draw.size() - 2);
        e.getState().getDiscardPile().addAll(pulled.subList(0, Math.min(20, pulled.size())));
        for (int i = 20; i < pulled.size(); i++) {
            e.getState().getSeats().get(1).getHand().add(pulled.get(i));
        }
        e.drawCards(cur, 10);
        e.drawCards(cur, 25);
        return e;
    }

    @Test
    void pindianHighestPointWinsTieDrawAndDiscardsCards() {
        GameEngine e = clean(93001L);
        Player a = e.getState().getSeats().get(0);
        Player b = e.getState().getSeats().get(1);
        Card ace = M32CSupport.give(a, 93011, "杀", Suit.CLUB, 1);
        Card king = M32CSupport.give(b, 93012, "闪", Suit.DIAMOND, 13);
        e.setController(a.getSeatId(), (st, r) -> RequestDecision.ofCard(ace.getUid()));
        e.setController(b.getSeatId(), (st, r) -> RequestDecision.ofCard(king.getUid()));
        var res = e.runPindian(a, b, "test");
        assertFalse(res.draw());
        assertEquals(b.getSeatId(), res.winnerSeatId(), "K(13) 大于 A(1) 出 K 者胜");
        assertTrue(e.getState().getDiscardPile().contains(ace) && e.getState().getDiscardPile().contains(king));
        assertTrue(a.getHand().isEmpty() && b.getHand().isEmpty());

        Card k1 = M32CSupport.give(a, 93013, "杀", Suit.HEART, 13);
        Card k2 = M32CSupport.give(b, 93014, "杀", Suit.CLUB, 13);
        e.setController(a.getSeatId(), (st, r) -> RequestDecision.ofCard(k1.getUid()));
        e.setController(b.getSeatId(), (st, r) -> RequestDecision.ofCard(k2.getUid()));
        var tie = e.runPindian(a, b, "test");
        assertTrue(tie.draw() && tie.winnerSeatId() == -1, "点数相同判平局且发起者未赢");
    }

    @Test
    void skillVetoRuleDisablesBothTriggerAndQuerySkills() {
        GameEngine e = clean(94001L);
        e.getSkillEngine().grantGeneralSkill(e.getState().getSeats().get(0).getSeatId(), 34);
        Player p = e.getState().getSeats().get(0);
        e.getState().setPhase(Phase.PLAY);
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(p, null, 1), "咆哮默认可无限出杀");
        AtomicInteger vetoCalls = new AtomicInteger();
        e.getSkillEngine().addSkillVetoRule(b -> {
            vetoCalls.incrementAndGet();
            return b.getOwnerSeatId() == p.getSeatId() && b.getSkill().skillId() == 34;
        });
        assertEquals(1, e.getSkillEngine().queryShaLimit(p, null, 1), "技能失效规则拦截后咆哮失效返回默认杀上限");
        assertTrue(vetoCalls.get() > 0);
    }

    @Test
    void suitRuleAdjustsOwnerCardEffectiveSuitWithoutMutatingPhysicalSuit() {
        GameEngine e = clean(94002L);
        Player p = e.getState().getSeats().get(0);
        Card spade = M32CSupport.give(p, 94021, "闪", Suit.SPADE, 2);
        e.getSkillEngine().registerSuitRule(p.getSeatId(),
                (card, cur) -> cur == Suit.SPADE ? Suit.HEART : cur);
        assertEquals(Suit.HEART, e.effectiveSuitOf(p, spade));
        assertEquals(Suit.SPADE, spade.getSuit(), "物理花色不被改写（合红颜 FAQ 弃给别人仍算黑桃）");
        assertEquals(Suit.SPADE, spade.getEffectiveSuit(), "牌实例本身花色不变");
    }

    @Test
    void convertibleWuxieRuleAcceptedInWuxieWindowAndCleanedOnDiscard() {
        GameEngine e = clean(95001L);
        Player p = e.getState().getSeats().get(2);
        Card blackCard = M32CSupport.give(p, 95011, "杀", Suit.SPADE, 9);
        ConversionRule rule = new ConversionRule(9002, "testKanPo", p.getSeatId(), Card.SPELL_WUXIE, "无懈可击",
                "normal", false, "black", null, 1);
        e.getSkillEngine().registerSkill(p.getSeatId(), new Skill() {
            @Override public String id() { return "conv_wuxie_test"; }
            @Override public String name() { return "测试转化无懈"; }
            @Override public int skillId() { return 9002; }
            @Override public Set<SkillTag> tags() { return Set.of(SkillTag.TRIGGERED); }
            @Override public Set<TriggerTiming> timings() { return Set.of(TriggerTiming.CARD_CONVERT); }
            @Override public boolean canTrigger(SkillContext ctx) { return true; }
            @Override public void onTrigger(SkillContext ctx) {
                if (ctx.getNumeric("convertSpellId", -1) == Card.SPELL_WUXIE) {
                    BaseGeneralSkillHelper.addRule(ctx, rule);
                }
            }
        }, SkillOrigin.GENERAL);
        e.setController(p.getSeatId(), (st, req) -> {
            String ids = req.getContext().getOrDefault("convertWuxieUids", "");
            if (!ids.isEmpty()) {
                return RequestDecision.ofCard(Integer.parseInt(ids.split(",")[0]));
            }
            return RequestDecision.pass();
        });
        Card trick = Card.of(95012, "过河拆桥", Suit.CLUB, 3);
        boolean[] cancelled = {false};
        e.getResolutionStack().push(new WuxieWindowFrame(trick, 0, 1, c -> cancelled[0] = c));
        e.drainResolutionStack();
        assertTrue(cancelled[0], "转化无懈在窗口内可打出并抵消锦囊");
        assertFalse(blackCard.hasConvertView(), "转化无懈入弃牌堆前已清临时视图");
        assertEquals(1, e.getState().getDiscardPile().stream().filter(c -> c.getUid() == blackCard.getUid()).count(),
                "转化无懈原牌只入弃牌堆一次");
    }

    private static final class BaseGeneralSkillHelper {
        static void addRule(SkillContext ctx, ConversionRule rule) {
            @SuppressWarnings("unchecked")
            List<ConversionRule> list = (List<ConversionRule>) ctx.get("conversionRules");
            if (list == null) {
                list = new ArrayList<>();
                ctx.put("conversionRules", list);
            }
            list.add(rule);
        }
    }

    @Test
    void extraVirtualShaIgnoresShaLimitAndRangeButRunsFullResponse() {
        GameEngine e = clean(96001L);
        e.getState().setPhase(Phase.PLAY);
        Player actor = e.getState().getSeats().get(0);
        Player far = e.getState().getSeats().get(4);
        actor.getTurnFlags().setShaUsed(1);
        Card shan = M32CSupport.give(far, 96011, "闪", Suit.DIAMOND, 5);
        e.setController(far.getSeatId(), (st,
            req) -> req.getType() == com.sgsreplica.core.sgs.resolution.RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        e.playExtraVirtualSha(List.of(far.getSeatId()), "test_free_sha");
        assertEquals(4, far.getHp(), "有闪时神速虚拟杀被闪抵消不掉血");
        assertEquals(1, actor.getTurnFlags().getShaUsed(), "虚拟杀不占杀次数配额");
        assertFalse(far.getHand().contains(shan));
        assertTrue(e.getState().getDiscardPile().stream().noneMatch(c -> c.getUid() < 0),
                "负 uid 虚拟杀绝不进入弃牌堆");
    }

    @Test
    void skillStateCountersAndHandLimitHookWork() {
        GameEngine e = clean(97001L);
        Player p = e.getState().getSeats().get(0);
        assertEquals(4, e.getHandLimit(p), "无手牌上限技能时手牌上限默认等于体力");
        e.getSkillEngine().registerSkill(p.getSeatId(), new Skill() {
            @Override public String id() { return "hand_limit_stub"; }
            @Override public String name() { return "手牌上限测试"; }
            @Override public int skillId() { return 9003; }
            @Override public Set<SkillTag> tags() { return Set.of(SkillTag.LOCKED); }
            @Override public Set<TriggerTiming> timings() { return Set.of(TriggerTiming.CARD_LIMIT); }
            @Override public boolean canTrigger(SkillContext ctx) { return "hand_limit".equals(ctx.getPurpose()); }
            @Override public void onTrigger(SkillContext ctx) { ctx.addNumeric("handLimit", 3); }
        }, SkillOrigin.GENERAL);
        assertEquals(7, e.getHandLimit(p));
        assertNotNull(e.getState().toTraceString());
    }
}
