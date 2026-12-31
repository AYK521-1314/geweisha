package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.skill.YinLeiSupport;
import com.sgsreplica.core.sgs.rule.TrickRules;
import com.sgsreplica.core.sgs.resolution.PlayerController;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Map;

/**
 * 确定性简单 AI 控制器（零随机源、无内部可变状态，完全由 GameState + Request 决定输出）。
 *
 * <p>说明：本轮不写武将技能，敌我关系直接读取引擎内身份做全知简化（武将技能与身份暗置在 M3-2/M3-3 接入）。
 * 所有平分比较统一按 cardUid 升序 tie-break，保证同种子完全可复现。
 */
public final class AiPlayerController implements PlayerController {
    /** 全场可共享一个无状态实例（默认全知旧策略，保持 M3-1/M3-2 既有基线不变）。 */
    public static final AiPlayerController SHARED = new AiPlayerController();

    /** true 时走暗置身份策略（FogAiPolicy，不读取任何角色 getIdentity()）；false 为原全知策略。 */
    private final boolean hiddenIdentity;

    /** 默认构造：保持原全知行为，保证既有测试与默认自对局零改动。 */
    public AiPlayerController() {
        this(false);
    }

    /** M3-3 构造：hiddenIdentity=true 用于对局 UI 与暗置胜率对照。 */
    public AiPlayerController(boolean hiddenIdentity) {
        this.hiddenIdentity = hiddenIdentity;
    }

    public boolean isHiddenIdentity() {
        return hiddenIdentity;
    }

    @Override
    public RequestDecision respond(GameState state, Request request) {
        Player me = state.getSeatById(request.getRequesterSeatId());
        if (me == null) {
            return request.getTimeoutDefault();
        }
        if (hiddenIdentity) {
            return FogAiPolicy.decide(state, me, request);
        }
        switch (request.getType()) {
            case PLAY -> {
                return decidePlay(state, me, request);
            }
            case SHAN -> {
                String shanPurpose = request.getContext().getOrDefault("purpose", "");
                if ("hujia".equals(shanPurpose)) {
                    Player lord = state.getSeatById(parsePositiveInt(
                            request.getContext().get("lordSeat"), -1));
                    if (lord == null || !isFriendly(me, lord)) {
                        return RequestDecision.pass();
                    }
                    return shanSelection(request);
                }
                if (shanPurpose.endsWith("_convert")) {
                    return convertResponseDecision(request);
                }
                return request.getCandidates().isEmpty() ? RequestDecision.pass()
                        : shanSelection(request);
            }
            case SHA -> {
                return decideShaResponse(state, me, request);
            }
            case PEACH -> {
                return decidePeachResponse(state, me, request);
            }
            case NULLIFICATION -> {
                return decideNullification(state, me, request);
            }
            case CHOOSE_CARDS -> {
                return decideChooseCards(state, me, request);
            }
            case CONFIRM -> {
                return decideConfirm(state, me, request);
            }
            default -> {
                return RequestDecision.pass();
            }
        }
    }

    private static RequestDecision shanSelection(Request request) {
        List<Card> sorted = new ArrayList<>(request.getCandidates());
        sorted.sort(Comparator.comparingInt(Card::getUid));
        int want = Math.max(1, request.getMaxCount());
        List<Integer> uids = new ArrayList<>();
        for (int i = 0; i < Math.min(want, sorted.size()); i++) {
            uids.add(sorted.get(i).getUid());
        }
        return RequestDecision.ofCards(uids, List.of());
    }

