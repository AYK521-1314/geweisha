package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 林山技能包内部通用辅助：确定性与控制器决策兼容的选人/选牌/问句、区域转移与弃置代价原语。 */
final class LinShanSkillSupport {
    private LinShanSkillSupport() {
    }

    static String csvSeats(List<Player> pool) {
        StringBuilder sb = new StringBuilder();
        for (Player p : pool) {
            sb.append(sb.length() == 0 ? "" : ",").append(p.getSeatId());
        }
        return sb.toString();
    }

    static List<Player> otherAlive(GameEngine e, Player self) {
        List<Player> out = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != self.getSeatId()) {
                out.add(p);
            }
        }
        out.sort((a, b) -> Integer.compare(a.getActionIndex(), b.getActionIndex()));
        return out;
    }

    static boolean isYesDecision(RequestDecision d, boolean defaultWhenPass) {
        if (d == null || "pass".equals(d.getAction())) {
            return defaultWhenPass;
        }
        String act = d.getAction();
        if (act == null || "no".equals(act) || "0".equals(act)) {
            return false;
        }
        return true;
    }

    static boolean askYes(GameEngine e, Player chooser, String purpose, Player target, boolean defaultWhenPass) {
        if (chooser == null || chooser.isDead()) {
            return false;
        }
        Card anchor = !chooser.getHand().isEmpty() ? chooser.getHand().get(0) : null;
        Map<String, String> attrs = Map.of("purpose", purpose.startsWith("ls_") ? purpose : "ls_yes:" + purpose);
        Request req = Request.of(RequestType.CONFIRM, chooser.getSeatId(), chooser.getSeatId(),
                target != null ? target.getSeatId() : chooser.getSeatId(),
                anchor != null ? List.of(anchor) : List.of(), 0, 1, attrs);
        RequestDecision d = e.askRawDecision(chooser.getSeatId(), req);
        return isYesDecision(d, defaultWhenPass);
    }

    static String askAction(GameEngine e, Player chooser, String purpose, String defaultAction) {
        Map<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose);
        Request req = Request.of(RequestType.CONFIRM, chooser.getSeatId(), chooser.getSeatId(),
                chooser.getSeatId(), List.of(), 0, 1, attrs);
        RequestDecision d = e.askRawDecision(chooser.getSeatId(), req);
        if (d == null || d.getAction() == null || "pass".equals(d.getAction())) {
            return defaultAction;
        }
        return d.getAction();
    }

    static Player pickSeat(GameEngine e, Player chooser, String purpose, List<Player> pool, boolean allowPass) {
        if (pool == null || pool.isEmpty()) {
            return null;
        }
        Set<Integer> allowed = new HashSet<>();
        for (Player p : pool) {
            allowed.add(p.getSeatId());
        }
        Request req = Request.of(RequestType.CONFIRM, chooser.getSeatId(), chooser.getSeatId(),
                pool.get(0).getSeatId(), List.of(), 0, 1,
                Map.of("purpose", purpose, "candidateSeats", csvSeats(pool)));
        RequestDecision d = e.askRawDecision(chooser.getSeatId(), req);
        if (d != null && !d.getTargetSeatIds().isEmpty() && allowed.contains(d.getTargetSeatIds().get(0))) {
            for (Player p : pool) {
                if (p.getSeatId() == d.getTargetSeatIds().get(0)) {
                    return p;
                }
            }
        }
        if (d != null && allowPass && "pass".equals(d.getAction())) {
            return null;
        }
        if (d != null && d.getAction() != null) {
            try {
                int sid = Integer.parseInt(d.getAction());
                for (Player p : pool) {
                    if (p.getSeatId() == sid) {
                        return p;
                    }
                }
            } catch (NumberFormatException ignored) {
                // 非数字动作走确定性首候选
            }
        }
        return pool.get(0);
    }

    static List<Player> pickMultiSeats(GameEngine e, Player chooser, String purpose, List<Player> pool,
                                       int min, int max, boolean allowPass) {
        if (pool == null || pool.isEmpty()) {
            return List.of();
        }
        Set<Integer> allowed = new HashSet<>();
        for (Player p : pool) {
            allowed.add(p.getSeatId());
        }
        Map<String, String> attrs = Map.of("purpose", purpose, "candidateSeats", csvSeats(pool),
                "minCnt", String.valueOf(min), "maxCnt", String.valueOf(max));
        Request req = Request.of(RequestType.CONFIRM, chooser.getSeatId(), chooser.getSeatId(),
                pool.get(0).getSeatId(), List.of(), 0, 1, attrs);
        RequestDecision d = e.askRawDecision(chooser.getSeatId(), req);
        List<Player> picked = new ArrayList<>();
        if (d != null) {
            for (Integer sid : d.getTargetSeatIds()) {
                if (sid != null && allowed.contains(sid) && picked.stream().noneMatch(p -> p.getSeatId() == sid)) {
                    for (Player p : pool) {
                        if (p.getSeatId() == sid) {
                            picked.add(p);
                        }
                    }
                }
            }
            if (picked.isEmpty() && allowPass && "pass".equals(d.getAction())) {
                return List.of();
            }
        }
        if (picked.size() < min) {
            for (Player p : pool) {
                if (picked.size() >= min) {
                    break;
                }
                if (picked.stream().noneMatch(x -> x.getSeatId() == p.getSeatId())) {
                    picked.add(p);
                }
            }
        }
        while (picked.size() > max && !picked.isEmpty()) {
            picked.remove(picked.size() - 1);
        }
        return picked;
    }

    static Card pickCard(GameEngine e, Player chooser, String purpose, List<Card> pool, boolean allowPass) {
        if (pool == null || pool.isEmpty()) {
            return null;
        }
        List<Card> copy = List.copyOf(pool);
        Request req = Request.of(RequestType.CHOOSE_CARDS, chooser.getSeatId(), chooser.getSeatId(),
                chooser.getSeatId(), copy, allowPass ? 0 : 1, 1, Map.of("purpose", purpose));
        RequestDecision d = e.askController(chooser.getSeatId(), req);
        if (d != null && !d.getSelectedCardUids().isEmpty()) {
            for (Card c : copy) {
                if (c.getUid() == d.getSelectedCardUids().get(0)) {
                    return c;
                }
            }
        }
        return allowPass ? null : copy.get(0);
    }

    static List<Card> pickCards(GameEngine e, Player chooser, String purpose, List<Card> pool,
                                int min, int max, boolean allowPass) {
        if (pool == null || pool.isEmpty() || max <= 0) {
            return List.of();
        }
        List<Card> copy = List.copyOf(pool);
        int effMax = Math.min(max, copy.size());
        int effMin = Math.min(min, effMax);
        Request req = Request.of(RequestType.CHOOSE_CARDS, chooser.getSeatId(), chooser.getSeatId(),
                chooser.getSeatId(), copy, effMin, effMax, Map.of("purpose", purpose));
        RequestDecision d = e.askController(chooser.getSeatId(), req);
        List<Card> out = new ArrayList<>();
        if (d != null) {
            for (Integer uid : d.getSelectedCardUids()) {
                if (uid != null && out.size() < effMax && out.stream().noneMatch(c -> c.getUid() == uid)) {
                    for (Card c : copy) {
                        if (c.getUid() == uid) {
                            out.add(c);
                            break;
                        }
                    }
                }
            }
            if (out.isEmpty() && allowPass && "pass".equals(d.getAction())) {
                return List.of();
            }
        }
        for (Card c : copy) {
            if (out.size() >= effMin) {
                break;
            }
            if (out.stream().noneMatch(x -> x.getUid() == c.getUid())) {
                out.add(c);
            }
        }
        return out;
    }

    static boolean isBasicCard(Card c) {
        return c != null && (c.isSha() || c.isShan() || c.isTao() || c.isJiu());
    }

    static boolean discardOneOwnedCard(GameEngine e, Player owner, Card card, String reason) {
        if (owner == null || card == null) {
            return false;
        }
        if (e.discardCardsOf(owner, List.of(card), reason) > 0) {
            return true;
        }
        for (EquipSlot slot : EquipSlot.values()) {
            if (owner.getEquipment(slot).map(eq -> eq.getCard().getUid() == card.getUid()).orElse(false)) {
                return e.removeEquipment(owner, slot, reason, EquipDest.DISCARD, null).isPresent();
            }
        }
        return false;
    }

    static int discardOwnedCards(GameEngine e, Player owner, List<Card> cards, String reason) {
        int n = 0;
        for (Card c : new ArrayList<>(cards)) {
            if (discardOneOwnedCard(e, owner, c, reason)) {
                n++;
            }
        }
        return n;
    }

    static boolean transferOneCard(GameEngine e, Player from, Player to, Card card, String reason) {
        if (from == null || to == null || card == null || to.isDead()) {
            return false;
        }
        String tag = reason == null ? "skill_transfer" : reason;
        if (from.getHand().remove(card)) {
            card.clearConvertView();
            to.getHand().add(card);
            e.getSkillEngine().notifyCardLost(from, List.of(card), tag, true, to);
            e.getSkillEngine().notifyCardGained(to, List.of(card), tag);
            e.getEventBus().publish(new GameEvent(EventType.CARD_GIVE, from.getSeatId(), to.getSeatId(), card, 1,
                    Map.of("reason", tag)));
            return true;
        }
        for (EquipSlot slot : EquipSlot.values()) {
            if (from.getEquipment(slot).map(eq -> eq.getCard().getUid() == card.getUid()).orElse(false)) {
                boolean ok = e.removeEquipment(from, slot, tag, EquipDest.TO_RECEIVER_HAND, to).isPresent();
                if (ok) {
                    e.getEventBus().publish(new GameEvent(EventType.CARD_GIVE, from.getSeatId(), to.getSeatId(),
                            card, 1, Map.of("reason", tag)));
                }
                return ok;
            }
        }
        return false;
    }

    static void giveHandCards(GameEngine e, Player from, Player to, List<Card> cards, String reason) {
        if (from == null || to == null || cards == null || cards.isEmpty()) {
            return;
        }
        List<Card> moved = new ArrayList<>();
        for (Card c : cards) {
            if (from.getHand().remove(c)) {
                c.clearConvertView();
                to.getHand().add(c);
                moved.add(c);
            }
        }
        if (!moved.isEmpty()) {
            e.getSkillEngine().notifyCardLost(from, List.copyOf(moved), reason, true);
            e.getSkillEngine().notifyCardGained(to, List.copyOf(moved), reason);
            e.getEventBus().publish(new GameEvent(EventType.CARD_GIVE, from.getSeatId(), to.getSeatId(),
                    moved.get(0), moved.size(), Map.of("reason", reason)));
        }
    }

    static Suit suitOf(Card c) {
        return c == null ? Suit.UNKNOWN : c.getEffectiveSuit();
    }
}
