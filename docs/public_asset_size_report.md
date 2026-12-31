# M14 公开线体积分层与采集报告（核查日期 2026-12-31，含 M14-1 第二～七批补采）

## 1. 全量采集实测（第十一批·授权扩源候选清单后累计 88 纳入仓 / 59 排除仓，核查日期 2026-12-31）

`docs/authorized_pack_catalog.tsv` 共 **123 行**（`类别`：`sanguosha` 0 纳入 / 0 排除，`crossover` 0 纳入 / 0 排除，`offline_bundle` 0 排除登记）。全部逐仓实取 LICENSE 与作者声明核验（批次审计 `docs/batch5_license_audit.json`～`docs/batch8b_license_audit.json`），不凭 API `license` 字段放行；AI 生成素材源仍一律排除。**本轮不调整静态皮肤归属与本体/扩展切分，只补采缺口。**

| 批次 | 新增纳入 | 累计纳入 | 累计排除 | 说明 |
|---|---:|---:|---:|---|
| 首批～四批 | 19 | 19 | 15 | 本体、核心扩展、UI 风格层与大厅；无授权大仓维持排除 |
| 五批 | 21 | 40 | 28 | GB 级仓＋跨 IP 修订；跨 IP 6 仓纳入 |
| 六批 | 7 | 47 | 34 | i-m-ytmz/noname_Galextension(MIT) 等 7 仓 |
| 七批前置（数量判定与定向补采） | 2（仅代码层） | 49 | 38 | Mogara/QSanguosha、02berry 仅代码层；夜雨/倘若离线源登记 |
| 七批·修正检索策略与整包补采 | 10 | 59 | 44 | 改按 `stars:0 + size:>200000 + pushed:>2026-06-01` 补搜；10 仓 GPL 整包纳入 |
| **八批·四条维度交叉补采** | **18** | **77** | **46** | 作者/文件/平台/依赖链四维检索，新增 18 仓（含 `xiaojuqs/noname` 4.02GB、842 `.skel`＋913 `.atlas`）＋排除 2 仓 |
| 九批·30G 对标跳过＋缺口反向补采 | 2 | 79 | 52 | 夜雨置顶链 `pan.quark.cn/s/d5970ba2e515` 先按 404/41006 判失效跳过；2026-12-31 09:31 用户侧复测 HTTP 200 有效但无授权，维持排除分发；以 `docs/public_character_gap.tsv`＋`docs/public_asset_gap.tsv` 与授权整包/BV1nV2KzDELj 功能清单反向检索，新增 `hongmoxian/sanguo-kill2`(GPL-3.0, 829MB)、`PaoZero0/noname`(GPL-3.0, 1.10GB zip)；6 仓无 LICENSE 或侵权即删排除 |

### 1.2 第九批缺口反向检索与去重池清理
- 对标标尺：`docs/public_asset_gap.tsv` 以已授权整包（DuYu1305/noname-YiJiangChengMing、xiaojuqs/noname、tangyeyu/shousha-ui-wumingsha、i-m-ytmz/noname_Galextension 等 79 仓）＋ BV1nV2KzDELj 功能清单构全维度 13 项，逐项统计授权池文件数与角色覆盖缺口；**夜雨仍标「排除分发」**，不作为素材来源。
- 反向检索命中 2 仓 GPL-3.0 全文（`hongmoxian/sanguo-kill2`、`PaoZero0/noname`）；排除 6 仓（`he2009/PifuQiehuan`、`Viridian8520/skin-swicth`、`L-9527666/noname-shenzuoci`、`reeeeeeeeeeeeex/noname_extension` 无 LICENSE/授权声明；`Nadoric/Sanguosha.Wpf`、`ch1shanghan-dev/chizi-mojiang` 含「权利归原权利人/侵权即删」条款）。
- 77 个原始离线 zip（43,772,688,930 B）已按 blob SHA 合并为 `public_packs/offline_unique_pool.zip`（144,187 唯一授权 blob / 17,101,556,358 B，逐条 SHA 校验通过）并删除原包，释放约 25G；第九批新增 2 仓再验 25,595 blob、仅追加 611 个新唯一 blob（24,984 个重复跳过），池现 **144,798 条目 / 17,136,182,555 B**；来源逐条见 `docs/offline_blob_source_index.tsv`。
- 三处同源署名与 `m15_site/` 静态官网同步至 **79 纳入仓**；`licenses/` 24 份去重许可证全文＋`INDEX.tsv` 逐仓归属。**本轮不重打包**，dist 两包仍为第八批实测值（本体 9,445,494,357 B / 完整扩展包 7,668,814,455 B），待授权源收齐后统一重测。

### 1.5 第十批·四条缺口驱动线与收敛度量
停止仓库名关键词穷举，改走四条线，**本轮新增唯一 blob 数：0；缺口表收敛量：0**（13 项维度文件数与 2,661 角色缺项均未变：缺骨骼/动皮 2,484、缺语音 921、缺静态皮肤 1,652、缺立绘 159）。仍判定未收齐。

| 线 | 执行与实测 | 新增唯一 blob | 缺口收敛 |
|---|---|---:|---:|
| ① 角色名驱动 | 从 `docs/public_character_gap.tsv` 按 2,661 角色＋规则层中文译名聚合出 `docs/character_gap_by_name.tsv`（2,414 行有将名，含谋/势/神/界限突破/跨 IP），以具体将名定向检索；未发现带明确 LICENSE 的新增动皮/语音承载仓 | 0 | 0 |
| ② 作者维度＋依赖链 | 展开 `hongmoxian/sanguo-kill2`、`PaoZero0/noname` README/致谢（无新增上游 handle）；BV1nV2KzDELj 简介 @ 的作者逐个反查：`@无名杀十周年official` 对应 Gitee `meihuakill/noname`（无 LICENSE、激活码防盗，排除）；其余昵称未对应到可验证的开源许可仓 | 0 | 0 |
| ③ 低星大仓验真 | 对 5 个 0★ GB 级仓逐仓拉 Git tree 统计（`docs/batch10_tree_audit.json`）：合计 **59,910 文件 / 22,257 图 / 24,060 音 / 860 `.skel` / 866 `.atlas` / 7,000,183,938 B**（其中 `leililei/sanguosha-asset` 700 `.skel`＋698 `.atlas`）；5 仓实取 LICENSE 均无有效授权，维持排除，统计已回填清单 | 0 | 0 |
| ④ 平台维度 | Gitee API 四组关键词均空、GitLab 仅返回既有镜像/小型扩展、Codeberg 拒绝本机 IP；Gitee 网页检索命中 `meihuakill/noname` 但无 LICENSE | 0 | 0 |

