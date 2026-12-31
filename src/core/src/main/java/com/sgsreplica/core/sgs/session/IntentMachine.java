package com.sgsreplica.core.sgs.session;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 操作意图状态机（纯 Java、单线程语义）：把 UI 产生的 {@link OperationIntent} 序列翻译成引擎的 {@link RequestDecision}。
 *
 * <p>仅当意图构成一次完整提交时返回非 null {@code RequestDecision}；否则返回 null 继续等待下一意图。
 * 本类不触碰 {@code GameEngine}，可在任意纯 Java 环境直接单测。
 */
public final class IntentMachine {
    private final LinkedHashSet<Integer> draftCards = new LinkedHashSet<>();
    private final List<Integer> draftTargets = new ArrayList<>();
    private String notice = "";

    public RequestDecision apply(OperationIntent intent, Request req) {
        if (intent == null || req == null) {
            return null;
        }
        switch (intent.getKind()) {
            case SELECT_CARD -> onSelectCard(intent.getCardUid(), req);
            case SELECT_TARGET -> onSelectTarget(intent.getTargetSeatId());
            case RESPOND_CARD -> {
                return onRespondCard(intent.getCardUid(), intent.getOption(), req);
            }
            case CONFIRM -> {
                if (intent.getDraftCardUids() != null || intent.getDraftTargetSeatIds() != null) {
                    clearDraft();
                    if (intent.getDraftCardUids() != null) {
                        draftCards.addAll(intent.getDraftCardUids());
                    }
                    if (intent.getDraftTargetSeatIds() != null) {
                        draftTargets.addAll(intent.getDraftTargetSeatIds());
                    }
                }
                RequestDecision d = onConfirm(intent.getOption(), req);
                if (d != null) {
                    clearDraft();
                }
                return d;
            }
            case CANCEL -> {
                if ("huogong_discard".equals(req.getContext().get("purpose"))) {
                    clearDraft();
                    return RequestDecision.pass();
                }
                if (req.getType() == RequestType.PLAY || req.getType() == RequestType.CHOOSE_CARDS) {
                    clearDraft();
                    return null;
                }
                clearDraft();
                return RequestDecision.pass();
            }
            case END_PHASE -> {
                clearDraft();
                return RequestDecision.pass();
            }
        }
        return null;
    }

    private void onSelectCard(Integer uid, Request req) {
        notice = "";
        if (uid == null) {
            return;
        }
        Set<Integer> allowed = candidateUidSet(req);
        if (!allowed.isEmpty() && !allowed.contains(uid)) {
            notice = "该牌不在当前可选牌范围内";
            return;
        }
        if (draftCards.contains(uid)) {
            draftCards.remove(uid);
            return;
        }
        int limit = Math.max(1, req.getMaxCount());
        while (draftCards.size() >= limit && !draftCards.isEmpty()) {
            Integer first = draftCards.iterator().next();
            draftCards.remove(first);
        }
        draftCards.add(uid);
    }

    private void onSelectTarget(Integer seatId) {
        notice = "";
        if (seatId == null) {
            return;
        }
        if (draftTargets.contains(seatId)) {
            draftTargets.remove(seatId);
            return;
        }
        // 默认单目标切换（点另一座位直接替换，手感直观）；多目标选技能由预传 uids/targetIds 或确认携带处理
        draftTargets.clear();
        draftTargets.add(seatId);
    }

    private RequestDecision onRespondCard(Integer uid, String option, Request req) {
        notice = "";
        if (uid == null) {
            return null;
        }
        Set<Integer> allowed = candidateUidSet(req);
        if (!allowed.isEmpty() && !allowed.contains(uid)) {
            notice = "该响应牌不在当前可用候选中";
            return null;
        }
        String act = option != null ? option : "use";
        clearDraft();
        return new RequestDecision(List.of(uid), List.of(), act);
    }

    private RequestDecision onConfirm(String option, Request req) {
        notice = "";
        String purpose = req.getContext().getOrDefault("purpose", "");
        if ("fanjian_suit".equals(purpose)) {
            String suit = option != null ? option : "SPADE";
            clearDraft();
            return new RequestDecision(List.of(), List.of(), suit);
        }
        if ("yaoWu_choice".equals(purpose)) {
            String act = option != null ? option : "draw";
            clearDraft();
            return new RequestDecision(List.of(), List.of(), act);
        }
        if ("liuli_target".equals(purpose)) {
            if (draftTargets.isEmpty()) {
                notice = "请先点击座位选择流离目标，再确认";
                return null;
            }
            int seat = draftTargets.get(0);
            clearDraft();
            return new RequestDecision(List.of(), List.of(seat), String.valueOf(seat));
        }
        if (req.getType() == RequestType.CONFIRM) {
            List<Integer> uids = new ArrayList<>(draftCards);
            if (uids.isEmpty() && !req.getCandidates().isEmpty()) {
                uids.add(req.getCandidates().get(0).getUid());
            }
            List<Integer> out = uids.isEmpty() ? List.of() : List.of(uids.get(0));
            clearDraft();
            return out.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCard(out.get(0));
        }
        if (req.getType() == RequestType.PLAY) {
            String act = option != null ? option : "play";
            if (draftCards.isEmpty() && isCardConsumingPlayAction(act)) {
                notice = "请先选择要打出的牌/代价牌，再确认；或点击结束阶段";
                return null;
            }
            List<Integer> uids = List.copyOf(draftCards);
            List<Integer> targets = List.copyOf(draftTargets);
            clearDraft();
            return new RequestDecision(uids, targets, act);
        }
        if (req.getType() == RequestType.CHOOSE_CARDS) {
            if (draftCards.size() < req.getMinCount()) {
                notice = "请至少选择 " + req.getMinCount() + " 张牌（当前已选 " + draftCards.size() + " 张）";
                return null;
            }
            List<Integer> uids = List.copyOf(draftCards);
            clearDraft();
            return uids.isEmpty() ? RequestDecision.pass()
                    : new RequestDecision(uids, List.copyOf(draftTargets), "use");
        }
        // SHAN / SHA / PEACH / NULLIFICATION
        if (!draftCards.isEmpty()) {
            List<Integer> uids = List.copyOf(draftCards);
            List<Integer> targets = List.copyOf(draftTargets);
            clearDraft();
            return new RequestDecision(uids, targets, option != null ? option : "use");
        }
        if (req.getMinCount() == 0) {
            clearDraft();
            return RequestDecision.pass();
        }
        notice = "请先选择响应牌再确认";
        return null;
    }

    private static boolean isCardConsumingPlayAction(String act) {
        return "play".equals(act) || "use".equals(act) || "convert".equals(act)
                || "convertGuohe".equals(act) || "convertLebu".equals(act) || "zhangba".equals(act)
                || "recast".equals(act) || "zhiHeng".equals(act) || "jieYin".equals(act)
                || "qingNang".equals(act) || "liJian".equals(act);
    }

    private static Set<Integer> candidateUidSet(Request req) {
        Set<Integer> out = new LinkedHashSet<>();
        for (Card c : req.getCandidates()) {
            out.add(c.getUid());
        }
        return out;
    }

    public void clearDraft() {
        draftCards.clear();
        draftTargets.clear();
    }

    public List<Integer> getDraftCardUids() {
        return List.copyOf(draftCards);
    }

    public List<Integer> getDraftTargetSeatIds() {
        return List.copyOf(draftTargets);
    }

    public String getNotice() {
        return notice;
    }

    public void setNotice(String text) {
        this.notice = text == null ? "" : text;
    }
}
