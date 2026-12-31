package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

/**
 * 判定上下文：在 JUDGE_REPLACE 窗口承载“已翻出的判定牌 -> 生效判定牌”的替换状态。
 *
 * <p>改判是替换 effectiveFlipped 而不是重新抽牌；JudgeRunner 只翻一次牌、只发一次 JUDGE_FLIP。
 */
public final class JudgeContext {
    private final Player owner;
    private final Card sourceCard;
    private final Card initialFlipped;
    private Card effectiveFlipped;
    private int replacerSeatId = -1;
    private boolean replaced;
    private final String judgeKind;
    private final java.util.Set<Integer> replacerSeats = new java.util.HashSet<>();
    private final java.util.List<Card> replacedHistory = new java.util.ArrayList<>();
    private final java.util.Map<Integer, Integer> exchangedOldCardToSeat = new java.util.HashMap<>();

    public JudgeContext(Player owner, Card sourceCard, Card initialFlipped, String judgeKind) {
        this.owner = owner;
        this.sourceCard = sourceCard;
        this.initialFlipped = initialFlipped;
        this.effectiveFlipped = initialFlipped;
        this.judgeKind = judgeKind == null ? "skill" : judgeKind;
    }

    /** 用一张新判定牌替换当前生效判定牌（不重翻牌堆）。 */
    public void replaceJudgeCard(Card newCard, int bySeatId) {
        if (newCard == null) {
            return;
        }
        this.effectiveFlipped = newCard;
        this.replacerSeatId = bySeatId;
        this.replaced = true;
        if (bySeatId >= 0) {
            this.replacerSeats.add(bySeatId);
        }
        if (!this.replacedHistory.contains(newCard)) {
            this.replacedHistory.add(newCard);
        }
    }

    /** 鬼道式交换改判：新牌替换生效判定牌，被换下的旧判定牌归 bySeatId 收入手牌（不入弃牌堆）。 */
    public void exchangeJudgeCard(Card newCard, int bySeatId) {
        Card old = this.effectiveFlipped;
        if (old != null && bySeatId >= 0) {
            exchangedOldCardToSeat.put(old.getUid(), bySeatId);
        }
        replaceJudgeCard(newCard, bySeatId);
    }

    public Integer getExchangedCardReceiverSeat(int cardUid) {
        return exchangedOldCardToSeat.get(cardUid);
    }

    public Player getOwner() {
        return owner;
    }

    public Card getSourceCard() {
        return sourceCard;
    }

    public Card getInitialFlipped() {
        return initialFlipped;
    }

    public Card getEffectiveFlipped() {
        return effectiveFlipped;
    }

    public int getReplacerSeatId() {
        return replacerSeatId;
    }

    public boolean isReplaced() {
        return replaced;
    }

    /** 指定座位是否已在本次判定中执行过改判（多人改判每人单次判定限一次）。 */
    public boolean hasReplacedBy(int seatId) {
        return replacerSeats.contains(seatId);
    }

    /** 本窗口依次参与替换的牌快照（供判定结束后统一清理弃牌，每张只入弃牌堆一次）。 */
    public java.util.List<Card> getReplacedHistory() {
        return java.util.List.copyOf(replacedHistory);
    }

    public String getJudgeKind() {
        return judgeKind;
    }
}
