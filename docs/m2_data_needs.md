# M2 数据整备外包清单（自包含执行手册，供免费模型照做）

> 日期：2026-12-28 ｜ 目标读者：接手 M2 数据整备的执行模型/人工执行者（**不需要看过前面的对话，照着本文即可完成**）
> 交付范围：**离线派生数据表（D0–D2）+ 四页所需 CDN 资源完整拉取与逐个哈希校验（B1–B5）**
> 本文只定义数据整备任务，**不包含任何 Java 编码、UI 实现或 P3.5 技能分类任务**。本轮 M2-0 未执行大批量资源下载，以下数量基准均已通过本地表、`version.json` 或小样实测核对。

---

## 一、红线与硬性规则（先读完再动手）

1. **绝不修改的代码与文件**：
   - 不改 `/workspace/m1_hall` 下任何 `.java` 文件（尤其 `AnimTestScreen.java` 绝不能动）；不做 M2/M3 UI 实现。
   - 不动以下三个文件的**大小、mtime 与 SHA-256**（当前基线如下，任务前后各核对一次）：

     | 受保护文件 | 当前字节数 | 当前 SHA-256 |
     |---|---:|---|
     | `/workspace/sk_b1.json` | 132,433 | `92176ab6a23054543db298377eb7e331df2b853dcd3a9155adc72d559125fbcc` |
     | `/workspace/data/datapack/skills.tsv` | 1,562,354 | `39f2441a0032cfeac1701be28a411986171976fa107144dd79863dfc011ea8a5` |
     | `/workspace/sk_heads.tsv` | 169,663 | `e1c75778f17c433c346ee254b881e4611bf3c6153416e265a62db9a8329d2571` |

     复核命令：`sha256sum /workspace/sk_b1.json /workspace/data/datapack/skills.tsv /workspace/sk_heads.tsv`。
   - 不做 P3.5 剩余 `unknown` 技能分类（留给后续专门任务，不在本外包内顺手改 `skills.tsv`）。

2. **体积上限已正式撤销（最重要的一条新口径）**：
   - 之前任务 A 提过的“预计总量 <100MB”已被用户正式撤销。**本任务不设任何体积上限（不设 MB/GB 上限、不设文件数上限），严禁以“体积太大 / 控制总量 / 省带宽”为由裁剪、跳过或只下载一部分文件。**
   - 按每条任务规定的**完整范围**把所需文件拉全，并逐个做 CRC32（及指定项 SHA-256）校验。本文给定的前缀全集就是完整范围，**不要再自行缩小成“只挑某个武将/某几个经典皮肤”或“只下 `.png` 滤掉 `.wav`”**。
   - 若磁盘或带宽不够（例如 `df` 可用空间不足以容纳预计下载量、或持续大量超时导致无法完成）：**立即停止扩大执行并报告用户**，附上 `df -h /workspace` 实际输出、已下载/未完成数量和预计剩余占用，由用户决定分批方案。**禁止自行砍内容后宣布完成。**

3. **每次资源任务的汇报格式（硬指标）**：
   - 每次拉取或复验结束后，必须汇报这 4 个数字：
     1) **实际文件数**（目标根目录下清单要求的文件实际存在数）；
     2) **总字节数**（上述实际文件的字节总和）；
     3) **校验通过数**（CRC32 与清单基准一致、指定 SHA-256 项也一致的文件数）；
     4) **缺失数**（清单要求但本地不存在的文件数，**必须为 0**）。
   - 同时附带汇报：`CRC/哈希不匹配数`（必须为 0）、`清单外新增/自记录哈希文件数`、以及本地缓存复用数与新下载数。
   - 只有 `缺失数 == 0`、`CRC 不匹配数 == 0`、`校验通过数 == 实际文件数 == 清单总文件数` 才算任务通过。失败数大于 0 时如实报告，**绝不把部分成功写成“已完成”**。

---

## 二、环境、目录约定与下载校验方法（自包含事实）

### 2.1 已核实的本地输入文件

| 输入 | 绝对路径 | 已核实事实 |
|---|---|---|
| 资源版本清单 | `/workspace/work/m0/version.json` | JSON 对象，**47,512 个键**。键是带 `res/` 前缀的完整相对路径（如 `res/assets/runtime/general/big/static/543501.png`），值是 CRC32 的十六进制字符串且**可能省略前导 0**（例 `"c0ecc90"`，比较时统一格式化为 8 位小写 hex：`int(val, 16)` 后 `:08x`）。**不含** `res/config/*.json` 配置项。 |
| 资源组定义 | `/workspace/work/m0/default.res.json` | 含 `groups`（924 组）与 `resources`（2,674 条）。每个 group 的 `keys` 是逗号分隔的逻辑名；用 `resources` 里的 `name` 建映射查到 `url`（如 `assets/newStyleWindow/...`），对应 `version.json` 的键是 `"res/" + url`。**逻辑名偶尔省略 `_atlas` 后缀**（如 `generalSkinCollect` 组里的 `NSGeneralSkinWindow`），查不到时回退查 `逻辑名 + "_atlas"`。 |
| 离线武将/道具/皮肤/套装/语音表 | `/workspace/data/datapack/config/*.json` 与 `/workspace/data/datapack/config_tables/*.json` | 主表 JSON 顶层多为记录数组（list），并列子表放在 `config_tables` 对应文件的同名键下；`config_manifest.tsv` 有各表行数和主表名索引。 |
| 网页 JS 证据（只读） | `/workspace/work/m0/main.pretty.js` | 约 36 MB / 573,514 行。**只准 Python 逐行流式正则扫描或 grep 定位，不要把整文件读进模型上下文。** |
| 任务 A 已下 `.sk` 缓存（只读复用源） | `/workspace/assets_sk/res/assets/...` | 已存在 **1,412 个 `.sk`**，目录结构就是 `/workspace/assets_sk/<version_key>`。本清单的目标集合中与其相交的有 **931 个 `.sk`**（动态皮肤目录 901 个 + `generalWindow`/`generalSkin` 特效 30 个），已实测 931 个本地 CRC32 **全部与 `version.json` 一致**（共 74,510,039 字节）。可直接**复制**（不要用原地修改式硬链接以免后续误伤缓存）到目标目录并复用校验结果。 |

### 2.2 统一落盘目录（所有下载资源放一棵树，路径不绕弯）

- **最终资源根目录**：`/workspace/assets_m2/`。文件相对路径直接等于 `version_key`，即落盘全路径为：
  `/workspace/assets_m2/<version_key>`（例如 `/workspace/assets_m2/res/assets/runtime/general/big/static/543501.png`）。
  这样任何 `.sk` / `.atlas` / 语音内部引用的 `res/assets/...` 路径都能在 `assets_m2` 下原样找到。
- **派生表与报告输出目录**：`/workspace/work/m2_data/`（中间清单、离线 TSV/JSON、下载报告 JSON 都放这里；不会污染 `docs/` 或仓库根目录）。
- 受保护目录 `/workspace/assets_sk` 只读，绝不往里写新文件或改文件。

### 2.3 CDN 下载规则与 CRC32 校验规则

- 下载 URL：对 `version.json` 中的键 `k`、原始值 `vh = v[k]`：
  `URL = "https://web.sanguosha.com/10/pc/" + k + "?v=" + vh`
  若带 `?v=` 的请求偶发失败，可回退重试不带 query 的同路径 URL；**校验标准不变**。
- 请求头必须携带：
  `Referer: https://web.sanguosha.com/10/pc/`
- 逐个文件通过条件（全部满足才算校验通过）：
  1. HTTP 状态码 == 200，且响应体非空（`len(body) > 0`）；
  2. 若响应头有 `Content-Length`，实际字节数与 `Content-Length` 相等；若预先给了期望字节数（清单外钉死项），字节数也必须相等；
  3. 实测 `crc32_hex = f"{zlib.crc32(body) & 0xffffffff:08x}"` 与期望 CRC32（统一转为 8 位小写 hex）完全相等；
  4. 若指定了 `expected_sha256`（见下方清单外钉死文件），SHA-256 也必须一致。
