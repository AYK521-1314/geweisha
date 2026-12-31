# M2.5 修复清单（R1 未全过 / 未验证 / 降级 / 存疑项汇总）

> 状态提示：本文件保留 R1 阶段原始问题与证据快照（含修复前数值）；各项最终“复现→修→再验证”结果与前后对比见 `docs/m25_fix_report.md`。

四份 M2 报告未写“无阻塞问题”四字，但均记录了 `ok=true`、`hallRegressionPass=true`，这与资源校验未全过、部分分支降级或未验证并存，原因是 **`ok=true` 只代表该页自动断言（本地模拟交互、截图生成、大厅覆盖层关闭回归）通过**，并不代表 B1–B5 全量资源 CRC 校验通过或每条交互分支都已覆盖。本清单只列未过/未验证/降级/存疑项，已通过项不重复列入；设置页仅有“离线不发服务端协议、无头静音、Xvfb 物理刷新率不可测、字体非原版”四项**设计/环境边界**（非缺陷，见文末边界说明）。

## P0（阻断资源验收真实性或核心切换逻辑正确性）

### F-P0-01 `--verify-only` 退出码 2：`head/544303.png` 上游清单哈希过期
- **问题**：B1–B5 冻结清单 31,055 文件中，`res/assets/runtime/general/head/544303.png` 永远无法按 `version.json` 哈希下载落盘，`--verify-only` 返回 `PASS=false`、退出码 2。
- **证据**：`work/m2_data/m2_download_report.json` 为 `total_manifest_files=31055, actual_files=31054, missing_count=1`（B3 子集 5962/5963）；`data/version.json`（与 `work/m0/version.json` 字节相同）期望 CRC `5be092d7`，但官方 CDN（带 Referer，含/不含 `?v=5be092d7`、http/https 均同）固定返回 HTTP 200、25,016 B、CRC32 `783c922e`、SHA-256 `88e6d83bec68d03fa02917aefff27ccb52a4697f4214483013b2ec2ed657a97e` 的 100×100 RGB 徐氏头像（与 `seat/static/544303.png` 同角色）。原 `/tmp/m2_fetch_assets.py` 还有 `--dry-run` 也覆写冻结清单、`docs/m2_data_needs.md:557,563` 写反 `zlib.crc32(chunk, h)` 两处脚本缺陷。
- **修复方案**：不修改 `data/version.json`，不谎报哈希。落持久工具 `tools/fetch_m2_assets.py`：修正 `file_crc32` 与 `--dry-run` 只读；引入显式 `work/m2_data/upstream_hash_overrides.json`（沿用项目 `hash_source` 钉死先例，`hash_source=pinned_official_cdn_overrides_stale_version_json`），把经实测核验的官方当前字节放入 `assets_m2`；默认 `--verify-only` 按覆盖清单校验，并在 JSON 报告中并列输出 `hash_source` 分布与严格未覆盖结果，另提供 `--strict-version-json` 纯清单口径；修文档两行脚本。
- **验收方式**：下载后本地 `head/544303.png` 为 25,016 B 且 SHA-256 精确匹配；默认 `--verify-only` 得 `PASS=true`、`missing_count=0`、`crc_failed_count=0`、退出码 0；`--strict-version-json` 如实退出 2 且仅报 `5be092d7 vs 783c922e` 一条不匹配；`--dry-run` 前后冻结 TSV SHA-256 不变。

