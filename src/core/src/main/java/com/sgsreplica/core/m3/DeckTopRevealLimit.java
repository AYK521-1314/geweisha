package com.sgsreplica.core.m3;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;

import java.util.ArrayList;
import java.util.List;

/**
 * B2-0 P1 通用能力：牌堆顶连续亮牌会话，严格限制亮牌张数不超过给定上限（趋舟为存活人数）。
 *
 * <p>每次 revealOne 通过 GameEngine.takeTopForReveal() 从堆顶取 1 张实体牌（不触发摸牌数 DRAW_BUFFER），
 * 支持 stateTrace() 纳入 P1 状态核验；卡牌最终去向由调用技能经引擎接口移交手牌/弃牌/结算。
 */
public final class DeckTopRevealLimit {
    private final int ownerSeatId;
    private final int maxReveals;
    private final List<Card> revealed = new ArrayList<>();
    private boolean finished;
    private String finishReason = "ONGOING";

    public DeckTopRevealLimit(int ownerSeatId, int maxReveals) {
        this.ownerSeatId = ownerSeatId;
        this.maxReveals = Math.max(0, maxReveals);
        if (this.maxReveals == 0) {
            this.finished = true;
            this.finishReason = "MAX_ZERO";
        }
    }

    public int ownerSeatId() {
        return ownerSeatId;
    }

    public int maxReveals() {
        return maxReveals;
    }

    public int revealCount() {
        return revealed.size();
    }

    public List<Card> revealed() {
        return List.copyOf(revealed);
    }

    public boolean hasReachedLimit() {
        return revealed.size() >= maxReveals;
    }

    public boolean isFinished() {
        return finished;
    }

    public String finishReason() {
        return finishReason;
    }

    /** 再亮 1 张；若已达上限或已结束或牌堆不可亮则返回 null 且不改变亮牌列表。 */
    public Card revealOne(GameEngine engine) {
        if (finished || engine == null) {
            return null;
        }
        if (hasReachedLimit()) {
            finish("LIMIT_REACHED");
            return null;
        }
        Card top = engine.takeTopForReveal();
        if (top == null) {
            finish("DECK_EMPTY");
            return null;
        }
        revealed.add(top);
        return top;
    }

    public void finish(String reason) {
        this.finished = true;
        this.finishReason = reason == null ? "DONE" : reason;
    }

    public String stateTrace() {
        StringBuilder uids = new StringBuilder();
        for (int i = 0; i < revealed.size(); i++) {
            if (i > 0) {
                uids.append(',');
            }
            uids.append(revealed.get(i).getUid());
        }
        return "DTRL|owner=" + ownerSeatId + ",max=" + maxReveals + ",cnt=" + revealed.size()
                + ",fin=" + finished + ",why=" + finishReason + ",uids=" + uids;
    }
}