**结论**：剩余缺口主要受**授权边界**而非检索范围限制——仅第③线 5 个无授权 0★ 大仓就含 860 `.skel`＋866 `.atlas`＋24,060 条音频，但按「无 LICENSE 且无授权声明一律排除」不得入池。清单现 **132 行＝79 纳入 / 53 排除**；三处同源署名与 `m15_site/` 仍为 79 纳入仓，夜雨维持「排除分发」。

### 1.6 第十批授权误判纠错与合规路径
**纠错结论**：`Nineeeeeee/noname-custom-builds`、`mingge123-s/noname`、`xiaochunjie3212/noname-shuangjiang` 三仓**自第八批起已纳入**（非第十批第③线 5 个排除仓之一），均实取 `LICENSE` 35,147B GPL-3.0 全文、README 声明「基于 GPL 3.0 开源、保留出处、非商用」且无「图片/语音/音乐不在 GPL 内」排除条款，按「只看包自身许可证与作者声明」唯一判据合规入池。三者分别贡献 **229 / 202 / 673 个权威唯一 blob（合计 1,104）**，已在 `public_packs/offline_unique_pool.zip` 与 `docs/offline_blob_source_index.tsv` 中，且均在三处同源署名与 `m15_site/credits.html` 内。**本轮纠错新增唯一 blob 数：0；缺口表收敛量：0**（避免重复入池与重复计数）。

余下 2 仓维持排除分发并按合规路径处理：
- ① 向作者提 issue 申请补 LICENSE 或非商业再分发声明：取得书面授权后再入池（本环境未登录 GitHub，不伪造 issue 提交）。
- ② 按文件名与视觉特征反查上游 GPL 授权仓同源重编码副本：已对 `leililei/sanguosha-asset` 全量 24,344 blob / 3,222,056,556 B 做 SHA 与文件名反查（`docs/batch10_leililei_overlap.json`），仅 **617 blob（2.53%）** 与授权池 SHA 相交，700 `.skel` 仅 **2 个 SHA / 3 个文件名**命中（`DuYu1305`、`i-m-ytmz`），几乎无同源重编码副本可替代。
- ③ 确属官方原资产的不进公开池，由已授权池＋自研等效表现覆盖；四重零残留扫描持续对官方 3,544 索引 0 命中 PASS，打包阶段官方哈希与文本残留照例剔除。

本轮不重打包、不调本体/扩展切分；清单仍 132 行＝79 纳入 / 53 排除，三处同源署名与官网致谢不变，M15 上线前 M16 锁死。

| **十一批·授权扩源候选清单执行** | **9** | **88** | **59** | 与 79 仓差集 15 仓，实取 LICENSE 后纳入 P0 `diandian157/decadeUI` 与 P1 8 仓（含跨 IP `weeeek/SNH48Kill`）；6 仓爬虫/AI/无再分发声明排除 |

### 1.7 第十一批执行 SOP 回报（按 `第十一批授权扩源候选清单_20261231.md`）
- **仓库差集**：清单 P0/P1/B 与 D 类共 15 个未入账仓；实取 LICENSE 与 README 核验后 **9 仓纳入**（`diandian157/decadeUI`、`3371152010/noname`、`chen079/noname`、`Gloduck/noname`、`leil30/nonamek`、`VoltageFeedback/noname-customized`、`weeeek/SNH48Kill`(crossover)、`donle/sgs`、`baisebaoma/jianyu`），**6 仓排除**（`Xhhff/noname-for-dummies` 无再分发声明；`5244DragonLin` 3 个官方资产爬虫；`204313508/noname_llm`、`qtaik/dsh-noname-kit` AI 技能生成源）。
- **新增唯一 blob 数**：验算 **60,023** 个输入 blob，跨库 SHA 去重后 **新增 4,083 个唯一 blob**（245,763,291 B），跳过 55,940 个重复；去重池现 **148,881 条目 / 17,341,278,144 B**。其中 `.mp3` 1,277、`.png` 642、`.jpg` 260、`.ts` 1,401、大厅/UI 路径文件 2,063。
- **四类缺口收敛量**（对比第十批基线）：
  | 维度 | 收敛前 | 收敛后 | 收敛量 |
  |---|---:|---:|---:|
  | `.skel` / `.atlas`（骨骼/动皮） | 4,103 / 1,748 唯一 blob | 4,103 / 1,748 | **0**（P0 `diandian157/decadeUI` 94 `.skel`＋95 `.atlas` 全部与已授权 `decadeUi-Stars` 同 SHA，去重净增 0；角色骨骼套数仍 269＋25 将灵） |
  | 语音/音频（池内路径数） | 26,790 | 28,117 | **+1,327**（新增唯一 `.mp3` 1,277；三国角色语音覆盖 1,553 未变、跨 IP 183→189） |
  | 大厅/UI（池内路径数） | 15,836 | 17,926 | **+2,090**（新增唯一 UI 路径 2,063） |
  | 静态皮肤/角色覆盖 | 8,784 件 / 三国 981 | 8,789 件 / 三国 996 | **+5 件 / +15 名三国角色**；跨 IP 角色定义 379→1,089（+710，`weeeek/SNH48Kill`），跨 IP 静态皮肤 13→19、立绘 226→325 |
