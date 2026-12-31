#!/usr/bin/env python3
import json, subprocess
from pathlib import Path
ROOT=Path('/workspace')
for t in ['tools/update_reports_batch6.py','tools/patch_reports_batch7.py','tools/update_reports_batch8.py']:
    subprocess.run(['python3',t],cwd=str(ROOT),check=True,stdout=subprocess.DEVNULL)
p=ROOT/'docs/public_asset_size_report.md'
s=p.read_text(encoding='utf-8')
s=s.replace('含 M14-1 第二～六批补采','含 M14-1 第二～七批补采')
s=s.replace('`类别` 列：`sanguosha` 53 纳入 / 34 排除，`crossover` 6 纳入 / 8 排除）',
            '`类别` 列：`sanguosha` 53 纳入 / 34 排除，`crossover` 6 纳入 / 8 排除，`offline_bundle` 2 排除登记）')
s=s.replace('`docs/batch5_license_audit.json`、`docs/batch6_license_audit.json`',
            '`docs/batch5_license_audit.json`、`docs/batch6_license_audit.json`、`docs/batch7_license_audit.json`、`docs/batch8_license_audit.json`')
i=s.index('| 批次 | 新增纳入 | 累计纳入 | 累计排除 | 说明 |'); j=s.index('\n### 1.1',i)
s=s[:i]+'''| 批次 | 新增纳入 | 累计纳入 | 累计排除 | 说明 |
|---|---:|---:|---:|---|
| 首批 | 11 | 11 | 3 | 本体与核心扩展 |
| 二批 | 4 | 15 | 11 | 含 Ykinya/noname（仅规则代码，L99 媒体排除） |
| 三批 | 4 | 19 | 13 | 手杀大厅 4 主题（默认风格）、zziyoo/decadeUI、decadeUI--mx、10thjl；排除 AI 生成 |
| 四批 | 0 | 19 | 15 | 大体积无授权候选维持排除 |
| 五批 | 21 | 40 | 28 | 17 个 GB 级仓＋第四批 7 仓＋跨 IP 13 仓；跨 IP 6 仓纳入 |
| 六批 | 7 | 47 | 34 | 16 仓实取 LICENSE 复核：i-m-ytmz/noname_Galextension(MIT) 等 7 仓纳入；Tipx-L、ZhuYing 全量复核一致 |
| 七批前置（数量判定与定向补采） | 2（仅代码层） | 49 | 38（含 2 离线整合包登记） | Mogara/QSanguosha、02berry 仅代码层纳入；lucky-lele/sgshow、kaminari-zero/noname-ts 排除；夜雨/倘若离线源登记 |
| **七批·修正检索策略与整包补采** | **10（全量归档）** | **59** | **44** | 改按 `stars:0 + size:>200000 + pushed:>2026-06-01` 与多组关键词补搜；10 仓 GPL 整包纳入，6 仓无 LICENSE 排除 |
'''+s[j:]
s=s.replace('| 59 纳入仓 zip 离线库 | 36,361,696,928 | 六批落盘（含 4 个 GB 级第六批新仓） |',
            '| 59 纳入仓 zip 离线库 | 36,361,696,928 | 七批·修正检索策略后落盘（含 DuYu1305 4.35GB 等 10 个整包） |')
p.write_text(s,encoding='utf-8')
# manifest 文案
mp=ROOT/'docs/site/download_manifest.json'; m=json.loads(mp.read_text(encoding='utf-8'))
m['reconciliation']['note']=m['reconciliation']['note'].replace('五批补采后','七批·修正检索策略后')
m['policy']='按 M14-1 导入后跨库 blob SHA256 去重实测回填；随授权源并入按实测回填，不写死 8.194 GiB、不隐藏差额'
mp.write_text(json.dumps(m,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
# 合规报告附记
c=ROOT/'docs/m14_2_compliance_report.md'; t=c.read_text(encoding='utf-8')
t=t.replace('79 套武将动皮（约 3.0%）、52 名六维全满（约 2.3%）','92 套武将动皮（约 3.5%）、73 名三国武将六维全满（约 3.2%）')
t=t.replace('第七批 17 仓实取 LICENSE：','第七批前置 17 仓实取 LICENSE：')
t=t.replace('`tools/verify_public_dist_packs.py` 逐条目复核本体 26,159 条＋扩展 52,655 条均 0 命中',
            '`tools/verify_public_dist_packs.py` 逐条目复核两包全部条目均 0 命中')
c.write_text(t,encoding='utf-8')
# 零残留报告补充
z=ROOT/'docs/public_zero_residue_report.md'
s2=z.read_text(encoding='utf-8')
s2+='\n补充（第七批·修正检索策略后）：打包阶段补检 `.skel` 二进制内嵌中文专有文本并剔除 34 件；`tools/verify_public_dist_packs.py` 逐条目复核本体 36,037 条与扩展 77,665 条，路径/SHA-CRC/文本 **0 命中**（`docs/public_dist_pack_scan.json`，`DIST_SCAN_OK`）。\n'
z.write_text(s2,encoding='utf-8')
print('FINAL_OK')
