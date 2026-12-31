package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P04 技能组 B（cid 299–309）：父魂/当先/伏枥/潜袭/安恤/追忆/疠火/醇醪/弓骑/解烦/智愚/将驰/权计/自立/自守/宗室。 */
public final class B2P04SkillsB {
    private B2P04SkillsB() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    private static Player ownerOf(SkillContext ctx) {
        return ctx.getOwner();
    }

    private static boolean ownTurn(SkillContext ctx, Player o, Phase phase) {
        Player cur = ctx.getState().getCurrentPlayer();
        return cur != null && cur.getSeatId() == o.getSeatId() && B2P04Support.phaseOf(ctx) == phase;
    }

    /** 473 父魂：2手牌当杀；出牌阶段以此法用杀造成伤害后本回合获武圣+咆哮。 */
    public static final class FuHunSkill extends BaseGeneralSkill {
        public FuHunSkill() {
            super(473, "父魂", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_CONVERT, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_CONVERT) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P04Support.phaseOf(ctx) == Phase.PLAY
                        && (o.getHand().size() >= 2 || ctx.getCards().size() >= 2);
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2Fh4Conv:" + o.getSeatId()) > 0
                    && ctx.getState().getGlobalMark("tm:b2Fh4Awake:" + o.getSeatId()) == 0
                    && B2P04Support.phaseOf(ctx) == Phase.PLAY;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                ctx.getState().setGlobalMark("tm:b2Fh4Awake:" + o.getSeatId(), 1);
                YinLeiSupport.addExtraShaLimit(ctx.getState(), o.getSeatId(), 1);
                return;
            }
            ctx.getState().addGlobalMark("tm:b2Fh4Conv:" + o.getSeatId(), 1);
        }
    }

    /** 426 当先：锁定技，回合开始时执行一个额外的出牌阶段。 */
    public static final class DangXianSkill extends BaseGeneralSkill {
        public DangXianSkill() {
            super(426, "当先", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P04Support.aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            e(ctx).runExtraPlayPhase(ownerOf(ctx), "dangxian4");
        }
    }

    /** 427 伏枥：限定技，濒死时回复至X点体力（X=现存势力数）并翻面。 */
    public static final class FuLiSkill extends BaseGeneralSkill {
        public FuLiSkill() {
            super(427, "伏枥", EnumSet.of(SkillTag.LIMITED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId()
                    && !B2P04Support.limitedUsed(ctx.getState(), o.getSeatId(), 427);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P04Support.confirm(e, o, o, "b2p4_fuli", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            B2P04Support.markLimitedUsed(ctx, o, 427);
            int targetHp = Math.min(o.getMaxHp(), B2P04Support.countryCount(ctx.getState()));
            if (o.getHp() < targetHp) {
                e.recoverHp(o, o, targetHp - o.getHp(), "fuli4_heal");
            }
            e.flipPlayer(o, "fuli4_flip");
        }
    }

    /** 474 潜袭：准备阶段摸1弃1，选距离1角色禁同色手牌至回合结束。 */
    public static final class QianXiSkill extends BaseGeneralSkill {
        public QianXiSkill() {
            super(474, "潜袭", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PLAYER_FLIP);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (ctx.getTiming() == TriggerTiming.PLAYER_FLIP) {
                return B2P04Support.aliveOwner(ctx) && ctx.getState().getGlobalMark("tm:b2Qx4Rev:" + o.getSeatId()) > 0;
            }
            return B2P04Support.aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId()
                    && ownTurn(ctx, o, Phase.PREPARE)
                    && ctx.getState().getGlobalMark("tm:b2Qx4Done:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.PLAYER_FLIP) {
                ctx.getState().removeGlobalMark("tm:b2Qx4Rev:" + o.getSeatId());
                return;
            }
            ctx.getState().setGlobalMark("tm:b2Qx4Done:" + o.getSeatId(), 1);
            if (!B2P02Support.confirm(e, o, o, "b2p4_qianxi", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            e.drawCards(o, 1);
            if (o.getHand().isEmpty()) {
                return;
            }
            List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_qx_drop",
                    new ArrayList<>(o.getHand()), 1, 1);
            if (drop.isEmpty()) {
                return;
            }
            Card c = drop.get(0);
            B2P02Support.discardFieldCard(e, o, c, "qianxi4_drop");
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != o.getSeatId()
                        && DistanceRules.getDistance(ctx.getState(), o, p) == 1) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_qx_target", true);
            if (t == null) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2Qx4Color:" + t.getSeatId(), c.isRed() ? 1 : 2);
            B2P03Support.ensureColorBanGuard(e);
        }
    }

    /** 429 安恤：出牌阶段限1次选手牌数不同的两人，少者获得多者1手牌并展示，非黑桃摸1。 */
    public static final class AnXuSkill extends BaseGeneralSkill {
        public AnXuSkill() {
            super(429, "安恤", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || !ownTurn(ctx, o, Phase.PLAY)
                    || !"sn_b2p2_anxu".equals(ctx.getPurpose())
                    || !B2P04Support.tryOncePerTurn(ctx.getState(), o, 429)) {
                return false;
            }
            List<Player> others = B2P04Support.others(ctx.getState(), o, false);
            for (int i = 0; i < others.size(); i++) {
                for (int j = i + 1; j < others.size(); j++) {
                    if (others.get(i).getHand().size() != others.get(j).getHand().size()) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Player> others = B2P04Support.others(ctx.getState(), o, false);
            List<Player> pairs = new ArrayList<>();
            Player low = null, high = null;
            for (int i = 0; i < others.size(); i++) {
                for (int j = i + 1; j < others.size(); j++) {
                    Player a = others.get(i), b = others.get(j);
                    if (a.getHand().size() != b.getHand().size()) {
                        low = a.getHand().size() < b.getHand().size() ? a : b;
                        high = low == a ? b : a;
                        pairs.add(low);
                        pairs.add(high);
                        break;
                    }
                }
                if (!pairs.isEmpty()) {
                    break;
                }
            }
            if (pairs.isEmpty()) {
                return;
            }
            List<Player> chosen = B2P03Support.targetsOrChoose(ctx, pairs, 2, 2, "b2p4_ax_pair", false);
            Player l = chosen.size() == 2 && chosen.get(0).getHand().size() <= chosen.get(1).getHand().size()
                    ? chosen.get(0) : (chosen.size() == 2 ? chosen.get(1) : low);
            Player h = chosen.size() == 2 ? (l == chosen.get(0) ? chosen.get(1) : chosen.get(0)) : high;
            if (l == null || h == null || l.getHand().size() >= h.getHand().size() || h.getHand().isEmpty()) {
                return;
            }
            Card c = h.getHand().get(0);
            if (B2P02Support.gainCardFrom(e, l, h, c, "anxu_give")) {
                ctx.getState().setGlobalMark("tm:b2AnXu4Shown:" + l.getSeatId(), c.getEffectiveSuit().ordinal() + 1);
                if (c.getEffectiveSuit() != Suit.SPADE) {
                    e.drawCards(o, 1);
                }
            }
        }
    }

    /** 430 追忆：死亡时令除杀死你者外一名其他角色摸3并回1。 */
    public static final class ZhuiYiSkill extends BaseGeneralSkill {
        public ZhuiYiSkill() {
            super(430, "追忆", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int killer = ctx.getNumeric("killerSeatId", -1);
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != o.getSeatId() && p.getSeatId() != killer) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_zy_target", false);
            if (t != null) {
                e.drawCards(t, 3);
                e.recoverHp(t, o, 1, "zhuiyi4_heal");
            }
        }
    }

    /** 431 疠火：普通杀改火杀、造成过伤害失1体力；火杀多1目标（6.3.7 调整后文案）。 */
    public static final class LiHuoSkill extends BaseGeneralSkill {
        public LiHuoSkill() {
            super(431, "疠火", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.DAMAGE_BEFORE,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null || ctx.getCard() == null) {
                return false;
            }
            GameState st = ctx.getState();
            int uid = ctx.getCard().getUid();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return st.getGlobalMark("tm:b2Lh4Fire:" + uid) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                        && d.getSourceCard() != null
                        && st.getGlobalMark("tm:b2Lh4Fire:" + d.getSourceCard().getUid()) > 0
                        && st.getGlobalMark("tm:b2Lh4Dealt:" + d.getSourceCard().getUid()) == 0;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_SETTLED) {
                return st.getGlobalMark("tm:b2Lh4Fire:" + uid) > 0
                        && st.getGlobalMark("tm:b2Lh4Dealt:" + uid) > 0
                        && st.getGlobalMark("tm:b2Lh4Paid:" + uid) == 0;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard().isSha()
                    && ("normal".equals(ctx.getCard().getNature())
                        || ("fire".equals(ctx.getCard().getNature())
                            && st.getGlobalMark("tm:b2Lh4Tgt:" + uid) == 0));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            GameState st = ctx.getState();
            int uid = ctx.getCard().getUid();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setNature("fire");
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                st.setGlobalMark("tm:b2Lh4Dealt:" + ctx.getDamage().getSourceCard().getUid(), 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_SETTLED) {
                st.setGlobalMark("tm:b2Lh4Paid:" + uid, 1);
                e.loseHp(o, 1, "lihuo4_loss");
                return;
            }
            if ("normal".equals(ctx.getCard().getNature())
                    && B2P02Support.confirm(e, o, o, "b2p4_lihuo_fire", ctx.getCard())) {
                st.setGlobalMark("tm:b2Lh4Fire:" + uid, 1);
            }
            st.setGlobalMark("tm:b2Lh4Tgt:" + uid, 1);
            List<Integer> cur = new ArrayList<>(ctx.getTargetSeatIds());
            List<Player> cands = new ArrayList<>();
            for (Player p : st.getSeats()) {
                if (!p.isDead() && p.getSeatId() != o.getSeatId() && !cur.contains(p.getSeatId())
                        && DistanceRules.isInAttackRange(st, o, p, true)
                        && !e.isTargetProhibited(o, p, ctx.getCard(), true)) {
                    cands.add(p);
                }
            }
            if (!cands.isEmpty()) {
                List<Integer> add = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p4_lh_target", cands, 1, 1, true);
                if (!add.isEmpty()) {
                    cur.add(add.get(0));
                    ctx.put("b2TargetSeatOverride", cur);
                }
            }
        }
    }

    /** 432 醇醪：结束阶段无醇可置至少1杀于武将牌上；濒死移去1醇视为用酒。 */
    public static final class ChunLaoSkill extends BaseGeneralSkill {
        public ChunLaoSkill() {
            super(432, "醇醪", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DYING) {
                return !o.getOutsideCardsForSkill(432).isEmpty();
            }
            boolean hasSha = false;
            for (Card c : o.getHand()) {
                if (c.isSha()) {
                    hasSha = true;
                    break;
                }
            }
            return ownTurn(ctx, o, Phase.END) && o.getOutsideCardsForSkill(432).isEmpty() && hasSha;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.DYING) {
                Player v = ctx.getTarget();
                if (v == null || v.isDead()
                        || !B2P02Support.confirm(e, o, v, "b2p4_chunlao_help", B2P04Support.anchorCard(ctx, o))) {
                    return;
                }
                Card c = o.getOutsideCardsForSkill(432).get(0);
                if (o.removeOutsideCard(432, c)) {
                    e.recoverHp(v, o, 1, "chunlao4_wine");
                }
                return;
            }
            List<Card> shas = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (c.isSha()) {
                    shas.add(c);
                }
            }
            List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_cl_pick", shas, 1, shas.size());
            for (Card c : pick) {
                if (o.getHand().remove(c)) {
                    B2P04Support.addOutside(o, 432, c);
                    e.getSkillEngine().notifyCardOutsideChange(o, 432, c, "out", "chunlao4_set");
                }
            }
        }
    }

    /** 433 弓骑：出牌阶段限1次弃1牌本回合攻击范围无限，弃装备可再弃他人1牌。 */
    public static final class GongQiSkill extends BaseGeneralSkill {
        public GongQiSkill() {
            super(433, "弓骑", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_gongqi".equals(ctx.getPurpose())
                    && B2P04Support.tryOncePerTurn(ctx.getState(), o, 433)
                    && !e(ctx).cardsInHandAndEquip(o).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int seat = o.getSeatId();
            List<Card> mats = B2P04Support.activeMaterials(ctx, e.cardsInHandAndEquip(o), 1, 1, "b2p4_gq_mat");
            if (mats.isEmpty()) {
                return;
            }
            Card c = mats.get(0);
            B2P02Support.discardFieldCard(e, o, c, "gongqi4_cost");
            ctx.getState().setGlobalMark("tm:b2GongQi4Range:" + seat, 1);
            if (c.equipSlotOrNull() != null) {
                List<Player> cands = new ArrayList<>();
                for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                    if (p.getSeatId() != seat && !e.cardsInHandAndEquip(p).isEmpty()) {
                        cands.add(p);
                    }
                }
                if (!cands.isEmpty()) {
                    Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_gq_drop", true);
                    if (t != null) {
                        List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_gq_card",
                                e.cardsInHandAndEquip(t), 1, 1);
                        if (!drop.isEmpty()) {
                            B2P02Support.discardAnyOf(e, t, drop.get(0), "gongqi4_drop");
                        }
                    }
                }
            }
        }
    }

    /** 434 解烦：限定技，令攻击范围内含目标的所有角色各弃1武器或摸1。 */
    public static final class JieFanSkill extends BaseGeneralSkill {
        public JieFanSkill() {
            super(434, "解烦", EnumSet.of(SkillTag.LIMITED), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_jiefan4".equals(ctx.getPurpose())
                    && !B2P04Support.limitedUsed(ctx.getState(), o.getSeatId(), 434);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player t = B2P04Support.targetOrChoose(ctx, B2P04Support.aliveAll(ctx.getState()),
                    "b2p4_jf_target", true);
            if (t == null) {
                return;
            }
            B2P04Support.markLimitedUsed(ctx, o, 434);
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (!DistanceRules.isInAttackRange(ctx.getState(), p, t, true)) {
                    continue;
                }
                boolean hasWeapon = p.getEquipment(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON).isPresent();
                String pick = hasWeapon
                        ? B2P04Support.opt(e, p.getSeatId(), "b2p4_jf_opt", List.of("drop", "draw"),
                            B2P04Support.anchorCard(ctx, p))
                        : "draw";
                if ("drop".equals(pick)) {
                    Card w = p.getEquipment(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON).get().getCard();
                    B2P02Support.discardFieldCard(e, p, w, "jiefan4_weapon");
                } else {
                    e.drawCards(p, 1);
                }
            }
        }
    }

    /** 424 智愚：受伤后摸1并展示手牌，若颜色均同来源弃1手牌。 */
    public static final class ZhiYuSkill extends BaseGeneralSkill {
        public ZhiYuSkill() {
            super(424, "智愚", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P04Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId()
                    && d.getSource() != null && d.getSource().getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p4_zhiyu", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            e.drawCards(o, 1);
            boolean same = true;
            boolean red = false;
            for (Card c : o.getHand()) {
                if (c.isRed()) {
                    red = true;
                } else if (c.isBlack()) {
                    if (red) {
                        same = false;
                        break;
                    }
                } else {
                    same = false;
                    break;
                }
            }
            ctx.getState().setGlobalMark("tm:b2ZhiYu4Same:" + o.getSeatId(), same ? 1 : 0);
            Player src = ctx.getDamage().getSource();
            if (same && !src.getHand().isEmpty()) {
                B2P02Support.discardFieldCard(e, src, src.getHand().get(0), "zhiyu4_src_drop");
            }
        }
    }

    /** 420 将驰：摸牌阶段选额外摸1禁杀，或少摸1本回合无限距离且多1杀。 */
    public static final class JiangChiSkill extends BaseGeneralSkill {
        public JiangChiSkill() {
            super(420, "将驰", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DRAW_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P04Support.aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2Jc4Done:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            ctx.getState().setGlobalMark("tm:b2Jc4Done:" + o.getSeatId(), 1);
            String pick = B2P04Support.opt(e, o.getSeatId(), "b2p4_jiangchi", List.of("extra", "less"),
                    B2P04Support.anchorCard(ctx, o));
            if ("extra".equals(pick)) {
                e.drawCards(o, 1);
                ctx.getState().setGlobalMark(SkillEngine.noShaPlayKey(o.getSeatId()), 1);
            } else {
                ctx.setFlag("skipDraw", true);
                e.drawCards(o, e.getConfig().getDrawCount() - 1);
                ctx.getState().setGlobalMark("tm:b2Jc4NoDist:" + o.getSeatId(), 1);
                YinLeiSupport.addExtraShaLimit(ctx.getState(), o.getSeatId(), 1);
            }
        }
    }

    /** 438 权计：受伤后摸1并置1手牌为权；手牌上限+X。 */
    public static final class QuanJiSkill extends BaseGeneralSkill {
        public QuanJiSkill() {
            super(438, "权计", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId()
                        && !o.getOutsideCardsForSkill(438).isEmpty();
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId()
                    && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("handLimit", B2P04Support.outsideCount(o, 438));
                return;
            }
            if (!B2P02Support.confirm(e, o, o, "b2p4_quanji", ctx.getDamage().getSourceCard())) {
                return;
            }
            e.drawCards(o, 1);
            if (o.getHand().isEmpty()) {
                return;
            }
            Card c = o.getHand().get(o.getHand().size() - 1);
            o.getHand().remove(c);
            B2P04Support.addOutside(o, 438, c);
            e.getSkillEngine().notifyCardOutsideChange(o, 438, c, "out", "quanji4_set");
        }
    }

    /** 439 自立：觉醒技，准备阶段权>=3时减1上限，选回1或摸2，获排异(1449)。 */
    public static final class ZiLiSkill extends BaseGeneralSkill {
        public ZiLiSkill() {
            super(439, "自立", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P04Support.aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId()
                    && ownTurn(ctx, o, Phase.PREPARE)
                    && !B2P04Support.awakened(ctx, 439)
                    && B2P04Support.outsideCount(o, 438) >= 3;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            e.modifyMaxHp(o, -1, "zili4_awaken");
            String pick = B2P04Support.opt(e, o.getSeatId(), "b2p4_zili_opt", List.of("heal", "draw"),
                    B2P04Support.anchorCard(ctx, o));
            if ("draw".equals(pick)) {
                e.drawCards(o, 2);
            } else {
                e.recoverHp(o, o, 1, "zili4_heal");
            }
            B2P04Support.markAwakened(ctx, 439, 1449);
        }
    }

    /** 436 自守：摸牌阶段额外摸X张（势力数），本回合使用牌不能指定其他角色。 */
    public static final class ZiShouSkill extends BaseGeneralSkill {
        public ZiShouSkill() {
            super(436, "自守", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DRAW_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P04Support.aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2Zs4Done:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p4_zishou", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2Zs4Done:" + o.getSeatId(), 1);
            e.drawCards(o, B2P04Support.countryCount(ctx.getState()));
            ctx.getState().setGlobalMark("tm:b2Zs4SelfOnly:" + o.getSeatId(), 1);
        }
    }

    /** 437 宗室：锁定技，手牌上限+X（X=现存势力数）。 */
    public static final class ZongShiSkill extends BaseGeneralSkill {
        public ZongShiSkill() {
            super(437, "宗室", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && "hand_limit".equals(ctx.getPurpose())
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("handLimit", B2P04Support.countryCount(ctx.getState()));
        }
    }
}
