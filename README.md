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

## 边界与状态

- 非商业、免费、无真实充值；不含任何官方原资产，不接入官方服务。
- 不整包入 Git：离线去重池与构建产物在 Releases 分发；CI 未产出并挂 Releases 前，官网不挂 APK/IPA 下载链接。
- 官网动皮口径：授权池实有 295 套骨骼动皮（276 武将＋19 将灵，精确命中 15 将灵/19 套）、官方动皮已核验下界 154 套（整体分母 unresolved）、20 将灵/38 套真缺口；骨骼动效不全处由自研等效表现覆盖，不冒充官方动皮。
- 120Hz 屏连续 30 分钟原生 120fps 真机验收维持未执行；帧率口径为「原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值）」。
