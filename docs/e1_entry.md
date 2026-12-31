# E1 静态入口与调用链定位报告（unidbg 手册 E0–E1 验收）

> 目标：找到 Java → `.so` 的加载/解密调用链，给出最可能的解密函数（名 / 偏移 / 签名）。
> 实际成果：**不仅定位了函数，还静态提取出硬编码 XXTEA key/sign，并用纯 Python 离线解密 `launcher.zip`、`game.zip`、`config.zip` 三个包全部成功（CRC 100% 通过）。**

## 1. E0 取库与工具验收

- `work/e0/libs/` 下共 **5 个 `.so`**（手册 E0 表格预估“4 个”，因为 `libykbasic*.so` 通配符实际匹配 `libykbasic.so`、`libykbasicE.so`、`libykbasicF.so` 3 个，再加 `libsecsdk.so`、`libcocos2dlua.so`）：
  - 全部经 `tools/extract_entry.py` 按 Range 拉取并校验 **CRC32 与 `usize` 通过**，本步网络流量 7,475,174 B（含中央目录，占整包 0.398%）。
  - `file` 与 `readelf -h` 确认全部为 **`ELF 32-bit LSB shared object, ARM, EABI5`**（`Machine: ARM`，非 ARM64）。`classes.dex` / `classes2.dex` 为 ABI 无关文件，直接复用 A2 已 CRC 校验副本放入 `work/e0/`。
- 工具：apt 安装 `adb 1.0.41`、`apktool 2.7.0`、`aapt`、`binutils 2.42`（readelf/nm/strings）；GitHub 发行包安装 `jadx 1.5.1`；pip 安装 `capstone` + `pyelftools` 用于 ARM32 反汇编与交叉引用扫描（辅助脚本 `work/e1/arm_xref.py`）。
- 全程**未下载 1.75GB 整包、未读取或修改 `libil2cpp.so`**。

## 2. Java → `.so` → 解密函数完整调用链（已逐环静态核实）

### 链路 A：主 Lua 脚本与 `game.zip` / `config.zip` / `launcher.zip` 解密链（**已实测解密成功**）

1. **Java 入口**：
   - Manifest:126 `org.cocos2dx.lua.AppActivity`（继承 `AppActivityBase` → `Cocos2dxActivity`）。
   - `org/cocos2dx/lib/Cocos2dxActivity.java:192`：`System.loadLibrary("cocos2dlua")`（名称来自 Manifest:121 `android.app.lib_name`）。
   - `org/cocos2dx/lua/AppActivity.java:31` 调 `super.onCreate` 触发上述加载。
2. **JNI 入口**：`libcocos2dlua.so`（armv7）导出 `JNI_OnLoad`（符号值 `0x2abf7d`，Thumb 代码地址 `0x2abf7c`）与 46 个 `Java_org_cocos2dx_*` 导出函数。
3. **C++ 启动与密钥硬编码设置**：`AppDelegate::applicationDidFinishLaunching`（`_ZN11AppDelegate29applicationDidFinishLaunchingEv`，armv7 符号 `0x290b25` / 代码 `0x290b24`）：
   - 在 `0x290c38` 处通过虚表 `vptr+0x74` 调用 `cocos2d::LuaStack::setXXTEAKeyAndSign`（已核对 `_ZTVN7cocos2d8LuaStackE` 虚表槽位，确认 `+0x74` 即该函数）：
     - `r1`（key 指针，经 `add r1, pc` 指向 VA **`0x7f5969`**）= 字符串 **`"sgsYpad7Lo0khJf"`**
     - `r2`（key 长度）= **`0xf`（15 字节）**
     - `r3`（sign 指针，经 `add r3, pc` 指向 VA **`0x7f5979`**）= 字符串 **`"sgsEpadGsign28k"`**
     - `[sp]`（sign 长度，指令 `movs r2, #0xf` + `str r2, [sp]`）= **`0xf`（15 字节）**
   - 在 `setXXTEAKeyAndSign`（符号 `0x2afedd` / 代码 `0x2afedc`）函数体内确认参数落位：
     - `r8 = r1` → 存入 `[this+0x20]`，`r6 = r2`（keyLen）→ `[this+0x24]`
     - `r7 = r3` → 存入 `[this+0x28]`，`r5 = [sp,#0x18]`（signLen）→ `[this+0x2c]`
     - `[this+0x1c]` 置 `1`（启用 XXTEA 标志）。
   - 紧接着 `0x290cce` 调用 `LuaStack::loadChunksFromZIP("lib/launcher.zip")`（armv7 符号 `0x2b0751`；字符串 VA `0x7f5993` = `'lib/launcher.zip'`），随后 `0x290cde` 调虚表 `+0x20`（已核对为 `LuaStack::executeString`，符号 `0x2afa9f`）执行字符串 **`"require 'launcher.launcher'"`**（VA `0x7f59a4`）。
