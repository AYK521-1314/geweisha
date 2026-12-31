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

/** B2-P08 中段（cid 441–447，七杀 14 技能）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P08SkillsB {
    private B2P08SkillsB() {
    }

    /** 215 雪恨：弃一张红色牌，横置至多 X 名角色并对其一名造成 1 点火焰伤害。 */
    public static final class XueHenSkill extends BaseGeneralSkill {
        public XueHenSkill() {
            super(215, "雪恨", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_xuehen8".equals(ctx.getPurpose())
                    && B2P08Support.tryOncePerTurn(ctx.getState(), o, 215);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            List<Card> reds = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (B2P08Support.isRed(c)) {
                    reds.add(c);
                }
            }
            if (reds.isEmpty()) {
                return;
            }
            List<Card> cost = B2P08Support.activeMaterials(ctx, reds, 1, 1, "b2p8_xuehen_cost");
            Card cc = cost.isEmpty() ? reds.get(0) : cost.get(0);
            if (!B2P08Support.discardAny(e, o, cc, "b2p8_xuehen_cost")) {
                return;
            }
            int x = Math.max(1, o.getMaxHp() - o.getHp());
            List<Player> cands = B2P08Support.targetsOrChoose(ctx, B2P08Support.others(st, o, false),
                    1, Math.min(x, B2P08Support.others(st, o, false).size()), "b2p8_xuehen", false);
            if (cands.isEmpty()) {
                return;
            }
            for (Player t : cands) {
                t.setChained(true);
            }
            B2P08Support.safeDamage(e, cands.get(0), o, 1, "fire", cc);
            B2P08Support.addMark(st, B2P08Support.key(215) + "chain:" + o.getSeatId(), cands.size());
            B2P08Support.hit(st, 215, o.getSeatId());
        }
    }

    /** 216 虎啸：造成火焰伤害后，受伤害者摸一张牌且本回合对其用牌无次数限制。 */
    public static final class HuXiaoSkill extends BaseGeneralSkill {
        public HuXiaoSkill() {
            super(216, "虎啸", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getDamage() != null && "fire".equals(ctx.getDamage().getNature());
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getTarget() != null && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(216) + "free:" + ctx.getTarget().getSeatId()
                            + ":" + ctx.getState().getRound()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                Player t = ctx.getTarget();
                if (t != null && !t.isDead()) {
                    B2P08Support.safeDraw(B2P08Support.e(ctx), t, 1);
                    B2P08Support.addMark(st, B2P08Support.key(216) + "free:" + t.getSeatId()
                            + ":" + st.getRound(), 1);
                    B2P08Support.addMark(st, B2P08Support.key(216) + "draw:" + o.getSeatId(), 1);
                    B2P08Support.hit(st, 216, o.getSeatId());
                }
                return;
            }
            ctx.setFlag("unlimitedSha", true);
        }
    }

    /** 217 武继：觉醒技，回合内造成至少 3 点伤害后加体力上限回血并失去虎啸、获得青龙偃月刀。 */
    public static final class WuJiSkill extends BaseGeneralSkill {
        public WuJiSkill() {
            super(217, "武继", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx) || B2P08Support.limitedUsed(ctx.getState(), o.getSeatId(), 217)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
            }
            return ctx.getPhase() == Phase.PLAY && B2P08Support.ownTurn(ctx, o, Phase.PLAY);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                if (ctx.getDamage() != null) {
                    B2P08Support.addMark(st, B2P08Support.key(217) + "dmg:" + o.getSeatId(),
                            ctx.getDamage().getAmount());
                }
                return;
            }
            if (B2P08Support.mark(st, B2P08Support.key(217) + "dmg:" + o.getSeatId()) < 3) {
                return;
            }
            B2P08Support.markLimitedUsed(ctx, o, 217);
            o.setMaxHp(o.getMaxHp() + 1);
            B2P08Support.safeHeal(B2P08Support.e(ctx), o, 1);
            B2P08Support.e(ctx).getSkillEngine().removeGeneralSkill(o.getSeatId(), 216);
            Card blade = B2P02Support.takeFromDiscard(B2P08Support.e(ctx), o,
                    c -> "青龙偃月刀".equals(c.getName()), "b2p8_wuji");
            if (blade != null) {
                B2P08Support.addMark(st, B2P08Support.key(217) + "blade:" + o.getSeatId(), blade.getUid());
            }
            B2P08Support.hit(st, 217, o.getSeatId());
        }
    }

    /** 228 引兵：结束阶段置任意张非基本牌于武将牌上；受到杀/决斗伤害后移去一张。 */
    public static final class YinBingSkill extends BaseGeneralSkill {
        public YinBingSkill() {
            super(228, "引兵", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.DAMAGE_AFTER);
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
            Player t = ctx.getTarget();
            Card c = ctx.getCard();
            return t != null && t.getSeatId() == o.getSeatId() && ctx.getDamage() != null
                    && ctx.getDamage().getAmount() > 0
                    && ((c != null && c.isSha()) || ctx.getPurpose().contains("juedou"));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                List<Card> outside = B2P08Support.outsideOf(o, 228);
                if (!outside.isEmpty()) {
                    Card c = outside.get(0);
                    B2P08Support.removeOutside(o, 228, c);
                    e.getState().getDiscardPile().add(c);
                    B2P08Support.addMark(st, B2P08Support.key(228) + "remove:" + o.getSeatId(), 1);
                    B2P08Support.hit(st, 228, o.getSeatId());
                }
                return;
            }
            if (!B2P08Support.confirm(e, o, o, "b2p8_yinbing", B2P08Support.anchor(ctx, o))) {
                return;
            }
            List<Card> nonBasic = new ArrayList<>();
            for (Card c : e.cardsInHandAndEquip(o)) {
                if (!B2P08Support.isBasic(c)) {
                    nonBasic.add(c);
                }
            }
            List<Card> picked = B2P08Support.chooseAny(e, o.getSeatId(), "b2p8_yinbing_put",
                    nonBasic, 1, nonBasic.size());
            for (Card c : picked) {
                if (B2P08Support.discardAny(e, o, c, "b2p8_yinbing_put")
                        && B2P08Support.putOutside(o, 228, c)) {
                    B2P08Support.addMark(st, B2P08Support.key(228) + "put:" + o.getSeatId(), 1);
                }
            }
            B2P08Support.hit(st, 228, o.getSeatId());
        }
    }

    /** 229 绝地：锁定技，准备阶段选择移去引兵牌摸至上限，或交给低体力角色并回血摸牌。 */
    public static final class JueDiSkill extends BaseGeneralSkill {
        public JueDiSkill() {
            super(229, "绝地", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE
                    && B2P08Support.ownTurn(ctx, o, Phase.PREPARE)
                    && !B2P08Support.outsideOf(o, 228).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            List<Card> outside = new ArrayList<>(B2P08Support.outsideOf(o, 228));
            List<Player> low = new ArrayList<>();
            for (Player p : B2P08Support.others(st, o, false)) {
                if (p.getHp() <= o.getHp()) {
                    low.add(p);
                }
            }
            String choice = B2P08Support.opt(e, o.getSeatId(), "b2p8_juedi_opt",
                    List.of("self_draw", "give_heal"), B2P08Support.anchor(ctx, o));
            if ("give_heal".equals(choice) && !low.isEmpty()) {
                Player t = B2P08Support.targetOrChoose(ctx, low, "b2p8_juedi", false);
                for (Card c : outside) {
                    B2P08Support.removeOutside(o, 228, c);
                    t.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(t, List.of(c), "b2p8_juedi", o);
                }
                B2P08Support.safeHeal(e, t, 1);
                B2P08Support.safeDraw(e, t, outside.size());
                B2P08Support.addMark(st, B2P08Support.key(229) + "give:" + o.getSeatId(), outside.size());
            } else {
                for (Card c : outside) {
                    B2P08Support.removeOutside(o, 228, c);
                    e.getState().getDiscardPile().add(c);
                }
                int need = Math.max(0, o.getMaxHp() - o.getHand().size());
                B2P08Support.safeDraw(e, o, need);
                B2P08Support.addMark(st, B2P08Support.key(229) + "draw:" + o.getSeatId(), need);
            }
            B2P08Support.hit(st, 229, o.getSeatId());
        }
    }

    /** 780 问卦：每名角色出牌阶段限一次，其交你一张牌，你置于牌堆顶/底后双方从另一端摸牌。 */
    public static final class WenGuaSkill extends BaseGeneralSkill {
        public WenGuaSkill() {
            super(780, "问卦", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx) || ctx.getActor() == null
                    || !B2P08Support.ownTurn(ctx, ctx.getActor(), Phase.PLAY)
                    || ctx.getActor().getSeatId() == o.getSeatId()) {
                return false;
            }
            String k = B2P08Support.key(780) + "used:" + ctx.getActor().getSeatId()
                    + ":" + ctx.getState().getRound();
            return "sn_b2p2_wengua8".equals(ctx.getPurpose())
                    && B2P08Support.mark(ctx.getState(), k) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            Player t = ctx.getActor();
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (t == null || t.getHand().isEmpty()) {
                return;
            }
            List<Card> picked = B2P08Support.chooseAny(e, t.getSeatId(), "b2p8_wengua_give",
                    new ArrayList<>(t.getHand()), 1, 1);
            Card c = picked.isEmpty() ? t.getHand().get(0) : picked.get(0);
            if (!B2P08Support.gainFrom(e, o, t, c, "b2p8_wengua")) {
                return;
            }
            String where = B2P08Support.opt(e, o.getSeatId(), "b2p8_wengua_opt",
                    List.of("top", "bottom"), c);
            o.getHand().remove(c);
            if ("bottom".equals(where)) {
                st.getDrawPile().addBottom(c);
                B2P08Support.safeDraw(e, o, 1);
                List<Card> bottom = B2P08Support.drawFromBottom(e, t, 1);
                B2P08Support.addMark(st, B2P08Support.key(780) + "bottom:" + o.getSeatId(),
                        bottom.size());
            } else {
                e.putCardToDrawPileTop(c, o, "b2p8_wengua");
                B2P08Support.drawFromBottom(e, o, 1);
                B2P08Support.safeDraw(e, t, 1);
            }
            B2P08Support.addMark(st, B2P08Support.key(780) + "used:" + t.getSeatId()
                    + ":" + st.getRound(), 1);
            B2P08Support.hit(st, 780, o.getSeatId());
        }
    }

    /** 781 伏诛：男性结束阶段且牌堆<=体力十倍时，依次对其使用牌堆中所有杀后洗牌。 */
    public static final class FuZhuSkill extends BaseGeneralSkill {
        public FuZhuSkill() {
            super(781, "伏诛", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getActor();
            return B2P08Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && t != null && t.getGender() == 1 && t.getSeatId() != o.getSeatId()
                    && !t.isDead() && ctx.getState().getDrawPile().size() <= o.getHp() * 10;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getActor();
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, t, "b2p8_fuzhu", B2P08Support.anchor(ctx, o))) {
                return;
            }
            int cap = st.getSeats().size();
            int used = 0;
            for (Card c : st.getDrawPile().snapshot()) {
                if (used >= cap) {
                    break;
                }
                if (c.isSha() && st.getDrawPile().removeCard(c)) {
                    B2P08Support.safeDamage(e, t, o, 1, "normal", c);
                    st.getDiscardPile().add(c);
                    used++;
                }
            }
            st.getDrawPile().shuffle(new java.util.Random(st.getRound() * 31L + o.getSeatId()));
            B2P08Support.addMark(st, B2P08Support.key(781) + "sha:" + o.getSeatId(), used);
            B2P08Support.hit(st, 781, o.getSeatId());
        }
    }

    /** 815 威虏：锁定技，受他人伤害后来源下回合出牌阶段开始失去体力至 1，回合结束回复。 */
    public static final class WeiLuSkill extends BaseGeneralSkill {
        public WeiLuSkill() {
            super(815, "威虏", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.PHASE_START, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                        && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId();
            }
            if (ctx.getActor() == null) {
                return false;
            }
            String pk = B2P08Support.key(815) + "pending:" + ctx.getActor().getSeatId();
            String lost = B2P08Support.key(815) + "lost:" + ctx.getActor().getSeatId();
            return B2P08Support.mark(ctx.getState(), pk) > 0
                    || B2P08Support.mark(ctx.getState(), lost) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                B2P08Support.addMark(st, B2P08Support.key(815) + "pending:"
                        + ctx.getActor().getSeatId(), 1);
                B2P08Support.hit(st, 815, o.getSeatId());
                return;
            }
            Player src = ctx.getActor();
            String pk = B2P08Support.key(815) + "pending:" + src.getSeatId();
            String lost = B2P08Support.key(815) + "lost:" + src.getSeatId();
            if (ctx.getTiming() == TriggerTiming.PHASE_START && ctx.getPhase() == Phase.PLAY
                    && B2P08Support.mark(st, pk) > 0) {
                int n = Math.max(0, src.getHp() - 1);
                if (n > 0) {
                    B2P08Support.safeLoseHp(e, src, n, "b2p8_weilu");
                }
                B2P08Support.removeMark(st, pk);
                B2P08Support.addMark(st, lost, n);
            } else if (ctx.getTiming() == TriggerTiming.PHASE_END && ctx.getPhase() == Phase.PLAY) {
                int n = (int) B2P08Support.mark(st, lost);
                B2P08Support.removeMark(st, lost);
                if (n > 0 && !src.isDead()) {
                    B2P08Support.safeHeal(e, src, n);
                }
            }
        }
    }

    /** 816 赠刀：限定技，将装备置于其他角色武将牌旁，其造成伤害时移去一张并伤害+1。 */
    public static final class ZengDaoSkill extends BaseGeneralSkill {
        public ZengDaoSkill() {
            super(816, "赠刀", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return ctx.getActor() != null
                        && !B2P08Support.outsideOf(ctx.getActor(), 816).isEmpty();
            }
            return ctx.getPhase() == Phase.PLAY && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P08Support.limitedUsed(ctx.getState(), o.getSeatId(), 816)
                    && B2P08Support.equipCount(o) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                Player src = ctx.getActor();
                List<Card> outside = B2P08Support.outsideOf(src, 816);
                if (!outside.isEmpty()) {
                    Card c = outside.get(0);
                    B2P08Support.removeOutside(src, 816, c);
                    st.getDiscardPile().add(c);
                    ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                    B2P08Support.hit(st, 816, src.getSeatId());
                }
                return;
            }
            if (!B2P08Support.confirm(e, o, o, "b2p8_zengdao", B2P08Support.anchor(ctx, o))) {
                return;
            }
            Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                    "b2p8_zengdao", false);
            if (t == null) {
                return;
            }
            B2P08Support.markLimitedUsed(ctx, o, 816);
            for (EquipSlot slot : EquipSlot.values()) {
                if (o.getEquipment(slot).isPresent()) {
                    Card c = o.getEquipment(slot).get().getCard();
                    if (B2P08Support.discardAny(e, o, c, "b2p8_zengdao")
                            && B2P08Support.putOutside(t, 816, c)) {
                        B2P08Support.addMark(st, B2P08Support.key(816) + "put:" + t.getSeatId(), 1);
                    }
                }
            }
            B2P08Support.hit(st, 816, o.getSeatId());
        }
    }

    /** 817 集军：出牌阶段首次指定自己为使用武器/非装备牌目标后判定，可将判定牌置为方。 */
    public static final class JiJunSkill extends BaseGeneralSkill {
        public JiJunSkill() {
            super(817, "集军", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Card c = ctx.getCard();
            return B2P08Support.aliveOwner(ctx) && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && c != null && ctx.getTargetSeatIds().contains(o.getSeatId())
                    && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(817) + "first:" + o.getSeatId()
                            + ":" + ctx.getState().getRound()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            B2P08Support.addMark(st, B2P08Support.key(817) + "first:" + o.getSeatId()
                    + ":" + st.getRound(), 1);
            if (!B2P08Support.confirm(e, o, o, "b2p8_jijun", ctx.getCard())) {
                return;
            }
            Card judge = e.drawOneForJudgeCard();
            if (judge == null) {
                return;
            }
            e.getState().getDiscardPile().add(judge);
            if (B2P08Support.confirm(e, o, o, "b2p8_jijun_keep", judge)) {
                B2P08Support.putOutside(o, 817, judge);
                B2P08Support.addMark(st, B2P08Support.key(817) + "fang:" + o.getSeatId(), 1);
            }
            B2P08Support.hit(st, 817, o.getSeatId());
        }
    }

    /** 818 方统：结束阶段弃一张牌与至少一张方，点数之和为 36 则对一名其他角色造成 3 点雷电伤害。 */
    public static final class FangTongSkill extends BaseGeneralSkill {
        public FangTongSkill() {
            super(818, "方统", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P08Support.outsideOf(o, 817).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, o, "b2p8_fangtong", B2P08Support.anchor(ctx, o))
                    || o.getHand().isEmpty()) {
                return;
            }
            Card cost = o.getHand().get(0);
            if (!B2P08Support.discard(e, o, cost, "b2p8_fangtong")) {
                return;
            }
            int sum = cost.getNumber();
            for (Card f : new ArrayList<>(B2P08Support.outsideOf(o, 817))) {
                B2P08Support.removeOutside(o, 817, f);
                e.getState().getDiscardPile().add(f);
                sum += f.getNumber();
            }
            if (sum == 36) {
                Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                        "b2p8_fangtong", false);
                if (t != null) {
                    B2P08Support.safeDamage(e, t, o, 3, "thunder", cost);
                    B2P08Support.addMark(st, B2P08Support.key(818) + "thunder:" + o.getSeatId(), 1);
                }
            }
            B2P08Support.hit(st, 818, o.getSeatId());
        }
    }

    /** 275 乱战：使用杀或黑色非延时锦囊可额外选择 X 名目标；目标数小于 X 则 X 清零本局。 */
    public static final class LuanZhanSkill extends BaseGeneralSkill {
        public LuanZhanSkill() {
            super(275, "乱战", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
            }
            Card c = ctx.getCard();
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && c != null && (c.isSha() || (B2P08Support.isBlack(c)
                            && c.isTrick() && !c.isDelayedTrick()))
                    && B2P08Support.mark(ctx.getState(), B2P08Support.key(275) + "zero:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P08Support.key(275) + "dmg:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                if (ctx.getDamage() != null) {
                    B2P08Support.addMark(st, k, 1);
                }
                return;
            }
            int x = (int) B2P08Support.mark(st, k);
            if (ctx.getTargetSeatIds().size() < x) {
                B2P08Support.addMark(st, B2P08Support.key(275) + "zero:" + o.getSeatId(), 1);
                return;
            }
            List<Integer> ids = new ArrayList<>(ctx.getTargetSeatIds());
            for (Player p : B2P08Support.aliveAll(st)) {
                if (ids.size() >= x + 1) {
                    break;
                }
                if (!ids.contains(p.getSeatId())) {
                    ids.add(p.getSeatId());
                }
            }
            ctx.setTargetSeatIds(ids);
            B2P08Support.addMark(st, B2P08Support.key(275) + "extra:" + o.getSeatId(),
                    Math.max(0, ids.size() - 1));
            B2P08Support.hit(st, 275, o.getSeatId());
        }
    }

    /** 204 义从：体力>2 时你到其他角色距离-1；体力<=2 时其他角色到你距离+1。 */
    public static final class YiCongSkill extends BaseGeneralSkill {
        public YiCongSkill() {
            super(204, "义从", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ((o.getHp() > 2 && ctx.getActor().getSeatId() == o.getSeatId())
                    || (o.getHp() <= 2 && ctx.getTarget() != null
                        && ctx.getTarget().getSeatId() == o.getSeatId()
                        && ctx.getActor().getSeatId() != o.getSeatId()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            ctx.addNumeric("distance", o.getHp() > 2 ? -1 : 1);
            B2P08Support.hit(ctx.getState(), 204, o.getSeatId());
        }
    }

    /** 729 趫猛：黑色杀造成伤害后，弃置其一张装备或获得其一张坐骑。 */
    public static final class QiaoMengSkill extends BaseGeneralSkill {
        public QiaoMengSkill() {
            super(729, "趫猛", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCard() != null
                    && ctx.getCard().isSha() && B2P08Support.isBlack(ctx.getCard())
                    && ctx.getDamage() != null && ctx.getDamage().getAmount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (t == null) {
                return;
            }
            for (EquipSlot slot : EquipSlot.values()) {
                if (t.getEquipment(slot).isPresent()) {
                    Card eq = t.getEquipment(slot).get().getCard();
                    String choice = B2P08Support.opt(e, o.getSeatId(), "b2p8_qiaomeng_opt",
                            List.of("discard_equip", "take_mount"), eq);
                    if ("take_mount".equals(choice) && slot != EquipSlot.WEAPON
                            && B2P08Support.gainFrom(e, o, t, eq, "b2p8_qiaomeng")) {
                        B2P08Support.addMark(st, B2P08Support.key(729) + "take:" + o.getSeatId(), 1);
                        B2P08Support.hit(st, 729, o.getSeatId());
                        return;
                    }
                    if (B2P08Support.discardAny(e, t, eq, "b2p8_qiaomeng")) {
                        B2P08Support.addMark(st, B2P08Support.key(729) + "discard:" + o.getSeatId(), 1);
                        B2P08Support.hit(st, 729, o.getSeatId());
                        return;
                    }
                }
            }
        }
    }
}
