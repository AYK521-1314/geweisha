#!/usr/bin/env python3
"""第七批报告补充：数量判定、106 vs 94 对账、47/49 仓全量扫描确认、缺项清单与离线整合包登记。"""
import json
from pathlib import Path
ROOT = Path('/workspace')
sk = json.loads((ROOT / 'docs/public_skeleton_character_summary.json').read_text(encoding='utf-8'))
extgi = json.loads((ROOT / 'docs/site/download_manifest.json').read_text(encoding='utf-8'))['packs']['ext']['zip_bytes'] / 1073741824
gap = json.loads((ROOT / 'docs/public_character_gap_summary.json').read_text(encoding='utf-8'))
cov = json.loads((ROOT / 'docs/public_character_coverage_summary.json').read_text(encoding='utf-8'))
cat_n = sum(1 for _ in (ROOT / 'docs/authorized_pack_catalog.tsv').open(encoding='utf-8')) - 1

p = ROOT / 'docs/public_asset_size_report.md'
s = p.read_text(encoding='utf-8')
s = s.replace('## 1. 全量采集实测（六批累计', '## 1. 全量采集实测（七批累计')
s = s.replace('| **六批** | **7** | **47** | **34** |', '| 六批 | 7 | 47 | 34 |')
add1 = f'''| **七批** | **2（仅代码层）** | **49** | **38**（含 2 离线整合包登记） | 17 仓实取 LICENSE 复核：Mogara/QSanguosha（GPL-3.0 代码层；素材 CC BY-NC-ND 4.0 排除）、02berry/sanguosha-assistant-legacy（MIT 代码层；29,109 png 排除）新纳入；lucky-lele/sgshow、kaminari-zero/noname-ts 新排除；9 仓维持排除、5 跨 IP 仓复核一致；夜雨/倘若 30G 级整合包作为本地离线源登记 |

### 1.2 第七批本地离线整合包登记（仅目录清单与声明分层）
`docs/offline_bundle_registry.tsv` 与 `docs/authorized_pack_catalog.tsv` 中的 `offline_bundle` 类别登记两个 30G 级本地离线源，**不整包进 Git、不进官网下载包**：
- **夜雨 30G 懒人包**（约 30GB，夸克网盘 `pan.quark.cn/s/8e8f20dc729b`，B 站 `BV1nV2KzDELj`）：转载页写明「由 @夜雨触花开- 整理提供，侵权即删」。分层：上游无名杀 GPL 代码可溯源比对；手杀/十周年官方美术、配音与第三方扩展混装无逐包授权 → 素材层一律排除分发。
- **倘若懒人包**（3.32GB，`com.noname.tangruo.plus`）：基于开源无名杀框架整合，内置手杀/十周年/DIY 扩展、动皮与语音，「资源来自网络」、无逐包许可证 → 素材层一律排除分发。

'''
s = s.replace('### 1.1 第六批 7 个新纳入仓', add1 + '### 1.1 第六批 7 个新纳入仓', 1)
s = s.replace('`docs/authorized_pack_catalog.tsv` 共 **81 行**（`类别` 列：`sanguosha` 41 纳入 / 26 排除，`crossover` 6 纳入 / 8 排除）',
              '`docs/authorized_pack_catalog.tsv` 共 **%d 行**（`类别` 列：`sanguosha` 43 纳入 / 28 排除，`crossover` 6 纳入 / 8 排除，`offline_bundle` 2 排除登记）' % cat_n)

# 2.6 追加两处对账说明
anchor = '### 2.7 '
if anchor not in s:
    add26 = f'''
**两处账核对（第六批复核确认）**：
- **106 件 `.skel` vs 94 套**：106 为四类结构去重后的**唯一 `.skel` blob 数**，94 为按「武将＋皮肤」去重后的**套数**；差额 12 来自 8 个一对多归属：4 组 `fullskin_*` 与 `skin_*` 为同一武将同一皮肤的不同骨架版本（`caoying/JinGuoHuaWu`、`wuxian/JinYuManTang`、`zhouyi/JianWuLiuLi`、`wangrong/YunShangHuaRong`，各多 1 件＝4），另 4 组多部件皮肤拆成多件 `.skel`（`gongsunyuan/逐鹿天下` 4 件、`dc_sp_zhurong/飞刀烈火` 4 件、`shen_zhangfei/明良千古` 2 件、`majun/能工巧匠` 2 件，多出 3＋3＋1＋1＝8）。4＋8＝12，完全对平；逐条证据见 `docs/public_skeleton_character_map.tsv`。
- **全量扫描确认**：`tools/build_skeleton_character_map.py` 遍历 `docs/authorized_pack_catalog.tsv` 中**全部纳入仓**（第六批 47/47、第七批 49/49），非抽样；`assets/dynamic/skin_<武将>_<皮肤>.skel` 原始命中 210 件（dummies 71＋Ethereal 71＋Tipx-L 68），跨库 blob 去重后 72 件，是此前漏计的主结构。

### 2.7 数量判定与缺项（第七批）
按 2,661 角色分母判定，**当前远未收齐，不得视为「全角色＋全配音＋全动皮」**：79 套武将动皮（约 3.0%）、52 名三国武将六维全满（约 2.3%）、扩展包 {extgi:.3f} GiB。`docs/public_character_gap.tsv` 逐将列六维缺项并按「缺骨骼→缺语音→缺动皮」排序，`docs/public_character_gap_summary.json` 汇总缺项：缺骨骼 {gap['missing']['缺骨骼']}、缺动皮 {gap['missing']['缺动皮']}、缺语音 {gap['missing']['缺语音']}、缺静态皮肤 {gap['missing']['缺静态皮肤']}、缺立绘 {gap['missing']['缺立绘']}、缺规则 {gap['missing']['缺规则']}。官网下载区标注「当前实测值，随授权源并入按实测回填」，不写死 20G、不隐藏缺口。
'''
    s = s.replace('## 3. 原生载体定稿', add26 + '## 3. 原生载体定稿', 1)
p.write_text(s, encoding='utf-8')

pc = ROOT / 'docs/m14_2_compliance_report.md'
t = pc.read_text(encoding='utf-8')
t += '''
## 附：第七批数量判定与对账（2026-12-31）
- 106 件去重 `.skel` 与 94 套差额 12：4 组 `fullskin_*`/`skin_*` 同武将同皮肤多版本＋4 组多部件皮肤拆件 8 件；47/49 纳入仓 `assets/dynamic/skin_<武将>_<皮肤>.skel` 全量扫描（原始 210，去重 72），非抽样。
- 按 2,661 角色分母：79 套武将动皮（约 3.0%）、52 名六维全满（约 2.3%），**未收齐**；逐将缺项见 `docs/public_character_gap.tsv`。
- 第七批 17 仓实取 LICENSE：代码层新增 Mogara/QSanguosha（GPL-3.0）、02berry（MIT），素材层按包自身声明全排；lucky-lele/sgshow、kaminari-zero/noname-ts 排除；夜雨/倘若 30G 级整合包作为本地离线源登记（`docs/offline_bundle_registry.tsv`），不进 Git/官网。
'''
pc.write_text(t, encoding='utf-8')
print('PATCH_OK')
