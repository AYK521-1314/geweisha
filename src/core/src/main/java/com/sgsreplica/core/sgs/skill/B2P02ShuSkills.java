package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** B2 第 2 包蜀势力界将技能：699 仁德、685 武圣、701 义绝、697 咆哮、702 替身、686 观星、703 涯角、704 铁骑、709 勤学、687 集智。 */
public final class B2P02ShuSkills {
    private B2P02ShuSkills() {
    }

    /** 699 界仁德：每人每回合限给一次手牌；本次给出包含第 2 张牌时可视为使用一张基本牌（计入次数、无色无点）。 */
    public static final class RenDeJieSkill extends BaseGeneralSkill {
        public RenDeJieSkill() {
            super(699, "仁德", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Player> legalTargets(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId()
                        && e.getState().getGlobalMark("tm:b2RdTo:" + owner.getSeatId() + ":" + p.getSeatId()) == 0) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_rende".equals(ctx.getPurpose())
                    && !owner.getHand().isEmpty() && !legalTargets(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Player> legal = legalTargets(e, owner);
            Player target = null;
            for (Integer sid : ctx.getTargetSeatIds()) {
                for (Player p : legal) {
                    if (p.getSeatId() == sid) {
                        target = p;
                    }
                }
            }
            if (target == null && !ctx.getTargetSeatIds().isEmpty()) {
                return;
            }
            if (target == null && !legal.isEmpty()) {
                List<Integer> picked = B2P02Support.chooseSeatsB2(e, owner.getSeatId(),
                        "b2_rende_target", legal, 1, 1, false);
                target = picked.isEmpty() ? legal.get(0) : e.getState().getSeatById(picked.get(0));
            }
            if (target == null || target.getSeatId() == owner.getSeatId()) {
                return;
            }
            List<Card> chosen = new ArrayList<>(pickDistinct(owner.getHand(), activeCardUids(ctx), 99));
            if (chosen.isEmpty()) {
                chosen = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_rende_cards",
                        List.copyOf(owner.getHand()), 1, owner.getHand().size());
            }
            if (chosen.isEmpty()) {
                return;
            }
            List<Integer> uids = new ArrayList<>();
            for (Card c : chosen) {
                if (owner.getHand().contains(c)) {
                    uids.add(c.getUid());
                }
            }
            int given = e.giveCards(owner, Map.of(target.getSeatId(), uids), "b2_rende");
            if (given <= 0) {
                return;
            }
            e.getState().setGlobalMark("tm:b2RdTo:" + owner.getSeatId() + ":" + target.getSeatId(), 1);
            int prev = e.getState().getGlobalMark("tm:b2RdCnt:" + owner.getSeatId());
            int total = prev + given;
            e.getState().setGlobalMark("tm:b2RdCnt:" + owner.getSeatId(), total);
            ctx.setFlag("handled", true);
            if (prev < 2 && total >= 2 && !owner.isDead()) {
                offerBasicCard(e, owner);
            }
        }

        private void offerBasicCard(GameEngine e, Player owner) {
            Card anchor = owner.getHand().isEmpty() ? null : owner.getHand().get(0);
            if (!B2P02Support.confirm(e, owner, owner, "b2_rende_virt_ask", anchor)) {
                return;
            }
            List<String> opts = new ArrayList<>();
            Card shaMeta = e.newVirtualCardMeta(Card.SPELL_SHA, "杀");
            List<Integer> shaTargets = e.legalTargetsForExternalCard(owner, shaMeta);
            if (!shaTargets.isEmpty()) {
                opts.add("sha");
            }
            if (owner.getHp() < owner.getMaxHp()) {
                opts.add("tao");
            }
            if (owner.getTurnFlags().getJiuUsed() < e.getConfig().getDefaultJiuLimit()) {
                opts.add("jiu");
            }
            if (opts.isEmpty()) {
                return;
            }
            String choice = B2P02Support.opt(e, owner.getSeatId(), "rende_basic", opts, shaMeta);
            if ("sha".equals(choice)) {
                List<Integer> tIds = new ArrayList<>();
                for (Integer sid : shaTargets) {
                    tIds.add(sid);
                }
                if (tIds.size() > 1) {
                    List<Player> ps = new ArrayList<>();
                    for (Integer sid : tIds) {
                        ps.add(e.getState().getSeatById(sid));
                    }
                    List<Integer> chosenSeats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(),
                            "b2_rende_sha_target", ps, 1, 1, true);
                    tIds = chosenSeats.isEmpty() ? List.of(tIds.get(0)) : chosenSeats;
                }
                e.playExternalCard(owner, shaMeta, tIds, "b2_rende_virt");
            } else if ("tao".equals(choice)) {
                Card tao = e.newVirtualCardMeta(Card.SPELL_TAO, "桃");
                e.playExternalCard(owner, tao, List.of(owner.getSeatId()), "b2_rende_virt");
            } else if ("jiu".equals(choice)) {
                Card jiu = e.newVirtualCardMeta(Card.SPELL_JIU, "酒");
                e.playExternalCard(owner, jiu, List.of(owner.getSeatId()), "b2_rende_virt");
            }
        }
    }

