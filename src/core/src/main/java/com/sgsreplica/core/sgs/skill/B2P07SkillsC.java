package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/** B2-P07 后半（cid 420–429，天机/天同，19 新工厂；51/70/795 同 ID 精确复用）实现。 */
public final class B2P07SkillsC {
    private B2P07SkillsC() {
    }

    /** 376 先辅：锁定技，游戏开始时选一名其他角色，其受伤/回血你同步等量。 */
    public static final class XianFuSkill extends BaseGeneralSkill {
        public XianFuSkill() {
            super(376, "先辅", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.DAMAGE_AFTER, TriggerTiming.RECOVER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                return true;
            }
            int seat = B2P07Support.mark(ctx.getState(), B2P07Support.key(376) + "target:" + o.getSeatId());
            Player bind = seat > 0 ? ctx.getState().getSeatById(seat) : null;
            if (bind == null || bind.isDead()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getAmount() > 0 && d.getVictim() != null
                        && d.getVictim().getSeatId() == bind.getSeatId();
            }
            return ctx.getTarget() != null && ctx.getTarget().getSeatId() == bind.getSeatId()
                    && ctx.getNumeric("amount", 0) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P07Support.key(376) + "target:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                List<Player> cands = B2P07Support.others(st, o, false);
                if (cands.isEmpty()) {
                    return;
                }
                Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_xianfu_target", false);
                if (t != null) {
                    st.setGlobalMark(k, t.getSeatId());
                    B2P07Support.addMark(st, B2P07Support.key(376) + "bound", 1);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                int amt = ctx.getDamage().getAmount();
                e.getSkillEngine().notifyHpLose(o, ctx.getDamage().getSource(), amt, ctx.getDamage().getSourceCard());
                o.setHp(Math.max(0, o.getHp() - amt));
                B2P07Support.addMark(st, B2P07Support.key(376) + "syncDamage", amt);
            } else {
                int amt = ctx.getNumeric("amount", 0);
                e.healPlayer(o, amt);
                B2P07Support.addMark(st, B2P07Support.key(376) + "syncHeal", amt);
            }
        }
    }

