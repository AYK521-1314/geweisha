package com.sgsreplica.core.m7;

/**
 * 将灵评级枚举：1–10 与客户端 enum.SpriteAssessGradeTyp 完全对齐
 * （app.enum.EnumCfg.lua:3648-3659），SSS 为本规格扩展预留（客户端枚举未定义，标口径待核）。
 */
public enum SpiritQuality {
    E(1, "E", 'E', true),
    D(2, "D", 'D', true),
    C(3, "C", 'C', true),
    B(4, "B", 'B', true),
    A(5, "A", 'A', true),
    AA(6, "AA", 'A', true),
    S(7, "S", 'S', true),
    SA(8, "SA", 'S', true),
    SS(9, "SS", 'S', true),
    SSA(10, "SSA", 'S', true),
    SSS(11, "SSS", 'S', false);

    public final int code;
    public final String label;
    /** 基础将灵评级字母（复合品质的产出/技能归属按此基础评级判定）。 */
    public final char baseRate;
    public final boolean clientDefined;

    SpiritQuality(int code, String label, char baseRate, boolean clientDefined) {
        this.code = code;
        this.label = label;
        this.baseRate = baseRate;
        this.clientDefined = clientDefined;
    }

    public static SpiritQuality fromLabel(String label) {
        for (SpiritQuality q : values()) {
            if (q.label.equalsIgnoreCase(label)) return q;
        }
        throw new IllegalArgumentException("未知将灵品质: " + label);
    }

    public static SpiritQuality forBaseRate(char rate) {
        return switch (Character.toUpperCase(rate)) {
            case 'E' -> E;
            case 'D' -> D;
            case 'C' -> C;
            case 'B' -> B;
            case 'A' -> A;
            case 'S' -> S;
            default -> throw new IllegalArgumentException("非法基础评级: " + rate);
        };
    }

    /** 客户端最高枚举值 SSA；S 级之上复合品质按基础评级 + 已解锁技能组合计算。 */
    public boolean isClientComposite() {
        return this == AA || this == SA || this == SS || this == SSA;
    }
}
