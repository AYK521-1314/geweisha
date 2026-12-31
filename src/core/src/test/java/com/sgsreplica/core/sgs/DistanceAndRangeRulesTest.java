package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.SkillCodes;
import com.sgsreplica.core.sgs.model.Weather;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DistanceAndRangeRulesTest {
    private static Player p(int seatId, int actionIndex) {
        return new Player(seatId, actionIndex, new Hero(seatId, "h" + seatId, 4, List.of()), 4);
    }

    @Test
    void r01UsesActionIndexRingShortestGapAndGlobalHook() {
        Player s10 = p(10, 1);
        Player s20 = p(20, 2);
        Player s30 = p(30, 3);
        Player s40 = p(40, 4);
        Player s50 = p(50, 5);
        GameState state = new GameState(List.of(s50, s20, s40, s10, s30), new com.sgsreplica.core.sgs.model.Deck(List.of()));

        assertEquals(2, DistanceRules.getDistance(state, s10, s30));
        assertEquals(1, DistanceRules.getDistance(state, s10, s50), "min(4, alive5-4)=1 取环最短");
        assertEquals(3, DistanceRules.getDistance(state, s10, s50, (a, b, d) -> d + 2), "全局修正钩子最后生效");
    }

    @Test
    void r01HiddenTargetScansFullRingAndNegativeUnclamped() {
        List<Player> ring = List.of(p(1, 1), p(2, 2), p(3, 3), p(4, 4), p(5, 5));
        ring.get(2).setHidden(true);
        // 目标槽位被跳过不 break：扫描满 5 槽只累计 4 个有效座位
        int gap = DistanceRules.getFixSeatGap(ring, 0, 5, 3);
        assertEquals(4, gap);
        // 显式给定 aliveCount=2（口径差）时 min(4, 2-4) = -2，R01 getDistance 本身不夹负
        assertEquals(-2, DistanceRules.getDistance(ring, 0, 3, 5, 2, d -> d));
        assertEquals(8, DistanceRules.getDistance(ring, 0, 3, 5, 2, d -> d + 10));
    }

    @Test
    void r02WeatherAttackDefenseClampAndIgnore() {
        DistanceRules.SeatDistance d1 = DistanceRules.seatDistance(2, 1, 2, true, true, false, 0, 0);
        assertEquals(4, d1.dis());
        assertEquals(4, d1.realDis());

        DistanceRules.SeatDistance d2 = DistanceRules.seatDistance(2, 1, 2, true, false, false, 0, 0);
        assertEquals(3, d2.dis(), "非敌对浓雾不加成");

        DistanceRules.SeatDistance neg = DistanceRules.seatDistance(1, 4, 0, false, false, false, 0, 0);
        assertEquals(-3, neg.realDis());
        assertEquals(1, neg.dis(), "依官方规则更正：对他人距离下限修正为 1，realDis 保留负值");

        DistanceRules.SeatDistance ig = DistanceRules.seatDistance(10, 0, 0, true, true, true, 7, -9);
        assertEquals(7, ig.dis());
        assertEquals(-9, ig.realDis());
    }

    @Test
    void r05PositionRingBoundariesAndSentinel() {
        List<Integer> ring = List.of(10, 20, 30, 40, 50);
        assertEquals(2, DistanceRules.getSeatPositionDistance(ring, 10, 30));
        assertEquals(1, DistanceRules.getSeatPositionDistance(ring, 10, 50));
        assertEquals(0, DistanceRules.getSeatPositionDistance(ring, null, 20));
        assertEquals(0, DistanceRules.getSeatPositionDistance(ring, 10, 10));
        assertEquals(0, DistanceRules.getSeatPositionDistance(List.of(10), 10, 20));
        assertEquals(5, DistanceRules.getSeatPositionDistance(ring, 10, 99), "不在环中返回环长 n");
    }

    @Test
    void r08AttackRangeCoversDistanceAndShiBianFromOtherSeats() {
        // 依官方规则更正：《常用卡牌解释》攻击范围不小于距离即可用 -> dis <= range
        assertTrue(DistanceRules.isInAttackRange(false, List.of(), 1, 1), "依官方规则更正：dis=1 等于 range=1 可攻击");
        assertFalse(DistanceRules.isInAttackRange(false, List.of(), 2, 1), "依官方规则更正：dis=2 大于 range=1 不可攻击");
        assertTrue(DistanceRules.isInAttackRange(false, List.of(), 2, 2), "依官方规则更正：范围 2 武器可攻击 dis=2");
        assertTrue(DistanceRules.isInAttackDistance(0), "近战判据 <=0 含等号");
        assertFalse(DistanceRules.isInAttackDistance(1));

        Player self = p(1, 1);
        Player target = p(2, 2);
        Player v = p(3, 3);
        v.getSkills().add(SkillCodes.SHI_BIAN);
        self.getSkills().add(SkillCodes.SHI_BIAN);
        GameState state = new GameState(List.of(self, target, v), new com.sgsreplica.core.sgs.model.Deck(List.of()));

        // 无 SHI_BIAN 状态时扩展分支不生效：目标配 +1 马后 self 到 target 距离为 2，range 1 -> false
        target.equip(Equipment.horsePlus(new com.sgsreplica.core.sgs.model.Card(96, 96, 20, "+1马",
                com.sgsreplica.core.sgs.model.Suit.HEART, 5)));
        assertFalse(DistanceRules.isInAttackRange(state, self, target, true));
        target.unequip(EquipSlot.HORSE_PLUS);
        assertTrue(DistanceRules.isInAttackRange(state, self, target, true), "依官方规则更正：无马邻座 dis=1<=range=1");
        // v 带有对应状态且配武器 range 3：v 到 target 距离 <= v 的攻击范围 -> 扩展命中 true
        v.getStates().add(SkillCodes.STATE_SHI_BIAN);
        v.equip(Equipment.weapon(new com.sgsreplica.core.sgs.model.Card(99, 99, 60, "刀", com.sgsreplica.core.sgs.model.Suit.SPADE, 5), 3));
        assertTrue(DistanceRules.isInAttackRange(state, self, target, true), "SHI_BIAN 用 v 的距离与 v 的攻击范围判定");

        // 目标座位在环上距离 self 的计算验证：构造 5 座无装备远距离场景
        List<Player> five = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            five.add(p(i, i));
        }
        GameState st5 = new GameState(five, new com.sgsreplica.core.sgs.model.Deck(List.of()));
        assertEquals(1, DistanceRules.seatDistance(st5, five.get(0), five.get(1), true, false, 0, 0).dis());
        // -1 马与 +1 马修正验证
        five.get(0).equip(Equipment.horseMinus(new com.sgsreplica.core.sgs.model.Card(98, 98, 64, "马", com.sgsreplica.core.sgs.model.Suit.HEART, 5)));
        five.get(1).equip(Equipment.horsePlus(new com.sgsreplica.core.sgs.model.Card(97, 97, 64, "马", com.sgsreplica.core.sgs.model.Suit.HEART, 5)));
        assertEquals(1 - 1 + 1, DistanceRules.seatDistance(st5, five.get(0), five.get(1), false, false, 0, 0).realDis());
        assertEquals(Weather.NORMAL, st5.getWeather());
    }
}
