# M17 原生安装包构建与真机帧率验收规范（2026-12-31）

> 口径来源：公开线客户端与自用线统一锁定 Java + libGDX 1.14.2 横屏原生（Android APK + iOS IPA）；网页端仅次要入口，不承诺 120Hz 原生帧率。旧登记第 15 行作废见 `planning/公开线发布阶段_正式登记_口径更正_20261231.md`。

## 1. 三模块结构

| 模块 | 职责 | 守护 |
|---|---|---|
| `core` | 纯 Java 规则/模型层，**零 libGDX 依赖** | `check_core_pure.sh` PASS（1066 class 无 libGDX 引用）；1692 单测；379 池确定性 `stateTrace()`、`SplitMix64`、旧哈希与四锚点、`b2Pack1TraceSha256` 全部不变 |
| `game` | libGDX 1.14.2 横屏原生客户端（桌面 LWJGL3 ＋ 共享渲染/场景代码） | 逻辑固定 60Hz 步长 ＋ 帧间姿态插值；输入按 120Hz 采样 |
| `android` / `ios` | 原生启动与打包模块（Android APK / iOS IPA，MobiVM 2.3.24 iOS 后端） | `Surface.setFrameRate(120)` / `preferredRefreshRate` ＋ Swappy/Choreographer；`CADisplayLink` ＋ ProMotion |

**当前工程实况（如实登记）**：`src/settings.gradle` 现仅包含 `core, game, tools, m10`，尚未建立 `android` / `ios` Gradle 模块；`src/game/build.gradle` 现仅配置 LWJGL3 桌面后端；沙箱无 `ANDROID_HOME` / `ANDROID_SDK_ROOT`、无 `adb`、无 `xcodebuild`、无真机。**因此本规范为 M17 实施与验收判据，APK/IPA 构建产物与真机 30 分钟帧率数据尚未产生，不得标为已通过。**

## 2. 帧率措辞消歧与硬约束

- **统一措辞**：「**原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值）**」。删除一切「渲染插值 120 帧」等模糊表述。
- **严禁**：60→120 补帧、帧复制、显示端 MEMC。每个 120Hz 刷新周期**必须真实调用 `render()`**，由 GPU 实际绘制一帧。
- **插值规则**：逻辑层以固定 `1/60 s` 步长推进；渲染按 `accumulator / STEP` 得到 `alpha ∈ [0,1)`，Spine 骨骼姿态与实体位置按 `alpha` 插值，输入事件按 120Hz 采样。
- **逻辑层不变**：60Hz 固定步长、`stateTrace`、`SplitMix64`、1692 单测、旧哈希与四锚点（`sk_b1.json` / `sk_heads.tsv` / `skills.tsv` / `version.json`）、`b2Pack1TraceSha256 = 056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1` 全部保持不变；渲染插值不得回写逻辑状态、不得改变 trace。
- **受保护文件**：`FpsMode.java`、`HallGame.java`、`SettingsPage.java` 均在 `protected_sha/ALL_PROTECTED.sha256` 内，现行 SHA 未改动；如确需修改须单独报批并登记新 SHA。

## 3. 性能实现要点

- 纹理压缩 **ETC2 / ASTC**，图集打包，**LRU 缓存**，**对象池**，**场景按需加载**，避免每帧分配导致 GC 抖动。
- Android：`Surface.setFrameRate(120)` / `preferredRefreshRate` ＋ Swappy / `Choreographer`。
- iOS：`CADisplayLink` ＋ ProMotion。
- 网页端：次要试玩入口，不承诺 120Hz 原生帧率，不纳入本节真机门槛。

## 4. 真机门槛与必录字段

| 门槛 | 判据 |
|---|---|
| 120Hz 设备 | 连续 **30 分钟**稳定**原生 120fps**，无掉到 60fps、无持续发热 |
| 60Hz 设备 | 稳定 **60fps** |
| 验收以 GPU 实际绘制帧率为准 | 不得用补帧/复制帧/MEMC 达标 |

每个安装包与每次真机验收须记录：**首帧时间、内存峰值、APK/IPA 体积与 SHA256**，以及设备型号、系统版本、刷新率、30 分钟逐分钟帧率曲线、机身温度曲线与掉帧计数。

## 5. 合规与闸门

四重零残留对官方 3,544 索引 **0 命中 PASS**；清单 **147 行＝88 纳入 / 59 排除**，三处同源署名 88 仓；GPL/AGPL 仓许可证义务履行；不重打包、不动本体/扩展切分；M16 锁死不变，M15 官网未上线前不得开启 M16。

## 6. M17 iOS 端定稿：按平台分版本 + timestamped 1.14.3-20261229.212302-47 + GitHub Actions 云端构建（2026-12-31）

### 6.1 上游核实与按平台分版本
- **libGDX issue #7884**（创建 2026-11-15，open）：Xcode 27 + iOS 27 下 1.14.2 启动崩溃，需含 PR #7823 的 snapshot；最新正式版仍为 1.14.2。
- **PR #7823**（2026-09-04 10:20:54Z 合并 master，15 个改动文件）：全部位于 `backends/gdx-backend-robovm*`（2 个后端各 7 文件）与 `tests/gdx-tests-iosrobovm`（2 文件），`core/android/lwjgl3` 零改动。
- **裁定**：不全项目升 snapshot，按平台分版本——`core / android / 桌面端` 继续锁 **libGDX 1.14.2**（避开 LWJGL 3.4.3 桌面兼容与 `gdx64.dll` SmartScreen 误报）；仅 `ios` 模块两项依赖锁定 **timestamped 版本 `1.14.3-20261229.212302-47`**（`gdx-backend-robovm`、`gdx-backend-robovm-metalangle`，Sonatype 已核实存在），避免 SNAPSHOT 动态解析漂移，并在 `src/ios/build.gradle` 增加 Sonatype snapshots 仓库 `https://central.sonatype.com/repository/maven-snapshots/`。
- **受保护构建配置不变**：`src/settings.gradle` 与 `src/build.gradle` 均在 `protected_sha/ALL_PROTECTED.sha256` 内、未改动；iOS 用独立 `src/settings.ios.gradle`（`./gradlew -c settings.ios.gradle ios:createIPA`）；Android 因 Gradle 9.8.2 移除 `-c` 且 AGP 9.x 与受保护根 `subprojects{apply plugin:'java'}` 冲突，改由独立构建目录 `src/android-build/settings.gradle` 挂载 `core/game/m10/android`（`cd src/android-build && ../gradlew assembleRelease`），杜绝桌面/Linux 离线单测被 RoboVM/AGP 插件污染。

