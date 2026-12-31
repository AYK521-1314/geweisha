package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.B2Pack5Heroes;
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

/** B2-P05 框架/池/双跑确定性回归单测。 */
class B2Pack5FrameworkPoolTest {
    @Test
    void all47NewAnd12ReusedSkillIdsSupportedWithoutOverlap() {
        for (int id : B2P05SkillIds.REGISTERED_BY_P05) {
            assertTrue(GeneralSkillFactory.supports(id), "P05 新技能 " + id + " 必须已注册");
        }
        for (int id : B2P05SkillIds.REUSED_SPELL_IDS) {
            assertTrue(GeneralSkillFactory.supports(id), "复用技能 " + id + " 必须已注册");
        }
        assertEquals(47, B2P05SkillIds.REGISTERED_BY_P05.size());
        assertEquals(12, B2P05SkillIds.REUSED_SPELL_IDS.size());
        Set<Integer> prior = new HashSet<>();
        prior.addAll(B2P02SkillIds.REGISTERED_BY_P02);
        prior.addAll(B2P03SkillIds.REGISTERED_BY_P03);
        prior.addAll(B2P04SkillIds.REGISTERED_BY_P04);
        for (int id : B2P05SkillIds.REGISTERED_BY_P05) {
            assertFalse(prior.contains(id), "P05 与既有批次不得重叠：" + id);
        }
    }

    @Test
    void pack5AllHas33UniqueHeroesAndPoolIs251() {
        List<Hero> pack = B2Pack5Heroes.pack5All();
        assertEquals(33, pack.size());
        Set<Integer> ids = new HashSet<>();
        for (Hero h : pack) {
            assertTrue(ids.add(h.getGeneralId()), "cid 不重：" + h.getGeneralId());
            for (int s : h.getSkillIds()) {
                assertTrue(GeneralSkillFactory.supports(s),
                        h.getName() + " 技能 " + s + " 必须有工厂");
            }
        }
        assertEquals(251, B2Pack5Heroes.mixedPool251().size());
    }

    @Test
    void p05DoubleRunTraceAndStateTraceEqualAcrossFiveSeeds() {
        long[] seeds = {20261228L, 8888L, 12345L, 99999L, 20270101L};
        for (long seed : seeds) {
            var a = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B2Pack5Heroes.mixedPool251());
            var b = SelfPlayRunner.runGame(GameConfig.standard5(seed), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B2Pack5Heroes.mixedPool251());
            assertEquals(a.traceHash(), b.traceHash(), "seed=" + seed + " traceHash 全等");
            assertEquals(a.stateTrace(), b.stateTrace(), "seed=" + seed + " stateTrace 全等");
        }
    }

    @Test
    void p05AiActiveAttrsUseB2p2Prefix() {
        var e = B2P05TestSupport.scene(339, 33999L);
        var attrs = new java.util.TreeMap<String, String>();
        B2P05Support.putActiveAttrs(e, B2P05TestSupport.me(e), attrs, new java.util.HashSet<>());
        assertEquals("sn_b2p2_anguo5", attrs.get("b2p2Action"), "主动技键统一 sn_b2p2_ 前缀");
    }

    @Test
    void p05XianSiOutsideCardsVisibleInStateTrace() {
        var r = SelfPlayRunner.runGame(GameConfig.standard5(31501L), AiPlayerController.SHARED,
                StandardDeck.buildWithJunZheng(), List.of(new Hero(315, "刘封", 4,
                        List.of(449), 1, 2, 0),
                        new Hero(8101, "陪练A", 4, List.of(), 1, 1, 0),
                        new Hero(8102, "陪练B", 4, List.of(), 1, 3, 0),
                        new Hero(8103, "陪练C", 4, List.of(), 1, 4, 0),
                        new Hero(8104, "陪练D", 4, List.of(), 1, 1, 0)));
        assertTrue(r.stateTrace().contains("out="), "外挂【逆】进入 stateTrace");
    }

    @Test
    void p05AllRegistrationsAreDeterministic() {
        List<String> a = new ArrayList<>();
        for (int id : B2P05SkillIds.REGISTERED_BY_P05) {
            a.add(GeneralSkillFactory.create(id).id());
        }
        List<String> b = new ArrayList<>();
        for (int id : B2P05SkillIds.REGISTERED_BY_P05) {
            b.add(GeneralSkillFactory.create(id).id());
        }
        assertEquals(a, b, "同 SpellId 反复创建技能确定一致");
    }
}
