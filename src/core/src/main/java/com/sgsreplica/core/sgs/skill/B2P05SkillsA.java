package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** B2-P05 前半（cid 310–320）技能实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P05SkillsA {
    private static final Set<SkillEngine> GUARD_ENGINES = java.util.Collections.synchronizedSet(
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    private B2P05SkillsA() {
    }

    /** 441 称象：受伤后亮4张，获点数和<=13的任意张，其余置弃牌堆。 */
    public static final class ChengXiangSkill extends BaseGeneralSkill {
        public ChengXiangSkill() {
            super(441, "称象", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P05Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId()
                    && ctx.getState().getDrawPile().size() >= 4;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, o, "b2p5_chengxiang", ctx.getDamage().getSourceCard())) {
                return;
            }
            List<Card> shown = e.revealFromDrawPile(4);
            int sum = 0;
            List<Card> take = new ArrayList<>();
            for (Card c : shown) {
                if (sum + c.getNumber() <= 13) {
                    sum += c.getNumber();
                    take.add(c);
                } else {
                    ctx.getState().getDiscardPile().add(c);
                }
            }
            for (Card c : take) {
                o.getHand().add(c);
                e.getSkillEngine().notifyCardGained(o, List.of(c), "chengxiang_gain");
            }
        }
    }

    /** 443 精策：出牌阶段结束时，本回合使用过的牌数>=当前体力值则摸两张牌。 */
    public static final class JingCeSkill extends BaseGeneralSkill {
        public JingCeSkill() {
            super(443, "精策", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.PHASE_END, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return true;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && ctx.getState().getCurrentPlayer() != null
                        && ctx.getState().getCurrentPlayer().getSeatId() == o.getSeatId()
                        && B2P05Support.phaseOf(ctx) == Phase.PLAY;
            }
            return B2P05Support.ownTurn(ctx, o, Phase.PLAY);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            String k = B2P05Support.key(443) + "used:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                ctx.getState().removeGlobalMark(k);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                ctx.getState().addGlobalMark(k, 1);
                return;
            }
            if (ctx.getState().getGlobalMark(k) >= o.getHp()
                    && B2P05Support.confirm(B2P05Support.e(ctx), o, o, "b2p5_jingce",
                    B2P05Support.anchor(ctx, o))) {
                B2P05Support.e(ctx).drawCards(o, 2);
            }
        }
    }

    /** 444 峻刑：出牌阶段限1次弃至少1手牌令他人弃类别均不同1手牌或翻面摸等量。 */
    public static final class JunXingSkill extends BaseGeneralSkill {
        public JunXingSkill() {
            super(444, "峻刑", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_junxing5".equals(ctx.getPurpose())
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 444)
                    && !o.getHand().isEmpty()
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            List<Card> mats = B2P05Support.activeMaterials(ctx, new ArrayList<>(o.getHand()),
                    1, o.getHand().size(), "b2p5_jx_cost");
            if (mats.isEmpty()) {
                return;
            }
            int n = mats.size();
            Set<String> types = new java.util.HashSet<>();
            for (Card c : mats) {
                types.add(B2P04Support.cardType(c));
                B2P05Support.discard(e, o, c, "junxing5_cost");
            }
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, false),
                    "b2p5_jx_target", true);
            if (t == null) {
                return;
            }
            String pick = B2P05Support.opt(e, t.getSeatId(), "b2p5_jx_opt", List.of("drop", "flip"),
                    B2P05Support.anchor(ctx, t));
            if ("flip".equals(pick)) {
                e.flipPlayer(t, "junxing5_flip");
                e.drawCards(t, n);
                return;
            }
            List<Card> valid = new ArrayList<>();
            for (Card c : t.getHand()) {
                if (!types.contains(B2P04Support.cardType(c))) {
                    valid.add(c);
                }
            }
            List<Card> drop = B2P05Support.chooseAny(e, t.getSeatId(), "b2p5_jx_drop",
                    valid.isEmpty() ? new ArrayList<>(t.getHand()) : valid,
                    Math.min(1, Math.min(valid.size(), t.getHand().size())), 1);
            if (!drop.isEmpty()) {
                B2P05Support.discard(e, t, drop.get(0), "junxing5_drop");
            }
        }
    }

    /** 446 龙吟：他人出牌阶段用杀时可弃1牌令其不计次数，杀为红色则摸1。 */
    public static final class LongYinSkill extends BaseGeneralSkill {
        public LongYinSkill() {
            super(446, "龙吟", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Card c = ctx.getCard();
            return B2P05Support.aliveOwner(ctx) && c != null && c.isSha()
                    && B2P05Support.phaseOf(ctx) == Phase.PLAY
                    && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId()
                    && B2P05Support.haveAnyCard(o)
                    && ctx.getState().getGlobalMark(B2P05Support.key(446) + ctx.getCard().getUid()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, ctx.getActor(), "b2p5_longyin", ctx.getCard())) {
                return;
            }
            List<Card> cost = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_ly_cost",
                    e.cardsInHandAndEquip(o), 1, 1);
            if (cost.isEmpty()) {
                return;
            }
            B2P05Support.discard(e, o, cost.get(0), "longyin5_cost");
            ctx.getState().setGlobalMark(B2P05Support.key(446) + ctx.getCard().getUid(), 1);
            YinLeiSupport.addExtraShaLimit(ctx.getState(), ctx.getActor().getSeatId(), 1);
            if (ctx.getCard().isRed()) {
                e.drawCards(o, 1);
            }
        }
    }

    /** 447 巧说：出牌阶段可拼点，赢则下张基本/非延时锦囊多或少选1目标，输则本回合禁锦囊。 */
    public static final class QiaoShuoSkill extends BaseGeneralSkill {
        public QiaoShuoSkill() {
            super(447, "巧说", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_USE_DECLARED);
        }

        private void ensureGuard(GameEngine e) {
            SkillEngine se = e.getSkillEngine();
            synchronized (GUARD_ENGINES) {
                if (GUARD_ENGINES.contains(se)) {
                    return;
                }
                GUARD_ENGINES.add(se);
            }
            se.addDeclaredPlayGuard((eng, actor, card, mats, stage) -> {
                if (actor == null || card == null || eng.getState() == null) {
                    return true;
                }
                if (eng.getState().getGlobalMark("tm:b2P5:447:noTrick:" + actor.getSeatId()) == 0) {
                    return true;
                }
                return !"play".equals(stage) || !card.isTrick() || card.isDelayedTrick();
            });
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                Card c = ctx.getCard();
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId()
                        && c != null && (B2P04Support.isBasic(c) || B2P05Support.isNormalTrick(c))
                        && ctx.getState().getGlobalMark("tm:b2P5:447:next:" + o.getSeatId()) != 0;
            }
            return B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_qiaoshuo5".equals(ctx.getPurpose())
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 447)
                    && !o.getHand().isEmpty() && pindianCands(ctx).size() > 0;
        }

        private List<Player> pindianCands(SkillContext ctx) {
            List<Player> out = new ArrayList<>();
            if (ownerOf(ctx).getHand().isEmpty()) {
                return out;
            }
            for (Player p : B2P05Support.others(ctx.getState(), ownerOf(ctx), false)) {
                if (!p.getHand().isEmpty()
                        && !ctx.getEngine().getSkillEngine().isPindianTargetProhibited(p)) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                int mode = ctx.getState().getGlobalMark("tm:b2P5:447:next:" + o.getSeatId());
                ctx.getState().removeGlobalMark("tm:b2P5:447:next:" + o.getSeatId());
                List<Integer> cur = new ArrayList<>(ctx.getTargetSeatIds());
                if (mode < 0) {
                    if (cur.size() > 1) {
                        cur.remove(cur.size() - 1);
                        ctx.put("b2TargetSeatOverride", cur);
                    }
                } else {
                    List<Player> cands = new ArrayList<>();
                    for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                        if (p.getSeatId() != o.getSeatId() && !cur.contains(p.getSeatId())
                                && !e.isTargetProhibited(o, p, ctx.getCard(), true)) {
                            cands.add(p);
                        }
                    }
                    if (!cands.isEmpty()) {
                        cur.add(cands.get(0).getSeatId());
                        ctx.put("b2TargetSeatOverride", cur);
                    }
                }
                return;
            }
            ctx.setFlag("handled", true);
            ensureGuard(e);
            List<Player> legal = pindianCands(ctx);
            if (o.getHand().isEmpty() || legal.isEmpty()) {
                return;
            }
            Player t = B2P05Support.targetOrChoose(ctx, legal, "b2p5_qs_target", false);
            if (t == null || t.getHand().isEmpty() || e.getSkillEngine().isPindianTargetProhibited(t)) {
                return;
            }
            GameEngine.PindianOutcome r = e.runPindian(o, t, "qiaoshuo5");
            if (r.winnerSeatId() == o.getSeatId()) {
                String mode = B2P05Support.opt(e, o.getSeatId(), "b2p5_qs_mode",
                        List.of("plus", "minus"), B2P05Support.anchor(ctx, o));
                ctx.getState().setGlobalMark("tm:b2P5:447:next:" + o.getSeatId(),
                        "minus".equals(mode) ? -1 : 1);
            } else {
                ctx.getState().setGlobalMark("tm:b2P5:447:noTrick:" + o.getSeatId(), 1);
            }
        }
    }

    /** 449 陷嗣：准备阶段选1–2有牌者各1牌置武将牌外为【逆】，两张【逆】可视为对其使用杀。 */
    public static final class XianSiSkill extends BaseGeneralSkill {
        public XianSiSkill() {
            super(449, "陷嗣", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().isSha()
                        && ctx.getState().getGlobalMark("tm:b2P5:449:xiansiUse:" + ctx.getCard().getUid()) == 0;
            }
            return B2P05Support.ownTurn(ctx, o, Phase.PREPARE);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                Player src = ctx.getActor();
                if (src == null || src.getSeatId() == o.getSeatId()
                        || o.getOutsideCardsForSkill(449).size() < 2
                        || !B2P05Support.confirm(e, o, src, "b2p5_xiansi_sha", ctx.getCard())) {
                    return;
                }
                List<Card> two = new ArrayList<>(o.getOutsideCardsForSkill(449).subList(0, 2));
                for (Card c : two) {
                    e.takeCardFromOutside(o, 449, c, "xiansi5_use");
                    ctx.getState().getDiscardPile().add(c);
                }
                ctx.getState().setGlobalMark("tm:b2P5:449:xiansiUse:" + ctx.getCard().getUid(), 1);
                e.playSkillVirtualSha(src, o, "normal", "xiansi5");
                return;
            }
            if (!B2P05Support.confirm(e, o, o, "b2p5_xiansi", B2P05Support.anchor(ctx, o))) {
                return;
            }
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != o.getSeatId() && !p.getHand().isEmpty()) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            List<Player> chosen = B2P05Support.pickTwo(ctx, cands, "b2p5_xs_target");
            for (Player t : chosen) {
                List<Card> drop = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_xs_card",
                        new ArrayList<>(t.getHand()), 1, 1);
                if (!drop.isEmpty() && B2P05Support.gainFrom(e, o, t, drop.get(0), "xiansi5_out")) {
                    e.putCardOutside(o, 449, drop.get(0), "xiansi5_out");
                }
            }
        }
    }

    /** 450 夺刀：受杀伤害后弃1牌获来源武器。 */
    public static final class DuoDaoSkill extends BaseGeneralSkill {
        public DuoDaoSkill() {
            super(450, "夺刀", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P05Support.aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId()
                    && d.getSource() != null && d.getSource().getSeatId() != o.getSeatId()
                    && d.getSourceCard() != null && d.getSourceCard().isSha()
                    && d.getSource().getEquipment(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON).isPresent();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, ctx.getDamage().getSource(), "b2p5_duodao", ctx.getCard())) {
                return;
            }
            List<Card> cost = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_dd_cost",
                    e.cardsInHandAndEquip(o), 1, 1);
            if (cost.isEmpty()) {
                return;
            }
            B2P05Support.discard(e, o, cost.get(0), "duodao5_cost");
            Player src = ctx.getDamage().getSource();
            var eq = src.getEquipment(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON);
            if (eq.isPresent()) {
                B2P03Support.giveFieldCard(e, src, o, eq.get().getCard(), "duodao5_take");
            }
        }
    }

    /** 451 暗箭：杀对不在其攻击范围内目标造成伤害时伤害+1。 */
    public static final class AnJianSkill extends BaseGeneralSkill {
        public AnJianSkill() {
            super(451, "暗箭", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return B2P05Support.aliveOwner(ctx) && d != null && d.getSource() != null
                    && d.getSource().getSeatId() == o.getSeatId()
                    && d.getVictim() != null && d.getSourceCard() != null && d.getSourceCard().isSha()
                    && !B2P03Support.inAttackRangeOf(ctx.getState(), d.getVictim(), o);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.getDamage().addAmount(1);
        }
    }

    /** 452 纵玄：弃牌入弃牌堆批次中可将至少1张以任意顺序置于牌堆顶。 */
    public static final class ZongXuanSkill extends BaseGeneralSkill {
        public ZongXuanSkill() {
            super(452, "纵玄", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.B2_CARD_TO_DISCARD_BATCH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == o.getSeatId()
                    && ctx.getCards() != null && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, o, "b2p5_zongxuan",
                    ctx.getCards().isEmpty() ? null : ctx.getCards().get(0))) {
                return;
            }
            List<Card> inDiscard = new ArrayList<>();
            for (Card c : ctx.getCards()) {
                if (ctx.getState().getDiscardPile().remove(c)) {
                    inDiscard.add(c);
                }
            }
            List<Card> put = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_zx_put",
                    inDiscard, 1, inDiscard.size());
            for (int i = put.size() - 1; i >= 0; i--) {
                Card c = put.get(i);
                inDiscard.remove(c);
                ctx.getState().getDrawPile().addTop(c);
            }
            for (Card c : inDiscard) {
                ctx.getState().getDiscardPile().add(c);
            }
        }
    }

    /** 453 直言：结束阶段令1人摸1展示，装备则使用并回1体力。 */
    public static final class ZhiYanSkill extends BaseGeneralSkill {
        public ZhiYanSkill() {
            super(453, "直言", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.END)
                    && !B2P05Support.aliveAll(ctx.getState()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (!B2P05Support.confirm(e, o, o, "b2p5_zhiyan", B2P05Support.anchor(ctx, o))) {
                return;
            }
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.aliveAll(ctx.getState()),
                    "b2p5_zy_target", false);
            if (t == null) {
                return;
            }
            e.drawCards(t, 1);
            if (t.getHand().isEmpty()) {
                return;
            }
            Card c = t.getHand().get(t.getHand().size() - 1);
            if (c.equipSlotOrNull() != null) {
                if (!e.equipHandCardToEmptySlot(t, t, c, "zhiyan5_equip")) {
                    B2P05Support.discard(e, t, c, "zhiyan5_show");
                }
                e.recoverHp(t, o, 1, "zhiyan5_heal");
            }
        }
    }

    /** 454 胆守：出牌阶段弃X牌按次数分支弃其1牌/获其1牌/伤1/各摸2。 */
    public static final class DanShouSkill extends BaseGeneralSkill {
        public DanShouSkill() {
            super(454, "胆守", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_danshou5".equals(ctx.getPurpose())
                    && !B2P05Support.e(ctx).cardsInHandAndEquip(o).isEmpty()
                    && !B2P05Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = B2P05Support.e(ctx);
            String k = B2P05Support.key(454) + "cnt:" + o.getSeatId();
            int x = st.getGlobalMark(k) + 1;
            List<Card> field = e.cardsInHandAndEquip(o);
            List<Card> cost = B2P05Support.activeMaterials(ctx, field, Math.min(x, field.size()),
                    Math.min(x, field.size()), "b2p5_ds_cost");
            if (cost.isEmpty()) {
                return;
            }
            for (Card c : cost) {
                B2P05Support.discard(e, o, c, "danshou5_cost");
            }
            st.setGlobalMark(k, cost.size());
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(st, o, false),
                    "b2p5_ds_target", true);
            if (t == null) {
                return;
            }
            int mode = Math.min(cost.size(), 4);
            if (mode == 1) {
                dropOne(e, o, t);
            } else if (mode == 2) {
                takeOne(e, o, t);
            } else if (mode == 3) {
                e.dealDamage(t, o, 1, "normal", cost.get(0));
            } else {
                e.drawCards(o, 2);
                e.drawCards(t, 2);
            }
        }

        static void dropOne(GameEngine e, Player o, Player t) {
            List<Card> pool = e.cardsInHandAndEquip(t);
            List<Card> pick = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_ds_drop",
                    pool, Math.min(1, pool.size()), Math.min(1, pool.size()));
            if (!pick.isEmpty()) {
                B2P05Support.discard(e, t, pick.get(0), "danshou5_drop");
            }
        }

        static void takeOne(GameEngine e, Player o, Player t) {
            List<Card> pool = e.cardsInHandAndEquip(t);
            List<Card> pick = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_ds_take",
                    pool, Math.min(1, pool.size()), Math.min(1, pool.size()));
            if (!pick.isEmpty()) {
                B2P02Support.gainCardFrom(e, o, t, pick.get(0), "danshou5_take");
            }
        }
    }

    /** 455 惴恐：受伤后其他角色准备阶段拼点，赢则限其只指定自己、输则与其距离视为1。 */
    public static final class ZhuiKongSkill extends BaseGeneralSkill {
        public ZhuiKongSkill() {
            super(455, "惴恐", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_TARGETING, TriggerTiming.DISTANCE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!B2P05Support.aliveOwner(ctx) || o.getHp() >= o.getMaxHp()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGETING || ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                return ctx.getState().getGlobalMark(B2P05Support.key(455) + "win:" + o.getSeatId()) > 0;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P05Support.phaseOf(ctx) == Phase.PREPARE && cur != null
                    && cur.getSeatId() != o.getSeatId() && !cur.getHand().isEmpty()
                    && !o.getHand().isEmpty()
                    && !ctx.getEngine().getSkillEngine().isPindianTargetProhibited(cur)
                    && ctx.getState().getGlobalMark(B2P05Support.key(455)
                    + "tried:" + o.getSeatId() + ":" + cur.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_TARGETING) {
                Card c = ctx.getCard();
                Player cur = ctx.getState().getCurrentPlayer();
                if (c != null && cur != null && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == cur.getSeatId()
                        && ctx.getTarget() != null
                        && ctx.getTarget().getSeatId() != cur.getSeatId()) {
                    ctx.setFlag("prohibitTarget", true);
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                Player cur = ctx.getState().getCurrentPlayer();
                if (cur != null && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == cur.getSeatId()) {
                    ctx.addNumeric("distance", -5);
                }
                return;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (cur == null || cur.isDead() || cur.getHand().isEmpty() || o.getHand().isEmpty()
                    || e.getSkillEngine().isPindianTargetProhibited(cur)
                    || !B2P05Support.confirm(e, o, cur, "b2p5_zhuikong", B2P05Support.anchor(ctx, o))) {
                return;
            }
            ctx.getState().setGlobalMark(B2P05Support.key(455)
                    + "tried:" + o.getSeatId() + ":" + cur.getSeatId(), 1);
            GameEngine.PindianOutcome r = e.runPindian(o, cur, "zhuikong5");
            String mk = B2P05Support.key(455) + (r.winnerSeatId() == o.getSeatId() ? "win:" : "lose:")
                    + o.getSeatId();
            ctx.getState().setGlobalMark(mk, 1);
        }
    }

    /** 456 求援：成杀目标时令另一人交闪或成额外目标。 */
    public static final class QiuYuanSkill extends BaseGeneralSkill {
        public QiuYuanSkill() {
            super(456, "求援", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Card c = ctx.getCard();
            Player cur = ctx.getState().getCurrentPlayer();
            return B2P05Support.aliveOwner(ctx) && c != null && c.isSha()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                    && cur != null && cur.getSeatId() != o.getSeatId()
                    && ctx.getState().getGlobalMark(B2P05Support.key(456) + "done:" + c.getUid()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P05Support.aliveAll(ctx.getState())) {
                if (p.getSeatId() != o.getSeatId() && (cur == null || p.getSeatId() != cur.getSeatId())) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty() || !B2P05Support.confirm(e, o, o, "b2p5_qiuyuan", ctx.getCard())) {
                return;
            }
            ctx.getState().setGlobalMark(B2P05Support.key(456) + "done:" + ctx.getCard().getUid(), 1);
            Player helper = B2P05Support.targetOrChoose(ctx, cands, "b2p5_qy_target", false);
            if (helper == null) {
                return;
            }
            String pick = B2P05Support.opt(e, helper.getSeatId(), "b2p5_qy_opt",
                    List.of("shan", "extra"), B2P05Support.anchor(ctx, helper));
            if ("shan".equals(pick)) {
                for (Card c : new ArrayList<>(helper.getHand())) {
                    if (c.isShan()) {
                        B2P02Support.gainCardFrom(e, o, helper, c, "qiuyuan5_shan");
                        break;
                    }
                }
            } else {
                List<Integer> ts = new ArrayList<>(ctx.getTargetSeatIds());
                ts.add(helper.getSeatId());
                ctx.put("b2TargetSeatOverride", ts);
            }
        }
    }

    /** 750 灭计：出牌阶段限1次将黑锦囊置牌堆顶，令有手牌者弃1锦囊或依次弃2非锦囊。 */
    public static final class MieJiSkill extends BaseGeneralSkill {
        public MieJiSkill() {
            super(750, "灭计", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_mieji5".equals(ctx.getPurpose())
                    && B2P05Support.tryOncePerTurn(ctx.getState(), o, 750)
                    && hasBlackTrick(o)
                    && !B2P05Support.others(ctx.getState(), o, true).isEmpty();
        }

        private boolean hasBlackTrick(Player o) {
            for (Card c : o.getHand()) {
                if (c.isBlack() && c.isTrick() && !c.isDelayedTrick()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            List<Card> tricks = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (c.isBlack() && c.isTrick() && !c.isDelayedTrick()) {
                    tricks.add(c);
                }
            }
            List<Card> mats = B2P05Support.activeMaterials(ctx, tricks, 1, 1, "b2p5_mj_mat");
            if (mats.isEmpty()) {
                return;
            }
            B2P05Support.discard(e, o, mats.get(0), "mieji5_top");
            ctx.getState().getDrawPile().addTop(mats.get(0));
            Player t = B2P05Support.targetOrChoose(ctx, B2P05Support.others(ctx.getState(), o, true),
                    "b2p5_mj_target", true);
            if (t == null) {
                return;
            }
            List<Card> tricksT = new ArrayList<>(), nonTricks = new ArrayList<>();
            for (Card c : t.getHand()) {
                if (c.isTrick()) {
                    tricksT.add(c);
                } else {
                    nonTricks.add(c);
                }
            }
            String pick = B2P05Support.opt(e, t.getSeatId(), "b2p5_mj_opt",
                    List.of("trick", "two"), B2P05Support.anchor(ctx, t));
            if ("trick".equals(pick) && !tricksT.isEmpty()) {
                List<Card> drop = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_mj_drop",
                        tricksT, 1, 1);
                if (!drop.isEmpty()) {
                    B2P05Support.discard(e, t, drop.get(0), "mieji5_drop");
                }
            } else {
                int n = Math.min(2, nonTricks.size());
                List<Card> drop = B2P05Support.chooseAny(e, o.getSeatId(), "b2p5_mj_drop2",
                        nonTricks, n, n);
                for (Card c : drop) {
                    B2P05Support.discard(e, t, c, "mieji5_drop");
                }
            }
        }
    }

    /** 752 焚城：限定技，所有其他角色依次弃至少X牌或受2点火焰伤害（X=上家本次弃牌数+1）。 */
    public static final class FenChengSkill extends BaseGeneralSkill {
        public FenChengSkill() {
            super(752, "焚城", EnumSet.of(SkillTag.LIMITED), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P05Support.aliveOwner(ctx) && B2P05Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_fencheng5".equals(ctx.getPurpose())
                    && !B2P05Support.limitedUsed(ctx.getState(), o.getSeatId(), 752);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P05Support.e(ctx);
            B2P05Support.markLimitedUsed(ctx, o, 752);
            int prevDiscarded = 1;
            int n = ctx.getState().getSeats().size();
            int start = ctx.getState().getSeats().indexOf(o);
            for (int k = 1; k < n; k++) {
                Player t = ctx.getState().getSeats().get(Math.floorMod(start + k, n));
                if (t.isDead()) {
                    continue;
                }
                String pick = B2P05Support.opt(e, t.getSeatId(), "b2p5_fc_opt",
                        List.of("drop", "damage"), B2P05Support.anchor(ctx, t));
                List<Card> field = e.cardsInHandAndEquip(t);
                if ("drop".equals(pick) && field.size() >= prevDiscarded) {
                    List<Card> drop = B2P05Support.chooseAny(e, t.getSeatId(), "b2p5_fc_drop",
                            field, prevDiscarded, prevDiscarded);
                    for (Card c : drop) {
                        B2P05Support.discard(e, t, c, "fencheng5_drop");
                    }
                    prevDiscarded = drop.size() + 1;
                } else {
                    e.dealDamage(t, o, 2, "fire", null);
                    prevDiscarded = 1;
                }
            }
        }
    }
}
