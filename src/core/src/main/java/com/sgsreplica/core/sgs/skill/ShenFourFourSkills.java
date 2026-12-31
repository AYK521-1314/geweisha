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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** B1-3b 第四组神武技能：223 神钟会、224 神孙权、226 神曹丕及派生 511 立世。 */
final class ShenFourFourSkills {
    private ShenFourFourSkills() {
    }

    private static int kindCode(Card c) {
        String k = YinLeiSupport.cardKind(c);
        return YinLeiSupport.KIND_BASIC.equals(k) ? 1 : YinLeiSupport.KIND_TRICK.equals(k) ? 2 : 3;
    }

    /** 508 凛界：每轮开始给无凛角色 1 伤并加凛；有凛他人受伤随机弃手牌，弃空则再伤并移凛。 */
    static final class LinJieSkill extends AbstractShenSkill {
        LinJieSkill() {
            super(ShenFourSkillIds.LIN_JIE, "凛界", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.TURN_START, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return ctx.getState().getGlobalMark("ljLastRound") != ctx.getState().getRound()
                        && !linTargets(ctx.getState(), ctx.getOwnerSeatId()).isEmpty();
            }
            Player v = ctx.getDamage() != null ? ctx.getDamage().getVictim() : null;
            return v != null && v.getSeatId() != ctx.getOwnerSeatId()
                    && v.getMark(ShenFourSupport.MARK_LIN) > 0 && !v.getHand().isEmpty()
                    && !ctx.getState().isGameOver();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                ctx.getState().setGlobalMark("ljLastRound", ctx.getState().getRound());
                if (!yes(e, ctx, "linjie", owner, null)) {
                    return;
                }
                List<Player> cands = linTargets(ctx.getState(), owner.getSeatId());
                List<Integer> picked = seats(e, ctx, "sn_seat:linjie", cands, 1, 1);
                Player t = picked.isEmpty() ? cands.get(0) : ctx.getState().getSeatById(picked.get(0));
                if (t != null && !t.isDead()) {
                    e.dealDamage(t, owner, 1, "normal", null);
                    if (!t.isDead()) {
                        t.addMark(ShenFourSupport.MARK_LIN, 1);
                    }
                }
                return;
            }
            Player v = ctx.getDamage().getVictim();
            ShenFourSupport.randomDiscardOne(e, v, "linjie");
            if (v.getHand().isEmpty() && v.getMark(ShenFourSupport.MARK_LIN) > 0) {
                v.setMark(ShenFourSupport.MARK_LIN, 0);
                if (!v.isDead()) {
                    e.dealDamage(v, owner, 1, "normal", null);
                }
            }
        }

