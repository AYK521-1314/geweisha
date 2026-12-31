#!/usr/bin/env python3
"""第七批 17 仓逐仓实取 LICENSE/COPYING/README 与网页证据，不依赖 API license 字段。"""
import concurrent.futures, json, re, urllib.request
from pathlib import Path

REPOS = [
    'libccy/noname-extension','nonameShijian/noname-android-extension','Xixingsiuuz/noname-genshin',
    'roxysunrise/noname-mushoku','lolisix/Sanguoshatuchuang','Alisa3028/sanguosha-heroes',
    'elobrate/SanguoshaSkin','holynova/sanguosha_hero_images','Mogara/QSanguosha',
    'lucky-lele/sgshow','02berry/sanguosha-assistant-legacy','kaminari-zero/noname-ts',
    'feisuzhu/thbattle','Antarctics/GirlsBand-Noname-Expansion','a11034/genshinEnhanced',
    'Mushi1212/ShuiPoNiangShan','RIsiSky/noname-yys',
]
LIC_NAMES = ['LICENSE','LICENSE.md','LICENSE.txt','LICENSE-MIT','COPYING','COPYING.LESSER','license','License','LICENSE-*']
DOC_NAMES = ['README.md','readme.md','README','README.MD','README.en.md','README.txt']
AI = re.compile(r'(ai\s*生图|ai\s*绘|文生图|stable\s*diffusion|midjourney|ai\s*配音|tts|ai\s*音乐|aigc|人工智能生成|ai\s*生成)', re.I)
DENY = re.compile(r'(版权归.*官方|版权归.*所有|侵权.*删|不得分发|禁止.*分发|严禁.*商用|仅供.*学习|非商业.*使用|全部.*版权.*游卡|请勿商用|严禁转载|商业.*授权)', re.I)
LIC_TEXT = re.compile(r'(GNU\s+GENERAL\s+PUBLIC\s+LICENSE|GNU\s+LESSER\s+GENERAL|GNU\s+AFFERO|MIT\s+LICENSE|CREATIVE\s+COMMONS|Apache\s+License|Permission\s+is\s+hereby\s+granted)', re.I)
SPDX = re.compile(r'(GPL-3\.0-or-later|GPL-3\.0|AGPL-3\.0|LGPL-2\.1|MIT|CC0-1\.0|CC-BY-SA-4\.0|CC-BY-4\.0|Apache-2\.0)', re.I)

def get(u, timeout=18):
    try:
        return urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent':'Mozilla/5.0'}), timeout=timeout).read().decode('utf-8','replace')
    except Exception:
        return None

def probe(repo):
    got={}; branch=None
    for br in ['master','main','pwa','output']:
        for name in LIC_NAMES+DOC_NAMES:
            t=get('https://raw.githubusercontent.com/%s/%s/%s'%(repo,br,name))
            if t: got[name]=(br,t); branch=br
        if got: break
    html=get('https://github.com/'+repo,timeout=22) or ''
    links=sorted(set(re.findall(r'href="/'+re.escape(repo)+r'/blob/[^"]*(?:LICENSE|COPYING|MCFR)[^"]*"',html,re.I)))
    spdx=SPDX.findall(html)
    lic={k:v for k,v in got.items() if k.upper().startswith(('LICENSE','COPYING'))}
    doc={k:v for k,v in got.items() if k not in lic}
    lb=' '.join(v[1] for v in lic.values()); db=' '.join(v[1] for v in doc.values())
    return {
        'repo':repo,'branch':branch,
        'licenseFiles':{k:{'branch':v[0],'len':len(v[1])} for k,v in lic.items()},
        'docFiles':{k:{'branch':v[0],'len':len(v[1])} for k,v in doc.items()},
        'htmlLicenseLinks':links[:4],'htmlSpdx':sorted(set(spdx))[:4],
        'licenseTextVerified':bool(LIC_TEXT.search(lb)),
        'mcfr':bool(re.search(r'(MCFR|Mogara\s+Commercial\s+Forbidden)',lb+db+html,re.I)),
        'spdx':sorted(set(SPDX.findall(lb+' '+db+' '+' '.join(spdx)))),
        'aiStatements':sorted(set(m.group(0) for m in AI.finditer(db)))[:6],
        'denyStatements':sorted(set(m.group(0) for m in DENY.finditer(db)))[:6],
        'readmeHead':' | '.join(l.strip() for l in next(iter(doc.values()),('',''))[1].splitlines()[:8] if l.strip())[:400],
    }

with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
    res=list(ex.map(probe,REPOS))
Path('/workspace/docs/batch7_license_audit.json').write_text(json.dumps(res,ensure_ascii=False,indent=2),encoding='utf-8')
for r in res:
    v='LICENSE-VERIFY' if r['licenseTextVerified'] else ('LIC-FILE' if r['licenseFiles'] else 'NO-LIC')
    print('%-46s %-14s br=%-6s mcfr=%-5s spdx=%-22s deny=%s'%(r['repo'],v,r['branch'],r['mcfr'],','.join(r['spdx'][:2]),r['denyStatements'][:2]),flush=True)
