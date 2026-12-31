# P0 定制 Lua 5.1 字节码格式还原报告（先证据后动手）

> 分析对象：`libcocos2dlua.so`（armeabi-v7a，`work/e0/libs/libcocos2dlua.so`，ELF 32-bit ARM Thumb）与三个已解密 ZIP（`launcher_dec.zip`、`game_dec.zip`、`config_dec.zip`）。
> 结论：**Proto 字段序列化布局 100% 等于标准 Lua 5.1 `lundump.c`，没有任何自定义字段重排或加密**；之前的“失同步”由两个原因造成：
> 1. 解析脚本误将字符串 `size_t n` 当成不含终止符（只读 `n-1` 字节），实际 Lua 5.1 存储与读取的是 **`n` 字节（含结尾 `\x00`）**，导致常量区后所有 int 偏移错位 1 字节（表现为 `0x100400` 等左移 8 位的整数）；
> 2. 字节码低 6 位 **opcode 编号被游卡重排**（指令位域 `POS_A=6, POS_B=23, POS_C=14, SIZE_OP=6` 与标准完全一致，但 opcode 值映射表被调换），外加超大 `SETLIST` 的下一条伪数据字（`OP_EXTRAARG` 等价物）被误当作指令。

---

## 1. 文件头 12 字节逐字节对照（附样本字节）

抽样：`launcher_dec.zip` 最小 `launcher.framework.global`（68 B）、`game_dec.zip` 最小 `app.cfg.SpriteAniFrame`（60 B）、最大 `app.net.MsgConfig`（1,097,932 B）、`config_dec.zip` `app.config.spellEx`（119 B）。

| 字节偏移 | 实测字节 | 标准 Lua 5.1 期望值 | 含义 | 结论 |
|---:|---|---|---|---|
| 0–3 | `1b 4c 75 61` | `1b 4c 75 61` | 签名 `\x1bLua` | 一致 |
| 4 | `51` | `51` | 版本 Lua 5.1 | 一致 |
| 5 | `00` | `00` | format 0 | 一致 |
| 6 | `01` | `01` | 小端 | 一致 |
| 7 | `04` | `04` | `sizeof(int)=4` | 一致 |
| 8 | `04` | `04`（ARM32 Android 为 4） | `sizeof(size_t)=4` | 一致（注意不是 x86_64 的 8） |
| 9 | `04` | `04` | `sizeof(Instruction)=4` | 一致 |
| 10 | `08` | `08` | `sizeof(lua_Number)=8`（double） | 一致 |
| 11 | `00` | `00` | `lua_Number` 非整型（integral=0） | 一致 |

**头后字段（以 `app.config.spellEx` 119 B 实测字节位置为例）**：
- 偏移 `12..15`：`00 00 00 00` = source `TString` 的 `size_t n = 0`（NULL 字符串，占 4 字节）；
- 偏移 `16..19`：`00 00 00 00` = `linedefined = 0`；`20..23`：`00 00 00 00` = `lastlinedefined = 0`；
- 偏移 `24..27`：`00 00 02 02` = `nups=0`、`numparams=0`、`is_vararg=2`、`maxstacksize=2`（各 1 字节，与标准 5.1 `DumpFunction` 顺序一致）；
- 偏移 `28..31`：`05 00 00 00` = `sizecode = 5`；
- 偏移 `32..51`：5 条 32 位指令（`0x00004021, 0x00000061, 0x8000401e, 0x0100000a, 0x0080000a`）；
- 偏移 `52..55`：`01 00 00 00` = `sizek = 1`；`56`：`04`（`LUA_TSTRING=4`）；`57..60`：`06 00 00 00`（`size_t n = 6`）；`61..66`：`53 70 65 6c 6c 00` = `"Spell\x00"` **6 字节含 NUL**；
- 偏移 `67..70`：`00 00 00 00` = `sizep = 0`（紧随常量数组之后，标准 `LoadConstants` 内部顺序）；
- 偏移 `71..74`：`05 00 00 00` = `sizelineinfo = 5`；`75..94`：5 个 int 行号（`2,3,4,6,6`）；
- 偏移 `95..98`：`01 00 00 00` = `sizelocvars = 1`；`99..102`：`size_t n=4`，`103..106`：`"cfg\x00"`，`107..110`：`startpc=3`，`111..114`：`endpc=4`；
- 偏移 `115..118`：`00 00 00 00` = `sizeupvalues = 0`。**总长度恰好 119 字节**。

