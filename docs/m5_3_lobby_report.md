# M5-3 商城/兑换/模拟充值/PVE 与图鉴验收报告（含实机 6.5.1 基准对齐）

> 验收日期：2026-12-29。红线遵守：未做 B1-3b / B2 加将，未下载全量资源、未解 PK 容器、未接真实支付、未引入社区/第三方素材包；代码与文件零账号密码/token。官方公告口径严格区分 `x.sanguosha.com`（一将成名）与 `sanguosha.com`（三国杀 OL）。

## 1. 实机 6.5.1 基准对齐结果（A 部分，只更新文档与登记）
- **附件读取**：解压 `线上实机采集_6.5.1.zip`（含 97 条公告 JSON、8 张实机截图、报告 md）并提取 docx 正文；归档已复制到 `docs/realtime_6_5_1/`（`announcements/`、`screenshots/`、`source_report.md`）。
- **复登交叉验证**（凭据仅用内存环境变量传入、临时脚本用后删除，未落盘凭据/storage_state/cookie/含密截图）：`https://yjcm-feihuo.sanguosha.com/` 存在 `#SGS_login-account`/`#SGS_login-password`/`#SGS_userProto`/`#SGS_login-btn` 表单，可正常登录提交；提交后跳转 `https://web.sanguosha.com/10/pc/feihuo_index.php`（标题「三国杀一将成名」、2 个 canvas 渲染）。页面内跨域 fetch 被浏览器 CORS 拦截，改用无凭据直拉 `https://yjcmgg.sanguosha.com/api/list`：HTTP 200，线上当前返回 **102 条**（采集归档基准 **97 条**；按 `(label, beginTime)` 集合比实时多 7 个非版本公告条目：`企微权益中心上线`/`账户安全公告`/`2024年度战报上线`/`战绩查询2.0`/`武将限时体验`/`关注有礼`/`斗地主连胜挑战赛`），最新正式版本均为 **6.5.1**（维护日 2026-12-17）。
- **已落盘文档**：
  - `ROADMAP_NEXT.md`：更新 E 节 B2 口径与 G-1 主源（yjcmgg 主源 + x.sanguosha.com 辅），新增 §I「实机 6.5.1 数据基准对齐」；
  - `docs/p0_full_audit_report.md`：源声明与 6.5.1 基准补充共 **40 行**（仍 ≤40）；
  - 常驻校验规则本地副本：`docs/realtime_6_5_1/official_crosscheck_rules.md`；
  - 基准登记：`docs/realtime_6_5_1/README.md`（含 97 vs 102 差集、676 图鉴表、6.4.1–6.5.1 披露清单与日期差异）。
- **B2 口径修正**：对外目标客户端图鉴 **676 将**（标准26/神话再临60/一将成名78/星火燎原48/限定专属36/群英荟萃345/星河璀璨21/谋47/威15，合计精确 676）；实现清单仍按 `roadmap_pack_plan.tsv` 的 **788 cid**，不预设系列名单。口径差：**676** 是客户端图鉴分类展示身份将数；**887 cid** 是 datapack 含身份模式字段标签全集（含变体/多形态/活动残留）；**788** = 887 − 99 池，三者不得混算。
- **6.4.1–6.5.1 披露（只读不回改）**：6.5.1 武将练习/威系列攻略/庞凤衣移出赵襄池/荀勖【博洽】修复/身份天梯 12 月赛季后关闭及公会「已拥有」/金票跳转/战令荣耀商城；6.5.0 神奇黄豆年；6.4.6 界限突破形态切换；6.4.5 SP赵云 3→4/禁将/性别筛选；6.4.4 宣公主 3→4 与【齐眉】/信号标记；6.4.3 神张角与崔烈 3→4（另载神张辽 4→5）；6.4.2 神许褚【争擎】【壮魄】；6.4.1 五品质/公会重置/先享购/乐大乔 4/4（begin 07-29 vs 正文维护 07-30 已注明）；6.4.0 神关羽 5/5、神刘备 6/6。已验收批次官方差异只读披露不回改、旧 traceHash 未破坏。

