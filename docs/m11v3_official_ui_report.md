# M11-V3 官方 UI 资源包逐控件对标复刻验收报告（2026-12-30）

> 本轮只把官方 UI 资源包落地并逐控件替换自绘外壳；功能范围不扩，规则与已验收哈希零改动。自用线资源不外传、不进公开构建（公开线 `officialAssets=false`）；账号与 token 仅环境变量内存传入，未写入任何文件、报告或日志。

## 1. 官网登录与实机交叉核验
- Playwright + `/usr/bin/google-chrome` + Xvfb + `headless=False` + SwiftShader WebGL 登录 `https://yjcm-feihuo.sanguosha.com/`，成功进入 `https://web.sanguosha.com/10/pc/feihuo_index.php`（标题「三国杀一将成名」、`canvas=2`、`iframe=3`），实机观测 `/res/assets/` 请求 **180 条**，与随附 79 条首屏种子 **79/79 交集**。
- 6.5.2 大厅左下实机出现「全新『武将指引』上线」提示；6.5.2 可玩功能本轮不实现，仅登记与视觉对标。

## 2. UI 子集清单与拉取统计（V3-1）
- 清单 `docs/official_ui_asset_manifest.tsv`：**182 条**（79 条 6.5.2 实机首屏种子＋33 条图集配套 PNG＋71 条实机观测补充 PNG＋3 条大厅主题候选），含路径、CRC32、尺寸、归属 Scene/页面、引用控件名、用途与状态；与 `version.json`、`main.pretty.js`（82 Scene）、`hall_layout.json` 26 控件三方交叉。
- 台账 `docs/m11v3_real_asset_manifest.json`：**180/182 落地**，其中严格 CRC32/版本位匹配 177、上游 6.5.2 漂移 3（`yjModeActivityBtn.png`/`newStyleBaseUI.png`/`newMatch.png`，如实登记当前字节）、无冻结基线 45、官方 404 共 2（`yjcm_HGYL_normal.png`/`over.png` 已下线，不伪装为已交接）。解析官方 JSON 图集 **2864 帧**。
- 关键落地：`newStyleWindowCommon.atlas`、`newStyleBaseUI.atlas`、`newStyleSeat.atlas`、`yjFunctionBtn.atlas`、`baseUI.atlas`/`baseComp.atlas`/`functionBtn.atlas`、`yjMode.atlas`、`roomListWindow.atlas`、`zhujiemian_mingzhaoyun1.skel/.atlas/.png`（409 骨骼实播）、`FZSHENGSKSJW.ttf`/`fzbw.ttf`/`siyuan.ttf`。

## 3. 逐页官方实机对照表（以 `docs/realtime_6_5_1/screenshots/` 8 张与 6.5.2 登录实机为基准）
| 页面 | 我方真实截图 | 官方控件/布局对标 | 对照结论与差异 |
|---|---|---|---|
| 大厅 | `01_hall.png` | `TopFunctionBarBG`、`HallFunctionBarBG`、`newFunc_bg`＋8 枚 `newFunc_btn*_normal`、`newStyleWindowCommonBg/Title`、`yjModeBtnRec`、`FunctionBtnRedPoint`、`zhujiemian_mingzhaoyun1.skel` 409 骨骼 | 顶部资源栏、右上三键、中央模式按钮、底部 8 入口坐标按 `hall_layout.json` 对齐；差异：官方登录账号轮换红黑神赵云主题，我方用 79 条种子中的明照云主题（官方主题轮换差异，非缺资源） |
| 好友房间 | `02_room.png` | `roomListWindowItemBg`、`TableSeatInRoomBG`、`TableOwnerIcon`、`TableSeatReadyIcon`、`newStyleWindowCommonBg` | 5 座位真实灰度头像＋房主/准备标、房间码与倒计时并入顶部、键盘点击后弹出、说明独立行；差异：官方房间页含实时聊天与玩家昵称数据，我方为离线仿真 |
| 选将 | `03_draft.png` | 379 池 8×6 大格滚动，真实官方头像与两态 | 已拥有彩色/未拥有灰锁定＋获取途径一致；差异：官方图鉴分类筛选更细（本轮不扩功能） |
| 对局内 | `04_match.png` | `SF_zhujiemian_eff_sunrulukang2`、`roomListWindowItemBg`、`TableOwnerIcon`、`newStyleWindowCommonBg`、官方云纹牌面/牌背、官方操作按钮 | 座位头像框＋立绘背景、牌面花色点数、光效箭头、装备/判定图标、战报独立面板；M3-3 `ok=true`（33 轮主忠胜） |
| 皮肤列表 | `05_skin_list.png` | `newStyleWindowCommonBg`、`HallFunctionBarBG`、`newModeSecondBtn*`、官方品质胶囊 | 6 档品质条完整可横滚，真实皮肤全名/缩略图，M12 拥有态与获取途径；0 灰块 |
| 皮肤详情 | `06_skin_detail.png` | 官方顶栏/按钮/窗口底，真实 Spine 4 骨骼立绘 | `[NO FILE]` 与调试参数仅留默认关闭「资源诊断」；跳过动画默认 false |
| PVE 活动场 | `07_pve.png` | `newStyleWindowCommonBg/Title`、`TopFunctionBarBG`、`yjMode_DarkBg` | 6 关立体城池＋连线＋缩略图＋解锁态，调试收进「测试工具」，正式资源栏＋「本地仿真」角标 |
| 运营/抽奖/将灵 | `08_ops.png`/`09_lottery.png`/`10_spirit.png` | `M2Page.header`/`btn` 统一官方顶栏、按钮帧与关闭钮 | 图标化卡片与概率公示分离，0 调试态上屏；官方运营活动图标按版本轮换，个别入口使用同套官方通用按钮帧 |

