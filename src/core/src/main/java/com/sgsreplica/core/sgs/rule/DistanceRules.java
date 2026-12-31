package com.sgsreplica.core.sgs.rule;

import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.SkillCodes;

import java.util.ArrayList;
import java.util.List;

/**
 * 距离与攻击范围规则：R01/R02/R05 基础公式 + 依官方《常用卡牌解释》更正的 1 基距离下限与攻击范围闭区间。
 */
public final class DistanceRules {
    /** R01 全局距离修正钩子（getGlobalEffectBaseDistance）。 */
    @FunctionalInterface
    public interface GlobalDistanceHook {
        int apply(Player from, Player to, int dis);
    }

    /** R02 双返回值 (dis, realDis)。 */
    public record SeatDistance(int dis, int realDis) {
    }

    private DistanceRules() {
    }

    /**
     * R01 getFixSeatGap：从 startPos（起始玩家在按 actionIndex 排序的槽环中的位置）的下一槽起扫至多 seatCnt 个槽。
     */
    public static int getFixSeatGap(List<Player> ringByActionIndex, int startPos, int seatCnt, int seat2Id) {
        if (seatCnt <= 0) {
            return 0;
        }
        int dis = 0;
        for (int step = 1; step <= seatCnt; step++) {
            Player st = ringByActionIndex.get(Math.floorMod(startPos + step, seatCnt));
            if (st != null && st.isSlotActive()) {
                dis++;
                if (st.getSeatId() == seat2Id) {
                    break;
                }
            }
        }
        return dis;
    }

    /** R01 纯函数完整链：fixSeatGap -> min(dis, aliveCount - dis) -> globalHook（getDistance 本身不夹紧）。 */
    public static int getDistance(List<Player> ringByActionIndex, int startPos, int seat2Id,
                                  int seatCnt, int aliveCount,
                                  java.util.function.IntUnaryOperator globalHook) {
        int dis = getFixSeatGap(ringByActionIndex, startPos, seatCnt, seat2Id);
        int adjusted = Math.min(dis, aliveCount - dis);
        java.util.function.IntUnaryOperator effectiveHook = globalHook != null ? globalHook : d -> d;
        return effectiveHook.applyAsInt(adjusted);
    }

    /** R01 GameState 重载：按玩家 actionIndex 构造槽环并定位 seat1 的位置。 */
    public static int getDistance(GameState state, Player seat1, Player seat2) {
        return getDistance(state, seat1, seat2, (from, to, d) -> d);
    }

    public static int getDistance(GameState state, Player seat1, Player seat2, GlobalDistanceHook hook) {
        List<Player> ring = ringByActionIndex(state);
        int startPos = -1;
        for (int i = 0; i < ring.size(); i++) {
            if (ring.get(i) != null && ring.get(i).getSeatId() == seat1.getSeatId()) {
                startPos = i;
                break;
            }
        }
        if (startPos < 0) {
            return 0;
        }
        int dis = getFixSeatGap(ring, startPos, ring.size(), seat2.getSeatId());
        int adjusted = Math.min(dis, state.getAliveCount() - dis);
        return hook.apply(seat1, seat2, adjusted);
    }

    /** 按 actionIndex 升序生成槽环（与座位号 seatId 顺序解耦）。 */
    public static List<Player> ringByActionIndex(GameState state) {
        List<Player> sorted = new ArrayList<>(state.getSeats());
        sorted.sort(java.util.Comparator.comparingInt(Player::getActionIndex));
        return sorted;
    }

    /** R02 纯函数：ignoreState 直接返回覆盖值；否则计算攻防/天气并夹紧 dis。 */
    public static SeatDistance seatDistance(int baseDis, int attackDis, int defenseDis,
                                            boolean heavyFog, boolean enemyInActivity,
                                            boolean ignoreState, int ignoreDistance, int ignoreReal) {
        if (ignoreState) {
            return new SeatDistance(ignoreDistance, ignoreReal);
        }
        int dis = baseDis - attackDis + defenseDis + ((heavyFog && enemyInActivity) ? 1 : 0);
        // 依官方规则更正：装备坐骑后距离修正小于 1 者修正为 1（对他人 1 基距离下限为 1）
        return new SeatDistance(Math.max(dis, 1), dis);
    }

