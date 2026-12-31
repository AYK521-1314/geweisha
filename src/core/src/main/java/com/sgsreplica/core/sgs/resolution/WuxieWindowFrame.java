package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.SkillCodes;
import com.sgsreplica.core.sgs.rule.TrickRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 无懈链窗口子帧：对某个锦囊的某个目标效果（或无懈本身/延时锦囊即将判定）进行嵌套无懈。
 *
 * <p>链上第 0 张无懈抵消目标对象，第 1 张无懈抵消第 0 张，依此类推；
 * 从当前回合角色座位起按座位环序询问，每出一张新无懈重新计一圈 pass；
 * 一圈存活角色全部 pass（或超时默认）则链终止，按链长奇偶判定是否抵消，并把所有无懈牌置入弃牌堆。
 */
public final class WuxieWindowFrame extends AbstractResolutionFrame {
    private static final int MAX_INNER_LOOP = 4096;

    private final Card ownerCard;
    private final int ownerSourceSeatId;
    private final int scopeTargetSeatId;
    private final Consumer<Boolean> outcome;

    private final List<Card> chain = new ArrayList<>();
    private final List<Integer> chainSeats = new ArrayList<>();
    private int cursorIndex;
    private int askedSinceLastWuxie;
    private boolean started;

    public WuxieWindowFrame(Card ownerCard, int ownerSourceSeatId, int scopeTargetSeatId,
                            Consumer<Boolean> outcome) {
        this.ownerCard = ownerCard;
        this.ownerSourceSeatId = ownerSourceSeatId;
        this.scopeTargetSeatId = scopeTargetSeatId;
        this.outcome = outcome;
    }

    @Override
    public String frameKind() {
        return "WuxieWindow";
    }

    @Override
    public boolean step(GameEngine engine) {
        // 防御性收口：无懈只能响应锦囊，基本牌/装备牌即使被直接构造窗口也立即以未抵消退出且不发请求
        if (!TrickRules.canBeWuxieTarget(ownerCard)) {
            outcome.accept(false);
            return true;
        }
        if (chain.isEmpty()
                && (engine.isWuxieProhibitedOnScope(engine.getState().getSeatById(scopeTargetSeatId), ownerCard)
                    || engine.getSkillEngine().isResponseForbidden(ownerCard))) {
            outcome.accept(false);
            return true;
        }
        GameState state = engine.getState();
        List<Player> seats = state.getSeats();
        int n = seats.size();
        if (n == 0) {
            outcome.accept(false);
            return true;
        }
        if (!started) {
            started = true;
            cursorIndex = findNextAliveIndex(seats, state.getCurrentPlayerIndex());
            if (cursorIndex < 0) {
                cursorIndex = 0;
            }
        }
        for (int guard = 0; guard < MAX_INNER_LOOP; guard++) {
            int aliveNow = state.getAliveCount();
            if (aliveNow == 0 || askedSinceLastWuxie >= aliveNow) {
                return finishChain(state);
            }
            int idx = findNextAliveIndex(seats, cursorIndex);
            if (idx < 0) {
                return finishChain(state);
            }
            Player p = seats.get(idx);
            cursorIndex = (idx + 1) % n;

            boolean cardEnable = !p.hasState(TrickRules.STATE_WUXIE_FORBID);
            boolean fuYan = p.hasSkill(SkillCodes.FU_YAN);
            int limit = TrickRules.wuxieTargetLimit(true, cardEnable, fuYan);
            List<Card> candidates = new ArrayList<>();
            List<Card> convCandidates = new ArrayList<>();
            if (limit > 0) {
                for (Card c : p.getHand()) {
                    if (c.isWuxie()) {
                        candidates.add(c);
                    }
                }
                if (engine.getSkillEngine().hasListenerFor(com.sgsreplica.core.sgs.skill.TriggerTiming.CARD_CONVERT)) {
                    for (Card cc : engine.queryConvertibleMaterials(p,
                            com.sgsreplica.core.sgs.model.Card.SPELL_WUXIE, "wuxie")) {
                        if (candidates.stream().noneMatch(c -> c.getUid() == cc.getUid())) {
                            convCandidates.add(cc);
                            candidates.add(cc);
                        }
                    }
                }
            }
            if (candidates.isEmpty()) {
                askedSinceLastWuxie++;
                continue;
            }
            StringBuilder convIds = new StringBuilder();
            for (Card cc : convCandidates) {
                convIds.append(convIds.length() == 0 ? "" : ",").append(cc.getUid());
            }
            Card topCountered = chain.isEmpty() ? ownerCard : chain.get(chain.size() - 1);
            Request req = Request.of(RequestType.NULLIFICATION, p.getSeatId(), ownerSourceSeatId,
                    scopeTargetSeatId, candidates, 0, 1, Map.of(
                            "chainDepth", String.valueOf(chain.size()),
                            "targetCardUid", String.valueOf(topCountered.getUid()),
                            "targetCardName", topCountered.getName(),
                            "convertWuxieUids", convIds.toString(),
                            "scopeTargetSeatId", String.valueOf(scopeTargetSeatId)));
            RequestDecision d = engine.askController(p.getSeatId(), req);
            Card chosen;
            if (d.getSelectedCardUids().size() >= 2) {
                chosen = engine.consumeConvertedWuxieMaterials(p, d.getSelectedCardUids(), candidates);
                if (chosen != null && !engine.runDeclaredPlayGuards(p, chosen, List.of(chosen), "wuxie")) {
                    chosen = null;
                }
            } else {
                chosen = engine.pickFromCandidates(candidates, d.getSelectedCardUids());
                if (chosen != null && !chosen.isWuxie()) {
                    chosen = consumeConvertedWuxie(engine, p, chosen);
                    if (chosen != null && !engine.runDeclaredPlayGuards(p, chosen, List.of(chosen), "wuxie")) {
                        chosen = null;
                    }
                }
            }
            if (chosen != null) {
                p.getHand().remove(chosen);
                int counterTargetSeat = chain.isEmpty() ? scopeTargetSeatId : chainSeats.get(chain.size() - 1);
                chain.add(chosen);
                chainSeats.add(p.getSeatId());
                askedSinceLastWuxie = 0;
                engine.getEventBus().publish(new GameEvent(EventType.CARD_USE, p.getSeatId(), counterTargetSeat,
                        chosen, chain.size(), Map.of("chainDepth", String.valueOf(chain.size()),
                                "counterForCardUid", String.valueOf(topCountered.getUid()))));
                return false;
            }
            askedSinceLastWuxie++;
        }
        throw new IllegalStateException("无懈窗口内部询问超过保护次数");
    }

