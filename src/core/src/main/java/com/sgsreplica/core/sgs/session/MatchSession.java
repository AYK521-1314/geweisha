package com.sgsreplica.core.sgs.session;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 对局会话（core 纯 Java）：后台线程驱动 GameEngine 六阶段与结算栈，真人座位经 UiPlayerController 等待操作意图。
 *
 * <p>UI 线程只通过 {@link #submitIntent(OperationIntent)} 投递意图、通过 {@link #getSnapshot()} 读取不可变快照，
 * 不直接调用任何规则接口；快照对非 viewer 座位暗置身份与手牌牌面，结算后统一揭示身份。
 */
public final class MatchSession {
    private final MatchSetup setup;
    private final GameEngine engine;
    private final UiPlayerController humanController;
    private final AiPlayerController autoSuggestAi;
    private final AiPlayerController aiController;
    private final int viewerSeatId;
    private volatile MatchSnapshot snapshot;
    private volatile java.util.concurrent.ExecutorService workerPool;
    private volatile boolean closed;
    private volatile boolean finished;
    private volatile String finishNote = "";
    private volatile String actionNotice = "";
    private volatile int illegalAiAttempts;
    private long revision;

    public MatchSession(MatchSetup setup) {
        this.setup = setup;
        GameConfig config = MatchSetup.gameConfig(setup.getPlayerCount(), setup.getSeed());
        this.engine = new GameEngine(config);
        List<Hero> heroes = MatchSetup.resolveHeroes(setup.getSelectedGeneralIds(),
                setup.getPlayerCount(), setup.getSeed());
        if (!setup.getSelectedGeneralIds().isEmpty()) {
            // 玩家选中的第 1 名武将固定给真人座位，其余按选将/补满顺序落位
            int pickId = setup.getSelectedGeneralIds().get(0);
            int found = -1;
            for (int i = 0; i < heroes.size(); i++) {
                if (heroes.get(i).getGeneralId() == pickId) {
                    found = i;
                    break;
                }
            }
            if (found >= 0 && found != setup.getViewerSeatIndex()) {
                Hero tmp = heroes.get(setup.getViewerSeatIndex());
                heroes.set(setup.getViewerSeatIndex(), heroes.get(found));
                heroes.set(found, tmp);
            }
        }
        engine.initGame(heroes, StandardDeck.buildWithJunZheng());
        Player viewer = engine.getState().getSeats().get(setup.getViewerSeatIndex());
        this.viewerSeatId = viewer.getSeatId();

        this.humanController = new UiPlayerController();
        this.aiController = new AiPlayerController(setup.isHiddenAi());
        this.autoSuggestAi = new AiPlayerController(setup.isHiddenAi());
        for (Player p : engine.getState().getSeats()) {
            engine.setController(p.getSeatId(), p.getSeatId() == viewerSeatId ? humanController : aiController);
        }
        humanController.setAutoProvider(this::proposeAuto);
        humanController.setOnStateChanged(this::refreshSnapshot);
        refreshSnapshot();
    }

    /** 启动后台守护线程异步对局（UI 模式）。 */
    public synchronized void startAsync() {
        if (workerPool != null || closed) {
            return;
        }
        java.util.concurrent.ThreadPoolExecutor pool = new java.util.concurrent.ThreadPoolExecutor(1, 1,
                0L, java.util.concurrent.TimeUnit.MILLISECONDS,
                new java.util.concurrent.LinkedBlockingQueue<>());
        pool.prestartCoreThread();
        workerPool = pool;
        pool.execute(this::runLoop);
    }

    /** 在当前线程同步驱动直至对局结束或保护上限（纯 headless 单测/脚本用，自动模式下不阻塞）。 */
    public void runToCompletionSync() {
        runLoop();
    }

    public void submitIntent(OperationIntent intent) {
        humanController.submitIntent(intent);
    }

    public void setAutoPlay(boolean value) {
        humanController.setAutoPlay(value);
    }

    public boolean isAutoPlay() {
        return humanController.isAutoPlay();
    }

    public MatchSnapshot getSnapshot() {
        return snapshot;
    }

    public boolean isFinished() {
        return finished;
    }

    public boolean isClosed() {
        return closed;
    }

    public int getIllegalAiAttempts() {
        return illegalAiAttempts;
    }

    public MatchSetup getSetup() {
        return setup;
    }

    /** 测试只读诊断入口（UI 渲染代码不得调用，UI 只读 MatchSnapshot）。 */
    public GameEngine diagnosticEngine() {
        return engine;
    }

    public void close() {
        closed = true;
        humanController.close();
        java.util.concurrent.ExecutorService pool = workerPool;
        if (pool != null) {
            pool.shutdownNow();
        }
    }

    public boolean awaitFinished(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (!finished && System.currentTimeMillis() < deadline) {
            if (closed) {
                break;
            }
            Thread.sleep(20L);
        }
        return finished;
    }

    private void runLoop() {
        long driverSteps = 0;
        int playActionsThisPhase = 0;
        int consecutiveErrors = 0;
        int turnKeyLast = -1;
        Set<String> attemptedActive = new HashSet<>();
        long maxSteps = SelfPlayRunner.maxStepsPerGame(engine.getConfig());
        int maxRounds = engine.getConfig().getMaxRounds();
        try {
            while (!closed && !engine.getState().isGameOver()) {
                int turnKey = engine.getState().getRound() * 1000 + engine.getState().getCurrentPlayerIndex();
                if (turnKey != turnKeyLast) {
                    turnKeyLast = turnKey;
                    attemptedActive.clear();
                }
                if (engine.getState().getRound() > maxRounds) {
                    finishNote = "MAX_ROUNDS_EXCEEDED";
                    break;
                }
                if (driverSteps >= maxSteps) {
                    finishNote = "MAX_STEPS_EXCEEDED";
                    break;
                }
                if (engine.getResolutionStack().size() > 0) {
                    engine.drainResolutionStack();
                    driverSteps++;
                    refreshSnapshot();
                    continue;
                }
                if (engine.hasPendingSha()) {
                    handleLegacyPendingSha();
                    driverSteps++;
                    refreshSnapshot();
                    continue;
                }
                if (engine.isDying()) {
                    handleLegacyDying();
                    driverSteps++;
                    refreshSnapshot();
                    continue;
                }
                Phase phase = engine.getState().getPhase();
                Player cur = engine.getState().getCurrentPlayer();
                if (cur.isDead()) {
                    engine.step();
                    playActionsThisPhase = 0;
                    consecutiveErrors = 0;
                    driverSteps++;
                    refreshSnapshot();
                    continue;
                }
                if (phase == Phase.PLAY) {
                    if (playActionsThisPhase >= engine.getConfig().getMaxActionsPerTurn()) {
                        engine.step();
                        playActionsThisPhase = 0;
                        consecutiveErrors = 0;
                        driverSteps++;
                        refreshSnapshot();
                        continue;
                    }
                    playActionsThisPhase++;
                    boolean humanTurn = cur.getSeatId() == viewerSeatId;
                    Request playReq = MatchPlaySupport.buildPlayRequest(engine, cur);
                    if (!humanTurn) {
                        playReq = MatchPlaySupport.withAttemptedFiltered(engine, cur, playReq, attemptedActive);
                    }
                    com.sgsreplica.core.sgs.resolution.PlayerController ctrl =
                            humanTurn ? humanController : aiController;
                    RequestDecision d = ctrl.respond(engine.getState(), playReq);
                    if (MatchPlaySupport.isPassDecision(d)) {
                        engine.step();
                        playActionsThisPhase = 0;
                        consecutiveErrors = 0;
                        actionNotice = "";
                    } else {
                        String[] err = new String[1];
                        boolean acted = MatchPlaySupport.executePlay(engine, cur, d, err);
                        String actionKey = d.getAction() == null ? "" : d.getAction();
                        if (isLimitedActive(actionKey)) {
                            attemptedActive.add(actionKey);
                        }
                        if (acted) {
                            consecutiveErrors = 0;
                            actionNotice = "";
                        } else if (humanTurn) {
                            // 真人误操作：仅提示，不结束阶段、不计 AI 非法（步骤仍受 maxActions 兜底）
                            consecutiveErrors = 0;
                            actionNotice = err[0] != null ? err[0] : "该动作当前不可用，请重新选择";
                        } else {
                            illegalAiAttempts++;
                            consecutiveErrors++;
                            if (consecutiveErrors >= 3) {
                                engine.step();
                                playActionsThisPhase = 0;
                                consecutiveErrors = 0;
                            }
                        }
                    }
                    driverSteps++;
                    refreshSnapshot();
                    continue;
                }
                playActionsThisPhase = 0;
                consecutiveErrors = 0;
                if (phase == Phase.DISCARD) {
                    handleDiscardPhase(cur);
                }
                engine.step();
                engine.drainResolutionStack();
                driverSteps++;
                refreshSnapshot();
            }
        } finally {
            finished = true;
            refreshSnapshot();
            java.util.concurrent.ExecutorService pool = workerPool;
            if (pool != null) {
                pool.shutdown();
            }
        }
    }

    private static boolean isLimitedActive(String action) {
        return switch (action) {
            case "zhiHeng", "fanJian", "jieYin", "qingNang", "liJian", "luanWu", "tiaoXin",
                    "diMeng", "zhiJian", "zhiBa", "convertBingLiang", "jiuChi", "jiXi" -> true;
            default -> false;
        };
    }

    private void handleDiscardPhase(Player cur) {
        for (int passGuard = 0; passGuard < 8; passGuard++) {
            int excess = cur.getHand().size() - engine.getHandLimit(cur);
            if (excess <= 0 || cur.getHand().isEmpty()) {
                return;
            }
            List<Card> handCopy = new ArrayList<>(cur.getHand());
            Request discReq = Request.of(RequestType.CHOOSE_CARDS, cur.getSeatId(), cur.getSeatId(),
                    cur.getSeatId(), handCopy, excess, excess, Map.of("purpose", "discard"));
            RequestDecision d = cur.getSeatId() == viewerSeatId
                    ? humanController.respond(engine.getState(), discReq)
                    : aiController.respond(engine.getState(), discReq);
            List<Integer> uids = new ArrayList<>();
            for (Integer uid : d.getSelectedCardUids()) {
                if (uids.size() < excess && handCopy.stream().anyMatch(c -> c.getUid() == uid) && !uids.contains(uid)) {
                    uids.add(uid);
                }
            }
            for (Card c : handCopy) {
                if (uids.size() >= excess) {
                    break;
                }
                if (!uids.contains(c.getUid())) {
                    uids.add(c.getUid());
                }
            }
            int before = cur.getHand().size();
            engine.discard(uids);
            if (cur.getSeatId() == viewerSeatId) {
                return;
            }
            if (cur.getHand().size() >= before) {
                return;
            }
        }
    }

    private void handleLegacyPendingSha() {
        Player target = findPendingShaTarget();
        if (target != null && target.getHand().stream().anyMatch(Card::isShan)) {
            engine.respondShan();
        } else {
            engine.declineShan();
        }
    }

    private void handleLegacyDying() {
        Player responder = engine.getState().getSeatById(engine.getCurrentPeachResponderSeatId());
        Request r = Request.of(RequestType.PEACH, responder.getSeatId(), responder.getSeatId(),
                engine.getDyingSeatId(), new ArrayList<>(responder.getHand()), 0, 1, Map.of());
        RequestDecision d = responder.getSeatId() == viewerSeatId
                ? humanController.respond(engine.getState(), r)
                : aiController.respond(engine.getState(), r);
        if (!d.getSelectedCardUids().isEmpty() && responder.getHand().stream()
                .anyMatch(c -> c.getUid() == d.getSelectedCardUids().get(0) && c.isTao())) {
            engine.respondTaoInDying();
        } else {
            engine.passPeachInDying();
        }
    }

    private Player findPendingShaTarget() {
        List<GameEvent> hist = engine.getEventBus().getHistory();
        for (int i = hist.size() - 1; i >= 0; i--) {
            if (hist.get(i).getType() == EventType.CARD_TARGETED) {
                return engine.getState().getSeatById(hist.get(i).getTargetSeatId());
            }
        }
        return null;
    }

    private RequestDecision proposeAuto(GameState state, Request req) {
        if (req.getType() == RequestType.PLAY && req.getRequesterSeatId() == viewerSeatId) {
            // 自动真人模式仅给全知/暗置建议控制器提供当前预检请求，意图转换由 UiPlayerController 统一完成
            return autoSuggestAi.respond(state, MatchPlaySupport.withAttemptedFiltered(engine,
                    state.getSeatById(viewerSeatId), req, autoAttempted));
        }
        return autoSuggestAi.respond(state, req);
    }

    private final Set<String> autoAttempted = new HashSet<>();
    private int autoAttemptRound = -1;
    private int autoAttemptTurnIdx = -1;

    private void refreshSnapshot() {
        GameState st = engine.getState();
        int turnIdx = st.getCurrentPlayerIndex();
        if (st.getRound() != autoAttemptRound || turnIdx != autoAttemptTurnIdx) {
            autoAttemptRound = st.getRound();
            autoAttemptTurnIdx = turnIdx;
            autoAttempted.clear();
        }
        boolean revealAll = st.isGameOver();
        List<MatchSnapshot.SeatView> seats = new ArrayList<>();
        for (int i = 0; i < st.getSeats().size(); i++) {
            Player p = st.getSeats().get(i);
            List<MatchSnapshot.CardView> handViews = new ArrayList<>();
            boolean isViewer = p.getSeatId() == viewerSeatId;
            if (isViewer) {
                for (Card c : p.getHand()) {
                    handViews.add(MatchSnapshot.CardView.of(c));
                }
            }
            Map<EquipSlot, MatchSnapshot.CardView> equips = new LinkedHashMap<>();
            for (EquipSlot slot : EquipSlot.values()) {
                p.getEquipment(slot).ifPresent(eq -> equips.put(slot, MatchSnapshot.CardView.of(eq.getCard())));
            }
            List<MatchSnapshot.CardView> judges = new ArrayList<>();
            for (Card c : p.getJudgeArea()) {
                judges.add(MatchSnapshot.CardView.of(c));
            }
            Identity identity = (revealAll || isViewer) ? p.getIdentity() : null;
            boolean hidden = !(revealAll || isViewer);
            seats.add(new MatchSnapshot.SeatView(p.getSeatId(), i,
                    p.getHero() != null ? p.getHero().getGeneralId() : 0,
                    p.getHero() != null ? p.getHero().getName() : "-",
                    p.getCountry(), p.getGender(), p.getHp(), p.getMaxHp(), p.isDead(), p.isChained(),
                    p.getHand().size(), handViews, equips, judges, identity, hidden,
                    p.getHero() != null ? p.getHero().getSkillIds() : List.of()));
        }
        MatchSnapshot.CardView topDiscard = st.getDiscardPile().isEmpty() ? null
                : MatchSnapshot.CardView.of(st.getDiscardPile().get(st.getDiscardPile().size() - 1));
        MatchSnapshot.PromptView prompt = buildPromptView(st);
        IntentMachine machine = humanController.getActiveMachine();
        List<Integer> selCards = machine != null ? machine.getDraftCardUids() : List.of();
        List<Integer> selTargets = machine != null ? machine.getDraftTargetSeatIds() : List.of();
        String notice = machine != null && !machine.getNotice().isEmpty() ? machine.getNotice()
                : (!actionNotice.isEmpty() ? actionNotice : finishNote);

        List<String> logs = formatLogs(st, revealAll);
        revision++;
        snapshot = new MatchSnapshot(revision, st.getRound(), st.getPhase(), st.getCurrentPlayer().getSeatId(),
                turnIdx, viewerSeatId, st.isGameOver(), st.isGameOver() ? st.getWinner() : null,
                st.isGameOver() ? MatchSnapshot.winnerCampOf(st.getWinner()) : "",
                st.isGameOver() ? st.getGameOverReason() : "", finishNote,
                st.getDrawPile().size(), st.getDiscardPile().size(), topDiscard, seats, logs, prompt,
                selCards, selTargets, notice, illegalAiAttempts, humanController.isAutoPlay());
    }

    private MatchSnapshot.PromptView buildPromptView(GameState st) {
        Request active = humanController.getActiveRequest();
        if (active == null) {
            Player cur = st.getCurrentPlayer();
            String hint = st.isGameOver() ? "对局已结束"
                    : "轮到座位 " + cur.getSeatId() + " · " + MatchSnapshot.phaseLabel(st.getPhase());
            return new MatchSnapshot.PromptView(false, -1, "", "", 0, 0, Set.of(), hint, Map.of());
        }
        Set<Integer> uids = new HashSet<>();
        for (Card c : active.getCandidates()) {
            uids.add(c.getUid());
        }
        String purpose = active.getContext().getOrDefault("purpose", "");
        String title = describePrompt(active, purpose);
        return new MatchSnapshot.PromptView(true, active.getRequesterSeatId(), active.getType().name(), purpose,
                active.getMinCount(), active.getMaxCount(), uids, title, active.getContext());
    }

    private static String describePrompt(Request req, String purpose) {
        if ("fanjian_suit".equals(purpose)) {
            return "【反间】请选择一种花色（黑桃/红桃/梅花/方块）后确认";
        }
        if ("yaoWu_choice".equals(purpose)) {
            return "【耀武】请选择：回血 1 点（需已受伤）或摸 1 张牌";
        }
        if ("liuli_target".equals(purpose)) {
            return "【流离】请选择一名合法目标座位后点确定";
        }
        if ("hujia".equals(purpose)) {
            return "主公技【护驾】：请选择手牌【闪】代主公打出，或取消";
        }
        if ("jijiang".equals(purpose)) {
            return "主公技【激将】：请选择手牌【杀】代主公打出，或取消";
        }
        if ("bagua".equals(purpose)) {
            return "装备【八卦阵】：是否判定（确定发动 / 取消跳过）";
        }
        return switch (req.getType()) {
            case PLAY -> "出牌阶段：选牌与目标后点出牌/对应技能，或点结束阶段";
            case SHAN -> "请打出【闪】响应杀/万箭（可选 " + req.getMaxCount() + " 张），或结束/取消跳过";
            case SHA -> "请打出【杀】响应，或取消跳过";
            case PEACH -> "濒死求桃：请打出【桃】" + ("true".equals(req.getContext().get("canUseJiu")) ? "或酒自救" : "") + "，或取消";
            case NULLIFICATION -> "无懈可击窗口：打出【无懈可击】或取消跳过";
            case CHOOSE_CARDS -> "请选择 " + req.getMinCount() + "~" + req.getMaxCount() + " 张牌后确定"
                    + ("discard".equals(purpose) ? "（弃牌阶段超出手牌上限）" : "");
            case CONFIRM -> "是否发动当前技能/效果？（确定发动 / 取消放弃）";
        };
    }

    private List<String> formatLogs(GameState st, boolean revealAll) {
        List<GameEvent> hist = engine.getEventBus().getHistory();
        int from = Math.max(0, hist.size() - 40);
        List<String> out = new ArrayList<>();
        for (int i = from; i < hist.size(); i++) {
            GameEvent ev = hist.get(i);
            String line = formatEventLine(st, ev, revealAll);
            if (line != null && !line.isEmpty()) {
                out.add(line);
            }
        }
        return out;
    }

    private static String formatEventLine(GameState st, GameEvent ev, boolean revealAll) {
        String actor = "座位" + ev.getActorSeatId();
        String target = "座位" + ev.getTargetSeatId();
        String cardName = ev.getCard() != null ? ev.getCard().getName() : "";
        return switch (ev.getType()) {
            case GAME_INIT -> "对局开始，共 " + st.getSeats().size() + " 名角色";
            case TURN_START -> "—— 回合开始：" + actor + " ——";
            case PHASE_START -> "true".equals(ev.getAttributes().get("skipped")) ? null
                    : actor + " 进入 " + phaseName(ev.getAttributes().get("phase"));
            case CARD_DRAW -> actor + " 摸了 " + ev.getValue() + " 张牌";
            case CARD_USE -> actor + " 使用【" + cardName + "】"
                    + (ev.getTargetSeatId() > 0 ? " -> " + target : "");
            case CARD_PLAY -> "  打出/弃置【" + cardName + "】（" + actor + "）";
            case DAMAGE -> target + " 受到 " + ev.getValue() + " 点伤害"
                    + (ev.getActorSeatId() > 0 ? "（来源 " + actor + "）" : "");
            case CARD_DODGED -> target + " 抵消了【杀】";
            case CARD_CANCELLED -> "【" + cardName + "】被无懈抵消（对 " + target + " 不生效）";
            case DYING_START -> target + " 进入濒死，求桃！";
            case DYING_END -> "濒死结束（" + ("true".equals(ev.getAttributes().get("saved")) ? "救回" : "未救回") + "）";
            case JUDGE_FLIP -> actor + " 判定翻开【" + cardName + "】";
            case PLAYER_DEATH -> actor + " 阵亡" + (revealAll
                    ? "（身份：" + MatchSnapshot.identityLabel(st.getSeatById(ev.getActorSeatId()).getIdentity()) + "）"
                    : "（身份对局结束后揭示）");
            case EQUIP_CHANGE -> "  " + actor + " 装备变动：" + cardName;
            case SKILL_TRIGGER -> ev.getCard() != null && ev.getCard().getUid() <= 0 ? null
                    : actor + " 触发技能【" + ev.getAttributes().getOrDefault("skillName", cardName) + "】";
            case CARD_GIVE -> actor + " 交给 " + target + " " + ev.getValue() + " 张牌";
            case GAME_OVER -> "对局结束：" + ev.getAttributes().toString();
            default -> null;
        };
    }

    private static String phaseName(String raw) {
        if (raw == null) {
            return "-";
        }
        try {
            return MatchSnapshot.phaseLabel(Phase.valueOf(raw));
        } catch (IllegalArgumentException e) {
            return raw;
        }
    }

}
