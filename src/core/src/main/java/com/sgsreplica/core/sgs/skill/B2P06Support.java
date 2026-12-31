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

/** B2 第 6 包公共辅助：AI 主动技固定策略（sn_b2p2_ 通道）、区域操作与标记工具。 */
public final class B2P06Support {
    private B2P06Support() {
    }

    public static boolean aliveOwner(SkillContext ctx) {
        return B2P05Support.aliveOwner(ctx);
    }

    public static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    /** 兼容栈结算与非栈结算：优先引擎濒死座位，否则取 DYING 事件的受害者座位。 */
    public static int dyingSeat(SkillContext ctx) {
        if (ctx == null) {
            return -1;
        }
        GameEngine e = ctx.getEngine();
        if (e != null && e.getDyingSeatId() >= 0) {
            return e.getDyingSeatId();
        }
        Player p = ctx.getTarget() != null ? ctx.getTarget() : ctx.getActor();
        return p != null ? p.getSeatId() : -1;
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
        return "tm:b2P6:" + skillId + ":";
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
        return e.cardsInHandAndEquip(p);
    }

    public static List<Card> outsideOf(Player p, int groupId) {
        return p.getOutsideCardsForSkill(groupId);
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

    public static Card firstHand(Player p) {
        return p == null || p.getHand().isEmpty() ? null : p.getHand().get(0);
    }

    public static int firstSeat(List<Player> list) {
        return list == null || list.isEmpty() ? -1 : list.get(0).getSeatId();
    }

    public static boolean isRedSuit(Suit suit) {
        return suit == Suit.HEART || suit == Suit.DIAMOND;
    }

    /** 从牌堆底摸牌（牌堆不足以支持时安全截断）。 */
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
            e.getSkillEngine().notifyCardGained(p, out, "b2p6_bottom_draw");
        }
        return out;
    }

    /** 将指定牌置入牌堆底。 */
    public static boolean toBottom(GameState st, Card c) {
        if (st == null || c == null) {
            return false;
        }
        st.getDrawPile().addBottom(c);
        return true;
    }

    /** 安全发动虚拟杀：目标存活且非自身、未死亡时调用，异常不外泄。 */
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

    /** 安全弃置区域内的一张牌。 */
    public static boolean discardAny(GameEngine e, Player holder, Card c, String reason) {
        if (e == null || holder == null || c == null || holder.isDead()) {
            return false;
        }
        return B2P02Support.discardFieldCard(e, holder, c, reason);
    }

    /** 将牌堆顶 n 张不以改变顺序的方式查看并只取前 k 张（用于识命/辨材等）。 */
    public static List<Card> peekTop(GameEngine e, int count) {
        return e == null ? List.of() : e.peekDrawPileTop(count);
    }

    /** P06 出牌阶段主动技 AI 固定策略：能发动则发动，attempted 防刷步，动作名统一 sn_b2p2_ 前缀。 */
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
        if (sk.contains(2541) && !cur.getHand().isEmpty() && !others.isEmpty()
                && ready(st, seat, 2541, attempted, "sn_b2p2_shujian6")) {
            return row("sn_b2p2_shujian6", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(2552) && ready(st, seat, 2552, attempted, "sn_b2p2_qingbei6")) {
            return row("sn_b2p2_qingbei6", "", "");
        }
        if (sk.contains(2554) && !others.isEmpty()
                && ready(st, seat, 2554, attempted, "sn_b2p2_zhenfeng6")) {
            return row("sn_b2p2_zhenfeng6", first, "");
        }
        if (sk.contains(2550) && !others.isEmpty() && field.size() >= 2
                && ready(st, seat, 2550, attempted, "sn_b2p2_tongwei6")) {
            return row("sn_b2p2_tongwei6", first, field.get(0).getUid() + "," + field.get(1).getUid());
        }
        if (sk.contains(2673) && !field.isEmpty()
                && ready(st, seat, 2673, attempted, "sn_b2p2_fazhu6")) {
            return row("sn_b2p2_fazhu6", first, String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(2681) && ready(st, seat, 2681, attempted, "sn_b2p2_beiyu6")) {
            return row("sn_b2p2_beiyu6", "", "");
        }
        if (sk.contains(2691) && !others.isEmpty() && !cur.getHand().isEmpty()
                && ready(st, seat, 2691, attempted, "sn_b2p2_xuzhi6")) {
            return row("sn_b2p2_xuzhi6", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(2742) && !others.isEmpty()
                && ready(st, seat, 2742, attempted, "sn_b2p2_qimei6")) {
            return row("sn_b2p2_qimei6", first, "");
        }
        if (sk.contains(2763) && outsideOf(cur, 2762).size() >= 2 && !others.isEmpty()) {
            return row("sn_b2p2_qiqiao6", first, "");
        }
        if (sk.contains(2764) && outsideOf(cur, 2762).size() >= 2) {
            return row("sn_b2p2_yanxie6", "", "");
        }
        if (sk.contains(2767) && !cur.getHand().isEmpty()
                && ready(st, seat, 2767, attempted, "sn_b2p2_gongqiao6")) {
            return row("sn_b2p2_gongqiao6", "", String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(2792) && !others.isEmpty() && !cur.getHand().isEmpty()
                && ready(st, seat, 2792, attempted, "sn_b2p2_xiujue6")) {
            return row("sn_b2p2_xiujue6", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(2794) && ready(st, seat, 2794, attempted, "sn_b2p2_fujue6")) {
            return row("sn_b2p2_fujue6", "", "");
        }
        if (sk.contains(2864) && !others.isEmpty()
                && ready(st, seat, 2864, attempted, "sn_b2p2_zhonge6")) {
            return row("sn_b2p2_zhonge6", first, "");
        }
        if (sk.contains(2865) && !limitedUsed(st, seat, 2865)
                && !attempted.contains("sn_b2p2_juekai6")) {
            return row("sn_b2p2_juekai6", "", "");
        }
        if (sk.contains(3509) && hasEquip(cur)
                && ready(st, seat, 3509, attempted, "sn_b2p2_cuiren6")) {
            return row("sn_b2p2_cuiren6", "", String.valueOf(firstEquip(cur).getUid()));
        }
        if (sk.contains(3511) && !field.isEmpty()
                && ready(st, seat, 3511, attempted, "sn_b2p2_huanling6")) {
            return row("sn_b2p2_huanling6", first, String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(3601) && cur.getHand().size() >= 3
                && ready(st, seat, 3601, attempted, "sn_b2p2_boqia6")) {
            return row("sn_b2p2_boqia6", "", "");
        }
        if (sk.contains(3951) && !cur.getHand().isEmpty()
                && ready(st, seat, 3951, attempted, "sn_b2p2_juzhi6")) {
            return row("sn_b2p2_juzhi6", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        return null;
    }

    private static boolean hasEquip(Player p) {
        return firstEquip(p) != null;
    }

    private static Card firstEquip(Player p) {
        if (p == null) {
            return null;
        }
        for (EquipSlot slot : p.getEquipmentSlots().keySet()) {
            if (p.getEquipmentSlots().get(slot) != null) {
                return p.getEquipmentSlots().get(slot).getCard();
            }
        }
        return null;
    }
}
