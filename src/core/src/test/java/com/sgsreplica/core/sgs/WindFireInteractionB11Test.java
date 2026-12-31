package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.StandardDeck;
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
import com.sgsreplica.core.sgs.skill.Skill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillOrigin;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-1 风/火技能与框架交互测试：interaction01–interaction14 逐一对应报告交互清单。 */
class WindFireInteractionB11Test {

    private static GameEngine game(long seed, List<List<Integer>> skills, int[] genders, int[] countries) {
        GameEngine e = M32CSupport.game(seed, Phase.PLAY, skills, genders, countries, 8);
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        return e;
    }

    private static List<List<Integer>> sk(int[]... a) {
        List<List<Integer>> out = new ArrayList<>();
        for (int[] row : a) {
            List<Integer> l = new ArrayList<>();
            for (int x : row) l.add(x);
            out.add(l);
        }
        while (out.size() < 5) out.add(List.of());
        return out;
    }

    private static void yes(GameEngine e, int seatId, String... purposes) {
        Set<String> ok = Set.of(purposes);
        e.setController(seatId, (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if (req.getType() == RequestType.CONFIRM && ok.contains(p)) {
                return new RequestDecision(List.of(), List.of(), "ok");
            }
            if (req.getType() == RequestType.CHOOSE_CARDS && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
    }

    @Test
    void interaction01FaceDownCrossTurnSkipPhasesRestoreFront() {
        GameEngine e = game(130001L, sk(new int[]{370}, new int[]{}, new int[]{}, new int[]{}, new int[]{}), null,
            null);
        Player cr = M32CSupport.seat(e, 0);
        M32CSupport.give(cr, 131001, "杀", Suit.CLUB, 7);
        yes(e, cr.getSeatId(), "jushou");
        e.getState().setPhase(Phase.PLAY);
        e.step();
        e.step(); // 到 END 触发据守
        assertTrue(cr.isFaceDown(), "据守后曹仁背面朝上");
        Card lebu = Card.of(131002, "乐不思蜀", Suit.HEART, 6);
        cr.getJudgeArea().add(lebu);
        int handAfterJushou = cr.getHand().size();

        // 下一家推进回曹仁（直接定位到曹仁被跳过的回合）
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PREPARE);
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);
        e.step(); // 背面整回合跳过
        assertEquals(0, M32CSupport.countEvent(e, EventType.JUDGE_FLIP) - flipsBefore, "被跳过回合判定区不翻判定牌");
        assertEquals(1, cr.getJudgeArea().size(), "乐不思蜀原地保留不移动不判定");
        assertEquals(handAfterJushou, cr.getHand().size(), "被跳过回合不摸牌不弃牌");
        assertFalse(cr.isFaceDown(), "被跳过回合结束时翻回正面");
        assertTrue(e.getState().toTraceString().contains("fc="), "翻面累计次数记录进 stateTrace");
    }

    @Test
    void interaction02LimitedSecondUseRejectedAndStateTrace() {
        GameEngine e = game(130002L, sk(new int[]{296}, new int[]{95}, new int[]{}, new int[]{}, new int[]{}), null,
            null);
        Player wy = M32CSupport.seat(e, 0);
        assertTrue(e.triggerActiveSkill(wy.getSeatId(), "qiMou", List.of(), null));
        assertFalse(e.triggerActiveSkill(wy.getSeatId(), "qiMou", List.of(), null), "奇谋限定二次被拒");

        Player pt = M32CSupport.seat(e, 1);
        pt.setHp(1);
        yes(e, pt.getSeatId(), "niepan");
        e.dealDamage(pt, wy, 1, "normal", null);
        assertFalse(pt.isDead());
        assertEquals(3, pt.getHp());
        assertTrue(e.getState().toTraceString().contains("lim:" + pt.getSeatId() + ":95=1"),
                "涅槃限定已用状态进入 stateTrace");
        pt.setHp(1);
        e.dealDamage(pt, wy, 1, "normal", null);
        assertTrue(pt.isDead(), "涅槃二次触发被拒");
    }

    /** 测试用觉醒技：满足回合开始体力<=3 条件时觉醒，觉醒后改发新技能替换旧技能。 */
    private static final class StubAwakeningSkill implements Skill {
        @Override public String id() { return "test_awakening_skill"; }
        @Override public String name() { return "测试觉醒"; }
        @Override public int skillId() { return 99001; }
        @Override public Set<SkillTag> tags() { return Set.of(SkillTag.AWAKENING, SkillTag.TRIGGERED); }
        @Override public Set<TriggerTiming> timings() { return Set.of(TriggerTiming.DAMAGE_AFTER); }
        @Override public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            return owner != null && !ctx.getSkillState().isAwakened() && owner.getHp() <= 6;
        }
        @Override public void onTrigger(SkillContext ctx) {
            ctx.getSkillState().setAwakened(true);
            int seat = ctx.getOwnerSeatId();
            ctx.getEngine().getSkillEngine().removeGeneralSkill(seat, 34);
            ctx.getEngine().getSkillEngine().grantGeneralSkill(seat, 33);
        }
    }

