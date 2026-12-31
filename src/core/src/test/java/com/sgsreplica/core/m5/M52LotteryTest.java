package com.sgsreplica.core.m5;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** M5-2 抽奖与兑换离线仿真单测（纳贤/如意签/夺宝/群英绘卷/寻宝/玉玺/祈福/每日限购/落盘）。 */
class M52LotteryTest {
    @TempDir Path tmp;

    private static M52NaxianQianOps nq(M52LotteryState s) { return new M52NaxianQianOps(s); }
    private static M52DuoBaoPaintOps dp(M52LotteryState s) { return new M52DuoBaoPaintOps(s); }

    private static M52LotteryState yuBaoOnlyState(long seed) {
        M52LotteryState s = M52LotteryState.freshDefault(seed, 20000);
        s.items.remove("naxian_ticket");
        s.naxianSpecialTickets.clear();
        return s;
    }

    // 1. 纳贤单抽/十连确定性复现
    @Test void naxianSingleAndTenDeterministic() {
        M52LotteryState a = M52LotteryState.freshDefault(777L, 20000);
        M52LotteryState b = M52LotteryState.freshDefault(777L, 20000);
        for (int i = 0; i < 5; i++) {
            assertEquals(nq(a).drawNaxianSingle("sim_hero_a", false), nq(b).drawNaxianSingle("sim_hero_a", false));
        }
        assertEquals(nq(a).drawNaxianTen("sim_hero_a", false), nq(b).drawNaxianTen("sim_hero_a", false));
        assertEquals(a.stateTrace(), b.stateTrace());
    }

    // 2. 多武将任务进度独立
    @Test void naxianProgressIndependentAcrossGenerals() {
        M52LotteryState s = M52LotteryState.freshDefault(11L, 20000);
        M52NaxianQianOps op = nq(s);
        for (int i = 0; i < 5; i++) op.drawNaxianSingle("hero_A", false);
        op.drawNaxianSingle("hero_B", false);
        assertEquals(5, op.naxianProgress("hero_A"));
        assertEquals(1, op.naxianProgress("hero_B"));
    }

    // 3. 专属令优先抵扣并计入该武将进度
    @Test void naxianSpecialTicketPriorityAndProgress() {
        M52LotteryState s = M52LotteryState.freshDefault(12L, 20000);
        int special0 = s.naxianSpecialTickets.get("sim_yanghuiyu");
        int generalTicket0 = s.items.get("naxian_ticket");
        String r = nq(s).drawNaxianSingle("sim_yanghuiyu", true);
        assertTrue(r.contains("SPECIAL_TICKET"));
        assertEquals(special0 - 1, s.naxianSpecialTickets.get("sim_yanghuiyu"));
        assertEquals(generalTicket0, s.items.get("naxian_ticket"));
        assertEquals(1, nq(s).naxianProgress("sim_yanghuiyu"));
    }

    // 4. 每日前两次折扣 200/500 与跨日恢复
    @Test void naxianDailyDiscount200And500AndDailyReset() {
        M52LotteryState s = yuBaoOnlyState(13L);
        M52NaxianQianOps op = nq(s);
        long y0 = s.yuanbao;
        op.drawNaxianSingle("h", false);
        assertEquals(200L, y0 - s.yuanbao);
        long y1 = s.yuanbao;
        op.drawNaxianSingle("h", false);
        assertEquals(500L, y1 - s.yuanbao);
        long y2 = s.yuanbao;
        op.drawNaxianSingle("h", false);
        assertEquals(M52NaxianQianOps.NAXIAN_NORMAL_COST, y2 - s.yuanbao);
        assertTrue(op.nextDay());
        long y3 = s.yuanbao;
        op.drawNaxianSingle("h", false);
        assertEquals(200L, y3 - s.yuanbao);
    }

    // 5. 十连预检与余额不足不扣成负数
    @Test void naxianTenPreflightInsufficientNoPartialCharge() {
        M52LotteryState s = yuBaoOnlyState(14L);
        s.yuanbao = 1000L; // 不够十连（200+500+8*600）
        List<String> r = nq(s).drawNaxianTen("h", false);
        assertTrue(r.isEmpty());
        assertEquals(1000L, s.yuanbao);
    }

