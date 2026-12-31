# P1 索引与技能/配置清单汇总报告

> 数据来源：`game.zip`（9,487 模块）、`config.zip`（478 模块）经 `tools/lua_undump.py` + 补丁版 `unluac` 100% 反编译出的 Lua 源码（`work/p1/lua/`、`work/p1/lua_config/`）。
> 合规提醒：以下代码与配置均来自官方 APK 本地离线还原，**仅供个人学习研究与规则规格对照，不外传、不发布、不用于线上**。

## 1. 落盘索引文件说明（均已生成并核对行数）

| 文件 | 行数（=模块数） | 列定义（Tab 分隔，无表头） | 备注 |
|---|---:|---|---|
| `data/lua_index.tsv` | **9,487** | `模块路径` \| `原始chunk字节数` \| `顶层函数名（逗号分隔，最多前60个）` \| `引用到的app.*模块（去重排序，最多前30个）` \| `常量可读串前80字` | 直接从 `.lua` 源码正则提取 `function` 定义、`require("app.*")` 与 `app.*` 引用 |
| `data/skill_index.tsv` | **3,501** | `技能模块名` \| `所属武将（包路径/常量标识）` \| `触发时机（activeMode/方法特征）` \| `效果摘要（Lang文案key/核心方法/特征标签）` | 严格基于代码字段与常量提取，不臆造武将中文名与技能描述 |
| `data/config_index.tsv` | **478** | `配置模块名` \| `键名结构（数组表/子表名）` \| `数值表列头（首条记录字段名）` \| `行数（记录条数）` | **441 个含实际记录数据表**，37 个为初始空/动态构造表（如 `CustomSwitchConf.SwitchList = {}`） |
| `data/lua_strings.tsv` | **10,085** | `模块路径` \| `用" \| "分隔的去重可读串（ASCII≥4字符及UTF-8中文段）` | P0-2 应急提取产物，覆盖 game/config/launcher 全部 10,085 个非目录 chunk |

> 行数与列头抽样核对示例：
> - `app.config.GameItemConfig`：子表 `ItemConf`，**32,062 条记录**，列头 `ItemID, ItemName, ItemType, ChestType, IsLimit, AutoUse, ...`（道具主表）；
> - `app.config.DropConfig`：子表 `DropConf, DropGroupConf, DropItemConf`，合计 **33,256 条记录**（掉落与掉落组配置）；
> - `app.config.AthleticsSeasonConf`：**424 条记录**（竞技赛季配置，含 `ConfID, ModeIDType, Season, StartTime...`）。

## 2. 模块三大性质分类（数据表 / 逻辑 / 表现层）

### A. 数据表（可直接读取数值，优先导出结构化数据使用）
- **`config.zip` 的 478 个 `app.config.*` 模块**（`work/p1/lua_config/`）：纯静态数值表，无 UI 依赖，是**复刻武将/道具/掉落/活动数值最直接可用的数据资产**（道具表 32,062 行、掉落相关 33,256 行、活动/赛季/成就/自走棋数值一应俱全）。
- `game.zip` 内的配置包装模块（`app.cfg.*` 等少量模块）：主要是 `require("app.config.xxx")` 或字段访问器包装。

### B. 逻辑（需要读源码做规则规格对照，**P2 判定规则权威在服务端，Lua 是客户端预检+参数逻辑**）
- **`app.skill` 共 3,501 个模块**（其中 `app.skill.general.*` 武将技能 2,504 个、`seatstates` 座位状态 503 个、`selector` 目标选择器 293 个、`normal` 锦囊/通用技能 101 个、`response` 响应技能 49 个）：
  - 主要价值：**技能触发模式（activeMode）、可选目标数量与合法性预检（`canUse`/`isTargetCanSelect`）、技能交互参数与多选项结构（`getMultiSelectDatas`）、技能状态与距离修正公式（`getAttackDistance`/`getDefensiveDistance`）**。
- **`app.manager` 522 个模块**：管理器层，核心是 `app.manager.game.GameManager`（6,778 行，负责座位/距离/阶段事件分发、牌堆计数展示、与服务端消息交互）及大厅各业务管理器。
- **`app.module` 695 个模块**：玩法数据结构与协议响应模型（如 `app.module.game.card.Card`、`app.module.game.seat.PlayerSeat`）。

### C. 表现层（复刻时参考交互流程即可，规则实现可忽略或最后处理）
- **`app.view` 3,856 个模块**（占 40.6%）：Cocos UI 面板、节点、动画、按钮状态、弹窗（含大量 `*View` / `*Node` / `*Dlg` / `GameSeatCcb` 等）。
- **`app.ui` 101、`app.looter` 148（动作类副本玩法）、`app.majiang` 94（内置麻将玩法）、`hall.business` 83**：除核心身份局规则外的周边 UI 与小游戏表现层。

## 3. 技能关键字分桶（按手册 §2 技巧在 3,501 个 `app.skill.*` 源码中统计）

| 关键字桶 | 命中技能模块数 | 说明 |
|---|---:|---|
| `moveCard` | 317 | 涉及移动牌/位置相关逻辑 |
| `judge`（含 Judge） | 98 | 含判定技能标记/改判接口/判定颜色点数判断 |
| `useCard` | 62 | 含虚拟用牌/出牌接口 |
| `damage` | 14 | 显式以 damage 命名的接口少（伤害数值多由服务端下发参数驱动，见 P2） |
| `drew` / `draw`（含 drawCard） | 9（其中 `drew` 单独为 0） | 摸牌动作为主由服务端下发结果后表现；手册举例的 `drew` 命名在源码中不存在，实际多为 `drawCard`/`getDrawCardCount` |
| `PinDian`（拼点） | 30 | 拼点目标选择/拼点交互类 |
| `ChangeJudge`（改判） | 3 | 改判标记接口（如 `GuiCai:isChangeJudge`） |

- 分桶结论：技能模块普遍以**目标选择（selector）、询问交互（ASK）、参数配置和状态接口（getter/isXxx/canUse）**为主，直接用 `damage/drew` 等英文单词过滤会漏掉大量中文拼音命名技能，因此 `data/skill_index.tsv` 保留了完整方法名与文案 key 供后续精确检索。
