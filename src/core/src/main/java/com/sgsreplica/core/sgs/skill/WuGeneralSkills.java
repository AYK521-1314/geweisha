package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** 吴 8 将技能实现（孙权/甘宁/吕蒙/黄盖/周瑜/大乔/陆逊/孙尚香），全部走 SkillEngine 钩子。 */
final class WuGeneralSkills {
    private static final int MALE = 1;

    private WuGeneralSkills() {
    }

    static final class GuoSeSkill extends BaseGeneralSkill {
        GuoSeSkill() {
            super(60, "国色", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != ctx.getOwnerSeatId()
                    || ctx.getNumeric("convertSpellId", -1) != Card.SPELL_LEBU
                    || !"play".equals(ctx.getPurpose())) {
                return false;
            }
            for (Card c : owner.getHand()) {
                if (!c.hasConvertView() && c.getEffectiveSuit() == Suit.DIAMOND) {
                    return true;
                }
            }
            for (EquipSlot slot : EquipSlot.values()) {
                if (owner.getEquipment(slot).map(eq -> eq.getCard().getEffectiveSuit() == Suit.DIAMOND).orElse(false)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(60, "guose", ctx.getOwnerSeatId(),
                    Card.SPELL_LEBU, "乐不思蜀", "normal", true, null, null, 1, Suit.DIAMOND));
        }
    }

    static final class QiXiSkill extends BaseGeneralSkill {
        QiXiSkill() {
            super(57, "奇袭", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != ctx.getOwnerSeatId()
                    || ctx.getNumeric("convertSpellId", -1) != Card.SPELL_GUOHE
                    || !"play".equals(ctx.getPurpose())) {
                return false;
            }
            for (Card c : owner.getHand()) {
                if (!c.hasConvertView() && c.isBlack()) {
                    return true;
                }
            }
            for (EquipSlot slot : EquipSlot.values()) {
                if (owner.getEquipment(slot).map(eq -> eq.getCard().isBlack()).orElse(false)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(57, "qixi", ctx.getOwnerSeatId(),
                    Card.SPELL_GUOHE, "过河拆桥", "normal", true, "black", null, 1));
        }
    }

    /** 救援(54)：主公技锁定技，其他吴势力(country=3)角色对濒死的你使用桃回复体力+1。 */
    static final class JiuYuanSkill extends BaseGeneralSkill {
        static final int WU_COUNTRY = 3;

        JiuYuanSkill() {
            super(54, "救援", EnumSet.of(SkillTag.LOCKED, SkillTag.LORD_ONLY), 20, TriggerTiming.RECOVER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null || ctx.getTarget() == null
                    || ctx.getTarget().getSeatId() != owner.getSeatId() || owner.getHp() > 0) {
                return false;
            }
            Player rescuer = ctx.getActor();
            String purpose = ctx.getPurpose();
            return rescuer != null && rescuer.getSeatId() != owner.getSeatId()
                    && rescuer.getCountry() == WU_COUNTRY
                    && purpose != null && purpose.startsWith("dying");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("amount", 1);
        }
    }

