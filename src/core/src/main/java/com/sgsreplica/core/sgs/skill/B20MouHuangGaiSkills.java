package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.m3.DeckTopRevealLimit;
import com.sgsreplica.core.m3.HandCardDamageBonus;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * B2-0 谋黄盖（cid=1682）【烈计 2758】【趋舟 2759】：严格按客户端 Lua + datapack + 实机详情标签实现。
 *
 * <ul>
 *   <li>烈计：客户端详情「被」标、Attribute=40、XianJi.lua SkillActiveMode.ASK（可询问触发，非锁定）；
 *       每结算完一张本人使用的锦囊牌后可令当前手中伤害牌伤害 +1（按实体卡 uid 累加层数，直至回合结束）。</li>
 *   <li>趋舟：客户端详情「主」标、Attribute=8、QuZhou.lua timeLimitRound=1；出牌阶段限一次亮牌堆顶，
 *       杀则选目标使用并弃置此前其他亮出牌（QuZhouOptWindow.lua:90-93），非杀二选一获得（下锚）或再亮（冲帆），
 *       非杀亮牌数达到存活人数自动获得全部（QuZhou.lua:44-48）。</li>
 * </ul>
 */
public final class B20MouHuangGaiSkills {
    private B20MouHuangGaiSkills() {
    }

    static String quZhouTurnKey(int seatId) {
        return "tm:b20qz:" + seatId;
    }

    /** 趋舟纯只读预检（供 AI 固定策略与 UI 按钮可用态共用，保证自对局不卡死）。 */
    public static boolean canActivateQuZhou(GameEngine engine, Player owner) {
        if (engine == null || owner == null || owner.isDead()) {
            return false;
        }
        GameState st = engine.getState();
        if (st == null || st.isGameOver() || st.getPhase() != Phase.PLAY) {
            return false;
        }
        Player cur = st.getCurrentPlayer();
        if (cur == null || cur.getSeatId() != owner.getSeatId()) {
            return false;
        }
        if (st.getGlobalMark(quZhouTurnKey(owner.getSeatId())) > 0) {
            return false;
        }
        return st.getDrawPile().size() > 0 || !st.getDiscardPile().isEmpty();
    }

    static final class LieJiSkill extends BaseGeneralSkill {
        LieJiSkill() {
            super(B20SkillIds.LIE_JI, "烈计", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_SETTLED, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_SETTLED) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().isTrick();
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext dc = ctx.getDamage();
                return dc != null && !dc.isPrevented()
                        && dc.getSource() != null && dc.getSource().getSeatId() == owner.getSeatId()
                        && !Boolean.TRUE.equals(dc.getAttributes().get("b20LieJiApplied"))
                        && damageBonus(ctx.getState(), owner.getSeatId(), dc) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return ctx.getActor() == null || ctx.getActor().getSeatId() == owner.getSeatId();
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameState st = ctx.getState();
            GameEngine e = ctx.getEngine();
            switch (ctx.getTiming()) {
                case CARD_SETTLED -> {
                    if (ShenSkillSupport.confirm(e, owner.getSeatId(), "b20_lieji", owner, ctx.getCard())) {
                        int n = HandCardDamageBonus.applyToHand(st, owner.getSeatId(),
                                new ArrayList<>(owner.getHand()), -1, 1);
                        ctx.setNumeric("liejiBuffedCount", n);
                    }
                }
                case DAMAGE_BEFORE -> {
                    DamageContext dc = ctx.getDamage();
                    int bonus = damageBonus(st, owner.getSeatId(), dc);
                    dc.getAttributes().put("b20LieJiApplied", Boolean.TRUE);
                    if (bonus > 0) {
                        dc.addAmount(bonus);
                    }
                }
                case TURN_END -> HandCardDamageBonus.clearOwner(st, owner.getSeatId());
                default -> {
                    // 未监听的其它时机不处理
                }
            }
        }

