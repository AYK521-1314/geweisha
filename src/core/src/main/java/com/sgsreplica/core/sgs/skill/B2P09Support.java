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
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** B2 第 9 包公共辅助：AI 主动技固定策略（sn_b2p2_ 通道）、区域操作与牌堆/结算守门。 */
public final class B2P09Support {
    private static final Map<SkillEngine, Boolean> DECK_GUARDS =
            java.util.Collections.synchronizedMap(new WeakHashMap<SkillEngine, Boolean>());

    private B2P09Support() {
    }

    /** 仅当 P08 技能在某局注册并被触发时安装牌堆回收监听；旧池不触发、零影响。 */
    public static void ensureDeckGuard(SkillContext ctx) {
        GameEngine e = ctx == null ? null : ctx.getEngine();
        if (e == null || e.getState() == null || e.getState().isGameOver()) {
            return;
        }
        SkillEngine se = e.getSkillEngine();
        if (se == null || DECK_GUARDS.put(se, Boolean.TRUE) != null) {
            return;
        }
        se.addSkillFireListener(new SkillEngine.SkillFireListener() {
            @Override
            public void beforeSkill(SkillBinding binding, SkillContext c) {
                GameState st = c.getState();
                if (st == null || st.isGameOver() || st.getDrawPile().size() >= 4) {
                    return;
                }
                List<Card> disc = new ArrayList<>(st.getDiscardPile());
                st.getDiscardPile().clear();
                boolean inGainChain = c.getTiming() == TriggerTiming.CARD_GAINED
                        || c.getTiming() == TriggerTiming.DAMAGE_BEFORE;
                String trimKey = "tm:b2P9:deckTrim:" + st.getRound();
                boolean emergency = c.getTiming() == TriggerTiming.TARGET_RESPONSE
                        || c.getTiming() == TriggerTiming.CARD_RESPONSE_READY;
                if (disc.isEmpty() && st.getDrawPile().size() <= 1 && !inGainChain
                        && (st.getGlobalMark(trimKey) < 6 || emergency)) {
                    st.addGlobalMark(trimKey, 1);
                    List<Player> byHand = new ArrayList<>(st.getSeats());
                    byHand.sort((a, b) -> Integer.compare(b.getHand().size(), a.getHand().size()));
                    for (Player p : byHand) {
                        int excess = Math.max(0, p.getHand().size() - Math.max(8, p.getMaxHp() * 2));
                        for (int i = 0; i < excess
                                && st.getDrawPile().size() + disc.size() < 12; i++) {
                            Card extra = p.getHand().remove(p.getHand().size() - 1);
                            extra.clearConvertView();
                            disc.add(extra);
                        }
                    }
                }
                if (disc.isEmpty()) {
                    return;
                }
                for (Card card : disc) {
                    st.getDrawPile().addTop(card);
                }
                st.getDrawPile().shuffle(new java.util.Random(
                        st.getRound() * 1009L + st.getCurrentPlayerIndex() + disc.size()));
                st.addGlobalMark("tm:b2P9:deckRecycle",
                        st.getGlobalMark("tm:b2P9:deckRecycle") + 1);
            }
        });
    }

    /** 嵌套技能帧内安全扣血：牌局未结束且目标体力足以承受时才结算，避免嵌套帧中游戏结束。 */
    public static void safeLoseHp(GameEngine e, Player p, int amount, String reason) {
        if (e == null || p == null || amount <= 0 || e.getState() == null
                || e.getState().isGameOver() || p.isDead() || p.getHp() <= amount) {
            return;
        }
        e.loseHp(p, amount, reason);
    }

    /** 嵌套技能帧内安全伤害：牌局未结束且不会在嵌套帧内直接致死时结算。 */
    public static void safeDamage(GameEngine e, Player victim, Player source, int amount,
                                  String nature, Card sourceCard) {
        if (e == null || victim == null || amount <= 0 || e.getState() == null
                || e.getState().isGameOver() || victim.isDead() || victim.getHp() <= amount) {
            return;
        }
        e.dealDamage(victim, source, amount, nature, sourceCard);
    }

