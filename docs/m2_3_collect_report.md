# M2-3 收藏册验收报告（M2.5 更新版）

- 实现类：`src/game/src/main/java/com/sgsreplica/game/CollectPage.java`；与皮肤页共享卡片组件 `SkinCardRenderer.draw`。
- 入口：大厅按 `F3` 或启动参数 `--screen collect`；`ESC` 依次关闭奖励弹窗/海报/套装详情/故事套装列表后回大厅。
- 自动验收结果（`docs/shots/m2/collect/m2_result.json`）：`ok=true`、`hallRegressionPass=true`，`screenshots` 数组 7 张（目录无旧文件残留）。
- 数据源：`work/m2_data/skin_suits_bundle.json` + 共享 `SkinCatalog`（`skin_ui.tsv`）。

## 1. 核心数据口径（实测）

| 指标 | 实测值 | 说明 |
|---|---:|---|
| 套装总数 `SkinSuitConf` | 80 | 全量解析；原始与 `Filled` 口径均为 70 套可集齐（其余未达 `SkinSuitMax` 配置） |
| 故事组 `SkinSuitStoryConf` | 8 | 画布按 `StoryPos` 比例摆位，图标本地全部存在 |
| 海报摆位 `SkinSuitPosConf` | 766 | `PosX/PosY/Zorder/SkinID/SuitID` |
| 臻品页 / 集传页时间可见套数 | 27 / 7 | 集传原始类型为双 T `SSTTBiography`（7 行），代码兼容 `SSTBiography`；`SSTStory` 46 套归故事页 |
| 套装 `80x80` 官方图标本地存在 | **79 / 80** | `suitOfficial80x80IconLocal="79/80"`（M2.5 补拉） |

- 套装进度 `cur/max`：本地模拟永久拥有集中 `!isRelation && !IsLimit` 计数封顶 `SkinSuitMax`；`Filled` 对齐原版 `GeneralSkinSuitVO.Filled`（有效数 = `SkinSuitMax` 且有摆位行）。验收套装 `2027:景星庆云` `selectedSuitProgress="0/18"`（模拟拥有集计算，非服务端背包）。

## 2. 故事套装列表与跨页跳转（M2.5 修复，附前后对比）

- **故事列表死标志修复**：
  - 修复前：点击故事直接 `openSuit(st.suits.get(0))` 进入首个套装详情，`storySuitListMode=true` 是死标志（用户无法看到该故事全部套装，旧报告第 27 行只能如实记为降级入口）。
  - 修复后：`showStorySuits` 只置 `storySuitListMode=true`、`selectedSuit=null`，绘制真实 `drawStorySuitList`（含“返回故事长卷”）。从列表点套装进详情后按 `suitBack` 回到故事列表（`suitBack` 文案动态变为“返回故事列表”），再返回回到长卷。
  - 实测（选套装最多的故事 `5:天下三分`）：`storySuitListShown=true`、`storySuitListCount=9`、`storySuitListCountMatches=true`、`storyDetailBackToListPass=true`、`storyListBackToCanvasPass=true`。
- **套装图标补齐**：旧版卡片写死 `80x80/<Resource>.png` 但多数未登记 `version.json`，卡上图标区域为空框。M2.5 从官方 CDN 带 Referer 补拉缺失文件（仅写不存在文件，不覆盖已有故事图标），79/80 落盘（如赤壁之战 `2033` 官方 `80x80` 实测 HTTP **404**，卡片自动回退首皮肤立绘并在图注/指标说明）。逐文件 CRC32/SHA-256 清单：`work/m2_data/suit_icons_extra_manifest.json`。截图 `04_collect_story_suit_list.png` 已目视确认 9 张官方书法图标全部显示。
- **皮肤格跳转精确参数（M2.5 修复）**：修复前 `if (id.startsWith("suitSkin:")) host.openM2("skin")` 只开列表；现改为 `host.openM2("skin", "item:" + itemId)`。大厅关闭前真实按钮 E2E：调 `onButton("suitSkin:67030100")` 后 `openedPage="skin"`、`selectedItemId=67030100`、`crossPageSkinJumpE2E.pass=true`。

