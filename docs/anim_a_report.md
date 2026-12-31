# M1.5-A：libGDX 桌面端 Spine 动画验收报告

> 日期：2026-12-28 ｜ 工程：`/workspace/m1_hall` ｜ 范围：仅路线 A（Spine），不涉及 `.sk` / 路线 B。
> 结论：**通过**。`8105201/daiji.skel` 已在独立 `AnimTestScreen` 中加载、循环播放并切换 `play2`；大厅 `HallGame` / `HallScene` 未修改。

## 1. 验收数字

| 项目 | 要求 | 实测 | 结果 |
|---|---|---|---|
| 骨架版本 | 4.0.56 | 4.0.56 | 通过 |
| bones | 315 | 315 | 通过 |
| slots | 153 | 153 | 通过 |
| animations | 2（play、play2） | 2（play、play2） | 通过 |
| 动画时长 | 各 6.0 s | play=6.0 s，play2=6.0 s | 通过 |
| 连续运行 | 循环播放 ≥10 s 不崩 | play 实际推进 12.0 s，完成 1 次完整循环；随后切换 play2 并在 12.5 s 暂停 | 通过 |
| 首帧 | 记录 | R1 取景修正后：进程启动到首帧 **438 ms**，资源加载 172 ms | 通过 |
| 帧率 | 记录 | R1 取景修正后：暂停前采样 **590 帧 / 9.85 s / 59.90 fps**，平均帧时间 16.69 ms，p99 17.71 ms | 通过 |
| 纹理 | 应 +1 张 2048² | **1 张，2048×2048** | 通过 |
| 截图 | 3 张 | 3 张，均 1600×900 PNG | 通过 |
| 画面 | 无白块、贴合骨架 | 人物、花枝、飘落花瓣完整；未见缺件或白块 | 通过 |
| core 纯净性 | 不引入 libGDX | 13 个 class 全部通过 `scripts/check_core_pure.sh` | 通过 |

说明：循环计数使用 `TrackEntry.trackTime % animation.duration` 检测回绕。该字段是跨周期累计值，不能直接与上一帧比较；初次运行的计数偏差已修正，最终日志为 `wraps=1`。暂停后不再采样帧率，避免把静止时间计入播放性能。

## 2. 资源与 CRC32

仅下载用户指定的 3 个文件，落盘于 `m1_hall/game/assets/spine/8105201/`，保持原名。

| 文件 | URL 参数 v | 字节数 | 实测 CRC32 | 结果 |
|---|---|---:|---|---|
| `daiji.skel` | `3d90c955` | 367,582 | `3d90c955` | 一致 |
| `daiji.atlas` | `38ce1278` | 17,121 | `38ce1278` | 一致 |
| `daiji.png` | `5fb361a6` | 5,233,573 | `5fb361a6` | 一致 |

请求均携带 `Referer: https://web.sanguosha.com/10/pc/`；atlas 首行引用 `daiji.png`，三文件同目录，未改名。资源同时作为 `game` 模块资源打包进 jar。

## 3. 运行时与构建

- Spine 运行时：`com.esotericsoftware.spine:spine-libgdx:4.0.18.1`，仅加入 `game`。
- GDX：**1.14.2**（沿用 M1，未升降级）；LWJGL 3.3.3；Java 字节码目标 17。
- Spine POM 声明 GDX 1.10.0 为 optional；已显式排除其 `com.badlogicgames.gdx` 传递依赖，统一使用项目 GDX。
- `:game:dependencies --configuration runtimeClasspath` 显示 `spine-libgdx:4.0.18.1`，`gdx:1.14.2`。
- 所有 Gradle 命令使用 `GRADLE_USER_HOME=/root/.gradle-m1`；未修改 `/root/.gradle/init.gradle`。
- 依赖许可：Spine Runtime License v2.5（POM 声明）；本轮仅做技术验证，未额外评估生产发行许可。
- 编译、打包通过：`game/build/libs/game-0.1.0.jar` 约 22 MiB。

## 4. 测试屏实现

代码：`m1_hall/game/src/main/java/com/sgsreplica/game/AnimTestScreen.java`。

- `TextureAtlas` → `SkeletonBinary.readSkeletonData` → `Skeleton` → `AnimationState` → `SkeletonRenderer`。
- 每帧顺序：`state.update(delta)` → `state.apply(skeleton)` → `skeleton.updateWorldTransform()` → `renderer.draw(spineBatch, skeleton)`。
- `TwoColorPolygonBatch` 由自己调用 `begin/end`；深色纯色背景 `(0.055, 0.063, 0.086, 1)`。
- `FitViewport(data.getWidth(), data.getHeight())`（实测 1509.35×837.66），相机以骨架数据 `(x + width/2, y + height/2)` 居中；每帧将 `camera.combined` 同步给绘制批次，resize 不重置相机中心；未补偿 atlas 的 `scale:0.33`，未缩放骨架。
- 按键：空格暂停/继续；`1` 播放 play；`2` 播放 play2；Esc 退出。
- 启动参数：`--screen anim`；默认 `--screen hall` 保持原入口。自动验收：`--screen anim --auto <目录>`。
- 资源 dispose：动画轨道、渲染批次、atlas 均释放。

## 5. 截图与动态证据

目录：`docs/shots/anim/`

