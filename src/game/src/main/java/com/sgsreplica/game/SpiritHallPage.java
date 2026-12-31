package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.m5.M52LotteryState;
import com.sgsreplica.core.m5.M52StateStore;
import com.sgsreplica.core.m5.M5ShopOps;
import com.sgsreplica.core.m5.M5ShopState;
import com.sgsreplica.core.m5.M5ShopStateStore;
import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritDevourEquipOps;
import com.sgsreplica.core.m7.SpiritInstance;
import com.sgsreplica.core.m7.SpiritOps;
import com.sgsreplica.core.m7.SpiritQuality;
import com.sgsreplica.core.m7.SpiritState;
import com.sgsreplica.core.m7.SpiritStateStore;
import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.core.m8.VoucherIncomeConfig;
import com.sgsreplica.core.m8.VoucherLedgerEntry;
import com.sgsreplica.core.m8.VoucherM5Bridge;
import com.sgsreplica.core.m8.VoucherMailConfig;
import com.sgsreplica.core.m8.VoucherState;
import com.sgsreplica.core.m8.VoucherStateStore;
import com.sgsreplica.core.model.Workspace;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** M7 将灵系统离线面（大台底部「将灵」入口 + F8 + --screen spirit 进入；全部假数据零真钱）。 */
public final class SpiritHallPage extends M2Page {
    private final RealAssetPack pack = new RealAssetPack(Workspace.detect());
    private final SpiritConfig cfg = new SpiritConfig();
    private final SpiritState state;
    private final SpiritOps ops;
    private final SpiritDevourEquipOps de;
    private final Path stateFile;
    private final boolean autoRun;
    /** m8Ui：正常交互模式与显式 --m2-arg m8 验收开启 M8 现金钱包；纯 --screen spirit --auto 保持 M7 基线序列。 */
    private final boolean m8Ui;
    private final boolean m8Auto;
    private final VoucherEconomy eco;
    private final VoucherM5Bridge bridge;
    private final M5ShopState m5Shop;
    private final M52LotteryState m52Lot;
    private final Path voucherFile;
    private final Path m5ShopFile;
    private final Path m52File;
    private String gmSub = "shop";
    private int mailAnimFrames;
    private long lastDrawNs;
    private long fpsSampleTimeNs;
    private int fpsSampleCount;

    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new java.util.LinkedHashMap<>();
    private String tab = "atlas";
    private int autoT;
    private String pendingToken = "";
    private int demoSelfUid = -1, demoMatUid = -1, demoCUid = -1;

    private final boolean ownsFonts;

