package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.FengHuoHeroes;
import com.sgsreplica.core.sgs.ai.LinShanHeroes;
import com.sgsreplica.core.sgs.ai.StandardHeroes;
import com.sgsreplica.core.sgs.ai.YinLeiHeroes;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.rule.DistanceRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** B1-3b 第二组神武技能：217 神邓艾、218 神典韦、219 神许褚及派生 336 摧心。 */
final class ShenFourTwoSkills {
    private ShenFourTwoSkills() {
    }

    /** 333 拓域：三副区域（1 丰田、2 清渠、3 峻山）开发与手牌分配效果。 */
    static final class TuoYuSkill extends AbstractShenSkill {
        TuoYuSkill() {
            super(ShenFourSkillIds.TUO_YU, "拓域", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.PHASE_END, TriggerTiming.CARD_LIMIT,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.RECOVER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case PHASE_START, PHASE_END -> {
                    return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.PLAY
                            && ShenFourSupport.unlockedSubRegionCount(ctx.getState(), owner.getSeatId()) > 0;
                }
                case CARD_LIMIT -> {
                    return ctx.getCard() != null && "hand_limit".equals(ctx.getPurpose()) == false
                            && cardSubRegion(ctx.getState(), owner.getSeatId(), ctx.getCard()) == 2;
                }
                case DAMAGE_BEFORE -> {
                    return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                            && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                            && (ctx.getDamage().getSourceCard() == null
                            || cardSubRegion(ctx.getState(), owner.getSeatId(),
                            ctx.getDamage().getSourceCard()) == 1);
                }
                case RECOVER -> {
                    return ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                            && hasSubRegionCard(owner, ctx.getState(), 1);
                }
                default -> {
                    return false;
                }
            }
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            switch (ctx.getTiming()) {
                case PHASE_START, PHASE_END ->
                        ShenFourSupport.assignTuoyuCards(ctx.getState(), owner);
                case CARD_LIMIT -> {
                    ctx.setFlag("unlimitedSha", true);
                    ctx.setFlag("shaDistanceUnlimited", true);
                    ctx.setFlag("unlimitedTrickDistance", true);
                }
                case DAMAGE_BEFORE -> ctx.getDamage().addAmount(1);
                case RECOVER -> ctx.addNumeric("amount", 1);
                default -> {
                }
            }
        }

        private static int cardSubRegion(GameState st, int seat, Card c) {
            return st.getGlobalMark("tySub:" + seat + ":" + c.getUid());
        }

        static boolean hasSubRegionCard(Player owner, GameState st, int idx) {
            for (Card c : owner.getHand()) {
                if (cardSubRegion(st, owner.getSeatId(), c) == idx) {
                    return true;
                }
            }
            return false;
        }
    }

    /** 334 险进：造成或受到 2 次伤害后开发一个副区域并摸 x（手牌全场最多改摸 1）。 */
    static final class XianJinSkill extends AbstractShenSkill {
        XianJinSkill() {
            super(ShenFourSkillIds.XIAN_JIN, "险进", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && ctx.getDamage() != null
                    && ShenFourSupport.unlockedSubRegionCount(ctx.getState(), owner.getSeatId()) < 3
                    && ((ctx.getDamage().getSource() != null
                    && ctx.getDamage().getSource().getSeatId() == owner.getSeatId())
                    || (ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == owner.getSeatId()));
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameState st = ctx.getState();
            owner.addMark("xjAcc", 1);
            while (owner.getMark("xjAcc") >= 2
                    && ShenFourSupport.unlockedSubRegionCount(st, owner.getSeatId()) < 3) {
                owner.setMark("xjAcc", owner.getMark("xjAcc") - 2);
                for (int i = 1; i <= 3; i++) {
                    if (!ShenFourSupport.isSubRegionUnlocked(st, owner.getSeatId(), i)) {
                        st.setGlobalMark("tyU:" + owner.getSeatId() + ":" + i, 1);
                        break;
                    }
                }
                int x = ShenFourSupport.unlockedSubRegionCount(st, owner.getSeatId());
                int maxHand = 0;
                for (Player p : st.getSeats()) {
                    if (!p.isDead()) {
                        maxHand = Math.max(maxHand, p.getHand().size());
                    }
                }
                int draw = owner.getHand().size() >= maxHand ? 1 : x;
                ctx.getEngine().drawCards(owner, draw);
            }
            ShenFourSupport.assignTuoyuCards(st, owner);
        }
    }