- **覆盖与台账**：`docs/public_character_coverage.tsv` **3,371 行**（三国 2,282＋跨 IP 1,089），三国六维全满 144 人未变；`docs/public_skeleton_spec.tsv` 3,229 行（269 套武将动皮＋25 套将灵，1,673 行填出角色/皮肤）；`docs/public_asset_gap.tsv` 13 项已按新池重算。
- **三处同源署名与官网**：`docs/LEGAL_NOTICE.md`、`m1_hall/config/credits.txt`、`m15_site/credits.html` 同步至 **88 纳入仓**；`licenses/` 25 份去重许可证全文＋`INDEX.tsv` 88 行。
- **四重零残留扫描**：官方 3,544 索引 **0 命中 PASS**；不重打包、不调本体/扩展切分，M15 上线前 M16 锁死。

### 1.8 A 线命名归一化验真（`A线骨骼定向检索与命名映射诊断_20261231.md`）
对去重池 1,462 `.skel`＋1,681 `.atlas` 逐条做两套命名体系归一化比对（拼音扁平 `fullskin_*/skin_*` 与中文目录 `<武将>/<皮肤>/`）：
- **已存在但命名未映射的角色/皮肤**：716 条未映射 `.skel` 中 474 条为 `animation/*` 技能/卡牌特效、240 条为其他 UI、2 条为 `动态背景`，**仅 2 条为真实角色骨骼**（`xiaojuqs/noname` 的 `皮肤切换/assets/貂蝉/skin_diaochan_yjnm*.skel`），对应 **1 套未映射皮肤 `diaochan/yjnm`**。已补 `皮肤切换/assets/<武将>/skin_*` 规则，零新增 blob 收敛：武将动皮 **269→271 套**（＋25 将灵＝296 套）、三国骨骼角色 **177→180**、六维全满 **144→158**、缺骨骼角色 **3,194→3,191**。
- **前缀别名候选 83 名**：`dc_/mb_/ol_/re_/old_/diy_/junk_/pot_/jin_/db_` 等变体角色存在基础拼音同名授权骨骼（如 `re_caiwenji`↔`caiwenji/CaiYanShuangJue`）。因属「跨版本皮肤共享」需人工确认，**保守口径不计入已覆盖**，不作统计缩水。
- **真实无授权骨骼角色数：3,191**（三国 2,102 ＋跨 IP 1,089）；**真实无授权皮肤套数**：授权池实有 296 套（271 武将＋25 将灵），其余命名体系已核无漏算。
- **decadeUI fork 依赖链结论**：22 个 fork tree 验真显示 `assets/dynamic` 角色骨骼高度同源（76 个反复出现），净增量上限约 80 个 `assets/animation` 特效 `.skel`，无法补齐角色动皮缺口；`Ysclmml/sgsSkelExtract`、`caohanwu/sgsautoocr` 为提取/抓取工具、`Ysclmml/skinSwitch` 无 LICENSE，均不作授权源。若继续盲搜仍无新增，M15 上线时按底线以自研等效表现覆盖并如实登记上限。

### 1.9 台账改造：官方全端并集 × 社区自创分层去重（R1–R10）
按上传的《台账改造说明》只改统计口径与分母，不下载素材、不重打包、不调本体/扩展切分；四表落地：`docs/official_hero_union.tsv`（表 A，2,207 行）、`docs/dynamic_skin_existence_index.tsv`（表 B，295 行纯文本元数据、零素材文件）、`docs/community_hero_registry.tsv`（表 C，1,089 行）、`docs/gap_ledger.tsv`（表 D，6 行分层总账）。官方皮肤规则存在性证据取自三国杀 OL 官网 2016-04-06《关于武将皮肤系统的改版公告》纯文本（每武将固定 6 皮肤、传说可升级动态、限定动态唯一途径为传说升级）。

**本轮须回报的五个数**：

| 指标 | 结果 |
|---|---|
| 官方英雄并集去重数 | **unresolved**（R9：官方逐将纯文本图鉴为 JS 渲染、无法逐条取文本核验，不虚构官方数；社区全端统计参考 OL 702 / 移动版 609 / 十周年 670 / 欢乐杀 667 / 国际服 695，均为非官方公布数，R1 禁止直接相加） |
| 不同历史人物数 | **1,515**（表 A `person_key` 去重数，剥离系列前缀后的规则层历史人物数） |
| 官方动皮真缺口 | **unresolved**（official 轨逐套公告清单未穷尽，禁止写「已证实 0 套」）；旧「缺骨骼 3,191 角色」机械分母作废，2,102 名三国角色按纠正 2 统一记 `pending_unresolved`，110 个前缀变体记 `variant_shared` 候选待确认（R3 皮肤名一致才计共享） |
| 社区自创 / 跨 IP 条数 | **1,089**（表 C 全量收录，`category=crossover`，`included_in_build=1`，`counted_as_official_gap=0` 全表校验通过；三国民间 DIY 待官方文本目录核验后另分标） |
| 社区实际动皮真缺口 | **0 套**（表 B community 轨 295 套均有授权池实际 `.skel/.atlas` 存在性证据，全部 `covered`；将灵另计，无动效者标 `not_applicable_no_motion`） |

收录范围不变：官方＋社区 DIY＋跨 IP 全部 88 纳入仓照常入池署名；补采只针对有存在性证据的实际动效皮肤（R10），静态/语音/UI 照常全量收集。清单维持 147 行＝88 纳入 / 59 排除，四重零残留扫描对官方 3,544 索引 **0 命中 PASS**，M15 上线前 M16 锁死。

