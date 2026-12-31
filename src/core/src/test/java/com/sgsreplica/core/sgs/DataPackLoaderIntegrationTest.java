package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.data.DataPackLoader;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 可选 datapack 集成测：仅当通过 -Dsgs.datapack.dir=<目录> 显式传入路径时执行。
 * 路径由外部注入，测试与 main 源码均不含任何硬编码工作区绝对路径。
 */
@EnabledIfSystemProperty(named = "sgs.datapack.dir", matches = ".+")
class DataPackLoaderIntegrationTest {
    @Test
    void loadsRealCardsAndHeroesWithoutInferringSuitFromColor() {
        Path dir = Path.of(System.getProperty("sgs.datapack.dir"));
        List<Card> all = DataPackLoader.loadCards(dir.resolve("app.config.cards.json"));
        assertEquals(1737, all.size(), "本地 cards.json 全表行数锚点");
        assertTrue(all.stream().allMatch(c -> c.getSuit() == Suit.UNKNOWN), "不得用 datapack Color 反推花色");
        assertFalse(all.get(0).isBlack(), "UNKNOWN 花色不判黑");

        List<Card> filtered = DataPackLoader.loadCards(dir.resolve("app.config.cards.json"), Set.of(1, 2, 3, 11, 84, 85));
        assertFalse(filtered.isEmpty());
        assertTrue(filtered.stream().allMatch(c -> Set.of(1, 2, 3, 11, 84, 85).contains(c.getSpellId())));

        List<Hero> heroes = DataPackLoader.loadHeroes(dir.resolve("app.config.character.json"), Set.of(1, 2));
        assertEquals(2, heroes.size());
        Hero liuBei = heroes.stream().filter(h -> h.getGeneralId() == 1).findFirst().orElseThrow();
        assertEquals("刘备", liuBei.getName());
        assertEquals(4, liuBei.getHpLimit());
        assertEquals(List.of(31, 32), liuBei.getSkillIds());
    }
}
