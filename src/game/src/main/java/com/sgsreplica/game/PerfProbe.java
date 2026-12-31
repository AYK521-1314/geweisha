package com.sgsreplica.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 基于 Gdx.graphics.getDeltaTime() 的帧时间统计。 */
public final class PerfProbe {
    private final List<Float> dt = new ArrayList<>();
    private double sum;
    private float max;

    public void reset() {
        dt.clear();
        sum = 0;
        max = 0;
    }

    public void sample(float deltaTime) {
        dt.add(deltaTime);
        sum += deltaTime;
        max = Math.max(max, deltaTime);
    }

    public int frames() {
        return dt.size();
    }

    /** 平均帧率 = 帧数 / 各帧 deltaTime 之和。 */
    public double avgFps() {
        return sum <= 0 ? 0 : dt.size() / sum;
    }

    public Map<String, Object> summary() {
        List<Float> sorted = new ArrayList<>(dt);
        sorted.sort(Float::compare);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("frames", dt.size());
        m.put("elapsed_s", round(sum));
        m.put("avg_fps", round(avgFps()));
        m.put("avg_frame_ms", round(dt.isEmpty() ? 0 : sum / dt.size() * 1000));
        m.put("p50_ms", pct(sorted, 0.50));
        m.put("p95_ms", pct(sorted, 0.95));
        m.put("p99_ms", pct(sorted, 0.99));
        m.put("max_ms", round(max * 1000));
        long over16 = dt.stream().filter(t -> t > 0.01695f).count();   // 单帧超 16.95ms → 该秒不足 60 帧
        long over33 = dt.stream().filter(t -> t > 0.0333f).count();
        m.put("frames_slower_than_60fps", over16);
        m.put("frames_slower_than_30fps", over33);
        m.put("pct_frames_at_60fps", round(dt.isEmpty() ? 0 : 100.0 * (dt.size() - over16) / dt.size()));
        return m;
    }

    private static double pct(List<Float> sorted, double p) {
        if (sorted.isEmpty()) {
            return 0;
        }
        int idx = (int) Math.min(sorted.size() - 1, Math.round(p * (sorted.size() - 1)));
        return round(sorted.get(idx) * 1000);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
