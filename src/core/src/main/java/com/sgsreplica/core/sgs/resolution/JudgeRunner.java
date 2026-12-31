package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.skill.JudgeContext;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;

/**
 * 统一判定执行器：翻牌一次 -> JUDGE_REPLACE 改判窗口（可多次替换）-> 一次结果判定 -> 一次 JUDGE_AFTER。
 *
 * <p>改判是替换 effectiveFlipped 而非重判：全程只从摸牌堆翻 1 张牌、只发 1 次 JUDGE_FLIP；
 * 替换牌若仍在某角色手牌中会被移出并放入弃牌堆，原翻出判定牌也只入弃牌堆一次。
 */
public final class JudgeRunner {
    /** 一次判定的结果摘要。 */
    public record Result(Card sourceCard, Card initialFlipped, Card effectiveFlipped,
                         boolean success, boolean replaced) {
    }

    public Result run(GameEngine engine, Player owner, Card sourceCard, String judgeKind,
                      boolean sourceToDiscard, BiFunction<Card, Player, Boolean> predicate) {
        String kind = judgeKind == null ? "judge" : judgeKind;
        Map<String, String> flipAttrs = Map.of("judgeKind", kind);
        engine.getEventBus().publish(new GameEvent(EventType.JUDGE_BEFORE, owner.getSeatId(), 0, sourceCard,
                0, Map.of("judgeKind", kind)));
        engine.getSkillEngine().emit(TriggerTiming.JUDGE_BEFORE, new SkillContext(engine, TriggerTiming.JUDGE_BEFORE)
                .setActor(owner).setTarget(owner).setCard(sourceCard).setPurpose(kind));

        Card initialFlipped = engine.drawOneForJudgeCard();
        engine.getEventBus().publish(new GameEvent(EventType.JUDGE_FLIP, owner.getSeatId(), 0, initialFlipped,
                0, flipAttrs));

        JudgeContext judgeCtx = new JudgeContext(owner, sourceCard, initialFlipped, kind);
        engine.getSkillEngine().emit(TriggerTiming.JUDGE_REPLACE, new SkillContext(engine, TriggerTiming.JUDGE_REPLACE)
                .setActor(owner).setTarget(owner).setCard(sourceCard).setJudge(judgeCtx).setPurpose(kind));

        Card effective = judgeCtx.getEffectiveFlipped() != null ? judgeCtx.getEffectiveFlipped() : initialFlipped;
        if (sourceToDiscard && !containsSameCard(engine.getState().getDiscardPile(), sourceCard)) {
            engine.getState().getDiscardPile().add(sourceCard);
        }
        if (judgeCtx.isReplaced()) {
            placeReplacedCard(engine, judgeCtx, initialFlipped);
            for (Card replaced : judgeCtx.getReplacedHistory()) {
                placeReplacedCard(engine, judgeCtx, replaced);
            }
        }
        if (!containsSameCard(engine.getState().getDiscardPile(), effective)) {
            engine.getState().getDiscardPile().add(effective);
        }

        // 红颜等持有者花色规则：判定结果判断期间临时按有效花色解释（含闪电黑桃视为红桃不命中），结束后恢复
        com.sgsreplica.core.sgs.model.Suit origEffSuit = effective.getEffectiveSuit();
        com.sgsreplica.core.sgs.model.Suit adjSuit = engine.getSkillEngine().effectiveSuitOf(owner, effective);
        boolean tempOverride = adjSuit != null && adjSuit != origEffSuit;
        if (tempOverride) {
            effective.setTemporarySuitOverride(adjSuit);
        }
        boolean success;
        try {
            success = Boolean.TRUE.equals(predicate.apply(effective, owner));
        } finally {
            if (tempOverride) {
                effective.setTemporarySuitOverride(origEffSuit);
            }
        }
        Map<String, String> afterAttrs = new TreeMap<>();
        afterAttrs.put("result", String.valueOf(success));
        afterAttrs.put("judgeKind", kind);
        afterAttrs.put("replaced", String.valueOf(judgeCtx.isReplaced()));
        afterAttrs.put("effectiveUid", String.valueOf(effective.getUid()));
        engine.getEventBus().publish(new GameEvent(EventType.JUDGE_AFTER, owner.getSeatId(), 0, sourceCard,
                success ? 1 : 0, afterAttrs));
        engine.getSkillEngine().emit(TriggerTiming.JUDGE_AFTER, new SkillContext(engine, TriggerTiming.JUDGE_AFTER)
                .setActor(owner).setTarget(owner).setCard(sourceCard).setJudge(judgeCtx).setPurpose(kind)
                .setNumeric("result", success ? 1 : 0));
        return new Result(sourceCard, initialFlipped, effective, success, judgeCtx.isReplaced());
    }

    private static void placeReplacedCard(GameEngine engine, JudgeContext ctx, Card card) {
        if (card == null) {
            return;
        }
        Integer receiverSeat = ctx.getExchangedCardReceiverSeat(card.getUid());
        if (receiverSeat != null) {
            Player receiver = engine.getState().getSeatById(receiverSeat);
            engine.getState().getDiscardPile().removeIf(c -> c == card || c.getUid() == card.getUid());
            if (receiver != null && !receiver.isDead()
                    && receiver.getHand().stream().noneMatch(c -> c.getUid() == card.getUid())) {
                receiver.getHand().add(card);
                engine.getSkillEngine().notifyCardGained(receiver, List.of(card), "judge_exchange");
            }
            return;
        }
        removeFromAnyHand(engine, card);
        if (!containsSameCard(engine.getState().getDiscardPile(), card)) {
            engine.getState().getDiscardPile().add(card);
        }
    }

    private static boolean containsSameCard(List<Card> pile, Card target) {
        for (Card c : pile) {
            if (c == target || c.getUid() == target.getUid()) {
                return true;
            }
        }
        return false;
    }

    private static void removeFromAnyHand(GameEngine engine, Card card) {
        for (Player p : engine.getState().getSeats()) {
            p.getHand().removeIf(c -> c == card || c.getUid() == card.getUid());
        }
    }
}
