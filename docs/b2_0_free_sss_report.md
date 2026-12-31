# B2-0 两个免费 SSS 双将（谋黄盖三方交叉 + 神典韦免费解锁）验收报告

日期：2026-12-29｜结论：**P1–P4 全部验收通过，完成后停下等确认再开 B2**。模型档位沙盒无法读取或切换，本轮未执行切换，按用户指定 Kimi-K3.2-Flash 0.10x 计（与 M10 相同）。权威规格归档 `docs/b2_0_free_sss_spec.md`；开工快照 `handover_b20_start_20261229.zip`（SHA-256 `3e17e29020bf77366b72e282e69e836934cdc226356d9bbfc808296feff5d211`）；完成快照 `handover_dist_m25/handover_b20_done_20261229.zip`（SHA 见同目录 `.sha256`）。

## 1. 官方登录客户端实机核验（用户指定第一参照，本轮已真登录进入）
- **入口与过程**：用 `https://yjcm-feihuo.sanguosha.com/` 登录页（Playwright Chrome + Xvfb + SwiftShader WebGL）真实登录并进入 Laya H5 官方游戏本体 `https://web.sanguosha.com/10/pc/feihuo_index.php`（WebGL 正常、2 个 Canvas）。凭据仅以进程环境变量 `SGS_USER/SGS_PASS` 内存传入，**零落盘、未存 storage_state、截图无密码**，全仓文本凭据扫描 **0 命中**。
- **实机截图证据**（均存 `docs/shots/b2_0/`）：
  - `client_ref_atlas_676.png`：客户端武将图鉴计数 `x/676`，品质提示弹窗原文「根据武将强度与获取难度等划分为五个档位：**普通、稀有、史诗、传说、限定**」。
  - `client_ref_mouhuanggai_atlas.png` / `client_ref_mouhuanggai_detail.png`：谋黄盖实机详情（左侧「吴」势力绿标、卡面品质角标 **「史诗」**、标签 `摸牌/爆发`、搜索分组 **「周郎将计」** 计数 `0/4`）；**【烈计】带「被」标**、原文与 spell_desc 一致；**【趋舟】带「主」标**、原文与 spell_desc 一致。
  - `client_ref_shendianwei_detail.png`：神典韦实机详情（左侧「神」势力、品质角标 **「限定」**），技能 **捐甲「锁」、挈挟「锁」、摧决「主」**。
  - `client_ref_naxian_ui.png`：误闯时留存的客户端纳贤实机页（左候选将列、中立绘品质标与 `0/120` 累计、单抽/十连），作为 150 抽招募结构的客户端参照。
- **线上资源清单只读对比**：登录态页面实载 `https://web.sanguosha.com/10/pc/versionConf.js`（`versionTime=2026-12-28 15:55:55.124`，`resourceVersion=81e26765`）；实时 `version.json` **47,515** 条 vs 本地冻结 `data/version.json` **47,512** 条：净增 3 条 `res/assets/runtime/general/big/dynamic/6256103/jineng.atlas/.png/.skel`，**0 改 0 删**；本地四锚点 `data/version.json` 未改。
- **常驻规则落盘**：用户「后续步骤与自用线效果都以该登录客户端实机内容为准、做到跟它里面一样」已写入 `docs/realtime_6_5_1/official_crosscheck_rules.md` 末节、根与 `docs/START_HERE.md`、`.ai-memory/handoff.md`（不含凭据）。

