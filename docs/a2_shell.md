# A2 Java / 壳层分析报告（com.yoka.sgstenth.mi v1.0.349）

## 0. 执行方法与样本完整性（未下载整包）

- 工具：`tools/extract_entry.py`（Range 读 Local File Header 30B + name + extra 计算精确 `data_start`，仅拉取 `csize` 压缩字节，强制 HTTP `206` 校验，解压后核对 CRC32 与 `usize`）。
- 本次抽取 6 类目标（`libykbasic*.so` 实际匹配 3 个文件，共落地 **8 个文件**）到 `work/a2/`，CRC32 / `usize` **全部通过**，并与 `data/entries.tsv` 15,694 行交叉核对一致。
- 本次总网络流量（含中央目录）**15,958,233 B ≈ 15.22 MiB，仅占整包 0.850%**；明细与 SHA-256 存于 `work/a2/extract_manifest.json`。
- 二进制 Manifest 解码：`apktool d -s`（2.7.0-dirty）作用于仅含已抽取 `AndroidManifest.xml` 的容器 `work/a2/manifest_only.zip`，产出 `work/a2/apktool_out/AndroidManifest.xml`（下文简称 **Manifest**，行号以此文件为准），并用 `aapt dump xmltree` 交叉核对版本号 `1.0.349 (349)` 一致。未抽 `resources.arsc`，故 theme/label/icon 等资源 ID 保留原始数值（不影响类名与 meta-data 判断）。
- DEX 反编译：`jadx 1.5.1 --show-bad-code work/a2/classes.dex work/a2/classes2.dex` → `work/a2/jadx/sources/`（3,903 个类，16 个类反编译报错，产出 6,641 个 `.java`；日志 `work/a2/jadx.log`）。下文路径均相对 `work/a2/jadx/sources/`。

---

## 1. 四个核心问题结论速览

| 问题 | 结论 |
|---|---|
| **1) 入口 Activity / Application** | Application = **`com.yoka.pack.YokaApplication`**（Manifest:111）；LAUNCHER Activity = **`org.cocos2dx.lua.AppActivity`**（Manifest:126–130）。继承链 `AppActivity → AppActivityBase → Cocos2dxActivity`，`onCreate` 时加载 **`cocos2dlua`**，随后 `AppActivity.onCreate` 调 `UnityBridge.SetActivity`（Cocos Lua 为主壳，内嵌 Unity/IL2CPP 桥）。
| **2) 是否加固** | **未发现整体 DEX 加固壳**（无 StubApp 代理 Application、无 `libDexHelper`/`libshell`、Application 仅做 MultiDex）。存在：① 游卡自研安全/风控 SDK（包名 `com.yoka.jiagu`，类名混淆为 `edcjNv`/`mishvs` 等，**不是脱壳壳**，是设备指纹+风控上报）；② MSA OAID 设备标识 SDK 使用的网易 `com.netease.nis.sdkwrapper` 混淆调用包装（`libsecsdk.so`）。资源密文属于 **assets 资源加密**，非 Java 壳。 |
| **3) `System.loadLibrary` 清单与顺序** | 主启动链首个且确定的 native 库是 **`cocos2dlua`**（`Cocos2dxActivity.java:192`，库名来自 Manifest meta-data `android.app.lib_name`，Manifest:121）。其余 28 处 `loadLibrary` 均在第三方/安全 SDK 的静态块或懒加载方法中（见 §4 全表），**严格先后时序取决于运行时初始化触发点，静态代码不能唯一确定**（TODO）。 |
| **4) root / Frida / 签名校验** | **三者都有，且集中在游卡 YkSafe SDK（`libykbasic.so` + `libykbasicF/E.so`）**：Java 层有 `Superuser.apk` / `test-keys` / `which su` / Magisk 包名检测与 `frida` 结果回调；native `libykbasic.so` 含 `ptrace`、`TracerPid:` 反调试痕迹。签名校验是**风控上报型**（SHA-1 签名指纹交 native `b1` 比对，失败生成 JSON 异常字段），未见本地立即自杀代码。 |

