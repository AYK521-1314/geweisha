# 戈帷杀（geweisha）

「兵戈帷幄 · 开源同人卡牌」——Java + libGDX 1.14.2 横屏原生客户端（Android APK / iOS IPA），官网静态目录见 `m15_site/`。

- 正式名称：**戈帷杀** · slug `geweisha` · 包名 `com.geweisha.game`
- 定名依据：公开近似查重定稿；**官方商标近似库未核验，风险留档，不作确权声明**，最终以国家知识产权局商标局审查结论为准。
- 授权与署名：`docs/LEGAL_NOTICE.md`、`m15_site/credits.html`、`m1_hall/config/credits.txt` 三处同源，逐仓许可证全文见 `licenses/` 与 `licenses/INDEX.tsv`。
- 公开名映射：`docs/public_name_mapping.tsv`（3,371 行）与 `docs/public_naming_map.json`，只改展示层与映射表，不动 core 规则语义。
- 构建：`cd src && ./gradlew test --offline --no-daemon`（1692 单测）；iOS/Android 云端构建见 `.github/workflows/ios-build.yml`、`.github/workflows/android-build.yml`。
- 测试与合规守护：`bash src/scripts/check_core_pure.sh`、`python3 tools/public_zero_residue_scan.py`（官方 3,544 索引 0 命中）。

## 许可

本仓库自研代码与构建脚本采用 **GNU GPL v3.0**（见根目录 `LICENSE`，全文复制自项目既有 `licenses/8ceb4b9ee5adedde__LICENSE`，非网页模板）；各纳入仓素材按其自身许可证与作者声明使用，完整清单见 `docs/authorized_pack_catalog.tsv`（147 行＝88 纳入 / 59 排除）与 `licenses/`。AGPL-3.0 仓按网络条款公开完整对应源码并保留三处同源署名。

## M37 30G 资源流畅化治理（壳层，内核零改动）

- 交付物：可安装一体包 `内测产物/M37/geweisha-allinone-com.geweisha.game.apk`（`versionCode=4`，同包名同签名覆盖升级，M37-F2 收尾补充版，`1,331,888,712 B`，SHA256 `3cb0180547a9eea465adf0252cc4c0eb65aa0fcaa2b5197cc13299829d837b32`，与 `public_packs/dist/mirror_l1/release.json` 及镜像首页三处一致）；验收 `内测产物/M37/m37_流畅化验收报告.json`、`内测产物/M37/m37_补充验收报告.json`；优化前后对照 `内测产物/M37/m37_优化前后对照报告.md`；WebView 协议与 SW 降级 `内测产物/M37/m37_WebView协议与SW降级说明.md`；真机待执行 `内测产物/M37/m37_真机验收结果_未执行.json` / `m37_真机验收操作手册.md`。
- **L1 清单化导入**：承接 M36 多源混选排队、Range 读中央目录、STORE 零拷贝、3.9G 懒人包只抽 `extension/`（本体段既不进清单也不落盘）、基础→全量→更新→键位排序、`.tmp_` 原子生效、`.bak_` 备份；新增文件级 `.index.json` v2（扩展名/相对路径/size/sha256/类型/来源包/版本/状态）、SHA256 去重、断点续传与「包数/文件数/去重/剔除本体/耗时」导入报告。
- **L2 资产治理（默认关闭）**：用户主动开启且保留原图可回滚；WebP 与限边长（头像 256 / 卡牌 512 / 立绘 1024）、动态皮肤静态首帧、SHA256 单副本、生成 `assetInfo.json`；音频无原生编码器，仅去重与索引，**不静默转码**；失败跳过并记日志。
- **L3 运行时按需**：全量资源只存应用私有 `Documents/geweisha_pool/extension/`；内核可见 `extension/` 通过 `activation.json` 白名单 + `wrapFs` 清单挂载暴露，启动查表不递归扫描；叠加 Service Worker（原样 `import './service-worker.js'`，内核 worker 逐字节不变）提供按需路由与 CacheStorage LRU；将池仅做可视区懒挂载与离屏位图回收；启动时校验内核 `v1.11.7`，失配自动关闭注入并回退原版。
- **L4 三档画质**：原画质 / 均衡 / 流畅，切换只改 `activation.json` 与挂载，不搬文件、不重复导入；自有设置页「流畅化」使用玄墨 `#14100E`、朱砂 `#8C2A22`、鎏金 `#C8A45C`、玉青 `#6E9B8E`，展示档位、磁盘、索引、缓存命中、去重率、导入报告与优化前后对照。
- **如实限制**：不承诺「全量动态皮肤原画质」达到官方 1.3G 的冷启动速度，这是 WebView 位图内存与 DOM 架构的硬上限，非调参问题；优化前后对照为 `tools/m37_baseline_compare.py` 的可复现壳内模拟数据，真机请以 Perfetto / `dumpsys meminfo` 复核，未编造真机帧率。
- 口径与验收：**本地模拟 118 PASS / 真机 5 项 NOT_MEASURED**（另 F2 壳层补充 `tools/m37_f2_acceptance.py` 35 PASS；真机验收第 0 项 `/_gw/sw_probe → x-gw-sw: alive` 亦 NOT_MEASURED）。命令：`python3 tools/m35_ui_build.py` → `python3 tools/m37_build_allinone.py` → `python3 tools/m37_bridge_e2e.py`（51 PASS）+ `python3 tools/m37_runtime_e2e.py`（13 PASS）+ `python3 tools/m37_supplement_e2e.py`（31 PASS）+ `python3 tools/m37_perf_acceptance.py`（23 PASS，内核逐字节零改动）+ `python3 tools/m37_f2_acceptance.py`（35 PASS）。F2：上游 `service-worker.js` 逐字节不变，壳层将注册改道到叠加 worker（非关闭注册，`registered=false` 仅为探针初值），真机第 0 项以 `/_gw/sw_probe` 判定并回传自动降级清单挂载结果；`activate` 清理旧 `gw-assets-*` 缓存与陈旧上游 registration；旧 `extension/` 迁移优先同分区硬链接、失败才复制、校验后再删旧目录，冲突写 `_migrate_conflicts.json` 供「保留新/保留旧/手动选择」；空闲预取（默认 24 项）与 LRU 上限可配置，超内存自动降档；4000 节点将池回归验证线性可扩展；DEVICE_TAW 回传包含 logcat、Perfetto、meminfo、截图与判定 JSON。

## 边界与状态

- 非商业、免费、无真实充值；不含任何官方原资产，不接入官方服务。
- 不整包入 Git：离线去重池与构建产物在 Releases 分发；CI 未产出并挂 Releases 前，官网不挂 APK/IPA 下载链接。
- 官网动皮口径：授权池实有 295 套骨骼动皮（276 武将＋19 将灵，精确命中 15 将灵/19 套）、官方动皮已核验下界 154 套（整体分母 unresolved）、20 将灵/38 套真缺口；骨骼动效不全处由自研等效表现覆盖，不冒充官方动皮。
- 120Hz 屏连续 30 分钟原生 120fps 真机验收维持未执行；帧率口径为「原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值）」。
