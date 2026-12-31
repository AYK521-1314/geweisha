package com.sgsreplica.core.sgs.event;

/**
 * 触发器接口：供后续武将技能与将灵订阅事件。
 *
 * <p>派发顺序为 priority 降序；同优先级按注册先后顺序稳定执行。
 */
public interface Trigger {
    /** 优先级，数值越大越先执行。 */
    default int priority() {
        return 0;
    }

    /** 是否关心指定事件类型，默认全部关心。 */
    default boolean supports(EventType type) {
        return true;
    }

    /** 事件回调。 */
    void onEvent(GameEvent event, TriggerContext context);
}
