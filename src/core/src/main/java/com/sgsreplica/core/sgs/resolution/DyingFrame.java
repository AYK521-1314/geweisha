package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 濒死求桃子帧：插入结算栈执行，救回或死亡后弹栈，父帧按原游标继续结算。
 *
 * <p>从当前回合角色座位起按座位环顺序询问存活者；桃可救任意人，酒按官方 Jiu.lua/spell_desc 仅可自救。
 * 华佗急救转化桃（红色手牌或装备）与真桃并入同一次 PEACH 候选；回复量统一经 RECOVER 修正后加血（救援可 +1）。
 */
public final class DyingFrame extends AbstractResolutionFrame {
    private final int victimSeatId;
    private final int killerSeatId;
    private int cursorIndex;
    private int remaining;
    private boolean started;

    public DyingFrame(int victimSeatId) {
        this(victimSeatId, -1);
    }

    public DyingFrame(int victimSeatId, int killerSeatId) {
        this.victimSeatId = victimSeatId;
        this.killerSeatId = killerSeatId;
    }

    public int getVictimSeatId() {
        return victimSeatId;
    }

    @Override
    public String frameKind() {
        return "Dying";
    }

    @Override
    public boolean step(GameEngine engine) {
        GameState state = engine.getState();
        Player victim = state.getSeatById(victimSeatId);
        if (victim == null || victim.isDead() || victim.getHp() > 0) {
            if (started) {
                engine.getEventBus().publish(new GameEvent(EventType.DYING_END, victimSeatId, victimSeatId,
                        null, victim == null ? 0 : victim.getHp(), Map.of("saved", "true")));
            }
            return true;
        }
        if (!started) {
            started = true;
            cursorIndex = state.getCurrentPlayerIndex();
            remaining = state.getAliveCount();
            engine.getEventBus().publish(new GameEvent(EventType.DYING_START, victimSeatId, victimSeatId,
                    null, victim.getHp(), Map.of("turnSeatId", String.valueOf(state.getCurrentPlayer().getSeatId()))));
            engine.getSkillEngine().emit(TriggerTiming.DYING,
                    new SkillContext(engine, TriggerTiming.DYING)
                            .setActor(victim).setTarget(victim).setPurpose("dying")
                            .setNumeric("amount", 1 - victim.getHp()));
            if (victim.getHp() > 0 || victim.isDead() || state.isGameOver()) {
                // 不屈/涅槃等 DYING 钩子已直接将体力救回正值时：下一帧直接走 saved=true 弹栈，不额外求一次桃
                return false;
            }
        }
        if (remaining <= 0) {
            engine.killPlayer(victim, killerSeatId);
            engine.getEventBus().publish(new GameEvent(EventType.DYING_END, victimSeatId, victimSeatId,
                    null, victim.getHp(), Map.of("saved", "false")));
            return true;
        }
        int n = state.getSeats().size();
        int idx = -1;
        for (int k = 0; k < n; k++) {
            int cand = (cursorIndex + k) % n;
            if (!state.getSeats().get(cand).isDead()) {
                idx = cand;
                break;
            }
        }
        if (idx < 0) {
            return true;
        }
        cursorIndex = idx;
        Player responder = state.getSeats().get(idx);

        boolean selfDying = responder.getSeatId() == victim.getSeatId();
        boolean canTao = engine.getSkillEngine().canUsePeachInDying(responder, victim);
        List<Card> candidates = new ArrayList<>();
        if (canTao) {
            for (Card c : responder.getHand()) {
                if (c.isTao()) {
                    candidates.add(c);
                }
            }
        }
        if (selfDying) {
            for (Card c : responder.getHand()) {
                if (c.isJiu()) {
                    candidates.add(c);
                }
            }
        }
        List<Card> convTao = canTao
                ? engine.queryConvertibleMaterials(responder, Card.SPELL_TAO, "dying_peach") : List.of();
        List<Card> convJiu = selfDying
                ? engine.queryConvertibleMaterials(responder, Card.SPELL_JIU, "dying_jiu") : List.of();
        for (Card cc : convJiu) {
            if (candidates.stream().noneMatch(c -> c.getUid() == cc.getUid())) {
                candidates.add(cc);
            }
        }
        for (Card cc : convTao) {
            if (candidates.stream().noneMatch(c -> c.getUid() == cc.getUid())) {
                candidates.add(cc);
            }
        }
        if (candidates.isEmpty()) {
            return consumeResponder(engine, responder, null);
        }
        StringBuilder convUids = new StringBuilder();
        for (int i = 0; i < convTao.size(); i++) {
            if (i > 0) {
                convUids.append(',');
            }
            convUids.append(convTao.get(i).getUid());
        }
        boolean multiTao = canTao && engine.hasMultiMaterialConversionRule(Card.SPELL_TAO);
        Request req = Request.of(RequestType.PEACH, responder.getSeatId(), responder.getSeatId(),
                victim.getSeatId(), candidates, 0, multiTao ? 2 : 1, Map.of(
                        "victimHp", String.valueOf(victim.getHp()),
                        "canUseJiu", String.valueOf(selfDying),
                        "convertTaoUids", convUids.toString()));
        RequestDecision d = engine.askController(responder.getSeatId(), req);
        return consumeResponder(engine, responder, d, candidates, multiTao);
    }

