#!/usr/bin/env python3
"""表 B 追加 57 将灵 servant 分类索引，并让 update_ledger_official_scope.py 幂等保留。"""
import csv, json
from pathlib import Path
ROOT=Path('/workspace')
b=ROOT/'docs/dynamic_skin_existence_index.tsv'
rows=list(csv.DictReader(b.open(encoding='utf-8'),delimiter='\t'))
fields=list(rows[0])
if 'category' not in fields: fields.append('category')
for r in rows: r.setdefault('category','hero')
srows=list(csv.DictReader((ROOT/'docs/servant_dynamic_index.tsv').open(encoding='utf-8'),delimiter='\t'))
sfields=set(fields)
for r in srows:
    e={k:'' for k in fields}
    e.update({'skin_key':'servant::'+r['servant_name'],'track':'servant',
      'hero_key':r['cid'],'person_key':r['servant_name'],'skin_name':r['authorized_matched_skins'],
      'quality':'将灵动皮(57将灵参考)',
      'existence_evidence':'https://wiki.biligame.com/sgs/将灵图鉴; '+r['evidence_urls'],
      'source_versions':'十周年将灵',
      'motion_actions':'动态(皮肤页动态获取方式文本证据)' if r['official_dynamic_skins']!='0' else '无官方动皮文本证据',
      'authorized_match': 'matched' if r['status']=='authorized_servant_dynamic' else r['status'],
      'authorized_blob_ref':r['authorized_all_skin_hits'],
      'gap_status':r['status'],'scope_marker':'57将灵全量核对','announcement_year':'-',
      'category':'servant','note':r['note']})
    for k in list(e):
        if k not in sfields: e.pop(k)
    rows.append(e)
with b.open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fields,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
print('table B',len(rows),'fields',len(fields))
