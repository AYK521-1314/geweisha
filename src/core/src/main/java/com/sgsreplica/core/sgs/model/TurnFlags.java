package com.sgsreplica.core.sgs.model;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 回合级标记：出牌计数（shaUsed/jiuUsed 等）、酒杀伤害加成与阶段跳过标记（skipPhase）。
 *
 * <p>回合开始时清零出牌计数与酒杀加成，不清除已在判定阶段写入的后续阶段跳过标记；
 * skipPhase 在被跳过的阶段消费一次后移除，避免永久跳过后续回合同名阶段。
 */
public final class TurnFlags {
    private int shaUsed;
    private int jiuUsed;
    private int shaDamageBonus;
    private boolean shaUsedOrPlayed;
    private final EnumSet<Phase> skipPhase = EnumSet.noneOf(Phase.class);
    private final Map<Phase, String> skipCauses = new EnumMap<>(Phase.class);

    public void onTurnStart() {
        shaUsed = 0;
        jiuUsed = 0;
        shaDamageBonus = 0;
        shaUsedOrPlayed = false;
    }

    public int getShaUsed() {
        return shaUsed;
    }

    public void setShaUsed(int shaUsed) {
        this.shaUsed = shaUsed;
    }

    /** 本回合内是否已使用或打出过杀（克己判定依据，含决斗/南蛮/借刀中打出杀）。 */
    public boolean isShaUsedOrPlayed() {
        return shaUsedOrPlayed;
    }

    public void setShaUsedOrPlayed(boolean shaUsedOrPlayed) {
        this.shaUsedOrPlayed = shaUsedOrPlayed;
    }

    public int getJiuUsed() {
        return jiuUsed;
    }

    public void setJiuUsed(int jiuUsed) {
        this.jiuUsed = jiuUsed;
    }

    public int getShaDamageBonus() {
        return shaDamageBonus;
    }

    public void setShaDamageBonus(int shaDamageBonus) {
        this.shaDamageBonus = shaDamageBonus;
    }

    /** 取出并清零当前酒杀伤害加成（一张杀结算时消费）。 */
    public int consumeShaDamageBonus() {
        int bonus = shaDamageBonus;
        shaDamageBonus = 0;
        return bonus;
    }

    public void skipPhase(Phase phase) {
        skipPhase(phase, "DEFAULT");
    }

    /** 带跳过来源标记（SHEN_SU/QIAO_BIAN/FANG_QUAN 等），不改变既有跳过消费语义。 */
    public void skipPhase(Phase phase, String cause) {
        skipPhase.add(phase);
        skipCauses.put(phase, cause == null ? "DEFAULT" : cause);
    }

    public String getSkipCause(Phase phase) {
        return skipCauses.getOrDefault(phase, "DEFAULT");
    }

    public boolean isPhaseSkipped(Phase phase) {
        return skipPhase.contains(phase);
    }

    public boolean consumeSkip(Phase phase) {
        boolean removed = skipPhase.remove(phase);
        if (removed) {
            skipCauses.remove(phase);
        }
        return removed;
    }

    public Set<Phase> getSkipPhases() {
        return Set.copyOf(skipPhase);
    }

    public void clearAll() {
        onTurnStart();
        skipPhase.clear();
        skipCauses.clear();
    }
}