---

## 2. 问题 1：入口 Activity / Application（证据）

- **Manifest:111**：
  ```xml
  <application ... android:name="com.yoka.pack.YokaApplication" android:allowBackup="false"
      android:hardwareAccelerated="true" android:extractNativeLibs="true"
      android:usesCleartextTraffic="true" android:networkSecurityConfig="@2131558401" ...>
  ```
  - `extractNativeLibs="true"`（解压 .so 到文件系统，不是 `useEmbeddedDex` 直映射）。
  - 未声明 `android:debuggable` → release 默认 `false`；`minSdkVersion=22`、`targetSdkVersion=30`（Manifest `aapt` 输出）。
- **Manifest:126–130**：`<activity ... android:name="org.cocos2dx.lua.AppActivity" ...>`，含 `MAIN` + `LAUNCHER` intent-filter；`MANI_ACTIVITY` meta-data 亦为该类（Manifest:151）。
- **Manifest:121**：`<meta-data android:name="android.app.lib_name" android:value="cocos2dlua" />`。
- **Application 代码** `com/yoka/pack/YokaApplication.java:8-20`：
  - `onCreate()`（12–14 行）只有 `super.onCreate()`；`attachBaseContext()`（17–20 行）只有 `super` + `MultiDex.install(this)`。**没有任何代理 Application、动态加载 dex 或 `loadLibrary`。**
- **Activity 启动代码链**：
  - `org/cocos2dx/lua/AppActivity.java:30-31`：`onCreate` 首句 `super.onCreate(bundle)`；
  - `org/cocos2dx/sgsbase/AppActivityBase.java:95-96`：继续 `super.onCreate(bundle)`；
  - `org/cocos2dx/lib/Cocos2dxActivity.java:199-206`：`onCreate` 第 201 行调 `onLoadNativeLibraries()`，第 192 行执行 `System.loadLibrary(metaData.getString("android.app.lib_name"))` 即加载 **`cocos2dlua`**。
  - 回到 `AppActivity.java:40`：`UnityBridge.SetActivity(this)`，且导入 `com.unity3d.player.UnityBridge`（第 11 行）；`com/unity3d/player/UnityPlayer.java:611` 与 `1114` 有 `loadLibrary("main")` / `loadLibrary(str)`，APK 内存在 `lib/arm64-v8a/libmain.so`（10,416 B 小体积引导库）与 `libunity.so`（20.43 MiB）、`libil2cpp.so`（72.95 MiB）。
  - 结论：**入口是 Cocos2d-x Lua Activity，运行时内部再桥接 Unity（IL2CPP + Puerts）**。Unity 侧 `main`/`unity`/`il2cpp` 的精确加载时机在 `UnityBridge` native/内部逻辑中，静态未完全展开 → TODO。

---

## 3. 问题 2：是否加固（证据）

**结论：Java 层无整体加固壳；存在局部类名混淆与安全 SDK，以及 assets 资源容器加密（手册 §0 已知）。**

1. 无壳特征：
   - Manifest 直接声明真实业务 `YokaApplication` 与 `org.cocos2dx.lua.AppActivity`，无 `StubApp` / `WrapperProxyApplication` 代理入口。
   - `YokaApplication` 无 `DexClassLoader` / `InMemoryDexClassLoader` / 读取加密 dex 行为，只做 `MultiDex.install`。
   - APK `lib/arm64-v8a/` 共 29 个 `.so`（来自 `entries.tsv`）：`libil2cpp`、`libunity`、`libpuerts`、`libcocos2dlua`、`libmain`、`libsecsdk`、`libykbasic`、`libykbasicE`、`libykbasicF`、`libxgVipSecurity`、`libBugly_Native` 及声网/视频/推送等，**无 `libDexHelper.so`、`libshell.so`、`libsecexe.so`、`libjiagu*.so`** 等常见壳库。
