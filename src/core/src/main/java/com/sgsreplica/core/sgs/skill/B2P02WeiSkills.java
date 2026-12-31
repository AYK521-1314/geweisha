package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/** B2 第 2 包魏势力界将：717 奸雄、718 反馈、719 鬼才、720 刚烈、753 清俭、722 突袭、723 裸衣、724 遗计、692 洛神。 */
public final class B2P02WeiSkills {
    private B2P02WeiSkills() {
    }

    /** 717 界奸雄：受到伤害后（存活）可摸 1 张牌并获得造成此伤害的牌（二者同时执行，不可只拿不摸）。 */
    public static final class JianXiongJieSkill extends BaseGeneralSkill {
        public JianXiongJieSkill() {
            super(717, "奸雄", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        private List<Card> sourceCards(SkillContext ctx) {
            List<Card> raw = new ArrayList<>();
            if (ctx.getDamage() != null) {
                if (ctx.getDamage().getSourceCards() != null && !ctx.getDamage().getSourceCards().isEmpty()) {
                    raw.addAll(ctx.getDamage().getSourceCards());
                } else if (ctx.getDamage().getSourceCard() != null) {
                    raw.add(ctx.getDamage().getSourceCard());
                }
            }
            return distinctCardsByUid(raw);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && owner.getHp() > 0 && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askConfirm(ctx, "b2_jianxiong", owner, ctx.getCard())) {
                return;
            }
            e.drawCards(owner, 1);
            List<Card> taken = new ArrayList<>();
            for (Card c : sourceCards(ctx)) {
                List<Card> pile = e.getState().getDiscardPile();
                for (int i = 0; i < pile.size(); i++) {
                    if (pile.get(i).getUid() == c.getUid()) {
                        Card real = pile.remove(i);
                        real.clearConvertView();
                        owner.getHand().add(real);
                        taken.add(real);
                        break;
                    }
                }
            }
            if (!taken.isEmpty()) {
                e.getSkillEngine().notifyCardGained(owner, taken, "jianxiong_jie");
            }
        }
    }

    /** 718 界反馈：每受到 1 点伤害后（存活）可获得伤害来源的 1 张手牌或装备牌。 */
    public static final class FanKuiJieSkill extends BaseGeneralSkill {
        public FanKuiJieSkill() {
            super(718, "反馈", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && owner.getHp() > 0 && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            Player source = ctx.getDamage().getSource();
            if (source == null || source.getSeatId() == owner.getSeatId()) {
                return;
            }
            int times = Math.max(1, ctx.getDamage().getAmount());
            for (int i = 0; i < times; i++) {
                if (owner.isDead() || owner.getHp() <= 0 || source.isDead()) {
                    break;
                }
                List<Card> pool = e.cardsInHandAndEquip(source);
                if (pool.isEmpty()) {
                    break;
                }
                if (!askConfirm(ctx, "b2_fankui", source, pool.get(0))) {
                    continue;
                }
                List<Card> picked = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_fankui_card", pool, 1, 1);
                if (!picked.isEmpty()) {
                    B2P02Support.gainCardFrom(e, owner, source, picked.get(0), "fankui_jie");
                }
            }
        }
    }

    /** 719 界鬼才独立形态：判定牌生效前可打出 1 张手牌或装备牌代替判定牌（装备区牌可改判）。 */
    public static final class GuiCaiJieStandaloneSkill extends BaseGeneralSkill {
        public GuiCaiJieStandaloneSkill() {
            super(719, "鬼才", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.JUDGE_REPLACE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getJudge() != null
                    && !ctx.getJudge().hasReplacedBy(owner.getSeatId())
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            List<Card> pool = e.cardsInHandAndEquip(owner);
            if (!askConfirm(ctx, "b2_guicai", ctx.getJudge().getOwner(), pool.get(0))) {
                return;
            }
            List<Card> picked = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_guicai_card", pool, 1, 1);
            if (picked.isEmpty()) {
                return;
            }
            Card c = picked.get(0);
            if (owner.getHand().remove(c)) {
                ctx.getJudge().replaceJudgeCard(c, owner.getSeatId());
                e.getSkillEngine().notifyCardLost(owner, List.of(c), "guicai_jie");
                return;
            }
            for (EquipSlot slot : EquipSlot.values()) {
                Optional<Equipment> eq = owner.getEquipment(slot);
                if (eq.isPresent() && eq.get().getCard().getUid() == c.getUid()) {
                    if (e.removeEquipment(owner, slot, "guicai_jie", EquipDest.DETACHED, null).isPresent()) {
                        e.getSkillEngine().syncEquipmentSkills();
                        ctx.getJudge().replaceJudgeCard(c, owner.getSeatId());
                    }
                    break;
                }
            }
        }
    }

