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

/** B2-P08 末段（cid 705–50601，19 个未上线/体验口径技能）实现，全部经 SkillEngine 钩子与可观测标记落地。 */
public final class B2P08SkillsD {
    private B2P08SkillsD() {
    }

    /** 3500 法箓（一号）：开局获四花色标记，成为牌目标或牌弃置时记录未见花色。 */
    public static final class FaLu1Skill extends BaseGeneralSkill {
        public FaLu1Skill() {
            super(3500, "法箓", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.CARD_TARGETING, TriggerTiming.CARD_TO_DISCARD);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.GAME_START
                    || (ctx.getTiming() == TriggerTiming.CARD_TO_DISCARD
                        && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId())
                    || (ctx.getTiming() == TriggerTiming.CARD_TARGETING
                        && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P08Support.key(3500) + "suit:" + o.getSeatId() + ":";
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                for (Suit s : List.of(Suit.HEART, Suit.DIAMOND, Suit.SPADE, Suit.CLUB)) {
                    B2P08Support.addMark(st, k + s.getCode(), 1);
                }
            } else if (ctx.getCard() != null && B2P08Support.suit(ctx.getCard()) != Suit.UNKNOWN) {
                B2P08Support.removeMark(st, k + B2P08Support.suit(ctx.getCard()).getCode());
            }
            B2P08Support.hit(st, 3500, o.getSeatId());
        }
    }

