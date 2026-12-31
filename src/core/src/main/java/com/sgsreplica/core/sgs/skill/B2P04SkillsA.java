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
import java.util.List;
import java.util.Map;

/** B2-P04 技能组 A（cid 288–298）：恩怨/眩惑/散谣/制蛮/诛害/潜心/甘露/补益/旋风/破军/落英/酒诗/绝情/镇军/明策/陷阵/禁酒。 */
public final class B2P04SkillsA {
    private B2P04SkillsA() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    private static Player ownerOf(SkillContext ctx) {
        return ctx.getOwner();
    }

    private static boolean isOwnPhase(SkillContext ctx, Player o, Phase phase) {
        Player cur = ctx.getState().getCurrentPlayer();
        return cur != null && cur.getSeatId() == o.getSeatId() && B2P04Support.phaseOf(ctx) == phase;
    }

    /** 460 恩怨：获他人>=2牌令其摸1；受伤后令来源交1手牌或失去1体力。 */
    public static final class EnYuanSkill extends BaseGeneralSkill {
        public EnYuanSkill() {
            super(460, "恩怨", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_GAINED, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                return ctx.getNumeric("bySeatId", -1) >= 0
                        && ctx.getNumeric("bySeatId", -1) != o.getSeatId()
                        && ctx.getCards().size() >= 2;
            }
            DamageContext d = ctx.getDamage();
            return d != null && d.getVictim() != null && d.getVictim().getSeatId() == o.getSeatId()
                    && d.getSource() != null && d.getSource().getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_GAINED) {
                Player from = ctx.getState().getSeatById(ctx.getNumeric("bySeatId", -1));
                if (from != null && !from.isDead()) {
                    e.drawCards(from, 1);
                }
                return;
            }
            Player src = ctx.getDamage().getSource();
            if (src.getHand().isEmpty()) {
                e.loseHp(src, 1, "enyuan_losehp");
                return;
            }
            String pick = B2P04Support.opt(e, src.getSeatId(), "b2p4_enyuan",
                    List.of("give", "lose"), B2P04Support.anchorCard(ctx, o));
            if ("give".equals(pick) && !src.getHand().isEmpty()) {
                Card c = src.getHand().get(0);
                if (B2P02Support.gainCardFrom(e, o, src, c, "enyuan_give")) {
                    return;
                }
            }
            e.loseHp(src, 1, "enyuan_losehp");
        }
    }

    /** 461 眩惑：摸牌阶段改为令他人摸2，除非其对另一角色出杀，否则你获得其2张牌。 */
    public static final class XuanHuoSkill extends BaseGeneralSkill {
        public XuanHuoSkill() {
            super(461, "眩惑", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DRAW_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P04Support.aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId()
                    && !B2P04Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Player> cands = B2P04Support.others(ctx.getState(), o, false);
            Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_xh_target", true);
            if (t == null) {
                return;
            }
            ctx.setFlag("skipDraw", true);
            e.drawCards(t, 2);
            List<Player> otherTargets = new ArrayList<>();
            for (Player p : cands) {
                if (p.getSeatId() != t.getSeatId()
                        && B2P03Support.inAttackRangeOf(ctx.getState(), t, p)) {
                    otherTargets.add(p);
                }
            }
            boolean used = false;
            if (!otherTargets.isEmpty() && (!t.getHand().isEmpty() || t.getEquipmentCount() > 0)) {
                Player victim = otherTargets.get(0);
                if (B2P02Support.confirm(e, t, victim, "b2p4_xh_sha", B2P04Support.anchorCard(ctx, t))) {
                    used = e.playSkillMaterialsCard(t, B2P03Support.activeMaterials(ctx,
                            e.cardsInHandAndEquip(t), 1, 1, "b2p4_xh_mat"),
                            Card.SPELL_SHA, "杀", "normal", List.of(victim.getSeatId()), "xuanhuo");
                }
            }
            if (!used) {
                List<Card> take = new ArrayList<>(t.getHand().subList(0, Math.min(2, t.getHand().size())));
                for (Card c : take) {
                    B2P02Support.gainCardFrom(e, o, t, c, "xuanhuo_take");
                }
            }
        }
    }

    /** 236 散谣：出牌阶段限1次弃1牌指定体力最多（之一）角色，造成1点伤害。 */
    public static final class SanYaoSkill extends BaseGeneralSkill {
        public SanYaoSkill() {
            super(236, "散谣", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && isOwnPhase(ctx, o, Phase.PLAY)
                    && "sn_b2p2_sanyao".equals(ctx.getPurpose())
                    && B2P04Support.tryOncePerTurn(ctx.getState(), o, 236)
                    && !e(ctx).cardsInHandAndEquip(o).isEmpty()
                    && !B2P04Support.aliveAll(ctx.getState()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Card> mats = B2P04Support.activeMaterials(ctx, e.cardsInHandAndEquip(o), 1, 1, "b2p4_sy_mat");
            if (mats.isEmpty()) {
                return;
            }
            int maxHp = Integer.MIN_VALUE;
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                maxHp = Math.max(maxHp, p.getHp());
            }
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (p.getHp() == maxHp) {
                    cands.add(p);
                }
            }
            Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_sy_target", true);
            if (t == null) {
                return;
            }
            B2P02Support.discardFieldCard(e, o, mats.get(0), "sanyao_cost");
            e.dealDamage(t, o, 1, "normal", mats.get(0));
        }
    }

    /** 237 制蛮：对他人造成伤害时可防止并获得其装备区或判定区1张牌。 */
    public static final class ZhiManSkill extends BaseGeneralSkill {
        public ZhiManSkill() {
            super(237, "制蛮", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            if (!B2P04Support.aliveOwner(ctx) || d == null || d.getSource() == null
                    || d.getSource().getSeatId() != o.getSeatId() || d.getVictim() == null
                    || d.getVictim().getSeatId() == o.getSeatId()) {
                return false;
            }
            Player v = d.getVictim();
            return B2P04Support.e(ctx).cardsInAreas(v).stream().anyMatch(
                    c -> B2P04Support.isEquipOrJudge(v, c));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player v = ctx.getDamage().getVictim();
            if (!B2P04Support.confirm(e, o, v, "b2p4_zhiman", ctx.getCard())) {
                return;
            }
            List<Card> pool = new ArrayList<>();
            for (Card c : e.cardsInAreas(v)) {
                if (B2P04Support.isEquipOrJudge(v, c)) {
                    pool.add(c);
                }
            }
            List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_zm_pick", pool, 1, 1);
            if (pick.isEmpty()) {
                return;
            }
            ctx.getDamage().prevent();
            if (v.getJudgeArea().contains(pick.get(0))) {
                B2P02Support.gainCardFrom(e, o, v, pick.get(0), "zhiman_judge");
            } else {
                Card eq = pick.get(0);
                for (var en : v.getEquipmentSlots().entrySet()) {
                    if (en.getValue().getCard().getUid() == eq.getUid()) {
                        e.removeEquipment(v, en.getKey(), "zhiman_equip",
                                com.sgsreplica.core.sgs.model.EquipDest.DETACHED, null);
                        o.getHand().add(eq);
                        e.getSkillEngine().notifyCardGained(o, List.of(eq), "zhiman_gain", v);
                        break;
                    }
                }
            }
        }
    }

    /** 705 诛害：其他角色结束阶段若造成过伤害，对其使用1张无距离杀。 */
    public static final class ZhuHaiSkill extends BaseGeneralSkill {
        public ZhuHaiSkill() {
            super(705, "诛害", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P04Support.aliveOwner(ctx) && B2P04Support.phaseOf(ctx) == Phase.END
                    && cur != null && cur.getSeatId() != o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2DmgThisTurn:" + cur.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P02Support.confirm(e, o, cur, "b2p4_zhuhai", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            Card sha = null;
            for (Card c : o.getHand()) {
                if (c.isSha()) {
                    sha = c;
                    break;
                }
            }
            if (sha == null) {
                return;
            }
            YinLeiSupport.markDistanceUnlimited(ctx.getState(), o.getSeatId());
            try {
                e.playSkillMaterialsCard(o, List.of(sha), Card.SPELL_SHA, "杀", "normal",
                        List.of(cur.getSeatId()), "zhuhai");
            } finally {
                ctx.getState().removeGlobalMark("du:" + o.getSeatId());
            }
        }
    }

    /** 706 潜心：觉醒技，造成伤害后若已受伤，减1上限获得荐言(1464)。 */
    public static final class QianXinSkill extends BaseGeneralSkill {
        public QianXinSkill() {
            super(706, "潜心", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P04Support.aliveOwner(ctx) && !B2P04Support.awakened(ctx, 706)
                    && d != null && d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                    && o.getHp() < o.getMaxHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            e(ctx).modifyMaxHp(o, -1, "qianxin_awaken");
            B2P04Support.markAwakened(ctx, 706, 1464);
        }
    }

    /** 412 甘露：出牌阶段限1次令装备差<=X的两名角色交换装备。 */
    public static final class GanLuSkill extends BaseGeneralSkill {
        public GanLuSkill() {
            super(412, "甘露", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || !isOwnPhase(ctx, o, Phase.PLAY)
                    || !"sn_b2p2_ganlu".equals(ctx.getPurpose())
                    || !B2P04Support.tryOncePerTurn(ctx.getState(), o, 412)) {
                return false;
            }
            List<Player> all = B2P04Support.aliveAll(ctx.getState());
            for (int i = 0; i < all.size(); i++) {
                for (int j = i + 1; j < all.size(); j++) {
                    if (Math.abs(all.get(i).getEquipmentCount() - all.get(j).getEquipmentCount())
                            <= B2P04Support.lostHp(o)) {
                        return true;
                    }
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
            List<Player> cands = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    cands.add(p);
                }
            }
            List<Integer> ids = B2P03Support.targetsOrChoose(ctx, cands, 2, 2, "b2p4_ganlu_pair", false)
                    .stream().map(Player::getSeatId).toList();
            if (ids.size() != 2) {
                return;
            }
            Player a = ctx.getState().getSeatById(ids.get(0));
            Player b = ctx.getState().getSeatById(ids.get(1));
            if (Math.abs(a.getEquipmentCount() - b.getEquipmentCount()) > B2P04Support.lostHp(o)) {
                return;
            }
            B2P04Support.swapEquipments(e, a, b, "ganlu_swap");
        }
    }

    /** 413 补益：濒死时展示其1手牌，非基本牌则弃置并回1。 */
    public static final class BuYiSkill extends BaseGeneralSkill {
        public BuYiSkill() {
            super(413, "补益", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player v = ctx.getTarget();
            return B2P04Support.aliveOwner(ctx) && v != null && !v.isDead()
                    && v.getSeatId() != o.getSeatId() && !v.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player v = ctx.getTarget();
            if (!B2P02Support.confirm(e, o, v, "b2p4_buyi", B2P04Support.anchorCard(ctx, v))) {
                return;
            }
            List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_by_show",
                    new ArrayList<>(v.getHand()), 1, 1);
            if (pick.isEmpty() || B2P04Support.isBasic(pick.get(0))) {
                return;
            }
            if (B2P02Support.discardFieldCard(e, v, pick.get(0), "buyi_discard")) {
                e.recoverHp(v, o, 1, "buyi_heal");
            }
        }
    }

    /** 409 旋风：弃牌阶段弃>=2手牌或失装备后，弃至多两名有牌其他角色共2牌。 */
    public static final class XuanFengSkill extends BaseGeneralSkill {
        public XuanFengSkill() {
            super(409, "旋风", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.EQUIP_LOSE, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LOST) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && B2P04Support.phaseOf(ctx) == Phase.DISCARD
                        && ctx.getPurpose() != null && ctx.getPurpose().contains("discard");
            }
            if (ctx.getTiming() == TriggerTiming.EQUIP_LOSE) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
            }
            return isOwnPhase(ctx, o, Phase.DISCARD)
                    && ctx.getState().getGlobalMark("tm:b2Xf4Disc:" + o.getSeatId()) >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LOST) {
                ctx.getState().addGlobalMark("tm:b2Xf4Disc:" + o.getSeatId(), ctx.getCards().size());
                return;
            }
            List<Player> cands = B2P04Support.others(ctx.getState(), o, false);
            cands.removeIf(p -> e.cardsInHandAndEquip(p).isEmpty());
            if (cands.isEmpty()) {
                return;
            }
            if (!B2P02Support.confirm(e, o, cands.get(0), "b2p4_xuanfeng", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            List<Player> chosen = B2P03Support.targetsOrChoose(ctx, cands, 1, 2, "b2p4_xf_seats", true);
            int left = 2;
            for (Player t : chosen) {
                if (left <= 0 || t.isDead()) {
                    continue;
                }
                List<Card> pool = e.cardsInHandAndEquip(t);
                int take = Math.min(left, pool.size());
                List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_xf_cards", pool, take, take);
                for (Card c : drop) {
                    B2P02Support.discardAnyOf(e, t, c, "xuanfeng4");
                }
                left -= take;
            }
        }
    }

    /** 414 破军：杀指定目标后将目标至多X张牌移出游戏外，结束阶段其获得。 */
    public static final class PoJunSkill extends BaseGeneralSkill {
        public PoJunSkill() {
            super(414, "破军", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().isSha()
                        && ctx.getTarget() != null && !e(ctx).cardsInHandAndEquip(ctx.getTarget()).isEmpty();
            }
            return isOwnPhase(ctx, o, Phase.END)
                    && ctx.getState().getGlobalMark("tm:b2PojunPending:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                Player t = ctx.getTarget();
                int x = Math.min(t.getHp(), e.cardsInHandAndEquip(t).size());
                if (x <= 0 || !B2P02Support.confirm(e, o, t, "b2p4_pojun", ctx.getCard())) {
                    return;
                }
                List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_pj_pick",
                        e.cardsInHandAndEquip(t), 1, x);
                int moved = 0;
                for (Card c : pick) {
                    if (e.putCardOutsideFrom(t, o, 414, c, "pojun_out")) {
                        moved++;
                    }
                }
                if (moved > 0) {
                    ctx.getState().setGlobalMark("tm:b2PojunPending:" + o.getSeatId(), t.getSeatId());
                    ctx.getState().addGlobalMark("tm:b2PojunCard:" + o.getSeatId(), moved);
                }
                return;
            }
            int tid = ctx.getState().getGlobalMark("tm:b2PojunPending:" + o.getSeatId());
            Player t = ctx.getState().getSeatById(tid);
            ctx.getState().removeGlobalMark("tm:b2PojunPending:" + o.getSeatId());
            ctx.getState().removeGlobalMark("tm:b2PojunCard:" + o.getSeatId());
            if (t == null || t.isDead()) {
                return;
            }
            for (Card c : new ArrayList<>(o.getOutsideCardsForSkill(414))) {
                if (o.removeOutsideCard(414, c)) {
                    t.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(t, List.of(c), "pojun_return", o);
                }
            }
        }
    }

    /** 401 落英：其他角色梅花牌弃置/判定入弃牌堆时获得。 */
    public static final class LuoYingSkill extends BaseGeneralSkill {
        public LuoYingSkill() {
            super(401, "落英", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TO_DISCARD);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() != o.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().getEffectiveSuit() == Suit.CLUB
                    && ctx.getState().getDiscardPile().contains(ctx.getCard());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Card c = ctx.getCard();
            if (!B2P02Support.confirm(e, o, o, "b2p4_luoying", c)) {
                return;
            }
            if (ctx.getState().getDiscardPile().remove(c)) {
                o.getHand().add(c);
                e.getSkillEngine().notifyCardGained(o, List.of(c), "luoying_gain");
            }
        }
    }

    /** 402 酒诗：需酒时翻面视为用酒（本回合杀次数+1）；受伤扣血前背面朝上则伤害后翻回。 */
    public static final class JiuShiSkill extends BaseGeneralSkill {
        public JiuShiSkill() {
            super(402, "酒诗", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return isOwnPhase(ctx, o, Phase.PLAY) && !o.isFaceDown()
                        && ctx.getState().getGlobalMark("tm:b2Js4Done:" + o.getSeatId()) == 0;
            }
            DamageContext d = ctx.getDamage();
            if (d == null || d.getVictim() == null || d.getVictim().getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return o.isFaceDown();
            }
            return ctx.getState().getGlobalMark("tm:b2Js4Restore:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getState().setGlobalMark("tm:b2Js4Restore:" + o.getSeatId(), 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                ctx.getState().removeGlobalMark("tm:b2Js4Restore:" + o.getSeatId());
                e.flipPlayer(o, "jiushi_restore");
                return;
            }
            if (B2P02Support.confirm(e, o, o, "b2p4_jiushi", B2P04Support.anchorCard(ctx, o))) {
                e.flipPlayer(o, "jiushi_flip");
                ctx.getState().setGlobalMark("tm:b2Js4Done:" + o.getSeatId(), 1);
                YinLeiSupport.addExtraShaLimit(ctx.getState(), o.getSeatId(), 1);
            }
        }
    }

    /** 418 绝情：锁定技，即将造成的伤害视为失去体力。 */
    public static final class JueQingSkill extends BaseGeneralSkill {
        public JueQingSkill() {
            super(418, "绝情", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P04Support.aliveOwner(ctx) && d != null && d.getSource() != null
                    && d.getSource().getSeatId() == o.getSeatId() && d.getVictim() != null
                    && d.getVictim().getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            int amt = Math.max(1, ctx.getDamage().getAmount());
            Player v = ctx.getDamage().getVictim();
            ctx.getDamage().prevent();
            e(ctx).loseHp(v, amt, "jueqing_plain");
        }
    }

    /** 238 镇军：准备阶段弃手牌多于体力者X牌，然后自己弃非装备数或对方摸等量。 */
    public static final class ZhenJunSkill extends BaseGeneralSkill {
        public ZhenJunSkill() {
            super(238, "镇军", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return "sn_b2p2_zhenjun".equals(ctx.getPurpose())
                        && isOwnPhase(ctx, o, Phase.PLAY)
                        && B2P04Support.tryOncePerTurn(ctx.getState(), o, 238)
                        && hasOverflow(ctx.getState(), o);
            }
            return isOwnPhase(ctx, o, Phase.PREPARE)
                    && ctx.getState().getGlobalMark("tm:b2Zj4Done:" + o.getSeatId()) == 0
                    && hasOverflow(ctx.getState(), o);
        }

        private boolean hasOverflow(GameState st, Player o) {
            for (Player p : st.getSeats()) {
                if (!p.isDead() && p.getHand().size() > p.getHp()) {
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
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.getState().setGlobalMark("tm:b2Zj4Done:" + o.getSeatId(), 1);
            }
            List<Player> cands = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getHand().size() > p.getHp()) {
                    cands.add(p);
                }
            }
            Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_zj_target", true);
            if (t == null) {
                return;
            }
            int x = t.getHand().size() - t.getHp();
            List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_zj_drop",
                    new ArrayList<>(t.getHand()), x, x);
            int nonEquip = 0;
            for (Card c : drop) {
                if (B2P02Support.discardFieldCard(e, t, c, "zhenjun_drop") && c.equipSlotOrNull() == null) {
                    nonEquip++;
                }
            }
            if (nonEquip == 0) {
                return;
            }
            String pick = B2P04Support.opt(e, o.getSeatId(), "b2p4_zj_opt", List.of("self", "draw"),
                    B2P04Support.anchorCard(ctx, o));
            if ("draw".equals(pick)) {
                e.drawCards(t, nonEquip);
            } else {
                List<Card> selfDrop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_zj_self",
                        e.cardsInHandAndEquip(o), nonEquip, nonEquip);
                for (Card c : selfDrop) {
                    B2P02Support.discardFieldCard(e, o, c, "zhenjun_self");
                }
            }
        }
    }

    /** 405 明策：出牌阶段限1次交装备或杀给一人，其选择对另一人用杀或摸1。 */
    public static final class MingCeSkill extends BaseGeneralSkill {
        public MingCeSkill() {
            super(405, "明策", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || !isOwnPhase(ctx, o, Phase.PLAY)
                    || !"sn_b2p2_mingce".equals(ctx.getPurpose())
                    || !B2P04Support.tryOncePerTurn(ctx.getState(), o, 405)) {
                return false;
            }
            for (Card c : e(ctx).cardsInHandAndEquip(o)) {
                if (c.isSha() || c.equipSlotOrNull() != null) {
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
            List<Card> pool = new ArrayList<>();
            for (Card c : e.cardsInHandAndEquip(o)) {
                if (c.isSha() || c.equipSlotOrNull() != null) {
                    pool.add(c);
                }
            }
            List<Card> mats = B2P04Support.activeMaterials(ctx, pool, 1, 1, "b2p4_mc_mat");
            if (mats.isEmpty()) {
                return;
            }
            List<Player> cands = B2P04Support.others(ctx.getState(), o, false);
            Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_mc_target", false);
            if (t == null) {
                return;
            }
            Card c = mats.get(0);
            if (t.getHand().contains(c)) {
                t.getHand().remove(c);
            } else {
                B2P02Support.discardFieldCard(e, o, c, "mingce_take");
            }
            t.getHand().add(c);
            e.getSkillEngine().notifyCardGained(t, List.of(c), "mingce_give", o);
            List<Player> vic = new ArrayList<>();
            for (Player p : B2P04Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != o.getSeatId() && p.getSeatId() != t.getSeatId()
                        && B2P03Support.inAttackRangeOf(ctx.getState(), t, p)) {
                    vic.add(p);
                }
            }
            String pick = vic.isEmpty() ? "draw"
                    : B2P04Support.opt(e, t.getSeatId(), "b2p4_mc_opt", List.of("sha", "draw"), c);
            if ("sha".equals(pick)) {
                e.playSkillVirtualSha(t, vic.get(0), "normal", "mingce");
            } else {
                e.drawCards(t, 1);
            }
        }
    }

    /** 403 陷阵：拼点赢则对该角色无距离/无限杀/无视防具，输则本回合不能用杀。 */
    public static final class XianZhenSkill extends BaseGeneralSkill {
        public XianZhenSkill() {
            super(403, "陷阵", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || !isOwnPhase(ctx, o, Phase.PLAY)
                    || !"sn_b2p2_xianzhen".equals(ctx.getPurpose())
                    || !B2P04Support.tryOncePerTurn(ctx.getState(), o, 403)) {
                return false;
            }
            for (Player p : B2P04Support.others(ctx.getState(), o, false)) {
                if (!e(ctx).getSkillEngine().isPindianTargetProhibited(p)) {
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
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P04Support.others(ctx.getState(), o, false)) {
                if (!e.getSkillEngine().isPindianTargetProhibited(p)) {
                    cands.add(p);
                }
            }
            Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_xz_target", true);
            if (t == null || o.getHand().isEmpty() || t.getHand().isEmpty()) {
                return;
            }
            Card om = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_xz_om",
                    new ArrayList<>(o.getHand()), 1, 1).get(0);
            Card tm = B2P02Support.chooseAnyCards(e, t.getSeatId(), "b2p4_xz_tm",
                    new ArrayList<>(t.getHand()), 1, 1).get(0);
            GameEngine.PindianOutcome res = e.runPindian(o, t, "xianzhen");
            boolean win = res != null && res.winnerSeatId() == o.getSeatId();
            if (win) {
                ctx.getState().setGlobalMark("tm:b2XianzhenTarget:" + o.getSeatId(), t.getSeatId());
            } else {
                ctx.getState().setGlobalMark(SkillEngine.noShaPlayKey(o.getSeatId()), 1);
            }
        }
    }

    /** 404 禁酒：锁定技，你的酒视为杀（通过禁酒查询与转换规则代理）。 */
    public static final class JinJiuSkill extends BaseGeneralSkill {
        public JinJiuSkill() {
            super(404, "禁酒", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("b2JinJiu", true);
        }
    }
}
