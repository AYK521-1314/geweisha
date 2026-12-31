package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.m3.MultiPindianModel;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.flow.GameEngine;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/**
 * B2 第 1 包王朗（cid=508，魏 hp3）【鼓舌 280】【激词 281】。
 * 客户端 Lua 锚点：GuShe.lua:9-14 ACTIVE 目标 1~3 不可选自己、:45-68 剩余赢次与饶舌标记门槛；
 * JiCi.lua:6 SkillActiveMode.LOCK 锁定技；spell_desc 280/281 原文与 dianjiang 刘/王 FAQ。
 */
public final class B2WangLangSkills {
    private B2WangLangSkills() {
    }

    public static String raoSheKey(int seatId) {
        return "gsRao:" + seatId;
    }

    public static String winCountKey(int seatId) {
        return "gsWin:" + seatId;
    }

    public static int raoSheMarksOf(GameState st, int seatId) {
        return st.getGlobalMark(raoSheKey(seatId));
    }

    public static int turnWinCountOf(GameState st, int seatId) {
        return st.getGlobalMark(winCountKey(seatId));
    }

    /** 鼓舌纯预检：本人出牌阶段、有手牌、累计赢次未达 7-X 阈值、存在可拼点目标。 */
    public static boolean canActivateGuShe(GameEngine e, Player owner) {
        if (e == null || owner == null || owner.isDead()) {
            return false;
        }
        GameState st = e.getState();
        if (st == null || st.isGameOver() || st.getPhase() != Phase.PLAY
                || st.getCurrentPlayer() == null || st.getCurrentPlayer().getSeatId() != owner.getSeatId()) {
            return false;
        }
        if (owner.getHand().isEmpty()) {
            return false;
        }
        int marks = raoSheMarksOf(st, owner.getSeatId());
        if (marks >= 7 || MultiPindianModel.winThreshold(marks) <= turnWinCountOf(st, owner.getSeatId())) {
            return false;
        }
        return !legalGuSheTargets(e, owner, List.of()).isEmpty();
    }

    static List<Player> legalGuSheTargets(GameEngine e, Player owner, List<Integer> preferredSeatIds) {
        List<Player> out = new ArrayList<>();
        GameState st = e.getState();
        if (preferredSeatIds != null) {
            for (Integer sid : preferredSeatIds) {
                Player p = sid == null ? null : st.getSeatById(sid);
                if (isLegalGuSheTarget(e, owner, p) && !out.contains(p)) {
                    out.add(p);
                    if (out.size() == 3) {
                        return out;
                    }
                }
            }
        }
        if (out.size() < 3) {
            for (Player p : st.getSeats()) {
                if (isLegalGuSheTarget(e, owner, p) && !out.contains(p)) {
                    out.add(p);
                    if (out.size() == 3) {
                        break;
                    }
                }
            }
        }
        return out;
    }

    private static boolean isLegalGuSheTarget(GameEngine e, Player owner, Player p) {
        return p != null && !p.isDead() && p.getSeatId() != owner.getSeatId()
                && !p.getHand().isEmpty() && !e.getSkillEngine().isPindianTargetProhibited(p);
    }

    private static Card choosePindianHand(GameEngine e, Player chooser, Player opponent, String side) {
        List<Card> hand = List.copyOf(chooser.getHand());
        var req = com.sgsreplica.core.sgs.resolution.Request.of(
                com.sgsreplica.core.sgs.resolution.RequestType.CHOOSE_CARDS, chooser.getSeatId(),
                chooser.getSeatId(), opponent.getSeatId(), hand, 1, 1,
                java.util.Map.of("purpose", "pindian_card", "side", side));
        var d = e.askController(chooser.getSeatId(), req);
        if (d != null) {
            for (Integer uid : d.getSelectedCardUids()) {
                for (Card c : chooser.getHand()) {
                    if (uid != null && c.getUid() == uid) {
                        return c;
                    }
                }
            }
        }
        return chooser.getHand().isEmpty() ? null : chooser.getHand().get(0);
    }