    /** 3501 真仪（一号）：回合内首张非装备牌指定目标后，移去花色标记获得对应效果。 */
    public static final class ZhenYi1Skill extends BaseGeneralSkill {
        public ZhenYi1Skill() {
            super(3501, "真仪", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null && ctx.getCard() != null
                    && !B2P08Support.isEquip(ctx.getCard())
                    && B2P08Support.mark(ctx.getState(), B2P08Support.key(3501) + "first:"
                            + ctx.getActor().getSeatId() + ":" + ctx.getState().getRound()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            B2P08Support.addMark(st, B2P08Support.key(3501) + "first:"
                    + ctx.getActor().getSeatId() + ":" + st.getRound(), 1);
            int code = B2P08Support.suit(ctx.getCard()).getCode();
            String sk = B2P08Support.key(3500) + "suit:" + o.getSeatId() + ":" + code;
            if (B2P08Support.mark(st, sk) == 0
                    || !B2P08Support.confirm(e, o, o, "b2p8_zhenyi1", ctx.getCard())) {
                return;
            }
            B2P08Support.removeMark(st, sk);
            if (code == Suit.HEART.getCode()) {
                B2P08Support.addMark(st, B2P08Support.key(3501) + "target:" + o.getSeatId(), 1);
            } else if (code == Suit.DIAMOND.getCode()) {
                B2P08Support.addMark(st, B2P08Support.key(3501) + "dmg:" + ctx.getCard().getUid(), 1);
            } else if (code == Suit.SPADE.getCode()) {
                B2P08Support.safeDraw(e, o, 1);
            } else {
                B2P08Support.addMark(st, B2P08Support.key(3501) + "repeat:" + o.getSeatId(), 1);
            }
            B2P08Support.hit(st, 3501, o.getSeatId());
        }
    }

    /** 3502 点化（一号）：准备/结束阶段观看堆顶 4 张牌，获得与记录花色相同的一张。 */
    public static final class DianHua1Skill extends BaseGeneralSkill {
        public DianHua1Skill() {
            super(3502, "点化", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && "sn_b2p2_dianhua705".equals(ctx.getPurpose())
                    && B2P08Support.tryOncePerTurn(ctx.getState(), o, 3502);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            List<Card> top = B2P08Support.peekTop(e, 4);
            if (top.isEmpty()) {
                return;
            }
            List<Card> matching = new ArrayList<>();
            for (Card c : top) {
                if (B2P08Support.mark(st, B2P08Support.key(3500) + "suit:" + o.getSeatId()
                        + ":" + B2P08Support.suit(c).getCode()) > 0) {
                    matching.add(c);
                }
            }
            Card pick = matching.isEmpty() ? top.get(0) : matching.get(0);
            st.getDrawPile().removeCard(pick);
            o.getHand().add(pick);
            e.getSkillEngine().notifyCardGained(o, List.of(pick), "b2p8_dianhua1");
            st.getDrawPile().reorderTop(List.of(), new ArrayList<>(top.stream()
                    .filter(c -> c.getUid() != pick.getUid()).toList()));
            B2P08Support.addMark(st, B2P08Support.key(3502) + "gain:" + o.getSeatId(), 1);
            B2P08Support.hit(st, 3502, o.getSeatId());
        }
    }

    /** 3975 舞槊：杀指定/成为目标后调整使用者攻击范围，按 1/2/3/4/>3 档结算效果。 */
    public static final class WuShuoSkill extends BaseGeneralSkill {
        public WuShuoSkill() {
            super(3975, "舞槊", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && B2P08Support.mark(ctx.getState(), B2P08Support.key(3975) + "off:"
                            + o.getSeatId() + ":" + ctx.getState().getRound()) == 0
                    && ((ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId())
                        || (ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_wushuo", ctx.getCard())) {
                return;
            }
            String delta = B2P08Support.opt(e, o.getSeatId(), "b2p8_wushuo_opt",
                    List.of("plus1", "minus1"), ctx.getCard());
            int range = 1 + (int) B2P08Support.mark(st, B2P08Support.key(3975)
                    + "range:" + o.getSeatId()) + ("plus1".equals(delta) ? 1 : -1);
            B2P08Support.addMark(st, B2P08Support.key(3975) + "range:" + o.getSeatId(),
                    "plus1".equals(delta) ? 1 : -1);
            B2P08Support.addMark(st, B2P08Support.key(3975) + "off:"
                    + o.getSeatId() + ":" + st.getRound(), 1);
            if (range < 1) {
                B2P08Support.safeHeal(e, o, 1);
                B2P08Support.addMark(st, B2P08Support.key(3975) + "off:"
                        + o.getSeatId() + ":" + st.getRound(), 2);
            } else if (range == 1) {
                B2P08Support.safeDraw(e, o, 2);
            } else if (range == 2) {
                B2P08Support.addMark(st, B2P08Support.key(3975) + "extraSha:" + o.getSeatId(), 1);
            } else if (range == 3) {
                B2P08Support.addMark(st, B2P08Support.key(3975) + "move:" + o.getSeatId(), 1);
            } else {
                Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                        "b2p8_wushuo_fire", false);
                if (t != null) {
                    B2P08Support.safeDamage(e, t, o, 1, "fire", ctx.getCard());
                }
                B2P08Support.addMark(st, B2P08Support.key(3975) + "off:"
                        + o.getSeatId() + ":" + st.getRound(), 2);
            }
            B2P08Support.hit(st, 3975, o.getSeatId());
        }
    }

    /** 3976 和鸣：开局选男性，舞槊后每轮一次同攻击范围时双方摸 2 张并触发对应档效果。 */
    public static final class HeMingSkill extends BaseGeneralSkill {
        public HeMingSkill() {
            super(3976, "和鸣", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.CARD_SETTLED);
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
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && B2P08Support.mark(ctx.getState(), B2P08Support.key(3975) + "off:"
                            + o.getSeatId() + ":" + ctx.getState().getRound()) > 0
                    && B2P08Support.mark(ctx.getState(), B2P08Support.key(3976) + "round:"
                            + o.getSeatId() + ":" + ctx.getState().getRound()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            String mk = B2P08Support.key(3976) + "mate:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                List<Player> males = new ArrayList<>();
                for (Player p : B2P08Support.aliveAll(st)) {
                    if (p.getGender() == 1 && p.getSeatId() != o.getSeatId()) {
                        males.add(p);
                    }
                }
                if (!males.isEmpty()) {
                    B2P08Support.addMark(st, mk, males.get(0).getSeatId());
                }
                return;
            }
            int mateSeat = (int) B2P08Support.mark(st, mk);
            Player mate = mateSeat > 0 ? st.getSeatById(mateSeat) : null;
            if (mate == null || mate.isDead()
                    || B2P08Support.equipCount(mate) != B2P08Support.equipCount(o)) {
                return;
            }
            B2P08Support.safeDraw(e, o, 2);
            B2P08Support.safeDraw(e, mate, 2);
            B2P08Support.addMark(st, B2P08Support.key(3976) + "round:"
                    + o.getSeatId() + ":" + st.getRound(), 1);
            B2P08Support.hit(st, 3976, o.getSeatId());
        }
    }

    /** 3834 技一（体验二号）：使用手牌后无杀则视为对未受伤角色使用杀，结束阶段其可反击。 */
    public static final class JiOne1742Skill extends BaseGeneralSkill {
        public JiOne1742Skill() {
            super(3834, "技一", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_SETTLED, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_SETTLED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().getMaterialUids().isEmpty()
                        && B2P08Support.findHand(o, Card::isSha) == null
                        && B2P08Support.mark(ctx.getState(), B2P08Support.key(3834)
                                + "turn:" + ctx.getState().getRound()) == 0;
            }
            return ctx.getPhase() == Phase.PLAY && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && B2P08Support.mark(ctx.getState(), B2P08Support.key(3834)
                            + "counter:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                Player counter = null;
                for (Player p : B2P08Support.aliveAll(st)) {
                    if (B2P08Support.mark(st, B2P08Support.key(3834)
                            + "counter:" + p.getSeatId()) > 0) {
                        counter = p;
                    }
                    B2P08Support.removeMark(st, B2P08Support.key(3834) + "counter:" + p.getSeatId());
                }
                if (counter != null && B2P08Support.virtualSha(e, counter, o, "b2p8_ji1_counter")) {
                    B2P08Support.addMark(st, B2P08Support.key(3834) + "countered:" + o.getSeatId(), 1);
                }
                return;
            }
            B2P08Support.addMark(st, B2P08Support.key(3834) + "turn:" + st.getRound(), 1);
            if (!B2P08Support.confirm(e, o, o, "b2p8_ji1_1742", ctx.getCard())) {
                return;
            }
            Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                    "b2p8_ji1_1742", false);
            if (t != null && B2P08Support.virtualSha(e, o, t, "b2p8_ji1_1742")) {
                B2P08Support.addMark(st, B2P08Support.key(3834) + "counter:" + t.getSeatId(), 1);
                B2P08Support.hit(st, 3834, o.getSeatId());
            }
        }
    }

    /** 3835 技二（体验二号）：受伤后摸三弃杀；造成伤害时弃杀增伤。 */
    public static final class JiTwo1742Skill extends BaseGeneralSkill {
        public JiTwo1742Skill() {
            super(3835, "技二", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getDamage() != null
                    && ((ctx.getTiming() == TriggerTiming.DAMAGE_AFTER
                            && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId())
                        || (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE
                            && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                            && B2P08Support.findHand(o, Card::isSha) != null));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                B2P08Support.safeDraw(e, o, 3);
                int n = 0;
                for (Card c : new ArrayList<>(o.getHand())) {
                    if (c.isSha() && B2P08Support.discard(e, o, c, "b2p8_ji2_1742")) {
                        n++;
                    }
                }
                B2P08Support.addMark(st, B2P08Support.key(3835) + "discard:" + o.getSeatId(), n);
            } else if (B2P08Support.confirm(e, o, ctx.getTarget(), "b2p8_ji2_boost", ctx.getCard())) {
                Card sha = B2P08Support.findHand(o, Card::isSha);
                if (sha != null && B2P08Support.discard(e, o, sha, "b2p8_ji2_boost")) {
                    ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                    B2P08Support.addMark(st, B2P08Support.key(3835) + "boost:" + o.getSeatId(), 1);
                }
            }
            B2P08Support.hit(st, 3835, o.getSeatId());
        }
    }

    /** 3966 技一（体验三号）：回合开始或受伤后弃一牌，置两张南蛮入装备区（外挂表示）。 */
    public static final class JiOne2239Skill extends BaseGeneralSkill {
        public JiOne2239Skill() {
            super(3966, "技一", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.PHASE_START
                    ? ctx.getPhase() == Phase.PLAY && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    : ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!o.getHand().isEmpty()
                    && !B2P08Support.confirm(e, o, o, "b2p8_ji1_2239", B2P08Support.anchor(ctx, o))) {
                return;
            }
            if (!o.getHand().isEmpty()) {
                B2P08Support.discard(e, o, o.getHand().get(0), "b2p8_ji1_2239");
            }
            int put = 0;
            for (int i = 0; i < 2; i++) {
                Card found = null;
                for (Card dc : st.getDiscardPile()) {
                    if ("南蛮入侵".equals(dc.getName())) {
                        found = dc;
                        break;
                    }
                }
                if (found == null) {
                    for (Card dc : st.getDrawPile().snapshot()) {
                        if ("南蛮入侵".equals(dc.getName())) {
                            found = dc;
                            break;
                        }
                    }
                    if (found != null) {
                        st.getDrawPile().removeCard(found);
                    }
                } else {
                    st.getDiscardPile().remove(found);
                }
                if (found == null && !st.getDrawPile().isEmpty()) {
                    found = st.getDrawPile().draw(1).get(0);
                }
                if (found != null && B2P08Support.putOutside(o, 3966, found)) {
                    put++;
                }
            }
            B2P08Support.addMark(st, B2P08Support.key(3966) + "put:" + o.getSeatId(), put);
            B2P08Support.hit(st, 3966, o.getSeatId());
        }
    }

    /** 3967 技二（体验三号）：装备区有南蛮时增伤、距离+1、回合结束视为使用南蛮。 */
    public static final class JiTwo2239Skill extends BaseGeneralSkill {
        public JiTwo2239Skill() {
            super(3967, "技二", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.DISTANCE_CALC, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx) || B2P08Support.outsideOf(o, 3966).isEmpty()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getPhase() == Phase.PLAY && B2P08Support.ownTurn(ctx, o, Phase.PLAY);
            }
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                return ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                        && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId();
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null && "南蛮入侵".equals(ctx.getCard().getName());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                ctx.addNumeric("distance", 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                return;
            }
            if (!B2P08Support.confirm(e, o, o, "b2p8_ji2_2239", B2P08Support.anchor(ctx, o))) {
                return;
            }
            for (Player t : B2P08Support.others(st, o, false)) {
                B2P08Support.safeDamage(e, t, o, 1, "normal", null);
            }
            B2P08Support.addMark(st, B2P08Support.key(3967) + "nanman:" + o.getSeatId(), 1);
            B2P08Support.hit(st, 3967, o.getSeatId());
        }
    }

    /** 3968 技三（体验三号）：伤害牌结算后废除装备栏并弃置等量目标牌，按南蛮数回收。 */
    public static final class JiThree2239Skill extends BaseGeneralSkill {
        public JiThree2239Skill() {
            super(3968, "技三", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isTrick()
                    && !ctx.getTargetSeatIds().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_ji3_2239", ctx.getCard())) {
                return;
            }
            int cap = Math.min(ctx.getTargetSeatIds().size(), B2P08Support.outsideOf(o, 3966).size());
            int discarded = 0;
            for (int seat : ctx.getTargetSeatIds()) {
                Player t = st.getSeatById(seat);
                if (t == null || t.isDead() || discarded >= cap) {
                    continue;
                }
                List<Card> tf = B2P08Support.handAndEquip(e, t);
                if (!tf.isEmpty() && B2P08Support.discardAny(e, t, tf.get(0), "b2p8_ji3_2239")) {
                    discarded++;
                }
            }
            B2P08Support.addMark(st, B2P08Support.key(3968) + "discard:" + o.getSeatId(), discarded);
            B2P08Support.hit(st, 3968, o.getSeatId());
        }
    }

    /** 2883 技一（体验一号）：领域 3 内每阶段每获 2 次牌则随机弃一牌，累计达体力值造成伤害。 */
    public static final class JiOne2561Skill extends BaseGeneralSkill {
        public JiOne2561Skill() {
            super(2883, "技一", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_GAINED, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getPhase() == Phase.PLAY && B2P08Support.ownTurn(ctx, o, Phase.PLAY);
            }
            Player t = ctx.getActor();
            return t != null && t.getSeatId() != o.getSeatId()
                    && com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(ctx.getState(), o, t) <= 3;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            String k = B2P08Support.key(2883) + "cnt:";
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                Player t = ctx.getActor();
                B2P08Support.addMark(st, k + t.getSeatId(), 1);
                if (B2P08Support.mark(st, k + t.getSeatId()) >= 2) {
                    B2P08Support.removeMark(st, k + t.getSeatId());
                    if (!t.getHand().isEmpty()
                            && B2P08Support.discard(e, t, t.getHand().get(0), "b2p8_ji1_2561")) {
                        B2P08Support.addMark(st, B2P08Support.key(2883) + "discard:" + t.getSeatId(), 1);
                        B2P08Support.hit(st, 2883, o.getSeatId());
                    }
                }
                return;
            }
            for (Player p : B2P08Support.aliveAll(st)) {
                String dk = B2P08Support.key(2883) + "discard:" + p.getSeatId();
                int n = (int) B2P08Support.mark(st, dk);
                if (n >= p.getHp()) {
                    B2P08Support.removeMark(st, dk);
                    B2P08Support.safeDamage(e, p, o, n, "normal", null);
                    B2P08Support.addMark(st, B2P08Support.key(2883) + "hurt:" + o.getSeatId(), n);
                }
            }
        }
    }

