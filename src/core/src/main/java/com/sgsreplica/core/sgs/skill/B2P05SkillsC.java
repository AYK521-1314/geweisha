package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P05 后段（cid 331–342）技能实现。 */
public final class B2P05SkillsC {
    private B2P05SkillsC() {
    }

    /** 493 窃听：他人回合结束若其未用牌指定其他角色，移其1装备至自己或摸1。 */
    public static final class QieTingSkill extends BaseGeneralSkill {
        public QieTingSkill() {
            super(493, "窃听", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P05Support.aliveOwner(ctx) || cur == null || cur.getSeatId() == o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == cur.getSeatId()
                        && ctx.getTargetSeatIds().stream().anyMatch(sid -> sid != cur.getSeatId());
            }
            return B2P05Support.phaseOf(ctx) == Phase.END;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                ctx.getState().setGlobalMark(B2P05Support.key(493) + "used:" + ctx.getState().getRound(), 1);
                return;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            String k = B2P05Support.key(493) + "used:" + ctx.getState().getRound();
            if (ctx.getState().getGlobalMark(k) > 0) {
                return;
            }
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, cur, "b2p5_qieting", B2P05Support.anchor(ctx, o))) {
                return;
            }
            String pick = B2P05Support.opt(e, o.getSeatId(), "b2p5_qt_opt",
                    List.of("equip", "draw"), B2P05Support.anchor(ctx, o));
            if ("equip".equals(pick)) {
                for (EquipSlot slot : EquipSlot.values()) {
                    var eq = cur.getEquipment(slot);
                    if (eq.isPresent() && !o.isEquipSlotAbolished(slot) && o.getEquipment(slot).isEmpty()) {
                        B2P02Support.transferOwnEquipTo(e, cur, o, eq.get().getCard(), "qieting5_move");
                        return;
                    }
                }
            }
            e.drawCards(o, 1);
        }
    }

    /** 494 献州：限定技，出牌阶段将全部装备交给他人，其选回你X血或对X人各伤1。 */
    public static final class XianZhouSkill extends BaseGeneralSkill {
        public XianZhouSkill() {
            super(494, "献州", EnumSet.of(SkillTag.LIMITED), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_xianzhou5".equals(ctx.getPurpose())
                    && !B2P05Support.limitedUsed(ctx.getState(), o.getSeatId(), 494)
                    && o.getEquipmentCount() > 0
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            B2P05Support.markLimitedUsed(ctx, o, 494);
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, false),
                    "b2p5_xz_target", false);
            if (t == null) {
                return;
            }
            List<Card> eqs = new ArrayList<>();
            for (var en : o.getEquipmentSlots().values()) {
                eqs.add(en.getCard());
            }
            int x = 0;
            for (Card c : eqs) {
                EquipSlot slot = c.equipSlotOrNull();
                if (slot != null && !t.isEquipSlotAbolished(slot) && t.getEquipment(slot).isEmpty()) {
                    if (B2P02Support.transferOwnEquipTo(e, o, t, c, "xianzhou5_give")) {
                        x++;
                    }
                } else if (B2P03Support.giveFieldCard(e, o, t, c, "xianzhou5_give")) {
                    x++;
                }
            }
            if (x == 0) {
                return;
            }
            String pick = B2P05Support.opt(e, t.getSeatId(), "b2p5_xz_opt",
                    List.of("heal", "damage"), B2P05Support.anchor(ctx, t));
            if ("heal".equals(pick)) {
                e.recoverHp(o, t, x, "xianzhou5_heal");
                return;
            }
            List<Player> victims = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != t.getSeatId() && B2P03Support.inAttackRangeOf(ctx.getState(), t, p)) {
                    victims.add(p);
                }
            }
            int n = Math.min(x, victims.size());
            for (int i = 0; i < n; i++) {
                e.dealDamage(victims.get(i), t, 1, "normal", null);
            }
        }
    }

    /** 731 明鉴：出牌阶段限1次将所有手牌交他人，其下回合手牌上限+1且杀次数上限+1。 */
    public static final class MingJianSkill extends BaseGeneralSkill {
        public MingJianSkill() {
            super(731, "明鉴", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return true;
            }
            return B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_mingjian5".equals(ctx.getPurpose())
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 731)
                    && !o.getHand().isEmpty()
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                Player cur = ctx.getState().getCurrentPlayer();
                if (cur != null) {
                    String k = B2P05Support.key(731) + "next:" + cur.getSeatId();
                    if (ctx.getState().getGlobalMark(k) > 0) {
                        ctx.getState().removeGlobalMark(k);
                        YinLeiSupport.addExtraHandLimit(ctx.getState(), cur.getSeatId(), 1);
                        YinLeiSupport.addExtraShaLimit(ctx.getState(), cur.getSeatId(), 1);
                    }
                }
                return;
            }
            ctx.setFlag("handled", true);
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, false),
                    "b2p5_mj_target", false);
            if (t != null && e.giveCards(o, t, new ArrayList<>(o.getHand()), "mingjian5_give") > 0) {
                ctx.getState().setGlobalMark(B2P05Support.key(731) + "next:" + t.getSeatId(), 1);
            }
        }
    }

    /** 734 活墨：需用与当前回合已用牌名不同的基本牌时，置黑非基本牌于牌堆顶视为使用。 */
    public static final class HuoMoSkill extends BaseGeneralSkill {
        public HuoMoSkill() {
            super(734, "活墨", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_USE_DECLARED, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null && B2P04Support.isBasic(ctx.getCard());
            }
            return B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_huomo5".equals(ctx.getPurpose())
                    && hasBlackNonBasic(o)
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        private boolean hasBlackNonBasic(Player o) {
            for (Card c : o.getHand()) {
                if (c.isBlack() && !B2P04Support.isBasic(c)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            String k = B2P05Support.key(734) + "name:" + o.getSeatId() + ":";
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                for (String nm : List.of("杀", "桃", "酒", "闪")) {
                    ctx.getState().removeGlobalMark(k + nm.hashCode());
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                ctx.getState().setGlobalMark(k + ctx.getCard().getName().hashCode(), 1);
                return;
            }
            ctx.setFlag("handled", true);
            List<Card> cands = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (c.isBlack() && !B2P04Support.isBasic(c)) {
                    cands.add(c);
                }
            }
            String basic = B2P05Support.opt(e, o.getSeatId(), "b2p5_hm_basic",
                    List.of("杀", "桃", "酒"), B2P05Support.anchor(ctx, o));
            if (ctx.getState().getGlobalMark(k + basic.hashCode()) > 0) {
                return;
            }
            List<Card> mats = B2P05Support.activeMaterials(ctx, cands, 1, 1, "b2p5_hm_mat");
            if (mats.isEmpty()) {
                return;
            }
            Card mat = mats.get(0);
            B2P05Support.discard(e, o, mat, "huomo5_top");
            ctx.getState().getDrawPile().addTop(mat);
            ctx.getState().setGlobalMark(k + basic.hashCode(), 1);
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, false),
                    "b2p5_hm_target", true);
            if ("杀".equals(basic) && t != null) {
                e.playSkillVirtualSha(o, t, "normal", "huomo5");
            } else if ("桃".equals(basic)) {
                e.recoverHp(o, o, 1, "huomo5_tao");
            } else if ("酒".equals(basic)) {
                ctx.getState().setGlobalMark("tm:b2P5:734:jiu:" + o.getSeatId(), 1);
            }
        }
    }

    /** 736 战绝：所有手牌当决斗使用并摸1，受伤者各摸1；同阶段以此摸>=2张则失效至回合结束。 */
    public static final class ZhanJueSkill extends BaseGeneralSkill {
        public ZhanJueSkill() {
            super(736, "战绝", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return true;
            }
            return B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_zhanjue5".equals(ctx.getPurpose())
                    && !o.getHand().isEmpty()
                    && ctx.getState().getGlobalMark(B2P05Support.key(736) + "off:" + o.getSeatId()) == 0
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                ctx.getState().removeGlobalMark(B2P05Support.key(736) + "off:" + o.getSeatId());
                ctx.getState().removeGlobalMark(B2P05Support.key(736) + "drawn:" + o.getSeatId());
                return;
            }
            ctx.setFlag("handled", true);
            GameEngine e = B2P05Support.e(ctx);
            List<Integer> hpBefore = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                hpBefore.add(p.getHp());
            }
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, false),
                    "b2p5_zj_target", true);
            if (t == null || !e.playSkillMaterialsCard(o, new ArrayList<>(o.getHand()),
                    Card.SPELL_JUEDOU, "决斗", "normal", List.of(t.getSeatId()), "zhanjue5")) {
                return;
            }
            int drawn = 1;
            List<Player> alive = B2P05Support.aliveAll(ctx.getState());
            for (int i = 0; i < alive.size() && i < hpBefore.size(); i++) {
                if (alive.get(i).getHp() < hpBefore.get(i)) {
                    drawn++;
                }
            }
            e.drawCards(o, 1);
            for (int i = 0; i < alive.size() && i < hpBefore.size(); i++) {
                if (alive.get(i).getHp() < hpBefore.get(i)) {
                    e.drawCards(alive.get(i), 1);
                }
            }
            int total = ctx.getState().getGlobalMark(B2P05Support.key(736) + "drawn:" + o.getSeatId()) + drawn;
            ctx.getState().setGlobalMark(B2P05Support.key(736) + "drawn:" + o.getSeatId(), total);
            if (total >= 2) {
                ctx.getState().setGlobalMark(B2P05Support.key(736) + "off:" + o.getSeatId(), 1);
            }
        }
    }

    /** 737 勤王：主公技，弃1牌令其他蜀势力角色代为出杀（视为你使用）且其摸1。 */
    public static final class QinWangSkill extends BaseGeneralSkill {
        public QinWangSkill() {
            super(737, "勤王", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && o.getIdentity() == Identity.LORD
                    && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_qinwang5".equals(ctx.getPurpose())
                    && B2P05Support.haveAnyCard(o)
                    && !shuAllies(ctx, o).isEmpty()
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        private List<Player> shuAllies(SkillContext ctx, Player o) {
            List<Player> out = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != o.getSeatId() && p.getCountry() == 2) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            List<Card> cost = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_qw_cost",
                    e.cardsInHandAndEquip(o), 1, 1);
            if (cost.isEmpty()) {
                return;
            }
            B2P05Support.discard(e, o, cost.get(0), "qinwang5_cost");
            Player ally = B2P05Support.targetOrChoose(ctx, shuAllies(ctx, o), "b2p5_qw_ally", false);
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, false),
                    "b2p5_qw_target", true);
            if (ally != null) {
                e.drawCards(ally, 1);
            }
            if (t != null) {
                e.playSkillVirtualSha(o, t, "normal", "qinwang5");
            }
        }
    }

    /** 738 樵拾：其他角色结束阶段若你与其手牌数相等，各摸1张牌。 */
    public static final class QiaoShiSkill extends BaseGeneralSkill {
        public QiaoShiSkill() {
            super(738, "樵拾", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P05Support.aliveOwner(ctx) && B2P05Support.phaseOf(ctx) == Phase.END
                    && cur != null && cur.getSeatId() != o.getSeatId()
                    && o.getHand().size() == cur.getHand().size();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            GameEngine e = B2P05Support.e(ctx);
            if (B2P05Support.confirm(e, o, cur, "b2p5_qiaoshi", B2P05Support.anchor(ctx, o))) {
                e.drawCards(o, 1);
                e.drawCards(cur, 1);
            }
        }
    }

    /** 739 燕语：出牌阶段可重铸杀；结束阶段若本阶段重铸>=2杀，可令1男性摸2。 */
    public static final class YanYuSkill extends BaseGeneralSkill {
        public YanYuSkill() {
            super(739, "燕语", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_END, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return B2P05Support.ownTurn(ctx, o, Phase.END)
                        && ctx.getState().getGlobalMark(B2P05Support.key(739) + "recast:" + o.getSeatId()) >= 2;
            }
            return B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_yanyu5".equals(ctx.getPurpose())
                    && hasSha(o);
        }

        private boolean hasSha(Player o) {
            for (Card c : o.getHand()) {
                if (c.isSha()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            String k = B2P05Support.key(739) + "recast:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                ctx.getState().removeGlobalMark(k);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                if (B2P05Support.confirm(e, o, o, "b2p5_yanyu_draw", B2P05Support.anchor(ctx, o))) {
                    List<Player> males = new ArrayList<>();
                    for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                        if (p.getGender() == 1) {
                            males.add(p);
                        }
                    }
                    Player t = B2P05Support.targetOrChoose(ctx,
                            males.isEmpty() ? B2P05Support.aliveAll(ctx.getState()) : males,
                            "b2p5_yy_target", false);
                    if (t != null) {
                        e.drawCards(t, 2);
                    }
                }
                return;
            }
            ctx.setFlag("handled", true);
            List<Card> shas = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (c.isSha()) {
                    shas.add(c);
                }
            }
            List<Card> pick = B2P05Support.activeMaterials(ctx, shas, 1, 1, "b2p5_yy_mat");
            if (!pick.isEmpty() && B2P03Support.recastAnyHandCard(e, o, pick.get(0), "yanyu5_recast")) {
                ctx.getState().addGlobalMark(k, 1);
            }
        }
    }

    /** 740 怃戎：出牌阶段限1次同时展示1手牌，杀克非闪/非杀克闪触发不同收益。 */
    public static final class WuRongSkill extends BaseGeneralSkill {
        public WuRongSkill() {
            super(740, "怃戎", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_wurong5".equals(ctx.getPurpose())
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 740)
                    && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, true),
                    "b2p5_wr_target", true);
            if (t == null) {
                return;
            }
            List<Card> mine = B2P05Support.activeMaterials(ctx, new ArrayList<>(o.getHand()), 1, 1,
                    "b2p5_wr_mine");
            List<Card> theirs = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_wr_theirs",
                    new ArrayList<>(t.getHand()), 1, 1);
            if (mine.isEmpty() || theirs.isEmpty()) {
                return;
            }
            Card a = mine.get(0), b = theirs.get(0);
            if (a.isSha() && !b.isShan()) {
                B2P05Support.discard(e, o, a, "wurong5_drop");
                e.dealDamage(t, o, 1, "normal", a);
            } else if (!a.isSha() && b.isShan()) {
                B2P05Support.discard(e, o, a, "wurong5_drop");
                B2P02Support.gainCardFrom(e, o, t, t.getHand().isEmpty() ? b : t.getHand().get(0),
                        "wurong5_take");
            }
        }
    }

    /** 741 矢志：锁定技，体力值为1时你的【闪】视为【杀】。 */
    public static final class ShiZhiSkill extends BaseGeneralSkill {
        public ShiZhiSkill() {
            super(741, "矢志", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && o.getHp() == 1
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getNumeric("convertSpellId", -1) == Card.SPELL_SHA;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(741, "b2p5_shizhi5", ctx.getOwnerSeatId(),
                    Card.SPELL_SHA, "杀", "normal", false, null, "shan", 1));
        }
    }

    /** 742 宴诛：出牌阶段限1次，令他人选交全部装备且你永久失去【宴诛】，或弃1牌。 */
    public static final class YanZhuSkill extends BaseGeneralSkill {
        public YanZhuSkill() {
            super(742, "宴诛", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_yanzhu5".equals(ctx.getPurpose())
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, false),
                    "b2p5_yz_target", true);
            if (t == null) {
                return;
            }
            String pick = B2P05Support.opt(e, t.getSeatId(), "b2p5_yz_opt",
                    List.of("equip", "drop"), B2P05Support.anchor(ctx, t));
            if ("equip".equals(pick)) {
                List<Card> eqs = new ArrayList<>();
                for (var en : t.getEquipmentSlots().values()) {
                    eqs.add(en.getCard());
                }
                for (Card c : eqs) {
                    if (o.getEquipment(c.equipSlotOrNull()).isEmpty()) {
                        B2P02Support.transferOwnEquipTo(e, t, o, c, "yanzhu5_take");
                    } else {
                        B2P02Support.gainCardFrom(e, o, t, c, "yanzhu5_take");
                    }
                }
                e.getSkillEngine().removeGeneralSkill(o.getSeatId(), 742);
                e.getSkillEngine().syncSkillTagsToTrace();
            } else {
                List<Card> field = e.cardsInHandAndEquip(t);
                List<Card> drop = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_yz_drop",
                        field, Math.min(1, field.size()), Math.min(1, field.size()));
                if (!drop.isEmpty()) {
                    B2P05Support.discard(e, t, drop.get(0), "yanzhu5_drop");
                }
            }
        }
    }

    /** 743 兴学：结束阶段令至多X名角色各摸1并置1牌于牌堆顶（失宴诛后X=体力上限）。 */
    public static final class XingXueSkill extends BaseGeneralSkill {
        public XingXueSkill() {
            super(743, "兴学", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.END);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, o, "b2p5_xingxue", B2P05Support.anchor(ctx, o))) {
                return;
            }
            int x = o.getActiveGeneralSkillIds().contains(742) ? o.getHp() : o.getMaxHp();
            List<Integer> seats = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                seats.add(p.getSeatId());
            }
            List<Integer> chosen = B2P05Support.chooseSeats(e, o.getSeatId(), "b2p5_xx_target",
                    seats, 1, Math.max(1, Math.min(x, seats.size())));
            for (Integer sid : chosen) {
                Player p = ctx.getState().getSeatById(sid);
                if (p == null || p.isDead()) {
                    continue;
                }
                e.drawCards(p, 1);
                if (!p.getHand().isEmpty()) {
                    Card top = p.getHand().get(0);
                    B2P05Support.discard(e, p, top, "xingxue5_top");
                    ctx.getState().getDrawPile().addTop(top);
                }
            }
        }
    }

    /** 745 安国：出牌阶段限1次，按手牌/体力/装备全场最少分支执行，未执行分支转给自己。 */
    public static final class AnGuoSkill extends BaseGeneralSkill {
        public AnGuoSkill() {
            super(745, "安国", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_anguo5".equals(ctx.getPurpose())
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 745)
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P05Support.e(ctx);
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(st, o, false),
                    "b2p5_ag_target", false);
            if (t == null) {
                return;
            }
            int minHand = B2P04Support.minHandCount(st, o);
            int minHp = B2P04Support.minHp(st);
            int minEq = B2P05Support.minEquip(st);
            boolean h = t.getHand().size() == minHand;
            boolean hp = t.getHp() == minHp;
            boolean eq = t.getEquipmentCount() == minEq;
            if (h) {
                e.drawCards(t, 1);
            }
            if (hp && t.getHp() < t.getMaxHp()) {
                e.recoverHp(t, o, 1, "anguo5_heal");
            }
            if (eq) {
                B2P04Support.equipRandomFromDeck(e, t, "anguo5_equip");
            }
            if (!h && o.getHand().size() == minHand) {
                e.drawCards(o, 1);
            }
            if (!hp && o.getHp() == minHp && o.getHp() < o.getMaxHp()) {
                e.recoverHp(o, o, 1, "anguo5_self_heal");
            }
            if (!eq && o.getEquipmentCount() == minEq) {
                B2P04Support.equipRandomFromDeck(e, o, "anguo5_self_equip");
            }
        }
    }

    /** 747 怀异：出牌阶段限1次弃同色全部手牌，获至多X名他人各1牌；获>=2则失1体力。 */
    public static final class HuaiYiSkill extends BaseGeneralSkill {
        public HuaiYiSkill() {
            super(747, "怀异", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_huaiyi5".equals(ctx.getPurpose())
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 747)
                    && hasTwoColors(o.getHand())
                    && !B2P05Support.others(ctx.getState(), o, true).isEmpty();
        }

        private boolean hasTwoColors(List<Card> hand) {
            boolean red = false, black = false;
            for (Card c : hand) {
                if (c.isRed()) {
                    red = true;
                }
                if (c.isBlack()) {
                    black = true;
                }
            }
            return red && black;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            String color = B2P05Support.opt(e, o.getSeatId(), "b2p5_hy_color",
                    List.of("red", "black"), B2P05Support.anchor(ctx, o));
            List<Card> drop = new ArrayList<>();
            for (Card c : o.getHand()) {
                if ("red".equals(color) ? c.isRed() : c.isBlack()) {
                    drop.add(c);
                }
            }
            if (drop.isEmpty()) {
                return;
            }
            for (Card c : drop) {
                B2P05Support.discard(e, o, c, "huaiyi5_drop");
            }
            int x = drop.size();
            List<Player> targets = B2P05Support.targetsOrChoose(ctx,
                    B2P05Support.others(ctx.getState(), o, true), 1,
                    Math.min(x, B2P05Support.others(ctx.getState(), o, true).size()),
                    "b2p5_hy_target", true);
            int got = 0;
            for (Player t : targets) {
                if (!t.getHand().isEmpty()
                        && B2P02Support.gainCardFrom(e, o, t, t.getHand().get(0), "huaiyi5_take")) {
                    got++;
                }
            }
            if (got >= 2) {
                e.loseHp(o, 1, "huaiyi5_cost");
            }
        }
    }

    /** 748 急攻：出牌阶段开始时摸2，本回合手牌上限为本阶段造成伤害点数X。 */
    public static final class JiGongSkill extends BaseGeneralSkill {
        public JiGongSkill() {
            super(748, "急攻", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DAMAGE_AFTER,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P05Support.aliveOwner(ctx) || cur == null || cur.getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose());
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                        && B2P05Support.phaseOf(ctx) == Phase.PLAY;
            }
            return B2P05Support.phaseOf(ctx) == Phase.PLAY;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            String k = B2P05Support.key(748) + "dmg:" + o.getSeatId();
            String armed = B2P05Support.key(748) + "armed:" + o.getSeatId();
            switch (ctx.getTiming()) {
                case PHASE_START -> {
                    if (B2P05Support.confirm(e, o, o, "b2p5_jigong", B2P05Support.anchor(ctx, o))) {
                        e.drawCards(o, 2);
                        ctx.getState().setGlobalMark(armed, 1);
                    }
                }
                case DAMAGE_AFTER ->
                        ctx.getState().addGlobalMark(k, Math.max(1, ctx.getDamage().getAmount()));
                case CARD_LIMIT -> {
                    if (ctx.getState().getGlobalMark(armed) > 0) {
                        ctx.setNumeric("handLimit", ctx.getState().getGlobalMark(k));
                    }
                }
                case TURN_END -> {
                    ctx.getState().removeGlobalMark(armed);
                    ctx.getState().removeGlobalMark(k);
                }
                default -> {
                }
            }
        }
    }

    /** 759 邀名：每回合限一次，造成或受到伤害后弃手牌更多者1牌或令手牌更少者摸1。 */
    public static final class YaoMingSkill extends BaseGeneralSkill {
        public YaoMingSkill() {
            super(759, "邀名", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P05Support.aliveOwner(ctx) && d != null
                    && ((d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId())
                        || (d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()))
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 759);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, o, "b2p5_yaoming", ctx.getDamage().getSourceCard())) {
                return;
            }
            String pick = B2P05Support.opt(e, o.getSeatId(), "b2p5_ym_opt",
                    List.of("drop", "draw"), B2P05Support.anchor(ctx, o));
            if ("drop".equals(pick)) {
                for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                    if (p.getSeatId() != o.getSeatId() && p.getHand().size() > o.getHand().size()
                            && !p.getHand().isEmpty()) {
                        List<Card> drop = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_ym_drop",
                                new ArrayList<>(p.getHand()), 1, 1);
                        if (!drop.isEmpty()) {
                            B2P05Support.discard(e, p, drop.get(0), "yaoming5_drop");
                        }
                        return;
                    }
                }
            } else {
                for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                    if (p.getSeatId() != o.getSeatId() && p.getHand().size() < o.getHand().size()) {
                        e.drawCards(p, 1);
                        return;
                    }
                }
            }
        }
    }

    /** 761 倾袭：杀造成伤害且有武器时，目标弃武器范围张手牌并弃武器，或令伤害+1。 */
    public static final class QingXiSkill extends BaseGeneralSkill {
        public QingXiSkill() {
            super(761, "倾袭", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P05Support.aliveOwner(ctx) && d != null && d.getSource() != null
                    && d.getSource().getSeatId() == o.getSeatId()
                    && d.getVictim() != null && d.getSourceCard() != null && d.getSourceCard().isSha()
                    && o.getEquipment(EquipSlot.WEAPON).isPresent();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            GameEngine e = B2P05Support.e(ctx);
            var weapon = o.getEquipment(EquipSlot.WEAPON);
            if (weapon.isEmpty()) {
                return;
            }
            int range = Math.max(1, weapon.get().getAttackRange());
            String pick = B2P05Support.opt(e, d.getVictim().getSeatId(), "b2p5_qx_opt",
                    List.of("drop", "damage"), B2P05Support.anchor(ctx, d.getVictim()));
            if ("drop".equals(pick) && d.getVictim().getHand().size() >= range) {
                int n = Math.min(range, d.getVictim().getHand().size());
                List<Card> drop = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_qx_drop",
                        new ArrayList<>(d.getVictim().getHand()), n, n);
                for (Card c : drop) {
                    B2P05Support.discard(e, d.getVictim(), c, "qingxi5_drop");
                }
                B2P05Support.discard(e, o, weapon.get().getCard(), "qingxi5_weapon");
            } else {
                d.addAmount(1);
            }
        }
    }
}
