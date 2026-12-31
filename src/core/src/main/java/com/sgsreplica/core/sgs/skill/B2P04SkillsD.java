package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P04 技能组 D（cid 1412–1418）：强识/献图/功獒/举义/威重/称象/仁心/恢拓/明鉴/兴衰/活墨/佐定/峻刑/御策/守玺/惠民。 */
public final class B2P04SkillsD {
    private B2P04SkillsD() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    private static Player ownerOf(SkillContext ctx) {
        return ctx.getOwner();
    }

    private static boolean ownTurn(SkillContext ctx, Player o, Phase phase) {
        Player cur = ctx.getState().getCurrentPlayer();
        return cur != null && cur.getSeatId() == o.getSeatId() && B2P04Support.phaseOf(ctx) == phase;
    }

    /** 484 强识：出牌阶段开始展示他人1手牌，本阶段使用同类别牌时摸1。 */
    public static final class QiangZhiSkill extends BaseGeneralSkill {
        public QiangZhiSkill() {
            super(484, "强识", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.B2_CARD_USE_OR_PLAY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ownTurn(ctx, o, Phase.PLAY)
                        && ctx.getState().getGlobalMark("tm:b2Qz4Done:" + o.getSeatId()) == 0
                        && !B2P04Support.others(ctx.getState(), o, true).isEmpty();
            }
            Card c = ctx.getCard();
            int kind = ctx.getState().getGlobalMark("tm:b2Qz4Kind:" + o.getSeatId());
            return c != null && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && kind > 0 && kind == B2P04Support.cardTypeCode(c)
                    && ctx.getState().getGlobalMark("tm:b2Qz4Drawn:" + c.getUid()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                ctx.getState().setGlobalMark("tm:b2Qz4Done:" + o.getSeatId(), 1);
                List<Player> cands = B2P04Support.others(ctx.getState(), o, true);
                Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_qz_target", true);
                if (t == null) {
                    return;
                }
                Card shown = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_qz_show",
                        new ArrayList<>(t.getHand()), 1, 1).get(0);
                ctx.getState().setGlobalMark("tm:b2Qz4Kind:" + o.getSeatId(),
                        B2P04Support.cardTypeCode(shown));
                return;
            }
            ctx.getState().setGlobalMark("tm:b2Qz4Drawn:" + ctx.getCard().getUid(), 1);
            e.drawCards(o, 1);
        }
    }

    /** 2712 献图：其他角色出牌阶段开始摸2交其2牌，其阶段结束未造成伤害则你失1体力。 */
    public static final class XianTuSkill extends BaseGeneralSkill {
        public XianTuSkill() {
            super(2712, "献图", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P04Support.aliveOwner(ctx) || o == null || cur == null
                    || cur.getSeatId() == o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return B2P04Support.phaseOf(ctx) == Phase.PLAY
                        && ctx.getState().getGlobalMark("tm:b2Xt4Done:" + cur.getSeatId()) == 0;
            }
            return B2P04Support.phaseOf(ctx) == Phase.PLAY
                    && ctx.getState().getGlobalMark("tm:b2Xt4Giver:" + cur.getSeatId()) == o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2DmgThisTurn:" + cur.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                ctx.getState().removeGlobalMark("tm:b2Xt4Giver:" + cur.getSeatId());
                e.loseHp(o, 1, "xiantu4_cost");
                return;
            }
            if (!B2P02Support.confirm(e, o, cur, "b2p4_xiantu", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2Xt4Done:" + cur.getSeatId(), 1);
            e.drawCards(o, 2);
            List<Card> give = new ArrayList<>();
            for (Card c : o.getHand()) {
                give.add(c);
                if (give.size() == 2) {
                    break;
                }
            }
            if (e.giveCards(o, cur, give, "xiantu4_give") > 0) {
                ctx.getState().setGlobalMark("tm:b2Xt4Giver:" + cur.getSeatId(), o.getSeatId());
            }
        }
    }

    /** 2713 功獒：锁定技，每名其他角色首次濒死时你+1上限并回1。 */
    public static final class GongAoSkill extends BaseGeneralSkill {
        public GongAoSkill() {
            super(2713, "功獒", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            return B2P04Support.aliveOwner(ctx) && t != null && !t.isDead()
                    && t.getSeatId() != o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2Ga4First:" + t.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            ctx.getState().setGlobalMark("tm:b2Ga4First:" + ctx.getTarget().getSeatId(), 1);
            e.modifyMaxHp(o, 1, "gongao4_up");
            e.recoverHp(o, o, 1, "gongao4_heal");
        }
    }

    /** 2714 举义：觉醒技，准备阶段已受伤且上限>存活角色数，摸至上限获崩坏与威重。 */
    public static final class JuYiSkill extends BaseGeneralSkill {
        public JuYiSkill() {
            super(2714, "举义", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P04Support.aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId()
                    && ownTurn(ctx, o, Phase.PREPARE)
                    && !B2P04Support.awakened(ctx, 2714)
                    && o.getHp() < o.getMaxHp()
                    && o.getMaxHp() > B2P04Support.aliveAll(ctx.getState()).size();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int need = Math.max(0, Math.min(o.getMaxHp() - o.getHand().size(), 5));
            if (need > 0) {
                e.drawCards(o, need);
            }
            B2P04Support.markAwakened(ctx, 2714, 111, 2715);
        }
    }

    /** 2715 威重（举义派生）：锁定技，体力上限增减时摸2（阶段末检测差量）。 */
    public static final class WeiZhongSkill extends BaseGeneralSkill {
        public WeiZhongSkill() {
            super(2715, "威重", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx)
                    && ctx.getState().getGlobalMark("tm:b2Wz4LastMax:" + o.getSeatId()) != o.getMaxHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            ctx.getState().setGlobalMark("tm:b2Wz4LastMax:" + o.getSeatId(), o.getMaxHp());
            e(ctx).drawCards(o, 2);
        }
    }

    /** 2716 称象：受伤后亮4张，获任意张点数和<=13的牌；和为13则复原武将牌。 */
    public static final class ChengXiangSkill extends BaseGeneralSkill {
        public ChengXiangSkill() {
            super(2716, "称象", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P04Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId()
                    && ctx.getState().getDrawPile().size() >= 4;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p4_chengxiang", ctx.getDamage().getSourceCard())) {
                return;
            }
            List<Card> shown = e.revealFromDrawPile(4);
            int sum = 0;
            List<Card> take = new ArrayList<>();
            for (Card c : shown) {
                if (sum + c.getNumber() <= 13) {
                    sum += c.getNumber();
                    take.add(c);
                }
            }
            for (Card c : take) {
                o.getHand().add(c);
                e.getSkillEngine().notifyCardGained(o, List.of(c), "chengxiang4_gain");
            }
            if (sum == 13) {
                e.flipPlayer(o, "chengxiang4_restore");
            }
        }
    }

    /** 442 仁心：体力1的其他角色受伤时可翻面并弃1装备防止伤害。 */
    public static final class RenXinSkill extends BaseGeneralSkill {
        public RenXinSkill() {
            super(442, "仁心", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P04Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() != o.getSeatId()
                    && d.getVictim().getHp() <= 1 && o.getEquipmentCount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, ctx.getDamage().getVictim(), "b2p4_renxin", ctx.getCard())) {
                return;
            }
            List<Card> eqs = new ArrayList<>();
            for (var en : o.getEquipmentSlots().values()) {
                eqs.add(en.getCard());
            }
            List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_rx_drop", eqs, 1, 1);
            if (drop.isEmpty()) {
                return;
            }
            if (B2P02Support.discardFieldCard(e, o, drop.get(0), "renxin_cost")) {
                ctx.getDamage().prevent();
                e.flipPlayer(o, "renxin_flip");
            }
        }
    }

    /** 730 恢拓：受伤后令1角色判定，红回1，黑摸此次伤害数。 */
    public static final class HuiTuoSkill extends BaseGeneralSkill {
        public HuiTuoSkill() {
            super(730, "恢拓", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P04Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player t = B2P04Support.targetOrChoose(ctx, B2P04Support.aliveAll(ctx.getState()),
                    "b2p4_huituo_target", false);
            if (t == null) {
                return;
            }
            var res = e.runSkillJudge(t, ctx.getDamage().getSourceCard(), "huituo4",
                    (flip, p) -> flip.isRed());
            if (res != null && res.success()) {
                e.recoverHp(t, o, 1, "huituo4_heal");
            } else {
                e.drawCards(t, Math.max(1, ctx.getDamage().getAmount()));
            }
        }
    }

    /** 2720 明鉴：出牌阶段限1次交所有手牌给他人，其下回合手牌上限+1/多1杀，首次伤害后你判定恢拓。 */
    public static final class MingJianSkill extends BaseGeneralSkill {
        public MingJianSkill() {
            super(2720, "明鉴", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_mingjian".equals(ctx.getPurpose())
                    && B2P04Support.tryOncePerTurn(ctx.getState(), o, 2720)
                    && !o.getHand().isEmpty()
                    && !B2P04Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player t = B2P04Support.targetOrChoose(ctx, B2P04Support.others(ctx.getState(), o, false),
                    "b2p4_mj_target", false);
            if (t == null || e.giveCards(o, t, new ArrayList<>(o.getHand()), "mingjian4_give") <= 0) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2Mj4Next:" + t.getSeatId(), 1);
            ctx.getState().setGlobalMark("tm:b2Mj4Judge:" + o.getSeatId(), t.getSeatId());
        }
    }

    /** 732 兴衰：主公技限定，濒死时其他魏势力依次令你回1并各自受1伤害。 */
    public static final class XingShuaiSkill extends BaseGeneralSkill {
        public XingShuaiSkill() {
            super(732, "兴衰", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.LIMITED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o.getIdentity() != com.sgsreplica.core.sgs.model.Identity.LORD
                    || ctx.getTarget() == null || ctx.getTarget().getSeatId() != o.getSeatId()
                    || B2P04Support.limitedUsed(ctx.getState(), o.getSeatId(), 732)) {
                return false;
            }
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (p.getCountry() == 1 && p.getSeatId() != o.getSeatId()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p4_xingshuai", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            B2P04Support.markLimitedUsed(ctx, o, 732);
            List<Player> wei = new ArrayList<>();
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (p.getCountry() == 1 && p.getSeatId() != o.getSeatId()) {
                    wei.add(p);
                }
            }
            for (Player p : wei) {
                if (!o.isDead()) {
                    e.recoverHp(o, p, 1, "xingshuai4_heal");
                }
            }
            for (Player p : wei) {
                if (!p.isDead()) {
                    e.loseHp(p, 1, "xingshuai4_cost");
                }
            }
        }
    }

    /** 2718 活墨：需用基本牌时（每种牌名每回合限1次）置黑非基本牌于牌堆顶视为使用。 */
    public static final class HuoMoSkill extends BaseGeneralSkill {
        public HuoMoSkill() {
            super(2718, "活墨", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || !ownTurn(ctx, o, Phase.PLAY)
                    || !"sn_b2p2_huomo".equals(ctx.getPurpose())) {
                return false;
            }
            for (Card c : e(ctx).cardsInHandAndEquip(o)) {
                if (c.isRed()) {
                    continue;
                }
                if (ctx.getState().getGlobalMark("tm:b2Hm4Used:" + o.getSeatId() + ":sha") == 0) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int seat = o.getSeatId();
            List<Card> black = new ArrayList<>();
            for (Card c : e.cardsInHandAndEquip(o)) {
                if (c.isBlack()) {
                    black.add(c);
                }
            }
            List<Card> mats = B2P04Support.activeMaterials(ctx, black, 1, 1, "b2p4_hm_mat");
            if (mats.isEmpty()) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2Hm4Used:" + seat + ":sha", 1);
            B2P02Support.discardFieldCard(e, o, mats.get(0), "huomo4_top");
            List<Player> cands = B2P04Support.others(ctx.getState(), o, false);
            Player t = cands.isEmpty() ? null : B2P04Support.targetOrChoose(ctx, cands, "b2p4_hm_target", true);
            if (t != null) {
                e.playSkillVirtualSha(o, t, "normal", "huomo4");
            }
        }
    }

    /** 735 佐定：其他角色出牌阶段用黑桃牌指定目标后若均受伤，可令其中1目标摸1。 */
    public static final class ZuoDingSkill extends BaseGeneralSkill {
        public ZuoDingSkill() {
            super(735, "佐定", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            Card c = ctx.getCard();
            return B2P04Support.aliveOwner(ctx) && cur != null && cur.getSeatId() != o.getSeatId()
                    && B2P04Support.phaseOf(ctx) == Phase.PLAY && c != null
                    && c.getEffectiveSuit() == Suit.SPADE
                    && !ctx.getTargetSeatIds().isEmpty()
                    && ctx.getState().getGlobalMark("tm:b2DmgThisTurn:" + cur.getSeatId()) == 0
                    && ctx.getState().getGlobalMark("tm:b2Zd4Done:" + o.getSeatId() + ":" + c.getUid()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p4_zuoding", ctx.getCard())) {
                return;
            }
            List<Player> cands = new ArrayList<>();
            for (Integer sid : ctx.getTargetSeatIds()) {
                Player p = ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead()) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2Zd4Done:" + o.getSeatId() + ":" + ctx.getCard().getUid(), 1);
            Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_zd_target", false);
            if (t != null) {
                e.drawCards(t, 1);
            }
        }
    }

    /** 2719 峻刑：出牌阶段限1次弃任意张手牌令他人选弃等量并失去1体力或翻面摸等量。 */
    public static final class JunXingSkill extends BaseGeneralSkill {
        public JunXingSkill() {
            super(2719, "峻刑", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_junxing".equals(ctx.getPurpose())
                    && B2P04Support.tryOncePerTurn(ctx.getState(), o, 2719)
                    && !o.getHand().isEmpty()
                    && !B2P04Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Card> mats = B2P04Support.activeMaterials(ctx, new ArrayList<>(o.getHand()), 1,
                    o.getHand().size(), "b2p4_jx_cost");
            if (mats.isEmpty()) {
                return;
            }
            int n = mats.size();
            for (Card c : mats) {
                B2P02Support.discardFieldCard(e, o, c, "junxing4_cost");
            }
            Player t = B2P04Support.targetOrChoose(ctx, B2P04Support.others(ctx.getState(), o, false),
                    "b2p4_jx_target", true);
            if (t == null) {
                return;
            }
            String pick = B2P04Support.opt(e, t.getSeatId(), "b2p4_jx_opt", List.of("drop", "flip"),
                    B2P04Support.anchorCard(ctx, t));
            if ("flip".equals(pick)) {
                e.flipPlayer(t, "junxing4_flip");
                e.drawCards(t, n);
            } else {
                List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_jx_drop",
                        e.cardsInHandAndEquip(t), Math.min(n, e.cardsInHandAndEquip(t).size()),
                        Math.min(n, e.cardsInHandAndEquip(t).size()));
                for (Card c : drop) {
                    B2P02Support.discardFieldCard(e, t, c, "junxing4_drop");
                }
                e.loseHp(t, 1, "junxing4_losehp");
            }
        }
    }

    /** 445 御策：受伤后展示1手牌令来源选弃不同类别手牌或你回1。 */
    public static final class YuCeSkill extends BaseGeneralSkill {
        public YuCeSkill() {
            super(445, "御策", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P04Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId()
                    && d.getSource() != null && d.getSource().getSeatId() != o.getSeatId()
                    && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player src = ctx.getDamage().getSource();
            if (!B2P02Support.confirm(e, o, src, "b2p4_yuce", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            Card shown = o.getHand().get(0);
            String type = B2P04Support.cardType(shown);
            String pick = B2P04Support.opt(e, src.getSeatId(), "b2p4_yc_opt", List.of("drop", "heal"), shown);
            if ("drop".equals(pick)) {
                List<Card> diff = new ArrayList<>();
                for (Card c : src.getHand()) {
                    if (!B2P04Support.cardType(c).equals(type)) {
                        diff.add(c);
                    }
                }
                if (!diff.isEmpty()) {
                    B2P02Support.discardFieldCard(e, src, diff.get(0), "yuce4_drop");
                    return;
                }
            }
            e.recoverHp(o, o, 1, "yuce4_heal");
        }
    }

    /** 1492 守玺：成为杀目标后声明牌名（每种限1次），除非使用者弃1张声明牌否则杀无效。 */
    public static final class ShouXiSkill extends BaseGeneralSkill {
        public ShouXiSkill() {
            super(1492, "守玺", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGETING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getState().getGlobalMark("tm:b2Sx4Done:" + ctx.getCard().getUid()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            ctx.getState().setGlobalMark("tm:b2Sx4Done:" + ctx.getCard().getUid(), 1);
            if (!B2P02Support.confirm(e, o, o, "b2p4_shouxi", ctx.getCard())) {
                return;
            }
            String chosen = B2P04Support.declaredCardName(ctx, e, o.getSeatId(), "b2p4_sx_name");
            ctx.getState().addGlobalMark("tm:b2Sx4Name:" + o.getSeatId() + ":" + chosen, 1);
            Player src = ctx.getActor();
            if (src != null && !src.getHand().isEmpty()) {
                for (Card c : src.getHand()) {
                    if (chosen.equals(c.getName())) {
                        B2P02Support.discardFieldCard(e, src, c, "shouxi4_discard");
                        return;
                    }
                }
            }
            ctx.setFlag("targetIneffective", true);
        }
    }

    /** 1493 惠民：结束阶段摸3并展示X张手牌（X=手牌<体力的角色数），从指定角色开始依次取1。 */
    public static final class HuiMinSkill extends BaseGeneralSkill {
        public HuiMinSkill() {
            super(1493, "惠民", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ownTurn(ctx, o, Phase.END);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p4_huimin", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            e.drawCards(o, 3);
            int x = 0;
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (p.getHand().size() < p.getHp()) {
                    x++;
                }
            }
            int shown = Math.min(x, o.getHand().size());
            List<Card> pool = new ArrayList<>(o.getHand().subList(0, shown));
            ctx.getState().setGlobalMark("tm:b2Hm4Shown:" + o.getSeatId(), shown);
            List<Player> takers = new ArrayList<>();
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (p.getHand().size() < p.getHp()) {
                    takers.add(p);
                }
            }
            List<Player> firstCands = takers.isEmpty() ? B2P04Support.aliveAll(ctx.getState()) : takers;
            Player first = B2P04Support.targetOrChoose(ctx, firstCands, "b2p4_hm_first", false);
            if (first == null) {
                return;
            }
            int start = takers.indexOf(first);
            if (start < 0) {
                start = 0;
            }
            for (int i = 0; i < shown; i++) {
                int idx = (start + i) % takers.size();
                Player t = takers.get(idx);
                Card c = pool.get(i);
                if (t.getSeatId() != o.getSeatId() && o.getHand().remove(c)) {
                    t.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(t, List.of(c), "huimin4_give", o);
                }
            }
        }
    }
}
