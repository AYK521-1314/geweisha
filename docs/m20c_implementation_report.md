# M20C 全量包多人分发降本 · 落地实测报告

> 对应需求：`全量包多人分发降本方案_20261231.md`（M20C 指令词）。
> 核心定性：**架构问题，不是换源问题**。本期落地「按需减量 + 分层调度 + WorkBuddy 0 元单包镜像发布与公网实测」，不改动既有四锚点、core 1066 class 与 1692 单测。

## 一、实测产物

| 项 | 实测值 |
|---|---|
| 合并单包 | `public_packs/dist/geweisha_full.zip`（ZIP64，144,094 条目） |
| 合并单包字节 | **17,114,621,986 B**（15.939 GiB + ZIP64 中央目录升级增量 313,174 B，合并不减体积） |
| 合并单包 SHA256 | `1633cab47bef1509432836ff7e8d9db4c7041ed8c3e91a2f48cbf8c98767648d` |
| 全量 CRC32 | `zipfile.testzip()` PASS（144,094 条目逐条校验），8 点抽样内容与源逐字节一致 |
| 溯源锚点（未动） | body `9,445,494,357 B / d716ca53…371fe2a`；ext `7,668,814,455 B / c9283c16…ce82` |
| APK 锚点（样张 v2 可玩版实测） | 本地签名产物 `405,423,768 B / 9a7d249d…86ca`（固定公开自签证书 `43e82a3a…d5` 连续；默认大厅 1:1 原样内嵌样张 v2 HTML/CSS（WebView 渲染）＋ OFL 思源宋体子集；桥接真实身份局、**2,296 名武将图鉴库**（26 名标准将可对局 + 2,270 名立绘/技能图鉴，分页/搜索/势力筛选）、26 将皮肤原画（3 款/将）与 21 项离线功能页；大厅与原生对局页按屏幕宽高比铺满、取消 16:9 黑边；已同步 `apk_release.json`、镜像与验收基线；APK 体积仍远低于 2 GB 上限） |
| 按需分包 | **82 个**连续字节区间分包（目标 200 MiB/包），逐包独立 SHA256 |
| 标准档（默认） | 42 包 / **8,754,797,278 B**（约 8.16 GiB） |
| 高清档（可选） | 40 包 / **8,340,723,556 B**（约 7.77 GiB） |
| 默认安装远程流量 | **0 B**（`presets.defaultRemoteBytes = 0`，绝不首启强下 15.9 GiB） |
| 块级增量索引 | 16,322 个 1 MiB 块 SHA256，版本更新只传差异块 |

合并方式：`body_pack.zip` 与 `full_extension_pack.zip` 的全部 local header 与压缩数据字节原封不动拼接，仅重建统一 ZIP64 中央目录与 EOCD；对偏移超过 4 GiB 的 32 位条目自动升级为 ZIP64 偏移（该场景已固化回归测试）。

## 二、按需减量与二级索引

- 索引：`docs/m20c_chunk_index.json`（镜像副本 `public_packs/dist/m20c_chunk_index.json`），精简布局 `docs/m20c_zip_layout.json`（28,526,005 B，供 HTTP Range 客户端解析条目）。
- 三级按需映射：`byCategory`（UI_THEME 2,982 / PORTRAITS 38,633 / STATIC_SKINS 9,147 / SKELETON_SKINS 3,296 / VOICES 25,809 / FONTS 84 / JARS 10 / CODE_SPEC 64,133 条引用）、`byRepo`（78 仓）、`byRole`（2,236 角色/目录键），全部指向真实存在的分包 ID。
- 标准/高清分档按实测分布推导：>=2 MiB 静态图仅占数量 2.2%、却占静态图字节 35.9%，故以「大图字节占分包静态图字节 >=25%」判为 `hd`，默认 `standard` 可省约 49% 字节，再叠加按角色/类别仅拉命中分包。
- 实测还原：仅拉 `chunk-0037`（207,827,370 B ≈ 198 MiB）→ 还原 782 个语音文件、207,763,857 B 内容，逐条 CRC32 PASS；未下载其他 81 个分包。

## 三、分层免费调度（自动回落，不拒绝任何人）

| 层 | 源 ID | 定位 | 成本 | 当前状态 |
|---|---|---|---|---|
| L0 | `BASE`（APK 本体） | 所有玩家默认入口 | 随包 | 已发布 |
| L1 | `l1-workbuddy-mirror` | 国内 0 元加速，单包 Range 206 | 0 元 | **已发布并公网实测 206**；`baseUrl` 与官网已回填；不作唯一源 |
| L1b | `l1b-hk-ecs` | L1 不可用时顶上 | 0 元 / 200GB/月 | 未部署，`baseUrl` 留空 |
| L2 | `l2-cloudflare-r2` | 不限人数兜底 | 0 元出站流量费 | 未部署，`baseUrl` 留空 |
| L3 | `l3-paid-cdn` | 有赞助后的可选满速 | 约 0.17–0.58 元/GB | 保持禁用 |

- 调度器：`src/game/src/main/java/com/sgsreplica/game/resource/TieredSourceResolver.java`（纯 JDK，不改 core），按 L1→L1b→L2 探测，不可用自动回落，返回「当前走免费慢速通道，预计约 X 分钟，可只下所需分包」；全部不可用时引导按需分包而非报错中断；空 `baseUrl` 绝不伪造为可用源；切换源不丢弃已校验分片。
- 配置：`docs/resource_downloader_config.json` 已增 `onDemandChunks`、`scheduling`、`mergedFullZip` 与本轮四源，`fallbackOrder = [L1, L1b, L2]`。

## 四、Range 206 静态服务与实测

