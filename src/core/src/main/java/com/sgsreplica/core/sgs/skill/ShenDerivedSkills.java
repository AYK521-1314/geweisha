package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** 极略(321) 与派生绑定：719 鬼才、687 集智、689 制衡动作绑定（Lua param4=标准制衡 53，引擎内绑定用 689 避免覆盖标准 53）。 */
final class ShenDerivedSkills {
    private ShenDerivedSkills() {
    }

    /** 极略(321)：弃 1 枚“忍”模拟鬼才/放逐/集智/制衡/完杀；完杀生效时他人非濒死不能用桃。 */
    static final class JiLueSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill, PeachGuardSkill {
        JiLueSkill() {
            super(ShenSkillSupport.JI_LUE, "极略", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            engine.grantGeneralSkill(ownerSeatId, ShenSkillSupport.SIM_GUI_CAI);
            engine.grantGeneralSkill(ownerSeatId, ShenSkillSupport.SIM_JI_ZHI);
            engine.grantGeneralSkill(ownerSeatId, ShenSkillSupport.ZHI_HENG_ACTION);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            engine.removeGeneralSkill(ownerSeatId, ShenSkillSupport.SIM_GUI_CAI);
            engine.removeGeneralSkill(ownerSeatId, ShenSkillSupport.SIM_JI_ZHI);
            engine.removeGeneralSkill(ownerSeatId, ShenSkillSupport.ZHI_HENG_ACTION);
        }

        @Override
        public boolean allowPeach(SkillContext ctx) {
            if (ctx.getTarget() == null) {
                return true;
            }
            Player owner = ctx.getOwner();
            if (owner == null || owner.isDead() || ctx.getState().getCurrentPlayer() != owner
                    || ctx.getState().getGlobalMark("tm:jlWansha:" + owner.getSeatId()) <= 0) {
                return true;
            }
            // 完杀：你的回合内，只有濒死角色本人或你本人能对该次濒死使用桃（与 117 完杀口径一致）
            Player responder = ctx.getActor();
            Player victim = ctx.getTarget();
            if (responder == null) {
                return false;
            }
            return responder.getSeatId() == owner.getSeatId()
                    || responder.getSeatId() == victim.getSeatId();
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerPlayStage(ctx, owner) && "sn_jilue".equals(ctx.getPurpose())
                    && owner.getMark(ShenSkillSupport.MARK_REN) >= 1
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":321") == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameState st = ctx.getState();
            GameEngine engine = ctx.getEngine();
            String choice = opt(engine, ctx, "sn_opt:jilue",
                    List.of("fangzhu", "zhiheng", "wansha"), ShenSkillSupport.anchorCard(engine, owner));
            if (!YinLeiSupport.tryActiveOnce(st, owner.getSeatId(), ShenSkillSupport.JI_LUE)) {
                return;
            }
            owner.addMark(ShenSkillSupport.MARK_REN, -1);
            switch (choice) {
                case "zhiheng" -> doZhiHeng(engine, ctx, owner);
                case "wansha" -> st.setGlobalMark("tm:jlWansha:" + owner.getSeatId(), 1);
                default -> doFangZhu(engine, ctx, owner);
            }
            ctx.setFlag("handled", true);
        }

        private static void doFangZhu(GameEngine engine, SkillContext ctx, Player owner) {
            List<Player> others = othersAlive(ctx.getState(), owner);
            if (others.isEmpty()) {
                return;
            }
            List<Integer> picked = ShenSkillSupport.chooseSeats(engine, owner.getSeatId(),
                    "sn_seat:fangzhu", others, 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Player target = ctx.getState().getSeatById(picked.get(0));
            if (target != null && !target.isDead()) {
                int x = Math.max(0, owner.getMaxHp() - owner.getHp());
                engine.drawCards(target, x);
                engine.flipPlayer(target, "fangzhu");
            }
        }

        /** 极略制衡共用结算：按 Lua SkillId.ZHIHENG=53 标准制衡口径弃至少 1 张、摸等量牌。 */
        static void doZhiHeng(GameEngine engine, SkillContext ctx, Player owner) {
            List<Card> pool = engine.cardsInHandAndEquip(owner);
            if (pool.isEmpty()) {
                return;
            }
            List<Card> discarded = ShenSkillSupport.chooseCards(engine, owner.getSeatId(),
                    "sn_jlzhiheng_cards", pool, 1, pool.size());
            for (Card c : discarded) {
                engine.discardPlayerCard(owner, c, "jilue_zhiheng");
            }
            engine.drawCards(owner, discarded.size());
        }
    }

