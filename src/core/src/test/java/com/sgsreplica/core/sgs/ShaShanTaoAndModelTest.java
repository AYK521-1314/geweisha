package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShaShanTaoAndModelTest {
    private static Player adjacentTarget(GameEngine e) {
        List<Player> seats = e.getState().getSeats();
        return seats.get((e.getState().getCurrentPlayerIndex() + 1) % seats.size());
    }

    private static void giveWeapon(Player p, int uid, int range) {
        p.equip(Equipment.weapon(new Card(uid, uid, 99, "测试武器", Suit.SPADE, 5), range));
    }

    private static Card findOrAdd(GameEngine e, Player p, String name, Suit suit, int uid) {
        return p.getHand().stream().filter(Card::isSha).findFirst().orElseGet(() -> {
            if ("桃".equals(name)) {
                return TestSupport.addCard(p, uid, name, suit, 5);
            }
            if ("闪".equals(name)) {
                return TestSupport.addCard(p, uid, name, suit, 3);
            }
            return TestSupport.addCard(p, uid, name, suit, 7);
        });
    }

    @Test
    void shaWithoutWeaponAdjacentAllowedByOfficialAttackRange() {
        GameEngine e = TestSupport.newGame(31L);
        TestSupport.advanceToPhase(e, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        findOrAdd(e, actor, "杀", Suit.SPADE, 8001);
        Player far = e.getState().getSeats().stream()
                .filter(p -> p != actor && com.sgsreplica.core.sgs.rule.DistanceRules
                        .seatDistance(e.getState(), actor, p, true, false, 0, 0).dis() > 1)
                .findFirst().orElseThrow();
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> e.useSha(far.getSeatId()));
        assertTrue(ex.getMessage().contains("R08"), "无武器 range=1 对 dis>1 仍拒绝（含 R08 标签）");
        assertEquals(1, com.sgsreplica.core.sgs.rule.DistanceRules
                .seatDistance(e.getState(), actor, adjacentTarget(e), true, false, 0, 0).dis(), "相邻距离为 1");
        // 依官方规则更正：攻击范围不小于距离即可用，无武器 range=1 可杀邻座 dis=1
        e.useSha(adjacentTarget(e).getSeatId());
        assertTrue(e.hasPendingSha(), "依官方规则更正：无武器邻座 dis=1<=range=1 可出杀");
        e.declineShan();
        assertFalse(e.hasPendingSha());
    }

    @Test
    void shaWithWeaponHitsConsumesShaAndLimitsOncePerTurn() {
        GameEngine e = TestSupport.newGame(32L);
        TestSupport.advanceToPhase(e, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Card sha = findOrAdd(e, actor, "杀", Suit.SPADE, 8002);
        giveWeapon(actor, 8801, 2);
        Player target = adjacentTarget(e);
        int hpBefore = target.getHp();

        e.useSha(target.getSeatId());
        assertTrue(e.hasPendingSha());
        assertEquals(1, actor.getTurnFlags().getShaUsed());
        assertThrows(IllegalStateException.class, e::step, "杀响应未结束前禁止推进阶段");
        e.declineShan();

        assertFalse(e.hasPendingSha());
        assertEquals(hpBefore - 1, target.getHp());
        assertTrue(TestSupport.hasCardInDiscard(e, sha.getUid()));
        assertThrows(IllegalStateException.class, () -> e.useSha(target.getSeatId()), "默认每回合限出一次杀");
    }

    @Test
    void shaCancelledByShanResponse() {
        GameEngine e = TestSupport.newGame(33L);
        TestSupport.advanceToPhase(e, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Card sha = findOrAdd(e, actor, "杀", Suit.SPADE, 8003);
        giveWeapon(actor, 8803, 2);
        Player target = adjacentTarget(e);
        Card shan = TestSupport.addCard(target, 8103, "闪", Suit.DIAMOND, 2);
        int hpBefore = target.getHp();

        e.useSha(target.getSeatId());
        e.respondShan();

        assertFalse(e.hasPendingSha());
        assertEquals(hpBefore, target.getHp(), "出闪抵消不掉血");
        assertTrue(TestSupport.hasCardInDiscard(e, sha.getUid()));
        assertTrue(TestSupport.hasCardInDiscard(e, shan.getUid()));
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.CARD_PLAY && ev.getCard() != null
                        && ev.getCard().getUid() == shan.getUid()));
    }

    @Test
    void taoHealsOneAndFullHpRejected() {
        GameEngine e = TestSupport.newGame(34L);
        TestSupport.advanceToPhase(e, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        actor.getHand().clear();
        Card tao = TestSupport.addCard(actor, 8201, "桃", Suit.HEART, 6);
        actor.setHp(actor.getMaxHp() - 1);

        e.useTao();
        assertEquals(actor.getMaxHp(), actor.getHp());
        assertTrue(TestSupport.hasCardInDiscard(e, tao.getUid()));
        assertThrows(IllegalStateException.class, e::useTao, "满血不能吃桃");
    }

    @Test
    void dyingRescuedByPeachAndBlockedFromStepping() {
        GameEngine e = TestSupport.newGame(35L);
        TestSupport.advanceToPhase(e, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        findOrAdd(e, actor, "杀", Suit.SPADE, 8004);
        giveWeapon(actor, 8804, 2);
        Player target = adjacentTarget(e);
        target.setHp(1);

        e.useSha(target.getSeatId());
        e.declineShan();
        assertTrue(e.isDying());
        assertEquals(0, target.getHp());
        assertThrows(IllegalStateException.class, e::step, "濒死求桃未结束不能推进阶段");

        Player responder = e.getState().getSeatById(e.getCurrentPeachResponderSeatId());
        responder.getHand().clear();
        Card tao = TestSupport.addCard(responder, 8202, "桃", Suit.HEART, 8);
        e.respondTaoInDying();

        assertFalse(e.isDying());
        assertFalse(target.isDead());
        assertEquals(1, target.getHp());
        assertTrue(TestSupport.hasCardInDiscard(e, tao.getUid()));
    }

    @Test
    void soleRebelDiesTriggersRebelWipeWin() {
        GameEngine e = new GameEngine(GameConfig.preset4(36L));
        e.initGame(TestSupport.heroes(4, 4), TestSupport.mixedDeck(80));
        Player rebel = e.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.REBEL).findFirst().orElseThrow();

        for (int i = 0; i < 30 && !(e.getState().getPhase() == Phase.PLAY
                && e.getState().getCurrentPlayer() != rebel); i++) {
            if (e.getState().getPhase() == Phase.DISCARD) {
                Player cur = e.getState().getCurrentPlayer();
                while (cur.getHand().size() > cur.getHp()) {
                    e.discard(List.of(cur.getHand().get(0).getUid()));
                }
            }
            e.step();
        }
        assertEquals(Phase.PLAY, e.getState().getPhase());
        Player attacker = e.getState().getCurrentPlayer();
        findOrAdd(e, attacker, "杀", Suit.SPADE, 8005);
        giveWeapon(attacker, 8805, 2);
        rebel.setHp(1);

        e.useSha(rebel.getSeatId());
        e.declineShan();
        assertTrue(e.isDying());
        for (int i = 0; i < 6 && e.isDying(); i++) {
            e.passPeachInDying();
        }

        // M3-1 C3 用户授权更新此胜负断言：官方标准需反贼与内奸全灭才判主忠胜。
        assertTrue(rebel.isDead());
        assertFalse(e.isDying());
        assertFalse(e.getState().isGameOver(), "C3 官方标准：内奸仍存活时仅反贼全灭不立即结束");

        Player traitor = e.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.TRAITOR && !p.isDead()).findFirst().orElseThrow();
        e.dealDamage(traitor, attacker, 20);
        for (int i = 0; i < 10 && e.isDying(); i++) {
            e.passPeachInDying();
        }
        assertTrue(traitor.isDead());
        assertTrue(e.getState().isGameOver());
        assertEquals(Identity.LORD, e.getState().getWinner(), "C3：反贼与内奸全灭且主公存活判主忠胜");
        assertTrue(e.getEventBus().getHistory().stream().anyMatch(ev -> ev.getType() == EventType.GAME_OVER));
    }

    @Test
    void lordDeathVictoryBranchesRebelAndTraitorOnly() {
        // 分支 A：主公阵亡且场上有反贼/忠臣等非内奸角色存活 -> 反贼胜
        GameEngine a = TestSupport.newGame(37L);
        Player lordA = a.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.LORD).findFirst().orElseThrow();
        a.getState().setCurrentPlayerIndex(1);
        a.getState().setPhase(Phase.PLAY);
        Player atkA = a.getState().getCurrentPlayer();
        if (atkA.getSeatId() == lordA.getSeatId()) {
            a.getState().setCurrentPlayerIndex(2);
            atkA = a.getState().getCurrentPlayer();
        }
        findOrAdd(a, atkA, "杀", Suit.SPADE, 8006);
        giveWeapon(atkA, 8806, 5);
        lordA.setHp(1);
        a.useSha(lordA.getSeatId());
        a.declineShan();
        for (int i = 0; i < 8 && a.isDying(); i++) {
            a.passPeachInDying();
        }
        assertTrue(lordA.isDead());
        assertTrue(a.getState().isGameOver());
        assertEquals(Identity.REBEL, a.getState().getWinner());

        // 分支 B：场上仅剩主公与内奸，内奸杀主公 -> 内奸胜
        GameEngine b = TestSupport.newGame(38L);
        Player lordB = b.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.LORD).findFirst().orElseThrow();
        Player traitorB = b.getState().getSeats().stream()
                .filter(p -> p.getIdentity() == Identity.TRAITOR).findFirst().orElseThrow();
        for (Player p : b.getState().getSeats()) {
            if (p != lordB && p != traitorB) {
                p.setDead(true);
            }
        }
        b.getState().setCurrentPlayerIndex(b.getState().getSeats().indexOf(traitorB));
        b.getState().setPhase(Phase.PLAY);
        findOrAdd(b, traitorB, "杀", Suit.SPADE, 8007);
        giveWeapon(traitorB, 8807, 5);
        lordB.setHp(1);
        b.useSha(lordB.getSeatId());
        b.declineShan();
        for (int i = 0; i < 8 && b.isDying(); i++) {
            b.passPeachInDying();
        }
        assertTrue(lordB.isDead());
        assertTrue(b.getState().isGameOver());
        assertEquals(Identity.TRAITOR, b.getState().getWinner());
    }

    @Test
    void equipmentFiveSlotsTreasureAndJudgeAreaIndependent() {
        Player p = new Player(1, 1, new Hero(1, "测试", 4, List.of()), 4);
        assertEquals(0, p.getEquipmentCount());
        assertTrue(p.getEquipment(EquipSlot.TREASURE).isEmpty());

        Card w = new Card(1, 1, 60, "武器", Suit.SPADE, 1);
        Card armor = new Card(2, 2, 61, "防具", Suit.CLUB, 2);
        Card hp = new Card(3, 3, 62, "+1马", Suit.HEART, 3);
        Card hm = new Card(4, 4, 63, "-1马", Suit.DIAMOND, 4);
        Card tr = new Card(5, 5, 64, "宝物测试", Suit.CLUB, 5);
        p.equip(Equipment.weapon(w, 3));
        p.equip(Equipment.simple(armor, EquipSlot.ARMOR));
        p.equip(Equipment.horsePlus(hp));
        p.equip(Equipment.horseMinus(hm));
        p.equip(Equipment.simple(tr, EquipSlot.TREASURE));

        assertEquals(5, p.getEquipmentCount(), "5 个装备槽：武器/防具/+1马/-1马/宝物");
        assertEquals(5, p.getEquipmentSlots().size());
        assertTrue(p.getEquipment(EquipSlot.TREASURE).isPresent());
        assertEquals(3, p.getAttackRange());
        assertEquals(1, p.getAttackDistance());
        assertEquals(1, p.getDefenseDistance());

        p.getJudgeArea().add(Card.of(100, "闪电", Suit.SPADE, 1));
        assertEquals(1, p.getJudgeArea().size());
        assertEquals(5, p.getEquipmentCount(), "judgeArea 绝不算进装备槽");
        assertTrue(p.getEquipmentSlots().values().stream().noneMatch(eq -> eq.getCard().isLightning()));

        assertTrue(p.unequip(EquipSlot.TREASURE).isPresent());
        assertTrue(p.unequip(EquipSlot.TREASURE).isEmpty(), "空宝物槽重复卸下返回 empty");
        assertEquals(4, p.getEquipmentCount());
    }
}