### F-P0-02 皮肤配音切换逻辑错误且旧验收指标不能证明切换
- **问题**：① `SkinPage.voiceOptions` 按 `(SkillID, Slot, DialogText)` 分组，把同一 `SkinID` 下不同 `ConfID`/不同音效源的行错误合并（如 `100301` 把 `ZhangFei_PaoXiao_01` 与 `spell34_1` 合并），经典模式再取 `sounds[1]`，等于偷换成另一条无关语音；② 旧测试只断言 `voiceVerifyCount=2`（两次路径存在计数），未断言按钮单次翻转、设置回读或候选路径真实变化；③ 原代码漏填 `v.skillPath`（界面显示 `…/sound.mp3`），读取异常被 `catch (Exception ignored)` 吞掉。
- **证据**：`work/m2_data/skin_voice_index.tsv` 实测同皮肤 `(SkillID, Slot, DialogText)` 出现多音效的组有 **836** 个；而原版 `main.pretty.js:123507-123510` `GetSoundName` 是 `t.length >= 2 ? t[1] : t[0]`，当前两份语音表中所有非空 `Effect` 数组**长度恒为 1（长度≥2 共 0 个）**，故当前数据版本里皮肤对话 MP3 在 `DSTClassical`/`DSTProfession` 下本就相同。原版 `dubbingStyleType` 真正改变声音的位置是 `main.pretty.js:49421/54541`（卡牌 `_classic` 后缀）与 `GameSoundConfiger.GetSoundRes`（`main.pretty.js:409655`，`app.config.sgs_game_sound.json` 的 `CanonSound` vs `HighQualitySound`，路径前缀见 `main.pretty.js:98119`）。`app.config.sgs_game_sound.json` 共 32 行、19 行 `CanonSound != HighQualitySound`。
- **修复方案**：`voiceOptions` 改为按 `(source_table, ConfID, Slot)` 分组并保留数组顺序，严格按 `GetSoundName` 公式取值，补 `skillPath`、异常改打印日志；新增基于 `GameSoundConfiger.GetSoundRes` 的真实风格切换测试：点击一次 `style` 按钮验证 `dubbingStyle` 翻转与 `M2Settings` 重读一致，选一条两个 MP3 均本地存在的装备音效对（如 `SpellID=16, EventID=2`：经典 `voice/spell/spell16.mp3` vs 高品质 `voice/spell/armor_baguazhen.mp3`，从官方 CDN 拉取并校验 `version.json` CRC `cee44a46`/`766eecb9`），核验两条路径不同且文件存在，最后恢复基线 `dubbingStyle=0`。
- **验收方式**：`m2_result.json` 中 `dubbingStyleButtonSingleToggle=true`、`styleRereadVerified=true`、`gameSoundStylePathChanged=true`、`gameSoundBothLocalExist=true`、`styleRestoredToBaseline="0"`，皮肤语音组不再跨 `ConfID` 合并，`ok=true`。

## P1（已承诺的跨页/列表功能失效、未实测降级路径、镜像口径差异）

### F-P1-01 图鉴“预览该将皮肤”与收藏册皮肤格跳转丢失目标上下文
- **问题**：图鉴详情点“预览该将皮肤”和收藏册点皮肤格都调用 `host.openM2("skin")`，只打开皮肤列表，未定位到对应武将或指定皮肤。
- **证据**：`GeneralPage.java` 原 `if ("toSkin".equals(id)) { host.openM2("skin"); return; }`；`CollectPage.java:318` `if (id.startsWith("suitSkin:")) { host.openM2("skin"); }`（界面文案却写“点击皮肤格可跳转皮肤详情预览”）。
- **修复方案**：用已铺好的 `openM2(page, arg)`/`consumeOpenArg()`：图鉴传 `"gen:" + selected.id`，收藏册传 `"item:" + itemId`；`SkinPage.applyOpenArg` 支持 `item:`/`gen:` 精确打开详情；`HallGame.runCrossJumpChecks` 在真实按钮回调后断言目标页与选中项。
- **验收方式**：`general/m2_result.json` 的 `generalToSkinJumpE2E.pass=true`（`gid=1`、打开的 `itemId>0` 且 `selectedHasGeneral(1)=true`）；`collect/m2_result.json` 的 `crossPageSkinJumpE2E.pass=true`（点击前后 `itemId` 精确相等）；另跑 `--m2-arg` / `--skin-item` 命令行验证。

### F-P1-02 收藏册故事点击未展示“该故事全部套装”，`storySuitListMode` 为死标志
- **问题**：点击故事长卷节点直接进首个套装详情，`storySuitListMode=true` 后从未绘制列表，用户看不到该故事包含哪几套。
- **证据**：`CollectPage.showStorySuits` 末尾调 `openSuit(st.suits.get(0))`（把 `selectedSuit` 置非空，而 `drawPage` 优先画 `selectedSuit` 详情，永不进 `storySuitListMode` 分支）；`m2_3_collect_report.md` 第 27 行如实记为“进入其首个套装详情”。
- **修复方案**：`showStorySuits` 只进入 `storySuitListMode`（不置 `selectedSuit`），新增 `drawStorySuitList` 展示该故事全部套装卡与“返回故事长卷”；从该列表进套装详情后按“返回”回到故事套装列表而非丢状态；自动验收 `ticks==22` 进故事列表、`ticks==25` 截新图 `04_collect_story_suit_list.png`，并断言列表可见套装数等于该故事套装数。
- **验收方式**：`storySuitListShown=true`、`storySuitListCountMatches=true`、`storyListBackToCanvasPass=true`，截图 `04_collect_story_suit_list.png` 目视无重叠、无乱码。

