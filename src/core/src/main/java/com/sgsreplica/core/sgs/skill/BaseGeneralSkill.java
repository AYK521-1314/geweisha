package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 武将技能公共基类：封装 CONFIRM 询问、上下文牌解析、转化规则汇总等通用逻辑。 */
abstract class BaseGeneralSkill extends AbstractSkill {

    protected BaseGeneralSkill(int skillId, String name, Set<SkillTag> tags, int microPhase,
                                  TriggerTiming... timings) {
        super("general-" + skillId, name, skillId, tags, microPhase, timings);
    }

    protected static Player ownerOf(SkillContext ctx) {
        return ctx.getOwner() != null ? ctx.getOwner() : ctx.getState().getSeatById(ctx.getOwnerSeatId());
    }

    protected static boolean aliveOwner(SkillContext ctx) {
        Player o = ownerOf(ctx);
        return o != null && !o.isDead();
    }

    protected static boolean isOwnPlayPhase(SkillContext ctx, Player owner) {
        return owner != null && !owner.isDead() && ctx.getTiming() == TriggerTiming.ACTIVE_SKILL
                && ctx.getState().getPhase() == Phase.PLAY
                && ctx.getState().getCurrentPlayer() != null
                && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId();
    }

    /** 是否本人出牌阶段（不限触发时机；供 CARD_CONVERT 主动转化技判定回合与阶段，区别于 ACTIVE_SKILL 专用判断）。 */
    protected static boolean isOwnerPlayStage(SkillContext ctx, Player owner) {
        return owner != null && !owner.isDead() && ctx.getState().getPhase() == Phase.PLAY
                && ctx.getState().getCurrentPlayer() != null
                && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId();
    }

    protected static Card anchorCard(SkillContext ctx, Player owner) {
        if (ctx.getCard() != null) {
            return ctx.getCard();
        }
        if (owner != null && !owner.getHand().isEmpty()) {
            return owner.getHand().get(0);
        }
        List<Card> top = ctx.getEngine().peekDrawPileTop(1);
        return top.isEmpty() ? null : top.get(0);
    }

    protected boolean askConfirm(SkillContext ctx, String purpose, Player target, Card anchor) {
        Player owner = ownerOf(ctx);
        Card c = anchor != null ? anchor : anchorCard(ctx, owner);
        if (owner == null) {
            return false;
        }
        if (c == null) {
            return true;
        }
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose);
        attrs.put("skillId", String.valueOf(skillId()));
        attrs.put("generalSkill", "true");
        Request req = Request.of(RequestType.CONFIRM, owner.getSeatId(), owner.getSeatId(),
                target != null ? target.getSeatId() : owner.getSeatId(), List.of(c), 0, 1, attrs);
        RequestDecision d = ctx.getEngine().askController(owner.getSeatId(), req);
        return d != null && !d.getSelectedCardUids().isEmpty();
    }

    protected static void addConversionRule(SkillContext ctx, ConversionRule rule) {
        Object raw = ctx.get("conversionRules");
        List<ConversionRule> list = new ArrayList<>();
        if (raw instanceof List<?> r) {
            for (Object o : r) {
                if (o instanceof ConversionRule cr) {
                    list.add(cr);
                }
            }
        }
        list.add(rule);
        ctx.put("conversionRules", list);
    }

    protected static List<Integer> activeCardUids(SkillContext ctx) {
        Object raw = ctx.get("activeCardUids");
        List<Integer> out = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Integer i) {
                    out.add(i);
                }
            }
        }
        return out;
    }

    protected static List<Card> pickDistinct(List<Card> candidates, List<Integer> uids, int cap) {
        List<Card> out = new ArrayList<>();
        if (uids == null || candidates == null) {
            return out;
        }
        for (Integer uid : uids) {
            if (uid == null || out.size() >= cap) {
                continue;
            }
            for (Card c : candidates) {
                if (c.getUid() == uid && !out.contains(c)) {
                    out.add(c);
                    break;
                }
            }
        }
        return out;
    }

    protected static boolean cardUnclaimed(GameState state, Card card) {
        if (state == null || card == null || card.getUid() < 0) {
            return false;
        }
        for (Player p : state.getSeats()) {
            for (Card h : p.getHand()) {
                if (h == card || h.getUid() == card.getUid()) {
                    return false;
                }
            }
            for (EquipSlot slot : EquipSlot.values()) {
                if (p.getEquipment(slot).map(eq -> eq.getCard().getUid() == card.getUid()).orElse(false)) {
                    return false;
                }
            }
        }
        return true;
    }

    protected static void moveCardBetweenHands(Player from, Player to, Card card) {
        from.getHand().remove(card);
        to.getHand().add(card);
    }

    protected static List<Card> distinctCardsByUid(List<Card> cards) {
        List<Card> out = new ArrayList<>();
        Set<Integer> seen = new java.util.HashSet<>();
        for (Card c : cards) {
            if (c != null && seen.add(c.getUid())) {
                out.add(c);
            }
        }
        return out;
    }

    protected static void recordTransferTrace(SkillContext ctx, Player from, List<Card> cards,
                                              List<Integer> toSeats, String reason, Card anchor) {
        Map<String, String> attrs = new TreeMap<>();
        attrs.put("reason", reason);
        attrs.put("count", String.valueOf(cards.size()));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cards.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(cards.get(i).getUid());
        }
        attrs.put("cardUids", sb.toString());
        StringBuilder ts = new StringBuilder();
        for (int i = 0; i < toSeats.size(); i++) {
            if (i > 0) {
                ts.append(',');
            }
            ts.append(toSeats.get(i));
        }
        attrs.put("toSeats", ts.toString());
        ctx.getEngine().getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                com.sgsreplica.core.sgs.event.EventType.CARD_GIVE, from.getSeatId(),
                toSeats.isEmpty() ? from.getSeatId() : toSeats.get(0),
                anchor != null ? anchor : (cards.isEmpty() ? null : cards.get(0)), cards.size(), attrs));
    }
}
