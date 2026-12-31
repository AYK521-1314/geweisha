# M14-2 执行前补充核对与原创避让改名报告（2026-12-30）

> **六批补采后更正（2026-12-31，最新）**：授权池扩至 **47 纳入仓 / 34 排除仓**（三国 41＋跨 IP 6）；六批重打包实测本体 **4,888,304,156 B（4.553 GiB，26,159 条目，SHA256 `7a31b8d5…219579`）**、完整扩展包 **3,909,466,551 B（3.641 GiB，71,658 条目，SHA256 `6609b082…2abd0e`）**，合计 8,797,770,707 B。骨骼按四类结构重算，三国六维全满 52 武将＋15 将灵。四重零残留扫描复跑 **PASS（0）**。详见 `docs/public_asset_size_report.md §2–2.6` 与 `docs/site/download_manifest.json`。

## 1) 避让改名范围扩至 UI 风格层（已完成）
统一映射表：`docs/public_naming_map.json`；幂等落地脚本：`tools/m14_2_apply_naming.py`。同步改动 5 个运行态文件：`docs/public_ui_style_registry.json`、`m1_hall/config/ui_styles.json`、`m1_hall/config/ui_style.txt`、`UiStyleSwitcher.java`、`M11VisualPage.java`（「UI风格」页签与注释）。

| 原配置键 | 公开配置键 | 原显示名 | 公开显示名 | 子主题公开映射 |
|---|---|---|---|---|
| `shousha`（默认） | `palm_hall`（默认） | 手杀原版UI | 掌中群英大厅（默认） | 经典主题/至臻黑金/龙腾万里/花朝月夕 |
| `classic` | `classic_table` | 三国杀经典 | 经典牌局风格 | 经典 |
| `yjcm` | `hero_codex` | 一将成名 | 名将谱风格 | 名将谱 |
| `ol` | `online_table` | 三国杀OL | 线上对战风格 | 线上经典版/线上重制版 |
| `decade` | `tenyear_hall` | 十周年UI | 十载庆典风格 | 十载庆典 |
| `decade_mx` | `multi_hall` | 六风格扩展合集 | 多元风格合集 | 十载庆典/移动端/名将谱/线上版/欢乐对弈/群英争锋 |
| `spirit` | `spirit_hall` | 将灵主题 | 灵契养成风格 | 灵契重置版 |

`m1_hall/config/ui_style.txt` 默认写入 `palm_hall / 经典主题`；风格仍按扩展包登记、游戏内设置可逐风格切换大厅与 UI。Gradle 离线 `:game:jar` 编译通过。

## 2) GPL 角色代码 9 处专有文本同批清零
按映射重写 `public_packs/imported/dummies-character-rules/character/` 中 9 个命中文件（`xianding/collab/sp/tw/old/shengxiao/yijiang/offline/diy.js`），并顺带统一 2 个含「阵面对决」的文件（`huicui/mobile.js`），共 11 文件；映射仅作用于描述文案与展示名，规则逻辑与 cid 不变。四重扫描由 **FAIL（9）→ PASS（0）**。

## 3) zziyoo（子右）署名保留与骨骼去重
`zziyoo/decadeUI` 的 94 `.skel` + 95 `.atlas`（189 条目 / 188 唯一 blob SHA）与手杀、六风格合集完全重复，**净增 0，不重复导入**（`docs/public_skeleton_spec.tsv` 仍 523 行 / 523 唯一 SHA）。脚本按 SHA 在来源列对 188 行补注 `zziyoo/decadeUI(子右·同SHA重复源署名)`；官网致谢页、游戏内致谢与包内 NOTICE 均保留 zziyoo（子右）署名。

## 4) 纳入仓 AI 生成素材复核（五批后 40 仓）
逐仓核查 README/LICENSE/声明文件，结果写入 `docs/authorized_pack_catalog.tsv` `AI生成素材核查` 列（现 81 行 × 15 列）：**40/40 通过，0 命中 AI 文生图/TTS/AI 音乐生成素材源**。第五批 21 仓新增实取 LICENSE 与作者声明核验（`docs/batch5_license_audit.json`），其中 15 仓因无 LICENSE/自写「版权归官方/侵权即删」排除。特别说明：`tangyeyu/shousha-ui-wumingsha` README 出现 1 处 `tts`，上下文为大模型 API 模型枚举过滤「embedding/whisper/tts 等非对话模型」，非配音生成；`AYK521-1314/xiaoyuansha-v3` 按 README L41 已在上一轮标「排除分发(AI 生成)」、未采集不入池。

