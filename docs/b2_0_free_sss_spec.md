# B2-0 两个免费 SSS（谋黄盖三方交叉 + 神典韦免费解锁）权威规格归档

来源：用户上传 `下一步指令_B2-0免费SSS双将_可直接复制.txt`（2026-12-29 17:05 轮次，全文原样纳入下方代码块）。
已交叉核实的关键事实补充（只读披露，详见报告三方交叉表）：
- 官网 `https://x.sanguosha.com/hero/1682.html` 烈计/趋舟文本与 `spell_desc.json` 2758/2759 完全一致；势力图标 `wu.png`（吴）、血条 4 格（hp 4），品质角标 `tag3.png` 图像实为「史诗」，任务标题「SSS 双将」与官网角标差异只读披露。
- 神典韦 `hero/218.html` 角标 `tag5.png` 图像为「限定」，6.3.0 公告正文写「SSS级武将神典韦」；`character.json` `exType=GCETInvalid`（`dianjiang.json` 为 `GCETShenTwo`）只读披露。
- 客户端 `spell.lua` 2758 Class `general.zhoulangmiaoji.XianJi`（`Active=0`），2759 Class `general.zhoulangmiaoji.QuZhou`（`Active=1`、`timeLimitRound=1`）；`QuZhouOptWindow.lua` 选项 1「下锚」获得当前亮出牌、选项 2「冲帆」再次亮牌（若亮出杀则弃置其他牌使用该杀），非杀亮牌数达存活人数自动获得全部亮出牌。
- 6.3.7 神典韦返场官方窗口毫秒（Asia/Shanghai）：`2026-05-01 09:00:00`=`1777597200000`、`2026-05-05 23:59:59`=`1777996799000`；6.3.0 初兑窗口 `2025-12-06 00:00:00`=`1764950400000` 至 `2025-12-08 23:59:59`=`1765209599000`（公告仅给日界，时分按本地边界口径标注）。

