# E3 / E4 离线解密出明文报告（XXTEA 静态重写一次成功）

## 1. 方法与工具落盘

- 算法：容器 = `sign` 前缀 + 标准 XXTEA（`delta = 0x9E3779B9`，小端 uint32 btea 解密，key 补零至 16 字节参与轮密钥调度）。
- 参数（来自 `AppDelegate::applicationDidFinishLaunching` 硬编码，详见 `docs/e1_entry.md`）：
  - `sign = "sgsEpadGsign28k"`（15 字节）
  - `key  = "sgsYpad7Lo0khJf"`（15 字节）
- 可复用脚本：`tools/decrypt_zip.py`（纯 Python 标准库，离线读取本地加密包 → 输出标准 ZIP 并执行 `zipfile.testzip()` 全条目 CRC 校验）。

复现命令（三个加密包均已通过 `tools/extract_entry.py` Range 抽取到 `work/e1/`，外层 CRC32 已核对）：

```bash
python3 tools/decrypt_zip.py work/e1/launcher.zip -o work/e1/launcher_dec.zip
python3 tools/decrypt_zip.py work/e1/game.zip     -o work/e1/game_dec.zip
python3 tools/decrypt_zip.py work/e1/config.zip   -o work/e1/config_dec.zip
```

## 2. 解密验收结果（E3 验收标准：`game.zip` 能列出文件且结构可读）

| 包名 | 外层 Range 拉取字节数 | 解密后 ZIP 大小 | 内部文件条目数 | `zipfile.testzip()` | 解密头 8 字节 |
|---|---:|---:|---:|---|---|
| `launcher.zip` | 331,499 B | 331,478 B | **120** | **None（全部 CRC 通过）** | `PK\x03\x04\x14\x00\x00\x00` |
| `game.zip` | 25,868,447 B | 25,868,428 B | **9,487** | **None（全部 CRC 通过）** | `PK\x03\x04\x14\x00\x00\x00` |
| `config.zip` | 17,366,963 B | 17,366,944 B | **478** | **None（全部 CRC 通过）** | `PK\x03\x04\x14\x00\x00\x00` |

- 独立 CLI 重复运行输出与原内联脚本结果**逐字节一致**（已用 `cmp` 验证）。
- 产物保存在 `work/e1/`（`launcher_dec.zip`、`game_dec.zip`、`config_dec.zip`，及 `launcher_lua/` 解包样例）。按合规约束，仅作本地学习研究，不在 `docs/` 或对话中粘贴官方资源大段内容。

## 3. 明文包内容结构分析（回答 G0 遗留核心疑问）

### 3.1 `game.zip`（9,487 个 Lua 模块，按模块前缀命名空间统计 Top 12）

| 模块前缀 | 模块数量 | 内容性质（依据命名空间与常量字符串判断） |
|---|---:|---|
| `app.view` | 3,856 | UI 视图层模块（按钮、面板、武将相关组件） |
| **`app.skill`** | **3,501** | **武将/技能逻辑模块**（如 `app.skill.*` 下技能实现） |
| `app.module` | 695 | 玩法模块 |
| `app.manager` | 522 | 各类管理器 |
| `app.looter` | 148 | `looter` 玩法子模块（含 `app.looter.module.battle.skill.*` 战斗技能动作类） |
| `app.ui` | 101 | 通用 UI 封装 |
| `app.majiang` | 94 | 内置麻将玩法模块 |
| `hall.business` | 83 | 大厅业务逻辑 |
| `framework.cc` | 50 | quick-cocos 框架代码 |
| `app.spriteSports` | 32 | 跑酷/活动玩法 |
| `app.enum` | 31 | 枚举定义 |
| `app.cfg` / `app.Constant` 等 | 14+ | 客户端常量/样式配置（如 `app.cfg.CfgCard`、`app.cfg.CfgMode`） |

- 抽查 `app.config.achievement` 与技能模块原始字节，可见 **未加密的常量字符串**：
  - 配置字段名：`category`、`level`、`point`、`name`、`title`、`characterId`、`figure`、`gameMode`、`desc`、`picId`、`sortIndex`、`CriteriaEntry` 等；
  - 技能类方法与事件名：`setSkillId`、`setSkillAction`、`onCastStart`、`onCastFinish`、`playEffectTriggerSpine`、`getAttackValue` 等。