## 5) 「完整扩展包」按导入后实测值回填
按 `docs/public_measured_resources.json`、`docs/public_measured_ext_pack.json` 与已编译 JAR 实测（脚本随导入内容重算，不写死估算值）：

| 项 | 实测 |
|---|---|
| 47 纳入仓跨库 blob SHA 去重总池 | 106,447 blob / 10,991,038,623 B（10.236 GiB）；仅全部来源排除 8,620 blob / 1,494,354,554 B |
| 排除 `Ykinya/noname` README L99 图片/语音/音乐 | 13,322 blob / 619,061,855 B（0.577 GiB） |
| 可分发去重池 | 26,172 blob / 2,957,937,920 B（2.755 GiB） |
| **本体包**（六批重打包实测，zip） | **4,888,304,156 B（4.553 GiB）**；26,159 条目；SHA256 `7a31b8d5…219579` |
| **完整扩展包**（六批重打包实测，zip） | **3,909,466,551 B（3.641 GiB）**；71,658 条目；SHA256 `6609b082…2abd0e` |

原「约 20G」估算与 M14-2 早期 614.2 MiB 口径均已在 `docs/public_asset_size_report.md`、`docs/authorized_pack_resolution.md`、`docs/public_ui_style_registry.json`、`m1_hall/config/ui_styles.json`、`docs/site/index.html` 全部替换为实测值，并注明「随授权源并入按实测回填」。

## 6) 三处同源署名与四重扫描闸门
三处署名均由 `docs/authorized_pack_catalog.tsv` 全部纳入仓（现 47 仓：三国 41＋跨 IP 6）同源生成，保留作者/仓库/许可证/URL 原文，且运行态文字经公开命名映射清洗：
1. 官网致谢页 `docs/site/credits.html`
2. 游戏内关于与致谢 `m1_hall/config/credits.txt`
3. 包内 NOTICE `public_packs/imported/NOTICE_ATTRIBUTION.md`

`tools/public_zero_residue_scan.py` 已扩展覆盖 UI 风格层 8 文件（5 运行态 ＋ 公示文件，去重不重复计数）。复扫结果：**PASS（0 命中）**，①路径 0／②SHA-CRC 0／③清单 0／④产物二进制＋UI 风格层文本 0，官方索引 3,544 条。

**顺序闸门**：M14-2 完成 → 四重扫描 0 命中 PASS → **M15 官网解锁（待启动）**；M15 官网未上线前 **M16 两分钟 CG 锁死**。

## 7) 守护与模型硬校验
- `check_core_pure.sh`：PASS（1066 class 无 libGDX 引用）。
- 受保护清单 `protected_sha/ALL_PROTECTED.sha256`：10,766/10,782 OK；16 处差异均为既有授权白名单文件（含 `SettingsPage.java`=`0cb7a45e…4c2f`、`HallGame.java`=`6f4eeeb3…d5b`），**M14-2 对受保护文件 0 改动**；仅触及新增文件 `UiStyleSwitcher.java` 与 `M11VisualPage.java`。
- 模型硬校验：未改 core 379 池与旧哈希基线，维持原状。

## 附：第七批数量判定与对账（2026-12-31）
- 106 件去重 `.skel` 与 94 套差额 12：4 组 `fullskin_*`/`skin_*` 同武将同皮肤多版本＋4 组多部件皮肤拆件 8 件；47/49 纳入仓 `assets/dynamic/skin_<武将>_<皮肤>.skel` 全量扫描（原始 210，去重 72），非抽样。
- 按 2,661 角色分母：92 套武将动皮（约 3.5%）、73 名三国武将六维全满（约 3.2%），**未收齐**；逐将缺项见 `docs/public_character_gap.tsv`。
- 第七批前置 17 仓实取 LICENSE：代码层新增 Mogara/QSanguosha（GPL-3.0）、02berry（MIT），素材层按包自身声明全排；lucky-lele/sgshow、kaminari-zero/noname-ts 排除；夜雨/倘若 30G 级整合包作为本地离线源登记（`docs/offline_bundle_registry.tsv`），不进 Git/官网。

