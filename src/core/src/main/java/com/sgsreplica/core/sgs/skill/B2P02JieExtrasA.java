package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** B2 第 2 包扩展 A（901~907 及部分基础技能）：1401 当先、1402 伏枥、1403 精策、1404 奔袭、1405 邀名、1406 镇军、1407 胆守、1408 陷阵、1461 禁酒。 */
public final class B2P02JieExtrasA {
    private B2P02JieExtrasA() {
    }

    /** 1401 当先：锁定技，回合开始执行额外出牌阶段；此阶段开始时失去 1 体力并从弃牌堆拿 1 杀（伏枥后可选）。 */
    public static final class DangXianSkill extends BaseGeneralSkill {
        public DangXianSkill() {
            super(1401, "当先", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getState().getCurrentPlayer() != null
                    && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2DxDone:" + owner.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            ctx.getState().setGlobalMark("tm:b2DxDone:" + owner.getSeatId(), 1);
            boolean modified = ctx.getState().getGlobalMark("lim:1402:" + owner.getSeatId()) > 0;
            boolean doLose = true;
            if (modified) {
                doLose = B2P02Support.confirm(e, owner, owner, "b2_dangxian_cost_opt",
                        owner.getHand().isEmpty() ? null : owner.getHand().get(0));
            }
            if (doLose) {
                e.loseHp(owner, 1, "dangxian_cost");
                if (!owner.isDead()) {
                    B2P02Support.takeFromDiscard(e, owner, Card::isSha, "dangxian_sha");
                }
            }
            if (!owner.isDead()) {
                e.runExtraPlayPhase(owner, "dangxian");
            }
        }
    }

    /** 1402 伏枥：限定技，濒死时可回复至 X 体力且摸至 X 手牌（X 为存活全场势力数），当先失体改可选，X>=3 翻面。 */
    public static final class FuLiSkill extends BaseGeneralSkill {
        public FuLiSkill() {
            super(1402, "伏枥", EnumSet.of(SkillTag.LIMITED, SkillTag.TRIGGERED), 20, TriggerTiming.DYING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return ctx.getTiming() == TriggerTiming.DYING && owner != null && !owner.isDead()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && owner.getHp() <= 0
                    && ctx.getState().getGlobalMark("lim:1402:" + owner.getSeatId()) == 0
                    && (ctx.getSkillState() == null || !ctx.getSkillState().isLimitedUsed());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askConfirm(ctx, "b2_fuli", owner, null)) {
                return;
            }
            Set<Integer> countries = new HashSet<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead()) {
                    countries.add(p.getCountry());
                }
            }
            int x = Math.max(1, countries.size());
            ctx.getState().setGlobalMark("lim:1402:" + owner.getSeatId(), 1);
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setLimitedUsed(true);
            }
            if (owner.getHp() < x) {
                e.recoverHp(owner, owner, x - owner.getHp(), "fuli");
            }
            if (owner.getHp() <= 0) {
                owner.setHp(Math.min(x, owner.getMaxHp()));
            }
            if (owner.getHand().size() < x) {
                e.drawCards(owner, x - owner.getHand().size());
            }
            if (x >= 3) {
                e.flipPlayer(owner, "fuli");
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 1403 精策：结束阶段（弃牌后）若本回合使用牌数>=体力值可额外出摸牌或出牌阶段；花色数也达标则两项都执行。 */
    public static final class JingCeSkill extends BaseGeneralSkill {
        public JingCeSkill() {
            super(1403, "精策", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                return aliveOwner(ctx) && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getCard() != null;
            }
            return aliveOwner(ctx) && ctx.getPhase() == Phase.END && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getState().getGlobalMark("tm:b2JcDone:" + owner.getSeatId()) == 0
                    && owner.getTurnUsedCardCount() >= Math.max(1, owner.getHp());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_USE_DECLARED) {
                ctx.getState().setGlobalMark("tm:b2JcSuit:" + owner.getSeatId() + ":"
                        + ctx.getCard().getEffectiveSuit().ordinal(), 1);
                return;
            }
            ctx.getState().setGlobalMark("tm:b2JcDone:" + owner.getSeatId(), 1);
            String prefix = "tm:b2JcSuit:" + owner.getSeatId() + ":";
            int suits = 0;
            for (var entry : ctx.getState().getGlobalMarks().entrySet()) {
                if (entry.getKey().startsWith(prefix) && entry.getValue() != null && entry.getValue() > 0) {
                    suits++;
                }
            }
            if (suits >= Math.max(1, owner.getHp())) {
                e.runExtraDrawPhase(owner, "jingce");
                e.runExtraPlayPhase(owner, "jingce");
            } else {
                String c = B2P02Support.opt(e, owner.getSeatId(), "jingce_mode",
                        List.of("draw", "play", "cancel"), owner.getHand().isEmpty() ? null : owner.getHand().get(0));
                if ("draw".equals(c)) {
                    e.runExtraDrawPhase(owner, "jingce");
                } else if ("play".equals(c)) {
                    e.runExtraPlayPhase(owner, "jingce");
                }
            }
        }
    }

