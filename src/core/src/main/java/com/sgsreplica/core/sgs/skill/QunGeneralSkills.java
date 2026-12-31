package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.resolution.SkillDuelFrame;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 群 4 将技能实现（华佗/吕布/貂蝉/华雄），全部走 SkillEngine 钩子。 */
final class QunGeneralSkills {
    private static final int MALE = 1;

    private QunGeneralSkills() {
    }

    /** 急救(64)：回合外可将红色手牌或装备牌转化为桃（濒死求桃或响应 PEACH 使用）。 */
    static final class JiJiuSkill extends BaseGeneralSkill {
        JiJiuSkill() {
            super(64, "急救", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != ctx.getOwnerSeatId()
                    || ctx.getNumeric("convertSpellId", -1) != Card.SPELL_TAO
                    || "play".equals(ctx.getPurpose())) {
                return false;
            }
            Player current = ctx.getState().getCurrentPlayer();
            if (current != null && current.getSeatId() == owner.getSeatId()) {
                return false;
            }
            for (Card c : owner.getHand()) {
                if (!c.hasConvertView() && c.isRed()) {
                    return true;
                }
            }
            for (EquipSlot slot : EquipSlot.values()) {
                if (owner.getEquipment(slot).map(eq -> eq.getCard().isRed()).orElse(false)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(64, "jijiu", ctx.getOwnerSeatId(),
                    Card.SPELL_TAO, "桃", "normal", true, "red", null, 1));
        }
    }

