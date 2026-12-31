package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.rule.TrickRules;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 暗置身份 AI 固定策略（T4）：纯无状态、零随机源、零内部可变状态。
 *
 * <p>本类<strong>完全不读取任何角色的身份字段</strong>。只依赖自身手牌/体力、
 * 公开势力 country、装备与手牌数、座位距离、回合数及 {@code SelfPlayRunner} 预检好的合法目标集合，
 * 保证 AI 无法从他人身份字段获利，且同种子完全可复现。
 */
public final class FogAiPolicy {

    private FogAiPolicy() {
    }

    public static RequestDecision decide(GameState state, Player me, Request request) {
        if (me == null || request == null) {
            return request == null ? RequestDecision.pass() : request.getTimeoutDefault();
        }
        switch (request.getType()) {
            case PLAY:
                return decidePlay(state, me, request);
            case SHAN:
                return decideShan(state, me, request);
            case SHA:
                return decideSha(state, me, request);
            case PEACH:
                return decidePeach(state, me, request);
            case NULLIFICATION:
                return decideNullification(me, request);
            case CHOOSE_CARDS:
                return decideChooseCards(me, request);
            case CONFIRM:
                return decideConfirm(me, request);
            default:
                return RequestDecision.pass();
        }
    }

    private static RequestDecision decidePlay(GameState state, Player me, Request request) {
        List<Card> hand = new ArrayList<>(me.getHand());
        Map<String, String> ctx = request.getContext();
        boolean lianNu = me.getEquipment(EquipSlot.WEAPON)
                .map(eq -> eq.getCard().getSpellId() == 23).orElse(false);
        int shaLimit = lianNu ? Integer.MAX_VALUE : 1;

        Card equip = bestEmptySlotEquip(me, hand);
        if (equip != null) {
            return RequestDecision.ofCard(equip.getUid());
        }
        if (me.getHp() < me.getMaxHp()) {
            Card tao = firstOf(hand, Card::isTao);
            if (tao != null) {
                return RequestDecision.ofCard(tao.getUid());
            }
        }
        Card wuzhong = firstOf(hand, c -> c.getSpellId() == Card.SPELL_WUZHONG);
        if (wuzhong != null) {
            return RequestDecision.ofCard(wuzhong.getUid());
        }

        // 主动技与转化（均只用预检标志与公开信息选目标）
        if ("true".equals(ctx.get("canZhiHeng")) && hand.size() >= 3) {
            List<Card> sorted = byLowKeep(hand);
            return new RequestDecision(List.of(sorted.get(0).getUid(), sorted.get(1).getUid()),
                    List.of(), "zhiHeng");
        }
        if ("true".equals(ctx.get("canFanJian")) && !hand.isEmpty()) {
            Integer seat = bestPublicTargetSeat(state, ctx.get("fanJianTargetSeats"));
            if (seat != null) {
                return new RequestDecision(List.of(lowestUidCard(hand).getUid()), List.of(seat), "fanJian");
            }
        }
        if ("true".equals(ctx.get("canJieYin")) && hand.size() >= 2) {
            Integer seat = firstCsvSeat(ctx.get("jieYinTargetSeats"));
            if (seat != null) {
                List<Card> sorted = byLowKeep(hand);
                return new RequestDecision(List.of(sorted.get(0).getUid(), sorted.get(1).getUid()),
                        List.of(seat), "jieYin");
            }
        }
        if ("true".equals(ctx.get("canQingNang")) && hand.size() >= 2) {
            List<Integer> ids = csvInts(ctx.get("qingNangTargetSeats"));
            Integer target = null;
            for (Integer id : ids) {
                if (id != null && id == me.getSeatId()) {
                    target = me.getSeatId();
                    break;
                }
            }
            if (target == null && !ids.isEmpty()) {
                target = ids.get(0);
            }
            if (target != null) {
                List<Card> sorted = byLowKeep(hand);
                return new RequestDecision(List.of(sorted.get(0).getUid()), List.of(target), "qingNang");
            }
        }
        if ("true".equals(ctx.get("canLiJian"))) {
            List<Integer> pair = firstTwoDistinct(ctx.get("liJianTargetSeats"));
            String costRaw = ctx.get("lijianCostUid");
            if (pair.size() == 2 && costRaw != null) {
                return new RequestDecision(List.of(Integer.parseInt(costRaw)), pair, "liJian");
            }
        }
        if ("true".equals(ctx.get("canJiJiangPlay"))) {
            Player t = bestShaTarget(state, me, ctx.get("shaTargetSeats"));
            if (t != null) {
                return new RequestDecision(List.of(), List.of(t.getSeatId()), "jiJiangSha");
            }
        }
        if ("true".equals(ctx.get("canKuRou"))) {
            return new RequestDecision(List.of(), List.of(), "kuRou");
        }

        Card guohe = firstOf(hand, c -> c.getSpellId() == Card.SPELL_GUOHE);
        if (guohe != null) {
            Integer seat = bestAreaSeat(state, ctx.get("guoHeTargetSeats"));
            if (seat != null) {
                return RequestDecision.ofCard(guohe.getUid(), List.of(seat));
            }
        }
        Card shunshou = firstOf(hand, c -> c.getSpellId() == Card.SPELL_SHUNSHOU);
        if (shunshou != null) {
            Integer seat = bestAreaSeat(state, ctx.get("shunshouTargetSeats"));
            if (seat != null) {
                return RequestDecision.ofCard(shunshou.getUid(), List.of(seat));
            }
        }
        Card sha = firstOf(hand, Card::isSha);
        Player shaTarget = sha != null && me.getTurnFlags().getShaUsed() < shaLimit
                ? bestShaTarget(state, me, ctx.get("shaTargetSeats")) : null;
        if (shaTarget != null) {
            Card jiu = firstOf(hand, Card::isJiu);
            if (jiu != null && me.getTurnFlags().getJiuUsed() < 1) {
                return RequestDecision.ofCard(jiu.getUid());
            }
        }
        Card juedouEarly = firstOf(hand, c -> c.getSpellId() == Card.SPELL_JUEDOU);
        if (juedouEarly != null) {
            Integer seat = bestPublicTargetSeat(state, ctx.get("duelTargetSeats"));
            if (seat != null) {
                return RequestDecision.ofCard(juedouEarly.getUid(), List.of(seat));
            }
        }
        if (sha != null && me.getTurnFlags().getShaUsed() < shaLimit) {
            Player t = shaTarget != null ? shaTarget : bestShaTarget(state, me, ctx.get("shaTargetSeats"));
            if (t != null) {
                return RequestDecision.ofCard(sha.getUid(), List.of(t.getSeatId()));
            }
        }
        List<Integer> convUids = csvInts(ctx.get("convShaUids"));
        if (!convUids.isEmpty() && me.getTurnFlags().getShaUsed() < shaLimit) {
            Player t = bestShaTarget(state, me, ctx.get("shaTargetSeats"));
            if (t != null) {
                for (int uid : convUids) {
                    if (containsUid(request.getCandidates(), uid)) {
                        return new RequestDecision(List.of(uid), List.of(t.getSeatId()), "convert");
                    }
                }
            }
        }
        List<Integer> qiXiUids = csvInts(ctx.get("qiXiUids"));
        Integer qiXiSeat = parseIntOrNull(ctx.get("qiXiTargetSeat"));
        if (!qiXiUids.isEmpty() && qiXiSeat != null && qiXiSeat > 0) {
            return new RequestDecision(List.of(qiXiUids.get(0)), List.of(qiXiSeat), "convertGuohe");
        }
        List<Integer> guoSeUids = csvInts(ctx.get("guoSeUids"));
        Integer guoSeSeat = parseIntOrNull(ctx.get("guoSeTargetSeat"));
        if (!guoSeUids.isEmpty() && guoSeSeat != null && guoSeSeat > 0) {
            return new RequestDecision(List.of(guoSeUids.get(0)), List.of(guoSeSeat), "convertLebu");
        }

        Card lebu = firstOf(hand, Card::isLebu);
        Integer lebuSeat = firstCsvSeat(ctx.get("lebuTargetSeats"));
        if (lebu != null && lebuSeat != null) {
            return RequestDecision.ofCard(lebu.getUid(), List.of(lebuSeat));
        }
        Card juedou = firstOf(hand, c -> c.getSpellId() == Card.SPELL_JUEDOU);
        if (juedou != null) {
            Integer seat = bestPublicTargetSeat(state, ctx.get("duelTargetSeats"));
            if (seat != null) {
                return RequestDecision.ofCard(juedou.getUid(), List.of(seat));
            }
        }
        Card nanman = firstOf(hand, c -> c.getSpellId() == Card.SPELL_NANMAN);
        if (nanman != null) {
            return RequestDecision.ofCard(nanman.getUid());
        }
        Card wanjian = firstOf(hand, c -> c.getSpellId() == Card.SPELL_WANJIAN);
        if (wanjian != null && me.getHand().size() <= 6) {
            return RequestDecision.ofCard(wanjian.getUid());
        }
        Card wugu = firstOf(hand, c -> c.getSpellId() == Card.SPELL_WUGU);
        if (wugu != null && hand.size() <= 4) {
            return RequestDecision.ofCard(wugu.getUid());
        }
        Card tiesuo = firstOf(hand, Card::isTiesuo);
        if (tiesuo != null) {
            return RequestDecision.ofAction("recast", tiesuo.getUid());
        }
        return RequestDecision.pass();
    }

