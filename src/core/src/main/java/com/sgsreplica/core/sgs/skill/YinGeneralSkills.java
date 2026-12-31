package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.askAction;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.isBasicCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.askYes;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.discardOneOwnedCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.discardOwnedCards;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.otherAlive;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickCards;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickMultiSeats;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickSeat;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.transferOneCard;

/** B1-2b 阴包 8 将 18 个 SpellId 技能实现（严颜/王平/陆绩/孙亮/王基/蒯良蒯越/许攸/卢植）。 */
final class YinGeneralSkills {
    static final String JU_MARK = "ju";

    private YinGeneralSkills() {
    }

    /** 严颜：拒战(141) 转换技，阳被杀指定后各摸1禁对方本回合对你用牌，阴杀指定后拿牌禁你本回合对其用牌。 */
    static final class JuZhanSkill extends BaseGeneralSkill {
        JuZhanSkill() {
            super(141, "拒战", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null || !ctx.getCard().isSha()
                    || ctx.getActor() == null || ctx.getTarget() == null) {
                return false;
            }
            boolean yang = ConversionStateMachine.isYang(ctx.getState(), owner.getSeatId(), 141);
            return yang ? ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getActor().getSeatId() != owner.getSeatId()
                    : ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            boolean yang = ConversionStateMachine.isYang(ctx.getState(), owner.getSeatId(), 141);
            if (!askYes(e, owner, "yl_juzhan_" + (yang ? "yang" : "yin"), ctx.getActor(), false)) {
                return;
            }
            if (yang) {
                Player attacker = ctx.getActor();
                e.drawCards(owner, 1);
                e.drawCards(attacker, 1);
                YinLeiSupport.markUseBan(ctx.getState(), attacker.getSeatId(), owner.getSeatId());
            } else {
                Player target = ctx.getTarget();
                List<Card> pool = new ArrayList<>(e.cardsInHandAndEquip(target));
                pool.sort(java.util.Comparator.comparingInt(Card::getUid));
                Card taken = pickCard(e, owner, "yl_juzhan_take", pool, false);
                if (taken != null && transferOneCard(e, target, owner, taken, "ju_zhan")) {
                    YinLeiSupport.markUseBan(ctx.getState(), owner.getSeatId(), target.getSeatId());
                } else {
                    return;
                }
            }
            ConversionStateMachine.flip(ctx.getState(), owner.getSeatId(), 141);
            ctx.setFlag("handled", true);
        }
    }