- 建议并发线程数 **8–12**（不要开几百并发打爆 CDN）；单个文件失败重试最多 5 次（退避 1s/2s/4s/8s/16s），先写 `目标路径.part` 临时文件，校验全过后 `os.replace` 原子改名，避免半截文件被误当成品。
- 下载前先在文档外执行 `df -h /workspace`：当前基线为 `/workspace` 总 **125G**、已用约 **2.0G**、可用约 **117G**（2%），跑完本清单预计只需数 GB 量级，正常磁盘充足。如果执行时可用空间大幅缩水或持续网络失败，按第一节第 2 条停下报告用户。

### 2.4 三个已踩过的坑（免费模型必须避开）

1. **源码里的 `generalSKin` 大写 K 路径会 404**：
   - 源码个别字符串写 `res/assets/animate/generalSKin/SF_pifuce_eff_beijing.sk`，实测 HTTP **404**。
   - 正确路径（也是 `version.json` 与 `default.res.json` 使用的路径）是 `res/assets/animate/generalSkin/...`（小写 k），实测 HTTP **200**。
   - **规则**：不要凭源码字符串手拼大小写下载；本文清单生成脚本一律从 `version.json` 的真实 key 和 `default.res.json` 的 `url` 取值，大小写天然正确。
2. **`generalSkinImage.atlas` 的贴图 PNG 不在 `version.json` 里，但图集必须用它**：
   - 该图集 JSON 内 `meta.image` = `"generalSkinImage.png"`，但 `version.json` 里只有 `.atlas` 没有对应 `.png`（只有其它几张图集有 `.png`）。
   - 该 PNG 在官方 CDN 真实存在，已实测下载并算出可信哈希，本文将其作为**第 31,055 个文件（清单外钉死哈希项）**纳入强制下载清单：
     - 键/落盘相对路径：`res/assets/newStyleWindow/generalSkin/generalSkinImage.png`
     - URL：`https://web.sanguosha.com/10/pc/res/assets/newStyleWindow/generalSkin/generalSkinImage.png`
     - 字节数：**663,094**
     - 实测 CRC32：`c1b5a877`
     - 实测 SHA-256：`8cc7cdc80b390ca5c921f3ddc4d823c3f757f7f666f5e4940044a321d18d07d9`
   - 脚本下载后按上面 3 个哈希/大小值强校验，不靠 `version.json` 也不会漏检。
3. **动态皮肤目录里的 `.atlas` 不是 UI 那种 Laya JSON 图集**：
   - 动态目录（`big/dynamic/...`）的 `.atlas` 是 Spine/libGDX 文本图集（首行如 `beijing.png`，含 `size:`、`xy:`、`rotate:`），一个 `.atlas` 可能引用多页 PNG。
   - 因为本文对动态目录采用**整目录前缀全量拉取**（`.sk`、`.skel`、`.atlas`、`.json`、`.png` 全部含在内），所有分页贴图自然都在包内，不需要猜 `meta.image`；而 UI 组 `.atlas` 是 Laya JSON（有 `meta.image`），脚本会额外做 `meta.image` 配套检查。

---

## 三、数据任务总表（要什么数据 / 从哪来 / 验收方式）

### 3.1 A 组：离线派生数据整备（D0–D2，纯本地计算，不联网）

执行方式：把**附录 A** 的 Python 脚本保存为 `/tmp/m2_offline_datasets.py`，运行：
`python3 /tmp/m2_offline_datasets.py`
默认输出到 `/workspace/work/m2_data/`（可用环境变量 `M2_DATA_OUT` 改目录测试）。脚本内置了下列行数与映射断言，任何一项不满足都会非零退出并打印原因，**不要绕过断言**。

| 编号 | 要什么数据（产出文件） | 从哪来与处理规则 | 验收方式（基准值） |
|---|---|---|---|
| **D0** | 图鉴用武将目录 `general_catalog.tsv`、灯树 `lamp_tree.json`、枚举映射说明 `enum_maps.json` | ① `app.config.dianjiang.json`（`GeneralConf`）与 `app.config.character.json`（`Character`）按 `GeneralID == CharacterId` 连接，同时保留 `GeneralConf.GeneralCountry` 与 `Character.country` 两列；② `LevelOneGeneralLampType` / `LevelTwoGeneralLampType` 的 `LOGLT`/`LTOGL` 字符串用从 `main.pretty.js` 正则 `\[e\.(\w+)\s*=\s*(\d+)\]` 提出的唯一映射转成数值 ID 列（原字符串列同时保留）；③ `InGameModeType` 的手游字符串用显式跨端映射 `{"GGMTFigur":1,"GGMTFun":2,"GGMTCountry":3}`（对应 `GameModeId.FIGURE_MODE/HAPPY_MODE/COUNTRY_MODE`，`154560`），保留原始串并在 `enum_maps.json` 注明这是跨端人工映射；④ 突破扩展标记 `isJie = (InGeneralExtType == "GETJie")`（离线原始串判定，同时保留 `InGeneralExtType` 原值）；⑤ `lamp_tree.json` 按源码 `GeneralLampBaseVO.Level` 规则（`LampOneTyp` 非 0 且 `LampTwoTyp` 为 0/空 → Level 1，否则 Level 2，`main.pretty.js:5171–5175`）组织 11 个一级灯及各自二级子灯。 | - `general_catalog.tsv` **2,749 条数据行**（加表头共 2,750 行），`GeneralID` 唯一数 **2,749**；<br>- 与 `Character` 按 `GeneralID == CharacterId` 连接命中率 **2,749 / 2,749（100%）**；<br>- `LOGLT` 9 个不同字符串、`LTOGL` 87 个不同字符串到数值映射 **0 个未命中**；<br>- `lamp_tree.json` 一级灯 **11**、二级灯 **92**（总灯行 103）。<br>- 注意：**验收不设 566 目标**（566 未确认）。 |
| **D1** | 皮肤目录 `skin_catalog.tsv`、未匹配差异 `skin_item_unmatched.tsv`、套装整包 `skin_suits_bundle.json` | ① 从 `app.config.GameItemConfig.json` 筛 `ItemType == 5`（皮肤道具），左连接 `app.config.skin.json`（`SkinConf`）的 `SkinID`，同时保留道具 `ItemID/ItemType/IsLimit/Resource` 与皮肤 `SkinResource` 等字段；② 套装整包合并 `app.config.skin_suit.json`（`SkinSuitConf` 列表）、`data/datapack/config_tables/app.config.skin_suit.json` 里的 `SkinSuitStoryConf`、以及 `app.config.sgs_client_skin_suit_pos_conf.json`（`SkinSuitPosConf`）三张表成一个 JSON，方便 M2 一次加载。 | - `skin_catalog.tsv` **5,810 条数据行**；其中 `JoinedSkinConf=1` **5,809 行**、未命中 **1 行**且未命中 `ItemID` 恰好是 **`71020301`**（写入 `skin_item_unmatched.tsv`，这是已查明的源表差异，不算脚本失败）；<br>- 非 `IsLimit` 的唯一 `SkinID` 数 **5,433**；<br>- `skin_suits_bundle.json` 三数组长度分别为 **80 / 8 / 766**；脚本同时输出坐标表 `SuitID` 引用闭合统计供审阅（不静默删孤儿记录）。 |
| **D2** | 皮肤语音索引 `skin_voice_index.tsv`、清单外语音差异 `voice_not_in_manifest.tsv`、Spine 动作索引 `skin_spine_index.json` | ① 遍历 `app.config.sgs_skin_effect.json` 与 `app.config.skin_skill_effect.json` 两张 `DialogConf` 表，对每行 `Effect1..Effect4` 数组里的**所有非空字符串**（不能只取第一个元素，因为数组第二个元素是经典配音备选）展开一行，附对应 `Dialog1..Dialog4` 台词文本与 `SkillPath`，生成 `mp3_key = res/assets/runtime/voice/skin/{SkillPath}/{sound}.mp3` 并标出是否在 `version.json`；② 把 `app.config.sgs_client_moblie_skin_spine_conf.json`（213 行，含 `AwakeType` 和 `EnterSceneAnimateInfo`）整理成按 `SkinID` 索引的 `skin_spine_index.json`。注意：`app.config.sgs_skin_spine_conf.json` 只有 **1 行**，不能当全量动作表用。 | - `skin_voice_index.tsv` 展开行数 **> 0** 且无空 `mp3_key`；展开后唯一候选 `mp3_key` 数 **16,120**，其中在 `version.json` 中的 **15,198** 个、不在清单的 **922** 个（922 条差异写入 `voice_not_in_manifest.tsv`）；<br>- 这 922 条是“表引用但不在网页清单”的差异记录，**不属于 B 组下载缺失数**；B5 已把网页清单里整个 `voice/skin/` 目录 16,711 个文件全部拉全（是已命中 15,198 的超集），因此网页侧可用语音一个不少；是否另行探测 922 个清单外 URL 留给用户决定，不在本任务擅自处理；<br>- `skin_spine_index.json` 覆盖皮肤数/记录数与 **213 行**源表一致。 |