    /** 2884 技二（体验一号）：限定技，回合结束已受伤则摸当前体力值牌并获得额外出牌收益。 */
    public static final class JiTwo2561Skill extends BaseGeneralSkill {
        public JiTwo2561Skill() {
            super(2884, "技二", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && o.getHp() < o.getMaxHp()
                    && !B2P08Support.limitedUsed(ctx.getState(), o.getSeatId(), 2884);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_ji2_2561", B2P08Support.anchor(ctx, o))) {
                return;
            }
            B2P08Support.markLimitedUsed(ctx, o, 2884);
            B2P08Support.safeDraw(e, o, o.getHp());
            Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                    "b2p8_ji2_2561", false);
            if (t != null && B2P08Support.virtualSha(e, o, t, "b2p8_ji2_2561")) {
                B2P08Support.addMark(st, B2P08Support.key(2884) + "sha:" + o.getSeatId(), 1);
            }
            B2P08Support.hit(st, 2884, o.getSeatId());
        }
    }

    /** 2885 技三（体验一号）：弃 X 张黑色牌视为使用杀或闪，造成伤害可令至多 X 人摸牌。 */
    public static final class JiThree2561Skill extends BaseGeneralSkill {
        public JiThree2561Skill() {
            super(2885, "技三", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && "sn_b2p2_ji3_2561".equals(ctx.getPurpose())
                    && B2P08Support.findHand(o, B2P08Support::isBlack) != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            List<Card> blacks = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (B2P08Support.isBlack(c)) {
                    blacks.add(c);
                }
            }
            int x = Math.max(1, (int) B2P08Support.mark(st, B2P08Support.key(2885)
                    + "uses:" + o.getSeatId() + ":" + st.getRound()));
            List<Card> picked = B2P08Support.activeMaterials(ctx, blacks, 1, Math.min(x, blacks.size()),
                    "b2p8_ji3_2561");
            int n = 0;
            for (Card c : picked) {
                if (B2P08Support.discard(e, o, c, "b2p8_ji3_2561")) {
                    n++;
                }
            }
            if (n == 0) {
                return;
            }
            B2P08Support.addMark(st, B2P08Support.key(2885) + "uses:"
                    + o.getSeatId() + ":" + st.getRound(), 1);
            Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                    "b2p8_ji3_2561", false);
            if (t != null && B2P08Support.virtualSha(e, o, t, "b2p8_ji3_2561")) {
                B2P08Support.addMark(st, B2P08Support.key(2885) + "sha:" + o.getSeatId(), n);
                for (int i = 0; i < n; i++) {
                    Player other = B2P08Support.aliveAll(st).get(i % B2P08Support.aliveAll(st).size());
                    B2P08Support.safeDraw(e, other, 1);
                }
            }
            B2P08Support.hit(st, 2885, o.getSeatId());
        }
    }

    /** 3979 技一（体验二号）：其他角色出牌阶段开始，比较手牌数执行弃牌/摸牌与展示用牌。 */
    public static final class JiOne50201Skill extends BaseGeneralSkill {
        public JiOne50201Skill() {
            super(3979, "技一", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getActor();
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, t, "b2p8_ji1_50201", B2P08Support.anchor(ctx, o))) {
                return;
            }
            int maxHand = 0;
            for (Player p : B2P08Support.aliveAll(st)) {
                maxHand = Math.max(maxHand, p.getHand().size());
            }
            if (o.getHand().size() == maxHand && !o.getHand().isEmpty()) {
                List<Card> picked = B2P08Support.chooseAny(e, o.getSeatId(), "b2p8_ji1_pick",
                        new ArrayList<>(o.getHand()), 1, Math.min(5, o.getHand().size()));
                int drawn = 0;
                for (Card c : picked) {
                    B2P08Support.safeDraw(e, t, 0);
                    o.getHand().remove(c);
                    t.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(t, List.of(c), "b2p8_ji1_show", o);
                    if (!t.getHand().isEmpty()) {
                        B2P08Support.discard(e, t, t.getHand().get(0), "b2p8_ji1_discard");
                        drawn++;
                        break;
                    }
                }
                if (drawn == 0) {
                    B2P08Support.safeDraw(e, o, Math.min(5, picked.size()));
                }
            } else if (t.getHand().size() == maxHand) {
                B2P08Support.safeDraw(e, o, 1);
            }
            B2P08Support.hit(st, 3979, o.getSeatId());
        }
    }

    /** 3980 技二（体验二号）：出牌阶段每种颜色限一次，弃至多 3 张同色牌当作万箭齐发。 */
    public static final class JiTwo50201Skill extends BaseGeneralSkill {
        public JiTwo50201Skill() {
            super(3980, "技二", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && "sn_b2p2_ji2_50201".equals(ctx.getPurpose())
                    && B2P08Support.findHand(o, B2P08Support::isBlack) != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            String ck = B2P08Support.key(3980) + "color:" + st.getRound() + ":";
            List<Card> blacks = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (B2P08Support.isBlack(c)) {
                    blacks.add(c);
                }
            }
            if (blacks.isEmpty() || B2P08Support.mark(st, ck + "black") > 0) {
                return;
            }
            List<Card> picked = B2P08Support.activeMaterials(ctx, blacks, 1, Math.min(3, blacks.size()),
                    "b2p8_ji2_50201");
            int n = 0;
            for (Card c : picked) {
                if (B2P08Support.discard(e, o, c, "b2p8_ji2_50201")) {
                    n++;
                }
            }
            if (n == 0) {
                return;
            }
            B2P08Support.addMark(st, ck + "black", 1);
            List<Card> top = st.getDrawPile().draw(Math.min(n, st.getDrawPile().size()));
            st.getDiscardPile().addAll(top);
            for (Player t : B2P08Support.others(st, o, false)) {
                B2P08Support.safeDamage(e, t, o, 1, "normal", null);
            }
            B2P08Support.addMark(st, B2P08Support.key(3980) + "arrow:" + o.getSeatId(), n);
            B2P08Support.hit(st, 3980, o.getSeatId());
        }
    }

    /** 3981 技三（体验二号）：回合开始时令其他群雄角色弃牌并获得点数最大牌。 */
    public static final class JiThree50201Skill extends BaseGeneralSkill {
        public JiThree50201Skill() {
            super(3981, "技三", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P08Support.ownTurn(ctx, o, Phase.PLAY);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_ji3_50201", B2P08Support.anchor(ctx, o))) {
                return;
            }
            for (Player t : B2P08Support.aliveAll(st)) {
                if (t.getCountry() != 4 || t.getSeatId() == o.getSeatId() || t.getHand().isEmpty()) {
                    continue;
                }
                Card best = null;
                for (Card c : t.getHand()) {
                    if (best == null || c.getNumber() > best.getNumber()) {
                        best = c;
                    }
                }
                if (best != null && B2P08Support.gainFrom(e, o, t, best, "b2p8_ji3_50201")) {
                    B2P08Support.addMark(st, B2P08Support.key(3981) + "gain:" + o.getSeatId(), 1);
                }
                B2P08Support.hit(st, 3981, o.getSeatId());
                break;
            }
        }
    }

    /** 4101 技一（体验四号）：领域 1 内其他角色每回合首次造成伤害后，你获得其一张牌。 */
    public static final class JiOne50601Skill extends BaseGeneralSkill {
        public JiOne50601Skill() {
            super(4101, "技一", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player src = ctx.getActor();
            return B2P08Support.aliveOwner(ctx) && src != null && src.getSeatId() != o.getSeatId()
                    && ctx.getDamage() != null && ctx.getDamage().getAmount() > 0
                    && com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(ctx.getState(), o, src) <= 1
                    && B2P08Support.mark(ctx.getState(), B2P08Support.key(4101)
                            + "first:" + src.getSeatId() + ":" + ctx.getState().getRound()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player src = ctx.getActor();
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            B2P08Support.addMark(st, B2P08Support.key(4101) + "first:"
                    + src.getSeatId() + ":" + st.getRound(), 1);
            if (!B2P08Support.confirm(e, o, src, "b2p8_ji1_50601", ctx.getCard())) {
                return;
            }
            List<Card> tf = B2P08Support.handAndEquip(e, src);
            if (!tf.isEmpty() && B2P08Support.gainFrom(e, o, src, tf.get(0), "b2p8_ji1_50601")) {
                B2P08Support.hit(st, 4101, o.getSeatId());
            }
        }
    }

    /** 4102 技二（体验四号）：获得他人牌按牌型数递增触发视为杀/伤害牌/2 点火焰伤害。 */
    public static final class JiTwo50601Skill extends BaseGeneralSkill {
        public JiTwo50601Skill() {
            super(4102, "技二", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_GAINED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() != o.getSeatId() && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player src = ctx.getActor();
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            String k = B2P08Support.key(4102) + "types:" + src.getSeatId() + ":";
            int types = (int) B2P08Support.mark(st, k);
            for (Card c : ctx.getCards()) {
                int bit = B2P08Support.isBasic(c) ? 1 : (c.isTrick() ? 2 : (B2P08Support.isEquip(c) ? 4 : 0));
                if (bit != 0 && (types & bit) == 0) {
                    types |= bit;
                }
            }
            B2P08Support.removeMark(st, k);
            B2P08Support.addMark(st, k, types);
            int cnt = Integer.bitCount(types);
            if (!B2P08Support.confirm(e, o, src, "b2p8_ji2_50601", ctx.getCard())) {
                return;
            }
            if (cnt >= 3) {
                B2P08Support.removeMark(st, k);
                B2P08Support.safeDamage(e, src, o, 2, "fire", null);
            } else if (cnt == 2) {
                B2P08Support.safeDamage(e, src, o, 1, "normal", null);
            } else if (cnt == 1) {
                B2P08Support.virtualSha(e, o, src, "b2p8_ji2_50601");
            } else {
                return;
            }
            B2P08Support.hit(st, 4102, o.getSeatId());
        }
    }

    /** 4103 技三（体验四号）：锁定技，造成/受到伤害调整体力上限，满血回合末加上限并获牌。 */
    public static final class JiThree50601Skill extends BaseGeneralSkill {
        public JiThree50601Skill() {
            super(4103, "技三", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return (ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId())
                        || (ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId());
            }
            return ctx.getPhase() == Phase.PLAY && B2P08Support.ownTurn(ctx, o, Phase.PLAY);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            int amount = ctx.getDamage() == null ? 0 : ctx.getDamage().getAmount();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                if (ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()) {
                    B2P08Support.safeHeal(e, o, amount);
                } else {
                    o.setMaxHp(Math.max(1, o.getMaxHp() - 2 * amount));
                }
                B2P08Support.hit(st, 4103, o.getSeatId());
                return;
            }
            if (o.getHp() >= o.getMaxHp()) {
                o.setMaxHp(Math.min(18, o.getMaxHp() + o.getHp()));
                B2P08Support.addMark(st, B2P08Support.key(4103) + "field:" + o.getSeatId(), 1);
                for (Player t : B2P08Support.aliveAll(st)) {
                    if (t.getSeatId() != o.getSeatId()
                            && com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(st, o, t) <= 1
                            && !t.getHand().isEmpty()) {
                        if (B2P08Support.gainFrom(e, o, t, t.getHand().get(0), "b2p8_ji3_50601")) {
                            B2P08Support.addMark(st, B2P08Support.key(4103) + "gain:" + o.getSeatId(), 1);
                        }
                        break;
                    }
                }
                B2P08Support.hit(st, 4103, o.getSeatId());
            }
        }
    }
}