### launcher 模块“少前 2 字节”的真相
`launcher_dec.zip` 内 120 个条目以 `75 61 51`（`uaQ`）开头（第 1 字节起就是 `\x1bL` 之后的部分），补齐 `b"\x1bL"` 后即为完整标准头 `1b 4c 75 61 51 ...`；`game.zip` 与 `config.zip` 的条目则直接带完整 `1b 4c 75 61` 头。`tools/lua_undump.py` 在 `Reader.__init__` 自动检测 `data.startswith(b"uaQ")` 并补 `b"\x1bL"`。

---

## 2. 反汇编定位解释器与 opcode 解码规则（libcocos2dlua.so armv7）

`luaV_execute` 在动态符号表中未导出，由 `lua_resume`（导出符号 VA `0x42d231`）调用链定位：`lua_resume` → `0x42cad8`（`luaD_rawrunprotected`）→ `resume` 内层 `0x42d180` → `luaD_precall`（`0x42ceb0`）→ 尾跳 **`0x435094`（`luaV_execute` 主循环）**。

| 反汇编地址 | 机器指令（助记符） | 证明的事实 |
|---|---|---|
| `0x435160` | `ubfx sl, fp, #6, #8` | 寄存器参数 **A 位于 bits 6–13**（与标准一致，`fp` 存当前 32 位指令字） |
| `0x435164` | `and r2, fp, #0x3f` | **opcode 位于 bits 0–5（`insn & 0x3f`）**（位置标准） |
| `0x435174` | `cmp r2, #0x25` | 合法 opcode 上界为 **37（`0x25`）**，共 38 个 |
| `0x435176` | `bhi #0x4351de` | 若 opcode > 37 直接跳回取指循环头（伪指令/非执行字跳过点） |
| `0x435178` | `tbh [pc, r2, lsl #1]` | Thumb 半字偏移跳转表，表基址 = `(0x435178+4) & ~3 =` **`0x43517c`**（38 个 `uint16` 偏移，目标地址 = `0x43517c + off[i]*2`） |
| `0x4355da` / `0x4351f4`（`new_op=5` 分支，目标 `0x4351ec`） | `lsr r3, fp, #0xe`（Bx=bits 14–31）+ `add.w r1, r7, r3, lsl #4`（`r7`=常量表 K）后 `ldrd/strd` 拷贝 | **`new_op=5` = 标准 `OP_LOADK`（1）** |
| `0x4358c2`（`new_op=10` 分支目标） | 函数收尾调用序列，且全量统计 3,133/3,133 个函数最后一条指令 `insn & 0x3f` 均为 `10` | **`new_op=10` = 标准 `OP_RETURN`（30）** |

### 2.1 `luaP_opmodes` 重排数组铁证
- 文件偏移 **`0x8dc570`** 起连续 38 字节为 `luaP_opmodes` 表，其**多重集与官方 Lua 5.1.5 `luaP_opmodes` 38 字节多重集 38/38 完全相等**，但顺序被重排（例如索引 36 为 `0x22` 对应唯一 `OP_JMP`；索引 7 为 `0x51` 对应唯一 `OP_CLOSURE`；索引 29 为 `0x14` 对应唯一 `OP_SETLIST`；索引 31 为 `0x84` 对应唯一 `OP_TFORLOOP`）。
- 注意：文件中另有一处按标准顺序排列的字符串表（`MOVE\0LOADK...` 位于文件偏移 `0x8ba300`，指针表位于 `0xa36a7c`），它**不反映 VM switch 的真实 opcode 索引**，曾被早期排查误导，现已以 TBH 跳转表分支体反汇编为准完成校正。

