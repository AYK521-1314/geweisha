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
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-2B 蜀 7 将技能单测（仁德、激将、武圣、咆哮、龙胆、马术、铁骑、集智、奇才、观星、空城）。 */
class ShuGeneralM32BTest {

    @Test
    void renDeFirstTwoHealOnce() {
        GameEngine e = GeneralSkillTestSupport.clean(61001L, Phase.PLAY);
        Player lr = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, lr.getSeatId(), 31);
        Player t = GeneralSkillTestSupport.other(lr, e);
        lr.setHp(7);
        Card a = GeneralSkillTestSupport.give(lr, 61001, "桃", Suit.HEART, 2);
        Card b = GeneralSkillTestSupport.give(lr, 61002, "闪", Suit.DIAMOND, 4);
        Card c = GeneralSkillTestSupport.give(lr, 61003, "杀", Suit.SPADE, 6);
        assertTrue(e.triggerActiveSkill(lr.getSeatId(), "renDe", List.of(t.getSeatId()), List.of(a.getUid())));
        assertEquals(7, lr.getHp(), "首次仅给 1 张不回复");
        assertTrue(e.triggerActiveSkill(lr.getSeatId(), "renDe", List.of(t.getSeatId()), List.of(b.getUid())));
        assertEquals(8, lr.getHp(), "累计给出达到 2 张回复 1 点体力");
        assertTrue(e.triggerActiveSkill(lr.getSeatId(), "renDe", List.of(t.getSeatId()), List.of(c.getUid())));
        assertEquals(8, lr.getHp(), "本阶段再次给出不重复回复");
        assertEquals(3, t.getHand().size(), "目标共收到 3 张手牌");
    }

    @Test
    void renDeCrossBatchStillOnlyOnce() {
        GameEngine e = GeneralSkillTestSupport.clean(61002L, Phase.PLAY);
        Player lr = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, lr.getSeatId(), 31);
        Player t1 = GeneralSkillTestSupport.other(lr, e);
        Player t2 = GeneralSkillTestSupport.other(lr, 2, e);
        lr.setHp(5);
        List<Card> cs = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            cs.add(GeneralSkillTestSupport.give(lr, 61010 + i, "闪", Suit.DIAMOND, i + 1));
        }
        e.triggerActiveSkill(lr.getSeatId(), "renDe", List.of(t1.getSeatId()),
                List.of(cs.get(0).getUid(), cs.get(1).getUid()));
        assertEquals(6, lr.getHp(), "一次给 2 张立即回复 1");
        e.triggerActiveSkill(lr.getSeatId(), "renDe", List.of(t2.getSeatId()),
                List.of(cs.get(2).getUid(), cs.get(3).getUid()));
        assertEquals(6, lr.getHp(), "跨批次跨接收者只按阶段累计回复一次");
        e.getSkillEngine().onTurnStarted(lr);
        lr.setHp(6);
        e.triggerActiveSkill(lr.getSeatId(), "renDe", List.of(t2.getSeatId()),
                List.of(cs.get(4).getUid(), cs.get(5).getUid()));
        assertEquals(7, lr.getHp(), "turn 计数重置后新回合可再次触发仁德回血");

        e.getState().setPhase(Phase.DISCARD);
        GeneralSkillTestSupport.give(lr, 61030, "桃", Suit.HEART, 3);
        assertFalse(e.triggerActiveSkill(lr.getSeatId(), "renDe", List.of(t2.getSeatId()),
                List.of(lr.getHand().get(0).getUid())), "非出牌阶段仁德拒绝执行");
    }

    @Test
    void jiJiangShuAllyProxySha() {
        GameEngine e = initCustom(62000L, customHeroesAllSkill(new int[]{2, 2, 1, 2, 3}, 32), Phase.PLAY);
        Player lord = findLord(e);
        List<Player> shuMates = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            if (p != lord && p.getCountry() == 2) {
                shuMates.add(p);
            }
        }
        assertEquals(2, shuMates.size());
        Card s1 = GeneralSkillTestSupport.give(shuMates.get(0), 62001, "杀", Suit.SPADE, 5);
        Card s2 = GeneralSkillTestSupport.give(shuMates.get(1), 62002, "杀", Suit.HEART, 6);
        List<RequestType> typesSeen = new ArrayList<>();
        for (Player p : shuMates) {
            e.setController(p.getSeatId(), (st, req) -> {
                typesSeen.add(req.getType());
                if (req.getType() == RequestType.SHA
                        && "jijiang".equals(req.getContext().get("purpose"))) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        int played = e.performLordProxySha(lord, "nanman", 1);
        assertEquals(1, played, "激将由蜀势力队友代打出 1 张杀");
        assertFalse(shuMates.get(0).getHand().contains(s1), "代打杀从队友手牌扣除");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, s1.getUid()), "代打杀入弃牌堆一次");
        assertTrue(typesSeen.contains(RequestType.SHA), "复用标准 RequestType.SHA 请求");
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> "jijiang".equals(ev.getAttributes().get("proxy"))));

        for (Player p : shuMates) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        int hpOtherBefore = shuMates.get(1).getHp();
        int playedNone = e.performLordProxySha(lord, "nanman", 2);
        assertEquals(0, playedNone, "队友全部 pass 可不应答时不产生代打");
        assertTrue(shuMates.get(1).getHand().contains(s2), "拒绝代打保留手牌杀");
        assertEquals(hpOtherBefore, shuMates.get(1).getHp());
    }

    @Test
    void jiJiangNonShuAndNonLordRejected() {
        GameEngine e = initCustom(62100L, customHeroesAllSkill(new int[]{2, 2, 2, 2, 2}, 32), Phase.PLAY);
        Player lord = findLord(e);
        lord.setIdentity(Identity.REBEL);
        AtomicInteger mateRequests = new AtomicInteger();
        for (Player p : e.getState().getSeats()) {
            if (p != lord) {
                GeneralSkillTestSupport.give(p, 62100 + p.getSeatId(), "杀", Suit.SPADE, 4);
                e.setController(p.getSeatId(), (st, req) -> {
                    mateRequests.incrementAndGet();
                    return RequestDecision.pass();
                });
            }
        }
        assertEquals(0, e.performLordProxySha(lord, "sha", 1), "非 LORD 身份激将被 LORD_ONLY 拦截");
        assertEquals(0, mateRequests.get(), "非主公不发出任何激将请求");

        GameEngine e2 = initCustom(62200L, customHeroesAllSkill(new int[]{4, 4, 4, 4, 4}, 32), Phase.PLAY);
        Player lord2 = findLord(e2);
        AtomicInteger otherReq2 = new AtomicInteger();
        for (Player p : e2.getState().getSeats()) {
            if (p != lord2) {
                GeneralSkillTestSupport.give(p, 62200 + p.getSeatId(), "杀", Suit.SPADE, 4);
                e2.setController(p.getSeatId(), (st, req) -> {
                    otherReq2.incrementAndGet();
                    return RequestDecision.pass();
                });
            }
        }
        assertEquals(0, e2.performLordProxySha(lord2, "sha", 1), "无蜀势力队友可应");
        assertEquals(0, otherReq2.get(), "魏/吴/群角色 country!=2 不被询问激将");
    }

    @Test
    void wuShengRedCardShaTrace() {
        GameEngine e = GeneralSkillTestSupport.clean(63001L, Phase.PLAY);
        Player actor = GeneralSkillTestSupport.current(e);
        Player target = GeneralSkillTestSupport.other(actor, e);
        GeneralSkillTestSupport.attach(e, actor.getSeatId(), 33);
        Card redShan = GeneralSkillTestSupport.give(actor, 63001, "闪", Suit.HEART, 7);
        assertTrue(e.queryConvertibleMaterials(actor, Card.SPELL_SHA, "play").contains(redShan));
        for (var r : e.getSkillEngine().queryConversionRules(actor, Card.SPELL_SHA, "play")) {
            if (r.getSkillId() == 33) {
                assertTrue(r.isAllowEquip(), "武圣规则允许装备区红牌");
            }
        }
        int hpBefore = target.getHp();
        e.playConvertedCard(Card.SPELL_SHA, List.of(redShan.getUid()), List.of(target.getSeatId()));
        assertEquals(hpBefore - 1, target.getHp(), "红闪当杀命中目标");
        assertEquals(Suit.HEART, redShan.getSuit(), "转化后原牌花色保留");
        assertEquals(7, redShan.getNumber(), "转化后原牌点数保留");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, redShan.getUid()));
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_USE
                && "true".equals(ev.getAttributes().get("converted"))
                && "HEART".equals(ev.getAttributes().get("suit"))));
    }

    @Test
    void wuShengBlackCardRejected() {
        GameEngine e = GeneralSkillTestSupport.clean(63002L, Phase.PLAY);
        Player actor = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, actor.getSeatId(), 33);
        Card blackShan = GeneralSkillTestSupport.give(actor, 63010, "闪", Suit.CLUB, 8);
        Card blackSha = GeneralSkillTestSupport.give(actor, 63011, "杀", Suit.SPADE, 9);
        List<Card> mats = e.queryConvertibleMaterials(actor, Card.SPELL_SHA, "play");
        assertFalse(mats.contains(blackShan), "黑色闪不能武圣当杀");
        assertFalse(mats.contains(blackSha), "黑色杀不进入武圣红牌转化源");
        assertTrue(e.getSkillEngine().queryConversionRules(actor, Card.SPELL_SHA, "play").stream()
                .noneMatch(r -> r.getSkillId() == 33), "无红牌时武圣不产出转化规则");
    }

    @Test
    void paoXiaoUnlimitedSha() {
        GameEngine e = GeneralSkillTestSupport.clean(63003L, Phase.PLAY);
        Player zf = GeneralSkillTestSupport.current(e);
        Player other = GeneralSkillTestSupport.other(zf, e);
        GeneralSkillTestSupport.attach(e, zf.getSeatId(), 34);
        Card shaProbe = Card.of(63020, "杀", Suit.SPADE, 3);
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(zf, shaProbe, 1),
                "咆哮出杀次数无限制");
        assertEquals(1, e.getSkillEngine().queryShaLimit(other, shaProbe, 1),
                "非张飞角色出杀上限不受咆哮影响");
    }

    @Test
    void paoXiaoStackLianNuNoLimit() {
        GameEngine e = GeneralSkillTestSupport.clean(63004L, Phase.PLAY);
        Player zf = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, zf.getSeatId(), 34);
        GeneralSkillTestSupport.weapon(zf, 63021, "诸葛连弩", 23, 1, Suit.CLUB);
        e.getSkillEngine().syncEquipmentSkills();
        List<Player> inRange = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            if (p != zf && !p.isDead() && DistanceRules.isInAttackRange(e.getState(), zf, p, true)) {
                inRange.add(p);
            }
        }
        assertTrue(inRange.size() >= 2, "环上至少两名邻座在攻击范围内");
        Card s1 = GeneralSkillTestSupport.give(zf, 63022, "杀", Suit.SPADE, 4);
        Card s2 = GeneralSkillTestSupport.give(zf, 63023, "杀", Suit.CLUB, 5);
        int hp1 = inRange.get(0).getHp();
        int hp2 = inRange.get(1).getHp();
        e.playCard(s1.getUid(), List.of(inRange.get(0).getSeatId()));
        e.playCard(s2.getUid(), List.of(inRange.get(1).getSeatId()));
        assertEquals(hp1 - 1, inRange.get(0).getHp(), "第一刀命中");
        assertEquals(hp2 - 1, inRange.get(1).getHp(), "咆哮与连弩叠加仍可连续出第二刀");
        assertTrue(zf.getEquipment(EquipSlot.WEAPON).isPresent(), "连弩武器未被消耗");
    }

    @Test
    void longDanShaShanBothWays() {
        GameEngine e = GeneralSkillTestSupport.clean(63005L, Phase.PLAY);
        Player zy = GeneralSkillTestSupport.current(e);
        Player target = GeneralSkillTestSupport.other(zy, e);
        GeneralSkillTestSupport.attach(e, zy.getSeatId(), 37);
        Card shaInHand = GeneralSkillTestSupport.give(zy, 63030, "杀", Suit.SPADE, 7);
        Card shanInHand = GeneralSkillTestSupport.give(zy, 63031, "闪", Suit.HEART, 8);
        List<Card> forShan = e.queryConvertibleMaterials(zy, Card.SPELL_SHAN, "sha_shan");
        List<Card> forSha = e.queryConvertibleMaterials(zy, Card.SPELL_SHA, "play");
        assertTrue(forShan.contains(shaInHand) && !forShan.contains(shanInHand), "杀可转闪、闪不重复转闪");
        assertTrue(forSha.contains(shanInHand) && !forSha.contains(shaInHand), "闪可转杀、杀不重复转杀");

        e.playConvertedCard(Card.SPELL_SHA, List.of(shanInHand.getUid()), List.of(target.getSeatId()));
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, shanInHand.getUid()), "闪当杀已入弃牌堆");

        GameEngine e2 = GeneralSkillTestSupport.clean(63051L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e2);
        Player def = GeneralSkillTestSupport.other(atk, e2);
        GeneralSkillTestSupport.attach(e2, def.getSeatId(), 37);
        Card shaMat = GeneralSkillTestSupport.give(def, 63032, "杀", Suit.CLUB, 9);
        e2.setController(def.getSeatId(), (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.endsWith("_convert") && !req.getCandidates().isEmpty()) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "convert");
            }
            return RequestDecision.pass();
        });
        Card atkSha = GeneralSkillTestSupport.give(atk, 63033, "杀", Suit.SPADE, 2);
        e2.playCard(atkSha.getUid(), List.of(def.getSeatId()));
        e2.drainResolutionStack();
        assertEquals(8, def.getHp(), "杀当闪响应杀成功");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e2, shaMat.getUid()));
    }

    @Test
    void longDanRejectEquipCard() {
        GameEngine e = GeneralSkillTestSupport.clean(63006L, Phase.PLAY);
        Player zy = GeneralSkillTestSupport.current(e);
        Player holder = GeneralSkillTestSupport.other(zy, e);
        GeneralSkillTestSupport.attach(e, zy.getSeatId(), 37);
        Card w = GeneralSkillTestSupport.weapon(zy, 63040, "青釭剑", 25, 2, Suit.SPADE);
        Card foreign = GeneralSkillTestSupport.give(holder, 63041, "闪", Suit.HEART, 3);
        assertFalse(e.queryConvertibleMaterials(zy, Card.SPELL_SHA, "play").contains(w),
                "龙胆不含装备区牌");
        assertFalse(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(foreign.getUid()),
                List.of(holder.getSeatId())), "龙胆不能转化他人手牌");
        assertFalse(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(w.getUid()),
                List.of(holder.getSeatId())), "龙胆不能转化装备牌");
        for (var r : e.getSkillEngine().queryConversionRules(zy, Card.SPELL_SHA, "play")) {
            if (r.getSkillId() == 37) {
                assertFalse(r.isAllowEquip(), "龙胆规则 allowEquip=false");
            }
        }
    }

    @Test
    void maShuDistanceMinusOneFloor() {
        GameEngine e = GeneralSkillTestSupport.clean(63007L, Phase.PLAY);
        Player mc = GeneralSkillTestSupport.current(e);
        Player near = GeneralSkillTestSupport.other(mc, e);
        Player far = GeneralSkillTestSupport.other(mc, 2, e);
        int nearBefore = DistanceRules.seatDistance(e.getState(), mc, near, true, false, 0, 0).dis();
        int farBefore = DistanceRules.seatDistance(e.getState(), mc, far, true, false, 0, 0).dis();
        GeneralSkillTestSupport.attach(e, mc.getSeatId(), 70);
        int nearAfter = DistanceRules.seatDistance(e.getState(), mc, near, true, false, 0, 0).dis();
        int farAfter = DistanceRules.seatDistance(e.getState(), mc, far, true, false, 0, 0).dis();
        assertEquals(1, nearAfter, "马术距离下限保持 1（distance=1 不会减成 0）");
        assertEquals(Math.max(1, farBefore - 1), farAfter, "远端距离 -1");
        assertEquals(nearBefore, nearAfter, "邻座原本就是 1 保持 1");
    }

    @Test
    void maShuDefenseDistanceUnchanged() {
        GameEngine e = GeneralSkillTestSupport.clean(63008L, Phase.PLAY);
        Player mc = GeneralSkillTestSupport.current(e);
        Player other = GeneralSkillTestSupport.other(mc, e);
        int otherToMcBefore = DistanceRules.seatDistance(e.getState(), other, mc, true, false, 0, 0).dis();
        GeneralSkillTestSupport.attach(e, mc.getSeatId(), 70);
        int otherToMcAfter = DistanceRules.seatDistance(e.getState(), other, mc, true, false, 0, 0).dis();
        assertEquals(otherToMcBefore, otherToMcAfter, "别人计算与马超的距离（防御向）不受马术减免");
        assertTrue(DistanceRules.seatDistance(e.getState(), mc, other, true, false, 0, 0).dis() >= 1);
    }

    @Test
    void tieQiRedBanShanAndBagua() {
        GameEngine e = GeneralSkillTestSupport.clean(63009L, Phase.PLAY);
        Player mc = GeneralSkillTestSupport.current(e);
        Player t = GeneralSkillTestSupport.other(mc, e);
        GeneralSkillTestSupport.attach(e, mc.getSeatId(), 38);
        e.setController(mc.getSeatId(), GeneralSkillTestSupport.confirmPurposes("tieqi"));
        GeneralSkillTestSupport.armor(t, 64000, "八卦阵", 16, Suit.HEART);
        e.getSkillEngine().syncEquipmentSkills();
        Card shan = GeneralSkillTestSupport.give(t, 64001, "闪", Suit.DIAMOND, 6);
        e.setController(t.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(64009, "判定", Suit.HEART, 5));
        long flips = GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        Card sha = GeneralSkillTestSupport.give(mc, 64002, "杀", Suit.SPADE, 7);
        e.playCard(sha.getUid(), List.of(t.getSeatId()));
        e.drainResolutionStack();
        assertEquals(7, t.getHp(), "铁骑判红禁闪命中扣 1 血");
        assertTrue(t.getHand().contains(shan), "禁闪未消耗目标手牌闪");
        assertEquals(1, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP) - flips,
                "只有铁骑判定的 1 次翻牌，八卦阵判定被跳过");
    }

    @Test
    void tieQiBlackAllowNormalShan() {
        GameEngine e = GeneralSkillTestSupport.clean(63010L, Phase.PLAY);
        Player mc = GeneralSkillTestSupport.current(e);
        Player t = GeneralSkillTestSupport.other(mc, e);
        GeneralSkillTestSupport.attach(e, mc.getSeatId(), 38);
        e.setController(mc.getSeatId(), GeneralSkillTestSupport.confirmPurposes("tieqi"));
        Card shan = GeneralSkillTestSupport.give(t, 64011, "闪", Suit.DIAMOND, 6);
        e.setController(t.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        GeneralSkillTestSupport.putJudgeSequence(e, Card.of(64019, "判定", Suit.SPADE, 4));
        long flips = GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP);
        Card sha = GeneralSkillTestSupport.give(mc, 64012, "杀", Suit.SPADE, 7);
        e.playCard(sha.getUid(), List.of(t.getSeatId()));
        e.drainResolutionStack();
        assertEquals(8, t.getHp(), "铁骑判黑可正常出闪抵消");
        assertEquals(1, GeneralSkillTestSupport.countInDiscard(e, shan.getUid()));
        assertEquals(1, GeneralSkillTestSupport.countEvents(e, EventType.JUDGE_FLIP) - flips);

        // FAQ：黑杀被仁王盾免疫时铁骑不发动
        GameEngine e2 = GeneralSkillTestSupport.clean(63011L, Phase.PLAY);
        Player mc2 = GeneralSkillTestSupport.current(e2);
        Player t2 = GeneralSkillTestSupport.other(mc2, e2);
        GeneralSkillTestSupport.attach(e2, mc2.getSeatId(), 38);
        AtomicInteger tieqiConfirm = new AtomicInteger();
        e2.setController(mc2.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                tieqiConfirm.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        GeneralSkillTestSupport.armor(t2, 64020, "仁王盾", 200, Suit.SPADE);
        e2.getSkillEngine().syncEquipmentSkills();
        Card blackSha = GeneralSkillTestSupport.give(mc2, 64021, "杀", Suit.SPADE, 9);
        e2.playCard(blackSha.getUid(), List.of(t2.getSeatId()));
        e2.drainResolutionStack();
        assertEquals(0, tieqiConfirm.get(), "黑杀被仁王盾免疫不询问铁骑");
        assertEquals(8, t2.getHp(), "黑杀被仁王盾挡下不掉血");
    }

    @Test
    void jiZhiDrawNormalTrick() {
        GameEngine e = GeneralSkillTestSupport.clean(63012L, Phase.PLAY);
        Player hy = GeneralSkillTestSupport.current(e);
        Player t = GeneralSkillTestSupport.other(hy, e);
        GeneralSkillTestSupport.attach(e, hy.getSeatId(), 39);
        e.setController(hy.getSeatId(), GeneralSkillTestSupport.confirmPurposes("jizhi"));
        GeneralSkillTestSupport.give(t, 65002, "闪", Suit.DIAMOND, 5);
        Card guohe = GeneralSkillTestSupport.give(hy, 65001, "过河拆桥", Suit.CLUB, 3);
        long drawsBefore = GeneralSkillTestSupport.countEvents(e, EventType.CARD_DRAW);
        e.playCard(guohe.getUid(), List.of(t.getSeatId()));
        assertEquals(1, hy.getHand().size(), "普通锦囊用出 1 张并集智摸回 1 张，手牌净数不变");
        assertEquals(1L, GeneralSkillTestSupport.countEvents(e, EventType.CARD_DRAW) - drawsBefore);
        assertEquals(0, t.getHand().size(), "过河拆桥弃掉目标手牌");
    }

    @Test
    void jiZhiSkipDelayedTrick() {
        GameEngine e = GeneralSkillTestSupport.clean(63013L, Phase.PLAY);
        Player hy = GeneralSkillTestSupport.current(e);
        Player t = GeneralSkillTestSupport.other(hy, e);
        GeneralSkillTestSupport.attach(e, hy.getSeatId(), 39);
        AtomicInteger confirms = new AtomicInteger();
        e.setController(hy.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                confirms.incrementAndGet();
            }
            return RequestDecision.pass();
        });
        Card lebu = GeneralSkillTestSupport.give(hy, 65011, "乐不思蜀", Suit.HEART, 6);
        e.playCard(lebu.getUid(), List.of(t.getSeatId()));
        assertEquals(0, confirms.get(), "延时锦囊乐不思蜀不触发集智");
        assertEquals(0, hy.getHand().size(), "集智未摸牌");
        assertTrue(t.getJudgeArea().stream().anyMatch(c -> c.getUid() == lebu.getUid()));
    }

    @Test
    void qiCaiIgnoreTrickDistance() {
        GameEngine e = GeneralSkillTestSupport.clean(63014L, Phase.PLAY);
        Player hy = GeneralSkillTestSupport.current(e);
        int bingMax = GameConfig.standard5(63014L).getBingliangMaxDistance();
        Player farTarget = null;
        for (Player p : e.getState().getSeats()) {
            int dis = DistanceRules.seatDistance(e.getState(), hy, p, true, false, 0, 0).dis();
            if (p != hy && !p.isDead() && dis > bingMax) {
                farTarget = p;
                break;
            }
        }
        assertTrue(farTarget != null, "找到距离超出默认兵粮上限的目标");
        final Player far = farTarget;
        Card bl1 = GeneralSkillTestSupport.give(hy, 66001, "兵粮寸断", Suit.CLUB, 4);
        assertThrows(IllegalStateException.class,
                () -> e.playCard(bl1.getUid(), List.of(far.getSeatId())), "无奇才兵粮超距被拒");
        hy.getHand().removeIf(c -> c.getUid() == bl1.getUid());

        GeneralSkillTestSupport.attach(e, hy.getSeatId(), 40);
        Card bl2 = GeneralSkillTestSupport.give(hy, 66002, "兵粮寸断", Suit.CLUB, 5);
        e.playCard(bl2.getUid(), List.of(far.getSeatId()));
        assertTrue(farTarget.getJudgeArea().stream().anyMatch(c -> c.getUid() == bl2.getUid()),
                "奇才无视兵粮寸断距离限制成功置入判定区");
    }

    @Test
    void qiCaiShaRangeUnchanged() {
        GameEngine e = GeneralSkillTestSupport.clean(63015L, Phase.PLAY);
        Player hy = GeneralSkillTestSupport.current(e);
        List<Boolean> rangeBefore = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            rangeBefore.add(DistanceRules.isInAttackRange(e.getState(), hy, p, true));
        }
        GeneralSkillTestSupport.attach(e, hy.getSeatId(), 40);
        for (int i = 0; i < rangeBefore.size(); i++) {
            Player p = e.getState().getSeats().get(i);
            assertEquals(rangeBefore.get(i), DistanceRules.isInAttackRange(e.getState(), hy, p, true),
                    "奇才只免锦囊距离，不改变杀攻击范围 seat=" + p.getSeatId());
        }
    }

    @Test
    void guanXingReorderAndBottom() {
        GameEngine e = GeneralSkillTestSupport.clean(63016L, Phase.PREPARE);
        Player zg = GeneralSkillTestSupport.current(e);
        GeneralSkillTestSupport.attach(e, zg.getSeatId(), 35);
        List<Card> viewed = e.peekDrawPileTop(5);
        List<Integer> bottomUids = List.of(viewed.get(1).getUid(), viewed.get(3).getUid());
        e.setController(zg.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "guanxing_bottom".equals(req.getContext().get("purpose"))) {
                assertEquals(5, req.getCandidates().size(), "5 人存活 X=min(5,5)=5");
                return new RequestDecision(bottomUids, List.of(), "guanxing");
            }
            return RequestDecision.pass();
        });
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(zg).setTarget(zg).setPhase(Phase.PREPARE));
        List<Integer> newTop3 = e.peekDrawPileTop(3).stream().map(Card::getUid).toList();
        assertEquals(List.of(viewed.get(0).getUid(), viewed.get(2).getUid(), viewed.get(4).getUid()),
                newTop3, "其余牌按原顺序留在牌堆顶");
        List<Card> snap = e.getState().getDrawPile().snapshot();
        assertEquals(bottomUids.get(0).intValue(), snap.get(0).getUid(), "置底牌按选择序位于牌堆底");
        assertEquals(bottomUids.get(1).intValue(), snap.get(1).getUid());
    }

    @Test
    void guanXingXCapFiveByAliveCount() {
        GameEngine e = GeneralSkillTestSupport.clean(63017L, Phase.PREPARE);
        Player lord = e.getState().getSeatById(1);
        for (Player p : e.getState().getSeats()) {
            p.setIdentity(p == lord ? Identity.LORD : Identity.REBEL);
        }
        e.getState().getSeats().get(4).setIdentity(Identity.TRAITOR);
        Player killA = e.getState().getSeats().get(1);
        Player killB = e.getState().getSeats().get(3);
        e.killPlayer(killA);
        e.killPlayer(killB);
        assertEquals(3, e.getState().getAliveCount(), "击杀两名非主公后存活 3 人");
        assertFalse(e.getState().isGameOver(), "主公与反贼/内奸仍在场游戏未结束");

        Player zg = e.getState().getSeatById(3);
        assertFalse(zg.isDead(), "观星持有者在击杀后仍存活");
        GeneralSkillTestSupport.attach(e, zg.getSeatId(), 35);
        int[] candSize = {0};
        e.setController(zg.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.CHOOSE_CARDS
                    && "guanxing_bottom".equals(req.getContext().get("purpose"))) {
                candSize[0] = req.getCandidates().size();
                return RequestDecision.pass();
            }
            return RequestDecision.pass();
        });
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(zg).setTarget(zg).setPhase(Phase.PREPARE));
        assertEquals(3, candSize[0], "存活 3 人时观星 X=3");
    }

    @Test
    void kongChengBlockShaTarget() {
        GameEngine e = GeneralSkillTestSupport.clean(63018L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player kc = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, kc.getSeatId(), 36);
        Card sha = GeneralSkillTestSupport.give(atk, 67001, "杀", Suit.SPADE, 5);
        assertTrue(e.isTargetProhibited(atk, kc, sha), "空城无手牌时杀禁止指定");
        assertThrows(IllegalStateException.class,
                () -> e.playCard(sha.getUid(), List.of(kc.getSeatId())), "杀指定空城目标直接抛错");
        assertTrue(atk.getHand().contains(sha), "预检拒绝未消耗杀牌");

        GeneralSkillTestSupport.give(kc, 67002, "闪", Suit.HEART, 8);
        assertFalse(e.isTargetProhibited(atk, kc, sha), "有 1 张手牌后立即不再空城");
        assertDoesNotThrow(() -> e.playCard(sha.getUid(), List.of(kc.getSeatId())));
    }

    @Test
    void kongChengNotBlockNanmanAoe() {
        GameEngine e = GeneralSkillTestSupport.clean(63019L, Phase.PLAY);
        Player atk = GeneralSkillTestSupport.current(e);
        Player kc = GeneralSkillTestSupport.other(atk, e);
        GeneralSkillTestSupport.attach(e, kc.getSeatId(), 36);
        Card nmCard = GeneralSkillTestSupport.give(atk, 67011, "南蛮入侵", Suit.SPADE, 13);
        assertFalse(e.isTargetProhibited(atk, kc, nmCard), "南蛮入侵不受空城禁选限制");
        List<Integer> targets = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            if (p != atk) {
                targets.add(p.getSeatId());
            }
        }
        e.playCard(nmCard.getUid(), targets);
        e.drainResolutionStack();
        assertEquals(7, kc.getHp(), "空城角色仍受南蛮 AOE 结算无杀掉 1 血");
        assertFalse(atk.getHand().contains(nmCard));
    }

    private static List<Hero> customHeroesAllSkill(int[] countries, int skillId) {
        List<Hero> out = new ArrayList<>();
        for (int i = 0; i < countries.length; i++) {
            out.add(new Hero(200 + i, "势力将" + i, 4, List.of(skillId), 1, countries[i]));
        }
        return out;
    }

    private static GameEngine initCustom(long seed, List<Hero> heroes, Phase phase) {
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, TestSupport.mixedDeck(200));
        GeneralSkillTestSupport.passAll(e);
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.setMaxHp(8);
            p.setHp(8);
        }
        e.getState().setPhase(phase);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        return e;
    }

    private static Player findLord(GameEngine e) {
        for (Player p : e.getState().getSeats()) {
            if (p.getIdentity() == Identity.LORD) {
                return p;
            }
        }
        throw new IllegalStateException("未找到主公座位");
    }
}