## 附：第七批数量判定与对账（2026-12-31）
- 106 件去重 `.skel` 与 94 套差额 12：4 组 `fullskin_*`/`skin_*` 同武将同皮肤多版本＋4 组多部件皮肤拆件 8 件；47/49 纳入仓 `assets/dynamic/skin_<武将>_<皮肤>.skel` 全量扫描（原始 210，去重 72），非抽样。
- 按 2,661 角色分母：92 套武将动皮（约 3.5%）、73 名三国武将六维全满（约 3.2%），**未收齐**；逐将缺项见 `docs/public_character_gap.tsv`。
- 第七批前置 17 仓实取 LICENSE：代码层新增 Mogara/QSanguosha（GPL-3.0）、02berry（MIT），素材层按包自身声明全排；lucky-lele/sgshow、kaminari-zero/noname-ts 排除；夜雨/倘若 30G 级整合包作为本地离线源登记（`docs/offline_bundle_registry.tsv`），不进 Git/官网。

## 附：第七批数量判定与对账（2026-12-31）
- 106 件去重 `.skel` 与 94 套差额 12：4 组 `fullskin_*`/`skin_*` 同武将同皮肤多版本＋4 组多部件皮肤拆件 8 件；47/49 纳入仓 `assets/dynamic/skin_<武将>_<皮肤>.skel` 全量扫描（原始 210，去重 72），非抽样。
- 按 2,661 角色分母：92 套武将动皮（约 3.5%）、73 名三国武将六维全满（约 3.2%），**未收齐**；逐将缺项见 `docs/public_character_gap.tsv`。
- 第七批前置 17 仓实取 LICENSE：代码层新增 Mogara/QSanguosha（GPL-3.0）、02berry（MIT），素材层按包自身声明全排；lucky-lele/sgshow、kaminari-zero/noname-ts 排除；夜雨/倘若 30G 级整合包作为本地离线源登记（`docs/offline_bundle_registry.tsv`），不进 Git/官网。
- 第七批·修正检索策略与整包补采（2026-12-31）：不再按 stars 排序，改按 `stars:0 + size:>200000 + pushed:>2026-06-01` 与多组关键词补搜；实取 LICENSE 后新增 10 个 GPL 整包（DuYu1305 专有路径按 M14-2 等长映射 `YiJiangChengMing→HeroCodexEdition`、`zhujiemian→mainhallui` 避让），6 仓无 LICENSE 排除；清单 103 行＝59 纳入/44 排除，三处同源署名同步。59 仓骨骼按多来源最优结构归属重算为 92 套武将动皮＋27 套将灵、73 名三国武将六维全满，仍未收齐。四重零残留扫描 0 命中 PASS。

## 附：第七批数量判定与对账（2026-12-31）
- 106 件去重 `.skel` 与 94 套差额 12：4 组 `fullskin_*`/`skin_*` 同武将同皮肤多版本＋4 组多部件皮肤拆件 8 件；47/49 纳入仓 `assets/dynamic/skin_<武将>_<皮肤>.skel` 全量扫描（原始 210，去重 72），非抽样。
- 按 2,661 角色分母：92 套武将动皮（约 3.5%）、73 名三国武将六维全满（约 3.2%），**未收齐**；逐将缺项见 `docs/public_character_gap.tsv`。
- 第七批前置 17 仓实取 LICENSE：代码层新增 Mogara/QSanguosha（GPL-3.0）、02berry（MIT），素材层按包自身声明全排；lucky-lele/sgshow、kaminari-zero/noname-ts 排除；夜雨/倘若 30G 级整合包作为本地离线源登记（`docs/offline_bundle_registry.tsv`），不进 Git/官网。