    /** 335 奇径：觉醒技三副区域均开发后减 1 上限、获摧心、移座次并额外回合。 */
    static final class QiJingSkill extends AbstractShenSkill {
        QiJingSkill() {
            super(ShenFourSkillIds.QI_JING, "奇径", EnumSet.of(SkillTag.AWAKENING), 10,
                    TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && !awakened(ctx)
                    && ShenFourSupport.unlockedSubRegionCount(ctx.getState(), owner.getSeatId()) == 3;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine e = ctx.getEngine();
            markAwakened(ctx);
            e.modifyMaxHp(owner, -1, "qijing");
            e.getSkillEngine().grantGeneralSkill(owner.getSeatId(), ShenFourSkillIds.CUI_XIN_DERIVED);
            List<Player> others = othersAlive(ctx.getState(), owner);
            if (others.size() >= 2) {
                int anchorIdx = ctx.getState().getSeats().indexOf(others.get(0));
                ctx.getState().moveSeatAfter(owner.getSeatId(), others.get(0).getSeatId());
                e.scheduleExtraTurn(owner.getSeatId(), Math.max(0, anchorIdx));
            } else if (!others.isEmpty()) {
                ctx.getState().moveSeatAfter(owner.getSeatId(), others.get(0).getSeatId());
                e.scheduleExtraTurn(owner.getSeatId(), 0);
            }
            ShenSkillSupport.publishSkillEffect(e, owner.getSeatId(), "qijing_awaken", 336,
                    java.util.Map.of());
        }
    }

    /** 336 摧心（奇径派生）：对上家或下家使用牌结算后可视为对另一侧再次使用。 */
    static final class CuiXinSkill extends AbstractShenSkill {
        CuiXinSkill() {
            super(ShenFourSkillIds.CUI_XIN_DERIVED, "摧心", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_SETTLED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId() && ctx.getCard() != null
                    && ctx.getState().getGlobalMark("tm:cxBusy") == 0
                    && adjacentTarget(ctx, owner) != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            Player hit = adjacentTarget(ctx, owner);
            List<Player> alive = allAlive(ctx.getState());
            int idx = alive.indexOf(owner);
            if (hit == null || idx < 0 || !yes(ctx.getEngine(), ctx, "cuixin", hit, ctx.getCard())) {
                return;
            }
            Player otherNeighbor = alive.get((idx + (alive.indexOf(hit) > idx ? -1 : 1) + alive.size())
                    % alive.size());
            if (otherNeighbor == null || otherNeighbor.isDead()
                    || otherNeighbor.getSeatId() == owner.getSeatId()) {
                otherNeighbor = hit;
            }
            ctx.getState().setGlobalMark("tm:cxBusy", 1);
            try {
                if (ctx.getCard().isSha()) {
                    ctx.getEngine().playSkillVirtualSha(owner, otherNeighbor,
                            ctx.getCard().getNature(), "cuixin");
                } else {
                    ctx.getEngine().dealDamage(otherNeighbor, owner, 1, "normal", ctx.getCard());
                }
            } finally {
                ctx.getState().setGlobalMark("tm:cxBusy", 0);
            }
        }

        private static Player adjacentTarget(SkillContext ctx, Player owner) {
            List<Player> alive = allAlive(ctx.getState());
            int idx = alive.indexOf(owner);
            if (idx < 0 || alive.size() < 3) {
                return null;
            }
            Player prev = alive.get((idx - 1 + alive.size()) % alive.size());
            Player next = alive.get((idx + 1) % alive.size());
            if (ctx.getTarget() != null) {
                if (ctx.getTarget().getSeatId() == prev.getSeatId()) {
                    return prev;
                }
                if (ctx.getTarget().getSeatId() == next.getSeatId()) {
                    return next;
                }
            }
            for (Integer sid : ctx.getTargetSeatIds()) {
                if (sid != null && sid == prev.getSeatId()) {
                    return prev;
                }
                if (sid != null && sid == next.getSeatId()) {
                    return next;
                }
            }
            return null;
        }
    }

