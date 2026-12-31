# M2-4 皮肤页验收报告（M2.5 更新版）

- 实现类：`src/game/src/main/java/com/sgsreplica/game/SkinPage.java`；共享 `SkinCatalog`（`skin_ui.tsv` 5,810 行）与 `SkinCardRenderer`。
- 入口：大厅按 `F4` 或 `--screen skin`；支持从图鉴/收藏册带参数跳入，也支持 CLI `--m2-arg item:<id>|gen:<gid>`、`--skin-item <id>`。`ESC` 关闭回大厅。
- 自动验收结果（`docs/shots/m2/skin/m2_result.json`）：`ok=true`、`hallRegressionPass=true`，业务截图 **8 张**（新增纯 `.sk` 降级实证图）。
- 参数定位独立实测：`--m2-arg gen:1` → `resolvedItemId=10010100`、`openArgResolutionPass=true`；`--skin-item 63240200` → `resolvedItemId=63240200`、`openArgResolutionPass=true`（两者进程 rc=0）。

## 1. 皮肤池、关联与品质口径

- `ItemType==5` 共 5,810 行；`SkinConf` 命中 5,809（唯一未命中道具 `71020301`）。`isRelation`（`SkinGradeType ∈ {7,8,10}`）排除 690 项，静态非限定本体池 **`staticNonLimitPool=4,743`**（`poolExcludesRelation=true`）。
- 拥有、新获得、品质/动态筛选均基于本地可复现模拟规则，明确标注“模拟”，不冒充服务端衣柜。

## 2. 详情资源计算与切换规则

`effectiveResource` 优先级：炫彩（`ColorFulSkinID`，`500290` 第 2 项 `5120702`，`changed=true`）> 觉醒形态（`skinId=1163001` `awakeType=7`：`1163001→1163002`，`changed=true`）> 动态/静态资源（`useDynamic` 决定走 `dynDirResource` 或本体 `resource`）。
- 静态立绘基础回退链：`big/static → window → seat/static → head`；动态降级时走 `resolvedStaticPortrait()`：当前生效 resource 找不到静态图则回退本体 `selected.resource`（M2.5 修复的空框根因，见第 3 节）。
- 切换同武将另一款皮肤：`portrait` 由 `big/static/632402.png` 变为 `seat/static/132401.png`，`portraitOrDirChanged=true`。

## 3. Spine 实播、动作表与纯 `.sk` 降级实测（M2.5 修复）

- 动作数据源 `app.config.sgs_client_moblie_skin_spine_conf.json`（213 行 → `skin_spine_index.json`）。目录 `832402/` 计数 `[sk=7, skel=3, atlas=10, png=12, json=7]`。
- 实播：`SkeletonBinary` + `TwoColorPolygonBatch` + GL Scissor；Spine 版本 `4.0.56`、骨骼/插槽/动画 `[178, 61, 2]`，`dynamicRenderMode="spine-skel-live"`、`spineReady=true`；动作 6 项，切换后动画 `play2`。
- **纯 `.sk`（无 `.skel`）降级前后对比**：
  - 修复前：旧自动测试只跑 `832402` 的 `.skel` 实播，纯 `.sk` 分支从未实测；且降级画面用 `bestStaticImage(effectiveResource())` 以动态目录号查静态图。
  - 实测抓出真缺陷：切到纯 `.sk` 目录 `700201/` 时动态资源号为 `700201`，而静态立绘属于本体资源 `500201`（`seat/static/500201.png` 存在，`700201` 四个静态目录均无图）——旧代码会出现降级空框。
  - 修复后：`resolvedStaticPortrait()` 回退本体 `selected.resource`。实测 `itemId=50020100`（飞龙在天）：`skCount=2, skelCount=0`、`spineReady=false`（未调用 Spine loader）、`staticPortraitKey=res/assets/runtime/general/seat/static/500201.png`、`staticFallbackExists=true`、`pureSkFallbackTest.pass=true`，随后自动恢复原选中皮肤。
  - 截图 `08_skin_pure_sk_fallback.png` 目视确认关羽静态立绘完整显示、界面明示 `Spine=静态/降级` 与纯 `.sk` 原因。

## 4. 配音规则修正与风格切换真实验证（P0 级修复）

- **错误根源 1（跨行错并）**：旧 `voiceOptions` 按 `(SkillID, Slot, DialogText)` 分组，经典模式取 `sounds[1]`，把同皮肤下同 `SkillID` 的其他技能/音效源合并进同一组——实测同皮肤产生 **836** 个多音效误并组（如 `100301` 把 `ZhangFei_PaoXiao_01` 与 `spell34_1` 合并），经典切换变成偷换别人的声音。同时 `v.skillPath` 漏赋值、异常被 `ignored` 吞掉。
- **原版真实规则核对（`main.pretty.js` 源码）**：
  - `GeneralSkinEffectVO.GetSoundName`（行 123507-123510）：`effects` 为该行非空 `Effect1..4` 数组列表，`playedOrder` 轮转取 `t = effects[playedOrder]`，仅当 **`dubbingStyleType == DSTClassical` 且 `t.length >= 2`** 才取 `t[1]`，否则取 `t[0]`。
  - 当前本地两份语音表 49,744 个非空 `Effect` 槽位**数组长度全部为 1**（M2.5 运行时 `effectArraysLenGe2Count=0`），故**按原版规则当前版本的皮肤对话 MP3 在两种风格下本就相同**（`skinDialogVoiceStyleComparison.changed=false` 且 `unchangedExpectedByOriginalRule=true`，不把它伪装成“路径已变化”）。
  - `dubbingStyleType` 真正改变路径的原版位置：卡牌 `_classic` 后缀（行 49421/54541）与 **`GameSoundConfiger.GetSoundRes`**（行 409655：`DSTClassical` 取 `CanonSound`、`DSTProfession` 取 `HighQualitySound`，路径前缀 `res/assets/runtime/voice/spell/` 见行 98119），对应 `data/datapack/config/app.config.sgs_game_sound.json`（32 行，19 行两者不同）。
