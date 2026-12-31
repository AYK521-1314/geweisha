package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.flow.GameEngine;

/** 结算栈帧基类：每次 step 执行一个原子步；返回 true 表示帧已完成可弹栈。 */
public abstract class AbstractResolutionFrame {
    public abstract boolean step(GameEngine engine);

    /** 帧类型短名（用于测试断言与调试）。 */
    public abstract String frameKind();
}
