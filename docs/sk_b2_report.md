# R2-B2 报告：`.sk` 在 libGDX 渲染（T3.1–T3.3）

## 0. 结论摘要

- **B2 全部验收通过**：最终完整自动验收序列输出 `[B2-RESULT] {"ok":true,...}`，进程退出码 0（经真实 `Esc` 分支退出）。
- **四项验收全过**：三张截图齐备且目视正常；722,520 个静态 display 坐标 + 运行帧坐标 0 个 NaN/无穷；首帧 **498.0 ms（<1s）**、运行平均 **59.55 fps（≥55）**（`play` 连续段 **60.00 fps**）；末帧 0ms 防除零、`subTextureIndex=-1` 跳过、`attachmentIndexControl=-2` 沿用全部实测通过。
- **未支持补间**：编号 1/2/3/4 未作为 2D 轨实现，但**本 `.sk` 完全不含这些类型**；本次运行 `unsupportedTweens=[]`、`unsupportedCalls=0`，没有任何静默跳过。
- **红线遵守**：`AnimTestScreen.java` 未改（9517 B，mtime `2026-12-28 11:11:52`）；不接大厅；不做 1,412 个资源批量处理；`sk_b1.json` 只新增字段不改既有字段含义；`build.gradle` 未改；`core` 纯净性脚本 PASS（13 个 class 无 libGDX 引用）。

## 1. 实现说明

### 1.1 新增与修改文件

| 文件 | 变更 | 说明 |
|---|---|---|
| `m1_hall/game/src/main/java/com/sgsreplica/game/SkAnimScreen.java` | 新增 | 独立 `.sk` 渲染测试屏（`--screen sk`），加载 JSON 与本地 PNG、渲染、HUD、交互、自动分步验收 |
| `m1_hall/game/src/main/java/com/sgsreplica/game/SkAnimator.java` | 新增 | 纯 Java/libGDX `JsonReader` 采样器（不依赖 OpenGL），骨骼世界矩阵、插槽 alpha/附件状态、四角点与 UV 计算 |
| `m1_hall/game/src/main/java/com/sgsreplica/game/LaunchOptions.java` | 最小修改 | 新增 `skStep`（默认 0）并解析 `--sk-step`；`screen` 注释补充 `sk` |
| `m1_hall/game/src/main/java/com/sgsreplica/game/DesktopLauncher.java` | 最小修改 | 支持 `--screen sk` → `new SkAnimScreen(t0, opts.autoDir, opts.skStep)` |
| `tools/sk_parse.py` | 只增字段修改 | 子图原无 `rect` 矩形，按 T3.1 补导出 `subTextures[].index / rect{x,y,w,h} / frame{x,y,w,h}`，并为 `type=0` 四边形补导出 `uvs`（8 float）；既有字段名与含义未改 |
| `sk_b1.json` | 重生成 | 大小由 B1 时的 116,585 B 变为 **132,433 B**；117/117 子图均含 `rect`；重生成时脚本自验 **六项校验 6/6、锚点 13/13** 全过，119 个已匹配 `subTextureIndex` 与子图名 0 不一致 |

运行方式（项目目录下，`GRADLE_USER_HOME=/root/.gradle-m1`）：

```bash
xvfb-run -a -s "-screen 0 1600x900x24" ./gradlew :game:run --offline --args="--screen sk --auto /workspace/docs/shots/sk"
# 单步复测：追加 --sk-step 1 / 2（3 跑完整三步流程）；不带 --auto 则纯交互运行（空格暂停/继续，1/2/3 切换，Esc 退出）
```

### 1.2 采样与坐标合成口径（对齐 Laya `laya.ani` 源码）