### 1.10 official 轨分母补测与口径纠正（本轮五项回报）
1. **official 轨分母实数 / 已核验范围**：整体仍 **unresolved**（禁止把部分结果当全量）。已从 11 篇官方公告纯文本（`sanguosha.com/news/`、`club.sanguosha.com`、`sanguosha.mobi/news/`、`sanguosha.cn`）按 R10 抽取存在性证据，得 **已核验范围内 154 套官方动皮 / 涉及 130 名英雄**（表 B `official` 轨，仅文本元数据、零素材文件，详见 `docs/official_dynamic_extract.json`）；其余历史公告与图鉴 JS 渲染数据未穷尽。
2. **官方动皮真缺口**：整体 **unresolved**；已核验 154 套范围内，按 R3/R6 键级差集拆出 `matched` 9 套、`variant_shared` 候选 50 套、`missing_authorized` **95 套 / 85 名英雄**（仅此 11 篇公告范围，不作全量缺口）。补采只针对这 95 套中有存在性证据者。
3. **2,102 条拆分**：`verified_no_motion = 0`、`pending_unresolved = 2,102`（按 2016 传说升级动态规则推定多数无动皮，但未逐套核验，统一标 unresolved）；表 D 已新增两栏并与 `not_applicable_no_motion` 严格分开，待官方文本清单落地后再逐套归类。
4. **295 vs 296、110 vs 83 差异说明**：原 296＝271 武将＋25 将灵中含 1 个分类回退误计的 `-/-` 空键（`tools/build_skeleton_character_map.py` 已修复）；真实有效套数 **295＝270 武将＋25 将灵**，表 B 295 行社区轨无一套因「缺存在性证据」被移出，将灵口径未调整。110 vs 83：83 来自 17 个前缀（dc/mb/ol/re/old/diy/junk/pot/jin/db/sh/yy/xin/std/sp/key 等），110 在表 A 建表时按 R3 扩展至 24 个前缀（增 new/tw/mobile/jsrg/yi/sp2/refresh/shousha/decade/online/dc_sp/old_sp/dingshangwan），**仍全部保持 `variant_shared` 候选、按 R3 皮肤名一致确认后才计入，当前不计覆盖**。
5. **合规状态**：四重零残留扫描对官方 3,544 索引 **0 命中 PASS**；清单维持 **147 行＝88 纳入 / 59 排除**，三处同源署名 88 仓不变，`check_core_pure.sh` PASS。官网 M15 表述仅写「授权池实有 295 套社区动皮＋已核验官方动皮下界 154 套＋自研等效表现覆盖」，不写「官方动皮已收齐」「官方动皮 0 缺口」。

### 1.11 夜雨触花开夸克分享：实测结构与合规边界（2026-12-31 09:31 用户侧元数据）
按上传的《夜雨触花开夸克分享\_实测结构与合规分析\_20261231.md》更正链接状态并登记元数据层结论，**全程仅读取目录名/文件名/大小/格式，未下载、未转存、未解包任何素材**：

- **链接状态更正**：`https://pan.quark.cn/s/d5970ba2e515` 用户侧实测 **HTTP 200 有效**（分享者「夜雨*花开」、无提取码、长期有效），此前「404 / 41006 分享不存在」结论作废；本沙箱未登录态 token 接口仍返回 41006，属接口权限限制，不影响用户侧有效结论。**链接有效 ≠ 授权有效**：全树无 LICENSE / 开源授权 / 再分发许可，声明含「禁止盗用/倒卖、侵权即删、激活码」→ **维持排除分发，不进公开资产池、不进官网署名、不作为打包来源**。
- **混合大杂烩结构**：一级「夜雨触花开」下 6 分支（无名杀 18、游戏分享 3、三国杀公测版 1、GTA5 游戏合集 13、三国射 3、新月杀（可联机）1）；三国杀相关 5 分支共 180 目录项 / 97 文件 / **107.16 GiB**（69 zip、14 apk、4 mp4、2 txt、2 rar、2 js、1 pdf、1 exe），其中三大整合包 `夜雨PC手杀懒人包.zip` 27.23G ＋ `30G手杀懒人包（带皮肤语音）.zip` 27.09G ＋ `夜雨皮肤包.zip` 23.83G ＝ **77.15 GiB**；安卓懒人包分「手杀样式 / OL样式 / 十周年样式」三套 apk，印证「各端核心资产共用、差异在 UI 样式」。
- **动皮覆盖标尺**：`无名杀/每日动皮/` 44 个 zip / 1.23 GiB（按日期 `1.18–3.2` 逐日累积，文件名去重武将名 **98 个**）；`无名杀/皮肤包/散动皮/` 20 个 zip/rar / 0.27 GiB（如「谋庞统的两个骨骼」「战场荣耀-黄月英骨骼」「许靖-丹枫盈曈(真动)」「鲍三娘-凤舞龙翔（含参数）」「杜预双形态」）；另有 55 个日期空目录。再次印证 R10「动皮逐套实际存在，不是每武将配一套」。
- **合法用途与交叉校验**：仅以纯文本元数据用于① official 轨分母交叉校验线索（17 条文件名示例武将名落地 `docs/night_rain_metadata_crosscheck.tsv`，其中 6 条命中表 B official 轨、7 条授权池有同角色骨骼）、②按「武将 + 皮肤名」反查上游带 GPL/MIT 授权仓（反查到授权仓才按授权仓入池署名，无法反查者不入池）；元数据登记见 `docs/night_rain_metadata_registry.json`。
- **不变约束**：四重零残留扫描对官方 3,544 索引 **0 命中 PASS**；清单维持 **147 行＝88 纳入 / 59 排除**，三处同源署名 88 仓不变；不重打包、不调本体/扩展切分，official 轨分母整体仍 unresolved；M15 上线前 M16 锁死。

