package com.sgsreplica.core.sgs.session;

import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.resolution.PlayerController;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * UI 对局控制器：实现 core {@link PlayerController}。
 *
 * <p>后台引擎线程进入 {@link #respond} 后挂起等待 {@link OperationIntent}，每次意图经 {@link IntentMachine}
 * 状态机解释；只有形成完整决策才返回给引擎。UI/键盘/鼠标线程只调用 {@link #submitIntent} 投递意图，
 * 从不直接触碰规则引擎。开启自动演示时亦只把 AI 建议翻译为意图投入同一队列，保持同一意图通道。
 */
public final class UiPlayerController implements PlayerController {
    /** 自动演示建议来源（返回的决策会被翻译成 OperationIntent 再入意图状态机，不直接返回给引擎）。 */
    public interface AutoDecisionProvider {
        RequestDecision propose(GameState state, Request req);
    }

    private final BlockingQueue<OperationIntent> inbox = new LinkedBlockingQueue<>();
    private volatile boolean closed;
    private volatile boolean autoPlay;
    private volatile AutoDecisionProvider autoProvider;
    private volatile Runnable onStateChanged;
    private volatile Request activeRequest;
    private volatile IntentMachine activeMachine;

    @Override
    public RequestDecision respond(GameState state, Request req) {
        inbox.clear();
        IntentMachine machine = new IntentMachine();
        activeRequest = req;
        activeMachine = machine;
        notifyChanged();
        boolean autoQueued = false;
        try {
            while (!closed) {
                if (autoPlay && autoProvider != null && !autoQueued) {
                    RequestDecision plan = autoProvider.propose(state, req);
                    inbox.offer(toIntent(plan, req));
                    autoQueued = true;
                }
                OperationIntent intent = inbox.poll(40, TimeUnit.MILLISECONDS);
                if (intent != null) {
                    RequestDecision done = machine.apply(intent, req);
                    notifyChanged();
                    if (done != null) {
                        return done;
                    }
                } else {
                    notifyChanged();
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } finally {
            activeRequest = null;
            activeMachine = null;
            notifyChanged();
        }
        return req.getTimeoutDefault();
    }

    /** 投递一个操作意图（UI 线程/测试线程调用，非阻塞）。 */
    public void submitIntent(OperationIntent intent) {
        if (intent != null && !closed) {
            inbox.offer(intent);
        }
    }

    public void setAutoPlay(boolean value) {
        this.autoPlay = value;
    }

    public boolean isAutoPlay() {
        return autoPlay;
    }

    public void setAutoProvider(AutoDecisionProvider provider) {
        this.autoProvider = provider;
    }

    public void setOnStateChanged(Runnable callback) {
        this.onStateChanged = callback;
    }

    public Request getActiveRequest() {
        return activeRequest;
    }

    public IntentMachine getActiveMachine() {
        return activeMachine;
    }

    public void close() {
        closed = true;
        inbox.offer(OperationIntent.cancel());
    }

    public boolean isClosed() {
        return closed;
    }

    private void notifyChanged() {
        Runnable cb = onStateChanged;
        if (cb != null) {
            try {
                cb.run();
            } catch (RuntimeException ignored) {
                // 快照发布异常不反噬规则引擎线程
            }
        }
    }

    /** 把建议决策翻译为标准操作意图序列中的单个意图（END_PHASE 或带草稿与动作选项的 CONFIRM）。 */
    static OperationIntent toIntent(RequestDecision d, Request req) {
        if (d == null || "pass".equals(d.getAction())) {
            return OperationIntent.endPhase();
        }
        if (d.getSelectedCardUids().isEmpty() && d.getTargetSeatIds().isEmpty()
                && !isEmptyUidValidAction(d.getAction(), req)) {
            return OperationIntent.endPhase();
        }
        String act = d.getAction();
        if (act == null || "use".equals(act) || "pass".equals(act)) {
            if (req.getType() == com.sgsreplica.core.sgs.resolution.RequestType.PLAY) {
                act = "play";
            } else {
                act = null;
            }
        }
        return OperationIntent.submit(d.getSelectedCardUids(), d.getTargetSeatIds(), act);
    }

    private static boolean isEmptyUidValidAction(String action, Request req) {
        if (action == null || req.getType() == com.sgsreplica.core.sgs.resolution.RequestType.CONFIRM) {
            return false;
        }
        return switch (action) {
            case "kuRou", "fanJian", "jiJiangSha", "heal", "draw", "SPADE", "HEART", "CLUB", "DIAMOND" -> true;
            default -> false;
        };
    }
}
