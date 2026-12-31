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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.askAction;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.askYes;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.discardOneOwnedCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.discardOwnedCards;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.giveHandCards;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.isBasicCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.otherAlive;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickCard;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickCards;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.pickSeat;
import static com.sgsreplica.core.sgs.skill.LinShanSkillSupport.transferOneCard;

/** B1-2a 林包 8 将 19 个 SpellId 技能实现（全部走 SkillEngine 钩子，不含武将 ID 分支）。 */
final class LinGeneralSkills {
    private LinGeneralSkills() {
    }

    // ---------- 徐晃：断粮(380)、截辎(381) ----------

    static final class DuanLiangSkill extends BaseGeneralSkill {
        DuanLiangSkill() {
            super(380, "断粮", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getNumeric("convertSpellId", 0) == Card.SPELL_BINGLIANG;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            addConversionRule(ctx, new ConversionRule(380, "duanLiang", owner.getSeatId(),
                    Card.SPELL_BINGLIANG, "兵粮寸断", "normal", true, "black", "basic_or_equip", 1));
        }
    }

    static final class JieZiSkill extends BaseGeneralSkill {
        JieZiSkill() {
            super(381, "截辎", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PHASE_SKIPPED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getPhase() != Phase.DRAW || ctx.getActor() == null) {
                return false;
            }
            boolean other = ctx.getActor().getSeatId() != owner.getSeatId();
            return other && ("QIAO_BIAN".equals(ctx.getPurpose()) || "SHEN_SU".equals(ctx.getPurpose()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.getEngine().drawCards(ownerOf(ctx), 1);
        }
    }

    // ---------- 曹丕：行殇(105)、放逐(106)、颂威(107) ----------

    static final class XingShangSkill extends BaseGeneralSkill {
        XingShangSkill() {
            super(105, "行殇", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() != owner.getSeatId() && !ctx.getBoolean("gameWouldEnd");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            Player victim = ctx.getTarget();
            if (!askYes(e, owner, "ls_yes:xingshang", victim, false)) {
                return;
            }
            List<Card> handCards = new ArrayList<>(victim.getHand());
            giveHandCards(e, victim, owner, handCards, "xing_shang");
            for (EquipSlot slot : EquipSlot.values()) {
                if (victim.getEquipment(slot).isPresent()) {
                    e.removeEquipment(victim, slot, "xing_shang", EquipDest.TO_RECEIVER_HAND, owner);
                }
            }
        }
    }

    static final class FangZhuSkill extends BaseGeneralSkill {
        FangZhuSkill() {
            super(106, "放逐", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && owner.getHp() > 0 && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && !otherAlive(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            Player target = pickSeat(e, owner, "ls_seat:fangZhu_target", otherAlive(e, owner), false);
            if (target == null || !askYes(e, owner, "ls_yes:fangZhu", target, false)) {
                return;
            }
            int x = Math.max(0, owner.getMaxHp() - owner.getHp());
            if (x > 0) {
                e.drawCards(target, x);
            }
            e.flipPlayer(target, "fang_zhu");
        }
    }

    static final class SongWeiSkill extends BaseGeneralSkill {
        SongWeiSkill() {
            super(107, "颂威", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.TRIGGERED), 20, TriggerTiming.JUDGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player judgeActor = ctx.getActor();
            Card effective = ctx.getJudge() != null ? ctx.getJudge().getEffectiveFlipped() : null;
            return aliveOwner(ctx) && owner.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LORD
                    && judgeActor != null && judgeActor.getSeatId() != owner.getSeatId()
                    && judgeActor.getCountry() == 1 && effective != null && effective.isBlack();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (askYes(ctx.getEngine(), ctx.getActor(), "ls_yes:songwei", owner, false)) {
                ctx.getEngine().putCardsToHandFromDeck(owner, 1);
            }
        }
    }

    // ---------- 孙坚：英魂(108) ----------

    static final class YingHunSkill extends BaseGeneralSkill {
        YingHunSkill() {
            super(108, "英魂", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId() && owner.getMaxHp() > owner.getHp()
                    && !otherAlive(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            Player target = pickSeat(e, owner, "ls_seat:yingHun_target", otherAlive(e, owner), false);
            if (target == null || target.isDead()) {
                return;
            }
            int x = owner.getMaxHp() - owner.getHp();
            String opt = x == 1 ? "opt1" : askAction(e, owner, "ls_yinghun_opt", "opt1");
            if ("opt2".equals(opt) || "2".equals(opt)) {
                e.drawCards(target, 1);
                List<Card> pool = e.cardsInHandAndEquip(target);
                int want = Math.min(x, pool.size());
                List<Card> drop = pickCards(e, target, "yingHun_discardX", pool, want, want, false);
                discardOwnedCards(e, target, drop, "ying_hun");
            } else {
                e.drawCards(target, x);
                List<Card> pool = e.cardsInHandAndEquip(target);
                if (!pool.isEmpty()) {
                    List<Card> drop = pickCards(e, target, "yingHun_discard1", pool, 1, 1, false);
                    discardOwnedCards(e, target, drop, "ying_hun");
                }
            }
        }
    }

    // ---------- 董卓：酒池(109)、肉林(110)、崩坏(111)、暴虐(112) ----------

    static final class JiuChiSkill extends BaseGeneralSkill {
        JiuChiSkill() {
            super(109, "酒池", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getNumeric("convertSpellId", 0) != Card.SPELL_JIU) {
                return false;
            }
            if ("play".equals(ctx.getPurpose())) {
                return isOwnerPlayStage(ctx, owner)
                        && owner.getTurnFlags().getJiuUsed() < ctx.getEngine().getConfig().getDefaultJiuLimit();
            }
            return true;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            addConversionRule(ctx, new ConversionRule(109, "jiuChi", owner.getSeatId(), Card.SPELL_JIU,
                    "酒", "normal", false, null, null, 1, Suit.SPADE));
        }
    }

    static final class RouLinSkill extends BaseGeneralSkill {
        RouLinSkill() {
            super(110, "肉林", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.RESPONSE_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null || !ctx.getCard().isSha()) {
                return false;
            }
            boolean dongHitsFemale = ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getTarget() != null && ctx.getTarget().getGender() == 2;
            boolean femaleHitsDong = ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getActor() != null && ctx.getActor().getGender() == 2;
            return dongHitsFemale || femaleHitsDong;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("responseCount", 1);
        }
    }

    static final class BengHuaiSkill extends BaseGeneralSkill {
        BengHuaiSkill() {
            super(111, "崩坏", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getPhase() != Phase.END || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != owner.getSeatId()) {
                return false;
            }
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && p.getHp() < owner.getHp()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            String opt = askAction(ctx.getEngine(), owner, "ls_benghuai_opt", "hp");
            if ("maxHp".equals(opt) || "max_hp".equals(opt) || "2".equals(opt)) {
                ctx.getEngine().modifyMaxHp(owner, -1, "beng_huai");
            } else {
                ctx.getEngine().loseHp(owner, 1, "beng_huai");
            }
        }
    }

    static final class BaoNueSkill extends BaseGeneralSkill {
        BaoNueSkill() {
            super(112, "暴虐", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player src = ctx.getDamage() != null ? ctx.getDamage().getSource() : null;
            return aliveOwner(ctx) && src != null && !src.isDead()
                    && src.getSeatId() != owner.getSeatId() && src.getCountry() == 4;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player src = ctx.getDamage().getSource();
            GameEngine e = ctx.getEngine();
            if (!askYes(e, src, "ls_yes:baonue", owner, false)) {
                return;
            }
            Card anchor = ctx.getCard() != null ? ctx.getCard() : e.newVirtualCardMeta(112, "暴虐");
            var r = e.runSkillJudge(src, anchor, "bao_nue",
                    (flip, o) -> flip.getEffectiveSuit() == Suit.SPADE);
            if (r.success()) {
                e.healPlayer(owner, 1);
            }
        }
    }

    // ---------- 祝融：巨象(113)、烈刃(114) ----------

    static final class JuXiangSkill extends BaseGeneralSkill {
        JuXiangSkill() {
            super(113, "巨象", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_TARGETING, TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGETING) {
                return "nanman".equals(ctx.getPurpose()) && ctx.getTarget() != null
                        && ctx.getTarget().getSeatId() == owner.getSeatId()
                        && ctx.getCard().getSpellId() == Card.SPELL_NANMAN;
            }
            return ctx.getTiming() == TriggerTiming.CARD_SETTLED
                    && ctx.getNumeric("sourceSeatId", -1) != owner.getSeatId()
                    && (ctx.getCard().getOriginalSpellId() == Card.SPELL_NANMAN
                    || ctx.getCard().getSpellId() == Card.SPELL_NANMAN)
                    && ctx.getState().getDiscardPile().contains(ctx.getCard());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.CARD_TARGETING) {
                ctx.setFlag("ineffective", true).put("ineffectiveReason", "ju_xiang");
                return;
            }
            Player owner = ownerOf(ctx);
            Card c = ctx.getCard();
            ctx.getState().getDiscardPile().remove(c);
            c.clearConvertView();
            owner.getHand().add(c);
            ctx.getEngine().getSkillEngine().notifyCardGained(owner, List.of(c), "ju_xiang");
            ctx.getEngine().getEventBus().publish(new GameEvent(EventType.CARD_GIVE, ctx.getNumeric("sourceSeatId", 0),
                    owner.getSeatId(), c, 1, Map.of("reason", "ju_xiang")));
        }
    }

    static final class LieRenSkill extends BaseGeneralSkill {
        LieRenSkill() {
            super(114, "烈刃", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player victim = ctx.getTarget();
            Card dmgCard = ctx.getDamage() != null ? ctx.getDamage().getSourceCard() : null;
            return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getSource() != null
                    && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                    && !owner.getHand().isEmpty()
                    && victim != null && !victim.isDead() && !victim.getHand().isEmpty()
                    && dmgCard != null && dmgCard.isSha()
                    && !ctx.getEngine().getSkillEngine().isPindianTargetProhibited(victim);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player victim = ctx.getTarget();
            GameEngine e = ctx.getEngine();
            if (e.getSkillEngine().isPindianTargetProhibited(victim)) {
                return;
            }
            if (!askYes(e, owner, "ls_yes:lieRen", victim, false)) {
                return;
            }
            GameEngine.PindianOutcome r = e.runPindian(owner, victim, "lie_ren");
            if (r.winnerSeatId() == owner.getSeatId()) {
                List<Card> pool = e.cardsInHandAndEquip(victim);
                Card chosen = pickCard(e, owner, "lieRen_take", pool, false);
                if (chosen != null) {
                    transferOneCard(e, victim, owner, chosen, "lie_ren");
                }
            }
        }
    }

    // ---------- 孟获：祸首(115)、再起(116) ----------

    static final class HuoShouSkill extends BaseGeneralSkill {
        HuoShouSkill() {
            super(115, "祸首", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_TARGETING,
                    TriggerTiming.AOE_SOURCE_ADJUST, TriggerTiming.WUXIE_SCOPE_PROHIBIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null
                    || ctx.getCard().getSpellId() != Card.SPELL_NANMAN) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.AOE_SOURCE_ADJUST) {
                return true;
            }
            return ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && (("nanman".equals(ctx.getPurpose())
                    && ctx.getTiming() == TriggerTiming.CARD_TARGETING)
                    || ctx.getTiming() == TriggerTiming.WUXIE_SCOPE_PROHIBIT);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.AOE_SOURCE_ADJUST) {
                ctx.setNumeric("damageSourceSeatId", ownerOf(ctx).getSeatId());
            } else if (ctx.getTiming() == TriggerTiming.WUXIE_SCOPE_PROHIBIT) {
                ctx.setFlag("prohibited", true);
            } else {
                ctx.setFlag("ineffective", true).put("ineffectiveReason", "huo_shou");
            }
        }
    }

    static final class ZaiQiSkill extends BaseGeneralSkill {
        ZaiQiSkill() {
            super(116, "再起", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_DRAW_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.DRAW && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()
                    && owner.getMaxHp() > owner.getHp() && !ctx.getBoolean("skipDraw");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askYes(e, owner, "ls_yes:zaiQi", owner, false)) {
                return;
            }
            ctx.setFlag("skipDraw", true);
            int x = owner.getMaxHp() - owner.getHp();
            List<Card> revealed = e.revealFromDrawPile(x);
            List<Card> hearts = new ArrayList<>();
            List<Card> others = new ArrayList<>();
            for (Card c : revealed) {
                if (c.getSuit() == Suit.HEART) {
                    hearts.add(c);
                } else {
                    others.add(c);
                }
            }
            for (Card h : hearts) {
                if (!e.getState().getDiscardPile().contains(h)) {
                    e.getState().getDiscardPile().add(h);
                }
            }
            if (!others.isEmpty()) {
                owner.getHand().addAll(others);
                e.getSkillEngine().notifyCardGained(owner, others, "zai_qi");
            }
            if (!hearts.isEmpty()) {
                e.healPlayer(owner, hearts.size());
            }
        }
    }

    // ---------- 贾诩：完杀(117)、乱武(118)、帷幕(119) ----------

    static final class WanShaSkill extends BaseGeneralSkill implements PeachGuardSkill {
        WanShaSkill() {
            super(117, "完杀", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            // 完杀为桃许可查询规则（PeachGuardSkill），不进入普通 emit 触发
        }

        @Override
        public boolean allowPeach(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null || owner.isDead() || ctx.getState() == null
                    || ctx.getState().getCurrentPlayer() == null) {
                return true;
            }
            if (ctx.getState().getCurrentPlayer().getSeatId() != owner.getSeatId()) {
                return true;
            }
            Player responder = ctx.getActor();
            Player victim = ctx.getTarget();
            if (responder == null || victim == null) {
                return false;
            }
            return responder.getSeatId() == owner.getSeatId()
                    || responder.getSeatId() == victim.getSeatId();
        }
    }

    static final class LuanWuSkill extends BaseGeneralSkill {
        LuanWuSkill() {
            super(118, "乱武", EnumSet.of(SkillTag.LIMITED, SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && isOwnPlayPhase(ctx, owner) && "luanWu".equals(ctx.getPurpose())
                    && ctx.getSkillState() != null && !ctx.getSkillState().isLimitedUsed()
                    && !otherAlive(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            ctx.getSkillState().setLimitedUsed(true);
            ctx.setFlag("handled", true);
            List<Player> ring = new ArrayList<>();
            List<Player> seats = e.getState().getSeats();
            int n = seats.size();
            int startIdx = seats.indexOf(owner);
            for (int k = 1; k < n; k++) {
                Player p = seats.get((startIdx + k) % n);
                if (!p.isDead()) {
                    ring.add(p);
                }
            }
            for (Player actor : ring) {
                if (actor.isDead() || e.getState().isGameOver()) {
                    continue;
                }
                List<Player> victims = nearestInRangeVictims(e, actor);
                Player chosen = victims.isEmpty() ? null : victims.get(0);
                if (chosen != null) {
                    List<Player> viaPick = new ArrayList<>(victims);
                    chosen = pickSeat(e, actor, "ls_seat:luanWu_target", viaPick, false);
                }
                boolean used = chosen != null && e.useShaInSkill(actor, chosen, "luan_wu_sha", true);
                if (!used && !actor.isDead()) {
                    e.loseHp(actor, 1, "luan_wu");
                }
            }
        }

        private static List<Player> nearestInRangeVictims(GameEngine e, Player actor) {
            int minDis = Integer.MAX_VALUE;
            Map<Integer, Integer> disMap = new HashMap<>();
            for (Player p : e.getState().getSeats()) {
                if (p.isDead() || p.getSeatId() == actor.getSeatId()) {
                    continue;
                }
                int dis = DistanceRules.seatDistance(e.getState(), actor, p, true, false, 0, 0).dis();
                disMap.put(p.getSeatId(), dis);
                minDis = Math.min(minDis, dis);
            }
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != actor.getSeatId()
                        && disMap.getOrDefault(p.getSeatId(), Integer.MAX_VALUE) == minDis
                        && DistanceRules.isInAttackRange(e.getState(), actor, p, true)
                        && !e.isTargetProhibited(actor, p, null, true)) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    static final class WeiMuSkill extends BaseGeneralSkill {
        WeiMuSkill() {
            super(119, "帷幕", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.TARGET_PROHIBIT, TriggerTiming.CARD_TARGETING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null || ctx.getTarget() == null
                    || ctx.getTarget().getSeatId() != owner.getSeatId() || !ctx.getCard().isTrick()
                    || !ctx.getCard().isBlack()) {
                return false;
            }
            if (ctx.getCard().isLightning() && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()) {
                return false;
            }
            return true;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.TARGET_PROHIBIT) {
                ctx.setFlag("prohibited", true);
            } else {
                ctx.setFlag("ineffective", true).put("ineffectiveReason", "wei_mu");
            }
        }
    }

    // ---------- 鲁肃：好施(120)、缔盟(121) ----------

    static final class HaoShiSkill extends BaseGeneralSkill {
        HaoShiSkill() {
            super(120, "好施", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_DRAW_START, TriggerTiming.DRAW_BUFFER, TriggerTiming.CARD_GAINED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getSkillState() == null || ctx.getState().getCurrentPlayer() == null
                    || ctx.getState().getCurrentPlayer().getSeatId() != owner.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START) {
                return ctx.getPhase() == Phase.DRAW && !ctx.getBoolean("skipDraw")
                        && ctx.getSkillState().getCounter("turn:hsDraw", 0) == 0;
            }
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                return ctx.getState().getPhase() == Phase.DRAW
                        && ctx.getSkillState().getCounter("turn:hsPending", 0) > 0;
            }
            return ctx.getTiming() == TriggerTiming.CARD_GAINED && ctx.getState().getPhase() == Phase.DRAW
                    && "draw".equals(ctx.getPurpose()) && ctx.getSkillState().getCounter("turn:hsGive", 0) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.PHASE_DRAW_START) {
                if (askYes(e, owner, "ls_yes:haoShi", owner, false)) {
                    ctx.getSkillState().setCounter("turn:hsPending", 1);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                ctx.getSkillState().setCounter("turn:hsPending", 0);
                ctx.getSkillState().setCounter("turn:hsDraw", 1);
                ctx.getSkillState().setCounter("turn:hsGive", 1);
                ctx.addNumeric("count", 2);
                return;
            }
            ctx.getSkillState().setCounter("turn:hsGive", 0);
            if (owner.getHand().size() <= 5) {
                return;
            }
            int minHand = Integer.MAX_VALUE;
            for (Player p : otherAlive(e, owner)) {
                minHand = Math.min(minHand, p.getHand().size());
            }
            List<Player> tiedMin = new ArrayList<>();
            for (Player p : otherAlive(e, owner)) {
                if (p.getHand().size() == minHand) {
                    tiedMin.add(p);
                }
            }
            Player target = pickSeat(e, owner, "ls_seat:haoShi_target", tiedMin, false);
            if (target == null) {
                return;
            }
            int give = owner.getHand().size() / 2;
            List<Card> cards = pickCards(e, owner, "haoShi_give", owner.getHand(), give, give, false);
            giveHandCards(e, owner, target, cards, "hao_shi");
        }
    }

    static final class DiMengSkill extends BaseGeneralSkill {
        DiMengSkill() {
            super(121, "缔盟", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && isOwnPlayPhase(ctx, owner) && "diMeng".equals(ctx.getPurpose())
                    && ctx.getSkillState() != null && ctx.getSkillState().getCounter("turn:dmUsed", 0) == 0
                    && otherAlive(ctx.getEngine(), owner).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Player> others = otherAlive(e, owner);
            Player t1 = resolveTarget1(ctx, others);
            if (t1 == null) {
                return;
            }
            List<Player> pool2 = new ArrayList<>();
            for (Player p : others) {
                if (p.getSeatId() != t1.getSeatId()
                        && Math.abs(p.getHand().size() - t1.getHand().size())
                        <= e.cardsInHandAndEquip(owner).size()) {
                    pool2.add(p);
                }
            }
            Player t2 = null;
            for (Integer sid : ctx.getTargetSeatIds()) {
                for (Player p : pool2) {
                    if (p.getSeatId() == sid && t1.getSeatId() != sid) {
                        t2 = p;
                    }
                }
            }
            if (t2 == null && !pool2.isEmpty()) {
                t2 = pickSeat(e, owner, "ls_seat:diMeng_target2", pool2, false);
            }
            if (t2 == null || t2.getSeatId() == t1.getSeatId()) {
                return;
            }
            int x = Math.abs(t1.getHand().size() - t2.getHand().size());
            List<Card> costPool = e.cardsInHandAndEquip(owner);
            if (x > costPool.size()) {
                return;
            }
            List<Card> cost = pickCostFromPreselected(owner, costPool, activeCardUids(ctx), x);
            if (cost.size() != x) {
                cost = pickCards(e, owner, "diMeng_cost", costPool, x, x, false);
            }
            if (cost.size() != x) {
                return;
            }
            discardOwnedCards(e, owner, cost, "di_meng_cost");
            ctx.getSkillState().setCounter("turn:dmUsed", 1);
            ctx.setFlag("handled", true);

            List<Card> snap1 = new ArrayList<>(t1.getHand());
            List<Card> snap2 = new ArrayList<>(t2.getHand());
            t1.getHand().clear();
            t2.getHand().clear();
            if (!snap1.isEmpty()) {
                e.getSkillEngine().notifyCardLost(t1, List.copyOf(snap1), "di_meng_out", true);
            }
            if (!snap2.isEmpty()) {
                e.getSkillEngine().notifyCardLost(t2, List.copyOf(snap2), "di_meng_out", true);
            }
            t1.getHand().addAll(snap2);
            t2.getHand().addAll(snap1);
            if (!snap2.isEmpty()) {
                e.getSkillEngine().notifyCardGained(t1, snap2, "di_meng_in");
            }
            if (!snap1.isEmpty()) {
                e.getSkillEngine().notifyCardGained(t2, snap1, "di_meng_in");
            }
            e.getEventBus().publish(new GameEvent(EventType.CARD_GIVE, owner.getSeatId(), t1.getSeatId(),
                    null, x, Map.of("reason", "di_meng_swap", "t1", String.valueOf(t1.getSeatId()),
                            "t2", String.valueOf(t2.getSeatId()))));
        }

        private static Player resolveTarget1(SkillContext ctx, List<Player> others) {
            for (Integer sid : ctx.getTargetSeatIds()) {
                for (Player p : others) {
                    if (p.getSeatId() == sid) {
                        return p;
                    }
                }
            }
            return others.isEmpty() ? null : others.get(0);
        }

        private static List<Card> pickCostFromPreselected(Player owner, List<Card> pool, List<Integer> uids, int x) {
            List<Card> out = new ArrayList<>();
            if (x == 0) {
                return out;
            }
            for (Integer uid : uids) {
                if (uid != null && out.size() < x) {
                    for (Card c : pool) {
                        if (c.getUid() == uid && out.stream().noneMatch(z -> z.getUid() == uid)) {
                            out.add(c);
                        }
                    }
                }
            }
            return out;
        }
    }
}
