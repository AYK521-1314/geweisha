package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.resolution.PlayerController;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.Map;

/**
 * M3-1 自对局运行器：无 UI、无 libGDX，使用确定性 AI 驱动完整对局。
 *
 * <p>具备双重硬上限：总轮数上限（config.getMaxRounds）与单局驱动步数上限（maxStepsPerGame），
 * 超限立即以 finishedNormally=false 退出并记原因，绝不死循环。
 */
public final class SelfPlayRunner {
    private static final java.util.logging.Logger LOGGER =
            java.util.logging.Logger.getLogger(SelfPlayRunner.class.getName());

    public static final long DEFAULT_BASE_SEED = 20261228L;

    private SelfPlayRunner() {
    }

    /** 单局结果摘要（含终局状态 trace 与事件流摘要哈希，用于同种子一致性比对）。 */
    public record GameOutcome(long seed, boolean finishedNormally, Identity winner, String winnerCamp,
                              String reason, int rounds, long driverSteps, long engineStepCalls,
                              int eventCount, int maxStackDepth, String traceHash, String stateTrace,
                              int illegalAiAttempts) {
    }

    /** 批量自对局统计。 */
    public static final class BatchStats {
        public final int games;
        public int finishedNormallyCount;
        public int exceptionCount;
        public int maxRoundsExceededCount;
        public int maxStepsExceededCount;
        public int illegalAiAttemptsTotal;
        public long totalDriverSteps;
        public long totalRounds;
        public long maxObservedSteps;
        public int maxObservedRounds;
        public int maxStackDepthObserved;
        public final Map<String, Integer> winnerCampCounts = new LinkedHashMap<>();
        public final List<String> failureDetails = new ArrayList<>();
        public final List<String> stateTraces = new ArrayList<>();
        public final List<String> traceHashes = new ArrayList<>();

        public BatchStats(int games) {
            this.games = games;
            winnerCampCounts.put("主忠方", 0);
            winnerCampCounts.put("反贼方", 0);
            winnerCampCounts.put("内奸", 0);
        }

        public double avgSteps() {
            return games == 0 ? 0.0 : (double) totalDriverSteps / games;
        }

        public double avgRounds() {
            return games == 0 ? 0.0 : (double) totalRounds / games;
        }

        public double winRateOf(String camp) {
            int c = finishedNormallyCount == 0 ? games : finishedNormallyCount;
            return games == 0 ? 0.0 : (double) winnerCampCounts.getOrDefault(camp, 0) / c;
        }

        public void record(GameOutcome o) {
            if (o.finishedNormally()) {
                finishedNormallyCount++;
                winnerCampCounts.merge(o.winnerCamp(), 1, Integer::sum);
            } else if ("MAX_ROUNDS_EXCEEDED".equals(o.reason())) {
                maxRoundsExceededCount++;
            } else if ("MAX_STEPS_EXCEEDED".equals(o.reason())) {
                maxStepsExceededCount++;
            }
            totalDriverSteps += o.driverSteps();
            totalRounds += o.rounds();
            if (o.driverSteps() > maxObservedSteps) {
                maxObservedSteps = o.driverSteps();
            }
            if (o.rounds() > maxObservedRounds) {
                maxObservedRounds = o.rounds();
            }
            maxStackDepthObserved = Math.max(maxStackDepthObserved, o.maxStackDepth());
            illegalAiAttemptsTotal += o.illegalAiAttempts();
            stateTraces.add(o.stateTrace());
            traceHashes.add(o.traceHash());
        }

        public String summaryLine() {
            return String.format(java.util.Locale.ROOT,
                    "games=%d finished=%d exception=%d maxRoundsExceeded=%d maxStepsExceeded=%d "
                            + "avgSteps=%.2f maxSteps=%d avgRounds=%.2f maxRounds=%d "
                            + "maxStackDepth=%d aiIllegal=%d wins=%s",
                    games, finishedNormallyCount, exceptionCount, maxRoundsExceededCount, maxStepsExceededCount,
                    avgSteps(), maxObservedSteps, avgRounds(), maxObservedRounds, maxStackDepthObserved,
                    illegalAiAttemptsTotal, winnerCampCounts);
        }
    }

    /** 单局自对局（任何引擎异常直接向上抛出，方便测试捕获真实缺陷）。 */
    public static GameOutcome runGame(GameConfig config) {
        return runGame(config, AiPlayerController.SHARED);
    }

    public static GameOutcome runGame(GameConfig config, PlayerController controller) {
        return runGame(config, controller, null, null);
    }

    /** 军争牌堆/风火武将池自对局重载（deckOverride 或 heroPool 为 null 时走原默认路径，默认行为完全不变）。 */
    public static GameOutcome runGame(GameConfig config, PlayerController controller,
                                      List<Card> deckOverride, List<Hero> heroPool) {
        return runGame(config, controller, deckOverride, heroPool, null);
    }