    private boolean finishChain(GameState state) {
        boolean cancelled = chain.size() % 2 == 1;
        for (Card c : chain) {
            c.clearConvertView();
            if (!state.getDiscardPile().contains(c)) {
                state.getDiscardPile().add(c);
            }
        }
        outcome.accept(cancelled);
        return true;
    }

    /** 转化无懈消耗：手牌移除或装备槽卸下（卸下装备触发枭姬/白银等），应用无懈视图并入 chain 后统一清视图入弃牌堆。 */
    private static Card consumeConvertedWuxie(GameEngine engine, Player p, Card chosen) {
        boolean inHand = p.getHand().remove(chosen);
        boolean detached = false;
        if (!inHand) {
            for (com.sgsreplica.core.sgs.model.EquipSlot slot : com.sgsreplica.core.sgs.model.EquipSlot.values()) {
                if (p.getEquipment(slot).isPresent() &&
            p.getEquipment(slot).get().getCard().getUid() == chosen.getUid()) {
                    engine.removeEquipment(p, slot, "wuxie_convert",
                            com.sgsreplica.core.sgs.model.EquipDest.DETACHED, null);
                    detached = true;
                    break;
                }
            }
        }
        if (!inHand && !detached) {
            return null;
        }
        String skillKey = "wuxie_convert";
        for (com.sgsreplica.core.sgs.skill.ConversionRule r :
                engine.queryConversionRules(p, com.sgsreplica.core.sgs.model.Card.SPELL_WUXIE, "wuxie")) {
            if (r.matches(chosen)) {
                skillKey = r.getSkillKey();
                break;
            }
        }
        chosen.applyConvertView(com.sgsreplica.core.sgs.model.Card.SPELL_WUXIE, "无懈可击", "normal", skillKey);
        engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, p.getSeatId(), 0, chosen, 1,
                Map.of("respond", "wuxie_convert", "origSpellId", String.valueOf(chosen.getOriginalSpellId()),
                        "suit", chosen.getSuit().name())));
        if (inHand) {
            engine.getSkillEngine().notifyCardLost(p, List.of(chosen), "wuxie_convert");
        }
        return chosen;
    }

    private static int findNextAliveIndex(List<Player> seats, int from) {
        int n = seats.size();
        if (n == 0) {
            return -1;
        }
        for (int k = 0; k < n; k++) {
            int idx = Math.floorMod(from + k, n);
            if (!seats.get(idx).isDead()) {
                return idx;
            }
        }
        return -1;
    }
}