    /** 制衡(53)：出牌阶段限一次，弃置至少 1 张手牌或装备牌，摸等量的牌。 */
    static final class ZhiHengSkill extends BaseGeneralSkill {
        ZhiHengSkill() {
            super(53, "制衡", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"zhiHeng".equals(ctx.getPurpose())) {
                return false;
            }
            if (ctx.getSkillState() != null
                    && ctx.getSkillState().getCounter("turn:zhihengUsed", 0) > 0) {
                return false;
            }
            List<Card> pool = ctx.getEngine().cardsInHandAndEquip(owner);
            if (pool.isEmpty()) {
                return false;
            }
            List<Integer> uids = activeCardUids(ctx);
            if (uids.isEmpty()) {
                return true;
            }
            return !pickDistinct(pool, uids, pool.size()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            List<Card> pool = ctx.getEngine().cardsInHandAndEquip(owner);
            List<Integer> uids = activeCardUids(ctx);
            List<Card> chosen = new ArrayList<>();
            if (!uids.isEmpty()) {
                chosen.addAll(pickDistinct(pool, uids, pool.size()));
            } else {
                RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                        Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), owner.getSeatId(),
                                owner.getSeatId(), pool, 1, pool.size(), Map.of("purpose", "zhiheng_cards")));
                chosen.addAll(pickDistinct(pool, d.getSelectedCardUids(), pool.size()));
            }
            if (chosen.isEmpty()) {
                return;
            }
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setCounter("turn:zhihengUsed", 1);
            }
            ctx.setFlag("handled", true);
            ctx.getEngine().loseCardsAtomically(owner, chosen, "zhiheng");
            ctx.getEngine().drawCards(owner, chosen.size());
        }
    }

    /** 克己(63)：若出牌阶段未使用或打出过杀，可跳过弃牌阶段（PHASE_DISCARD_SKIP 置 skipPhase）。 */
    static final class KeJiSkill extends BaseGeneralSkill {
        KeJiSkill() {
            super(63, "克己", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DISCARD_SKIP);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.DISCARD
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && !owner.getTurnFlags().isShaUsedOrPlayed();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (askConfirm(ctx, "keji", owner, anchorCard(ctx, owner))) {
                ctx.setFlag("skipPhase", true).setFlag("handled", true);
            }
        }
    }

    /** 苦肉(62)：出牌阶段不限次，失去 1 点体力（非伤害）并摸 2 张牌；未救回死亡则不摸。 */
    static final class KuRouSkill extends BaseGeneralSkill {
        KuRouSkill() {
            super(62, "苦肉", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isOwnPlayPhase(ctx, ownerOf(ctx)) && "kuRou".equals(ctx.getPurpose());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            ctx.setFlag("handled", true);
            ctx.getEngine().loseHp(owner, 1, "kuRou");
            if (!owner.isDead() && owner.getHp() > 0 && !ctx.getState().isGameOver()) {
                ctx.getEngine().drawCards(owner, 2);
            }
        }
    }

    /** 英姿(55)：摸牌阶段可额外摸 1 张牌（PHASE_DRAW_START 确认 + 紧随的 DRAW_BUFFER 加 1）。 */
    static final class YingZiSkill extends BaseGeneralSkill {
        YingZiSkill() {
            super(55, "英姿", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_DRAW_START, TriggerTiming.DRAW_BUFFER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getSkillState() == null
                    || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START) {
                return ctx.getPhase() == Phase.DRAW && !ctx.getBoolean("skipDraw")
                        && ctx.getSkillState().getCounter("turn:yingziPending", 0) == 0;
            }
            return ctx.getTiming() == TriggerTiming.DRAW_BUFFER
                    && ctx.getState().getPhase() == Phase.DRAW
                    && ctx.getState().getCurrentPlayer() != null
                    && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId()
                    && ctx.getSkillState().getCounter("turn:yingziPending", 0) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START) {
                if (askConfirm(ctx, "yingzi", owner, anchorCard(ctx, owner))) {
                    ctx.getSkillState().setCounter("turn:yingziPending", 1);
                }
            } else {
                ctx.getSkillState().setCounter("turn:yingziPending", 0);
                ctx.addNumeric("count", 1);
            }
        }
    }

    /** 反间(56)：出牌阶段限 1 次，周瑜有手牌方可发动；目标选花色后随机得周瑜 1 张手牌并展示。 */
    static final class FanJianSkill extends BaseGeneralSkill {
        FanJianSkill() {
            super(56, "反间", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private Player targetOf(SkillContext ctx, Player owner) {
            if (!ctx.getTargetSeatIds().isEmpty()) {
                Player t = ctx.getState().getSeatById(ctx.getTargetSeatIds().get(0));
                return t != null && !t.isDead() && t.getSeatId() != owner.getSeatId() ? t : null;
            }
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId()) {
                    return p;
                }
            }
            return null;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "fanJian".equals(ctx.getPurpose())
                    && (ctx.getSkillState() == null
                    || ctx.getSkillState().getCounter("turn:fanjianUsed", 0) == 0)
                    && !owner.getHand().isEmpty() && targetOf(ctx, owner) != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player target = targetOf(ctx, owner);
            if (target == null || owner.getHand().isEmpty()) {
                return;
            }
            TreeMap<String, String> attrs = new TreeMap<>();
            attrs.put("purpose", "fanjian_suit");
            attrs.put("skillId", String.valueOf(skillId()));
            RequestDecision sd = ctx.getEngine().askRawDecision(target.getSeatId(),
                    Request.of(RequestType.CONFIRM, target.getSeatId(), owner.getSeatId(),
                            target.getSeatId(), List.of(), 0, 1, attrs));
            Suit chosenSuit = parseSuit(sd.getAction());
            List<Card> hand = List.copyOf(owner.getHand());
            Card picked = hand.get(ctx.getEngine().nextRandomInt(hand.size()));
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setCounter("turn:fanjianUsed", 1);
            }
            ctx.setFlag("handled", true);
            int given = ctx.getEngine().giveCards(owner, target, List.of(picked), "fanjian");
            TreeMap<String, String> rev = new TreeMap<>();
            rev.put("purpose", "fanjian");
            rev.put("chosenSuit", chosenSuit.name());
            rev.put("actualSuit", picked.getEffectiveSuit().name());
            rev.put("given", String.valueOf(given));
            ctx.getEngine().getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(),
                    target.getSeatId(), picked, 1, rev));
            if (picked.getEffectiveSuit() != chosenSuit) {
                ctx.getEngine().dealDamage(target, owner, 1, "normal", null);
            }
        }

        private static Suit parseSuit(String raw) {
            if (raw != null) {
                String s = raw.trim().toUpperCase(java.util.Locale.ROOT);
                switch (s) {
                    case "SPADE":
                    case "黑桃":
                    case "♠":
                    case "0":
                        return Suit.SPADE;
                    case "HEART":
                    case "红桃":
                    case "♥":
                    case "1":
                        return Suit.HEART;
                    case "CLUB":
                    case "梅花":
                    case "♣":
                    case "2":
                        return Suit.CLUB;
                    case "DIAMOND":
                    case "方块":
                    case "♦":
                    case "3":
                        return Suit.DIAMOND;
                    default:
                        break;
                }
            }
            return Suit.SPADE;
        }
    }

    /** 谦逊(58)：锁定技，不能成为顺手牵羊和乐不思蜀的目标（含国色方块转化乐）。 */
    static final class QianXunSkill extends BaseGeneralSkill {
        QianXunSkill() {
            super(58, "谦逊", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TARGET_PROHIBIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return owner != null && !owner.isDead() && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == owner.getSeatId() && ctx.getCard() != null
                    && (ctx.getCard().isLebu() || ctx.getCard().getSpellId() == Card.SPELL_SHUNSHOU);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("prohibited", true).setFlag("handled", true);
        }
    }

    /** 连营(59)：每当你失去最后的手牌时，你可以摸一张牌（fromHand 且手牌清空，失去装备不触发）。 */
    static final class LianYingSkill extends BaseGeneralSkill {
        LianYingSkill() {
            super(59, "连营", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getBoolean("fromHand")
                    && ctx.getNumeric("afterHandSize", 1) == 0 && owner.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (askConfirm(ctx, "lianying", owner, anchorCard(ctx, owner))) {
                ctx.getEngine().drawCards(owner, 1);
            }
        }
    }

    /** 枭姬(41)：当你失去装备区里的 1 张牌后，你可以摸 2 张牌（每件装备触发一次）。 */
    static final class XiaoJiSkill extends BaseGeneralSkill {
        XiaoJiSkill() {
            super(41, "枭姬", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.EQUIP_LOSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return owner != null && !owner.isDead() && ctx.getCard() != null
                    && ((ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId())
                    || (ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (askConfirm(ctx, "xiaoji", owner, ctx.getCard())) {
                ctx.getEngine().drawCards(owner, 2);
            }
        }
    }

    /** 流离(61)：成为杀目标时可弃 1 张牌，把杀转移给攻击范围内另一非杀使用者角色（仅杀，不走无懈链）。 */
    static final class LiuLiSkill extends BaseGeneralSkill {
        LiuLiSkill() {
            super(61, "流离", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TARGET_MODIFY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || !"target_redirect".equals(ctx.getPurpose())
                    || ctx.getCard() == null || !ctx.getCard().isSha()
                    || ctx.getTarget() == null || ctx.getTarget().getSeatId() != owner.getSeatId()) {
                return false;
            }
            List<Card> pool = ctx.getEngine().cardsInHandAndEquip(owner);
            for (Card cost : pool) {
                if (!candidateSeatsBeforeCost(ctx, owner, cost).isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            List<Card> pool = ctx.getEngine().cardsInHandAndEquip(owner);
            List<Card> costList = new ArrayList<>();
            List<Integer> uids = activeCardUids(ctx);
            if (!uids.isEmpty()) {
                costList.addAll(pickDistinct(pool, uids, 1));
            }
            if (costList.isEmpty()) {
                for (Card c : pool) {
                    if (!candidateSeatsBeforeCost(ctx, owner, c).isEmpty()) {
                        costList.add(c);
                        break;
                    }
                }
            }
            if (costList.isEmpty()) {
                return;
            }
            Card cost = costList.get(0);
            List<Integer> preSeats = candidateSeatsBeforeCost(ctx, owner, cost);
            if (preSeats.isEmpty()) {
                return;
            }
            if (!ctx.getEngine().discardPlayerCard(owner, cost, "liuli")) {
                return;
            }
            List<Integer> seats = candidateSeatsAfterCost(ctx, owner);
            if (seats.isEmpty()) {
                return;
            }
            int chosenSeat = seats.get(0);
            TreeMap<String, String> attrs = new TreeMap<>();
            attrs.put("purpose", "liuli_target");
            attrs.put("skillId", String.valueOf(skillId()));
            attrs.put("candidateSeats", joinInts(seats));
            attrs.put("seats", joinInts(seats));
            RequestDecision d = ctx.getEngine().askRawDecision(owner.getSeatId(),
                    Request.of(RequestType.CONFIRM, owner.getSeatId(), owner.getSeatId(),
                            owner.getSeatId(), List.of(), 0, 1, attrs));
            Integer picked = extractSeat(d);
            if (picked != null && seats.contains(picked)) {
                chosenSeat = picked;
            }
            ctx.setNumeric("retargetSeatId", chosenSeat).setFlag("handled", true);
        }

        private static Integer extractSeat(RequestDecision d) {
            if (d.getTargetSeatIds() != null && !d.getTargetSeatIds().isEmpty()) {
                return d.getTargetSeatIds().get(0);
            }
            String act = d.getAction();
            if (act != null && !act.isEmpty()) {
                try {
                    return Integer.parseInt(act.trim());
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
            return null;
        }

        private static String joinInts(List<Integer> vals) {
            StringBuilder sb = new StringBuilder();
            for (Integer v : vals) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(v);
            }
            return sb.toString();
        }

        private List<Integer> candidateSeatsBeforeCost(SkillContext ctx, Player owner, Card cost) {
            EquipSlot costSlot = equippedSlot(owner, cost);
            Equipment costEq = costSlot != null ? owner.getEquipment(costSlot).orElse(null) : null;
            List<Integer> out = new ArrayList<>();
            for (Player cand : ctx.getState().getSeats()) {
                if (!baseCandidateOk(ctx, owner, cand)) {
                    continue;
                }
                int rangeAfter = costSlot == EquipSlot.WEAPON ? 1 : currentRange(ctx, owner);
                int disAfter = baseRealDis(ctx, owner, cand);
                if (costSlot == EquipSlot.HORSE_MINUS && costEq != null) {
                    disAfter += costEq.getAttackDistance();
                }
                disAfter = Math.max(1, disAfter);
                if (disAfter <= rangeAfter) {
                    out.add(cand.getSeatId());
                }
            }
            return out;
        }

        private List<Integer> candidateSeatsAfterCost(SkillContext ctx, Player owner) {
            List<Integer> out = new ArrayList<>();
            for (Player cand : ctx.getState().getSeats()) {
                if (baseCandidateOk(ctx, owner, cand)
                        && DistanceRules.isInAttackRange(ctx.getState(), owner, cand, true)) {
                    out.add(cand.getSeatId());
                }
            }
            return out;
        }

        private static boolean baseCandidateOk(SkillContext ctx, Player owner, Player cand) {
            Player shaUser = ctx.getActor();
            if (cand.isDead() || cand.getSeatId() == owner.getSeatId()) {
                return false;
            }
            if (shaUser != null && cand.getSeatId() == shaUser.getSeatId()) {
                return false;
            }
            if (ctx.getTargetSeatIds().contains(cand.getSeatId())) {
                return false;
            }
            return !ctx.getEngine().isTargetProhibited(shaUser, cand, ctx.getCard());
        }

        private static int currentRange(SkillContext ctx, Player owner) {
            return ctx.getState().getRuleHooks() != null
                    ? ctx.getState().getRuleHooks().adjustAttackRange(owner, owner.getAttackRange())
                    : owner.getAttackRange();
        }

        private static int baseRealDis(SkillContext ctx, Player owner, Player cand) {
            DistanceRules.SeatDistance sd = DistanceRules.seatDistance(ctx.getState(), owner, cand,
                    true, false, 0, 0);
            return sd.realDis();
        }

        private static EquipSlot equippedSlot(Player owner, Card cost) {
            for (EquipSlot slot : EquipSlot.values()) {
                Optional<Equipment> eq = owner.getEquipment(slot);
                if (eq.isPresent() && eq.get().getCard().getUid() == cost.getUid()) {
                    return slot;
                }
            }
            return null;
        }
    }

    /** 结姻(69)：出牌阶段限 1 次，弃 2 张手牌并选 1 名其他已受伤男性角色，双方各回复 1 点体力。 */
    static final class JieYinSkill extends BaseGeneralSkill {
        JieYinSkill() {
            super(69, "结姻", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Player> validTargets(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            List<Player> out = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId()
                        && p.getGender() == MALE && p.getHp() < p.getMaxHp()) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"jieYin".equals(ctx.getPurpose())
                    || (ctx.getSkillState() != null
                    && ctx.getSkillState().getCounter("turn:jieyinUsed", 0) > 0)
                    || owner.getHand().size() < 2) {
                return false;
            }
            List<Player> vt = validTargets(ctx);
            if (ctx.getTargetSeatIds().isEmpty()) {
                return !vt.isEmpty();
            }
            Player target = ctx.getState().getSeatById(ctx.getTargetSeatIds().get(0));
            if (target == null || vt.stream().noneMatch(p -> p.getSeatId() == target.getSeatId())) {
                return false;
            }
            List<Integer> uids = activeCardUids(ctx);
            if (uids.isEmpty()) {
                return true;
            }
            return pickDistinct(owner.getHand(), uids, 2).size() == 2
                    && uids.stream().distinct().count() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            List<Player> vt = validTargets(ctx);
            Player target = null;
            if (!ctx.getTargetSeatIds().isEmpty()) {
                Player t = ctx.getState().getSeatById(ctx.getTargetSeatIds().get(0));
                if (t != null && vt.stream().anyMatch(p -> p.getSeatId() == t.getSeatId())) {
                    target = t;
                }
            }
            if (target == null && !vt.isEmpty()) {
                target = vt.get(0);
            }
            if (target == null) {
                return;
            }
            List<Card> hand = List.copyOf(owner.getHand());
            List<Card> cost = pickDistinct(hand, activeCardUids(ctx), 2);
            if (cost.size() < 2) {
                cost = new ArrayList<>();
                RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                        Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), owner.getSeatId(),
                                target.getSeatId(), hand, 2, 2, Map.of("purpose", "jieyin_cards")));
                cost = pickDistinct(hand, d.getSelectedCardUids(), 2);
            }
            if (cost.size() < 2) {
                return;
            }
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setCounter("turn:jieyinUsed", 1);
            }
            ctx.setFlag("handled", true);
            ctx.getEngine().loseCardsAtomically(owner, cost, "jieyin");
            ctx.getEngine().healPlayer(owner, 1);
            ctx.getEngine().healPlayer(target, 1);
        }
    }

}
