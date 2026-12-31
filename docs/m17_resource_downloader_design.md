# 戈帷杀 M17 · App 内分片续传资源下载器设计（方案 + 接口）

> 状态：**方案与接口/配置已落地，全量下载器实现待后续迭代**。本轮不修改 core、1692 单测、四锚点、`b2Pack1TraceSha256`、既有包体数值与 SHA256 基线。
> 手机端优先：APK 仅含核心程序 JAR、默认掌中群英大厅与基础资源（远小于 2 GiB，可直接安装）；全量资源由 App 内下载器按分片续传拉取，**全程不需要电脑、不需要手动合并分卷**。既不把本体压缩到 2 GiB 以内牺牲完整性，也不把 16 GiB 资源塞进 APK。

## 1. 资源分层与下载策略

| 层 ID | 内容 | 当前实测实数 | 默认策略 |
|---|---|---|---|
| `BASE`（L0，随 APK） | 核心程序 JAR、默认 `palm_hall` 掌中群英大厅、基础 UI/字体/基础音效、88 仓署名文本、只读离线元数据快照 | 随 APK，体积远小于 2 GiB | 随包安装，不占下载流量 |
| `HALLS_UI`（L1） | 其余大厅/UI 风格：`classic_table`、`hero_codex`、`online_table`、`tenyear_hall`、`multi_hall`、`spirit_hall` | 6 套风格扩展 | 默认不拉，设置内按需增量 |
| `PORTRAITS`（L2） | 武将立绘 | 14,631 件 / 2,601 角色 | 按需增量 / 一键全部 |
| `STATIC_SKINS`（L3） | 静态皮肤（归扩展包） | 8,789 件 / 1,015 角色 | 按需增量 / 一键全部 |
| `SKELETON_SKINS`（L4） | 骨骼动皮（含将灵） | 授权池实有 295 套（276 武将＋19 将灵）；官方动皮已核验下界 154 套、整体分母 unresolved；骨骼动效不全处标「自研等效表现覆盖」 | 按需增量 / 一键全部 |
| `VOICES`（L5） | 语音 | 28,117 条 / 1,746 角色 | 按需增量 / 一键全部 |

- **默认拉基础层**：安装即可进入默认掌中群英大厅；其余五层按角色/风格触发增量下载。
- **一键下载全部**：按 `body` 本体包与 `ext` 完整扩展包两层集合顺序拉取，对齐官网既有实测基线（见 §4）。
- 分层清单机器可读版本见 `docs/resource_downloader_config.json` 的 `layers`。

## 2. 传输设计（HTTP Range 分片 + 断点续传）

- **分片**：默认 8 MiB/片（配置 `transport.chunkBytes`，支持 4/8/16 MiB）；对完整 zip 或单个分卷均按 `Range: bytes=start-end` 请求。
- **断点续传**：本地 SQLite `download_chunks` 表记录 `(source_id, resource_id, chunk_index, start, end, sha256, state)`；重启/断网后只请求未完成分片，已校验分片不重传。
- **失败重试**：对超时、429、5xx、连接复位按指数退避重试（默认 5 次，基础 1 s，上限 30 s，带 jitter）；连续失败后自动切换到下一个可用源并保留已校验分片。
- **Wi-Fi 提示**：单批预计 > 200 MiB 或 `L2~L5` 整层下载时默认仅 Wi-Fi；点击继续并二次确认后方可使用移动网络。
- **后台下载**：Android 前台服务（`FOREGROUND_SERVICE_DATA_SYNC`）+ 系统通知常驻进度；进程被回收后由 WorkManager / 恢复入口基于 SQLite 状态续传。
- **进度展示**：已完成字节 / 总字节、百分比、实时速率、剩余量、预计剩余时间、当前层与分片号；支持暂停、恢复、取消、仅 Wi-Fi 开关与限速。
- **并发**：默认 3 路并发 Range 请求（可配 `2~4`），避免占满手机连接与内存。

## 3. 源配置与切换

`docs/resource_downloader_config.json` 的 `sources`：`active` 指向当前主源，`list` 提供可切换源，运行时可在「设置 → 资源源」切换并测试连通性。

