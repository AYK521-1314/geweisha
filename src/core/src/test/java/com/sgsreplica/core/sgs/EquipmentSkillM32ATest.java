package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.rule.TrickRules;
import com.sgsreplica.core.sgs.skill.EquipmentSkillFactory;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M3-2A 装备技能：T2 全 15 装备 + 坐骑/宝物槽的正向与边界测试（含补充 B 青釭与白银/藤甲组合）。 */
class EquipmentSkillM32ATest {

    private static Card equipCard(String name, int uid) {
        return Card.of(uid, name, Suit.DIAMOND, 5);
    }

    private static void putEquip(GameEngine e, Player p, Card card) {
        p.getHand().removeIf(c -> c.getUid() == card.getUid());
        p.equip(TrickRules.toEquipment(card));
        e.getSkillEngine().syncEquipmentSkills();
    }

    private static long countInDiscard(GameEngine e, int uid) {
        return e.getState().getDiscardPile().stream().filter(c -> c.getUid() == uid).count();
    }

    private static long countEvent(GameEngine e, EventType type) {
        return e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == type).count();
    }

    private static void passAll(GameEngine e) {
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
    }

    private static List<Player> others(GameEngine e, Player actor) {
        List<Player> out = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            if (p.getSeatId() != actor.getSeatId()) {
                out.add(p);
            }
        }
        return out;
    }

    @Test
    void weaponRangesAndSlotMappingsCoverAllElevenWeapons() {
        String[][] spec = {
            {"诸葛连弩", "23", "1"}, {"雌雄双股剑", "24", "2"}, {"青釭剑", "25", "2"},
            {"青龙偃月刀", "26", "3"}, {"丈八蛇矛", "27", "3"}, {"贯石斧", "28", "3"},
            {"方天画戟", "29", "4"}, {"麒麟弓", "30", "5"}, {"寒冰剑", "201", "2"},
            {"古锭刀", "86", "2"}, {"朱雀羽扇", "87", "4"}
        };
        for (String[] row : spec) {
            Card c = equipCard(row[0], Integer.parseInt(row[1]) * 10);
            assertEquals(3, c.getTypeId(), row[0] + " TypeID=3");
            assertEquals(Integer.parseInt(row[1]), c.getSpellId(), row[0] + " SpellId");
            assertEquals(Integer.parseInt(row[2]), TrickRules.weaponRangeOf(c), row[0] + " 范围");
            assertEquals(EquipSlot.WEAPON, c.equipSlotOrNull());
        }
        String[] armors = {"八卦阵", "仁王盾", "藤甲", "白银狮子"};
        for (String name : armors) {
            assertEquals(EquipSlot.ARMOR, equipCard(name, 999).equipSlotOrNull(), name + " 防具槽");
        }
    }

    @Test
    void lianNuAllowsMultipleShaAndBoundaryWithoutIt() {
        GameEngine e = M31Support.cleanStackGame(11001L, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        target.setHp(4);
        putEquip(e, actor, equipCard("诸葛连弩", 23001));
        Card s1 = TestSupport.addCard(actor, 23002, "杀", Suit.SPADE, 3);
        TestSupport.addCard(actor, 23003, "杀", Suit.CLUB, 4);
        e.playCard(s1.getUid(), List.of(target.getSeatId()));
        assertEquals(3, target.getHp(), "连弩第一杀命中");
        e.playCard(23003, List.of(target.getSeatId()));
        assertEquals(2, target.getHp(), "连弩允许第二杀且命中");
        assertEquals(2, actor.getTurnFlags().getShaUsed());

        GameEngine plain = M31Support.cleanStackGame(11002L, Phase.PLAY);
        Player p2 = plain.getState().getCurrentPlayer();
        Player t2 = others(plain, p2).get(0);
        t2.setHp(4);
        TestSupport.addCard(p2, 23101, "杀", Suit.SPADE, 3);
        TestSupport.addCard(p2, 23102, "杀", Suit.SPADE, 4);
        plain.playCard(23101, List.of(t2.getSeatId()));
        assertThrows(IllegalStateException.class,
                () -> plain.playCard(23102, List.of(t2.getSeatId())));
        assertEquals(1, p2.getTurnFlags().getShaUsed(), "无连弩第二杀预检拒绝且计数不变");
    }

    @Test
    void ciXiongTargetDiscardBranchAndOwnerDrawBranch() {
        GameEngine e = genderGame(11003L, 2);
        Player owner = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        putEquip(e, owner, equipCard("雌雄双股剑", 24001));
        Card sha = TestSupport.addCard(owner, 24002, "杀", Suit.HEART, 6);
        Card drop = TestSupport.addCard(target, 24003, "闪电", Suit.SPADE, 1);
        e.setController(owner.getSeatId(), (st, req) -> req.getType() == RequestType.CONFIRM
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        e.setController(target.getSeatId(), (st, req) -> req.getContext().get("purpose")
                .equals("cixiong_target") ? RequestDecision.ofCard(drop.getUid()) : RequestDecision.pass());
        int ownerHandBefore = owner.getHand().size() - 1;
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertTrue(target.isDead() || !target.getHand().contains(drop), "防守方选择弃 1 张手牌");

        GameEngine e2 = genderGame(11004L, 2);
        Player owner2 = e2.getState().getCurrentPlayer();
        Player target2 = e2.getState().getSeatById(2);
        putEquip(e2, owner2, equipCard("雌雄双股剑", 24011));
        Card sha2 = TestSupport.addCard(owner2, 24012, "杀", Suit.HEART, 6);
        TestSupport.addCard(target2, 24013, "桃", Suit.HEART, 3);
        e2.setController(owner2.getSeatId(), (st, req) -> req.getType() == RequestType.CONFIRM
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        int beforeDraw = owner2.getHand().size() - 1;
        e2.playCard(sha2.getUid(), List.of(target2.getSeatId()));
        assertEquals(beforeDraw + 1, owner2.getHand().size(), "目标不弃则进攻方摸 1（忽略杀本身）");
        assertTrue(ownerHandBefore >= 0);
    }

    @Test
    void ciXiongBoundarySameGenderDoesNotTrigger() {
        GameEngine e = M31Support.cleanStackGame(11005L, Phase.PLAY);
        passAll(e);
        Player owner = e.getState().getCurrentPlayer();
        Player target = others(e, owner).get(0);
        putEquip(e, owner, equipCard("雌雄双股剑", 24021));
        Card sha = TestSupport.addCard(owner, 24022, "杀", Suit.HEART, 6);
        List<Request> seen = new ArrayList<>();
        e.setController(owner.getSeatId(), (st, req) -> {
            seen.add(req);
            return RequestDecision.pass();
        });
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertTrue(seen.stream().noneMatch(r -> "cixiong".equals(r.getContext().get("purpose"))),
                "同性目标不发起雌雄确认");
    }

    private static GameEngine genderGame(long seed, int femaleSeatId) {
        GameEngine e = new GameEngine(com.sgsreplica.core.sgs.flow.GameConfig.standard5(seed));
        List<Hero> heroes = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            heroes.add(new Hero(i, "武将" + i, 4, List.of(), i == femaleSeatId ? 2 : 1, 2));
        }
        e.initGame(heroes, TestSupport.mixedDeck(200));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setPhase(Phase.PLAY);
        return e;
    }

    @Test
    void qingGangPlusRenWangIgnoresArmorBlackShaHits() {
        GameEngine e = M31Support.cleanStackGame(11006L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, actor, equipCard("青釭剑", 25001));
        putEquip(e, target, equipCard("仁王盾", 25002));
        Card blackSha = TestSupport.addCard(actor, 25003, "杀", Suit.SPADE, 7);
        int hp = target.getHp();
        e.playCard(blackSha.getUid(), List.of(target.getSeatId()));
        assertEquals(hp - 1, target.getHp(), "补充B：青釭+仁王盾黑杀照常命中");
        assertFalse(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.CARD_INEFFECTIVE));
    }

    @Test
    void renWangBlocksBlackShaButNotRedOrColorless() {
        GameEngine e = M31Support.cleanStackGame(11007L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, target, equipCard("仁王盾", 20001));
        Card blackSha = TestSupport.addCard(actor, 20002, "杀", Suit.CLUB, 5);
        int hp = target.getHp();
        e.playCard(blackSha.getUid(), List.of(target.getSeatId()));
        assertEquals(hp, target.getHp(), "仁王盾挡黑杀");
        assertEquals(1L, countEvent(e, EventType.CARD_INEFFECTIVE));

        GameEngine e2 = M31Support.cleanStackGame(11008L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player t2 = others(e2, a2).get(0);
        putEquip(e2, t2, equipCard("仁王盾", 20011));
        Card redSha = TestSupport.addCard(a2, 20012, "杀", Suit.HEART, 6);
        e2.playCard(redSha.getUid(), List.of(t2.getSeatId()));
        assertEquals(hp - 1, t2.getHp(), "红杀不被仁王盾挡");

        GameEngine e3 = M31Support.cleanStackGame(11009L, Phase.PLAY);
        passAll(e3);
        Player a3 = e3.getState().getCurrentPlayer();
        Player t3 = others(e3, a3).get(0);
        putEquip(e3, t3, equipCard("仁王盾", 20021));
        Card colorless = Card.virtualSha(-77, Suit.UNKNOWN, "normal", List.of(9001, 9002));
        assertFalse(colorless.isBlack(), "Suit.UNKNOWN 无色杀不判黑");
        assertFalse(e3.checkCardTargetIneffective(a3, t3, colorless, "sha", false)
                .getBoolean("ineffective"), "Suit.UNKNOWN 无色杀不被仁王盾拦截");
    }

    @Test
    void qingGangPlusTengJiaNormalBypassAndFireNoBonus() {
        GameEngine e = M31Support.cleanStackGame(11010L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, actor, equipCard("青釭剑", 25011));
        putEquip(e, target, equipCard("藤甲", 25012));
        Card normal = TestSupport.addCard(actor, 25013, "杀", Suit.SPADE, 8);
        int hpBefore = target.getHp();
        e.playCard(normal.getUid(), List.of(target.getSeatId()));
        assertEquals(hpBefore - 1, target.getHp(), "青釭普通杀压藤甲普通杀免疫");

        GameEngine e2 = M31Support.cleanStackGame(11011L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player t2 = others(e2, a2).get(0);
        putEquip(e2, a2, equipCard("青釭剑", 25021));
        putEquip(e2, t2, equipCard("藤甲", 25022));
        Card fire = TestSupport.addCard(a2, 25023, "火杀", Suit.HEART, 4);
        int hpBefore2 = t2.getHp();
        e2.playCard(fire.getUid(), List.of(t2.getSeatId()));
        assertEquals(hpBefore2 - 1, t2.getHp(), "青釭火杀压藤甲：只受 1 点不受藤甲+1");
    }

    @Test
    void tengJiaNormalShaAndAoeImmunity() {
        GameEngine e = M31Support.cleanStackGame(11012L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, target, equipCard("藤甲", 88001));
        int hp0 = target.getHp();
        Card normal = TestSupport.addCard(actor, 88002, "杀", Suit.HEART, 2);
        e.playCard(normal.getUid(), List.of(target.getSeatId()));
        assertEquals(hp0, target.getHp(), "普通杀对藤甲无效");

        Card nanman = TestSupport.addCard(actor, 88003, "南蛮入侵", Suit.SPADE, 13);
        e.playCard(nanman.getUid(), List.of(target.getSeatId()));
        assertEquals(hp0, target.getHp(), "南蛮对藤甲无效");

        Card wanjian = TestSupport.addCard(actor, 88004, "万箭齐发", Suit.HEART, 1);
        e.playCard(wanjian.getUid(), List.of(target.getSeatId()));
        assertEquals(hp0, target.getHp(), "万箭对藤甲无效");
        long ineffectives = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.CARD_INEFFECTIVE).count();
        assertEquals(3L, ineffectives, "三张牌各发一次目标无效事件");
    }

    @Test
    void tengJiaFirePlusOneAndChainPropagationAndDirectFire() {
        GameEngine e = M31Support.cleanStackGame(11013L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player t1 = others(e, actor).get(0);
        Player t2 = others(e, actor).get(1);
        Player t3 = others(e, actor).get(2);
        putEquip(e, t1, equipCard("藤甲", 88011));
        t1.setChained(true);
        t2.setChained(true);
        // 直伤 nature="fire"：拍板 3 的直伤模拟覆盖藤甲+1 与铁索传导
        int h1 = t1.getHp();
        int h2 = t2.getHp();
        int h3 = t3.getHp();
        e.dealDamage(new com.sgsreplica.core.sgs.skill.DamageContext(t1, actor, 1, "fire",
                Card.of(88012, "火杀", Suit.HEART, 7)));
        assertEquals(h1 - 2, t1.getHp(), "藤甲火伤 1+1=2");
        assertEquals(h2 - 2, t2.getHp(), "铁索传导传导修正后 2 点给连环下家");
        assertEquals(h3, t3.getHp(), "未连环者不受传导");
        assertFalse(t1.isChained() || t2.isChained(), "铁索目标传导后重置连环");

        GameEngine plain = M31Support.cleanPlayGame(11014L);
        Player a2 = plain.getState().getCurrentPlayer();
        Player t4 = others(plain, a2).get(0);
        putEquip(plain, t4, equipCard("藤甲", 88021));
        Card fire = TestSupport.addCard(a2, 88022, "火杀", Suit.DIAMOND, 5);
        int h4 = t4.getHp();
        plain.playCard(fire.getUid(), List.of(t4.getSeatId()));
        assertEquals(h4 - 2, t4.getHp(), "火杀牌走结算栈同样触发藤甲+1");
    }

    @Test
    void zhuQueConvertsNormalShaToFireAndBoundaryDecline() {
        GameEngine e = M31Support.cleanStackGame(11015L, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, actor, equipCard("朱雀羽扇", 87001));
        putEquip(e, target, equipCard("藤甲", 87002));
        Card normal = TestSupport.addCard(actor, 87003, "杀", Suit.SPADE, 3);
        e.setController(actor.getSeatId(), (st, req) -> req.getType() == RequestType.CONFIRM
                && "zhuque".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        int hpZ = target.getHp();
        e.playCard(normal.getUid(), List.of(target.getSeatId()));
        assertEquals(hpZ - 2, target.getHp(), "朱雀火杀不被藤甲免疫且触发火伤+1：受 2 点");

        GameEngine e2 = M31Support.cleanStackGame(11016L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player t2 = others(e2, a2).get(0);
        putEquip(e2, a2, equipCard("朱雀羽扇", 87011));
        putEquip(e2, t2, equipCard("藤甲", 87012));
        Card normal2 = TestSupport.addCard(a2, 87013, "杀", Suit.SPADE, 3);
        int hpZ2 = t2.getHp();
        e2.playCard(normal2.getUid(), List.of(t2.getSeatId()));
        assertEquals(hpZ2, t2.getHp(), "边界：拒绝朱雀转化则普通杀仍被藤甲免疫");
    }

    @Test
    void fangTianLastHandCardHitsThreeTargetsAndBoundaryExtraCard() {
        GameEngine e = M31Support.cleanStackGame(11017L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        List<Player> ts = others(e, actor);
        putEquip(e, actor, equipCard("方天画戟", 29001));
        Card sha = TestSupport.addCard(actor, 29002, "杀", Suit.HEART, 9);
        List<Integer> tids = List.of(ts.get(0).getSeatId(), ts.get(1).getSeatId(), ts.get(2).getSeatId());
        int[] beforeHp = {ts.get(0).getHp(), ts.get(1).getHp(), ts.get(2).getHp()};
        e.playCard(sha.getUid(), tids);
        for (int i = 0; i < 3; i++) {
            assertEquals(beforeHp[i] - 1, ts.get(i).getHp(), "方天最后一张手牌杀可指定 3 目标且全中");
        }

        GameEngine e2 = M31Support.cleanStackGame(11018L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        List<Player> ts2 = others(e2, a2);
        putEquip(e2, a2, equipCard("方天画戟", 29011));
        Card sha2 = TestSupport.addCard(a2, 29012, "杀", Suit.HEART, 9);
        TestSupport.addCard(a2, 29013, "闪", Suit.HEART, 2);
        List<Integer> three = List.of(ts2.get(0).getSeatId(), ts2.get(1).getSeatId(), ts2.get(2).getSeatId());
        assertThrows(IllegalArgumentException.class, () -> e2.playCard(sha2.getUid(), three));
        assertTrue(a2.getHand().contains(sha2), "超目标数预检失败不移除手牌");
        assertEquals(0, a2.getTurnFlags().getShaUsed());
    }

    @Test
    void qiLinDiscardsChosenHorseAfterDamageAndBoundary() {
        GameEngine e = M31Support.cleanStackGame(11019L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player victim = others(e, actor).get(0);
        putEquip(e, actor, equipCard("麒麟弓", 30001));
        Card hp1 = equipCard("赤兔", 30002);
        Card hp2 = new Card(30003, 21, 21, "的卢", Suit.HEART, 2, 6, 0, false, null);
        putEquip(e, victim, hp1);
        putEquip(e, victim, hp2);
        Card sha = TestSupport.addCard(actor, 30004, "杀", Suit.SPADE, 2);
        e.setController(actor.getSeatId(), (st, req) -> "qilin".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(hp1.getUid()) : RequestDecision.pass());
        int hpQ = victim.getHp();
        e.playCard(sha.getUid(), List.of(victim.getSeatId()));
        assertEquals(hpQ - 1, victim.getHp(), "麒麟弓伤害照常结算");
        assertTrue(victim.getEquipment(EquipSlot.HORSE_MINUS).isEmpty(), "指定 -1 马被弃置");
        assertTrue(victim.getEquipment(EquipSlot.HORSE_PLUS).isPresent(), "+1 马保留");
        assertEquals(1L, countInDiscard(e, hp1.getUid()), "被弃坐骑入弃牌堆一次");

        GameEngine e2 = M31Support.cleanStackGame(11020L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player v2 = others(e2, a2).get(0);
        putEquip(e2, a2, equipCard("麒麟弓", 30011));
        List<Request> seen = new ArrayList<>();
        e2.setController(a2.getSeatId(), (st, req) -> {
            seen.add(req);
            return RequestDecision.pass();
        });
        Card sha2 = TestSupport.addCard(a2, 30012, "杀", Suit.SPADE, 2);
        int hpQ2 = v2.getHp();
        e2.playCard(sha2.getUid(), List.of(v2.getSeatId()));
        assertEquals(hpQ2 - 1, v2.getHp(), "无坐骑目标：无马可弃但伤害生效");
        assertTrue(seen.stream().noneMatch(r -> "qilin".equals(r.getContext().get("purpose"))));
    }

    @Test
    void guanShiDiscardsTwoCardsAfterDodgeAndBoundaryWeaponExcluded() {
        GameEngine e = M31Support.cleanStackGame(11021L, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, actor, equipCard("贯石斧", 28001));
        Card sha = TestSupport.addCard(actor, 28002, "杀", Suit.SPADE, 5);
        Card c1 = TestSupport.addCard(actor, 28003, "闪电", Suit.SPADE, 1);
        Card c2 = TestSupport.addCard(actor, 28004, "铁索连环", Suit.SPADE, 2);
        Card shan = TestSupport.addCard(target, 28005, "闪", Suit.HEART, 3);
        e.setController(target.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        List<Request> guanReqs = new ArrayList<>();
        e.setController(actor.getSeatId(), (st, req) -> {
            if ("guanshi".equals(req.getContext().get("purpose"))) {
                guanReqs.add(req);
                return RequestDecision.ofCards(List.of(c1.getUid(), c2.getUid()), List.of());
            }
            return RequestDecision.pass();
        });
        int hpG = target.getHp();
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertEquals(hpG - 1, target.getHp(), "贯石斧弃 2 强制命中，被闪后仍造成 1 点伤害");
        assertEquals(1, guanReqs.size());
        assertTrue(guanReqs.get(0).getCandidates().stream().noneMatch(c -> c.getUid() == 28001),
                "贯石候选池不可包含贯石斧自身");
        assertTrue(actor.getEquipment(EquipSlot.WEAPON).isPresent(), "贯石斧不被自身代价弃掉");
        assertEquals(1L, countInDiscard(e, c1.getUid()));
        assertEquals(1L, countInDiscard(e, c2.getUid()));

        GameEngine e2 = M31Support.cleanStackGame(11022L, Phase.PLAY);
        Player a2 = e2.getState().getCurrentPlayer();
        Player t2 = others(e2, a2).get(0);
        putEquip(e2, a2, equipCard("贯石斧", 28011));
        Card sha2 = TestSupport.addCard(a2, 28012, "杀", Suit.SPADE, 5);
        Card onlyOne = TestSupport.addCard(a2, 28013, "闪", Suit.HEART, 4);
        Card shan2 = TestSupport.addCard(t2, 28014, "闪", Suit.HEART, 6);
        e2.setController(t2.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan2.getUid()) : RequestDecision.pass());
        List<Request> seen2 = new ArrayList<>();
        e2.setController(a2.getSeatId(), (st, req) -> {
            seen2.add(req);
            return RequestDecision.pass();
        });
        int hpG2 = t2.getHp();
        e2.playCard(sha2.getUid(), List.of(t2.getSeatId()));
        assertEquals(hpG2, t2.getHp(), "边界：除武器外仅 1 张可弃牌时不满足贯石代价");
        assertTrue(seen2.stream().noneMatch(r -> "guanshi".equals(r.getContext().get("purpose"))));
        assertTrue(a2.getHand().contains(onlyOne));
    }

    @Test
    void hanBingDiscardsUpToTwoCardsPreventDamageAndPassBoundary() {
        GameEngine e = M31Support.cleanStackGame(11023L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player victim = others(e, actor).get(0);
        putEquip(e, actor, equipCard("寒冰剑", 20101));
        Card v1 = TestSupport.addCard(victim, 20102, "杀", Suit.SPADE, 1);
        Card v2 = TestSupport.addCard(victim, 20103, "闪", Suit.HEART, 2);
        Card sha = TestSupport.addCard(actor, 20104, "杀", Suit.SPADE, 3);
        e.setController(actor.getSeatId(), (st, req) -> "hanbing".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCards(List.of(v1.getUid(), v2.getUid()), List.of())
                : RequestDecision.pass());
        int hpH = victim.getHp();
        e.playCard(sha.getUid(), List.of(victim.getSeatId()));
        assertEquals(hpH, victim.getHp(), "寒冰剑防伤生效，体力不减");
        assertEquals(0, victim.getHand().size(), "两张被防伤弃牌均离手");
        assertEquals(1L, countInDiscard(e, v1.getUid()));
        assertEquals(1L, countInDiscard(e, v2.getUid()));

        // 边界：目标仅 1 张牌时只选 1 张即防伤；全不选则正常受伤
        GameEngine e2 = M31Support.cleanStackGame(11024L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player v2p = others(e2, a2).get(0);
        putEquip(e2, a2, equipCard("寒冰剑", 20111));
        Card one = TestSupport.addCard(v2p, 20112, "桃", Suit.HEART, 5);
        Card sha2 = TestSupport.addCard(a2, 20113, "杀", Suit.SPADE, 3);
        e2.setController(a2.getSeatId(), (st, req) -> "hanbing".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(one.getUid()) : RequestDecision.pass());
        int hpH2 = v2p.getHp();
        e2.playCard(sha2.getUid(), List.of(v2p.getSeatId()));
        assertEquals(hpH2, v2p.getHp(), "仅 1 张候选时选满 1 张也防伤");
        assertEquals(0, v2p.getHand().size());

        GameEngine e3 = M31Support.cleanStackGame(11025L, Phase.PLAY);
        passAll(e3);
        Player a3 = e3.getState().getCurrentPlayer();
        Player v3 = others(e3, a3).get(0);
        putEquip(e3, a3, equipCard("寒冰剑", 20121));
        TestSupport.addCard(v3, 20122, "桃", Suit.HEART, 5);
        Card sha3 = TestSupport.addCard(a3, 20123, "杀", Suit.SPADE, 3);
        int hpH3 = v3.getHp();
        e3.playCard(sha3.getUid(), List.of(v3.getSeatId()));
        assertEquals(hpH3 - 1, v3.getHp(), "放弃寒冰剑代价则不防伤，正常掉 1 血");
        assertEquals(1, v3.getHand().size(), "放弃代价不弃目标牌");
    }

    @Test
    void baiYinClampsDamageToOneAndQingGangBypassesCap() {
        GameEngine e = M31Support.cleanStackGame(11026L, Phase.PLAY);
        Player owner = e.getState().getCurrentPlayer();
        Player victim = others(e, owner).get(0);
        putEquip(e, victim, equipCard("白银狮子", 89001));
        int hpB = victim.getHp();
        e.dealDamage(new com.sgsreplica.core.sgs.skill.DamageContext(victim, owner, 3, "normal",
                Card.of(89002, "杀", Suit.SPADE, 5)));
        assertEquals(hpB - 1, victim.getHp(), "白银狮子把 3 点伤害夹紧到 1");

        GameEngine e2 = M31Support.cleanStackGame(11027L, Phase.PLAY);
        Player a2 = e2.getState().getCurrentPlayer();
        Player v2 = others(e2, a2).get(0);
        putEquip(e2, v2, equipCard("白银狮子", 89011));
        int hpB2 = v2.getHp();
        e2.dealDamage(new com.sgsreplica.core.sgs.skill.DamageContext(v2, a2, 3, "normal",
                Card.of(89012, "杀", Suit.SPADE, 5), List.of(), true));
        assertEquals(hpB2 - 3, v2.getHp(), "ignoreArmor 时白银不夹紧（青釭火杀等边界）");
    }

    @Test
    void baiYinHealsOnReplaceGuoHeShunShouAndBoundaryFullHp() {
        // 换装替换离场回血
        GameEngine e = M31Support.cleanStackGame(11028L, Phase.PLAY);
        passAll(e);
        Player owner = e.getState().getCurrentPlayer();
        putEquip(e, owner, equipCard("白银狮子", 89021));
        owner.setHp(2);
        Card newArmor = M31Support.equipCard(owner, 89022, "八卦阵", 4, 16);
        e.playCard(newArmor.getUid());
        assertEquals(3, owner.getHp(), "白银被替换离场回 1 血");
        assertEquals(1L, countInDiscard(e, 89021));
        assertTrue(owner.getEquipment(EquipSlot.ARMOR).isPresent()
                && owner.getEquipment(EquipSlot.ARMOR).get().getCard().getUid() == 89022);
        assertTrue(owner.getJudgeArea().isEmpty(), "装备离场不影响判定区");

        // 过河拆桥离场回血（被拆者回血，牌入弃牌堆一次）
        GameEngine e2 = M31Support.cleanStackGame(11029L, Phase.PLAY);
        passAll(e2);
        Player stealer = e2.getState().getCurrentPlayer();
        Player victim = others(e2, stealer).get(0);
        putEquip(e2, victim, equipCard("白银狮子", 89031));
        victim.setHp(2);
        Card guohe = TestSupport.addCard(stealer, 89032, "过河拆桥", Suit.SPADE, 6);
        e2.playCard(guohe.getUid(), List.of(victim.getSeatId()));
        assertEquals(3, victim.getHp(), "白银被拆离场回 1 血");
        assertEquals(1L, countInDiscard(e2, 89031), "被拆白银只入弃牌堆一次");
        assertTrue(victim.getEquipment(EquipSlot.ARMOR).isEmpty());

        // 顺手牵羊离场回血（被顺者回血，牌进顺走者手牌）
        GameEngine e3 = M31Support.cleanStackGame(11030L, Phase.PLAY);
        passAll(e3);
        Player taker = e3.getState().getCurrentPlayer();
        Player victim3 = others(e3, taker).get(0);
        putEquip(e3, victim3, equipCard("白银狮子", 89041));
        victim3.setHp(1);
        Card shun = TestSupport.addCard(taker, 89042, "顺手牵羊", Suit.SPADE, 7);
        e3.playCard(shun.getUid(), List.of(victim3.getSeatId()));
        assertEquals(2, victim3.getHp(), "白银被顺离场同样回 1 血");
        assertTrue(taker.getHand().stream().anyMatch(c -> c.getUid() == 89041));
        assertEquals(0L, countInDiscard(e3, 89041), "被顺白银进手牌而非弃牌堆");

        // 满血离场不溢出回血
        GameEngine e4 = M31Support.cleanStackGame(11031L, Phase.PLAY);
        passAll(e4);
        Player full = e4.getState().getCurrentPlayer();
        putEquip(e4, full, equipCard("白银狮子", 89051));
        e4.removeEquipment(full, EquipSlot.ARMOR, "test_remove", EquipDest.DISCARD, null);
        assertEquals(full.getMaxHp(), full.getHp(), "满血回 0 不超上限");
    }

    @Test
    void baiYinDyingOrDeathCleanupDoesNotReviveOrHealDead() {
        GameEngine e = M31Support.cleanStackGame(11032L, Phase.PLAY);
        passAll(e);
        Player owner = e.getState().getCurrentPlayer();
        putEquip(e, owner, equipCard("白银狮子", 89061));
        owner.setHp(1);
        // 致命伤害先触发 DyingFrame 求桃失败 -> killPlayer -> 死亡清装白银离场（死者不回血复活）
        e.dealDamage(owner, null, 5);
        assertTrue(owner.isDead(), "白银在濒死求桃阶段不生效回血，死亡清装也不复活");
        assertEquals(1L, countInDiscard(e, 89061));
    }

    @Test
    void guanShiDiscardingBaiYinArmorTriggersBaiYinHeal() {
        GameEngine e = M31Support.cleanStackGame(11033L, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, actor, equipCard("贯石斧", 28021));
        putEquip(e, actor, equipCard("白银狮子", 28022));
        actor.setHp(2);
        Card sha = TestSupport.addCard(actor, 28023, "杀", Suit.SPADE, 5);
        Card other = TestSupport.addCard(actor, 28024, "闪电", Suit.SPADE, 1);
        Card shan = TestSupport.addCard(target, 28025, "闪", Suit.HEART, 3);
        e.setController(target.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        e.setController(actor.getSeatId(), (st, req) -> "guanshi".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCards(List.of(28022, other.getUid()), List.of()) : RequestDecision.pass());
        int hpGt = target.getHp();
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertTrue(actor.getEquipment(EquipSlot.ARMOR).isEmpty(), "贯石代价可弃装备区白银");
        assertEquals(3, actor.getHp(), "白银作为贯石代价离场触发回 1 血（2->3）");
        assertEquals(hpGt - 1, target.getHp(), "贯石对目标造成 1 伤害");
        assertEquals(1L, countInDiscard(e, 28022));
    }

    @Test
    void qingLongChaseShaUsesHandShaWithoutExtraShaUsedCount() {
        GameEngine e = M31Support.cleanStackGame(11034L, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, actor, equipCard("青龙偃月刀", 26001));
        Card first = TestSupport.addCard(actor, 26002, "杀", Suit.SPADE, 1);
        Card chase = TestSupport.addCard(actor, 26003, "杀", Suit.CLUB, 4);
        Card shan = TestSupport.addCard(target, 26004, "闪", Suit.HEART, 5);
        e.setController(target.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan.getUid()) : RequestDecision.pass());
        e.setController(actor.getSeatId(), (st, req) -> "qinglong".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(chase.getUid()) : RequestDecision.pass());
        int hpQl = target.getHp();
        e.playCard(first.getUid(), List.of(target.getSeatId()));
        assertEquals(hpQl - 1, target.getHp(), "第一刀被闪后青龙追杀命中扣 1 血");
        assertEquals(1, actor.getTurnFlags().getShaUsed(), "追杀不额外占用出牌阶段出杀次数");
        assertEquals(1L, countInDiscard(e, chase.getUid()), "追杀材料杀最终入弃牌堆一次");

        // 边界：手牌无剩余杀则不触发青龙请求
        GameEngine e2 = M31Support.cleanStackGame(11035L, Phase.PLAY);
        Player a2 = e2.getState().getCurrentPlayer();
        Player t2 = others(e2, a2).get(0);
        putEquip(e2, a2, equipCard("青龙偃月刀", 26011));
        Card only = TestSupport.addCard(a2, 26012, "杀", Suit.SPADE, 1);
        Card shan2 = TestSupport.addCard(t2, 26013, "闪", Suit.HEART, 5);
        e2.setController(t2.getSeatId(), (st, req) -> req.getType() == RequestType.SHAN
                ? RequestDecision.ofCard(shan2.getUid()) : RequestDecision.pass());
        List<Request> seen = new ArrayList<>();
        e2.setController(a2.getSeatId(), (st, req) -> {
            seen.add(req);
            return RequestDecision.pass();
        });
        int hpQl2 = t2.getHp();
        e2.playCard(only.getUid(), List.of(t2.getSeatId()));
        assertEquals(hpQl2, t2.getHp());
        assertTrue(seen.stream().noneMatch(r -> "qinglong".equals(r.getContext().get("purpose"))));
    }

    @Test
    void baguaRedJudgeDodgesWithoutHandCardAndBlackJudgeStillAllowsHandShan() {
        GameEngine e = M31Support.cleanStackGame(11036L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, target, equipCard("八卦阵", 16001));
        Card sha = TestSupport.addCard(actor, 16002, "杀", Suit.SPADE, 3);
        M31Support.setJudgeTop(e, Suit.HEART, 3);
        e.setController(target.getSeatId(), (st, req) -> req.getType() == RequestType.CONFIRM
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        int hpBg = target.getHp();
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertEquals(hpBg, target.getHp(), "八卦红心判定提供闪，无伤");
        assertEquals(1L, countEvent(e, EventType.JUDGE_FLIP), "八卦判定只翻一次牌");
        assertTrue(target.getEquipment(EquipSlot.ARMOR).isPresent(), "八卦装备本体不入弃牌堆");
        assertEquals(1L, countEvent(e, EventType.CARD_DODGED));

        GameEngine e2 = M31Support.cleanStackGame(11037L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player t2 = others(e2, a2).get(0);
        putEquip(e2, t2, equipCard("八卦阵", 16011));
        M31Support.setJudgeTop(e2, Suit.SPADE, 5);
        Card handShan = TestSupport.addCard(t2, 16012, "闪", Suit.HEART, 8);
        Card sha2 = TestSupport.addCard(a2, 16013, "杀", Suit.SPADE, 4);
        e2.setController(t2.getSeatId(), (st, req) -> {
            if (req.getType() == RequestType.CONFIRM) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (req.getType() == RequestType.SHAN) {
                return RequestDecision.ofCard(handShan.getUid());
            }
            return RequestDecision.pass();
        });
        int hpBg2 = t2.getHp();
        e2.playCard(sha2.getUid(), List.of(t2.getSeatId()));
        assertEquals(hpBg2, t2.getHp(), "八卦黑判不生效后仍可打出手牌闪");
        assertEquals(1L, countEvent(e2, EventType.JUDGE_FLIP));
        assertEquals(1L, countEvent(e2, EventType.CARD_DODGED), "黑判未提供闪，只计手牌闪一次抵消");
        assertEquals(1L, countInDiscard(e2, handShan.getUid()));
    }

    @Test
    void qingGangSuppressesBaguaJudgeEntirely() {
        GameEngine e = M31Support.cleanStackGame(11038L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, actor, equipCard("青釭剑", 25031));
        putEquip(e, target, equipCard("八卦阵", 16021));
        Card sha = TestSupport.addCard(actor, 25032, "杀", Suit.HEART, 3);
        e.setController(target.getSeatId(), (st, req) -> req.getType() == RequestType.CONFIRM
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        M31Support.setJudgeTop(e, Suit.HEART, 4);
        int hpQg = target.getHp();
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertEquals(0L, countEvent(e, EventType.JUDGE_FLIP), "青釭无视八卦：不翻判定牌");
        assertEquals(hpQg - 1, target.getHp(), "青釭杀直接命中八卦角色");
    }

    @Test
    void zhangBaActiveTwoCardsVirtualShaMaterialOnceAndColorRules() {
        GameEngine e = M31Support.cleanStackGame(11039L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, actor, equipCard("丈八蛇矛", 27001));
        Card m1 = TestSupport.addCard(actor, 27002, "闪", Suit.HEART, 4);
        Card m2 = TestSupport.addCard(actor, 27003, "桃", Suit.DIAMOND, 6);
        int hpZb = target.getHp();
        e.playVirtualSha(List.of(m1.getUid(), m2.getUid()), List.of(target.getSeatId()));
        assertEquals(hpZb - 1, target.getHp(), "丈八两张手牌当杀命中");
        assertEquals(1, actor.getTurnFlags().getShaUsed(), "主动丈八杀占本回合出杀次数 1");
        assertTrue(actor.getHand().isEmpty(), "两张材料牌均离手");
        assertEquals(1L, countInDiscard(e, 27002));
        assertEquals(1L, countInDiscard(e, 27003));
        assertTrue(e.getState().getDiscardPile().stream().noneMatch(c -> c.getUid() < -80000),
                "虚拟杀实体本身不进入弃牌堆");

        // 颜色规则：两红=红、两黑=黑、混色=无色（不被仁王盾挡）
        Card r1 = Card.of(90001, "闪", Suit.HEART, 2);
        Card r2 = Card.of(90002, "桃", Suit.DIAMOND, 3);
        Card b1 = Card.of(90003, "杀", Suit.SPADE, 4);
        Card b2 = Card.of(90004, "酒", Suit.CLUB, 5);
        assertTrue(EquipmentSkillFactory.buildVirtualShaFromMaterials(-1, r1, r2).isRed());
        assertTrue(EquipmentSkillFactory.buildVirtualShaFromMaterials(-2, b1, b2).isBlack());
        Card mixed = EquipmentSkillFactory.buildVirtualShaFromMaterials(-3, r1, b1);
        assertFalse(mixed.isRed() || mixed.isBlack(), "红黑混色为无色杀");

        GameEngine e2 = M31Support.cleanStackGame(11040L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player rw = others(e2, a2).get(0);
        putEquip(e2, a2, equipCard("丈八蛇矛", 27011));
        putEquip(e2, rw, equipCard("仁王盾", 27012));
        TestSupport.addCard(a2, 27013, "闪", Suit.HEART, 4);
        TestSupport.addCard(a2, 27014, "杀", Suit.SPADE, 8);
        int hpRw = rw.getHp();
        e2.playVirtualSha(List.of(27013, 27014), List.of(rw.getSeatId()));
        assertEquals(hpRw - 1, rw.getHp(), "丈八混色无色杀绕过仁王盾命中");
    }

    @Test
    void zhangBaInvalidPrecheckHasZeroSideEffects() {
        GameEngine e = M31Support.cleanStackGame(11041L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player t = others(e, actor).get(0);
        putEquip(e, actor, equipCard("丈八蛇矛", 27021));
        Card m1 = TestSupport.addCard(actor, 27022, "闪", Suit.HEART, 4);
        Card m2 = TestSupport.addCard(actor, 27023, "桃", Suit.DIAMOND, 6);
        int discardBefore = e.getState().getDiscardPile().size();
        assertThrows(IllegalArgumentException.class,
                () -> e.playVirtualSha(List.of(m1.getUid(), m1.getUid()), List.of(t.getSeatId())));
        assertThrows(IllegalArgumentException.class,
                () -> e.playVirtualSha(List.of(m1.getUid(), m2.getUid()), List.of(actor.getSeatId())));
        assertEquals(2, actor.getHand().size(), "非法预检后两张材料仍在手牌");
        assertEquals(discardBefore, e.getState().getDiscardPile().size(), "非法预检不改弃牌堆");
        assertEquals(0, actor.getTurnFlags().getShaUsed(), "非法预检不计出杀次数");

        // 未装丈八拒绝转化
        actor.unequip(EquipSlot.WEAPON);
        e.getSkillEngine().syncEquipmentSkills();
        assertThrows(IllegalStateException.class,
                () -> e.playVirtualSha(List.of(m1.getUid(), m2.getUid()), List.of(t.getSeatId())));
    }

    @Test
    void zhangBaResponseToNanmanConsumesPairWithoutShaUsed() {
        GameEngine e = M31Support.cleanStackGame(11042L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player victim = others(e, actor).get(0);
        putEquip(e, victim, equipCard("丈八蛇矛", 27031));
        TestSupport.addCard(victim, 27032, "闪", Suit.HEART, 4);
        TestSupport.addCard(victim, 27033, "桃", Suit.DIAMOND, 6);
        Card nanman = TestSupport.addCard(actor, 27034, "南蛮入侵", Suit.SPADE, 13);
        e.setController(victim.getSeatId(), (st, req) -> {
            if ("nanman_zhangba".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCards(List.of(27032, 27033), List.of());
            }
            return RequestDecision.pass();
        });
        int hpNm = victim.getHp();
        e.playCard(nanman.getUid(), List.of(victim.getSeatId()));
        assertEquals(hpNm, victim.getHp(), "丈八两张牌当杀打出响应南蛮免伤");
        assertEquals(0, victim.getTurnFlags().getShaUsed(), "响应南蛮不占 shaUsed");
        assertEquals(1L, countInDiscard(e, 27032));
        assertEquals(1L, countInDiscard(e, 27033));
    }

    @Test
    void horsePlusAndMinusSeatDistanceAndFloorOne() {
        GameEngine e = M31Support.cleanStackGame(11043L, Phase.PLAY);
        Player actor = e.getState().getCurrentPlayer();
        Player neighbor = e.getState().getSeats().get(1);
        int base = DistanceRules.seatDistance(e.getState(), actor, neighbor, true, false, 0, 0).dis();
        assertEquals(1, base);
        putEquip(e, neighbor, equipCard("的卢", 21001)); // +1 马
        assertEquals(2, DistanceRules.seatDistance(e.getState(), actor, neighbor, true, false, 0, 0).dis(),
                "+1 马使防守距离+1");
        putEquip(e, actor, equipCard("赤兔", 17001)); // -1 马
        assertEquals(1, DistanceRules.seatDistance(e.getState(), actor, neighbor, true, false, 0, 0).dis(),
                "-1 马抵消 +1 马回到 1");
        neighbor.unequip(EquipSlot.HORSE_PLUS);
        e.getSkillEngine().syncEquipmentSkills();
        assertEquals(1, DistanceRules.seatDistance(e.getState(), actor, neighbor, true, false, 0, 0).dis(),
                "距离下限为 1 不会降到 0");
    }

    @Test
    void treasureSlotTypeId7AndNoMuniuOrHuogongInStandardDeck() {
        GameEngine e = M31Support.cleanStackGame(11044L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Card treasure = new Card(70001, 700, 700, "木牛流马", Suit.DIAMOND, 5, 7, 0, false, null);
        assertEquals(EquipSlot.TREASURE, treasure.equipSlotOrNull(), "TypeID=7 映射宝物槽");
        assertEquals(null, EquipmentSkillFactory.create(treasure), "木牛流马不实现技能");
        actor.getHand().add(treasure);
        e.playCard(treasure.getUid());
        assertTrue(actor.getEquipment(EquipSlot.TREASURE).isPresent(), "宝物槽可穿脱承载");
        assertTrue(actor.getJudgeArea().isEmpty(), "宝物入装备槽不进判定区");
        assertTrue(e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .noneMatch(b -> b.getSlot() == EquipSlot.TREASURE), "宝物槽无技能绑定");

        List<Card> deck = com.sgsreplica.core.sgs.ai.StandardDeck.build();
        assertTrue(deck.stream().noneMatch(c -> c.getSpellId() == 700 || c.getSpellId() == 83),
                "标准自对局牌堆不含木牛流马与火攻");
        assertTrue(deck.stream().anyMatch(c -> c.getSpellId() == 88)
                && deck.stream().anyMatch(c -> c.getSpellId() == 89)
                && deck.stream().anyMatch(c -> c.getSpellId() == 200)
                && deck.stream().anyMatch(c -> c.getSpellId() == 201)
                && deck.stream().anyMatch(c -> c.getSpellId() == 86)
                && deck.stream().anyMatch(c -> c.getSpellId() == 87));
    }

    @Test
    void mountCardOfSpellIdsAndBaiYinDamageAfterDyingOrder() {
        // 补充验证：骅骝等其余坐骑 Card.of 映射正确；DAMAGE_AFTER 严格在濒死求桃之后触发
        assertEquals(90, Card.of(1, "骅骝", Suit.HEART, 5).getSpellId());
        assertEquals(18, Card.of(2, "紫骍", Suit.HEART, 5).getSpellId());
        assertEquals(20, Card.of(3, "绝影", Suit.HEART, 5).getSpellId());
        assertEquals(22, Card.of(4, "爪黄飞电", Suit.HEART, 5).getSpellId());

        GameEngine e = M31Support.cleanStackGame(11045L, Phase.PLAY);
        Player victim = others(e, e.getState().getCurrentPlayer()).get(0);
        putEquip(e, victim, equipCard("白银狮子", 89071));
        victim.setHp(1);
        victim.setMaxHp(4);
        List<String> order = new ArrayList<>();
        // 手牌放桃：濒死中自己救回（DyingFrame 在 DamageAfterFrame 之上先弹栈）
        TestSupport.addCard(victim, 89072, "桃", Suit.HEART, 1);
        e.setController(victim.getSeatId(), (st, req) -> req.getType() == RequestType.PEACH
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        com.sgsreplica.core.sgs.skill.AbstractSkill probe =
                new com.sgsreplica.core.sgs.skill.AbstractSkill("probe-order", "顺序探针", 9999,
                        java.util.Set.of(com.sgsreplica.core.sgs.skill.SkillTag.TRIGGERED), 20,
                        com.sgsreplica.core.sgs.skill.TriggerTiming.DYING,
                        com.sgsreplica.core.sgs.skill.TriggerTiming.DAMAGE_AFTER) {
            @Override
            public boolean canTrigger(com.sgsreplica.core.sgs.skill.SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(com.sgsreplica.core.sgs.skill.SkillContext ctx) {
                order.add(ctx.getTiming().name() + ":hp=" + ctx.getTarget().getHp());
            }
        };
        e.getSkillEngine().registerSkill(victim.getSeatId(), probe);
        // 白银把 3 夹到 1：hp 1->0 压 DyingFrame（栈顶）-> 桃自救回 1 血 -> 再弹 DamageAfterFrame
        e.dealDamage(new com.sgsreplica.core.sgs.skill.DamageContext(victim, e.getState().getCurrentPlayer(),
                3, "normal", Card.of(89073, "杀", Suit.SPADE, 2)));
        assertEquals(1, victim.getHp(), "桃自救成功回到 1 血");
        assertEquals(List.of("DYING:hp=0", "DAMAGE_AFTER:hp=1"), order,
                "栈序保证 DYING 先触发且自救完成后才触发 DAMAGE_AFTER");
    }

    @Test
    void baguaBlackJudgeAloneFailsAndNoDodgeNoDamageShield() {
        GameEngine e = M31Support.cleanStackGame(11046L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player target = others(e, actor).get(0);
        putEquip(e, target, equipCard("八卦阵", 16031));
        M31Support.setJudgeTop(e, Suit.CLUB, 6); // 梅花黑判失败，且目标无手牌闪
        Card sha = TestSupport.addCard(actor, 16032, "杀", Suit.HEART, 7);
        e.setController(target.getSeatId(), (st, req) -> req.getType() == RequestType.CONFIRM
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        int hp0 = target.getHp();
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertEquals(hp0 - 1, target.getHp(), "八卦黑判不生效且无手牌闪时正常受伤");
        assertEquals(0L, countEvent(e, EventType.CARD_DODGED), "黑判失败不得发 CARD_DODGED");
        assertEquals(1L, countEvent(e, EventType.JUDGE_FLIP), "只判定一次不重翻");
        assertTrue(target.getEquipment(EquipSlot.ARMOR).isPresent(), "防具本体不因触发而丢失");
    }

    @Test
    void guDingBonusOnlyWhenVictimHandEmptyStandalone() {
        GameEngine e = M31Support.cleanStackGame(11047L, Phase.PLAY);
        passAll(e);
        Player actor = e.getState().getCurrentPlayer();
        Player victim = others(e, actor).get(0);
        putEquip(e, actor, equipCard("古锭刀", 86001));
        int hpA = victim.getHp();
        e.dealDamage(new com.sgsreplica.core.sgs.skill.DamageContext(victim, actor, 1, "normal",
                Card.of(86002, "杀", Suit.SPADE, 3)));
        assertEquals(hpA - 2, victim.getHp(), "目标无手牌时古锭刀杀伤害 +1");

        GameEngine e2 = M31Support.cleanStackGame(11048L, Phase.PLAY);
        passAll(e2);
        Player a2 = e2.getState().getCurrentPlayer();
        Player v2 = others(e2, a2).get(0);
        putEquip(e2, a2, equipCard("古锭刀", 86011));
        TestSupport.addCard(v2, 86012, "闪", Suit.HEART, 3);
        int hpB = v2.getHp();
        e2.dealDamage(new com.sgsreplica.core.sgs.skill.DamageContext(v2, a2, 1, "normal",
                Card.of(86013, "杀", Suit.SPADE, 3)));
        assertEquals(hpB - 1, v2.getHp(), "边界：目标有手牌（含装备外手牌）时古锭不加伤");
    }
}
