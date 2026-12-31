package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 装备 SpellId -> 通用 Skill 实例工厂：每件装备技能都通过 SkillEngine 的统一时机与排序调度。
 *
 * <p>依据 datapack spell_desc 与各装备 Lua（详见报告 docs/m3_2a_report.md 的文件:行号）。
 */
public final class EquipmentSkillFactory {
    public static final int SPELL_BAGUA = 16;
    public static final int SPELL_ZHUGE = 23;
    public static final int SPELL_CIXIONG = 24;
    public static final int SPELL_QINGGANG = 25;
    public static final int SPELL_QINGLONG = 26;
    public static final int SPELL_ZHANGBA = 27;
    public static final int SPELL_GUANSHI = 28;
    public static final int SPELL_FANGTIAN = 29;
    public static final int SPELL_QILIN = 30;
    public static final int SPELL_GUDING = 86;
    public static final int SPELL_ZHUQUE = 87;
    public static final int SPELL_TENGJIA = 88;
    public static final int SPELL_BAIYIN = 89;
    public static final int SPELL_RENWANG = 200;
    public static final int SPELL_HANBING = 201;

    private EquipmentSkillFactory() {
    }

    /** 按装备牌 SpellId 创建技能；纯坐骑修正与木牛流马返回 null（坐骑数值走 Equipment 修正字段）。 */
    public static Skill create(Card card) {
        if (card == null) {
            return null;
        }
        return switch (card.getSpellId()) {
            case SPELL_ZHUGE -> new LianNuSkill(card);
            case SPELL_CIXIONG -> new CixiongSkill(card);
            case SPELL_QINGGANG -> new QingGangSkill(card);
            case SPELL_QINGLONG -> new QingLongSkill(card);
            case SPELL_ZHANGBA -> new ZhangBaConvertSkill(card);
            case SPELL_GUANSHI -> new GuanShiSkill(card);
            case SPELL_FANGTIAN -> new FangTianSkill(card);
            case SPELL_QILIN -> new QiLinSkill(card);
            case SPELL_HANBING -> new HanBingSkill(card);
            case SPELL_GUDING -> new GuDingSkill(card);
            case SPELL_ZHUQUE -> new ZhuQueSkill(card);
            case SPELL_BAGUA -> new BaguaSkill(card);
            case SPELL_RENWANG -> new RenWangSkill(card);
            case SPELL_TENGJIA -> new TengJiaSkill(card);
            case SPELL_BAIYIN -> new BaiYinSkill(card);
            default -> null;
        };
    }

    /** 丈八转化杀实体构造：两红为红杀、两黑为黑杀、红黑混合为无色杀（UNKNOWN 花色不被仁王盾拦截）。 */
    public static Card buildVirtualShaFromMaterials(int virtualUid, Card a, Card b) {
        boolean redPair = a.isRed() && b.isRed();
        boolean blackPair = a.isBlack() && b.isBlack();
        Suit suit;
        if (redPair) {
            suit = a.getEffectiveSuit() != Suit.UNKNOWN ? a.getEffectiveSuit() : Suit.HEART;
        } else if (blackPair) {
            suit = a.getEffectiveSuit() != Suit.UNKNOWN ? a.getEffectiveSuit() : Suit.SPADE;
        } else {
            suit = Suit.UNKNOWN;
        }
        return Card.virtualSha(virtualUid, suit, "normal", List.of(a.getUid(), b.getUid()));
    }

    private static boolean confirmed(RequestDecision d) {
        return d != null && !d.getSelectedCardUids().isEmpty();
    }

    private static List<Card> distinctFromCandidates(List<Card> candidates, List<Integer> uids, int cap) {
        List<Card> out = new ArrayList<>();
        if (uids == null) {
            return out;
        }
        for (Integer uid : uids) {
            if (uid == null || out.stream().anyMatch(c -> c.getUid() == uid)) {
                continue;
            }
            Card found = null;
            for (Card c : candidates) {
                if (c.getUid() == uid) {
                    found = c;
                    break;
                }
            }
            if (found != null) {
                out.add(found);
                if (out.size() >= cap) {
                    break;
                }
            }
        }
        return out;
    }

    private abstract static class BaseEquipSkill extends AbstractSkill {
        protected final Card equipCard;