    /** 337 捐甲：开局废除防具栏并获得额外武器栏（以额外武器栏标记与 extraWeapons 承载）。 */
    static final class JuanJiaSkill extends AbstractShenSkill {
        JuanJiaSkill() {
            super(ShenFourSkillIds.JUAN_JIA, "捐甲", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.GAME_START, TriggerTiming.TURN_START);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && ctx.getState().getGlobalMark("jjDone:" + owner.getSeatId()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            ctx.getState().setGlobalMark("jjDone:" + owner.getSeatId(), 1);
            if (owner.getEquipment(EquipSlot.ARMOR).isPresent()) {
                ctx.getEngine().removeEquipment(owner, EquipSlot.ARMOR, "juanjia", EquipDest.DISCARD, null);
            }
            ctx.getEngine().abolishEquipSlot(owner, EquipSlot.ARMOR, "juanjia");
            ctx.getState().setGlobalMark("extraWpnSlot:" + owner.getSeatId(), 1);
        }
    }

    /** 338 挈挾 + 攻击范围修正：准备阶段看 5 武将牌选任意张作武器入额外武器栏。 */
    static final class QieXieSkill extends AbstractShenSkill {
        QieXieSkill() {
            super(ShenFourSkillIds.QIE_XIE, "挈挾", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.ATTACK_RANGE_CALC);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.ATTACK_RANGE_CALC) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && !owner.getExtraWeapons().isEmpty();
            }
            return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.PREPARE
                    && owner.getExtraWeapons().size() < 6;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.ATTACK_RANGE_CALC) {
                int sum = 0;
                for (Card w : owner.getExtraWeapons()) {
                    sum += ctx.getState().getGlobalMark("xwpR:" + owner.getSeatId() + ":" + w.getUid());
                }
                ctx.addNumeric("attackRange", sum);
                return;
            }
            GameEngine e = ctx.getEngine();
            List<Hero> pool = generalPool();
            List<Hero> chosenGenerals = new ArrayList<>();
            Set<Integer> usedIdx = new HashSet<>();
            for (int k = 0; k < 5 && k < pool.size(); k++) {
                int idx = Math.floorMod(e.nextRandomInt(pool.size()), pool.size());
                int guard = 0;
                while (usedIdx.contains(idx) && guard++ < 50) {
                    idx = (idx + 1) % pool.size();
                }
                usedIdx.add(idx);
                chosenGenerals.add(pool.get(idx));
            }
            List<Card> metas = new ArrayList<>();
            for (Hero h : chosenGenerals) {
                metas.add(e.newVirtualCardMeta(h.getHpLimit(), h.getName()));
            }
            List<Card> picked = cards(e, ctx, "qiexie_pick", metas, 1, Math.min(5, metas.size()));
            for (Card m : picked) {
                Hero h = chosenGenerals.get(metas.indexOf(m));
                if (h == null || owner.getExtraWeapons().size() >= 6) {
                    continue;
                }
                int skill = qualifyingWeaponSkill(h);
                e.equipExtraWeapon(owner, h.getName() + "武器", h.getHpLimit(), skill);
            }
            ShenSkillSupport.publishSkillEffect(e, owner.getSeatId(), "qiexie_pick_done",
                    chosenGenerals.size(), java.util.Map.of());
        }

        static List<Hero> generalPool() {
            List<Hero> all = new ArrayList<>();
            all.addAll(StandardHeroes.all());
            all.addAll(FengHuoHeroes.all());
            all.addAll(LinShanHeroes.all());
            all.addAll(YinLeiHeroes.all());
            return all;
        }

