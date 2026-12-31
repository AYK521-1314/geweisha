package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.LinShanHeroes;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.askAction;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.askYes;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.discardOwnedCards;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.isBasicCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.otherAlive;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickCards;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickMultiSeats;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickSeat;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.transferOneCard;

/** B1-2a 山包 8 将 17 个 SpellId 技能 + 凿险衍生急袭(139)，全部走 SkillEngine 钩子。 */
final class ShanGeneralSkills {
    private ShanGeneralSkills() {
    }

    // ---------- 张郃：巧变(122) ----------

    static final class QiaoBianSkill extends BaseGeneralSkill {
        QiaoBianSkill() {
            super(122, "巧变", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()
                    || owner.getHand().isEmpty() || ctx.getSkillState() == null) {
                return false;
            }
            Phase ph = ctx.getPhase();
            if (ph != Phase.JUDGE && ph != Phase.DRAW && ph != Phase.PLAY && ph != Phase.DISCARD) {
                return false;
            }
            GameEngine e = ctx.getEngine();
            if (ph == Phase.JUDGE) {
                return !owner.getJudgeArea().isEmpty();
            }
            if (ph == Phase.DRAW) {
                for (Player p : otherAlive(e, owner)) {
                    if (!p.getHand().isEmpty()) {
                        return true;
                    }
                }
                return false;
            }
            if (ph == Phase.PLAY) {
                return !movableCards(e, owner).isEmpty();
            }
            return owner.getHand().size() > e.getHandLimit(owner);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            Phase ph = ctx.getPhase();
            if (!askYes(e, owner, "ls_yes:qiaoBian", owner, false)) {
                return;
            }
            List<Card> cost = pickCards(e, owner, "qiaoBian_cost", owner.getHand(), 1, 1, false);
            if (cost.isEmpty() || discardOwnedCards(e, owner, cost, "qiao_bian_cost") != 1) {
                return;
            }
            ctx.setFlag("skipPhase", true).put("skipCause", "QIAO_BIAN").setFlag("handled", true);
            if (ph == Phase.DRAW) {
                List<Player> cand = new ArrayList<>();
                for (Player p : otherAlive(e, owner)) {
                    if (!p.getHand().isEmpty()) {
                        cand.add(p);
                    }
                }
                List<Player> targets = pickMultiSeats(e, owner, "ls_multiSeat:qiaoBian_drawTargets",
                        cand, 1, 2, false);
                for (Player t : targets) {
                    if (t.getHand().isEmpty()) {
                        continue;
                    }
                    Card c = pickCard(e, owner, "qiaoBian_takeCard", t.getHand(), false);
                    if (c != null) {
                        transferOneCard(e, t, owner, c, "qiao_bian_draw");
                    }
                }
            } else if (ph == Phase.PLAY) {
                List<Card> movable = movableCards(e, owner);
                Card card = pickCard(e, owner, "qiaoBian_move_card", movable, false);
                if (card == null) {
                    return;
                }
                Player holder = holderOfFieldCard(e, card);
                if (holder == null) {
                    return;
                }
                List<Player> receivers = moveReceivers(e, owner, holder, card);
                Player to = pickSeat(e, owner, "ls_seat:qiaoBian_moveTarget", receivers, false);
                if (to == null) {
                    return;
                }
                if (card.equipSlotOrNull() != null || isEquippedOn(holder, card)) {
                    e.moveEquipmentCard(holder, to, card, "qiao_bian_move");
                } else {
                    e.moveJudgeCard(holder, to, card, "qiao_bian_move");
                }
            }
        }

        private static boolean isEquippedOn(Player holder, Card card) {
            for (EquipSlot s : EquipSlot.values()) {
                if (holder.getEquipment(s).map(eq -> eq.getCard().getUid() == card.getUid()).orElse(false)) {
                    return true;
                }
            }
            return false;
        }

        private static Player holderOfFieldCard(GameEngine e, Card card) {
            for (Player p : e.getState().getSeats()) {
                if (p.getJudgeArea().contains(card) || isEquippedOn(p, card)) {
                    return p;
                }
            }
            return null;
        }