    private RequestDecision decideConfirm(GameState state, Player me, Request request) {
        String purpose = request.getContext().getOrDefault("purpose", "");
        if (purpose.startsWith("sn_opt:")) {
            String key = purpose.substring("sn_opt:".length());
            List<String> opts = new ArrayList<>();
            String rawOpts = request.getContext().getOrDefault("options", "");
            if (!rawOpts.isEmpty()) {
                for (String part : rawOpts.split(",")) {
                    if (!part.isEmpty()) {
                        opts.add(part);
                    }
                }
            }
            if (!opts.isEmpty() && !request.getCandidates().isEmpty()) {
                String preferred = switch (key) {
                    case "wumou" -> "discard";
                    case "qinyin" -> me != null && me.getHp() <= 1 ? "heal" : "lose";
                    case "yeyan" -> "safe";
                    case "cuxi" -> "damage";
                    case "jilue" -> "zhiheng";
                    case "gongxin" -> "discard";
                    default -> opts.get(0);
                };
                String act = opts.contains(preferred) ? preferred : opts.get(0);
                return new RequestDecision(List.of(pickLowestUid(request.getCandidates()).getUid()),
                        List.of(), act);
            }
            return RequestDecision.pass();
        }
        if (purpose.startsWith("yl_") && purpose.endsWith("_opt")) {
            String action = switch (purpose) {
                case "yl_feijun_opt" -> "take_hand";
                case "yl_yili_opt" -> "ju";
                case "yl_kuizhu_opt" -> "draw";
                case "yl_jueyan_opt" -> !me.isEquipSlotAbolished(
                        com.sgsreplica.core.sgs.model.EquipSlot.WEAPON) ? "weapon"
                        : !me.isEquipSlotAbolished(com.sgsreplica.core.sgs.model.EquipSlot.ARMOR)
                            ? "armor"
                            : (!me.isEquipSlotAbolished(com.sgsreplica.core.sgs.model.EquipSlot.HORSE_MINUS)
                                || !me.isEquipSlotAbolished(com.sgsreplica.core.sgs.model.EquipSlot.HORSE_PLUS))
                                ? "horse" : "treasure";
                default -> "opt1";
            };
            return new RequestDecision(List.of(), List.of(), action);
        }
        if (purpose.startsWith("ls_yes:")) {
            return new RequestDecision(List.of(), List.of(), "ok");
        }
        if (purpose.startsWith("ls_seat:") || purpose.startsWith("sn_seat:")) {
            List<Integer> seats = csvInts(request.getContext().get("candidateSeats"));
            Integer chosen = firstHostileSeat(state, me, seats);
            if (chosen == null && !seats.isEmpty()) {
                chosen = seats.get(0);
            }
            return chosen == null ? RequestDecision.pass()
                    : new RequestDecision(List.of(), List.of(chosen), String.valueOf(chosen));
        }
        if (purpose.startsWith("ls_multiSeat:") || purpose.startsWith("sn_multiSeat:")) {
            List<Integer> seats = csvInts(request.getContext().get("candidateSeats"));
            List<Integer> ordered = new ArrayList<>();
            Integer h = firstHostileSeat(state, me, seats);
            if (h != null) {
                ordered.add(h);
            }
            for (Integer sid : seats) {
                if (sid != null && !ordered.contains(sid)) {
                    ordered.add(sid);
                }
            }
            int cap = Math.min(ordered.size(), Math.max(1, parsePositiveInt(request.getContext().get("maxCnt"), 1)));
            return new RequestDecision(List.of(), ordered.subList(0, cap), "ok");
        }
        if ("ls_benghuai_opt".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(), "hp");
        }
        if ("ls_yinghun_opt".equals(purpose) || "ls_zhiJi_opt".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(), "opt1");
        }
        if ("ls_huashen_change".equals(purpose)) {
            return "TURN_START".equals(request.getContext().get("phase"))
                    ? new RequestDecision(List.of(), List.of(), "next") : RequestDecision.pass();
        }
        if ("guhuo_doubt".equals(purpose)) {
            return RequestDecision.pass();
        }
        if ("kuangGu_choice".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(), me.getHp() < me.getMaxHp() ? "heal" : "draw");
        }
        if ("qiMou_hp".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(), "1");
        }
        if ("jushou_option".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(),
                    "true".equals(request.getContext().get("hasEquip")) ? "use" : "discard");
        }
        if ("tianxiang_option".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(), "damage");
        }
        if (Set.of("leiji_target", "tianxiang_target", "shensu_target", "qiangXi_target",
                "quHu_target", "quHu_hurt_target", "jieMing_target", "tianYi_target",
                "jiewei_move_target").contains(purpose)) {
            List<Integer> seats = csvInts(request.getContext().get("candidateSeats"));
            Integer chosen = null;
            if ("jieMing_target".equals(purpose)) {
                for (Integer sid : seats) {
                    Player p = sid == null ? null : state.getSeatById(sid);
                    if (p != null && !p.isDead() && p.getHand().size() < Math.min(p.getMaxHp(), 5)
                            && (p.getSeatId() == me.getSeatId() || isFriendly(me, p))) {
                        chosen = sid;
                        break;
                    }
                }
            }
            if (chosen == null && !"jiewei_move_target".equals(purpose) && !"jieMing_target".equals(purpose)) {
                for (Integer sid : seats) {
                    Player p = sid == null ? null : state.getSeatById(sid);
                    if (p != null && !p.isDead() && isHostile(state, me, p)) {
                        chosen = sid;
                        break;
                    }
                }
            }
            if (chosen == null && !seats.isEmpty()) {
                chosen = seats.get(0);
            }
            return chosen == null ? RequestDecision.pass()
                    : new RequestDecision(List.of(), List.of(chosen), String.valueOf(chosen));
        }
        if (Set.of("shensu_1", "shensu_2", "shensu_3", "jushou", "tianxiang", "fenji", "leiji",
                "guidao", "shuangXiong", "niepan", "jianChu").contains(purpose)) {
            return new RequestDecision(List.of(), List.of(), "ok");
        }
        if ("fanjian_suit".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(), "SPADE");
        }
        if ("yaoWu_choice".equals(purpose)) {
            String act = me.getHp() < me.getMaxHp() ? "heal" : "draw";
            return new RequestDecision(List.of(), List.of(), act);
        }
        if ("liuli_target".equals(purpose)) {
            List<Integer> seats = csvInts(request.getContext().get("candidateSeats"));
            Integer chosen = null;
            for (Integer seatId : seats) {
                Player p = state.getSeatById(seatId);
                if (p != null && !p.isDead() && isHostile(state, me, p)) {
                    chosen = seatId;
                    break;
                }
            }
            if (chosen == null && !seats.isEmpty()) {
                chosen = seats.get(0);
            }
            if (chosen == null) {
                return RequestDecision.pass();
            }
            return new RequestDecision(List.of(), List.of(chosen), String.valueOf(chosen));
        }
        return request.getCandidates().isEmpty() ? RequestDecision.pass()
                : RequestDecision.ofCard(pickLowestUid(request.getCandidates()).getUid());
    }

    private static Integer firstHostileSeat(GameState state, Player me, List<Integer> seats) {
        for (Integer sid : seats) {
            Player p = sid == null ? null : state.getSeatById(sid);
            if (p != null && !p.isDead() && isHostile(state, me, p)) {
                return sid;
            }
        }
        return null;
    }

    private RequestDecision decidePlay(GameState state, Player me, Request request) {
        if (me.isDead() || state.getPhase() != Phase.PLAY || me.getIdentity() == null) {
            return RequestDecision.pass();
        }
        List<Card> hand = new ArrayList<>(me.getHand());
        boolean b2ShaUseBanned = state.getGlobalMark("tm:b2NoShaUse:" + me.getSeatId()) > 0;
        if (com.sgsreplica.core.sgs.skill.YinLeiSupport.isHandUseBanned(state, me.getSeatId())) {
            hand.clear();
        }

        Map<String, String> ylAttrs = request.getContext();
        if (!b2ShaUseBanned && ylAttrs.get("snConvShaUid") != null && !ylAttrs.get("snConvShaUid").isEmpty()
                && ylAttrs.get("snConvShaTargetSeats") != null
                && !ylAttrs.get("snConvShaTargetSeats").isEmpty()) {
            return new RequestDecision(List.of(Integer.parseInt(ylAttrs.get("snConvShaUid"))),
                    List.of(Integer.parseInt(ylAttrs.get("snConvShaTargetSeats").split(",")[0])),
                    "sn_convert_sha");
        }
        if ("true".equals(ylAttrs.get("snGongXin"))) {
            return new RequestDecision(List.of(), List.of(), "sn_gongxin");
        }
        if ("true".equals(ylAttrs.get("snYeYan"))) {
            return new RequestDecision(List.of(), List.of(), "sn_yeyan");
        }
        if ("true".equals(ylAttrs.get("snWuQian"))) {
            return new RequestDecision(List.of(), List.of(), "sn_wuqian");
        }
        if ("true".equals(ylAttrs.get("snShenFen"))) {
            return new RequestDecision(List.of(), List.of(), "sn_shenfen");
        }
        if ("true".equals(ylAttrs.get("snCuiKe"))) {
            return new RequestDecision(List.of(), List.of(), "sn_cuike");
        }
        if ("true".equals(ylAttrs.get("snZhanHuo"))) {
            return new RequestDecision(List.of(), List.of(), "sn_zhanhuo");
        }
        if ("true".equals(ylAttrs.get("snPoXi"))) {
            return new RequestDecision(List.of(), List.of(), "sn_poxi");
        }
        if ("true".equals(ylAttrs.get("snJiLue"))) {
            return new RequestDecision(List.of(), List.of(), "sn_jilue");
        }
        if ("true".equals(ylAttrs.get("snJlZhiheng")) && !hand.isEmpty()) {
            return new RequestDecision(List.of(hand.get(0).getUid()), List.of(), "sn_jlzhiheng");
        }
        String[][] sn4Map = {
                {"sn4PingXiang", "sn_pingxiang"}, {"sn4ShenCai", "sn_shencai"},
                {"sn4CuiJue", "sn_cuijue"}, {"sn4ZhuangPo", "sn_zhuangpo"},
                {"sn4LvXin", "sn_lv_xin"}, {"sn4HuanDao", "sn_huan_dao"},
                {"sn4ChouXi", "sn_chou_xi"}, {"sn4JiChao", "sn_ji_chao"}, {"sn4YinZhi", "sn_yin_zhi"}
        };
        if ("true".equals(ylAttrs.get("gsGuShe"))) {
            return new RequestDecision(List.of(), List.of(),
                    com.sgsreplica.core.sgs.skill.B2SkillIds.GU_SHE_ACTION);
        }
        if ("true".equals(ylAttrs.get("b20QuZhou"))) {
            return new RequestDecision(List.of(), List.of(),
                    com.sgsreplica.core.sgs.skill.B20SkillIds.QU_ZHOU_ACTION);
        }
        String b2p2Action = ylAttrs.get("b2p2Action");
        if (b2p2Action != null && b2p2Action.startsWith("sn_b2p2_")) {
            return new RequestDecision(csvInts(ylAttrs.get("b2p2ActionUids")),
                    csvInts(ylAttrs.get("b2p2ActionTargets")), b2p2Action);
        }
        for (String[] pair : sn4Map) {
            if ("true".equals(ylAttrs.get(pair[0]))) {
                List<Integer> uids = List.of();
                if ("sn_lv_xin".equals(pair[1]) && !hand.isEmpty()) {
                    uids = List.of(hand.get(0).getUid());
                }
                return new RequestDecision(uids, List.of(), pair[1]);
            }
        }
        if ("true".equals(ylAttrs.get("ylFeiJun")) || "true".equals(ylAttrs.get("ylShenShiYang"))
                || "true".equals(ylAttrs.get("ylChengLve")) || "true".equals(ylAttrs.get("ylJueYan"))
                || "true".equals(ylAttrs.get("ylQingCe")) || "true".equals(ylAttrs.get("ylXiongLuan"))
                || "true".equals(ylAttrs.get("ylZhenLiangYang"))) {
            List<Integer> carrier = hand.isEmpty() ? (request.getCandidates().isEmpty() ? List.of()
                    : List.of(request.getCandidates().get(0).getUid())) : List.of(hand.get(0).getUid());
            String action = "true".equals(ylAttrs.get("ylFeiJun")) ? "yl_feijun"
                    : "true".equals(ylAttrs.get("ylShenShiYang")) ? "yl_shenshi_yang"
                    : "true".equals(ylAttrs.get("ylChengLve")) ? "yl_chenglve"
                    : "true".equals(ylAttrs.get("ylZhenLiangYang")) ? "yl_zhenliang_yang"
                    : "true".equals(ylAttrs.get("ylJueYan")) ? "yl_jueyan"
                    : "true".equals(ylAttrs.get("ylQingCe")) ? "yl_qingce" : "yl_xiongluan";
            return new RequestDecision(carrier, List.of(), action);
        }
        if ("true".equals(ylAttrs.get("ylHuaiRou")) && ylAttrs.get("ylHuaiRouUid") != null) {
            return RequestDecision.ofAction("yl_huairou", Integer.parseInt(ylAttrs.get("ylHuaiRouUid")));
        }

        if (com.sgsreplica.core.sgs.skill.YinLeiSupport.isPhaseUseBanOthers(state, me)) {
            for (Card c : hand) {
                EquipSlot es = c.equipSlotOrNull();
                if (es != null && !me.isEquipSlotAbolished(es)) {
                    return RequestDecision.ofCard(c.getUid());
                }
            }
            if (me.getHp() < me.getMaxHp()) {
                Card taoSafe = firstOf(hand, Card::isTao);
                if (taoSafe != null) {
                    return RequestDecision.ofCard(taoSafe.getUid());
                }
            }
            Card wzSafe = firstOf(hand, c -> c.getSpellId() == Card.SPELL_WUZHONG);
            return wzSafe != null ? RequestDecision.ofCard(wzSafe.getUid()) : RequestDecision.pass();
        }


        // 1) 装备：有更好武器/空马槽/空防具先穿
        Card bestEquip = null;
        int bestEquipScore = 0;
        for (Card c : hand) {
            EquipSlot slot = c.equipSlotOrNull();
            if (slot == null || me.isEquipSlotAbolished(slot)) {
                continue;
            }
            int score = 0;
            if (slot == EquipSlot.WEAPON) {
                int curRange = me.getAttackRange();
                int newRange = TrickRules.weaponRangeOf(c);
                boolean curLianNu = me.getEquipment(EquipSlot.WEAPON)
                        .map(eq -> eq.getCard().getSpellId() == 23).orElse(false);
                if (c.getSpellId() == 23 && shaCount(hand) >= 2 && !curLianNu) {
                    score = 85; // 手牌杀多优先换诸葛连弩连续出杀
                } else if (newRange > curRange || me.getEquipment(slot).isEmpty()) {
                    score = 60 + newRange * 3;
                }
            } else if (slot == EquipSlot.ARMOR && me.getEquipment(slot).isEmpty()) {
                score = 55;
            } else if (me.getEquipment(slot).isEmpty()) {
                score = 40;
            }
            if (score > bestEquipScore || (score == bestEquipScore && score > 0
                    && bestEquip != null && c.getUid() < bestEquip.getUid())) {
                bestEquip = c;
                bestEquipScore = score;
            }
        }
        if (bestEquip != null) {
            return RequestDecision.ofCard(bestEquip.getUid());
        }

        // 2) 残血吃桃
        if (me.getHp() < me.getMaxHp()) {
            Card tao = firstOf(hand, c -> c.isTao());
            if (tao != null) {
                return RequestDecision.ofCard(tao.getUid());
            }
        }

        // 2.6) 闪电：手牌富余或残局破僵持时挂入判定区（规则内 playCard 闪电分支结算）
        Card lightning = firstOf(hand, c -> c.isLightning());
        if (lightning != null && hand.size() >= 4 && !me.isJudgeZoneAbolished()
                && me.getJudgeArea().stream().noneMatch(Card::isLightning)) {
            return RequestDecision.ofCard(lightning.getUid());
        }
        // 3) 无中生有稳定收益
        Card wuzhong = firstOf(hand, c -> c.getSpellId() == Card.SPELL_WUZHONG);
        if (wuzhong != null) {
            return RequestDecision.ofCard(wuzhong.getUid());
        }

        // 4) 杀与酒：找射程内最佳敌目标（依官方规则更正 dis<=range 预判，避免非法尝试）
        boolean hasLianNu = me.getEquipment(EquipSlot.WEAPON)
                .map(eq -> eq.getCard().getSpellId() == 23).orElse(false);
        int shaLimit = hasLianNu ? Integer.MAX_VALUE : 1;
        Card sha = firstOf(hand, c -> c.isSha());
        Set<Integer> shaAllowed = allowedSeats(request.getContext().get("shaTargetSeats"));
        if (!b2ShaUseBanned && sha != null && me.getTurnFlags().getShaUsed() < shaLimit) {
            Player bestShaTarget = bestEnemyInShaRange(state, me, shaAllowed);
            if (bestShaTarget != null) {
                Card jiu = firstOf(hand, c -> c.isJiu());
                if (jiu != null && me.getTurnFlags().getJiuUsed() < 1 && bestShaTarget.getHp() >= 2
                        && !com.sgsreplica.core.sgs.skill.B2P02Support.isJiuUseBanned(state, me)) {
                    return RequestDecision.ofCard(jiu.getUid());
                }
                boolean fangtian = me.getEquipment(EquipSlot.WEAPON)
                        .map(eq -> eq.getCard().getSpellId() == 29).orElse(false);
                if (fangtian && hand.size() == 1) {
                    List<Integer> multi = new ArrayList<>();
                    for (Player p : sortedEnemiesByValue(state, me)) {
                        if (DistanceRules.isInAttackRange(state, me, p, true)
                                && (shaAllowed == null || shaAllowed.contains(p.getSeatId()))) {
                            multi.add(p.getSeatId());
                            if (multi.size() >= 3) {
                                break;
                            }
                        }
                    }
                    if (multi.size() >= 2) {
                        return RequestDecision.ofCard(sha.getUid(), multi);
                    }
                }
                return RequestDecision.ofCard(sha.getUid(), List.of(bestShaTarget.getSeatId()));
            }
        }

        // 4.5) 丈八蛇矛：出杀次数未满且有两张低价值手牌可当杀，主动两张手牌转化
        boolean hasZhangba = me.getEquipment(EquipSlot.WEAPON)
                .map(eq -> eq.getCard().getSpellId() == 27).orElse(false);
        if (!b2ShaUseBanned && hasZhangba && me.getHand().size() >= 2 && me.getTurnFlags().getShaUsed() < shaLimit) {
            Player zbTarget = bestEnemyInShaRange(state, me, shaAllowed);
            if (zbTarget != null) {
                List<Card> sorted = new ArrayList<>(hand);
                sorted.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
                return new RequestDecision(List.of(sorted.get(0).getUid(), sorted.get(1).getUid()),
                        List.of(zbTarget.getSeatId()), "zhangba");
            }
        }

        // 4.6) 武将转化杀（武圣/龙胆）：从引擎预置的可用原牌 uid 中选 1 张转化，action="convert" 交由引擎执行
        List<Integer> convUids = parseUidList(request.getContext().get("convShaUids"));
        if (!b2ShaUseBanned && !convUids.isEmpty() && me.getTurnFlags().getShaUsed() < shaLimit) {
            Player convTarget = bestEnemyInShaRange(state, me, shaAllowed);
            if (convTarget != null) {
                List<Card> convCards = new ArrayList<>();
                for (Card c : request.getCandidates()) {
                    if (convUids.contains(c.getUid())) {
                        convCards.add(c);
                    }
                }
                if (!convCards.isEmpty()) {
                    convCards.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
                    return new RequestDecision(List.of(convCards.get(0).getUid()),
                            List.of(convTarget.getSeatId()), "convert");
                }
            }
        }

        // 4.7) 主动技仁德：手牌充足时固定策略交出至多 2 张低价值手牌（能发动则发动）
        if ("true".equals(request.getContext().get("canRende")) && hand.size() >= 2) {
            Player giveTo = null;
            for (Player p : state.getSeats()) {
                if (!p.isDead() && p.getSeatId() != me.getSeatId() && isFriendly(me, p)) {
                    giveTo = p;
                    break;
                }
            }
            if (giveTo == null) {
                for (Player p : state.getSeats()) {
                    if (!p.isDead() && p.getSeatId() != me.getSeatId()) {
                        giveTo = p;
                        break;
                    }
                }
            }
            if (giveTo != null) {
                List<Card> sorted = new ArrayList<>(hand);
                sorted.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
                return new RequestDecision(List.of(sorted.get(0).getUid(), sorted.get(1).getUid()),
                        List.of(giveTo.getSeatId()), "renDe");
            }
        }

        // 4.8) M3-2C 吴群主动技与主公技激将（均依赖 SelfPlayRunner 预检合法标志，固定策略能发动则发动）
        Map<String, String> ctxAttrs = request.getContext();
        if ("true".equals(ctxAttrs.get("canZhiHeng")) && hand.size() >= 3) {
            List<Card> sorted = new ArrayList<>(hand);
            sorted.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            return new RequestDecision(List.of(sorted.get(0).getUid(), sorted.get(1).getUid()),
                    List.of(), "zhiHeng");
        }
        if ("true".equals(ctxAttrs.get("canFanJian")) && !me.getHand().isEmpty()) {
            Integer fjTarget = pickTargetSeat(state, me, ctxAttrs.get("fanJianTargetSeats"), true);
            if (fjTarget != null) {
                return new RequestDecision(List.of(me.getHand().get(0).getUid()),
                        List.of(fjTarget), "fanJian");
            }
        }
        if ("true".equals(ctxAttrs.get("canJieYin")) && hand.size() >= 2) {
            Integer jyTarget = pickFriendlyTargetSeat(state, me, ctxAttrs.get("jieYinTargetSeats"));
            if (jyTarget != null) {
                List<Card> sorted = new ArrayList<>(hand);
                sorted.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
                return new RequestDecision(List.of(sorted.get(0).getUid(), sorted.get(1).getUid()),
                        List.of(jyTarget), "jieYin");
            }
        }
        if ("true".equals(ctxAttrs.get("canQingNang")) && hand.size() >= 2) {
            Integer qnTarget = pickFriendlyOrSelfTargetSeat(state, me, ctxAttrs.get("qingNangTargetSeats"));
            if (qnTarget != null) {
                List<Card> sorted = new ArrayList<>(hand);
                sorted.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
                return new RequestDecision(List.of(sorted.get(0).getUid()),
                        List.of(qnTarget), "qingNang");
            }
        }
        if ("true".equals(ctxAttrs.get("canLiJian"))) {
            List<Integer> liJianPair = pickLiJianPair(state, me, ctxAttrs.get("liJianTargetSeats"));
            String costRaw = ctxAttrs.get("lijianCostUid");
            Integer costUid = costRaw == null ? null : Integer.valueOf(costRaw);
            if (liJianPair.size() == 2 && costUid != null) {
                return new RequestDecision(List.of(costUid), liJianPair, "liJian");
            }
        }
        if (!b2ShaUseBanned && "true".equals(ctxAttrs.get("canJiJiangPlay"))) {
            Player jjTarget = bestEnemyInShaRange(state, me, shaAllowed);
            if (jjTarget != null) {
                return new RequestDecision(List.of(), List.of(jjTarget.getSeatId()), "jiJiangSha");
            }
        }
        if ("true".equals(ctxAttrs.get("canKuRou"))) {
            return new RequestDecision(List.of(), List.of(), "kuRou");
        }
        if ("true".equals(ctxAttrs.get("canQiangXi"))) {
            return new RequestDecision(List.of(), List.of(), "qiangXi");
        }
        if ("true".equals(ctxAttrs.get("canQiMou"))) {
            return new RequestDecision(List.of(), List.of(), "qiMou");
        }
        if ("true".equals(ctxAttrs.get("canQuHu")) && me.getHp() >= 2) {
            List<Integer> tids = csvInts(ctxAttrs.get("quHuTargetSeats"));
            if (!tids.isEmpty()) {
                return new RequestDecision(List.of(), List.of(tids.get(0)), "quHu");
            }
        }
        if ("true".equals(ctxAttrs.get("canTianYi"))) {
            List<Integer> tids = csvInts(ctxAttrs.get("tianYiTargetSeats"));
            if (!tids.isEmpty()) {
                return new RequestDecision(List.of(), List.of(tids.get(0)), "tianYi");
            }
        }
        String ljRaw = ctxAttrs.get("luanJiUids");
        if (ljRaw != null && !ljRaw.isEmpty()) {
            List<Integer> lu = csvInts(ljRaw);
            if (lu.size() == 2) {
                return new RequestDecision(lu, csvInts(ctxAttrs.get("luanJiTargetSeats")), "luanJi");
            }
        }
        String hjUid = ctxAttrs.get("huoJiUid");
        String hjSeat = ctxAttrs.get("huoJiTargetSeat");
        if (hjUid != null && hjSeat != null) {
            return new RequestDecision(List.of(Integer.parseInt(hjUid)),
                    List.of(Integer.parseInt(hjSeat)), "huoJi");
        }
        if ("true".equals(ctxAttrs.get("canLuanWu"))) {
            List<Integer> carrier = request.getCandidates().isEmpty() ? List.of()
                    : List.of(request.getCandidates().get(0).getUid());
            return new RequestDecision(carrier, List.of(), "luanWu");
        }
        if ("true".equals(ctxAttrs.get("canTiaoXin")) && !csvInts(ctxAttrs.get("tiaoXinTargetSeats")).isEmpty()) {
            List<Integer> carrier = request.getCandidates().isEmpty() ? List.of()
                    : List.of(request.getCandidates().get(0).getUid());
            return new RequestDecision(carrier, List.of(csvInts(ctxAttrs.get("tiaoXinTargetSeats")).get(0)),
                    "tiaoXin");
        }
        if ("true".equals(ctxAttrs.get("canDiMeng"))) {
            List<Integer> pair = csvInts(ctxAttrs.get("diMengPairSeats"));
            if (pair.size() == 2) {
                List<Integer> carrier = request.getCandidates().isEmpty() ? List.of()
                        : List.of(request.getCandidates().get(0).getUid());
                return new RequestDecision(carrier, pair, "diMeng");
            }
        }
        String zjUid = ctxAttrs.get("zhiJianUid");
        String zjSeat = ctxAttrs.get("zhiJianSeat");
        if (zjUid != null && zjSeat != null) {
            return new RequestDecision(List.of(Integer.parseInt(zjUid)),
                    List.of(Integer.parseInt(zjSeat)), "zhiJian");
        }
        String zbSeat = ctxAttrs.get("zhiBaLordSeat");
        if ("true".equals(ctxAttrs.get("canZhiBa")) && zbSeat != null) {
            List<Integer> carrier = request.getCandidates().isEmpty() ? List.of()
                    : List.of(request.getCandidates().get(0).getUid());
            return new RequestDecision(carrier, List.of(Integer.parseInt(zbSeat)), "zhiBa");
        }
        String dlUid = ctxAttrs.get("duanLiangUid");
        String dlSeat = ctxAttrs.get("duanLiangTargetSeat");
        if (dlUid != null && dlSeat != null) {
            return new RequestDecision(List.of(Integer.parseInt(dlUid)),
                    List.of(Integer.parseInt(dlSeat)), "convertBingLiang");
        }
        String jcUid = ctxAttrs.get("jiuChiUid");
        if (jcUid != null) {
            return new RequestDecision(List.of(Integer.parseInt(jcUid)),
                    List.of(me.getSeatId()), "jiuChi");
        }
        String jxUid = ctxAttrs.get("jiXiUid");
        String jxSeat = ctxAttrs.get("jiXiTargetSeat");
        if (jxUid != null && jxSeat != null) {
            return new RequestDecision(List.of(Integer.parseInt(jxUid)),
                    List.of(Integer.parseInt(jxSeat)), "jiXi");
        }
        String ghUid = ctxAttrs.get("guHuoMaterialUid");
        String ghSeat = ctxAttrs.get("guHuoTargetSeat");
        if ("true".equals(ctxAttrs.get("canGuHuo")) && ghUid != null && ghSeat != null) {
            return new RequestDecision(List.of(Integer.parseInt(ghUid)),
                    List.of(Integer.parseInt(ghSeat)), "guHuoPlay");
        }
        Card huoGongCard = firstOf(hand, c -> c.getSpellId() == Card.SPELL_HUOGONG);
        if (huoGongCard != null) {
            List<Integer> hgSeats = csvInts(ctxAttrs.get("huoGongTargetSeats"));
            Integer hgSeat = hgSeats.isEmpty() ? null : hgSeats.get(0);
            if (hgSeat != null) {
                return RequestDecision.ofCard(huoGongCard.getUid(), List.of(hgSeat));
            }
        }
        List<Integer> qiXiUids = csvInts(ctxAttrs.get("qiXiUids"));
        Integer qiXiSeat = ctxAttrs.get("qiXiTargetSeat") == null
                ? -1 : Integer.parseInt(ctxAttrs.get("qiXiTargetSeat"));
        if (!qiXiUids.isEmpty() && qiXiSeat > 0) {
            return new RequestDecision(List.of(qiXiUids.get(0)), List.of(qiXiSeat), "convertGuohe");
        }
        List<Integer> guoSeUids = csvInts(ctxAttrs.get("guoSeUids"));
        Integer guoSeSeat = ctxAttrs.get("guoSeTargetSeat") == null
                ? -1 : Integer.parseInt(ctxAttrs.get("guoSeTargetSeat"));
        if (!guoSeUids.isEmpty() && guoSeSeat > 0) {
            return new RequestDecision(List.of(guoSeUids.get(0)), List.of(guoSeSeat), "convertLebu");
        }

        // 5) 顺手/过河：对区域内牌最多/最有价值的合法目标
        Card guohe = firstOf(hand, c -> c.getSpellId() == Card.SPELL_GUOHE);
        if (guohe != null) {
            Player t = bestAreaTarget(state, me, -1,
                    allowedSeats(request.getContext().get("guoHeTargetSeats")));
            if (t != null) {
                return RequestDecision.ofCard(guohe.getUid(), List.of(t.getSeatId()));
            }
        }
        Card shunshou = firstOf(hand, c -> c.getSpellId() == Card.SPELL_SHUNSHOU);
        if (shunshou != null) {
            Player t = bestAreaTarget(state, me, -1,
                    allowedSeats(request.getContext().get("shunshouTargetSeats")));
            if (t != null) {
                Card chosenShun = pickShunshouForTarget(state, me, t, hand, shunshou);
                return RequestDecision.ofCard(chosenShun.getUid(), List.of(t.getSeatId()));
            }
        }

        // 6) 乐不思蜀 / 兵粮寸断压制敌方强目标
        Card lebu = firstOf(hand, c -> c.isLebu());
        if (lebu != null) {
            Player t = bestDelayedTarget(state, me, true,
                    allowedSeats(request.getContext().get("lebuTargetSeats")));
            if (t != null) {
                return RequestDecision.ofCard(lebu.getUid(), List.of(t.getSeatId()));
            }
        }
        Card bingliang = firstOf(hand, c -> c.isBingliang());
        if (bingliang != null) {
            Player t = bestDelayedTarget(state, me, false,
                    allowedSeats(request.getContext().get("bingLiangTargetSeats")));
            if (t != null) {
                return RequestDecision.ofCard(bingliang.getUid(), List.of(t.getSeatId()));
            }
        }

        // 7) 决斗：挑杀少的敌人打（目标先出杀，我方杀数 >= 对方杀数占优）
        Card juedou = firstOf(hand, c -> c.getSpellId() == Card.SPELL_JUEDOU);
        if (juedou != null) {
            Player t = bestDuelTarget(state, me, shaCount(me.getHand()),
                    allowedSeats(request.getContext().get("duelTargetSeats")));
            if (t != null) {
                return RequestDecision.ofCard(juedou.getUid(), List.of(t.getSeatId()));
            }
        }

        // 8) 南蛮/万箭：收益评分 > 0 才放（按敌方缺响应人数 - 友方缺响应人数估算）
        Card nanman = firstOf(hand, c -> c.getSpellId() == Card.SPELL_NANMAN);
        if (nanman != null && (aoeBenefit(state, me, true) > 0 || lateGamePress(state, me))) {
            return RequestDecision.ofCard(nanman.getUid());
        }
        Card wanjian = firstOf(hand, c -> c.getSpellId() == Card.SPELL_WANJIAN);
        if (wanjian != null && (aoeBenefit(state, me, false) > 0 || lateGamePress(state, me))) {
            return RequestDecision.ofCard(wanjian.getUid());
        }

        // 9) 桃园：友方受伤收益不小于敌方时开
        Card taoyuan = firstOf(hand, c -> c.getSpellId() == Card.SPELL_TAOYUAN);
        if (taoyuan != null) {
            int friendHurt = 0;
            int enemyHurt = 0;
            for (Player p : state.getSeats()) {
                if (!p.isDead() && p.getHp() < p.getMaxHp()) {
                    if (isFriendly(me, p)) {
                        friendHurt++;
                    } else {
                        enemyHurt++;
                    }
                }
            }
            if (friendHurt > 0 && friendHurt >= enemyHurt) {
                return RequestDecision.ofCard(taoyuan.getUid());
            }
        }

        // 9.5) 五谷：自己手牌偏少时补资源（目标为全体存活角色，由 playCard 默认生成）
        Card wugu = firstOf(hand, c -> c.getSpellId() == Card.SPELL_WUGU);
        if (wugu != null && me.getHand().size() <= 3) {
            return RequestDecision.ofCard(wugu.getUid());
        }

        // 10) 铁索：手牌有属性杀则横置 1-2 个敌目标，否则重铸摸 1
        Card tiesuo = firstOf(hand, c -> c.isTiesuo());
        if (tiesuo != null) {
            boolean hasElemental = hand.stream().anyMatch(c -> c.isSha() && !"normal".equals(c.getNature()));
            List<Integer> tids = new ArrayList<>();
            if (hasElemental) {
                for (Player p : sortedEnemiesByValue(state, me)) {
                    if (!p.isChained() && p.getSeatId() != me.getSeatId()) {
                        tids.add(p.getSeatId());
                        if (tids.size() >= Math.min(2, TrickRules.tiesuoTargetLimit(me, true))) {
                            break;
                        }
                    }
                }
            }
            if (!tids.isEmpty()) {
                return RequestDecision.ofCard(tiesuo.getUid(), tids);
            }
            return RequestDecision.ofAction("recast", tiesuo.getUid());
        }

        // 11) 借刀：目标持刀敌人 A 打其友方 B 会拒杀，从而把武器交给我们
        Card jiedao = firstOf(hand, c -> c.getSpellId() == Card.SPELL_JIEDAO);
        if (jiedao != null) {
            List<Integer> pair = findJieDaoPair(state, me);
            if (pair != null) {
                return RequestDecision.ofCard(jiedao.getUid(), pair);
            }
        }

        return RequestDecision.pass();
    }

    private RequestDecision decideShaResponse(GameState state, Player me, Request request) {
        if (request.getCandidates().isEmpty()) {
            return RequestDecision.pass();
        }
        String reqPurpose = request.getContext().getOrDefault("purpose", "");
        if (reqPurpose.endsWith("_convert")) {
            return convertResponseDecision(request);
        }
        Card sha = pickLowestUid(request.getCandidates());
        String purpose = request.getContext().getOrDefault("purpose", "");
        if ("jijiang".equals(purpose)) {
            Player lord = state.getSeatById(parsePositiveInt(request.getContext().get("lordSeat"), -1));
            return lord != null && isFriendly(me, lord)
                    ? RequestDecision.ofCard(sha.getUid()) : RequestDecision.pass();
        }
        if ("jiedao".equals(purpose)) {
            Player victim = state.getSeatById(request.getTargetSeatId());
            // 持刀者只杀自己愿意打的人（敌意目标），否则宁可交武器
            if (victim != null && isHostile(state, me, victim)) {
                return RequestDecision.ofCard(sha.getUid());
            }
            return RequestDecision.pass();
        }
        // 南蛮与决斗：有杀则打出（打出不占 shaUsed，符合 spell_desc“打出”定义）
        return RequestDecision.ofCard(sha.getUid());
    }

    private RequestDecision decidePeachResponse(GameState state, Player me, Request request) {
        Player victim = state.getSeatById(request.getTargetSeatId());
        if (victim == null) {
            return RequestDecision.pass();
        }
        List<Card> candidates = request.getCandidates();
        if (me.getSeatId() == victim.getSeatId()) {
            // 自救优先用酒（Jiu.lua：酒只能在濒死自救时映射为桃），留桃救他人
            Card jiu = firstOf(candidates, c -> c.isJiu());
            if (jiu != null) {
                return RequestDecision.ofCard(jiu.getUid());
            }
        }
        boolean save = false;
        if (victim.getIdentity() == Identity.LORD) {
            int aliveRebel = countIdentity(state, Identity.REBEL);
            save = me.getIdentity() == Identity.LOYALIST || me.getIdentity() == Identity.LORD
                    || (me.getIdentity() == Identity.TRAITOR && aliveRebel > 0);
        } else {
            save = isFriendly(me, victim);
        }
        if (!save) {
            return RequestDecision.pass();
        }
        Card tao = firstOf(candidates, Card::isTao);
        if (tao != null) {
            return RequestDecision.ofCard(tao.getUid());
        }
        List<Integer> convTaoUids = csvInts(request.getContext().get("convertTaoUids"));
        if (!convTaoUids.isEmpty() && (save || me.getSeatId() == victim.getSeatId())) {
            for (Card c : candidates) {
                if (convTaoUids.contains(c.getUid())) {
                    return RequestDecision.ofCard(c.getUid());
                }
            }
        }
        return RequestDecision.pass();
    }

    private RequestDecision decideNullification(GameState state, Player me, Request request) {
        if (request.getCandidates().isEmpty()) {
            return RequestDecision.pass();
        }
        int chainDepth = Integer.parseInt(request.getContext().getOrDefault("chainDepth", "0"));
        if (chainDepth != 0) {
            // 不无限抬无懈（子链嵌套由专门单测的脚本控制器精确覆盖）
            return RequestDecision.pass();
        }
        String targetName = request.getContext().getOrDefault("targetCardName", "");
        int scopeTarget = Integer.parseInt(request.getContext().getOrDefault("scopeTargetSeatId",
                String.valueOf(me.getSeatId())));
        Player affected = state.getSeatById(scopeTarget);
        Player owner = state.getSeatById(request.getSourceSeatId());
        if (affected == null) {
            return RequestDecision.pass();
        }
        // 南蛮/万箭打到我方且我手里没对应响应牌时，为当前目标保命出无懈
        if (("南蛮入侵".equals(targetName) || "万箭齐发".equals(targetName)) && scopeTarget == me.getSeatId()) {
            boolean hasResp = me.getHand().stream().anyMatch(c -> "南蛮入侵".equals(targetName) ? c.isSha() : c.isShan());
            if (!hasResp && me.getHp() <= 2) {
                return RequestDecision.ofCard(pickLowestUid(request.getCandidates()).getUid());
            }
        }
        boolean keyTrick = switch (targetName) {
            case "无中生有", "顺手牵羊", "过河拆桥", "决斗", "乐不思蜀", "兵粮寸断", "借刀杀人" -> true;
            default -> false;
        };
        if (keyTrick && (affected.getSeatId() == me.getSeatId() || isFriendly(me, affected))
                && owner != null && isHostile(state, me, owner)) {
            // 只对威胁较大的情形出无懈，避免过度消耗：仅当受影响者体力偏低或目标是拆顺
            if (affected.getHp() <= 2 || "顺手牵羊".equals(targetName) || "过河拆桥".equals(targetName)
                    || "乐不思蜀".equals(targetName)) {
                return RequestDecision.ofCard(pickLowestUid(request.getCandidates()).getUid());
            }
        }
        return RequestDecision.pass();
    }

    private RequestDecision decideChooseCards(GameState state, Player me, Request request) {
        List<Card> pool = new ArrayList<>(request.getCandidates());
        String purpose = request.getContext().getOrDefault("purpose", "");
        if ("pindian_card".equals(purpose)) {
            pool.sort(Comparator.comparingInt(Card::getNumber).reversed().thenComparingInt(Card::getUid));
            return pool.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCard(pool.get(0).getUid());
        }
        if ("huogong_show".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            return pool.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCard(pool.get(0).getUid());
        }
        if ("huogong_discard".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            return pool.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCard(pool.get(0).getUid());
        }
        if ("guicai_card".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            return pool.isEmpty() ? RequestDecision.pass()
                    : RequestDecision.ofCard(pool.get(0).getUid());
        }
        if ("ganglie".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            if (pool.size() < 2) {
                return RequestDecision.pass();
            }
            int cost = cardValueForKeep(pool.get(0)) + cardValueForKeep(pool.get(1));
            if (me.getHp() <= 2 || cost <= 70) {
                return new RequestDecision(List.of(pool.get(0).getUid(), pool.get(1).getUid()),
                        List.of(), "ganglie_discard");
            }
            return RequestDecision.pass();
        }
        if ("tuxi_card".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).reversed().thenComparingInt(Card::getUid));
            return pool.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCard(pool.get(0).getUid());
        }
        if ("guanxing_bottom".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            int n = pool.size() / 2;
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                uids.add(pool.get(i).getUid());
            }
            return uids.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCards(uids, List.of());
        }
        if ("rende_cards".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            int n = Math.min(2, pool.size());
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                uids.add(pool.get(i).getUid());
            }
            return uids.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCards(uids, List.of());
        }
        if ("fankui".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).reversed().thenComparingInt(Card::getUid));
            return pool.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCard(pool.get(0).getUid());
        }
        // 武器技能相关代价/选择按评分决定（不硬编码身份，成本牌只选手牌与合法装备候选）
        if ("guanshi".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            if (pool.size() < 2) {
                return RequestDecision.pass();
            }
            int costValue = cardValueForKeep(pool.get(0)) + cardValueForKeep(pool.get(1));
            Player victim = state.getSeatById(request.getTargetSeatId());
            boolean worthIt = costValue <= 68 || (victim != null && victim.getHp() <= 2 && costValue <= 90);
            return worthIt ? RequestDecision.ofCards(
                    List.of(pool.get(0).getUid(), pool.get(1).getUid()), List.of()) : RequestDecision.pass();
        }
        if ("hanbing".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).reversed().thenComparingInt(Card::getUid));
            int need = Math.min(2, pool.size());
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < need; i++) {
                uids.add(pool.get(i).getUid());
            }
            return RequestDecision.ofCards(uids, List.of());
        }
        if ("qilin".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).reversed().thenComparingInt(Card::getUid));
            return pool.isEmpty() ? RequestDecision.pass()
                    : RequestDecision.ofCard(pool.get(0).getUid());
        }
        if ("cixiong_target".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            return !pool.isEmpty() && cardValueForKeep(pool.get(0)) < 40
                    ? RequestDecision.ofCard(pool.get(0).getUid()) : RequestDecision.pass();
        }
        if ("juedou_zhangba".equals(purpose) || "nanman_zhangba".equals(purpose)
                || "jiedao_zhangba".equals(purpose)) {
            if ("jiedao_zhangba".equals(purpose)) {
                Player victim = state.getSeatById(request.getTargetSeatId());
                if (victim == null || !isHostile(state, me, victim)) {
                    return RequestDecision.pass();
                }
            }
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            return pool.size() >= 2 ? RequestDecision.ofCards(
                    List.of(pool.get(0).getUid(), pool.get(1).getUid()), List.of()) : RequestDecision.pass();
        }

        if ("zhiheng_cards".equals(purpose) || "lijian_cost".equals(purpose)
                || "liuli_cost".equals(purpose) || "jieyin_cards".equals(purpose)
                || "qingnang_cost".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            int want = "zhiheng_cards".equals(purpose)
                    ? Math.min(2, pool.size())
                    : Math.max(1, Math.min(request.getMinCount(), pool.size()));
            List<Integer> uids = new ArrayList<>();
            for (int i = 0; i < want; i++) {
                uids.add(pool.get(i).getUid());
            }
            return uids.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCards(uids, List.of());
        }
        if ("guZheng_take".equals(purpose)) {
            List<Integer> all = new ArrayList<>();
            for (int i = 0; i < Math.min(request.getMaxCount(), pool.size()); i++) {
                all.add(pool.get(i).getUid());
            }
            return RequestDecision.ofCards(all, List.of());
        }
        if ("xiangLe_cost".equals(purpose)) {
            pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
            return pool.isEmpty() ? RequestDecision.pass() : RequestDecision.ofCard(pool.get(0).getUid());
        }
        int count = Math.min(request.getMaxCount(), request.getMinCount());
        Comparator<Card> comp;
        if ("discard".equals(purpose)) {
            // 弃最无用：价值分低的排前面先弃，平分按 uid 升序
            comp = Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid);
        } else {
            // 五谷/顺手/过河：拿（或拆）价值最高的，平分按 uid 升序
            comp = Comparator.comparingInt(this::cardValueForKeep).reversed().thenComparingInt(Card::getUid);
        }
        pool.sort(comp);
        List<Integer> uids = new ArrayList<>();
        for (int i = 0; i < Math.min(count, pool.size()); i++) {
            uids.add(pool.get(i).getUid());
        }
        return RequestDecision.ofCards(uids, List.of());
    }

    private int cardValueForKeep(Card c) {
        if (c.equipSlotOrNull() != null) {
            return 18 + (c.equipSlotOrNull() == EquipSlot.WEAPON ? 4 : 0);
        }
        if (c.isTao()) {
            return 52;
        }
        if (c.getSpellId() == Card.SPELL_WUZHONG) {
            return 50;
        }
        if (c.isShan()) {
            return 34;
        }
        if (c.isWuxie()) {
            return 40;
        }
        if (c.isJiu()) {
            return 32;
        }
        if (c.getSpellId() == Card.SPELL_SHUNSHOU || c.getSpellId() == Card.SPELL_GUOHE) {
            return 30;
        }
        if (c.isSha()) {
            return 38;
        }
        if (c.getSpellId() == Card.SPELL_JUEDOU) {
            return 24;
        }
        if (c.isTiesuo()) {
            return 10;
        }
        if (c.isLightning()) {
            return 4;
        }
        return 18;
    }

    private Player bestEnemyInShaRange(GameState state, Player me) {
        return bestEnemyInShaRange(state, me, null);
    }

    private Player bestEnemyInShaRange(GameState state, Player me, Set<Integer> allowed) {
        Player best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Player p : state.getSeats()) {
            if (p.isDead() || p.getSeatId() == me.getSeatId() || !isHostile(state, me, p)
                    || (allowed != null && !allowed.contains(p.getSeatId()))) {
                continue;
            }
            if (!DistanceRules.isInAttackRange(state, me, p, true)) {
                continue;
            }
            int score = hostilityWeight(me, p) * 10 - p.getHp();
            if (score > bestScore || (score == bestScore && best != null && p.getSeatId() < best.getSeatId())) {
                bestScore = score;
                best = p;
            }
        }
        return best;
    }

    private Player bestAreaTarget(GameState state, Player me, int maxDist, Set<Integer> allowed) {
        Player best = null;
        int bestCards = -1;
        for (Player p : state.getSeats()) {
            if (p.isDead() || p.getSeatId() == me.getSeatId() || !isHostile(state, me, p)
                    || (allowed != null && !allowed.contains(p.getSeatId()))) {
                continue;
            }
            int areaCnt = p.getHand().size() + p.getEquipmentCount() + p.getJudgeArea().size();
            if (areaCnt <= 0) {
                continue;
            }
            if (maxDist >= 0) {
                int sd = DistanceRules.seatDistance(state, me, p, true, false, 0, 0).dis();
                if (sd > maxDist) {
                    continue;
                }
            }
            if (areaCnt > bestCards || (areaCnt == bestCards && best != null && p.getSeatId() < best.getSeatId())) {
                bestCards = areaCnt;
                best = p;
            }
        }
        return best;
    }

    private Player bestDelayedTarget(GameState state, Player me, boolean isLebu, Set<Integer> allowed) {
        for (Player p : sortedEnemiesByValue(state, me)) {
            if (p.getSeatId() == me.getSeatId() || (allowed != null && !allowed.contains(p.getSeatId()))
                    || p.isJudgeZoneAbolished()) {
                continue;
            }
            boolean dup = p.getJudgeArea().stream().anyMatch(c -> isLebu ? c.isLebu() : c.isBingliang());
            if (dup) {
                continue;
            }
            if (!isLebu) {
                int sd = DistanceRules.seatDistance(state, me, p, true, false, 0, 0).dis();
                if (sd > 1) {
                    continue;
                }
            }
            return p;
        }
        return null;
    }

    private Player bestDuelTarget(GameState state, Player me, int mySha, Set<Integer> allowed) {
        Player best = null;
        int bestDiff = Integer.MIN_VALUE;
        for (Player p : sortedEnemiesByValue(state, me)) {
            if (p.getSeatId() == me.getSeatId()
                    || (allowed != null && !allowed.contains(p.getSeatId()))) {
                continue;
            }
            int tSha = shaCount(p.getHand());
            if (mySha >= tSha || p.getHp() <= 1) {
                int diff = (tSha - mySha) * 5 - p.getHp();
                if (diff > bestDiff || (diff == bestDiff && best != null && p.getSeatId() < best.getSeatId())) {
                    bestDiff = diff;
                    best = p;
                }
            }
        }
        return best;
    }

    private int aoeBenefit(GameState state, Player me, boolean isNanman) {
        int benefit = 0;
        for (Player p : state.getSeats()) {
            if (p.isDead() || p.getSeatId() == me.getSeatId()) {
                continue;
            }
            boolean canResp = p.getHand().stream().anyMatch(c -> isNanman ? c.isSha() : c.isShan());
            if (!canResp) {
                benefit += isHostile(state, me, p) ? (p.getHp() <= 1 ? 3 : 1) : -2;
            }
        }
        return benefit;
    }

    private List<Player> sortedEnemiesByValue(GameState state, Player me) {
        List<Player> list = new ArrayList<>();
        for (Player p : state.getSeats()) {
            if (!p.isDead() && p.getSeatId() != me.getSeatId() && isHostile(state, me, p)) {
                list.add(p);
            }
        }
        list.sort((a, b) -> {
            int sa = hostilityWeight(me, a) * 10 - a.getHp();
            int sb = hostilityWeight(me, b) * 10 - b.getHp();
            return sb != sa ? Integer.compare(sb, sa) : Integer.compare(a.getSeatId(), b.getSeatId());
        });
        return list;
    }

    private List<Integer> findJieDaoPair(GameState state, Player me) {
        for (Player holder : state.getSeats()) {
            if (holder.isDead() || holder.getSeatId() == me.getSeatId()
                    || holder.getEquipment(EquipSlot.WEAPON).isEmpty() || isFriendly(me, holder)) {
                continue;
            }
            for (Player victim : state.getSeats()) {
                if (victim.isDead() || victim.getSeatId() == holder.getSeatId()
                    || victim.getSeatId() == me.getSeatId()) {
                    continue;
                }
                // victim 若是 holder 的友方，holder 会拒绝出杀从而把武器交给我们
                if (isFriendly(holder, victim)
                        && DistanceRules.isInAttackRange(state, holder, victim, true)) {
                    return List.of(holder.getSeatId(), victim.getSeatId());
                }
            }
        }
        return null;
    }

    /** 阵营敌我（全知简化）：主忠一伙、反贼一伙；内奸先除反贼再图主公。 */
    private static boolean lateGamePress(GameState state, Player me) {
        int hostileAlive = 0;
        for (Player p : state.getSeats()) {
            if (!p.isDead() && p.getSeatId() != me.getSeatId() && isHostile(state, me, p)) {
                hostileAlive++;
            }
        }
        return hostileAlive > 0 && hostileAlive <= 2 && me.getHand().size() >= 3;
    }

    public static boolean isFriendly(Player me, Player other) {
        if (me == null || other == null || me.getIdentity() == null || other.getIdentity() == null) {
            return false;
        }
        Identity a = me.getIdentity();
        Identity b = other.getIdentity();
        if (a == Identity.LORD || a == Identity.LOYALIST) {
            return b == Identity.LORD || b == Identity.LOYALIST;
        }
        if (a == Identity.REBEL) {
            return b == Identity.REBEL;
        }
        return false; // TRAITOR 无永久盟友（求桃另算）
    }

    public static boolean isHostile(GameState state, Player me, Player other) {
        if (me.getIdentity() == Identity.TRAITOR && state != null) {
            if (other.getIdentity() == Identity.LORD) {
                // 内奸只有在除主公外场上只剩自己存活时才主动杀主公（否则主公早死判反贼胜）
                int aliveOthers = 0;
                for (Player p : state.getSeats()) {
                    if (!p.isDead() && p.getSeatId() != me.getSeatId()) {
                        aliveOthers++;
                    }
                }
                return aliveOthers == 1;
            }
            if (other.getIdentity() == Identity.LOYALIST) {
                for (Player p : state.getSeats()) {
                    if (!p.isDead() && p.getIdentity() == Identity.REBEL) {
                        return false; // 反贼未清前内奸优先打反贼
                    }
                }
            }
        }
        return hostilityWeight(me, other) > 0 && !isFriendly(me, other);
    }

    private static int hostilityWeight(Player me, Player other) {
        Identity a = me.getIdentity();
        Identity b = other.getIdentity();
        if (isFriendly(me, other)) {
            return 0;
        }
        if (a == Identity.LORD || a == Identity.LOYALIST) {
            return b == Identity.REBEL ? 12 : 8;
        }
        if (a == Identity.REBEL) {
            if (b == Identity.LORD) {
                return 13;
            }
            return b == Identity.LOYALIST ? 9 : 4;
        }
        // TRAITOR：先压反贼，其次忠臣
        return b == Identity.REBEL ? 10 : (b == Identity.LOYALIST ? 5 : 0);
    }

    private static int countIdentity(GameState state, Identity id) {
        int n = 0;
        for (Player p : state.getSeats()) {
            if (!p.isDead() && p.getIdentity() == id) {
                n++;
            }
        }
        return n;
    }

    private static int shaCount(List<Card> hand) {
        int n = 0;
        for (Card c : hand) {
            if (c.isSha()) {
                n++;
            }
        }
        return n;
    }

    /** 纯读成略/通用距离标记挑对应花色顺手；奇才/往烈等锦囊级豁免对所有顺手等价故回退首张。零广播副作用。 */
    private static Card pickShunshouForTarget(GameState state, Player me, Player target,
                                              List<Card> hand, Card fallback) {
        if (YinLeiSupport.isDistanceUnlimited(state, me)
                || YinLeiSupport.isTargetUnlimited(state, me, target)) {
            return fallback;
        }
        for (Card c : hand) {
            if (c.getSpellId() == Card.SPELL_SHUNSHOU && YinLeiSupport.isSuitUnlimited(state, me, c)) {
                return c;
            }
        }
        return fallback;
    }

    private static Card firstOf(List<Card> list, java.util.function.Predicate<Card> p) {
        for (Card c : list) {
            if (p.test(c)) {
                return c;
            }
        }
        return null;
    }

    private static Card pickLowestUid(List<Card> cards) {
        Card best = cards.get(0);
        for (Card c : cards) {
            if (c.getUid() < best.getUid()) {
                best = c;
            }
        }
        return best;
    }

    /** 转化响应：AI 只从 candidates 中选真实原牌 uid，并以 action="convert" 告知引擎走转化消耗。 */
    private RequestDecision convertResponseDecision(Request request) {
        List<Card> pool = new ArrayList<>(request.getCandidates());
        if (pool.isEmpty()) {
            return RequestDecision.pass();
        }
        pool.sort(Comparator.comparingInt(this::cardValueForKeep).thenComparingInt(Card::getUid));
        int need = parsePositiveInt(request.getContext().get("needCount"), request.getMaxCount());
        int n = Math.min(Math.min(need, request.getMaxCount()), pool.size());
        List<Integer> uids = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            uids.add(pool.get(i).getUid());
        }
        return new RequestDecision(uids, List.of(), "convert");
    }

    private static int parsePositiveInt(String raw, int fallback) {
        try {
            int v = raw == null ? 0 : Integer.parseInt(raw);
            return v > 0 ? v : Math.max(1, fallback);
        } catch (NumberFormatException ex) {
            return Math.max(1, fallback);
        }
    }

    private static List<Integer> csvInts(String raw) {
        List<Integer> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String part : raw.split(",")) {
            try {
                out.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // 忽略非法片段
            }
        }
        return out;
    }

    private static Integer pickFriendlyTargetSeat(GameState state, Player me, String csv) {
        for (Integer id : csvInts(csv)) {
            Player p = id == null ? null : state.getSeatById(id);
            if (p != null && !p.isDead() && isFriendly(me, p) && p.getSeatId() != me.getSeatId()) {
                return id;
            }
        }
        return null;
    }

    private static Integer pickFriendlyOrSelfTargetSeat(GameState state, Player me, String csv) {
        List<Integer> ids = csvInts(csv);
        for (Integer id : ids) {
            if (id != null && id == me.getSeatId()) {
                return id;
            }
        }
        for (Integer id : ids) {
            Player p = state.getSeatById(id);
            if (p != null && !p.isDead() && isFriendly(me, p)) {
                return id;
            }
        }
        return null;
    }

    private static Integer pickTargetSeat(GameState state, Player me, String csv, boolean preferHostile) {
        List<Integer> ids = csvInts(csv);
        if (preferHostile) {
            for (Integer id : ids) {
                Player p = state.getSeatById(id);
                if (p != null && !p.isDead() && isHostile(state, me, p)) {
                    return id;
                }
            }
        }
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static List<Integer> pickLiJianPair(GameState state, Player me, String csv) {
        List<Integer> ids = csvInts(csv);
        List<Integer> hostiles = new ArrayList<>();
        for (Integer id : ids) {
            Player p = state.getSeatById(id);
            if (p != null && !p.isDead() && isHostile(state, me, p)) {
                hostiles.add(id);
            }
        }
        List<Integer> out = new ArrayList<>();
        for (Integer id : hostiles) {
            if (out.size() < 2) {
                out.add(id);
            }
        }
        for (Integer id : ids) {
            if (out.size() < 2 && !out.contains(id)) {
                out.add(id);
            }
        }
        return out;
    }

    private static Set<Integer> allowedSeats(String csv) {
        if (csv == null) {
            return null;
        }
        Set<Integer> out = new HashSet<>();
        if (!csv.isEmpty()) {
            for (String part : csv.split(",")) {
                out.add(Integer.parseInt(part.trim()));
            }
        }
        return out;
    }

    private static List<Integer> parseUidList(String raw) {
        List<Integer> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String part : raw.split(",")) {
            try {
                out.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // 忽略非法片段，保持解析健壮
            }
        }
        return out;
    }
}