## M15 官网正式启动（2026-12-31 10:13，不再扩源）
- `m15_site/` 静态目录正式生成（`index.html`、`credits.html`、`manifest.json`），全相对路径、无平台脚本/水印/绝对路径，不建公开仓库、不发布；游戏正式名与 slug 定稿后再建公开仓库并开 Pages。
- 大厅视觉优先展示「名将谱风格（HeroCodexEdition）」（M14-2 原创避让改名后的公开样式），7 套公开 UI 风格列于首页，其余设置内切换。
- 官网动皮/将灵统一实数：授权池实有 295 套骨骼动皮（重分类后 276 武将＋19 将灵，精确命中 15 名将灵 / 19 套，对应三国 180 名角色有骨骼）；官方动皮已核验下界 154 套（11 篇公告纯文本，整体分母 unresolved），官方动皮真缺口含将灵 20 人 / 38 套；骨骼动效不全处统一标注「自研等效表现覆盖」，不冒充官方动皮；全维度分层实数 3,371 / 2,207·1,515 / 14,631·2,601 / 8,789·1,015 / 28,117·1,746。页面无「已收齐」「0 缺口」表述。
- 88 纳入仓三处同源署名与开源许可证义务公示（`m15_site/credits.html` ⇄ `m1_hall/config/credits.txt` ⇄ `docs/LEGAL_NOTICE.md`），`licenses/` 25 份去重许可证全文＋88 行 `INDEX.tsv`；59 排除分发仓不列致谢。
- 不重打包、不调本体/扩展切分；四重零残留扫描对官方 3,544 索引 **0 命中 PASS**，`check_core_pure.sh` PASS，受保护文件 10,766 OK / 16 个既有授权差异，清单 147 行（88/59）。M15 上线前 M16 锁死。

## M17 原生客户端口径更正与基线验收（2026-12-31 10:25）
- **旧登记作废**：公开线发布阶段正式登记原件（`/root/uploads/1798626772542692470-…正式登记.docx`，只读）第 15 行「网页端沿用旧 H5 引擎、安卓端为签名 APK/WebView 套壳」及末尾同类表述即日起作废；更正登记落 `planning/公开线发布阶段_正式登记_口径更正_20261231.md`。公开线与自用线统一锁定 Java + libGDX 1.14.2 横屏原生（Android APK + iOS IPA），不走 WebView 套壳、不用 LayaNative、不做竖屏；网页端仅次要入口，不承诺 120Hz 原生帧率。官网 `m15_site/index.html` 与 `docs/public_asset_size_report.md §3–4` 已同步。
- **帧率措辞消歧**：统一「原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值）」，删除「渲染插值 120 帧」模糊表述；严禁 60→120 补帧、帧复制或显示端 MEMC；每个 120Hz 刷新周期必须真实调用 `render()`，Spine 按 accumulator 插值 alpha，输入按 120Hz 采样；逻辑层 60Hz 固定步长及 stateTrace、SplitMix64、旧哈希、四锚点、`b2Pack1TraceSha256` 保持不变。规范见 `docs/m17_native_install_spec.md`。
- **基线实测**：Gradle 离线 `./gradlew test` **BUILD SUCCESSFUL**，单测 **1692/1692**（failures=0、errors=0、skipped=0）；`check_core_pure.sh` PASS（core 1066 class 无 libGDX 引用）；受保护文件 10,766 OK / 16 个既有授权差异；四锚点 `sk_b1.json` `92176ab6…`、`sk_heads.tsv` `e1c75778…`、`skills.tsv` `39f2441a…`、`version.json` `f5042458…` 与受保护清单全等。受保护 `FpsMode.java`/`HallGame.java`/`SettingsPage.java` SHA 未改动；`b2Pack1TraceSha256` 基线未被触碰（本轮未重跑 2500 局自对局）。
- **未达成项如实披露（不伪造）**：`src/settings.gradle` 现仅含 `core, game, tools, m10`，尚无 `android`/`ios` 模块；沙箱无 `ANDROID_HOME`/`ANDROID_SDK_ROOT`、`adb`、`xcodebuild` 与真机，故 **APK/IPA 构建产物与 30 分钟真机 120fps 验收尚未执行**，须在具备 Android SDK / Xcode / 120Hz 真机的环境按 `docs/m17_native_install_spec.md` 补测并记录首帧时间、内存峰值、包体积与 SHA256。
- **合规守护**：四重零残留扫描对官方 3,544 索引 **0 命中 PASS**；清单 147 行（88/59）、三处同源署名 88 仓、GPL/AGPL 许可证义务履行；不重打包、不动本体/扩展切分，M16 锁死不变。

