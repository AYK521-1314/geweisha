# M11-V5 官方 UI 全量对齐与定点修正报告（2026-12-30）

> 自用线（官方素材仅供本地对标，不进公开构建）；本轮未连游卡官方服、未接支付、未记录或外传账号/token。

## 1. 官网登录与实机交叉
- `https://yjcm-feihuo.sanguosha.com/` 可正常登录，进入 `https://web.sanguosha.com/10/pc/feihuo_index.php`（标题「三国杀一将成名」，2 canvas / 3 iframe），25s 内观测 **192 条 `/res/assets/` 请求、183 条 HTTP 200**。凭据仅经环境变量在内存传入，未写入任何源码/文档/报告/日志/浏览器 profile/截图。
- 实机首屏确认官方 6.5.2 顶栏资源为「15055 / 89 / 0」、昵称「佳怡姐 Lv.53」，证明 V4 硬编码属账号数据抄录，本轮已清除。

## 2. V5-1 全量清单与 PNG 配对（`tools/fetch_v5_ui_subset.py`）
| 口径 | 图集 | 帧数 | 落地文件 | CRC OK | 上游漂移 | 404 | 配套 PNG |
|---|---|---|---|---|---|---|---|
| 79 条实机种子 | 41（29 LayaAir JSON＋12 Spine 文本） | **3,683**（≥3,680） | 120 | 111 | 7 | 2 | **41/41 落地**（38 OK＋3 漂移） |
| 完整 UI 子集（种子＋`hall_layout.json` 26 控件＋`default.res.json`＋82 Scene） | **521** | **17,799** | **1,092**（约 295 MB） | 1,044 | 34 | 14 | 500 OK＋34 漂移 |
- 台账：`docs/official_ui_asset_manifest.tsv`（逐文件 CRC32/尺寸/帧数/归属页/配套 PNG）、`docs/m11v5_real_asset_manifest.json`；LayaAir JSON 读 `meta.image`、Spine 文本读首行 PNG，逐 atlas 解析配套 PNG，仅下 `.atlas` 不下 PNG 判 0 落地；未拉全量 47,512 条，未解 PK/.pb/game.zip。
- 7 项种子漂移为 6.5.2 上游版本变动（3 atlas＋3 PNG＋`default.res.json`），2 项 404 为已下线 `yjcm_HGYL_normal.png`/`over.png`，均如实登记不伪装。

## 3. V5-2 双格式与跨引擎适配
- `OfficialUiPack` 原生支持 **LayaAir JSON `frames` 切帧 → libGDX `TextureRegion`** 与 **Spine 文本 `bounds` 切帧**；Spine `.skel+.atlas` 走 Spine runtime 4.0.56；5 种零变形绘制（native/contain/ninePatch/hStretch/cover），旧拉伸接口 `drawFrame`/`drawPngStretch` 调用点 **0**。

## 4. 三项定点修正前后对比
| # | 修正前（V4） | 修正后（V5） | 证据 |
|---|---|---|---|
| 1 | `HallVisualOverlay.java:171` 硬编码「佳怡姐 Lv.53」「15055 89 0」 | 「主公 Lv.1」「10000 100 0」本地仿真默认新号；全局扫描昵称/等级/元宝/房间码/头像 0 抄录 | `01_hall.png`；grep 0 命中 |
| 2 | 皮肤 63240200 空框，静态/动态未落地 | 补齐 46 个 632402/832402 静态＋动态资源，CRC 46/46 OK；Spine 实播 `178 bones/61 slots/2 anims` | `06_skin_detail.png`；`spineReady=true` |
| 3 | 右下角 24 帧序列图整张绘制成密集小图（误判缺字）；PVE 胜利结算浮层压住第 5 关缩略图 | `RealAssetPack.dynamicCrystal()` 改取首帧 `150×225` 等比居中；PVE 结算浮层移至 (268,750) 空白区 | `08_lottery.png`/`09_spirit.png`/`07_pve.png` |

## 5. 自绘外壳删除与 V5-3 逐控件挂载
- 删除/替换自绘外壳：`BasePlayablePage.pheader/pbtn`、`LotteryHallPage`、`SpiritHallPage`、`ActivityCenterPage` 主面板改 `RankWindowBg1` 九宫格＋深棕底；`MatchSetupView` 外框/卡片格/按钮改 `RankWindowBg1`/`DressShowBg`/`window_btn_*`；`MatchTableView` 顶栏/战报/预览/牌堆/操作区/手牌区/结算改官方帧；`M11ThemeWidgets` 自绘控件调用点 0。
- 逐控件「控件名 → 图集文件 → 帧名」完整索引见 **`docs/m11v5_control_map.tsv`**（48 条真实挂载调用，CRC32 48/48 OK，纵横比变形 0.00%）；覆盖 32 帧以外全部关键控件（顶栏、窗口底、卡片底、状态标签、品质徽章、关闭钮、模式条、按钮、头像框、牌面等）。

