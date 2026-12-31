package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** B1-1 风包 8 将 14 技能（含 2016/2017 线上版）与蛊惑派生缠怨(470)，全部挂 SkillEngine 钩子。 */
final class FengGeneralSkills {
    private FengGeneralSkills() {
    }

    // ---------- 通用内部辅助 ----------

    static boolean askYes(GameEngine e, int chooserSeat, String purpose, int otherSeat) {
        RequestDecision d = e.askRawDecision(chooserSeat, Request.of(RequestType.CONFIRM, chooserSeat,
                chooserSeat, otherSeat, List.of(), 0, 1, Map.of("purpose", purpose)));
        return d != null && !"pass".equals(d.getAction());
    }

    static String csvSeats(List<Player> pool) {
        StringBuilder sb = new StringBuilder();
        for (Player p : pool) {
            sb.append(sb.length() == 0 ? "" : ",").append(p.getSeatId());
        }
        return sb.toString();
    }

    static Player pickSeat(GameEngine e, int chooserSeat, String purpose, List<Player> pool) {
        if (pool.isEmpty()) {
            return null;
        }
        Set<Integer> allowed = new HashSet<>();
        for (Player p : pool) {
            allowed.add(p.getSeatId());
        }
        RequestDecision d = e.askRawDecision(chooserSeat, Request.of(RequestType.CONFIRM, chooserSeat,
                chooserSeat, pool.get(0).getSeatId(), List.of(), 0, 1,
                Map.of("purpose", purpose, "candidateSeats", csvSeats(pool))));
        if (d != null && !d.getTargetSeatIds().isEmpty() && allowed.contains(d.getTargetSeatIds().get(0))) {
            int sid = d.getTargetSeatIds().get(0);
            for (Player p : pool) {
                if (p.getSeatId() == sid) {
                    return p;
                }
            }
        }
        if (d != null && d.getAction() != null) {
            try {
                int sid = Integer.parseInt(d.getAction());
                if (allowed.contains(sid)) {
                    for (Player p : pool) {
                        if (p.getSeatId() == sid) {
                            return p;
                        }
                    }
                }
            } catch (NumberFormatException ignored) {
                // 非数字动作走兜底首候选
            }
        }
        return pool.get(0);
    }

    static Card pickCard(GameEngine e, Player p, String purpose, List<Card> pool, boolean allowPass) {
        if (pool == null || pool.isEmpty()) {
            return null;
        }
        Request req = Request.of(RequestType.CHOOSE_CARDS, p.getSeatId(), p.getSeatId(), p.getSeatId(),
                List.copyOf(pool), allowPass ? 0 : 1, 1, Map.of("purpose", purpose));
        RequestDecision d = e.askController(p.getSeatId(), req);
        if (d != null && !d.getSelectedCardUids().isEmpty()) {
            int uid = d.getSelectedCardUids().get(0);
            for (Card c : pool) {
                if (c.getUid() == uid) {
                    return c;
                }
            }
        }
        return allowPass ? null : pool.get(0);
    }