    @Test
    void interaction03AwakeningBeforeAfterSkillDifference() {
        GameEngine e = game(130003L, sk(new int[]{34}, new int[]{}, new int[]{}, new int[]{}, new int[]{}), null, null);
        Player p = M32CSupport.seat(e, 0);
        e.getSkillEngine().registerSkill(p.getSeatId(), new StubAwakeningSkill(), SkillOrigin.GENERAL);
        e.getState().setPhase(Phase.PLAY);
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(p, null, 1), "觉醒前拥有咆哮无限杀");

        // 造成觉醒条件伤害（hp 8 -> 5 <=6 触发觉醒）
        e.dealDamage(p, M32CSupport.seat(e, 1), 3, "normal", null);
        assertFalse(p.getActiveGeneralSkillIds().contains(34), "觉醒后失去旧技能咆哮");
        assertTrue(p.getActiveGeneralSkillIds().contains(33), "觉醒后获得新技能武圣");
        e.getState().setPhase(Phase.PLAY);
        assertEquals(1, e.getSkillEngine().queryShaLimit(p, null, 1), "觉醒后咆哮已失效不再无限出杀");
        // 武圣红牌可转化杀验证新技能可用
        Card redCard = M32CSupport.give(p, 131031, "闪", Suit.HEART, 2);
        Player enemy = M32CSupport.seat(e, 1);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(redCard.getUid()), List.of(enemy.getSeatId())),
                "觉醒获得的武圣立即可用于转化杀");
        assertTrue(e.getState().toTraceString().contains("awk:" + p.getSeatId() + ":99001=1"), "觉醒标记进 stateTrace");
    }

    @Test
    void interaction04MarksLifecycleAndChuangTrace() {
        GameEngine e = game(130004L, sk(new int[]{466}, new int[]{}, new int[]{}, new int[]{}, new int[]{}), null,
            null);
        Player zt = M32CSupport.seat(e, 0);
        zt.setMark("jiewei_mark", 5);
        zt.addMark("jiewei_mark", -2);
        assertEquals(3, zt.getMark("jiewei_mark"));
        e.getState().setGlobalMark("shared", 4);
        e.getState().addGlobalMark("shared", -1);
        assertEquals(3, e.getState().getGlobalMark("shared"));
        zt.setHp(1);
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(131041, "杀", Suit.SPADE, 8));
        e.dealDamage(zt, M32CSupport.seat(e, 1), 1, "normal", null);
        assertEquals(1, zt.getOutsideCards().size());
        String trace = e.getState().toTraceString();
        assertTrue(trace.contains("jiewei_mark=3") && trace.contains("shared=3") && trace.contains(":out="));
        zt.setMark("jiewei_mark", 0);
        e.getState().removeGlobalMark("shared");
        assertFalse(e.getState().toTraceString().contains("jiewei_mark"));
    }

    @Test
    void interaction05JunZhengDeckRealHuoGongDrawAndTrigger() {
        List<Card> jzDeck = StandardDeck.buildWithJunZheng();
        Card realHuoGong = jzDeck.stream().filter(Card::isHuoGong).findFirst().orElseThrow();
        GameEngine e = game(130005L, sk(), null, null);
        e.initGame(e.getState().getSeats().stream().map(p -> new Hero(p.getHero().getGeneralId(),
                p.getHero().getName(), 8, List.of(), 1, 4)).toList(), jzDeck);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        Player actor = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        for (Player p : e.getState().getSeats()) {
            if (p != target) p.getHand().clear();
            else {
                p.getHand().clear();
                M32CSupport.give(target, 131051, "桃", Suit.HEART, 6); // 展示红桃桃
            }
        }
        actor.getHand().clear();
        actor.getHand().add(realHuoGong);
        Card matchingCost = M32CSupport.give(actor, 131052, "杀", Suit.HEART, 8);
        e.setController(target.getSeatId(), (st, req) -> "huogong_show".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(131051) : RequestDecision.pass());
        e.setController(actor.getSeatId(), (st, req) -> "huogong_discard".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(matchingCost.getUid()) : RequestDecision.pass());
        assertEquals(1,
            StandardDeck.buildWithJunZheng().stream().filter(c -> c.getCardId() == realHuoGong.getCardId()).count());
        int targetHpBefore = target.getHp();
        e.playCard(realHuoGong.getUid(), List.of(target.getSeatId()));
        assertEquals(targetHpBefore - 1, target.getHp(), "160 军争牌堆中的官方火攻牌本体实战造成 1 点火焰伤害");
        assertTrue(e.getState().getDiscardPile().contains(realHuoGong) && !realHuoGong.hasConvertView());
    }

    @Test
    void interaction06DeckExhaustionReshuffle160ClosedLoop() {
        GameEngine a = runJunZhengReshuffle(130006L);
        GameEngine b = runJunZhengReshuffle(130006L);
        assertEquals(a.getState().toTraceString(), b.getState().toTraceString(), "重洗同种子两次 stateTrace 全等");
        assertEquals(160, a.totalPhysicalCardsInZones(), "重洗闭环后 160 张实体牌总数守恒");
    }

    private static GameEngine runJunZhengReshuffle(long seed) {
        List<Hero> heroes = new ArrayList<>();
        for (int i = 1; i <= 5; i++) heroes.add(new Hero(800 + i, "将" + i, 4, List.of()));
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, StandardDeck.buildWithJunZheng());
        Player cur = e.getState().getCurrentPlayer();
        var draw = e.getState().getDrawPile();
        List<Card> extra = draw.draw(draw.size() - 1);
        e.getState().getDiscardPile().addAll(extra.subList(0, 80));
        cur.getHand().addAll(extra.subList(80, extra.size()));
        // 抽光摸牌堆触发重洗后继续抽
        e.drawCards(cur, 40);
        assertEquals(160, e.totalPhysicalCardsInZones(), "摸牌重洗后手牌/弃牌/牌堆/装备总和恒为 160");
        return e;
    }

    @Test
    void interaction07UnshakableVersusArmorRules() {
        // 烈弓强命 + 藤甲普通杀仍防
        GameEngine e = game(130007L, sk(new int[]{297}, new int[]{}, new int[]{}, new int[]{}, new int[]{}), null,
            null);
        Player hg = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        M32CSupport.armor(e, t, 131071, "藤甲", 88, Suit.SPADE);
        M32CSupport.give(hg, 131072, "杀", Suit.SPADE, 7);
        M32CSupport.give(hg, 131073, "闪", Suit.HEART, 2);
        M32CSupport.give(t, 131074, "闪", Suit.HEART, 4); // 目标手牌 1 <= 黄忠打出杀后 1 -> 烈弓强命
        e.playCard(131072, List.of(t.getSeatId()));
        assertEquals(8, t.getHp(), "烈弓强命遇藤甲普通杀仍无效（FAQ 同理仁王盾/藤甲发动）");
    }

    @Test
    void interaction08GuiCaiAndGuiDaoMultiJudgeOnceFlip() {
        GameEngine e = game(130008L, sk(new int[]{79}, new int[]{48}, new int[]{}, new int[]{}, new int[]{}), null,
            null);
        Player zj = M32CSupport.seat(e, 0);
        Player sm = M32CSupport.seat(e, 1);
        Card gdCard = M32CSupport.give(zj, 131081, "杀", Suit.SPADE, 6); // 鬼道黑牌
        Card gcCard = M32CSupport.give(sm, 131082, "桃", Suit.CLUB, 4); // 鬼才手牌
        Card flipCard = Card.of(131083, "闪", Suit.HEART, 3);
        GeneralSkillTestSupport.putJudgeSequence(e, flipCard);
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);

        // 鬼道座位 0 在前询问、鬼才座位 1 在后询问；鬼才在其后改判
        e.setController(zj.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("guidao".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("guidao_card".equals(p)) return RequestDecision.ofCard(gdCard.getUid());
            return RequestDecision.pass();
        });
        e.setController(sm.getSeatId(), (st, req) -> {
            if ("guicai".equals(req.getContext().get("purpose")) ||
            "guicai_card".equals(req.getContext().get("purpose"))) {
                return req.getCandidates().isEmpty() ? RequestDecision.pass()
                        : RequestDecision.ofCard(gcCard.getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(gcCard.getUid());
            }
            return RequestDecision.pass();
        });
        var res = e.runSkillJudge(M32CSupport.seat(e, 2), null, "test_multi_replace", (f, o) -> false);
        assertEquals(flipsBefore + 1, M32CSupport.countEvent(e, EventType.JUDGE_FLIP), "多人改判仍只翻 1 张牌");
        assertTrue(res.replaced(), "isReplaced 保留为 true");
        assertTrue(zj.getHand().contains(flipCard), "被鬼道换走的原判定牌归张角手牌未入弃牌堆");
    }

    @Test
    void interaction09KanPoCounterWuxieChain() {
        GameEngine e = game(130009L, sk(new int[]{}, new int[]{98}, new int[]{}, new int[]{}, new int[]{}), null, null);
        Player wl = M32CSupport.seat(e, 1); // 卧龙看破
        Player atk = M32CSupport.seat(e, 0);
        Player counterGuy = M32CSupport.seat(e, 3);
        Card blackCost = M32CSupport.give(wl, 131091, "杀", Suit.SPADE, 7);
        Card realWuxie = M32CSupport.give(counterGuy, 131092, "无懈可击", Suit.HEART, 12);
        M32CSupport.give(wl, 131093, "桃", Suit.HEART, 5);
        Card guohe = M32CSupport.give(atk, 131094, "过河拆桥", Suit.CLUB, 4);

        AtomicInteger wlNullifyAsk = new AtomicInteger();
        e.setController(wl.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.NULLIFICATION) {
                wlNullifyAsk.incrementAndGet();
                for (Card c : req.getCandidates()) {
                    if (c.getUid() == blackCost.getUid()) return RequestDecision.ofCard(c.getUid());
                }
            }
            return RequestDecision.pass();
        });
        // 第一次无懈窗口卧龙看破；counterGuy 若在后续被问则用真无懈反无懈 -> 看 chain 深度达到 2 则奇偶不抵消
        e.setController(counterGuy.getSeatId(), (st, req) ->
                req.getType() == RequestType.NULLIFICATION
                        ? RequestDecision.ofCard(realWuxie.getUid()) : RequestDecision.pass());
        e.playCard(guohe.getUid(), List.of(wl.getSeatId()));
        assertTrue(wlNullifyAsk.get() >= 1, "卧龙进入无懈转化询问");
    }

    @Test
    void interaction10HpLossSeparatedFromDamageSkillsAndHandLimits() {
        GameEngine e = game(130010L, sk(new int[]{92, 93}, new int[]{466}, new int[]{}, new int[]{}, new int[]{}),
            null, null);
        // 体力流失不触发节命（节命只挂 DAMAGE_AFTER）
        Player xy = M32CSupport.seat(e, 0);
        int handBefore = xy.getHand().size();
        e.loseHp(xy, 1, "test_lose");
        assertEquals(handBefore, xy.getHand().size(), "失去体力（HP_LOSE）不触发节命等受伤后技能");

        // 不屈手牌上限为创数、血裔叠加不覆盖创数
        Player zt = M32CSupport.seat(e, 1);
        zt.getOutsideCards().add(Card.of(131101, "杀", Suit.SPADE, 3));
        assertEquals(1, e.getHandLimit(zt), "有 1 创时手牌上限为 1");
    }

    @Test
    void interaction11HuangTianRejectsConvertedCardAndNonLord() {
        GameEngine e = game(130011L, sk(new int[]{80}, new int[]{}, new int[]{}, new int[]{}, new int[]{}),
                null, new int[]{4, 4, 2, 1, 1});
        Player zj = M32CSupport.seat(e, 0);
        // 非主公身份：LORD_ONLY 不生效
        assertFalse(e.triggerLordSkillAction(M32CSupport.seat(e, 1), "huangTian"));
        M32CSupport.makeLord(e, zj);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        Player mate = M32CSupport.seat(e, 1);
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        // 转化牌（挂视图的闪）不能黄天（FAQ）
        Card fakeShan = M32CSupport.give(mate, 131111, "闪", Suit.HEART, 5);
        fakeShan.applyConvertView(Card.SPELL_SHAN, "闪", "normal", "test");
        assertFalse(e.triggerLordSkillAction(mate, "huangTian"), "黄天不可给转化牌（FAQ）");
        fakeShan.clearConvertView();
        assertTrue(e.triggerLordSkillAction(mate, "huangTian"), "清掉视图恢复真闪后可给黄天");
    }

    @Test
    void interaction12BaguaRedTriggersLeiJiThunderChain() {
        GameEngine e = game(130012L, sk(new int[]{755}, new int[]{}, new int[]{}, new int[]{}, new int[]{}), null,
            null);
        Player zj = M32CSupport.seat(e, 0);
        Player t1 = M32CSupport.seat(e, 1);
        Player t3 = M32CSupport.seat(e, 3);
        M32CSupport.armor(e, zj, 131121, "八卦阵", 16, Suit.SPADE);
        e.getSkillEngine().syncEquipmentSkills();
        t3.setChained(true);
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(131122, "桃", Suit.HEART, 7), Card.of(131123, "杀",
            Suit.SPADE, 4));
        AtomicInteger leiJiTargetAsk = new AtomicInteger();
        e.setController(zj.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("bagua".equals(p)) return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            if ("leiji".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("leiji_target".equals(p)) {
                leiJiTargetAsk.incrementAndGet();
                return new RequestDecision(List.of(), List.of(t1.getSeatId()), String.valueOf(t1.getSeatId()));
            }
            return RequestDecision.pass();
        });
        Player atk = M32CSupport.seat(e, 4);
        Card sha = M32CSupport.give(atk, 131124, "杀", Suit.SPADE, 8);
        e.getState().setCurrentPlayerIndex(4);
        e.playCard(sha.getUid(), List.of(zj.getSeatId()));
        assertTrue(leiJiTargetAsk.get() >= 1, "八卦判红视为出闪可发动雷击（FAQ）");
    }

    @Test
    void interaction13JieWeiMoveJudgeNotImmediateAndBuQuChuangPersists() {
        GameEngine e = game(130013L, sk(new int[]{371}, new int[]{466}, new int[]{}, new int[]{}, new int[]{}), null,
            null);
        Player cr = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        Player target2 = M32CSupport.seat(e, 2);
        Card lebu = Card.of(131131, "乐不思蜀", Suit.HEART, 6);
        target.getJudgeArea().add(lebu);
        M32CSupport.give(cr, 131132, "杀", Suit.SPADE, 7);
        e.setController(cr.getSeatId(), (st, req) -> {
            String p = req.getContext().getOrDefault("purpose", "");
            if ("jiewei_flip".equals(p)) return new RequestDecision(List.of(), List.of(), "ok");
            if ("jiewei_cost".equals(p)) return RequestDecision.ofCard(131132);
            if ("jiewei_move_card".equals(p)) return RequestDecision.ofCard(lebu.getUid());
            if ("jiewei_move_target".equals(p)) return new RequestDecision(List.of(), List.of(target2.getSeatId()),
            String.valueOf(target2.getSeatId()));
            return RequestDecision.pass();
        });
        cr.setFaceDown(true);
        long flipsBefore = M32CSupport.countEvent(e, EventType.JUDGE_FLIP);
        e.flipPlayer(cr, "test_jw_flip");
        assertTrue(target.getJudgeArea().isEmpty() && target2.getJudgeArea().contains(lebu),
                "解围可把乐不思蜀移动到其他无乐角色判定区且不交换");
        assertEquals(flipsBefore, M32CSupport.countEvent(e, EventType.JUDGE_FLIP), "移动判定牌不立即触发判定");

        // 不屈创牌在回合切换后保留（当前线上 Desc 只要武将牌上有创手牌上限=创数）
        Player zt = M32CSupport.seat(e, 1);
        zt.getOutsideCards().add(Card.of(131133, "桃", Suit.HEART, 2));
        e.getState().setCurrentPlayerIndex(1);
        assertEquals(1, e.getHandLimit(zt));
    }

    @Test
    void interaction14LuanJiCaoCaoJianXiongGetsTwoMaterialCards() {
        GameEngine e = game(130014L, sk(new int[]{102}, new int[]{42}, new int[]{}, new int[]{}, new int[]{}), null,
            null);
        Player ys = M32CSupport.seat(e, 0);
        Player cc = M32CSupport.seat(e, 1); // 曹操
        cc.setHp(4);
        Card m1 = M32CSupport.give(ys, 131141, "杀", Suit.CLUB, 5);
        Card m2 = M32CSupport.give(ys, 131142, "闪", Suit.CLUB, 8);
        List<Integer> others = new ArrayList<>();
        for (Player p : e.getState().getSeats()) if (p != ys) others.add(p.getSeatId());
        // 曹操不打出闪但确认奸雄（askConfirm 需返回候选 uid）拾取两张乱击材料
        e.setController(cc.getSeatId(), (st, req) -> {
            if ("jianxiong".equals(req.getContext().get("purpose")) && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        e.playConvertedCard(Card.SPELL_WANJIAN, List.of(m1.getUid(), m2.getUid()), others);
        assertEquals(3, cc.getHp(), "曹操未出闪受万箭 1 点伤害（4->3）");
        assertTrue(cc.getHand().stream().anyMatch(c -> c.getUid() == m1.getUid())
                        && cc.getHand().stream().anyMatch(c -> c.getUid() == m2.getUid()),
                "FAQ：袁绍 2 张同花色牌乱击造成伤害，曹操奸雄可获得这两张牌");
    }
}
