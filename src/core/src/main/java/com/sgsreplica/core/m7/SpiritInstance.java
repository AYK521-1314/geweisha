package com.sgsreplica.core.m7;

import java.util.Map;
import java.util.TreeMap;

/**
 * 将灵实例：品质由基础评级 + 是否已解锁第二输出技能（+A 攻心类）+ 是否已解锁聚宝盆二阶技能（+S 灵猎类）
 * 按客户端 JiangLingItemCfgData.lua:225-254 getNewGrade 原逻辑实时计算。
 */
public final class SpiritInstance {
    public final int uid;
    public int baseId;
    public char baseRate;
    public int level = 1;
    public int exp;
    public int star;
    public boolean gameSkillExtra;
    public boolean cornSkillExtra;
    /** 装备槽：1 武器 / 2 防具 / 3 宝物 -> 装备 equipUid（0 为空）。 */
    public final Map<Integer, Integer> equipSlots = new TreeMap<>();

    public SpiritInstance(int uid, int baseId, char baseRate) {
        this.uid = uid;
        this.baseId = baseId;
        this.baseRate = Character.toUpperCase(baseRate);
    }

    public SpiritQuality quality() {
        if (baseRate == 'A') {
            return gameSkillExtra ? SpiritQuality.AA : SpiritQuality.A;
        }
        if (baseRate == 'S') {
            if (gameSkillExtra && cornSkillExtra) return SpiritQuality.SSA;
            if (cornSkillExtra) return SpiritQuality.SS;
            if (gameSkillExtra) return SpiritQuality.SA;
            return SpiritQuality.S;
        }
        return SpiritQuality.forBaseRate(baseRate);
    }

    /** 拥有 S 级将灵（含 S 复合品质）解锁装备功能判定。 */
    public boolean isSingleOrCompositeS() {
        return baseRate == 'S' && quality().code >= SpiritQuality.S.code;
    }

    public String toRecord() {
        return uid + "," + baseId + "," + baseRate + "," + level + "," + exp + "," + star + ","
                + (gameSkillExtra ? 1 : 0) + "," + (cornSkillExtra ? 1 : 0) + ","
                + slot(1) + "/" + slot(2) + "/" + slot(3);
    }

    public static SpiritInstance fromRecord(String raw) {
        String[] p = raw.split(",");
        SpiritInstance s = new SpiritInstance(Integer.parseInt(p[0]), Integer.parseInt(p[1]), p[2].charAt(0));
        s.level = Integer.parseInt(p[3]);
        s.exp = Integer.parseInt(p[4]);
        s.star = Integer.parseInt(p[5]);
        s.gameSkillExtra = "1".equals(p[6]);
        s.cornSkillExtra = "1".equals(p[7]);
        if (p.length > 8) {
            String[] slots = p[8].split("/");
            for (int i = 0; i < 3 && i < slots.length; i++) {
                int v = Integer.parseInt(slots[i]);
                if (v != 0) s.equipSlots.put(i + 1, v);
            }
        }
        return s;
    }

    public int slot(int slotId) {
        return equipSlots.getOrDefault(slotId, 0);
    }

    public String traceString() {
        return toRecord();
    }
}