    static List<Player> otherAlive(GameEngine e, Player self) {
        List<Player> out = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != self.getSeatId()) {
                out.add(p);
            }
        }
        return out;
    }

    static Card findHandUid(Player p, int uid) {
        for (Card c : p.getHand()) {
            if (c.getUid() == uid) {
                return c;
            }
        }
        return null;
    }

    static Card findAnyUid(Player p, int uid) {
        Card h = findHandUid(p, uid);
        if (h != null) {
            return h;
        }
        for (EquipSlot slot : EquipSlot.values()) {
            if (p.getEquipment(slot).isPresent() && p.getEquipment(slot).get().getCard().getUid() == uid) {
                return p.getEquipment(slot).get().getCard();
            }
        }
        return null;
    }

    static EquipSlot slotOf(Player p, Card c) {
        for (EquipSlot slot : EquipSlot.values()) {
            if (p.getEquipment(slot).isPresent() && p.getEquipment(slot).get().getCard().getUid() == c.getUid()) {
                return slot;
            }
        }
        return null;
    }

    static boolean hasMaShuSkillCard(GameEngine e, Player from, Player to) {
        int dis = DistanceRules.seatDistance(e.getState(), from, to, true, false, 0, 0).dis();
        return dis <= 1;
    }

    // ---------- 黄忠 烈弓(297) ----------

    static final class LieGongSkill extends BaseGeneralSkill {
        LieGongSkill() {
            super(297, "烈弓", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.CARD_TARGETING, TriggerTiming.CARD_RESPONSE_READY,
                    TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_range_min".equals(ctx.getPurpose()) && ctx.getActor() == owner
                        && ctx.getCard() != null && ctx.getCard().isSha();
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGETING) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getTarget() != null && ctx.getCard() != null && ctx.getCard().isSha();
            }
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                return ctx.getTarget() != null && ctx.getSkillState() != null
                        && ctx.getSkillState().getCounter(strongKey(ctx.getCard(), ctx.getTarget()), 0) > 0;
            }
            // DAMAGE_BEFORE：杀伤害 +1（条件②目标体力 >= 黄忠体力）
            return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                    && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                    && ctx.getTarget() != null && ctx.getSkillState() != null
                    && ctx.getSkillState().getCounter(plusKey(ctx.getDamage().getSourceCard(), ctx.getTarget()), 0) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                int num = ctx.getCard().getNumber();
                if (num > 1) {
                    ctx.setNumeric("minRange", num);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGETING) {
                // playCard 已将杀移出手牌后触发 CARD_TARGETING，手牌数自然不含将使用的杀（FAQ）
                if (ctx.getTarget().getHand().size() <= owner.getHand().size()) {
                    ctx.getSkillState().setCounter(strongKey(ctx.getCard(), ctx.getTarget()), 1);
                }
                if (ctx.getTarget().getHp() >= owner.getHp()) {
                    ctx.getSkillState().setCounter(plusKey(ctx.getCard(), ctx.getTarget()), 1);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                ctx.setFlag("forbidShan", true);
                ctx.getSkillState().setCounter(strongKey(ctx.getCard(), ctx.getTarget()), 0);
                return;
            }
            ctx.getDamage().addAmount(1);
            ctx.getSkillState().setCounter(plusKey(ctx.getDamage().getSourceCard(), ctx.getTarget()), 0);
        }

        private static String strongKey(Card c, Player t) {
            return "turn:lgS:" + (c != null ? c.getUid() : -1) + ":" + t.getSeatId();
        }

        private static String plusKey(Card c, Player t) {
            return "turn:lgP:" + (c != null ? c.getUid() : -1) + ":" + t.getSeatId();
        }
    }

    // ---------- 魏延 狂骨(295)、奇谋(296) ----------

    static final class KuangGuSkill extends BaseGeneralSkill {
        KuangGuSkill() {
            super(295, "狂骨", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getSource() != null
                    && ctx.getDamage().getSource().getSeatId() == ctx.getOwnerSeatId()
                    && ctx.getDamage().getAmount() > 0
                    && DistanceRules.seatDistance(ctx.getState(), ownerOf(ctx), ctx.getDamage().getVictim(),
                            true, false, 0, 0).dis() <= 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            int times = Math.max(1, ctx.getDamage().getAmount());
            for (int i = 0; i < times && !owner.isDead() && !e.getState().isGameOver(); i++) {
                if (owner.getHp() >= owner.getMaxHp()) {
                    e.drawCards(owner, 1);
                    continue;
                }
                RequestDecision d = e.askRawDecision(owner.getSeatId(), Request.of(RequestType.CONFIRM,
                        owner.getSeatId(), owner.getSeatId(), owner.getSeatId(), List.of(), 0, 1,
                        Map.of("purpose", "kuangGu_choice")));
                if (d != null && "heal".equals(d.getAction())) {
                    e.healPlayer(owner, 1);
                } else if (d != null && "draw".equals(d.getAction())) {
                    e.drawCards(owner, 1);
                } else {
                    e.drawCards(owner, 1);
                }
            }
        }
    }

    static final class QiMouSkill extends BaseGeneralSkill {
        QiMouSkill() {
            super(296, "奇谋", EnumSet.of(SkillTag.LIMITED, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DISTANCE_CALC, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return isOwnPlayPhase(ctx, owner) && "qiMou".equals(ctx.getPurpose())
                        && ctx.getSkillState() != null && !ctx.getSkillState().isLimitedUsed();
            }
            int x = ctx.getSkillState() != null ? ctx.getSkillState().getCounter("turn:qimouX", 0) : 0;
            if (x <= 0) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
            }
            return ctx.getTiming() == TriggerTiming.CARD_LIMIT && "sha_limit".equals(ctx.getPurpose())
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                ctx.addNumeric("distance", -ctx.getSkillState().getCounter("turn:qimouX", 0));
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("shaLimit", ctx.getSkillState().getCounter("turn:qimouX", 0));
                return;
            }
            ctx.getSkillState().setLimitedUsed(true);
            ctx.setFlag("handled", true);
            RequestDecision d = e.askRawDecision(owner.getSeatId(), Request.of(RequestType.CONFIRM,
                    owner.getSeatId(), owner.getSeatId(), owner.getSeatId(), List.of(), 0, 1,
                    Map.of("purpose", "qiMou_hp", "maxLose", String.valueOf(owner.getHp()))));
            int x = 1;
            if (d != null && d.getAction() != null) {
                try {
                    x = Integer.parseInt(d.getAction().trim());
                } catch (NumberFormatException ignored) {
                    x = 1;
                }
            }
            x = Math.max(1, Math.min(owner.getHp(), x));
            e.loseHp(owner, x, "qiMou");
            if (!owner.isDead() && owner.getHp() > 0) {
                ctx.getSkillState().setCounter("turn:qimouX", x);
            }
        }
    }

    // ---------- 夏侯渊 神速(363) ----------

    static final class ShenSuSkill extends BaseGeneralSkill {
        ShenSuSkill() {
            super(363, "神速", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_DISCARD_SKIP);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_DISCARD_SKIP) {
                return ctx.getPhase() == Phase.DISCARD
                        && ctx.getSkillState().getCounter("turn:ss3", 0) == 0 && hasFreeShaTarget(ctx);
            }
            if (ctx.getPhase() == Phase.JUDGE) {
                return ctx.getSkillState().getCounter("turn:ss1", 0) == 0 && hasFreeShaTarget(ctx);
            }
            if (ctx.getPhase() == Phase.PLAY) {
                return ctx.getSkillState().getCounter("turn:ss2", 0) == 0
                        && hasEquipMaterial(owner) && hasFreeShaTarget(ctx);
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.PHASE_DISCARD_SKIP) {
                if (!askYes(e, owner.getSeatId(), "shensu_3", owner.getSeatId())) {
                    return;
                }
                ctx.getSkillState().setCounter("turn:ss3", 1);
                ctx.setFlag("skipPhase", true);
                e.flipPlayer(owner, "shensu");
                doFreeSha(ctx, owner, "shensu");
                return;
            }
            if (ctx.getPhase() == Phase.JUDGE) {
                if (!askYes(e, owner.getSeatId(), "shensu_1", owner.getSeatId())) {
                    return;
                }
                ctx.getSkillState().setCounter("turn:ss1", 1);
                ctx.setFlag("skipPhase", true);
                owner.getTurnFlags().skipPhase(Phase.DRAW, "SHEN_SU");
                doFreeSha(ctx, owner, "shensu");
                return;
            }
            if (!askYes(e, owner.getSeatId(), "shensu_2", owner.getSeatId())) {
                return;
            }
            ctx.getSkillState().setCounter("turn:ss2", 1);
            ctx.setFlag("skipPhase", true);
            List<Card> equips = equipMaterials(owner);
            Card cost = pickCard(e, owner, "shensu_cost", equips, false);
            if (cost != null) {
                e.discardPlayerCard(owner, cost, "shensu_cost");
            }
            doFreeSha(ctx, owner, "shensu");
        }

        private static boolean hasEquipMaterial(Player p) {
            return !equipMaterials(p).isEmpty();
        }

        private static List<Card> equipMaterials(Player p) {
            List<Card> out = new ArrayList<>();
            for (Card c : p.getHand()) {
                if (c.equipSlotOrNull() != null) {
                    out.add(c);
                }
            }
            for (EquipSlot slot : EquipSlot.values()) {
                p.getEquipment(slot).ifPresent(eq -> out.add(eq.getCard()));
            }
            return out;
        }

        private boolean hasFreeShaTarget(SkillContext ctx) {
            return !freeTargets(ctx.getEngine(), ownerOf(ctx)).isEmpty();
        }

        private static List<Player> freeTargets(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            Card probe = Card.of(-77, "杀", Suit.CLUB, 0);
            for (Player p : otherAlive(e, owner)) {
                if (!e.isTargetProhibited(owner, p, probe, true)) {
                    out.add(p);
                }
            }
            return out;
        }

        private void doFreeSha(SkillContext ctx, Player owner, String key) {
            List<Player> pool = freeTargets(ctx.getEngine(), owner);
            Player t = pickSeat(ctx.getEngine(), owner.getSeatId(), "shensu_target", pool);
            if (t != null && !owner.isDead()) {
                ctx.getEngine().playExtraVirtualSha(List.of(t.getSeatId()), key);
            }
        }
    }

    // ---------- 曹仁 据守(370)、解围(371) ----------

    static final class JuShouSkill extends BaseGeneralSkill {
        JuShouSkill() {
            super(370, "据守", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askYes(e, owner.getSeatId(), "jushou", owner.getSeatId())) {
                return;
            }
            e.flipPlayer(owner, "jushou");
            e.drawCards(owner, 4);
            List<Card> nonEquip = new ArrayList<>();
            List<Card> equipHand = new ArrayList<>();
            for (Card c : owner.getHand()) {
                if (c.equipSlotOrNull() != null) {
                    equipHand.add(c);
                } else {
                    nonEquip.add(c);
                }
            }
            Map<String, String> attrs = new TreeMap<>();
            attrs.put("purpose", "jushou_option");
            attrs.put("hasEquip", String.valueOf(!equipHand.isEmpty()));
            attrs.put("hasNonEquip", String.valueOf(!nonEquip.isEmpty()));
            RequestDecision d = e.askRawDecision(owner.getSeatId(), Request.of(RequestType.CONFIRM,
                    owner.getSeatId(), owner.getSeatId(), owner.getSeatId(), List.of(), 0, 1, attrs));
            boolean useEquip = d != null && "use".equals(d.getAction()) && !equipHand.isEmpty();
            if (useEquip) {
                Card eq = pickCard(e, owner, "jushou_use_equip", equipHand, false);
                if (eq != null) {
                    e.equipFromHandDirect(owner, eq, "jushou_equip");
                }
            } else {
                Card drop = pickCard(e, owner, "jushou_discard", nonEquip, false);
                if (drop != null) {
                    e.discardPlayerCard(owner, drop, "jushou_drop");
                }
            }
        }
    }

    static final class JieWeiSkill extends BaseGeneralSkill implements AttachAwareSkill {
        JieWeiSkill() {
            super(371, "解围", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_CONVERT, TriggerTiming.PLAYER_FLIP);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            // 无需特殊挂载：CARD_CONVERT 走总线自动生效
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_CONVERT) {
                return ctx.getNumeric("convertSpellId", -1) == Card.SPELL_WUXIE
                        && !"play".equals(ctx.getPurpose()) && hasEquippedCard(owner);
            }
            return ctx.getTiming() == TriggerTiming.PLAYER_FLIP && ctx.getBoolean("toFront")
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && !owner.isFaceDown() && !movableCandidates(ctx.getEngine()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_CONVERT) {
                addConversionRule(ctx, new ConversionRule(371, "jiewei", owner.getSeatId(), Card.SPELL_WUXIE,
                        "无懈可击", "normal", true, null, null, 1).withEquipOnly(true));
                return;
            }
            if (!askYes(e, owner.getSeatId(), "jiewei_flip", owner.getSeatId())) {
                return;
            }
            List<Card> costPool = new ArrayList<>(owner.getHand());
            for (EquipSlot slot : EquipSlot.values()) {
                owner.getEquipment(slot).ifPresent(eq -> costPool.add(eq.getCard()));
            }
            Card cost = pickCard(e, owner, "jiewei_cost", costPool, true);
            if (cost == null) {
                return;
            }
            e.discardPlayerCard(owner, cost, "jiewei_cost");
            List<Card> mov = movableCandidates(e);
            Card targetCard = pickCard(e, owner, "jiewei_move_card", mov, true);
            if (targetCard == null) {
                return;
            }
            List<Player> dests = moveDestinations(e, targetCard);
            Player dest = pickSeat(e, owner.getSeatId(), "jiewei_move_target", dests);
            if (dest == null) {
                return;
            }
            EquipSlot slot = slotOfAnywhere(e, targetCard);
            if (slot != null) {
                for (Player p : e.getState().getSeats()) {
                    if (p.getEquipment(slot).isPresent() && p.getEquipment(slot).get().getCard() == targetCard) {
                        e.moveEquipmentCard(p, dest, targetCard, "jiewei_move");
                        return;
                    }
                }
            } else {
                for (Player p : e.getState().getSeats()) {
                    if (p.getJudgeArea().contains(targetCard)) {
                        e.moveJudgeCard(p, dest, targetCard, "jiewei_move");
                        return;
                    }
                }
            }
        }

        private static EquipSlot slotOfAnywhere(GameEngine e, Card c) {
            for (Player p : e.getState().getSeats()) {
                EquipSlot s = slotOf(p, c);
                if (s != null) {
                    return s;
                }
            }
            return null;
        }

        private static boolean hasEquippedCard(Player p) {
            for (EquipSlot slot : EquipSlot.values()) {
                if (p.getEquipment(slot).isPresent()) {
                    return true;
                }
            }
            return false;
        }

        static List<Card> movableCandidates(GameEngine e) {
            List<Card> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (p.isDead()) {
                    continue;
                }
                for (EquipSlot slot : EquipSlot.values()) {
                    p.getEquipment(slot).ifPresent(eq -> out.add(eq.getCard()));
                }
                out.addAll(p.getJudgeArea());
            }
            return out;
        }

        static List<Player> moveDestinations(GameEngine e, Card card) {
            List<Player> out = new ArrayList<>();
            EquipSlot slot = slotOfAnywhere(e, card);
            for (Player p : e.getState().getSeats()) {
                if (p.isDead()) {
                    continue;
                }
                if (slot != null) {
                    if (p.getEquipment(slot).isEmpty()) {
                        out.add(p);
                    }
                } else if (card.isDelayedTrick()
                        && p.getJudgeArea().stream().noneMatch(c -> c.getSpellId() == card.getSpellId())) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    // ---------- 小乔 天香(382)、红颜(76) ----------

    static final class TianXiangSkill extends BaseGeneralSkill {
        TianXiangSkill() {
            super(382, "天香", EnumSet.of(SkillTag.TRIGGERED), 15, TriggerTiming.DAMAGE_BEFORE);
        }

        private List<Card> heartHand(SkillContext ctx) {
            List<Card> out = new ArrayList<>();
            for (Card c : ownerOf(ctx).getHand()) {
                if (ctx.getEngine().effectiveSuitOf(ownerOf(ctx), c) == Suit.HEART) {
                    out.add(c);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getVictim() == ownerOf(ctx)
                    && !ctx.getDamage().isPrevented() && !heartHand(ctx).isEmpty()
                    && !otherAlive(ctx.getEngine(), ownerOf(ctx)).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askYes(e, owner.getSeatId(), "tianxiang", owner.getSeatId())) {
                return;
            }
            Card cost = pickCard(e, owner, "tianxiang_card", heartHand(ctx), false);
            if (cost == null || !owner.getHand().remove(cost)) {
                return;
            }
            Player src = ctx.getDamage().getSource();
            ctx.getDamage().prevent();
            Player t = pickSeat(e, owner.getSeatId(), "tianxiang_target", otherAlive(e, owner));
            if (t == null) {
                e.discardCardDirect(cost, "tianxiang_cost");
                return;
            }
            RequestDecision opt = e.askRawDecision(owner.getSeatId(), Request.of(RequestType.CONFIRM,
                    owner.getSeatId(), owner.getSeatId(), t.getSeatId(), List.of(), 0, 1,
                    Map.of("purpose", "tianxiang_option")));
            e.getSkillEngine().notifyCardLost(owner, List.of(cost), "tianxiang_cost");
            if (opt != null && "lose".equals(opt.getAction())) {
                // 体力流失 1 点不触发伤害后技能（FAQ），目标获得所弃牌（保持原物理黑桃/红桃）
                e.loseHp(t, 1, "tianxiang");
                if (!t.isDead()) {
                    t.getHand().add(cost);
                    e.getSkillEngine().notifyCardGained(t, List.of(cost), "tianxiang_gain");
                } else {
                    e.discardCardDirect(cost, "tianxiang_dead");
                }
            } else {
                e.discardCardDirect(cost, "tianxiang_cost");
                // 选项1：受原伤害来源造成的 1 点伤害，然后摸 X=min(已损失体力,5) 张
                if (!t.isDead() && !e.getState().isGameOver()) {
                    e.dealDamage(t, src, 1, "normal", null);
                }
                int lost = Math.max(0, t.getMaxHp() - t.getHp());
                int draw = Math.min(5, lost);
                if (!t.isDead() && draw > 0) {
                    e.drawCards(t, draw);
                }
            }
        }
    }

    static final class HongYanSkill extends BaseGeneralSkill
            implements AttachAwareSkill, DetachAwareSkill {
        HongYanSkill() {
            super(76, "红颜", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TURN_START);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            engine.registerSuitRule(ownerSeatId, "skill:76", (card, cur) -> cur == Suit.SPADE ? Suit.HEART : cur);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            engine.removeSuitRule(ownerSeatId, "skill:76");
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            // 红颜通过有效花色规则常驻生效，无需时机触发
        }
    }

    // ---------- 周泰 不屈(466)、奋激(467) ----------

    static final class BuQuSkill extends BaseGeneralSkill {
        BuQuSkill() {
            super(466, "不屈", EnumSet.of(SkillTag.LOCKED, SkillTag.TRIGGERED), 40,
                    TriggerTiming.DYING, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose()) && !owner.getOutsideCards().isEmpty();
            }
            return owner.getHp() <= 0 && isDyingCtx(ctx);
        }

        private static boolean isDyingCtx(SkillContext ctx) {
            return ctx.getTiming() == TriggerTiming.DYING
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setNumeric("handLimit", owner.getOutsideCards().size());
                return;
            }
            Card top = e.drawTopCardRaw();
            if (top == null) {
                return;
            }
            boolean dup = false;
            for (Card exist : owner.getOutsideCards()) {
                if (exist.getNumber() == top.getNumber()) {
                    dup = true;
                    break;
                }
            }
            Map<String, String> attrs = new TreeMap<>();
            attrs.put("purpose", dup ? "buqu_dup" : "buqu");
            attrs.put("point", String.valueOf(top.getNumber()));
            e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(), owner.getSeatId(),
                    top, 1, attrs));
            if (!dup) {
                owner.getOutsideCards().add(top);
                int need = Math.max(0, 1 - owner.getHp());
                e.recoverHp(owner, owner, need, "bu_qu");
            } else {
                e.discardCardDirect(top, "bu_qu_dup_discard");
            }
        }
    }

    static final class FenJiSkill extends BaseGeneralSkill {
        FenJiSkill() {
            super(467, "奋激", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getTarget() != null && ctx.getBoolean("fromHand")
                    && ctx.getBoolean("causedByOther") && ctx.getCards() != null && !ctx.getCards().isEmpty()
                    && ctx.getTarget().isDead() == false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player zhou = ownerOf(ctx);
            Player target = ctx.getTarget();
            GameEngine e = ctx.getEngine();
            if (!askYes(e, zhou.getSeatId(), "fenji", target.getSeatId())) {
                return;
            }
            e.loseHp(zhou, 1, "fenJi");
            if (!zhou.isDead() && zhou.getHp() > 0 && !target.isDead()) {
                e.drawCards(target, 2);
            }
        }
    }

    // ---------- 张角 雷击(755)、鬼道(79)、黄天(80) ----------

    static final class LeiJiSkill extends BaseGeneralSkill {
        LeiJiSkill() {
            super(755, "雷击", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && "play_shan".equals(ctx.getPurpose())
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                    && !otherAlive(ctx.getEngine(), ownerOf(ctx)).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player zj = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askYes(e, zj.getSeatId(), "leiji", zj.getSeatId())) {
                return;
            }
            Player t = pickSeat(e, zj.getSeatId(), "leiji_target", otherAlive(e, zj));
            if (t == null) {
                return;
            }
            Card marker = Card.of(-770000 - topNumberCounter(zj), "杀", Suit.CLUB, 6);
            JudgeRunner.Result res = e.runSkillJudge(t, marker, "leiJi", (flip, o) -> false);
            Suit s = res.effectiveFlipped() != null ? res.effectiveFlipped().getEffectiveSuit() : Suit.UNKNOWN;
            if (s == Suit.SPADE) {
                e.dealDamage(t, zj, 2, "thunder", null);
            } else if (s == Suit.CLUB) {
                if (zj.getHp() < zj.getMaxHp()) {
                    e.healPlayer(zj, 1);
                }
                e.dealDamage(t, zj, 1, "thunder", null);
            }
        }

        private static int topNumberCounter(Player zj) {
            return zj.getSeatId() * 100 + zj.getHand().size();
        }
    }

    static final class GuiDaoSkill extends BaseGeneralSkill {
        GuiDaoSkill() {
            super(79, "鬼道", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.JUDGE_REPLACE);
        }

        private List<Card> blackMaterials(Player p) {
            List<Card> out = new ArrayList<>();
            for (Card c : p.getHand()) {
                if (c.getEffectiveSuit().isBlack() && !c.hasConvertView()) {
                    out.add(c);
                }
            }
            for (EquipSlot slot : EquipSlot.values()) {
                p.getEquipment(slot).ifPresent(eq -> {
                    if (eq.getCard().getEffectiveSuit().isBlack() && !eq.getCard().hasConvertView()) {
                        out.add(eq.getCard());
                    }
                });
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getJudge() != null
                    && !ctx.getJudge().hasReplacedBy(ctx.getOwnerSeatId()) && !blackMaterials(ownerOf(ctx)).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player zj = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askYes(e, zj.getSeatId(), "guidao", zj.getSeatId())) {
                return;
            }
            List<Card> pool = blackMaterials(zj);
            Card pick = pickCard(e, zj, "guidao_card", pool, true);
            if (pick == null) {
                return;
            }
            Card chosenJudge = ctx.getJudge().getEffectiveFlipped();
            if (chosenJudge != null) {
                chosenJudge.clearConvertView();
            }
            if (zj.getHand().remove(pick)) {
                ctx.getJudge().exchangeJudgeCard(pick, zj.getSeatId());
                e.getSkillEngine().notifyCardLost(zj, List.of(pick), "guiDao");
            } else {
                EquipSlot slot = slotOf(zj, pick);
                if (slot == null) {
                    return;
                }
                e.removeEquipment(zj, slot, "guiDao", com.sgsreplica.core.sgs.model.EquipDest.DETACHED, null);
                ctx.getJudge().exchangeJudgeCard(pick, zj.getSeatId());
            }
        }
    }

    static final class HuangTianSkill extends BaseGeneralSkill {
        HuangTianSkill() {
            super(80, "黄天", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.TRIGGERED), 20, TriggerTiming.LORD_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player lord = ownerOf(ctx);
            Player actor = ctx.getActor();
            if (!aliveOwner(ctx) || lord.getIdentity() != com.sgsreplica.core.sgs.model.Identity.LORD
                    || ctx.getTiming() != TriggerTiming.LORD_SKILL || !"huangTian".equals(ctx.getPurpose())
                    || actor == null || actor.isDead() || actor.getSeatId() == lord.getSeatId()
                    || actor.getCountry() != 4 || ctx.getState().getCurrentPlayer() != actor
                    || ctx.getState().getPhase() != Phase.PLAY) {
                return false;
            }
            SkillState st = ctx.getSkillState();
            String key = "turn:htGiven:" + actor.getSeatId();
            return (st == null || st.getCounter(key, 0) == 0) && !trueShanLightning(actor).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player lord = ownerOf(ctx);
            Player giver = ctx.getActor();
            GameEngine e = ctx.getEngine();
            List<Card> pool = trueShanLightning(giver);
            Card chosen = pickCard(e, giver, "huangtian_card", pool, false);
            if (chosen == null) {
                return;
            }
            Map<String, String> attrs = new TreeMap<>();
            attrs.put("purpose", "huangtian");
            attrs.put("giver", String.valueOf(giver.getSeatId()));
            e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, giver.getSeatId(), lord.getSeatId(),
                    chosen, 1, attrs));
            if (e.giveCards(giver, lord, List.of(chosen), "huangtian") > 0) {
                if (ctx.getSkillState() != null) {
                    ctx.getSkillState().setCounter("turn:htGiven:" + giver.getSeatId(), 1);
                }
                ctx.setFlag("handled", true);
            }
        }

        private static List<Card> trueShanLightning(Player p) {
            List<Card> out = new ArrayList<>();
            for (Card c : p.getHand()) {
                if (!c.hasConvertView() && (c.isShan() || c.getSpellId() == Card.SPELL_LIGHTNING)) {
                    out.add(c);
                }
            }
            return out;
        }
    }

    // ---------- 于吉 蛊惑(469) 与派生缠怨(470) ----------

    static final class GuHuoSkill extends BaseGeneralSkill implements AttachAwareSkill {
        static final List<Integer> DECLARABLE = List.of(1, 82, 2, 3, 13, 6, 12, 10, 9, 14, 7, 8, 5, 4, 83, 85);
        private SkillState boundState;

        GuHuoSkill() {
            super(469, "蛊惑", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_CONVERT);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            engine.addDeclaredPlayGuard(this::guardDeclaredCard);
        }

        private static boolean isSupportPurpose(String purpose) {
            if ("play".equals(purpose) || "wuxie".equals(purpose) || "dying_peach".equals(purpose)) {
                return true;
            }
            return purpose != null && (purpose.contains("sha") || purpose.contains("shan")
                    || purpose.contains("tao") || purpose.contains("duel"));
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getSkillState() == null
                    || ctx.getSkillState().getCounter("turn:guhuoUsed", 0) > 0) {
                return false;
            }
            int targetSpell = ctx.getNumeric("convertSpellId", -1);
            if (!DECLARABLE.contains(targetSpell)) {
                return false;
            }
            String purpose = ctx.getPurpose();
            if ("play".equals(purpose)) {
                return isOwnerPlayStage(ctx, owner);
            }
            return isSupportPurpose(purpose);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            boundState = ctx.getSkillState();
            int spell = ctx.getNumeric("convertSpellId", -1);
            addConversionRule(ctx, new ConversionRule(469, "guhuo", ctx.getOwnerSeatId(), spell,
                    spellNameOf(spell), "normal", false, null, null, 1));
        }

        private boolean guardDeclaredCard(GameEngine e, Player actor, Card mainCard,
                                          List<Card> materials, String stage) {
            if (mainCard == null || !"guhuo".equals(mainCard.getConvertSkill())) {
                return true;
            }
            if (boundState != null) {
                boundState.setCounter("turn:guhuoUsed", 1);
            }
            int declaredSpell = mainCard.getSpellId();
            Player yuji = findYuJi(e);
            if (yuji == null) {
                return true;
            }
            // 从当前回合角色座位环起询问其他存活且未持缠怨角色是否质疑；有人质疑立即停止
            Integer doubterSeat = null;
            List<Player> seats = e.getState().getSeats();
            int n = seats.size();
            int start = e.getState().getCurrentPlayerIndex();
            for (int k = 0; k < n; k++) {
                Player p = seats.get((start + k) % n);
                if (p.isDead() || p.getSeatId() == yuji.getSeatId() || hasChanyuan(p)) {
                    continue;
                }
                RequestDecision d = e.askRawDecision(p.getSeatId(), Request.of(RequestType.CONFIRM,
                        p.getSeatId(), yuji.getSeatId(), yuji.getSeatId(), List.of(), 0, 1,
                        Map.of("purpose", "guhuo_doubt", "declaredSpell", String.valueOf(declaredSpell),
                                "declaredName", mainCard.getName(), "stage", stage == null ? "" : stage)));
                if (d != null && "doubt".equals(d.getAction())) {
                    doubterSeat = p.getSeatId();
                    break;
                }
            }
            Map<String, String> attrs = new TreeMap<>();
            attrs.put("declaredSpell", String.valueOf(declaredSpell));
            attrs.put("origSpellId", String.valueOf(mainCard.getOriginalSpellId()));
            attrs.put("origName", mainCard.getOriginalName());
            if (doubterSeat == null) {
                attrs.put("result", "no_doubt_ok");
                e.getEventBus().publish(new GameEvent(EventType.GU_HUO, yuji.getSeatId(), 0, mainCard, 1, attrs));
                return true;
            }
            attrs.put("doubterSeat", String.valueOf(doubterSeat));
            e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, yuji.getSeatId(), doubterSeat,
                    mainCard, 1, Map.of("purpose", "guhuo_flip", "origSpellId",
            String.valueOf(mainCard.getOriginalSpellId()))));
            if (isOriginalType(mainCard, declaredSpell)) {
                attrs.put("result", "true_chanyuan");
                e.getSkillEngine().grantGeneralSkill(doubterSeat, 470);
                e.getEventBus().publish(new GameEvent(EventType.GU_HUO, yuji.getSeatId(), doubterSeat,
                        mainCard, 1, attrs));
                return true;
            }
            attrs.put("result", "false_void");
            e.getEventBus().publish(new GameEvent(EventType.GU_HUO, yuji.getSeatId(), doubterSeat,
                    mainCard, 0, attrs));
            return false;
        }

        private static Player findYuJi(GameEngine e) {
            for (Player p : e.getState().getSeats()) {
                if (p.getActiveGeneralSkillIds().contains(469) && !p.isDead()) {
                    return p;
                }
            }
            return null;
        }

        static boolean hasChanyuan(Player p) {
            return p.getActiveGeneralSkillIds().contains(470);
        }

        /** 原物理牌本身是否属于所声明牌种（以 originalSpellId 为准不受临时转化视图影响；杀类 1 均算杀）。 */
        static boolean isOriginalType(Card orig, int declaredSpell) {
            if (orig == null) {
                return false;
            }
            int base = orig.getOriginalSpellId();
            if (declaredSpell == Card.SPELL_SHA) {
                // 只认原牌 SpellId=1（普通/火/雷杀原 SpellId 均 1），不能调 isSha() 因视图期 getSpellId 已被改写
                return base == Card.SPELL_SHA;
            }
            return base == declaredSpell;
        }

        static String spellNameOf(int spell) {
            return switch (spell) {
                case 1 -> "杀";
                case 82 -> "酒";
                case 2 -> "闪";
                case 3 -> "桃";
                case 13 -> "无懈可击";
                case 6 -> "五谷丰登";
                case 12 -> "桃园结义";
                case 10 -> "万箭齐发";
                case 9 -> "南蛮入侵";
                case 14 -> "借刀杀人";
                case 7 -> "无中生有";
                case 8 -> "决斗";
                case 5 -> "过河拆桥";
                case 4 -> "顺手牵羊";
                case 83 -> "火攻";
                case 85 -> "铁索连环";
                default -> "杀";
            };
        }
    }

    static final class ChanyuanSkill extends BaseGeneralSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private java.util.function.Predicate<SkillBinding> vetoRule;

        ChanyuanSkill() {
            super(470, "缠怨", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TURN_START);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            vetoRule = b -> {
                if (b.getOwnerSeatId() != ownerSeatId || b.getSkill().skillId() == 470) {
                    return false;
                }
                Player p = engine.gameEngine().getState() != null
                        ? engine.gameEngine().getState().getSeatById(ownerSeatId) : null;
                return p != null && p.getHp() == 1;
            };
            engine.addSkillVetoRule(vetoRule);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (vetoRule != null) {
                engine.removeSkillVetoRule(vetoRule);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            // 常驻技能失效规则由 AttachAwareSkill 注册
        }
    }
}
