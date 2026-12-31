package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.B2Pack8Heroes;
import com.sgsreplica.core.sgs.ai.B2Pack9Heroes;
import com.sgsreplica.core.sgs.model.Hero;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** B2-P09 框架、379 池与滚动网格契约单测。 */
class B2Pack9FrameworkPoolTest {
    @Test
    void pack9Has31HeroesAnd379Pool() {
        List<Hero> pack9 = B2Pack9Heroes.pack9All();
        assertEquals(31, pack9.size());
        assertEquals(348, B2Pack8Heroes.mixedPool348().size());
        assertEquals(379, B2Pack9Heroes.mixedPool379().size());
        Set<Integer> cids = new HashSet<>();
        for (Hero h : pack9) {
            assertTrue(cids.add(h.getGeneralId()), "cid 不重复");
        }
        assertTrue(cids.containsAll(List.of(230, 235, 550, 583, 600, 611, 700, 703, 707, 708, 1986, 53001)));
    }

    @Test
    void all65NewFactoriesRegisteredAndDisjoint() {
        List<Integer> allNew = new ArrayList<>(B2P09SkillIds.NEW_FACTORIES);
        for (int id : B2P09SkillIds.DERIVED_NEW_FACTORIES) {
            if (!allNew.contains(id)) {
                allNew.add(id);
            }
        }
        assertEquals(63, B2P09SkillIds.NEW_FACTORIES.size());
        assertEquals(65, allNew.size());
        Set<Integer> prior = new HashSet<>(B2P08SkillIds.NEW_FACTORIES);
        prior.addAll(B2P08SkillIds.DERIVED_NEW_FACTORIES);
        for (int id : allNew) {
            assertFalse(prior.contains(id), "与 P08 重叠: " + id);
            assertTrue(GeneralSkillFactory.supports(id), "未注册: " + id);
            assertNotNull(GeneralSkillFactory.create(id));
        }
        assertTrue(GeneralSkillFactory.registeredView().size() >= 710);
    }

    @Test
    void activeSkillClassesMarkHandled() throws Exception {
        Path dir = Path.of("src/main/java/com/sgsreplica/core/sgs/skill");
        int activeClasses = 0;
        for (String fn : List.of("B2P09SkillsA.java", "B2P09SkillsB.java",
                "B2P09SkillsC.java", "B2P09SkillsD.java")) {
            String src = Files.readString(dir.resolve(fn));
            int idx = 0;
            while ((idx = src.indexOf("SkillTag.ACTIVE", idx)) >= 0) {
                int end = src.indexOf("public static final class", idx);
                String segment = src.substring(idx, end > idx ? end : src.length());
                assertTrue(segment.contains("setFlag(\"handled\", true)"),
                        fn + " 主动技缺少 handled=true");
                activeClasses++;
                idx = end > idx ? end : src.length();
            }
        }
        assertTrue(activeClasses >= 10, "主动技类数量不足: " + activeClasses);
    }

    @Test
    void scrollGridContractInGameView() throws Exception {
        String src = Files.readString(Path.of("../game/src/main/java/com/sgsreplica/game/MatchSetupView.java"));
        assertTrue(src.contains("GRID_COLS = 8"));
        assertTrue(src.contains("GRID_VISIBLE_ROWS = 6"));
        assertTrue(src.contains("handleScroll(float amountY)"));
        assertTrue(src.contains("handleDragPixels(float deltaScreenY)"));
        assertTrue(src.contains("B2Pack9Heroes.pack9All()"));
    }
}