## 2. 2026 官方对齐表（官方链接/日期 vs 实现文件:行号）
| 官方来源与原文要点 | 本地实现位置（文件:行号） |
| --- | --- |
| 官网武将详情 `https://x.sanguosha.com/hero/1682.html`（2026-12-29 实抓）：烈计「当你使用一张锦囊牌后，可以令手中所有伤害牌造成的伤害+1直到回合结束。」趋舟「出牌阶段限一次，你可以亮出牌堆顶第一张牌。若为【杀】你使用之；若不为【杀】，你选择一项：1.获得所有亮出的牌；2.再次亮牌（次数不能超过存活人数）。」 | `src/core/src/main/java/com/sgsreplica/core/sgs/skill/B20MouHuangGaiSkills.java:53-105`（烈计 CARD_SETTLED 触发、DAMAGE_BEFORE 加伤）、`:128-224`（趋舟完整流程）；客户端「被」「主」标签对应 `SkillTag.TRIGGERED` / `SkillTag.ACTIVE`（`:55,130`） |
| 官网首页标题「开服庆典新手上线150抽」与官方应用介绍（v1.0.349）「登录领永久武将谋黄盖、新用户上线 150 抽」（txt 附件核对） | `src/core/src/main/java/com/sgsreplica/core/m3/FreeSssUnlockOps.java:16-31`（首邮投递/角标字段）、`:33-53`（领取永久谋黄盖 + 150 抽 + `mailClaimed` 防重）、`:56-83`（走 M5-2 接口抽 150 次）；UI `src/game/src/main/java/com/sgsreplica/game/FreeSssUnlockPage.java:71,109-151` |
| 6.3.0 公告（2025-11-19）`https://x.sanguosha.com/news/20251119_8021_5913.html` 实抓原文：「预热期间登录游戏获得专属印记，12月6日-12月8日即可免费兑换SSS级武将神典韦」 | `src/core/src/main/java/com/sgsreplica/core/m3/FreeSssUnlockConfig.java:20-21`（`2025-12-06 00:00:00`~`12-08 23:59:59` 窗口常量，时分按本地日界口径标注）、`FreeSssUnlockOps.java:85-98`（印记任务获取与防重） |
| 6.3.7 公告（2026-04-21）`https://x.sanguosha.com/news/20260421_4602_0917.html` 实抓原文：「2026年5月1日09:00:00 至 2026年5月5日23:59:59，神典韦开黑季返场！完成活跃任务免费兑换」 | `FreeSssUnlockConfig.java:17-18`（官方窗口毫秒 `1777597200000` / `1777996799000`）、`FreeSssUnlockOps.java:100-125`（窗口起止含端点、印记足额、永久防重、入 M5-2 `ownedGenerals`） |
| 主源公告 API `https://yjcmgg.sanguosha.com/api/list`（M10 基准 102 条，最新正式版 6.5.1 2026-12-17） | M10 同步与日历代码本轮**零改动**；M10 独立 `m10TraceSha256` 实测恒 `ad09e525…a6d8` |