### F-P1-03 纯 `.sk`（无 `.skel`）目录的静态降级路径未实测
- **问题**：皮肤页报告只证明了 `832402`（`.skel`）实播和一般性降级代码存在，未自动实测纯 `.sk` 目录走静态立绘降级且不黑屏、不错误调用 Spine loader。
- **证据**：`SkinPage.ensureSpineReady` 在找不到 `.skel` 时设 `spineError="目录无 .skel（纯 .sk 目录）"` 返回 false，但旧 `tickAuto` 从未切到纯 `.sk` 目录触发该分支。
- **修复方案**：在 `tickAuto` 末尾扫描 `assets_m2/.../big/dynamic/` 找一个 `skCount>0 && skelCount==0` 的真实目录（如已确认的 `700201/`），`openSkin` 后切 `useDynamic=true` 调 `ensureSpineReady()`，断言返回 false 且静态立绘 `bestStaticImage` 存在；完成后恢复原选中项再返回结果。
- **验收方式**：`pureSkFallbackTest` 中 `skOnlyDir`、`skCount`、`spineReadyExpectedFalse=true`、`staticFallbackExists=true`、`pass=true` 且并入 `ok`。

### F-P1-04 图鉴卡片头像 `15/16` 未命中、详情经典/突破切换未测、立绘口径混写
- **问题**：① 首页卡片 `firstPageHeadLoaded=15/16` 统计的是 `filtered` 前 16 而非屏幕实际渲染顺序，未命中者显示单字底框；② `detailSwitchJie` 按钮存在但自动测试未点击验证；③ 报告把详情回退链写成“未命中回退 `seat/static` → `window`”，与代码 `big → win → seat → head` 顺序相反。
- **证据**：`GeneralPage.drawCard` 只查 `head/<res>.png`；未命中项为黄月英 `res=100701`，`res/assets/runtime/general/head/100701.png` **不在 `version.json`**（上游 head 前缀共 880 张，非本地漏下 B3）；刘备 `id=1 (BaseGeneralID=0)` 与突破 `id=60 (BaseGeneralID=1, JIE)` 可互切；`big/static/100101.png` 不在 `version.json`，刘备详情实际回退 `seat/static/100101.png` 是正常回退而非缺资源。
- **修复方案**：`refresh()` 同步生成 `displayedOrder`（与分组行绘制顺序完全一致），卡片头像按 `head → seat/static → window → big/static` 回退并记录 `cardFallback` 指标，指标拆成 `firstDisplayedHeadExact="15/16"` 与 `firstDisplayedCardImageResolved="16/16"`；`ticks==36` 对刘备执行 `detailSwitchJie` 验证切到 JIE 变体再切回；更正报告回退链顺序。
- **验收方式**：`firstDisplayedCardImageResolved` 为 16/16，`detailSwitchJieTest` 的 `switchedToJie=true`、`restoredClassic=true`，跨页 E2E 与既有筛选断言全部通过。

### F-P1-05 官方镜像 `31,058` vs 冻结清单 `31,055` vs 本地 `31,092` 与外部 `21,104` 口径核对
- **问题**：需判定 `31,058` 与 `21,104` 差额是白名单过滤正常差还是真漏文件，并把未确认差异与真漏项分开。
- **证据**：线上实时 `version.json` 47,515 条 vs 本地冻结 `version.json` 47,512 条，净增恰为 3 个 B4 文件：`general/big/dynamic/6256103/jineng.atlas`（CRC `303c6a50`）、`jineng.skel`（`8c092613`）、`jineng.png`（`85535988`）。用原脚本 `build_manifest()` 对线上 `version.json` 重算实测得 31,058 行（in-version union 31,057 + 1 钉死图集），抛 `AssertionError: total manifest drift: 31058 != 31055`。本地 `assets_m2` 现有 31,092 文件 = 冻结清单已落盘 31,054 + `group/2027/` 海报额外 38 个。`version.json` 全集（47,512）与 B1–B5 的 16,457 差额来自 `default.res.json` 资源组与 B2–B5 前缀白名单过滤。`21,104` 在本地目录、清单、`version.json` 扩展子集及 `main.pretty.js` 静态路径中均无自然对应。
- **修复方案**：`tools/fetch_m2_assets.py` 增加 `--version-json <路径>` 与 `--allow-manifest-count-drift`（或显式线上口径参数），使线上口径能正常生成并校验 31,058 清单而不被硬编码 31,055 断言误杀；用 Referer 下载 3 个漂移 B4 文件（注意放在 `assets_m2` 属于额外增量文件，不改变冻结清单行数，也不污染冻结校验）并记录 SHA-256/CRC32；冻结 `--verify-only` 仍核对 31,055 行。差异分类写入报告：白名单过滤差=可接受；3 个 B4 漂移=版本增量可补且已补；`head/544303.png`=必须补且需钉死上游新哈希；`21,104`=外部未确认数字，不据此宣称漏 9,954 文件。
- **验收方式**：冻结默认 `--verify-only` `PASS=true`（31,055/31,055）；线上口径 `--version-json /tmp/live_version.json` 校验 31,058/31,058 `PASS=true`（不覆写冻结清单）；3 个漂移文件 CRC32 实测与线上 `version.json` 一致。