    /** 青囊(65)：出牌阶段限 1 次，弃 1 张手牌并令一名已受伤角色（可含自己）回复 1 点体力。 */
    static final class QingNangSkill extends BaseGeneralSkill {
        QingNangSkill() {
            super(65, "青囊", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Player> hurtAlive(SkillContext ctx) {
            List<Player> out = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getHp() < p.getMaxHp()) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"qingNang".equals(ctx.getPurpose())
                    || (ctx.getSkillState() != null
                    && ctx.getSkillState().getCounter("turn:qingnangUsed", 0) > 0)
                    || owner.getHand().isEmpty()) {
                return false;
            }
            List<Player> hurt = hurtAlive(ctx);
            if (ctx.getTargetSeatIds().isEmpty()) {
                return !hurt.isEmpty();
            }
            Player target = ctx.getState().getSeatById(ctx.getTargetSeatIds().get(0));
            if (target == null || target.isDead() || target.getHp() >= target.getMaxHp()) {
                return false;
            }
            List<Integer> uids = activeCardUids(ctx);
            return uids.isEmpty() || !pickDistinct(owner.getHand(), uids, 1).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player target = null;
            if (!ctx.getTargetSeatIds().isEmpty()) {
                Player t = ctx.getState().getSeatById(ctx.getTargetSeatIds().get(0));
                if (t != null && !t.isDead() && t.getHp() < t.getMaxHp()) {
                    target = t;
                }
            }
            if (target == null) {
                List<Player> hurt = hurtAlive(ctx);
                for (Player p : hurt) {
                    if (p.getSeatId() == owner.getSeatId()) {
                        target = p;
                        break;
                    }
                }
                if (target == null && !hurt.isEmpty()) {
                    target = hurt.get(0);
                }
            }
            if (target == null || owner.getHand().isEmpty()) {
                return;
            }
            List<Card> hand = List.copyOf(owner.getHand());
            List<Card> cost = pickDistinct(hand, activeCardUids(ctx), 1);
            if (cost.isEmpty()) {
                RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                        Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), owner.getSeatId(),
                                target.getSeatId(), hand, 1, 1, Map.of("purpose", "qingnang_cost")));
                cost = pickDistinct(hand, d.getSelectedCardUids(), 1);
                if (cost.isEmpty()) {
                    cost = List.of(lowestUid(hand));
                }
            }
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setCounter("turn:qingnangUsed", 1);
            }
            ctx.setFlag("handled", true);
            ctx.getEngine().discardCardsOf(owner, cost, "qingnang");
            ctx.getEngine().healPlayer(target, 1);
        }
    }

    /** 无双(66)：锁定技，吕布的杀需 2 闪抵消；吕布参与决斗时双方每次响应需 2 杀。 */
    static final class WuShuangSkill extends BaseGeneralSkill {
        WuShuangSkill() {
            super(66, "无双", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.RESPONSE_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null) {
                return false;
            }
            if ("sha_shan".equals(ctx.getPurpose()) && ctx.getCard().isSha()) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
            }
            if ("juedou_sha".equals(ctx.getPurpose())) {
                boolean isSource = ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId();
                boolean isTarget = ctx.getTarget() != null
                        && ctx.getTarget().getSeatId() == owner.getSeatId();
                return isSource || isTarget;
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("responseCount", 1).setFlag("handled", true);
        }
    }

    /** 闭月(67)：结束阶段（弃牌后 PHASE_START(END)）可摸一张牌。 */
    static final class BiYueSkill extends BaseGeneralSkill {
        BiYueSkill() {
            super(67, "闭月", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (askConfirm(ctx, "biyue", owner, anchorCard(ctx, owner))) {
                ctx.getEngine().drawCards(owner, 1);
            }
        }
    }

    /** 离间(68)：出牌阶段限 1 次，弃 1 张牌选 2 名其他男性角色，第 1 个目标视为对第 2 个目标决斗（先出杀）。 */
    static final class LiJianSkill extends BaseGeneralSkill {
        LiJianSkill() {
            super(68, "离间", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Player> pairTargets(SkillContext ctx, Player owner) {
            List<Player> pair = new ArrayList<>();
            for (Integer sid : ctx.getTargetSeatIds()) {
                if (sid == null) {
                    return List.of();
                }
                Player p = ctx.getState().getSeatById(sid);
                if (p == null || p.isDead() || p.getGender() != MALE
                        || p.getSeatId() == owner.getSeatId()
                        || pair.stream().anyMatch(x -> x.getSeatId() == sid)) {
                    return List.of();
                }
                pair.add(p);
                if (pair.size() == 2) {
                    break;
                }
            }
            return pair.size() == 2 ? pair : List.of();
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"liJian".equals(ctx.getPurpose())
                    || (ctx.getSkillState() != null
                    && ctx.getSkillState().getCounter("turn:lijianUsed", 0) > 0)
                    || ctx.getEngine().cardsInHandAndEquip(owner).isEmpty()) {
                return false;
            }
            if (pairTargets(ctx, owner).isEmpty()) {
                return false;
            }
            List<Integer> uids = activeCardUids(ctx);
            return uids.isEmpty()
                    || !pickDistinct(ctx.getEngine().cardsInHandAndEquip(owner), uids, 1).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            List<Player> pair = pairTargets(ctx, owner);
            List<Card> pool = ctx.getEngine().cardsInHandAndEquip(owner);
            if (pair.size() != 2 || pool.isEmpty()) {
                return;
            }
            List<Card> cost = pickDistinct(pool, activeCardUids(ctx), 1);
            if (cost.isEmpty()) {
                RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                        Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), owner.getSeatId(),
                                pair.get(0).getSeatId(), pool, 1, 1, Map.of("purpose", "lijian_cost")));
                cost = pickDistinct(pool, d.getSelectedCardUids(), 1);
                if (cost.isEmpty()) {
                    cost = List.of(lowestUid(pool));
                }
            }
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setCounter("turn:lijianUsed", 1);
            }
            ctx.setFlag("handled", true);
            ctx.getEngine().discardPlayerCard(owner, cost.get(0), "lijian");
            Player firstSha = pair.get(0);
            Player secondSha = pair.get(1);
            Card virtualDuel = ctx.getEngine().newVirtualCardMeta(Card.SPELL_JUEDOU, "决斗");
            ctx.getEngine().getEventBus().publish(
                    new com.sgsreplica.core.sgs.event.GameEvent(
                            com.sgsreplica.core.sgs.event.EventType.CARD_USE, owner.getSeatId(),
                            firstSha.getSeatId(), virtualDuel, 2, Map.of(
                                    "skill", "lijian", "proxyUser", String.valueOf(firstSha.getSeatId()),
                                    "proxyTarget", String.valueOf(secondSha.getSeatId()))));
            ctx.getEngine().getResolutionStack().push(
                    new SkillDuelFrame(virtualDuel, secondSha.getSeatId(), firstSha.getSeatId()));
            ctx.getEngine().drainResolutionStack();
        }
    }

    /** 耀武(495)：锁定技，红色杀对华雄造成伤害后，来源选择回复 1 点体力（需已受伤）或摸 1 张牌。 */
    static final class YaoWuSkill extends BaseGeneralSkill {
        YaoWuSkill() {
            super(495, "耀武", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        private Player sourceOf(SkillContext ctx) {
            Player src = ctx.getDamage() != null ? ctx.getDamage().getSource() : null;
            return src != null && !src.isDead() && src.getHp() > 0 ? src : null;
        }

        private boolean isRedShaDamage(SkillContext ctx) {
            Card c = ctx.getDamage().getSourceCard();
            if (c == null || !c.getEffectiveSuit().isRed()) {
                return false;
            }
            Object redShaFlag = ctx.getDamage().getAttributes().get("redSha");
            return c.isSha() || Boolean.TRUE.equals(redShaFlag) || "true".equals(redShaFlag);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == owner.getSeatId()
                    && ctx.getDamage().getAmount() > 0 && sourceOf(ctx) != null
                    && isRedShaDamage(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player src = sourceOf(ctx);
            if (src == null) {
                return;
            }
            TreeMap<String, String> attrs = new TreeMap<>();
            attrs.put("purpose", "yaoWu_choice");
            attrs.put("skillId", String.valueOf(skillId()));
            attrs.put("canHeal", String.valueOf(src.getHp() < src.getMaxHp()));
            RequestDecision d = ctx.getEngine().askRawDecision(src.getSeatId(),
                    Request.of(RequestType.CONFIRM, src.getSeatId(), owner.getSeatId(),
                            src.getSeatId(), List.of(), 0, 1, attrs));
            String act = d.getAction();
            boolean heal = act != null && (act.equalsIgnoreCase("heal") || act.equals("0")
                    || act.contains("回血") || act.contains("回复"));
            if (heal && src.getHp() < src.getMaxHp()) {
                ctx.getEngine().recoverHp(src, src, 1, "yaowu_heal");
            } else {
                ctx.getEngine().drawCards(src, 1);
            }
            ctx.setFlag("handled", true);
        }
    }


    private static Card lowestUid(List<Card> pool) {
        List<Card> copy = new ArrayList<>(pool);
        copy.sort(Comparator.comparingInt(Card::getUid));
        return copy.get(0);
    }
}