    static final class GuSheSkill extends BaseGeneralSkill {
        GuSheSkill() {
            super(B2SkillIds.GU_SHE, "鼓舌", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return aliveOwner(ctx);
            }
            String p = ctx.getPurpose();
            boolean keyOk = B2SkillIds.GU_SHE_ACTION.equals(p) || "guShe".equals(p);
            return keyOk && canActivateGuShe(ctx.getEngine(), ownerOf(ctx));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                Player o = ownerOf(ctx);
                if (o != null) {
                    ctx.getState().setGlobalMark(winCountKey(o.getSeatId()), 0);
                }
                return;
            }
            ctx.setFlag("handled", true);
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = ownerOf(ctx);
            List<Player> targets = legalGuSheTargets(e, owner, ctx.getTargetSeatIds());
            if (targets.isEmpty()) {
                targets = legalGuSheTargets(e, owner, List.of());
            }
            if (targets.isEmpty()) {
                return;
            }
            targets = targets.subList(0, Math.min(3, targets.size()));
            Card wangCard = pickWangCard(ctx, owner);
            if (wangCard == null) {
                return;
            }
            List<Card> targetCards = new ArrayList<>();
            for (Player t : targets) {
                Card tc = choosePindianHand(e, t, owner, "target");
                if (tc != null) {
                    targetCards.add(tc);
                }
            }
            targets = targets.subList(0, Math.min(targets.size(), targetCards.size()));
            if (targets.isEmpty()) {
                owner.getHand().remove(wangCard);
                st.getDiscardPile().add(wangCard);
                return;
            }
            // 王朗拼点牌移出手牌进入本次亮牌池，所有牌同时亮出（EventType.CARD_REVEAL）
            owner.getHand().remove(wangCard);
            List<Card> allCards = new ArrayList<>();
            allCards.add(wangCard);
            allCards.addAll(targetCards);
            // 激词等通过 B2_PINDIAN_REVEAL 钩子在亮出后修改王朗有效点数并指定获得最高牌 uid
            int wangPoint = wangCard.getNumber();
            SkillContext pdCtx = new SkillContext(e, TriggerTiming.B2_PINDIAN_REVEAL)
                    .setActor(owner).setTarget(owner).setCard(wangCard).setCards(allCards)
                    .setPurpose("gushe_multi_pindian")
                    .setNumeric("initiatorPoint", wangPoint).setNumeric("b2GainHighestUid", -1);
            e.getSkillEngine().emit(TriggerTiming.B2_PINDIAN_REVEAL, pdCtx);
            wangPoint = pdCtx.getNumeric("initiatorPoint", wangPoint);
            int gainUid = pdCtx.getNumeric("b2GainHighestUid", -1);

            // 移出拼点牌结算：先处理激词获得最高牌，其余拼点牌入弃牌堆
            List<Card> discarded = new ArrayList<>();
            for (Card c : allCards) {
                if (c.getUid() == gainUid && owner.getHand().stream().noneMatch(h -> h.getUid() == c.getUid())) {
                    owner.getHand().add(c);
                    e.getSkillEngine().notifyCardGained(owner, List.of(c), "ji_ci_gain_max");
                } else if (!st.getDiscardPile().contains(c)) {
                    st.getDiscardPile().add(c);
                    discarded.add(c);
                }
            }
            e.getSkillEngine().notifyB2DiscardBatch(discarded, owner, "gushe_pindian_cards");

            List<Integer> targetPoints = new ArrayList<>();
            for (Card tc : targetCards) {
                targetPoints.add(tc.getNumber());
            }
            MultiPindianModel.Summary sum = MultiPindianModel.evaluate(wangPoint, targetPoints);
            int newWins = turnWinCountOf(st, owner.getSeatId()) + sum.sourceWinCount();
            st.setGlobalMark(winCountKey(owner.getSeatId()), newWins);

            resolveTargetOptions(e, owner, targets, sum);
            resolveWangUnwonOptions(e, owner, targets, sum);
            ctx.setFlag("handled", true);
        }

        private static void resolveTargetOptions(GameEngine e, Player owner, List<Player> targets,
                                                 MultiPindianModel.Summary sum) {
            for (int i = 0; i < targets.size(); i++) {
                if (owner.isDead() || e.getState().isGameOver()) {
                    return;
                }
                if (!Boolean.TRUE.equals(sum.targetWinAgainst().get(i))) {
                    resolveLoseOption(e, owner, targets.get(i), "gs_gushe_target_opt");
                }
            }
        }

        private static void resolveWangUnwonOptions(GameEngine e, Player owner, List<Player> targets,
                                                   MultiPindianModel.Summary sum) {
            GameState st = e.getState();
            for (int i = 0; i < targets.size(); i++) {
                if (owner.isDead() || st.isGameOver()) {
                    return;
                }
                if (!Boolean.TRUE.equals(sum.sourceWinAgainst().get(i))) {
                    resolveWangSelfOption(e, owner);
                    int marks = raoSheMarksOf(st, owner.getSeatId()) + 1;
                    st.setGlobalMark(raoSheKey(owner.getSeatId()), marks);
                    if (marks >= 7) {
                        e.killPlayer(owner, -1);
                        return;
                    }
                }
            }
        }

        private static Card pickWangCard(SkillContext ctx, Player owner) {
            List<Integer> uids = activeCardUids(ctx);
            if (!uids.isEmpty()) {
                for (Card c : owner.getHand()) {
                    if (c.getUid() == uids.get(0)) {
                        return c;
                    }
                }
            }
            List<Card> chosen = ShenSkillSupport.chooseCards(ctx.getEngine(), owner.getSeatId(),
                    "pindian_card", List.copyOf(owner.getHand()), 1, 1);
            return chosen.isEmpty() ? null : chosen.get(0);
        }