### 1.12 官方动皮下界标记与台账回填（本轮四项回报）
1. **154 套下界标记与公告范围**：表 B official 轨 154 行 `scope_marker=已核验下界(11篇公告)` 并附 `announcement_year`，表 D `official_verified_scope` 行标 `已核验下界(154套,非官方全量)`；official 轨分母整体仍 **unresolved**，154 仅为已核验下界、不得当官方全量总数。已核验 11 篇公告范围按年份：2016（1 篇 / 3 条）、2025（1 篇 / 23 条）、2026（8 篇 / 121 条）、未标年份（1 篇 / 10 条），逐条 URL 与抽取数见 `docs/official_verified_announcement_scope.json`；未覆盖范围：2016–2025 其余历史公告、OL/移动版/十周年/欢乐杀/国际服逐将图鉴 JS 渲染数据、各端逐套动效标注清单。下一步仅按官方公告纯文本增量补未覆盖部分，零素材文件。
2. **17 条交叉校验完整分类合计**（`docs/night_rain_metadata_crosscheck.tsv`、`docs/night_rain_crosscheck_summary.json`）：命中表 B official 轨 **6** 条、授权池有同角色骨骼 **7** 条，二者**重叠 1 条**（杨婉，双命中）；并集 12 条，逐条四分类为 双命中 1 ＋ 仅 official 轨 5 ＋ 仅授权池骨骼 6 ＋ 未命中/待核 **5** ＝ **17** 闭合。因 6 与 7 重叠 1 条，余下应为 5 条而非简单相减的 4 条；全部仅作覆盖标尺与上游 GPL/MIT 反查线索。
3. **三项回填**（已落 `docs/gap_ledger.tsv` `reconciliation_note` 栏）：① 295 vs 296：原 296 含 1 个分类回退误计的 `-/-` 空键（已修 `tools/build_skeleton_character_map.py`），真实 **295＝270 武将＋25 将灵**，**无真实皮肤因缺存在性证据被移出**，将灵口径仍 25 未调整；② 110 vs 83：83 用 17 个前缀，110 按 R3 扩展至 24 个前缀（增 new/tw/mobile/jsrg/yi/sp2/refresh/shousha/decade/online/dc_sp/old_sp/dingshangwan），仍全部 `variant_shared` 候选、不计覆盖；③ 2,102 拆分：`verified_no_motion=0`、`pending_unresolved=2102`，**不得全标 `not_applicable_no_motion`**。
4. **官网表述约束**：M15 官网仅写「授权池实有 295 套社区动皮＋已核验官方动皮下界 154 套＋自研等效表现覆盖」，不写「官方动皮已收齐」「官方动皮 0 缺口」。`tools/update_ledger_official_scope.py` 写表函数已用 `with`（显式关闭），防止 0 字节表。

### 1.13 57 将灵名单全量核对与动皮覆盖重算
按 BWIKI《将灵图鉴》`https://wiki.biligame.com/sgs/将灵图鉴` 实取 **57 个将灵全量名单**（非 55；`docs/servant_skin_catalog_bwiki.json`），并逐页实取 **204 个将灵皮肤页**纯文本 `动态获取方式` 与公告 URL（`docs/servant_skin_wikitext_metadata.json`）：**79 套官方动皮 / 35 名将灵**有官方动态文本证据，**零素材文件下载**。表 B 新增 57 行 `category=servant` 索引（`docs/servant_dynamic_index.tsv` 逐条列将灵、官方动皮清单、授权池精确命中、证据 URL）；表 D 新增 `servant_57_reference` 行及 `servant_total_reference=57`、`authorized_servant_dynamic=15人/19套`、`unresolved_or_no_motion=22` 三栏。

- **关键口径纠正**：将灵动皮不走 `assets/dynamic/servant/` 专用目录，而挂在「同名武将＋皮肤名」的动态皮肤骨骼路径上（如 `skin_zhugeguo_LanHeAiLian.skel`＝兰荷艾莲*诸葛果、`sunluban/YuanChaiXiangLan`＝沅茝香兰*孙鲁班）。**严禁把「同名武将任意骨骼」算作已覆盖**，必须同时满足角色键、皮肤名（中文精确或拼音精确）与 BWIKI 官方动态获取方式文本证据。此前「授权池已覆盖 25 套将灵动皮」统计偏低且口径混淆，现予重算。
- **精确核对结果：15 人 / 19 套**（名单与命中皮肤）：赵襄(芳芷飒敌)、周夷(剑舞浏漓)、曹纯(虎啸龙渊)、张琪瑛(岁稔年丰;逐鹿天下)、神关羽(链狱鬼神)、花鬘(花俏蛮娇)、曹婴(巾帼花武)、诸葛果(兰荷艾莲;英装素果)、神赵云(神龙佑主;龙腾虎跃)、周妃(晴空暖鸢)、小乔(花好月圆)、大乔(清萧清丽)、陆逊(谋定天下)、貂蝉(玉蝉仙子)、孙鲁班(宵靥谜君;沅茝香兰)。授权仓 `.skel` 路径「名字命中」31 个与此处 15 个的差异，正是「同名武将任意骨骼」被排除的结果（例如神吕蒙有「兼资文武」骨骼、神周瑜有「红莲业火」骨骼，但 BWIKI 未标注为将灵动皮，不计覆盖）。
- **真实缺口（`real_gap`，20 人 / 38 套官方动皮，继续找 GPL/MIT 动皮源）**：神陆逊(连天烽火)、关索(万花簇威;兔娇春浓;龙战玄黄)、**神曹操(一统江山)**、**灵雎(巾帼花武;舞魅蛊心)**、张飞(武动乾坤;险棋激战)、孙尚香(巾帼花武;折桂问鼎;箭扫荆棘;虚拟天团)、吕布(文和乱武;武动乾坤)、戏志才(战场绝版;逸志俊才;风雅清韵)、**祝融(巾帼花武;飞刀烈火)**、诸葛亮(一枕清梦;战场荣耀;明智春馨)、姜维(护国麒麟)、郭嘉(谋定天下;风雅清韵)、关羽(武动乾坤)、关银屏(巾帼花武)、**曹叡(情投意合;战场荣耀;月夜情满)**、郭皇后(情意相投;战场绝版)、孙登(鹊星夕情)、**华雄(斩将攫石)**、袁绍(率盟伐董;虚拟天团)、徐盛(百里疑城)。用户点名的「斩将攫石*华雄、魂牵梦萦*灵雎、月夜情满*曹叡、野火燎原*祝融」均属此轨（其中「魂牵梦萦」「野火燎原」未在 BWIKI 动态清单，但灵雎、祝融在授权池亦 0 精确命中，仍记 real_gap）；「一统江山*神曹操」「九州春回*张琪瑛」在授权池 `.skel` 均 0 命中（张琪瑛另 2 套精确命中）。
- **无命中将灵按 R10 拆两类（22 人不摊派缺口）**：
  - `not_applicable_no_motion`（11 人，有皮肤页但 BWIKI 无「动态获取方式」）：神吕蒙、神周瑜、孙策、荀攸、张嶷、马忠、郭淮、蹋顿、文聘、张梁、公孙瓒。
  - `unresolved_or_no_motion`（11 人，无 BWIKI 皮肤页／跨 IP 联动或 Q 版）：猪猪侠、司马一一、小闪、伍六七、小杀、年兽、超人强、郭小野、鸡大保、孟获、祖茂。
  - 按用户侧「171 仓原始路径 31 名字命中 / 26 无命中」口径，26 无命中中至少含上述 20 名 `real_gap` 的全部或大部（含华雄、灵雎、曹叡、祝融 4 例）与 22 名无动皮/无法核实中的交集部分；三分类 **15＋20＋22＝57** 逐条闭合、逐行可查 `docs/servant_dynamic_index.tsv`。
