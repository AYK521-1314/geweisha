package com.sgsreplica.core.sgs.session;

/**
 * 统一操作意图（T3，为 M3.5 安卓打包铺路）：UI 键盘/鼠标/触控只产生意图，不直接调用规则引擎。
 *
 * <p>六类核心意图：选牌、选目标、响应出牌、确认（可携带选项/动作标识）、取消（清草稿或放弃响应）、结束阶段。
 */
public final class OperationIntent {
    public enum Kind {
        /** 选牌：切换草稿中某张候选牌的选中状态。 */
        SELECT_CARD,
        /** 选目标：选中/切换目标座位。 */
        SELECT_TARGET,
        /** 响应出牌：以指定响应牌立即提交一次响应（快捷打出闪/杀/桃等）。 */
        RESPOND_CARD,
        /** 确认：提交当前草稿；option 非空时作为动作或选项标识（如 zhiHeng/HEART/heal 等）。 */
        CONFIRM,
        /** 取消：清除当前草稿；在响应/确认类请求中草稿为空时表示放弃本次响应。 */
        CANCEL,
        /** 结束阶段：提交 pass 结束当前出牌阶段（或在响应类请求中表示跳过响应）。 */
        END_PHASE
    }

    private final Kind kind;
    private final Integer cardUid;
    private final Integer targetSeatId;
    private final String option;
    private final java.util.List<Integer> draftCardUids;
    private final java.util.List<Integer> draftTargetSeatIds;

    public OperationIntent(Kind kind, Integer cardUid, Integer targetSeatId, String option) {
        this(kind, cardUid, targetSeatId, option, null, null);
    }

    private OperationIntent(Kind kind, Integer cardUid, Integer targetSeatId, String option,
                            java.util.List<Integer> draftCardUids, java.util.List<Integer> draftTargetSeatIds) {
        if (kind == null) {
            throw new IllegalArgumentException("操作意图类型不能为空");
        }
        this.kind = kind;
        this.cardUid = cardUid;
        this.targetSeatId = targetSeatId;
        this.option = option;
        this.draftCardUids = draftCardUids == null ? null : java.util.List.copyOf(draftCardUids);
        this.draftTargetSeatIds = draftTargetSeatIds == null ? null : java.util.List.copyOf(draftTargetSeatIds);
    }

    /** 一次成型提交意图（仍走 CONFIRM 状态机分支，用于自动演示/脚本以意图驱动批量选牌选目标后确认）。 */
    public static OperationIntent submit(java.util.List<Integer> cardUids, java.util.List<Integer> targetSeatIds,
                                         String actionOption) {
        return new OperationIntent(Kind.CONFIRM, null, null, actionOption, cardUids, targetSeatIds);
    }

    public java.util.List<Integer> getDraftCardUids() {
        return draftCardUids;
    }

    public java.util.List<Integer> getDraftTargetSeatIds() {
        return draftTargetSeatIds;
    }

    public static OperationIntent selectCard(int cardUid) {
        return new OperationIntent(Kind.SELECT_CARD, cardUid, null, null);
    }

    public static OperationIntent selectTarget(int targetSeatId) {
        return new OperationIntent(Kind.SELECT_TARGET, null, targetSeatId, null);
    }

    public static OperationIntent respondCard(int cardUid) {
        return new OperationIntent(Kind.RESPOND_CARD, cardUid, null, null);
    }

    public static OperationIntent respondCardOption(int cardUid, String option) {
        return new OperationIntent(Kind.RESPOND_CARD, cardUid, null, option);
    }

    public static OperationIntent confirm() {
        return new OperationIntent(Kind.CONFIRM, null, null, null);
    }

    public static OperationIntent confirmOption(String option) {
        return new OperationIntent(Kind.CONFIRM, null, null, option);
    }

    public static OperationIntent cancel() {
        return new OperationIntent(Kind.CANCEL, null, null, null);
    }

    public static OperationIntent endPhase() {
        return new OperationIntent(Kind.END_PHASE, null, null, null);
    }

    public Kind getKind() {
        return kind;
    }

    public Integer getCardUid() {
        return cardUid;
    }

    public Integer getTargetSeatId() {
        return targetSeatId;
    }

    public String getOption() {
        return option;
    }
}
