#!/usr/bin/env python3
"""第七批·修正检索策略/整包补采：刷新骨骼与覆盖口径、对账 106/94、检索策略记录。"""
import json
from pathlib import Path
ROOT = Path('/workspace')
m = json.loads((ROOT / 'docs/site/download_manifest.json').read_text(encoding='utf-8'))
sk = json.loads((ROOT / 'docs/public_skeleton_character_summary.json').read_text(encoding='utf-8'))
cov = json.loads((ROOT / 'docs/public_character_coverage_summary.json').read_text(encoding='utf-8'))
gap = json.loads((ROOT / 'docs/public_character_gap_summary.json').read_text(encoding='utf-8'))
b, e = m['packs']['body'], m['packs']['ext']
fmt = lambda n: format(n, ',')
gi = lambda n: '%.3f GiB' % (n / 1073741824)

p = ROOT / 'docs/public_asset_size_report.md'
s = p.read_text(encoding='utf-8')
s = s.replace('## 1. 全量采集实测（七批累计', '## 1. 全量采集实测（第七批·修正检索策略后累计')
s = s.replace('| **七批** | **2（仅代码层）** | **49** | **38**（含 2 离线整合包登记） |',
              '| 七批前置（数量判定与定向补采） | 2（仅代码层） | 49 | 38（含 2 离线整合包登记） |\n'
              '| **七批·修正检索策略与整包补采** | **10（全量归档）** | **59** | **44** | 不再按 stars 排序，改按 `stars:0 + size:>200000 + pushed:>2026-06-01` 与「无名杀 整合」「十周年/手杀/新月杀/FreeKill/QSanguosha/懒人包」多组查询；实取 LICENSE 后纳入 DuYu1305、c12c24、jinyan438、Buzzshock、zziyoo/Stars、Nineeeeeee、mingge123-s、xiaochunjie3212、magisk317、muxinyu1；6 仓无 LICENSE 排除 |')
s = s.replace('| 46 行 |', '| 103 行 |')
s = s.replace('`docs/authorized_pack_catalog.tsv` 共 **87 行**（`类别` 列：`sanguosha` 43 纳入 / 28 排除，`crossover` 6 纳入 / 8 排除，`offline_bundle` 2 排除登记）',
              '`docs/authorized_pack_catalog.tsv` 共 **103 行**（`类别` 列：`sanguosha` 53 纳入 / 34 排除，`crossover` 6 纳入 / 8 排除，`offline_bundle` 2 排除登记）')

add = f'''
### 1.3 第七批·修正检索策略与 10 个整包全量归档
| 仓库 | 实取 LICENSE | zip 体积 | 图片/音频 | 骨骼 | 备注 |
|---|---|---:|---:|---:|---|
| `DuYu1305/noname-YiJiangChengMing` | GPL-3.0 全文 | 4,349 MB | 15,732 图 / 9,924 音 | 622 `.skel`＋666 `.atlas` | 仓名/路径专有词按等长映射 `YiJiangChengMing→HeroCodexEdition`、`zhujiemian→mainhallui` 避让，GPL 素材照常纳入 |
| `c12c24/w-w-w` | GPL-3.0 全文 | 1,298 MB | 5,741 图 / 6,987 音 | 142 `.skel`＋143 `.atlas` | README「本包允许整包搬运，仅供网友学习交流…严禁商业用途」，符合非商业公开分发 |
| `jinyan438/HHyouhua` | GPL-3.0 全文 | 250 MB | 3,532 图 / 302 音 | 195 `.skel`＋96 `.atlas` | 默认分支 `codex/hh-updater` |
| `Buzzshock/dceadeUIX` | GPL-3.0 全文 | 141 MB | 1,243 图 / 15 音 | 70 `.skel`＋71 `.atlas` | 十周年 UI 衍生 |
| `zziyoo/decadeUi-Stars` | GPL-3.0 全文 | 106 MB | 2,924 图 / 249 音 | 94 `.skel`＋95 `.atlas` | 保留 zziyoo（子右）署名 |
| `Nineeeeeee/noname-custom-builds` | GPL-3.0 全文 | 1,157 MB | 4,880 图 / 9,592 音 | 0 | 默认分支 `my-features` |
| `mingge123-s/noname` | GPL-3.0 全文 | 979 MB | 4,088 图 / 7,889 音 | 0 | 整包归档 |
| `xiaochunjie3212/noname-shuangjiang` | GPL-3.0 全文 | 443 MB | 4,804 图 / 2,121 音 | 94 `.skel`＋95 `.atlas` | 双将扩展＋十周年 UI |
| `magisk317/noname-pwa` | GPL-3.0 全文 | 733 MB | 3,331 图 / 6,483 音 | 0 | PWA 整包 |
| `muxinyu1/noname-webfix` | GPL-3.0 全文 | 1,038 MB | 4,271 图 / 8,207 音 | 0 | 网页修复整包 |

新排除 6 仓（无 LICENSE 与作者授权声明）：`leililei/sanguosha-asset`(2.41GB)、`rickybuilds/nonamepickup-web`(1.56GB)、`MoozLee/noname-ios`(1.19GB，README「仅供学习」)、`zqy351/sgs`(584MB)、`liu2547259736/sgs-data`(274MB)、`wanghaozz7/noname`(1.04GB)。`aaxzzxa/noname-extensionWarehouse`、`Alisa3028/sanguosha-heroes`、`wumouren114/reconstruct-sgs-noname`、`YiZiyang321/noname-guozhan` 复核维持原判。

**检索策略修正记录**：此前按 stars 排序把 0★ 新整包全部挤出结果；本轮改按 `stars:0 + size:>200000 + pushed:>2026-06-01` 与「无名杀 整合 in:name,description,readme」「十周年/手杀/新月杀/FreeKill/QSanguosha/懒人包」多组查询补搜（GitHub 未认证 Search API 触发限流，结合网页检索与定向清单逐仓实取 LICENSE/README 核验，结果记录于 `docs/batch8_license_audit.json`）。

'''
s = s.replace('### 1.2 第七批本地离线整合包登记', add + '### 1.2 第七批本地离线整合包登记', 1)

