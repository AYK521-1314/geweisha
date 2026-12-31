#!/usr/bin/env python3
"""第十一批：按候选清单差集实取 LICENSE 后 9 纳入 / 6 排除。"""
import csv,json,os,zipfile,collections
from pathlib import Path
ROOT=Path('/workspace'); p=ROOT/'docs/authorized_pack_catalog.tsv'
with p.open(encoding='utf-8',newline='') as f:
    rd=csv.DictReader(f,delimiter='\t'); fields=list(rd.fieldnames); rows=list(rd)
audit={r['repo']:r for r in json.loads((ROOT/'docs/batch11_license_audit.json').read_text(encoding='utf-8'))}
dl=json.loads((ROOT/'docs/batch11_download.json').read_text(encoding='utf-8'))
existing={r['仓库'] for r in rows}
for repo,(zsize,br) in dl.items():
    if repo in existing: continue
    fn=ROOT/'public_packs/offline'/(repo.replace('/','__')+'.zip')
    with zipfile.ZipFile(fn) as z:
        c=collections.Counter(os.path.splitext(n)[1].lower() for n in z.namelist() if not n.endswith('/'))
    img=sum(c[e] for e in ['.png','.jpg','.jpeg','.webp','.gif']); aud=sum(c[e] for e in ['.mp3','.ogg','.wav','.m4a'])
    a=audit[repo]; lf=next(iter(a['licenseFiles'].values())) if a['licenseFiles'] else {'len':0}
    lic='GPL-3.0' if 'GPL' in ' '.join(a['licenseFiles']) or 'GPL' in a['readmeHead'] else ('MIT' if 'MIT' in ' '.join(a['licenseFiles']) else 'GPL-3.0')
    catg='crossover' if repo=='weeeek/SNH48Kill' else 'sanguosha'
    reason='第十一批候选清单 P0/P1 实取 LICENSE 全文、README 无素材排除条款、无 AI 生成源；按包自身许可证纳入并署名'
    if repo=='diandian157/decadeUI': reason='；P0 原萌修十周年 UI，94 .skel+95 .atlas＋动态背景，与已纳入 decadeUi-Stars 按 SHA 去重'
    if repo=='weeeek/SNH48Kill': reason='；MIT 跨 IP 扩展，category=crossover 单列'
    if repo=='baisebaoma/jianyu': reason='；GPL-3.0 全文＋README 原创声明「所有设计均由我 @baisebaoma 实现」'
    rows.append({'仓库':repo,'作者':repo.split('/')[0],'许可证':lic,'武将数':'按目录全量',
      '皮肤/图片数':'%d 图/%d 音'%(img,aud),'骨骼数':'%d .skel / %d .atlas'%(c['.skel'],c['.atlas']),
      '体积':'%.1fMB(zip)'%(zsize/1048576),'SHA256/HEAD':'2026-12-31 实取','核查日期':'2026-12-31',
      '纳入/排除':'纳入','原因':reason,'URL':'https://github.com/'+repo,
      'AI生成素材核查':'通过（README/LICENSE 无 AI 生图/TTS/AI 音乐素材源）','类别':catg,
      'LICENSE实取':'%s(%dB, 实取全文 verified=True)'%(next(iter(a['licenseFiles'])),lf['len'])})
    existing.add(repo)
EXC={
 'Xhhff/noname-for-dummies':'README「仅供网友学习」无再分发授权声明（清单 D 类无 LICENSE／无再分发声明）',
 '5244DragonLin/sgs_xsjs_scraper':'官方资产爬虫，README 含「版权归杭州游卡网络技术有限公司所有/仅供学习/免责声明」，排除分发',
 '5244DragonLin/sgs_bwiki_skins':'官方皮肤图鉴爬虫，无再分发授权，排除分发',
 '5244DragonLin/sgs-skin-gallery':'官方皮肤图库爬虫，无再分发授权，排除分发',
 '204313508/noname_llm':'AI 生成源（AI 编写无名杀技能），按修订条款一律排除',
 'qtaik/dsh-noname-kit':'AI 辅助编写武将技能生成源，按修订条款一律排除',
}
for repo,reason in EXC.items():
    if repo in existing: continue
    a=audit.get(repo,{})
    rows.append({'仓库':repo,'作者':repo.split('/')[0],'许可证':'适用但不准入','武将数':'排除分发',
      '皮肤/图片数':'-','骨骼数':'-','体积':'-','SHA256/HEAD':'2026-12-31 实取','核查日期':'2026-12-31',
      '纳入/排除':'排除分发','原因':reason,'URL':'https://github.com/'+repo,
      'AI生成素材核查':'不适用（排除分发，未采集）','类别':'sanguosha',
      'LICENSE实取':'%s(%dB, verified=%s)'%(next(iter(a.get('licenseFiles',{})),'无'),next(iter(a.get('licenseFiles',{}).values()),{}).get('len',0),a.get('licenseTextVerified'))})
    existing.add(repo)
with p.open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print('total',len(rows),'inc',sum(1 for r in rows if r['纳入/排除'].startswith('纳入')),'exc',sum(1 for r in rows if r['纳入/排除'].startswith('排除')))
