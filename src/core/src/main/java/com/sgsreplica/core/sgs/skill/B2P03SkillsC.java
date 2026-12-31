package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.rule.TrickRules;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** B2-P03 技能组 C（cid 929–936）：竭忠/龙吟/窃听/献州/慎行/秉壹/权计/自立/排异/贞烈/秘计/纵玄/直言/樵拾/燕语/矫诏/殚心。 */
public final class B2P03SkillsC {
    private B2P03SkillsC() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    /** 1441 竭忠：限定，出牌阶段开始时（或主动触发）将手牌摸至体力上限。 */
    public static final class JieZhongSkill extends BaseGeneralSkill {
        public JieZhongSkill() {
            super(1441, "竭忠", EnumSet.of(SkillTag.LIMITED, SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.ACTIVE_SKILL);
        }

        private boolean usable(SkillContext ctx, Player o) {
            return o.getHand().size() < o.getMaxHp()
                    && !B2P03Support.limitedUsed(ctx.getState(), o.getSeatId(), 1441)
                    && (ctx.getSkillState() == null || !ctx.getSkillState().isLimitedUsed());
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!aliveOwner(ctx) || cur == null || cur.getSeatId() != o.getSeatId()
                    || ctx.getState().getPhase() != Phase.PLAY) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PLAY && usable(ctx, o);
            }
            return "sn_b2p2_jiezhong".equals(ctx.getPurpose()) && usable(ctx, o);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p3_jiezhong", anchorCard(ctx, o))) {
                return;
            }
            B2P03Support.markLimitedUsed(ctx, o, 1441);
            int n = o.getMaxHp() - o.getHand().size();
            if (n > 0) {
                e.drawCards(o, n);
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1442 龙吟：角色出牌阶段用杀时可弃1令此杀不计次数，红杀你摸1；同点数重置竭忠。 */
    public static final class LongYinSkill extends BaseGeneralSkill {
        public LongYinSkill() {
            super(1442, "龙吟", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getActor() != null && cur != null && cur.getSeatId() == ctx.getActor().getSeatId()
                    && ctx.getState().getPhase() == Phase.PLAY && !e(ctx).cardsInHandAndEquip(o).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player user = ctx.getActor();
            if (!B2P02Support.confirm(e, o, user, "b2p3_longyin", ctx.getCard())) {
                return;
            }
            List<Card> pool = e.cardsInHandAndEquip(o);
            List<Card> pay = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_ly_cost", pool, 1, 1);
            if (pay.isEmpty()) {
                return;
            }
            int point = pay.get(0).getNumber();
            if (e.discardPlayerCard(o, pay.get(0), "longyin_cost")) {
                YinLeiSupport.addExtraShaLimit(ctx.getState(), user.getSeatId(), 1);
                if (ctx.getCard().isRed()) {
                    e.drawCards(o, 1);
                }
                if (point == ctx.getCard().getNumber()) {
                    B2P03Support.clearLimitedUsed(e, o, 1441);
                }
            }
        }
    }

    /** 1443 窃听：他人回合结束未造成伤害可拿其一件装备；未对其他用牌你摸1。 */
    public static final class QieTingSkill extends BaseGeneralSkill {
        public QieTingSkill() {
            super(1443, "窃听", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_END, TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSource() != null && ctx.getState().getCurrentPlayer() != null
                        && d.getSource().getSeatId() == ctx.getState().getCurrentPlayer().getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                Player cur = ctx.getState().getCurrentPlayer();
                if (ctx.getActor() == null || cur == null
                        || ctx.getActor().getSeatId() != cur.getSeatId()) {
                    return false;
                }
                for (Integer sid : ctx.getTargetSeatIds()) {
                    if (sid != null && sid != cur.getSeatId()) {
                        return true;
                    }
                }
                return false;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (cur == null || cur.getSeatId() == o.getSeatId() || cur.isDead()) {
                return false;
            }
            boolean noDmg = ctx.getState().getGlobalMark("tm:b2QtDmg:" + cur.getSeatId()) == 0;
            boolean noOther = ctx.getState().getGlobalMark("tm:b2QtOther:" + cur.getSeatId()) == 0;
            return (noDmg && hasMovableEquip(ctx, cur)) || noOther;
        }

        private boolean hasMovableEquip(SkillContext ctx, Player p) {
            Player o = ownerOf(ctx);
            for (Map.Entry<EquipSlot, Equipment> en : p.getEquipmentSlots().entrySet()) {
                EquipSlot slot = en.getKey();
                if (!o.isEquipSlotAbolished(slot) && o.getEquipment(slot).isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                ctx.getState().setGlobalMark("tm:b2QtDmg:" + ctx.getState().getCurrentPlayer().getSeatId(), 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                ctx.getState().setGlobalMark("tm:b2QtOther:" + ctx.getState().getCurrentPlayer().getSeatId(), 1);
                return;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (ctx.getState().getGlobalMark("tm:b2QtDmg:" + cur.getSeatId()) == 0
                    && hasMovableEquip(ctx, cur)
                    && B2P02Support.confirm(e, o, cur, "b2p3_qieting_equip", anchorCard(ctx, o))) {
                for (EquipSlot slot : EquipSlot.values()) {
                    var eq = cur.getEquipment(slot);
                    if (eq.isPresent() && !o.isEquipSlotAbolished(slot) && o.getEquipment(slot).isEmpty()) {
                        if (e.moveEquipmentCard(cur, o, eq.get().getCard(), "qieting_move")) {
                            break;
                        }
                    }
                }
            }
            if (ctx.getState().getGlobalMark("tm:b2QtOther:" + cur.getSeatId()) == 0) {
                e.drawCards(o, 1);
            }
        }
    }

    /** 1444 献州：限定将装备区全部牌交给其他角色，回 X 体力并对其攻击范围至多 X 角色各伤1。 */
    public static final class XianZhouSkill extends BaseGeneralSkill {
        public XianZhouSkill() {
            super(1444, "献州", EnumSet.of(SkillTag.ACTIVE, SkillTag.LIMITED), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_xianzhou".equals(ctx.getPurpose())
                    && !B2P03Support.limitedUsed(ctx.getState(), o.getSeatId(), 1444)
                    && (ctx.getSkillState() == null || !ctx.getSkillState().isLimitedUsed())
                    && o.getEquipmentCount() > 0 && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player t = B2P03Support.targetOrChoose(ctx, B2P03Support.others(ctx.getState(), o, false),
                    "b2p3_xz_target", true);
            if (t == null) {
                return;
            }
            List<Card> given = B2P03Support.moveAllEquipsToHand(e, o, t, "xianzhou_give");
            if (given.isEmpty()) {
                return;
            }
            B2P03Support.markLimitedUsed(ctx, o, 1444);
            int x = given.size();
            e.recoverHp(o, o, x, "xianzhou_heal");
            List<Player> victims = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && DistanceRules.isInAttackRange(ctx.getState(), t, p, true)) {
                    victims.add(p);
                }
            }
            List<Integer> sids = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_xz_dmg",
                    victims, 0, Math.min(x, victims.size()), true);
            for (Integer sid : sids) {
                Player p = ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead()) {
                    e.dealDamage(p, o, 1);
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1445 慎行：出牌阶段弃 X 牌摸1（X=此前本阶段发动次数且最多2）。 */
    public static final class ShenXingSkill extends BaseGeneralSkill {
        public ShenXingSkill() {
            super(1445, "慎行", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PLAY;
            }
            if (!isOwnPlayPhase(ctx, o) || !"sn_b2p2_shenxing".equals(ctx.getPurpose())) {
                return false;
            }
            int x = Math.min(2, ctx.getState().getGlobalMark("tm:b2SxCnt:" + o.getSeatId()));
            return e(ctx).cardsInHandAndEquip(o).size() >= x;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (ctx.getPhase() == Phase.PLAY) {
                    ctx.getState().removeGlobalMark("tm:b2SxCnt:" + o.getSeatId());
                }
                return;
            }
            GameEngine e = e(ctx);
            int x = Math.min(2, ctx.getState().getGlobalMark("tm:b2SxCnt:" + o.getSeatId()));
            List<Card> pool = e.cardsInHandAndEquip(o);
            List<Card> drop = x == 0 ? List.of() : B2P03Support.activeMaterials(ctx, pool, x, x, "b2p3_sx_drop");
            if (x > 0 && drop.size() < x) {
                return;
            }
            for (Card c : drop) {
                e.discardPlayerCard(o, c, "shenxing_drop");
            }
            ctx.getState().addGlobalMark("tm:b2SxCnt:" + o.getSeatId(), 1);
            e.drawCards(o, 1);
            ctx.setFlag("handled", true);
        }
    }

    /** 1446 秉壹：结束阶段展示手牌同色则令至多等量名角色摸1；点数也同你摸1。 */
    public static final class BingYiSkill extends BaseGeneralSkill {
        public BingYiSkill() {
            super(1446, "秉壹", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && cur != null
                    && cur.getSeatId() == o.getSeatId() && !o.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p3_bingyi", o.getHand().get(0))) {
                return;
            }
            List<Card> hand = new ArrayList<>(o.getHand());
            boolean allRed = hand.stream().allMatch(Card::isRed);
            boolean allBlack = hand.stream().allMatch(Card::isBlack);
            e(ctx).getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                    com.sgsreplica.core.sgs.event.EventType.CARD_PLAY, o.getSeatId(), 0,
                    hand.get(0), hand.size(), Map.of("skill", "bingyi_show")));
            if (!allRed && !allBlack) {
                return;
            }
            List<Player> alive = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    alive.add(p);
                }
            }
            int cap = Math.min(hand.size(), alive.size());
            List<Integer> sids = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_by_seats",
                    alive, cap, cap, false);
            for (Integer sid : sids) {
                Player p = ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead()) {
                    e.drawCards(p, 1);
                }
            }
            boolean samePoint = hand.stream().allMatch(c -> c.getNumber() == hand.get(0).getNumber());
            if (samePoint) {
                e.drawCards(o, 1);
            }
        }
    }

