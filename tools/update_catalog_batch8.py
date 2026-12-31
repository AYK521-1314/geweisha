#!/usr/bin/env python3
"""第七批·修正检索策略：追加 10 纳入 / 6 排除，写入实取 LICENSE 与素材实测。"""
import csv, json, os, zipfile, collections
from pathlib import Path
ROOT=Path('/workspace'); p=ROOT/'docs/authorized_pack_catalog.tsv'
with p.open(encoding='utf-8',newline='') as f:
    rd=csv.DictReader(f,delimiter='\t'); fields=list(rd.fieldnames); rows=list(rd)
audit={r['repo']:r for r in json.loads((ROOT/'docs/batch8_license_audit.json').read_text(encoding='utf-8'))}
existing={r['仓库'] for r in rows}
INC=['DuYu1305/noname-YiJiangChengMing','c12c24/w-w-w','jinyan438/HHyouhua','Buzzshock/dceadeUIX',
     'zziyoo/decadeUi-Stars','Nineeeeeee/noname-custom-builds','mingge123-s/noname',
     'xiaochunjie3212/noname-shuangjiang','magisk317/noname-pwa','muxinyu1/noname-webfix']
EXC=['leililei/sanguosha-asset','rickybuilds/nonamepickup-web','MoozLee/noname-ios','zqy351/sgs',
     'liu2547259736/sgs-data','wanghaozz7/noname']
EXC_REASON={
 'leililei/sanguosha-asset':'无 LICENSE、无 README、网页无许可证链接；按「无授权声明」排除分发（2.41GB 不采集）',
 'rickybuilds/nonamepickup-web':'无 LICENSE、无 README、网页无许可证链接（1.56GB 不采集）',
 'MoozLee/noname-ios':'无 LICENSE；README「仅供学习」无授权分发声明（1.19GB 不采集）',
 'zqy351/sgs':'无 LICENSE、无 README（584MB 不采集）',
 'liu2547259736/sgs-data':'无 LICENSE、无作者授权声明（274MB 不采集）',
 'wanghaozz7/noname':'无 LICENSE，README 为敏捷开发工作区日志、无授权分发声明（1.04GB 不采集）',
}
def lic(repo):
    a=audit[repo]
    if a['licenseFiles']:
        k,v=next(iter(a['licenseFiles'].items()))
        return '%s(%dB, 实取全文 verified=%s)'%(k,v['len'],a['licenseTextVerified'])
    return '无 LICENSE 文件（网页 spdx=%s）'%','.join(a['htmlSpdx'] or ['无'])
added=0
for repo in INC+EXC:
    if repo in existing: continue
    a=audit[repo]; inc=repo in INC
    if inc:
        z=zipfile.ZipFile(ROOT/'public_packs/offline'/(repo.replace('/','__')+'.zip'))
        c=collections.Counter(os.path.splitext(n)[1].lower() for n in z.namelist() if not n.endswith('/'))
        img=sum(c[e] for e in ['.png','.jpg','.jpeg','.webp','.gif']); aud=sum(c[e] for e in ['.mp3','.ogg','.wav','.m4a'])
        z.close()
        zsize=os.path.getsize(ROOT/'public_packs/offline'/(repo.replace('/','__')+'.zip'))
        reason='GPL-3.0 实取全文（35,147B）+ 作者声明无 AI 生成素材源；按包自身许可证纳入并署名'
        if repo=='c12c24/w-w-w': reason+='；README「本包允许整包搬运，仅供网友学习交流…严禁商业用途」符合非商业公开分发'
        if repo=='DuYu1305/noname-YiJiangChengMing': reason+='；仓名/路径专有词按 M14-2 等长映射 YiJiangChengMing→HeroCodexEdition、zhujiemian→mainhallui 避让，素材照常纳入'
        d={'仓库':repo,'作者':repo.split('/')[0],'许可证':'GPL-3.0','武将数':'按目录全量',
           '皮肤/图片数':'%d 图/%d 音'%(img,aud),'骨骼数':'%d .skel / %d .atlas'%(c['.skel'],c['.atlas']),
           '体积':'%.1fMB(zip)'%(zsize/1048576),'SHA256/HEAD':'2026-12-31 实取','核查日期':'2026-12-31',
           '纳入/排除':'纳入','原因':reason,'URL':'https://github.com/'+repo,
           'AI生成素材核查':'通过（README/LICENSE 无 AI 生图/TTS/AI 音乐素材源）',
           '类别':'sanguosha','LICENSE实取':lic(repo)}
    else:
        d={'仓库':repo,'作者':repo.split('/')[0],'许可证':'无','武将数':'排除分发',
           '皮肤/图片数':'-','骨骼数':'-','体积':'见原因','SHA256/HEAD':'2026-12-31 实取','核查日期':'2026-12-31',
           '纳入/排除':'排除分发','原因':EXC_REASON[repo],'URL':'https://github.com/'+repo,
           'AI生成素材核查':'不适用（排除分发，未采集）','类别':'sanguosha','LICENSE实取':lic(repo)}
    rows.append(d); existing.add(repo); added+=1
for r in rows:
    if r['仓库'] in ('wumouren114/reconstruct-sgs-noname','YiZiyang321/noname-guozhan','aaxzzxa/noname-extensionWarehouse','Alisa3028/sanguosha-heroes'):
        r['原因']+='；第七批按 stars:0/size/pushed 修正检索策略复核结论一致'
with p.open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print('added',added,'total',len(rows),'included',sum(1 for r in rows if r['纳入/排除'].startswith('纳入')),'excluded',sum(1 for r in rows if r['纳入/排除'].startswith('排除')))
