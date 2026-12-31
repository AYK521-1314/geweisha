package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** B2 第 5 包公共辅助：AI 主动技固定策略（sn_b2p2_ 通道）、排序/颜色判定与通用标记工具。 */
public final class B2P05Support {
    private B2P05Support() {
    }

    public static boolean aliveOwner(SkillContext ctx) {
        return B2P04Support.aliveOwner(ctx);
    }

    public static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    public static Phase phaseOf(SkillContext ctx) {
        return B2P04Support.phaseOf(ctx);
    }

    public static List<Player> aliveAll(GameState st) {
        return B2P04Support.aliveAll(st);
    }

    public static List<Player> others(GameState st, Player self, boolean requireHand) {
        return B2P03Support.others(st, self, requireHand);
    }

    public static boolean ownTurn(SkillContext ctx, Player o, Phase phase) {
        GameState st = ctx.getState();
        return st != null && st.getCurrentPlayer() != null
                && st.getCurrentPlayer().getSeatId() == o.getSeatId() && phaseOf(ctx) == phase;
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
        List<Player> players = new ArrayList<>();
        for (Integer sid : cands) {
            Player p = e.getState().getSeatById(sid);
            if (p != null && !p.isDead()) {
                players.add(p);
            }
        }
        return B2P02Support.chooseSeatsB2(e, seat, purpose, players, min, max, false);
    }