- **骨骼局部矩阵**：`Transform.getMatrix()` 顺序 `scale → skew(若≠0) → rotate(skX°) → translate(x,y)`；关键帧增量映射与运行库一致：`scX*k0, skX+k1, skY+k2, scY*k3, x+k4, y+k5, skewX+k6, skewY+k7`。
- **骨骼世界矩阵**：根骨左乘 `yReverseMatrix = Matrix(1,0,0,-1,0,0)`（本文件 `yReverse=1`），子骨 `world = parentWorld * local`（对应 `Matrix.mul(local, parent)` 语义；本文件骨骼 `inheritRotation/inheritScale` 全为 true）。按 `parent` 索引记忆化递归合成。
- **点变换与 Y 轴方向**：`x'=a*x+c*y+tx, y'=b*x+d*y+ty`；Laya 舞台 Y 向下，libGDX 世界 Y 向上，输出坐标取 `(px, -py)`。
- **插槽轨道匹配**：按 `node.name` 匹配插槽名（不按下标，`play2`/`play3` 并非每槽都有轨道）。第 0 列 `attachmentIndexControl`（插值 5 = 无插值），第 1 列 `alpha`（插值 0 = 线性），列宽 6。
- **附件控制与 `-2` 沿用**：当前选中帧控制值 `!= -2` 时按 `attachmentNames[round(ctrl)]` 用 `getDisplayByName` 同名规则（首个匹配）求 display 下标；控制值为 `-2`（或 NaN）时向**当前帧之前**回溯最近一个非 `-2` 控制关键帧，整段前置 `-2` 则回落到插槽初始 `initialDisplayIndex`（与运行库逐帧“保留当前附件”状态机在本资源循环播放全程等价，见 §3 验收 4）。
  - `attachmentNames[4] == "null"`：找不到同名附件 → `activeDisplay = -1`（隐藏插槽，不报错）。
  - 磁盘初始 `attachmentName` 为 `"undefined"` 或 `"null"` 的 3 个插槽按运行库规则走 `displayIndex`（本文件均为 `-1`）→ 初始隐藏。

### 1.3 切图、图集旋转与绘制

- 为全部 **117** 个子图按 `rect{x,y,w,h}` 建立 `TextureRegion`（作为切图与尺寸来源），贴图尺寸 **1383×1543**，过滤 `Linear`。
- **不用普通 `draw(region)` 的原因**：本文件有 21 个 `type=0` 附件在图集中旋转 90° 打包，且存在裁剪偏移 `frame`；运行库 `Slot.draw` 也是用原始 UV 画四边形。
- **精确四边形提交**：对齐 Laya `Graphics.drawTexture` 的 `u/v/w/h/offset` 公式算局部 `qx,qy,qw,qh`，经骨骼世界矩阵 × display 局部矩阵变换四角 `(qx,qy), (qx+qw,qy), (qx+qw,qy+qh), (qx,qy+qh)`（取 `(px,-py)`），与磁盘 `d.uvs` 按 `q0..q3` 一一配对（PNG 图集运行库不覆写 `Bt.uvs`，已核对 `E={}` 分支），用 `batch.draw(texture, quadVerts, 0, 20)` 原样提交 20 float 顶点。
  - 已用 `zi` 插槽 `zi_kaishi`（“开启征程”文字）目视交叉验证：**文字正向、从左到右顺序正确、无上下翻转、无左右镜像**。
- **绘制顺序与混合**：严格按 `slots[]` 顺序绘制；`blendType=1`（名称含 `_bl_add`）切加法混合 `(SRC_ALPHA, ONE)`，其余为 `(SRC_ALPHA, ONE_MINUS_SRC_ALPHA)`，批末恢复默认混合；每帧开头显式 `glClear` 清屏。
- **跳过规则**：`subTextureIndex=-1` 且 `width=height=0`（如 `anniu/lg_huo_0`）或无有效子图的 display 不绘制；`activeDisplay=-1` 或 `alpha<0.01` 不绘制。
- **Viewport 居中**：对三动画代表时刻的活动可绘制 display（忽略 alpha 避免 t=0 透明帧退化）求合并包围盒并集 `(-153.24,-165.46)-(170.02,149.57)`，中心 `(8.39,-7.94)`，`worldWidth/worldHeight = 宽高 × 1.10 = 355.59×346.53`；`viewport.update(w,h,false)` 后显式重设相机中心（吸取 R1 经验）。

## 2. T3.2 分三步执行记录与截图清单

三步严格按“先静态后动画”依次实测（`--sk-step 1`、`--sk-step 2`、完整流程 `skStep=0`）：

