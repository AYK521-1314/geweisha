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

/** B2-P09 文和乱武（cid 600–611/1986，19 技能）实现，全部经 SkillEngine 钩子落地。 */
public final class B2P09SkillsC {
    private B2P09SkillsC() {
    }

    /** 819 狼袭：准备阶段对体力不高于自己的角色造成 0~2 点随机伤害。 */
    public static final class LangXiSkill extends BaseGeneralSkill {
        public LangXiSkill() {
            super(819, "狼袭", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE
                    && B2P09Support.ownTurn(ctx, o, Phase.PREPARE);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P09Support.others(st, o, false)) {
                if (p.getHp() <= o.getHp()) {
                    cands.add(p);
                }
            }
            Player t = B2P09Support.targetOrChoose(ctx, cands, "b2p9_langxi", false);
            Card anchor = o.getHand().isEmpty() ? null : o.getHand().get(0);
            if (t != null && B2P09Support.confirm(e, o, t, "b2p9_langxi", anchor)) {
                int dmg = (st.getRound() + t.getSeatId()) % 3;
                B2P09Support.safeDamage(e, t, o, dmg, "normal", null);
                B2P09Support.addMark(st, B2P09Support.key(819) + "dmg:" + o.getSeatId(), dmg);
                B2P09Support.hit(st, 819, o.getSeatId());
            }
        }
    }