        private static int damageBonus(GameState st, int seatId, DamageContext dc) {
            int total = 0;
            List<Card> mats = dc.getSourceCards();
            if (mats != null && !mats.isEmpty()) {
                List<Integer> seen = new ArrayList<>();
                for (Card c : mats) {
                    if (c != null && !seen.contains(c.getUid())) {
                        seen.add(c.getUid());
                        total += HandCardDamageBonus.bonusOf(st, seatId, c);
                    }
                }
            } else {
                total = HandCardDamageBonus.bonusOf(st, seatId, dc.getSourceCard());
            }
            return total;
        }
    }

    static final class QuZhouSkill extends BaseGeneralSkill {
        QuZhouSkill() {
            super(B20SkillIds.QU_ZHOU, "趋舟", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            String purpose = ctx.getPurpose();
            boolean keyOk = B20SkillIds.QU_ZHOU_ACTION.equals(purpose) || "quZhou".equals(purpose);
            return isOwnerPlayStage(ctx, owner) && keyOk
                    && canActivateQuZhou(ctx.getEngine(), owner);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = ownerOf(ctx);
            // 先置每回合限 1 次标记（进 globalMarks 与 stateTrace，回合末由引擎 tm: 前缀自动清理）
            st.setGlobalMark(quZhouTurnKey(owner.getSeatId()), 1);
            int maxCount = st.getAliveCount();
            DeckTopRevealLimit session = new DeckTopRevealLimit(owner.getSeatId(), maxCount);
            List<Card> batch = new ArrayList<>();
            String outcome = "DONE";
            while (!session.hasReachedLimit()) {
                Card top = session.revealOne(e);
                if (top == null) {
                    e.giveRevealedToHand(owner, batch);
                    batch.clear();
                    session.finish("DECK_EMPTY_GAIN");
                    outcome = "DECK_EMPTY_GAIN";
                    break;
                }
                batch.add(top);
                if (top.isSha()) {
                    List<Integer> legal = e.legalTargetsForExternalCard(owner, top);
                    if (!legal.isEmpty()) {
                        List<Player> candPlayers = new ArrayList<>();
                        for (Integer sid : legal) {
                            Player t = st.getSeatById(sid);
                            if (t != null) {
                                candPlayers.add(t);
                            }
                        }
                        List<Integer> picked = ShenSkillSupport.chooseSeats(
                                e, owner.getSeatId(), "sn_seat:quzhou_sha", candPlayers, 1, 1);
                        List<Integer> targets = picked.isEmpty() ? List.of(legal.get(0)) : picked;
                        if (e.playExternalCard(owner, top, targets, "quzhou")) {
                            batch.remove(top);
                            for (Card other : batch) {
                                e.discardCardDirect(other, "quzhou_fire");
                            }
                            batch.clear();
                            session.finish("SHA_USED");
                            outcome = "SHA_USED";
                            break;
                        }
                    }
                    // 无合法杀目标（射程/杀次数等）兜底：本批亮出牌收入手牌，不抛异常不丢牌
                    e.giveRevealedToHand(owner, batch);
                    batch.clear();
                    session.finish("SHA_NO_TARGET_GAIN");
                    outcome = "SHA_NO_TARGET_GAIN";
                    break;
                }
                if (session.hasReachedLimit()) {
                    // 客户端 QuZhou.lua:44-48 非杀亮牌数达到存活人数自动获得全部
                    e.giveRevealedToHand(owner, batch);
                    batch.clear();
                    session.finish("LIMIT_GAIN_ALL");
                    outcome = "LIMIT_GAIN_ALL";
                    break;
                }
                String choice = ShenSkillSupport.option(e, owner.getSeatId(), "b20_quzhou_opt",
                        List.of("gain", "reveal"), top);
                if ("reveal".equals(choice)) {
                    continue;
                }
                e.giveRevealedToHand(owner, batch);
                batch.clear();
                session.finish("OPT_GAIN");
                outcome = "OPT_GAIN";
                break;
            }
            if (!batch.isEmpty()) {
                e.giveRevealedToHand(owner, batch);
                batch.clear();
            }
            st.setGlobalMark("tm:b20qzLastCnt:" + owner.getSeatId(), session.revealCount());
            ctx.put("quZhouOutcome", outcome);
            ctx.setFlag("handled", true);
        }
    }
}
