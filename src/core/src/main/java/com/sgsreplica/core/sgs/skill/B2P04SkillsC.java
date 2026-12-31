package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** B2-P04 技能组 C（cid 1405–1411）：机巧/玲珑/酒诗/品第/法恩/同心/镇卫/集军/方统/安国。 */
public final class B2P04SkillsC {
    private B2P04SkillsC() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    private static Player ownerOf(SkillContext ctx) {
        return ctx.getOwner();
    }

    private static boolean ownTurn(SkillContext ctx, Player o, Phase phase) {
        Player cur = ctx.getState().getCurrentPlayer();
        return cur != null && cur.getSeatId() == o.getSeatId() && B2P04Support.phaseOf(ctx) == phase;
    }

    /** 1486 机巧：出牌阶段开始弃任意张牌亮等量+每装备额外1张，获得其中非装备牌。 */
    public static final class JiQiaoSkill extends BaseGeneralSkill {
        public JiQiaoSkill() {
            super(1486, "机巧", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return ownTurn(ctx, o, Phase.PLAY) && "sn_b2p2_jiqiao".equals(ctx.getPurpose())
                        && !e(ctx).cardsInHandAndEquip(o).isEmpty();
            }
            return ownTurn(ctx, o, Phase.PLAY)
                    && ctx.getState().getGlobalMark("tm:b2Jq4Done:" + o.getSeatId()) == 0
                    && !e(ctx).cardsInHandAndEquip(o).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.getState().setGlobalMark("tm:b2Jq4Done:" + o.getSeatId(), 1);
            }
            if (!B2P02Support.confirm(e, o, o, "b2p4_jiqiao", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            List<Card> mats = B2P04Support.activeMaterials(ctx, e.cardsInHandAndEquip(o), 1,
                    e.cardsInHandAndEquip(o).size(), "b2p4_jq_cost");
            if (mats.isEmpty()) {
                return;
            }
            int equipCnt = 0;
            for (Card c : mats) {
                if (c.equipSlotOrNull() != null) {
                    equipCnt++;
                }
                B2P02Support.discardFieldCard(e, o, c, "jiqiao_cost");
            }
            List<Card> reveal = e.revealFromDrawPile(mats.size() + equipCnt);
            for (Card c : reveal) {
                if (c.equipSlotOrNull() == null) {
                    o.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(o, List.of(c), "jiqiao_gain");
                }
            }
        }
    }

    /** 1487 玲珑：无防具视为八卦、无坐骑手牌上限+2、无宝物视为奇才；三者均满足时杀/普通锦囊不能被响应。 */
    public static final class LingLongSkill extends BaseGeneralSkill {
        public LingLongSkill() {
            super(1487, "玲珑", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_LIMIT, TriggerTiming.CARD_USE_DECLARED,
                    TriggerTiming.TARGET_RESPONSE, TriggerTiming.PLAYER_FLIP);
        }

        private boolean noArmor(Player o) {
            return o.getEquipment(EquipSlot.ARMOR).isEmpty();
        }

        private boolean noMount(Player o) {
            return o.getEquipment(EquipSlot.HORSE_PLUS).isEmpty()
                    && o.getEquipment(EquipSlot.HORSE_MINUS).isEmpty();
        }

        private boolean noTreasure(Player o) {
            return o.getEquipment(EquipSlot.TREASURE).isEmpty();
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PLAYER_FLIP) {
                return o.isFaceDown();
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId() && noMount(o);
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && noArmor(o) && noMount(o) && noTreasure(o)
                        && ctx.getCard() != null
                        && (ctx.getCard().isSha() || B2P04Support.isNormalTrick(ctx.getCard()));
            }
            if (ctx.getTiming() == TriggerTiming.TARGET_RESPONSE) {
                return ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                        && noArmor(o);
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            switch (ctx.getTiming()) {
                case CARD_LIMIT -> ctx.addNumeric("handLimit", 2);
                case PLAYER_FLIP -> e.flipPlayer(o, "linglong_restore");
                case CARD_USE_DECLARED -> {
                    YinLeiSupport.markResponseForbidden(ctx.getState(), ctx.getCard());
                    ctx.setFlag("forbidShan", true);
                }
                case TARGET_RESPONSE -> {
                    if (B2P02Support.confirm(e, o, o, "b2p4_linglong_bagua", ctx.getCard())
                            && e.runBaguaJudge(o, ctx.getCard())) {
                        ctx.setNumeric("shanCount", ctx.getNumeric("shanCount", 0) + 1);
                    }
                }
                default -> {
                }
            }
        }
    }