### 2.2 完整的 38 项 opcode 重排映射表（`new_op` 字节码值 → 标准 Lua 5.1 opcode）

| new_op | 标准名（std 编号） | 锁定证据（case 目标 / 指令地址 / 关键指令或约束） |
|---:|---|---|
| 0 | TESTSET (27) | case `0x4357ac`：从 `B`（`lsr #0x17`）取 `R(B)` 测布尔，不等则将 `R(B)` 拷入 `ra`（`0x4357d8` `strd` 到 `[r5]`） |
| 1 | GETGLOBAL (5) | case `0x435224`：读 closure env 表（`[sp,#0x18]`），以 `K[Bx]` 为 key 走 `0x435348` `luaV_gettable` |
| 2 | LOADBOOL (2) | mode `0x54`；统计 B、C 取值 100% 落在 `{0,1}` |
| 3 | EQ (23) | case `0x435648`：比较类型标签后 `bl #0x434ede`（值相等判定），结果与 `C` 比较后跳过 JMP（后续指令为 `JMP(36)` 比例 5564/5574） |
| 4 | GETTABLE (6) | case `0x43523e`：`R(B)`（B 在 `0x435242` 提取）与 `RK(C)` 直接 `b #0x435348` 表索引 |
| 5 | LOADK (1) | case `0x4351ec`：Bx 索引常量表 `r7` 直接拷入 `ra`；`Bx<nk` 比例 1.00 |
| 6 | NOT (19) | case `0x435578`：取 `R(B)` 做 `l_isfalse`（nil/false 分支），布尔结果写 `ra`（`0x43559a`） |
| 7 | CLOSURE (36) | mode `0x51` 在 38 个 opmode 中唯一对应 `CLOSURE`；`opmodes` 数组与统计一致 |
| 8 | FORLOOP (31) | mode `0x62`；被 `new_op=26`（FORPREP）以 `pc+1+sBx` 前向指向（260/269 命中） |
| 9 | MUL (14) | case `0x4353f4`：`0x435434` 指令 `vmul.f64 d7, d6, d7` |
| 10 | RETURN (30) | case `0x4358c2`；3,133/3,133 个 Proto 末尾指令 opcode 均为 10 |
| 11 | CONCAT (21) | mode `0x68` 唯一对应 `CONCAT`；`B<C` 比例 0.99（区间拼接 `[B..C]`） |
| 12 | CALL (28) | case `0x4357e6`：C-1 作为结果数，调 `bl #0x42ceb0`（`luaD_precall`）并按返回值恢复栈顶 |
| 13 | TAILCALL (29) | case `0x43582e`：调 `luaD_precall` 后做尾调用帧复用（`0x435858` 起搬移调用帧、回收闭包）；C 统计恒为 0 |
| 14 | LEN (20) | case `0x4355a0`：type==4(string) 调 `0x433d98` 取字符串长度，type==5(number/表分支) 做浮点转换/长度处理（`#` 运算） |
| 15 | MOVE (0) | case `0x4351e2`：`lsr r3, fp, #0x17` 取 `R(B)` 原样 `ldrd/strd` 拷入 `ra`；高频（20,688 次/抽样） |
| 16 | SETGLOBAL (7) | mode `0x31` 唯一对应 `SETGLOBAL`；`Bx` 索引字符串全局名常量（`Bx<nk`=1.00） |
| 17 | SUB (13) | case `0x43539e`：`0x4353de` 指令 `vsub.f64 d7, d6, d7` |
| 18 | ADD (12) | case `0x435352`：`0x43538e` 指令 `vadd.f64 d7, d6, d7` |
| 19 | CLOSE (35) | mode `0x00` 唯一对应 `CLOSE`；B、C 统计恒为 0 |
| 20 | LOADNIL (3) | case `0x435200`：从 `R(B)` 向下循环向寄存器写 0（type=nil）直到 `ra`（`str r2, [r3,#0x18]` 循环） |
| 21 | LE (25) | case `0x4356cc`：`vcmpe.f64` 后 `hi→0, ls→1`（`<=` 语义），字符串分支 `gt→0, le→1`（`0x43572c`） |
| 22 | LT (24) | case `0x435690`：调比较函数 `bl #0x434e88`，与 `A` 比较决定跳 JMP（`<` 语义） |
| 23 | UNM (18) | case `0x43554e`：`0x435560` 指令 `vneg.f64 d7, d7` |
| 24 | MOD (16) | case `0x435492`：`vdiv.f64` + 调 `0x28ad44` 后 `vmls.f64 d9, d7, d8`（`a - floor(a/b)*b` 取模公式） |
| 25 | SETUPVAL (8) | case `0x435280`：将 `ra` 值写入 upvalue 的 `v` 指针目标，并对结果做 GC 写屏障 `bl #0x42e1f2` |
| 26 | FORPREP (32) | mode `0x62`；前向跳转 `pc+1+sBx` 目标为 `new_op=8`（FORLOOP） |
| 27 | TEST (26) | case `0x435786`：直接对 `ra`（`R(A)`）测布尔并与 `C`（`ubfx #0xe,#9`）比较，不拷贝寄存器 |
| 28 | POW (17) | case `0x4354f6`：`ldrd r0,r1` 后 `blx #0x28ae7c`（libm 双参数 `pow`） |
| 29 | SETLIST (34) | mode `0x14` 唯一对应 `SETLIST`；case `0x435a4c` 见 §2.3 对伪数据字的处理 |
| 30 | SETTABLE (9) | mode `0x3c` 唯一对应 `SETTABLE`；巨型配置表键值写入主力指令 |
| 31 | TFORLOOP (33) | mode `0x84` 唯一对应 `TFORLOOP`；`A`、`C` 分布符合迭代循环 |
| 32 | SELF (11) | case `0x435318`：先将 `R(B)` 拷入 `[r5,#0x10]`（即 `R(A+1)`，`0x435326`），再做表索引写 `R(A)` |
| 33 | NEWTABLE (10) | case `0x4352f2`：对 B、C 分别调 `0x42fdf0`（`fb2int` 浮点字节解码）后调 `0x433870` 预分配表数组/hash 尺寸 |
| 34 | DIV (15) | case `0x4354b0` 之后区域：`vdiv.f64` 且无 `vmls`（纯除法 case 索引 34） |
| 35 | GETUPVAL (4) | case `0x435214`：从 LClosure（`[sp,#0x18]`）的 `upvals[B]` 取 `->v` 拷贝到 `ra` |
| 36 | JMP (22) | mode `0x22` 唯一对应 `JMP`；`sBx` 目标落在 `[0, sizecode]` 内比例 100% |
| 37 | VARARG (37) | case `0x435b94`：计算变参个数 `n`，按需调 `0x42cc88` 扩容栈后循环拷贝可变参数到 `ra` 起始区 |

