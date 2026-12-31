package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.TrickRules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** B1-3b 第一组神武技能：213 神姜维、214 神马超、215 神张飞、216 神张角。 */
final class ShenFourOneSkills {
    private ShenFourOneSkills() {
    }

    private static boolean isPointTrackedDiscardReason(String reason) {
        if (reason == null) {
            return true;
        }
        String r = reason.toLowerCase(java.util.Locale.ROOT);
        return !r.contains("sha") && !r.contains("play") && !r.contains("convert") && !r.contains("use");
    }

    private static boolean isMultiTargetTrick(Card c) {
        if (c == null) {
            return false;
        }
        int sp = c.getOriginalSpellId();
        return sp == Card.SPELL_NANMAN || sp == Card.SPELL_WANJIAN || sp == Card.SPELL_WUGU || sp ==
                Card.SPELL_TAOYUAN;
    }

    /** 322 天任：非使用入弃牌堆的基本/普通锦囊牌攒天任标记，达到体力上限减等量加 1 上限摸 2。 */
    static final class TianRenSkill extends AbstractShenSkill {
        TianRenSkill() {
            super(ShenFourSkillIds.TIAN_REN, "天任", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx) || ctx.getTiming() != TriggerTiming.CARD_LOST || ctx.getCards() == null) {
                return false;
            }
            GameState st = ctx.getState();
            for (Card c : ctx.getCards()) {
                if (ShenFourSupport.isBasicOrNormalTrick(c) && ShenFourSupport.inDiscardPile(st, c)
                        && isPointTrackedDiscardReason(ctx.getPurpose())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            int add = 0;
            for (Card c : ctx.getCards()) {
                if (ShenFourSupport.isBasicOrNormalTrick(c) && ShenFourSupport.inDiscardPile(ctx.getState(), c)
                        && isPointTrackedDiscardReason(ctx.getPurpose())) {
                    add++;
                }
            }
            if (add <= 0) {
                return;
            }
            owner.addMark(ShenFourSupport.MARK_TIANREN, add);
            int guard = 0;
            while (owner.getMaxHp() > 0 && owner.getMark(ShenFourSupport.MARK_TIANREN) >= owner.getMaxHp()
                    && guard++ < 20) {
                owner.addMark(ShenFourSupport.MARK_TIANREN, -owner.getMaxHp());
                ctx.getEngine().modifyMaxHp(owner, 1, "tianren");
                ctx.getEngine().drawCards(owner, 2);
            }
        }
    }

    /** 323 九伐：每回合累计九张不同牌名后亮九张，取点数重复的牌各一张。 */
    static final class JiuFaSkill extends AbstractShenSkill {
        JiuFaSkill() {
            super(ShenFourSkillIds.JIU_FA, "九伐", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_SETTLED, TriggerTiming.CARD_TO_DISCARD);
        }

        private boolean countsEvent(SkillContext ctx) {
            if (!aliveOwner(ctx) || ctx.getCard() == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_SETTLED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
            }
            return "respond_shan".equals(ctx.getPurpose()) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return countsEvent(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            int uid = ctx.getCard().getUid();
            String seenKey = "tm:jfSeen" + uid;
            if (st.getGlobalMark(seenKey) > 0) {
                return;
            }
            st.setGlobalMark(seenKey, 1);
            String nameKey = "tm:jfNm:" + owner.getSeatId() + ":" + Math.abs(ctx.getCard().getName().hashCode());
            String cntKey = "tm:jfCnt:" + owner.getSeatId();
            if (st.getGlobalMark(nameKey) == 0) {
                st.setGlobalMark(nameKey, 1);
                st.addGlobalMark(cntKey, 1);
            }
            if (st.getGlobalMark(cntKey) < 9) {
                return;
            }
            st.setGlobalMark(cntKey, 0);
            if (!yes(ctx.getEngine(), ctx, "jiufa", owner, ctx.getCard())) {
                return;
            }
            int n = Math.min(9, st.getDrawPile().size());
            List<Card> nine = st.getDrawPile().draw(n);
            Map<Integer, List<Card>> byPoint = new TreeMap<>();
            for (Card c : nine) {
                byPoint.computeIfAbsent(c.getNumber(), k -> new ArrayList<>()).add(c);
            }
            List<Card> gained = new ArrayList<>();
            List<Card> toDiscard = new ArrayList<>();
            for (List<Card> group : byPoint.values()) {
                if (group.size() >= 2) {
                    group.sort(Comparator.comparingInt(Card::getUid));
                    gained.add(group.get(0));
                    toDiscard.addAll(group.subList(1, group.size()));
                } else {
                    toDiscard.addAll(group);
                }
            }
            owner.getHand().addAll(gained);
            st.getDiscardPile().addAll(toDiscard);
            if (!gained.isEmpty()) {
                ctx.getEngine().getSkillEngine().notifyCardGained(owner, List.copyOf(gained), "jiufa");
            }
            ShenSkillSupport.publishSkillEffect(ctx.getEngine(), owner.getSeatId(), "jiufa_gain", gained.size(),
                    Map.of());
        }
    }