2. 易被误判为“壳”的两个包，实际归属如下：
   - **`com.yoka.jiagu`（`InnerUtils` / `YkSafeUtils`）**：名字带 `jiagu`，但内容是**游卡“云砺/Yunli”安全风控与设备指纹 SDK**：`YkSafeUtils.java:57` 日志 tag `"yunli"`，`YkSafeUtils.java:95-100` 做 `getFingerTagData` / `DataCollectService`；其引用的 `UjqVh`、`edcjNv`、`mishvs`、`mOWosKoc` 是混淆包/类名。`InnerUtils` 中 `p8(byte[])->byte[]`、`p9(byte[])->String`、`p10(byte[])->int`（分别为 `InnerUtils.java:221`、`:223`、`:197` 的 native 声明）是**安全 SDK 的加解密/编码 native 接口**，不是 DEX 壳解密器（是否同时被用于资源解密需 E1 交叉验证，TODO）。
   - **`com.netease.nis.sdkwrapper.Utils`（`loadLibrary("secsdk")`，`Utils.java:19`）**：被 `com/bun/miitmdid/provider/**`（移动安全联盟 MSA OAID 设备标识 SDK）大量调用，例如 `com/bun/miitmdid/provider/BaseProvider.java:30`：
     `return (String) Utils.rL(new Object[]{this, 32, 1606976968504L});`（getOAID/getAAID/getVAID 等方法）。`Utils.java:16` 声明 `native Object rL(Object[])`，native 层做方法映射调用。**这是 MSA SDK 的方法调用包装/加固组件，不是 App 主壳。**
3. **资源加密 vs 代码加固**：手册 §0 指出的 `PK\x03\x04` 头 + 高熵 payload 属于 `assets/**` 资源容器加密，由 C++ / Lua / native 资源加载器解密；不能靠脱 Java 壳解决。

---

## 4. 问题 3：`System.loadLibrary` 清单与顺序

### 4.1 主启动顺序（代码可确定的部分）

1. **Application 阶段**：`YokaApplication` 本身 **0 次 `loadLibrary`**。若启动早期创建 `YkSafeUtils` 或 MSA OAID 类才会触发对应类的 `<clinit>`（`InnerUtils` 加载 `ykbasic`、`Utils` 加载 `secsdk`）——是否发生在 `cocos2dlua` 之前取决于 SDK 初始化代码路径，静态未证实，**不猜**。
2. **首个 Activity `onCreate` 阶段**：沿 `AppActivity.onCreate` → `AppActivityBase.onCreate` → `Cocos2dxActivity.onCreate` 链，**第 1 个在 Activity 基类链中显式执行的库是 `cocos2dlua`**（`Cocos2dxActivity.java:192`，`onLoadNativeLibraries` 由 `onCreate:201` 调用）。
3. **`super.onCreate` 返回后**：`AppActivity.onCreate:40` 调 `UnityBridge.SetActivity(this)`；`UnityPlayer` 内有 `loadLibrary("main")`（`UnityPlayer.java:611`）和 `loadLibrary(str)`（`UnityPlayer.java:1114`，`str` 来自 Unity native library path 解析，典型为 `unity`/`il2cpp`，但具体入参字符串静态未完全还原 → TODO）。

### 4.2 全部 `System.loadLibrary` 静态命中（共 29 处调用点，按文件排序）