    private static RequestDecision decideShan(GameState state, Player me, Request request) {
        if (request.getCandidates().isEmpty()) {
            return RequestDecision.pass();
        }
        String purpose = request.getContext().getOrDefault("purpose", "");
        if (purpose.endsWith("_convert")) {
            return convertPick(request);
        }
        if ("hujia".equals(purpose)) {
            Integer lordSeat = parseIntOrNull(request.getContext().get("lordSeat"));
            Player lord = lordSeat == null ? null : state.getSeatById(lordSeat);
            if (lord == null || lord.getCountry() != me.getCountry()) {
                return RequestDecision.pass();
            }
        }
        List<Card> sorted = new ArrayList<>(request.getCandidates());
        sorted.sort(Comparator.comparingInt(Card::getUid));
        int want = Math.max(1, request.getMaxCount());
        List<Integer> uids = new ArrayList<>();
        for (int i = 0; i < Math.min(want, sorted.size()); i++) {
            uids.add(sorted.get(i).getUid());
        }
        return RequestDecision.ofCards(uids, List.of());
    }

    private static RequestDecision decideSha(GameState state, Player me, Request request) {
        if (request.getCandidates().isEmpty()) {
            return RequestDecision.pass();
        }
        String purpose = request.getContext().getOrDefault("purpose", "");
        if (purpose.endsWith("_convert")) {
            return convertPick(request);
        }
        Card sha = lowestUidCard(request.getCandidates());
        if ("jijiang".equals(purpose)) {
            Integer lordSeat = parseIntOrNull(request.getContext().get("lordSeat"));
            Player lord = lordSeat == null ? null : state.getSeatById(lordSeat);
            return lord != null && lord.getCountry() == me.getCountry()
                    ? RequestDecision.ofCard(sha.getUid()) : RequestDecision.pass();
        }
        if ("jiedao".equals(purpose)) {
            return RequestDecision.pass();
        }
        return RequestDecision.ofCard(sha.getUid());
    }

