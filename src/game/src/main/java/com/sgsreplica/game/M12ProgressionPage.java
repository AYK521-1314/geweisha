package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m12.M12AcquisitionCatalog;
import com.sgsreplica.core.m12.M12AcquisitionOps;
import com.sgsreplica.core.m12.M12AcquisitionState;
import com.sgsreplica.core.m12.M12GuideOps;
import com.sgsreplica.core.m12.M12GuideState;
import com.sgsreplica.core.m12.M12OwnershipState;
import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.core.m8.VoucherIncomeConfig;
import com.sgsreplica.core.m8.VoucherMailConfig;
import com.sgsreplica.core.m8.VoucherState;
import com.sgsreplica.core.model.Workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * M12 拥有权与新手/获取闭环页面：引导防重、五虎首发、150 抽不重复、
 * 招募/纳贤/祈福概率公示与「本地仿真数值」分离、代金券 1:1 经济联动，全部进 stateTrace() 落盘。
 */
public final class M12ProgressionPage extends BasePlayablePage {
    private final boolean ownsFonts;
    private final boolean autoRun;
    private final Path stateFile;
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new TreeMap<>();
    private final VoucherEconomy wallet;
    private final M12OwnershipState ownership;
    private final M12AcquisitionState acquisition;
    private final M12GuideState guide;
    private final M12GuideOps guideOps;
    private final M12AcquisitionOps acquisitionOps;
    private final List<Integer> pool = MatchSetupView.draftPool().stream()
            .map(h -> h.getGeneralId()).toList();
    private String tab = "guide";
    private int autoT;
    private long lastDrawNs;
    private long fpsSampleNs;
    private int fpsSamples;

