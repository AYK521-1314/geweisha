# M1 大厅 Demo 验收报告（T1.1–T1.5）

> 日期：2026-12-28 ｜ 工程：`/workspace/m1_hall`（Gradle 9.8.2 + libGDX 1.14.2 + LWJGL 3.3.3，Java 20 编译、字节码目标 17）
> 交付：`dist/m1-hall-0.1.0.jar`、`docs/shots/m1/1_initial.png`、`2_general_btn.png`、`3_card_btn.png`、对比图 `docs/shots/m1_compare_initial.png`
> 约束遵守：动画一律静态占位 + 虚线框（`.sk` 未解析）；未拉取任何新资源（复用 M0 的 11 个已校验文件）；未触碰安卓线、未做 P3.5。

## 一、验收数字

| 项 | 要求 | 实测 | 结果 |
|---|---|---|---|
| T1.1 窗口 | `:game:run` 开 1600×900 | 1600×900，Mesa GL 4.5（Xvfb 软件渲染） | 通过 |
| T1.1 模块 | core 纯 Java + game + tools | 三模块齐全，core 13 个 class 经 `scripts/check_core_pure.sh` 校验无 libGDX 引用 | 通过 |
| T1.2 节点加载 | 26 节点全部成功 | 26/26；5 个资源文件 CRC32 与 `version.json` 一致 | 通过 |
| T1.2 缺资源 | 报明确错误与 URL | 缺 `fqyzBase.png` 演练：退出码 2，报 `https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzBase.png?v=85738b86` | 通过 |
| T1.3 视觉还原 | 与 HTML 预览对比，≤3 处偏差 | 全图平均像素差 0.20/255；9 个带图控件 8 个 MAD<5，偏差清单 3 条 | 通过 |
| T1.4 交互 | 4 按钮响应、面板可关 | generalBtn / cardBtn / wukuBtn / jumpBtn 全部打开占位面板并打印 handler 行号；关闭钮与 ESC 均可关闭 | 通过 |
| T1.5 首帧 | <2 s | jar 冷启动 3 次：639 / 614 / 592 ms（均值 615 ms） | 通过 |
| T1.5 帧率 | 稳定 60fps | 3 次 × 10 s：平均 60.0 fps，p99 帧时间 16.68–16.73 ms，600 帧中 0–1 帧超 16.95 ms | 通过（软件渲染，见待复核） |
| T1.5 纹理 | 张数报告 | 9 张（合批前后不变） | 通过 |
| T1.5 jar | 可运行 | `dist/m1-hall-0.1.0.jar` 17,322,774 B，`java -jar` 运行成功 | 通过 |

## 二、各步骤记录

### T1.1 脚手架
- 三模块：`core`（纯 Java，包含 `core.rule` / `core.model` / `core.event` 包）、`game`（libGDX + lwjgl3）、`tools`（无窗口资源校验 + Python 脚本）。
- 运行：`cd /workspace/m1_hall && ./gradlew :game:run`（无显示环境用 `xvfb-run -a -s "-screen 0 1920x1080x24" env LIBGL_ALWAYS_SOFTWARE=1 ./gradlew :game:run`）。
- 环境说明：沙盒已有的 `/root/.gradle/init.gradle` 含拼写错误（`mavelCentral()`）导致 Gradle 无法启动；未改动该文件，改用 `GRADLE_USER_HOME=/root/.gradle-m1` 绕开。

### T1.2 数据与资源
- 选型：**离线转换**为 libGDX `.atlas`（`m1_hall/tools/laya_atlas_to_gdx.py`）。理由：AssetManager 可直接用官方 `TextureAtlasLoader`；生成物符合 TexturePacker 文本格式，可被官方工具链读取；可离线断言。代价是多一份 `.atlas` 与 PNG 副本；运行时解析器需自写 AssetLoader 并重复已有逻辑，未采用。
- 转换：`fqyzHall` 22 帧、`fqyzBase` 48 帧，PNG 副本 SHA-256 与源一致，输出在 `assets/web/gdx/`。
- 加载：`AssetManager` 加载两个 `.atlas` 与背景图，`data/hall_layout.json` 由 core 的纯 Java 模型解析；控制台逐节点输出 `[OK]`，汇总 `节点载入成功 26/26`。无窗口校验日志见 `docs/shots/t12_asset_check.txt`。

