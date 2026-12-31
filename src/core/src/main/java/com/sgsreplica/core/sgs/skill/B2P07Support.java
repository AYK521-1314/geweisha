package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** B2 第 7 包公共辅助：AI 主动技固定策略（sn_b2p2_ 通道）、区域操作与标记工具。 */
public final class B2P07Support {
    private B2P07Support() {
    }

    public static boolean aliveOwner(SkillContext ctx) {
        return B2P06Support.aliveOwner(ctx);
    }

    public static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    public static int dyingSeat(SkillContext ctx) {
        return B2P06Support.dyingSeat(ctx);
    }

    public static Phase phaseOf(SkillContext ctx) {
        return B2P05Support.phaseOf(ctx);
    }

    public static List<Player> aliveAll(GameState st) {
        return B2P05Support.aliveAll(st);
    }

    public static List<Player> others(GameState st, Player self, boolean requireHand) {
        return B2P03Support.others(st, self, requireHand);
    }

    public static boolean ownTurn(SkillContext ctx, Player o, Phase phase) {
        return B2P05Support.ownTurn(ctx, o, phase);
    }

    public static boolean tryOncePerTurn(GameState st, Player o, int skillId) {
        return B2P03Support.tryOncePerTurn(st, o, skillId);
    }

    public static boolean limitedUsed(GameState st, int seat, int skillId) {
        return B2P03Support.limitedUsed(st, seat, skillId);
    }

    public static void markLimitedUsed(SkillContext ctx, Player o, int skillId) {
        B2P03Support.markLimitedUsed(ctx, o, skillId);
    }

    public static String opt(GameEngine e, int seat, String key, List<String> opts, Card anchor) {
        return B2P02Support.opt(e, seat, key, opts, anchor);
    }

    public static boolean confirm(GameEngine e, Player o, Player t, String purpose, Card anchor) {
        return B2P02Support.confirm(e, o, t, purpose, anchor);
    }

    public static List<Card> chooseAny(GameEngine e, int seat, String purpose, List<Card> pool,
                                       int min, int max) {
        return B2P02Support.chooseAnyCards(e, seat, purpose, pool, min, max);
    }

    public static List<Integer> chooseSeats(GameEngine e, int seat, String purpose,
                                            List<Integer> cands, int min, int max) {
        return B2P05Support.chooseSeats(e, seat, purpose, cands, min, max);
    }

    public static boolean discard(GameEngine e, Player holder, Card card, String reason) {
        return B2P05Support.discard(e, holder, card, reason);
    }

    public static boolean give(GameEngine e, Player from, Player to, Card card, String reason) {
        return B2P03Support.giveFieldCard(e, from, to, card, reason);
    }

    public static boolean gainFrom(GameEngine e, Player receiver, Player holder, Card card, String reason) {
        return B2P02Support.gainCardFrom(e, receiver, holder, card, reason);
    }

    public static Player targetOrChoose(SkillContext ctx, List<Player> cands, String purpose, boolean hostile) {
        return B2P03Support.targetOrChoose(ctx, cands, purpose, hostile);
    }

    public static List<Card> activeMaterials(SkillContext ctx, List<Card> pool, int min, int max,
                                             String purpose) {
        return B2P03Support.activeMaterials(ctx, pool, min, max, purpose);
    }

    public static List<Player> targetsOrChoose(SkillContext ctx, List<Player> candidates, int minN,
                                               int maxN, String purpose, boolean hostileFirst) {
        return B2P03Support.targetsOrChoose(ctx, candidates, minN, maxN, purpose, hostileFirst);
    }

    public static Card anchor(SkillContext ctx, Player o) {
        return B2P04Support.anchorCard(ctx, o);
    }

    public static String key(int skillId) {
        return "tm:b2P7:" + skillId + ":";
    }

    public static int mark(GameState st, String key) {
        return st == null ? 0 : st.getGlobalMark(key);
    }

    public static void addMark(GameState st, String key, int delta) {
        if (st != null) {
            st.addGlobalMark(key, delta);
        }
    }

    public static void removeMark(GameState st, String key) {
        if (st != null) {
            st.removeGlobalMark(key);
        }
    }

    public static boolean isBasic(Card c) {
        return B2P04Support.isBasic(c);
    }

    public static boolean isEquip(Card c) {
        return c != null && c.equipSlotOrNull() != null;
    }

    public static boolean isNormalTrick(Card c) {
        return B2P05Support.isNormalTrick(c);
    }

    public static String cardType(Card c) {
        return B2P04Support.cardType(c);
    }

    public static List<Card> handAndEquip(GameEngine e, Player p) {
        return e == null || p == null ? List.of() : e.cardsInHandAndEquip(p);
    }