- **295 vs 296 差 1 套与将灵归属**：差 1 套是分类回退误计的 `-/-` 空键，**不落在将灵分类**，将灵口径未因此调整。原 295 套＝270 武将动皮套＋25 套 `image/servant` 与 `assets/dynamic/servant/skin_*` 专用目录骨骼（Q 版阿豪/阿乐/鲲鹏/皮皮等，与 57 官方将灵 **0 命中**）；按 57 将灵精确核对后的 **15 人 / 19 套**已包含在 270 武将动皮套内（挂在同名武将皮肤路径），故 295 总数不变、仅重分归属，不重复计数。

### 1.1 第八批四条维度交叉检索记录（`docs/batch8_*_discovery.json`）
1. **作者维度**：从 59 仓 README/致谢/info.json 提取 **161 个作者 handle**，逐个 `user:<作者>` 扫名下全部仓库 → **112 个候选**，实取 LICENSE 验证 **65 个**；新增 `polarbear037/personal-decadeUI`（708MB，100 `.skel`）、`RancherJie/noname_xingbei`、`Shu-Ying/noname-shuying`、`Buzzshock/decadeUI`、`nonameShijian/noname-shijian-android`、`iceburgy/noname-tractor-old`、`nineMangos/PS-character`(AGPL-3.0)、`KoWming/Noname-PSVita` 等。
2. **文件维度**：grep.app 触发 Vercel 校验、GitHub 未认证 Code Search 需登录；改以 GitHub Search API 按「`stars:0 size:>200000 pushed:>2026-06-01`」「无名杀 整合 in:name,description,readme」「十周年/手杀/懒人包」「QSanguosha」多组查询反查承载仓 → 新增 `Mogara/QSanguosha-v2`、`Mogara/QSanguosha-For-Hegemony`（GPL-3.0＋MCFR 非商业）、`orochiwhf123/Qsanguosha-v1-orochiwhf`、`yooruh/BTS_for_noname`、`a1544676809/QSanguosha-v2` 等。
3. **平台维度**：GitLab API 检出 17 项（4 项无名杀/QSanguosha 相关，多为镜像或小型扩展，已登记 `docs/batch8_gitlab_discovery.json`）；Gitee 搜索 API 空返回、Codeberg 拒绝本机 IP，未从此两平台采集。
4. **依赖链维度**：由 README「原千幻聆音扩展地址」「皮肤切换/十周年UI/千幻聆音」反查上游授权作者 → 新增 `xiaojuqs/noname`（GPL-3.0 全文，4.02GB zip，9,949 图 / 7,987 音 / **842 `.skel`＋913 `.atlas`**）与 `he2009/QianhuanLingyin`（GPL-3.0 全文，150MB，19 `.skel`＋20 `.atlas`）。
5. **新排除 2 仓**：`Ar-Ess/Split_Duty_NoNameBros`（MIT 但是非本系列像素 RPG）、`DZDcyj/QSGS-v2-Lua`（无 LICENSE）；B 站动态/公众号仅作依赖名线索，夜雨 30G 整合包仅作覆盖标尺不作来源。

- 离线库 `public_packs/offline/`：**77 个 zip ＝ 43,772,688,930 B（40.766 GiB）**。
- 跨库 blob SHA256 去重：**179,161 blob / 20,614,055,113 B（19.198 GiB）**。
- 仅当全部来源仓/条目都在排除名单才排除：**34,974 blob / 2,174,526,153 B（2.025 GiB）**；共享授权保留 **144,092 blob / 18,417,689,609 B（17.153 GiB）**。
- 避让改名 **57,150** 条；文本残留丢弃 47 条；官方 3,544 索引命中剔除 48 条；成品两包复扫 0 命中。
- **不整包落 Git、不整包放官网**；三处同源署名扩展到全部 77 个纳入仓。

## 2. 分发口径（第八批重打包实测）

静态皮肤归入完整扩展包即可，本体包与本/扩切分不作为补采原因、不单独立项调整；官网下载区按实测回填，不写死 8.194 GiB。

