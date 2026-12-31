package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** B2 第 2 包群/其余将：693 界青囊、728 利驭、695 界闭月、696 界耀武、2750 势斩。 */
public final class B2P02QunSkills {
    private B2P02QunSkills() {
    }

    /** 693 界青囊：弃 1 手牌令一名未满血角色回 1；弃红牌可继续发动（本回合不可重复选同一目标）。 */
    public static final class QingNangJieSkill extends BaseGeneralSkill {
        public QingNangJieSkill() {
            super(693, "青囊", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Player> candidates(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getHp() < p.getMaxHp()
                        && e.getState().getGlobalMark("tm:b2QnTgt:" + owner.getSeatId() + ":" + p.getSeatId()) == 0) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_qingnang".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":693") == 0
                    && !owner.getHand().isEmpty() && !candidates(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            for (int round = 0; round < 24; round++) {
                List<Player> cand = candidates(e, owner);
                if (cand.isEmpty() || owner.getHand().isEmpty() || owner.isDead()) {
                    break;
                }
                Player target = round == 0 ? B2P02ShuSkills.pickTargetFromContext(ctx, cand) : null;
                if (target == null) {
                    List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(),
                            "b2_qingnang_target", cand, 1, 1, false);
                    target = seats.isEmpty() ? cand.get(0) : e.getState().getSeatById(seats.get(0));
                }
                List<Card> cost = round == 0 ? new ArrayList<>(pickDistinct(owner.getHand(), activeCardUids(ctx), 1))
                        : new ArrayList<>();
                if (cost.isEmpty()) {
                    cost = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_qingnang_cost",
                            List.copyOf(owner.getHand()), 1, 1);
                }
                if (cost.isEmpty()) {
                    break;
                }
                Card c = cost.get(0);
                boolean red = c.isRed();
                if (!e.discardPlayerCard(owner, c, "qingnang_jie_cost")) {
                    break;
                }
                e.getState().setGlobalMark("tm:b2QnTgt:" + owner.getSeatId() + ":" + target.getSeatId(), 1);
                e.recoverHp(target, owner, 1, "qingnang_jie");
                if (!red || candidates(e, owner).isEmpty()) {
                    break;
                }
                Card anchor = owner.getHand().isEmpty() ? null : owner.getHand().get(0);
                if (!B2P02Support.confirm(e, owner, target, "b2_qingnang_more", anchor)) {
                    break;
                }
            }
            ctx.getState().setGlobalMark("as:" + owner.getSeatId() + ":693", 1);
            ctx.setFlag("handled", true);
        }
    }

    /** 728 利驭：使用杀对其他角色造成伤害后可获得其 1 张牌；非装备其摸 1，装备则其对指定另一角色视为使用决斗。 */
    public static final class LiYuSkill extends BaseGeneralSkill {
        public LiYuSkill() {
            super(728, "利驭", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return aliveOwner(ctx) && d != null && d.getSource() != null
                    && d.getSource().getSeatId() == owner.getSeatId() && d.getVictim() != null
                    && d.getVictim().getSeatId() != owner.getSeatId() && !d.getVictim().isDead()
                    && d.getSourceCard() != null && d.getSourceCard().isSha();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player victim = ctx.getDamage().getVictim();
            GameEngine e = ctx.getEngine();
            if (!askConfirm(ctx, "b2_liyu", victim, ctx.getCard())) {
                return;
            }
            List<Card> pool = e.cardsInHandAndEquip(victim);
            if (pool.isEmpty()) {
                return;
            }
            List<Card> picked = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_liyu_card", pool, 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Card c = picked.get(0);
            boolean fromHand = victim.getHand().contains(c);
            boolean isEquip = c.equipSlotOrNull() != null;
            if (fromHand) {
                e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(),
                        victim.getSeatId(), c, 1, Map.of("purpose", "liyu")));
            }
            if (!B2P02Support.gainCardFrom(e, owner, victim, c, "liyu_gain")) {
                return;
            }
            if (!isEquip) {
                e.drawCards(victim, 1);
                return;
            }
            List<Player> targets = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != victim.getSeatId()
                        && p.getSeatId() != owner.getSeatId()) {
                    targets.add(p);
                }
            }
            if (targets.isEmpty()) {
                return;
            }
            List<Integer> seats = B2P02Support.chooseSeatsB2(e, victim.getSeatId(), "b2_liyu_duel_target",
                    targets, 1, 1, true);
            Player y = seats.isEmpty() ? targets.get(0) : e.getState().getSeatById(seats.get(0));
            B2P02Support.runVirtualDuel(e, owner, y, y.getSeatId(), "liyu");
        }
    }

    /** 695 界闭月：结束阶段可摸 1，若没手牌改摸 2。 */
    public static final class BiYueJieSkill extends BaseGeneralSkill {
        public BiYueJieSkill() {
            super(695, "闭月", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!askConfirm(ctx, "b2_biyue", owner, null)) {
                return;
            }
            ctx.getEngine().drawCards(owner, owner.getHand().isEmpty() ? 2 : 1);
        }
    }

    /** 696 界耀武：锁定技，受到伤害时牌为红色（丈八需两材全红）来源摸 1，否则自己摸 1（5.7.2 公告口径）。 */
    public static final class YaoWuJieSkill extends BaseGeneralSkill {
        public YaoWuJieSkill() {
            super(696, "耀武", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getDamage() != null && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            List<Card> srcs = d.getSourceCards();
            boolean red;
            if (srcs != null && !srcs.isEmpty()) {
                red = true;
                for (Card c : srcs) {
                    if (c == null || !c.isRed()) {
                        red = false;
                        break;
                    }
                }
            } else {
                red = d.getSourceCard() != null && d.getSourceCard().isRed();
            }
            GameEngine e = ctx.getEngine();
            Player source = d.getSource();
            if (red && source != null && !source.isDead()) {
                e.drawCards(source, 1);
            } else {
                e.drawCards(owner, 1);
            }
        }
    }

    /** 2750 势斩：出牌阶段限两次，令一名其他角色视为对你使用一张【决斗】。 */
    public static final class ShiZhanSkill extends BaseGeneralSkill {
        public ShiZhanSkill() {
            super(2750, "势斩", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_shizhan".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("tm:b2ShizhanCnt:" + owner.getSeatId()) < 2
                    && !B2P02WuSkills.otherAlive(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Player> others = B2P02WuSkills.otherAlive(ctx.getState(), owner);
            Player target = B2P02ShuSkills.pickTargetFromContext(ctx, others);
            if (target == null) {
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_shizhan_target",
                        others, 1, 1, true);
                target = seats.isEmpty() ? others.get(0) : e.getState().getSeatById(seats.get(0));
            }
            int used = ctx.getState().addGlobalMark("tm:b2ShizhanCnt:" + owner.getSeatId(), 1);
            if (used <= 2) {
                B2P02Support.runVirtualDuel(e, target, owner, owner.getSeatId(), "shizhan");
            } else {
                ctx.getState().setGlobalMark("tm:b2ShizhanCnt:" + owner.getSeatId(), 2);
            }
            ctx.setFlag("handled", true);
        }
    }
}
