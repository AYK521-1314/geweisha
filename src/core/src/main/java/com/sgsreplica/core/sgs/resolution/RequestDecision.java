package com.sgsreplica.core.sgs.resolution;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/** 对 Request 的不可变应答：选中的牌 uid、目标座位列表与动作（use/pass/recast）。 */
public final class RequestDecision {
    private final List<Integer> selectedCardUids;
    private final List<Integer> targetSeatIds;
    private final String action;

    public RequestDecision(Collection<Integer> selectedCardUids, Collection<Integer> targetSeatIds, String action) {
        this.selectedCardUids = Collections.unmodifiableList(new ArrayList<>(selectedCardUids == null
                ? List.of() : selectedCardUids));
        this.targetSeatIds = Collections.unmodifiableList(new ArrayList<>(targetSeatIds == null
                ? List.of() : targetSeatIds));
        this.action = action == null ? (this.selectedCardUids.isEmpty() ? "pass" : "use") : action;
    }

    public static RequestDecision pass() {
        return new RequestDecision(List.of(), List.of(), "pass");
    }

    public static RequestDecision ofCard(int cardUid) {
        return new RequestDecision(List.of(cardUid), List.of(), "use");
    }

    public static RequestDecision ofCard(int cardUid, Collection<Integer> targetSeatIds) {
        return new RequestDecision(List.of(cardUid), targetSeatIds, "use");
    }

    public static RequestDecision ofCards(Collection<Integer> cardUids, Collection<Integer> targetSeatIds) {
        return new RequestDecision(cardUids, targetSeatIds, cardUids == null || cardUids.isEmpty() ? "pass" : "use");
    }

    public static RequestDecision ofAction(String action, int cardUid) {
        return new RequestDecision(List.of(cardUid), List.of(), action);
    }

    public boolean isPass() {
        return selectedCardUids.isEmpty();
    }

    public List<Integer> getSelectedCardUids() {
        return selectedCardUids;
    }

    public List<Integer> getTargetSeatIds() {
        return targetSeatIds;
    }

    public String getAction() {
        return action;
    }
}
