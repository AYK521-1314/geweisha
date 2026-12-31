# 安卓端 APK 结构测绘报告（A0 环境检查 + A1 中央目录测绘）

- 目标包：`com.yoka.sgstenth.mi`（小米应用商店），版本 **v1.0.349**（商店页面实测当前版本号一致）
- 执行环境：WorkBuddy 云沙盒 Ubuntu 24.04（x86_64，无 USB / 无安卓设备）
- 合规说明：仅做 ZIP 中央目录元数据测绘；**未下载整包、未解压任何条目、未提取任何官方素材内容**。

---

## 1. A0 环境检查（版本与缺失项）

| 工具 / 项 | 状态 | 版本 / 路径 / 说明 |
|---|---|---|
| `python3` | ✅ 已安装 | Python **3.11.1**，路径 `/root/.pyenv/shims/python3`（满足手册 Python 3.11 要求） |
| `pip3` | ✅ 已安装 | `/root/.pyenv/shims/pip3`（可用于后续安装 `frida-tools`） |
| `java` | ✅ 已安装 | OpenJDK **20**（Zulu20.28+85-CA），`/root/.sdkman/candidates/java/current/bin/java` |
| `unzip` | ✅ 已安装 | `/usr/bin/unzip`（本次未用于解压 APK） |
| `adb` / `fastboot` | ❌ 缺失 | 未安装 Android SDK platform-tools |
| `frida` / `frida-ps` | ❌ 缺失 | CLI 未安装；Python 模块 `import frida` 亦报 `ModuleNotFoundError` |
| `frida-server` | ❌ 缺失 / 不适用 | 沙盒内无设备，且真机 server 需部署在匹配 ABI 的安卓设备上 |
| `apktool` / `jadx` | ❌ 缺失 | A2 壳层分析所需，当前未安装 |
| `Il2CppDumper` / `Ghidra` | ❌ 缺失 | A5 / 路线 B 所需，当前未安装 |
| `aapt` / `aapt2` / `protoc` | ❌ 缺失 | 构建与 PB 工具未安装 |
| USB / 安卓真机连接 | ❌ 无 | `/dev/bus/usb` 不存在；无法执行 `adb devices`、`frida-ps -U`、`pm path` |
| 沙盒 CPU 架构 | ⚠️ x86_64 | APK 仅含 `arm64-v8a` 与 `armeabi-v7a`，无 x86 原生库；不能在本沙盒直接运行 App |

**A0 验收对照**：
- `python3` 就绪；`adb`、`frida` 缺失项已如实记录。
- 手册 A0 验收项 `frida-ps -U` 列出进程、`adb shell pm path com.yoka.sgstenth.mi` **未达成**（沙盒无 adb/frida 且无真机/模拟器），不伪造结果，已列入文末 TODO。

---

## 2. A1 测绘方法与「不下载整包」证明

- 手册未给出具体的 `<apk_url>`，脚本通过小米应用商店官方下载接口 `https://app.mi.com/download/1404639?id=com.yoka.sgstenth.mi` 解析 302 跳转到 CDN 签名地址（`s2.g.mi.com`）。
- `apk_cd.py` 只发起带 `Range: bytes=...` 的 HTTP GET 请求，并**强制校验响应为 `206 Partial Content` 且 `Content-Range` 起点匹配**；若服务端忽略 Range 返回 `200`，脚本立即报错中止，杜绝整包下载。
- 解析流程：读末尾 128 KiB 定位 EOCD（`PK\x05\x06`）→ 读取中央目录区间 → 逐条解析 `PK\x01\x02` 记录（含 ZIP64 EOCD 兼容分支，本包未触发）。

| 指标 | 实测值 |
|---|---|
| 远程 APK 总大小 | **1,878,250,816 B**（1.7493 GiB / 1.878 GB），与手册基线完全一致 |
| EOCD 条目总数 | **15,694**（非目录文件条目 15,694，本包无目录占位条目） |
| Central Directory 位置 / 大小 | offset = 1,876,647,936，size = **1,602,858 B**（约 1.53 MiB） |
| 实际网络拉取总字节数 | **1,733,931 B**（约 1.65 MiB，仅占整包 **0.0923%**） |
| 条目 payload 下载/解压量 | **0 B** |
| 外层 ZIP 压缩方式 | method `0`（stored）= **3,969** 条；method `8`（deflate）= **11,725** 条 |