    private static RequestDecision decidePeach(GameState state, Player me, Request request) {
        List<Card> cands = request.getCandidates();
        if (cands.isEmpty()) {
            return RequestDecision.pass();
        }
        boolean selfDying = String.valueOf(me.getSeatId()).equals(String.valueOf(request.getTargetSeatId()));
        Card jiu = firstOf(cands, c -> c.isJiu() && "true".equals(request.getContext().get("canUseJiu")));
        if (selfDying && jiu != null) {
            return RequestDecision.ofCard(jiu.getUid());
        }
        Card tao = firstOf(cands, c -> c.isTao() && !c.hasConvertView());
        if (selfDying && tao != null) {
            return RequestDecision.ofCard(tao.getUid());
        }
        // 他人濒死：仅在同公开势力(country)且自身状态健康时救，避免跨势力盲目续命导致拖局（不读任何 identity）
        Player victim = state.getSeatById(request.getTargetSeatId());
        if (!selfDying && tao != null && victim != null && !victim.isDead()
                && victim.getCountry() == me.getCountry() && me.getHp() >= 3) {
            return RequestDecision.ofCard(tao.getUid());
        }
        List<Integer> convTao = csvInts(request.getContext().get("convertTaoUids"));
        if (selfDying && !convTao.isEmpty()) {
            for (Card c : cands) {
                if (convTao.contains(c.getUid())) {
                    return RequestDecision.ofCard(c.getUid());
                }
            }
        }
        return RequestDecision.pass();
    }

