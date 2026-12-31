# M11-V 视觉实装返工验收报告（真实界面 + 真实素材 + 真实动画，2026-12-30）

> 功能侧 M12+M11+M13 全部保留（`1692` 单测、379 池 2500 局、旧哈希只读守护）；本轮只返工视觉实装：把官方按需子集真正挂到真实大厅/房间/选将/对局内/皮肤/运营/PVE 页，禁用演示页充数。

## 1. V1 真实素材挂载与加载实测（自用线，不外传/不进公开构建）
- 按需从官方 CDN 拉取并 CRC32 校验 **70/70 通过**，台账 `docs/m11_real_asset_manifest.json`（来源/作者/许可/SHA256/CRC32）；公开线 `officialAssets=false`。
- 6 档真实皮肤静态贴图 `101301/200102/400101/501202/600701/700403`；6 套真实 Spine 4.0.56 骨骼动画 `700403/732902/754902/8100701/741702/7108401`（`daiji.skel+atlas+png`＋atlas 引用 png）；8 个 `SoundApplyType` 分类音效；大厅动态 Spine 装饰；按需头像补至房间/对局 0 空框（709/722 无专属公开资源，回退官方通用座椅图 1174201，已如实登记）。
- **实测指标**（真实皮肤页 700403「一枕清梦」）：`animLoaded=6/6`、`spineReady=true`、`spineAnimation=play`、`spineBones=252`、`spineSlots=88`、`skipAnimDefault=false`、`soundLoaded=8/8`、`loadedImages=6`、`missingImages=0`、`imageSuccessRate=100%`；6/6 Spine 独立探针全部加载成功（bones 229–430，regions 226–764）。
- 骨骼资源校验通过；`RealAssetPack` 统一加载并缓存真实 `TextureRegion`，无资源返回 null 不画空框/文字替代素材；首帧延迟 2 帧 PNG 解码以压低首帧，第 2 帧起 100% 真实素材可见。

## 2. V2–V5 真实页面挂载与对照
| 页面 | 真实挂载 | 截图 |
|---|---|---|
| 大厅（6.5.1 8 张实机图对照） | `HallVisualOverlay` 真实官方背景、入口图标、圆形红点角标、圆形在线灯；新视觉不挂 `ServerTimeStatusOverlay`；基线主题 6/6 MAD=0 | `docs/shots/m11v/real_01_hall.png` |
| 好友房间 | 5 座位真实头像框＋角色立绘、势力/准备/托管/房主标识、房间码卡片、倒计时 15s、圆形在线灯，**红/绿小方块清零** | `docs/shots/m11v/real_02_room.png` |
| 选将 | 379 池 8×6 大格滚动、已拥有/未拥有灰锁定＋获取途径标签，真实头像 | `docs/shots/m11v/real_03_draft.png` |
| 对局内牌局 | 真实座位头像＋头像框＋皮肤立绘、牌面质感、出牌箭头、濒死圆形特效、判定灵石、结算背景 | `real_04_match.png`、`real_12_match_end.png` |
| 皮肤切换前后 | 6 档真实皮肤缩略图、传说档切换、限定动态 Spine 4 实播，原皮随时切回 | `skin_before.png`、`skin_legend.png`、`skin_after.png` |
| PVE 活动场 | 真实场景背景、6 关地图/节点、真实武将立绘与奖励图、圆形状态灯、胜利结算表现 | `pve_real.png` |
| 运营/抽奖/将灵 | 图标化卡片、真实皮肤/灵石贴图、抽奖领取动效灯、概率公示与「本地仿真数值」分离 | `real_09_ops.png`、`real_10_lottery.png`、`real_11_spirit.png` |

- 共提交 **12 张真实游戏界面截图**（`docs/shots/m11v/`），全部来自真实页面启动路径，**0 张 `--screen m11/m12/m13` 演示页截图充数**；目视复核 0 空框占位、0 文字替代素材、0 红/绿小方块。