    public static List<Card> outsideOf(Player p, int groupId) {
        return p == null ? List.of() : p.getOutsideCardsForSkill(groupId);
    }

    public static boolean putOutside(Player p, int groupId, Card c) {
        if (p == null || c == null) {
            return false;
        }
        p.addOutsideCard(groupId, c);
        return true;
    }

    public static boolean removeOutside(Player p, int groupId, Card c) {
        return p != null && c != null && p.removeOutsideCard(groupId, c);
    }

    public static boolean isRedSuit(Suit suit) {
        return suit == Suit.HEART || suit == Suit.DIAMOND;
    }

    public static boolean isBlackSuit(Suit suit) {
        return suit == Suit.SPADE || suit == Suit.CLUB;
    }

    public static boolean isRed(Card c) {
        return c != null && isRedSuit(c.getEffectiveSuit());
    }

    public static Card firstHand(Player p) {
        return p == null || p.getHand().isEmpty() ? null : p.getHand().get(0);
    }

    public static Card findHand(Player p, Predicate<Card> pred) {
        if (p == null) {
            return null;
        }
        for (Card c : p.getHand()) {
            if (pred.test(c)) {
                return c;
            }
        }
        return null;
    }

    public static Card firstEquip(Player p) {
        if (p == null) {
            return null;
        }
        for (EquipSlot slot : EquipSlot.values()) {
            if (p.getEquipment(slot).isPresent()) {
                return p.getEquipment(slot).get().getCard();
            }
        }
        return null;
    }

    public static int firstSeat(List<Player> list) {
        return list == null || list.isEmpty() ? -1 : list.get(0).getSeatId();
    }

    public static List<Card> peekTop(GameEngine e, int count) {
        return e == null ? List.of() : e.peekDrawPileTop(count);
    }

    public static boolean toBottom(GameState st, Card c) {
        if (st == null || c == null) {
            return false;
        }
        st.getDrawPile().addBottom(c);
        return true;
    }

    public static List<Card> drawFromBottom(GameEngine e, Player p, int count) {
        List<Card> out = new ArrayList<>();
        if (e == null || p == null || p.isDead()) {
            return out;
        }
        for (int i = 0; i < count && !e.getState().getDrawPile().isEmpty(); i++) {
            Card c = e.getState().getDrawPile().drawBottom();
            if (c == null) {
                break;
            }
            p.getHand().add(c);
            out.add(c);
        }
        if (!out.isEmpty()) {
            e.getSkillEngine().notifyCardGained(p, out, "b2p7_bottom_draw");
        }
        return out;
    }

    public static boolean discardAny(GameEngine e, Player holder, Card c, String reason) {
        if (e == null || holder == null || c == null || holder.isDead()) {
            return false;
        }
        return B2P02Support.discardFieldCard(e, holder, c, reason);
    }

