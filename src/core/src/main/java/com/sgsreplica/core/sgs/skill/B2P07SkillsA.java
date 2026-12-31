package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** B2-P07 前半（cid 400–409，天赋/天梁，19 技能）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P07SkillsA {
    private B2P07SkillsA() {
    }

    /** 226 甚贤：每名角色回合限一次，其他角色于你的回合外因弃置失去基本牌后，你摸一张牌。 */
    public static final class ShenXianSkill extends BaseGeneralSkill {
        public ShenXianSkill() {
            super(226, "甚贤", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx) || ctx.getPurpose() == null
                    || !ctx.getPurpose().contains("discard") || ctx.getCards().isEmpty()) {
                return false;
            }
            Player actor = ctx.getActor();
            if (actor == null || actor.getSeatId() == o.getSeatId()
                    || B2P07Support.ownTurn(ctx, o, Phase.PLAY)) {
                return false;
            }
            for (Card c : ctx.getCards()) {
                if (B2P07Support.isBasic(c)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P07Support.key(226) + "seat:" + ctx.getActor().getSeatId()
                    + ":round:" + st.getRound();
            if (st.getGlobalMark(k) != 0) {
                return;
            }
            st.addGlobalMark(k, 1);
            if (B2P07Support.confirm(B2P07Support.e(ctx), o, o, "b2p7_shenxian", ctx.getCard())) {
                B2P07Support.e(ctx).drawCards(o, 1);
                B2P07Support.addMark(st, B2P07Support.key(226) + "draw:" + o.getSeatId(), 1);
            }
        }
    }

    /** 227 枪舞：出牌阶段限一次判定；点数小于判定结果的杀无距离，大于判定结果的杀无次数。 */
    public static final class QiangWuSkill extends BaseGeneralSkill {
        public QiangWuSkill() {
            super(227, "枪舞", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return ("sha_limit".equals(ctx.getPurpose()) || "sha_distance".equals(ctx.getPurpose()))
                        && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().isSha()
                        && B2P07Support.mark(ctx.getState(), B2P07Support.key(227) + "point:" + o.getSeatId()) > 0;
            }
            return B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_qiangwu7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 227);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P07Support.key(227) + "point:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                B2P07Support.removeMark(st, k);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                int judgePoint = st.getGlobalMark(k);
                int cardPoint = ctx.getCard().getNumber();
                if ("sha_distance".equals(ctx.getPurpose()) && cardPoint < judgePoint) {
                    ctx.setFlag("shaDistanceUnlimited", true);
                    B2P07Support.addMark(st, B2P07Support.key(227) + "distance", 1);
                } else if ("sha_limit".equals(ctx.getPurpose()) && cardPoint > judgePoint) {
                    ctx.setFlag("unlimitedSha", true);
                    B2P07Support.addMark(st, B2P07Support.key(227) + "unlimited", 1);
                }
                return;
            }
            ctx.setFlag("handled", true);
            Card flipped = e.drawOneForJudgeCard();
            if (flipped != null) {
                st.addGlobalMark(k, flipped.getNumber());
                st.addGlobalMark(k + ":card", flipped.getUid());
                e.getSkillEngine().emit(TriggerTiming.JUDGE_AFTER,
                        new SkillContext(e, TriggerTiming.JUDGE_AFTER).setActor(o).setTarget(o).setCard(flipped));
            }
        }
    }

    /** 778 福绵：准备阶段选项与上回合不同则对应收益+1并复原；AI 固定交替选摸牌/红牌多目标。 */
    public static final class FuMianSkill extends BaseGeneralSkill {
        public FuMianSkill() {
            super(778, "福绵", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DRAW_BUFFER, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PREPARE && B2P07Support.ownTurn(ctx, o, Phase.PREPARE);
            }
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P07Support.mark(ctx.getState(), B2P07Support.key(778) + "mode:" + o.getSeatId()) == 1;
            }
            return ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && B2P07Support.isRed(ctx.getCard())
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(778) + "mode:" + o.getSeatId()) == 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String kPrev = B2P07Support.key(778) + "prev:" + o.getSeatId();
            String kVal = B2P07Support.key(778) + "val:" + o.getSeatId();
            String kMode = B2P07Support.key(778) + "mode:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                int prev = st.getGlobalMark(kPrev);
                int mode = prev == 1 ? 2 : 1;
                st.setGlobalMark(kPrev, mode);
                st.setGlobalMark(kMode, mode);
                int val = mode == prev ? st.getGlobalMark(kVal) : st.getGlobalMark(kVal) + 1;
                st.setGlobalMark(kVal, val);
                B2P07Support.addMark(st, B2P07Support.key(778) + "switch:" + o.getSeatId(), 1);
                return;
            }
            int v = Math.max(1, st.getGlobalMark(kVal));
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                ctx.addNumeric("count", v);
            } else {
                ctx.setNumeric("extraTarget", v);
                B2P07Support.addMark(st, B2P07Support.key(778) + "redBonus", v);
            }
        }
    }

    /** 779 怠宴：结束阶段令一名其他角色从牌堆获得红桃基本牌，若其上回合成为目标则其失去1体力。 */
    public static final class DaiYanSkill extends BaseGeneralSkill {
        public DaiYanSkill() {
            super(779, "怠宴", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P07Support.aliveOwner(ctx)
                    && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, ownerOf(ctx), Phase.PLAY)
                    && !B2P07Support.others(ctx.getState(), ownerOf(ctx), false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            Player t = B2P07Support.targetOrChoose(ctx, B2P07Support.others(st, o, false),
                    "b2p7_daiyan_target", true);
            if (t == null || !B2P07Support.confirm(e, o, t, "b2p7_daiyan", B2P07Support.anchor(ctx, o))) {
                return;
            }
            String kLast = B2P07Support.key(779) + "last:" + t.getSeatId();
            if (st.getGlobalMark(kLast) > 0 && st.getGlobalMark(kLast) == st.getRound() - 1) {
                e.getSkillEngine().notifyHpLose(t, o, 1, null);
                B2P07Support.addMark(st, B2P07Support.key(779) + "lose", 1);
                t.setHp(t.getHp() - 1);
            }
            st.setGlobalMark(kLast, st.getRound());
            List<Card> pool = new ArrayList<>();
            for (Card c : st.getDrawPile().snapshot()) {
                if (c.getEffectiveSuit() == Suit.HEART && B2P07Support.isBasic(c)) {
                    pool.add(c);
                }
            }
            if (!pool.isEmpty()) {
                Card pick = pool.get(Math.floorMod(t.getSeatId() + st.getRound(), pool.size()));
                st.getDrawPile().removeCard(pick);
                t.getHand().add(pick);
                e.getSkillEngine().notifyCardGained(t, List.of(pick), "daiyan7_draw");
            }
        }
    }

    /** 766 匡弼：出牌阶段限一次，令一名其他角色将至多三张牌置于你武将牌旁，下回合开始其摸等量。 */
    public static final class KuangBiSkill extends BaseGeneralSkill {
        public KuangBiSkill() {
            super(766, "匡弼", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PREPARE && B2P07Support.ownTurn(ctx, o, Phase.PREPARE);
            }
            return B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_kuangbi7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 766)
                    && !B2P07Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                int n = B2P07Support.mark(st, B2P07Support.key(766) + "pending:" + o.getSeatId());
                if (n > 0) {
                    for (int i = 0; i < n && !B2P07Support.outsideOf(o, 766).isEmpty(); i++) {
                        Card c = B2P07Support.outsideOf(o, 766).get(0);
                        B2P07Support.removeOutside(o, 766, c);
                        o.getHand().add(c);
                    }
                    int targetSeat = st.getGlobalMark(B2P07Support.key(766) + "target:" + o.getSeatId());
                    Player t = st.getSeatById(targetSeat);
                    if (t != null && !t.isDead()) {
                        e.drawCards(t, n);
                    }
                    B2P07Support.removeMark(st, B2P07Support.key(766) + "pending:" + o.getSeatId());
                    B2P07Support.addMark(st, B2P07Support.key(766) + "settled", n);
                }
                return;
            }
            ctx.setFlag("handled", true);
            Player t = B2P07Support.targetOrChoose(ctx, B2P07Support.others(st, o, false),
                    "b2p7_kuangbi_target", false);
            List<Card> field = B2P07Support.handAndEquip(e, t);
            if (t == null || field.isEmpty()) {
                return;
            }
            List<Card> pick = B2P07Support.chooseAny(e, t.getSeatId(), "b2p7_kuangbi_cost", field, 1, 3);
            int n = 0;
            for (Card c : pick) {
                if (B2P07Support.discardAny(e, t, c, "kuangbi7_out")) {
                    B2P07Support.putOutside(o, 766, c);
                    n++;
                }
            }
            if (n > 0) {
                st.setGlobalMark(B2P07Support.key(766) + "pending:" + o.getSeatId(), n);
                st.setGlobalMark(B2P07Support.key(766) + "target:" + o.getSeatId(), t.getSeatId());
                B2P07Support.addMark(st, B2P07Support.key(766) + "put", n);
            }
        }
    }

    /** 288 弘德：当你一次获得或失去至少两张牌后，可令一名其他角色摸一张牌。 */
    public static final class HongDeSkill extends BaseGeneralSkill {
        public HongDeSkill() {
            super(288, "弘德", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_GAINED, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P07Support.aliveOwner(ctx) && ownerOf(ctx).getSeatId() == ctx.getActor().getSeatId()
                    && ctx.getCards().size() >= 2
                    && (ctx.getTiming() == TriggerTiming.CARD_GAINED || ctx.getTiming() == TriggerTiming.CARD_LOST);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Player> cands = B2P07Support.others(st, o, false);
            if (cands.isEmpty() || !B2P07Support.confirm(e, o, o, "b2p7_hongde", ctx.getCard())) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_hongde_target", false);
            if (t != null) {
                e.drawCards(t, 1);
                B2P07Support.addMark(st, B2P07Support.key(288) + "draw", 1);
            }
        }
    }

    /** 289 定叛：出牌阶段限X次（X=存活反贼数），令装备区有牌角色摸1并二选一。 */
    public static final class DingPanSkill extends BaseGeneralSkill {
        public DingPanSkill() {
            super(289, "定叛", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx) || !B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    || !"sn_b2p2_dingpan7".equals(ctx.getPurpose())) {
                return false;
            }
            int limit = rebelCount(ctx.getState());
            return limit > 0
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(289) + "use:" + o.getSeatId()) < limit
                    && !equippedOthers(ctx.getState(), o).isEmpty();
        }

        static int rebelCount(GameState st) {
            int n = 0;
            for (Player p : B2P07Support.aliveAll(st)) {
                if (p.getIdentity() == com.sgsreplica.core.sgs.model.Identity.REBEL) {
                    n++;
                }
            }
            return Math.max(1, n);
        }

        static List<Player> equippedOthers(GameState st, Player o) {
            List<Player> out = new ArrayList<>();
            for (Player p : B2P07Support.others(st, o, false)) {
                if (p.getEquipmentCount() > 0) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Player> cands = equippedOthers(st, o);
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_dingpan_target", true);
            if (t == null) {
                return;
            }
            B2P07Support.addMark(st, B2P07Support.key(289) + "use:" + o.getSeatId(), 1);
            e.drawCards(t, 1);
            String pick = B2P07Support.opt(e, o.getSeatId(), "dingpan7_opt", List.of("discard", "take"),
                    B2P07Support.anchor(ctx, o));
            Card eq = B2P07Support.firstEquip(t);
            if (eq == null) {
                return;
            }
            if ("take".equals(pick)) {
                List<Card> all = new ArrayList<>();
                for (com.sgsreplica.core.sgs.model.EquipSlot slot : com.sgsreplica.core.sgs.model.EquipSlot.values()) {
                    if (t.getEquipment(slot).isPresent()) {
                        all.add(t.getEquipment(slot).get().getCard());
                    }
                }
                int n = 0;
                for (Card c : all) {
                    if (B2P07Support.gainFrom(e, o, t, c, "dingpan7_take")) {
                        n++;
                    }
                }
                B2P07Support.addMark(st, B2P07Support.key(289) + "taken", n);
                if (n > 0) {
                    e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE,
                            new SkillContext(e, TriggerTiming.DAMAGE_BEFORE).setActor(o).setTarget(t)
                                    .setDamage(new DamageContext(t, o, 1, "normal", eq)));
                }
            } else {
                B2P07Support.discardAny(e, t, eq, "dingpan7_discard");
                B2P07Support.addMark(st, B2P07Support.key(289) + "discard", 1);
            }
        }
    }

    /** 225 慷忾：距离1以内角色成为杀目标后摸1并交其一张牌，若为装备其可使用。 */
    public static final class KangKaiSkill extends BaseGeneralSkill {
        public KangKaiSkill() {
            super(225, "慷忾", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() != o.getSeatId()
                    && !o.isDead() && DistanceRules.getDistance(ctx.getState(), o, ctx.getTarget()) <= 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, t, "b2p7_kangkai", ctx.getCard())) {
                return;
            }
            e.drawCards(o, 1);
            List<Card> pick = B2P07Support.chooseAny(e, o.getSeatId(), "b2p7_kangkai_give",
                    new ArrayList<>(o.getHand()), 1, 1);
            if (pick.isEmpty()) {
                return;
            }
            Card c = pick.get(0);
            B2P07Support.give(e, o, t, c, "kangkai7_give");
            if (B2P07Support.isEquip(c)) {
                e.equipHandCardToEmptySlot(t, t, c, "kangkai7_equip");
                B2P07Support.addMark(st, B2P07Support.key(225) + "equip", 1);
            }
            B2P07Support.addMark(st, B2P07Support.key(225) + "give", 1);
        }
    }

    /** 232 功獒：锁定技，其他角色死亡后体力上限+1并回复1点。 */
    public static final class GongAoSkill extends BaseGeneralSkill {
        public GongAoSkill() {
            super(232, "功獒", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            o.setMaxHp(o.getMaxHp() + 1);
            B2P07Support.e(ctx).healPlayer(o, 1);
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(232) + "grow", 1);
        }
    }

    /** 233 举义：觉醒技，准备阶段若已受伤且体力上限大于存活角色数，摸至上限并获得崩坏与威重。 */
    public static final class JuYiSkill extends BaseGeneralSkill {
        public JuYiSkill() {
            super(233, "举义", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE
                    && B2P07Support.ownTurn(ctx, o, Phase.PREPARE)
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(233) + "awaken:" + o.getSeatId()) == 0
                    && o.getHp() < o.getMaxHp() && o.getMaxHp() > B2P07Support.aliveAll(ctx.getState()).size();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            int need = Math.max(0, o.getMaxHp() - o.getHand().size());
            if (need > 0) {
                e.drawCards(o, need);
            }
            e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 111);
            e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 239);
            ctx.getState().setGlobalMark(B2P07Support.key(239) + "lastMax:" + o.getSeatId(), o.getMaxHp());
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(233) + "awaken:" + o.getSeatId(), 1);
        }
    }

    /** 239 威重（举义派生）：锁定技，每当你的体力上限增加或减少时，你摸一张牌。 */
    public static final class WeiZhongSkill extends BaseGeneralSkill {
        public WeiZhongSkill() {
            super(239, "威重", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            String k = B2P07Support.key(239) + "lastMax:" + o.getSeatId();
            return ctx.getState().getGlobalMarks().containsKey(k)
                    && ctx.getState().getGlobalMark(k) != o.getMaxHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            ctx.getState().setGlobalMark(B2P07Support.key(239) + "lastMax:" + o.getSeatId(), o.getMaxHp());
            B2P07Support.e(ctx).drawCards(o, 1);
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(239) + "draw:" + o.getSeatId(), 1);
        }
    }

    /** 604 天命：成为杀目标后，先弃2再摸2；全场体力唯一最大角色（除你）亦可如此做。 */
    public static final class TianMingSkill extends BaseGeneralSkill {
        public TianMingSkill() {
            super(604, "天命", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P07Support.aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == ownerOf(ctx).getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (B2P07Support.confirm(e, o, o, "b2p7_tianming", ctx.getCard())) {
                for (int i = 0; i < 2 && !o.getHand().isEmpty(); i++) {
                    B2P07Support.discard(e, o, o.getHand().get(0), "tianming7_discard");
                }
                e.drawCards(o, 2);
                B2P07Support.addMark(st, B2P07Support.key(604) + "self", 1);
            }
            Player unique = B2P07Support.uniqueMaxHpOther(st, o);
            if (unique != null && B2P07Support.confirm(e, unique, unique, "b2p7_tianming_other", ctx.getCard())) {
                for (int i = 0; i < 2 && !unique.getHand().isEmpty(); i++) {
                    B2P07Support.discard(e, unique, unique.getHand().get(0), "tianming7_other_discard");
                }
                e.drawCards(unique, 2);
                B2P07Support.addMark(st, B2P07Support.key(604) + "other", 1);
            }
        }
    }

    /** 605 密诏：出牌阶段限一次，把所有手牌交一名其他角色，令其与另一名角色拼点，赢者视为使用杀。 */
    public static final class MiZhaoSkill extends BaseGeneralSkill {
        public MiZhaoSkill() {
            super(605, "密诏", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_mizhao7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 605)
                    && !o.getHand().isEmpty()
                    && B2P07Support.others(ctx.getState(), o, true).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Player> cands = B2P07Support.others(st, o, false);
            if (cands.size() < 2) {
                return;
            }
            Player a = B2P07Support.targetOrChoose(ctx, cands, "b2p7_mizhao_a", false);
            if (a == null) {
                return;
            }
            List<Player> others = new ArrayList<>();
            for (Player p : cands) {
                if (p.getSeatId() != a.getSeatId()) {
                    others.add(p);
                }
            }
            Player b = B2P07Support.targetOrChoose(ctx, others, "b2p7_mizhao_b", true);
            if (b == null) {
                return;
            }
            List<Card> all = new ArrayList<>(o.getHand());
            for (Card c : all) {
                B2P07Support.give(e, o, a, c, "mizhao7_hand");
            }
            GameEngine.PindianOutcome out = B2P07Support.safePindian(e, a, b, "b2p7_mizhao_pindian");
            B2P07Support.addMark(st, B2P07Support.key(605) + "given", all.size());
            if (out != null && out.winnerSeatId() > 0) {
                Player w = st.getSeatById(out.winnerSeatId());
                Player loser = w.getSeatId() == a.getSeatId() ? b : a;
                if (w != null && !w.isDead() && !loser.isDead()) {
                    B2P07Support.virtualSha(e, w, loser, "mizhao7_sha");
                    B2P07Support.addMark(st, B2P07Support.key(605) + "sha", 1);
                }
            }
        }
    }

    /** 782 守玺：成为杀目标后声明牌名，除非使用者弃置一张声明牌并获得你一张牌，否则杀无效。 */
    public static final class ShouXiSkill extends BaseGeneralSkill {
        public ShouXiSkill() {
            super(782, "守玺", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P07Support.removeMark(st, B2P07Support.key(782) + "declared:" + o.getSeatId());
                return;
            }
            String k = B2P07Support.key(782) + "declared:" + o.getSeatId();
            int n = st.getGlobalMark(k);
            String[] names = {"杀", "闪", "桃", "过河拆桥", "顺手牵羊"};
            String declared = names[Math.abs(n) % names.length];
            st.addGlobalMark(k, 1);
            Player src = ctx.getActor();
            Card cost = src == null ? null : B2P07Support.findHand(src, c -> declared.equals(c.getName()));
            if (cost != null && !o.getHand().isEmpty()) {
                B2P07Support.discard(e, src, cost, "shouxi7_pay");
                B2P07Support.give(e, o, src, o.getHand().get(0), "shouxi7_take");
                B2P07Support.addMark(st, B2P07Support.key(782) + "paid", 1);
            } else {
                ctx.setFlag("prohibited", true);
                B2P07Support.addMark(st, B2P07Support.key(782) + "block", 1);
            }
        }
    }

    /** 783 惠民：结束阶段摸X并展示等量手牌，从符合条件角色起依次选择获得。 */
    public static final class HuiMinSkill extends BaseGeneralSkill {
        public HuiMinSkill() {
            super(783, "惠民", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, ownerOf(ctx), Phase.PLAY);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            int x = 0;
            for (Player p : B2P07Support.aliveAll(st)) {
                if (p.getHand().size() < p.getHp()) {
                    x++;
                }
            }
            if (x <= 0 || !B2P07Support.confirm(e, o, o, "b2p7_huimin", B2P07Support.anchor(ctx, o))) {
                return;
            }
            e.drawCards(o, x);
            int n = Math.min(x, o.getHand().size());
            List<Card> shown = new ArrayList<>(o.getHand().subList(0, n));
            for (int i = 0; i < n; i++) {
                List<Player> cands = B2P07Support.others(st, o, false);
                if (cands.isEmpty()) {
                    break;
                }
                Player t = cands.get(Math.floorMod(i + o.getSeatId() + st.getRound(), cands.size()));
                B2P07Support.give(e, o, t, shown.get(i), "huimin7_give");
            }
            B2P07Support.addMark(st, B2P07Support.key(783) + "draw", x);
        }
    }

    /** 358 秉正：出牌阶段结束时令手牌数≠体力值角色弃1或摸1，相等则你摸1并可交其一张。 */
    public static final class BingZhengSkill extends BaseGeneralSkill {
        public BingZhengSkill() {
            super(358, "秉正", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, ownerOf(ctx), Phase.PLAY);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P07Support.aliveAll(st)) {
                if (p.getHand().size() != p.getHp()) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty() || !B2P07Support.confirm(e, o, o, "b2p7_bingzheng", B2P07Support.anchor(ctx, o))) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_bingzheng_target", false);
            if (t == null) {
                return;
            }
            String pick = B2P07Support.opt(e, t.getSeatId(), "bingzheng7_opt", List.of("discard", "draw"),
                    B2P07Support.anchor(ctx, t));
            if ("discard".equals(pick) && !t.getHand().isEmpty()) {
                B2P07Support.discard(e, t, t.getHand().get(0), "bingzheng7_discard");
            } else {
                e.drawCards(t, 1);
            }
            if (t.getHand().size() == t.getHp()) {
                e.drawCards(o, 1);
                if (!o.getHand().isEmpty()) {
                    B2P07Support.give(e, o, t, o.getHand().get(0), "bingzheng7_give");
                }
                B2P07Support.addMark(st, B2P07Support.key(358) + "match", 1);
            }
        }
    }

    /** 359 舍宴：成为普通锦囊目标时可为此牌增加或减少一个目标（至少一）。 */
    public static final class SheYanSkill extends BaseGeneralSkill {
        public SheYanSkill() {
            super(359, "舍宴", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.TARGET_MODIFY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId()
                    && B2P07Support.isNormalTrick(ctx.getCard());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED
                    && !B2P07Support.confirm(e, o, o, "b2p7_sheyan", ctx.getCard())) {
                return;
            }
            String pick = B2P07Support.opt(e, o.getSeatId(), "sheyan7_opt", List.of("add", "remove"),
                    ctx.getCard());
            if ("add".equals(pick)) {
                ctx.addNumeric("targetDelta", 1);
                B2P07Support.addMark(st, B2P07Support.key(359) + "add", 1);
            } else if (ctx.getTargetSeatIds().size() > 1) {
                ctx.addNumeric("targetDelta", -1);
                B2P07Support.addMark(st, B2P07Support.key(359) + "remove", 1);
            }
        }
    }

    /** 501 缓释：判定牌生效前，令其观看你的手牌并选一张，你打出代替判定牌。 */
    public static final class HuanShiSkill extends BaseGeneralSkill {
        public HuanShiSkill() {
            super(501, "缓释", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.JUDGE_REPLACE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getJudge() != null
                    && !ctx.getJudge().hasReplacedBy(o.getSeatId()) && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            if (!B2P07Support.confirm(e, o, o, "b2p7_huanshi", ctx.getCard())) {
                return;
            }
            List<Card> pick = B2P07Support.chooseAny(e, o.getSeatId(), "b2p7_huanshi_pick",
                    new ArrayList<>(o.getHand()), 1, 1);
            if (pick.isEmpty()) {
                return;
            }
            Card c = pick.get(0);
            B2P07Support.discard(e, o, c, "huanshi7_replace");
            ctx.getJudge().replaceJudgeCard(c, o.getSeatId());
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(501) + "replace", 1);
        }
    }

    /** 502 弘援：摸牌阶段可少摸一张，令至多两名其他角色各摸一张。 */
    public static final class HongYuanSkill extends BaseGeneralSkill {
        public HongYuanSkill() {
            super(502, "弘援", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_DRAW_START, TriggerTiming.DRAW_BUFFER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START) {
                return B2P07Support.ownTurn(ctx, o, Phase.DRAW);
            }
            return ctx.getTiming() == TriggerTiming.DRAW_BUFFER && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(502) + "on:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P07Support.key(502) + "on:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START) {
                if (B2P07Support.confirm(e, o, o, "b2p7_hongyuan", B2P07Support.anchor(ctx, o))) {
                    st.setGlobalMark(k, 1);
                    B2P07Support.addMark(st, B2P07Support.key(502) + "activate", 1);
                }
                return;
            }
            st.setGlobalMark(k, 0);
            ctx.addNumeric("count", -1);
            List<Player> cands = B2P07Support.others(st, o, false);
            int n = Math.min(2, cands.size());
            for (int i = 0; i < n; i++) {
                e.drawCards(cands.get(i), 1);
            }
            B2P07Support.addMark(st, B2P07Support.key(502) + "gift", n);
        }
    }

    /** 503 明哲：回合外使用/打出红牌或因弃置失去红牌后，摸一张牌。 */
    public static final class MingZheSkill extends BaseGeneralSkill {
        public MingZheSkill() {
            super(503, "明哲", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_CARD_USE_OR_PLAY, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx) || B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    || ctx.getActor() == null || ctx.getActor().getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LOST && ctx.getPurpose() != null
                    && !ctx.getPurpose().contains("discard")) {
                return false;
            }
            if (ctx.getCard() != null && B2P07Support.isRed(ctx.getCard())) {
                return true;
            }
            for (Card c : ctx.getCards()) {
                if (B2P07Support.isRed(c)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P07Support.key(503) + "round:" + o.getSeatId() + ":" + st.getRound();
            if (st.getGlobalMark(k) != 0) {
                return;
            }
            st.setGlobalMark(k, 1);
            if (B2P07Support.confirm(e, o, o, "b2p7_mingzhe", ctx.getCard())) {
                e.drawCards(o, 1);
                B2P07Support.addMark(st, B2P07Support.key(503) + "draw", 1);
            }
        }
    }
}
