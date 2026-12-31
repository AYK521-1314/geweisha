#!/usr/bin/env python3
"""第五批 37 仓逐仓实取 LICENSE/COPYING/README 与网页证据，不依赖 API license 字段。"""
import concurrent.futures, json, re, urllib.request
from pathlib import Path

REPOS = [
    'ZhuYing-official/diy_noname', '1TheLeaderOne/WhichWay', 'Ethereal1679/DIY-NoName-Genuine',
    'dark789g-ux/noname_agent', 'xincheng213618/sanguosha-dotnet', 'fossifer/noname-sgs',
    'yusanshi/noname', 'zhuhongd/sanguosha', 'TypeThe0ry/NoName-Plus',
    'YiZiyang321/noname-guozhan', 'WuXiaTux/noname-for-dummies', 'RancherJie/noname_xingbei_extension',
    'yaozongchao/colin-sanguosha', 'karimvern/YongYe-kar', 'Ysky114/yzs_Extension',
    'steveeyre/SGSOffline', 'libccy/noname-extension', 'nonameShijian/noname-android-extension',
    'chenbenkong/sanguosha-cards', 'Alisa3028/sanguosha-heroes', 'lolisix/Sanguoshatuchuang',
    'holynova/sanguosha_hero_images', 'huoshullll/sanguosha-heroes',
    'Xixingsiuuz/noname-genshin', 'roxysunrise/noname-mushoku', 'lwtmusou/touhoukill',
    'feisuzhu/thbattle', 'cvlunicorn/Rkill_heroes', 'WindySmile512/Touhou-Project',
    'a11034/genshinEnhanced', 'Antarctics/GirlsBand-Noname-Expansion',
    'OneorTwoSmallFruits/ThunderAndFire', 'watcher145/qunyousheji',
    'aaxzzxa/noname-extensionWarehouse', 'Mushi1212/ShuiPoNiangShan', 'RIsiSky/noname-yys',
]
LIC_NAMES = ['LICENSE', 'LICENSE.md', 'LICENSE.txt', 'LICENSE-MIT', 'COPYING', 'COPYING.LESSER', 'license', 'License']
DOC_NAMES = ['README.md', 'readme.md', 'README', 'README.MD', 'README.en.md']
AI = re.compile(r'(ai\s*生图|ai\s*绘|文生图|stable\s*diffusion|midjourney|ai\s*配音|tts|ai\s*音乐|aigc|人工智能生成|ai\s*生成)', re.I)
DENY = re.compile(r'(版权归.*官方|侵权.*删|不得分发|禁止.*分发|严禁.*商用|仅供.*学习|非商业.*使用|全部.*版权.*游卡)', re.I)
LIC_TEXT = re.compile(r'(GNU\s+GENERAL\s+PUBLIC\s+LICENSE|GNU\s+LESSER\s+GENERAL|GNU\s+AFFERO|MIT\s+LICENSE|CREATIVE\s+COMMONS|Apache\s+License|Permission\s+is\s+hereby\s+granted)', re.I)
SPDX = re.compile(r'(GPL-3\.0-or-later|GPL-3\.0|AGPL-3\.0|LGPL-2\.1|MIT|CC0-1\.0|CC-BY-SA-4\.0|CC-BY-4\.0|Apache-2\.0)', re.I)


def get(u, timeout=18):
    try:
        req = urllib.request.Request(u, headers={'User-Agent': 'Mozilla/5.0'})
        return urllib.request.urlopen(req, timeout=timeout).read().decode('utf-8', 'replace')
    except Exception:
        return None


def probe(repo):
    got = {}
    for br in ['master', 'main']:
        for name in LIC_NAMES + DOC_NAMES:
            t = get('https://raw.githubusercontent.com/%s/%s/%s' % (repo, br, name))
            if t:
                got[name] = (br, t)
        if got:
            break
    html = get('https://github.com/' + repo, timeout=22) or ''
    lic_links = sorted(set(re.findall(r'href="/' + re.escape(repo) + r'/blob/[^"]*(?:LICENSE|COPYING)[^"]*"', html, re.I)))
    spdx = SPDX.findall(html)
    lic_files = {k: v for k, v in got.items() if k.upper().startswith(('LICENSE', 'COPYING'))}
    doc_files = {k: v for k, v in got.items() if k not in lic_files}
    lic_body = ' '.join(v[1] for v in lic_files.values())
    doc_body = ' '.join(v[1] for v in doc_files.values())
    ai_hits = sorted(set(m.group(0) for m in AI.finditer(doc_body)))[:6]
    deny_hits = sorted(set(m.group(0) for m in DENY.finditer(doc_body)))[:6]
    spdx_hits = sorted(set(SPDX.findall(lic_body + ' ' + doc_body + ' ' + ' '.join(spdx))))
    verified_license_text = bool(LIC_TEXT.search(lic_body))
    return {
        'repo': repo, 'branch': next((v[0] for v in got.values()), None),
        'licenseFiles': {k: {'branch': v[0], 'len': len(v[1])} for k, v in lic_files.items()},
        'docFiles': {k: {'branch': v[0], 'len': len(v[1])} for k, v in doc_files.items()},
        'htmlLicenseLinks': lic_links[:3], 'htmlSpdx': sorted(set(spdx))[:4],
        'licenseTextVerified': verified_license_text, 'spdx': spdx_hits,
        'aiStatements': ai_hits, 'denyStatements': deny_hits,
        'readmeHead': ' | '.join(l.strip() for l in next(iter(doc_files.values()), ('', ''))[1].splitlines()[:6] if l.strip())[:300],
    }


with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
    res = list(ex.map(probe, REPOS))
Path('/workspace/docs/batch5_license_audit.json').write_text(json.dumps(res, ensure_ascii=False, indent=2), encoding='utf-8')
for r in res:
    verdict = 'LICENSE-VERIFY' if r['licenseTextVerified'] else ('LIC-FILE' if r['licenseFiles'] else 'NO-LIC')
    print('%-52s %-14s spdx=%-28s ai=%s deny=%s' % (r['repo'], verdict, ','.join(r['spdx'][:3]), r['aiStatements'][:2], r['denyStatements'][:2]), flush=True)