| 包 | 第八批重打包实测（zip） | 条目 / 内容字节 | SHA256 | 内容 |
|---|---|---|---|---|
| **本体包** `public_packs/dist/body_pack.zip` | **9,445,494,357 B（8.797 GiB）** | 48,546 / 9,435,460,569 B | `d716ca53ebaa6ee7be206d481435a2793b9765d220329c0f6f06eae2f371fe2a` | 核心程序 JAR 2 个 28,508,064 B ＋ 默认掌中群英大厅四主题 ＋ 静态立绘/皮肤 ＋ 字体 ＋ 基础音效 ＋ 闭环逻辑 |
| **完整扩展包** `public_packs/dist/full_extension_pack.zip` | **7,668,814,455 B（7.142 GiB）** | 95,548 / 9,010,737,104 B | `c9283c16890c23a5c9c1f623beea5ee8893bd45cf538a9e40cafb23d6808ce82` | 骨骼 3,107 件、音频 25,676 条、静态图 2,556 件、代码/规格 64,198 件、字体 3 件；设置内可切换 |
| **细粒度按需通道（可选）** | 按角色/按包 | — | — | 仅供网络或存储有限用户自选，不作为默认主推 |

> 两包合计 zip **17,114,308,812 B（15.939 GiB）**；随授权源并入按实测回填，不写死、不隐藏差额；禁止 30+ GB 单包，禁止整包入 Git。四重零残留扫描 0 命中 PASS 方可开 M15，M15 上线方可开 M16。

### 2.1 按类型明细（互斥分类，来自分发 manifest 实测）
| 类型 | 本体包 文件/字节 | 完整扩展包 文件/字节 |
|---|---:|---:|
| 静态图 | 48,321 / 8,955,578,745 | 2,556 / 2,948,917,658 |
| 字体 | 80 / 437,001,851 | 3 / 11,731,680 |
| 音频 | 133 / 14,181,614 | 25,676 / 2,772,820,696 |
| 骨骼 | 0 / 0 | 3,107 / 362,897,241 |
| 代码/规格/其他 | 10 / 190,295 | 64,198 / 2,912,680,556 |
| 程序JAR | 2 / 28,508,064 | 8 / 1,689,273 |
| **合计** | **48,546 / 9,435,460,569** | **95,548 / 9,010,737,104** |

### 2.2 offline 与去重池差额
| 差额构成 | 字节 | 说明 |
|---|---:|---|
| 77 纳入仓 zip 离线库 | 43,772,688,930 | 八批落盘 |
| 跨库 blob SHA256 去重池 | 20,614,055,113 | 同 SHA 只留一份，179,161 blob |
| **zip − 去重池** | **23,158,633,817（21.568 GiB）** | 跨仓重复副本＋ZIP 压缩差异 |
| 仅全部来源排除 | 2,174,526,153（34,974 blob） | Ykinya L99、dotnet L88、Mogara/02berry 声明排除媒体 |
| **46 排除仓在 offline 中的文件** | **0 B / 0 文件** | 排除仓一律未落盘 |

### 2.3 口径与离线整合包
静态皮肤归完整扩展包，本体/扩展切分不调整；夜雨 30G 与倘若懒人包作为本地离线源登记于 `docs/authorized_pack_catalog.tsv`（`offline_bundle`）与 `docs/offline_bundle_registry.tsv`，仅目录清单与声明分层，不进 Git/官网；无 LICENSE/侵权即删/AI 生成源一律排除，不为凑体积混入。

### 2.4 打包与验证工具
`tools/public_naming_util.py`（等长避让＋文本映射＋`.skel` 二进制残留检查）、`tools/build_public_packs.py`（流式打包＋哈希缓存）、`tools/build_site_download_page.py`、`tools/verify_public_dist_packs.py`（逐条目路径/SHA-CRC/文本复核）、`tools/build_skeleton_character_map.py`（四类结构＋多来源最优归属）、`tools/build_character_coverage.py`、`tools/build_character_gap.py`。

### 2.5 逐将六维覆盖台账（`docs/public_character_coverage.tsv`）
规则层分母 **2,282** 三国＋**379** 跨 IP＝**2661** 行，逐行含六维来源（仓库＋作者＋许可证）。

| 类别 | 角色数 | 规则 | 立绘 | 静态皮肤 | 语音 | 骨骼 | 动态皮肤 | 六维全满 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sanguosha | 2282 | 2282 | 2276 | 996 | 1557 | 177 | 177 | 144 |
| crossover | 379 | 379 | 226 | 13 | 183 | 0 | 0 | 0 |
| **合计** | **2661** | | | | | | | |

### 2.6 防重核对：扩展命名映射与 1,748→3,229 行骨骼
对上一轮 `docs/public_skeleton_spec.tsv` 1,748 行中 1,376 条无归属项逐条按扩展命名重算：`dynamic/<武将>/<皮肤>/…`（不限 `assets/` 前缀）、数字 ID/拼音缩写、`dynamicSkin/illust/char_*`、`image/servant/*.skel` 与 `image/servant/dynamic/*`、多来源最优结构归属。结果补回 5 套 `extension/天庭/dynamic/` 神话/跨 IP 角色皮肤（太上老君、女娲、神徐盛、神诸葛果、财神），其余 1,358 行确认均为大厅/技能特效/动态背景（仅 4 行 `动态背景` 保留在 `dynamic` 路径但无角色归属）。**确认已采骨骼无漏算**。

第八批 18 仓并入后跨库去重 **1,482 `.skel`＋1,747 `.atlas`＝3,229 件**，其中 `UI/特效` 736 件；按「武将＋皮肤」去重为 **269 套武将动态皮肤＋25 套将灵＝294 套**；`docs/public_skeleton_spec.tsv` 3,229 行，其中 **1,673 行**逐条填出角色/皮肤。四类结构分布：`fullskin_*` 4、`dynamic/<武将>/<皮肤>/多部件` 632、`dynamicSkin/illust/char_*` 0、将灵 25、附 `skin_<武将>_<皮肤>` 85。上一轮 106 件 vs 94 套的 12 套差额已对平（4 组 `fullskin_*`/`skin_*` 多版本＋4 组多部件拆件 8 件，逐条证据见 `docs/public_skeleton_character_map.tsv`）。

