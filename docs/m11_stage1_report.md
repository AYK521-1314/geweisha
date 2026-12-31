# Stage 0 / M11-1 动态选将网格、立绘修复与主题组件底座报告（2026-12-29）

范围：整合指令 Stage 0（M11-1 组件底座 + P02 142 网格越界修复）与用户附图「部分武将只显姓氏大字」问题。规则引擎与任何 traceHash 零改动；未动 `SettingsPage.java`、四锚点、`M2TextureCache` 与旧 `uiThemePack()` 断言。模型档位沙盒不可读未切换，按 Kimi-K3.2-Flash 0.10x 记录。

## 1. 103 条公告基准复核
- 21:35 直拉 `https://yjcmgg.sanguosha.com/api/list` 仍 **103 条**，SHA-256 `e209d11cb2582129d5ab6d175eb2284d585e0f42078cb5851fa91ddc87030894` 与 20:30 归档逐字节一致；凭据 `docs/realtime_6_5_1/announcements/recheck_20261229_2135.json`。6.5.2 仍预告 12-30 04:00–09:00 维护，6.5.1 仍现行；14 项运营/UI 新功能只披露不实现。
- 整合指令中 `b2Pack1TraceSha256` 写作 `9562c37c...566c1` 与实测基线不符，判定笔误；实测恒值 `056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`（双跑一致）。

## 2. 选将网格与立绘问题根因及修复
- **越界根因**：旧 `sx=80, cw=84, gx=6, 16 列` 左沿 x=80 在金框 x=90 外，右沿 1514 越过 x=1510 外框线。
- **修复**：`MatchSetupView` 内框固定 `[110,1490]`（左右各留 20px），`computeGridLayout(poolSize,page)` 按可用宽 1380/高 534 动态求列数、列宽、行高并居中，142 将为 13 列×11 行、`cw≈100.62`、`ch≈44.91`，实测 `x=110.00, right=1490.00`；最大底沿 ≤658，按钮区 y=680 无遮挡。>352 格（如 676/788 cid）自动分页并显示翻页按钮。仅视图布局与点击分页，无规则语义改动。
- **姓氏大字根因**：142 池中原已落地头像仅 **69** 人，其余 **73** 人缺本地 `assets_m2` 文件（`MatchAssets` 回退链全部未命中后画首字色块），属素材未落地而非规则缺失。
- **按需补拉**：仅对缺图将按 `general_ui.tsv` 资源号拉 `version.json` 中 `head` 子集 73 张 PNG，全部 PNG 魔数正确且整型 CRC32 与 `version.json` 一致（兼容上游不补前导零），仍缺失 **0**；台账 `docs/stage0_portrait_backfill.json` 含来源/作者/许可/SHA256。`assets_m2` 不入交接 zip，公开线 0 素材。
- **LRU 隐患规避**：受保护 `M2TextureCache` 上限 80 且淘汰即 `dispose()`，同屏 >80 立绘会逐帧淘汰重建；在 `MatchSetupView` 内部用自持纹理表（带 `disposeOwnedPortraits()`）直读已落地 PNG，不改 `M2TextureCache` SHA。

## 3. M11-1 组件底座（纳入 M6 UiThemePack）
- 核心参数类 `core/extpack/M11UiTheme.java`（纯 Java、无 LibGDX）：14 色 Token、间距/圆角/描边 7 项、字阶 4 项、动效 4 项；3 态九宫格（四角保护边 inset=10）；24 枚归一化矢量图标；标准/房主 2 款头像框；红点/计数（99+）角标；online/busy/away/offline/connecting 5 态呼吸状态灯。
- 渲染类 `game/M11ThemeWidgets.java`：纯 Batch 自绘九宫格、图标、头像框、角标与状态灯，并提供 `renderShowcase`。
- 包清单：`m11-ui-theme-base`（层 `ExtPackLayer.UiThemePack`、`themeId=m11-sanguo-gold-v1`），文件 `data/ui_theme/m11_tokens.json`（大小与 SHA256 由 `M11UiTheme.manifest` 按实际文件读取）及 CC0-1.0 自绘台账，`publicLine.officialAssets=false`，可整包替换。旧 `BuiltinExtPacks.uiThemePack()` 保持 `fuqinyizhou-hall-default` 不变。
- 缺字治理：`MatchFontSet` 为受保护固定子集（2662 字），文案经脚本预检只使用子集内汉字，截图无空白缺字。

## 4. 截图与验收证据
- 修复后选将图：`docs/shots/b2_pack2/match_grid_142_pool_fixed.png` — 目视 142/142 真实头像、无首字色块，左右边沿与金框线留明显间距，无文字压线/重叠。
- M11-1 组件图：`docs/shots/m11/m11_1_components.png` — 目视按钮 4 态、2 款头像框、3 种角标、24 枚图标与 5 态灯排布无重叠。
- 动态布局程序断言（`layout_check.json`）：40/142/182/300/676/788 全满足 `x≥110, right≤1490`、单元格不越界、底沿 ≤665 且分页覆盖数恰等于 n；788 为 32 列、每页 352、共 3 页。
- 构建测试：`./gradlew build test :m10:fatJar` BUILD SUCCESSFUL，全模块 **1097** 测试（1083+14 `M11UiThemeTest`）0 失败/错误/跳过；旧 79 个测试源文件 SHA 零改动。P3C `--strict` 新增/修改文件 0 强制/推荐。`check_core_pure.sh` PASS（555 class）。
- 回归：大厅 6/6 MAD=0.0，`src/config` 字节级还原；M10/M8/M7/B20/B2P1（双跑）trace 恒等，M2 settings/activity/lottery/ops 全 `ok=true`；M3-3（`seed=20261240 --generals 16`）第 26 轮反贼胜 `ok=true`；各页 avgFps 65.19–81.99（≥55）。
- 白名单外 SHA 与四锚点：MatchSetupView 新 SHA `72d75e6b…5eb74` 已登 `PROGRESS.md` §6；其余不符项仍原 7 个授权文件。