    private boolean consumeResponder(GameEngine engine, Player responder, RequestDecision d,
                                     List<Card> candidates, boolean multiTao) {
        if (multiTao && d != null && d.getSelectedCardUids().size() >= 2) {
            Player victim = engine.getState().getSeatById(victimSeatId);
            if (victim != null && engine.consumeConvertedTaoInDying(responder, victim,
                    d.getSelectedCardUids(), candidates)) {
                if (victim.getHp() > 0) {
                    engine.getEventBus().publish(new GameEvent(EventType.DYING_END, victimSeatId,
                            victim.getSeatId(), null, victim.getHp(), Map.of("saved", "true")));
                    return true;
                }
                return false;
            }
        }
        Card chosen = engine.pickFromCandidates(candidates, d == null ? List.of() : d.getSelectedCardUids());
        return consumeResponder(engine, responder, chosen);
    }

    private boolean consumeResponder(GameEngine engine, Player responder, Card chosen) {
        GameState state = engine.getState();
        Player victim = state.getSeatById(victimSeatId);
        if (chosen != null && victim != null && !chosen.hasConvertView()
                && (chosen.getOriginalSpellId() == Card.SPELL_TAO
                || (responder.getSeatId() == victim.getSeatId()
                && chosen.getOriginalSpellId() == Card.SPELL_JIU))
                && responder.getHand().remove(chosen)) {
            state.getDiscardPile().add(chosen);
            engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, responder.getSeatId(),
                    victim.getSeatId(), chosen, 1, Map.of("respond",
                            chosen.isJiu() ? "dying_jiu" : "dying_peach")));
            engine.recoverHp(victim, responder, 1, "dying_save");
            if (victim.getHp() > 0) {
                engine.getEventBus().publish(new GameEvent(EventType.DYING_END, victimSeatId,
                        victim.getSeatId(), null, victim.getHp(), Map.of("saved", "true")));
                return true;
            }
            return false;
        }
        if (chosen != null && victim != null && !chosen.hasConvertView()
                && selfDyingConsumeAllowed(responder, victim) && chosen.getOriginalSpellId() != Card.SPELL_JIU
                && engine.consumeConvertedJiuInDying(responder, victim, chosen)) {
            if (victim.getHp() > 0) {
                engine.getEventBus().publish(new GameEvent(EventType.DYING_END, victimSeatId,
                        victim.getSeatId(), null, victim.getHp(), Map.of("saved", "true")));
                return true;
            }
            return false;
        }
        if (chosen != null && victim != null && !chosen.hasConvertView()
                && chosen.getOriginalSpellId() != Card.SPELL_TAO
                && engine.consumeConvertedTaoInDying(responder, victim, chosen)) {
            if (victim.getHp() > 0) {
                engine.getEventBus().publish(new GameEvent(EventType.DYING_END, victimSeatId,
                        victim.getSeatId(), null, victim.getHp(), Map.of("saved", "true")));
                return true;
            }
            return false;
        }
        // 本轮放弃：移到下一家并扣减剩余可问人数
        remaining--;
        cursorIndex = (cursorIndex + 1) % Math.max(1, state.getSeats().size());
        return false;
    }

    private static boolean selfDyingConsumeAllowed(Player responder, Player victim) {
        return responder != null && victim != null && responder.getSeatId() == victim.getSeatId();
    }
}