1. **第 1 步（静态）**：先出忠实的 `play@0ms` 截图，再出一张同姿态强制 `alpha=1` 的临时诊断图（存系统临时目录、**不入交付目录**，验证完已删除）用于确认切图/坐标/层级。
   - 诊断图结果：画出 **5 个四边形**，`di` 圆盘底纹在下、`zi/zi_kaishi` 文字层在上、圆环光效与右上火焰位置合理，文字方向正确。
   - 目视自查发现并修复一处渲染缺陷：初版 `render()` 漏调 `glClear`，导致诊断图多帧 HUD 文字重影；补清屏后复测画面干净，确认无误后才进入第 2 步。
2. **第 2 步（`play` 连续播放）**：连续运行 5.5s，实测回绕 **5 次**，连续段平均 **60.00 fps**（整体 `avg_fps=59.66`），随后精确停在 `play@500ms` 出图。
3. **第 3 步（`play2/play3` 与交互）**：完整流程进入 `play2`，依次调用与真实 `InputProcessor` 共用的 `handleKey` 测 `3 → play3`、`1 → play`、`2 → play2`，精确停在 `play2@2000ms` 出图；再测 Space 从暂停恢复（时间推进）、再 Space 暂停（0.35s 内时间冻结）、再 Space 恢复，最后经 `Esc` 分支退出。

| 交付文件（均在 `docs/shots/sk/`） | 分辨率 / 字节数 | 采样时刻与状态 | 绘制四边形数 | 内容说明 | SHA-256（前 16 位） |
|---|---|---|---|---|---|
| `1_play_0ms.png` | 1600×900 / 24,939 B | `play@0.00 ms`（PAUSED，HUD 显示 `time=0.0/1000 ms`） | 0 | 忠实呈现源文件起始帧（源 alpha 全 0，见下说明），HUD 注明原因 | `a5577ac2bd26fab5` |
| `2_play_500ms.png` | 1600×900 / 349,888 B | `play@500.00 ms`（PAUSED，HUD 显示 `time=500.0/1000 ms`） | 6 | 圆盘、光环（加法混合）、文字、火焰等正常叠加显示 | `2fcb53e5e22587c5` |
| `3_play2_2000ms.png` | 1600×900 / 348,839 B | `play2@2000.00 ms`（PAUSED，HUD 显示 `time=2000.0/4000 ms`） | 6 | `play2` 动画姿态与光效层叠正常 | `21e9cd194beec1d7` |

> **关于 `1_play_0ms.png` 画面只有 HUD（重要事实）**：源 `.sk` 的 `play@0` 是**官方数据本身的透明起始帧**——5 个非隐藏插槽（`di`、`quan3_00_bl_add`、`quan3_0_bl_add`、`zi`、`lg_huo`）在该时刻的源 `alpha` 全部为 `0`，其余 5 个插槽（`glow_6_bl_add`、`quan1_bl_add`、`sg_bl_add`、`sg2_bl_add` 控制值 4 指向 `"null"`，`di2_bl_add` 初始 `displayIndex=-1`）均隐藏。`inspectAlpha=false` 时实测 `quads=0`、强制 `alpha=1` 诊断时 `quads=5`，证明切图/坐标/层级本身正常。未篡改源 alpha 去硬凑画面。

## 3. 四项验收结果（最终完整流程实测）

| # | 验收项 | 要求 | 实测结果 | 结论 |
|---|---|---|---|---|
| 1 | 三张截图 | `play@0ms`、`play@500ms`、`play2@2000ms` 存 `docs/shots/sk/` | 三张全部生成并逐张目视检查（§2 表含字节数与哈希） | **通过** |
| 2 | 世界坐标无 NaN/无穷 + t=0 前 10 个坐标 | 任意采样时刻无 NaN/Inf，报告打印 t=0 前 10 个 | 静态对三动画按 **1ms 稠密采样 + 6 个边界时刻（含 `dur`、`dur+50`、`-10`、`dur*0.3333`）** 共 **6021 个采样点 × 120 display = 722,520 个原点坐标**（并校验全部 4 顶点矩阵 6 分量），非有限数 **0**；连续渲染运行期间逐帧检查 120 display 坐标，非有限数 **0**。t=0 前 10 个坐标见下表 | **通过** |
| 3 | 性能 | 首帧 <1s，运行 ≥55fps | 进程启动 `t0` 到首帧绘制完成 **498.0 ms**（其中 `create` 内资源加载+建模+静态数值自检合计 `loadMs=195.8 ms`）；连续播放性能采样 `frames=1018, elapsed=17.09s, avg_fps=59.55, avg_frame_ms=16.79, p50=16.67, p95=16.68, p99=16.75 ms`，99.71% 帧间隔 ≤16.95ms；`play` 连续段 `avg_fps=60.00`（另一次单步 2 复测首帧 502.0ms、`avg_fps=59.66`） | **通过** |
| 4 | 边界语义 | 末帧 0ms 不除零、`subTextureIndex=-1` 不崩、`-2` 沿用正确 | `lastZeroMsPass=true`（精确取 `dur`、`dur+50` 等无 NaN/Inf；代码中 `durationMs<=0` 直接返回 `cur` 值，对应运行库 `dData=0`）；`placeholderSkipPass=true`（`anniu/lg_huo_0` 被明确跳过且不崩）；`minus2Pass=true`（见下详解）；另 `nullAttachHidePass=true`（控制 4 → `"null"` → 隐藏不崩） | **通过** |

