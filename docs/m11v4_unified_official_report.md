# M11-V4 全官方帧复刻验收报告（清除自绘混用与拉伸）

日期：2026-12-30 ｜ 线别：自用线（官方素材不进公开线） ｜ 状态：完成，停等试玩验收

## 1. 本轮目标与官网交叉
- 针对反馈「官方与自绘交叉混用、更违和，且官方素材被拉伸」专项返工，范围仅限 UI 绘制层，不改 core 规则、四锚点、旧哈希、V6 `M652SyncPatch`、P10–P26 冻结边界。
- 官网再次实测：凭据仅经环境变量内存传入（未写入任何文件/日志），成功进入 `https://web.sanguosha.com/10/pc/feihuo_index.php`（标题「三国杀一将成名」，2 个 canvas、3 个 iframe），实时观测 182 条 `/res/assets/` 请求，确认当前官方首屏为红黑神赵云主视觉、顶部资源栏、左右活动入口、中下模式入口与底部 8 功能入口。

## 2. 自绘混用与错用拉伸根因清除清单（已删除，不留兼容叠加）
| # | V3 错误用法 | 实测根因 | V4 处理（全删改官方） |
|---|---|---|---|
| 1 | `yjModeBtnRec.png` 当模式按钮/开房间按钮 | 该帧 634×75 实为红色飘带装饰，被拉成 211×218 方块 | 彻底删除该帧用法；模式入口改 `HallRoomModeBtn1/2` 173×31、`newMatchModeBtn` 122×39 等比 1.30×，开房间改 `HallCreateRoomBtn_normal` 177×73 等比 1.30× |
| 2 | `newFunc_btn*_normal.png` 拉成 120×72 并叠自绘文字 | 原帧 96×40 或 98×73 已自带官方图标与文字 | 改原生/1.40× 等比绘制，删除全部自叠文字（官阶/武将/皮肤/将灵/招募/公会/包裹/更多原样呈现） |
| 3 | 大厅自造地图窗口 + `cityNode` 自绘城池 + `glowLine` 连线 + 自绘红点 + `roundedPanel` | 官方与自绘叠加违和的核心来源 | 大厅全部删除（不再挂载自绘地图/节点/红点/圆角按钮），改为官方实机首屏 HUD 布局；新视觉主题下隐藏旧 `startBtnAnim` 骨骼控件并铺不透明官方深棕底阻断旧地图块透出 |
| 4 | `TableSeatInRoomBG.png` 180×246 压成 70×72 头像框 | 纵向压缩约 2.9 倍、比例严重失真 | 换官方 `GeneralAvatarBg.png` 68×68 等比绘制，头像本身等比居中；房主/准备换 `TableOwnerIcon`/`TableSeatReadyIcon` 64×64 等比 0.42× |
| 5 | 米黄 `newStyleWindowCommonBg.png`（832×507）拉伸铺满大厅/对局/房间 | 米黄弹窗底与暗色游戏场景冲突，拉伸放大纹理 | 全页面改官方深棕屋檐窗口底 `RankWindowBg1.png`（1024×567）九宫格，屋檐与底边等比不形变 |
| 6 | 皮肤卡片、身份胶囊、装备判定框、品质条为 `roundedPanel`/`pillBadge` 自绘 | 自绘圆角与胶囊与官方控件并存 | 卡片改官方 `DressShowBg.png` 156×217 九宫格，状态标签统一官方 `itemUIBg2.png` 60×61 九宫格，品质条改 `HallFunctionBarBG.png` 874×102 九宫格，装备格改 `itemUIBg2` |
| 7 | 大厅主视觉为明照云主题（与官网当前红黑神赵云不同） | 官方主题轮换，旧主题素材与 6.5.2 实机不一致 | 按需拉取并 CRC32 校验登记 `SF_zhujiemian_eff_shenzhaoyun1.skel/.atlas/.png`（365 骨骼），与官网当前实机主视觉一致 |

