# B3 startBtn 动画实播接入大厅验收报告（T4.1–T4.4）

> 日期：2026-12-28 ｜ 工程：`/workspace/m1_hall`（libGDX 1.14.2 + LWJGL3，Xvfb + Mesa llvmpipe）
> 交付截图目录：`docs/shots/hall/`（三张 1600×900 整屏图）
> 红线核查：`AnimTestScreen.java` 未改（9517 B，mtime 仍为 `2026-12-28 11:11:52`）；未接大厅新场景、未做 1,412 批量处理、未做网格蒙皮、未改 M2/M3；core 纯净性检查 PASS（13 个 class 无 libGDX 引用）。全程沿用已装通用/Java 技能规范（`@find-skill` 本地匹配 Top 为 java-assistant 等通用 Java 技能，无 libGDX 专项技能，未安装新技能）。

## 一、T4.1 源码证据与动画播放方式

### 1. 源码定位（`/workspace/work/m0/main.pretty.js`）

| 行号 | 代码事实 | 结论 |
|---|---|---|
| `331830` | `FQYZHallView.createChildren` 内：`this.startBtn = new FQYZHallStartBtn(...)`，`startBtn.on(Laya.Event.CLICK, this, this.onStartBtnClick)`，`startBtn.pos(1294, 629)` | 控件位置与点击事件绑定位置 |
| `331835`–`331840` | `AnimateIn()` → `showAnimateIn()` → `this.visible && this.needAnimateIn` 时调用 `this.startBtn.AnimateIn()` | 入场显示时触发，仅一次（`needAnimateIn` 置 false） |
| `331847`–`331848`、`331980`–`331981` | `UpdateUI()` / `startAnimateInTween()` 调用 `showAnimateIn()` / `hallView.AnimateIn()` | 入场动画触发时机：大厅 UI 数据更新/入场转场时 |
| `331898` | `class FQYZHallStartBtn extends SgsFlatButton` | startBtn 类名 |
| `331903` | `InitSkins(["", "", ""])`、`size(227, 234)`、`effect.pos(width >> 1, height >> 1)`、监听 `SgsSkeletonEffect.PLAY_COMPLETE → this.onPlayComplete` | 三态皮肤均为空字符串（无静态按钮底图）；动画锚点在控件中心 `(113,117)`；播完回调驱动状态流转 |
| `331905`–`331907` | `AnimateIn() { this.playEffect("play") }` | 入场动画名 `play`；第二个参数未传，走默认非循环 |
| `331917`–`331921` | `playEffect(e, t = !1, i = "")`：`s = IsOpenGame`，`a = s ? "SF_fuqin_jixu" : "SF_fuqin_kaishi"`，调用 `effect.playEffect(.../${a}.sk, e, t, 0, 1, n)` | 默认 `t=false` 非循环；未开局（`IsOpenGame=false`）资源为 `SF_fuqin_kaishi.sk`（本 Demo 对应资源）；`0`/`1` 参数沿用运行库默认 |
| `331923`–`331925` | `onPlayComplete() { this.playEffect("play2", !0) }` | `play` 播完进入 **`play2` 循环**（`loop=true`） |
| `331860`–`331866` | `onStartBtnClick()` 首句 `this.startBtn.PlayClickEffect()`，随后按 `IsOpenGame` 走 `CReqGameStart()` 或 `CheckJoinItemCallBack(...)` | 点击触发 `PlayClickEffect` 与开局流程 |
| `331908`–`331910` | `PlayClickEffect() { this.playEffect("play3", !1, "startBtn") }` | 点击播放 **`play3` 一次**（非循环，带 `startBtn` 音效路径），播完经 `PLAY_COMPLETE` 回到循环 `play2` |

**播放链路结论**：入场 `play`（1000ms，非循环）→ 播完 `play2`（4000ms，循环常驻）；点击 `play3`（1000ms，非循环）→ 播完回 `play2` 循环。源码证据充分，未使用“默认循环 play2”兜底猜测。

### 2. `hall_layout.json` 控件矩形

