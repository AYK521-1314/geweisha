# M2.5 修复轮总结报告（≤120 行）

## 1. 范围与“通过 / 未过”并存说明
- 范围严格限定在 M2 未全过/未验证/降级/存疑项；**未进入 M3/PVE**。R1 完整清单见 `docs/m2_fix_list.md`。
- 四份 M2 报告未写“无阻塞问题”字样，但均写 `ok=true`，与资源/降级未过项并存：原因是 **`ok=true` 只证明页面自身的自动断言与大厅覆盖层回归通过**，不代表外部 B1–B5 全量资源 CRC 通过，也不代表跨页参数、故事二级列表、纯 `.sk` 降级、配音风格候选变化等分支已被测到。
- 技能匹配：按用户要求使用 `@find-skill` 扫本地 52 个已装技能，Top 匹配为 `version-control`、`ai-code-review`（1.3.0）、`agentic-git-practices` 等；实际选用 `ai-code-review` 约束代码审查（只报可证实缺陷、资源关闭与异常不静默吞、跨页宿主生命周期清理），并用 `version-control` 意识保护锚点文件哈希（本沙盒非 git 仓库，无提交动作）。

## 2. R2 逐项修复（复现 → 修 → 再验证，附前后对比）

### P0-01 `--verify-only` 退出码 2（已修到实测 PASS、rc=0）
- **复现（前）**：`m2_download_report.json` 为 `total=31,055, actual=31,054, missing=1`，`--verify-only` 退出码 **2**。唯一缺口 `head/544303.png`：本地/线上 `version.json` 期望 CRC `5be092d7`，官方 CDN（带 Referer，`?v=`/http/https 变体均同）固定返回 HTTP 200、25,016 B、CRC **`783c922e`**、SHA-256 `88e6d83b…7a97e` 的正常 100×100 徐氏头像；全渠道找不到 `5be092d7` 字节。另发现 `/tmp/m2_fetch_assets.py` 的 `--dry-run` 会覆写冻结清单、`docs/m2_data_needs.md:557,563` 把 `zlib.crc32` 参数顺序写反。
- **修**：不碰 `data/version.json`。新增 `work/m2_data/upstream_hash_overrides.json`（沿用项目 `hash_source` 先例钉死官方当前字节 CRC/SHA-256/size）并把核验字节放入 `assets_m2`；落持久可移植 `tools/fetch_m2_assets.py`（`--dry-run` 完全只读、支持 `--version-json` 漂移口径、`--strict-version-json` 纯口径、`--verify-all-modes` 单遍读盘三口径自检）；修正 `m2_data_needs.md` 两处 `zlib.crc32(chunk, h)` 并加说明。
- **再验证（后）**：单独实跑 `python3 tools/fetch_m2_assets.py --verify-only` 真实 **rc=0**（耗时 221s），报告 `PASS=true`、`actual=31,055`、`crc_passed=31,055`、`missing=0`、`crc_failed=0`、总字节 `7,808,858,853`；`hash_source` 分布公开透明：`version.json` 31,053 + 原钉死未登记图集 1 + 本次上游过期覆盖 1。严格无覆盖报告 `m2_strict_version_json_report.json` 如实 `PASS=false, missing=0, crc_failed=1`（仅 `5be092d7` vs `783c922e` 一条，`--strict-version-json` 单独跑退出码逻辑为 2）。`--dry-run` 前后冻结 TSV SHA-256 `aab5eff4…23a` 完全不变。

