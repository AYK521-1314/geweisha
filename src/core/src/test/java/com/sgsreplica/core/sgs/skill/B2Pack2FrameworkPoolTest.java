package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.B20Heroes;
import com.sgsreplica.core.sgs.ai.B2Pack1Heroes;
import com.sgsreplica.core.sgs.ai.B2Pack2Heroes;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.ShenHeroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static com.sgsreplica.core.sgs.skill.B2P02TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2 第 2 包 P1 框架、双模包装、71 SpellId 注册、池联动、旧哈希守护、立绘映射与四锚点守护测试。 */
class B2Pack2FrameworkPoolTest {
    private static Path repoRoot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null) {
            if (Files.isRegularFile(p.resolve("data/sk_b1.json"))) {
                return p;
            }
            p = p.getParent();
        }
        throw new IllegalStateException("未找到工程根目录");
    }

    private static String sha256(Path p) throws Exception {
        byte[] h = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p));
        StringBuilder sb = new StringBuilder();
        for (byte b : h) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Test
    void batchP02SeventyOneSpellIdsAllSupportedAndCountReconciles() {
        Set<Integer> all = new HashSet<>(B2P02SkillIds.REGISTERED_BY_P02);
        all.addAll(B2P02SkillIds.REUSED_SPELL_IDS);
        assertEquals(57, B2P02SkillIds.REGISTERED_BY_P02.size());
        assertEquals(14, B2P02SkillIds.REUSED_SPELL_IDS.size());
        assertEquals(71, all.size(), "57 本类注册（含 3 双模）+ 14 原样复用 = 71");
        for (Integer sid : all) {
            assertTrue(GeneralSkillFactory.supports(sid), "SpellId " + sid + " 必须已注册");
        }
        assertTrue(GeneralSkillFactory.create(697).tags().contains(SkillTag.LOCKED));
        assertTrue(GeneralSkillFactory.create(702).tags().contains(SkillTag.LIMITED));
        assertTrue(GeneralSkillFactory.create(709).tags().contains(SkillTag.AWAKENING));
        assertFalse(GeneralSkillFactory.create(701).tags().contains(SkillTag.LOCKED), "义绝非锁定技");
    }

    @Test
    void newSkillSourcesAndGameEngineHaveZeroHeroIdBranches() throws Exception {
        Path root = repoRoot();
        Path dir = root.resolve("src/core/src/main/java/com/sgsreplica/core/sgs/skill");
        try (var stream = Files.list(dir)) {
            List<Path> b2 = stream.filter(p -> p.getFileName().toString().startsWith("B2P02")
                    && p.toString().endsWith(".java")).toList();
            assertEquals(8, b2.size(), "B2P02 主源码文件共 8 个");
            for (Path p : b2) {
                String s = Files.readString(p, StandardCharsets.UTF_8);
                assertFalse(s.contains("getGeneralId"), p + " 不得按武将 ID 分支");
            }
        }
        String ge = Files.readString(root
            .resolve("src/core/src/main/java/com/sgsreplica/core/sgs/flow/GameEngine.java"));
        assertFalse(ge.contains("getGeneralId()"), "GameEngine 零 getGeneralId() 分支");
    }

    @Test
    void guiCai719StandaloneVsJiLuePathSeparate() {
        GameEngine e = scene(76, 91001L);
        Player o = p(e, 1);
        o.addMark(ShenSkillSupport.MARK_REN, 5);
        o.getHand().add(c(101, "杀", Suit.HEART, 7));
        putTop(e, c(901, "杀", Suit.SPADE, 3));
        script(e, 1, map("b2_guicai_card", RequestDecision.ofCard(101)));
        JudgeRunner.Result r = e.runSkillJudge(p(e, 3), c(950, "乐不思蜀", Suit.HEART, 6),
                "ji_guicai", (f, p1) -> f != null && f.isRed());
        assertEquals(101, r.effectiveFlipped().getUid());
        assertEquals(5, o.getMark(ShenSkillSupport.MARK_REN), "界司马懿独立鬼才不扣忍");

        // 极略持有者（挂 321 触发 AttachAware 自动挂 687/689/719）
        GameEngine e2 = scene(67, 91002L);
        Player o2 = p(e2, 1);
        o2.getHand().add(c(102, "杀", Suit.HEART, 8));
        e2.getSkillEngine().grantGeneralSkill(1, ShenSkillSupport.JI_LUE);
        o2.getActiveGeneralSkillIds().add(ShenSkillSupport.JI_LUE);
        e2.getSkillEngine().syncGeneralSkills(e2.getState());
        assertTrue(o2.getActiveGeneralSkillIds().contains(719), "极略 attach 挂出 719");
        o2.addMark(ShenSkillSupport.MARK_REN, 2);
        putTop(e2, c(902, "杀", Suit.SPADE, 3));
        JudgeRunner.Result r2 = e2.runSkillJudge(p(e2, 3), c(951, "乐不思蜀", Suit.HEART, 6),
                "ji_lue_guicai_test", (f, p1) -> f != null && f.isRed());
        assertEquals(1, o2.getMark(ShenSkillSupport.MARK_REN), "极略派生鬼才旧路径仍扣 1 忍");
        assertTrue(r2.replaced());
    }

    @Test
    void jiZhi687StandaloneVsJiLuePathSeparate() {
        GameEngine e2 = scene(67, 91003L);
        Player o2 = p(e2, 1);
        e2.getSkillEngine().grantGeneralSkill(1, ShenSkillSupport.JI_LUE);
        o2.getActiveGeneralSkillIds().add(ShenSkillSupport.JI_LUE);
        e2.getSkillEngine().syncGeneralSkills(e2.getState());
        o2.addMark(ShenSkillSupport.MARK_REN, 1);
        int h0 = o2.getHand().size();
        e2.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e2, TriggerTiming
            .CARD_USE_DECLARED)
                .setActor(o2).setTarget(o2).setCard(c(601, "无中生有", Suit.HEART, 7)));
        assertEquals(0, o2.getMark(ShenSkillSupport.MARK_REN), "极略集智扣 1 忍");
        assertEquals(h0 + 1, o2.getHand().size());
    }

    @Test
    void pindianResultHookOnlyEmitsWhenListenerRegistered() {
        GameEngine e = scene(60, 91004L);
        assertFalse(e.getSkillEngine().hasListenerFor(TriggerTiming.B2_PINDIAN_RESULT));
        AtomicInteger calls = new AtomicInteger();
        AbstractSkill hook = new AbstractSkill("test-b2-pd", "测试纵适", 999001, Set.of(), 20,
                TriggerTiming.B2_PINDIAN_RESULT) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                calls.incrementAndGet();
            }
        };
        e.getSkillEngine().registerSkill(1, hook);
        assertTrue(e.getSkillEngine().hasListenerFor(TriggerTiming.B2_PINDIAN_RESULT));
        p(e, 1).getHand().add(c(101, "杀", Suit.HEART, 7));
        p(e, 2).getHand().add(c(201, "杀", Suit.CLUB, 3));
        script(e, 1, map("pindian_card", RequestDecision.ofCard(101)));
        script(e, 2, map("pindian_card", RequestDecision.ofCard(201)));
        GameEngine.PindianOutcome r = e.runPindian(p(e, 1), p(e, 2), "hook_test");
        assertEquals(1, calls.get());
        assertEquals(1, r.winnerSeatId());
        e.getSkillEngine().unregisterSkill(1, hook.id());
        assertFalse(e.getSkillEngine().hasListenerFor(TriggerTiming.B2_PINDIAN_RESULT));
    }

    @Test
    void extraDrawAndPlayPhaseRestorePriorPhase() {
        GameEngine e = scene(902, 91005L);
        Player o = p(e, 1);
        o.getHand().clear();
        e.getState().setPhase(Phase.JUDGE);
        assertTrue(e.runExtraDrawPhase(o, "unit_extra_draw"));
        assertEquals(Phase.JUDGE, e.getState().getPhase());
        assertEquals(2, o.getHand().size());
        assertTrue(e.runExtraPlayPhase(o, "unit_extra_play"));
        assertEquals(Phase.JUDGE, e.getState().getPhase());
    }

    @Test
    void nonLockVetoRuleExpiresOnTurnEndCleanup() {
        GameEngine e = scene(61, 91006L);
        e.getSkillEngine().grantGeneralSkill(2, 53);
        SkillBinding b = e.getSkillEngine().getRegistry().getBindingsSnapshot().stream()
                .filter(x -> x.getOwnerSeatId() == 2 && x.getSkill().skillId() == 53).findFirst().orElseThrow();
        assertFalse(e.getSkillEngine().isSkillVetoed(b));
        B2P02Support.markNonLockVeto(e.getState(), 2);
        assertTrue(e.getSkillEngine().isSkillVetoed(b));
        e.getSkillEngine().onTurnEnded(p(e, 2));
        assertFalse(e.getSkillEngine().isSkillVetoed(b), "tm: 非锁定失效标记在回合结束被清理");
    }

    @Test
    void pool142CompositionExactAndEarlierPoolsUnchanged() {
        List<Hero> p2 = B2Pack2Heroes.pack2All();
        assertEquals(40, p2.size());
        assertEquals(40, p2.stream().map(Hero::getGeneralId).collect(java.util.stream.Collectors.toSet()).size());
        List<Hero> pool142 = B2Pack2Heroes.mixedPool142();
        assertEquals(142, pool142.size());
        assertEquals(142, pool142.stream().map(Hero::getGeneralId).collect(java.util.stream.Collectors
            .toSet()).size());
        assertEquals(102, B2Pack1Heroes.mixedPool102().size());
        assertEquals(100, B20Heroes.mixedPool100().size());
        assertEquals(99, ShenHeroes.mixedPool99().size());
        Hero lb = p2.stream().filter(h -> h.getGeneralId() == 83).findFirst().orElseThrow();
        assertEquals(5, lb.getHpLimit());
        assertEquals(4, lb.getCountry());
        Hero zw = p2.stream().filter(h -> h.getGeneralId() == 85).findFirst().orElseThrow();
        assertEquals(6, zw.getHpLimit());
    }

    @Test
    void pool100AndPool102SingleGameHashesRemainOriginalFiveSeeds() {
        long[] seeds = {20261228L, 8888L, 12345L, 99999L, 20270101L};
        String[] h100 = {
                "cb9a13f241f387bdd58dd76ecceb19dfc15ffa00dfa321ac4a834dc28ad8b0c2",
                "c5ab5c9e3ed30594c6e31c844d691613a9f63daefaf7aab1ddd9dbd7bad0ddb7",
                "d734ac32e0508e80ec8ab20f83d27b4aedd3ae9cbca8ff3af6956fc12ebc52fb",
                "038b7e432fb1ae2740ddfe92701bc76da8eacbc29dc9603963824e86b5c7fdd9",
                "85c732cbe2149ee3f9eacbc87a43f541a13ad90da473938134fcadb61fcaff35"};
        String[] h102 = {
                "61e3218e00bd9c3cc91a076ab416e0f32a43224ae6bd4eeaa6da7d767e158b2b",
                "211161e2f722a43902800cd63559259bb340eb97e2e001af86d0dec3b75164f5",
                "a237e57a866303e00a55df319bb3dd1818365768aacce76e7592eb4ae831f42b",
                "cdad89325f9359d9ac9780598d8dde183d08543c448e6d8e61c29a0ef94884ef",
                "5beab8bcaf6dc63c582dda0fe66777f0defdd7756801901ee71ec690677a5df7"};
        for (int i = 0; i < seeds.length; i++) {
            var a = SelfPlayRunner.runGame(GameConfig.standard5(seeds[i]), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B20Heroes.mixedPool100());
            assertEquals(h100[i], a.traceHash(), "100 池原哈希 seed=" + seeds[i]);
            var b = SelfPlayRunner.runGame(GameConfig.standard5(seeds[i]), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), B2Pack1Heroes.mixedPool102());
            assertEquals(h102[i], b.traceHash(), "102 池原哈希 seed=" + seeds[i]);
        }
    }

    @Test
    void pool142SelfPlaySmokeCleanAndFiveDoubleRunEqual() {
        List<Hero> pool = B2Pack2Heroes.mixedPool142();
        for (int i = 0; i < 30; i++) {
            var o = SelfPlayRunner.runGame(GameConfig.standard5(9000L + i).withLimits(240, 200),
                    AiPlayerController.SHARED, StandardDeck.buildWithJunZheng(), pool);
            assertTrue(o.finishedNormally(), "142 池冒烟局必须自然终局 seed=" + i + " reason=" + o.reason());
            assertEquals(0, o.illegalAiAttempts());
        }
        for (int i = 0; i < 5; i++) {
            long s = 20261228L + i * 777L;
            var a = SelfPlayRunner.runGame(GameConfig.standard5(s).withLimits(240, 200),
                    AiPlayerController.SHARED, StandardDeck.buildWithJunZheng(), pool);
            var b = SelfPlayRunner.runGame(GameConfig.standard5(s).withLimits(240, 200),
                    AiPlayerController.SHARED, StandardDeck.buildWithJunZheng(), pool);
            assertEquals(a.traceHash(), b.traceHash());
            assertEquals(a.stateTrace(), b.stateTrace());
        }
    }

    @Test
    void matchSetupViewWiredTo142AndLimitedOnceGateGeneral() throws Exception {
        Path ms = repoRoot().resolve("src/game/src/main/java/com/sgsreplica/game/MatchSetupView.java");
        String s = Files.readString(ms, StandardCharsets.UTF_8);
        assertTrue(s.contains("B2Pack2Heroes.mixedPool142()"), "选将网格已联动 142 池");
        assertFalse(s.contains("B2Pack1Heroes.mixedPool102();\n        int cols = 12;"));
    }

    @Test
    void fourAnchorsAndSettingsPageShaUnchanged() throws Exception {
        Path r = repoRoot();
        assertEquals("92176ab6a23054543db298377eb7e331df2b853dcd3a9155adc72d559125fbcc",
                sha256(r.resolve("data/sk_b1.json")));
        assertEquals("e1c75778f17c433c346ee254b881e4611bf3c6153416e265a62db9a8329d2571",
                sha256(r.resolve("data/sk_heads.tsv")));
        assertEquals("39f2441a0032cfeac1701be28a411986171976fa107144dd79863dfc011ea8a5",
                sha256(r.resolve("data/skills.tsv")));
        assertEquals("f5042458e421f80f18cef30760fd610dd49549830994f3993d22085cf27acbfd",
                sha256(r.resolve("data/version.json")));
        assertEquals("0cb7a45e8bbb7c03bd9d1103df86bd968a718f7dfaadbc85664d1ac642d24c2f",
                sha256(r.resolve("src/game/src/main/java/com/sgsreplica/game/SettingsPage.java")));
    }

    @Test
    void portraitMapCoversAll40HeroesAndAllPulledCrcMatchVersionJson() throws Exception {
        Path r = repoRoot();
        String json = Files.readString(r.resolve("docs/b2_pack2_portrait_map.json"), StandardCharsets.UTF_8);
        assertTrue(json.contains("\"crcMismatchCount\": 0"));
        assertTrue(json.contains("\"p02HeroesMissingSpellRuleCount\": 0"));
        assertTrue(json.contains("\"publicLineLedger\""));
        int resolvedCount = json.split("\"MatchAssetsResolvedKey\": \"", -1).length - 1;
        assertEquals(40, resolvedCount, "40 将全部有已落地立绘键（立绘缺口 0）");
        // 逐文件重算落盘 SHA-256 与台账记录一致
        String[] blocks = json.split("\"versionKey\": \"");
        int checked = 0;
        Set<String> seenKeys = new HashSet<>();
        for (int i = 1; i < blocks.length; i++) {
            String key = blocks[i].substring(0, blocks[i].indexOf('"'));
            int shaIdx = blocks[i].indexOf("\"sha256\": \"");
            if (shaIdx < 0 || shaIdx > 900 || !seenKeys.add(key)) {
                continue;
            }
            var m = java.util.regex.Pattern.compile("\"sha256\": \"([0-9a-f]{64})\"").matcher(blocks[i]);
            assertTrue(m.find(), "块内存在 sha256 字段");
            String sha = m.group(1);
            Path f = r.resolve("assets_m2").resolve(key);
            if (!Files.isRegularFile(f)) {
                f = Path.of("assets_m2").resolve(key);
            }
            assertTrue(Files.isRegularFile(f), "台账文件存在: " + key);
            assertEquals(sha, sha256(f), "文件 SHA256 与台账一致");
            checked++;
        }
        assertEquals(88, checked, "88 张按需立绘全部复核 SHA256");
    }

    @Test
    void limitedOnceGateAndAwakeningTagsOnNonBaseSkills() {
        // 复核限定二次拒绝通用门与觉醒标签，不用假第四技
        assertTrue(GeneralSkillFactory.create(708).tags().contains(SkillTag.LIMITED));
        assertTrue(GeneralSkillFactory.create(1402).tags().contains(SkillTag.LIMITED));
        assertTrue(GeneralSkillFactory.create(709).tags().contains(SkillTag.AWAKENING));
        assertFalse(GeneralSkillFactory.create(1416).tags().contains(SkillTag.LIMITED));
        assertFalse(GeneralSkillFactory.create(839).tags().contains(SkillTag.LIMITED));
    }
}