### 6.2 固化快照（防上游快照漂移）
Maven metadata `lastUpdated=20261229212302`；本沙箱下载时间 **2026-12-31T02:40:58Z（10:40:58 GMT+8）**：

| 快照 JAR | 字节 | SHA256 |
|---|---:|---|
| `gdx-backend-robovm-1.14.3-20261229.212302-47.jar` | 118,802 | `62da54d39487f414be312140697415d881d486ea554b088179954a93249b43ac` |
| `gdx-backend-robovm-metalangle-1.14.3-20261229.212302-47.jar` | 74,686,834 | `16e7baf2ed662e002b2dd252a01d3dabd1e2653c3d1963295fff644c5660189c` |

CI 首跑在 `macos-14` 上再次下载并 `sha256sum -c` 校验上述两个值，不一致即失败。

### 6.3 #7823 适配核对（已在工程文件落地）
- `src/ios/Info.plist.xml`：`MinimumOSVersion = 13.0`（#7823 将测试 plist 由 12.0 提升至 13.0）；`UISceneConfigurations` 指向 `IOSSceneDelegate`。
- `src/ios/src/main/java/com/sgsreplica/game/IOSLauncher.java`：`didFinishLaunching` 仅返回 true，窗口/控制器建立迁至 `willConnect(UIWindowScene)`；scene 断连由后端按 #7823 调 `willTerminate` 后结束进程；横屏 `orientationLandscape=true / orientationPortrait=false`，`preferredFramesPerSecond=120`（原生 120Hz，逻辑仍 60Hz 固定步长）。
- **CI 首跑须记录 Xcode 版本与启动结果**，确认无 #7884 崩溃；`macos-14` 自带 Xcode 版本未必为 27，不能以该 runner 成功替代 Xcode 27 + iOS 27 真机验证。

### 6.4 CI 工作流与未达成项（不冒充）
| 工作流 | 环境 | 命令与产物 |
|---|---|---|
| `.github/workflows/ios-build.yml` | `macos-14`（公开仓库免费） | `iosSkipSigning=true` / `CODE_SIGNING_ALLOWED=NO` → `./gradlew -c settings.ios.gradle ios:createIPA`；产出未签名 IPA，附 AltStore / Sideloadly 自签说明；若报 `code object is not signed at all` 则改用 ad-hoc 签名（`CODE_SIGN_IDENTITY="-"`、`CODE_SIGNING_REQUIRED=NO`，仍不用付费开发者账号）；上传 Actions artifact 并转 GitHub Releases，记录体积与 SHA256 |
| `.github/workflows/android-build.yml` | `ubuntu-latest` + Android SDK 36 | `cd src/android-build && ../gradlew assembleRelease`（libGDX 1.14.2 / AGP 9.5.3）；优先仓库 secrets 签名，未配置则用随源码固定公开自签证书 `src/android-build/signing/geweisha-public.jks`（证书不轮换、可覆盖升级，正式安全签名需配置 secrets），记录 APK 体积与 SHA256 并挂 `m17-android-latest` Release |

**CI 首跑前置条件**：所在仓库为**公开仓库**（`macos-14` 公开仓库免费）、`permissions: contents: write`、trigger 含 `workflow_dispatch`（三者已在 `.github/workflows/ios-build.yml` 配置；当前 `/workspace` 未建公开 Git 仓库、`gh` 未登录，故未首跑）。

**当前状态（在 `docs/gap_ledger.tsv` 保持可见）**：Android APK 已由云端 CI 产出并挂 `m17-android-latest` Release（`geweisha-android-v0.1.0.apk`，281,200,326 B / 281.20 MB，SHA256 `e8c565f5530a608da91dad42027e95d71781775094d37be23cc3f849e0c018be`；仓库固定公开自签证书，签名证书 SHA256 `43e82a3ac43e642b706025a203b24136537b611c43ba806827f15d56438c01d5`；内嵌 2914 项资产含 2913 项核心本体资源、88 仓署名与 4 个 libGDX/freetype 原生库，minSdk 26）。已修复首版闪退三因：桌面 `HallGame` 依赖工作区 `data/hall_layout.json` 与官方 `assets/web` atlas（0 官方素材约束下不可用）→ 改为 Android 专用原生大厅 `AndroidHallGame`；`natives-*.jar` 的 `.so` 未被 AGP 提取 → 4 个 Apache-2.0 原生库随源码入库；freetype Android natives 原被排除 → 已恢复。手机装完可进入原生大厅并切换大厅视觉，**完整对局逻辑 Android 适配仍在进行中**。Xcode 版本与启动验证结果、iOS IPA 体积与 SHA256 仍尚未产生。**120Hz 屏连续 30 分钟原生 120fps 真机验收未执行**，CI 与静态完整性检查不得作为真机帧率证据。官网 `m15_site/` 仅开放已产出的 APK 下载入口、不挂 IPA 直链，不写「原生 120fps 已验证」。
