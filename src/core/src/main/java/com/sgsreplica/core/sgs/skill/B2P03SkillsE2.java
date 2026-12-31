package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** B2-P03 技能组 E2（cid 1400–1404 等）：绝策/郡兵/去疾/明策/智迟/辟撰/通博/奇策/智愚。 */
public final class B2P03SkillsE2 {
    private B2P03SkillsE2() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    /** 751 绝策：结束阶段对没有手牌的一名其他角色造成 1 点伤害。 */
    public static final class JueCeSkill extends BaseGeneralSkill {
        public JueCeSkill() {
            super(751, "绝策", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && cur != null
                    && cur.getSeatId() == o.getSeatId() && !emptyHandOthers(ctx, o).isEmpty();
        }

        private List<Player> emptyHandOthers(SkillContext ctx, Player o) {
            List<Player> out = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != o.getSeatId() && p.getHand().isEmpty()) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            List<Player> cands = emptyHandOthers(ctx, o);
            Player t = B2P03Support.targetOrChoose(ctx, cands, "b2p3_juece_t", true);
            if (t != null && B2P02Support.confirm(e(ctx), o, t, "b2p3_juece", anchorCard(ctx, o))) {
                e(ctx).dealDamage(t, o, 1);
            }
        }
    }

    /** 1481 郡兵：结束阶段手牌小于体力者摸1交全部手牌给你，你可交等量牌还之。 */
    public static final class JunBingSkill extends BaseGeneralSkill {
        public JunBingSkill() {
            super(1481, "郡兵", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && cur != null && !cur.isDead()
                    && cur.getHand().size() < cur.getHp();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!B2P02Support.confirm(e, cur, o, "b2p3_junbing_offer", anchorCard(ctx, cur))) {
                return;
            }
            e.drawCards(cur, 1);
            int n = cur.getHand().size();
            if (n > 0) {
                e.giveCards(cur, o, new ArrayList<>(cur.getHand()), "junbing_give");
            }
            int backCap = Math.min(n, o.getHand().size());
            if (backCap > 0 && B2P02Support.confirm(e, o, cur, "b2p3_junbing_back", o.getHand().get(0))) {
                List<Card> back = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_jb_back_cards",
                        new ArrayList<>(o.getHand()), backCap, backCap);
                e.giveCards(o, cur, back, "junbing_back");
            }
        }
    }

    /** 1482 去疾（spell_desc 空文本，Lua Name=去疾/JieQuJi extends QuJi 对齐 270 去疾原文）。 */
    public static final class QuJiSkill extends BaseGeneralSkill {
        public QuJiSkill() {
            super(1482, "去疾", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            int x = B2P03Support.lostHp(o);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_quji".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1482") == 0
                    && x > 0 && e(ctx).cardsInHandAndEquip(o).size() >= x;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int x = B2P03Support.lostHp(o);
            List<Card> pool = e.cardsInHandAndEquip(o);
            List<Card> drop = B2P03Support.activeMaterials(ctx, pool, x, x, "b2p3_qj_drop");
            if (drop.size() < x) {
                return;
            }
            boolean black = false;
            for (Card c : drop) {
                black |= c.isBlack();
                e.discardPlayerCard(o, c, "quji_cost");
            }
            B2P03Support.tryOncePerTurn(ctx.getState(), o, 1482);
            List<Player> wounded = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getHp() < p.getMaxHp()) {
                    wounded.add(p);
                }
            }
            List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_qj_wounded",
                    wounded, Math.min(1, wounded.size()), Math.min(x, wounded.size()), false);
            for (Integer sid : ts) {
                Player t = ctx.getState().getSeatById(sid);
                if (t != null && !t.isDead() && t.getHp() < t.getMaxHp()) {
                    e.recoverHp(t, o, 1, "quji_heal");
                }
            }
            if (black) {
                e.loseHp(o, 1, "quji_black");
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1483 明策：限一次给装备或杀，其选视为杀另一角色（伤人后双方摸1）或双方摸1。 */
    public static final class MingCeSkill extends BaseGeneralSkill {
        public MingCeSkill() {
            super(1483, "明策", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Card> mats(SkillContext ctx, Player o) {
            List<Card> out = new ArrayList<>();
            for (Card c : e(ctx).cardsInHandAndEquip(o)) {
                if (c.isSha() || c.equipSlotOrNull() != null || B2P03Support.isEquipped(o, c)) {
                    out.add(c);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_mingce".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1483") == 0
                    && !mats(ctx, o).isEmpty() && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Card> cand = mats(ctx, o);
            List<Card> pick = B2P03Support.activeMaterials(ctx, cand, 1, 1, "b2p3_mc_mat");
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            Player t = B2P03Support.targetOrChoose(ctx, others, "b2p3_mc_t", false);
            if (pick.isEmpty() || t == null) {
                return;
            }
            if (!B2P02Support.gainCardFrom(e, t, o, pick.get(0), "mingce_give")) {
                return;
            }
            B2P03Support.tryOncePerTurn(ctx.getState(), o, 1483);
            String sel = B2P02Support.opt(e, t.getSeatId(), "b2p3_mc_opt", List.of("strike", "draw"),
                    anchorCard(ctx, t));
            boolean doDraw = true;
            if ("strike".equals(sel)) {
                List<Player> targets = new ArrayList<>();
                for (Player p : ctx.getState().getSeats()) {
                    if (!p.isDead() && p.getSeatId() != t.getSeatId() && p.getSeatId() != o.getSeatId()) {
                        targets.add(p);
                    }
                }
                Player u = B2P03Support.targetOrChoose(ctx, targets, "b2p3_mc_u", true);
                if (u != null) {
                    int hp0 = u.getHp();
                    boolean used = e.playSkillVirtualSha(t, u, "normal", "mingce");
                    doDraw = used && (u.getHp() < hp0 || u.isDead());
                } else {
                    doDraw = false;
                }
            }
            if (doDraw) {
                if (!o.isDead()) {
                    e.drawCards(o, 1);
                }
                if (!t.isDead()) {
                    e.drawCards(t, 1);
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 406 智迟：锁定回合外受伤后，本回合杀与非延时锦囊对你无效（6.4.6 修标签显示不改规则）。 */
    public static final class ZhiChiSkill extends BaseGeneralSkill {
        public ZhiChiSkill() {
            super(406, "智迟", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                Player cur = ctx.getState().getCurrentPlayer();
                return ctx.getDamage() != null && ctx.getDamage().getVictim() != null
                        && ctx.getDamage().getVictim().getSeatId() == o.getSeatId()
                        && cur != null && cur.getSeatId() != o.getSeatId();
            }
            return ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getCard() != null
                    && (ctx.getCard().isSha() || (ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick()))
                    && ctx.getState().getGlobalMark("tm:b2ZcBan:" + o.getSeatId()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                ctx.getState().setGlobalMark("tm:b2ZcBan:" + ownerOf(ctx).getSeatId(), 1);
            } else {
                ctx.setFlag("targetIneffective", true);
            }
        }
    }

    /** 795 辟撰：黑桃牌使用/被指定后可置顶牌为书（至多4），手牌上限+X（书数）。 */
    public static final class PiZhuanSkill extends BaseGeneralSkill {
        public PiZhuanSkill() {
            super(795, "辟撰", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId();
            }
            if (ctx.getCard() == null) {
                return false;
            }
            if (ctx.getCard().getEffectiveSuit() != Suit.SPADE || "play_shan".equals(ctx.getPurpose())) {
                return false;
            }
            if (o.getOutsideCardsForSkill(795).size() >= 4 || e(ctx).peekDrawPileTop(1).isEmpty()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
            }
            return ctx.getTarget() != null && ctx.getTarget().getSeatId() == o.getSeatId()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() != o.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("handLimit", o.getOutsideCardsForSkill(795).size());
                return;
            }
            if (!B2P02Support.confirm(e(ctx), o, o, "b2p3_pizhuan", ctx.getCard())) {
                return;
            }
            Card top = e(ctx).drawTopCardRaw();
            if (top != null) {
                top.clearConvertView();
                o.addOutsideCard(795, top);
                e(ctx).getSkillEngine().notifyCardOutsideChange(o, 795, top, "out", "pizhuan_book");
            }
        }
    }

    /** 1484 通博（Lua JieTongBo 双选项 + 796 基础通博）：摸牌后置换书或4书交给他人，四花色分书。 */
    public static final class TongBoSkill extends BaseGeneralSkill {
        public TongBoSkill() {
            super(1484, "通博", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && ctx.getPhase() == Phase.DRAW && cur != null
                    && cur.getSeatId() == o.getSeatId()
                    && !o.getOutsideCardsForSkill(795).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Card> books = o.getOutsideCardsForSkill(795);
            List<String> opts = new ArrayList<>();
            opts.add("swap");
            if (books.size() >= 4) {
                opts.add("give4");
            }
            String sel = B2P02Support.opt(e, o.getSeatId(), "b2p3_tb_opt", opts, books.get(0));
            if ("swap".equals(sel)) {
                doSwap(ctx, o, e);
            } else {
                giveBooksToOthers(ctx, o, e);
                ctx.setFlag("handled", true);
                return;
            }
            Set<Suit> suits = new HashSet<>();
            for (Card c : o.getOutsideCardsForSkill(795)) {
                suits.add(c.getEffectiveSuit());
            }
            suits.remove(Suit.UNKNOWN);
            if (suits.size() >= 4) {
                giveBooksToOthers(ctx, o, e);
            }
            ctx.setFlag("handled", true);
        }

        private void doSwap(SkillContext ctx, Player o, GameEngine e) {
            List<Card> books = o.getOutsideCardsForSkill(795);
            int maxK = Math.min(books.size(), o.getHand().size());
            if (maxK <= 0) {
                return;
            }
            List<Card> rm = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_tb_rm", books, 1, maxK);
            int k = Math.min(rm.size(), o.getHand().size());
            if (k <= 0) {
                return;
            }
            for (int i = 0; i < k; i++) {
                o.removeOutsideCard(795, rm.get(i));
                e.getSkillEngine().notifyCardOutsideChange(o, 795, rm.get(i), "in", "tongbo_swap_out");
            }
            List<Card> handPick = B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_tb_hand",
                    new ArrayList<>(o.getHand()), k, k);
            for (Card c : handPick) {
                if (o.getHand().remove(c)) {
                    c.clearConvertView();
                    o.addOutsideCard(795, c);
                    e.getSkillEngine().notifyCardOutsideChange(o, 795, c, "out", "tongbo_swap_in");
                }
            }
            for (int i = 0; i < k; i++) {
                o.getHand().add(rm.get(i));
            }
            e.getSkillEngine().notifyCardGained(o, rm.subList(0, k), "tongbo_back");
        }

        private void giveBooksToOthers(SkillContext ctx, Player o, GameEngine e) {
            List<Card> books = o.getOutsideCardsForSkill(795);
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            if (books.isEmpty() || others.isEmpty()) {
                return;
            }
            List<Integer> sids = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_tb_receivers",
                    others, 1, others.size(), false);
            if (sids.isEmpty()) {
                return;
            }
            for (int i = 0; i < books.size(); i++) {
                Card c = books.get(i);
                Player to = ctx.getState().getSeatById(sids.get(i % sids.size()));
                if (to == null || to.isDead()) {
                    continue;
                }
                if (o.removeOutsideCard(795, c)) {
                    c.clearConvertView();
                    to.getHand().add(c);
                    e.getSkillEngine().notifyCardOutsideChange(o, 795, c, "in", "tongbo_give_out");
                    e.getSkillEngine().notifyCardGained(to, List.of(c), "tongbo_give", o);
                }
            }
        }
    }

    /** 423 奇策：限一次所有手牌当任意普通锦囊（支持智愚下回合次数加成）。 */
    public static final class QiCeSkill extends BaseGeneralSkill {
        public QiCeSkill() {
            super(423, "奇策", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.TURN_START);
        }

        private int maxUses(SkillContext ctx, Player o) {
            return 1 + ctx.getState().getGlobalMark("tm:b2QcBonus:" + o.getSeatId());
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                Player cur = ctx.getState().getCurrentPlayer();
                return cur != null && cur.getSeatId() == o.getSeatId()
                        && ctx.getState().getGlobalMark("b2p3:qcNextBonus:" + o.getSeatId()) > 0;
            }
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_qice".equals(ctx.getPurpose())
                    && !o.getHand().isEmpty()
                    && ctx.getState().getGlobalMark("tm:b2QcUsed:" + o.getSeatId()) < maxUses(ctx, o);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                int bonus = ctx.getState().getGlobalMark("b2p3:qcNextBonus:" + o.getSeatId());
                ctx.getState().removeGlobalMark("b2p3:qcNextBonus:" + o.getSeatId());
                ctx.getState().addGlobalMark("tm:b2QcBonus:" + o.getSeatId(), bonus);
                return;
            }
            List<Card> mats = new ArrayList<>(o.getHand());
            String kind = B2P02Support.opt(e, o.getSeatId(), "b2p3_qc_kind",
                    List.of("wuzhong", "guohe", "juedou", "shunshou", "wanjian", "nanman"), mats.get(0));
            int sp;
            String name;
            List<Integer> targets = new ArrayList<>();
            switch (kind) {
                case "guohe" -> { sp = Card.SPELL_GUOHE; name = "过河拆桥"; }
                case "juedou" -> { sp = Card.SPELL_JUEDOU; name = "决斗"; }
                case "shunshou" -> { sp = Card.SPELL_SHUNSHOU; name = "顺手牵羊"; }
                case "wanjian" -> { sp = Card.SPELL_WANJIAN; name = "万箭齐发"; }
                case "nanman" -> { sp = Card.SPELL_NANMAN; name = "南蛮入侵"; }
                default -> { sp = Card.SPELL_WUZHONG; name = "无中生有"; }
            }
            if (sp == Card.SPELL_WUZHONG) {
                targets.add(o.getSeatId());
            } else if (sp == Card.SPELL_WANJIAN || sp == Card.SPELL_NANMAN) {
                for (Player p : ctx.getState().getSeats()) {
                    if (!p.isDead() && p.getSeatId() != o.getSeatId()) {
                        targets.add(p.getSeatId());
                    }
                }
            } else {
                List<Player> cands = new ArrayList<>();
                for (Player p : ctx.getState().getSeats()) {
                    if (!p.isDead() && p.getSeatId() != o.getSeatId()
                            && (sp != Card.SPELL_SHUNSHOU
                                    || com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(
                                            ctx.getState(), o, p) <= 1)) {
                        cands.add(p);
                    }
                }
                Player t = B2P03Support.targetOrChoose(ctx, cands, "b2p3_qc_target", true);
                if (t != null) {
                    targets.add(t.getSeatId());
                } else if (sp == Card.SPELL_SHUNSHOU) {
                    sp = Card.SPELL_WUZHONG;
                    name = "无中生有";
                    targets.add(o.getSeatId());
                } else {
                    return;
                }
            }
            if (e.playSkillMaterialsCard(o, mats, sp, name, "normal", targets, "qice")) {
                ctx.getState().addGlobalMark("tm:b2QcUsed:" + o.getSeatId(), 1);
                ctx.setFlag("handled", true);
            }
        }
    }

    /** 1485 智愚：受伤后摸1展示手牌且来源弃1手牌；颜色均同你得其弃牌且下回合奇策次数+1。 */
    public static final class ZhiYuSkill extends BaseGeneralSkill {
        public ZhiYuSkill() {
            super(1485, "智愚", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return aliveOwner(ctx) && d != null && d.getVictim() != null
                    && d.getVictim().getSeatId() == o.getSeatId() && d.getSource() != null
                    && !d.getSource().isDead();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            Player src = ctx.getDamage().getSource();
            if (!B2P02Support.confirm(e, o, src, "b2p3_zhiyu", anchorCard(ctx, o))) {
                return;
            }
            e.drawCards(o, 1);
            e(ctx).getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                    com.sgsreplica.core.sgs.event.EventType.CARD_PLAY, o.getSeatId(), src.getSeatId(),
                    o.getHand().isEmpty() ? null : o.getHand().get(0), o.getHand().size(),
                    Map.of("skill", "zhiyu_show")));
            List<Card> one = src.getHand().isEmpty() ? List.of()
                    : B2P02Support.chooseAnyCards(e, src.getSeatId(), "b2p3_zy_drop",
                            new ArrayList<>(src.getHand()), 1, 1);
            if (one.isEmpty()) {
                return;
            }
            Card dropped = one.get(0);
            if (!e.discardPlayerCard(src, dropped, "zhiyu_source_discard")) {
                return;
            }
            List<Card> hand = o.getHand();
            boolean allRed = !hand.isEmpty() && hand.stream().allMatch(Card::isRed);
            boolean allBlack = !hand.isEmpty() && hand.stream().allMatch(Card::isBlack);
            if (allRed || allBlack) {
                if (ctx.getState().getDiscardPile().remove(dropped)) {
                    dropped.clearConvertView();
                    o.getHand().add(dropped);
                    e.getSkillEngine().notifyCardGained(o, List.of(dropped), "zhiyu_gain", src);
                }
                ctx.getState().addGlobalMark("b2p3:qcNextBonus:" + o.getSeatId(), 1);
            }
        }
    }
}
