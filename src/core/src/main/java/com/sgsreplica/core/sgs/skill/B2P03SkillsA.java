package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P03 技能组 A（cid 915–921）：夺刀/暗箭/慎断/勇略/千驹/倾袭/宴诛/兴学/诏缚/自守/宗室/旋风/勇进/惴恐/求援。 */
public final class B2P03SkillsA {
    private B2P03SkillsA() {
    }

    private static boolean isBasic(Card c) {
        return c != null && !c.isTrick() && c.equipSlotOrNull() == null;
    }

    /** 1419 夺刀：成为杀目标后可弃 1 张牌，获得使用者装备区武器牌。 */
    public static final class DuoDaoSkill extends BaseGeneralSkill {
        public DuoDaoSkill() {
            super(1419, "夺刀", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getActor() != null && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getActor().getEquipment(EquipSlot.WEAPON).isPresent()
                    && !e(ctx).cardsInHandAndEquip(o).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player user = ctx.getActor();
            if (!B2P02Support.confirm(e, o, user, "b2p3_duodao", anchorCard(ctx, o))) {
                return;
            }
            List<Card> pool = e.cardsInHandAndEquip(o);
            List<Card> pay = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_duodao_pay", pool, 1, 1);
            if (pay.isEmpty() || !B2P02Support.discardAnyOf(e, o, pay.get(0), "duodao_cost")) {
                return;
            }
            user.getEquipment(EquipSlot.WEAPON).ifPresent(eq ->
                    B2P02Support.gainCardFrom(e, o, user, eq.getCard(), "duodao_gain_weapon"));
        }
    }

    /** 1420 暗箭：锁定，杀指定目标后若你不在其攻击范围内则无视防具伤害+1，该角色濒死时其不能用桃。 */
    public static final class AnJianSkill extends BaseGeneralSkill implements PeachGuardSkill {
        public AnJianSkill() {
            super(1420, "暗箭", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                return ctx.getCard() != null && ctx.getCard().isSha() && ctx.getActor() != null
                        && ctx.getTarget() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getTarget().getSeatId() != o.getSeatId()
                        && !DistanceRules.isInAttackRange(ctx.getState(), ctx.getTarget(), o, true);
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getVictim() != null && d.getSource() != null
                    && d.getSource().getSeatId() == o.getSeatId() && d.getSourceCard() != null
                    && ctx.getState().getGlobalMark("tm:b2AjHit:" + d.getSourceCard().getUid() + ":"
                            + d.getVictim().getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                ctx.setFlag("ignoreArmor", true);
                ctx.getState().setGlobalMark("tm:b2AjHit:" + ctx.getCard().getUid() + ":"
                        + ctx.getTarget().getSeatId(), 1);
                return;
            }
            DamageContext d = ctx.getDamage();
            d.setIgnoreArmor(true);
            d.addAmount(1);
            if (d.getVictim().getHp() - d.getAmount() <= 0) {
                ctx.getState().setGlobalMark("tm:b2AjNoTao:" + d.getVictim().getSeatId()
                        + ":" + d.getSource().getSeatId(), 1);
            }
        }

        @Override
        public boolean allowPeach(SkillContext ctx) {
            Player responder = ctx.getActor();
            Player victim = ctx.getTarget();
            if (responder == null || victim == null || victim.getHp() > 0
                    || responder.getSeatId() != victim.getSeatId()) {
                return true;
            }
            Player owner = ctx.getState().getSeatById(ctx.getOwnerSeatId());
            return owner == null || ctx.getState().getGlobalMark("tm:b2AjNoTao:"
                    + victim.getSeatId() + ":" + owner.getSeatId()) == 0;
        }
    }

    /** 1421 慎断：黑色基本/装备牌因弃置入弃牌堆后，可当无距离兵粮寸断使用。 */
    public static final class ShenDuanSkill extends BaseGeneralSkill {
        public ShenDuanSkill() {
            super(1421, "慎断", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_LOST);
        }