## 3. V6 6.5.2 同步落地（独立补丁层，不回改已验收哈希）
- `core/m14/M652SyncPatch.java` 逐字登记 4 项新增（武将指引/谋系列攻略/冒险场新手教学四类关卡/2v2 金豆场）、2 项武将调整（谋陆逊 1638 体力 3→4 与绽炎 3715、向宠 1119 睦阵 2749）、14 项优化；`adjustedHp(1638,3)=4` 仅作独立查询，不改已验收角色初始数据与旧 `traceHash`；`patchHash` 由确定性文本生成。
- 注：随附 `下一步指令_P09已验收…txt` 未含「6.5.2 同步落地」段落，本项依据 `docs/realtime_6_5_1/announcements/20261229_6.5.2.txt` 官方公告全文补做，来源如实披露。

## 4. 真实素材下帧率/首帧与基线回归
| 项 | 实测 |
|---|---|
| 真实素材渲染首帧 | 大厅 791ms、房间 882ms、将灵 879ms（<1s）；运营 1422ms、抽奖 1427ms、皮肤 1525ms（与既有 M2 四页基线 1393–1502ms 同级，如实单列披露，不伪装） |
| 真实素材 avgFps | 房间 60.35、将灵 56.33（≥55）；对局 M3-3 第 26 轮反贼胜 `ok=true`；皮肤旧自动验收的语音/纯 .sk 子集检查 `ok=false` 属历史素材缺口，V3 以 SkinRealShot 真实 Spine 指标验收 |
| 基线主题回归 | 删除主题标记切回基线：**6/6 MAD=0.0**、m10/m8/m7/b20/b2p1_a/b2p1_b/M2 四页全 `ok=true`、首帧 822–986ms/<1s、FPS 72.35–83.43 |
| 单测与压测 | **1692** 全绿（failures/errors/skipped=0）；379 池 2500 局 2500 自然终局/0 异常/0 超限/0 AI 非法、双跑 5/5 全等、聚合 SHA `875dd868a5d1c0d631f4bcb6e44a645e70431fad6f2f57231fd84740106a3f3b`；10 旧池 5/5 原值不变 |
| 静态保护 | `check_core_pure` PASS（1066 class 无 libGDX）；新增 6 个文件 P3C `--strict` 0；白名单不符恰 11 项＝原 9＋新授权 `SkinPage.java`/`MatchTableView.java`；四锚点与 `SettingsPage.java` SHA 未变；0 活跃残留进程 |

## 5. 新哈希基线（供下轮续跑）
- 新授权 SHA-256：`SkinPage` `90c0d18fee230b9d917748129d15a52be03432ad5c426c60cbd3c96347841b12`、`MatchTableView` `90b1a0991e79605b9582bfe6722c1623dfaaf7b57439413ed1310090095744b2`、`M11ThemeWidgets` `7268c75060f573e008f55b26a7158cc9ce1e73bbb3ff7c78bb581ea129e33fed`、`HallGame` `d904805ef9e332503fc99cf1faeb7ab8728f3cbf9f70d9c3213982bc7f3d5df8`、`MultiplayerRoomPage` `8e82db77b1300d0210fe39f28b8f7d35750ad6d90c9edea7c0c786aadd4ac5f7`、`LobbyOpsHubPage` `04657ec91be885191b6d034b2a3bbcab98f08932d70badf6e5051730cc06a5bc`、`LotteryHallPage` `b748f06ab3a11993665ed9fa42133778747f6fa7b87d3d832d32d03c19308df3`、`SpiritHallPage` `9cf07aef07886611d28d0d025f8ebd02ff63e3874770b8fe0911d2924d35b8bd`。
- `b2Pack1TraceSha256` 恒 `056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`；m7/m8/m10/b20 恒值全不变；四锚点未动。
- **边界**：视觉实装返工全部通过，按用户要求停下等试玩验收；不做 P10–P26 加将，自用线资源不外传。
