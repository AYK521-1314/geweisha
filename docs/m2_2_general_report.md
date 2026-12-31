# M2-2 图鉴页验收报告（M2.5 更新版）

- 实现类：`src/game/src/main/java/com/sgsreplica/game/GeneralPage.java`；共享贴图缓存 `M2TextureCache`（LRU 上限 80）。
- 入口：大厅按 `F2` 或启动参数 `--screen general`；`ESC` 在详情子页/弹层逐级返回，顶层关闭回大厅。
- 自动验收结果（`docs/shots/m2/general/m2_result.json`）：`ok=true`、`hallRegressionPass=true`，业务截图 5 张。
- 数据源：`GeneralConf`（2,749 行）、`Character`（连接率 2,749/2,749）、`GeneralLampConf`（一级灯 11、二级灯 92），辅助 UI 表 `work/m2_data/general_ui.tsv`、`lamp_ui.tsv`、`lamp_l1_ui.tsv`。

## 1. 列表、灯分组与筛选规则

1. 左侧一级灯：全部武将（`l1Filter=0`）、推荐武将（`-1`）及 11 个一级灯；顶部模式：排位（1）、身份（2）、国战（3）。
2. 拥有态（全部/未拥有/已拥有）、新获得、排除突破、性别筛选均基于本地可复现模拟集；去重口径为过滤后按 `BaseGeneralID || id` 首现去重（`dedupUniquePass=true`）。
3. 三模式去重计数实测：**`[766, 766, 103]`**（排位 766、身份 766、国战 103）。`2,749`、`566`、`105` 的关系已在 **`docs/m2_general_count_rules.md`** 用脚本矩阵写死说明：`566` 非固定常量；`105` 在本地表（`GGMTCountry` 原始行仅 103 且全非突破）任何上架/JIE 组合下都算不出，代码不硬编码凑数。
4. 模拟已拥有筛选命中 `336` 项（`ownedFilterRulePass=true`）；`刘备` 搜索命中 `4` 项（`searchLiuBeiHits=4`）。
5. 列表按二级灯分组绘制并可视区裁剪；右侧灯定位前 14 个二级灯、名称超 5 字截断，点击跳分组偏移。

## 2. 头像回退与 M2.5 前后对比

- **修复前**：`drawCard` 只查 `head/<Resource>.png`，且 `firstPageHeadLoaded` 统计的是 `filtered` 前 16（非屏幕实际分组排序后的前 16），未命中显示单字占位；首页显示 `15/16`。
- **修复后**：`refresh()` 同步生成与绘制顺序一致的 `displayedOrder`；卡片图片按 **`head → seat/static → window → big/static`** 回退。
  - `firstDisplayedHeadExact="15/16"`（兼容旧字段 `firstPageHeadLoaded="15/16"`）：严格 `head/` 未命中项如实记录为 `firstDisplayedMissingHeadResources=["100701:黄月英"]`。`res/assets/runtime/general/head/100701.png` **不在 `version.json`**（上游 head 前缀共 880 张），非本地漏下 B3。
  - `firstDisplayedCardImageResolved="16/16"`：回退后屏幕前 16 张卡全部有真实立绘。截图 `01_general_list_mode1.png` 黄月英卡已目视确认显示真实头像，不再是单字底框。

## 3. 详情三子页、经典/突破切换与跨页跳转 E2E

- 三子页：技能说明（`skillTextLength=88`）、武将生平（`storyTextLength=336`）、配音语音（候选 24、前 8 本地存在 8/8）。无头静音，按钮文案已由“试听/播放中”改为“路径核验/已核验”。
- 详情立绘回退链代码顺序（修正此前报告文字写反的问题）：**`big/static → window → seat/static → head`**。刘备 `big/static/100101.png` 不在 `version.json`（`detailBigStaticExactHit=false`），正常回退解析到 `res/assets/runtime/general/seat/static/100101.png` 且文件存在（`detailPortraitFileExists=true`）。
- **经典/突破切换（新增实测）**：`detailSwitchJie` 优先切到对方形态（经典找 JIE、突破找非 JIE）。刘备实测 `beforeId=1 → switchedId=60 (JIE) → restoredId=1`，`detailSwitchJieTest.pass=true`。
- **跳转皮肤页（M2.5 修复）**：旧代码 `host.openM2("skin")` 只开列表不传武将；现改为 `host.openM2("skin", "gen:" + selected.id)`，`SkinPage.applyOpenArg` 精确选中该武将皮肤。
  - 大厅关闭前执行真实按钮 E2E（`HallGame.runCrossJumpChecks`）：对刘备（`gid=1`）调 `onButton("toSkin")`，实测 `openedItemId=10010100`、`openedItemBelongsToGeneral=true`、`pass=true`（`generalToSkinJumpE2E`）。
  - 命令行参数 `--screen skin --m2-arg gen:1` 独立实测 `initialOpenArgResolution.resolvedItemId=10010100`、`openArgResolutionPass=true`。

## 4. 与原版/服务端差异及离线边界

- 拥有态、新获得标记为本地模拟集，不接 `CMSG` 背包/武将列表协议；上架时间与模式枚举按本地离线表口径（详见 `docs/m2_general_count_rules.md` 上架变体表）。
- 拥有/新获得/搜索等额外筛选条件若叠加会改变数量，属正常筛选而非去重异常；大厅像素基线不受覆盖层影响。

## 5. 截图索引（相对 `docs/shots/m2/general/`）

- `01_general_list_mode1.png`：排位模式灯分组列表（黄月英回退立绘可见、右侧灯定位栏）。
- `02_general_search_liubei.png`：搜索“刘备”结果。
- `03_general_detail_skill.png`：武将详情 - 技能说明子页。
- `04_general_detail_story.png`：武将详情 - 武将生平子页。
- `05_general_detail_voice.png`：武将详情 - 配音语音路径与本地存在核验。
- `hall_regression.png`：关闭覆盖层后大厅交互回归截图。

## 6. 复现命令与断言

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 PATH=$JAVA_HOME/bin:$PATH GRADLE_USER_HOME=/root/.gradle-m1
cd /workspace/src && ./gradlew build --no-daemon && bash scripts/check_core_pure.sh
cd /workspace
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 \
  java -jar src/game/build/libs/game-0.1.0.jar --screen general --auto /workspace/docs/shots/m2/general
# 参数定位专项
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 \
  java -jar src/game/build/libs/game-0.1.0.jar --screen skin --m2-arg gen:1 --auto /tmp/m25_arg_gen
```

关键断言：`rawGeneralCount=2749`、`lampL1Count=11`、`lampL2Count=92`、`modeFilteredDedupCounts=[766,766,103]`、`firstDisplayedCardImageResolved="16/16"`、`detailSwitchJieTest.pass=true`、`generalToSkinJumpE2E.pass=true`、`ownedFilterRulePass=true`、`hallRegressionPass=true`、`ok=true`。