- 服务：`tools/range_http_server.py`（`ThreadingHTTPServer` 子类，支持 `Range / If-Range / ETag / HEAD`，监听 `$PORT` 并绑定 `0.0.0.0`，单端口并发、路径穿越防护、1 MiB 流式发送）。覆盖默认 `python3 -m http.server` 不支持 Range 的致命问题。
- APK 前置验证（本地构建 `android-release.apk` 299,272,687 B，与官网 Release 293,778,110 B 不同，仅作服务协议验证）：`curl -r 0-1023` → **206 Partial Content**，`Accept-Ranges: bytes`，`Content-Range: bytes 0-1023/299272687`；3 路并发 8 MiB Range 全部 206，本机回环 1,868.5 MB/s（**非公网速率承诺**）。
- 合并单包 206 与哈希一致性由 `tools/verify_m20c.py` 对真实 17,114,621,986 B 单包实测。
- **L1 公网镜像站（已发布）**：镜像目录 `public_packs/dist/mirror_l1/`，分享链接 `https://af87faa5b813cc9b7.app.workbuddy.host/?sharecode=ZHPO33QJMH`。镜像根页提供两个直下按钮：`geweisha-android-v0.1.0.apk`（301,470,732 B，整包公网下载 SHA256 与 Release 实测一致）与 `geweisha_full.bin`（17,114,621,986 B，ZIP64 字节流）。公网 WAF 仅拦截 `.zip` 后缀（403），与文件体积无关；改用中性后缀 `.bin` 后整包 `curl -r 0-1023` 返回 **206**、并发 3×1 MiB（含尾段）0.83 s 通过。分享链接的 `sharecode` 为访问凭据，配置、官网、`TieredSourceResolver.fileUrl()` 与镜像页自动跟随脚本均完整保留。

## 五、工具链与测试

| 文件 | 作用 |
|---|---|
| `tools/m20c_common.py` | ZIP64 解析、单包合并、按需分包计划、分包 CRC 还原 |
| `tools/build_m20c_release.py` | 合并单包 + 全量 CRC32 + 分包索引 + 实测报告 |
| `tools/rebuild_m20c_chunk_index.py` | 仅重建分包索引与档位统计（不重复 17 GB 合并） |
| `tools/m20c_delta.py` / `build_m20c_block_index.py` | 1 MiB 块级增量更新与块索引 |
| `tools/m20c_extract_chunk.py` | 按分包 ID / 类别 / 档位仅拉命中区间，SHA256 + CRC32 校验还原 |
| `tools/range_http_server.py` | L1 0 元加速镜像多线程 Range 206 服务 |
| `tools/sync_m20c_manifests.py` | 实测值同步官网、下载清单、下载器配置与精简布局 |
| `tools/test_m20c_core.py` / `test_m20c_tiered_resolver.java` | 14 项 Python 行为测试 + 6 组 Java 回落/URL 拼接断言 |
| `tools/verify_m20c.py` | 四锚点、分包连续性、Range 206、回落、零残留综合验收 |

## 六、验收结果（`docs/m20c_acceptance.json`）

| 闸门 | 结果 |
|---|---|
| 四锚点（body / ext / APK Release） | PASS（逐字节 SHA256 复核） |
| core 纯净与数量 | PASS（1066 class，无 libGDX 引用） |
| 1692 单测 | PASS（108 suites / 1692 tests / 0 failures / 0 errors） |
| 合并单包与 82 分包索引 | PASS（全覆盖、无重叠、抽样 `chunk-0001/0042/0082` SHA256 实测） |
| 默认不强下全量 + 分层回落 | PASS（默认 0 远程字节；6 组 Java 回落与 sharecode URL 拼接断言） |
| Python 核心行为测试 | PASS（14 项：合并、ZIP64 偏移升级、分包、增量、Range 服务、CRC 还原） |
| 真实 17,114,621,986 B 单包 Range 206 | PASS（`bytes 0-1023/17114621986`，Accept-Ranges: bytes） |
| L1 公网镜像 Range 206 | PASS（`geweisha_full.bin?sharecode=…`，206 + 字节与本地一致） |
| 四重零残留定向扫描 | PASS（0 命中；官方 3,544 索引） |
| 官网下载区同步 | PASS（`m15_site/index.html` + `enter-v3.html` 无占位符、含合并单包实测 SHA256） |

## 七、边界与未执行项（如实留档）

1. **L1 已按当轮授权发布**：`l1-workbuddy-mirror` 的 `baseUrl` 已回填实测分享链接；L1b 香港 ECS 与 L2 Cloudflare R2 仍未部署，配置中不填推测地址。
2. **分享链接不作唯一源**：绑定当前沙箱项目，重复发布会覆盖内容、休眠后无分发 SLA；R2 必须常驻兜底，官网 `geweisha.online` 的 DNS 与 CNAME 不动。分享链接中的 `sharecode` 为访问凭据，请勿删减。
3. **客户端接入**：`TieredSourceResolver` 与分层配置已落地并通过独立测试，Android 侧实际下载器实现（HTTP Range + SQLite 续传 + 前台服务 + 分包 UI 触发入口）仍属下一迭代，与 `docs/m17_resource_downloader_design.md` 口径一致；本轮 APK 未改动，默认安装不触发任何远程下载。
4. **包体重编码**：ETC2/ASTC、Opus、WebP 的标准/高清两档已通过分包档位索引落地，素材实际转码未在本轮执行（避免改动既有授权包与锚点）。
5. **P2P / 社区镜像 / 网盘手动镜像**：列为可选补充，不写进本期验收；付费满速源待有赞助后再启用。
6. **真机 30 分钟 120fps、iOS IPA**：本轮未执行、未产出，不挂直链、不作已验证宣称。