4. **ZIP 包解密核心**：
   - `cocos2d::LuaStack::luaLoadChunksFromZIP`（符号 `0x2b053d` / 代码 `0x2b053c`）与 `LuaStack::luaLoadBuffer`（符号 `0x2b03c9` / 代码 `0x2b03c8`）逻辑一致：
     - 若 `[this+0x1c]` 非零，比较缓冲区前 `[this+0x2c]` 字节是否等于 `[this+0x28]`（即 sign `"sgsEpadGsign28k"`）；
     - 匹配则跳过 sign 前缀，调用 **`xxtea_decrypt`** 解密剩余字节，参数为 `r2 = [this+0x20]`（key `"sgsYpad7Lo0khJf"`）、`r3 = [this+0x24]`（keyLen=15）；
     - ZIP 路解密后调 `cocos2d::ZipFile::createWithBuffer`（符号 `0x4e3f59`）枚举内部条目；Lua 加载路调 `luaL_loadbuffer`（`0x42bf61`）。
5. **Lua 内加载主包**（来自已解密 `launcher` 模块常量池字符串）：`launcher.launcher` 执行 `cc.LuaLoadChunksFromZIP("lib/game.zip")` 后 `require("hall.init")`，与上述同一条 `LuaStack` XXTEA 链。

### 候选函数清单（E1 验收要求：名称 / 偏移 / 签名 / 证据）

| 优先级 | 函数（demangled） | mangled / 导出名 | armv7 偏移（含 Thumb LSB） | 推断签名（C++） | 验证状态 |
|---|---|---|---|---|---|
| **1（已离线验证）** | `xxtea_decrypt` | `_Z13xxtea_decryptPhjS_jPj` | **`0x32b8dd`**（代码 `0x32b8dc`） | `unsigned char* xxtea_decrypt(unsigned char* data, unsigned int data_len, unsigned char* key, unsigned int key_len, unsigned int* ret_len)` | **已用 Python 等价实现解密 3 个 ZIP，`testzip()` 全过**（参数顺序由调用点寄存器 `r0=data, r1=len, r2=key, r3=key_len, [sp]=ret_len` 核实） |
| **2（已离线验证）** | `cocos2d::LuaStack::setXXTEAKeyAndSign` | `_ZN7cocos2d8LuaStack18setXXTEAKeyAndSignEPKciS2_i` | **`0x2afedd`**（代码 `0x2afedc`） | `void setXXTEAKeyAndSign(const char* key, int keyLen, const char* sign, int signLen)` | 虚表槽 `+0x74` 核对 + 反汇编成员偏移核对 + 解密实测通过 |
| 3（同链路高层入口） | `cocos2d::LuaStack::luaLoadBuffer` | `_ZN7cocos2d8LuaStack13luaLoadBufferEP9lua_StatePKciS4_` | `0x2b03c9` | `int luaLoadBuffer(lua_State* L, const char* chunk, int size, const char* chunkName)` | 静态反汇编核实 sign 比较 + `xxtea_decrypt` + `luaL_loadbuffer` |
| 4（同链路 ZIP 加载） | `cocos2d::LuaStack::luaLoadChunksFromZIP` | `_ZN7cocos2d8LuaStack20luaLoadChunksFromZIPEP9lua_State` | `0x2b053d` | Lua CFunction `int (lua_State*)`（Lua 侧名 `loadChunksFromZIP`） | 反汇编核实 sign → XXTEA → `ZipFile::createWithBuffer` |
| 5（辅助 Lua 单文件接口） | `cocos2d::HelperFunc::getFileData` | `_ZN7cocos2d10HelperFunc11getFileDataEPKcS2_Pm` | `0x3935c5` | `unsigned char* HelperFunc::getFileData(const char* filename, const char* mode, unsigned long* size)` | 反汇编核实内部也调 `getXXTEAKey/Sign` 与 `xxtea_decrypt`（调用点 `0x393664`） |