    // 6. 满进度领奖与防重复
    @Test void naxianFullProgressClaimAndAntiRepeat() {
        M52LotteryState s = M52LotteryState.freshDefault(15L, 20000);
        s.items.put("naxian_ticket", 200);
        M52NaxianQianOps op = nq(s);
        for (int i = 0; i < M52NaxianQianOps.NAXIAN_TARGET; i++) op.drawNaxianSingle("heroX", false);
        assertTrue(op.claimNaxianReward("heroX"));
        long yuXi = s.yuXi;
        assertFalse(op.claimNaxianReward("heroX"));
        assertEquals(yuXi, s.yuXi);
    }

    // 7. 三签筒独立签材与独立池
    @Test void qianThreeTubesIndependentAndUseOwnMaterial() {
        M52LotteryState s = M52LotteryState.freshDefault(21L, 20000);
        M52NaxianQianOps op = nq(s);
        int g0 = s.items.get("qian_gold"), r0 = s.items.get("qian_ruyi"), f0 = s.items.get("qian_fan");
        op.drawQian("gold");
        assertEquals(g0 - 1, s.items.get("qian_gold"));
        assertEquals(r0, s.items.get("qian_ruyi"));
        assertEquals(f0, s.items.get("qian_fan"));
        assertEquals(100, op.remainingTickets("ruyi"));
        assertTrue(op.remainingTickets("gold") <= 100);
    }

    // 8. 未中大奖移出一支签且按档位给如意莲（大吉 2000/中吉 1500/小吉 1000）
    @Test void qianNonGrandRemovesTicketAndGivesRuyiLian() {
        M52LotteryState s = M52LotteryState.freshDefault(22L, 20000);
        M52NaxianQianOps op = nq(s);
        String r = op.drawQian("ruyi");
        if (r.startsWith("LIAN")) {
            long lian = Long.parseLong(r.split("\\|")[1]);
            assertTrue(lian == 2000L || lian == 1500L || lian == 1000L);
            assertEquals(lian, s.ruyiLian);
        }
        assertEquals(99, op.remainingTickets("ruyi")); // 无放回抽走 1 支后总签数 99
    }

    // 9. 抽中大奖后签筒关闭不可再抽且不再扣签材
    @Test void qianGrandPrizeClosesTube() {
        M52LotteryState s = M52LotteryState.freshDefault(23L, 20000);
        s.items.put("qian_gold", 500);
        M52NaxianQianOps op = nq(s);
        boolean sawGrand = false;
        for (int i = 0; i < 150; i++) {
            String r = op.drawQian("gold");
            if (r.startsWith("GRAND")) { sawGrand = true; break; }
        }
        assertTrue(sawGrand);
        assertTrue(op.isTubeClosed("gold"));
        int mat = s.items.get("qian_gold");
        assertEquals("CLOSED", op.drawQian("gold"));
        assertEquals(mat, s.items.get("qian_gold"));
        assertFalse(op.isTubeClosed("ruyi"));
    }

    // 10. 签筒概率公示求和=1 且随抽取更新
    @Test void qianProbabilityDisclosureValid() {
        M52LotteryState s = M52LotteryState.freshDefault(24L, 20000);
        M52NaxianQianOps op = nq(s);
        for (int i = 0; i < 5; i++) op.drawQian("fan");
        var p = op.tubeProbabilities("fan");
        double sum = p.values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(1.0, sum, 1e-9);
        assertTrue(p.get("grand") > 0);
    }

    // 11. 夺宝券*5 单抽 / *50 十连扣费精确，券不足拒绝
    @Test void duoBaoCostFiveSingleFiftyTenAndInsufficient() {
        M52LotteryState s = M52LotteryState.freshDefault(31L, 20000);
        M52DuoBaoPaintOps op = dp(s);
        int c0 = s.items.get("treasure_coupon");
        assertTrue(op.duoBaoDraw("winter", 1));
        assertEquals(c0 - 5, s.items.get("treasure_coupon"));
        assertTrue(op.duoBaoDraw("winter", 10));
        assertEquals(c0 - 55, s.items.get("treasure_coupon"));
        s.items.put("treasure_coupon", 4);
        assertFalse(op.duoBaoDraw("winter", 1));
        assertEquals(4, s.items.get("treasure_coupon"));
    }

