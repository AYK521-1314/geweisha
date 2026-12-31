package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.B20Heroes;
import com.sgsreplica.core.sgs.ai.B2Pack1Heroes;
import com.sgsreplica.core.sgs.ai.ShenHeroes;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.skill.B2SkillIds;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.Skill;
import com.sgsreplica.core.sgs.skill.SkillTag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** B2 全量枚举 TSV、787 分包计划、676 图鉴实机口径、102 池与立绘映射守护测试。 */
class B2PlanAndPoolGuardTest {
    private static Path repoRoot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null) {
            if (Files.isRegularFile(p.resolve("data/sk_b1.json"))) {
                return p;
            }
            p = p.getParent();
        }
        throw new IllegalStateException("未找到工程根目录 data/sk_b1.json");
    }

    private static List<String[]> tsvRows() throws Exception {
        List<String> lines = Files.readAllLines(repoRoot().resolve("docs/b2_pack_plan_full.tsv"));
        List<String[]> out = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            out.add(lines.get(i).split("\t", -1));
        }
        return out;
    }

    @Test
    void tsvEnumeratesAll95CharacterExTypesWithoutWhitelistAnd2760Rows() throws Exception {
        List<String> lines = Files.readAllLines(repoRoot().resolve("docs/b2_pack_plan_full.tsv"));
        assertEquals(96, lines.size(), "表头 + 95 个 character.exType 原值行");
        String[] head = lines.get(0).split("\t", -1);
        assertEquals(18, head.length);
        Set<String> exTypes = new HashSet<>();
        long sumCharRows = 0;
        for (String[] r : tsvRows()) {
            assertEquals(18, r.length, "每行 18 列无制表符串列");
            exTypes.add(r[0]);
            sumCharRows += Long.parseLong(r[3]);
        }
        assertEquals(95, exTypes.size(), "95 个 exType 原值全量枚举，不预设白名单");
        assertTrue(exTypes.contains("GCETInvalid") && exTypes.contains("GCETNormal")
                && exTypes.contains("GCETGaoShanYangZhi"));
        assertEquals(2760L, sumCharRows);
    }

    @Test
    void tsvCrossColumnSumsReconcile887_788_100And2760() throws Exception {
        long s887 = 0, s100 = 0, s788 = 0, sRem787 = 0, sResid = 0, s676ByChar = 0;
        for (String[] r : tsvRows()) {
            s887 += Long.parseLong(r[5]);
            s100 += Long.parseLong(r[6]);
            s788 += Long.parseLong(r[7]);
            sRem787 += Long.parseLong(r[8]);
            sResid += Long.parseLong(r[11]);
            s676ByChar += Long.parseLong(r[9]);
        }
        assertEquals(887, s887);
        assertEquals(100, s100, "100 池全部含于 887");
        assertEquals(788, s788, "887-99=788");
        assertEquals(787, sRem787, "100 池后 887 内未实装 787");
        assertEquals(1873, sResid);
        assertEquals(2760, s887 + sResid, "887 与非 887 残留精确配平 2760");
        // 676 图鉴将按 character.exType 统计时合计仍是 676（每个 cid 只属一个 character.exType）
        assertEquals(676, s676ByChar);
    }

    @Test
    void batchesCoverExactly787CandidatesAndTsvBatchMappingMatches() throws Exception {
        String json = Files.readString(repoRoot().resolve("docs/b2_batches_plan.json"));
        List<List<Integer>> allBatchesCids = new ArrayList<>();
        Matcher m = Pattern.compile("\"batchId\": \"(B2-P\\d+)\"[\\s\\S]*?\"cids\": \\[([^\\]]*)\\]").matcher(json);
        Map<String, List<Integer>> byBatch = new HashMap<>();
        while (m.find()) {
            List<Integer> cids = new ArrayList<>();
            String body = m.group(2).replaceAll("\\s+", "");
            if (!body.isEmpty()) {
                for (String part : body.split(",")) {
                    cids.add(Integer.parseInt(part));
                }
            }
            byBatch.put(m.group(1), cids);
            allBatchesCids.add(cids);
        }
        assertEquals(26, byBatch.size());
        assertEquals(List.of(508, 565), byBatch.get("B2-P01"), "第 1 包高山仰止为王朗 508 + 刘徽 565");
        Set<Integer> flat = new HashSet<>();
        int sum = 0;
        for (int i = 0; i < allBatchesCids.size(); i++) {
            List<Integer> list = allBatchesCids.get(i);
            sum += list.size();
            flat.addAll(list);
            if (i >= 1) {
                assertTrue(list.size() >= 17 && list.size() <= 40, "后续批次规模控制在 17~40");
            }
        }
        assertEquals(787, sum);
        assertEquals(787, flat.size(), "787 候选在各批次间不重不漏");
        // TSV cid@批次列映射集合与批次 JSON 完全一致
        Map<Integer, String> tsvMap = new HashMap<>();
        for (String[] r : tsvRows()) {
            if (!"-".equals(r[15])) {
                for (String pair : r[15].split(";")) {
                    String[] kv = pair.split("@");
                    tsvMap.put(Integer.parseInt(kv[0]), kv[1]);
                }
            }
        }
        assertEquals(787, tsvMap.size());
        for (var e : byBatch.entrySet()) {
            for (Integer cid : e.getValue()) {
                assertEquals(e.getKey(), tsvMap.get(cid));
            }
        }
    }

    @Test
    void verifiedLiveAtlasNineCategoriesSumTo676() throws Exception {
        String text = Files.readString(repoRoot().resolve("docs/b2_atlas676_verified.json"));
        Map<String, Integer> expect = Map.of("标准包", 26, "神话再临", 60, "一将成名", 78, "星火燎原", 48,
                "限定专属", 36, "群英荟萃", 345, "星河璀璨", 21, "谋", 47, "威", 15);
        // Map.of 上限 10 对，正好 9 对
        Map<String, Integer> got = new HashMap<>();
        Matcher m = Pattern.compile("\"category\": \"([^\"]+)\",\\s*\"count\": (\\d+)").matcher(text);
        while (m.find()) {
            got.put(m.group(1), Integer.parseInt(m.group(2)));
        }
        assertEquals(expect, got);
        long total = got.values().stream().mapToLong(Integer::longValue).sum();
        assertEquals(676, total);
        long cidCount = text.split("\"cid\":").length - 1;
        assertEquals(676, cidCount);
    }

    @Test
    void pool102AddsPack1WithoutChangingPool100Or99() {
        List<Hero> p102 = B2Pack1Heroes.mixedPool102();
        List<Hero> p100 = B20Heroes.mixedPool100();
        List<Hero> p99 = ShenHeroes.mixedPool99();
        assertEquals(102, p102.size());
        assertEquals(100, p100.size());
        assertEquals(99, p99.size());
        Set<Integer> ids = new HashSet<>();
        for (Hero h : p102) {
            ids.add(h.getGeneralId());
        }
        assertEquals(102, ids.size(), "102 池 cid 无重复（神典韦 218 不重复加）");
        for (Hero h : p100) {
            assertTrue(ids.contains(h.getGeneralId()));
        }
        assertEquals(508, p102.get(100).getGeneralId());
        assertEquals(565, p102.get(101).getGeneralId());
    }

    @Test
    void allFivePack1SpellsRegisteredWithOfficialSkillTags() {
        B2SkillIds.register();
        for (int id : new int[]{280, 281, 1986, 1987, 1988}) {
            assertTrue(GeneralSkillFactory.supports(id), "SpellId " + id + " 已注册进 GeneralSkillFactory");
        }
        assertTrue(GeneralSkillFactory.create(280).tags().contains(SkillTag.ACTIVE));
        assertTrue(GeneralSkillFactory.create(281).tags().contains(SkillTag.LOCKED));
        assertTrue(GeneralSkillFactory.create(1986).tags().contains(SkillTag.LOCKED));
        assertTrue(GeneralSkillFactory.create(1987).tags().contains(SkillTag.LOCKED));
        assertTrue(GeneralSkillFactory.create(1988).tags().contains(SkillTag.AWAKENING));
        Skill qu = GeneralSkillFactory.create(2758);
        assertTrue(qu.tags().contains(SkillTag.TRIGGERED), "B2-0 烈计标签未被本批改动");
    }

    @Test
    void portraitMapAndFrozenVersionJsonContainPack1PortraitKeys() throws Exception {
        String mapJson = Files.readString(repoRoot().resolve("docs/b2_pack1_portrait_map.json"));
        assertTrue(mapJson.contains("seat/static/150801.png"));
        assertTrue(mapJson.contains("head/156501.png"));
        assertTrue(mapJson.contains("big/static/1150801.png"));
        assertTrue(mapJson.contains("big/static/156501.png"));
        String version = Files.readString(repoRoot().resolve("data/version.json"));
        assertTrue(version.contains("res/assets/runtime/general/seat/static/150801.png"));
        assertTrue(version.contains("res/assets/runtime/general/head/156501.png"));
    }

    @Test
    void crossTableExTypeDifferenceExplicitlyRecordedInTsv() throws Exception {
        boolean found565Row = false;
        boolean found508InOnline = false;
        for (String[] r : tsvRows()) {
            if ("GCETGaoShanYangZhi".equals(r[0])) {
                found565Row = true;
                assertEquals("1", r[3], "character.exType 高山仰止细包 1 行已如实披露");
                assertTrue(r[16].contains("565:刘徽:hp4:c4:S1986,1987,1988"));
                assertTrue(r[15].contains("565@B2-P01"));
            }
            if ("GCETOnline".equals(r[0])) {
                found508InOnline = r[16].contains("508:王朗:hp3:c1:S280,281");
            }
        }
        assertTrue(found565Row || found508InOnline);
        assertTrue(found508InOnline, "508 王朗在 character.exType 记 GCETOnline 但批次归第 1 包已披露");
    }

    @Test
    void pool102SelfPlayHundredBatchCleanAndDeterministic() {
        var b1 = com.sgsreplica.core.sgs.ai.SelfPlayRunner.runJunZhengBatch(
                100, 20261228L, B2Pack1Heroes.mixedPool102());
        var b2 = com.sgsreplica.core.sgs.ai.SelfPlayRunner.runJunZhengBatch(
                100, 20261228L, B2Pack1Heroes.mixedPool102());
        assertEquals(100, b1.finishedNormallyCount);
        assertEquals(0, b1.exceptionCount);
        assertEquals(0, b1.maxRoundsExceededCount);
        assertEquals(0, b1.maxStepsExceededCount);
        assertEquals(0, b1.illegalAiAttemptsTotal);
        assertEquals(b1.traceHashes, b2.traceHashes, "102 池批量 traceHashes 双跑全等");
        assertEquals(b1.stateTraces, b2.stateTraces, "102 池批量 stateTraces 双跑全等");
    }
}