    /** 720 界刚烈：每受 1 点伤害后（存活）可判定，红对来源造成 1 伤，黑弃其 1 张牌（无牌无操作）。 */
    public static final class GangLieJieSkill extends BaseGeneralSkill {
        public GangLieJieSkill() {
            super(720, "刚烈", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && owner.getHp() > 0 && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            Player source = ctx.getDamage().getSource();
            int times = Math.max(1, ctx.getDamage().getAmount());
            for (int i = 0; i < times; i++) {
                if (owner.isDead() || owner.getHp() <= 0) {
                    break;
                }
                if (!askConfirm(ctx, "b2_ganglie", source != null ? source : owner, ctx.getCard())) {
                    continue;
                }
                JudgeRunner.Result r = e.runSkillJudge(owner, ctx.getDamage().getSourceCard(), "ganglie_jie",
                        (flip, o) -> flip != null && flip.isRed());
                if (source == null || source.isDead()) {
                    continue;
                }
                if (r.success()) {
                    e.dealDamage(source, owner, 1);
                } else {
                    List<Card> pool = e.cardsInHandAndEquip(source);
                    if (!pool.isEmpty()) {
                        List<Card> drop = B2P02Support.chooseAnyCards(e, owner.getSeatId(),
                                "b2_ganglie_drop", pool, 1, 1);
                        for (Card c : drop) {
                            e.discardPlayerCardBy(owner, source, c, "ganglie_jie_drop");
                        }
                    }
                }
            }
        }
    }

    /** 753 清俭：每回合限 1 次摸牌阶段外获得牌后，可展示任意张牌交给其他角色，每种类别令当前回合角色手牌上限 +1。 */
    public static final class QingJianSkill extends BaseGeneralSkill {
        public QingJianSkill() {
            super(753, "清俭", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_GAINED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getState().getPhase() != Phase.DRAW
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getCards() != null && !ctx.getCards().isEmpty()
                    && ctx.getState().getGlobalMark("tm:b2QjUsed:" + owner.getSeatId()) == 0
                    && !ctx.getEngine().cardsInHandAndEquip(owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (!askConfirm(ctx, "b2_qingjian", owner, anchorCard(ctx, owner))) {
                return;
            }
            List<Card> pool = e.cardsInHandAndEquip(owner);
            List<Card> show = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_qingjian_cards",
                    pool, 1, pool.size());
            if (show.isEmpty()) {
                return;
            }
            List<Player> others = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId()) {
                    others.add(p);
                }
            }
            if (others.isEmpty()) {
                return;
            }
            List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_qingjian_target",
                    others, 1, 1, false);
            Player to = seats.isEmpty() ? others.get(0) : e.getState().getSeatById(seats.get(0));
            java.util.Set<String> kinds = new java.util.HashSet<>();
            int givenCnt = 0;
            for (Card c : show) {
                if (B2P02Support.gainCardFrom(e, to, owner, c, "qingjian_give")) {
                    kinds.add(YinLeiSupport.cardKind(c));
                    givenCnt++;
                }
            }
            if (givenCnt > 0) {
                ctx.getState().setGlobalMark("tm:b2QjUsed:" + owner.getSeatId(), 1);
                Player curTurn = ctx.getState().getCurrentPlayer();
                if (curTurn != null && !kinds.isEmpty()) {
                    YinLeiSupport.addExtraHandLimit(ctx.getState(), curTurn.getSeatId(), kinds.size());
                }
            }
        }
    }

    /** 722 界突袭：摸牌阶段可少摸任意张牌并获得等量的其他角色各 1 张手牌（各目标不重复）。 */
    public static final class TuXiJieSkill extends BaseGeneralSkill {
        public TuXiJieSkill() {
            super(722, "突袭", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DRAW_BUFFER);
        }

