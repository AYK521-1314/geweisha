package com.sgsreplica.core.sgs.session;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 对局界面只读快照（不可变，纯 Java）：UI 线程只读取本快照渲染，不触碰后台引擎实例。
 *
 * <p>暗置铁律：对局未结束前，非 viewer 座位的 {@link SeatView#identity} 一律为 {@code null}、
 * {@code identityHidden=true}，他人手牌牌面列表 {@code handCards} 恒为空（只给 handCount）。
 */
public final class MatchSnapshot {
    public static final class CardView {
        public final int uid;
        public final int spellId;
        public final String name;
        public final String suitSymbol;
        public final boolean red;
        public final int number;

        public CardView(int uid, int spellId, String name, String suitSymbol, boolean red, int number) {
            this.uid = uid;
            this.spellId = spellId;
            this.name = name;
            this.suitSymbol = suitSymbol;
            this.red = red;
            this.number = number;
        }

        public static CardView of(Card c) {
            if (c == null) {
                return null;
            }
            String sym = switch (c.getEffectiveSuit()) {
                case SPADE -> "♠";
                case HEART -> "♥";
                case CLUB -> "♣";
                case DIAMOND -> "♦";
                case UNKNOWN -> "";
            };
            return new CardView(c.getUid(), c.getSpellId(), c.getName(), sym, c.isRed(), c.getNumber());
        }

        public String cornerText() {
            return suitSymbol + (number > 0 ? number : "");
        }
    }

    public static final class SeatView {
        public final int seatId;
        public final int seatIndex;
        public final int generalId;
        public final String generalName;
        public final int country;
        public final int gender;
        public final int hp;
        public final int maxHp;
        public final boolean dead;
        public final boolean chained;
        public final int handCount;
        public final List<CardView> handCards;
        public final Map<EquipSlot, CardView> equips;
        public final List<CardView> judgeCards;
        public final Identity identity;
        public final boolean identityHidden;
        public final List<Integer> skillIds;

        public SeatView(int seatId, int seatIndex, int generalId, String generalName, int country, int gender,
                        int hp, int maxHp, boolean dead, boolean chained, int handCount,
                        List<CardView> handCards, Map<EquipSlot, CardView> equips,
                        List<CardView> judgeCards, Identity identity, boolean identityHidden,
                        List<Integer> skillIds) {
            this.seatId = seatId;
            this.seatIndex = seatIndex;
            this.generalId = generalId;
            this.generalName = generalName;
            this.country = country;
            this.gender = gender;
            this.hp = hp;
            this.maxHp = maxHp;
            this.dead = dead;
            this.chained = chained;
            this.handCount = handCount;
            this.handCards = List.copyOf(handCards);
            this.equips = Collections.unmodifiableMap(new LinkedHashMap<>(equips));
            this.judgeCards = List.copyOf(judgeCards);
            this.identity = identity;
            this.identityHidden = identityHidden;
            this.skillIds = List.copyOf(skillIds);
        }

        public String identityText() {
            return identityHidden || identity == null ? "暗置" : identityLabel(identity);
        }

        public String countryText() {
            return switch (country) {
                case 1 -> "魏";
                case 2 -> "蜀";
                case 3 -> "吴";
                case 4 -> "群";
                default -> "群";
            };
        }
    }

    public static final class PromptView {
        public final boolean active;
        public final int seatId;
        public final String requestType;
        public final String purpose;
        public final int minCount;
        public final int maxCount;
        public final Set<Integer> candidateCardUids;
        public final String title;
        public final Map<String, String> attrs;

        public PromptView(boolean active, int seatId, String requestType, String purpose, int minCount,
                          int maxCount, Set<Integer> candidateCardUids, String title,
                          Map<String, String> attrs) {
            this.attrs = attrs == null ? Map.of() : Collections.unmodifiableMap(new java.util.LinkedHashMap<>(attrs));
            this.active = active;
            this.seatId = seatId;
            this.requestType = requestType;
            this.purpose = purpose;
            this.minCount = minCount;
            this.maxCount = maxCount;
            this.candidateCardUids = Set.copyOf(candidateCardUids);
            this.title = title;
        }
    }

    public final long revision;
    public final int round;
    public final Phase phase;
    public final int currentSeatId;
    public final int currentIndex;
    public final int viewerSeatId;
    public final boolean gameOver;
    public final Identity winner;
    public final String winnerCamp;
    public final String gameOverReason;
    public final String finishNote;
    public final int drawCount;
    public final int discardCount;
    public final CardView topDiscard;
    public final List<SeatView> seats;
    public final List<String> logLines;
    public final PromptView prompt;
    public final List<Integer> selectedCardUids;
    public final List<Integer> selectedTargetSeatIds;
    public final String notice;
    public final int illegalAiAttempts;
    public final boolean autoPlay;

    public MatchSnapshot(long revision, int round, Phase phase, int currentSeatId, int currentIndex,
                         int viewerSeatId, boolean gameOver, Identity winner, String winnerCamp,
                         String gameOverReason, String finishNote, int drawCount, int discardCount,
                         CardView topDiscard, List<SeatView> seats, List<String> logLines, PromptView prompt,
                         List<Integer> selectedCardUids, List<Integer> selectedTargetSeatIds,
                         String notice, int illegalAiAttempts, boolean autoPlay) {
        this.revision = revision;
        this.round = round;
        this.phase = phase;
        this.currentSeatId = currentSeatId;
        this.currentIndex = currentIndex;
        this.viewerSeatId = viewerSeatId;
        this.gameOver = gameOver;
        this.winner = winner;
        this.winnerCamp = winnerCamp;
        this.gameOverReason = gameOverReason;
        this.finishNote = finishNote;
        this.drawCount = drawCount;
        this.discardCount = discardCount;
        this.topDiscard = topDiscard;
        this.seats = List.copyOf(seats);
        this.logLines = List.copyOf(logLines);
        this.prompt = prompt;
        this.selectedCardUids = List.copyOf(selectedCardUids);
        this.selectedTargetSeatIds = List.copyOf(selectedTargetSeatIds);
        this.notice = notice == null ? "" : notice;
        this.illegalAiAttempts = illegalAiAttempts;
        this.autoPlay = autoPlay;
    }

    public SeatView viewerSeat() {
        for (SeatView s : seats) {
            if (s.seatId == viewerSeatId) {
                return s;
            }
        }
        return seats.isEmpty() ? null : seats.get(0);
    }

    public SeatView seatById(int seatId) {
        for (SeatView s : seats) {
            if (s.seatId == seatId) {
                return s;
            }
        }
        return null;
    }

    public boolean isMyTurnAndPlay() {
        return !gameOver && phase == Phase.PLAY && currentSeatId == viewerSeatId;
    }

    public static String phaseLabel(Phase p) {
        if (p == null) {
            return "-";
        }
        return switch (p) {
            case PREPARE -> "准备阶段";
            case JUDGE -> "判定阶段";
            case DRAW -> "摸牌阶段";
            case PLAY -> "出牌阶段";
            case DISCARD -> "弃牌阶段";
            case END -> "结束阶段";
        };
    }

    public static String identityLabel(Identity id) {
        if (id == null) {
            return "暗置";
        }
        return switch (id) {
            case LORD -> "主公";
            case LOYALIST -> "忠臣";
            case REBEL -> "反贼";
            case TRAITOR -> "内奸";
        };
    }

    public static String winnerCampOf(Identity id) {
        if (id == null) {
            return "未分胜负";
        }
        return switch (id) {
            case LORD, LOYALIST -> "主忠方胜利";
            case REBEL -> "反贼方胜利";
            case TRAITOR -> "内奸胜利";
        };
    }

}