        private static List<Player> linTargets(GameState st, int ownerSeat) {
            List<Player> out = new ArrayList<>();
            for (Player p : st.getSeats()) {
                if (!p.isDead() && p.getSeatId() != ownerSeat
                        && p.getMark(ShenFourSupport.MARK_LIN) == 0) {
                    out.add(p);
                }
            }
            return out;
        }
    }

    /** 509 独仗：每回合一次黑色牌唯一目标交互摸 1 加凛，手牌上限 +凛数。 */
    static final class DuZhangSkill extends AbstractShenSkill {
        DuZhangSkill() {
            super(ShenFourSkillIds.DU_ZHANG, "独仗", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "hand_limit".equals(ctx.getPurpose()) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId()
                        && owner.getMark(ShenFourSupport.MARK_LIN) > 0;
            }
            return ctx.getCard() != null && ctx.getCard().isBlack()
                    && ctx.getTarget() != null && ctx.getTargetSeatIds().size() <= 1
                    && ((ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId())
                    || ctx.getTarget().getSeatId() == owner.getSeatId())
                    && ctx.getState().getGlobalMark("tm:dzUsed:" + owner.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.addNumeric("handLimit", owner.getMark(ShenFourSupport.MARK_LIN));
                return;
            }
            ctx.getState().setGlobalMark("tm:dzUsed:" + owner.getSeatId(), 1);
            ctx.getEngine().drawCards(owner, 1);
            owner.addMark(ShenFourSupport.MARK_LIN, 1);
        }
    }

    /** 510 降祸：觉醒技全场受过伤害后收全部凛、摸等量、加 1 上限、失凛界获立世。 */
    static final class JiangHuoSkill extends AbstractShenSkill {
        JiangHuoSkill() {
            super(ShenFourSkillIds.JIANG_HUO, "降祸", EnumSet.of(SkillTag.AWAKENING), 10,
                    TriggerTiming.TURN_START, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getDamage() != null && ctx.getDamage().getVictim() != null;
            }
            if (awakened(ctx)) {
                return false;
            }
            boolean any = false;
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    any = true;
                    if (ctx.getState().getGlobalMark("jhDmg:" + p.getSeatId()) == 0) {
                        return false;
                    }
                }
            }
            return any;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                st.setGlobalMark("jhDmg:" + ctx.getDamage().getVictim().getSeatId(), 1);
                return;
            }
            markAwakened(ctx);
            int total = 0;
            for (Player p : st.getSeats()) {
                total += p.getMark(ShenFourSupport.MARK_LIN);
                p.setMark(ShenFourSupport.MARK_LIN, 0);
            }
            owner.addMark(ShenFourSupport.MARK_LIN, total);
            if (total > 0) {
                e.drawCards(owner, total);
            }
            e.modifyMaxHp(owner, 1, "jianghuo");
            e.getSkillEngine().removeGeneralSkill(owner.getSeatId(), ShenFourSkillIds.LIN_JIE);
            e.getSkillEngine().grantGeneralSkill(owner.getSeatId(), ShenFourSkillIds.LI_SHI_DERIVED);
        }
    }

    /** 511 立世（降祸派生）：结束阶段无凛受雷伤，否则失凛选等量选项令他人执行。 */
    static final class LiShiSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private java.util.function.Predicate<SkillBinding> vetoRule;

        LiShiSkill() {
            super(ShenFourSkillIds.LI_SHI_DERIVED, "立世", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.TURN_END, TriggerTiming.CARD_USE_DECLARED,
                    TriggerTiming.CARD_LOST, TriggerTiming.PHASE_END);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            vetoRule = b -> b.getSkill().tags() != null
                    && !b.getSkill().tags().contains(SkillTag.LOCKED)
                    && engine.gameEngine().getState() != null
                    && engine.gameEngine().getState().getGlobalMark("lshiNl:" + b.getOwnerSeatId()) > 0;
            engine.addSkillVetoRule(vetoRule);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (vetoRule != null) {
                engine.removeSkillVetoRule(vetoRule);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case PHASE_START -> {
                    if (isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.END) {
                        return true;
                    }
                    return ctx.getPhase() == Phase.JUDGE && ctx.getActor() != null
                            && ctx.getState().getGlobalMark("lshiJdgN:" + ctx.getActor().getSeatId()) > 0;
                }
                case TURN_END -> {
                    return ctx.getActor() != null && hasLshiTemp(ctx.getState(), ctx.getActor().getSeatId());
                }
                case PHASE_END -> {
                    return ctx.getPhase() == Phase.DRAW && ctx.getActor() != null
                            && ctx.getState().getGlobalMark("lshiDr:" + ctx.getActor().getSeatId()) > 0;
                }
                case CARD_USE_DECLARED -> {
                    return ctx.getActor() != null
                            && ctx.getState().getGlobalMark("lshiPlayLim:" + ctx.getActor().getSeatId()) > 0
                            && ctx.getCard() != null;
                }
                case CARD_LOST -> {
                    return ctx.getActor() != null && !ctx.getCards().isEmpty()
                            && ctx.getState().getGlobalMark("lshiDc:" + ctx.getActor().getSeatId()) > 0
                            && ctx.getPurpose() != null && ctx.getPurpose().contains("discard");
                }
                default -> {
                    return false;
                }
            }
        }

        private static boolean hasLshiTemp(GameState st, int seat) {
            if (st.getGlobalMark("lshiNl:" + seat) > 0 || st.getGlobalMark("lshiPlayLim:" + seat) > 0) {
                return true;
            }
            for (String k : st.getGlobalMarks().keySet()) {
                if (k.startsWith("lshiKind:" + seat + ":")) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            switch (ctx.getTiming()) {
                case PHASE_START -> {
                    if (ctx.getPhase() == Phase.END) {
                        applyLishiEnd(ctx, e, st, owner);
                    } else {
                        runLiShiJudges(e, st, ctx.getActor());
                    }
                }
                case TURN_END -> {
                    int seat = ctx.getActor().getSeatId();
                    st.setGlobalMark("lshiNl:" + seat, 0);
                    st.setGlobalMark("lshiPlayLim:" + seat, 0);
                    ShenFourSupport.clearGlobalPrefix(st, "lshiKind:" + seat + ":");
                }
                case PHASE_END -> applyLishiDrawEnd(e, st, ctx.getActor());
                case CARD_USE_DECLARED -> st.setGlobalMark("lshiKind:" + ctx.getActor().getSeatId()
                        + ":" + kindCode(ctx.getCard()), 1);
                case CARD_LOST -> {
                    for (Card c : ctx.getCards()) {
                        if (ShenFourSupport.inDiscardPile(st, c) && !owner.isDead()) {
                            ShenFourSupport.gainCardFromDiscard(e, owner, c, "lshi_gain");
                        }
                    }
                }
                default -> {
                }
            }
        }

        private void applyLishiEnd(SkillContext ctx, GameEngine e, GameState st, Player owner) {
            int lin = owner.getMark(ShenFourSupport.MARK_LIN);
            if (lin <= 0) {
                e.dealDamage(owner, null, 1, "thunder", null);
                return;
            }
            int maxK = Math.min(5, lin);
            List<String> nOpts = new ArrayList<>();
            for (int i = 1; i <= maxK; i++) {
                nOpts.add(String.valueOf(i));
            }
            int k = 1;
            try {
                k = Math.max(1, Math.min(maxK, Integer.parseInt(opt(e, ctx, "sn_opt:lshi_n", nOpts, null))));
            } catch (NumberFormatException ignored) {
                k = 1;
            }
            owner.addMark(ShenFourSupport.MARK_LIN, -k);
            List<String> effPool = new ArrayList<>(List.of("1", "2", "3", "4", "5"));
            for (int i = 0; i < k && !effPool.isEmpty(); i++) {
                String pick = opt(e, ctx, "sn_opt:lshi_opt", effPool, null);
                effPool.remove(pick);
                applyOptionToOthers(e, st, owner, Integer.parseInt(pick));
            }
        }

        private static void applyOptionToOthers(GameEngine e, GameState st, Player owner, int idx) {
            for (Player t : othersAlive(st, owner)) {
                int seat = t.getSeatId();
                switch (idx) {
                    case 1 -> st.setGlobalMark("lshiNl:" + seat, 1);
                    case 2 -> st.setGlobalMark("lshiJdgN:" + seat, 2);
                    case 3 -> st.setGlobalMark("lshiDr:" + seat, 1);
                    case 4 -> st.setGlobalMark("lshiPlayLim:" + seat, 1);
                    case 5 -> st.setGlobalMark("lshiDc:" + seat, 1);
                    default -> {
                    }
                }
            }
        }

        private static void runLiShiJudges(GameEngine e, GameState st, Player target) {
            if (target == null || target.isDead()) {
                return;
            }
            st.setGlobalMark("lshiJdgN:" + target.getSeatId(), 0);
            int[] okCount = {0};
            for (int i = 0; i < 2; i++) {
                var r = e.runSkillJudge(target, e.newVirtualCardMeta(11, "闪电"), "lshi_judge",
                        (flip, o) -> flip != null && (flip.getSpellId() == 15 || flip.getSpellId() == 84
                                || flip.getSpellId() == 11));
                if (r != null && r.success()) {
                    okCount[0]++;
                }
            }
            st.addGlobalMark("lshiJdgDone", 1);
            ShenSkillSupport.publishSkillEffect(e, target.getSeatId(), "lshi_judge_done", okCount[0],
                    Map.of());
        }

        private static void applyLishiDrawEnd(GameEngine e, GameState st, Player target) {
            if (target == null) {
                return;
            }
            st.setGlobalMark("lshiDr:" + target.getSeatId(), 0);
            List<Card> hand = new ArrayList<>(target.getHand());
            if (hand.size() < 2) {
                return;
            }
            boolean allRed = true, allBlack = true;
            for (Card c : hand) {
                allRed = allRed && c.isRed();
                allBlack = allBlack && c.isBlack();
            }
            if (allRed || allBlack) {
                for (Card c : hand) {
                    e.discardPlayerCard(target, c, "lshi_draw");
                }
            }
        }
    }

    /** 3764 沧溟：开局/激潮置溟按颜色摸牌；受伤后或回合开始收回自己武将牌上的溟。 */
    static final class CangMingSkill extends AbstractShenSkill {
        CangMingSkill() {
            super(ShenFourSkillIds.CANG_MING, "沧溟", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.TURN_START, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case GAME_START -> {
                    for (Player p : ctx.getState().getSeats()) {
                        if (!p.isDead() && !p.getHand().isEmpty()) {
                            return true;
                        }
                    }
                    return false;
                }
                case TURN_START -> {
                    return ctx.getActor() != null
                            && !ctx.getActor().getOutsideCardsForSkill(ShenFourSupport.GROUP_MING).isEmpty();
                }
                case DAMAGE_AFTER -> {
                    Player v = ctx.getDamage() != null ? ctx.getDamage().getVictim() : null;
                    return v != null
                            && !v.getOutsideCardsForSkill(ShenFourSupport.GROUP_MING).isEmpty();
                }
                default -> {
                    return false;
                }
            }
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = owner(ctx);
            switch (ctx.getTiming()) {
                case GAME_START -> {
                    for (Player p : ctx.getState().getSeats()) {
                        if (!p.isDead() && !p.getHand().isEmpty()) {
                            putBatchIntoMing(e, owner, p, new ArrayList<>(p.getHand()));
                        }
                    }
                }
                case TURN_START -> returnMingToHand(e, ctx.getActor());
                case DAMAGE_AFTER -> {
                    if (ctx.getDamage() != null) {
                        returnMingToHand(e, ctx.getDamage().getVictim());
                    }
                }
                default -> {
                }
            }
        }

        static void putBatchIntoMing(GameEngine e, Player owner, Player holder, List<Card> cards) {
            if (cards == null || cards.isEmpty() || holder == null) {
                return;
            }
            boolean red = false, black = false;
            int placed = 0;
            for (Card c : new ArrayList<>(cards)) {
                if (c == null) {
                    continue;
                }
                if (c.isRed()) {
                    red = true;
                } else if (c.isBlack()) {
                    black = true;
                }
                if (e.putCardOutside(holder, ShenFourSupport.GROUP_MING, c, "ming_in")) {
                    placed++;
                }
            }
            int colors = (red ? 1 : 0) + (black ? 1 : 0);
            if (placed > 0 && colors == 0) {
                colors = 1;
            }
            if (colors > 0 && owner != null && !owner.isDead()) {
                e.drawCards(owner, colors);
            }
        }

        static void returnMingToHand(GameEngine e, Player holder) {
            if (holder == null || holder.isDead()) {
                return;
            }
            List<Card> mine = holder.getOutsideCardsForSkill(ShenFourSupport.GROUP_MING);
            for (Card c : mine) {
                e.takeCardFromOutside(holder, ShenFourSupport.GROUP_MING, c, "ming_return");
            }
        }
    }

    /** 3765 筹汐：将一张牌当溟中基本/普通锦囊使用（每牌名每回合一次，无距离次数限制）。 */
    static final class ChouXiSkill extends AbstractShenSkill {
        ChouXiSkill() {
            super(ShenFourSkillIds.CHOU_XI, "筹汐", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return ctx.getCard() != null && "chouxi".equals(ctx.getCard().getConvertSkill());
            }
            return isOwnerPlayStage(ctx, owner) && "sn_chou_xi".equals(ctx.getPurpose())
                    && !owner.getHand().isEmpty() && !availableTargets(ctx).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("unlimitedSha", true);
                ctx.setFlag("shaDistanceUnlimited", true);
                ctx.setFlag("unlimitedTrickDistance", true);
                return;
            }
            List<Card> avail = availableTargets(ctx);
            List<Card> namePick = cards(e, ctx, "sn_chouxi_name", avail, 1, 1);
            if (namePick.isEmpty()) {
                return;
            }
            Card targetMeta = namePick.get(0);
            int targetSpell = targetMeta.getSpellId();
            List<Card> mats = cards(e, ctx, "sn_chouxi_mat", new ArrayList<>(owner.getHand()), 1, 1);
            if (mats.isEmpty()) {
                return;
            }
            List<Integer> tSeats = resolvePlayTargets(e, ctx, owner, targetSpell);
            ConversionRule rule = new ConversionRule(ShenFourSkillIds.CHOU_XI, "chouxi",
                    owner.getSeatId(), targetSpell, targetMeta.getName(), "normal", true, null, null, 1);
            boolean ok = e.playCustomConvertedCard(owner, mats.get(0), rule, tSeats);
            if (ok) {
                ctx.getState().setGlobalMark("tm:cxNm:" + owner.getSeatId() + ":" + targetSpell, 1);
            }
            ctx.setFlag("handled", ok);
        }

        private List<Integer> resolvePlayTargets(GameEngine e, SkillContext ctx, Player owner, int spell) {
            if (spell == Card.SPELL_TAO || spell == Card.SPELL_WUZHONG || spell == Card.SPELL_TAOYUAN) {
                return spell == Card.SPELL_TAO ? List.of(owner.getSeatId()) : List.of();
            }
            if (spell == Card.SPELL_NANMAN || spell == Card.SPELL_WANJIAN || spell == Card.SPELL_WUGU) {
                return List.of();
            }
            List<Integer> picked = seats(e, ctx, "sn_seat:chouxi", othersAlive(ctx.getState(), owner), 1, 1);
            return picked;
        }

        private List<Card> availableTargets(SkillContext ctx) {
            List<Card> out = new ArrayList<>();
            Set<Integer> seenSpells = new HashSet<>();
            Player owner = owner(ctx);
            for (Player p : ctx.getState().getSeats()) {
                for (Card c : p.getOutsideCardsForSkill(ShenFourSupport.GROUP_MING)) {
                    if (!ShenFourSupport.isBasicOrNormalTrick(c)) {
                        continue;
                    }
                    int sp = c.getSpellId();
                    if (ctx.getState().getGlobalMark("tm:cxNm:" + owner.getSeatId() + ":" + sp) > 0
                            || !seenSpells.add(sp)) {
                        continue;
                    }
                    out.add(ctx.getEngine().newVirtualCardMeta(sp, c.getName()));
                }
            }
            return out;
        }
    }

    /** 3766 激潮：选项 1 一半手牌与装备入溟；选项 2 全场他人全牌入溟并锁选项至累计 3 点伤害。 */
    static final class JiChaoSkill extends AbstractShenSkill {
        JiChaoSkill() {
            super(ShenFourSkillIds.JI_CHAO, "激潮", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                        && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                        && owner.getMark("jcAllLock") > 0;
            }
            return isOwnerPlayStage(ctx, owner) && "sn_ji_chao".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("tm:jcUsed:" + owner.getSeatId()) == 0
                    && !targetsWithCards(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                int acc = owner.addMark("jcDmgAcc", ctx.getDamage().getAmount());
                if (acc >= 3) {
                    owner.setMark("jcAllLock", 0);
                    owner.setMark("jcDmgAcc", 0);
                }
                return;
            }
            List<String> opts = new ArrayList<>();
            if (owner.getMark("jcAllLock") == 0) {
                opts.add("all");
            }
            opts.add("one");
            String pick = opt(e, ctx, "sn_opt:jichao", opts, null);
            st.setGlobalMark("tm:jcUsed:" + owner.getSeatId(), 1);
            if ("all".equals(pick) && owner.getMark("jcAllLock") == 0) {
                for (Player t : targetsWithCards(st, owner)) {
                    List<Card> all = new ArrayList<>(t.getHand());
                    for (EquipSlot es : EquipSlot.values()) {
                        t.getEquipment(es).ifPresent(eq -> all.add(eq.getCard()));
                    }
                    CangMingSkill.putBatchIntoMing(e, owner, t, all);
                }
                owner.setMark("jcAllLock", 1);
                owner.setMark("jcDmgAcc", 0);
            } else {
                List<Player> cands = targetsWithCards(st, owner);
                List<Integer> picked = seats(e, ctx, "sn_seat:jichao", cands, 1, 1);
                Player t = picked.isEmpty() ? cands.get(0) : st.getSeatById(picked.get(0));
                if (t != null && !t.isDead()) {
                    List<Card> chosen = pickHalfHandAndEquip(e, t);
                    CangMingSkill.putBatchIntoMing(e, owner, t, chosen);
                }
            }
            ctx.setFlag("handled", true);
        }

        private static List<Player> targetsWithCards(GameState st, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : othersAlive(st, owner)) {
                boolean hasEq = false;
                for (EquipSlot es : EquipSlot.values()) {
                    if (p.getEquipment(es).isPresent()) {
                        hasEq = true;
                        break;
                    }
                }
                if (!p.getHand().isEmpty() || hasEq) {
                    out.add(p);
                }
            }
            return out;
        }

        static List<Card> pickHalfHandAndEquip(GameEngine e, Player t) {
            List<Card> hand = new ArrayList<>(t.getHand());
            List<Card> out = pickRandomN(e, hand, (hand.size() + 1) / 2);
            List<Card> eqs = new ArrayList<>();
            for (EquipSlot es : EquipSlot.values()) {
                t.getEquipment(es).ifPresent(eq -> eqs.add(eq.getCard()));
            }
            out.addAll(pickRandomN(e, eqs, (eqs.size() + 1) / 2));
            return out;
        }

        private static List<Card> pickRandomN(GameEngine e, List<Card> src, int n) {
            List<Card> pool = new ArrayList<>(src);
            List<Card> out = new ArrayList<>();
            for (int i = 0; i < n && !pool.isEmpty(); i++) {
                int idx = Math.floorMod(e.nextRandomInt(pool.size()), pool.size());
                out.add(pool.remove(idx));
            }
            return out;
        }
    }

    /** 3864 阴鸷：摸 X 并令目标非锁定技失效至其回合开始，限本回合获得牌，受伤源可解除。 */
    static final class YinZhiSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private java.util.function.Predicate<SkillBinding> vetoRule;

        YinZhiSkill() {
            super(ShenFourSkillIds.YIN_ZHI, "阴鸷", EnumSet.of(SkillTag.TRIGGERED, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.TURN_START, TriggerTiming.TURN_END,
                    TriggerTiming.CARD_GAINED, TriggerTiming.CARD_USE_DECLARED, TriggerTiming.CARD_TO_DISCARD,
                    TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            vetoRule = b -> b.getSkill().tags() != null
                    && !b.getSkill().tags().contains(SkillTag.LOCKED)
                    && engine.gameEngine().getState() != null
                    && engine.gameEngine().getState().getGlobalMark("yzNlVoid:" + b.getOwnerSeatId()) > 0;
            engine.addSkillVetoRule(vetoRule);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (vetoRule != null) {
                engine.removeSkillVetoRule(vetoRule);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case ACTIVE_SKILL -> {
                    return isOwnerPlayStage(ctx, owner) && "sn_yin_zhi".equals(ctx.getPurpose())
                            && ctx.getState().getGlobalMark("tm:yzUsed:" + owner.getSeatId()) == 0
                            && !othersAlive(ctx.getState(), owner).isEmpty();
                }
                case TURN_START -> {
                    return ctx.getActor() != null
                            && (ctx.getState().getGlobalMark("yzNlVoid:" + ctx.getActor().getSeatId()) > 0
                            || ctx.getState().getGlobalMark("yzActive:" + ctx.getActor().getSeatId()) > 0);
                }
                case TURN_END -> {
                    return ctx.getActor() != null
                            && ctx.getState().getGlobalMark("yzOnlyGain:" + ctx.getActor().getSeatId()) > 0;
                }
                case CARD_GAINED -> {
                    return ctx.getActor() != null && !ctx.getCards().isEmpty()
                            && ctx.getState().getGlobalMark("yzOnlyGain:" + ctx.getActor().getSeatId()) > 0;
                }
                case CARD_USE_DECLARED -> {
                    return ctx.getActor() != null
                            && ctx.getState().getGlobalMark("yzActive:" + ctx.getActor().getSeatId()) > 0
                            && ctx.getCard() != null && ctx.getOwnerSeatId() != ctx.getActor().getSeatId();
                }
                case CARD_TO_DISCARD -> {
                    return ctx.getActor() != null && "respond_shan".equals(ctx.getPurpose())
                            && ctx.getState().getGlobalMark("yzActive:" + ctx.getActor().getSeatId()) > 0;
                }
                case DAMAGE_AFTER -> {
                    Player src = ctx.getDamage() != null ? ctx.getDamage().getSource() : null;
                    return ctx.getDamage() != null && ctx.getDamage().getVictim() != null
                            && ctx.getDamage().getVictim().getSeatId() == owner.getSeatId()
                            && src != null && src.getSeatId() != owner.getSeatId()
                            && ctx.getState().getGlobalMark("yzActive:" + src.getSeatId()) > 0;
                }
                default -> {
                    return false;
                }
            }
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            switch (ctx.getTiming()) {
                case ACTIVE_SKILL -> {
                    List<Integer> picked = seats(e, ctx, "sn_seat:yinzh", othersAlive(st, owner), 1, 1);
                    if (picked.isEmpty()) {
                        return;
                    }
                    Player target = st.getSeatById(picked.get(0));
                    if (target == null || target.isDead()) {
                        return;
                    }
                    st.setGlobalMark("tm:yzUsed:" + owner.getSeatId(), 1);
                    int cnt = st.addGlobalMark("yzCnt:" + target.getSeatId(), 1);
                    int x = Math.min(3, cnt);
                    st.setGlobalMark("yzXCur:" + target.getSeatId(), x);
                    st.setGlobalMark("yzOwnerOf:" + target.getSeatId(), owner.getSeatId());
                    st.setGlobalMark("yzNlVoid:" + target.getSeatId(), 1);
                    st.setGlobalMark("yzActive:" + target.getSeatId(), 1);
                    e.drawCards(owner, x);
                    ctx.setFlag("handled", true);
                }
                case TURN_START -> {
                    int seat = ctx.getActor().getSeatId();
                    st.setGlobalMark("yzNlVoid:" + seat, 0);
                    if (st.getGlobalMark("yzActive:" + seat) > 0) {
                        ShenFourSupport.clearGlobalPrefix(st, "yzOkCard:" + seat + ":");
                        st.setGlobalMark("yzOnlyGain:" + seat, 1);
                    }
                }
                case TURN_END -> st.setGlobalMark("yzOnlyGain:" + ctx.getActor().getSeatId(), 0);
                case CARD_GAINED -> {
                    int seat = ctx.getActor().getSeatId();
                    for (Card c : ctx.getCards()) {
                        st.setGlobalMark("yzOkCard:" + seat + ":" + c.getUid(), 1);
                    }
                }
                case CARD_USE_DECLARED, CARD_TO_DISCARD -> {
                    int tSeat = ctx.getActor().getSeatId();
                    int ownerSeat = st.getGlobalMark("yzOwnerOf:" + tSeat);
                    Player yzOwner = st.getSeatById(ownerSeat);
                    int x = st.getGlobalMark("yzXCur:" + tSeat);
                    if (yzOwner != null && !yzOwner.isDead() && ownerSeat != tSeat && x > 0
                            && ctx.getState().getGlobalMark("tm:yzDrawUid" + ctx.getCard().getUid()) == 0) {
                        st.setGlobalMark("tm:yzDrawUid" + ctx.getCard().getUid(), 1);
                        e.drawCards(yzOwner, x);
                    }
                }
                case DAMAGE_AFTER -> {
                    Player src = ctx.getDamage().getSource();
                    st.setGlobalMark("yzActive:" + src.getSeatId(), 0);
                    st.setGlobalMark("yzOnlyGain:" + src.getSeatId(), 0);
                }
                default -> {
                }
            }
        }
    }

    /** 3865 刻名：受伤后触发伤害来源此时机技能（无则随机曹姓技能）；造伤后跟踪下次摸/用牌。 */
    static final class KeMingSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private static final List<Integer> CAO_SKILL_CANDIDATES = List.of(43, 42, 106, 105, 310);
        private SkillEngine.SkillFireListener listener;
        private final Map<Integer, List<Integer>> handBefore = new HashMap<>();

        KeMingSkill() {
            super(ShenFourSkillIds.KE_MING, "刻名", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            listener = new SkillEngine.SkillFireListener() {
                @Override
                public void beforeSkill(SkillBinding binding, SkillContext ctx) {
                    if (engine.gameEngine().getSkillEngine().isReplayInProgress()
                            || binding.getSkill().skillId() == ShenFourSkillIds.KE_MING) {
                        return;
                    }
                    int seat = binding.getOwnerSeatId();
                    Phase ph = ctx.getState().getPhase();
                    if (ph != Phase.PREPARE && ph != Phase.END && ph != Phase.PLAY) {
                        return;
                    }
                    if (ctx.getState().getGlobalMark("kmPend:" + seat) > 0
                            && !handBefore.containsKey(seat)) {
                        List<Integer> uids = new ArrayList<>();
                        Player p = ctx.getState().getSeatById(seat);
                        if (p != null) {
                            for (Card c : p.getHand()) {
                                uids.add(c.getUid());
                            }
                        }
                        handBefore.put(seat, uids);
                    }
                }

                @Override
                public void afterSkill(SkillBinding binding, SkillContext ctx) {
                    int seat = binding.getOwnerSeatId();
                    List<Integer> before = handBefore.remove(seat);
                    if (before == null || binding.getSkill().skillId() == ShenFourSkillIds.KE_MING) {
                        return;
                    }
                    GameState st = ctx.getState();
                    if (st.getGlobalMark("kmPend:" + seat) == 0) {
                        return;
                    }
                    st.setGlobalMark("kmPend:" + seat, 0);
                    Player actor = st.getSeatById(seat);
                    Player me = st.getSeatById(ownerSeatId);
                    if (actor == null || me == null || me.isDead()) {
                        return;
                    }
                    List<String> newNames = new ArrayList<>();
                    for (Card c : actor.getHand()) {
                        if (!before.contains(c.getUid())) {
                            newNames.add(c.getName());
                        }
                    }
                    if (newNames.isEmpty()) {
                        return;
                    }
                    int want = Math.min(5, newNames.size());
                    List<Card> chosen = new ArrayList<>();
                    for (String name : newNames) {
                        if (chosen.size() >= want) {
                            break;
                        }
                        for (Card c : st.getDrawPile().snapshot()) {
                            if (name.equals(c.getName()) && !chosen.contains(c)) {
                                chosen.add(c);
                                break;
                            }
                        }
                    }
                    ShenFourSupport.drawSpecificFromPile(ctx.getEngine(), me, chosen, "keming_draw");
                    int rem = want - chosen.size();
                    if (rem > 0) {
                        ctx.getEngine().drawCards(me, rem);
                    }
                }
            };
            engine.addSkillFireListener(listener);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (listener != null) {
                engine.removeSkillFireListener(listener);
            }
            handBefore.clear();
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx) || ctx.getDamage() == null || ctx.getDamage().getVictim() == null
                    || ctx.getEngine().getSkillEngine().isReplayInProgress()) {
                return false;
            }
            Player src = ctx.getDamage().getSource();
            if (ctx.getDamage().getVictim().getSeatId() == owner.getSeatId()) {
                return src != null && src.getSeatId() != owner.getSeatId() && !src.isDead();
            }
            return src != null && src.getSeatId() == owner.getSeatId()
                    && ctx.getDamage().getVictim().getSeatId() != owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = owner(ctx);
            Player src = ctx.getDamage().getSource();
            if (ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() != owner.getSeatId()) {
                ctx.getState().setGlobalMark("kmPend:" + ctx.getDamage().getVictim().getSeatId(), 1);
                return;
            }
            if (src == null || !yes(e, ctx, "keming", src, ctx.getCard())) {
                return;
            }
            SkillContext tpl = new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                    .setActor(src).setTarget(owner).setDamage(ctx.getDamage()).setCard(ctx.getCard());
            boolean fired = false;
            for (Integer sid : src.getActiveGeneralSkillIds()) {
                if (sid == null || sid == ShenFourSkillIds.KE_MING || !GeneralSkillFactory.supports(sid)) {
                    continue;
                }
                Skill sk = GeneralSkillFactory.create(sid);
                if (sk != null && sk.timings().contains(TriggerTiming.DAMAGE_AFTER)
                        && e.getSkillEngine().fireGeneralSkillOnceForSeat(src.getSeatId(), sid, tpl)) {
                    fired = true;
                    break;
                }
            }
            if (!fired) {
                List<Integer> pool = new ArrayList<>();
                for (int sid : CAO_SKILL_CANDIDATES) {
                    if (GeneralSkillFactory.supports(sid)
                            && GeneralSkillFactory.create(sid).timings().contains(TriggerTiming.DAMAGE_AFTER)) {
                        pool.add(sid);
                    }
                }
                if (!pool.isEmpty()) {
                    int pick = pool.get(Math.floorMod(e.nextRandomInt(pool.size()), pool.size()));
                    boolean had = src.getActiveGeneralSkillIds().contains(pick);
                    e.getSkillEngine().grantGeneralSkill(src.getSeatId(), pick);
                    e.getSkillEngine().fireGeneralSkillOnceForSeat(src.getSeatId(), pick, tpl);
                    if (!had) {
                        e.getSkillEngine().removeGeneralSkill(src.getSeatId(), pick);
                    }
                    ShenSkillSupport.publishSkillEffect(e, owner.getSeatId(), "keming_cao_skill",
                            pick, Map.of());
                }
            }
        }

    }
}
