# M6 四层扩展包架构 + M5 设置页扩展包入口验收报告

> 验收日期：2026-12-29；范围：M5 设置页「扩展包」入口 + M6 四层扩展包架构。未做 B1-3b/B2 加将、未做 M5 运营功能全量、未下载全量资源、未解 PK 容器、未接支付、未引入社区或第三方素材包。

## 1. P0 三张清单摘要（基准承接 `docs/p0_full_audit_report.md` / `docs/roadmap_pack_plan.tsv`，已补 1 行口径澄清）
- **扩展包与官方差集**：`character.json` 2760 将 / 95 exType 全量枚举（`dianjiang` 2749 行，`spell_desc` 4293）；身份模式字段标签 887 cid，澄清后 86 为**当前规则引擎已接入池（74+12 经典神将）**而非线上身份已实装全量；`99 池（74+25）⊂ 887`，`887 − 99 池 = 788 cid`（后续 B2 候选），99 池 − 86 池 = B1-3b 13 将/35 SpellId。2026 官方公告（x.sanguosha.com 157 篇 / 65 将 / 36 包）中 60 将命中 datapack、26 包名精确匹配、10 个官方包无 enumStr 原值；`x.sanguosha.com`（一将成名）与 `sanguosha.com`（三国杀 OL）严格分离。
- **资源三分类与映射缺口**：`version.json` 47,512 条中已交接 1,320 / 仅引用未落地 46,192；安卓 `entries.tsv` 实测 15,694 行（冻结基准 14,522，差 +1,172），PK/.pb/game.zip 容器内资源未解；全表 2,760 cid 无立绘路径 1,012、有路径未落地 1,748、立绘落地但 SpellId 未接入 0；86 已接入将子集无路径 77、路径未落地 9、已落地 0。
- **82 Scene 运营三态**：图鉴/收藏册/皮肤换装已实现（GeneralPage/CollectPage/SkinPage），活动中心/商城/大厅占位与 PVE 入口为仅静态入口（其余运营入口三态详见 P0 报告 A3 逐项表）。

## 2. 四层包架构与代码落点
- **纯 Java 管理层 `src/core/src/main/java/com/sgsreplica/core/extpack/`**（无 libGDX、无 `/workspace` 字面量）：
  - `ExtPackLayer` 定义 `RulePack / PortraitPack / AnimPack / UiThemePack` 四层独立包；
  - `ExtPackManifest` 统一清单字段：`id`、`layer`、`version`、`minClientVersion`、`enabledByDefault`、`dependencies`、`files`（path/size/SHA256）、`assetsLedger`（assetId/source/author/license/licenseUrl/attribution）；层特有字段：AnimPack `animFormat / spineVersion / skeletonRoot / attachPoints`，PortraitPack `cidList / portraitPath / genericFallback`，UiThemePack `themeId`，RulePack `rulepackConfig`；`publicLine` 预留公开线「改名+原创/逐包授权素材+重写技能文本」字段（默认空）。
  - `ExtPackValidator` 校验 id/semver/自依赖/路径穿越/SHA256 格式/台账许可证与作者/挂点缩放 >0，以及逐文件 SHA256 与字节数核对；版本范围支持精确、`^`、`>=`、`*`。
  - `ExtPackManager` 状态机：开关（启用前检查依赖、SHA256 与动画格式/版本兼容）、依赖拓扑 + 用户优先级排序（`moveUp/moveDown/setPriorityOrder`）、四层独立 `mount/unmount`、SHA 失配或加载失败自动回退（禁用 + 卸载 + `fallbackActive=true` + 失败日志，不向 UI 抛异常卡死）、按角色粒度资产回退 `resolveForCid`（覆盖 cid 的可用 AnimPack → 精确 cid 静态立绘 → 通用回退立绘 → 通用待机 `data/sk_b1.json`）与挂点等比缩放计算。
  - `AnimPackParser` 双格式解析：`laya_sk` 解析二进制 `.sk` 头（u16le 长度串 version/className/strList + aniCount + publicDataPos/publicExtDataPos 分区边界校验，与 `tools/sk_parse.py` 规则一致）；`spine_skel_atlas` 解析 `.skel` 头（hash long + varint version 串）与 `.atlas` 页/region 统计，并核对声明 `spineVersion` 与骨骼 major.minor 兼容。
  - `BuiltinExtPacks` 自用线默认四包：RulePack（character.json + skills.tsv，86 池/141 技能）、PortraitPack（官方大厅 fqyzHall.png，不伪造武将立绘映射）、AnimPack（官方 `SF_fuqin_kaishi.sk` Laya .sk，挂点 `root` 骨骼已实测在字符串表内）、UiThemePack（`hall_layout.json` + `fqyzHall.atlas`），四包文件 SHA256 钉死并默认挂载启用。
