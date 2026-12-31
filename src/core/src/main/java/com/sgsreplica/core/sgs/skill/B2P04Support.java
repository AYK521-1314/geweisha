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

/** B2 第 4 包公共辅助：AI 主动技固定策略、外挂牌/声明牌名/基础牌判定，复用 P02/P03 既有通道。 */
public final class B2P04Support {
    private B2P04Support() {
    }

    public static boolean isBasic(Card c) {
        return c != null && (c.isSha() || c.isShan() || c.isTao() || c.getSpellId() == Card.SPELL_JIU);
    }

    public static boolean isNormalTrick(Card c) {
        return c != null && c.isTrick() && !c.isDelayedTrick();
    }

    public static int lostHp(Player p) {
        return p == null ? 0 : Math.max(0, p.getMaxHp() - p.getHp());
    }

    public static List<Player> others(GameState st, Player self, boolean requireHand) {
        return B2P03Support.others(st, self, requireHand);
    }

    /** 阶段判定优先用上下文显式 phase（主动技入口未设 phase 时回退全局阶段）。 */
    public static com.sgsreplica.core.sgs.model.Phase phaseOf(SkillContext ctx) {
        return ctx.getPhase() != null ? ctx.getPhase() : ctx.getState().getPhase();
    }

    public static boolean aliveOwner(SkillContext ctx) {
        Player o = ctx.getOwner();
        return o != null && !o.isDead() && ctx.getState() != null && !ctx.getState().isGameOver();
    }

    public static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    public static Card anchorCard(SkillContext ctx, Player p) {
        return ctx.getCard() != null ? ctx.getCard()
                : (p != null && !p.getHand().isEmpty() ? p.getHand().get(0) : null);
    }

    public static boolean tryOncePerTurn(GameState st, Player owner, int skillId) {
        return B2P03Support.tryOncePerTurn(st, owner, skillId);
    }

    public static boolean limitedUsed(GameState st, int seat, int skillId) {
        return B2P03Support.limitedUsed(st, seat, skillId);
    }

    public static void markLimitedUsed(SkillContext ctx, Player owner, int skillId) {
        B2P03Support.markLimitedUsed(ctx, owner, skillId);
    }

    public static List<Integer> activeUids(SkillContext ctx) {
        return B2P03Support.activeUids(ctx);
    }

    public static List<Card> activeMaterials(SkillContext ctx, List<Card> pool, int minN, int maxN,
                                             String purpose) {
        return B2P03Support.activeMaterials(ctx, pool, minN, maxN, purpose);
    }

    public static Player targetOrChoose(SkillContext ctx, List<Player> candidates, String purpose,
                                        boolean hostileFirst) {
        return B2P03Support.targetOrChoose(ctx, candidates, purpose, hostileFirst);
    }

    public static List<Player> targetsOrChoose(SkillContext ctx, List<Player> candidates, int minN, int maxN,
                                               String purpose, boolean hostileFirst) {
        return B2P03Support.targetsOrChoose(ctx, candidates, minN, maxN, purpose, hostileFirst);
    }

    public static String opt(GameEngine e, int seat, String key, List<String> options, Card anchor) {
        return B2P02Support.opt(e, seat, key, options, anchor);
    }

    public static boolean confirm(GameEngine e, Player owner, Player target, String purpose, Card anchor) {
        return B2P02Support.confirm(e, owner, target, purpose, anchor);
    }

    public static String uidsCsv(List<Card> cards) {
        return B2P03Support.uidsCsv(cards);
    }

    public static String csv(List<Integer> ids) {
        return B2P03Support.csv(ids);
    }

    public static List<Player> aliveAll(GameState st) {
        List<Player> out = new ArrayList<>();
        for (Player p : st.getSeats()) {
            if (!p.isDead()) {
                out.add(p);
            }
        }
        return out;
    }

    public static boolean isEquipOrJudge(Player p, Card c) {
        if (p == null || c == null) {
            return false;
        }
        if (p.getJudgeArea().contains(c)) {
            return true;
        }
        return p.getEquipmentSlots().values().stream().anyMatch(eq -> eq.getCard().getUid() == c.getUid());
    }

    public static boolean awakened(SkillContext ctx, int skillId) {
        return ctx.getState().getGlobalMark("b2p4:awake:" + skillId + ":" + ctx.getOwner().getSeatId()) > 0;
    }

    public static void markAwakened(SkillContext ctx, int skillId, int... grantedSkills) {
        Player o = ctx.getOwner();
        ctx.getState().setGlobalMark("b2p4:awake:" + skillId + ":" + o.getSeatId(), 1);
        for (int g : grantedSkills) {
            ctx.getEngine().getSkillEngine().grantGeneralSkill(o.getSeatId(), g);
        }
        ctx.getEngine().getSkillEngine().syncSkillTagsToTrace();
    }

