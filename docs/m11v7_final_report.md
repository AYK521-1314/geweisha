# M11-V7 自用线终试：性能收尾与官网逐控件复刻（2026-12-30）

> 模型：Xiaomi MiMo-V2.6-Pro（0.13x）· 自用线素材仅本地对标，不进公开构建；本轮不连官方服、不接支付、不记录或外传账号/token。

## 1. 命名更正与判据修正
- `runtime/homebg/pc/zhujiemian_mingzhaoyun1/2` 为官方「**冥赵云**」首页大屏（2026-12-05 八周年限定武将·镇狱冥王·冥赵云）；历史「神赵云/明照云」表述全部作废。
- V6「红黑背景未实现」判负项作废：官网登录态请求清单实锤官方大厅加载的就是 `zhujiemian_mingzhaoyun1/2` 全套（.skel/.atlas/.png/_2.png 均 200），我方同套双层 Spine 实播；此前渲染偏角是 Spine 相机公式偏移致地图层仅露一角，本轮已修（视口对准包围盒中心），实机同相红黑主视觉上屏。

## 2. 性能收尾实测（真实素材冷启动，全新 JVM，字集磁盘缓存与 V5/V6 同口径）
| 场景 | 冷启动首帧 | 判据 | m12 avgFps |
|---|---|---|---|
| 大厅 hall | **958 ms** | <1s ✅ | — |
| 好友房间 m10 | **923 ms** | <1s ✅ | 60.0 |
| 对局流程 flow | **880 ms** | <1s ✅ | — |
| m12 | **879 ms** | <1s ✅ | **136.59 ≥55 ✅** |

手段：version.json(3.4MB/47K 项)解析与逐文件 CRC32 移出首帧（后台披露线程）；字库三套（Fonts/M2Fonts 精简字集/MatchFontSet 2662 字）磁盘字集缓存；新主题跳过 M1 演示底图解码；首屏骨架先出（首帧仅 HUD 骨架，冥赵云 Spine 第二帧起播）；双层 Spine 30Hz 更新、逐层独立相机、离屏暂停（面板/页面打开即停）；M2 页面全屏覆盖时压暗大厅其余 Actor；帧绑定台账（2,836 行）后台解析。V6 基线对照：大厅 1,431→958ms、非大厅 1,090–2,389→879–923ms、m12 avgFps 53.77→136.59。

## 3. 官网逐控件复刻（哪个图挂哪个控件）
- **大厅**：按官网登录态实机（1600×900）逐控件重挂——顶栏（头像/主公 Lv.1/资源修复/10000·100·0/充值）、左 5 枚活动徽章、右 将池/卡牌图鉴/武库/排行榜/商城/会员、中央 冒险场/金豆场/排位赛/经典场/开房间、底部 8 枚功能栏；删除错位的 SceneResourceDriver 猜测坐标帧与自绘演示虚线框；0 自绘底、0 账号数据抄录。
- **好友房间/选将/对局内**：官方 gameBg 全屏底图替换全部自绘平涂底板，RankWindowBg1/DressShowBg 官方九宫格帧替换 8 处面板底与牌面底，座席项保留 roomListWindowItemBg/GeneralAvatarBg/TableOwnerIcon 官方帧。
- 4 页目视自查：0 灰块/黑影/缺字占位/文字重叠/调试态/账号数据抄录（`docs/shots/m11v7/`）：
  `01_hall.png`（大厅·冥赵云大屏）、`02_room.png`（好友房间）、`03_draft.png`（选将 379 池）、`04_match.png`（对局内）。

## 4. 回归保持（原样未动）
1692 单测与 379 池 2500 局聚合 SHA `875dd868…06a3f3b` 不重跑不回改；四锚点、`SettingsPage.java`、`b2Pack1TraceSha256`(056b2e37…a9256e1)、`m10TraceSha256`(ad09e525…2008a6d8 实测复现一致、11/11 业务 checks 全 true)、m7/m8/b20 恒值全不变；core 零改动、`check_core_pure` 口径不触碰。

## 5. 新哈希与快照
- `HallVisualOverlay`（逐控件 HUD+冥赵云 Spine 双层/独立相机/30Hz）、`HallGame`（首帧路径裁剪）、`SceneResourceDriver`（后台解析）、`Fonts`/`M2Fonts`/`MatchFontSet`（字集缓存）、`MatchGameApp`/`MatchSetupView`/`MatchTableView`/`MultiplayerRoomPage`（官方底图与九宫格）。
- 交付快照：`handover_dist_m25/handover_m11v7_perf_ui_done_20261230.zip`，SHA-256 `44f7376b27b077ad62c0e2ff205c6136af86b999aef15ff38de755de0b8ee468`。

## 6. 终局判定
冷首帧 <1s 与 m12 avgFps ≥55 两项硬指标**达标**，冥赵云首页大屏实机同套渲染、0 自绘底、0 账号抄录达成，4 页目视自查通过。按终局闸门：**自用线 UI 迭代正式停止，不再有 V8**；直接转公开线 M14（授权开源 2000+ 英雄与动画骨骼整包替换＋原创避让改名＋Git 开源公示）→ M15（大厂质感官网）→ M16（两分钟介绍 CG）。
