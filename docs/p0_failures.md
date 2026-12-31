# P0 全量反编译失败清单与验收统计

## 1. 最终验收结论

| 验收项 | 结果 |
|---|---|
| `game_dec.zip` 全量 9,487 个模块 → `work/p1/lua/*.lua` | **9,487 / 9,487 成功（100%）**，文件数精确 9,487；其中 16 个模块原始字节码仅 1 条 `RETURN`（60 B 空模块），对应合法 0 字节 `.lua` 文件 |
| `config_dec.zip` 全量 478 个模块 → `work/p1/lua_config/*.lua` | **478 / 478 成功（100%）**，无空文件 |
| `launcher_dec.zip` 120 个模块 → `work/p1/lua_launcher/*.lua` | **120 / 120 成功（100%）**（`uaQ` 缺前 2 字节问题由 `lua_undump.py` 自动补齐 `\x1bL` 解决） |
| 随机 100 抽样硬门（种子 2026） | **100 / 100 = 100%**（要求 ≥90%） |
| **最终失败模块清单** | **0 个失败（无失败条目）** |
| 非空输出中 unluac 局部块降级残留（`-- fail` / `unluac.decompile`） | **0 个文件** |

## 2. 过程中发现并彻底解决的 3 个非阻塞问题（留档备查）

1. **字符串长度误读 1 字节（自研解析器问题，已修复）**
   - 早期自写解析器按 `take(n-1)` 读 `TString`，而标准 Lua 5.1 `LoadString` 读取 `n` 字节（含结尾 `\0`），导致常量区后偏移错位 1 字节。修正后抽样 570 个 chunk 全部精确读到文件末尾（0 残留字节）。
2. **超大 `SETLIST C=0` 后的 32 位块号数据字被误识别为 `opcode=38`（`lua_undump.py` 问题，已修复）**
   - 影响模块：`app.config.DropConfig`（4,344,885 B）、`app.config.GameItemConfig`（11,751,210 B）、`app.config.sgs_drop_item_conf`（7,061,923 B）。
   - 这 3 个模块包含超长列表字面量，`SETLIST` 的 9 位 C 字段溢出为 0，编译器在下一槽位写入原始 32 位整数块号（如 `0x200, 0x201...`），其低 6 位恰好出现 0..33（包含 38、31 等），原转换器对其做了 opcode 重映射导致数据被改写。
   - 修复：`tools/lua_undump.py` 检测到标准 `OP_SETLIST(34)` 且 `C==0` 时，原样写入下一 32 位字不映射。
3. **unluac 1.2.2.155 上游源码在 `handleBranches` 漏跳过 `SETLIST C=0` 数据行（unluac bug，已打补丁重编译）**
   - 现象：上述 3 个巨型模块在补全数据字透传后仍抛 `java.lang.IllegalStateException`，栈顶 `unluac.decompile.Decompiler.handleBranches(Decompiler.java:836)`（`case FORLOOP:` 保护性报错）。
   - 根因：unluac 在语句生成阶段（`Decompiler.java:365`）对 `SETLIST C==0` 标记了 `skip[line+1]=true`，但在控制流分析 `handleBranches`（第 646–1290 行）中**没有对应的 `case SETLIST` 处理**，导致数据字 `0x21f`（低 6 位=31 标准 `FORLOOP`）进入 `case FORLOOP` 分支报错。
   - 补丁：在 `handleBranches` 主循环（`for(int line = 1; ...)` 内、`if(!skip[line])` 之前）插入：
     `if(code.op(line) == Op.SETLIST && code.C(line) == 0) skip[line + 1] = true;`
   - 补丁源码位置：`/opt/lua-tools/unluac-src/src/unluac/decompile/Decompiler.java`；重编译后打包的可用 jar 已备份至 **`tools/unluac-patched.jar`**（与 `/opt/lua-tools/unluac.jar` 内容一致）。重跑后 3 个模块全部成功，分别生成 228,177 行 / 545,596 行 / 461,630 行的 Lua 数据源码。

## 3. 16 个合法 0 字节输出模块名单（非失败）

以下 16 个模块在 `game_dec.zip` 中本身就是 60 B 的空 Lua chunk（仅返回空结果），因此反编译源码为 0 字节：
`app.cfg.SpriteAniFrame`、`app.looter.module.TitleData`、`app.manager.login.DobestLogin`、`app.manager.tactics.guide.TacticsGuideMsgCfg`、`app.manager.tactics.guide.TacticsGuideMsgCfgPublish`、`app.manager.tactics.guide.TacticsGuideMsgCfgShu`、`app.manager.tactics.guide.TacticsGuideNodeCfgPublish`、`app.manager.tactics.guide.TacticsGuideNodeCfgShu`、`app.module.cribug.CribugWenYaoData`、`app.module.sbfm.ReadMe`、`app.ScreenBangUpdate`、`app.spriteAdv.skill.passive.BasePassiveSkill`、`app.view.game.dlg.SkillBtnSelWindow`、`app.view.general.views.SkinScrollListView`、`app.view.nationalLeague.NLGeneralBookNode`、`app.view.year.year2022.Double11LeftTabListView`。

## 4. 复现方式

- 转换单个文件：`python3 tools/lua_undump.py input.luac -o output.luac`
- 批量反编译工具：`tools/unluac-patched.jar`（用法：`java -jar tools/unluac-patched.jar <std.luac>`，可执行单文件验证；大批量建议走 Java 端 `unluac.Main.decompile(in,out)` 单 JVM 调用）。
