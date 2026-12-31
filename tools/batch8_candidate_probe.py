#!/usr/bin/env python3
"""第八批·作者维度候选仓：默认分支、zip 体积、LICENSE 实取预筛。"""
import concurrent.futures, json, re, urllib.request
from pathlib import Path
ROOT=Path('/workspace')
d=json.loads((ROOT/'docs/batch8_author_discovery.json').read_text(encoding='utf-8'))
CANDS=d['candidates']
LIC_NAMES=['LICENSE','LICENSE.md','LICENSE.txt','COPYING','GPLv3','LICENSE-MIT']
LIC_TEXT=re.compile(r'(GNU\s+GENERAL\s+PUBLIC\s+LICENSE|GNU\s+LESSER|GNU\s+AFFERO|MIT\s+LICENSE|Apache\s+License|Permission\s+is\s+hereby\s+granted)',re.I)
def req(u,method='GET',timeout=15):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'},method=method),timeout=timeout)
        return r.status, dict(r.headers), (r.read().decode('utf-8','replace') if method=='GET' else '')
    except Exception as e:
        return None, {}, ''
def probe(repo):
    _, html = req('https://github.com/'+repo)[0], req('https://github.com/'+repo)[2]
    m=re.search(r'"defaultBranch":"([^"]+)"',html)
    br=m.group(1) if m else 'main'
    url='https://codeload.github.com/%s/zip/refs/heads/%s'%(repo,br)
    st,hdr,_=req(url,'HEAD',20)
    size=int(hdr.get('Content-Length') or 0)
    lic=''; verified=False
    for lb in ['master','main',br]:
        for name in LIC_NAMES:
            s,_,t=req('https://raw.githubusercontent.com/%s/%s/%s'%(repo,lb,name),timeout=10)
            if t: lic=name+'('+str(len(t))+'B)'; verified=bool(LIC_TEXT.search(t)); break
        if lic: break
    return {'repo':repo,'branch':br,'zip_bytes':size,'license':lic,'licenseVerified':verified}
with concurrent.futures.ThreadPoolExecutor(max_workers=12) as ex:
    res=list(ex.map(probe,CANDS))
(ROOT/'docs/batch8_author_probe.json').write_text(json.dumps(res,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
big=[r for r in res if r['licenseVerified'] and r['zip_bytes']>50_000_000]
big.sort(key=lambda x:-x['zip_bytes'])
print('probed',len(res),'licenseVerified>50MB',len(big))
for r in big[:50]: print('%-52s %8.1fMB br=%-18s %s'%(r['repo'],r['zip_bytes']/1048576,r['branch'],r['license']))
