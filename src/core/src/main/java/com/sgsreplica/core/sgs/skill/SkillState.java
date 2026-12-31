package com.sgsreplica.core.sgs.skill;

import java.util.Map;
import java.util.TreeMap;

/**
 * 单个技能绑定实例的可变状态：回合/全局计数、限定技已用标记与觉醒标记（不存随机源，保证可复现）。
 */
public final class SkillState {
    private final Map<String, Integer> counters = new TreeMap<>();
    private boolean limitedUsed;
    private boolean awakened;

    public int getCounter(String key, int defaultValue) {
        return counters.getOrDefault(key, defaultValue);
    }

    public void setCounter(String key, int value) {
        counters.put(key, value);
    }

    public int addCounter(String key, int delta) {
        int next = getCounter(key, 0) + delta;
        counters.put(key, next);
        return next;
    }

    /** 回合切换时清理 "turn:" 前缀的计数器。 */
    public void onTurnStart() {
        counters.keySet().removeIf(k -> k.startsWith("turn:"));
    }

    public boolean isLimitedUsed() {
        return limitedUsed;
    }

    public void setLimitedUsed(boolean limitedUsed) {
        this.limitedUsed = limitedUsed;
    }

    public boolean isAwakened() {
        return awakened;
    }

    public void setAwakened(boolean awakened) {
        this.awakened = awakened;
    }

    public void resetAll() {
        counters.clear();
        limitedUsed = false;
        awakened = false;
    }
}