    /** 界鬼才(719)：判定时可弃 1 忍并打出 1 张手牌或装备牌代替判定牌（不重翻）。 */
    static final class JieGuiCaiSkill extends AbstractShenSkill {
        JieGuiCaiSkill() {
            super(ShenSkillSupport.SIM_GUI_CAI, "鬼才", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.JUDGE_REPLACE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && owner.getActiveGeneralSkillIds().contains(ShenSkillSupport.JI_LUE)
                    && owner.getMark(ShenSkillSupport.MARK_REN) > 0 && ctx.getJudge() != null
                    && !ctx.getJudge().hasReplacedBy(ctx.getOwnerSeatId())
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            List<Card> pool = engine.cardsInHandAndEquip(owner);
            List<Card> picked = cards(engine, ctx, "sn_jilue_guicai", pool, 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Card c = picked.get(0);
            if (owner.getHand().remove(c)) {
                engine.getState().getDiscardPile().add(c);
                engine.getSkillEngine().notifyCardLost(owner, List.of(c), "jilue_guicai");
            } else {
                for (com.sgsreplica.core.sgs.model.EquipSlot slot
                        : com.sgsreplica.core.sgs.model.EquipSlot.values()) {
                    if (owner.getEquipment(slot).map(eq -> eq.getCard().getUid() == c.getUid()).orElse(false)) {
                        engine.removeEquipment(owner, slot, "jilue_guicai",
                                com.sgsreplica.core.sgs.model.EquipDest.DISCARD, null);
                        break;
                    }
                }
            }
            owner.addMark(ShenSkillSupport.MARK_REN, -1);
            ctx.getJudge().replaceJudgeCard(c, owner.getSeatId());
        }
    }

    /** 界集智(687)：弃 1 忍，使用锦囊摸 1；若摸到基本牌且在自己回合可弃之令本回合手牌上限 +1。 */
    static final class JieJiZhiSkill extends AbstractShenSkill {
        JieJiZhiSkill() {
            super(ShenSkillSupport.SIM_JI_ZHI, "集智", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose())
                        && ctx.getState().getGlobalMark("tm:jlJzHl:" + owner.getSeatId()) > 0;
            }
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getCard() != null
                    && ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick()
                    && owner.getActiveGeneralSkillIds().contains(ShenSkillSupport.JI_LUE)
                    && owner.getMark(ShenSkillSupport.MARK_REN) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine engine = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("handLimit", 1);
                return;
            }
            owner.addMark(ShenSkillSupport.MARK_REN, -1);
            List<Card> drawn = engine.drawCards(owner, 1);
            if (drawn.isEmpty()) {
                return;
            }
            Card c = drawn.get(0);
            boolean basic = !c.isTrick() && c.equipSlotOrNull() == null;
            if (basic && ctx.getState().getCurrentPlayer() == owner
                    && yes(engine, ctx, "sn_jilue_jizhi", owner, c)) {
                engine.discardPlayerCard(owner, c, "jilue_jizhi");
                ctx.getState().setGlobalMark("tm:jlJzHl:" + owner.getSeatId(), 1);
            }
        }
    }

    /** 界制衡(689)：出牌阶段限 1 次，弃 1 忍并弃任意张牌摸等量（弃光手牌额外摸 1）。 */
    static final class JieZhiHengSkill extends AbstractShenSkill {
        JieZhiHengSkill() {
            super(ShenSkillSupport.ZHI_HENG_ACTION, "制衡", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerPlayStage(ctx, owner) && "sn_jlzhiheng".equals(ctx.getPurpose())
                    && owner.getActiveGeneralSkillIds().contains(ShenSkillSupport.JI_LUE)
                    && owner.getMark(ShenSkillSupport.MARK_REN) >= 1
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":689") == 0
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameState st = ctx.getState();
            if (!YinLeiSupport.tryActiveOnce(st, owner.getSeatId(), ShenSkillSupport.ZHI_HENG_ACTION)) {
                return;
            }
            owner.addMark(ShenSkillSupport.MARK_REN, -1);
            JiLueSkill.doZhiHeng(ctx.getEngine(), ctx, owner);
            ctx.setFlag("handled", true);
        }
    }
}
