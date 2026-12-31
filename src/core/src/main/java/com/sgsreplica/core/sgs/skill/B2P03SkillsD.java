package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** B2-P03 技能组 D（cid 937–944）：潜袭/甘露/补益/义从/趫猛/诛害/潜心/荐言/安恤/追忆/渐营/矢北/安东/应势。 */
public final class B2P03SkillsD {
    private B2P03SkillsD() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    /** 1456 潜袭：准备阶段摸1弃1，令距离1角色本回合禁同色系手牌并无视同色防具、其回血你摸2。 */
    public static final class QianXiSkill extends BaseGeneralSkill {
        public QianXiSkill() {
            super(1456, "潜袭", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.RECOVER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!aliveOwner(ctx) || cur == null || cur.getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PREPARE
                        && ctx.getState().getGlobalMark("tm:b2QxDone:" + o.getSeatId()) == 0
                        && !e(ctx).cardsInHandAndEquip(o).isEmpty();
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                if (ctx.getActor() == null || ctx.getActor().getSeatId() != o.getSeatId()
                        || ctx.getTarget() == null || ctx.getCard() == null) {
                    return false;
                }
                Player t = ctx.getTarget();
                int banColor = ctx.getState().getGlobalMark("tm:b2QianxiColor:" + t.getSeatId());
                Optional<Equipment> armor = t.getEquipment(EquipSlot.ARMOR);
                return banColor > 0 && armor.isPresent()
                        && colorCode(armor.get().getCard()) == banColor
                        && (ctx.getCard().isSha() || ctx.getCard().isTrick());
            }
            Player curTarget = ctx.getTarget();
            return curTarget != null
                    && ctx.getState().getGlobalMark("tm:b2QianxiColor:" + curTarget.getSeatId()) > 0
                    && ctx.getState().getGlobalMark("tm:b2QianxiBy:" + curTarget.getSeatId()) == o.getSeatId();
        }

