package com.sgsreplica.core.sgs.session;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 出牌阶段预检属性构造与真实引擎动作执行（与 SelfPlayRunner 同源规则，不改动其已验收代码）。 */
public final class MatchPlaySupport {

    private MatchPlaySupport() {
    }

    /** 构造当前角色 PLAY 阶段的预检请求（含 AI 与 UI 提示所需的合法目标/可用主动技属性）。 */
    public static Request buildPlayRequest(GameEngine engine, Player cur) {
        List<Card> handCopy = new ArrayList<>(cur.getHand());
        boolean hasZhangba = cur.getEquipment(EquipSlot.WEAPON)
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
        List<Integer> heroSkills = cur.getHero() != null ? cur.getHero().getSkillIds() : List.of();
        boolean canRende = heroSkills.contains(31) && !handCopy.isEmpty() && hasOtherAlive(engine, cur);
        boolean multiSkillPossible = (heroSkills.contains(53) || heroSkills.contains(69)) && handCopy.size() >= 2;
        int playMax = Math.max(Math.max(hasZhangba ? 2 : 1, multiSkillPossible ? 2 : 1),
                canRende ? Math.max(1, Math.min(handCopy.size(), 4)) : 1);

        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put("round", String.valueOf(engine.getState().getRound()));
        StringBuilder convSb = new StringBuilder();
        for (int i = 0; i < convSha.size(); i++) {
            convSb.append(i == 0 ? "" : ",").append(convSha.get(i).getUid());
        }
        attrs.put("convShaUids", convSb.toString());
        attrs.put("canRende", String.valueOf(canRende));
        Card shaProbe = new Card(0, 0, Card.SPELL_SHA, "杀", Suit.CLUB, 7);
        Card duelProbe = new Card(0, 0, Card.SPELL_JUEDOU, "决斗", Suit.CLUB, 1);
        String shaTargets = legalTargetCsv(engine, cur, shaProbe);
        attrs.put("shaTargetSeats", shaTargets);
        attrs.put("duelTargetSeats", legalTargetCsv(engine, cur, duelProbe));
        putAreaTrickTargetAttrs(engine, cur, attrs);

        boolean lianNu = cur.getEquipment(EquipSlot.WEAPON)
                .map(eq -> eq.getCard().getSpellId() == 23).orElse(false);
        int shaLimitNow = lianNu ? Integer.MAX_VALUE : 1;
        attrs.put("canZhiHeng", String.valueOf(heroSkills.contains(53)
                && !engine.cardsInHandAndEquip(cur).isEmpty()));
        attrs.put("canFanJian", String.valueOf(heroSkills.contains(56) && !handCopy.isEmpty()));
        attrs.put("fanJianTargetSeats", otherAliveCsv(engine, cur));
        attrs.put("canJieYin", String.valueOf(heroSkills.contains(69) && handCopy.size() >= 2));
        attrs.put("jieYinTargetSeats", hurtCsv(engine, cur, true, true));
        attrs.put("canQingNang", String.valueOf(heroSkills.contains(65) && !handCopy.isEmpty()
                && hurtCsv(engine, cur, false, false).length() > 0));
        attrs.put("qingNangTargetSeats", hurtCsv(engine, cur, false, false));
        String liJianSeats = maleCsv(engine, cur);
        boolean canLiJian = heroSkills.contains(68) && !handCopy.isEmpty() && csvCount(liJianSeats) >= 2;
        attrs.put("canLiJian", String.valueOf(canLiJian));
        attrs.put("liJianTargetSeats", liJianSeats);
        if (canLiJian) {
            attrs.put("lijianCostUid", String.valueOf(handCopy.get(0).getUid()));
        }
        attrs.put("canJiJiangPlay", String.valueOf(heroSkills.contains(32)
                && cur.getIdentity() == Identity.LORD
                && cur.getTurnFlags().getShaUsed() < shaLimitNow
                && !shaTargets.isEmpty() && hasCountryMate(engine, cur, 2)));
        attrs.put("canKuRou", String.valueOf(heroSkills.contains(62) && cur.getHp() >= 3));
        if (heroSkills.contains(57)) {
            putConvertedSkillAttrs(engine, cur, Card.SPELL_GUOHE, "qiXi", attrs);
        }
        if (heroSkills.contains(60)) {
            putConvertedSkillAttrs(engine, cur, Card.SPELL_LEBU, "guoSe", attrs);
        }

        Request req = Request.of(RequestType.PLAY, cur.getSeatId(), cur.getSeatId(), 0,
                playCandidates, 0, Math.max(4, playMax), attrs);
        // 附本次 turn 尝试标记不影响规则；调用方通过 withAttemptedFlag 控制 AI 每回合主动技只试一次
        return req;
    }

    /** 给 AI 的 PLAY 请求附加“本回合已尝试过的主动技”过滤（真人请求保留完整标志供 UI 按钮提示）。 */
    public static Request withAttemptedFiltered(GameEngine engine, Player cur, Request base,
                                                java.util.Set<String> attemptedActive) {
        Map<String, String> attrs = new LinkedHashMap<>(base.getContext());
        String[][] pairs = {{"canZhiHeng", "zhiHeng"}, {"canFanJian", "fanJian"}, {"canJieYin", "jieYin"},
                {"canQingNang", "qingNang"}, {"canLiJian", "liJian"}};
        String[][] extraPairs = {{"canLuanWu", "luanWu"}, {"canTiaoXin", "tiaoXin"},
                {"canDiMeng", "diMeng"}, {"canZhiBa", "zhiBa"}};
        for (String[] kv : extraPairs) {
            if ("true".equals(attrs.get(kv[0])) && attemptedActive.contains(kv[1])) {
                attrs.put(kv[0], "false");
            }
        }
        String[][] uidPairs = {{"zhiJianUid", "zhiJian"}, {"duanLiangUid", "convertBingLiang"},
                {"jiuChiUid", "jiuChi"}, {"jiXiUid", "jiXi"}};
        for (String[] kv : uidPairs) {
            if (attemptedActive.contains(kv[1])) {
                attrs.remove(kv[0]);
            }
        }
        for (String[] kv : pairs) {
            if ("true".equals(attrs.get(kv[0])) && attemptedActive.contains(kv[1])) {
                attrs.put(kv[0], "false");
            }
        }
        putB2P02ActiveAttrs(engine, cur, attrs, attemptedActive);
        return Request.of(RequestType.PLAY, base.getRequesterSeatId(), base.getSourceSeatId(),
                base.getTargetSeatId(), base.getCandidates(), base.getMinCount(), base.getMaxCount(), attrs);
    }