| Java 文件（相对 `work/a2/jadx/sources/`） | 行号 | 代码 |
|---|---:|---|
| `org/cocos2dx/lib/Cocos2dxActivity.java` | 192 | `System.loadLibrary(...metaData.getString("android.app.lib_name"))` → 值 = **`cocos2dlua`** |
| `com/alibaba/idst/nui/NativeNui.java` | 85 | `System.loadLibrary("neonuijni_public");` |
| `com/alibaba/idst/nui/NuiSpeechRecognizer.java` | 48 | `System.loadLibrary("speech_recognizer_jni");` |
| `com/alibaba/idst/nui/NuiSpeechTranscriber.java` | 45 | `System.loadLibrary("speech_transcriber_jni");` |
| `com/google/androidgamesdk/SwappyDisplayManager.java` | 75 | `System.loadLibrary(string);` |
| `com/netease/nis/sdkwrapper/Utils.java` | 19 | `System.loadLibrary("secsdk");` |
| `com/renderheads/AVPro/Video/Manager.java` | 43 | `System.loadLibrary("AVProVideo2Native");` |
| `com/renderheads/resamplerh/Resample.java` | 20 | `System.loadLibrary("resample-rh");` |
| `com/tencent/bugly/crashreport/crash/jni/NativeCrashHandler.java` | 263 | `System.loadLibrary(str);` |
| `com/tencent/tpns/baseapi/base/security/Security.java` | 39 | `System.loadLibrary(tpnsSecurityLibName);` |
| `com/twobigears/audio360/Audio360JNI.java` | 978 | `System.loadLibrary("Audio360");` |
| `com/twobigears/audio360/Audio360JNI.java` | 979 | `System.loadLibrary("Audio360-JNI");` |
| `com/twobigears/audio360exo2/OpusJNI.java` | 20 | `System.loadLibrary("opus");` |
| `com/twobigears/audio360exo2/OpusJNI.java` | 21 | `System.loadLibrary("opusJNI");` |
| `com/unity3d/player/UnityPlayer.java` | 611 | `System.loadLibrary("main");` |
| `com/unity3d/player/UnityPlayer.java` | 1114 | `System.loadLibrary(str);` |
| `com/yoka/fingerprint/utils/FingerInnerUtils.java` | 22 | `System.loadLibrary("ykbasicF");` |
| `com/yoka/jiagu/InnerUtils.java` | 26 | `System.loadLibrary("ykbasic");` |
| `com/yoka/logsys/utils/NativeUtils.java` | 19 | `System.loadLibrary("ykbasicE");` |
| `io/agora/rtc/internal/RtcEngineImpl.java` | 376 | `System.loadLibrary("agora-core");` |
| `io/agora/rtc/internal/RtcEngineImpl.java` | 377 | `System.loadLibrary("agora-fdkaac");` |
| `io/agora/rtc/internal/RtcEngineImpl.java` | 378 | `System.loadLibrary("agora-mpg123");` |
| `io/agora/rtc/internal/RtcEngineImpl.java` | 379 | `System.loadLibrary("agora-soundtouch");` |
| `io/agora/rtc/internal/RtcEngineImpl.java` | 380 | `System.loadLibrary("agora-rtc-sdk");` |
| `io/agora/rtc/internal/RtcEngineImpl.java` | 382 | `System.loadLibrary("agora_ai_denoise_extension");` |
| `io/agora/rtc/internal/RtcEngineImpl.java` | 387 | `System.loadLibrary("agora_jnd_extension");` |
| `io/agora/rtc/internal/RtcEngineImpl.java` | 392 | `System.loadLibrary("agora_dav1d_extension");` |
| `io/antmedia/rtmp_client/RTMPMuxer.java` | 24 | `System.loadLibrary("rtmp-jni");` |
| `io/antmedia/rtmp_client/RtmpClient.java` | 29 | `System.loadLibrary("rtmp-jni");` |

- 补充说明：`InnerUtils.java:26` 加载 `ykbasic` 被 try/catch 包裹且用静态布尔缓存（`InnerUtils.java:17-31`），失败不抛异常而是把失败标记存到 `WxXjUxhL` 后静默降级（`safeP*` 包装方法在库未加载时返回默认值）。`FingerInnerUtils.java:22` 加载 `ykbasicF`，`NativeUtils.java:19`（`com.yoka.logsys.utils`）加载 `ykbasicE`。
- **TODO（顺序）**：要拿到精确到毫秒的库加载顺序，需真机 `adb logcat` 或 Frida hook `android_dlopen_ext`；当前无设备沙盒无法实测，上述仅给出确定的主链先后与全部静态加载点。

