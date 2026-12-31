package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrickCardsTest {
    @Test
    void duelTargetStartsAndAlternatesWithoutShaUsedAndLoserTakesDamage() {
        GameEngine e = M31Support.cleanPlayGame(1201L);
        Player actor = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeats().stream().filter(p -> p != actor).findFirst().orElseThrow();
        TestSupport.addCard(actor, 70001, "杀", Suit.SPADE, 7);
        TestSupport.addCard(actor, 70002, "杀", Suit.DIAMOND, 8);
        TestSupport.addCard(target, 70003, "杀", Suit.CLUB, 9);

        List<String> duelAsks = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.SHA && "juedou".equals(req.getContext().get("purpose"))) {
                    duelAsks.add(req.getRequesterSeatId() + ":" + req.getContext().get("round"));
                    if (!req.getCandidates().isEmpty()) {
                        return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                    }
                }
                return RequestDecision.pass();
            });
        }
        int actorHp = actor.getHp();
        int targetHp = target.getHp();
        Card duel = TestSupport.addCard(actor, 70999, "决斗", Suit.SPADE, 1);
        e.playCard(duel.getUid(), List.of(target.getSeatId()));

        assertEquals(List.of(target.getSeatId() + ":0", actor.getSeatId() + ":1"), duelAsks,
                "决斗由目标先出杀、双方交替；目标第 3 轮无杀候选时按超时默认 pass 受伤");
        assertEquals(targetHp - 1, target.getHp(), "先无杀可出的目标受 1 点伤害");
        assertEquals(actorHp, actor.getHp());
        assertEquals(0, actor.getTurnFlags().getShaUsed(), "决斗中打出杀不占出杀次数");
        assertEquals(0, target.getTurnFlags().getShaUsed());
        assertTrue(TestSupport.hasCardInDiscard(e, 70001) && TestSupport.hasCardInDiscard(e, 70003));
        assertEquals(1, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_RESOLVE && ev.getCard() != null
                        && ev.getCard().getUid() == duel.getUid()).count());
        assertTrue(e.getResolutionStack().isEmpty());
    }

    @Test
    void guoheAndShunshouSelectAcrossHandEquipAndJudgeAreas() {
        GameEngine e = M31Support.cleanPlayGame(1202L);
        Player actor = e.getState().getCurrentPlayer();
        Card horse = new Card(71000, 17, 17, "赤兔", Suit.HEART, 5, 5, 0, false, null);
        actor.getHand().add(horse);
        e.playCard(horse.getUid());
        assertTrue(actor.getEquipment(EquipSlot.HORSE_MINUS).isPresent(), "-1 马进入 HORSE_MINUS 槽");
        assertEquals(1, actor.getAttackDistance());

        Player target = null;
        for (Player p : e.getState().getSeats()) {
            if (p != actor && DistanceRules.seatDistance(e.getState(), actor, p, true, false, 0, 0).dis() <= 1) {
                target = p;
                break;
            }
        }
        assertTrue(target != null, "依官方规则更正：距离下限 1，带 -1 马邻座/再邻座 dis<=1 可用顺手");
        Card handCard = TestSupport.addCard(target, 71001, "杀", Suit.SPADE, 3);
        Card weaponCard = new Card(71002, 25, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null);
        target.equip(Equipment.weapon(weaponCard, 2));
        Card judgeCard = Card.of(71003, "乐不思蜀", Suit.HEART, 6);
        target.getJudgeArea().add(judgeCard);

        List<String> candidateCounts = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.CHOOSE_CARDS) {
                    String purpose = req.getContext().get("purpose");
                    candidateCounts.add(purpose + ":" + req.getCandidates().size());
                    if ("guohe".equals(purpose)) {
                        return RequestDecision.ofCard(71002);
                    }
                    if ("shunshou".equals(purpose)) {
                        return RequestDecision.ofCard(71003);
                    }
                }
                return RequestDecision.pass();
            });
        }
        Card guohe = TestSupport.addCard(actor, 71101, "过河拆桥", Suit.CLUB, 3);
        e.playCard(guohe.getUid(), List.of(target.getSeatId()));
        assertTrue(target.getEquipment(EquipSlot.WEAPON).isEmpty(), "过河拆掉目标装备区武器");
        assertTrue(TestSupport.hasCardInDiscard(e, 71002));

        Card shunshou = TestSupport.addCard(actor, 71102, "顺手牵羊", Suit.DIAMOND, 4);
        e.playCard(shunshou.getUid(), List.of(target.getSeatId()));
        assertTrue(target.getJudgeArea().isEmpty(), "顺手取走目标判定区延时锦囊");
        assertTrue(actor.getHand().stream().anyMatch(c -> c.getUid() == 71003), "顺手牌进入来源手牌");
        assertTrue(target.getHand().stream().anyMatch(c -> c.getUid() == handCard.getUid()));
        assertEquals(List.of("guohe:3", "shunshou:2"), candidateCounts,
                "候选覆盖手牌+装备+判定区；过河后剩手牌与判定区共 2 张");
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.EQUIP_CHANGE && ev.getCard() != null
                        && ev.getCard().getUid() == 71002 && "removed".equals(ev.getAttributes().get("action"))));
    }

    @Test
    void taoyuanWuzhongEquipReplacementAndJudgeAreaIsolation() {
        GameEngine e = M31Support.cleanPlayGame(1203L);
        Player actor = e.getState().getCurrentPlayer();
        Player other = e.getState().getSeats().stream().filter(p -> p != actor).findFirst().orElseThrow();
        actor.setHp(3);
        other.setHp(2);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        Card ty = TestSupport.addCard(actor, 72001, "桃园结义", Suit.HEART, 1);
        e.playCard(ty.getUid());
        assertEquals(4, actor.getHp(), "桃园回 1 血且不超过体力上限");
        assertEquals(3, other.getHp());
        for (Player p : e.getState().getSeats()) {
            assertTrue(p.getHp() <= p.getMaxHp());
        }
        assertTrue(TestSupport.hasCardInDiscard(e, ty.getUid()));

        int drawBefore = e.getState().getDrawPile().size();
        Card wz = TestSupport.addCard(actor, 72002, "无中生有", Suit.HEART, 7);
        e.playCard(wz.getUid());
        assertEquals(drawBefore - 2, e.getState().getDrawPile().size());
        assertEquals(2, actor.getHand().size(), "无中摸 2 后手牌为 2（桃园已入弃牌堆）");

        Card w1 = M31Support.equipCard(actor, 72003, "青釭剑", 3, 25);
        Card w2 = M31Support.equipCard(actor, 72004, "贯石斧", 3, 28);
        e.playCard(w1.getUid());
        assertEquals(2, actor.getAttackRange(), "青釭剑范围取 spell_desc 值 2");
        e.playCard(w2.getUid());
        assertEquals(3, actor.getAttackRange(), "贯石斧替换旧武器后范围为 3");
        assertTrue(TestSupport.hasCardInDiscard(e, 72003), "被替换旧武器入弃牌堆");
        assertEquals(1, actor.getEquipmentCount());
        assertEquals(5, EquipSlot.values().length, "装备槽恰为 5 项");

        Card bl = Card.of(72005, "兵粮寸断", Suit.CLUB, 4);
        actor.getJudgeArea().add(bl);
        assertEquals(1, actor.getEquipmentCount(), "判定区牌绝不计入装备槽数量");
        assertTrue(actor.getEquipment(EquipSlot.TREASURE).isEmpty(), "标准包宝物槽保持空");
    }

    @Test
    void wuguRevealsAliveCountAndPicksUniqueWithPerTargetWuxie() {
        GameEngine e = M31Support.cleanPlayGame(1204L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = e.getState().getSeats().stream().filter(p -> p != actor).toList();
        Player cancelledTarget = others.get(1);
        TestSupport.addCard(cancelledTarget, 73002, "无懈可击", Suit.SPADE, 11);
        Card wugu = TestSupport.addCard(actor, 73001, "五谷丰登", Suit.HEART, 2);

        Set<Integer> poolRevealed = new HashSet<>();
        Set<Integer> pickedUids = new HashSet<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION
                        && req.getRequesterSeatId() == cancelledTarget.getSeatId()
                        && req.getTargetSeatId() == cancelledTarget.getSeatId()
                        && "0".equals(req.getContext().get("chainDepth"))) {
                    return RequestDecision.ofCard(73002);
                }
                if (req.getType() == RequestType.CHOOSE_CARDS && "wugu".equals(req.getContext().get("purpose"))) {
                    req.getCandidates().forEach(c -> poolRevealed.add(c.getUid()));
                    int uid = req.getCandidates().get(0).getUid();
                    assertTrue(pickedUids.add(uid), "五谷池中同一张牌不能被两名角色重复拿走");
                    return RequestDecision.ofCard(uid);
                }
                return RequestDecision.pass();
            });
        }
        e.playCard(wugu.getUid());

        assertEquals(4, pickedUids.size(), "5 人存活但 1 个目标被无懈跳过，其余 4 人各选 1 张");
        assertEquals(5, poolRevealed.size(), "五谷亮牌池为存活人数 5 张");
        long leftoverInDiscard = e.getState().getDiscardPile().stream()
                .filter(c -> poolRevealed.contains(c.getUid()) && !pickedUids.contains(c.getUid())).count();
        assertEquals(1, leftoverInDiscard, "未被选走的 1 张五谷余牌进入弃牌堆");
        assertEquals(0, cancelledTarget.getHand().size(), "被取消目标不选牌且已消耗无懈");
        long revealValue = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_REVEAL).findFirst().orElseThrow().getValue();
        assertEquals(5, revealValue, "五谷亮出存活人数（5）张牌");
        assertTrue(TestSupport.hasCardInDiscard(e, wugu.getUid()));
        assertTrue(TestSupport.hasCardInDiscard(e, 73002));
        assertTrue(e.getResolutionStack().isEmpty());
    }

    @Test
    void jiedaoRefusalTransfersWeaponAndConsentDealsShaOnce() {
        // 分支 1：持刀者拒杀 -> 武器交给借刀使用者
        GameEngine e1 = M31Support.cleanPlayGame(1205L);
        Player borrower = e1.getState().getCurrentPlayer();
        Player holder = e1.getState().getSeats().stream().filter(p -> p != borrower).findFirst().orElseThrow();
        Card weapon = new Card(74001, 25, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null);
        holder.equip(Equipment.weapon(weapon, 2));
        Player victim = e1.getState().getSeats().stream()
                .filter(p -> p != holder && p != borrower
                        && DistanceRules.seatDistance(e1.getState(), holder, p, true, false, 0, 0).dis() < 2)
                .findFirst().orElseThrow();
        for (Player p : e1.getState().getSeats()) {
            e1.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        int victimHp = victim.getHp();
        Card jd1 = TestSupport.addCard(borrower, 74101, "借刀杀人", Suit.CLUB, 12);
        e1.playCard(jd1.getUid(), List.of(holder.getSeatId(), victim.getSeatId()));
        assertTrue(holder.getEquipment(EquipSlot.WEAPON).isEmpty(), "拒杀后持刀者武器卸下");
        assertTrue(borrower.getHand().stream().anyMatch(c -> c.getUid() == 74001), "武器交给借刀使用者");
        assertEquals(victimHp, victim.getHp(), "拒杀未出刀，次目标不掉血");

        // 分支 2：持刀者出杀 -> 武器保留且只结算一次借刀效果
        GameEngine e2 = M31Support.cleanPlayGame(1206L);
        Player borrower2 = e2.getState().getCurrentPlayer();
        Player holder2 = e2.getState().getSeats().stream().filter(p -> p != borrower2).findFirst().orElseThrow();
        Card weapon2 = new Card(74201, 25, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null);
        holder2.equip(Equipment.weapon(weapon2, 2));
        TestSupport.addCard(holder2, 74202, "杀", Suit.DIAMOND, 7);
        Player victim2 = e2.getState().getSeats().stream()
                .filter(p -> p != holder2 && p != borrower2
                        && DistanceRules.seatDistance(e2.getState(), holder2, p, true, false, 0, 0).dis() < 2)
                .findFirst().orElseThrow();
        for (Player p : e2.getState().getSeats()) {
            e2.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.SHA && "jiedao".equals(req.getContext().get("purpose"))
                        && req.getRequesterSeatId() == holder2.getSeatId()) {
                    return RequestDecision.ofCard(74202);
                }
                return RequestDecision.pass();
            });
        }
        int victimHp2 = victim2.getHp();
        Card jd2 = TestSupport.addCard(borrower2, 74299, "借刀杀人", Suit.SPADE, 12);
        e2.playCard(jd2.getUid(), List.of(holder2.getSeatId(), victim2.getSeatId()));
        assertEquals(victimHp2 - 1, victim2.getHp(), "持刀者出杀命中次目标（无闪场景）");
        assertTrue(holder2.getEquipment(EquipSlot.WEAPON).isPresent(), "出杀后武器仍保留");
        assertFalse(borrower2.getHand().stream().anyMatch(c -> c.getUid() == 74201));
        assertEquals(2, e2.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_TARGETED && ev.getCard() != null
                        && ev.getCard().getUid() == jd2.getUid()).count(), "借刀 CARD_TARGETED 恰为 A、B 两个目标");
        assertEquals(1, e2.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_RESOLVE && ev.getCard() != null
                        && ev.getCard().getUid() == jd2.getUid()).count(), "借刀只结算一次");
    }

    @Test
    void jiuBoostsShaDamageLimitsOnceAndDyingJiuOnlySelf() {
        GameEngine e = M31Support.cleanPlayGame(1207L);
        Player actor = e.getState().getCurrentPlayer();
        Card horse = new Card(75000, 17, 17, "赤兔", Suit.HEART, 5, 5, 0, false, null);
        actor.equip(Equipment.horseMinus(horse));
        Player target = e.getState().getSeats().stream()
                .filter(p -> p != actor
                        && DistanceRules.isInAttackRange(e.getState(), actor, p, true))
                .findFirst().orElseThrow();
        TestSupport.addCard(actor, 75001, "酒", Suit.HEART, 1);
        TestSupport.addCard(actor, 75002, "酒", Suit.DIAMOND, 2);
        TestSupport.addCard(actor, 75003, "酒", Suit.SPADE, 3);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        assertThrows(IllegalArgumentException.class,
                () -> e.playCard(75003, List.of(target.getSeatId())), "出牌阶段酒不能对他人使用");
        e.playCard(75001);
        assertEquals(1, actor.getTurnFlags().getJiuUsed());
        assertEquals(1, actor.getTurnFlags().getShaDamageBonus());
        assertThrows(IllegalStateException.class, () -> e.playCard(75002),
                "酒每回合限 1 次（Jiu.lua DATA_USE_JIU_TIMES）");
        int hpBefore = target.getHp();
        Card sha = TestSupport.addCard(actor, 75004, "杀", Suit.SPADE, 7);
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertEquals(hpBefore - 2, target.getHp(), "酒杀伤害 +1，共扣 2 血");
        assertEquals(0, actor.getTurnFlags().getShaDamageBonus(), "酒杀加成在出杀后消费清零");

        // 濒死：酒只对自己出现，桃对所有存活者出现
        GameEngine d = M31Support.cleanPlayGame(1208L);
        int startIdx = d.getState().getCurrentPlayerIndex();
        List<Player> ring = new ArrayList<>();
        for (int k = 0; k < d.getState().getSeats().size(); k++) {
            ring.add(d.getState().getSeats().get((startIdx + k) % d.getState().getSeats().size()));
        }
        // 让旁观者排在濒死者之前被询问，保证旁观者必被问到后再轮到濒死者自救
        Player bystander = ring.get(1);
        Player v = ring.get(2);
        v.setHp(1);
        TestSupport.addCard(v, 75101, "酒", Suit.SPADE, 3);
        TestSupport.addCard(bystander, 75102, "酒", Suit.HEART, 4);
        TestSupport.addCard(bystander, 75103, "桃", Suit.HEART, 5);
        List<String> peachMeta = new ArrayList<>();
        for (Player p : d.getState().getSeats()) {
            d.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.PEACH) {
                    boolean hasJiuCand = req.getCandidates().stream().anyMatch(Card::isJiu);
                    peachMeta.add(req.getRequesterSeatId() + ":"
                            + req.getContext().get("canUseJiu") + ":" + hasJiuCand);
                    if (req.getRequesterSeatId() == v.getSeatId() && !req.getCandidates().isEmpty()) {
                        return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                    }
                }
                return RequestDecision.pass();
            });
        }
        d.dealDamage(v, actor, 1);
        assertEquals(1, v.getHp(), "濒死自救酒回 1 血脱离濒死");
        assertFalse(v.isDead());
        assertTrue(peachMeta.contains(v.getSeatId() + ":true:true"), "自救请求 canUseJiu=true 且候选含酒");
        assertTrue(peachMeta.contains(bystander.getSeatId() + ":false:false"),
                "他人求桃请求 canUseJiu=false 且候选不含酒（即使有酒有桃）");
        assertTrue(bystander.getHand().stream().anyMatch(c -> c.getUid() == 75102), "旁观者酒未被消耗");
        assertTrue(TestSupport.hasCardInDiscard(d, 75101));
    }

    @Test
    void tiesuoToggleElementalPropagationAndNormalNonPropagation() {
        GameEngine e = M31Support.cleanPlayGame(1209L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = e.getState().getSeats().stream().filter(p -> p != actor).toList();
        Player p1 = others.get(0);
        Player p2 = others.get(1);
        Player p3 = others.get(2);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        Card ts1 = TestSupport.addCard(actor, 76001, "铁索连环", Suit.SPADE, 1);
        e.playCard(ts1.getUid(), List.of(p1.getSeatId(), p2.getSeatId()));
        assertTrue(p1.isChained() && p2.isChained() && !p3.isChained());
        Card ts2 = TestSupport.addCard(actor, 76002, "铁索连环", Suit.CLUB, 2);
        e.playCard(ts2.getUid(), List.of(p1.getSeatId()));
        assertFalse(p1.isChained(), "再次铁索同一角色切换连环状态");
        p1.setChained(true);

        int hp1Before = p1.getHp();
        int hp2Before = p2.getHp();
        int hp3Before = p3.getHp();
        e.dealDamage(p1, actor, 1, "thunder", null);
        assertEquals(hp1Before - 1, p1.getHp(), "雷属性伤害先结算主目标");
        assertEquals(hp2Before - 1, p2.getHp(), "铁索传导等量雷属性伤害给其余连环角色");
        assertEquals(hp3Before, p3.getHp(), "未连环角色不受传导伤害");
        assertFalse(p1.isChained() || p2.isChained(), "受属性伤害后横置状态重置");
        long thunderEvents = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.DAMAGE && "thunder".equals(ev.getAttributes().get("nature")))
                .count();
        assertEquals(2, thunderEvents);
        assertTrue(e.getResolutionStack().isEmpty());

        p2.setChained(true);
        e.dealDamage(p1, actor, 1, "normal", null);
        assertEquals(hp1Before - 2, p1.getHp());
        assertEquals(hp2Before - 1, p2.getHp(), "普通伤害不触发铁索传导");
        assertTrue(p2.isChained(), "普通伤害不重置连环状态");
    }

    @Test
    void wanjianUsesShanNotShaAndDiscardsCleanly() {
        GameEngine e = M31Support.cleanPlayGame(1210L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = e.getState().getSeats().stream().filter(p -> p != actor).toList();
        TestSupport.addCard(others.get(0), 77001, "闪", Suit.DIAMOND, 2);
        TestSupport.addCard(others.get(1), 77002, "杀", Suit.SPADE, 7);
        List<String> requests = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.SHAN || req.getType() == RequestType.SHA) {
                    requests.add(req.getRequesterSeatId() + ":" + req.getType());
                }
                if (req.getType() == RequestType.SHAN && !req.getCandidates().isEmpty()) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        int hp0 = others.get(0).getHp();
        int hp1 = others.get(1).getHp();
        Card wj = TestSupport.addCard(actor, 77999, "万箭齐发", Suit.HEART, 1);
        e.playCard(wj.getUid());

        assertEquals(List.of(others.get(0).getSeatId() + ":SHAN"), requests,
                "万箭发出 SHAN 请求：仅持闪者有候选触发控制器回调，无闪者按超时默认 pass");
        assertEquals(hp0, others.get(0).getHp(), "打出闪抵消万箭");
        assertEquals(hp1 - 1, others.get(1).getHp(), "只有杀没有闪不能挡万箭，受 1 点伤害");
        assertTrue(others.get(1).getHand().stream().anyMatch(c -> c.getUid() == 77002),
                "杀不能被当作闪消耗掉");
        assertTrue(TestSupport.hasCardInDiscard(e, 77001) && TestSupport.hasCardInDiscard(e, wj.getUid()));
        assertFalse(e.getState().getDiscardPile().isEmpty());
        assertEquals(1, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_PLAY && ev.getCard() != null
                        && ev.getCard().getUid() == 77001 && "wanjian".equals(ev.getAttributes().get("respond")))
                .count());
    }
}