## 2. M5-3 覆盖范围与离线规则落地
- **UI 与入口**：新增 `LobbyOpsHubPage.java`（`pageId=ops`），视觉对齐实机 6.5.1 黄褐金棕面板（WOOD/BRONZE）+ 左侧分类竖列 + 中央卡片横排；入口 `F7`（延续 F1–F6）或 `--screen ops`，统一 `openM2("ops")`。大厅初始画面零像素变化；M6 四层包与设置页「扩展包」入口未动，`SettingsPage.java` 保持授权 SHA `0cb7a45e…4c2f`。
- **状态与持久化**：`core.m5` 新增 `M5ShopState`（固定种子 SplitMix64、假货币假道具、`stateTrace()` 前缀 `M5S3|`）、`M5ShopOps`、`M5PlayModesOps`、`M5ShopStateStore`（全字段落盘，重读 trace 完全一致）；数值与价格均标注**本地仿真数值**，不改 core 已验收规则语义、未新增 libGDX 依赖。

| 功能块 | 离线实现要点 | 依据/口径说明 |
| --- | --- | --- |
| 商城五子类 | 钜惠商城、积惠特卖、限时/道具秒杀（日限购与跨日重置恢复）、庆典商城（黄豆积分兑换）；传世宝玉先享购 3 期支付、元宝补齐交付且**不计入活动消费计数** | 6.4.1「传世宝玉先享购/元宝补齐不计活动消费」、6.5.0「庆典商城」 |
| 模拟充值 | `mockRecharge(1/2/3)` 纯离线档位 → 假元宝/假绑元入账并记录本地假充值金额，无网络与支付接口 | 纯本地假支付 |
| 战令与月卡 | 战令经验升级（100 exp/级）、等级奖励防重、黄豆年战令升级兑换券与 `BP_EXCHANGE_LIST` 武将兑换清单防重；假月卡开通 30 日、每日领元宝（当日防重）与 `MONTH_EXCHANGE_LIST` 兑换清单；荣耀商城耗荣耀积分兑换 | 6.5.0「黄豆有礼/战令任务」、6.5.1「战令界面新增荣耀商城入口，可使用荣耀积分」 |
| PVE 铜雀夺袍 | 30 级解锁、每日 2 次奖励次数、无需道具；胜利且有剩余次数扣 1 发奖、失败不扣次数、次数耗尽胜利不发额外奖、跨日重置为 2 | 用户给定 12/18 规则 + 本地公告归档 `label=6.1.4版本`「三、铜雀夺袍活动返场（PVE）」佐证玩法存在；奖励数为本地仿真 |
| 武将练习 | 7 级解锁；单人 vs 3 AI 4 人 2v2，4 将全局不重复；15/30/60s（默认 15s）且**设置仅下局生效**；首轮无限换手牌不耗手气卡；随时退出无惩罚；结算数据隔离（胜率/段位/任务/货币/道具不变） | 6.5.1 公告「武将练习」原文逐条实现 |
| 图鉴与收藏册 | 五品质（普通/稀有/史诗/传说/限定）、性别/神势力/标签/列传筛选、威系列攻略筛选、界限突破形态按将切换 | 6.4.1 五品质、6.4.5 性别/神势力筛选、6.4.4 标签、6.5.1 威攻略、6.4.6 形态切换 |
| 公会与包裹 | 公会界面重置仿真；公会商店已拥有商品角标严格返回 `"已拥有"`；包裹金票跳转目标返回 `yuXiExchange`（玉玺兑换界面） | 6.5.1 公告三.7「公会商店已拥有标识」与三.8「包裹金票新增跳转按钮」 |

## 3. 单测清单（新增 26 项，均在 `M53ShopTest.java`；总测试数 683 + 26 = **709**）
| 分组 | 单测方法（按文件顺序 26 个） |
| --- | --- |
| 1–9 | shopMallAndSpecialSaleBuy、flashSaleDailyLimitAndReset、installmentFirstEnjoyPayAndBailout、celebrationMallExchangeWithDouPoints、mockRechargeFakeOnlyIncreasesYuanbao、battlePassExpLevelUpAndRewardAntiRepeat、battlePassBeansYearExchangeListAndHeroExchange、monthCardActivateDailyClaimAntiRepeat、monthCardAndGloryExchangeList |
| 10–19 | pveUnlockRequiresLevel30、pveWinConsumesRewardCountTwoPerDayAndLoseFree、pveDailyResetRestoresTwoChances、practiceRequiresLevel7Unlock、practiceFourGeneralsGlobalNoDuplicate、practiceSettingsOnlyApplyNextRound、practiceRoundTimeOptions15_30_60、practiceFirstRoundInfiniteHandSwapNoCardCost、practiceExitAnytimeNoPenalty、practiceDataIsolationFromRecordAndRewards |
| 20–26 | guideFiveQualitiesFilter、guideGenderCountryTagBiographyFilters、guideWeiStrategyAvailability、jieFormTogglePerGeneral、guildResetAndShopOwnedBadge、bagGoldTicketJumpToExchange、m5ShopStateSaveLoadTraceAndSeedDeterminism |