### 3.2 B 组：CDN 资源完整拉取与逐个哈希校验（B1–B5）

执行方式：把**附录 B** 的 Python 脚本保存为 `/tmp/m2_fetch_assets.py`。

**推荐执行顺序（严格照做，先预演后下载再独立复验）：**
1. `df -h /workspace` 记录磁盘余量，确认可用空间充足（当前基线约 117G）。
2. **只生成清单不下载（dry-run）**：
   `python3 /tmp/m2_fetch_assets.py --dry-run`
   检查终端输出：清单总文件数应为 **31,055**（其中 `version.json` 内键 **31,054** 个 + 清单外钉死 PNG **1** 个），计划落盘根目录 `/workspace/assets_m2`。若基准数字不一致，脚本会直接报错退出，先排查 `version.json` 是否被换版本再联系用户，不要改断言硬凑。
3. **正式拉全 + 复制复用本地缓存 + 校验**：
   `python3 /tmp/m2_fetch_assets.py --workers 10`
   脚本会自动把已在 `/workspace/assets_sk` 里且 CRC 匹配的 **931 个 `.sk` 复制**到 `assets_m2` 对应路径并计入通过数，其余 **30,124** 个文件从 CDN 下载。脚本不会修改 `assets_sk`。
   - 中途网络中断/超时可直接**重跑同一条命令**：脚本对已经存在且 CRC32 正确的目标文件会自动跳过重复下载（记为 `reused_existing`），直到全部拉齐。这不算裁剪内容，因为最终验收是对全量 31,055 个文件逐个重新算哈希。
4. **独立只读复验（强烈建议交付前再跑一次）**：
   `python3 /tmp/m2_fetch_assets.py --verify-only`
   只读取 `assets_m2` 重新计算全部 31,055 个文件的 CRC32（和钉死项 SHA-256），重写 `m2_download_report.json` 并打印四项硬指标。退出码 `0` 且 `PASS=True` 才算通过。

| 子任务（用于在报告中按范围看进度） | 完整范围（一律不设上限、不抽样裁剪） | `version.json` 键数基准 | 验收方式 |
|---|---|---:|---|
| **B1 四页窗口 UI 资源组与图集贴图** | `default.res.json` 的 5 个组 `NSGeneralWindow`、`NSGeneralSkinWindow`、`NSGeneralSkinInfo`、`generalSkinCollect`、`newStyleUserSetting`：所有 group key 解析为 `url` 后对应的资源（atlas 含 `meta.image` 指向的 `.png` 配套贴图），外加 `.sk` 的同名 `.png` 配套文件，再加 1 个清单外钉死 PNG `generalSkinImage.png`。注意 `generalSkinCollect` 组里逻辑键 `NSGeneralSkinWindow` 要回退匹配 `NSGeneralSkinWindow_atlas`；`generalSkinCollectStoryDetail` 组 `keys` 为空，其页签图已在 B2 的 `skinCollect/` 前缀里覆盖。 | B1 的 `version.json` 内文件 **27** 个（8 个 `.atlas`、14 个 `.png`、5 个 `.sk`）+ 清单外钉死 **1** 个 = **28** 个 | 按 B1 标签统计 28/28 全部存在且 CRC32/SHA-256 通过；脚本额外解析这 8 个 UI `.atlas` 的 JSON `meta.image`，确认所有配套贴图在本地存在（`atlas_companion_missing == 0`）。 |
| **B2 收藏册与皮肤特效/窗口素材前缀全集** | 三个 `version.json` 前缀下**所有扩展名**的文件：`res/assets/runtime/window/skinCollect/`（756）、`res/assets/animate/generalSkin/`（22）、`res/assets/animate/generalWindow/`（140，含新获得特效 `SF_wujiang_eff_xinhuode.sk` 等） | **918** 个（`.png` 801、`.sk` 30、`.webp` 70、`.atlas` 7、`.jpg` 3、`.skel` 7） | 三前缀合计 918 个文件一个不少，逐个 CRC32 == `version.json`，缺失 0。与 B1 重叠的 10 个文件在总目录里只存一份，在各自子集统计中均计入通过。 |
| **B3 武将/皮肤静态立绘与头像前缀全集** | 四个前缀全部 PNG：`res/assets/runtime/general/head/`（880）、`res/assets/runtime/general/window/`（844）、`res/assets/runtime/general/big/static/`（983）、`res/assets/runtime/general/seat/static/`（3,256，皮肤列表座位缩略图） | **5,963** 个 PNG | 5,963 个全部就位且 CRC32 通过，缺失 0。取前缀全集而非仅取当前表匹配项，可天然覆盖未单独推导出的经典默认皮肤 `Resource` 与多形态映射。 |
| **B4 动态皮肤骨骼/Spine 目录全集** | 整个前缀 `res/assets/runtime/general/big/dynamic/` 下的**全部文件与全部扩展名**（不挑 `beijing`/`daiji` 文件名，不滤掉多页 PNG 或 `.json`） | **4,320** 个（`.png` 1,353、`.atlas` 1,057、`.sk` 901、`.json` 711、`.skel` 298，覆盖 400 个动态资源子目录） | 4,320 个全部 CRC32 通过、缺失 0。其中 **901 个 `.sk`** 应可从 `/workspace/assets_sk` 本地复制复用（报告里体现复用数即可，总数与通过数不变）。 |
| **B5 皮肤语音与鉴赏语音前缀全集** | 两个前缀下所有文件（**禁止只过滤 `.mp3`**）：`res/assets/runtime/voice/skin/`（16,702 个 `.mp3` + **9 个 `.wav`** = 16,711）与 `res/assets/runtime/voice/skinDescAudio/`（3,125 个 `.mp3`，均在子目录 `voice/` 下） | **19,836** 个（合计 `.mp3` 19,827、`.wav` 9） | 19,836 个全部 CRC32 通过、缺失 0，特别检查那 **9 个 `.wav`** 也已落盘并通过 CRC。 |

**总量与去重关系（防止汇报时把分项简单相加出错）：**
- 五个子集之间有重叠：**B1 与 B2 重叠 10 个文件**（B1 的 5 个特效 `.sk` 及配套 5 个 `.png` 也位于 B2 的 `generalSkin/` 前缀内），其余子集两两不相交。
- 因此 `version.json` 内去重并集 = 28−1（即 27）与 918 去重后加 5,963 + 4,320 + 19,836 = **31,054** 个；再加上清单外钉死的 `generalSkinImage.png` **1** 个，最终 `/workspace/assets_m2` 中本清单要求的**唯一目标文件总数 = 31,055 个**。
- 分项汇报时：既按 B1–B5 各子集报告“本范围文件数 / 通过数 / 缺失数”，也给出**总清单口径的 4 个硬指标**（总清单 31,055、实际文件数 31,055、总字节数、校验通过数 31,055、缺失数 0）。脚本生成的 `m2_download_report.json` 已把两者都算好。