## 3. 三方交叉（datapack 全表 + 客户端 Lua/实机 + 官网）与字段来源
| 项目 | datapack / 客户端 Lua 证据（文件:行号） | 官网/实机证据 | 结论与差集 |
| --- | --- | --- | --- |
| 谋黄盖基础属性 | `data/datapack/config/app.config.character.json` cid=1682 `hp=4, country=3, gender=1, InitHP=0, exType=GCETZhouLangJiangJi, Spell=[2758,2759]`；`data/lua_src/lua_config/app.config.character.lua:41271-41277` 完全一致 | `hero/1682.html` `wu.png` + 4 格血条 + 实机「吴」标；`docs/roadmap_pack_plan.tsv:73` `GCETZhouLangJiangJi` 官方中文「周郎将计」（`enumStr.lua:770` 同值） | 采用 cid=1682、hp=4、country=3（吴）、Spell `[2758,2759]`（`B20Heroes.java:20-27`）；`exType` 官方名周郎将计 |
| 烈计 2758 类型与效果 | `spell_desc.json` 2758 `Name=烈计, Attribute=40`（40=非锁定触发组，同集智/观星；56 锁定、8 主动已实测对照）；`app.skill.spell.lua:17877-17880` `Class="general.zhoulangmiaoji.XianJi", Active=0`；`app.skill.general.zhoulangmiaoji.XianJi.lua:4-7` `SkillActiveMode.ASK`、`:15-23` 按 `cardId` 存 `damageCnt` 层数缓存；`app.enum.SkillId.lua:1914-1923` `HurtCardSkills={杀1,决斗8,南蛮9,万箭10,火攻83}` | 实机烈计带「被」标、文本同 Desc；`work/m2_data/general_ui.tsv` 1682 行 SkillText 同文 | 实现 `TRIGGERED`（非 LOCKED，可询问「可以」）；`CARD_SETTLED`（牌结算收尾入弃牌堆/判定区后）触发，伤害牌严格取客户端五类并按实体卡 uid 累加层数，回合结束清除（`HandCardDamageBonus.java:24-52`、`B20MouHuangGaiSkills.java:53-119`） |
| 趋舟 2759 类型与效果 | `spell_desc.json` 2759 `Attribute=8`（主动组）；`app.skill.spell.lua:17887-17894` `Class="general.zhoulangmiaoji.QuZhou", Active=1, ActiveTip=请选择杀的目标`；`app.skill.general.zhoulangmiaoji.QuZhou.lua:3-8` `timeLimitRound=1`、`:19-21` 目标限服务端合法表、`:44-48` `aliveCnt<=existCnt` 自动获得并隐藏选项；`QuZhouOptWindow.lua:90-93`「下锚：获得当前亮出的牌」「冲帆：再次亮牌，若亮出杀则弃置其他牌，使用该杀」、`:285-296` 除末张杀外烧牌弃置 | 实机趋舟带「主」标、文本同 Desc；`app.skill.response.QuZhouResponser.lua:11-18` FLAG1 选目标/FLAG2 更新窗口 | 实现 `ACTIVE`、每回合限 1 次（`tm:` 回合标记进 `stateTrace`）；非杀未达上限二选一 gain（下锚）/reveal（冲帆），达存活人数自动获得全部；后亮出杀使用之并弃置先前非杀亮出牌（`B20MouHuangGaiSkills.java:35-224`） |
| 神典韦 cid=218 | `character.json`：`hp=4, country=5, exType="GCETInvalid", Spell=[337,338,339]`；`app.config.dianjiang.json` 同 cid `ExType="GCETShenTwo", LevelTwoGeneralLampType=["LTOGLShenTwo"]`（已实装 337/338/339） | 6.3.0 公告「SSS级武将神典韦」；实机详情角标「限定」、捐甲/挈挟「锁」、摧决「主」 | 按红线**只开放免费解锁/兑换入口，不改一行技能代码、不回改 99 池旧哈希**；`exType` 两表标签差异只读披露 |
| 周郎将计包全表清点与三方差集 | `character.json` `exType=GCETZhouLangJiangJi` 共 **5 行**：1681 谋程昱(魏3,3842/3843)、1682 谋黄盖(吴4,2758/2759)、1683 谋蒋干(魏3,3521/3522)、**1922 谋程昱(魏3,3842/3843)**、1684 谋程普(吴5,3874/3875) | 实机图鉴搜索「周郎将计」分组计数 `0/4`（4 个独立将） | datapack 5 行中 `1922` 是 `1681` 同技能变体行，故客户端图鉴计 **4 独立将**；本轮只实装 **1682 谋黄盖**，其余 3 个独立将（1681 谋程昱、1683 谋蒋干、1684 谋程普）**未实装**，留作 B2 差集，不混入本轮 |
| 跨版本排雷（移动版/OL 不混用） | 一将成名 datapack/Lua/实机均为【烈计】【趋舟】 | 百度百科「谋黄盖」词条（2026-12-29 搜索返回）为移动版「苦肉」「诈降」「谋攻篇-虞」 | 严格遵守红线**未采用**苦肉/诈降/谋攻篇-虞；仅以 `x.sanguosha.com`（一将成名）与客户端实机为准 |

## 4. 差异与口径只读披露（不改已验收代码与哈希）
1. **品质标签口径**：任务标题「免费 SSS 双将」与 6.3.0 公告「SSS级武将神典韦」用 SSS；客户端实机品质体系为五档「普通/稀有/史诗/传说/限定」，谋黄盖实机角标 `tag3.png`=**史诗**、神典韦实机角标 `tag5.png`=**限定**。按用户「客户端最正确」拍板以客户端实机角标/五档记录，UI 同时披露公告 SSS 字样对照，不回改任何公告。
2. **烈计触发时点与叠层**：采用 `TriggerTiming.CARD_SETTLED`（`CardFrame` 收尾入弃牌堆/判定区后广播，对应「使用…后」与 Lua 手牌缓存快照）：此时刚用掉的锦囊已离手不自我加成；只加成触发瞬间仍在手中的五类伤害牌实体卡（后摸到手的不加成），多次触发按实体 uid 叠层（对齐 `XianJi.lua` `damageCnt`）。`DAMAGE_BEFORE` 对同一 `DamageContext` 用 `b20LieJiApplied` 防重复加，铁索传导子伤害行为与既有古锭刀等引擎加伤一致。
3. **趋舟无合法杀目标兜底**：客户端 Lua 选杀阶段目标表由服务端下发且不可取消（`QuZhou.lua:57-59`）。本地引擎若出现亮出杀但出杀次数/射程限制导致无合法目标，兜底将本批已亮出牌全部收入手牌并正常结束（`B20MouHuangGaiSkills.java:186-193`），绝不抛异常或丢牌；正式有合法目标时走 `GameEngine.playExternalCard`（`GameEngine.java:2562`）完整 `CardFrame` 结算并计入出杀次数。
4. **M10 差异不回改**：铜雀夺袍原公告 10:00 时刻差异与身份天梯 12 月赛季结束未公布而本地配 `2027-01-01 00:00` 边界，按用户指令只读保留，**未回改 M10 任何代码与哈希**。

