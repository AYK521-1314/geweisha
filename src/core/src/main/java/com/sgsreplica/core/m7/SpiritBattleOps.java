package com.sgsreplica.core.m7;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * M7-4 将灵对局接入（按官方「生效模式」字段严格门控）。
 * 不注册任何全局自动钩子：仅在指定 PVE 等模式由外部显式调用，身份模式与 86/99 池自对局零接触。
 */
public final class SpiritBattleOps {
    private SpiritBattleOps() {}

    public static final int SHELIE_GAME_SKILL_ID = 1776;  // 神吕蒙【涉猎】客户端 GameSkillID
    public static final int SHELIE_SPELL_ID = 1776;       // spell.lua:10613 SpellId = 1776

    /** 判断技能是否在当前模式生效（依据 SpiritConfig.effectiveModesForSkill 配置）。 */
    public static boolean isSkillEffectiveInMode(int gameSkillId, String mode, SpiritConfig cfg) {
        return cfg.effectiveModesForSkill(gameSkillId).contains(mode);
    }

    /** 神吕蒙【涉猎】当前等级触发概率（万分比）：客户端 2500 + (level-1)*80（普通档 25.0%~44.2%，对应公示 25~45%）。 */
    public static int shelieChanceBps(int level, SpiritConfig cfg) {
        int lv = Math.max(1, level);
        int bps = cfg.intParam("shelieBaseBps") + (lv - 1) * cfg.intParam("shelieAddBpsPerLevel");
        return Math.max(0, Math.min(10000, bps));
    }

    /**
     * 摸牌阶段涉猎结算：仅当模式在「生效模式」集合（PVE / 文和乱武）且当前为摸牌阶段时触发。
     * 命中则从弃牌堆取两种不同花色的牌各一张交给目标角色；不使用引擎 RNG，不触碰身份模式状态。
     */
    public static int onDrawPhaseShelie(GameEngine engine, String mode, SpiritInstance spirit,
                                        SpiritConfig cfg, long rollSeed) {
        if (engine == null || spirit == null || engine.getState() == null) return 0;
        if (!isSkillEffectiveInMode(SHELIE_GAME_SKILL_ID, mode, cfg)) {
            return 0; // 身份模式、武将练习（若未列入涉猎生效模式）直接返回，零副作用
        }
        if (engine.getState().getPhase() != Phase.DRAW) return 0;
        long state1 = rollSeed + 0x9E3779B97F4A7C15L;
        long z = (state1 ^ (state1 >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        long mixed = z ^ (z >>> 31);
        int roll = (int) ((mixed >>> 11) % 10000);
        if (roll >= shelieChanceBps(spirit.level, cfg)) return 0;

        Player target = engine.getState().getSeatById(spiritSeatOf(engine));
        if (target == null || target.isDead()) return 0;
        TreeMap<Suit, Card> firstBySuit = new TreeMap<>();
        for (Card c : engine.getState().getDiscardPile()) {
            if (c.getEffectiveSuit() != Suit.UNKNOWN) {
                firstBySuit.putIfAbsent(c.getEffectiveSuit(), c);
            }
        }
        if (firstBySuit.size() < 2) return 0;
        List<Card> take = new ArrayList<>(firstBySuit.values()).subList(0, 2);
        for (Card c : take) {
            engine.getState().getDiscardPile().removeIf(d -> d.getUid() == c.getUid());
            target.getHand().add(c);
        }
        return take.size();
    }

    private static int spiritSeatOf(GameEngine engine) {
        Player cur = engine.getState().getCurrentPlayer();
        return cur != null ? cur.getSeatId() : 1;
    }

    /** 模拟练习模式专用的将灵特权有效性判断（供武将练习/PVE 门控对照测试）。 */
    public static boolean privilegeEffectiveForMode(String mode) {
        return "PVE".equals(mode) || "文和乱武".equals(mode) || "武将练习".equals(mode) || "PRACTICE".equals(mode);
    }
}
