#!/usr/bin/env python3
"""第八批·四条维度交叉检索后候选仓实取 LICENSE/作者声明核验。"""
import concurrent.futures, json, re, urllib.request
from pathlib import Path
REPOS=[
 'Shu-Ying/noname-shuying','polarbear037/personal-decadeUI','RancherJie/noname_xingbei',
 'a1544676809/QSanguosha-v2','nonameShijian/noname-shijian-android','Ar-Ess/Split_Duty_NoNameBros',
 'orochiwhf123/Qsanguosha-v1-orochiwhf','yooruh/BTS_for_noname','iceburgy/noname-tractor-old',
 'libccy/noname-app','nineMangos/PS-character','KoWming/Noname-PSVita','nonameShijian/noname',
 'Buzzshock/decadeUI','Antarctics/XEcho-Noname-Extension','Mogara/QSanguosha-v2',
 'Mogara/QSanguosha-For-Hegemony','DZDcyj/QSGS-v2-Lua',
]
LIC_NAMES=['LICENSE','LICENSE.md','LICENSE.txt','COPYING','COPYING.LESSER','GPLv3','LICENSE-MIT']
DOC_NAMES=['README.md','readme.md','README','README.MD']
AI=re.compile(r'(ai\s*生图|ai\s*绘|文生图|stable\s*diffusion|midjourney|ai\s*配音|tts|ai\s*音乐|aigc|人工智能生成|ai\s*生成)',re.I)
DENY=re.compile(r'(版权归.*官方|版权归.*所有|侵权.*删|不得分发|禁止.*分发|严禁.*商用|仅供.*学习|非商业.*使用|全部.*版权.*游卡|请勿商用|严禁转载|商业.*授权)',re.I)
LIC_TEXT=re.compile(r'(GNU\s+GENERAL\s+PUBLIC\s+LICENSE|GNU\s+LESSER\s+GENERAL|GNU\s+AFFERO|MIT\s+LICENSE|CREATIVE\s+COMMONS|Apache\s+License|Permission\s+is\s+hereby\s+granted)',re.I)
SPDX=re.compile(r'(GPL-3\.0-or-later|GPL-3\.0|AGPL-3\.0|LGPL-2\.1|MIT|CC0-1\.0|CC-BY-SA-4\.0|CC-BY-4\.0|Apache-2\.0)',re.I)
def get(u,timeout=15):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'}),timeout=timeout).read().decode('utf-8','replace')
    except Exception: return None
def probe(repo):
    got={}; branch=None
    for br in ['master','main','pwa']:
        for name in LIC_NAMES+DOC_NAMES:
            t=get('https://raw.githubusercontent.com/%s/%s/%s'%(repo,br,name))
            if t: got[name]=(br,t); branch=br
        if got: break
    html=get('https://github.com/'+repo,timeout=20) or ''
    m=re.search(r'"defaultBranch":"([^"]+)"',html)
    lic={k:v for k,v in got.items() if k.upper().startswith(('LICENSE','COPYING','GPLV3'))}
    doc={k:v for k,v in got.items() if k not in lic}
    lb=' '.join(v[1] for v in lic.values()); db=' '.join(v[1] for v in doc.values())
    return {'repo':repo,'branch':m.group(1) if m else branch,
      'licenseFiles':{k:{'branch':v[0],'len':len(v[1])} for k,v in lic.items()},
      'licenseTextVerified':bool(LIC_TEXT.search(lb)),
      'spdx':sorted(set(SPDX.findall(lb+' '+db+' '+' '.join(SPDX.findall(html))))),
      'aiStatements':sorted(set(x.group(0) for x in AI.finditer(db)))[:6],
      'denyStatements':sorted(set(x.group(0) for x in DENY.finditer(db)))[:6],
      'readmeHead':' | '.join(l.strip() for l in next(iter(doc.values()),('',''))[1].splitlines()[:6] if l.strip())[:300]}
with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex: res=list(ex.map(probe,REPOS))
Path('/workspace/docs/batch8b_license_audit.json').write_text(json.dumps(res,ensure_ascii=False,indent=2),encoding='utf-8')
for r in res:
    v='LICENSE-VERIFY' if r['licenseTextVerified'] else ('LIC-FILE' if r['licenseFiles'] else 'NO-LIC')
    print('%-48s %-14s br=%-22s spdx=%-24s ai=%s deny=%s'%(r['repo'],v,r['branch'],','.join(r['spdx'][:2]),r['aiStatements'][:2],r['denyStatements'][:2]),flush=True)
