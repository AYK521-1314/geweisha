package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.B2Pack7Heroes;
import com.sgsreplica.core.sgs.ai.B2Pack8Heroes;
import com.sgsreplica.core.sgs.model.Hero;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** B2-P08 框架与池容量单测：31 将 / 63 新工厂 / 348 池 / 主动技 handled 契约。 */
class B2Pack8FrameworkPoolTest {
    @Test
    void pack8Has31HeroesAnd348Pool() {
        List<Hero> pack8 = B2Pack8Heroes.pack8All();
        assertEquals(31, pack8.size());
        assertEquals(317, B2Pack7Heroes.mixedPool317().size());
        assertEquals(348, B2Pack8Heroes.mixedPool348().size());
        Set<Integer> cids = new HashSet<>();
        for (Hero h : pack8) {
            assertTrue(cids.add(h.getGeneralId()), "cid 不重复");
        }
        assertTrue(cids.containsAll(List.of(432, 440, 500, 704, 705, 706, 1253, 1742,
                2239, 2561, 50201, 50601)));
    }

    @Test
    void all63NewFactoriesRegisteredAndDisjointFromPriorBatches() {
        List<Integer> allNew = new java.util.ArrayList<>(B2P08SkillIds.NEW_FACTORIES);
        allNew.addAll(B2P08SkillIds.DERIVED_NEW_FACTORIES);
        assertEquals(60, B2P08SkillIds.NEW_FACTORIES.size());
        assertEquals(3, B2P08SkillIds.DERIVED_NEW_FACTORIES.size());
        assertEquals(63, new HashSet<>(allNew).size());
        Set<Integer> prior = new HashSet<>(B2P07SkillIds.NEW_FACTORIES);
        prior.addAll(B2P07SkillIds.DERIVED_NEW_FACTORIES);
        for (int id : allNew) {
            assertFalse(prior.contains(id), "与 P07 重叠: " + id);
            assertTrue(GeneralSkillFactory.supports(id), "未注册: " + id);
            assertNotNull(GeneralSkillFactory.create(id));
        }
    }

    @Test
    void reusedIdenticalSkillsSupported() {
        List<Integer> reused = new java.util.ArrayList<>(B2P08SkillIds.REUSED_IDENTICAL);
        reused.addAll(B2P08SkillIds.REUSED_DERIVED);
        assertEquals(8, reused.size());
        for (int id : reused) {
            assertTrue(GeneralSkillFactory.supports(id), "复用技能未注册: " + id);
            assertNotNull(GeneralSkillFactory.create(id));
        }
        assertEquals("马术", GeneralSkillFactory.create(70).name());
        assertEquals("龙胆", GeneralSkillFactory.create(37).name());
        assertEquals("武圣", GeneralSkillFactory.create(685).name());
    }

    @Test
    void activeSkillClassesMarkHandled() throws Exception {
        Path dir = Path.of("src/main/java/com/sgsreplica/core/sgs/skill");
        int activeClasses = 0;
        for (String fn : List.of("B2P08SkillsA.java", "B2P08SkillsB.java",
                "B2P08SkillsC.java", "B2P08SkillsD.java")) {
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
        assertTrue(activeClasses >= 12, "主动技类数量不足: " + activeClasses);
    }
}
