package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2 第 2 包扩展 B（908~914 与共享旧包）：1409 将驰、1410 怃戎、1439 矢志、839 疠火、1411 醇醪、
 * 1412 散谣、1413 制蛮、1414 谮毁、1415 骄矜、1416 破军、1417 巧说、448 纵适。 */
public final class B2P02JieExtrasB {
    private B2P02JieExtrasB() {
    }

    /** 1409 将驰：出牌阶段开始选 1 摸 2 本阶段禁杀（含打出）/ 摸 1 / 弃 1 本回合杀不限距且次数+1。 */
    public static final class JiangChiSkill extends BaseGeneralSkill {
        public JiangChiSkill() {
            super(1409, "将驰", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_distance".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getState().getGlobalMark("tm:b2JcShaRange:" + owner.getSeatId()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getPhase() == Phase.PLAY && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId()
                        && (ctx.getState().getGlobalMark("tm:b2JcPhaseNoSha:" + owner.getSeatId()) > 0);
            }
            return ctx.getPhase() == Phase.PLAY && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2JcChiDone:" + owner.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("shaDistanceUnlimited", true);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                ctx.getState().removeGlobalMark("tm:b2NoShaUse:" + owner.getSeatId());
                ctx.getState().removeGlobalMark(SkillEngine.noShaPlayKey(owner.getSeatId()));
                ctx.getState().removeGlobalMark("tm:b2JcPhaseNoSha:" + owner.getSeatId());
                return;
            }
            ctx.getState().setGlobalMark("tm:b2JcChiDone:" + owner.getSeatId(), 1);
            List<String> opts = new ArrayList<>(List.of("draw2_no_sha", "draw1"));
            if (!e.cardsInHandAndEquip(owner).isEmpty()) {
                opts.add("discard_boost");
            }
            String choice = B2P02Support.opt(e, owner.getSeatId(), "jiangchi_opt", opts, anchorCard(ctx, owner));
            if ("draw2_no_sha".equals(choice)) {
                e.drawCards(owner, 2);
                ctx.getState().setGlobalMark("tm:b2NoShaUse:" + owner.getSeatId(), 1);
                ctx.getState().setGlobalMark(SkillEngine.noShaPlayKey(owner.getSeatId()), 1);
                ctx.getState().setGlobalMark("tm:b2JcPhaseNoSha:" + owner.getSeatId(), 1);
            } else if ("draw1".equals(choice)) {
                e.drawCards(owner, 1);
            } else if ("discard_boost".equals(choice)) {
                List<Card> drop = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_jc_cost",
                        e.cardsInHandAndEquip(owner), 1, 1);
                boolean ok = false;
                for (Card c : drop) {
                    ok |= e.discardPlayerCard(owner, c, "jiangchi_cost");
                }
                if (ok) {
                    ctx.getState().setGlobalMark("tm:b2JcShaRange:" + owner.getSeatId(), 1);
                    YinLeiSupport.addExtraShaLimit(ctx.getState(), owner.getSeatId(), 1);
                }
            }
        }
    }

    /** 1410 怃戎：出牌阶段限 1 次同时展示手牌，你杀对方非闪伤 1；你非杀对方闪则获其 1 牌（手牌或装备）。 */
    public static final class WuRongSkill extends BaseGeneralSkill {
        public WuRongSkill() {
            super(1410, "怃戎", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Player> targets(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !p.getHand().isEmpty()) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_wurong".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":1410") == 0
                    && !owner.getHand().isEmpty() && !targets(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Player> pool = targets(e, owner);
            Player target = B2P02ShuSkills.pickTargetFromContext(ctx, pool);
            if (target == null) {
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_wurong_target", pool, 1, 1,
                        true);
                target = seats.isEmpty() ? pool.get(0) : e.getState().getSeatById(seats.get(0));
            }
            if (!YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 1410)) {
                return;
            }
            List<Card> myPick = pickDistinct(owner.getHand(), activeCardUids(ctx), 1);
            if (myPick.isEmpty()) {
                myPick = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_wurong_my_show",
                        List.copyOf(owner.getHand()), 1, 1);
            }
            List<Card> hisPick = B2P02Support.chooseAnyCards(e, target.getSeatId(), "b2_wurong_his_show",
                    List.copyOf(target.getHand()), 1, 1);
            if (myPick.isEmpty() || hisPick.isEmpty()) {
                return;
            }
            Card mine = myPick.get(0);
            Card his = hisPick.get(0);
            e.getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                    com.sgsreplica.core.sgs.event.EventType.CARD_REVEAL, owner.getSeatId(), target.getSeatId(),
                    mine, 1, java.util.Map.of("purpose", "wurong")));
            e.getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                    com.sgsreplica.core.sgs.event.EventType.CARD_REVEAL, target.getSeatId(), owner.getSeatId(),
                    his, 1, java.util.Map.of("purpose", "wurong")));
            if (mine.isSha() && !his.isShan()) {
                e.dealDamage(target, owner, 1);
            } else if (!mine.isSha() && his.isShan()) {
                List<Card> gainPool = e.cardsInHandAndEquip(target);
                List<Card> take = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_wurong_gain",
                        gainPool, 1, 1);
                for (Card c : take) {
                    B2P02Support.gainCardFrom(e, owner, target, c, "wurong_gain");
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1439 矢志：锁定技，体力为 1 时手牌闪视为杀；此类杀造成伤害后回复 1 体力。 */
    public static final class ShiZhiSkill extends BaseGeneralSkill {
        public ShiZhiSkill() {
            super(1439, "矢志", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_CONVERT, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSource() != null
                        && d.getSource().getSeatId() == owner.getSeatId() && d.getSourceCard() != null
                        && "b2_shizhi".equals(d.getSourceCard().getConvertSkill());
            }
            if (owner.getHp() != 1 || ctx.getNumeric("convertSpellId", -1) != Card.SPELL_SHA
                    || ctx.getActor() == null || ctx.getActor().getSeatId() != owner.getSeatId()) {
                return false;
            }
            return owner.getHand().stream().anyMatch(Card::isShan);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                ctx.getEngine().recoverHp(ownerOf(ctx), ownerOf(ctx), 1, "shizhi_heal");
            } else {
                addConversionRule(ctx, new ConversionRule(1439, "b2_shizhi", ctx.getOwnerSeatId(),
                        Card.SPELL_SHA, "杀", "normal", false, null, "shan", 1));
            }
        }
    }

    /** 839 疠火：普通杀改火杀（6.3.7 最新文案），若该杀造成过伤害结算完失去 1 体力；火杀目标+1；首牌为杀结算完可置武将牌上。 */
    public static final class LiHuoSkill extends BaseGeneralSkill {
        public LiHuoSkill() {
            super(839, "疠火", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.DAMAGE_BEFORE,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null) {
                return false;
            }
            GameState st = ctx.getState();
            int seat = owner.getSeatId();
            int uid = ctx.getCard().getUid();
            switch (ctx.getTiming()) {
                case DAMAGE_BEFORE -> {
                    return st.getGlobalMark("tm:b2LhFireSha:" + ctx.getCard().getUid()) > 0;
                }
                case DAMAGE_AFTER -> {
                    return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                            && ctx.getDamage().getSource().getSeatId() == seat
                            && st.getGlobalMark("tm:b2LhFireSha:" + ctx.getDamage().getSourceCard().getUid()) > 0
                            && st.getGlobalMark("tm:b2LhDealt:" + ctx.getDamage().getSourceCard().getUid()) == 0;
                }
                case CARD_SETTLED -> {
                    boolean losePend = st.getGlobalMark("tm:b2LhFireSha:" + uid) > 0
                            && st.getGlobalMark("tm:b2LhDealt:" + uid) > 0
                            && st.getGlobalMark("tm:b2LhPaid:" + uid) == 0;
                    boolean outPend = st.getGlobalMark("tm:b2LhPendOut:" + seat) == uid
                            && st.getGlobalMark("tm:b2LhPendOutSet:" + seat) > 0;
                    return losePend || outPend;
                }
                case CARD_USE_DECLARED -> {
                    if (ctx.getActor() == null || ctx.getActor().getSeatId() != seat) {
                        return false;
                    }
                    boolean normalSha = ctx.getCard().isSha() && "normal".equals(ctx.getCard().getNature());
                    boolean fireSha = ctx.getCard().isSha() && "fire".equals(ctx.getCard().getNature())
                            && st.getGlobalMark("tm:b2LhTgtDone:" + uid) == 0;
                    return normalSha || fireSha || st.getGlobalMark("tm:b2LhSeq:" + seat) == 0;
                }
                default -> {
                    return false;
                }
            }
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            int seat = owner.getSeatId();
            int uid = ctx.getCard().getUid();
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setNature("fire");
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                st.setGlobalMark("tm:b2LhDealt:" + ctx.getDamage().getSourceCard().getUid(), 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_SETTLED) {
                if (st.getGlobalMark("tm:b2LhFireSha:" + uid) > 0 && st.getGlobalMark("tm:b2LhDealt:" + uid) > 0
                        && st.getGlobalMark("tm:b2LhPaid:" + uid) == 0) {
                    st.setGlobalMark("tm:b2LhPaid:" + uid, 1);
                    if (!owner.isDead()) {
                        e.loseHp(owner, 1, "lihuo_loss");
                    }
                }
                if (st.getGlobalMark("tm:b2LhPendOut:" + seat) == uid
                        && st.getGlobalMark("tm:b2LhPendOutSet:" + seat) > 0) {
                    st.removeGlobalMark("tm:b2LhPendOutSet:" + seat);
                    st.removeGlobalMark("tm:b2LhPendOut:" + seat);
                    if (!owner.isDead()
                            && st.getDiscardPile().stream().anyMatch(c -> c.getUid() == uid)
                            && B2P02Support.confirm(e, owner, owner, "b2_lihuo_outside", ctx.getCard())) {
                        e.putCardOutsideFrom(owner, owner, 839, ctx.getCard(), "lihuo_general");
                    }
                }
                return;
            }
            int seq = st.addGlobalMark("tm:b2LhSeq:" + seat, 1);
            if (seq == 1 && ctx.getCard().isSha()) {
                st.setGlobalMark("tm:b2LhPendOut:" + seat, uid);
                st.setGlobalMark("tm:b2LhPendOutSet:" + seat, 1);
            }
            if (ctx.getCard().isSha() && "normal".equals(ctx.getCard().getNature())
                    && B2P02Support.confirm(e, owner, owner, "b2_lihuo_to_fire", ctx.getCard())) {
                st.setGlobalMark("tm:b2LhFireSha:" + uid, 1);
            }
            boolean wantExtraTarget = (st.getGlobalMark("tm:b2LhFireSha:" + uid) > 0)
                    || (ctx.getCard().isSha() && "fire".equals(ctx.getCard().getNature())
                        && st.getGlobalMark("tm:b2LhTgtDone:" + uid) == 0);
            if (wantExtraTarget) {
                st.setGlobalMark("tm:b2LhTgtDone:" + uid, 1);
                List<Integer> curTargets = new ArrayList<>(ctx.getTargetSeatIds());
                List<Player> cand = new ArrayList<>();
                for (Player p : st.getSeats()) {
                    if (!p.isDead() && p.getSeatId() != seat && !curTargets.contains(p.getSeatId())
                            && !e.isTargetProhibited(owner, p, ctx.getCard(), true)
                            && DistanceRules.isInAttackRange(st, owner, p, true)) {
                        cand.add(p);
                    }
                }
                if (!cand.isEmpty()) {
                    List<Integer> add = B2P02Support.chooseSeatsB2(e, seat, "b2_lihuo_target", cand, 1, 1, true);
                    if (!add.isEmpty()) {
                        curTargets.add(add.get(0));
                        ctx.put("b2TargetSeatOverride", curTargets);
                    }
                }
            }
        }
    }

    /** 1411 醇醪：出牌阶段结束无醇可置任意杀为醇；角色濒死移去 1 醇视为其用酒，火杀你回 1、雷杀你摸 2。 */
    public static final class ChunLaoSkill extends BaseGeneralSkill {
        public ChunLaoSkill() {
            super(1411, "醇醪", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_END, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                return ctx.getPhase() == Phase.PLAY && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId()
                        && owner.getOutsideCardsForSkill(1411).isEmpty()
                        && owner.getHand().stream().anyMatch(Card::isSha);
            }
            return ctx.getTiming() == TriggerTiming.DYING && ctx.getTarget() != null
                    && !ctx.getTarget().isDead() && !owner.getOutsideCardsForSkill(1411).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                if (!askConfirm(ctx, "b2_chunlao_put", owner, anchorCard(ctx, owner))) {
                    return;
                }
                List<Card> shas = new ArrayList<>();
                for (Card c : owner.getHand()) {
                    if (c.isSha()) {
                        shas.add(c);
                    }
                }
                List<Card> chosen = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_chunlao_pick",
                        shas, 1, shas.size());
                List<Card> moved = new ArrayList<>();
                for (Card c : chosen) {
                    if (e.putCardOutside(owner, 1411, c, "chunlao_put")) {
                        moved.add(c);
                    }
                }
                if (!moved.isEmpty()) {
                    e.getSkillEngine().notifyCardLost(owner, moved, "chunlao_put", true);
                }
                return;
            }
            Player victim = ctx.getTarget();
            List<Card> chun = owner.getOutsideCardsForSkill(1411);
            if (chun.isEmpty() || !B2P02Support.confirm(e, owner, victim, "b2_chunlao_save", chun.get(0))) {
                return;
            }
            List<Card> pick = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_chunlao_use_pick",
                    chun, 1, 1);
            if (pick.isEmpty()) {
                return;
            }
            Card c = pick.get(0);
            String nature = c.getNature();
            if (e.discardOutsideCard(owner, 1411, c, "chunlao_consume") && !victim.isDead()) {
                e.recoverHp(victim, owner, 1, "chunlao_jiu");
                if ("fire".equals(nature)) {
                    e.recoverHp(owner, owner, 1, "chunlao_fire_bonus");
                } else if ("thunder".equals(nature)) {
                    e.drawCards(owner, 2);
                }
            }
        }
    }

    /** 1412 散谣：出牌阶段限一次弃任意张牌，对体力值最多的等量名其他角色各造成 1 点伤害。 */
    public static final class SanYaoSkill extends BaseGeneralSkill {
        public SanYaoSkill() {
            super(1412, "散谣", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_sanyao".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":1412") == 0
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty()
                    && !B2P02WuSkills.otherAlive(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Card> pool = e.cardsInHandAndEquip(owner);
            List<Card> drop = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_sanyao_cost",
                    pool, 1, pool.size());
            if (drop.isEmpty() || !YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 1412)) {
                return;
            }
            int k = 0;
            for (Card c : drop) {
                if (e.discardPlayerCard(owner, c, "sanyao_cost")) {
                    k++;
                }
            }
            if (k <= 0) {
                return;
            }
            List<Player> others = new ArrayList<>(B2P02WuSkills.otherAlive(e.getState(), owner));
            others.sort((a, b) -> Integer.compare(b.getHp(), a.getHp()));
            int targetCount = Math.min(k, others.size());
            int threshold = others.get(targetCount - 1).getHp();
            List<Player> eligible = new ArrayList<>();
            for (Player p : others) {
                if (p.getHp() >= threshold) {
                    eligible.add(p);
                }
            }
            List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_sanyao_targets",
                    eligible, targetCount, targetCount, true);
            for (Integer sid : seats) {
                Player t = e.getState().getSeatById(sid);
                if (t != null && !t.isDead() && !ctx.getState().isGameOver()) {
                    e.dealDamage(t, owner, 1);
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1413 制蛮：对其他角色造成伤害时可防止本次全部伤害，并获得其区域内 1 张牌（区域含装备/判定，无牌仍防止）。 */
    public static final class ZhiManSkill extends BaseGeneralSkill {
        public ZhiManSkill() {
            super(1413, "制蛮", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() != owner.getSeatId() && d.getSource() != null
                    && d.getSource().getSeatId() == owner.getSeatId() && !d.isPrevented();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player victim = ctx.getDamage().getVictim();
            if (!askConfirm(ctx, "b2_zhiman", victim, ctx.getCard())) {
                return;
            }
            ctx.getDamage().prevent();
            List<Card> pool = ctx.getEngine().cardsInAreas(victim);
            if (!pool.isEmpty()) {
                List<Card> take = B2P02Support.chooseAnyCards(ctx.getEngine(), owner.getSeatId(),
                        "b2_zhiman_gain_pick", pool, 1, 1);
                for (Card c : take) {
                    B2P02Support.gainCardFrom(ctx.getEngine(), owner, victim, c, "zhiman_gain");
                }
            }
        }
    }

    /** 1414 谮毁：唯一目标杀/普通锦囊可令相邻另一名角色选交 1 牌替代使用者（你获牌）或也成为目标（本技能本回合失效）。 */
    public static final class ZenHuiJieSkill extends BaseGeneralSkill {
        public ZenHuiJieSkill() {
            super(1414, "谮毁", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        private List<Player> zenTargets(GameEngine e, Player owner, int origTargetSeat) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && p.getSeatId() != origTargetSeat) {
                    int d = DistanceRules.seatDistance(e.getState(), owner, p, true, false, 0, 0).dis();
                    if (d <= 1) {
                        out.add(p);
                    }
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameState st = ctx.getState();
            if (!aliveOwner(ctx) || ctx.getCard() == null || ctx.getActor() == null
                    || ctx.getActor().getSeatId() != owner.getSeatId() || ctx.getTargetSeatIds().size() != 1
                    || st.getGlobalMark("tm:b2ZhFail:" + owner.getSeatId()) > 0
                    || st.getGlobalMark("tm:b2ZhCard:" + ctx.getCard().getUid()) > 0) {
                return false;
            }
            if (!ctx.getCard().isSha() && !(ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick())) {
                return false;
            }
            return !zenTargets(ctx.getEngine(), owner, ctx.getTargetSeatIds().get(0)).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            ctx.getState().setGlobalMark("tm:b2ZhCard:" + ctx.getCard().getUid(), 1);
            if (!askConfirm(ctx, "b2_zenhui", owner, ctx.getCard())) {
                return;
            }
            int origTarget = ctx.getTargetSeatIds().get(0);
            List<Player> zpool = zenTargets(e, owner, origTarget);
            List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_zenhui_z",
                    zpool, 1, 1, true);
            Player z = seats.isEmpty() ? zpool.get(0) : e.getState().getSeatById(seats.get(0));
            List<String> opts = new ArrayList<>();
            if (!e.cardsInHandAndEquip(z).isEmpty()) {
                opts.add("give_user");
            }
            opts.add("become_target");
            String choice = B2P02Support.opt(e, z.getSeatId(), "zenhui_choice", opts, ctx.getCard());
            if ("give_user".equals(choice)) {
                List<Card> give = B2P02Support.chooseAnyCards(e, z.getSeatId(), "b2_zenhui_give",
                        e.cardsInHandAndEquip(z), 1, 1);
                boolean ok = false;
                for (Card c : give) {
                    ok |= B2P02Support.gainCardFrom(e, owner, z, c, "zenhui_give");
                }
                if (ok) {
                    ctx.put("b2UserSeatOverride", z.getSeatId());
                }
            } else {
                List<Integer> nt = new ArrayList<>(ctx.getTargetSeatIds());
                if (!nt.contains(z.getSeatId())) {
                    nt.add(z.getSeatId());
                }
                ctx.put("b2TargetSeatOverride", nt);
                ctx.getState().setGlobalMark("tm:b2ZhFail:" + owner.getSeatId(), 1);
            }
        }
    }

    /** 1415 骄矜：成为其他男性角色杀/普通锦囊目标后可弃 1 装备牌使牌对自己无效并获得此牌；女性使用者则本技能本回合失效。 */
    public static final class JiaoJinJieSkill extends BaseGeneralSkill {
        public JiaoJinJieSkill() {
            super(1415, "骄矜", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        private List<Card> equipCards(GameEngine e, Player owner) {
            List<Card> out = new ArrayList<>();
            for (Card c : e.cardsInHandAndEquip(owner)) {
                if (c.equipSlotOrNull() != null) {
                    out.add(c);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null || ctx.getActor() == null || ctx.getTarget() == null
                    || ctx.getTarget().getSeatId() != owner.getSeatId()
                    || ctx.getActor().getSeatId() == owner.getSeatId()) {
                return false;
            }
            if (!ctx.getCard().isSha() && !(ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick())) {
                return false;
            }
            GameState st = ctx.getState();
            if (ctx.getActor().getGender() == 2) {
                return st.getGlobalMark("tm:b2JiaoFail:" + owner.getSeatId()) == 0;
            }
            return st.getGlobalMark("tm:b2JiaoFail:" + owner.getSeatId()) == 0
                    && st.getGlobalMark("tm:b2JiaoDone:" + ctx.getCard().getUid() + ":" + owner.getSeatId()) == 0
                    && !equipCards(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getActor().getGender() == 2) {
                ctx.getState().setGlobalMark("tm:b2JiaoFail:" + owner.getSeatId(), 1);
                return;
            }
            ctx.getState().setGlobalMark("tm:b2JiaoDone:" + ctx.getCard().getUid() + ":" + owner.getSeatId(), 1);
            if (!askConfirm(ctx, "b2_jiaojin", ctx.getActor(), ctx.getCard())) {
                return;
            }
            List<Card> pool = equipCards(e, owner);
            List<Card> cost = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_jiaojin_cost", pool, 1, 1);
            if (cost.isEmpty()) {
                return;
            }
            Card equipCost = cost.get(0);
            boolean wasHand = owner.getHand().contains(equipCost);
            if (!e.discardPlayerCard(owner, equipCost, "jiaojin_cost")) {
                return;
            }
            ctx.setFlag("targetIneffective", true);
            Card targetCard = ctx.getCard();
            if (targetCard != null && targetCard.getUid() >= 0 && cardUnclaimed(e.getState(), targetCard)
                    && e.getState().getDiscardPile().stream().noneMatch(c -> c.getUid() == targetCard.getUid())) {
                targetCard.clearConvertView();
                owner.getHand().add(targetCard);
                e.getSkillEngine().notifyCardGained(owner, List.of(targetCard), "jiaojin_gain");
            }
            if (!wasHand) {
                e.getSkillEngine().syncEquipmentSkills();
            }
        }
    }

    /** 1416 界破军：杀指定目标后可将其至多 X 张牌（X=其体力值）移出游戏至回合结束；其中有装备弃 1，有锦囊你摸 1。 */
    public static final class PoJunJieSkill extends BaseGeneralSkill {
        public PoJunJieSkill() {
            super(1416, "破军", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return ctx.getOwner() != null;
            }
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getTarget() != null && !ctx.getTarget().isDead()
                    && ctx.getTarget().getSeatId() != owner.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2PjDone:" + ctx.getCard().getUid() + ":"
                            + ctx.getTarget().getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                for (Player p : st.getSeats()) {
                    List<Card> outside = List.copyOf(p.getOutsideCardsForSkill(1416));
                    List<Card> back = new ArrayList<>();
                    for (Card c : outside) {
                        if (p.removeOutsideCard(1416, c)) {
                            c.clearConvertView();
                            p.getHand().add(c);
                            back.add(c);
                        }
                    }
                    if (!back.isEmpty() && !p.isDead()) {
                        e.getSkillEngine().notifyCardGained(p, back, "pojun_return");
                    }
                }
                return;
            }
            Player owner = ownerOf(ctx);
            Player target = ctx.getTarget();
            int uid = ctx.getCard().getUid();
            ctx.getState().setGlobalMark("tm:b2PjDone:" + uid + ":" + target.getSeatId(), 1);
            int x = Math.max(0, target.getHp());
            if (x == 0) {
                return;
            }
            if (!askConfirm(ctx, "b2_pojun", target, ctx.getCard())) {
                return;
            }
            List<Card> pool = e.cardsInHandAndEquip(target);
            List<Card> chosen = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_pojun_pick",
                    pool, 1, x);
            if (chosen.isEmpty()) {
                return;
            }
            List<Card> movedHand = new ArrayList<>();
            List<Card> movedAll = new ArrayList<>();
            Card equipToDrop = null;
            for (Card c : chosen) {
                boolean isEquip = c.equipSlotOrNull() != null;
                boolean inHand = target.getHand().contains(c);
                if (e.putCardOutsideFrom(target, target, 1416, c, "pojun_out")) {
                    movedAll.add(c);
                    if (inHand) {
                        movedHand.add(c);
                    }
                    if (isEquip && equipToDrop == null) {
                        equipToDrop = c;
                    }
                }
            }
            if (!movedHand.isEmpty()) {
                e.getSkillEngine().notifyCardLost(target, movedHand, "pojun_out", true, owner);
            }
            if (equipToDrop != null) {
                e.discardOutsideCard(target, 1416, equipToDrop, "pojun_discard_equip");
            }
            boolean hasTrick = movedAll.stream().anyMatch(Card::isTrick);
            if (hasTrick && !owner.isDead()) {
                e.drawCards(owner, 1);
            }
        }
    }

    /** 1417 巧说：出牌阶段可拼点，赢下一张牌多/少选一个目标；没赢结束出牌阶段且本回合锦囊不计手牌上限。 */
    public static final class QiaoShuoJieSkill extends BaseGeneralSkill {
        public QiaoShuoJieSkill() {
            super(1417, "巧说", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_USE_DECLARED, TriggerTiming.B2_HAND_LIMIT_COUNT);
        }

        private List<Player> pTargets(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !p.getHand().isEmpty()
                        && !e.getSkillEngine().isPindianTargetProhibited(p)) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                return ctx.getState().getGlobalMark("tm:b2QsNoTrickHl:" + owner.getSeatId()) > 0
                        && owner.getHand().stream().anyMatch(Card::isTrick);
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getState().getPhase() == Phase.PLAY
                        && ctx.getState().getGlobalMark("tm:b2QsNext:" + owner.getSeatId()) != 0;
            }
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_qiaoshuo".equals(ctx.getPurpose())
                    && !owner.getHand().isEmpty() && !pTargets(ctx.getEngine(), owner).isEmpty()
                    && ctx.getState().getGlobalMark("tm:b2QsTried:" + owner.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                int tricks = 0;
                for (Card c : owner.getHand()) {
                    if (c.isTrick()) {
                        tricks++;
                    }
                }
                ctx.addNumeric("countedHand", -tricks);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                int mode = ctx.getState().getGlobalMark("tm:b2QsNext:" + owner.getSeatId());
                ctx.getState().removeGlobalMark("tm:b2QsNext:" + owner.getSeatId());
                List<Integer> cur = new ArrayList<>(ctx.getTargetSeatIds());
                if (mode < 0) {
                    if (cur.size() > 1) {
                        cur.remove(cur.size() - 1);
                        ctx.put("b2TargetSeatOverride", cur);
                    }
                } else {
                    List<Player> cand = new ArrayList<>();
                    for (Player p : e.getState().getSeats()) {
                        if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !cur.contains(p.getSeatId())
                                && !e.isTargetProhibited(owner, p, ctx.getCard(), true)) {
                            cand.add(p);
                        }
                    }
                    if (!cand.isEmpty()) {
                        cur.add(cand.get(0).getSeatId());
                        ctx.put("b2TargetSeatOverride", cur);
                    }
                }
                return;
            }
            ctx.getState().setGlobalMark("tm:b2QsTried:" + owner.getSeatId(), 1);
            List<Player> pool = pTargets(e, owner);
            Player target = B2P02ShuSkills.pickTargetFromContext(ctx, pool);
            if (target == null) {
                target = pool.get(0);
            }
            GameEngine.PindianOutcome r = e.runPindian(owner, target, "qiaoshuo");
            ctx.setFlag("handled", true);
            if (r.winnerSeatId() == owner.getSeatId()) {
                String mode = B2P02Support.opt(e, owner.getSeatId(), "qiaoshuo_mode",
                        List.of("plus", "minus"), ctx.getCard());
                ctx.getState().setGlobalMark("tm:b2QsNext:" + owner.getSeatId(), "minus".equals(mode) ? -1 : 1);
            } else {
                ctx.getState().setGlobalMark("tm:b2QsNoTrickHl:" + owner.getSeatId(), 1);
                e.requestEndPlayPhaseEarly(owner);
            }
        }
    }

    /** 448 纵适：拼点赢可获两张拼点牌中点数小的一张，拼点没赢可获自己的拼点牌（太史慈天义等 runPindian 均覆盖）。 */
    public static final class ZongShiSkill extends BaseGeneralSkill {
        public ZongShiSkill() {
            super(448, "纵适", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.B2_PINDIAN_RESULT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null || owner.isDead() || ctx.getCards() == null || ctx.getCards().size() < 2) {
                return false;
            }
            boolean involved = (ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId())
                    || (ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId());
            return involved;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askConfirm(ctx, "b2_zongshi", owner, ctx.getCard())) {
                return;
            }
            Card c1 = ctx.getCards().get(0);
            Card c2 = ctx.getCards().get(1);
            int winner = ctx.getNumeric("winnerSeatId", -1);
            Card want;
            if (winner == owner.getSeatId()) {
                want = c1.getNumber() <= c2.getNumber() ? c1 : c2;
            } else {
                boolean initiator = ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
                want = initiator ? c1 : c2;
            }
            List<Card> pile = e.getState().getDiscardPile();
            for (int i = 0; i < pile.size(); i++) {
                if (pile.get(i).getUid() == want.getUid()) {
                    Card real = pile.remove(i);
                    real.clearConvertView();
                    if (owner.getHand().stream().noneMatch(h -> h.getUid() == real.getUid())) {
                        owner.getHand().add(real);
                        e.getSkillEngine().notifyCardGained(owner, List.of(real), "zongshi_gain");
                    }
                    break;
                }
            }
        }
    }
}