### P0-02 皮肤配音切换假验证与跨 `ConfID` 错并（已修）
- **复现（前）**：`voiceOptions` 按 `(SkillID, Slot, DialogText)` 分组、经典模式取 `sounds[1]`，实测同皮肤产生 **836** 个误并组（把不同技能/音效源并入，如 `100301` 混入 `spell34_1`）；`v.skillPath` 未赋值（界面只剩文件名）；旧验收只断言 `voiceVerifyCount=2`，切换风格不断言路径变化。查 `main.pretty.js:123509` 后证实原版公式 `t.length>=2 ? t[1] : t[0]` 中的 `t` 是 `Effect` 数组，而当前 49,744 个非空 `Effect` 槽位**长度全部为 1**（≥2 数量 = **0**），故当前数据下皮肤对话 MP3 跨风格**按原版规则本就不变**。
- **修**：按 `(source_table, ConfID, Slot)` 分组（空 ConfID 用行号）并严格实现公式、按 MP3 去重、补 `skillPath`、异常打日志；风格切换路径效果改用原版真正受 `dubbingStyleType` 驱动的 `GameSoundConfiger.GetSoundRes`（`CanonSound` vs `HighQualitySound`）验证；按钮点击后从磁盘新实例回读并恢复基线。
- **再验证（后）**：
  - 旧：按钮翻转/回读未测、路径变化误把偷换声音当真、`effectArraysLenGe2` 未知、语音组可跨 ConfID 合并（836 组误并）。
  - 新：`dubbingStyleButtonClicksTest` 实测 `0→1→0` 两次点击与两次磁盘回读全一致，`singleTogglePass=true`；`effectArraysLenGe2Count=0`；`skinDialogVoiceStyleComparison` 明确 `changed=false` 且 `unchangedExpectedByOriginalRule=true`；`GameSoundConfiger` 条目 `SpellID=16, EventID=2` 实测高品质 `voice/spell/armor_baguazhen.mp3`（52,079 B，CRC `766eecb9`）与经典 `voice/spell/spell16.mp3`（21,046 B，CRC `cee44a46`）——从官方 CDN 下载并核对 `version.json` CRC 后，`pathChanged=true`、`bothLocalExist=true`；截图后恢复并终检 `dubbingStyleFinalReread="0"`、`styleRestoredToBaseline=true`、`voiceOptionPathsUnique=true`。

### P1-01 跨页跳转丢目标（已修）
- 前：图鉴 `toSkin` 与收藏册 `suitSkin:` 都只调 `openM2("skin")` 打开未过滤列表（点击收藏册格不进对应皮肤详情）。
- 修：`openM2(page, arg)` + `consumeOpenArg()`，分别传 `"gen:<gid>"` / `"item:<itemId>"`，`SkinPage.applyOpenArg` 打开对应详情；`LaunchOptions` 增 `--m2-arg`、`--skin-item`；`HallGame` 在关闭前跑真实按钮回调 E2E。
- 后：图鉴对刘备（gid=1）`onButton("toSkin")` → 打开 `SkinPage`，`itemId=10010100` 且属于该将，`generalToSkinJumpE2E.pass=true`；收藏册 `suitSkin:67030100` → 打开同 `itemId=67030100` 详情，`crossPageSkinJumpE2E.pass=true`。CLI `--m2-arg gen:1`（解析到 `10010100`）与 `--skin-item 63240200` 独立运行均 rc=0 且 `openArgResolutionPass=true`。

### P1-02 故事套装列表死标志（已修）
- 前：点击故事直接进首个套装详情，`storySuitListMode` 从不渲染。
- 修：新增 `drawStorySuitList`（显示该故事全部套装、支持分页与返回长卷）；从列表进详情再返回回到列表而非长卷；`suitBack` 文案随上下文变化。
- 后：故事 `5:天下三分` 实测列表展示全部 `9` 套（`storySuitListCountMatches=true`），`列表→详情→返回列表`（`storyDetailBackToListPass=true`）与 `再返回→长卷`（`storyListBackToCanvasPass=true`）全过。新截图 `04_collect_story_suit_list.png` 替代旧 `04_collect_story_first_suit.png`，已重排目录无残留。

### P1-03 纯 `.sk` 降级未实测且存在空框隐患（已修）
- 前：旧自动测试从未跑纯 `.sk` 分支；实测发现降级时用动态资源号查静态图会指向不存在路径。
- 修：降级静态图改用 `resolvedStaticPortrait()`（当前生效 resource 无静态图则回退本体 `selected.resource`），自动测试找纯 `.sk` 目录实测并截图后还原。
- 后：选中 `700201/` 目录（`sk=2, skel=0`）实测 `spineReady=false`（不调 Spine loader）、回退到 `seat/static/500201.png`（`staticFallbackExists=true`），`pureSkFallbackTest.pass=true`；截图 `08_skin_pure_sk_fallback.png` 目视确认关羽立绘完整显示。