    private static RequestDecision decideNullification(Player me, Request request) {
        if (request.getCandidates().isEmpty()) {
            return RequestDecision.pass();
        }
        String depth = request.getContext().getOrDefault("chainDepth", "0");
        if (!"0".equals(depth)) {
            return RequestDecision.pass();
        }
        String scope = request.getContext().getOrDefault("scopeTargetSeatId", "-1");
        if (scope.equals(String.valueOf(me.getSeatId())) && me.getHp() <= 2) {
            return RequestDecision.ofCard(lowestUidCard(request.getCandidates()).getUid());
        }
        return RequestDecision.pass();
    }

    private static RequestDecision decideChooseCards(Player me, Request request) {
        List<Card> pool = new ArrayList<>(request.getCandidates());
        if (pool.isEmpty()) {
            return RequestDecision.pass();
        }
        String purpose = request.getContext().getOrDefault("purpose", "");
        if ("huogong_show".equals(purpose) || "huogong_discard".equals(purpose)) {
            pool.sort(Comparator.comparingInt(FogAiPolicy::cardKeepValue).thenComparingInt(Card::getUid));
            return RequestDecision.ofCard(pool.get(0).getUid());
        }
        Comparator<Card> comp = "discard".equals(purpose)
                ? Comparator.comparingInt(FogAiPolicy::discardKeepValue).thenComparingInt(Card::getUid)
                : Comparator.comparingInt(FogAiPolicy::cardKeepValue).thenComparingInt(Card::getUid);
        pool.sort(comp);
        int want;
        if ("zhiheng_cards".equals(purpose)) {
            want = Math.min(2, pool.size());
        } else if ("jieyin_cards".equals(purpose) || "guanshi".equals(purpose)
                || "ganglie".equals(purpose) || "juedou_zhangba".equals(purpose)) {
            want = Math.min(pool.size(), Math.max(1, Math.min(2, request.getMaxCount())));
            if (want < request.getMinCount()) {
                return RequestDecision.pass();
            }
        } else {
            want = Math.min(pool.size(), Math.max(1, request.getMinCount()));
        }
        want = Math.min(want, Math.max(1, request.getMaxCount()));
        List<Integer> uids = new ArrayList<>();
        for (int i = 0; i < want; i++) {
            uids.add(pool.get(i).getUid());
        }
        return RequestDecision.ofCards(uids, List.of());
    }