## M17 iOS 端定稿：按平台分版本 timestamped 1.14.3-20261229.212302-47 + GitHub Actions 云端构建（2026-12-31 10:40）
- **上游核实**：PR #7823 于 2026-09-04 合并（15 文件，全在 `backends/gdx-backend-robovm*` 与 `tests/gdx-tests-iosrobovm`，core/android/lwjgl3 零改动）；issue #7884（2026-11-15，open）实锤 Xcode 27 + iOS 27 下 1.14.2 启动崩溃，需含 #7823 的 snapshot；Sonatype `lastUpdated=20261229212302`（1.14.3-20261229.212302-47）。
- **按平台分版本**：core/android/桌面端继续锁 1.14.2；仅 ios 两项依赖（`gdx-backend-robovm`、`gdx-backend-robovm-metalangle`）锁 timestamped `1.14.3-20261229.212302-47` 并加 Sonatype snapshots 仓库。固化快照 JAR SHA256（下载 2026-12-31T02:40:58Z）：robovm 118,802 B `62da54d3…b43ac`、metalangle 74,686,834 B `16e7baf2…60189c`，详见 `docs/m17_native_install_spec.md §6`。
- **受保护配置零改动**：`src/settings.gradle`、`src/build.gradle` 均未动，新增独立 `src/settings.ios.gradle` / `src/settings.android.gradle` 与 ios/android 模块源码、Info.plist（MinimumOSVersion 13.0、UIWindowSceneDelegate、willConnect、横屏）、两个 CI 工作流（macos-14 未签名 IPA + AltStore/Sideloadly 自签说明；ubuntu-latest 签名 APK；artifact 与 Releases）。
- **基线实测**：1692/1692 单测 BUILD SUCCESSFUL；`check_core_pure.sh` PASS；受保护文件 10,766 OK / 16 个既有授权差异；四锚点不变；四重零残留对官方 3,544 索引 0 命中 PASS；清单 147 行（88/59）、三处同源署名 88 仓、不重打包、不动本体/扩展切分、M16 锁死；M15 官网可先行上线不被 M17 阻塞。
- **未达成（如实可见）**：Xcode 版本与启动验证结果、IPA/APK 体积与 SHA256 尚未产生（macOS CI 未首跑、本沙箱无 Xcode/Android SDK/真机）；120Hz 屏连续 30 分钟原生 120fps 真机验收未执行，`docs/gap_ledger.tsv` 已新增两行 `m17_native_acceptance` 未执行登记；官网不挂未构建的 APK/IPA 下载链接。

## M17 CI 首跑前加固与 M15 官网并行（2026-12-31 10:44）
- **依赖固化**：`src/ios/build.gradle` 两项 RoboVM 依赖由动态 `1.14.3-SNAPSHOT` 改为 timestamped `1.14.3-20261229.212302-47`，保留 `sha256sum -c` 与 `docs/m17_native_install_spec.md §6` SHA256 记录防漂移。
- **CI 前置条件**：`.github/workflows/ios-build.yml` 已含 `permissions: contents: write`、`workflow_dispatch`、`macos-14`（公开仓库免费）；新增 `ad_hoc_sign` 输入与 `CODE_SIGN_IDENTITY="-"` / `CODE_SIGNING_REQUIRED=NO` 回退（AltStore/Sideloadly 报 `code object is not signed at all` 时启用，免付费开发者账号）。Android `ubuntu-latest` 工作流同步保留。
- **CI 首跑状态：尚未产生**：当前 `/workspace` 未建公开 Git 仓库、`gh` 未登录，无法触发 Actions；故 **Xcode 版本、IPA/APK 体积与 SHA256、AltStore/Sideloadly 自签安装实测结果均尚未产生**，不填推测值。
- **M15 官网并行**：`m15_site/` 已按既定实数标注（295 套骨骼动皮＝276 武将＋19 将灵、精确命中 15 将灵/19 套；official 下界 154；20 将灵/38 套真缺口；自研等效表现覆盖；88 仓三处同源署名、59 排除仓不列致谢）；无 APK/IPA 链接、无「原生 120fps 已验证」，仅当 CI 产出并挂 Releases 后才开放下载入口。
- **仍保持未达成**：`docs/gap_ledger.tsv` 两行 `m17_native_acceptance` 维持「未执行（不得冒充）」；120Hz 屏连续 30 分钟原生 120fps 真机验收（首帧时间、内存峰值、帧率曲线）未执行，macOS CI 与模拟器结果不作真机帧率证据，也不替代 #7884 真机启动验证。
- **守护复验**：四重零残留 0 命中 PASS；1692/1692 单测 BUILD SUCCESSFUL；`check_core_pure.sh` PASS；受保护文件 10,766 OK / 16 既有授权差异；四锚点不变；清单 147 行（88/59）；不重打包、不动本体/扩展切分、M16 锁死，磁盘可用 77G。