---

## 四、交付前自检清单（免费模型按条打勾，缺一不可）

1. 红线 SHA-256 未变：`sha256sum` 输出与第一节表格的三个值完全一致。
2. Java 零改动：`find /workspace/m1_hall -name '*.java' -newer /workspace/docs/m2_data_needs.md`（若文档 mtime 晚于本轮开发基线时，可改用检查 `find /workspace/m1_hall -name '*.java' -newermt '2026-12-28 12:45:00'` 输出为空；`AnimTestScreen.java` mtime 仍为 `2026-12-28 11:11:52`）。
   - 说明：`2026-12-28 12:45:00` 是本轮 M2-0 开工之后的时刻，此前最后一批 Java 改动在 `12:10:27` 完成，本整备任务不允许再有任何 Java 文件晚于该时刻。
3. 离线派生脚本退出码 0，D0/D1/D2 各文件在 `/workspace/work/m2_data/` 就位且行数符合第三节基准。
4. `--dry-run` 清单总数 **31,055**（`version.json` 内 **31,054** + 钉死 **1**）。
5. 正式下载完成后，`--verify-only` 退出码为 **0**，打印与 `m2_download_report.json` 中均为：
   - **实际文件数 = 31,055**
   - **总字节数**（实测值，大于 0，记录具体整数）
   - **校验通过数 = 31,055**
   - **缺失数 = 0**（同时 `crc_failed_count = 0`、`atlas_companion_missing = 0`）
6. 最终给用户的消息里明确写出上述 4 个指标的实际数值、复用自 `assets_sk` 的文件数、从 CDN 新下载的文件数，以及 D1 的 1 条道具未关联差异和 D2 的 922 条“表引用但不在网页清单”语音差异（说明它们已如何归类，未混入缺失指标）。**如果缺失数或哈希失败数不为 0，就如实报“未完成”并列出失败原因与下一步建议，绝不谎报验收通过。**

---

## 附录 A：离线派生数据整备脚本（纯标准库，可直接运行）

将下面整段 Python 原样保存为 `/tmp/m2_offline_datasets.py` 后执行 `python3 /tmp/m2_offline_datasets.py`。

