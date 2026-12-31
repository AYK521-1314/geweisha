# 任务 B：P3.5 技能归属补全报告

> 日期：2026-12-28 ｜ 更新对象：`data/datapack/skills.tsv` ｜ 状态：已完成，停下等抽查（未触碰 M2/M3、未改任何 Java 与 `sk_b1.json`）

## 一、输入实测与口径对齐

| 输入 | 用户描述 | 实测与处理 |
|---|---|---|
| `skills.tsv` | 3,501 行，2,932 行 `hero=unknown`，569 个确定武将 | 实测 **3,501 行数据、无表头、每行 4 个 tab 分隔列**（第 1 列 skill 模块名、第 2 列触发方式、第 3 列方法/特征含 `SkillId=`、第 4 列 `owner` 归属说明，`unknown` 行恰为 **2,932**、非 unknown 恰为 **569**）。为保持行号与原行一一对应，更新后仍保持 **3,501 行、无表头**，新增列在逻辑上依次命名为 `hero_id`、`evidence`、`confidence`（即第 5/6/7 列）。 |
| `app.config.*` JSON | 478 个 | `config_manifest.tsv` / `config_index.tsv` 均为 478 行（1 行表头 + **477** 个模块记录）；磁盘物理文件为 `data/datapack/config/` 下 **471** 个主表 JSON + `data/datapack/config_tables/` 下 **98** 个并列子表 JSON（合计 569 个物理 JSON，覆盖那 477 个模块，另 6 个空表写 `[]` 等）。核心直读主武将表 `app.config.character.json`（2,760 武将）与技能文案表 `app.config.spell_desc.json`（4,293 条）。 |
| `entries.tsv` 资源路径 | 资源路径输入 | `entries.tsv` 共 15,694 条 APK 内路径：其中含 `/hero/<数字>` 的路径实测 **0** 条，精确匹配皮肤 `Effect1/Effect2` 文件名的路径实测 **0** 条。因此中证据除扫描 `entries.tsv` 外，同时读取了同源网页资源路径清单 `web_assets.tsv`（47,512 行，与 `version.json` 资源键同源）寻找皮肤/技能图标资源；实际命中来源在下方单列统计，不混淆口径。 |

## 二、三级证据判定规则（优先级：强 → 中 → 弱，无证据保留 unknown）

技能 ID 集合来源：按原 `build_datapack.py` 同法解析每个模块 Lua 源码中的 `SkillId.XXX` 常量并换算为数值（已验证与 `character.Spell` / `spell_desc.SpellId` 同一 ID 空间），Lua 缺失时回退用原第 3 列的 `SkillId=` 数值。

1. **强（`confidence=high`）**：读取 `app.config.character.json` 中武将 `CharacterId` 的 `Spell` 技能 id 列表，倒排为 `skillId -> 武将集合`。剔除拥有者超过 15 个的泛用公共技能（若剔除后为空则保留原集合）后，对模块声明的技能 ID 候选武将集做**严格交集**（不跳过空交集），当且仅当交集恰好剩 **1 个唯一武将**时归属。`evidence` 以 `strong:` 开头并写明命中的 `SkillId` 与武将名。
2. **中（`confidence=medium`）**：对技能声明的 `SkillId` 匹配两类资源证据，按候选 `GeneralID` 累计支持权重（同一 `Skin` 行最多贡献 3 票，不同图标文件各 1 票），仅当某 `GeneralID` 权重**严格唯一最高**时归属：
   - **技能图标/名称图路径**：`res/assets/runtime/skillName/`（及 `shenWei/skillName/`）下文件名直接带数字 ID 的 PNG（如 `juexingSkillName_124.png`、`xiandingSkillName_124.png`、`124.png`），路径中的 `<skillId>` 直接匹配技能 `SkillId`；
   - **皮肤/技能资源精确文件名匹配**：用 `sgs_skin_effect.json`（19,591 行）与 `skin_skill_effect.json`（11,250 行）的 `SkillID → GeneralID` 关联及 `Effect1/Effect2` 名，与资源路径的**文件 stem 精确相等**（禁止跨名子串误配）且路径属于 `skin/hero/skill` 上下文者匹配；`hero/{heroId}` 字面路径规则也已执行（实测命中 0）。`evidence` 以 `medium:` 开头并附具体资源文件路径。
   - **中证据来源拆分**：最终 271 条中证据归属中，路径来自 `web_assets.tsv`/`version.json` 网页资源清单的 **271** 条，来自 `entries.tsv` 的 **0** 条（原因：`entries.tsv` 几乎不含武将技能语音/图标实体文件，它们位于网页按需资源中）。另注：`Effect1/Effect2` 在皮肤表中为配音/特效引用名，部分皮肤复用其他技能配音（例如某行 `SkillID=1411` 的 `Effect1` 配置值本身即 `spell432_1`），因此证据中的路径文件名编号与该行的 `SkillID` 字段偶尔不同，二者都是配置原值。