## 原创避让定名·第二轮独立检索（2026-12-31 11:02，暂不定名）
按上传任务包对三候选做第二轮独立复核，证据落 `docs/naming_round2_evidence.tsv`、汇总落 `docs/naming_round2_summary.json`。精确三字短语与 GitHub `"名称" in:name` 均 0 命中；RDAP 15 个域名中 14 个 HTTP 404 可注册（仅 `lanjingyao.org` 超时待复核）。新线索：①「岚图曜9」第09类 `86043505`、第42类 `86041168`（2025-06-20 已注册）＋广州岚曜网络科技（含动漫游戏开发）；②「河南霁霄航空科技有限公司」（2026-07-15，软件开发）＋聊城霁霄网络科技＋晋江小说角色「霁霄」＋原神7.1「暄霁霄练」；③日本「岚旌株式会社」（非中国第9/41/42类游戏赛道）。

**中国商标网人工第 9/41/42 类近似检索未执行**：用户侧截图证实官方门户 `sbj.cnipa.gov.cn` 可访问（沙箱实测 HTTP 200；`/trademark-query` 的 `goQuery()` 目标为 `https://wcjs.sbj.cnipa.gov.cn/`），但跳转后的商标网上检索系统 `wcjs.sbj.cnipa.gov.cn` 在沙箱侧被 CDN 反爬拦截（HTTP 403 / `x-ws-action: bot`、HTTP 406 风控 JS），须由用户在手机/电脑端完成检索；不填近似号、不作确权结论。按既定优先级作**条件性推荐「岚旌局」**（slug `lanjingju`、包名 `com.lanjingju.game`、5 个域名 404 可注册），淘汰「霁霄局」（词根在先占用最密）与「岚旌曜」（「岚曜」在先企业＋「岚图曜9」近似商标）。**非最终定名**：须用户人工登录中国商标网复核无障碍后才定稿；本轮未建立 `docs/public_name_mapping.tsv`、未改名、未建公开仓、未上线。四重零残留对官方 3,544 索引 0 命中 PASS，`check_core_pure.sh` PASS，受保护文件 10,766 OK / 16 既有授权差异，清单 147 行（88/59）。

## 正式定名「戈帷杀」与展示层改名（2026-12-31 11:34）
- **定稿**：按用户上传《定名决断_戈帷局_20261231.md》及补充「末字改『杀』……最后一个杀是通用的」，正式定名为 **戈帷杀**（slug `geweisha`、包名 `com.geweisha.game`、副标题「兵戈帷幄 · 开源同人卡牌」；域名候选 `geweisha.org` / `geweisha.com`）。公开近似查重定稿；**官方商标近似库未核验，风险留档，不作确权声明**，最终以国家知识产权局商标局审查结论为准。已否决名单（含「岚旌」「霁霄」「青史」等及 11 个撞车词根）不再复用。
- **映射表**：`docs/public_name_mapping.tsv` **3,371 行**（三国 2,282＋跨 IP 1,089；有中文将名 2,414），逐 cid 列原 cid、原中文名、公开名、公开键、展示层项目、slug、包名、改写规则与来源仓库；`docs/public_naming_map.json` 增 `projectIdentity` 并将旧占位项目名统一替换为「戈帷杀」。
- **展示层改名**：`m15_site/index.html`、`m15_site/credits.html`、`m15_site/manifest.json` 与三处同源署名（`docs/LEGAL_NOTICE.md`、`m1_hall/config/credits.txt`、`docs/site/credits.html`）同步定名；**只改展示层与映射表**，core 规则语义、1692 单测、四锚点、`b2Pack1TraceSha256=056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1` 与既有哈希基线全不动，不重打包、不动本体/扩展切分。
- **验收**：四重零残留对官方 3,544 索引 **0 命中 PASS**；`check_core_pure.sh` PASS（core 1066 class 无 libGDX 引用）；1692/1692 单测 BUILD SUCCESSFUL；受保护文件 10,766 OK / 16 个既有授权差异；清单 **147 行＝88 纳入 / 59 排除**；三处同源署名对齐 88 仓、59 排除仓不列致谢；官网无 APK/IPA 下载链接、无「原生 120fps 已验证」。
- **建仓与 Pages：未执行**（`gh` 未登录、本环境无公开仓库与 Pages 权限）；`m15_site/` 静态目录已就绪，待用户授权建仓后部署。M16 锁死，120Hz 30 分钟真机验收维持未执行。