    /** 377 筹策：受到1点伤害后可判定，黑弃一名角色区域一张牌，红令一名角色摸1（先辅对象摸2）。 */
    public static final class ChouCeSkill extends BaseGeneralSkill {
        public ChouCeSkill() {
            super(377, "筹策", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P07Support.aliveOwner(ctx) && d != null && d.getAmount() == 1
                    && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_chouce", ctx.getDamage().getSourceCard())) {
                return;
            }
            Card flipped = e.drawOneForJudgeCard();
            if (flipped == null) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, B2P07Support.aliveAll(st),
                    "b2p7_chouce_target", B2P07Support.isBlackSuit(flipped.getEffectiveSuit()));
            if (t == null) {
                return;
            }
            if (B2P07Support.isBlackSuit(flipped.getEffectiveSuit())) {
                Card c = B2P07Support.firstEquip(t) != null ? B2P07Support.firstEquip(t) : B2P07Support.firstHand(t);
                if (c != null && B2P07Support.discardAny(e, t, c, "chouce7_drop")) {
                    B2P07Support.addMark(st, B2P07Support.key(377) + "drop", 1);
                }
            } else {
                int bind = st.getGlobalMark(B2P07Support.key(376) + "target:" + o.getSeatId());
                int n = t.getSeatId() == bind ? 2 : 1;
                e.drawCards(t, n);
                B2P07Support.addMark(st, B2P07Support.key(377) + "draw", n);
            }
        }
    }

    /** 763 殚心：每当受到伤害后，可摸一张牌或修改矫诏。 */
    public static final class DanXinSkill extends BaseGeneralSkill {
        public DanXinSkill() {
            super(763, "殚心", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P07Support.aliveOwner(ctx) && d != null && d.getAmount() > 0
                    && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_danxin", ctx.getDamage().getSourceCard())) {
                return;
            }
            String pick = B2P07Support.opt(e, o.getSeatId(), "danxin7_opt", List.of("draw", "modify"),
                    ctx.getDamage().getSourceCard());
            if ("modify".equals(pick)) {
                B2P07Support.addMark(st, B2P07Support.key(763) + "modify:" + o.getSeatId(), 1);
            } else {
                e.drawCards(o, 1);
                B2P07Support.addMark(st, B2P07Support.key(763) + "draw", 1);
            }
        }
    }

    /** 762 矫诏：出牌阶段限一次，展示一张手牌并令距离最近角色声明基本牌，本回合可当此牌使用。 */
    public static final class JiaoZhaoSkill extends BaseGeneralSkill {
        public JiaoZhaoSkill() {
            super(762, "矫诏", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.TURN_END);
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
            return B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_jiaozhao7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 762)
                    && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P07Support.key(762) + "declared:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                B2P07Support.removeMark(st, k);
                return;
            }
            ctx.setFlag("handled", true);
            List<Card> pick = B2P07Support.activeMaterials(ctx, new ArrayList<>(o.getHand()), 1, 1,
                    "b2p7_jiaozhao_show");
            if (pick.isEmpty()) {
                return;
            }
            boolean modified = st.getGlobalMark(B2P07Support.key(763) + "modify:" + o.getSeatId()) > 0;
            List<String> opts = modified
                    ? List.of("杀", "桃", "闪", "酒", "无中生有", "过河拆桥")
                    : List.of("杀", "桃", "闪", "酒");
            String declared = B2P07Support.opt(e, o.getSeatId(), "jiaozhao7_declare", opts, pick.get(0));
            st.setGlobalMark(k, 1);
            ctx.put("declaredCardName", declared);
        }
    }

    /** 805 散文：获得牌时若手中有同名牌，弃置获得的同名牌并摸弃牌数两倍（每回合限一次）。 */
    public static final class SanWenSkill extends BaseGeneralSkill {
        private static final Set<SkillEngine> GUARD = Collections.synchronizedSet(
                Collections.newSetFromMap(new WeakHashMap<>()));

        public SanWenSkill() {
            super(805, "散文", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_GAINED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCards().size() >= 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            SkillEngine se = e.getSkillEngine();
            synchronized (GUARD) {
                if (GUARD.contains(se) || !B2P07Support.tryOncePerTurn(st, o, 805)) {
                    return;
                }
                GUARD.add(se);
                try {
                    if (!B2P07Support.confirm(e, o, o, "b2p7_sanwen", ctx.getCard())) {
                        return;
                    }
                    int n = 0;
                    for (Card gained : new ArrayList<>(ctx.getCards())) {
                        if (o.getHand().contains(gained) && B2P07Support.discard(e, o, gained, "sanwen7_drop")) {
                            n++;
                        }
                    }
                    if (n > 0) {
                        e.drawCards(o, n * 2);
                        B2P07Support.addMark(st, B2P07Support.key(805) + "draw", n * 2);
                    }
                } finally {
                    GUARD.remove(se);
                }
            }
        }
    }

    /** 806 七哀：限定技，进入濒死状态时可令其他每名角色交给你一张牌。 */
    public static final class QiAiSkill extends BaseGeneralSkill {
        public QiAiSkill() {
            super(806, "七哀", EnumSet.of(SkillTag.LIMITED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.dyingSeat(ctx) == o.getSeatId()
                    && !B2P07Support.limitedUsed(ctx.getState(), o.getSeatId(), 806);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_qiai", B2P07Support.anchor(ctx, o))) {
                return;
            }
            B2P07Support.markLimitedUsed(ctx, o, 806);
            int n = 0;
            for (Player p : B2P07Support.others(st, o, false)) {
                if (!p.getHand().isEmpty() && B2P07Support.gainFrom(e, o, p, p.getHand().get(0), "qiai7_take")) {
                    n++;
                }
            }
            B2P07Support.addMark(st, B2P07Support.key(806) + "taken", n);
        }
    }

    /** 807 登楼：限定技，结束阶段若无手牌，观看牌堆顶四张获得非基本牌，基本牌不能使用则弃置。 */
    public static final class DengLouSkill extends BaseGeneralSkill {
        public DengLouSkill() {
            super(807, "登楼", EnumSet.of(SkillTag.LIMITED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, o, Phase.PLAY) && o.getHand().isEmpty()
                    && !B2P07Support.limitedUsed(ctx.getState(), o.getSeatId(), 807);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_denglou", B2P07Support.anchor(ctx, o))) {
                return;
            }
            B2P07Support.markLimitedUsed(ctx, o, 807);
            List<Card> top = e.revealFromDrawPile(Math.min(4, st.getDrawPile().size()));
            int gained = 0, dropped = 0;
            for (Card c : top) {
                if (B2P07Support.isBasic(c)) {
                    st.getDiscardPile().add(c);
                    dropped++;
                } else {
                    o.getHand().add(c);
                    gained++;
                }
            }
            if (gained > 0) {
                e.getSkillEngine().notifyCardGained(o, top.stream().filter(c -> !B2P07Support.isBasic(c)).toList(),
                        "denglou7_gain");
            }
            B2P07Support.addMark(st, B2P07Support.key(807) + "gain", gained);
            B2P07Support.addMark(st, B2P07Support.key(807) + "drop", dropped);
        }
    }

    /** 796 通博：摸牌阶段结束后可用任意张牌替换等量“书”，若书含四花色则全交给其他角色。 */
    public static final class TongBoSkill extends BaseGeneralSkill {
        public TongBoSkill() {
            super(796, "通博", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.DRAW
                    && B2P07Support.ownTurn(ctx, o, Phase.DRAW);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Card> oldBooks = new ArrayList<>(B2P07Support.outsideOf(o, 795));
            if (oldBooks.isEmpty()
                    || !B2P07Support.confirm(e, o, o, "b2p7_tongbo", B2P07Support.anchor(ctx, o))) {
                return;
            }
            List<Card> pick = B2P07Support.chooseAny(e, o.getSeatId(), "b2p7_tongbo_pick",
                    new ArrayList<>(o.getHand()), 0, Math.min(oldBooks.size(), o.getHand().size()));
            List<Card> back = new ArrayList<>();
            for (int i = 0; i < pick.size() && i < oldBooks.size(); i++) {
                Card out = oldBooks.get(i);
                if (B2P07Support.removeOutside(o, 795, out)) {
                    e.getSkillEngine().notifyCardOutsideChange(o, 795, out, "in", "tongbo7_swap_out");
                    back.add(out);
                }
            }
            for (Card c : pick) {
                if (o.getHand().remove(c)) {
                    c.clearConvertView();
                    B2P07Support.putOutside(o, 795, c);
                    e.getSkillEngine().notifyCardOutsideChange(o, 795, c, "out", "tongbo7_swap_in");
                }
            }
            if (!back.isEmpty()) {
                o.getHand().addAll(back);
                e.getSkillEngine().notifyCardGained(o, back, "tongbo7_back");
            }
            Set<Suit> suits = new HashSet<>();
            for (Card c : B2P07Support.outsideOf(o, 795)) {
                suits.add(c.getEffectiveSuit());
            }
            suits.remove(Suit.UNKNOWN);
            if (suits.size() >= 4) {
                List<Player> cands = B2P07Support.others(st, o, false);
                if (!cands.isEmpty()) {
                    Player t = cands.get(Math.floorMod(o.getSeatId() + st.getRound(), cands.size()));
                    int n = 0;
                    for (Card c : new ArrayList<>(B2P07Support.outsideOf(o, 795))) {
                        if (B2P07Support.removeOutside(o, 795, c)) {
                            t.getHand().add(c);
                            e.getSkillEngine().notifyCardOutsideChange(o, 795, c, "in", "tongbo7_give_out");
                            e.getSkillEngine().notifyCardGained(t, List.of(c), "tongbo7_give", o);
                            n++;
                        }
                    }
                    B2P07Support.addMark(st, B2P07Support.key(796) + "give", n);
                }
            }
            B2P07Support.addMark(st, B2P07Support.key(796) + "swap", back.size());
        }
    }

    /** 250 良助：一名角色于出牌阶段内回复体力后，可选摸1或令其摸2。 */
    public static final class LiangZhuSkill extends BaseGeneralSkill {
        public LiangZhuSkill() {
            super(250, "良助", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.RECOVER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() != o.getSeatId()
                    && ctx.getState().getPhase() == Phase.PLAY && ctx.getNumeric("amount", 0) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, t, "b2p7_liangzhu", B2P07Support.anchor(ctx, o))) {
                return;
            }
            String pick = B2P07Support.opt(e, o.getSeatId(), "liangzhu7_opt", List.of("self", "target"),
                    B2P07Support.anchor(ctx, o));
            if ("target".equals(pick)) {
                e.drawCards(t, 2);
                B2P07Support.addMark(st, B2P07Support.key(250) + "helped:" + t.getSeatId(), 1);
                B2P07Support.addMark(st, B2P07Support.key(250) + "gift", 2);
            } else {
                e.drawCards(o, 1);
                B2P07Support.addMark(st, B2P07Support.key(250) + "self", 1);
            }
        }
    }

    /** 251 返乡：觉醒技，准备阶段若有受伤且被良助令摸牌的角色，上限+1回1，失去良助获得枭姬。 */
    public static final class FanXiangSkill extends BaseGeneralSkill {
        public FanXiangSkill() {
            super(251, "返乡", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx) || ctx.getPhase() != Phase.PREPARE
                    || !B2P07Support.ownTurn(ctx, o, Phase.PREPARE)
                    || B2P07Support.mark(ctx.getState(), B2P07Support.key(251) + "awaken:" + o.getSeatId()) > 0) {
                return false;
            }
            GameState st = ctx.getState();
            for (Player p : B2P07Support.aliveAll(st)) {
                if (p.getHp() < p.getMaxHp()
                        && st.getGlobalMark(B2P07Support.key(250) + "helped:" + p.getSeatId()) > 0) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            o.setMaxHp(o.getMaxHp() + 1);
            e.healPlayer(o, 1);
            e.getSkillEngine().removeGeneralSkill(o.getSeatId(), 250);
            e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 41);
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(251) + "awaken:" + o.getSeatId(), 1);
        }
    }

    /** 462 无言：锁定技，锦囊牌造成的伤害（造成或受到）均防止。 */
    public static final class WuYan7Skill extends BaseGeneralSkill {
        public WuYan7Skill() {
            super(462, "无言", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            if (!B2P07Support.aliveOwner(ctx) || d == null || d.getSourceCard() == null) {
                return false;
            }
            Card c = d.getSourceCard();
            boolean trick = !B2P07Support.isBasic(c) && !B2P07Support.isEquip(c);
            return trick && ((d.getSource() != null && d.getSource().getSeatId() == o.getSeatId())
                    || (d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.getDamage().prevent();
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(462) + "prevent", 1);
        }
    }

    /** 463 举荐：结束阶段弃一张非基本牌令一名其他角色选摸2/回1/复原武将牌。 */
    public static final class JuJianSkill extends BaseGeneralSkill {
        public JuJianSkill() {
            super(463, "举荐", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && B2P07Support.findHand(o, c -> !B2P07Support.isBasic(c)) != null
                    && !B2P07Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_jujian", B2P07Support.anchor(ctx, o))) {
                return;
            }
            Card cost = B2P07Support.findHand(o, c -> !B2P07Support.isBasic(c));
            if (cost == null || !B2P07Support.discard(e, o, cost, "jujian7_cost")) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, B2P07Support.others(st, o, false),
                    "b2p7_jujian_target", false);
            if (t == null) {
                return;
            }
            String pick = B2P07Support.opt(e, t.getSeatId(), "jujian7_opt", List.of("draw", "heal", "reset"),
                    B2P07Support.anchor(ctx, t));
            if ("heal".equals(pick)) {
                e.healPlayer(t, 1);
            } else if ("reset".equals(pick)) {
                t.setFaceDown(false);
                for (String k : new ArrayList<>(st.getGlobalMarks().keySet())) {
                    if (k.startsWith("tm:") && k.contains(":" + t.getSeatId() + ":")) {
                        st.removeGlobalMark(k);
                    }
                }
                B2P07Support.addMark(st, B2P07Support.key(463) + "reset", 1);
            } else {
                e.drawCards(t, 2);
            }
            B2P07Support.addMark(st, B2P07Support.key(463) + "used", 1);
        }
    }

    /** 808 过论：出牌阶段限一次，展示一名其他角色手牌并选自己一张牌比点数，小者换牌并摸1。 */
    public static final class GuoLunSkill extends BaseGeneralSkill {
        public GuoLunSkill() {
            super(808, "过论", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_guolun7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 808)
                    && !o.getHand().isEmpty() && !B2P07Support.others(ctx.getState(), o, true).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            Player t = B2P07Support.targetOrChoose(ctx, B2P07Support.others(st, o, true),
                    "b2p7_guolun_target", false);
            if (t == null || t.getHand().isEmpty()) {
                return;
            }
            Card theirs = t.getHand().get(0);
            List<Card> pick = B2P07Support.activeMaterials(ctx, new ArrayList<>(o.getHand()), 1, 1,
                    "b2p7_guolun_cost");
            if (pick.isEmpty()) {
                return;
            }
            Card mine = pick.get(0);
            boolean iWin = mine.getNumber() > theirs.getNumber();
            o.getHand().remove(mine);
            t.getHand().remove(theirs);
            o.getHand().add(theirs);
            t.getHand().add(mine);
            if (iWin) {
                e.drawCards(o, 1);
            } else {
                e.drawCards(t, 1);
            }
            B2P07Support.addMark(st, B2P07Support.key(808) + (iWin ? "win" : "lose"), 1);
        }
    }

    /** 809 送丧：限定技，其他角色死亡时若已受伤回1，否则上限+1，获得展骥。 */
    public static final class SongSangSkill extends BaseGeneralSkill {
        public SongSangSkill() {
            super(809, "送丧", EnumSet.of(SkillTag.LIMITED), 20, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() != o.getSeatId()
                    && !B2P07Support.limitedUsed(ctx.getState(), o.getSeatId(), 809);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            if (!B2P07Support.confirm(e, o, ctx.getTarget(), "b2p7_songsang", B2P07Support.anchor(ctx, o))) {
                return;
            }
            B2P07Support.markLimitedUsed(ctx, o, 809);
            if (o.getHp() < o.getMaxHp()) {
                e.healPlayer(o, 1);
                B2P07Support.addMark(ctx.getState(), B2P07Support.key(809) + "heal", 1);
            } else {
                o.setMaxHp(o.getMaxHp() + 1);
                B2P07Support.addMark(ctx.getState(), B2P07Support.key(809) + "grow", 1);
            }
            e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 810);
        }
    }

    /** 810 展骥（送丧派生）：锁定技，出牌阶段内因摸牌（非本技能）得到牌时再摸一张。 */
    public static final class ZhanJiSkill extends BaseGeneralSkill {
        private static final Set<SkillEngine> GUARD = Collections.synchronizedSet(
                Collections.newSetFromMap(new WeakHashMap<>()));

        public ZhanJiSkill() {
            super(810, "展骥", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_GAINED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            return B2P07Support.aliveOwner(ctx) && "draw".equals(ctx.getPurpose())
                    && st.getPhase() == Phase.PLAY && st.getCurrentPlayer() != null
                    && st.getCurrentPlayer().getSeatId() == o.getSeatId()
                    && !GUARD.contains(ctx.getEngine().getSkillEngine());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            Player o = ownerOf(ctx);
            GUARD.add(e.getSkillEngine());
            try {
                e.drawCards(o, 1);
            } finally {
                GUARD.remove(e.getSkillEngine());
            }
            B2P07Support.addMark(st, B2P07Support.key(810) + "draw:" + o.getSeatId(), 1);
        }
    }

    /** 282 决死：出牌阶段弃杀并选攻击范围内角色，其弃1；若非杀且体力≤其，视为使用决斗。 */
    public static final class JueSiSkill extends BaseGeneralSkill {
        public JueSiSkill() {
            super(282, "决死", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_juesi7".equals(ctx.getPurpose())
                    && B2P07Support.findHand(o, Card::isSha) != null
                    && !B2P07Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Card> mats = B2P07Support.activeMaterials(ctx, new ArrayList<>(o.getHand()), 1, 1,
                    "b2p7_juesi_cost");
            if (mats.isEmpty() || !mats.get(0).isSha()) {
                return;
            }
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P07Support.others(st, o, false)) {
                if (com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(st, o, p) <= o.getAttackRange()) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_juesi_target", true);
            if (t == null) {
                return;
            }
            B2P07Support.discard(e, o, mats.get(0), "juesi7_cost");
            Card dropped = B2P07Support.firstHand(t);
            if (dropped != null && B2P07Support.discard(e, t, dropped, "juesi7_drop")) {
                if (!dropped.isSha() && o.getHp() <= t.getHp()) {
                    Card duel = e.newVirtualCardMeta(Card.SPELL_JUEDOU, "决斗");
                    e.playExternalCard(o, duel, List.of(t.getSeatId()), "juesi7_duel");
                    B2P07Support.addMark(st, B2P07Support.key(282) + "duel", 1);
                }
                B2P07Support.addMark(st, B2P07Support.key(282) + "drop", 1);
            }
        }
    }

    /** 264 陈情：每轮限一次，角色濒死时令另一名其他角色摸4弃4，四花色不同则视为用桃。 */
    public static final class ChenQingSkill extends BaseGeneralSkill {
        public ChenQingSkill() {
            super(264, "陈情", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            int dying = B2P07Support.dyingSeat(ctx);
            if (!B2P07Support.aliveOwner(ctx) || dying < 0 || dying == o.getSeatId()) {
                return false;
            }
            GameState st = ctx.getState();
            String k = B2P07Support.key(264) + "round:" + o.getSeatId() + ":" + st.getRound();
            return st.getGlobalMark(k) == 0 && B2P07Support.others(st, o, false).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            int dying = B2P07Support.dyingSeat(ctx);
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P07Support.aliveAll(st)) {
                if (p.getSeatId() != o.getSeatId() && p.getSeatId() != dying) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty() || !B2P07Support.confirm(e, o, o, "b2p7_chenqing", B2P07Support.anchor(ctx, o))) {
                return;
            }
            st.setGlobalMark(B2P07Support.key(264) + "round:" + o.getSeatId() + ":" + st.getRound(), 1);
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_chenqing_target", false);
            if (t == null) {
                return;
            }
            e.drawCards(t, 4);
            List<Card> drop = new ArrayList<>(t.getHand().subList(0, Math.min(4, t.getHand().size())));
            int distinct = 0;
            for (Card c : drop) {
                B2P07Support.discard(e, t, c, "chenqing7_drop");
            }
            java.util.Set<Suit> suits = java.util.EnumSet.noneOf(Suit.class);
            for (Card c : drop) {
                suits.add(c.getEffectiveSuit());
            }
            distinct = suits.size();
            B2P07Support.addMark(st, B2P07Support.key(264) + "distinct", distinct);
            if (drop.size() == 4 && distinct == 4) {
                Player victim = st.getSeatById(dying);
                if (victim != null && !victim.isDead()) {
                    e.healPlayer(victim, 1);
                    B2P07Support.addMark(st, B2P07Support.key(264) + "peach", 1);
                }
            }
        }
    }

    /** 265 默识：结束阶段可将一张手牌当本出牌阶段使用过的前两张基本/普通锦囊牌使用。 */
    public static final class MoShiSkill extends BaseGeneralSkill {
        public MoShiSkill() {
            super(265, "默识", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, o, Phase.PLAY) && !o.getHand().isEmpty()
                    && o.getTurnUsedCardCount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_moshi", B2P07Support.anchor(ctx, o))) {
                return;
            }
            List<Card> pick = B2P07Support.chooseAny(e, o.getSeatId(), "b2p7_moshi_pick",
                    new ArrayList<>(o.getHand()), 1, Math.min(2, o.getHand().size()));
            int n = 0;
            for (Card c : pick) {
                B2P07Support.discard(e, o, c, "moshi7_cast");
                n++;
            }
            B2P07Support.addMark(st, B2P07Support.key(265) + "cast", n);
        }
    }

    /** 255 困奋：锁定技，结束阶段失去1点体力并摸两张牌。 */
    public static final class KunFenSkill extends BaseGeneralSkill {
        public KunFenSkill() {
            super(255, "困奋", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, o, Phase.PLAY);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (o.getHp() > 1) {
                e.getSkillEngine().notifyHpLose(o, o, 1, null);
                o.setHp(o.getHp() - 1);
                B2P07Support.addMark(st, B2P07Support.key(255) + "lose", 1);
            }
            e.drawCards(o, 2);
            B2P07Support.addMark(st, B2P07Support.key(255) + "draw", 2);
        }
    }

    /** 257 逢亮：觉醒技，进入濒死时上限-1且体力回至2，获得挑衅并将困奋改为非锁定。 */
    public static final class FengLiangSkill extends BaseGeneralSkill {
        public FengLiangSkill() {
            super(257, "逢亮", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.dyingSeat(ctx) == o.getSeatId()
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(257) + "awaken:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            o.setMaxHp(Math.max(1, o.getMaxHp() - 1));
            o.setHp(Math.min(2, o.getMaxHp()));
            e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 125);
            B2P07Support.addMark(st, B2P07Support.key(257) + "awaken:" + o.getSeatId(), 1);
        }
    }
}