`NEW2STD` 映射表（`new_op` 0..37 顺序的标准编号）已写入 `tools/lua_undump.py`：
`[27, 5, 2, 23, 6, 1, 19, 36, 31, 14, 30, 21, 28, 29, 20, 0, 7, 13, 12, 35, 3, 25, 24, 18, 16, 8, 32, 26, 17, 34, 9, 33, 11, 10, 15, 4, 22, 37]`（经脚本校验为 `0..37` 的双射）。

### 2.3 超大 `SETLIST C=0` 的 32 位伪数据字（不是 opcode 38 的指令）
- 在 3 个巨型配置模块（`app.config.DropConfig`、`app.config.GameItemConfig`、`app.config.sgs_drop_item_conf`）中发现 `SETLIST`（new_op=29）后跟随 `0x00000226` 等数据字，其低 6 位依次为 `0,1,2,...,31,32,33`（值 `0x200, 0x201...`）。
- `SETLIST` case（`0x435a4c`）反汇编：
  - `0x435a50` `ubfx r2, fp, #0xe, #9`（取 C）；
  - `0x435a6a` `cbnz r2, #0x435a74`（若 C≠0 跳过伪数据读取）；
  - `0x435a6c` `ldr.w r2, [r8, #4]`（C==0 时从**下一条指令槽位**读取 32 位字作为块号 `c`）；
  - `0x435a70` `add.w r6, r8, #8`（程序计数器额外前进 4 字节跳过该槽位）；
  - `0x435a7c` `subs r2, #1` 与 `0x435a86` `mla`（`(c-1)*50` 计算起始数组下标）。