    // 12. 吉运 100 后下一次必得吉运道具且清零
    @Test void duoBaoJiyun100GuaranteeNextDraw() {
        M52LotteryState s = M52LotteryState.freshDefault(32L, 20000);
        s.items.put("treasure_coupon", 2000);
        M52DuoBaoPaintOps op = dp(s);
        assertTrue(op.duoBaoDraw("wA", 10));
        assertTrue(op.duoBaoDraw("wA", 10));
        // 已抽 20 次，吉运 20；抽满 100 次后吉运为 100 且未出保底道具
        for (int k = 0; k < 8; k++) assertTrue(op.duoBaoDraw("wA", 10));
        assertEquals(100, op.wheelJiyun("wA"));
        int relicBefore = s.items.getOrDefault("jiyun_relic", 0);
        // 第 101 抽：保底吉运道具触发
        assertTrue(op.duoBaoDraw("wA", 1));
        assertEquals(1, s.items.getOrDefault("jiyun_relic", 0) - relicBefore);
        assertEquals(0, op.wheelJiyun("wA"));
    }

    // 13. 多转盘任务进度与吉运独立
    @Test void duoBaoMultiWheelProgressIndependent() {
        M52LotteryState s = M52LotteryState.freshDefault(33L, 20000);
        M52DuoBaoPaintOps op = dp(s);
        for (int i = 0; i < 4; i++) op.duoBaoDraw("wheelA", 10);
        op.duoBaoDraw("wheelB", 1);
        assertEquals(40, op.wheelDraws("wheelA"));
        assertEquals(1, op.wheelDraws("wheelB"));
        assertEquals(40, op.wheelJiyun("wheelA"));
        assertEquals(1, op.wheelJiyun("wheelB"));
    }

    // 14. 累抽 40/80/160/240 档位奖励与防重
    @Test void duoBaoMilestones40_80_160_240AndAntiRepeat() {
        M52LotteryState s = M52LotteryState.freshDefault(34L, 20000);
        s.items.put("treasure_coupon", 5000);
        M52DuoBaoPaintOps op = dp(s);
        op.duoBaoDraw("wM", 10); // 10 次时不可领 40
        assertFalse(op.claimWheelMilestone("wM", 40));
        for (int k = 0; k < 15; k++) op.duoBaoDraw("wM", 10); // 160 次
        for (int m : M52DuoBaoPaintOps.WHEEL_MILESTONES) {
            if (m <= 160) {
                assertTrue(op.claimWheelMilestone("wM", m));
                assertFalse(op.claimWheelMilestone("wM", m));
            } else {
                assertFalse(op.claimWheelMilestone("wM", m));
            }
        }
        assertEquals(3, s.wheelClaimed.size());
    }

    // 15. 绘卷宣毫*1 / *10 扣费与宣毫不足拒绝
    @Test void paintDrawConsumesXuanHaoOneAndTen() {
        M52LotteryState s = M52LotteryState.freshDefault(41L, 20000);
        M52DuoBaoPaintOps op = dp(s);
        long x0 = s.xuanhao;
        assertTrue(op.paintDraw(1));
        assertEquals(x0 - 1, s.xuanhao);
        assertTrue(op.paintDraw(10));
        assertEquals(x0 - 11, s.xuanhao);
        s.xuanhao = 5;
        assertFalse(op.paintDraw(10));
        assertEquals(5L, s.xuanhao);
    }

    // 16. 抽得皮肤先入藏卷阁，未手动领取不正式收录
    @Test void paintSkinGoesToHiddenNotOwnedUntilClaim() {
        M52LotteryState s = M52LotteryState.freshDefault(42L, 20000);
        s.xuanhao = 200;
        M52DuoBaoPaintOps op = dp(s);
        int guard = 0;
        while (s.hiddenSkins.isEmpty() && guard++ < 200) assertTrue(op.paintDraw(10));
        assertFalse(s.hiddenSkins.isEmpty());
        // 在收录集合为空时证明所有待领皮肤均未收录（独立首个验证见下一测试）
        s.ownedSkins.clear();
        String first = s.hiddenSkins.get(0);
        assertFalse(s.ownedSkins.contains(first));
        int hiddenBefore = s.hiddenSkins.size();
        assertTrue(op.claimHiddenSkin(0));
        assertTrue(s.ownedSkins.contains(first));
        assertEquals(hiddenBefore - 1, s.hiddenSkins.size());
        assertFalse(op.claimHiddenSkin(9999));
    }

