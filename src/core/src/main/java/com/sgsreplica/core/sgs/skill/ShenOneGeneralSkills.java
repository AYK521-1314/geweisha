package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** B1-3a 神将 201-204（神关羽/神吕蒙/神周瑜/神诸葛亮）9 个初始 SpellId 实现。 */
final class ShenOneGeneralSkills {
    private ShenOneGeneralSkills() {
    }

    /** 武神(3645)：红桃手牌视为杀；红桃杀无距离次数限制且造成伤害后摸 1。 */
    static final class WuShenSkill extends AbstractShenSkill {
        WuShenSkill() {
            super(ShenSkillIds.WU_SHEN, "武神", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.CARD_CONVERT, TriggerTiming.CARD_LIMIT,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && (ctx.getTiming() == TriggerTiming.CARD_CONVERT
                    || ctx.getTiming() == TriggerTiming.CARD_LIMIT || ctx.getDamage() != null);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_CONVERT) {
                if (ctx.getOwnerSeatId() != owner.getSeatId()) {
                    return;
                }
                ShenSkillSupport.addConversionRule(ctx, new ConversionRule(ShenSkillIds.WU_SHEN, "wushen",
                        owner.getSeatId(), Card.SPELL_SHA, "杀", "normal", false,
                        null, null, 1, Suit.HEART));
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                Card c = ctx.getCard();
                if (c == null || c.getEffectiveSuit() != Suit.HEART) {
                    return;
                }
                if ("sha_limit".equals(ctx.getPurpose())) {
                    ctx.setFlag("unlimitedSha", true);
                } else if ("sha_distance".equals(ctx.getPurpose())) {
                    ctx.setFlag("shaDistanceUnlimited", true);
                }
                return;
            }
            DamageContext dmg = ctx.getDamage();
            if (dmg == null || dmg.getAmount() <= 0) {
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                Card sc = dmg.getSourceCard();
                if (dmg.getSource() == owner && dmg.getVictim() != owner && sc != null
                        && sc.getEffectiveSuit() == Suit.HEART && sc.isSha()) {
                    ctx.getState().setGlobalMark("tm:wsHeart:" + sc.getUid(), 1);
                }
            } else if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                Card sc = dmg.getSourceCard();
                if (dmg.getSource() == owner && dmg.getVictim() != owner && sc != null
                        && ctx.getState().getGlobalMark("tm:wsHeart:" + sc.getUid()) > 0) {
                    ctx.getState().setGlobalMark("tm:wsHeart:" + sc.getUid(), 0);
                    engine.drawCards(owner, 1);
                }
            }
        }
    }

    /** 武魂(3646)：造成/受到伤害给受伤角色/来源加梦魇；死亡时对最多梦魇者判定，非桃/桃园直接死。 */
    static final class WuHunSkill extends AbstractShenSkill {
        WuHunSkill() {
            super(ShenSkillIds.WU_HUN, "武魂", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.PLAYER_DEATH) {
                return ctx.getTarget() != null && ctx.getTarget().getSeatId() == ctx.getOwnerSeatId();
            }
            return aliveOwner(ctx) && ctx.getDamage() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext dmg = ctx.getDamage();
                if (dmg == null || dmg.getAmount() <= 0) {
                    return;
                }
                if (dmg.getSource() == owner && dmg.getVictim() != null && dmg.getVictim() != owner) {
                    dmg.getVictim().addMark(ShenSkillSupport.MARK_MENGYAN, dmg.getAmount());
                } else if (dmg.getVictim() == owner && dmg.getSource() != null && dmg.getSource() != owner) {
                    dmg.getSource().addMark(ShenSkillSupport.MARK_MENGYAN, dmg.getAmount());
                }
                return;
            }
            if (ctx.getTarget() == null || ctx.getTarget().getSeatId() != owner.getSeatId()) {
                return;
            }
            List<Player> marked = new ArrayList<>();
            int max = 0;
            for (Player p : allAlive(ctx.getState())) {
                if (p.getSeatId() == owner.getSeatId()) {
                    continue;
                }
                int n = p.getMark(ShenSkillSupport.MARK_MENGYAN);
                if (n > max) {
                    max = n;
                    marked.clear();
                    marked.add(p);
                } else if (n > 0 && n == max) {
                    marked.add(p);
                }
            }
            if (marked.isEmpty()) {
                return;
            }
            List<Integer> picked = seats(engine, ctx, "sn_wuhun_seat", marked, 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Player target = ctx.getState().getSeatById(picked.get(0));
            if (target != null && !target.isDead()) {
                engine.runDirectDeathJudgeOnce("wuhun:" + owner.getSeatId(), target, null, "wuhun",
                        ctx.getNumeric("killerSeatId", -1),
                        (flip, p) -> !flip.isTao() && !"桃园结义".equals(flip.getName()));
            }
        }
    }

    /** 涉猎(303)：摸牌阶段开始可放弃摸牌，亮 5 张拿不同花色各 1，余牌弃置。 */
    static final class SheLieSkill extends AbstractShenSkill {
        SheLieSkill() {
            super(ShenSkillIds.SHE_LIE, "涉猎", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_DRAW_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isOwnerEvent(ctx, ctx.getActor());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            if (!yes(engine, ctx, "sn_shelie", owner, ShenSkillSupport.anchorCard(engine, owner))) {
                return;
            }
            ctx.setFlag("skipDraw", true);
            List<Card> revealed = engine.revealFromDrawPile(5);
            Map<Suit, Card> keepBySuit = new EnumMap<>(Suit.class);
            for (Card c : revealed) {
                keepBySuit.putIfAbsent(c.getEffectiveSuit(), c);
            }
            List<Card> kept = new ArrayList<>(keepBySuit.values());
            kept.sort(Comparator.comparingInt(Card::getUid));
            for (Card c : revealed) {
                if (kept.contains(c)) {
                    owner.getHand().add(c);
                } else {
                    engine.getState().getDiscardPile().add(c);
                    engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, owner.getSeatId(), 0, c, 1,
                            Map.of("action", "shelie_discard")));
                }
            }
            engine.getSkillEngine().notifyCardGained(owner, kept, "shelie");
        }
    }

    /** 攻心(304)：出牌阶段限 1 次，看其他角色手牌并展示 1 红桃弃置或置顶。 */
    static final class GongXinSkill extends AbstractShenSkill {
        GongXinSkill() {
            super(ShenSkillIds.GONG_XIN, "攻心", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerPlayStage(ctx, owner) && "sn_gongxin".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":304") == 0
                    && !othersAlive(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            List<Integer> picked = seats(engine, ctx, "sn_seat:gongxin",
                    othersAlive(ctx.getState(), owner), 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Player target = ctx.getState().getSeatById(picked.get(0));
            if (target == null || target.isDead()) {
                return;
            }
            List<Card> hearts = new ArrayList<>();
            for (Card c : target.getHand()) {
                if (c.getEffectiveSuit() == Suit.HEART) {
                    hearts.add(c);
                }
            }
            if (hearts.isEmpty()) {
                return;
            }
            YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), ShenSkillIds.GONG_XIN);
            List<Card> shown = cards(engine, ctx, "sn_gongxin_show", hearts, 1, 1);
            if (shown.isEmpty()) {
                return;
            }
            Card c = shown.get(0);
            String choice = opt(engine, ctx, "sn_opt:gongxin", List.of("discard", "top"), c);
            if ("top".equals(choice)) {
                engine.putCardToDrawPileTop(c, owner, "gongxin");
            } else {
                engine.discardPlayerCard(target, c, "gongxin");
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 琴音(305)：弃牌阶段结束时若弃过至少 2 张手牌，全体各回 1 或各失去 1 体力。 */
    static final class QinYinSkill extends AbstractShenSkill {
        QinYinSkill() {
            super(ShenSkillIds.QIN_YIN, "琴音", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.DISCARD
                    && ctx.getCards() != null && ctx.getCards().size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            String choice = opt(engine, ctx, "sn_opt:qinyin", List.of("heal", "lose"),
                    ShenSkillSupport.anchorCard(engine, owner));
            for (Player p : allAlive(ctx.getState())) {
                if ("lose".equals(choice)) {
                    engine.loseHp(p, 1, "qinyin");
                } else {
                    engine.recoverHp(p, owner, 1, "qinyin");
                }
            }
        }
    }

    /** 业炎(306)：限定技，选 1~3 名角色至多共 3 点火焰伤害；单目标 >=2 须弃 4 异色花手牌并失去 3 体力。 */
    static final class YeYanSkill extends AbstractShenSkill {
        YeYanSkill() {
            super(ShenSkillIds.YE_YAN, "业炎", EnumSet.of(SkillTag.LIMITED), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isOwnerPlayStage(ctx, owner(ctx)) && "sn_yeyan".equals(ctx.getPurpose())
                    && limitedAvailable(ctx)
                    && !othersAlive(ctx.getState(), owner(ctx)).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            List<Integer> picked = seats(engine, ctx, "sn_multiSeat:yeyan",
                    othersAlive(ctx.getState(), owner), 1, 3);
            if (picked.isEmpty()) {
                return;
            }
            List<Player> targets = new ArrayList<>();
            for (Integer sid : picked) {
                Player p = ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead()) {
                    targets.add(p);
                }
            }
            if (targets.isEmpty()) {
                return;
            }
            markLimitedUsed(ctx);
            ctx.setFlag("handled", true);
            String mode = opt(engine, ctx, "sn_opt:yeyan", List.of("safe", "burst"),
                    ShenSkillSupport.anchorCard(engine, owner));
            List<Card> fourSuits = burstCostCards(owner);
            if ("burst".equals(mode) && fourSuits.size() == 4 && owner.getHp() > 3) {
                for (Card c : fourSuits) {
                    engine.discardPlayerCard(owner, c, "yeyan_cost");
                }
                engine.loseHp(owner, 3, "yeyan_cost");
                if (!owner.isDead()) {
                    engine.dealDamage(targets.get(0), owner, 3, "fire", null);
                }
                return;
            }
            for (Player t : targets) {
                engine.dealDamage(t, owner, 1, "fire", null);
            }
        }

        private static List<Card> burstCostCards(Player owner) {
            Map<Suit, Card> bySuit = new TreeMap<>();
            for (Card c : owner.getHand()) {
                bySuit.putIfAbsent(c.getEffectiveSuit(), c);
            }
            return new ArrayList<>(bySuit.values());
        }
    }

    /** 七星(307)：起始 11 选 4，其余背面朝上作【星】；摸牌阶段结束可用手牌等量换星。 */
    static final class QiXingSkill extends AbstractShenSkill {
        QiXingSkill() {
            super(ShenSkillIds.QI_XING, "七星", EnumSet.of(SkillTag.LOCKED), 5,
                    TriggerTiming.INITIAL_DEAL, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.INITIAL_DEAL) {
                return ctx.getTarget() != null && ctx.getTarget().getSeatId() == ctx.getOwnerSeatId();
            }
            return ctx.getPhase() == Phase.DRAW && isOwnerEvent(ctx, ctx.getActor());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.INITIAL_DEAL) {
                engine.drawCards(owner, 7);
                List<Card> kept = cards(engine, ctx, "sn_qixing_keep", owner.getHand(), 4, 4);
                for (Card c : new ArrayList<>(owner.getHand())) {
                    if (kept.stream().noneMatch(k -> k.getUid() == c.getUid())) {
                        engine.putCardOutside(owner, ShenSkillIds.QI_XING, c, "qixing_star");
                    }
                }
                engine.setOutsideGroupFaceDown(owner, ShenSkillIds.QI_XING, true);
                return;
            }
            List<Card> stars = owner.getOutsideCardsForSkill(ShenSkillIds.QI_XING);
            if (stars.isEmpty() || owner.getHand().isEmpty()) {
                return;
            }
            if (!yes(engine, ctx, "sn_qixing_swap", owner, ShenSkillSupport.anchorCard(engine, owner))) {
                return;
            }
            int cap = Math.min(owner.getHand().size(), stars.size());
            List<Card> handOut = cards(engine, ctx, "sn_qixing_hand", owner.getHand(), 1, cap);
            if (handOut.isEmpty()) {
                return;
            }
            List<Card> starIn = cards(engine, ctx, "sn_qixing_star", stars, handOut.size(), handOut.size());
            if (starIn.size() < handOut.size()) {
                return;
            }
            for (Card c : handOut) {
                engine.putCardOutside(owner, ShenSkillIds.QI_XING, c, "qixing_swap");
            }
            for (Card c : starIn) {
                engine.takeCardFromOutside(owner, ShenSkillIds.QI_XING, c, "qixing_swap");
            }
            engine.setOutsideGroupFaceDown(owner, ShenSkillIds.QI_XING, true);
        }
    }

    /** 狂风(308)：结束阶段弃 1 星令目标下回合开始前所受火伤 +1。 */
    static final class KuangFengSkill extends AbstractShenSkill {
        KuangFengSkill() {
            super(ShenSkillIds.KUANG_FENG, "狂风", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.TURN_START, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.END
                        && !owner(ctx).getOutsideCardsForSkill(ShenSkillIds.QI_XING).isEmpty();
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return isOwnerEvent(ctx, ctx.getActor())
                        && hasMarkPrefix(ctx.getState(), ShenSkillSupport.KUANG_FENG + ctx.getOwnerSeatId() + ":");
            }
            return ctx.getDamage() != null && hasAnyActiveMark(ctx.getState(), ShenSkillSupport.KUANG_FENG);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            GameEngine engine = ctx.getEngine();
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                clearMarkPrefix(st, ShenSkillSupport.KUANG_FENG + owner.getSeatId() + ":");
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext dmg = ctx.getDamage();
                if (dmg == null || dmg.getVictim() == null || !"fire".equals(dmg.getNature())) {
                    return;
                }
                if (hasActiveMark(st, ShenSkillSupport.KUANG_FENG, dmg.getVictim().getSeatId())) {
                    dmg.addAmount(1);
                }
                return;
            }
            if (!yes(engine, ctx, "sn_kuangfeng", owner, ShenSkillSupport.anchorCard(engine, owner))) {
                return;
            }
            List<Card> stars = cards(engine, ctx, "sn_kuangfeng_star",
                    owner.getOutsideCardsForSkill(ShenSkillIds.QI_XING), 1, 1);
            if (stars.isEmpty()) {
                return;
            }
            List<Integer> picked = seats(engine, ctx, "sn_seat:kuangfeng", allAlive(st), 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            engine.discardOutsideCard(owner, ShenSkillIds.QI_XING, stars.get(0), "kuangfeng");
            st.setGlobalMark(ShenSkillSupport.KUANG_FENG + owner.getSeatId() + ":" + picked.get(0), 1);
        }
    }

    /** 大雾(309)：结束阶段弃至少 1 星令等量角色下回合开始前非雷电伤害防止。 */
    static final class DaWuSkill extends AbstractShenSkill {
        DaWuSkill() {
            super(ShenSkillIds.DA_WU, "大雾", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.TURN_START, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.END
                        && !owner(ctx).getOutsideCardsForSkill(ShenSkillIds.QI_XING).isEmpty();
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return isOwnerEvent(ctx, ctx.getActor())
                        && hasMarkPrefix(ctx.getState(), ShenSkillSupport.DA_WU + ctx.getOwnerSeatId() + ":");
            }
            return ctx.getDamage() != null && hasAnyActiveMark(ctx.getState(), ShenSkillSupport.DA_WU);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            GameEngine engine = ctx.getEngine();
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                clearMarkPrefix(st, ShenSkillSupport.DA_WU + owner.getSeatId() + ":");
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext dmg = ctx.getDamage();
                if (dmg == null || dmg.getVictim() == null || "fire".equals(dmg.getNature())
                        || "thunder".equals(dmg.getNature())) {
                    return;
                }
                if (hasActiveMark(st, ShenSkillSupport.DA_WU, dmg.getVictim().getSeatId())) {
                    dmg.prevent();
                }
                return;
            }
            if (!yes(engine, ctx, "sn_dawu", owner, ShenSkillSupport.anchorCard(engine, owner))) {
                return;
            }
            List<Card> stars = owner.getOutsideCardsForSkill(ShenSkillIds.QI_XING);
            int cap = Math.min(stars.size(), allAlive(st).size());
            List<Card> chosenStars = cards(engine, ctx, "sn_dawu_star", stars, 1, cap);
            if (chosenStars.isEmpty()) {
                return;
            }
            List<Integer> picked = seats(engine, ctx, "sn_multiSeat:dawu", allAlive(st),
                    chosenStars.size(), chosenStars.size());
            if (picked.size() < chosenStars.size()) {
                return;
            }
            for (Card star : chosenStars) {
                engine.discardOutsideCard(owner, ShenSkillIds.QI_XING, star, "dawu");
            }
            for (Integer sid : picked) {
                st.setGlobalMark(ShenSkillSupport.DA_WU + owner.getSeatId() + ":" + sid, 1);
            }
        }
    }

    static boolean hasMarkPrefix(GameState state, String prefix) {
        if (state == null) {
            return false;
        }
        for (String k : state.getGlobalMarks().keySet()) {
            if (k.startsWith(prefix) && state.getGlobalMark(k) > 0) {
                return true;
            }
        }
        return false;
    }

    static void clearMarkPrefix(GameState state, String prefix) {
        if (state == null) {
            return;
        }
        for (String k : new ArrayList<>(state.getGlobalMarks().keySet())) {
            if (k.startsWith(prefix)) {
                state.setGlobalMark(k, 0);
            }
        }
    }

    static boolean hasActiveMark(GameState state, String prefix, int targetSeat) {
        if (state == null) {
            return false;
        }
        for (Map.Entry<String, Integer> en : state.getGlobalMarks().entrySet()) {
            if (en.getKey().startsWith(prefix) && en.getKey().endsWith(":" + targetSeat)
                    && en.getValue() != null && en.getValue() > 0) {
                int src = parseSourceSeat(en.getKey(), prefix);
                Player p = src > 0 ? state.getSeatById(src) : null;
                if (p != null && !p.isDead()) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean hasAnyActiveMark(GameState state, String prefix) {
        if (state == null) {
            return false;
        }
        for (Map.Entry<String, Integer> en : state.getGlobalMarks().entrySet()) {
            if (en.getKey().startsWith(prefix) && en.getValue() != null && en.getValue() > 0) {
                int src = parseSourceSeat(en.getKey(), prefix);
                Player p = src > 0 ? state.getSeatById(src) : null;
                if (p != null && !p.isDead()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int parseSourceSeat(String key, String prefix) {
        try {
            return Integer.parseInt(key.substring(prefix.length(), key.lastIndexOf(':')));
        } catch (NumberFormatException | IndexOutOfBoundsException ignored) {
            return -1;
        }
    }
}