```python
#!/usr/bin/env python3
import csv
import json
import os
import re
from collections import defaultdict
from pathlib import Path

CONF = Path("/workspace/data/datapack/config")
CONF_T = Path("/workspace/data/datapack/config_tables")
JS_PATH = Path("/workspace/work/m0/main.pretty.js")
VER_JSON = Path("/workspace/work/m0/version.json")
OUT = Path(os.environ.get("M2_DATA_OUT", "/workspace/work/m2_data"))
OUT.mkdir(parents=True, exist_ok=True)


def load_json(p):
    with open(p, "r", encoding="utf-8") as f:
        return json.load(f)


def pipe(vals):
    return "|".join(str(v) for v in vals if v is not None and str(v) != "")


def pipe_json_list(vals):
    return "|".join(json.dumps(v, ensure_ascii=False) for v in vals if v is not None)


# 1) 从 JS 流式提取灯枚举数值（只提取 [e.NAME=NUM] 形式；LTOGL/LOGLT 实测 100% 唯一命中）
enum_vals = defaultdict(set)
rx = re.compile(r"\[e\.([A-Za-z0-9_]+)\s*=\s*(\d+)\]")
with open(JS_PATH, "r", encoding="utf-8") as f:
    for line in f:
        for m in rx.finditer(line):
            enum_vals[m.group(1)].add(int(m.group(2)))
enum_unique = {k: next(iter(v)) for k, v in enum_vals.items() if len(v) == 1}

# 跨端人工映射：手游拆表 GGMT 字符串 -> 网页 GameModeId 数值（main.pretty.js:154560）
GAME_MODE_MAP = {"GGMTFigur": 1, "GGMTFun": 2, "GGMTCountry": 3}
MODE_NAMES = {1: "FIGURE_MODE", 2: "HAPPY_MODE", 3: "COUNTRY_MODE"}

# ---------------- D0: 武将目录与灯树 ----------------
generals = load_json(CONF / "app.config.dianjiang.json")
cards = load_json(CONF / "app.config.character.json")
lamps = load_json(CONF / "app.config.sgs_general_lamp_conf.json")
card_by_id = {c["CharacterId"]: c for c in cards}

assert len(generals) == 2749, f"GeneralConf row drift: {len(generals)}"
assert len({g["GeneralID"] for g in generals}) == 2749, "GeneralID not unique"
assert len(cards) == 2760, f"Character row drift: {len(cards)}"
assert len(lamps) == 103, f"GeneralLampConf row drift: {len(lamps)}"

unmapped_l1, unmapped_l2, unmapped_mode = set(), set(), set()
g_cols = [
    "GeneralID", "BaseGeneralID", "EffectiveBaseID", "GeneralName", "GeneralCountry",
    "CharacterCountry", "Gender", "Hp", "InitHP", "Spells", "InGameModeRaw",
    "InGameModeIds", "InGameModeNames", "InGeneralExtRaw", "IsJie", "ExTypeRaw",
    "L1Raw", "L1Ids", "L2Raw", "L2Ids", "SkillTechType", "MaxGrade", "Star",
    "NewStar", "BAddUP", "Searchkey", "GeneralItemId", "SellTimeStartStr", "PvName", "GeneralLabel",
]

d0_rows = []
for g in generals:
    c = card_by_id.get(g["GeneralID"])
    l1_raw = g.get("LevelOneGeneralLampType") or []
    if isinstance(l1_raw, str):
        l1_raw = [l1_raw]
    l2_raw = g.get("LevelTwoGeneralLampType") or []
    mode_raw = g.get("InGameModeType") or []
    for s in l1_raw:
        if s not in enum_unique:
            unmapped_l1.add(s)
    for s in l2_raw:
        if s not in enum_unique:
            unmapped_l2.add(s)
    for s in mode_raw:
        if s not in GAME_MODE_MAP:
            unmapped_mode.add(s)
    l1_ids = [enum_unique[s] for s in l1_raw if s in enum_unique]
    l2_ids = [enum_unique[s] for s in l2_raw if s in enum_unique]
    mode_ids = [GAME_MODE_MAP[s] for s in mode_raw if s in GAME_MODE_MAP]
    ext_raw = g.get("InGeneralExtType") or ""
    rec = {
        "GeneralID": g["GeneralID"],
        "BaseGeneralID": g.get("BaseGeneralID", 0) or 0,
        "EffectiveBaseID": g.get("BaseGeneralID") or g["GeneralID"],
        "GeneralName": g.get("GeneralName", ""),
        "GeneralCountry": g.get("GeneralCountry", ""),
        "CharacterCountry": (c or {}).get("country", ""),
        "Gender": g.get("GeneralGender", (c or {}).get("gender", "")),
        "Hp": (c or {}).get("hp", ""),
        "InitHP": (c or {}).get("InitHP", ""),
        "Spells": pipe((c or {}).get("Spell") or []),
        "InGameModeRaw": pipe(mode_raw),
        "InGameModeIds": pipe(mode_ids),
        "InGameModeNames": pipe(MODE_NAMES[i] for i in mode_ids),
        "InGeneralExtRaw": ext_raw,
        "IsJie": 1 if ext_raw == "GETJie" else 0,
        "ExTypeRaw": g.get("ExType") or "",
        "L1Raw": pipe(l1_raw),
        "L1Ids": pipe(l1_ids),
        "L2Raw": pipe(l2_raw),
        "L2Ids": pipe(l2_ids),
        "SkillTechType": g.get("GeneralSkillTechType", 0),
        "MaxGrade": g.get("MaxGrade", 0),
        "Star": g.get("Star", 0),
        "NewStar": g.get("NewStar", 0),
        "BAddUP": g.get("BAddUP", ""),
        "Searchkey": g.get("Searchkey", ""),
        "GeneralItemId": g.get("GeneralItemId", 0),
        "SellTimeStartStr": g.get("SellTimeStartStr", ""),
        "PvName": g.get("PvName", ""),
        "GeneralLabel": g.get("GeneralLabel", ""),
    }
    d0_rows.append(rec)

assert sum(1 for r in d0_rows if r["Hp"] != "") == 2749, "Character join GeneralID!=CharacterId incomplete"
assert not unmapped_l1, f"unmapped L1 enums: {sorted(unmapped_l1)}"
assert not unmapped_l2, f"unmapped L2 enums: {sorted(unmapped_l2)}"
assert not unmapped_mode, f"unmapped GGMT modes: {sorted(unmapped_mode)}"

with open(OUT / "general_catalog.tsv", "w", encoding="utf-8", newline="") as f:
    w = csv.DictWriter(f, fieldnames=g_cols, delimiter="\t")
    w.writeheader()
    w.writerows(d0_rows)

# 灯树：Level 规则与源码 GeneralLampBaseVO.get Level (main.pretty.js:5171-5175) 一致
l1_nodes = []
l2_nodes = []
for item in lamps:
    one = item.get("LampOneTyp", 0) or 0
    two = item.get("LampTwoTyp", 0) or 0
    level = 1 if (one and not two) else 2
    node = dict(item)
    node["Level"] = level
    node["LampID"] = one if level == 1 else two
    if level == 1:
        l1_nodes.append(node)
    else:
        l2_nodes.append(node)
l1_nodes.sort(key=lambda x: x["Order"])
for n in l1_nodes:
    children = [c for c in l2_nodes if c["LampOneTyp"] == n["LampOneTyp"]]
    # 源码 GeneralConfiger.ParseConfig 408902-408903 对 ChildLampIDs 按 t.Order - e.Order 降序
    children.sort(key=lambda x: -x["Order"])
    n["ChildLamps"] = children

assert len(l1_nodes) == 11 and len(l2_nodes) == 92, (len(l1_nodes), len(l2_nodes))
with open(OUT / "lamp_tree.json", "w", encoding="utf-8") as f:
    json.dump({"LevelOneCount": len(l1_nodes), "LevelTwoCount": len(l2_nodes), "L1": l1_nodes}, f, ensure_ascii=False, indent=2)
with open(OUT / "enum_maps.json", "w", encoding="utf-8") as f:
    json.dump({
        "note": "LOGLT/LTOGL 从 main.pretty.js [e.NAME=NUM] 自动提取；GGMT 与 GETJie 为手游拆表字符串到网页枚举的人工跨端映射",
        "game_mode_cross_end_map": GAME_MODE_MAP,
        "is_jie_raw_string": "GETJie",
        "lamp_string_to_number_subset": {k: v for k, v in sorted(enum_unique.items()) if k.startswith(("LOGLT", "LTOGL"))},
    }, f, ensure_ascii=False, indent=2)

# ---------------- D1: 皮肤目录与套装整包 ----------------
items = load_json(CONF / "app.config.GameItemConfig.json")
skins = load_json(CONF / "app.config.skin.json")
skin_by_id = {s["SkinID"]: s for s in skins}
skin_items = [x for x in items if x.get("ItemType") == 5]
assert len(skin_items) == 5810, f"skin item count drift: {len(skin_items)}"

s_cols = [
    "ItemID", "ItemName", "ItemType", "SkinID", "JoinedSkinConf", "ItemIsLimit",
    "ItemResource", "SkinResource", "BigResource", "SkinGradeType", "RelationGeneralID",
    "GetTitle", "GetDesc", "Painter", "Searchkey", "HasDescAudio", "IsBanner", "PvName",
    "DynamicStandbySkel", "ShowFrame",
]
s_rows, unmatched = [], []
for it in skin_items:
    sk = skin_by_id.get(it.get("SkinID"))
    if sk is None:
        unmatched.append(it)
    s_rows.append({
        "ItemID": it.get("ItemID"),
        "ItemName": it.get("ItemName", ""),
        "ItemType": it.get("ItemType"),
        "SkinID": it.get("SkinID", ""),
        "JoinedSkinConf": 1 if sk else 0,
        "ItemIsLimit": it.get("IsLimit", ""),
        "ItemResource": it.get("Resource", ""),
        "SkinResource": (sk or {}).get("Resource", ""),
        "BigResource": (sk or {}).get("BigResource", ""),
        "SkinGradeType": (sk or {}).get("SkinGradeType", ""),
        "RelationGeneralID": pipe((sk or {}).get("RelationGeneralID") or []),
        "GetTitle": (sk or {}).get("GetTitle", it.get("GetTitle", "")),
        "GetDesc": (sk or {}).get("GetDesc", it.get("GetDesc", "")),
        "Painter": (sk or {}).get("Painter", ""),
        "Searchkey": (sk or {}).get("Searchkey", ""),
        "HasDescAudio": (sk or {}).get("HasDescAudio", ""),
        "IsBanner": (sk or {}).get("IsBanner", ""),
        "PvName": (sk or {}).get("PvName", ""),
        "DynamicStandbySkel": (sk or {}).get("DynamicStandbySkel", ""),
        "ShowFrame": (sk or {}).get("ShowFrame", ""),
    })
assert len(unmatched) == 1 and unmatched[0].get("ItemID") == 71020301, f"unexpected unmatched: {[u.get('ItemID') for u in unmatched]}"

with open(OUT / "skin_catalog.tsv", "w", encoding="utf-8", newline="") as f:
    w = csv.DictWriter(f, fieldnames=s_cols, delimiter="\t")
    w.writeheader()
    w.writerows(s_rows)
with open(OUT / "skin_item_unmatched.tsv", "w", encoding="utf-8", newline="") as f:
    w = csv.writer(f, delimiter="\t")
    w.writerow(["ItemID", "SkinID", "ItemName", "Reason"])
    for it in unmatched:
        w.writerow([it.get("ItemID"), it.get("SkinID"), it.get("ItemName"), "ItemType=5 in ItemConf but SkinID absent from SkinConf"])

suits = load_json(CONF / "app.config.skin_suit.json")
suit_extra = load_json(CONF_T / "app.config.skin_suit.json")
stories = suit_extra["SkinSuitStoryConf"] if isinstance(suit_extra, dict) else []
pos_rows = load_json(CONF / "app.config.sgs_client_skin_suit_pos_conf.json")
assert len(suits) == 80 and len(stories) == 8 and len(pos_rows) == 766, (len(suits), len(stories), len(pos_rows))

suit_ids = {s["SuitID"] for s in suits}
story_ids = {s["StoryID"] for s in stories}
pos_orphan_suit_ids = sorted({p.get("SuitID") for p in pos_rows if p.get("SuitID") not in suit_ids})
suit_story_ids_missing = sorted({s.get("SkinSuitStoryID") for s in suits if s.get("SkinSuitStoryID") and s.get("SkinSuitStoryID") not in story_ids})

with open(OUT / "skin_suits_bundle.json", "w", encoding="utf-8") as f:
    json.dump({
        "SkinSuitConf": suits,
        "SkinSuitStoryConf": stories,
        "SkinSuitPosConf": pos_rows,
        "integrity_summary": {
            "pos_orphan_suit_ids": pos_orphan_suit_ids,
            "suit_story_ids_missing_in_story_table": suit_story_ids_missing,
            "note": "孤儿引用只如实记录，未删除或篡改任何源记录",
        },
    }, f, ensure_ascii=False)

non_limit_skin_ids = {it.get("SkinID") for it in skin_items if not it.get("IsLimit")}

# ---------------- D2: 皮肤语音与 Spine 索引 ----------------
ver_map = load_json(VER_JSON)
dialog_tables = [
    ("app.config.sgs_skin_effect.json", load_json(CONF / "app.config.sgs_skin_effect.json")),
    ("app.config.skin_skill_effect.json", load_json(CONF / "app.config.skin_skill_effect.json")),
]
v_cols = [
    "source_table", "ConfID", "GeneralIDs", "SkinID", "SkillID", "Slot",
    "SoundName", "DialogText", "SkillPath", "AwakeType", "Mp3Key", "InVersionManifest",
]
unique_mp3 = set()
v_rows = []
for tname, rows in dialog_tables:
    for r in rows:
        sp = r.get("SkillPath")
        if not sp:
            continue
        for slot in (1, 2, 3, 4):
            arr = r.get(f"Effect{slot}") or []
            if isinstance(arr, str):
                arr = [arr]
            for snd in arr:
                if not snd or not isinstance(snd, str):
                    continue
                key = f"res/assets/runtime/voice/skin/{sp}/{snd}.mp3"
                unique_mp3.add(key)
                v_rows.append({
                    "source_table": tname,
                    "ConfID": r.get("ConfID", ""),
                    "GeneralIDs": pipe(r.get("GeneralID") or []),
                    "SkinID": r.get("SkinID", ""),
                    "SkillID": r.get("SkillID", ""),
                    "Slot": slot,
                    "SoundName": snd,
                    "DialogText": r.get(f"Dialog{slot}", "") or "",
                    "SkillPath": sp,
                    "AwakeType": r.get("AwakeType", 0) or 0,
                    "Mp3Key": key,
                    "InVersionManifest": 1 if key in ver_map else 0,
                })

in_ver_voice = sorted(k for k in unique_mp3 if k in ver_map)
not_ver_voice = sorted(k for k in unique_mp3 if k not in ver_map)
assert len(unique_mp3) == 16120 and len(in_ver_voice) == 15198 and len(not_ver_voice) == 922, (
    len(unique_mp3), len(in_ver_voice), len(not_ver_voice)
)

with open(OUT / "skin_voice_index.tsv", "w", encoding="utf-8", newline="") as f:
    w = csv.DictWriter(f, fieldnames=v_cols, delimiter="\t")
    w.writeheader()
    w.writerows(v_rows)
with open(OUT / "voice_not_in_manifest.tsv", "w", encoding="utf-8", newline="") as f:
    w = csv.writer(f, delimiter="\t")
    w.writerow(["Mp3Key", "Note"])
    for k in not_ver_voice:
        w.writerow([k, "referenced by DialogConf table but absent from web version.json; NOT counted in download missing_count"])

spine_src = load_json(CONF / "app.config.sgs_client_moblie_skin_spine_conf.json")
spine_by_skin = defaultdict(list)
for row in spine_src:
    spine_by_skin[str(row.get("SkinID"))].append(row)
assert len(spine_src) == 213
with open(OUT / "skin_spine_index.json", "w", encoding="utf-8") as f:
    json.dump({
        "source_file": "app.config.sgs_client_moblie_skin_spine_conf.json",
        "source_row_count": len(spine_src),
        "by_skin_id": spine_by_skin,
    }, f, ensure_ascii=False)

summary = {
    "D0": {
        "general_rows": len(d0_rows),
        "character_join_hits": sum(1 for r in d0_rows if r["Hp"] != ""),
        "L1_count": len(l1_nodes),
        "L2_count": len(l2_nodes),
    },
    "D1": {
        "skin_item_rows": len(s_rows),
        "joined_skin_conf": sum(r["JoinedSkinConf"] for r in s_rows),
        "unmatched_item_ids": [u["ItemID"] for u in unmatched],
        "non_limit_unique_skin_ids": len(non_limit_skin_ids),
        "suits": len(suits),
        "stories": len(stories),
        "suit_pos_rows": len(pos_rows),
    },
    "D2": {
        "voice_index_rows": len(v_rows),
        "unique_voice_mp3_candidates": len(unique_mp3),
        "voice_in_version_manifest": len(in_ver_voice),
        "voice_not_in_manifest": len(not_ver_voice),
        "spine_source_rows": len(spine_src),
    },
}
with open(OUT / "offline_dataset_summary.json", "w", encoding="utf-8") as f:
    json.dump(summary, f, ensure_ascii=False, indent=2)
print(json.dumps(summary, ensure_ascii=False, indent=2))
print("OFFLINE DATASETS PASS ->", OUT)
```