3. **弱（`confidence=low`）**：取该技能主 `SkillId` 在 `spell_desc.json` 中的中文技能名 `Name`（长度 ≥ 2），去匹配**并未拥有该技能本身**的其他武将的全部 `Spell` 技能描述 `Desc` 文本；当全武将库中恰好只有 **1 个**武将的技能描述包含该技能名时归属。`evidence` 以 `weak:` 开头（对应用户要求的弱证据 `confidence=low`）。
4. **未命中**：`hero_id` 写 `unknown`，`evidence` 写 `none:...`，`confidence` 写 `none`（原第 4 列 `unknown（依据: ...）` 原样保留）。

## 三、归属结果与三级证据分布

- 原有确定武将行：**569**（全部保留，`hero_id` 列 557 行解析为单一数值 CharacterId，其余 12 行因原标签是“吴兰/胡班”等同名多 ID 武将名，填 `\|` 分隔的候选数值 ID，原第 4 列文本不动）。
- 原 2,932 个 unknown 行的补全结果：

| 类别 | 证据级别 | confidence | 行数 | 占原 2,932 unknown 比例 |
|---|---|---|---:|---:|
| 强证据新增 | `strong:` | `high` | **214** | 7.30% |
| 中证据新增 | `medium:` | `medium` | **271** | 9.24% |
| 弱证据新增 | `weak:` | `low` | **49** | 1.67% |
| **新增归属合计** | — | — | **534** | **18.21%** |
| 仍保留 unknown | `none` | `none` | **2398** | 81.79% |

- 更新后全表（3,501 行）：已归属行合计 **1103**（含原有 569），剩余 `hero_id=unknown` **2398** 行。
- unknown 率变化：按全体 3,501 行计由 **83.75%** 降至 **68.49%**（原 2,932 unknown 自身口径剩余率为 **81.79%**）。

## 四、569 个确定行零改动 diff 回归证明

写入前已做完整备份：`/workspace/.backup-p35-20261228_124431/skills.tsv`（备份与原件 SHA-256 均为 `66639a215b18d6cc076baab204635e1ee28fb8c4e0fd9c8c54af2703354dc29f`）。更新采用**原行原始字节前缀 + 追加 3 列**方式，不经 CSV 重新序列化。

1. **原有 4 列整体 `diff` 回归**（覆盖全部 3,501 行，含 569 个确定行）：
   - 命令：`cut -f1-4 /workspace/data/datapack/skills.tsv | diff -u /workspace/.backup-p35-20261228_124431/skills.tsv -`
   - 实测：`exit_code = 0`，`diff` 输出 **0** 行（即 **0 处差异**）。
2. **逐行字节前缀断言**：3,501 / 3,501 行新文本均以“原行完整字节 + tab”开头（通过数 **3501**）。
3. **569 个确定行专项核对**：569 / 569 行原始 4 列逐字节一致（通过数 **569**），原第 4 列归属依据文本一字未改；新增 3 列仅作补充。备份文件复核 SHA-256 与初始原件一致（`66639a215b18d6cc076baab204635e1ee28fb8c4e0fd9c8c54af2703354dc29f`）。

