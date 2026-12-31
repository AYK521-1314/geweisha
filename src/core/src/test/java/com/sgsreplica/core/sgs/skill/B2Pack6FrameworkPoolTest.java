package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.B2Pack6Heroes;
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

/** B2-P06 框架/池/双跑确定性回归单测。 */
class B2Pack6FrameworkPoolTest {
    @Test
    void all61NewSkillIdsSupportedWithoutOverlap() {
        for (int id : B2P06SkillIds.REGISTERED_BY_P06) {
            assertTrue(GeneralSkillFactory.supports(id), "P06 新技能 " + id + " 必须已注册");
        }
        assertEquals(61, B2P06SkillIds.REGISTERED_BY_P06.size());
        Set<Integer> prior = new HashSet<>();
        prior.addAll(B2P02SkillIds.REGISTERED_BY_P02);
        prior.addAll(B2P03SkillIds.REGISTERED_BY_P03);
        prior.addAll(B2P04SkillIds.REGISTERED_BY_P04);
        prior.addAll(B2P05SkillIds.REGISTERED_BY_P05);
        for (int id : B2P06SkillIds.REGISTERED_BY_P06) {
            assertFalse(prior.contains(id), "P06 与既有批次不得重叠：" + id);
        }
    }

    @Test
    void pack6AllHas33UniqueHeroesAndPoolIs284() {
        List<Hero> pack = B2Pack6Heroes.pack6All();
        assertEquals(33, pack.size());
        Set<Integer> ids = new HashSet<>();
        for (Hero h : pack) {
            assertTrue(ids.add(h.getGeneralId()), "cid 不重：" + h.getGeneralId());
            assertFalse(h.getSkillIds().isEmpty(), h.getName() + " 必须有初始技能");
            for (int s : h.getSkillIds()) {
                assertTrue(GeneralSkillFactory.supports(s),
                        h.getName() + " 技能 " + s + " 必须有工厂");
            }
        }
        assertEquals(284, B2Pack6Heroes.mixedPool284().size());
    }

    @Test
    void p06DoubleRunTraceAndStateTraceEqualAcrossFiveSeeds() {
        long[] seeds = {20261229L, 7777L, 54321L, 88888L, 20270102L};
        for (long seed : seeds) {
            var a = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B2Pack6Heroes.mixedPool284());
            var b = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B2Pack6Heroes.mixedPool284());
            assertEquals(a.traceHash(), b.traceHash(), "seed=" + seed + " traceHash 全等");
            assertEquals(a.stateTrace(), b.stateTrace(), "seed=" + seed + " stateTrace 全等");
        }
    }

    @Test
    void p06AiActiveAttrsUseB2p2Prefix() {
        var e = B2P06TestSupport.scene(1156, 115699L);
        B2P06TestSupport.me(e).getHand().add(
                com.sgsreplica.core.sgs.skill.B2P05TestSupport.c(11561, "杀",
                        com.sgsreplica.core.sgs.model.Suit.SPADE, 3));
        var attrs = new java.util.TreeMap<String, String>();
        B2P06Support.putActiveAttrs(e, B2P06TestSupport.me(e), attrs, new java.util.HashSet<>());
        assertEquals("sn_b2p2_shujian6", attrs.get("b2p2Action"), "主动技键统一 sn_b2p2_ 前缀");
    }

    @Test
    void p06AllRegistrationsAreDeterministic() {
        List<String> a = new ArrayList<>();
        for (int id : B2P06SkillIds.REGISTERED_BY_P06) {
            a.add(GeneralSkillFactory.create(id).id());
        }
        List<String> b = new ArrayList<>();
        for (int id : B2P06SkillIds.REGISTERED_BY_P06) {
            b.add(GeneralSkillFactory.create(id).id());
        }
        assertEquals(a, b, "同 SpellId 反复创建技能确定一致");
    }

    @Test
    void p06EveryHeroRunsDeterministicallyInAiSelfPlay() {
        for (Hero h : B2Pack6Heroes.pack6All()) {
            List<Hero> pool = new ArrayList<>();
            pool.add(h);
            pool.add(new Hero(8101, "陪练A", 4, List.of(), 1, 1, 0));
            pool.add(new Hero(8102, "陪练B", 4, List.of(), 1, 2, 0));
            pool.add(new Hero(8103, "陪练C", 4, List.of(), 1, 3, 0));
            pool.add(new Hero(8104, "陪练D", 4, List.of(), 1, 4, 0));
            long seed = 600000L + h.getGeneralId();
            var a = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), pool);
            var b = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), pool);
            assertEquals(a.traceHash(), b.traceHash(), h.getName() + "(" + h.getGeneralId() + ") 双跑全等");
        }
    }

    @Test
    void p06EverySkillHandlesNeutralContextWithoutException() {
        var e = B2P06TestSupport.scene(1150, 115000L);
        for (int id : B2P06SkillIds.REGISTERED_BY_P06) {
            BaseGeneralSkill sk = (BaseGeneralSkill) GeneralSkillFactory.create(id);
            SkillContext ctx = new SkillContext(e, TriggerTiming.TURN_START)
                    .setActor(B2P06TestSupport.me(e));
            assertDoesNotThrow(() -> sk.canTrigger(ctx), "技能 " + id + " 空场景不得抛异常");
        }
    }
}