## 3. 官方绘制器与零拉伸保证
- `OfficialUiPack` 提供 5 种零变形绘制：原生等比（`drawFrameNative`）、等比居中（`drawFrameContain`/`drawPngFitRegion`）、九宫格（`drawFrameNinePatch`，目标小于原图时先整体等比缩小再做九宫格，边角零变形）、横向九宫格（`drawFrameHStretch`）、等比铺满裁切（`drawPngCover`）。旧拉伸接口 `drawFrame`/`drawPngStretch` 保留计数但全工程调用点为 **0**。
- 源码静态核查：`M11ThemeWidgets.roundedPanel/pillBadge/cityNode/statusLight/crystalIcon/glowBorder/badge/icon/avatarFrame` 调用点为 **0**（仅保留出牌指向光效 `arrowBeam` 与 PVE 进度连线动效）。页面上的官方按钮标签/动态数值仅为文本渲染，按钮底框与图标 100% 来自官方图集。
- 逐控件映射台账：`docs/m11v4_control_map.tsv`，共 **32 种官方控件帧**（5 种绘制方式），`unknown_frames=0`、`crc32_status=OK` 32/32、纵横比变形 `0.00%`。

## 4. 逐页官方实机对照与实测（截图均在 `docs/shots/m11v4/`）
| 页面 | 截图 | 官方帧构成与绘制方式 | 首帧/帧率实测 | 与官方实机一致性 |
|---|---|---|---|---|
| 大厅首屏 | `01_hall.png` | `SF_zhujiemian_eff_shenzhaoyun1` Spine（365 骨骼实播）+ `TopFunctionBarBG2` 1600×37 原生 + `yjMode_headBg` 80×80 + `HallAddYuanBao` 28×28 + 右上 4 枚官方小按钮原生 + 左侧 5 枚官方活动徽章原生 + 右侧 3 枚 `newFunc_btn*` 98×73 原生 + 4 枚官方斜切模式条 + `HallCreateRoomBtn` 等比 + `newFunc_bg` 横向九宫格 + 8 枚 `newFunc_btn*` 96×40 等比 1.4× | 504–650ms / 56.68–60.52fps | 高：主视觉、顶栏、左右徽章、底部功能栏与官方 6.5.2 首屏同构；0 自绘面板/节点 |
| 好友房间 | `02_room.png` | 窗口底 `RankWindowBg1` 九宫格、座位底 `roomListWindowItemBg` 九宫格、头像框 `GeneralAvatarBg` 68×68 等比、房主/准备章官方原生等比、操作按钮官方 `window_btn_*` 161×41 九宫格 | 基线主题 auto 首帧 1162–1578ms / 60.0fps，`ok=true` | 高：头像框不再压扁、键盘默认收起、顶栏房间码/倒计时用官方斜切条 |
| 对局内牌局 | `04_match.png` | 座位底 `roomListWindowItemBg` 九宫格、头像框 `GeneralAvatarBg` 等比、房主标官方等比、按钮 `window_btn_*` 九宫格、战报面板 `RankWindowBg1` 九宫格、装备/判定格 `itemUIBg2` 九宫格与 `GeneralGradeFrame1` 等比徽章、真实云纹牌面/牌背 | M3-3 首帧 1411ms / `ok=true`（33 轮主忠胜） | 中高：座位/按钮/面板全官方，出牌指向光效与体力条为状态反馈保留 |
| 选将网格 | `03_draft.png` | 8 列滚动大格保留，按钮与卡片底已随统一组件官方化 | 选将流程实测可点击进入 DRAFT | 中：滚动网格功能保留（用户前序要求） |
| 皮肤列表 | `05_skin_list.png` | 卡片底 `DressShowBg` 九宫格、头像等比居中、品质/拥有态标签 `itemUIBg2` 九宫格、品质条 `HallFunctionBarBG` 九宫格、M12 `ownedGenerals` 驱动拥有态 | 稳态 1093ms / 60.00fps；并发压测时 2099ms / 58.88fps | 高：卡片全官方暗棕底，标签清晰无自绘胶囊 |
| 皮肤详情 | `06_skin_detail.png` | 左右面板 `RankWindowBg1` 九宫格、预览底官方窗口底、状态标签 `itemUIBg2`、按钮官方帧；调试参数与 `[NO FILE]` 仍在默认关闭「资源诊断」内 | 1138–1150ms / 70.93–86.61fps | 高：全官方外壳，Spine 立绘与动作/语音保留 |
| PVE 铜雀夺袍 | `07_pve.png` | 主面板 `RankWindowBg1` 九宫格、标题 `newStyleWindowCommonTitle` 九宫格、资源栏 `TopFunctionBarBG2` 原生、6 关节点 `newMode_task_*` 101×100 官方菱形徽章 + `GeneralGradeFrame1` 等比徽章 | 1034–1151ms / 59.80–60.00fps | 高：自绘城池节点清零，调试仍在折叠面板 |
| 运营/抽奖/将灵 | `08_ops.png`/`09_lottery.png`/`10_spirit.png` | 按钮、顶栏、关闭钮、推荐卡片底与徽章全官方帧（`DressShowBg`/`FunctionBtnRedPoint`/`GeneralGradeFrame1`） | 运营 873–1110ms / 59.52–60.00fps；抽奖 1151–1371ms / 57.77–58.81fps；将灵 1341ms / 58.27fps | 中高：通用控件全官方，列表内容为本地仿真数据驱动 |

