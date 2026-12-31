#!/usr/bin/env python3
import concurrent.futures, json, subprocess
from pathlib import Path
REPOS=['DuYu1305/noname-YiJiangChengMing','c12c24/w-w-w','jinyan438/HHyouhua',
       'Buzzshock/dceadeUIX','zziyoo/decadeUi-Stars','Nineeeeeee/noname-custom-builds',
       'mingge123-s/noname','xiaochunjie3212/noname-shuangjiang','magisk317/noname-pwa',
       'muxinyu1/noname-webfix']
OUT=Path('/workspace/public_packs/offline'); OUT.mkdir(parents=True,exist_ok=True)
def dl(repo):
    fn=OUT/(repo.replace('/','__')+'.zip')
    if fn.is_file() and fn.stat().st_size>10000: return repo,fn.stat().st_size,'exists'
    for br in ['main','master','pwa','output']:
        url='https://codeload.github.com/%s/zip/refs/heads/%s'%(repo,br)
        subprocess.run(['curl','-sL','--retry','2','--max-time','1500','-o',str(fn),url])
        if fn.is_file() and fn.stat().st_size>10000:
            print('OK',repo,br,fn.stat().st_size,flush=True); return repo,fn.stat().st_size,br
    if fn.is_file(): fn.unlink()
    print('FAIL',repo,flush=True); return repo,-1,None
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as ex:
    res=dict((r,(s,b)) for r,s,b in ex.map(dl,REPOS))
json.dump(res,open('/workspace/docs/batch8_download.json','w'),indent=2)
print('TOTAL',sum(s for s,b in res.values() if s>0),flush=True)
