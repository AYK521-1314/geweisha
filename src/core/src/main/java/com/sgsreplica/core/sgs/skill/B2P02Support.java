package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.resolution.SkillDuelFrame;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** B2 第 2 包（界包）公共辅助：非锁定技失效规则、跨区选牌/选座/选项兜底、拿牌与虚拟决斗。 */
public final class B2P02Support {
    private static final Set<SkillEngine> VETO_ENGINES =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private static final Predicate<SkillBinding> NON_LOCK_VETO = b -> {
        if (b == null || b.getOrigin() != SkillOrigin.GENERAL
                || b.getSkill().tags().contains(SkillTag.LOCKED)) {
            return false;
        }
        return b.getSkill().skillId() != 701;
    };

    private B2P02Support() {
    }

    /** 非锁定技失效 globalMark（tm: 前缀随回合结束由 YinLeiSupport 统一清理）。 */
    public static String nonLockVetoKey(int seatId) {
        return "tm:b2NlVeto:" + seatId;
    }

    public static void markNonLockVeto(GameState st, int seatId) {
        if (st != null) {
            st.setGlobalMark(nonLockVetoKey(seatId), 1);
        }
    }

    /** 非锁定技失效 veto 规则（仅作用 GENERAL 且非 LOCKED 标签技能；必须考虑 owner 的 tm 标记，故绑定到引擎查询）。 */
    public static void ensureNonLockVetoRule(GameEngine e) {
        if (e == null || e.getSkillEngine() == null) {
            return;
        }
        SkillEngine se = e.getSkillEngine();
        synchronized (VETO_ENGINES) {
            if (VETO_ENGINES.contains(se)) {
                return;
            }
            VETO_ENGINES.add(se);
        }
        se.addSkillVetoRule(b -> {
            if (b == null || b.getOrigin() != SkillOrigin.GENERAL
                    || b.getSkill().tags().contains(SkillTag.LOCKED)) {
                return false;
            }
            return se.gameEngine().getState().getGlobalMark(nonLockVetoKey(b.getOwnerSeatId())) > 0;
        });
    }

    /** 禁酒(1461)判定：当前回合角色持有 1461 时，其它座位角色不能使用酒（纯函数，GameEngine/AI 共用）。 */
    public static boolean isJiuUseBanned(GameState st, Player actor) {
        if (st == null || actor == null || st.getCurrentPlayer() == null) {
            return false;
        }
        Player cur = st.getCurrentPlayer();
        return cur.getSeatId() != actor.getSeatId() && cur.getActiveGeneralSkillIds().contains(1461);
    }