## 5. 来源分级表
- **S1（最高准绳）**：用户授权账号登录的官方 Laya H5 游戏本体实机界面/提示与标签；本地解包客户端 `data/lua_src/`（`spell.lua`、`XianJi.lua`、`QuZhou.lua`、`QuZhouOptWindow.lua`、`SkillId.lua`）与 `data/datapack/config/` 全表。
- **S2（官方交叉）**：`x.sanguosha.com` 官网 `hero/1682.html`、`hero/218.html`、6.3.0/6.3.7 官方公告 HTML、官网首页标题与 v1.0.349 应用介绍、`yjcmgg.sanguosha.com/api/list` 公告主源；线上实时 `version.json`/`versionConf.js` 只读观测。
- **S3（本地仿真数值，单独标注不冒充官方）**：150 抽对应预发 150 个 M5-2 纳贤令道具（`naxian_ticket`）走 `drawNaxianSingle` `TICKET` 分支零元宝扣费；抽中归属池为 8 个本地仿真 `sim_*_wu` key，单抽结果分布沿用 M5-2 `drawNaxianSingle` 内置本地仿真规则（5% 归属 key 新将，已拥有转 5 个 `general_shard_sim` 碎片，其余给 `naxian_normal_box` 普通箱，`src/core/src/main/java/com/sgsreplica/core/m5/M52NaxianQianOps.java:45-72`）；神典韦兑换需 3 枚印记（3 个白名单活跃任务各 +1 且 ID 防重，印记成本 3 为本地仿真数值）。**无任何真实支付、不连游卡官方游戏服。**

## 6. 数值与规则配置表
| 项 | 数值 | 口径 |
| --- | --- | --- |
| 首邮永久谋黄盖 | cid=1682、吴、hp=4、Spell `[2758,2759]`、`mailClaimed` 落盘防重 | 官方「登录领永久」结构 + datapack/客户端字段 |
| 新手 150 抽 | 150 个免费抽额度 + 150 张 M5-2 纳贤令道具，单次可十连或一键抽完，超额截断 | 抽数结构对齐「150 抽」，令/归属/掉落为**本地仿真数值** |
| 神典韦官方窗口 | 6.3.7：`1777597200000`~`1777996799000`（起止含端点）；6.3.0 常量另存 | 6.3.7 精确时分；6.3.0 仅日界按 00:00:00~23:59:59 本地口径 |
| 神典韦印记与兑换 | 3 个活跃任务各 1 印记（ID 去重），成本 3 枚 | **本地仿真数值**（页面默认用本地仿真 2026-12 月窗口，官方窗口由 `officialWindow()` 提供严格校验） |
| 趋舟上限与计时 | 每回合限 1 次，亮牌次数 ≤ `state.getAliveCount()`，保底不丢牌 | 客户端 `QuZhou.lua` + Desc 存活人数上限 |

