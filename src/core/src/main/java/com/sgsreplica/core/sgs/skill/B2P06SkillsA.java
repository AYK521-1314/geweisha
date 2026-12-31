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
import java.util.Set;

/** B2-P06 前半（cid 1150–1159，16 技能）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P06SkillsA {
    private B2P06SkillsA() {
    }

    /** 1942 卜筮：准备阶段为四花色分配四项效果（黑桃无次数、红桃摸1、梅花弃1防、方块结束获得）。 */
    public static final class BuShiSkill extends BaseGeneralSkill {
        public BuShiSkill() {
            super(1942, "卜筮", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_LIMIT,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PREPARE
                        && B2P06Support.ownTurn(ctx, o, Phase.PREPARE);
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().getEffectiveSuit() == Suit.HEART;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId()
                        && d.getSourceCard() != null && d.getSourceCard().getEffectiveSuit() == Suit.CLUB;
            }
            return ctx.getTiming() == TriggerTiming.PHASE_END && B2P06Support.ownTurn(ctx, o, Phase.PLAY);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (B2P06Support.confirm(e, o, o, "b2p6_bushi", B2P06Support.anchor(ctx, o))) {
                    B2P06Support.addMark(st, B2P06Support.key(1942) + "assigned:" + o.getSeatId(), 1);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                if (B2P06Support.mark(st, B2P06Support.key(1942) + "assigned:" + o.getSeatId()) > 0) {
                    ctx.setFlag("unlimitedSha", true);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                if (B2P06Support.mark(st, B2P06Support.key(1942) + "assigned:" + o.getSeatId()) > 0) {
                    e.drawCards(o, 1);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                if (!o.getHand().isEmpty()
                        && B2P06Support.confirm(e, o, o, "b2p6_bushi_neg", ctx.getDamage().getSourceCard())) {
                    B2P06Support.discard(e, o, o.getHand().get(0), "bushi6_neg");
                    ctx.setFlag("prohibited", true);
                }
                return;
            }
            if (B2P06Support.mark(st, B2P06Support.key(1942) + "assigned:" + o.getSeatId()) > 0) {
                e.drawCards(o, 1);
                B2P06Support.removeMark(st, B2P06Support.key(1942) + "assigned:" + o.getSeatId());
            }
        }
    }

    /** 1943 忠壮：锁定技，使用【杀】造成伤害时攻击范围>3 伤害+1，<3 最多为 1。 */
    public static final class ZhongZhuangSkill extends BaseGeneralSkill {
        public ZhongZhuangSkill() {
            super(1943, "忠壮", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            DamageContext d = ctx.getDamage();
            return B2P06Support.aliveOwner(ctx) && d != null && d.getSource() != null
                    && d.getSource().getSeatId() == ownerOf(ctx).getSeatId()
                    && d.getSourceCard() != null && d.getSourceCard().isSha();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            int range = o.getAttackRange();
            if (range > 3) {
                d.setAmount(d.getAmount() + 1);
            } else if (range < 3 && d.getAmount() > 1) {
                d.setAmount(1);
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(1943) + "trigger", 1);
        }
    }

    /** 1944 联对：上一张牌使用者非自己时自己使用牌可令其摸2；上一张为自己时他人使用牌可令自己摸2。 */
    public static final class LianDuiSkill extends BaseGeneralSkill {
        public LianDuiSkill() {
            super(1944, "联对", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P06Support.aliveOwner(ctx) && ctx.getActor() != null && ctx.getCard() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(1944) + "lastUser";
            int last = B2P06Support.mark(st, k);
            int actor = ctx.getActor().getSeatId();
            if (actor == o.getSeatId() && last > 0 && last != o.getSeatId()) {
                Player prev = st.getSeatById(last);
                if (prev != null && !prev.isDead()
                        && B2P06Support.confirm(e, o, prev, "b2p6_liandui_self", ctx.getCard())) {
                    e.drawCards(prev, 2);
                    B2P06Support.addMark(st, B2P06Support.key(1944) + "draw", 2);
                }
            } else if (actor != o.getSeatId() && last == o.getSeatId()) {
                if (B2P06Support.confirm(e, o, ctx.getActor(), "b2p6_liandui_other", ctx.getCard())) {
                    e.drawCards(o, 2);
                    B2P06Support.addMark(st, B2P06Support.key(1944) + "draw", 2);
                }
            }
            st.setGlobalMark(k, actor);
        }
    }

    /** 1945 别君：本回合未收到他人交牌时第一次受伤可翻面并防止此伤害。 */
    public static final class BieJunSkill extends BaseGeneralSkill {
        public BieJunSkill() {
            super(1945, "别君", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.CARD_GIVE, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_GIVE) {
                return ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return true;
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String got = B2P06Support.key(1945) + "got:" + o.getSeatId();
            String used = B2P06Support.key(1945) + "used:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P06Support.removeMark(st, got);
                B2P06Support.removeMark(st, used);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_GIVE) {
                B2P06Support.addMark(st, got, 1);
                return;
            }
            if (B2P06Support.mark(st, got) == 0 && B2P06Support.mark(st, used) == 0
                    && B2P06Support.confirm(e, o, o, "b2p6_biejun", B2P06Support.anchor(ctx, o))) {
                e.flipPlayer(o, "biejun6");
                B2P06Support.addMark(st, used, 1);
                ctx.setFlag("prohibited", true);
            }
        }
    }

    /** 1961 寇旌：出牌阶段限一次，以一张手牌视为不计次数的【杀】指定目标。 */
    public static final class KouJingSkill extends BaseGeneralSkill {
        public KouJingSkill() {
            super(1961, "寇旌", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P06Support.mark(ctx.getState(), B2P06Support.key(1961) + "flag:" + o.getSeatId()) > 0;
            }
            return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_koujing6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 1961)
                    && !o.getHand().isEmpty()
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedSha", true);
                return;
            }
            GameEngine e = B2P06Support.e(ctx);
            List<Player> others = B2P06Support.others(ctx.getState(), o, false);
            Player t = B2P06Support.targetOrChoose(ctx, others, "b2p6_koujing_target", true);
            if (t == null) {
                return;
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(1961) + "flag:" + o.getSeatId(), 1);
            B2P06Support.virtualSha(e, o, t, "koujing6");
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(1961) + "flag:" + o.getSeatId(), -1);
        }
    }

    /** 1976 三顾：结束阶段框定至多三张牌给目标下回合前 X 张使用牌转化。 */
    public static final class SanGuSkill extends BaseGeneralSkill {
        public SanGuSkill() {
            super(1976, "三顾", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.CARD_USE_DECLARED, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                        && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return B2P06Support.mark(ctx.getState(), B2P06Support.key(1976) + "left") > 0
                        && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == B2P06Support.mark(ctx.getState(),
                        B2P06Support.key(1976) + "target");
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getSourceCard() != null
                    && B2P06Support.mark(ctx.getState(),
                    B2P06Support.key(1976) + "card:" + d.getSourceCard().getUid()) > 0
                    && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                if (B2P06Support.confirm(e, o, o, "b2p6_sangu", B2P06Support.anchor(ctx, o))) {
                    Player t = B2P06Support.targetOrChoose(ctx,
                            B2P06Support.others(st, o, false), "b2p6_sangu_target", false);
                    if (t != null) {
                        int n = Math.min(3, Math.max(1, o.getTurnUsedCardCount()));
                        B2P06Support.addMark(st, B2P06Support.key(1976) + "target",
                                t.getSeatId() - B2P06Support.mark(st, B2P06Support.key(1976) + "target"));
                        B2P06Support.addMark(st, B2P06Support.key(1976) + "left", n);
                        B2P06Support.addMark(st, B2P06Support.key(1976) + "done", 1);
                    }
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                if (B2P06Support.mark(st, B2P06Support.key(1976) + "left") > 0) {
                    B2P06Support.addMark(st, B2P06Support.key(1976) + "left", -1);
                    B2P06Support.addMark(st, B2P06Support.key(1976) + "card:" + ctx.getCard().getUid(), 1);
                }
                return;
            }
            ctx.setFlag("prohibited", true);
        }
    }

    /** 1977 轶祖：锁定技，每回合限一次，成为【杀】或【决斗】目标后体力不大于使用者则回复1。 */
    public static final class YiZuSkill extends BaseGeneralSkill {
        public YiZuSkill() {
            super(1977, "轶祖", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getActor() != null && ctx.getCard() != null
                    && (ctx.getCard().isSha() || ctx.getCard().getName().contains("决斗"))
                    && o.getHp() <= ctx.getActor().getHp()
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 1977);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            B2P06Support.e(ctx).healPlayer(o, 1);
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(1977) + "heal", 1);
        }
    }

    /** 2384 叠嶂：转换技，多使用一张杀；阳被抵消后弃1视为用杀，阴抵消后摸1视为用杀。 */
    public static final class DieZhangSkill extends BaseGeneralSkill {
        public DieZhangSkill() {
            super(2384, "叠嶂", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.CARD_DODGED, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)
                    || B2P06Support.mark(ctx.getState(), B2P06Support.key(2385) + "lost:" + o.getSeatId()) > 0) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId();
            }
            return ctx.getTiming() == TriggerTiming.CARD_DODGED && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String yang = B2P06Support.key(2384) + "yang:" + o.getSeatId();
            String used = B2P06Support.key(2384) + "used:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P06Support.removeMark(st, used);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedSha", true);
                return;
            }
            if (B2P06Support.mark(st, used) > 0 || ctx.getTarget() == null || ctx.getTarget().isDead()) {
                return;
            }
            B2P06Support.addMark(st, used, 1);
            if (B2P06Support.mark(st, yang) == 0) {
                if (!o.getHand().isEmpty()) {
                    B2P06Support.discard(e, o, o.getHand().get(0), "diezhang6_yang");
                    B2P06Support.virtualSha(e, o, ctx.getTarget(), "diezhang6_yang");
                    B2P06Support.addMark(st, yang, 1);
                }
            } else {
                e.drawCards(o, 1);
                B2P06Support.virtualSha(e, o, ctx.getTarget(), "diezhang6_yin");
                B2P06Support.addMark(st, yang, -1);
            }
        }
    }

    /** 2385 断腕：限定技，濒死时将体力回复至 2 并失去叠嶂效果。 */
    public static final class DuanWanSkill extends BaseGeneralSkill {
        public DuanWanSkill() {
            super(2385, "断腕", EnumSet.of(SkillTag.LIMITED, SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && o.getSeatId() == B2P06Support.dyingSeat(ctx)
                    && !B2P06Support.limitedUsed(ctx.getState(), o.getSeatId(), 2385)
                    && o.getHp() < 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            e.healPlayer(o, Math.max(0, 2 - o.getHp()));
            B2P06Support.markLimitedUsed(ctx, o, 2385);
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(2385) + "lost:" + o.getSeatId(), 1);
        }
    }

    /** 2386 独往：锁定技，游戏开始置五张非杀为“刺”，有刺时互相距离 +1。 */
    public static final class DuWangSkill extends BaseGeneralSkill {
        public DuWangSkill() {
            super(2386, "独往", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.GAME_START
                    || (ctx.getTiming() == TriggerTiming.DISTANCE_CALC
                    && !B2P06Support.outsideOf(o, 2386).isEmpty());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                List<Card> deck = st.getDrawPile().snapshot();
                List<Card> thorns = new ArrayList<>();
                for (int i = 0; i < deck.size() && thorns.size() < 5; i++) {
                    Card c = deck.get(i);
                    if (!c.isSha()) {
                        thorns.add(c);
                    }
                }
                for (Card c : thorns) {
                    st.getDrawPile().removeCard(c);
                    B2P06Support.putOutside(o, 2386, c);
                }
                B2P06Support.addMark(st, B2P06Support.key(2386) + "init", thorns.size());
                return;
            }
            ctx.addNumeric("distance", 1);
        }
    }

    /** 2387 刺北：杀造成伤害后可与“刺”交换并弃一名角色一张牌；刺全为杀时获得全部刺。 */
    public static final class CiBeiSkill extends BaseGeneralSkill {
        public CiBeiSkill() {
            super(2387, "刺北", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return !B2P06Support.outsideOf(o, 2386).isEmpty();
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                    && d.getSourceCard() != null && d.getSourceCard().isSha()
                    && !B2P06Support.outsideOf(o, 2386).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            List<Card> thorns = B2P06Support.outsideOf(o, 2386);
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                boolean allSha = true;
                for (Card c : thorns) {
                    if (!c.isSha()) {
                        allSha = false;
                        break;
                    }
                }
                if (allSha) {
                    for (Card c : new ArrayList<>(thorns)) {
                        B2P06Support.removeOutside(o, 2386, c);
                        o.getHand().add(c);
                    }
                    B2P06Support.addMark(ctx.getState(), B2P06Support.key(2387) + "gain", 1);
                }
                return;
            }
            if (B2P06Support.confirm(e, o, o, "b2p6_cibei", ctx.getDamage().getSourceCard())) {
                List<Player> others = B2P06Support.others(ctx.getState(), o, true);
                if (!others.isEmpty()) {
                    Player t = others.get(0);
                    Card drop = B2P06Support.firstHand(t);
                    if (drop != null) {
                        B2P06Support.discardAny(e, t, drop, "cibei6");
                        B2P06Support.addMark(ctx.getState(), B2P06Support.key(2387) + "discard", 1);
                    }
                }
            }
        }
    }

    /** 2541 数荐：出牌阶段限三次，交一张牌并令对方摸牌/弃牌或视为使用过河拆桥，数字逐次 -1。 */
    public static final class ShuJianSkill extends BaseGeneralSkill {
        public ShuJianSkill() {
            super(2541, "数荐", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_shujian6".equals(ctx.getPurpose())
                    && B2P06Support.mark(ctx.getState(), B2P06Support.key(2541) + "n:" + o.getSeatId()) < 3
                    && !o.getHand().isEmpty()
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String nk = B2P06Support.key(2541) + "n:" + o.getSeatId();
            int n = B2P06Support.mark(st, nk);
            Player t = B2P06Support.targetOrChoose(ctx, B2P06Support.others(st, o, false),
                    "b2p6_shujian_target", false);
            if (t == null) {
                return;
            }
            List<Card> mats = B2P06Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    1, 1, "b2p6_shujian_cost");
            if (mats.isEmpty()) {
                return;
            }
            B2P06Support.give(e, o, t, mats.get(0), "shujian6_give");
            String pick = B2P06Support.opt(e, t.getSeatId(), "shujian6_opt", List.of("draw", "dismantle"),
                    B2P06Support.anchor(ctx, t));
            int num = 3 - n;
            if ("dismantle".equals(pick)) {
                for (int i = 0; i < Math.max(1, num - 1) && !t.getHand().isEmpty(); i++) {
                    B2P06Support.discardAny(e, t, t.getHand().get(0), "shujian6_dismantle");
                }
                B2P06Support.addMark(st, B2P06Support.key(2541) + "disable:" + o.getSeatId(), 1);
            } else {
                e.drawCards(o, num);
                int drop = Math.max(0, num - 1);
                for (int i = 0; i < drop && !o.getHand().isEmpty(); i++) {
                    B2P06Support.discard(e, o, o.getHand().get(0), "shujian6_drop");
                }
            }
            B2P06Support.addMark(st, nk, 1);
        }
    }

    /** 2546 识命：每轮限一次，摸牌阶段观看牌堆顶三张并可置一张于底，当前角色可自伤1从底摸3。 */
    public static final class ShiMingSkill extends BaseGeneralSkill {
        public ShiMingSkill() {
            super(2546, "识命", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_DRAW_START, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.TURN_END
                    || (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START
                    && B2P06Support.mark(ctx.getState(), B2P06Support.key(2546) + "reset:" + o.getSeatId()) == 0
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2546));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                if (B2P06Support.mark(st, B2P06Support.key(2547) + "reset:" + o.getSeatId()) > 0) {
                    B2P06Support.removeMark(st, B2P06Support.key(2547) + "reset:" + o.getSeatId());
                }
                return;
            }
            if (B2P06Support.confirm(e, o, o, "b2p6_shiming", B2P06Support.anchor(ctx, o))) {
                List<Card> top = B2P06Support.peekTop(e, 3);
                if (!top.isEmpty()) {
                    B2P06Support.toBottom(st, top.get(0));
                    st.getDrawPile().removeCard(top.get(0));
                }
                B2P06Support.addMark(st, B2P06Support.key(2546) + "used", 1);
            }
        }
    }

    /** 2547 将息：回合结束时若一号位本回合未受伤/曾濒死，重置识命并摸1；全场未受伤各摸1。 */
    public static final class JiangXiSkill extends BaseGeneralSkill {
        public JiangXiSkill() {
            super(2547, "将息", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_END, TriggerTiming.DAMAGE_AFTER, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P06Support.aliveOwner(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER
                    || ctx.getTiming() == TriggerTiming.DYING) {
                B2P06Support.addMark(st, B2P06Support.key(2547) + "dmg", 1);
                return;
            }
            int dmg = B2P06Support.mark(st, B2P06Support.key(2547) + "dmg");
            if (dmg == 0 && B2P06Support.confirm(e, o, o, "b2p6_jiangxi", B2P06Support.anchor(ctx, o))) {
                B2P06Support.addMark(st, B2P06Support.key(2547) + "reset:" + o.getSeatId(), 1);
                e.drawCards(o, 1);
                B2P06Support.addMark(st, B2P06Support.key(2547) + "draw", 1);
            }
            B2P06Support.removeMark(st, B2P06Support.key(2547) + "dmg");
        }
    }

    /** 2553 伉厉：造成或受到伤害后摸两张，下次造成伤害时弃置这些牌。 */
    public static final class KangLiSkill extends BaseGeneralSkill {
        public KangLiSkill() {
            super(2553, "伉厉", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            if (!B2P06Support.aliveOwner(ctx) || d == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                        && B2P06Support.mark(ctx.getState(), B2P06Support.key(2553) + "pending:" + o.getSeatId()) > 0;
            }
            return d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId()
                    || d.getSource() != null && d.getSource().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String pk = B2P06Support.key(2553) + "pending:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                B2P06Support.removeMark(st, pk);
                for (int i = 0; i < 2 && !o.getHand().isEmpty(); i++) {
                    B2P06Support.discard(e, o, o.getHand().get(0), "kangli6_cost");
                }
                return;
            }
            if (B2P06Support.confirm(e, o, o, "b2p6_kangli", B2P06Support.anchor(ctx, o))) {
                e.drawCards(o, 2);
                B2P06Support.addMark(st, pk, 2);
            }
        }
    }

    /** 2552 擎北：每轮开始选择花色，本轮禁用所选花色且使用手牌后摸对应张数。 */
    public static final class QingBeiSkill extends BaseGeneralSkill {
        private static final Set<SkillEngine> GUARD = java.util.Collections.synchronizedSet(
                java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

        public QingBeiSkill() {
            super(2552, "擎北", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_USE_DECLARED, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P06Support.mark(ctx.getState(), B2P06Support.key(2552) + "suits:" + o.getSeatId()) > 0;
            }
            return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_qingbei6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2552);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            SkillEngine se = e.getSkillEngine();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P06Support.removeMark(st, B2P06Support.key(2552) + "suits:" + o.getSeatId());
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                int n = B2P06Support.mark(st, B2P06Support.key(2552) + "suits:" + o.getSeatId());
                if (n > 0) {
                    e.drawCards(o, n);
                }
                return;
            }
            ctx.setFlag("handled", true);
            synchronized (GUARD) {
                if (GUARD.contains(se)) {
                    return;
                }
                GUARD.add(se);
            }
            se.addDeclaredPlayGuard((eng, actor, card, mats, stage) -> {
                if (actor == null || card == null || eng.getState() == null) {
                    return true;
                }
                int n = eng.getState().getGlobalMark(B2P06Support.key(2552) + "suits:" + actor.getSeatId());
                if (n <= 0 || !"play".equals(stage)) {
                    return true;
                }
                int idx = card.getEffectiveSuit().ordinal() + 1;
                return (n & (1 << idx)) == 0;
            });
            B2P06Support.addMark(st, B2P06Support.key(2552) + "suits:" + o.getSeatId(), 1);
        }
    }
}
