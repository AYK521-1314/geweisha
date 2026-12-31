#!/usr/bin/env python3
"""第九批·无30G包对标：以已授权整包 + BV1nV2KzDELj 功能清单生成全维度资产缺口表。"""
import collections, csv, json, re, zipfile
from pathlib import Path
ROOT=Path('/workspace')
cov=json.loads((ROOT/'docs/public_character_coverage_summary.json').read_text(encoding='utf-8'))
gap=json.loads((ROOT/'docs/public_character_gap_summary.json').read_text(encoding='utf-8'))
POOL=ROOT/'public_packs/offline_unique_pool.zip'
PATTERNS=[
 ('大厅 UI 与二级页面', r'(assets/lobby|image/lobby|assets/mvp|assets/choose|ui/|theme/|image/styles/|界面|大厅)'),
 ('招募/选将', r'(recruit|zhaomu|choose|选将|招募)'),
 ('活动/邮件/礼包/结算', r'(activity|mail|gift|jiesuan|result|活动|邮件|礼包|结算)'),
 ('角色规则', r'(\.js$)'),
 ('角色立绘', r'(image/character|image/generals|image/figure|image/portrait|立绘)'),
 ('静态皮肤', r'(card-skins|image/skin|fullskin|/skins/|皮肤)'),
 ('语音/配音', r'(\.mp3$|\.ogg$|\.wav$|audio/|voice|语音)'),
 ('角色骨骼/动态皮肤', r'(\.skel$|dynamic/|dynamicSkin/)'),
 ('技能特效/动态背景', r'(effect|animation|globaltexiao|特效|动态背景)'),
 ('牌堆卡面/锦囊美化', r'(card-motion|image/card/|cards/|牌面|锦囊|卡面)'),
 ('MVP 结算', r'(mvp|shengli|shibai|胜利|结算)'),
 ('将灵表现', r'(servant|将灵)'),
 ('音效/BGM', r'(bgm|sound|音效|音乐|背景音乐)'),
]
BENCH='已授权整包（DuYu1305/noname-YiJiangChengMing、xiaojuqs/noname、tangyeyu/shousha-ui-wumingsha、i-m-ytmz/noname_Galextension 等 77 仓）＋ BV1nV2KzDELj 功能清单（非夜雨素材）'
cnt=collections.Counter()
with zipfile.ZipFile(POOL) as z:
    for i in z.infolist():
        n=i.filename.lower()
        for name,pat in PATTERNS:
            if re.search(pat,n): cnt[name]+=1
DIM=[
 ('角色规则', 2282, 2282, '规则层分母定义'),
 ('角色立绘', 2276, 2282, 'docs/public_character_coverage.tsv'),
 ('静态皮肤', cov['sanguosha']['静态皮肤'], 2282, 'docs/public_character_coverage.tsv'),
 ('语音/配音', cov['sanguosha']['语音'], 2282, 'docs/public_character_coverage.tsv'),
 ('角色骨骼/动态皮肤', cov['sanguosha']['骨骼'], 2282, 'docs/public_character_coverage.tsv'),
]
rows=[]
for name,have,total,src in DIM:
    rows.append({'维度':name,'授权池文件数':cnt[name],'角色已覆盖':have,'角色分母':total,
                 '覆盖率':'%.2f%%'%(have/total*100),'缺口角色数':total-have,
                 '对标标尺':BENCH,'证据来源':src,'反向检索关键词':' + '.join(
                     ['无名杀 扩展',name,'授权']),'裁定':'继续反向补采' if have<total else '已覆盖'})
for name,pat in PATTERNS:
    if any(r['维度']==name for r in rows): continue
    rows.append({'维度':name,'授权池文件数':cnt[name],'角色已覆盖':'-','角色分母':'-',
                 '覆盖率':'-','缺口角色数':'-','对标标尺':BENCH,
                 '证据来源':'去重池路径正则 '+pat,'反向检索关键词':' + '.join(['无名杀',name,'GPL-3.0']),
                 '裁定':'已授权池内含 %d 件，按角色/功能反向补采缺口'%cnt[name] if cnt[name] else '未命中授权源，定向检索'})
fields=list(rows[0])
with (ROOT/'docs/public_asset_gap.tsv').open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print(json.dumps({'rows':len(rows),'pool_files_by_dim':dict(cnt)},ensure_ascii=False,indent=2))
