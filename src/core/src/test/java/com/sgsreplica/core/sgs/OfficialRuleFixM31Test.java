package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-1 验收回修 R1/R2/R3 专项测试：所有口径均依官方规则更正，不保留待确认。 */
class OfficialRuleFixM31Test {

    private static List<Player> ringFrom(GameEngine e, Player startPlayer) {
        List<Player> seats = e.getState().getSeats();
        int start = Math.max(0, seats.indexOf(startPlayer));
        List<Player> out = new ArrayList<>();
        for (int k = 0; k < seats.size(); k++) {
            out.add(seats.get((start + k) % seats.size()));
        }
        return out;
    }

    private static int dis(GameEngine e, Player from, Player to) {
        return DistanceRules.seatDistance(e.getState(), from, to, true, false, 0, 0).dis();
    }

    private static void passAll(GameEngine e) {
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
    }

    @Test
    void r1AttackRangeShunshouBingliangAndJiedaoUnifiedDistances() {
        GameEngine e = M31Support.cleanPlayGame(2001L);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> ring = ringFrom(e, actor);
        Player adjacent = ring.get(1);
        Player secondNeighbor = ring.get(2);

        // 1) 无武器 range=1 可杀邻座 dis=1；dis=2 不可杀，青釭范围 2 可杀 dis=2
        assertEquals(1, dis(e, actor, adjacent));
        Card sha1 = M31Support.give(actor, 91001, "杀", Suit.SPADE, 7);
        int adjHp = adjacent.getHp();
        e.playCard(sha1.getUid(), List.of(adjacent.getSeatId()));
        assertEquals(adjHp - 1, adjacent.getHp(), "依官方规则更正：杀攻击范围不小于距离即可用（1<=1）");

        GameEngine r = M31Support.cleanPlayGame(2005L);
        passAll(r);
        Player ra = r.getState().getCurrentPlayer();
        Player rSecond = ringFrom(r, ra).get(2);
        assertEquals(2, dis(r, ra, rSecond));
        Card sha2 = M31Support.give(ra, 91002, "杀", Suit.SPADE, 8);
        assertThrows(IllegalStateException.class, () -> r.playCard(sha2.getUid(), List.of(rSecond.getSeatId())),
                "无武器 range=1 不能杀 dis=2 再邻座");
        assertEquals(0, ra.getTurnFlags().getShaUsed(), "距离预检拒绝不计出杀次数");
        assertTrue(ra.getHand().contains(sha2));
        M31Support.equipCard(ra, 91003, "青釭剑", 3, 25);
        r.playCard(91003);
        assertEquals(2, ra.getAttackRange());
        int secondHpBefore = rSecond.getHp();
        r.playCard(sha2.getUid(), List.of(rSecond.getSeatId()));
        assertEquals(secondHpBefore - 1, rSecond.getHp(), "青釭范围 2 对 dis=2 命中无闪目标扣 1 血");
        assertEquals(1, ra.getTurnFlags().getShaUsed());

        // 2) 顺手/兵粮距离为 1 以内；+1 马邻座 dis=2 不可；-1 马不能使邻座 dis<1，但可及再邻座 dis=1
        GameEngine s = M31Support.cleanPlayGame(2002L);
        passAll(s);
        Player sa = s.getState().getCurrentPlayer();
        List<Player> sr = ringFrom(s, sa);
        Player adj2 = sr.get(1);
        Player sec2 = sr.get(2);
        M31Support.give(adj2, 91101, "杀", Suit.SPADE, 2);
        Card sh1 = M31Support.give(sa, 91102, "顺手牵羊", Suit.DIAMOND, 3);
        s.playCard(sh1.getUid(), List.of(adj2.getSeatId()));
        assertTrue(sa.getHand().stream().anyMatch(c -> c.getUid() == 91101), "无马邻座 dis=1 可顺手");

        Equipment plusHorse = Equipment.horsePlus(
                new Card(91103, 21, 21, "的卢", Suit.HEART, 5, 6, 0, false, null));
        adj2.equip(plusHorse);
        assertEquals(2, dis(s, sa, adj2), "目标 +1 马使邻座距离变为 2");
        M31Support.give(adj2, 91104, "闪", Suit.HEART, 4);
        Card sh2 = M31Support.give(sa, 91105, "顺手牵羊", Suit.DIAMOND, 5);
        assertThrows(IllegalStateException.class, () -> s.playCard(sh2.getUid(), List.of(adj2.getSeatId())),
                "+1 马邻座 dis=2 不可顺手");
        adj2.unequip(EquipSlot.HORSE_PLUS);

        sa.equip(Equipment.horseMinus(new Card(91106, 17, 17, "赤兔", Suit.HEART, 5, 5, 0, false, null)));
        assertEquals(1, dis(s, sa, adj2), "依官方规则更正：-1 马不得使邻座距离小于 1（下限修正为 1）");
        assertEquals(1, dis(s, sa, sec2), "-1 马使再邻座距离 2-1=1");
        M31Support.give(sec2, 91107, "杀", Suit.DIAMOND, 6);
        Card blFar = M31Support.give(sa, 91108, "兵粮寸断", Suit.CLUB, 7);
        s.playCard(blFar.getUid(), List.of(sec2.getSeatId()));
        assertEquals(1, sec2.getJudgeArea().size(), "装备 -1 马后兵粮可及距离 1 的再邻座");

        // 3) 借刀次目标按 A 的攻击范围（范围 2 可指定 dis=2 的 B，范围 1 不可）
        GameEngine j = M31Support.cleanPlayGame(2003L);
        passAll(j);
        Player ja = j.getState().getCurrentPlayer();
        List<Player> jr = ringFrom(j, ja);
        Player holder = jr.get(1);
        Player victim = jr.get(3); // 距 holder 为 2
        assertEquals(2, dis(j, holder, victim));
        Card qinggang = new Card(91201, 25, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null);
        holder.equip(Equipment.weapon(qinggang, 2));
        Card jd1 = M31Support.give(ja, 91202, "借刀杀人", Suit.CLUB, 8);
        j.playCard(jd1.getUid(), List.of(holder.getSeatId(), victim.getSeatId()));
        assertTrue(ja.getHand().stream().anyMatch(c -> c.getUid() == 91201),
                "holder 无杀拒杀，青釭武器交还借刀者（范围 2 可指 dis=2 次目标）");

        GameEngine j2 = M31Support.cleanPlayGame(2004L);
        passAll(j2);
        Player ja2 = j2.getState().getCurrentPlayer();
        List<Player> jr2 = ringFrom(j2, ja2);
        Player h2 = jr2.get(1);
        Player v2 = jr2.get(3);
        h2.equip(Equipment.weapon(new Card(91203, 23, 23, "诸葛连弩", Suit.CLUB, 1, 3, 0, false, null), 1));
        Card jd2 = M31Support.give(ja2, 91204, "借刀杀人", Suit.CLUB, 9);
        assertThrows(IllegalStateException.class,
                () -> j2.playCard(jd2.getUid(), List.of(h2.getSeatId(), v2.getSeatId())),
                "holder 武器范围 1 不能借刀指向 dis=2 的次目标");
        assertTrue(ja2.getHand().contains(jd2), "借刀预检失败零副作用保留手牌");
    }

