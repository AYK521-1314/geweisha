package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.SkillCodes;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.TrickRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StackAndWuxieTest {
    private static long countEvent(GameEngine e, EventType type, int cardUid) {
        return e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == type && ev.getCard() != null && ev.getCard().getUid() == cardUid)
                .count();
    }

    @Test
    void multiTargetNanmanUsesFixedSeatOrderFromActor() {
        GameEngine e = M31Support.cleanPlayGame(1101L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = e.getState().getSeats().stream()
                .filter(p -> p.getSeatId() != actor.getSeatId()).toList();
        List<Integer> targets = List.of(
                others.get(2).getSeatId(), others.get(0).getSeatId(), others.get(1).getSeatId());
        // 给第 1 和第 3 目标各一张杀（南蛮响应杀）
        TestSupport.addCard(others.get(0), 61001, "杀", Suit.SPADE, 7);
        TestSupport.addCard(others.get(2), 61002, "杀", Suit.DIAMOND, 8);
        int hp0 = others.get(0).getHp();
        int hp1 = others.get(1).getHp();
        int hp2 = others.get(2).getHp();
        List<Integer> askedOrder = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.SHA) {
                    askedOrder.add(req.getRequesterSeatId());
                    if (!req.getCandidates().isEmpty()) {
                        return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                    }
                }
                return RequestDecision.pass();
            });
        }
        Card nm = TestSupport.addCard(actor, 61999, "南蛮入侵", Suit.CLUB, 9);
        e.playCard(nm.getUid(), targets);

        // 依官方规则更正：南蛮/万箭等按使用者起固定座位顺序结算，忽略调用方乱序传参
        List<Player> seats = e.getState().getSeats();
        int start = seats.indexOf(actor);
        List<Integer> expectedTargeted = new ArrayList<>();
        for (int k = 0; k < seats.size(); k++) {
            int sid = seats.get((start + k) % seats.size()).getSeatId();
            if (targets.contains(sid)) {
                expectedTargeted.add(sid);
            }
        }
        List<Integer> actualTargeted = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_TARGETED && ev.getCard() != null
                        && ev.getCard().getUid() == nm.getUid())
                .map(GameEvent::getTargetSeatId).toList();
        assertEquals(expectedTargeted, actualTargeted, "依官方规则更正：CARD_TARGETED 也按固定座位顺序");
        assertEquals(expectedTargeted.stream().filter(sid -> sid != others.get(1).getSeatId()).toList(), askedOrder,
                "依官方规则更正：有杀候选者的响应顺序严格等于从使用者起的座位顺序");
        assertEquals(hp0, others.get(0).getHp(), "打出杀抵消南蛮不掉血");
        assertEquals(hp1 - 1, others.get(1).getHp(), "无杀者受 1 点伤害");
        assertEquals(hp2, others.get(2).getHp(), "第 3 目标打出杀不掉血");
        assertEquals(1, countEvent(e, EventType.CARD_USE, nm.getUid()));
        assertEquals(1, countEvent(e, EventType.CARD_RESOLVE, nm.getUid()));
        assertTrue(TestSupport.hasCardInDiscard(e, nm.getUid()));
        assertTrue(e.getResolutionStack().isEmpty());
        assertFalse(e.hasActiveResolution());
    }

    @Test
    void playCardPrechecksEnforceOfficialTargetRules() {
        GameEngine e = M31Support.cleanPlayGame(1102L);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        Player actor = e.getState().getCurrentPlayer();
        Card lebu = TestSupport.addCard(actor, 62001, "乐不思蜀", Suit.HEART, 6);
        assertThrows(IllegalArgumentException.class, () -> e.playCard(lebu.getUid(), List.of(actor.getSeatId())),
                "乐不思蜀官方 targetCanBeSelf=false，不能对自己用");

        Card wuxie = TestSupport.addCard(actor, 62002, "无懈可击", Suit.HEART, 7);
        assertThrows(IllegalStateException.class, () -> e.playCard(wuxie.getUid(), List.of()),
                "无懈只能在窗口内打出");

        Player other = e.getState().getSeats().stream().filter(p -> p != actor).findFirst().orElseThrow();
        Card wz = TestSupport.addCard(actor, 62003, "无中生有", Suit.HEART, 9);
        int drawBefore = e.getState().getDrawPile().size();
        e.playCard(wz.getUid(), List.of(other.getSeatId()));
        assertEquals(4, actor.getHand().size(), "无中无视传入他人目标只对自己生效：剩乐+无懈+摸2=4");
        assertEquals(drawBefore - 2, e.getState().getDrawPile().size());

        // 依官方规则更正：找一个距离 dis > 1 的目标验证顺手默认距离上限 1
        Player far = null;
        for (Player p : e.getState().getSeats()) {
            if (p.getSeatId() != actor.getSeatId()
                    && com.sgsreplica.core.sgs.rule.DistanceRules.seatDistance(e.getState(), actor, p, true,
                            false, 0, 0).dis() > 1) {
                far = p;
                break;
            }
        }
        assertTrue(far != null, "5 人局应存在 dis>1 的座位");
        Card shun = TestSupport.addCard(actor, 62004, "顺手牵羊", Suit.DIAMOND, 3);
        Player finalFar = far;
        assertThrows(IllegalStateException.class, () -> e.playCard(shun.getUid(), List.of(finalFar.getSeatId())));
        assertTrue(e.getResolutionStack().isEmpty(), "预检拒绝不得残留栈帧");
    }

    @Test
    void wuxieNegatesTrickButStillEmitsCardUse() {
        GameEngine e = M31Support.cleanPlayGame(1103L);
        Player actor = e.getState().getCurrentPlayer();
        Player b = e.getState().getSeats().stream().filter(p -> p != actor).findFirst().orElseThrow();
        Card wz = TestSupport.addCard(actor, 63001, "无中生有", Suit.HEART, 9);
        TestSupport.addCard(b, 63002, "无懈可击", Suit.SPADE, 11);
        int drawBefore = e.getState().getDrawPile().size();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION && req.getRequesterSeatId() == b.getSeatId()) {
                    return RequestDecision.ofCard(63002);
                }
                return RequestDecision.pass();
            });
        }
        e.playCard(wz.getUid());

        assertEquals(0, actor.getHand().size(), "无中被抵消不摸 2，用掉的牌不回手");
        assertEquals(drawBefore, e.getState().getDrawPile().size(), "被抵消无中不摸牌堆");
        assertEquals(0, b.getHand().size(), "无懈牌已消耗");
        assertTrue(TestSupport.hasCardInDiscard(e, wz.getUid()));
        assertTrue(TestSupport.hasCardInDiscard(e, 63002));
        assertEquals(1, countEvent(e, EventType.CARD_USE, wz.getUid()), "被抵消锦囊仍走完 CARD_USE");
        assertEquals(1, countEvent(e, EventType.CARD_USE, 63002), "无懈本身作为锦囊也发 CARD_USE");
        assertEquals(1, countEvent(e, EventType.CARD_CANCELLED, wz.getUid()));
        assertEquals(0, countEvent(e, EventType.CARD_RESOLVE, wz.getUid()), "整目标被取消不发正常完成 CARD_RESOLVE");
    }

    @Test
    void wuxieEvenChainKeepsTrickEffect() {
        GameEngine e = M31Support.cleanPlayGame(1104L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = e.getState().getSeats().stream().filter(p -> p != actor).toList();
        Player b = others.get(0);
        Player c = others.get(1);
        TestSupport.addCard(b, 64001, "无懈可击", Suit.HEART, 1);
        TestSupport.addCard(c, 64002, "无懈可击", Suit.DIAMOND, 2);
        Card wz = TestSupport.addCard(actor, 64010, "无中生有", Suit.CLUB, 3);
        int drawBefore = e.getState().getDrawPile().size();

        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() != RequestType.NULLIFICATION) {
                    return RequestDecision.pass();
                }
                String depth = req.getContext().get("chainDepth");
                if ("0".equals(depth) && req.getRequesterSeatId() == b.getSeatId()) {
                    return RequestDecision.ofCard(64001);
                }
                if ("1".equals(depth) && req.getRequesterSeatId() == c.getSeatId()) {
                    return RequestDecision.ofCard(64002);
                }
                return RequestDecision.pass();
            });
        }
        e.playCard(wz.getUid());

        assertEquals(2, actor.getHand().size(), "无懈打无懈链长=2 偶数：抵消无效，原锦囊正常摸 2");
        assertEquals(drawBefore - 2, e.getState().getDrawPile().size());
        assertEquals(0, countEvent(e, EventType.CARD_CANCELLED, wz.getUid()));
        assertEquals(1, countEvent(e, EventType.CARD_RESOLVE, wz.getUid()));
        assertTrue(TestSupport.hasCardInDiscard(e, 64001) && TestSupport.hasCardInDiscard(e, 64002));
        List<GameEvent> wuxieUses = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_USE && ev.getCard() != null && ev.getCard().isWuxie())
                .toList();
        assertEquals(2, wuxieUses.size());
        assertEquals(String.valueOf(64001), wuxieUses.get(1).getAttributes().get("counterForCardUid"),
                "第二张无懈抵消目标为第一张无懈");
        assertTrue(e.getResolutionStack().getMaxDepthReached() >= 2, "无懈窗口与用牌帧在栈上真实嵌套");
    }

    @Test
    void wuxieOddChainCancelsTrick() {
        GameEngine e = M31Support.cleanPlayGame(1105L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = e.getState().getSeats().stream().filter(p -> p != actor).toList();
        Player b = others.get(0);
        Player c = others.get(1);
        Player d = others.get(2);
        TestSupport.addCard(b, 65001, "无懈可击", Suit.HEART, 1);
        TestSupport.addCard(c, 65002, "无懈可击", Suit.DIAMOND, 2);
        TestSupport.addCard(d, 65003, "无懈可击", Suit.SPADE, 3);
        Card wz = TestSupport.addCard(actor, 65010, "无中生有", Suit.CLUB, 3);
        int drawBefore = e.getState().getDrawPile().size();

        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() != RequestType.NULLIFICATION) {
                    return RequestDecision.pass();
                }
                String depth = req.getContext().get("chainDepth");
                int depthVal = Integer.parseInt(depth);
                int expectedUid = switch (depthVal) {
                    case 0 -> b.getSeatId() == req.getRequesterSeatId() ? 65001 : -1;
                    case 1 -> c.getSeatId() == req.getRequesterSeatId() ? 65002 : -1;
                    case 2 -> d.getSeatId() == req.getRequesterSeatId() ? 65003 : -1;
                    default -> -1;
                };
                return expectedUid > 0 ? RequestDecision.ofCard(expectedUid) : RequestDecision.pass();
            });
        }
        e.playCard(wz.getUid());

        assertEquals(0, actor.getHand().size(), "链长=3 奇数：第 3 张无懈有效，原锦囊被抵消");
        assertEquals(drawBefore, e.getState().getDrawPile().size());
        assertEquals(1, countEvent(e, EventType.CARD_CANCELLED, wz.getUid()));
        assertTrue(TestSupport.hasCardInDiscard(e, 65001));
        assertTrue(TestSupport.hasCardInDiscard(e, 65002));
        assertTrue(TestSupport.hasCardInDiscard(e, 65003), "所有无懈牌在链终止后统一入弃牌堆");
        assertTrue(e.getResolutionStack().isEmpty());
    }

    @Test
    void wuxieR07SeatDisableAndTiesuoFuYanAndRecast() {
        GameEngine e = M31Support.cleanPlayGame(1106L);
        Player actor = e.getState().getCurrentPlayer();
        Player b = e.getState().getSeats().stream().filter(p -> p != actor).findFirst().orElseThrow();
        TestSupport.addCard(b, 66001, "无懈可击", Suit.HEART, 1);
        b.getStates().add(TrickRules.STATE_WUXIE_FORBID);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> req.getType() == RequestType.NULLIFICATION
                    ? RequestDecision.ofCard(66001) : RequestDecision.pass());
        }
        Card wz = TestSupport.addCard(actor, 66010, "无中生有", Suit.HEART, 2);
        int drawBefore = e.getState().getDrawPile().size();
        e.playCard(wz.getUid());
        assertEquals(drawBefore - 2, e.getState().getDrawPile().size(),
                "R07 座位状态禁用（cardEnable=false）目标上限为 0，即使持有无懈也不能出");
        assertEquals(1, b.getHand().size());

        // 铁索上限与 FU_YAN、重铸
        GameEngine t = M31Support.cleanPlayGame(1107L);
        Player a = t.getState().getCurrentPlayer();
        List<Player> others = t.getState().getSeats().stream().filter(p -> p != a).toList();
        Card ts1 = TestSupport.addCard(a, 66101, "铁索连环", Suit.SPADE, 4);
        t.playCard(ts1.getUid(), List.of(others.get(0).getSeatId(), others.get(1).getSeatId()));
        assertTrue(others.get(0).isChained() && others.get(1).isChained(), "铁索对 2 目标置连环");

        a.getSkills().add(SkillCodes.FU_YAN);
        Card ts2 = TestSupport.addCard(a, 66102, "铁索连环", Suit.CLUB, 5);
        assertThrows(IllegalArgumentException.class,
                () -> t.playCard(ts2.getUid(), List.of(others.get(2).getSeatId(), others.get(3).getSeatId())),
                "R07 FU_YAN 限制目标上限为 1");
        t.playCard(ts2.getUid(), List.of(others.get(2).getSeatId()));
        assertTrue(others.get(2).isChained(), "FU_YAN 为 1 允许单目标（R07 关键边界）");

        Card ts3 = TestSupport.addCard(a, 66103, "铁索连环", Suit.HEART, 6);
        int handBefore = a.getHand().size();
        int drawBeforeRecast = t.getState().getDrawPile().size();
        t.recastCard(ts3.getUid());
        assertEquals(handBefore, a.getHand().size(), "重铸弃 1 摸 1 手牌总数不变");
        assertEquals(drawBeforeRecast - 1, t.getState().getDrawPile().size());
        assertTrue(TestSupport.hasCardInDiscard(t, ts3.getUid()));
        assertTrue(t.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.CARD_RECAST));
    }

    @Test
    void dyingFrameRescueReturnsToParentAoeCursor() {
        GameEngine e = M31Support.cleanPlayGame(1108L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> others = e.getState().getSeats().stream().filter(p -> p != actor).toList();
        Player t1 = others.get(0);
        Player t2 = others.get(1);
        Player t3 = others.get(2);
        Player rescuer = others.get(3);
        t1.setHp(1);
        TestSupport.addCard(t2, 67001, "杀", Suit.SPADE, 5);
        TestSupport.addCard(t3, 67002, "杀", Suit.HEART, 7);
        TestSupport.addCard(rescuer, 67003, "桃", Suit.HEART, 8);
        // 其余角色也各发一张桃但选择 pass，确保求桃按座位环完整询问每一存活座位
        for (Player p : e.getState().getSeats()) {
            if (p != rescuer) {
                TestSupport.addCard(p, 67100 + p.getSeatId(), "桃", Suit.DIAMOND, 3);
            }
        }

        List<Integer> peachAsked = new ArrayList<>();
        List<Integer> shaAsked = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.PEACH) {
                    peachAsked.add(req.getRequesterSeatId());
                    if (req.getRequesterSeatId() == rescuer.getSeatId()) {
                        return RequestDecision.ofCard(67003);
                    }
                } else if (req.getType() == RequestType.SHA) {
                    shaAsked.add(req.getRequesterSeatId());
                    if (!req.getCandidates().isEmpty()) {
                        return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                    }
                }
                return RequestDecision.pass();
            });
        }
        List<Integer> targets = List.of(t1.getSeatId(), t2.getSeatId(), t3.getSeatId());
        Card nm = TestSupport.addCard(actor, 67999, "南蛮入侵", Suit.CLUB, 1);
        e.playCard(nm.getUid(), targets);

        assertFalse(t1.isDead());
        assertEquals(1, t1.getHp(), "濒死子帧被桃救回 HP=1");
        List<Integer> ring = new ArrayList<>();
        int start = e.getState().getCurrentPlayerIndex();
        for (int k = 0; k < e.getState().getSeats().size(); k++) {
            ring.add(e.getState().getSeats().get((start + k) % e.getState().getSeats().size()).getSeatId());
        }
        List<Integer> expectedAsked = new ArrayList<>(ring.subList(0, ring.indexOf(rescuer.getSeatId()) + 1));
        assertEquals(expectedAsked, peachAsked, "求桃严格从当前回合角色座位起按座位环依次询问");

        int rescueIdx = -1;
        int t2ShaIdx = -1;
        int t3ShaIdx = -1;
        List<GameEvent> hist = e.getEventBus().getHistory();
        for (int i = 0; i < hist.size(); i++) {
            GameEvent ev = hist.get(i);
            if (ev.getType() == EventType.CARD_PLAY && ev.getCard() != null) {
                if (ev.getCard().getUid() == 67003) {
                    rescueIdx = i;
                } else if (ev.getCard().getUid() == 67001) {
                    t2ShaIdx = i;
                } else if (ev.getCard().getUid() == 67002) {
                    t3ShaIdx = i;
                }
            }
        }
        assertTrue(rescueIdx > 0 && rescueIdx < t2ShaIdx && t2ShaIdx < t3ShaIdx,
                "求桃救回后回到南蛮父帧原游标继续结算 t2、t3");
        assertEquals(List.of(t2.getSeatId(), t3.getSeatId()), shaAsked);
        assertTrue(e.getResolutionStack().isEmpty());
        assertTrue(e.getResolutionStack().getMaxDepthReached() >= 2, "南蛮帧与濒死帧在结算栈嵌套");
    }

    @Test
    void dyingMultiplePeachesFromDifferentSeatsAndDeathCleanupContinue() {
        // 多人依次贡献桃救回一个低于 -1 血的角色
        GameEngine multi = M31Support.cleanPlayGame(1109L);
        Player actor = multi.getState().getCurrentPlayer();
        Player victim = multi.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LOYALIST)
                .findFirst().orElseThrow();
        victim.setHp(1);
        List<Player> helpers = multi.getState().getSeats().stream()
                .filter(p -> p != victim && p != actor).limit(3).toList();
        for (int i = 0; i < helpers.size(); i++) {
            TestSupport.addCard(helpers.get(i), 68001 + i, "桃", Suit.HEART, 3 + i);
        }
        for (Player p : multi.getState().getSeats()) {
            eSet(multi, p, victim, helpers);
        }
        multi.dealDamage(victim, actor, 3, "normal", null);
        assertEquals(1, victim.getHp(), "HP 1 受 3 伤到 -2，三人依次各出 1 桃后回至 1");
        long peachPlays = multi.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_PLAY
                        && "dying_peach".equals(ev.getAttributes().get("respond")))
                .count();
        assertEquals(3, peachPlays, "濒死求桃支持多人连续出桃");

        // 死亡后清区入弃牌堆、父帧剩余目标继续
        GameEngine death = M31Support.cleanPlayGame(1110L);
        Player atk = death.getState().getCurrentPlayer();
        Player loy = death.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LOYALIST)
                .findFirst().orElseThrow();
        loy.setHp(1);
        Card wCard = new Card(68101, 68101, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null);
        loy.equip(Equipment.weapon(wCard, 2));
        Card handSha = TestSupport.addCard(loy, 68102, "杀", Suit.SPADE, 5);
        Card judgeBl = TestSupport.addCard(loy, 68103, "兵粮寸断", Suit.CLUB, 10);
        loy.getHand().remove(judgeBl);
        loy.getJudgeArea().add(judgeBl);
        Player nextTarget = death.getState().getSeats().stream()
                .filter(p -> p != atk && p != loy && p.getIdentity() != com.sgsreplica.core.sgs.model.Identity.LOYALIST)
                .findFirst().orElseThrow();
        int nextHpBefore = nextTarget.getHp();
        for (Player p : death.getState().getSeats()) {
            death.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        Card nm = TestSupport.addCard(atk, 68199, "南蛮入侵", Suit.SPADE, 12);
        death.playCard(nm.getUid(), List.of(loy.getSeatId(), nextTarget.getSeatId()));

        assertTrue(loy.isDead());
        assertEquals(0, loy.getHand().size());
        assertEquals(0, loy.getJudgeArea().size());
        assertEquals(0, loy.getEquipmentCount(), "死亡清空装备槽");
        assertTrue(TestSupport.hasCardInDiscard(death, wCard.getUid()));
        assertTrue(TestSupport.hasCardInDiscard(death, handSha.getUid()));
        assertTrue(TestSupport.hasCardInDiscard(death, judgeBl.getUid()));
        assertTrue(death.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.PLAYER_DEATH && ev.getTargetSeatId() == loy.getSeatId()));
        assertEquals(nextHpBefore - 1, nextTarget.getHp(), "一名目标死亡后南蛮继续结算剩余目标");
        assertFalse(death.getState().isGameOver(), "忠臣阵亡不触发身份胜负结束");
    }

    private static void eSet(GameEngine e, Player p, Player victim, List<Player> helpers) {
        e.setController(p.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.PEACH) {
                for (int i = 0; i < helpers.size(); i++) {
                    if (p.getSeatId() == helpers.get(i).getSeatId()) {
                        return RequestDecision.ofCard(68001 + i);
                    }
                }
            }
            return RequestDecision.pass();
        });
    }
}
