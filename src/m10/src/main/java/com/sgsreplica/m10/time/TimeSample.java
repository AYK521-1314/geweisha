package com.sgsreplica.m10.time;

/** 单次 HTTP 时间采样：客户端墙钟起止、响应到达单调时刻与服务端 UTC 毫秒时间。 */
public record TimeSample(long clientT0WallMs, long clientT1WallMs, long serverEpochMs, long t1MonoNs) {
    public long rttMs() {
        return clientT1WallMs - clientT0WallMs;
    }

    public long clientMidWallMs() {
        return (clientT0WallMs + clientT1WallMs) / 2L;
    }
}
