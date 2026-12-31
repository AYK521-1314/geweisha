# M11-V2 视觉质感优化验收报告（2026-12-30）

> 本轮只做视觉质感优化，功能范围不扩；1692 单测、379 池 2500 局、旧哈希与 V6 6.5.2 独立补丁层 `core/m14/M652SyncPatch.java` 全保留。自用线按需官方素材，公开线 `officialAssets=false`。

## 1. 六处缺陷修复前后对照（均为真实游戏界面）
| # | 缺陷页 | 修复前（`docs/shots/m11v/`） | 修复后（`docs/shots/m11v2/`） | 闭环要点 |
|---|---|---|---|---|
| 1 | 活动地图 `HallVisualOverlay` | `real_01_hall.png`：灰块占位＋裸红点、蓝虚线选中框、孤立红黄圆点、底图拼接痕 | `after_01_map.png` | FBO 不透明覆盖；6 座立体城池＋连线进度光点＋高亮描边光晕；裸点改金边胶囊角标；底部导航避开「开启征程」 |
| 2 | 好友房间 `MultiplayerRoomPage` | `real_02_room.png`：座位 3/4 黑影、A–F/1–6 键盘全摊、房间码小框压座位 3、说明白字压座位 5 | `after_02_room.png` | 5 座位正式圆角头像框＋真实灰度头像＋「未拥有/灰度」文字角标；键盘收进点击后弹层；房间码与倒计时并入顶部状态栏；说明独立信息行 |
| 3 | 对局内 `MatchTableView` | `real_04_match.png`：5 座位蓝灰空框、简笔牌面、细黄线＋小黄方块箭头、判定/装备空白、战报重叠 | `after_03_match.png` | 真实头像框＋立绘背景＋势力/身份角标；官方云纹牌面贴图＋花色点数；带光效指向动画；装备/判定图标与状态；战报独立面板限行限宽 |
| 4 | PVE 铜雀夺袍 `LobbyOpsHubPage` | `pve_real.png`：第 4 关灰块、第 6 关仅文字、3 调试按钮上屏、「假元宝/假绑元/本地假数据」 | `after_04_pve.png` | 6 关全立体城池＋连线＋缩略图＋解锁态；调试按钮移入默认隐藏「测试工具」；正式资源栏＋规范「本地仿真」角标，0「假」字 |
| 5 | 皮肤页 `SkinPage` | `skin_before.png`：底部品质条裁切、卡片均标「经典形象/模拟拥有」 | `after_05_skin_list.png` | 品质条上移避开页脚且可横滚；真实皮肤全名（如「经典形象·刘备」）＋品质＋缩略图；M12 `ownedGenerals` 驱动已拥有彩色/未拥有灰锁定＋获取途径 |
| 6 | 皮肤详情 `SkinPage` | `skin_legend.png`：右侧大量 `[NO FILE]` 红字、`animLoaded=6/6`/`spineBones`/`awakeType` 上屏 | `after_06_skin_detail.png`、`after_07_skin_diag.png` | 调试信息全部移入默认关闭「资源诊断」；正式页保留真实骨骼立绘与动作/语音切换；诊断展开时才显示路径与 `[NO FILE]` |

## 2. 官方 6.5.1 实机基准对照（`docs/realtime_6_5_1/screenshots/`）
| 对照项 | 官方 6.5.1 实机 | 我方 V2 |
|---|---|---|
| 色彩与材质 | 金棕木质/深褐底、暖金描边、立绘质感 | 统一 `WOOD`/`MAP`/`GOLD` 令牌＋真实官方立绘与牌面云纹 |
| 组件形态 | 圆角面板、立体图标、高亮选中态、柔和投影 | `roundedPanel`/`glowBorder`/`cityNode`/`pillBadge` 全圆角金边，0 直角灰块、0 虚线框 |
| 头像与角标 | 真实头像框、势力/身份/准备角标 | 真实头像框＋灰度占位＋明确文字角标，0 黑影、0 裸红黄圆点 |
| 字体层级 | 标题/正文/辅助三级＋描边对比 | `M2Fonts` title/body/small 三级，精简字集缓存无缺字，0 文字重叠 |
| 状态与数值 | 正式资源栏＋规范本地仿真标识 | 全部页面「本地仿真」胶囊，0「假」字，0 调试按钮/参数上屏 |