        private int colorCode(Card c) {
            return c.isRed() ? 1 : (c.isBlack() ? 2 : 0);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                ctx.setFlag("ignoreArmor", true);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.RECOVER) {
                e.drawCards(o, 2);
                return;
            }
            ctx.getState().setGlobalMark("tm:b2QxDone:" + o.getSeatId(), 1);
            e.drawCards(o, 1);
            List<Card> pool = new ArrayList<>(o.getHand());
            if (pool.isEmpty()) {
                pool = e.cardsInHandAndEquip(o);
            }
            List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_qx_drop", pool, 1, 1);
            if (drop.isEmpty()) {
                return;
            }
            int code = colorCode(drop.get(0));
            Card cost = drop.get(0);
            if (!e.discardPlayerCard(o, cost, "qianxi_drop") || code == 0) {
                return;
            }
            List<Player> near = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != o.getSeatId()
                        && DistanceRules.getDistance(ctx.getState(), o, p) <= 1) {
                    near.add(p);
                }
            }
            List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_qx_target",
                    near, 1, 1, true);
            if (!ts.isEmpty()) {
                int seat = ts.get(0);
                B2P03Support.ensureColorBanGuard(e);
                ctx.getState().setGlobalMark("tm:b2QianxiColor:" + seat, code);
                ctx.getState().setGlobalMark("tm:b2QianxiBy:" + seat, o.getSeatId());
            }
        }
    }

    /** 1457 甘露：限一次交换两名角色装备区牌，差值大于你已损失体力则你弃两牌。 */
    public static final class GanLuSkill extends BaseGeneralSkill {
        public GanLuSkill() {
            super(1457, "甘露", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            List<Player> alive = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    alive.add(p);
                }
            }
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_ganlu".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1457") == 0
                    && alive.size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Player> alive = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    alive.add(p);
                }
            }
            List<Player> two = B2P03Support.targetsOrChoose(ctx, alive, 2, 2, "b2p3_gl_two", false);
            if (two.size() < 2 || two.get(0).getSeatId() == two.get(1).getSeatId()) {
                return;
            }
            Player a = two.get(0);
            Player b = two.get(1);
            int diff = Math.abs(a.getEquipmentCount() - b.getEquipmentCount());
            if (!B2P03Support.tryOncePerTurn(ctx.getState(), o, 1457)) {
                return;
            }
            swapEquips(e, a, b);
            if (diff > B2P03Support.lostHp(o) && !o.getHand().isEmpty()) {
                List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_gl_cost",
                        new ArrayList<>(o.getHand()), Math.min(2, o.getHand().size()),
                        Math.min(2, o.getHand().size()));
                for (Card c : drop) {
                    e.discardPlayerCard(o, c, "ganlu_cost");
                }
            }
            ctx.setFlag("handled", true);
        }

        static void swapEquips(GameEngine e, Player a, Player b) {
            List<Equipment> ea = new ArrayList<>();
            List<Equipment> eb = new ArrayList<>();
            for (EquipSlot slot : EquipSlot.values()) {
                Optional<Equipment> x = e.removeEquipment(a, slot, "ganlu_swap",
                    com.sgsreplica.core.sgs.model.EquipDest.DETACHED, null);
                x.ifPresent(ea::add);
                Optional<Equipment> y = e.removeEquipment(b, slot, "ganlu_swap",
                    com.sgsreplica.core.sgs.model.EquipDest.DETACHED, null);
                y.ifPresent(eb::add);
            }
            for (Equipment eq : ea) {
                if (!b.isEquipSlotAbolished(eq.getSlot()) && b.getEquipment(eq.getSlot()).isEmpty()) {
                    b.equip(eq);
                } else {
                    e.getState().getDiscardPile().add(eq.getCard());
                }
            }
            for (Equipment eq : eb) {
                if (!a.isEquipSlotAbolished(eq.getSlot()) && a.getEquipment(eq.getSlot()).isEmpty()) {
                    a.equip(eq);
                } else {
                    e.getState().getDiscardPile().add(eq.getCard());
                }
            }
            e.getSkillEngine().syncEquipmentSkills();
        }
    }

    /** 1458 补益：角色濒死展示其一手牌，非基本牌则弃之并回1，若弃空最后手牌摸1。 */
    public static final class BuYiSkill extends BaseGeneralSkill {
        public BuYiSkill() {
            super(1458, "补益", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player v = ctx.getTarget();
            return aliveOwner(ctx) && v != null && !v.isDead() && v.getHp() <= 0
                    && !v.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player v = ctx.getTarget();
            if (!B2P02Support.confirm(e, o, v, "b2p3_buyi", v.getHand().get(0))) {
                return;
            }
            List<Card> pick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_buyi_show",
                    new ArrayList<>(v.getHand()), 1, 1);
            if (pick.isEmpty()) {
                return;
            }
            Card c = pick.get(0);
            e(ctx).getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                    com.sgsreplica.core.sgs.event.EventType.CARD_PLAY, v.getSeatId(), 0, c, 1,
                    Map.of("skill", "buyi_show")));
            boolean basic = !c.isTrick() && c.equipSlotOrNull() == null;
            if (!basic) {
                boolean hadLast = v.getHand().size() == 1;
                if (B2P02Support.discardAnyOf(e, v, c, "buyi_discard")) {
                    e.recoverHp(v, o, 1, "buyi_heal");
                    if (hadLast && !v.isDead()) {
                        e.drawCards(v, 1);
                    }
                }
            }
        }
    }

    /** 1459 义从：锁定你与其他距离-1；损失体力≥2 其他角色计算与你距离+1。 */
    public static final class YiCongSkill extends BaseGeneralSkill {
        public YiCongSkill() {
            super(1459, "义从", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null || ctx.getTarget() == null) {
                return false;
            }
            if (ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getTarget().getSeatId() != o.getSeatId()) {
                return true;
            }
            return ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getActor().getSeatId() != o.getSeatId() && B2P03Support.lostHp(o) >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getActor().getSeatId() == o.getSeatId()) {
                ctx.addNumeric("distance", -1);
            } else {
                ctx.addNumeric("distance", 1);
            }
        }
    }

    /** 1460 趫猛：黑色牌指定其他角色目标后可弃其一张牌，装备改获得，锦囊则此牌不可响应。 */
    public static final class QiaoMengSkill extends BaseGeneralSkill {
        public QiaoMengSkill() {
            super(1460, "趫猛", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_RESPONSE_READY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null || !ctx.getCard().isBlack()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                return ctx.getTarget() != null
                        && ctx.getState().getGlobalMark("tm:b2QmNoResp:" + ctx.getCard().getUid()
                                + ":" + ctx.getTarget().getSeatId()) > 0;
            }
            if (ctx.getActor() == null || ctx.getActor().getSeatId() != o.getSeatId()
                    || ctx.getState().getGlobalMark("tm:b2QmDone:" + ctx.getCard().getUid()) > 0) {
                return false;
            }
            for (Player p : ctx.getTargetSeatIds().stream()
                    .map(sid -> ctx.getState().getSeatById(sid)).toList()) {
                if (p != null && !p.isDead() && p.getSeatId() != o.getSeatId()
                        && !e(ctx).cardsInHandAndEquip(p).isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                ctx.setFlag("forbidShan", true);
                return;
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Player> tcands = new ArrayList<>();
            for (Integer sid : ctx.getTargetSeatIds()) {
                Player p = sid == null ? null : ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead() && p.getSeatId() != o.getSeatId()
                        && !e.cardsInHandAndEquip(p).isEmpty() && !tcands.contains(p)) {
                    tcands.add(p);
                }
            }
            if (tcands.isEmpty()) {
                return;
            }
            if (!B2P02Support.confirm(e, o, tcands.get(0), "b2p3_qiaomeng", ctx.getCard())) {
                return;
            }
            Player t = B2P03Support.targetOrChoose(ctx, tcands, "b2p3_qm_t", true);
            if (t == null) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2QmDone:" + ctx.getCard().getUid(), 1);
            List<Card> one = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_qm_card",
                    e.cardsInHandAndEquip(t), 1, 1);
            if (one.isEmpty()) {
                return;
            }
            Card c = one.get(0);
            if (B2P03Support.isEquipped(t, c)) {
                B2P02Support.gainCardFrom(e, o, t, c, "qiaomeng_take_equip");
            } else {
                e.discardPlayerCard(t, c, "qiaomeng_discard");
            }
            if (c.isTrick()) {
                for (Player p : ctx.getState().getSeats()) {
                    if (!p.isDead() && ctx.getTargetSeatIds().contains(p.getSeatId())) {
                        ctx.getState().setGlobalMark("tm:b2QmNoResp:" + ctx.getCard().getUid()
                                + ":" + p.getSeatId(), 1);
                    }
                }
            }
        }
    }

    /** 1462 诛害：他人结束阶段若其本回合造成过伤害，可将一手牌当杀或过河拆桥对其使用。 */
    public static final class ZhuHaiSkill extends BaseGeneralSkill {
        public ZhuHaiSkill() {
            super(1462, "诛害", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSource() != null && cur != null
                        && d.getSource().getSeatId() == cur.getSeatId();
            }
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && cur != null
                    && cur.getSeatId() != o.getSeatId() && !cur.isDead()
                    && !o.getHand().isEmpty()
                    && ctx.getState().getGlobalMark("tm:b2ZhDmg:" + cur.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                ctx.getState().setGlobalMark("tm:b2ZhDmg:" + ctx.getState().getCurrentPlayer().getSeatId(), 1);
                return;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P02Support.confirm(e, o, cur, "b2p3_zhuhai", o.getHand().get(0))) {
                return;
            }
            List<Card> one = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_zh_card",
                    new ArrayList<>(o.getHand()), 1, 1);
            if (one.isEmpty()) {
                return;
            }
            String kind = B2P02Support.opt(e, o.getSeatId(), "b2p3_zh_kind",
                    List.of("guohe", "sha"), one.get(0));
            if ("sha".equals(kind) && (DistanceRules.isInAttackRange(ctx.getState(), o, cur, true)
                    || ctx.getEngine().getSkillEngine().isShaDistanceUnlimited(o, one.get(0)))) {
                e.playSkillMaterialsCard(o, one, Card.SPELL_SHA, "杀", "normal", List.of(cur.getSeatId()), "zhuhai");
            } else if (!"sha".equals(kind)) {
                e.playSkillMaterialsCard(o, one, Card.SPELL_GUOHE, "过河拆桥", "normal",
                        List.of(cur.getSeatId()), "zhuhai");
            }
        }
    }

    /** 1463 潜心：觉醒技造成伤害后若已受伤，减1上限得荐言。 */
    public static final class QianXinSkill extends BaseGeneralSkill {
        public QianXinSkill() {
            super(1463, "潜心", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            boolean awake = ctx.getSkillState() != null && ctx.getSkillState().isAwakened();
            return aliveOwner(ctx) && !awake
                    && ctx.getState().getGlobalMark("b2p3:awk1463:" + o.getSeatId()) == 0
                    && d != null && d.getSource() != null && d.getSource().getSeatId() == o.getSeatId()
                    && o.getHp() < o.getMaxHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setAwakened(true);
            }
            ctx.getState().setGlobalMark("b2p3:awk1463:" + o.getSeatId(), 1);
            o.setMaxHp(Math.max(1, o.getMaxHp() - 1));
            if (o.getHp() > o.getMaxHp()) {
                o.setHp(o.getMaxHp());
            }
            if (!o.getActiveGeneralSkillIds().contains(1464)) {
                e(ctx).getSkillEngine().grantGeneralSkill(o.getSeatId(), 1464);
            }
        }
    }

    /** 1464 荐言：出牌阶段类别/颜色每项限一次，牌库第一张符合牌交一名男性角色。 */
    public static final class JianYanSkill extends BaseGeneralSkill {
        public JianYanSkill() {
            super(1464, "荐言", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_jianyan".equals(ctx.getPurpose())
                    && hasFreeKind(ctx, o);
        }

        private boolean hasFreeKind(SkillContext ctx, Player o) {
            for (String k : new String[]{"BASIC", "TRICK", "RED", "BLACK"}) {
                if (ctx.getState().getGlobalMark("tm:b2JyKind:" + o.getSeatId() + ":" + k) == 0) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<String> opts = new ArrayList<>();
            for (String k : List.of("BASIC", "TRICK", "RED", "BLACK")) {
                if (ctx.getState().getGlobalMark("tm:b2JyKind:" + o.getSeatId() + ":" + k) == 0) {
                    opts.add(k);
                }
            }
            String kind = B2P02Support.opt(e, o.getSeatId(), "b2p3_jy_kind", opts, anchorCard(ctx, o));
            ctx.getState().setGlobalMark("tm:b2JyKind:" + o.getSeatId() + ":" + kind, 1);
            Card found = null;
            for (Card c : e.getState().getDrawPile().peekTopCards(e.getState().getDrawPile().size())) {
                boolean basic = !c.isTrick() && c.equipSlotOrNull() == null;
                boolean ok = switch (kind) {
                    case "BASIC" -> basic;
                    case "TRICK" -> c.isTrick();
                    case "RED" -> c.isRed();
                    default -> c.isBlack();
                };
                if (ok) {
                    found = c;
                    break;
                }
            }
            List<Player> males = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getGender() == 1) {
                    males.add(p);
                }
            }
            Player m = B2P03Support.targetOrChoose(ctx, males, "b2p3_jy_male", false);
            if (found != null && m != null && e.getState().getDrawPile().removeCard(found)) {
                found.clearConvertView();
                m.getHand().add(found);
                e.getSkillEngine().notifyCardGained(m, List.of(found), "jianyan_give", o);
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1465 安恤：限一次两名手牌不同其他角色，少者拿多者一手牌展示；非黑桃你摸1，同数你回1。 */
    public static final class AnXuSkill extends BaseGeneralSkill {
        public AnXuSkill() {
            super(1465, "安恤", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, o) || !"sn_b2p2_anxu".equals(ctx.getPurpose())
                    || ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1465") > 0) {
                return false;
            }
            List<Player> oth = B2P03Support.others(ctx.getState(), o, false);
            for (int i = 0; i < oth.size(); i++) {
                for (int j = i + 1; j < oth.size(); j++) {
                    if (oth.get(i).getHand().size() != oth.get(j).getHand().size()) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Player> oth = B2P03Support.others(ctx.getState(), o, false);
            List<Player> pair = B2P03Support.targetsOrChoose(ctx, oth, 2, 2, "b2p3_ax_two", false);
            if (pair.size() < 2 || pair.get(0).getHand().size() == pair.get(1).getHand().size()) {
                return;
            }
            Player low = pair.get(0).getHand().size() < pair.get(1).getHand().size() ? pair.get(0) : pair.get(1);
            Player high = low == pair.get(0) ? pair.get(1) : pair.get(0);
            if (high.getHand().isEmpty() || !B2P03Support.tryOncePerTurn(ctx.getState(), o, 1465)) {
                return;
            }
            List<Card> one = B2P02Support.chooseAnyCards(e, low.getSeatId(), "b2p3_ax_card",
                    new ArrayList<>(high.getHand()), 1, 1);
            if (one.isEmpty()) {
                return;
            }
            Card c = one.get(0);
            if (B2P02Support.gainCardFrom(e, low, high, c, "anxu_give")) {
                e(ctx).getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                        com.sgsreplica.core.sgs.event.EventType.CARD_PLAY, low.getSeatId(), 0, c, 1,
                        Map.of("skill", "anxu_show")));
                if (c.getEffectiveSuit() != Suit.SPADE) {
                    e.drawCards(o, 1);
                }
                if (low.getHand().size() == high.getHand().size()) {
                    e.recoverHp(o, o, 1, "anxu_heal");
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1466 追忆：死亡时令非杀死你的角色摸 X（存活数）并回1。 */
    public static final class ZhuiYiSkill extends BaseGeneralSkill {
        public ZhuiYiSkill() {
            super(1466, "追忆", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTarget() == null || ctx.getTarget().getSeatId() != o.getSeatId()) {
                return false;
            }
            int killer = ctx.getNumeric("killerSeatId", -1);
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != killer) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int killer = ctx.getNumeric("killerSeatId", -1);
            List<Player> cands = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != killer) {
                    cands.add(p);
                }
            }
            List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_zy_death_t",
                    cands, 1, 1, false);
            if (!ts.isEmpty()) {
                Player t = ctx.getState().getSeatById(ts.get(0));
                int x = Math.max(1, ctx.getState().getAliveCount());
                e.drawCards(t, x);
                e.recoverHp(t, t, 1, "zhuiyi_heal");
            }
        }
    }

    /** 1467 渐营：使用牌与上一张点数或花色相同可摸1。 */
    public static final class JianYingSkill extends BaseGeneralSkill {
        public JianYingSkill() {
            super(1467, "渐营", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCard() != null
                    && !"play_shan".equals(ctx.getPurpose());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            int lastSuit = ctx.getState().getGlobalMark("tm:b2JySuit:" + o.getSeatId()) - 1;
            int lastNum = ctx.getState().getGlobalMark("tm:b2JyNum:" + o.getSeatId()) - 1;
            Card c = ctx.getCard();
            Suit s = c.getEffectiveSuit();
            boolean suitMatch = s != Suit.UNKNOWN && lastSuit >= 0 && lastSuit == s.ordinal();
            boolean numMatch = lastNum >= 0 && c.getNumber() == lastNum;
            int nextSuit = s == Suit.UNKNOWN ? lastSuit : s.ordinal();
            ctx.getState().setGlobalMark("tm:b2JySuit:" + o.getSeatId(), nextSuit + 1);
            ctx.getState().setGlobalMark("tm:b2JyNum:" + o.getSeatId(), c.getNumber() + 1);
            if ((suitMatch || numMatch)
                    && B2P02Support.confirm(e(ctx), o, o, "b2p3_jianying", c)) {
                e(ctx).drawCards(o, 1);
            }
        }
    }

    /** 1468 矢北：锁定每回合第一次受伤后回1，第二次受伤后失去1体力。 */
    public static final class ShiBeiSkill extends BaseGeneralSkill {
        public ShiBeiSkill() {
            super(1468, "矢北", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == o.getSeatId()
                    && ctx.getDamage().getAmount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            int cnt = ctx.getState().addGlobalMark("tm:b2SbCnt:" + o.getSeatId(), 1);
            if (cnt == 1) {
                e(ctx).recoverHp(o, o, 1, "shibei_first");
            } else if (cnt == 2) {
                e(ctx).loseHp(o, 1, "shibei_second");
            }
        }
    }

    /** 1469 安东：受伤时令来源选防伤红桃不计上限或给红桃手牌；无手牌选2后下次由你选。 */
    public static final class AnDongSkill extends BaseGeneralSkill {
        public AnDongSkill() {
            super(1469, "安东", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.B2_HAND_LIMIT_COUNT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                Player actor = ctx.getActor();
                return actor != null && ctx.getState().getGlobalMark("tm:b2AdHeart:" + actor.getSeatId()) > 0;
            }
            DamageContext d = ctx.getDamage();
            return aliveOwner(ctx) && d != null && !d.isPrevented() && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId() && d.getSource() != null
                    && !d.getSource().isDead() && d.getSource().getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                int hearts = 0;
                for (Card c : ctx.getActor().getHand()) {
                    if (c.getEffectiveSuit() == Suit.HEART) {
                        hearts++;
                    }
                }
                ctx.addNumeric("countedHand", -hearts);
                return;
            }
            DamageContext d = ctx.getDamage();
            GameEngine e = e(ctx);
            Player src = d.getSource();
            boolean byOwnerChoose = ctx.getState().getGlobalMark("b2p3:adNextSelf:" + o.getSeatId()) > 0;
            int chooser = byOwnerChoose ? o.getSeatId() : src.getSeatId();
            String sel = B2P02Support.opt(e, chooser, "b2p3_ad_opt", List.of("prevent", "hearts"),
                    anchorCard(ctx, o));
            if ("prevent".equals(sel)) {
                d.prevent();
                ctx.getState().setGlobalMark("tm:b2AdHeart:" + src.getSeatId(), 1);
                return;
            }
            boolean hadNoHand = src.getHand().isEmpty();
            List<Card> hearts = new ArrayList<>();
            for (Card c : new ArrayList<>(src.getHand())) {
                if (c.getEffectiveSuit() == Suit.HEART) {
                    hearts.add(c);
                }
            }
            for (Card h : hearts) {
                B2P02Support.gainCardFrom(e, o, src, h, "andong_heart");
            }
            if (byOwnerChoose) {
                ctx.getState().removeGlobalMark("b2p3:adNextSelf:" + o.getSeatId());
            }
            if (hadNoHand) {
                ctx.getState().setGlobalMark("b2p3:adNextSelf:" + o.getSeatId(), 1);
            }
        }
    }

    /** 1470 应势：出牌阶段开始展示手牌选酬，另一角色无视距离次数对酬出杀并结算给牌。 */
    public static final class YingShiSkill extends BaseGeneralSkill {
        public YingShiSkill() {
            super(1470, "应势", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY && cur != null
                    && cur.getSeatId() == o.getSeatId() && !o.getHand().isEmpty()
                    && B2P03Support.others(ctx.getState(), o, false).size() >= 2
                    && ctx.getState().getGlobalMark("tm:b2YsDone:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            ctx.getState().setGlobalMark("tm:b2YsDone:" + o.getSeatId(), 1);
            if (!B2P02Support.confirm(e, o, o, "b2p3_yingshi", o.getHand().get(0))) {
                return;
            }
            List<Card> show = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_ys_show",
                    new ArrayList<>(o.getHand()), 1, 1);
            if (show.isEmpty()) {
                return;
            }
            Card reward = show.get(0);
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            List<Integer> as = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_ys_a", others, 1, 1, true);
            if (as.isEmpty()) {
                return;
            }
            Player a = ctx.getState().getSeatById(as.get(0));
            List<Player> bCands = new ArrayList<>();
            for (Player p : others) {
                if (p.getSeatId() != a.getSeatId()) {
                    bCands.add(p);
                }
            }
            Player b = B2P03Support.targetOrChoose(ctx, bCands, "b2p3_ys_b", false);
            if (b == null || a == null || b.isDead() || a.isDead()) {
                return;
            }
            int hpBefore = a.getHp();
            boolean used = e.playSkillVirtualSha(b, a, "normal", "yingshi");
            if (used) {
                if (o.getHand().contains(reward)) {
                    B2P02Support.gainCardFrom(e, b, o, reward, "yingshi_reward");
                }
                if (a.getHp() < hpBefore || a.isDead()) {
                    List<Card> matched = new ArrayList<>();
                    for (Card c : e.getState().getDrawPile().peekTopCards(e.getState().getDrawPile().size())) {
                        if (c.getEffectiveSuit() == reward.getEffectiveSuit()
                                && c.getNumber() == reward.getNumber()) {
                            matched.add(c);
                        }
                    }
                    List<Card> got = new ArrayList<>();
                    for (Card c : matched) {
                        if (e.getState().getDrawPile().removeCard(c)) {
                            c.clearConvertView();
                            b.getHand().add(c);
                            got.add(c);
                        }
                    }
                    if (!got.isEmpty()) {
                        e.getSkillEngine().notifyCardGained(b, got, "yingshi_suit_num", o);
                    }
                }
            }
        }
    }
}
