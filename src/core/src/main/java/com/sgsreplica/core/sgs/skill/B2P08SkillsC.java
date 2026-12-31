package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P08 线上/逐鹿（cid 500–704，15 技能含 1 派生）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P08SkillsC {
    private B2P08SkillsC() {
    }

    /** 278 征南：每名角色限一次，其濒死时你回 1 血摸 1 张并获得武圣/当先/制蛮之一。 */
    public static final class ZhengNanSkill extends BaseGeneralSkill {
        private static final int[] GRANTS = {685, 1418, 1413};

        public ZhengNanSkill() {
            super(278, "征南", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            int dying = B2P08Support.dyingSeat(ctx);
            return B2P08Support.aliveOwner(ctx) && dying > 0
                    && B2P08Support.mark(ctx.getState(), B2P08Support.key(278) + "used:" + dying) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()) {
                return;
            }
            B2P08Support.addMark(st, B2P08Support.key(278) + "used:" + B2P08Support.dyingSeat(ctx), 1);
            if (!B2P08Support.confirm(e, o, ctx.getTarget(), "b2p8_zhengnan",
                    B2P08Support.anchor(ctx, o))) {
                return;
            }
            B2P08Support.safeHeal(e, o, 1);
            B2P08Support.safeDraw(e, o, 1);
            for (int sid : GRANTS) {
                if (!o.getActiveGeneralSkillIds().contains(sid)) {
                    e.getSkillEngine().grantGeneralSkill(o.getSeatId(), sid);
                    B2P08Support.addMark(st, B2P08Support.key(278) + "grant:" + sid, 1);
                    B2P08Support.hit(st, 278, o.getSeatId());
                    return;
                }
            }
            B2P08Support.safeDraw(e, o, 3);
            B2P08Support.addMark(st, B2P08Support.key(278) + "draw3:" + o.getSeatId(), 1);
            B2P08Support.hit(st, 278, o.getSeatId());
        }
    }

    /** 279 撷芳：锁定技，与其他角色的距离-X（X为场上女性角色数）。 */
    public static final class XieFangSkill extends BaseGeneralSkill {
        public XieFangSkill() {
            super(279, "撷芳", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            int females = 0;
            for (Player p : B2P08Support.aliveAll(ctx.getState())) {
                if (p.getGender() == 2) {
                    females++;
                }
            }
            ctx.addNumeric("distance", -females);
            B2P08Support.hit(ctx.getState(), 279, o.getSeatId());
        }
    }

    /** 298 芳魂：杀指定/成为目标后得梅影；可移去一枚发动龙胆并摸一张牌。 */
    public static final class FangHunSkill extends BaseGeneralSkill {
        public FangHunSkill() {
            super(298, "芳魂", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                return ctx.getCard() != null && ctx.getCard().isSha()
                        && ((ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId())
                        || (ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()));
            }
            return "sn_b2p2_fanghun8".equals(ctx.getPurpose())
                    && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(298) + "meiying:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            String k = B2P08Support.key(298) + "meiying:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                B2P08Support.addMark(st, k, 1);
                B2P08Support.hit(st, 298, o.getSeatId());
                return;
            }
            ctx.setFlag("handled", true);
            if (!B2P08Support.confirm(e, o, o, "b2p8_fanghun", B2P08Support.anchor(ctx, o))) {
                return;
            }
            B2P08Support.addMark(st, k, -1);
            e.getSkillEngine().grantGeneralSkillTimed(o.getSeatId(), 37,
                    SkillEngine.EXPIRY_TURN_END, o.getSeatId());
            B2P08Support.safeDraw(e, o, 1);
            B2P08Support.addMark(st, B2P08Support.key(298) + "use:" + o.getSeatId(), 1);
            B2P08Support.hit(st, 298, o.getSeatId());
        }
    }

    /** 299 扶汉：限定技，回合开始移去所有梅影摸等量牌，获得至多两个蜀势力技能。 */
    public static final class FuHanSkill extends BaseGeneralSkill {
        private static final int[] SHU_GRANTS = {31, 33, 35, 37, 38, 39};

        public FuHanSkill() {
            super(299, "扶汉", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_fuhan8".equals(ctx.getPurpose())
                    && !B2P08Support.limitedUsed(ctx.getState(), o.getSeatId(), 299)
                    && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(298) + "meiying:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            String k = B2P08Support.key(298) + "meiying:" + o.getSeatId();
            int n = (int) B2P08Support.mark(st, k);
            B2P08Support.removeMark(st, k);
            B2P08Support.markLimitedUsed(ctx, o, 299);
            B2P08Support.safeDraw(e, o, n);
            int granted = 0;
            for (int sid : SHU_GRANTS) {
                if (granted >= 2) {
                    break;
                }
                if (!o.getActiveGeneralSkillIds().contains(sid)) {
                    e.getSkillEngine().grantGeneralSkill(o.getSeatId(), sid);
                    granted++;
                }
            }
            boolean lowest = true;
            for (Player p : B2P08Support.aliveAll(st)) {
                if (p.getHp() < o.getHp()) {
                    lowest = false;
                    break;
                }
            }
            if (lowest) {
                B2P08Support.safeHeal(e, o, 1);
            }
            B2P08Support.addMark(st, B2P08Support.key(299) + "draw:" + o.getSeatId(), n);
            B2P08Support.addMark(st, B2P08Support.key(299) + "grant:" + o.getSeatId(), granted);
            B2P08Support.hit(st, 299, o.getSeatId());
        }
    }

    /** 383 武娘：使用或打出杀时，可获得一名其他角色一张牌并令其摸一张牌。 */
    public static final class WuNiangSkill extends BaseGeneralSkill {
        public WuNiangSkill() {
            super(383, "武娘", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_CARD_USE_OR_PLAY, TriggerTiming.CARD_TO_DISCARD);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isSha()
                    && !B2P08Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_wuniang", ctx.getCard())) {
                return;
            }
            Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                    "b2p8_wuniang", false);
            List<Card> tf = t == null ? List.of() : B2P08Support.handAndEquip(e, t);
            if (t == null || tf.isEmpty()) {
                return;
            }
            List<Card> pick = B2P08Support.chooseAny(e, o.getSeatId(), "b2p8_wuniang_pick", tf, 1, 1);
            Card c = pick.isEmpty() ? tf.get(0) : pick.get(0);
            if (B2P08Support.gainFrom(e, o, t, c, "b2p8_wuniang")) {
                B2P08Support.safeDraw(e, t, 1);
                if (B2P08Support.mark(st, B2P08Support.key(384) + "used:" + o.getSeatId()) > 0) {
                    for (Player p : B2P08Support.aliveAll(st)) {
                        if (p.getSeatId() == 500) {
                            B2P08Support.safeDraw(e, p, 1);
                            break;
                        }
                    }
                }
                B2P08Support.addMark(st, B2P08Support.key(383) + "gain:" + o.getSeatId(), 1);
                B2P08Support.hit(st, 383, o.getSeatId());
            }
        }
    }

    /** 384 许身：限定技，濒死时回复 1 点体力并获得镇南，关索不在场时可令他人替为关索摸三张牌。 */
    public static final class XuShenSkill extends BaseGeneralSkill {
        public XuShenSkill() {
            super(384, "许身", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId()
                    && !B2P08Support.limitedUsed(ctx.getState(), o.getSeatId(), 384);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_xushen", B2P08Support.anchor(ctx, o))) {
                return;
            }
            B2P08Support.markLimitedUsed(ctx, o, 384);
            B2P08Support.safeHeal(e, o, 1);
            e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 385);
            B2P08Support.addMark(st, B2P08Support.key(384) + "used:" + o.getSeatId(), 1);
            boolean guanSuo = false;
            for (Player p : B2P08Support.aliveAll(st)) {
                if (p.getSeatId() == 500) {
                    guanSuo = true;
                }
            }
            if (!guanSuo && B2P08Support.confirm(e, o, o, "b2p8_xushen_replace",
                    B2P08Support.anchor(ctx, o))) {
                Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                        "b2p8_xushen_replace", false);
                if (t != null) {
                    B2P08Support.safeDraw(e, t, 3);
                    B2P08Support.addMark(st, B2P08Support.key(384) + "replace:" + t.getSeatId(), 1);
                }
            }
            B2P08Support.hit(st, 384, o.getSeatId());
        }
    }

    /** 385 镇南（许身派生）：多目标普通锦囊指定目标后，可对一名其他角色造成 1 点伤害。 */
    public static final class ZhenNanSkill extends BaseGeneralSkill {
        public ZhenNanSkill() {
            super(385, "镇南", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getCard() != null
                    && B2P08Support.isNormalTrick(ctx.getCard())
                    && ctx.getTargetSeatIds().size() > 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_zhennan385", ctx.getCard())) {
                return;
            }
            Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                    "b2p8_zhennan385", false);
            if (t != null) {
                B2P08Support.safeDamage(e, t, o, 1, "normal", ctx.getCard());
                B2P08Support.hit(st, 385, o.getSeatId());
            }
        }
    }

    /** 826 凶镬：开局 3 暴戾；交标记给他人，伤害+1，其出牌阶段开始时触发一项负面效果。 */
    public static final class XiongHuoSkill extends BaseGeneralSkill {
        public XiongHuoSkill() {
            super(826, "凶镬", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.ACTIVE_SKILL,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.PHASE_START);
        }

        private static String k(Player p) {
            return B2P08Support.key(826) + "baoli:" + p.getSeatId();
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                        && "sn_b2p2_xionghu8".equals(ctx.getPurpose())
                        && B2P08Support.mark(ctx.getState(), k(o)) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getTarget() != null
                        && B2P08Support.mark(ctx.getState(), k(ctx.getTarget())) > 0;
            }
            return ctx.getPhase() == Phase.PLAY && ctx.getActor() != null
                    && B2P08Support.mark(ctx.getState(), k(ctx.getActor())) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                B2P08Support.addMark(st, k(o), 3);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
                Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                        "b2p8_xionghu", false);
                if (t != null) {
                    B2P08Support.addMark(st, k(o), -1);
                    B2P08Support.addMark(st, k(t), 1);
                    B2P08Support.addMark(st, B2P08Support.key(826) + "given:" + o.getSeatId(), 1);
                    B2P08Support.hit(st, 826, o.getSeatId());
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                return;
            }
            Player t = ctx.getActor();
            int pick = (st.getRound() + t.getSeatId() + B2P08Support.mark(st, k(t))) % 3;
            B2P08Support.addMark(st, k(t), -1);
            if (pick == 0) {
                B2P08Support.safeDamage(e, t, o, 1, "fire", null);
                B2P08Support.addMark(st, B2P08Support.key(826) + "fire:" + o.getSeatId(), 1);
            } else if (pick == 1) {
                B2P08Support.safeLoseHp(e, t, 1, "b2p8_xionghu");
                B2P08Support.addMark(st, B2P08Support.key(826) + "lose:" + o.getSeatId(), 1);
            } else {
                List<Card> tf = new ArrayList<>(t.getHand());
                for (int i = 0; i < 2 && !tf.isEmpty(); i++) {
                    Card c = tf.remove(Math.min(tf.size() - 1, (st.getRound() + i) % tf.size()));
                    if (B2P08Support.gainFrom(e, o, t, c, "b2p8_xionghu")) {
                        B2P08Support.addMark(st, B2P08Support.key(826) + "take:" + o.getSeatId(), 1);
                    }
                }
            }
            B2P08Support.hit(st, 826, o.getSeatId());
        }
    }

    /** 827 杀绝：锁定技，其他角色濒死时你获得一枚暴戾，若其体力<0则获得致其濒死的牌。 */
    public static final class ShaJueSkill extends BaseGeneralSkill {
        public ShaJueSkill() {
            super(827, "杀绝", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            return B2P08Support.aliveOwner(ctx) && t != null && t.getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            Player t = ctx.getTarget();
            B2P08Support.addMark(st, B2P08Support.key(826) + "baoli:" + o.getSeatId(), 1);
            if (t.getHp() < 0 && ctx.getCard() != null
                    && st.getDiscardPile().remove(ctx.getCard())) {
                o.getHand().add(ctx.getCard());
                e.getSkillEngine().notifyCardGained(o, List.of(ctx.getCard()), "b2p8_shajue");
                B2P08Support.addMark(st, B2P08Support.key(827) + "card:" + o.getSeatId(), 1);
            }
            B2P08Support.hit(st, 827, o.getSeatId());
        }
    }

    /** 392 凌人：每回合限一次猜目标手牌类型，猜对增伤/摸牌/获得奸雄行殇。 */
    public static final class LingRenSkill extends BaseGeneralSkill {
        public LingRenSkill() {
            super(392, "凌人", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx) || ctx.getCard() == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return B2P08Support.mark(ctx.getState(),
                        B2P08Support.key(392) + "bonus:" + ctx.getCard().getUid()) > 0;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && (ctx.getCard().isSha() || (ctx.getCard().isTrick()
                            && !B2P08Support.isEquip(ctx.getCard())))
                    && B2P08Support.tryOncePerTurn(ctx.getState(), o, 392);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount()
                        + (int) B2P08Support.mark(st,
                                B2P08Support.key(392) + "bonus:" + ctx.getCard().getUid()));
                return;
            }
            if (!B2P08Support.confirm(e, o, ctx.getTarget(), "b2p8_lingren", ctx.getCard())) {
                return;
            }
            Player t = ctx.getTarget();
            int correct = 0;
            if (t != null) {
                for (Card c : t.getHand()) {
                    if (B2P08Support.isBasic(c)) {
                        correct |= 1;
                    } else if (c.isTrick()) {
                        correct |= 2;
                    } else if (B2P08Support.isEquip(c)) {
                        correct |= 4;
                    }
                }
            }
            int bits = Integer.bitCount(correct);
            if (bits >= 1) {
                B2P08Support.addMark(st, B2P08Support.key(392) + "bonus:" + ctx.getCard().getUid(), 1);
            }
            if (bits >= 2) {
                B2P08Support.safeDraw(e, o, 2);
            }
            if (bits >= 3) {
                e.getSkillEngine().grantGeneralSkillTimed(o.getSeatId(), 717,
                        SkillEngine.EXPIRY_NEXT_TURN_START, o.getSeatId());
                e.getSkillEngine().grantGeneralSkillTimed(o.getSeatId(), 105,
                        SkillEngine.EXPIRY_NEXT_TURN_START, o.getSeatId());
            }
            B2P08Support.addMark(st, B2P08Support.key(392) + "correct:" + o.getSeatId(), bits);
            B2P08Support.hit(st, 392, o.getSeatId());
        }
    }

    /** 393 伏间：锁定技，准备/结束阶段随机观看手牌数非全场唯一最多的一名其他角色的手牌。 */
    public static final class FuJianSkill extends BaseGeneralSkill {
        public FuJianSkill() {
            super(393, "伏间", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx)
                    && ((ctx.getTiming() == TriggerTiming.PHASE_START
                            && ctx.getPhase() == Phase.PREPARE
                            && B2P08Support.ownTurn(ctx, o, Phase.PREPARE))
                    || (ctx.getTiming() == TriggerTiming.PHASE_END
                            && ctx.getPhase() == Phase.PLAY
                            && B2P08Support.ownTurn(ctx, o, Phase.PLAY)));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            int maxHand = 0;
            int maxCount = 0;
            for (Player p : B2P08Support.aliveAll(st)) {
                maxHand = Math.max(maxHand, p.getHand().size());
            }
            for (Player p : B2P08Support.aliveAll(st)) {
                if (p.getHand().size() == maxHand) {
                    maxCount++;
                }
            }
            for (Player p : B2P08Support.others(st, o, false)) {
                if (maxCount == 1 && p.getHand().size() == maxHand) {
                    continue;
                }
                B2P08Support.addMark(st, B2P08Support.key(393) + "view:" + p.getSeatId(), 1);
                B2P08Support.hit(st, 393, o.getSeatId());
                break;
            }
        }
    }

    /** 394 缮甲：出牌阶段开始摸三弃三，依据是否弃过基本/锦囊获得杀次数或距离效果。 */
    public static final class ShanJiaSkill extends BaseGeneralSkill {
        public ShanJiaSkill() {
            super(394, "缮甲", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_LIMIT, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PLAY && B2P08Support.ownTurn(ctx, o, Phase.PLAY);
            }
            String k = B2P08Support.key(394) + "round:" + ctx.getState().getRound();
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && B2P08Support.mark(ctx.getState(), k) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                if (B2P08Support.mark(st, B2P08Support.key(394) + "noBasic:" + st.getRound()) > 0) {
                    ctx.setFlag("unlimitedSha", true);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                if (B2P08Support.mark(st, B2P08Support.key(394) + "noTrick:" + st.getRound()) > 0) {
                    ctx.addNumeric("distance", -5);
                }
                return;
            }
            if (!B2P08Support.confirm(e, o, o, "b2p8_shanjia", B2P08Support.anchor(ctx, o))) {
                return;
            }
            B2P08Support.safeDraw(e, o, 3);
            int lost = (int) B2P08Support.mark(st, B2P08Support.key(394) + "equipLost:" + o.getSeatId());
            int discard = Math.max(0, 3 - lost);
            boolean basic = false, trick = false;
            List<Card> hand = new ArrayList<>(o.getHand());
            for (int i = 0; i < discard && i < hand.size(); i++) {
                Card c = hand.get(i);
                if (B2P08Support.discard(e, o, c, "b2p8_shanjia")) {
                    if (B2P08Support.isBasic(c)) {
                        basic = true;
                    }
                    if (c.isTrick()) {
                        trick = true;
                    }
                }
            }
            if (!basic) {
                B2P08Support.addMark(st, B2P08Support.key(394) + "noBasic:" + st.getRound(), 1);
            }
            if (!trick) {
                B2P08Support.addMark(st, B2P08Support.key(394) + "noTrick:" + st.getRound(), 1);
            }
            if (!basic && !trick) {
                Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                        "b2p8_shanjia", false);
                if (t != null) {
                    B2P08Support.virtualSha(e, o, t, "b2p8_shanjia");
                }
            }
            B2P08Support.addMark(st, B2P08Support.key(394) + "round:" + st.getRound(), 1);
            B2P08Support.hit(st, 394, o.getSeatId());
        }
    }

    /** 3503 法箓：失去手牌记录花色，三同色得其余三色各一张，三异色可令角色失去/回复体力。 */
    public static final class FaLu2Skill extends BaseGeneralSkill {
        public FaLu2Skill() {
            super(3503, "法箓", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            String k = B2P08Support.key(3503) + "rec:" + o.getSeatId() + ":";
            for (Card c : ctx.getCards()) {
                Suit s = B2P08Support.suit(c);
                if (s == Suit.UNKNOWN) {
                    continue;
                }
                int s1 = (int) B2P08Support.mark(st, k + "1");
                int s2 = (int) B2P08Support.mark(st, k + "2");
                int count = (int) B2P08Support.mark(st, k + "cnt") + 1;
                B2P08Support.removeMark(st, k + "1");
                B2P08Support.addMark(st, k + "1", s.getCode());
                B2P08Support.removeMark(st, k + "2");
                B2P08Support.addMark(st, k + "2", s1);
                B2P08Support.removeMark(st, k + "3");
                B2P08Support.addMark(st, k + "3", s2);
                B2P08Support.removeMark(st, k + "cnt");
                B2P08Support.addMark(st, k + "cnt", count);
                if (count < 3) {
                    continue;
                }
                int[] suits = {s.getCode(), s1, s2};
                for (int idx = 1; idx <= 3; idx++) {
                    B2P08Support.removeMark(st, k + idx);
                }
                B2P08Support.removeMark(st, k + "cnt");
                boolean same = suits[0] == suits[1] && suits[1] == suits[2];
                boolean distinct = suits[0] != suits[1] && suits[1] != suits[2]
                        && suits[0] != suits[2];
                if (same) {
                    B2P08Support.addMark(st, B2P08Support.key(3504) + "suit:" + o.getSeatId(),
                            s.getCode());
                    int gained = 0;
                    for (Suit want : Suit.values()) {
                        if (want == Suit.UNKNOWN || want == s) {
                            continue;
                        }
                        Suit finalSuit = want;
                        Card found = null;
                        for (Card dc : st.getDrawPile().snapshot()) {
                            if (B2P08Support.suit(dc) == finalSuit) {
                                found = dc;
                                break;
                            }
                        }
                        if (found != null && st.getDrawPile().removeCard(found)) {
                            o.getHand().add(found);
                            e.getSkillEngine().notifyCardGained(o, List.of(found), "b2p8_falu");
                            gained++;
                        }
                    }
                    B2P08Support.addMark(st, B2P08Support.key(3503) + "same:" + o.getSeatId(), gained);
                } else if (distinct) {
                    B2P08Support.addMark(st, B2P08Support.key(3504) + "extra:" + o.getSeatId(), 1);
                    Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                            "b2p8_falu", false);
                    if (t != null) {
                        B2P08Support.safeLoseHp(e, t, 1, "b2p8_falu");
                        B2P08Support.addMark(st, B2P08Support.key(3503) + "hurt:" + o.getSeatId(), 1);
                    }
                }
                B2P08Support.hit(st, 3503, o.getSeatId());
            }
        }
    }

    /** 3504 真仪：锁定技，记录法箓同花色适用无距离/不可响应，异花色增加点化观看数。 */
    public static final class ZhenYi2Skill extends BaseGeneralSkill {
        public ZhenYi2Skill() {
            super(3504, "真仪", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DISTANCE_CALC, TriggerTiming.TARGET_RESPONSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null
                    && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(3504) + "suit:" + o.getSeatId()) > 0
                    && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(3504) + "suit:" + o.getSeatId())
                            == B2P08Support.suit(ctx.getCard()).getCode();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                ctx.addNumeric("distance", -5);
            } else {
                ctx.setFlag("forbidResponse", true);
            }
            B2P08Support.hit(ctx.getState(), 3504, o.getSeatId());
        }
    }

    /** 3505 点化：准备/结束阶段观看堆顶 1+ 张牌，获得一张其余放回堆顶。 */
    public static final class DianHua2Skill extends BaseGeneralSkill {
        public DianHua2Skill() {
            super(3505, "点化", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && "sn_b2p2_dianhua8".equals(ctx.getPurpose())
                    && B2P08Support.tryOncePerTurn(ctx.getState(), o, 3505);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_dianhua", B2P08Support.anchor(ctx, o))) {
                return;
            }
            int extra = Math.min(4, (int) B2P08Support.mark(st,
                    B2P08Support.key(3504) + "extra:" + o.getSeatId()));
            List<Card> top = B2P08Support.peekTop(e, 1 + extra);
            if (top.isEmpty()) {
                return;
            }
            List<Card> picked = B2P08Support.chooseAny(e, o.getSeatId(), "b2p8_dianhua_pick",
                    top, 1, 1);
            Card pick = picked.isEmpty() ? top.get(0) : picked.get(0);
            st.getDrawPile().removeCard(pick);
            o.getHand().add(pick);
            e.getSkillEngine().notifyCardGained(o, List.of(pick), "b2p8_dianhua");
            st.getDrawPile().reorderTop(List.of(), new ArrayList<>(top.stream()
                    .filter(c -> c.getUid() != pick.getUid()).toList()));
            B2P08Support.addMark(st, B2P08Support.key(3505) + "view:" + o.getSeatId(), top.size());
            B2P08Support.hit(st, 3505, o.getSeatId());
        }
    }
}
