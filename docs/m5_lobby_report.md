# M5-1 大厅运营入口 + 活动中心 / 公告 / 签到登录福利验收报告

> 验收日期：2026-12-29。范围严格仅 M5-1（未做 M5-2 抽奖兑换、M5-3 商城战令充值等，未做 B1-3b/B2，未接支付、未连服务端、未解容器、未引入第三方素材）。官方入口结构仅引 `x.sanguosha.com`（一将成名），与 `sanguosha.com`（三国杀 OL）严格区分。

## 1. M5-1 覆盖范围与三态变化
| 入口 | 原三态 | 现三态 | Scene 类名（JS 行号）与落地实现 | 资源路径 / 配置来源 |
| --- | --- | --- | --- | --- |
| 大厅 startBtn | 已实现 | 已实现（未动） | `FQYZHallScene`（main.pretty.js:331927）/ `HallScene` | `data/sk_b1.json` 四锚点原值未变 |
| 活动中心入口与页 | 仅静态入口 | **已实现（离线仿真）** | `NSActivityHallScene`（253180）/ `NSActivityRoomScene`（467082）对应 `ActivityCenterPage`（`pageId=activity`） | `runtime/window/activity/`；`ActivityCenterPage` 活动中心页签 |
| 签到登录福利 | 未实现 | **已实现（离线仿真）** | `ActivityCenterPage` `signin` 页签 | 按需落地 `signin` 图标 + 本地离线奖励表 |
| 公告与已读状态 | 未实现 | **已实现（离线仿真）** | `ActivityCenterPage` `notice` 页签 | 3 条公告索引（引用官方公告 URL）+ 本地已读集合 |

- **大厅入口三通道**（初始大厅画面零像素变化，保证大厅 6/6 MAD=0.000000 不回退）：① 键盘 `F5`（与 F1 设置 / F2 图鉴 / F3 收藏 / F4 皮肤并列）；② 点击大厅既有按钮打开占位面板后，点击面板内新增的「活动中心 / 签到福利」按钮（`PlaceholderPanel.activityEntryBtn`，初始随面板隐藏）；③ 命令行 `--screen activity` 直达。三者统一调用 `HallGame.openM2("activity")`。
- **离线仿真规则**（`src/core/src/main/java/com/sgsreplica/core/m5/` 纯 Java，不改 core 已验收规则语义）：固定种子 SplitMix64 PRNG（seed 与 rngState 均落盘可恢复）、假货币（元宝/绑元/活动券）与假道具增减；同日重复签到拒绝；跨逻辑日每日重置解锁新日签到且累计登录天数保留；累计 3/7/14 天奖励独立领取且防重复；公告已读幂等；全部字段写入 `stateTrace()` 并经 `LobbyStateStore` 本地持久化，实机验收 `persistTraceMatch=true`。签到与累计奖励数值为**本地离线仿真数值（非官方线上数值，不冒充官方奖励表）**。
- **M6 兼容**：新增页面为独立 `M2Page` 子类（不污染 `UiThemePack` 默认清单），`SettingsPage.java` 本轮未修改（SHA 保持 `0cb7a45e…4c2f`），M6 四层包管理与设置页「扩展包」页签未改动；四锚点 `sk_b1.json / sk_heads.tsv / skills.tsv / version.json` SHA 未变。

