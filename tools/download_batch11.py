#!/usr/bin/env python3
import concurrent.futures, json, subprocess
from pathlib import Path
REPOS=['diandian157/decadeUI','3371152010/noname','chen079/noname','Gloduck/noname',
 'leil30/nonamek','VoltageFeedback/noname-customized','weeeek/SNH48Kill','donle/sgs','baisebaoma/jianyu']
OUT=Path('/workspace/public_packs/offline'); OUT.mkdir(parents=True,exist_ok=True)
def dl(repo):
    fn=OUT/(repo.replace('/','__')+'.zip')
    if fn.is_file() and fn.stat().st_size>10000: return repo,fn.stat().st_size,'exists'
    for br in ['main','master','pwa']:
        subprocess.run(['curl','-sL','--retry','1','--max-time','1200','-o',str(fn),'https://codeload.github.com/%s/zip/refs/heads/%s'%(repo,br)])
        if fn.is_file() and fn.stat().st_size>10000:
            print('OK',repo,br,fn.stat().st_size,flush=True); return repo,fn.stat().st_size,br
    if fn.is_file(): fn.unlink()
    print('FAIL',repo,flush=True); return repo,-1,None
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as ex:
    res=dict((r,(s,b)) for r,s,b in ex.map(dl,REPOS))
json.dump(res,open('/workspace/docs/batch11_download.json','w'),indent=2)
print('TOTAL',sum(s for s,b in res.values() if s>0),flush=True)