    /** 王平：飞军(142) 出牌阶段限1弃1牌令手牌多者交牌或装备多者弃装备。 */
    static final class FeiJunSkill extends BaseGeneralSkill {
        FeiJunSkill() {
            super(142, "飞军", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "yl_feijun".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":142") == 0
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (!YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 142)) {
                return;
            }
            List<Card> costPool = new ArrayList<>(e.cardsInHandAndEquip(owner));
            costPool.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card cost = pickCard(e, owner, "yl_feijun_cost", costPool, false);
            if (cost == null || !discardOneOwnedCard(e, owner, cost, "fei_jun")) {
                return;
            }
            String mode = askAction(e, owner, "yl_feijun_opt", "take_hand");
            List<Player> pool = new ArrayList<>();
            for (Player p : otherAlive(e, owner)) {
                if ("strip_equip".equals(mode) ? p.getEquipmentCount() > owner.getEquipmentCount()
                        : p.getHand().size() > owner.getHand().size()) {
                    pool.add(p);
                }
            }
            if (pool.isEmpty()) {
                String alt = "strip_equip".equals(mode) ? "take_hand" : "strip_equip";
                mode = alt;
                for (Player p : otherAlive(e, owner)) {
                    if ("strip_equip".equals(mode) ? p.getEquipmentCount() > owner.getEquipmentCount()
                            : p.getHand().size() > owner.getHand().size()) {
                        pool.add(p);
                    }
                }
            }
            if (pool.isEmpty()) {
                return;
            }
            Player target = pickSeat(e, owner, "ls_seat:feijun", pool, false);
            if (target == null) {
                return;
            }
            if ("strip_equip".equals(mode)) {
                List<Card> equips = new ArrayList<>();
                for (EquipSlot slot : EquipSlot.values()) {
                    target.getEquipment(slot).ifPresent(eq -> equips.add(eq.getCard()));
                }
                equips.sort(java.util.Comparator.comparingInt(Card::getUid));
                Card eq = pickCard(e, owner, "yl_feijun_strip", equips, false);
                if (eq == null) {
                    return;
                }
                EquipSlot slot = slotOf(target, eq);
                if (slot == null) {
                    return;
                }
                e.removeEquipment(target, slot, "fei_jun", EquipDest.DISCARD, null);
            } else {
                List<Card> hand = new ArrayList<>(target.getHand());
                hand.sort(java.util.Comparator.comparingInt(Card::getUid));
                Card taken = pickCard(e, owner, "yl_feijun_take", hand, false);
                if (taken == null || !transferOneCard(e, target, owner, taken, "fei_jun")) {
                    return;
                }
            }
            ctx.setNumeric("feijunTargetSeat", target.getSeatId());
            ctx.setFlag("handled", true);
        }
    }

    private static EquipSlot slotOf(Player p, Card card) {
        for (EquipSlot slot : EquipSlot.values()) {
            if (p.getEquipment(slot).map(eq -> eq.getCard().getUid() == card.getUid()).orElse(false)) {
                return slot;
            }
        }
        return null;
    }

    /** 王平：兵略(143) 锁定技，飞军目标与本局历史均不同则摸2。 */
    static final class BingLveSkill extends BaseGeneralSkill {
        BingLveSkill() {
            super(143, "兵略", EnumSet.of(SkillTag.LOCKED), 30, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getNumeric("feijunTargetSeat", -1) >= 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            int targetSeat = ctx.getNumeric("feijunTargetSeat", -1);
            String key = owner.getSeatId() + ":" + targetSeat;
            if (ctx.getState().getGlobalMark("blh:" + key) > 0) {
                return;
            }
            ctx.getState().setGlobalMark("blh:" + key, 1);
            ctx.getEngine().drawCards(owner, 2);
        }
    }

    /** 陆绩：怀橘(144) 锁定技，开局3橘，有橘者防伤并移1橘、摸牌阶段多摸1。 */
    static final class HuaiJuSkill extends BaseGeneralSkill implements AttachAwareSkill {
        HuaiJuSkill() {
            super(144, "怀橘", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.DRAW_BUFFER);
        }

        @Override
        public void onAttach(SkillEngine se, int ownerSeatId) {
            Player p = se.gameEngine().getState().getSeatById(ownerSeatId);
            if (p != null && !p.isDead() && p.getMark(JU_MARK) == 0 && p.getMark("ju_init") == 0) {
                p.setMark("ju_init", 1);
                p.addMark(JU_MARK, 3);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player holder = ctx.getTiming() == TriggerTiming.DRAW_BUFFER ? ctx.getActor() : ctx.getTarget();
            return aliveOwner(ctx) && holder != null && !holder.isDead() && holder.getMark(JU_MARK) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player holder = ctx.getTiming() == TriggerTiming.DRAW_BUFFER ? ctx.getActor() : ctx.getTarget();
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                if (ctx.getState().getPhase() == Phase.DRAW
                        && ctx.getState().getCurrentPlayer() != null
                        && ctx.getState().getCurrentPlayer().getSeatId() == holder.getSeatId()) {
                    ctx.addNumeric("count", 1);
                }
            } else {
                ctx.getDamage().prevent();
                holder.addMark(JU_MARK, -1);
                ctx.setFlag("cancelled", true);
            }
        }
    }

    /** 陆绩：遗礼(145) 出牌阶段开始时失1体力或移1橘令他人得1橘。 */
    static final class YiLiSkill extends BaseGeneralSkill {
        YiLiSkill() {
            super(145, "遗礼", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId()
                    && (owner.getHp() > 1 || owner.getMark(JU_MARK) > 0);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (!askYes(e, owner, "yl_yili", owner, false)) {
                return;
            }
            List<Player> pool = otherAlive(e, owner);
            if (pool.isEmpty()) {
                return;
            }
            String mode = askAction(e, owner, "yl_yili_opt", owner.getMark(JU_MARK) > 0 ? "ju" : "hp");
            if ("ju".equals(mode) && owner.getMark(JU_MARK) > 0) {
                owner.addMark(JU_MARK, -1);
            } else {
                e.loseHp(owner, 1, "yi_li");
                if (owner.isDead()) {
                    return;
                }
            }
            Player target = pickSeat(e, owner, "ls_seat:yili", pool, false);
            if (target != null) {
                target.addMark(JU_MARK, 1);
                ctx.setFlag("handled", true);
            }
        }
    }

    /** 陆绩：整论(146) 无橘时可跳过摸牌阶段获得1橘。 */
    static final class ZhengLunSkill extends BaseGeneralSkill {
        ZhengLunSkill() {
            super(146, "整论", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DRAW_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId() && owner.getMark(JU_MARK) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!askYes(ctx.getEngine(), owner, "yl_zhenglun", owner, false)) {
                return;
            }
            ctx.setFlag("skipDraw", true);
            owner.addMark(JU_MARK, 1);
        }
    }

    /** 孙亮：溃诛(147) 弃牌阶段结束后按弃牌数X选摸牌或等体力总和子集造成伤害。 */
    static final class KuiZhuSkill extends BaseGeneralSkill {
        KuiZhuSkill() {
            super(147, "溃诛", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getPhase() == Phase.DISCARD
                    && ctx.getState().getCurrentPlayer().getSeatId() == ownerOf(ctx).getSeatId()
                    && ctx.getCards() != null && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            int x = ctx.getCards().size();
            if (!askYes(e, owner, "yl_kuizhu", owner, false)) {
                return;
            }
            String mode = askAction(e, owner, "yl_kuizhu_opt", "draw");
            if ("damage".equals(mode)) {
                List<Player> subset = findHpSumSubset(e, owner, x);
                if (subset == null) {
                    return;
                }
                for (Player p : subset) {
                    e.dealDamage(p, owner, 1, "normal", null);
                }
                if (subset.size() >= 2 && !owner.isDead()) {
                    e.loseHp(owner, 1, "kui_zhu");
                }
            } else {
                List<Player> pool = new ArrayList<>(e.getState().getSeats());
                pool.removeIf(Player::isDead);
                pool.sort(java.util.Comparator.comparingInt(Player::getActionIndex));
                List<Player> chosen = pickMultiSeats(e, owner, "ls_multiSeat:kuizhu", pool, 0, x, false);
                for (Player p : chosen) {
                    e.drawCards(p, 1);
                }
            }
            ctx.setFlag("handled", true);
        }

        private static List<Player> findHpSumSubset(GameEngine e, Player owner, int targetSum) {
            List<Player> pool = otherAlive(e, owner);
            int n = pool.size();
            for (int mask = 1; mask < (1 << Math.min(n, 12)); mask++) {
                int sum = 0;
                List<Player> subset = new ArrayList<>();
                for (int i = 0; i < Math.min(n, 12); i++) {
                    if ((mask & (1 << i)) != 0) {
                        sum += pool.get(i).getHp();
                        subset.add(pool.get(i));
                    }
                }
                if (sum == targetSum) {
                    return subset;
                }
            }
            return null;
        }
    }

    /** 孙亮：掣政(148) 锁定技，攻击范围不含你的角色不可成为目标，阶段末牌数不足则弃其一牌。 */
    static final class CheZhengSkill extends BaseGeneralSkill {
        CheZhengSkill() {
            super(148, "掣政", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.TARGET_PROHIBIT, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TARGET_PROHIBIT) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getTarget() != null && ctx.getState().getPhase() == Phase.PLAY
                        && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId()
                        && !DistanceRules.isInAttackRange(ctx.getState(), owner, ctx.getTarget(), true);
            }
            return ctx.getPhase() == Phase.PLAY
                    && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                if (ctx.getPhase() == Phase.PLAY) {
                    ownerOf(ctx).clearTurnUsedCardStats();
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.TARGET_PROHIBIT) {
                ctx.setFlag("prohibited", true);
                return;
            }
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            List<Player> outside = new ArrayList<>();
            for (Player p : otherAlive(e, owner)) {
                if (!DistanceRules.isInAttackRange(e.getState(), owner, p, true)) {
                    outside.add(p);
                }
            }
            if (owner.getTurnUsedCardCount() >= outside.size() || outside.isEmpty()) {
                return;
            }
            Player victim = pickSeat(e, owner, "ls_seat:chezheng", outside, false);
            if (victim == null) {
                return;
            }
            List<Card> pool = new ArrayList<>(e.cardsInHandAndEquip(victim));
            pool.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card toDiscard = pickCard(e, owner, "yl_chezheng_discard", pool, false);
            if (toDiscard != null) {
                discardOneOwnedCard(e, victim, toDiscard, "che_zheng");
            }
        }
    }

    /** 孙亮：立军(149) 主公技，每出牌阶段限1，其他吴角色杀结算后交给你并令其摸1。 */
    static final class LiJunSkill extends BaseGeneralSkill {
        LiJunSkill() {
            super(149, "立军", EnumSet.of(SkillTag.TRIGGERED, SkillTag.LORD_ONLY), 20, TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player src = ctx.getActor();
            return aliveOwner(ctx) && src != null && !src.isDead()
                    && src.getSeatId() != owner.getSeatId() && src.getCountry() == 3
                    && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getState().getPhase() == Phase.PLAY
                    && ctx.getState().getCurrentPlayer().getSeatId() == src.getSeatId()
                    && YinLeiSupport.getTurnMark(ctx.getState(), "lj:" + src.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            Player src = ctx.getActor();
            Card sha = ctx.getCard();
            if (!askYes(e, src, "yl_lijian_give", owner, false)
                    || !e.getState().getDiscardPile().remove(sha)) {
                return;
            }
            sha.clearConvertView();
            src.getHand().remove(sha);
            owner.getHand().add(sha);
            e.getSkillEngine().notifyCardLost(src, List.of(sha), "li_jun", true, owner);
            e.getSkillEngine().notifyCardGained(owner, List.of(sha), "li_jun");
            YinLeiSupport.addTurnMark(ctx.getState(), "lj:" + src.getSeatId(), 1);
            if (askYes(e, owner, "yl_lijian_draw", src, false)) {
                e.drawCards(src, 1);
            }
            ctx.setFlag("handled", true);
        }
    }

    // ---------- 王基 94 ----------

    /** 王基：奇制(273) 回合内基本/锦囊指定目标后弃非目标一牌并令其摸1。 */
    static final class QiZhiSkill extends BaseGeneralSkill {
        QiZhiSkill() {
            super(273, "奇制", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()
                    || ctx.getState().getCurrentPlayer().getSeatId() != owner.getSeatId()
                    || ctx.getCard() == null || ctx.getTarget() == null) {
                return false;
            }
            Card c = ctx.getCard();
            return isBasicCard(c) || c.isTrick();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            List<Integer> targets = ctx.getTargetSeatIds() != null && !ctx.getTargetSeatIds().isEmpty()
                    ? ctx.getTargetSeatIds() : List.of(ctx.getTarget().getSeatId());
            if (!askYes(e, owner, "yl_qizhi", ctx.getTarget(), false)) {
                return;
            }
            List<Player> pool = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && !targets.contains(p.getSeatId())
                        && !e.cardsInHandAndEquip(p).isEmpty()) {
                    pool.add(p);
                }
            }
            if (pool.isEmpty()) {
                return;
            }
            Player victim = pickSeat(e, owner, "ls_seat:qizhi", pool, false);
            if (victim == null) {
                return;
            }
            List<Card> cards = new ArrayList<>(e.cardsInHandAndEquip(victim));
            cards.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card discarded = pickCard(e, owner, "yl_qizhi_discard", cards, false);
            if (discarded == null || !discardOneOwnedCard(e, victim, discarded, "qi_zhi")) {
                return;
            }
            e.drawCards(victim, 1);
            YinLeiSupport.addTurnMark(ctx.getState(), "qz:" + owner.getSeatId(), 1);
            ctx.setFlag("handled", true);
        }
    }

    /** 王基：进趋(274) 结束阶段摸2后弃至X（本回合奇制次数）。 */
    static final class JinQuSkill extends BaseGeneralSkill {
        JinQuSkill() {
            super(274, "进趋", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (!askYes(e, owner, "yl_jinqu", owner, false)) {
                return;
            }
            e.drawCards(owner, 2);
            int x = YinLeiSupport.getTurnMark(ctx.getState(), "qz:" + owner.getSeatId());
            int excess = owner.getHand().size() - x;
            if (excess > 0) {
                List<Card> chosen = pickCards(e, owner, "discard", new ArrayList<>(owner.getHand()),
                        excess, excess, false);
                discardOwnedCards(e, owner, chosen, "jin_qu");
            }
            ctx.setFlag("handled", true);
        }
    }

    // ---------- 蒯良蒯越 95 ----------

    /** 蒯良蒯越：荐降(150) 成为他人用牌目标后令手牌最少一名角色摸1。 */
    static final class JianJiangSkill extends BaseGeneralSkill {
        JianJiangSkill() {
            super(150, "荐降", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() != owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (!askYes(e, owner, "yl_jianjiang", ctx.getActor(), false)) {
                return;
            }
            List<Player> pool = new ArrayList<>(e.getState().getSeats());
            pool.removeIf(Player::isDead);
            pool.sort(java.util.Comparator.comparingInt(Player::getActionIndex));
            int min = Integer.MAX_VALUE;
            for (Player p : pool) {
                min = Math.min(min, p.getHand().size());
            }
            List<Player> least = new ArrayList<>();
            for (Player p : pool) {
                if (p.getHand().size() == min) {
                    least.add(p);
                }
            }
            Player target = least.size() == 1 ? least.get(0)
                    : pickSeat(e, owner, "ls_seat:jianjiang", least, false);
            if (target != null) {
                e.drawCards(target, 1);
                ctx.setFlag("handled", true);
            }
        }
    }

    /** 蒯良蒯越：审时(151) 转换技，阳交牌伤敌（致死可补至4），阴受伤后登记来源手牌检查摸至4。 */
    static final class ShenShiSkill extends BaseGeneralSkill {
        ShenShiSkill() {
            super(151, "审时", EnumSet.of(SkillTag.TRIGGERED, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DAMAGE_AFTER, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                for (String k : ctx.getState().getGlobalMarks().keySet()) {
                    if (k.startsWith("ssy:" + owner.getSeatId() + ":")) {
                        return true;
                    }
                }
                return false;
            }
            boolean yang = ConversionStateMachine.isYang(ctx.getState(), owner.getSeatId(), 151);
            if (yang) {
                return isOwnPlayPhase(ctx, owner) && "yl_shenshi_yang".equals(ctx.getPurpose());
            }
            return ctx.getTiming() == TriggerTiming.DAMAGE_AFTER
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getDamage() != null && ctx.getDamage().getSource() != null
                    && ctx.getDamage().getSource().getSeatId() != owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                checkYinDraw(e, owner);
                return;
            }
            boolean yang = ConversionStateMachine.isYang(ctx.getState(), owner.getSeatId(), 151);
            if (yang) {
                runYang(e, ctx, owner);
            } else {
                runYin(e, ctx, owner);
            }
        }

        private void runYang(GameEngine e, SkillContext ctx, Player owner) {
            if (!ConversionStateMachine.tryConsumeTurnLimit(ctx.getState(), owner.getSeatId(), 151, 1)) {
                return;
            }
            List<Player> pool = new ArrayList<>();
            for (Player p : otherAlive(e, owner)) {
                int hand = p.getHand().size();
                if (pool.isEmpty() || hand > pool.get(0).getHand().size()) {
                    pool.clear();
                    pool.add(p);
                } else if (hand == pool.get(0).getHand().size()) {
                    pool.add(p);
                }
            }
            if (pool.isEmpty() || e.cardsInHandAndEquip(owner).isEmpty()) {
                return;
            }
            Player target = pool.size() == 1 ? pool.get(0)
                    : pickSeat(e, owner, "ls_seat:shenshi", pool, false);
            List<Card> cards = new ArrayList<>(e.cardsInHandAndEquip(owner));
            cards.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card given = pickCard(e, owner, "yl_shenshi_give", cards, false);
            if (given == null || !transferOneCard(e, owner, target, given, "shen_shi")) {
                return;
            }
            e.dealDamage(target, owner, 1, "normal", null);
            if (target.isDead() && !owner.isDead()) {
                List<Player> refill = new ArrayList<>(e.getState().getSeats());
                refill.removeIf(Player::isDead);
                Player receiver = pickSeat(e, owner, "ls_seat:shenshi_refill", refill, false);
                if (receiver != null) {
                    drawUpTo(e, receiver, 4);
                }
            }
            ConversionStateMachine.flip(ctx.getState(), owner.getSeatId(), 151);
            ctx.setFlag("handled", true);
        }

        private void runYin(GameEngine e, SkillContext ctx, Player owner) {
            Player source = ctx.getDamage().getSource();
            List<Card> ownPool = new ArrayList<>(e.cardsInHandAndEquip(owner));
            if (!askYes(e, owner, "yl_shenshi_yin", source, false) || ownPool.isEmpty()) {
                return;
            }
            // 观看来源手牌（只读展示，不移动），随后交给来源一张自己的牌
            List<Card> viewed = new ArrayList<>(source.getHand());
            viewed.sort(java.util.Comparator.comparingInt(Card::getUid));
            if (!viewed.isEmpty()) {
                e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, source.getSeatId(), owner.getSeatId(),
                        viewed.get(0), viewed.size(), Map.of("reason", "shen_shi_watch")));
            }
            ownPool.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card given = pickCard(e, owner, "yl_shenshi_give_yin", ownPool, false);
            if (given == null || !transferOneCard(e, owner, source, given, "shen_shi_yin")) {
                return;
            }
            ctx.getState().setGlobalMark("ssy:" + owner.getSeatId() + ":" + given.getUid(), source.getSeatId());
            ConversionStateMachine.flip(ctx.getState(), owner.getSeatId(), 151);
            ctx.setFlag("handled", true);
        }

        private void checkYinDraw(GameEngine e, Player owner) {
            String prefix = "ssy:" + owner.getSeatId() + ":";
            for (String k : new ArrayList<>(e.getState().getGlobalMarks().keySet())) {
                if (!k.startsWith(prefix)) {
                    continue;
                }
                int uid = Integer.parseInt(k.substring(prefix.length()));
                int holderSeat = e.getState().getGlobalMark(k);
                Player holder = e.getState().getSeatById(holderSeat);
                boolean stillHeld = holder != null && !holder.isDead()
                        && holder.getHand().stream().anyMatch(c -> c.getUid() == uid);
                e.getState().removeGlobalMark(k);
                if (stillHeld && owner.getHand().size() < 4) {
                    drawUpTo(e, owner, 4);
                }
            }
        }
    }

    static void drawUpTo(GameEngine e, Player target, int limit) {
        int need = Math.max(0, limit - target.getHand().size());
        if (need > 0) {
            e.drawCards(target, need);
        }
    }

    // ---------- 许攸 96 ----------

    /** 许攸：成略(152) 转换技，出牌阶段限1，阳摸1弃2 / 阴摸2弃1，弃牌花色无距离次数限制。 */
    static final class ChengLveSkill extends BaseGeneralSkill {
        ChengLveSkill() {
            super(152, "成略", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            boolean yang = ConversionStateMachine.isYang(ctx.getState(), owner.getSeatId(), 152);
            int needHand = yang ? 1 : 0;
            return isOwnPlayPhase(ctx, owner) && "yl_chenglve".equals(ctx.getPurpose())
                    && owner.getHand().size() >= needHand
                    && ctx.getState().getGlobalMark(ConversionStateMachine.turnLimitKey(owner.getSeatId(), 152)) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            boolean yang = ConversionStateMachine.isYang(ctx.getState(), owner.getSeatId(), 152);
            if (!askYes(e, owner, "yl_chenglve", owner, false)) {
                return;
            }
            e.drawCards(owner, yang ? 1 : 2);
            int discardCount = yang ? 2 : 1;
            List<Card> hand = new ArrayList<>(owner.getHand());
            hand.sort(java.util.Comparator.comparingInt(Card::getUid));
            List<Card> cost = pickCards(e, owner, "yl_chenglve_discard", hand,
                    Math.min(discardCount, hand.size()), Math.min(discardCount, hand.size()), false);
            if (cost.isEmpty() || discardOwnedCards(e, owner, cost, "cheng_lve") < cost.size()) {
                return;
            }
            for (Card c : cost) {
                YinLeiSupport.markSuitUnlimited(ctx.getState(), owner.getSeatId(), c.getEffectiveSuit());
            }
            ConversionStateMachine.flip(ctx.getState(), owner.getSeatId(), 152);
            ctx.setFlag("handled", true);
        }
    }

    /** 许攸：恃才(153) 使用牌类别与本回合均不同则置牌堆顶并摸1。 */
    static final class ShiCaiSkill extends BaseGeneralSkill {
        ShiCaiSkill() {
            super(153, "恃才", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null
                    && YinLeiSupport.getTurnMark(ctx.getState(), "sc:" + owner.getSeatId()
                        + ":" + YinLeiSupport.cardKind(ctx.getCard())) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            Card card = ctx.getCard();
            YinLeiSupport.addTurnMark(ctx.getState(), "sc:" + owner.getSeatId()
                    + ":" + YinLeiSupport.cardKind(card), 1);
            if (!askYes(e, owner, "yl_shicai", owner, false)) {
                return;
            }
            boolean putOk = e.putCardToDrawPileTop(card, owner, "shi_cai");
            if (putOk) {
                e.drawCards(owner, 1);
                ctx.setFlag("handled", true);
            }
        }
    }

    /** 许攸：寸目(154) 锁定技，改为从牌堆底摸牌（仅摸牌阶段，判定翻牌不受影响）。 */
    static final class CunMuSkill extends BaseGeneralSkill {
        CunMuSkill() {
            super(154, "寸目", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DRAW_BUFFER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == ownerOf(ctx).getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("drawFromBottom", true);
        }
    }

    // ---------- 卢植 97 ----------

    /** 卢植：明任(155) 开局摸1置1手牌为“任”，结束阶段可替换。 */
    static final class MingRenSkill extends BaseGeneralSkill implements AttachAwareSkill {
        static final int GROUP = 155;

        MingRenSkill() {
            super(155, "明任", EnumSet.of(SkillTag.TRIGGERED, SkillTag.ACTIVE), 20,
                    TriggerTiming.TURN_START, TriggerTiming.PHASE_END);
        }

        @Override
        public void onAttach(SkillEngine se, int ownerSeatId) {
            Player p = se.gameEngine().getState().getSeatById(ownerSeatId);
            if (p != null && !p.isDead() && p.getOutsideCardsForSkill(GROUP).isEmpty()
                    && p.getMark("mr_init") == 0) {
                p.setMark("mr_init", 1);
                se.gameEngine().drawCards(p, 1);
                List<Card> hand = new ArrayList<>(p.getHand());
                hand.sort(java.util.Comparator.comparingInt(Card::getUid));
                if (!hand.isEmpty()) {
                    se.gameEngine().putCardOutside(p, GROUP, hand.get(0), "ming_ren");
                }
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getPhase() == Phase.END && !owner.getHand().isEmpty();
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                if (!owner.getOutsideCardsForSkill(GROUP).isEmpty() || owner.getHand().isEmpty()) {
                    return;
                }
                List<Card> hand = new ArrayList<>(owner.getHand());
                hand.sort(java.util.Comparator.comparingInt(Card::getUid));
                e.putCardOutside(owner, GROUP, hand.get(0), "ming_ren");
                return;
            }
            if (!askYes(e, owner, "yl_mingren", owner, false)) {
                return;
            }
            List<Card> hand = new ArrayList<>(owner.getHand());
            hand.sort(java.util.Comparator.comparingInt(Card::getUid));
            Card replacement = pickCard(e, owner, "yl_mingren_replace", hand, false);
            List<Card> old = owner.getOutsideCardsForSkill(GROUP);
            if (replacement != null && !old.isEmpty()) {
                e.putCardOutside(owner, GROUP, replacement, "ming_ren");
                e.takeCardFromOutside(owner, GROUP, old.get(0), "ming_ren");
                ctx.setFlag("handled", true);
            }
        }
    }

    /** 卢植：贞良(156) 转换技，阳弃X张与“任”同色牌伤敌，阴回合外同类别牌入弃牌堆令一人摸1。 */
    static final class ZhenLiangSkill extends BaseGeneralSkill {
        ZhenLiangSkill() {
            super(156, "贞良", EnumSet.of(SkillTag.TRIGGERED, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_TO_DISCARD);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            boolean yang = ConversionStateMachine.isYang(ctx.getState(), owner.getSeatId(), 156);
            if (yang) {
                return ctx.getTiming() == TriggerTiming.ACTIVE_SKILL
                        && "yl_zhenliang_yang".equals(ctx.getPurpose()) && isOwnPlayPhase(ctx, owner)
                        && ctx.getState().getGlobalMark(
                            ConversionStateMachine.turnLimitKey(owner.getSeatId(), 156)) == 0
                        && !owner.getOutsideCardsForSkill(MingRenSkill.GROUP).isEmpty();
            }
            return ctx.getTiming() == TriggerTiming.CARD_TO_DISCARD
                    && ctx.getState().getCurrentPlayer() != null
                    && ctx.getState().getCurrentPlayer().getSeatId() != owner.getSeatId()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && !owner.getOutsideCardsForSkill(MingRenSkill.GROUP).isEmpty()
                    && ctx.getCard() != null
                    && sameKind(ctx.getCard(), owner.getOutsideCardsForSkill(MingRenSkill.GROUP).get(0));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = ownerOf(ctx);
            boolean yang = ConversionStateMachine.isYang(ctx.getState(), owner.getSeatId(), 156);
            if (yang) {
                runYang(e, ctx, owner);
            } else {
                runYin(e, ctx, owner);
            }
        }

        private void runYang(GameEngine e, SkillContext ctx, Player owner) {
            if (!ConversionStateMachine.tryConsumeTurnLimit(ctx.getState(), owner.getSeatId(), 156, 1)) {
                return;
            }
            List<Player> pool = new ArrayList<>();
            for (Player p : otherAlive(e, owner)) {
                if (DistanceRules.isInAttackRange(e.getState(), owner, p, true)) {
                    pool.add(p);
                }
            }
            if (pool.isEmpty() || !askYes(e, owner, "yl_zhenliang_yang", owner, false)) {
                return;
            }
            Player target = pickSeat(e, owner, "ls_seat:zhenliang", pool, false);
            if (target == null) {
                return;
            }
            int x = Math.max(1, Math.abs(owner.getHp() - target.getHp()));
            Card ren = owner.getOutsideCardsForSkill(MingRenSkill.GROUP).get(0);
            boolean red = ren.isRed();
            List<Card> matching = new ArrayList<>();
            for (Card c : e.cardsInHandAndEquip(owner)) {
                if (c.isRed() == red) {
                    matching.add(c);
                }
            }
            matching.sort(java.util.Comparator.comparingInt(Card::getUid));
            int need = Math.min(x, matching.size());
            List<Card> cost = pickCards(e, owner, "yl_zhenliang_cost", matching, need, need, false);
            if (cost.size() < x || discardOwnedCards(e, owner, cost, "zhen_liang") < x) {
                return;
            }
            e.dealDamage(target, owner, 1, "normal", null);
            ConversionStateMachine.flip(ctx.getState(), owner.getSeatId(), 156);
            ctx.setFlag("handled", true);
        }

        private void runYin(GameEngine e, SkillContext ctx, Player owner) {
            if (!askYes(e, owner, "yl_zhenliang_yin", ctx.getActor(), false)) {
                return;
            }
            List<Player> pool = new ArrayList<>(e.getState().getSeats());
            pool.removeIf(Player::isDead);
            pool.sort(java.util.Comparator.comparingInt(Player::getActionIndex));
            Player target = pickSeat(e, owner, "ls_seat:zhenliang_yin", pool, false);
            if (target != null) {
                e.drawCards(target, 1);
                ConversionStateMachine.flip(ctx.getState(), owner.getSeatId(), 156);
                ctx.setFlag("handled", true);
            }
        }

        private static boolean sameKind(Card a, Card b) {
            return YinLeiSupport.cardKind(a).equals(YinLeiSupport.cardKind(b));
        }
    }
}