### `play@0ms` 前 10 个 Display 的世界原点坐标（libGDX 世界系，Y 向上）

| 下标 | 插槽 / Display（attachmentName） | X | Y |
|---|---|---|---|
| #0 | `di` / `di` | 0.000 | -0.000 |
| #1 | `lg_huo` / `anniu/lg_huo_0` | -1.997 | -9.709 |
| #2 | `lg_huo` / `anniu/lg_huo_00` | 1.690 | -6.385 |
| #3 | `lg_huo` / `anniu/lg_huo_01` | 0.000 | -0.000 |
| #4 | `lg_huo` / `anniu/lg_huo_02` | 0.980 | -16.100 |
| #5 | `lg_huo` / `anniu/lg_huo_03` | 3.265 | -8.782 |
| #6 | `lg_huo` / `anniu/lg_huo_04` | -0.630 | -5.250 |
| #7 | `lg_huo` / `anniu/lg_huo_05` | -0.630 | -5.250 |
| #8 | `lg_huo` / `anniu/lg_huo_06` | -0.630 | -5.250 |
| #9 | `lg_huo` / `anniu/lg_huo_07` | -0.630 | -5.250 |

注：`allDisplay*` 数组按 skin slot 顺序展开全部 **120 个** display（#1–#9 同属 `lg_huo` 皮肤槽下的不同候选 display，未激活的 display 也有世界矩阵坐标，因此 #6–#9 位置相同属正常）；与独立 Python 参考实现算出的 `(0,0), (-1.997,-9.709), (1.69,-6.385), (0,0), (0.98,-16.1), (3.265,-8.782), (-0.63,-5.25)...` **逐位一致**。

### `-2` 沿用语义的实测覆盖与等价性说明

- 对 JSON 全轨道扫描确认：本文件所有 `-2` 控制值均为**首段 `-2` 链**（不存在“先非 `-2` 切换、后接 `-2`”的中途保持帧；唯一的非 `-2` 首段外控制在 `lg_huo@play` 的 `t=1000ms duration=0ms` 末帧，循环播放区间内不可达）。
- 因此采样器“从当前帧向前找最后一个非 `-2` 控制帧、找不到回初始附件”的无状态算法，与运行库逐帧“`-2` 不改当前附件”的状态机在本资源循环播放全程等价。
- 自动断言实测三组：
  1. `lg_huo@play` 在 `t=0/250/500/999ms`（该段关键帧控制值均为 `-2`）保持 `anniu/lg_huo_00`；
  2. `quan3_00_bl_add@play` 在 `t=0/250/500/999ms`（全轨 `-2`）保持初始 `quan3_00`；
  3. `di2_bl_add@play2` 在 `t=0/1000/2000/3999ms`（前导 `-2`、初始隐藏）保持 `activeDisplay=-1`（验证 `-2` 不会把隐藏插槽错误切出附件）。

## 4. 未支持补间类型清单与运行触发情况