## 2. 单测清单（新增 14 项，均位于 `src/core/src/test/java/com/sgsreplica/core/m5/LobbyOpsM51Test.java`；总数 655）
| 单测方法 | 覆盖点 |
| --- | --- |
| activityCenterToggleStateAndTrace | 活动中心开关切换与 stateTrace 联动 |
| entryRouteFlagSimulatedViaStateOpenAndClose | 入口打开/关闭状态切换不影响资产与签到计数 |
| sameDaySignInRejectedWithoutDoubleReward | 同日重复签到拒绝、货币/道具/天数不重复发放 |
| dailyResetUnlocksNextDayAndKeepsCumulative | 跨逻辑日重置解锁签到、累计登录天数保留、倒拨日拒绝 |
| milestoneClaimRequiresThreshold | 未达标不可领、非配置档位拒绝、达标可领 |
| milestoneAntiRepeatDoesNotDoubleCredit | 3/7 天档位领取后防重复且余额不翻倍 |
| noticeReadAndUnreadCountTracking | 公告已读幂等、未读数精确、空/非法 id 拒绝 |
| deterministicPrngReproducibleAcrossInstances | 同 seed 两实例 10 次抽取序列与 stateTrace 全等（1–3 区间） |
| prngStatePersistedExactAfterReload | 抽取 4 次落盘后重载继续抽取与原实例逐次相等 |
| saveLoadFullRoundTripPreservesAllFields | 含签到/累计/公告/PRNG 全字段落盘重读 stateTrace 完全一致 |
| missingStateFileLoadsCleanDefaults | 首次无存档按默认种子/默认日/初始假货币干净初始化 |
| stateTraceChangesOnlyWithStateTransitions | 无状态变化 trace 不变、签到改变 trace、开关往返恢复 trace |
| milestoneTiersIndependentAcrossThreeLevels | 3/7/14 三档独立领取、礼包道具入账、三档全防重 |
| multipleDaysAdvanceSingleSignPerDay | 跳日推进后单逻辑日只能签到一次 |

- 构建汇总：**655 tests，failures=0，errors=0，skipped=0**（46 个测试 XML 文件；M6 的 641 项断言零改动）。单测数 14 ≥12。

## 3. 按需拉取资源清单（不全量拉 47,512 条）
- 拉取范围：严格限定 P0 A3 前缀 `res/assets/runtime/window/activity/signin/`，共 **21 条**（来源 `https://web.sanguosha.com/10/pc/<key>?v=<crc>`，带官方 Referer）。
- 结果：**已交接 21/21（100%）**，CRC32 全部与冻结 `version.json` 一致（其中 `933040.png` 冻结值为 7 位 `e8c26aa`，按 8 位左补零口径 `0e8c26aa` 校验通过）；**仅引用未落地 0 条**；本前缀不在 PK/.pb 容器内，**未触碰任何未解 PK 容器/.pb/game.zip**。
- 落盘位置：`assets/m5/res/assets/runtime/window/activity/signin/`（16 张顶层 PNG + 5 张 `mobile/` 子目录 PNG），逐文件 key/CRC/字节数清单留档 `work/m5_1_on_demand_assets.json`。
- 全局口径更新（基于 P0 口径精确增量）：这 21 个文件与原交接包全量文件 CRC **0 重叠**（均为新增落地），故按 `version.json` key 计数的已交接由 **1,320 → 1,341**，仅引用未落地由 **46,192 → 46,171**；安卓 `entries.tsv` 三分类与 cid→立绘→SpellId 缺口（无路径 1,012 / 未落地 1,748）不因此改变（这些 PNG 为签到 UI 图标，非武将立绘，不混淆口径）。
- UI 实际消费：签到页从上述落地 PNG 加载前 7 张作为签到日图标（实机 `iconsLoaded=7`），并在页面销毁时释放纹理。