        static int qualifyingWeaponSkill(Hero h) {
            List<Integer> skills = new ArrayList<>(h.getSkillIds());
            for (Integer sid : skills) {
                if (sid == null || !GeneralSkillFactory.supports(sid)) {
                    continue;
                }
                Skill sk = GeneralSkillFactory.create(sid);
                if (sk != null && sk.tags().size() == 1 && sk.tags().contains(SkillTag.LOCKED)) {
                    return sid;
                }
            }
            for (Integer sid : skills) {
                if (sid != null && GeneralSkillFactory.supports(sid)) {
                    return sid;
                }
            }
            return 0;
        }
    }

    /** 339 摧決：每回合对每名角色限一次弃 1 牌对攻击范围内距离最远其他角色造成 1 点伤害。 */
    static final class CuiJueSkill extends AbstractShenSkill {
        CuiJueSkill() {
            super(ShenFourSkillIds.CUI_JUE, "摧決", EnumSet.of(SkillTag.TRIGGERED, SkillTag.ACTIVE), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerPlayStage(ctx, owner) && "sn_cuijue".equals(ctx.getPurpose())
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty()
                    && !farthestTargets(ctx.getEngine(), ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameEngine e = ctx.getEngine();
            List<Card> pool = owner.getHand().isEmpty()
                    ? e.cardsInHandAndEquip(owner) : owner.getHand();
            List<Card> cost = cards(e, ctx, "sn_cuijue_cost", pool, 1, 1);
            if (cost.isEmpty() || !e.discardPlayerCard(owner, cost.get(0), "cuijue")) {
                return;
            }
            List<Player> candidates = farthestTargets(e, ctx.getState(), owner);
            List<Integer> picked = seats(e, ctx, "sn_seat:cuijue", candidates, 1, 1);
            Player target = picked.isEmpty() ? candidates.get(0) : ctx.getState().getSeatById(picked.get(0));
            if (target != null && !target.isDead()) {
                e.dealDamage(target, owner, 1, "normal", null);
                ctx.getState().setGlobalMark("tm:cjDone:" + owner.getSeatId() + ":" + target.getSeatId(), 1);
            }
            ctx.setFlag("handled", true);
        }

        static List<Player> farthestTargets(GameEngine e, GameState st, Player owner) {
            List<Player> eligible = new ArrayList<>();
            int maxRange = baseAttackRange(owner);
            for (Card w : owner.getExtraWeapons()) {
                maxRange = Math.max(maxRange, st.getGlobalMark("xwpR:" + owner.getSeatId() + ":" + w.getUid()));
            }
            int bestDist = 0;
            for (Player p : othersAlive(st, owner)) {
                if (st.getGlobalMark("tm:cjDone:" + owner.getSeatId() + ":" + p.getSeatId()) > 0) {
                    continue;
                }
                int dis = DistanceRules.seatDistance(st, owner, p, true, false, 0, 0).dis();
                if (dis <= maxRange || DistanceRules.isInAttackRange(st, owner, p, true)) {
                    if (dis > bestDist) {
                        bestDist = dis;
                        eligible.clear();
                        eligible.add(p);
                    } else if (dis == bestDist) {
                        eligible.add(p);
                    }
                }
            }
            return eligible;
        }

        private static int baseAttackRange(Player owner) {
            return owner.getEquipment(EquipSlot.WEAPON)
                    .map(eq -> Math.max(1, eq.getAttackDistance())).orElse(1);
        }
    }

    /** 340 争擎：每轮结束清擎并按本轮单回合最高伤害结算擎与摸牌（6.4.2 版）。 */
    static final class ZhengQingSkill extends AbstractShenSkill {
        ZhengQingSkill() {
            super(ShenFourSkillIds.ZHENG_QING, "争擎", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.TURN_START, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                        && ctx.getDamage().getAmount() > 0;
            }
            return ctx.getTiming() == TriggerTiming.TURN_START && ctx.getActor() != null;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            if (ctx.getTiming() == TriggerTiming.DAMAGE_AFTER) {
                Player src = ctx.getDamage().getSource();
                int seat = src.getSeatId();
                int turnDmg = st.addGlobalMark("zqTurnDmg:" + seat, ctx.getDamage().getAmount());
                if (turnDmg > st.getGlobalMark("zqRndMax:" + seat)) {
                    st.setGlobalMark("zqRndMax:" + seat, turnDmg);
                }
                return;
            }
            ShenFourSupport.clearGlobalPrefix(st, "zqTurnDmg:");
            int curRound = st.getRound();
            int lastRound = st.getGlobalMark("zqLastRound");
            if (lastRound == 0) {
                st.setGlobalMark("zqLastRound", curRound);
                return;
            }
            if (curRound != lastRound) {
                settleRound(ctx, owner, curRound);
                st.setGlobalMark("zqLastRound", curRound);
            }
        }

        private static void settleRound(SkillContext ctx, Player owner, int curRound) {
            GameState st = ctx.getState();
            Player winner = null;
            int best = 0;
            for (Player p : st.getSeats()) {
                int v = st.getGlobalMark("zqRndMax:" + p.getSeatId());
                if (v > best) {
                    best = v;
                    winner = p;
                }
            }
            for (Player p : st.getSeats()) {
                p.setMark(ShenFourSupport.MARK_QING, 0);
            }
            ShenFourSupport.clearGlobalPrefix(st, "zqRndMax:");
            if (winner == null || best <= 0 || winner.isDead()) {
                return;
            }
            winner.addMark(ShenFourSupport.MARK_QING, best);
            if (winner.getSeatId() == owner.getSeatId()) {
                ctx.getEngine().drawCards(owner, Math.min(5, best));
            } else {
                ctx.getEngine().drawCards(winner, 1);
                ctx.getEngine().drawCards(owner, 1);
            }
            ShenSkillSupport.publishSkillEffect(ctx.getEngine(), owner.getSeatId(), "zhengqing_settle",
                    best, java.util.Map.of("round", String.valueOf(curRound)));
        }
    }

    /** 341 壮魄：含杀字牌当决斗（官方 19 SpellId 配置表）；擎弃牌与对擎目标伤害+1（6.4.2 版）。 */
    static final class ZhuangPoSkill extends AbstractShenSkill {
        private static final Set<Integer> CONF_SPELLS = Set.of(
                1, 2, 8, 9, 14, 23, 24, 25, 26, 27, 28, 29, 30, 86, 88, 87, 82, 200, 201);

        ZhuangPoSkill() {
            super(ShenFourSkillIds.ZHUANG_PO, "壮魄", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_CONVERT, TriggerTiming.ACTIVE_SKILL, TriggerTiming.CARD_TARGET_SELECTED,
                    TriggerTiming.DAMAGE_BEFORE);
        }

        static boolean isZhuangPoMaterial(Card c) {
            return c != null && (CONF_SPELLS.contains(c.getSpellId()) || c.getName().contains("杀"));
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case CARD_CONVERT -> {
                    return ctx.getNumeric("convertSpellId", -1) == Card.SPELL_JUEDOU;
                }
                case ACTIVE_SKILL -> {
                    return isOwnerPlayStage(ctx, owner) && "sn_zhuangpo".equals(ctx.getPurpose())
                            && !pickLegalDuelMaterialAndTarget(ctx, owner, false).isEmpty();
                }
                case CARD_TARGET_SELECTED -> {
                    Player t = singleTarget(ctx);
                    return ctx.getCard() != null && ctx.getCard().getSpellId() == Card.SPELL_JUEDOU
                            && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                            && t != null && (owner.getMark(ShenFourSupport.MARK_QING) > 0
                            || t.getMark(ShenFourSupport.MARK_QING) > 0);
                }
                case DAMAGE_BEFORE -> {
                    return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                            && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                            && ctx.getState().getGlobalMark("tm:zpPlus:" + owner.getSeatId()) > 0;
                }
                default -> {
                    return false;
                }
            }
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            switch (ctx.getTiming()) {
                case CARD_CONVERT -> addConversionRule(ctx, new ConversionRule(ShenFourSkillIds.ZHUANG_PO,
                        "zhuangpo", owner.getSeatId(), Card.SPELL_JUEDOU, "决斗", "normal", true,
                        null, null, 1).withCardPredicate(ZhuangPoSkill::isZhuangPoMaterial));
                case ACTIVE_SKILL -> {
                    List<Object> pair = pickLegalDuelMaterialAndTarget(ctx, owner, true);
                    if (!pair.isEmpty()) {
                        ctx.getEngine().playConvertedCard(Card.SPELL_JUEDOU,
                                List.of(((Card) pair.get(0)).getUid()),
                                List.of(((Integer) pair.get(1))));
                    }
                }
                case CARD_TARGET_SELECTED -> applyDuelQingEffects(ctx, owner, singleTarget(ctx));
                case DAMAGE_BEFORE -> {
                    ctx.getDamage().addAmount(1);
                    ctx.getState().removeGlobalMark("tm:zpPlus:" + owner.getSeatId());
                }
                default -> {
                }
            }
        }

        private static Player singleTarget(SkillContext ctx) {
            if (ctx.getTargetSeatIds().size() == 1) {
                return ctx.getState().getSeatById(ctx.getTargetSeatIds().get(0));
            }
            return ctx.getTargetSeatIds().isEmpty() ? ctx.getTarget() : null;
        }

        private static List<Object> pickLegalDuelMaterialAndTarget(SkillContext ctx, Player owner,
                                                                   boolean preferHostile) {
            List<Player> others = othersAlive(ctx.getState(), owner);
            for (Card m : ctx.getEngine().queryConvertibleMaterials(owner, Card.SPELL_JUEDOU, "play")) {
                for (Player t : others) {
                    if (ctx.getEngine().canPlayConvertedCard(Card.SPELL_JUEDOU, List.of(m.getUid()),
                            List.of(t.getSeatId()))) {
                        return List.of(m, t.getSeatId());
                    }
                }
            }
            return List.of();
        }

        private void applyDuelQingEffects(SkillContext ctx, Player owner, Player target) {
            GameEngine e = ctx.getEngine();
            if (owner.getMark(ShenFourSupport.MARK_QING) > 0) {
                int maxK = Math.min(owner.getMark(ShenFourSupport.MARK_QING),
                        Math.max(1, target.getHand().size() + equipCount(target)));
                List<String> opts = new ArrayList<>();
                for (int i = 1; i <= maxK; i++) {
                    opts.add(String.valueOf(i));
                }
                String chosen = opt(e, ctx, "sn_opt:zhuangpo", opts, ctx.getCard());
                int k = 1;
                try {
                    k = Math.max(1, Math.min(maxK, Integer.parseInt(chosen)));
                } catch (NumberFormatException ignored) {
                    k = 1;
                }
                owner.addMark(ShenFourSupport.MARK_QING, -k);
                for (int i = 0; i < k; i++) {
                    if (!target.getHand().isEmpty()) {
                        ShenFourSupport.randomDiscardOne(e, target, "zhuangpo_qing");
                    } else {
                        for (EquipSlot es : EquipSlot.values()) {
                            if (target.getEquipment(es).isPresent()) {
                                e.removeEquipment(target, es, "zhuangpo_qing", EquipDest.DISCARD, null);
                                break;
                            }
                        }
                    }
                }
            }
            if (target.getMark(ShenFourSupport.MARK_QING) > 0) {
                e.drawCards(owner, 1);
                ctx.getState().setGlobalMark("tm:zpPlus:" + owner.getSeatId(), 1);
            }
        }

        private static int equipCount(Player p) {
            int n = 0;
            for (EquipSlot es : EquipSlot.values()) {
                if (p.getEquipment(es).isPresent()) {
                    n++;
                }
            }
            return n;
        }
    }
}
