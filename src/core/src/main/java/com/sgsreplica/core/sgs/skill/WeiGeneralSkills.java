package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** 魏 7 将技能实现（奸雄、反馈、鬼才、刚烈、突袭、裸衣、天妒、遗计、倾国、洛神），全部挂接 SkillEngine 时机。 */
final class WeiGeneralSkills {
    private WeiGeneralSkills() {
    }

    static final class JianXiongSkill extends BaseGeneralSkill {
        JianXiongSkill() {
            super(42, "奸雄", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        private List<Card> candidates(SkillContext ctx) {
            List<Card> list = new ArrayList<>();
            if (ctx.getDamage() == null) {
                return list;
            }
            List<Card> bundle = ctx.getDamage().getSourceCards();
            if (bundle != null && !bundle.isEmpty()) {
                list.addAll(bundle);
            } else if (ctx.getDamage().getSourceCard() != null) {
                list.add(ctx.getDamage().getSourceCard());
            }
            List<Card> available = new ArrayList<>();
            for (Card c : distinctCardsByUid(list)) {
                if (cardUnclaimed(ctx.getState(), c)) {
                    available.add(c);
                }
            }
            return available;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getVictim() == ownerOf(ctx)
                    && ownerOf(ctx).getHp() > 0 && !candidates(ctx).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            List<Card> pool = candidates(ctx);
            if (pool.isEmpty() || !askConfirm(ctx, "jianxiong", ctx.getDamage().getVictim(), pool.get(0))) {
                return;
            }
            List<Card> taken = new ArrayList<>();
            for (Card c : pool) {
                if (!cardUnclaimed(ctx.getState(), c)) {
                    continue;
                }
                ctx.getState().getDiscardPile().removeIf(x -> x.getUid() == c.getUid());
                ownerOf(ctx).getHand().add(c);
                taken.add(c);
            }
            if (!taken.isEmpty()) {
                ctx.getEngine().getSkillEngine().notifyCardGained(ownerOf(ctx), taken, "jianxiong");
            }
        }
    }

    static final class FanKuiSkill extends BaseGeneralSkill {
        FanKuiSkill() {
            super(47, "反馈", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx) || ownerOf(ctx).getHp() <= 0 || ctx.getDamage() == null) {
                return false;
            }
            if (ctx.getDamage().getVictim() == null
                    || ctx.getDamage().getVictim().getSeatId() != ownerOf(ctx).getSeatId()) {
                return false;
            }
            Player source = ctx.getDamage().getSource();
            return source != null && source.getSeatId() != ctx.getOwnerSeatId()
                    && !ctx.getEngine().cardsInHandAndEquip(source).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player source = ctx.getDamage().getSource();
            List<Card> pool = ctx.getEngine().cardsInHandAndEquip(source);
            if (pool.isEmpty() || !askConfirm(ctx, "fankui", source, pool.get(0))) {
                return;
            }
            pool = ctx.getEngine().cardsInHandAndEquip(source);
            if (pool.isEmpty()) {
                return;
            }
            RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                    Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), source.getSeatId(), owner.getSeatId(),
                            pool, 0, 1, Map.of("purpose", "fankui")));
            List<Card> picked = pickDistinct(pool, d.getSelectedCardUids(), 1);
            Card c = picked.isEmpty() ? pool.get(0) : picked.get(0);
            EquipSlot slot = null;
            for (EquipSlot es : EquipSlot.values()) {
                Optional<Equipment> eq = source.getEquipment(es);
                if (eq.isPresent() && eq.get().getCard().getUid() == c.getUid()) {
                    slot = es;
                    break;
                }
            }
            if (slot != null) {
                ctx.getEngine().removeEquipment(source, slot, "fankui", EquipDest.TO_RECEIVER_HAND, owner);
            } else if (source.getHand().remove(c)) {
                owner.getHand().add(c);
                ctx.getEngine().getSkillEngine().notifyCardLost(source, List.of(c), "fankui");
                ctx.getEngine().getSkillEngine().notifyCardGained(owner, List.of(c), "fankui");
                recordTransferTrace(ctx, source, List.of(c), List.of(owner.getSeatId()), "fankui", c);
            }
        }
    }

    static final class GuiCaiSkill extends BaseGeneralSkill {
        GuiCaiSkill() {
            super(48, "鬼才", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.JUDGE_REPLACE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getJudge() != null
                    && !ctx.getJudge().hasReplacedBy(ctx.getOwnerSeatId())
                    && !ownerOf(ctx).getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!askConfirm(ctx, "guicai", ctx.getJudge().getOwner(), owner.getHand().get(0))) {
                return;
            }
            List<Card> hand = List.copyOf(owner.getHand());
            RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                    Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), owner.getSeatId(),
                            ctx.getJudge().getOwner().getSeatId(), hand, 0, 1,
                            Map.of("purpose", "guicai_card")));
            List<Card> picked = pickDistinct(hand, d.getSelectedCardUids(), 1);
            if (picked.isEmpty()) {
                return;
            }
            Card c = picked.get(0);
            owner.getHand().remove(c);
            ctx.getJudge().replaceJudgeCard(c, owner.getSeatId());
            ctx.getEngine().getSkillEngine().notifyCardLost(owner, List.of(c), "guicai");
        }
    }

    static final class GangLieSkill extends BaseGeneralSkill {
        GangLieSkill() {
            super(49, "刚烈", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ownerOf(ctx).getHp() > 0 && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() == ownerOf(ctx) && ctx.getDamage().getAmount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player attacker = ctx.getDamage().getSource();
            if (!askConfirm(ctx, "ganglie", attacker, anchorCard(ctx, owner))) {
                return;
            }
            JudgeRunner.Result r = ctx.getEngine().runSkillJudge(owner, ctx.getDamage().getSourceCard(),
                    "ganglie", (flip, o) -> flip != null && flip.getSuit() != Suit.HEART);
            if (!r.success() || attacker == null || attacker.isDead()) {
                return;
            }
            if (attacker.getHand().size() >= 2) {
                List<Card> hand = List.copyOf(attacker.getHand());
                RequestDecision d = ctx.getEngine().askController(attacker.getSeatId(),
                        Request.of(RequestType.CHOOSE_CARDS, attacker.getSeatId(), owner.getSeatId(),
                                attacker.getSeatId(), hand, 0, 2, Map.of("purpose", "ganglie")));
                List<Card> drop = pickDistinct(hand, d.getSelectedCardUids(), 2);
                if (drop.size() == 2) {
                    ctx.getEngine().discardCardsOf(attacker, drop, "ganglie");
                    return;
                }
            }
            ctx.getEngine().dealDamage(attacker, owner, 1, "normal", null);
        }
    }

    static final class TuXiSkill extends BaseGeneralSkill {
        TuXiSkill() {
            super(44, "突袭", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DRAW_START);
        }

        private List<Player> validTargets(SkillContext ctx) {
            List<Player> out = new ArrayList<>();
            Player owner = ownerOf(ctx);
            for (Player p : ctx.getState().getSeats()) {
                if (p.getSeatId() != owner.getSeatId() && !p.isDead() && !p.getHand().isEmpty()) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getPhase() == Phase.DRAW && !ctx.getBoolean("skipDraw")
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                    && !validTargets(ctx).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!askConfirm(ctx, "tuxi", owner, anchorCard(ctx, owner))) {
                return;
            }
            List<Player> pool = validTargets(ctx);
            List<Player> chosenTargets = new ArrayList<>();
            if (!ctx.getTargetSeatIds().isEmpty()) {
                for (Integer sid : ctx.getTargetSeatIds()) {
                    for (Player p : pool) {
                        if (p.getSeatId() == sid && !chosenTargets.contains(p) && chosenTargets.size() < 2) {
                            chosenTargets.add(p);
                        }
                    }
                }
            }
            if (chosenTargets.isEmpty()) {
                for (Player p : pool) {
                    chosenTargets.add(p);
                    if (chosenTargets.size() >= 2) {
                        break;
                    }
                }
            }
            List<Card> allStolen = new ArrayList<>();
            for (Player t : chosenTargets) {
                if (t.getHand().isEmpty()) {
                    continue;
                }
                List<Card> th = List.copyOf(t.getHand());
                RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                        Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), t.getSeatId(), owner.getSeatId(),
                                th, 0, 1, Map.of("purpose", "tuxi_card")));
                List<Card> picked = pickDistinct(th, d.getSelectedCardUids(), 1);
                Card card = picked.isEmpty() ? th.get(0) : picked.get(0);
                moveCardBetweenHands(t, owner, card);
                ctx.getEngine().getSkillEngine().notifyCardLost(t, List.of(card), "tuxi");
                allStolen.add(card);
            }
            if (!allStolen.isEmpty()) {
                ctx.getEngine().getSkillEngine().notifyCardGained(owner, allStolen, "tuxi");
                List<Integer> fromSeats = new ArrayList<>();
                for (Player t : chosenTargets) {
                    fromSeats.add(t.getSeatId());
                }
                recordTransferTrace(ctx, owner, allStolen, fromSeats, "tuxi", allStolen.get(0));
                ctx.setFlag("skipDraw", true);
            }
        }
    }

    static final class LuoYiSkill extends BaseGeneralSkill {
        LuoYiSkill() {
            super(50, "裸衣", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DRAW_START,
                    TriggerTiming.DRAW_BUFFER, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null || owner.isDead()) {
                return false;
            }
            SkillState st = ctx.getSkillState();
            boolean active = st != null && st.getCounter("turn:luoyi", 0) > 0;
            if (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START) {
                return ctx.getPhase() == Phase.DRAW && !ctx.getBoolean("skipDraw") && !active
                        && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                return active && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext dc = ctx.getDamage();
                if (!active || dc == null || dc.getSource() == null || dc.getSource().getSeatId() != owner.getSeatId()
                        || dc.isPrevented() || dc.getSourceCard() == null) {
                    return false;
                }
                Card sc = dc.getSourceCard();
                return sc.isSha() || sc.getSpellId() == Card.SPELL_JUEDOU;
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START) {
                if (askConfirm(ctx, "luoyi", ownerOf(ctx), anchorCard(ctx, ownerOf(ctx)))) {
                    ctx.getSkillState().setCounter("turn:luoyi", 1);
                }
            } else if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                ctx.addNumeric("count", -1);
            } else if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().addAmount(1);
            }
        }
    }

    static final class TianDuSkill extends BaseGeneralSkill {
        TianDuSkill() {
            super(51, "天妒", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.JUDGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getJudge() == null || ctx.getJudge().getOwner() == null
                    || ctx.getJudge().getOwner().getSeatId() != owner.getSeatId()) {
                return false;
            }
            Card eff = ctx.getJudge().getEffectiveFlipped();
            return eff != null && containsUid(ctx.getState().getDiscardPile(), eff.getUid());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Card eff = ctx.getJudge().getEffectiveFlipped();
            if (!askConfirm(ctx, "tiandu", owner, eff)) {
                return;
            }
            List<Card> pile = ctx.getState().getDiscardPile();
            Card found = null;
            for (Card c : pile) {
                if (c.getUid() == eff.getUid()) {
                    found = c;
                    break;
                }
            }
            if (found != null && pile.remove(found)) {
                owner.getHand().add(found);
                ctx.getEngine().getSkillEngine().notifyCardGained(owner, List.of(found), "tiandu");
            }
        }
    }

    static final class YiJiSkill extends BaseGeneralSkill {
        YiJiSkill() {
            super(52, "遗计", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ownerOf(ctx).getHp() > 0 && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() == ownerOf(ctx) && ctx.getDamage().getAmount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!askConfirm(ctx, "yiji", owner, anchorCard(ctx, owner))) {
                return;
            }
            int times = Math.min(32, ctx.getDamage().getAmount());
            List<Integer> specified = new ArrayList<>();
            Object sr = ctx.get("yijiReceivers");
            if (sr instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Integer i) {
                        specified.add(i);
                    }
                }
            }
            int seq = 0;
            for (int t = 0; t < times; t++) {
                if (owner.isDead() || owner.getHp() <= 0 || ctx.getState().isGameOver()) {
                    break;
                }
                List<Card> two = ctx.getEngine().revealFromDrawPile(2);
                for (Card c : two) {
                    Player to = pickReceiver(ctx, owner, specified, seq++);
                    if (to == null || to.isDead()) {
                        to = owner;
                    }
                    to.getHand().add(c);
                    ctx.getEngine().getSkillEngine().notifyCardGained(to, List.of(c), "yiji");
                    recordTransferTrace(ctx, owner, List.of(c), List.of(to.getSeatId()), "yiji", c);
                }
            }
        }

        private Player pickReceiver(SkillContext ctx, Player owner, List<Integer> specified, int index) {
            if (index < specified.size()) {
                return ctx.getState().getSeatById(specified.get(index));
            }
            List<Player> alive = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    alive.add(p);
                }
            }
            if (alive.isEmpty()) {
                return owner;
            }
            // AI 固定简单策略：一张给自己、一张给存活座位序下一位（交替确定性，不碰随机源）
            if (index % 2 == 0) {
                return owner;
            }
            int idx = alive.indexOf(owner);
            return alive.get((Math.max(0, idx) + 1) % alive.size());
        }
    }

    static final class QingGuoSkill extends BaseGeneralSkill {
        QingGuoSkill() {
            super(46, "倾国", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null || ctx.getNumeric("convertSpellId", -1) != Card.SPELL_SHAN
                    || ctx.getActor() == null || ctx.getActor().getSeatId() != ctx.getOwnerSeatId()) {
                return false;
            }
            for (Card c : owner.getHand()) {
                if (c.isBlack()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(46, "qingguo", ctx.getOwnerSeatId(),
                    Card.SPELL_SHAN, "闪", "normal", false, "black", null, 1));
        }
    }

    static final class LuoShenSkill extends BaseGeneralSkill {
        LuoShenSkill() {
            super(45, "洛神", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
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
            if (!askConfirm(ctx, "luoshen", owner, anchorCard(ctx, owner))) {
                return;
            }
            List<Card> blacks = new ArrayList<>();
            for (int i = 0; i < 128; i++) {
                JudgeRunner.Result r = ctx.getEngine().runSkillJudge(owner, null, "luoshen",
                        (flip, o) -> flip != null && flip.isBlack());
                Card eff = r.effectiveFlipped();
                if (eff != null && eff.isBlack() && cardUnclaimed(ctx.getState(), eff)) {
                    blacks.add(eff);
                    continue;
                }
                break;
            }
            List<Card> gained = new ArrayList<>();
            for (Card c : blacks) {
                List<Card> pile = ctx.getState().getDiscardPile();
                for (Card p : pile) {
                    if (p.getUid() == c.getUid()) {
                        pile.remove(p);
                        owner.getHand().add(p);
                        gained.add(p);
                        break;
                    }
                }
            }
            if (!gained.isEmpty()) {
                ctx.getEngine().getSkillEngine().notifyCardGained(owner, gained, "luoshen");
            }
        }
    }

    private static boolean containsUid(List<Card> list, int uid) {
        for (Card c : list) {
            if (c.getUid() == uid) {
                return true;
            }
        }
        return false;
    }

    /** 护驾(43)：主公技，其他魏势力(country=1)角色可代主公使用或打出闪。 */
    static final class HuJiaSkill extends BaseGeneralSkill {
        static final int WEI_COUNTRY = 1;

        HuJiaSkill() {
            super(43, "护驾", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.TRIGGERED), 20,
                    TriggerTiming.LORD_SKILL_REQUEST);
        }

        private List<Player> weiMates(SkillContext ctx, Player lord) {
            List<Player> out = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (p.getSeatId() != lord.getSeatId() && !p.isDead() && p.getCountry() == WEI_COUNTRY) {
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
                    && "proxy_shan".equals(ctx.getPurpose())
                    && ctx.getNumeric("targetSpellId", Card.SPELL_SHAN) == Card.SPELL_SHAN
                    && !weiMates(ctx, lord).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player lord = ownerOf(ctx);
            int needed = Math.max(1, ctx.getNumeric("needed", 1));
            List<CardOffer> offers = new ArrayList<>();
            for (Player mate : weiMates(ctx, lord)) {
                if (offers.size() >= needed) {
                    break;
                }
                List<Card> shans = new ArrayList<>();
                for (Card c : mate.getHand()) {
                    if (c.isShan()) {
                        shans.add(c);
                    }
                }
                if (shans.isEmpty()) {
                    continue;
                }
                TreeMap<String, String> attrs = new TreeMap<>();
                attrs.put("purpose", "hujia");
                attrs.put("lordSeat", String.valueOf(lord.getSeatId()));
                Request req = Request.of(RequestType.SHAN, mate.getSeatId(), lord.getSeatId(),
                        lord.getSeatId(), shans, 0, 1, attrs);
                RequestDecision d = ctx.getEngine().askController(mate.getSeatId(), req);
                List<Card> chosen = pickDistinct(shans, d.getSelectedCardUids(), 1);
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
}