### T1.3 视觉还原
- 严格按 `hall_layout.json` 的 `x/y/w/h` 绝对定位（`y = 900 − abs_y − h`），不做逐控件微调。
- 按钮首皮肤 = `background.texture`，第二皮肤作悬停态。
- 14 个 `SgsText` 用 FreeType（随包子集字体 Noto Sans CJK SC，147 KB，OFL），尺寸按 JSON 的 `text_estimated`；`timeTxt` 显示占位文案「活动时间(动态)」，其余 13 个文案在 JSON 中为空，与 HTML 预览一致保持为空。
- `jumpBtn` 由 `config/demo.properties` 的 `hall.jumpBtn.visible` 控制（默认 true）；`startBtn` 为 227×234 静态占位 + 虚线框。
- 本轮两处修复已落地：`CountingBatch` 覆盖全部 17 个 `draw` 重载（修正 `TextureRegion` 计数漏算）；无直接绑定的按钮（`switchBtn`）点击仅打印日志、不抛异常。

### T1.4 交互
| 按钮 | handler | 出处 |
|---|---|---|
| generalBtn | `this.onGeneralBtnClick` | `main.pretty.js:331850` |
| cardBtn | `this.onCardBtnClick` | `main.pretty.js:331853` |
| wukuBtn | `this.onWukuBtnClick` | `main.pretty.js:331856` |
| jumpBtn | `this.onJumpBtnClick` | `main.pretty.js:331887` |

点击经 Stage 命中检测触发，打开纯色底 + 标题 + 关闭钮的占位面板并打印 handler 行号；自动化验证 4 个按钮全部打开、关闭钮与 ESC 均关闭成功，失败数 0。截图对应：`1_initial.png`（初始）、`2_general_btn.png`（点 generalBtn）、`3_card_btn.png`（点 cardBtn）。

### T1.5 性能与打包
- 帧率基于 `Gdx.graphics.getDeltaTime()`（预热 2 s 后采样 10 s）。
- 纹理 9 张：`fqyzHall.png` 790×798、`fqyzBase.png` 1024×637、背景 1600×900、1×1 白色、字体页 1024×1024 ×4、512×512 ×1。
- 合批前后：初始画面 242 次精灵绘制 → 合批后 10 次提交；开面板后 373 次 → 17 次提交；强制逐精灵提交为 242 / 373 次提交。两种模式均为 60.0 fps（`setForegroundFPS(60)` 限帧，未开垂直同步）。
- 运行 jar：`cd /workspace && java -jar dist/m1-hall-0.1.0.jar`（自动向上探测工作区，也可 `-Dsgs.workspace=<路径>`）。

## 三、与 HTML 预览的偏差清单（3 条）

1. `timeBg` 区域 MAD=12.27（其余 8 个带图控件 <5）：差异全部来自占位文案「活动时间(动态)」字体不同（Chromium 回退字体 vs Noto Sans CJK），贴图一致。
2. HTML 预览中 `jumpBtn` 左上角的橙色「条件」标签是预览工具的注释标记，未复刻。
3. 文本基线：`timeTxt` 按估算尺寸 82×26 定位，不同字体的基线可能有 ≤2 px 差异（见待复核）。

## 四、待复核（视觉判读，建议换强模型看图）

- 占位文案颜色（#DEBA89）与字重是否贴合网页端；网页端真实文案尚未取得。
- 虚线框颜色观感。
- 帧率数据来自 Xvfb + llvmpipe 软件渲染，真实 GPU 下未测。

## 五、未做事项

- `startBtn` 中心 `.sk` 动画：按约束仅静态占位；盘点结论见 `docs/anim_report.md`。
- `switchBtn` 的真实点击绑定位置、`jumpBtn` 的 `CheckShowOpenChestBoxBtn()` 真实条件、13 个 `SgsText` 的运行期文案：均为 TODO。
- `difficultyTex`（0×0 动态纹理）未绘制，与 HTML 预览一致。
- P3.5 武将归属补全、M1.5-A/B 动画实现：按分工本轮未做。
