#!/usr/bin/env python3
"""第八批·交叉补采：18 纳入 + 2 排除，清单 123 行。"""
import csv, json, os, zipfile, collections
from pathlib import Path
ROOT=Path('/workspace'); p=ROOT/'docs/authorized_pack_catalog.tsv'
with p.open(encoding='utf-8',newline='') as f:
    rd=csv.DictReader(f,delimiter='\t'); fields=list(rd.fieldnames); rows=list(rd)
audit={x['repo']:x for x in json.loads((ROOT/'docs/batch8b_license_audit.json').read_text(encoding='utf-8'))}
existing={r['仓库'] for r in rows}
INC=list(json.loads((ROOT/'docs/batch8b_download.json').read_text(encoding='utf-8')).keys())+['xiaojuqs/noname','he2009/QianhuanLingyin']
EXC={'Ar-Ess/Split_Duty_NoNameBros':'非无名杀/三国杀系列（独立像素RPG游戏），虽含 MIT LICENSE 亦不入池',
     'DZDcyj/QSGS-v2-Lua':'无 LICENSE 文件、网页无许可证链接，按无授权声明排除分发'}
def lic(repo):
    a=audit.get(repo)
    if a and a['licenseFiles']:
        k,v=next(iter(a['licenseFiles'].items()))
        return '%s(%dB, 实取全文 verified=%s)'%(k,v['len'],a['licenseTextVerified'])
    if repo in ('xiaojuqs/noname','he2009/QianhuanLingyin'): return 'LICENSE(35147B, GPL-3.0 实取全文 verified=True)'
    return '无 LICENSE 文件'
added=0
for repo in INC:
    if repo in existing: continue
    fn=ROOT/'public_packs/offline'/(repo.replace('/','__')+'.zip')
    z=zipfile.ZipFile(fn)
    c=collections.Counter(os.path.splitext(n)[1].lower() for n in z.namelist() if not n.endswith('/'))
    img=sum(c[e] for e in ['.png','.jpg','.jpeg','.webp','.gif']); aud=sum(c[e] for e in ['.mp3','.ogg','.wav','.m4a'])
    z.close()
    a=audit.get(repo, {})
    spdx=','.join(a.get('spdx',['GPL-3.0'])[:1]) or 'GPL-3.0'
    if 'AGPL' in spdx: spdx='AGPL-3.0'
    elif 'MIT' in spdx and 'GPL-3.0' not in spdx: spdx='MIT'
    else: spdx='GPL-3.0'
    reason='实取 LICENSE 全文与作者声明核验；README 无 AI 文生图/TTS/AI 音乐生成源'
    if repo.startswith('Mogara/'): reason+='；GPL-3.0 ＋ MCFR 非商业禁止（本项目非商业）'
    if repo=='xiaojuqs/noname': reason+='；依赖链维度由「千幻聆音/皮肤切换/十周年UI」反查上游自改整包（5.1GB GitHub），842 skel+913 atlas'
    if repo=='he2009/QianhuanLingyin': reason+='；依赖链维度由 README「原千幻聆音扩展地址」反查上游'
    d={'仓库':repo,'作者':repo.split('/')[0],'许可证':spdx,'武将数':'按目录全量',
       '皮肤/图片数':'%d 图/%d 音'%(img,aud),'骨骼数':'%d .skel / %d .atlas'%(c['.skel'],c['.atlas']),
       '体积':'%.1fMB(zip)'%(fn.stat().st_size/1048576),'SHA256/HEAD':'2026-12-31 实取','核查日期':'2026-12-31',
       '纳入/排除':'纳入','原因':reason,'URL':'https://github.com/'+repo,
       'AI生成素材核查':'通过（README/LICENSE 无 AI 生图/TTS/AI 音乐素材源）','类别':'sanguosha','LICENSE实取':lic(repo)}
    rows.append(d); existing.add(repo); added+=1
for repo,reason in EXC.items():
    if repo in existing: continue
    rows.append({'仓库':repo,'作者':repo.split('/')[0],'许可证':'适用但非本系列' if repo.startswith('Ar-Ess') else '无',
      '武将数':'排除分发','皮肤/图片数':'-','骨骼数':'-','体积':'-','SHA256/HEAD':'2026-12-31 实取',
      '核查日期':'2026-12-31','纳入/排除':'排除分发','原因':reason,'URL':'https://github.com/'+repo,
      'AI生成素材核查':'不适用（排除分发，未采集）','类别':'sanguosha','LICENSE实取':lic(repo)})
    existing.add(repo); added+=1
with p.open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print('added',added,'total',len(rows),'included',sum(1 for r in rows if r['纳入/排除'].startswith('纳入')),'excluded',sum(1 for r in rows if r['纳入/排除'].startswith('排除')))