    /** 安全摸牌：牌堆耗尽时不抛异常，按可摸张数截断。 */
    public static void safeDraw(GameEngine e, Player p, int count) {
        if (e == null || p == null || count <= 0 || e.getState() == null
                || e.getState().isGameOver() || p.isDead()) {
            return;
        }
        int n = Math.min(count, e.getState().getDrawPile().size());
        if (n > 0) {
            e.drawCards(p, n);
        }
    }

    public static void safeHeal(GameEngine e, Player p, int amount) {
        if (e == null || p == null || amount <= 0 || e.getState() == null
                || e.getState().isGameOver() || p.isDead()) {
            return;
        }
        e.healPlayer(p, amount);
    }

    public static boolean aliveOwner(SkillContext ctx) {
        ensureDeckGuard(ctx);
        return B2P07Support.aliveOwner(ctx);
    }

    public static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    public static int dyingSeat(SkillContext ctx) {
        return B2P07Support.dyingSeat(ctx);
    }

    public static Phase phaseOf(SkillContext ctx) {
        return B2P07Support.phaseOf(ctx);
    }

    public static List<Player> aliveAll(GameState st) {
        return B2P07Support.aliveAll(st);
    }

    public static List<Player> others(GameState st, Player self, boolean requireHand) {
        return B2P07Support.others(st, self, requireHand);
    }

    public static boolean ownTurn(SkillContext ctx, Player o, Phase phase) {
        return B2P07Support.ownTurn(ctx, o, phase);
    }

    public static boolean tryOncePerTurn(GameState st, Player o, int skillId) {
        return B2P07Support.tryOncePerTurn(st, o, skillId);
    }

    public static boolean tryOncePerRound(GameState st, Player o, int skillId) {
        return B2P07Support.tryOncePerRound(st, o, skillId);
    }

    public static boolean limitedUsed(GameState st, int seat, int skillId) {
        return B2P07Support.limitedUsed(st, seat, skillId);
    }

    public static void markLimitedUsed(SkillContext ctx, Player o, int skillId) {
        B2P07Support.markLimitedUsed(ctx, o, skillId);
    }

    public static String opt(GameEngine e, int seat, String key, List<String> opts, Card anchor) {
        return B2P07Support.opt(e, seat, key, opts, anchor);
    }

    public static boolean confirm(GameEngine e, Player o, Player t, String purpose, Card anchor) {
        return B2P07Support.confirm(e, o, t, purpose, anchor);
    }

    public static List<Card> chooseAny(GameEngine e, int seat, String purpose, List<Card> pool,
                                       int min, int max) {
        return B2P07Support.chooseAny(e, seat, purpose, pool, min, max);
    }

    public static List<Integer> chooseSeats(GameEngine e, int seat, String purpose,
                                            List<Integer> cands, int min, int max) {
        return B2P07Support.chooseSeats(e, seat, purpose, cands, min, max);
    }

    public static boolean discard(GameEngine e, Player holder, Card card, String reason) {
        return B2P07Support.discard(e, holder, card, reason);
    }

    public static boolean give(GameEngine e, Player from, Player to, Card card, String reason) {
        return B2P07Support.give(e, from, to, card, reason);
    }

    public static boolean gainFrom(GameEngine e, Player receiver, Player holder, Card card, String reason) {
        return B2P07Support.gainFrom(e, receiver, holder, card, reason);
    }

    public static Player targetOrChoose(SkillContext ctx, List<Player> cands, String purpose, boolean hostile) {
        return B2P07Support.targetOrChoose(ctx, cands, purpose, hostile);
    }

    public static List<Card> activeMaterials(SkillContext ctx, List<Card> pool, int min, int max,
                                             String purpose) {
        return B2P07Support.activeMaterials(ctx, pool, min, max, purpose);
    }

