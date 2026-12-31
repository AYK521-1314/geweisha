package com.sgsreplica.core.sgs.flow;

import com.sgsreplica.core.sgs.model.Identity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 对局初始化配置：人数、身份牌堆、初始手牌、主公体力加成、摸牌数、出杀上限与自对局保护阈值。 */
public final class GameConfig {
    private final int playerCount;
    private final List<Identity> identityPreset;
    private final int initialHandSize;
    private final int lordHpBonus;
    private final int drawCount;
    private final int defaultShaLimit;
    private final long seed;
    private final int defaultJiuLimit;
    private final int shunshouMaxDistance;
    private final int bingliangMaxDistance;
    private final int maxRounds;
    private final int maxActionsPerTurn;

    public GameConfig(int playerCount, List<Identity> identityPreset, int initialHandSize,
                      int lordHpBonus, int drawCount, int defaultShaLimit, long seed) {
        this(playerCount, identityPreset, initialHandSize, lordHpBonus, drawCount, defaultShaLimit, seed,
                1, 1, 1, 120, 200);
    }

    public GameConfig(int playerCount, List<Identity> identityPreset, int initialHandSize,
                      int lordHpBonus, int drawCount, int defaultShaLimit, long seed,
                      int defaultJiuLimit, int shunshouMaxDistance, int bingliangMaxDistance,
                      int maxRounds, int maxActionsPerTurn) {
        if (playerCount < 2 || identityPreset.size() != playerCount) {
            throw new IllegalArgumentException("身份列表长度必须等于人数且人数>=2");
        }
        if (initialHandSize < 0 || lordHpBonus < 0 || drawCount < 0 || defaultShaLimit < 0
                || defaultJiuLimit < 0 || shunshouMaxDistance < 0 || bingliangMaxDistance < 0
                || maxRounds < 1 || maxActionsPerTurn < 1) {
            throw new IllegalArgumentException("数值参数非法（负数或保护上限小于1）");
        }
        this.playerCount = playerCount;
        this.identityPreset = Collections.unmodifiableList(new ArrayList<>(identityPreset));
        this.initialHandSize = initialHandSize;
        this.lordHpBonus = lordHpBonus;
        this.drawCount = drawCount;
        this.defaultShaLimit = defaultShaLimit;
        this.seed = seed;
        this.defaultJiuLimit = defaultJiuLimit;
        this.shunshouMaxDistance = shunshouMaxDistance;
        this.bingliangMaxDistance = bingliangMaxDistance;
        this.maxRounds = maxRounds;
        this.maxActionsPerTurn = maxActionsPerTurn;
    }

    /** 默认 5 人标准身份局，种子可指定。 */
    public static GameConfig standard5(long seed) {
        return new GameConfig(5, List.of(Identity.LORD, Identity.LOYALIST, Identity.REBEL,
                Identity.REBEL, Identity.TRAITOR), 4, 1, 2, 1, seed);
    }

    /** 4 人身份局（1 主 1 忠 1 反 1 内）。 */
    public static GameConfig preset4(long seed) {
        return new GameConfig(4, List.of(Identity.LORD, Identity.LOYALIST, Identity.REBEL,
                Identity.TRAITOR), 4, 1, 2, 1, seed);
    }

    /** 返回调整自对局保护上限后的新配置（不可变对象）。 */
    public GameConfig withLimits(int maxRounds, int maxActionsPerTurn) {
        return new GameConfig(playerCount, identityPreset, initialHandSize, lordHpBonus, drawCount,
                defaultShaLimit, seed, defaultJiuLimit, shunshouMaxDistance, bingliangMaxDistance,
                maxRounds, maxActionsPerTurn);
    }

    public int getPlayerCount() {
        return playerCount;
    }

    public List<Identity> getIdentityPreset() {
        return identityPreset;
    }

    public int getInitialHandSize() {
        return initialHandSize;
    }

    public int getLordHpBonus() {
        return lordHpBonus;
    }

    public int getDrawCount() {
        return drawCount;
    }

    public int getDefaultShaLimit() {
        return defaultShaLimit;
    }

    public long getSeed() {
        return seed;
    }

    public int getDefaultJiuLimit() {
        return defaultJiuLimit;
    }

    public int getShunshouMaxDistance() {
        return shunshouMaxDistance;
    }

    public int getBingliangMaxDistance() {
        return bingliangMaxDistance;
    }

    public int getMaxRounds() {
        return maxRounds;
    }

    public int getMaxActionsPerTurn() {
        return maxActionsPerTurn;
    }
}