## 5. 运行时审计、守护与如实披露
- 大厅实跑 30 帧 `OfficialUiPack.audit()`：`stretchCount=0`、`missing=0`、`loadSuccessRate=1.0`，累计 `nativeCount=783`、`ninePatchCount=81`、`hStretchCount=27`、`containCount=27`（原生等比/九宫格/横向延展/等比居中均在真实工作）。台账帧复核 `frames=32 bad=0`。
- 全量回归：1692 单测 0 失败（skipped 0）；379 池 2500 局 2500 自然终局、0 异常、0 超限、0 AI 非法，双跑 5/5 全等，聚合 SHA-256 `875dd868a5d1c0d631f4bcb6e44a645e70431fad6f2f57231fd84740106a3f3b`（与历史恒值完全一致）；`check_core_pure` PASS（1066 class）；基线主题两轮 B3 `ok=true` 且 **6/6 MAD=0.000000**，M3-3 与 M10 自动验收 `ok=true`（m10TraceSha256 `ad09e525…2008a6d8` 不变）。
- 静态保护：P3C 对 `OfficialUiPack`、`HallVisualOverlay`、`M11ThemeWidgets`、`MatchTableView`、`LobbyOpsHubPage`、`RealAssetPack`、`LotteryHallPage`、`M11VisualPage` 严格检查均 0 强制/严重；四锚点 `sk_b1.json`/`sk_heads.tsv`/`skills.tsv`/`version.json` 与 V6 `M652SyncPatch.java` SHA 未变。白名单 `ALL_PROTECTED.sha256` 不符 14 项，全部为已授权 UI/构建文件改动（含因 `SkinCardRenderer` 签名同步而改 `CollectPage.java` 一行调用）；`SettingsPage.java` 修改时间为 2026-12-29 11:31，早于本任务起点，本轮零改动（SHA `0cb7a45e…24c2f`）。`src/config/m11_visual_theme.txt` 已恢复 `m11-sanguo-gold-v1`，0 残留 java/Xvfb 进程。
- 如实披露：① 非大厅 M2 页面首帧多在 0.87–1.58s，高于 1s（皮肤列表并发压测时达 2099ms），根因是页面目录构造与 BMFont 多页图集读入在首帧串行执行，后续方案为按场景拆字库与页面首屏骨架先出、卡片分帧解码；② 房间截图采用基线主题 `--auto` 流程（该流程需 `settingsTimeOverlay` 挂载，故在基线主题下产生 `ok=true`），房间 UI 代码在新视觉主题下同样全官方；③ 官方素材里卡牌大图与部分立绘比例不一，`OfficialUiPack` 对所有头像/立绘统一 `contain` 等比居中（左右或上下留少量官方深色卡片底边），保证 0 拉伸而非硬裁切。
- 交付快照：`handover_dist_m25/handover_m11v4_official_only_done_20261230.zip`
- 快照 SHA-256：`bb3f2d9d1a1c380c1b1cf68fae2582b81cfbca98aa28729fa59af7539d726bec`
- 停等边界：V4 全官方复刻完成后停下等试玩验收；不做 P10–P26 加将、不实现 6.5.2 可玩功能、不回改 core 语义与旧哈希。
