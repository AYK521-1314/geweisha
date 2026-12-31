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

/** B2-P09 末段（cid 700–708 逐鹿天下 11 技能）实现，全部经 SkillEngine 钩子落地。 */
public final class B2P09SkillsD {
    private B2P09SkillsD() {
    }

    /** 2881 遣信：出牌阶段限一次埋“信”，获信者摸至 4，他人获信你摸 1。 */
    public static final class QianXinSkill extends BaseGeneralSkill {
        public QianXinSkill() {
            super(2881, "遣信", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_GAINED);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                return !ctx.getCards().isEmpty() && hasXin(ctx.getCards());
            }
            return B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_qianxin9".equals(ctx.getPurpose())
                    && B2P09Support.tryOncePerTurn(ctx.getState(), o, 2881);
        }
        static boolean hasXin(List<Card> cards) {
            for (Card c : cards) {
                if ((int) c.getViewBonusAmount() == 999) {
                    return true;
                }
            }
            return false;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                Player actor = ctx.getActor();
                if (actor != null && actor.getSeatId() == o.getSeatId()) {
                    B2P09Support.safeDraw(e, o, Math.max(0, 4 - o.getHand().size()));
                } else {
                    B2P09Support.safeDraw(e, o, 1);
                }
                B2P09Support.hit(st, 2881, o.getSeatId());
                return;
            }
            if (B2P09Support.mark(st, B2P09Support.key(2881) + "letter") == 0
                    && !st.getDrawPile().isEmpty()) {
                Card letter = st.getDrawPile().peekTop();
                letter.setViewBonusAmount(999);
                B2P09Support.addMark(st, B2P09Support.key(2881) + "letter", letter.getUid());
                B2P09Support.hit(st, 2881, o.getSeatId());
            }
        }
    }

    /** 2882 镇行：结束阶段或受伤后看堆顶 3 张，获唯一花色牌其余置回堆顶。 */
    public static final class ZhenXingSkill extends BaseGeneralSkill {
        public ZhenXingSkill() {
            super(2882, "镇行", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.DAMAGE_AFTER);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && ((ctx.getTiming() == TriggerTiming.PHASE_END && ctx.getPhase() == Phase.PLAY
                            && B2P09Support.ownTurn(ctx, o, Phase.PLAY))
                        || (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER
                            && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_zhenxing", B2P09Support.anchor(ctx, o))) {
                return;
            }
            List<Card> top = B2P09Support.peekTop(e, 3);
            Card pick = null;
            for (Card c : top) {
                boolean unique = true;
                for (Card other : top) {
                    if (other != c && B2P09Support.suit(other) == B2P09Support.suit(c)) {
                        unique = false;
                        break;
                    }
                }
                if (unique) {
                    pick = c;
                    break;
                }
            }
            if (pick == null && !top.isEmpty()) {
                pick = top.get(0);
            }
            final Card finalPick = pick;
            if (finalPick != null && st.getDrawPile().removeCard(finalPick)) {
                o.getHand().add(finalPick);
                e.getSkillEngine().notifyCardGained(o, List.of(finalPick), "b2p9_zhenxing");
                st.getDrawPile().reorderTop(List.of(), new ArrayList<>(top.stream()
                        .filter(c -> c.getUid() != finalPick.getUid()).toList()));
                B2P09Support.hit(st, 2882, o.getSeatId());
            }
        }
    }

    /** 2879 遣信（一号）：埋“信”后目标获信二选一摸至 4 或随机弃 2。 */
    public static final class QianXinOneSkill extends BaseGeneralSkill {
        public QianXinOneSkill() {
            super(2879, "遣信", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_GAINED);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.CARD_GAINED
                    ? QianXinSkill.hasXin(ctx.getCards())
                    : B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                        && "sn_b2p2_qianxin707".equals(ctx.getPurpose())
                        && B2P09Support.tryOncePerTurn(ctx.getState(), o, 2879);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                Player actor = ctx.getActor();
                if (actor != null && actor.getSeatId() == (int) B2P09Support.mark(st,
                        B2P09Support.key(2879) + "watched")) {
                    String opt = B2P09Support.opt(e, actor.getSeatId(), "b2p9_qianxin1_opt",
                            List.of("draw4", "discard2"), B2P09Support.anchor(ctx, o));
                    if ("draw4".equals(opt)) {
                        B2P09Support.safeDraw(e, o, Math.max(0, 4 - o.getHand().size()));
                    } else {
                        for (int i = 0; i < 2 && !o.getHand().isEmpty(); i++) {
                            B2P09Support.discard(e, o, o.getHand().get(0), "b2p9_qianxin1");
                        }
                    }
                    B2P09Support.hit(st, 2879, o.getSeatId());
                }
                return;
            }
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                    "b2p9_qianxin1", false);
            if (t != null && !st.getDrawPile().isEmpty()) {
                B2P09Support.addMark(st, B2P09Support.key(2879) + "watched", t.getSeatId());
                Card letter = st.getDrawPile().peekTop();
                letter.setViewBonusAmount(999);
                B2P09Support.addMark(st, B2P09Support.key(2879) + "letter", letter.getUid());
                B2P09Support.hit(st, 2879, o.getSeatId());
            }
        }
    }

    /** 2880 镇行（一号）：结束阶段或受伤后看堆顶 3 张，获得其中一种花色的所有牌。 */
    public static final class ZhenXingOneSkill extends BaseGeneralSkill {
        public ZhenXingOneSkill() {
            super(2880, "镇行", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.DAMAGE_AFTER);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && ((ctx.getTiming() == TriggerTiming.PHASE_END && ctx.getPhase() == Phase.PLAY
                            && B2P09Support.ownTurn(ctx, o, Phase.PLAY))
                        || (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER
                            && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_zhenxing1", B2P09Support.anchor(ctx, o))) {
                return;
            }
            List<Card> top = B2P09Support.peekTop(e, 3);
            if (top.isEmpty()) {
                return;
            }
            Suit suit = B2P09Support.suit(top.get(0));
            int got = 0;
            for (Card c : top) {
                if (B2P09Support.suit(c) == suit && st.getDrawPile().removeCard(c)) {
                    o.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_zhenxing1");
                    got++;
                }
            }
            B2P09Support.addMark(st, B2P09Support.key(2880) + "gain:" + o.getSeatId(), got);
            B2P09Support.hit(st, 2880, o.getSeatId());
        }
    }

    /** 1314 图南：出牌阶段限一次令对方看堆顶牌并使用或当杀使用。 */
    public static final class TuNanSkill extends BaseGeneralSkill {
        public TuNanSkill() {
            super(1314, "图南", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_tunan9".equals(ctx.getPurpose())
                    && B2P09Support.tryOncePerTurn(ctx.getState(), o, 1314);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                    "b2p9_tunan", false);
            if (t == null || st.getDrawPile().isEmpty()) {
                return;
            }
            Card top = st.getDrawPile().peekTop();
            String opt = B2P09Support.opt(e, t.getSeatId(), "b2p9_tunan_opt",
                    List.of("play", "as_sha"), top);
            Card drawn = st.getDrawPile().draw(1).get(0);
            if ("as_sha".equals(opt)) {
                drawn.applyConvertView(Card.SPELL_SHA, "杀", "normal", "b2p9_tunan");
                t.getHand().add(drawn);
            } else {
                t.getHand().add(drawn);
            }
            e.getSkillEngine().notifyCardGained(t, List.of(drawn), "b2p9_tunan", o);
            B2P09Support.addMark(st, B2P09Support.key(1314) + "opt:" + o.getSeatId(), opt.hashCode());
            B2P09Support.hit(st, 1314, o.getSeatId());
        }
    }

    /** 2705 闭境：结束阶段标记至多两张手牌，准备阶段重铸；回合外失去则当前角色弃二。 */
    public static final class BiJingSkill extends BaseGeneralSkill {
        public BiJingSkill() {
            super(2705, "闭境", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.CARD_LOST, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getPhase() == Phase.PLAY && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                        && !o.getHand().isEmpty();
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PREPARE && B2P09Support.ownTurn(ctx, o, Phase.PREPARE);
            }
            for (Card c : ctx.getCards()) {
                if (B2P09Support.mark(ctx.getState(), B2P09Support.key(2705)
                        + "mark:" + o.getSeatId() + ":" + c.getUid()) > 0) {
                    return true;
                }
            }
            return false;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                List<Card> picked = B2P09Support.chooseAny(e, o.getSeatId(), "b2p9_bijing_mark",
                        new ArrayList<>(o.getHand()), 1, Math.min(2, o.getHand().size()));
                for (Card c : picked) {
                    B2P09Support.addMark(st, B2P09Support.key(2705)
                            + "mark:" + o.getSeatId() + ":" + c.getUid(), 1);
                }
            } else if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                String prefix = B2P09Support.key(2705) + "mark:" + o.getSeatId() + ":";
                for (String k : new ArrayList<>(st.getGlobalMarks().keySet())) {
                    if (k.startsWith(prefix)) {
                        st.removeGlobalMark(k);
                        B2P09Support.safeDraw(e, o, 1);
                    }
                }
            } else {
                Player cur = st.getCurrentPlayer();
                if (cur != null) {
                    for (int i = 0; i < 2 && !cur.getHand().isEmpty(); i++) {
                        B2P09Support.discard(e, cur, cur.getHand().get(0), "b2p9_bijing");
                    }
                    B2P09Support.addMark(st, B2P09Support.key(2705) + "lose:" + o.getSeatId(), 1);
                }
            }
            B2P09Support.hit(st, 2705, o.getSeatId());
        }
    }

    /** 1316 浮海：展示手牌与上/下家比点，胜则连挑，负则对方弃牌双方摸 X。 */
    public static final class FuHaiSkill extends BaseGeneralSkill {
        public FuHaiSkill() {
            super(1316, "浮海", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_fuhai9".equals(ctx.getPurpose())
                    && !o.getHand().isEmpty()
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(1316)
                            + "off:" + o.getSeatId() + ":" + ctx.getState().getRound()) == 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            List<Card> picked = B2P09Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    1, 1, "b2p9_fuhai");
            if (picked.isEmpty()) {
                return;
            }
            Card mine = picked.get(0);
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, true),
                    "b2p9_fuhai", false);
            if (t == null) {
                return;
            }
            Card theirs = t.getHand().get(0);
            int x = (int) B2P09Support.mark(st, B2P09Support.key(1316)
                    + "cnt:" + o.getSeatId() + ":" + st.getRound()) + 1;
            B2P09Support.removeMark(st, B2P09Support.key(1316)
                    + "cnt:" + o.getSeatId() + ":" + st.getRound());
            B2P09Support.addMark(st, B2P09Support.key(1316)
                    + "cnt:" + o.getSeatId() + ":" + st.getRound(), x);
            if (mine.getNumber() >= theirs.getNumber()) {
                B2P09Support.discard(e, o, mine, "b2p9_fuhai");
                B2P09Support.addMark(st, B2P09Support.key(1316) + "win:" + o.getSeatId(), 1);
            } else {
                B2P09Support.discard(e, t, theirs, "b2p9_fuhai");
                B2P09Support.safeDraw(e, o, x);
                B2P09Support.safeDraw(e, t, x);
                B2P09Support.addMark(st, B2P09Support.key(1316)
                        + "off:" + o.getSeatId() + ":" + st.getRound(), 1);
            }
            B2P09Support.hit(st, 1316, o.getSeatId());
        }
    }

    /** 1317 纵傀：回合开始/每轮开始给无傀角色加傀标记。 */
    public static final class ZongKuiSkill extends BaseGeneralSkill {
        public ZongKuiSkill() {
            super(1317, "纵傀", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_START, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && (ctx.getTiming() == TriggerTiming.TURN_START
                        || (ctx.getPhase() == Phase.PREPARE
                            && B2P09Support.ownTurn(ctx, o, Phase.PREPARE)));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P09Support.others(st, o, false)) {
                if (B2P09Support.mark(st, B2P09Support.key(1317) + "kui:" + p.getSeatId()) == 0) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P09Support.targetOrChoose(ctx, cands, "b2p9_zongkui", false);
            if (t != null) {
                B2P09Support.addMark(st, B2P09Support.key(1317) + "kui:" + t.getSeatId(), 1);
                B2P09Support.hit(st, 1317, o.getSeatId());
            }
        }
    }

    /** 1318 骨疽：锁定技，有傀角色受伤后你摸一张。 */
    public static final class GuJuSkill extends BaseGeneralSkill {
        public GuJuSkill() {
            super(1318, "骨疽", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_AFTER);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            return B2P09Support.aliveOwner(ctx) && t != null && t.getSeatId() != o.getSeatId()
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(1317)
                            + "kui:" + t.getSeatId()) > 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            B2P09Support.safeDraw(B2P09Support.e(ctx), o, 1);
            B2P09Support.addMark(st, B2P09Support.key(1318) + "gain:" + o.getSeatId(), 1);
            B2P09Support.hit(st, 1318, o.getSeatId());
        }
    }

    /** 1319 拜假：觉醒技，因骨疽获牌≥7 时加上限回血、全员加傀、换蚕食。 */
    public static final class BaiJiaSkill extends BaseGeneralSkill {
        public BaiJiaSkill() {
            super(1319, "拜假", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE
                    && B2P09Support.ownTurn(ctx, o, Phase.PREPARE)
                    && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 1319)
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(1318)
                            + "gain:" + o.getSeatId()) >= 7;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_baijia", B2P09Support.anchor(ctx, o))) {
                return;
            }
            B2P09Support.markLimitedUsed(ctx, o, 1319);
            o.setMaxHp(o.getMaxHp() + 1);
            B2P09Support.safeHeal(e, o, 1);
            for (Player p : B2P09Support.others(st, o, false)) {
                B2P09Support.addMark(st, B2P09Support.key(1317) + "kui:" + p.getSeatId(), 1);
            }
            e.getSkillEngine().removeGeneralSkill(o.getSeatId(), 1318);
            e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 1320);
            B2P09Support.hit(st, 1319, o.getSeatId());
        }
    }

    /** 1320 蚕食（拜假派生）：锁定技，有傀角色受伤或死亡时你获其一张牌并摸牌。 */
    public static final class CanShiSkill extends BaseGeneralSkill {
        public CanShiSkill() {
            super(1320, "蚕食", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.PLAYER_DEATH);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            return B2P09Support.aliveOwner(ctx) && t != null && t.getSeatId() != o.getSeatId()
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(1317)
                            + "kui:" + t.getSeatId()) > 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            List<Card> tf = B2P09Support.handAndEquip(e, t);
            if (!tf.isEmpty()) {
                B2P09Support.gainFrom(e, o, t, tf.get(0), "b2p9_canshi");
            }
            B2P09Support.safeDraw(e, o, 1);
            B2P09Support.hit(st, 1320, o.getSeatId());
        }
    }
}