    /** 324 平襄：限定技减 9 上限视为至多九张火杀，失去九伐且手牌上限改为体力上限。 */
    static final class PingXiangSkill extends AbstractShenSkill {
        PingXiangSkill() {
            super(ShenFourSkillIds.PING_XIANG, "平襄",
                    EnumSet.of(SkillTag.LIMITED, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return aliveOwner(ctx) && owner.getMark("pxMaxAsHand") == 1
                        && "hand_limit".equals(ctx.getPurpose());
            }
            return isOwnerPlayStage(ctx, owner) && "sn_pingxiang".equals(ctx.getPurpose())
                    && limitedAvailable(ctx) && owner.getMaxHp() > 9 && !othersAlive(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setNumeric("handLimit", owner.getMaxHp());
                return;
            }
            if (!limitedAvailable(ctx)) {
                return;
            }
            markLimitedUsed(ctx);
            ctx.getEngine().modifyMaxHp(owner, -9, "pingxiang");
            owner.setMark("pxMaxAsHand", 1);
            ctx.getEngine().getSkillEngine().removeGeneralSkill(owner.getSeatId(), ShenFourSkillIds.JIU_FA);
            int depthGuard = 0;
            for (int i = 0; i < 9 && !owner.isDead() && !ctx.getState().isGameOver(); i++) {
                List<Player> targets = othersAlive(ctx.getState(), owner);
                if (targets.isEmpty() || depthGuard++ > 9) {
                    break;
                }
                List<Integer> picked = seats(ctx.getEngine(), ctx, "sn_seat:pingxiang", targets, 1, 1);
                Player t = picked.isEmpty() ? targets.get(0) : ctx.getState().getSeatById(picked.get(0));
                if (t == null || t.isDead()) {
                    t = targets.get(0);
                }
                ctx.getEngine().playSkillVirtualSha(owner, t, "fire", "pingxiang");
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 325 狩骊：开局全员按序随机坐骑；进攻马/防御马转化杀闪与失去坐骑惩罚。 */
    static final class ShouLiSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private PredicateHolder vetoHolder;

        private static final class PredicateHolder {
            java.util.function.Predicate<SkillBinding> rule;
        }

        ShouLiSkill() {
            super(ShenFourSkillIds.SHOU_LI, "狩骊", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.CARD_CONVERT, TriggerTiming.CARD_LIMIT,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.TURN_END);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            vetoHolder = new PredicateHolder();
            vetoHolder.rule = b -> b.getSkill().tags() != null
                    && !b.getSkill().tags().contains(SkillTag.LOCKED)
                    && engine.gameEngine().getState() != null
                    && engine.gameEngine().getState().getGlobalMark("slNl:" + b.getOwnerSeatId()) > 0;
            engine.addSkillVetoRule(vetoHolder.rule);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (vetoHolder != null) {
                engine.removeSkillVetoRule(vetoHolder.rule);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            switch (ctx.getTiming()) {
                case GAME_START -> {
                    return aliveOwner(ctx) && ctx.getState().getGlobalMark("slInit:" + owner.getSeatId()) == 0;
                }
                case CARD_CONVERT -> {
                    return aliveOwner(ctx) && ctx.getOwnerSeatId() == owner.getSeatId()
                            && (ctx.getNumeric("convertSpellId", -1) == Card.SPELL_SHA
                            || ctx.getNumeric("convertSpellId", -1) == Card.SPELL_SHAN);
                }
                case CARD_LIMIT -> {
                    return aliveOwner(ctx) && ctx.getActor() != null
                            && ctx.getActor().getSeatId() == owner.getSeatId() && "sha_limit".equals(ctx.getPurpose())
                            && ctx.getCard() != null && "shouli".equals(ctx.getCard().getConvertSkill());
                }
                case DAMAGE_BEFORE -> {
                    return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getVictim() != null
                            && ctx.getState().getGlobalMark("tm:slDmg:"
                            + ctx.getDamage().getVictim().getSeatId()) > 0;
                }
                case TURN_END -> {
                    return aliveOwner(ctx) && hasPrefix(ctx.getState(), "slNl:");
                }
                default -> {
                    return false;
                }
            }
        }

        private static boolean hasPrefix(GameState st, String prefix) {
            for (String k : st.getGlobalMarks().keySet()) {
                if (k.startsWith(prefix)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            GameEngine e = ctx.getEngine();
            switch (ctx.getTiming()) {
                case GAME_START -> {
                    st.setGlobalMark("slInit:" + owner.getSeatId(), 1);
                    equipHorsesFromDeck(e, owner);
                }
                case CARD_CONVERT -> {
                    if (ctx.getNumeric("convertSpellId", -1) == Card.SPELL_SHA) {
                        addConversionRule(ctx, new ConversionRule(ShenFourSkillIds.SHOU_LI, "shouli",
                                owner.getSeatId(), Card.SPELL_SHA, "杀", "normal", true, null, null, 1)
                                .withCardPredicate(c -> c.equipSlotOrNull() == EquipSlot.HORSE_MINUS));
                    } else {
                        addConversionRule(ctx, new ConversionRule(ShenFourSkillIds.SHOU_LI, "shouli",
                                owner.getSeatId(), Card.SPELL_SHAN, "闪", "normal", true, null, null, 1)
                                .withCardPredicate(c -> c.equipSlotOrNull() == EquipSlot.HORSE_PLUS));
                    }
                }
                case CARD_LIMIT -> ctx.setFlag("unlimitedSha", true);
                case DAMAGE_BEFORE -> {
                    ctx.getDamage().addAmount(1);
                    ctx.getDamage().setNature("thunder");
                }
                case TURN_END -> ShenFourSupport.clearGlobalPrefix(st, "slNl:");
                default -> {
                }
            }
        }

        private static void equipHorsesFromDeck(GameEngine e, Player owner) {
            GameState st = e.getState();
            List<Card> horses = new ArrayList<>();
            for (Card c : st.getDrawPile().snapshot()) {
                EquipSlot es = c.equipSlotOrNull();
                if (es == EquipSlot.HORSE_MINUS || es == EquipSlot.HORSE_PLUS) {
                    horses.add(c);
                }
            }
            List<Player> order = new ArrayList<>();
            List<Player> seats = st.getSeats();
            int ownerIdx = seats.indexOf(owner);
            for (int i = 1; i <= seats.size(); i++) {
                Player p = seats.get((ownerIdx + i) % seats.size());
                if (!p.isDead()) {
                    order.add(p);
                }
            }
            int equipped = 0;
            for (Player p : order) {
                List<Card> pool = new ArrayList<>();
                for (Card c : horses) {
                    EquipSlot es = c.equipSlotOrNull();
                    if (es != null && p.getEquipment(es).isEmpty() && st.getDrawPile().removeCard(c)) {
                        pool.add(c);
                        break;
                    }
                }
                if (!pool.isEmpty()) {
                    Card h = pool.get(0);
                    p.equip(TrickRules.toEquipment(h));
                    equipped++;
                }
            }
            e.getSkillEngine().syncEquipmentSkills();
            ShenSkillSupport.publishSkillEffect(e, owner.getSeatId(), "shouli_init", equipped, Map.of());
        }

        /** 直接以场上一张坐骑当杀/闪使用或打出的原子入口（供测试与特殊结算调用）。 */
        static boolean useFieldHorse(GameEngine e, Player maChao, Player horseOwner, EquipSlot slot,
                                     Player shaTarget, boolean asSha) {
            if (e == null || maChao == null || horseOwner == null || slot == null) {
                return false;
            }
            if (asSha && slot != EquipSlot.HORSE_MINUS || !asSha && slot != EquipSlot.HORSE_PLUS) {
                return false;
            }
            var eq = horseOwner.getEquipment(slot);
            if (eq.isEmpty()) {
                return false;
            }
            Card horse = e.removeEquipment(horseOwner, slot, "shouli_take", EquipDest.DETACHED, null)
                    .map(com.sgsreplica.core.sgs.model.Equipment::getCard).orElse(null);
            if (horse == null) {
                return false;
            }
            horse.clearConvertView();
            e.getState().getDiscardPile().add(horse);
            int vseat = horseOwner.getSeatId();
            if (horseOwner.getSeatId() != maChao.getSeatId()) {
                e.getState().setGlobalMark("slNl:" + vseat, 1);
            }
            e.getState().setGlobalMark("tm:slDmg:" + vseat, 1);
            e.getState().setGlobalMark("tm:slDmg:" + maChao.getSeatId(), 1);
            e.getSkillEngine().notifyCardLost(horseOwner, List.of(horse), "shouli_use", false);
            if (asSha) {
                if (shaTarget == null || shaTarget.isDead()) {
                    return false;
                }
                return e.playSkillVirtualSha(maChao, shaTarget, "normal", "shouli");
            }
            return true;
        }

    }

    /** 326 横骛：使用或打出牌时若手牌无该花色，摸 X（场上同花色装备数）。 */
    static final class HengWuSkill extends AbstractShenSkill {
        HengWuSkill() {
            super(ShenFourSkillIds.HENG_WU, "横骛", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_TO_DISCARD);
        }

        private Suit eventSuit(SkillContext ctx) {
            if (!aliveOwner(ctx) || ctx.getCard() == null) {
                return null;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                        ? ctx.getCard().getEffectiveSuit() : null;
            }
            if ("respond_shan".equals(ctx.getPurpose()) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()) {
                return ctx.getCard().getEffectiveSuit();
            }
            return null;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Suit s = eventSuit(ctx);
            if (s == null || s == Suit.UNKNOWN) {
                return false;
            }
            for (Card h : owner(ctx).getHand()) {
                if (h.getUid() != ctx.getCard().getUid() && h.getEffectiveSuit() == s) {
                    return false;
                }
            }
            return countSuitEquips(ctx.getState(), s) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Suit s = ctx.getCard().getEffectiveSuit();
            int x = countSuitEquips(ctx.getState(), s);
            if (x > 0) {
                ctx.getEngine().drawCards(owner(ctx), x);
                ctx.setFlag("handled", true);
            }
        }

        private static int countSuitEquips(GameState st, Suit s) {
            int n = 0;
            for (Player p : st.getSeats()) {
                for (EquipSlot es : EquipSlot.values()) {
                    var eq = p.getEquipment(es);
                    if (eq.isPresent() && eq.get().getCard().getEffectiveSuit() == s) {
                        n++;
                    }
                }
            }
            return n;
        }
    }

    /** 327 神裁 + 标记效果（笞/杖/徒/流/死）。 */
    static final class ShenCaiSkill extends AbstractShenSkill {
        ShenCaiSkill() {
            super(ShenFourSkillIds.SHEN_CAI, "神裁", EnumSet.of(SkillTag.TRIGGERED, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_RESPONSE_READY,
                    TriggerTiming.CARD_LOST, TriggerTiming.PHASE_START, TriggerTiming.TURN_END,
                    TriggerTiming.CARD_LIMIT);
        }

        private static int limitOf(Player owner) {
            return Math.min(5, 1 + Math.max(0, owner.getMark(ShenFourSupport.MARK_SC_MOD)));
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case ACTIVE_SKILL -> {
                    return isOwnerPlayStage(ctx, owner) && "sn_shencai".equals(ctx.getPurpose())
                            && ctx.getState().getGlobalMark("tm:scUsed:" + owner.getSeatId()) < limitOf(owner)
                            && !othersAlive(ctx.getState(), owner).isEmpty();
                }
                case DAMAGE_AFTER -> {
                    Player t = ctx.getDamage() != null ? ctx.getDamage().getVictim() : null;
                    return t != null && t.getMark(ShenFourSupport.MARK_SC_CHI) > 0
                            && ctx.getDamage().getAmount() > 0 && !ctx.getState().isGameOver();
                }
                case CARD_RESPONSE_READY -> {
                    return ctx.getTarget() != null
                            && ctx.getTarget().getMark(ShenFourSupport.MARK_SC_ZHANG) > 0;
                }
                case CARD_LOST -> {
                    Player t = ctx.getActor();
                    return t != null && t.getMark(ShenFourSupport.MARK_SC_TU) > 0
                            && ctx.getBoolean("fromHand") && !ctx.getPurpose().equals("sc_tu")
                            && !t.getHand().isEmpty()
                            && ctx.getState().getGlobalMark("tm:scTuGuard:" + t.getSeatId()) == 0;
                }
                case PHASE_START -> {
                    return ctx.getPhase() == Phase.END && ctx.getActor() != null
                            && ctx.getActor().getMark(ShenFourSupport.MARK_SC_LIU) > 0
                            && !ctx.getActor().isDead();
                }
                case TURN_END -> {
                    return ctx.getActor() != null && ctx.getActor().getMark(ShenFourSupport.MARK_SC_SI) > 0
                            && ctx.getActor().getMark(ShenFourSupport.MARK_SC_SI)
                            > ctx.getState().getAliveCount();
                }
                case CARD_LIMIT -> {
                    return ctx.getActor() != null
                            && ctx.getActor().getMark(ShenFourSupport.MARK_SC_SI) > 0
                            && "hand_limit".equals(ctx.getPurpose());
                }
                default -> {
                    return false;
                }
            }
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine e = ctx.getEngine();
            switch (ctx.getTiming()) {
                case ACTIVE_SKILL -> {
                    doShenCai(ctx, owner);
                    ctx.setFlag("handled", true);
                }
                case DAMAGE_AFTER -> {
                    Player t = ctx.getDamage().getVictim();
                    e.loseHp(t, ctx.getDamage().getAmount(), "sc_chi");
                }
                case CARD_RESPONSE_READY -> ctx.setFlag("forbidShan", true);
                case CARD_LOST -> {
                    Player t = ctx.getActor();
                    ctx.getState().setGlobalMark("tm:scTuGuard:" + t.getSeatId(), 1);
                    ShenFourSupport.randomDiscardOne(e, t, "sc_tu");
                    ctx.getState().setGlobalMark("tm:scTuGuard:" + t.getSeatId(), 0);
                }
                case PHASE_START -> e.flipPlayer(ctx.getActor(), "sc_liu");
                case TURN_END -> e.killPlayer(ctx.getActor(), owner.getSeatId());
                case CARD_LIMIT -> ctx.addNumeric("handLimit",
                        -ctx.getActor().getMark(ShenFourSupport.MARK_SC_SI));
                default -> {
                }
            }
        }

        private void doShenCai(SkillContext ctx, Player owner) {
            GameEngine e = ctx.getEngine();
            List<Integer> picked = seats(e, ctx, "sn_seat:shencai", othersAlive(ctx.getState(), owner), 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Player target = ctx.getState().getSeatById(picked.get(0));
            if (target == null || target.isDead()) {
                return;
            }
            ctx.getState().addGlobalMark("tm:scUsed:" + owner.getSeatId(), 1);
            Card src = e.newVirtualCardMeta(ShenFourSkillIds.SHEN_CAI, "神裁");
            int[] kind = {5};
            var jr = e.runSkillJudge(target, src, "shen_cai", (flip, o) -> {
                kind[0] = judgeKindOf(flip);
                return kind[0] < 5;
            });
            if (jr != null && jr.effectiveFlipped() != null) {
                ShenFourSupport.gainCardFromDiscard(e, owner, jr.effectiveFlipped(), "shen_cai_gain");
            }
            switch (kind[0]) {
                case 1 -> target.addMark(ShenFourSupport.MARK_SC_CHI, 1);
                case 2 -> target.addMark(ShenFourSupport.MARK_SC_ZHANG, 1);
                case 3 -> target.addMark(ShenFourSupport.MARK_SC_TU, 1);
                case 4 -> target.addMark(ShenFourSupport.MARK_SC_LIU, 1);
                default -> {
                    target.addMark(ShenFourSupport.MARK_SC_SI, 1);
                    ShenFourSupport.takeOneAreaCard(e, target, owner, "shen_cai_dead");
                }
            }
        }

        /** 神裁判定类别：1 体力(笞)、2 武器(杖)、3 打出(徒)、4 距离(流)、5 其它(死)。 */
        static int judgeKindOf(Card c) {
            if (c == null) {
                return 5;
            }
            int sp = c.getSpellId();
            EquipSlot es = c.equipSlotOrNull();
            if (sp == 3 || sp == 12 || sp == 82 || sp == 89) {
                return 1;
            }
            if (es == EquipSlot.WEAPON || sp == 14) {
                return 2;
            }
            if (sp == 8 || sp == 9 || sp == 10 || sp == 16 || sp == 27) {
                return 3;
            }
            if (sp == 4 || sp == 84 || es == EquipSlot.HORSE_PLUS || es == EquipSlot.HORSE_MINUS) {
                return 4;
            }
            return 5;
        }

    }

    /** 328 巡使：多目标锦囊视为无色杀；无色牌无距离次数限制与额外目标，神裁次数+1。 */
    static final class XunShiSkill extends AbstractShenSkill {
        XunShiSkill() {
            super(ShenFourSkillIds.XUN_SHI, "巡使", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_LIMIT, TriggerTiming.TARGET_MODIFY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TARGET_MODIFY) {
                return ownerHasXunShiColorless(ctx);
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return ctx.getCard() != null && (ctx.getCard().getConvertSkill().startsWith("xunshi")
                        || ownerHasXunShiColorless(ctx));
            }
            return ctx.getCard() != null && isMultiTargetTrick(ctx.getCard());
        }

        private boolean ownerHasXunShiColorless(SkillContext ctx) {
            return ctx.getCard() != null && ctx.getCard().getSuit() == Suit.UNKNOWN
                    || ctx.getCard() != null && "xunshi".equals(ctx.getCard().getConvertSkill());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.TARGET_MODIFY) {
                ctx.setNumeric("maxTargets", othersAlive(ctx.getState(), owner).size());
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedSha", true);
                ctx.setFlag("shaDistanceUnlimited", true);
                ctx.setFlag("unlimitedTrickDistance", true);
                return;
            }
            Card c = ctx.getCard();
            c.applyConvertView(Card.SPELL_SHA, "杀", "normal", "xunshi");
            String seenKey = "tm:xsMod" + c.getUid();
            if (ctx.getState().getGlobalMark(seenKey) == 0) {
                ctx.getState().setGlobalMark(seenKey, 1);
                owner.setMark(ShenFourSupport.MARK_SC_MOD,
                        Math.min(4, owner.getMark(ShenFourSupport.MARK_SC_MOD) + 1));
            }
        }
    }

    /** 329 异兆：黄标记与十位数跳变抽牌。 */
    static final class YiZhaoSkill extends AbstractShenSkill {
        YiZhaoSkill() {
            super(ShenFourSkillIds.YI_ZHAO, "异兆", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_TO_DISCARD, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TO_DISCARD) {
                return ctx.getCard() != null && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                        && ("card_settled".equals(ctx.getPurpose()) || "respond_shan".equals(ctx.getPurpose()));
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                    && ctx.getCards() != null
                    && (ctx.getPurpose().equals("discard") || ctx.getPurpose().contains("discard"));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            List<Card> cards = ctx.getTiming() == TriggerTiming.CARD_TO_DISCARD
                    ? List.of(ctx.getCard()) : ctx.getCards();
            for (Card c : cards) {
                if (c == null) {
                    continue;
                }
                String seenKey = "tm:yzGain" + c.getUid();
                if (ctx.getState().getGlobalMark(seenKey) > 0) {
                    continue;
                }
                ctx.getState().setGlobalMark(seenKey, 1);
                int before = owner.getMark(ShenFourSupport.MARK_HUANG);
                int after = before + Math.max(0, c.getNumber());
                owner.setMark(ShenFourSupport.MARK_HUANG, after);
                if (after / 10 != before / 10 && after / 10 > 0) {
                    ShenFourSupport.gainPointCardFromPile(ctx.getEngine(), owner, after / 10, "yizhao");
                }
            }
        }
    }

    /** 330 三首：受伤时亮三张，含本回合未使用过的类型则防伤。 */
    static final class SanShouSkill extends AbstractShenSkill {
        SanShouSkill() {
            super(ShenFourSkillIds.SAN_SHOU, "三首", EnumSet.of(SkillTag.TRIGGERED), 15,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                        && ctx.getCard() != null;
            }
            return ctx.getDamage() != null && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == ctx.getOwnerSeatId()
                    && !ctx.getDamage().isPrevented();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                int k = kindCode(YinLeiSupport.cardKind(ctx.getCard()));
                ctx.getState().setGlobalMark("tm:ssType" + k, 1);
                return;
            }
            if (!yes(ctx.getEngine(), ctx, "sanshou", owner, null)) {
                return;
            }
            List<Card> top = ctx.getEngine().peekDrawPileTop(3);
            for (Card c : top) {
                int k = kindCode(YinLeiSupport.cardKind(c));
                if (ctx.getState().getGlobalMark("tm:ssType" + k) == 0) {
                    ctx.getDamage().prevent();
                    ShenSkillSupport.publishSkillEffect(ctx.getEngine(), owner.getSeatId(), "sanshou_prevent",
                            k, Map.of());
                    return;
                }
            }
            ctx.getState().addGlobalMark("tm:ssChecked", 1);
        }

        private static int kindCode(String kind) {
            return YinLeiSupport.KIND_BASIC.equals(kind) ? 1 : YinLeiSupport.KIND_TRICK.equals(kind) ? 2 : 3;
        }
    }

    /** 331 肆军：准备阶段黄大于牌堆牌数时清黄并获得点数和 36 的牌洗牌。 */
    static final class SiJunSkill extends AbstractShenSkill {
        SiJunSkill() {
            super(ShenFourSkillIds.SI_JUN, "肆军", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.PREPARE
                    && owner.getMark(ShenFourSupport.MARK_HUANG) > ctx.getState().getDrawPile().size()
                    && owner.getMark(ShenFourSupport.MARK_HUANG) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine e = ctx.getEngine();
            if (!yes(e, ctx, "sijun", owner, null)) {
                return;
            }
            owner.setMark(ShenFourSupport.MARK_HUANG, 0);
            List<Card> pool = new ArrayList<>(e.getState().getDrawPile().snapshot());
            for (int i = pool.size() - 1; i > 0; i--) {
                int j = Math.floorMod(e.nextRandomInt(i + 1), i + 1);
                Card t = pool.get(i);
                pool.set(i, pool.get(j));
                pool.set(j, t);
            }
            List<Card> picked = sum36(pool, 36, 0, 0);
            ShenFourSupport.drawSpecificFromPile(e, owner, picked, "sijun");
            ShenFourSupport.reshuffleDrawPile(e);
        }

        static List<Card> sum36(List<Card> pool, int target, int start, int budgetSeed) {
            return findSubset(pool, target, start, new int[]{0});
        }

        private static List<Card> findSubset(List<Card> pool, int remain, int start, int[] budget) {
            if (remain == 0) {
                return new ArrayList<>();
            }
            if (remain < 0 || budget[0]++ > 8000 || start >= pool.size()) {
                return null;
            }
            for (int i = start; i < pool.size(); i++) {
                Card c = pool.get(i);
                if (c.getNumber() > 0 && c.getNumber() <= remain) {
                    List<Card> tail = findSubset(pool, remain - c.getNumber(), i + 1, budget);
                    if (tail != null) {
                        List<Card> out = new ArrayList<>();
                        out.add(c);
                        out.addAll(tail);
                        return out;
                    }
                }
            }
            return null;
        }
    }

    /** 332 天劫：每回合结束若本回合洗过牌，至多 3 名其他角色各受 X 点雷电伤害。 */
    static final class TianJieSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private java.util.function.Consumer<GameState> shuffleListener;

        TianJieSkill() {
            super(ShenFourSkillIds.TIAN_JIE, "天劫", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_END);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            shuffleListener = st -> st.setGlobalMark("tm:tjShuf:" + ownerSeatId, 1);
            engine.addDeckShuffleListener(shuffleListener);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (shuffleListener != null) {
                engine.removeDeckShuffleListener(shuffleListener);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getTiming() == TriggerTiming.TURN_END
                    && ctx.getState().getGlobalMark("tm:tjShuf:" + ctx.getOwnerSeatId()) > 0
                    && !othersAlive(ctx.getState(), owner(ctx)).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            List<Player> pickedSeats = new ArrayList<>();
            for (Integer sid : seats(ctx.getEngine(), ctx, "sn_multiSeat:tianjie",
                    othersAlive(ctx.getState(), owner), 1, 3)) {
                Player p = ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead() && !pickedSeats.contains(p)) {
                    pickedSeats.add(p);
                }
            }
            for (Player t : pickedSeats) {
                int shan = 0;
                for (Card c : t.getHand()) {
                    if (c.isShan()) {
                        shan++;
                    }
                }
                ctx.getEngine().dealDamage(t, owner, Math.max(1, shan), "thunder", null);
            }
        }
    }
}