## 7. P4 验收结果汇总
| 验收项 | 实测结果 |
| --- | --- |
| `./gradlew build test :m10:fatJar` | **BUILD SUCCESSFUL；tests=916, failures=0, errors=0, skipped=0**（62 个 XML；新增 **28**，旧 **888** 断言与旧测试文件 SHA 经开工清单全量比对 **0 改动**） |
| 100 池 + 160 军争牌堆 2500 局（500×5 种子） | `StandardDeck.buildWithJunZheng()` 实测 **160** 张；`finished=2500, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, illegalAiAttempts=0`，批量双跑 **5/5** 全等、单局双跑 **5/5** 全等；新哈希已写 `PROGRESS.md` §15 与 `START_HERE.md` |
| 旧池与旧 trace 守护 | 99 池 2500 局 0 异常/超限/AI 非法、双跑 5/5 全等且 §11 五原哈希 **5/5 不变**；86/74/58/42 各 **5/5 原值不变**；`m8TraceSha256` 恒 `232dba525445d56d5ff2948bab5206cd587aab6222d9253e2288ea3b5db01f5b`、`m7TraceSha256` 恒 `187ebc8745905b51827e3131d246c42d61ec5004bf6d7394934c84eda5b2e5aa`、`m10TraceSha256` 恒 `ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8` |
| 新 B2-0 trace | `--screen b20 --auto` 两次独立实机 `b20TraceSha256` 均恒 **`18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`**（9/9 业务 checks 全 true，`b20_unlock.stateTrace` 落盘，重读 `stateTrace` 与 M5-2 `stateTrace` 均逐字一致） |
| 首帧 / avgFps / MAD | `--screen b20` 首帧 **820/821ms**（另轮 872/833ms）、avgFps **75.90–77.86**；`--screen m10` 首帧 **824ms**/avgFps **80.73**；`--screen spirit` M7 **805ms**/74.18、M8 **847ms**/71.76；sk **400.3ms**/59.65；大厅两轮首帧 **687.2/715.7ms**、60.00fps、**6/6 MAD=0.0（≤0.5）**，初始大厅零像素变化 |
| 选将网格联动 | `MatchSetupView.java:95` 改为 `B20Heroes.mixedPool100()`；实机渲染 `docs/shots/b2_0/match_grid_100_pool.png` 核验 12 列×8 行+末行 4 格 = **100 格**，第 100 格为「谋黄盖 吴·4血」并显示按需拉取的真立绘、与按钮零重叠 |
| 其它回归 | M3-3 `ok=true`（26 轮反贼方胜利）、settings、M5-1(activity)、M5-2(lottery)、M5-3(ops)、M7、M8、M10 全部 `ok=true`；测试写动的 `src/config` 已按备份字节级恢复（比对 `True`） |
| 纯度 / P3C / SHA / 凭据 | `check_core_pure.sh` PASS，core **464 class** 无 libGDX、无 `/workspace`；P3C `--strict` 全部新增 12 个 Java 文件强制/严重/推荐 **0**，改动既有主文件强制/严重 **0**；`protected_sha` 白名单外 **10,774/10,774 OK**，差异恰为 `PROGRESS.md` §6 登记的 8 个授权文件（本轮只新改其中 4 个 SHA，已登新值）；`SettingsPage.java`=`0cb7a45e…4c2f` 与四锚点未变；凭据扫描 **0 命中**；无残留 java/Xvfb/Gradle 进程 |

## 8. 按需资源清单与三分类（P0 A3 前缀 / 冻结 version.json 校验）
- **本轮仅拉 1 个子集文件**：`res/assets/runtime/general/big/static/1168201.png`（`version.json` 内 `big/static` 立绘前缀，落官方工具目录规范 `assets_m2/`），大小 **815,544 B**，下载 CRC32 `4245cc6b` 与冻结 `version.json` 完全一致，SHA-256 `faf1bd64e79fc13554d8ba21c83418928674c8f6185a59eec661049fab8a002a`。神典韦立绘已在本地沿用既有资源；未拉全量、未解 PK 容器。明细存 `docs/b2_0_on_demand_assets.json`（同步留存 `work/b20_on_demand_assets.json`；`assets_m2` 按交接包约定 7.8GB 目录整体不入包，换机可按清单内 CDN 地址单文件复拉并复核 CRC32）。
- **三分类（冻结本地 `version.json` 47,512 条）**：已交接（按 CRC32 归一化比对 `assets`+`assets_m2`）**1,777**（仅算 `assets` 原口径仍为 **1,776**，本次新增立绘在 `assets_m2`）；仅引用未落地 **45,735**；在未解容器内：安卓冻结基线 **14,522**（`entries.tsv` 当前实测 **15,694** 行），自定义 **PK / `.pb` / `game.zip` 未解**。
- **cid → 立绘路径 → SpellId 缺口**：P0 全表基线「无立绘路径 **1,012** cid / 有路径未落地 **1,748** cid / 立绘已落地但 SpellId 未接入 **0**」属资源口径非规则缺失；B2-0 两将缺口为：谋黄盖 cid=1682 → `big/static/1168201.png`（本轮已落地）→ Spell `[2758,2759]`（本轮已接入），神典韦 cid=218 → 既有池内立绘回退规则沿用 → Spell `[337,338,339]`（B1-3b 已实装）。线上 `6256103/jineng.*` 3 个新动态骨骼非本轮必需未拉。