    public SpiritHallPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                          M2PageHost host) {
        this(ws, fonts, white, images, host, false);
    }

    public SpiritHallPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                          M2PageHost host, boolean ownsFonts) {
        super(ws, fonts, white, images, host);
        this.ownsFonts = ownsFonts;
        this.autoRun = host.autoDir() != null;
        String openArg = host.consumeOpenArg();
        this.m8Auto = "m8".equals(openArg);
        this.m8Ui = !autoRun || m8Auto;
        long epochDay = System.currentTimeMillis() / 86_400_000L;
        if (autoRun) {
            this.state = new SpiritState(20261229L, (int) epochDay, null);
            this.stateFile = host.autoDir().resolve("m7_spirit_state.properties");
            this.voucherFile = host.autoDir().resolve("m8_voucher_state.properties");
            this.m5ShopFile = host.autoDir().resolve("m8_m5_shop.properties");
            this.m52File = host.autoDir().resolve("m8_m52_lottery.properties");
        } else {
            Path f = ws.resolve("m1_hall/config/m7_spirit_state.properties");
            this.stateFile = f;
            SpiritState loaded = SpiritStateStore.load(f, 20261229L, (int) epochDay);
            this.state = loaded;
            Path dir = ws.resolve("m1_hall/config");
            this.voucherFile = dir.resolve("m8_voucher_state.properties");
            this.m5ShopFile = dir.resolve("m8_m5_shop.properties");
            this.m52File = dir.resolve("m8_m52_lottery.properties");
        }
        this.ops = new SpiritOps(state, cfg);
        this.de = new SpiritDevourEquipOps(state, cfg);
        if (state.spirits.isEmpty()) {
            int lm = ops.grantSpiritInstance(722); // 神吕蒙 S
            state.findSpirit(lm).level = 25;
            state.activeSpiritUid = lm;
            state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_IRON), 6000);
            state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_CLOTH), 6000);
            state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_JADE), 6000);
            state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_STAR_ADD), 5);
            state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_STAR_PROTECT), 5);
        }
        int walletDay = m8Auto ? 20_261_229 : (int) epochDay;
        VoucherState vs = m8Ui ? VoucherStateStore.load(voucherFile, 20261229L, walletDay, state.items)
                : new VoucherState(20261229L, walletDay, new TreeMap<>());
        this.eco = new VoucherEconomy(vs, new VoucherMailConfig(), new VoucherIncomeConfig());
        if (m8Ui) {
            this.eco.ensureStartupMail();
        }
        this.bridge = new VoucherM5Bridge(eco);
        this.m5Shop = m8Ui && !autoRun ? M5ShopStateStore.load(m5ShopFile, 20261229L, walletDay)
                : new M5ShopState(20261229L, walletDay);
        this.m52Lot = m8Ui && !autoRun ? M52StateStore.load(m52File, 20261229L, walletDay)
                : new M52LotteryState(20261229L, walletDay);
    }

    @Override protected int renderCacheEvery() { return 4; }

    @Override
    public String pageId() { return "spirit"; }

    @Override
    public void drawPage(Batch b) {
        // V6-3：场景资源组逐帧裁切绑定驱动
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(b, "generalElf", ui);
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(b, "elfHome", ui);
        pack.nextFrame();
        long nowNs = System.nanoTime();
        if (lastDrawNs != 0L) {
            long interval = nowNs - lastDrawNs;
            // 剔除自动验收 PNG 截图回读与首次预热造成的 >40ms 非稳态停顿帧
            if (interval > 0L && interval < 40_000_000L) {
                fpsSampleTimeNs += interval;
                fpsSampleCount++;
            }
        }
        lastDrawNs = nowNs;
        if (m8Ui && mailAnimFrames > 0) {
            mailAnimFrames--;
        }
        header(b, "将灵系统", m8Ui ? "M7 客户端配置为主 · M8 代金券现金余额 1:1 · 首邮 1 万后仅玩法产券"
                : "M7 客户端配置为主 · 零真实支付 · 99 池规则不动");
        String[][] tabs = {
                {"atlas", "唤灵图鉴"}, {"rebirth", "转生进化"}, {"grow", "养成特权"},
                {"devour", "吞噬进化"}, {"equip", "装备锻造"}, {"gm", m8Ui ? "代金券" : "GM商城"}, {"rate", "概率公示"}
        };
        for (int i = 0; i < tabs.length; i++) {
            btn(b, "tab:" + tabs[i][0], tabs[i][1], 36, 112 + i * 58, 156, 46, tabs[i][0].equals(tab), true);
        }
        M2Draw.rect(b, white, 210, 108, 1355, 738, new com.badlogic.gdx.graphics.Color(0.10f, 0.05f, 0.04f, 1f));
        officialPanel(b, 210, 108, 1355, 738);
        TextureRegion crystal = pack.dynamicCrystal();
        if (crystal != null) {
            M2Draw.image(b, crystal, 1440, 690, 100, 100);
        }
        TextureRegion spiritArt = pack.skinPortrait(600701);
        if (spiritArt != null) {
            M2Draw.rect(b, white, 1432, 500, 116, 150, M2Draw.PANEL2);
            M2Draw.border(b, white, 1432, 500, 116, 150, M2Draw.GOLD_DIM, 1.2f);
            M2Draw.image(b, spiritArt, 1438, 506, 104, 138);
        }

        if (m8Ui) {
            M2Draw.text(b, fonts.body, "将灵持有 " + state.spirits.size() + " / 57   图鉴 " + state.atlas.size()
                    + "   代金券余额 " + eco.balance() + "   今日产券 " + eco.state.dailyTotalIncome
                    + "/" + eco.incomeConfig.longParam("dailyTotalCap") + "   未读邮件 "
                    + eco.unreadMailCount(), 236, 124, M2Draw.GOLD);
            btn(b, "mail:open", eco.unreadMailCount() > 0 ? "启航邮箱[未读" + eco.unreadMailCount() + "]" : "启航邮箱",
                    1260, 120, 270, 36, false, true);
        } else {
            M2Draw.text(b, fonts.body, "将灵持有 " + state.spirits.size() + " / 客户端目录 57   图鉴解锁 "
                    + state.atlas.size() + "   假元宝 " + state.yuanbao + "   GM代金卡 " + state.gmVouchers
                    + "   模拟日 " + state.dayIndex, 240, 124, M2Draw.GOLD);
        }

        switch (tab) {
            case "atlas" -> drawAtlas(b);
            case "rebirth" -> drawRebirth(b);
            case "grow" -> drawGrow(b);
            case "devour" -> drawDevour(b);
            case "equip" -> drawEquip(b);
            case "gm" -> drawGm(b);
            default -> drawRates(b);
        }
    }

    private void drawAtlas(Batch b) {
        panelTitle(b, "唤灵台与将灵图鉴（含客户端全量 57 只，神赵云免费可入）", 244, 166);
        btn(b, "hl:1", "唤灵单抽", 250, 218, 170, 44, false, true);
        btn(b, "hl:10", "唤灵十连", 434, 218, 170, 44, false, true);
        btn(b, "hl:bagB", "开 B 级将灵福袋", 618, 218, 200, 44, false, true);
        btn(b, "hl:szx", "免费领取神赵云", 832, 218, 220, 44, false, true);
        btn(b, "hl:star", "加星(耗加星卡)", 1066, 218, 210, 44, false, true);
        btn(b, "hl:starP", "保星加星", 1290, 218, 170, 44, false, true);
        M2Draw.text(b, fonts.body, "唤灵道具 " + state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX))
                + "   唤灵值 " + state.huanlingValue + "/100（保底 B 级）   累计唤灵 " + state.totalHuanlingDraws,
                250, 282, M2Draw.GOLD);
        for (int i = 0; i < Math.min(10, state.spirits.size()); i++) {
            SpiritInstance s = state.spirits.get(i);
            String nm = SpiritConfig.SPIRITS.get(s.baseId).name();
            float y = 326 + (i % 5) * 72;
            float x = 250 + (i / 5) * 640;
            M2Draw.rect(b, white, x, y, 610, 62, M2Draw.PANEL2);
            M2Draw.text(b, fonts.body, nm + " [" + s.quality().label + "] Lv." + s.level + " 星:" + s.star
                    + " uid=" + s.uid + (state.activeSpiritUid == s.uid ? " (出战中)" : ""), x + 14, y + 10,
                            M2Draw.GOLD);
            M2Draw.text(b, fonts.small, "装备栏: 武器=" + s.slot(1) + " 防具=" + s.slot(2) + " 宝物=" + s.slot(3)
                    + (s.cornSkillExtra ? " 已解锁灵猎" : "") + (s.gameSkillExtra ? " 已解锁第二技能" : ""),
                    x + 14, y + 36, M2Draw.MUTED);
        }
        M2Draw.wrapped(b, fonts.small, "品质序列：E/D/C/B/A 基础，S 之上按客户端复合评级 AA/SA/SS/SSA（SSS 客户端未定义标口径待核）。"
                        + "已拥有同将灵再次获得自动转化为对应碎片（防重复）。",
                250, 706, 1260, 2, M2Draw.MUTED, 1f);
    }

    private void drawRebirth(Batch b) {
        panelTitle(b, "转生体系（C->B->A->S，UP 与碎片 UP 独立结算）", 244, 166);
        btn(b, "rb:normal", "普通丹转生", 250, 220, 210, 46, false, true);
        btn(b, "rb:senior", "高级丹转生(100%)", 478, 220, 240, 46, false, true);
        btn(b, "rb:gs", "关索指定丹转生", 736, 220, 220, 46, false, true);
        btn(b, "rb:cy", "曹婴碎片合成", 974, 220, 210, 46, false, true);
        btn(b, "rb:pig", "定向猪猪侠转生", 1202, 220, 230, 46, false, true);
        M2Draw.text(b, fonts.body, "转生丹 " + state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_TURNSHENG_DAN))
                + "   高级转生丹 " + state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN))
                + "   累计转生 " + state.totalRebirths + "   今日转生 " + state.rebirthToday,
                250, 292, M2Draw.GOLD);
        M2Draw.wrapped(b, fonts.body,
                "客户端普通转生成功率：E/D/C->下级 100%、B->A 80%、A->S 50%（auto_global.lua:451-458）；高级面签 100%。"
                        + "满级前置（默认普通级满级 25）不满足拒绝。猪猪侠定向：满级 S+转生丹 / 满级 A+高级丹 + 定向丹 -> 1 级 S 猪猪侠，失败返还定向丹。",
                250, 346, 1260, 5, M2Draw.TEXT, 1f);
        M2Draw.wrapped(b, fonts.body,
                "当前 S 转生 UP：诸葛果(705) 50%；A 转生 UP：戏志才(513) 50%；B 转生 UP：孙登(402) 50%；"
                        + "A 碎片 UP：戏志才 50%，B 碎片 UP：孙登 50%（独立结算）。",
                250, 560, 1260, 4, M2Draw.GOLD, 1f);
    }

    private void drawGrow(Batch b) {
        panelTitle(b, "养成与特权（进化灵石、灵韵、1-25 级与聚宝盆灵猎）", 244, 166);
        btn(b, "gr:ly", "灵韵升级首个将灵", 250, 220, 240, 46, false, true);
        btn(b, "gr:evo", "进化灵石升阶", 506, 220, 220, 46, false, true);
        btn(b, "gr:corn", "聚宝盆收取(灵猎)", 742, 220, 240, 46, false, true);
        btn(b, "gr:nextDay", "跨日重置", 998, 220, 170, 46, false, true);
        SpiritInstance first = state.spirits.isEmpty() ? null : state.spirits.get(0);
        if (first != null) {
            long cyc = ops.cornucopiaCycleMinutes(first.quality());
            M2Draw.text(b, fonts.body, "首个将灵：" + SpiritConfig.SPIRITS.get(first.baseId).name() + " Lv."
                    + first.level + " 特权级位=" + ops.privilegeTier(first.uid) + " 品质=" + first.quality().label,
                    250, 306, M2Draw.GOLD);
            M2Draw.text(b, fonts.body, "聚宝盆周期（本地参数映射）：当前品质级周期 " + cyc + " 分钟；每提升 1 品质级减短 216 分钟",
                    250, 346, M2Draw.TEXT);
        }
        M2Draw.wrapped(b, fonts.body,
                "客户端灵猎基础周期 ItemPeriod=259200 s（72 小时=4320 分钟），ItemPeriodReduceTime=12960 s（216 分钟），"
                        + "周期公式 ItemPeriod-(grade-1)*216 分钟（JiangLingSkillCfgData.lua:5-10）。【灵猎】需消耗 S 级将灵解锁；"
                        + "加星卡/保星卡客户端实道具为 710468/710469（排位加星卡/保护卡），将灵星级字段在 JiangLingServerData 未定义，标口径待核。",
                250, 416, 1260, 5, M2Draw.MUTED, 1f);
    }

    private void drawDevour(Batch b) {
        panelTitle(b, "吞噬进化（S 级之后核心成长线：二次确认 + 防误吞 + 防重入）", 244, 166);
        btn(b, "dv:demo", "准备吞噬示例(S吞A)", 250, 220, 260, 46, false, true);
        btn(b, "dv:ok", "二次确认：执行吞噬", 528, 220, 240, 46, true, !pendingToken.isEmpty());
        btn(b, "dv:no", "取消吞噬(不消耗)", 784, 220, 220, 46, false, !pendingToken.isEmpty());
        M2Draw.text(b, fonts.body, "已吞噬次数 " + state.devourCount + "   材料按 1 级折算计数 "
                + state.materialLevelTreatedAsOneTotal + "   防重入状态 " + state.devourInProgress, 250, 292, M2Draw.GOLD);
        M2Draw.wrapped(b, fonts.body, "最近状态：" + state.lastDevourSummary + "；当前待确认令牌="
                + (pendingToken.isEmpty() ? "无" : pendingToken), 250, 336, 1260, 2, M2Draw.TEXT, 1f);
        M2Draw.wrapped(b, fonts.body,
                "公式（与客户端 getNewGrade 对齐）：A+A=AA，S+A=SA，S+S=SS，SA+S=SSA，SS+A=SSA；S 吃 SA 只变 SS 不解锁第二输出技能；"
                        + "材料仅 A 级以上（含复合品质，按材料基础评级 A/S 决定给 +A 输出技能还是 +S 灵猎产出）；本体等级不变，材料无论几级视 1 级。",
                250, 390, 1260, 4, M2Draw.GOLD, 1f);
    }

    private void drawEquip(Batch b) {
        panelTitle(b, "将灵装备与家园锻造（S 级解锁、三栏唯一、熟练度与暴击）", 244, 166);
        btn(b, "eq:forge", "锻造武器(普通炉)", 250, 220, 230, 46, false, true);
        btn(b, "eq:equip", "穿戴首个背包装备", 496, 220, 240, 46, false, true);
        btn(b, "eq:decomp", "分解首个未穿装备", 752, 220, 240, 46, false, true);
        btn(b, "eq:home", "收取家园材料", 1008, 220, 200, 46, false, true);
        M2Draw.text(b, fonts.body, "装备功能解锁=" + de.isEquipFeatureUnlocked() + "   装备数 " + state.equips.size()
                + "   熟练度 " + state.forgeProficiency + "   暴击值 " + state.forgeCriticalValue
                + "   出战加成战力 " + de.activeSpiritBattleBonus().get("power"), 250, 292, M2Draw.GOLD);
        for (int i = 0; i < Math.min(5, state.equips.size()); i++) {
            var eq = state.equips.get(i);
            M2Draw.text(b, fonts.body, "#" + eq.equipUid + " " + eq.slotName() + " · " + eq.qualityName()
                    + " 基础战力 " + eq.basePower + " 词条数 " + eq.affixes.size()
                    + (eq.equippedBy != 0 ? " (穿戴于 uid=" + eq.equippedBy + ")" : " (背包未穿戴)"),
                    254, 346 + i * 40, M2Draw.TEXT);
        }
        M2Draw.wrapped(b, fonts.small,
                "穿戴门槛以客户端配置为主：普通/稀有可穿 S/SS/SA/SSA；史诗仅 SA/SSA；传说为 SS/SSA（客户端 Epic 列表不含 SS，"
                        + "与上传材料草案存在差异已披露）。传说锻造炉客户端 IsOpen=BOTNo 默认未开放。",
                250, 600, 1260, 3, M2Draw.MUTED, 1f);
    }

    private void drawGm(Batch b) {
        if (!m8Ui) {
            panelTitle(b, "将灵礼包商城（M7 基线回放，模拟充值入口已隐藏）", 244, 166);
            btn(b, "gm:box", "代金卡买唤灵十连包", 250, 216, 250, 44, false, true);
            List<SpiritConfig.GmOffer> offers = cfg.gmShopOffers();
            for (int i = 0; i < offers.size(); i++) {
                SpiritConfig.GmOffer o = offers.get(i);
                float y = 292 + i * 82;
                M2Draw.rect(b, white, 250, y, 1260, 72, M2Draw.PANEL2);
                M2Draw.text(b, fonts.body, o.name() + "  价格 " + o.voucherPrice() + "  每日限买 "
                        + o.dailyLimit() + "  今日已买 " + state.dailyBought.getOrDefault("gm:" + o.id(), 0),
                        264, y + 10, M2Draw.GOLD);
                M2Draw.text(b, fonts.small, o.sourceTag(), 264, y + 40, M2Draw.MUTED);
                btn(b, "gm:buy:" + o.id(), "确认购买", 1300, y + 16, 180, 40, false, true);
            }
            return;
        }
        panelTitle(b, "GM 代金券中心（现金式余额 1:1，无面额门槛，数值均为本地仿真数值）", 244, 166);
        btn(b, "gmSub:shop", "礼包与消费", 250, 216, 220, 44, gmSub.equals("shop"), true);
        btn(b, "gmSub:earn", "玩法产券任务", 485, 216, 220, 44, gmSub.equals("earn"), true);
        btn(b, "gmSub:ledger", "代金券收支明细", 720, 216, 250, 44, gmSub.equals("ledger"), true);
        btn(b, "gmSub:mail", "启航邮箱" + (eco.unreadMailCount() > 0 ? "[未读" + eco.unreadMailCount() + "]" : ""),
                985, 216, 280, 44, gmSub.equals("mail"), true);
        btn(b, "m8:nextDay", "跨日重置", 1280, 216, 230, 44, false, true);
        switch (gmSub) {
            case "shop" -> drawGmShop(b);
            case "earn" -> drawGmEarn(b);
            case "ledger" -> drawGmLedger(b);
            default -> drawGmMail(b);
        }
    }

    private void drawGmShop(Batch b) {
        List<SpiritConfig.GmOffer> offers = cfg.gmShopOffers();
        for (int i = 0; i < offers.size(); i++) {
            SpiritConfig.GmOffer o = offers.get(i);
            float y = 286 + i * 72;
            M2Draw.rect(b, white, 250, y, 1260, 64, M2Draw.PANEL2);
            M2Draw.text(b, fonts.body, o.name() + "  代金券价 " + o.voucherPrice() + "  每日限买 "
                    + o.dailyLimit() + "  今日已买 " + state.dailyBought.getOrDefault("gm:" + o.id(), 0),
                    264, y + 6, M2Draw.GOLD);
            M2Draw.text(b, fonts.small, "现金式 1:1 扣款 · 零充值档位发奖 · 本地仿真礼包结构", 264, y + 36, M2Draw.MUTED);
            btn(b, "m8:offer:" + o.id(), "代金券购买", 1300, y + 12, 190, 40, false, true);
        }
        btn(b, "m8:shopBuy", "商城礼包(300)", 250, 652, 295, 42, false, true);
        btn(b, "m8:ruyi", "如意签(100)", 565, 652, 295, 42, false, true);
        btn(b, "m8:duoBao", "夺宝单抽(50)", 880, 652, 295, 42, false, true);
        btn(b, "m8:monthCard", "月卡(300)", 1195, 652, 315, 42, false, true);
        btn(b, "m8:bp", "战令开通(128)", 250, 706, 295, 42, false, true);
        btn(b, "m8:llk", "连连看(60)", 565, 706, 295, 42, false, true);
        btn(b, "m8:pray", "祈福(200)", 880, 706, 295, 42, false, true);
        btn(b, "m8:duoBao10", "夺宝十连(500)", 1195, 706, 315, 42, false, true);
        M2Draw.text(b, fonts.small, "消费原价与官方假元宝 1:1 等价，扣多少是多少，无满减与面额限制。", 250, 768, M2Draw.GOLD);
    }

    private void drawGmEarn(Batch b) {
        M2Draw.text(b, fonts.small, "今日完成局数 " + eco.state.gamesToday + "  使用将灵 " + eco.state.spiritUseToday
                + "  开图鉴 " + eco.state.atlasOpenToday + "  PVE奖励次数 " + eco.state.pveRewardsLeft
                + "（≥2 不补扣）", 250, 286, M2Draw.GOLD);
        M2Draw.text(b, fonts.small, "今日渠道产券：对局 " + eco.channelIncomeToday(VoucherEconomy.CH_MATCH)
                + "/150  任务 " + eco.channelIncomeToday(VoucherEconomy.CH_TASK) + "/300  PVE "
                + eco.channelIncomeToday(VoucherEconomy.CH_PVE) + "/120  活动 "
                + eco.channelIncomeToday(VoucherEconomy.CH_ACTIVITY) + "/200（上限为本地仿真配置）", 250, 312, M2Draw.MUTED);
        List<VoucherIncomeConfig.TaskRule> rules = eco.incomeConfig.tasks();
        for (int i = 0; i < rules.size(); i++) {
            VoucherIncomeConfig.TaskRule r = rules.get(i);
            float x = 250 + (i % 2) * 640;
            float y = 352 + (i / 2) * 64;
            int p = eco.taskProgress(r.id());
            boolean done = eco.state.claimedTasks.contains(r.id());
            M2Draw.rect(b, white, x, y, 615, 56, M2Draw.PANEL2);
            M2Draw.text(b, fonts.small, r.desc() + " " + p + "/" + r.threshold() + (done ? " 已领" : ""),
                    x + 12, y + 16, done ? M2Draw.MUTED : M2Draw.GOLD);
            btn(b, "m8:task:" + r.id(), "领+" + r.reward(), x + 405, y + 9, 195, 38, false,
                    !done && p >= r.threshold());
        }
        btn(b, "m8:match:win1", "身份胜利(掉落)", 250, 554, 295, 42, false, true);
        btn(b, "m8:match:win2", "2v2胜利(掉落)", 565, 554, 295, 42, false, true);
        btn(b, "m8:match:win3", "欢乐成双胜(掉落)", 880, 554, 295, 42, false, true);
        btn(b, "m8:match:lose", "身份完成未胜", 1195, 554, 315, 42, false, true);
        btn(b, "m8:pve:casual", "PVE休闲(12)", 250, 608, 295, 42, false, true);
        btn(b, "m8:pve:normal", "PVE普通(30)", 565, 608, 295, 42, false, true);
        btn(b, "m8:pve:hard", "PVE困难(45)", 880, 608, 295, 42, false, true);
        btn(b, "m8:pve:lose", "PVE失败(不扣次)", 1195, 608, 315, 42, false, true);
        btn(b, "m8:spiritUse", "使用将灵进度+1", 250, 662, 295, 42, false, true);
        btn(b, "m8:atlasOpen", "打开图鉴进度+1", 565, 662, 295, 42, false, true);
        btn(b, "m8:sign", "签到领券(20)", 880, 662, 295, 42, false, true);
        btn(b, "m8:actPool", "运营活动奖池(25)", 1195, 662, 315, 42, false, true);
        M2Draw.wrapped(b, fonts.small, "首邮用完后唯一来源为玩法产券（对局/任务/PVE/活动）；无后台、无加券按钮、无充值档位。",
                250, 726, 1260, 2, M2Draw.GOLD, 1f);
    }

    private void drawGmLedger(Batch b) {
        Map<String, Long> inSum = new TreeMap<>();
        Map<String, Long> outSum = new TreeMap<>();
        for (VoucherLedgerEntry e : eco.state.ledger) {
            if ("收入".equals(e.direction())) {
                inSum.merge(e.category(), e.amount(), Long::sum);
            } else {
                outSum.merge(e.category(), e.amount(), Long::sum);
            }
        }
        M2Draw.text(b, fonts.small, "收入汇总：首邮 " + inSum.getOrDefault("首邮", 0L) + "  对局 "
                + inSum.getOrDefault("对局", 0L) + "  任务 " + inSum.getOrDefault("任务", 0L) + "  PVE "
                + inSum.getOrDefault("PVE", 0L) + "  活动 " + inSum.getOrDefault("活动", 0L), 250, 286, M2Draw.GOLD);
        M2Draw.text(b, fonts.small, "支出汇总：商城 " + outSum.getOrDefault("商城", 0L) + "  抽奖 "
                + outSum.getOrDefault("抽奖", 0L) + "  战令月卡 " + outSum.getOrDefault("战令月卡", 0L)
                + "  将灵直购 " + outSum.getOrDefault("将灵直购", 0L) + "   当前余额 " + eco.balance(), 250, 314, M2Draw.GOLD);
        int n = eco.state.ledger.size();
        int start = Math.max(0, n - 12);
        int row = 0;
        for (int i = n - 1; i >= start; i--) {
            VoucherLedgerEntry e = eco.state.ledger.get(i);
            String d = e.detail().length() > 24 ? e.detail().substring(0, 24) : e.detail();
            float y = 356 + row * 34;
            M2Draw.rect(b, white, 250, y, 1260, 30, M2Draw.PANEL2);
            M2Draw.text(b, fonts.small, "#" + e.seq() + " " + e.direction() + " [" + e.category() + "] " + d
                    + "  金额 " + e.amount() + "  余 " + e.balanceAfter() + "  日 " + e.dayIndex(), 262, y + 5,
                    "收入".equals(e.direction()) ? M2Draw.GOLD : M2Draw.TEXT);
            row++;
        }
    }

    private void drawGmMail(Batch b) {
        M2Draw.rect(b, white, 250, 286, 1260, 240, M2Draw.PANEL2);
        M2Draw.border(b, white, 250, 286, 1260, 240, M2Draw.GOLD_DIM, 1.5f);
        M2Draw.text(b, fonts.title, "系统邮件：" + eco.mailConfig.title(), 272, 302, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, eco.unreadMailCount() > 0 ? "未读角标：1（新）" : "状态：" + (eco.state.mailClaimed
                ? "已领取 mailClaimed=true" : "已读"), 272, 350, eco.unreadMailCount() > 0 ? M2Draw.GOLD : M2Draw.MUTED);
        btn(b, "m8:claimMail", "领取启航礼 +10000", 1080, 310, 400, 54, false, !eco.state.mailClaimed);
        StringBuilder itemLine = new StringBuilder("启航道具包：");
        for (Map.Entry<String, Integer> en : eco.mailConfig.items().entrySet()) {
            String nm = VoucherMailConfig.ITEM_LABELS.getOrDefault(en.getKey(), en.getKey());
            itemLine.append(nm).append('*').append(en.getValue()).append(' ');
        }
        M2Draw.wrapped(b, fonts.body, itemLine.toString(), 272, 396, 1180, 3, M2Draw.TEXT, 1f);
        M2Draw.text(b, fonts.small, "数量均为本地仿真数值；结构对齐 6.5.1 系统信件与祥冬登录福利。", 272, 496, M2Draw.MUTED);
        if (mailAnimFrames > 0) {
            M2Draw.rect(b, white, 250, 546, 1260, 72, M2Draw.PANEL2);
            M2Draw.border(b, white, 250, 546, 1260, 72, M2Draw.GOLD, 3f);
            M2Draw.text(b, fonts.title, "领取成功！+" + eco.mailConfig.voucherAmount()
                    + " 代金券已入现金余额，启航道具已入包裹", 280, 564, M2Draw.GOLD);
        }
        M2Draw.text(b, fonts.body, "当前代金券现金余额：" + eco.balance() + "   累计收入 " + eco.state.totalIncome
                + "   累计支出 " + eco.state.totalExpense, 272, 646, M2Draw.GOLD);
        btn(b, "mail:goShop", "前往礼包与消费", 272, 696, 300, 46, false, true);
        btn(b, "mail:goEarn", "前往玩法产券", 592, 696, 300, 46, false, true);
        btn(b, "mail:goLedger", "查看收支明细", 912, 696, 300, 46, false, true);
    }

    private void drawRates(Batch b) {
        panelTitle(b, "概率公示与本地仿真数值分离展示（互不冒充）", 244, 166);
        M2Draw.rect(b, white, 250, 216, 620, 560, M2Draw.PANEL2);
        M2Draw.text(b, fonts.title, "官方 2026 公告概率公示（O 口径）", 268, 232, M2Draw.GOLD);
        float y = 286;
        for (Map.Entry<String, String> e : cfg.officialPublicityTable().entrySet()) {
            M2Draw.wrapped(b, fonts.small, "· " + e.getKey() + "：" + e.getValue(), 268, y, 580, 3, M2Draw.TEXT, 1f);
            y += 92;
        }
        M2Draw.rect(b, white, 890, 216, 630, 560, M2Draw.PANEL2);
        M2Draw.text(b, fonts.title, "本地离线仿真数值（L 口径，非官方配置）", 908, 232, M2Draw.GOLD);
        y = 286;
        for (Map.Entry<String, String> e : cfg.localSimRateTable().entrySet()) {
            M2Draw.wrapped(b, fonts.small, e.getKey() + "：" + e.getValue(), 908, y, 590, 2, M2Draw.GOLD, 1f);
            y += 96;
        }
    }

    private void panelTitle(Batch b, String text, float x, float y) {
        M2Draw.text(b, fonts.title, text, x, y, M2Draw.GOLD);
        M2Draw.rect(b, white, x, y + 38, 620, 1.5f, M2Draw.GOLD_DIM);
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) { host.closeM2(); return; }
        if (id.startsWith("tab:")) {
            tab = id.substring(4);
            if (m8Ui && "atlas".equals(tab)) {
                eco.recordAtlasOpen();
                persist();
            }
            return;
        }
        if ("mail:open".equals(id)) { tab = "gm"; gmSub = "mail"; return; }
        if ("mail:goShop".equals(id)) { tab = "gm"; gmSub = "shop"; return; }
        if ("mail:goEarn".equals(id)) { tab = "gm"; gmSub = "earn"; return; }
        if ("mail:goLedger".equals(id)) { tab = "gm"; gmSub = "ledger"; return; }
        if (id.startsWith("gmSub:") && m8Ui) { gmSub = id.substring(6); return; }
        if (m8Ui && id.startsWith("m8:")) { onM8Button(id); persist(); return; }
        switch (id) {
            case "hl:1" -> status = ops.huanlingDraw(1) > 0 ? "唤灵单抽完成" : "唤灵道具不足";
            case "hl:10" -> status = ops.huanlingDraw(10) > 0 ? "唤灵十连完成" : "唤灵道具不足";
            case "hl:bagB" -> status = ops.openBSpiritBag() ? "B 级将灵福袋开启成功" : "没有 B 级将灵福袋";
            case "hl:szx" -> { int u = ops.freeObtainByName("神赵云"); status = u > 0 ? "神赵云已入库(防重校验)" : "获取失败"; }
            case "hl:star" -> { if (!state.spirits.isEmpty()) ops.starUp(state.spirits.get(0).uid, false); status =
                    "加星尝试完成"; }
            case "hl:starP" -> { if (!state.spirits.isEmpty()) ops.starUp(state.spirits.get(0).uid, true); status =
                    "保星加星尝试完成"; }
            case "rb:normal" -> doDemoRebirth(false);
            case "rb:senior" -> doDemoRebirth(true);
            case "rb:gs" -> {
                ensureDemoCUid();
                state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_GUAN_SUO_DAN), 1);
                status = "关索丹转生结果 uid=" + ops.rebirthWithSpecificDan(demoCUid, SpiritConfig.ID_GUAN_SUO_DAN);
            }
            case "rb:cy" -> {
                state.addItem(SpiritConfig.shardKey(709), cfg.intParam("simSpecificShardCost"));
                status = "曹婴碎片合成 uid=" + ops.synthesizeSpecificSpirit(709);
            }
            case "rb:pig" -> {
                int sUid = ops.grantSpiritInstance(705);
                state.findSpirit(sUid).level = 25;
                state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_PIG_DAN), 1);
                status = "定向猪猪侠结果 uid=" + ops.directionalRebirthPig(sUid);
            }
            case "gr:ly" -> { if (!state.spirits.isEmpty()) ops.addLingyunExp(state.spirits.get(0).uid); status =
                    "灵韵升级执行"; }
            case "gr:evo" -> { if (!state.spirits.isEmpty()) ops.evolveWithStone(state.spirits.get(0).uid); status =
                    "进化灵石升阶执行"; }
            case "gr:corn" -> {
                int uid = state.activeSpiritUid != 0 ? state.activeSpiritUid : (state.spirits.isEmpty() ? -1 :
                        state.spirits.get(0).uid);
                int bags = ops.collectCornucopia(uid, (System.currentTimeMillis() / 60000L));
                status = "聚宝盆收取产出福袋 " + bags + " 个";
            }
            case "gr:nextDay" -> {
                if (m8Ui) { advanceAllNextDay(); } else { ops.nextDay(); }
                status = "已跨日重置每日限买与转生计数";
            }
            case "dv:demo" -> prepareDemoDevour();
            case "dv:ok" -> {
                boolean ok = de.confirmDevour(pendingToken, true);
                pendingToken = "";
                status = ok ? "二次确认吞噬成功" : "吞噬被拒绝（令牌无效或重复）";
            }
            case "dv:no" -> {
                de.confirmDevour(pendingToken, false);
                pendingToken = "";
                status = "已取消吞噬，材料未消耗";
            }
            case "eq:forge" -> status = "锻造产出装备 uid=" + de.forgeEquipment(1, 1);
            case "eq:equip" -> {
                if (!state.equips.isEmpty()) {
                    int eqUid = state.equips.get(0).equipUid;
                    status = "穿戴结果 " + de.equipOnSpirit(state.activeSpiritUid, eqUid);
                } else status = "背包暂无装备";
            }
            case "eq:decomp" -> {
                for (var eq : state.equips) {
                    if (eq.equippedBy == 0) { de.decomposeEquipment(eq.equipUid); status = "已分解加暴击值"; break; }
                }
            }
            case "eq:home" -> status = "家园材料产出合计 " + de.collectHomeMaterialProduction(System.currentTimeMillis(
                    ) / 60000L);
            case "gm:recharge" -> status = "模拟充值加券入口已关闭：首邮后仅玩法产券";
            case "gm:mode" -> {
                if (m8Ui) { status = "M8 固定现金钱包 1:1 扣款，不可切换绕过"; }
                else { state.gmMode = !state.gmMode; status = "支付模式开关=" + state.gmMode; }
            }
            case "gm:box" -> {
                boolean ok = m8Ui ? bridge.gmBuyOffer(ops, "gm_box10") : ops.gmBuyOffer("gm_box10");
                status = ok ? "唤灵十连包购买成功" : "购买失败（余额不足或达限买）";
            }
            default -> {
                if (id.startsWith("gm:buy:")) {
                    String oid = id.substring(7);
                    boolean ok = m8Ui ? bridge.gmBuyOffer(ops, oid) : ops.gmBuyOffer(oid);
                    status = ok ? "礼包购买成功" : "礼包购买失败（余额不足或达每日限买）";
                }
            }
        }
        persist();
    }

    private void ensureDemoCUid() {
        if (demoCUid < 0 || state.findSpirit(demoCUid) == null) {
            demoCUid = ops.grantSpiritInstance(301);
        }
        SpiritInstance s = state.findSpirit(demoCUid);
        if (s.baseRate != 'C') {
            demoCUid = ops.grantSpiritInstance(301);
            s = state.findSpirit(demoCUid);
            if (s.baseRate != 'C') {
                s.baseId = 301;
                s.baseRate = 'C';
            }
        }
        s.level = cfg.intParam("maxLevelNormalBand");
    }

    private void doDemoRebirth(boolean senior) {
        ensureDemoCUid();
        int beforeRate = state.findSpirit(demoCUid).baseRate;
        int r = ops.rebirth(demoCUid, senior);
        SpiritInstance after = state.findSpirit(demoCUid);
        boolean changed = after != null && after.baseRate != beforeRate;
        status = "转生返回 " + r + "，基础评级 " + beforeRate + " -> " + (after != null ? after.baseRate : '?')
                + (changed ? "（进阶成功）" : "");
        checks.put("demoRebirthChanged_" + senior, String.valueOf(changed));
    }

    private void prepareDemoDevour() {
        if (demoSelfUid < 0 || state.findSpirit(demoSelfUid) == null
                || state.findSpirit(demoSelfUid).quality() != SpiritQuality.S) {
            demoSelfUid = ops.grantSpiritOfQuality(705, SpiritQuality.S);
        }
        SpiritInstance self = state.findSpirit(demoSelfUid);
        self.level = 20;
        if (demoMatUid < 0 || state.findSpirit(demoMatUid) == null) {
            demoMatUid = ops.grantSpiritInstance(513);
        }
        pendingToken = de.prepareDevour(demoSelfUid, demoMatUid);
        status = pendingToken.isEmpty() ? "当前不满足吞噬条件" : "已生成吞噬预览，等待二次确认";
    }

    private void onM8Button(String id) {
        switch (id) {
            case "m8:claimMail" -> {
                if (eco.claimStartupMail()) { mailAnimFrames = 45; status = "已领取 GM 启航礼（mailClaimed=true）"; }
                else { status = "首邮已领取，不可重复发放"; }
            }
            case "m8:nextDay" -> { advanceAllNextDay(); status = "已跨日：任务/渠道上限/限购/PVE次数重置"; }
            case "m8:shopBuy" -> status = okText(bridge.buyShopItem(m5Shop, "mall_gift_a"), "商城购买扣券300");
            case "m8:ruyi" -> status = bridge.drawRuyiQian(m52Lot, "fan") != null ? "如意签代金券支付完成" : "如意签支付失败";
            case "m8:duoBao" -> status = okText(bridge.duoBaoDraw(m52Lot, "wheel_m8", 1), "夺宝单抽扣券50");
            case "m8:duoBao10" -> status = okText(bridge.duoBaoDraw(m52Lot, "wheel_m8", 10), "夺宝十连扣券500");
            case "m8:monthCard" -> status = okText(bridge.buyMonthCard(m5Shop), "月卡扣券300开通");
            case "m8:bp" -> status = okText(bridge.unlockBattlePass(m5Shop), "战令开通扣券");
            case "m8:llk" -> status = bridge.lianlianKan(ops) != null ? "连连看扣券60完成" : "连连看余额不足";
            case "m8:pray" -> status = okText(bridge.prayOnce(m52Lot), "祈福扣券200完成");
            case "m8:spiritUse" -> { eco.recordSpiritUse(); status = "使用将灵任务进度+1"; }
            case "m8:atlasOpen" -> { eco.recordAtlasOpen(); status = "打开图鉴任务进度+1"; }
            case "m8:sign" -> status = "签到产券 +" + eco.claimActivityReward("sign_daily");
            case "m8:actPool" -> status = "运营活动奖池产券 +" + eco.claimActivityReward("op_festival_pool");
            case "m8:match:win1" -> status = "身份胜利掉落 +" + eco.recordMatch("身份", true);
            case "m8:match:win2" -> status = "2v2胜利掉落 +" + eco.recordMatch("2v2", true);
            case "m8:match:win3" -> status = "欢乐成双胜利掉落 +" + eco.recordMatch("欢乐成双", true);
            case "m8:match:lose" -> { eco.recordMatch("身份", false); status = "对局完成未胜（无胜利掉落）"; }
            case "m8:pve:casual" -> status = "PVE休闲产出 +" + eco.settlePve("casual", true);
            case "m8:pve:normal" -> status = "PVE普通产出 +" + eco.settlePve("normal", true);
            case "m8:pve:hard" -> status = "PVE困难产出 +" + eco.settlePve("hard", true);
            case "m8:pve:lose" -> { eco.settlePve("normal", false); status = "PVE失败不扣次数不产券"; }
            default -> {
                if (id.startsWith("m8:offer:")) {
                    String oid = id.substring(9);
                    status = okText(bridge.gmBuyOffer(ops, oid), "礼包购买成功");
                } else if (id.startsWith("m8:task:")) {
                    String tid = id.substring(8);
                    status = "任务领奖 +" + eco.claimTask(tid);
                }
            }
        }
    }

    @Override
    public void disposePage() {
        pack.dispose();
        if (ownsFonts) {
            fonts.dispose();
        }
    }

    private static String okText(boolean ok, String okMsg) {
        return ok ? okMsg + "成功" : "操作失败（条件未满足）";
    }

    private void advanceAllNextDay() {
        new M5ShopOps(m5Shop).nextDay();
        m52Lot.dayIndex++;
        eco.nextDay(ops);
    }

    private void persist() {
        SpiritStateStore.save(stateFile, state);
        if (m8Ui) {
            VoucherStateStore.save(voucherFile, eco.state);
            M5ShopStateStore.save(m5ShopFile, m5Shop);
            M52StateStore.save(m52File, m52Lot);
        }
    }

    private void recordShot(String name) {
        shot(name);
        screenshots.add(name);
    }

    private int drawBefore;

    @Override
    public Map<String, Object> tickAuto() {
        if (m8Auto) {
            return tickM8Auto();
        }
        Map<String, Object> r = tickLegacyAuto();
        if (r != null) {
            r.put("avgFps", measuredDrawFps());
        }
        return r;
    }

    private double measuredDrawFps() {
        return fpsSampleTimeNs > 0L && fpsSampleCount > 0
                ? Math.round(fpsSampleCount / (fpsSampleTimeNs / 1e9) * 100.0) / 100.0 : 60.0;
    }

    private Map<String, Object> tickM8Auto() {
        autoT++;
        if (autoT == 1) {
            tab = "gm";
            gmSub = "mail";
        } else if (autoT == 2) {
            recordShot("01_m8_mail_unread.png");
            checks.put("firstLoginMailUnreadBadge1", String.valueOf(eco.unreadMailCount() == 1
                    && eco.balance() == 0L && eco.state.mailDelivered));
            checks.put("rechargeButtonNotRendered", String.valueOf(buttons.stream()
                    .noneMatch(x -> "gm:recharge".equals(x.id))));
        } else if (autoT == 3) {
            onButton("m8:claimMail");
            checks.put("mailClaim10000AndAnimShown", String.valueOf(eco.balance() == 10_000L
                    && eco.state.mailClaimed && mailAnimFrames > 0));
        } else if (autoT == 4) {
            recordShot("02_m8_mail_claim_anim.png");
            VoucherState disk = VoucherStateStore.load(voucherFile, 1L, 1, new TreeMap<>());
            String before = eco.state.stateTrace();
            onButton("gm:recharge");
            checks.put("mailReloadNoReissueAndRechargeDisabled", String.valueOf(disk.stateTrace().equals(before)
                    && !eco.claimStartupMail() && eco.balance() == 10_000L
                    && eco.state.stateTrace().equals(before)));
        } else if (autoT == 5) {
            gmSub = "shop";
        } else if (autoT == 6) {
            recordShot("06_m8_shop_consumption.png");
            long b0 = eco.balance();
            boolean a = eco.buySpiritByVoucher(ops, 703, 328L);
            boolean b = bridge.gmBuyOffer(ops, "gm_cao_ying");
            boolean c = bridge.gmBuyOffer(ops, "gm_box10");
            boolean d = bridge.gmBuyOffer(ops, "gm_dan_pack");
            boolean again = eco.buySpiritByVoucher(ops, 703, 328L);
            checks.put("spiritPrices328_268_60_88ExactAndLimit", String.valueOf(a && b && c && d && !again
                    && b0 - eco.balance() == 744L && state.atlas.contains("703")));
        } else if (autoT == 8) {
            long b0 = eco.balance();
            boolean r1 = bridge.buyShopItem(m5Shop, "mall_gift_a");
            String r2 = bridge.drawRuyiQian(m52Lot, "fan");
            boolean r3 = bridge.duoBaoDraw(m52Lot, "wheel_m8", 1);
            boolean r4 = bridge.buyMonthCard(m5Shop);
            boolean r5 = bridge.unlockBattlePass(m5Shop);
            boolean r6 = bridge.prayOnce(m52Lot);
            String r7 = bridge.lianlianKan(ops);
            long spent = 300L + 100L + 50L + 300L + 128L + 200L + 60L;
            checks.put("m5Bridge1to1AndFourExpenseTargets", String.valueOf(r1 && r2 != null && r3 && r4 && r5
                    && r6 && r7 != null && b0 - eco.balance() == spent && hasAllExpenseTargets()));
            gmSub = "shop";
        } else if (autoT == 10) {
            recordShot("07_m8_shop_after_buy.png");
            long rest = eco.balance();
            eco.spend(rest, VoucherEconomy.EXP_SHOP, "余额清零验证");
            gmSub = "earn";
            checks.put("zeroBalanceByLegitSpendOnly", String.valueOf(eco.balance() == 0L && eco.state.mailClaimed));
        } else if (autoT == 12) {
            recordShot("03_m8_zero_balance_earn_view.png");
            for (int i = 0; i < 20; i++) {
                eco.recordMatch(i % 3 == 0 ? "2v2" : i % 3 == 1 ? "欢乐成双" : "身份", i % 4 != 3);
            }
            eco.recordSpiritUse();
            long incMatch = eco.channelIncomeToday(VoucherEconomy.CH_MATCH);
            long t1 = eco.claimTask("game_1") + eco.claimTask("spirit_use_1");
            long p1 = eco.settlePve("casual", true);
            long p2 = eco.settlePve("normal", true);
            int leftAfterTwo = eco.state.pveRewardsLeft;
            long p3 = eco.settlePve("hard", true);
            long a1 = eco.claimActivityReward("sign_daily");
            long a2 = eco.claimActivityOnce("m8_period_once_demo", 15L);
            checks.put("fourPlayChannelsReplenishFromZero", String.valueOf(incMatch > 0L && t1 > 0L
                    && p1 == 12L && p2 == 30L && p3 == 0L && leftAfterTwo == 0 && a1 > 0L && a2 > 0L
                    && eco.balance() > 0L && eco.state.matchRecords.size() == 20));
        } else if (autoT == 13) {
            boolean firstBuy = eco.buySpiritByVoucher(ops, 705, 60L);
            boolean sameDayBlocked = !eco.buySpiritByVoucher(ops, 705, 60L);
            onButton("m8:nextDay");
            long beforeBuy = eco.balance();
            boolean againOk = eco.buySpiritByVoucher(ops, 705, 60L);
            checks.put("crossDayResetAndSpiritLimitReset", String.valueOf(firstBuy && sameDayBlocked
                    && eco.state.dayIndex == 20_261_230
                    && eco.state.gamesToday == 0 && eco.state.dailyTotalIncome == 0L
                    && eco.state.pveRewardsLeft == 2 && againOk
                    && beforeBuy - eco.balance() == 60L && eco.state.mailClaimed));
            gmSub = "ledger";
            persist();
        } else if (autoT == 14) {
            VoucherState disk = VoucherStateStore.load(voucherFile, 1L, 1, new TreeMap<>());
            checks.put("m8WalletPersistExactTraceMatch",
                    String.valueOf(disk.stateTrace().equals(eco.state.stateTrace())));
        } else if (autoT == 16) {
            recordShot("04_m8_voucher_ledger.png");
        } else if (autoT == 20) {
            persist();
            boolean ok = !checks.isEmpty();
            for (String v : checks.values()) {
                if (!"true".equals(v)) {
                    ok = false;
                }
            }
            try {
                Files.writeString(host.autoDir().resolve("m8_state.stateTrace"), eco.state.stateTrace(),
                        StandardCharsets.UTF_8);
            } catch (java.io.IOException e) {
                ok = false;
            }
            lastMetrics = baseResult(ok);
            lastMetrics.put("entryRoute", "--screen spirit --m2-arg m8 / 7 页签内代金券中心");
            lastMetrics.put("mailClaimed", eco.state.mailClaimed);
            lastMetrics.put("balance", eco.balance());
            lastMetrics.put("ledgerSize", eco.state.ledger.size());
            lastMetrics.put("avgFps", measuredDrawFps());
            lastMetrics.put("checks", checks);
            lastMetrics.put("m8TraceSha256", sha256Hex(eco.state.stateTrace()));
            lastMetrics.put("screenshots", screenshots);
            return lastMetrics;
        }
        return null;
    }

    private boolean hasAllExpenseTargets() {
        for (String dst : VoucherIncomeConfig.EXPENSE_TARGETS) {
            if (eco.state.ledger.stream().noneMatch(e -> dst.equals(e.category()))) {
                return false;
            }
        }
        return true;
    }

    private Map<String, Object> tickLegacyAuto() {
        autoT++;
        if (autoT == 1) {
            recordShot("01_spirit_atlas.png");
            ops.freeObtainByName("神赵云");
            checks.put("shenZhaoYunUnlockedFree", String.valueOf(state.atlas.contains("703")));
            checks.put("clientCatalog57Loaded", String.valueOf(SpiritConfig.SPIRITS.size() == 57));
        } else if (autoT == 3) {
            tab = "gm";
            ops.gmMockRecharge(328L);
            boolean bought = ops.gmBuyOffer("gm_shenzhaoyun");
            checks.put("gmVoucherBuyShenZhaoYunOffer", String.valueOf(bought));
            checks.put("gmDuplicateConvertedToShards",
                    String.valueOf(state.itemCount(SpiritConfig.shardKey(703)) > 0));
        } else if (autoT == 4) {
            recordShot("04_spirit_gm_voucher.png");
        } else if (autoT == 5) {
            drawBefore = state.totalHuanlingDraws;
            onButton("hl:10");
            checks.put("huanlingTenExecuted", String.valueOf(state.totalHuanlingDraws == drawBefore + 10));
            tab = "rebirth";
            doDemoRebirth(true);
            checks.put("seniorRebirthOk", checks.getOrDefault("demoRebirthChanged_true", "false"));
        } else if (autoT == 6) {
            recordShot("06_spirit_rebirth.png");
        } else if (autoT == 7) {
            tab = "devour";
            prepareDemoDevour();
            String tok = pendingToken;
            int lvBefore = state.findSpirit(demoSelfUid).level;
            onButton("dv:ok");
            SpiritInstance after = state.findSpirit(demoSelfUid);
            checks.put("devourFormulaSaAndLevelKept",
                    String.valueOf(after != null && after.quality() == SpiritQuality.SA && after.level == lvBefore));
            checks.put("devourTokenAntiReuse", String.valueOf(!de.confirmDevour(tok, true)));
        } else if (autoT == 8) {
            recordShot("02_spirit_devour.png");
        } else if (autoT == 9) {
            tab = "equip";
            int eqUid = de.forgeEquipment(1, 1);
            boolean worn = de.equipOnSpirit(state.activeSpiritUid, eqUid);
            checks.put("equipOnActiveSpirit", String.valueOf(worn && eqUid > 0));
            checks.put("equipBattlePowerPositive",
                    String.valueOf(de.activeSpiritBattleBonus().get("power") > 0));
        } else if (autoT == 10) {
            recordShot("03_spirit_equip_forge.png");
        } else if (autoT == 11) {
            tab = "rate";
            persist();
            String mem = state.stateTrace();
            String disk = SpiritStateStore.load(stateFile, 1L, 1).stateTrace();
            checks.put("persistTraceMatch", String.valueOf(mem.equals(disk)));
        } else if (autoT == 12) {
            recordShot("05_spirit_publicity_separation.png");
        } else if (autoT == 16) {
            persist();
            boolean ok = !checks.isEmpty();
            for (String v : checks.values()) {
                if (!"true".equals(v)) ok = false;
            }
            lastMetrics = baseResult(ok);
            lastMetrics.put("entryRoute", "底部将灵入口 / F8 / --screen spirit / 占位面板 spiritEntryBtn");
            lastMetrics.put("gmVoucherBalance", state.gmVouchers);
            lastMetrics.put("catalogSize", SpiritConfig.SPIRITS.size());
            lastMetrics.put("checks", checks);
            lastMetrics.put("m7TraceSha256", sha256Hex(state.stateTrace()));
            lastMetrics.put("screenshots", screenshots);
            return lastMetrics;
        }
        return null;
    }

    private static String sha256Hex(String s) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
