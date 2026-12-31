#!/usr/bin/env python3
"""按 2,282 三国 + 379 跨 IP 逐将列六维缺项，供第七批定向检索。"""
import csv
from pathlib import Path
ROOT=Path('/workspace')
DIMS=[('规则','缺规则'),('立绘','缺立绘'),('静态皮肤','缺静态皮肤'),('语音','缺语音'),('骨骼','缺骨骼'),('动态皮肤','缺动皮')]
rows=list(csv.DictReader((ROOT/'docs/public_character_coverage.tsv').open(encoding='utf-8'),delimiter='\t'))
out=[]
for r in rows:
    d={c2:(1-int(r[c])) for c,c2 in DIMS}
    d['category']=r['category']; d['character_id']=r['character_id']
    d['缺项数']=sum(d[c2] for c,c2 in DIMS)
    d['优先级分']=d['缺骨骼']*1000+d['缺语音']*100+d['缺动皮']*10+d['缺项数']
    out.append(d)
out.sort(key=lambda x:(-x['优先级分'],x['category'],x['character_id']))
fields=['category','character_id','缺规则','缺立绘','缺静态皮肤','缺语音','缺骨骼','缺动皮','缺项数','优先级分']
with (ROOT/'docs/public_character_gap.tsv').open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(out)
# 汇总
import collections,json
s=collections.Counter()
for d in out:
    for c,c2 in DIMS: s[c2]+=d[c2]
summary={'total':len(out),'by_category':{k:sum(1 for d in out if d['category']==k) for k in ('sanguosha','crossover')},
         'missing':dict(s),'zero_gap':sum(1 for d in out if d['缺项数']==0)}
(ROOT/'docs/public_character_gap_summary.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(summary,ensure_ascii=False,indent=2))