    /** 在真实引擎入口执行 PLAY 决策；非法动作捕获规则异常返回 false 并写入 errorMsgOut（不结束阶段）。 */
    public static boolean executePlay(GameEngine engine, Player cur, RequestDecision d, String[] errorMsgOut) {
        String action = d.getAction();
        if (action == null || "pass".equals(action)) {
            return false;
        }
        try {
            switch (action) {
                case "recast" -> {
                    if (d.getSelectedCardUids().isEmpty()) {
                        return false;
                    }
                    engine.recastCard(d.getSelectedCardUids().get(0));
                    return true;
                }
                case "zhangba" -> {
                    if (d.getSelectedCardUids().size() != 2) {
                        return false;
                    }
                    engine.playVirtualSha(d.getSelectedCardUids(), d.getTargetSeatIds());
                    return true;
                }
                case "convert" -> {
                    return tryPlayConverted(engine, Card.SPELL_SHA, d);
                }
                case "convertGuohe" -> {
                    return tryPlayConverted(engine, Card.SPELL_GUOHE, d);
                }
                case "convertLebu" -> {
                    return tryPlayConverted(engine, Card.SPELL_LEBU, d);
                }
                case "luanJi" -> {
                    return tryPlayConverted(engine, Card.SPELL_WANJIAN, d);
                }
                case "huoJi" -> {
                    return tryPlayConverted(engine, Card.SPELL_HUOGONG, d);
                }
                case "renDe", "zhiHeng", "jieYin", "qingNang", "liJian" -> {
                    return engine.triggerActiveSkill(cur.getSeatId(), action,
                            d.getTargetSeatIds(), d.getSelectedCardUids());
                }
                case "fanJian" -> {
                    return engine.triggerActiveSkill(cur.getSeatId(), "fanJian", d.getTargetSeatIds(), null);
                }
                case "kuRou" -> {
                    return engine.triggerActiveSkill(cur.getSeatId(), "kuRou", List.of(), null);
                }
                case "b20_quzhou" -> {
                    return engine.triggerActiveSkill(cur.getSeatId(),
                            com.sgsreplica.core.sgs.skill.B20SkillIds.QU_ZHOU_ACTION, List.of(), null);
                }
                case "gs_gushe" -> {
                    return engine.triggerActiveSkill(cur.getSeatId(),
                            com.sgsreplica.core.sgs.skill.B2SkillIds.GU_SHE_ACTION, List.of(), null);
                }
                case "convertBingLiang" -> {
                    return tryPlayConverted(engine, Card.SPELL_BINGLIANG, d);
                }
                case "jiuChi" -> {
                    return tryPlayConverted(engine, Card.SPELL_JIU, d);
                }
                case "jiXi" -> {
                    return tryPlayConverted(engine, Card.SPELL_SHUNSHOU, d);
                }
                case "luanWu", "tiaoXin", "diMeng", "zhiJian", "zhiBa" -> {
                    return engine.triggerActiveSkill(cur.getSeatId(), action,
                            d.getTargetSeatIds(), d.getSelectedCardUids());
                }
                case "qiangXi", "qiMou", "quHu", "tianYi" -> {
                    return engine.triggerActiveSkill(cur.getSeatId(), action,
                            d.getTargetSeatIds(), d.getSelectedCardUids());
                }
                case "guHuoPlay" -> {
                    return tryPlayConverted(engine, Card.SPELL_SHA, d);
                }
                case "jiJiangSha" -> {
                    return engine.tryPlayLordProxySha(d.getTargetSeatIds());
                }
                case "sn_convert_sha" -> {
                    return tryPlayConverted(engine, Card.SPELL_SHA, d);
                }
                default -> {
                    if (action.startsWith("yl_") || action.startsWith("sn_")) {
                        return engine.triggerActiveSkill(cur.getSeatId(), action,
                                d.getTargetSeatIds(), d.getSelectedCardUids());
                    }
                    if (d.getSelectedCardUids().isEmpty()) {
                        return false;
                    }
                    engine.playCard(d.getSelectedCardUids().get(0), d.getTargetSeatIds());
                    return true;
                }
            }
        } catch (IllegalArgumentException | IllegalStateException ex) {
            if (errorMsgOut != null && errorMsgOut.length > 0) {
                errorMsgOut[0] = ex.getMessage();
            }
            return false;
        }
    }

