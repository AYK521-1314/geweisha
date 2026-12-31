# M8 GM 代金券现金式经济闭环验收报告

- 验收日期：2026-12-29。正式规格：`docs/m8_gm_voucher_spec.md`（由上传 docx 终版归档，同批 txt 指令逐条合并执行）。
- 快照：开工 `handover_dist_m25/handover_m8_start_20261229.zip`（SHA-256 `d45cbbcfa5069f2d47c3076095fb19927a2eead57e9568ae55756fc2e3d02225`）；完成快照 `handover_m8_done_20261229.zip`（在最终代码与文档定稿后生成，SHA 见同目录 `.sha256`）。
- 总结果：`./gradlew build test` **BUILD SUCCESSFUL**，**tests=840, failures=0, errors=0, skipped=0**（57 XML；新增 **38** ≥25，旧 802 断言零改动且全部旧测试文件 SHA 与开工前一致）。未做 B2 加将、未改 M7 规则语义与 99 池。

## 1. 核心实现与「M7 基线不动」兼容方案
- **独立纯 Java 钱包包 `core.m8`**：`VoucherState`（现金式余额，初始 0，无面额/券包/满减字段）、`VoucherEconomy`（首邮/消费/四类产券/上限/跨日状态机）、`VoucherLedgerEntry`（逐笔收支流水）、`VoucherStateStore`（UTF-8 URL 编码落盘，重读 `stateTrace()` 逐字一致）。全部使用 SplitMix64，所有可持久字段入 `VoucherState.stateTrace()`（含字面量 `mailClaimed=true`）。
- **首邮与产券配置分离**：`VoucherMailConfig`（标题「GM 启航礼」、10,000 与 9 类道具）独立于 `VoucherIncomeConfig`（概率、加成、任务、PVE、活动奖池、日上限、消费桥接价）。所有仿真数值均标「本地仿真数值」。
- **M7 兼容边界**：旧 802 测试直接断言 `SpiritState.gmVouchers` 初值与 `gmMockRecharge`，且 M7 独立 `--screen spirit --auto` 固定序列决定 `m7TraceSha256`。故 M7 `SpiritState/SpiritOps/SpiritStateStore/SpiritConfig` **零改动**；正常交互 UI 与 M8 验收分支完全不调用 `gmMockRecharge`（该方法仅作 M7 回归夹具保留）。
- **UI 与 7 页签结构**：`SpiritHallPage.java` 保持左侧 7 个顶级页签（第 6 个为「代金券」），内部 4 个子页签：礼包与消费 / 玩法产券任务 / **代金券收支明细** / 启航邮箱。正常流程与旧 M7 自动回放均不绘制 `gm:recharge` 按钮；`onButton("gm:recharge")` 恒拒绝并提示入口已关闭（`SpiritHallPage.java:540`），单测与实机双重验证调用前后 `stateTrace()` 逐字不变。无任何后台类/入口、无无限加券接口（反射全量扫描方法名+源码调用测试守护）、不开放充值档位发奖。
- **M7 `gmBuySpiritByVoucher` 联动**：`VoucherEconomy.buySpiritByVoucher`（`VoucherEconomy.java:248`）直接复用原 `gmBuySpiritByVoucher` 执行限购键 `gmSpirit:<baseId>`、每日限 1 与发将逻辑，仅把扣款来源改为 M8 钱包 1:1 扣减；`nextDay(SpiritOps)` 同时调用原 `ops.nextDay()` 清限购。神赵云/神吕蒙 328、曹婴 268、唤灵十连 60、转生丹特惠 88 价格体系不变，限购与跨日重置实测保持。
- **M5 1:1 消费桥接（`VoucherM5Bridge.java`）**：为不改动 M5 旧类与旧测试，桥接在原方法执行期间临时垫付等额 `yuanbao/gmVouchers` 并严格恢复原值，实际扣 M8 现金钱包（各桥接测试验证 `yuanbao/gmVouchers` 前后不变、商品/有效期/抽签/吉运结果真实生效）。商城调 `M5ShopOps.buyShopItem`（`:23`）、月卡调 `buyMonthCard`（`:44`）、战令开通与领奖（`:69`）、签到调 `LobbyOpsEngine.signIn`（`:91`）、如意签调 `drawQian`（`:99`）、夺宝调 `duoBaoDraw`（`:130`）、祈福走 200 假元宝位置调 `prayOnce`（`:156`）、连连看调 `lianlianKanRoll`（`:176`）。**从不调用 `M5ShopOps.mockRecharge`**，故不触发任何充值档位活动发奖。
- **首邮与图鉴红点/动效**：首次登录 `ensureStartupMail()` 投递未读邮件（`mailUnread=true`、页面右上与邮箱子页双未读角标）；点击领取原子入账 10,000 与道具并置 `mailClaimed=true`，UI 显示 45 帧金框领取成功动效横幅；重读/重开 `mailClaimed` 保持 `true`，永不重发。道具写入与 M7 `state.items` 同一引用 Map（与 M5 共享底层 Map 时直接可见，单测覆盖）。