        private List<Player> hasHandOthers(GameEngine e, Player owner) {
            List<Player> out = new ArrayList<>();
            for (Player p : e.getState().getSeats()) {
                if (!p.isDead() && p.getSeatId() != owner.getSeatId() && !p.getHand().isEmpty()) {
                    out.add(p);
                }
            }
            return out;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && ctx.getState().getPhase() == Phase.DRAW
                    && ctx.getState().getCurrentPlayer() != null
                    && ctx.getState().getCurrentPlayer().getSeatId() == owner.getSeatId()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getNumeric("count", 0) > 0
                    && ctx.getState().getGlobalMark("tm:b2TuXiDone:" + owner.getSeatId()) == 0
                    && !hasHandOthers(ctx.getEngine(), owner).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            ctx.getState().setGlobalMark("tm:b2TuXiDone:" + owner.getSeatId(), 1);
            if (!askConfirm(ctx, "b2_tuxi", owner, anchorCard(ctx, owner))) {
                return;
            }
            List<Player> pool = hasHandOthers(e, owner);
            int maxK = Math.min(ctx.getNumeric("count", 2), pool.size());
            List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_tuxi_seats",
                    pool, 1, maxK, true);
            int taken = 0;
            for (Integer sid : seats) {
                Player target = e.getState().getSeatById(sid);
                if (target == null || target.isDead() || target.getHand().isEmpty()) {
                    continue;
                }
                Card c = target.getHand().get(e.nextRandomInt(target.getHand().size()));
                if (B2P02Support.gainCardFrom(e, owner, target, c, "tuxi_jie")) {
                    taken++;
                }
            }
            if (taken > 0) {
                ctx.addNumeric("count", -taken);
            }
        }
    }

    /** 723 界裸衣：摸牌阶段亮 3 张取基本/武器/决斗并放弃摸牌获得增伤 buff（直到下回合开始，跨翻面保留）或正常摸牌。 */
    public static final class LuoYiJieSkill extends BaseGeneralSkill {
        public LuoYiJieSkill() {
            super(723, "裸衣", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_DRAW_START, TriggerTiming.DAMAGE_BEFORE, TriggerTiming.TURN_START);
        }

        private String buffKey(int seatId) {
            return "b2LuoYi:" + seatId;
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                return owner != null && ctx.getActor() != null
                        && ctx.getActor().getSeatId() == owner.getSeatId()
                        && ctx.getState().getGlobalMark(buffKey(owner.getSeatId())) > 0;
            }
            if (!aliveOwner(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                DamageContext d = ctx.getDamage();
                return d != null && d.getSource() != null
                        && d.getSource().getSeatId() == owner.getSeatId()
                        && d.getSourceCard() != null
                        && (d.getSourceCard().isSha() || d.getSourceCard().getSpellId() == Card.SPELL_JUEDOU)
                        && ctx.getState().getGlobalMark(buffKey(owner.getSeatId())) > 0;
            }
            return ctx.getPhase() == Phase.DRAW && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()
                    && !ctx.getEngine().peekDrawPileTop(1).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.TURN_START) {
                ctx.getState().removeGlobalMark(buffKey(owner.getSeatId()));
                return;
            }
            if (ctx.getTiming() == TriggerTiming.DAMAGE_BEFORE) {
                ctx.getDamage().setAmount(ctx.getDamage().getAmount() + 1);
                return;
            }
            if (!askConfirm(ctx, "b2_luoyi", owner, anchorCard(ctx, owner))) {
                return;
            }
            List<Card> revealed = e.revealFromDrawPile(3);
            List<Card> gained = new ArrayList<>();
            List<Card> dropped = new ArrayList<>();
            for (Card c : revealed) {
                EquipSlot slot = c.equipSlotOrNull();
                boolean basic = !c.isTrick() && slot == null;
                boolean weapon = slot == EquipSlot.WEAPON;
                boolean duel = c.getOriginalSpellId() == Card.SPELL_JUEDOU || c.getSpellId() == Card.SPELL_JUEDOU;
                if (basic || weapon || duel) {
                    gained.add(c);
                } else {
                    dropped.add(c);
                }
            }
            for (Card d : dropped) {
                if (!ctx.getState().getDiscardPile().contains(d)) {
                    ctx.getState().getDiscardPile().add(d);
                }
            }
            if (!gained.isEmpty()) {
                owner.getHand().addAll(gained);
                e.getSkillEngine().notifyCardGained(owner, gained, "luoyi_jie");
            }
            ctx.setFlag("skipDraw", true);
            ctx.getState().setGlobalMark(buffKey(owner.getSeatId()), 1);
        }
    }

