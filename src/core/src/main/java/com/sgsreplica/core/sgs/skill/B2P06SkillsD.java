package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** B2-P06 尾段（cid 1729–1735，12 技能）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P06SkillsD {
    private B2P06SkillsD() {
    }

    /** 3600 笛音：锁定技，每失去 7 次牌后获得下一次进弃牌堆的牌；受伤后同体力角色各摸 1。 */
    public static final class DiYinSkill extends BaseGeneralSkill {
        public DiYinSkill() {
            super(3600, "笛音", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_LOST, TriggerTiming.B2_CARD_TO_DISCARD_BATCH, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LOST) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId();
            }
            return !ctx.getCards().isEmpty()
                    && B2P06Support.mark(ctx.getState(), B2P06Support.key(3600) + "lost:" + o.getSeatId()) >= 7;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(3600) + "lost:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.CARD_LOST) {
                B2P06Support.addMark(st, k, 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                for (Player p : B2P06Support.aliveAll(st)) {
                    if (p.getHp() == o.getHp()) {
                        e.drawCards(p, 1);
                    }
                }
                B2P06Support.addMark(st, B2P06Support.key(3600) + "healDraw", 1);
                return;
            }
            Card c = ctx.getCards().get(0);
            if (st.getDiscardPile().remove(c)) {
                o.getHand().add(c);
                e.getSkillEngine().notifyCardGained(o, List.of(c), "diyin6");
                B2P06Support.removeMark(st, k);
                B2P06Support.addMark(st, B2P06Support.key(3600) + "gain", 1);
            }
        }
    }

    /** 3601 博洽：每回合限一次以三张牌当基本牌或非伤害锦囊使用，花色/类型均不同则调整目标手牌并可再发。 */
    public static final class BoQiaSkill extends BaseGeneralSkill {
        public BoQiaSkill() {
            super(3601, "博洽", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_boqia6".equals(ctx.getPurpose())
                    && B2P06Support.mark(ctx.getState(), B2P06Support.key(3601) + "n:" + o.getSeatId()) < 2
                    && o.getHand().size() >= 3;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            List<Card> mats = B2P06Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    3, 3, "b2p6_boqia_cost");
            if (mats.size() < 3) {
                return;
            }
            Set<Suit> suits = new HashSet<>();
            Set<String> types = new HashSet<>();
            for (Card c : mats) {
                suits.add(c.getEffectiveSuit());
                types.add(B2P06Support.cardType(c));
                B2P06Support.discard(e, o, c, "boqia6_cost");
            }
            String pick = B2P06Support.opt(e, o.getSeatId(), "boqia6_opt",
                    List.of("sha", "draw"), B2P06Support.anchor(ctx, o));
            if ("sha".equals(pick)) {
                List<Player> others = B2P06Support.others(st, o, false);
                if (!others.isEmpty()) {
                    B2P06Support.virtualSha(e, o, others.get(0), "boqia6");
                }
            } else {
                e.drawCards(o, 1);
            }
            if (suits.size() == 3 || types.size() == 3) {
                List<Player> targets = new ArrayList<>();
                targets.add(o);
                targets.addAll(B2P06Support.others(st, o, false));
                Player t = B2P06Support.targetOrChoose(ctx, targets, "b2p6_boqia_target", false);
                if (t != null) {
                    int diff = t.getMaxHp() - t.getHand().size();
                    if (diff > 0) {
                        e.drawCards(t, diff);
                    } else if (diff < 0) {
                        for (int i = 0; i < -diff && !t.getHand().isEmpty(); i++) {
                            B2P06Support.discardAny(e, t, t.getHand().get(0), "boqia6_adjust");
                        }
                    }
                }
                B2P06Support.addMark(st, B2P06Support.key(3601) + "allDiff", 1);
            }
            B2P06Support.addMark(st, B2P06Support.key(3601) + "n:" + o.getSeatId(), 1);
        }
    }

    /** 3602 勘律：受伤后可亮牌堆顶四张与手牌，将四种花色各一张交给一名其他角色，自己获得其余。 */
    public static final class KanLvSkill extends BaseGeneralSkill {
        public KanLvSkill() {
            super(3602, "勘律", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P06Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId()
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            if (!B2P06Support.confirm(e, o, o, "b2p6_kanlv", B2P06Support.anchor(ctx, o))) {
                return;
            }
            Player t = B2P06Support.targetOrChoose(ctx,
                    B2P06Support.others(ctx.getState(), o, false), "b2p6_kanlv_target", false);
            if (t == null) {
                return;
            }
            List<Card> shown = e.revealFromDrawPile(4);
            shown.addAll(new ArrayList<>(o.getHand()));
            Set<Suit> seen = new HashSet<>();
            for (Card c : shown) {
                if (seen.add(c.getEffectiveSuit())) {
                    if (o.getHand().remove(c)) {
                        B2P06Support.give(e, o, t, c, "kanlv6_give");
                    } else if (ctx.getState().getDrawPile().removeCard(c)) {
                        t.getHand().add(c);
                        e.getSkillEngine().notifyCardGained(t, List.of(c), "kanlv6_give");
                    }
                }
            }
            for (Card c : shown) {
                if (!o.getHand().contains(c) && !t.getHand().contains(c)) {
                    ctx.getState().getDiscardPile().remove(c);
                    o.getHand().add(c);
                }
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(3602) + "used", 1);
        }
    }

    /** 3603 慎微：使用牌后本回合禁用同花色，指定其他角色为目标则自伤1，濒死可弃同花色手牌当桃。 */
    public static final class ShenWeiSkill extends BaseGeneralSkill {
        private static final Set<SkillEngine> GUARD = java.util.Collections.synchronizedSet(
                java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

        public ShenWeiSkill() {
            super(3603, "慎微", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_TARGET_SELECTED,
                    TriggerTiming.DYING, TriggerTiming.TURN_START);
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
            if (ctx.getTiming() == TriggerTiming.DYING) {
                return B2P06Support.dyingSeat(ctx) == o.getSeatId() && !o.getHand().isEmpty();
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P06Support.removeMark(st, B2P06Support.key(3603) + "suit:" + o.getSeatId());
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DYING) {
                B2P06Support.discard(e, o, o.getHand().get(0), "shenwei6_peach");
                e.healPlayer(o, 1);
                B2P06Support.addMark(st, B2P06Support.key(3603) + "peach", 1);
                return;
            }
            B2P06Support.addMark(st, B2P06Support.key(3603) + "suit:" + o.getSeatId(),
                    ctx.getCard().getEffectiveSuit().ordinal() + 1);
            SkillEngine se = e.getSkillEngine();
            synchronized (GUARD) {
                if (GUARD.contains(se)) {
                    return;
                }
                GUARD.add(se);
            }
            se.addDeclaredPlayGuard((eng, actor, card, mats, stage) -> {
                if (actor == null || card == null || eng.getState() == null || !"play".equals(stage)) {
                    return true;
                }
                int used = eng.getState().getGlobalMark(
                        B2P06Support.key(3603) + "suit:" + actor.getSeatId());
                return used == 0 || used != card.getEffectiveSuit().ordinal() + 1;
            });
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() != o.getSeatId()) {
                e.dealDamage(o, o, 1);
                B2P06Support.addMark(st, B2P06Support.key(3603) + "selfDmg", 1);
            }
        }
    }

    /** 3950 坚垒：装备区花色决定攻击范围加成，集齐四花色时其他角色与你距离 +1。 */
    public static final class JianLeiSkill extends BaseGeneralSkill {
        public JianLeiSkill() {
            super(3950, "坚垒", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.ATTACK_RANGE_CALC, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx) || ctx.getActor() == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ATTACK_RANGE_CALC) {
                return ctx.getActor().getSeatId() == o.getSeatId();
            }
            return ctx.getTiming() == TriggerTiming.DISTANCE_CALC
                    && suitCount(o) >= 4;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.ATTACK_RANGE_CALC) {
                ctx.addNumeric("attackRange", suitCount(o));
            } else {
                ctx.addNumeric("distance", 1);
            }
        }

        private static int suitCount(Player p) {
            Set<Suit> suits = new HashSet<>();
            for (EquipSlot slot : p.getEquipmentSlots().keySet()) {
                if (p.getEquipmentSlots().get(slot) != null) {
                    suits.add(p.getEquipmentSlots().get(slot).getCard().getEffectiveSuit());
                }
            }
            return suits.size();
        }
    }

    /** 3951 踞峙：出牌阶段每种花色限一次将一张手牌置于空装备栏并视为用杀；回合结束可反制。 */
    public static final class JuZhiSkill extends BaseGeneralSkill {
        public JuZhiSkill() {
            super(3951, "踞峙", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                        && "sn_b2p2_juzhi6".equals(ctx.getPurpose())
                        && !o.getHand().isEmpty()
                        && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
            }
            return ctx.getTiming() == TriggerTiming.TURN_END
                    && B2P06Support.mark(ctx.getState(), B2P06Support.key(3951) + "target:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String tk = B2P06Support.key(3951) + "target:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                Player t = st.getSeatById(B2P06Support.mark(st, tk));
                B2P06Support.removeMark(st, tk);
                if (t != null && !t.isDead() && !t.getHand().isEmpty()) {
                    B2P06Support.discardAny(e, t, t.getHand().get(0), "juzhi6_back");
                    B2P06Support.virtualSha(e, t, o, "juzhi6_back");
                }
                return;
            }
            ctx.setFlag("handled", true);
            Player t = B2P06Support.targetOrChoose(ctx, B2P06Support.others(st, o, false),
                    "b2p6_juzhi_target", true);
            List<Card> mats = B2P06Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    1, 1, "b2p6_juzhi_cost");
            if (t == null || mats.isEmpty()) {
                return;
            }
            Card c = mats.get(0);
            String sk = B2P06Support.key(3951) + "suit:" + o.getSeatId() + ":"
                    + c.getEffectiveSuit().ordinal();
            if (B2P06Support.mark(st, sk) > 0) {
                return;
            }
            B2P06Support.addMark(st, sk, 1);
            B2P06Support.discard(e, o, c, "juzhi6_install");
            B2P06Support.addMark(st, tk, t.getSeatId() - B2P06Support.mark(st, tk));
            B2P06Support.virtualSha(e, o, t, "juzhi6");
        }
    }

    /** 3952 攻郡：每回合限一次对其他角色用牌时令其弃牌，并从牌堆获得其未弃花色牌各一张。 */
    public static final class GongJunSkill extends BaseGeneralSkill {
        public GongJunSkill() {
            super(3952, "攻郡", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.DAMAGE_AFTER, TriggerTiming.TURN_START);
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
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getTarget() != null && ctx.getTarget().getSeatId() != o.getSeatId()
                        && B2P06Support.tryOncePerTurn(ctx.getState(), o, 3952);
            }
            if (B2P06Support.mark(ctx.getState(), B2P06Support.key(3953) + "awake:" + o.getSeatId()) == 0) {
                return false;
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getSource() != null && d.getSource().getSeatId() != o.getSeatId()
                    && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId()
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 3952);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P06Support.removeMark(st, B2P06Support.key(3952) + "suits:" + o.getSeatId());
                return;
            }
            Player other = ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED
                    ? ctx.getTarget() : ctx.getDamage().getSource();
            if (other == null || other.isDead()) {
                return;
            }
            Set<Suit> dropped = new HashSet<>();
            Card c = !other.getHand().isEmpty() ? other.getHand().get(0) : null;
            if (c != null) {
                dropped.add(c.getEffectiveSuit());
                B2P06Support.discardAny(e, other, c, "gongjun6_drop");
            }
            String sk = B2P06Support.key(3952) + "suits:" + o.getSeatId();
            for (Suit suit : Suit.values()) {
                if (!dropped.contains(suit) && !st.getDrawPile().isEmpty()) {
                    Card gained = st.getDrawPile().drawBottom();
                    if (gained == null) {
                        break;
                    }
                    o.getHand().add(gained);
                    e.getSkillEngine().notifyCardGained(o, List.of(gained), "gongjun6");
                    int bit = 1 << suit.ordinal();
                    B2P06Support.addMark(st, sk, bit - (B2P06Support.mark(st, sk) & bit));
                    break;
                }
            }
        }
    }

    /** 3953 筑寨：觉醒技，回合结束时若因“攻郡”集齐四种花色，则将“攻郡”扩展为双向。 */
    public static final class ZhuZhaiSkill extends BaseGeneralSkill {
        public ZhuZhaiSkill() {
            super(3953, "筑寨", EnumSet.of(SkillTag.LIMITED, SkillTag.TRIGGERED), 20, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && B2P06Support.mark(ctx.getState(),
                    B2P06Support.key(3953) + "awake:" + o.getSeatId()) == 0
                    && Integer.bitCount(B2P06Support.mark(ctx.getState(),
                    B2P06Support.key(3952) + "suits:" + o.getSeatId())) >= 4;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            B2P06Support.markLimitedUsed(ctx, o, 3953);
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(3953) + "awake:" + o.getSeatId(), 1);
        }
    }

    /** 3984 竞殉：每回合限一次上家或下家受伤时防止并摸1，双方各受自身造成的1点伤害，回合结束各回1。 */
    public static final class JingXun1Skill extends BaseGeneralSkill {
        public JingXun1Skill() {
            super(3984, "竞殉", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return B2P06Support.mark(ctx.getState(),
                        B2P06Support.key(3984) + "heal:" + o.getSeatId()) > 0;
            }
            DamageContext d = ctx.getDamage();
            if (d == null || d.getVictim() == null) {
                return false;
            }
            Player v = d.getVictim();
            if (v.getSeatId() == o.getSeatId()) {
                return false;
            }
            List<Player> seats = B2P06Support.aliveAll(ctx.getState());
            int idx = seats.indexOf(o);
            int vidx = seats.indexOf(v);
            boolean neighbor = idx >= 0 && vidx >= 0
                    && (Math.floorMod(vidx - idx, seats.size()) == 1
                    || Math.floorMod(idx - vidx, seats.size()) == 1);
            return neighbor && B2P06Support.tryOncePerTurn(ctx.getState(), o, 3984);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                B2P06Support.removeMark(st, B2P06Support.key(3984) + "heal:" + o.getSeatId());
                e.healPlayer(o, 1);
                return;
            }
            Player v = ctx.getDamage().getVictim();
            if (v == null || v.isDead()) {
                return;
            }
            ctx.setFlag("prohibited", true);
            e.drawCards(o, 1);
            e.dealDamage(o, o, 1);
            e.dealDamage(v, v, 1);
            B2P06Support.addMark(st, B2P06Support.key(3984) + "used", 1);
            B2P06Support.addMark(st, B2P06Support.key(3984) + "heal:" + o.getSeatId(), 1);
            B2P06Support.addMark(st, B2P06Support.key(3984) + "heal:" + v.getSeatId(), 1);
        }
    }

    /** 3985 荫嗣：限定技，有角色受致命伤害时防止之并令你与其各摸 X 张（X 为竞殉发动次数）。 */
    public static final class YinSiSkill extends BaseGeneralSkill {
        public YinSiSkill() {
            super(3985, "荫嗣", EnumSet.of(SkillTag.LIMITED, SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && !o.isDead()
                    && B2P06Support.dyingSeat(ctx) >= 0
                    && !B2P06Support.limitedUsed(ctx.getState(), o.getSeatId(), 3985);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            Player dying = ctx.getState().getSeatById(B2P06Support.dyingSeat(ctx));
            if (dying == null) {
                return;
            }
            B2P06Support.markLimitedUsed(ctx, o, 3985);
            e.healPlayer(dying, 1);
            int x = Math.max(1, B2P06Support.mark(ctx.getState(), B2P06Support.key(3984) + "used"));
            e.drawCards(o, x);
            e.drawCards(dying, x);
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(3985) + "saved", 1);
        }
    }

    /** 3986 竞殉：每回合限一次有角色受致命伤害时防止并与一名其他角色拼点，各自摸 X 张（X 为体力值）。 */
    public static final class JingXun2Skill extends BaseGeneralSkill {
        public JingXun2Skill() {
            super(3986, "竞殉", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.dyingSeat(ctx) >= 0
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 3986);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            Player dying = ctx.getState().getSeatById(B2P06Support.dyingSeat(ctx));
            if (dying == null) {
                return;
            }
            e.healPlayer(dying, 1);
            int x = Math.max(1, o.getHp());
            e.drawCards(o, x);
            e.drawCards(dying, x);
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(3986) + "saved", 1);
        }
    }

    /** 3987 赈民：每回合首次获得牌时可将等量牌交给一名其他角色，令其摸2或回1，否则你失去1体力。 */
    public static final class ZhenMinSkill extends BaseGeneralSkill {
        public ZhenMinSkill() {
            super(3987, "赈民", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_GAINED, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.TURN_START
                    || (ctx.getTiming() == TriggerTiming.CARD_GAINED
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 3987)
                    && !o.getHand().isEmpty()
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return;
            }
            if (!B2P06Support.confirm(e, o, o, "b2p6_zhenmin", B2P06Support.anchor(ctx, o))) {
                return;
            }
            Player t = B2P06Support.targetOrChoose(ctx,
                    B2P06Support.others(ctx.getState(), o, false), "b2p6_zhenmin_target", false);
            if (t == null || o.getHand().isEmpty()) {
                return;
            }
            Card c = o.getHand().get(0);
            B2P06Support.give(e, o, t, c, "zhenmin6_give");
            int maxHand = 0;
            for (Player p : B2P06Support.aliveAll(ctx.getState())) {
                maxHand = Math.max(maxHand, p.getHand().size());
            }
            boolean top = t.getHand().size() >= maxHand;
            String pick = B2P06Support.opt(e, t.getSeatId(), "zhenmin6_opt",
                    List.of("draw", "heal"), B2P06Support.anchor(ctx, t));
            if (top || "heal".equals(pick)) {
                if (top) {
                    e.dealDamage(o, o, 1);
                } else {
                    e.healPlayer(t, 1);
                }
            } else {
                e.drawCards(t, 2);
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(3987) + "given", 1);
        }
    }
}