`data/hall_layout.json` → `controls[5]`（`id="startBtn"`, `control_type="FQYZHallStartBtn"`, `is_component_root=true`）：
- Laya 设计坐标（Y 向下）：`abs_x=1294, abs_y=629, w=227, h=234`。
- libGDX Stage 坐标（Y 向上）：`x=1294, y=900−629−234=37, w=227, h=234`。
- 事件记录：`Laya.Event.CLICK` → `this.onStartBtnClick`（`handler_pretty_line=331860`）。
- 基线真相说明：因 `InitSkins(["","",""])` 无静态底图且 M1 `HallScene` 对 `componentRoot` 统一画蓝色虚线框，M1 中 `startBtn` 实际是 **227×234 虚线静态占位框**（背景透出），且未注册为可点击 `Button`。

## 二、T4.2 接入方式（最小改动）

| 文件 | 改动 |
|---|---|
| `StartBtnSkActor.java`（新增） | 复用 B2 `SkAnimator` 与本地 `SF_fuqin_kaishi.png`，绘制到指定矩形：三动画合并包围盒（`(-153.24,-165.46)-(170.02,149.57)`）统一等比缩放 `scale=0.6882`（含 2% 安全余量）居中映射进 `227×234`，跨动画缩放不跳变。按 Laya `effect.pos(中心)` 与 Stage Y 轴向上换算顶点（`outY` 取反链路由 `buildQuad` 给出），用 8 UV 配 4 角点绘制（兼容旋转打包子图），支持 `blendType=1` 加法混合并在结束恢复常规混合。内置源码状态机（`play` 非循环→`play2` 循环；`playClick()` 触发 `play3`→`play2`）与 `nonFiniteQuads` 计数。 |
| `HallScene.java`（小改） | `startBtn` 分支不再画蓝色 `DashedRect` 占位，改为在原矩形位置挂 `StartBtnSkActor`；其上叠一个无皮肤透明 `ImageButton` 接收点击（位于动画之上、占位面板之下），复用既有 `bind()` 监听（打印 `main.pretty.js:331860` handler 并打开 Demo 占位面板）+ `ClickListener` 触发 `playClick()`。其余控件分支、面板层级均未改。 |
| `HallGame.java`（小改） | 抽取原 ESC 分支为 `handleHallEscape()`（逻辑原样）；新增 `--hall-b3` 验收序列，不改 M1 原 `stepAuto` 流程。三张截图在阈值帧先把姿态锁定到精确采样时间（`play@300ms`、`play2@0ms`〔时间轴 1.0s 由 `play` 切入 `play2`〕、`play2@1500ms`〔时间轴 2.5s〕）再绘制保存。 |
| `LaunchOptions.java`（小改） | 仅新增 `--hall-b3` 布尔参数。 |

**点击行为说明**：源工程 `onStartBtnClick` 的完整业务是开局请求（`CReqGameStart`），M1 Demo 对所有有 `events` 按钮的统一行为是打印 handler 并打开 `PlaceholderPanel` 占位面板。B3 对 startBtn 沿用该 Demo 既有占位行为（M1 因虚线占位分支漏接了 startBtn 的点击注册，本轮按布局 JSON 中已有的 `events` 补齐接入同一 `bind` 路径），同时忠实执行源码的点击动画 `play3`→播完回 `play2`。未改任何源数据 alpha，`play@0ms` 全透明特性未被篡改（未用 `play@0` 做常驻画面）。

## 三、T4.3 五项验收结果（全部通过）

运行命令（Xvfb 下）：
`./gradlew :game:run --args="--screen hall --hall-b3 --auto /workspace/docs/shots/hall"`（`GRADLE_USER_HOME=/root/.gradle-m1`）