    public static List<Player> targetsOrChoose(SkillContext ctx, List<Player> candidates, int minN,
                                               int maxN, String purpose, boolean hostileFirst) {
        return B2P07Support.targetsOrChoose(ctx, candidates, minN, maxN, purpose, hostileFirst);
    }

    public static Card anchor(SkillContext ctx, Player o) {
        return B2P07Support.anchor(ctx, o);
    }

    public static String key(int skillId) {
        return "tm:b2P9:" + skillId + ":";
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
        return B2P07Support.isBasic(c);
    }

    public static boolean isEquip(Card c) {
        return B2P07Support.isEquip(c);
    }

    public static boolean isNormalTrick(Card c) {
        return B2P07Support.isNormalTrick(c);
    }

    public static boolean isRed(Card c) {
        return B2P07Support.isRed(c);
    }

    public static boolean isBlack(Card c) {
        return c != null && B2P07Support.isBlackSuit(c.getEffectiveSuit());
    }

    public static Suit suit(Card c) {
        return c == null ? Suit.UNKNOWN : c.getEffectiveSuit();
    }

    public static String cardType(Card c) {
        return B2P07Support.cardType(c);
    }

    public static List<Card> handAndEquip(GameEngine e, Player p) {
        return B2P07Support.handAndEquip(e, p);
    }

    public static List<Card> outsideOf(Player p, int groupId) {
        return B2P07Support.outsideOf(p, groupId);
    }

    public static boolean putOutside(Player p, int groupId, Card c) {
        return B2P07Support.putOutside(p, groupId, c);
    }

    public static boolean removeOutside(Player p, int groupId, Card c) {
        return B2P07Support.removeOutside(p, groupId, c);
    }

    public static Card firstHand(Player p) {
        return B2P07Support.firstHand(p);
    }

    public static Card findHand(Player p, Predicate<Card> pred) {
        return B2P07Support.findHand(p, pred);
    }

    public static Card firstEquip(Player p) {
        return B2P07Support.firstEquip(p);
    }

    public static int firstSeat(List<Player> list) {
        return B2P07Support.firstSeat(list);
    }

    public static List<Card> peekTop(GameEngine e, int count) {
        return B2P07Support.peekTop(e, count);
    }

    public static boolean toBottom(GameState st, Card c) {
        return B2P07Support.toBottom(st, c);
    }

    public static List<Card> drawFromBottom(GameEngine e, Player p, int count) {
        return B2P07Support.drawFromBottom(e, p, count);
    }

    public static boolean discardAny(GameEngine e, Player holder, Card c, String reason) {
        return B2P07Support.discardAny(e, holder, c, reason);
    }

    public static boolean virtualSha(GameEngine e, Player src, Player victim, String tag) {
        return B2P07Support.virtualSha(e, src, victim, tag);
    }

    public static GameEngine.PindianOutcome safePindian(GameEngine e, Player a, Player b, String purpose) {
        return B2P07Support.safePindian(e, a, b, purpose);
    }

    public static int equipCount(Player p) {
        if (p == null) {
            return 0;
        }
        int n = 0;
        for (EquipSlot slot : EquipSlot.values()) {
            if (p.getEquipment(slot).isPresent()) {
                n++;
            }
        }
        return n;
    }

    /** 标记一次技能实际结算，供 stateTrace/单测观测。 */
    public static void hit(GameState st, int skillId, int seat) {
        addMark(st, key(skillId) + "hit:" + seat, 1);
    }

