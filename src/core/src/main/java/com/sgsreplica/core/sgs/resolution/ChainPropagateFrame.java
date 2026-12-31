package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.List;

/** 铁索属性伤害传导子帧：每步结算一名其余连环角色，其濒死子帧优先压栈并先结算完毕再处理下一人。 */
public final class ChainPropagateFrame extends AbstractResolutionFrame {
    private final List<Integer> otherSeatIds;
    private final int sourceSeatId;
    private final int amount;
    private final String nature;
    private final Card sourceCard;
    private int cursor;

    public ChainPropagateFrame(List<Integer> otherSeatIds, int sourceSeatId, int amount,
                               String nature, Card sourceCard) {
        this.otherSeatIds = new ArrayList<>(otherSeatIds);
        this.sourceSeatId = sourceSeatId;
        this.amount = amount;
        this.nature = nature;
        this.sourceCard = sourceCard;
    }

    @Override
    public String frameKind() {
        return "ChainPropagate";
    }

    @Override
    public boolean step(GameEngine engine) {
        while (cursor < otherSeatIds.size()) {
            Player p = engine.getState().getSeatById(otherSeatIds.get(cursor++));
            if (p != null && !p.isDead()) {
                Player src = sourceSeatId > 0 ? engine.getState().getSeatById(sourceSeatId) : null;
                engine.dealDamage(p, src, amount, nature, sourceCard);
                return false;
            }
        }
        return true;
    }
}