    private static RequestDecision decideConfirm(Player me, Request request) {
        String purpose = request.getContext().getOrDefault("purpose", "");
        if (purpose.startsWith("ls_yes:")) {
            return new RequestDecision(List.of(), List.of(), "ok");
        }
        if (purpose.startsWith("ls_seat:") || purpose.startsWith("sn_seat:")
                || purpose.startsWith("sn_multiSeat:")) {
            Integer seat = firstCsvSeat(request.getContext().get("candidateSeats"));
            if (seat != null) {
                return new RequestDecision(List.of(), List.of(seat), String.valueOf(seat));
            }
            return RequestDecision.pass();
        }
        if (purpose.startsWith("sn_opt:")) {
            String rawOpts = request.getContext().getOrDefault("options", "");
            String first = rawOpts.isEmpty() ? "" : rawOpts.split(",")[0];
            return request.getCandidates().isEmpty() ? RequestDecision.pass()
                    : new RequestDecision(List.of(lowestUidCard(request.getCandidates()).getUid()),
                            List.of(), first);
        }
        if ("fanjian_suit".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(), "HEART");
        }
        if ("yaoWu_choice".equals(purpose)) {
            return new RequestDecision(List.of(), List.of(), me.getHp() < me.getMaxHp() ? "heal" : "draw");
        }
        if ("liuli_target".equals(purpose)) {
            Integer seat = firstCsvSeat(request.getContext().get("candidateSeats"));
            if (seat != null) {
                return new RequestDecision(List.of(), List.of(seat), String.valueOf(seat));
            }
            return RequestDecision.pass();
        }
        return request.getCandidates().isEmpty() ? RequestDecision.pass()
                : RequestDecision.ofCard(lowestUidCard(request.getCandidates()).getUid());
    }

    private static RequestDecision convertPick(Request request) {
        List<Card> pool = new ArrayList<>(request.getCandidates());
        if (pool.isEmpty()) {
            return RequestDecision.pass();
        }
        pool.sort(Comparator.comparingInt(FogAiPolicy::cardKeepValue).thenComparingInt(Card::getUid));
        int need = Math.max(1, request.getMaxCount());
        String nc = request.getContext().get("needCount");
        Integer parsed = parseIntOrNull(nc);
        if (parsed != null) {
            need = Math.min(need, parsed);
        }
        List<Integer> uids = new ArrayList<>();
        for (int i = 0; i < Math.min(need, pool.size()); i++) {
            uids.add(pool.get(i).getUid());
        }
        return new RequestDecision(uids, List.of(), "convert");
    }

    private static Card bestEmptySlotEquip(Player me, List<Card> hand) {
        Card best = null;
        int bestScore = 0;
        for (Card c : hand) {
            EquipSlot slot = c.equipSlotOrNull();
            if (slot == null) {
                continue;
            }
            if (me.getEquipment(slot).isPresent()) {
                if (slot == EquipSlot.WEAPON && TrickRules.weaponRangeOf(c) > me.getAttackRange()) {
                    int scoreUp = 60 + TrickRules.weaponRangeOf(c);
                    if (scoreUp > bestScore) {
                        best = c;
                        bestScore = scoreUp;
                    }
                }
                continue;
            }
            int score = 40;
            if (slot == EquipSlot.WEAPON) {
                score = 50 + TrickRules.weaponRangeOf(c);
            }
            if (score > bestScore || (score == bestScore && best != null && c.getUid() < best.getUid())) {
                best = c;
                bestScore = score;
            }
        }
        return best;
    }

    private static Player bestShaTarget(GameState state, Player me, String csv) {
        Set<Integer> allowed = csv == null ? null : new HashSet<>(csvInts(csv));
        Player best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Player p : state.getSeats()) {
            if (p.isDead() || p.getSeatId() == me.getSeatId()
                    || (allowed != null && !allowed.contains(p.getSeatId()))) {
                continue;
            }
            if (!DistanceRules.isInAttackRange(state, me, p, true)) {
                continue;
            }
            int score = publicSeatScore(p);
            if (score > bestScore || (score == bestScore && best != null && p.getSeatId() < best.getSeatId())) {
                best = p;
                bestScore = score;
            }
        }
        return best;
    }

    private static Integer bestPublicTargetSeat(GameState state, String csv) {
        List<Integer> ids = csvInts(csv);
        Integer best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int seatId : ids) {
            Player p = state.getSeatById(seatId);
            if (p == null || p.isDead()) {
                continue;
            }
            int score = publicSeatScore(p);
            if (score > bestScore || (score == bestScore && best != null && seatId < best)) {
                best = seatId;
                bestScore = score;
            }
        }
        return best;
    }

    private static Integer bestAreaSeat(GameState state, String csv) {
        List<Integer> ids = csvInts(csv);
        Integer best = null;
        int bestCards = -1;
        for (int seatId : ids) {
            Player p = state.getSeatById(seatId);
            if (p == null || p.isDead()) {
                continue;
            }
            int area = p.getHand().size() + p.getEquipmentCount() + p.getJudgeArea().size();
            if (area > bestCards || (area == bestCards && best != null && seatId < best)) {
                best = seatId;
                bestCards = area;
            }
        }
        return bestCards > 0 ? best : null;
    }

    private static int publicSeatScore(Player p) {
        int killBonus = p.getHp() <= 3 ? (4 - p.getHp()) * 6 : 0;
        return p.getHand().size() * 2 + p.getEquipmentCount() * 2 + (p.getMaxHp() - p.getHp()) * 3 + killBonus;
    }

    /** 弃牌阶段保留分：优先留住进攻牌（杀/决斗/拆顺），优先弃多余桃闪与卡手牌，防止残局满手桃闪互磨。 */
    private static int discardKeepValue(Card c) {
        if (c.isTiesuo()) {
            return 4;
        }
        if (c.isLightning()) {
            return 5;
        }
        if (c.isTao()) {
            return 12;
        }
        if (c.isShan()) {
            return 14;
        }
        if (c.equipSlotOrNull() != null) {
            return 10;
        }
        if (c.isWuxie()) {
            return 16;
        }
        if (c.isSha()) {
            return 42;
        }
        if (c.getSpellId() == Card.SPELL_JUEDOU || c.getSpellId() == Card.SPELL_NANMAN
                || c.getSpellId() == Card.SPELL_WANJIAN) {
            return 38;
        }
        return 30;
    }

    private static int cardKeepValue(Card c) {
        if (c.equipSlotOrNull() != null) {
            return 16; // 手牌里的装备牌保留价值低于杀桃：弃牌时优先弃掉卡手装备，保证出杀输出
        }
        if (c.isTao()) {
            return 52;
        }
        if (c.isShan()) {
            return 42;
        }
        if (c.isWuxie()) {
            return 38;
        }
        if (c.isSha()) {
            return 20;
        }
        if (c.getSpellId() == Card.SPELL_JUEDOU) {
            return 24;
        }
        if (c.isTiesuo()) {
            return 8;
        }
        if (c.isLightning()) {
            return 4;
        }
        return 18;
    }

    private static List<Card> byLowKeep(List<Card> cards) {
        List<Card> copy = new ArrayList<>(cards);
        copy.sort(Comparator.comparingInt(FogAiPolicy::cardKeepValue).thenComparingInt(Card::getUid));
        return copy;
    }

    private static Card lowestUidCard(List<Card> cards) {
        Card best = cards.get(0);
        for (Card c : cards) {
            if (c.getUid() < best.getUid()) {
                best = c;
            }
        }
        return best;
    }

    private static Card firstOf(List<Card> list, java.util.function.Predicate<Card> pred) {
        for (Card c : list) {
            if (pred.test(c)) {
                return c;
            }
        }
        return null;
    }

    private static boolean containsUid(List<Card> list, int uid) {
        for (Card c : list) {
            if (c.getUid() == uid) {
                return true;
            }
        }
        return false;
    }

    private static Integer firstCsvSeat(String csv) {
        List<Integer> ids = csvInts(csv);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static List<Integer> firstTwoDistinct(String csv) {
        List<Integer> out = new ArrayList<>();
        for (int id : csvInts(csv)) {
            if (!out.contains(id)) {
                out.add(id);
                if (out.size() == 2) {
                    break;
                }
            }
        }
        return out;
    }

    private static List<Integer> csvInts(String raw) {
        List<Integer> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String part : raw.split(",")) {
            Integer v = parseIntOrNull(part.trim());
            if (v != null) {
                out.add(v);
            }
        }
        return out;
    }

    private static Integer parseIntOrNull(String s) {
        if (s == null) {
            return null;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