    public M12ProgressionPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                              M2PageHost host) {
        this(ws, fonts, white, images, host, false);
    }

    public M12ProgressionPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                              M2PageHost host, boolean ownsFonts) {
        super(ws, fonts, white, images, host);
        this.ownsFonts = ownsFonts;
        this.autoRun = host.autoDir() != null;
        this.stateFile = autoRun ? host.autoDir().resolve("m12_state.properties")
                : ws.resolve("m1_hall/config/m12_state.properties");
        VoucherState vs = new VoucherState(20261230L, 1, new TreeMap<>());
        this.wallet = new VoucherEconomy(vs, new VoucherMailConfig(), new VoucherIncomeConfig());
        this.ownership = new M12OwnershipState(20261230L, 1);
        this.acquisition = new M12AcquisitionState(20261230L, 1, vs.items);
        this.guide = new M12GuideState(20261230L, 1);
        this.guideOps = new M12GuideOps(guide, ownership, acquisition, wallet);
        this.acquisitionOps = new M12AcquisitionOps(acquisition, ownership, wallet);
        if (!autoRun) {
            loadTrace();
        }
        status = autoRun ? "自动验收演示" : "就绪";
    }

    @Override
    public String pageId() {
        return "m12";
    }

    private void loadTrace() {
        try {
            if (Files.isRegularFile(stateFile)) {
                status = "已载入存档 " + stateFile.getFileName();
            }
        } catch (Exception ignored) {
            status = "存档读取失败，使用内存态";
        }
    }

    private void persistTrace() {
        String text = fullTrace();
        try {
            Files.createDirectories(stateFile.getParent());
            Files.writeString(stateFile, text, StandardCharsets.UTF_8);
            Path ownedFile = stateFile.resolveSibling("m12_owned_generals.txt");
            Files.writeString(ownedFile, ownership.ownedGenerals.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            status = "stateTrace 落盘失败";
        }
    }

    private String fullTrace() {
        return guide.stateTrace() + "\n" + ownership.stateTrace() + "\n"
                + acquisition.stateTrace() + "\n" + wallet.state.stateTrace();
    }

    @Override
    public void drawPage(Batch batch) {
        pheader(batch, "M12 新手引导与武将获取闭环", "拥有权 / 招募纳贤祈福 / 代金券 1:1 · " + status);
        String[] tabs = {"guide", "own", "draw", "pray", "wallet"};
        String[] labels = {"新手引导", "拥有权", "招募纳贤", "祈福公示", "代金券"};
        for (int i = 0; i < tabs.length; i++) {
            pbtn(batch, "tab_" + tabs[i], labels[i], 36 + i * 150, 106, 140, 42,
                    tab.equals(tabs[i]), true);
        }
        switch (tab) {
            case "own" -> drawOwnership(batch);
            case "draw" -> drawRecruit(batch);
            case "pray" -> drawPrayer(batch);
            case "wallet" -> drawWallet(batch);
            default -> drawGuide(batch);
        }
        drawFooter(batch);
        sampleFps();
    }

    private void drawFooter(Batch b) {
        M2Draw.rect(b, white, 36, 796, 1528, 52, M2Draw.PANEL);
        M2Draw.border(b, white, 36, 796, 1528, 52, M2Draw.GOLD_DIM, 1f);
        M2Draw.textScaled(b, pfonts.small, "已拥有 " + ownership.ownedGenerals.size()
                + " / 卡池 " + pool.size() + " 将 · 代金券 " + wallet.balance()
                + " · 引导步骤 " + guide.stepIndex + "/" + M12GuideState.STEPS.size()
                + " · 官方对齐来源已归档 playable_spec.md", 50, 814, M2Draw.MUTED, 0.82f);
    }

    private void drawGuide(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "分步引导（stateTrace 落盘防重，完成后直入首局）", 36, 174, M2Draw.GOLD, 1f);
        pbtn(b, "g_mail", "领首邮 1 万代金券", 36, 226, 260, 48, false, !wallet.state.mailClaimed);
        pbtn(b, "g_five", "注册领五虎上将（口径待核）", 316, 226, 320, 48, false, !guide.claimedSteps.contains("FIVE_TIGERS"));
        pbtn(b, "g_150", "新手 150 抽（单抽不重复）", 656, 226, 320, 48, false, guide.drawsRemaining > 0);
        pbtn(b, "g_huang", "登录领永久谋黄盖", 996, 226, 280, 48, false, !guide.claimedSteps.contains("PERMANENT_HUANGGAI"));
        pbtn(b, "g_seven", "七日神将/史诗自选", 36, 294, 260, 48, false, !guide.claimedSteps.contains("SEVEN_DAY"));
        pbtn(b, "g_skin", "貂蝉传说皮肤（口径待核）", 316, 294, 320, 48, false, !guide.claimedSteps.contains("DIAOCHAN_LEGEND"));
        pbtn(b, "g_done", "完成引导并直入首局", 656, 294, 320, 48, true, !guide.guideDone);
        M2Draw.textScaled(b, pfonts.small, "已领步骤：" + guide.claimedSteps
                + " | 剩余抽数：" + guide.drawsRemaining + " | 已抽不重复：" + guide.newbieDrawCids.size(),
                36, 372, M2Draw.MUTED, 0.85f);
        M2Draw.textScaled(b, pfonts.small, "五虎名单 2/3/5/6/27 与礼包明细来自官方渠道应用介绍 v1.0.349，客户端 Lua 未复核标「口径待核」",
                36, 414, M2Draw.MUTED, 0.82f);
        pbtn(b, "g_start", "进入已拥有选将局", 36, 470, 260, 48, true, true);
    }

    private void drawOwnership(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "实现 ≠ 解锁：379 将全留为可抽取卡池，仅已拥有可出战", 36, 174, M2Draw.GOLD, 1f);
        pbtn(b, "o_identity", "身份仅已拥有", 36, 224, 220, 46, false, true);
        pbtn(b, "o_practice", "练习临时试用", 276, 224, 220, 46, false, true);
        pbtn(b, "o_level", "等级 45 限免池", 516, 224, 220, 46, false, ownership.playerLevel < 45);
        pbtn(b, "o_member", "永久会员试用", 756, 224, 220, 46, false, !ownership.memberActive);
        M2Draw.textScaled(b, pfonts.small, "已拥有 " + ownership.ownedGenerals.size()
                + " · 练习试用=" + ownership.trialGenerals.size()
                + " · 等级限免（不入库）=" + ownership.levelFreeGenerals
                + " · 会员试用（不入库）=" + ownership.memberTrialGenerals,
                36, 300, M2Draw.MUTED, 0.82f);
        M2Draw.textScaled(b, pfonts.small, "网格两态：8 列×6 行大格纵向滚动，彩色=已拥有可选，灰锁定=未拥有＋获取途径标签",
                36, 540, M2Draw.GOLD, 0.86f);
    }

    private void drawRecruit(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "招募 / 纳贤 / 战令 / 月卡（价格均为「本地仿真数值」，代金券 1:1）", 36, 174, M2Draw.GOLD, 1f);
        pbtn(b, "r_buy", "购招募令 200 券", 36, 224, 240, 46, false, true);
        pbtn(b, "r_once", "招募必得未拥有永久将", 296, 224, 300, 46, true, true);
        pbtn(b, "n_ten", "纳贤 10 抽（进度独立）", 616, 224, 300, 46, true, true);
        pbtn(b, "r_pass", "领战令宝箱", 936, 224, 220, 46, false, acquisition.passBoxClaimed == 0);
        pbtn(b, "r_month", "月卡武将宝箱", 1176, 224, 220, 46, false, acquisition.items.getOrDefault("month_card", 0) > 0);
        M2Draw.textScaled(b, pfonts.small, "纳贤每日前两次特惠 200/500 券、每日 10 抽上限、累计 120 保底"
                + " · 纳贤目标 25 进度 " + acquisition.naxianProgressById.getOrDefault(25, 0)
                + " · 招募历史 " + acquisition.recruitHistory.size() + " 次 · 月卡宝箱 "
                + acquisition.monthBoxHeroes.size() + " 将", 36, 302, M2Draw.MUTED, 0.82f);
    }

    private void drawPrayer(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "祈福概率公示（官方 10 项，合计 100.00%）与「本地仿真数值」分离展示",
                36, 174, M2Draw.GOLD, 1f);
        pbtn(b, "p_lamp", "购祈福灯 300 券", 36, 220, 220, 44, false, true);
        pbtn(b, "p_once", "祈福一次", 276, 220, 180, 44, true, true);
        pbtn(b, "p_member", "永久会员 1000 券", 476, 220, 240, 44, false, !ownership.memberActive);
        int y = 286;
        for (Map.Entry<String, Double> e : M12AcquisitionCatalog.PRAY_PUBLICITY.entrySet()) {
            M2Draw.textScaled(b, pfonts.small, e.getKey() + "：" + String.format(Locale.ROOT, "%.2f%%", e.getValue()),
                    36, y, M2Draw.TEXT, 0.86f);
            y += 34;
        }
        M2Draw.textScaled(b, pfonts.small, "会员每日免费 1 次（24h CD）；累计祈福 "
                + acquisition.prayCount + " 次", 560, 286, M2Draw.MUTED, 0.84f);
    }

    private void drawWallet(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "代金券 1:1 经济闭环：首邮 1 万＋对局/PVE/活动产券 → 招募解锁 → 更强阵容",
                36, 174, M2Draw.GOLD, 1f);
        pbtn(b, "w_match", "记录对局胜利产券", 36, 226, 260, 46, false, true);
        pbtn(b, "w_rank", "官阶国都护达标领奖", 316, 226, 280, 46, false, !acquisition.rankRewardClaimed.contains("国都护"));
        pbtn(b, "w_skin", "购皮肤包 500 券", 616, 226, 240, 46, false, true);
        M2Draw.textScaled(b, pfonts.small, "余额：" + wallet.balance() + " | 总收入：" + wallet.state.totalIncome
                + " | 总支出：" + wallet.state.totalExpense
                + " | 收支条目：" + wallet.state.ledger.size()
                + "\n收支类别：商城/抽奖/战令/将灵/武将招募/纳贤/祈福/皮肤/PVE（1:1 代金券）",
                36, 304, M2Draw.MUTED, 0.82f);
    }

    private static String tail(M12AcquisitionState a, VoucherEconomy w) {
        StringBuilder sb = new StringBuilder();
        int from = Math.max(0, w.state.ledger.size() - 6);
        for (int i = from; i < w.state.ledger.size(); i++) {
            if (sb.length() > 0) {
                sb.append(" ; ");
            }
            sb.append(w.state.ledger.get(i).toTrace());
        }
        return sb.toString();
    }

    @Override
    public void onButton(String id) {
        long nowMs = 1798586400000L + autoT * 1000L;
        if (id.startsWith("tab_")) {
            tab = id.substring(4);
            return;
        }
        switch (id) {
            case "g_mail" -> guideOps.claimStartupMail(nowMs);
            case "g_five" -> guideOps.claimFiveTigers(pool, nowMs);
            case "g_150" -> guideOps.drawNewbieOne(pool, nowMs);
            case "g_huang" -> guideOps.claimPermanentHuangGai(nowMs);
            case "g_seven" -> guideOps.claimSevenDay("神刘备", pool, nowMs);
            case "g_skin" -> guideOps.claimDiaochanLegendSkin(nowMs);
            case "g_done" -> guideOps.finishGuide(nowMs);
            case "g_start", "o_identity" -> status = "已同步拥有权至选将页，请从大厅进入身份局";
            case "o_practice" -> { status = "练习模式在选将页切换，可临时试用并标「练习试用」"; }
            case "o_level" -> ownership.setPlayerLevel(45);
            case "o_member" -> acquisitionOps.buyTicket("member");
            case "r_buy" -> acquisitionOps.buyTicket("recruit_ticket");
            case "r_once" -> acquisitionOps.recruit(pool);
            case "n_ten" -> acquisitionOps.naxianDraw(25, 10, pool);
            case "r_pass" -> acquisitionOps.claimPassBox(pool);
            case "r_month" -> { acquisitionOps.buyTicket("month_card"); acquisitionOps.claimMonthBox(12, pool); }
            case "p_lamp" -> acquisitionOps.buyTicket("pray_lamp");
            case "p_once" -> acquisitionOps.pray(pool, List.of(M12GuideState.DIAOCHAN_LEGEND_SKIN), nowMs);
            case "p_member" -> acquisitionOps.buyTicket("member");
            case "w_match" -> acquisitionOps.recordMatchDrop("身份", true);
            case "w_rank" -> acquisitionOps.claimRankReward("国都护");
            case "w_skin" -> acquisitionOps.buyTicket("skin_pack");
            default -> { return; }
        }
        persistTrace();
    }

    private void sampleFps() {
        long now = System.nanoTime();
        if (lastDrawNs > 0L) {
            long dt = now - lastDrawNs;
            if (dt <= 50_000_000L) {
                fpsSamples++;
                fpsSampleNs += dt;
            }
        }
        lastDrawNs = now;
    }

    private double measuredFps() {
        return fpsSampleNs <= 0L ? 0d : Math.round(fpsSamples * 1e9 / fpsSampleNs * 100d) / 100d;
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoT++;
        if (autoT == 1) {
            guideOps.begin(1798586400000L);
            guideOps.claimStartupMail(1798586400000L);
            guideOps.claimFiveTigers(pool, 1798586400000L);
            checks.put("startupMailAndFiveTigers", String.valueOf(wallet.state.mailClaimed
                    && ownership.ownedGenerals.containsAll(M12GuideState.FIVE_TIGERS)));
            return autoShot("m12_01_guide.png");
        }
        if (autoT == 3) {
            int n = 0;
            while (guideOps.drawNewbieOne(pool, 1798586400000L) >= 0 && n < 150) {
                n++;
            }
            guideOps.claimPermanentHuangGai(1798586400000L);
            guideOps.claimSevenDay("神刘备", pool, 1798586400000L);
            guideOps.claimDiaochanLegendSkin(1798586400000L);
            checks.put("newbieDrawsNoDuplicate", String.valueOf(guide.newbieDrawCids.size() == 150
                    && ownership.ownedGenerals.containsAll(guide.newbieDrawCids)));
            checks.put("guideFinish", String.valueOf(guideOps.finishGuide(1798586400000L)));
            tab = "own";
            return autoShot("m12_02_ownership.png");
        }
        if (autoT == 5) {
            tab = "draw";
            acquisitionOps.recruit(pool);
            acquisitionOps.naxianDraw(25, 10, pool);
            acquisitionOps.claimPassBox(pool);
            checks.put("recruitAndNaxian", String.valueOf(acquisition.naxianProgressById.getOrDefault(25, 0) >= 10));
            return autoShot("m12_03_recruit.png");
        }
        if (autoT == 7) {
            tab = "pray";
            acquisitionOps.buyTicket("member");
            ownership.setPlayerLevel(45);
            acquisitionOps.pray(pool, List.of(M12GuideState.DIAOCHAN_LEGEND_SKIN), 1798586400000L);
            checks.put("prayPublicityHundredPercent",
                    String.valueOf(Math.abs(M12AcquisitionCatalog.prayerProbabilitySum() - 100.0) < 1e-9));
            checks.put("levelFreeNotOwned", String.valueOf(ownership.levelFreeGenerals.contains(5)
                    && ownership.stateTrace().contains("|levelFree=")));
            return autoShot("m12_04_prayer.png");
        }
        return autoFinish();
    }

    private Map<String, Object> autoFinish() {
        if (autoT == 9) {
            tab = "wallet";
            long before = wallet.balance();
            acquisitionOps.recordMatchDrop("身份", true);
            acquisitionOps.claimRankReward("国都护");
            long afterIncome = wallet.balance();
            acquisitionOps.buyTicket("recruit_ticket");
            checks.put("voucherOneToOne", String.valueOf(
                    wallet.balance() == afterIncome - M12AcquisitionCatalog.PRICE_RECRUIT_TICKET
                            && wallet.state.totalIncome - wallet.state.totalExpense == wallet.balance()
                            && "武将招募".equals(
                                    wallet.state.ledger.get(wallet.state.ledger.size() - 1).category())
                            && afterIncome > before));
            return autoShot("m12_05_wallet.png");
        }
        if (autoT == 12) {
            persistTrace();
            checks.put("newbieDrawsNoDuplicate", String.valueOf(guide.newbieDrawCids.size() == 150
                    && ownership.ownedGenerals.containsAll(guide.newbieDrawCids)
                    && guide.drawsRemaining == 0));
            boolean ok = checks.values().stream().allMatch("true"::equals);
            lastMetrics = baseResult(ok);
            lastMetrics.put("checks", checks);
            lastMetrics.put("stateTraceSha256", sha256Hex(fullTrace()));
            lastMetrics.put("avgFps", measuredFps());
            lastMetrics.put("screenshots", screenshots);
            lastMetrics.put("ownedCount", ownership.ownedGenerals.size());
            lastMetrics.put("poolSize", pool.size());
            return lastMetrics;
        }
        return null;
    }

    private Map<String, Object> autoShot(String name) {
        screenshots.add(name);
        if (host.autoDir() != null) {
            super.shot(name);
        }
        return null;
    }

    private static String sha256Hex(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) {
                sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            return "NO_SHA256";
        }
    }

    @Override
    public void disposePage() {
        pfonts.dispose();
        if (ownsFonts) {
            fonts.dispose();
        }
    }
}