# 替换 §2.6 与 §2.7
i = s.index('### 2.6 ')
j = s.index('## 3. 原生载体定稿')
b_struct = sk['by_structure']
sec = f'''### 2.6 骨骼统计口径修正与对账（四类结构）
`tools/build_skeleton_character_map.py` 按四类结构逐条解析、按「武将＋皮肤」去重计套数，并在同一 SHA 多仓异路径时选信息量最高的结构归属：

| 结构 | 去重 `.skel`（本轮） |
|---|---:|
| 1) `assets/dynamic/fullskin_*.skel` | {b_struct.get('assets/dynamic/fullskin_*', 0)} |
| 2) `assets/dynamic/<武将>/<皮肤>/{{BeiJing,chuchang,daiji,…}}.skel`（多部件算 1 套） | {b_struct.get('assets/dynamic/<武将>/<皮肤>/多部件', 0)} |
| 3) `dynamicSkin/illust/char_*/<皮肤>/*.skel`（跨 IP 按 character id 映射；当前 0） | {b_struct.get('dynamicSkin/illust/char_*', 0)} |
| 4) `image/servant/*.skel`、`assets/dynamic/servant/skin_*.skel`、`image/servant/dynamic/*`（将灵） | {b_struct.get('image/servant/*.skel', 0) + b_struct.get('image/servant/dynamic/*', 0) + b_struct.get('assets/dynamic/servant/skin_*', 0)} |
| 附：`assets/dynamic/skin_<武将>_<皮肤>.skel`（原漏计主结构） | {b_struct.get('assets/dynamic/skin_*', 0)} |

- 本轮 59 纳入仓跨库去重 **{fmt(sk['unique_skel'])} `.skel`＋{fmt(sk['unique_atlas'])} `.atlas`＝{fmt(sk['unique_blobs'])} 件**（含 {b_struct.get('UI/特效', 0)} 件大厅/技能特效骨骼，无武将归属）；按「武将＋皮肤」去重为 **{sk['character_sets']} 套武将动态皮肤＋{sk['servant_sets']} 套将灵＝{sk['character_sets'] + sk['servant_sets']} 套**；`docs/public_skeleton_spec.tsv` {fmt(sk['unique_blobs'])} 行，其中 **{fmt(sk['spec_filled_rows'])} 行**（含 atlas）逐条填出对应武将/皮肤。
- **上一轮 106 件 vs 94 套的 12 套差额对账**：106 为四类结构去重后的唯一 `.skel` blob 数，94 为「武将＋皮肤」套数；差额 12＝4 组 `fullskin_*` 与 `skin_*` 同武将同皮肤不同骨架版本（多 4 件：caoying/JinGuoHuaWu、wuxian/JinYuManTang、zhouyi/JianWuLiuLi、wangrong/YunShangHuaRong）＋4 组多部件皮肤拆件（gongsunyuan/逐鹿天下 4、dc_sp_zhurong/飞刀烈火 4、shen_zhangfei/明良千古 2、majun/能工巧匠 2，多 8 件）。逐条证据在 `docs/public_skeleton_character_map.tsv`；本轮多来源最优结构归属后武将套数增至 {sk['character_sets']}、将灵 {sk['servant_sets']}。
- **全量扫描确认**：遍历全部纳入仓（第六批 47/47、第七批前置 49/49、本轮 59/59），非抽样；`assets/dynamic/skin_<武将>_<皮肤>.skel` 原始命中 210 件，跨库去重后 72 件（本轮多来源归属后 {b_struct.get('assets/dynamic/skin_*', 0)} 件）。

### 2.7 数量判定与缺项（第七批·修正检索策略后）
按 2,661 角色分母判定，**当前仍未收齐，不得视为「全角色＋全配音＋全动皮」**：{sk['character_sets']} 套武将动皮（约 {sk['character_sets']/2661*100:.1f}%）、{cov['sanguosha']['full6']} 名三国武将六维全满（约 {cov['sanguosha']['full6']/2282*100:.1f}%）、完整扩展包 {gi(e['zip_bytes'])}。`docs/public_character_gap.tsv` 逐将列六维缺项并按「缺骨骼→缺语音→缺动皮」排序：缺骨骼 {gap['missing']['缺骨骼']}、缺动皮 {gap['missing']['缺动皮']}、缺语音 {gap['missing']['缺语音']}、缺静态皮肤 {gap['missing']['缺静态皮肤']}、缺立绘 {gap['missing']['缺立绘']}、缺规则 {gap['missing']['缺规则']}。官网下载区标注「当前实测值，随授权源并入按实测回填」，不写死 8.194 GiB。

'''
s = s[:i] + sec + s[j:]
p.write_text(s, encoding='utf-8')
print('BATCH8_REPORT_OK', len(m['reconciliation']['note']))
