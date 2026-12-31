package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.flow.GameEngine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 可嵌套结算栈：栈顶（ArrayDeque head）优先执行，父帧保留游标与子阶段，子帧弹栈后回到父帧继续。
 *
 * <p>设栈内最大并发帧数与单次驱动总步数双保险，防止异常触发器/逻辑造成死循环。
 */
public final class ResolutionStack {
    public static final int DEFAULT_MAX_FRAMES = 512;
    public static final long DEFAULT_MAX_STEPS_PER_RUN = 200_000L;

    private final Deque<AbstractResolutionFrame> frames = new ArrayDeque<>();
    private final int maxFrames;
    private final long maxStepsPerRun;
    private int maxDepthReached;
    private long totalStepCount;

    public ResolutionStack() {
        this(DEFAULT_MAX_FRAMES, DEFAULT_MAX_STEPS_PER_RUN);
    }

    public ResolutionStack(int maxFrames, long maxStepsPerRun) {
        this.maxFrames = maxFrames;
        this.maxStepsPerRun = maxStepsPerRun;
    }

    public void push(AbstractResolutionFrame frame) {
        if (frame == null) {
            throw new IllegalArgumentException("frame 不能为 null");
        }
        frames.push(frame);
        if (frames.size() > maxFrames) {
            frames.pop();
            throw new IllegalStateException("结算栈帧数超过保护上限 maxFrames=" + maxFrames);
        }
        if (frames.size() > maxDepthReached) {
            maxDepthReached = frames.size();
        }
    }

    /** 非重入驱动整个栈直至清空或对局结束（由 GameEngine 的 drain 封装调用）。 */
    public void run(GameEngine engine) {
        long steps = 0;
        while (!frames.isEmpty() && !engine.getState().isGameOver()) {
            AbstractResolutionFrame top = frames.peek();
            boolean done = top.step(engine);
            if (done && frames.peek() == top) {
                frames.pop();
            }
            steps++;
            totalStepCount++;
            if (steps > maxStepsPerRun) {
                throw new IllegalStateException("结算栈单轮步数超过保护上限，疑似死循环");
            }
        }
    }

    /** 只驱动到指定栈深度（子帧结算完即返回，不吞并下方父帧），供技能内同步结算子流程。 */
    public void runUntilDepth(GameEngine engine, int targetDepth) {
        long steps = 0;
        while (frames.size() > targetDepth && !engine.getState().isGameOver()) {
            AbstractResolutionFrame top = frames.peek();
            boolean done = top.step(engine);
            if (done && frames.peek() == top) {
                frames.pop();
            }
            steps++;
            totalStepCount++;
            if (steps > maxStepsPerRun) {
                throw new IllegalStateException("结算栈子流程步数超过保护上限，疑似死循环");
            }
        }
    }

    public boolean isEmpty() {
        return frames.isEmpty();
    }

    public int size() {
        return frames.size();
    }

    public int getMaxDepthReached() {
        return maxDepthReached;
    }

    public long getTotalStepCount() {
        return totalStepCount;
    }

    public void clear() {
        frames.clear();
    }

    /** 是否存在某濒死座位的未结算 DyingFrame（防止同一角色重复压濒死帧）。 */
    public boolean hasDyingFrameFor(int seatId) {
        for (AbstractResolutionFrame f : frames) {
            if (f instanceof DyingFrame df && df.getVictimSeatId() == seatId) {
                return true;
            }
        }
        return false;
    }

    /** 只读快照（栈底到栈顶）。 */
    public List<String> snapshotKinds() {
        List<AbstractResolutionFrame> copy = new ArrayList<>(frames);
        List<String> out = new ArrayList<>();
        for (int i = copy.size() - 1; i >= 0; i--) {
            out.add(copy.get(i).frameKind());
        }
        return out;
    }
}