    /** 820 亦算：出牌阶段限一次，锦囊入弃牌堆时减 1 上限并取回。 */
    public static final class YiSuanSkill extends BaseGeneralSkill {
        public YiSuanSkill() {
            super(820, "亦算", EnumSet.of(SkillTag.TRIGGERED), 20,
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
                        && "sn_b2p2_yisuan9".equals(ctx.getPurpose())
                        && B2P09Support.tryOncePerTurn(ctx.getState(), o, 820);
            }
            return ctx.getCard() != null && ctx.getCard().isTrick()
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(820)
                            + "armed:" + o.getSeatId()) > 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
                B2P09Support.addMark(st, B2P09Support.key(820) + "armed:" + o.getSeatId(), 1);
                return;
            }
            Card c = ctx.getCard();
            if (st.getDiscardPile().remove(c)) {
                o.setMaxHp(Math.max(1, o.getMaxHp() - 1));
                o.getHand().add(c);
                e.getSkillEngine().notifyCardGained(o, List.of(c), "b2p9_yisuan");
                B2P09Support.removeMark(st, B2P09Support.key(820) + "armed:" + o.getSeatId());
                B2P09Support.hit(st, 820, o.getSeatId());
            }
        }
    }

    /** 821 贪狈：出牌阶段限一次令目标二选一：你随机获牌或本回合无次数距离。 */
    public static final class TanBeiSkill extends BaseGeneralSkill {
        public TanBeiSkill() {
            super(821, "贪狈", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT, TriggerTiming.DISTANCE_CALC);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                        && "sn_b2p2_tanbei9".equals(ctx.getPurpose())
                        && B2P09Support.tryOncePerTurn(ctx.getState(), o, 821);
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(821)
                            + "free:" + o.getSeatId() + ":" + ctx.getState().getRound()) > 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedSha", true);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                ctx.addNumeric("distance", -5);
                return;
            }
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, true),
                    "b2p9_tanbei", false);
            if (t == null) {
                return;
            }
            String opt = B2P09Support.opt(e, t.getSeatId(), "b2p9_tanbei_opt",
                    List.of("gain", "free"), t.getHand().get(0));
            if ("gain".equals(opt)) {
                B2P09Support.gainFrom(e, o, t, t.getHand().get(0), "b2p9_tanbei");
            } else {
                B2P09Support.addMark(st, B2P09Support.key(821) + "free:"
                        + o.getSeatId() + ":" + st.getRound(), 1);
            }
            B2P09Support.hit(st, 821, o.getSeatId());
        }
    }

    /** 822 伺盗：连续对同目标用两张牌后可将一牌当顺手牵羊。 */
    public static final class SiDaoSkill extends BaseGeneralSkill {
        public SiDaoSkill() {
            super(822, "伺盗", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_SETTLED);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && !ctx.getTargetSeatIds().isEmpty()
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(822)
                            + "cnt:" + o.getSeatId() + ":" + ctx.getState().getRound()) >= 1;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            String k = B2P09Support.key(822) + "cnt:" + o.getSeatId() + ":" + st.getRound();
            int cnt = (int) B2P09Support.mark(st, k) + 1;
            B2P09Support.removeMark(st, k);
            B2P09Support.addMark(st, k, cnt % 2);
            if (cnt % 2 == 0
                    && B2P09Support.confirm(e, o, o, "b2p9_sidao", B2P09Support.anchor(ctx, o))) {
                Player t = st.getSeatById(ctx.getTargetSeatIds().get(0));
                if (t != null && !t.getHand().isEmpty()) {
                    B2P09Support.gainFrom(e, o, t, t.getHand().get(0), "b2p9_sidao");
                }
                B2P09Support.hit(st, 822, o.getSeatId());
            }
        }
    }

    /** 823 兴乱：单目标牌结算完成后获 6 点牌，没有则摸 6 张。 */
    public static final class XingLuanSkill extends BaseGeneralSkill {
        public XingLuanSkill() {
            super(823, "兴乱", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_SETTLED);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getTargetSeatIds().size() == 1
                    && B2P09Support.tryOncePerTurn(ctx.getState(), o, 823);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_xingluan", ctx.getCard())) {
                return;
            }
            Card six = null;
            for (Card c : st.getDrawPile().snapshot()) {
                if (c.getNumber() == 6) {
                    six = c;
                    break;
                }
            }
            if (six != null && st.getDrawPile().removeCard(six)) {
                o.getHand().add(six);
                e.getSkillEngine().notifyCardGained(o, List.of(six), "b2p9_xingluan");
                B2P09Support.addMark(st, B2P09Support.key(823) + "six:" + o.getSeatId(), 1);
            } else {
                B2P09Support.safeDraw(e, o, 6);
                B2P09Support.addMark(st, B2P09Support.key(823) + "draw6:" + o.getSeatId(), 1);
            }
            B2P09Support.hit(st, 823, o.getSeatId());
        }
    }

    /** 824 掠命：主动拼点，同点伤害 2，异点获目标一牌；825 屯军限定装装备。 */
    public static final class LveMingSkill extends BaseGeneralSkill {
        public LveMingSkill() {
            super(824, "掠命", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_lueming9".equals(ctx.getPurpose())
                    && B2P09Support.tryOncePerTurn(ctx.getState(), o, 824);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, true),
                    "b2p9_lueming", false);
            if (t == null) {
                return;
            }
            int point = 1 + (o.getSeatId() + st.getRound()) % 13;
            Card judge = null;
            for (Card c : st.getDrawPile().snapshot()) {
                if (c.getNumber() == point) {
                    judge = c;
                    break;
                }
            }
            boolean same = judge != null && judge.getNumber() == point;
            if (same) {
                B2P09Support.safeDamage(e, t, o, 2, "normal", judge);
            } else if (!t.getHand().isEmpty()) {
                B2P09Support.gainFrom(e, o, t, t.getHand().get(0), "b2p9_lueming");
            }
            B2P09Support.addMark(st, B2P09Support.key(824) + "used:" + o.getSeatId(), 1);
            B2P09Support.hit(st, 824, o.getSeatId());
        }
    }

    /** 825 屯军：限定技，按掠命次数令一名角色获得不同类型装备。 */
    public static final class TunJunSkill extends BaseGeneralSkill {
        public TunJunSkill() {
            super(825, "屯军", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 825);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_tunjun", B2P09Support.anchor(ctx, o))) {
                return;
            }
            B2P09Support.markLimitedUsed(ctx, o, 825);
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                    "b2p9_tunjun", false);
            if (t == null) {
                return;
            }
            int x = (int) B2P09Support.mark(st, B2P09Support.key(824) + "used:" + o.getSeatId());
            int got = 0;
            for (Card c : st.getDrawPile().snapshot()) {
                if (got >= x) {
                    break;
                }
                EquipSlot slot = c.equipSlotOrNull();
                if (slot != null && t.getEquipment(slot).isEmpty()
                        && st.getDrawPile().removeCard(c)) {
                    t.equip(new com.sgsreplica.core.sgs.model.Equipment(c, slot,
                            slot == EquipSlot.WEAPON ? 3 : 0, 0, 0));
                    got++;
                }
            }
            e.getSkillEngine().syncEquipmentSkills();
            B2P09Support.addMark(st, B2P09Support.key(825) + "equip:" + t.getSeatId(), got);
            B2P09Support.hit(st, 825, o.getSeatId());
        }
    }

    /** 834 掳掠：出牌阶段开始选择手牌更少者全交手牌翻面或翻面视为用杀。 */
    public static final class LuLveSkill extends BaseGeneralSkill {
        public LuLveSkill() {
            super(834, "掳掠", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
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
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P09Support.others(st, o, false)) {
                if (!p.getHand().isEmpty() && p.getHand().size() < o.getHand().size()) {
                    cands.add(p);
                }
            }
            Player t = B2P09Support.targetOrChoose(ctx, cands, "b2p9_lulve", false);
            if (t == null || !B2P09Support.confirm(e, o, t, "b2p9_lulve", B2P09Support.anchor(ctx, o))) {
                return;
            }
            String opt = B2P09Support.opt(e, t.getSeatId(), "b2p9_lulve_opt",
                    List.of("give", "flip_sha"), t.getHand().get(0));
            t.setFaceDown(!t.isFaceDown());
            if ("give".equals(opt)) {
                for (Card c : new ArrayList<>(t.getHand())) {
                    B2P09Support.gainFrom(e, o, t, c, "b2p9_lulve");
                }
                o.setFaceDown(!o.isFaceDown());
            } else {
                B2P09Support.virtualSha(e, t, o, "b2p9_lulve");
            }
            B2P09Support.addMark(st, B2P09Support.key(834) + "opt:" + o.getSeatId(), opt.hashCode());
            B2P09Support.hit(st, 834, o.getSeatId());
        }
    }

    /** 835 追袭：锁定技，翻面状态不同者相互伤害 +1。 */
    public static final class ZhuiXiSkill extends BaseGeneralSkill {
        public ZhuiXiSkill() {
            super(835, "追袭", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_BEFORE);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getActor() != null && ctx.getTarget() != null
                    && (ctx.getActor().getSeatId() == o.getSeatId()
                        || ctx.getTarget().getSeatId() == o.getSeatId())
                    && ctx.getActor().isFaceDown() != ctx.getTarget().isFaceDown();
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
            B2P09Support.hit(ctx.getState(), 835, ownerOf(ctx).getSeatId());
        }
    }

    /** 836 抗歌：首回合绑定角色，其回合外获牌你摸等量、濒死可救至 1、死亡弃牌失血。 */
    public static final class KangGeSkill extends BaseGeneralSkill {
        public KangGeSkill() {
            super(836, "抗歌", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_START, TriggerTiming.CARD_GAINED,
                    TriggerTiming.DYING, TriggerTiming.PLAYER_DEATH);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            int mate = (int) B2P09Support.mark(ctx.getState(), B2P09Support.key(836) + "mate:" + o.getSeatId());
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                        && B2P09Support.mark(ctx.getState(), B2P09Support.key(836) + "bound:" + o.getSeatId()) == 0;
            }
            if (mate <= 0) {
                return false;
            }
            return (ctx.getTiming() == TriggerTiming.CARD_GAINED && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == mate
                        && ctx.getState().getCurrentPlayer() != null
                        && ctx.getState().getCurrentPlayer().getSeatId() != mate)
                    || (ctx.getTiming() == TriggerTiming.DYING && ctx.getTarget() != null
                        && ctx.getTarget().getSeatId() == mate)
                    || (ctx.getTiming() == TriggerTiming.PLAYER_DEATH && ctx.getTarget() != null
                        && ctx.getTarget().getSeatId() == mate);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            String mk = B2P09Support.key(836) + "mate:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.others(st, o, false),
                        "b2p9_kangge", false);
                if (t != null) {
                    B2P09Support.addMark(st, mk, t.getSeatId());
                    B2P09Support.addMark(st, B2P09Support.key(836) + "bound:" + o.getSeatId(), 1);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                int n = Math.min(3, Math.max(1, ctx.getCards().size()));
                B2P09Support.safeDraw(e, o, n);
                B2P09Support.addMark(st, B2P09Support.key(836) + "draw:" + o.getSeatId(), n);
            } else if (ctx.getTiming() == TriggerTiming.DYING) {
                Player t = st.getSeatById((int) B2P09Support.mark(st, mk));
                if (t != null && t.getHp() < 1 && B2P09Support.confirm(e, o, t, "b2p9_kangge_save",
                        B2P09Support.anchor(ctx, o))) {
                    B2P09Support.safeHeal(e, t, 1 - t.getHp());
                }
            } else {
                for (Card c : new ArrayList<>(B2P09Support.handAndEquip(e, o))) {
                    B2P09Support.discardAny(e, o, c, "b2p9_kangge_death");
                }
                B2P09Support.safeLoseHp(e, o, 1, "b2p9_kangge_death");
            }
            B2P09Support.hit(st, 836, o.getSeatId());
        }
    }

    /** 837 节烈：受非自己/抗歌角色伤害时可防伤并失 X 体力令抗歌者获 X 张同花色牌。 */
    public static final class JieLieSkill extends BaseGeneralSkill {
        public JieLieSkill() {
            super(837, "节烈", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_BEFORE);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx), src = ctx.getActor();
            int mate = (int) B2P09Support.mark(ctx.getState(), B2P09Support.key(836) + "mate:" + o.getSeatId());
            return B2P09Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId() && src != null
                    && src.getSeatId() != o.getSeatId() && src.getSeatId() != mate
                    && ctx.getDamage() != null && ctx.getDamage().getAmount() > 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, ctx.getActor(), "b2p9_jielie", ctx.getCard())) {
                return;
            }
            int x = ctx.getDamage().getAmount();
            ctx.getDamage().prevent();
            String suit = B2P09Support.opt(e, o.getSeatId(), "b2p9_jielie_opt",
                    List.of("红桃", "方块", "黑桃", "梅花"), ctx.getCard());
            B2P09Support.safeLoseHp(e, o, x, "b2p9_jielie");
            Player mate = st.getSeatById((int) B2P09Support.mark(st,
                    B2P09Support.key(836) + "mate:" + o.getSeatId()));
            int got = 0;
            if (mate != null) {
                for (Card c : new ArrayList<>(st.getDiscardPile())) {
                    if (got >= x) {
                        break;
                    }
                    if (suit.equals(B2P09Support.suit(c).getLabel()) && st.getDiscardPile().remove(c)) {
                        mate.getHand().add(c);
                        e.getSkillEngine().notifyCardGained(mate, List.of(c), "b2p9_jielie");
                        got++;
                    }
                }
            }
            B2P09Support.addMark(st, B2P09Support.key(837) + "gain:" + o.getSeatId(), got);
            B2P09Support.hit(st, 837, o.getSeatId());
        }
    }

    /** 840 狼灭：其他角色结束阶段二选一，弃牌摸二或弃牌伤害一。 */
    public static final class LangMieSkill extends BaseGeneralSkill {
        public LangMieSkill() {
            super(840, "狼灭", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId();
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx), t = ctx.getActor();
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (o.getHand().isEmpty()
                    || !B2P09Support.confirm(e, o, t, "b2p9_langmie", B2P09Support.anchor(ctx, o))) {
                return;
            }
            String opt = B2P09Support.opt(e, o.getSeatId(), "b2p9_langmie_opt",
                    List.of("draw2", "damage"), o.getHand().get(0));
            Card cost = o.getHand().get(0);
            if (B2P09Support.discard(e, o, cost, "b2p9_langmie")) {
                if ("damage".equals(opt)) {
                    B2P09Support.safeDamage(e, t, o, 1, "normal", cost);
                } else {
                    B2P09Support.safeDraw(e, o, 2);
                }
                B2P09Support.hit(st, 840, o.getSeatId());
            }
        }
    }

    /** 841 粮绝：黑牌进出判定/装备区摸二并失血；842 挡灾将他人判定牌移至自己判定区。 */
    public static final class LiangJueSkill extends BaseGeneralSkill {
        public LiangJueSkill() {
            super(841, "粮绝", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_GAINED, TriggerTiming.EQUIP_LOSE);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!B2P09Support.aliveOwner(ctx) || ctx.getCards().isEmpty()) {
                return false;
            }
            for (Card c : ctx.getCards()) {
                if (B2P09Support.isBlack(c) && (B2P09Support.isEquip(c) || c.isDelayedTrick())) {
                    return true;
                }
            }
            return false;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P09Support.e(ctx);
            int black = 0;
            for (Card c : ctx.getCards()) {
                if (B2P09Support.isBlack(c)) {
                    black++;
                }
            }
            if (black > 0) {
                B2P09Support.safeDraw(e, o, 2 * black);
                if (o.getHp() > 1) {
                    B2P09Support.safeLoseHp(e, o, 1, "b2p9_liangjue");
                }
                B2P09Support.hit(ctx.getState(), 841, o.getSeatId());
            }
        }
    }

    /** 842 挡灾：出牌阶段开始将其他角色判定区牌移到自己判定区。 */
    public static final class DangZaiSkill extends BaseGeneralSkill {
        public DangZaiSkill() {
            super(842, "挡灾", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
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
            if (!B2P09Support.confirm(e, o, o, "b2p9_dangzai", B2P09Support.anchor(ctx, o))) {
                return;
            }
            int moved = 0;
            for (Player t : B2P09Support.aliveAll(st)) {
                if (t.getSeatId() == o.getSeatId()) {
                    continue;
                }
                for (Card c : new ArrayList<>(t.getJudgeArea())) {
                    if (t.getJudgeArea().remove(c)) {
                        o.getJudgeArea().add(c);
                        moved++;
                    }
                }
            }
            B2P09Support.addMark(st, B2P09Support.key(842) + "move:" + o.getSeatId(), moved);
            B2P09Support.hit(st, 842, o.getSeatId());
        }
    }

    /** 1957 宵袭：出牌阶段开始减 1~2 上限，获范围内牌或视为用 X 张杀。 */
    public static final class XiaoXiSkill extends BaseGeneralSkill {
        public XiaoXiSkill() {
            super(1957, "宵袭", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PHASE_START);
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
            int x = Math.min(2, Math.max(0, o.getMaxHp() - 1));
            if (x > 0) {
                o.setMaxHp(o.getMaxHp() - x);
            }
            String opt = B2P09Support.opt(e, o.getSeatId(), "b2p9_xiaoxi_opt",
                    List.of("take", "sha"), B2P09Support.anchor(ctx, o));
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P09Support.others(st, o, false)) {
                if (com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(st, o, p) <= 3) {
                    cands.add(p);
                }
            }
            Player t = B2P09Support.targetOrChoose(ctx, cands, "b2p9_xiaoxi", false);
            if (t != null) {
                if ("take".equals(opt)) {
                    for (int i = 0; i < x && !t.getHand().isEmpty(); i++) {
                        B2P09Support.gainFrom(e, o, t, t.getHand().get(0), "b2p9_xiaoxi");
                    }
                } else {
                    for (int i = 0; i < x; i++) {
                        B2P09Support.virtualSha(e, o, t, "b2p9_xiaoxi");
                    }
                }
            }
            B2P09Support.addMark(st, B2P09Support.key(1957) + "x:" + o.getSeatId(), x);
            B2P09Support.hit(st, 1957, o.getSeatId());
        }
    }

    /** 1958 熊扰：限定技，准备阶段禁他人非锁定技并将上限增至 7 摸差量牌。 */
    public static final class XiongRaoSkill extends BaseGeneralSkill {
        public XiongRaoSkill() {
            super(1958, "熊扰", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE
                    && B2P09Support.ownTurn(ctx, o, Phase.PREPARE)
                    && !B2P09Support.limitedUsed(ctx.getState(), o.getSeatId(), 1958);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (!B2P09Support.confirm(e, o, o, "b2p9_xiongrao", B2P09Support.anchor(ctx, o))) {
                return;
            }
            B2P09Support.markLimitedUsed(ctx, o, 1958);
            for (Player p : B2P09Support.aliveAll(st)) {
                if (p.getSeatId() != o.getSeatId()) {
                    B2P02Support.markNonLockVeto(st, p.getSeatId());
                    B2P02Support.ensureNonLockVetoRule(e);
                }
            }
            int delta = Math.max(0, 7 - o.getMaxHp());
            o.setMaxHp(7);
            B2P09Support.safeDraw(e, o, delta);
            B2P09Support.addMark(st, B2P09Support.key(1958) + "delta:" + o.getSeatId(), delta);
            B2P09Support.hit(st, 1958, o.getSeatId());
        }
    }

    /** 2454 狡黠：出牌阶段手牌视为杀且对每人首张杀无距离次数。 */
    public static final class JiaoJieSkill extends BaseGeneralSkill {
        public JiaoJieSkill() {
            super(2454, "狡黠", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_LIMIT, TriggerTiming.DISTANCE_CALC);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PLAY && B2P09Support.ownTurn(ctx, o, Phase.PLAY);
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && B2P09Support.mark(ctx.getState(), B2P09Support.key(2454)
                            + "on:" + o.getSeatId() + ":" + ctx.getState().getRound()) > 0;
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (B2P09Support.confirm(e(ctx), o, o, "b2p9_jiaojie", B2P09Support.anchor(ctx, o))) {
                    B2P09Support.addMark(st, B2P09Support.key(2454)
                            + "on:" + o.getSeatId() + ":" + st.getRound(), 1);
                }
                B2P09Support.hit(st, 2454, o.getSeatId());
                return;
            }
            ctx.setFlag("unlimitedSha", true);
            ctx.addNumeric("distance", -5);
        }
        private static GameEngine e(SkillContext ctx) {
            return ctx.getEngine();
        }
    }

    /** 2455 狐魅：出牌阶段主动令体力不高于本阶段伤害数的角色摸牌/交牌/回血。 */
    public static final class HuMeiSkill extends BaseGeneralSkill {
        public HuMeiSkill() {
            super(2455, "狐魅", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DAMAGE_AFTER);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P09Support.aliveOwner(ctx)) {
                return false;
            }
            return ctx.getTiming() == TriggerTiming.DAMAGE_AFTER
                    ? ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    : B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                        && "sn_b2p2_humei9".equals(ctx.getPurpose())
                        && !B2P09Support.others(ctx.getState(), o, false).isEmpty();
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                B2P09Support.addMark(st, B2P09Support.key(2455) + "dmg:" + o.getSeatId(), 1);
                return;
            }
            int x = (int) B2P09Support.mark(st, B2P09Support.key(2455) + "dmg:" + o.getSeatId());
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P09Support.others(st, o, false)) {
                if (p.getHp() <= x) {
                    cands.add(p);
                }
            }
            Player t = B2P09Support.targetOrChoose(ctx, cands, "b2p9_humei", false);
            if (t == null) {
                return;
            }
            String opt = B2P09Support.opt(e, o.getSeatId(), "b2p9_humei_opt",
                    List.of("draw", "give", "heal"), B2P09Support.anchor(ctx, o));
            if ("draw".equals(opt)) {
                B2P09Support.safeDraw(e, t, 1);
            } else if ("give".equals(opt) && !t.getHand().isEmpty()) {
                B2P09Support.gainFrom(e, o, t, t.getHand().get(0), "b2p9_humei");
            } else {
                B2P09Support.safeHeal(e, t, 1);
            }
            B2P09Support.hit(st, 2455, o.getSeatId());
        }
    }

    /** 2625 凶算：出牌阶段限一次弃一牌伤害一目标并摸三，非自己则自失一血。 */
    public static final class XiongSuanSkill extends BaseGeneralSkill {
        public XiongSuanSkill() {
            super(2625, "凶算", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }
        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P09Support.aliveOwner(ctx) && B2P09Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_xiongsuan9".equals(ctx.getPurpose())
                    && !o.getHand().isEmpty()
                    && B2P09Support.tryOncePerTurn(ctx.getState(), o, 2625);
        }
        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P09Support.e(ctx);
            List<Card> picked = B2P09Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    1, 1, "b2p9_xiongsuan");
            if (picked.isEmpty() || !B2P09Support.discard(e, o, picked.get(0), "b2p9_xiongsuan")) {
                return;
            }
            Player t = B2P09Support.targetOrChoose(ctx, B2P09Support.aliveAll(st),
                    "b2p9_xiongsuan", false);
            if (t == null) {
                return;
            }
            B2P09Support.safeDamage(e, t, o, 1, "normal", picked.get(0));
            B2P09Support.safeDraw(e, o, 3);
            if (t.getSeatId() != o.getSeatId()) {
                B2P09Support.safeLoseHp(e, o, 1, "b2p9_xiongsuan");
            }
            B2P09Support.hit(st, 2625, o.getSeatId());
        }
    }
}
