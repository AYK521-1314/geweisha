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

/** B2-P09 中段（cid 550–583 隐山之夜 7 将 / 16 技能含 2 派生）实现，全部经 SkillEngine 钩子落地。 */
public final class B2P09SkillsB {
    private B2P09SkillsB() {
    }

    /** 1830 逐寇：首次造成伤害摸已用牌数；结束阶段未造成伤害则对两名其他角色各伤害 1。 */
    public static final class ZhuKouSkill extends BaseGeneralSkill {
        public ZhuKouSkill() {
            super(1830, "逐寇", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.PHASE_END);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.DAMAGE_AFTER
                    ? ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getDamage() != null && ctx.getDamage().getAmount() > 0
                        && B2P09Support.mark(ctx.getState(), B2P09Support.key(1830)
                                + "dmg:" + ctx.getState().getRound()) == 0
                    : ctx.getPhase() == Phase.PLAY && B2P09Support.ownTurn(ctx, o, Phase.PLAY);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            String dk = B2P09Support.key(1830) + "dmg:" + st.getRound();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                B2P09Support.addMark(st, dk, 1);
                if (B2P09Support.confirm(e, o, o, "b2p9_zhukou", ctx.getCard())) {
                    int used = (int) B2P09Support.mark(st, B2P09Support.key(1830)
                            + "used:" + st.getRound());
                    B2P09Support.safeDraw(e, o, used);
                    B2P09Support.hit(st, 1830, o.getSeatId());
                }
                return;
            }
            if (B2P09Support.mark(st, dk) == 0) {
                List<Player> ts = B2P09Support.targetsOrChoose(ctx,
                        B2P09Support.others(st, o, false), 1, 2, "b2p9_zhukou_end", false);
                for (Player t : ts) {
                    B2P09Support.safeDamage(e, t, o, 1, "normal", null);
                }
                B2P09Support.addMark(st, B2P09Support.key(1830) + "end:" + o.getSeatId(), ts.size());
                B2P09Support.hit(st, 1830, o.getSeatId());
            }
        }
    }

    /** 1831/4100 氓情：觉醒技，受伤角色数达条件时加 3 上限回 3 血，失去逐寇获得玉殒。 */
    public static final class MangQingSkill extends BaseGeneralSkill {
        private final int sid;
        public MangQingSkill(int sid) {
            super(sid, "氓情", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END);
            this.sid = sid;
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx) || B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), sid)) {
                return false;
            }
            int wounded = 0;
            for (Player p : B2P09Support.aliveAll(ctx.getState())) {
                if (p.getHp() < p.getMaxHp()) {
                    wounded++;
                }
            }
            return wounded >= o.getHp()
                    && (sid == 4100 ? ctx.getTiming() == TriggerTiming.PHASE_END
                        : (ctx.getTiming() == TriggerTiming.PHASE_START
                            && ctx.getPhase() == Phase.PREPARE));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_mangqing", B2P09Support.anchor(ctx, o))) {
                return;
            }
            B2P09Support.markLimitedUsed(ctx, o, sid);
            o.setMaxHp(o.getMaxHp() + 3);
            B2P09Support.safeHeal(e, o, 3);
            e.getSkillEngine().removeGeneralSkill(o.getSeatId(), 1830);
            e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 1832);
            B2P09Support.hit(st, sid, o.getSeatId());
        }
    }

    /** 1832 玉殒：出牌阶段开始失去体力/上限并选择摸牌、伤害、无上限、获牌或帮摸。 */
    public static final class YuYunSkill extends BaseGeneralSkill {
        public YuYunSkill() {
            super(1832, "玉殒", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P09Support.ownTurn(ctx, o, Phase.PLAY);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            B2P09Support.safeLoseHp(e, o, 1, "b2p9_yuyun");
            String choice = B2P09Support.opt(e, o.getSeatId(), "b2p9_yuyun_opt",
                    List.of("draw2", "damage", "no_limit", "take", "help"), B2P09Support.anchor(ctx, o));
            switch (choice) {
                case "damage" -> {
                    Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                            "b2p9_yuyun", false);
                    B2P09Support.safeDamage(e, t, o, 1, "normal", null);
                }
                case "no_limit" -> B2P09Support.addMark(st,
                        B2P09Support.key(1832) + "nolimit:" + o.getSeatId(), 1);
                case "take" -> {
                    Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, true),
                            "b2p9_yuyun_take", false);
                    if (t != null && !t.getHand().isEmpty()) {
                        B2P09Support.gainFrom(e, o, t, t.getHand().get(0), "b2p9_yuyun_take");
                    }
                }
                case "help" -> {
                    Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                            "b2p9_yuyun_help", false);
                    B2P09Support.safeDraw(e, t, Math.max(0, Math.min(5, t.getMaxHp()) - t.getHand().size()));
                }
                default -> B2P09Support.safeDraw(e, o, 2);
            }
            B2P09Support.hit(st, 1832, o.getSeatId());
        }
    }

    /** 2005 复学：准备阶段从弃牌堆获至多体力值张非使用弃牌，结束阶段空手则摸 X。 */
    public static final class FuXueSkill extends BaseGeneralSkill {
        public FuXueSkill() {
            super(2005, "复学", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && ((ctx.getTiming() == TriggerTiming.PHASE_START && ctx.getPhase() == Phase.PREPARE
                            && B2P09Support.ownTurn(ctx, o, Phase.PREPARE))
                        || (ctx.getTiming() == TriggerTiming.PHASE_END && ctx.getPhase() == Phase.PLAY
                            && B2P09Support.ownTurn(ctx, o, Phase.PLAY)));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (!B2P09Support.confirm(e, o, o, "b2p9_fuxue", B2P09Support.anchor(ctx, o))) {
                    return;
                }
                List<Card> pool = new ArrayList<>();
                for (Card c : st.getDiscardPile()) {
                    if (B2P09Support.mark(st, B2P09Support.key(2005) + "used:" + c.getUid()) == 0) {
                        pool.add(c);
                    }
                }
                List<Card> picked = B2P09Support.chooseAny(e, o.getSeatId(), "b2p9_fuxue_pick",
                        pool, 1, Math.min(o.getHp(), pool.size()));
                for (Card c : picked) {
                    if (st.getDiscardPile().remove(c)) {
                        o.getHand().add(c);
                        B2P09Support.addMark(st, B2P09Support.key(2005) + "got:" + c.getUid(), 1);
                        B2P09Support.addMark(st, B2P09Support.key(2005) + "got:" + o.getSeatId(), 1);
                        e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_fuxue");
                    }
                }
            } else if (B2P09Support.mark(st, B2P09Support.key(2005) + "got:" + o.getSeatId()) == 0) {
                B2P09Support.safeDraw(e, o, o.getHp());
            }
            B2P09Support.hit(st, 2005, o.getSeatId());
        }
    }

    /** 2002 邀弈：开局为无转换技角色增加手谈；2003 手谈提供免弃无次数的转换标记。 */
    public static final class YaoYiSkill extends BaseGeneralSkill {
        public YaoYiSkill() {
            super(2002, "邀弈", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.GAME_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P09Support.aliveOwner(ctx) && ctx.getTiming() == TriggerTiming.GAME_START;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            for (Player p : B2P09Support.aliveAll(st)) {
                e.getSkillEngine().grantGeneralSkill(p.getSeatId(), 2003);
                B2P09Support.addMark(st, B2P09Support.key(2002) + "grant:" + p.getSeatId(), 1);
            }
            B2P09Support.hit(st, 2002, ownerOf(ctx).getSeatId());
        }
    }

    /** 2003 手谈（邀弈派生）：锁定技，标记转换技状态且无次数/弃置成本。 */
    public static final class ShouTanSkill extends BaseGeneralSkill {
        public ShouTanSkill() {
            super(2003, "手谈", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.GAME_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P09Support.aliveOwner(ctx);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P09Support.key(2003) + "state:" + o.getSeatId();
            B2P09Support.addMark(st, k, 1);
            B2P09Support.hit(st, 2003, o.getSeatId());
        }
    }

    /** 2480 聆乐：角色本轮首次造成伤害后摸 1，回合外改为摸本回合全场伤害值。 */
    public static final class LingYueSkill extends BaseGeneralSkill {
        public LingYueSkill() {
            super(2480, "聆乐", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_AFTER);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() != o.getSeatId()
                    && ctx.getDamage() != null && ctx.getDamage().getAmount() > 0
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(2480) + "first:"
                            + ctx.getActor().getSeatId() + ":" + ctx.getState().getRound()) == 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            Player src = ctx.getActor();
            B2P09Support.addMark(st, B2P09Support.key(2480) + "first:"
                    + src.getSeatId() + ":" + st.getRound(), 1);
            int n = 1;
            if (st.getCurrentPlayer() == null || st.getCurrentPlayer().getSeatId() != src.getSeatId()) {
                n = Math.max(1, (int) B2P09Support.mark(st,
                        B2P09Support.key(2480) + "roundDmg:" + st.getRound()));
            }
            B2P09Support.safeDraw(e, o, n);
            B2P09Support.hit(st, 2480, o.getSeatId());
        }
    }

    /** 2481 盻睇：出牌阶段主动令下一张牌视为本回合未造成伤害的角色使用。 */
    public static final class PanDiSkill extends BaseGeneralSkill {
        public PanDiSkill() {
            super(2481, "盻睇", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_pandi9".equals(ctx.getPurpose())
                    && B2P09Support.tryOncePerTurn(ctx.getState(), o, 2481);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                    "b2p9_pandi", false);
            if (t != null) {
                B2P09Support.addMark(st, B2P09Support.key(2481) + "actor:" + o.getSeatId(), t.getSeatId());
                B2P09Support.hit(st, 2481, o.getSeatId());
            }
        }
    }

    /** 2561 蜜饴：准备阶段选回血或自伤，结束阶段关联角色执行另一项。 */
    public static final class MiYiSkill extends BaseGeneralSkill {
        public MiYiSkill() {
            super(2561, "蜜饴", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && ((ctx.getTiming() == TriggerTiming.PHASE_START && ctx.getPhase() == Phase.PREPARE
                            && B2P09Support.ownTurn(ctx, o, Phase.PREPARE))
                        || (ctx.getTiming() == TriggerTiming.PHASE_END && ctx.getPhase() == Phase.PLAY
                            && B2P09Support.ownTurn(ctx, o, Phase.PLAY)));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            String ck = B2P09Support.key(2561) + "choice:" + st.getRound();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (!B2P09Support.confirm(e, o, o, "b2p9_miyi", B2P09Support.anchor(ctx, o))) {
                    return;
                }
                String opt = B2P09Support.opt(e, o.getSeatId(), "b2p9_miyi_opt",
                        List.of("heal", "hurt"), B2P09Support.anchor(ctx, o));
                B2P09Support.addMark(st, ck, "heal".equals(opt) ? 1 : 2);
                if ("heal".equals(opt)) {
                    B2P09Support.safeHeal(e, o, 1);
                } else {
                    B2P09Support.safeDamage(e, o, o, 1, "normal", null);
                }
            } else if (B2P09Support.mark(st, ck) > 0) {
                List<Player> ts = B2P09Support.targetsOrChoose(ctx,
                        B2P09Support.others(st, o, false), 1, 2, "b2p9_miyi_target", false);
                for (Player t : ts) {
                    if (B2P09Support.mark(st, ck) == 1) {
                        B2P09Support.safeDamage(e, t, o, 1, "normal", null);
                    } else {
                        B2P09Support.safeHeal(e, t, 1);
                    }
                }
            }
            B2P09Support.hit(st, 2561, o.getSeatId());
        }
    }

    /** 2562 寅君：对唯一目标杀/锦囊结算后视为再使用杀，本回合次数超过体力值则失效。 */
    public static final class YinJunSkill extends BaseGeneralSkill {
        public YinJunSkill() {
            super(2562, "寅君", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_SETTLED);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCard() != null
                    && ctx.getTargetSeatIds().size() == 1
                    && (ctx.getCard().isSha() || ctx.getCard().isTrick())
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(2562)
                            + "used:" + ctx.getState().getRound()) <= o.getHp();
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            B2P09Support.addMark(st, B2P09Support.key(2562) + "used:" + st.getRound(), 1);
            Player t = st.getSeatById(ctx.getTargetSeatIds().get(0));
            if (t != null && B2P09Support.confirm(e, o, t, "b2p9_yinjun", ctx.getCard())
                    && B2P09Support.virtualSha(e, o, t, "b2p9_yinjun")) {
                B2P09Support.hit(st, 2562, o.getSeatId());
            }
        }
    }

    /** 2756 异瞳：开局选花色，每回合该花色牌首次使用入弃牌堆后获其余三花色各一张。 */
    public static final class YiTongSkill extends BaseGeneralSkill {
        public YiTongSkill() {
            super(2756, "异瞳", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.CARD_TO_DISCARD);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && (ctx.getTiming() == TriggerTiming.GAME_START
                        || (ctx.getCard() != null && B2P09Support.mark(ctx.getState(),
                                B2P09Support.key(2756) + "suit:" + o.getSeatId())
                                == B2P09Support.suit(ctx.getCard()).getCode()
                            && B2P09Support.mark(ctx.getState(), B2P09Support.key(2756) + "first:"
                                    + o.getSeatId() + ":" + ctx.getState().getRound()) == 0));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            String sk = B2P09Support.key(2756) + "suit:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                B2P09Support.addMark(st, sk, Suit.HEART.getCode());
                return;
            }
            B2P09Support.addMark(st, B2P09Support.key(2756) + "first:"
                    + o.getSeatId() + ":" + st.getRound(), 1);
            int want = (int) B2P09Support.mark(st, sk);
            for (Suit s : Suit.values()) {
                if (s == Suit.UNKNOWN || s.getCode() == want) {
                    continue;
                }
                Suit ws = s;
                for (Card c : st.getDrawPile().snapshot()) {
                    if (B2P09Support.suit(c) == ws && st.getDrawPile().removeCard(c)) {
                        o.getHand().add(c);
                        e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_yitong");
                        B2P09Support.addMark(st, B2P09Support.key(2756) + "gain:" + o.getSeatId(), 1);
                        break;
                    }
                }
            }
            B2P09Support.hit(st, 2756, o.getSeatId());
        }
    }

    /** 2757 醅酿：异瞳选定花色的牌可当酒使用并可于濒死时对其用酒。 */
    public static final class PeiNiangSkill extends BaseGeneralSkill {
        public PeiNiangSkill() {
            super(2757, "醅酿", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_CONVERT, TriggerTiming.DYING);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && (ctx.getTiming() == TriggerTiming.CARD_CONVERT
                    || (ctx.getTarget() != null
                        && ctx.getTarget().getSeatId() == o.getSeatId()));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.CARD_CONVERT && ctx.getCard() != null
                    && B2P09Support.suit(ctx.getCard()).getCode()
                        == B2P09Support.mark(st, B2P09Support.key(2756) + "suit:" + o.getSeatId())) {
                ctx.setFlag("asJiu", true);
            } else {
                B2P09Support.addMark(st, B2P09Support.key(2757) + "jiu:" + o.getSeatId(), 1);
            }
            B2P09Support.hit(st, 2757, o.getSeatId());
        }
    }

    /** 3740 堪舆：判定或受伤时观看堆顶堆底各一张，获牌并累加闪电范围。 */
    public static final class KanYuSkill extends BaseGeneralSkill {
        public KanYuSkill() {
            super(3740, "堪舆", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.JUDGE_BEFORE, TriggerTiming.DAMAGE_AFTER);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && (ctx.getTiming() == TriggerTiming.JUDGE_BEFORE
                        || (ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_kanyu", B2P09Support.anchor(ctx, o))) {
                return;
            }
            Card top = st.getDrawPile().peekTop();
            B2P09Support.addMark(st, B2P09Support.key(3740) + "view:" + o.getSeatId(), 1);
            if (top != null && st.getDrawPile().removeCard(top)) {
                o.getHand().add(top);
                e.getSkillEngine().notifyCardGained(o, List.of(top), "b2p9_kanyu");
                B2P09Support.addMark(st, B2P09Support.key(3740) + "scope:" + o.getSeatId(),
                        top.getNumber());
                B2P09Support.addMark(st, B2P09Support.key(3740) + "suit:" + o.getSeatId(),
                        B2P09Support.suit(top).getCode());
            }
            B2P09Support.hit(st, 3740, o.getSeatId());
        }
    }

    /** 3741 谪厄：锁定技，开局及回合结束将弃牌堆中闪电置入自己判定区。 */
    public static final class ZheESkill extends BaseGeneralSkill {
        public ZheESkill() {
            super(3741, "谪厄", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.PHASE_END);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx)
                    && (ctx.getTiming() == TriggerTiming.GAME_START
                        || (ctx.getPhase() == Phase.PLAY && B2P09Support.ownTurn(ctx, o, Phase.PLAY)));
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            for (Card c : new ArrayList<>(st.getDiscardPile())) {
                if (c.isLightning() && st.getDiscardPile().remove(c)) {
                    o.getJudgeArea().add(c);
                    B2P09Support.addMark(st, B2P09Support.key(3741) + "get:" + o.getSeatId(), 1);
                    break;
                }
            }
            B2P09Support.hit(st, 3741, o.getSeatId());
        }
    }

    /** 3943 寻香：每回合每种花色限一次，使用牌结算后看堆顶 3 张获同花色牌。 */
    public static final class XunXiangSkill extends BaseGeneralSkill {
        public XunXiangSkill() {
            super(3943, "寻香", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_SETTLED);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCard() != null
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(3943) + "suit:"
                            + o.getSeatId() + ":" + ctx.getState().getRound()
                            + ":" + B2P09Support.suit(ctx.getCard()).getCode()) == 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            int suit = B2P09Support.suit(ctx.getCard()).getCode();
            B2P09Support.addMark(st, B2P09Support.key(3943) + "suit:" + o.getSeatId()
                    + ":" + st.getRound() + ":" + suit, 1);
            if (!B2P09Support.confirm(e, o, o, "b2p9_xunxiang", ctx.getCard())) {
                return;
            }
            int seen = (int) B2P09Support.mark(st, B2P09Support.key(3943)
                    + "usedSuits:" + o.getSeatId() + ":" + st.getRound());
            B2P09Support.removeMark(st, B2P09Support.key(3943)
                    + "usedSuits:" + o.getSeatId() + ":" + st.getRound());
            B2P09Support.addMark(st, B2P09Support.key(3943)
                    + "usedSuits:" + o.getSeatId() + ":" + st.getRound(), seen + 1);
            List<Card> top = B2P09Support.peekTop(e, 3 + Math.min(3, Math.max(0, seen)));
            for (Card c : top) {
                if (B2P09Support.suit(c).getCode() == suit && st.getDrawPile().removeCard(c)) {
                    o.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_xunxiang");
                    B2P09Support.addMark(st, B2P09Support.key(3943) + "gain:" + o.getSeatId(), 1);
                    break;
                }
            }
            B2P09Support.hit(st, 3943, o.getSeatId());
        }
    }

    /** 3944 制肴：出牌阶段限一次弃至多 5 张并等量判定，按花色结算火伤/弃牌/获牌/回血。 */
    public static final class ZhiYaoSkill extends BaseGeneralSkill {
        public ZhiYaoSkill() {
            super(3944, "制肴", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_zhiyao9".equals(ctx.getPurpose())
                    && B2P09Support.tryOncePerTurn(ctx.getState(), o, 3944);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            List<Card> picked = B2P09Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    1, Math.min(5, o.getHand().size()), "b2p9_zhiyao");
            int n = 0;
            for (Card c : picked) {
                if (B2P09Support.discard(e, o, c, "b2p9_zhiyao")) {
                    n++;
                }
            }
            for (int i = 0; i < n && !st.getDrawPile().isEmpty(); i++) {
                Card judge = e.drawOneForJudgeCard();
                if (judge == null) {
                    break;
                }
                st.getDiscardPile().add(judge);
                Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                        "b2p9_zhiyao_target", false);
                if (t == null) {
                    continue;
                }
                Suit s = B2P09Support.suit(judge);
                if (s == Suit.DIAMOND) {
                    B2P09Support.safeDamage(e, t, o, 1, "fire", judge);
                } else if (s == Suit.SPADE) {
                    if (!t.getHand().isEmpty()) {
                        B2P09Support.discard(e, t, t.getHand().get(0), "b2p9_zhiyao");
                    }
                } else if (s == Suit.CLUB) {
                    if (!t.getHand().isEmpty()) {
                        B2P09Support.gainFrom(e, o, t, t.getHand().get(0), "b2p9_zhiyao");
                    }
                } else if (s == Suit.HEART) {
                    B2P09Support.safeHeal(e, t, 1);
                }
                B2P09Support.addMark(st, B2P09Support.key(3944) + "judge:" + o.getSeatId(), 1);
            }
            B2P09Support.hit(st, 3944, o.getSeatId());
        }
    }
}