## 9. 新哈希基线（同步 `PROGRESS.md` §15 与 `START_HERE.md`）
- 100 池 2500 局批量 `traceHashes` 顺序拼接（每行带 `\n`）聚合 SHA-256：**`d97ab3e9a491af1d3c826ad2fb887b66e776bc81c24b809c79817f1b68aca3ae`**。
- 100 池 5 种子单局 `traceHash`：`20261228`=`cb9a13f241f387bdd58dd76ecceb19dfc15ffa00dfa321ac4a834dc28ad8b0c2`；`8888`=`c5ab5c9e3ed30594c6e31c844d691613a9f63daefaf7aab1ddd9dbd7bad0ddb7`；`12345`=`d734ac32e0508e80ec8ab20f83d27b4aedd3ae9cbca8ff3af6956fc12ebc52fb`；`99999`=`038b7e432fb1ae2740ddfe92701bc76da8eacbc29dc9603963824e86b5c7fdd9`；`20270101`=`85c732cbe2149ee3f9eacbc87a43f541a13ad90da473938134fcadb61fcaff35`。
- B2-0 页面独立 `b20TraceSha256`：`18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`。

## 10. 新增 28 项单测清单（每将远超 ≥2，烈计/趋舟/解锁/100池/守护齐全）
- **P1 `B20P1FrameworkTest`（13）**：`clientDamageCardSetMatchesLuaHurtSkillsExactFive`、`handBonusStacksPerPhysicalUidAndSkipsNonDamageAndExcluded`、`bonusIsHandSnapshotNotAppliedToCardsDrawnAfterTriggerAndClearsOnTurnEnd`、`bonusPerSeatIsolationAndClearOwnerOnlyRemovesTargetSeat`、`deckTopRevealLimitCapsCountAndProducesDeterministicTrace`、`deckTopRevealZeroLimitAndEmptyDeckHandledSafely`、`legalExternalTargetsAndPlayExternalCardResolvesShaThroughStack`、`mailFirstLoginDeliveredOnceAndClaimGrantsPermanentMouhgAnd150Tickets`、`recruit150UsesM52TicketBranchWithoutSpendingYuanbaoAndCannotExceed150`、`shenDianOfficialWindowBoundariesTasksDedupAndDuplicateRedeem`、`windowAfterEndRejectedAndLocalSimWindowCoversCurrentSimDate`、`storeRoundTripPreservesExactStateTraceAndM52Trace`、`deterministicTwoRunsSameActionsProduceIdenticalUnlockTrace`。
- **P2/P3 `B20SkillsAndPoolTest`（15）**：`liejiFactoryRegisteredAndTagsMatchClientBadge`、`liejiAfterTrickSettlementBuffsHandDamageCardAndBoostsRealDamage`、`liejiBuffedBonusExpiresAtTurnEndAndDoesNotAffectNextTurn`、`liejiOnlyOwnerTrickTriggersAndDeclinePathLeavesHandUnchanged`、`liejiStacksTwiceAcrossTwoTriggersOnFourClientDamageTypesOnly`、`quzhouNonShaOptionOneGainAllAndOncePerTurnLimit`、`quzhouOptionTwoRepeatedRevealStopsAtAliveCountAndGainsAll`、`quzhouFirstRevealedShaIsUsedAgainstLegalTarget`、`quzhouLaterShaDiscardsEarlierNonShaPerClientLuaAndUsesSha`、`quzhouShaNoLegalTargetFallbackGainsToHandAndOutsidePlayPhaseRejected`、`aiFixedStrategyDecidesAndExecutesQuZhouOnceThenStops`、`pool100HasExact100WithSingleMouhgAndSingleShenDianWeiAnd99Untouched`、`pool100TwentyGameSelfPlaySmokeZeroExceptionsAndIllegalAi`、`shenDianWeiSkillIdsUnchangedInGeneralSkillFactory`、`deterministicTwoRunsOfSameGameStateTraceEqualWithLieJiAndQuZhou`。

**停止声明**：B2-0 已完成并停下；按指令后续顺序为 **B2 全量扩充（788 cid 实现清单 / 676 图鉴将逐包扩充）**，需用户确认后再开工。后续参照一律以已登录官方网页客户端实机内容为第一准绳。
