package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

import java.util.List;

/**
 * M3-2B/C 武将技能专用能力 TODO 接口（本轮只定义签名，不实现、不为个别武将重构核心结算）。
 *
 * <p>本轮已实现的能力不在此列：改判替换、出杀上限/目标数/响应数查询、距离与攻击范围修正、
 * 目标禁止与转化查询、主动技/主公技入口、EQUIP_LOSE 等均已通过 SkillEngine 调度。
 */
public interface SkillCapabilityTodo {

    /** TODO M3-2B（观星）：查看并任意重排牌堆顶 N 张牌（需引擎牌堆顶区间交换原语）。 */
    void reorderDrawPileTop(Player owner, List<Card> newTopOrder);

    /** TODO M3-2B（仁德/遗计/结姻）：把指定来源角色的若干手牌定向交给任意其他角色并触发分牌计数。 */
    void giveCardsToTarget(Player from, Player to, List<Card> cards);

    /** TODO M3-2B（苦肉）：非伤害直接失去体力入口（不触发伤害加伤/防伤，仅扣体力并触发 HP_LOSE/DYING）。 */
    void loseHpByCost(Player owner, int amount);

    /** TODO M3-2B/C（流离/反馈/刚烈）：跨角色任意区域选牌与伤害/牌流转的来源重定向复合选择。 */
    void redirectOrTransferTargetCards(SkillContext ctx, Player toSeat);

    /** TODO M3-2B（流离）：把本次杀/锦囊的目标座位整体改写为新目标（本轮 TARGET_MODIFY 已支持 maxTargets 数值）。 */
    void retargetSkillUse(SkillContext ctx, List<Integer> newTargetSeatIds);
}
