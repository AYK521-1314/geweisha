#!/usr/bin/env python3
"""第七批：追加 2 代码层准入仓、2 排除仓、2 个 30G 级本地离线整合包登记。"""
import csv, json
from pathlib import Path
ROOT=Path('/workspace'); p=ROOT/'docs/authorized_pack_catalog.tsv'
with p.open(encoding='utf-8',newline='') as f:
    rd=csv.DictReader(f,delimiter='\t'); fields=list(rd.fieldnames); rows=list(rd)
audit={r['repo']:r for r in json.loads((ROOT/'docs/batch7_license_audit.json').read_text(encoding='utf-8'))}
existing={r['仓库'] for r in rows}

def lic(repo):
    a=audit[repo]
    if a['licenseFiles']:
        k,v=next(iter(a['licenseFiles'].items()))
        return '%s(%dB, 实取全文 verified=%s)'%(k,v['len'],a['licenseTextVerified'])
    return '无 LICENSE 文件（网页 spdx=%s）'%','.join(a['htmlSpdx'] or ['无'])

NEW=[
 ('Mogara/QSanguosha','Mogara','GPL-3.0(代码)/CC BY-NC-ND 4.0(素材)','仅代码层','素材 1,746 图/404 音排除','0','157.0MB(zip)/686MB(GitHub)','纳入(仅代码层)','LICENSE 35,147B GPL-3.0 全文；README「### Material」声明素材 CC BY-NC-ND 4.0（禁演绎/非商业）→ 仅代码层入池，全部 png/jpg/ogg 媒体按包自身声明排除','https://github.com/Mogara/QSanguosha','通过（无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('02berry/sanguosha-assistant-legacy','02berry','MIT(代码)/第三方素材','仅代码层','29,109 png 排除','0','629.2MB(zip)/577MB(GitHub)','纳入(仅代码层)','LICENSE 1,064B MIT 全文；README「本版由 02berry 编写且有权许可的源码采用 MIT…第三方组件及游戏素材继续适用各自许可或权利归属」→ 仅代码/JSON 入池，29,109 张 png 媒体全部排除','https://github.com/02berry/sanguosha-assistant-legacy','通过（无 AI 生图/TTS/AI 音乐源）','sanguosha'),
 ('lucky-lele/sgshow','lucky-lele','无','排除分发','11,990 图(未采集)','-','453MB(GitHub)','排除分发','无 LICENSE、无作者授权声明；README 仅指向 club.sanguosha.com 官方三国秀页面','https://github.com/lucky-lele/sgshow','不适用（排除分发，未采集）','sanguosha'),
 ('kaminari-zero/noname-ts','kaminari-zero','无','排除分发','-','-','877MB(GitHub)/2385 音','排除分发','无 LICENSE、无作者授权声明；README 仅为 libccy/noname 代码提示与架构标注','https://github.com/kaminari-zero/noname-ts','不适用（排除分发，未采集）','sanguosha'),
 ('夜雨30G无名杀手杀懒人包（本地离线源）','夜雨触花开','无逐包许可证/侵权即删','仅目录清单与声明分层','约 30GB 整合包','未采集','约 30GB（夸克网盘本地离线源）','排除分发(本地离线源登记)','本地离线源登记，不整包进 Git/官网下载；按包自身声明分层：①上游无名杀 GPL 代码可溯源比对；②手杀/十周年官方美术、配音与第三方扩展混装无逐包许可证，转载页明写「侵权即删」→ 素材层一律排除分发，仅作覆盖目录与安装教程对标','https://www.bilibili.com/video/BV1nV2KzDELj','不适用（排除分发；未采集）','offline_bundle'),
 ('倘若无名杀懒人包（本地离线源）','倘若','无逐包许可证/资源来自网络','仅目录清单与声明分层','3.32GB 整合包','未采集','3.32GB（com.noname.tangruo.plus）','排除分发(本地离线源登记)','本地离线源登记，不整包进 Git/官网下载；按包自身声明分层：①开源无名杀框架代码可溯源比对；②手杀/十周年/DIY 扩展、动皮与语音「资源来自网络」、无逐包许可证→ 素材层一律排除分发，仅作覆盖目录对标','https://m.87g.com/youxi/219496.html','不适用（排除分发；未采集）','offline_bundle'),
]
added=0
for r in NEW:
    if r[0] in existing: continue
    d={'仓库':r[0],'作者':r[1],'许可证':r[2],'武将数':r[3],'皮肤/图片数':r[4],'骨骼数':r[5],
       '体积':r[6],'SHA256/HEAD':'2026-12-31 实取','核查日期':'2026-12-31','纳入/排除':r[7],
       '原因':r[8],'URL':r[9],'AI生成素材核查':r[10],'类别':r[11]}
    d['LICENSE实取']=lic(r[0]) if r[0] in audit else '无逐包 LICENSE（仅声明分层，按「侵权即删/资源来自网络」排除素材层）'
    rows.append(d); existing.add(r[0]); added+=1

# 第五批已排除仓的第七批复核备注
RECHECK=['libccy/noname-extension','nonameShijian/noname-android-extension','Xixingsiuuz/noname-genshin',
         'roxysunrise/noname-mushoku','lolisix/Sanguoshatuchuang','Alisa3028/sanguosha-heroes',
         'elobrate/SanguoshaSkin','holynova/sanguosha_hero_images']
for r in rows:
    if r['仓库'] in RECHECK:
        r['原因']+='；第七批 2026-12-31 实取 LICENSE/README 复核：维持排除分发'
    if r['仓库'] in ['feisuzhu/thbattle','Antarctics/GirlsBand-Noname-Expansion','a11034/genshinEnhanced',
                     'Mushi1212/ShuiPoNiangShan','RIsiSky/noname-yys']:
        r['原因']+='；第七批复核 GPL-3.0 实取全文一致，已纳入'

with p.open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print('added',added,'total',len(rows),'included',sum(1 for r in rows if r['纳入/排除'].startswith('纳入')),'excluded',sum(1 for r in rows if r['纳入/排除'].startswith('排除')))
