# M6 四层扩展包架构设计大纲（只读设计，本轮严禁编码）
> 边界：四锚点（`sk_b1.json`/`sk_heads.tsv`/`skills.tsv`/`version.json`）不动；606 测试与 86/74/58/42 池 5 种子 traceHash 不变；所有包离线可校验、按角色回退。

## 1. 四层独立包与清单字段（统一 `manifest.json`）
| 层 | 职责 | 层特有字段 |
| --- | --- | --- |
| RulePack | 武将/SpellId/牌堆/规则实现，按 datapack `exType` 原值对齐 | `ruleApi`、`gameVersion`、`dependsOn` |
| PortraitPack | 静态立绘/头像/皮肤图 | `cidList`、`portraitPath`、`imageFormat` |
| AnimPack | 动态骨骼/特效/挂点动画 | `animFormat`、`spineVersion`、`skeletonRoot`、`attachPoints` |
| UiThemePack | 大厅/选将/皮肤页主题、图集与字体 | `themeId`、`atlasList`、`fontSet` |
- 公共必填：`id`、`version`(semver)、`dependencies`(`[{id,versionRange}]`)、`files`(`[{path,size,sha256}]`)、`assetsLedger`(`[{assetId,source,author,license,licenseUrl,attribution}]`)、`minClientVersion`、`enabledByDefault`；逐文件 SHA256 校验，清单锁入 `extpack.lock`。

## 2. 设置页「扩展包管理」（`SettingsPage` 新增 tab）
- 开关：按包粒度 enable/disable，依赖不满足自动禁用并提示缺失包；禁改已验收 RulePack 默认启用态。
- 排序：依赖拓扑排序 + 用户优先级（RulePack 先于资源层，同层顺序确定），落 `M2Settings` 的 `extpack.*` 键。
- SHA 校验：加载前逐文件比对 `sha256`，失配则拒绝整包并记 `sha256_mismatch`，不静默重算锁文件。
- 加载失败回退：关闭该包 → 回退内置默认资源 → 写 `extpack_error.log` → 不阻塞大厅与对局启动。

## 3. 角色粒度资产回退与 AnimPack 挂点缩放适配
- 解析链：`cid → AnimPack(启用且 SHA 通过) → 同角色 PortraitPack → 通用待机(HallScene/SkinPage 内置) → 占位`；单层失败仅降级该角色，不影响全局。
- `animFormat`: `laya_sk` | `spine_skel_atlas`；`spineVersion` 与现有 Spine `.skel/.atlas` + Laya `.sk` 双骨骼系统对齐，复用 `SkAnimator`/`StartBtnSkActor`/`SkinCardRenderer` 双通道，不引入第三种格式。
- `skeletonRoot` 为包内骨骼入口；`attachPoints`: `{name,bone,offsetX,offsetY,scale,rotation}`；挂点缩放按目标立绘/皮肤框与 `skeletonRoot` 基准尺寸等比缩放并锚点对齐，沿用 `data/sk_b1.json`（bones=16/slots=10/displays=120）锚点口径与 `SF_fuqin_kaishi` CRC32 校验模式。

## 4. 下一轮文件清单（供付费档照做，本轮不创建/不修改代码）
- 新增 `src/core/src/main/java/com/sgsreplica/core/extpack/`：`ExtPackManifest`、`ExtPackValidator`、`ExtPackResolver`、`ExtPackFallback`；新增 `docs/extpack_ledger_template.tsv` 台账模板。
- 新增单测 `src/core/src/test/java/com/sgsreplica/core/extpack/`：`ManifestSchemaTest`、`Sha256IntegrityTest`、`DependencyTopoSortTest`、`PerCharacterFallbackTest`、`AnimPackAttachScaleTest`；`src/game/src/test/` 增 `SettingsPageExtPackTest`、`ExtPackFailureFallbackTest`。
- 修改 `SettingsPage.java`、`M2Settings.java`、`M2Page.java`、`DesktopLauncher.java`、`MatchDesktopLauncher.java`、`SkAnimator.java`、`StartBtnSkActor.java`、`SkinCardRenderer.java`、`HallScene.java`、`SkinPage.java`、`MatchAssets.java`。
- 验收线：606 基线不降、core 纯净 PASS、大厅 6/6 MAD=0.0、`--screen sk` 首帧 <1000ms、5 池 traceHash 5/5 不变。
