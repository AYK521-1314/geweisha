package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

import java.util.Map;

/**
 * 延时锦囊判定帧（控制器模式）：先压入无懈窗口（对应 WuXieKeJi.lua 即将判定提示），
 * 未被抵消再发 JUDGE_BEFORE / JUDGE_FLIP / JUDGE_AFTER 并执行判定效果；被抵消时乐/兵粮入弃牌堆，闪电直接传下家。
 */
public final class JudgeCardFrame extends AbstractResolutionFrame {
    private final int ownerSeatId;
    private final Card judgeCard;
    private int stage;
    private boolean cancelled;

    public JudgeCardFrame(int ownerSeatId, Card judgeCard) {
        this.ownerSeatId = ownerSeatId;
        this.judgeCard = judgeCard;
    }

    @Override
    public String frameKind() {
        return "Judge:" + judgeCard.getName();
    }

    @Override
    public boolean step(GameEngine engine) {
        // stage == 2：判定效果已施加且本帧已是栈顶（其上子帧均已弹栈），直接弹栈不重复判定
        if (stage == 2) {
            return true;
        }
        Player owner = engine.getState().getSeatById(ownerSeatId);
        if (owner == null || owner.isDead()) {
            if (owner != null) {
                owner.getJudgeArea().remove(judgeCard);
            }
            judgeCard.clearConvertView();
            if (!engine.getState().getDiscardPile().contains(judgeCard)) {
                engine.getState().getDiscardPile().add(judgeCard);
            }
            return true;
        }
        if (stage == 0) {
            stage = 1;
            engine.getResolutionStack().push(new WuxieWindowFrame(judgeCard, ownerSeatId, ownerSeatId,
                    c -> cancelled = c));
            return false;
        }
        owner.getJudgeArea().remove(judgeCard);
        if (cancelled) {
            // 依官方 FAQ：无懈抵消极闪电不弃置而是直接移到下家判定区；只有乐不思蜀/兵粮寸断被无懈后入弃牌堆
            String disposition;
            if (judgeCard.isLightning()) {
                disposition = "pass_lightning";
                engine.passLightningToNext(owner, judgeCard);
            } else {
                disposition = "discard";
                engine.discardJudgeCard(judgeCard);
            }
            engine.getEventBus().publish(new GameEvent(EventType.CARD_CANCELLED, ownerSeatId, ownerSeatId,
                    judgeCard, 0, Map.of("scope", "judge", "disposition", disposition)));
            judgeCard.clearConvertView();
            return true;
        }
        JudgeRunner.Result result = new JudgeRunner().run(engine, owner, judgeCard, "delayed_trick", true,
                (flip, o) -> engine.getJudgeEffect().isSuccess(judgeCard, flip, o));
        engine.getJudgeEffect().applyEffect(engine, owner, judgeCard, result.success());
        judgeCard.clearConvertView();
        // 闪电命中可能压入濒死子帧，先让子帧执行完再弹本帧
        stage = 2;
        return false;
    }
}
