package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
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
import com.sgsreplica.core.sgs.rule.TrickRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-1 回修二轮：C1 闪电无懈传递与跳家、C2 酒自救次数与独立性、C3 借刀、C4 乐不思蜀对主公及附带核对。 */
class OfficialRuleFix2M31Test {

    @Test
    void lightningCancelledByWuxieMovesToNextJudgeAreaNotDiscard() {
        GameEngine e = M31Support.cleanStackGame(3101L, Phase.JUDGE);
        Player owner = e.getState().getCurrentPlayer();
        int ownerIdx = e.getState().getCurrentPlayerIndex();
        int n = e.getState().getSeats().size();
        Player nextSeat = e.getState().getSeats().get((ownerIdx + 1) % n);
        Player wuxieSeat = e.getState().getSeats().get((ownerIdx + 2) % n);
        Card lightning = Card.of(91001, "闪电", Suit.SPADE, 1);
        owner.getJudgeArea().add(lightning);
        TestSupport.addCard(wuxieSeat, 91002, "无懈可击", Suit.SPADE, 11);
        M31Support.setJudgeTop(e, Suit.SPADE, 5);
        e.setController(wuxieSeat.getSeatId(), (st, req) -> req.getType() == RequestType.NULLIFICATION
                ? RequestDecision.ofCard(91002) : RequestDecision.pass());

        e.step();

        assertTrue(owner.getJudgeArea().isEmpty(), "闪电已被无懈结算离开原持有者判定区");
        assertTrue(nextSeat.getJudgeArea().stream().anyMatch(c -> c.getUid() == 91001),
                "C1：闪电被无懈后直接移到下家判定区");
        assertFalse(TestSupport.hasCardInDiscard(e, 91001), "C1：被无懈的闪电绝不弃置到弃牌堆");
        assertTrue(TestSupport.hasCardInDiscard(e, 91002), "无懈可击本身仍入弃牌堆");
        assertEquals(0, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count(), "被无懈抵消不翻开判定牌");
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.CARD_CANCELLED
                        && "pass_lightning".equals(ev.getAttributes().get("disposition"))));
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.JUDGE_CARD_TRANSFER
                        && ev.getTargetSeatId() == nextSeat.getSeatId()));

        // 对照：乐不思蜀与兵粮寸断被无懈后进入弃牌堆，不移到下家
        for (String delayedName : List.of("乐不思蜀", "兵粮寸断")) {
            GameEngine t = M31Support.cleanStackGame(3110L + delayedName.length(), Phase.JUDGE);
            Player towner = t.getState().getCurrentPlayer();
            Player wb = t.getState().getSeats().get(1);
            Card dc = TestSupport.addCard(towner, 91200 + delayedName.length(), delayedName, Suit.CLUB, 6);
            towner.getHand().remove(dc);
            towner.getJudgeArea().add(dc);
            TestSupport.addCard(wb, 91250 + delayedName.length(), "无懈可击", Suit.HEART, 1);
            int wuid = 91250 + delayedName.length();
            t.setController(wb.getSeatId(), (st, req) -> req.getType() == RequestType.NULLIFICATION
                    ? RequestDecision.ofCard(wuid) : RequestDecision.pass());
            t.step();
            assertTrue(TestSupport.hasCardInDiscard(t, dc.getUid()), delayedName + "被无懈后进入弃牌堆");
            assertTrue(t.getState().getSeats().stream().noneMatch(p -> p.getJudgeArea().contains(dc)));
        }
    }

    @Test
    void lightningNextSeatAlreadyHasLightningSkipsToFurtherSeat() {
        // 场景 A：判定未中传递，紧邻下家判定区已有闪电 -> 跳到再下一家
        GameEngine a = M31Support.cleanStackGame(3102L, Phase.JUDGE);
        Player owner = a.getState().getCurrentPlayer();
        int ownerIdx = a.getState().getCurrentPlayerIndex();
        int n = a.getState().getSeats().size();
        Player s1 = a.getState().getSeats().get((ownerIdx + 1) % n);
        Player s2 = a.getState().getSeats().get((ownerIdx + 2) % n);
        owner.getJudgeArea().add(Card.of(92000, "闪电", Suit.SPADE, 1));
        s1.getJudgeArea().add(Card.of(92001, "闪电", Suit.HEART, 12));
        M31Support.setJudgeTop(a, Suit.HEART, 5);
        a.step();
        assertTrue(owner.getJudgeArea().isEmpty());
        assertEquals(1, s1.getJudgeArea().size(), "紧邻下家已有闪电不得再放入第二张");
        assertTrue(s2.getJudgeArea().stream().anyMatch(c -> c.getUid() == 92000),
                "C1：下家已有闪电时跳家传给再下一家");
        assertFalse(TestSupport.hasCardInDiscard(a, 92000));

        // 场景 B：闪电被无懈后传递，且出无懈的下一家判定区已有闪电 -> 仍跳过该家传给再下一家
        GameEngine b = M31Support.cleanStackGame(3103L, Phase.JUDGE);
        Player bOwner = b.getState().getCurrentPlayer();
        int bIdx = b.getState().getCurrentPlayerIndex();
        Player bs1 = b.getState().getSeats().get((bIdx + 1) % n);
        Player bs2 = b.getState().getSeats().get((bIdx + 2) % n);
        bOwner.getJudgeArea().add(Card.of(92100, "闪电", Suit.SPADE, 1));
        bs1.getJudgeArea().add(Card.of(92101, "闪电", Suit.DIAMOND, 4));
        TestSupport.addCard(bs1, 92102, "无懈可击", Suit.CLUB, 11);
        b.setController(bs1.getSeatId(), (st, req) -> req.getType() == RequestType.NULLIFICATION
                ? RequestDecision.ofCard(92102) : RequestDecision.pass());
        b.step();
        assertEquals(1, bs1.getJudgeArea().size(), "已持有闪电的下家即使出了无懈也不接收第二张闪电");
        assertTrue(bs2.getJudgeArea().stream().anyMatch(c -> c.getUid() == 92100),
                "被无懈的闪电遇到下家已有闪电同样跳家");
        assertFalse(TestSupport.hasCardInDiscard(b, 92100));
        assertTrue(TestSupport.hasCardInDiscard(b, 92102));
    }

    @Test
    void dyingJiuAllowsConsecutiveMultipleCardsWithoutJiuUsedLimit() {
        GameEngine e = M31Support.cleanPlayGame(3201L);
        Player victim = e.getState().getCurrentPlayer();
        victim.setHp(2);
        TestSupport.addCard(victim, 93001, "酒", Suit.SPADE, 3);
        TestSupport.addCard(victim, 93002, "酒", Suit.DIAMOND, 9);
        TestSupport.addCard(victim, 93003, "酒", Suit.CLUB, 3);
        TestSupport.addCard(victim, 93004, "桃", Suit.HEART, 5);
        List<Integer> peachAskOrder = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() != RequestType.PEACH) {
                    return RequestDecision.pass();
                }
                peachAskOrder.add(req.getRequesterSeatId());
                if (req.getRequesterSeatId() != victim.getSeatId()) {
                    return RequestDecision.pass();
                }
                return req.getCandidates().stream().filter(Card::isJiu).findFirst()
                        .or(() -> req.getCandidates().stream().findFirst())
                        .map(c -> RequestDecision.ofCard(c.getUid())).orElse(RequestDecision.pass());
            });
        }
        // 体力 2 受 5 点伤害到 -3，需要连续 3 张酒 + 1 张桃共 4 次回复才能救回 1
        e.dealDamage(victim, null, 5, "normal", null);
        assertFalse(victim.isDead());
        assertEquals(1, victim.getHp(), "HP -3 连续自救 3 酒 1 桃后恢复到 1");
        assertEquals(List.of(victim.getSeatId(), victim.getSeatId(), victim.getSeatId(), victim.getSeatId()),
                peachAskOrder.subList(0, 4), "同一自救者在 HP 回到正值前连续被询问，不被其他座位打断");
        assertEquals(3, countDyingPlay(e, "dying_jiu"), "濒死酒自救不受每回合限 1 次限制");
        assertEquals(1, countDyingPlay(e, "dying_peach"));
        assertEquals(0, victim.getTurnFlags().getJiuUsed(), "濒死自救酒不累加出牌阶段 jiuUsed");
        assertEquals(0, victim.getTurnFlags().getShaDamageBonus(), "濒死自救酒不赋予杀伤害加成");
        for (int uid = 93001; uid <= 93004; uid++) {
            assertTrue(TestSupport.hasCardInDiscard(e, uid));
        }
    }

    @Test
    void dyingJiuIndependentFromPlayPhaseJiuBothDirections() {
        // 方向 A：本回合出牌阶段已用酒（jiuUsed=1）后濒死，仍可自救酒且保留出牌酒加成
        GameEngine a = M31Support.cleanPlayGame(3211L);
        Player cur = a.getState().getCurrentPlayer();
        cur.setHp(2);
        for (Player p : a.getState().getSeats()) {
            a.setController(p.getSeatId(), (st, req) -> req.getType() == RequestType.PEACH
                    && req.getRequesterSeatId() == cur.getSeatId()
                    ? RequestDecision.ofCard(93102) : RequestDecision.pass());
        }
        TestSupport.addCard(cur, 93101, "酒", Suit.DIAMOND, 9);
        TestSupport.addCard(cur, 93102, "酒", Suit.SPADE, 9);
        a.playCard(93101);
        assertEquals(1, cur.getTurnFlags().getJiuUsed());
        assertEquals(1, cur.getTurnFlags().getShaDamageBonus());
        a.dealDamage(cur, null, 2, "normal", null);
        assertFalse(cur.isDead());
        assertEquals(1, cur.getHp(), "出牌酒已用 1 次（jiuUsed=1）后，濒死自救酒仍可使用");
        assertEquals(1, cur.getTurnFlags().getJiuUsed(), "濒死自救不改变出牌酒 jiuUsed 计数");
        assertEquals(1, cur.getTurnFlags().getShaDamageBonus(), "濒死自救酒不覆盖也不清除出牌酒杀加成");
        Player targetA = adjacentInRange(a, cur);
        int hpA = targetA.getHp();
        TestSupport.addCard(cur, 93103, "杀", Suit.SPADE, 7);
        a.playCard(93103, List.of(targetA.getSeatId()));
        assertEquals(hpA - 2, targetA.getHp(), "救活后出牌阶段酒的杀伤害加成仍生效（2 点伤害）");

        // 方向 B：先濒死自救酒，再回到出牌阶段仍可再用 1 次酒并酒杀
        GameEngine b = M31Support.cleanPlayGame(3212L);
        Player cb = b.getState().getCurrentPlayer();
        cb.setHp(2);
        for (Player p : b.getState().getSeats()) {
            b.setController(p.getSeatId(), (st, req) -> req.getType() == RequestType.PEACH
                    && req.getRequesterSeatId() == cb.getSeatId()
                    ? RequestDecision.ofCard(93151) : RequestDecision.pass());
        }
        TestSupport.addCard(cb, 93151, "酒", Suit.SPADE, 3);
        TestSupport.addCard(cb, 93152, "酒", Suit.CLUB, 9);
        TestSupport.addCard(cb, 93153, "杀", Suit.SPADE, 8);
        b.dealDamage(cb, null, 2, "normal", null);
        assertFalse(cb.isDead());
        assertEquals(1, cb.getHp());
        assertEquals(0, cb.getTurnFlags().getJiuUsed(), "自救酒不占出牌酒次数");
        assertEquals(0, cb.getTurnFlags().getShaDamageBonus(), "自救酒不产生杀伤害加成");
        for (Player p : b.getState().getSeats()) {
            b.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        b.playCard(93152);
        assertEquals(1, cb.getTurnFlags().getJiuUsed(), "救活后本回合仍可出牌阶段使用酒");
        Player targetB = adjacentInRange(b, cb);
        int hpB = targetB.getHp();
        b.playCard(93153, List.of(targetB.getSeatId()));
        assertEquals(hpB - 2, targetB.getHp(), "救活后酒杀仍造成 1+1=2 伤害");
    }

    @Test
    void jieDaoSecondTargetCanBeBorrowerSelfAndShaUsedUntouched() {
        GameEngine e = M31Support.cleanPlayGame(3301L);
        Player borrower = e.getState().getCurrentPlayer();
        int bIdx = e.getState().getCurrentPlayerIndex();
        int n = e.getState().getSeats().size();
        Player holder = e.getState().getSeats().get((bIdx + 1) % n);
        assertTrue(DistanceRules.isInAttackRange(e.getState(), holder, borrower, true),
                "借刀 A 持刀者对次目标 B=使用者自己在攻击范围内");
        holder.equip(Equipment.weapon(new Card(94000, 94000, 25, "青釭剑", Suit.SPADE, 6, 3, 0, false, null), 2));
        TestSupport.addCard(holder, 94001, "杀", Suit.CLUB, 8);
        TestSupport.addCard(borrower, 94002, "闪", Suit.HEART, 2);
        Card jd = TestSupport.addCard(borrower, 94003, "借刀杀人", Suit.CLUB, 12);
        // 预置双方出杀计数为 1（即便已到上限也不影响借刀出杀，且借刀后计数不变）
        holder.getTurnFlags().setShaUsed(1);
        borrower.getTurnFlags().setShaUsed(1);
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == RequestType.SHA && req.getRequesterSeatId() == holder.getSeatId()) {
                    return RequestDecision.ofCard(94001);
                }
                if (req.getType() == RequestType.SHAN && req.getRequesterSeatId() == borrower.getSeatId()) {
                    return RequestDecision.ofCard(94002);
                }
                return RequestDecision.pass();
            });
        }
        int borrowerHp = borrower.getHp();
        e.playCard(jd.getUid(), List.of(holder.getSeatId(), borrower.getSeatId()));
        assertEquals(borrowerHp, borrower.getHp(), "B=使用者自己受到 A 的杀后出闪成功抵消");
        assertTrue(TestSupport.hasCardInDiscard(e, 94001) && TestSupport.hasCardInDiscard(e, 94002));
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.CARD_PLAY
                        && "jiedao".equals(ev.getAttributes().get("respond"))
                        && ev.getActorSeatId() == holder.getSeatId()
                        && ev.getTargetSeatId() == borrower.getSeatId()), "A 出杀打 B=使用者自己");
        assertEquals(1, holder.getTurnFlags().getShaUsed(), "借刀出的杀不累加 A 的 shaUsed");
        assertEquals(1, borrower.getTurnFlags().getShaUsed());
        assertTrue(holder.getEquipment(EquipSlot.WEAPON).isPresent());

        // 反向边界仍拒绝：B=A（持刀者打自己）与 A=使用者自己
        assertThrows(IllegalArgumentException.class,
                () -> e.playCard(TestSupport.addCard(borrower, 94004, "借刀杀人", Suit.CLUB, 13).getUid(),
                        List.of(holder.getSeatId(), holder.getSeatId())));
        borrower.equip(Equipment.weapon(Card.of(94005, "诸葛连弩", Suit.DIAMOND, 1), 1));
        assertThrows(IllegalArgumentException.class,
                () -> e.playCard(94004, List.of(borrower.getSeatId(), holder.getSeatId())),
                "首目标 A 仍必须为除使用者外的其他角色");
    }

    @Test
    void lebuCanTargetLordPerCurrentDatapackSpell15() {
        GameEngine e = M31Support.cleanPlayGame(3401L);
        int lordIdx = -1;
        int actorIdx = -1;
        List<Player> seats = e.getState().getSeats();
        for (int i = 0; i < seats.size(); i++) {
            if (seats.get(i).getIdentity() == Identity.LORD) {
                lordIdx = i;
            } else if (actorIdx < 0) {
                actorIdx = i;
            }
        }
        assertTrue(lordIdx >= 0 && actorIdx >= 0 && lordIdx != actorIdx);
        e.getState().setCurrentPlayerIndex(actorIdx);
        Player actor = e.getState().getCurrentPlayer();
        Player lord = seats.get(lordIdx);
        for (Player p : seats) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        Card lebu = TestSupport.addCard(actor, 95001, "乐不思蜀", Suit.CLUB, 6);
        e.playCard(lebu.getUid(), List.of(lord.getSeatId()));
        assertTrue(lord.getJudgeArea().stream().anyMatch(c -> c.getUid() == 95001),
                "依当前 datapack SpellId=15 Desc/DescDetail“对一名其他角色使用”：乐不思蜀可对主公使用");
        assertTrue(actor.getJudgeArea().isEmpty());

        Card dup = TestSupport.addCard(actor, 95002, "乐不思蜀", Suit.SPADE, 6);
        assertThrows(IllegalStateException.class, () -> e.playCard(dup.getUid(), List.of(lord.getSeatId())),
                "主公判定区已有乐不思蜀时拒绝重复放置");
        assertThrows(IllegalArgumentException.class, () -> e.playCard(dup.getUid(), List.of(actor.getSeatId())),
                "乐不思蜀仍不可对自己使用（LeBuSiShu.lua targetCanBeSelf=false）");
    }

    @Test
    void peachPlayPhaseSelfOnlyAndFullHpForbidden() {
        GameEngine e = M31Support.cleanPlayGame(3501L);
        Player actor = e.getState().getCurrentPlayer();
        actor.setHp(actor.getMaxHp());
        Card tao = TestSupport.addCard(actor, 96001, "桃", Suit.HEART, 7);
        Player other = e.getState().getSeats().stream().filter(p -> p != actor).findFirst().orElseThrow();
        assertThrows(IllegalStateException.class, () -> e.playCard(tao.getUid(), List.of(actor.getSeatId())),
                "满血时出牌阶段桃不可用");
        assertTrue(actor.getHand().contains(tao));
        assertThrows(IllegalArgumentException.class, () -> e.playCard(tao.getUid(), List.of(other.getSeatId())),
                "出牌阶段桃只能对自己使用");
        actor.setHp(actor.getMaxHp() - 1);
        e.playCard(tao.getUid(), List.of(actor.getSeatId()));
        assertEquals(actor.getMaxHp(), actor.getHp(), "受伤后对自己吃桃回 1 体力");
    }

    @Test
    void jiuBonusDoesNotAffectDuelOrAoeAndKillingTraitorHasNoReward() {
        GameEngine e = M31Support.cleanPlayGame(3511L);
        Player actor = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeats().stream().filter(p -> p != actor).findFirst().orElseThrow();
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        TestSupport.addCard(actor, 96101, "酒", Suit.DIAMOND, 9);
        TestSupport.addCard(actor, 96102, "决斗", Suit.CLUB, 1);
        TestSupport.addCard(actor, 96103, "南蛮入侵", Suit.SPADE, 7);
        TestSupport.addCard(actor, 96104, "万箭齐发", Suit.HEART, 1);
        e.playCard(96101);
        assertEquals(1, actor.getTurnFlags().getShaDamageBonus());
        int hp0 = target.getHp();
        e.playCard(96102, List.of(target.getSeatId()));
        assertEquals(hp0 - 1, target.getHp(), "酒加成不影响决斗伤害（仍 1 点）");
        e.playCard(96103, List.of(target.getSeatId()));
        assertEquals(hp0 - 2, target.getHp(), "酒加成不影响南蛮入侵伤害（仍 1 点）");
        e.playCard(96104, List.of(target.getSeatId()));
        assertEquals(hp0 - 3, target.getHp(), "酒加成不影响万箭齐发伤害（仍 1 点）");
        assertEquals(1, actor.getTurnFlags().getShaDamageBonus(), "酒杀加成未被决斗/南蛮/万箭消耗");

        // 杀死内奸无奖惩：既不摸 3 张牌，主公杀内奸也不触发弃全部手牌装备
        GameEngine v = M31Support.cleanPlayGame(3521L);
        Player lord = v.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.LORD).findFirst().orElseThrow();
        Player traitor = v.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.TRAITOR).findFirst().orElseThrow();
        for (int i = 0; i < 3; i++) {
            TestSupport.addCard(lord, 96200 + i, "杀", Suit.SPADE, i + 1);
        }
        Card sword = Card.of(96210, "青釭剑", Suit.SPADE, 6);
        lord.equip(Equipment.weapon(sword, 2));
        int handBefore = lord.getHand().size();
        v.killPlayer(traitor, lord.getSeatId());
        assertTrue(traitor.isDead());
        assertEquals(handBefore, lord.getHand().size(), "杀死内奸不摸 3 张奖励牌");
        assertTrue(lord.getEquipment(EquipSlot.WEAPON).isPresent(),
                "主公杀死内奸不触发杀忠臣惩罚");
        assertEquals(handBefore, lord.getHand().size());

        GameEngine v2 = M31Support.cleanPlayGame(3522L);
        Player loyal = v2.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.LOYALIST).findFirst().orElseThrow();
        Player traitor2 = v2.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.TRAITOR).findFirst().orElseThrow();
        TestSupport.addCard(loyal, 96220, "桃", Suit.HEART, 8);
        int loyalHand = loyal.getHand().size();
        v2.killPlayer(traitor2, loyal.getSeatId());
        assertEquals(loyalHand, loyal.getHand().size(), "任意身份杀死内奸均无摸牌奖惩");
    }

    @Test
    void weaponRangeTableMatchesSpellDescForAllStandardWeapons() {
        String[] names = {"诸葛连弩", "雌雄双股剑", "青釭剑", "青龙偃月刀", "丈八蛇矛",
                "贯石斧", "方天画戟", "麒麟弓", "寒冰剑"};
        int[] spellIds = {23, 24, 25, 26, 27, 28, 29, 30, 201};
        int[] ranges = {1, 2, 2, 3, 3, 3, 4, 5, 2};
        for (int i = 0; i < names.length; i++) {
            Card c = Card.of(97000 + spellIds[i], names[i], Suit.SPADE, 5);
            assertEquals(spellIds[i], c.getSpellId(), names[i] + " Card.of SpellId");
            assertEquals(EquipSlot.WEAPON, c.equipSlotOrNull(), names[i] + " Card.of 武器槽");
            assertEquals(ranges[i], TrickRules.weaponRangeOf(c), names[i] + " 攻击范围（spell_desc Desc）");
            assertEquals(ranges[i], TrickRules.toEquipment(c).getAttackRange(), names[i] + " toEquipment 范围");
        }
    }

    private static long countDyingPlay(GameEngine e, String kind) {
        return e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_PLAY
                        && kind.equals(ev.getAttributes().get("respond"))).count();
    }

    private static Player adjacentInRange(GameEngine e, Player cur) {
        return e.getState().getSeats().stream()
                .filter(p -> p != cur && DistanceRules.isInAttackRange(e.getState(), cur, p, true))
                .findFirst().orElseThrow();
    }
}
