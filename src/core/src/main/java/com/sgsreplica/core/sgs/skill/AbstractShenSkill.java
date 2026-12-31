package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 神将技能公共基类：封装 aliveOwner/确定性询问/存活目标列表/限定技与觉醒标记读写。 */
abstract class AbstractShenSkill extends BaseGeneralSkill {

    AbstractShenSkill(int skillId, String name, Set<SkillTag> tags, int microPhase, TriggerTiming... timings) {
        super(skillId, name, tags, microPhase, timings);
    }

    protected final Player owner(SkillContext ctx) {
        return ownerOf(ctx);
    }

    protected static List<Player> allAlive(GameState state) {
        List<Player> out = new ArrayList<>();
        if (state != null) {
            for (Player p : state.getSeats()) {
                if (!p.isDead()) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    protected static List<Player> othersAlive(GameState state, Player self) {
        List<Player> out = new ArrayList<>();
        if (state != null && self != null) {
            for (Player p : state.getSeats()) {
                if (!p.isDead() && p.getSeatId() != self.getSeatId()) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    protected static boolean limitedAvailable(SkillContext ctx) {
        return !ctx.getBoolean("probeOnly") && (ctx.getSkillState() == null
                || !ctx.getSkillState().isLimitedUsed());
    }

    protected static void markLimitedUsed(SkillContext ctx) {
        if (ctx.getSkillState() != null) {
            ctx.getSkillState().setLimitedUsed(true);
        }
    }

    protected static boolean awakened(SkillContext ctx) {
        return ctx.getSkillState() != null && ctx.getSkillState().isAwakened();
    }

    protected static void markAwakened(SkillContext ctx) {
        if (ctx.getSkillState() != null) {
            ctx.getSkillState().setAwakened(true);
        }
    }

    protected final boolean yes(GameEngine engine, SkillContext ctx, String purpose, Player target, Card anchor) {
        return ShenSkillSupport.confirm(engine, ctx.getOwnerSeatId(), purpose, target, anchor);
    }

    protected final String opt(GameEngine engine, SkillContext ctx, String purpose,
                               List<String> options, Card anchor) {
        return ShenSkillSupport.option(engine, ctx.getOwnerSeatId(), purpose, options, anchor);
    }

    protected final List<Integer> seats(GameEngine engine, SkillContext ctx, String purpose,
                                        List<Player> candidates, int min, int max) {
        return ShenSkillSupport.chooseSeats(engine, ctx.getOwnerSeatId(), purpose, candidates, min, max);
    }

    protected final List<Card> cards(GameEngine engine, SkillContext ctx, String purpose,
                                     List<Card> candidates, int min, int max) {
        return ShenSkillSupport.chooseCards(engine, ctx.getOwnerSeatId(), purpose, candidates, min, max);
    }

    /** 判定本时机是否属于本人（绑定座位）触发，避免同座位共享技能时误触。 */
    protected static boolean isOwnerEvent(SkillContext ctx, Player actor) {
        return aliveOwner(ctx) && actor != null && actor.getSeatId() == ctx.getOwnerSeatId();
    }
}