---

## 5. 问题 4：Root / Frida / 签名校验

### 5.1 Root / 越狱环境检测：有

- `mishvs/SDKSDEA.java:80-103`：检测 `Build.TAGS.contains("test-keys")`、`new File("/system/app/Superuser.apk").exists()`，并调用 `InnerUtils.safeP2(innerUtils)`（对应 native `p2()`，声明在 `InnerUtils.java:209`，包装方法在 `:105`）与 `mOWosKoc.mishvs.edcjNv()` 检查 `su`。
- `mOWosKoc/mishvs.java:11`：执行数组 `{"/system/xbin/which", "su"}` 检测 su 可执行文件。
- `mOWosKoc/oKUpGQYKQ.java:16`：风险包名列表包含 `"com.topjohnwu.magisk"`、`"com.kingroot.kinguser"`、`"com.kingo.root"`、superuser 相关包名等。
- 模拟器/多开/改机/抓包工具包名检测（`SDKSDEA.java:108-115`）：检测 `bin.mt.plus`（MT 管理器）、`com.redfinger.app`（红手指云手机）、`com.cyjh.mobileanjian`（触动精灵/手机按键）、`cn.darkal.networkdiagnosis` 等包名是否存在。
- 第三方 SDK 自带 root 检测（与主程序风控独立，仅记录）：支付宝 `com/alipay/sdk/m/s/b.java`（10 个 su 路径）、小米推送 `com/xiaomi/onetrack/util/b.java`、Bugly `com/tencent/bugly/proguard/ab.java`、TPNS `com/tencent/android/tpush/service/protocol/f.java`（`isRooted` 上报）。

### 5.2 Frida / Xposed / 反调试检测：有（Java 回调 + native 检测）

- **Frida 风险字段与结果回调**：
  - `UjqVh/RMjsm.java:32`：protobuf 描述符中含字段名 **`android_is_frida`**；同文件 `:38` 风险类型字符串数组含 `"AndroidIsXposed"`、`"AndroidIsFrida"`、`"AndroidIsMobileAnjian"`、`"AndroidIsGameguardian"`（GG 修改器）等。
  - `mishvs/QvUcZy.java:13-23`：`InnerUtils` native 任务完成后回调 `edcjNv(String str, int i)`，当结果非空时打日志 **`"frida 222 checked result = " + str + ",type = " + i`**（第 22 行），随后触发 `SDKSDEA` 重新采集/上报风险（23–24 行）。
  - 具体 Frida 扫描在 native 哪个函数内完成：`InnerUtils` 导出表无 `Java_com_yoka_jiagu_InnerUtils_*`（由 `JNI_OnLoad` 动态 `RegisterNatives`），需 E1 在 `JNI_OnLoad` 或 native 字符串交叉引用定位（TODO）。
- **Native 反调试（`libykbasic.so`）**：
  - `strings` 命中 **`ptrace`** 与 **`TracerPid:`**（经典 `/proc/self/status` TracerPid 反调试检查）；
  - 导出/内部符号 `_Z12registerGlobalSignalHandlerv`、`_Z13signalHandleriP7siginfoPv`、`_ZN2CF9checkLibcEv`（C++ 符号，arm64 `.so` 未 strip 动态符号表）。
- **对后续 Frida 真机方案的影响**：直接挂原版 `frida-server` 有较高概率被 YkSafe 采集为 `AndroidIsFrida` 风险并上报；**检测到后是否仅服务端标记，还是本地退出/限制登录，Java 静态代码未见直接 `killProcess`/`finish()` 调用，未证实**（TODO）。当前无设备，按新 unidbg 仿真手册推进。

### 5.3 签名校验：有（风控比对上报型 + native verifyIntegrity 导出）