### P1-04 图鉴头像 15/16 与经典/突破未测、回退链文字写反（已修）
- 前：卡片只查 `head/`；`firstPageHeadLoaded` 统计 `filtered` 而非屏幕顺序；`detailSwitchJie` 未自动测；报告把回退链写反。
- 修：按 `displayedOrder` 统计、卡片回退 `head → seat/static → window → big/static`；`detailSwitchJie` 优先切对方形态；更正文档回退链为代码实际的 `big/static → window → seat/static → head`。
- 后：严格 `head/` 仍如实为 `15/16`（唯一缺 `head/100701.png` 黄月英，不在 `version.json` 上游 880 张 head 中，非漏下 B3），但卡片立绘解析 **`firstDisplayedCardImageResolved="16/16"`**，截图目视黄月英已有真实头像。刘备突破切换 `1→60→1`（`detailSwitchJieTest.pass=true`）。

### P1-05 `31,058` vs `21,104` 官方镜像差异（已给确定分类，补可补项）
- 实证：`31,058` = 线上实时 `version.json`（47,515 条）按同一 `build_manifest` 规则重算的真实行数（in-version union 31,057 + 1 钉死图集）；比冻结清单 31,055（47,512 条）恰好多 3 个 B4 文件：`big/dynamic/6256103/jineng.atlas`（`303c6a50`）、`jineng.skel`（`8c092613`）、`jineng.png`（`85535988`）。`21,104` 在本地目录、清单、`version.json` 扩展子集与 `main.pretty.js` 路径中均无自然对应（原 build 对线上表也直接抛 `AssertionError: total manifest drift: 31058 != 31055` 证实漂移）。
- 差异分类：**① 白名单/范围过滤正常可接受差**：`version.json` 全集（47,512）与 B1–B5 的 16,457 差额来自 `default.res.json` 五资源组 + B2–B5 前缀白名单；**② 版本漂移可补差（已补）**：3 个 `6256103` B4 文件已从 CDN 下载并逐字节 CRC 与线上 `version.json` 核对一致，落 `assets_m2`（属冻结 31,055 行之外的增量文件，不改冻结行数）；**③ 必须补但上游哈希过期**：`head/544303.png`（按 P0-01 覆盖机制已落盘）；**④ 来源未确认数字**：`21,104` 不据此判“漏 9,954 文件”。
- 再验证：`--verify-all-modes` 单遍真实读盘（并集 31,058 路径，读取耗时 219.9s）同时产出三份报告：冻结默认 **31,055/31,055 PASS**、线上快照口径（`work/m2_data/online_version_47515.json`）**31,058/31,058 PASS**（总字节 `7,813,869,337`）、严格无覆盖如实 1 失败，三口径自检符合预期。单跑 `--version-json` 线上口径同样可生成并校验 31,058 而不触发冻结行数断言，且不覆写冻结清单 TSV。

### P1-06 非预置海报按钮名不副实 + 图标空框（已修）
- 修：按钮与绘制统一用收紧后的 `hasOfficialGroupLayers`（`bg.jpg + title.png + 每个摆位至少一张 _1/_2`）；未完整预置的一律标“立绘拼贴预览”。另补拉 79 个 `80x80` 官方套装图标（清单 `suit_icons_extra_manifest.json`），为套装卡加首皮肤立绘回退。
- 后：完整官方分层预置 **2 套**（`2018 时欢岁好` 17/17 层、`2027 景星庆云` 18/18 层）；`3007 赤壁之战` 只有 `bg.jpg`（12 层和 title 全缺），旧判断误标官方海报，现已正确标为 `立绘拼贴预览`；`selectedSuitPosterButtonLabel="查看官方海报"`、`nonPresetPosterButtonLabel="立绘拼贴预览"`。80x80 图标本地 **79/80**（唯一 `Resource=2033` 官方 CDN 实测 HTTP 404，非本地漏下，已回退首皮肤图）。

### P2-01 UI 乱码/截断/误导文案（已修）
- 去掉 `▶`（不在字集，原渲染成方框）改 `*` 选中前缀、`↔` 改 `<->`；皮肤/图鉴语音按钮由“试听/播放中 ■”改“路径核验/已核验”；语音路径去 `[缺]` 改 `[OK]/[NO]` 并截短，鉴赏语音缩为 `.../voice/<id>.mp3 [OK]`；`M2Fonts` 补字集。截图 `05` 初版 29 字标题超右栏，二次缩短后复截图目视确认无溢出、无豆腐块、无截断。

