#!/usr/bin/env python3
"""BWIKI 将灵皮肤页纯文本元数据（品质/动态获取方式/公告URL），零素材下载。"""
import concurrent.futures, json, re, urllib.parse, urllib.request
from pathlib import Path
ROOT=Path('/workspace')
cat=json.loads((ROOT/'docs/servant_skin_catalog_bwiki.json').read_text(encoding='utf-8'))
pairs=[(s,sn) for s,sns in cat['servants'].items() for sn in sns]
def field(w,k):
    m=re.search(r'\|'+re.escape(k)+r'=([^|\n]*)',w)
    return m.group(1).strip() if m else ''
def probe(p):
    s,sn=p
    u='https://wiki.biligame.com/sgs/api.php?'+urllib.parse.urlencode({
        'action':'parse','page':sn+'*'+s,'prop':'wikitext','format':'json'})
    try:
        w=json.loads(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'}),timeout=18).read().decode('utf-8'))['parse']['wikitext']['*']
    except Exception:
        w=''
    dyn=field(w,'动态获取方式')
    urls=re.findall(r'https?://[^\s\]\}]+',field(w,'相关公告链接') or w)
    return {'servant':s,'skin':sn,'quality':field(w,'品质'),
            'static_acquire':field(w,'静态获取方式'),'dynamic_acquire':dyn,
            'has_official_dynamic':bool(dyn and dyn not in ('无','-','--')),
            'evidence_urls':sorted(set(urls))[:4],
            'skin_page':'https://wiki.biligame.com/sgs/'+urllib.parse.quote(sn+'*'+s)}
with concurrent.futures.ThreadPoolExecutor(max_workers=12) as ex:
    rows=list(ex.map(probe,pairs))
(ROOT/'docs/servant_skin_wikitext_metadata.json').write_text(json.dumps(rows,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
dyn=[r for r in rows if r['has_official_dynamic']]
print('skin pages',len(rows),'with official dynamic',len(dyn),'servants with dynamic',len({r['servant'] for r in dyn}))