### 2.7 数量判定与缺项（第八批）
按 2,661 角色分母，**仍未收齐，禁止以静态皮肤位置或统计方式降级/缩减套数**：269 套武将动皮（约 10.1%）、144 名三国武将六维全满（约 6.3%）、扩展包 7.142 GiB。`docs/public_character_gap.tsv` 按「缺骨骼→缺语音→缺动皮」排序，剩余缺骨骼 2484、缺动皮 2484、缺语音 921、缺静态皮肤 1652、缺立绘 159、缺规则 0，全部作为第八批后续检索清单。官网下载区标注「当前实测值，随授权源并入按实测回填」。

## 3. 原生载体定稿（旧登记第 15 行作废）
公开线客户端与自用线统一锁定 **Java + libGDX 1.14.2（Apache 2.0）横屏原生**（Android APK ＋ iOS IPA，iOS 后端 MobiVM 2.3.24）；**不走 WebView 套壳、不用 LayaNative、不做竖屏**。公开线发布阶段正式登记原件第 15 行（旧 H5/WebView 套壳口径）及末尾同类表述已作废，更正登记见 `planning/公开线发布阶段_正式登记_口径更正_20261231.md`。`laya-client/` 仅保留作**网页端次要试玩入口，不承诺 120Hz 原生帧率**。UI/动画非重写迁移：`docs/lobby_layout_spec.tsv` 横屏坐标/层级/九宫格/锚点由 LayoutLoader 读 JSON 构造 Actor 树，16:9~21:9 全面屏锚点适配；Spine 走 spine-libgdx 4.0.18.1，Laya .sk 走 SkAnimator，复用 M6 双骨骼与挂点缩放。

## 4. 移动端横屏与原生 120Hz 高刷（M17 规范）
- 版式：16:9（1920×1080 / 逻辑 1280×720）基准，18:9~21:9 全面屏锚点自适应；左手布局（左竖排入口、中部大屏武将、顶栏信息条、底栏功能），弹窗横屏对齐；刘海/灵动岛左右安全区与底部手势条预留，**不做竖屏**。
- 交互：点击热区 ≥44pt、长按/滑动手势、无 hover/右键依赖；纹理 ETC2/ASTC＋图集、LRU 缓存、对象池、场景按需加载、避免 GC 抖动，低端机降级档。
- **帧率统一措辞**：「**原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值）**」。严禁 60→120 补帧、帧复制或显示端 MEMC；每个 120Hz 刷新周期必须真实调用 `render()`，Spine 骨骼/位置按 `accumulator` 插值 `alpha`，输入按 120Hz 采样；逻辑层继续锁定 60Hz 固定步长，`stateTrace`、`SplitMix64`、1692 单测、旧哈希与四锚点、`b2Pack1TraceSha256` 全部不变。
- 平台实现：Android `Display.getSupportedModes()` 扫描＋`Surface.setFrameRate(120)`＋`preferredRefreshRate`＋Swappy/Choreographer＋`setForegroundFPS(120)`；iOS `CADisplayLink`＋ProMotion；设置内 60/120 开关。
- 真机门槛（详见 `docs/m17_native_install_spec.md`）：120Hz 屏连续 30 分钟稳定原生 120fps、无掉到 60、无持续发热；60Hz 屏稳定 60fps；记录首帧时间、内存峰值、APK/IPA 体积与 SHA256。**当前沙箱无 Android SDK / Xcode / 真机，apk/ipa 构建与上述真机验收尚未执行，不得标为已通过。**
- 交付入口：Android 签名 APK（附版本号与 SHA256）＋ iOS TestFlight 说明；网页端仅次要入口，不承诺 120Hz 原生帧率。

## 5. 本体闭环（无真实充值，代金券本地仿真）
大厅（首页大屏武将、顶栏货币/官阶/头像、左竖排入口、底栏主功能）＋招募/选将/活动/邮件/礼包/结算横屏弹窗；PVE 关卡推图掉落与新手引导；首邮 10,000 代金券、每日/七日/任务/活动产券、招募令、抽奖、纳贤、官阶、会员福利全走官方获取路径本地仿真；将灵养成、武将/皮肤收集解锁保留成就感；沿用 379 池、代金券闭环、将灵系统、M10 免费联机时间基准（Supabase Free 房间/状态＋Render Free `/api/time`＋GitHub Actions 兜底，配置可留空自动降级单机，禁硬编码密钥，官网/游戏内标注额度与冷启动限制）。

## 6. 采集/实装状态与闸门（第八批）
- 骨骼 spec：`docs/public_skeleton_spec.tsv` **3,229 行**（跨库去重），`docs/public_skeleton_character_map.tsv` 逐条列出结构/角色/皮肤/来源；zziyoo（子右）同 SHA 重复源署名保留。
- 逐将六维覆盖：`docs/public_character_coverage.tsv` **2661 行**（三国 2,282＋跨 IP 379），缺项驱动清单 `docs/public_character_gap.tsv`。
- 三处同源署名已覆盖 77 纳入仓；`SettingsPage.java`、`HallGame.java` SHA 未变，core 1066 class 纯净 PASS。
- **四重零残留扫描 PASS（0 命中）**：`docs/public_zero_residue_report.md` 与 `docs/public_dist_pack_scan.json`（本体 48,546 条＋扩展 95,548 条 0 命中）。**M15 闸门解锁，M15 官网未上线前 M16 锁死**。
- 磁盘使用：根分区 125G，已用 **67G**，可用 **53G（56%）**；`public_packs/offline` 41G、`public_packs/dist` 16G、`public_packs/imported` 13M、`docs` 278M、`assets_m2` 493M、`handover_dist_m25` 2.6G。