        private List<Card> eligible(SkillContext ctx) {
            List<Card> out = new ArrayList<>();
            for (Card c : ctx.getCards()) {
                if (c.isBlack() && (isBasic(c) || c.equipSlotOrNull() != null)
                        && ctx.getState().getDiscardPile().contains(c)
                        && out.stream().noneMatch(x -> x.getUid() == c.getUid())) {
                    out.add(c);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCards().isEmpty()
                    || ctx.getActor() == null || ctx.getActor().getSeatId() != o.getSeatId()
                    || ctx.getState().getGlobalMark("tm:b2SdBusy:" + o.getSeatId()) > 0) {
                return false;
            }
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && !p.isJudgeZoneAbolished() && !p.getJudgeArea().isEmpty()
                        || (!p.isDead() && !p.isJudgeZoneAbolished() && hasNoBingliang(p))) {
                    if (p.getSeatId() != o.getSeatId() && !eligible(ctx).isEmpty()) {
                        return true;
                    }
                }
            }
            return false;
        }

        private boolean hasNoBingliang(Player p) {
            return p.getJudgeArea().stream().noneMatch(Card::isBingliang);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Card> cand = eligible(ctx);
            List<Player> targets = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (p.getSeatId() != o.getSeatId() && !p.isDead() && !p.isJudgeZoneAbolished()
                        && hasNoBingliang(p)) {
                    targets.add(p);
                }
            }
            if (cand.isEmpty() || targets.isEmpty()) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2SdBusy:" + o.getSeatId(), 1);
            try {
                if (!B2P02Support.confirm(e, o, targets.get(0), "b2p3_shenduan", cand.get(0))) {
                    return;
                }
                List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_sd_card", cand, 1, 1);
                List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_sd_target",
                        targets, 1, 1, true);
                if (!pick.isEmpty() && !ts.isEmpty()) {
                    e.playSkillMaterialsCard(o, pick, Card.SPELL_BINGLIANG, "兵粮寸断", "normal", ts, "shenduan");
                }
            } finally {
                ctx.getState().removeGlobalMark("tm:b2SdBusy:" + o.getSeatId());
            }
        }
    }

    /** 1422 勇略：其他角色判定阶段开始可弃其判定区一牌；在攻击范围摸1，否则视为对其出杀。 */
    public static final class YongLueSkill extends BaseGeneralSkill {
        public YongLueSkill() {
            super(1422, "勇略", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.JUDGE && cur != null && !cur.isDead()
                    && cur.getSeatId() != o.getSeatId() && !cur.getJudgeArea().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P02Support.confirm(e, o, cur, "b2p3_yonglue", cur.getJudgeArea().get(0))) {
                return;
            }
            List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_yl_judge",
                    new ArrayList<>(cur.getJudgeArea()), 1, 1);
            if (pick.isEmpty() || !B2P02Support.discardFieldCard(e, cur, pick.get(0), "yonglue_discard")) {
                return;
            }
            if (!cur.isDead()) {
                if (DistanceRules.isInAttackRange(ctx.getState(), o, cur, true)) {
                    e.drawCards(o, 1);
                } else {
                    e.playSkillVirtualSha(o, cur, "normal", "yonglue");
                }
            }
        }
    }

    /** 760 千驹：锁定，已受伤时计算与其他角色距离-X（已损失体力）。 */
    public static final class QianJuSkill extends BaseGeneralSkill {
        public QianJuSkill() {
            super(760, "千驹", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() != o.getSeatId()
                    && B2P03Support.lostHp(o) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("distance", -B2P03Support.lostHp(ownerOf(ctx)));
        }
    }

    /** 1423 倾袭：杀/决斗指定目标后可令其弃手牌弃武器或伤害+1判定红色不可响应。 */
    public static final class QingXiSkill extends BaseGeneralSkill {
        public QingXiSkill() {
            super(1423, "倾袭", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getVictim() != null && d.getSourceCard() != null
                        && ctx.getState().getGlobalMark("tm:b2QxDmg:" + d.getSourceCard().getUid()
                                + ":" + d.getVictim().getSeatId()) > 0;
            }
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() != o.getSeatId() && ctx.getCard() != null
                    && (ctx.getCard().isSha() || ctx.getCard().getSpellId() == Card.SPELL_JUEDOU);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().addAmount(1);
                return;
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player t = ctx.getTarget();
            int inRange = 0;
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != o.getSeatId()
                        && DistanceRules.isInAttackRange(ctx.getState(), o, p, true)) {
                    inRange++;
                }
            }
            int maxDiscard = o.getEquipment(EquipSlot.WEAPON).isPresent() ? Math.min(4, inRange)
                    : Math.min(2, inRange);
            int n = Math.min(maxDiscard, Math.max(1, inRange));
            if (!B2P02Support.confirm(e, t, o, "b2p3_qingxi_choose", anchorCard(ctx, t))) {
                List<Card> pool = new ArrayList<>(t.getHand());
                if (pool.isEmpty() || pool.size() < n) {
                    applySecond(ctx, t);
                    return;
                }
                List<Card> drop = B2P02Support.chooseAnyCards(e, t.getSeatId(), "b2p3_qx_drop",
                        pool, n, n);
                for (Card c : drop) {
                    e.discardPlayerCard(t, c, "qingxi_drop");
                }
                o.getEquipment(EquipSlot.WEAPON).ifPresent(eq ->
                        e.discardPlayerCard(o, eq.getCard(), "qingxi_weapon"));
                return;
            }
            applySecond(ctx, t);
        }

        private void applySecond(SkillContext ctx, Player t) {
            if (t.isDead() || ctx.getCard() == null) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2QxDmg:" + ctx.getCard().getUid() + ":" + t.getSeatId(), 1);
            String label = e(ctx).runSkillJudge(t, ctx.getCard(), "qingxi",
                    (flip, p) -> flip != null && flip.isRed()).success() ? "1" : "0";
            if ("1".equals(label)) {
                YinLeiSupport.markResponseForbidden(ctx.getState(), ctx.getCard());
            }
        }
    }

    /** 1424 宴诛：限一次令其他角色选给装备修改或弃牌受伤+1；DescModify 后仅令下一次受伤+1。 */
    public static final class YanZhuSkill extends BaseGeneralSkill {
        public YanZhuSkill() {
            super(1424, "宴诛", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.TURN_START);
        }

        private boolean modified(SkillContext ctx) {
            return ctx.getState().getGlobalMark("b2p3:yzModified:" + ownerOf(ctx).getSeatId()) > 0;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return isOwnPlayPhase(ctx, o) && "sn_b2p2_yanzhu".equals(ctx.getPurpose())
                        && ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1424") == 0
                        && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                Player cur = ctx.getState().getCurrentPlayer();
                return cur != null && ctx.getState().getGlobalMark("b2p3:yzNextTurn:" + cur.getSeatId()) > 0;
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getVictim() != null
                    && ctx.getState().getGlobalMark("b2p3:yzNextTurn:" + d.getVictim().getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                Player cur = ctx.getState().getCurrentPlayer();
                ctx.getState().removeGlobalMark("b2p3:yzNextTurn:" + cur.getSeatId());
                ctx.getState().removeGlobalMark("b2p3:yzDmg:" + cur.getSeatId());
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                if (ctx.getState().getGlobalMark("b2p3:yzDmg:" + d.getVictim().getSeatId()) > 0) {
                    d.addAmount(1);
                    ctx.getState().removeGlobalMark("b2p3:yzDmg:" + d.getVictim().getSeatId());
                }
                return;
            }
            Player t = B2P03Support.targetOrChoose(ctx, B2P03Support.others(ctx.getState(), o, false),
                    "b2p3_yz_target", true);
            if (t == null || !B2P03Support.tryOncePerTurn(ctx.getState(), o, 1424)) {
                return;
            }
            if (modified(ctx)) {
                applyMark(ctx, t, false);
            } else {
                String pick = B2P02Support.opt(e, t.getSeatId(), "b2p3_yz_opt", List.of("hurt", "equip"),
                        anchorCard(ctx, t));
                if ("equip".equals(pick)) {
                    B2P03Support.moveAllEquipsToHand(e, t, o, "yanzhu_equip");
                    ctx.getState().setGlobalMark("b2p3:yzModified:" + o.getSeatId(), 1);
                } else {
                    applyMark(ctx, t, false);
                }
            }
            ctx.setFlag("handled", true);
        }

        private void applyMark(SkillContext ctx, Player t, boolean doDiscard) {
            if (doDiscard && (!t.getHand().isEmpty() || t.getEquipmentCount() > 0)) {
                List<Card> drop = B2P02Support.chooseAnyCards(e(ctx), t.getSeatId(), "b2p3_yz_drop",
                        e(ctx).cardsInHandAndEquip(t), 1, 1);
                if (!drop.isEmpty()) {
                    e(ctx).discardPlayerCard(t, drop.get(0), "yanzhu_drop");
                }
            }
            ctx.getState().setGlobalMark("b2p3:yzDmg:" + t.getSeatId(), 1);
            ctx.getState().setGlobalMark("b2p3:yzNextTurn:" + t.getSeatId(), 1);
        }
    }

    /** 1425 兴学：结束阶段令至多 X 名角色摸1，手牌大于体力的依次置1牌堆顶；修改后 X=体力上限。 */
    public static final class XingXueSkill extends BaseGeneralSkill {
        public XingXueSkill() {
            super(1425, "兴学", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && !ctx.getState().getCanUseSeats().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p3_xingxue", anchorCard(ctx, o))) {
                return;
            }
            boolean mod = ctx.getState().getGlobalMark("b2p3:yzModified:" + o.getSeatId()) > 0;
            int x = mod ? o.getMaxHp() : o.getHp();
            List<Player> cands = new ArrayList<>();
            for (Player p : ctx.getState().getCanUseSeats()) {
                if (!p.isDead()) {
                    cands.add(p);
                }
            }
            List<Integer> sids = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_xx_targets",
                    cands, 0, Math.max(0, x), false);
            for (Integer sid : sids) {
                Player p = ctx.getState().getSeatById(sid);
                if (p == null || p.isDead()) {
                    continue;
                }
                e.drawCards(p, 1);
                if (p.getHand().size() > p.getHp() && !p.getHand().isEmpty()) {
                    List<Card> back = B2P02Support.chooseAnyCards(e, p.getSeatId(), "b2p3_xx_top",
                            new ArrayList<>(p.getHand()), 1, 1);
                    if (!back.isEmpty()) {
                        e.putCardToDrawPileTop(back.get(0), p, "xingxue_top");
                    }
                }
            }
        }
    }

    /** 744 诏缚：主公技锁定，距离为 1 的角色视为在其他吴势力角色攻击范围内。 */
    public static final class ZhaoFuSkill extends BaseGeneralSkill {
        public ZhaoFuSkill() {
            super(744, "诏缚", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.LOCKED), 20,
                    TriggerTiming.ATTACK_RANGE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() != o.getSeatId()
                    && ctx.getActor().getCountry() == 3 && nearestNeighborDis(ctx) > 0;
        }

        private int nearestNeighborDis(SkillContext ctx) {
            int best = Integer.MAX_VALUE;
            Player o = ownerOf(ctx);
            for (Player p : ctx.getState().getCanUseSeats()) {
                if (!p.isDead() && p.getSeatId() != o.getSeatId()
                        && DistanceRules.getDistance(ctx.getState(), o, p) <= 1) {
                    best = Math.min(best, DistanceRules.getDistance(ctx.getState(), ctx.getActor(), p));
                }
            }
            return best == Integer.MAX_VALUE ? 0 : best;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setNumeric("attackRange", Math.max(ctx.getNumeric("attackRange", 1), nearestNeighborDis(ctx)));
        }
    }

    /** 1426 自守：摸牌阶段多摸X并防伤直到结束；结束阶段未对其他用牌可弃不同花色手牌摸等量。 */
    public static final class ZiShouSkill extends BaseGeneralSkill {
        public ZiShouSkill() {
            super(1426, "自守", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!aliveOwner(ctx) || cur == null || cur.getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.DRAW
                        && ctx.getState().getGlobalMark("tm:b2ZsDrawDone:" + o.getSeatId()) == 0;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getPhase() == Phase.END
                        && ctx.getState().getGlobalMark("tm:b2ZsTargetOther:" + o.getSeatId()) == 0
                        && o.getHand().size() >= 2;
            }
            DamageContext d = ctx.getDamage();
            return ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE && d != null && d.getSource() != null
                    && d.getSource().getSeatId() == o.getSeatId() && d.getVictim() != null
                    && d.getVictim().getSeatId() != o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2ZsPrevent:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (B2P02Support.confirm(e, o, o, "b2p3_zishou_draw", anchorCard(ctx, o))) {
                    int x = B2P03Support.lostHp(o);
                    if (x > 0) {
                        e.drawCards(o, x);
                        ctx.getState().setGlobalMark("tm:b2ZsPrevent:" + o.getSeatId(), 1);
                    }
                    ctx.getState().setGlobalMark("tm:b2ZsDrawDone:" + o.getSeatId(), 1);
                }
            } else if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                List<Card> suitRep = distinctSuits(o.getHand());
                if (!suitRep.isEmpty()
                        && B2P02Support.confirm(e, o, o, "b2p3_zishou_end", suitRep.get(0))) {
                    List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_zs_end_drop",
                            suitRep, 1, suitRep.size());
                    int n = 0;
                    for (Card c : drop) {
                        if (e.discardPlayerCard(o, c, "zishou_end")) {
                            n++;
                        }
                    }
                    if (n > 0) {
                        e.drawCards(o, n);
                    }
                }
            } else if (ctx.getDamage() != null) {
                ctx.getDamage().prevent();
            }
        }

        private List<Card> distinctSuits(List<Card> hand) {
            List<Card> rep = new ArrayList<>();
            for (Card c : hand) {
                boolean seen = rep.stream().anyMatch(x ->
                        x.getEffectiveSuit() == c.getEffectiveSuit());
                if (!seen) {
                    rep.add(c);
                }
            }
            return rep;
        }
    }

    /** 1427 宗室：锁定手牌上限+X（势力数），回合外手牌达上限时延时锦囊/无色牌对你无效。 */
    public static final class ZongShiSkill extends BaseGeneralSkill {
        public ZongShiSkill() {
            super(1427, "宗室", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.CARD_TARGET_SELECTED);
        }

        private int countryCount(SkillContext ctx) {
            java.util.Set<Integer> cs = new java.util.HashSet<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    cs.add(p.getCountry());
                }
            }
            return cs.size();
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId();
            }
            Player cur = ctx.getState().getCurrentPlayer();
            return ctx.getCard() != null && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId() && cur != null
                    && cur.getSeatId() != o.getSeatId()
                    && (ctx.getCard().isDelayedTrick() || ctx.getCard().getEffectiveSuit()
                            == com.sgsreplica.core.sgs.model.Suit.UNKNOWN)
                    && o.getHand().size() >= ctx.getEngine().getSkillEngine().queryHandLimit(o, o.getHp());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("handLimit", countryCount(ctx));
            } else {
                ctx.setFlag("targetIneffective", true);
            }
        }
    }

    /** 1428 旋风：弃牌阶段弃≥2或失去装备牌后可弃至多两人共2牌，回合内再对其中一人伤1。 */
    public static final class XuanFengSkill extends BaseGeneralSkill {
        public XuanFengSkill() {
            super(1428, "旋风", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.EQUIP_LOSE, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LOST) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getState().getPhase() == Phase.DISCARD
                        && ctx.getPurpose() != null && ctx.getPurpose().contains("discard");
            }
            if (ctx.getTiming() == TriggerTiming.EQUIP_LOSE) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && (ctx.getEquipment() != null || ctx.getCard() != null);
            }
            if (ctx.getPhase() != Phase.DISCARD || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != o.getSeatId()) {
                return false;
            }
            return ctx.getState().getGlobalMark("tm:b2XfDiscCnt:" + o.getSeatId()) >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LOST) {
                ctx.getState().addGlobalMark("tm:b2XfDiscCnt:" + o.getSeatId(), ctx.getCards().size());
                return;
            }
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            others.removeIf(p -> e.cardsInHandAndEquip(p).isEmpty());
            if (others.isEmpty()) {
                return;
            }
            if (!B2P02Support.confirm(e, o, others.get(0), "b2p3_xuanfeng", anchorCard(ctx, o))) {
                return;
            }
            List<Player> chosen = B2P03Support.targetsOrChoose(ctx, others, 1, 2, "b2p3_xf_seats", true);
            List<Player> hitPool = new ArrayList<>();
            int left = 2;
            for (Player p : chosen) {
                if (left <= 0 || p.isDead()) {
                    continue;
                }
                List<Card> pool = e.cardsInHandAndEquip(p);
                int take = Math.min(left, pool.size());
                List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_xf_cards",
                        pool, take, take);
                for (Card c : drop) {
                    B2P02Support.discardAnyOf(e, p, c, "xuanfeng");
                }
                left -= take;
                hitPool.add(p);
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (!hitPool.isEmpty() && cur != null && cur.getSeatId() == o.getSeatId()) {
                List<Integer> sids = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_xf_dmg",
                        hitPool, 1, 1, true);
                if (!sids.isEmpty()) {
                    e.dealDamage(ctx.getState().getSeatById(sids.get(0)), o, 1);
                }
            }
        }
    }

    /** 2154 勇进：限定，出牌阶段移动场上至多三张装备牌。 */
    public static final class YongJinSkill extends BaseGeneralSkill {
        public YongJinSkill() {
            super(2154, "勇进", EnumSet.of(SkillTag.ACTIVE, SkillTag.LIMITED), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, o) || !"sn_b2p2_yongjin".equals(ctx.getPurpose())
                    || (ctx.getSkillState() != null && ctx.getSkillState().isLimitedUsed())
                    || B2P03Support.limitedUsed(ctx.getState(), o.getSeatId(), 2154)) {
                return false;
            }
            return countEquipField(ctx.getState()) >= 1;
        }

        private int countEquipField(GameState st) {
            int n = 0;
            for (Player p : st.getSeats()) {
                if (!p.isDead()) {
                    n += p.getEquipmentCount();
                }
            }
            return n;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Player> withEq = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getEquipmentCount() > 0) {
                    withEq.add(p);
                }
            }
            List<Card> equips = new ArrayList<>();
            for (Player p : withEq) {
                for (var en : p.getEquipmentSlots().values()) {
                    equips.add(en.getCard());
                }
            }
            List<Card> picked = B2P03Support.activeMaterials(ctx, equips, 1, 3, "b2p3_yj_equips");
            if (picked.isEmpty()) {
                return;
            }
            B2P03Support.markLimitedUsed(ctx, o, 2154);
            for (Card c : picked) {
                Player from = null;
                for (Player p : withEq) {
                    if (B2P03Support.isEquipped(p, c)) {
                        from = p;
                        break;
                    }
                }
                if (from == null) {
                    continue;
                }
                List<Player> toCands = new ArrayList<>();
                for (Player p : ctx.getState().getSeats()) {
                    if (!p.isDead() && c.equipSlotOrNull() != null
                            && !p.isEquipSlotAbolished(c.equipSlotOrNull())
                            && p.getEquipment(c.equipSlotOrNull()).isEmpty()) {
                        toCands.add(p);
                    }
                }
                List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_yj_to", toCands, 1, 1, false);
                if (!ts.isEmpty()) {
                    e.moveEquipmentCard(from, ctx.getState().getSeatById(ts.get(0)), c, "yongjin");
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1429 惴恐：其他角色准备阶段若你已受伤可拼点，赢则其只能对自己用牌，没赢拿拼点牌并视为吃杀。 */
    public static final class ZhuiKongSkill extends BaseGeneralSkill {
        public ZhuiKongSkill() {
            super(1429, "惴恐", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!aliveOwner(ctx) || cur == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PREPARE && cur.getSeatId() != o.getSeatId()
                        && o.getHp() < o.getMaxHp() && !o.getHand().isEmpty() && !cur.getHand().isEmpty()
                        && !e(ctx).getSkillEngine().isPindianTargetProhibited(cur);
            }
            return ctx.getState().getGlobalMark("tm:b2ZkSelfOnly:" + cur.getSeatId()) == o.getSeatId()
                    && cur.getSeatId() != o.getSeatId() && ctx.getCard() != null
                    && ctx.getTargetSeatIds().size() > 0
                    && !(ctx.getTargetSeatIds().size() == 1
                            && ctx.getTargetSeatIds().get(0) == cur.getSeatId());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                Player cur = ctx.getState().getCurrentPlayer();
                if (ctx.getCard().isTrick() || ctx.getCard().isSha() || ctx.getTargetSeatIds().size() > 1) {
                    ctx.getState().setGlobalMark("tm:b2ZkIneffective:" + o.getSeatId(), 0);
                    ctx.put("b2TargetSeatOverride", List.of(cur.getSeatId()));
                }
                return;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P02Support.confirm(e, o, cur, "b2p3_zhuikong", o.getHand().get(0))) {
                return;
            }
            GameEngine.PindianOutcome po = e.runPindian(o, cur, "zhuikong");
            if (po.winnerSeatId() == o.getSeatId()) {
                ctx.getState().setGlobalMark("tm:b2ZkSelfOnly:" + cur.getSeatId(), o.getSeatId());
            } else {
                if (po.targetCard() != null && ctx.getState().getDiscardPile().remove(po.targetCard())) {
                    po.targetCard().clearConvertView();
                    o.getHand().add(po.targetCard());
                    e.getSkillEngine().notifyCardGained(o, List.of(po.targetCard()), "zhuikong_card");
                }
                if (!cur.isDead() && !o.isDead()) {
                    e.playSkillVirtualSha(cur, o, "normal", "zhuikong");
                }
            }
        }
    }

    /** 1430 求援：成为杀目标时选另一角色，不交非杀基本牌则也成为目标且不能响应此杀。 */
    public static final class QiuYuanSkill extends BaseGeneralSkill {
        public QiuYuanSkill() {
            super(1430, "求援", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_RESPONSE_READY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null || !ctx.getCard().isSha()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                return ctx.getTarget() != null
                        && ctx.getState().getGlobalMark("tm:b2QyNoResp:" + ctx.getCard().getUid()
                                + ":" + ctx.getTarget().getSeatId()) > 0;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId()
                    && ctx.getTargetSeatIds().contains(o.getSeatId())
                    && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                ctx.setFlag("forbidShan", true);
                return;
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player src = ctx.getActor();
            List<Player> cands = B2P03Support.others(ctx.getState(), o, false);
            cands.removeIf(p -> src != null && p.getSeatId() == src.getSeatId());
            if (cands.isEmpty()) {
                return;
            }
            List<Integer> picked = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_qy_target",
                    cands, 1, 1, false);
            Player t = picked.isEmpty() ? null : ctx.getState().getSeatById(picked.get(0));
            if (t == null) {
                return;
            }
            List<Card> nonShaBasic = new ArrayList<>();
            for (Card c : t.getHand()) {
                if (!c.isSha() && isBasic(c)) {
                    nonShaBasic.add(c);
                }
            }
            if (!nonShaBasic.isEmpty()) {
                List<Card> give = B2P02Support.chooseAnyCards(e, t.getSeatId(), "b2p3_qy_give",
                        nonShaBasic, 1, 1);
                if (!give.isEmpty() && B2P02Support.gainCardFrom(e, o, t, give.get(0), "qiuyuan_give")) {
                    return;
                }
            }
            List<Integer> cur = new ArrayList<>(ctx.getTargetSeatIds());
            if (!cur.contains(t.getSeatId())) {
                cur.add(t.getSeatId());
                ctx.put("b2TargetSeatOverride", cur);
            }
            ctx.getState().setGlobalMark("tm:b2QyNoResp:" + ctx.getCard().getUid() + ":" + t.getSeatId(), 1);
        }
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }
}