    /** R02 GameState 重载：使用 R01 距离、装备修正与天气；敌对关系通过参数注入。 */
    public static SeatDistance seatDistance(GameState state, Player self, Player target,
                                            boolean enemyInActivity, boolean ignoreState,
                                            int ignoreDistance, int ignoreReal) {
        int base = getDistance(state, self, target);
        SeatDistance sd = seatDistance(base, self.getAttackDistance(), target.getDefenseDistance(),
                state.getWeather() == com.sgsreplica.core.sgs.model.Weather.GWT_HEAVY_FOG,
                enemyInActivity, ignoreState, ignoreDistance, ignoreReal);
        if (!ignoreState && state.getRuleHooks() != null) {
            int adjusted = state.getRuleHooks().adjustSeatDistance(self, target, sd.dis());
            int floor = self.getSeatId() == target.getSeatId() ? 0 : 1;
            return new SeatDistance(Math.max(adjusted, floor), sd.realDis());
        }
        if (!ignoreState && self.getSeatId() == target.getSeatId()) {
            return new SeatDistance(Math.max(sd.realDis(), 0), sd.realDis());
        }
        return sd;
    }

    /** R05 非隐藏位置环最短下标距离。 */
    public static int getSeatPositionDistance(List<Integer> ringSeatIds, Integer seat1Id, Integer seat2Id) {
        if (seat1Id == null || seat2Id == null || seat1Id.equals(seat2Id)) {
            return 0;
        }
        int n = ringSeatIds.size();
        if (n <= 1) {
            return 0;
        }
        int i1 = ringSeatIds.indexOf(seat1Id);
        int i2 = ringSeatIds.indexOf(seat2Id);
        if (i1 < 0 || i2 < 0) {
            return n;
        }
        int d = Math.abs((i1 + 1) - (i2 + 1));
        return Math.min(d, n - d);
    }

    /** 依官方规则更正（攻击范围不小于距离即可用）：dis <= attackRange；SHI_BIAN 扩展分支同理。 */
    public static boolean isInAttackRange(boolean selfHasShiBian, List<Boolean> specialVHits,
                                          int selfDistance, int selfAttackRange) {
        if (selfHasShiBian && specialVHits != null && specialVHits.contains(Boolean.TRUE)) {
            return true;
        }
        return selfDistance <= selfAttackRange;
    }

    /**
     * 依官方规则更正的 GameState 重载：1 基距离下 dis <= range（对应 Lua 0 基 getSeatDistance < getAttackRange），
     * 保留 SHI_BIAN 扩展（取 v 到目标 seat 的距离与 v 的攻击范围，同样按 <= 判定）。
     */
    public static boolean isInAttackRange(GameState state, Player self, Player target, boolean enemyToTarget) {
        int selfDis = seatDistance(state, self, target, enemyToTarget, false, 0, 0).dis();
        int selfRange = state.getRuleHooks() != null
                ? state.getRuleHooks().adjustAttackRange(self, self.getAttackRange()) : self.getAttackRange();
        List<Boolean> specialHits = new ArrayList<>();
        if (self.hasSkill(SkillCodes.SHI_BIAN)) {
            for (Player v : state.getCanUseSeats()) {
                if (v.getSeatId() == self.getSeatId() || v.getSeatId() == target.getSeatId()) {
                    continue;
                }
                if (!v.hasState(SkillCodes.STATE_SHI_BIAN)) {
                    continue;
                }
                int vDis = seatDistance(state, v, target, enemyToTarget, false, 0, 0).dis();
                int vRange = state.getRuleHooks() != null
                        ? state.getRuleHooks().adjustAttackRange(v, v.getAttackRange()) : v.getAttackRange();
                specialHits.add(vDis <= vRange);
            }
        }
        return isInAttackRange(self.hasSkill(SkillCodes.SHI_BIAN), specialHits, selfDis, selfRange);
    }

    /** Lua 0 基近战判据原值 <=0（等价于本引擎 1 基距离 dis <= 1）。 */
    public static boolean isInAttackDistance(int seatDistance) {
        return seatDistance <= 0;
    }
}