### P2-02 未确认外部锚点 `21,104` / `7a5c08c0` / `105` / `566`（如实给结论，不虚标“已解决”）
- `7a5c08c0`：流式全扫 `assets_m2` 与 `assets` 共 **32,520** 个文件 CRC32 **0 命中**，代码/`data`/`work`/`docs` 及 `version.json`/`main.pretty.js` 文本也 0 命中 → **不是本地现存文件或清单的真实 CRC，未复现外部问题，不写成“已修复”**。
- `105` / `566`：图鉴本地严格原版规则恒为 **`[766,766,103]`**（`GGMTCountry` 原始行就 **103** 且全非突破），`excludeJie` 开关无效；上架时间 ≤ 当天变体为 `[750,750,103]`、空上架时间为 `[552,552,103]`、按原始 id 去重为 `[768,766,103]`。`105` 只能来自不同版本线上 `GeneralConf` 或转抄；`566` 按 `m2_spec.md` 本就非固定常量。未改代码凑数，已写 `docs/m2_general_count_rules.md` 供下一轮查阅。

## 3. R3 纯数据核对说明
- 全量 CRC/清单/过滤矩阵均由确定性 Python 脚本本地执行（单遍 CRC 读盘 219.9s、32,520 文件全扫 186.2s、图鉴矩阵脚本复算），结果全部落 JSON/文档，只读不改业务代码；代码修复全部由当前模型完成。R3 提到 16:57 后用 Hy4.1 flash 属可选省钱窗口，因无需模型重复跑只读脚本且为赶在交付前完成，未干等窗口。

## 4. R4 完整回归与基线保护（最终代码）
- 大厅 B3：`ok=true`（热态复跑），`firstFrameMs=718.9`（冷态首轮 1287.2 超内部 1s 线，热态过线）、`avgFps=60.00`、与 `docs/shots/hall/1_hall_t0300ms.png` **MAD=0.0**、点击/ESC 全 true。
- `.sk`（`--screen sk --sk-step 0 --auto`）：`ok=true`、`firstFrameMs=417.0`、`loadMs=152.2`、`avgFps=59.62`、`playFps=60.00`。
- M2 四页（`--auto`，参数名已核实非 `--auto-dir`）：`settings/general/collect/skin` 全部 `ok=true` 且 `hallRegressionPass=true`，`screenshots` 与目录业务 PNG 一一相等（**5 / 5 / 7 / 8** 张，重跑前归档清空旧 png 防残留）。
- 保护项：`sk_b1.json`（`92176ab6…`）、`skills.tsv`（`39f2441a…`）、`sk_heads.tsv`（`e1c75778…`）SHA-256 全未变；`hall.fpsMode=60`、`dubbingStyle=0` 已恢复；`check_core_pure.sh` 通过（13 class）；`./gradlew build --no-daemon` 成功；结束后无残留 java/Xvfb。
- 复现踩坑记录：参数必须用 `--auto`；zsh 下不可把多个 `-D` 拼进双引号变量再用 `$VAR` 展开（会并成单个属性导致找不到 `data/hall_layout.json`），回归命令在 `START_HERE.md` 均已写成显式独立 `-D`。

## 5. 快照与文档交付
- 文档：`docs/m2_fix_list.md`、`docs/m2_general_count_rules.md`、`docs/PROGRESS.md`、根 `START_HERE.md`、四份 M2 报告（实测 66/59/61/70 行，本报告 ≤120 行）。
- 打包脚本：`repack.sh`（自包含，`bash repack.sh` 可重复执行）。快照：`handover_dist_m25/handover_m25_20261228.zip`（约 198 MB；`assets_m2` 不进包，附拉取/校验脚本与全部清单），外部同名 `.sha256` 记录精确 SHA-256，避免包内自引用哈希。
- 干净恢复验证：正式包在 `/tmp` 全新目录 `unzip` 后跑 `bash verify.sh`，**退出码 0**、输出 15 条 `PASS:` + 末尾总 `PASS`（共 16 行以 PASS 开头），新 `MANIFEST.tsv` 行数与实际非软链文件数及逐文件 SHA-256 全部一致；相对软链 `m1_hall -> src` 等完整恢复；快照内 `tools/fetch_m2_assets.py --dry-run` 可移植运行通过，工程在快照内可重新构建。
