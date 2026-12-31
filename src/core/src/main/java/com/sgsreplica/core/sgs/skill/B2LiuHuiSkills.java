package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.m3.RingCircleModel;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Deck;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/**
 * B2 第 1 包刘徽（cid=565，群 hp4）【割圆 1986】【解术 1987】【股算 1988】。
 * 原文与修改后原文锚点 spell_desc 1986/1987/1988（1986 含 DescModify、1988 ModifySpellId=[1986]）；
 * FAQ「同时多张入弃牌堆优先找满足进度点数的记录；点数不会移除至三个以下」与 6.3.4 公告展示入弃牌堆叠加。
 */
public final class B2LiuHuiSkills {
    private B2LiuHuiSkills() {
    }

    private static String initKey(int seat) {
        return "gyInit:" + seat;
    }

    private static String busyKey(int seat) {
        return "gyBusy:" + seat;
    }

    public static RingCircleModel ringOf(GameState st, int seatId) {
        return RingCircleModel.loadFromMarks(st, seatId);
    }

    /** 惰性保证圆环已初始化（正常对局在 GAME_START 由割圆钩子初始化）。 */
    public static RingCircleModel ensureRing(GameEngine e, int seatId) {
        GameState st = e.getState();
        if (st.getGlobalMark(initKey(seatId)) > 0) {
            return ringOf(st, seatId);
        }
        RingCircleModel m;
        try {
            m = RingCircleModel.createShuffled(e::nextRandomInt);
        } catch (RuntimeException ex) {
            java.util.Random fallback = new java.util.Random(20261229L + seatId * 31L);
            m = RingCircleModel.createShuffled(fallback::nextInt);
        }
        persistRing(st, seatId, m);
        return m;
    }

    private static void persistRing(GameState st, int seatId, RingCircleModel m) {
        m.saveToMarks(st, seatId);
        st.setGlobalMark(initKey(seatId), 1);
    }