> 实际 Range 请求明细（共 3 次）：
> - `bytes=0-0` → 1 B
> - `bytes=1878119744-1878250815` → 131,072 B
> - `bytes=1876647936-1878250793` → 1,602,858 B

### 复现命令

```bash
# 输出 data/entries.tsv（无表头，每行 1 个条目，共 15,694 行，wc -l 即为 15694）
python3 apk_cd.py --url 'https://app.mi.com/download/1404639?id=com.yoka.sgstenth.mi' --out data/entries.tsv
wc -l data/entries.tsv   # 15694
```

- 脚本路径：`apk_cd.py`（同时兼容手册参数风格 `--url` / `--out`，并支持本地 `--file` 仅 seek 读 CD）。
- `entries.tsv` 列定义（Tab 分隔，**不写表头行**以保证行数严格等于条目数）：
  1. `off`：条目 Local File Header 相对偏移（来自中央目录字段，十进制字节；**不是**条目数据区起始偏移）
  2. `csize`：外层 ZIP 压缩后大小（字节）
  3. `usize`：外层 ZIP 解压后大小（字节）
  4. `comp`：外层 ZIP 压缩方法编号（`0`=stored，`8`=deflate）
  5. `name`：条目路径名（UTF-8）

---

## 3. A1 统计结果（对照手册 §1 基线）

> 单位说明：手册 §1 标注的「MB」数值（如 `1,711.5`、`1,221.7`）经核对实为 **MiB（1,048,576 B）**。下表同时给出 MiB 与原始字节，避免歧义。

### 3.1 顶层目录分布

| 顶层项 | 条目数 | 未压缩大小 (MiB) | 外层压缩后 (MiB) |
|---|---:|---:|---:|
| `assets` | 14,660 | 1,748.7 | 1,672.2 |
| `lib` | 60 | 316.8 | 105.8 |
| `(root_files)` | 17 | 16.4 | 7.0 |
| `com` | 193 | 5.1 | 0.8 |
| `META-INF` | 30 | 3.9 | 1.2 |
| `res` | 596 | 1.5 | 1.3 |
| `org` | 128 | 0.2 | 0.1 |
| `yoka` | 10 | 0.0 | 0.0 |

### 3.2 `assets/res` 子目录分布（复核手册 §1）