    /** 1447 权计：牌被他人获得或受伤后摸1并置一牌为权，手牌上限+X（权数）。 */
    public static final class QuanJiSkill extends BaseGeneralSkill {
        public QuanJiSkill() {
            super(1447, "权计", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_LOST, TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getDamage() != null && ctx.getDamage().getVictim() != null
                        && ctx.getDamage().getVictim().getSeatId() == o.getSeatId();
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getBoolean("causedByOther") && ctx.getNumeric("bySeatId", -1) > 0
                    && ctx.getNumeric("bySeatId", -1) != o.getSeatId() && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("handLimit", o.getOutsideCardsForSkill(1447).size());
                return;
            }
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p3_quanji", anchorCard(ctx, o))) {
                return;
            }
            addOneQuan(ctx, o, e);
        }

        static void addOneQuan(SkillContext ctx, Player o, GameEngine e) {
            e.drawCards(o, 1);
            if (!o.getHand().isEmpty()) {
                List<Card> one = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_qj_put",
                        new ArrayList<>(o.getHand()), 1, 1);
                if (!one.isEmpty() && e.putCardOutside(o, 1447, one.get(0), "quanji_put")) {
                    e.getSkillEngine().notifyCardLost(o, List.of(one.get(0)), "quanji_put");
                }
            }
        }
    }

    /** 1448 自立：觉醒技准备阶段权≥3回1摸2减上限得排异。 */
    public static final class ZiLiSkill extends BaseGeneralSkill {
        public ZiLiSkill() {
            super(1448, "自立", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            boolean awake = ctx.getSkillState() != null && ctx.getSkillState().isAwakened();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE && cur != null
                    && cur.getSeatId() == o.getSeatId() && !awake
                    && ctx.getState().getGlobalMark("b2p3:awk1448:" + o.getSeatId()) == 0
                    && o.getOutsideCardsForSkill(1447).size() >= 3;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setAwakened(true);
            }
            ctx.getState().setGlobalMark("b2p3:awk1448:" + o.getSeatId(), 1);
            e.recoverHp(o, o, 1, "zili_heal");
            e.drawCards(o, 2);
            o.setMaxHp(Math.max(1, o.getMaxHp() - 1));
            if (o.getHp() > o.getMaxHp()) {
                o.setHp(o.getMaxHp());
            }
            if (!o.getActiveGeneralSkillIds().contains(1449)) {
                e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 1449);
            }
        }
    }

    /** 1449 排异（6.3.7 后）：移去一权，两项每出牌阶段各限一次：1 角色摸X或至多X角色伤1。 */
    public static final class PaiYiSkill extends BaseGeneralSkill {
        public PaiYiSkill() {
            super(1449, "排异", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ctx.getPhase() == Phase.PLAY;
            }
            if (!isOwnPlayPhase(ctx, o) || !"sn_b2p2_paiyi".equals(ctx.getPurpose())
                    || o.getOutsideCardsForSkill(1447).isEmpty()) {
                return false;
            }
            boolean o1 = ctx.getState().getGlobalMark("tm:b2PyO1:" + o.getSeatId()) == 0;
            boolean o2 = ctx.getState().getGlobalMark("tm:b2PyO2:" + o.getSeatId()) == 0;
            return o1 || o2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (ctx.getPhase() == Phase.PLAY) {
                    ctx.getState().removeGlobalMark("tm:b2PyO1:" + o.getSeatId());
                    ctx.getState().removeGlobalMark("tm:b2PyO2:" + o.getSeatId());
                }
                return;
            }
            List<Card> quan = o.getOutsideCardsForSkill(1447);
            if (quan.isEmpty()) {
                return;
            }
            List<Card> rm = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_py_rm", quan, 1, 1);
            if (rm.isEmpty() || !e.discardOutsideCard(o, 1447, rm.get(0), "paiyi_remove")) {
                return;
            }
            int x = Math.max(1, o.getOutsideCardsForSkill(1447).size());
            boolean can1 = ctx.getState().getGlobalMark("tm:b2PyO1:" + o.getSeatId()) == 0;
            List<String> opts = new ArrayList<>();
            if (can1) {
                opts.add("draw");
            }
            opts.add("hurt");
            String sel = B2P02Support.opt(e, o.getSeatId(), "b2p3_py_opt", opts, anchorCard(ctx, o));
            if ("draw".equals(sel) && can1) {
                ctx.getState().setGlobalMark("tm:b2PyO1:" + o.getSeatId(), 1);
                List<Player> alive = new ArrayList<>();
                for (Player p : ctx.getState().getSeats()) {
                    if (!p.isDead()) {
                        alive.add(p);
                    }
                }
                Player t = B2P03Support.targetOrChoose(ctx, alive, "b2p3_py_draw_t", false);
                if (t != null) {
                    e.drawCards(t, x);
                }
            } else {
                ctx.getState().setGlobalMark("tm:b2PyO2:" + o.getSeatId(), 1);
                List<Player> others = B2P03Support.others(ctx.getState(), o, false);
                List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_py_hurt_t",
                        others, 1, Math.min(x, others.size()), true);
                for (Integer sid : ts) {
                    Player t = ctx.getState().getSeatById(sid);
                    if (t != null && !t.isDead()) {
                        e.dealDamage(t, o, 1);
                    }
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 471 贞烈：成他人杀/普通锦囊目标后可失血1令此牌对你无效并弃其一牌。 */
    public static final class ZhenLieSkill extends BaseGeneralSkill {
        public ZhenLieSkill() {
            super(471, "贞烈", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == o.getSeatId() && ctx.getActor() != null
                    && ctx.getActor().getSeatId() != o.getSeatId() && ctx.getCard() != null
                    && (ctx.getCard().isSha()
                            || (ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick()))
                    && !e(ctx).cardsInHandAndEquip(ctx.getActor()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player src = ctx.getActor();
            if (!B2P02Support.confirm(e(ctx), o, src, "b2p3_zhenlie", anchorCard(ctx, o))) {
                return;
            }
            ctx.setFlag("targetIneffective", true);
            e(ctx).loseHp(o, 1, "zhenlie_cost");
            if (!src.isDead()) {
                List<Card> one = B2P02Support.chooseAnyCards(e(ctx), o.getSeatId(), "b2p3_zl_discard",
                        e(ctx).cardsInHandAndEquip(src), 0, 1);
                if (!one.isEmpty()) {
                    B2P02Support.discardAnyOf(e(ctx), src, one.get(0), "zhenlie_discard");
                }
            }
        }
    }

    /** 472 秘计：结束阶段已受伤摸 X（损失体力），可将等量手牌交给其他角色。 */
    public static final class MiJiSkill extends BaseGeneralSkill {
        public MiJiSkill() {
            super(472, "秘计", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && cur != null
                    && cur.getSeatId() == o.getSeatId() && o.getHp() < o.getMaxHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p3_miji_draw", anchorCard(ctx, o))) {
                return;
            }
            int x = B2P03Support.lostHp(o);
            e.drawCards(o, x);
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            if (others.isEmpty() || o.getHand().isEmpty()) {
                return;
            }
            if (!B2P02Support.confirm(e, o, others.get(0), "b2p3_miji_give", o.getHand().get(0))) {
                return;
            }
            int maxGive = Math.min(x, o.getHand().size());
            List<Card> give = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_miji_cards",
                    new ArrayList<>(o.getHand()), 1, Math.max(1, maxGive));
            Map<Integer, List<Integer>> bySeat = new HashMap<>();
            for (int i = 0; i < give.size(); i++) {
                int targetSeat = others.get(i % others.size()).getSeatId();
                bySeat.computeIfAbsent(targetSeat, k -> new ArrayList<>()).add(give.get(i).getUid());
            }
            e.giveCards(o, bySeat, "miji_give");
        }
    }

    /** 1450 纵玄：自己的牌因弃置入弃牌堆且含锦囊，可令一名他人得一张锦囊，其余任意张置牌堆顶。 */
    public static final class ZongXuanSkill extends BaseGeneralSkill {
        public ZongXuanSkill() {
            super(1450, "纵玄", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_LOST);
        }

        private List<Card> inDiscard(SkillContext ctx) {
            List<Card> out = new ArrayList<>();
            for (Card c : ctx.getCards()) {
                if (ctx.getState().getDiscardPile().contains(c)
                        && out.stream().noneMatch(x -> x.getUid() == c.getUid())) {
                    out.add(c);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != o.getSeatId()) {
                return false;
            }
            for (Card c : inDiscard(ctx)) {
                if (c.isTrick()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            if (others.isEmpty()) {
                return;
            }
            List<Card> tricks = new ArrayList<>();
            for (Card c : inDiscard(ctx)) {
                if (c.isTrick()) {
                    tricks.add(c);
                }
            }
            if (tricks.isEmpty()
                    || !B2P02Support.confirm(e, o, others.get(0), "b2p3_zongxuan", tricks.get(0))) {
                return;
            }
            Player receiver = B2P03Support.targetOrChoose(ctx, others, "b2p3_zx_to", false);
            List<Card> give = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_zx_give", tricks, 1, 1);
            if (receiver != null && !give.isEmpty() && ctx.getState().getDiscardPile().remove(give.get(0))) {
                Card g = give.get(0);
                g.clearConvertView();
                receiver.getHand().add(g);
                e.getSkillEngine().notifyCardGained(receiver, List.of(g), "zongxuan_give", o);
            }
            List<Card> rest = inDiscard(ctx);
            if (!rest.isEmpty()) {
                List<Card> topPick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_zx_top",
                        rest, 0, rest.size());
                for (int i = topPick.size() - 1; i >= 0; i--) {
                    e.putCardToDrawPileTop(topPick.get(i), o, "zongxuan_top");
                }
            }
        }
    }

    /** 1451 直言：结束阶段令一名角色摸1展示；基本牌你摸1，装备牌其使用并回1。 */
    public static final class ZhiYanSkill extends BaseGeneralSkill {
        public ZhiYanSkill() {
            super(1451, "直言", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && cur != null
                    && cur.getSeatId() == o.getSeatId();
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
            Player t = B2P03Support.targetOrChoose(ctx, alive, "b2p3_zhiyan_t", false);
            if (t == null || !B2P02Support.confirm(e, o, t, "b2p3_zhiyan", anchorCard(ctx, o))) {
                return;
            }
            List<Card> got = e.drawCards(t, 1);
            if (got.isEmpty()) {
                return;
            }
            Card c = got.get(0);
            e(ctx).getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                    com.sgsreplica.core.sgs.event.EventType.CARD_PLAY, t.getSeatId(), 0, c, 1,
                    Map.of("skill", "zhiyan_show")));
            boolean basic = !c.isTrick() && c.equipSlotOrNull() == null;
            if (basic) {
                e.drawCards(o, 1);
            } else if (c.equipSlotOrNull() != null) {
                EquipSlot slot = c.equipSlotOrNull();
                if (!t.isEquipSlotAbolished(slot) && t.getHand().remove(c)) {
                    t.unequip(slot).ifPresent(oldEq -> {
                        if (!ctx.getState().getDiscardPile().contains(oldEq.getCard())) {
                            ctx.getState().getDiscardPile().add(oldEq.getCard());
                        }
                    });
                    t.equip(TrickRules.toEquipment(c));
                    e.getSkillEngine().syncEquipmentSkills();
                    e.recoverHp(t, o, 1, "zhiyan_heal");
                }
            }
        }
    }

    /** 1452 樵拾：他人结束阶段若其手牌数等于你可各摸1，同花色可重复流程（有界循环防死循环）。 */
    public static final class QiaoShiSkill extends BaseGeneralSkill {
        public QiaoShiSkill() {
            super(1452, "樵拾", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && cur != null
                    && cur.getSeatId() != o.getSeatId() && !cur.isDead()
                    && cur.getHand().size() == o.getHand().size();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, ctx.getState().getCurrentPlayer(), "b2p3_qiaoshi",
                    anchorCard(ctx, o))) {
                return;
            }
            for (int iter = 0; iter < 16; iter++) {
                Player cur = ctx.getState().getCurrentPlayer();
                if (cur == null || cur.isDead() || o.isDead()
                        || cur.getHand().size() != o.getHand().size()) {
                    break;
                }
                List<Card> a = e.drawCards(cur, 1);
                List<Card> b = e.drawCards(o, 1);
                boolean same = !a.isEmpty() && !b.isEmpty()
                        && a.get(0).getEffectiveSuit() == b.get(0).getEffectiveSuit();
                if (!same || !B2P02Support.confirm(e, o, cur, "b2p3_qiaoshi_next", anchorCard(ctx, o))) {
                    break;
                }
            }
        }
    }

    /** 1453 燕语：出牌阶段可重铸杀；出牌阶段结束令一名男性摸 X（重铸数至多3）。 */
    public static final class YanYuSkill extends BaseGeneralSkill {
        public YanYuSkill() {
            super(1453, "燕语", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return isOwnPlayPhase(ctx, o) && "sn_b2p2_yanyuRecast".equals(ctx.getPurpose())
                        && o.getHand().stream().anyMatch(Card::isSha);
            }
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY && cur != null
                    && cur.getSeatId() == o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2YyCnt:" + o.getSeatId()) > 0
                    && hasMale(ctx);
        }

        private boolean hasMale(SkillContext ctx) {
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getGender() == 1) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                List<Card> shas = new ArrayList<>();
                for (Card c : o.getHand()) {
                    if (c.isSha()) {
                        shas.add(c);
                    }
                }
                List<Card> pick = B2P03Support.activeMaterials(ctx, shas, 1, 1, "b2p3_yy_sha");
                if (!pick.isEmpty() && B2P03Support.recastAnyHandCard(e, o, pick.get(0), "yanyu")) {
                    ctx.getState().addGlobalMark("tm:b2YyCnt:" + o.getSeatId(), 1);
                    ctx.setFlag("handled", true);
                }
                return;
            }
            List<Player> males = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getGender() == 1) {
                    males.add(p);
                }
            }
            Player t = B2P03Support.targetOrChoose(ctx, males, "b2p3_yy_male", false);
            int n = Math.min(3, ctx.getState().getGlobalMark("tm:b2YyCnt:" + o.getSeatId()));
            ctx.getState().removeGlobalMark("tm:b2YyCnt:" + o.getSeatId());
            if (t != null && n > 0 && B2P02Support.confirm(e, o, t, "b2p3_yy_draw", anchorCard(ctx, o))) {
                e.drawCards(t, n);
            }
        }
    }

    /** 1454 矫诏：展示手牌声明基本/普通锦囊并本回合可使用；支持两级 DescModify。 */
    public static final class JiaoZhaoSkill extends BaseGeneralSkill {
        public JiaoZhaoSkill() {
            super(1454, "矫诏", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, o) || !"sn_b2p2_jiaozhao".equals(ctx.getPurpose())
                    || o.getHand().isEmpty()) {
                return false;
            }
            int level = ctx.getState().getGlobalMark("b2p3:jzLevel:" + o.getSeatId());
            if (level < 2) {
                return ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1454") == 0;
            }
            return hasUnusedType(ctx, o);
        }

        private boolean hasUnusedType(SkillContext ctx, Player o) {
            for (int sp : new int[]{Card.SPELL_SHA, Card.SPELL_JUEDOU, Card.SPELL_GUOHE,
                    Card.SPELL_TAO, Card.SPELL_WUZHONG}) {
                if (ctx.getState().getGlobalMark("tm:b2JzType:" + o.getSeatId() + ":" + sp) == 0) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int level = ctx.getState().getGlobalMark("b2p3:jzLevel:" + o.getSeatId());
            List<Card> one = B2P03Support.activeMaterials(ctx,
                    new ArrayList<>(o.getHand()), 1, 1, "b2p3_jz_show");
            if (one.isEmpty()) {
                return;
            }
            int declarer = o.getSeatId();
            if (level == 0) {
                Player nearest = nearestOther(ctx, o);
                if (nearest != null) {
                    declarer = nearest.getSeatId();
                }
            }
            List<String> types = new ArrayList<>(List.of("sha", "juedou", "guohe", "wuzhong", "tao"));
            String sel = B2P02Support.opt(e, declarer, "b2p3_jz_declare", types, one.get(0));
            int sp;
            String name;
            boolean selfTarget;
            switch (sel) {
                case "juedou" -> { sp = Card.SPELL_JUEDOU; name = "决斗"; selfTarget = false; }
                case "guohe" -> { sp = Card.SPELL_GUOHE; name = "过河拆桥"; selfTarget = false; }
                case "wuzhong" -> { sp = Card.SPELL_WUZHONG; name = "无中生有"; selfTarget = true; }
                case "tao" -> { sp = Card.SPELL_TAO; name = "桃"; selfTarget = true; }
                default -> { sp = Card.SPELL_SHA; name = "杀"; selfTarget = false; }
            }
            if (level >= 2) {
                if (ctx.getState().getGlobalMark("tm:b2JzType:" + o.getSeatId() + ":" + sp) > 0) {
                    return;
                }
                ctx.getState().setGlobalMark("tm:b2JzType:" + o.getSeatId() + ":" + sp, 1);
            } else {
                B2P03Support.tryOncePerTurn(ctx.getState(), o, 1454);
            }
            List<Player> tcands = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    if (selfTarget ? p.getSeatId() == o.getSeatId() : p.getSeatId() != o.getSeatId()) {
                        tcands.add(p);
                    }
                }
            }
            Player t = B2P03Support.targetOrChoose(ctx, tcands, "b2p3_jz_target", true);
            if (t != null) {
                e.playSkillMaterialsCard(o, one, sp, name, "normal", List.of(t.getSeatId()), "jiaozhao");
            }
            ctx.setFlag("handled", true);
        }

        private Player nearestOther(SkillContext ctx, Player o) {
            Player best = null;
            int bd = Integer.MAX_VALUE;
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != o.getSeatId()) {
                    int d = DistanceRules.getDistance(ctx.getState(), o, p);
                    if (d < bd) {
                        bd = d;
                        best = p;
                    }
                }
            }
            return best;
        }
    }

    /** 1455 殚心：受伤后摸1并修改矫诏（最多升两级 DescModify）。 */
    public static final class DanXinSkill extends BaseGeneralSkill {
        public DanXinSkill() {
            super(1455, "殚心", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == o.getSeatId()
                    && ctx.getState().getGlobalMark("b2p3:jzLevel:" + o.getSeatId()) < 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (B2P02Support.confirm(e, o, o, "b2p3_danxin", anchorCard(ctx, o))) {
                e.drawCards(o, 1);
                int lv = Math.min(2, ctx.getState().getGlobalMark("b2p3:jzLevel:" + o.getSeatId()) + 1);
                ctx.getState().setGlobalMark("b2p3:jzLevel:" + o.getSeatId(), lv);
            }
        }
    }
}
