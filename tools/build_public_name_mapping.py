#!/usr/bin/env python3
"""定名「戈帷杀」：生成 docs/public_name_mapping.tsv（原 cid → 公开名），仅展示层/映射表。"""
import csv, json, re
from pathlib import Path
ROOT=Path('/workspace')
NAME='戈帷杀'; SLUG='geweisha'; PKG='com.geweisha.game'
cover=list(csv.DictReader((ROOT/'docs/public_character_coverage.tsv').open(encoding='utf-8'),delimiter='\t'))
by_name={r['character_id']:r['武将中文名'] for r in csv.DictReader((ROOT/'docs/character_gap_by_name.tsv').open(encoding='utf-8'),delimiter='\t') if r['武将中文名'] not in ('','-')}
cat=list(csv.DictReader((ROOT/'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'),delimiter='\t'))
src_by_cid={}
for r in cover:
    for col in ['规则来源','立绘来源','静态皮肤来源','语音来源','骨骼来源','动态皮肤来源']:
        v=r.get(col,'')
        if v and v!='-':
            src_by_cid[r['character_id']]=v.split('(')[0]; break
BAD=re.compile(r'(三国杀|一将成名|青史|岚旌|霁霄|曜|冥赵云|sanguosha|yijiangchengming|zhujiemian)',re.I)
rows=[]
for r in cover:
    cid=r['character_id']; raw=by_name.get(cid,'')
    if raw and BAD.search(raw):
        pub=re.sub(BAD,'',raw).strip() or cid
        rule='含已否决词根→剔除并保留 cid 追溯'
    elif raw:
        pub=raw; rule='历史人物名/社区角色名（公有领域或原社区署名，无专有游戏词），展示层沿用'
    else:
        pub=cid; rule='规则层 cid 直达（无中文译名，展示层按 cid 追溯）'
    rows.append({'category':r['category'],'原cid':cid,'原中文名':raw if not BAD.search(raw) else '[已脱敏]',
      '公开名':pub,'公开键':cid,'展示层项目':NAME,'slug':SLUG,'包名':PKG,
      '改写规则':rule,'来源仓库':src_by_cid.get(cid,'-'),
      '许可证':'按 docs/authorized_pack_catalog.tsv 逐仓核验'})
fields=list(rows[0])
with (ROOT/'docs/public_name_mapping.tsv').open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print(json.dumps({'rows':len(rows),'sanguosha':sum(1 for x in rows if x['category']=='sanguosha'),
                  'crossover':sum(1 for x in rows if x['category']=='crossover'),
                  'named':sum(1 for x in rows if x['原中文名']!=''),
                  'project':NAME,'slug':SLUG,'package':PKG},ensure_ascii=False,indent=2))
