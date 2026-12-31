# M5-2 抽奖与兑换离线仿真验收报告

> 验收日期：2026-12-29。范围仅 M5-2（未做 M5-3 / B1-3b / B2；不接真实支付、不连服务端、不解 PK/.pb/game.zip、不引入第三方素材）。官方活动结构仅取自 `x.sanguosha.com`（一将成名）公告，严格区分 `sanguosha.com`（三国杀 OL）。

## 1. M5-2 覆盖范围与规则落地
- **UI 与入口**：新增 `LotteryHallPage.java`（`pageId=lottery`，独立 M2 自绘页），6 个玩法页签（纳贤令 / 祈福 / 如意签 / 夺宝 / 绘卷藏卷 / 寻宝玉玺）+ 实时概率与进度展示。入口：键盘 `F6`（延续 F1–F5 快捷键序列）或 `--screen lottery`，统一 `openM2("lottery")`；不改动初始大厅像素。M6 四层包与设置页「扩展包」入口未动，`SettingsPage.java` 保持现行授权 SHA `0cb7a45e…4c2f`。
- **离线状态机与持久化**：纯 Java `core/m5` 下新增 `M52LotteryState`（含统一 `SplitMix64` PRNG 推进与 `stateTrace()`，前缀 `M5S2|` 与 M5-1 的 `M5S1|` 命名空间隔离）、`M52NaxianQianOps`（纳贤+如意签+每日限购/重置）、`M52DuoBaoPaintOps`（夺宝+绘卷藏卷阁+祈福+兑换结转）、`M52StateStore`（全字段落盘，重读 stateTrace 完全一致）。所有抽奖概率、保底阈值、奖励数值在页面与代码注释中明确标注**本地仿真数值**（不冒充官方配置）。

