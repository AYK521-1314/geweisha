package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** B2-P07 收尾（cid 430/431/1994，4 新工厂）实现，全部经 SkillEngine 钩子与 stateTrace 可观测标记。 */
public final class B2P07SkillsD {
    private B2P07SkillsD() {
    }

    /** 271 机巧：出牌阶段开始时弃任意张装备牌，亮出牌堆顶两倍数量的牌，获得其中锦囊牌。 */
    public static final class JiQiaoSkill extends BaseGeneralSkill {
        public JiQiaoSkill() {
            super(271, "机巧", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && ctx.getPhase() == Phase.PLAY
                    && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && B2P07Support.firstEquip(o) != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            if (!B2P07Support.confirm(e, o, o, "b2p7_jiqiao", B2P07Support.anchor(ctx, o))) {
                return;
            }
            List<Card> equips = new ArrayList<>();
            for (EquipSlot slot : EquipSlot.values()) {
                if (o.getEquipment(slot).isPresent()) {
                    equips.add(o.getEquipment(slot).get().getCard());
                }
            }
            List<Card> pick = B2P07Support.chooseAny(e, o.getSeatId(), "b2p7_jiqiao_cost",
                    equips, 0, equips.size());
            int n = 0;
            for (Card c : pick) {
                if (B2P07Support.discardAny(e, o, c, "jiqiao7_drop")) {
                    n++;
                }
            }
            if (n <= 0) {
                return;
            }
            st.setGlobalMark(B2P07Support.key(271) + "done:" + o.getSeatId(), 1);
            List<Card> revealed = e.revealFromDrawPile(Math.min(n * 2, st.getDrawPile().size()));
            int gained = 0;
            for (Card c : revealed) {
                if (!B2P07Support.isBasic(c) && !B2P07Support.isEquip(c)) {
                    o.getHand().add(c);
                    gained++;
                } else {
                    st.getDiscardPile().add(c);
                }
            }
            if (gained > 0) {
                e.getSkillEngine().notifyCardGained(o,
                        revealed.stream().filter(c -> !B2P07Support.isBasic(c) && !B2P07Support.isEquip(c)).toList(),
                        "jiqiao7_gain");
            }
            B2P07Support.addMark(st, B2P07Support.key(271) + "gain", gained);
        }
    }

    /** 272 玲珑：锁定技，无防具视为八卦阵、无坐骑手牌上限+1、无宝物视为拥有奇才。 */
    public static final class LingLongSkill extends BaseGeneralSkill {
        public LingLongSkill() {
            super(272, "玲珑", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.PHASE_START, TriggerTiming.B2_HAND_LIMIT_COUNT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return B2P07Support.aliveOwner(ctx);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            GameState st = ctx.getState();
            String k = B2P07Support.key(272) + "active:" + o.getSeatId();
            if (ctx.getTiming() == TriggerTiming.GAME_START || ctx.getTiming() == TriggerTiming.PHASE_START) {
                boolean noArmor = o.getEquipment(EquipSlot.ARMOR).isEmpty();
                boolean noMount = o.getEquipment(EquipSlot.HORSE_MINUS).isEmpty()
                        && o.getEquipment(EquipSlot.HORSE_PLUS).isEmpty();
                boolean noTreasure = o.getEquipment(EquipSlot.TREASURE).isEmpty();
                st.setGlobalMark(k, (noArmor ? 1 : 0) + (noMount ? 2 : 0) + (noTreasure ? 4 : 0));
                B2P07Support.addMark(st, B2P07Support.key(272) + "sync", 1);
                return;
            }
            if ((st.getGlobalMark(k) & 2) != 0) {
                ctx.addNumeric("countedHand", 1);
            }
        }
    }