    @Test
    void r2DelayedTricksOnlyOpenWuxieAtJudgePhaseWhileTiesuoKeepsUseWindow() {
        GameEngine e = M31Support.cleanPlayGame(2010L);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> ring = ringFrom(e, actor);
        Player targetLebu = ring.get(1);
        Player targetBing = ring.get(4); // 另一侧邻座，dis=1
        Player wuxieSeat = ring.get(2);
        Card wx1 = TestSupport.addCard(wuxieSeat, 92001, "无懈可击", Suit.SPADE, 11);
        TestSupport.addCard(wuxieSeat, 92002, "无懈可击", Suit.CLUB, 12);
        TestSupport.addCard(wuxieSeat, 92003, "无懈可击", Suit.HEART, 13);
        List<Integer> wxAskedCardUids = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    wxAskedCardUids.add(Integer.parseInt(req.getContext().get("targetCardUid")));
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }

        Card lebu = M31Support.give(actor, 92010, "乐不思蜀", Suit.HEART, 6);
        Card bing = M31Support.give(actor, 92011, "兵粮寸断", Suit.CLUB, 8);
        Card sd = M31Support.give(actor, 92012, "闪电", Suit.SPADE, 1);
        e.playCard(lebu.getUid(), List.of(targetLebu.getSeatId()));
        e.playCard(bing.getUid(), List.of(targetBing.getSeatId()));
        e.playCard(sd.getUid());

