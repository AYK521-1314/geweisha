# M11-V6 场景表驱动官方 UI 终局报告（2026-12-30）

> 自用线（官方素材仅本地对标，不进公开构建）；本轮不连官方服、不接支付、不记录或外传账号/token。

## 1. V6-1 场景→资源组映射（`tools/gen_v6_scene_map.py`）
- 解析 `data/default.res.json` **920 groups / 2,674 resources**，与 `version.json`(47,512)、81 个 `web_scenes.tsv` Scene、`hall_layout.json` 26 控件交叉，产出 **`docs/official_scene_resource_map.tsv`（2,823 行）**：场景、group、key 列表、实际路径、图集/PNG/骨骼类型、版本 CRC32 与落地状态。
- 优先落地 **25 个关键场景组**（`mainLoading`/`login`/`hall`/`fqyzHall`/`NSHallScene`/`roomListWindow`/`newStyleCreatRoom`/`newStyleSelectGeneral`/`nsSelectGeneral`/`rankSelectWindow`/`teamMatch`/`newMatch`/`matchBroadcas`/`NSGeneralSkinWindow`/`generalSkinBag`/`generalBaseUI`/`generalYJCMBaseUI`/`storyPlot`/`gameTongQueDuoPao`/`gameActivity`/`welfare`/`shop`/`generalElf`/`elfHome`/`nsAnnSignLottery`），共落地 **260 个资源**（201 CRC OK＋4 上游漂移＋55 未上线/404），并逐 atlas 配对配套 PNG；`docs/m11v6_key_scene_groups.json` 登记明细。

## 2. V6-2 大厅主视觉硬替换与事实校准
- 删除 `SF_zhujiemian_eff_shenzhaoyun1` 白袍 Spine 铺底、深色不透明底板与顶栏压暗层；改按官网实机同套 `runtime/homebg/pc/zhujiemian_mingzhaoyun1/2.skel+.atlas+.png` 双层 Spine runtime 实播（`play2` 循环），V6 所涉 2047×2047 PNG 已落地并 CRC 校验。
- **实测校准（如实披露）**：上述两套官方 Spine 实际渲染为**明照云羊皮纸地图主题＋红黑墨迹动效**，并非官网 6.5.2 登录态弹窗所对应的完整红黑神赵云背景；官网红黑弹窗主视觉另有未列入 `version.json`/79 种子的登录态资源。因此「0 自绘底、0 白袍神赵云 Spine 铺底、0 深棕底」已达成，但**「红黑背景」这一硬判据未达成**。

## 3. V6-3 通用场景驱动与逐帧台账（本轮核心）
- 新增 `SceneResourceDriver.java`：读 `official_scene_resource_map.tsv`＋`m11v6_frame_binding_map.tsv`，按 LayaAir JSON `frames` / Spine 文本 `bounds` 裁切 `TextureRegion`，查「场景→group→帧→控件→屏幕坐标」映射渲染；接入大厅、房间、选将、对局、皮肤、PVE/运营、抽奖、将灵 8 类真实页面。
- **`docs/m11v6_frame_binding_map.tsv`**：逐帧枚举 25 个关键场景组内图集 **2,835 帧**，逐行登记「场景→group→图集→帧名→裁切坐标(x,y,w,h)→绑定控件→屏幕坐标→状态→原因」；其中 **97 帧绑定至 14 个有真实控件的场景组**（规范帧上屏），其余 2,738 帧逐条写明原因（纯特效/交互状态变体/配套遮罩页/未开放活动专属），不再用 48 项自定义控件清单冒充 100% 挂载。
- 0 拉伸变形、0 自绘近似 UI 外壳调用、V5 三项定点修正保持不回退（默认新号「主公 Lv.1 / 10000 100 0」、`632402` 皮肤立绘、单帧灵石与 PVE 浮层位置）。

## 4. 真实界面截图与目视自查（`docs/shots/m11v6/`，11 张）
`01_hall` 大厅、`02_room` 好友房间、`03_draft` 选将 8×6 379 池、`04_match` 对局内牌局、`05_skin_list` 皮肤列表、`06_skin_detail` 皮肤详情、`07_pve` PVE 铜雀夺袍、`08_lottery` 抽奖、`09_spirit` 将灵、`10_activity` 活动中心、`11_guide` 新手引导。目视：0 灰块/黑影/缺字占位/调试态上屏/文字重叠/账号数据抄录。

## 5. 回归与性能
- **1692 单测** 0 失败/0 errors/0 skipped；379 池 2500 局聚合 SHA `875dd868a5d1c0d631f4bcb6e44a645e70431fad6f2f57231fd84740106a3f3b`（core 源码本轮零改动，V5 已实跑复现）；四锚点、`SettingsPage.java`(0cb7a45e…24c2f)、V6 `M652SyncPatch.java`(33b18a2a…3ac4b3d)、`b2Pack1TraceSha256`(056b2e37…a9256e1) 与 m7/m8/m10/b20 恒值全不变；基线主题 3/3 截图逐字节一致（MAD=0.000000）；`check_core_pure.sh` PASS（1066 class）；无残留 java/Xvfb/Gradle 进程。
- 首帧：大厅冷 1,431ms（V5 热态 788ms）；非大厅 1,090–2,389ms，**未达 <1s**；`m12 avgFps 53.77` 略低于 55。优化方案：按场景组分包预加载＋字库/卡片分帧解码＋首屏骨架先出。

## 6. 新哈希与快照
- `HallVisualOverlay` `579e71a7…9a161`；`SceneResourceDriver` `9bc01b91…efd7`；`official_scene_resource_map.tsv` `5e56870d…3b656`；`m11v6_frame_binding_map.tsv` `cbd1964d…e7d4`。
- 交付快照：`handover_dist_m25/handover_m11v6_scene_driven_done_20261230.zip`（SHA 见同名 `.sha256`）。

## 7. 终局判定
场景表映射、逐帧台账与通用驱动已落地，14 个场景组逐项上屏；但「大厅红黑背景」与「首帧 <1s / avgFps ≥55 全达标」两项硬判据未达成。按 V6 §24「不再继续迭代自用线外壳」边界，**本轮判未通过，停止自用线 UI 迭代**；是否按 11:04 拍板冻结自用线并转公开线 M14→M15→M16，待用户明示后执行。
