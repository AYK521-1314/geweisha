package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.sgsreplica.core.sgs.B12aSupport.act;
import static com.sgsreplica.core.sgs.B12aSupport.c;
import static com.sgsreplica.core.sgs.B12aSupport.cardsPick;
import static com.sgsreplica.core.sgs.B12aSupport.cn;
import static com.sgsreplica.core.sgs.B12aSupport.engine;
import static com.sgsreplica.core.sgs.B12aSupport.judgeTop;
import static com.sgsreplica.core.sgs.B12aSupport.judgeTopCards;
import static com.sgsreplica.core.sgs.B12aSupport.ok;
import static com.sgsreplica.core.sgs.B12aSupport.sc;
import static com.sgsreplica.core.sgs.B12aSupport.script;
import static com.sgsreplica.core.sgs.B12aSupport.seatPick;
import static com.sgsreplica.core.sgs.B12aSupport.setTurn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-2a 林包 8 将单测：22 个测试方法，每将覆盖正向与边界/否定。 */
class LinHeroesB12aTest {

    private static void phaseStart(GameEngine e, Player owner, Phase phase) {
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(owner).setTarget(owner).setPhase(phase));
    }

    @Test
    void duanLiangConvertsBlackBasicAndEquipOnly() {
        GameEngine e = engine(130001L, 43);
        Player xu = e.getState().getSeats().get(0);
        Player t1 = e.getState().getSeats().get(1);
        Player t2 = e.getState().getSeats().get(4);
        setTurn(e, xu, Phase.PLAY);
        Card sha = c(1001, 1, Suit.SPADE);
        Card trick = c(1002, 5, Suit.SPADE);
        xu.getHand().add(sha);
        xu.getHand().add(trick);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_BINGLIANG, List.of(sha.getUid()), List.of(t1.getSeatId())));
        assertFalse(e.canPlayConvertedCard(Card.SPELL_BINGLIANG, List.of(trick.getUid()), List.of(t1.getSeatId())));
        e.playConvertedCard(Card.SPELL_BINGLIANG, List.of(sha.getUid()), List.of(t1.getSeatId()));
        assertTrue(t1.getJudgeArea().stream().anyMatch(Card::isBingliang));
        assertFalse(xu.getHand().contains(sha));

        Card blade = cn(1003, B12aSupport.protoName("诸葛连弩").getSpellId(), Suit.SPADE, 6);
        xu.getHand().add(blade);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_BINGLIANG, List.of(blade.getUid()), List.of(t2.getSeatId())));
        e.playConvertedCard(Card.SPELL_BINGLIANG, List.of(blade.getUid()), List.of(t2.getSeatId()));
        assertTrue(t2.getJudgeArea().stream().anyMatch(Card::isBingliang));
    }

    @Test
    void duanLiangKeepsAcceptedDistanceLimitPerRulingThree() {
        GameEngine e = engine(130002L, 43);
        Player xu = e.getState().getSeats().get(0);
        Player far = e.getState().getSeats().get(2);
        setTurn(e, xu, Phase.PLAY);
        Card blackSha = c(1004, 1, Suit.CLUB);
        xu.getHand().add(blackSha);
        for (int i = 0; i < 6; i++) {
            far.getHand().add(c(1010 + i, 3, Suit.HEART));
        }
        assertFalse(e.canPlayConvertedCard(Card.SPELL_BINGLIANG,
                List.of(blackSha.getUid()), List.of(far.getSeatId())));
        assertThrows(IllegalStateException.class,
                () -> e.playConvertedCard(Card.SPELL_BINGLIANG,
                        List.of(blackSha.getUid()), List.of(far.getSeatId())));
        assertTrue(xu.getHand().contains(blackSha));
    }

    @Test
    void jieZiOnlyOtherCharacterSkillSkipDrawNotDefaultOrSelf() {
        GameEngine e = engine(130003L, 43);
        Player xu = e.getState().getSeats().get(0);
        Player other = e.getState().getSeats().get(1);
        int before = xu.getHand().size();

        setTurn(e, other, Phase.JUDGE);
        other.getTurnFlags().skipPhase(Phase.DRAW, "QIAO_BIAN");
        e.step();
        assertEquals(before + 1, xu.getHand().size());

        before = xu.getHand().size();
        setTurn(e, other, Phase.JUDGE);
        other.getTurnFlags().skipPhase(Phase.DRAW);
        e.step();
        assertEquals(before, xu.getHand().size());

        before = xu.getHand().size();
        setTurn(e, xu, Phase.JUDGE);
        xu.getTurnFlags().skipPhase(Phase.DRAW, "SHEN_SU");
        e.step();
        assertEquals(before, xu.getHand().size());
    }

    @Test
    void xingShangTakesHandAndEquipSkipsJudgeBeforeReward() {
        GameEngine e = engine(130004L, 44);
        List<Player> s = e.getState().getSeats();
        Player cao = s.get(0);
        Player victim = s.get(1);
        Player killer = s.get(4);
        cao.setIdentity(Identity.LOYALIST);
        victim.setIdentity(Identity.REBEL);
        s.get(2).setIdentity(Identity.TRAITOR);
        s.get(3).setIdentity(Identity.REBEL);
        s.get(4).setIdentity(Identity.LOYALIST);
        victim.getHand().add(c(1101, 1, Suit.CLUB));
        victim.getHand().add(c(1102, 3, Suit.HEART));
        victim.getJudgeArea().add(c(1103, 15, Suit.HEART));
        Card armor = B12aSupport.weapon(1104, "八卦阵");
        victim.equip(new Equipment(armor, EquipSlot.ARMOR, 0, 0, 0));
        script(e, cao.getSeatId(), new B12aSupport.Scripted().on("ls_yes:xingshang", ok()));
        int killerHandBefore = killer.getHand().size();

        e.killPlayer(victim, killer.getSeatId());
        List<Integer> caoUids = cao.getHand().stream().map(Card::getUid).toList();
        assertEquals(3, cao.getHand().size());
        assertTrue(caoUids.containsAll(List.of(1101, 1102, 1104)));
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(x -> x.getUid() == 1103));
        assertFalse(caoUids.contains(1103));
        assertEquals(killerHandBefore + 3, killer.getHand().size());
    }

    @Test
    void xingShangSkippedWhenLordDeathEndsGame() {
        GameEngine e = engine(130005L, 44);
        List<Player> s = e.getState().getSeats();
        Player cao = s.get(0);
        Player lord = s.get(1);
        cao.setIdentity(Identity.REBEL);
        lord.setIdentity(Identity.LORD);
        lord.getHand().add(c(1111, 1, Suit.CLUB));
        script(e, cao.getSeatId(), new B12aSupport.Scripted().on("ls_yes:xingshang", ok()));
        e.killPlayer(lord, cao.getSeatId());
        assertTrue(e.getState().isGameOver());
        assertFalse(cao.getHand().stream().anyMatch(x -> x.getUid() == 1111));
    }

    @Test
    void fangZhuAfterDamageDrawsLostHpAndFlipsBackAlreadyFaceDown() {
        GameEngine e = engine(130006L, 44);
        Player cp = e.getState().getSeats().get(0);
        Player t = e.getState().getSeats().get(1);
        cp.setIdentity(Identity.LOYALIST);
        t.setFaceDown(true);
        t.getHand().add(c(1201, 1, Suit.CLUB));
        script(e, cp.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:fangZhu", ok()).on("ls_seat:fangZhu_target", seatPick(t.getSeatId())));
        e.dealDamage(cp, null, 1, "normal", null);
        assertEquals(cp.getMaxHp() - 1, cp.getHp());
        assertFalse(t.isFaceDown());
        assertEquals(2, t.getHand().size());

        script(e, cp.getSeatId(), new B12aSupport.Scripted().on("ls_yes:fangZhu", RequestDecision.pass()));
        int tHand = t.getHand().size();
        e.dealDamage(cp, null, 1, "normal", null);
        assertEquals(tHand, t.getHand().size());
    }

    @Test
    void songWeiOnlyOtherWeiBlackJudgeAndLordIdentity() {
        Hero cpHero = new Hero(44, "曹丕", 3, List.of(105, 106, 107), 1, 1);
        Hero weiHero = new Hero(9101, "魏将", 4, List.of(), 1, 1);
        Hero wuHero = new Hero(9102, "吴将", 4, List.of(), 1, 3);
        GameEngine e = B12aSupport.engineWithHeroes(130007L,
                cpHero, weiHero, wuHero, wuHero, wuHero);
        Player cp = e.getState().getSeats().get(0);
        Player wei = e.getState().getSeats().get(1);
        Player wu = e.getState().getSeats().get(2);
        cp.setIdentity(Identity.LORD);
        B12aSupport.Scripted scWei = script(e, wei.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:songwei", ok(), ok(), ok(), ok()));
        script(e, wu.getSeatId(), new B12aSupport.Scripted().on("ls_yes:songwei", ok()));

        judgeTop(e, Suit.SPADE);
        e.runSkillJudge(wei, null, "test_judge", (f, o) -> true);
        assertEquals(1, cp.getHand().size());
        assertEquals(1, scWei.countPurpose("ls_yes:songwei"));

        judgeTop(e, Suit.HEART);
        e.runSkillJudge(wei, null, "test_judge", (f, o) -> true);
        assertEquals(1, cp.getHand().size());

        judgeTop(e, Suit.SPADE);
        e.runSkillJudge(wu, null, "test_judge", (f, o) -> true);
        assertEquals(1, cp.getHand().size());

        cp.setIdentity(Identity.REBEL);
        judgeTop(e, Suit.SPADE);
        e.runSkillJudge(wei, null, "test_judge", (f, o) -> true);
        assertEquals(1, cp.getHand().size());
    }

    @Test
    void yingHunOption1Option2AndXEqualsOneSkipBranchChoice() {
        GameEngine e = engine(130008L, 45);
        Player sun = e.getState().getSeats().get(0);
        Player t = e.getState().getSeats().get(1);
        setTurn(e, sun, Phase.PREPARE);
        sun.setMaxHp(4);
        sun.setHp(1);
        List<Integer> tInitial = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Card tc = c(1300 + i, 1, Suit.CLUB);
            t.getHand().add(tc);
            tInitial.add(tc.getUid());
        }
        B12aSupport.Scripted scSun = new B12aSupport.Scripted()
                .on("ls_seat:yingHun_target", seatPick(t.getSeatId())).on("ls_yinghun_opt", act("opt1"));
        script(e, sun.getSeatId(), scSun);
        script(e, t.getSeatId(), new B12aSupport.Scripted().on("yingHun_discard1", cardsPick(tInitial.get(0))));
        phaseStart(e, sun, Phase.PREPARE);
        assertEquals(7, t.getHand().size());
        assertFalse(t.getHand().stream().anyMatch(x -> x.getUid() == tInitial.get(0)));
        assertEquals(1, scSun.countPurpose("ls_yinghun_opt"));

        GameEngine e2 = engine(130081L, 45);
        Player sun2 = e2.getState().getSeats().get(0);
        Player t2 = e2.getState().getSeats().get(1);
        setTurn(e2, sun2, Phase.PREPARE);
        sun2.setMaxHp(4);
        sun2.setHp(1);
        for (int i = 0; i < 5; i++) {
            t2.getHand().add(c(1310 + i, 1, Suit.CLUB));
        }
        script(e2, sun2.getSeatId(), new B12aSupport.Scripted()
                .on("ls_seat:yingHun_target", seatPick(t2.getSeatId())).on("ls_yinghun_opt", act("opt2")));
        phaseStart(e2, sun2, Phase.PREPARE);
        assertEquals(3, t2.getHand().size());

        GameEngine e3 = engine(130082L, 45);
        Player sun3 = e3.getState().getSeats().get(0);
        Player t3 = e3.getState().getSeats().get(1);
        setTurn(e3, sun3, Phase.PREPARE);
        sun3.setMaxHp(4);
        sun3.setHp(3);
        t3.getHand().add(c(1320, 1, Suit.CLUB));
        B12aSupport.Scripted sc3 = new B12aSupport.Scripted()
                .on("ls_seat:yingHun_target", seatPick(t3.getSeatId()));
        script(e3, sun3.getSeatId(), sc3);
        phaseStart(e3, sun3, Phase.PREPARE);
        assertEquals(0, sc3.countPurpose("ls_yinghun_opt"));
        assertEquals(1, t3.getHand().size());
    }

    @Test
    void yingHunFullHpNoTriggerAndInsufficientCardsDiscardsAll() {
        GameEngine e = engine(130083L, 45);
        Player sun = e.getState().getSeats().get(0);
        Player t = e.getState().getSeats().get(1);
        setTurn(e, sun, Phase.PREPARE);
        sun.setMaxHp(4);
        sun.setHp(4);
        t.getHand().add(c(1330, 1, Suit.CLUB));
        B12aSupport.Scripted scSun = new B12aSupport.Scripted();
        script(e, sun.getSeatId(), scSun);
        phaseStart(e, sun, Phase.PREPARE);
        assertEquals(0, scSun.countPurpose("ls_seat:yingHun_target"));
        assertEquals(1, t.getHand().size());

        sun.setHp(1);
        script(e, sun.getSeatId(), new B12aSupport.Scripted()
                .on("ls_seat:yingHun_target", seatPick(t.getSeatId())).on("ls_yinghun_opt", act("opt2")));
        phaseStart(e, sun, Phase.PREPARE);
        assertEquals(0, t.getHand().size());
    }

    @Test
    void jiuChiSpadeOnlyOncePerTurnActiveAndDyingSelfSave() {
        GameEngine e = engine(130009L, 46);
        Player dong = e.getState().getSeats().get(0);
        setTurn(e, dong, Phase.PLAY);
        Card spadeSha = c(1401, 1, Suit.SPADE);
        Card clubSha = c(1402, 1, Suit.CLUB);
        dong.getHand().add(spadeSha);
        dong.getHand().add(clubSha);
        assertTrue(e.queryConversionRules(dong, Card.SPELL_JIU, "play").size() >= 1);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_JIU, List.of(spadeSha.getUid()), List.of(dong.getSeatId())));
        assertFalse(e.canPlayConvertedCard(Card.SPELL_JIU, List.of(clubSha.getUid()), List.of(dong.getSeatId())));
        assertTrue(e.queryConversionRules(dong, Card.SPELL_TAO, "play").isEmpty());
        e.playConvertedCard(Card.SPELL_JIU, List.of(spadeSha.getUid()), List.of(dong.getSeatId()));
        assertEquals(1, dong.getTurnFlags().getJiuUsed());
        assertFalse(e.canPlayConvertedCard(Card.SPELL_JIU, List.of(clubSha.getUid()), List.of(dong.getSeatId())));
        assertTrue(e.queryConversionRules(dong, Card.SPELL_JIU, "play").isEmpty());

        GameEngine dying = engine(130091L, 46);
        Player d2 = dying.getState().getSeats().get(0);
        d2.setHp(1);
        Card spadeMat = c(1403, 1, Suit.SPADE);
        d2.getHand().add(spadeMat);
        script(dying, d2.getSeatId(), new B12aSupport.Scripted().onType(RequestType.PEACH,
                    RequestDecision.ofCard(spadeMat.getUid())));
        dying.dealDamage(d2, null, 1, "normal", null);
        assertFalse(d2.isDead());
        assertEquals(1, d2.getHp());
        assertFalse(d2.getHand().contains(spadeMat));
    }

    @Test
    void rouLinTwoShansBothDirectionsAndMaleControl() {
        GameEngine e = engine(130010L, 46, 47, 7, null);
        List<Player> s = e.getState().getSeats();
        Player dong = s.get(0);
        Player female = s.get(1);
        Player female2 = s.get(2);
        Player male = s.get(3);
        Card sha = c(1501, 1, Suit.CLUB);
        assertEquals(2, e.getSkillEngine().queryResponseCount(female, dong, sha, "sha_shan", 1));
        assertEquals(2, e.getSkillEngine().queryResponseCount(dong, female2, sha, "sha_shan", 1));
        assertEquals(1, e.getSkillEngine().queryResponseCount(male, dong, sha, "sha_shan", 1));
        assertEquals(1, e.getSkillEngine().queryResponseCount(female, male, sha, "sha_shan", 1));
    }

    @Test
    void bengHuaiOnlyWhenNotMinimumAndBothOptions() {
        GameEngine e = engine(130011L, 46);
        Player dong = e.getState().getSeats().get(0);
        dong.setHp(2);
        dong.setMaxHp(8);
        for (int i = 1; i < 5; i++) {
            e.getState().getSeats().get(i).setHp(4);
        }
        B12aSupport.Scripted scDong = new B12aSupport.Scripted().on("ls_benghuai_opt", act("hp"), act("maxHp"));
        script(e, dong.getSeatId(), scDong);
        phaseStart(e, dong, Phase.END);
        assertEquals(2, dong.getHp());
        assertEquals(0, scDong.countPurpose("ls_benghuai_opt"));

        e.getState().getSeats().get(1).setHp(1);
        phaseStart(e, dong, Phase.END);
        assertEquals(1, dong.getHp());
        assertEquals(8, dong.getMaxHp());

        e.getState().getSeats().get(1).setHp(1);
        dong.setHp(4);
        phaseStart(e, dong, Phase.END);
        assertEquals(7, dong.getMaxHp());
        assertEquals(4, dong.getHp());
    }

    @Test
    void baoNueLordGroupSourceSpadeJudgeHealsAndColorNegative() {
        GameEngine e = engine(130012L, 46, 49);
        Player dong = e.getState().getSeats().get(0);
        Player jia = e.getState().getSeats().get(1);
        Player victim = e.getState().getSeats().get(2);
        dong.setIdentity(Identity.LORD);
        dong.setHp(dong.getMaxHp() - 1);
        script(e, jia.getSeatId(), new B12aSupport.Scripted().on("ls_yes:baonue", ok(), ok(), ok()));
        B12aSupport.Scripted scJia = new B12aSupport.Scripted().on("ls_yes:baonue", ok(), ok(), ok());
        script(e, jia.getSeatId(), scJia);

        judgeTop(e, Suit.SPADE);
        e.dealDamage(victim, jia, 1, "normal", c(1601, 1, Suit.CLUB));
        assertEquals(dong.getMaxHp(), dong.getHp());

        judgeTop(e, Suit.HEART);
        e.dealDamage(victim, jia, 1, "normal", c(1602, 1, Suit.CLUB));
        assertEquals(dong.getMaxHp(), dong.getHp());
        assertEquals(2, scJia.countPurpose("ls_yes:baonue"));
    }

    @Test
    void juXiangImmuneAndRecyclesOthersNanmanUnlessTakenFirst() {
        GameEngine e = engine(130013L, 47, null);
        Player zhu = e.getState().getSeats().get(0);
        Player user = e.getState().getSeats().get(1);
        Card nm = c(1701, Card.SPELL_NANMAN, Suit.SPADE);
        user.getHand().add(nm);
        setTurn(e, user, Phase.PLAY);
        B12aSupport.Scripted scZhu = script(e, zhu.getSeatId(), new B12aSupport.Scripted());
        e.playCard(nm.getUid(), List.of());
        assertEquals(0, scZhu.log.stream().filter(r -> r.getType() == RequestType.SHA).count());
        assertEquals(zhu.getMaxHp(), zhu.getHp());
        assertTrue(zhu.getHand().stream().anyMatch(x -> x.getUid() == nm.getUid()));
        assertFalse(e.getState().getDiscardPile().contains(nm));

        GameEngine e2 = engine(130131L, 47, null);
        Player zhu2 = e2.getState().getSeats().get(0);
        Player user2 = e2.getState().getSeats().get(1);
        Card nm2 = c(1702, Card.SPELL_NANMAN, Suit.SPADE);
        user2.getHand().add(nm2);
        e2.getSkillEngine().registerSkill(user2.getSeatId(), new AbstractSkill("steal", "先拿", 9991,
                Set.of(SkillTag.TRIGGERED), 5, TriggerTiming.CARD_SETTLED) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getCard() != null && ctx.getCard().getUid() == nm2.getUid();
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                ctx.getState().getDiscardPile().remove(ctx.getCard());
                user2.getHand().add(ctx.getCard());
            }
        });
        setTurn(e2, user2, Phase.PLAY);
        e2.playCard(nm2.getUid(), List.of());
        assertFalse(zhu2.getHand().contains(nm2));
        assertTrue(user2.getHand().contains(nm2));
    }

    @Test
    void lieRenPindianWinTakesCardAndRequiresTargetHand() {
        GameEngine e = engine(130014L, 47, null);
        Player zhu = e.getState().getSeats().get(0);
        Player t = e.getState().getSeats().get(1);
        Card high = cn(1801, 1, Suit.CLUB, 13);
        zhu.getHand().add(high);
        t.getHand().add(cn(1802, 1, Suit.CLUB, 2));
        Card loot = c(1803, 3, Suit.HEART);
        t.getHand().add(loot);
        script(e, zhu.getSeatId(), new B12aSupport.Scripted().on("ls_yes:lieRen", ok())
                .on("pindian_card", cardsPick(high.getUid())).on("lieRen_take", cardsPick(loot.getUid())));
        script(e, t.getSeatId(), new B12aSupport.Scripted()
                .on("pindian_card", cardsPick(t.getHand().get(0).getUid())));
        e.dealDamage(t, zhu, 1, "normal", high);
        assertTrue(zhu.getHand().contains(loot));
        assertFalse(t.getHand().contains(loot));
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(x -> x.getUid() == high.getUid()));

        GameEngine e2 = engine(130141L, 47, null);
        Player zhu2 = e2.getState().getSeats().get(0);
        Player t2 = e2.getState().getSeats().get(1);
        zhu2.getHand().add(c(1810, 1, Suit.CLUB));
        B12aSupport.Scripted scZhu2 = script(e2, zhu2.getSeatId(), new B12aSupport.Scripted());
        e2.dealDamage(t2, zhu2, 1, "normal", c(1811, 1, Suit.CLUB));
        assertEquals(0, scZhu2.countPurpose("ls_yes:lieRen"));
    }

    @Test
    void huoShouRedirectsDamageSourceImmunityAndBlocksWuxieScope() {
        GameEngine e = engine(130015L, 48, null);
        Player meng = e.getState().getSeats().get(0);
        Player user = e.getState().getSeats().get(1);
        Player victim = e.getState().getSeats().get(2);
        victim.getHand().add(c(1901, 3, Suit.HEART));
        user.getHand().add(c(1902, Card.SPELL_NANMAN, Suit.SPADE));
        Card nanman = user.getHand().get(0);
        B12aSupport.Scripted scMeng = script(e, meng.getSeatId(), new B12aSupport.Scripted());
        setTurn(e, user, Phase.PLAY);
        e.playCard(nanman.getUid(), List.of());
        assertEquals(meng.getMaxHp(), meng.getHp());
        assertEquals(0, scMeng.log.stream().filter(r -> r.getType() == RequestType.SHA).count());
        List<com.sgsreplica.core.sgs.event.GameEvent> dmgEvents = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.DAMAGE).toList();
        assertFalse(dmgEvents.isEmpty());
        for (var ev : dmgEvents) {
            assertEquals(meng.getSeatId(), ev.getActorSeatId());
        }
        assertTrue(e.isWuxieProhibitedOnScope(meng, nanman));
        assertTrue(victim.getHp() < victim.getMaxHp());
    }

    @Test
    void zaiQiHealsHeartsKeepsOthersAndRejectsFullOrSkippedDraw() {
        GameEngine e = engine(130016L, 48);
        Player meng = e.getState().getSeats().get(0);
        meng.setMaxHp(4);
        meng.setHp(2);
        Card heart = c(2001, 3, Suit.HEART);
        Card club = c(2002, 1, Suit.CLUB);
        judgeTopCards(e, heart, club);
        setTurn(e, meng, Phase.DRAW);
        script(e, meng.getSeatId(), new B12aSupport.Scripted().on("ls_yes:zaiQi", ok()));
        e.step();
        assertEquals(3, meng.getHp());
        assertEquals(List.of(club.getUid()), meng.getHand().stream().map(Card::getUid).toList());
        assertTrue(e.getState().getDiscardPile().contains(heart));

        meng.setHp(4);
        B12aSupport.Scripted scFull = script(e, meng.getSeatId(), new B12aSupport.Scripted());
        setTurn(e, meng, Phase.DRAW);
        e.step();
        assertEquals(0, scFull.countPurpose("ls_yes:zaiQi"));

        meng.setHp(2);
        B12aSupport.Scripted scSkip = script(e, meng.getSeatId(), new B12aSupport.Scripted());
        setTurn(e, meng, Phase.JUDGE);
        meng.getTurnFlags().skipPhase(Phase.DRAW, "DEFAULT");
        e.step();
        assertEquals(0, scSkip.countPurpose("ls_yes:zaiQi"));
        assertEquals(2, meng.getHp());
    }

    @Test
    void wanShaLimitsOthersTaoInTurnButNotSelfRescueOrOtherTurns() {
        GameEngine e = engine(130017L, 49, null);
        Player jia = e.getState().getSeats().get(0);
        Player victim = e.getState().getSeats().get(1);
        Player other = e.getState().getSeats().get(2);
        setTurn(e, jia, Phase.PLAY);
        assertTrue(e.getSkillEngine().canUsePeachInDying(jia, victim));
        assertTrue(e.getSkillEngine().canUsePeachInDying(victim, victim));
        assertFalse(e.getSkillEngine().canUsePeachInDying(other, victim));
        setTurn(e, other, Phase.PLAY);
        assertTrue(e.getSkillEngine().canUsePeachInDying(other, victim));

        victim.setHp(1);
        Card tao = c(2101, 3, Suit.HEART);
        other.getHand().add(tao);
        setTurn(e, jia, Phase.PLAY);
        script(e, other.getSeatId(), new B12aSupport.Scripted().onType(RequestType.PEACH,
                RequestDecision.ofCard(tao.getUid())));
        e.dealDamage(victim, null, 1, "normal", null);
        assertTrue(victim.isDead());
        assertTrue(other.getHand().contains(tao));
    }

    @Test
    void luanWuLimitedOnceNearestOrderAndLossHpWhenNoSha() {
        GameEngine e = engine(130018L, 49, null);
        Player jia = e.getState().getSeats().get(0);
        setTurn(e, jia, Phase.PLAY);
        List<Player> ring = new ArrayList<>();
        for (int k = 1; k < 5; k++) {
            ring.add(e.getState().getSeats().get(k % 5));
        }
        List<Integer> shaAskOrder = new ArrayList<>();
        Card shaR0 = c(2501, 1, Suit.CLUB);
        Card shaR1 = c(2502, 1, Suit.CLUB);
        ring.get(0).getHand().add(shaR0);
        ring.get(1).getHand().add(shaR1);
        for (int ri = 2; ri < 4; ri++) {
            ring.get(ri).getHand().add(c(2510 + ri, 1, Suit.CLUB));
        }
        for (Player p : ring) {
            script(e, p.getSeatId(), new B12aSupport.Scripted().fallback(req -> {
                if (req.getType() == RequestType.SHA) {
                    shaAskOrder.add(p.getSeatId());
                    if (p.getSeatId() == ring.get(1).getSeatId()) {
                        return RequestDecision.ofCard(shaR1.getUid());
                    }
                    return RequestDecision.pass();
                }
                return RequestDecision.pass();
            }));
        }
        assertTrue(e.triggerActiveSkill(jia.getSeatId(), "luanWu", List.of(), List.of()));
        assertEquals(List.of(ring.get(0).getSeatId(), ring.get(1).getSeatId(),
                ring.get(2).getSeatId(), ring.get(3).getSeatId()), shaAskOrder);
        long hpLossEvents = e.getEventBus().getHistory().stream()
                .filter(ev -> "luan_wu".equals(ev.getAttributes().get("reason"))).count();
        assertEquals(3, hpLossEvents);
        assertEquals(1, e.getState().getGlobalMark("lim:" + jia.getSeatId() + ":118"));
        assertFalse(e.triggerActiveSkill(jia.getSeatId(), "luanWu", List.of(), List.of()));
    }

    @Test
    void weiMuBlocksBlackTricksLightningPassAndBlackNanmanNotRedTrick() {
        GameEngine e = engine(130019L, 49, null);
        Player jia = e.getState().getSeats().get(0);
        Player holder = e.getState().getSeats().get(1);
        Player nextAfterJia = e.getState().getSeats().get(2);
        assertTrue(e.isTargetProhibited(holder, jia, c(2201, Card.SPELL_SHUNSHOU, Suit.SPADE), true));
        assertFalse(e.isTargetProhibited(holder, jia, c(2202, Card.SPELL_SHUNSHOU, Suit.HEART), true));
        assertTrue(e.isTargetProhibited(holder, jia, c(2203, Card.SPELL_BINGLIANG, Suit.CLUB), true));

        Card lightning = new Card(2204, 11, 11, "闪电", Suit.SPADE, 1);
        jia.getJudgeArea().add(lightning);
        holder.getJudgeArea().clear();
        Card lightning2 = new Card(2205, 11, 11, "闪电", Suit.SPADE, 1);
        holder.getJudgeArea().add(lightning2);
        e.passLightningToNext(holder, lightning2);
        assertFalse(jia.getJudgeArea().contains(lightning2));
        assertTrue(nextAfterJia.getJudgeArea().contains(lightning2));
        assertTrue(e.isTargetProhibited(jia, jia, lightning, true) == false);

        Card blackNm = c(2206, Card.SPELL_NANMAN, Suit.SPADE);
        holder.getHand().add(blackNm);
        setTurn(e, holder, Phase.PLAY);
        B12aSupport.Scripted scJia = script(e, jia.getSeatId(), new B12aSupport.Scripted());
        e.playCard(blackNm.getUid(), List.of());
        assertEquals(0, scJia.log.stream().filter(r -> r.getType() == RequestType.SHA).count());
        assertEquals(jia.getMaxHp(), jia.getHp());
    }

    @Test
    void haoShiDrawsTwoExtraForcedGiveFloorAndFiveThreshold() {
        GameEngine e = engine(130020L, 50, null);
        Player lu = e.getState().getSeats().get(0);
        Player minTarget = e.getState().getSeats().get(1);
        lu.getHand().add(c(2301, 1, Suit.CLUB));
        lu.getHand().add(c(2302, 3, Suit.HEART));
        minTarget.getHand().add(c(2303, 1, Suit.CLUB));
        for (int oi = 2; oi < 5; oi++) {
            Player op = e.getState().getSeats().get(oi);
            for (int k = 0; k < 3; k++) {
                op.getHand().add(c(2330 + oi * 10 + k, 1, Suit.CLUB));
            }
        }
        setTurn(e, lu, Phase.DRAW);
        script(e, lu.getSeatId(), new B12aSupport.Scripted().on("ls_yes:haoShi", ok())
                .on("ls_seat:haoShi_target", seatPick(minTarget.getSeatId()))
                .on("haoShi_give", RequestDecision.pass()));
        e.step();
        assertEquals(3, lu.getHand().size());
        assertEquals(4, minTarget.getHand().size());

        GameEngine e2 = engine(130201L, 50, null);
        Player lu2 = e2.getState().getSeats().get(0);
        Player target2 = e2.getState().getSeats().get(1);
        lu2.getHand().add(c(2311, 1, Suit.CLUB));
        setTurn(e2, lu2, Phase.DRAW);
        script(e2, lu2.getSeatId(), new B12aSupport.Scripted().on("ls_yes:haoShi", ok()));
        e2.step();
        assertEquals(5, lu2.getHand().size());
        assertEquals(0, target2.getHand().size());
    }

    @Test
    void diMengCostSwapSnapshotsAndOncePerTurnWithZeroDiff() {
        GameEngine e = engine(130021L, 50, null, null);
        Player lu = e.getState().getSeats().get(0);
        Player t1 = e.getState().getSeats().get(1);
        Player t2 = e.getState().getSeats().get(2);
        Card costHand = c(2401, 1, Suit.CLUB);
        Card costEquip = B12aSupport.weapon(2402, "诸葛连弩");
        lu.getHand().add(costHand);
        lu.equip(new Equipment(costEquip, EquipSlot.WEAPON, 2, 0, 0));
        List<Integer> h1Uids = List.of(2403, 2404, 2405);
        for (int u : h1Uids) {
            t1.getHand().add(c(u, 1, Suit.CLUB));
        }
        t2.getHand().add(c(2406, 3, Suit.HEART));
        setTurn(e, lu, Phase.PLAY);
        assertTrue(e.triggerActiveSkill(lu.getSeatId(), "diMeng",
                List.of(t1.getSeatId(), t2.getSeatId()), List.of(costHand.getUid(), costEquip.getUid())));
        assertEquals(List.of(2406), t1.getHand().stream().map(Card::getUid).toList());
        List<Integer> t2Now = t2.getHand().stream().map(Card::getUid).sorted().toList();
        assertEquals(h1Uids.stream().sorted().toList(), t2Now);
        assertFalse(lu.getEquipment(EquipSlot.WEAPON).isPresent());
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(x -> x.getUid() == costEquip.getUid()));
        assertFalse(e.triggerActiveSkill(lu.getSeatId(), "diMeng",
                List.of(t1.getSeatId(), t2.getSeatId()), List.of()));

        GameEngine e2 = engine(130211L, 50, null, null);
        Player lu2 = e2.getState().getSeats().get(0);
        Player a = e2.getState().getSeats().get(1);
        Player b = e2.getState().getSeats().get(2);
        a.getHand().add(c(2410, 1, Suit.CLUB));
        b.getHand().add(c(2411, 3, Suit.HEART));
        setTurn(e2, lu2, Phase.PLAY);
        assertTrue(e2.triggerActiveSkill(lu2.getSeatId(), "diMeng",
                List.of(a.getSeatId(), b.getSeatId()), List.of()));
        assertEquals(List.of(2411), a.getHand().stream().map(Card::getUid).toList());
        assertEquals(List.of(2410), b.getHand().stream().map(Card::getUid).toList());
        assertEquals(0, e2.getState().getDiscardPile().size());
    }
}