    /** 跨任意区域候选选牌：askRawDecision 不经手牌过滤，非法/空选时按 minN 确定性兜底、maxN 截断。 */
    public static List<Card> chooseAnyCards(GameEngine e, int chooserSeat, String purpose,
                                            List<Card> pool, int minN, int maxN) {
        if (pool == null || pool.isEmpty() || maxN <= 0) {
            return List.of();
        }
        List<Card> legal = new ArrayList<>();
        for (Card c : pool) {
            if (c != null && legal.stream().noneMatch(x -> x.getUid() == c.getUid())) {
                legal.add(c);
            }
        }
        if (legal.isEmpty()) {
            return List.of();
        }
        int min = Math.max(0, Math.min(minN, legal.size()));
        int max = Math.max(min, Math.min(maxN, legal.size()));
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose == null ? "b2p2_choose_cards" : purpose);
        Request req = Request.of(RequestType.CHOOSE_CARDS, chooserSeat, chooserSeat, chooserSeat,
                List.copyOf(legal), min, max, attrs);
        RequestDecision raw = e.askRawDecision(chooserSeat, req);
        List<Card> out = new ArrayList<>();
        if (raw != null && !"pass".equals(raw.getAction())) {
            for (Integer uid : raw.getSelectedCardUids()) {
                if (uid == null || out.size() >= max) {
                    continue;
                }
                for (Card c : legal) {
                    if (c.getUid() == uid && out.stream().noneMatch(x -> x.getUid() == uid)) {
                        out.add(c);
                        break;
                    }
                }
            }
        }
        for (Card c : legal) {
            if (out.size() >= min) {
                break;
            }
            if (out.stream().noneMatch(x -> x.getUid() == c.getUid())) {
                out.add(c);
            }
        }
        return out;
    }

    /** 选座位（按 legal 顺序兜底到 minCount；minCount=0 且未选时返回空表允许放弃）。 */
    public static List<Integer> chooseSeatsB2(GameEngine e, int chooserSeat, String purpose,
                                              List<Player> candidates, int minN, int maxN,
                                              boolean preferHostileFirst) {
        if (candidates == null || maxN <= 0) {
            return List.of();
        }
        List<Integer> legal = new ArrayList<>();
        for (Player p : candidates) {
            if (p != null && !p.isDead() && !legal.contains(p.getSeatId())) {
                legal.add(p.getSeatId());
            }
        }
        if (legal.isEmpty()) {
            return List.of();
        }
        int min = Math.max(0, Math.min(minN, legal.size()));
        int max = Math.max(min, Math.min(maxN, legal.size()));
        List<Integer> ordered = new ArrayList<>(legal);
        Player chooser = e.getState().getSeatById(chooserSeat);
        if (preferHostileFirst && chooser != null) {
            ordered.sort((a, b) -> Boolean.compare(
                    AiPlayerController.isHostile(e.getState(), chooser, e.getState().getSeatById(b)),
                    AiPlayerController.isHostile(e.getState(), chooser, e.getState().getSeatById(a))));
        }
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose == null ? "b2p2_choose_seat" : purpose);
        StringBuilder sb = new StringBuilder();
        for (Integer sid : ordered) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(sid);
        }
        attrs.put("candidateSeats", sb.toString());
        attrs.put("maxCnt", String.valueOf(max));
        Request req = Request.of(RequestType.CONFIRM, chooserSeat, chooserSeat, chooserSeat,
                List.of(), 0, 0, attrs);
        RequestDecision raw = e.askRawDecision(chooserSeat, req);
        List<Integer> out = new ArrayList<>();
        if (raw != null && !"pass".equals(raw.getAction())) {
            for (Integer sid : raw.getTargetSeatIds()) {
                if (sid != null && legal.contains(sid) && !out.contains(sid) && out.size() < max) {
                    out.add(sid);
                }
            }
        }
        if (out.isEmpty() && min == 0 && (raw == null || "pass".equals(raw.getAction())
                || raw.getTargetSeatIds().isEmpty())) {
            return List.of();
        }
        for (Integer sid : ordered) {
            if (out.size() >= min) {
                break;
            }
            if (!out.contains(sid)) {
                out.add(sid);
            }
        }
        return out;
    }

    /** 固定选项决策：AiPlayerController 对 sn_opt: 默认取 opts[0]，测试控制器可按 action 指定。 */
    public static String opt(GameEngine e, int chooserSeat, String key, List<String> options, Card anchor) {
        return ShenSkillSupport.option(e, chooserSeat, "sn_opt:b2p2_" + key, options, anchor);
    }

    /** 确认询问（走引擎 askConfirm 语义，purpose 便于单测与战报追踪）。 */
    public static boolean confirm(GameEngine e, Player owner, Player target, String purpose, Card anchor) {
        if (e == null || owner == null) {
            return false;
        }
        Card c = anchor != null ? anchor : (owner.getHand().isEmpty() ? null : owner.getHand().get(0));
        if (c == null) {
            c = e.newVirtualCardMeta(Card.SPELL_TAO, "桃");
        }
        Request req = Request.of(RequestType.CONFIRM, owner.getSeatId(), owner.getSeatId(),
                target != null ? target.getSeatId() : owner.getSeatId(), List.of(c), 0, 1,
                Map.of("purpose", purpose == null ? "b2p2_confirm" : purpose, "generalSkill", "true"));
        RequestDecision d = e.askController(owner.getSeatId(), req);
        return d != null && !d.getSelectedCardUids().isEmpty() && !"pass".equals(d.getAction());
    }

    /** 从 holder 区域（手牌/装备/判定区）把一张牌转到 receiver 手牌并广播失去与获得钩子。 */
    public static boolean gainCardFrom(GameEngine e, Player receiver, Player holder, Card c, String reason) {
        if (e == null || receiver == null || holder == null || c == null || receiver.isDead()) {
            return false;
        }
        if (holder.getHand().remove(c)) {
            cardResetView(c);
            receiver.getHand().add(c);
            e.getSkillEngine().notifyCardLost(holder, List.of(c), reason, true, receiver);
            e.getSkillEngine().notifyCardGained(receiver, List.of(c), reason, holder);
            return true;
        }
        for (EquipSlot slot : EquipSlot.values()) {
            Optional<Equipment> eq = holder.getEquipment(slot);
            if (eq.isPresent() && eq.get().getCard().getUid() == c.getUid()) {
                boolean ok = e.removeEquipment(holder, slot, reason, EquipDest.TO_RECEIVER_HAND, receiver)
                        .isPresent();
                if (ok) {
                    e.getSkillEngine().syncEquipmentSkills();
                }
                return ok;
            }
        }
        if (holder.getJudgeArea().remove(c)) {
            cardResetView(c);
            receiver.getHand().add(c);
            e.getSkillEngine().notifyCardGained(receiver, List.of(c), reason);
            return true;
        }
        return false;
    }

    private static void cardResetView(Card c) {
        c.clearConvertView();
    }

    /** 弃置场上一张牌（手牌/装备走 discardPlayerCard；判定区牌移除入弃牌堆并清转化视图）。 */
    public static boolean discardFieldCard(GameEngine e, Player holder, Card c, String reason) {
        if (e == null || holder == null || c == null) {
            return false;
        }
        if (holder.getHand().contains(c) || holder.getEquipmentSlots().values().stream()
                .anyMatch(eq -> eq.getCard().getUid() == c.getUid())) {
            return e.discardPlayerCard(holder, c, reason);
        }
        if (holder.getJudgeArea().remove(c)) {
            c.clearConvertView();
            if (!e.getState().getDiscardPile().contains(c)) {
                e.getState().getDiscardPile().add(c);
            }
            e.getSkillEngine().notifyCardToDiscard(c, holder, reason);
            e.getSkillEngine().notifyB2DiscardBatch(List.of(c), holder, reason);
            return true;
        }
        return false;
    }

    /** 把自己装备区一张装备牌移入他人空装备栏（DETACHED 不丢不弃堆，触发枭姬/装备同步；目标栏须空闲未废除）。 */
    public static boolean transferOwnEquipTo(GameEngine e, Player from, Player to, Card equipCard, String reason) {
        if (e == null || from == null || to == null || equipCard == null || to.isDead()) {
            return false;
        }
        EquipSlot slot = null;
        for (EquipSlot es : EquipSlot.values()) {
            if (from.getEquipment(es).map(eq -> eq.getCard().getUid() == equipCard.getUid()).orElse(false)) {
                slot = es;
                break;
            }
        }
        if (slot == null || to.isEquipSlotAbolished(slot) || to.getEquipment(slot).isPresent()) {
            return false;
        }
        Optional<Equipment> removed = e.removeEquipment(from, slot, reason, EquipDest.DETACHED, null);
        if (removed.isEmpty()) {
            return false;
        }
        to.equip(removed.get());
        e.getSkillEngine().syncEquipmentSkills();
        return true;
    }

    /** 从弃牌堆取一张满足条件的牌（从堆尾最新弃置起找，确定性），返回取到的牌或 null。 */
    public static Card takeFromDiscard(GameEngine e, Player receiver, Predicate<Card> pred, String reason) {
        if (e == null || receiver == null || receiver.isDead()) {
            return null;
        }
        List<Card> pile = e.getState().getDiscardPile();
        for (int i = pile.size() - 1; i >= 0; i--) {
            Card c = pile.get(i);
            if (pred == null || pred.test(c)) {
                pile.remove(i);
                c.clearConvertView();
                receiver.getHand().add(c);
                e.getSkillEngine().notifyCardGained(receiver, List.of(c), reason);
                return c;
            }
        }
        return null;
    }

    /** 从 owner 手中或装备区移除一张牌并弃置（镇军/破军前置用，返回是否实际弃置）。 */
    public static boolean discardAnyOf(GameEngine e, Player holder, Card c, String reason) {
        return e != null && holder != null && c != null && e.discardPlayerCard(holder, c, reason);
    }

    /** 虚拟决斗帧：duelUser 使用决斗、duelTarget 为对方，firstShaSeat 为先出杀方（通常为目标方），tag 记录来源。 */
    public static void runVirtualDuel(GameEngine e, Player duelUser, Player duelTarget,
                                      int firstShaSeat, String tag) {
        if (e == null || duelUser == null || duelTarget == null || duelUser.isDead() || duelTarget.isDead()
                || duelUser.getSeatId() == duelTarget.getSeatId()) {
            return;
        }
        Card duel = e.newVirtualCardMeta(Card.SPELL_JUEDOU, "决斗");
        e.getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                com.sgsreplica.core.sgs.event.EventType.CARD_USE, duelUser.getSeatId(),
                duelTarget.getSeatId(), duel, 2, Map.of("skill", tag == null ? "b2p2" : tag)));
        e.getResolutionStack().push(new SkillDuelFrame(duel, duelUser.getSeatId(), firstShaSeat));
        e.drainResolutionStack();
    }

    /** 界包主动技 AI 固定策略预检：仅当座位持对应技能且非极略持有者时写入 b2p2Action 属性（旧池零属性写入）。 */
    public static void putActiveAttrs(GameEngine e, Player cur, Map<String, String> attrs,
                                      Set<String> attempted) {
        if (e == null || cur == null || attrs == null || attempted == null) {
            return;
        }
        attrs.remove("b2p2Action");
        attrs.remove("b2p2ActionTargets");
        attrs.remove("b2p2ActionUids");
        GameState st = e.getState();
        if (st == null || st.isGameOver() || st.getPhase() != Phase.PLAY
                || st.getCurrentPlayer() == null || st.getCurrentPlayer().getSeatId() != cur.getSeatId()
                || cur.isDead()) {
            return;
        }
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        int seat = cur.getSeatId();
        String[] pick = pickActiveFirst(e, cur, st, attempted, sk, seat);
        if (pick == null) {
            pick = pickActiveSecond(e, cur, st, attempted, sk, seat);
        }
        if (pick != null) {
            attrs.put("b2p2Action", pick[0]);
            attrs.put("b2p2ActionTargets", pick[1]);
            attrs.put("b2p2ActionUids", pick[2]);
        } else {
            B2P03Support.putActiveAttrs(e, cur, attrs, attempted);
        }
    }

    private static String[] pickActiveFirst(GameEngine e, Player cur, GameState st, Set<String> attempted,
                                            List<Integer> sk, int seat) {
        boolean hand = !cur.getHand().isEmpty();
        boolean cards = !e.cardsInHandAndEquip(cur).isEmpty();
        boolean other = false;
        boolean otherHand = false;
        for (Player p : st.getSeats()) {
            if (!p.isDead() && p.getSeatId() != seat) {
                other = true;
                if (!p.getHand().isEmpty()) {
                    otherHand = true;
                }
            }
        }
        if (sk.contains(699) && hand && !attempted.contains("sn_b2p2_rende")) {
            for (Player p : st.getSeats()) {
                if (!p.isDead() && p.getSeatId() != seat
                        && st.getGlobalMark("tm:b2RdTo:" + seat + ":" + p.getSeatId()) == 0) {
                    String uids = cur.getHand().size() >= 2
                            ? cur.getHand().get(0).getUid() + "," + cur.getHand().get(1).getUid()
                            : String.valueOf(cur.getHand().get(0).getUid());
                    return new String[]{"sn_b2p2_rende", String.valueOf(p.getSeatId()), uids};
                }
            }
        }
        if (sk.contains(701) && cards && otherHand && st.getGlobalMark("as:" + seat + ":701") == 0
                && !attempted.contains("sn_b2p2_yijue")) {
            return new String[]{"sn_b2p2_yijue", "", ""};
        }
        if (sk.contains(689) && !sk.contains(321) && cards && st.getGlobalMark("as:" + seat + ":689") == 0
                && !attempted.contains("sn_b2p2_zhiheng")) {
            List<Card> src = hand ? cur.getHand() : e.cardsInHandAndEquip(cur);
            StringBuilder sb = new StringBuilder();
            for (Card c : src) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(c.getUid());
            }
            return new String[]{"sn_b2p2_zhiheng", "", sb.toString()};
        }
        if (sk.contains(710) && cards && cur.getHp() >= 3 && st.getGlobalMark("as:" + seat + ":710") == 0
                && !attempted.contains("sn_b2p2_kurou")) {
            return new String[]{"sn_b2p2_kurou", "", ""};
        }
        if (sk.contains(713) && hand && other && st.getGlobalMark("as:" + seat + ":713") == 0
                && !attempted.contains("sn_b2p2_fanjian")) {
            return new String[]{"sn_b2p2_fanjian", "", ""};
        }
        return null;
    }

    private static String[] pickActiveSecond(GameEngine e, Player cur, GameState st, Set<String> attempted,
                                             List<Integer> sk, int seat) {
        boolean hand = !cur.getHand().isEmpty();
        boolean cards = !e.cardsInHandAndEquip(cur).isEmpty();
        boolean other = false;
        boolean otherHand = false;
        for (Player p : st.getSeats()) {
            if (!p.isDead() && p.getSeatId() != seat) {
                other = true;
                if (!p.getHand().isEmpty()) {
                    otherHand = true;
                }
            }
        }
        if (sk.contains(714) && st.getGlobalMark("as:" + seat + ":714") == 0
                && !attempted.contains("sn_b2p2_guose")) {
            for (Card c : e.cardsInHandAndEquip(cur)) {
                if (c.getEffectiveSuit() == com.sgsreplica.core.sgs.model.Suit.DIAMOND) {
                    return new String[]{"sn_b2p2_guose", "", ""};
                }
            }
        }
        if (sk.contains(691) && cards && st.getGlobalMark("as:" + seat + ":691") == 0
                && !attempted.contains("sn_b2p2_jieyin")) {
            for (Player p : st.getSeats()) {
                if (!p.isDead() && p.getSeatId() != seat && p.getGender() == 1) {
                    return new String[]{"sn_b2p2_jieyin", String.valueOf(p.getSeatId()), ""};
                }
            }
        }
        if (sk.contains(693) && hand && st.getGlobalMark("as:" + seat + ":693") == 0
                && !attempted.contains("sn_b2p2_qingnang")) {
            for (Player p : st.getSeats()) {
                if (!p.isDead() && p.getHp() < p.getMaxHp()
                        && st.getGlobalMark("tm:b2QnTgt:" + seat + ":" + p.getSeatId()) == 0) {
                    return new String[]{"sn_b2p2_qingnang", String.valueOf(p.getSeatId()), ""};
                }
            }
        }
        if (sk.contains(2750) && other && st.getGlobalMark("tm:b2ShizhanCnt:" + seat) < 2
                && !attempted.contains("sn_b2p2_shizhan")) {
            return new String[]{"sn_b2p2_shizhan", "", ""};
        }
        if (sk.contains(1408) && hand && otherHand && st.getGlobalMark("as:" + seat + ":1408") == 0
                && !attempted.contains("sn_b2p2_xianzhen")) {
            return new String[]{"sn_b2p2_xianzhen", "", ""};
        }
        if (sk.contains(1410) && hand && otherHand && st.getGlobalMark("as:" + seat + ":1410") == 0
                && !attempted.contains("sn_b2p2_wurong")) {
            return new String[]{"sn_b2p2_wurong", "", ""};
        }
        if (sk.contains(1412) && cards && other && st.getGlobalMark("as:" + seat + ":1412") == 0
                && !attempted.contains("sn_b2p2_sanyao")) {
            return new String[]{"sn_b2p2_sanyao", "", ""};
        }
        if (sk.contains(1417) && hand && otherHand && st.getGlobalMark("tm:b2QsTried:" + seat) == 0
                && !attempted.contains("sn_b2p2_qiaoshuo")) {
            return new String[]{"sn_b2p2_qiaoshuo", "", ""};
        }
        return null;
    }

    /** 界制衡纯逻辑供双模 689 复用（与标准界制衡规则一致，不含极略扣忍）。 */
    public static void discardDrawBasic(GameEngine e, Player owner, List<Card> picked, String reason) {
        for (Card c : picked) {
            e.discardPlayerCard(owner, c, reason);
        }
        e.drawCards(owner, picked.size());
    }
}