- **明确的应用签名 SHA-1 比对（`com/yoka/jiagu/YkSafeUtils.java:115-145`，方法 `getSgsExceptData()`）**：
  - 第 120 行：`getPackageManager().getPackageInfo(context.getPackageName(), 64).signatures[0]` 取自身签名证书；
  - 第 121–129 行：对证书字节做 **SHA-1** 并格式化为大写冒号分隔 hex 字符串 `str`；
  - 第 134–135 行：`if (InnerUtils.safeB1(new InnerUtils(), packageName, str)) return "";` —— 调 native **`b1(String pkg, String signSha1)`**（声明在 `InnerUtils.java:195`） 比对，返回 true（一致/库未加载兜底）则返回空字符串（无异常）；
  - 第 137–141 行：若 `b1` 返回 false（不一致），构造 **`{"p": 包名, "s": 签名SHA1}`** JSON 返回，作为异常签名数据随风控 SDK 上报。**这是风控采集上报，而非本地弹窗闪退型强校验。**
  - 其余 `signatures` 命中（华为 `HiPkgSignManager`、MSA、小米等）是三方 SDK 白名单校验，与应用自身完整性无关。
- **native 完整性导出符号（`libykbasic.so`）**：`nm -D` 显示导出：
  - `0x8f3e4 T Java_com_game_secure_NativeLib_signRequest`
  - `0x91ae4 T Java_com_game_secure_NativeLib_verifyIntegrity`
  - 但在 `classes.dex` / `classes2.dex` 原始字节中检索 `com/game/secure`、`verifyIntegrity`、`signRequest` 均为 **0 次命中** → 该 Java 类不在本次两个 dex 中，可能被其它 dex / 运行时动态注册使用或为库内预留导出（**TODO，不猜**）。

---

## 6. 给后续阶段（E 线 unidbg / A3–A5）的直接输入

- **入口结论**：Cocos2d-x Lua 是宿主壳（`libcocos2dlua.so`，未 strip 大量符号），Unity/IL2CPP 由 `UnityBridge` 嵌入。
- **高价值解密线索（交 E1 深挖）**：
  - `libcocos2dlua.so` 导出 Cocos2d-x XXTEA 家族符号（arm64 偏移）：
    `_Z13xxtea_decryptPhjS_jPj`（0x4b78f0）、`_Z13xxtea_encryptPhjS_jPj`（0x4b7834）、
    `_ZN7cocos2d5extra6Crypto12decryptXXTEAEPhiS2_iPi`（0x5855c4）、
    `_ZN7cocos2d8LuaStack18setXXTEAKeyAndSignEPKciS2_i`（0x3d0b94）、`luaL_loadbuffer`（0x71726c）。
  - 提示：Lua 脚本若走标准 Cocos XXTEA，key/sign 由启动时 `setXXTEAKeyAndSign` 设置（常见于 `AppDelegate` 内硬编码或动态拼接）。注意手册 §0 所述资源是自定义 `PK` 头容器且 `ttf/mp3/pb` 等高熵，**不一定是 Lua XXTEA 那一路**，两路要分开验证。

## 7. TODO 汇总

1. 16 个 jadx 反编译报错类中若包含 `UnityBridge` / 启动初始化相关类，需用 `jadx --show-bad-code` 的 `/* JADX WARN */` 或 smali 级核对（`work/a2/jadx.log`）。
2. `UnityPlayer` `loadLibrary(str)` 的 `str` 具体值与 Unity 三个库精确加载顺序未静态闭环。
3. Frida 检测到后的最终处置（仅上报 vs 阻断功能）以及 Frida 检测 native 函数偏移，需 E1 静态追 `JNI_OnLoad` RegisterNatives 表。
4. `Java_com_game_secure_NativeLib_verifyIntegrity` 的调用方（不在两个 dex 字符串中）。
5. `game.zip`/`config.zip` 与 `PK` 容器解密是否走 `libykbasic` 的 `p8`/`p9` 还是 `libcocos2dlua` / `libil2cpp` 内部函数，待 E1 验证。
