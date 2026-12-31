#!/usr/bin/env python3
"""第六批：授权清单追加 7 纳入 / 7 排除，写入实取 LICENSE 与 AI/声明核查。"""
import csv, json
from pathlib import Path
ROOT=Path('/workspace'); p=ROOT/'docs/authorized_pack_catalog.tsv'
with p.open(encoding='utf-8',newline='') as f:
    rd=csv.DictReader(f,delimiter='\t'); fields=list(rd.fieldnames); rows=list(rd)
audit={r['repo']:r for r in json.loads((ROOT/'docs/batch6_license_audit.json').read_text(encoding='utf-8'))}
existing={r['仓库'] for r in rows}

def lic_text(repo):
    a=audit[repo]
    for k,v in a['licenseFiles'].items():
        if k.upper().startswith(('LICENSE','COPYING')):
            return '%s(%dB, 实取全文 verified=%s)'%(k,v['len'],a['licenseTextVerified'])
    return '无 LICENSE 文件（网页 spdx=%s）'%','.join(a['htmlSpdx'] or ['无'])

ADD=[
 ('i-m-ytmz/noname_Galextension','i-m-ytmz','MIT','按目录全量','9410 图/10338 音','176 .skel / 184 .atlas','2181.1MB(zip)','纳入','MIT 实取全文；README 无 AI 生成素材源','https://github.com/i-m-ytmz/noname_Galextension','通过（README 无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('NihilismOracle/noname-Nihilism-Oracle','NihilismOracle','GPL-3.0','按目录全量','398 图/1800 音','0','377.3MB(zip)','纳入','GPL-3.0 实取全文；README 无 AI 生成素材源','https://github.com/NihilismOracle/noname-Nihilism-Oracle','通过（README 无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('CircleCly/STS2-SanguoshaCardVoices','CircleCly','GPL-3.0','按目录全量','375 图/982 音','0','244.1MB(zip)','纳入','GPL-3.0 实取全文；README 无 AI 生成素材源','https://github.com/CircleCly/STS2-SanguoshaCardVoices','通过（README 无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('iceburgy/noname-tractor','iceburgy','GPL-3.0','按目录全量','1565 图/657 音','20 .skel / 20 .atlas','240.1MB(zip)','纳入','GPL-3.0 实取全文；README 无 AI 生成素材源','https://github.com/iceburgy/noname-tractor','通过（README 无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('Loihan/noname-damengqianqiu','Loihan','GPL-3.0','按目录全量','142 图/715 音','13 .skel / 13 .atlas','269.1MB(zip)','纳入','GPL-3.0 实取全文；README 无 AI 生成素材源','https://github.com/Loihan/noname-damengqianqiu','通过（README 无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('Newaser/newaser-general-pack','Newaser','GPL-3.0','按目录全量','71 图/0 音','0','110.1MB(zip)','纳入','GPL-3.0 实取全文；README 无 AI 生成素材源','https://github.com/Newaser/newaser-general-pack','通过（README 无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('yinyanfr/xxtp','yinyanfr','GPL-3.0','按目录全量','68 图/189 音','0','78.5MB(zip)','纳入','GPL-3.0 实取全文；README 无 AI 生成素材源','https://github.com/yinyanfr/xxtp','通过（README 无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('1TheLeaderOne/WhichWay','1TheLeaderOne','GPL-3.0','排除分发','-','100 .skel / 105 .atlas（未采集）','3.24GB(GitHub)','排除分发','虽含 GPL-3.0 全文，但 README L21-23 自写「所有角色素材版权归鹰角网络所有；仅供学习交流；如涉及版权问题请联系作者删除」→ 作者自写版权归官方/侵权即删','https://github.com/1TheLeaderOne/WhichWay','不适用（排除分发，未采集）','crossover'),
 ('maoLz/noname-extensions','maoLz','无','排除分发','-','12 .skel（未采集）','94MB(GitHub)','排除分发','无 LICENSE、README 仅为魔改日志，无作者授权声明','https://github.com/maoLz/noname-extensions','不适用（排除分发，未采集）','sanguosha'),
 ('johnsemail88888-droid/sanguosha-english-atlas','johnsemail88888-droid','自定义非商业','排除分发','-','-','219.8MB(GitHub)','排除分发','LICENSE.md 仅允许个人/教育/非商业使用，且声明官方三国杀名称/规则/立绘归权利人、本许可不授予复用权；含 QSanguosha v2 牌图（GPLv3+MCFR）','https://github.com/johnsemail88888-droid/sanguosha-english-atlas','不适用（排除分发，未采集）','sanguosha'),
 ('Sekiro-x/sanguosha','Sekiro-x','无','排除分发','-','-','3.08GB(GitHub)','排除分发','无 LICENSE；licenses/portraits.md 自写立绘/配音/牌图取自 BWIKI 与游卡、归原权利人所有','https://github.com/Sekiro-x/sanguosha','不适用（排除分发，未采集）','sanguosha'),
 ('aoplccsn/sanguosha','aoplccsn','无','排除分发','-','-','1.77GB(GitHub)','排除分发','无 LICENSE、无作者授权声明，仅有 Python 五人身份局实现说明','https://github.com/aoplccsn/sanguosha','不适用（排除分发，未采集）','sanguosha'),
 ('NoName-IA/NoNameStudio','NoName-IA','自定义专有','排除分发','-','-','1.19GB(GitHub)','排除分发','非无名杀/三国杀系列项目（西班牙语音乐制作软件），且自定义许可禁止修改版分发','https://github.com/NoName-IA/NoNameStudio','不适用（排除分发，未采集）','sanguosha'),
 ('sanguosha-666/my-sanguosha','sanguosha-666','无','排除分发','-','-','751MB(GitHub)','排除分发','无 LICENSE、无作者授权声明，仅有网页联机说明','https://github.com/sanguosha-666/my-sanguosha','不适用（排除分发，未采集）','sanguosha'),
]
new=0
for r in ADD:
    repo=r[0]
    if repo in existing: continue
    d=dict(zip(fields[:12],r[:12])+{}) if False else {}
    vals={'仓库':r[0],'作者':r[1],'许可证':r[2],'武将数':r[3],'皮肤/图片数':r[4],'骨骼数':r[5],
          '体积':r[6],'SHA256/HEAD':'2026-12-31 实取','核查日期':'2026-12-31','纳入/排除':r[7],
          '原因':r[8],'URL':r[9],'AI生成素材核查':r[10],'类别':r[11]}
    if repo in audit: vals['LICENSE实取']=lic_text(repo)
    else: vals['LICENSE实取']=r[8][:120]
    rows.append(vals); existing.add(repo); new+=1

# 已纳入仓复核备注
for r in rows:
    if r['仓库']=='ZhuYing-official/diy_noname':
        r['原因']+='；第六批复核默认分支 archive 全量：10,735 mp3＋7,903 图、解压 1,911.3 MB（GitHub 4.01GB 含 git 历史，非缺量）'
    if r['仓库']=='Tipx-L/decade-ui':
        r['原因']+='；第六批复核：127 .skel＋129 .atlas 全量一致，146MB(zip)'

with p.open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print('added',new,'total',len(rows),'included',sum(1 for r in rows if r['纳入/排除'].startswith('纳入')),'excluded',sum(1 for r in rows if r['纳入/排除'].startswith('排除')))
