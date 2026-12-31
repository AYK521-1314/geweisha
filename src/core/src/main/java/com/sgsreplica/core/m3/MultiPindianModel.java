package com.sgsreplica.core.m3;

import java.util.ArrayList;
import java.util.List;

/**
 * 王朗「鼓舌/激词」多方同时拼点纯计算模型（P1 通用能力）。
 * 规则：单张拼点牌对各目标分别比较，点数大者赢，平点双方均未赢；没赢的角色执行选项；王朗在每一组未赢对比中计一次没赢。
 */
public final class MultiPindianModel {
    private MultiPindianModel() {
    }

    public record Summary(List<Boolean> sourceWinAgainst, List<Boolean> targetWinAgainst,
                          int sourceWinCount, int sourceUnwonCount) {
    }

    public static Summary evaluate(int sourceEffectivePoint, List<Integer> targetEffectivePoints) {
        List<Boolean> srcWins = new ArrayList<>();
        List<Boolean> tgtWins = new ArrayList<>();
        int winCnt = 0;
        int unwonCnt = 0;
        for (Integer tp : targetEffectivePoints) {
            int t = tp == null ? 0 : tp;
            boolean sw = sourceEffectivePoint > t;
            boolean tw = t > sourceEffectivePoint;
            srcWins.add(sw);
            tgtWins.add(tw);
            if (sw) {
                winCnt++;
            } else {
                unwonCnt++;
            }
        }
        return new Summary(List.copyOf(srcWins), List.copyOf(tgtWins), winCnt, unwonCnt);
    }

    /** 点数最大的下标列表（供激词选择获得最大点牌；并列最大时全部列出，调用方确定性或询问选择）。 */
    public static List<Integer> maxPointIndices(List<Integer> points) {
        int max = Integer.MIN_VALUE;
        for (Integer p : points) {
            if (p != null && p > max) {
                max = p;
            }
        }
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            Integer p = points.get(i);
            if (p != null && p == max) {
                out.add(i);
            }
        }
        return out;
    }

    /** 鼓舌本回合失效阈值：累计七次拼点赢时失效，每个饶舌标记使所需累计赢次数减 1（阈值下限 0）。 */
    public static int winThreshold(int raoSheMarks) {
        return Math.max(0, 7 - Math.max(0, raoSheMarks));
    }
}
