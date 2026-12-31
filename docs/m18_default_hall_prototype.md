# M18 默认大厅风格重做 · 1 套原创原型（只换默认，不动开源 UI）

> 日期：2026-12-31 ｜ 状态：原型已产出、真实 libGDX 1.14.2 渲染截图已验证；7 套配色变体与全部运营页待确认后再扩。

## 1. 结论摘要

- `default_theme = orig_guofeng`：原创国风「戈帷杀」默认大厅随本体 APK 内置，安装后即显示。
- **原有 88 仓开源 UI 全部 KEEP 原样保留、未删除未改名**；大厅内**双击**或点击底栏切换按钮可切回 7 套原有开源 UI 主题（`palm_hall`、`classic_table`、`hero_codex`、`online_table`、`tenyear_hall`、`multi_hall`、`spirit_hall`），实测切换无回归。
- 严格禁用范围：官方切图、官方版本样式（一将成名/手杀/OL/欢乐）、B 站定制扩展包、无逐文件许可证证据素材；唯一 REMOVE 为历史 `assets/web/` 15 件官方切图，已从大厅索引解绑、不随包分发。
- Java core 1066 class、四锚点（`sk_b1.json` / `sk_heads.tsv` / `skills.tsv` / `version.json`）、`b2Pack1TraceSha256`、1692 单测、受保护 `SettingsPage.java` 与 `data/hall_layout.json` 全部未改。
- 四重零残留扫描（官方 3,544 索引）：**0 命中 PASS**；`hall_orig/`、`licenses/hall/`、`src/android-build/natives/`、`src/android-build/fonts/` 单独扫描亦 0 命中。
- 云端 Release APK：`geweisha-android-v0.1.0.apk` · **293,778,110 B（293.78 MB）** · SHA256 `3a35f36ecab822b25e2fc3570a2751f88445e774361a31b840744c308aa25c9b`，固定公开自签证书 `43e82a3ac43e642b706025a203b24136537b611c43ba806827f15d56438c01d5`；内含 67 件 `assets/hall_orig/` 默认大厅资源、4 个 libGDX/freetype 原生库、全覆盖 OFL 中文字体与 88 仓署名。

## 2. 逐文件授权复检

| 类别 | 文件数 | 说明 |
|---|---:|---|
| `DEFAULT` | 65 | 13 张原创国风主视觉 PNG ＋ 48 件 GDevelop CC0-1.0 控件底座 ＋ 4 份 9-slice skin/atlas/json/manifest |
| `KEEP` | 699 | 627 件核心资源包内已核验开源 UI（GPL-3.0 / MIT）＋ 4 张 KEEP 大厅背景（GPL-3.0）＋ 原创项目主题注册/代码/令牌 |
| `REMOVE` | 15 | `assets/web/` 官方切图（四重扫描 14 路径＋1 SHA/CRC 命中，无逐文件再分发授权） |

逐文件清单（路径 / SHA256 / 来源仓 / 许可证 / 证据链接 / 结论）：`docs/hall_asset_license_audit.tsv`（779 行）。
解绑索引：`docs/m18_hall_removed_index.tsv`（15 行）。

## 3. 原创默认大厅规格

- **语义转视觉**：戈＝青铜长戈，帷＝朱砂帷幕与军帐，杀＝竹简牌局与暗红漆案；玄墨底 `#14100E`、朱砂红漆 `#8C2A22`、青铜鎏金 `#C8A45C`、玉青点缀 `#6E9B8E`。
- **生成来源**：Agnes 免费模型 `agnes-image-2.5-flash`（13 张原图，0 积分消耗；密钥仅走环境变量，提示词与响应不落盘），统一裁 16:9 / 1280×720 后输出 PNG（libGDX Pixmap 不支持 WebP，已实测修正）。
- **控件底座**：GDevelop「Jade Dynasty UI」CC0-1.0（80 件页面声明、逐件下载 48 件公开预览资产），按 CC0 底座取色与玉角贴片派生洁净无文字 9-slice `panel/button/chip` ＋ 无字圆徽；许可全文归档 `licenses/hall/CC0-1.0.txt`、`licenses/hall/GDEVELOP_JADE_DYNASTY_UI_LICENSE.md`。
- **字体**：Noto Sans CJK SC Regular（OFL-1.1）按大厅 242 汉字＋ASCII 子集化 `NotoSansCJKsc-M1.otf`（155 KB），许可全文 `licenses/hall/OFL-1.1-NotoCJK.txt`；0 官方字体。
- **16:9 横屏五分区**（逻辑 1600×900）：顶栏（标题/原创默认标识/元宝/公告/免费非商业）｜左主视觉＋原创主视觉轮播｜中 6 个主功能入口（开始对战、身份模式、2v2、排位赛、武将谱、将灵）｜右 4 个原创运营位（招募、活动签到、排行、祈福包裹）｜底栏（好友、设置、资源下载器、双击切回开源主题提示）。
- **技术口径**：libGDX 1.14.2 `Skin` + `TextureAtlas` 9-slice（RGBA8888）；逻辑 60Hz 固定步长 + 帧间姿态插值，原生横屏渲染，禁补帧/帧复制/MEMC。真机 120Hz 30 分钟验收仍标**未执行**。

## 4. 交付物

| 项 | 路径 |
|---|---|
| 原创默认大厅真实渲染截图（1600×900） | `docs/shots/m18/hall_orig_1600x900.png` |
| 切回原有开源 UI 主题真实渲染截图（1600×900，`palm_hall`） | `docs/shots/m18/hall_keep_theme_1600x900.png` |
| 授权审计表 | `docs/hall_asset_license_audit.tsv` |
| DEFAULT / KEEP / REMOVE 三类清单 | 审计表按结论列筛选；REMOVE 解绑索引 `docs/m18_hall_removed_index.tsv` |
| 逐素材来源/许可/作者/SHA256 | `src/android-build/hall_assets/hall_orig/art/assets_manifest.json`、`.../cc0/gdevelop_jade_dynasty_ui/manifest.json`、`.../skin/manifest.json` |
| 许可全文归档 | `licenses/hall/`（CC0-1.0、GDevelop 证据、Noto OFL-1.1、原创声明、上游 GPL/MIT） |
| 主题注册与默认切换 | `src/config/ui_styles.json`、`docs/public_ui_style_registry.json`、`src/config/ui_style.txt`、`src/game/src/main/java/com/sgsreplica/game/UiStyleSwitcher.java` |
| 大厅实现与截图工具 | `src/android/src/main/java/com/sgsreplica/game/AndroidHallGame.java`、`tools/M18HallShot.java` |

## 5. 边界与待确认

- 当前为**默认大厅 1 套原创原型**：运营页统一走同一套 skin/atlas 的占位展示，7 套原创配色变体与全部运营页按确认后再扩。
- 手机端核心资源已内置，完整对局逻辑 Android 适配中；官网下载区据实标注，不写「装完即可完整游玩基础对局」，不写「原生 120fps 已验证」，iOS IPA 未产出不挂直链。
- 方案原文提及的 63 仓缺独立许可全文与 Fish Audio `docs/audio/fish-drama3-v1/audit.json` 属于既有历史台账，本轮默认大厅原型未改动；`licenses/dc0dbb05647e2e31__gplv3.png` 已存在（3,471 B）。
