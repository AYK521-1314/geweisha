package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** B2-P03 技能组 E1（cid 944–949、928 部分、1400 焚城）：抚蛮/战绝/勤王/陷嗣/击虚/奋励/平寇/匡弼/焚城/灭计。 */
public final class B2P03SkillsE1 {
    private B2P03SkillsE1() {
    }

    private static GameEngine e(SkillContext ctx) {
        return ctx.getEngine();
    }

    /** 1471 抚蛮：出牌阶段每名角色限一次弃1，令其得弃牌堆一杀；下回合结束前失去抚蛮牌摸牌。 */
    public static final class FuManSkill extends BaseGeneralSkill {
        public FuManSkill() {
            super(1471, "抚蛮", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_LOST, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return isOwnPlayPhase(ctx, o) && "sn_b2p2_fuman".equals(ctx.getPurpose())
                        && !e(ctx).cardsInHandAndEquip(o).isEmpty()
                        && !findShaInDiscard(ctx.getState()).isEmpty()
                        && hasUntargetedOther(ctx, o);
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                Player cur = ctx.getState().getCurrentPlayer();
                return cur != null && hasAnyFumanMarkFor(ctx, cur.getSeatId());
            }
            Player holder = ctx.getActor();
            if (holder == null) {
                return false;
            }
            for (Card c : ctx.getCards()) {
                if (ctx.getState().getGlobalMark("b2p3:fmOwner:" + c.getUid()) == o.getSeatId() + 1) {
                    return true;
                }
            }
            return false;
        }