        private static void resolveLoseOption(GameEngine e, Player wang, Player loser, String purpose) {
            if (loser.getHand().isEmpty()) {
                e.drawCards(wang, 1);
                return;
            }
            String opt = ShenSkillSupport.option(e, loser.getSeatId(), purpose,
                    List.of("discard1", "letWangDraw"), loser.getHand().get(0));
            if ("letWangDraw".equals(opt)) {
                e.drawCards(wang, 1);
            } else {
                List<Card> pick = ShenSkillSupport.chooseCards(e, loser.getSeatId(), "discard",
                        List.copyOf(loser.getHand()), 1, 1);
                Card c = pick.isEmpty() ? loser.getHand().get(0) : pick.get(0);
                loser.getHand().remove(c);
                if (!e.getState().getDiscardPile().contains(c)) {
                    e.getState().getDiscardPile().add(c);
                }
                e.getSkillEngine().notifyCardLost(loser, List.of(c), "gushe_opt_discard");
                e.getSkillEngine().notifyB2DiscardBatch(List.of(c), loser, "gushe_opt_discard");
            }
        }

        private static void resolveWangSelfOption(GameEngine e, Player wang) {
            if (wang.getHand().isEmpty()) {
                e.drawCards(wang, 1);
                return;
            }
            String opt = ShenSkillSupport.option(e, wang.getSeatId(), "gs_gushe_wang_unwon_opt",
                    List.of("discard1", "selfDraw"), wang.getHand().get(0));
            if ("selfDraw".equals(opt)) {
                e.drawCards(wang, 1);
                return;
            }
            List<Card> pick = ShenSkillSupport.chooseCards(e, wang.getSeatId(), "discard",
                    List.copyOf(wang.getHand()), 1, 1);
            Card c = pick.isEmpty() ? wang.getHand().get(0) : pick.get(0);
            wang.getHand().remove(c);
            if (!e.getState().getDiscardPile().contains(c)) {
                e.getState().getDiscardPile().add(c);
            }
            e.getSkillEngine().notifyCardLost(wang, List.of(c), "gushe_self_discard");
            e.getSkillEngine().notifyB2DiscardBatch(List.of(c), wang, "gushe_self_discard");
        }
    }

    static final class JiCiSkill extends BaseGeneralSkill {
        JiCiSkill() {
            super(B2SkillIds.JI_CI, "激词", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.B2_PINDIAN_REVEAL, TriggerTiming.PLAYER_DEATH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.B2_PINDIAN_REVEAL) {
                return !owner.isDead() && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getCard() != null && ctx.getCards() != null && !ctx.getCards().isEmpty();
            }
            Player victim = ctx.getTarget();
            if (victim == null) {
                victim = ctx.getActor();
            }
            return victim != null && victim.getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.B2_PINDIAN_REVEAL) {
                int marks = raoSheMarksOf(st, owner.getSeatId());
                int basePoint = ctx.getCard().getNumber();
                if (basePoint <= marks) {
                    ctx.setNumeric("initiatorPoint", basePoint + marks);
                    // 本次拼点中点数最大的牌（王朗已加成点数参与比较，并列取候选序首项确定性）
                    int bestUid = ctx.getCard().getUid();
                    int bestPoint = basePoint + marks;
                    for (Card c : ctx.getCards()) {
                        int pt = c.getUid() == ctx.getCard().getUid() ? basePoint + marks : c.getNumber();
                        if (pt > bestPoint) {
                            bestPoint = pt;
                            bestUid = c.getUid();
                        }
                    }
                    ctx.setNumeric("b2GainHighestUid", bestUid);
                }
                return;
            }
            onDeathClause(e, owner, ctx);
        }

        private static void onDeathClause(GameEngine e, Player owner, SkillContext ctx) {
            int killerSeat = ctx.getNumeric("killerSeatId", -1);
            if (killerSeat <= 0 || killerSeat == owner.getSeatId()) {
                return;
            }
            Player killer = e.getState().getSeatById(killerSeat);
            if (killer == null || killer.isDead()) {
                return;
            }
            int x = raoSheMarksOf(e.getState(), owner.getSeatId());
            int discardCount = Math.max(0, 7 - x);
            List<Card> pool = new ArrayList<>(killer.getHand());
            for (EquipSlot slot : EquipSlot.values()) {
                Optional<Equipment> eq = killer.getEquipment(slot);
                eq.ifPresent(item -> pool.add(item.getCard()));
            }
            int toTake = Math.min(discardCount, pool.size());
            if (toTake > 0) {
                List<Card> chosen = ShenSkillSupport.chooseCards(e, killer.getSeatId(), "discard",
                        pool, toTake, toTake);
                for (Card c : chosen) {
                    e.discardPlayerCard(killer, c, "ji_ci_death");
                }
            }
            e.loseHp(killer, 1, "ji_ci_death");
        }
    }
}
