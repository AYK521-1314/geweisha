package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P03 技能组 B（cid 922–928）：恩怨/眩惑/司敌/怀异/绝情/伤逝/弓骑/解烦/忠勇/急攻/饰非。 */
public final class B2P03SkillsB {
    private B2P03SkillsB() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    /** 1431 恩怨：获其他角色至少两牌可令其摸1；受伤后来源不交牌失去1体力，非红桃你摸1。 */
    public static final class EnYuanSkill extends BaseGeneralSkill {
        public EnYuanSkill() {
            super(1431, "恩怨", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_GAINED, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                int bySeat = ctx.getNumeric("bySeatId", -1);
                return ctx.getCards().size() >= 2 || (bySeat > 0 && bySeat != o.getSeatId()
                        && sumGainedFromOthers(ctx) >= 2);
            }
            DamageContext d = ctx.getDamage();
            return ctx.getTiming() == TriggerTiming.DAMAGE_AFTER && d != null
                    && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId()
                    && d.getSource() != null && !d.getSource().isDead()
                    && d.getSource().getSeatId() != o.getSeatId();
        }

        private int sumGainedFromOthers(SkillContext ctx) {
            return ctx.getNumeric("bySeatId", -1) > 0
                    ? ctx.getState().getGlobalMark("tm:b2EyGain:" + ownerOf(ctx).getSeatId()
                            + ":" + ctx.getNumeric("bySeatId", -1)) : 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                int bySeat = ctx.getNumeric("bySeatId", -1);
                Player from = bySeat > 0 ? ctx.getState().getSeatById(bySeat) : null;
                if (from != null && from.getSeatId() != o.getSeatId()) {
                    ctx.getState().addGlobalMark("tm:b2EyGain:" + o.getSeatId() + ":" + bySeat,
                            ctx.getCards().size());
                }
                if (ctx.getCards().size() < 2 && sumGainedFromOthers(ctx) < 2) {
                    return;
                }
                Player giver = from != null && !from.isDead() ? from : B2P03Support.others(ctx.getState(), o, false)
                        .stream().findFirst().orElse(null);
                if (giver != null && B2P02Support.confirm(e, o, giver, "b2p3_ey_draw1", anchorCard(ctx, o))) {
                    e.drawCards(giver, 1);
                    ctx.getState().removeGlobalMark("tm:b2EyGain:" + o.getSeatId() + ":" + giver.getSeatId());
                }
                return;
            }
            Player src = ctx.getDamage().getSource();
            List<Card> hand = new ArrayList<>(src.getHand());
            List<Card> give = hand.isEmpty() ? List.of()
                    : B2P02Support.chooseAnyCards(e, src.getSeatId(), "b2p3_ey_pay", hand, 0, 1);
            if (give.isEmpty()) {
                e.loseHp(src, 1, "enyuan");
            } else {
                Card c = give.get(0);
                if (B2P02Support.gainCardFrom(e, o, src, c, "enyuan_give")) {
                    if (c.getEffectiveSuit() != Suit.HEART) {
                        e.drawCards(o, 1);
                    }
                } else {
                    e.loseHp(src, 1, "enyuan");
                }
            }
        }
    }

    /** 1432 眩惑：摸牌阶段结束交给一名其他角色两张手牌，其选杀/决斗或交全部手牌（6.3.7 后原文）。 */
    public static final class XuanHuoSkill extends BaseGeneralSkill {
        public XuanHuoSkill() {
            super(1432, "眩惑", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.DRAW && cur != null
                    && cur.getSeatId() == o.getSeatId() && o.getHand().size() >= 2
                    && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player t = B2P03Support.targetOrChoose(ctx, B2P03Support.others(ctx.getState(), o, false),
                    "b2p3_xh_target", false);
            if (t == null || o.getHand().size() < 2
                    || !B2P02Support.confirm(e, o, t, "b2p3_xuanhuo", o.getHand().get(0))) {
                return;
            }
            List<Card> two = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_xh_two",
                    new ArrayList<>(o.getHand()), 2, 2);
            if (two.size() < 2) {
                return;
            }
            e.giveCards(o, t, two, "xuanhuo_give");
            String pick = B2P02Support.opt(e, t.getSeatId(), "b2p3_xh_opt", List.of("strike", "giveAll"),
                    two.get(0));
            if ("strike".equals(pick) && !t.isDead()) {
                List<Player> targets = new ArrayList<>();
                for (Player p : ctx.getState().getCanUseSeats()) {
                    if (!p.isDead() && p.getSeatId() != t.getSeatId() && p.getSeatId() != o.getSeatId()) {
                        targets.add(p);
                    }
                }
                if (targets.isEmpty()) {
                    targets = B2P03Support.others(ctx.getState(), t, false);
                }
                Player u = B2P03Support.targetOrChoose(ctx, targets, "b2p3_xh_victim", true);
                if (u != null) {
                    String kind = B2P02Support.opt(e, t.getSeatId(), "b2p3_xh_kind", List.of("sha", "duel"),
                            two.get(0));
                    if ("duel".equals(kind)) {
                        B2P02Support.runVirtualDuel(e, t, u, u.getSeatId(), "xuanhuo");
                    } else {
                        e.playSkillVirtualSha(t, u, "normal", "xuanhuo");
                    }
                }
            } else if (!t.getHand().isEmpty()) {
                e.giveCards(t, o, new ArrayList<>(t.getHand()), "xuanhuo_give_all");
            }
        }
    }

    /** 1433 司敌：结束阶段置非基本牌为司；他人出牌阶段开始移去禁同色，阶段末按杀/锦囊使用结算。 */
    public static final class SiDiSkill extends BaseGeneralSkill {
        public SiDiSkill() {
            super(1433, "司敌", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.PHASE_START, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!aliveOwner(ctx) || cur == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null
                        && ctx.getState().getGlobalMark("tm:b2SidiActive:" + ctx.getActor().getSeatId()) > 0
                        && ctx.getCard() != null;
            }
            if (ctx.getPhase() == Phase.END) {
                return ctx.getTiming() == TriggerTiming.PHASE_END && cur.getSeatId() == o.getSeatId()
                        && hasNonBasic(ctx);
            }
            if (ctx.getPhase() == Phase.PLAY) {
                if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                    return cur.getSeatId() != o.getSeatId()
                            && !o.getOutsideCardsForSkill(1433).isEmpty();
                }
                return ctx.getTiming() == TriggerTiming.PHASE_END
                        && ctx.getState().getGlobalMark("tm:b2SidiActive:" + cur.getSeatId()) > 0;
            }
            return false;
        }

        private boolean hasNonBasic(SkillContext ctx) {
            for (Card c : ctx.getEngine().cardsInHandAndEquip(ownerOf(ctx))) {
                if (c.isTrick() || c.equipSlotOrNull() != null) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                Player actor = ctx.getActor();
                if (ctx.getCard().isSha()) {
                    e(ctx).getState().addGlobalMark("tm:b2SidiSha:" + actor.getSeatId(), 1);
                }
                if (ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick()) {
                    ctx.getState().addGlobalMark("tm:b2SidiTrick:" + actor.getSeatId(), 1);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END && ctx.getPhase() == Phase.END) {
                List<Card> nonBasic = new ArrayList<>();
                for (Card c : e.cardsInHandAndEquip(o)) {
                    if (c.isTrick() || c.equipSlotOrNull() != null) {
                        nonBasic.add(c);
                    }
                }
                if (nonBasic.isEmpty() || !B2P02Support.confirm(e, o, o, "b2p3_sidi_put", nonBasic.get(0))) {
                    return;
                }
                List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_sidi_card",
                        nonBasic, 1, 1);
                if (!pick.isEmpty() && e.putCardOutside(o, 1433, pick.get(0), "sidi_put")) {
                    e.getSkillEngine().notifyCardLost(o, List.of(pick.get(0)), "sidi_put");
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                List<Card> si = o.getOutsideCardsForSkill(1433);
                if (si.isEmpty() || !B2P02Support.confirm(e, o, cur, "b2p3_sidi_remove", si.get(0))) {
                    return;
                }
                B2P03Support.ensureColorBanGuard(e);
                List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_sidi_pick",
                        si, 1, 1);
                if (pick.isEmpty()) {
                    return;
                }
                Card c = pick.get(0);
                boolean red = c.isRed();
                if (e.discardOutsideCard(o, 1433, c, "sidi_remove")) {
                    ctx.getState().setGlobalMark("tm:b2SidiColor:" + cur.getSeatId(), red ? 1 : 2);
                    ctx.getState().setGlobalMark("tm:b2SidiActive:" + cur.getSeatId(), 1);
                    ctx.getState().setGlobalMark("tm:b2SidiSha:" + cur.getSeatId(), 0);
                    ctx.getState().setGlobalMark("tm:b2SidiTrick:" + cur.getSeatId(), 0);
                }
                return;
            }
            // 出牌阶段结束
            int seat = cur.getSeatId();
            ctx.getState().removeGlobalMark("tm:b2SidiColor:" + seat);
            ctx.getState().removeGlobalMark("tm:b2SidiActive:" + seat);
            if (ctx.getState().getGlobalMark("tm:b2SidiSha:" + seat) == 0) {
                e.playSkillVirtualSha(o, cur, "normal", "sidi_sha");
            }
            if (ctx.getState().getGlobalMark("tm:b2SidiTrick:" + seat) == 0 && !o.isDead()) {
                e.drawCards(o, 2);
            }
        }
    }

    /** 1434 怀异：限一次展示所有手牌，单色摸1升限两次；双色弃一色牌换至多 X 人各一牌，多于一牌失血1。 */
    public static final class HuaiYiSkill extends BaseGeneralSkill {
        public HuaiYiSkill() {
            super(1434, "怀异", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, o) || !"sn_b2p2_huaiyi".equals(ctx.getPurpose()) || o.getHand().isEmpty()) {
                return false;
            }
            int used = ctx.getState().getGlobalMark("tm:b2HyUsed:" + o.getSeatId());
            int max = Math.max(1, ctx.getState().getGlobalMark("tm:b2HyMax:" + o.getSeatId()));
            return used < max;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (o.getHand().isEmpty()) {
                return;
            }
            boolean allRed = o.getHand().stream().allMatch(Card::isRed);
            boolean allBlack = o.getHand().stream().allMatch(Card::isBlack);
            e(ctx).getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                    com.sgsreplica.core.sgs.event.EventType.CARD_PLAY, o.getSeatId(), 0,
                    o.getHand().get(0), o.getHand().size(), java.util.Map.of("skill", "huaiyi_show")));
            int used = ctx.getState().addGlobalMark("tm:b2HyUsed:" + o.getSeatId(), 1);
            if (allRed || allBlack) {
                ctx.getState().setGlobalMark("tm:b2HyMax:" + o.getSeatId(), 2);
                ctx.getState().setGlobalMark("as:" + o.getSeatId() + ":1434", 0);
                e.drawCards(o, 1);
            } else {
                boolean dropRed = "red".equals(B2P02Support.opt(e, o.getSeatId(), "b2p3_hy_color",
                        List.of("red", "black"), o.getHand().get(0)));
                List<Card> drop = new ArrayList<>();
                for (Card c : new ArrayList<>(o.getHand())) {
                    if (dropRed ? c.isRed() : c.isBlack()) {
                        if (e.discardPlayerCard(o, c, "huaiyi_drop")) {
                            drop.add(c);
                        }
                    }
                }
                int x = drop.size();
                List<Player> others = B2P03Support.others(ctx.getState(), o, false);
                List<Integer> sids = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_hy_gain_seats",
                        others, Math.min(1, x), Math.min(x, others.size()), true);
                int gained = 0;
                for (Integer sid : sids) {
                    Player p = ctx.getState().getSeatById(sid);
                    List<Card> pool = p == null ? List.of() : e.cardsInHandAndEquip(p);
                    List<Card> one = pool.isEmpty() ? List.of()
                            : B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_hy_gain_card",
                                    pool, 1, 1);
                    if (!one.isEmpty() && B2P02Support.gainCardFrom(e, o, p, one.get(0), "huaiyi_gain")) {
                        gained++;
                    }
                }
                if (gained > 1) {
                    e.loseHp(o, 1, "huaiyi_lose");
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1435 绝情：造成伤害可失血翻倍，结算后改为锁定将伤害视为失去体力。 */
    public static final class JueQingSkill extends BaseGeneralSkill {
        public JueQingSkill() {
            super(1435, "绝情", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            if (!aliveOwner(ctx) || d == null || d.getSource() == null
                    || d.getSource().getSeatId() != o.getSeatId() || d.getVictim() == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return d.getAttributes().containsKey("b2JqDouble");
            }
            return !d.isPrevented() && d.getAmount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                if (d.getAttributes().containsKey("b2JqDouble")) {
                    ctx.getState().setGlobalMark("b2p3:jueqingAfter:" + o.getSeatId(), 1);
                }
                return;
            }
            boolean after = ctx.getState().getGlobalMark("b2p3:jueqingAfter:" + o.getSeatId()) > 0;
            if (after) {
                int amt = Math.max(1, d.getAmount());
                d.prevent();
                e.loseHp(d.getVictim(), amt, "jueqing");
                return;
            }
            if (B2P02Support.confirm(e, o, d.getVictim(), "b2p3_jueqing_double", anchorCard(ctx, o))) {
                int orig = Math.max(1, d.getAmount());
                d.getAttributes().put("b2JqDouble", Boolean.TRUE);
                d.setAmount(orig * 2);
                e.loseHp(o, orig, "jueqing_cost");
            }
        }
    }

    /** 419 伤逝：手牌数小于已损失体力时补至已损失体力。 */
    public static final class ShangShiSkill extends BaseGeneralSkill {
        public ShangShiSkill() {
            super(419, "伤逝", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_LOST, TriggerTiming.DAMAGE_AFTER, TriggerTiming.PHASE_END,
                    TriggerTiming.HP_LOSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getState().getGlobalMark("tm:b2SsBusy:" + o.getSeatId()) == 0
                    && o.getHand().size() < B2P03Support.lostHp(o);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            int diff = B2P03Support.lostHp(o) - o.getHand().size();
            if (diff <= 0 || ctx.getState().getGlobalMark("tm:b2SsBusy:" + o.getSeatId()) > 0) {
                return;
            }
            if (B2P02Support.confirm(ctx.getEngine(), o, o, "b2p3_shangshi", anchorCard(ctx, o))) {
                ctx.getState().setGlobalMark("tm:b2SsBusy:" + o.getSeatId(), 1);
                try {
                    e(ctx).drawCards(o, diff);
                } finally {
                    ctx.getState().removeGlobalMark("tm:b2SsBusy:" + o.getSeatId());
                }
            }
        }
    }

    /** 1436 弓骑：限一次弃1牌攻击范围无限且同色杀无次数限制，弃装备可再弃他人一牌。 */
    public static final class GongQiSkill extends BaseGeneralSkill {
        public GongQiSkill() {
            super(1436, "弓骑", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_gongqi".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1436") == 0
                    && !ctx.getEngine().cardsInHandAndEquip(o).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Card> pool = e.cardsInHandAndEquip(o);
            List<Card> pick = B2P03Support.activeMaterials(ctx, pool, 1, 1, "b2p3_gq_card");
            if (pick.isEmpty()) {
                return;
            }
            Card c = pick.get(0);
            boolean wasEquip = B2P03Support.isEquipped(o, c) || c.equipSlotOrNull() != null;
            boolean discardOk = e.discardPlayerCard(o, c, "gongqi_cost");
            if (!discardOk) {
                return;
            }
            B2P03Support.tryOncePerTurn(ctx.getState(), o, 1436);
            YinLeiSupport.markDistanceUnlimited(ctx.getState(), o.getSeatId());
            YinLeiSupport.markSuitUnlimited(ctx.getState(), o.getSeatId(), c.getEffectiveSuit());
            if (wasEquip && !B2P03Support.others(ctx.getState(), o, false).isEmpty()) {
                List<Player> others = B2P03Support.others(ctx.getState(), o, false);
                others.removeIf(p -> e.cardsInHandAndEquip(p).isEmpty());
                if (!others.isEmpty()) {
                    List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_gq_drop_seat",
                            others, 0, 1, true);
                    if (!ts.isEmpty()) {
                        Player t = ctx.getState().getSeatById(ts.get(0));
                        List<Card> one = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_gq_drop_one",
                                e.cardsInHandAndEquip(t), 0, 1);
                        if (!one.isEmpty()) {
                            B2P02Support.discardAnyOf(e, t, one.get(0), "gongqi_drop_other");
                        }
                    }
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1437 解烦：限定，选一名角色，能攻击到其的角色选弃武器或令其摸1；首轮发动回合末重置。 */
    public static final class JieFanSkill extends BaseGeneralSkill {
        public JieFanSkill() {
            super(1437, "解烦", EnumSet.of(SkillTag.ACTIVE, SkillTag.LIMITED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                Player cur = ctx.getState().getCurrentPlayer();
                return cur != null && ctx.getState().getGlobalMark("b2p3:jiefanReset:" + o.getSeatId())
                    == cur.getSeatId();
            }
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_jiefan".equals(ctx.getPurpose())
                    && !B2P03Support.limitedUsed(ctx.getState(), o.getSeatId(), 1437)
                    && (ctx.getSkillState() == null || !ctx.getSkillState().isLimitedUsed());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                B2P03Support.clearLimitedUsed(e, o, 1437);
                ctx.getState().removeGlobalMark("b2p3:jiefanReset:" + o.getSeatId());
                return;
            }
            List<Player> alive = new ArrayList<>();
            for (Player p : ctx.getState().getCanUseSeats()) {
                if (!p.isDead()) {
                    alive.add(p);
                }
            }
            Player t = B2P03Support.targetOrChoose(ctx, alive, "b2p3_jf_target", false);
            if (t == null) {
                return;
            }
            B2P03Support.markLimitedUsed(ctx, o, 1437);
            for (Player p : ctx.getState().getSeats()) {
                if (p.isDead() || p.getSeatId() == t.getSeatId()) {
                    continue;
                }
                if (!DistanceRules.isInAttackRange(ctx.getState(), p, t, true)) {
                    continue;
                }
                boolean hasWeapon = p.getEquipment(EquipSlot.WEAPON).isPresent();
                List<String> opts = hasWeapon ? List.of("dropWeapon", "drawOne") : List.of("drawOne");
                String sel = B2P02Support.opt(e, p.getSeatId(), "b2p3_jf_opt", opts,
                        t.getHand().isEmpty() ? null : t.getHand().get(0));
                if ("dropWeapon".equals(sel) && hasWeapon) {
                    p.getEquipment(EquipSlot.WEAPON).ifPresent(eq ->
                            e.discardPlayerCard(p, eq.getCard(), "jiefan_weapon"));
                } else if (!t.isDead()) {
                    e.drawCards(t, 1);
                }
            }
            if (ctx.getState().getRound() <= 1) {
                ctx.getState().setGlobalMark("b2p3:jiefanReset:" + o.getSeatId(), o.getSeatId());
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1438 忠勇：使用杀后将此杀及闪交给其他角色，红则可对你攻击范围角色出杀，黑其摸1。 */
    public static final class ZhongYongSkill extends BaseGeneralSkill {
        public ZhongYongSkill() {
            super(1438, "忠勇", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx) || B2P03Support.others(ctx.getState(), o, false).isEmpty()) {
                return false;
            }
            return ctx.getCard() != null && ctx.getCard().isSha() && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p3_zhongyong", ctx.getCard())) {
                return;
            }
            List<Card> bundle = new ArrayList<>();
            if (ctx.getState().getDiscardPile().contains(ctx.getCard())) {
                bundle.add(ctx.getCard());
            }
            for (int i = ctx.getState().getDiscardPile().size() - 1; i >= 0; i--) {
                Card c = ctx.getState().getDiscardPile().get(i);
                if (c.isShan()) {
                    bundle.add(c);
                    break;
                }
            }
            Player t = B2P03Support.targetOrChoose(ctx, B2P03Support.others(ctx.getState(), o, false),
                    "b2p3_zy_target", false);
            if (t == null || bundle.isEmpty()) {
                return;
            }
            List<Card> moved = new ArrayList<>();
            boolean red = false;
            boolean black = false;
            for (Card c : bundle) {
                if (ctx.getState().getDiscardPile().remove(c)) {
                    c.clearConvertView();
                    t.getHand().add(c);
                    moved.add(c);
                    red |= c.isRed();
                    black |= c.isBlack();
                }
            }
            if (!moved.isEmpty()) {
                e.getSkillEngine().notifyCardGained(t, moved, "zhongyong_gain");
            }
            if (red && !t.isDead()) {
                List<Player> victims = new ArrayList<>();
                for (Player p : ctx.getState().getSeats()) {
                    if (!p.isDead() && p.getSeatId() != t.getSeatId()
                            && DistanceRules.isInAttackRange(ctx.getState(), t, p, true)) {
                        victims.add(p);
                    }
                }
                if (!victims.isEmpty() && B2P02Support.confirm(e, t, victims.get(0), "b2p3_zy_sha",
                        t.getHand().get(0))) {
                    List<Integer> vs = B2P02Support.chooseSeatsB2(e, t.getSeatId(), "b2p3_zy_vs",
                            victims, 1, 1, true);
                    if (!vs.isEmpty()) {
                        e.playSkillVirtualSha(t, ctx.getState().getSeatById(vs.get(0)), "normal", "zhongyong");
                    }
                }
            }
            if (black && !t.isDead()) {
                e.drawCards(t, 1);
            }
        }
    }

    /** 1440 急攻：出牌阶段开始摸至多3牌，本回合手牌上限=此阶段伤害，伤害≥摸牌数回1。 */
    public static final class JiGongSkill extends BaseGeneralSkill {
        public JiGongSkill() {
            super(1440, "急攻", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END, TriggerTiming.DAMAGE_AFTER,
                    TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getState().getGlobalMark("tm:b2JgActive:" + o.getSeatId()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return cur != null && cur.getSeatId() == o.getSeatId() && ctx.getState().getPhase() == Phase.PLAY
                        && d != null && d.getSource() != null
                        && d.getSource().getSeatId() == o.getSeatId()
                        && ctx.getState().getGlobalMark("tm:b2JgActive:" + o.getSeatId()) > 0;
            }
            if (ctx.getPhase() != Phase.PLAY || cur == null || cur.getSeatId() != o.getSeatId()) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.PHASE_START
                    ? ctx.getState().getGlobalMark("tm:b2JgDone:" + o.getSeatId()) == 0
                    : ctx.getState().getGlobalMark("tm:b2JgActive:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setNumeric("handLimit", ctx.getState().getGlobalMark("tm:b2JgDmg:" + o.getSeatId()));
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                ctx.getState().addGlobalMark("tm:b2JgDmg:" + o.getSeatId(), ctx.getDamage().getAmount());
                return;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                int dmg = ctx.getState().getGlobalMark("tm:b2JgDmg:" + o.getSeatId());
                int drawn = ctx.getState().getGlobalMark("tm:b2JgDrawn:" + o.getSeatId());
                if (drawn > 0 && dmg >= drawn) {
                    e.recoverHp(o, o, 1, "jigong_heal");
                }
                ctx.getState().removeGlobalMark("tm:b2JgActive:" + o.getSeatId());
                return;
            }
            if (!B2P02Support.confirm(e, o, o, "b2p3_jigong", anchorCard(ctx, o))) {
                return;
            }
            String kStr = B2P02Support.opt(e, o.getSeatId(), "b2p3_jg_cnt", List.of("2", "3", "1"),
                    anchorCard(ctx, o));
            int k = Math.max(1, Math.min(3, Integer.parseInt(kStr)));
            ctx.getState().setGlobalMark("tm:b2JgDone:" + o.getSeatId(), 1);
            ctx.getState().setGlobalMark("tm:b2JgActive:" + o.getSeatId(), 1);
            ctx.getState().setGlobalMark("tm:b2JgDrawn:" + o.getSeatId(), k);
            ctx.getState().setGlobalMark("tm:b2JgDmg:" + o.getSeatId(), 0);
            e.drawCards(o, k);
        }
    }

    /** 749 饰非：需用/打出闪时令当前回合角色摸1，其手牌非全场最多则你弃最多者一牌视为出闪。 */
    public static final class ShiFeiSkill extends BaseGeneralSkill {
        public ShiFeiSkill() {
            super(749, "饰非", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TARGET_RESPONSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && cur != null && !cur.isDead()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                    && "sha_shan".equals(ctx.getPurpose()) && ctx.getBoolean("needsShan");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P02Support.confirm(e, o, cur, "b2p3_shifei", anchorCard(ctx, o))) {
                return;
            }
            e.drawCards(cur, 1);
            int maxHand = 0;
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    maxHand = Math.max(maxHand, p.getHand().size());
                }
            }
            if (cur.getHand().size() >= maxHand) {
                return;
            }
            List<Player> maxHolders = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getHand().size() == maxHand) {
                    maxHolders.add(p);
                }
            }
            List<Integer> ms = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_sf_max",
                    maxHolders, 1, 1, true);
            if (ms.isEmpty()) {
                return;
            }
            Player mh = ctx.getState().getSeatById(ms.get(0));
            List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_sf_drop",
                    new ArrayList<>(mh.getHand()), 1, 1);
            if (!drop.isEmpty() && e.discardPlayerCard(mh, drop.get(0), "shifei_discard")) {
                ctx.setNumeric("shanCount", ctx.getNumeric("shanCount", 0) + 1);
            }
        }
    }
}