- **game 模块**：新增 `src/game/src/main/java/com/sgsreplica/game/extpack/ExtPackRuntimeBridge.java`（Spine `.skel` 走 spine-libgdx 4.0.18.1 `SkeletonBinary` 解析 `SkeletonData`，配无 GL 依赖的 `GameAttachmentLoader`；Laya 侧配 `.sk` 头校验与 `SkAnimator` `play` 首帧采样验证）。仅修改 `SettingsPage.java` 新增「扩展包」页签（开关、上下移排序、依赖启用、全量 SHA 复验、恢复默认、按角色回退预览），持久化到 `m1_hall/config/extpack_settings.properties`（未改 `M2Settings.java` 默认表）。未改 `HallScene`/`MatchTableView`/`SkinPage` 等其它 M1/M2/M3-3 UI 代码，core 已验收规则文件零改动。

## 3. 单测清单（新增 35 项，均位于 `src/core/src/test/java/com/sgsreplica/core/extpack/`；总数 641）
| 测试类 | 数量 | 覆盖点 |
| --- | --- | --- |
| ExtPackManifestAndShaTest | 12 | 内置四包清单通过、非法 id/版本/自依赖/路径/SHA 拒绝、AnimPack 字段必填、台账许可证/作者校验、JSON 往返、真实 SHA256 基准、失配与缺失识别、版本范围匹配 |
| ExtPackSwitchOrderMountTest | 10 | 真实工作区默认四层挂载、单包开关不扰其它层、依赖未启用回退、含依赖启用、依赖版本不符回退、SHA 篡改失配回退并禁止重挂、用户优先级与拓扑、循环依赖拒绝、四层独立 mount/unmount、重复注册与不存在 id 安全处理 |
| ExtPackAssetAndAnimParserTest | 13 | 真实 `.sk` 二进制头解析、截断/非 Laya 拒绝、合成 Spine 4.0.18 `.skel` 与多页 `.atlas` 解析、Laya 挂点骨骼表校验、Spine 版本兼容/不兼容、角色回退 Anim→Portrait→通用待机、SHA 失配 AnimPack 不用于该角色、genericFallback 立绘与精确覆盖优先、挂点缩放、公开线与台账预留且无第三方素材、20 次异常开关/解析不抛错不死锁、元数据返回与配置序列化 |

- 旧 606 项断言零改动（42 个旧测试文件受保护 SHA 全过），新增 35 项全部全绿。