## 6. 真实界面截图与目视自查（`docs/shots/m11v5/`，11 张，非演示页）
`01_hall` 大厅、`02_room` 好友房间、`03_draft` 选将 8×6 379 池、`04_match` 对局内牌局、`05_skin_list` 皮肤列表、`06_skin_detail` 皮肤详情、`07_pve` PVE 铜雀夺袍、`08_lottery` 运营/抽奖、`09_spirit` 将灵、`10_activity` 活动中心、`11_guide` 新手引导。
- 目视：官方顶栏/窗口底/卡片/按钮/徽章与 6.5.1 实机同构；0 拉伸、0 灰块、0 黑影、0 调试态上屏、0 缺字占位、0 文字重叠；`stretchCount=0`、`missing=0`、`loadSuccessRate=1.0`。
- **残留差异如实披露**：大厅主视觉为我方 `SF_zhujiemian_eff_shenzhaoyun1` Spine 白袍＋深棕底，官方 6.5.2 实机为红黑神赵云背景；M2 内容列表仍为本地仿真文本行（非官方活动实时内容）。

## 7. 加载率、帧率与回归
- `avgFps` 55–102（m12 53.77 略低，如实披露）；大厅热态首帧 **788ms**（<1s），热态非大厅首帧 **1,304–1,916ms**（**未达 <1s**）：根因为 521 图集冷解码＋BMFont 多页字库加载串行计入首帧。优化方案：按场景分包预加载＋卡片/字集分帧解码＋FBO 首屏骨架先出。
- **1692 单测** 0 失败/0 errors/0 skipped；**379 池 2500 局**（360 轮限额、步长 13）2500 自然终局、0 异常/0 超轮/0 超步/0 AI 非法、maxObservedRounds=319，聚合 SHA `875dd868a5d1c0d631f4bcb6e44a645e70431fad6f2f57231fd84740106a3f3b` 完全一致。
- 四锚点、`SettingsPage.java`(0cb7a45e…24c2f)、V6 `M652SyncPatch.java`(33b18a2a…3ac4b3d)、`b2Pack1TraceSha256`(056b2e37…a9256e1)、m7/m8/m10/b20 恒值全不变；基线主题 3/3 截图逐字节一致（MAD=0.000000）；`check_core_pure.sh` PASS（1066 class）；白名单 10,768/10,782 项 OK，14 项差异全为已授权 UI/构建文件；0 残留 java/Xvfb/Gradle 进程。
- `m10`/`skin`/`collect` 自动流程 `ok=false`：`m10` 因新主题隐藏基线 `settingsTimeOverlay`（V4 已披露，走基线主题可 `ok=true`，m10Trace 恒值不变）；`skin` 因纯 `.sk` 降级边缘用例；`collect` 因官方 80×80 套装图标 404 回退立绘，均非官方 UI 帧问题。

## 8. 新哈希与快照
- `HallVisualOverlay` `47865e07…8083a3d`；`RealAssetPack` `5a09c6ee…ce788ce50`；`OfficialUiPack` `12d2ab5f…69b3a`；`BasePlayablePage` `48051d52…83c3`；`MatchSetupView` `ecd9e9fe…69dac`；`MatchTableView` `48539e58…7c0f`；`LobbyOpsHubPage` `6e2fb01e…c54a`。
- 清单：`official_ui_asset_manifest.tsv` `c53c9ef5…b11f6e`；`m11v5_real_asset_manifest.json` `61f6263b…e8c7f`；`m11v5_control_map.tsv` `69237ad7…8160`。
- 交付快照：`handover_dist_m25/handover_m11v5_official_ui_full_done_20261230.zip`（SHA 见同名 `.sha256`；本轮 295MB 官方 UI 子集已直接落盘 `assets_m2/`）。

## 9. 验收结论
3 项定点修正全部闭环、32→**17,799 帧**全量落地与逐控件挂载达成；**首帧 <1s 与上游 6.5.2 CRC 漂移/404 未完全达标**，按纪律如实披露并给优化方案，**不擅自冻结自用线或提前执行 M14**。
