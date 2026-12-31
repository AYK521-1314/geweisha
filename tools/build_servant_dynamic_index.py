#!/usr/bin/env python3
"""57 将灵动皮精确核对：皮肤名 + 官方动态证据 + 授权池 .skel 路径，严禁同名武将任意骨骼充数。"""
import collections, csv, json, re
from pathlib import Path
from pypinyin import lazy_pinyin
ROOT=Path('/workspace')
rd=lambda p: list(csv.DictReader((ROOT/p).open(encoding='utf-8'),delimiter='\t'))
SERVANTS=json.loads((ROOT/'docs/servant_skin_catalog_bwiki.json').read_text(encoding='utf-8'))['servants']
META=json.loads((ROOT/'docs/servant_skin_wikitext_metadata.json').read_text(encoding='utf-8'))
by_servant=collections.defaultdict(list)
for m in META: by_servant[m['servant']].append(m)

name2cid={r['武将中文名']:r['character_id'] for r in rd('docs/character_gap_by_name.tsv') if r['武将中文名']!='-'}
PREFIX=re.compile(r'^(?:std|old|new|re|ol|mb|dc|jin|junk|pot|sp|diy|yi|tw|mobile|jsrg|key|shen|sh|ty|db|yy|xin|sp2|refresh|shousha|decade|online|dc_sp|old_sp|dingshangwan|junk_)_',re.I)
def bases(cid):
    if not cid: return set()
    b=PREFIX.sub('',cid.lower())
    return {b, cid.lower(), PREFIX.sub('',PREFIX.sub('',cid.lower()))}

# 授权池 .skel 角色→皮肤名集合（含路径内中文/拼音皮肤名）
sk=[r for r in rd('docs/public_skeleton_character_map.tsv') if r['骨骼路径'].endswith('.skel')]
pool=collections.defaultdict(set); pool_files=collections.defaultdict(set)
for r in sk:
    if r['对应角色']=='-': continue
    ch=r['对应角色'].lower(); skn=r['对应皮肤']
    if skn and skn!='-':
        pool[ch].add(skn)
        pool_files[(ch,skn)].add(r['骨骼路径'])
    # 路径中额外的中文/拼音皮肤段
    for seg in r['骨骼路径'].split('__'):
        if seg.lower().endswith(('.skel','.atlas')): continue
        if seg and not seg.isdigit(): pool[ch].add(seg)

def py(s): return re.sub(r'[^a-z0-9]','', ''.join(lazy_pinyin(s)).lower())
def skin_hit(chars, skin):
    sp=py(skin); hits=[]
    for ch in chars:
        for s in pool.get(ch,set()):
            sn=re.sub(r'[^a-z0-9]','', s.lower())
            if s.lower()==skin.lower() or (sp and sn==sp) or (len(skin)>=2 and skin in s):
                hits.append((ch,s))
    return sorted(set(hits))

CROSS_IP={'猪猪侠','伍六七','超人强','鸡大保','郭小野','司马一一','小闪','小杀','年兽'}
rows=[]
for s in SERVANTS:
    skins=by_servant.get(s,[])
    dyn=[m for m in skins if m['has_official_dynamic']]
    chars=bases(name2cid.get(s,''))
    matched=[]; matched_dyn=[]
    for m in skins:
        h=skin_hit(chars,m['skin'])
        if h:
            matched.append({'skin':m['skin'],'has_official_dynamic':m['has_official_dynamic'],
                            'pool_hits':h,'evidence':m['evidence_urls'][:2],'page':m['skin_page']})
            if m['has_official_dynamic']: matched_dyn.append(m['skin'])
    n_dyn=len(dyn); n_match=len(matched_dyn)
    if n_match>0: status='authorized_servant_dynamic'
    elif n_dyn>0: status='real_gap'
    elif s in CROSS_IP or not skins: status='unresolved_or_no_motion'
    else: status='not_applicable_no_motion'
    rows.append({'category':'servant','servant_name':s,'cid':name2cid.get(s,'-'),
      'servant_total_reference':57,
      'official_skin_pages':len(skins),'official_dynamic_skins':n_dyn,
      'authorized_servant_dynamic':n_match,'authorized_matched_skins':';'.join(matched_dyn) or '-',
      'authorized_all_skin_hits':';'.join(m['skin'] for m in matched) or '-',
      'unresolved_or_no_motion':1 if status in ('unresolved_or_no_motion','not_applicable_no_motion') else 0,
      'status':status,
      'official_dynamic_skin_list':';'.join(m['skin'] for m in dyn) or '-',
      'evidence_urls':';'.join(sorted({u for m in dyn for u in m['evidence_urls']}))[:400] or '-',
      'note':'皮肤名/官方动态证据精确对齐（不含同名武将任意骨骼）' + ('；跨IP联动/Q版无官方动皮文本证据' if s in CROSS_IP else '')})

fp=list(rows[0])
with (ROOT/'docs/servant_dynamic_index.tsv').open('w',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=fp,delimiter='\t',lineterminator='\n'); w.writeheader(); w.writerows(rows)
summary=collections.Counter(r['status'] for r in rows)
out={'servant_total_reference':57,'by_status':dict(summary),
     'authorized_servant_dynamic_people':sum(1 for r in rows if r['authorized_servant_dynamic']>0),
     'authorized_servant_dynamic_sets':sum(r['authorized_servant_dynamic'] for r in rows),
     'official_dynamic_people':sum(1 for r in rows if r['official_dynamic_skins']>0),
     'official_dynamic_skins':sum(r['official_dynamic_skins'] for r in rows),
     'real_gap_people':summary['real_gap'],
     'real_gap_skins':sum(r['official_dynamic_skins'] for r in rows if r['status']=='real_gap'),
     'no_motion_or_unresolved_people':summary['not_applicable_no_motion']+summary['unresolved_or_no_motion']}
(ROOT/'docs/servant_dynamic_summary.json').write_text(json.dumps(out,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(out,ensure_ascii=False,indent=2))
print('--- authorized matched ---')
for r in rows:
    if r['authorized_servant_dynamic']>0: print(' ',r['servant_name'],r['authorized_matched_skins'])
print('--- real_gap ---')
for r in rows:
    if r['status']=='real_gap': print(' ',r['servant_name'],'官方动皮',r['official_dynamic_skins'],r['official_dynamic_skin_list'][:100])
print('--- no_motion/unresolved ---')
for r in rows:
    if r['status'] in ('not_applicable_no_motion','unresolved_or_no_motion'): print(' ',r['servant_name'],r['status'],'skins',r['official_skin_pages'])