---

## 附录 B：CDN 资源清单生成、完整拉取与独立 CRC 复验脚本（纯标准库）

> **M2.5 更新说明（必读）**：下方附录保留初版脚本原貌以便对照历史证据（其中 `file_crc32` 的 `zlib.crc32(chunk, h)` 参数顺序已修正）。当前正式使用持久工具 **`tools/fetch_m2_assets.py`**，相对初版修复并增加了：
> 1. `--dry-run` **完全只读**（初版在 `--dry-run` 分支之前也会调用 `write_manifest_files` 覆写冻结清单 TSV/JSON）；
> 2. 引入 `work/m2_data/upstream_hash_overrides.json`：对 `version.json` 中哈希过期、CDN 实际字节恒为 `783c922e` 的 `general/head/544303.png` 做显式官方当前字节钉死（SHA-256 + size + CRC32），默认 `--verify-only` 走覆盖清单并同时输出 `hash_source_counts` 与严格 `version.json` 对比，**不修改 `version.json`**；加 `--strict-version-json` 则关闭覆盖、如实报错并退出码 2；
> 3. 支持 `--version-json <路径>` 指定线上最新 `version.json`（如 `work/m2_data/online_version_47515.json`），在非默认路径时跳过 31,055 硬编码行数断言，可实测线上漂移后的 **31,058** 清单（31,057 in-version union + 1 未登记钉死图集）；默认路径仍严格断言 31,054 / 31,055；
> 4. 校验报告额外输出 `hash_source` 分布、`crc_failed_count` 分桶与严格口径对比；另支持 `--verify-all-modes` **单遍读盘**同时生成默认 31,055（`m2_download_report.json`）、线上 31,058（`m2_online_download_report.json`）与严格无覆盖（`m2_strict_version_json_report.json`）三份报告并自动核对预期（本命令自检通过退出 0，单独 `--strict-version-json` 运行失败时退出码为 2）。若直接用附录初版脚本跑 `--verify-only`，会因缺 `head/544303.png`（或哈希为 `783c922e` 不匹配 `5be092d7`）返回 `PASS=false` 与退出码 2。

将下面整段 Python 原样保存为 `/tmp/m2_fetch_assets.py`。支持三种模式（**没有任何“只下一部分”的参数**）：
- `--dry-run`：只生成去重清单并核对基准数量，不访问网络、不下载资源（注：初版此处会覆写清单文件，请用 `tools/fetch_m2_assets.py`）；
- `--workers 10`（默认模式）：复用已有合格文件与 `/workspace/assets_sk` 缓存，拉全其余全部文件，随后自动做全量独立复验；
- `--verify-only`：不联网、不下载，只对 `/workspace/assets_m2` 中全量 31,055 个目标文件逐个重新计算哈希，输出四项硬指标并写报告。

