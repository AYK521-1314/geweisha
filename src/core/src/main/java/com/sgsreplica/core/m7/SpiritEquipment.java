package com.sgsreplica.core.m7;

import java.util.ArrayList;
import java.util.List;

/** 将灵装备：3 类型（武器/防具/宝物）、4 品质（普通/稀有/史诗/传说）、基础属性 + 随机附加属性、唯一归属。 */
public final class SpiritEquipment {
    public final int equipUid;
    public final int type;       // 1 武器 / 2 防具 / 3 宝物
    public int quality;          // 1 普通 / 2 稀有 / 3 史诗 / 4 传说
    public final int basePower;  // 基础属性战力值（本地仿真属性数值，随品质配置生成）
    /** 附加属性词条（固定容量数组：词条类型码 1 攻击 / 2 防御 / 3 生命，词条数值本地仿真）。 */
    public final List<String> affixes = new ArrayList<>();
    public int equippedBy;       // 穿戴该装备将灵的 uid（0 为未穿戴）

    public SpiritEquipment(int equipUid, int type, int quality, int basePower) {
        this.equipUid = equipUid;
        this.type = type;
        this.quality = quality;
        this.basePower = basePower;
    }

    public String slotName() {
        return switch (type) {
            case 1 -> "武器";
            case 2 -> "防具";
            case 3 -> "宝物";
            default -> "未知";
        };
    }

    public String qualityName() {
        return switch (quality) {
            case 1 -> "普通";
            case 2 -> "稀有";
            case 3 -> "史诗";
            case 4 -> "传说";
            default -> "未知";
        };
    }

    public int totalPower() {
        int sum = basePower;
        for (String a : affixes) {
            int idx = a.indexOf(':');
            if (idx >= 0) sum += Integer.parseInt(a.substring(idx + 1));
        }
        return sum;
    }

    public String toRecord() {
        return equipUid + "," + type + "," + quality + "," + basePower + "," + equippedBy + "," + String.join(";",
                affixes);
    }

    public static SpiritEquipment fromRecord(String raw) {
        String[] p = raw.split(",", -1);
        SpiritEquipment e = new SpiritEquipment(Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        e.equippedBy = Integer.parseInt(p[4]);
        if (p.length > 5 && !p[5].isEmpty()) {
            for (String a : p[5].split(";")) {
                if (!a.isEmpty()) e.affixes.add(a);
            }
        }
        return e;
    }

    public String traceString() {
        return toRecord();
    }
}
