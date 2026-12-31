package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.model.Card;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对控制器的响应/决策请求（发起人、来源、目标、可选牌集、数量约束与超时默认值）。
 *
 * <p>不可变对象：context 键值均为 String，便于确定性 trace 与跨 UI 层序列化。
 */
public final class Request {
    private final RequestType type;
    private final int requesterSeatId;
    private final int sourceSeatId;
    private final int targetSeatId;
    private final List<Card> candidates;
    private final int minCount;
    private final int maxCount;
    private final int timeoutMs;
    private final RequestDecision timeoutDefault;
    private final Map<String, String> context;

    public Request(RequestType type, int requesterSeatId, int sourceSeatId, int targetSeatId,
                   List<Card> candidates, int minCount, int maxCount, int timeoutMs,
                   RequestDecision timeoutDefault, Map<String, String> context) {
        if (type == null) {
            throw new IllegalArgumentException("RequestType 不能为 null");
        }
        if (minCount < 0 || maxCount < minCount) {
            throw new IllegalArgumentException("Request 数量约束非法: " + minCount + ".." + maxCount);
        }
        if (timeoutMs < 0) {
            throw new IllegalArgumentException("timeoutMs 不能为负");
        }
        this.type = type;
        this.requesterSeatId = requesterSeatId;
        this.sourceSeatId = sourceSeatId;
        this.targetSeatId = targetSeatId;
        this.candidates = Collections.unmodifiableList(new ArrayList<>(candidates == null ? List.of() : candidates));
        this.minCount = minCount;
        this.maxCount = maxCount;
        this.timeoutMs = timeoutMs;
        this.timeoutDefault = timeoutDefault == null
                ? defaultTimeout(minCount, maxCount, this.candidates) : timeoutDefault;
        this.context = Collections.unmodifiableMap(new LinkedHashMap<>(context == null ? Map.of() : context));
    }

    public static Request of(RequestType type, int requesterSeatId, int sourceSeatId, int targetSeatId,
                             List<Card> candidates, int minCount, int maxCount, Map<String, String> context) {
        return new Request(type, requesterSeatId, sourceSeatId, targetSeatId, candidates,
                minCount, maxCount, 15000, defaultTimeout(minCount, maxCount, candidates), context);
    }

    private static RequestDecision defaultTimeout(int minCount, int maxCount, List<Card> candidates) {
        if (minCount > 0 && candidates != null && !candidates.isEmpty()) {
            int take = Math.min(Math.min(minCount, maxCount), candidates.size());
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < take; i++) {
                uids.add(candidates.get(i).getUid());
            }
            return new RequestDecision(uids, List.of(), "use");
        }
        return RequestDecision.pass();
    }

    public RequestType getType() {
        return type;
    }

    public int getRequesterSeatId() {
        return requesterSeatId;
    }

    public int getSourceSeatId() {
        return sourceSeatId;
    }

    public int getTargetSeatId() {
        return targetSeatId;
    }

    public List<Card> getCandidates() {
        return candidates;
    }

    /** 构造仅替换候选牌的只读视图（供雄乱等手牌禁用过滤，不改原请求）。 */
    public Request withCandidates(List<Card> newCandidates) {
        List<Card> next = newCandidates == null ? List.of() : newCandidates;
        return new Request(type, requesterSeatId, sourceSeatId, targetSeatId, next,
                Math.min(minCount, next.size()), Math.min(maxCount, next.size()),
                timeoutMs, timeoutDefault, context);
    }

    public int getMinCount() {
        return minCount;
    }

    public int getMaxCount() {
        return maxCount;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public RequestDecision getTimeoutDefault() {
        return timeoutDefault;
    }

    public Map<String, String> getContext() {
        return context;
    }
}
