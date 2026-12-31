package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.askAction;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.askYes;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.discardOneOwnedCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.otherAlive;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickCards;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickSeat;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.transferOneCard;

/** B1-2b 雷包 8 将 15 个 SpellId + 怀柔165/清侧169 衍生技能实现。 */
final class LeiGeneralSkills {
    private LeiGeneralSkills() {
    }

    /** 陈到：往烈(2702) 前两张对其他角色用牌无距离限制，声明时可选不能被响应但此后本阶段禁对其他角色用牌。 */
    static final class WangLieSkill extends BaseGeneralSkill {
        WangLieSkill() {
            super(2702, "往烈", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getState().getPhase() != Phase.PLAY
                    || ctx.getState().getCurrentPlayer().getSeatId() != owner.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return ("sha_distance".equals(ctx.getPurpose()) || "trick_distance".equals(ctx.getPurpose()))
                        && YinLeiSupport.getTurnMark(ctx.getState(), "wl_n:" + owner.getSeatId()) < 2;
            }
            List<Integer> targets = ctx.getTargetSeatIds();
            return ctx.getCard() != null && targets != null
                    && targets.stream().anyMatch(sid -> sid != owner.getSeatId());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                String purpose = ctx.getPurpose();
                if ("sha_distance".equals(purpose)) {
                    ctx.setFlag("shaDistanceUnlimited", true);
                } else if ("trick_distance".equals(purpose)) {
                    ctx.setFlag("unlimitedTrickDistance", true);
                }
                return;
            }
            YinLeiSupport.addTurnMark(ctx.getState(), "wl_n:" + owner.getSeatId(), 1);
            if (!askYes(ctx.getEngine(), owner, "yl_wanglie", ctx.getTarget(), false)) {
                return;
            }
            ctx.setFlag("forbidResponse", true);
            YinLeiSupport.markPhaseUseBanOthers(ctx.getState(), owner.getSeatId());
            ctx.setFlag("handled", true);
        }
    }

    /** 诸葛瞻：罪论(158) 结束阶段看牌堆顶3张按条件保留，全不满足则自己与一名其他角色各失1体力。 */
    static final class ZuiLunSkill extends BaseGeneralSkill {
        ZuiLunSkill() {
            super(158, "罪论", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                if (ctx.getDamage() != null && ctx.getDamage().getSource() != null
                        && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                        && ctx.getDamage().getAmount() > 0) {
                    YinLeiSupport.addTurnMark(ctx.getState(), "zl_dmg:" + owner.getSeatId(), 1);
                }
                return;
            }
            if (ctx.getPhase() == Phase.DISCARD && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getCards() != null && !ctx.getCards().isEmpty()) {
                YinLeiSupport.addTurnMark(ctx.getState(), "zl_disc:" + owner.getSeatId(), 1);
                return;
            }
            if (ctx.getPhase() != Phase.END) {
                return;
            }
            if (!askYes(e, owner, "yl_zuilun", owner, false)) {
                return;
            }
            int cond = 0;
            if (YinLeiSupport.getTurnMark(ctx.getState(), "zl_dmg:" + owner.getSeatId()) > 0) {
                cond++;
            }
            if (YinLeiSupport.getTurnMark(ctx.getState(), "zl_disc:" + owner.getSeatId()) == 0) {
                cond++;
            }
            int minHand = Integer.MAX_VALUE;
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead()) {
                    minHand = Math.min(minHand, p.getHand().size());
                }
            }
            if (owner.getHand().size() <= minHand) {
                cond++;
            }
            List<Card> top = e.peekDrawPileTop(3);
            if (cond == 0) {
                List<Player> pool = otherAlive(e, owner);
                Player other = pool.isEmpty() ? null
                        : pickSeat(e, owner, "ls_seat:zuilun", pool, false);
                e.loseHp(owner, 1, "zui_lun");
                if (other != null) {
                    e.loseHp(other, 1, "zui_lun");
                }
            } else if (!top.isEmpty()) {
                int keep = Math.min(cond, top.size());
                e.reorderDrawPileTop(owner, top, top.subList(0, keep), top.subList(keep, top.size()));
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 诸葛瞻：父荫(159) 锁定技，每回合首次成为杀/决斗目标且手牌不多于来源时此牌无效。 */
    static final class FuYinSkill extends BaseGeneralSkill {
        FuYinSkill() {
            super(159, "父荫", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_TARGETING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getTarget() == null || ctx.getTarget().getSeatId() != owner.getSeatId()
                    || ctx.getActor() == null || ctx.getCard() == null
                    || ctx.getState().getGlobalMark("fy:" + owner.getSeatId()) > 0) {
                return false;
            }
            Card c = ctx.getCard();
            return (c.isSha() || c.getSpellId() == Card.SPELL_JUEDOU)
                    && owner.getHand().size() <= ctx.getActor().getHand().size();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.getState().setGlobalMark("fy:" + ownerOf(ctx).getSeatId(), 1);
            ctx.setFlag("ineffective", true);
            ctx.put("ineffectiveReason", "fu_yin");
        }
    }

    /** 周妃：良姻(160) 牌移出游戏/从外回手牌时分别令手牌多者摸1、手牌少者弃1。 */
    static final class LiangYinSkill extends BaseGeneralSkill {
        LiangYinSkill() {
            super(160, "良姻", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_OUTSIDE_CHANGE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getActor() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            boolean out = ctx.getBoolean("out");
            List<Player> pool = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (p.isDead() || p.getSeatId() == owner.getSeatId()) {
                    continue;
                }
                if (out ? p.getHand().size() > owner.getHand().size()
                        : (p.getHand().size() < owner.getHand().size() && !p.getHand().isEmpty())) {
                    pool.add(p);
                }
            }
            if (pool.isEmpty() || !askYes(e, owner, "yl_liangyin_" + (out ? "out" : "in"), owner, false)) {
                return;
            }
            Player target = pickSeat(e, owner, "ls_seat:liangyin", pool, false);
            if (target == null) {
                return;
            }
            if (out) {
                e.drawCards(target, 1);
            } else if (!target.getHand().isEmpty()) {
                List<Card> hand = new ArrayList<>(target.getHand());
                hand.sort(java.util.Comparator.comparingInt(Card::getUid));
                Card toDiscard = pickCard(e, owner, "yl_liangyin_discard", hand, false);
                if (toDiscard != null) {
                    discardOneOwnedCard(e, target, toDiscard, "liang_yin");
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 周妃：箜声(161) 准备阶段置任意张手牌或装备牌于武将牌，结束阶段使用其中装备牌并收回其余。 */
    static final class KongShengSkill extends BaseGeneralSkill {
        static final int GROUP = 161;

        KongShengSkill() {
            super(161, "箜声", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PREPARE
                        && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId()
                        && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
            }
            return ctx.getPhase() == Phase.END && !owner.getOutsideCardsForSkill(GROUP).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (!askYes(e, owner, "yl_kongsheng", owner, false)) {
                return;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                List<Card> pool = new ArrayList<>(e.cardsInHandAndEquip(owner));
                pool.sort(java.util.Comparator.comparingInt(Card::getUid));
                List<Card> chosen = pickCards(e, owner, "yl_kongsheng_put", pool, 1, pool.size(), false);
                for (Card c : chosen) {
                    if (e.putCardOutside(owner, GROUP, c, "kong_sheng")) {
                        ctx.setFlag("handled", true);
                    }
                }
            } else {
                List<Card> pending = owner.getOutsideCardsForSkill(GROUP);
                for (Card c : pending) {
                    if (e.takeCardFromOutside(owner, GROUP, c, "kong_sheng_end")) {
                        if (c.equipSlotOrNull() != null && !owner.isEquipSlotAbolished(c.equipSlotOrNull())) {
                            e.equipFromHandDirect(owner, c, "kong_sheng_equip");
                        }
                        ctx.setFlag("handled", true);
                    }
                }
            }
        }
    }

    /** 陆抗：谦节(162) 锁定技，不能被横置、不能成为延时锦囊或拼点目标。 */
    static final class QianJieSkill extends BaseGeneralSkill {
        QianJieSkill() {
            super(162, "谦节", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PINDIAN_TARGET_PROHIBIT, TriggerTiming.TARGET_PROHIBIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PINDIAN_TARGET_PROHIBIT) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
            }
            return ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isDelayedTrick();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("prohibited", true);
        }
    }

    /** 陆抗：决堰(163) 出牌阶段限1废1类装备栏换4类效果之一（坐骑栏含两马槽）。 */
    static final class JueYanSkill extends BaseGeneralSkill {
        JueYanSkill() {
            super(163, "决堰", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"yl_jueyan".equals(ctx.getPurpose())
                    || ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":163") > 0) {
                return false;
            }
            return hasOpenCategory(owner);
        }

        private static boolean hasOpenCategory(Player owner) {
            return !owner.isEquipSlotAbolished(EquipSlot.WEAPON)
                    || !owner.isEquipSlotAbolished(EquipSlot.ARMOR)
                    || !owner.isEquipSlotAbolished(EquipSlot.HORSE_MINUS)
                    || !owner.isEquipSlotAbolished(EquipSlot.TREASURE);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (!YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 163)) {
                return;
            }
            String mode = askAction(e, owner, "yl_jueyan_opt", "weapon");
            if ("weapon".equals(mode) && !owner.isEquipSlotAbolished(EquipSlot.WEAPON)) {
                e.abolishEquipSlot(owner, EquipSlot.WEAPON, "jue_yan");
                YinLeiSupport.addExtraShaLimit(ctx.getState(), owner.getSeatId(), 3);
            } else if ("armor".equals(mode) && !owner.isEquipSlotAbolished(EquipSlot.ARMOR)) {
                e.abolishEquipSlot(owner, EquipSlot.ARMOR, "jue_yan");
                e.drawCards(owner, 3);
                YinLeiSupport.addExtraHandLimit(ctx.getState(), owner.getSeatId(), 3);
            } else if ("horse".equals(mode) && (!owner.isEquipSlotAbolished(EquipSlot.HORSE_MINUS)
                    || !owner.isEquipSlotAbolished(EquipSlot.HORSE_PLUS))) {
                e.abolishEquipSlot(owner, EquipSlot.HORSE_MINUS, "jue_yan");
                e.abolishEquipSlot(owner, EquipSlot.HORSE_PLUS, "jue_yan");
                YinLeiSupport.markDistanceUnlimited(ctx.getState(), owner.getSeatId());
            } else if ("treasure".equals(mode) && !owner.isEquipSlotAbolished(EquipSlot.TREASURE)) {
                e.abolishEquipSlot(owner, EquipSlot.TREASURE, "jue_yan");
                e.getSkillEngine().grantGeneralSkillTimed(owner.getSeatId(), 39,
                        SkillEngine.EXPIRY_TURN_END, owner.getSeatId());
            } else {
                return;
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 陆抗：破势(164) 觉醒技，装备栏全废或体力1时扣上限补手牌、失去决堰得怀柔165。 */
    static final class PoShiSkill extends BaseGeneralSkill {
        PoShiSkill() {
            super(164, "破势", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE
                    && !ctx.getSkillState().isAwakened()
                    && (owner.isEquipZoneFullyAbolished() || owner.getHp() == 1);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            ctx.getSkillState().setAwakened(true);
            e.modifyMaxHp(owner, -1, "po_shi");
            YinGeneralSkills.drawUpTo(e, owner, owner.getMaxHp());
            e.getSkillEngine().removeGeneralSkill(owner.getSeatId(), 163);
            e.getSkillEngine().grantGeneralSkill(owner.getSeatId(), 165);
            ctx.setFlag("handled", true);
        }
    }

    /** 怀柔(165，破势衍生)：出牌阶段重铸装备区一张装备牌（移除入弃牌堆并摸1）。 */
    static final class HuaiRouSkill extends BaseGeneralSkill {
        HuaiRouSkill() {
            super(165, "怀柔", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"yl_huairou".equals(ctx.getPurpose())) {
                return false;
            }
            for (EquipSlot slot : EquipSlot.values()) {
                if (owner.getEquipment(slot).isPresent()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            List<Card> equips = new ArrayList<>();
            for (EquipSlot slot : EquipSlot.values()) {
                owner.getEquipment(slot).ifPresent(eq -> equips.add(eq.getCard()));
            }
            equips.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card chosen = pickCard(e, owner, "yl_huairou", equips, false);
            if (chosen != null && e.recastOwnedCard(owner, chosen, "huai_rou")) {
                ctx.setFlag("handled", true);
            }
        }
    }

    /** 郝昭：镇骨(166) 结束阶段选一人，你的回合结束时与其下个回合结束时手牌摸/弃至与你相同（摸至多为5）。 */
    static final class ZhenGuSkill extends BaseGeneralSkill {
        ZhenGuSkill() {
            super(166, "镇骨", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.TURN_END);
        }

        private static String targetKey(int ownerSeat) {
            return "zg_t:" + ownerSeat;
        }

        private static String stageKey(int ownerSeat) {
            return "zg_s:" + ownerSeat;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.END
                        && ctx.getState().getGlobalMark(targetKey(owner.getSeatId())) <= 0
                        && !otherAlive(ctx.getEngine(), owner).isEmpty();
            }
            int targetSeat = ctx.getState().getGlobalMark(targetKey(owner.getSeatId()));
            if (targetSeat <= 0 || ctx.getActor() == null) {
                return false;
            }
            int actorSeat = ctx.getActor().getSeatId();
            int stage = ctx.getState().getGlobalMark(stageKey(owner.getSeatId()));
            if (stage == 0) {
                return actorSeat == owner.getSeatId();
            }
            return actorSeat == targetSeat;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                List<Player> pool = otherAlive(e, owner);
                if (pool.isEmpty() || !askYes(e, owner, "yl_zhengu", owner, false)) {
                    return;
                }
                Player target = pickSeat(e, owner, "ls_seat:zhengu", pool, false);
                if (target != null) {
                    ctx.getState().setGlobalMark(targetKey(owner.getSeatId()), target.getSeatId());
                    ctx.getState().removeGlobalMark(stageKey(owner.getSeatId()));
                    ctx.setFlag("handled", true);
                }
                return;
            }
            int targetSeat = ctx.getState().getGlobalMark(targetKey(owner.getSeatId()));
            Player target = ctx.getState().getSeatById(targetSeat);
            if (target == null || target.isDead()) {
                clearZg(ctx.getState(), owner.getSeatId(), targetSeat);
                return;
            }
            adjustHandTo(e, owner, target);
            int stage = ctx.getState().getGlobalMark(stageKey(owner.getSeatId()));
            if (stage == 0) {
                ctx.getState().setGlobalMark(stageKey(owner.getSeatId()), 1);
            } else {
                clearZg(ctx.getState(), owner.getSeatId(), targetSeat);
            }
        }

        private static void clearZg(com.sgsreplica.core.sgs.model.GameState st, int ownerSeat, int targetSeat) {
            st.removeGlobalMark(targetKey(ownerSeat));
            st.removeGlobalMark(stageKey(ownerSeat));
        }

        private static void adjustHandTo(GameEngine e, Player owner, Player target) {
            int ownerHand = owner.getHand().size();
            int targetHand = target.getHand().size();
            if (targetHand < ownerHand) {
                int desired = Math.min(ownerHand, 5);
                if (desired > targetHand) {
                    e.drawCards(target, desired - targetHand);
                }
            } else if (targetHand > ownerHand) {
                int excess = targetHand - ownerHand;
                List<Card> hand = new ArrayList<>(target.getHand());
                hand.sort(java.util.Comparator.comparingInt(Card::getUid));
                List<Card> dropped = pickCards(e, target, "discard", hand, excess, excess, false);
                for (Card c : dropped) {
                    discardOneOwnedCard(e, target, c, "zhen_gu");
                }
            }
        }
    }

    /** 毌丘俭：征荣(167) 对其他角色造成伤害后若其手牌更多，可将其一牌置武将牌为“荣”。 */
    static final class ZhengRongSkill extends BaseGeneralSkill {
        static final int GROUP = 167;

        ZhengRongSkill() {
            super(167, "征荣", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getSource() != null
                    && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() != owner.getSeatId()
                    && !ctx.getTarget().isDead()
                    && ctx.getTarget().getHand().size() > owner.getHand().size();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            Player target = ctx.getTarget();
            if (!askYes(e, owner, "yl_zhengrong", target, false)) {
                return;
            }
            List<Card> pool = new ArrayList<>(e.cardsInHandAndEquip(target));
            pool.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card chosen = pickCard(e, owner, "yl_zhengrong_pick", pool, false);
            if (chosen != null && e.putCardOutsideFrom(target, owner, GROUP, chosen, "zheng_rong")) {
                ctx.setFlag("handled", true);
            }
        }
    }

    /** 毌丘俭：鸿举(168) 觉醒技，“荣”>=3且有角色死亡时等量换手牌、扣上限并获清侧169。 */
    static final class HongJuSkill extends BaseGeneralSkill {
        HongJuSkill() {
            super(168, "鸿举", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            boolean anyoneDead = false;
            for (Player p : ctx.getState().getSeats()) {
                if (p.isDead()) {
                    anyoneDead = true;
                    break;
                }
            }
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE
                    && !ctx.getSkillState().isAwakened()
                    && owner.getOutsideCardsForSkill(ZhengRongSkill.GROUP).size() >= 3
                    && anyoneDead;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);

            ctx.getSkillState().setAwakened(true);
            List<Card> rong = owner.getOutsideCardsForSkill(ZhengRongSkill.GROUP);
            if (!owner.getHand().isEmpty() && !rong.isEmpty() && askYes(e, owner, "yl_hongju", owner, false)) {
                int n = Math.min(owner.getHand().size(), rong.size());
                List<Card> hand = new ArrayList<>(owner.getHand());
                hand.sort(java.util.Comparator.comparingInt(Card::getUid));
                List<Card> chosen = pickCards(e, owner, "yl_hongju_replace", hand, n, n, false);
                for (int i = 0; i < Math.min(chosen.size(), rong.size()); i++) {
                    e.putCardOutside(owner, ZhengRongSkill.GROUP, chosen.get(i), "hong_ju");
                    e.takeCardFromOutside(owner, ZhengRongSkill.GROUP, rong.get(rong.size() - 1 - i), "hong_ju");
                }
            }
            e.modifyMaxHp(owner, -1, "hong_ju");
            e.getSkillEngine().grantGeneralSkill(owner.getSeatId(), 169);
            ctx.setFlag("handled", true);
        }
    }

    /** 清侧(169，鸿举衍生)：有“荣”时弃一名角色的装备区/判定区牌并移去等量“荣”。 */
    static final class QingCeSkill extends BaseGeneralSkill {
        QingCeSkill() {
            super(169, "清侧", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"yl_qingce".equals(ctx.getPurpose())
                    || owner.getOutsideCardsForSkill(ZhengRongSkill.GROUP).isEmpty()) {
                return false;
            }
            for (Player p : ctx.getEngine().getState().getSeats()) {
                if (!p.isDead() && (!p.getEquipmentSlots().isEmpty() || !p.getJudgeArea().isEmpty())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            List<Card> pool = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (p.isDead()) {
                    continue;
                }
                for (EquipSlot slot : EquipSlot.values()) {
                    p.getEquipment(slot).ifPresent(eq -> pool.add(eq.getCard()));
                }
                pool.addAll(p.getJudgeArea());
            }
            if (pool.isEmpty()) {
                return;
            }
            pool.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card chosen = pickCard(e, owner, "yl_qingce_pick", pool, false);
            Card rong = owner.getOutsideCardsForSkill(ZhengRongSkill.GROUP).get(0);
            if (chosen == null) {
                return;
            }
            boolean removed = discardOneOwnedCard(e, findHolder(e, chosen), chosen, "qing_ce");
            if (!removed) {
                for (Player p : e.getState().getSeats()) {
                    if (p.getJudgeArea().remove(chosen)) {
                        chosen.clearConvertView();
                        e.getState().getDiscardPile().add(chosen);
                        removed = true;
                        break;
                    }
                }
            }
            if (removed && owner.removeOutsideCard(ZhengRongSkill.GROUP, rong)) {
                rong.clearConvertView();
                e.getState().getDiscardPile().add(rong);
                e.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, owner.getSeatId(), 0,
                        rong, 1, Map.of("action", "qing_ce_rong")));
                ctx.setFlag("handled", true);
            }
        }

        private static Player findHolder(GameEngine e, Card card) {
            for (Player p : e.getState().getSeats()) {
                for (EquipSlot slot : EquipSlot.values()) {
                    if (p.getEquipment(slot).map(eq -> eq.getCard().getUid() == card.getUid()).orElse(false)) {
                        return p;
                    }
                }
                if (p.getJudgeArea().stream().anyMatch(c -> c.getUid() == card.getUid())) {
                    return p;
                }
            }
            return null;
        }
    }

    /** 袁术：庸肆(202) 锁定技，摸牌阶段摸存活势力数张；未造成伤害摸至体力，伤>1手牌上限改为已损体力。 */
    static final class YongSiSkill extends BaseGeneralSkill {
        YongSiSkill() {
            super(202, "庸肆", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DRAW_BUFFER, TriggerTiming.DAMAGE_AFTER,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getState().getPhase() == Phase.DRAW
                        && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                        && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                        && ctx.getDamage().getAmount() > 0;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose())
                        && ctx.getState().getGlobalMark("ys_override:" + owner.getSeatId()) > 0;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            switch (ctx.getTiming()) {
                case DRAW_BUFFER -> {
                    Set<Integer> countries = new HashSet<>();
                    for (Player p : e.getState().getSeats()) {
                        if (!p.isDead() && p.getCountry() >= 1 && p.getCountry() <= 4) {
                            countries.add(p.getCountry());
                        }
                    }
                    ctx.setNumeric("count", Math.max(1, countries.size()));
                }
                case DAMAGE_AFTER -> YinLeiSupport.addTurnMark(ctx.getState(),
                        "ys_dmg:" + owner.getSeatId(), ctx.getDamage().getAmount());
                case CARD_LIMIT -> ctx.setNumeric("handLimit",
                        Math.max(0, owner.getMaxHp() - owner.getHp()));
                case PHASE_START -> {
                    if (ctx.getPhase() == Phase.DISCARD
                            && YinLeiSupport.getTurnMark(ctx.getState(), "ys_dmg:" + owner.getSeatId()) > 1) {
                        ctx.getState().setGlobalMark("ys_override:" + owner.getSeatId(), 1);
                    }
                }
                case PHASE_END -> {
                    if (ctx.getPhase() == Phase.DISCARD
                            && YinLeiSupport.getTurnMark(ctx.getState(), "ys_dmg:" + owner.getSeatId()) == 0) {
                        YinGeneralSkills.drawUpTo(e, owner, owner.getHp());
                    }
                    ctx.getState().removeGlobalMark("ys_override:" + owner.getSeatId());
                }
                default -> {
                }
            }
        }
    }

    /** 袁术：伪帝(203) 主公技，弃牌阶段弃置的牌分给其他群雄角色各1。 */
    static final class WeiDiSkill extends BaseGeneralSkill {
        WeiDiSkill() {
            super(203, "伪帝", EnumSet.of(SkillTag.TRIGGERED, SkillTag.LORD_ONLY), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getPhase() == Phase.DISCARD
                    && ctx.getState().getCurrentPlayer().getSeatId() == ownerOf(ctx).getSeatId()
                    && ctx.getCards() != null && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            List<Player> qun = new ArrayList<>();
            for (Player p : otherAlive(e, owner)) {
                if (p.getCountry() == 4) {
                    qun.add(p);
                }
            }
            if (qun.isEmpty() || !askYes(e, owner, "yl_weidi", owner, false)) {
                return;
            }
            int idx = 0;
            for (Card c : ctx.getCards()) {
                if (!e.getState().getDiscardPile().remove(c)) {
                    continue;
                }
                Player to = qun.get(idx % qun.size());
                idx++;
                c.clearConvertView();
                to.getHand().add(c);
                e.getEventBus().publish(new GameEvent(EventType.CARD_GIVE, owner.getSeatId(),
                        to.getSeatId(), c, 1, Map.of("reason", "wei_di")));
                e.getSkillEngine().notifyCardGained(to, List.of(c), "wei_di");
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 张绣：雄乱(170) 限定技，废除判定区与全部装备栏，直到回合结束对其用牌无距次且其禁手牌。 */
    static final class XiongLuanSkill extends BaseGeneralSkill {
        XiongLuanSkill() {
            super(170, "雄乱", EnumSet.of(SkillTag.LIMITED, SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isOwnPlayPhase(ctx, ownerOf(ctx)) && "yl_xiongluan".equals(ctx.getPurpose())
                    && !ctx.getSkillState().isLimitedUsed();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            List<Player> pool = otherAlive(e, owner);
            if (pool.isEmpty() || !askYes(e, owner, "yl_xiongluan", owner, false)) {
                return;
            }
            Player target = pickSeat(e, owner, "ls_seat:xiongluan", pool, false);
            if (target == null) {
                return;
            }
            e.abolishJudgeZone(owner, "xiong_luan");
            for (EquipSlot slot : EquipSlot.values()) {
                e.abolishEquipSlot(owner, slot, "xiong_luan");
            }
            YinLeiSupport.markTargetUnlimited(ctx.getState(), owner.getSeatId(), target.getSeatId());
            YinLeiSupport.markHandUseBan(ctx.getState(), target.getSeatId());
            ctx.getSkillState().setLimitedUsed(true);
            ctx.setFlag("handled", true);
        }
    }

    /** 张绣：从谏(171) 成为多目标锦囊目标后交给其中一名目标一牌并摸1（装备改摸2）。 */
    static final class CongJianSkill extends BaseGeneralSkill {
        CongJianSkill() {
            super(171, "从谏", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isTrick()
                    && ctx.getTargetSeatIds().size() > 1
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (!askYes(e, owner, "yl_congjian", ctx.getActor(), false)) {
                return;
            }
            List<Player> pool = new ArrayList<>();
            for (Integer sid : ctx.getTargetSeatIds()) {
                Player p = e.getState().getSeatById(sid);
                if (p != null && !p.isDead()) {
                    pool.add(p);
                }
            }
            if (pool.isEmpty()) {
                return;
            }
            pool.sort(java.util.Comparator.comparingInt(Player::getActionIndex));
            Player receiver = pickSeat(e, owner, "ls_seat:congjian", pool, false);
            List<Card> cards = new ArrayList<>(e.cardsInHandAndEquip(owner));
            cards.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card given = pickCard(e, owner, "yl_congjian_give", cards, false);
            if (receiver == null || given == null || !transferOneCard(e, owner, receiver, given, "cong_jian")) {
                return;
            }
            e.drawCards(owner, given.equipSlotOrNull() != null ? 2 : 1);
            ctx.setFlag("handled", true);
        }
    }
}
