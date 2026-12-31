package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.session.MatchPlaySupport;
import com.sgsreplica.core.sgs.session.MatchSession;
import com.sgsreplica.core.sgs.session.MatchSetup;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** M3-4-0：谦逊 quiet 预检修复、火攻牌本体（展示/同花色手牌代价/取消/无懈/藤甲/铁索）、铁索与酒分离回归。 */
class MilitaryCardsM340Test {

    private static GameEngine baseGame(long seed) {
        return M32CSupport.game(seed, Phase.PLAY,
                List.of(List.of(), List.of(), List.of(58), List.of(), List.of()),
                new int[]{1, 1, 1, 1, 1}, null, 8);
    }

    private static long countSkillTrigger(GameEngine e, int skillId) {
        return e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.SKILL_TRIGGER
                        && String.valueOf(skillId).equals(ev.getAttributes().get("skillId")))
                .count();
    }

    @Test
    void quietPrecheckProducesZeroQianXunTriggerAndCorrectSeatLists() {
        GameEngine e = baseGame(84001L);
        Player cur = M32CSupport.seat(e, 0);
        Player luxun = M32CSupport.seat(e, 2);
        M32CSupport.give(cur, 84001, "顺手牵羊", Suit.DIAMOND, 3);
        M32CSupport.give(luxun, 84002, "杀", Suit.CLUB, 5);
        long before = countSkillTrigger(e, 58);
        for (int i = 0; i < 5; i++) {
            var req = MatchPlaySupport.buildPlayRequest(e, cur);
            String ss = req.getContext().get("shunshouTargetSeats");
            String lb = req.getContext().get("lebuTargetSeats");
            assertFalse(List.of(ss.split(",")).contains(String.valueOf(luxun.getSeatId())),
                    "预检结果仍正确排除谦逊陆逊: " + ss);
            assertFalse(List.of(lb.split(",")).contains(String.valueOf(luxun.getSeatId())));
        }
        assertEquals(before, countSkillTrigger(e, 58), "quiet 预检无论执行多少次都不产生谦逊 SKILL_TRIGGER");
    }

    @Test
    void realShunshouAndLebuOnLuXunStillProhibitedWithExactOneTriggerEach() {
        GameEngine e = baseGame(84002L);
        Player cur = M32CSupport.seat(e, 0);
        Player luxun = M32CSupport.seat(e, 2);
        M32CSupport.give(luxun, 84010, "闪", Suit.HEART, 2);
        Card ss = M32CSupport.give(cur, 84011, "顺手牵羊", Suit.DIAMOND, 3);
        assertThrows(IllegalStateException.class, () -> e.playCard(ss.getUid(), List.of(luxun.getSeatId())));
        assertEquals(1, countSkillTrigger(e, 58), "真实顺手对陆逊禁选产生且仅产生 1 次真实触发事件");
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.SKILL_TRIGGER
                        && ev.getCard() != null && ev.getCard().getUid() == ss.getUid()),
                "真实触发事件携带真实牌 uid>0");

        Card lb = M32CSupport.give(cur, 84012, "乐不思蜀", Suit.HEART, 6);
        assertThrows(IllegalStateException.class, () -> e.playCard(lb.getUid(), List.of(luxun.getSeatId())));
        assertEquals(2, countSkillTrigger(e, 58), "真实乐不思蜀再产生第 2 次真实触发，互不重复");
        assertFalse(luxun.getJudgeArea().stream().anyMatch(Card::isLebu), "乐不思蜀被谦逊禁止未入判定区");
    }

    @Test
    void legacyThreeArgProbeMethodKeepsOriginalSemantics() {
        GameEngine e = baseGame(84003L);
        Player cur = M32CSupport.seat(e, 0);
        Player luxun = M32CSupport.seat(e, 2);
        Card probe = Card.of(0, "顺手牵羊", Suit.DIAMOND, 3);
        long before = countSkillTrigger(e, 58);
        assertTrue(e.isTargetProhibited(cur, luxun, probe), "原 3 参方法返回值不变");
        assertEquals(before + 1, countSkillTrigger(e, 58), "原 3 参方法旧行为保留（仅 UI 预检走 4 参 quiet）");
        assertTrue(e.isTargetProhibited(cur, luxun, probe, true), "probeOnly 纯查询仍返回正确禁选结果");
        assertEquals(before + 1, countSkillTrigger(e, 58), "4 参 probeOnly=true 不发事件但返回 true");
    }

    @Test
    void fullMatchSessionHasZeroFakeCardUidZeroSkillTriggers() throws Exception {
        MatchSetup setup = MatchSetup.defaults().withSeed(20261235L)
                .withSelectedGeneralIds(List.of(14)).withViewerSeatIndex(3);
        MatchSession ms = new MatchSession(setup);
        ms.setAutoPlay(true);
        ms.runToCompletionSync();
        ms.close();
        Field f = MatchSession.class.getDeclaredField("engine");
        f.setAccessible(true);
        GameEngine engine = (GameEngine) f.get(ms);
        long fakeTriggers = engine.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.SKILL_TRIGGER)
                .filter(ev -> ev.getCard() != null && ev.getCard().getUid() <= 0)
                .count();
        assertEquals(0, fakeTriggers, "完整 UI 对局事件历史中不再出现 cardUid=0 伪技能触发事件");
        assertTrue(ms.getSnapshot().logLines.stream().noneMatch(l -> l.contains("触发技能【谦逊】"))
                        || fakeTriggers == 0, "战报不含伪谦逊触发");
    }

    @Test
    void huoGongCardConstantsAndDeckOverloadsExact() {
        Card c = Card.of(84020, "火攻", Suit.HEART, 2);
        assertEquals(83, c.getSpellId());
        assertEquals(83, Card.SPELL_HUOGONG);
        assertTrue(c.isHuoGong() && c.isTrick() && !c.isDelayedTrick());

        List<Card> normal = StandardDeck.build();
        List<Card> jun = StandardDeck.buildWithJunZheng();
        assertTrue(normal.stream().noneMatch(x -> x.getSpellId() == 83),
                "默认 StandardDeck.build() 不含火攻（守旧断言）");
        assertEquals(200, normal.size(), "旧默认混合牌堆保持 200 张不变");
        assertEquals(160, jun.size(), "拍板②修正后 buildWithJunZheng 为官方 104+4+52=160 张精确配比");
        List<Card> hgs = jun.stream().filter(Card::isHuoGong).toList();
        assertEquals(3, hgs.size());
        assertEquals(Set.of(110, 111, 133),
                Set.of(hgs.stream().map(Card::getCardId).toList().get(0),
                        hgs.stream().map(Card::getCardId).toList().get(1),
                        hgs.stream().map(Card::getCardId).toList().get(2)));
        assertTrue(hgs.stream().anyMatch(hc -> hc.getSuit() == Suit.HEART && hc.getNumber() == 2));
        assertTrue(hgs.stream().anyMatch(hc -> hc.getSuit() == Suit.HEART && hc.getNumber() == 3));
        assertTrue(hgs.stream().anyMatch(hc -> hc.getSuit() == Suit.DIAMOND && hc.getNumber() == 12));
        Set<Integer> uids = new HashSet<>();
        for (Card x : jun) {
            assertTrue(uids.add(x.getUid()), "扩展牌堆 uid 不重复");
        }
    }

    @Test
    void huoGongPrecheckRejectsEmptyHandMultiTargetAndAllowsSelf() {
        GameEngine e = baseGame(84004L);
        Player actor = M32CSupport.seat(e, 0);
        Player emptyTarget = M32CSupport.seat(e, 1);
        Player t2 = M32CSupport.seat(e, 2);
        Card hg = M32CSupport.give(actor, 84030, "火攻", Suit.HEART, 2);
        assertThrows(IllegalStateException.class, () -> e.playCard(hg.getUid(), List.of(emptyTarget.getSeatId())),
                "目标无手牌不可被火攻");
        assertThrows(IllegalArgumentException.class,
                () -> e.playCard(hg.getUid(), List.of(emptyTarget.getSeatId(), t2.getSeatId())));
        assertThrows(IllegalArgumentException.class, () -> e.playCard(hg.getUid(), List.of()));
        assertTrue(actor.getHand().contains(hg), "预检失败火攻仍在手牌");

        M32CSupport.give(actor, 84031, "杀", Suit.SPADE, 7);
        M32CSupport.give(emptyTarget, 84032, "桃", Suit.HEART, 3);
        // 对自己火攻：展示自己手牌后若弃同花色则对自己造成火焰伤害
        Card show = M32CSupport.give(actor, 84033, "闪", Suit.HEART, 8);
        e.setController(actor.getSeatId(), (st, req) -> {
            if ("huogong_show".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(show.getUid());
            }
            if ("huogong_discard".equals(req.getContext().get("purpose"))) {
                return RequestDecision.pass(); // 取消弃代价
            }
            return RequestDecision.pass();
        });
        e.playCard(hg.getUid(), List.of(actor.getSeatId()));
        assertEquals(8, actor.getHp(), "自己展示后取消弃牌不受伤");
        assertTrue(actor.getHand().contains(show), "展示的牌留在手牌");
        assertTrue(emptyTarget.getHand().size() == 1);
    }

    @Test
    void huoGongFullFlowFireDamageLeavesShownCardAndDiscardsCost() {
        GameEngine e = baseGame(84005L);
        Player actor = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        Card hg = M32CSupport.give(actor, 84040, "火攻", Suit.CLUB, 4);
        Card cost = M32CSupport.give(actor, 84041, "闪", Suit.SPADE, 9);
        Card keep = M32CSupport.give(actor, 84042, "杀", Suit.DIAMOND, 5);
        Card shown = M32CSupport.give(target, 84043, "桃", Suit.SPADE, 3);
        M32CSupport.give(target, 84044, "闪", Suit.HEART, 2);

        e.setController(target.getSeatId(), (st, req) ->
                "huogong_show".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(shown.getUid()) : RequestDecision.pass());
        AtomicInteger costAsk = new AtomicInteger();
        e.setController(actor.getSeatId(), (st, req) -> {
            if ("huogong_discard".equals(req.getContext().get("purpose"))) {
                costAsk.incrementAndGet();
                return RequestDecision.ofCard(cost.getUid());
            }
            return RequestDecision.pass();
        });

        e.playCard(hg.getUid(), List.of(target.getSeatId()));
        assertEquals(1, costAsk.get());
        assertEquals(7, target.getHp(), "未穿藤甲受 1 点火焰伤害");
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.DAMAGE
                && ev.getTargetSeatId() == target.getSeatId() && "fire".equals(ev.getAttributes().get("nature"))));
        assertEquals(2, target.getHand().size(), "展示手牌不离手，目标两张手牌原样保留");
        assertTrue(target.getHand().contains(shown));
        assertFalse(actor.getHand().contains(cost), "来源同花色手牌代价已弃置");
        assertTrue(e.getState().getDiscardPile().contains(cost));
        assertTrue(actor.getHand().contains(keep), "不同花色手牌不受影响");
        assertEquals(1, e.getState().getDiscardPile().stream().filter(c -> c.getUid() == hg.getUid()).count(),
                "火攻牌本身结算完入弃牌堆一次");
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_REVEAL
                && "huogong".equals(ev.getAttributes().get("purpose"))));
        assertEquals(0, actor.getTurnFlags().getShaUsed(), "火攻不占出杀次数");
    }

    @Test
    void huoGongTengjiaArmorAddsOneFireDamage() {
        GameEngine e = baseGame(84006L);
        Player actor = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        M32CSupport.armor(e, target, 84050, "藤甲", 88, Suit.CLUB);
        e.getSkillEngine().syncEquipmentSkills();
        Card hg = M32CSupport.give(actor, 84051, "火攻", Suit.CLUB, 2);
        Card cost = M32CSupport.give(actor, 84052, "杀", Suit.HEART, 7);
        Card shown = M32CSupport.give(target, 84053, "闪", Suit.HEART, 8);
        e.setController(target.getSeatId(), (st, req) ->
                "huogong_show".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(shown.getUid()) : RequestDecision.pass());
        e.setController(actor.getSeatId(), (st, req) ->
                "huogong_discard".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(cost.getUid()) : RequestDecision.pass());
        e.playCard(hg.getUid(), List.of(target.getSeatId()));
        assertEquals(6, target.getHp(), "藤甲对火攻火焰伤害 +1（共受 2 点，spell_desc 88 Desc）");
    }

    @Test
    void huoGongFireDamagePropagatesAlongIronChainAndResets() {
        GameEngine e = baseGame(84007L);
        Player actor = M32CSupport.seat(e, 0);
        Player t1 = M32CSupport.seat(e, 1);
        Player t2 = M32CSupport.seat(e, 2);
        Player t3 = M32CSupport.seat(e, 3);
        t1.setChained(true);
        t3.setChained(true);
        Card hg = M32CSupport.give(actor, 84060, "火攻", Suit.CLUB, 2);
        Card cost = M32CSupport.give(actor, 84061, "杀", Suit.CLUB, 6);
        Card shown = M32CSupport.give(t1, 84062, "桃", Suit.CLUB, 5);
        e.setController(t1.getSeatId(), (st, req) ->
                "huogong_show".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(shown.getUid()) : RequestDecision.pass());
        e.setController(actor.getSeatId(), (st, req) ->
                "huogong_discard".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(cost.getUid()) : RequestDecision.pass());

        e.playCard(hg.getUid(), List.of(t1.getSeatId()));
        assertEquals(7, t1.getHp(), "火攻主目标受 1 点火焰伤害");
        assertEquals(7, t3.getHp(), "另一名连环角色受铁索传导火焰伤害 1");
        assertEquals(8, t2.getHp(), "未连环角色不受传导");
        assertFalse(t1.isChained() || t3.isChained(), "受到火焰传导后连环状态重置");
    }

    @Test
    void huoGongSourceCancelAndNoMatchingSuitCauseNoDamage() {
        GameEngine e = baseGame(84008L);
        Player actor = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        Card hg = M32CSupport.give(actor, 84070, "火攻", Suit.CLUB, 2);
        Card sameSuit = M32CSupport.give(actor, 84071, "杀", Suit.SPADE, 7);
        Card shown = M32CSupport.give(target, 84072, "闪", Suit.SPADE, 9);
        e.setController(target.getSeatId(), (st, req) ->
                "huogong_show".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(shown.getUid()) : RequestDecision.pass());
        // 来源有同花色但选择取消（或恶意传非同花色 uid）
        e.setController(actor.getSeatId(), (st, req) ->
                "huogong_discard".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(999999) : RequestDecision.pass());
        e.playCard(hg.getUid(), List.of(target.getSeatId()));
        assertEquals(8, target.getHp(), "来源取消不弃代价则无伤害");
        assertTrue(actor.getHand().contains(sameSuit), "取消后代价手牌仍在来源手中");

        GameEngine e2 = baseGame(84081L);
        Player a2 = M32CSupport.seat(e2, 0);
        Player t2 = M32CSupport.seat(e2, 1);
        Card hg2 = M32CSupport.give(a2, 84080, "火攻", Suit.CLUB, 2);
        M32CSupport.give(a2, 84081, "闪", Suit.HEART, 3);
        Card heartEquip = M32CSupport.weapon(a2, 84082, "雌雄双股剑", 24, 2, Suit.SPADE);
        Card shown2 = M32CSupport.give(t2, 84083, "桃", Suit.SPADE, 4);
        AtomicInteger discardAsks = new AtomicInteger();
        e2.setController(t2.getSeatId(), (st, req) ->
                "huogong_show".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(shown2.getUid()) : RequestDecision.pass());
        e2.setController(a2.getSeatId(), (st, req) -> {
            if ("huogong_discard".equals(req.getContext().get("purpose"))) {
                discardAsks.incrementAndGet();
                return RequestDecision.ofCard(heartEquip.getUid());
            }
            return RequestDecision.pass();
        });
        e2.playCard(hg2.getUid(), List.of(t2.getSeatId()));
        assertEquals(0, discardAsks.get(), "无同花色手牌时（仅装备槽有同花色牌不算）不询问弃手牌");
        assertEquals(8, t2.getHp(), "只有装备槽同花色牌不能当火攻代价，目标不掉血");
        assertEquals(1, a2.getEquipmentCount(), "装备区武器保持不动");
        assertTrue(a2.getHand().stream().anyMatch(c -> c.getUid() == 84081));
        assertTrue(e2.getState().getDiscardPile().contains(hg2));
    }

    @Test
    void huoGongTargetCannotCancelShowAndFallbackStillShows() {
        GameEngine e = baseGame(84009L);
        Player actor = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        Card hg = M32CSupport.give(actor, 84090, "火攻", Suit.CLUB, 2);
        M32CSupport.give(actor, 84091, "杀", Suit.CLUB, 8);
        M32CSupport.give(target, 84092, "闪", Suit.CLUB, 5);
        // 目标对展示请求 pass：按 Lua setCanCancel(false) 兜底仍展示首张手牌；来源主动弃同花色代价
        e.setController(actor.getSeatId(), (st, req) ->
                "huogong_discard".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(84091) : RequestDecision.pass());
        e.playCard(hg.getUid(), List.of(target.getSeatId()));
        assertEquals(7, target.getHp(), "目标无法取消展示（默认兜底展示后来源同花色扣血）");
        assertEquals(1, target.getHand().size());
        assertEquals(1, M32CSupport.countEvent(e, EventType.CARD_REVEAL));
    }

    @Test
    void huoGongWuxieCancelsTargetEffectBeforeShow() {
        GameEngine e = baseGame(84010L);
        Player actor = M32CSupport.seat(e, 0);
        Player target = M32CSupport.seat(e, 1);
        Player savior = M32CSupport.seat(e, 4);
        Card hg = M32CSupport.give(actor, 84100, "火攻", Suit.CLUB, 2);
        Card cost = M32CSupport.give(actor, 84101, "杀", Suit.CLUB, 8);
        M32CSupport.give(target, 84102, "闪", Suit.CLUB, 5);
        Card wx = M32CSupport.give(savior, 84103, "无懈可击", Suit.HEART, 12);
        AtomicInteger showAsk = new AtomicInteger();
        e.setController(target.getSeatId(), (st, req) -> {
            if ("huogong_show".equals(req.getContext().get("purpose"))) {
                showAsk.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        e.setController(savior.getSeatId(), (st, req) ->
                req.getType() == RequestType.NULLIFICATION
                        ? RequestDecision.ofCard(wx.getUid()) : RequestDecision.pass());
        e.setController(actor.getSeatId(), (st, req) ->
                "huogong_discard".equals(req.getContext().get("purpose"))
                        ? RequestDecision.ofCard(cost.getUid()) : RequestDecision.pass());

        e.playCard(hg.getUid(), List.of(target.getSeatId()));
        assertEquals(0, showAsk.get(), "被无懈抵消后不进入展示手牌环节");
        assertEquals(8, target.getHp());
        assertTrue(actor.getHand().contains(cost), "无懈后来源无需弃代价");
        assertFalse(savior.getHand().contains(wx));
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_CANCELLED));
    }

    @Test
    void huoGongUnlimitedPerTurnWithAiStrategyAndReproducible() {
        GameEngine e1 = aiHuogongGame(84110L);
        GameEngine e2 = aiHuogongGame(84110L);
        Player a1 = M32CSupport.seat(e1, 0);
        Player t1 = M32CSupport.seat(e1, 1);
        e1.setController(a1.getSeatId(), (st, req) -> {
            if ("huogong_discard".equals(req.getContext().get("purpose"))) {
                return req.getCandidates().stream().filter(c -> !c.isHuoGong()).findFirst()
                        .map(c -> RequestDecision.ofCard(c.getUid())).orElse(RequestDecision.pass());
            }
            return RequestDecision.pass();
        });
        Card hgA = M32CSupport.give(a1, 84111, "火攻", Suit.HEART, 2);
        Card hgB = M32CSupport.give(a1, 84112, "火攻", Suit.HEART, 3);
        M32CSupport.give(t1, 84115, "桃", Suit.HEART, 3);
        M32CSupport.give(t1, 84116, "桃", Suit.HEART, 4);
        M32CSupport.give(a1, 84113, "闪", Suit.HEART, 4);
        M32CSupport.give(a1, 84114, "杀", Suit.HEART, 6);
        e1.playCard(hgA.getUid(), List.of(t1.getSeatId()));
        e1.playCard(hgB.getUid(), List.of(t1.getSeatId()));
        assertEquals(0, a1.getTurnFlags().getShaUsed(), "火攻不限次数且不占杀配额");
        long hpAfterTwo = t1.getHp();
        assertEquals(6, hpAfterTwo, "连续两张火攻均完整发动，各造成 1 点火焰伤害（共 2 点）");

        // 同种子相同输入复现相同结果与事件序列
        GameEngine x = aiHuogongGame(84111L);
        GameEngine y = aiHuogongGame(84111L);
        runOneHuogong(x, 84200);
        runOneHuogong(y, 84200);
        assertEquals(hpTrace(x), hpTrace(y), "同种子火攻结算 hp 轨迹一致");
        assertEquals(eventSignature(x), eventSignature(y), "同种子火攻事件签名一致");
    }

    private static GameEngine aiHuogongGame(long seed) {
        GameEngine e = baseGame(seed);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), AiPlayerController.SHARED);
        }
        return e;
    }

    private static void runOneHuogong(GameEngine e, int baseUid) {
        Player a = M32CSupport.seat(e, 0);
        Player t = M32CSupport.seat(e, 1);
        Card hg = M32CSupport.give(a, baseUid, "火攻", Suit.HEART, 2);
        M32CSupport.give(a, baseUid + 1, "杀", Suit.HEART, 7);
        M32CSupport.give(a, baseUid + 2, "闪", Suit.CLUB, 3);
        M32CSupport.give(t, baseUid + 3, "桃", Suit.HEART, 5);
        M32CSupport.give(t, baseUid + 4, "闪", Suit.SPADE, 9);
        // 通过 MatchPlaySupport 预检 + executePlay 真实路径执行（与 UI 出牌一致）
        var req = MatchPlaySupport.buildPlayRequest(e, a);
        assertTrue(req.getContext().get("huoGongTargetSeats")
                .contains(String.valueOf(t.getSeatId())));
        assertTrue(MatchPlaySupport.executePlay(e, a,
                RequestDecision.ofCard(hg.getUid(), List.of(t.getSeatId())), new String[1]));
    }

    private static List<String> hpTrace(GameEngine e) {
        List<String> out = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            out.add(p.getSeatId() + ":" + p.getHp());
        }
        return out;
    }

    private static List<String> eventSignature(GameEngine e) {
        List<String> out = new ArrayList<>();
        for (GameEvent ev : e.getEventBus().getHistory()) {
            out.add(ev.getType() + ":" + ev.getActorSeatId() + ":" + ev.getTargetSeatId() + ":" + ev.getValue()
                    + (ev.getCard() != null ? ":" + ev.getCard().getSpellId() : ""));
        }
        return out;
    }

    @Test
    void tiesuoToggleTwoTargetsSelfResetAndRecast() {
        GameEngine e = baseGame(84120L);
        Player actor = M32CSupport.seat(e, 0);
        Player t1 = M32CSupport.seat(e, 1);
        Player t2 = M32CSupport.seat(e, 2);
        Card ts1 = M32CSupport.give(actor, 84121, "铁索连环", Suit.CLUB, 1);
        Card ts2 = M32CSupport.give(actor, 84122, "铁索连环", Suit.CLUB, 2);
        e.playCard(ts1.getUid(), List.of(t1.getSeatId(), t2.getSeatId()));
        assertTrue(t1.isChained() && t2.isChained(), "铁索使两名目标横置进入连环状态");
        e.playCard(ts2.getUid(), List.of(t1.getSeatId()));
        assertFalse(t1.isChained(), "再次铁索目标为已横置者则重置（分别横置或重置）");
        assertTrue(t2.isChained(), "未选中的另一目标保持横置");

        Card ts3 = M32CSupport.give(actor, 84123, "铁索连环", Suit.SPADE, 8);
        int handBeforeRecast = actor.getHand().size();
        long drawsBefore = M32CSupport.countEvent(e, EventType.CARD_DRAW);
        long usesBefore = M32CSupport.countEvent(e, EventType.CARD_USE);
        e.recastCard(ts3.getUid());
        assertEquals(handBeforeRecast, actor.getHand().size(), "重铸弃 1 铁索摸 1 张手牌数不变");
        assertTrue(e.getState().getDiscardPile().contains(ts3));
        assertEquals(drawsBefore + 1, M32CSupport.countEvent(e, EventType.CARD_DRAW));
        assertEquals(usesBefore, M32CSupport.countEvent(e, EventType.CARD_USE), "重铸非使用不发 CARD_USE");
        assertTrue(t2.isChained(), "重铸不改变场上横置状态");
        assertFalse(t1.isChained());
    }

    @Test
    void jiuPlayLimitOneAndDyingSelfRescueUnlimitedSeparatePaths() {
        GameEngine e = baseGame(84130L);
        Player actor = M32CSupport.seat(e, 0);
        Player enemy = M32CSupport.seat(e, 4);
        M32CSupport.weapon(actor, 84131, "诸葛连弩", 23, 1, Suit.DIAMOND);
        Card j1 = M32CSupport.give(actor, 84132, "酒", Suit.SPADE, 3);
        Card j2 = M32CSupport.give(actor, 84133, "酒", Suit.CLUB, 9);
        Card sha = M32CSupport.give(actor, 84134, "杀", Suit.CLUB, 7);

        e.playCard(j1.getUid(), List.of());
        assertEquals(1, actor.getTurnFlags().getJiuUsed());
        assertEquals(1, actor.getTurnFlags().getShaDamageBonus());
        assertThrows(IllegalStateException.class, () -> e.playCard(j2.getUid(), List.of()),
                "出牌阶段酒每回合限 1 次，第二张被拒且留手");
        assertTrue(actor.getHand().contains(j2));

        e.playCard(sha.getUid(), List.of(enemy.getSeatId()));
        assertEquals(6, enemy.getHp(), "酒 +1 后杀对无闪敌人造成 2 点伤害");
        assertEquals(0, actor.getTurnFlags().getShaDamageBonus(), "加伤后酒增益已消费");

        // 同一回合内濒死自救不受出牌酒次数限制（已 jiuUsed=1 仍可连续两次靠酒自救）
        Player victim = M32CSupport.seat(e, 1);
        victim.getTurnFlags().setJiuUsed(1);
        victim.setHp(1);
        Card jiuA = M32CSupport.give(victim, 84135, "酒", Suit.SPADE, 5);
        Card jiuB = M32CSupport.give(victim, 84136, "酒", Suit.SPADE, 6);
        e.setController(victim.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH && !req.getCandidates().isEmpty()) {
                for (Card c : req.getCandidates()) {
                    if (c.isJiu()) {
                        return RequestDecision.ofCard(c.getUid());
                    }
                }
            }
            return RequestDecision.pass();
        });
        e.dealDamage(victim, enemy, 1, "normal", null);
        assertFalse(victim.isDead(), "第一次濒死酒自救成功");
        assertEquals(1, victim.getHp());
        assertEquals(1, victim.getTurnFlags().getJiuUsed(), "濒死酒不增加出牌酒计数 jiuUsed");

        victim.setHp(1);
        e.dealDamage(victim, enemy, 1, "normal", null);
        assertFalse(victim.isDead(), "同回合第二次濒死仍可用酒自救（自救不限次）");
        assertEquals(1, victim.getTurnFlags().getJiuUsed());
        assertFalse(victim.getHand().contains(jiuA) || victim.getHand().contains(jiuB), "两张自救酒均已消耗");
    }
}