        private boolean hasUntargetedOther(SkillContext ctx, Player o) {
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && ctx.getState().getGlobalMark("tm:b2FmTo:" + o.getSeatId()
                        + ":" + p.getSeatId()) == 0) {
                    return true;
                }
            }
            return false;
        }

        private boolean hasAnyFumanMarkFor(SkillContext ctx, int receiverSeat) {
            for (String k : ctx.getState().getGlobalMarks().keySet()) {
                if (k.startsWith("b2p3:fmRecv:") && ctx.getState().getGlobalMark(k) == receiverSeat) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                Player cur = ctx.getState().getCurrentPlayer();
                for (String k : new ArrayList<>(ctx.getState().getGlobalMarks().keySet())) {
                    if (k.startsWith("b2p3:fmRecv:") && ctx.getState().getGlobalMark(k) == cur.getSeatId()) {
                        int uid = Integer.parseInt(k.substring("b2p3:fmRecv:".length()));
                        ctx.getState().removeGlobalMark(k);
                        ctx.getState().removeGlobalMark("b2p3:fmOwner:" + uid);
                    }
                }
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LOST) {
                boolean usedOrPlayed = isUseOrPlayReason(ctx.getPurpose());
                boolean ownerDraw = false;
                for (Card c : ctx.getCards()) {
                    String key = "b2p3:fmOwner:" + c.getUid();
                    if (ctx.getState().getGlobalMark(key) == o.getSeatId() + 1) {
                        ctx.getState().removeGlobalMark(key);
                        ctx.getState().removeGlobalMark("b2p3:fmRecv:" + c.getUid());
                        e(ctx).drawCards(ctx.getActor(), 1);
                        if (usedOrPlayed) {
                            ownerDraw = true;
                        }
                    }
                }
                if (ownerDraw && !o.isDead()) {
                    e(ctx).drawCards(o, 1);
                }
                return;
            }
            List<Player> cands = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && ctx.getState().getGlobalMark("tm:b2FmTo:" + o.getSeatId()
                        + ":" + p.getSeatId()) == 0) {
                    cands.add(p);
                }
            }
            Player t = B2P03Support.targetOrChoose(ctx, cands, "b2p3_fm_t", false);
            List<Card> pool = e.cardsInHandAndEquip(o);
            List<Card> cost = B2P03Support.activeMaterials(ctx, pool, 1, 1, "b2p3_fm_cost");
            if (t == null || cost.isEmpty()) {
                return;
            }
            List<Card> shas = findShaInDiscard(ctx.getState());
            if (shas.isEmpty() || !e.discardPlayerCard(o, cost.get(0), "fuman_cost")) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2FmTo:" + o.getSeatId() + ":" + t.getSeatId(), 1);
            List<Card> nowShas = findShaInDiscard(ctx.getState());
            if (nowShas.isEmpty()) {
                return;
            }
            int idx = Math.floorMod(ctx.getState().getRound() + t.getSeatId() + cost.get(0).getUid(),
                    nowShas.size());
            Card sha = nowShas.get(idx);
            ctx.getState().getDiscardPile().remove(sha);
            sha.clearConvertView();
            t.getHand().add(sha);
            e.getSkillEngine().notifyCardGained(t, List.of(sha), "fuman_sha", o);
            ctx.getState().setGlobalMark("b2p3:fmOwner:" + sha.getUid(), o.getSeatId() + 1);
            ctx.getState().setGlobalMark("b2p3:fmRecv:" + sha.getUid(), t.getSeatId());
            ctx.setFlag("handled", true);
        }

        private boolean isUseOrPlayReason(String reason) {
            if (reason == null) {
                return false;
            }
            return reason.contains("play_card") || reason.contains("skill_sha")
                    || reason.contains("convert_play") || reason.contains("respond")
                    || reason.contains("use");
        }

        private List<Card> findShaInDiscard(GameState st) {
            List<Card> out = new ArrayList<>();
            for (Card c : st.getDiscardPile()) {
                if (c.isSha()) {
                    out.add(c);
                }
            }
            return out;
        }
    }

    /** 1472 战绝：所有非勤王手牌当决斗，你与受伤角色各摸1；累计摸≥3张本回合战绝失效。 */
    public static final class ZhanJueSkill extends BaseGeneralSkill {
        public ZhanJueSkill() {
            super(1472, "战绝", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_zhanjue".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("tm:b2ZjBan:" + o.getSeatId()) == 0
                    && !zhanjueMaterials(o).isEmpty() && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
        }

        private static List<Card> zhanjueMaterials(Player o) {
            return new ArrayList<>(o.getHand());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Card> mats = new ArrayList<>();
            for (Card c : o.getHand()) {
                if (ctx.getState().getGlobalMark("tm:b2QwFree:" + c.getUid()) == 0) {
                    mats.add(c);
                }
            }
            if (mats.isEmpty()) {
                return;
            }
            Player t = B2P03Support.targetOrChoose(ctx, B2P03Support.others(ctx.getState(), o, false),
                    "b2p3_zj_target", true);
            if (t == null) {
                return;
            }
            List<Integer> hpBefore = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                hpBefore.add(p.getHp());
            }
            e.playSkillMaterialsCard(o, mats, Card.SPELL_JUEDOU, "决斗", "normal",
                    List.of(t.getSeatId()), "zhanjue");
            int ownerDraws = 0;
            if (!o.isDead()) {
                e.drawCards(o, 1);
                ownerDraws++;
            }
            List<Player> injured = new ArrayList<>();
            List<Player> seats = ctx.getState().getSeats();
            for (int i = 0; i < seats.size(); i++) {
                Player p = seats.get(i);
                if (!p.isDead() && p.getHp() < hpBefore.get(i)) {
                    injured.add(p);
                }
            }
            for (Player p : injured) {
                e.drawCards(p, 1);
            }
            int total = ctx.getState().addGlobalMark("tm:b2ZjDrawSum:" + o.getSeatId(), ownerDraws);
            if (total >= 3) {
                ctx.getState().setGlobalMark("tm:b2ZjBan:" + o.getSeatId(), 1);
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1473 勤王：主公技限一次令其他蜀角色依次选交杀，交杀者可摸1，所得杀不计战绝。 */
    public static final class QinWangSkill extends BaseGeneralSkill {
        public QinWangSkill() {
            super(1473, "勤王", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_qinwang".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1473") == 0
                    && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (!B2P03Support.tryOncePerTurn(ctx.getState(), o, 1473)) {
                return;
            }
            List<Player> shu = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != o.getSeatId() && p.getCountry() == 2) {
                    shu.add(p);
                }
            }
            for (Player p : shu) {
                if (o.isDead() || p.isDead()) {
                    break;
                }
                Card sha = null;
                for (Card c : p.getHand()) {
                    if (c.isSha()) {
                        sha = c;
                        break;
                    }
                }
                if (sha == null || !B2P02Support.confirm(e, p, o, "b2p3_qw_give", sha)) {
                    continue;
                }
                if (B2P02Support.gainCardFrom(e, o, p, sha, "qinwang_give")) {
                    ctx.getState().setGlobalMark("tm:b2QwFree:" + sha.getUid(), 1);
                    if (B2P02Support.confirm(e, o, p, "b2p3_qw_draw", sha) && !p.isDead()) {
                        e.drawCards(p, 1);
                    }
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1474 陷嗣：准备置逆；他人可移2逆视为杀你；逆多于体力可移1逆视为你出杀。 */
    public static final class XianSiSkill extends BaseGeneralSkill {
        public XianSiSkill() {
            super(1474, "陷嗣", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                return isOwnPlayPhase(ctx, o) && "sn_b2p2_xiansi".equals(ctx.getPurpose())
                        && o.getOutsideCardsForSkill(1474).size() > o.getHp()
                        && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
            }
            if (!aliveOwner(ctx) || cur == null
                    || (ctx.getPhase() != Phase.PREPARE && ctx.getPhase() != Phase.PLAY)) {
                return false;
            }
            if (ctx.getPhase() == Phase.PREPARE) {
                return cur.getSeatId() == o.getSeatId() && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
            }
            return cur.getSeatId() != o.getSeatId() && !cur.isDead()
                    && o.getOutsideCardsForSkill(1474).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.ACTIVE_SKILL) {
                List<Card> ni = o.getOutsideCardsForSkill(1474);
                Player t = B2P03Support.targetOrChoose(ctx, B2P03Support.others(ctx.getState(), o, false),
                        "b2p3_xs_active_t", true);
                if (t != null && !ni.isEmpty()) {
                    e.discardOutsideCard(o, 1474, ni.get(0), "xiansi_active_remove");
                    e.playSkillVirtualSha(o, t, "normal", "xiansi_active");
                    ctx.setFlag("handled", true);
                }
                return;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (ctx.getPhase() == Phase.PREPARE) {
                List<Player> others = new ArrayList<>();
                for (Player p : B2P03Support.others(ctx.getState(), o, false)) {
                    if (!e.cardsInHandAndEquip(p).isEmpty()) {
                        others.add(p);
                    }
                }
                if (others.isEmpty() || !B2P02Support.confirm(e, o, others.get(0),
                        "b2p3_xs_prep", anchorCard(ctx, o))) {
                    return;
                }
                int cap = Math.min(2, others.size());
                List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_xs_two",
                        others, 0, cap, true);
                for (Integer sid : ts) {
                    Player p = ctx.getState().getSeatById(sid);
                    List<Card> pool = p == null ? List.of() : e.cardsInHandAndEquip(p);
                    List<Card> one = pool.isEmpty() ? List.of()
                            : B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_xs_card", pool, 1, 1);
                    if (!one.isEmpty() && e.putCardOutsideFrom(p, o, 1474, one.get(0), "xiansi_put")) {
                        e.getSkillEngine().notifyCardLost(p, List.of(one.get(0)), "xiansi_put");
                    }
                }
                return;
            }
            if (o.getOutsideCardsForSkill(1474).size() >= 2
                    && B2P02Support.confirm(e, cur, o, "b2p3_xs_ni_offer",
                            cur.getHand().isEmpty() ? null : cur.getHand().get(0))) {
                List<Card> ni = o.getOutsideCardsForSkill(1474);
                for (int i = 0; i < 2 && i < ni.size(); i++) {
                    e.discardOutsideCard(o, 1474, ni.get(i), "xiansi_ni_remove");
                }
                e.playSkillVirtualSha(cur, o, "normal", "xiansi_ni");
            }
        }
    }

    /** 1475 击虚：选至多体力值其他角色猜手牌有无杀，按猜错结算并摸 X。 */
    public static final class JiXuSkill extends BaseGeneralSkill {
        public JiXuSkill() {
            super(1475, "击虚", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return aliveOwner(ctx) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCard() != null
                        && ctx.getCard().isSha()
                        && ctx.getState().getGlobalMark("tm:b2JxWCnt:" + o.getSeatId()) > 0;
            }
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_jixu".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1475") == 0
                    && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                List<Integer> ts = new ArrayList<>(ctx.getTargetSeatIds());
                for (Player p : ctx.getState().getSeats()) {
                    if (!p.isDead() && ctx.getState().getGlobalMark("tm:b2JxW:" + o.getSeatId()
                            + ":" + p.getSeatId()) > 0 && !ts.contains(p.getSeatId())) {
                        ts.add(p.getSeatId());
                    }
                }
                for (Player p : ctx.getState().getSeats()) {
                    ctx.getState().removeGlobalMark("tm:b2JxW:" + o.getSeatId() + ":" + p.getSeatId());
                }
                ctx.getState().setGlobalMark("tm:b2JxWCnt:" + o.getSeatId(), 0);
                if (!ts.isEmpty()) {
                    ctx.put("b2TargetSeatOverride", ts);
                }
                return;
            }
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            int cap = Math.max(1, Math.min(o.getHp(), others.size()));
            List<Player> chosen = B2P03Support.targetsOrChoose(ctx, others, Math.min(1, cap), cap,
                    "b2p3_jx_seats", true);
            if (chosen.isEmpty() || !B2P03Support.tryOncePerTurn(ctx.getState(), o, 1475)) {
                return;
            }
            boolean hasSha = o.getHand().stream().anyMatch(Card::isSha);
            List<Player> wrong = new ArrayList<>();
            for (Player t : chosen) {
                String guess = B2P02Support.opt(e, t.getSeatId(), "b2p3_jx_guess_" + t.getSeatId(),
                        List.of("hasSha", "noSha"), anchorCard(ctx, o));
                boolean guessHas = "hasSha".equals(guess);
                e.getEventBus().publish(new com.sgsreplica.core.sgs.event.GameEvent(
                        com.sgsreplica.core.sgs.event.EventType.CARD_PLAY, o.getSeatId(), t.getSeatId(),
                        null, hasSha ? 1 : 0, Map.of("skill", "jixu_guess", "guess", guess)));
                if (guessHas != hasSha) {
                    wrong.add(t);
                }
            }
            if (hasSha) {
                YinLeiSupport.addExtraShaLimit(ctx.getState(), o.getSeatId(), wrong.size());
                for (Player t : wrong) {
                    ctx.getState().setGlobalMark("tm:b2JxW:" + o.getSeatId() + ":" + t.getSeatId(), 1);
                }
                ctx.getState().setGlobalMark("tm:b2JxWCnt:" + o.getSeatId(), wrong.size());
            } else {
                for (Player t : wrong) {
                    List<Card> pool = e.cardsInHandAndEquip(t);
                    List<Card> drop = pool.isEmpty() ? List.of()
                            : B2P02Support.chooseAnyCards(e, o.getSeatId(), "b2p3_jx_drop", pool, 1, 1);
                    if (!drop.isEmpty()) {
                        B2P02Support.discardAnyOf(e, t, drop.get(0), "jixu_drop");
                    }
                }
            }
            e.drawCards(o, wrong.size());
            ctx.setFlag("handled", true);
        }
    }

    /** 1476 奋励：手牌/体力/装备全场最多时可跳过判定摸牌/出牌/弃牌阶段，并统计跳过数供平寇。 */
    public static final class FenLiSkill extends BaseGeneralSkill {
        public FenLiSkill() {
            super(1476, "奋励", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_DISCARD_SKIP, TriggerTiming.PHASE_SKIPPED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!aliveOwner(ctx) || cur == null || cur.getSeatId() != o.getSeatId()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_SKIPPED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == o.getSeatId();
            }
            if (ctx.getTiming() == TriggerTiming.PHASE_DISCARD_SKIP) {
                int eq = o.getEquipmentCount();
                return eq > 0 && eq >= maxAlive(ctx, 3);
            }
            if (ctx.getPhase() == Phase.JUDGE || ctx.getPhase() == Phase.DRAW) {
                return o.getHand().size() >= maxAlive(ctx, 1);
            }
            if (ctx.getPhase() == Phase.PLAY) {
                return o.getHp() >= maxAlive(ctx, 2);
            }
            return false;
        }

        private int maxAlive(SkillContext ctx, int kind) {
            int m = 0;
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    int v = kind == 1 ? p.getHand().size() : (kind == 2 ? p.getHp() : p.getEquipmentCount());
                    m = Math.max(m, v);
                }
            }
            return m;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.PHASE_SKIPPED) {
                ctx.getState().addGlobalMark("tm:b2FlSkip:" + o.getSeatId(), 1);
                return;
            }
            if (B2P02Support.confirm(e(ctx), o, o, "b2p3_fenli_skip", anchorCard(ctx, o))) {
                ctx.setFlag("skipPhase", true);
                ctx.put("skipCause", "b2p3_fenli");
            }
        }
    }

    /** 1477 平寇：回合结束对至多 X 名其他角色各伤1（X=本回合跳过阶段数），超出则随机弃装备。 */
    public static final class PingKouSkill extends BaseGeneralSkill {
        public PingKouSkill() {
            super(1477, "平寇", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            return aliveOwner(ctx) && cur != null && cur.getSeatId() == o.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2FlSkip:" + o.getSeatId()) > 0
                    && !B2P03Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            int x = ctx.getState().getGlobalMark("tm:b2FlSkip:" + o.getSeatId());
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            if (!B2P02Support.confirm(e, o, others.get(0), "b2p3_pingkou", anchorCard(ctx, o))) {
                return;
            }
            List<Integer> ts = B2P02Support.chooseSeatsB2(e, o.getSeatId(), "b2p3_pk_targets",
                    others, 1, Math.min(x, others.size()), true);
            List<Player> hit = new ArrayList<>();
            for (Integer sid : ts) {
                Player p = ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead()) {
                    e.dealDamage(p, o, 1);
                    hit.add(p);
                }
            }
            if (x > ts.size()) {
                for (Player p : hit) {
                    if (!p.isDead() && !p.getEquipmentSlots().isEmpty()) {
                        Card eqCard = p.getEquipmentSlots().values().iterator().next().getCard();
                        e.discardPlayerCard(p, eqCard, "pingkou_equip");
                        break;
                    }
                }
            }
        }
    }

    /** 1478 匡弼：出牌阶段开始令其他角色置至多3牌于你武将牌至回合结束，用牌按花色触发。 */
    public static final class KuangBiSkill extends BaseGeneralSkill {
        public KuangBiSkill() {
            super(1478, "匡弼", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_USE_DECLARED, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            Player cur = ctx.getState().getCurrentPlayer();
            if (!aliveOwner(ctx) || cur == null) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return !o.getOutsideCardsForSkill(1478).isEmpty();
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return ctx.getPhase() == Phase.PLAY && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == o.getSeatId() && ctx.getCard() != null
                        && !o.getOutsideCardsForSkill(1478).isEmpty()
                        && ctx.getState().getGlobalMark("tm:b2KbTrig:" + ctx.getCard().getUid()) == 0;
            }
            return ctx.getPhase() == Phase.PLAY && cur.getSeatId() == o.getSeatId()
                    && ctx.getTiming() == TriggerTiming.PHASE_START
                    && !B2P03Support.others(ctx.getState(), o, false).isEmpty()
                    && ctx.getState().getGlobalMark("tm:b2KbPrep:" + o.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                for (Card c : o.getOutsideCardsForSkill(1478)) {
                    ctx.getState().removeGlobalMark("b2p3:kbFrom:" + c.getUid());
                    e.discardOutsideCard(o, 1478, c, "kuangbi_expire");
                }
                ctx.getState().removeGlobalMark("tm:b2KbActive:" + o.getSeatId());
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                List<Card> kb = o.getOutsideCardsForSkill(1478);
                if (kb.isEmpty()) {
                    return;
                }
                ctx.getState().setGlobalMark("tm:b2KbTrig:" + ctx.getCard().getUid(), 1);
                Card same = null;
                for (Card c : kb) {
                    if (c.getEffectiveSuit() == ctx.getCard().getEffectiveSuit()) {
                        same = c;
                        break;
                    }
                }
                Card target = same != null ? same : kb.get(Math.floorMod(ctx.getCard().getUid(), kb.size()));
                int fromSeat = ctx.getState().getGlobalMark("b2p3:kbFrom:" + target.getUid()) - 1;
                if (e.discardOutsideCard(o, 1478, target, "kuangbi_consume")) {
                    e.drawCards(o, 1);
                    Player placer = fromSeat >= 0 ? ctx.getState().getSeatById(fromSeat) : null;
                    if (same != null && placer != null && !placer.isDead()) {
                        e.drawCards(placer, 1);
                    }
                }
                return;
            }
            List<Player> others = B2P03Support.others(ctx.getState(), o, false);
            Player t = B2P03Support.targetOrChoose(ctx, others, "b2p3_kb_t", false);
            if (t == null) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2KbPrep:" + o.getSeatId(), 1);
            int maxN = Math.min(3, t.getHand().size());
            List<Card> give = maxN == 0 ? List.of()
                    : B2P02Support.chooseAnyCards(e, t.getSeatId(), "b2p3_kb_give",
                            new ArrayList<>(t.getHand()), 0, maxN);
            for (Card c : give) {
                if (e.putCardOutsideFrom(t, o, 1478, c, "kuangbi_put")) {
                    e.getSkillEngine().notifyCardLost(t, List.of(c), "kuangbi_put");
                    ctx.getState().setGlobalMark("b2p3:kbFrom:" + c.getUid(), t.getSeatId() + 1);
                }
            }
        }
    }

    /** 1479 焚城：限定选起点，其他角色依次弃比上家多的牌或受你2点火焰伤害。 */
    public static final class FenChengSkill extends BaseGeneralSkill {
        public FenChengSkill() {
            super(1479, "焚城", EnumSet.of(SkillTag.ACTIVE, SkillTag.LIMITED), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_fencheng".equals(ctx.getPurpose())
                    && !B2P03Support.limitedUsed(ctx.getState(), o.getSeatId(), 1479)
                    && (ctx.getSkillState() == null || !ctx.getSkillState().isLimitedUsed())
                    && B2P03Support.others(ctx.getState(), o, false).size() >= 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Player> seats = new ArrayList<>();
            for (Player p : ctx.getState().getSeats()) {
                if (!p.isDead()) {
                    seats.add(p);
                }
            }
            Player start = B2P03Support.targetOrChoose(ctx, seats, "b2p3_fc_start", true);
            if (start == null) {
                return;
            }
            B2P03Support.markLimitedUsed(ctx, o, 1479);
            int startIdx = seats.indexOf(start);
            int n = seats.size();
            int lastCount = 0;
            for (int k = 0; k < n; k++) {
                if (ctx.getState().isGameOver()) {
                    break;
                }
                Player p = seats.get((startIdx + k) % n);
                if (p.getSeatId() == start.getSeatId() || p.isDead()) {
                    continue;
                }
                List<Card> pool = e.cardsInHandAndEquip(p);
                List<String> opts = pool.size() >= lastCount + 1
                        ? List.of("discard", "fireDmg") : List.of("fireDmg");
                String sel = B2P02Support.opt(e, p.getSeatId(), "b2p3_fc_opt_" + k, opts, anchorCard(ctx, p));
                if ("discard".equals(sel)) {
                    int minD = lastCount + 1;
                    List<Card> drop = B2P02Support.chooseAnyCards(e, p.getSeatId(), "b2p3_fc_drop_" + k,
                            pool, minD, Math.min(pool.size(), Math.max(minD, 2 * minD)));
                    int done = 0;
                    for (Card c : drop) {
                        if (B2P02Support.discardAnyOf(e, p, c, "fencheng_drop")) {
                            done++;
                        }
                    }
                    if (done > lastCount) {
                        lastCount = done;
                        continue;
                    }
                }
                if (!p.isDead()) {
                    e.dealDamage(p, o, 2, "fire", null);
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1480 灭计：限一次将武器牌或黑色锦囊置牌堆顶，令有手牌他人弃锦囊或两张非锦囊。 */
    public static final class MieJiSkill extends BaseGeneralSkill {
        public MieJiSkill() {
            super(1480, "灭计", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Card> candidates(SkillContext ctx, Player o) {
            List<Card> out = new ArrayList<>();
            for (Card c : e(ctx).cardsInHandAndEquip(o)) {
                if (c.equipSlotOrNull() == EquipSlot.WEAPON || (c.isTrick() && c.isBlack())) {
                    out.add(c);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return isOwnPlayPhase(ctx, o) && "sn_b2p2_mieji".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + o.getSeatId() + ":1480") == 0
                    && !candidates(ctx, o).isEmpty() && !B2P03Support.others(ctx.getState(), o, true).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = e(ctx);
            List<Card> cand = candidates(ctx, o);
            List<Card> pick = B2P03Support.activeMaterials(ctx, cand, 1, 1, "b2p3_mj_mat");
            List<Player> others = B2P03Support.others(ctx.getState(), o, true);
            Player t = B2P03Support.targetOrChoose(ctx, others, "b2p3_mj_t", true);
            if (pick.isEmpty() || t == null) {
                return;
            }
            if (!e.putCardToDrawPileTop(pick.get(0), o, "mieji_top")) {
                return;
            }
            B2P03Support.tryOncePerTurn(ctx.getState(), o, 1480);
            List<Card> tricks = new ArrayList<>();
            List<Card> nonTricks = new ArrayList<>();
            for (Card c : new ArrayList<>(t.getHand())) {
                if (c.isTrick()) {
                    tricks.add(c);
                } else {
                    nonTricks.add(c);
                }
            }
            List<String> opts = new ArrayList<>();
            if (!tricks.isEmpty()) {
                opts.add("trickOne");
            }
            if (!nonTricks.isEmpty()) {
                opts.add("nonTrickTwo");
            }
            String sel = B2P02Support.opt(e, t.getSeatId(), "b2p3_mj_opt", opts, anchorCard(ctx, t));
            if ("trickOne".equals(sel) && !tricks.isEmpty()) {
                List<Card> one = B2P02Support.chooseAnyCards(e, t.getSeatId(), "b2p3_mj_tr1", tricks, 1, 1);
                if (!one.isEmpty()) {
                    e.discardPlayerCard(t, one.get(0), "mieji_trick");
                }
            } else {
                List<Card> two = B2P02Support.chooseAnyCards(e, t.getSeatId(), "b2p3_mj_nt2",
                        nonTricks, Math.min(2, nonTricks.size()), Math.min(2, nonTricks.size()));
                for (Card c : two) {
                    e.discardPlayerCard(t, c, "mieji_nontrick");
                }
            }
            ctx.setFlag("handled", true);
        }
    }
}