    public static boolean discard(GameEngine e, Player holder, Card card, String reason) {
        boolean ok = B2P02Support.discardFieldCard(e, holder, card, reason);
        if (ok) {
            e.getSkillEngine().notifyB2DiscardBatch(List.of(card), holder, reason);
        }
        return ok;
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

    public static Card anchor(SkillContext ctx, Player o) {
        return B2P04Support.anchorCard(ctx, o);
    }

    public static int maxHand(GameState st) {
        int m = 0;
        for (Player p : st.getSeats()) {
            if (!p.isDead()) {
                m = Math.max(m, p.getHand().size());
            }
        }
        return m;
    }

    public static int minEquip(GameState st) {
        return B2P04Support.minEquipCount(st, null);
    }

    public static int maxEquip(GameState st) {
        int m = 0;
        for (Player p : st.getSeats()) {
            if (!p.isDead()) {
                m = Math.max(m, p.getEquipmentCount());
            }
        }
        return m;
    }

    public static int maxHpValue(GameState st) {
        int m = 0;
        for (Player p : st.getSeats()) {
            if (!p.isDead()) {
                m = Math.max(m, p.getHp());
            }
        }
        return m;
    }

    public static List<Card> handAndEquip(GameEngine e, Player p) {
        return e.cardsInHandAndEquip(p);
    }

    public static String key(int skillId) {
        return "tm:b2P5:" + skillId + ":";
    }

    /** P05 出牌阶段主动技 AI 固定策略：能发动则发动，attempted 防刷步，动作名统一 sn_b2p2_ 前缀。 */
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
        List<Card> field = e.cardsInHandAndEquip(cur);
        String first = others.isEmpty() ? "" : String.valueOf(others.get(0).getSeatId());
        if (sk.contains(745) && !others.isEmpty() && ready(st, seat, 745, attempted, "sn_b2p2_anguo5")) {
            return row("sn_b2p2_anguo5", first, "");
        }
        if (sk.contains(444) && !cur.getHand().isEmpty() && !others.isEmpty()
                && ready(st, seat, 444, attempted, "sn_b2p2_junxing5")) {
            return row("sn_b2p2_junxing5", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(447) && !cur.getHand().isEmpty() && !others.isEmpty()
                && ready(st, seat, 447, attempted, "sn_b2p2_qiaoshuo5")) {
            return row("sn_b2p2_qiaoshuo5", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(489) && field.size() >= 2
                && ready(st, seat, 489, attempted, "sn_b2p2_shenxing5")) {
            return row("sn_b2p2_shenxing5", "",
                    field.get(0).getUid() + "," + field.get(1).getUid());
        }
        if (sk.contains(731) && !cur.getHand().isEmpty() && !others.isEmpty()
                && ready(st, seat, 731, attempted, "sn_b2p2_mingjian5")) {
            return row("sn_b2p2_mingjian5", first, "");
        }
        if (sk.contains(742) && !others.isEmpty()
                && ready(st, seat, 742, attempted, "sn_b2p2_yanzhu5")) {
            return row("sn_b2p2_yanzhu5", first, "");
        }
        if (sk.contains(750) && !others.isEmpty() && hasBlackTrick(cur)
                && ready(st, seat, 750, attempted, "sn_b2p2_mieji5")) {
            return row("sn_b2p2_mieji5", first, String.valueOf(blackTrick(cur).getUid()));
        }
        if (sk.contains(747) && cur.getHand().size() >= 2
                && ready(st, seat, 747, attempted, "sn_b2p2_huaiyi5")) {
            return row("sn_b2p2_huaiyi5", first, "");
        }
        if (sk.contains(752) && !B2P03Support.limitedUsed(st, seat, 752)
                && !attempted.contains("sn_b2p2_fencheng5")) {
            return row("sn_b2p2_fencheng5", "", "");
        }
        if (sk.contains(736) && !cur.getHand().isEmpty()
                && ready(st, seat, 736, attempted, "sn_b2p2_zhanjue5")) {
            return row("sn_b2p2_zhanjue5", first, "");
        }
        if (sk.contains(740) && !cur.getHand().isEmpty() && !others.isEmpty()
                && ready(st, seat, 740, attempted, "sn_b2p2_wurong5")) {
            return row("sn_b2p2_wurong5", first, String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(454) && !field.isEmpty() && !others.isEmpty()
                && ready(st, seat, 454, attempted, "sn_b2p2_danshou5")) {
            return row("sn_b2p2_danshou5", first, String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(480) && !field.isEmpty() && !others.isEmpty()
                && ready(st, seat, 480, attempted, "sn_b2p2_pindi5")) {
            return row("sn_b2p2_pindi5", first, String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(494) && !cur.getEquipmentSlots().isEmpty() && !others.isEmpty()
                && !B2P03Support.limitedUsed(st, seat, 494)
                && !attempted.contains("sn_b2p2_xianzhou5")) {
            return row("sn_b2p2_xianzhou5", first, "");
        }
        if (sk.contains(734) && !others.isEmpty() && hasBlackNonBasic(cur)) {
            return row("sn_b2p2_huomo5", first, String.valueOf(blackNonBasic(cur).getUid()));
        }
        if (sk.contains(737) && cur.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LORD
                && !others.isEmpty() && ready(st, seat, 737, attempted, "sn_b2p2_qinwang5")) {
            return row("sn_b2p2_qinwang5", first, "");
        }
        if (sk.contains(739) && ready(st, seat, 739, attempted, "sn_b2p2_yanyu5")) {
            for (Card c : cur.getHand()) {
                if (c.isSha()) {
                    return row("sn_b2p2_yanyu5", "", String.valueOf(c.getUid()));
                }
            }
        }
        return null;
    }

    private static boolean hasBlackTrick(Player p) {
        return blackTrick(p) != null;
    }

    private static Card blackTrick(Player p) {
        for (Card c : p.getHand()) {
            if (c.isBlack() && c.isTrick() && !c.isDelayedTrick()) {
                return c;
            }
        }
        return null;
    }

    private static boolean hasBlackNonBasic(Player p) {
        return blackNonBasic(p) != null;
    }

    private static Card blackNonBasic(Player p) {
        for (Card c : p.getHand()) {
            if (c.isBlack() && !B2P04Support.isBasic(c)) {
                return c;
            }
        }
        return null;
    }

    public static List<Player> targetsOrChoose(SkillContext ctx, List<Player> cands, int min, int max,
                                               String purpose, boolean hostile) {
        return B2P03Support.targetsOrChoose(ctx, cands, min, max, purpose, hostile);
    }

    /** 按座次顺序取下一名存活角色（焚城上家弃牌递进、invite 顺位等）。 */
    public static Player prevAlive(GameState st, Player p) {
        int n = st.getSeats().size();
        int start = st.getSeats().indexOf(p);
        for (int k = 1; k <= n; k++) {
            Player q = st.getSeats().get(Math.floorMod(start - k, n));
            if (!q.isDead() && q.getSeatId() != p.getSeatId()) {
                return q;
            }
        }
        return null;
    }

    public static boolean isNormalTrick(Card c) {
        return B2P04Support.isNormalTrick(c);
    }

    public static boolean haveAnyCard(Player p) {
        return p != null && (!p.getHand().isEmpty() || p.getEquipmentCount() > 0);
    }

    /** 从候选列表中取 1–2 名角色（拼点/陷嗣等目标选择，确定性）。 */
    public static List<Player> pickTwo(SkillContext ctx, List<Player> cands, String purpose) {
        List<Integer> seats = new ArrayList<>();
        for (Player p : cands) {
            seats.add(p.getSeatId());
        }
        List<Integer> picked = chooseSeats(ctx.getEngine(), ctx.getOwner().getSeatId(),
                purpose, seats, 1, Math.min(2, seats.size()));
        List<Player> out = new ArrayList<>();
        for (Integer sid : picked) {
            Player p = ctx.getState().getSeatById(sid);
            if (p != null && !out.contains(p)) {
                out.add(p);
            }
        }
        return out;
    }

    public static List<Card> cardsOfCategory(Player p, String category) {
        List<Card> out = new ArrayList<>();
        for (Card c : p.getHand()) {
            if ("basic".equals(category) && B2P04Support.isBasic(c)) {
                out.add(c);
            } else if ("trick".equals(category) && c.isTrick()) {
                out.add(c);
            } else if ("equip".equals(category) && c.equipSlotOrNull() != null) {
                out.add(c);
            }
        }
        return out;
    }
}