### F-P1-06 收藏册非 2027 套装“查看海报”按钮文案与立绘回退不符
- **问题**：除 `2027` 外其它 `Filled` 套装未预置 `group/<SuitID>/` 官方分层，点“查看海报”进入立绘拼贴回退。
- **证据**：`assets_m2/res/assets/runtime/window/skinCollect/group/` 仅预置 `2027`；`CollectPage.drawPoster` 在非 `2027` 时 `lastPosterMode="fallback_portrait_mosaic"`，按钮标签仍统一写“查看海报”。
- **修复方案**：按钮按该套装是否预置 `group/<id>/bg.jpg` 动态显示“查看官方海报”或“立绘拼贴预览”，卡片小字同步区分，回退图注保留“非官方分层”说明；不强行拉取全量 70 套海报分层（离线预置范围如实声明）。
- **验收方式**：`selectedSuitPosterButtonLabel` 记录为“查看官方海报”，非预置套装按钮文本指标为“立绘拼贴预览”，`m2_3_collect_report.md` 明示范围。

## P2（界面乱码/截断、文案误导、外部未复现锚点）

### F-P2-01 皮肤/图鉴页按钮缺字形、路径截断与无声“试听”误导文案
- **问题**：皮肤动作按钮首项前缀 `▶` 不在 `M2Fonts` 字符集（渲染成方框豆腐块）；`↔`、`「」` 未确认在字集；语音按钮写“试听/播放中”但无头环境只核验文件存在；语音路径行用 `[缺]` 且鉴赏语音完整长路径加 `[true]` 在右栏溢出截断。
- **证据**：`SkinPage.java:321,345,360,367,369,372,378`；`GeneralPage.java:326` 的“试听 ▶ / 播放中 ■”；`M2Fonts.java:23-25` 字符集仅 ASCII + 指定中文 + 5 个数据文件，不含 `▶`。
- **修复方案**：去掉 `▶`/`■`/`↔`（改用 ASCII 如 `*` 选中态、`<->`），按钮文案改为“路径核验/已核验”，鉴赏语音缩为 `…/voice/<skinId>.mp3 [OK]`，波形旁明示“仅本地文件存在性核验（无声输出）”；`M2Fonts` 硬编码串补齐新增文案字符及 `「」【】` 等标点。
- **验收方式**：重跑截图 `03/04/05` 与图鉴 `05` 目视无豆腐块、无右缘截断、无误导性发声文案。

### F-P2-02 外部数字/哈希锚点 `21,104`、`7a5c08c0`、`105` 来源未确认（只给结论，不虚标“已解决”）
- **问题**：任务提到的 `21,104`（保留文件数）、`7a5c08c0`（存档/缓存源 CRC 不一致）、图鉴去重第三值 `105` 需判定是否真问题。
- **证据**：① `21,104` 本地无对应清单或过滤规则（见 F-P1-05）；② 流式扫描 `assets_m2` 与 `assets` 共 **32,520** 个文件逐个算 CRC32（耗时 186.2 s），CRC 等于 `7a5c08c0` 的命中 **0** 个，`code/data/work/docs` 与 `version.json`/`main.pretty.js` 文本中也 0 命中；③ 本地 `general_catalog.tsv` 严格原版规则去重恒为 `[766,766,103]`（`GGMTCountry` 原始行就是 **103** 行且全非突破），任何上架时间/`excludeJie` 开关组合都算不出 `105`（`SellTimeStartStr` 空或 ≤2026-12-28 时为 `[750,750,103]`，无 `SellTimeStartStr` 时 `[552,552,103]`）；`566` 按 `m2_spec.md:45-71` 本就结论为“未确认为 566、非固定常量”。
- **修复方案**：不硬编码凑 `105` 或 `566`；新建 `docs/m2_general_count_rules.md` 写清 2,749 原始行、各过滤变体表、`105` 只能来自不同版本 `GeneralConf` 或转抄、`566` 非固定常量；在 `PROGRESS.md`/`START_HERE.md` 链接。`21,104` 与 `7a5c08c0` 标记为“外部来源未确认、本机未复现，非本地现存缺陷，不写成已修复”。
- **验收方式**：口径文档落盘且数值可由脚本复算；报告中不把它们标为“已修复”。

## 设计/环境边界（非缺陷，仅记录不列为修复项）
- 设置页离线不写服务端设置协议、无头 `disableAudio(true)` 不出声、`display` 帧率档在固定刷新率 Xvfb 下只能验证配置切换与持久化、M2 字体用 Noto Sans CJK SC 子集而非原版手写体。
- 收藏册 `0/18` 进度与“模拟拥有/未拥有”来自确定性本地模拟拥有集；`CanGetReward` 依赖服务端，保持占位不伪造。
- 收藏册仅预置 `2027` 官方海报分层（38 个文件有独立 SHA-256 清单），其它套装保留立绘拼贴并明示边界。