| 目录 | 文件数 | 未压缩 MiB（手册 §1 对照） | 外层压缩后 MiB |
|---|---:|---:|---:|
| `assets/res/new` | 14,377 | 1,629.1（子目录汇总项（含下述 new/*）） | 1,582.9 |
| `assets/res/new/data` | 9,182 | 1,221.7（1,221.7） | 1,185.7 |
| `assets/res/new/tex` | 3,822 | 206.2（206.2） | 197.6 |
| `assets/res/new/video` | 3 | 85.2（85.2） | 85.2 |
| `assets/res/new/audio` | 530 | 67.4（67.4） | 67.4 |
| `assets/res/lib` | 3 | 41.5（—） | 41.5 |
| `assets/res/fnt` | 6 | 32.4（—） | 20.8 |
| `assets/res/new/besiege` | 420 | 18.6（18.6） | 18.2 |
| `assets/res/new/newsgs` | 47 | 15.6（15.6（手册记作 nesgs，实际目录名为 newsgs）） | 14.6 |
| `assets/res/new/ui` | 346 | 12.4（12.4） | 12.3 |
| `assets/res/launcher` | 105 | 5.7（—） | 5.7 |
| `assets/res/(root_files)` | 3 | 2.7（—） | 0.7 |
| `assets/res/new/pb` | 27 | 2.0（—） | 2.0 |
| `assets/res/shader` | 28 | 0.0（—） | 0.0 |
| **`assets/res` 全部文件合计** | **14,522** | **1,711.5**（手册 1,711.5 / 14,522，完全一致） | **1,651.7** |

### 3.3 扩展名统计（按文件数 Top 30，含未压缩体积）

| 扩展名 | 文件数 | 未压缩 MiB | 手册 §1 对照 |
|---|---:|---:|---|
| `.ccz` | 4,433 | 876.7 | 手册 4,433（一致） |
| `.ccz@alpha` | 4,356 | 532.3 | 手册 4,356（一致） |
| `.skel` | 2,148 | 33.3 | 手册 2,148（一致） |
| `.atlas` | 2,147 | 10.6 | 手册 2,147（一致） |
| `.plist` | 671 | 8.8 | 手册 671（一致） |
| `.mp3` | 532 | 68.7 | 手册 532（一致） |
| `.png` | 411 | 17.6 | — |
| `.xml` | 234 | 0.3 | — |
| `.java` | 192 | 5.1 | — |
| `.txt` | 131 | 0.2 | — |
| `(no_ext)` | 95 | 8.5 | — |
| `.so` | 60 | 316.8 | — |
| `.ccbi` | 55 | 0.1 | 手册 55（一致） |
| `.fnt` | 51 | 0.3 | 手册 51（一致） |
| `.pb` | 27 | 2.0 | 手册 27（一致） |
| `.version` | 26 | 0.0 | — |
| `.json` | 17 | 0.2 | 手册 17（一致） |
| `.fsh` | 15 | 0.0 | — |
| `.properties` | 13 | 0.0 | — |
| `.bundle` | 13 | 15.3 | 手册 13（一致） |
| `.vsh` | 13 | 0.0 | — |
| `.proto` | 10 | 0.0 | — |
| `.exportjson` | 6 | 1.0 | — |
| `.ttf` | 4 | 32.4 | 手册 4（一致） |
| `.sgs` | 4 | 0.0 | — |
| `.dat` | 3 | 11.8 | — |
| `.bks` | 3 | 0.0 | — |
| `.zip` | 3 | 41.5 | — |
| `.mp4` | 3 | 85.2 | 手册 3（一致） |
| `.assets` | 2 | 0.0 | — |

- 复核结论：手册列出的扩展名计数全部精确吻合。其中 `.ccz@alpha` 是双扩展后缀名（`*.ccz@alpha` 按最后一个 `.` 截取得到），与 `.ccz` 互不重叠。
- 手册另列 `.zip` 3、`.sgs` 4、`.mp4` 3：均在表中或下方关键清单确认。

### 3.4 ABI 与原生库

- `arm64-v8a`：`30` 个 `.so`，未压缩合计 **189.3 MiB**（198,483,192 B）
- `armeabi-v7a`：`30` 个 `.so`，未压缩合计 **127.5 MiB**（133,686,036 B）
- 确认**无 x86 / x86_64 原生库**。arm64 主要库（未压缩体积）：
  - `libil2cpp.so`：72.95 MiB（手册 72.9，一致）
  - `libpuerts.so`：55.91 MiB（手册 55.9，一致）
  - `libunity.so`：20.43 MiB（手册 20.4，一致）
  - `libcocos2dlua.so`：16.58 MiB（手册 16.6，一致）
  - `libagora-rtc-sdk.so`：9.55 MiB（手册 9.5，一致）
- DEX：仅 `classes.dex`（8,662,556 B，deflate）与 `classes2.dex`（7,746,244 B，deflate）两个文件。

### 3.5 Unity 数据与关键文件实测（来自中央目录）

| 文件路径 | `off`（本地头偏移） | `usize` (B) | `csize` (B) | `comp` |
|---|---:|---:|---:|---:|
| `AndroidManifest.xml` | 0 | 49,428 | 9,974 | 8 |
| `assets/bin/Data/Managed/Metadata/global-metadata.dat` | 15,591,430 | 11,960,416 | 3,420,965 | 8 |
| `assets/bin/Data/RuntimeInitializeOnLoads.json` | 19,223,491 | 1,554 | 447 | 8 |
| `assets/bin/Data/ScriptingAssemblies.json` | 19,224,013 | 3,733 | 859 | 8 |
| `assets/res/lib/config.zip` | 49,958,889 | 17,366,963 | 17,366,963 | 0 |
| `assets/res/lib/game.zip` | 67,325,907 | 25,868,447 | 25,868,447 | 0 |
| `classes.dex` | 1,754,731,508 | 8,662,556 | 3,627,382 | 8 |
| `lib/arm64-v8a/libil2cpp.so` | 1,775,815,220 | 76,489,688 | 20,136,145 | 8 |
| `lib/arm64-v8a/libpuerts.so` | 1,797,462,813 | 58,629,928 | 16,968,450 | 8 |
| `lib/armeabi-v7a/libil2cpp.so` | 1,835,823,072 | 66,536,284 | 19,373,033 | 8 |
| `lib/armeabi-v7a/libpuerts.so` | 1,856,604,157 | 21,485,832 | 7,311,225 | 8 |

### 3.6 加密可疑 / 重点关注清单（A2–A4 优先目标）

以下「容器包裹 + 高熵密文」结论引自手册 §0/§1 的既有抽样记录；本次 A1 仅从中央目录核实其存在、尺寸与外层压缩方式，**未重新抽样下载 payload**：

1. **IL2CPP 元数据与配置 JSON**：`assets/bin/Data/Managed/Metadata/global-metadata.dat`（11.41 MiB）、`RuntimeInitializeOnLoads.json`、`ScriptingAssemblies.json`。
2. **内层伪 ZIP 包**：`assets/res/lib/game.zip`（24.67 MiB，`comp=0`）、`assets/res/lib/config.zip`（16.56 MiB，`comp=0`）——外层 stored 不压缩，便于后续运行时/局部定位。
3. **全量 `assets/**` 资源**：14,660 个条目（绝大多数外层 `comp=8` deflate 存储在 APK 内，但解出的内层 payload 按手册为 `PK\x03\x04` 自定义容器 + 密文）。注意：外层 deflate 与内层容器加密是两回事，直接 `unzip` 只能还原到加密容器层。
4. **27 个 `.pb` 文件**：位于 `assets/res/new/pb/`（合计 2.03 MiB），如 `message.pb`。
5. **壳/安全相关 so 候选**（待 A2 `System.loadLibrary` 交叉确认）：`libsecsdk.so`、`libxgVipSecurity.so`、`libykbasic*.so`。
6. **3 段过场 MP4**：`assets/res/new/video/`（`loading_default_4.mp4` 48.03 MiB、`loading_default_2.mp4` 23.41 MiB 等，外层 `comp=0`）。

---

## 4. TODO（不确定 / 受阻项，不做猜测）

1. **`<apk_url>` 来源**：任务与手册均未给出原始 APK URL。本次使用小米商店官方详情页解析出的 v1.0.349 下载链接，文件大小与条目数（15,694）均与手册基线完全一致；但未做整包 SHA-256 校验（计算整包哈希需读取全量 1.75 GB，违背「不下载整包」约束）。CDN 跳转 URL 带过期时间戳（当前至 `1799024640`），过期后需重新走 `app.mi.com` 跳转获取新签名链接。
2. **A0 真机/Frida 验收受阻**：当前云沙盒无 `adb`、无 `frida`、无 USB 设备且为 x86_64。是否允许在沙盒内安装 `platform-tools` / `frida-tools` / `apktool` / `jadx`，以及真机/云手机（arm64，可 root）由谁提供，需任务发起方确认。
3. **手册笔误确认**：手册 §1 的 `nesgs`（15.6MB/47）在中央目录中的真实路径是 `assets/res/new/newsgs`（47 个文件，15.6 MiB），已按真实路径记录。
4. **A2 待办**：`AndroidManifest.xml`（49,428 B）与 `classes.dex` / `classes2.dex` 本次未读取；入口 Activity、加固特征、`System.loadLibrary` 清单需在获得授权后通过 Range 抽取对应单个条目（仅几 MB）或真机 `pm path` 拉取 APK 后执行 `apktool`/`jadx`。