    /** 带终局检视器的重载（供诊断与验收抽查最终引擎状态；null 时无任何额外动作）。 */
    public static GameOutcome runGame(GameConfig config, PlayerController controller,
                                      List<Card> deckOverride, List<Hero> heroPool,
                                      java.util.function.Consumer<GameEngine> endInspector) {
        GameEngine engine = new GameEngine(config);
        List<Hero> heroes;
        if (heroPool == null) {
            heroes = StandardHeroes.deal(config.getPlayerCount(), config.getSeed());
        } else {
            List<Hero> shuffled = new ArrayList<>(heroPool);
            Collections.shuffle(shuffled, new Random(config.getSeed() ^ 0x51A7B11L));
            heroes = new ArrayList<>(shuffled.subList(0, Math.min(config.getPlayerCount(), shuffled.size())));
        }
        engine.initGame(heroes, deckOverride != null ? new ArrayList<>(deckOverride) : StandardDeck.build());
        for (Player p : engine.getState().getSeats()) {
            engine.setController(p.getSeatId(), controller);
        }

        long maxSteps = maxStepsPerGame(config);
        long driverSteps = 0;
        long engineStepCalls = 0;
        int playActionsThisPhase = 0;
        int consecutiveErrors = 0;
        int illegalAiAttempts = 0;
        int turnKeyLast = -1;
        Set<String> attemptedActive = new java.util.HashSet<>();

        while (!engine.getState().isGameOver()) {
            int turnKey = engine.getState().getRound() * 1000 + engine.getState().getCurrentPlayerIndex();
            if (turnKey != turnKeyLast) {
                turnKeyLast = turnKey;
                attemptedActive.clear();
            }
            if (engine.getState().getRound() > config.getMaxRounds()) {
                inspectNonNormal(engine, endInspector);
                return outcomeOf(engine, config.getSeed(), false, "MAX_ROUNDS_EXCEEDED",
                        driverSteps, engineStepCalls, illegalAiAttempts);
            }
            if (driverSteps >= maxSteps) {
                return outcomeOf(engine, config.getSeed(), false, "MAX_STEPS_EXCEEDED",
                        driverSteps, engineStepCalls, illegalAiAttempts);
            }

            if (engine.getResolutionStack().size() > 0) {
                engine.drainResolutionStack();
                driverSteps++;
                continue;
            }
            if (engine.hasPendingSha()) {
                Player target = findPendingShaTarget(engine);
                if (target != null && target.getHand().stream().anyMatch(Card::isShan)) {
                    engine.respondShan();
                } else {
                    engine.declineShan();
                }
                driverSteps++;
                continue;
            }
            if (engine.isDying()) {
                Player responder = engine.getState().getSeatById(engine.getCurrentPeachResponderSeatId());
                Request r = Request.of(RequestType.PEACH, responder.getSeatId(), responder.getSeatId(),
                        engine.getDyingSeatId(), new ArrayList<>(responder.getHand()), 0, 1, Map.of());
                RequestDecision d = engine.askController(responder.getSeatId(), r);
                if (!d.isPass() && responder.getHand().stream().anyMatch(
                        c -> c.getUid() == d.getSelectedCardUids().get(0)
                        && c.isTao())) {
                    engine.respondTaoInDying();
                } else {
                    engine.passPeachInDying();
                }
                driverSteps++;
                continue;
            }

            Phase phase = engine.getState().getPhase();
            Player cur = engine.getState().getCurrentPlayer();
            if (cur.isDead()) {
                engine.step();
                engineStepCalls++;
                playActionsThisPhase = 0;
                consecutiveErrors = 0;
                driverSteps++;
                continue;
            }
            if (phase == Phase.PLAY) {
                if (playActionsThisPhase >= config.getMaxActionsPerTurn()) {
                    engine.step();
                    engineStepCalls++;
                    playActionsThisPhase = 0;
                    consecutiveErrors = 0;
                    driverSteps++;
                    continue;
                }
                playActionsThisPhase++;
                List<Card> handCopy = new ArrayList<>(cur.getHand());
                boolean hasZhangba = cur.getEquipment(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON)
                        .map(eq -> eq.getCard().getSpellId() == 27).orElse(false);
                List<Card> convSha = engine.queryConvertibleMaterials(cur, Card.SPELL_SHA, "play");
                List<Card> playCandidates = new ArrayList<>(engine.cardsInHandAndEquip(cur));
                for (Card cc : convSha) {
                    if (playCandidates.stream().noneMatch(x -> x.getUid() == cc.getUid())) {
                        playCandidates.add(cc);
                    }
                }
                if (cur.getActiveGeneralSkillIds().contains(139)) {
                    for (Card tc : cur.getOutsideCardsForSkill(123)) {
                        if (playCandidates.stream().noneMatch(x -> x.getUid() == tc.getUid())) {
                            playCandidates.add(tc);
                        }
                    }
                }
                StringBuilder convSb = new StringBuilder();
                for (int i = 0; i < convSha.size(); i++) {
                    if (i > 0) {
                        convSb.append(',');
                    }
                    convSb.append(convSha.get(i).getUid());
                }
                boolean canRende = cur.getHero().getSkillIds().contains(31) && !handCopy.isEmpty()
                        && hasOtherAlive(engine, cur);
                boolean multiSkillPossible = (heroSkillsPre(cur, 53) || heroSkillsPre(cur, 69))
                        && handCopy.size() >= 2;
                int playMax = Math.max(Math.max(hasZhangba ? 2 : 1, multiSkillPossible ? 2 : 1),
                        canRende ? Math.max(1, Math.min(handCopy.size(), 4)) : 1);
                Map<String, String> playAttrs = new java.util.LinkedHashMap<>();
                playAttrs.put("round", String.valueOf(engine.getState().getRound()));
                playAttrs.put("convShaUids", convSb.toString());
                playAttrs.put("canRende", String.valueOf(canRende));
                Card shaProbe = new Card(0, 0, Card.SPELL_SHA, "杀",
                        com.sgsreplica.core.sgs.model.Suit.CLUB, 7);
                Card duelProbe = new Card(0, 0, Card.SPELL_JUEDOU, "决斗",
                        com.sgsreplica.core.sgs.model.Suit.CLUB, 1);
                String shaTargets = legalTargetCsv(engine, cur, shaProbe);
                playAttrs.put("shaTargetSeats", shaTargets);
                playAttrs.put("duelTargetSeats", legalTargetCsv(engine, cur, duelProbe));
                putAreaTrickTargetAttrs(engine, cur, playAttrs);
                List<Integer> heroSkills = cur.getHero() != null ? cur.getHero().getSkillIds() : List.of();
                boolean lianNu = cur.getEquipment(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON)
                        .map(eq -> eq.getCard().getSpellId() == 23).orElse(false);
                int shaLimitNow = lianNu ? Integer.MAX_VALUE : 1;
                playAttrs.put("canZhiHeng", String.valueOf(heroSkills.contains(53)
                        && !engine.cardsInHandAndEquip(cur).isEmpty()
                        && !attemptedActive.contains("zhiHeng")));
                playAttrs.put("canFanJian", String.valueOf(heroSkills.contains(56)
                        && !handCopy.isEmpty() && !attemptedActive.contains("fanJian")));
                playAttrs.put("fanJianTargetSeats", otherAliveCsv(engine, cur));
                playAttrs.put("canJieYin", String.valueOf(heroSkills.contains(69)
                        && handCopy.size() >= 2 && !attemptedActive.contains("jieYin")));
                playAttrs.put("jieYinTargetSeats", hurtMaleCsv(engine, cur, true, true));
                playAttrs.put("canQingNang", String.valueOf(heroSkills.contains(65)
                        && !handCopy.isEmpty() && !attemptedActive.contains("qingNang")
                        && hasHurtAtLeastTwo(engine, cur)));
                playAttrs.put("qingNangTargetSeats", hurtMaleCsv(engine, cur, false, false));
                String liJianSeats = maleCsv(engine, cur);
                boolean canLiJian = heroSkills.contains(68)
                        && !handCopy.isEmpty()
                        && !attemptedActive.contains("liJian")
                        && csvCount(liJianSeats) >= 2;
                playAttrs.put("canLiJian", String.valueOf(canLiJian));
                playAttrs.put("liJianTargetSeats", liJianSeats);
                if (canLiJian) {
                    List<Card> pool = engine.cardsInHandAndEquip(cur);
                    Card handCost = handCopy.isEmpty() ? pool.get(0) : handCopy.get(0);
                    playAttrs.put("lijianCostUid", String.valueOf(handCost.getUid()));
                }
                playAttrs.put("canJiJiangPlay", String.valueOf(heroSkills.contains(32)
                        && cur.getIdentity() == Identity.LORD
                        && cur.getTurnFlags().getShaUsed() < shaLimitNow
                        && !shaTargets.isEmpty() && hasCountryMate(engine, cur, 2)));
                playAttrs.put("canKuRou", String.valueOf(heroSkills.contains(62) && cur.getHp() >= 3));
                if (heroSkills.contains(57)) {
                    putConvertedSkillAttrs(engine, cur, Card.SPELL_GUOHE, "qiXi", playAttrs);
                }
                if (heroSkills.contains(60)) {
                    putConvertedSkillAttrs(engine, cur, Card.SPELL_LEBU, "guoSe", playAttrs);
                }
                if (hasWindFireActive(cur)) {
                    com.sgsreplica.core.sgs.session.MatchPlaySupport.putWindFireActiveAttrs(
                            engine, cur, playAttrs, attemptedActive);
                }
                com.sgsreplica.core.sgs.session.MatchPlaySupport.putLinShanActiveAttrs(
                        engine, cur, playAttrs, attemptedActive);
                com.sgsreplica.core.sgs.session.MatchPlaySupport.putYinLeiActiveAttrs(
                        engine, cur, playAttrs, attemptedActive);
                com.sgsreplica.core.sgs.session.MatchPlaySupport.putShenActiveAttrs(
                        engine, cur, playAttrs, attemptedActive);
                com.sgsreplica.core.sgs.session.MatchPlaySupport.putShenFourActiveAttrs(
                        engine, cur, playAttrs, attemptedActive);
                com.sgsreplica.core.sgs.session.MatchPlaySupport.putB20ActiveAttrs(
                        engine, cur, playAttrs, attemptedActive);
                com.sgsreplica.core.sgs.session.MatchPlaySupport.putB2Pack1ActiveAttrs(
                        engine, cur, playAttrs, attemptedActive);
                com.sgsreplica.core.sgs.session.MatchPlaySupport.putB2P02ActiveAttrs(
                        engine, cur, playAttrs, attemptedActive);
                Request playReq = Request.of(RequestType.PLAY, cur.getSeatId(), cur.getSeatId(), 0,
                        playCandidates, 0, playMax, playAttrs);
                RequestDecision d = engine.askController(cur.getSeatId(), playReq);
                if (d.isPass() && (d.getAction() == null || "pass".equals(d.getAction()))) {
                    engine.step();
                    engineStepCalls++;
                    playActionsThisPhase = 0;
                    consecutiveErrors = 0;
                } else {
                    try {
                        boolean acted = true;
                        if ("recast".equals(d.getAction())) {
                            engine.recastCard(d.getSelectedCardUids().get(0));
                        } else if ("zhangba".equals(d.getAction()) && d.getSelectedCardUids().size() == 2) {
                            engine.playVirtualSha(d.getSelectedCardUids(), d.getTargetSeatIds());
                        } else if ("zhangba".equals(d.getAction())) {
                            attemptedActive.add("zhangba");
                            acted = false;
                        } else if ("convert".equals(d.getAction())) {
                            if (engine.canPlayConvertedCard(Card.SPELL_SHA, d.getSelectedCardUids(),
                                    d.getTargetSeatIds())) {
                                engine.playConvertedCard(Card.SPELL_SHA, d.getSelectedCardUids(),
                                        d.getTargetSeatIds());
                            } else {
                                acted = false;
                            }
                        } else if ("renDe".equals(d.getAction())) {
                            acted = engine.triggerActiveSkill(cur.getSeatId(), "renDe",
                                    d.getTargetSeatIds(), d.getSelectedCardUids());
                        } else if ("zhiHeng".equals(d.getAction())) {
                            attemptedActive.add("zhiHeng");
                            acted = engine.triggerActiveSkill(cur.getSeatId(), "zhiHeng",
                                    List.of(), d.getSelectedCardUids());
                        } else if ("fanJian".equals(d.getAction())) {
                            attemptedActive.add("fanJian");
                            acted = engine.triggerActiveSkill(cur.getSeatId(), "fanJian",
                                    d.getTargetSeatIds(), null);
                        } else if ("jieYin".equals(d.getAction())) {
                            attemptedActive.add("jieYin");
                            acted = engine.triggerActiveSkill(cur.getSeatId(), "jieYin",
                                    d.getTargetSeatIds(), d.getSelectedCardUids());
                        } else if ("qingNang".equals(d.getAction())) {
                            attemptedActive.add("qingNang");
                            acted = engine.triggerActiveSkill(cur.getSeatId(), "qingNang",
                                    d.getTargetSeatIds(), d.getSelectedCardUids());
                        } else if ("liJian".equals(d.getAction())) {
                            attemptedActive.add("liJian");
                            acted = engine.triggerActiveSkill(cur.getSeatId(), "liJian",
                                    d.getTargetSeatIds(), d.getSelectedCardUids());
                        } else if ("kuRou".equals(d.getAction())) {
                            acted = engine.triggerActiveSkill(cur.getSeatId(), "kuRou", List.of(), null);
                        } else if ("qiangXi".equals(d.getAction()) || "qiMou".equals(d.getAction())
                                || "quHu".equals(d.getAction()) || "tianYi".equals(d.getAction())) {
                            attemptedActive.add(d.getAction());
                            acted = engine.triggerActiveSkill(cur.getSeatId(), d.getAction(),
                                    d.getTargetSeatIds(), List.of());
                        } else if ("convertBingLiang".equals(d.getAction())) {
                            attemptedActive.add("convertBingLiang");
                            acted = tryPlayConverted(engine, Card.SPELL_BINGLIANG, d);
                        } else if ("jiuChi".equals(d.getAction())) {
                            attemptedActive.add("jiuChi");
                            acted = tryPlayConverted(engine, Card.SPELL_JIU, d);
                        } else if ("jiXi".equals(d.getAction())) {
                            attemptedActive.add("jiXi");
                            acted = tryPlayConverted(engine, Card.SPELL_SHUNSHOU, d);
                        } else if ("luanWu".equals(d.getAction()) || "tiaoXin".equals(d.getAction())
                                || "diMeng".equals(d.getAction()) || "zhiJian".equals(d.getAction())
                                || "zhiBa".equals(d.getAction())) {
                            attemptedActive.add(d.getAction());
                            acted = engine.triggerActiveSkill(cur.getSeatId(), d.getAction(),
                                    d.getTargetSeatIds(), d.getSelectedCardUids());
                        } else if ("guHuoPlay".equals(d.getAction())) {
                            attemptedActive.add("guHuo");
                            acted = tryPlayConverted(engine, Card.SPELL_SHA, d);
                        } else if ("luanJi".equals(d.getAction())) {
                            attemptedActive.add("luanJi");
                            acted = tryPlayConverted(engine, Card.SPELL_WANJIAN, d);
                        } else if ("huoJi".equals(d.getAction())) {
                            attemptedActive.add("huoJi");
                            acted = tryPlayConverted(engine, Card.SPELL_HUOGONG, d);
                        } else if ("jiJiangSha".equals(d.getAction())) {
                            acted = engine.tryPlayLordProxySha(d.getTargetSeatIds());
                        } else if ("convertGuohe".equals(d.getAction())) {
                            acted = tryPlayConverted(engine, Card.SPELL_GUOHE, d);
                        } else if ("convertLebu".equals(d.getAction())) {
                            acted = tryPlayConverted(engine, Card.SPELL_LEBU, d);
                        } else if ("sn_convert_sha".equals(d.getAction())) {
                            attemptedActive.add(d.getAction());
                            acted = tryPlayConverted(engine, Card.SPELL_SHA, d);
                        } else if ("b20_quzhou".equals(d.getAction())) {
                            attemptedActive.add("b20_quzhou");
                            acted = engine.triggerActiveSkill(cur.getSeatId(), "b20_quzhou",
                                    List.of(), List.of());
                        } else if (com.sgsreplica.core.sgs.skill.B2SkillIds.GU_SHE_ACTION.equals(d.getAction())) {
                            attemptedActive.add(com.sgsreplica.core.sgs.skill.B2SkillIds.GU_SHE_ACTION);
                            acted = engine.triggerActiveSkill(cur.getSeatId(),
                                    com.sgsreplica.core.sgs.skill.B2SkillIds.GU_SHE_ACTION, List.of(), List.of());
                        } else if (d.getAction().startsWith("yl_") || d.getAction().startsWith("sn_")) {
                            attemptedActive.add(d.getAction());
                            acted = engine.triggerActiveSkill(cur.getSeatId(), d.getAction(),
                                    d.getTargetSeatIds(), d.getSelectedCardUids());
                        } else if (d.getSelectedCardUids().size() == 1) {
                            engine.playCard(d.getSelectedCardUids().get(0), d.getTargetSeatIds());
                        } else {
                            acted = false;
                        }
                        if (acted) {
                            consecutiveErrors = 0;
                        } else {
                            consecutiveErrors++;
                            if (consecutiveErrors >= 3) {
                                engine.step();
                                engineStepCalls++;
                                playActionsThisPhase = 0;
                                consecutiveErrors = 0;
                            }
                        }
                    } catch (IllegalArgumentException | IllegalStateException ex) {
                        illegalAiAttempts++;
                        consecutiveErrors++;
                        if (consecutiveErrors >= 3) {
                            engine.step();
                            engineStepCalls++;
                            playActionsThisPhase = 0;
                            consecutiveErrors = 0;
                        }
                    }
                    if (engine.consumeEndPlayPhaseEarly()) {
                        engine.step();
                        engineStepCalls++;
                        playActionsThisPhase = 0;
                        consecutiveErrors = 0;
                    }
                }
                driverSteps++;
                continue;
            }

            playActionsThisPhase = 0;
            consecutiveErrors = 0;
            if (phase == Phase.DISCARD) {
                int stalledDiscardPasses = 0;
                for (int passGuard = 0; passGuard < 64; passGuard++) {
                    int handSizeBeforePass = cur.getHand().size();
                    int excess = engine.countHandCardsForLimit(cur) - engine.getHandLimit(cur);
                    if (excess <= 0 || cur.getHand().isEmpty() || cur.isDead()) {
                        break;
                    }
                    List<Card> handCopy = new ArrayList<>(cur.getHand());
                    Request discReq = Request.of(RequestType.CHOOSE_CARDS, cur.getSeatId(), cur.getSeatId(),
                            cur.getSeatId(), handCopy, excess, excess, Map.of("purpose", "discard"));
                    RequestDecision d = engine.askController(cur.getSeatId(), discReq);
                    List<Integer> uids = new ArrayList<>(d.getSelectedCardUids());
                    if (uids.size() < excess) {
                        for (Card c : handCopy) {
                            if (!uids.contains(c.getUid())) {
                                uids.add(c.getUid());
                                if (uids.size() >= excess) {
                                    break;
                                }
                            }
                        }
                    }
                    engine.discard(uids);
                    if (excess > 0 && cur.getHand().size() >= handSizeBeforePass) {
                        stalledDiscardPasses++;
                    } else {
                        stalledDiscardPasses = 0;
                    }
                }
                if (stalledDiscardPasses >= 3) {
                    engine.forceTrimOverflowHand(cur, "discard_driver_trim");
                }
            }
            engine.step();
            engineStepCalls++;
            driverSteps++;
        }

        if (endInspector != null) {
            endInspector.accept(engine);
        }
        return outcomeOf(engine, config.getSeed(), true, engine.getState().getGameOverReason(),
                driverSteps, engineStepCalls, illegalAiAttempts);
    }

