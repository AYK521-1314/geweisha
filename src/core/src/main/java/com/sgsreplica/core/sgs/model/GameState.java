package com.sgsreplica.core.sgs.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** 对局状态：座位表（槽位序）、当前行动位置、回合数、阶段、牌堆、弃牌堆、天气与胜负。 */
public final class GameState {
    private final List<Player> seats;
    private int currentPlayerIndex;
    private Phase phase = Phase.PREPARE;
    private int round = 1;
    private Weather weather = Weather.NORMAL;
    private Deck drawPile;
    private final List<Card> discardPile = new ArrayList<>();
    private final Map<String, Integer> globalMarks = new java.util.TreeMap<>();
    private boolean gameOver;
    private Identity winner;
    private String gameOverReason = "";
    private GameRuleHooks ruleHooks;

    public GameState(List<Player> seats, Deck drawPile) {
        this.seats = new ArrayList<>(seats);
        this.drawPile = drawPile;
    }

    public List<Player> getSeats() {
        return Collections.unmodifiableList(seats);
    }

    public Player getCurrentPlayer() {
        return seats.get(currentPlayerIndex);
    }

    public int getCurrentPlayerIndex() {
        return currentPlayerIndex;
    }

    public void setCurrentPlayerIndex(int currentPlayerIndex) {
        this.currentPlayerIndex = currentPlayerIndex;
    }

    public Phase getPhase() {
        return phase;
    }

    public void setPhase(Phase phase) {
        this.phase = phase;
    }

    public int getRound() {
        return round;
    }

    public void setRound(int round) {
        this.round = round;
    }

    public Weather getWeather() {
        return weather;
    }

    public void setWeather(Weather weather) {
        this.weather = weather;
    }

    public Deck getDrawPile() {
        return drawPile;
    }

    public void setDrawPile(Deck drawPile) {
        this.drawPile = drawPile;
    }

    public List<Card> getDiscardPile() {
        return discardPile;
    }

    public boolean isGameOver() {
        return gameOver;
    }

    public void setGameOver(boolean gameOver) {
        this.gameOver = gameOver;
    }

    public Identity getWinner() {
        return winner;
    }

    public void setWinner(Identity winner) {
        this.winner = winner;
    }

    public String getGameOverReason() {
        return gameOverReason;
    }

    public void setGameOverReason(String gameOverReason) {
        this.gameOverReason = gameOverReason == null ? "" : gameOverReason;
    }

    public Player getSeatById(int seatId) {
        for (Player p : seats) {
            if (p.getSeatId() == seatId) {
                return p;
            }
        }
        return null;
    }

    /** 存活数（未 dead 即计入；与 R01 槽位有效过滤口径可能不同）。 */
    public int getAliveCount() {
        int n = 0;
        for (Player p : seats) {
            if (!p.isDead()) {
                n++;
            }
        }
        return n;
    }

    /** 可出座位列表（R08 getCanUseSeats 参考）。 */
    public List<Player> getCanUseSeats() {
        List<Player> out = new ArrayList<>();
        for (Player p : seats) {
            if (p.isCanUseSeat()) {
                out.add(p);
            }
        }
        return out;
    }

    /** 按槽位顺序找下一个存活玩家的槽位下标（找不到返回 -1）。 */
    public int nextAliveIndexFrom(int startInclusive) {
        int n = seats.size();
        for (int k = 0; k < n; k++) {
            int idx = (startInclusive + k) % n;
            if (!seats.get(idx).isDead()) {
                return idx;
            }
        }
        return -1;
    }

    public GameRuleHooks getRuleHooks() {
        return ruleHooks;
    }

    public void setRuleHooks(GameRuleHooks ruleHooks) {
        this.ruleHooks = ruleHooks;
    }

    public String toTraceString() {
        StringBuilder sb = new StringBuilder();
        sb.append("round=").append(round).append(",phase=").append(phase)
                .append(",curIdx=").append(currentPlayerIndex).append(",gameOver=").append(gameOver)
                .append(",winner=").append(winner).append(",discard=").append(discardPile.size());
        for (Player p : seats) {
            sb.append('\n').append(p.toTraceString());
        }
        if (!globalMarks.isEmpty()) {
            sb.append(",marks=").append(globalMarks);
        }
        return sb.toString();
    }

    /** 将 mover 座位移动到 anchor 座位之后（保持当前回合角色引用不变；335 奇径专用）。 */
    public boolean moveSeatAfter(int moverSeatId, int anchorSeatId) {
        Player mover = getSeatById(moverSeatId);
        Player anchor = getSeatById(anchorSeatId);
        Player cur = getCurrentPlayer();
        if (mover == null || anchor == null || mover == anchor || seats.size() < 3) {
            return false;
        }
        seats.remove(mover);
        int ai = seats.indexOf(anchor);
        if (ai < 0) {
            seats.add(mover);
            return false;
        }
        seats.add(ai + 1, mover);
        if (cur != null) {
            currentPlayerIndex = Math.max(0, seats.indexOf(cur));
        }
        return true;
    }

    public Map<String, Integer> getGlobalMarks() {
        return java.util.Collections.unmodifiableMap(globalMarks);
    }

    public int getGlobalMark(String key) {
        return globalMarks.getOrDefault(key, 0);
    }

    public int addGlobalMark(String key, int delta) {
        return setGlobalMark(key, getGlobalMark(key) + delta);
    }

    public int setGlobalMark(String key, int value) {
        int v = Math.max(0, value);
        if (v == 0) {
            globalMarks.remove(key);
        } else {
            globalMarks.put(key, v);
        }
        return v;
    }

    public void removeGlobalMark(String key) {
        globalMarks.remove(key);
    }
}