| 文件 | 状态 | 动画时间 |
|---|---|---|
| `1_play_early.png` | play 播放中 | 1.008 s |
| `2_play_later.png` | play 播放中 | 3.825 s |
| `3_paused_play2.png` | play2 暂停 | 0.500 s |

- 两张 play 截图逐像素比较：**192,287** 个像素 RGB 差值 >8，平均绝对差 4.1359/255，证明画面不是静帧。
- 第 2、3 张比较：279,082 个像素变化，平均绝对差 7.0216/255，包含切换动画后的姿态变化。
- 三张图近白像素（RGB 均 >245）分别为 211 / 217 / 239，来自服饰高光等正常内容，未形成白色块状区域。
- 运行日志：`docs/shots/anim/run.log`；机器可读数据：`docs/shots/anim/perf.json`。

## 6. 问题与处理

1. **初次循环计数为 0**：`trackTime` 在循环后继续累计到 11.9，而非回零。已改为按动画时长取模检测回绕；最终 `wraps=1`，对应 12 秒 play 播放。
2. **初次首帧仅 1 ms**：时间基准写法不一致。已与 M1 对齐为 `System.nanoTime()/1e6 - t0/1e6`；最终为 476 ms。
3. **初次性能采样包含暂停时间**：已把采样限定在 2–12 秒的实际播放段，最终统计 599 帧 / 10.0 秒。
4. **依赖 POM 与项目 GDX 不同**：排除 Spine 的传递 GDX，保留 1.14.2；编译和运行均无 `NoClassDefFoundError`。
5. **回归命令误用不存在的 Gradle task**：`checkCorePure` 实际是 shell 脚本，改用 `./scripts/check_core_pure.sh` 后通过。未改动构建逻辑。

## 取景修正（R1，2026-12-28）

### 参数与代码

- `FitViewport(data.getWidth(), data.getHeight())`：世界尺寸实测 **1509.35×837.66**。
- 骨架数据边界：`x=-554.87, y=-405.20, w=1509.35, h=837.66`。
- 相机中心：`camera.position.set(data.getX()+data.getWidth()/2f, data.getY()+data.getHeight()/2f, 0)`，实测相机坐标 **(199.81, 13.63)**。
- 每帧绘制前执行 `spineBatch.setProjectionMatrix(camera.combined)`。

### 根因与修正过程

首轮代码虽然已在 `create()` 中设置相机位置，但窗口创建后的 `resize()` 调用了 `viewport.update(width, height, true)`；其中 `center=true` 会把相机重置为 `(worldWidth/2, worldHeight/2)`，即 **(754.68, 418.83)**，覆盖之前的设置。因此画面仍以错误的原点附近为中心，人物落在左下边缘。

R1 将 `resize()` 改为 `viewport.update(width, height, false)`，并再次写入上述骨架边界中心、调用 `camera.update()`；同时每帧同步 `camera.combined` 到绘制批次。第一次仅改 create 参数而未处理 resize 的重跑证实画面几乎不动，说明该重置是关键根因。

### 重截、复测与判定

| 截图 | 非背景像素包围盒（x0,y0,x1,y1） | 水平中心 | 判定 |
|---|---|---|---|
| `1_play_early.png` | (0, 122, 1596, 893) | 798.0 px | 人物完整、居中，画幅横向占满 |
| `2_play_later.png` | (2, 123, 1597, 893) | 799.5 px | 人物完整、居中，画幅横向占满 |
| `3_paused_play2.png` | (0, 123, 1598, 893) | 799.0 px | 人物完整、居中，play2 姿态完整 |

- 画幅为 1600×900、中心 x=800；三张整幅内容的水平中心均在 800±2 px，内容宽约 **1596–1599 px**。
- 人物本人完整（头部、发饰、四肢、衣摆和足部均无裁切），荷塘、花枝与花瓣均已显现。左缘/底缘少量触边来自背景荷叶景片及飘散花瓣，不是人物裁切。
- 修正前非背景包围盒仅为 `(0,576)-(868,893)`，宽 869 px、中心 x=434，且人物贴左下边缘；修正后明显恢复完整构图。
- 复测性能：**59.90 fps**，590 帧 / 9.85 s（采样窗口定义为 2–12 秒，受帧采样边界影响实际累计 9.85 s），p99 **17.71 ms**；首帧 **438 ms**；纹理仍为 **1 张 2048×2048**；循环回绕 **1 次**。
- **“设计如此”标记：不适用。** 修正后人物并未裁切；本轮没有另行运行官方网页客户端作同帧构图对照，因此不声称“官方网页端本来就是裁切构图”。骨架导出边界本身完整覆盖 1509.35×837.66 的画面，支持当前按该边界完整取景。

## 7. 未做与限制

- 未实现 `.sk` 解析、未尝试 Spine 3.6.38、未嵌入 WebView，未开始路线 B。
- 暂停、1、2、空格、Esc 的键盘处理代码已接入；本轮自动运行直接调用播放/暂停逻辑验证 play2 与截图，未做逐键 X11 输入自动化。
- 帧率来自 Xvfb + Mesa 软件渲染；真实 GPU 性能未测。
- 贴图按既定基线保留 atlas 原尺度，未对 `scale:0.33` 做分辨率补偿。
- 本屏是独立验证入口，尚未把该 Spine 动画接入大厅。
