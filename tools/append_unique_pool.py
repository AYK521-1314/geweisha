#!/usr/bin/env python3
"""将新增纳入仓的唯一 blob（SHA 去重）追加到去重池并删除临时源 zip。"""
import csv,hashlib,json,os,sys,zipfile
from pathlib import Path
ROOT=Path('/workspace'); BASE=ROOT/'public_packs/offline'; POOL=ROOT/'public_packs/offline_unique_pool.zip'
sys.path.insert(0,str(ROOT/'tools'))
from consolidate_offline_unique import excluded, MEDIA_EXT
idx=list(csv.DictReader((ROOT/'docs/offline_blob_source_index.tsv').open(encoding='utf-8'),delimiter='\t'))
have={r['sha256'] for r in idx}
cat=list(csv.DictReader((ROOT/'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'),delimiter='\t'))
lic={r['仓库']:r['许可证'] for r in cat}
inc={r['仓库'] for r in cat if r['纳入/排除'].startswith('纳入')}
added=[]; skipped=0; verified=0
with zipfile.ZipFile(POOL,'a') as out:
    for fn in sorted(os.listdir(BASE)):
        if not fn.endswith('.zip'): continue
        repo=fn[:-4].replace('__','/',1)
        if repo not in inc: continue
        with zipfile.ZipFile(BASE/fn) as z:
            names=[]
            for i in z.infolist():
                if i.is_dir(): continue
                data=z.read(i)
                h=hashlib.sha256(data).hexdigest(); verified+=1
                if h in have: skipped+=1; continue
                ext=os.path.splitext(i.filename)[1].lower()
                if excluded(repo,i.filename,ext): skipped+=1; continue
                inner='/'.join(i.filename.split('/')[1:])
                entry=repo.replace('/','__')+'/'+inner
                ct=zipfile.ZIP_STORED if ext in MEDIA_EXT else zipfile.ZIP_DEFLATED
                out.writestr(zipfile.ZipInfo(entry),data,compress_type=ct,compresslevel=1)
                rec={'sha256':h,'repo':repo,'entry':entry,'bytes':len(data),'ext':ext,
                     'source_repos':1,'license':lic.get(repo,'-')}
                added.append(rec); have.add(h)
        (BASE/fn).unlink()
        print('processed',repo,'added',len(added),flush=True)
with (ROOT/'docs/offline_blob_source_index.tsv').open('a',encoding='utf-8',newline='') as f:
    w=csv.DictWriter(f,fieldnames=['sha256','repo','entry','bytes','ext','source_repos','license'],delimiter='\t',lineterminator='\n')
    w.writerows(added)
print(json.dumps({'verified_input_blobs':verified,'added_unique':len(added),'skipped':skipped,
                  'pool_bytes':POOL.stat().st_size,'index_rows':len(have)},ensure_ascii=False,indent=2))