- 这与官方 `lua-5.1.5/src/lvm.c:706` `if (c == 0) c = cast_int(*pc++);` 逐行对应。因此 `lua_undump.py` 遇到 `OP_SETLIST`（映射后 std op=34）且 `C==0` 时，**将下一条 32 位字原样透传、不重映射其低 6 位**。同时给 `unluac` 上游源码 `Decompiler.handleBranches` 补打了跳过 `SETLIST C=0` 下一行的补丁（见 `docs/p0_failures.md`）。

---

## 3. P0-4 验收结果与技能模块解读

- **样本模块**：`app.skill.general.zhilanyushu.JueYan`（原始 chunk 3,375 B，反编译源码 124 行，存于 `work/p1/lua/app.skill.general.zhilanyushu.JueYan.lua`）。
- **反编译源码做什么（基于该文件行号）**：
  1. 第 1–10 行：继承 `app.skill.GeneralSkill` 创建技能类 `JueYan`；构造参数 `activeMode = SkillActiveMode.ASK`（**主动询问发动型技能**，第 7 行），`targetCanBeSelf = false`（不能选自己，第 6 行），目标选择器绑定 `app.skill.selector.seat.PinDianTargetSelector`（拼点目标选择器，第 8 行）。
  2. 第 11–26 行：目标数量限制——当自身有手牌（`seat:getHandCardCnt() > 0`，第 13 行）时最少需选 **1 个目标**，否则为 0；`isNeedAsk` 在 `isInTrigger()` 中返回 true（第 19–22 行）；`isTriggerAutoUse` 恒为 true（第 65–67 行）。
  3. 第 27–32 行：**结算状态由服务端消息驱动**——收到 `msg.is_spell` 为真的服务端响应消息时，从 `msg.data` 更新静态数据 `JueYanData`。
  4. 第 33–64 行：从 `JueYanData` 解出三个数值 `damageCnt`（默认 1）、`hpCnt`（默认 1）、`cardCnt`（默认 1），替换技能描述文本中的 `{0}/{1}/{2}` 占位符。
  5. 第 74–109 行：向玩家弹出 3 个选项（文案分别取多语言模板 `TxtJueYanOption1/2/3` 并填入上述三个数值），选项 3 要求自身有手牌且当前目标数恰为 1（第 96–97 行）；玩家点击后通过 `sendData = 1/2/3` 通知服务端（第 80–101 行）。
  - 小结：该模块逻辑完整可读，清晰呈现了**“选择器配置 → 手牌条件判断目标数 → 接收服务端数值参数 → 构造多选一交互选项并回传选项编号”**的流程；具体数值（damageCnt/hpCnt/cardCnt）由服务端下发。

- **量化硬门验收**：
  - 随机 100 个 `game.zip` 模块（固定随机种子 `2026`）：转换 + unluac 反编译成功 **100/100（100%）**，远超 ≥90% 门限；
  - 全量反编译：`game.zip` **9,487** 个模块全部输出到 `work/p1/lua/*.lua`（其中 16 个源模块字节码仅含 `RETURN` 对应 0 字节空源码文件）；`config.zip` **478** 个输出到 `work/p1/lua_config/`；`launcher.zip` **120** 个输出到 `work/p1/lua_launcher/`。**真实失败数 = 0**（详见 `docs/p0_failures.md`）。
  - 应急常量串先行产物：`data/lua_strings.tsv` 共 **10,085 行**（列 1 模块路径，列 2 用 ` | ` 分隔的该模块去重后可读 ASCII/UTF-8 中文字符串）。