    /** 685 界武圣：红色牌当普通【杀】（火杀转化后无属性），方片杀无距离限制。 */
    public static final class WuShengJieSkill extends BaseGeneralSkill {
        public WuShengJieSkill() {
            super(685, "武圣", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.CARD_CONVERT, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_distance".equals(ctx.getPurpose()) && ctx.getCard() != null
                        && ctx.getCard().isSha() && ctx.getCard().getEffectiveSuit() == Suit.DIAMOND;
            }
            if (ctx.getNumeric("convertSpellId", -1) != Card.SPELL_SHA) {
                return false;
            }
            for (Card c : owner.getHand()) {
                if (!c.hasConvertView() && c.isRed()) {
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
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("shaDistanceUnlimited", true);
                return;
            }
            addConversionRule(ctx, new ConversionRule(685, "b2_wusheng", ctx.getOwnerSeatId(),
                    Card.SPELL_SHA, "杀", "normal", true, "red", null, 1));
        }
    }

    /** 701 义绝：出牌阶段限 1 次，弃 1 牌令有手牌的其他角色展示 1 手牌；黑则非锁定技失效且禁用手牌、红桃杀伤+1，红则必拿且可回血。 */
    public static final class YiJueSkill extends BaseGeneralSkill implements AttachAwareSkill {
        public YiJueSkill() {
            super(701, "义绝", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            if (engine != null) {
                B2P02Support.ensureNonLockVetoRule(engine.gameEngine());
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                return owner != null && !owner.isDead() && d != null && d.getSource() != null
                        && d.getSource().getSeatId() == owner.getSeatId() && d.getVictim() != null
                        && d.getSourceCard() != null && d.getSourceCard().isSha()
                        && d.getSourceCard().getEffectiveSuit() == Suit.HEART
                        && ctx.getState().getGlobalMark("tm:b2YjRed:" + owner.getSeatId()
                                + ":" + d.getVictim().getSeatId()) > 0;
            }
            if (!isOwnPlayPhase(ctx, owner) || !"sn_b2p2_yijue".equals(ctx.getPurpose())
                    || ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":701") > 0
                    || ctx.getEngine().cardsInHandAndEquip(owner).isEmpty()) {
                return false;
            }
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !p.getHand().isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                return;
            }
            List<Player> targets = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !p.getHand().isEmpty()) {
                    targets.add(p);
                }
            }
            Player target = pickTargetFromContext(ctx, targets);
            if (target == null) {
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(),
                        "b2_yijue_target", targets, 1, 1, true);
                target = seats.isEmpty() ? targets.get(0) : e.getState().getSeatById(seats.get(0));
            }
            if (target == null || !YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 701)) {
                return;
            }
            List<Card> pool = e.cardsInHandAndEquip(owner);
            List<Card> cost = new ArrayList<>(pickDistinct(pool, activeCardUids(ctx), 1));
            if (cost.isEmpty()) {
                cost = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_yijue_cost", pool, 1, 1);
            }
            if (cost.isEmpty()) {
                return;
            }
            e.discardPlayerCard(owner, cost.get(0), "yijue_cost");
            List<Card> shownList = B2P02Support.chooseAnyCards(e, target.getSeatId(), "b2_yijue_show",
                    List.copyOf(target.getHand()), 1, 1);
            if (shownList.isEmpty()) {
                ctx.setFlag("handled", true);
                return;
            }
            Card shown = shownList.get(0);
            e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, target.getSeatId(), owner.getSeatId(),
                    shown, 1, Map.of("purpose", "yijue")));
            if (shown.isBlack()) {
                B2P02Support.markNonLockVeto(ctx.getState(), target.getSeatId());
                YinLeiSupport.markHandUseBan(ctx.getState(), target.getSeatId());
                ctx.getState().setGlobalMark("tm:b2YjRed:" + owner.getSeatId() + ":" + target.getSeatId(), 1);
            } else {
                B2P02Support.gainCardFrom(e, owner, target, shown, "yijue_gain");
                if (!owner.isDead() && !target.isDead() && target.getHp() < target.getMaxHp()
                        && B2P02Support.confirm(e, owner, target, "b2_yijue_heal", shown)) {
                    e.recoverHp(target, owner, 1, "yijue_heal");
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 697 界咆哮：锁定技，杀无次数限制；杀被抵消后本回合下一次杀伤害 +1（累加）。 */
    public static final class PaoXiaoJieSkill extends BaseGeneralSkill {
        public PaoXiaoJieSkill() {
            super(697, "咆哮", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_LIMIT, TriggerTiming.CARD_DODGED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null || owner.isDead()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId();
            }
            return ctx.getTiming() == TriggerTiming.CARD_DODGED && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedSha", true);
            } else {
                Player owner = ownerOf(ctx);
                owner.getTurnFlags().setShaDamageBonus(owner.getTurnFlags().getShaDamageBonus() + 1);
            }
        }
    }

    /** 702 替身：限定技，准备阶段可回复所有体力并摸 X 张（X 为实际回复体力值；5.7.3 公告调整后口径）。 */
    public static final class TiShenSkill extends BaseGeneralSkill {
        public TiShenSkill() {
            super(702, "替身", EnumSet.of(SkillTag.LIMITED, SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getState().getGlobalMark("lim:702:" + owner.getSeatId()) == 0
                    && (ctx.getSkillState() == null || !ctx.getSkillState().isLimitedUsed());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!askConfirm(ctx, "b2_tishen", owner, anchorCard(ctx, owner))) {
                return;
            }
            ctx.getState().setGlobalMark("lim:702:" + owner.getSeatId(), 1);
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setLimitedUsed(true);
            }
            int needHeal = owner.getMaxHp() - owner.getHp();
            int healed = needHeal > 0 ? ctx.getEngine().recoverHp(owner, owner, needHeal, "tishen") : 0;
            if (healed > 0) {
                ctx.getEngine().drawCards(owner, healed);
            }
        }
    }

    /** 686 界观星：准备阶段观看 5（存活<4 为 3）张任意放顶底；全部放底则结束阶段再观星 1 次。 */
    public static final class GuanXingJieSkill extends BaseGeneralSkill {
        public GuanXingJieSkill() {
            super(686, "观星", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()) {
                return false;
            }
            if (ctx.getPhase() == Phase.PREPARE) {
                return ctx.getTiming() == TriggerTiming.PHASE_START && !ctx.getEngine().peekDrawPileTop(1).isEmpty();
            }
            return ctx.getPhase() == Phase.END && ctx.getTiming() == TriggerTiming.PHASE_START
                    && ctx.getState().getGlobalMark("tm:b2GxEnd:" + owner.getSeatId()) > 0
                    && !ctx.getEngine().peekDrawPileTop(1).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askConfirm(ctx, "b2_guanxing", owner, anchorCard(ctx, owner))) {
                return;
            }
            int alive = Math.max(1, e.getState().getAliveCount());
            int n = alive < 4 ? 3 : 5;
            List<Card> viewed = e.peekDrawPileTop(n);
            if (viewed.isEmpty()) {
                return;
            }
            List<Card> bottom = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_guanxing_bottom",
                    viewed, 0, viewed.size());
            List<Card> top = new ArrayList<>();
            for (Card c : viewed) {
                boolean inBottom = bottom.stream().anyMatch(b -> b.getUid() == c.getUid());
                if (!inBottom) {
                    top.add(c);
                }
            }
            e.reorderDrawPileTop(owner, viewed, top, bottom);
            if (bottom.size() == viewed.size()) {
                ctx.getState().setGlobalMark("tm:b2GxEnd:" + owner.getSeatId(), 1);
            } else {
                ctx.getState().removeGlobalMark("tm:b2GxEnd:" + owner.getSeatId());
            }
        }
    }

    /** 703 涯角：回合外使用或打出手牌时可亮牌堆顶 1 张交给任意 1 名角色，类别不同则自己弃 1 张。 */
    public static final class YaJiaoSkill extends BaseGeneralSkill {
        public YaJiaoSkill() {
            super(703, "涯角", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.B2_CARD_USE_OR_PLAY);
        }

        private boolean outsideTurnHandUse(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameState st = ctx.getState();
            if (!aliveOwner(ctx) || st.getCurrentPlayer() == null || ctx.getCard() == null
                    || st.getCurrentPlayer().getSeatId() == owner.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.B2_CARD_USE_OR_PLAY) {
                return ctx.getPurpose() != null && ctx.getPurpose().startsWith("respond_");
            }
            if (ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()) {
                return false;
            }
            if (owner.getHand().contains(ctx.getCard())) {
                return true;
            }
            for (Card c : ctx.getCards()) {
                if (owner.getHand().contains(c) && !c.hasConvertView()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return outsideTurnHandUse(ctx) && !ctx.getEngine().peekDrawPileTop(1).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askConfirm(ctx, "b2_yajiao", owner, ctx.getCard())) {
                return;
            }
            Card top = e.drawTopCardRaw();
            if (top == null) {
                return;
            }
            e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(), owner.getSeatId(),
                    top, 1, Map.of("purpose", "yajiao")));
            List<Player> allAlive = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead()) {
                    allAlive.add(p);
                }
            }
            Player to = pickTargetFromContext(ctx, allAlive);
            if (to == null) {
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(),
                        "b2_yajiao_target", allAlive, 1, 1, false);
                to = seats.isEmpty() ? owner : e.getState().getSeatById(seats.get(0));
            }
            to.getHand().add(top);
            e.getSkillEngine().notifyCardGained(to, List.of(top), "yajiao_gain");
            String kindTop = YinLeiSupport.cardKind(top);
            String kindUsed = YinLeiSupport.cardKind(ctx.getCard());
            if (!kindTop.equals(kindUsed) && !e.cardsInHandAndEquip(owner).isEmpty()) {
                List<Card> drop = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_yajiao_discard",
                        e.cardsInHandAndEquip(owner), 1, 1);
                for (Card c : drop) {
                    e.discardPlayerCard(owner, c, "yajiao_discard");
                }
            }
        }
    }

    /** 704 界铁骑：杀指定目标后可令目标本回合非锁定技失效并判定，目标不弃同花色牌则禁闪（含八卦前拦截）。 */
    public static final class TieJiJieSkill extends BaseGeneralSkill implements AttachAwareSkill {
        public TieJiJieSkill() {
            super(704, "铁骑", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.CARD_RESPONSE_READY);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            if (engine != null) {
                B2P02Support.ensureNonLockVetoRule(engine.gameEngine());
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                return ctx.getCard() != null && ctx.getTarget() != null
                        && ctx.getState().getGlobalMark("tm:b2TieNS:" + ctx.getCard().getUid()
                                + ":" + ctx.getTarget().getSeatId()) > 0;
            }
            return aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getTarget() != null && !ctx.getTarget().isDead();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                ctx.setFlag("forbidShan", true);
                return;
            }
            Player target = ctx.getTarget();
            if (!askConfirm(ctx, "b2_tieji", target, ctx.getCard())) {
                return;
            }
            B2P02Support.markNonLockVeto(ctx.getState(), target.getSeatId());
            Suit[] resultSuit = new Suit[1];
            JudgeRunner.Result r = e.runSkillJudge(ownerOf(ctx), ctx.getCard(), "tieji_jie",
                    (flip, o) -> {
                        if (flip != null) {
                            resultSuit[0] = flip.getEffectiveSuit();
                        }
                        return true;
                    });
            Suit suit = resultSuit[0] != null ? resultSuit[0]
                    : (r.effectiveFlipped() != null ? r.effectiveFlipped().getEffectiveSuit() : null);
            List<Card> matching = new ArrayList<>();
            if (suit != null) {
                for (Card c : e.cardsInHandAndEquip(target)) {
                    if (c.getEffectiveSuit() == suit) {
                        matching.add(c);
                    }
                }
            }
            boolean discarded = false;
            if (!matching.isEmpty() && !target.isDead()) {
                List<Card> chosen = B2P02Support.chooseAnyCards(e, target.getSeatId(),
                        "b2_tieji_discard", matching, 0, 1);
                for (Card c : chosen) {
                    discarded |= e.discardPlayerCard(target, c, "tieji_discard");
                }
            }
            if (!discarded && ctx.getCard() != null) {
                ctx.getState().setGlobalMark("tm:b2TieNS:" + ctx.getCard().getUid()
                        + ":" + target.getSeatId(), 1);
            }
        }
    }

    /** 709 勤学：觉醒技，准备阶段手牌比体力多 3（开局人数>=7 则多 2）以上，减 1 上限并获攻心(304)。 */
    public static final class QinXueSkill extends BaseGeneralSkill {
        public QinXueSkill() {
            super(709, "勤学", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getPhase() != Phase.PREPARE || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != owner.getSeatId()
                    || ctx.getState().getGlobalMark("awk:709:" + owner.getSeatId()) > 0
                    || (ctx.getSkillState() != null && ctx.getSkillState().isAwakened())) {
                return false;
            }
            int need = ctx.getState().getSeats().size() >= 7 ? 2 : 3;
            return owner.getHand().size() - owner.getHp() >= need;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            ctx.getState().setGlobalMark("awk:709:" + owner.getSeatId(), 1);
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setAwakened(true);
            }
            ctx.getEngine().modifyMaxHp(owner, -1, "qinxue");
            if (!owner.isDead()) {
                ctx.getEngine().getSkillEngine().grantGeneralSkill(owner.getSeatId(), 304);
            }
        }
    }

    /** 687 界集智独立形态：非延时锦囊使用摸 1；本回合内摸到基本牌可弃之令本回合手牌上限 +1（可累加）。 */
    public static final class JiZhiJieStandaloneSkill extends BaseGeneralSkill {
        public JiZhiJieStandaloneSkill() {
            super(687, "集智", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId() && ctx.getCard() != null
                    && ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!askConfirm(ctx, "b2_jizhi", owner, ctx.getCard())) {
                return;
            }
            List<Card> drawn = ctx.getEngine().drawCards(owner, 1);
            if (drawn.isEmpty()) {
                return;
            }
            Card c = drawn.get(0);
            boolean basic = !c.isTrick() && c.equipSlotOrNull() == null;
            if (basic && ctx.getState().getCurrentPlayer() != null
                    && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId()
                    && owner.getHand().contains(c)
                    && B2P02Support.confirm(ctx.getEngine(), owner, owner, "b2_jizhi_hl", c)) {
                if (ctx.getEngine().discardPlayerCard(owner, c, "jizhi_hl")) {
                    YinLeiSupport.addExtraHandLimit(ctx.getState(), owner.getSeatId(), 1);
                }
            }
        }
    }

    /** 688 界奇才：锁定技，锦囊无距离限制；其他角色不能弃置你装备区防具与宝物牌（通过 SkillEngine 防弃守卫实现）。 */
    public static final class QiCaiJieSkill extends BaseGeneralSkill implements AttachAwareSkill {
        public QiCaiJieSkill() {
            super(688, "奇才", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            if (engine != null) {
                engine.addEquipDiscardGuard((holder, card) -> {
                    if (holder == null || card == null
                            || !holder.getActiveGeneralSkillIds().contains(688)) {
                        return false;
                    }
                    com.sgsreplica.core.sgs.model.EquipSlot slot = card.equipSlotOrNull();
                    boolean inEquipSlot = holder.getEquipmentSlots().values().stream()
                            .anyMatch(eq -> eq.getCard().getUid() == card.getUid());
                    return inEquipSlot && (slot == com.sgsreplica.core.sgs.model.EquipSlot.ARMOR
                            || slot == com.sgsreplica.core.sgs.model.EquipSlot.TREASURE);
                });
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && "trick_distance".equals(ctx.getPurpose())
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("unlimitedTrickDistance", true);
        }
    }

    static Player pickTargetFromContext(SkillContext ctx, List<Player> legal) {
        if (ctx.getTargetSeatIds().isEmpty() || legal.isEmpty()) {
            return null;
        }
        for (Player p : legal) {
            if (p.getSeatId() == ctx.getTargetSeatIds().get(0)) {
                return p;
            }
        }
        return null;
    }
}
