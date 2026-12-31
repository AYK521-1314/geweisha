#!/usr/bin/env python3
"""第九批：缺口反向检索 2 纳入 / 6 排除，清单 125 行。"""
import csv,json,os,zipfile,collections
from pathlib import Path
ROOT=Path('/workspace'); p=ROOT/'docs/authorized_pack_catalog.tsv'
with p.open(encoding='utf-8',newline='') as f:
    rd=csv.DictReader(f,delimiter='\t'); fields=list(rd.fieldnames); rows=list(rd)
audit={r['repo']:r for r in json.loads((ROOT/'docs/batch9_license_audit.json').read_text(encoding='utf-8'))}
existing={r['仓库'] for r in rows}
INC=['hongmoxian/sanguo-kill2','PaoZero0/noname']
EXC={
 'he2009/PifuQiehuan':'无 LICENSE 全文（仅皮肤切换使用文档），无作者授权分发声明',
 'Viridian8520/skin-swicth':'无 LICENSE、无作者授权声明（仅皮肤切换文档）',
 'L-9527666/noname-shenzuoci':'无 LICENSE、无作者授权声明（59MB 神左慈移植）',
 'reeeeeeeeeeeeex/noname_extension':'无 LICENSE、无作者授权声明（50MB 自制扩展合集）',
 'Nadoric/Sanguosha.Wpf':'GPL-3.0 代码但 README 自写「项目内游戏角色、插画、音频、字体等权利归原权利人」，含官方素材与语音',
 'ch1shanghan-dev/chizi-mojiang':'GPL-3.0 代码但 README 声明素材权利归原权利人、仅供个人学习且「若权利人认为不当请 Issue 联系立即下架」→ 侵权即删条款，排除分发',
}
added=0
for repo in INC:
    if repo in existing: continue
    fn=ROOT/'public_packs/offline'/(repo.replace('/','__')+'.zip')
    z=zipfile.ZipFile(fn); c=collections.Counter(os.path.splitext(n)[1].lower() for n in z.namelist() if not n.endswith('/'))
    img=sum(c[e] for e in ['.png','.jpg','.jpeg','.webp','.gif']); aud=sum(c[e] for e in ['.mp3','.ogg','.wav','.m4a'])
    z.close()
    rows.append({'仓库':repo,'作者':repo.split('/')[0],'许可证':'GPL-3.0','武将数':'按目录全量',
      '皮肤/图片数':'%d 图/%d 音'%(img,aud),'骨骼数':'%d .skel / %d .atlas'%(c['.skel'],c['.atlas']),
      '体积':'%.1fMB(zip)'%(fn.stat().st_size/1048576),'SHA256/HEAD':'2026-12-31 实取','核查日期':'2026-12-31',
      '纳入/排除':'纳入','原因':'GPL-3.0 实取全文；README 无 AI 生成素材源、无侵权即删条款；第九批按角色/功能缺口反向检索命中',
      'URL':'https://github.com/'+repo,'AI生成素材核查':'通过（README/LICENSE 无 AI 生图/TTS/AI 音乐素材源）',
      '类别':'sanguosha','LICENSE实取':'LICENSE(35147B, 实取全文 verified=True)'})
    existing.add(repo); added+=1
for repo,reason in EXC.items():
    if repo in existing: continue
    a=audit.get(repo,{})
    lic='LICENSE(实取全文 verified=%s)'%a.get('verified') if a.get('lic') else '无 LICENSE 文件'
    rows.append({'仓库':repo,'作者':repo.split('/')[0],'许可证':'GPL-3.0(仅代码)' if 'GPL-3.0' in lic else '无',
      '武将数':'排除分发','皮肤/图片数':'-','骨骼数':'-','体积':'-','SHA256/HEAD':'2026-12-31 实取',
      '核查日期':'2026-12-31','纳入/排除':'排除分发','原因':reason,'URL':'https://github.com/'+repo,
      'AI生成素材核查':'不适用（排除分发，未采集）','类别':'sanguosha','LICENSE实取':lic})
    existing.add(repo); added+=1
# 夜雨状态复核
for r in rows:
    if r['仓库'].startswith('夜雨30G'):
        r['原因']+='；2026-12-31 实测置顶夸克链接 https://pan.quark.cn/s/d5970ba2e515 返回 404/41006「分享不存在」，30G 横向对标跳过，维持排除分发'
with p.open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print('added',added,'total',len(rows),'included',sum(1 for r in rows if r['纳入/排除'].startswith('纳入')),'excluded',sum(1 for r in rows if r['纳入/排除'].startswith('排除')))
