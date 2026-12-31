package com.sgsreplica.core.sgs.rule;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.SkillCodes;

/**
 * 锦囊/技能判定与目标上限规则：严格对应 rule_spec R03、R04、R06、R07。
 */
public final class CardRules {
    /** R04 输入上下文：字段名与原版布尔条件一一对应。 */
    public record ShanDianCanUseContext(
            boolean superOk,
            boolean hasSdInJudge,
            boolean blackNonGeneralCard,
            boolean weiMu,
            boolean miaoWeiMu,
            boolean tianMu,
            boolean isGdt1,
            boolean yeXingYi,
            boolean qianJie,
            boolean caiShiOpen,
            boolean juZhanOpen,
            boolean selfInJuZhanTargets) {
    }

    private CardRules() {
    }

    /** R03 闪电判定：有效花色码 == 3（黑桃）且点数闭区间 [2, 9]。 */
    public static boolean shandianJudgeSuccess(int effectiveFlowerCode, int number) {
        return effectiveFlowerCode == 3 && number >= 2 && number <= 9;
    }

    public static boolean shandianJudgeSuccess(Card card) {
        return shandianJudgeSuccess(card.getEffectiveSuit().getCode(), card.getNumber());
    }

    /** R04 闪电可使用条件：严格保持 Lua and 高于 or 的括号层级。 */
    public static boolean shandianCanUse(ShanDianCanUseContext c) {
        if (!c.superOk() || c.hasSdInJudge()) {
            return false;
        }
        boolean immuneByCard = c.blackNonGeneralCard()
                && (c.weiMu() || c.miaoWeiMu() || (c.tianMu() && !c.isGdt1()) || c.yeXingYi());
        return !(immuneByCard || c.qianJie() || c.caiShiOpen() || (c.juZhanOpen() && c.selfInJuZhanTargets()));
    }

    /** R04 从座位与牌构造上下文（superOk 由父类预检外部传入）。 */
    public static ShanDianCanUseContext contextOf(Player seat, boolean superOk, boolean hasSdInJudge, Card card) {
        boolean blackNonGeneral = card != null && card.isBlack() && !card.isGeneralCard();
        return new ShanDianCanUseContext(
                superOk,
                hasSdInJudge,
                blackNonGeneral,
                seat.hasSkill(SkillCodes.WEI_MU),
                seat.hasSkill(SkillCodes.MIAO_WEI_MU),
                seat.hasSkill(SkillCodes.TIAN_MU),
                seat.isGdt1(),
                seat.hasSkill(SkillCodes.YE_XING_YI),
                seat.hasSkill(SkillCodes.QIAN_JIE),
                seat.hasState(SkillCodes.STATE_CAISHI),
                seat.hasState(SkillCodes.STATE_JUZHAN),
                seat.hasJuZhanTarget(seat.getSeatId()));
    }

    /** R06 兵粮寸断判定：花色 {1,2,3} 为 base；藕香优先 false；BOSS 三兽任一取反一次；座位不存在返回 base。 */
    public static boolean bingliangJudgeSuccess(int effectiveFlowerCode, boolean seatExists,
                                                boolean hasOuXiang, boolean hasBossRev) {
        boolean base = effectiveFlowerCode == 1 || effectiveFlowerCode == 2 || effectiveFlowerCode == 3;
        if (!seatExists) {
            return base;
        }
        if (hasOuXiang) {
            return false;
        }
        if (hasBossRev) {
            return !base;
        }
        return base;
    }

    public static boolean bingliangJudgeSuccess(Card card, Player target) {
        if (target == null) {
            return bingliangJudgeSuccess(card.getEffectiveSuit().getCode(), false, false, false);
        }
        boolean hasOuXiang = target.hasSkill(SkillCodes.OU_XIANG_XIAO_LIANG);
        boolean hasBossRev = target.hasSkill(SkillCodes.BOSS_YIN_SHOU)
                || target.hasSkill(SkillCodes.BOSS_YANG_SHOU)
                || target.hasSkill(SkillCodes.BOSS_XIONG_SHOU);
        return bingliangJudgeSuccess(card.getEffectiveSuit().getCode(), true, hasOuXiang, hasBossRev);
    }

    /** 乐不思蜀判定（LeBuSiShu.lua:13-38）：花色 {Diamond=2, Spade=3, Club=4} 为 base；藕香小乐优先 false；BOSS 三兽反转一次。 */
    public static boolean lebuJudgeSuccess(Card flippedCard, Player target) {
        if (flippedCard == null) {
            return false;
        }
        int c = flippedCard.getEffectiveSuit().getCode();
        boolean base = c == 2 || c == 3 || c == 4;
        if (target == null) {
            return base;
        }
        if (target.hasSkill(SkillCodes.OU_XIANG_XIAO_LE)) {
            return false;
        }
        boolean hasBossRev = target.hasSkill(SkillCodes.BOSS_YIN_SHOU)
                || target.hasSkill(SkillCodes.BOSS_YANG_SHOU)
                || target.hasSkill(SkillCodes.BOSS_XIONG_SHOU);
        return hasBossRev ? !base : base;
    }

    /** R07 铁索连环目标上限：座位状态禁用(0) > FU_YAN(1) > 默认 max(2)。 */
    public static int tiesuoMaxTargetCnt(boolean seatExists, boolean cardEnable,
                                         boolean fuYanTriggered, int baseMax) {
        if (seatExists) {
            if (!cardEnable) {
                return 0;
            }
            if (fuYanTriggered) {
                return 1;
            }
        }
        return baseMax;
    }

    public static int tiesuoMaxTargetCnt(Player seat, boolean cardEnable, boolean fuYanTriggered) {
        if (seat == null) {
            return tiesuoMaxTargetCnt(false, cardEnable, fuYanTriggered, 2);
        }
        return tiesuoMaxTargetCnt(true, cardEnable, fuYanTriggered, 2);
    }
}
