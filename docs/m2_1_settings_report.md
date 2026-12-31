# M2-1 设置页验收报告（含 60/120/跟随显示器帧率）

- 实现类：`src/game/src/main/java/com/sgsreplica/game/SettingsPage.java`；帧率逻辑：`FpsMode.java`；本地持久化：`M2Settings.java`。
- 挂载方式：作为 Scene2D `Group` 覆盖层挂到 `HallScene`，不改动默认大厅绘制；大厅按 `F1` 或启动参数 `--screen settings` 进入，`ESC` 逐层返回。
- 自动验收结果（`docs/shots/m2/settings/m2_result.json`）：`ok=true`，`hallRegressionPass=true`，业务截图 5 张。
- 自动验收后基线保护：`src/config/demo.properties` 最终恢复为 `hall.fpsMode=60`（M2.5 复核未变）。
- M2.5 说明：本页在 M2 已通过项无需重复修复；仍保留的“未过/降级”只有离线/无头**设计环境边界**（见第 7 节），已纳入 `docs/m2_fix_list.md` 文末边界说明而非冒充代码缺陷。

## 1. 页签与功能范围

| 页签 | 内容 | 存储位置 / 键 |
|---|---|---|
| 系统 | 帧率三档（60 / 120 / 跟随显示器）、主音量/音乐/音效/语音加减与静音、特效开关、抗锯齿、窗口模式、判定气泡、AI 提示、送花、屏蔽陌生人、座位布局 | `demo.properties` 的 `hall.fpsMode`；`user_settings.properties` |
| 技能 | 25 个固定技能单控（自动/手动）与批量自动/手动切换、技能描述版本（`SDTSimple` 等） | `skill.<SKILL_ID>`、`skillBatch`、`skillDescribeType` |
| 定制 | 牌面（`cardFace`）、手牌样式（`handCard`）、命中特效（`hitEffect`）、配音风格（`dubbingStyle` 0/1） | `user_settings.properties` 同名键 |

## 2. 帧率即时生效与持久化规则

1. 三档合法值为 `60` / `120` / `display`，非法值由 `FpsMode.normalize` 归一为 `60`。
2. 点击按钮立即调用 `FpsMode.applyRuntime(mode)`：
   - `60`：`setVSync(false)` + `setForegroundFPS(60)`。
   - `120`：`setVSync(false)` + `setForegroundFPS(120)`。
   - `display`：`setVSync(true)` + `setForegroundFPS(1000)`（垂直同步跟随显示器刷新率，上限 1000 防失配卡死）。
3. 持久化写入 `src/config/demo.properties` 的 `hall.fpsMode`：只替换该键所在行，保留注释与其它键，临时文件 + `ATOMIC_MOVE` 原子覆盖。
4. 下次启动时 `DesktopLauncher` 读取 `Workspace.detect().config.fpsMode`，调用 `FpsMode.applyLaunch` 在窗口创建前设置 vsync/FPS；显式 CLI `--fps-cap N` 优先于配置文件（`LaunchOptions.fpsCapExplicit`）。
5. `core` 模块 `DemoConfig` 新增 `fpsMode` 字段并加入 `describe()`；`check_core_pure.sh` 通过（13 个 class 无 libGDX 引用，M2.5 复测仍通过）。

## 3. 本地通用设置持久化规则

- 落盘文件：`/workspace/m1_hall/config/user_settings.properties`（`m1_hall` 为指向 `src` 的软链，等同 `src/config/user_settings.properties`）。
- `M2Settings.set(key,value)` 每次修改立即 `Properties.store` 写盘；音量边界与开关取反均先更新内存再落盘并回读。
- 当前主要键与基线值：`volume.master=70`、`volume.music=65`、`volume.sfx=75`、`volume.voice=85`、`mute.master/music/sfx/voice=false`、`specialEffectsSwitch=false`、`openAntialias=false`、`windowMode=auto`、`judgePopup=true`、`aiHelp=false`、`showFlower=true`、`blockStrangerMsg=true`、`seatLayout=new`、`dubbingStyle=0`（M2.5 皮肤页切换测试后已复核恢复为 `0`）、`cardFace=default`、`handCard=default`、`hitEffect=0`、`skillDescribeType=SDTSimple`。
- 25 个技能键默认 `true`（键名示例 `skill.GUANXING`、`skill.JIZHI` 等），支持 `skillBatch` 批量置位。

## 4. 自动验收指标与证据

- 帧率序列：`60 → 120 → display` 共切换 3 次（`fpsSwitchCount=3`）；模拟重启重新读盘验证 `restartRereadFps="display"`，随后恢复基线 `60`，落盘复核 `hall.fpsMode="60"`。
- 本地设置写入回读：`verifiedWrites=32`、`failedWrites=0`；覆盖音量（`volume.master=70`）、屏蔽陌生人（`blockStrangerMsg=true`）、描述版本、单技能开关与批量模式等。
- 页面关闭覆盖层后自动执行大厅 `generalBtn` 面板开/关交互回归，`hallRegressionPass=true`；全页结果保存在 `m2_result.json`。
- `dubbingStyle` 在皮肤页的真实跨页消费逻辑已在 M2.5 修正（见 `docs/m2_4_skin_report.md` 第 4 节），本页定制页写入值与皮肤页读取值一致使用本地 `0=高品质/专业(DSTProfession)`、`1=经典(DSTClassical)` 映射（注意原版枚举 `DSTClassical=1, DSTProfession=2`，本工程 properties 用 `0/1` 两值并已在 `SkinPage` 注释标明转换关系）。

## 5. 截图索引（相对 `docs/shots/m2/settings/`）

- `01_settings_system_default60.png`：系统页默认 60 帧档。
- `02_settings_fps120_applied.png`：切换 120 帧档并即时生效、落盘。
- `03_settings_fps_display_persisted.png`：切换跟随显示器档并重读持久化成功。
- `04_settings_skill_tab.png`：技能页 25 技能单控/批量与描述版本。
- `05_settings_custom_tab.png`：定制页牌面/手牌/特效/配音风格。
- `hall_regression.png`：关闭 M2 页后大厅回归截图。

## 6. 复现命令

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 PATH=$JAVA_HOME/bin:$PATH GRADLE_USER_HOME=/root/.gradle-m1
cd /workspace/src && ./gradlew build --no-daemon
cd /workspace
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 \
  java -jar src/game/build/libs/game-0.1.0.jar --screen settings --auto /workspace/docs/shots/m2/settings
```

## 7. 与原版/服务端差异及已知边界（非代码缺陷，无“未全过”功能项）

- 离线环境不连接服务端：音量、技能单控、定制项只写入本地 properties，不发原版设置同步协议、不驱动服务端背包或技能可用态。
- 帧率 `applyRuntime` 即时作用于当前 GLFW 窗口；沙盒无显示器的虚拟 Xvfb 刷新率固定，`display` 档通过开启 vsync + 高前台帧率上限表达“跟随显示器”，其效果以运行时配置项与重读持久化验证，不虚构物理刷新率读数。
- 音效/配音在设置页调整的是本地开关与音量参数；无头沙盒 `disableAudio(true)`，不以无声环境伪造音频播放成功（按钮文案在皮肤/图鉴页已统一改为“路径核验”）。
- 字体使用本地提取的 Noto Sans CJK SC 子集（`work/m2_data/NotoSansCJKsc-Regular.otf`）动态生成，非原版手写字库；视觉风格为暗金复古复刻。