        private static List<Card> movableCards(GameEngine e, Player self) {
            List<Card> out = new ArrayList<>();
            for (Player holder : e.getState().getSeats()) {
                if (holder.isDead()) {
                    continue;
                }
                for (EquipSlot s : EquipSlot.values()) {
                    holder.getEquipment(s).ifPresent(eq -> {
                        if (!moveReceivers(e, self, holder, eq.getCard()).isEmpty()) {
                            out.add(eq.getCard());
                        }
                    });
                }
                for (Card jc : holder.getJudgeArea()) {
                    if (jc.isDelayedTrick() && !moveReceivers(e, self, holder, jc).isEmpty()) {
                        out.add(jc);
                    }
                }
            }
            return out;
        }

        private static List<Player> moveReceivers(GameEngine e, Player self, Player holder, Card card) {
            List<Player> out = new ArrayList<>();
            EquipSlot slot = card.equipSlotOrNull();
            for (Player to : otherAlive(e, holder)) {
                if (to.isDead()) {
                    continue;
                }
                if (slot != null) {
                    if (to.getEquipment(slot).isEmpty()) {
                        out.add(to);
                    }
                } else if (card.isDelayedTrick()) {
                    boolean dup = to.getJudgeArea().stream().anyMatch(c -> c.getSpellId() == card.getSpellId());
                    if (!dup && !e.isTargetProhibited(self, to, card, true)) {
                        out.add(to);
                    }
                }
            }
            return out;
        }
    }

    // ---------- 邓艾：屯田(123)、凿险(124)、急袭(139) ----------

    static final class TunTianSkill extends BaseGeneralSkill {
        TunTianSkill() {
            super(123, "屯田", EnumSet.of(SkillTag.LOCKED, SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_LOST, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getTarget() != null && ctx.getTarget().getSeatId() != owner.getSeatId()
                        && !owner.getOutsideCardsForSkill(123).isEmpty();
            }
            boolean ownTurn = ctx.getState().getCurrentPlayer() != null
                    && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId();
            return !ownTurn && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getCards() != null && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                ctx.addNumeric("distance", -owner.getOutsideCardsForSkill(123).size());
                return;
            }
            GameEngine e = ctx.getEngine();
            if (!askYes(e, owner, "ls_yes:tunTian", owner, false)) {
                return;
            }
            var result = e.runSkillJudge(owner, e.newVirtualCardMeta(123, "屯田"), "tun_tian",
                    (flip, o) -> flip.getEffectiveSuit() != Suit.HEART);
            if (result.success()) {
                e.moveDiscardCardToOutside(result.effectiveFlipped(), owner, 123, "tun_tian");
            }
        }
    }

