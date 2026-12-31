package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

import java.util.List;

/**
 * 特殊声明牌结算前守卫（如于吉蛊惑质疑流程）：在转化/声明视图贴上后、正式产生牌效果前调用。
 * 返回 false 表示该次声明作废不生效；引擎默认无守卫时直接放行，对既有结算零影响。
 */
@FunctionalInterface
public interface DeclaredPlayGuard {
    boolean beforeResolve(GameEngine engine, Player actor, Card mainCard, List<Card> materials, String stage);
}
