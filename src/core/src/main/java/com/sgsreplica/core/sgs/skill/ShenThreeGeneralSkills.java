package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** B1-3a 神将 209-212（神刘备/神陆逊/神张辽/神甘宁）10 个初始 SpellId 实现（7/2 与 9/10 口径）。 */
final class ShenThreeGeneralSkills {
    private ShenThreeGeneralSkills() {
    }

    /** 龙怒(3647)：转换技锁定，出牌阶段开始阳失 1 体摸损失体力值且红手牌为火杀无距离；阴减上限摸体力值且锦囊为雷杀无次数。 */
    static final class LongNuSkill extends AbstractShenSkill {
        LongNuSkill() {
            super(ShenSkillIds.LONG_NU, "龙怒", EnumSet.of(SkillTag.LOCKED), 5,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_CONVERT, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.PLAY;
            }
            return isOwnerPlayStage(ctx, owner(ctx));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            GameState st = ctx.getState();
            int seat = owner.getSeatId();
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                int mode = ConversionStateMachine.getMode(st, seat, ShenSkillIds.LONG_NU);
                ConversionStateMachine.flip(st, seat, ShenSkillIds.LONG_NU);
                ShenSkillSupport.setLongNuMode(st, seat, mode);
                if (mode == ConversionStateMachine.YANG) {
                    engine.loseHp(owner, 1, "longnu_yang");
                    int lostHp = Math.max(0, owner.getMaxHp() - owner.getHp());
                    engine.drawCards(owner, lostHp);
                } else {
                    engine.modifyMaxHp(owner, -1, "longnu_yin");
                    engine.drawCards(owner, Math.max(0, owner.getHp()));
                }
                return;
            }
            int mode = ShenSkillSupport.getLongNuMode(st, seat);
            if (ctx.getTiming() == TriggerTiming.CARD_CONVERT) {
                if (ctx.getOwnerSeatId() != seat) {
                    return;
                }
                if (mode == ConversionStateMachine.YANG) {
                    ShenSkillSupport.addConversionRule(ctx, new ConversionRule(ShenSkillIds.LONG_NU,
                            "longnu_yang", seat, Card.SPELL_SHA, "火杀", "fire", false,
                            "red", null, 1));
                } else if (mode == ConversionStateMachine.YIN) {
                    ShenSkillSupport.addConversionRule(ctx, new ConversionRule(ShenSkillIds.LONG_NU,
                            "longnu_yin", seat, Card.SPELL_SHA, "雷杀", "thunder", false,
                            null, "trick", 1));
                }
                return;
            }
            Card c = ctx.getCard();
            String skill = c == null ? "" : c.getConvertSkill();
            if (mode == ConversionStateMachine.YANG && "sha_distance".equals(ctx.getPurpose())
                    && "longnu_yang".equals(skill)) {
                ctx.setFlag("shaDistanceUnlimited", true);
            } else if (mode == ConversionStateMachine.YIN && "sha_limit".equals(ctx.getPurpose())
                    && "longnu_yin".equals(skill)) {
                ctx.setFlag("unlimitedSha", true);
            }
        }
    }

    /** 结营(3648)：始终横置、已横置角色手牌上限 +2、结束阶段横置一名其他角色并令任意已横置角色各摸 1。 */
    static final class JieYingSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        JieYingSkill() {
            super(ShenSkillIds.JIE_YING, "结营", EnumSet.of(SkillTag.LOCKED), 5,
                    TriggerTiming.PHASE_START, TriggerTiming.TURN_START);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            ShenSkillSupport.markAlwaysChained(engine.gameEngine().getState(), ownerSeatId);
            ShenSkillSupport.setChainHandAura(engine.gameEngine().getState(), ownerSeatId, true);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            GameState st = engine.gameEngine().getState();
            if (st == null) {
                return;
            }
            st.setGlobalMark(ShenSkillSupport.ALWAYS_CHAINED + ownerSeatId, 0);
            ShenSkillSupport.setChainHandAura(st, ownerSeatId, false);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return isOwnerEvent(ctx, ctx.getActor());
            }
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.END;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            GameEngine engine = ctx.getEngine();
            int seat = ctx.getOwnerSeatId();
            ShenSkillSupport.markAlwaysChained(st, seat);
            ShenSkillSupport.setChainHandAura(st, seat, true);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return;
            }
            Player owner = owner(ctx);
            List<Integer> picked = seats(engine, ctx, "sn_seat:jieying", othersAlive(st, owner), 1, 1);
            if (!picked.isEmpty()) {
                Player t = st.getSeatById(picked.get(0));
                if (t != null && !t.isDead()) {
                    engine.trySetChained(t, true, "jieying");
                }
            }
            for (Player p : allAlive(st)) {
                if (p.isChained()) {
                    engine.drawCards(p, 1);
                }
            }
        }
    }

    /** 军略(174)：造成或受到每点伤害后获 1 军略标记。 */
    static final class JunLveSkill extends AbstractShenSkill {
        JunLveSkill() {
            super(ShenSkillIds.JUN_LVE, "军略", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getAmount() > 0
                    && (ctx.getDamage().getSource() == owner || ctx.getDamage().getVictim() == owner);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            owner(ctx).addMark(ShenSkillSupport.MARK_JUNLVE, ctx.getDamage().getAmount());
        }
    }

    /** 摧克(175)：出牌阶段开始按军略奇/偶触发伤害或横置+弃区域牌，>7 可移全部军略对全体其他角色各 1 伤害。 */
    static final class CuiKeSkill extends AbstractShenSkill {
        CuiKeSkill() {
            super(ShenSkillIds.CUI_KE, "摧克", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.PLAY;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            GameState st = ctx.getState();
            int n = owner.getMark(ShenSkillSupport.MARK_JUNLVE);
            List<Player> others = othersAlive(st, owner);
            if (others.isEmpty()) {
                return;
            }
            if (n > 7) {
                if (!yes(engine, ctx, "sn_cuike_all", owner, ShenSkillSupport.anchorCard(engine, owner))) {
                    return;
                }
                owner.setMark(ShenSkillSupport.MARK_JUNLVE, 0);
                for (Player t : others) {
                    engine.dealDamage(t, owner, 1, "normal", null);
                }
                return;
            }
            if (!yes(engine, ctx, "sn_cuike", owner, ShenSkillSupport.anchorCard(engine, owner))) {
                return;
            }
            List<Integer> picked = seats(engine, ctx, "sn_seat:cuike", others, 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Player t = st.getSeatById(picked.get(0));
            if (t == null || t.isDead()) {
                return;
            }
            if (n % 2 == 1) {
                engine.dealDamage(t, owner, 1, "normal", null);
            } else {
                engine.trySetChained(t, true, "cuike");
                List<Card> areas = engine.cardsInAreas(t);
                if (!areas.isEmpty()) {
                    List<Card> chosen = cards(engine, ctx, "sn_cuike_card", areas, 1, 1);
                    engine.discardFromAreas(t, chosen.isEmpty() ? areas.get(0) : chosen.get(0), "cuike");
                }
            }
        }
    }

    /** 绽火(176)：限定技，移全部军略，令至多等量已横置角色弃装备区全牌再受 1 火焰伤害。 */
    static final class ZhanHuoSkill extends AbstractShenSkill {
        ZhanHuoSkill() {
            super(ShenSkillIds.ZHAN_HUO, "绽火", EnumSet.of(SkillTag.LIMITED), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!isOwnerPlayStage(ctx, owner) || !"sn_zhanhuo".equals(ctx.getPurpose())
                    || !limitedAvailable(ctx)
                    || owner.getMark(ShenSkillSupport.MARK_JUNLVE) <= 0) {
                return false;
            }
            return !chainedOthers(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            List<Player> candidates = chainedOthers(ctx.getState(), owner);
            int cap = Math.min(owner.getMark(ShenSkillSupport.MARK_JUNLVE), candidates.size());
            List<Integer> picked = seats(engine, ctx, "sn_multiSeat:zhanhuo", candidates, 1, cap);
            if (picked.isEmpty()) {
                return;
            }
            markLimitedUsed(ctx);
            owner.setMark(ShenSkillSupport.MARK_JUNLVE, 0);
            for (Integer sid : picked) {
                Player t = ctx.getState().getSeatById(sid);
                if (t == null || t.isDead()) {
                    continue;
                }
                for (EquipSlot slot : EquipSlot.values()) {
                    engine.removeEquipment(t, slot, "zhanhuo", EquipDest.DISCARD, null);
                }
                engine.dealDamage(t, owner, 1, "fire", null);
            }
            ctx.setFlag("handled", true);
        }

        private static List<Player> chainedOthers(GameState state, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : othersAlive(state, owner)) {
                if (p.isChained()) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    /** 夺锐(177)：对其他角色造成伤害时废除其一个装备栏，至神张辽下个出牌阶段开始恢复。 */
    static final class DuoRuiSkill extends AbstractShenSkill {
        DuoRuiSkill() {
            super(ShenSkillIds.DUO_RUI, "夺锐", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            DamageContext dmg = ctx.getDamage();
            if (dmg == null || dmg.getAmount() <= 0 || dmg.getSource() != owner(ctx)
                    || dmg.getVictim() == null || dmg.getVictim() == owner(ctx) || dmg.getVictim().isDead()) {
                return false;
            }
            return !availableSlots(dmg.getVictim()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player victim = ctx.getDamage().getVictim();
            Player owner = owner(ctx);
            List<String> names = availableSlots(victim);
            String pick = opt(ctx.getEngine(), ctx, "sn_opt:duorui", names,
                    ShenSkillSupport.anchorCard(ctx.getEngine(), owner));
            EquipSlot slot = EquipSlot.valueOf(pick);
            ctx.getEngine().getSkillEngine().abolishEquipSlotTimed(victim, slot,
                    owner.getSeatId(), "duorui");
        }

        private static List<String> availableSlots(Player victim) {
            List<String> out = new ArrayList<>();
            for (EquipSlot slot : EquipSlot.values()) {
                if (!victim.isEquipSlotAbolished(slot)) {
                    out.add(slot.name());
                }
            }
            return out;
        }
    }

    /** 止啼(178)：摸牌阶段多摸 X（全场废除装备栏数至多 5）；他人弃牌阶段结束若有废除栏则弃等量区域牌。 */
    static final class ZhiTiSkill extends AbstractShenSkill {
        ZhiTiSkill() {
            super(ShenSkillIds.ZHI_TI, "止啼", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.DRAW_BUFFER, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                return isOwnerEvent(ctx, ctx.getActor()) && ctx.getState().getPhase() == Phase.DRAW;
            }
            return ctx.getPhase() == Phase.DISCARD && ctx.getActor() != null
                    && ctx.getActor().getSeatId() != ctx.getOwnerSeatId()
                    && !ctx.getActor().getAbolishedEquipSlots().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            GameEngine engine = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                int total = 0;
                for (Player p : st.getSeats()) {
                    if (!p.isDead()) {
                        total += p.getAbolishedEquipSlots().size();
                    }
                }
                ctx.addNumeric("count", Math.min(5, total));
                return;
            }
            Player victim = ctx.getActor();
            int n = Math.min(5, victim.getAbolishedEquipSlots().size());
            List<Card> areas = engine.cardsInAreas(victim);
            if (areas.isEmpty() || n <= 0) {
                return;
            }
            List<Card> chosen = cards(engine, ctx, "sn_zhiti_discard", areas, n, n);
            if (chosen.size() < n) {
                return;
            }
            for (Card c : chosen) {
                engine.discardFromAreas(victim, c, "zhiti");
            }
        }
    }

    /** 猝袭(3932)：其他角色回合开始可弃 1 牌，令其选跳过摸牌且你摸 2，或受你造成的 1 点伤害。 */
    static final class CuXiSkill extends AbstractShenSkill {
        CuXiSkill() {
            super(ShenSkillIds.CU_XI, "猝袭", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() != owner.getSeatId()
                    && !ctx.getActor().isDead() && !owner.getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            Player target = ctx.getActor();
            GameEngine engine = ctx.getEngine();
            if (!yes(engine, ctx, "sn_cuxi", owner, ShenSkillSupport.anchorCard(engine, owner))) {
                return;
            }
            List<Card> cost = cards(engine, ctx, "sn_cuxi_cost", owner.getHand(), 1, 1);
            if (cost.isEmpty()) {
                return;
            }
            engine.discardPlayerCard(owner, cost.get(0), "cuxi");
            String choice = ShenSkillSupport.option(engine, target.getSeatId(), "sn_opt:cuxi",
                    List.of("skip_draw", "damage"), ShenSkillSupport.anchorCard(engine, target));
            if ("skip_draw".equals(choice)) {
                engine.skipDrawPhase(target);
                engine.drawCards(owner, 2);
            } else {
                engine.dealDamage(target, owner, 1, "normal", null);
            }
        }
    }

    /** 魄袭(179)：出牌阶段限 1 次，弃双方手牌共 4 张不同花色，按自己弃牌数 0/1/3/4 结算效果。 */
    static final class PoXiSkill extends AbstractShenSkill {
        PoXiSkill() {
            super(ShenSkillIds.PO_XI, "魄袭", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose())
                        && ctx.getState().getGlobalMark("tm:poxiHl:" + owner.getSeatId()) > 0;
            }
            return isOwnerPlayStage(ctx, owner) && "sn_poxi".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":179") == 0
                    && !othersAlive(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("handLimit", -1);
                return;
            }
            List<Integer> picked = seats(engine, ctx, "sn_seat:poxi",
                    othersAlive(st, owner), 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Player target = st.getSeatById(picked.get(0));
            if (target == null || target.isDead()) {
                return;
            }
            List<Card> pool = new ArrayList<>(owner.getHand());
            for (Card c : target.getHand()) {
                if (c.getUid() < 0 || pool.stream().noneMatch(x -> x.getUid() == c.getUid())) {
                    pool.add(c);
                }
            }
            List<Card> four = selectFourSuits(engine, ctx, pool);
            if (four.size() < 4) {
                return;
            }
            YinLeiSupport.tryActiveOnce(st, owner.getSeatId(), ShenSkillIds.PO_XI);
            int selfCount = 0;
            for (Card c : four) {
                Player holder = owner.getHand().stream().anyMatch(x -> x.getUid() == c.getUid())
                        ? owner : target;
                if (holder == owner) {
                    selfCount++;
                }
                engine.discardPlayerCard(holder, c, "poxi");
            }
            switch (selfCount) {
                case 0 -> engine.modifyMaxHp(owner, -1, "poxi_0");
                case 1 -> {
                    st.setGlobalMark("tm:poxiHl:" + owner.getSeatId(), 1);
                    engine.requestEndPlayPhaseEarly(owner);
                }
                case 3 -> engine.recoverHp(owner, owner, 1, "poxi_3");
                case 4 -> engine.drawCards(owner, 4);
                default -> { }
            }
            ctx.setFlag("handled", true);
        }

        private List<Card> selectFourSuits(GameEngine engine, SkillContext ctx, List<Card> pool) {
            List<Card> chosen = cards(engine, ctx, "sn_poxi_discard", pool, 4, 4);
            Map<Suit, Card> bySuit = new LinkedHashMap<>();
            List<Card> spare = new ArrayList<>(pool);
            for (Card c : chosen) {
                if (bySuit.putIfAbsent(c.getEffectiveSuit(), c) == null) {
                    spare.removeIf(x -> x.getUid() == c.getUid());
                } else {
                    spare.removeIf(x -> x.getUid() == c.getUid());
                }
            }
            for (Suit suit : Suit.values()) {
                if (suit == Suit.UNKNOWN || bySuit.containsKey(suit)) {
                    continue;
                }
                for (Card c : spare) {
                    if (c.getEffectiveSuit() == suit) {
                        bySuit.put(suit, c);
                        spare.remove(c);
                        break;
                    }
                }
            }
            return new ArrayList<>(bySuit.values());
        }
    }

    /** 劫营(180)：回合开始无营则自得营；结束阶段可传营；有营者摸牌+1/杀+1/上限+1；有营者回合结束移营并交全部手牌给神甘宁。 */
    static final class JieYingNewSkill extends AbstractShenSkill {
        JieYingNewSkill() {
            super(ShenSkillIds.JIE_YING_NEW, "劫营", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_START, TriggerTiming.PHASE_START, TriggerTiming.DRAW_BUFFER,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            return switch (ctx.getTiming()) {
                case TURN_START -> isOwnerEvent(ctx, ctx.getActor()) && !anyoneHasYing(st);
                case PHASE_START -> isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.END
                        && owner.getMark(ShenSkillSupport.MARK_YING) > 0
                        && !othersAlive(st, owner).isEmpty();
                case DRAW_BUFFER -> ctx.getActor() != null
                        && ctx.getActor().getMark(ShenSkillSupport.MARK_YING) > 0;
                case CARD_LIMIT -> ("sha_limit".equals(ctx.getPurpose())
                        && st.getCurrentPlayer() != null
                        && st.getCurrentPlayer().getMark(ShenSkillSupport.MARK_YING) > 0)
                        || ("hand_limit".equals(ctx.getPurpose())
                        && ctx.getActor() != null
                        && ctx.getActor().getMark(ShenSkillSupport.MARK_YING) > 0);
                case TURN_END -> ctx.getActor() != null
                        && ctx.getActor().getSeatId() != owner.getSeatId()
                        && ctx.getActor().getMark(ShenSkillSupport.MARK_YING) > 0;
                default -> false;
            };
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            GameEngine engine = ctx.getEngine();
            Player owner = owner(ctx);
            switch (ctx.getTiming()) {
                case TURN_START -> owner.addMark(ShenSkillSupport.MARK_YING, 1);
                case PHASE_START -> {
                    List<Integer> picked = seats(engine, ctx, "sn_seat:jieying_new",
                            othersAlive(st, owner), 1, 1);
                    if (picked.isEmpty()) {
                        return;
                    }
                    Player t = st.getSeatById(picked.get(0));
                    if (t != null && !t.isDead()) {
                        owner.setMark(ShenSkillSupport.MARK_YING, 0);
                        t.addMark(ShenSkillSupport.MARK_YING, 1);
                    }
                }
                case DRAW_BUFFER -> ctx.addNumeric("count", 1);
                case CARD_LIMIT -> ctx.addNumeric("sha_limit".equals(ctx.getPurpose())
                        ? "shaLimit" : "handLimit", 1);
                case TURN_END -> {
                    Player carrier = ctx.getActor();
                    carrier.setMark(ShenSkillSupport.MARK_YING, 0);
                    List<Card> hand = new ArrayList<>(carrier.getHand());
                    if (!hand.isEmpty()) {
                        engine.giveCards(carrier, owner, hand, "jieying_new");
                    }
                }
                default -> { }
            }
        }

        private static boolean anyoneHasYing(GameState st) {
            for (Player p : st.getSeats()) {
                if (!p.isDead() && p.getMark(ShenSkillSupport.MARK_YING) > 0) {
                    return true;
                }
            }
            return false;
        }
    }
}