    static final class ZaoXianSkill extends BaseGeneralSkill {
        ZaoXianSkill() {
            super(124, "凿险", EnumSet.of(SkillTag.AWAKENING, SkillTag.LOCKED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId() && ctx.getSkillState() != null
                    && !ctx.getSkillState().isAwakened() && owner.getOutsideCardsForSkill(123).size() >= 3;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            ctx.getSkillState().setAwakened(true);
            ctx.getEngine().modifyMaxHp(owner, -1, "zao_xian");
            ctx.getEngine().getSkillEngine().grantGeneralSkill(owner.getSeatId(), 139);
        }
    }

    static final class JiXiSkill extends BaseGeneralSkill {
        JiXiSkill() {
            super(139, "急袭", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getNumeric("convertSpellId", 0) == Card.SPELL_SHUNSHOU
                    && !owner.getOutsideCardsForSkill(123).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            addConversionRule(ctx, new ConversionRule(139, "jiXi", owner.getSeatId(), Card.SPELL_SHUNSHOU,
                    "顺手牵羊", "normal", false, null, null, 1).withOutsideSkillId(123));
        }
    }

    // ---------- 姜维：挑衅(125)、志继(126) ----------

    static final class TiaoXinSkill extends BaseGeneralSkill {
        TiaoXinSkill() {
            super(125, "挑衅", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && isOwnPlayPhase(ctx, owner) && "tiaoXin".equals(ctx.getPurpose())
                    && ctx.getSkillState() != null && ctx.getSkillState().getCounter("turn:txUsed", 0) == 0
                    && !legalTargets(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Player> legal = legalTargets(e, owner);
            Player target = null;
            if (!ctx.getTargetSeatIds().isEmpty()) {
                for (Player p : legal) {
                    if (p.getSeatId() == ctx.getTargetSeatIds().get(0)) {
                        target = p;
                    }
                }
                if (target == null) {
                    return;
                }
            } else {
                target = pickSeat(e, owner, "ls_seat:tiaoXin_target", legal, false);
            }
            if (target == null) {
                return;
            }
            ctx.getSkillState().setCounter("turn:txUsed", 1);
            ctx.setFlag("handled", true);
            boolean used = e.useShaInSkill(target, owner, "tiao_xin_sha", true);
            if (!used && !target.isDead()) {
                List<Card> pool = e.cardsInHandAndEquip(target);
                if (!pool.isEmpty()) {
                    Card drop = pickCard(e, owner, "tiaoXin_strip", pool, false);
                    if (drop != null) {
                        LinShanSkillSupport.discardOneOwnedCard(e, target, drop, "tiao_xin");
                    }
                }
            }
        }

        private static List<Player> legalTargets(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : otherAlive(e, owner)) {
                if (com.sgsreplica.core.sgs.rule.DistanceRules.isInAttackRange(
                        e.getState(), p, owner, true)) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    static final class ZhiJiSkill extends BaseGeneralSkill {
        ZhiJiSkill() {
            super(126, "志继", EnumSet.of(SkillTag.AWAKENING, SkillTag.LOCKED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId() && ctx.getSkillState() != null
                    && !ctx.getSkillState().isAwakened() && owner.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            ctx.getSkillState().setAwakened(true);
            String opt = askAction(e, owner, "ls_zhiJi_opt", "opt1");
            if ("opt2".equals(opt) || "2".equals(opt) || "draw2".equals(opt)) {
                e.drawCards(owner, 2);
            } else {
                e.healPlayer(owner, 1);
            }
            e.modifyMaxHp(owner, -1, "zhi_ji");
            e.getSkillEngine().grantGeneralSkill(owner.getSeatId(), 35);
        }
    }

    // ---------- 刘禅：享乐(127)、放权(128)、若愚(129) ----------

    static final class XiangLeSkill extends BaseGeneralSkill {
        XiangLeSkill() {
            super(127, "享乐", EnumSet.of(SkillTag.LOCKED), 5, TriggerTiming.CARD_TARGETING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && "sha".equals(ctx.getPurpose()) && ctx.getActor() != null
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null && !ctx.getBoolean("ineffective");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player source = ctx.getActor();
            List<Card> basics = new ArrayList<>();
            for (Card c : source.getHand()) {
                if (isBasicCard(c)) {
                    basics.add(c);
                }
            }
            for (EquipSlot s : EquipSlot.values()) {
                source.getEquipment(s).ifPresent(eq -> {
                    if (isBasicCard(eq.getCard())) {
                        basics.add(eq.getCard());
                    }
                });
            }
            List<Card> chosen = pickCards(ctx.getEngine(), source, "xiangLe_cost", basics, 0, 1, true);
            if (chosen.isEmpty()) {
                ctx.setFlag("ineffective", true).put("ineffectiveReason", "xiang_le");
            } else {
                LinShanSkillSupport.discardOneOwnedCard(ctx.getEngine(), source, chosen.get(0), "xiang_le");
            }
        }
    }

    static final class FangQuanSkill extends BaseGeneralSkill {
        FangQuanSkill() {
            super(128, "放权", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()
                    || ctx.getSkillState() == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PLAY && !owner.getHand().isEmpty()
                        && ctx.getSkillState().getCounter("turn:fqSkip", 0) == 0;
            }
            return ctx.getTiming() == TriggerTiming.TURN_END && owner.getMark("fqTurn") > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (askYes(e, owner, "ls_yes:fangQuan", owner, false)) {
                    ctx.setFlag("skipPhase", true).put("skipCause", "FANG_QUAN");
                    owner.setMark("fqTurn", 1);
                    ctx.getSkillState().setCounter("turn:fqSkip", 1);
                }
                return;
            }
            owner.setMark("fqTurn", 0);
            List<Player> targets = otherAlive(e, owner);
            if (targets.isEmpty() || owner.getHand().isEmpty()
                    || !askYes(e, owner, "ls_yes:fangQuanGive", targets.get(0), false)) {
                return;
            }
            Player target = pickSeat(e, owner, "ls_seat:fangQuan_target", targets, false);
            if (target == null) {
                return;
            }
            List<Card> cost = pickCards(e, owner, "fangQuan_discard", owner.getHand(), 1, 1, false);
            if (cost.size() != 1 || discardOwnedCards(e, owner, cost, "fang_quan") != 1) {
                return;
            }
            e.scheduleExtraTurn(target.getSeatId(), e.getState().getCurrentPlayerIndex());
        }
    }

    static final class RuoYuSkill extends BaseGeneralSkill {
        RuoYuSkill() {
            super(129, "若愚", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || owner.getIdentity() != Identity.LORD || ctx.getPhase() != Phase.PREPARE
                    || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()
                    || ctx.getSkillState() == null || ctx.getSkillState().isAwakened()) {
                return false;
            }
            for (Player p : otherAlive(ctx.getEngine(), owner)) {
                if (p.getHp() < owner.getHp()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            ctx.getSkillState().setAwakened(true);
            ctx.getEngine().modifyMaxHp(owner, 1, "ruo_yu");
            ctx.getEngine().healPlayer(owner, 1);
            ctx.getEngine().getSkillEngine().grantGeneralSkill(owner.getSeatId(), 32);
        }
    }

    // ---------- 孙策：激昂(130)、魂姿(131)、制霸(132) ----------

    static final class JiAngSkill extends BaseGeneralSkill {
        JiAngSkill() {
            super(130, "激昂", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Card c = ctx.getCard();
            if (!aliveOwner(ctx) || c == null || (ctx.getActor() == null && ctx.getTarget() == null)) {
                return false;
            }
            boolean redShaOrDuel = c.isSha() && c.isRed() || c.getSpellId() == Card.SPELL_JUEDOU;
            boolean involved = (ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId())
                    || (ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId());
            return redShaOrDuel && involved;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.getEngine().drawCards(ownerOf(ctx), 1);
        }
    }

    static final class HunZiSkill extends BaseGeneralSkill {
        HunZiSkill() {
            super(131, "魂姿", EnumSet.of(SkillTag.AWAKENING, SkillTag.LOCKED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId() && ctx.getSkillState() != null
                    && !ctx.getSkillState().isAwakened() && owner.getHp() == 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            ctx.getSkillState().setAwakened(true);
            ctx.getEngine().modifyMaxHp(owner, -1, "hun_zi");
            ctx.getEngine().getSkillEngine().grantGeneralSkill(owner.getSeatId(), 55);
            ctx.getEngine().getSkillEngine().grantGeneralSkill(owner.getSeatId(), 108);
        }
    }

    static final class ZhiBaSkill extends BaseGeneralSkill {
        ZhiBaSkill() {
            super(132, "制霸", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.LORD_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player lord = ownerOf(ctx);
            Player actor = ctx.getActor();
            if (!aliveOwner(ctx) || lord.getIdentity() != Identity.LORD || actor == null || actor.isDead()
                    || actor.getSeatId() == lord.getSeatId() || actor.getCountry() != 3
                    || actor.getHand().isEmpty() || lord.getHand().isEmpty() || ctx.getSkillState() == null) {
                return false;
            }
            boolean purposeOk = "zhiBa".equals(ctx.getPurpose());
            boolean stageOk = ctx.getState().getPhase() == Phase.PLAY && ctx.getState().getCurrentPlayer() != null
                    && ctx.getState().getCurrentPlayer().getSeatId() == actor.getSeatId();
            return purposeOk && stageOk && ctx.getSkillState().getCounter("turn:zhibai", 0) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player lord = ownerOf(ctx);
            Player actor = ctx.getActor();
            GameEngine e = ctx.getEngine();
            if (e.getSkillEngine().isPindianTargetProhibited(lord)) {
                return;
            }
            ctx.getSkillState().setCounter("turn:zhibai", 1);
            ctx.setFlag("handled", true);
            if (hasAwakenedHunZi(ctx, lord) && !askYes(e, lord, "ls_yes:zhiBaAccept", actor, false)) {
                return;
            }
            GameEngine.PindianOutcome r = e.runPindian(actor, lord, "zhi_ba");
            if (r.winnerSeatId() == lord.getSeatId() && askYes(e, lord, "ls_yes:zhiBaTake", actor, false)) {
                List<Card> take = new ArrayList<>();
                for (Card c : List.of(r.initiatorCard(), r.targetCard())) {
                    if (e.getState().getDiscardPile().remove(c)) {
                        c.clearConvertView();
                        lord.getHand().add(c);
                        take.add(c);
                    }
                }
                if (!take.isEmpty()) {
                    e.getSkillEngine().notifyCardGained(lord, take, "zhi_ba");
                }
            }
        }

        private static boolean hasAwakenedHunZi(SkillContext ctx, Player lord) {
            for (SkillBinding b : ctx.getEngine().getSkillEngine().getRegistry().getBindingsSnapshot()) {
                if (b.getOwnerSeatId() == lord.getSeatId() && b.getSkill().skillId() == 131) {
                    return b.getState().isAwakened();
                }
            }
            return false;
        }
    }

    // ---------- 张昭张纮：直谏(133)、固政(134) ----------

    static final class ZhiJianSkill extends BaseGeneralSkill {
        ZhiJianSkill() {
            super(133, "直谏", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && isOwnPlayPhase(ctx, owner) && "zhiJian".equals(ctx.getPurpose())
                    && !pairs(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Card> handEquips = new ArrayList<>();
            for (Card c : owner.getHand()) {
                if (c.equipSlotOrNull() != null) {
                    handEquips.add(c);
                }
            }
            List<Integer> preUids = activeCardUids(ctx);
            Card card = pickPreCard(handEquips, preUids);
            if (card == null && !preUids.isEmpty()) {
                return;
            }
            if (card == null) {
                card = pickCard(e, owner, "zhiJian_card", handEquips, false);
            }
            if (card == null) {
                return;
            }
            EquipSlot slot = card.equipSlotOrNull();
            List<Player> receivers = new ArrayList<>();
            for (Player p : otherAlive(e, owner)) {
                if (p.getEquipment(slot).isEmpty()) {
                    receivers.add(p);
                }
            }
            if (receivers.isEmpty()) {
                return;
            }
            Player target = null;
            for (Integer sid : ctx.getTargetSeatIds()) {
                for (Player p : receivers) {
                    if (p.getSeatId() == sid) {
                        target = p;
                    }
                }
            }
            if (!ctx.getTargetSeatIds().isEmpty() && target == null) {
                return;
            }
            if (target == null) {
                target = pickSeat(e, owner, "ls_seat:zhiJian_target", receivers, false);
            }
            if (target == null || !e.equipHandCardToEmptySlot(owner, target, card, "zhi_jian")) {
                return;
            }
            ctx.setFlag("handled", true);
            e.drawCards(owner, 1);
        }

        private static Card pickPreCard(List<Card> handEquips, List<Integer> uids) {
            for (Integer uid : uids) {
                for (Card c : handEquips) {
                    if (c.getUid() == uid) {
                        return c;
                    }
                }
            }
            return null;
        }

        private static List<Card> pairs(GameEngine e, Player owner) {
            List<Card> out = new ArrayList<>();
            for (Card c : owner.getHand()) {
                EquipSlot slot = c.equipSlotOrNull();
                if (slot == null) {
                    continue;
                }
                for (Player p : otherAlive(e, owner)) {
                    if (p.getEquipment(slot).isEmpty()) {
                        out.add(c);
                        break;
                    }
                }
            }
            return out;
        }
    }

    static final class GuZhengSkill extends BaseGeneralSkill {
        GuZhengSkill() {
            super(134, "固政", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getPhase() != Phase.DISCARD || ctx.getActor() == null
                    || ctx.getActor().getSeatId() == owner.getSeatId()) {
                return false;
            }
            return !poolOf(ctx).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player discOwner = ctx.getActor();
            GameEngine e = ctx.getEngine();
            List<Card> pool = poolOf(ctx);
            Card giveBack = pickCard(e, owner, "guZheng_return", pool, false);
            if (giveBack != null && e.getState().getDiscardPile().remove(giveBack)) {
                if (!discOwner.isDead()) {
                    discOwner.getHand().add(giveBack);
                    e.getSkillEngine().notifyCardGained(discOwner, List.of(giveBack), "gu_zheng");
                } else {
                    e.getState().getDiscardPile().add(giveBack);
                }
                e.getEventBus().publish(new GameEvent(EventType.CARD_GIVE, owner.getSeatId(), discOwner.getSeatId(),
                        giveBack, 1, Map.of("reason", "gu_zheng_return")));
            }
            List<Card> rest = poolOf(ctx);
            if (rest.isEmpty()) {
                return;
            }
            List<Card> take = pickCards(e, owner, "guZheng_take", rest, 0, rest.size(), true);
            List<Card> got = new ArrayList<>();
            for (Card c : take) {
                if (e.getState().getDiscardPile().remove(c)) {
                    owner.getHand().add(c);
                    got.add(c);
                }
            }
            if (!got.isEmpty()) {
                e.getSkillEngine().notifyCardGained(owner, got, "gu_zheng");
            }
        }

        private static List<Card> poolOf(SkillContext ctx) {
            List<Card> out = new ArrayList<>();
            for (Card c : ctx.getCards()) {
                if (ctx.getState().getDiscardPile().contains(c)
                        && out.stream().noneMatch(x -> x.getUid() == c.getUid())) {
                    out.add(c);
                }
            }
            return out;
        }
    }

    // ---------- 左慈：化身(135)、新生(136) ----------

    static final class HuaShenSkill extends BaseGeneralSkill implements AttachAwareSkill {
        HuaShenSkill() {
            super(135, "化身", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TURN_START, TriggerTiming.TURN_END);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            GameEngine ge = engine.gameEngine();
            if (ge.getState() != null) {
                ensureInitialAvatar(ge, ownerSeatId);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && owner.getAvatarRevealedGeneralId() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine ge = ctx.getEngine();
            List<Integer> owned = new ArrayList<>(owner.getAvatarOwnedGeneralIds());
            if (owned.isEmpty()) {
                return;
            }
            Map<String, String> attrs = new TreeMap<>();
            attrs.put("purpose", "ls_huashen_change");
            attrs.put("phase", ctx.getTiming().name());
            attrs.put("curGen", String.valueOf(owner.getAvatarRevealedGeneralId()));
            attrs.put("curSkill", String.valueOf(owner.getAvatarRevealedSkillId()));
            StringBuilder sb = new StringBuilder();
            for (Integer id : owned) {
                sb.append(sb.length() == 0 ? "" : ",").append(id);
            }
            attrs.put("ownedGenerals", sb.toString());
            RequestDecision d = ge.askRawDecision(owner.getSeatId(), Request.of(RequestType.CONFIRM,
                    owner.getSeatId(), owner.getSeatId(), owner.getSeatId(), List.of(), 0, 1, attrs));

            int newGen = -1;
            int newSkill = -1;
            String act = d != null && d.getAction() != null ? d.getAction() : "pass";
            if (act.startsWith("hs:")) {
                String[] parts = act.split(":");
                if (parts.length == 3) {
                    try {
                        newGen = Integer.parseInt(parts[1]);
                        newSkill = Integer.parseInt(parts[2]);
                    } catch (NumberFormatException ex) {
                        return;
                    }
                }
            } else if ("next".equals(act)) {
                List<int[]> combos = combinations(owned);
                int curIdx = 0;
                for (int i = 0; i < combos.size(); i++) {
                    if (combos.get(i)[0] == owner.getAvatarRevealedGeneralId()
                            && combos.get(i)[1] == owner.getAvatarRevealedSkillId()) {
                        curIdx = i;
                        break;
                    }
                }
                int[] next = combos.get((curIdx + 1) % combos.size());
                newGen = next[0];
                newSkill = next[1];
            } else if (!"keep".equals(act) && !"pass".equals(act)) {
                return;
            }
            if (newGen < 0 || !owned.contains(newGen) || !eligibleSkillsForGeneral(newGen).contains(newSkill)) {
                return;
            }
            if (newGen == owner.getAvatarRevealedGeneralId() && newSkill == owner.getAvatarRevealedSkillId()) {
                return;
            }
            applyAvatarSwitch(ge, owner, newGen, newSkill);
        }

        static void ensureInitialAvatar(GameEngine ge, int ownerSeatId) {
            Player owner = ge.getState().getSeatById(ownerSeatId);
            if (owner == null || owner.getMark("hsInit") > 0 || !owner.getAvatarOwnedGeneralIds().isEmpty()) {
                return;
            }
            List<Integer> pool = new ArrayList<>();
            for (Hero h : LinShanHeroes.avatarCandidatePool()) {
                pool.add(h.getGeneralId());
            }
            Collections.sort(pool);
            for (int k = 0; k < 2 && !pool.isEmpty(); k++) {
                int idx = ge.nextRandomInt(pool.size());
                int drawn = pool.remove(idx);
                if (!owner.getAvatarOwnedGeneralIds().contains(drawn)) {
                    owner.getAvatarOwnedGeneralIds().add(drawn);
                }
            }
            Collections.sort(owner.getAvatarOwnedGeneralIds());
            owner.getAvatarRemainingPool().addAll(pool);
            owner.setMark("hsInit", 1);
            int firstGen = owner.getAvatarOwnedGeneralIds().get(0);
            List<Integer> sks = eligibleSkillsForGeneral(firstGen);
            if (!sks.isEmpty()) {
                applyAvatarSwitch(ge, owner, firstGen, sks.get(0));
            }
        }

        private static void applyAvatarSwitch(GameEngine ge, Player owner, int newGen, int newSkill) {
            int oldGen = owner.getAvatarRevealedGeneralId();
            int oldSkill = owner.getAvatarRevealedSkillId();
            if (oldSkill > 0) {
                ge.getSkillEngine().removeGeneralSkill(owner.getSeatId(), oldSkill);
            }
            if (oldGen > 0 && oldGen != newGen) {
                ge.discardOutsideGroup(owner, 123, "huashen_leave_tian");
                ge.discardOutsideGroup(owner, 466, "huashen_leave_chuang");
            }
            Hero h = LinShanHeroes.findPoolHeroById(newGen);
            if (h == null) {
                return;
            }
            owner.setGenderCountryOverride(h.getGender(), h.getCountry());
            owner.setAvatarRevealedGeneralId(newGen);
            owner.setAvatarRevealedSkillId(newSkill);
            ge.getSkillEngine().grantGeneralSkill(owner.getSeatId(), newSkill);
            Card meta = ge.newVirtualCardMeta(newSkill, "化身");
            ge.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(), owner.getSeatId(),
                    meta, newGen, Map.of("purpose", "huashen", "generalId", String.valueOf(newGen),
                            "skillId", String.valueOf(newSkill))));
        }

        private static List<int[]> combinations(List<Integer> owned) {
            List<Integer> sorted = new ArrayList<>(owned);
            Collections.sort(sorted);
            List<int[]> out = new ArrayList<>();
            for (Integer gen : sorted) {
                for (Integer sid : eligibleSkillsForGeneral(gen)) {
                    out.add(new int[]{gen, sid});
                }
            }
            return out;
        }

        static List<Integer> eligibleSkillsForGeneral(int generalId) {
            Hero h = LinShanHeroes.findPoolHeroById(generalId);
            List<Integer> out = new ArrayList<>();
            if (h == null) {
                return out;
            }
            for (Integer sid : h.getSkillIds()) {
                Skill sk = GeneralSkillFactory.create(sid);
                if (sk != null && !sk.tags().contains(SkillTag.LIMITED) && !sk.tags().contains(SkillTag.AWAKENING)
                        && !sk.tags().contains(SkillTag.LORD_ONLY)) {
                    out.add(sid);
                }
            }
            Collections.sort(out);
            return out;
        }
    }

    static final class XinShengSkill extends BaseGeneralSkill {
        XinShengSkill() {
            super(136, "新生", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == owner.getSeatId() && ctx.getDamage() != null
                    && !owner.getAvatarRemainingPool().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine ge = ctx.getEngine();
            int times = Math.max(1, ctx.getDamage().getAmount());
            for (int i = 0; i < times && !owner.getAvatarRemainingPool().isEmpty(); i++) {
                int idx = ge.nextRandomInt(owner.getAvatarRemainingPool().size());
                int drawn = owner.getAvatarRemainingPool().remove(idx);
                if (!owner.getAvatarOwnedGeneralIds().contains(drawn)) {
                    owner.getAvatarOwnedGeneralIds().add(drawn);
                }
                Card meta = ge.newVirtualCardMeta(135, "化身牌");
                ge.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(), owner.getSeatId(),
                        meta, drawn, Map.of("purpose", "xin_sheng", "generalId", String.valueOf(drawn))));
            }
        }
    }

    // ---------- 蔡文姬：悲歌(137)、断肠(138) ----------

    static final class BeiGeSkill extends BaseGeneralSkill {
        BeiGeSkill() {
            super(137, "悲歌", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player victim = ctx.getTarget();
            Card srcCard = ctx.getDamage() != null ? ctx.getDamage().getSourceCard() : null;
            return aliveOwner(ctx) && victim != null && !victim.isDead() && victim.getHp() > 0
                    && srcCard != null && srcCard.isSha()
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player victim = ctx.getTarget();
            Player source = ctx.getDamage().getSource();
            GameEngine e = ctx.getEngine();
            if (!askYes(e, owner, "ls_yes:beiGe", victim, false)) {
                return;
            }
            List<Card> cost = pickCards(e, owner, "beiGe_cost", e.cardsInHandAndEquip(owner), 1, 1, false);
            if (cost.size() != 1 || discardOwnedCards(e, owner, cost, "bei_ge_cost") != 1) {
                return;
            }
            Suit[] resultSuit = new Suit[1];
            e.runSkillJudge(victim, e.newVirtualCardMeta(137, "悲歌"), "bei_ge", (flip, o) -> {
                resultSuit[0] = flip.getEffectiveSuit();
                return true;
            });
            Suit s = resultSuit[0];
            if (s == Suit.HEART) {
                e.healPlayer(victim, 1);
            } else if (s == Suit.DIAMOND) {
                e.drawCards(victim, 2);
            } else if (s == Suit.CLUB && source != null && !source.isDead()) {
                List<Card> pool = e.cardsInHandAndEquip(source);
                int want = Math.min(2, pool.size());
                List<Card> drop = pickCards(e, source, "beiGe_club", pool, want, want, false);
                discardOwnedCards(e, source, drop, "bei_ge_club");
            } else if (s == Suit.SPADE && source != null && !source.isDead()) {
                e.flipPlayer(source, "bei_ge");
            }
        }
    }

    static final class DuanChangSkill extends BaseGeneralSkill {
        DuanChangSkill() {
            super(138, "断肠", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && !ctx.getBoolean("gameWouldEnd");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            int killerSeat = ctx.getNumeric("killerSeatId", -1);
            Player killer = e.getState().getSeatById(killerSeat);
            if (killer == null || killer.isDead() || killer.getSeatId() == owner.getSeatId()) {
                return;
            }
            for (Integer sid : new ArrayList<>(killer.getActiveGeneralSkillIds())) {
                e.getSkillEngine().removeGeneralSkill(killer.getSeatId(), sid);
            }
            e.discardOutsideGroup(killer, 123, "duan_chang_tian");
            e.discardOutsideGroup(killer, 466, "duan_chang_chuang");
            killer.setMark("lostAllSkills", killer.getMark("lostAllSkills") + 1);
            killer.clearGenderCountryOverride();
            killer.setAvatarRevealedGeneralId(0);
            killer.setAvatarRevealedSkillId(0);
            e.getSkillEngine().syncSkillTagsToTrace();
            e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(), killer.getSeatId(),
                    e.newVirtualCardMeta(138, "断肠"), 0, Map.of("purpose", "duan_chang")));
        }
    }

}