## 2. 2026 官方对齐表（x.sanguosha.com 一将成名主站，日期+链接 vs 实现行号）
| 官方公告日期与链接 | 官方原文锚点（实抓核验） | 本轮实现文件:行号 | 对齐与差异说明 |
|---|---|---|---|
| 2026-12-15 发布（12-17 维护）[6.5.1 版本停服更新公告](https://x.sanguosha.com/news/20261215_8406_1321.html) | 维护后系统信件领取「稀有将印宝箱*1、银两*200」 | `VoucherMailConfig.java:13,52-53`；`VoucherEconomy.java:40-69`（`claimStartupMail`） | 道具种类与稀有将印宝箱×1、银两×200 对齐结构；10,000 代金券为本项目指定，邮件金额与数量标本地仿真数值；主源 `yjcmgg.sanguosha.com/api/list` 6.5.1 条目同步交叉一致 |
| 2026-12-25 发布（12.27–12.31 活动）[12.27–12.31 祥冬活动·迎新好礼](https://x.sanguosha.com/news/20261225_7940_0812.html) | 登录福利第1天宣毫/皮肤包、第2天灵韵*2000、会员武将招募令，第5天皮肤包*3；另有累计完成5/10局任务 | `VoucherMailConfig.java:49-51,56-57`；`VoucherIncomeConfig.java:51-52` | 皮肤包、灵韵2000、武将招募令、宝箱/丹道具族入首邮结构；首邮招募令*10、皮肤包*3、灵韵*2000 为本地仿真配置，**非官方首邮标准** |
| 2026-12-11 发布（12.15–12.18 活动）[12.15–12.18 暖冬活动](https://x.sanguosha.com/news/20261211_6343_3410.html) | 「累计完成3局/5局/10局游戏」各限完成1次；另有每日完成1局活跃结构 | `VoucherIncomeConfig.java:49-54`；`VoucherEconomy.java:134-145,225-235`（`claimTask/nextDay`） | 任务档位覆盖 1/3/5/10 局 + 用将灵 + 开图鉴；奖励改发代金券（20/30/40/50/25/15，本地仿真数值），跨日重置与当日防重对齐「每日/限次」结构 |
| 2026-08-18 发布（玩法 8月14日10:00 开启）[PVE模式——《文和乱武》限时返场公告](https://x.sanguosha.com/news/20260818_6549_3110.html) | 关卡胜利金镝：休闲12/普通30/困难45；胜利消耗奖励次数；每天将奖励次数补充至2次（大于等于2不补充也不扣除） | `VoucherIncomeConfig.java:36-38`（及 `pveDailyRewardMax=2`）；`VoucherEconomy.java:148-168,225-235`（`settlePve/nextDay`） | 12/30/45 数值锚点与每日补至2次（≥2不补扣）、仅胜利扣次完全对齐；官方奖励币种为金镝，本轮按规格改发同值代金券（本地仿真发放口径），另铜雀夺袍结构由 M5 原有 `pveRewardLeft` 联动 |

## 3. 来源分级表（官方机制 vs 自用线自造机制严格分开）
| 来源等级 | 内容与出处 | 处理口径 |
|---|---|---|
| S1：x.sanguosha.com 2026 官方公告（主站已实抓正文） | 上表 6.5.1 系统信件、祥冬登录福利、暖冬 3/5/10 局任务结构、文和乱武金镝 12/30/45 与每日 2 次奖励规则 | 仅取「结构/道具族/数值锚点」；日期、链接与实现行号逐条列于 §2；活动起止日期与公告发布日期分别注明，不混写 |
| S1-主源交叉：客户端公告 API | `https://yjcmgg.sanguosha.com/api/list`（冻结归档 97 条、实时拉取 102 条）6.5.1 条目同样含「稀有将印宝箱*1、银两*200」 | 「GM 代金券」关键词在 102 条归档公告与客户端中 **0 命中**；绝不写成「2026 一将成名官方已确认代金券机制」 |
| 本项目离线自用线自造机制（全部本地仿真数值） | 「GM 代金券」现金式钱包、首邮 1 万 + 启航礼包、对局掉率 35%/加成、任务/PVE/活动产券面值、四类日上限与总上限、收支明细 | 明确标注「本地仿真数值 / 离线自用线机制」；代码集中在 `VoucherMailConfig`/`VoucherIncomeConfig` 注释与参数表，UI 页面与概率公示分离展示 |
| 跨产品命名参考（不混用口径） | 官方产品族最近似物：一将成名「抵价券」（满减券）、三国杀 OL「赛事代金券」、移动版「单笔充值代金券」 | 仅解释命名来源；本轮**明确不实现抵价券满减/门槛**。OL/移动版道具与规则不并入一将成名；严格区分 `x.sanguosha.com` 与 `sanguosha.com`（OL/十周年） |

## 4. 首邮、产券与消费数值表（未另注者均为「本地仿真数值」）
| 模块 | 配置数值（配置项位置） | 上限/防重/跨日 |
|---|---|---|
| 首邮启动礼 | 代金券 10,000 + 武将招募令×10、皮肤包×3、灵韵×2000、稀有将印宝箱×1、银两×200、手气卡×5、换将卡×5、唤灵宝箱×10、转生丹×1（`VoucherMailConfig.java:13,47-58`） | 每份存档仅一次；`mailClaimed` 与 `mailDelivered` 入存档/trace；不计入玩法日产出上限 |
| 对局掉落 | 身份/2v2/欢乐成双胜利：35%（3500bps）概率掉基础 8~15 + 胜方 2 + 当日首胜 5（`VoucherIncomeConfig.java:24-29`）；失败不触发掉落；非法模式返回 -1 不计局数 | 渠道日上限 150（本地仿真）；每局胜负与掉落结果写入 `matchRecords` 入 trace |
| 每日任务 | 1局+20、3局+30、5局+40、10局+50、使用将灵+25、打开图鉴+15（合计 180，`VoucherIncomeConfig.java:49-54`） | 任务日渠道上限 300；`claimedTasks` 当日防重，跨日清空并重置进度 |
| PVE 产出 | 休闲 12 / 普通 30 / 困难 45（官方金镝锚点数值，代金券发放为本地仿真）；每日奖励次数 2，胜利消耗 1 次，失败不扣不发 | PVE 日渠道上限 120；日上限耗尽未发券时不吞奖励次数；跨日 `max(剩余,2)` 补充（≥2 不补扣） |
| 活动与签到 | 签到 20（日限1）、战令 30（日限2）、月卡 30（日限1）、运营活动池 25（日限3）；另有周期一次性奖励接口（`VoucherIncomeConfig.java:57-60`） | 活动日渠道上限 200；M5 签到/战令/月卡原防重桥接已测；周期一次奖励跨日不重发、换期 `rolloverActivityPeriod` 重置 |
| 全局防护 | 全局玩法日产出总上限 **600**（不含首邮）；单渠道上限对局150/任务300/PVE120/活动200（本地仿真数值，`VoucherIncomeConfig.java:31-34`） | 部分截断只发剩余额度（单测验证精确余数）；余额归零后仅靠玩法四渠道重新积累闭环（单测+E2E 覆盖） |
| 1:1 消费去向 | 将灵直购：神赵云/神吕蒙 328、曹婴 268、自定义价任意值（328/268/60/88/200/1000 均测）；唤灵十连包 60、转生丹特惠包 88（沿用 M7 `SpiritConfig.gmShopOffers`）；商城商品按 M5 原假元宝价（如 300/800/180/99/50）；如意签购签 100、夺宝 50/500、祈福 200、连连看 60、月卡 300、战令开通 128（除 M5/M7 原价外均本地仿真配置） | `spend`（`VoucherEconomy.java:73`）仅要求 `amount>0` 且余额充足，扣多少是多少、无面额与最低消费限制；四去向类别「商城/抽奖/战令月卡/将灵直购」逐笔入账 |

## 5. 单测清单（新增 38 项全绿，旧 802 项断言零改动）
- **P1 框架 12 项（`VoucherP1FrameworkTest`）**：`cashWalletDeductsArbitraryAmountsWithoutDenominationOrMinimumThreshold`、`balanceExhaustedThenReplenishedOnlyByGameplayLoop`、`m7GmBuySpiritByVoucherLinkagePriceDailyLimitAndCrossDayReset`、`firstLoginDeliversUnreadMailAndClaimCredits10000AndItemsOnce`、`pveRewards12_30_45AndDailyTwoChancesVictoryConsumesLossFree`、`dailyTasksProgressAntiRepeatAndCrossDayReset`、`matchChannelCapAndGlobalDailyCapPreventFarmingAndResetNextDay`、`matchDropModesBonusFirstWinLossAndInvalidModeDeterministic`、`mailAndIncomeConfigsAreSeparateAndConfigDriven`、`mailClaimedSurvivesStoreRoundTripAndNeverReissuesOnReload`、`activityDailyLimitPeriodOnceAntiRepeatAndCrossDayRules`、`fiveIncomeSourcesAndFourExpenseTargetsAppearInLedgerAndDeterministic`。
- **P2/P3 子模块 24 项（`VoucherModulesTest`）**：`mallBridgeDeductsExactYuanbaoPriceKeepsLimitAndGoods`、`mallBridgeRejectsWhenWalletInsufficientWithoutPartialMutation`、`monthCardBuyAndDailyVoucherUsesM5RulesAndLimits`、`battlePassUnlockAndRewardPoolAntiRepeatAndDailyCap`、`m5SignInBridgeRespectsSignAntiRepeatAndCrossDay`、`ruyiQianBridgeDeductsExactPriceAndRestoresTicketInventory`、`ruyiQianBridgeRejectsClosedOrUnknownTubeWithoutCharging`、`duoBaoBridgeSingleAndTenPayExactAndCouponCountUnchanged`、`prayBridgeUsesYuanbaoPositionWithoutConsumingActivityTicket`、`lianlianKanBridgeCharges60AndReturnsConfiguredOutcome`、`gmOfferBridgePricePoints328_268_60_88DeductExact`、`gmOfferBridgeDailyLimitAndInsufficientBalanceReject`、`directSpiritBuySupportsSpecifiedAndCustomExactPrices`、`legacyCurrenciesUnchangedAcrossBridgeSuccessAndFailure`、`stateTraceCoversAllBridgeFlowsAndStoreRoundTripExact`、`ledgerIsChronologicalAndRunningBalancesChainExactly`、`globalDailyTotalCapBoundsCombinedFourChannels`、`channelCapTruncatesPartialRewardAtExactRemainder`、`crossDayPreservesWalletMailItemsLedgerAndPeriodClaims`、`noUnlimitedTopUpOrRechargeTierApiExposedInM8Classes`、`splitMix64RngStatePersistsAndContinuesIdenticalSequence`、`sharedInventoryMapVisibleDirectlyInM5LotteryAndM7Spirit`、`pveChannelCapDoesNotBurnRewardChancesWhenCapExhausted`、`matchRecordsEveryGameIncludingLossPersistAcrossReload`。
- **基线守护 2 项（`VoucherBaselineGuardTest`）**：`pool99FiveSeedSingleGameHashesMatchProgressSec11AndReproduce`、`oldPools86_74_58_42HashesRemainUnchanged`。

## 6. 按需资源清单、三分类与 cid 映射缺口
- **本轮按需拉取**：M8 钱包/邮件/收支明细界面全部复用已落地字体 `work/m2_data/NotoSansCJKsc-Regular.otf` 与程序绘制控件，**新增下载 0 条**（未全量拉取 47,512、未解 PK/.pb/game.zip）。留档 `work/m8_on_demand_assets.json`（含 P0 A3 相关可用前缀子集计数：活动 `runtime/window/activity/` 996 条、祈福 `runtime/window/pray/` 73 条、`animate/generalElf/` 14 条，均本地已交接部分直接复用）。
- **资源三分类（P0 原公式 `int(hex,16)` 归一化 8 位 CRC 实测复算，与 M7 完全一致）**：①已交接 **1,776 / 47,512**（本轮净增 0）；②仅引用未落地 **45,736**；③在未解容器内：安卓 `data/entries.tsv` 冻结基准 **14,522** 条、当前索引实测 **15,694** 行（多 1,172 行只读披露），自定义 PK/.pb/game.zip 容器保持未解。
- **cid→立绘→SpellId 缺口（沿用 P0 2,760 将全表口径，只读未变）**：无立绘路径 **1,012** cid、有立绘路径未落地 **1,748** cid、立绘落地而 SpellId 未接入 **0**。资源未落地是 CDN 按需缓存状态，不等于规则数据缺失；本轮未将规则数据全量误判为资源齐全，也未反向误判。
- **三方交叉与资源缺口常驻规则复核**：本轮不加武将，99 池与 676/788/887 口径未改；仍按 datapack 全表 + 2026 主源公告 + 客户端 Lua/skills.tsv 三方交叉原则保留，已验收批次官方差异仅只读披露不回改。

## 7. P4 验收实测数值与新哈希基线
- **自对局 2500 局与 5 池哈希**：99 池 + 160 军争牌堆 5 种子×500 = **2500 局**：`finished=2500, exception=0, mr=0, ms=0, aiIllegal=0`；批量 `traceHashes/stateTraces` 双跑 **5/5 全等**、单局 `runGame` 双跑 **5/5 全等**，且 5 个单局 `traceHash` 与 `PROGRESS.md` §11 原值（`69d567ab…/e041695c…/ae47879d…/466c1d27…/a6be77e9…`）**5/5 完全一致**。旧池 **86 / 74 / 58 / 42 各 5/5 原值不变**（42 池同时批量双跑 5/5 全等）。
- **M8 / M7 独立离线 trace 哈希基线**：
  - M8 `--screen spirit --m2-arg m8 --auto <dir>` 两次独立运行均 `ok=true`（10/10 业务 checks 全 true，覆盖首邮未读/领取/防重、充值入口关闭零 trace 变化、328/268/60/88 扣款、四类消费、余额归零玩法复产、日限购跨日重置与落盘重读）；`m8_state.stateTrace()` SHA-256 两跑均为 **`232dba525445d56d5ff2948bab5206cd587aab6222d9253e2288ea3b5db01f5b`**（`mailClaimed=true`、终态余额 77、流水 26 笔，重读 `stateTrace` 完全一致），已登 `PROGRESS.md` §13 作为后续回归基线。
  - M7 纯 `--screen spirit --auto` 独立两次运行 `m7TraceSha256` 均为 **`187ebc8745905b51827e3131d246c42d61ec5004bf6d7394934c84eda5b2e5aa`**，与 `PROGRESS.md` §12 原值逐字一致。
- **首帧 / FPS / MAD 实测**：M8 spirit 两轮进程启动首帧 **805 / 791 ms**（<1s）、页面稳态 avgFps **69.52 / 69.93**（≥55）；M7 spirit 两轮首帧 **813 / 845 ms**、avgFps **73.01 / 75.76**（为压首帧，spirit 页改用按需精简字符集 `M2Fonts(ws,true)`，其余 M2 页仍用原完整字符集）。大厅 B3 两轮 `ok=true`、首帧 **686.6 / 708.8 ms**、avgFps **60.00**、p99 **16.71ms**，对比 `docs/shots/hall` 3 张基线两轮共 **6/6 MAD=0.000000**（≤0.5/255），初始大厅画面零像素变化。sk 屏首帧 **430.8ms**、avgFps **59.63**、playFps **60.00**、nonFinite=0。
  - 口径说明：M2 页 `avgFps` 为 `drawPage` 相邻帧间隔剔除自动 PNG 截图回读造成的 >40ms 停顿后的稳态实测值（`SpiritHallPage.measuredDrawFps`）；sk 为引擎 `PerfProbe` 原口径。
- **其他回归一局**：M3-3（`--seed 20261240 --generals 16 --viewer-seat 2`）`ok=true`、第 **26** 轮反贼方胜利；`settings`（fpsSwitch 3、verifiedWrites 32、failedWrites 0）、M5-1 `activity`、M5-2 `lottery`、M5-3 `ops` 全部 `ok=true` 且 `hallRegressionPass=true`（测试写动的 `src/config/demo.properties` 与 `user_settings.properties` 已按 M8 开工快照字节级还原核验）。
- **纯度 / P3C / SHA / 锚点 / 进程**：`check_core_pure.sh` **PASS（core 452 class，M7 为 443，净增 9 个 class）无 libGDX 引用**，`core` 字节码 grep `/workspace` **0 命中**。P3C `--strict`：`core.m8` 7 个主类+3 个测试类、`SpiritHallPage.java`、`M2Fonts.java` 强制/严重均 **0**（`M2Fonts` 顺带把原有 2 处超长拆行、2 处 `System.out` 改 `Gdx.app.log` 清零；`SpiritHallPage` 仅余 3 条推荐级方法行数提示）。
- **受保护 SHA 白名单**：未改 `protected_sha` 文件本身。全量 `sha256sum -c` 中 **10,776/10,776 个白名单外文件 OK**，不符恰为已登 `PROGRESS.md` §6 的 6 个授权文件：`HallGame.java`=`e974927c…16f6b7`、`M2Fonts.java`=`44e84b52…d3904`（本轮 M8 新增/更新授权）与未再变动的 `MatchSetupView`=`4a8671c4…f47b1`、`PlaceholderPanel`=`f87482fb…0f31`、`DesktopLauncher`=`d36c171f…60de8`、`SettingsPage`=`0cb7a45e…4c2f`。`SettingsPage.java` 现行授权 SHA **未动**。
- **四锚点与凭据/残留进程**：`data/sk_b1.json`=`92176ab6…fbcc`、`sk_heads.tsv`=`e1c75778…571`、`skills.tsv`=`39f2441a…e8a5`、`version.json`=`f5042458…bfd` 全未变。全仓 grep 账号/密码凭据在 M8 代码文档中 **0 命中**；验收结束 `ps` 检查 **无残留 java / Xvfb / Gradle 进程**。
- **截图归档（`docs/shots/m8/`）**：`01_m8_mail_unread.png`（未读角标）、`02_m8_mail_claim_anim.png`（领取动效与 1 万到账）、`06_m8_shop_consumption.png` / `07_m8_shop_after_buy.png`（五档价格/限购与无加券按钮）、`03_m8_zero_balance_earn_view.png`（归零后玩法页）、`04_m8_voucher_ledger.png`（五源四去向收支明细）、`hall_regression.png`。已逐张目视核验无缺字方框与布局重叠。

## 8. 已知边界与下一步（停下等确认）
- M7 旧 `gmMockRecharge` API 为维持旧 802 断言与 M7 独立 trace 原值未删，但已从所有正常 UI 与 M8 状态机隔离；若未来需连旧 API 也物理移除，须单独报批修改旧断言与 M7 trace 基线。
- 本轮不做 B2、不做任何后台与无限加券入口、不开放充值档位发奖、不接真实支付与服务端。按指令完成后停下等确认，**下一步直接做联机与时间基准 M10（Supabase + Render）**；两个免费 SSS（谋黄盖 + 神典韦）与 B2 全量扩充后置。