## 4. P4 验收结果
| 项目 | 实测结果 | 结论 |
| --- | --- | --- |
| `./gradlew build test` | BUILD SUCCESSFUL；XML 汇总 655 tests、failures/errors/skipped 全 0 | PASS |
| 86 池 + 160 军争牌堆 2500 局 | `finished=2500, exception=0, mr=0, ms=0, aiIllegal=0`；批量/单局 traceHash/stateTrace 双跑 5/5 全等，5 个 traceHash 与 `PROGRESS.md` §10 原值一致 | PASS |
| 74 / 58 / 42 旧池 | 各 5/5 原值不变 | PASS |
| 大厅 B3 两轮 | `ok=true`，首帧 694.1ms / 681.8ms，avgFps=60.00；6/6 MAD=**0.000000**（≤0.5/255） | PASS |
| `--screen sk` | `ok=true`，firstFrameMs=**419.7ms**（<1s）、avgFps=**59.66**（≥55）、playFps=60.00 | PASS |
| M3-3 对局入口 | `--seed 20261240 --generals 16 --viewer-seat 2`：ok=true、反贼方胜利、第 26 轮 | PASS |
| 设置页原流程 | `--screen settings`：ok=true、hallRegressionPass=true、verifiedWrites=32、failedWrites=0、fps=60（测试改动配置已恢复） | PASS |
| 新页实机与入口 E2E | `--screen activity`：`ok=true`、`lobbyActivityEntryJumpE2E=true`、`hallRegressionPass=true`；`signInSuccess / duplicateSignRejected / milestoneClaimed / milestoneDupRejected / afterNextDayUnlocked / noticeRead / persistTraceMatch` 全 true，输出完整 `stateTrace` | PASS |
| 纯净 / P3C / 受保护 SHA | `check_core_pure.sh` PASS（core **364 class** 无 libGDX）；core `/workspace` 字面量 0；新增 3 个 Java 文件/目录 P3C `--strict` 强制/严重=0（既有旧文件 `HallGame` 等保留原有 `System.out` 诊断日志，未新增 JAVA-012）；白名单外受保护 SHA **10,778/10,778 OK**，本轮授权 3 个接线文件 SHA 已登 `PROGRESS.md` §6；四锚点未变 | PASS |
| 快照与残留进程 | 开工快照 `handover_m5_1_start_20261229.zip`、完成快照 `handover_m5_1_done_20261229.zip`（均附 `.sha256`）；无残留 java/Xvfb/Gradle 进程 | PASS |

## 5. 与 P0 缺口映射
| P0 A3 缺口项 | M5-1 处理 | 剩余缺口（转后续批次） |
| --- | --- | --- |
| 活动中心仅静态入口 | 升级为离线仿真已实现（开关、页签、本地状态） | 活动日历/多活动主题配置待后续运营批次 |
| 公告 / 签到登录福利未实现 | 离线公告已读、签到、每日重置、累计奖励防重落地 | 线上真实公告全文拉取与多日运营配置（按需） |
| 祈福/纳贤/如意签/夺宝/寻宝阁/绘卷/玉玺未实现 | 本轮未触碰 | 留 M5-2（需经确认） |
| 商城/战令月卡/模拟充值/PVE 入口缺口 | 本轮未触碰 | 留 M5-3（需经确认） |
| cid 立绘未落地缺口（1,748） | 不涉及（仅用 UI 图标，未占用或误判立绘资源） | 按 P0 口径继续保留披露 |

## 6. 2026 官方对齐表
| 对齐项 | 2026 官方来源（日期 + 链接） | 本地实现位置 | 口径说明与差异处理 |
| --- | --- | --- | --- |
| 活动中心/纳贤/如意签等活动结构 | 2026-12-19 冬至 [公告](https://x.sanguosha.com/news/20261218_8832_5814.html) | `ActivityCenterPage` 页签框架 | 仅引用活动入口结构，不在本轮实装 M5-2 抽奖玩法 |
| 登录福利/群英绘卷/积惠特卖/单笔充值福利结构 | 2026-12-27 祥冬 [公告](https://x.sanguosha.com/news/20261225_7940_0812.html) | `ActivityCenterPage` 活动/公告索引 | 其中绘卷/商城/充值留 M5-2/M5-3；公告标题与链接一致，不混用 `sanguosha.com` |
| 签到与累计登录奖励数值 | 官方两篇公告未给出逐日签到固定数值表（不估算、不按百科补数） | `LobbyOpsEngine` 内置仿真表 | 明确标为本地离线假货币/假道具数值，不冒充官方；无线上配置写回 |
| 已验收武将规则与四锚点 | 沿用 P0 已验收官方对齐结论（`x.sanguosha.com` 武将详情/公告） | `src/core/src/main/java/com/sgsreplica/core/sgs/**` 未改动 | 官方差异只读披露不回改，86/74/58/42 池 traceHash 全未变 |