    static final class GeYuanSkill extends BaseGeneralSkill {
        GeYuanSkill() {
            super(B2SkillIds.GE_YUAN, "割圆", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.B2_CARD_TO_DISCARD_BATCH);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                return true;
            }
            return ctx.getCards() != null && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.GAME_START) {
                ensureRing(e, owner.getSeatId());
                return;
            }
            RingCircleModel m = ensureRing(e, owner.getSeatId());
            List<Integer> points = new ArrayList<>();
            for (Card c : ctx.getCards()) {
                if (c != null) {
                    points.add(c.getNumber());
                }
            }
            m.recordDiscardBatch(points);
            persistRing(st, owner.getSeatId(), m);
            if (m.isComplete() && st.getGlobalMark(busyKey(owner.getSeatId())) == 0) {
                st.setGlobalMark(busyKey(owner.getSeatId()), 1);
                try {
                    resolveCompletion(e, st, owner, m);
                } finally {
                    st.setGlobalMark(busyKey(owner.getSeatId()), 0);
                }
            }
        }

        private static void resolveCompletion(GameEngine e, GameState st, Player owner, RingCircleModel m) {
            boolean wasModified = m.isModified();
            int[] endpoints = m.restartRingAfterCompletion();
            persistRing(st, owner.getSeatId(), m);
            if (wasModified) {
                resolveModifiedRewards(e, st, owner, m);
                return;
            }
            if (endpoints[0] == 0 && endpoints[1] == 0) {
                return;
            }
            List<Card> gained = new ArrayList<>();
            // 牌堆（摸牌堆）中首末点数的所有牌
            for (Card c : st.getDrawPile().snapshot()) {
                if (matchesEither(c, endpoints) && st.getDrawPile().removeCard(c)) {
                    gained.add(c);
                }
            }
            // 场上：所有角色装备区的首末点数牌（场上装备牌建模口径，不移判定区延时锦囊、不扒暗手牌）
            for (Player p : st.getSeats()) {
                for (EquipSlot slot : EquipSlot.values()) {
                    Optional<Equipment> eq = p.getEquipment(slot);
                    if (eq.isPresent() && matchesEither(eq.get().getCard(), endpoints)) {
                        Optional<Equipment> detached = e.removeEquipment(p, slot, "geyuan_gain",
                                EquipDest.DETACHED, null);
                        detached.map(Equipment::getCard).ifPresent(gained::add);
                    }
                }
            }
            e.giveRevealedToHand(owner, gained);
        }

        private static boolean matchesEither(Card c, int[] endpoints) {
            return c != null && (c.getNumber() == endpoints[0] || c.getNumber() == endpoints[1]);
        }

        private static void resolveModifiedRewards(GameEngine e, GameState st, Player owner, RingCircleModel m) {
            List<Player> candidates = new ArrayList<>();
            for (Player p : st.getSeats()) {
                if (!p.isDead()) {
                    candidates.add(p);
                }
            }
            if (candidates.isEmpty()) {
                return;
            }
            List<Integer> seats = ShenSkillSupport.chooseSeats(e, owner.getSeatId(), "geyuan_mod_targets",
                    candidates, 1, Math.min(3, candidates.size()));
            Card anchor = m.currentProgressPoint() > 0 ? owner.getHand().isEmpty() ? null : owner.getHand().get(0)
                    : (owner.getHand().isEmpty() ? null : owner.getHand().get(0));
            for (Integer sid : seats) {
                if (owner.isDead() || st.isGameOver()) {
                    return;
                }
                Player target = st.getSeatById(sid);
                if (target == null || target.isDead()) {
                    continue;
                }
                String opt = ShenSkillSupport.option(e, target.getSeatId(), "geyuan_mod_opt",
                        List.of("draw3", "discard4", "swapBottom5"), anchor);
                applyModifiedOption(e, target, opt);
            }
        }

        private static void applyModifiedOption(GameEngine e, Player target, String opt) {
            GameState st = e.getState();
            switch (opt) {
                case "draw3" -> e.drawCards(target, 3);
                case "discard4" -> {
                    List<Card> pool = new ArrayList<>(target.getHand());
                    for (EquipSlot slot : EquipSlot.values()) {
                        target.getEquipment(slot).map(Equipment::getCard).ifPresent(pool::add);
                    }
                    int cap = Math.min(4, pool.size());
                    if (cap <= 0) {
                        return;
                    }
                    List<Card> chosen = ShenSkillSupport.chooseCards(e, target.getSeatId(),
                            "geyuan_discard4", pool, cap, cap);
                    List<Card> moved = new ArrayList<>();
                    for (Card c : chosen) {
                        if (target.getHand().remove(c)) {
                            c.clearConvertView();
                            moved.add(c);
                        } else {
                            for (EquipSlot slot : EquipSlot.values()) {
                                Optional<Equipment> eq = target.getEquipment(slot);
                                if (eq.isPresent() && eq.get().getCard().getUid() == c.getUid()) {
                                    Optional<Equipment> det = e.removeEquipment(target, slot,
                                            "geyuan_discard4", EquipDest.DETACHED, null);
                                    det.map(Equipment::getCard).ifPresent(moved::add);
                                    break;
                                }
                            }
                        }
                    }
                    for (Card c : moved) {
                        if (!st.getDiscardPile().contains(c)) {
                            st.getDiscardPile().add(c);
                        }
                    }
                    e.getSkillEngine().notifyCardLost(target, moved, "geyuan_discard4");
                    e.getSkillEngine().notifyB2DiscardBatch(moved, target, "geyuan_discard4");
                }
                case "swapBottom5" -> {
                    Deck pile = st.getDrawPile();
                    int n = Math.min(5, pile.size());
                    List<Card> bottomCards = n > 0 ? pile.drawBottom(n) : List.of();
                    List<Card> oldHand = new ArrayList<>(target.getHand());
                    for (Card c : oldHand) {
                        c.clearConvertView();
                    }
                    target.getHand().clear();
                    for (Card c : bottomCards) {
                        c.clearConvertView();
                    }
                    target.getHand().addAll(bottomCards);
                    if (!oldHand.isEmpty()) {
                        pile.addBottomAll(oldHand);
                    }
                    e.getSkillEngine().notifyCardLost(target, oldHand, "geyuan_swap");
                    e.getSkillEngine().notifyCardGained(target, bottomCards, "geyuan_swap");
                }
                default -> e.drawCards(target, 3);
            }
        }
    }

    static final class JieShuSkill extends BaseGeneralSkill {
        JieShuSkill() {
            super(B2SkillIds.JIE_SHU, "解术", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.B2_HAND_LIMIT_COUNT, TriggerTiming.CARD_USE_DECLARED,
                    TriggerTiming.B2_CARD_USE_OR_PLAY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId();
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null
                    && ctx.getState().getGlobalMark("jsP:" + ctx.getCard().getUid()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = ownerOf(ctx);
            RingCircleModel m = ensureRing(e, owner.getSeatId());
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                int counted = 0;
                for (Card c : owner.getHand()) {
                    if (m.containsPoint(c.getNumber())) {
                        counted++;
                    }
                }
                ctx.setNumeric("countedHand", counted);
                return;
            }
            Card used = ctx.getCard();
            if (m.currentProgressPoint() == used.getNumber()) {
                st.setGlobalMark("jsP:" + used.getUid(), 1);
                e.drawCards(owner, 1);
            }
        }
    }

    static final class GuSuanSkill extends BaseGeneralSkill {
        GuSuanSkill() {
            super(B2SkillIds.GU_SUAN, "股算", EnumSet.of(SkillTag.AWAKENING), 20, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            Player owner = ownerOf(ctx);
            GameState st = ctx.getState();
            if (st.getGlobalMark("gyM:" + owner.getSeatId()) > 0) {
                return false;
            }
            return RingCircleModel.loadFromMarks(st, owner.getSeatId()).size() == 3;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = ownerOf(ctx);
            RingCircleModel m = ensureRing(e, owner.getSeatId());
            if (m.size() != 3 || m.isModified()) {
                return;
            }
            m.markModified();
            persistRing(st, owner.getSeatId(), m);
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setAwakened(true);
            }
            e.modifyMaxHp(owner, -1, "gusuan_awaken");
        }
    }
}