## 4. P4 验收实测结果
| 项目 | 实测结果 | 标准 | 结论 |
| --- | --- | --- | --- |
| `./gradlew build test :game:jar` | BUILD SUCCESSFUL；45 个 XML 汇总 tests=641 failures=0 errors=0 skipped=0 | 全绿、≥631 | PASS |
| 86 池 + 160 军争牌堆 2500 局 | `finished=2500, exception=0, mr=0, ms=0, aiIllegal=0`；批量/单局 traceHash/stateTrace 双跑 5/5 全等；5 个单局 traceHash 与 §10 原值全等 | 原值一致 | PASS |
| 74 / 58 / 42 旧池 | 74：5/5；58：5/5；42（批量口径）：5/5 原值不变 | 各 5/5 | PASS |
| 大厅 B3 两轮 | `ok=true`，首帧 666.7ms / 679.5ms，avgFps=60.00；6/6 截图对比 `docs/shots/hall` **MAD=0.000000** | MAD ≤0.5/255 | PASS |
| `--screen sk --sk-step 0` | `ok=true`，firstFrameMs=421.8（<1000），avgFps=59.61（≥55），playFps=60.00，nonFinite=0 | <1s 且 ≥55fps | PASS |
| M3-3 对局入口回归 | `MatchDesktopLauncher --seed 20261240 --generals 16 --viewer-seat 2`：ok=true、gameOver=true、第 26 轮反贼胜（主公阵亡）、illegalAiAttempts=0、fogInvariantHeld=true | 与基线一致 | PASS |
| 设置页原流程回归 | `--screen settings`：ok=true、hallRegressionPass=true、verifiedWrites=32、failedWrites=0、fps 复位 60（测试副作用配置文件已从 zip 原样恢复） | 不破坏原设置流程 | PASS |
| 纯净 / P3C / 受保护 SHA | `check_core_pure.sh` PASS（core 361 class 无 libGDX）；core 源码 `/workspace` 字面量 0；P3C `--strict` 对新增 3 目录与 `SettingsPage.java` 均 **强制/严重=0**；`protected_sha/ALL_PROTECTED.sha256` 白名单外 **10,781/10,781 OK**，唯一授权变更 `SettingsPage.java` 新 SHA 已登 `docs/PROGRESS.md` §6；四锚点 SHA 全未变 | 全过 | PASS |
| 快照与残留 | 开工快照 `handover_m6_start_20261229.zip`、完成快照 `handover_m6_done_20261229.zip` 及 `.sha256` 已生成；无残留 java/Xvfb/Gradle 进程 | 干净 | PASS |

## 5. 与 P0 缺口映射（本架构承接但不越界提前实装）
| P0 缺口 | 本轮架构对应能力 | 后续阶段承接 |
| --- | --- | --- |
| 99 池 − 86 池 = B1-3b 13 将 / 35 SpellId | RulePack `rulepackConfig` 预留英雄池/牌堆/模式配置与版本依赖声明 | B1-3b 独立批次（报批后） |
| 788 非神身份标签候选（95 exType 全量） | RulePack 逐包 manifest 与依赖拓扑、按包独立开关/卸载 | B2 按 `roadmap_pack_plan.tsv` 逐包推进 |
| 立绘缺口：无路径 1,012 / 未落地 1,748 | PortraitPack 角色映射 + genericFallback + 按角色回退静态立绘/通用待机 | 按需拉取（不改冻结 version.json） |
| AnimPack 多来源与双格式兼容 | AnimPack `animFormat/spineVersion/skeletonRoot/attachPoints`、双骨骼桥、SHA 失配自动回退 | M6 后续挂接具体武将（本轮不改对局 UI） |
| 82 Scene 运营入口三态缺口 | 本批次严守红线不实现活动/祈福/商城等 | 下一轮按排程排 M5 运营功能 |

## 6. 2026 官方对齐表（常驻条款 3；本轮无武将规则变更）
| 核对对象 | 2026 官方来源（日期 + 链接） | datapack / 源码位置 | 差异与处理 |
| --- | --- | --- | --- |
| 已接入 86 将（含经典神将 201–212） | 2026-07-02 6.4.0 官调 [公告](https://x.sanguosha.com/news/20260629_2301_5217.html)、官网 `https://x.sanguosha.com/hero/201..212.html`、2026-11-25 核对 | `data/datapack/config/app.config.character.json#cid=201..212`、`ShenHeroes.java` ROWS | 与 B1-3a 验收口径一致，官方调整未同步数 **0**（沿用已验收值，不回改） |
| 历史官方口径差异（鬼道改判顺序、神速/铁骑阶段等） | 见 `docs/PROGRESS.md` §7 与 `docs/m3_4_b1_3a_report.md` 既有登记链接 | core 对应技能实现 | 按常驻条款 G-4 只读披露，本轮未私自回改、未破坏任何旧 traceHash |
| 内置包公开线/第三方素材口径 | 官方数据仅取自 `x.sanguosha.com`（一将成名），未混用 `sanguosha.com`（三国杀 OL） | `BuiltinExtPacks.java` `assetsLedger` | 全部官方自有资产台账；未引入任何社区或第三方素材 |
