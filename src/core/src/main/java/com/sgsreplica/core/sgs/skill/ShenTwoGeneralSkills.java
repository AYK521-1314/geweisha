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
import java.util.List;
import java.util.Set;

/** B1-3a 神将 205-208（神曹操/神吕布/神赵云/神司马懿）11 个初始 SpellId 实现。 */
final class ShenTwoGeneralSkills {
    private ShenTwoGeneralSkills() {
    }

    /** 归心(310)：每受 1 点伤害后获得每名其他角色区域随机 1 张牌，然后翻面。 */
    static final class GuiXinSkill extends AbstractShenSkill {
        GuiXinSkill() {
            super(ShenSkillIds.GUI_XIN, "归心", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return isOwnerEvent(ctx, ctx.getTarget()) && ctx.getDamage() != null
                    && ctx.getDamage().getAmount() > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            int times = ctx.getDamage().getAmount();
            for (int i = 0; i < times; i++) {
                for (Player other : othersAlive(ctx.getState(), owner)) {
                    List<Card> pool = engine.cardsInAreas(other);
                    if (pool.isEmpty()) {
                        continue;
                    }
                    Card chosen = pool.get(engine.nextRandomInt(pool.size()));
                    if (engine.removeCardFromAreas(other, chosen)) {
                        owner.getHand().add(chosen);
                        engine.getSkillEngine().notifyCardGained(owner, List.of(chosen), "guixin");
                    }
                }
                engine.flipPlayer(owner, "guixin");
            }
        }
    }

    /** 飞影(311)：锁定技，其他角色与你的距离 +1。 */
    static final class FeiYingSkill extends AbstractShenSkill {
        FeiYingSkill() {
            super(ShenSkillIds.FEI_YING, "飞影", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null && ctx.getTarget() == owner
                    && ctx.getActor().getSeatId() != owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("distance", 1);
        }
    }

    /** 狂暴(312)：游戏开始 2 暴怒；每造成或受到 1 点伤害后得 1 暴怒。 */
    static final class KuangBaoSkill extends AbstractShenSkill {
        KuangBaoSkill() {
            super(ShenSkillIds.KUANG_BAO, "狂暴", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.GAME_START, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                return true;
            }
            DamageContext dmg = ctx.getDamage();
            return dmg != null && dmg.getAmount() > 0
                    && (dmg.getSource() == owner || dmg.getVictim() == owner);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                owner.addMark(ShenSkillSupport.MARK_BAONU, 2);
                return;
            }
            DamageContext dmg = ctx.getDamage();
            if (dmg != null && dmg.getAmount() > 0
                    && (dmg.getSource() == owner || dmg.getVictim() == owner)) {
                owner.addMark(ShenSkillSupport.MARK_BAONU, dmg.getAmount());
            }
        }
    }

    /** 无谋(313)：使用非延时锦囊时弃 1 暴怒或失去 1 体力。 */
    static final class WuMouSkill extends AbstractShenSkill {
        WuMouSkill() {
            super(ShenSkillIds.WU_MOU, "无谋", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getCard() != null
                    && ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            String choice = opt(engine, ctx, "sn_opt:wumou", List.of("discard", "hp"), ctx.getCard());
            if ("discard".equals(choice) && owner.getMark(ShenSkillSupport.MARK_BAONU) > 0) {
                owner.addMark(ShenSkillSupport.MARK_BAONU, -1);
            } else {
                engine.loseHp(owner, 1, "wumou");
            }
        }
    }