        BaseEquipSkill(Card equipCard, String name, Set<SkillTag> tags, int microPhase, TriggerTiming... timings) {
            super("equip:" + equipCard.getSpellId(), name, equipCard.getSpellId(), tags, microPhase, timings);
            this.equipCard = equipCard;
        }

        protected final boolean boundInPlace(SkillContext ctx) {
            Player owner = ctx.getOwner();
            if (owner == null || ctx.getBinding() == null || ctx.getBinding().getSlot() == null) {
                return false;
            }
            Optional<Equipment> eq = owner.getEquipment(ctx.getBinding().getSlot());
            return eq.isPresent() && eq.get().getCard().getUid() == equipCard.getUid();
        }
    }

    private static final class LianNuSkill extends BaseEquipSkill {
        LianNuSkill(Card c) {
            super(c, "诸葛连弩", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_LIMIT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return boundInPlace(ctx) && "sha_limit".equals(ctx.getPurpose())
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("unlimitedSha", true).setNumeric("shaLimit", Integer.MAX_VALUE);
        }
    }

    private static final class CixiongSkill extends BaseEquipSkill {
        CixiongSkill(Card c) {
            super(c, "雌雄双股剑", EnumSet.of(SkillTag.TRIGGERED), 20, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            Player target = ctx.getTarget();
            return boundInPlace(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                    && target != null && !target.isDead() && target.getSeatId() != owner.getSeatId()
                    && owner.getGender() > 0 && target.getGender() > 0 && owner.getGender() != target.getGender();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            Player target = ctx.getTarget();
            RequestDecision c0 = ctx.getEngine().askController(owner.getSeatId(),
                    Request.of(RequestType.CONFIRM, owner.getSeatId(), owner.getSeatId(), target.getSeatId(),
                            List.of(equipCardOf(ctx)), 0, 1, Map.of("purpose", "cixiong")));
            if (!confirmed(c0)) {
                return;
            }
            List<Card> hand = List.copyOf(target.getHand());
            RequestDecision d = ctx.getEngine().askController(target.getSeatId(),
                    Request.of(RequestType.CHOOSE_CARDS, target.getSeatId(), owner.getSeatId(), target.getSeatId(),
                            hand, 0, 1, Map.of("purpose", "cixiong_target")));
            Card chosen = target.getHand().isEmpty() ? null
                    : firstMatching(hand, d.getSelectedCardUids());
            if (chosen != null) {
                ctx.getEngine().discardPlayerCard(target, chosen, "cixiong_discard");
            } else {
                ctx.getEngine().drawCards(owner, 1);
            }
        }

        private Card equipCardOf(SkillContext ctx) {
            return ctx.getOwner().getEquipment(EquipSlot.WEAPON).map(Equipment::getCard).orElse(ctx.getCard());
        }
    }

    private static final class QingGangSkill extends BaseEquipSkill {
        QingGangSkill(Card c) {
            super(c, "青釭剑", EnumSet.of(SkillTag.LOCKED), 10, TriggerTiming.CARD_TARGET_SELECTED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return boundInPlace(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("ignoreArmor", true);
        }
    }

    private static final class QingLongSkill extends BaseEquipSkill {
        QingLongSkill(Card c) {
            super(c, "青龙偃月刀", EnumSet.of(SkillTag.TRIGGERED), 15, TriggerTiming.CARD_DODGED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            Player target = ctx.getTarget();
            if (!boundInPlace(ctx) || owner == null || target == null || target.isDead() || owner.isDead()) {
                return false;
            }
            return ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isSha()
                    && owner.getHand().stream().anyMatch(Card::isSha);
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            List<Card> shas = owner.getHand().stream().filter(Card::isSha).toList();
            RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                    Request.of(RequestType.SHA, owner.getSeatId(), owner.getSeatId(), ctx.getTarget().getSeatId(),
                            shas, 0, 1, Map.of("purpose", "qinglong")));
            Card chosen = firstMatching(shas, d.getSelectedCardUids());
            if (chosen != null) {
                ctx.getEngine().pushChaseSha(owner, ctx.getTarget(), chosen);
            }
        }
    }

    private static final class ZhangBaConvertSkill extends BaseEquipSkill {
        ZhangBaConvertSkill(Card c) {
            super(c, "丈八蛇矛", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.CARD_CONVERT);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            return boundInPlace(ctx) && owner != null && owner.getHand().size() >= 2
                    && ctx.getNumeric("convertSpellId", Card.SPELL_SHA) == Card.SPELL_SHA;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Object raw = ctx.getValues().get("conversions");
            List<Card> list = raw instanceof List<?> listRaw ? copyCards(listRaw) : new ArrayList<>();
            List<Card> hand = ctx.getOwner().getHand();
            int seq = 0;
            for (int i = 0; i < hand.size() && list.size() < 16; i++) {
                for (int j = i + 1; j < hand.size() && list.size() < 16; j++) {
                    list.add(buildVirtualShaFromMaterials(-800000 - (++seq), hand.get(i), hand.get(j)));
                }
            }
            ctx.put("conversions", list);
        }
    }

    private static final class GuanShiSkill extends BaseEquipSkill {
        GuanShiSkill(Card c) {
            super(c, "贯石斧", EnumSet.of(SkillTag.TRIGGERED), 15, TriggerTiming.CARD_DODGED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            Player target = ctx.getTarget();
            return boundInPlace(ctx) && owner != null && target != null && !target.isDead()
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isSha()
                    && costCandidates(ctx, owner).size() >= 2;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            Player target = ctx.getTarget();
            List<Card> pool = costCandidates(ctx, owner);
            RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                    Request.of(RequestType.CHOOSE_CARDS, owner.getSeatId(), owner.getSeatId(), target.getSeatId(),
                            pool, 0, 2, Map.of("purpose", "guanshi",
                                    "shaUid", String.valueOf(ctx.getCard().getUid()))));
            List<Card> chosen = distinctFromCandidates(pool, d.getSelectedCardUids(), 2);
            if (chosen.size() != 2) {
                return;
            }
            for (Card c : chosen) {
                ctx.getEngine().discardPlayerCard(owner, c, "guanshi_cost");
            }
            List<Card> sourceCards = ctx.getCards().isEmpty() ? List.of(ctx.getCard()) : List.copyOf(ctx.getCards());
            DamageContext dc = new DamageContext(target, owner, ctx.getNumeric("damageAmount", 1),
                    ctx.getCard().getNature(), ctx.getCard(), sourceCards, ctx.getBoolean("ignoreArmor"));
            ctx.setFlag("damageHandled", true);
            ctx.getEngine().dealDamage(dc);
        }

        private List<Card> costCandidates(SkillContext ctx, Player owner) {
            int selfWeaponUid = ctx.getBinding() != null ? ctx.getBinding().getEquipCardUid() : -1;
            List<Card> pool = new ArrayList<>(ctx.getEngine().cardsInHandAndEquip(owner));
            pool.removeIf(c -> c.getUid() == selfWeaponUid);
            return pool;
        }
    }

    private static final class FangTianSkill extends BaseEquipSkill {
        FangTianSkill(Card c) {
            super(c, "方天画戟", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.TARGET_MODIFY);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            return boundInPlace(ctx) && owner != null && "sha_target_limit".equals(ctx.getPurpose())
                    && ctx.getActor() != null && ctx.getActor().getSeatId() == owner.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isSha() && owner.getHand().size() == 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setNumeric("maxTargets", 3);
        }
    }

    private static final class QiLinSkill extends BaseEquipSkill {
        QiLinSkill(Card c) {
            super(c, "麒麟弓", EnumSet.of(SkillTag.TRIGGERED), 25, TriggerTiming.DAMAGE_AFTER);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            DamageContext dc = ctx.getDamage();
            return boundInPlace(ctx) && dc != null && dc.getVictim() != null && !dc.getVictim().isDead()
                    && dc.getSource() != null && dc.getSource().getSeatId() == owner.getSeatId()
                    && dc.getSourceCard() != null && dc.getSourceCard().isSha()
                    && !horseCards(dc.getVictim()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player victim = ctx.getDamage().getVictim();
            List<Card> horses = horseCards(victim);
            RequestDecision d = ctx.getEngine().askController(ctx.getOwnerSeatId(),
                    Request.of(RequestType.CHOOSE_CARDS, ctx.getOwnerSeatId(), ctx.getOwnerSeatId(), victim.getSeatId(),
                            horses, 0, 1, Map.of("purpose", "qilin")));
            Card chosen = firstMatching(horses, d.getSelectedCardUids());
            if (chosen == null) {
                return;
            }
            for (EquipSlot slot : List.of(EquipSlot.HORSE_PLUS, EquipSlot.HORSE_MINUS)) {
                Optional<Equipment> eq = victim.getEquipment(slot);
                if (eq.isPresent() && eq.get().getCard().getUid() == chosen.getUid()) {
                    ctx.getEngine().removeEquipment(victim, slot, "qilin", EquipDest.DISCARD, null);
                    return;
                }
            }
        }

        private List<Card> horseCards(Player victim) {
            List<Card> out = new ArrayList<>();
            victim.getEquipment(EquipSlot.HORSE_PLUS).ifPresent(e -> out.add(e.getCard()));
            victim.getEquipment(EquipSlot.HORSE_MINUS).ifPresent(e -> out.add(e.getCard()));
            return out;
        }
    }

    private static final class HanBingSkill extends BaseEquipSkill {
        HanBingSkill(Card c) {
            super(c, "寒冰剑", EnumSet.of(SkillTag.TRIGGERED), 10, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            DamageContext dc = ctx.getDamage();
            return boundInPlace(ctx) && dc != null && !dc.isPrevented()
                    && dc.getSource() != null && dc.getSource().getSeatId() == ctx.getOwnerSeatId()
                    && dc.getSourceCard() != null && dc.getSourceCard().isSha()
                    && dc.getVictim() != null && !ctx.getEngine().cardsInHandAndEquip(dc.getVictim()).isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player victim = ctx.getDamage().getVictim();
            List<Card> pool = ctx.getEngine().cardsInHandAndEquip(victim);
            RequestDecision d = ctx.getEngine().askController(ctx.getOwnerSeatId(),
                    Request.of(RequestType.CHOOSE_CARDS, ctx.getOwnerSeatId(), ctx.getOwnerSeatId(), victim.getSeatId(),
                            pool, 0, 2, Map.of("purpose", "hanbing")));
            List<Card> chosen = distinctFromCandidates(pool, d.getSelectedCardUids(), 2);
            if (!chosen.isEmpty() && chosen.size() == Math.min(2, pool.size())) {
                for (Card c : chosen) {
                    ctx.getEngine().discardPlayerCard(victim, c, "hanbing_discard");
                }
                ctx.getDamage().prevent();
            }
        }
    }

    private static final class GuDingSkill extends BaseEquipSkill {
        GuDingSkill(Card c) {
            super(c, "古锭刀", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            DamageContext dc = ctx.getDamage();
            return boundInPlace(ctx) && dc != null && !dc.isPrevented() && dc.getVictim() != null
                    && dc.getSource() != null && dc.getSource().getSeatId() == ctx.getOwnerSeatId()
                    && dc.getSourceCard() != null && dc.getSourceCard().isSha()
                    && dc.getVictim().getHand().isEmpty();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.getDamage().addAmount(1);
        }
    }

    private static final class ZhuQueSkill extends BaseEquipSkill {
        ZhuQueSkill(Card c) {
            super(c, "朱雀羽扇", EnumSet.of(SkillTag.ACTIVE), 20, TriggerTiming.CARD_USE_DECLARED);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            return boundInPlace(ctx) && ctx.getCard() != null && ctx.getCard().isSha()
                    && "normal".equals(ctx.getCard().getNature()) && ctx.getActor() != null
                    && ctx.getActor().getSeatId() == ctx.getOwnerSeatId();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            RequestDecision d = ctx.getEngine().askController(ctx.getOwnerSeatId(),
                    Request.of(RequestType.CONFIRM, ctx.getOwnerSeatId(), ctx.getOwnerSeatId(),
                            ctx.getActor().getSeatId(), List.of(ctx.getCard()), 0, 1, Map.of("purpose", "zhuque")));
            if (confirmed(d)) {
                ctx.setCard(ctx.getCard().withNature("fire"));
            }
        }
    }

    private static final class BaguaSkill extends BaseEquipSkill {
        BaguaSkill(Card c) {
            super(c, "八卦阵", EnumSet.of(SkillTag.TRIGGERED), 10, TriggerTiming.TARGET_RESPONSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            Player target = ctx.getTarget();
            return boundInPlace(ctx) && owner != null && target != null
                    && target.getSeatId() == owner.getSeatId() && !ctx.isIgnoreArmor()
                    && ctx.getBoolean("needsShan");
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            Player owner = ctx.getOwner();
            RequestDecision d = ctx.getEngine().askController(owner.getSeatId(),
                    Request.of(RequestType.CONFIRM, owner.getSeatId(), owner.getSeatId(), owner.getSeatId(),
                            List.of(equipCard), 0, 1, Map.of("purpose", "bagua")));
            if (confirmed(d) && ctx.getEngine().runBaguaJudge(owner, equipCard)) {
                ctx.setFlag("shanProvided", true).addNumeric("shanCount", 1);
            }
        }
    }

    private static final class RenWangSkill extends BaseEquipSkill {
        RenWangSkill(Card c) {
            super(c, "仁王盾", EnumSet.of(SkillTag.LOCKED), 20, TriggerTiming.CARD_TARGETING);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            Player target = ctx.getTarget();
            return boundInPlace(ctx) && target != null && target.getSeatId() == ctx.getOwnerSeatId()
                    && !ctx.isIgnoreArmor() && ctx.getCard() != null
                    && ctx.getCard().isSha() && ctx.getCard().isBlack();
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            ctx.setFlag("ineffective", true).put("ineffectiveReason", "renwang");
        }
    }

    private static final class TengJiaSkill extends BaseEquipSkill {
        TengJiaSkill(Card c) {
            super(c, "藤甲", EnumSet.of(SkillTag.LOCKED), 20,
                    TriggerTiming.CARD_TARGETING, TriggerTiming.DAMAGE_BEFORE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (!boundInPlace(ctx)) {
                return false;
            }
            if (ctx.getTiming() == TriggerTiming.CARD_TARGETING) {
                Player target = ctx.getTarget();
                Card card = ctx.getCard();
                if (target == null || target.getSeatId() != ctx.getOwnerSeatId()
                        || ctx.isIgnoreArmor() || card == null) {
                    return false;
                }
                return card.getSpellId() == Card.SPELL_NANMAN || card.getSpellId() == Card.SPELL_WANJIAN
                        || (card.isSha() && "normal".equals(card.getNature()));
            }
            DamageContext dc = ctx.getDamage();
            return dc != null && !dc.isPrevented() && !dc.isIgnoreArmor() && dc.getVictim() != null
                    && dc.getVictim().getSeatId() == ctx.getOwnerSeatId() && "fire".equals(dc.getNature());
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.CARD_TARGETING) {
                ctx.setFlag("ineffective", true).put("ineffectiveReason", "tengjia");
            } else if (ctx.getDamage() != null) {
                ctx.getDamage().addAmount(1);
            }
        }
    }

    private static final class BaiYinSkill extends BaseEquipSkill {
        BaiYinSkill(Card c) {
            super(c, "白银狮子", EnumSet.of(SkillTag.LOCKED), 40,
                    TriggerTiming.DAMAGE_BEFORE, TriggerTiming.EQUIP_LOSE);
        }

        @Override
        public boolean canTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.EQUIP_LOSE) {
                Card lost = ctx.getCard();
                return lost != null && lost.getSpellId() == SPELL_BAIYIN && !ctx.isIgnoreArmor()
                        && ctx.getActor() != null && ctx.getActor().getSeatId() == ctx.getOwnerSeatId()
                        && ctx.getBinding() != null && ctx.getBinding().getEquipCardUid() == lost.getUid();
            }
            DamageContext dc = ctx.getDamage();
            return dc != null && !dc.isPrevented() && !dc.isIgnoreArmor() && dc.getVictim() != null
                    && dc.getVictim().getSeatId() == ctx.getOwnerSeatId() && dc.getAmount() > 1;
        }

        @Override
        public void onTrigger(SkillContext ctx) {
            if (ctx.getTiming() == TriggerTiming.EQUIP_LOSE) {
                ctx.getEngine().healPlayer(ctx.getOwner(), 1);
            } else if (ctx.getDamage() != null) {
                ctx.getDamage().setAmount(1);
            }
        }
    }

    private static List<Card> copyCards(List<?> raw) {
        List<Card> out = new ArrayList<>();
        for (Object o : raw) {
            if (o instanceof Card c) {
                out.add(c);
            }
        }
        return out;
    }

    private static Card firstMatching(List<Card> pool, List<Integer> uids) {
        List<Card> list = distinctFromCandidates(pool, uids, 1);
        return list.isEmpty() ? null : list.get(0);
    }
}