- **M2.5 修复实现**：`voiceOptions` 改为按 `(source_table, ConfID, Slot)` 分组（`ConfID` 空时按唯一行号），严格实现 `t.length>=2 && classic ? t[1] : t[0]`，结果按 `mp3Path` 去重（`voiceOptionPathsUnique=true`）；补全 `skillPath`、异常打印日志。
- **风格切换三步验证（修复前只断言 `voiceVerifyCount=2` → 修复后全链路断言）**：
  - 按钮单次切换 + 磁盘回读：`dubbingStyleButtonClicksTest` 实测 `0 → 点击 → 1（reread 1）→ 再点 → 0（reread 0）`，`singleTogglePass=true`。
  - `GameSoundConfiger` 真实候选切换：选 `ConfId=8, SpellID=16, EventID=2` 装备音效，高品质（本地 `dubbingStyle=0`）路径 `res/assets/runtime/voice/spell/armor_baguazhen.mp3`（52,079 B，CRC `766eecb9`），经典（`dubbingStyle=1`）路径 `res/assets/runtime/voice/spell/spell16.mp3`（21,046 B，CRC `cee44a46`）。两文件从官方 CDN 带 Referer 下载并核对 `version.json` CRC 一致；`gameSoundStyleTest.pathChanged=true`、`bothLocalExist=true`。
  - 截图展示与基线恢复：第 3 次点击保持“配音：经典”供 `05` 截图（`05` 中 `style` 按钮与 v0 路径核验高亮可见），随后 tick 40 恢复基线 `dubbingStyle=0`，最终磁盘回读 `dubbingStyleFinalReread="0"`、`styleRestoredToBaseline=true`；`voiceVerifyCount=2` 仅作文件存在计数辅助。

## 5. 模拟穿戴与 UI 清理

- 模拟穿戴：写 `user_settings.properties` 的 `defaultSkin.324=63240200` 并新实例回读，`wearPersistVerified=true`、`wearCount=1`；协议串 `CMSG_CREQSKINSETDEFAULT {itemID:63240200, form:0}` 仅作示意不发包。
- UI 去乱码与误导：动作按钮去掉字集外的 `▶`（曾画成豆腐块）改 `*` 选中标记；`↔` 改 `<->`；语音按钮“试听/试听中 ■”改 **“路径核验/已核验”**；语音路径行 `[缺]` 改 `[OK]/[NO]` 并截短防溢出；鉴赏语音缩为 `.../voice/<skinId>.mp3 [OK]`（截图 `05` 目视无右缘截断）；波形说明明示“无头环境静音，仅示意”。`M2Fonts` 补充新增文案及 `●「」` 等字集。

## 6. 截图索引（相对 `docs/shots/m2/skin/`）

- `01_skin_list_pool.png`：静态本体池 4,743 列表。
- `02_skin_detail_static_before_wear.png`：静态详情（穿戴前）。
- `03_skin_dynamic_on.png`：动态 Spine `.skel` 实播（`832402`）。
- `04_skin_action_switched.png`：动作切换后（`play2`）。
- `05_skin_voice_style_switch.png`：配音风格按钮“经典”态与 GameSound 验证、语音路径核验。
- `06_skin_wear_persisted.png`：模拟穿戴持久化回读成功。
- `07_skin_after_change_skin.png`：切换第二款皮肤后路径对比。
- `08_skin_pure_sk_fallback.png`：**新增**：纯 `.sk` 目录 `700201/` 降级静态立绘实证。
- `hall_regression.png`：大厅回归截图。

## 7. 离线边界与复现命令

- 拥有、穿戴、炫彩/觉醒均只改本地预览或本地 properties，不发网络包；MP3 仅做本地路径与存在核验，不声称发声。
- 本页 `ok` 判据已包含：`poolExcludesRelation`、`wearPersistVerified`、`portraitOrDirChanged`、`voiceVerifyCount>=2`、`dubbingStyleButtonClicksTest.singleTogglePass`、`gameSoundStyleTest.pathChanged && bothLocalExist`、`pureSkFallbackTest.pass`、`styleRestoredToBaseline`、`voiceOptionPathsUnique`、`openArgResolutionPass`（有参数时）。

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 PATH=$JAVA_HOME/bin:$PATH GRADLE_USER_HOME=/root/.gradle-m1
cd /workspace/src && ./gradlew build --no-daemon && bash scripts/check_core_pure.sh
cd /workspace
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 \
  java -jar src/game/build/libs/game-0.1.0.jar --screen skin --auto /workspace/docs/shots/m2/skin
```