### 3.2 `config.zip`（478 个 `app.config.*` 数值配置模块）

- 全部为 `app.config.<名称>` 模块，例如：
  - 武将/卡牌与战斗：`auto_cards`、`auto_general`、`battle_bg`、`game_base_config`（以及配置名相关的 `besiege_general_conf`、`besiege_general_upgrade_conf`）；
  - 活动与奖励：`achievement`、`activity_conf`、`AthleticsSeasonRewardConf`、`besiege_ranking_reward_conf`；
  - 自走棋/塔防/玩法：`auto_chess_card`、`auto_global`、`besiege_*` 系列。
- **结论**：`config.zip` 确实是**明文 Lua 表形式的客户端数值配置全集（478 个配置模块）**，`game.zip` 则包含 **3,501 个 `app.skill` 模块 + 大量 UI/玩法代码**。这直接回答了 G0 的“安卓到底有没有网页端可能拿不全的数据”——**安卓 Cocos Lua 版的 3,501 个 `app.skill` 技能模块和 478 个结构化数值配置是独立于网页 Laya/JS 实现的高价值逻辑资产**（与网页 30MB JS 的覆盖重合度需要做下一步模块级 diff 才能定量，见 TODO）。

## 4. 对 unidbg 手册门限与后续主线的影响

1. **E1 / E3 / E4 目标已全部达成，且未用 unidbg**：静态 XXTEA 解密比仿真执行 `.so` 快几个数量级，且结果 100% 可复现。手册里“E 线花 3–5 天赌解密”的风险已被消除。
2. **G0 结论需更新（重要）**：G0 阶段仅看文件名时无法知道 `game.zip`/`config.zip` 里是什么；现在已证实其内含 **3,501 个 `app.skill` 技能模块与 478 个数值配置模块**。即使美术贴图与语音是网页端更全，**安卓 Lua 技能与配置包值得作为复刻参考源重点研究**。
3. **剩余两类未解密对象（不要混淆）**：
   - **Lua 字节码 → `.lua` 源码**：包已解开，但内部是**定制布局的 Lua 5.1 字节码**（常量字符串明文可读；标准 luac 解析器中途失同步，说明 `Proto` 序列化字段或指令格式被改过）。下一步应对 `libcocos2dlua.so` 中的 `luaU_undump` 做静态对比还原格式，或写定制解析器（TODO）。
   - **`assets/res/new/**` 单个美术/音频/metadata 的自定义 `PK\x03\x04` 容器**：本次解出的 `lib/*.zip` 是代码与配置包，**并没有解开单个贴图/语音/`global-metadata.dat` 的 PK 外壳**（TODO；E 线限制不动 `libil2cpp.so`）。

## 5. 网络流量总账（全程不下载整包复核）

本次会话内全部 APK Range 拉取累计：

| 步骤 | 网络字节（含每次附带读取的中央目录） |
|---|---:|
| A1 中央目录测绘 | 1,733,931 |
| A2 6 类条目抽取（8 文件） | 15,958,233 |
| E0 armv7 5 个 `.so` 抽取 | 7,475,174 |
| `launcher.zip` 单条目抽取 | 1,999,950 |
| `game.zip` + `config.zip` 单条目抽取 | 44,903,912 |
| **合计** | **72,071,200 B ≈ 68.73 MiB（仅占 1,878,250,816 B 整包的 3.838%）** |

## 6. TODO（不确定项，未猜测）

1. 定制 Lua 5.1 luac 格式（解析失同步原因：是 `Proto` 字段顺序改动、额外加密字段还是 opcode 重映射）尚未对照 `luaU_undump` 核实，因此未生成反编译 `.lua` 源码，只验证了 ZIP CRC 与常量字符串可读。
2. `game.zip` 的 3,501 个 `app.skill` 模块与网页 30MB `main.min.js` 中技能实现的对应关系/差异尚未做交叉 diff。
3. `assets/res/new/**` 自定义 `PK` 资源容器及 27 个 `.pb` 的解密函数未定位；不在 E 线约束下去啃 `libil2cpp.so`。
