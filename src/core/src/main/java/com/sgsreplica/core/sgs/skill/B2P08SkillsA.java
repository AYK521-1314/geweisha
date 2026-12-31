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

/** B2-P08 前半（cid 432–440，天相/七杀起，15 技能含 2 派生）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P08SkillsA {
    private B2P08SkillsA() {
    }

    /** 2703 督粮：获得其他角色一张牌，再选择给其堆顶基本牌或令其下回合摸牌阶段多摸一张。 */
    public static final class DuLiangSkill extends BaseGeneralSkill {
        public DuLiangSkill() {
            super(2703, "督粮", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DRAW_BUFFER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                return ctx.getActor() != null
                        && B2P08Support.mark(ctx.getState(),
                                B2P08Support.key(2703) + "draw:" + ctx.getActor().getSeatId()) > 0;
            }
            return B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_duliang8".equals(ctx.getPurpose())
                    && B2P08Support.tryOncePerTurn(ctx.getState(), o, 2703);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                ctx.put("count", ctx.getNumeric("count", 0)
                        + (int) B2P08Support.mark(st, B2P08Support.key(2703) + "draw:" + o.getSeatId()));
                B2P08Support.removeMark(st, B2P08Support.key(2703) + "draw:" + o.getSeatId());
                B2P08Support.hit(st, 2703, o.getSeatId());
                return;
            }
            ctx.setFlag("handled", true);
            List<Player> cands = B2P08Support.others(st, o, false);
            Player t = B2P08Support.targetOrChoose(ctx, cands, "b2p8_duliang", false);
            List<Card> field = B2P08Support.handAndEquip(e, t);
            if (t == null || field.isEmpty()) {
                return;
            }
            List<Card> picked = B2P08Support.activeMaterials(ctx, field, 1, 1, "b2p8_duliang");
            Card c = picked.isEmpty() ? field.get(0) : picked.get(0);
            if (!B2P08Support.gainFrom(e, o, t, c, "b2p8_duliang")) {
                return;
            }
            String choice = B2P08Support.opt(e, o.getSeatId(), "b2p8_duliang_opt",
                    List.of("give_basics", "draw_next"), B2P08Support.anchor(ctx, o));
            if ("draw_next".equals(choice)) {
                B2P08Support.addMark(st, B2P08Support.key(2703) + "draw:" + t.getSeatId(), 1);
            } else {
                List<Card> top = B2P08Support.peekTop(e, 2);
                List<Card> basics = new ArrayList<>();
                for (Card card : top) {
                    if (B2P08Support.isBasic(card)) {
                        basics.add(card);
                    }
                }
                if (!basics.isEmpty()) {
                    List<Card> give = B2P08Support.chooseAny(e, o.getSeatId(), "b2p8_duliang_give",
                            basics, 0, Math.min(2, basics.size()));
                    for (Card card : give) {
                        e.getState().getDrawPile().removeCard(card);
                        t.getHand().add(card);
                        e.getSkillEngine().notifyCardGained(t, List.of(card), "b2p8_duliang_give", o);
                    }
                    B2P08Support.addMark(st, B2P08Support.key(2703) + "give:" + o.getSeatId(), give.size());
                }
            }
            B2P08Support.hit(st, 2703, o.getSeatId());
        }
    }

    /** 765 腹鳞：弃牌阶段内，本回合获得的牌不计入手牌数。 */
    public static final class FuLinSkill extends BaseGeneralSkill {
        public FuLinSkill() {
            super(765, "腹鳞", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_GAINED, TriggerTiming.B2_HAND_LIMIT_COUNT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P08Support.aliveOwner(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P08Support.key(765) + "gained:" + o.getSeatId() + ":" + st.getRound();
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                if (ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()) {
                    B2P08Support.addMark(st, k, Math.max(1, ctx.getCards().size()));
                }
                return;
            }
            int counted = ctx.getNumeric("countedHand", o.getHand().size());
            int exempt = Math.min((int) B2P08Support.mark(st, k), counted);
            ctx.put("countedHand", Math.max(0, counted - exempt));
            B2P08Support.hit(st, 765, o.getSeatId());
        }
    }

    /** 291 资援：交出点数之和为 13 的手牌给一名其他角色，其回复 1 点体力。 */
    public static final class ZiYuanSkill extends BaseGeneralSkill {
        public ZiYuanSkill() {
            super(291, "资援", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_ziyuan8".equals(ctx.getPurpose())
                    && B2P08Support.tryOncePerTurn(ctx.getState(), o, 291);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            List<Player> cands = B2P08Support.others(st, o, false);
            Player t = B2P08Support.targetOrChoose(ctx, cands, "b2p8_ziyuan", false);
            if (t == null) {
                return;
            }
            List<Card> picked = B2P08Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    1, o.getHand().size(), "b2p8_ziyuan");
            int sum = 0;
            for (Card c : picked) {
                sum += c.getNumber();
            }
            if (sum != 13 || picked.isEmpty()) {
                return;
            }
            for (Card c : picked) {
                if (!B2P08Support.give(e, o, t, c, "b2p8_ziyuan")) {
                    return;
                }
            }
            B2P08Support.safeHeal(e, t, 1);
            B2P08Support.addMark(st, B2P08Support.key(291) + "heal:" + t.getSeatId(), 1);
            B2P08Support.hit(st, 291, o.getSeatId());
        }
    }

    /** 292 巨贾：锁定技，手牌上限+X，游戏开始时摸X张牌（X为体力上限）。 */
    public static final class JuJiaSkill extends BaseGeneralSkill {
        public JuJiaSkill() {
            super(292, "巨贾", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.B2_HAND_LIMIT_COUNT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P08Support.aliveOwner(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                int n = o.getMaxHp();
                B2P08Support.safeDraw(B2P08Support.e(ctx), o, n);
                B2P08Support.addMark(st, B2P08Support.key(292) + "start:" + o.getSeatId(), n);
            } else {
                ctx.put("handLimitBonus", ctx.getNumeric("handLimitBonus", 0) + o.getMaxHp());
            }
            B2P08Support.hit(st, 292, o.getSeatId());
        }
    }

    /** 360 抚蛮：将一张杀交给其他角色，其使用抚蛮牌时你摸一张牌。 */
    public static final class FuManSkill extends BaseGeneralSkill {
        public FuManSkill() {
            super(360, "抚蛮", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getCard() != null
                        && B2P08Support.mark(ctx.getState(),
                                B2P08Support.key(360) + "bond:" + ctx.getCard().getUid()) > 0;
            }
            return B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_fuman8".equals(ctx.getPurpose())
                    && B2P08Support.tryOncePerRound(ctx.getState(), o, 360);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                B2P08Support.safeDraw(e, o, 1);
                B2P08Support.addMark(st, B2P08Support.key(360) + "draw:" + o.getSeatId(), 1);
                B2P08Support.hit(st, 360, o.getSeatId());
                return;
            }
            ctx.setFlag("handled", true);
            Player t = B2P08Support.targetOrChoose(ctx, B2P08Support.others(st, o, false),
                    "b2p8_fuman", false);
            List<Card> shas = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (c.isSha()) {
                    shas.add(c);
                }
            }
            if (t == null || shas.isEmpty()) {
                return;
            }
            List<Card> picked = B2P08Support.activeMaterials(ctx, shas, 1, 1, "b2p8_fuman");
            Card c = picked.isEmpty() ? shas.get(0) : picked.get(0);
            if (B2P08Support.give(e, o, t, c, "b2p8_fuman")) {
                B2P08Support.addMark(st, B2P08Support.key(360) + "bond:" + c.getUid(), 1);
                B2P08Support.addMark(st, B2P08Support.key(360) + "given:" + t.getSeatId(), 1);
            }
            B2P08Support.hit(st, 360, o.getSeatId());
        }
    }

    /** 812 断发：弃置任意张黑色牌并摸等量牌（每阶段上限为体力上限）。 */
    public static final class DuanFaSkill extends BaseGeneralSkill {
        public DuanFaSkill() {
            super(812, "断发", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_duanfa8".equals(ctx.getPurpose())
                    && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(812) + "phase:" + ctx.getState().getRound()) < o.getMaxHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            List<Card> blacks = new ArrayList<>();
            for (Card c : B2P08Support.handAndEquip(e, o)) {
                if (B2P08Support.isBlack(c)) {
                    blacks.add(c);
                }
            }
            if (blacks.isEmpty()) {
                return;
            }
            int cap = o.getMaxHp() - (int) B2P08Support.mark(st,
                    B2P08Support.key(812) + "phase:" + st.getRound());
            List<Card> picked = B2P08Support.activeMaterials(ctx, blacks, 1, Math.min(cap, blacks.size()),
                    "b2p8_duanfa");
            int n = 0;
            for (Card c : picked) {
                if (B2P08Support.discardAny(e, o, c, "b2p8_duanfa")) {
                    n++;
                }
            }
            if (n > 0) {
                B2P08Support.addMark(st, B2P08Support.key(812) + "phase:" + st.getRound(), n);
                B2P08Support.safeDraw(e, o, n);
                B2P08Support.addMark(st, B2P08Support.key(812) + "draw:" + o.getSeatId(), n);
                B2P08Support.hit(st, 812, o.getSeatId());
            }
        }
    }

    /** 488 诱敌：结束阶段令一名其他角色弃置你一张手牌，按牌型/颜色获得收益。 */
    public static final class YouDiSkill extends BaseGeneralSkill {
        public YouDiSkill() {
            super(488, "诱敌", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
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
            List<Player> cands = B2P08Support.others(st, o, false);
            Player t = B2P08Support.targetOrChoose(ctx, cands, "b2p8_youdi", false);
            if (t == null || o.getHand().isEmpty()
                    || !B2P08Support.confirm(e, o, t, "b2p8_youdi", B2P08Support.anchor(ctx, o))) {
                return;
            }
            List<Card> picked = B2P08Support.chooseAny(e, t.getSeatId(), "b2p8_youdi_discard",
                    new ArrayList<>(o.getHand()), 1, 1);
            Card c = picked.isEmpty() ? o.getHand().get(0) : picked.get(0);
            if (!B2P08Support.discard(e, o, c, "b2p8_youdi")) {
                return;
            }
            if (!c.isSha()) {
                List<Card> tf = B2P08Support.handAndEquip(e, t);
                if (!tf.isEmpty()) {
                    List<Card> gain = B2P08Support.chooseAny(e, o.getSeatId(), "b2p8_youdi_gain",
                            tf, 1, 1);
                    Card gc = gain.isEmpty() ? tf.get(0) : gain.get(0);
                    if (B2P08Support.gainFrom(e, o, t, gc, "b2p8_youdi")) {
                        B2P08Support.addMark(st, B2P08Support.key(488) + "gain:" + o.getSeatId(), 1);
                    }
                }
            }
            if (B2P08Support.isRed(c)) {
                B2P08Support.safeDraw(e, o, 1);
                B2P08Support.addMark(st, B2P08Support.key(488) + "draw:" + o.getSeatId(), 1);
            }
            B2P08Support.hit(st, 488, o.getSeatId());
        }
    }

    /** 356 绮胄：按装备花色数动态获得/失去 70 马术、712 英姿、2103 短兵、708 奋威。 */
    public static final class QiZhouSkill extends BaseGeneralSkill {
        private static final int[] GRANTS = {70, 712, 2103, 708};

        public QiZhouSkill() {
            super(356, "绮胄", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_GAINED, TriggerTiming.EQUIP_LOSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P08Support.aliveOwner(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            Set<Suit> suits = new java.util.HashSet<>();
            for (com.sgsreplica.core.sgs.model.EquipSlot slot
                    : com.sgsreplica.core.sgs.model.EquipSlot.values()) {
                o.getEquipment(slot).ifPresent(eq -> {
                    if (B2P08Support.suit(eq.getCard()) != Suit.UNKNOWN) {
                        suits.add(B2P08Support.suit(eq.getCard()));
                    }
                });
            }
            for (int i = 0; i < GRANTS.length; i++) {
                boolean want = suits.size() > i;
                int sid = GRANTS[i];
                if (want && !o.getActiveGeneralSkillIds().contains(sid)) {
                    ctx.getEngine().getSkillEngine().grantGeneralSkill(o.getSeatId(), sid);
                    B2P08Support.addMark(st, B2P08Support.key(356) + "grant:" + sid, 1);
                } else if (!want && o.getActiveGeneralSkillIds().contains(sid)) {
                    ctx.getEngine().getSkillEngine().removeGeneralSkill(o.getSeatId(), sid);
                }
            }
            B2P08Support.hit(st, 356, o.getSeatId());
        }
    }

    /** 1418 当先（征南派生）：锁定技，回合开始时失去 1 点体力获得额外出牌阶段并取一张杀。 */
    public static final class DangXianSkill extends BaseGeneralSkill {
        public DangXianSkill() {
            super(1418, "当先", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P08Support.limitedUsed(ctx.getState(), o.getSeatId(), 1418);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            B2P08Support.markLimitedUsed(ctx, o, 1418);
            B2P08Support.safeLoseHp(e, o, 1, "b2p8_dangxian");
            Card sha = B2P02Support.takeFromDiscard(e, o, Card::isSha, "b2p8_dangxian");
            if (sha != null) {
                B2P08Support.addMark(st, B2P08Support.key(1418) + "sha:" + o.getSeatId(), sha.getUid());
            }
            B2P08Support.hit(st, 1418, o.getSeatId());
        }
    }

    /** 2103 短兵（绮胄派生）：使用杀能额外选择一名距离为 1 的角色为目标。 */
    public static final class DuanBingSkill extends BaseGeneralSkill {
        public DuanBingSkill() {
            super(2103, "短兵", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TARGET_MODIFY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isSha();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            Set<Integer> chosen = new java.util.HashSet<>(ctx.getTargetSeatIds());
            for (Player p : B2P08Support.aliveAll(st)) {
                if (p.getSeatId() == o.getSeatId() || chosen.contains(p.getSeatId())) {
                    continue;
                }
                if (com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(st, o, p) == 1) {
                    List<Integer> ids = new ArrayList<>(ctx.getTargetSeatIds());
                    ids.add(p.getSeatId());
                    ctx.setTargetSeatIds(ids);
                    B2P08Support.addMark(st, B2P08Support.key(2103) + "extra:" + o.getSeatId(), 1);
                    B2P08Support.hit(st, 2103, o.getSeatId());
                    break;
                }
            }
        }
    }

    /** 357 闪袭：弃置红色基本牌，弃置攻击范围内角色一张牌并观看手牌。 */
    public static final class ShanXiSkill extends BaseGeneralSkill {
        public ShanXiSkill() {
            super(357, "闪袭", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P08Support.aliveOwner(ctx) && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_shanxi8".equals(ctx.getPurpose())
                    && B2P08Support.tryOncePerTurn(ctx.getState(), o, 357);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P08Support.others(st, o, false)) {
                if (B2P03Support.inAttackRangeOf(st, o, p)) {
                    cands.add(p);
                }
            }
            Player t = B2P08Support.targetOrChoose(ctx, cands, "b2p8_shanxi", false);
            List<Card> reds = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (B2P08Support.isBasic(c) && B2P08Support.isRed(c)) {
                    reds.add(c);
                }
            }
            if (t == null || reds.isEmpty()) {
                return;
            }
            List<Card> cost = B2P08Support.activeMaterials(ctx, reds, 1, 1, "b2p8_shanxi_cost");
            Card cc = cost.isEmpty() ? reds.get(0) : cost.get(0);
            if (!B2P08Support.discardAny(e, o, cc, "b2p8_shanxi_cost")) {
                return;
            }
            List<Card> tf = B2P08Support.handAndEquip(e, t);
            if (tf.isEmpty()) {
                return;
            }
            List<Card> pick = B2P08Support.chooseAny(e, o.getSeatId(), "b2p8_shanxi_pick", tf, 1, 1);
            Card dc = pick.isEmpty() ? tf.get(0) : pick.get(0);
            if (B2P08Support.discardAny(e, t, dc, "b2p8_shanxi")) {
                B2P08Support.addMark(st, B2P08Support.key(357) + (dc.isShan() ? "shan:" : "noshan:")
                        + o.getSeatId(), 1);
                B2P08Support.hit(st, 357, o.getSeatId());
            }
        }
    }

    /** 248 镇卫：其他角色成为杀/黑色锦囊唯一目标且体力低于你时，弃置一张牌令其无效或转移给你。 */
    public static final class ZhenWeiSkill extends BaseGeneralSkill {
        public ZhenWeiSkill() {
            super(248, "镇卫", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGETING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            Card c = ctx.getCard();
            if (!B2P08Support.aliveOwner(ctx) || t == null || c == null
                    || t.getSeatId() == o.getSeatId() || t.getHp() >= o.getHp()
                    || ctx.getTargetSeatIds().size() != 1 || o.getHand().isEmpty()) {
                return false;
            }
            return c.isSha() || (c.isTrick() && B2P08Support.isBlack(c));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (!B2P08Support.confirm(e, o, ctx.getTarget(), "b2p8_zhenwei", B2P08Support.anchor(ctx, o))) {
                return;
            }
            List<Card> picked = B2P08Support.chooseAny(e, o.getSeatId(), "b2p8_zhenwei_cost",
                    new ArrayList<>(o.getHand()), 1, 1);
            Card cost = picked.isEmpty() ? o.getHand().get(0) : picked.get(0);
            if (!B2P08Support.discard(e, o, cost, "b2p8_zhenwei")) {
                return;
            }
            String choice = B2P08Support.opt(e, o.getSeatId(), "b2p8_zhenwei_opt",
                    List.of("redirect", "nullify"), B2P08Support.anchor(ctx, o));
            if ("redirect".equals(choice)) {
                ctx.put("b2TargetSeatOverride", o.getSeatId());
                B2P08Support.addMark(st, B2P08Support.key(248) + "redirect:" + o.getSeatId(), 1);
            } else {
                ctx.setFlag("ineffective", true);
                B2P08Support.addMark(st, B2P08Support.key(248) + "nullify:" + o.getSeatId(), 1);
            }
            B2P08Support.hit(st, 248, o.getSeatId());
        }
    }

    /** 813 勤国：回合内使用装备后视为使用杀；装备数与体力相等且变动时回复 1 点体力。 */
    public static final class QinGuoSkill extends BaseGeneralSkill {
        public QinGuoSkill() {
            super(813, "勤国", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_SETTLED, TriggerTiming.CARD_GAINED, TriggerTiming.EQUIP_LOSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_SETTLED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null && B2P08Support.isEquip(ctx.getCard());
            }
            return true;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_SETTLED) {
                List<Player> cands = B2P08Support.others(st, o, false);
                Player t = B2P08Support.targetOrChoose(ctx, cands, "b2p8_qinguo", false);
                if (t != null && B2P08Support.virtualSha(e, o, t, "b2p8_qinguo")) {
                    B2P08Support.addMark(st, B2P08Support.key(813) + "sha:" + o.getSeatId(), 1);
                    B2P08Support.hit(st, 813, o.getSeatId());
                }
                return;
            }
            String k = B2P08Support.key(813) + "equip:" + o.getSeatId();
            int before = (int) B2P08Support.mark(st, k);
            int now = B2P08Support.equipCount(o);
            B2P08Support.removeMark(st, k);
            B2P08Support.addMark(st, k, now);
            if (now == o.getHp() && before != now && before > 0) {
                B2P08Support.safeHeal(e, o, 1);
                B2P08Support.addMark(st, B2P08Support.key(813) + "heal:" + o.getSeatId(), 1);
                B2P08Support.hit(st, 813, o.getSeatId());
            }
        }
    }

    /** 814 戡难：出牌阶段限体力值次，与未拼点过的角色拼点，赢者下一张杀伤害基数+1。 */
    public static final class KanNanSkill extends BaseGeneralSkill {
        public KanNanSkill() {
            super(814, "戡难", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P08Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return ctx.getActor() != null && B2P08Support.mark(ctx.getState(),
                        B2P08Support.key(814) + "buff:" + ctx.getActor().getSeatId()) > 0
                        && ctx.getCard() != null && ctx.getCard().isSha();
            }
            return B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_kannan8".equals(ctx.getPurpose())
                    && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(814) + "used:" + o.getSeatId()) < o.getHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                B2P08Support.removeMark(st, B2P08Support.key(814) + "buff:" + o.getSeatId());
                B2P08Support.hit(st, 814, o.getSeatId());
                return;
            }
            ctx.setFlag("handled", true);
            String pk = B2P08Support.key(814) + "pindian:" + o.getSeatId() + ":";
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P08Support.others(st, o, true)) {
                if (B2P08Support.mark(st, pk + p.getSeatId()) == 0) {
                    cands.add(p);
                }
            }
            Player t = B2P08Support.targetOrChoose(ctx, cands, "b2p8_kannan", false);
            if (t == null) {
                return;
            }
            GameEngine.PindianOutcome res = B2P08Support.safePindian(e, o, t, "b2p8_kannan");
            B2P08Support.addMark(st, pk + t.getSeatId(), 1);
            B2P08Support.addMark(st, B2P08Support.key(814) + "used:" + o.getSeatId(), 1);
            if (res != null && !res.draw()) {
                B2P08Support.addMark(st, B2P08Support.key(814) + "buff:"
                        + res.winnerSeatId(), 1);
            }
            B2P08Support.hit(st, 814, o.getSeatId());
        }
    }

    /** 2707 凤魄：回合内首次使用杀/决斗指定唯一目标后，选择摸X强化伤害或摸1按方块数强化。 */
    public static final class FengPoSkill extends BaseGeneralSkill {
        public FengPoSkill() {
            super(2707, "凤魄", EnumSet.of(SkillTag.TRIGGERED), 20,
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
                        B2P08Support.key(2707) + "uid:" + ctx.getCard().getUid()) > 0;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && B2P08Support.ownTurn(ctx, o, Phase.PLAY)
                    && ctx.getTargetSeatIds().size() == 1
                    && (ctx.getCard().isSha() || "决斗".equals(ctx.getCard().getName()))
                    && B2P08Support.mark(ctx.getState(),
                            B2P08Support.key(2707) + "once:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P08Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                int bonus = (int) B2P08Support.mark(st,
                        B2P08Support.key(2707) + "bonus:" + ctx.getCard().getUid());
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + bonus);
                B2P08Support.hit(st, 2707, o.getSeatId());
                return;
            }
            if (!B2P08Support.confirm(e, o, ctx.getTarget(), "b2p8_fengpo", ctx.getCard())) {
                return;
            }
            Player t = ctx.getTarget();
            int diamonds = 0;
            if (t != null) {
                for (Card c : t.getHand()) {
                    if (B2P08Support.suit(c) == Suit.DIAMOND) {
                        diamonds++;
                    }
                }
            }
            String choice = B2P08Support.opt(e, o.getSeatId(), "b2p8_fengpo_opt",
                    List.of("draw_x", "draw_one"), ctx.getCard());
            int x = Math.max(1, o.getMaxHp() - o.getHp());
            if ("draw_one".equals(choice)) {
                B2P08Support.safeDraw(e, o, 1);
                B2P08Support.addMark(st, B2P08Support.key(2707) + "bonus:" + ctx.getCard().getUid(),
                        Math.max(0, diamonds));
            } else {
                B2P08Support.safeDraw(e, o, x);
                B2P08Support.addMark(st, B2P08Support.key(2707) + "bonus:" + ctx.getCard().getUid(), 1);
            }
            B2P08Support.addMark(st, B2P08Support.key(2707) + "uid:" + ctx.getCard().getUid(), 1);
            B2P08Support.addMark(st, B2P08Support.key(2707) + "once:" + o.getSeatId(), 1);
            B2P08Support.hit(st, 2707, o.getSeatId());
        }
    }
}
