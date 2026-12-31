package com.sgsreplica.core.m3;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * B2-0 P1 通用能力：按具体手牌实例 uid 存储「伤害牌伤害 +N 直到回合结束」的叠加上限缓存。
 *
 * <p>客户端交叉依据：XianJi.lua:11-24 按 cardId 维护 damageCnt 列表并在手牌卡面显示层数，
 * app.enum.SkillId.lua:1914-1923 HurtCardSkills 仅含杀/决斗/火攻/万箭/南蛮五类。
 * 存储落在 GameState.globalMarks 的 "tm:hdb:" 前缀键（非零值进 toTraceString，回合末由引擎 tm: 前缀清理）。
 */
public final class HandCardDamageBonus {
    public static final String PREFIX = "tm:hdb:";

    private HandCardDamageBonus() {
    }

    /** 客户端 HurtCardSkills 五类伤害牌判定（杀、决斗、南蛮入侵、万箭齐发、火攻）。 */
    public static boolean isClientDamageCard(Card card) {
        if (card == null) {
            return false;
        }
        int spell = card.getSpellId();
        return spell == Card.SPELL_SHA || spell == Card.SPELL_JUEDOU || spell == Card.SPELL_NANMAN
                || spell == Card.SPELL_WANJIAN || spell == Card.SPELL_HUOGONG;
    }

    public static String key(int ownerSeat, int cardUid) {
        return PREFIX + ownerSeat + ":" + cardUid;
    }

    /** 对当前手牌中的伤害牌逐张累加 delta 层（excludeUid 用于排除正在使用的牌自身），返回受影响张数。 */
    public static int applyToHand(GameState state, int ownerSeat, List<Card> hand, int excludeUid, int delta) {
        if (state == null || hand == null || delta <= 0) {
            return 0;
        }
        int touched = 0;
        for (Card c : hand) {
            if (c != null && c.getUid() != excludeUid && isClientDamageCard(c)) {
                state.addGlobalMark(key(ownerSeat, c.getUid()), delta);
                touched++;
            }
        }
        return touched;
    }

    /** 查询指定实体牌在该座位加成缓存中的层数（非本家加伤或未标记返回 0）。 */
    public static int bonusOf(GameState state, int ownerSeat, Card card) {
        if (state == null || card == null) {
            return 0;
        }
        return state.getGlobalMark(key(ownerSeat, card.getUid()));
    }

    public static void clearOwner(GameState state, int ownerSeat) {
        if (state == null) {
            return;
        }
        String prefix = PREFIX + ownerSeat + ":";
        for (String k : List.copyOf(state.getGlobalMarks().keySet())) {
            if (k.startsWith(prefix)) {
                state.removeGlobalMark(k);
            }
        }
    }

    /** 只读汇总当前座位仍有加成的卡牌映射（测试与 UI 核对用，不影响存储）。 */
    public static Map<Integer, Integer> snapshotForOwner(GameState state, int ownerSeat) {
        Map<Integer, Integer> out = new TreeMap<>();
        if (state == null) {
            return out;
        }
        String prefix = PREFIX + ownerSeat + ":";
        for (Map.Entry<String, Integer> e : state.getGlobalMarks().entrySet()) {
            if (e.getKey().startsWith(prefix)) {
                out.put(Integer.parseInt(e.getKey().substring(prefix.length())), e.getValue());
            }
        }
        return out;
    }
}
