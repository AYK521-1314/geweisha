package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** B1-3b 第三组神武技能：220 神华佗、221 神黄忠、222 神庞统。 */
final class ShenFourThreeSkills {
    private ShenFourThreeSkills() {
    }

    /** 342 静域：每个技能每轮限一次，其他技能发动时摸一张牌（Attach 监听器按需挂载/卸载）。 */
    static final class JingYuSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private SkillEngine.SkillFireListener listener;
        private boolean inDraw;

        JingYuSkill() {
            super(ShenFourSkillIds.JING_YU, "静域", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.TURN_START);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            listener = new SkillEngine.SkillFireListener() {
                @Override
                public void afterSkill(SkillBinding binding, SkillContext ctx) {
                    if (inDraw || binding.getSkill().skillId() == ShenFourSkillIds.JING_YU) {
                        return;
                    }
                    GameState st = engine.gameEngine().getState();
                    Player me = st.getSeatById(ownerSeatId);
                    if (me == null || me.isDead()) {
                        return;
                    }
                    String key = "jyR:" + binding.getOwnerSeatId() + ":" + binding.getSkill().skillId();
                    if (st.getGlobalMark(key) == st.getRound()) {
                        return;
                    }
                    st.setGlobalMark(key, st.getRound());
                    inDraw = true;
                    try {
                        engine.gameEngine().drawCards(me, 1);
                    } finally {
                        inDraw = false;
                    }
                }
            };
            engine.addSkillFireListener(listener);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (listener != null) {
                engine.removeSkillFireListener(listener);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
        }
    }

    /** 343 滤心：交 1 手牌令目标摸/弃 X 张（X=min(5,轮数)），同名则下次发动技能回/失 1 体力。 */
    static final class LvXinSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private SkillEngine.SkillFireListener listener;
        private boolean inApply;