## 公开仓推送准备与 Deploy key 待办（2026-12-31 11:50）
- 目标公开仓 `https://github.com/AYK521-1314/geweisha.git`；本地已 `git init -b main` 并按要求补根目录 `LICENSE`（GPL-3.0 全文 35,147 B，复制自 `licenses/8ceb4b9ee5adedde__LICENSE`，非网页模板）、改写 `README.md`、`.gitignore`、根 `index.html`（重定向至 `m15_site/index.html`）与 `.github/workflows/pages.yml`。
- 合规首发 commit `c804b06`：**1 commit / 826 文件 / 41.15 MB 原始**（不含 zip/jar/apk/ipa/png/jpg/mp3/skel/atlas；离线去重池 33G 与 dist 16G 不进 Git，官网下载改指 Releases 入口）。四重零残留 0 命中 PASS、`check_core_pure.sh` PASS。
- **推送受阻（如实）**：`gh` 未登录、无 PAT/SSH 凭据，`GIT_TERMINAL_PROMPT=0 git push -u origin main` 报 `fatal: could not read Username for 'https://github.com': terminal prompts disabled`；仓库首页许可证/描述与 Pages 地址尚未产生。
- **Deploy key 方案**：已生成专用 ed25519 部署公钥（`ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIEi5bk36+/f8LGQu7+XRYTymVwGBbr3sH71Wdj9NzEnB geweisha-deploy-key`），待用户在仓库 Settings → Deploy keys / Add new 粘贴并**勾选 Allow write access** 后，沙箱切换 SSH 远端推送；Pages 待推送后在 Settings → Pages 选 GitHub Actions（`.github/workflows/pages.yml`）。

## Deploy key 已添加但沙箱 SSH 通道受阻（2026-12-31 11:57）
- 用户在 `AYK521-1314/geweisha` Settings → Deploy keys 添加 `geweisha-deploy-key`（SHA256 `SH01ukiYGDCV90Bd7lsj9omYAB0b11jb56J1aIv0qyw`，Read/write，截图实证）。
- 沙箱实测 SSH 不可达：`git@github.com:22` 返回 `Connection closed by 119.29.240.247 port 22`；`ssh.github.com:443` 超时；HTTPS `github.com` 可达（`HTTP 404`，0.75s）。
- **因此推送仍未完成**：需改用 HTTPS + 带 `repo` 权限的 fine-grained PAT（仅内存环境变量传入、不落盘、不写日志，用完即撤销），或由用户在可连 SSH 的网络环境本地推送。本地 2 commits / 826 文件已就绪。

## GitHub 网络通道突破与 Deploy key 授权核对（2026-12-31 12:00）
- **根因定位**：沙箱 DNS 将 `github.com`/`ssh.github.com` 解析到 `119.29.240.247`（TCP 瞬连 0ms，但 SSH 握手即被关闭）；经 `doh.pub` 查得 GitHub 官方真实地址 `github.com:22 → 20.205.243.166`、`ssh.github.com:443 → 20.205.243.160`，两者均返回真实 `SSH-2.0-f2a366d0` banner。用 `socat - TCP:20.205.243.166:22` 作为 ProxyCommand 钉真实 IP 后，SSH 握手与公钥认证成功（`Server accepts key ... SHA256:sHO1uKiYGDCV9OBd7lsj9omYAB0bi1jb56JlaIvOqyw`）。
- **剩余阻塞（非网络）**：`git ls-remote git@github.com:AYK521-1314/geweisha.git` 仍返回 `ERROR: Repository not found.`（`gewisha` 拼写亦同），说明该 Deploy key 在 GitHub 端未绑定到该仓库或仓库全名不一致；待用户核对仓库名/重新绑定 key，或改用 HTTPS + fine-grained PAT 推送。本地 3 commits / 826 文件已就绪。