| 源 ID | 类型 | 说明 |
|---|---|---|
| `github-releases` | GitHub Releases 分卷 | 主源。GitHub Releases 单文件 2 GiB 上限，故本体/扩展按 ≤1.9 GB/卷切分（命名模板 `geweisha-body-part-NN.bin`、`geweisha-ext-part-NN.bin`），App 逐卷流式拉取并即时合并解压；卷 SHA256 在分卷实际产出后回填配置，未产出前不填推测值 |
| `oss-cdn` | 对象存储 CDN | 备源。直接对完整 `body_pack.zip` / `ext_pack.zip` 做 HTTP Range 分片，无需分卷；`baseUrl` 待部署后填入 |
| `custom` | 自定义源 | 预留用户自建 base URL（须遵循同一 `manifest.json` 与分片/校验协议），离线可校验 SHA256 后使用 |

- 主源不可用时按 `fallbackOrder` 自动切换；切换不改变已校验分片与总基线。
- 首页与 Release 仍为唯一发布入口；不连任何官方服务。

## 4. 校验、流式解压与存储优化

- **双层校验**：每个分片校验 SHA256（`chunkSha256`），整包合并后校验合并总 SHA256，必须与官网基线逐字节一致：
  - 本体包：`9,445,494,357 B` / `d716ca53ebaa6ee7be206d481435a2793b9765d220329c0f6f06eae2f371fe2a`
  - 完整扩展包：`7,668,814,455 B` / `c9283c16890c23a5c9c1f623beea5ee8893bd45cf538a9e40cafb23d6808ce82`
  - 两包合计 zip：`17,114,308,812 B`
- **流式解压**：分片临时文件按序流入解压器，逐条目校验 ZIP CRC32 后写入目标目录，**立即删除对应分片临时文件**；不落完整 zip 副本、不保留分卷副本，避免解压导致存储翻倍。峰值额外占用约 1 个分片 + 1 个解压条目。
- **纹理格式**：按设备 GPU 扩展探测择优使用 **ETC2**（GLES 3.0 基线）或 **ASTC**（`GL_KHR_texture_compression_astc_ldr`），运行时按层生成压缩纹理缓存；不在下载阶段全量转码。
- **LRU 缓存**：按层设置配额与最近使用淘汰（立绘/皮肤/语音优先按角色热度淘汰），缓存索引入库，卸载单层时释放对应缓存与分片记录。
- **失败隔离**：校验不通过的分片/分卷只删除该片并计入重试，不影响已校验层；合并总 SHA256 不符时中止并回滚该层，不让残缺资源进入游戏。

## 5. 离线元数据与合规边界

- 离线元数据沿用三份既有台账，随基础层/清单快照分发，不重新发明口径：
  - `docs/gap_ledger.tsv`
  - `docs/public_character_gap.tsv`
  - `docs/dynamic_skin_existence_index.tsv`
- 帧率口径为「原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值）」，禁补帧/帧复制/MEMC；**真机 30 分钟 120fps 验收未执行**，不写「原生 120fps 已验证」。
- 0 官方素材、四重零残留官方 3,544 索引 0 命中；88 纳入仓三处同源署名随包（`m1_hall/config/credits.txt` ⇄ `docs/LEGAL_NOTICE.md` ⇄ `m15_site/credits.html`）；59 排除仓不列致谢、不进公开包。
- 非商业、免费、无真实充值、不接入官方服务；iOS IPA 尚未产出，不挂直链。

## 6. 已落地文件与后续里程碑

| 文件 | 作用 |
|---|---|
| `docs/m17_resource_downloader_design.md` | 本设计文档 |
| `docs/resource_downloader_config.json` | 分层清单、传输参数、主备/自定义源、基线 SHA256、校验与缓存策略 |
| `src/game/src/main/java/com/sgsreplica/game/resource/ResourceDownloader.java` | 纯 JDK 17 接口与数据模型（不触碰 core 与现有类） |

后续迭代：① 按基线切分 Releases 分卷并回填卷 SHA256；② 实现 HTTP Range + SQLite 续传与前台服务；③ 实现流式解压 + 双层 SHA256 校验 + LRU；④ 接入 6 层触发入口与设置页。
