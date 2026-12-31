package com.sgsreplica.m10.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * 本地 Realtime 频道中枢（模拟 Supabase Realtime 房间 broadcast 与 Postgres Changes 推送）。
 * 支持同步推送监听 + 断线游标补拉，频道人数受 maxConnections 配额约束（默认官方 Free 200 并发锚点）。
 */
public final class RealtimeHub {
    private final Map<String, Map<Integer, Consumer<RoomEvent>>> subscribers = new TreeMap<>();
    private final List<RoomEvent> pullBuffer = new ArrayList<>();
    private long nextEventSeq = 1L;
    private final int maxConnections;

    public RealtimeHub(int maxConnections) {
        this.maxConnections = maxConnections;
    }

    public RealtimeHub() {
        this(200);
    }

    public synchronized int subscribe(String topic, Consumer<RoomEvent> listener) {
        int used = 0;
        for (Map<Integer, Consumer<RoomEvent>> m : subscribers.values()) {
            used += m.size();
        }
        if (used >= maxConnections) {
            return -1;
        }
        int id = (int) nextEventSeq * 31 + subscribers.size() * 7;
        while (id == 0 || findSub(topic, id) != null) {
            id++;
        }
        subscribers.computeIfAbsent(topic, k -> new LinkedHashMap<>()).put(id, listener);
        return id;
    }

    public synchronized boolean unsubscribe(String topic, int subId) {
        Map<Integer, Consumer<RoomEvent>> m = subscribers.get(topic);
        return m != null && m.remove(subId) != null;
    }

    public synchronized int activeSubscriberCount() {
        int n = 0;
        for (Map<Integer, Consumer<RoomEvent>> m : subscribers.values()) {
            n += m.size();
        }
        return n;
    }

    public synchronized RoomEvent publish(String topic, RoomEvent eventWithoutSeq) {
        RoomEvent e = new RoomEvent(nextEventSeq++, eventWithoutSeq.kind(), eventWithoutSeq.roomCode(),
                eventWithoutSeq.intentJson(), eventWithoutSeq.calendarVersion(), eventWithoutSeq.notice());
        pullBuffer.add(e);
        Map<Integer, Consumer<RoomEvent>> m = subscribers.getOrDefault(topic, Map.of());
        for (Consumer<RoomEvent> listener : List.copyOf(m.values())) {
            listener.accept(e);
        }
        return e;
    }

    public synchronized List<RoomEvent> pollSince(String roomCodeFilter, long sinceEventSeq) {
        List<RoomEvent> out = new ArrayList<>();
        for (RoomEvent e : pullBuffer) {
            if (e.eventSeq() > sinceEventSeq
                    && (roomCodeFilter == null || roomCodeFilter.isEmpty() || roomCodeFilter.equals(e.roomCode()))) {
                out.add(e);
            }
        }
        return out;
    }

    private Consumer<RoomEvent> findSub(String topic, int id) {
        Map<Integer, Consumer<RoomEvent>> m = subscribers.get(topic);
        return m == null ? null : m.get(id);
    }
}