    /** 交换两名角色全部装备（甘露）：逐槽位先摘后装，牌进 stateTrace。 */
    public static void swapEquipments(GameEngine e, Player a, Player b, String reason) {
        for (EquipSlot slot : EquipSlot.values()) {
            if (a.isEquipSlotAbolished(slot) || b.isEquipSlotAbolished(slot)) {
                continue;
            }
            Card ca = a.getEquipment(slot).map(eq -> eq.getCard()).orElse(null);
            Card cb = b.getEquipment(slot).map(eq -> eq.getCard()).orElse(null);
            if (ca == cb) {
                continue;
            }
            if (ca != null) {
                e.removeEquipment(a, slot, reason, com.sgsreplica.core.sgs.model.EquipDest.DETACHED, null);
            }
            if (cb != null) {
                e.removeEquipment(b, slot, reason, com.sgsreplica.core.sgs.model.EquipDest.DETACHED, null);
            }
            if (cb != null) {
                a.equip(new com.sgsreplica.core.sgs.model.Equipment(cb, slot, 0, 0, 0));
            }
            if (ca != null) {
                b.equip(new com.sgsreplica.core.sgs.model.Equipment(ca, slot, 0, 0, 0));
            }
        }
        e.getSkillEngine().syncEquipmentSkills();
    }

    public static String cardType(Card c) {
        if (isBasic(c)) {
            return "basic";
        }
        return c != null && c.isTrick() ? "trick" : "equip";
    }

    public static int cardTypeCode(Card c) {
        return switch (cardType(c)) {
            case "basic" -> 1;
            case "trick" -> 2;
            default -> 3;
        };
    }

    /** 声明牌名：从常见牌名中取 AI 选项或 ctx 指定，保持确定性。 */
    public static String declaredCardName(SkillContext ctx, GameEngine e, int seat, String purpose) {
        List<String> names = List.of("杀", "闪", "桃", "酒", "过河拆桥", "顺手牵羊", "决斗", "南蛮入侵", "无懈可击");
        if (ctx.getPurpose() != null && ctx.getPurpose().startsWith("sn_b2p2_")) {
            int idx = ctx.getTargetSeatIds().isEmpty() ? 0 : Math.abs(ctx.getTargetSeatIds().get(0)) % names.size();
            return names.get(idx);
        }
        String pick = opt(e, seat, purpose, names, ctx.getCard());
        return names.contains(pick) ? pick : names.get(0);
    }

    /** 外挂牌计数与放入（全部进 stateTrace 的 :out=）。 */
    public static int outsideCount(Player p, int skillGroup) {
        return p == null ? 0 : p.getOutsideCardsForSkill(skillGroup).size();
    }

    public static void addOutside(Player p, int skillGroup, Card c) {
        if (p != null && c != null) {
            p.addOutsideCard(skillGroup, c);
        }
    }

    public static boolean removeOutside(GameEngine e, Player p, int skillGroup, Card c) {
        return p != null && c != null && p.removeOutsideCard(skillGroup, c);
    }

    /** 从牌堆随机找一张装备牌并直接置入目标空装备栏（安国分支）。 */
    public static boolean equipRandomFromDeck(GameEngine e, Player target, String reason) {
        if (e == null || target == null || e.getState().getDrawPile().isEmpty()) {
            return false;
        }
        List<Card> pool = new ArrayList<>();
        for (Card c : e.getState().getDrawPile().snapshot()) {
            if (c.equipSlotOrNull() != null && !target.isEquipSlotAbolished(c.equipSlotOrNull())) {
                pool.add(c);
            }
        }
        if (pool.isEmpty()) {
            return false;
        }
        Card pick = pool.get(Math.floorMod(target.getSeatId() + e.getState().getRound(), pool.size()));
        e.getState().getDrawPile().removeCard(pick);
        return e.equipHandCardToEmptySlot(target, target, pick, reason);
    }

    public static int countryCount(GameState st) {
        Set<Integer> cs = new java.util.HashSet<>();
        for (Player p : st.getSeats()) {
            if (!p.isDead()) {
                cs.add(p.getCountry());
            }
        }
        return cs.size();
    }

