package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** B2 第 3 包（界包 P03）公共辅助：AI 主动技固定策略、材料/目标选择兜底、重铸与跨回合标记。 */
public final class B2P03Support {
    private B2P03Support() {
    }

    public static List<Card> activeMaterials(SkillContext ctx, List<Card> pool, int minN, int maxN,
                                             String purpose) {
        List<Card> src = pool == null ? List.of() : new ArrayList<>(pool);
        if (ctx.getPurpose() != null && ctx.getPurpose().startsWith("sn_b2p2_")) {
            List<Card> picked = new ArrayList<>();
            for (Integer uid : activeUids(ctx)) {
                for (Card c : src) {
                    if (c.getUid() == uid && picked.stream().noneMatch(x -> x.getUid() == uid)) {
                        picked.add(c);
                        break;
                    }
                }
            }
            if (picked.size() < minN) {
                return List.of();
            }
            return picked.subList(0, Math.min(maxN, picked.size()));
        }
        return B2P02Support.chooseAnyCards(ctx.getEngine(), ctx.getOwnerSeatId(), purpose, src, minN, maxN);
    }

    public static List<Integer> activeUids(SkillContext ctx) {
        Object raw = ctx.get("activeCardUids");
        List<Integer> out = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Number n) {
                    out.add(n.intValue());
                }
            }
        }
        return out;
    }

    /** 取首个合法目标：优先 ctx.targetSeatIds 中存活合法座位，否则按候选兜底。 */
    public static Player targetOrChoose(SkillContext ctx, List<Player> candidates, String purpose,
                                        boolean hostileFirst) {
        GameEngine e = ctx.getEngine();
        if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
            for (Integer sid : ctx.getTargetSeatIds()) {
                for (Player c : candidates) {
                    if (c != null && c.getSeatId() == sid && !c.isDead()) {
                        return c;
                    }
                }
            }
        }
        List<Integer> chosen = B2P02Support.chooseSeatsB2(e, ctx.getOwnerSeatId(), purpose,
                candidates, 1, 1, hostileFirst);
        return chosen.isEmpty() ? null : e.getState().getSeatById(chosen.get(0));
    }

    public static List<Player> targetsOrChoose(SkillContext ctx, List<Player> candidates, int minN, int maxN,
                                               String purpose, boolean hostileFirst) {
        List<Player> ordered = new ArrayList<>();
        if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
            for (Integer sid : ctx.getTargetSeatIds()) {
                for (Player c : candidates) {
                    if (c != null && c.getSeatId() == sid && !c.isDead() && !ordered.contains(c)) {
                        ordered.add(c);
                    }
                }
            }
        }
        if (!ordered.isEmpty() && ordered.size() >= minN
                && ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
            return new ArrayList<>(ordered.subList(0, Math.min(maxN, ordered.size())));
        }
        List<Integer> sids = B2P02Support.chooseSeatsB2(ctx.getEngine(), ctx.getOwnerSeatId(), purpose,
                candidates, minN, maxN, hostileFirst);
        List<Player> out = new ArrayList<>();
        for (Integer sid : sids) {
            Player p = ctx.getState().getSeatById(sid);
            if (p != null && !p.isDead() && !out.contains(p)) {
                out.add(p);
            }
        }
        return out;
    }

    public static String optKey(GameEngine e, int seat, String key, List<String> options, Card anchor) {
        return B2P02Support.opt(e, seat, key, options, anchor);
    }

    /** 普通重铸任意手牌（燕语重铸杀用）：入手牌原牌入弃牌堆并补摸 1 张。 */
    public static boolean recastAnyHandCard(GameEngine e, Player owner, Card c, String tag) {
        if (e == null || owner == null || c == null || !owner.getHand().remove(c)) {
            return false;
        }
        c.clearConvertView();
        if (!e.getState().getDiscardPile().contains(c)) {
            e.getState().getDiscardPile().add(c);
        }
        e.getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                com.sgsreplica.core.sgs.event.EventType.CARD_RECAST, owner.getSeatId(), owner.getSeatId(),
                c, 1, Map.of("skill", tag == null ? "b2p3_recast" : tag)));
        e.getSkillEngine().notifyCardLost(owner, List.of(c), "recast_" + (tag == null ? "b2p3" : tag));
        e.drawCards(owner, 1);
        return true;
    }

    /** 从 holder 手牌/装备/判定区选牌并交给 receiver（广播失去/获得）。 */
    public static boolean giveFieldCard(GameEngine e, Player giver, Player receiver, Card c, String reason) {
        return B2P02Support.gainCardFrom(e, receiver, giver, c, reason);
    }

    /** 将角色装备区全部装备牌移给 receiver 手牌。 */
    public static List<Card> moveAllEquipsToHand(GameEngine e, Player from, Player to, String reason) {
        List<Card> moved = new ArrayList<>();
        for (EquipSlot slot : EquipSlot.values()) {
            Optional<com.sgsreplica.core.sgs.model.Equipment> eq = from.getEquipment(slot);
            if (eq.isPresent() && B2P02Support.gainCardFrom(e, to, from, eq.get().getCard(), reason)) {
                moved.add(eq.get().getCard());
            }
        }
        return moved;
    }

    public static boolean isOtherAlive(Player self, Player p) {
        return p != null && !p.isDead() && p.getSeatId() != self.getSeatId();
    }

    public static List<Player> others(GameState st, Player self, boolean requireHand) {
        List<Player> out = new ArrayList<>();
        for (Player p : st.getSeats()) {
            if (isOtherAlive(self, p) && (!requireHand || !p.getHand().isEmpty())) {
                out.add(p);
            }
        }
        return out;
    }

    public static boolean inAttackRangeOf(GameState st, Player attacker, Player target) {
        return DistanceRules.isInAttackRange(st, attacker, target, true);
    }

    public static int lostHp(Player p) {
        return Math.max(0, p.getMaxHp() - p.getHp());
    }

    public static void markTurnCount(GameState st, String key, int delta) {
        st.addGlobalMark("tm:" + key, delta);
    }

    public static int turnCount(GameState st, String key) {
        return st.getGlobalMark("tm:" + key);
    }

    public static String csv(List<Integer> ids) {
        StringBuilder sb = new StringBuilder();
        for (Integer i : ids) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(i);
        }
        return sb.toString();
    }

    public static String uidsCsv(List<Card> cards) {
        List<Integer> ids = new ArrayList<>();
        for (Card c : cards) {
            ids.add(c.getUid());
        }
        return csv(ids);
    }

    /** P03 出牌阶段主动技 AI 固定策略：仅在持技能且通过前置条件时写 b2p2Action（键统一 sn_b2p2_ 前缀）。 */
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
        } else {
            B2P04Support.putActiveAttrs(e, cur, attrs, attempted);
        }
    }

    private static String[] row(String action, String targets, String uids) {
        return new String[]{action, targets, uids};
    }

    private static boolean onceReady(GameState st, int seat, int skillId, Set<String> attempted, String key) {
        return st.getGlobalMark("as:" + seat + ":" + skillId) == 0 && !attempted.contains(key);
    }

    private static String[] pickA(GameEngine e, Player cur, GameState st, Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        int seat = cur.getSeatId();
        List<Player> others = others(st, cur, false);
        boolean hand = !cur.getHand().isEmpty();
        List<Card> field = e.cardsInHandAndEquip(cur);
        if (sk.contains(1424) && !others.isEmpty()
                && onceReady(st, seat, 1424, attempted, "sn_b2p2_yanzhu")) {
            return row("sn_b2p2_yanzhu", String.valueOf(others.get(0).getSeatId()), "");
        }
        if (sk.contains(1434) && hand && onceReady(st, seat, 1434, attempted, "sn_b2p2_huaiyi")) {
            return row("sn_b2p2_huaiyi", "", "");
        }
        if (sk.contains(1436) && !field.isEmpty()
                && onceReady(st, seat, 1436, attempted, "sn_b2p2_gongqi")) {
            return row("sn_b2p2_gongqi", others.isEmpty() ? "" : String.valueOf(others.get(0).getSeatId()),
                    String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(1437) && !limitedUsed(st, seat, 1437)
                && !attempted.contains("sn_b2p2_jiefan")) {
            return row("sn_b2p2_jiefan", String.valueOf(seat), "");
        }
        if (sk.contains(1445) && !field.isEmpty()) {
            int x = Math.min(2, turnCount(st, "b2SxCnt:" + seat));
            if (field.size() >= x && x > 0 && !attempted.contains("sn_b2p2_shenxing")) {
                List<Card> pick = field.subList(0, x);
                return row("sn_b2p2_shenxing", "", uidsCsv(pick));
            }
            if (x == 0 && !attempted.contains("sn_b2p2_shenxing")) {
                return row("sn_b2p2_shenxing", "", "");
            }
        }
        return null;
    }

    private static String[] pickB(GameEngine e, Player cur, GameState st, Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        int seat = cur.getSeatId();
        List<Player> others = others(st, cur, false);
        List<Card> field = e.cardsInHandAndEquip(cur);
        if (sk.contains(1444) && cur.getEquipmentCount() > 0 && !others.isEmpty()
                && !attempted.contains("sn_b2p2_xianzhou") && !limitedUsed(st, seat, 1444)) {
            return row("sn_b2p2_xianzhou", String.valueOf(others.get(0).getSeatId()), "");
        }
        if (sk.contains(1453) && cur.getHand().stream().anyMatch(Card::isSha)
                && !attempted.contains("sn_b2p2_yanyuRecast")) {
            for (Card c : cur.getHand()) {
                if (c.isSha()) {
                    return row("sn_b2p2_yanyuRecast", "", String.valueOf(c.getUid()));
                }
            }
        }
        if (sk.contains(1457) && !others.isEmpty()
                && onceReady(st, seat, 1457, attempted, "sn_b2p2_ganlu")) {
            Player best = others.get(0);
            for (Player p : others) {
                if (p.getEquipmentCount() > best.getEquipmentCount()) {
                    best = p;
                }
            }
            int otherSeat = best.getSeatId() == seat ? others.get(0).getSeatId() : best.getSeatId();
            if (otherSeat == seat && !others.isEmpty()) {
                otherSeat = others.get(0).getSeatId();
            }
            return row("sn_b2p2_ganlu", seat + "," + otherSeat, "");
        }
        if (sk.contains(1472) && !cur.getHand().isEmpty() && st.getGlobalMark("tm:b2ZjBan:" + seat) == 0
                && !attempted.contains("sn_b2p2_zhanjue")) {
            for (Player p : others) {
                if (!e.isTargetProhibited(cur, p, e.newVirtualCardMeta(Card.SPELL_JUEDOU, "决斗"), true)) {
                    return row("sn_b2p2_zhanjue", String.valueOf(p.getSeatId()), "");
                }
            }
        }
        if (sk.contains(1473) && onceReady(st, seat, 1473, attempted, "sn_b2p2_qinwang")
                && !others.isEmpty()) {
            return row("sn_b2p2_qinwang", "", "");
        }
        if (sk.contains(1474) && cur.getOutsideCardsForSkill(1474).size() > cur.getHp() && !others.isEmpty()
                && !attempted.contains("sn_b2p2_xiansi")) {
            return row("sn_b2p2_xiansi", String.valueOf(others.get(0).getSeatId()), "");
        }
        if (sk.contains(1475) && !others.isEmpty()
                && onceReady(st, seat, 1475, attempted, "sn_b2p2_jixu")) {
            return row("sn_b2p2_jixu", "", "");
        }
        if (sk.contains(1479) && !others.isEmpty() && !attempted.contains("sn_b2p2_fencheng")
                && !limitedUsed(st, seat, 1479)) {
            return row("sn_b2p2_fencheng", String.valueOf(others.get(0).getSeatId()), "");
        }
        return pickC(e, cur, st, attempted);
    }

    private static String[] pickC(GameEngine e, Player cur, GameState st, Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        int seat = cur.getSeatId();
        List<Player> others = others(st, cur, false);
        List<Card> field = e.cardsInHandAndEquip(cur);
        if (sk.contains(1449) && !cur.getOutsideCardsForSkill(1447).isEmpty()
                && !attempted.contains("sn_b2p2_paiyi")) {
            boolean opt1 = st.getGlobalMark("tm:b2PyO1:" + seat) == 0;
            boolean opt2 = st.getGlobalMark("tm:b2PyO2:" + seat) == 0;
            if (opt1 || opt2) {
                return row("sn_b2p2_paiyi", "", "");
            }
        }
        if (sk.contains(1480) && !others(st, cur, true).isEmpty()
                && onceReady(st, seat, 1480, attempted, "sn_b2p2_mieji")) {
            for (Card c : field) {
                boolean weapon = c.equipSlotOrNull() == EquipSlot.WEAPON || isEquipped(cur, c);
                if (weapon || (c.isTrick() && c.isBlack())) {
                    Player t = others(st, cur, true).get(0);
                    return row("sn_b2p2_mieji", String.valueOf(t.getSeatId()), String.valueOf(c.getUid()));
                }
            }
        }
        if (sk.contains(1483) && !field.isEmpty() && !others.isEmpty()
                && onceReady(st, seat, 1483, attempted, "sn_b2p2_mingce")) {
            for (Card c : field) {
                if (c.isSha() || isEquipped(cur, c) || c.equipSlotOrNull() != null) {
                    return row("sn_b2p2_mingce", String.valueOf(others.get(0).getSeatId()),
                            String.valueOf(c.getUid()));
                }
            }
        }
        if (sk.contains(1454) && !cur.getHand().isEmpty() && !others.isEmpty()
                && !attempted.contains("sn_b2p2_jiaozhao")) {
            return row("sn_b2p2_jiaozhao", "", String.valueOf(cur.getHand().get(0).getUid()));
        }
        if (sk.contains(2154) && !field.isEmpty() && !limitedUsed(st, seat, 2154)
                && !attempted.contains("sn_b2p2_yongjin")) {
            return row("sn_b2p2_yongjin", "", String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(1464) && !attempted.contains("sn_b2p2_jianyan") && hasOtherMale(st, seat)) {
            return row("sn_b2p2_jianyan", "", "");
        }
        if (sk.contains(1465) && onceReady(st, seat, 1465, attempted, "sn_b2p2_anxu") && others.size() >= 2) {
            return row("sn_b2p2_anxu", others.get(0).getSeatId() + "," + others.get(1).getSeatId(), "");
        }
        if (sk.contains(1471) && !field.isEmpty() && !attempted.contains("sn_b2p2_fuman")) {
            return row("sn_b2p2_fuman", others.isEmpty() ? String.valueOf(seat)
                    : String.valueOf(others.get(0).getSeatId()),
                    String.valueOf(field.get(0).getUid()));
        }
        if (sk.contains(1482) && B2P03Support.lostHp(cur) > 0
                && field.size() >= B2P03Support.lostHp(cur) && st.getGlobalMark("as:" + seat + ":1482") == 0
                && !attempted.contains("sn_b2p2_quji")) {
            int x = B2P03Support.lostHp(cur);
            return row("sn_b2p2_quji", "", uidsCsv(field.subList(0, x)));
        }
        if (sk.contains(423) && !cur.getHand().isEmpty()
                && onceReady(st, seat, 423, attempted, "sn_b2p2_qice")) {
            return row("sn_b2p2_qice", "", "");
        }
        return null;
    }

    private static boolean hasOtherMale(GameState st, int seat) {
        for (Player p : st.getSeats()) {
            if (!p.isDead() && p.getSeatId() != seat && p.getGender() == 1) {
                return true;
            }
        }
        return false;
    }

    public static boolean limitedUsed(GameState st, int seat, int skillId) {
        return st.getGlobalMark("b2p3:lim:" + skillId + ":" + seat) > 0;
    }

    public static void markLimitedUsed(SkillContext ctx, Player owner, int skillId) {
        ctx.getState().setGlobalMark("b2p3:lim:" + skillId + ":" + owner.getSeatId(), 1);
        if (ctx.getSkillState() != null) {
            ctx.getSkillState().setLimitedUsed(true);
        }
        ctx.getEngine().getSkillEngine().syncSkillTagsToTrace();
    }

    public static boolean tryOncePerTurn(GameState st, Player owner, int skillId) {
        return YinLeiSupport.tryActiveOnce(st, owner.getSeatId(), skillId);
    }

    private static final Set<SkillEngine> COLOR_GUARD_ENGINES =
            java.util.Collections.synchronizedSet(
                    java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    /** 司敌/潜袭同色用打出牌限制守卫（仅对已置 tm: 色键座位生效，回合/阶段标记自行清理）。 */
    public static void ensureColorBanGuard(GameEngine e) {
        if (e == null || e.getSkillEngine() == null) {
            return;
        }
        SkillEngine se = e.getSkillEngine();
        synchronized (COLOR_GUARD_ENGINES) {
            if (COLOR_GUARD_ENGINES.contains(se)) {
                return;
            }
            COLOR_GUARD_ENGINES.add(se);
        }
        se.addDeclaredPlayGuard((eng, actor, card, mats, stage) -> {
            if (actor == null || card == null || eng.getState() == null) {
                return true;
            }
            int seat = actor.getSeatId();
            int sidi = eng.getState().getGlobalMark("tm:b2SidiColor:" + seat);
            int qx = eng.getState().getGlobalMark("tm:b2QianxiColor:" + seat);
            if (sidi == 0 && qx == 0) {
                return true;
            }
            boolean red = card.isRed();
            boolean black = card.isBlack();
            if ((sidi == 1 || qx == 1) && red) {
                return false;
            }
            return (sidi != 2 && qx != 2) || !black;
        });
    }

    public static void clearLimitedUsed(GameEngine e, Player owner, int skillId) {
        if (owner == null) {
            return;
        }
        e.getState().removeGlobalMark("b2p3:lim:" + skillId + ":" + owner.getSeatId());
        e.getState().removeGlobalMark("lim:" + owner.getSeatId() + ":" + skillId);
        for (SkillBinding b : e.getSkillEngine().getRegistry().getBindingsSnapshot()) {
            if (b.getOwnerSeatId() == owner.getSeatId() && b.getSkill().skillId() == skillId
                    && b.getState() != null) {
                b.getState().setLimitedUsed(false);
            }
        }
    }

    public static boolean isEquipped(Player p, Card c) {
        return p != null && c != null && p.getEquipmentSlots().values().stream()
                .anyMatch(eq -> eq.getCard().getUid() == c.getUid());
    }

    public static boolean isHostileBetween(GameState st, Player a, Player b) {
        return AiPlayerController.isHostile(st, a, b);
    }

    public static boolean sameSuit(Card a, Card b) {
        Suit sa = a.getEffectiveSuit();
        Suit sb = b.getEffectiveSuit();
        return sa != Suit.UNKNOWN && sa == sb;
    }
}
