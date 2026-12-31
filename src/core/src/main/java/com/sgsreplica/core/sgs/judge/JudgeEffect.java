package com.sgsreplica.core.sgs.judge;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

/**
 * 判定效果挂接点：把“判定是否成功”与“成功/失败后产生什么效果”解耦，便于后续替换服务端规则。
 */
public interface JudgeEffect {
    /** 根据判定牌、翻出的判定牌与目标座位计算判定成功结果（R03/R06/乐不思蜀）。 */
    boolean isSuccess(Card judgeCard, Card flippedCard, Player target);

    /** 应用判定结果效果（判定牌已由引擎暂放入弃牌堆，实现可通过 context 调整去向）。 */
    void applyEffect(JudgeActionContext context, Player target, Card judgeCard, boolean success);

    /** 判定效果可使用的引擎最小能力接口（避免反向依赖具体引擎类；新增方法均为 default 兼容旧实现）。 */
    interface JudgeActionContext {
        void dealLightningDamage(Player target, int damage);

        void skipDrawPhase(Player target);

        /** 确保延时锦囊牌本体进入弃牌堆。 */
        default void discardJudgeCard(Card judgeCard) {
        }

        /** 闪电未命中：将闪电牌移至下一家存活座位判定区（含从弃牌堆撤回）。 */
        default void passLightningToNext(Player target, Card lightning) {
        }

        /** 乐不思蜀判定成功：跳过出牌阶段。 */
        default void skipPlayPhase(Player target) {
        }
    }
}