        LvXinSkill() {
            super(ShenFourSkillIds.LV_XIN, "滤心", EnumSet.of(SkillTag.ACTIVE, SkillTag.TRIGGERED), 20,
                    TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            listener = new SkillEngine.SkillFireListener() {
                @Override
                public void beforeSkill(SkillBinding binding, SkillContext ctx) {
                    if (inApply || binding.getSkill().skillId() == ShenFourSkillIds.LV_XIN) {
                        return;
                    }
                    GameState st = engine.gameEngine().getState();
                    int seat = binding.getOwnerSeatId();
                    boolean heal = st.getGlobalMark("lxHealP:" + seat) > 0;
                    boolean lose = st.getGlobalMark("lxLoseP:" + seat) > 0;
                    if (!heal && !lose) {
                        return;
                    }
                    Player target = st.getSeatById(seat);
                    if (target == null || target.isDead()) {
                        st.setGlobalMark("lxHealP:" + seat, 0);
                        st.setGlobalMark("lxLoseP:" + seat, 0);
                        return;
                    }
                    st.setGlobalMark("lxHealP:" + seat, 0);
                    st.setGlobalMark("lxLoseP:" + seat, 0);
                    inApply = true;
                    try {
                        if (heal) {
                            engine.gameEngine().recoverHp(target, target, 1, "lvxin_heal");
                        } else {
                            engine.gameEngine().loseHp(target, 1, "lvxin_lose");
                        }
                    } finally {
                        inApply = false;
                    }
                }
            };
            engine.addSkillFireListener(listener);
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (listener != null) {
                engine.removeSkillFireListener(listener);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerPlayStage(ctx, owner) && "sn_lv_xin".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("tm:lvUsed:" + owner.getSeatId()) == 0
                    && !owner.getHand().isEmpty() && !othersAlive(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            List<Integer> tSeats = seats(e, ctx, "sn_seat:lvxin", othersAlive(st, owner), 1, 1);
            if (tSeats.isEmpty()) {
                return;
            }
            Player target = st.getSeatById(tSeats.get(0));
            List<Card> give = cards(e, ctx, "sn_lvxin_give", new ArrayList<>(owner.getHand()), 1, 1);
            if (target == null || target.isDead() || give.isEmpty()) {
                return;
            }
            st.setGlobalMark("tm:lvUsed:" + owner.getSeatId(), 1);
            Card g = give.get(0);
            String givenName = g.getName();
            if (!owner.getHand().remove(g)) {
                return;
            }
            g.clearConvertView();
            target.getHand().add(g);
            e.getSkillEngine().notifyCardLost(owner, List.of(g), "lvxin_give", true);
            e.getSkillEngine().notifyCardGained(target, List.of(g), "lvxin_give");
            int x = Math.min(5, Math.max(1, st.getRound()));
            String mode = opt(e, ctx, "sn_opt:lvxin", List.of("draw", "discard"), g);
            boolean matched = false;
            if ("discard".equals(mode)) {
                for (int i = 0; i < x && !target.getHand().isEmpty(); i++) {
                    int idx = Math.floorMod(e.nextRandomInt(target.getHand().size()), target.getHand().size());
                    Card dc = target.getHand().get(idx);
                    if (givenName.equals(dc.getName())) {
                        matched = true;
                    }
                    e.discardPlayerCard(target, dc, "lvxin");
                }
                if (matched) {
                    st.setGlobalMark("lxLoseP:" + target.getSeatId(), 1);
                }
            } else {
                List<Card> drawn = e.drawCards(target, x);
                for (Card dc : drawn) {
                    if (givenName.equals(dc.getName())) {
                        matched = true;
                    }
                }
                if (matched) {
                    st.setGlobalMark("lxHealP:" + target.getSeatId(), 1);
                }
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 344 寰道：限定技令目标复原、获配置池随机技能并失去一个原有其他技能。 */
    static final class HuanDaoSkill extends AbstractShenSkill {
        private static final List<Integer> HUATUO_POOL = List.of(70, 38, 325, 326);

        HuanDaoSkill() {
            super(ShenFourSkillIds.HUAN_DAO, "寰道",
                    EnumSet.of(SkillTag.LIMITED, SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return isOwnerPlayStage(ctx, owner) && "sn_huan_dao".equals(ctx.getPurpose())
                    && limitedAvailable(ctx) && !othersAlive(ctx.getState(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            Player owner = owner(ctx);
            List<Integer> tSeats = seats(e, ctx, "sn_seat:huandao", othersAlive(ctx.getState(), owner), 1, 1);
            if (tSeats.isEmpty()) {
                return;
            }
            Player target = ctx.getState().getSeatById(tSeats.get(0));
            if (target == null || target.isDead() || !limitedAvailable(ctx)) {
                return;
            }
            markLimitedUsed(ctx);
            if (target.isFaceDown()) {
                e.flipPlayer(target, "huandao");
            }
            target.setChained(false);
            List<Integer> before = new ArrayList<>(target.getActiveGeneralSkillIds());
            List<Integer> cands = new ArrayList<>();
            for (int sid : HUATUO_POOL) {
                if (GeneralSkillFactory.supports(sid)) {
                    cands.add(sid);
                }
            }
            if (!cands.isEmpty()) {
                int sid = cands.get(Math.floorMod(e.nextRandomInt(cands.size()), cands.size()));
                e.getSkillEngine().grantGeneralSkill(target.getSeatId(), sid);
                target.setMark("hdGain", sid);
                List<String> opts = new ArrayList<>();
                for (Integer old : before) {
                    if (old != null && old != sid) {
                        opts.add(String.valueOf(old));
                    }
                }
                if (!opts.isEmpty()) {
                    String pick = opt(e, ctx, "sn_opt:huandao", opts, e.newVirtualCardMeta(sid, "寰道"));
                    int lose = sid;
                    try {
                        lose = Integer.parseInt(pick);
                    } catch (NumberFormatException ignored) {
                        lose = Integer.parseInt(opts.get(0));
                    }
                    if (!loseNotAllowed(opts, lose)) {
                        e.getSkillEngine().removeGeneralSkill(target.getSeatId(), lose);
                    }
                }
            }
            ctx.setFlag("handled", true);
        }

        private static boolean loseNotAllowed(List<String> opts, int lose) {
            return !opts.contains(String.valueOf(lose));
        }
    }

    /** 345 裂穹：击伤部位四选与天冲（天冲失全部体力，致死则+1上限）。 */
    static final class LieQiongSkill extends AbstractShenSkill {
        LieQiongSkill() {
            super(ShenFourSkillIds.LIE_QIONG, "裂穹", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.DAMAGE_AFTER, TriggerTiming.CARD_TARGETING, TriggerTiming.DAMAGE_BEFORE,
                    TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case DAMAGE_AFTER -> {
                    return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                            && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                            && ctx.getDamage().getVictim() != null
                            && ctx.getDamage().getVictim().getSeatId() != owner.getSeatId()
                            && !ctx.getDamage().getVictim().isDead();
                }
                case CARD_TARGETING -> {
                    return ctx.getActor() != null
                            && ctx.getState().getGlobalMark("lqZhub:" + ctx.getActor().getSeatId()) > 0;
                }
                case DAMAGE_BEFORE -> {
                    return ctx.getDamage() != null && ctx.getDamage().getVictim() != null
                            && ctx.getState().getGlobalMark("lqDiji:" + ctx.getDamage().getVictim().getSeatId()) > 0;
                }
                case TURN_END -> {
                    return ctx.getActor() != null && hasAnyLqMark(ctx.getState(), ctx.getActor().getSeatId());
                }
                default -> {
                    return false;
                }
            }
        }

        private static boolean hasAnyLqMark(GameState st, int seat) {
            return st.getGlobalMark("lqDiji:" + seat) > 0 || st.getGlobalMark("lqZhub:" + seat) > 0
                    || st.getGlobalMark("suitBan:" + seat + ":" + Suit.HEART.ordinal()) > 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameEngine e = ctx.getEngine();
            GameState st = ctx.getState();
            switch (ctx.getTiming()) {
                case DAMAGE_AFTER -> applyInjury(ctx, e, st, ctx.getDamage().getVictim());
                case CARD_TARGETING -> {
                    st.setGlobalMark("lqZhub:" + ctx.getActor().getSeatId(), 0);
                    ctx.setFlag("ineffective", true);
                }
                case DAMAGE_BEFORE -> {
                    st.setGlobalMark("lqDiji:" + ctx.getDamage().getVictim().getSeatId(), 0);
                    ctx.getDamage().addAmount(1);
                }
                case TURN_END -> {
                    int seat = ctx.getActor().getSeatId();
                    st.setGlobalMark("lqDiji:" + seat, 0);
                    st.setGlobalMark("lqZhub:" + seat, 0);
                    st.setGlobalMark("suitBan:" + seat + ":" + Suit.HEART.ordinal(), 0);
                }
                default -> {
                }
            }
        }

        private void applyInjury(SkillContext ctx, GameEngine e, GameState st, Player target) {
            Player owner = owner(ctx);
            List<String> opts = new ArrayList<>();
            if (st.getGlobalMark("tm:lqHurt:" + target.getSeatId()) > 0) {
                opts.add("tianchong");
            }
            opts.add("lifeng");
            opts.add("diji");
            opts.add("zhongshu");
            opts.add("qihai");
            String pick = opt(e, ctx, "sn_opt:lieqiong", opts, ctx.getCard());
            int vseat = target.getSeatId();
            switch (pick) {
                case "tianchong" -> {
                    e.loseHp(target, Math.max(0, target.getHp()), "lieqiong_tianchong");
                    if (target.isDead() || target.getHp() <= 0) {
                        e.modifyMaxHp(owner, 1, "lieqiong_tianchong");
                    }
                }
                case "diji" -> st.setGlobalMark("lqDiji:" + vseat, 1);
                case "zhongshu" -> st.setGlobalMark("lqZhub:" + vseat, 1);
                case "qihai" -> st.setGlobalMark("suitBan:" + vseat + ":" + Suit.HEART.ordinal(), 1);
                default -> {
                    int half = (target.getHand().size() + 1) / 2;
                    for (int i = 0; i < half; i++) {
                        ShenFourSupport.randomDiscardOne(e, target, "lieqiong_lifeng");
                    }
                }
            }
            st.setGlobalMark("tm:lqHurt:" + vseat, 1);
        }
    }

    /** 346 斩决：出牌阶段开始二选一摸牌与杀强化/伤害回血。 */
    static final class ZhanJueSkill extends AbstractShenSkill {
        ZhanJueSkill() {
            super(ShenFourSkillIds.ZHAN_JUE, "斩决", EnumSet.of(SkillTag.TRIGGERED), 15,
                    TriggerTiming.PHASE_START, TriggerTiming.CARD_LIMIT, TriggerTiming.CARD_RESPONSE_READY,
                    TriggerTiming.CARD_SETTLED, TriggerTiming.DAMAGE_AFTER);
        }

        private boolean zj1Active(SkillContext ctx) {
            int seat = owner(ctx).getSeatId();
            return ctx.getState().getGlobalMark("tm:zj1:" + seat) > 0
                    && ctx.getState().getGlobalMark("tm:zj1Done:" + seat) == 0;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case PHASE_START -> {
                    return isOwnerEvent(ctx, ctx.getActor()) && ctx.getPhase() == Phase.PLAY;
                }
                case CARD_LIMIT -> {
                    return ctx.getCard() != null && ctx.getCard().isSha() && zj1Active(ctx)
                            && "sha_distance".equals(ctx.getPurpose());
                }
                case CARD_RESPONSE_READY -> {
                    return ctx.getCard() != null && ctx.getCard().isSha() && zj1Active(ctx);
                }
                case CARD_SETTLED -> {
                    return ctx.getCard() != null && ctx.getCard().isSha() && zj1Active(ctx);
                }
                case DAMAGE_AFTER -> {
                    return ctx.getDamage() != null && ctx.getDamage().getSource() != null
                            && ctx.getDamage().getSource().getSeatId() == owner.getSeatId()
                            && ctx.getState().getGlobalMark("tm:zj2:" + owner.getSeatId()) > 0;
                }
                default -> {
                    return false;
                }
            }
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            GameState st = ctx.getState();
            switch (ctx.getTiming()) {
                case PHASE_START -> {
                    String pick = opt(ctx.getEngine(), ctx, "sn_opt:zhanjue", List.of("opt1", "opt2"), null);
                    if ("opt2".equals(pick)) {
                        int lost = Math.max(0, owner.getMaxHp() - owner.getHp());
                        ctx.getEngine().drawCards(owner, lost);
                        st.setGlobalMark("tm:zj2:" + owner.getSeatId(), 1);
                    } else {
                        ctx.getEngine().drawCards(owner, Math.max(0, owner.getHp()));
                        st.setGlobalMark("tm:zj1:" + owner.getSeatId(), 1);
                    }
                }
                case CARD_LIMIT -> ctx.setFlag("shaDistanceUnlimited", true);
                case CARD_RESPONSE_READY -> ctx.setFlag("forbidShan", true);
                case CARD_SETTLED -> st.setGlobalMark("tm:zj1Done:" + owner.getSeatId(), 1);
                case DAMAGE_AFTER -> {
                    st.setGlobalMark("tm:zj2:" + owner.getSeatId(), 0);
                    ctx.getEngine().recoverHp(owner, owner, ctx.getDamage().getAmount(), "zhanjue");
                }
                default -> {
                }
            }
        }
    }

    /** 347 鸾锁：神庞统回合内全场禁弃手牌，手牌花色均异于本回合入弃牌堆牌视为铁索连环。 */
    static final class LuanSuoSkill extends AbstractShenSkill {
        LuanSuoSkill() {
            super(ShenFourSkillIds.LUAN_SUO, "鸾锁", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.TURN_START, TriggerTiming.TURN_END, TriggerTiming.CARD_LOST,
                    TriggerTiming.CARD_TO_DISCARD, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!aliveOwner(ctx)) {
                return false;
            }
            switch (ctx.getTiming()) {
                case TURN_START, TURN_END -> {
                    return ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
                }
                case CARD_CONVERT -> {
                    return ctx.getState().getCurrentPlayer() != null
                            && ctx.getState().getCurrentPlayer().getSeatId() == ctx.getOwnerSeatId()
                            && ctx.getNumeric("convertSpellId", -1) == Card.SPELL_TIESUO;
                }
                default -> {
                    return true;
                }
            }
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            switch (ctx.getTiming()) {
                case TURN_START -> {
                    ShenFourSupport.clearGlobalPrefix(st, "noHdDiscard:");
                    for (Player p : allAlive(st)) {
                        st.setGlobalMark("noHdDiscard:" + p.getSeatId(), 1);
                    }
                }
                case TURN_END -> ShenFourSupport.clearGlobalPrefix(st, "noHdDiscard:");
                case CARD_LOST -> {
                    if (ctx.getCards() != null) {
                        for (Card c : ctx.getCards()) {
                            markSuitIfDiscarded(st, c);
                        }
                    }
                }
                case CARD_TO_DISCARD -> markSuitIfDiscarded(st, ctx.getCard());
                case CARD_CONVERT -> addConversionRule(ctx, new ConversionRule(ShenFourSkillIds.LUAN_SUO,
                        "luansuo", ctx.getOwnerSeatId(), Card.SPELL_TIESUO, "铁索连环", "normal", false,
                        null, null, 1).withCardPredicate(card -> card != null
                        && card.getEffectiveSuit() != Suit.UNKNOWN
                        && st.getGlobalMark("tm:lsSuit" + card.getEffectiveSuit().ordinal()) == 0));
                default -> {
                }
            }
        }

        private static void markSuitIfDiscarded(GameState st, Card c) {
            if (c != null && ShenFourSupport.inDiscardPile(st, c)) {
                st.setGlobalMark("tm:lsSuit" + c.getEffectiveSuit().ordinal(), 1);
            }
        }
    }

    /** 348 凤燎：锁定转换技，唯一目标牌阳摸 1 阴造成 1 火焰伤害。 */
    static final class FengLiaoSkill extends AbstractShenSkill {
        FengLiaoSkill() {
            super(ShenFourSkillIds.FENG_LIAO, "凤燎", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            return aliveOwner(ctx) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId() && ctx.getCard() != null
                    && ctx.getTarget() != null && ctx.getTargetSeatIds().size() <= 1
                    && ctx.getState().getGlobalMark("tm:flDone" + ctx.getCard().getUid()) == 0;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            GameState st = ctx.getState();
            Player owner = owner(ctx);
            Player target = ctx.getTarget();
            st.setGlobalMark("tm:flDone" + ctx.getCard().getUid(), 1);
            int mode = ConversionStateMachine.getMode(st, owner.getSeatId(), ShenFourSkillIds.FENG_LIAO);
            if (mode == ConversionStateMachine.YIN) {
                ctx.getEngine().dealDamage(target, owner, 1, "fire", ctx.getCard());
            } else {
                ctx.getEngine().drawCards(target, 1);
            }
            ConversionStateMachine.flip(st, owner.getSeatId(), ShenFourSkillIds.FENG_LIAO);
        }
    }

    /** 349 鹍浴：上限始终为 1，死亡时将牌堆火属性伤害牌移出游戏并复活至 1 体力。 */
    static final class KunYuSkill extends AbstractShenSkill
            implements AttachAwareSkill, DetachAwareSkill {
        private SkillEngine.DeathReviveHandler handler;

        KunYuSkill() {
            super(ShenFourSkillIds.KUN_YU, "鹍浴", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.PHASE_START);
        }

        @Override
        public void onAttach(SkillEngine engine, int ownerSeatId) {
            handler = (victim, killerSeatId) -> {
                if (victim == null || victim.getSeatId() != ownerSeatId || victim.isDead()) {
                    return false;
                }
                GameState st = engine.gameEngine().getState();
                Card fire = findFireCard(st.getDrawPile().snapshot());
                boolean fromDiscard = false;
                if (fire == null) {
                    fire = findFireCard(st.getDiscardPile());
                    fromDiscard = true;
                }
                if (fire == null) {
                    return false;
                }
                final Card fireFinal = fire;
                boolean removed = fromDiscard
                        ? st.getDiscardPile().removeIf(c -> c.getUid() == fireFinal.getUid())
                        : st.getDrawPile().removeCard(fireFinal);
                if (!removed) {
                    return false;
                }
                st.setGlobalMark("kyRmUid", Math.abs(fire.getUid()) % 1000000 + 1);
                st.addGlobalMark("kyExiled", 1);
                victim.setMaxHp(1);
                victim.setHp(1);
                victim.addMark("kyCount", 1);
                engine.gameEngine().getEventBus().publish(new GameEvent(EventType.HP_CHANGE,
                        victim.getSeatId(), victim.getSeatId(), null, 1,
                        Map.of("reason", "kuny_u_revive", "maxHp", "1")));
                return true;
            };
            engine.addDeathReviveHandler(handler);
        }

        private static Card findFireCard(List<Card> cards) {
            for (Card c : cards) {
                if ("fire".equals(c.getNature()) || c.getName().contains("火杀")) {
                    return c;
                }
            }
            return null;
        }

        @Override
        public void onDetach(SkillEngine engine, int ownerSeatId) {
            if (handler != null) {
                engine.removeDeathReviveHandler(handler);
            }
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return aliveOwner(ctx) && ctx.getTiming() == TriggerTiming.PHASE_START
                    && (owner(ctx).getMaxHp() != 1 || owner(ctx).getHp() > 1);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = owner(ctx);
            if (owner.getMaxHp() != 1) {
                owner.setMaxHp(1);
            }
            if (owner.getHp() > 1) {
                owner.setHp(1);
            }
        }
    }
}
