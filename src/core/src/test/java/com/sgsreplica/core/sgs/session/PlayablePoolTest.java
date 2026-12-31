package com.sgsreplica.core.sgs.session;

import com.sgsreplica.core.sgs.model.Hero;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 可上场全池（标准 26 + 风火林山阴雷神 + B2 扩展 379 池）与选将开局契约。 */
class PlayablePoolTest {

    @Test
    void playablePoolCoversExtensionHeroes() {
        List<Hero> pool = MatchSetup.playablePool();
        assertEquals(379, pool.size(), "可上场全池 379 名");
        Set<Integer> ids = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (Hero h : pool) {
            assertTrue(ids.add(h.getGeneralId()), "generalId 不重复: " + h.getGeneralId());
            names.add(h.getName());
        }
        // 标准、神将、B2 扩展典型将都在池内
        assertTrue(ids.contains(1), "刘备");
        assertTrue(ids.contains(201), "神关羽");
        assertTrue(ids.contains(508), "王朗");
        assertTrue(ids.contains(565), "刘徽");
        assertTrue(ids.contains(53001), "B2P09 扩展将");
        assertTrue(names.contains("王朗"));
        assertTrue(names.contains("刘徽"));
    }

    @Test
    void resolveHeroesAcceptsExtensionPicks() {
        List<Integer> picks = List.of(508, 53001, 201);
        List<Hero> resolved = MatchSetup.resolveHeroes(picks, 5, 20270101L);
        assertEquals(5, resolved.size());
        assertEquals(508, resolved.get(0).getGeneralId(), "首位按玩家选将顺序");
        assertEquals(53001, resolved.get(1).getGeneralId());
        assertEquals(201, resolved.get(2).getGeneralId());
        List<Integer> ids = new ArrayList<>();
        for (Hero h : resolved) {
            assertFalse(ids.contains(h.getGeneralId()), "补位不与选将重复");
            ids.add(h.getGeneralId());
        }
    }

    @Test
    void resolveHeroesFallsBackToExtensionPoolWhenTwoPicked() {
        // 选 2 名扩展将 + 8 人局：补位必须来自扩展池也能填满（以前只有标准 26 将补）
        List<Hero> resolved = MatchSetup.resolveHeroes(List.of(508, 565), 8, 777L);
        assertEquals(8, resolved.size());
        Set<Integer> ids = new HashSet<>();
        for (Hero h : resolved) {
            assertTrue(ids.add(h.getGeneralId()));
        }
        assertTrue(ids.contains(508));
        assertTrue(ids.contains(565));
    }

    @Test
    void resolveHeroesIsDeterministic() {
        List<Hero> a = MatchSetup.resolveHeroes(List.of(508), 6, 424242L);
        List<Hero> b = MatchSetup.resolveHeroes(List.of(508), 6, 424242L);
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).getGeneralId(), b.get(i).getGeneralId());
        }
    }
}