    private static void inspectNonNormal(GameEngine engine, java.util.function.Consumer<GameEngine> cb) {
        if (cb != null) {
            cb.accept(engine);
        }
    }

    /** 批量跑 n 局：种子固定为 baseSeed + i；引擎级未捕获异常计 exceptionCount 并记录详情（不静默吞掉）。 */
    public static BatchStats runBatch(int games, long baseSeed, int playerCount) {
        BatchStats stats = new BatchStats(games);
        for (int i = 0; i < games; i++) {
            long seed = baseSeed + i;
            GameConfig cfg = GameConfig.standard5(seed);
            try {
                GameOutcome o = runGame(cfg);
                stats.record(o);
            } catch (RuntimeException | Error ex) {
                stats.exceptionCount++;
                stats.failureDetails.add(
                        "seed=" + seed + " ex=" + ex.getClass().getSimpleName() + ": " + ex.getMessage());

            }
        }
        return stats;
    }

    /** B1-1 新基线批量：军争 160 牌堆 + 风火/标准 42 将池随机发将自对局。 */
    public static BatchStats runJunZhengBatch(int games, long baseSeed, List<Hero> heroPool) {
        BatchStats stats = new BatchStats(games);
        for (int i = 0; i < games; i++) {
            long seed = baseSeed + i;
            try {
                GameOutcome o = runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                        com.sgsreplica.core.sgs.ai.StandardDeck.buildWithJunZheng(), heroPool);
                stats.record(o);
            } catch (RuntimeException | Error ex) {
                stats.exceptionCount++;
                stats.failureDetails.add("seed=" + seed + " ex=" + ex.getClass().getSimpleName()
                        + ": " + ex.getMessage());
            }
        }
        return stats;
    }

    /** 批量跑 n 局并指定统一 PlayerController（M3-3 用于暗置 AI 自对局胜率对比；默认 runBatch 行为不变）。 */
    public static BatchStats runBatch(int games, long baseSeed, int playerCount, PlayerController controller) {
        BatchStats stats = new BatchStats(games);
        for (int i = 0; i < games; i++) {
            long seed = baseSeed + i;
            GameConfig cfg = GameConfig.standard5(seed);
            try {
                GameOutcome o = runGame(cfg, controller);
                stats.record(o);
            } catch (RuntimeException | Error ex) {
                stats.exceptionCount++;
                stats.failureDetails.add("seed=" + seed + " ex=" + ex.getClass().getSimpleName()
                        + ": " + ex.getMessage());
            }
        }
        return stats;
    }

    public static long maxStepsPerGame(GameConfig config) {
        return (long) config.getMaxRounds() * config.getPlayerCount() * (config.getMaxActionsPerTurn() + 16L);
    }

    private static Player findPendingShaTarget(GameEngine engine) {
        List<com.sgsreplica.core.sgs.event.GameEvent> hist = engine.getEventBus().getHistory();
        for (int i = hist.size() - 1; i >= 0; i--) {
            if (hist.get(i).getType() == com.sgsreplica.core.sgs.event.EventType.CARD_TARGETED) {
                return engine.getState().getSeatById(hist.get(i).getTargetSeatId());
            }
        }
        return null;
    }


    private static void putAreaTrickTargetAttrs(GameEngine engine, Player cur,
                                                Map<String, String> playAttrs) {
        Card guoheProbe = new Card(0, 0, Card.SPELL_GUOHE, "过河拆桥",
                com.sgsreplica.core.sgs.model.Suit.CLUB, 3);
        Card shunshouProbe = new Card(0, 0, Card.SPELL_SHUNSHOU, "顺手牵羊",
                com.sgsreplica.core.sgs.model.Suit.DIAMOND, 3);
        Card lebuProbe = new Card(0, 0, Card.SPELL_LEBU, "乐不思蜀",
                com.sgsreplica.core.sgs.model.Suit.HEART, 6);
        StringBuilder guohe = new StringBuilder();
        StringBuilder shunshou = new StringBuilder();
        StringBuilder lebu = new StringBuilder();
        StringBuilder bingLiang = new StringBuilder();
        Card blackShunProbe = new Card(0, 0, Card.SPELL_SHUNSHOU, "顺手牵羊",
                com.sgsreplica.core.sgs.model.Suit.SPADE, 3);
        Card blackLebuProbe = new Card(0, 0, Card.SPELL_LEBU, "乐不思蜀",
                com.sgsreplica.core.sgs.model.Suit.SPADE, 6);
        Card bingProbe = new Card(0, 0, Card.SPELL_BINGLIANG, "兵粮寸断",
                com.sgsreplica.core.sgs.model.Suit.SPADE, 5);
        for (Player t : engine.getState().getSeats()) {
            if (t.isDead() || t.getSeatId() == cur.getSeatId()) {
                continue;
            }
            boolean hasArea = !engine.cardsInAreas(t).isEmpty();
            if (hasArea && !engine.isTargetProhibited(cur, t, guoheProbe)) {
                guohe.append(guohe.length() == 0 ? "" : ",").append(t.getSeatId());
            }
            if (hasArea && !engine.isTargetProhibited(cur, t, shunshouProbe)
                    && !engine.isTargetProhibited(cur, t, blackShunProbe, true)) {
                int sd = com.sgsreplica.core.sgs.rule.DistanceRules.seatDistance(
                        engine.getState(), cur, t, true, false, 0, 0).dis();
                if (sd <= engine.getConfig().getShunshouMaxDistance()
                        || com.sgsreplica.core.sgs.session.MatchPlaySupport.shunshouDistUnlimited(
                                engine, cur, shunshouProbe)) {
                    shunshou.append(shunshou.length() == 0 ? "" : ",").append(t.getSeatId());
                }
            }
            boolean dupLebu = t.getJudgeArea().stream().anyMatch(Card::isLebu);
            if (!dupLebu && !engine.isTargetProhibited(cur, t, lebuProbe)
                    && !engine.isTargetProhibited(cur, t, blackLebuProbe, true)) {
                lebu.append(lebu.length() == 0 ? "" : ",").append(t.getSeatId());
            }
            boolean dupBing = t.getJudgeArea().stream().anyMatch(Card::isBingliang);
            if (!dupBing && !engine.isTargetProhibited(cur, t, bingProbe, true)) {
                bingLiang.append(bingLiang.length() == 0 ? "" : ",").append(t.getSeatId());
            }
        }
        playAttrs.put("guoHeTargetSeats", guohe.toString());
        playAttrs.put("shunshouTargetSeats", shunshou.toString());
        playAttrs.put("lebuTargetSeats", lebu.toString());
        playAttrs.put("bingLiangTargetSeats", bingLiang.toString());
        StringBuilder huoGong = new StringBuilder();
        Card huoProbe = new Card(0, 0, Card.SPELL_HUOGONG, "火攻", com.sgsreplica.core.sgs.model.Suit.HEART, 2);
        for (Player t : engine.getState().getSeats()) {
            if (t.getSeatId() != cur.getSeatId() && !t.isDead() && !t.getHand().isEmpty()
                    && !engine.isTargetProhibited(cur, t, huoProbe, true)) {
                huoGong.append(huoGong.length() == 0 ? "" : ",").append(t.getSeatId());
            }
        }
        playAttrs.put("huoGongTargetSeats", huoGong.toString());
    }

    private static boolean hasWindFireActive(Player p) {
        for (int id : p.getActiveGeneralSkillIds()) {
            if (id == 91 || id == 92 || id == 99 || id == 296 || id == 469 || id == 102 || id == 97 || id == 94) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasHurtAtLeastTwo(GameEngine engine, Player self) {
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getMaxHp() - p.getHp() >= 2 && (p.getSeatId() == self.getSeatId()
                    || isHostileCur(self, p) == false)) {
                return true;
            }
        }
        return false;
    }

    private static boolean heroSkillsPre(Player p, int skillId) {
        return p.getHero() != null && p.getHero().getSkillIds().contains(skillId);
    }

    private static boolean tryPlayConverted(GameEngine engine, int spellId, RequestDecision d) {
        if (d.getSelectedCardUids().isEmpty() || d.getTargetSeatIds().isEmpty()) {
            return false;
        }
        if (!engine.canPlayConvertedCard(spellId, d.getSelectedCardUids(), d.getTargetSeatIds())) {
            return false;
        }
        engine.playConvertedCard(spellId, d.getSelectedCardUids(), d.getTargetSeatIds());
        return true;
    }

    private static void putConvertedSkillAttrs(GameEngine engine, Player cur, int targetSpellId,
                                               String keyPrefix, Map<String, String> playAttrs) {
        List<Card> mats = engine.queryConvertibleMaterials(cur, targetSpellId, "play");
        if (mats.isEmpty()) {
            return;
        }
        mats.sort(java.util.Comparator.comparingInt(Card::getUid));
        for (Card m : mats) {
            List<Player> targets = new ArrayList<>(engine.getState().getSeats());
            targets.sort((a, b) -> {
                boolean ha = isHostileCur(cur, a);
                boolean hb = isHostileCur(cur, b);
                if (ha != hb) {
                    return ha ? -1 : 1;
                }
                return Integer.compare(a.getSeatId(), b.getSeatId());
            });
            for (Player t : targets) {
                if (t.getSeatId() == cur.getSeatId() || t.isDead()) {
                    continue;
                }
                if (targetSpellId == Card.SPELL_GUOHE
                        && t.getHand().size() + t.getEquipmentCount() + t.getJudgeArea().size() == 0) {
                    continue;
                }
                if (engine.canPlayConvertedCard(targetSpellId, List.of(m.getUid()), List.of(t.getSeatId()))) {
                    playAttrs.put(keyPrefix + "Uids", String.valueOf(m.getUid()));
                    playAttrs.put(keyPrefix + "TargetSeat", String.valueOf(t.getSeatId()));
                    return;
                }
            }
        }
    }

    private static boolean isHostileCur(Player cur, Player other) {
        if (cur.getIdentity() == null || other.getIdentity() == null) {
            return false;
        }
        return AiPlayerController.isHostile(null, cur, other);
    }

    private static int csvCount(String csv) {
        return csv == null || csv.isEmpty() ? 0 : csv.split(",").length;
    }

    private static String otherAliveCsv(GameEngine engine, Player self) {
        StringBuilder sb = new StringBuilder();
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != self.getSeatId()) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(p.getSeatId());
            }
        }
        return sb.toString();
    }

    private static String hurtMaleCsv(GameEngine engine, Player self, boolean maleOnly, boolean excludeSelf) {
        StringBuilder sb = new StringBuilder();
        for (Player p : engine.getState().getSeats()) {
            if (p.isDead() || p.getHp() >= p.getMaxHp()) {
                continue;
            }
            if (maleOnly && p.getGender() != 1) {
                continue;
            }
            if (excludeSelf && p.getSeatId() == self.getSeatId()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(p.getSeatId());
        }
        return sb.toString();
    }

    private static String maleCsv(GameEngine engine, Player self) {
        StringBuilder sb = new StringBuilder();
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getGender() == 1 && p.getSeatId() != self.getSeatId()) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(p.getSeatId());
            }
        }
        return sb.toString();
    }

    private static boolean hasCountryMate(GameEngine engine, Player self, int country) {
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != self.getSeatId() && p.getCountry() == country) {
                return true;
            }
        }
        return false;
    }

    private static String legalTargetCsv(GameEngine engine, Player self, Card probe) {
        StringBuilder sb = new StringBuilder();
        for (Player p : engine.getState().getSeats()) {
            if (p.getSeatId() != self.getSeatId() && !p.isDead()
                    && !engine.isTargetProhibited(self, p, probe)) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(p.getSeatId());
            }
        }
        return sb.toString();
    }

    private static boolean hasOtherAlive(GameEngine engine, Player self) {
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != self.getSeatId()) {
                return true;
            }
        }
        return false;
    }

    private static GameOutcome outcomeOf(GameEngine engine, long seed, boolean finished, String reason,
                                         long driverSteps, long engineStepCalls, int illegalAiAttempts) {
        Identity winner = engine.getState().getWinner();
        String camp = winner == Identity.LORD ? "主忠方"
                : (winner == Identity.REBEL ? "反贼方" : (winner == Identity.TRAITOR ? "内奸" : "未分胜负"));
        if (!finished) {
            camp = "未分胜负";
        }
        String traceJoined = String.join("\n", engine.getEventBus().getTraceLines())
                + "\n===STATE===\n" + engine.getState().toTraceString();
        return new GameOutcome(seed, finished, winner, camp, reason,
                engine.getState().getRound(), driverSteps, engineStepCalls,
                engine.getEventBus().getHistory().size(), engine.getResolutionStack().getMaxDepthReached(),
                sha256Hex(traceJoined), engine.getState().toTraceString(), illegalAiAttempts);
    }

    private static String sha256Hex(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) {
                sb.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JDK 缺少 SHA-256", e);
        }
    }

    public static void main(String[] args) {
        int games = 100;
        long seed = DEFAULT_BASE_SEED;
        for (int i = 0; i < args.length - 1; i++) {
            if ("--games".equals(args[i])) {
                games = Integer.parseInt(args[i + 1]);
            } else if ("--seed".equals(args[i])) {
                seed = Long.parseLong(args[i + 1]);
            }
        }
        BatchStats stats = runBatch(games, seed, 5);
        StringBuilder sb = new StringBuilder("M3-1 SELF-PLAY: ").append(stats.summaryLine());
        for (String camp : List.of("主忠方", "反贼方", "内奸")) {
            sb.append('\n').append(String.format(java.util.Locale.ROOT, "winRate[%s]=%.2f%%%n",
                    camp, stats.winRateOf(camp) * 100).strip());
        }
        for (String detail : stats.failureDetails) {
            sb.append("\nFAIL_DETAIL ").append(detail);
        }
        LOGGER.info(sb.toString());
    }
}
