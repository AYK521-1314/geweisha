package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.B2Pack7Heroes;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.model.Hero;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** B2-P07 框架/池/双跑确定性回归单测。 */
class B2Pack7FrameworkPoolTest {
    @Test
    void all64NewSkillIdsSupportedWithoutOverlap() {
        for (int id : B2P07SkillIds.NEW_FACTORIES) {
            assertTrue(GeneralSkillFactory.supports(id), "P07 新技能 " + id + " 必须已注册");
        }
        assertEquals(64, B2P07SkillIds.NEW_FACTORIES.size());
        Set<Integer> prior = new HashSet<>();
        prior.addAll(B2P02SkillIds.REGISTERED_BY_P02);
        prior.addAll(B2P03SkillIds.REGISTERED_BY_P03);
        prior.addAll(B2P04SkillIds.REGISTERED_BY_P04);
        prior.addAll(B2P05SkillIds.REGISTERED_BY_P05);
        prior.addAll(B2P06SkillIds.REGISTERED_BY_P06);
        for (int id : B2P07SkillIds.NEW_FACTORIES) {
            assertFalse(prior.contains(id), "P07 与既有批次不得重叠：" + id);
        }
        assertEquals(List.of(239, 810), B2P07SkillIds.DERIVED_NEW_FACTORIES);
        for (int id : B2P07SkillIds.DERIVED_NEW_FACTORIES) {
            assertTrue(GeneralSkillFactory.supports(id), "P07 派生新技能 " + id + " 必须已注册");
            assertFalse(prior.contains(id), "P07 派生技能与既有批次不得重叠：" + id);
        }
        assertEquals(List.of(51, 70, 795), B2P07SkillIds.REUSED_IDENTICAL);
        for (int id : B2P07SkillIds.REUSED_IDENTICAL) {
            assertTrue(GeneralSkillFactory.supports(id), "同 ID 精确复用工厂 " + id + " 必须存在");
        }
    }

    @Test
    void pack7AllHas33UniqueHeroesAndPoolIs317() {
        List<Hero> pack = B2Pack7Heroes.pack7All();
        assertEquals(33, pack.size());
        Set<Integer> ids = new HashSet<>();
        for (Hero h : pack) {
            assertTrue(ids.add(h.getGeneralId()), "cid 不重：" + h.getGeneralId());
            assertFalse(h.getSkillIds().isEmpty(), h.getName() + " 必须有初始技能");
            for (int s : h.getSkillIds()) {
                assertTrue(GeneralSkillFactory.supports(s), h.getName() + " 技能 " + s + " 必须有工厂");
            }
        }
        assertEquals(317, B2Pack7Heroes.mixedPool317().size());
    }

    @Test
    void p07DoubleRunTraceAndStateTraceEqualAcrossFiveSeeds() {
        long[] seeds = {20261230L, 6666L, 65432L, 77777L, 20270103L};
        for (long seed : seeds) {
            var a = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B2Pack7Heroes.mixedPool317());
            var b = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B2Pack7Heroes.mixedPool317());
            assertEquals(a.traceHash(), b.traceHash(), "seed=" + seed + " traceHash 全等");
            assertEquals(a.stateTrace(), b.stateTrace(), "seed=" + seed + " stateTrace 全等");
        }
    }

    @Test
    void p07AiActiveAttrsUseB2p2Prefix() {
        var e = B2P07TestSupport.scene(427, 427099L);
        B2P07TestSupport.me(e).getHand().add(
                com.sgsreplica.core.sgs.skill.B2P05TestSupport.c(42701, "杀",
                        com.sgsreplica.core.sgs.model.Suit.SPADE, 3));
        var attrs = new java.util.TreeMap<String, String>();
        B2P07Support.putActiveAttrs(e, B2P07TestSupport.me(e), attrs, new java.util.HashSet<>());
        assertEquals("sn_b2p2_juesi7", attrs.get("b2p2Action"), "主动技键统一 sn_b2p2_ 前缀");
    }

    @Test
    void p07AllRegistrationsAreDeterministic() {
        List<String> a = new ArrayList<>();
        for (int id : B2P07SkillIds.NEW_FACTORIES) {
            a.add(GeneralSkillFactory.create(id).id());
        }
        List<String> b = new ArrayList<>();
        for (int id : B2P07SkillIds.NEW_FACTORIES) {
            b.add(GeneralSkillFactory.create(id).id());
        }
        assertEquals(a, b, "同 SpellId 反复创建技能确定一致");
    }

    @Test
    void p07EveryHeroRunsDeterministicallyInAiSelfPlay() {
        for (Hero h : B2Pack7Heroes.pack7All()) {
            List<Hero> pool = new ArrayList<>();
            pool.add(h);
            pool.add(new Hero(9201, "陪练A", 4, List.of(), 1, 1, 0));
            pool.add(new Hero(9202, "陪练B", 4, List.of(), 1, 2, 0));
            pool.add(new Hero(9203, "陪练C", 4, List.of(), 1, 3, 0));
            pool.add(new Hero(9204, "陪练D", 4, List.of(), 1, 4, 0));
            long seed = 700000L + h.getGeneralId();
            var a = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), pool);
            var b = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), pool);
            assertEquals(a.traceHash(), b.traceHash(), h.getName() + "(" + h.getGeneralId() + ") 双跑全等");
        }
    }

    @Test
    void p07EverySkillHandlesNeutralContextWithoutException() {
        var e = B2P07TestSupport.scene(400, 700000L);
        for (int id : B2P07SkillIds.NEW_FACTORIES) {
            BaseGeneralSkill sk = (BaseGeneralSkill) GeneralSkillFactory.create(id);
            SkillContext ctx = new SkillContext(e, TriggerTiming.TURN_START)
                    .setActor(B2P07TestSupport.me(e));
            assertDoesNotThrow(() -> sk.canTrigger(ctx), "技能 " + id + " 空场景不得抛异常");
        }
    }
}