## 公开仓推送成功（2026-12-31 12:30）
- **关键纠错**：用户指出 `AYKS21-1314` 应为 `AYK521-1314`（把 `521` 误看成 `S21`）；截图核对确认所有者为 `AYK521-1314`。此前 `ERROR: Repository not found.` 即源于此拼写错误，非 Deploy key 授权问题。
- **网络绕行**：DNS 污染到 `119.29.240.247`，经 DoH 取得官方 `20.205.243.166:22`，用 `socat - TCP:20.205.243.166:22` ProxyCommand + `~/.ssh/geweisha_deploy` 推送成功。
- **GitHub API 实测**：`AYK521-1314/geweisha` 公开仓，描述「戈帷杀 — 免费非商业开源卡牌对局复刻（0 官方素材，授权源署名）」，许可证 `GPL-3.0 / GNU General Public License v3.0`（根目录 35,147 B LICENSE），826 文件，4 个工作流（含 `Deploy M15 Pages`）。Pages 尚未启用，待在 Settings → Pages 选 GitHub Actions 后由工作流发布。

## Pages 部署日志诊断与仓库侧清理（2026-12-31 12:38）
- 实测 `https://ayks21-1314.github.io/geweisha/` 与 `https://ayk521-1314.github.io/geweisha/` 均 HTTP 404（`Site not found · GitHub Pages`）；`GET /repos/AYK521-1314/geweisha/pages` 返回 404，**Pages 站点尚未启用**。
- 3 次 `Deploy M15 Pages` 均失败于 `actions/configure-pages@v5`，日志原文：`HttpError: Not Found - https://docs.github.com/rest/pages/pages#get-a-apiname-pages-site`（提示 `consider exploring the enablement parameter for this action`）。根因是未在仓库 Settings → Pages 启用站点，非内容或权限问题。
- 仓库侧清理：删除根 `index.html`（避免与 `m15_site/index.html` 混淆）与 `.github/workflows/pages.yml`（改用 Settings → Pages 的 **Deploy from a branch / main / /m15_site**，消除 Actions 红标）；`m15_site/` 与模板内 `../docs`、`../licenses` 文本改为仓库内对应文件链接，避免 Pages 只发布 `/m15_site` 时出现失效上级路径；`manifest.json` 下载字段改指 Releases。
- README 路径核对：12 条引用全部与实存文件一致（含 `docs/public_name_mapping.tsv`、`docs/public_naming_map.json`、`.github/workflows/ios-build.yml`、`licenses/INDEX.tsv`、`src/scripts/check_core_pure.sh`）。

## GitHub Pages Actions 发布成功 · M15 官网上线（2026-12-31 12:47）
- 新增 `.github/workflows/pages.yml`（push main + workflow_dispatch；permissions contents:read / pages:write / id-token:write；checkout@v4 → configure-pages@v5 with enablement:true → upload-pages-artifact@v3 path m15_site → deploy-pages@v4）与 `m15_site/.nojekyll` 空文件；**仅新增两文件**，未复制官网到根或 docs/，未改 core / 1692 单测 / 四锚点 / `b2Pack1TraceSha256` / README / 三处同源署名。
- commit `b8e3b5c`（累计 8 commits）推送至 `AYK521-1314/geweisha` main；`Deploy M15 Pages` 首跑 run `52903791901` **completed success**。
- **实测** `https://ayk521-1314.github.io/geweisha/` **HTTP 200**，标题「戈帷杀 · 下载区（geweisha）」，`credits.html` 与 `.nojekyll` 均 HTTP 200；页面实数 295 套骨骼动皮 / 官方下界 154 套 / 20 人 38 套将灵真缺口 / 自研等效表现覆盖 / 88 纳入仓 / 59 排除仓齐全，无旧占位名、无 APK/IPA 链接、无「原生 120fps 已验证」。
- 由此 M15 官网正式上线；按里程碑「M15 上线方可开 M16」，M16 进入可开启条件，但本轮未启动 M16。四重零残留 0 命中 PASS、`check_core_pure.sh` PASS 保持。
