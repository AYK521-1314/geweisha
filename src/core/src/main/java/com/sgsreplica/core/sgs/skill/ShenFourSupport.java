package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** B1-3b 神武 13 将共享标记键与确定性牌移动/洗牌辅助；所有持久状态写 Player.marks 或 globalMarks。 */
public final class ShenFourSupport {
    public static final String MARK_HUANG = "huang";
    public static final String MARK_TIANREN = "tianRen";
    public static final String MARK_QING = "qing";
    public static final String MARK_LIN = "lin";
    public static final String MARK_SC_CHI = "scChi";
    public static final String MARK_SC_ZHANG = "scZhang";
    public static final String MARK_SC_TU = "scTu";
    public static final String MARK_SC_LIU = "scLiu";
    public static final String MARK_SC_SI = "scSi";
    public static final String MARK_SC_MOD = "scMod";
    public static final int GROUP_MING = 3764;

    private ShenFourSupport() {
    }

    public static boolean isBasicOrNormalTrick(Card c) {
        if (c == null) {
            return false;
        }
        return c.isSha() || c.isShan() || c.isTao() || c.isJiu() || (c.isTrick() && !c.isDelayedTrick());
    }

    public static boolean inDiscardPile(GameState st, Card c) {
        if (st == null || c == null) {
            return false;
        }
        return st.getDiscardPile().stream().anyMatch(x -> x.getUid() == c.getUid());
    }

    /** 将判定牌或弃牌堆牌交给角色手牌（先出弃牌堆再入手牌，防止双区重复）。 */
    public static boolean gainCardFromDiscard(GameEngine e, Player p, Card c, String reason) {
        if (e == null || p == null || c == null || !inDiscardPile(e.getState(), c)) {
            return false;
        }
        e.getState().getDiscardPile().removeIf(x -> x.getUid() == c.getUid());
        c.clearConvertView();
        p.getHand().add(c);
        e.getSkillEngine().notifyCardGained(p, List.of(c), reason == null ? "gain_discard" : reason);
        return true;
    }

    /** 从持有者区域（优先手牌、再装备）取一张牌交给获得者。 */
    public static Card takeOneAreaCard(GameEngine e, Player from, Player to, String reason) {
        if (e == null || from == null || to == null) {
            return null;
        }
        List<Card> hand = new ArrayList<>(from.getHand());
        hand.sort(Comparator.comparingInt(Card::getUid));
        if (!hand.isEmpty()) {
            Card c = hand.get(0);
            from.getHand().remove(c);
            c.clearConvertView();
            to.getHand().add(c);
            e.getSkillEngine().notifyCardLost(from, List.of(c), reason, true);
            e.getSkillEngine().notifyCardGained(to, List.of(c), reason);
            return c;
        }
        for (EquipSlot slot : EquipSlot.values()) {
            var eq = from.getEquipment(slot);
            if (eq.isPresent()) {
                var removed = e.removeEquipment(from, slot, reason, EquipDest.DETACHED, null);
                if (removed.isPresent()) {
                    Card c = removed.get().getCard();
                    c.clearConvertView();
                    to.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(to, List.of(c), reason);
                    return c;
                }
            }
        }
        return null;
    }

    public static void randomDiscardOne(GameEngine e, Player p, String reason) {
        if (e == null || p == null || p.getHand().isEmpty()) {
            return;
        }
        int idx = Math.floorMod(e.nextRandomInt(p.getHand().size()), p.getHand().size());
        e.discardPlayerCard(p, p.getHand().get(idx), reason);
    }

    /** 用引擎种子随机源重洗牌堆并广播洗牌钩子（供肆军与测试触发洗牌语义）。 */
    public static void reshuffleDrawPile(GameEngine e) {
        if (e == null || e.getState() == null) {
            return;
        }
        int n = e.getState().getDrawPile().size();
        List<Card> all = e.getState().getDrawPile().draw(n);
        for (int i = all.size() - 1; i > 0; i--) {
            int j = Math.floorMod(e.nextRandomInt(i + 1), i + 1);
            Card tmp = all.get(i);
            all.set(i, all.get(j));
            all.set(j, tmp);
        }
        e.getState().getDrawPile().addBottomAll(all);
        e.getSkillEngine().notifyDeckShuffled();
    }

    public static List<Card> drawSpecificFromPile(GameEngine e, Player p, List<Card> chosen, String reason) {
        List<Card> out = new ArrayList<>();
        if (e == null || p == null || chosen == null) {
            return out;
        }
        for (Card c : chosen) {
            if (c != null && e.getState().getDrawPile().removeCard(c)) {
                c.clearConvertView();
                p.getHand().add(c);
                out.add(c);
            }
        }
        if (!out.isEmpty()) {
            e.getSkillEngine().notifyCardGained(p, List.copyOf(out), reason == null ? "skill_pick" : reason);
        }
        return out;
    }

    /** 点数为 1..13 时从牌堆找一张点数相同的牌入手牌；无对应点数则不抽。 */
    public static boolean gainPointCardFromPile(GameEngine e, Player p, int point, String reason) {
        if (point < 1 || point > 13) {
            return false;
        }
        for (Card c : e.getState().getDrawPile().snapshot()) {
            if (c.getNumber() == point && e.getState().getDrawPile().removeCard(c)) {
                c.clearConvertView();
                p.getHand().add(c);
                e.getSkillEngine().notifyCardGained(p, List.of(c), reason);
                return true;
            }
        }
        return false;
    }

    /** 清空 globalMarks 指定前缀键（幂等）。 */
    public static void clearGlobalPrefix(GameState st, String prefix) {
        if (st == null) {
            return;
        }
        for (String k : new ArrayList<>(st.getGlobalMarks().keySet())) {
            if (k.startsWith(prefix)) {
                st.removeGlobalMark(k);
            }
        }
    }

    /** 统计已开发的拓域副区域数量（1 丰田 / 2 清渠 / 3 峻山）。 */
    public static int unlockedSubRegionCount(GameState st, int seat) {
        int n = 0;
        for (int i = 1; i <= 3; i++) {
            if (st.getGlobalMark("tyU:" + seat + ":" + i) > 0) {
                n++;
            }
        }
        return n;
    }

    /** 是否指定副区域已开发。 */
    public static boolean isSubRegionUnlocked(GameState st, int seat, int idx) {
        return st.getGlobalMark("tyU:" + seat + ":" + idx) > 0;
    }

    /** 手牌分配至已开发副区域（循环分配，标记 tySub:<seat>:<uid>=idx，进 stateTrace）。 */
    public static void assignTuoyuCards(GameState st, Player owner) {
        if (st == null || owner == null) {
            return;
        }
        clearGlobalPrefix(st, "tySub:" + owner.getSeatId() + ":");
        List<Integer> unlocked = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            if (isSubRegionUnlocked(st, owner.getSeatId(), i)) {
                unlocked.add(i);
            }
        }
        if (unlocked.isEmpty()) {
            return;
        }
        int idx = 0;
        for (Card c : owner.getHand()) {
            int sub = unlocked.get(idx % unlocked.size());
            st.setGlobalMark("tySub:" + owner.getSeatId() + ":" + c.getUid(), sub);
            YinLeiSupport.clearResponseForbidden(st, c);
            if (sub == 3) {
                YinLeiSupport.markResponseForbidden(st, c);
            }
            idx++;
        }
    }
}