        assertTrue(wxAskedCardUids.isEmpty(),
                "依官方 FAQ：乐/兵粮/闪电打出瞬间不可无懈，即使其他角色持有无懈也不弹无懈窗口");
        assertTrue(targetLebu.getJudgeArea().contains(lebu));
        assertTrue(targetBing.getJudgeArea().contains(bing));
        assertTrue(actor.getJudgeArea().contains(sd));
        assertEquals(3, wuxieSeat.getHand().stream().filter(Card::isWuxie).count(),
                "使用时未开窗故三张无懈一张也未被消耗");

        // 进入目标Lebu的判定阶段：判定前窗口正常开启并可无懈抵消，且不翻判定牌
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(targetLebu));
        e.getState().setPhase(Phase.JUDGE);
        e.step();
        assertTrue(wxAskedCardUids.contains(lebu.getUid()), "判定阶段对乐不思蜀开启无懈窗口");
        assertFalse(targetLebu.getJudgeArea().contains(lebu), "判定前无懈生效移除延时锦囊");
        assertTrue(TestSupport.hasCardInDiscard(e, lebu.getUid()));
        assertTrue(e.getEventBus().getHistory().stream()
                .noneMatch(ev -> ev.getType() == EventType.JUDGE_FLIP),
                "该判定阶段仅有被抵消的乐不思蜀，不应产生任何 JUDGE_FLIP");

        // 铁索连环是普通锦囊：使用时仍开无懈窗口
        GameEngine t = M31Support.cleanPlayGame(2011L);
        List<Integer> tiesuoWx = new ArrayList<>();
        for (Player p : t.getState().getSeats()) {
            t.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.NULLIFICATION) {
                    tiesuoWx.add(req.getTargetSeatId());
                }
                return RequestDecision.pass();
            });
        }
        Player ta = t.getState().getCurrentPlayer();
        Player tt = ringFrom(t, ta).get(1);
        TestSupport.addCard(tt, 92021, "无懈可击", Suit.HEART, 13);
        Card tie = M31Support.give(ta, 92020, "铁索连环", Suit.SPADE, 10);
        t.playCard(tie.getUid(), List.of(tt.getSeatId()));
        assertFalse(tiesuoWx.isEmpty(), "铁索连环为普通锦囊，保留使用时无懈窗口");
        assertTrue(tt.isChained(), "无人使用无懈时铁索正常横置目标");
    }

    @Test
    void r3DelayedTricksJudgeLifoInStackAndLegacyModes() {
        GameEngine stack = M31Support.cleanStackGame(2020L, Phase.JUDGE);
        Player owner = stack.getState().getCurrentPlayer();
        Card firstPlaced = Card.of(92101, "兵粮寸断", Suit.CLUB, 4);
        Card lastPlaced = Card.of(92102, "乐不思蜀", Suit.SPADE, 6);
        owner.getJudgeArea().add(firstPlaced);
        owner.getJudgeArea().add(lastPlaced);
        M31Support.setJudgeTop(stack, Suit.HEART, 9);
        stack.step();
        List<Integer> beforeOrder = stack.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_BEFORE)
                .map(ev -> ev.getCard().getUid()).toList();
        assertEquals(List.of(lastPlaced.getUid(), firstPlaced.getUid()), beforeOrder,
                "多张延时锦囊判定为后进先出（LIFO）：后放的乐不思蜀先判定");
        assertTrue(owner.getJudgeArea().isEmpty());

        GameEngine legacy = new GameEngine(GameConfig.standard5(2021L));
        legacy.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(120));
        Player cur = legacy.getState().getCurrentPlayer();
        cur.getJudgeArea().add(Card.of(92111, "兵粮寸断", Suit.CLUB, 4));
        cur.getJudgeArea().add(Card.of(92112, "乐不思蜀", Suit.SPADE, 6));
        legacy.processJudgeArea(cur);
        List<Integer> legacyOrder = legacy.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_BEFORE)
                .map(ev -> ev.getCard().getUid()).toList();
        assertEquals(List.of(92112, 92111), legacyOrder, "无控制器旧路径 processJudgeArea 同样后进先出");
    }

    @Test
    void r3IdentityRewardsAndPenaltiesInStackAndManualDying() {
        GameEngine e = M31Support.cleanStackGame(2030L, Phase.PLAY);
        Player rebel = e.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.REBEL).findFirst().orElseThrow();
        Player killer = e.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.LOYALIST).findFirst().orElseThrow();
        M31Support.give(killer, 93001, "杀", Suit.SPADE, 3);
        M31Support.give(killer, 93002, "闪", Suit.HEART, 4);
        rebel.setHp(1);
        int drawBefore = e.getState().getDrawPile().size();
        e.dealDamage(rebel, killer, 5, "normal", null);
        assertTrue(rebel.isDead(), "无人出桃时 1 血反贼死亡");
        assertEquals(5, killer.getHand().size(), "杀死反贼者摸 3 张牌（2+3=5）");
        assertEquals(drawBefore - 3, e.getState().getDrawPile().size());
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.PLAYER_DEATH
                && ev.getTargetSeatId() == rebel.getSeatId() && "3".equals(ev.getAttributes().get("rewardDraw"))));
        assertFalse(e.getState().isGameOver(), "另有反贼与内奸存活，游戏继续");

        GameEngine p = M31Support.cleanStackGame(2031L, Phase.PLAY);
        Player lord = p.getState().getSeats().stream()
                .filter(pl -> pl.getIdentity() == Identity.LORD).findFirst().orElseThrow();
        Player loyalist = p.getState().getSeats().stream()
                .filter(pl -> pl.getIdentity() == Identity.LOYALIST).findFirst().orElseThrow();
        M31Support.give(lord, 93011, "杀", Suit.SPADE, 3);
        M31Support.give(lord, 93012, "闪", Suit.HEART, 4);
        M31Support.give(lord, 93013, "桃", Suit.DIAMOND, 5);
        lord.equip(Equipment.weapon(new Card(93014, 25, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null), 2));
        lord.equip(Equipment.horseMinus(new Card(93015, 17, 17, "赤兔", Suit.HEART, 5, 5, 0, false, null)));
        lord.getJudgeArea().add(Card.of(93016, "乐不思蜀", Suit.HEART, 6));
        loyalist.setHp(1);
        p.dealDamage(loyalist, lord, 5, "normal", null);
        assertTrue(loyalist.isDead());
        assertEquals(0, lord.getHand().size(), "主公杀死忠臣弃全部手牌");
        assertEquals(0, lord.getEquipmentCount(), "主公杀死忠臣弃全部装备");
        assertEquals(1, lord.getJudgeArea().size(), "奖惩仅弃手牌与装备，判定区不属装备区不动");
        assertTrue(TestSupport.hasCardInDiscard(p, 93011) && TestSupport.hasCardInDiscard(p, 93014));
        assertTrue(p.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.PLAYER_DEATH
                && ev.getTargetSeatId() == loyalist.getSeatId() && "5".equals(ev.getAttributes().get("penaltyDiscard"))));

        // 无伤害来源击杀反贼不摸牌；旧手动求桃路径也正确归因击杀者
        GameEngine legacy = new GameEngine(GameConfig.standard5(2032L));
        legacy.initGame(TestSupport.heroes(5, 4), TestSupport.mixedDeck(100));
        Player lr = legacy.getState().getSeats().stream()
                .filter(pl -> pl.getIdentity() == Identity.REBEL).findFirst().orElseThrow();
        Player lk = legacy.getState().getSeats().stream()
                .filter(pl -> pl.getIdentity() != Identity.REBEL).findFirst().orElseThrow();
        for (Player pl : legacy.getState().getSeats()) {
            pl.getHand().clear();
        }
        M31Support.give(lk, 93021, "杀", Suit.SPADE, 7);
        lr.setHp(1);
        legacy.dealDamage(lr, lk, 5);
        assertTrue(legacy.isDying());
        while (legacy.isDying()) {
            legacy.passPeachInDying();
        }
        assertTrue(lr.isDead());
        assertEquals(4, lk.getHand().size(), "无控制器手动求桃致死路径同样归因 killer 摸 3 张");
        assertNull(e.getState().getWinner(), "胜负未分 winner 为空");
    }

    @Test
    void r3NanmanWanjianTaoyuanWuguUseFixedOrderFromActor() {
        GameEngine e = M31Support.cleanPlayGame(2040L);
        Player actor = e.getState().getCurrentPlayer();
        List<Integer> ringAll = new ArrayList<>();
        for (Player pl : ringFrom(e, actor)) {
            ringAll.add(pl.getSeatId());
        }
        List<Integer> ringOthers = ringAll.stream().filter(sid -> sid != actor.getSeatId()).toList();
        List<Integer> shaAsk = new ArrayList<>();
        List<Integer> shanAsk = new ArrayList<>();
        List<Integer> wuguAsk = new ArrayList<>();
        for (Player pl : e.getState().getSeats()) {
            if (pl != actor) {
                M31Support.give(pl, 94000 + pl.getSeatId() * 2, "杀", Suit.SPADE, 3);
                M31Support.give(pl, 94001 + pl.getSeatId() * 2, "闪", Suit.HEART, 4);
            }
            e.setController(pl.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.SHA && !req.getCandidates().isEmpty()) {
                    shaAsk.add(req.getRequesterSeatId());
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                if (req.getType() == RequestType.SHAN && !req.getCandidates().isEmpty()) {
                    shanAsk.add(req.getRequesterSeatId());
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                if (req.getType() == RequestType.CHOOSE_CARDS
                        && "wugu".equals(req.getContext().get("purpose"))) {
                    wuguAsk.add(req.getRequesterSeatId());
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }

        List<Integer> scrambledOthers = new ArrayList<>(ringOthers);
        Collections.reverse(scrambledOthers);
        Card nm = M31Support.give(actor, 94101, "南蛮入侵", Suit.CLUB, 7);
        e.playCard(nm.getUid(), scrambledOthers);
        assertEquals(ringOthers, targetedOrder(e, nm.getUid()), "南蛮按从使用者起固定座位顺序（排除自己）");
        assertEquals(ringOthers, shaAsk, "南蛮求杀响应顺序严格按固定座位顺序");

        Card wj = M31Support.give(actor, 94102, "万箭齐发", Suit.HEART, 8);
        e.playCard(wj.getUid(), scrambledOthers);
        assertEquals(ringOthers, targetedOrder(e, wj.getUid()), "万箭按固定座位顺序");
        assertEquals(ringOthers, shanAsk, "万箭求闪响应顺序严格按固定座位顺序");

        Card ty = M31Support.give(actor, 94103, "桃园结义", Suit.HEART, 9);
        e.playCard(ty.getUid());
        assertEquals(ringAll, targetedOrder(e, ty.getUid()), "桃园含使用者且使用者排第一，其余按座位顺序");

        Card wg = M31Support.give(actor, 94104, "五谷丰登", Suit.HEART, 10);
        e.playCard(wg.getUid());
        assertEquals(ringAll, targetedOrder(e, wg.getUid()), "五谷含使用者且使用者第一个选牌");
        assertEquals(ringAll, wuguAsk, "五谷选牌 Request 顺序严格等于从使用者起的固定座位顺序");
        assertTrue(e.getResolutionStack().isEmpty());
        assertFalse(e.getState().isGameOver());
    }

    private static List<Integer> targetedOrder(GameEngine e, int cardUid) {
        List<Integer> out = new ArrayList<>();
        e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_TARGETED && ev.getCard() != null
                        && ev.getCard().getUid() == cardUid)
                .forEach(ev -> out.add(ev.getTargetSeatId()));
        return out;
    }
}
