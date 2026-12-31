package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** B2 第 2 包吴势力界将：689 制衡、690 救援、708 奋威、710 苦肉、711 诈降、712 英姿、713 反间、714 国色、715 谦逊、716 连营、691 结姻。 */
public final class B2P02WuSkills {
    private B2P02WuSkills() {
    }

    /** 689 界制衡独立形态：出牌阶段限 1 次弃任意张牌摸等量；弃光所有手牌（原本有手牌）额外摸 1。 */
    public static final class ZhiHengJieStandaloneSkill extends BaseGeneralSkill {
        public ZhiHengJieStandaloneSkill() {
            super(689, "制衡", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_zhiheng".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":689") == 0
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Card> pool = e.cardsInHandAndEquip(owner);
            List<Card> picked = new ArrayList<>(pickDistinct(pool, activeCardUids(ctx), pool.size()));
            if (picked.isEmpty()) {
                picked = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_zhiheng_cards", pool, 1, pool.size());
            }
            picked = distinctCardsByUid(picked);
            if (picked.isEmpty() || !YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 689)) {
                return;
            }
            boolean hadHand = !owner.getHand().isEmpty();
            int n = picked.size();
            for (Card c : picked) {
                e.discardPlayerCard(owner, c, "b2_zhiheng");
            }
            boolean emptyHandAfterDiscard = hadHand && owner.getHand().isEmpty();
            e.drawCards(owner, n);
            if (emptyHandAfterDiscard) {
                e.drawCards(owner, 1);
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 690 界救援：主公技，其他吴势力角色对自己用桃且其体力大于你时，可改为令你回 1 点体力然后其摸 1。 */
    public static final class JiuYuanJieSkill extends BaseGeneralSkill {
        public JiuYuanJieSkill() {
            super(690, "救援", EnumSet.of(SkillTag.LORD_ONLY, SkillTag.TRIGGERED), 20, TriggerTiming.RECOVER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getTarget() == null || ctx.getActor() == null
                    || owner.getHp() >= owner.getMaxHp()) {
                return false;
            }
            Player t = ctx.getTarget();
            Player r = ctx.getActor();
            String p = ctx.getPurpose();
            return t.getSeatId() != owner.getSeatId() && r.getSeatId() == t.getSeatId()
                    && r.getCountry() == 3 && r.getHp() > owner.getHp()
                    && p != null && !p.startsWith("jiuyuan_jie_redirect") && !ctx.getBoolean("jiuyuanJieDone");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            Player rescuer = ctx.getActor();
            if (!B2P02Support.confirm(ctx.getEngine(), rescuer, owner, "b2_jiuyuan_redirect", null)) {
                return;
            }
            ctx.setFlag("jiuyuanJieDone", true);
            ctx.setNumeric("amount", 0);
            ctx.getEngine().recoverHp(owner, rescuer, 1, "jiuyuan_jie_redirect");
            ctx.getEngine().drawCards(rescuer, 1);
        }
    }

    /** 708 奋威：限定技，锦囊指定多个目标后可令其中任意个目标对该牌无效。 */
    public static final class FenWeiSkill extends BaseGeneralSkill {
        public FenWeiSkill() {
            super(708, "奋威", EnumSet.of(SkillTag.LIMITED, SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx) || ctx.getCard() == null || !ctx.getCard().isTrick()
                    || ctx.getTarget() == null || ctx.getTarget().isDead()) {
                return false;
            }
            int uid = ctx.getCard().getUid();
            if (ctx.getState().getGlobalMark("tm:b2FwIneff:" + uid + ":" + ctx.getTarget().getSeatId()) > 0) {
                return true;
            }
            return ctx.getTargetSeatIds().size() >= 2
                    && ctx.getState().getGlobalMark("tm:b2FwDone:" + uid) == 0
                    && ctx.getState().getGlobalMark("lim:708:" + owner.getSeatId()) == 0
                    && (ctx.getSkillState() == null || !ctx.getSkillState().isLimitedUsed());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            int uid = ctx.getCard().getUid();
            if (ctx.getState().getGlobalMark("tm:b2FwIneff:" + uid + ":" + ctx.getTarget().getSeatId()) > 0) {
                ctx.setFlag("targetIneffective", true);
                return;
            }
            List<Player> cand = new ArrayList<>();
            for (Integer sid : ctx.getTargetSeatIds()) {
                Player p = ctx.getState().getSeatById(sid);
                if (p != null && !p.isDead() && !cand.contains(p)) {
                    cand.add(p);
                }
            }
            if (cand.size() < 2 || !askConfirm(ctx, "b2_fenwei", owner, ctx.getCard())) {
                return;
            }
            List<Integer> chosen = B2P02Support.chooseSeatsB2(ctx.getEngine(), owner.getSeatId(),
                    "b2_fenwei_seats", cand, 1, cand.size(), true);
            ctx.getState().setGlobalMark("tm:b2FwDone:" + uid, 1);
            ctx.getState().setGlobalMark("lim:708:" + owner.getSeatId(), 1);
            if (ctx.getSkillState() != null) {
                ctx.getSkillState().setLimitedUsed(true);
            }
            for (Integer sid : chosen) {
                ctx.getState().setGlobalMark("tm:b2FwIneff:" + uid + ":" + sid, 1);
            }
            if (ctx.getState().getGlobalMark("tm:b2FwIneff:" + uid + ":" + ctx.getTarget().getSeatId()) > 0) {
                ctx.setFlag("targetIneffective", true);
            }
        }
    }

    /** 710 界苦肉：出牌阶段限 1 次弃 1 张牌（手牌或装备），失去 1 点体力。 */
    public static final class KuRouJieSkill extends BaseGeneralSkill {
        public KuRouJieSkill() {
            super(710, "苦肉", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_kurou".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":710") == 0
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Card> pool = e.cardsInHandAndEquip(owner);
            List<Card> cost = new ArrayList<>(pickDistinct(pool, activeCardUids(ctx), 1));
            if (cost.isEmpty()) {
                cost = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_kurou_cost", pool, 1, 1);
            }
            if (cost.isEmpty() || !YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 710)) {
                return;
            }
            if (e.discardPlayerCard(owner, cost.get(0), "kurou_jie_cost")) {
                e.loseHp(owner, 1, "kurou_jie");
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 711 诈降：锁定技，失去体力后每点摸 3（存活才触发，濒死不触发与官方 FAQ 一致）；出牌阶段内红色杀不限距、禁闪、次数+1。 */
    public static final class ZhaXiangSkill extends BaseGeneralSkill {
        public ZhaXiangSkill() {
            super(711, "诈降", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.HP_LOSE, TriggerTiming.CARD_LIMIT, TriggerTiming.CARD_RESPONSE_READY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.HP_LOSE) {
                return ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                        && owner.getHp() > 0;
            }
            int zx = ctx.getState().getGlobalMark("tm:b2ZxRed:" + owner.getSeatId());
            if (zx <= 0) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                return "sha_distance".equals(ctx.getPurpose()) && ctx.getCard() != null
                        && ctx.getCard().isSha() && ctx.getCard().isRed();
            }
            return ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY && ctx.getCard() != null
                    && ctx.getCard().isSha() && ctx.getCard().isRed() && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.HP_LOSE) {
                int amt = Math.max(1, ctx.getNumeric("amount", 1));
                e.drawCards(owner, 3 * amt);
                if (ctx.getState().getPhase() == Phase.PLAY && ctx.getState().getCurrentPlayer() != null
                        && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId()) {
                    YinLeiSupport.addExtraShaLimit(ctx.getState(), owner.getSeatId(), amt);
                    ctx.getState().setGlobalMark("tm:b2ZxRed:" + owner.getSeatId(), 1);
                }
            } else if (ctx.getTiming() == TriggerTiming.CARD_LIMIT) {
                ctx.setFlag("shaDistanceUnlimited", true);
            } else if (ctx.getTiming() == TriggerTiming.CARD_RESPONSE_READY) {
                ctx.setFlag("forbidShan", true);
            }
        }
    }

    /** 712 界英姿：锁定技，摸牌阶段多摸 1；手牌上限恒等于体力上限。 */
    public static final class YingZiJieSkill extends BaseGeneralSkill {
        public YingZiJieSkill() {
            super(712, "英姿", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DRAW_BUFFER, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getState().getPhase() == Phase.DRAW && ctx.getNumeric("count", 0) > 0;
            }
            return "hand_limit".equals(ctx.getPurpose()) && ctx.getTarget() != null
                    && ctx.getTarget().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.DRAW_BUFFER) {
                ctx.addNumeric("count", 1);
            } else {
                ctx.setNumeric("handLimit", ownerOf(ctx).getMaxHp()
                        + YinLeiSupport.getExtraHandLimit(ctx.getState(), ownerOf(ctx)));
            }
        }
    }

    /** 713 界反间：出牌阶段限 1 次展示 1 手牌交给他人，其选展示全手牌弃同花色（含装备）或失去 1 体力。 */
    public static final class FanJianJieSkill extends BaseGeneralSkill {
        public FanJianJieSkill() {
            super(713, "反间", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"sn_b2p2_fanjian".equals(ctx.getPurpose())
                    || ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":713") > 0
                    || owner.getHand().isEmpty()) {
                return false;
            }
            return hasOtherAlive(ctx.getState(), owner);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Player> others = otherAlive(ctx.getState(), owner);
            Player target = B2P02ShuSkills.pickTargetFromContext(ctx, others);
            if (target == null) {
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(),
                        "b2_fanjian_target", others, 1, 1, true);
                target = seats.isEmpty() ? others.get(0) : e.getState().getSeatById(seats.get(0));
            }
            if (target == null || !YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 713)) {
                return;
            }
            List<Card> pick = pickDistinct(owner.getHand(), activeCardUids(ctx), 1);
            if (pick.isEmpty()) {
                pick = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_fanjian_card",
                        List.copyOf(owner.getHand()), 1, 1);
            }
            if (pick.isEmpty()) {
                return;
            }
            Card shown = pick.get(0);
            Suit shownSuit = e.effectiveSuitOf(owner, shown);
            e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(), target.getSeatId(),
                    shown, 1, Map.of("purpose", "fanjian_jie")));
            e.giveCards(owner, target, List.of(shown), "b2_fanjian_give");
            List<String> opts = List.of("discard_suit", "lose_hp");
            String choice = B2P02Support.opt(e, target.getSeatId(), "fanjian_opt", opts, shown);
            if ("discard_suit".equals(choice)) {
                for (Card h : List.copyOf(target.getHand())) {
                    e.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, target.getSeatId(),
                            target.getSeatId(), h, 1, Map.of("purpose", "fanjian_show_all")));
                }
                List<Card> field = new ArrayList<>(e.cardsInHandAndEquip(target));
                for (Card c : field) {
                    if (e.effectiveSuitOf(target, c) == shownSuit) {
                        e.discardPlayerCard(target, c, "fanjian_jie_discard");
                    }
                }
            } else if (!target.isDead()) {
                e.loseHp(target, 1, "fanjian_jie");
            }
            ctx.setFlag("handled", true);
        }
    }

    /** 714 界国色：出牌阶段限 1 次，方块当乐不思蜀并摸 1，或弃方块并弃场上一张乐不思蜀再摸 1。 */
    public static final class GuoSeJieSkill extends BaseGeneralSkill {
        public GuoSeJieSkill() {
            super(714, "国色", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Card> diamondPool(GameEngine e, Player owner) {
            List<Card> out = new ArrayList<>();
            for (Card c : e.cardsInHandAndEquip(owner)) {
                if (!c.hasConvertView() && c.getEffectiveSuit() == Suit.DIAMOND) {
                    out.add(c);
                }
            }
            return out;
        }

        private List<Player> lebuTargets(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !p.isJudgeZoneAbolished()
                        && p.getJudgeArea().stream().noneMatch(Card::isLebu)) {
                    out.add(p);
                }
            }
            return out;
        }

        private List<Player> lebuHolders(GameEngine e) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (p.getJudgeArea().stream().anyMatch(Card::isLebu)) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return isOwnPlayPhase(ctx, owner) && "sn_b2p2_guose".equals(ctx.getPurpose())
                    && ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":714") == 0
                    && !diamondPool(ctx.getEngine(), owner).isEmpty()
                    && (!lebuTargets(ctx.getEngine(), owner).isEmpty()
                        || !lebuHolders(ctx.getEngine()).isEmpty());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<String> opts = new ArrayList<>();
            if (!lebuTargets(e, owner).isEmpty()) {
                opts.add("use_lebu");
            }
            if (!lebuHolders(e).isEmpty()) {
                opts.add("strip_lebu");
            }
            if (opts.isEmpty() || !YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 714)) {
                return;
            }
            String choice = opts.size() == 1 ? opts.get(0)
                    : B2P02Support.opt(e, owner.getSeatId(), "guose_mode", opts, anchorCard(ctx, owner));
            List<Card> dia = diamondPool(e, owner);
            List<Card> cost = new ArrayList<>(pickDistinct(dia, activeCardUids(ctx), 1));
            if (cost.isEmpty()) {
                cost = List.of(dia.get(0));
            }
            Card diaCard = cost.get(0);
            if ("use_lebu".equals(choice)) {
                List<Player> tg = lebuTargets(e, owner);
                Player target = B2P02ShuSkills.pickTargetFromContext(ctx, tg);
                if (target == null) {
                    target = tg.get(0);
                }
                Card detached = detachPhysicalCard(e, owner, diaCard, "guose_lebu");
                if (detached != null) {
                    detached.applyConvertView(Card.SPELL_LEBU, "乐不思蜀", "normal", "b2_guose");
                    target.getJudgeArea().add(detached);
                    e.getEventBus().publish(new GameEvent(EventType.CARD_USE, owner.getSeatId(),
                            target.getSeatId(), detached, 1, Map.of("skill", "guose_jie")));
                    e.getSkillEngine().notifyCardLost(owner, List.of(diaCard), "guose_out", false);
                }
            } else {
                e.discardPlayerCard(owner, diaCard, "guose_discard");
                List<Player> holders = lebuHolders(e);
                if (!holders.isEmpty()) {
                    Player holder = holders.get(0);
                    Card lebu = holder.getJudgeArea().stream().filter(Card::isLebu).findFirst().orElse(null);
                    if (lebu != null) {
                        B2P02Support.discardFieldCard(e, holder, lebu, "guose_strip_lebu");
                    }
                }
            }
            e.drawCards(owner, 1);
            ctx.setFlag("handled", true);
        }

        private Card detachPhysicalCard(GameEngine e, Player owner, Card card, String reason) {
            if (owner.getHand().remove(card)) {
                return card;
            }
            for (EquipSlot slot : EquipSlot.values()) {
                Optional<Equipment> eq = owner.getEquipment(slot);
                if (eq.isPresent() && eq.get().getCard().getUid() == card.getUid()) {
                    Optional<Equipment> removed = e.removeEquipment(owner, slot, reason, EquipDest.DETACHED, null);
                    e.getSkillEngine().syncEquipmentSkills();
                    return removed.map(Equipment::getCard).orElse(null);
                }
            }
            return null;
        }
    }

    /** 715 界谦逊：其他角色锦囊指定你为唯一目标时可将全部手牌移出游戏至回合结束（离手触发连营；判定前同支持）。 */
    public static final class QianXunJieSkill extends BaseGeneralSkill {
        public QianXunJieSkill() {
            super(715, "谦逊", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.CARD_TARGET_SELECTED, TriggerTiming.JUDGE_BEFORE, TriggerTiming.TURN_END);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                return owner != null && !owner.getOutsideCardsForSkill(715).isEmpty();
            }
            if (!aliveOwner(ctx) || owner.getHand().isEmpty() || ctx.getCard() == null || !ctx.getCard().isTrick()) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.JUDGE_BEFORE) {
                return ctx.getCard().isDelayedTrick() && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId();
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() != owner.getSeatId()
                    && ctx.getTarget() != null && ctx.getTarget().getSeatId() == owner.getSeatId()
                    && ctx.getTargetSeatIds().size() == 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.TURN_END) {
                for (Card c : List.copyOf(owner.getOutsideCardsForSkill(715))) {
                    e.takeCardFromOutside(owner, 715, c, "qianxun_back");
                }
                return;
            }
            if (!askConfirm(ctx, "b2_qianxun", owner, anchorCard(ctx, owner))) {
                return;
            }
            List<Card> moved = new ArrayList<>();
            for (Card c : List.copyOf(owner.getHand())) {
                if (e.putCardOutsideFrom(owner, owner, 715, c, "qianxun_out")) {
                    moved.add(c);
                }
            }
            if (!moved.isEmpty()) {
                e.getSkillEngine().notifyCardLost(owner, moved, "qianxun_out", true);
            }
        }
    }

    /** 716 界连营：失去最后手牌时可令至多 X 名角色各摸 1（X 为本次失去的手牌数）。 */
    public static final class LianYingJieSkill extends BaseGeneralSkill {
        public LianYingJieSkill() {
            super(716, "连营", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_LOST);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getBoolean("fromHand") && owner.getHand().isEmpty()
                    && ctx.getCards() != null && !ctx.getCards().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askConfirm(ctx, "b2_lianying", owner, null)) {
                return;
            }
            int x = Math.max(1, ctx.getCards().size());
            List<Player> alive = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead()) {
                    alive.add(p);
                }
            }
            List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_lianying_seats",
                    alive, 1, Math.min(x, alive.size()), true);
            for (Integer sid : seats) {
                Player p = e.getState().getSeatById(sid);
                if (p != null && !p.isDead()) {
                    e.drawCards(p, 1);
                }
            }
        }
    }

    /** 691 界结姻：出牌阶段限 1 次选男性角色，弃 1 手牌或将 1 装备置入其空装备栏；高体力者摸 1、低体力者回 1，相等无效果。 */
    public static final class JieYinJieSkill extends BaseGeneralSkill {
        public JieYinJieSkill() {
            super(691, "结姻", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.ACTIVE_SKILL);
        }

        private List<Player> males(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getGender() == 1 && p.getSeatId() != owner.getSeatId()) {
                    out.add(p);
                }
            }
            return out;
        }

        private List<Card> movableEquips(GameEngine e, Player owner, Player target) {
            List<Card> out = new ArrayList<>();
            for (EquipSlot slot : EquipSlot.values()) {
                final EquipSlot s = slot;
                if (!target.isEquipSlotAbolished(s) && target.getEquipment(s).isEmpty()) {
                    owner.getEquipment(s).ifPresent(eq -> out.add(eq.getCard()));
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (!isOwnPlayPhase(ctx, owner) || !"sn_b2p2_jieyin".equals(ctx.getPurpose())
                    || ctx.getState().getGlobalMark("as:" + owner.getSeatId() + ":691") > 0
                    || males(ctx.getEngine(), owner).isEmpty()) {
                return false;
            }
            for (Player m : males(ctx.getEngine(), owner)) {
                if (!owner.getHand().isEmpty() || !movableEquips(ctx.getEngine(), owner, m).isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Player> canTargets = new ArrayList<>();
            for (Player m : males(e, owner)) {
                if (!owner.getHand().isEmpty() || !movableEquips(e, owner, m).isEmpty()) {
                    canTargets.add(m);
                }
            }
            Player target = B2P02ShuSkills.pickTargetFromContext(ctx, canTargets);
            if (target == null) {
                target = canTargets.isEmpty() ? null : canTargets.get(0);
            }
            if (target == null) {
                return;
            }
            List<Card> equips = movableEquips(e, owner, target);
            List<String> opts = new ArrayList<>();
            if (!owner.getHand().isEmpty()) {
                opts.add("discard_hand");
            }
            if (!equips.isEmpty()) {
                opts.add("give_equip");
            }
            String mode = opts.size() == 1 ? opts.get(0)
                    : B2P02Support.opt(e, owner.getSeatId(), "jieyin_cost", opts,
                        owner.getHand().isEmpty() ? null : owner.getHand().get(0));
            boolean paid = false;
            if ("discard_hand".equals(mode)) {
                List<Card> c = new ArrayList<>(pickDistinct(owner.getHand(), activeCardUids(ctx), 1));
                if (c.isEmpty()) {
                    c = List.of(owner.getHand().get(0));
                }
                paid = e.discardPlayerCard(owner, c.get(0), "jieyin_jie_cost");
            } else if (!equips.isEmpty()) {
                paid = B2P02Support.transferOwnEquipTo(e, owner, target, equips.get(0), "jieyin_equip");
            }
            if (!paid || !YinLeiSupport.tryActiveOnce(ctx.getState(), owner.getSeatId(), 691)) {
                return;
            }
            if (owner.getHp() > target.getHp()) {
                e.drawCards(owner, 1);
                e.recoverHp(target, owner, 1, "jieyin_jie");
            } else if (target.getHp() > owner.getHp()) {
                e.drawCards(target, 1);
                e.recoverHp(owner, owner, 1, "jieyin_jie");
            }
            ctx.setFlag("handled", true);
        }
    }

    static boolean hasOtherAlive(com.sgsreplica.core.sgs.model.GameState st, Player owner) {
        return !otherAlive(st, owner).isEmpty();
    }

    static List<Player> otherAlive(com.sgsreplica.core.sgs.model.GameState st, Player owner) {
        List<Player> out = new ArrayList<>();
        for (Player p : st.getSeats()) {
            if (!p.isDead() && p.getSeatId() != owner.getSeatId()) {
                out.add(p);
            }
        }
        return out;
    }
}
