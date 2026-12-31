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

/** B2-P09 前半（cid 230–235 武庙 6 将 / 18 技能）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P09SkillsA {
    private B2P09SkillsA() {
    }

    /** 520 尽瘁：开局摸至 7 张；准备阶段体力调整为牌堆 7 点牌数并重排堆顶 X 张。 */
    public static final class JinCuiSkill extends BaseGeneralSkill {
        public JinCuiSkill() {
            super(520, "尽瘁", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && (ctx.getTiming() == TriggerTiming.GAME_START
                        || (ctx.getPhase() == Phase.PREPARE && B2P09Support.ownTurn(ctx, o, Phase.PREPARE)));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                B2P09Support.safeDraw(e, o, Math.max(0, 7 - o.getHand().size()));
                B2P09Support.addMark(st, B2P09Support.key(520) + "start:" + o.getSeatId(), o.getHand().size());
            } else {
                int sevens = 0;
                for (Card c : st.getDrawPile().snapshot()) {
                    if (c.getNumber() == 7) {
                        sevens++;
                    }
                }
                o.setHp(Math.max(1, Math.min(o.getMaxHp(), sevens)));
                List<Card> top = B2P09Support.peekTop(e, o.getHp());
                st.getDrawPile().reorderTop(top, List.of());
                B2P09Support.addMark(st, B2P09Support.key(520) + "hp:" + o.getSeatId(), o.getHp());
            }
            B2P09Support.hit(st, 520, o.getSeatId());
        }
    }

    /** 521 情势：出牌阶段使用牌时同名牌在手，可选增伤/群摸/摸三并本回合失效。 */
    public static final class QingShiSkill extends BaseGeneralSkill {
        public QingShiSkill() {
            super(521, "情势", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.DAMAGE_BEFORE);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx) || ctx.getCard() == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return B2P09Support.mark(ctx.getState(),
                        B2P09Support.key(521) + "dmg:" + ctx.getCard().getUid()) > 0;
            }
            String nk = B2P09Support.key(521) + "name:" + o.getSeatId() + ":"
                    + ctx.getState().getRound() + ":" + ctx.getCard().getName();
            return B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && B2P09Support.mark(ctx.getState(), nk) == 0
                    && B2P09Support.mark(ctx.getState(),
                            B2P09Support.key(521) + "off:" + o.getSeatId()) == 0
                    && B2P09Support.findHand(o, c -> c.getName().equals(ctx.getCard().getName())) != null;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                return;
            }
            String nk = B2P09Support.key(521) + "name:" + o.getSeatId() + ":"
                    + st.getRound() + ":" + ctx.getCard().getName();
            B2P09Support.addMark(st, nk, 1);
            if (!B2P09Support.confirm(e, o, o, "b2p9_qingshi", ctx.getCard())) {
                return;
            }
            String opt = B2P09Support.opt(e, o.getSeatId(), "b2p9_qingshi_opt",
                    List.of("dmg", "all_draw", "draw3"), ctx.getCard());
            if ("dmg".equals(opt)) {
                B2P09Support.addMark(st, B2P09Support.key(521) + "dmg:" + ctx.getCard().getUid(), 1);
            } else if ("all_draw".equals(opt)) {
                for (Player p : B2P09Support.others(st, o, false)) {
                    B2P09Support.safeDraw(e, p, 1);
                }
            } else {
                B2P09Support.safeDraw(e, o, 3);
                B2P09Support.addMark(st, B2P09Support.key(521) + "off:" + o.getSeatId(), 1);
            }
            B2P09Support.hit(st, 521, o.getSeatId());
        }
    }

    /** 522 智哲：限定技复制一张手牌，其进入弃牌堆时改为收回手牌且本回合禁用。 */
    public static final class ZhiZheSkill extends BaseGeneralSkill {
        public ZhiZheSkill() {
            super(522, "智哲", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_TO_DISCARD);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                        && "sn_b2p2_zhizhe9".equals(ctx.getPurpose())
                        && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 522);
            }
            return ctx.getCard() != null && B2P09Support.mark(ctx.getState(),
                    B2P09Support.key(522) + "copy:" + ctx.getCard().getUid()) > 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_TO_DISCARD) {
                Card c = ctx.getCard();
                st.getDiscardPile().remove(c);
                o.getHand().add(c);
                B2P09Support.addMark(st, B2P09Support.key(522) + "ban:" + c.getUid(), 1);
                e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_zhizhe");
            } else {
                List<Card> picked = B2P09Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                        1, 1, "b2p9_zhizhe");
                if (!picked.isEmpty()) {
                    B2P09Support.markLimitedUsed(ctx, o, 522);
                    B2P09Support.addMark(st, B2P09Support.key(522) + "copy:" + picked.get(0).getUid(), 1);
                }
            }
            B2P09Support.hit(st, 522, o.getSeatId());
        }
    }

    /** 523 雄幕：每轮摸至上限换 8 点牌且不计手牌上限，每回合首次伤害-1。 */
    public static final class XiongMuSkill extends BaseGeneralSkill {
        public XiongMuSkill() {
            super(523, "雄幕", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_START, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.B2_HAND_LIMIT_COUNT);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.TURN_START
                    || ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT
                    || (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE
                        && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                        && B2P09Support.mark(ctx.getState(),
                                B2P09Support.key(523) + "first:" + ctx.getState().getRound()) == 0
                        && o.getHand().size() <= o.getHp());
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(Math.max(0, ctx.getDamage().getAmount() - 1));
                B2P09Support.addMark(st, B2P09Support.key(523) + "first:" + st.getRound(), 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                int exempt = (int) B2P09Support.mark(st, B2P09Support.key(523) + "extra:" + o.getSeatId());
                ctx.put("countedHand", Math.max(0, ctx.getNumeric("countedHand", o.getHand().size()) - exempt));
                return;
            }
            if (B2P09Support.confirm(e, o, o, "b2p9_xiongmu", B2P09Support.anchor(ctx, o))) {
                int draw = Math.max(0, o.getMaxHp() - o.getHand().size());
                B2P09Support.safeDraw(e, o, draw);
                int got = 0;
                for (Card c : st.getDrawPile().snapshot()) {
                    if (c.getNumber() == 8 && got < Math.max(1, draw) && st.getDrawPile().removeCard(c)) {
                        o.getHand().add(c);
                        e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_xiongmu");
                        got++;
                    }
                }
                B2P09Support.addMark(st, B2P09Support.key(523) + "extra:" + o.getSeatId(), got);
            }
            B2P09Support.hit(st, 523, o.getSeatId());
        }
    }

    /** 524 彰才：使用或打出 8 点牌摸 X 张；525 儒贤限定技令任意点数触发。 */
    public static final class ZhangCaiSkill extends BaseGeneralSkill {
        public ZhangCaiSkill() {
            super(524, "彰才", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_CARD_USE_OR_PLAY, TriggerTiming.CARD_TO_DISCARD);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCard() != null
                    && (ctx.getCard().getNumber() == 8
                        || B2P09Support.mark(ctx.getState(),
                                B2P09Support.key(525) + "all:" + o.getSeatId()) > 0);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P09Support.e(ctx);
            int x = 0;
            for (Card c : o.getHand()) {
                if (c.getNumber() == 8) {
                    x++;
                }
            }
            B2P09Support.safeDraw(e, o, Math.max(1, x));
            B2P09Support.addMark(ctx.getState(), B2P09Support.key(524) + "draw:" + o.getSeatId(),
                    Math.max(1, x));
            B2P09Support.hit(ctx.getState(), 524, o.getSeatId());
        }
    }

    /** 525 儒贤：限定技，出牌阶段令彰才改为所有点数触发摸牌直到下回合开始。 */
    public static final class RuXianSkill extends BaseGeneralSkill {
        public RuXianSkill() {
            super(525, "儒贤", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 525);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_ruxian", B2P09Support.anchor(ctx, o))) {
                return;
            }
            B2P09Support.markLimitedUsed(ctx, o, 525);
            B2P09Support.addMark(ctx.getState(), B2P09Support.key(525) + "all:" + o.getSeatId(), 1);
            B2P09Support.hit(ctx.getState(), 525, o.getSeatId());
        }
    }

    /** 526 绝武：2 点牌可作伤害牌，获得他人牌视为 2 点（以伤害与标记落地）。 */
    public static final class JueWuSkill extends BaseGeneralSkill {
        public JueWuSkill() {
            super(526, "绝武", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_GAINED, TriggerTiming.DAMAGE_BEFORE);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE
                    ? ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().getNumber() == 2
                    : ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId();
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
            } else {
                for (Card c : ctx.getCards()) {
                    B2P09Support.addMark(st, B2P09Support.key(526) + "view2:" + c.getUid(), 1);
                }
            }
            B2P09Support.hit(st, 526, o.getSeatId());
        }
    }

    /** 527 武佑：他人出牌阶段限一次交你一牌，你回赠一牌视为自选牌名且无距离次数。 */
    public static final class WuYouSkill extends BaseGeneralSkill {
        public WuYouSkill() {
            super(527, "武佑", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx), t = ctx.getActor();
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && t != null && t.getSeatId() != o.getSeatId()
                    && !t.getHand().isEmpty()
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(527)
                            + "used:" + t.getSeatId() + ":" + ctx.getState().getRound()) == 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx), t = ctx.getActor();
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, t, "b2p9_wuyou", B2P09Support.anchor(ctx, o))) {
                return;
            }
            Card in = t.getHand().get(0);
            if (B2P09Support.gainFrom(e, o, t, in, "b2p9_wuyou")
                    && !o.getHand().isEmpty()) {
                Card out = o.getHand().get(0);
                if (B2P09Support.give(e, o, t, out, "b2p9_wuyou")) {
                    String name = B2P09Support.opt(e, o.getSeatId(), "b2p9_wuyou_opt",
                            List.of("杀", "顺手牵羊", "过河拆桥"), out);
                    B2P09Support.addMark(st, B2P09Support.key(527) + "name:" + out.getUid(),
                            name.hashCode());
                }
            }
            B2P09Support.addMark(st, B2P09Support.key(527) + "used:"
                    + t.getSeatId() + ":" + st.getRound(), 1);
            B2P09Support.hit(st, 527, o.getSeatId());
        }
    }

    /** 528 义贤：限定技，获得场上或弃牌堆所有装备并令原主摸牌回血。 */
    public static final class YiXianSkill extends BaseGeneralSkill {
        public YiXianSkill() {
            super(528, "义贤", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 528);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_yixian", B2P09Support.anchor(ctx, o))) {
                return;
            }
            String where = B2P09Support.opt(e, o.getSeatId(), "b2p9_yixian_opt",
                    List.of("field", "discard"), B2P09Support.anchor(ctx, o));
            B2P09Support.markLimitedUsed(ctx, o, 528);
            int got = 0;
            if ("field".equals(where)) {
                for (Player p : B2P09Support.aliveAll(st)) {
                    if (p.getSeatId() == o.getSeatId()) {
                        continue;
                    }
                    int n = 0;
                    for (EquipSlot slot : EquipSlot.values()) {
                        if (p.getEquipment(slot).isPresent()
                                && B2P09Support.gainFrom(e, o, p, p.getEquipment(slot).get().getCard(),
                                        "b2p9_yixian")) {
                            n++;
                        }
                    }
                    if (n > 0) {
                        B2P09Support.safeDraw(e, p, n);
                        B2P09Support.safeHeal(e, p, 1);
                        got += n;
                    }
                }
            } else {
                for (Card c : new ArrayList<>(st.getDiscardPile())) {
                    if (B2P09Support.isEquip(c) && st.getDiscardPile().remove(c)) {
                        o.getHand().add(c);
                        e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_yixian");
                        got++;
                    }
                }
            }
            B2P09Support.addMark(st, B2P09Support.key(528) + "gain:" + o.getSeatId(), got);
            B2P09Support.hit(st, 528, o.getSeatId());
        }
    }

    /** 529 朝镇：准备阶段或濒死时获场上/牌堆最小点牌，A 则回血且本回合失效。 */
    public static final class ChaoZhenSkill extends BaseGeneralSkill {
        public ChaoZhenSkill() {
            super(529, "朝镇", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DYING);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx) || B2P09Support.mark(ctx.getState(),
                    B2P09Support.key(529) + "off:" + o.getSeatId() + ":" + ctx.getState().getRound()) > 0) {
                return false;
            }
            return (ctx.getTiming() == TriggerTiming.PHASE_START && ctx.getPhase() == Phase.PREPARE
                    && B2P09Support.ownTurn(ctx, o, Phase.PREPARE))
                    || (ctx.getTiming() == TriggerTiming.DYING && ctx.getTarget() != null
                        && ctx.getTarget().getSeatId() == o.getSeatId());
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_chaozhen", B2P09Support.anchor(ctx, o))) {
                return;
            }
            List<Card> pool = new ArrayList<>(st.getDrawPile().snapshot());
            for (Player p : B2P09Support.aliveAll(st)) {
                pool.addAll(B2P09Support.handAndEquip(e, p));
            }
            Card min = null;
            for (Card c : pool) {
                if (c.getNumber() > 0 && (min == null || c.getNumber() < min.getNumber())) {
                    min = c;
                }
            }
            if (min == null) {
                return;
            }
            if (st.getDrawPile().removeCard(min)) {
                o.getHand().add(min);
                e.getSkillEngine().notifyCardGained(o, List.of(min), "b2p9_chaozhen");
            }
            if (min.getNumber() == 1) {
                B2P09Support.safeHeal(e, o, 1);
                B2P09Support.addMark(st, B2P09Support.key(529) + "off:"
                        + o.getSeatId() + ":" + st.getRound(), 1);
            }
            B2P09Support.hit(st, 529, o.getSeatId());
        }
    }

    /** 530 连捷：手牌点数不大于其他手牌时置底目标最小牌并摸至上限。 */
    public static final class LianJieSkill extends BaseGeneralSkill {
        public LianJieSkill() {
            super(530, "连捷", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && ctx.getCard() != null && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard().getMaterialUids().isEmpty();
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_lianjie", ctx.getCard())) {
                return;
            }
            String k = B2P09Support.key(530) + "bottom:" + o.getSeatId() + ":";
            for (Player t : B2P09Support.aliveAll(st)) {
                if (t.getSeatId() == o.getSeatId() || t.getHand().isEmpty()
                        || B2P09Support.mark(st, k + t.getSeatId()) > 0) {
                    continue;
                }
                Card min = null;
                for (Card c : t.getHand()) {
                    if (min == null || c.getNumber() < min.getNumber()) {
                        min = c;
                    }
                }
                if (min != null && B2P09Support.discard(e, t, min, "b2p9_lianjie")) {
                    st.getDrawPile().addBottom(min);
                    B2P09Support.addMark(st, k + t.getSeatId(), 1);
                    B2P09Support.safeDraw(e, o, Math.max(0, o.getMaxHp() - o.getHand().size()));
                    B2P09Support.hit(st, 530, o.getSeatId());
                    return;
                }
            }
        }
    }

    /** 531 将贤：限定技增伤至多 5，回合结束失去连捷或朝镇。 */
    public static final class JiangXianSkill extends BaseGeneralSkill {
        public JiangXianSkill() {
            super(531, "将贤", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.TURN_END);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P09Support.mark(ctx.getState(), B2P09Support.key(531)
                                + "bonus:" + ctx.getState().getRound()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return B2P09Support.mark(ctx.getState(), B2P09Support.key(531)
                        + "bonus:" + ctx.getState().getRound()) > 0;
            }
            return ctx.getPhase() == Phase.PLAY && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 531);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount()
                        + Math.min(5, Math.max(1, (int) B2P09Support.mark(st,
                                B2P09Support.key(531) + "dmg:" + st.getRound()))));
                return;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                e.getSkillEngine().removeGeneralSkill(o.getSeatId(), 530);
                B2P09Support.hit(st, 531, o.getSeatId());
                return;
            }
            if (!B2P09Support.confirm(e, o, o, "b2p9_jiangxian", B2P09Support.anchor(ctx, o))) {
                return;
            }
            B2P09Support.markLimitedUsed(ctx, o, 531);
            int x = Math.min(5, Math.max(1, (int) B2P09Support.mark(st,
                    B2P09Support.key(531) + "dmg:" + st.getRound())));
            B2P09Support.addMark(st, B2P09Support.key(531) + "bonus:" + st.getRound(), x);
            B2P09Support.hit(st, 531, o.getSeatId());
        }
    }

    /** 535 审断：拼点时弃一牌用牌堆最大点，赢家置底拼点牌并用 K 者摸最小牌。 */
    public static final class ShenDuanSkill extends BaseGeneralSkill {
        public ShenDuanSkill() {
            super(535, "审断", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_PINDIAN_REVEAL, TriggerTiming.B2_PINDIAN_RESULT);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId();
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.B2_PINDIAN_REVEAL) {
                if (!o.getHand().isEmpty()
                        && B2P09Support.confirm(e, o, o, "b2p9_shenduan", o.getHand().get(0))) {
                    B2P09Support.discard(e, o, o.getHand().get(0), "b2p9_shenduan");
                    Card max = null;
                    for (Card c : st.getDrawPile().snapshot()) {
                        if (max == null || c.getNumber() > max.getNumber()) {
                            max = c;
                        }
                    }
                    if (max != null && st.getDrawPile().removeCard(max)) {
                        o.getHand().add(max);
                        B2P09Support.addMark(st, B2P09Support.key(535) + "max:" + o.getSeatId(), max.getNumber());
                        e.getSkillEngine().notifyCardGained(o, List.of(max), "b2p9_shenduan");
                    }
                }
            } else {
                int winner = ctx.getNumeric("winnerSeatId", -1);
                if (winner > 0 && B2P09Support.mark(st, B2P09Support.key(535)
                        + "max:" + winner) == 13) {
                    B2P09Support.safeDraw(e, o, 1);
                    B2P09Support.addMark(st, B2P09Support.key(535) + "kDraw:" + o.getSeatId(), 1);
                }
            }
            B2P09Support.hit(st, 535, o.getSeatId());
        }
    }

    /** 536 克构：出牌阶段主动拼点，赢取牌堆最小两张，输则被视杀。 */
    public static final class KeGouSkill extends BaseGeneralSkill {
        public KeGouSkill() {
            super(536, "克构", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_kegou9".equals(ctx.getPurpose())
                    && B2P09Support.tryOncePerTurn(ctx.getState(), o, 536);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, true),
                    "b2p9_kegou", false);
            if (t == null) {
                return;
            }
            GameEngine.PindianOutcome res = B2P09Support.safePindian(e, o, t, "b2p9_kegou");
            if (res != null && !res.draw() && res.winnerSeatId() == o.getSeatId()) {
                int got = 0;
                for (int i = 0; i < 2 && !st.getDrawPile().isEmpty(); i++) {
                    Card min = null;
                    for (Card c : st.getDrawPile().snapshot()) {
                        if (min == null || c.getNumber() < min.getNumber()) {
                            min = c;
                        }
                    }
                    if (min != null && st.getDrawPile().removeCard(min)) {
                        o.getHand().add(min);
                        e.getSkillEngine().notifyCardGained(o, List.of(min), "b2p9_kegou");
                        got++;
                    }
                }
                B2P09Support.addMark(st, B2P09Support.key(536) + "gain:" + o.getSeatId(), got);
            } else if (res != null && !res.draw()) {
                B2P09Support.virtualSha(e, t, o, "b2p9_kegou");
            }
            B2P09Support.hit(st, 536, o.getSeatId());
        }
    }

    /** 537 砥贤：限定技选点数，全堆达标摸等量牌，否则获得所有 K。 */
    public static final class DiXianSkill extends BaseGeneralSkill {
        public DiXianSkill() {
            super(537, "砥贤", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 537);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_dixian", B2P09Support.anchor(ctx, o))) {
                return;
            }
            B2P09Support.markLimitedUsed(ctx, o, 537);
            int point = 6;
            boolean allGe = true;
            for (Card c : st.getDrawPile().snapshot()) {
                if (c.getNumber() < point) {
                    allGe = false;
                    break;
                }
            }
            if (allGe) {
                B2P09Support.safeDraw(e, o, point);
                B2P09Support.addMark(st, B2P09Support.key(537) + "draw:" + o.getSeatId(), point);
            } else {
                int got = 0;
                for (Card c : st.getDrawPile().snapshot()) {
                    if (c.getNumber() == 13 && st.getDrawPile().removeCard(c)) {
                        o.getHand().add(c);
                        e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_dixian");
                        got++;
                    }
                }
                B2P09Support.addMark(st, B2P09Support.key(537) + "k:" + o.getSeatId(), got);
            }
            B2P09Support.hit(st, 537, o.getSeatId());
        }
    }

    /** 538 恣胜：使用 6/9/12 点牌取 3 点牌；弃/获他人牌后等量伤害（不致死）。 */
    public static final class ZiShengSkill extends BaseGeneralSkill {
        public ZiShengSkill() {
            super(538, "恣胜", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_CARD_USE_OR_PLAY, TriggerTiming.CARD_GIVE);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCard() != null
                    && ((ctx.getTiming() == TriggerTiming.B2_CARD_USE_OR_PLAY
                            && ctx.getCard().getNumber() > 3 && ctx.getCard().getNumber() % 3 == 0)
                        || (ctx.getTiming() == TriggerTiming.CARD_GIVE
                            && !ctx.getCards().isEmpty() && ctx.getTarget() != null
                            && ctx.getTarget().getSeatId() != o.getSeatId()));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.B2_CARD_USE_OR_PLAY) {
                for (Card c : st.getDrawPile().snapshot()) {
                    if (c.getNumber() == 3 && st.getDrawPile().removeCard(c)) {
                        o.getHand().add(c);
                        e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_zisheng");
                        B2P09Support.addMark(st, B2P09Support.key(538) + "pick3:" + o.getSeatId(), 1);
                        break;
                    }
                }
            } else {
                Player t = ctx.getTarget();
                B2P09Support.safeDamage(e, t, o,
                        Math.min(ctx.getCards().size(), Math.max(0, t.getHp() - 1)), "normal", null);
                B2P09Support.addMark(st, B2P09Support.key(538) + "dmg:" + o.getSeatId(),
                        ctx.getCards().size());
            }
            B2P09Support.hit(st, 538, o.getSeatId());
        }
    }

    /** 539 显略：观看受伤/失牌角色手牌记录点数，每超 3/6/9 摸三张。 */
    public static final class XianLueSkill extends BaseGeneralSkill {
        public XianLueSkill() {
            super(539, "显略", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P09Support.others(ctx.getState(), o, false).isEmpty();
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_xianlue", B2P09Support.anchor(ctx, o))) {
                return;
            }
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                    "b2p9_xianlue", false);
            if (t == null) {
                return;
            }
            int cnt = (int) B2P09Support.mark(st, B2P09Support.key(539) + "cnt:" + o.getSeatId())
                    + t.getHand().size();
            B2P09Support.removeMark(st, B2P09Support.key(539) + "cnt:" + o.getSeatId());
            B2P09Support.addMark(st, B2P09Support.key(539) + "cnt:" + o.getSeatId(), cnt);
            if (cnt >= 3 && cnt % 3 == 0) {
                B2P09Support.safeDraw(e, o, 3);
                B2P09Support.addMark(st, B2P09Support.key(539) + "draw:" + o.getSeatId(), 3);
            }
            B2P09Support.hit(st, 539, o.getSeatId());
        }
    }

    /** 540 豪贤：限定技将弃牌堆 3 点牌洗入牌堆并获他人手牌中 3 点牌。 */
    public static final class HaoXianSkill extends BaseGeneralSkill {
        public HaoXianSkill() {
            super(540, "豪贤", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 540);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_haoxian", B2P09Support.anchor(ctx, o))) {
                return;
            }
            B2P09Support.markLimitedUsed(ctx, o, 540);
            int n = 0;
            for (Card c : new ArrayList<>(st.getDiscardPile())) {
                if (c.getNumber() == 3 && st.getDiscardPile().remove(c)) {
                    st.getDrawPile().addTop(c);
                    n++;
                }
            }
            st.getDrawPile().shuffle(new java.util.Random(st.getRound() * 31L + o.getSeatId()));
            for (Player t : B2P09Support.aliveAll(st)) {
                if (t.getSeatId() == o.getSeatId()) {
                    continue;
                }
                for (Card c : new ArrayList<>(t.getHand())) {
                    if (c.getNumber() == 3 && B2P09Support.gainFrom(e, o, t, c, "b2p9_haoxian")) {
                        n++;
                    }
                }
            }
            B2P09Support.addMark(st, B2P09Support.key(540) + "gain:" + o.getSeatId(), n);
            B2P09Support.hit(st, 540, o.getSeatId());
        }
    }
}
