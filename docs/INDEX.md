# docs/ 文档索引（每份一句话说明）

> 生成方式：`tools/make_handover.py` 自动汇总。除下列文档外，`rule_spec/` 子目录内另有 R01–R08 逐条详表，`shots/` 内为各轮验收截图基线（M1、M1.5-A、B2、B3 等）。

| 文档（包内路径以 `docs/` 开头） | 一句话说明 |
|---|---|
| `INDEX.md` | 本目录索引（每份文档一句话说明）。 |
| `a2_shell.md` | 安卓 A2 壳层静态分析：包名 com.yoka.sgstenth.mi v1.0.349、Activity/Application 与风控 SDK 结论。 |
| `android_layout.md` | 安卓布局与界面结构分析报告。 |
| `anim_a_report.md` | A 线 M1.5-A Spine 实播验收报告（Spine 资产版本 4.0.56 与运行时 4.0.18.1 口径）。 |
| `anim_report.md` | 动画资产格式盘点（.sk LAYAANIMATION 1.6.0 与 Spine 3.6.38/4.0.56 分布）。 |
| `e1_entry.md` | E1 入口定位与 native 加解密参数（XXTEA sign/key 地址）报告。 |
| `e3_decrypt.md` | E3 离线资源解密链路与结果验证报告。 |
| `g0_diff.md` | G0 价值门/反编译方案对比评估记录。 |
| `m0_web_map.md` | M0 网页端解包、version.json/default.res.json 与首屏资源映射说明。 |
| `m1_report.md` | M1 大厅 Demo 四步验收报告（26 控件、0.20/255 MAD、60fps 与 jar 打包）。 |
| `m2_data_needs.md` | M2 数据整备外包自包含手册（离线 D0–D2 与 CDN B1–B5 共 31,055 文件全量 CRC 脚本）。 |
| `m2_spec.md` | M2-0 四外围页（图鉴/收藏册/设置/皮肤）源码规格、T3 帧率结论与实现顺序。 |
| `p0_failures.md` | P0 反编译失败案例、unluac 补丁修复与回归记录。 |
| `p0_format.md` | P0 Lua 5.1 定制字节码格式规格（size_t 含 NUL、uaQ 补头、38 opcode 重排、SETLIST C=0）。 |
| `p1_summary.md` | P1 全量 Lua 反编译与 3,501 个技能模块索引总结。 |
| `p2_verdict.md` | P2 规则归属判定：规则在服务端，Lua 仅作规则条件与表现参考。 |
| `p35_report.md` | P3.5 skills.tsv 归属补全报告（3,501 行 7 列、强/中/弱证据、未知率 68.49%）。 |
| `rule_spec.md` | 规则规格书总表：R01–R08 八条纯规则（距离、天气修正、闪电/兵粮/铁索/攻击范围）与出处。 |
| `sk_b1_report.md` | B1 sk_b1.json 解析产物规格与锚点核验报告（16 骨/10 槽/120 display 等）。 |
| `sk_b2_report.md` | B2 独立 .sk 渲染测试屏（--screen sk）实现与性能/像素验收报告。 |
| `sk_b3_report.md` | B3 大厅 startBtn 换 .sk 实播接入与五项验收报告（首帧 803.7ms、区域外 MAD=0）。 |
| `sk_format_spec.md` | .sk（LAYAANIMATION:1.6.0）二进制格式规格卡（Header/公共区/关键帧/插值逐字段定义）。 |
| `sk_head_scan_report.md` | 任务 A 1,412 个 .sk 头部全量扫描报告（115,701,783 B、100% 版本/类名锚点）。 |
| `sk_spec_report.md` | .sk 段一格式侦察报告（游标位置、字符串池、publicDataPos 边界实测）。 |
| `后续规划_M3之后_PVE与模拟充值.md` | M3 之后 M4–M7 排程规划：经济与存档底座/模拟充值 → 活动副本 → 将灵精灵 → 运营日常与合规收尾。 |

其它非 Markdown 产物：
- `docs/sk_probe_trace.tsv`：`.sk` 段一解析游标追踪明细。
- `docs/rule_spec/R01_*.md`–`R08_*.md`：八条规则的完整出处、原文片段与纯函数参考实现。
- `docs/shots/`：M1/M1.5-A/B2/B3 等验收截图与基准图（B3 矩形外 MAD=0 对比基线依赖 `shots/m1/1_initial.png`）。

> 包外交付说明：`docs/handover_report.md` 与 `docs/handover_link.md` 含最终 ZIP 哈希、/tmp 验收实测与外部下载链接，在打包完成后生成，随下载页/包外文件单独交付，未收进 ZIP 以免自引用哈希不一致。