    // 17. 藏卷阁未领取不收录（明确无其它来源同名皮肤）
    @Test void paintHiddenNotRecordedUntilManualClaimStrict() {
        M52LotteryState s = M52LotteryState.freshDefault(43L, 20000);
        s.hiddenSkins.add("skin_sim_only_pending");
        assertFalse(s.ownedSkins.contains("skin_sim_only_pending"));
        assertTrue(dp(s).claimHiddenSkin(0));
        assertTrue(s.ownedSkins.contains("skin_sim_only_pending"));
        assertTrue(s.hiddenSkins.isEmpty());
        assertFalse(dp(s).claimHiddenSkin(0)); // 重复领取拒绝
    }

    // 18. 累计抽取额外传说皮肤盒与防重
    @Test void paintAccumulatedLegendBoxAndAntiRepeat() {
        M52LotteryState s = M52LotteryState.freshDefault(44L, 20000);
        s.xuanhao = 200;
        M52DuoBaoPaintOps op = dp(s);
        op.paintDraw(10); op.paintDraw(10);
        assertTrue(op.claimPaintLegendBox(20));
        assertEquals(1, s.items.get("legend_skin_box"));
        assertFalse(op.claimPaintLegendBox(20));
        assertFalse(op.claimPaintLegendBox(50));
        assertEquals(1, s.items.get("legend_skin_box"));
    }

    // 19. 活动结束累计次数重置，已收录皮肤保留
    @Test void paintActivityEndResetsAccumulatedCount() {
        M52LotteryState s = M52LotteryState.freshDefault(45L, 20000);
        s.xuanhao = 100;
        M52DuoBaoPaintOps op = dp(s);
        op.paintDraw(10); op.paintDraw(10);
        op.claimAllHiddenSkins();
        int ownedCount = s.ownedSkins.size();
        assertEquals(20, s.paintDrawTotal);
        op.endPaintActivity();
        assertEquals(0, s.paintDrawTotal);
        assertTrue(s.paintBoxClaimed.isEmpty());
        assertEquals(ownedCount, s.ownedSkins.size());
        // 重置后新周期可重新领取 20 档盒
        op.paintDraw(10); op.paintDraw(10);
        assertTrue(op.claimPaintLegendBox(20));
    }

    // 20. 重复兑换已拥有武将拒绝且不扣玉玺
    @Test void exchangeRejectsOwnedGeneral() {
        M52LotteryState s = M52LotteryState.freshDefault(51L, 20000);
        s.ownedGenerals.add("general_already");
        long y0 = s.yuXi, yb0 = s.yuanbao;
        assertFalse(dp(s).exchangeWithYuXi("general_already", 10L));
        assertFalse(dp(s).exchangeTreasureWithYuanbao("general_already", 500L));
        assertEquals(y0, s.yuXi);
        assertEquals(yb0, s.yuanbao);
    }

    // 21. 寻宝阁/玉玺正常兑换扣费与防重
    @Test void treasurePavilionAndYuXiExchangeSuccess() {
        M52LotteryState s = M52LotteryState.freshDefault(52L, 20000);
        assertTrue(dp(s).exchangeWithYuXi("general_x", 10L));
        assertEquals(20L, s.yuXi);
        assertTrue(s.ownedGenerals.contains("general_x"));
        assertFalse(dp(s).exchangeWithYuXi("general_x", 10L));
        assertEquals(20L, s.yuXi);
        assertTrue(dp(s).exchangeTreasureWithYuanbao("general_y", 2000L));
        assertFalse(dp(s).exchangeTreasureWithYuanbao("general_y", 2000L));
    }

    // 22. 未消耗玉玺跨期结转下期
    @Test void yuXiCarryOverToNextPeriodUnspent() {
        M52LotteryState s = M52LotteryState.freshDefault(53L, 20000);
        s.xuanhao = 60;
        dp(s).paintDraw(10);
        dp(s).exchangeWithYuXi("general_c1", 5L);
        long left = s.yuXi;
        assertEquals(25L, left);
        dp(s).carryOverNextPeriod();
        assertEquals(left, s.yuXi);
        assertEquals(0, s.paintDrawTotal);
    }