    /** 1404 奔袭：回合内每用牌距离累计-1；与所有其他角色距离均为 1 时单目标杀/普通锦囊可至多选两项强化。 */
    public static final class BenXiSkill extends BaseGeneralSkill {
        public BenXiSkill() {
            super(1404, "奔袭", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_USE_DECLARED, TriggerTiming.DISTANCE_CALC,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.DAMAGE_AFTER);
        }

        private boolean allOthersDistOne(GameEngine e, Player owner) {
            boolean any = false;
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId()) {
                    any = true;
                    int d = DistanceRules.seatDistance(e.getState(), owner, p, true, false, 0, 0).dis();
                    if (d != 1) {
                        return false;
                    }
                }
            }
            return any;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                return st.getCurrentPlayer() != null && st.getCurrentPlayer().getSeatId() == owner.getSeatId()
                        && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && st.getGlobalMark("tm:bxDis:" + owner.getSeatId()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                return ctx.getCard() != null
                        && st.getGlobalMark("tm:b2BxArmor:" + ctx.getCard().getUid()) > 0;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSource() != null
                        && d.getSource().getSeatId() == owner.getSeatId() && d.getSourceCard() != null
                        && st.getGlobalMark("tm:b2BxDraw:" + d.getSourceCard().getUid()) > 0;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && st.getCurrentPlayer() != null && st.getCurrentPlayer().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.DISTANCE_CALC) {
                ctx.addNumeric("distance", -ctx.getState().getGlobalMark("tm:bxDis:" + owner.getSeatId()));
                return;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                ctx.setFlag("ignoreArmor", true);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                e.drawCards(owner, 1);
                return;
            }
            if (stCurrentOwnerIsTurn(ctx.getState(), owner)) {
                YinLeiSupport.addTurnMark(ctx.getState(), "bxDis:" + owner.getSeatId(), 1);
            }
            boolean singleShaOrTrick = (ctx.getCard().isSha()
                    || (ctx.getCard().isTrick() && !ctx.getCard().isDelayedTrick()))
                    && ctx.getTargetSeatIds().size() == 1;
            if (!singleShaOrTrick || !allOthersDistOne(e, owner)) {
                return;
            }
            List<String> remain = new ArrayList<>(List.of("addTarget", "ignoreArmor", "noOffset", "drawDmg"));
            Set<String> picked = new java.util.LinkedHashSet<>();
            for (int step = 0; step < 2 && !remain.isEmpty(); step++) {
                List<String> menu = new ArrayList<>(remain);
                menu.add("stop");
                String choice = B2P02Support.opt(e, owner.getSeatId(), "benxi_pick_" + step, menu,
                        ctx.getCard());
                if ("stop".equals(choice) || !remain.contains(choice)) {
                    break;
                }
                remain.remove(choice);
                picked.add(choice);
            }
            if (picked.contains("addTarget")) {
                List<Integer> curTargets = new ArrayList<>(ctx.getTargetSeatIds());
                List<Player> extraCand = new ArrayList<>();
                for (Player p : e.getState().getSeats()) {
                    if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !curTargets.contains(p.getSeatId())
                            && !e.isTargetProhibited(owner, p, ctx.getCard(), true)
                            && (!ctx.getCard().isSha()
                                || DistanceRules.isInAttackRange(ctx.getState(), owner, p, true))) {
                        extraCand.add(p);
                    }
                }
                if (!extraCand.isEmpty()) {
                    List<Integer> add = B2P02Support.chooseSeatsB2(e, owner.getSeatId(),
                            "b2_benxi_add_target", extraCand, 1, 1, true);
                    if (!add.isEmpty()) {
                        curTargets.add(add.get(0));
                        ctx.put("b2TargetSeatOverride", curTargets);
                    }
                }
            }
            if (picked.contains("ignoreArmor")) {
                ctx.getState().setGlobalMark("tm:b2BxArmor:" + ctx.getCard().getUid(), 1);
            }
            if (picked.contains("noOffset")) {
                YinLeiSupport.markResponseForbidden(ctx.getState(), ctx.getCard());
            }
            if (picked.contains("drawDmg")) {
                ctx.getState().setGlobalMark("tm:b2BxDraw:" + ctx.getCard().getUid(), 1);
            }
        }

        private boolean stCurrentOwnerIsTurn(GameState st, Player owner) {
            return st.getCurrentPlayer() != null && st.getCurrentPlayer().getSeatId() == owner.getSeatId();
        }
    }

    /** 1405 邀名：每回合每项限一次，造成或受到伤害后可弃他手牌/令他人摸 1/令一名角色弃至多 2 摸等量。 */
    public static final class YaoMingSkill extends BaseGeneralSkill {
        public YaoMingSkill() {
            super(1405, "邀名", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        private List<String> availOpts(GameEngine e, Player owner) {
            List<String> opts = new ArrayList<>();
            GameState st = e.getState();
            boolean otherHand = false;
            boolean other = false;
            for (Player p : st.getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId()) {
                    other = true;
                    if (!p.getHand().isEmpty()) {
                        otherHand = true;
                    }
                }
            }
            if (otherHand && st.getGlobalMark("tm:b2YmOpt:" + owner.getSeatId() + ":1") == 0) {
                opts.add("opt1");
            }
            if (other && st.getGlobalMark("tm:b2YmOpt:" + owner.getSeatId() + ":2") == 0) {
                opts.add("opt2");
            }
            if (st.getGlobalMark("tm:b2YmOpt:" + owner.getSeatId() + ":3") == 0) {
                opts.add("opt3");
            }
            return opts;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            DamageContext d = ctx.getDamage();
            return aliveOwner(ctx) && owner.getHp() > 0 && d != null
                    && ((d.getSource() != null && d.getSource().getSeatId() == owner.getSeatId())
                        || (d.getVictim() != null && d.getVictim().getSeatId() == owner.getSeatId()))
                    && !availOpts(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<String> opts = availOpts(e, owner);
            if (opts.isEmpty()) {
                return;
            }
            String choice = opts.size() == 1 ? opts.get(0)
                    : B2P02Support.opt(e, owner.getSeatId(), "yaoming_opt", opts, ctx.getCard());
            int optIdx = "opt1".equals(choice) ? 1 : ("opt2".equals(choice) ? 2 : 3);
            ctx.getState().setGlobalMark("tm:b2YmOpt:" + owner.getSeatId() + ":" + optIdx, 1);
            if (optIdx == 1) {
                List<Player> pool = new ArrayList<>();
                for (Player p : e.getState().getSeats()) {
                    if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !p.getHand().isEmpty()) {
                        pool.add(p);
                    }
                }
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_ym1_target", pool, 1, 1,
                        true);
                Player t = seats.isEmpty() ? pool.get(0) : e.getState().getSeatById(seats.get(0));
                List<Card> c = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_ym1_drop",
                        List.copyOf(t.getHand()), 1, 1);
                for (Card card : c) {
                    e.discardPlayerCardBy(owner, t, card, "yaoming_opt1");
                }
            } else if (optIdx == 2) {
                List<Player> pool = B2P02WuSkills.otherAlive(e.getState(), owner);
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_ym2_target", pool, 1, 1,
                        false);
                Player t = seats.isEmpty() ? pool.get(0) : e.getState().getSeatById(seats.get(0));
                e.drawCards(t, 1);
            } else {
                List<Player> pool = new ArrayList<>();
                for (Player p : e.getState().getSeats()) {
                    if (!p.isDead()) {
                        pool.add(p);
                    }
                }
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_ym3_target", pool, 1, 1,
                        true);
                Player t = seats.isEmpty() ? owner : e.getState().getSeatById(seats.get(0));
                List<Card> drop = B2P02Support.chooseAnyCards(e, t.getSeatId(), "b2_ym3_self_drop",
                        e.cardsInHandAndEquip(t), 0, 2);
                int n = 0;
                for (Card c : drop) {
                    if (e.discardPlayerCard(t, c, "yaoming_opt3")) {
                        n++;
                    }
                }
                if (n > 0) {
                    e.drawCards(t, n);
                }
            }
        }
    }

    /** 1406 镇军：准备或结束阶段可弃一名角色 X 张牌（X=手牌-体力至少 1），无装备牌则选自己弃 1 或其摸等量。 */
    public static final class ZhenJunSkill extends BaseGeneralSkill {
        public ZhenJunSkill() {
            super(1406, "镇军", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.PHASE_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && (ctx.getPhase() == Phase.PREPARE || ctx.getPhase() == Phase.END)
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && !eCards(ctx.getEngine(), owner).isEmpty();
        }

        private List<Player> eCards(GameEngine e, Player owner) {
            List<Player> alive = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && !e.cardsInHandAndEquip(p).isEmpty()) {
                    alive.add(p);
                }
            }
            return alive;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Player> pool = eCards(e, owner);
            if (pool.isEmpty() || !askConfirm(ctx, "b2_zhenjun", owner, anchorCard(ctx, owner))) {
                return;
            }
            List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_zhenjun_target", pool, 1, 1,
                    true);
            Player t = seats.isEmpty() ? pool.get(0) : e.getState().getSeatById(seats.get(0));
            int x = Math.max(1, t.getHand().size() - t.getHp());
            List<Card> all = e.cardsInHandAndEquip(t);
            int n = Math.min(x, all.size());
            List<Card> drop = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_zhenjun_drop", all, n, n);
            int cnt = 0;
            boolean anyEquip = false;
            for (Card c : drop) {
                if (c.equipSlotOrNull() != null) {
                    anyEquip = true;
                }
                if (e.discardPlayerCardBy(owner, t, c, "zhenjun")) {
                    cnt++;
                }
            }
            if (!anyEquip && cnt > 0 && !owner.isDead()) {
                String mode = B2P02Support.opt(e, owner.getSeatId(), "zhenjun_follow",
                        List.of("self_discard", "target_draw"), anchorCard(ctx, owner));
                if ("target_draw".equals(mode)) {
                    e.drawCards(t, cnt);
                } else if (!e.cardsInHandAndEquip(owner).isEmpty()) {
                    List<Card> selfDrop = B2P02Support.chooseAnyCards(e, owner.getSeatId(),
                            "b2_zhenjun_self_drop", e.cardsInHandAndEquip(owner), 1, 1);
                    for (Card c : selfDrop) {
                        e.discardPlayerCard(owner, c, "zhenjun_self_drop");
                    }
                }
            }
        }
    }

    /** 1407 胆守：每回合限一次成为非装备牌目标时可摸 X（X 为本回合成为非装备牌目标次数）；当前回合角色结束阶段未以此法摸牌可弃等量牌打 1 伤。 */
    public static final class DanShouSkill extends BaseGeneralSkill {
        public DanShouSkill() {
            super(1407, "胆守", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.PHASE_START);
        }

        private boolean nonEquipTargetCard(Card c) {
            return c != null && (c.isSha() || c.isShan() || c.isTao() || c.isJiu() || c.isTrick());
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null || owner.isDead()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                return ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                        && nonEquipTargetCard(ctx.getCard());
            }
            Player cur = ctx.getState().getCurrentPlayer();
            return ctx.getPhase() == Phase.END && cur != null
                    && ctx.getState().getGlobalMark("tm:b2DsDrew:" + owner.getSeatId()) == 0
                    && ctx.getState().getGlobalMark("tm:b2DsStrike:" + owner.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                int cnt = ctx.getState().addGlobalMark("tm:b2DsCnt:" + owner.getSeatId(), 1);
                if (ctx.getState().getGlobalMark("tm:b2DsDrew:" + owner.getSeatId()) == 0
                        && askConfirm(ctx, "b2_danshou_draw", owner, ctx.getCard())) {
                    e.drawCards(owner, cnt);
                    ctx.getState().setGlobalMark("tm:b2DsDrew:" + owner.getSeatId(), 1);
                }
                return;
            }
            Player cur = ctx.getState().getCurrentPlayer();
            if (cur == null || cur.isDead()) {
                return;
            }
            ctx.getState().setGlobalMark("tm:b2DsStrike:" + owner.getSeatId(), 1);
            int n = cur.getHand().size();
            List<Card> pool = e.cardsInHandAndEquip(owner);
            if (pool.size() < n) {
                return;
            }
            if (!askConfirm(ctx, "b2_danshou_strike", cur, ctx.getCard())) {
                return;
            }
            List<Card> drop = n == 0 ? List.of()
                    : B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_danshou_drop", pool, n, n);
            int paid = 0;
            for (Card c : drop) {
                if (e.discardPlayerCard(owner, c, "danshou_pay")) {
                    paid++;
                }
            }
            if (paid >= n && !cur.isDead()) {
                e.dealDamage(cur, owner, 1);
            }
        }
    }

    /** 1408 陷阵：每回合限一次拼点，赢则本回合对其无视防具/距离次数无限/牌名各一次伤害+1；没赢本回合不能用杀且杀不计手牌上限。 */
    public static final class XianZhenSkill extends BaseGeneralSkill {
        public XianZhenSkill() {
            super(1408, "陷阵", EnumSet.of(SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_TARGET_SELECTED,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.B2_HAND_LIMIT_COUNT);
        }

        private List<Player> pindianTargets(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !p.getHand().isEmpty()
                        && !e.getSkillEngine().isPindianTargetProhibited(p)) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (owner == null) {
                return false;
            }
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                int t = st.getGlobalMark("tm:b2XzTarget:" + owner.getSeatId());
                return t > 0 && ctx.getTarget() != null && ctx.getTarget().getSeatId() == t;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                if (d == null || d.getSource() == null || d.getVictim() == null || d.getSourceCard() == null) {
                    return false;
                }
                int t = st.getGlobalMark("tm:b2XzTarget:" + owner.getSeatId());
                return t > 0 && d.getSource().getSeatId() == owner.getSeatId()
                        && d.getVictim().getSeatId() == t
                        && st.getGlobalMark("tm:b2XzDmg:" + owner.getSeatId() + ":"
                                + d.getSourceCard().getName()) == 0;
            }
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                return st.getGlobalMark("tm:b2XzNoShaHl:" + owner.getSeatId()) > 0
                        && owner.getHand().stream().anyMatch(Card::isSha);
            }
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_xianzhen".equals(ctx.getPurpose())
                    && st.getGlobalMark("as:" + owner.getSeatId() + ":1408") == 0
                    && !owner.getHand().isEmpty() && !pindianTargets(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            if (ctx.getTiming() == TriggerTiming.CARD_TARGET_SELECTED) {
                ctx.setFlag("ignoreArmor", true);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getState().setGlobalMark("tm:b2XzDmg:" + owner.getSeatId() + ":"
                        + ctx.getDamage().getSourceCard().getName(), 1);
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                return;
            }
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                int shaCnt = 0;
                for (Card c : owner.getHand()) {
                    if (c.isSha()) {
                        shaCnt++;
                    }
                }
                ctx.addNumeric("countedHand", -shaCnt);
                return;
            }
            List<Player> pool = pindianTargets(e, owner);
            Player target = B2P02ShuSkills.pickTargetFromContext(ctx, pool);
            if (target == null) {
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_xz_target",
                        pool, 1, 1, true);
                target = seats.isEmpty() ? pool.get(0) : e.getState().getSeatById(seats.get(0));
            }
            if (!YinLeiSupport.tryActiveOnce(st, owner.getSeatId(), 1408)) {
                return;
            }
            GameEngine.PindianOutcome r = e.runPindian(owner, target, "xianzhen");
            ctx.setFlag("handled", true);
            if (r.winnerSeatId() == owner.getSeatId()) {
                st.setGlobalMark("tm:b2XzTarget:" + owner.getSeatId(), target.getSeatId());
                YinLeiSupport.markTargetUnlimited(st, owner.getSeatId(), target.getSeatId());
            } else {
                st.setGlobalMark("tm:b2NoShaUse:" + owner.getSeatId(), 1);
                st.setGlobalMark("tm:b2XzNoShaHl:" + owner.getSeatId(), 1);
            }
        }
    }

    /** 1461 禁酒：锁定技，手牌酒当点数为 K(13) 的杀；你的回合内其他角色不能使用酒。 */
    public static final class JinJiuSkill extends BaseGeneralSkill {
        public JinJiuSkill() {
            super(1461, "禁酒", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_CONVERT, TriggerTiming.B2_PINDIAN_REVEAL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.B2_PINDIAN_REVEAL) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getCard() != null && ctx.getCard().getOriginalSpellId() == Card.SPELL_JIU
                        && "b2_jinjjiu".equals(ctx.getCard().getConvertSkill());
            }
            if (ctx.getNumeric("convertSpellId", -1) != Card.SPELL_SHA) {
                return false;
            }
            for (Card c : owner.getHand()) {
                if (c.isJiu() && !c.hasConvertView()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.B2_PINDIAN_REVEAL) {
                ctx.setNumeric("initiatorPoint", 13);
                return;
            }
            ConversionRule rule = new ConversionRule(1461, "b2_jinjjiu", ctx.getOwnerSeatId(),
                    Card.SPELL_SHA, "杀", "normal", false, null, null, 1)
                    .withCardPredicate(Card::isJiu);
            addConversionRule(ctx, rule);
        }
    }
}
