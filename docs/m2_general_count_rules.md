# 图鉴计数与跨页口径说明（M2.5 R2.3，防下一轮误读）

## 1. 一句话结论
本地离线 `GeneralConf` 共 **2,749** 行原始武将配置；严格按原版 `getGeneralListByGameMode` 过滤 + `BaseGeneralID || id` 首现去重后，排位（GameModeId=1）/ 身份（=2）/ 国战（=3）的固定结果恒为 **`[766, 766, 103]`**。外部提到的 **`105`** 与早期 **`566`** 都不是本地表在标准规则下能算出的固定常量，代码中**禁止硬编码凑数**。

## 2. 2,749 行是什么
- 来源：`general_catalog.tsv`（由 `GeneralConf` 派生，`GeneralPage.rawGeneralCount=2749`），与 `Character` 连接率 2,749/2,749。
- 原版规则（已在 `main.pretty.js` 核对）：`firstFilterType.indexOf(mode) >= 0 && onLevelExtType != JIE`（界将入口默认排除突破变体），再按 `S = BaseGeneralID || id` 去重（同 `BaseGeneralID` 只保留首现行）。`GeneralPage.computeFilter` 与此一致，另叠加模拟拥有/性别/灯筛选等 UI 条件（默认 `ownFilter=0, l1Filter=0` 时不额外缩减模式集合）。

## 3. 本地可复算的过滤矩阵（`general_catalog.tsv` 全量 2,749 行实测）
| 过滤条件 | 排位 m=1 | 身份 m=2 | 国战 m=3 | 说明 |
|---|---:|---:|---:|---|
| `modes` 含 m + 非 JIE + `BaseGeneralID\|\|id` 去重（原版规则） | **766** | **766** | **103** | `GeneralPage.modeFilteredDedupCounts` 实测 `[766,766,103]` |
| 仅把 `excludeJie` 从 true 改 false | 766 | 766 | 103 | 本地所有 JIE 行的 `baseKey` 都已被同组非 JIE 行覆盖，开关不改变去重后数量 |
| 额外过滤上架时间 `SellTimeStartStr` 为空或 ≤ 2026-12-28 | 750 | 750 | 103 | 部分武将有未来上架日期字符串 |
| 只看 `SellTimeStartStr` 完全为空的行（不做去重变体差异） | 552 | 552 | 103 | 上架时间空≠全部上架武将 |
| 不按 `BaseGeneralID` 而按原始 `GeneralID` 去重 | 768 | 766 | 103 | 排位原始 id 比 baseKey 去重多 2 个 |

`InGameModeRaw`（原始字段第 10 列 `r[10]`；过滤用的 `InGameModeIds` 为第 11 列 `r[11]`）在 2,749 行中的精确分布：
- 空字符串：**1,782** 行（这部分武将不属于排位/身份/国战三模式页签的 `modes` 列表）
- `GGMTFigur|GGMTFun`：**858** 行
- `GGMTCountry`：**103** 行（**这 103 行全部是非突破行**，所以 `m=3` 去重后就是 103）
- `GGMTFigur`：**4** 行；`GGMTFun`：**2** 行（注：代码内 `modes` 列表由离线数据集转换生成，按 `modeId` 包含关系过滤后排位/身份各 766）。

## 4. 为什么 `105` 复现不出来，代码改不改？
- `GGMTCountry` 原始行数本身就是 **103**，再排除 JIE、再按 `baseKey` 或原始 `id` 去重都只会 ≤103；在本地这份 `GeneralConf` 的任何上架时间开关、`excludeJie` 开关组合下都无法得到 `105`。
- 结论：`105` 只能来自**另一个版本的线上 `GeneralConf`（后续新增 2 个国战将）或人工转抄误差**。本仓库代码以本地 2,749 行数据实测 `[766,766,103]` 为准，**不为了对齐外部数字硬加 2**。

## 5. `566` 和 `2,749`、`766`、`766` 的关系
- `2,749`：**未过滤、未去重**的配置总行数。
- `766`：排位或身份模式经 `modes` 过滤 + `BaseGeneralID || id` 去重后的列表项数（二者恰好都是 766）。
- `103`：国战模式去重后项数（对应 `GGMTCountry` 原始行）。
- `566`：`docs/m2_spec.md:45-71` 早期核查就已写明**“未确认为 566、非固定常量”**——它不是任何默认筛选组合的实测去重数，也不是代码常量；`GeneralPage` 只在界面副标题写“566 非固定常量”提醒读者，计算完全不使用 566。加筛选（拥有态、一级灯、性别、搜索等）后数量随条件动态变化（例如“已拥有(模拟)”筛选命中 336 项、搜索“刘备”命中 4 项）。

## 6. 下一轮读数/验收注意事项
1. 看三模式去重数只认 `m2_result.json` 的 `modeFilteredDedupCounts`，默认应为 `[766,766,103]`。
2. 头像口径分两个指标：`firstDisplayedHeadExact`（严格 `head/<resource>.png` 命中，当前 `15/16`，缺的是黄月英 `resource=100701` 的 `head/100701.png`，该路径**不在 `version.json`**，上游 head 前缀仅 880 张，属正常回退非漏下 B3）与 `firstDisplayedCardImageResolved`（经 `head → seat/static → window → big/static` 回退后卡片立绘解析成功数，当前 **`16/16`**）。截图 `01_general_list_mode1.png` 第 1 张黄月英卡已有真实头像即回退生效。
3. 详情立绘回退链代码顺序是 **`big/static → window → seat/static → head`**（刘备 `big/static/100101.png` 不在 `version.json`，解析到 `seat/static/100101.png` 属正常回退）。
4. 经典/突破切换：刘备 `id=1 (base=0)` ↔ `id=60 (base=1, JIE)`，`detailSwitchJie` 优先按对方形态切换（经典点按找 JIE、突破点按找非 JIE），M2.5 实测 `1 → 60 → 1` 通过。
