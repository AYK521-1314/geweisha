package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P05 中段（cid 321–330）技能实现。 */
public final class B2P05SkillsB {
    private B2P05SkillsB() {
    }

    /** 396 奋励：手牌/体力/装备全场最多时分别跳过摸牌/出牌/弃牌阶段并记跳过数。 */
    public static final class FenLiSkill extends BaseGeneralSkill {
        public FenLiSkill() {
            super(396, "奋励", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_DISCARD_SKIP,
                    TriggerTiming.PHASE_SKIPPED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P05Support.aliveOwner(ctx) || cur == null || cur.getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_SKIPPED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_DISCARD_SKIP) {
                return o.getEquipmentCount() > 0 && o.getEquipmentCount() >= maxEquip(ctx, 3);
            }
            Phase p = B2P05Support.phaseOf(ctx);
            if (p == Phase.DRAW) {
                return o.getHand().size() >= maxEquip(ctx, 1);
            }
            return p == Phase.PLAY && o.getHp() >= maxEquip(ctx, 2);
        }

        private int maxEquip(SkillContext ctx, int kind) {
            int m = 0;
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                int v = kind == 1 ? p.getHand().size()
                        : (kind == 2 ? p.getHp() : p.getEquipmentCount());
                m = Math.max(m, v);
            }
            return m;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_SKIPPED) {
                ctx.getState().addGlobalMark(B2P05Support.key(396) + "skip:" + o.getSeatId(), 1);
                return;
            }
            if (B2P05Support.confirm(B2P05Support.e(ctx), o, o, "b2p5_fenli_skip",
                    B2P05Support.anchor(ctx, o))) {
                ctx.setFlag("skipPhase", true);
                ctx.put("skipCause", "b2p5_fenli");
            }
        }
    }

    /** 397 平寇：回合结束对至多X名其他角色各造成1点伤害（X=本回合跳过阶段数）。 */
    public static final class PingKouSkill extends BaseGeneralSkill {
        public PingKouSkill() {
            super(397, "平寇", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P05Support.aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId()
                    && ctx.getState().getGlobalMark(B2P05Support.key(396) + "skip:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, o, "b2p5_pingkou", B2P05Support.anchor(ctx, o))) {
                return;
            }
            int x = Math.min(ctx.getState().getGlobalMark(B2P05Support.key(396) + "skip:" + o.getSeatId()),
                    B2P05Support.others(ctx.getState(), o, false).size());
            List<Player> targets = new ArrayList<>();
            for (Player p : B2P05Support.others(ctx.getState(), o, false)) {
                if (targets.size() >= x) {
                    break;
                }
                targets.add(p);
            }
            for (Player t : targets) {
                e.dealDamage(t, o, 1, "normal", null);
            }
        }
    }

    /** 477 司敌：他人出牌阶段开始弃同色非基本牌禁其同色牌，阶段末未用杀则视为你对.use杀。 */
    public static final class SiDiSkill extends BaseGeneralSkill {
        public SiDiSkill() {
            super(477, "司敌", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_USE_DECLARED, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P05Support.aliveOwner(ctx) || cur == null || cur.getSeatId() == o.getSeatId()) {
                return false;
            }
            if (B2P05Support.phaseOf(ctx) != Phase.PLAY) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getState().getGlobalMark("tm:b2P5:477:armed:" + cur.getSeatId()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == cur.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().isSha();
            }
            return hasSameColorNonBasic(ctx.getEngine(), o) && ctx.getState().getGlobalMark(
                    "tm:b2P5:477:armed:" + cur.getSeatId()) == 0;
        }

        private boolean hasSameColorNonBasic(GameEngine e, Player o) {
            for (Card c : e.cardsInHandAndEquip(o)) {
                if (!B2P04Support.isBasic(c) && hasSameColorEquip(o, c)) {
                    return true;
                }
            }
            return false;
        }

        private boolean hasSameColorEquip(Player o, Card c) {
            for (var en : o.getEquipmentSlots().values()) {
                Card eq = en.getCard();
                if ((c.isRed() && eq.isRed()) || (c.isBlack() && eq.isBlack())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            GameEngine e = B2P05Support.e(ctx);
            String arm = "tm:b2P5:477:armed:" + cur.getSeatId();
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                ctx.getState().setGlobalMark("tm:b2P5:477:sha:" + cur.getSeatId(), 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                ctx.getState().removeGlobalMark(arm);
                ctx.getState().removeGlobalMark("tm:b2SidiColor:" + cur.getSeatId());
                if (ctx.getState().getGlobalMark("tm:b2P5:477:sha:" + cur.getSeatId()) == 0) {
                    e.playSkillVirtualSha(o, cur, "normal", "sidi5");
                }
                ctx.getState().removeGlobalMark("tm:b2P5:477:sha:" + cur.getSeatId());
                return;
            }
            if (!B2P05Support.confirm(e, o, cur, "b2p5_sidi", B2P05Support.anchor(ctx, o))) {
                return;
            }
            List<Card> cands = new ArrayList<>();
            for (Card c : e.cardsInHandAndEquip(o)) {
                if (!B2P04Support.isBasic(c) && hasSameColorEquip(o, c)) {
                    cands.add(c);
                }
            }
            List<Card> pick = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_sd_cost",
                    cands, 1, 1);
            if (pick.isEmpty()) {
                return;
            }
            B2P05Support.discard(e, o, pick.get(0), "sidi5_cost");
            ctx.getState().setGlobalMark(arm, 1);
            ctx.getState().setGlobalMark("tm:b2SidiColor:" + cur.getSeatId(), pick.get(0).isRed() ? 1 : 2);
            B2P03Support.ensureColorBanGuard(e);
        }
    }

    /** 478 慎断：被弃的黑色基本牌可当兵粮寸断使用（无距离限制）。 */
    public static final class ShenDuanSkill extends BaseGeneralSkill {
        public ShenDuanSkill() {
            super(478, "慎断", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_CARD_TO_DISCARD_BATCH, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "trick_distance".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getState().getGlobalMark(B2P05Support.key(478) + "undis:" + o.getSeatId()) > 0;
            }
            if (ctx.getActor() == null || ctx.getActor().getSeatId() != o.getSeatId()
                    || ctx.getCards() == null
                    || ctx.getState().getGlobalMark(B2P05Support.key(478) + "busy:" + o.getSeatId()) > 0) {
                return false;
            }
            for (Card c : ctx.getCards()) {
                if (c.isBlack() && B2P04Support.isBasic(c)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedTrickDistance", true);
                return;
            }
            if (!B2P05Support.confirm(e, o, o, "b2p5_shenduan",
                    ctx.getCards().isEmpty() ? null : ctx.getCards().get(0))) {
                return;
            }
            Card mat = null;
            for (Card c : ctx.getCards()) {
                if (c.isBlack() && B2P04Support.isBasic(c)) {
                    mat = c;
                    break;
                }
            }
            if (mat == null) {
                return;
            }
            List<Player> cands = B2P05Support.others(ctx.getState(), o, false);
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P05Support.targetOrChoose(ctx, cands, "b2p5_sd_target", true);
            if (t == null) {
                return;
            }
            ctx.getState().setGlobalMark(B2P05Support.key(478) + "undis:" + o.getSeatId(), 1);
            String busy = B2P05Support.key(478) + "busy:" + o.getSeatId();
            ctx.getState().setGlobalMark(busy, 1);
            try {
                e.playSkillMaterialsCard(o, List.of(mat), Card.SPELL_BINGLIANG, "兵粮寸断",
                        "normal", List.of(t.getSeatId()), "shenduan5");
            } finally {
                ctx.getState().removeGlobalMark(busy);
            }
        }
    }

    /** 479 勇略：他人判定阶段若在其攻击范围内，弃其判定区1牌视为使用杀，未伤害则摸1。 */
    public static final class YongLueSkill extends BaseGeneralSkill {
        public YongLueSkill() {
            super(479, "勇略", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P05Support.aliveOwner(ctx) && B2P05Support.phaseOf(ctx) == Phase.JUDGE
                    && cur != null && cur.getSeatId() != o.getSeatId()
                    && B2P03Support.inAttackRangeOf(ctx.getState(), o, cur)
                    && !cur.getJudgeArea().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, cur, "b2p5_yonglue", B2P05Support.anchor(ctx, o))) {
                return;
            }
            Card c = cur.getJudgeArea().get(0);
            if (!B2P05Support.discard(e, cur, c, "yonglue5_cost")) {
                return;
            }
            int hpBefore = cur.getHp();
            e.playSkillVirtualSha(o, cur, "normal", "yonglue5");
            if (cur.getHp() == hpBefore) {
                e.drawCards(o, 1);
            }
        }
    }

    /** 480 品第：出牌阶段弃1牌指定角色（同类牌/同角色不可重复），令其摸X或弃X；受伤则自横置。 */
    public static final class PinDiSkill extends BaseGeneralSkill {
        public PinDiSkill() {
            super(480, "品第", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx) || !B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    || !"sn_b2p2_pindi5".equals(ctx.getPurpose())
                    || !B2P05Support.haveAnyCard(o)) {
                return false;
            }
            String types = B2P05Support.key(480) + "types:" + o.getSeatId();
            boolean hasType = false;
            for (Card c : B2P05Support.e(ctx).cardsInHandAndEquip(o)) {
                if (ctx.getState().getGlobalMark(types + ":" + B2P04Support.cardType(c).hashCode()) == 0) {
                    hasType = true;
                    break;
                }
            }
            String targets = B2P05Support.key(480) + "targets:" + o.getSeatId();
            boolean hasTarget = false;
            for (Player p : B2P05Support.others(ctx.getState(), o, false)) {
                if (ctx.getState().getGlobalMark(targets + ":" + p.getSeatId()) == 0) {
                    hasTarget = true;
                    break;
                }
            }
            return hasType && hasTarget;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P05Support.e(ctx);
            String k = B2P05Support.key(480) + "cnt:" + o.getSeatId();
            int x = st.getGlobalMark(k) + 1;
            List<Card> cands = new ArrayList<>();
            String usedTypes = B2P05Support.key(480) + "types:" + o.getSeatId();
            for (Card c : e.cardsInHandAndEquip(o)) {
                String t = B2P04Support.cardType(c);
                if (st.getGlobalMark(usedTypes + ":" + t.hashCode()) == 0) {
                    cands.add(c);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            List<Card> mats = B2P05Support.activeMaterials(ctx, cands, 1, 1, "b2p5_pd_cost");
            if (mats.isEmpty()) {
                return;
            }
            Card cost = mats.get(0);
            B2P05Support.discard(e, o, cost, "pindi5_cost");
            st.setGlobalMark(usedTypes + ":" + B2P04Support.cardType(cost).hashCode(), 1);
            String usedTargets = B2P05Support.key(480) + "targets:" + o.getSeatId();
            List<Player> tcands = new ArrayList<>();
            for (Player p : B2P05Support.others(st, o, false)) {
                if (st.getGlobalMark(usedTargets + ":" + p.getSeatId()) == 0) {
                    tcands.add(p);
                }
            }
            if (tcands.isEmpty()) {
                return;
            }
            Player t = B2P05Support.targetOrChoose(ctx, tcands, "b2p5_pd_target", false);
            if (t == null) {
                return;
            }
            st.setGlobalMark(k, x);
            st.setGlobalMark(usedTargets + ":" + t.getSeatId(), 1);
            String pick = B2P05Support.opt(e, t.getSeatId(), "b2p5_pd_opt",
                    List.of("draw", "discard"), B2P05Support.anchor(ctx, t));
            if ("draw".equals(pick)) {
                e.drawCards(t, x);
            } else {
                int n = Math.min(x, t.getHand().size());
                List<Card> drop = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_pd_drop",
                        new ArrayList<>(t.getHand()), n, n);
                for (Card c : drop) {
                    B2P05Support.discard(e, t, c, "pindi5_drop");
                }
            }
            if (t.getHp() < t.getMaxHp()) {
                e.trySetChained(o, true, "pindi5_chain");
            }
        }
    }

    /** 482 奔袭：回合内每用1牌距离-1；与所有人距离均为1时无视防具且杀多1目标。 */
    public static final class BenXiSkill extends BaseGeneralSkill {
        public BenXiSkill() {
            super(482, "奔袭", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.DISTANCE_CALC,
                    TriggerTiming.TARGET_MODIFY, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.TURN_END);
        }

        private int used(GameState st, Player o) {
            return st.getGlobalMark(B2P05Support.key(482) + "used:" + o.getSeatId());
        }

        private boolean allDistOne(GameState st, Player o) {
            int reduced = used(st, o);
            for (Player p : B2P05Support.aliveAll(st)) {
                if (p.getSeatId() != o.getSeatId()
                        && com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(st, o, p) > 1 + reduced) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P05Support.phaseOf(ctx) == Phase.PLAY;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return true;
            }
            if (ctx.getState().getCurrentPlayer() == null
                    || ctx.getState().getCurrentPlayer().getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && used(ctx.getState(), o) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.TARGET_MODIFY) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().isSha()
                        && "sha_target_bonus".equals(ctx.getPurpose())
                        && allDistOne(ctx.getState(), o);
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                    && allDistOne(ctx.getState(), o);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                ctx.getState().addGlobalMark(B2P05Support.key(482) + "used:" + o.getSeatId(), 1);
            } else if (ctx.getTiming() == TriggerTiming.TURN_END) {
                ctx.getState().removeGlobalMark(B2P05Support.key(482) + "used:" + o.getSeatId());
            } else if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                ctx.addNumeric("distance", -used(ctx.getState(), o));
            } else if (ctx.getTiming() == TriggerTiming.TARGET_MODIFY) {
                ctx.addNumeric("maxTargets", 1);
            } else {
                ctx.getDamage().setIgnoreArmor(true);
            }
        }
    }

    /** 483 忠勇：杀结算完毕可将杀或目标闪交给第三人，获红牌者可对你攻击范围内角色用杀。 */
    public static final class ZhongYongSkill extends BaseGeneralSkill {
        public ZhongYongSkill() {
            super(483, "忠勇", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Card c = ctx.getCard();
            return B2P05Support.aliveOwner(ctx) && c != null && c.isSha()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && !B2P05Support.aliveAll(ctx.getState()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, o, "b2p5_zhongyong", ctx.getCard())) {
                return;
            }
            Player target = ctx.getTarget() != null && ctx.getTarget().getSeatId() != o.getSeatId()
                    ? ctx.getTarget() : null;
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != o.getSeatId() && (target == null || p.getSeatId() != target.getSeatId())) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            Player receiver = B2P05Support.targetOrChoose(ctx, cands, "b2p5_zy_receiver", false);
            Card card = ctx.getCard().getUid() >= 0 ? ctx.getCard() : null;
            if (card == null) {
                return;
            }
            if (!ctx.getState().getDiscardPile().remove(card) && !o.getHand().remove(card)) {
                return;
            }
            receiver.getHand().add(card);
            e.getSkillEngine().notifyCardGained(receiver, List.of(card), "zhongyong5_give");
            if (card.isRed()) {
                List<Player> victims = new ArrayList<>();
                for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                    if (p.getSeatId() != receiver.getSeatId()
                            && B2P03Support.inAttackRangeOf(ctx.getState(), receiver, p)) {
                        victims.add(p);
                    }
                }
                if (!victims.isEmpty()) {
                    e.playSkillVirtualSha(receiver, victims.get(0), "normal", "zhongyong5");
                }
            }
        }
    }

    /** 485 献图：他人出牌阶段开始摸2交2，其阶段末未杀人你失1体力。 */
    public static final class XianTuSkill extends BaseGeneralSkill {
        public XianTuSkill() {
            super(485, "献图", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PLAYER_DEATH, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P05Support.aliveOwner(ctx) || cur == null || cur.getSeatId() == o.getSeatId()
                    || B2P05Support.phaseOf(ctx) != Phase.PLAY) {
                return false;
            }
            String armed = B2P05Support.key(485) + "armed:" + o.getSeatId() + ":" + cur.getSeatId();
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getState().getGlobalMark(armed) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.PLAYER_DEATH) {
                return ctx.getState().getGlobalMark(armed) > 0;
            }
            return ctx.getTiming() == TriggerTiming.PHASE_START;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            GameEngine e = B2P05Support.e(ctx);
            String armed = B2P05Support.key(485) + "armed:" + o.getSeatId() + ":" + cur.getSeatId();
            if (ctx.getTiming() == TriggerTiming.PLAYER_DEATH) {
                ctx.getState().setGlobalMark(B2P05Support.key(485) + "kill:" + o.getSeatId(), 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                ctx.getState().removeGlobalMark(armed);
                if (ctx.getState().getGlobalMark(B2P05Support.key(485) + "kill:" + o.getSeatId()) == 0) {
                    e.loseHp(o, 1, "xiantu5_cost");
                }
                ctx.getState().removeGlobalMark(B2P05Support.key(485) + "kill:" + o.getSeatId());
                return;
            }
            if (!B2P05Support.confirm(e, o, cur, "b2p5_xiantu", B2P05Support.anchor(ctx, o))) {
                return;
            }
            e.drawCards(o, 2);
            List<Card> give = new ArrayList<>();
            for (int i = 0; i < Math.min(2, o.getHand().size()); i++) {
                give.add(o.getHand().get(i));
            }
            if (e.giveCards(o, cur, give, "xiantu5_give") > 0) {
                ctx.getState().setGlobalMark(armed, 1);
                ctx.getState().removeGlobalMark(B2P05Support.key(485) + "kill:" + o.getSeatId());
            }
        }
    }

    /** 486 谮毁：出牌阶段限1次，杀或黑色非延时锦囊指定唯一目标时令他人交1牌并加入目标。 */
    public static final class ZenHuiSkill extends BaseGeneralSkill {
        public ZenHuiSkill() {
            super(486, "谮毁", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Card c = ctx.getCard();
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && c != null && (c.isSha() || (c.isBlack() && B2P04Support.isNormalTrick(c)))
                    && ctx.getTargetSeatIds().size() == 1
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 486);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != o.getSeatId()
                        && !ctx.getTargetSeatIds().contains(p.getSeatId())
                        && !e.isTargetProhibited(o, p, ctx.getCard(), true)) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty() || !B2P05Support.confirm(e, o, o, "b2p5_zenhui", ctx.getCard())) {
                return;
            }
            Player helper = B2P05Support.targetOrChoose(ctx, cands, "b2p5_zh_target", false);
            if (helper == null) {
                return;
            }
            String pick = B2P05Support.opt(e, helper.getSeatId(), "b2p5_zh_opt",
                    List.of("give", "extra"), B2P05Support.anchor(ctx, helper));
            List<Integer> ts = new ArrayList<>(ctx.getTargetSeatIds());
            if (!ts.contains(helper.getSeatId())) {
                ts.add(helper.getSeatId());
            }
            ctx.put("b2TargetSeatOverride", ts);
            if ("give".equals(pick) && !helper.getHand().isEmpty()) {
                B2P02Support.gainCardFrom(e, o, helper, helper.getHand().get(0), "zenhui5_give");
            }
        }
    }

    /** 487 骄矜：受男性伤害时可弃1装备令伤害-1。 */
    public static final class JiaoJinSkill extends BaseGeneralSkill {
        public JiaoJinSkill() {
            super(487, "骄矜", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P05Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId()
                    && d.getSource() != null && d.getSource().getGender() == 1
                    && o.getEquipmentCount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, ctx.getDamage().getSource(), "b2p5_jiaojin", ctx.getCard())) {
                return;
            }
            List<Card> eqs = new ArrayList<>();
            for (var en : o.getEquipmentSlots().values()) {
                eqs.add(en.getCard());
            }
            List<Card> drop = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_jj_cost", eqs, 1, 1);
            if (!drop.isEmpty() && B2P05Support.discard(e, o, drop.get(0), "jiaojin5_cost")) {
                ctx.getDamage().addAmount(-1);
            }
        }
    }

    /** 489 慎行：出牌阶段弃2牌摸1牌。 */
    public static final class ShenXingSkill extends BaseGeneralSkill {
        public ShenXingSkill() {
            super(489, "慎行", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_shenxing5".equals(ctx.getPurpose())
                    && B2P05Support.e(ctx).cardsInHandAndEquip(o).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            List<Card> pool = e.cardsInHandAndEquip(o);
            int n = Math.min(2, pool.size());
            List<Card> cost = B2P05Support.activeMaterials(ctx, pool, n, n, "b2p5_sx_cost");
            if (cost.size() < 2) {
                return;
            }
            for (Card c : cost) {
                B2P05Support.discard(e, o, c, "shenxing5_cost");
            }
            e.drawCards(o, 1);
        }
    }

    /** 490 秉壹：结束阶段展示所有手牌，颜色均同则令至多X名角色各摸1。 */
    public static final class BingYiSkill extends BaseGeneralSkill {
        public BingYiSkill() {
            super(490, "秉壹", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.END)
                    && !o.getHand().isEmpty() && sameColor(o.getHand());
        }

        private boolean sameColor(List<Card> hand) {
            boolean red = hand.get(0).isRed();
            for (Card c : hand) {
                if (c.isRed() != red && c.isBlack() == red) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, o, "b2p5_bingyi", o.getHand().get(0))) {
                return;
            }
            int x = Math.min(o.getHand().size(), B2P05Support.aliveAll(ctx.getState()).size());
            List<Integer> seats = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                seats.add(p.getSeatId());
            }
            List<Integer> chosen = B2P05Support.chooseSeats(e, o.getSeatId(), "b2p5_by_target",
                    seats, 1, Math.max(1, x));
            for (Integer sid : chosen) {
                Player p = ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead()) {
                    e.drawCards(p, 1);
                }
            }
        }
    }

    /** 491 渐营：出牌阶段内使用与上张牌点数或花色相同的牌时摸1。 */
    public static final class JianYingSkill extends BaseGeneralSkill {
        public JianYingSkill() {
            super(491, "渐营", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Card c = ctx.getCard();
            String k = B2P05Support.key(491) + "last:" + o.getSeatId();
            int cur = c.getNumber() * 10 + (c.getEffectiveSuit() == null ? 0 : c.getEffectiveSuit().ordinal());
            int last = ctx.getState().getGlobalMark(k);
            if (last != 0 && (last / 10 == c.getNumber()
                    || last % 10 == (c.getEffectiveSuit() == null ? 0 : c.getEffectiveSuit().ordinal()))) {
                B2P05Support.e(ctx).drawCards(o, 1);
            }
            ctx.getState().setGlobalMark(k, cur);
        }
    }

    /** 492 矢北：锁定，每名角色回合内第1次受伤回1体力，第X次（X>=2）受伤失1体力。 */
    public static final class ShiBeiSkill extends BaseGeneralSkill {
        public ShiBeiSkill() {
            super(492, "矢北", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P05Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            int turnId = cur == null ? 0 : ctx.getState().getRound() * 10 + cur.getSeatId();
            String k = B2P05Support.key(492) + "cnt:" + o.getSeatId() + ":" + turnId;
            int n = ctx.getState().getGlobalMark(k) + 1;
            ctx.getState().setGlobalMark(k, n);
            if (n == 1) {
                e.recoverHp(o, o, 1, "shibei5_heal");
            } else {
                e.loseHp(o, 1, "shibei5_lose");
            }
        }
    }
}
