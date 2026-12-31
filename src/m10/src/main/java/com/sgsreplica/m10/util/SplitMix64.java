package com.sgsreplica.m10.util;

import java.util.List;

/** 显式状态 SplitMix64（与项目基线常量一致），房间种子与托管决策可复现。 */
public final class SplitMix64 {
    public long state;

    public SplitMix64(long seed) {
        this.state = seed;
    }

    public long nextLong() {
        long z = (state += 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public int nextInt(int bound) {
        if (bound <= 0) {
            return 0;
        }
        return (int) Math.floorMod(nextLong() >>> 11, (long) bound);
    }

    public void shuffle(List<Integer> list) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = nextInt(i + 1);
            int tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }
}