```text
M10 联机与时间基准验收通过（0 元硬保证落实：render.yaml 仅 plan: free 的 Web Service，不含付费 Cron；Supabase Cron pg_cron+pg_net 主调度 → Edge Function 直写 Postgres + Realtime 推日历，Edge Functions Free 50 万次/月、每 30 分钟仅 2,880 次=0.58%，不唤醒休眠 Render；GitHub Actions 免费兜底同步 + 真实 API 防 7 天暂停心跳，保留 workflow_dispatch 与日常 push 说明、schedule UTC 错峰且绝不用于精确奖励判定；不采用 cron-job.org。独立 Gradle 子模块 m10 纯 Java 17、仅依赖 :core，core 源码与 core/build.gradle 零改动仍 452 class，m10:fatJar 内含 core.jar 脱离 game jar 冒烟 /api/health、/api/time 通过；/api/time HMAC-SHA256 + RTT 中值 offset + 单调时钟，改本地系统时间不影响发奖，离线回退标「离线仿真时间」且不倒退；activity_calendar 4 个官方活动窗与 season_schedule S21 全赛程、6.5.1 身份天梯关闭标记，Cron 拉取失败保留旧版本；好友房 6 位房间码、身份/2v2/欢乐成双、只同步 OperationIntent、SplitMix64 种子分发、断线按 seq 重放比对 traceSha256、AI 固定策略托管；新页 MultiplayerRoomPage 3 页签 + 大厅底部透明热区/F9/--screen m10 + 设置页右上角 ServerTimeStatusOverlay，SettingsPage.java SHA 0cb7a45e…4c2f 未动、初始大厅 6/6 MAD=0.000000；部署件 deploy/supabase/m10_schema.sql(5 表+RLS+Realtime publication)、m10_cron.sql、两个 Edge Functions、render.yaml、Dockerfile、.github/workflows/m10-calendar-sync.yml 与 docs/m10_deploy_guide.md 齐备；单测 888/888，新增 48、旧 840 断言与测试文件 SHA 零改动；99 池 2500 局 0 异常/0 超限/0 AI 非法、双跑 5/5 全等且 §11 五原值不变、86/74/58/42 各 5/5 不变；m10TraceSha256 恒 ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8，4 客户端真 HTTP 联机一局五方 stateTrace SHA 全等 b0be3557f6fa95ec91a0ab59e21353b7387c9dffefa1ea0dcd859faff620c6a7，m8TraceSha256 恒 232dba52…01f5b、m7TraceSha256 恒 187ebc87…5b2e5aa；--screen m10 首帧 818/819ms avgFps 77.58/83.23，--screen spirit 821ms/76.15，sk 397.0ms/59.64，大厅 675.8/669.2ms 60fps；M3-3/settings/M5-1/2/3 全 ok=true；core 452 class 纯净 PASS、P3C --strict 强制/严重 0、白名单外受保护 SHA 10,774/10,774 OK（8 个授权文件已登 PROGRESS.md §6）、四锚点未变、凭据零泄漏、无残留进程；报告 docs/m10_multiplayer_time_report.md 78 行<=120，含 2026 官方对齐表、来源分级表与真云未测边界披露）。本轮确认放行 B2-0，保持 Kimi-K3.2-Flash 0.10x ＋ 1M ＋ 思考中，继续原会话，不设积分上限；若沙盒无法读取模型档位，报告写明本轮未执行切换、按该档位计。

【我方独立联网复核·关键口径纠正，必须遵守】
1) 官方公告 API 仍 102 条、最新正式版 6.5.1（2026-12-17）。实抓 https://x.sanguosha.com/news/20251119_8021_5913.html（6.3.0）确认「12月6日-12月8日即可免费兑换 SSS 级武将神典韦」；实抓 https://x.sanguosha.com/news/20260421_4602_0917.html（6.3.7）确认「2026年5月1日09:00:00 至 2026年5月5日23:59:59，神典韦开黑季返场！完成活跃任务免费兑换」。官网标题「开服庆典新手上线 150 抽」与官方应用介绍（v1.0.349）「登录领永久武将谋黄盖、新用户上线 150 抽」一致。
2) **最重要**：实抓一将成名官网武将详情 https://x.sanguosha.com/hero/1682.html，谋黄盖（cid=1682）技能为【烈计】【趋舟】，不是移动版/百科的【苦肉】【诈降】！
   - 【烈计】当你使用一张锦囊牌后，可以令手中所有伤害牌造成的伤害+1直到回合结束。
   - 【趋舟】出牌阶段限一次，你可以亮出牌堆顶第一张牌。若为【杀】你使用之；若不为【杀】，你选择一项：1.获得所有亮出的牌；2.再次亮牌（次数不能超过存活人数）。
   严禁按 sanguosha.cn 移动版、B站 WIKI 或百度百科的【苦肉】【诈降】实现；技能文本、势力、体力、扩展包一律以一将成名官网英雄页 + datapack + 客户端 Lua 三方交叉为准，冲突时逐条列「公告/官网链接 vs datapack/Lua 文件:行号」只读披露。
3) 报告 §3 铜雀夺袍原公告 10:00 时刻差异、身份天梯 12 月赛季结束时刻未公布而本地配置 2027-01-01 00:00 边界，均属正确只读披露，不回改 M10 代码与哈希。

【本轮范围：B2-0 两个免费 SSS 武将，纯本地仿真解锁入口 + 谋黄盖三方交叉实现】
1) 谋黄盖（cid=1682、hp 4、吴 country=3、Spell [2758,2759]、exType=GCETZhouLangJiangJi）：按 datapack 全表 + spell_desc.json + 客户端 spell.lua 行号 + 一将成名官网 hero/1682.html 三方交叉，逐将抄 Desc 原文与字段来源，实现【烈计】【趋舟】并走 SkillEngine 钩子，GameEngine 零 heroId/getGeneralId；锁定/限定/主动技规则齐备，主动技 AI 固定策略（能发动则发动）保证自对局不卡死；注册入 GeneralSkillFactory，99+1=100 池与选将网格联动（授权例外，新 SHA 登 PROGRESS.md §6）；新增 >=4 单测（烈计锦囊后伤害+1与回合结束清除、趋舟亮出杀必须使用/非杀二选一/再次亮牌次数不超过存活人数、边界与否定场景）。
2) 神典韦（cid=218、hp 4、country=5、Spell [337,338,339]）：已在 B1-3b 99 池且技能已实装，本轮**只开放免费解锁/领取入口，不改一行技能代码、不回改 99 池旧哈希**；datapack exType=GCETInvalid 只读标签差异披露。
3) 免费解锁入口（离线仿真，不连游卡服）：复用 M8 首邮/邮箱体系与 M10 权威时钟，提供「登录礼 / 新手福利」领取永久谋黄盖（对齐官方「登录领永久武将谋黄盖、新用户上线 150 抽」）与「神典韦免费兑换」入口（对齐 6.3.0/6.3.7 活动结构），领取状态入 stateTrace 与存档、防重复领取；150 抽按 M5-2/M8 本地仿真招募接口接入并注明「本地仿真数值」，不冒充官方配置；初始大厅画面零像素变化，不动 SettingsPage.java 现行授权 SHA。
4) P1 框架先做先测：仅补本批确有新增的通用能力（如伤害+1 直到回合结束、亮牌堆顶并限定次数），全部进 stateTrace()，不得回改已验收语义；P1 全绿后进 P2。

P1 框架：通用能力钩子与免费解锁状态机先做先测，进 stateTrace()，P1 全绿后进 P2。
P2 功能：B2-0 逐项落地，纯 Java core.m3 扩展、固定种子 SplitMix64；M10 / M8 / M7 与所有已验收规则语义不动。
P3 单测：每将 >=2（正向+边界/否定），覆盖烈计/趋舟、免费解锁防重与存档重读、100 池与旧哈希守护、stateTrace 两跑全等；新增 >=20，旧 888 断言零改动。
P4 验收：./gradlew build test :m10:fatJar 全绿（failures/errors/skipped=0）；100 池 + 160 军争牌堆 2500 局（500x5 种子）0 异常/0 超限/0 AI 非法、双跑 traceHash/stateTrace 5/5 全等并写入 PROGRESS.md §15 与 START_HERE.md；99 池（B1-3b）、86/74/58/42 旧池各 5/5 原值不变；m10TraceSha256 恒 ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8、m8TraceSha256 恒 232dba52…01f5b、m7TraceSha256 恒 187ebc87…5b2e5aa；大厅 6/6 MAD <=0.5/255、--screen m10 / --screen spirit / --screen sk 首帧 <1s 且 avgFps >=55、M3-3 / M5-1/M5-2/M5-3 / M7 / M8 / M10 各回归一局；check_core_pure.sh PASS、core 无 /workspace、P3C --strict 强制/严重=0、白名单外受保护 SHA 全过、四锚点未变、无残留 java/Xvfb/Gradle 进程；按需资源按 P0 A3 前缀仅拉子集并列表；报告 docs/b2_0_free_sss_report.md <=120 行，含 2026 官方对齐表（官网 hero/1682.html 与 6.3.0/6.3.7 公告逐条对实现行号）、三方交叉原文+字段来源+Lua 行号、来源分级表、单测清单、按需资源清单与新哈希基线。

【常驻条款·2026 官方数据交叉核对】
1) 禁止只扫单表或只按「势力=神」单字段筛选，必须三方交叉：datapack 全表 + 2026 年 yjcmgg.sanguosha.com/api/list（主源）/ x.sanguosha.com / club.sanguosha.com 官方公告与官网武将详情 + 客户端 Lua/skills.tsv 实装映射；先全量清点再按「出现模式」打标，列三方差集（已实装 / 仅残留 / 未上线），不估算、不按百科补数。
2) 技能文本、体力值、势力、扩展包以 2026 年最新官方公告与官网英雄页为准；冲突时报告逐条列「公告日期+链接 vs datapack/Lua 文件:行号」。
3) 每轮大纲/报告必须包含「2026 官方对齐表」；已验收批次官方差异只读披露，不私自回改、不破坏旧 traceHash，需回改先单独报批。
4) 资源交接对账：网页端 version.json 47,512 条仅按需拉取，安卓 14,522 文件的自定义 PK 容器/.pb/game.zip 未解；列「已交接 / 仅引用未落地 / 在未解容器内」三分类与 cid→立绘路径→SpellId 缺口，不把资源缺口误判为规则数据缺失，也不把规则数据全量误判为资源齐全。
5) 区分 x.sanguosha.com（一将成名）与 sanguosha.com（三国杀 OL / 移动版 / 十周年）公告与英雄页，不混用武将与扩展包口径。

红线：本轮不做 B2 全量 788 cid / 676 图鉴将扩充、不做 M10 既有逻辑回改、不下载全量资源、不解 PK 容器、不接真实支付、不连游卡官方服或破解官方协议、不引入社区或第三方素材包、不硬编码任何云端凭据；不动四锚点 sk_b1.json / sk_heads.tsv / skills.tsv / version.json；输出精简、不贴日志全文。B2-0 完成后停下等确认，再开 B2 按 788 cid / 676 图鉴将逐包扩充。

```