    /** 724 界遗计：每受 1 点伤害后（存活）摸 2 张，可将至多 2 张手牌交给 1~2 名其他角色。 */
    public static final class YiJiJieSkill extends BaseGeneralSkill {
        public YiJiJieSkill() {
            super(724, "遗计", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            return aliveOwner(ctx) && owner.getHp() > 0 && ctx.getDamage() != null
                    && ctx.getDamage().getVictim() != null
                    && ctx.getDamage().getVictim().getSeatId() == owner.getSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            int times = Math.max(1, ctx.getDamage().getAmount());
            for (int i = 0; i < times && !owner.isDead() && owner.getHp() > 0; i++) {
                if (!askConfirm(ctx, "b2_yiji", owner, ctx.getCard())) {
                    continue;
                }
                e.drawCards(owner, 2);
                if (owner.getHand().isEmpty()) {
                    continue;
                }
                List<Player> others = new ArrayList<>();
                for (Player p : e.getState().getSeats()) {
                    if (!p.isDead() && p.getSeatId() != owner.getSeatId()) {
                        others.add(p);
                    }
                }
                if (others.isEmpty()) {
                    continue;
                }
                List<Integer> seats = B2P02Support.chooseSeatsB2(e, owner.getSeatId(), "b2_yiji_seats",
                        others, 1, Math.min(2, others.size()), false);
                if (seats.isEmpty()) {
                    continue;
                }
                List<Card> give = B2P02Support.chooseAnyCards(e, owner.getSeatId(), "b2_yiji_cards",
                        List.copyOf(owner.getHand()), Math.min(seats.size(), owner.getHand().size()),
                        Math.min(2, owner.getHand().size()));
                for (int k = 0; k < give.size() && k < seats.size(); k++) {
                    Player to = e.getState().getSeatById(seats.get(k));
                    if (to != null && !to.isDead()) {
                        B2P02Support.gainCardFrom(e, to, owner, give.get(k), "yiji_give");
                    }
                }
            }
        }
    }

    /** 692 界洛神：准备阶段可判定，黑色判定牌生效后获得（本回合不计手牌上限，按具体牌记录），黑色可重复。 */
    public static final class LuoShenJieSkill extends BaseGeneralSkill {
        public LuoShenJieSkill() {
            super(692, "洛神", EnumSet.of(SkillTag.TRIGGERED), 20,
                    TriggerTiming.PHASE_START, TriggerTiming.B2_HAND_LIMIT_COUNT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                if (owner == null || owner.isDead()) {
                    return false;
                }
                for (Card c : owner.getHand()) {
                    if (ctx.getState().getGlobalMark("tm:b2LsCard:" + c.getUid()) > 0) {
                        return true;
                    }
                }
                return false;
            }
            return aliveOwner(ctx) && ctx.getPhase() == Phase.PREPARE && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == owner.getSeatId()
                    && !ctx.getEngine().peekDrawPileTop(1).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ownerOf(ctx);
            GameEngine e = ctx.getEngine();
            if (ctx.getTiming() == TriggerTiming.B2_HAND_LIMIT_COUNT) {
                int exempt = 0;
                for (Card c : owner.getHand()) {
                    if (ctx.getState().getGlobalMark("tm:b2LsCard:" + c.getUid()) > 0) {
                        exempt++;
                    }
                }
                ctx.addNumeric("countedHand", -exempt);
                return;
            }
            if (!askConfirm(ctx, "b2_luoshen", owner, anchorCard(ctx, owner))) {
                return;
            }
            for (int i = 0; i < 128 && !owner.isDead(); i++) {
                JudgeRunner.Result r = e.runSkillJudge(owner, null, "luoshen_jie",
                        (flip, o) -> flip != null && flip.isBlack());
                Card eff = r.effectiveFlipped();
                if (!r.success() || eff == null) {
                    break;
                }
                boolean taken = false;
                List<Card> pile = e.getState().getDiscardPile();
                for (int k = 0; k < pile.size(); k++) {
                    if (pile.get(k).getUid() == eff.getUid()) {
                        Card real = pile.remove(k);
                        real.clearConvertView();
                        owner.getHand().add(real);
                        e.getSkillEngine().notifyCardGained(owner, List.of(real), "luoshen_jie");
                        ctx.getState().setGlobalMark("tm:b2LsCard:" + real.getUid(), 1);
                        taken = true;
                        break;
                    }
                }
                if (!taken) {
                    break;
                }
            }
        }
    }
}
