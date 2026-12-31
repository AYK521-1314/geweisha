package com.sgsreplica.m10.room;

import java.util.Map;
import java.util.Set;

/** M10-2 房间常量契约：玩法模式上限、官方免费娱乐与每日 200 局玩法锚点。 */
public final class RoomContract {
    public static final Set<String> SUPPORTED_MODES = Set.of("身份", "2v2", "欢乐成双");
    public static final Map<String, Integer> MAX_PLAYERS_CAP = Map.of("身份", 8, "2v2", 4, "欢乐成双", 4);
    public static final long COIN_COST = 0L;
    public static final boolean GAMBLING_ALLOWED = false;
    public static final int DAILY_MATCH_ANCHOR_LIMIT = 200;
    public static final int DEFAULT_TRUSTEE_TIMEOUT_MS = 20_000;
    public static final String NOTE_FREE_ENTERTAINMENT = "自建好友房免费参与、不计金豆金锭、仅供娱乐禁止涉赌（官方玩法锚点非官方协议）";

    private RoomContract() {}

    public static int normalizeCapacity(String mode, int requestedMaxPlayers) {
        if (!SUPPORTED_MODES.contains(mode)) {
            throw new IllegalArgumentException("不支持的模式");
        }
        int cap = MAX_PLAYERS_CAP.get(mode);
        int m = requestedMaxPlayers <= 0 ? (mode.equals("身份") ? 4 : cap) : requestedMaxPlayers;
        if (m < 2 || m > cap) {
            throw new IllegalArgumentException("房间人数超出模式上限");
        }
        return m;
    }
}
