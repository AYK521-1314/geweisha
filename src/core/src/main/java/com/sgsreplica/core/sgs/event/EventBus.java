package com.sgsreplica.core.sgs.event;

import com.sgsreplica.core.sgs.model.GameState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 同步事件总线：按优先级降序 + 同优先级注册顺序（seq 升序）派发，并记录完整事件流。
 *
 * <p>支持回调内同步嵌套 publish：用深度计数替代布尔锁，默认最大嵌套深度 64，
 * 超限抛 IllegalStateException 防止无限递归；任意异常均在 finally 中回退深度。
 * 不依赖任何第三方库，无线程随机性。
 */
public final class EventBus {
    /** 默认允许的最大同步嵌套派发深度。 */
    public static final int DEFAULT_MAX_DEPTH = 64;

    private static final class Registration {
        private final long seq;
        private final EventType filterType;
        private final Trigger trigger;

        Registration(long seq, EventType filterType, Trigger trigger) {
            this.seq = seq;
            this.filterType = filterType;
            this.trigger = trigger;
        }
    }

    private static final Comparator<Registration> ORDER = Comparator
            .comparingInt((Registration r) -> r.trigger.priority()).reversed()
            .thenComparingLong(r -> r.seq);

    private final List<Registration> registrations = new ArrayList<>();
    private final List<GameEvent> history = new ArrayList<>();
    private final AtomicLong sequence = new AtomicLong(0);
    private final GameState state;
    private final TriggerContext context;
    private final int maxDepth;
    private int depth;

    public EventBus(GameState state) {
        this(state, DEFAULT_MAX_DEPTH);
    }

    public EventBus(GameState state, int maxDepth) {
        if (maxDepth < 1) {
            throw new IllegalArgumentException("maxDepth 必须 >= 1");
        }
        this.state = state;
        this.maxDepth = maxDepth;
        this.context = new TriggerContext() {
            @Override
            public GameState getState() {
                return state;
            }

            @Override
            public EventBus getEventBus() {
                return EventBus.this;
            }
        };
    }

    public void subscribe(Trigger trigger) {
        subscribe(null, trigger);
    }

    public void subscribe(EventType type, Trigger trigger) {
        if (trigger == null) {
            throw new IllegalArgumentException("trigger 不能为 null");
        }
        registrations.add(new Registration(sequence.getAndIncrement(), type, trigger));
    }

    /** 派发事件；同优先级严格保持注册顺序；回调内可嵌套 publish 但不得超过 maxDepth。 */
    public void publish(GameEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("event 不能为 null");
        }
        if (depth >= maxDepth) {
            throw new IllegalStateException("事件同步嵌套深度超过上限 maxDepth=" + maxDepth);
        }
        history.add(event);
        List<Registration> matched = new ArrayList<>();
        for (Registration r : registrations) {
            if ((r.filterType == null || r.filterType == event.getType()) && r.trigger.supports(event.getType())) {
                matched.add(r);
            }
        }
        matched.sort(ORDER);
        depth++;
        try {
            for (Registration r : matched) {
                r.trigger.onEvent(event, context);
            }
        } finally {
            depth--;
        }
    }

    public int getMaxDepth() {
        return maxDepth;
    }

    public int getCurrentDepth() {
        return depth;
    }

    public List<GameEvent> getHistory() {
        return java.util.Collections.unmodifiableList(history);
    }

    public List<String> getTraceLines() {
        List<String> lines = new ArrayList<>(history.size());
        for (GameEvent e : history) {
            lines.add(e.toTraceString());
        }
        return lines;
    }

    public void clearHistory() {
        history.clear();
    }
}