| 玩法 | 离线实现要点（官方结构对齐） | 对应官方公告结构证据 |
| --- | --- | --- |
| 纳贤 | 单抽/十连；多武将 `naxianProgress` 独立；满 120 可领奖励且防重；专属纳贤令优先抵扣且计入该武将进度；每日前两次元宝折扣 200/500（跨日恢复），第 3 次起仿真标准价 600 | 12/19 与 12/27 公告「纳贤活动」：专属令计入进度、前两次 200/500 折扣、累计满档领奖 |
| 如意签 | 金瑶签/如意签/凡木签三筒各自签材与无放回签池；金瑶初始 100 签=`1 大奖+5 大吉+25 中吉+69 小吉`（大吉 2000 / 中吉 1500 / 小吉 1000 如意莲）；未中移出该签、中大奖后该筒关闭拒抽；`tubeProbabilities()` 实时公示 | 12/19 公告「如意签」：三签筒、1 大奖+普通签、按大吉/中吉/小吉发如意莲、未中移签、中奖关筒、附签数表 |
| 夺宝 | 券*5 单抽 / 券*50 十连（券不足整次拒绝）；每抽 +1 吉运，吉运达 100 后下一次必得吉运道具且吉运清零；各转盘 `wheelJiyun`/`wheelDraws` 独立；累计 40/80/160/240 返场奖励独立防重 | 12/27 公告「夺宝转盘」：券*5/*50、吉运 100 后下一次必得、不同转盘进度吉运独立、40/80/160/240 累抽档位 |
| 群英绘卷（藏卷阁） | 宣毫*1 / *10 抽皮肤或碎片；皮肤先存 `hiddenSkins`（藏卷阁），手动领取后才入 `ownedSkins`；累计抽取达 20/50/100（本地仿真档位）给传说皮肤盒防重；`endPaintActivity()` 活动结束累计次数清零而保留已收录皮肤 | 12/27 公告「群英绘卷」：宣毫*1/*10、皮肤先存藏卷阁手动领取、累计给传说皮肤盒、活动结束累计次数重置 |
| 祈福 | 活动券*1 或元宝 200（本地仿真价），固定种子 PRNG，保底阈值 50（本地仿真），中武将入已拥有集合并防重转碎片；次数与保底入 stateTrace | 12/19 公告活动结构中的祈福/概率公示入口结构（本轮按用户要求做离线保底仿真） |
| 寻宝阁 / 传世玉玺兑换 | 假玉玺或假元宝兑换，已拥有武将拒绝重复兑换且不扣费；`carryOverNextPeriod()` 未消耗玉玺原样结转下期；每日限购纳贤令（日限 10）与跨日重置 | 12/19 传世宝玉/兑换与寻宝阁活动结构；玉玺结转与限购为本地离线规则 |

## 2. 单测清单（新增 28 项，均在 `M52LotteryTest.java`；总测试数 655 + 28 = **683**）
| 编号/分组 | 单测方法 | 覆盖断言要点 |
| --- | --- | --- |
| 1 | naxianSingleAndTenDeterministic | 单抽与十连同种子两实例结果列表与 stateTrace 全等 |
| 2 | naxianProgressIndependentAcrossGenerals | A 5 次 B 1 次，多武将进度互不污染 |
| 3 | naxianSpecialTicketPriorityAndProgress | 专属令优先扣减、通用令不扣、计入目标武将进度 |
| 4 | naxianDailyDiscount200And500AndDailyReset | 元宝单抽依次扣 200/500/仿真标准价，次日恢复 200 折扣 |
| 5 | naxianTenPreflightInsufficientNoPartialCharge | 十连预检余额不足整次拒绝、不半途扣费 |
| 6 | naxianFullProgressClaimAndAntiRepeat | 满 120 领奖一次、二次拒绝且玉玺不增 |
| 7 | qianThreeTubesIndependentAndUseOwnMaterial | 三筒各自扣签材、池独立 |
| 8 | qianNonGrandRemovesTicketAndGivesRuyiLian | 未中大奖移出 1 支（剩 99）且按档位发如意莲 |
| 9 | qianGrandPrizeClosesTube | 抽中大奖后筒关闭，再抽返回 CLOSED 且不扣签材 |
| 10 | qianProbabilityDisclosureValid | 四档概率公示之和 = 1.0 且大奖概率实时计算 |
| 11 | duoBaoCostFiveSingleFiftyTenAndInsufficient | 单抽扣 5、十连扣 50 券，券 4 张拒绝且不扣成负数 |
| 12 | duoBaoJiyun100GuaranteeNextDraw | 100 抽后吉运=100 无道具，第 101 抽必得吉运道具且吉运归 0 |
| 13 | duoBaoMultiWheelProgressIndependent | 转盘 A 40 次与转盘 B 1 次，抽数与吉运完全独立 |
| 14 | duoBaoMilestones40_80_160_240AndAntiRepeat | 160 次可领 40/80/160 三档并防重，240 未达不可领 |
| 15 | paintDrawConsumesXuanHaoOneAndTen | 宣毫*1/*10 精确扣费，不足拒绝 |
| 16 | paintSkinGoesToHiddenNotOwnedUntilClaim | 皮肤入藏卷阁，手动领取后入正式收录并移除待领项 |
| 17 | paintHiddenNotRecordedUntilManualClaimStrict | 严格断言未手动领取前不在收录集、重复领取拒绝 |
| 18 | paintAccumulatedLegendBoxAndAntiRepeat | 累计 20 次给传说盒且不重复给 |
| 19 | paintActivityEndResetsAccumulatedCount | 活动结束累计次数清零、已收录皮肤保留、新周期可重领 |
| 20 | exchangeRejectsOwnedGeneral | 已拥有武将玉玺/元宝兑换均拒绝且余额不变 |
| 21 | treasurePavilionAndYuXiExchangeSuccess | 玉玺/寻宝元宝正常兑换与防重扣费精确 |
| 22 | yuXiCarryOverToNextPeriodUnspent | 跨期结转后玉玺分文不少，累计绘卷清零 |
| 23 | dailyLimitBoughtAndNextDayReset | 每日限购 10 次后拒买，次日恢复额度 |
| 24 | prayPityGuaranteeAndOwnedTracking | 祈福 50 次内保底触发武将且写入 stateTrace |
| 25 | sameSeedMixedSequenceTraceIdentical | 跨纳贤/签/夺宝/绘卷/祈福混合操作同种子 stateTrace 全等 |
| 26 | m52StateSaveLoadTraceIdentical | 全玩法混合后落盘重读 stateTrace、道具表、待领列表一致 |
| 27 | probabilityDisclosureNumbersAndGoldTubeInitial100 | 金瑶初始 100 签 1/5/25/69 与折扣常数 200/500 核对 |
| 28 | independentFromM51StateNamespace | `M5S1|` 与 `M5S2|` 状态命名空间独立互不干扰 |

- 旧断言零改动：M5-1 及更早 655 项测试断言零改动（受保护旧测试文件 SHA 全过），新增 28 项全绿（≥20）。

## 3. 按需资源清单（仅指定前缀，不全量拉 47,512）
| 前缀（P0 A3） | version.json 该前缀总数 | 本次落地 | 未落地（失败） | CRC32 结果 |
| --- | --- | --- | --- | --- |
| `res/assets/runtime/window/activity/newNaHsien/` | 219 | 219 | 0 | 全部通过 |
| `res/assets/runtime/window/activity/draw/` | 13 | 13 | 0 | 全部通过 |
| `res/assets/runtime/window/pray/` | 73 | 73 | 0 | 全部通过 |
| **合计** | **305** | **305（100%）** | **0** | **305/305 全过** |

- 落盘目录 `assets/m5/res/assets/...`（与原包文件目录隔离），逐文件 key/期望 CRC/实际 CRC/字节数留档 `work/m5_2_on_demand_assets.json`。其中与原交接包文件 CRC 重叠 **11** 条（P0 已落地项，如 pray 前缀中原已落地的 11 张图），原包外新增内容 **294** 条。
- **全局已交接口径**（与 P0 完全同口径：按 `version.json` 47,512 个 key 的 CRC 匹配当前 `assets/` 下本地文件集合实测）：P0 基线 1,320 → M5-1 后 1,341 → 本轮实测 **1,741**，对应「仅引用未落地」为 **45,771**（因不同 key 可共享同一图片 CRC，落地子集会同时覆盖部分同 CRC 其它 key，故增量 400 而非简单相加）。安卓 `entries.tsv` 三分类与未解 PK/.pb 容器数未变，未解任何容器。
- M6 兼容与四锚点：新增页为独立 M2 页面（未改 UiThemePack 默认清单），M6 四层包与设置页「扩展包」入口未动；四锚点 SHA 全未变。

## 4. P4 验收实测结果
| 项目 | 具体数值 / 结果 | 结论 |
| --- | --- | --- |
| `./gradlew build test` | BUILD SUCCESSFUL；47 个 XML 汇总 **tests=683, failures=0, errors=0, skipped=0** | PASS |
| 86 池 + 160 军争牌堆 2500 局 | `finished=2500, exception=0, mr=0, ms=0, aiIllegal=0`；批量/单局 traceHash/stateTrace 双跑 5/5 全等；5 种子单局哈希与 `PROGRESS.md` §10 原值 5/5 一致 | PASS |
| 74 / 58 / 42 旧池 | 74：5/5；58：5/5；42：5/5 原值不变 | PASS |
| 大厅 B3 两轮 | `ok=true`、首帧 682.1ms / 673.2ms、`avgFps=60.00`；6/6 截图 MAD=**0.000000**（≤0.5/255） | PASS |
| `--screen sk` | `ok=true`，`firstFrameMs=388.8`（<1000ms）、`avgFps=59.61`（≥55）、`playFps=60.00`、`nonFinite=0` | PASS |
| M3-3 对局入口 | `--seed 20261240 --generals 16 --viewer-seat 2`：ok=true、第 26 轮反贼方胜利 | PASS |
| 设置页原流程 | `--screen settings`：ok=true、hallRegressionPass=true、verifiedWrites=32、failedWrites=0（测试改动配置已恢复） | PASS |
| M5-1 活动中心回归 | `--screen activity`：ok=true、lobbyActivityEntryJumpE2E=true、hallRegressionPass=true、签到/防重/累计/公告/persistTraceMatch 全 true | PASS |
| M5-2 新页实机验收 | `--screen lottery`：`ok=true`、`hallRegressionPass=true`；`naxianActualCount=12`（单抽+十连+专属令）符合预期、藏卷领取转移 true、重复兑换拒绝 true、玉玺结转 true、落盘重读 trace 一致 true、双转盘独立 true | PASS |
| 纯净 / P3C / 受保护 SHA | `check_core_pure.sh` PASS（core **368 class**）；core `/workspace` 字面量 0；P3C `--strict` 全部新增 Java 文件强制/严重=0；`protected_sha` 白名单外 **10,778/10,778 OK**（累计授权 4 个文件 SettingsPage / HallGame / PlaceholderPanel / DesktopLauncher，本轮仅更新 HallGame 与 DesktopLauncher 授权 SHA 登 `PROGRESS.md` §6） | PASS |
| 快照与残留进程 | 开工 `handover_m5_2_start_20261229.zip`、完成 `handover_m5_2_done_20261229.zip`（附 `.sha256`）；无残留 java/Xvfb/Gradle 进程 | PASS |

## 5. 与 P0 缺口映射
| P0 A3 缺口项 | M5-2 处理 | 剩余缺口 |
| --- | --- | --- |
| 祈福 / 纳贤令 / 如意签 / 夺宝（如意签桶） | 由「未实现」升级为**离线仿真已实现** | 线上真实排期配置与官方概率表按需对齐（不估算） |
| 群英绘卷 / 寻宝阁 / 传世玉玺兑换（含传世宝玉宝箱关联） | 离线仿真已实现（藏卷阁手动领取、累抽盒、兑换防重与结转） | 寻宝阁独立 Scene 页面与绘卷商城子页可后续细化 |
| 活动中心/商城/充值/战令月卡/PVE 缺口 | 本轮未触碰（活动中心 M5-1 已做） | 留 M5-3（需确认后开工） |
| cid 立绘路径/落地缺口（1,012 / 1,748） | 不变（本批只用活动 UI 图，不冒立绘） | 按 P0 资源计划继续披露与按需拉取 |

## 6. 2026 官方对齐表
| 玩法/项 | 2026 官方来源（日期 + 链接） | 本地实现位置 | 一致性说明与差异处理 |
| --- | --- | --- | --- |
| 纳贤单抽/十连、多任务独立、满档领奖、专属令、200/500 前两次折扣 | 2026-12-19 冬至 [公告](https://x.sanguosha.com/news/20261218_8832_5814.html)；2026-12-27 祥冬 [公告](https://x.sanguosha.com/news/20261225_7940_0812.html)「一、纳贤活动」 | `M52NaxianQianOps` | 结构与折扣一致；第 3 次起单价 600 与抽取概率为本地仿真数值并已标注 |
| 如意签三筒、1 大奖+普通签、大吉/中吉/小吉给如意莲、未中移签、中奖关筒 | 同上冬至 [公告](https://x.sanguosha.com/news/20261218_8832_5814.html)「三、如意签」（金瑶签1 表 100=1/5/25/69，莲 2000/1500/1000） | `M52NaxianQianOps` | 金瑶签初始结构与莲数值按公告原文；如意签/凡木签签池分布为本地仿真配置 |
| 夺宝券*5/*50、吉运 100 保底、多转盘独立、40/80/160/240 累抽 | 2026-12-27 祥冬 [公告](https://x.sanguosha.com/news/20261225_7940_0812.html)「二、夺宝转盘」 | `M52DuoBaoPaintOps` | 官方「每日前两次十连 3888 元宝」未纳入本轮默认扣费路径（避免混淆券*50 口径），已披露差异不冒充官方 |
| 群英绘卷宣毫*1/*10、藏卷阁手动领取、累计传说盒、结束次数重置 | 同上祥冬 [公告](https://x.sanguosha.com/news/20261225_7940_0812.html)「三、群英绘卷」 | `M52DuoBaoPaintOps` | 藏卷阁手动领取、次数重置、手动领取链路一致；20/50/100 档位与出皮肤概率为本地仿真 |
| 站别区分与武将规则不回改 | 仅使用 `x.sanguosha.com`（一将成名），未引用 `sanguosha.com`（三国杀 OL）武将/活动口径 | `core/sgs/**` 未改动 | 已验收官方差异只读披露不回改，86/74/58/42 池 traceHash 未变 |