    public static boolean isPassDecision(RequestDecision d) {
        return d == null || "pass".equals(d.getAction());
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

    private static void putAreaTrickTargetAttrs(GameEngine engine, Player cur, Map<String, String> attrs) {
        Card guoheProbe = new Card(0, 0, Card.SPELL_GUOHE, "过河拆桥", Suit.CLUB, 3);
        Card shunshouProbe = new Card(0, 0, Card.SPELL_SHUNSHOU, "顺手牵羊", Suit.DIAMOND, 3);
        Card lebuProbe = new Card(0, 0, Card.SPELL_LEBU, "乐不思蜀", Suit.HEART, 6);
        StringBuilder guohe = new StringBuilder();
        StringBuilder shunshou = new StringBuilder();
        StringBuilder lebu = new StringBuilder();
        StringBuilder bingLiang = new StringBuilder();
        Card bingProbe = new Card(0, 0, Card.SPELL_BINGLIANG, "兵粮寸断", Suit.CLUB, 5);
        for (Player t : engine.getState().getSeats()) {
            if (t.isDead() || t.getSeatId() == cur.getSeatId()) {
                continue;
            }
            boolean hasArea = !engine.cardsInAreas(t).isEmpty();
            if (hasArea && !engine.isTargetProhibited(cur, t, guoheProbe, true)) {
                guohe.append(guohe.length() == 0 ? "" : ",").append(t.getSeatId());
            }
            Card blackShun = new Card(0, 0, Card.SPELL_SHUNSHOU, "顺手牵羊", Suit.SPADE, 3);
            Card blackLeb = new Card(0, 0, Card.SPELL_LEBU, "乐不思蜀", Suit.SPADE, 6);
            if (hasArea && !engine.isTargetProhibited(cur, t, shunshouProbe, true)
                    && !engine.isTargetProhibited(cur, t, blackShun, true)) {
                int sd = DistanceRules.seatDistance(engine.getState(), cur, t, true, false, 0, 0).dis();
                if (sd <= engine.getConfig().getShunshouMaxDistance()
                        || shunshouDistUnlimited(engine, cur, shunshouProbe)) {
                    shunshou.append(shunshou.length() == 0 ? "" : ",").append(t.getSeatId());
                }
            }
            boolean dupLebu = t.getJudgeArea().stream().anyMatch(Card::isLebu);
            if (!dupLebu && !engine.isTargetProhibited(cur, t, lebuProbe, true)
                    && !engine.isTargetProhibited(cur, t, blackLeb, true)) {
                lebu.append(lebu.length() == 0 ? "" : ",").append(t.getSeatId());
            }
            boolean dupBing = t.getJudgeArea().stream().anyMatch(Card::isBingliang);
            if (!dupBing && !engine.isTargetProhibited(cur, t, bingProbe, true)) {
                bingLiang.append(bingLiang.length() == 0 ? "" : ",").append(t.getSeatId());
            }
        }
        attrs.put("guoHeTargetSeats", guohe.toString());
        attrs.put("shunshouTargetSeats", shunshou.toString());
        attrs.put("lebuTargetSeats", lebu.toString());
        attrs.put("bingLiangTargetSeats", bingLiang.toString());
        StringBuilder huoGong = new StringBuilder();
        Card huoProbe = new Card(0, 0, Card.SPELL_HUOGONG, "火攻", Suit.HEART, 2);
        for (Player t : engine.getState().getSeats()) {
            if (!t.isDead() && !t.getHand().isEmpty() && !engine.isTargetProhibited(cur, t, huoProbe, true)) {
                huoGong.append(huoGong.length() == 0 ? "" : ",").append(t.getSeatId());
            }
        }
        attrs.put("huoGongTargetSeats", huoGong.toString());
        putWindFireActiveAttrs(engine, cur, attrs, Set.of());
        putLinShanActiveAttrs(engine, cur, attrs, Set.of());
        putYinLeiActiveAttrs(engine, cur, attrs, Set.of());
        putShenFourActiveAttrs(engine, cur, attrs, Set.of());
        putB2Pack1ActiveAttrs(engine, cur, attrs, Set.of());
        putB2P02ActiveAttrs(engine, cur, attrs, Set.of());
    }

    /** B2 第 1 包王朗鼓舌 AI 固定策略预检属性（仅持 280 座位写属性，旧池零影响）。 */
    public static void putB2Pack1ActiveAttrs(GameEngine engine, Player cur, Map<String, String> attrs,
                                             Set<String> attempted) {
        if (cur != null && cur.getActiveGeneralSkillIds().contains(
                com.sgsreplica.core.sgs.skill.B2SkillIds.GU_SHE)) {
            boolean ok = com.sgsreplica.core.sgs.skill.B2WangLangSkills.canActivateGuShe(engine, cur)
                    && !attempted.contains(com.sgsreplica.core.sgs.skill.B2SkillIds.GU_SHE_ACTION);
            attrs.put("gsGuShe", String.valueOf(ok));
        }
    }
    /** B2-0 趋舟主动技 AI 固定策略预检属性（仅持 2759 座位写属性，其它武将零影响）。 */
    public static void putB20ActiveAttrs(GameEngine engine, Player cur, Map<String, String> attrs,
                                         Set<String> attempted) {
        if (cur != null && cur.getActiveGeneralSkillIds().contains(
                com.sgsreplica.core.sgs.skill.B20SkillIds.QU_ZHOU)) {
            boolean ok = com.sgsreplica.core.sgs.skill.B20MouHuangGaiSkills.canActivateQuZhou(engine, cur)
                    && !attempted.contains(com.sgsreplica.core.sgs.skill.B20SkillIds.QU_ZHOU_ACTION);
            attrs.put("b20QuZhou", String.valueOf(ok));
        }
    }

    /** B2 第 2 包界包主动技预检入口（仅对持本包主动技座位写属性，其它武将零影响）。 */
    public static void putB2P02ActiveAttrs(GameEngine engine, Player cur, Map<String, String> attrs,
                                           Set<String> attempted) {
        com.sgsreplica.core.sgs.skill.B2P02Support.putActiveAttrs(engine, cur, attrs, attempted);
    }

    /** 阴雷批主动技纯字段预检（仅阴雷武将写属性，旧池零影响；attempted 防不限次主动技刷步）。 */
    public static void putYinLeiActiveAttrs(GameEngine engine, Player cur, Map<String, String> attrs,
                                            Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        boolean any = false;
        for (Integer sid : sk) {
            if (sid != null && com.sgsreplica.core.sgs.skill.YinLeiSkillIds.contains(sid)) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }
        int seat = cur.getSeatId();
        com.sgsreplica.core.sgs.model.GameState state = engine.getState();
        boolean playStage = state.getPhase() == com.sgsreplica.core.sgs.model.Phase.PLAY
                && state.getCurrentPlayer().getSeatId() == seat;
        boolean others = false;
        for (Player p : state.getSeats()) {
            if (!p.isDead() && p.getSeatId() != seat) {
                others = true;
                break;
            }
        }
        attrs.put("ylFeiJun", String.valueOf(playStage && sk.contains(142)
                && state.getGlobalMark("as:" + seat + ":142") == 0
                && !attempted.contains("yl_feijun") && !engine.cardsInHandAndEquip(cur).isEmpty()));
        attrs.put("ylShenShiYang", String.valueOf(playStage && sk.contains(151)
                && com.sgsreplica.core.sgs.skill.ConversionStateMachine.isYang(state, seat, 151)
                && state.getGlobalMark(
                        com.sgsreplica.core.sgs.skill.ConversionStateMachine.turnLimitKey(seat, 151)) == 0
                && !attempted.contains("yl_shenshi_yang")));
        attrs.put("ylChengLve", String.valueOf(playStage && sk.contains(152)
                && state.getGlobalMark(
                        com.sgsreplica.core.sgs.skill.ConversionStateMachine.turnLimitKey(seat, 152)) == 0
                && !attempted.contains("yl_chenglve")));
        boolean openSlot = !cur.isEquipSlotAbolished(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON)
                || !cur.isEquipSlotAbolished(com.sgsreplica.core.sgs.model.EquipSlot.ARMOR)
                || !cur.isEquipSlotAbolished(com.sgsreplica.core.sgs.model.EquipSlot.HORSE_MINUS)
                || !cur.isEquipSlotAbolished(com.sgsreplica.core.sgs.model.EquipSlot.TREASURE);
        attrs.put("ylJueYan", String.valueOf(playStage && sk.contains(163) && openSlot
                && state.getGlobalMark("as:" + seat + ":163") == 0
                && !attempted.contains("yl_jueyan")));
        String equipUid = "";
        for (com.sgsreplica.core.sgs.model.EquipSlot slot : com.sgsreplica.core.sgs.model.EquipSlot.values()) {
            if (cur.getEquipment(slot).isPresent()) {
                equipUid = String.valueOf(cur.getEquipment(slot).get().getCard().getUid());
                break;
            }
        }
        attrs.put("ylHuaiRouUid", equipUid);
        attrs.put("ylHuaiRou", String.valueOf(playStage && sk.contains(165) && !equipUid.isEmpty()
                && !attempted.contains("yl_huairou")));
        boolean fieldCard = false;
        for (Player p : state.getSeats()) {
            if (!p.isDead() && (!p.getEquipmentSlots().isEmpty() || !p.getJudgeArea().isEmpty())) {
                fieldCard = true;
                break;
            }
        }
        attrs.put("ylQingCe", String.valueOf(playStage && sk.contains(169)
                && !cur.getOutsideCardsForSkill(167).isEmpty() && fieldCard
                && !attempted.contains("yl_qingce")));
        attrs.put("ylZhenLiangYang", String.valueOf(playStage && sk.contains(156)
                && com.sgsreplica.core.sgs.skill.ConversionStateMachine.isYang(state, seat, 156)
                && !cur.getOutsideCardsForSkill(155).isEmpty()
                && state.getGlobalMark(
                        com.sgsreplica.core.sgs.skill.ConversionStateMachine.turnLimitKey(seat, 156)) == 0
                && !attempted.contains("yl_zhenliang_yang")));
        attrs.put("ylXiongLuan", String.valueOf(playStage && sk.contains(170) && others
                && state.getGlobalMark("lim:" + seat + ":170") == 0
                && !attempted.contains("yl_xiongluan")));
    }


    /** B1-3a 经典神将主动技纯字段预检：非神将座位零副作用返回，旧池属性与事件轨迹完全不变。 */
    public static void putShenActiveAttrs(GameEngine engine, Player cur, Map<String, String> attrs,
                                          Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        boolean any = false;
        for (Integer sid : sk) {
            if (sid != null && com.sgsreplica.core.sgs.skill.ShenSkillIds.contains(sid)) {
                any = true;
                break;
            }
        }
        if (!any) {
            return;
        }
        int seat = cur.getSeatId();
        com.sgsreplica.core.sgs.model.GameState state = engine.getState();
        boolean playStage = state.getPhase() == com.sgsreplica.core.sgs.model.Phase.PLAY
                && state.getCurrentPlayer().getSeatId() == seat;
        int others = 0;
        int chainedOthers = 0;
        for (Player p : state.getSeats()) {
            if (!p.isDead() && p.getSeatId() != seat) {
                others++;
                if (p.isChained()) {
                    chainedOthers++;
                }
            }
        }
        int ren = cur.getMark(com.sgsreplica.core.sgs.skill.ShenSkillSupport.MARK_REN);
        int baoNu = cur.getMark(com.sgsreplica.core.sgs.skill.ShenSkillSupport.MARK_BAONU);
        int junLve = cur.getMark(com.sgsreplica.core.sgs.skill.ShenSkillSupport.MARK_JUNLVE);
        attrs.put("snGongXin", String.valueOf(playStage && sk.contains(304)
                && state.getGlobalMark("as:" + seat + ":304") == 0 && others > 0));
        attrs.put("snYeYan", String.valueOf(playStage && sk.contains(306)
                && state.getGlobalMark("lim:" + seat + ":306") == 0 && others > 0));
        attrs.put("snWuQian", String.valueOf(playStage && sk.contains(314) && baoNu >= 2 && others > 0));
        attrs.put("snShenFen", String.valueOf(playStage && sk.contains(315)
                && state.getGlobalMark("as:" + seat + ":315") == 0 && baoNu >= 6 && others > 0));
        attrs.put("snCuiKe", String.valueOf(playStage && sk.contains(175)
                && !attempted.contains("sn_cuike")));
        attrs.put("snZhanHuo", String.valueOf(playStage && sk.contains(176)
                && state.getGlobalMark("lim:" + seat + ":176") == 0 && junLve > 0 && chainedOthers > 0));
        attrs.put("snPoXi", String.valueOf(playStage && sk.contains(179)
                && state.getGlobalMark("as:" + seat + ":179") == 0 && others > 0
                && hasFourSuitsForPoXi(engine, cur)));
        attrs.put("snJiLue", String.valueOf(playStage && sk.contains(321) && ren >= 1
                && state.getGlobalMark("as:" + seat + ":321") == 0
                && !attempted.contains("sn_jilue")));
        attrs.put("snJlZhiheng", String.valueOf(playStage && sk.contains(689) && ren >= 1
                && state.getGlobalMark("as:" + seat + ":689") == 0
                && !engine.cardsInHandAndEquip(cur).isEmpty()));
        // 预检一条确实合法的转化杀（武神/龙怒/龙魂），避免 AI 因未判距离/次数产生非法尝试
        if (playStage && (sk.contains(3645) || sk.contains(3647) || sk.contains(317))) {
            String convUid = "";
            String convTargets = "";
            for (Card c : engine.queryConvertibleMaterials(cur, Card.SPELL_SHA, "play")) {
                for (Player t : state.getSeats()) {
                    if (t.isDead() || t.getSeatId() == seat) {
                        continue;
                    }
                    if (engine.canPlayConvertedCard(Card.SPELL_SHA, List.of(c.getUid()),
                            List.of(t.getSeatId()))) {
                        convUid = String.valueOf(c.getUid());
                        convTargets = String.valueOf(t.getSeatId());
                        break;
                    }
                }
                if (!convUid.isEmpty()) {
                    break;
                }
            }
            attrs.put("snConvShaUid", convUid);
            attrs.put("snConvShaTargetSeats", convTargets);
        }
    }

    /** B1-3b 线上神武主动技预检属性：仅持有 13 将初始技能且处本人出牌阶段时写键，旧池零副作用。 */
    public static void putShenFourActiveAttrs(GameEngine engine, Player cur, Map<String, String> attrs,
                                              Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        boolean any = false;
        for (Integer sid : sk) {
            if (sid != null && com.sgsreplica.core.sgs.skill.ShenFourSkillIds.containsInitial(sid)) {
                any = true;
                break;
            }
        }
        if (!any || cur.isDead()) {
            return;
        }
        com.sgsreplica.core.sgs.model.GameState state = engine.getState();
        boolean playStage = state.getPhase() == com.sgsreplica.core.sgs.model.Phase.PLAY
                && state.getCurrentPlayer() != null
                && state.getCurrentPlayer().getSeatId() == cur.getSeatId();
        if (!playStage) {
            return;
        }
        int seat = cur.getSeatId();
        int others = 0;
        for (Player p : state.getSeats()) {
            if (!p.isDead() && p.getSeatId() != seat) {
                others++;
            }
        }
        if (others == 0) {
            return;
        }
        attrs.put("sn4PingXiang", String.valueOf(sk.contains(324) && cur.getMaxHp() > 9
                && state.getGlobalMark("lim:" + seat + ":324") == 0 && !attempted.contains("sn_pingxiang")));
        int scLimit = Math.min(5, 1 + Math.max(0, cur.getMark("scMod")));
        attrs.put("sn4ShenCai", String.valueOf(sk.contains(327)
                && state.getGlobalMark("tm:scUsed:" + seat) < scLimit && !attempted.contains("sn_shencai")));
        attrs.put("sn4CuiJue", String.valueOf(sk.contains(339) && !engine.cardsInHandAndEquip(cur).isEmpty()
                && !attempted.contains("sn_cuijue")));
        if (sk.contains(341) && !attempted.contains("sn_zhuangpo")) {
            boolean canDuel = false;
            for (com.sgsreplica.core.sgs.model.Card m
                    : engine.queryConvertibleMaterials(cur, com.sgsreplica.core.sgs.model.Card.SPELL_JUEDOU,
                            "play")) {
                for (Player t : state.getSeats()) {
                    if (!t.isDead() && t.getSeatId() != seat && engine.canPlayConvertedCard(
                            com.sgsreplica.core.sgs.model.Card.SPELL_JUEDOU,
                            List.of(m.getUid()), List.of(t.getSeatId()))) {
                        canDuel = true;
                        break;
                    }
                }
                if (canDuel) {
                    break;
                }
            }
            attrs.put("sn4ZhuangPo", String.valueOf(canDuel));
        }
        attrs.put("sn4LvXin", String.valueOf(sk.contains(343) && !cur.getHand().isEmpty()
                && state.getGlobalMark("tm:lvUsed:" + seat) == 0 && !attempted.contains("sn_lv_xin")));
        attrs.put("sn4HuanDao", String.valueOf(sk.contains(344)
                && state.getGlobalMark("lim:" + seat + ":344") == 0 && !attempted.contains("sn_huan_dao")));
        attrs.put("sn4ChouXi", String.valueOf(sk.contains(3765) && !cur.getHand().isEmpty()
                && hasUnusedMingTarget(state, seat) && !attempted.contains("sn_chou_xi")));
        attrs.put("sn4JiChao", String.valueOf(sk.contains(3766)
                && state.getGlobalMark("tm:jcUsed:" + seat) == 0 && !attempted.contains("sn_ji_chao")));
        attrs.put("sn4YinZhi", String.valueOf(sk.contains(3864)
                && state.getGlobalMark("tm:yzUsed:" + seat) == 0 && !attempted.contains("sn_yin_zhi")));
    }

    private static boolean hasUnusedMingTarget(com.sgsreplica.core.sgs.model.GameState st, int seat) {
        for (Player p : st.getSeats()) {
            for (com.sgsreplica.core.sgs.model.Card c
                    : p.getOutsideCardsForSkill(3764)) {
                int sp = c.getSpellId();
                boolean basicOrNormal = c.isSha() || c.isShan() || c.isTao() || c.isJiu()
                        || (c.isTrick() && !c.isDelayedTrick());
                if (basicOrNormal && st.getGlobalMark("tm:cxNm:" + seat + ":" + sp) == 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasFourSuitsForPoXi(GameEngine engine, Player cur) {
        java.util.Set<com.sgsreplica.core.sgs.model.Suit> suits = new java.util.HashSet<>();
        for (Card c : cur.getHand()) {
            suits.add(c.getEffectiveSuit());
        }
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != cur.getSeatId()) {
                for (Card c : p.getHand()) {
                    suits.add(c.getEffectiveSuit());
                }
                if (suits.size() >= 4) {
                    return true;
                }
            }
        }
        return suits.size() >= 4;
    }

    /** 顺手距离无限制预检：按手牌顺手花色判成略豁免（与 42/58 池历史预检调用序完全一致）。 */
    public static boolean shunshouDistUnlimited(GameEngine engine, Player cur, Card fallbackProbe) {
        boolean hasTySub = false;
        for (Card hc : List.copyOf(cur.getHand())) {
            if (engine.getState().getGlobalMark("tySub:" + cur.getSeatId() + ":" + hc.getUid()) > 0) {
                hasTySub = true;
                break;
            }
        }
        if (hasTySub) {
            boolean anyShun = false;
            for (Card c : List.copyOf(cur.getHand())) {
                if (c.getSpellId() == Card.SPELL_SHUNSHOU) {
                    anyShun = true;
                    if (!engine.getSkillEngine().isTrickDistanceUnlimited(cur, c)) {
                        return false;
                    }
                }
            }
            return anyShun;
        }
        for (Card c : List.copyOf(cur.getHand())) {
            if (c.getSpellId() == Card.SPELL_SHUNSHOU) {
                if (engine.getSkillEngine().isTrickDistanceUnlimited(cur, c)) {
                    return true;
                }
            }
        }
        return cur.getHand().stream().noneMatch(c -> c.getSpellId() == Card.SPELL_SHUNSHOU)
                && engine.getSkillEngine().isTrickDistanceUnlimited(cur, fallbackProbe);
    }

    /** 林山批主动/可主动触发技能纯字段预检（不触发 CARD_CONVERT 广播，牌与目标严格对应真实执行校验）。 */
    public static void putLinShanActiveAttrs(GameEngine engine, Player cur, Map<String, String> attrs,
                                             Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        int seat = cur.getSeatId();
        boolean others = false;
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != seat) {
                others = true;
                break;
            }
        }
        attrs.put("canLuanWu", String.valueOf(sk.contains(118) && others
                && engine.getState().getGlobalMark("lim:" + seat + ":118") == 0
                && !attempted.contains("luanWu")));

        StringBuilder tx = new StringBuilder();
        if (sk.contains(125)) {
            for (Player p : engine.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != seat
                        && DistanceRules.isInAttackRange(engine.getState(), p, cur, true)) {
                    tx.append(tx.length() == 0 ? "" : ",").append(p.getSeatId());
                }
            }
        }
        attrs.put("canTiaoXin", String.valueOf(sk.contains(125) && tx.length() > 0
                && !attempted.contains("tiaoXin")));
        attrs.put("tiaoXinTargetSeats", tx.toString());

        String pair = "";
        int ownCards = engine.cardsInHandAndEquip(cur).size();
        List<Player> othersList = new ArrayList<>();
        List<Player> hostileOthers = new ArrayList<>();
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != seat) {
                othersList.add(p);
                if (com.sgsreplica.core.sgs.ai.AiPlayerController.isHostile(engine.getState(), cur, p)) {
                    hostileOthers.add(p);
                }
            }
        }
        for (int i = 0; i < hostileOthers.size() && pair.isEmpty(); i++) {
            for (int j = i + 1; j < hostileOthers.size(); j++) {
                Player a = hostileOthers.get(i);
                Player b = hostileOthers.get(j);
                if (Math.abs(a.getHand().size() - b.getHand().size()) <= ownCards) {
                    pair = a.getSeatId() + "," + b.getSeatId();
                    break;
                }
            }
        }
        attrs.put("canDiMeng", String.valueOf(sk.contains(121) && !pair.isEmpty()
                && !attempted.contains("diMeng")));
        attrs.put("diMengPairSeats", pair);

        for (Card c : cur.getHand()) {
            EquipSlot slot = c.equipSlotOrNull();
            if (!sk.contains(133) || attempted.contains("zhiJian")
                    || slot == null || attrs.get("zhiJianUid") != null) {
                continue;
            }
            for (Player p : othersList) {
                if (p.getEquipment(slot).isEmpty() && !attempted.contains("zhiJian")) {
                    attrs.put("zhiJianUid", String.valueOf(c.getUid()));
                    attrs.put("zhiJianSeat", String.valueOf(p.getSeatId()));
                    break;
                }
            }
        }

        if (sk.contains(132)) {
            // 制霸绑定在孙策身上，吴角色在下方通用检查中以领主为目标触发
        }
        Player lord = null;
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getIdentity() == Identity.LORD
                    && p.getActiveGeneralSkillIds().contains(132)
                    && p.getSeatId() != seat && cur.getCountry() == 3) {
                lord = p;
            }
        }
        if (lord != null && !cur.getHand().isEmpty() && !lord.getHand().isEmpty()
                && !attempted.contains("zhiBa")) {
            attrs.put("canZhiBa", "true");
            attrs.put("zhiBaLordSeat", String.valueOf(lord.getSeatId()));
        }

        if (sk.contains(380) && !attempted.contains("duanLiang")) {
            Card mat = null;
            for (Card c : cur.getHand()) {
                if (isDuanLiangMaterial(c)) {
                    mat = c;
                    break;
                }
            }
            if (mat == null) {
                for (EquipSlot es : EquipSlot.values()) {
                    if (cur.getEquipment(es).isPresent() && isDuanLiangMaterial(cur.getEquipment(es).get().getCard(
                            ))) {
                        mat = cur.getEquipment(es).get().getCard();
                        break;
                    }
                }
            }
            if (mat != null) {
                Card probe = new Card(0, 0, Card.SPELL_BINGLIANG, "兵粮寸断", Suit.CLUB, 5);
                for (Player p : othersList) {
                    boolean dup = p.getJudgeArea().stream().anyMatch(Card::isBingliang);
                    int sd = DistanceRules.seatDistance(engine.getState(), cur, p, true, false, 0, 0).dis();
                    if (!dup && sd <= engine.getConfig().getBingliangMaxDistance()
                            && !engine.isTargetProhibited(cur, p, probe, true)) {
                        attrs.put("duanLiangUid", String.valueOf(mat.getUid()));
                        attrs.put("duanLiangTargetSeat", String.valueOf(p.getSeatId()));
                        break;
                    }
                }
            }
        }

        if (sk.contains(109) && cur.getTurnFlags().getJiuUsed() < engine.getConfig().getDefaultJiuLimit()) {
            for (Card c : cur.getHand()) {
                if (c.getEffectiveSuit() == Suit.SPADE && !c.hasConvertView()) {
                    attrs.put("jiuChiUid", String.valueOf(c.getUid()));
                    break;
                }
            }
        }

        if (sk.contains(139) && !attempted.contains("jiXi")
                && !cur.getOutsideCardsForSkill(123).isEmpty()) {
            Card tian = cur.getOutsideCardsForSkill(123).get(0);
            Card probe = new Card(0, 0, Card.SPELL_SHUNSHOU, "顺手牵羊", Suit.DIAMOND, 3);
            for (Player p : othersList) {
                int sd = DistanceRules.seatDistance(engine.getState(), cur, p, true, false, 0, 0).dis();
                if (!engine.cardsInAreas(p).isEmpty() && sd <= engine.getConfig().getShunshouMaxDistance()
                        && !engine.isTargetProhibited(cur, p, probe, true)) {
                    attrs.put("jiXiUid", String.valueOf(tian.getUid()));
                    attrs.put("jiXiTargetSeat", String.valueOf(p.getSeatId()));
                    break;
                }
            }
        }
    }

    private static boolean isDuanLiangMaterial(Card c) {
        return c != null && c.isBlack() && (c.isSha() || c.isShan() || c.isTao() || c.isJiu()
                || c.equipSlotOrNull() != null);
    }

    /** 风火批主动技纯字段预检（不调 CARD_CONVERT 等 emit，避免给默认自对局增加 SKILL_TRIGGER 事件）。 */
    private static List<Integer> allOtherAliveIds(GameEngine engine, Player cur) {
        List<Integer> ids = new ArrayList<>();
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != cur.getSeatId()) {
                ids.add(p.getSeatId());
            }
        }
        return ids;
    }

    public static void putWindFireActiveAttrs(GameEngine engine, Player cur, Map<String, String> attrs,
                                              Set<String> attempted) {
        List<Integer> sk = cur.getActiveGeneralSkillIds();
        Map<String, String> attrsMut = attrs;
        boolean hasWeapon = cur.getHand().stream().anyMatch(c -> c.equipSlotOrNull() == EquipSlot.WEAPON)
                || cur.getEquipment(EquipSlot.WEAPON).isPresent();
        attrsMut.put("canQiangXi", String.valueOf(sk.contains(91) && (cur.getHp() >= 3 || hasWeapon)
                && !attempted.contains("qiangXi")));
        StringBuilder quHuSeats = new StringBuilder();
        StringBuilder tySeats = new StringBuilder();
        for (Player t : engine.getState().getSeats()) {
            if (t.isDead() || t.getSeatId() == cur.getSeatId() || t.getHand().isEmpty()
                    || engine.getSkillEngine().isPindianTargetProhibited(t)) {
                continue;
            }
            tySeats.append(tySeats.length() == 0 ? "" : ",").append(t.getSeatId());
            if (t.getHp() > cur.getHp()) {
                quHuSeats.append(quHuSeats.length() == 0 ? "" : ",").append(t.getSeatId());
            }
        }
        attrsMut.put("canQuHu", String.valueOf(sk.contains(92) && !cur.getHand().isEmpty()
                && quHuSeats.length() > 0 && !attempted.contains("quHu")));
        attrsMut.put("quHuTargetSeats", quHuSeats.toString());
        attrsMut.put("canTianYi", String.valueOf(sk.contains(99) && !cur.getHand().isEmpty()
                && tySeats.length() > 0 && !attempted.contains("tianYi")));
        attrsMut.put("tianYiTargetSeats", tySeats.toString());
        boolean qmUsed = engine.getState().getGlobalMark("lim:" + cur.getSeatId() + ":296") > 0;
        attrsMut.put("canQiMou", String.valueOf(sk.contains(296) && cur.getHp() >= 2 && !qmUsed
                && !attempted.contains("qiMou")));
        // 蛊惑：挑一张非杀手牌声明普通杀（预检 canPlayConvertedCard 验证本回合未用）
        if (sk.contains(469) && !cur.getHand().isEmpty()) {
            Card mat = cur.getHand().stream().filter(c -> !c.isSha()).findFirst().orElse(cur.getHand().get(0));
            String shaCsv = attrs.get("shaTargetSeats");
            if (shaCsv != null && !shaCsv.isEmpty() && !attempted.contains("guHuo")) {
                int seat = Integer.parseInt(shaCsv.split(",")[0].trim());
                if (engine.canPlayConvertedCard(Card.SPELL_SHA, List.of(mat.getUid()), List.of(seat))) {
                    attrsMut.put("canGuHuo", "true");
                    attrsMut.put("guHuoMaterialUid", String.valueOf(mat.getUid()));
                    attrsMut.put("guHuoTargetSeat", String.valueOf(seat));
                    return;
                }
            }
        }
        attrsMut.put("canGuHuo", "false");
        if (sk.contains(102) && !attempted.contains("luanJi")) {
            Map<String, Integer> suitFirst = new java.util.HashMap<>();
            for (Card c : cur.getHand()) {
                Integer first = suitFirst.get(c.getEffectiveSuit().name());
                if (first != null && engine.canPlayConvertedCard(Card.SPELL_WANJIAN,
                        List.of(first, c.getUid()), allOtherAliveIds(engine, cur))) {
                    attrsMut.put("luanJiUids", first + "," + c.getUid());
                    StringBuilder ljTargets = new StringBuilder();
                    for (Player t : engine.getState().getSeats()) {
                        if (!t.isDead() && t.getSeatId() != cur.getSeatId()) {
                            ljTargets.append(ljTargets.length() == 0 ? "" : ",").append(t.getSeatId());
                        }
                    }
                    attrsMut.put("luanJiTargetSeats", ljTargets.toString());
                    break;
                }
                suitFirst.put(c.getEffectiveSuit().name(), c.getUid());
            }
        }
        if (sk.contains(97)) {
            String hgCsv = attrs.get("huoGongTargetSeats");
            if (hgCsv != null && !hgCsv.isEmpty()) {
                int tSeat = Integer.parseInt(hgCsv.split(",")[0].trim());
                for (Card c : cur.getHand()) {
                    if (c.isRed() && engine.canPlayConvertedCard(Card.SPELL_HUOGONG,
                            List.of(c.getUid()), List.of(tSeat))) {
                        attrsMut.put("huoJiUid", String.valueOf(c.getUid()));
                        attrsMut.put("huoJiTargetSeat", String.valueOf(tSeat));
                        break;
                    }
                }
            }
        }
        if (sk.contains(94)) {
            for (Card c : cur.getHand()) {
                if (c.getEffectiveSuit() == com.sgsreplica.core.sgs.model.Suit.CLUB && !c.isTiesuo()) {
                    attrsMut.put("lianHuanClubUid", String.valueOf(c.getUid()));
                    break;
                }
            }
        }
    }

    private static void putConvertedSkillAttrs(GameEngine engine, Player cur, int targetSpellId,
                                               String keyPrefix, Map<String, String> playAttrs) {
        List<Card> mats = engine.queryConvertibleMaterials(cur, targetSpellId, "play");
        if (mats.isEmpty()) {
            return;
        }
        mats.sort(Comparator.comparingInt(Card::getUid));
        List<Player> targets = new ArrayList<>(engine.getState().getSeats());
        targets.sort((a, b) -> Integer.compare(a.getSeatId(), b.getSeatId()));
        for (Card m : mats) {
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

    private static String legalTargetCsv(GameEngine engine, Player self, Card probe) {
        StringBuilder sb = new StringBuilder();
        for (Player p : engine.getState().getSeats()) {
            if (p.getSeatId() != self.getSeatId() && !p.isDead()
                    && !engine.isTargetProhibited(self, p, probe, true)) {
                sb.append(sb.length() == 0 ? "" : ",").append(p.getSeatId());
            }
        }
        return sb.toString();
    }

    private static boolean hasOtherAlive(GameEngine engine, Player self) {
        return !otherAliveCsv(engine, self).isEmpty();
    }

    private static String otherAliveCsv(GameEngine engine, Player self) {
        StringBuilder sb = new StringBuilder();
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != self.getSeatId()) {
                sb.append(sb.length() == 0 ? "" : ",").append(p.getSeatId());
            }
        }
        return sb.toString();
    }

    private static String hurtCsv(GameEngine engine, Player self, boolean maleOnly, boolean excludeSelf) {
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
            sb.append(sb.length() == 0 ? "" : ",").append(p.getSeatId());
        }
        return sb.toString();
    }

    private static String maleCsv(GameEngine engine, Player self) {
        StringBuilder sb = new StringBuilder();
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getGender() == 1 && p.getSeatId() != self.getSeatId()) {
                sb.append(sb.length() == 0 ? "" : ",").append(p.getSeatId());
            }
        }
        return sb.toString();
    }

    private static int csvCount(String csv) {
        return csv == null || csv.isEmpty() ? 0 : csv.split(",").length;
    }

    private static boolean hasCountryMate(GameEngine engine, Player self, int country) {
        for (Player p : engine.getState().getSeats()) {
            if (!p.isDead() && p.getSeatId() != self.getSeatId() && p.getCountry() == country) {
                return true;
            }
        }
        return false;
    }
}