## 3. 组合海报分层口径（按钮名与内容严格一致）

- 原版机制：`GeneralSkinGroupMaxWindow` 用 `group/<SuitID>/bg.jpg` + `<SkinID>_1.png`（`HasForever=true`）或 `_2.png` + `title.png`（`29,17`），按 `PosX/PosY` 原尺寸、`Zorder` 升序叠放，非普通立绘方格。
- 本地完整官方分层实况（M2.5 核查，不再只写 2027 一套）：
  - 完整具备 `bg.jpg + title.png + 每个摆位至少一张 _1/_2` 的套装共 **2 套**（`officialPosterReadySuitCount=2`）：**`2018 时欢岁好`（17/17 层，B2 从 `version.json` 正常拉取）** 与 **`2027 景星庆云`（18/18 层）**。
  - `2027` 的 38 个分层文件（15,623,514 B）未在 `version.json`，清单为 `work/m2_data/poster_group_extra_manifest.json`；另发现本地 `group/3007/` 只有 `bg.jpg`、缺 `title.png` 和全部 12 层。
  - M2.5 将 `hasOfficialGroupLayers` 收紧为“背景 + title + 全部摆位图层齐全”，绘制分支和按钮共用同一判断，因此 `3007` 等不完整目录不会误标官方海报。
- 按钮文案区分：完整预置套装显示 **“查看官方海报”**（`selectedSuitPosterButtonLabel="查看官方海报"`），未预置套装显示 **“立绘拼贴预览”**（`nonPresetPosterButtonLabel="立绘拼贴预览"`）并在卡片小字和图注明示边界。
- 验收绘制：`posterMode="official_group_layers"`、`posterPositionsDrawn="18 coords / 18 images loaded"`（18/18 图层），截图 `06_collect_poster.png` 为完整官方合成海报。

## 4. 奖励弹窗离线边界（红线保持）

- 展示本地模拟进度、`SkinSuitTaskID`、`DynamicSkinSuitTaskID`。可领取状态由服务端 `TaskManager.TaskItem.CanGetReward` 决定，离线**不伪造可领取/领取成功**，`rewardOfflineNoFakeClaim=true`。

## 5. 截图索引（相对 `docs/shots/m2/collect/`）

- `01_collect_treasure.png`：臻品页签；`02_collect_biography.png`：集传页签。
- `03_collect_story.png`：故事长卷 8 组 `StoryPos` 摆位（图标均加载）。
- `04_collect_story_suit_list.png`：**故事套装列表**（`天下三分` 9 套官方图标，替代旧版 `04_collect_story_first_suit.png`）。
- `05_collect_suit_detail.png`：套装 2027 详情；`06_collect_poster.png`：2027 官方分层海报（18/18）。
- `07_collect_reward_placeholder.png`：奖励离线占位弹窗；`hall_regression.png`：大厅回归截图。

## 6. 复现命令与关键断言

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 PATH=$JAVA_HOME/bin:$PATH GRADLE_USER_HOME=/root/.gradle-m1
cd /workspace/src && ./gradlew build --no-daemon && bash scripts/check_core_pure.sh
cd /workspace
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 \
  java -jar src/game/build/libs/game-0.1.0.jar --screen collect --auto /workspace/docs/shots/m2/collect
```

关键断言：`suitsTotal=80`、`stories=8`、`posRows=766`、`storySuitListCountMatches/storyDetailBackToListPass/storyListBackToCanvasPass=true`、`crossPageSkinJumpE2E.pass=true`、`officialPosterReadySuitCount=2`、`posterLoadedImages=18`、`hallRegressionPass=true`、`ok=true`。