## 五、10 条随机抽样（从 534 条新增归属中，固定随机种子 `20261228` 抽取）

| 原行号 | 技能模块（第 1 列） | hero_id | confidence | evidence 摘要 |
|---:|---|---|---|---|
| 2399 | `app.skill.general.yijiang.ZhiChi` | 297 | `medium` | medium:皮肤/技能资源文件 res/assets/runtime/voice/skin/1-spell/spell406_1.mp3 精确匹配该技能 Effect 文件名并关联 Skin 配置 SkillID=406（web_assets/version.json 网页资源路径）-> GeneralID=297(陈宫)；该候选支持权重 53 为唯一最高 |
| 2265 | `app.skill.general.wenheluanwu.XiongHuo` | 516 | `medium` | medium:皮肤/技能资源文件 res/assets/runtime/voice/skin/1-spell/spell826_1.mp3 精确匹配该技能 Effect 文件名并关联 Skin 配置 SkillID=826（web_assets/version.json 网页资源路径）-> GeneralID=516(徐荣)；该候选支持权重 40 为唯一最高 |
| 3429 | `app.skill.selector.seat.ShaTargetSelector` | 2085 | `low` | weak:主技能名「烈弓」(SpellId=297) 文本命中武将 法正(CharacterId=2085) 的其他技能描述文本 |
| 731 | `app.skill.general.jiexian.JieChunLao` | 910 | `medium` | medium:皮肤/技能资源文件 res/assets/runtime/voice/skin/1-spell/spell432_1.mp3 精确匹配该技能 Effect 文件名并关联 Skin 配置 SkillID=1411（web_assets/version.json 网页资源路径）-> GeneralID=910(界程普)；该候选支持权重 42 为唯一最高 |
| 3023 | `app.skill.seatstates.SeatStateSanGu` | 1153 | `high` | strong:app.config.character.Spell 严格交集命中 SkillId=[1976] -> 唯一武将 诸葛尚(CharacterId=1153) |
| 3130 | `app.skill.seatstates.SeatStateYeChou` | 652 | `medium` | medium:皮肤/技能资源文件 res/assets/runtime/voice/skin/xugong02/xugong_yechou_01.mp3 精确匹配该技能 Effect 文件名并关联 Skin 配置 SkillID=831（web_assets/version.json 网页资源路径）-> GeneralID=652(许贡)；该候选支持权重 18 为唯一最高 |
| 2989 | `app.skill.seatstates.SeatStateQiZhi` | 94 | `high` | strong:app.config.character.Spell 严格交集命中 SkillId=[273] -> 唯一武将 王基(CharacterId=94) |
| 2411 | `app.skill.general.yin.HuaiJu` | 92 | `high` | strong:app.config.character.Spell 严格交集命中 SkillId=[144] -> 唯一武将 陆绩(CharacterId=92) |
| 921 | `app.skill.general.liezhuan.CiMu` | 5199 | `high` | strong:app.config.character.Spell 严格交集命中 SkillId=[3265] -> 唯一武将 董老太后(CharacterId=5199) |
| 940 | `app.skill.general.liezhuan.HuanDang` | 13 | `medium` | medium:皮肤/技能资源文件 res/assets/runtime/voice/skin/1-spell/spell60_1.mp3 精确匹配该技能 Effect 文件名并关联 Skin 配置 SkillID=60（web_assets/version.json 网页资源路径）-> GeneralID=13(大乔)；该候选支持权重 120 为唯一最高 |

## 六、遗留说明（供抽查关注）

- 中/弱证据为间接关联：中证据依赖皮肤/图标配置与资源的交叉引用，弱证据仅依赖技能名文本在他人描述中出现（故按要求强制 `confidence=low`），抽查时建议优先复核弱证据样本与共享 `1-spell` 目录下的中证据样本。
- 原第 4 列 owner 文本未做任何覆盖，因此新归属结果只体现在第 5–7 列；下游消费方应读取 `hero_id` 列（第 5 列）而非继续解析旧 `unknown（依据…）` 文本。
