package com.sgsreplica.core.sgs.event;

import com.sgsreplica.core.sgs.model.Card;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 不可变游戏事件。 */
public final class GameEvent {
    private final EventType type;
    private final int actorSeatId;
    private final int targetSeatId;
    private final Card card;
    private final int value;
    private final Map<String, String> attributes;

    public GameEvent(EventType type, int actorSeatId, int targetSeatId, Card card, int value,
                     Map<String, String> attributes) {
        this.type = type;
        this.actorSeatId = actorSeatId;
        this.targetSeatId = targetSeatId;
        this.card = card;
        this.value = value;
        this.attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes == null ? Map.of() : attributes));
    }

    public static GameEvent of(EventType type, int actorSeatId) {
        return new GameEvent(type, actorSeatId, 0, null, 0, Map.of());
    }

    public EventType getType() {
        return type;
    }

    public int getActorSeatId() {
        return actorSeatId;
    }

    public int getTargetSeatId() {
        return targetSeatId;
    }

    public Card getCard() {
        return card;
    }

    public int getValue() {
        return value;
    }

    public Map<String, String> getAttributes() {
        return attributes;
    }

    /** 确定性序列化摘要（用于同种子一致性断言）。 */
    public String toTraceString() {
        return type.name() + "|a=" + actorSeatId + "|t=" + targetSeatId
                + "|v=" + value + "|c=" + (card == null ? "-" : card.toTraceString())
                + "|m=" + new java.util.TreeMap<>(attributes);
    }
}