- 覆盖断言要点：商城/秒杀日限购与跨日重置、先享购分期与元宝补齐不计活动消费、假充值入账、战令升级与防重、黄豆战令与月卡兑换清单、荣耀积分兑换、PVE 30 级与胜利扣 2 次、练习 7 级/4 将不重/仅下局生效/15·30·60s/首轮无限换手不耗卡/随时退出无惩罚/隔离快照不变、五品质与性别神势力标签列传攻略筛选、界限形态切换、公会重置与 `"已拥有"` 角标、金票跳转、全状态同种子与落盘重读 stateTrace 一致。旧 683 断言零改动，新增 **26** 个 @Test 实测全绿（683→709）。

## 4. 按需资源清单（不全量拉 47,512、不解容器）
- 本次按需拉取 `res/assets/runtime/window/bp/`（11 条全部）与 `res/assets/window/` 下 shop/guildShop 命名子集 12 条，共 **23 条，23/23 落地且 CRC32 全部通过**（0 未落地），落盘 `assets/m5/...` 并留档 `work/m5_3_on_demand_assets.json`（含 12 个 shop 小条目清单：`SF_jiemian_eff_xinzhouka.png/.sk`、`generalElfShop.atlas`、`guildShop.atlas/.png/.webp`、`mysteryShop.atlas/.png/.webp`、`scoreShop.atlas/.png/.webp`——其中将灵商店图集为同批命名检索顺带拉取，如实列出归属，不冒称商城专用）。
- 本地已交接配置来源（无需拉取）：`data/datapack/config/app.config.sgs_cardstore.json`、`app.config.sgs_bp.json` 已在交接包内。
- 全局已交接口径（P0 同口径 key CRC 命中本地 `assets/` 实测）：**1,768**（M5-2 后 1,741 → +27，因同 CRC 跨 key 共享），对应仅引用未落地 **45,744**；安卓 entries 与未解容器分类不变，未解任何容器。四锚点未变。

## 5. P4 验收实测数值
| 项目 | 实测结果 | 结论 |
| --- | --- | --- |
| `./gradlew build test` | BUILD SUCCESSFUL；48 个 XML 汇总 **tests=709, failures=0, errors=0, skipped=0** | PASS |
| 86 池 2500 局 | `finished=2500, exception=0, mr=0, ms=0, aiIllegal=0`；批量/单局 traceHash/stateTrace 双跑 5/5 全等；5 种子单局哈希与 `PROGRESS.md` §10 原值一致 | PASS |
| 74 / 58 / 42 旧池 | 74：5/5；58：5/5；42：5/5 原值不变 | PASS |
| 大厅 B3 两轮 | `ok=true`、首帧 **645.8ms / 665.0ms**、avgFps=**60.00**、6/6 **MAD=0.000000**（≤0.5/255） | PASS |
| `--screen sk` | `ok=true`、首帧 **413.6ms**（<1s）、avgFps=**59.57**（≥55）、playFps=60.00、nonFinite=0 | PASS |
| 回归五连 | M3-3 第 26 轮反贼胜 ok=true；设置页原流程 ok=true；M5-1 活动中心 ok=true；M5-2 抽奖页 ok=true；M5-3 新页 `--screen ops` `ok=true`（practiceIsolated / guildOwnedBadge=已拥有 / pveLeft=1 / persistTraceMatch 全过、hallRegressionPass=true）。测试副作用配置已恢复 | PASS |
| 纯净/P3C/SHA/进程 | `check_core_pure.sh` PASS（core **374 class**）；core 源码 `/workspace` 字面量 0；P3C `--strict` core/m5 全部新文件与 `LobbyOpsHubPage` 强制/严重=0；白名单外受保护 SHA **10,778/10,778 OK**（`HallGame`/`DesktopLauncher` M5-3 延续授权 SHA 已登 `PROGRESS.md` §6，`SettingsPage` 未改）；四锚点未变；无残留进程 | PASS |