    /** 1488 界酒诗：翻面视为用酒，每次用酒后本回合杀次数+1；受伤前背面朝上伤害后翻回。 */
    public static final class JiuShiSkill extends BaseGeneralSkill {
        public JiuShiSkill() {
            super(1488, "酒诗", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_START) {
                return ownTurn(ctx, o, Phase.PLAY) && !o.isFaceDown()
                        && ctx.getState().getGlobalMark("tm:b2Js4Done:" + o.getSeatId()) == 0;
            }
            DamageContext d = ctx.getDamage();
            if (d == null || d.getVictim() == null || d.getVictim().getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                return o.isFaceDown();
            }
            return ctx.getState().getGlobalMark("tm:b2Js4Restore:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getState().setGlobalMark("tm:b2Js4Restore:" + o.getSeatId(), 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                ctx.getState().removeGlobalMark("tm:b2Js4Restore:" + o.getSeatId());
                e.flipPlayer(o, "jiushi4_restore");
                return;
            }
            if (B2P02Support.confirm(e, o, o, "b2p4_jiushi4", B2P04Support.anchorCard(ctx, o))) {
                e.flipPlayer(o, "jiushi4_flip");
                ctx.getState().setGlobalMark("tm:b2Js4Done:" + o.getSeatId(), 1);
                YinLeiSupport.addExtraShaLimit(ctx.getState(), o.getSeatId(), 2);
            }
        }
    }

    /** 1489 品第：出牌阶段每名角色限1次弃1牌，目标摸X或弃X（X=本回合发动次数）；已受伤则横置或重置自身。 */
    public static final class PinDiSkill extends BaseGeneralSkill {
        public PinDiSkill() {
            super(1489, "品第", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_pindi".equals(ctx.getPurpose())
                    && !e(ctx).cardsInHandAndEquip(o).isEmpty()
                    && !B2P04Support.aliveAll(ctx.getState()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int seat = o.getSeatId();
            String lastType = String.valueOf(ctx.getState().getGlobalMark("tm:b2Pd4LastType:" + seat));
            List<Card> mats = B2P04Support.activeMaterials(ctx, e.cardsInHandAndEquip(o), 1, 1, "b2p4_pd_mat");
            if (mats.isEmpty()) {
                return;
            }
            Card c = mats.get(0);
            String type = B2P04Support.cardType(c);
            if (type.equals(lastType)) {
                return;
            }
            Player t = B2P04Support.targetOrChoose(ctx, B2P04Support.aliveAll(ctx.getState()),
                    "b2p4_pd_target", false);
            if (t == null || ctx.getState().getGlobalMark("tm:b2Pd4Seat:" + seat + ":" + t.getSeatId()) > 0) {
                return;
            }
            B2P02Support.discardFieldCard(e, o, c, "pindi4_cost");
            ctx.getState().setGlobalMark("tm:b2Pd4LastType:" + seat, type.hashCode() & 0x7fffffff);
            ctx.getState().setGlobalMark("tm:b2Pd4Seat:" + seat + ":" + t.getSeatId(), 1);
            int x = ctx.getState().addGlobalMark("tm:b2Pd4Cnt:" + seat, 1);
            String pick = B2P04Support.opt(e, t.getSeatId(), "b2p4_pd_opt", List.of("draw", "discard"), c);
            if ("draw".equals(pick)) {
                e.drawCards(t, x);
            } else {
                List<Card> drop = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_pd_drop",
                        e.cardsInHandAndEquip(t), Math.min(x, e.cardsInHandAndEquip(t).size()),
                        Math.min(x, e.cardsInHandAndEquip(t).size()));
                for (Card d : drop) {
                    B2P02Support.discardFieldCard(e, t, d, "pindi4_drop");
                }
            }
            if (t.getHp() < t.getMaxHp()) {
                if (t.isChained()) {
                    t.setChained(false);
                    ctx.getState().setGlobalMark("tm:b2FaEnChain:" + t.getSeatId(), 1);
                } else {
                    o.setChained(!o.isChained());
                    ctx.getState().setGlobalMark("tm:b2FaEnChain:" + o.getSeatId(), 1);
                }
            }
        }

    }

