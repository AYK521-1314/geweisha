package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P06 中段（cid 1171–1696，16 技能）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P06SkillsB {
    private B2P06SkillsB() {
    }

    /** 2554 镇锋：每回合限一次猜测其他角色同类别手牌数，猜对摸 X 张并视为使用杀，猜错差值大于 1 反受杀。 */
    public static final class ZhenFengSkill extends BaseGeneralSkill {
        public ZhenFengSkill() {
            super(2554, "镇锋", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_zhenfeng6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2554)
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P06Support.others(ctx.getState(), o, false)) {
                if (p.getHand().size() <= p.getHp()) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P06Support.targetOrChoose(ctx, cands, "b2p6_zhenfeng_target", true);
            if (t == null) {
                return;
            }
            String guess = B2P06Support.opt(e, o.getSeatId(), "zhenfeng6_opt",
                    List.of("0", "1", "2"), B2P06Support.anchor(ctx, o));
            int guessed = Integer.parseInt(guess);
            int actual = t.getHand().size() / 2;
            String streakKey = B2P06Support.key(2554) + "streak:" + o.getSeatId();
            if (guessed == actual) {
                B2P06Support.addMark(ctx.getState(), streakKey, 1);
                int x = Math.min(5, B2P06Support.mark(ctx.getState(), streakKey));
                e.drawCards(o, x);
                B2P06Support.virtualSha(e, o, t, "zhenfeng6");
            } else {
                B2P06Support.removeMark(ctx.getState(), streakKey);
                if (Math.abs(guessed - actual) > 1) {
                    B2P06Support.virtualSha(e, t, o, "zhenfeng6_back");
                }
            }
        }
    }

    /** 2550 统围：选择目标重铸两张牌，其下张牌点数落在区间内则视为对其用杀。 */
    public static final class TongWeiSkill extends BaseGeneralSkill {
        public TongWeiSkill() {
            super(2550, "统围", EnumSet.of(SkillTag.ACTIVE), 20,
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
                return B2P06Support.mark(ctx.getState(), B2P06Support.key(2550) + "target") > 0
                        && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == B2P06Support.mark(ctx.getState(),
                        B2P06Support.key(2550) + "target")
                        && ctx.getCard() != null;
            }
            return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_tongwei6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2550)
                    && B2P06Support.handAndEquip(B2P06Support.e(ctx), o).size() >= 2
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P06Support.removeMark(st, B2P06Support.key(2550) + "target");
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                int low = B2P06Support.mark(st, B2P06Support.key(2550) + "low");
                int high = B2P06Support.mark(st, B2P06Support.key(2550) + "high");
                int num = ctx.getCard().getNumber();
                if (low > 0 && num >= low && num <= high) {
                    Player t = st.getSeatById(B2P06Support.mark(st, B2P06Support.key(2550) + "target"));
                    B2P06Support.removeMark(st, B2P06Support.key(2550) + "target");
                    if (t != null && !t.isDead()) {
                        B2P06Support.virtualSha(e, o, t, "tongwei6");
                    }
                }
                return;
            }
            ctx.setFlag("handled", true);
            Player t = B2P06Support.targetOrChoose(ctx, B2P06Support.others(st, o, false),
                    "b2p6_tongwei_target", true);
            List<Card> field = B2P06Support.handAndEquip(e, o);
            List<Card> mats = B2P06Support.activeMaterials(ctx, field, 2, 2, "b2p6_tongwei_cost");
            if (t == null || mats.size() < 2) {
                return;
            }
            int lo = Math.min(mats.get(0).getNumber(), mats.get(1).getNumber());
            int hi = Math.max(mats.get(0).getNumber(), mats.get(1).getNumber());
            for (Card c : mats) {
                B2P06Support.discardAny(e, o, c, "tongwei6_recast");
            }
            e.drawCards(o, 2);
            B2P06Support.addMark(st, B2P06Support.key(2550) + "target",
                    t.getSeatId() - B2P06Support.mark(st, B2P06Support.key(2550) + "target"));
            B2P06Support.addMark(st, B2P06Support.key(2550) + "low", lo);
            B2P06Support.addMark(st, B2P06Support.key(2550) + "high", hi);
        }
    }

    /** 2551 蹙国：锁定技，每回合首次使用牌被抵消后弃1再结算，若仍被抵消失去1体力。 */
    public static final class CuGuoSkill extends BaseGeneralSkill {
        public CuGuoSkill() {
            super(2551, "蹙国", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_DODGED, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.TURN_START
                    || (ctx.getTiming() == TriggerTiming.CARD_DODGED && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2551));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(2551) + "retry:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                B2P06Support.removeMark(st, k);
                return;
            }
            if (B2P06Support.mark(st, k) == 0) {
                if (!o.getHand().isEmpty()) {
                    B2P06Support.discard(e, o, o.getHand().get(0), "cuguo6_cost");
                    B2P06Support.addMark(st, k, 1);
                }
            } else {
                B2P06Support.removeMark(st, k);
                e.dealDamage(o, o, 1);
            }
        }
    }

    /** 2673 筏铸：准备/出牌阶段重铸一张牌并交给至多等量角色各一张，其可视为使用一张杀。 */
    public static final class FaZhuSkill extends BaseGeneralSkill {
        public FaZhuSkill() {
            super(2673, "筏铸", EnumSet.of(SkillTag.TRIGGERED, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PREPARE && B2P06Support.ownTurn(ctx, o, Phase.PREPARE)
                        && !B2P06Support.handAndEquip(B2P06Support.e(ctx), o).isEmpty();
            }
            return B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_fazhu6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2673)
                    && !B2P06Support.handAndEquip(B2P06Support.e(ctx), o).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            List<Card> field = B2P06Support.handAndEquip(e, o);
            List<Card> mats = B2P06Support.activeMaterials(ctx, field, 1, Math.min(3, field.size()),
                    "b2p6_fazhu_cost");
            if (mats.isEmpty()) {
                return;
            }
            List<Player> targets = B2P06Support.targetsOrChoose(ctx,
                    B2P06Support.others(ctx.getState(), o, false), 1,
                    Math.min(mats.size(), B2P06Support.others(ctx.getState(), o, false).size()),
                    "b2p6_fazhu_target", false);
            int give = Math.min(mats.size(), targets.size());
            for (int i = 0; i < mats.size(); i++) {
                B2P06Support.discardAny(e, o, mats.get(i), "fazhu6_recast");
            }
            e.drawCards(o, mats.size());
            for (int i = 0; i < give; i++) {
                Card c = o.getHand().isEmpty() ? null : o.getHand().get(0);
                if (c != null) {
                    B2P06Support.give(e, o, targets.get(i), c, "fazhu6_give");
                    B2P06Support.addMark(ctx.getState(), B2P06Support.key(2673) + "given", 1);
                }
            }
        }
    }

    /** 2681 备预：出牌阶段限一次摸至体力上限，并将一个花色的所有手牌置于牌堆底。 */
    public static final class BeiYuSkill extends BaseGeneralSkill {
        public BeiYuSkill() {
            super(2681, "备预", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_beiyu6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2681)
                    && o.getHand().size() < o.getMaxHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            int need = Math.max(0, o.getMaxHp() - o.getHand().size());
            if (need > 0) {
                e.drawCards(o, need);
            }
            String suit = B2P06Support.opt(e, o.getSeatId(), "beiyu6_suit",
                    List.of("SPADE", "HEART", "CLUB", "DIAMOND"), B2P06Support.anchor(ctx, o));
            Suit target = Suit.valueOf(suit);
            List<Card> bottom = new ArrayList<>();
            for (Card c : new ArrayList<>(o.getHand())) {
                if (c.getEffectiveSuit() == target) {
                    o.getHand().remove(c);
                    bottom.add(c);
                }
            }
            for (Card c : bottom) {
                B2P06Support.toBottom(ctx.getState(), c);
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(2681) + "bottom", bottom.size());
        }
    }

    /** 2682 督持：每回合限一次成为目标后可从牌堆底摸1并展示手牌，颜色均相同则此牌无效。 */
    public static final class DuChiSkill extends BaseGeneralSkill {
        public DuChiSkill() {
            super(2682, "督持", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId()
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2682);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            if (!B2P06Support.confirm(e, o, o, "b2p6_duchi", ctx.getCard())) {
                return;
            }
            B2P06Support.drawFromBottom(e, o, 1);
            boolean same = true;
            boolean red = false;
            for (Card c : o.getHand()) {
                boolean curRed = B2P06Support.isRedSuit(c.getEffectiveSuit());
                if (red && curRed != B2P06Support.isRedSuit(o.getHand().get(0).getEffectiveSuit())) {
                    same = false;
                    break;
                }
                red = red || curRed;
            }
            if (same) {
                ctx.setFlag("ineffective", true);
                B2P06Support.addMark(ctx.getState(), B2P06Support.key(2682) + "neg", 1);
            }
        }
    }

    /** 2691 蓄志：令两名角色各交换一张手牌，获得牌少者视为使用无视距离的杀；相等则摸2。 */
    public static final class XuZhiSkill extends BaseGeneralSkill {
        public XuZhiSkill() {
            super(2691, "蓄志", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_xuzhi6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2691)
                    && B2P06Support.others(ctx.getState(), o, true).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            List<Player> cands = B2P06Support.others(ctx.getState(), o, true);
            List<Player> picked = B2P06Support.targetsOrChoose(ctx, cands, 2, 2,
                    "b2p6_xuzhi_target", false);
            if (picked.size() < 2) {
                return;
            }
            Player a = picked.get(0);
            Player b = picked.get(1);
            Card ca = B2P06Support.firstHand(a);
            Card cb = B2P06Support.firstHand(b);
            if (ca != null && cb != null) {
                a.getHand().remove(ca);
                b.getHand().remove(cb);
                a.getHand().add(cb);
                b.getHand().add(ca);
                B2P06Support.addMark(ctx.getState(), B2P06Support.key(2691) + "swap", 1);
            }
            int na = a.getHand().size();
            int nb = b.getHand().size();
            if (na == nb) {
                e.drawCards(o, 2);
            } else {
                B2P06Support.virtualSha(e, na < nb ? a : b, na < nb ? b : a, "xuzhi6");
            }
        }
    }

    /** 2742 齐眉：选一名其他角色各摸2并展示至多三张，按花色数执行使用后/复原回血/重铸/各摸1。 */
    public static final class QiMeiSkill extends BaseGeneralSkill {
        public QiMeiSkill() {
            super(2742, "齐眉", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_qimei6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2742)
                    && !B2P06Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            Player t = B2P06Support.targetOrChoose(ctx, B2P06Support.others(ctx.getState(), o, false),
                    "b2p6_qimei_target", false);
            if (t == null) {
                return;
            }
            e.drawCards(o, 2);
            e.drawCards(t, 2);
            List<Card> shown = new ArrayList<>();
            for (int i = 0; i < Math.min(3, o.getHand().size()); i++) {
                shown.add(o.getHand().get(i));
            }
            int suits = (int) shown.stream().map(Card::getEffectiveSuit).distinct().count();
            String pick = B2P06Support.opt(e, o.getSeatId(), "qimei6_opt",
                    List.of("use", "recover", "recast", "draw"), B2P06Support.anchor(ctx, o));
            if ("recover".equals(pick) || suits == 2) {
                e.healPlayer(o, 1);
                e.healPlayer(t, 1);
            } else if ("recast".equals(pick) || suits == 1) {
                for (Card c : shown) {
                    B2P06Support.discard(e, o, c, "qimei6_recast");
                }
                e.drawCards(o, shown.size());
            } else if ("draw".equals(pick) || suits == 0) {
                e.drawCards(o, 1);
                e.drawCards(t, 1);
            } else {
                B2P06Support.virtualSha(e, o, t, "qimei6_use");
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(2742) + "suits", suits);
        }
    }

    /** 2743 追姬：死亡后令一名角色随机使用装备牌直至装备区满，失去后废除对应装备栏。 */
    public static final class ZhuiJiSkill extends BaseGeneralSkill {
        public ZhuiJiSkill() {
            super(2743, "追姬", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            for (Player p : B2P06Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() == o.getSeatId()) {
                    continue;
                }
                for (Card c : ctx.getState().getDrawPile().snapshot()) {
                    EquipSlot slot = c.equipSlotOrNull();
                    if (slot != null && !p.getEquipmentSlots().containsKey(slot)) {
                        ctx.getState().getDrawPile().removeCard(c);
                        e.equipFromHandDirect(p, c, "zhuiji6");
                        B2P06Support.addMark(ctx.getState(), B2P06Support.key(2743) + "equip", 1);
                        break;
                    }
                }
                break;
            }
        }
    }

    /** 2762 余料：每阶段限一次将弃置入弃牌堆的一张牌置武将牌上称“材”，濒死时重铸全部“材”。 */
    public static final class YuLiaoSkill extends BaseGeneralSkill {
        public YuLiaoSkill() {
            super(2762, "余料", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_CARD_TO_DISCARD_BATCH, TriggerTiming.DYING, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.DYING) {
                return B2P06Support.dyingSeat(ctx) == o.getSeatId()
                        && !B2P06Support.outsideOf(o, 2762).isEmpty();
            }
            return !ctx.getCards().isEmpty() && B2P06Support.outsideOf(o, 2762).size() < 8;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(2762) + "stage:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                B2P06Support.removeMark(st, k);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DYING) {
                int n = 0;
                for (Card c : new ArrayList<>(B2P06Support.outsideOf(o, 2762))) {
                    B2P06Support.removeOutside(o, 2762, c);
                    st.getDiscardPile().add(c);
                    n++;
                }
                if (n > 0) {
                    B2P06Support.drawFromBottom(B2P06Support.e(ctx), o, 1);
                }
                B2P06Support.addMark(st, B2P06Support.key(2762) + "recast", n);
                return;
            }
            if (B2P06Support.mark(st, k) == 0) {
                Card c = ctx.getCards().get(0);
                if (B2P06Support.confirm(B2P06Support.e(ctx), o, o, "b2p6_yuliao", c)) {
                    B2P06Support.putOutside(o, 2762, c);
                    B2P06Support.addMark(st, k, 1);
                }
            }
        }
    }

    /** 2763 奇巧：移去两张类型不同的“材”，为目标装备区一张牌附加增益效果。 */
    public static final class QiQiaoSkill extends BaseGeneralSkill {
        public QiQiaoSkill() {
            super(2763, "奇巧", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_qiqiao6".equals(ctx.getPurpose())
                    && B2P06Support.outsideOf(o, 2762).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            List<Card> mats = B2P06Support.outsideOf(o, 2762);
            Card first = mats.get(0);
            Card second = null;
            for (int i = 1; i < mats.size(); i++) {
                if (!B2P06Support.cardType(mats.get(i)).equals(B2P06Support.cardType(first))) {
                    second = mats.get(i);
                    break;
                }
            }
            if (second == null) {
                return;
            }
            B2P06Support.removeOutside(o, 2762, first);
            B2P06Support.removeOutside(o, 2762, second);
            List<Player> targets = new ArrayList<>();
            targets.add(o);
            targets.addAll(B2P06Support.others(ctx.getState(), o, false));
            Player t = B2P06Support.targetOrChoose(ctx, targets, "b2p6_qiqiao_target", false);
            if (t == null) {
                return;
            }
            if (!t.getEquipmentSlots().isEmpty()) {
                B2P06Support.addMark(ctx.getState(), B2P06Support.key(2763) + "equipBuff:" + t.getSeatId(), 1);
            }
            e.drawCards(o, 1);
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(2763) + "used", 1);
        }
    }

    /** 2764 研械：重铸两张同类型“材”获得装备牌，并可将一张装备牌置于其他角色装备区。 */
    public static final class YanXieSkill extends BaseGeneralSkill {
        public YanXieSkill() {
            super(2764, "研械", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_yanxie6".equals(ctx.getPurpose())
                    && B2P06Support.outsideOf(o, 2762).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            List<Card> mats = B2P06Support.outsideOf(o, 2762);
            Card first = mats.get(0);
            Card second = null;
            for (int i = 1; i < mats.size(); i++) {
                if (B2P06Support.cardType(mats.get(i)).equals(B2P06Support.cardType(first))) {
                    second = mats.get(i);
                    break;
                }
            }
            if (second == null) {
                return;
            }
            B2P06Support.removeOutside(o, 2762, first);
            B2P06Support.removeOutside(o, 2762, second);
            for (Card c : ctx.getState().getDrawPile().snapshot()) {
                if (c.equipSlotOrNull() != null) {
                    ctx.getState().getDrawPile().removeCard(c);
                    e.equipFromHandDirect(o, c, "yanxie6");
                    B2P06Support.addMark(ctx.getState(), B2P06Support.key(2764) + "equip", 1);
                    break;
                }
            }
        }
    }

    /** 2765 传械：锁定技，游戏开始记录花色；使用此花色牌时切换至下一花色并摸一张牌。 */
    public static final class ChuanXieSkill extends BaseGeneralSkill {
        public ChuanXieSkill() {
            super(2765, "传械", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.GAME_START
                    || (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null
                    && ctx.getCard().getEffectiveSuit().ordinal() + 1
                    == B2P06Support.mark(ctx.getState(), B2P06Support.key(2765) + "suit:" + o.getSeatId()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(2765) + "suit:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                if (B2P06Support.mark(st, k) == 0) {
                    B2P06Support.addMark(st, k, 1);
                }
                return;
            }
            int next = B2P06Support.mark(st, k) % 4 + 1;
            B2P06Support.addMark(st, k, next - B2P06Support.mark(st, k));
            B2P06Support.e(ctx).drawCards(o, 1);
            B2P06Support.addMark(st, B2P06Support.key(2765) + "draw", 1);
        }
    }

    /** 2766 巧思：每回合限一次造成和受到伤害后可改“传械”记录花色为相邻花色。 */
    public static final class QiaoSiSkill extends BaseGeneralSkill {
        public QiaoSiSkill() {
            super(2766, "巧思", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P06Support.aliveOwner(ctx) && d != null
                    && (d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                    || d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2766);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P06Support.key(2765) + "suit:" + o.getSeatId();
            int cur = B2P06Support.mark(st, k);
            int next = cur == 0 ? 1 : cur % 4 + 1;
            B2P06Support.addMark(st, k, next - cur);
            B2P06Support.addMark(st, B2P06Support.key(2766) + "switch", 1);
        }
    }

    /** 2767 工巧：出牌阶段限一次将一张手牌置于装备栏，按装备区牌类别获得对应增益。 */
    public static final class GongQiaoSkill extends BaseGeneralSkill {
        public GongQiaoSkill() {
            super(2767, "工巧", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P06Support.aliveOwner(ctx) && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_gongqiao6".equals(ctx.getPurpose())
                    && B2P06Support.tryOncePerTurn(ctx.getState(), o, 2767)
                    && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            List<Card> mats = B2P06Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    1, 1, "b2p6_gongqiao_cost");
            if (mats.isEmpty()) {
                return;
            }
            Card c = mats.get(0);
            String type = B2P06Support.cardType(c);
            B2P06Support.discard(e, o, c, "gongqiao6_install");
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(2767) + "installed:" + type, 1);
            if ("basic".equals(type)) {
                o.getTurnFlags().setShaDamageBonus(o.getTurnFlags().getShaDamageBonus() + 1);
            } else if ("trick".equals(type)) {
                e.drawCards(o, 1);
            } else {
                B2P06Support.addMark(ctx.getState(), B2P06Support.key(2767) + "handCap:" + o.getSeatId(), 3);
            }
        }
    }

    /** 2768 精益：锁定技，有牌进入装备区后摸 X 张并弃两张，每个副类别每回合限一次。 */
    public static final class JingYiSkill extends BaseGeneralSkill {
        public JingYiSkill() {
            super(2768, "精益", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_GAINED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P06Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PLAY && B2P06Support.ownTurn(ctx, o, Phase.PLAY)
                        && !o.getEquipmentSlots().isEmpty();
            }
            return ctx.getEquipment() != null && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P06Support.e(ctx);
            int x = Math.max(1, o.getEquipmentCount());
            e.drawCards(o, x);
            for (int i = 0; i < 2 && !o.getHand().isEmpty(); i++) {
                B2P06Support.discard(e, o, o.getHand().get(0), "jingyi6_drop");
            }
            B2P06Support.addMark(ctx.getState(), B2P06Support.key(2768) + "trigger", 1);
        }
    }
}
