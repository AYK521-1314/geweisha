package com.sgsreplica.core.sgs.model;

/** 回合六个阶段，顺序固定。 */
public enum Phase {
    /** 准备阶段。 */
    PREPARE,
    /** 判定阶段。 */
    JUDGE,
    /** 摸牌阶段。 */
    DRAW,
    /** 出牌阶段。 */
    PLAY,
    /** 弃牌阶段。 */
    DISCARD,
    /** 结束阶段。 */
    END
}