    /** B2-P08 出牌阶段主动技 AI 固定策略：动作名统一 sn_b2p2_ 前缀，attempted 防刷步。 */
    public static void putActiveAttrs(GameEngine e, Player cur, Map<String, String> attrs,
                                      Set<String> attempted) {
        if (e == null || cur == null || attrs == null || attempted == null
                || attrs.containsKey("b2p2Action") || e.getState() == null || e.getState().isGameOver()
                || e.getState().getPhase() != Phase.PLAY
                || e.getState().getCurrentPlayer() == null
                || e.getState().getCurrentPlayer().getSeatId() != cur.getSeatId() || cur.isDead()) {
            return;
        }
        String[] pick = pickActive(e, cur, e.getState(), attempted);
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
        String first = firstSeat(others) < 0 ? "" : String.valueOf(firstSeat(others));
        Card hand0 = firstHand(cur);
        Card black = findHand(cur, B2P09Support::isBlack);
        Card sha = findHand(cur, Card::isSha);
        if (sk.contains(522) && !cur.getHand().isEmpty()
                && ready(st, seat, 522, attempted, "sn_b2p2_zhizhe9")) {
            return row("sn_b2p2_zhizhe9", "", String.valueOf(hand0.getUid()));
        }
        if (sk.contains(536) && !others.isEmpty()
                && ready(st, seat, 536, attempted, "sn_b2p2_kegou9")) {
            return row("sn_b2p2_kegou9", first, "");
        }
        if (sk.contains(2481) && !others.isEmpty()
                && ready(st, seat, 2481, attempted, "sn_b2p2_pandi9")) {
            return row("sn_b2p2_pandi9", first, "");
        }
        if (sk.contains(821) && !others.isEmpty()
                && ready(st, seat, 821, attempted, "sn_b2p2_tanbei9")) {
            return row("sn_b2p2_tanbei9", first, "");
        }
        if (sk.contains(824) && !others.isEmpty()
                && ready(st, seat, 824, attempted, "sn_b2p2_lueming9")) {
            return row("sn_b2p2_lueming9", first, "");
        }
        if (sk.contains(3944) && !cur.getHand().isEmpty()
                && ready(st, seat, 3944, attempted, "sn_b2p2_zhiyao9")) {
            return row("sn_b2p2_zhiyao9", "", String.valueOf(hand0.getUid()));
        }
        if (sk.contains(1314) && !others.isEmpty()
                && ready(st, seat, 1314, attempted, "sn_b2p2_tunan9")) {
            return row("sn_b2p2_tunan9", first, "");
        }
        if (sk.contains(1316) && !others.isEmpty() && !cur.getHand().isEmpty()
                && ready(st, seat, 1316, attempted, "sn_b2p2_fuhai9")) {
            return row("sn_b2p2_fuhai9", first, String.valueOf(hand0.getUid()));
        }
        if (sk.contains(2625) && !cur.getHand().isEmpty()
                && ready(st, seat, 2625, attempted, "sn_b2p2_xiongsuan9")) {
            return row("sn_b2p2_xiongsuan9", first, String.valueOf(hand0.getUid()));
        }
        if (sk.contains(2455) && !others.isEmpty()
                && ready(st, seat, 2455, attempted, "sn_b2p2_humei9")) {
            return row("sn_b2p2_humei9", first, "");
        }
        if (sk.contains(2881) && ready(st, seat, 2881, attempted, "sn_b2p2_qianxin9")) {
            return row("sn_b2p2_qianxin9", "", "");
        }
        if (sk.contains(2879) && !others.isEmpty()
                && ready(st, seat, 2879, attempted, "sn_b2p2_qianxin707")) {
            return row("sn_b2p2_qianxin707", first, "");
        }
        if (sk.contains(2882) && ready(st, seat, 2882, attempted, "sn_b2p2_zhenxing9")) {
            return row("sn_b2p2_zhenxing9", "", "");
        }
        if (sk.contains(2880) && ready(st, seat, 2880, attempted, "sn_b2p2_zhenxing707")) {
            return row("sn_b2p2_zhenxing707", "", "");
        }
        if (sk.contains(3944) && black != null && sha == null
                && ready(st, seat, 3944, attempted, "sn_b2p2_zhiyao9_alt")) {
            return row("sn_b2p2_zhiyao9_alt", "", String.valueOf(black.getUid()));
        }
        return null;
    }
}
