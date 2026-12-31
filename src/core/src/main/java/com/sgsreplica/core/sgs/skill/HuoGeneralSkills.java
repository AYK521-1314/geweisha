package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.rule.TrickRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static com.sgsreplica.core.sgs.skill.FengGeneralSkills.otherAlive;
import static com.sgsreplica.core.sgs.skill.FengGeneralSkills.pickCard;
import static com.sgsreplica.core.sgs.skill.FengGeneralSkills.pickSeat;
import static com.sgsreplica.core.sgs.skill.FengGeneralSkills.askYes;
import static com.sgsreplica.core.sgs.skill.FengGeneralSkills.csvSeats;
import static com.sgsreplica.core.sgs.skill.FengGeneralSkills.slotOf;

/** B1-1 火包 8 将剩余 13 技能（马术 70 复用既有 MaShuSkill），全部挂 SkillEngine 钩子。 */
final class HuoGeneralSkills {
    private HuoGeneralSkills() {
    }

    // ---------- 典韦 强袭(91) ----------

    static final class QiangXiSkill extends BaseGeneralSkill {
        QiangXiSkill() {
            super(91, "强袭", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && isOwnPlayPhase(ctx, owner) && "qiangXi".equals(ctx.getPurpose())
                    && ctx.getSkillState() != null && ctx.getSkillState().getCounter("turn:qxUsed", 0) == 0
                    && !otherAlive(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Card> weapons = weaponCards(owner);
            Map<String, String> attrs = new TreeMap<>();
            attrs.put("purpose", "qiangXi_cost_type");
            attrs.put("hasWeapon", String.valueOf(!weapons.isEmpty()));
            attrs.put("hp", String.valueOf(owner.getHp()));
            ctx.getSkillState().setCounter("turn:qxUsed", 1);
            ctx.setFlag("handled", true);

            // 失血路径先在失血前确定射程内合法目标，保证 1 血失血阵亡后仍能打出伤害（FAQ）
            List<Player> beforePool = inRangeTargets(e, owner, false);
            RequestDecision d = e.askRawDecision(owner.getSeatId(), Request.of(RequestType.CONFIRM,
                    owner.getSeatId(), owner.getSeatId(), owner.getSeatId(), List.of(), 0, 1, attrs));
            boolean useWeapon = (d != null && "weapon".equals(d.getAction())) || (weapons.isEmpty());
            if (!useWeapon && d != null && !"hp".equals(d.getAction())) {
                useWeapon = !weapons.isEmpty();
            }
            List<Player> pool = beforePool;
            if (useWeapon && !weapons.isEmpty()) {
                Card w = pickCard(e, owner, "qiangXi_weapon", weapons, false);
                if (w != null) {
                    e.discardPlayerCard(owner, w, "qiangXi_weapon");
                }
                // 弃武器后重算攻击范围（不算已弃掉的那把武器，FAQ）
                pool = inRangeTargets(e, owner, false);
            } else {
                e.loseHp(owner, 1, "qiangXi");
            }
            Player target = pickSeat(e, owner.getSeatId(), "qiangXi_target", pool);
            if (target != null) {
                // 即便典韦因失去体力阵亡，仍可继续对预选合法目标造成伤害（FAQ）
                e.dealDamage(target, owner, 1, "normal", null);
            }
        }

        private static List<Card> weaponCards(Player p) {
            List<Card> out = new ArrayList<>();
            for (Card c : p.getHand()) {
                if (c.equipSlotOrNull() == EquipSlot.WEAPON) {
                    out.add(c);
                }
            }
            p.getEquipment(EquipSlot.WEAPON).ifPresent(eq -> out.add(eq.getCard()));
            return out;
        }

        private static List<Player> inRangeTargets(GameEngine e, Player owner, boolean includeSelf) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (p.isDead() || (!includeSelf && p.getSeatId() == owner.getSeatId())) {
                    continue;
                }
                if (DistanceRules.isInAttackRange(e.getState(), owner, p, true)) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    // ---------- 荀彧 驱虎(92)、节命(93) ----------

    static final class QuHuSkill extends BaseGeneralSkill {
        QuHuSkill() {
            super(92, "驱虎", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && isOwnPlayPhase(ctx, owner) && "quHu".equals(ctx.getPurpose())
                    && !owner.getHand().isEmpty()
                    && ctx.getSkillState() != null && ctx.getSkillState().getCounter("turn:quHuUsed", 0) == 0
                    && !targets(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player xy = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            ctx.getSkillState().setCounter("turn:quHuUsed", 1);
            ctx.setFlag("handled", true);
            Player target = pickSeat(e, xy.getSeatId(), "quHu_target", targets(e, xy));
            if (target == null) {
                return;
            }
            GameEngine.PindianOutcome res = e.runPindian(xy, target, "quHu");
            if (res.winnerSeatId() == xy.getSeatId()) {
                // 赢：目标①对其攻击范围内由荀彧指定的角色造成 1 伤害（不可含目标①自己，FAQ）
                List<Player> cand = new ArrayList<>();
                for (Player p : e.getState().getSeats()) {
                    if (!p.isDead() && p.getSeatId() != target.getSeatId()
                            && DistanceRules.isInAttackRange(e.getState(), target, p, true)) {
                        cand.add(p);
                    }
                }
                Player victim = pickSeat(e, xy.getSeatId(), "quHu_hurt_target", cand);
                if (victim != null) {
                    e.dealDamage(victim, target, 1, "normal", null);
                }
            } else {
                e.dealDamage(xy, target, 1, "normal", null);
            }
        }

        private static List<Player> targets(GameEngine e, Player xy) {
            List<Player> out = new ArrayList<>();
            for (Player p : otherAlive(e, xy)) {
                if (p.getHp() > xy.getHp() && !p.getHand().isEmpty()
                        && !e.getSkillEngine().isPindianTargetProhibited(p)) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    static final class JieMingSkill extends BaseGeneralSkill {
        JieMingSkill() {
            super(93, "节命", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getVictim() == ownerOf(ctx)
                    && ctx.getDamage().getAmount() > 0 && ownerOf(ctx).getHp() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player xy = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            int times = Math.max(1, ctx.getDamage().getAmount());
            for (int i = 0; i < times && !xy.isDead() && !e.getState().isGameOver(); i++) {
                List<Player> pool = new ArrayList<>();
                for (Player p : e.getState().getSeats()) {
                    if (!p.isDead()) {
                        pool.add(p);
                    }
                }
                Player t = pickSeat(e, xy.getSeatId(), "jieMing_target", pool);
                if (t == null) {
                    break;
                }
                int cap = Math.min(t.getMaxHp(), 5);
                if (t.getHand().size() < cap) {
                    e.drawCards(t, cap - t.getHand().size());
                }
            }
        }
    }

    // ---------- 庞统 连环(94)、涅槃(95) ----------

    static final class LianHuanSkill extends BaseGeneralSkill {
        LianHuanSkill() {
            super(94, "连环", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getNumeric("convertSpellId", -1) == Card.SPELL_TIESUO
                    && ("play".equals(ctx.getPurpose()) || "recast".equals(ctx.getPurpose()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player pt = ownerOf(ctx);
            addConversionRule(ctx, new ConversionRule(94, "lianhuan", pt.getSeatId(), Card.SPELL_TIESUO,
                    "铁索连环", "normal", false, null, null, 1, Suit.CLUB));
        }
    }

    static final class NiePanSkill extends BaseGeneralSkill {
        NiePanSkill() {
            super(95, "涅槃", EnumSet.of(SkillTag.LIMITED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getTiming() == TriggerTiming.DYING
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == ctx.getOwnerSeatId()
                    && ownerOf(ctx).getHp() <= 0
                    && ctx.getSkillState() != null && !ctx.getSkillState().isLimitedUsed();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player pt = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askYes(e, pt.getSeatId(), "niepan", pt.getSeatId())) {
                return;
            }
            ctx.getSkillState().setLimitedUsed(true);
            // 弃置区域里所有牌（手牌、装备区装备、判定区延时锦囊）
            e.clearAllCardsInZones(pt, "niepan_clear");
            // 复原武将牌（翻面翻回正面 + 取消横置，FAQ）
            if (pt.isFaceDown()) {
                pt.setFaceDown(false);
                pt.incFlipCount();
                e.getEventBus().publish(new GameEvent(EventType.PLAYER_FLIP, pt.getSeatId(), pt.getSeatId(),
                        null, pt.getFlipCount(), Map.of("faceDown", "false", "reason", "niepan_reset")));
            }
            pt.setChained(false);
            e.drawCards(pt, 3);
            int need = Math.max(0, 3 - pt.getHp());
            if (need > 0) {
                e.recoverHp(pt, pt, need, "niepan");
            }
        }
    }

    // ---------- 卧龙诸葛亮 八阵(96)、火计(97)、看破(98) ----------

    static final class BaZhenSkill extends BaseGeneralSkill implements AttachAwareSkill, ArmorSkillProvider {
        private int ownerSeat;

        BaZhenSkill() {
            super(96, "八阵", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TURN_START);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            this.ownerSeat = ownerSeatId;
        }

        @Override
        public Skill provideArmorSkill(Player player) {
            if (player == null || player.getSeatId() != ownerSeat || player.isDead()
                    || player.getEquipment(EquipSlot.ARMOR).isPresent()) {
                return null;
            }
            return new VirtualBaguaSkill(player.getSeatId());
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            // 虚拟八卦由 ArmorSkillProvider 机制注入 TARGET_RESPONSE，受青釭 ignoreArmor 屏蔽
        }
    }

    private static final class VirtualBaguaSkill implements Skill {
        private final int seatId;

        VirtualBaguaSkill(int seatId) {
            this.seatId = seatId;
        }

        @Override public String id() { return "bazhen_virtual_" + seatId; }
        @Override public String name() { return "八阵"; }
        @Override public int skillId() { return 96; }
        @Override public Set<SkillTag> tags() { return Set.of(SkillTag.TRIGGERED); }
        @Override public Set<TriggerTiming> timings() { return Set.of(TriggerTiming.TARGET_RESPONSE); }
        @Override public int microPhase() { return 10; }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner() != null ? ctx.getOwner()
                    : ctx.getState().getSeatById(ctx.getOwnerSeatId());
            return owner != null && owner.getSeatId() == seatId && owner.getEquipment(EquipSlot.ARMOR).isEmpty()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == seatId
                    && !ctx.isIgnoreArmor() && ctx.getBoolean("needsShan");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ctx.getState().getSeatById(seatId);
            Card token = Card.of(-96000 - seatId, "杀", Suit.SPADE, 2);
            RequestDecision d = ctx.getEngine().askController(owner.getSeatId(), Request.of(
                    RequestType.CONFIRM, owner.getSeatId(), owner.getSeatId(), owner.getSeatId(),
                    List.of(token), 0, 1, Map.of("purpose", "bagua")));
            if (d != null && !d.getSelectedCardUids().isEmpty()
                    && ctx.getEngine().runBaguaJudge(owner, token)) {
                ctx.setFlag("shanProvided", true).addNumeric("shanCount", 1);
            }
        }
    }

    static final class HuoJiSkill extends BaseGeneralSkill {
        HuoJiSkill() {
            super(97, "火计", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && "play".equals(ctx.getPurpose())
                    && ctx.getNumeric("convertSpellId", -1) == Card.SPELL_HUOGONG;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(97, "huoji", ctx.getOwnerSeatId(), Card.SPELL_HUOGONG,
                    "火攻", "normal", false, "red", null, 1));
        }
    }

    static final class KanPoSkill extends BaseGeneralSkill {
        KanPoSkill() {
            super(98, "看破", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && "wuxie".equals(ctx.getPurpose())
                    && ctx.getNumeric("convertSpellId", -1) == Card.SPELL_WUXIE;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(98, "kanpo", ctx.getOwnerSeatId(), Card.SPELL_WUXIE,
                    "无懈可击", "normal", false, "black", null, 1));
        }
    }

    // ---------- 太史慈 天义(99) ----------

    static final class TianYiSkill extends BaseGeneralSkill {
        TianYiSkill() {
            super(99, "天义", EnumSet.of(SkillTag.ACTIVE), 40,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT, TriggerTiming.TARGET_MODIFY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return isOwnPlayPhase(ctx, owner) && "tianYi".equals(ctx.getPurpose())
                        && !owner.getHand().isEmpty()
                        && ctx.getSkillState() != null && ctx.getSkillState().getCounter("turn:tianYiUsed", 0) == 0
                        && !pindianTargets(ctx.getEngine(), owner).isEmpty();
            }
            int win = ctx.getSkillState() != null ? ctx.getSkillState().getCounter("turn:tianYiWin", 0) : 0;
            int lose = ctx.getSkillState() != null ? ctx.getSkillState().getCounter("turn:tianYiLose", 0) : 0;
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                if ("sha_limit".equals(ctx.getPurpose())) {
                    return win > 0 || lose > 0;
                }
                return "sha_distance".equals(ctx.getPurpose()) && win > 0;
            }
            return ctx.getTiming() == TriggerTiming.TARGET_MODIFY && "sha_target_limit".equals(ctx.getPurpose())
                    && win > 0 && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                if ("sha_distance".equals(ctx.getPurpose())) {
                    ctx.setFlag("shaDistanceUnlimited", true);
                    return;
                }
                if (ctx.getSkillState().getCounter("turn:tianYiLose", 0) > 0) {
                    ctx.setFlag("unlimitedSha", false).setNumeric("shaLimit", 0);
                } else {
                    ctx.addNumeric("shaLimit", 1);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.TARGET_MODIFY) {
                ctx.addNumeric("maxTargets", 1);
                return;
            }
            ctx.getSkillState().setCounter("turn:tianYiUsed", 1);
            ctx.setFlag("handled", true);
            Player t = pickSeat(ctx.getEngine(), owner.getSeatId(), "tianYi_target",
                    pindianTargets(ctx.getEngine(), owner));
            if (t == null) {
                return;
            }
            GameEngine.PindianOutcome res = ctx.getEngine().runPindian(owner, t, "tianYi");
            if (res.winnerSeatId() == owner.getSeatId()) {
                ctx.getSkillState().setCounter("turn:tianYiWin", 1);
            } else {
                ctx.getSkillState().setCounter("turn:tianYiLose", 1);
            }
        }

        private static List<Player> pindianTargets(GameEngine e, Player self) {
            List<Player> out = new ArrayList<>();
            for (Player p : otherAlive(e, self)) {
                if (!p.getHand().isEmpty() && !e.getSkillEngine().isPindianTargetProhibited(p)) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    // ---------- 庞德 鞬出(364)（马术 70 复用已有） ----------

    static final class JianChuSkill extends BaseGeneralSkill {
        JianChuSkill() {
            super(364, "鞬出", EnumSet.of(SkillTag.TRIGGERED), 5,
                    TriggerTiming.CARD_TARGETING, TriggerTiming.CARD_RESPONSE_READY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                return ctx.getTarget() != null && ctx.getSkillState() != null
                        && ctx.getSkillState().getCounter(strongKey(ctx.getCard(), ctx.getTarget()), 0) > 0;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() != owner.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isSha() && !areaPool(ctx.getTarget()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player pd = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                ctx.setFlag("forbidShan", true);
                ctx.getSkillState().setCounter(strongKey(ctx.getCard(), ctx.getTarget()), 0);
                return;
            }
            Player target = ctx.getTarget();
            Card shaCard = ctx.getCard();
            if (!askYes(e, pd.getSeatId(), "jianChu", target.getSeatId())) {
                return;
            }
            Card picked = pickCard(e, pd, "jianChu_card", areaPool(target), true);
            if (picked == null) {
                return;
            }
            boolean isEquip = picked.equipSlotOrNull() != null;
            if (isEquip) {
                e.discardPlayerCard(target, picked, "jianChu");
            } else {
                e.discardHandCardBy(target, picked, pd, "jianChu");
            }
            if (isEquip) {
                ctx.getSkillState().setCounter(strongKey(shaCard, target), 1);
            } else {
                // 非装备牌：目标获得此【杀】（含转化材料原牌），本杀不再结算后续响应/伤害
                transferShaToTarget(e, pd, target, shaCard);
            }
        }

        private static void transferShaToTarget(GameEngine e, Player from, Player target, Card shaCard) {
            List<Card> toMove = new ArrayList<>();
            if (!shaCard.getMaterialUids().isEmpty()) {
                for (Integer uid : shaCard.getMaterialUids()) {
                    for (Player p : e.getState().getSeats()) {
                        Card inHand = p.getHand().stream().filter(c -> c.getUid() == uid).findFirst().orElse(null);
                        if (inHand != null) {
                            p.getHand().remove(inHand);
                            toMove.add(inHand);
                        }
                    }
                    Card inDisc = e.getState().getDiscardPile().stream()
                            .filter(c -> c.getUid() == uid).findFirst().orElse(null);
                    if (inDisc != null) {
                        e.getState().getDiscardPile().remove(inDisc);
                        toMove.add(inDisc);
                    }
                }
            }
            if (toMove.isEmpty()) {
                e.getState().getDiscardPile().remove(shaCard);
                shaCard.clearConvertView();
                toMove.add(shaCard);
            }
            for (Card c : toMove) {
                c.clearConvertView();
                target.getHand().add(c);
            }
            e.getSkillEngine().markShaGivenAway(shaCard, target.getSeatId());
            e.getEventBus().publish(new GameEvent(EventType.CARD_GIVE, from.getSeatId(), target.getSeatId(),
                    shaCard, toMove.size(), Map.of("reason", "jianChu_get_sha")));
        }

        private static String strongKey(Card c, Player t) {
            return "turn:jcS:" + (c != null ? c.getUid() : -1) + ":" + t.getSeatId();
        }

        private static List<Card> areaPool(Player target) {
            List<Card> out = new ArrayList<>(target.getHand());
            for (EquipSlot slot : EquipSlot.values()) {
                target.getEquipment(slot).ifPresent(eq -> out.add(eq.getCard()));
            }
            return out;
        }
    }

    // ---------- 颜良文丑 双雄(101) ----------

    static final class ShuangXiongSkill extends BaseGeneralSkill {
        ShuangXiongSkill() {
            super(101, "双雄", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_DRAW_START, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_CONVERT) {
                return "play".equals(ctx.getPurpose())
                        && ctx.getNumeric("convertSpellId", -1) == Card.SPELL_JUEDOU
                        && ctx.getSkillState() != null
                        && ctx.getSkillState().getCounter("turn:sxColor", 0) != 0
                        && isOwnerPlayStage(ctx, owner);
            }
            return ctx.getPhase() == com.sgsreplica.core.sgs.model.Phase.DRAW
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_CONVERT) {
                int color = ctx.getSkillState().getCounter("turn:sxColor", 0);
                String need = color == 1 ? "black" : "red";
                addConversionRule(ctx, new ConversionRule(101, "shuangxiong", owner.getSeatId(),
                        Card.SPELL_JUEDOU, "决斗", "normal", false, need, null, 1));
                return;
            }
            if (!askYes(e, owner.getSeatId(), "shuangXiong", owner.getSeatId())) {
                return;
            }
            ctx.setFlag("skipDraw", true);
            ctx.getSkillState().setCounter("turn:sxColor", 0);
            Card marker = Card.of(-101000 - owner.getSeatId(), "决斗", Suit.HEART, 7);
            com.sgsreplica.core.sgs.resolution.JudgeRunner.Result res =
                    e.runSkillJudge(owner, marker, "shuangXiong", (f, o) -> false);
            Card eff = res.effectiveFlipped();
            if (eff == null || !e.getState().getDiscardPile().remove(eff)) {
                return;
            }
            owner.getHand().add(eff);
            e.getSkillEngine().notifyCardGained(owner, List.of(eff), "shuangXiong_judge");
            ctx.getSkillState().setCounter("turn:sxColor", eff.getEffectiveSuit().isRed() ? 1 : 2);
        }
    }

    // ---------- 袁绍 乱击(102)、血裔(103) ----------

    static final class LuanJiSkill extends BaseGeneralSkill {
        LuanJiSkill() {
            super(102, "乱击", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && "play".equals(ctx.getPurpose())
                    && ctx.getNumeric("convertSpellId", -1) == Card.SPELL_WANJIAN;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            addConversionRule(ctx, new ConversionRule(102, "luanji", ctx.getOwnerSeatId(), Card.SPELL_WANJIAN,
                    "万箭齐发", "normal", false, null, null, 2, null, true));
        }
    }

    static final class XueYiSkill extends BaseGeneralSkill {
        XueYiSkill() {
            super(103, "血裔", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.LOCKED), 20, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && "hand_limit".equals(ctx.getPurpose())
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            int qunOthers = 0;
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getCountry() == 4 && p.getSeatId() != ctx.getOwnerSeatId()) {
                    qunOthers++;
                }
            }
            ctx.addNumeric("handLimit", qunOthers * 2);
        }
    }
}