| # | 验收项 | 实测结果 | 结论 |
|---|---|---|---|
| 1 | 首帧 `<1s`，运行 `≥55fps` | 进程启动到首帧 **803.7ms**（资源+场景加载 515ms，M1 同机首帧基线 592ms）；连续动画阶段（预热 0.5s 后采样 3s）平均 **60.00fps**，p99 **16.71ms** | PASS |
| 2 | 大厅整屏截图三张（约 t=0.3/1.0/2.5s）存 `docs/shots/hall/` | `1_hall_t0300ms.png`（精确 `play@300ms`）、`2_hall_t1000ms.png`（精确 `play2@0ms`，时间轴 1.0s）、`3_hall_t2500ms.png`（精确 `play2@1500ms`，时间轴 2.5s），均 1600×900，已逐张目视确认 | PASS |
| 3 | 与 M1 基准 diff：区域外不恶化，区域内明显有动画变化 | 对比基准 `docs/shots/m1/1_initial.png`（M1 自报全屏 MAD 0.20/255 为对 HTML 预览值；本轮以 M1 实截 PNG 为像素基线）：三张图在 startBtn 矩形外的全像素 **MAD 均 = 0.000000、非零变化像素 = 0、最大单像素差 = 0**；矩形内相对 M1 基准 MAD = **11.554 / 13.349 / 13.320**，变化像素数 = **13,755 / 14,754 / 14,763**（占区域 25.9%–27.8%）。按钮区自身跨时刻 diff：t0.3–t1.0 MAD=5.772（6,094 像素差值>10），t0.3–t2.5 MAD=5.546，t1.0–t2.5 MAD=0.965（1,397 像素差值>10）——含跨动画切换与循环内光效变化 | PASS |
| 4 | 交互回归：startBtn 点击行为、其余键位/交互不变 | B3 模式经 `Stage.touchDown/touchUp` 真实命中检测：点击 startBtn → 日志 `[CLICK] startBtn ... @ main.pretty.js:331860`，触发 `play3` 且打开 `startBtn` 占位面板（`startClickPass=true`）；关闭钮关闭正常；点击 `generalBtn` → 打开 `generalBtn` 面板（`otherClickPass=true`）；ESC 同路径仅关面板不退出（`escPass=true`）；点击后 `play3` 播完回到 `play2` 循环（实测通过）。另独立跑一遍未改逻辑的原 M1 `--auto` 回归序列：26/26 节点载入，`交互序列结束，失败数=0`（generalBtn/cardBtn/wukuBtn/jumpBtn、关闭钮全过），合批/不合批 avg_fps 均 **60.0** | PASS |
| 5 | `play@0ms` 全透明源特性处理，不改源 alpha | 按 T4.1 查到的实际入场链路执行：初始 `play` 非循环（t=0.3s 采样时文字与徽章已显形），播完常驻 `play2` 循环，规避了 `play@0` 全透明帧常驻不可见问题；源 alpha 未改，`nonFiniteQuads=0`、`unsupportedCalls=0` | PASS |

汇总机读行（日志末行）：
`[B3-RESULT] {"ok":true,"firstFrameMs":803.7,"avgFps":60.0,"p99Ms":16.71,"startClickPass":true,"otherClickPass":true,"escPass":true,"introCompleted":true,"nonFiniteQuads":0,"unsupportedCalls":0,"failures":0}`

## 四、遗留风险

1. **网格蒙皮未做（按红线保留）**：`lg_huo` 等 `type=1` 附件仍用 B2 的子图四边形近似绘制（非带权网格顶点变形），缩放 0.6882 后主要体现为火焰底图轮廓而非原网格扭曲细节，符合本轮约束并后置处理。
2. **点击后业务仅占位**：点击 startBtn 按 M1 Demo 惯例打开 `PlaceholderPanel`（并播放 `play3`），不会发起真实 `CReqGameStart` 或切 `SF_fuqin_jixu`（源码 `IsOpenGame=true` 分支）。真实开局状态切换后置业务线处理。
3. **缩放口径差异**：源码运行库中特效锚点放在 `(113,117)` 且缩放为 1（部分光晕可超出 `227×234`）；本轮按 T4.2 明确要求等比缩放居中进控件矩形，按钮视觉主体略小于原始外溢效果，属预期口径选择。
4. **帧率测量环境**：数据来自 Xvfb + llvmpipe 软件渲染并受 `setForegroundFPS(60)` 限帧；首帧含 JVM 冷启动波动（三次 B3/M1 运行实测 667–958ms，均 <1s）。
