package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.model.GameState;

/**
 * 玩家控制器接口：M3-1 实现 AI 控制器，M3-3 的 UI/网络控制器实现同一接口即可接入。
 */
@FunctionalInterface
public interface PlayerController {
    /** 应答请求；返回 null 视为超时，由引擎采用 timeoutDefault。 */
    RequestDecision respond(GameState state, Request request);
}