    /** 811 击虚：出牌阶段限一次，令体力值相同的角色猜手牌有无杀，依结果加目标/弃牌并摸猜错数。 */
    public static final class JiXuSkill extends BaseGeneralSkill {
        public JiXuSkill() {
            super(811, "击虚", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_jixu7".equals(ctx.getPurpose())
                    && B2P07Support.tryOncePerTurn(ctx.getState(), o, 811)
                    && !B2P07Support.others(ctx.getState(), o, false).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Player> cands = new ArrayList<>();
            for (Player p : B2P07Support.others(st, o, false)) {
                if (p.getHp() == o.getHp()) {
                    cands.add(p);
                }
            }
            if (cands.isEmpty()) {
                return;
            }
            boolean hasSha = B2P07Support.findHand(o, Card::isSha) != null;
            Map<Integer, Boolean> guesses = new HashMap<>();
            int wrong = 0;
            for (Player p : cands) {
                String pick = B2P07Support.opt(e, p.getSeatId(), "jixu7_guess", List.of("yes", "no"),
                        B2P07Support.anchor(ctx, o));
                boolean guessYes = "yes".equals(pick);
                guesses.put(p.getSeatId(), guessYes);
                if (guessYes != hasSha) {
                    wrong++;
                }
            }
            B2P07Support.addMark(st, B2P07Support.key(811) + "guesses", guesses.size());
            if (hasSha) {
                List<Integer> noSeats = new ArrayList<>();
                for (Map.Entry<Integer, Boolean> en : guesses.entrySet()) {
                    if (!en.getValue()) {
                        noSeats.add(en.getKey());
                    }
                }
                st.setGlobalMark(B2P07Support.key(811) + "extraTargets:" + o.getSeatId(), noSeats.size());
                B2P07Support.addMark(st, B2P07Support.key(811) + "hasSha", 1);
            } else {
                int n = 0;
                for (Map.Entry<Integer, Boolean> en : guesses.entrySet()) {
                    if (en.getValue()) {
                        Player p = st.getSeatById(en.getKey());
                        if (p != null && !p.isDead() && !p.getHand().isEmpty()
                                && B2P07Support.discard(e, p, p.getHand().get(0), "jixu7_drop")) {
                            n++;
                        }
                    }
                }
                B2P07Support.addMark(st, B2P07Support.key(811) + "drop", n);
            }
            if (wrong > 0) {
                e.drawCards(o, wrong);
                B2P07Support.addMark(st, B2P07Support.key(811) + "draw", wrong);
            } else {
                B2P07Support.addMark(st, B2P07Support.key(811) + "endPlay", 1);
            }
        }
    }

    /** 2536 定叛（cid 1994 变体）：出牌阶段限X次，X为场上存活角色最多阵营的角色数。 */
    public static final class DingPan1994Skill extends BaseGeneralSkill {
        public DingPan1994Skill() {
            super(2536, "定叛", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player o = ownerOf(ctx);
            return B2P07Support.aliveOwner(ctx) && B2P07Support.ownTurn(ctx, o, Phase.PLAY)
                    && "sn_b2p2_dingpan1994".equals(ctx.getPurpose())
                    && B2P07Support.mark(ctx.getState(), B2P07Support.key(2536) + "use:" + o.getSeatId())
                    < maxCountryCount(ctx.getState())
                    && !B2P07SkillsA.DingPanSkill.equippedOthers(ctx.getState(), o).isEmpty();
        }

        static int maxCountryCount(GameState st) {
            Map<Integer, Integer> counts = new HashMap<>();
            int max = 1;
            for (Player p : B2P07Support.aliveAll(st)) {
                int n = counts.merge(p.getCountry(), 1, Integer::sum);
                max = Math.max(max, n);
            }
            return max;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("handled", true);
            Player o = ownerOf(ctx);
            GameEngine e = B2P07Support.e(ctx);
            GameState st = ctx.getState();
            List<Player> cands = B2P07SkillsA.DingPanSkill.equippedOthers(st, o);
            if (cands.isEmpty()) {
                return;
            }
            Player t = B2P07Support.targetOrChoose(ctx, cands, "b2p7_dingpan1994_target", true);
            if (t == null) {
                return;
            }
            B2P07Support.addMark(st, B2P07Support.key(2536) + "use:" + o.getSeatId(), 1);
            e.drawCards(t, 1);
            String pick = B2P07Support.opt(e, o.getSeatId(), "dingpan1994_opt", List.of("discard", "take"),
                    B2P07Support.anchor(ctx, o));
            Card eq = B2P07Support.firstEquip(t);
            if (eq == null) {
                return;
            }
            if ("take".equals(pick)) {
                int n = 0;
                for (EquipSlot slot : EquipSlot.values()) {
                    if (t.getEquipment(slot).isPresent()
                            && B2P07Support.gainFrom(e, o, t, t.getEquipment(slot).get().getCard(),
                            "dingpan1994_take")) {
                        n++;
                    }
                }
                B2P07Support.addMark(st, B2P07Support.key(2536) + "taken", n);
                if (n > 0) {
                    e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE,
                            new SkillContext(e, TriggerTiming.DAMAGE_BEFORE).setActor(o).setTarget(t)
                                    .setDamage(new DamageContext(t, o, 1, "normal", eq)));
                }
            } else {
                B2P07Support.discardAny(e, t, eq, "dingpan1994_discard");
                B2P07Support.addMark(st, B2P07Support.key(2536) + "discard", 1);
            }
        }
    }
}