## 3. 加载率、帧率与首帧实测（Xvfb + SwiftShader，1600×900）
- 真实素材：`70/70` 原子集 CRC32 ＋本轮新增 `6/6` 牌面/牌背贴图 CRC32 全过（台账 `docs/m11_real_asset_manifest.json`，合计 `76/76`）；`imageSuccessRate=100%`、`animLoaded=6/6`、`spineReady=true`、`spineAnimation=play`、骨骼 bones=252、跳过动画默认 `false`。
- `avgFps ≥55`：大厅 58.88、PVE 58.78、抽奖 60.12、皮肤列表 59.54、皮肤详情 60.16、诊断展开 64.25、基线 B3 60.00；对局 M3-3 `ok=true`（33 轮主忠胜，精确立绘 5/5）。
- **超 1s 如实披露**：本轮已把 V1 的运营 1422ms/抽奖 1427ms/皮肤 1525ms 优化到运营 1303ms、抽奖 1040ms、皮肤列表 1291ms、皮肤详情 1438ms（探针热态 PVE 1008–1121ms），仍未全部 <1s。原因：大厅图集/CRC32 骨架 ~650ms ＋ 全量 3953 CJK 字形 BMFont 缓存解码 ~277ms ＋ 皮肤目录构造 ~47ms 串行计入首帧。方案：进程内共享 BMFont 图集缓存（已落地）＋ M2 页面 FBO 渲染缓存（已落地）；进一步可按页面拆分子集字库或将大厅骨架与字库并行预取。热态基线 B3 两轮首帧 953/937ms 均 <1s、`ok=true`、6/6 MAD=0.000000。

## 4. 缺失语音三分类对账（不在正式界面刷红字）
- **已交接**：8 个 `SoundApplyType` 音效落地，其中 7 项 CRC32 与冻结 `version.json` 一致，1 项上游漂移如实登记。
- **仅引用未落地**：`skinDescAudio` 5810 项鉴赏语音中 3492 项在 `version.json` 有登记、本地按需子集未拉取。
- **在未解容器内**：其余 2318 项语音引用未出现在冻结 `version.json`，归安卓 PK/`.pb`/`game.zip` 未解容器口径。

## 5. 回归与静态保护
- 1692 单测 0 失败（108 个结果文件）；379 池 2500 局 2500 自然终局/0 异常/0 超限/0 AI 非法、双跑 5/5 全等，聚合 SHA `875dd868a5d1c0d631f4bcb6e44a645e70431fad6f2f57231fd84740106a3f3b`。
- 10 旧池首种子哈希全原值；`b2Pack1TraceSha256`=`056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`，`m10`=`ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8`，`b20`=`18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`，ops/lottery/spirit/m12/m13 全 `ok=true`。
- `check_core_pure.sh` PASS（1066 class）；新增/修改方法 P3C `--strict` 0 强制/严重；白名单不符恰 12 项＝原 9＋授权 `SkinPage`/`MatchTableView`/`SkinCardRenderer`；四锚点与 `SettingsPage.java` 未变；V6 6.5.2 补丁层未动；0 残留进程。

## 6. 新哈希基线（SHA-256）
- `HallVisualOverlay` `a198d35a5cb3f2ee6958f3755b151fdf876ca1c30c7ff2393204d46f35ddf79c`
- `M11ThemeWidgets` `17de1442dfcfecbae9c6fb2797bc48a797c06d324de0dd4035c3c536fad082ed`
- `RealAssetPack` `ace62b51adc961ec6392841193f7cc30a7b75e941140c5b525126c2365b54c5b`
- `LobbyOpsHubPage` `cb2ff6504c34a957cd8f1fce69532d8b3e7e6a3906a247ef9e446d6b7b61fdb1`
- `MultiplayerRoomPage` `2c9555d2e0f9f974efba911a0d0e2ba1fcb8c4c2212c96b928a3233df66b51b6`
- `MatchTableView` `ea9d253e0be576729edbada243841562f7f35907fe29e2aebc090e0f2151dc82`
- `SkinPage` `80db505af0a2d214404ddbd017e391906281e3b6f6307b4bcc55773a2262b898`
- `SkinCardRenderer` `a97bbc40d64b8a184a5ce4382797c17c495335320733e56d56378c549e104934`
- `M2Fonts` `d38394f7e7f467f3b139bfb15c49760ca3f37e0b3094cd14d58872ea197864b1`
- `M2Page` `6e05dbc6d3e9ca1d7d0f7389d57576af1cf74278e9760978be8812e923e6b6ca`
- `HallGame` `71eb18a11a7cce314487c9ff920e20be3e5d92591dbab2acee9c57304c089ab4`
- 交付快照：`handover_dist_m25/handover_m11v2_visual_polish_done_20261230.zip` SHA-256 `729e2dc47819aac93ebd63e940f8be8df6e316b6e5d816dfade7d005e22ac660`

**边界**：V2 六处缺陷闭环，停下等试玩验收；不做 P10–P26 加将、不实现 6.5.2 可玩功能、不回改 core 规则语义与旧哈希。