    public static boolean virtualSha(GameEngine e, Player src, Player victim, String tag) {
        if (e == null || src == null || victim == null || src.isDead() || victim.isDead()
                || src.getSeatId() == victim.getSeatId() || e.getState() == null || e.getState().isGameOver()) {
            return false;
        }
        try {
            return e.playSkillVirtualSha(src, victim, "normal", tag);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 安全拼点：双方存活且各有手牌、未被禁拼，异常不外泄。 */
    public static GameEngine.PindianOutcome safePindian(GameEngine e, Player a, Player b, String purpose) {
        if (e == null || a == null || b == null || a.isDead() || b.isDead()
                || a.getHand().isEmpty() || b.getHand().isEmpty()
                || e.getSkillEngine().isPindianTargetProhibited(a)) {
            return null;
        }
        try {
            return e.runPindian(a, b, purpose);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 唯一最大体力角色（排除自己），无唯一最大时返回 null。 */
    public static Player uniqueMaxHpOther(GameState st, Player exclude) {
        int max = Integer.MIN_VALUE;
        Player pick = null;
        int count = 0;
        for (Player p : aliveAll(st)) {
            if (exclude != null && p.getSeatId() == exclude.getSeatId()) {
                continue;
            }
            if (p.getHp() > max) {
                max = p.getHp();
                pick = p;
                count = 1;
            } else if (p.getHp() == max) {
                count++;
            }
        }
        return count == 1 ? pick : null;
    }

    /** 每名角色的回合限一次：按座位与回合序号登记。 */
    public static boolean tryOncePerRound(GameState st, Player o, int skillId) {
        if (st == null || o == null) {
            return false;
        }
        String k = key(skillId) + "round:" + o.getSeatId() + ":" + st.getRound();
        if (st.getGlobalMark(k) != 0) {
            return false;
        }
        st.addGlobalMark(k, 1);
        return true;
    }

    /** P07 出牌阶段主动技 AI 固定策略：能发动则发动，attempted 防刷步，动作名统一 sn_b2p2_ 前缀。 */
    public static void putActiveAttrs(GameEngine e, Player cur, Map<String, String> attrs,
                                      Set<String> attempted) {
        if (e == null || cur == null || attrs == null || attempted == null || attrs.containsKey("b2p2Action")) {
            return;
        }
        GameState st = e.getState();
        if (st == null || st.isGameOver() || st.getPhase() != Phase.PLAY
                || st.getCurrentPlayer() == null || st.getCurrentPlayer().getSeatId() != cur.getSeatId()
                || cur.isDead()) {
            return;
        }
        String[] pick = pickActive(e, cur, st, attempted);
        if (pick != null) {
            attrs.put("b2p2Action", pick[0]);
            attrs.put("b2p2ActionTargets", pick[1]);
            attrs.put("b2p2ActionUids", pick[2]);
        }
    }

    private static String[] row(String act, String targets, String uids) {
        return new String[]{act, targets, uids};
    }

    private static boolean ready(GameState st, int seat, int id, Set<String> attempted, String act) {
        return st.getGlobalMark("as:" + seat + ":" + id) == 0 && !attempted.contains(act);
    }

    private static String[] pickActive(GameEngine e, Player cur, GameState st, Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        int seat = cur.getSeatId();
        List<Player> others = others(st, cur, false);
        List<Card> field = handAndEquip(e, cur);
        String first = firstSeat(others) < 0 ? "" : String.valueOf(firstSeat(others));
        String second = others.size() > 1 ? String.valueOf(others.get(1).getSeatId()) : first;
        Card hand0 = firstHand(cur);
        Card diamond = findHand(cur, c -> c.getEffectiveSuit() == Suit.DIAMOND);
        Card sha = findHand(cur, Card::isSha);
        if (sk.contains(227) && ready(st, seat, 227, attempted, "sn_b2p2_qiangwu7")) {
            return row("sn_b2p2_qiangwu7", "", "");
        }
        if (sk.contains(766) && !others.isEmpty() && ready(st, seat, 766, attempted, "sn_b2p2_kuangbi7")) {
            return row("sn_b2p2_kuangbi7", first, "");
        }
        if (sk.contains(289) && !others.isEmpty() && ready(st, seat, 289, attempted, "sn_b2p2_dingpan7")) {
            return row("sn_b2p2_dingpan7", first, "");
        }
        if (sk.contains(2536) && !others.isEmpty() && ready(st, seat, 2536, attempted, "sn_b2p2_dingpan1994")) {
            return row("sn_b2p2_dingpan1994", first, "");
        }
        if (sk.contains(605) && others.size() >= 2 && !cur.getHand().isEmpty()
                && ready(st, seat, 605, attempted, "sn_b2p2_mizhao7")) {
            return row("sn_b2p2_mizhao7", first + "," + second, "");
        }
        if (sk.contains(802) && diamond != null
                && ready(st, seat, 802, attempted, "sn_b2p2_limu7")) {
            return row("sn_b2p2_limu7", "", String.valueOf(diamond.getUid()));
        }
        if (sk.contains(270) && cur.getHp() < cur.getMaxHp() && !cur.getHand().isEmpty()
                && ready(st, seat, 270, attempted, "sn_b2p2_quji7")) {
            return row("sn_b2p2_quji7", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(797) && ready(st, seat, 797, attempted, "sn_b2p2_guanchao7")) {
            return row("sn_b2p2_guanchao7", "", "");
        }
        if (sk.contains(762) && hand0 != null && ready(st, seat, 762, attempted, "sn_b2p2_jiaozhao7")) {
            return row("sn_b2p2_jiaozhao7", first, String.valueOf(hand0.getUid()));
        }
        if (sk.contains(808) && !others.isEmpty() && !cur.getHand().isEmpty()
                && ready(st, seat, 808, attempted, "sn_b2p2_guolun7")) {
            return row("sn_b2p2_guolun7", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(282) && sha != null && !others.isEmpty()
                && ready(st, seat, 282, attempted, "sn_b2p2_juesi7")) {
            return row("sn_b2p2_juesi7", first, String.valueOf(sha.getUid()));
        }
        if (sk.contains(811) && !others.isEmpty() && ready(st, seat, 811, attempted, "sn_b2p2_jixu7")) {
            return row("sn_b2p2_jixu7", "", "");
        }
        return null;
    }
}