    /** 481 法恩：当一名角色翻至正面或横置后，可令其摸1。 */
    public static final class FaEnSkill extends BaseGeneralSkill {
        public FaEnSkill() {
            super(481, "法恩", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PLAYER_FLIP, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            if (!B2P04Support.aliveOwner(ctx) || t == null || t.isDead()
                    || t.getSeatId() == o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PLAYER_FLIP) {
                return !t.isFaceDown();
            }
            return ctx.getState().getGlobalMark("tm:b2FaEnChain:" + t.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player t = ctx.getTarget();
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_END) {
                ctx.getState().removeGlobalMark("tm:b2FaEnChain:" + t.getSeatId());
            }
            if (B2P02Support.confirm(e, o, t, "b2p4_faen", B2P04Support.anchorCard(ctx, t))) {
                e.drawCards(t, 1);
            }
        }
    }

    /** 1490 同心：锁定技，攻击范围始终+2。 */
    public static final class TongXinSkill extends BaseGeneralSkill {
        public TongXinSkill() {
            super(1490, "同心", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.ATTACK_RANGE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.addNumeric("attackRange", 2);
        }
    }

    /** 1491 镇卫：他人成杀或黑色锦囊唯一目标且体力<=你时，弃1牌转移或使无效。 */
    public static final class ZhenWeiSkill extends BaseGeneralSkill {
        public ZhenWeiSkill() {
            super(1491, "镇卫", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P04Support.aliveOwner(ctx) || o == null || ctx.getTarget() == null || ctx.getCard() == null) {
                return false;
            }
            Player t = ctx.getTarget();
            Card c = ctx.getCard();
            boolean cardOk = c.isSha() || (c.isTrick() && c.isBlack());
            return t.getSeatId() != o.getSeatId() && cardOk && t.getHp() <= o.getHp()
                    && ctx.getTargetSeatIds().size() == 1
                    && !e(ctx).cardsInHandAndEquip(o).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player t = ctx.getTarget();
            List<Card> mats = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_zw_cost",
                    e.cardsInHandAndEquip(o), 1, 1);
            if (mats.isEmpty()) {
                return;
            }
            String pick = B2P04Support.opt(e, o.getSeatId(), "b2p4_zw_opt", List.of("transfer", "nullify"),
                    ctx.getCard());
            if ("transfer".equals(pick)) {
                B2P02Support.discardFieldCard(e, o, mats.get(0), "zhenwei4_cost");
                e.drawCards(o, 1);
                ctx.put("b2TargetSeatOverride", List.of(o.getSeatId()));
            } else {
                if (B2P02Support.discardFieldCard(e, o, mats.get(0), "zhenwei4_cost")) {
                    ctx.setFlag("targetIneffective", true);
                }
            }
        }
    }