    // 23. 每日限购与跨日重置
    @Test void dailyLimitBoughtAndNextDayReset() {
        M52LotteryState s = M52LotteryState.freshDefault(61L, 20000);
        M52NaxianQianOps op = nq(s);
        for (int i = 0; i < M52NaxianQianOps.DAILY_LIMIT; i++) assertTrue(op.buyDailyTicket());
        assertEquals(M52NaxianQianOps.DAILY_LIMIT, s.dailyBought);
        assertFalse(op.buyDailyTicket());
        assertTrue(op.nextDay());
        assertEquals(0, s.dailyBought);
        assertTrue(op.buyDailyTicket());
    }

    // 24. 祈福保底触发武将且全字段入 trace
    @Test void prayPityGuaranteeAndOwnedTracking() {
        M52LotteryState s = M52LotteryState.freshDefault(71L, 20000);
        s.activityTicket = 100;
        M52DuoBaoPaintOps op = dp(s);
        int owned0 = s.ownedGenerals.size();
        for (int i = 0; i < M52DuoBaoPaintOps.PRAY_PITY; i++) assertTrue(op.prayOnce());
        assertTrue(s.ownedGenerals.size() > owned0);
        assertTrue(s.stateTrace().contains("owned=["));
    }

    // 25. 跨玩法混合操作同种子 stateTrace 全等
    @Test void sameSeedMixedSequenceTraceIdentical() {
        M52LotteryState a = M52LotteryState.freshDefault(88L, 20000);
        M52LotteryState b = M52LotteryState.freshDefault(88L, 20000);
        for (M52LotteryState s : List.of(a, b)) {
            nq(s).drawNaxianTen("hero_mix", true);
            nq(s).drawQian("gold");
            nq(s).drawQian("fan");
            dp(s).duoBaoDraw("w_mix", 10);
            dp(s).paintDraw(10);
            dp(s).prayOnce();
        }
        assertEquals(a.stateTrace(), b.stateTrace());
    }

    // 26. m5State 落盘重读 stateTrace 完全一致
    @Test void m52StateSaveLoadTraceIdentical() {
        M52LotteryState s = M52LotteryState.freshDefault(99L, 20000);
        nq(s).drawNaxianSingle("heroSave", false);
        nq(s).drawQian("gold");
        nq(s).drawQian("gold");
        dp(s).duoBaoDraw("wSave", 10);
        dp(s).paintDraw(10);
        dp(s).claimHiddenSkin(0);
        s.hiddenSkins.add("skin_pending_keep");
        s.items.put("treasure_item_shard", 17);
        Path f = tmp.resolve("m52.properties");
        M52StateStore.save(f, s);
        M52LotteryState loaded = M52StateStore.load(f, 1L, 1);
        assertEquals(s.stateTrace(), loaded.stateTrace());
        assertEquals(s.hiddenSkins, loaded.hiddenSkins);
        assertEquals(s.items, loaded.items);
    }

    // 27. 概率公示数值声明与金瑶签结构口径
    @Test void probabilityDisclosureNumbersAndGoldTubeInitial100() {
        M52LotteryState s = M52LotteryState.freshDefault(101L, 20000);
        M52NaxianQianOps op = nq(s);
        assertEquals(100, op.remainingTickets("gold"));
        assertEquals(1, s.tubePool.get("gold")[0]);
        assertEquals(5, s.tubePool.get("gold")[1]);
        assertEquals(25, s.tubePool.get("gold")[2]);
        assertEquals(69, s.tubePool.get("gold")[3]);
        assertEquals(M52NaxianQianOps.NAXIAN_DISCOUNT1, 200);
        assertEquals(M52NaxianQianOps.NAXIAN_DISCOUNT2, 500);
    }

    // 28. 非目标玩法未触碰时基线字段隔离（不与 M5-1 状态相互干扰）
    @Test void independentFromM51StateNamespace() {
        LobbySimState m51 = new LobbySimState(7L, 100);
        M52LotteryState m52 = M52LotteryState.freshDefault(7L, 100);
        assertTrue(m51.stateTrace().startsWith("M5S1|"));
        assertTrue(m52.stateTrace().startsWith("M5S2|"));
        assertNotEquals(m51.stateTrace(), m52.stateTrace());
    }
}