## 4. 加载率与帧率实测（Xvfb + SwiftShader，1600×900）
- 官方 UI 子集挂载加载率 **100%**（`OfficialUiPack.audit()=1.0`，0 缺帧/0 空框）；大厅 Spine `bones=409, slots=178, regions=262` 实播；6/6 皮肤 Spine 实播、`animLoaded=6/6`、`imageSuccessRate=100%`、跳过动画默认 false。
- `avgFps ≥55`：大厅 60.43、皮肤列表 59.60、皮肤详情 77.30、PVE 60.00、运营 60.00、抽奖 60.03、将灵 60.00、基线 B3 60.00；0 灰块/0 黑影/0 虚线框/0 裸红黄圆点/0 调试态上屏/0 文字重叠。
- **首帧实测**：大厅 514ms、PVE 925ms、运营 755ms、抽奖 849ms、将灵 878ms、皮肤详情 1054ms、皮肤列表 1148ms、基线 B3 725–746ms（均 `ok=true`）。**超 1s 如实披露**：皮肤两页 1.05–1.15s，原因系官方 1780×1021 窗口大图集解码＋4743 行皮肤目录构造与 3953 汉字 BMFont 缓存读入串行计入首帧；方案为按场景拆分图集、卡片缩略图延迟解码与列表页字集子集化。并发 2500 局压测期间另观测到冷态 1.6–2.4s/43–53fps 长尾，空闲稳态已恢复上表数值。

## 5. 回归与静态保护
- **1692** 单测 0 失败；379 池 2500 局 2500 自然终局/0 异常/0 超限/0 AI 非法、双跑 5/5 全等，聚合 SHA `875dd868a5d1c0d631f4bcb6e44a645e70431fad6f2f57231fd84740106a3f3b`。
- 10 旧池首种子原值；`b2Pack1TraceSha256`=`056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`，`m10`=`ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8`，`b20`=`18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`，ops/lottery/spirit/m12/m13 全 `ok=true`。
- 基线主题两轮 6/6 MAD=0.000000；`check_core_pure.sh` PASS（1066 class）；P3C `--strict` 新增/修改核心 UI 文件 0 强制/严重；白名单不符恰 13 项＝原 9＋新授权 `SkinPage`/`MatchTableView`/`SkinCardRenderer`/`M2Page`；四锚点、`SettingsPage.java` 与 V6 `M652SyncPatch.java` 未变；0 残留进程。

## 6. 新哈希与交付快照（SHA-256）
- `OfficialUiPack` `cdcb4ec2b6b48500cb6da65098954223ee8026c37687973c37c9a92b2e37aba7`
- `HallVisualOverlay` `d75725bc623c20cd8a7ab53d3db0f29a35c7317851afadf41435c8dde037ab02`
- `M2Page` `3cb9d88b2e8e656f9bcb852d8d0150fc5bcd9c90b697d940f6ce205337132da5`
- `RealAssetPack` `360e917215f85c2c9f3616209f18ea246bf40556ed9ab390a6f9e90c9f01f695`
- `LobbyOpsHubPage` `7009359f2b3528b3340ed1bb76da17eb561048c754243339658e18cb24fd7ac9`
- `MultiplayerRoomPage` `211ec6d3e6170424e8c41f9aa7fa3b420f1e45e7eb621366cada446ec3cdb6c3`
- `MatchTableView` `49b942327e57f637cfd72be86384e16aeaadea22453173f50b5d5e90eb0d64a6`
- `SkinPage` `ed7d775b54511553a61ee42803d55b7168635f9c7b52413e2eaf2738a92dc717`
- `M11ThemeWidgets` `17de1442dfcfecbae9c6fb2797bc48a797c06d324de0dd4035c3c536fad082ed`
- 交付快照：`handover_dist_m25/handover_m11v3_official_ui_done_20261230.zip` SHA-256 `1c1184e723320469137caa2e76788654861b2d7bcff46d3905e8e03f205dcaaa`

**边界**：V3 五步全部闭环，停下等试玩验收；不做 P10–P26 加将、不实现 6.5.2 可玩功能、不回改 core 规则语义与旧哈希、自用线资源不外传。
