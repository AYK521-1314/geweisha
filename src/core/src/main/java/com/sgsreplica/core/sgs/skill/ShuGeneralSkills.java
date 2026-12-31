package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 蜀 7 将技能实现（仁德、激将、武圣、咆哮、龙胆、马术、铁骑、集智、奇才、观星、空城），全部走 SkillEngine 钩子。 */
final class ShuGeneralSkills {
    private ShuGeneralSkills() {
    }

    static final class RenDeSkill extends BaseGeneralSkill {
        RenDeSkill() {
            super(31, "仁德", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || !"renDe".equals(ctx.getPurpose()) || owner == null
                    || ctx.getState().getPhase() != Phase.PLAY || ctx.getState().getCurrentPlayer() != owner
                    || owner.getHand().isEmpty()) {
                return false;
            }
            Player target = targetOf(ctx, owner);
            if (target == null || target.isDead() || target.getSeatId() == owner.getSeatId()) {
                return false;
            }
            List<Integer> uids = activeCardUids(ctx);
            if (uids.isEmpty()) {
                return true;
            }
            for (Integer uid : uids) {
                if (findInHand(owner, uid) == null) {
                    return false;
                }
            }
            return !uids.isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player target = targetOf(ctx, owner);
            List<Integer> uids = activeCardUids(ctx);
            if (uids.isEmpty()) {
                List<Card> hand = List.copyOf(owner.getHand());
                RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                        Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), owner.getSeatId(),
                                target.getSeatId(), hand, 0, hand.size(), Map.of("purpose", "rende_cards")));
                for (Card c : pickDistinct(hand, d.getSelectedCardUids(), hand.size())) {
                    uids.add(c.getUid());
                }
                if (uids.isEmpty()) {
                    return;
                }
            }
            List<Integer> cleanUids = new ArrayList<>();
            for (Integer uid : uids) {
                if (findInHand(owner, uid) != null && !cleanUids.contains(uid)) {
                    cleanUids.add(uid);
                }
            }
            if (cleanUids.isEmpty()) {
                return;
            }
            int given = ctx.getEngine().giveCards(owner, Map.of(target.getSeatId(), cleanUids), "rende");
            if (given <= 0 || ctx.getSkillState() == null) {
                return;
            }
            SkillState st = ctx.getSkillState();
            int total = st.addCounter("turn:rendeGiven", given);
            if (total >= 2 && st.getCounter("turn:rendeHealUsed", 0) == 0) {
                st.setCounter("turn:rendeHealUsed", 1);
                ctx.getEngine().healPlayer(owner, 1);
            }
            ctx.setFlag("handled", true);
        }

        private static Player targetOf(SkillContext ctx, Player owner) {
            if (!ctx.getTargetSeatIds().isEmpty()) {
                return ctx.getState().getSeatById(ctx.getTargetSeatIds().get(0));
            }
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId()) {
                    return p;
                }
            }
            return null;
        }

        private static Card findInHand(Player owner, Integer uid) {
            if (uid == null) {
                return null;
            }
            for (Card c : owner.getHand()) {
                if (c.getUid() == uid) {
                    return c;
                }
            }
            return null;
        }
    }

    static final class JiJiangSkill extends BaseGeneralSkill {
        static final int SHU_COUNTRY = 2;

        JiJiangSkill() {
            super(32, "激将", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.TRIGGERED), 20, TriggerTiming.LORD_SKILL_REQUEST);
        }

        private List<Player> shuTeammates(SkillContext ctx, Player lord) {
            List<Player> out = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (p.getSeatId() != lord.getSeatId() && !p.isDead() && p.getCountry() == SHU_COUNTRY) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player lord = ownerOf(ctx);
            return lord != null && !lord.isDead()
                    && lord.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LORD
                    && ctx.getBoolean("proxyRequest")
                    && ("proxy_sha".equals(ctx.getPurpose()) || "proxy_sha_play".equals(ctx.getPurpose()))
                    && ctx.getNumeric("targetSpellId", Card.SPELL_SHA) == Card.SPELL_SHA
                    && !shuTeammates(ctx, lord).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player lord = ownerOf(ctx);
            if (ctx.getBoolean("probeOnly")) {
                ctx.setFlag("canProxy", true).setFlag("handled", true);
                return;
            }
            int needed = Math.max(1, ctx.getNumeric("needed", 1));
            List<CardOffer> offers = new ArrayList<>();
            for (Player mate : shuTeammates(ctx, lord)) {
                if (offers.size() >= needed) {
                    break;
                }
                List<Card> shas = new ArrayList<>();
                for (Card c : mate.getHand()) {
                    if (c.isSha()) {
                        shas.add(c);
                    }
                }
                if (shas.isEmpty()) {
                    continue;
                }
                TreeMap<String, String> attrs = new TreeMap<>();
                attrs.put("purpose", "jijiang");
                attrs.put("lordSeat", String.valueOf(lord.getSeatId()));
                Request req = Request.of(RequestType.SHA, mate.getSeatId(), lord.getSeatId(),
                        lord.getSeatId(), shas, 0, 1, attrs);
                RequestDecision d = ctx.getEngine().askController(mate.getSeatId(), req);
                List<Card> chosen = pickDistinct(shas, d.getSelectedCardUids(), 1);
                if (!chosen.isEmpty()) {
                    offers.add(new CardOffer(chosen.get(0), mate));
                }
            }
            if (!offers.isEmpty()) {
                ctx.put("proxyOffers", offers);
                ctx.setFlag("handled", true);
            }
        }
    }

    static final class WuShengSkill extends BaseGeneralSkill {
        WuShengSkill() {
            super(33, "武圣", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null || ctx.getNumeric("convertSpellId", -1) != Card.SPELL_SHA
                    || ctx.getActor() == null || ctx.getActor().getSeatId() != ctx.getOwnerSeatId()) {
                return false;
            }
            for (Card c : owner.getHand()) {
                if (c.isRed()) {
                    return true;
                }
            }
            for (com.sgsreplica.core.sgs.model.EquipSlot slot : com.sgsreplica.core.sgs.model.EquipSlot.values()) {
                if (owner.getEquipment(slot).map(eq -> eq.getCard().isRed()).orElse(false)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(33, "wusheng", ctx.getOwnerSeatId(),
                    Card.SPELL_SHA, "杀", "normal", true, "red", null, 1));
        }
    }

    static final class PaoXiaoSkill extends BaseGeneralSkill {
        PaoXiaoSkill() {
            super(34, "咆哮", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && "sha_limit".equals(ctx.getPurpose())
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("unlimitedSha", true);
        }
    }

    static final class LongDanSkill extends BaseGeneralSkill {
        LongDanSkill() {
            super(37, "龙胆", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            int target = ctx.getNumeric("convertSpellId", -1);
            if (owner == null || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != ctx.getOwnerSeatId()) {
                return false;
            }
            for (Card c : owner.getHand()) {
                if (target == Card.SPELL_SHAN && c.isSha()) {
                    return true;
                }
                if (target == Card.SPELL_SHA && c.isShan()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            int target = ctx.getNumeric("convertSpellId", Card.SPELL_SHAN);
            if (target == Card.SPELL_SHAN) {
                addConversionRule(ctx, new ConversionRule(37, "longdan", ctx.getOwnerSeatId(),
                        Card.SPELL_SHAN, "闪", "normal", false, null, "sha", 1));
            } else if (target == Card.SPELL_SHA) {
                addConversionRule(ctx, new ConversionRule(37, "longdan", ctx.getOwnerSeatId(),
                        Card.SPELL_SHA, "杀", "normal", false, null, "shan", 1));
            }
        }
    }

    static final class MaShuSkill extends BaseGeneralSkill {
        MaShuSkill() {
            super(70, "马术", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("distance", -1);
        }
    }

    static final class TieQiSkill extends BaseGeneralSkill {
        TieQiSkill() {
            super(38, "铁骑", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_RESPONSE_READY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                    && ctx.getTarget() != null && !ctx.getTarget().isDead();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player target = ctx.getTarget();
            if (!askConfirm(ctx, "tieqi", target, ctx.getCard())) {
                return;
            }
            JudgeRunner.Result r = ctx.getEngine().runSkillJudge(owner, ctx.getCard(), "tieqi",
                    (flip, o) -> flip != null && flip.isRed());
            if (r.success()) {
                ctx.setFlag("forbidShan", true);
            }
        }
    }

    static final class JiZhiSkill extends BaseGeneralSkill {
        JiZhiSkill() {
            super(39, "集智", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                    && ctx.getCard() != null && ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (askConfirm(ctx, "jizhi", owner, ctx.getCard())) {
                ctx.getEngine().drawCards(owner, 1);
            }
        }
    }

    static final class QiCaiSkill extends BaseGeneralSkill {
        QiCaiSkill() {
            super(40, "奇才", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && "trick_distance".equals(ctx.getPurpose())
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("unlimitedTrickDistance", true);
        }
    }

    static final class GuanXingSkill extends BaseGeneralSkill {
        GuanXingSkill() {
            super(35, "观星", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                    && !ctx.getEngine().peekDrawPileTop(1).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!askConfirm(ctx, "guanxing", owner, anchorCard(ctx, owner))) {
                return;
            }
            int alive = Math.max(1, ctx.getState().getAliveCount());
            int x = Math.min(alive, 5);
            List<Card> viewed = ctx.getEngine().peekDrawPileTop(x);
            if (viewed.isEmpty()) {
                return;
            }
            RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                    Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), owner.getSeatId(), owner.getSeatId(),
                            viewed, 0, viewed.size(), Map.of("purpose", "guanxing_bottom")));
            List<Card> bottom = pickDistinct(viewed, d.getSelectedCardUids(), viewed.size());
            Set<Integer> bottomUids = new java.util.HashSet<>();
            for (Card c : bottom) {
                bottomUids.add(c.getUid());
            }
            List<Card> top = new ArrayList<>();
            for (Card c : viewed) {
                if (!bottomUids.contains(c.getUid())) {
                    top.add(c);
                }
            }
            ctx.getEngine().reorderDrawPileTop(owner, viewed, top, bottom);
        }
    }

    static final class KongChengSkill extends BaseGeneralSkill {
        KongChengSkill() {
            super(36, "空城", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TARGET_PROHIBIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return owner != null && !owner.isDead() && owner.getHand().isEmpty()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null
                    && (ctx.getCard().isSha() || ctx.getCard().getSpellId() == Card.SPELL_JUEDOU);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("prohibited", true);
        }
    }
}
