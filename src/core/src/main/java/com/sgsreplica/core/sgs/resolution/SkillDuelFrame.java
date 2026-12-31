package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

import java.util.Map;

/**
 * 离间技能决斗帧：虚拟决斗牌不进入手牌或弃牌堆，先压无懈窗口；未被抵消时按决斗循环由 target① 先出杀。
 * 伤害来源与击杀奖惩归属参与决斗的另一名男性（决斗双方），不归技能发动者。
 */
public final class SkillDuelFrame extends AbstractResolutionFrame {
    private final Card duelCard;
    private final int duelSourceSeatId;
    private final int firstShaSeatId;
    private int stage;
    private boolean cancelled;

    public SkillDuelFrame(Card duelCard, int duelSourceSeatId, int firstShaSeatId) {
        this.duelCard = duelCard;
        this.duelSourceSeatId = duelSourceSeatId;
        this.firstShaSeatId = firstShaSeatId;
    }

    @Override
    public String frameKind() {
        return "SkillDuel";
    }

    @Override
    public boolean step(GameEngine engine) {
        if (stage == 2) {
            return true;
        }
        Player source = engine.getState().getSeatById(duelSourceSeatId);
        Player target = engine.getState().getSeatById(firstShaSeatId);
        if (source == null || target == null || source.isDead() || target.isDead()) {
            return true;
        }
        if (stage == 0) {
            stage = 1;
            engine.getResolutionStack().push(new WuxieWindowFrame(duelCard, duelSourceSeatId,
                    firstShaSeatId, c -> cancelled = c));
            return false;
        }
        if (cancelled) {
            engine.getEventBus().publish(new GameEvent(EventType.CARD_CANCELLED, duelSourceSeatId,
                    firstShaSeatId, duelCard, 0, Map.of("scope", "skill_duel")));
            return true;
        }
        stage = 2;
        CardFrame.runDuelLoop(engine, source, target, duelCard);
        return false;
    }
}
