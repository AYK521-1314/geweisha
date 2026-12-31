package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** B2-P06 后段（cid 1697–1727，17 技能）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P06SkillsC {
    private B2P06SkillsC() {
    }

    /** 2791 制图：锁定技，记录使用牌或成为目标牌的点数，新点数摸1，已记录点数使用不限距离。 */
    public static final class ZhiTu1Skill extends BaseGeneralSkill {
        public ZhiTu1Skill() {
            super(2791, "制图", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_TARGET_SELECTED,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.GAME_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_distance".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P06Support.mark(ctx.getState(), B2P06Support.key(2791) + "mask:" + o.getSeatId()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null;
            }
            return ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(2791) + "mask:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                B2P06Support.removeMark(st, k);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("shaDistanceUnlimited", true);
                return;
            }
            int bit = 1 << Math.max(1, Math.min(13, ctx.getCard().getNumber()));
            int mask = B2P06Support.mark(st, k);
            if ((mask & bit) == 0) {
                B2P06Support.addMark(st, k, bit);
                B2P06Support.e(ctx).drawCards(o, 1);
            }
        }
    }

    /** 2792 修爵：出牌阶段限一次与一名角色拼点，赢者使用双方拼点牌，平各摸1。 */
    public static final class XiuJueSkill extends BaseGeneralSkill {
        public XiuJueSkill() {
            super(2792, "修爵", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_xiujue6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2792)
                    && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P06Support.others(ctx.getState(), o, true)) {
                if (!e.getSkillEngine().isPindianTargetProhibited(p)) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P06Support.targetOrChoose(ctx, cands, "b2p6_xiujue_target", true);
            if (t == null) {
                return;
            }
            GameEngine.PindianOutcome r = e.runPindian(o, t, "xiujue6");
            if (r == null) {
                return;
            }
            if (r.winnerSeatId() < 0) {
                e.drawCards(o, 1);
                e.drawCards(t, 1);
            } else {
                Player winner = ctx.getState().getSeatById(r.winnerSeatId());
                Player loser = winner == null || winner.getSeatId() == o.getSeatId() ? t : o;
                if (winner != null && !winner.isDead() && !loser.isDead()) {
                    B2P06Support.virtualSha(e, winner, loser, "xiujue6_win");
                }
            }
        }
    }

    /** 2793 制图：使用基本牌和单目标普通锦囊牌可额外指定一名距离相等的角色为目标。 */
    public static final class ZhiTu2Skill extends BaseGeneralSkill {
        public ZhiTu2Skill() {
            super(2793, "制图", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TARGET_MODIFY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null
                    && (B2P06Support.isBasic(ctx.getCard()) || B2P06Support.isNormalTrick(ctx.getCard()))
                    && "target_count".equals(ctx.getPurpose());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("maxTargets", 1);
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(2793) + "extra", 1);
        }
    }

    /** 2794 复爵：出牌阶段限一次将手牌调整至五张并移动场上一张牌，获得且失去过牌则距离-1。 */
    public static final class FuJueSkill extends BaseGeneralSkill {
        public FuJueSkill() {
            super(2794, "复爵", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DISTANCE_CALC, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P06Support.mark(ctx.getState(),
                        B2P06Support.key(2794) + "dist:" + o.getSeatId()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return true;
            }
            return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_fujue6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2794);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String dk = B2P06Support.key(2794) + "dist:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                ctx.addNumeric("distance", -1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                B2P06Support.removeMark(st, dk);
                return;
            }
            ctx.setFlag("handled", true);
            int diff = 5 - o.getHand().size();
            if (diff > 0) {
                e.drawCards(o, diff);
            } else if (diff < 0) {
                for (int i = 0; i < -diff && !o.getHand().isEmpty(); i++) {
                    B2P06Support.discard(e, o, o.getHand().get(0), "fujue6_adjust");
                }
            }
            if (diff != 0) {
                B2P06Support.addMark(st, dk, 1);
                B2P06Support.addMark(st, B2P06Support.key(2794) + "moved", 1);
            }
        }
    }

    /** 2862 怀刃：可将装备区牌当作基本牌使用（无次数限制），含对应信息摸2、最后一张伤害+1。 */
    public static final class HuaiRenSkill extends BaseGeneralSkill {
        public HuaiRenSkill() {
            super(2862, "怀刃", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_limit".equals(ctx.getPurpose())
                        && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P06Support.mark(ctx.getState(),
                        B2P06Support.key(2862) + "armed:" + o.getSeatId()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                        && B2P06Support.mark(ctx.getState(),
                        B2P06Support.key(2862) + "bonus:" + o.getSeatId()) > 0;
            }
            return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_huaren6".equals(ctx.getPurpose())
                    && !o.getEquipmentSlots().isEmpty()
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedSha", true);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                B2P06Support.removeMark(st, B2P06Support.key(2862) + "bonus:" + o.getSeatId());
                return;
            }
            ctx.setFlag("handled", true);
            Card equip = null;
            for (EquipSlot slot : o.getEquipmentSlots().keySet()) {
                if (o.getEquipmentSlots().get(slot) != null) {
                    equip = o.getEquipmentSlots().get(slot).getCard();
                    break;
                }
            }
            if (equip == null) {
                return;
            }
            boolean last = o.getEquipmentCount() == 1;
            B2P06Support.discardAny(e, o, equip, "huaren6_cost");
            e.drawCards(o, 2);
            B2P06Support.addMark(st, B2P06Support.key(2862) + "armed:" + o.getSeatId(), 1);
            if (last) {
                B2P06Support.addMark(st, B2P06Support.key(2862) + "bonus:" + o.getSeatId(), 1);
            }
            Player t = B2P06Support.targetOrChoose(ctx, B2P06Support.others(st, o, false),
                    "b2p6_huaren_target", true);
            if (t != null) {
                B2P06Support.virtualSha(e, o, t, "huaren6");
            }
        }
    }

    /** 2863 斥贼：受到伤害时可用牌堆顶牌与来源拼点，赢则防止并重复，未赢弃 X 张牌。 */
    public static final class ChiZeiSkill extends BaseGeneralSkill {
        public ChiZeiSkill() {
            super(2863, "斥贼", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            DamageContext d = ctx.getDamage();
            return B2P06Support.aliveOwner(ctx) && d != null
                    && d.getVictim() != null && d.getVictim().getSeatId() == ownerOf(ctx).getSeatId()
                    && d.getSource() != null && d.getSource().getSeatId() != ownerOf(ctx).getSeatId()
                    && !ownerOf(ctx).getHand().isEmpty()
                    && !d.getSource().getHand().isEmpty()
                    && !B2P06Support.e(ctx).getSkillEngine()
                    .isPindianTargetProhibited(d.getSource());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            Player src = ctx.getDamage().getSource();
            if (src == null || src.isDead() || o.isDead()
                    || src.getHand().isEmpty() || o.getHand().isEmpty()
                    || e.getSkillEngine().isPindianTargetProhibited(src)
                    || !B2P06Support.confirm(e, o, o, "b2p6_chizei",
                    ctx.getDamage().getSourceCard())) {
                return;
            }
            GameEngine.PindianOutcome r = e.runPindian(o, src, "chizei6");
            String wk = B2P06Support.key(2863) + "wins:" + o.getSeatId();
            if (r != null && r.winnerSeatId() == o.getSeatId()) {
                B2P06Support.addMark(ctx.getState(), wk, 1);
                ctx.setFlag("prohibited", true);
            } else {
                int n = B2P06Support.mark(ctx.getState(), wk);
                for (int i = 0; i < n && !o.getHand().isEmpty(); i++) {
                    B2P06Support.discard(e, o, o.getHand().get(0), "chizei6_drop");
                }
                B2P06Support.removeMark(ctx.getState(), wk);
            }
        }
    }

    /** 2864 忠锷：调手牌至体力上限，与目标各选一项摸牌或互相视为使用杀，不同则每项多执行一次。 */
    public static final class ZhongESkill extends BaseGeneralSkill {
        public ZhongESkill() {
            super(2864, "忠锷", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_zhonge6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2864)
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            int diff = o.getMaxHp() - o.getHand().size();
            if (diff > 0) {
                e.drawCards(o, diff);
            } else if (diff < 0) {
                for (int i = 0; i < -diff && !o.getHand().isEmpty(); i++) {
                    B2P06Support.discard(e, o, o.getHand().get(0), "zhonge6_adjust");
                }
            }
            Player t = B2P06Support.targetOrChoose(ctx, B2P06Support.others(ctx.getState(), o, false),
                    "b2p6_zhonge_target", false);
            if (t == null) {
                return;
            }
            String mine = B2P06Support.opt(e, o.getSeatId(), "zhonge6_opt",
                    List.of("draw", "sha"), B2P06Support.anchor(ctx, o));
            String theirs = B2P06Support.opt(e, t.getSeatId(), "zhonge6_opt",
                    List.of("draw", "sha"), B2P06Support.anchor(ctx, t));
            int times = mine.equals(theirs) ? 1 : 2;
            for (int i = 0; i < times; i++) {
                if ("sha".equals(mine)) {
                    B2P06Support.virtualSha(e, o, t, "zhonge6");
                } else {
                    e.drawCards(o, 1);
                }
                if ("sha".equals(theirs)) {
                    B2P06Support.virtualSha(e, t, o, "zhonge6_back");
                } else {
                    e.drawCards(t, 1);
                }
            }
        }
    }

    /** 2865 绝忾：限定技，重置“忠锷”并令本阶段获得过牌的角色无法使用手牌。 */
    public static final class JueKaiSkill extends BaseGeneralSkill {
        private static final Set<SkillEngine> GUARD = java.util.Collections.synchronizedSet(
                java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

        public JueKaiSkill() {
            super(2865, "绝忾", EnumSet.of(SkillTag.LIMITED, SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_juekai6".equals(ctx.getPurpose())
                    && !B2P06Support.limitedUsed(ctx.getState(), o.getSeatId(), 2865);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            B2P06Support.markLimitedUsed(ctx, o, 2865);
            B2P06Support.removeMark(ctx.getState(),
                    "as:" + o.getSeatId() + ":" + 2864);
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(2865) + "lock:" + o.getSeatId(), 1);
            SkillEngine se = e.getSkillEngine();
            synchronized (GUARD) {
                if (GUARD.contains(se)) {
                    return;
                }
                GUARD.add(se);
            }
            se.addDeclaredPlayGuard((eng, actor, card, mats, stage) -> {
                if (actor == null || eng.getState() == null || !"play".equals(stage)) {
                    return true;
                }
                return eng.getState().getGlobalMark(
                        B2P06Support.key(2865) + "lock:" + actor.getSeatId()) == 0;
            });
        }
    }

    /** 2871 趫掠：使用牌指定其他角色为目标后，若其本局首次成为该牌名目标，获得其一张牌。 */
    public static final class QiaoLueSkill extends BaseGeneralSkill {
        public QiaoLueSkill() {
            super(2871, "趫掠", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() != o.getSeatId()
                    && ctx.getCard() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            if (t == null || t.isDead()) {
                return;
            }
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(2871) + "first:" + t.getSeatId() + ":"
                    + ctx.getCard().getName();
            if (B2P06Support.mark(st, k) > 0) {
                return;
            }
            B2P06Support.addMark(st, k, 1);
            Card c = !t.getHand().isEmpty() ? t.getHand().get(0) : null;
            if (c == null) {
                for (EquipSlot slot : t.getEquipmentSlots().keySet()) {
                    if (t.getEquipmentSlots().get(slot) != null) {
                        c = t.getEquipmentSlots().get(slot).getCard();
                        break;
                    }
                }
            }
            if (c != null && B2P06Support.confirm(e, o, t, "b2p6_qiaolue", c)) {
                B2P06Support.gainFrom(e, o, t, c, "qiaolue6");
                B2P06Support.addMark(st, B2P06Support.key(2871) + "gain", 1);
            }
        }
    }

    /** 2872 悍捷：其他角色回合开始若其体力不小于你，可将一张黑色手牌当伤害牌对其使用。 */
    public static final class HanJieSkill extends BaseGeneralSkill {
        public HanJieSkill() {
            super(2872, "悍捷", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P06Support.aliveOwner(ctx) && cur != null
                    && cur.getSeatId() != o.getSeatId() && cur.getHp() >= o.getHp()
                    && o.getHand().stream().anyMatch(Card::isBlack);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            GameEngine e = B2P06Support.e(ctx);
            Card black = null;
            for (Card c : o.getHand()) {
                if (c.isBlack()) {
                    black = c;
                    break;
                }
            }
            if (black == null || cur == null) {
                return;
            }
            if (B2P06Support.confirm(e, o, cur, "b2p6_hanjie", black)) {
                B2P06Support.discard(e, o, black, "hanjie6_cost");
                B2P06Support.virtualSha(e, o, cur, "hanjie6");
            }
        }
    }

    /** 3708 义拒：锁定技，其他角色使用牌指定你为唯一目标后，你弃置一张牌。 */
    public static final class YiJuSkill extends BaseGeneralSkill {
        public YiJuSkill() {
            super(3708, "义拒", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId()
                    && ctx.getTargetSeatIds().size() == 1
                    && !B2P06Support.handAndEquip(B2P06Support.e(ctx), o).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            List<Card> field = B2P06Support.handAndEquip(B2P06Support.e(ctx), o);
            B2P06Support.discardAny(B2P06Support.e(ctx), o, field.get(0), "yiju6");
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(3708) + "drop", 1);
        }
    }

    /** 3709 戍国：回合结束时统计本回合弃置的牌，未用完则按差额摸牌至多 5。 */
    public static final class ShuGuoSkill extends BaseGeneralSkill {
        public ShuGuoSkill() {
            super(3709, "戍国", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_CARD_TO_DISCARD_BATCH, TriggerTiming.TURN_END, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.TURN_START
                    || ctx.getTiming() == TriggerTiming.B2_CARD_TO_DISCARD_BATCH
                    || (ctx.getTiming() == TriggerTiming.TURN_END
                    && B2P06Support.ownTurn(ctx, o, Phase.PLAY));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(3709) + "discarded:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P06Support.removeMark(st, k);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.B2_CARD_TO_DISCARD_BATCH) {
                B2P06Support.addMark(st, k, ctx.getCards().size());
                return;
            }
            int unused = B2P06Support.mark(st, k);
            if (unused > 0 && B2P06Support.confirm(e, o, o, "b2p6_shuguo", B2P06Support.anchor(ctx, o))) {
                int draw = Math.min(5, unused);
                e.drawCards(o, draw);
                B2P06Support.addMark(st, B2P06Support.key(3709) + "draw", draw);
            }
            B2P06Support.removeMark(st, k);
        }
    }

    /** 3508 辨材：每个角色回合开始时判定，红从牌堆获装备，黑从弃牌堆获装备。 */
    public static final class BianCaiSkill extends BaseGeneralSkill {
        public BianCaiSkill() {
            super(3508, "辨材", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P06Support.aliveOwner(ctx) && ctx.getState().getCurrentPlayer() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            if (!B2P06Support.confirm(e, o, o, "b2p6_biancai", B2P06Support.anchor(ctx, o))) {
                return;
            }
            List<Card> judged = e.revealFromDrawPile(1);
            boolean red = !judged.isEmpty() && B2P06Support.isRedSuit(judged.get(0).getEffectiveSuit());
            for (Card c : judged) {
                o.getHand().add(c);
            }
            List<Card> source = red ? ctx.getState().getDrawPile().snapshot()
                    : new ArrayList<>(ctx.getState().getDiscardPile());
            for (Card c : new ArrayList<>(source)) {
                if (c.equipSlotOrNull() != null) {
                    if (red) {
                        ctx.getState().getDrawPile().removeCard(c);
                    } else {
                        ctx.getState().getDiscardPile().remove(c);
                    }
                    o.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(o, List.of(c), "biancai6");
                    B2P06Support.addMark(ctx.getState(), B2P06Support.key(3508) + "equip", 1);
                    break;
                }
            }
        }
    }

    /** 3509 淬刃：弃置一张装备牌，按类别获得无距离/无法响应/多目标至回合结束。 */
    public static final class CuiRenSkill extends BaseGeneralSkill {
        public CuiRenSkill() {
            super(3509, "淬刃", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_distance".equals(ctx.getPurpose())
                        && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P06Support.mark(ctx.getState(),
                        B2P06Support.key(3509) + "weapon:" + o.getSeatId()) > 0;
            }
            Card eq = firstEquip(o);
            return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_cuiren6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 3509) && eq != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                B2P06Support.removeMark(st, B2P06Support.key(3509) + "weapon:" + o.getSeatId());
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("shaDistanceUnlimited", true);
                return;
            }
            ctx.setFlag("handled", true);
            Card eq = firstEquip(o);
            if (eq == null) {
                return;
            }
            EquipSlot slot = eq.equipSlotOrNull();
            B2P06Support.discardAny(e, o, eq, "cuiren6_cost");
            B2P06Support.addMark(st, B2P06Support.key(3509) + "used", 1);
            if (slot == EquipSlot.WEAPON) {
                B2P06Support.addMark(st, B2P06Support.key(3509) + "weapon:" + o.getSeatId(), 1);
            } else if (slot == EquipSlot.ARMOR) {
                B2P06Support.addMark(st, B2P06Support.key(3509) + "armor:" + o.getSeatId(), 1);
            } else {
                B2P06Support.addMark(st, B2P06Support.key(3509) + "horse:" + o.getSeatId(), 1);
            }
        }

        private static Card firstEquip(Player p) {
            for (EquipSlot slot : p.getEquipmentSlots().keySet()) {
                if (p.getEquipmentSlots().get(slot) != null) {
                    return p.getEquipmentSlots().get(slot).getCard();
                }
            }
            return null;
        }
    }

    /** 3510 神锋：使用【杀】指定目标后可弃一张装备牌，使伤害+1/视为失去体力/目标弃两张。 */
    public static final class ShenFengSkill extends BaseGeneralSkill {
        public ShenFengSkill() {
            super(3510, "神锋", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSourceCard() != null
                        && B2P06Support.mark(ctx.getState(),
                        B2P06Support.key(3510) + "bonus:" + d.getSourceCard().getUid()) > 0;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getTarget() != null && !o.getEquipmentSlots().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                return;
            }
            Card eq = null;
            for (EquipSlot slot : o.getEquipmentSlots().keySet()) {
                if (o.getEquipmentSlots().get(slot) != null) {
                    eq = o.getEquipmentSlots().get(slot).getCard();
                    break;
                }
            }
            if (eq == null || !B2P06Support.confirm(e, o, o, "b2p6_shenfeng", eq)) {
                return;
            }
            B2P06Support.discardAny(e, o, eq, "shenfeng6_cost");
            String pick = B2P06Support.opt(e, o.getSeatId(), "shenfeng6_opt",
                    List.of("plus", "loseHp", "drop2"), eq);
            if ("plus".equals(pick)) {
                B2P06Support.addMark(ctx.getState(),
                        B2P06Support.key(3510) + "bonus:" + ctx.getCard().getUid(), 1);
            } else if ("loseHp".equals(pick) && ctx.getTarget() != null) {
                e.dealDamage(ctx.getTarget(), o, 1);
            } else if (ctx.getTarget() != null) {
                Player t = ctx.getTarget();
                for (int i = 0; i < 2; i++) {
                    Card c = !t.getHand().isEmpty() ? t.getHand().get(0) : null;
                    if (c != null) {
                        B2P06Support.discardAny(e, t, c, "shenfeng6_drop");
                    }
                }
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(3510) + "used", 1);
        }
    }

    /** 3511 唤灵：重铸一张牌并获得同花色装备牌，随机赋予一名角色一项“兵主技能”。 */
    public static final class HuanLingSkill extends BaseGeneralSkill {
        public HuanLingSkill() {
            super(3511, "唤灵", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx) || o.getHand().isEmpty()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId();
            }
            return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_huanling6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 3511);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            Card c = o.getHand().get(0);
            B2P06Support.discard(e, o, c, "huanling6_recast");
            e.drawCards(o, 1);
            for (Card eq : ctx.getState().getDrawPile().snapshot()) {
                if (eq.equipSlotOrNull() != null && eq.getEffectiveSuit() == c.getEffectiveSuit()) {
                    ctx.getState().getDrawPile().removeCard(eq);
                    o.getHand().add(eq);
                    e.getSkillEngine().notifyCardGained(o, List.of(eq), "huanling6_equip");
                    break;
                }
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(3511) + "summon", 1);
        }
    }

    /** 3512 神锻：锁定技，每回合每副类别限一次，使用装备牌后按武器/防具/进攻马/防御马执行效果。 */
    public static final class ShenDuanSkill extends BaseGeneralSkill {
        public ShenDuanSkill() {
            super(3512, "神锻", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().equipSlotOrNull() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            EquipSlot slot = ctx.getCard().equipSlotOrNull();
            String k = B2P06Support.key(3512) + "cat:" + o.getSeatId() + ":" + slot;
            if (B2P06Support.tryOncePerTurn(ctx.getState(), o, 3512 + slot.ordinal())) {
                B2P06Support.addMark(ctx.getState(), k, 1);
                if (slot == EquipSlot.WEAPON) {
                    List<Player> others = B2P06Support.others(ctx.getState(), o, false);
                    if (!others.isEmpty()) {
                        B2P06Support.virtualSha(e, o, others.get(0), "shenduan6_weapon");
                    }
                } else if (slot == EquipSlot.ARMOR) {
                    o.setMaxHp(o.getMaxHp() + 1);
                    e.healPlayer(o, 1);
                } else if (slot == EquipSlot.HORSE_MINUS) {
                    for (Player p : B2P06Support.others(ctx.getState(), o, true)) {
                        B2P06Support.discardAny(e, p, p.getHand().get(0), "shenduan6_horse");
                    }
                } else if (slot == EquipSlot.HORSE_PLUS) {
                    e.drawCards(o, 1);
                }
            }
        }
    }
}
