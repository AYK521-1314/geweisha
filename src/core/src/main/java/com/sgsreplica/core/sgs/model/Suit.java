package com.sgsreplica.core.sgs.model;

/**
 * 扑克花色，编码与 rule_spec 的 CardFlower 对齐：1=红桃、2=方块、3=黑桃、4=梅花。
 *
 * <p>红黑颜色只由花色推导；UNKNOWN 用于 datapack 未提供可靠花色来源的牌。
 */
public enum Suit {
    /** 红桃（红色）。 */
    HEART(1, "红桃", true),
    /** 方块（红色）。 */
    DIAMOND(2, "方块", true),
    /** 黑桃（黑色）。 */
    SPADE(3, "黑桃", false),
    /** 梅花（黑色）。 */
    CLUB(4, "梅花", false),
    /** 未指定或未知花色，不判红也不判黑。 */
    UNKNOWN(0, "未知", false);

    private final int code;
    private final String label;
    private final boolean red;

    Suit(int code, String label, boolean red) {
        this.code = code;
        this.label = label;
        this.red = red;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public boolean isRed() {
        return red;
    }

    public boolean isBlack() {
        return !red && this != UNKNOWN;
    }

    /**
     * 按显式花色码转换（不用于 datapack 的 Color 字段）。
     */
    public static Suit fromCode(int code) {
        for (Suit s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        return UNKNOWN;
    }
}