    /** 无前(314)：弃 2 暴怒选 1 角色，直到回合结束你拥有无双且该角色防具技能无效。 */
    static final class WuQianSkill extends AbstractShenSkill {
        WuQianSkill() {
            super(ShenSkillIds.WU_QIAN, "无前", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.RESPONSE_LIMIT,
                    TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return isOwnerPlayStage(ctx, owner) && "sn_wuqian".equals(ctx.getPurpose())
                        && owner.getMark(ShenSkillSupport.MARK_BAONU) >= 2
                        && !othersAlive(ctx.getState(), owner).isEmpty();
            }
            return ctx.getState().getGlobalMark("tm:ws:" + owner.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameState st = ctx.getState();
            GameEngine engine = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                List<Integer> picked = seats(engine, ctx, "sn_seat:wuqian",
                        othersAlive(st, owner), 1, 1);
                if (picked.isEmpty()) {
                    return;
                }
                owner.addMark(ShenSkillSupport.MARK_BAONU, -2);
                st.setGlobalMark("tm:ws:" + owner.getSeatId(), 1);
                st.setGlobalMark(ShenSkillSupport.ARMOR_VOID + picked.get(0), 1);
                ctx.setFlag("handled", true);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                if (ctx.getActor() == owner && ctx.getTarget() != null
                        && st.getGlobalMark(ShenSkillSupport.ARMOR_VOID + ctx.getTarget().getSeatId()) > 0) {
                    ctx.setFlag("ignoreArmor", true);
                }
                return;
            }
            String purpose = ctx.getPurpose();
            if ("sha_shan".equals(purpose) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getActor() == owner) {
                ctx.addNumeric("responseCount", 1);
            } else if ("juedou_sha".equals(purpose)
                    && (ctx.getActor() == owner || ctx.getTarget() == owner)) {
                ctx.addNumeric("responseCount", 1);
            }
        }
    }

    /** 神愤(315)：出牌阶段限 1 次弃 6 暴怒，全体其他角色各 1 伤+弃装备+弃至多 4 手牌，自己翻面。 */
    static final class ShenFenSkill extends AbstractShenSkill {
        ShenFenSkill() {
            super(ShenSkillIds.SHEN_FEN, "神愤", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerPlayStage(ctx, owner) && "sn_shenfen".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":315") == 0
                    && owner.getMark(ShenSkillSupport.MARK_BAONU) >= 6
                    && !othersAlive(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            if (!YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), ShenSkillIds.SHEN_FEN)) {
                return;
            }
            owner.addMark(ShenSkillSupport.MARK_BAONU, -6);
            List<Player> victims = othersAlive(ctx.getState(), owner);
            for (Player v : victims) {
                engine.dealDamage(v, owner, 1, "normal", null);
            }
            for (Player v : victims) {
                if (v.isDead()) {
                    continue;
                }
                for (EquipSlot slot : EquipSlot.values()) {
                    engine.removeEquipment(v, slot, "shenfen", EquipDest.DISCARD, null);
                }
                int cap = Math.min(4, v.getHand().size());
                if (cap > 0) {
                    List<Card> handOut = cards(engine, ctx, "sn_shenfen_discard", v.getHand(), 0, cap);
                    for (Card c : handOut) {
                        engine.discardPlayerCard(v, c, "shenfen");
                    }
                }
            }
            if (!owner.isDead()) {
                engine.flipPlayer(owner, "shenfen");
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 绝境(316)：手牌上限 +2；进入或脱离濒死各摸 1 张牌。 */
    static final class JueJingSkill extends AbstractShenSkill {
        JueJingSkill() {
            super(ShenSkillIds.JUE_JING, "绝境", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.DYING, TriggerTiming.RECOVER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose());
            }
            if (ctx.getTiming() == TriggerTiming.DYING) {
                return isOwnerEvent(ctx, ctx.getTarget());
            }
            return ctx.getTarget() == owner(ctx) && owner(ctx).getMark(ShenSkillSupport.MARK_JUEJING_DYING) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("handLimit", 2);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DYING) {
                owner.setMark(ShenSkillSupport.MARK_JUEJING_DYING, 1);
                ctx.getEngine().drawCards(owner, 1);
                return;
            }
            if (owner.getHp() > 0) {
                owner.setMark(ShenSkillSupport.MARK_JUEJING_DYING, 0);
                ctx.getEngine().drawCards(owner, 1);
            }
        }
    }

