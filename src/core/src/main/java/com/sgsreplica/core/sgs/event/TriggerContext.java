package com.sgsreplica.core.sgs.event;

import com.sgsreplica.core.sgs.model.GameState;

/** 触发器回调上下文：暴露只读对局状态与事件总线（避免直接依赖引擎内部实现）。 */
public interface TriggerContext {
    GameState getState();

    EventBus getEventBus();
}
