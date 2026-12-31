package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.B2Pack4Heroes;
import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.sgsreplica.core.sgs.skill.B2P04TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P04 框架/池/守护测试（注册、218 池、stateTrace 与双跑确定性）。 */
class B2Pack4FrameworkPoolTest {
    @Test
    void pack4Has36UniqueHeroesAndPool218() {
        List<Hero> pack = B2Pack4Heroes.pack4All();
        assertEquals(36, pack.size());
        Set<Integer> ids = new HashSet<>();
        for (Hero h : pack) {
            assertTrue(ids.add(h.getGeneralId()), "cid 不重复");
        }
        assertEquals(218, B2Pack4Heroes.mixedPool218().size(), "182 + 36 = 218");
        assertEquals(182, com.sgsreplica.core.sgs.ai.B2Pack3Heroes.mixedPool182().size());
    }

    @Test
    void all59SkillFactoriesRegistered() {
        assertEquals(59, B2P04SkillIds.REGISTERED_BY_P04.size());
        assertEquals(6, B2P04SkillIds.REUSED_SPELL_IDS.size());
        for (int sid : B2P04SkillIds.REGISTERED_BY_P04) {
            assertNotNull(GeneralSkillFactory.create(sid), "SpellId " + sid + " 注册存在");
        }
    }

    @Test
    void derivedSkillsRegisteredForAwakening() {
        assertNotNull(GeneralSkillFactory.create(1449), "排异派生");
        assertNotNull(GeneralSkillFactory.create(1464), "荐言派生");
        assertNotNull(GeneralSkillFactory.create(2715), "威重派生");
        assertNotNull(GeneralSkillFactory.create(111), "崩坏复用");
    }

    @Test
    void reworkedSkillsArePlayableInEngine() {
        GameEngine e = scene(295, 29599L);
        Player o = me(e), v = at(e, 1);
        int hp0 = v.getHp();
        e.dealDamage(v, o, 1, "normal", c(4391, "杀", Suit.SPADE, 9));
        assertEquals(hp0 - 1, v.getHp());
        assertTrue(o.getActiveGeneralSkillIds().contains(418));
    }

    @Test
    void globalMarksAppearInStateTrace() {
        GameEngine e = scene(302, 30299L);
        Player o = me(e);
        e.getState().setGlobalMark("tm:b2P4TraceProbe:" + o.getSeatId(), 7);
        assertTrue(e.getState().toTraceString().contains("tm:b2P4TraceProbe:"), "全局标记进 stateTrace");
    }

    @Test
    void activeAiAttrsDeterministicForPack4Hero() {
        GameEngine e = scene(304, 30499L);
        Player o = me(e);
        Card cost = c(4392, "杀", Suit.SPADE, 8);
        o.getHand().add(cost);
        java.util.Map<String, String> attrs = new java.util.HashMap<>();
        B2P04Support.putActiveAttrs(e, o, attrs, new HashSet<>());
        assertTrue(attrs.containsKey("b2p2Action"), "AI 主动技属性已写入");
        assertTrue(attrs.get("b2p2Action").startsWith("sn_b2p2_"));
    }

    @Test
    void selfPlay218PoolDoubleRunEqual() {
        var a = SelfPlayRunner.runGame(GameConfig.standard5(20261229L), AiPlayerController.SHARED,
                StandardDeck.buildWithJunZheng(), B2Pack4Heroes.mixedPool218());
        var b = SelfPlayRunner.runGame(GameConfig.standard5(20261229L), AiPlayerController.SHARED,
                StandardDeck.buildWithJunZheng(), B2Pack4Heroes.mixedPool218());
        assertEquals(a.traceHash(), b.traceHash(), "traceHash 双跑全等");
        assertEquals(a.stateTrace(), b.stateTrace(), "stateTrace 双跑全等");
        assertEquals(0, a.illegalAiAttempts(), "AI 非法为 0");
    }
}