    public static int minHandCount(GameState st, Player self) {
        int min = Integer.MAX_VALUE;
        for (Player p : st.getSeats()) {
            if (!p.isDead() && p.getHand().size() < min) {
                min = p.getHand().size();
            }
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    public static int minHp(GameState st) {
        int min = Integer.MAX_VALUE;
        for (Player p : st.getSeats()) {
            if (!p.isDead() && p.getHp() < min) {
                min = p.getHp();
            }
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    public static int minEquipCount(GameState st, Player self) {
        int min = Integer.MAX_VALUE;
        for (Player p : st.getSeats()) {
            if (!p.isDead() && p.getEquipmentCount() < min) {
                min = p.getEquipmentCount();
            }
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    /** P04 出牌阶段主动技 AI 固定策略（能发动则发动，attempted 防刷步）。 */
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
        String[] pick = pickA(e, cur, st, attempted);
        if (pick == null) {
            pick = pickB(e, cur, st, attempted);
        }
        if (pick != null) {
            attrs.put("b2p2Action", pick[0]);
            attrs.put("b2p2ActionTargets", pick[1]);
            attrs.put("b2p2ActionUids", pick[2]);
        }
        B2P05Support.putActiveAttrs(e, cur, attrs, attempted);
        B2P06Support.putActiveAttrs(e, cur, attrs, attempted);
        B2P07Support.putActiveAttrs(e, cur, attrs, attempted);
        B2P08Support.putActiveAttrs(e, cur, attrs, attempted);
        B2P09Support.putActiveAttrs(e, cur, attrs, attempted);
    }

    private static String[] row(String action, String targets, String uids) {
        return new String[]{action, targets, uids};
    }

    private static boolean once(GameState st, int seat, int id, Set<String> attempted, String key) {
        return st.getGlobalMark("as:" + seat + ":" + id) == 0 && !attempted.contains(key);
    }

    private static String[] pickA(GameEngine e, Player cur, GameState st, Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        int seat = cur.getSeatId();
        List<Player> others = others(st, cur, false);
        List<Card> field = e.cardsInHandAndEquip(cur);
        if (sk.contains(1489) && !field.isEmpty() && !others.isEmpty()
                && !attempted.contains("sn_b2p2_pindi")) {
            return row("sn_b2p2_pindi", String.valueOf(others.get(0).getSeatId()),
                    String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(2711) && !others.isEmpty() && once(st, seat, 2711, attempted, "sn_b2p2_anguo")) {
            return row("sn_b2p2_anguo", String.valueOf(others.get(0).getSeatId()), "");
        }
        if (sk.contains(2719) && !cur.getHand().isEmpty() && !others.isEmpty()
                && once(st, seat, 2719, attempted, "sn_b2p2_junxing")) {
            return row("sn_b2p2_junxing", String.valueOf(others.get(0).getSeatId()),
                    String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(2720) && !cur.getHand().isEmpty() && !others.isEmpty()
                && once(st, seat, 2720, attempted, "sn_b2p2_mingjian")) {
            return row("sn_b2p2_mingjian", String.valueOf(others.get(0).getSeatId()), "");
        }
        if (sk.contains(1486) && !field.isEmpty() && !attempted.contains("sn_b2p2_jiqiao")) {
            return row("sn_b2p2_jiqiao", "", String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(405) && !others.isEmpty() && once(st, seat, 405, attempted, "sn_b2p2_mingce")) {
            for (Card c : field) {
                if (c.isSha() || c.equipSlotOrNull() != null) {
                    return row("sn_b2p2_mingce", String.valueOf(others.get(0).getSeatId()),
                            String.valueOf(c.getUid()));
                }
            }
        }
        if (sk.contains(433) && !field.isEmpty() && once(st, seat, 433, attempted, "sn_b2p2_gongqi")) {
            return row("sn_b2p2_gongqi", others.isEmpty() ? "" : String.valueOf(others.get(0).getSeatId()),
                    String.valueOf(field.get(0).getUid()));
        }
        return null;
    }

    private static String[] pickB(GameEngine e, Player cur, GameState st, Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        int seat = cur.getSeatId();
        List<Player> others = others(st, cur, false);
        List<Card> field = e.cardsInHandAndEquip(cur);
        if (sk.contains(429) && others.size() >= 2 && once(st, seat, 429, attempted, "sn_b2p2_anxu")) {
            Player a = others.get(0), b = others.get(1);
            if (a.getHand().size() != b.getHand().size()) {
                Player low = a.getHand().size() < b.getHand().size() ? a : b;
                Player high = low == a ? b : a;
                return row("sn_b2p2_anxu", low.getSeatId() + "," + high.getSeatId(), "");
            }
        }
        if (sk.contains(412) && once(st, seat, 412, attempted, "sn_b2p2_ganlu") && others.size() >= 2) {
            return row("sn_b2p2_ganlu", others.get(0).getSeatId() + "," + others.get(1).getSeatId(), "");
        }
        if (sk.contains(236) && once(st, seat, 236, attempted, "sn_b2p2_sanyao") && !field.isEmpty()) {
            return row("sn_b2p2_sanyao", "", String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(238) && once(st, seat, 238, attempted, "sn_b2p2_zhenjun")) {
            return row("sn_b2p2_zhenjun", "", "");
        }
        if (sk.contains(434) && !B2P04Support.limitedUsed(st, seat, 434)
                && !attempted.contains("sn_b2p2_jiefan4")) {
            return row("sn_b2p2_jiefan4", String.valueOf(seat), "");
        }
        if (sk.contains(2718) && !field.isEmpty()) {
            for (Card c : field) {
                if (c.getEffectiveSuit() == Suit.SPADE || c.getEffectiveSuit() == Suit.CLUB) {
                    return row("sn_b2p2_huomo", "", String.valueOf(c.getUid()));
                }
            }
        }
        return null;
    }
}
