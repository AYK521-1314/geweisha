package com.sgsreplica.core.m8;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.FengHuoHeroes;
import com.sgsreplica.core.sgs.ai.LinShanHeroes;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.ShenHeroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.ai.YinLeiHeroes;
import com.sgsreplica.core.sgs.flow.GameConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M8 99 池与旧池哈希守护（自对局语义不受离线代金券模块影响）。 */
class VoucherBaselineGuardTest {
    private static final long[] SEEDS = {20261228L, 8888L, 12345L, 99999L, 20270101L};

    @Test
    void pool99FiveSeedSingleGameHashesMatchProgressSec11AndReproduce() {
        String[] exp = {"69d567ab51aef3bc2daa94e43958afef7187a9e893452422c5916289dd15c618",
            "e041695c19fdc149b6b6ec87ec9e314dbda6812788b44a55b2d7b445ea01907d",
            "ae47879d7595b05090942995933167ffb7245fd62bea726a0b4fff10f90377a4",
            "466c1d27ff5818876aedc84712854f08bc47df2639c2af67bbda34abdbc6d391",
            "a6be77e95193ee7c8a3433938bba61ce8ab9bd4d7e91954d6f46627fab62e29d"};
        for (int i = 0; i < SEEDS.length; i++) {
            var a = SelfPlayRunner.runGame(GameConfig.standard5(SEEDS[i]), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), ShenHeroes.mixedPool99());
            var b = SelfPlayRunner.runGame(GameConfig.standard5(SEEDS[i]), AiPlayerController.SHARED,
                    StandardDeck.buildWithJunZheng(), ShenHeroes.mixedPool99());
            assertEquals(exp[i], a.traceHash(), "99 池基线 seed=" + SEEDS[i]);
            assertEquals(a.traceHash(), b.traceHash());
            assertEquals(a.stateTrace(), b.stateTrace());
        }
    }

    @Test
    void oldPools86_74_58_42HashesRemainUnchanged() {
        String[][] exp = {
            {"be6420794de2cc54a2f4fac7d97d8c2d2958822cabe48e5ad8a272845305f500"},
            {"956e6e6a6ef7768514eeda5b7d698bca0c8ee9b4920af0bdf531a22d632fb91d"},
            {"a8524e1c5e433cf6392bd2800aaddf9abec4c435a8a8572d47ba30b6308f719b"}};
        assertEquals(99, ShenHeroes.mixedPool99().size());
        var p86 = SelfPlayRunner.runGame(GameConfig.standard5(SEEDS[0]), AiPlayerController.SHARED,
                StandardDeck.buildWithJunZheng(), ShenHeroes.mixedPool86());
        var p74 = SelfPlayRunner.runGame(GameConfig.standard5(SEEDS[0]), AiPlayerController.SHARED,
                StandardDeck.buildWithJunZheng(), YinLeiHeroes.mixedPool74());
        var p58 = SelfPlayRunner.runGame(GameConfig.standard5(SEEDS[0]), AiPlayerController.SHARED,
                StandardDeck.buildWithJunZheng(), LinShanHeroes.mixedPool58());
        assertEquals(exp[0][0], p86.traceHash());
        assertEquals(exp[1][0], p74.traceHash());
        assertEquals(exp[2][0], p58.traceHash());
        var b42 = SelfPlayRunner.runJunZhengBatch(10, SEEDS[0], FengHuoHeroes.mixedPool());
        assertTrue(b42.traceHashes.contains("7acc7464a97fea5cf8be6af6742d2e5a4b823579e8aed7db47a2865c58b7fbce"));
        assertEquals(0, b42.exceptionCount);
    }
}
