#!/usr/bin/env python3
"""第八批·作者维度：从 59 纳入仓提取作者/致谢 handle，逐个扫描名下全部仓库。"""
import concurrent.futures, csv, json, re, urllib.request
from pathlib import Path
ROOT=Path('/workspace')
def get(u,timeout=15):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'}),timeout=timeout).read().decode('utf-8','replace')
    except Exception: return None
cat=list(csv.DictReader((ROOT/'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'),delimiter='\t'))
inc=[r for r in cat if r['纳入/排除'].startswith('纳入')]
known={r['仓库'] for r in cat}
owners=sorted({r['仓库'].split('/')[0] for r in cat})
handles=set(owners)
# 从纳入仓 README / 致谢 / info.json 提取 @handle 与作者署名
HANDLE=re.compile(r'@([A-Za-z0-9][A-Za-z0-9_-]{2,30})\b')
for r in inc:
    zp=ROOT/'public_packs/offline'/(r['仓库'].replace('/','__')+'.zip')
    if not zp.is_file(): continue
    import zipfile
    with zipfile.ZipFile(zp) as z:
        cnt=0
        for i in z.infolist():
            if i.is_dir() or i.file_size>200000: continue
            if not re.search(r'(readme|notice|credit|致谢|info\.json)',i.filename,re.I): continue
            t=z.read(i).decode('utf-8','replace')
            handles.update(HANDLE.findall(t))
            cnt+=1
            if cnt>=12: break
handles={h for h in handles if h.lower() not in {'github','com','http','https','www','noname','sanguosha'}}
KEY=re.compile(r'(noname|sanguosha|sgs|skin|ui|audio|extend|extension|decade|shousha|jsrg|character|懒人|整合|动皮|皮肤|十周年|手杀|将灵|无名)',re.I)

def scan_author(h):
    repos=set()
    for page in (1,2):
        u='https://github.com/%s?tab=repositories%s'%(h,'&page=%d'%page if page>1 else '')
        html=get(u) or ''
        found=set(re.findall(r'href="/'+re.escape(h)+r'/([A-Za-z0-9_.-]+)"',html))
        if not found: break
        repos.update(found)
    hits=sorted(r for r in repos if KEY.search(r) and (h+'/'+r) not in known)
    return h, len(repos), hits

with concurrent.futures.ThreadPoolExecutor(max_workers=12) as ex:
    res=list(ex.map(scan_author,sorted(handles)))
out={'authors_scanned':len(res),'handles':sorted(handles),'results':[]}
cands=[]
for h,total,hits in res:
    if hits:
        out['results'].append({'author':h,'repos_total':total,'candidates':hits})
        for name in hits: cands.append(h+'/'+name)
out['candidate_count']=len(cands); out['candidates']=sorted(set(cands))
(ROOT/'docs/batch8_author_discovery.json').write_text(json.dumps(out,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print('authors',len(res),'candidates',len(set(cands)))
for x in sorted(set(cands))[:80]: print(' ',x)
