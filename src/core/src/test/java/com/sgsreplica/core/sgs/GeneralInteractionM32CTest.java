package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * M3-2C 点名交互 12 项逐一对应单测（①-⑫）+ 2 项补充交互（⑬ 无双护驾多闪、⑭ 急救与救援势力区分）。
 */
class GeneralInteractionM32CTest {

    // ① 流离转空城被拒 / 转谦逊可（杀）
    @Test
    void interaction01LiuliKongChengForbiddenQianXunAllowed() {
        // 大乔座位 index 0（射程 1），杀使用者 index 1，index 2/3 距离 2 超射程，仅 index 4 相邻可作潜在候选
        GameEngine ek = M32CSupport.game(72001L, Phase.PLAY,
                List.of(List.of(61), List.of(), List.of(), List.of(), List.of(36)),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dqK = M32CSupport.seat(ek, 0);
        Player atkK = M32CSupport.seat(ek, 1);
        Player kong = M32CSupport.seat(ek, 4);
        kong.getHand().clear();
        assertTrue(kong.getHand().isEmpty(), "空城目标手牌为空");
        M32CSupport.give(dqK, 53001, "闪", Suit.HEART, 2);
        Card shaK = Card.of(53002, "杀", Suit.CLUB, 5);
        SkillContext ctxK = new SkillContext(ek, TriggerTiming.TARGET_MODIFY)
                .setActor(atkK).setTarget(dqK).setCard(shaK)
                .setPurpose("target_redirect").setTargetSeatIds(List.of(dqK.getSeatId()));
        ek.getSkillEngine().emit(TriggerTiming.TARGET_MODIFY, ctxK);
        assertEquals(-1, ctxK.getNumeric("retargetSeatId", -1), "唯一射程内其它角色为空城时不可流离");
        assertEquals(1, dqK.getHand().size(), "流离未发动不弃代价牌");

        GameEngine eq = M32CSupport.game(72002L, Phase.PLAY,
                List.of(List.of(61), List.of(), List.of(), List.of(), List.of(58)),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dqQ = M32CSupport.seat(eq, 0);
        Player atkQ = M32CSupport.seat(eq, 1);
        Player qianxun = M32CSupport.seat(eq, 4);
        M32CSupport.give(qianxun, 53010, "桃", Suit.HEART, 3);
        Card costQ = M32CSupport.give(dqQ, 53011, "闪", Suit.HEART, 2);
        Card shaQ = M32CSupport.give(atkQ, 53012, "杀", Suit.CLUB, 5);
        eq.getState().setCurrentPlayerIndex(1);
        eq.setController(dqQ.getSeatId(), (st, req) ->
                "liuli_target".equals(req.getContext().get("purpose"))
                        ? new RequestDecision(List.of(), List.of(qianxun.getSeatId()),
                                String.valueOf(qianxun.getSeatId()))
                        : RequestDecision.pass());
        // 谦逊目标不闪 -> 杀完整结算到谦逊身上（证明谦逊可被选为流离杀目标）
        M32CSupport.playShaDirect(eq, atkQ, dqQ, shaQ);
        assertEquals(8, dqQ.getHp(), "大乔流离后不受伤害");
        assertEquals(7, qianxun.getHp(), "谦逊不禁止杀，可作为流离目标并承受杀伤害");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(eq, costQ.getUid()));
    }

    // ② 通用锦囊改选后无懈链 + 流离杀完整响应链
    @Test
    void interaction02TrickRedirectWuxieChainAndLiuliShaFullChain() {
        // Part A：过河拆桥经 TARGET_MODIFY 改选到新目标后仍走完整无懈窗口，可被无懈抵消
        GameEngine et = trickRedirectGame(72003L, false);
        Player t1 = M32CSupport.seat(et, 1);
        Player t2 = M32CSupport.seat(et, 2);
        M32CSupport.give(M32CSupport.seat(et, 0), 53101, "过河拆桥", Suit.CLUB, 3);
        M32CSupport.give(t1, 53102, "桃", Suit.HEART, 5);
        Card victim2 = M32CSupport.give(t2, 53103, "杀", Suit.SPADE, 7);
        assertTrue(M32CSupport.seat(et, 1).getHand().size() == 1);
        Card gh = M32CSupport.seat(et, 0).getHand().get(0);
        et.getState().setCurrentPlayerIndex(0);
        et.playCard(gh.getUid(), List.of(t1.getSeatId()));
        assertEquals(1, t1.getHand().size(), "过河拆桥已改选给 t2，原目标 t1 手牌未被动");
        assertEquals(1, t2.getHand().size(), "有角色打出无懈抵消锦囊，改选目标 t2 手牌也未被拆");
        assertTrue(t2.getHand().contains(victim2));

        GameEngine et2 = trickRedirectGame(72004L, true);
        Player u1 = M32CSupport.seat(et2, 1);
        Player u2 = M32CSupport.seat(et2, 2);
        M32CSupport.give(M32CSupport.seat(et2, 0), 53105, "过河拆桥", Suit.CLUB, 3);
        M32CSupport.give(u1, 53106, "桃", Suit.HEART, 5);
        M32CSupport.give(u2, 53107, "杀", Suit.SPADE, 7);
        et2.playCard(M32CSupport.seat(et2, 0).getHand().get(0).getUid(), List.of(u1.getSeatId()));
        assertEquals(1, u1.getHand().size(), "无无懈时原目标 t1 仍不被拆");
        assertEquals(0, u2.getHand().size(), "无无懈抵消时改选后的新目标 t2 被拆 1 张牌（响应链完整）");

        // Part B：流离改选杀后走杀响应链——新目标不出闪则受 1 点伤害，全程不发无懈请求
        GameEngine es = M32CSupport.game(72005L, Phase.PLAY,
                List.of(List.of(61), List.of(), List.of(), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 8);
        Player dq = M32CSupport.seat(es, 0);
        Player atk = M32CSupport.seat(es, 1);
        Player victim = M32CSupport.seat(es, 4);
        M32CSupport.give(dq, 53110, "闪", Suit.DIAMOND, 2);
        Card sha = M32CSupport.give(atk, 53111, "杀", Suit.SPADE, 6);
        AtomicInteger nulliAsks = new AtomicInteger();
        for (Player p : es.getState().getSeats()) {
            es.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    nulliAsks.incrementAndGet();
                }
                if (req.getRequesterSeatId() == dq.getSeatId()
                        && "liuli_target".equals(req.getContext().get("purpose"))) {
                    return new RequestDecision(List.of(), List.of(victim.getSeatId()),
                            String.valueOf(victim.getSeatId()));
                }
                return RequestDecision.pass();
            });
        }
        M32CSupport.playShaDirect(es, atk, dq, sha);
        assertEquals(8, dq.getHp());
        assertEquals(7, victim.getHp(), "流离杀新目标不闪则掉血（走完整杀响应链）");
        assertEquals(0, nulliAsks.get(), "流离只转杀，全程不走无懈链");
    }

    // ③ 护驾魏 / 激将蜀同势力判定与非本势力拒绝（规则看势力，AI 策略看 isFriendly）
    @Test
    void interaction03LordSkillCountryRuleVersusAiFriendlyStrategy() {
        GameEngine e = M32CSupport.game(72006L, Phase.PLAY,
                List.of(List.of(43), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, new int[]{1, 1, 2, 4, 3}, 8);
        Player cc = M32CSupport.seat(e, 0);
        Player weiRebel = M32CSupport.seat(e, 1);
        Player shuLoyal = M32CSupport.seat(e, 2);
        M32CSupport.makeLord(e, cc);
        Card weiShan = M32CSupport.give(weiRebel, 53201, "闪", Suit.DIAMOND, 4);
        Card nonWeiShan = M32CSupport.give(shuLoyal, 53202, "闪", Suit.DIAMOND, 5);
        e.getState().setCurrentPlayerIndex(3);
        AtomicInteger nonWeiAsked = new AtomicInteger();
        for (Player p : List.of(weiRebel, shuLoyal)) {
            int sid = p.getSeatId();
            e.setController(sid, (st, req) -> {
                if (req.getType() == RequestType.SHAN && "hujia".equals(req.getContext().get("purpose"))) {
                    if (sid == shuLoyal.getSeatId()) {
                        nonWeiAsked.incrementAndGet();
                    }
                    return req.getCandidates().isEmpty() ? RequestDecision.pass()
                            : RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        Card sha = M32CSupport.give(M32CSupport.seat(e, 3), 53203, "杀", Suit.CLUB, 7);
        M32CSupport.playShaDirect(e, M32CSupport.seat(e, 3), cc, sha);
        assertEquals(8, cc.getHp(), "规则按势力判定：魏势力反贼盟友代出闪，曹操不掉血");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, weiShan.getUid()));
        assertEquals(0, nonWeiAsked.get(), "非魏势力（即便身份忠臣）不被护驾询问");
        assertEquals(1, shuLoyal.getHand().size());
        assertTrue(shuLoyal.getHand().contains(nonWeiShan), "非魏势力的闪未被护驾消耗");

        // 激将规则：蜀势力角色代出杀（非蜀不被询问）
        GameEngine ej = M32CSupport.game(72007L, Phase.PLAY,
                List.of(List.of(32), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, new int[]{2, 2, 1, 4, 3}, 8);
        Player lb = M32CSupport.seat(ej, 0);
        Player shuRebel = M32CSupport.seat(ej, 1);
        Player weiLoyal = M32CSupport.seat(ej, 2);
        M32CSupport.makeLord(ej, lb);
        Card shuSha = M32CSupport.give(shuRebel, 53210, "杀", Suit.CLUB, 9);
        Card nonShuSha = M32CSupport.give(weiLoyal, 53211, "杀", Suit.SPADE, 9);
        AtomicInteger nonShuAsked = new AtomicInteger();
        for (Player p : List.of(shuRebel, weiLoyal)) {
            int sid = p.getSeatId();
            ej.setController(sid, (st, req) -> {
                if (req.getType() == RequestType.SHA && "jijiang".equals(req.getContext().get("purpose"))) {
                    if (sid == weiLoyal.getSeatId()) {
                        nonShuAsked.incrementAndGet();
                    }
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        assertEquals(1, ej.performLordProxySha(lb, "nanman", 1));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(ej, shuSha.getUid()));
        assertEquals(0, nonShuAsked.get(), "非蜀势力不被激将询问");
        assertTrue(weiLoyal.getHand().contains(nonShuSha));

        // AI 策略层：魏势力 REBEL 身份盟友对曹操护驾按 isFriendly=false 拒绝应答 -> 曹操掉血
        GameEngine ea = M32CSupport.game(72008L, Phase.PLAY,
                List.of(List.of(43), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, new int[]{1, 1, 2, 4, 3}, 8);
        Player lordA = M32CSupport.seat(ea, 0);
        M32CSupport.makeLord(ea, lordA);
        M32CSupport.give(M32CSupport.seat(ea, 1), 53220, "闪", Suit.DIAMOND, 2);
        M32CSupport.setAi(ea);
        ea.getState().setCurrentPlayerIndex(3);
        Card sha2 = M32CSupport.give(M32CSupport.seat(ea, 3), 53221, "杀", Suit.SPADE, 7);
        M32CSupport.playShaDirect(ea, M32CSupport.seat(ea, 3), lordA, sha2);
        assertEquals(7, lordA.getHp(), "AI 策略对非友方护驾选择不应答，曹操受 1 点伤害");
    }

    // ④ 激将回合内主动杀（计刘备 shaUsed）
    @Test
    void interaction04JiJiangActiveUsesLordShaQuota() {
        int[] countries = {2, 2, 1, 4, 3};
        GameEngine e = M32CSupport.game(72009L, Phase.PLAY,
                List.of(List.of(32), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, countries, 4);
        Player lb = M32CSupport.seat(e, 0);
        Player shu = M32CSupport.seat(e, 1);
        Player target = M32CSupport.seat(e, 4);
        M32CSupport.makeLord(e, lb);
        Card allySha = M32CSupport.give(shu, 53301, "杀", Suit.CLUB, 7);
        M32CSupport.give(target, 53302, "闪", Suit.DIAMOND, 2);
        e.setController(shu.getSeatId(), (st, req) -> req.getType() == RequestType.SHA
                ? RequestDecision.ofCard(allySha.getUid()) : RequestDecision.pass());
        e.setController(target.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        e.playLordProxySha(List.of(target.getSeatId()));
        assertEquals(4, target.getHp(), "激将主动杀正常进入目标出闪响应链被闪抵消（目标 maxHp=4 未掉血）");
        assertEquals(1, lb.getTurnFlags().getShaUsed(), "主动激将消耗刘备本人出杀次数");
        Card ownSha = M32CSupport.give(lb, 53303, "杀", Suit.SPADE, 8);
        assertThrows(IllegalStateException.class, () -> e.playCard(ownSha.getUid(), List.of(target.getSeatId())),
                "激将计 shaUsed 后默认次数上限内不可再出普通手牌杀");
    }

    // ⑤ 鬼才多人按当前回合角色起顺序各改 1 次（跨环尾回绕）
    @Test
    void interaction05GuiCaiRingOrderWrapsFromLastSeat() {
        GameEngine e = M32CSupport.game(72010L, Phase.PLAY,
                List.of(List.of(48), List.of(48), List.of(), List.of(), List.of(48)),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        // 当前回合角色 = index 4（座位 5）：环序其后依次 index 0（座位 1）先、index 1（座位 2）次、index 4 本人最后
        e.getState().setCurrentPlayerIndex(4);
        Player s0 = M32CSupport.seat(e, 0);
        Player s1 = M32CSupport.seat(e, 1);
        Player s4 = M32CSupport.seat(e, 4);
        Card c0 = M32CSupport.give(s0, 53401, "杀", Suit.CLUB, 4);
        Card c1 = M32CSupport.give(s1, 53402, "闪", Suit.DIAMOND, 5);
        Card c4 = M32CSupport.give(s4, 53403, "桃", Suit.HEART, 8);
        List<Integer> order = new ArrayList<>();
        for (Player rp : List.of(s0, s1, s4)) {
            int sid = rp.getSeatId();
            int cardUid = sid == s0.getSeatId() ? c0.getUid() : (sid == s1.getSeatId() ? c1.getUid() : c4.getUid());
            e.setController(sid, (st, req) -> {
                if (req.getType() == RequestType.CONFIRM && "guicai".equals(req.getContext().get("purpose"))) {
                    order.add(sid);
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                if (req.getType() == RequestType.CHOOSE_CARDS
                        && "guicai_card".equals(req.getContext().get("purpose"))) {
                    return RequestDecision.ofCard(cardUid);
                }
                return RequestDecision.pass();
            });
        }
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(53409, "杀", Suit.SPADE, 2));
        JudgeResultBox box = runJudgeAndCapture(e, s4);
        assertEquals(List.of(s4.getSeatId(), s0.getSeatId(), s1.getSeatId()), order,
                "当前回合角色本人 offset 0 最先，随后按行动顺序回绕问 index 0、index 1，每人各 1 次");
        assertEquals(c1.getSuit(), box.lastFlipSuit, "最后改判者(座位 2 的 index 1)的牌成为最终生效牌");
        for (Card c : List.of(c0, c1, c4)) {
            assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, c.getUid()),
                    "所有参与改判的手牌原实例各入弃牌堆 1 次且不重复");
        }
    }

    // ⑥ 无双决斗双杀 + 杀双闪（含八卦抵 1 / 不足受伤）
    @Test
    void interaction06WuShuangDuelDoubleShaAndBaguaPartialShan() {
        // 杀双闪：八卦抵 1，剩 1 张手牌闪可补足则免伤；无手牌闪补足则受伤
        GameEngine e1 = oneLvBuBagua(72011L, true);
        Player lv1 = M32CSupport.seat(e1, 0);
        Player t1 = M32CSupport.seat(e1, 1);
        Card sha1 = M32CSupport.give(lv1, 53501, "杀", Suit.CLUB, 6);
        M32CSupport.give(t1, 53502, "闪", Suit.DIAMOND, 2);
        GeneralSkillTestSupport.putJudgeSequence(e1, Card.of(53509, "杀", Suit.HEART, 7));
        e1.playCard(sha1.getUid(), List.of(t1.getSeatId()));
        assertEquals(8, t1.getHp(), "八卦判红抵 1 + 手牌 1 闪补足第 2 闪 -> 抵消无双杀");

        GameEngine e2 = oneLvBuBagua(72012L, false);
        Player lv2 = M32CSupport.seat(e2, 0);
        Player t2 = M32CSupport.seat(e2, 1);
        Card sha2 = M32CSupport.give(lv2, 53510, "杀", Suit.CLUB, 7);
        GeneralSkillTestSupport.putJudgeSequence(e2, Card.of(53519, "杀", Suit.HEART, 8));
        e2.playCard(sha2.getUid(), List.of(t2.getSeatId()));
        assertEquals(7, t2.getHp(), "八卦抵 1 后仍缺第 2 闪 -> 受到 1 点伤害");

        // 决斗双杀：T 只有 1 张杀，面对每次需 2 杀的决斗响应失败，已打出的 1 张杀不退回
        GameEngine ed = M32CSupport.game(72013L, Phase.PLAY,
                List.of(List.of(66), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        Player lvD = M32CSupport.seat(ed, 0);
        Player tD = M32CSupport.seat(ed, 1);
        Card onlySha = M32CSupport.give(tD, 53520, "杀", Suit.SPADE, 3);
        ed.setController(tD.getSeatId(), (st, req) -> req.getType() == RequestType.SHA
                && !req.getCandidates().isEmpty()
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        Card duel = M32CSupport.give(lvD, 53521, "决斗", Suit.CLUB, 5);
        ed.playCard(duel.getUid(), List.of(tD.getSeatId()));
        assertEquals(7, tD.getHp(), "T 仅有 1 张杀未达每次 2 杀要求，决斗失败掉 1 血");
        assertEquals(0, tD.getHand().size(), "决斗中已打出的 1 张杀进入弃牌堆不收回手牌");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(ed, onlySha.getUid()));
        assertEquals(8, lvD.getHp());
    }

    // ⑦ 苦肉不触发奸雄/刚烈/反馈/遗计（附普通伤害正对照证明技能接线正常）
    @Test
    void interaction07KuRouHpLoseSeparatedFromDamageAfter() {
        GameEngine e = M32CSupport.simple(72014L, Phase.PLAY, List.of(62, 42, 47, 49, 52), 1);
        Player hg = M32CSupport.seat(e, 0);
        Player enemy = M32CSupport.seat(e, 1);
        AtomicInteger damageAfterCalls = new AtomicInteger();
        e.getSkillEngine().registerSkill(hg.getSeatId(),
                new AbstractSkill("probe_damage_after", "受伤后探针", 99002, Set.of(SkillTag.TRIGGERED),
                        20, TriggerTiming.DAMAGE_AFTER) {
                    @Override
                    public boolean canTrigger(SkillContext ctx) {
                        return ctx.getDamage() != null && ctx.getDamage().getVictim() == hg;
                    }

                    @Override
                    public void onTrigger(SkillContext ctx) {
                        damageAfterCalls.incrementAndGet();
                    }
                });
        M32CSupport.give(hg, 53601, "闪", Suit.DIAMOND, 2);
        e.triggerActiveSkill(hg.getSeatId(), "kuRou", List.of(), null);
        assertEquals(0, damageAfterCalls.get(), "苦肉不触发 DAMAGE_AFTER（奸雄/反馈/刚烈/遗计零触发）");
        assertEquals(3, hg.getHand().size(), "苦肉正常摸 2 张牌");
        // 正对照：普通伤害扣血应触发 DAMAGE_AFTER，同时苦肉一次苦肉未触发过
        hg.setHp(7);
        e.dealDamage(hg, enemy, 1, "normal", Card.of(53602, "杀", Suit.CLUB, 5));
        assertTrue(damageAfterCalls.get() >= 1, "普通伤害能触发 DAMAGE_AFTER 探针，证明苦肉确为非伤害失去体力");
    }

    // ⑧ 枭姬+连营同时触发合计摸 3
    @Test
    void interaction08XiaoJiAndLianYingSimultaneousTotalThreeDraws() {
        GameEngine e = M32CSupport.simple(72015L, Phase.PLAY, List.of(41, 59), 2);
        Player owner = M32CSupport.seat(e, 0);
        Card handLast = M32CSupport.give(owner, 53701, "闪", Suit.HEART, 3);
        Card weapon = M32CSupport.weapon(owner, 53702, "青釭剑", 25, 2, Suit.SPADE);
        long drawsBefore = M32CSupport.countEvent(e, EventType.CARD_DRAW);
        M32CSupport.onConfirmOnly(e, owner, "lianying", true);
        // confirmPurposes 限定全部确认：直接给自定义双确认控制器
        e.setController(owner.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM
                    && ("lianying".equals(req.getContext().get("purpose"))
                    || "xiaoji".equals(req.getContext().get("purpose")))
                    && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        int lost = e.loseCardsAtomically(owner, List.of(handLast, weapon), "simul_lian_xiao");
        assertEquals(2, lost);
        assertEquals(3, owner.getHand().size(), "失去最后 1 张手牌连营摸 1 + 失去装备枭姬摸 2 = 合计摸 3");
        assertTrue(M32CSupport.countEvent(e, EventType.CARD_DRAW) > drawsBefore);

        GameEngine ed = M32CSupport.simple(720150L, Phase.PLAY, List.of(41, 59), 2);
        Player ownerD = M32CSupport.seat(ed, 0);
        Card hD = M32CSupport.give(ownerD, 53710, "闪", Suit.HEART, 3);
        Card wD = M32CSupport.weapon(ownerD, 53711, "青釭剑", 25, 2, Suit.SPADE);
        ed.loseCardsAtomically(ownerD, List.of(hD, wD), "simul_decline");
        assertEquals(0, ownerD.getHand().size(), "两者 confirm 均拒绝时不摸牌");
    }

    // ⑨ 青囊/结姻回血上限与目标限制
    @Test
    void interaction09QingNangAndJieYinCapAndLimits() {
        GameEngine e = M32CSupport.game(72016L, Phase.PLAY,
                List.of(List.of(69), List.of(65), List.of(), List.of(), List.of()),
                new int[]{2, 1, 1, 1, 1}, null, 4);
        Player sx = M32CSupport.seat(e, 0);
        Player ht = M32CSupport.seat(e, 1);
        Player maleTarget = M32CSupport.seat(e, 2);
        maleTarget.setMaxHp(4);
        maleTarget.setHp(3);
        ht.setHp(4);
        // 华佗青囊给满血自己不可选 -> 给受伤男性目标回到 maxHp 4 不溢出
        assertFalse(e.triggerActiveSkill(ht.getSeatId(), "qingNang", List.of(ht.getSeatId()), null));
        Card htCost = M32CSupport.give(ht, 53801, "杀", Suit.CLUB, 4);
        e.getState().setCurrentPlayerIndex(1);
        assertTrue(e.triggerActiveSkill(ht.getSeatId(), "qingNang",
                List.of(maleTarget.getSeatId()), List.of(htCost.getUid())));
        assertEquals(4, maleTarget.getHp(), "青囊把 3/4 目标回到 4 上限");
        assertEquals(4, ht.getHp(), "华佗满血未被误加血");

        // 结姻：孙尚香(69) 自己满血 4/4，目标男性受伤 1/4 -> 回 1 到 2；另一目标女性不能选
        M32CSupport.give(sx, 53802, "闪", Suit.DIAMOND, 2);
        M32CSupport.give(sx, 53803, "杀", Suit.SPADE, 7);
        maleTarget.setHp(1);
        e.getState().setCurrentPlayerIndex(0);
        assertTrue(e.triggerActiveSkill(sx.getSeatId(), "jieYin",
                List.of(maleTarget.getSeatId()), List.of(53802, 53803)));
        assertEquals(2, maleTarget.getHp());
        assertEquals(4, sx.getHp(), "孙尚香满血自身不超上限");
        // 换陆逊位置测救援与青囊不混：非濒死青囊回复不触发孙权救援（华佗 country 不同也不满足）
        assertEquals(0, M32CSupport.countAttr(e, EventType.HP_CHANGE, "heal", "2"),
                "没有一次回复超过 1 的溢出回血（救援未误加）");
    }

    // ⑩ 克己跳过弃牌及回合内打出杀不可跳（含下回合清零恢复）
    @Test
    void interaction10KeJiSkipDiscardResetOnNewTurn() {
        GameEngine e = oneSkillKeJi(72017L);
        Player lv = M32CSupport.seat(e, 0);
        lv.setHp(2);
        M32CSupport.give(lv, 53901, "杀", Suit.CLUB, 5);
        M32CSupport.give(lv, 53902, "闪", Suit.DIAMOND, 3);
        M32CSupport.give(lv, 53903, "桃", Suit.HEART, 8);
        M32CSupport.onConfirmOnly(e, lv, "keji", false);
        // 出牌阶段用掉杀 -> shaUsedOrPlayed=true，剩 2 手牌不超体力 -> step 进 DISCARD 不跳过
        e.playCard(53901, List.of(M32CSupport.seat(e, 4).getSeatId()));
        assertEquals(Phase.DISCARD, e.step(), "出过杀本回合不可克己");
        // 新回合 turnFlags 清零 -> 恢复克己判定可用
        lv.getTurnFlags().onTurnStart();
        lv.setHp(1);
        assertEquals(2, lv.getHand().size());
        assertTrue(lv.getTurnFlags().isShaUsedOrPlayed() == false, "onTurnStart 清零打出杀标记");
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PLAY);
        assertEquals(Phase.END, e.step(), "下回合未出杀时克己恢复可跳过弃牌");
    }

    // ⑪ 谦逊禁顺手/乐（含国色乐）
    @Test
    void interaction11QianXunThreeTrickFormsAllBlocked() {
        GameEngine e = M32CSupport.game(72018L, Phase.PLAY,
                List.of(List.of(58), List.of(60), List.of(), List.of(), List.of()),
                new int[]{1, 2, 1, 1, 1}, null, 8);
        Player lx = M32CSupport.seat(e, 0);
        Player dq = M32CSupport.seat(e, 1);
        Card ss = M32CSupport.give(dq, 53910, "顺手牵羊", Suit.DIAMOND, 3);
        Card lb = M32CSupport.give(dq, 53911, "乐不思蜀", Suit.SPADE, 6);
        Card dia = M32CSupport.give(dq, 53912, "闪", Suit.DIAMOND, 9);
        e.getState().setCurrentPlayerIndex(1);
        assertTrue(e.isTargetProhibited(dq, lx, ss), "禁顺手牵羊");
        assertTrue(e.isTargetProhibited(dq, lx, lb), "禁乐不思蜀");
        assertFalse(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(dia.getUid()), List.of(lx.getSeatId())),
                "禁国色方块转乐");
        assertThrows(IllegalStateException.class, () -> e.playCard(ss.getUid(), List.of(lx.getSeatId())));
        assertThrows(IllegalStateException.class, () -> e.playCard(lb.getUid(), List.of(lx.getSeatId())));
        assertTrue(e.canPlayConvertedCard(Card.SPELL_LEBU, List.of(dia.getUid()),
                List.of(M32CSupport.seat(e, 3).getSeatId())), "同一张国色方块可对非谦逊角色正常用");
    }

    // ⑫ 耀武红杀/武圣红牌触发与黑杀不触发（补丈八双红与一红一黑边界）
    @Test
    void interaction12YaoWuRedConvertedAndBlackBoundaries() {
        GameEngine eRed = oneYaoWuWithAtk(72019L);
        Player hxR = M32CSupport.seat(eRed, 0);
        Player atkR = M32CSupport.seat(eRed, 1);
        M32CSupport.weapon(atkR, 54001, "丈八蛇矛", 27, 3, Suit.CLUB);
        M32CSupport.give(atkR, 54002, "杀", Suit.HEART, 2);
        M32CSupport.give(atkR, 54003, "闪", Suit.DIAMOND, 4);
        AtomicInteger redAsks = new AtomicInteger();
        atkR.getSeatId();
        eRed.setController(atkR.getSeatId(), (st, req) -> {
            if ("yaoWu_choice".equals(req.getContext().get("purpose"))) {
                redAsks.incrementAndGet();
                return new RequestDecision(List.of(), List.of(), "draw");
            }
            return RequestDecision.pass();
        });
        eRed.playVirtualSha(List.of(54002, 54003), List.of(hxR.getSeatId()));
        assertEquals(1, redAsks.get(), "丈八两张红牌（红桃+方块）视为红色杀触发耀武");
        assertEquals(7, hxR.getHp());

        GameEngine eMix = oneYaoWuWithAtk(72020L);
        Player hxM = M32CSupport.seat(eMix, 0);
        Player atkM = M32CSupport.seat(eMix, 1);
        M32CSupport.weapon(atkM, 54010, "丈八蛇矛", 27, 3, Suit.CLUB);
        M32CSupport.give(atkM, 54011, "杀", Suit.HEART, 2);
        M32CSupport.give(atkM, 54012, "闪", Suit.CLUB, 4);
        AtomicInteger mixAsks = new AtomicInteger();
        eMix.setController(atkM.getSeatId(), (st, req) -> {
            if ("yaoWu_choice".equals(req.getContext().get("purpose"))) {
                mixAsks.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        eMix.playVirtualSha(List.of(54011, 54012), List.of(hxM.getSeatId()));
        assertEquals(7, hxM.getHp(), "丈八一红一黑无花色杀仍造成伤害");
        assertEquals(0, mixAsks.get(), "一红一黑非红色杀不触发耀武（与武圣单红牌转杀区分）");
    }

    // 补充⑬ 吕布无双对曹操主公：护驾两名魏盟友各代出 1 闪凑齐 2 闪
    @Test
    void interaction13HujiaCollectsTwoShansAgainstWuShuang() {
        int[] countries = {1, 1, 4, 4, 1};
        GameEngine e = M32CSupport.game(72021L, Phase.PLAY,
                List.of(List.of(43), List.of(), List.of(66), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, countries, 8);
        Player cc = M32CSupport.seat(e, 0);
        Player wei1 = M32CSupport.seat(e, 1);
        Player wei2 = M32CSupport.seat(e, 4);
        Player lv = M32CSupport.seat(e, 2);
        M32CSupport.makeLord(e, cc);
        Card sh1 = M32CSupport.give(wei1, 54101, "闪", Suit.DIAMOND, 2);
        Card sh2 = M32CSupport.give(wei2, 54102, "闪", Suit.HEART, 3);
        Card lvSha = M32CSupport.give(lv, 54103, "杀", Suit.CLUB, 7);
        e.getState().setCurrentPlayerIndex(1); // 让吕布的杀位置用 seat 4 更直接，下面直接构造卡帧由吕布发起
        for (Player p : List.of(wei1, wei2)) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.SHAN && "hujia".equals(req.getContext().get("purpose"))) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        // 吕布需相邻能杀到曹操：把吕布放到曹操相邻位置太绕，直接用护驾多闪收集接口对无双验证响应数
        int need = e.getSkillEngine().queryResponseCount(cc, lv, lvSha, "sha_shan", 1);
        assertEquals(2, need, "吕布杀曹操需 2 闪");
        int proxied = e.performLordProxyCard(cc, Card.SPELL_SHAN, "sha", need, "hujia");
        assertEquals(2, proxied, "两名魏盟友各代出 1 张闪凑够无双所需 2 闪");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, sh1.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, sh2.getUid()));
    }

    // 补充⑭ 急救救濒死孙权只回 1（华佗非吴势力），吴盟友真桃触发救援回 2
    @Test
    void interaction14JiJiuPeachUsesRescuerCountryForJiuYuan() {
        GameEngine e = M32CSupport.game(72022L, Phase.PLAY,
                List.of(List.of(54), List.of(64), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, new int[]{3, 4, 3, 2, 1}, 4);
        Player sun = M32CSupport.seat(e, 0);
        Player hua = M32CSupport.seat(e, 1);
        Player wu = M32CSupport.seat(e, 2);
        M32CSupport.makeLord(e, sun);
        e.getState().setCurrentPlayerIndex(3);
        // 华佗回合外用红色闪急救
        sun.setHp(0);
        Card redCard = M32CSupport.give(hua, 54201, "闪", Suit.HEART, 4);
        e.setController(hua.getSeatId(), (st, req) -> req.getType() == RequestType.PEACH
                ? RequestDecision.ofCard(redCard.getUid()) : RequestDecision.pass());
        e.getResolutionStack().push(new com.sgsreplica.core.sgs.resolution.DyingFrame(sun.getSeatId()));
        e.drainResolutionStack();
        assertEquals(1, sun.getHp(), "华佗(群 country=4)急救的桃只回 1，不享孙权救援+1");

        // 换吴势力盟友给真桃：急救已消耗华佗红牌，本次救回至 3
        sun.setHp(0);
        Card wuTao = M32CSupport.give(wu, 54202, "桃", Suit.HEART, 6);
        e.setController(wu.getSeatId(), (st, req) -> req.getType() == RequestType.PEACH
                ? RequestDecision.ofCard(wuTao.getUid()) : RequestDecision.pass());
        e.getResolutionStack().push(new com.sgsreplica.core.sgs.resolution.DyingFrame(sun.getSeatId()));
        e.drainResolutionStack();
        assertEquals(2, sun.getHp(), "吴势力盟友真桃救濒死孙权触发救援回复 2");
    }

    private static GameEngine trickRedirectGame(long seed, boolean withWuxie) {
        GameEngine e = M32CSupport.game(seed, Phase.PLAY,
                List.of(List.of(), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        int targetB = M32CSupport.seat(e, 2).getSeatId();
        e.getSkillEngine().registerSkill(1, new AbstractSkill("tm_trick_probe", "锦囊改选", 9610,
                Set.of(SkillTag.TRIGGERED), 20, TriggerTiming.TARGET_MODIFY) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return "target_redirect".equals(ctx.getPurpose()) && ctx.getCard() != null
                        && ctx.getCard().getSpellId() == Card.SPELL_GUOHE
                        && ctx.getTarget() != null && ctx.getTarget().getSeatId() != targetB;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                ctx.setNumeric("retargetSeatId", targetB);
            }
        });
        if (withWuxie) {
            // 场上有 1 名角色手里捏无懈但不打出 -> 构造“未抵消”对照
            M32CSupport.give(M32CSupport.seat(e, 4), 53990, "无懈可击", Suit.CLUB, 13);
        } else {
            // 交给 t2 改选后由第三方打出 1 张无懈抵消锦囊
            Card wx = M32CSupport.give(M32CSupport.seat(e, 3), 53991, "无懈可击", Suit.CLUB, 12);
            e.setController(M32CSupport.seat(e, 3).getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    return RequestDecision.ofCard(wx.getUid());
                }
                return RequestDecision.pass();
            });
        }
        return e;
    }

    private static GameEngine oneLvBuBagua(long seed, boolean withHandShan) {
        GameEngine e = M32CSupport.game(seed, Phase.PLAY,
                List.of(List.of(66), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        Player lv = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        M32CSupport.armor(e, t, 53590, "八卦阵", 16, Suit.SPADE);
        if (!withHandShan) {
            t.getHand().clear();
        }
        e.setController(t.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM && "bagua".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.SHAN) {
                return req.getCandidates().isEmpty() ? RequestDecision.pass()
                        : RequestDecision.ofCards(req.getCandidates().stream().limit(2).map(Card::getUid).toList(),
                                List.of());
            }
            return RequestDecision.pass();
        });
        return e;
    }

    private static GameEngine oneSkillKeJi(long seed) {
        return M32CSupport.simple(seed, Phase.PLAY, List.of(63), 1);
    }

    private static GameEngine oneYaoWuWithAtk(long seed) {
        GameEngine e = M32CSupport.game(seed, Phase.PLAY,
                List.of(List.of(495), List.of(), List.of(), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
        e.getState().setCurrentPlayerIndex(1);
        return e;
    }

    private static final class JudgeResultBox {
        Suit lastFlipSuit;
    }

    private static JudgeResultBox runJudgeAndCapture(GameEngine e, Player judgeOwner) {
        JudgeResultBox box = new JudgeResultBox();
        e.runSkillJudge(judgeOwner, null, "guicai_ring", (flip, o) -> {
            box.lastFlipSuit = flip != null ? flip.getEffectiveSuit() : null;
            return true;
        });
        return box;
    }
}