```python
#!/usr/bin/env python3
import argparse
import csv
import hashlib
import json
import os
import shutil
import subprocess
import time
import urllib.request
import zlib
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

CDN_BASE = "https://web.sanguosha.com/10/pc/"
REFERER = "https://web.sanguosha.com/10/pc/"
VER_JSON = Path("/workspace/work/m0/version.json")
DEFAULT_RES = Path("/workspace/work/m0/default.res.json")
DEST_ROOT = Path(os.environ.get("M2_ASSET_ROOT", "/workspace/assets_m2"))
SK_CACHE = Path("/workspace/assets_sk")
WORK_DIR = Path(os.environ.get("M2_WORK_DIR", "/workspace/work/m2_data"))

EXPECTED_IN_VERSION_UNION = 31054
EXPECTED_TOTAL_WITH_PINNED = 31055

# 该图集 meta.image 必需的配套 PNG：CDN 真实存在但不在 version.json，哈希为本文编写时实测钉死
PINNED_EXTRA = [
    {
        "version_key": "res/assets/newStyleWindow/generalSkin/generalSkinImage.png",
        "url": CDN_BASE + "res/assets/newStyleWindow/generalSkin/generalSkinImage.png",
        "expected_crc32": "c1b5a877",
        "expected_size": 663094,
        "expected_sha256": "8cc7cdc80b390ca5c921f3ddc4d823c3f757f7f666f5e4940044a321d18d07d9",
        "hash_source": "pinned_official_cdn_unmanifested",
        "tags": "B1",
    }
]


def load_json(p):
    with open(p, "r", encoding="utf-8") as f:
        return json.load(f)


def crc32_hex_bytes(b):
    return f"{zlib.crc32(b) & 0xffffffff:08x}"


def file_crc32(path):
    h = 0
    with open(path, "rb") as f:
        while True:
            chunk = f.read(1024 * 1024)
            if not chunk:
                break
            h = zlib.crc32(chunk, h)
    return f"{h & 0xffffffff:08x}"


def expected_crc_norm(raw_hex):
    return f"{int(raw_hex, 16):08x}"


def target_path(key):
    # key 都以 res/ 开头，拼到 DEST_ROOT 下保持原相对目录
    return DEST_ROOT / key


def build_manifest():
    v = load_json(VER_JSON)
    cfg = load_json(DEFAULT_RES)
    rmap = {r["name"]: r for r in cfg["resources"]}
    gmap = {g["name"]: g for g in cfg["groups"]}

    tags = {k: set() for k in v}
    group_names = [
        "NSGeneralWindow",
        "NSGeneralSkinWindow",
        "NSGeneralSkinInfo",
        "generalSkinCollect",
        "newStyleUserSetting",
    ]
    for gn in group_names:
        g = gmap.get(gn)
        assert g is not None, f"group missing in default.res.json: {gn}"
        for raw_k in [s.strip() for s in g.get("keys", "").split(",") if s.strip()]:
            r = rmap.get(raw_k) or rmap.get(raw_k + "_atlas")
            assert r is not None, f"unresolved group key: {gn} -> {raw_k}"
            vk = "res/" + r["url"]
            if vk in v:
                tags[vk].add("B1")
            if vk.endswith(".atlas"):
                png = vk[:-len(".atlas")] + ".png"
                if png in v:
                    tags[png].add("B1")
            if vk.endswith(".sk"):
                for ext in (".png", ".atlas"):
                    cand = vk[:-len(".sk")] + ext
                    if cand in v:
                        tags[cand].add("B1")

    prefix_map = {
        "B2": [
            "res/assets/runtime/window/skinCollect/",
            "res/assets/animate/generalSkin/",
            "res/assets/animate/generalWindow/",
        ],
        "B3": [
            "res/assets/runtime/general/head/",
            "res/assets/runtime/general/window/",
            "res/assets/runtime/general/big/static/",
            "res/assets/runtime/general/seat/static/",
        ],
        "B4": ["res/assets/runtime/general/big/dynamic/"],
        "B5": [
            "res/assets/runtime/voice/skin/",
            "res/assets/runtime/voice/skinDescAudio/",
        ],
    }
    for tag, prefixes in prefix_map.items():
        for k in v:
            if any(k.startswith(p) for p in prefixes):
                tags[k].add(tag)

    rows = []
    in_ver_set = set()
    for k in sorted(v):
        if not tags[k]:
            continue
        in_ver_set.add(k)
        vh = v[k]
        rows.append({
            "version_key": k,
            "url": CDN_BASE + k + "?v=" + vh,
            "fallback_url": CDN_BASE + k,
            "expected_crc32": expected_crc_norm(vh),
            "expected_size": 0,
            "expected_sha256": "",
            "hash_source": "version.json",
            "tags": "|".join(sorted(tags[k])),
        })

    for extra in PINNED_EXTRA:
        assert extra["version_key"] not in in_ver_set, "pinned extra unexpectedly appeared in version.json"
        row = dict(extra)
        row["fallback_url"] = row["url"]
        rows.append(row)
        tags[row["version_key"]] = set(row["tags"].split("|"))

    rows.sort(key=lambda r: r["version_key"])
    assert len(in_ver_set) == EXPECTED_IN_VERSION_UNION, (
        f"in-version union drift: {len(in_ver_set)} != {EXPECTED_IN_VERSION_UNION}"
    )
    assert len(rows) == EXPECTED_TOTAL_WITH_PINNED, (
        f"total manifest drift: {len(rows)} != {EXPECTED_TOTAL_WITH_PINNED}"
    )
    return rows


def write_manifest_files(rows):
    WORK_DIR.mkdir(parents=True, exist_ok=True)
    mpath = WORK_DIR / "m2_download_manifest.tsv"
    cols = [
        "version_key", "url", "expected_crc32", "expected_size", "expected_sha256", "hash_source", "tags",
    ]
    with open(mpath, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, delimiter="\t", extrasaction="ignore")
        w.writeheader()
        w.writerows(rows)

    subset_counts = {}
    for t in ("B1", "B2", "B3", "B4", "B5"):
        subset_counts[t] = sum(1 for r in rows if t in r["tags"].split("|"))
    subset_counts["B1_version_manifest_only"] = sum(
        1 for r in rows if r["hash_source"] == "version.json" and "B1" in r["tags"].split("|")
    )
    local_sk_intersect = sum(1 for r in rows if (SK_CACHE / r["version_key"]).is_file())
    plan = {
        "total_manifest_unique_files": len(rows),
        "subset_counts_tag_membership_overlapping": subset_counts,
        "overlap_note": "B1 与 B2 重叠 10 个文件（5 个 .sk 与 5 个同名 .png）；其余子集互不相交。总数必须看去重后的 total_manifest_unique_files。",
        "local_assets_sk_cache_intersection": local_sk_intersect,
        "dest_root": str(DEST_ROOT),
        "manifest_tsv": str(mpath),
    }
    with open(WORK_DIR / "m2_manifest_plan.json", "w", encoding="utf-8") as f:
        json.dump(plan, f, ensure_ascii=False, indent=2)
    return plan


def body_verified(body, row, headers):
    if not body:
        return False, "empty body"
    clen = headers.get("Content-Length") if headers else None
    if clen is not None and clen.isdigit() and int(clen) != len(body):
        return False, f"Content-Length {clen} != actual {len(body)}"
    exp_crc = row["expected_crc32"]
    got_crc = crc32_hex_bytes(body)
    if got_crc != exp_crc:
        return False, f"crc32 mismatch got {got_crc} expected {exp_crc}"
    if row.get("expected_size") and len(body) != int(row["expected_size"]):
        return False, f"size mismatch got {len(body)} expected {row['expected_size']}"
    if row.get("expected_sha256"):
        got_sha = hashlib.sha256(body).hexdigest()
        if got_sha != row["expected_sha256"]:
            return False, f"sha256 mismatch got {got_sha} expected {row['expected_sha256']}"
    return True, ""


def process_one(row):
    key = row["version_key"]
    dst = target_path(key)
    dst.parent.mkdir(parents=True, exist_ok=True)

    # 1) 目标已存在且哈希合格：直接复用（支持中断后安全重跑）
    if dst.is_file():
        if file_crc32(dst) == row["expected_crc32"]:
            if not row.get("expected_size") or dst.stat().st_size == int(row["expected_size"]):
                if not row.get("expected_sha256") or hashlib.sha256(dst.read_bytes()).hexdigest() == row["expected_sha256"]:
                    return key, "reused_existing", "", dst.stat().st_size

    # 2) 复用任务 A 的只读 assets_sk 缓存（先验证源缓存 CRC，再复制过去，绝不修改源文件）
    src_sk = SK_CACHE / key
    if src_sk.is_file() and file_crc32(src_sk) == row["expected_crc32"]:
        tmp_copy = dst.with_name(dst.name + ".copytmp." + str(os.getpid()))
        try:
            shutil.copy2(src_sk, tmp_copy)
            os.replace(tmp_copy, dst)
            if file_crc32(dst) == row["expected_crc32"]:
                return key, "reused_assets_sk", "", dst.stat().st_size
        finally:
            if tmp_copy.exists():
                tmp_copy.unlink()

    # 3) CDN 完整下载（最多 5 次尝试，双 URL 轮换；无体积上限、无跳过）
    last_err = ""
    for attempt in range(5):
        url = row["url"] if attempt % 2 == 0 else row.get("fallback_url", row["url"])
        try:
            req = urllib.request.Request(url, headers={"Referer": REFERER})
            with urllib.request.urlopen(req, timeout=90) as resp:
                status = resp.getcode()
                headers = dict(resp.headers.items())
                body = resp.read()
            if status != 200:
                last_err = f"http status {status}"
            else:
                ok, why = body_verified(body, row, headers)
                if ok:
                    part = dst.with_name(dst.name + ".part")
                    with open(part, "wb") as f:
                        f.write(body)
                    os.replace(part, dst)
                    return key, "downloaded", "", len(body)
                last_err = why
        except Exception as exc:
            last_err = repr(exc)
        time.sleep(2 ** attempt)

    part = dst.with_name(dst.name + ".part")
    if part.exists():
        try:
            part.unlink()
        except OSError:
            pass
    return key, "failed", last_err, 0


def run_downloads(rows, workers):
    DEST_ROOT.mkdir(parents=True, exist_ok=True)
    free_b = shutil.disk_usage(str(DEST_ROOT)).free
    print(f"[preflight] disk free bytes = {free_b:,} ({free_b / 1024**3:.2f} GiB)")
    try:
        subprocess.run(["df", "-h", "/workspace"], check=False)
    except Exception:
        pass
    if free_b < 15 * 1024 ** 3:
        raise SystemExit("可用磁盘空间低于 15 GiB 安全线，按红线停止，请报告用户决定分批方案（禁止自行砍文件）。")

    t0 = time.time()
    status_rows = []
    counts = {"downloaded": 0, "reused_existing": 0, "reused_assets_sk": 0, "failed": 0}
    with ThreadPoolExecutor(max_workers=workers) as ex:
        futs = {ex.submit(process_one, r): r for r in rows}
        for i, fut in enumerate(as_completed(futs), 1):
            key, st, err, nbytes = fut.result()
            counts[st] = counts.get(st, 0) + 1
            status_rows.append({"version_key": key, "status": st, "bytes": nbytes, "error": err})
            if i % 500 == 0 or i == len(rows):
                print(f"[progress] {i}/{len(rows)} counts={counts} elapsed={time.time() - t0:.1f}s", flush=True)

    with open(WORK_DIR / "m2_download_items.tsv", "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=["version_key", "status", "bytes", "error"], delimiter="\t")
        w.writeheader()
        w.writerows(sorted(status_rows, key=lambda r: r["version_key"]))
    return counts


def verify_all(rows):
    per_file = {}
    actual_present = 0
    total_bytes = 0
    crc_passed = 0
    missing_count = 0
    crc_failed_count = 0

    for r in rows:
        p = target_path(r["version_key"])
        present = p.is_file()
        ok = False
        size = 0
        if present:
            actual_present += 1
            size = p.stat().st_size
            total_bytes += size
            got_crc = file_crc32(p)
            ok = (got_crc == r["expected_crc32"])
            if r.get("expected_size"):
                ok = ok and (size == int(r["expected_size"]))
            if ok and r.get("expected_sha256"):
                ok = (hashlib.sha256(p.read_bytes()).hexdigest() == r["expected_sha256"])
        if not present:
            missing_count += 1
        elif ok:
            crc_passed += 1
        else:
            crc_failed_count += 1
        per_file[r["version_key"]] = (present, ok, size)

    # UI 图集 meta.image 配套贴图完整性检查（Laya JSON atlas）
    atlas_companion_missing = []
    ui_atlases = sorted({
        r["version_key"] for r in rows if r["version_key"].endswith(".atlas") and "B1" in r["tags"].split("|")
    })
    for ak in ui_atlases:
        ap = target_path(ak)
        if not ap.is_file():
            continue
        try:
            obj = json.loads(ap.read_text(encoding="utf-8"))
        except Exception:
            continue
        imgs = (obj.get("meta") or {}).get("image", [])
        if isinstance(imgs, str):
            imgs = [imgs]
        for im in imgs:
            comp_key = ak.rsplit("/", 1)[0] + "/" + im
            if not target_path(comp_key).is_file():
                atlas_companion_missing.append({"atlas": ak, "missing_companion_key": comp_key})

    subset_stats = {}
    for t in ("B1", "B2", "B3", "B4", "B5"):
        sub = [r for r in rows if t in r["tags"].split("|")]
        subset_stats[t] = {
            "scope_total_files": len(sub),
            "actual_files": sum(1 for r in sub if per_file[r["version_key"]][0]),
            "crc_passed": sum(1 for r in sub if per_file[r["version_key"]][1]),
            "missing_count": sum(1 for r in sub if not per_file[r["version_key"]][0]),
        }

    ok_all = (
        actual_present == len(rows)
        and crc_passed == len(rows)
        and missing_count == 0
        and crc_failed_count == 0
        and len(atlas_companion_missing) == 0
    )
    report = {
        "PASS": ok_all,
        "total_manifest_files": len(rows),
        "actual_files": actual_present,
        "total_bytes": total_bytes,
        "crc_passed": crc_passed,
        "missing_count": missing_count,
        "crc_failed_count": crc_failed_count,
        "atlas_companion_missing": atlas_companion_missing,
        "manifest_unmanifested_pinned_files": [r["version_key"] for r in rows if r["hash_source"] != "version.json"],
        "subset_stats_overlapping_tags": subset_stats,
        "dest_root": str(DEST_ROOT),
    }
    WORK_DIR.mkdir(parents=True, exist_ok=True)
    with open(WORK_DIR / "m2_download_report.json", "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    return report


def print_report_brief(rep):
    print("==================== M2 RESOURCE VERIFICATION ====================")
    print(f"实际文件数 (actual_files)      : {rep['actual_files']:,}")
    print(f"总字节数 (total_bytes)         : {rep['total_bytes']:,} B ({rep['total_bytes'] / 1024**2:.2f} MiB)")
    print(f"校验通过数 (crc_passed)        : {rep['crc_passed']:,}")
    print(f"缺失数   (missing_count)       : {rep['missing_count']:,}")
    print(f"哈希不匹配数 (crc_failed_count): {rep['crc_failed_count']:,}")
    print(f"UI图集缺配套贴图数             : {len(rep['atlas_companion_missing']):,}")
    print(f"总清单文件数                   : {rep['total_manifest_files']:,}")
    print(f"PASS = {rep['PASS']}")


def main():
    ap = argparse.ArgumentParser(description="M2 B1-B5 full-scope asset fetch & CRC32 verifier (no partial download option).")
    g = ap.add_mutually_exclusive_group()
    g.add_argument("--dry-run", action="store_true", help="only build manifest and check baseline counts; no network, no downloads")
    g.add_argument("--verify-only", action="store_true", help="only verify all manifest files on disk and write report; no network")
    ap.add_argument("--workers", type=int, default=10, help="concurrent download threads (default 10; do not use extreme values)")
    args = ap.parse_args()

    rows = build_manifest()
    plan = write_manifest_files(rows)
    if args.dry_run:
        print(json.dumps(plan, ensure_ascii=False, indent=2))
        print("DRY-RUN PASS: manifest generated, zero files downloaded.")
        return

    if not args.verify_only:
        run_downloads(rows, max(1, min(args.workers, 32)))

    rep = verify_all(rows)
    print_report_brief(rep)
    if not rep["PASS"]:
        raise SystemExit(2)


if __name__ == "__main__":
    main()
```
