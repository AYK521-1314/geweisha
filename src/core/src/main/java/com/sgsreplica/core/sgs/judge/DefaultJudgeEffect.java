package com.sgsreplica.core.sgs.judge;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.rule.CardRules;

/**
 * 默认判定效果：
 * <ul>
 *   <li>闪电：R03 黑桃 2–9 命中扣 3 点伤害并留弃牌堆；未命中移至下一家存活座位判定区（M3-1 补齐传递）。</li>
 *   <li>兵粮寸断：R06 判定成功跳过本回合摸牌阶段（非梅花为 base 的命名方向差异见报告）。</li>
 *   <li>乐不思蜀：官方 LeBuSiShu.lua:13-38（judgeSuccessColor={2,3,4}）——非红桃判定成功跳过出牌阶段。</li>
 * </ul>
 */
public final class DefaultJudgeEffect implements JudgeEffect {
    @Override
    public boolean isSuccess(Card judgeCard, Card flippedCard, Player target) {
        if (judgeCard.isLightning()) {
            return CardRules.shandianJudgeSuccess(flippedCard);
        }
        if (judgeCard.isBingliang()) {
            return CardRules.bingliangJudgeSuccess(flippedCard, target);
        }
        if (judgeCard.isLebu()) {
            return CardRules.lebuJudgeSuccess(flippedCard, target);
        }
        return false;
    }

    @Override
    public void applyEffect(JudgeActionContext context, Player target, Card judgeCard, boolean success) {
        if (judgeCard.isLightning()) {
            if (success) {
                context.discardJudgeCard(judgeCard);
                context.dealLightningDamage(target, 3);
            } else {
                context.passLightningToNext(target, judgeCard);
            }
            return;
        }
        context.discardJudgeCard(judgeCard);
        if (!success) {
            return;
        }
        if (judgeCard.isBingliang()) {
            context.skipDrawPhase(target);
        } else if (judgeCard.isLebu()) {
            context.skipPlayPhase(target);
        }
    }
}