### 其它 E0 库排除（对应手册 §4“关键判读”）

- `libykbasic.so`（armv7 符号 `JNI_OnLoad` @ `0x65241`）：有 2 个 `Java_com_game_secure_NativeLib_*` 导出与 AES 符号、`_Z7encryptP7_JNIEnvP11_jbyteArray`，以及 `ptrace`/`TracerPid:` 反调试字符串。它是游卡**风控/安全 SDK**（`InnerUtils` 动态 RegisterNatives），不是资源容器主解密链。
- `libsecsdk.so`（`JNI_OnLoad` @ `0x9e38`）：无 `Java_*` 导出，为 MSA OAID SDK 的 `Utils.rL` 方法包装器（见 `docs/a2_shell.md`），手册判断“不是解密入口，别硬啃”成立。
- `libykbasicE.so` / `libykbasicF.so`：分别对应 `com.yoka.logsys`（日志）与 `com.yoka.fingerprint`（指纹）。

## 3. E2（unidbg 仿真）执行决策说明（如实说明，未跑不冒充）

- 手册路线是 E1 → E2（unidbg 调通）→ E3（出明文），E2 两天不通转 E4（静态重写算法）。
- 本次在 **E1 静态阶段直接拿到了硬编码 key/sign 与完整算法参数**，因此直接采用纯 Python 重写 XXTEA（`tools/decrypt_zip.py`）离线解出了全部三个目标 ZIP（E3 验收直接达成），**无需耗费数小时搭建 unidbg + armv7 rootfs 与 Dalvik VM**。
- 因此 **E2 标记为“因 E4 静态重写一次成功而主动跳过（目标已由更短路径达成）”**，未声称运行过 unidbg。若后续要解密的是**纯内存动态拼 key** 的函数（如 `.pb` 或自定义 `PK` 资产容器且静态追不到 key），再回退启用 E2 unidbg。

## 4. E1 未闭环项（TODO，不猜）

1. `assets/res/new/**` 内单个资源的自定义 `PK\x03\x04` 容器解密函数未在 `libcocos2dlua.so` 定位到（库内唯一字节序列 `50 4b 03 04` 经验证是普通 Thumb 指令机器码，非魔数常量）。剩余可疑位置是 `libil2cpp.so`（E 线手册明确“不要动 libil2cpp.so”）或 Lua C++ 自定义 `FileUtils` 封装，列为 TODO。
2. `libcocos2dlua.so` 的自定义 `FileUtils` 方法（如 `addNowReadFile` @ `0x4c73a1`、`getNowReadFileList` @ `0x4c739d`）与热更新目录 `upd/` 的关系已识别符号名，但未逐行反汇编，不推测其是否解密 `PK` 容器。
3. 内部 Lua 字节码为 **Lua 5.1 头（`\x1bLuaQ`）+ 定制 chunk 内部布局**（标准 Lua 5.1 luac 结构解析器在中途失同步报错；`launcher.zip` 内的 chunk 还少了前 2 字节 `\x1bL`，补上即呈 `\x1bLua` 头），但**常量字符串完全明文可读**。如需反编译为 `.lua` 源码，下一步应分析 `libcocos2dlua.so` 内 `luaU_undump`（luac 反序列化器）是否魔改了 `Proto` 字段顺序或 opcode 表，列为 TODO。