    /** 2709 集军：出牌阶段使用武器牌或非装备牌指定第一个目标后可判定，判红置为「方」。 */
    public static final class JiJunSkill extends BaseGeneralSkill {
        public JiJunSkill() {
            super(2709, "集军", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Card c = ctx.getCard();
            return B2P04Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && B2P04Support.phaseOf(ctx) == Phase.PLAY
                    && c != null && (c.equipSlotOrNull() == EquipSlot.WEAPON || c.equipSlotOrNull() == null)
                    && ctx.getState().getGlobalMark("tm:b2Jj4Done:" + c.getUid()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            ctx.getState().setGlobalMark("tm:b2Jj4Done:" + ctx.getCard().getUid(), 1);
            if (!B2P02Support.confirm(e, o, o, "b2p4_jijun", ctx.getCard())) {
                return;
            }
            var res = e.runSkillJudge(o, ctx.getCard(), "jijun4", (flip, p) -> flip.isRed());
            Card flip = res == null ? null : res.effectiveFlipped();
            if (flip != null && flip.isRed() && !o.getOutsideCards().contains(flip)) {
                B2P04Support.addOutside(o, 2709, flip);
                e.getSkillEngine().notifyCardOutsideChange(o, 2709, flip, "out", "jijun4_fang");
            }
        }
    }

    /** 2710 方统：结束阶段弃1牌及至少1「方」，若点数之和为36对1人造成3点雷电伤害。 */
    public static final class FangTongSkill extends BaseGeneralSkill {
        public FangTongSkill() {
            super(2710, "方统", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && o != null
                    && !o.getOutsideCardsForSkill(2709).isEmpty()
                    && !e(ctx).cardsInHandAndEquip(o).isEmpty()
                    && (ctx.getTiming() == TriggerTiming.PHASE_END
                        && ownTurn(ctx, o, Phase.END)
                        || ctx.getTiming() == TriggerTiming.ACTIVE_SKILL
                        && "sn_b2p2_fangtong".equals(ctx.getPurpose()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P02Support.confirm(e, o, o, "b2p4_fangtong", B2P04Support.anchorCard(ctx, o))) {
                return;
            }
            List<Card> discard = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_ft_cost",
                    e.cardsInHandAndEquip(o), 1, 1);
            List<Card> fangs = o.getOutsideCardsForSkill(2709);
            List<Card> useFangs = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_ft_fang",
                    new ArrayList<>(fangs), 1, fangs.size());
            if (discard.isEmpty() || useFangs.isEmpty()) {
                return;
            }
            int sum = discard.get(0).getNumber();
            for (Card f : useFangs) {
                sum += f.getNumber();
            }
            for (Card f : useFangs) {
                if (o.removeOutsideCard(2709, f)) {
                    e.getSkillEngine().notifyCardOutsideChange(o, 2709, f, "in", "fangtong4_use");
                }
                if (!ctx.getState().getDiscardPile().contains(f)) {
                    ctx.getState().getDiscardPile().add(f);
                }
            }
            B2P02Support.discardFieldCard(e, o, discard.get(0), "fangtong4_cost");
            if (sum == 36) {
                List<Player> cands = B2P04Support.others(ctx.getState(), o, false);
                if (!cands.isEmpty()) {
                    Player t = B2P04Support.targetOrChoose(ctx, cands, "b2p4_ft_target", true);
                    if (t != null) {
                        e.dealDamage(t, o, 3, "thunder", discard.get(0));
                    }
                }
            }
        }
    }

    /** 2711 安国：出牌阶段限1次，按手牌/体力/装备全场最少条件执行分支，全分支完成后可重铸任意牌。 */
    public static final class AnGuoSkill extends BaseGeneralSkill {
        public AnGuoSkill() {
            super(2711, "安国", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P04Support.aliveOwner(ctx) && ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_anguo".equals(ctx.getPurpose())
                    && B2P04Support.tryOncePerTurn(ctx.getState(), o, 2711)
                    && !B2P04Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                ctx.setFlag("handled", true);
            }
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player t = B2P04Support.targetOrChoose(ctx, B2P04Support.others(ctx.getState(), o, false),
                    "b2p4_ag_target", false);
            if (t == null) {
                return;
            }
            int tHand = t.getHand().size(), tHp = t.getHp(), tEquip = t.getEquipmentCount();
            boolean okHand = tHand == B2P04Support.minHandCount(ctx.getState(), o);
            boolean okHp = tHp == B2P04Support.minHp(ctx.getState());
            boolean okEquip = tEquip == B2P04Support.minEquipCount(ctx.getState(), o);
            if (okHand) {
                e.drawCards(t, 1);
            }
            if (okHp && t.getHp() < t.getMaxHp()) {
                e.recoverHp(t, o, 1, "anguo_heal");
            }
            if (okEquip) {
                B2P04Support.equipRandomFromDeck(e, t, "anguo_equip");
            }
            int oHand = o.getHand().size(), oHp = o.getHp(), oEquip = o.getEquipmentCount();
            boolean selfHand = !okHand && oHand == B2P04Support.minHandCount(ctx.getState(), o);
            boolean selfHp = !okHp && oHp == B2P04Support.minHp(ctx.getState())
                    && o.getHp() < o.getMaxHp();
            boolean selfEquip = !okEquip && oEquip == B2P04Support.minEquipCount(ctx.getState(), o);
            if (selfHand) {
                e.drawCards(o, 1);
            }
            if (selfHp) {
                e.recoverHp(o, o, 1, "anguo_self_heal");
            }
            if (selfEquip) {
                B2P04Support.equipRandomFromDeck(e, o, "anguo_self_equip");
            }
            if ((okHand || selfHand) && (okHp || selfHp) && (okEquip || selfEquip)
                    && !o.getHand().isEmpty()) {
                List<Card> recast = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p4_ag_recast",
                        new ArrayList<>(o.getHand()), 1, o.getHand().size());
                for (Card c : recast) {
                    B2P03Support.recastAnyHandCard(e, o, c, "anguo_recast");
                }
            }
        }
    }
}