| 插值编号 | 名称 | 本采样器状态 | 本 `.sk` 中是否出现 | 运行触发次数 |
|---|---|---|---|---|
| 0 | Linear（线性） | 支持 | 是（`lerpType=2` 控制字 144 处；公共插值列含 0） | 正常采样 |
| 5 | NoInterpolation（无插值） | 支持 | 是（控制字 438 处；插槽第 0 列全部为该类型） | 正常采样 |
| 6 | Bezier（三次贝塞尔） | 支持（控制点 x/y 对比例二分 24 次求参数 u 求 y；`dt` 比例 clamp 到 `[0,1]`） | 是（35 个 `custom` 关键帧含 **74** 段 type 6 曲线；三动画 1ms 稠密采样全覆盖） | 正常采样，`unsupportedCalls=0` |
| 7 | BezierOffset | 顺带实现（按运行库公式；边界退化时回落当前帧值） | 否 | 0 |
| 1 / 2 / 3 / 4 | Quaternion / Angle / Radians / Matrix4x4 | **未支持**（未作为 2D 骨骼/插槽轨实现） | **否**（公共 `interpolationIds` 仅 `{0,5}`；`lerpType=2` 控制流遍历仅出现 `0/5/6`） | **0**（`unsupportedTweens=[]`、`unsupportedCalls=0`） |

> 非静默保证：`sampleTrack` 遇到未识别编号会写入 `unsupportedTweens` 集合并累加 `unsupportedCalls`（随后降级线性），而 `finishAndExit()` 中 `animator.unsupportedTweens.isEmpty()` 是 `ok:true` 的必要条件——一旦出现未支持补间，自动验收会直接判失败并在报告数据中暴露。

## 5. 遗留风险与说明

1. **`play@0ms` 透明起始帧特性**：交付的 `1_play_0ms.png` 按源数据忠实呈现为纯背景 + HUD（源 alpha 全 0）。如果后续验收期望 t=0 直接看到字与底纹，需要明确是改看 `play@500ms` 类时刻，还是接受额外的 alpha=1 诊断口径（本轮不篡改数据）。
2. **`lg_huo` 的 `type=1` 带权网格为近似绘制（最主要的视觉差异来源）**：`lg_huo` 皮肤槽有 61 个 display，其中 60 个 `anniu/lg_huo_00.._59` 是 `type=1` 带权重网格附件（`width=height=0`，约 62 个 UV、带骨骼权重与三角形索引）。按本轮指定的“切 `TextureRegion` 绘制”口径，对激活的 `type=1`（`subTextureIndex>=0`）用其匹配子图 `rect` 尺寸画中心四边形（`fallbackUVs` 由子图矩形构建），**未做网格骨骼蒙皮顶点加权变形与 Deform 轨道应用**，也未用 `drawTriangles` 画原网格。因此附件切换、alpha、层级一致，但火焰/流光轮廓与官方网格蒙皮渲染存在形态差异。后续若要 1:1 还原，可在 B3 补 `type=1` 蒙皮顶点计算 + `batch.draw` 三角形索引。
3. **IK / Transform / Path 约束未参与求值**：运行库 `Bone.update` 后还有 IK、Transform（TF）、Path 约束修正，本资源动画头对应数组长度均为 0（未配置这些约束），故当前递归矩阵与原版一致；若后续扩展到含 IK/TF 的 `.sk` 需补对应求解器。
4. **骨骼无增量轨道时的回退**：`sample` 在骨骼无对应轨道时以 `scale=1, 其余增量=0` 合成局部矩阵（本文件三动画 16 条骨骼轨道齐全，均走轨道分支）。
5. **图集边缘双线性微渗透**：旋转/紧凑排布子图在 `Linear` 过滤下边缘极淡的邻接像素可被采到，截图右侧可见两处最大 RGB 仅 `[6,6,4]`（等效 α≈0.02）的微点，非几何或坐标错误，正常观看不可见。
6. **性能口径**：默认帧率上限 `fpsCap=60`（`useVsync(false)` + `setForegroundFPS(60)`），因此测得的是 60 帧上限下的稳定度（平均 59.55fps、p99 16.75ms），不是解除限帧后的极限吞吐；CPU 采样未启用 Laya 的 `cacheFrameRate` 帧数据缓存，但已实测远低于 16.67ms 预算。
7. **B1 文档数字口径**：`docs/sk_b1_report.md` 仍记录 B1 阶段原始 JSON 大小 116,585 B；B2 因只增字段补 `rect/frame/index/uvs` 重生成后为 132,433 B，六项校验与 13 锚点重跑仍全过。为遵守“尽量少改无关文件”未回改 B1 报告。