## 6. 与 P0 缺口映射
| P0 A3 缺口项 | 本轮处理 | 剩余事项 |
| --- | --- | --- |
| 商城 / 战令月卡 / 充值（模拟）/ PVE 入口缺口 | 离线仿真已实现（新页 `ops` 统一承载） | 真实活动排期与完整配置表按需对齐（后续批次） |
| 图鉴/收藏册已实现但大厅按钮静态入口缺口 | 保留既有 GeneralPage/CollectPage 并补 6.4.1–6.5.1 筛选/形态离线规则层 | 全量图鉴 676 将数据接入留 B2/B1-3b 后 |
| 676 图鉴将与 887/788 口径差 | 已在 ROADMAP §I 与 P0 报告登记区分 | B2 开工时按 676 目标与 788 清单逐将交叉 |

## 7. 实机截图对照表（`docs/realtime_6_5_1/screenshots/`，视觉对齐参考）
| 截图文件 | 实机画面内容 | 对应 M5-3 页面/模块与对齐点 |
| --- | --- | --- |
| 00_hall.png | 大厅：顶部货币/等级、左右活动入口、中央四大玩法入口、底部横栏 | 大厅入口保持 F5–F7 与初始零像素保护；M5-3 顶部显示等级与假元宝栏 |
| 01_officer.png | 官阶界面 | M5-3 官阶不在本轮实装范围，仅配色参考（深褐底+金边） |
| B_heroes.png | 招募纳贤：左侧武将竖列、右侧立绘与单抽/十连按钮 | M5-2 `LotteryHallPage` 已做纳贤；本轮对照单/十连按钮分区与左侧竖列风格 |
| C_heroes.png | 武将详情（神许褚 5/5 争擎/壮魄） | 图鉴详情技能展示参考；神许褚 6.4.2 调整只读披露留 B1-3b |
| D_hero_list.png | 武将图鉴列表：左侧 9 分类、上部筛选（已拥有/未拥有等）、卡面网格与神势力侧标 | `LobbyOpsHubPage` 图鉴页签：左侧分类 + 品质筛选行 + 卡片横排 + 界限「界」字标识 |
| D_sidebar_scroll1_crop.png / D_sidebar_scroll2_crop.png | 图鉴左侧分类栏滚动两屏（含全部 9 类） | 676 将分类计数权威出处；后续图鉴接全量时按此 9 类枚举 |
| yjcm_signin.png | 福利签到（黄豆年签到：15 日格子 + 累计签到条 + 金色按钮） | M5-1 签到页与本轮战令/黄豆积分展示参照其金棕卡牌与进度条布局 |

## 8. 2026 官方对齐表
| 项 | 官方来源（主源 `yjcmgg.sanguosha.com/api/list` + 链接） | 本地实现位置 | 结论与差异 |
| --- | --- | --- | --- |
| 武将练习 7级/3AI 4人2v2/15·30·60s/首轮换牌/隔离 | 主源 `label=6.5.1`（维护 2026-12-17；内嵌图 `xoss.sanguosha.com`）；辅源 x.sanguosha.com | `M5PlayModesOps` 练习方法组 | 规则逐条对齐，设置仅下局生效按原文实现；不产奖励 |
| 五品质/先享购/公会重置 | 主源 `label=6.4.1`（begin 2026-07-29 / 正文维护 **2026-07-30**） | `M5ShopOps` 先享购 + `M5PlayModesOps` 五品质/公会 | 结构对齐；价格与奖励数值为本地仿真并已标注 |
| 形态切换/性别与神势力筛选/神攻略 | 主源 `label=6.4.6`（2026-11-12）、`label=6.4.5`（2026-10-29）、`label=6.5.1` | `M5PlayModesOps` 筛选与 `toggleJieForm` | 筛选维度对齐；图鉴样本为离线测试集，未冒充全量 676 数据 |
| 公会已拥有/金票跳转/战令荣耀商城 | 主源 `label=6.5.1` 三.7/三.8/三.9 | `M5PlayModesOps` 徽标/跳转、`M5ShopOps.exchangeGlory` | 文案 `"已拥有"` 精确对齐，跳转目标本地路由标识 |
| 已验收武将差异不回改与站别隔离 | 主源 `label=6.4.5` SP赵云3→4、`6.4.4` 宣公主3→4、`6.4.1` 乐大乔4/4；辅源 `https://x.sanguosha.com/news/20260629_2301_5217.html` | `core/sgs/**` 未改动 | 只读披露不回改，旧 traceHash 5 池全保；`x.sanguosha.com` 与 `sanguosha.com` 严格分离 |
