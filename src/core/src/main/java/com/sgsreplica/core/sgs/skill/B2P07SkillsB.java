package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P07 中段（cid 410–419，天梁/天机，22 技能）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P07SkillsB {
    private B2P07SkillsB() {
    }

    /** 797 观潮：出牌阶段开始选递增/递减，使用牌点数满足单调则摸一。 */
    public static final class GuanChaoSkill extends BaseGeneralSkill {
        public GuanChaoSkill() {
            super(797, "观潮", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_USE_DECLARED, TriggerTiming.TURN_END);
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
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P07Support.mark(ctx.getState(), B2P07Support.key(797) + "mode:" + o.getSeatId()) > 0;
            }
            return B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_guanchao7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 797);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String kMode = B2P07Support.key(797) + "mode:" + o.getSeatId();
            String kLast = B2P07Support.key(797) + "last:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                st.setGlobalMark(kMode, 0);
                st.setGlobalMark(kLast, 0);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
                String pick = B2P07Support.opt(e, o.getSeatId(), "guanchao7_opt",
                        List.of("asc", "desc"), B2P07Support.anchor(ctx, o));
                st.setGlobalMark(kMode, "asc".equals(pick) ? 1 : 2);
                B2P07Support.addMark(st, B2P07Support.key(797) + "set", 1);
                return;
            }
            int mode = st.getGlobalMark(kMode);
            int last = st.getGlobalMark(kLast);
            int point = ctx.getCard() == null ? 0 : ctx.getCard().getNumber();
            if (last == 0 || (mode == 1 && point > last) || (mode == 2 && point < last)) {
                e.drawCards(o, 1);
                B2P07Support.addMark(st, B2P07Support.key(797) + "draw", 1);
            }
            st.setGlobalMark(kLast, point);
        }
    }

    /** 2706 逊贤：每名角色回合限一次，使用或打出的牌置入弃牌堆时，可交给手牌或体力比你多的角色。 */
    public static final class XunXianSkill extends BaseGeneralSkill {
        public XunXianSkill() {
            super(2706, "逊贤", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.B2_CARD_TO_DISCARD_BATCH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx) || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != o.getSeatId() || ctx.getCards().isEmpty()) {
                return false;
            }
            GameState st = ctx.getState();
            String k = B2P07Support.key(2706) + "round:" + o.getSeatId() + ":" + st.getRound();
            if (st.getGlobalMark(k) != 0) {
                return false;
            }
            for (Player p : B2P07Support.others(st, o, false)) {
                if (p.getHand().size() > o.getHand().size() || p.getHp() > o.getHp()) {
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
            st.setGlobalMark(B2P07Support.key(2706) + "round:" + o.getSeatId() + ":" + st.getRound(), 1);
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P07Support.others(st, o, false)) {
                if (p.getHand().size() > o.getHand().size() || p.getHp() > o.getHp()) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty() || !B2P07Support.confirm(e, o, o, "b2p7_xunxian", ctx.getCard())) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_xunxian_target", false);
            if (t == null) {
                return;
            }
            Card c = ctx.getCards().get(0);
            if (st.getDiscardPile().remove(c)) {
                t.getHand().add(c);
                e.getSkillEngine().notifyCardGained(t, List.of(c), "xunxian7_give");
                B2P07Support.addMark(st, B2P07Support.key(2706) + "give", 1);
            }
        }
    }

    /** 725 恂恂：摸牌阶段开始时观看牌堆顶四张，两张置顶、其余置底。 */
    public static final class XunXunSkill extends BaseGeneralSkill {
        public XunXunSkill() {
            super(725, "恂恂", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DRAW_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.ownTurn(ctx, o, Phase.DRAW)
                    && ctx.getState().getDrawPile().size() >= 4;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_xunxun", B2P07Support.anchor(ctx, o))) {
                return;
            }
            List<Card> viewed = B2P07Support.peekTop(e, 4);
            if (viewed.size() < 4) {
                return;
            }
            List<Card> top = new ArrayList<>(viewed.subList(0, 2));
            List<Card> bottom = new ArrayList<>(viewed.subList(2, 4));
            e.reorderDrawPileTop(o, viewed, top, bottom);
            B2P07Support.addMark(st, B2P07Support.key(725) + "reorder", 1);
        }
    }

    /** 2704 忘隙：造成或受到其他角色的1点伤害后，摸两张牌并交其一张。 */
    public static final class WangXiSkill extends BaseGeneralSkill {
        public WangXiSkill() {
            super(2704, "忘隙", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            if (!B2P07Support.aliveOwner(ctx) || d == null || d.getAmount() != 1) {
                return false;
            }
            boolean asSource = d.getSource() != null && d.getSource().getSeatId() == o.getSeatId();
            boolean asVictim = d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId();
            return (asSource && d.getVictim() != null && !d.getVictim().isDead())
                    || (asVictim && d.getSource() != null && !d.getSource().isDead());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            Player other = d.getVictim().getSeatId() == o.getSeatId() ? d.getSource() : d.getVictim();
            GameEngine e = B2P07Support.e(ctx);
            if (other == null || !B2P07Support.confirm(e, o, other, "b2p7_wangxi", d.getSourceCard())) {
                return;
            }
            e.drawCards(o, 2);
            if (!o.getHand().isEmpty()) {
                B2P07Support.give(e, o, other, o.getHand().get(0), "wangxi7_give");
            }
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(2704) + "draw", 2);
        }
    }

    /** 269 郡兵：一名角色结束阶段若手牌<2可摸1，然后将其所有手牌交给你，你交还等量。 */
    public static final class JunBingSkill extends BaseGeneralSkill {
        public JunBingSkill() {
            super(269, "郡兵", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId()
                    && ctx.getActor().getHand().size() < 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getActor();
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, t, t, "b2p7_junbing", B2P07Support.anchor(ctx, t))) {
                return;
            }
            e.drawCards(t, 1);
            List<Card> all = new ArrayList<>(t.getHand());
            for (Card c : all) {
                B2P07Support.give(e, t, o, c, "junbing7_in");
            }
            List<Card> back = new ArrayList<>(o.getHand().subList(0, Math.min(all.size(), o.getHand().size())));
            for (Card c : back) {
                B2P07Support.give(e, o, t, c, "junbing7_out");
            }
            B2P07Support.addMark(st, B2P07Support.key(269) + "exchange", all.size());
        }
    }

    /** 270 去疾：出牌阶段限一次，若已受伤，弃X牌选至多X名受伤角色各回1；若弃黑牌则失去1体力。 */
    public static final class QuJiSkill extends BaseGeneralSkill {
        public QuJiSkill() {
            super(270, "去疾", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_quji7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 270)
                    && o.getHp() < o.getMaxHp() && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            int x = o.getMaxHp() - o.getHp();
            List<Card> mats = B2P07Support.activeMaterials(ctx, new ArrayList<>(o.getHand()), 1, x, "b2p7_quji_cost");
            if (mats.isEmpty()) {
                return;
            }
            boolean black = false;
            for (Card c : mats) {
                if (B2P07Support.discard(e, o, c, "quji7_drop")) {
                    black |= B2P07Support.isBlackSuit(c.getEffectiveSuit());
                }
            }
            List<Player> wounded = new ArrayList<>();
            for (Player p : B2P07Support.aliveAll(st)) {
                if (p.getHp() < p.getMaxHp()) {
                    wounded.add(p);
                }
            }
            List<Player> picked = B2P07Support.targetsOrChoose(ctx, wounded, 0, mats.size(),
                    "b2p7_quji_target", false);
            for (Player p : picked) {
                e.healPlayer(p, 1);
            }
            B2P07Support.addMark(st, B2P07Support.key(270) + "heal", picked.size());
            if (black) {
                e.getSkillEngine().notifyHpLose(o, o, 1, null);
                o.setHp(o.getHp() - 1);
                B2P07Support.addMark(st, B2P07Support.key(270) + "blackCost", 1);
            }
        }
    }

    /** 799 安东：受到其他角色伤害时，令来源选防止伤害（红桃不计手牌上限）或获得你手牌中红桃。 */
    public static final class AnDongSkill extends BaseGeneralSkill {
        public AnDongSkill() {
            super(799, "安东", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.B2_HAND_LIMIT_COUNT, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId()
                        && d.getSource() != null && d.getSource().getSeatId() != o.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return true;
            }
            return ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(799) + "heart:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String kHeart = B2P07Support.key(799) + "heart:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                B2P07Support.removeMark(st, kHeart);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                int hearts = 0;
                for (Card c : o.getHand()) {
                    if (c.getEffectiveSuit() == Suit.HEART) {
                        hearts++;
                    }
                }
                ctx.addNumeric("countedHand", -hearts);
                return;
            }
            Player src = ctx.getDamage().getSource();
            if (!B2P07Support.confirm(e, o, src, "b2p7_andong", ctx.getDamage().getSourceCard())) {
                return;
            }
            String pick = B2P07Support.opt(e, src.getSeatId(), "andong7_opt", List.of("prevent", "take"),
                    ctx.getDamage().getSourceCard());
            if ("prevent".equals(pick)) {
                ctx.getDamage().prevent();
                st.setGlobalMark(kHeart, 1);
                B2P07Support.addMark(st, B2P07Support.key(799) + "prevent", 1);
            } else {
                int n = 0;
                for (Card c : new ArrayList<>(o.getHand())) {
                    if (c.getEffectiveSuit() == Suit.HEART && B2P07Support.gainFrom(e, src, o, c, "andong7_take")) {
                        n++;
                    }
                }
                B2P07Support.addMark(st, B2P07Support.key(799) + "taken", n);
            }
        }
    }

    /** 800 应势：出牌阶段开始时若无“酬”，将所有红桃牌置于一名其他角色旁；有“酬”角色受伤后其可获1酬。 */
    public static final class YingShiSkill extends BaseGeneralSkill {
        public YingShiSkill() {
            super(800, "应势", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DAMAGE_AFTER, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PLAY && B2P07Support.ownTurn(ctx, o, Phase.PLAY);
            }
            if (ctx.getTiming() == TriggerTiming.PLAYER_DEATH) {
                return ctx.getTarget() != null
                        && B2P07Support.outsideOf(o, 800) != null
                        && !B2P07Support.outsideOf(ctx.getTarget(), 800).isEmpty();
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getVictim() != null && d.getAmount() > 0
                    && !B2P07Support.outsideOf(d.getVictim(), 800).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                boolean any = false;
                for (Player p : B2P07Support.aliveAll(st)) {
                    any |= !B2P07Support.outsideOf(p, 800).isEmpty();
                }
                if (any || B2P07Support.others(st, o, false).isEmpty()
                        || !B2P07Support.confirm(e, o, o, "b2p7_yingshi", B2P07Support.anchor(ctx, o))) {
                    return;
                }
                Player t = B2P07Support.targetOrChoose(ctx, B2P07Support.others(st, o, false),
                        "b2p7_yingshi_target", false);
                if (t == null) {
                    return;
                }
                int n = 0;
                for (Card c : new ArrayList<>(o.getHand())) {
                    if (c.getEffectiveSuit() == Suit.HEART && e.putCardOutsideFrom(o, t, 800, c, "yingshi7_put")) {
                        n++;
                    }
                }
                B2P07Support.addMark(st, B2P07Support.key(800) + "put", n);
                return;
            }
            Player holder = ctx.getTiming() == TriggerTiming.PLAYER_DEATH
                    ? ctx.getTarget() : ctx.getDamage().getVictim();
            List<Card> pool = new ArrayList<>(B2P07Support.outsideOf(holder, 800));
            if (pool.isEmpty()) {
                return;
            }
            boolean death = ctx.getTiming() == TriggerTiming.PLAYER_DEATH;
            List<Card> taken = new ArrayList<>();
            for (Card c : (death ? pool : List.of(pool.get(0)))) {
                if (B2P07Support.removeOutside(holder, 800, c)) {
                    e.getSkillEngine().notifyCardOutsideChange(holder, 800, c, "in", "yingshi7_leave");
                    taken.add(c);
                }
            }
            Player taker = death ? o : ctx.getDamage().getSource();
            if (taker == null || taker.isDead()) {
                taker = o;
            }
            taker.getHand().addAll(taken);
            e.getSkillEngine().notifyCardGained(taker, taken, "yingshi7_claim");
            B2P07Support.addMark(st, B2P07Support.key(800) + "claim", taken.size());
        }
    }

    /** 801 图射：使用非装备牌指定目标后，若你没有基本牌，摸等于目标数的牌。 */
    public static final class TuSheSkill extends BaseGeneralSkill {
        public TuSheSkill() {
            super(801, "图射", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx) || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != o.getSeatId() || ctx.getCard() == null
                    || B2P07Support.isEquip(ctx.getCard()) || ctx.getTargetSeatIds().isEmpty()) {
                return false;
            }
            for (Card c : o.getHand()) {
                if (B2P07Support.isBasic(c)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            if (!B2P07Support.confirm(e, o, o, "b2p7_tushe", ctx.getCard())) {
                return;
            }
            int n = Math.max(1, ctx.getTargetSeatIds().size());
            e.drawCards(o, n);
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(801) + "draw", n);
        }
    }

    /** 802 立牧：出牌阶段可将方块牌当乐不思蜀对自己使用并回1；判定区有牌时对其他角色用牌无次数/距离限制。 */
    public static final class LiMuSkill extends BaseGeneralSkill {
        public LiMuSkill() {
            super(802, "立牧", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return o.getJudgeArea() != null && !o.getJudgeArea().isEmpty()
                        && ("sha_limit".equals(ctx.getPurpose()) || "sha_distance".equals(ctx.getPurpose()));
            }
            return B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_limu7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 802)
                    && B2P07Support.findHand(o, c -> c.getEffectiveSuit() == Suit.DIAMOND) != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedSha", true);
                ctx.setFlag("shaDistanceUnlimited", true);
                B2P07Support.addMark(st, B2P07Support.key(802) + "unlimited", 1);
                return;
            }
            ctx.setFlag("handled", true);
            List<Card> mats = B2P07Support.activeMaterials(ctx, new ArrayList<>(o.getHand()), 1, 1,
                    "b2p7_limu_cost");
            if (mats.isEmpty() || mats.get(0).getEffectiveSuit() != Suit.DIAMOND) {
                return;
            }
            Card c = mats.get(0);
            B2P07Support.discard(e, o, c, "limu7_virtual");
            Card le = e.newVirtualCardMeta(Card.SPELL_LEBU, "乐不思蜀");
            o.getJudgeArea().add(le);
            e.healPlayer(o, 1);
            B2P07Support.addMark(st, B2P07Support.key(802) + "use", 1);
        }
    }

    /** 259 义舍：结束阶段若无“米”摸2并置2张为米；最后一张米移走后回1血。 */
    public static final class YiSheSkill extends BaseGeneralSkill {
        public YiSheSkill() {
            super(259, "义舍", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.CARD_OUTSIDE_CHANGE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getPhase() == Phase.PLAY && B2P07Support.ownTurn(ctx, o, Phase.PLAY);
            }
            return ctx.getNumeric("skillGroup", 259) == 259
                    && B2P07Support.outsideOf(o, 259).isEmpty()
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(259) + "armed:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String kArmed = B2P07Support.key(259) + "armed:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.CARD_OUTSIDE_CHANGE) {
                B2P07Support.removeMark(st, kArmed);
                e.healPlayer(o, 1);
                B2P07Support.addMark(st, B2P07Support.key(259) + "heal", 1);
                return;
            }
            if (!B2P07Support.outsideOf(o, 259).isEmpty()
                    || !B2P07Support.confirm(e, o, o, "b2p7_yishe", B2P07Support.anchor(ctx, o))) {
                return;
            }
            e.drawCards(o, 2);
            int n = 0;
            for (Card c : new ArrayList<>(o.getHand().subList(0, Math.min(2, o.getHand().size())))) {
                if (e.putCardOutside(o, 259, c, "yishe7_put")) {
                    n++;
                }
            }
            if (n > 0) {
                st.setGlobalMark(kArmed, 1);
                B2P07Support.addMark(st, B2P07Support.key(259) + "put", n);
            }
        }
    }

    /** 260 布施：受到1点伤害后或对他人造成1点伤害后，受伤角色可获一张“米”。 */
    public static final class BuShi7Skill extends BaseGeneralSkill {
        public BuShi7Skill() {
            super(260, "布施", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            if (!B2P07Support.aliveOwner(ctx) || d == null || d.getAmount() != 1 || d.getVictim() == null) {
                return false;
            }
            boolean related = d.getVictim().getSeatId() == o.getSeatId()
                    || (d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                    && d.getVictim().getSeatId() != o.getSeatId());
            return related && !B2P07Support.outsideOf(o, 259).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player victim = ctx.getDamage().getVictim();
            GameEngine e = B2P07Support.e(ctx);
            if (!B2P07Support.confirm(e, victim, victim, "b2p7_bushi", ctx.getDamage().getSourceCard())) {
                return;
            }
            Card c = B2P07Support.outsideOf(o, 259).get(0);
            B2P07Support.removeOutside(o, 259, c);
            victim.getHand().add(c);
            e.getSkillEngine().notifyCardOutsideChange(o, 259, c, "in", "bushi7_leave");
            e.getSkillEngine().notifyCardGained(victim, List.of(c), "bushi7_take");
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(260) + "take", 1);
        }
    }

    /** 261 米道：判定牌生效前，可打出一张“米”代替之。 */
    public static final class MiDaoSkill extends BaseGeneralSkill {
        public MiDaoSkill() {
            super(261, "米道", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.JUDGE_REPLACE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getJudge() != null
                    && !ctx.getJudge().hasReplacedBy(o.getSeatId())
                    && !B2P07Support.outsideOf(o, 259).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            if (!B2P07Support.confirm(e, o, o, "b2p7_midao", ctx.getCard())) {
                return;
            }
            Card c = B2P07Support.outsideOf(o, 259).get(0);
            B2P07Support.removeOutside(o, 259, c);
            e.getSkillEngine().notifyCardOutsideChange(o, 259, c, "in", "midao7_leave");
            ctx.getJudge().replaceJudgeCard(c, o.getSeatId());
            B2P07Support.addMark(ctx.getState(), B2P07Support.key(261) + "replace", 1);
        }
    }

    /** 378 谦雅：成为锦囊牌目标后，可将任意张手牌交给一名其他角色。 */
    public static final class QianYaSkill extends BaseGeneralSkill {
        public QianYaSkill() {
            super(378, "谦雅", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null && !B2P07Support.isBasic(ctx.getCard())
                    && !B2P07Support.isEquip(ctx.getCard()) && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Player> cands = B2P07Support.others(st, o, false);
            if (cands.isEmpty() || !B2P07Support.confirm(e, o, o, "b2p7_qianya", ctx.getCard())) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_qianya_target", false);
            List<Card> pick = B2P07Support.chooseAny(e, o.getSeatId(), "b2p7_qianya_give",
                    new ArrayList<>(o.getHand()), 1, o.getHand().size());
            int n = 0;
            for (Card c : pick) {
                if (B2P07Support.give(e, o, t, c, "qianya7_give")) {
                    n++;
                }
            }
            B2P07Support.addMark(st, B2P07Support.key(378) + "give", n);
        }
    }

    /** 379 说盟：出牌阶段结束时与一名角色拼点，赢视为用无中生有，没赢视为其对你用过河拆桥。 */
    public static final class ShuiMengSkill extends BaseGeneralSkill {
        public ShuiMengSkill() {
            super(379, "说盟", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && !o.getHand().isEmpty() && !B2P07Support.others(ctx.getState(), o, true).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_shuimeng", B2P07Support.anchor(ctx, o))) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, B2P07Support.others(st, o, true),
                    "b2p7_shuimeng_target", false);
            GameEngine.PindianOutcome out = B2P07Support.safePindian(e, o, t, "b2p7_shuimeng_pindian");
            if (out == null || t == null) {
                return;
            }
            if (out.winnerSeatId() == o.getSeatId()) {
                e.drawCards(o, 2);
                B2P07Support.addMark(st, B2P07Support.key(379) + "win", 1);
            } else {
                if (!o.getHand().isEmpty()) {
                    B2P07Support.discard(e, o, o.getHand().get(0), "shuimeng7_dismantle");
                }
                B2P07Support.addMark(st, B2P07Support.key(379) + "lose", 1);
            }
        }
    }

    /** 790 谏征：他人使用杀指定目标时，若你在其攻击范围内且非目标，可将一张手牌置顶取消目标。 */
    public static final class JianZhengSkill extends BaseGeneralSkill {
        public JianZhengSkill() {
            super(790, "谏征", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player src = ctx.getActor();
            return B2P07Support.aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && src != null && src.getSeatId() != o.getSeatId()
                    && !o.getHand().isEmpty()
                    && DistanceRules.getDistance(ctx.getState(), src, o) <= src.getAttackRange()
                    && (ctx.getTarget() == null || ctx.getTarget().getSeatId() != o.getSeatId());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, ctx.getActor(), "b2p7_jianzheng", ctx.getCard())) {
                return;
            }
            Card c = o.getHand().get(0);
            B2P07Support.discard(e, o, c, "jianzheng7_put");
            st.getDrawPile().addTop(c);
            ctx.setFlag("cancelAllTargets", true);
            B2P07Support.addMark(st, B2P07Support.key(790) + "cancel", 1);
            if (ctx.getCard().getEffectiveSuit() != Suit.SPADE
                    && ctx.getCard().getEffectiveSuit() != Suit.CLUB) {
                ctx.getTargetSeatIds().clear();
                ctx.getTargetSeatIds().add(o.getSeatId());
                B2P07Support.addMark(st, B2P07Support.key(790) + "redirect", 1);
            }
        }
    }

    /** 791 专对：使用杀指定目标/成为杀目标后可拼点，赢则不被闪/杀对你无效。 */
    public static final class ZhuanDuiSkill extends BaseGeneralSkill {
        public ZhuanDuiSkill() {
            super(791, "专对", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ((ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getTarget() != null)
                    || (ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getActor() != null))
                    && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            boolean attacker = ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
            Player other = attacker ? ctx.getTarget() : ctx.getActor();
            if (other == null || other.isDead() || other.getHand().isEmpty()
                    || !B2P07Support.confirm(e, o, other, "b2p7_zhuandui", ctx.getCard())) {
                return;
            }
            GameEngine.PindianOutcome out = B2P07Support.safePindian(e, o, other, "b2p7_zhuandui_pindian");
            if (out != null && out.winnerSeatId() == o.getSeatId()) {
                if (attacker) {
                    ctx.setFlag("forbidShan", true);
                } else {
                    ctx.setFlag("prohibited", true);
                }
                B2P07Support.addMark(st, B2P07Support.key(791) + "win", 1);
            }
        }
    }

    /** 792 天辩：拼点时可用牌堆顶牌代替，红桃点数视为K。 */
    public static final class TianBianSkill extends BaseGeneralSkill {
        public TianBianSkill() {
            super(792, "天辩", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.B2_PINDIAN_REVEAL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            Card top = B2P07Support.peekTop(e, 1).isEmpty() ? null : B2P07Support.peekTop(e, 1).get(0);
            int point = ctx.getCard().getNumber();
            if (top != null) {
                point = top.getNumber();
                st.addGlobalMark(B2P07Support.key(792) + "top:" + o.getSeatId(), top.getUid());
                B2P07Support.addMark(st, B2P07Support.key(792) + "useTop", 1);
            }
            if (ctx.getCard().getEffectiveSuit() == Suit.HEART
                    || (top != null && top.getEffectiveSuit() == Suit.HEART)) {
                point = 13;
                B2P07Support.addMark(st, B2P07Support.key(792) + "heartK", 1);
            }
            ctx.setNumeric("initiatorPoint", point);
        }
    }

    /** 793 复难：其他角色使用或打出牌响应你使用的牌时，你获得其响应牌。 */
    public static final class FuNanSkill extends BaseGeneralSkill {
        public FuNanSkill() {
            super(793, "复难", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TARGET_RESPONSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() != o.getSeatId()
                    && ctx.getCard() != null && !ctx.getActor().getHand().isEmpty()
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(794) + "lose:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            Player responder = ctx.getActor();
            if (!B2P07Support.confirm(e, o, responder, "b2p7_funAn", ctx.getCard())) {
                return;
            }
            Card c = responder.getHand().get(0);
            if (B2P07Support.gainFrom(e, o, responder, c, "funan7_take")) {
                B2P07Support.addMark(st, B2P07Support.key(793) + "take", 1);
            }
        }
    }

    /** 794 诫训：结束阶段令一名角色摸场上方块数再弃X牌，若弃光则失去诫训并修改复难。 */
    public static final class JieXunSkill extends BaseGeneralSkill {
        public JieXunSkill() {
            super(794, "诫训", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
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
            List<Player> cands = B2P07Support.others(st, o, false);
            if (cands.isEmpty() || !B2P07Support.confirm(e, o, o, "b2p7_jiexun", B2P07Support.anchor(ctx, o))) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_jiexun_target", true);
            if (t == null) {
                return;
            }
            int diamonds = 0;
            for (Player p : B2P07Support.aliveAll(st)) {
                for (Card c : B2P07Support.handAndEquip(e, p)) {
                    if (c.getEffectiveSuit() == Suit.DIAMOND) {
                        diamonds++;
                    }
                }
            }
            e.drawCards(t, Math.min(5, diamonds));
            int times = B2P07Support.mark(st, B2P07Support.key(794) + "times:" + o.getSeatId());
            st.setGlobalMark(B2P07Support.key(794) + "times:" + o.getSeatId(), times + 1);
            for (int i = 0; i < times && !t.getHand().isEmpty(); i++) {
                B2P07Support.discard(e, t, t.getHand().get(0), "jiexun7_drop");
            }
            if (t.getHand().isEmpty()) {
                e.getSkillEngine().removeGeneralSkill(o.getSeatId(), 794);
                st.setGlobalMark(B2P07Support.key(794) + "lose:" + o.getSeatId(), 1);
                B2P07Support.addMark(st, B2P07Support.key(794) + "modified", 1);
            }
        }
    }

    /** 803 观微：每名角色回合限一次，出牌阶段结束时若其用至少两张同花色牌，可弃1令其摸2并获额外出牌阶段。 */
    public static final class GuanWeiSkill extends BaseGeneralSkill {
        public GuanWeiSkill() {
            super(803, "观微", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P07Support.aliveOwner(ctx) || ctx.getPhase() != Phase.PLAY) {
                return false;
            }
            Player cur = ctx.getActor();
            return cur != null && !cur.isDead() && cur.getTurnUsedCardCount() >= 2 && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getActor();
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            String k = B2P07Support.key(803) + "round:" + cur.getSeatId() + ":" + st.getRound();
            if (st.getGlobalMark(k) != 0 || !B2P07Support.confirm(e, o, cur, "b2p7_guanwei", ctx.getCard())) {
                return;
            }
            st.setGlobalMark(k, 1);
            B2P07Support.discard(e, o, o.getHand().get(0), "guanwei7_cost");
            e.drawCards(cur, 2);
            e.scheduleExtraTurn(cur.getSeatId(), st.getSeats().indexOf(cur));
            B2P07Support.addMark(st, B2P07Support.key(803) + "extra", 1);
        }
    }

    /** 804 公清：锁定技，受伤时来源攻击范围<3则只受1点，>3则此伤害+1。 */
    public static final class GongQingSkill extends BaseGeneralSkill {
        public GongQingSkill() {
            super(804, "公清", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P07Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId() && d.getSource() != null
                    && d.getSource().getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            DamageContext d = ctx.getDamage();
            int range = d.getSource().getAttackRange();
            if (range < 3 && d.getAmount() > 1) {
                d.setAmount(1);
                B2P07Support.addMark(ctx.getState(), B2P07Support.key(804) + "cap", 1);
            } else if (range > 3) {
                d.addAmount(1);
                B2P07Support.addMark(ctx.getState(), B2P07Support.key(804) + "plus", 1);
            }
        }
    }
}
