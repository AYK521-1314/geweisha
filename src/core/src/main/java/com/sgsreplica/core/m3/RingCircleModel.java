package com.sgsreplica.core.m3;

import com.sgsreplica.core.sgs.model.GameState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * 刘徽「割圆/解术/股算」圆环纯模型（P1 通用能力）：点数 A~K 以 1~13 表示，1=A，13=K。
 *
 * <p>规则锚点：客户端 spell_desc 1986/1987/1988 Desc 与 DescModify，官方 FAQ「多张牌同时进入弃牌堆优先找满足进度点数的牌记录；
 * 点数不会移除至三个以下」，6.3.4 公告「展示的牌进入弃牌堆也叠加割圆」。模型所有状态可编码进 globalMarks（自动进牌局 stateTrace）。
 */
public final class RingCircleModel {
    public static final int MIN_POINTS = 1;
    public static final int MAX_POINTS = 13;
    public static final int MIN_RING_SIZE = 3;

    private final List<Integer> order;
    private int litMask;
    private int headIndex;
    private boolean modified;

    public RingCircleModel(List<Integer> initialOrder, int litMask, int headIndex, boolean modified) {
        this.order = new ArrayList<>(initialOrder == null ? List.of() : initialOrder);
        this.litMask = Math.max(0, litMask);
        this.headIndex = this.order.isEmpty() ? 0 : Math.max(0, Math.min(headIndex, this.order.size() - 1));
        this.modified = modified;
    }

    /** 游戏开始：用引擎种子化随机源对 A~K(1~13) 做 Fisher-Yates 洗牌排列成圆环。 */
    public static RingCircleModel createShuffled(IntUnaryOperator randomInt) {
        List<Integer> list = new ArrayList<>();
        for (int p = MIN_POINTS; p <= MAX_POINTS; p++) {
            list.add(p);
        }
        for (int i = list.size() - 1; i > 0; i--) {
            int j = Math.floorMod(randomInt.applyAsInt(i + 1), i + 1);
            int tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
        return new RingCircleModel(list, 0, 0, false);
    }

    public List<Integer> order() {
        return java.util.Collections.unmodifiableList(order);
    }

    public int litMask() {
        return litMask;
    }

    public int headIndex() {
        return headIndex;
    }

    public boolean isModified() {
        return modified;
    }

    public int size() {
        return order.size();
    }

    /** 当前圆环剩余点数是否包含某点数（解术手牌上限豁免判定用）。 */
    public boolean containsPoint(int point) {
        return order.contains(point);
    }

    /** 圆环是否全部点数已点亮（完成圆环）。 */
    public boolean isComplete() {
        if (order.isEmpty()) {
            return false;
        }
        for (Integer p : order) {
            if (!isLit(p)) {
                return false;
            }
        }
        return true;
    }

    public boolean isLit(int point) {
        return (litMask & (1 << point)) != 0;
    }

    /** 当前待满足的圆环进度点数；已完成圆环返回 -1。 */
    public int currentProgressPoint() {
        if (order.isEmpty()) {
            return -1;
        }
        for (int step = 0; step < order.size(); step++) {
            int idx = (headIndex + step) % order.size();
            int p = order.get(idx);
            if (!isLit(p)) {
                return p;
            }
        }
        return -1;
    }

    /** 记录指定点数点亮（仅当等于当前进度点数且未点亮时生效），随后把游标推进到下一个未亮起点。 */
    public boolean recordProgressPoint(int point) {
        if (point != currentProgressPoint()) {
            return false;
        }
        litMask |= (1 << point);
        if (order.isEmpty()) {
            return true;
        }
        for (int step = 1; step <= order.size(); step++) {
            int idx = (headIndex + step) % order.size();
            if (!isLit(order.get(idx))) {
                headIndex = idx;
                return true;
            }
        }
        return true;
    }

    /**
     * 同时多张牌进入弃牌堆（或展示后入弃牌堆）的批次记录：按官方 FAQ 只优先记录满足当前进度点数的牌，不在同一批次内连跳多个进度。
     */
    public boolean recordDiscardBatch(List<Integer> cardPoints) {
        if (cardPoints == null || cardPoints.isEmpty() || isComplete()) {
            return false;
        }
        int progress = currentProgressPoint();
        for (Integer p : cardPoints) {
            if (p != null && p == progress) {
                return recordProgressPoint(progress);
            }
        }
        return false;
    }

    /**
     * 完成圆环后的重开结算：未修改割圆返回需获得的「最初和最后点数」对，并移除这两个点数（保底不移除至 3 点以下）；
     * 已修改割圆不移除点数、仅清空点亮重开。返回长度为 2 的数组（不执行移除或修改态时全 0）。
     */
    public int[] restartRingAfterCompletion() {
        int[] endpoints = new int[2];
        if (order.isEmpty() || !isComplete()) {
            return endpoints;
        }
        if (!modified) {
            int n = order.size();
            if (n >= MIN_RING_SIZE + 2) {
                endpoints[0] = order.get(0);
                endpoints[1] = order.get(n - 1);
                order.remove(n - 1);
                order.remove(0);
            }
        }
        litMask = 0;
        headIndex = 0;
        return endpoints;
    }

    /** 股算觉醒后设置割圆为已修改态（保留当前圆环点数与点亮进度）。 */
    public void markModified() {
        this.modified = true;
    }

    /** 编码进 globalMarks（key 前缀 gy，全部为正整数，未用槽位清 0），GameState.stateTrace 自动包含 marks。 */
    public void saveToMarks(GameState st, int seatId) {
        if (st == null) {
            return;
        }
        st.setGlobalMark("gyN:" + seatId, order.size());
        st.setGlobalMark("gyH:" + seatId, headIndex);
        st.setGlobalMark("gyL:" + seatId, litMask);
        st.setGlobalMark("gyM:" + seatId, modified ? 1 : 0);
        for (int i = 0; i < MAX_POINTS; i++) {
            st.setGlobalMark("gyO" + i + ":" + seatId, i < order.size() ? order.get(i) : 0);
        }
    }

    /** 从 globalMarks 精确恢复圆环模型。 */
    public static RingCircleModel loadFromMarks(GameState st, int seatId) {
        int n = st.getGlobalMark("gyN:" + seatId);
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < Math.min(MAX_POINTS, n); i++) {
            list.add(st.getGlobalMark("gyO" + i + ":" + seatId));
        }
        return new RingCircleModel(list, st.getGlobalMark("gyL:" + seatId),
                st.getGlobalMark("gyH:" + seatId), st.getGlobalMark("gyM:" + seatId) > 0);
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("ring[");
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(order.get(i));
        }
        return sb.append("]|lit=").append(litMask).append("|head=").append(headIndex)
                .append("|mod=").append(modified ? 1 : 0).append("|prog=").append(currentProgressPoint()).toString();
    }
}