    /** 龙魂(317)：至多 2 张同花色牌按红桃桃/方块火杀/梅花闪/黑桃无懈使用或打出，双红+1、双黑弃当前回合角色 1 牌。 */
    static final class LongHunSkill extends AbstractShenSkill {
        LongHunSkill() {
            super(ShenSkillIds.LONG_HUN, "龙魂", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getOwnerSeatId() == owner(ctx).getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            int seat = ctx.getOwnerSeatId();
            ShenSkillSupport.addConversionRule(ctx, new ConversionRule(ShenSkillIds.LONG_HUN, "longhun_tao",
                    seat, Card.SPELL_TAO, "桃", "normal", true, null, null, 1, Suit.HEART, true)
                    .withMaxMaterialCount(2).withRedPairBonus(1));
            ShenSkillSupport.addConversionRule(ctx, new ConversionRule(ShenSkillIds.LONG_HUN, "longhun_fire",
                    seat, Card.SPELL_SHA, "火杀", "fire", true, null, null, 1, Suit.DIAMOND, true)
                    .withMaxMaterialCount(2).withRedPairBonus(1)
                    .withBlackPairDiscardCurrent(true));
            ShenSkillSupport.addConversionRule(ctx, new ConversionRule(ShenSkillIds.LONG_HUN, "longhun_shan",
                    seat, Card.SPELL_SHAN, "闪", "normal", true, null, null, 1, Suit.CLUB, true)
                    .withMaxMaterialCount(2).withBlackPairDiscardCurrent(true));
            ShenSkillSupport.addConversionRule(ctx, new ConversionRule(ShenSkillIds.LONG_HUN, "longhun_wuxie",
                    seat, Card.SPELL_WUXIE, "无懈可击", "normal", true, null, null, 1, Suit.SPADE, true)
                    .withMaxMaterialCount(2).withBlackPairDiscardCurrent(true));
        }
    }

    /** 忍戒(318)：受伤后或弃牌阶段弃牌后获得 X 枚“忍”。 */
    static final class RenJieSkill extends AbstractShenSkill {
        RenJieSkill() {
            super(ShenSkillIds.REN_JIE, "忍戒", EnumSet.of(SkillTag.LOCKED), 10,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return isOwnerEvent(ctx, ctx.getTarget()) && ctx.getDamage() != null
                        && ctx.getDamage().getAmount() > 0;
            }
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.DISCARD
                    && ctx.getCards() != null && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            int gain = ctx.getTiming() == TriggerTiming.DAMAGE_AFTER
                    ? ctx.getDamage().getAmount() : ctx.getCards().size();
            owner.addMark(ShenSkillSupport.MARK_REN, gain);
        }
    }

    /** 拜印(319)：觉醒技，准备阶段开始若忍 >=4，减 1 体力上限并获得“极略”(321)。 */
    static final class BaiYinSkill extends AbstractShenSkill {
        BaiYinSkill() {
            super(ShenSkillIds.BAI_YIN, "拜印", EnumSet.of(SkillTag.AWAKENING), 10,
                    TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.PREPARE
                    && !awakened(ctx) && owner.getMark(ShenSkillSupport.MARK_REN) >= 4;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            markAwakened(ctx);
            ctx.getEngine().modifyMaxHp(owner, -1, "baiyin");
            ctx.getEngine().getSkillEngine().grantGeneralSkill(owner.getSeatId(), ShenSkillSupport.JI_LUE);
        }
    }

    /** 连破(320)：一名角色回合结束后，若本回合你杀死过角色，可获得一个额外回合。 */
    static final class LianPoSkill extends AbstractShenSkill {
        LianPoSkill() {
            super(ShenSkillIds.LIAN_PO, "连破", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PLAYER_DEATH, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PLAYER_DEATH) {
                return ctx.getNumeric("killerSeatId", -1) == ctx.getOwnerSeatId();
            }
            GameState st = ctx.getState();
            long serial = ctx.getEngine().getSkillEngine().getTurnSerial();
            return st.getGlobalMark("lpK:" + ctx.getOwnerSeatId()) > 0
                    && st.getGlobalMark("lpK:" + ctx.getOwnerSeatId()) == serial;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            GameEngine engine = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.PLAYER_DEATH) {
                st.setGlobalMark("lpK:" + ctx.getOwnerSeatId(),
                        (int) engine.getSkillEngine().getTurnSerial());
                return;
            }
            st.setGlobalMark("lpK:" + ctx.getOwnerSeatId(), 0);
            Player owner = owner(ctx);
            if (yes(engine, ctx, "sn_lianpo", owner, ShenSkillSupport.anchorCard(engine, owner))) {
                engine.scheduleExtraTurn(owner.getSeatId(), st.getCurrentPlayerIndex());
            }
        }
    }
}
