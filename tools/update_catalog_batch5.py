#!/usr/bin/env python3
"""第五批：更新授权清单（40 纳入 / 28 排除），写入实取 LICENSE、zip SHA256、AI 核查与类别。"""
import csv, json
from pathlib import Path

ROOT = Path('/workspace')
p = ROOT / 'docs/authorized_pack_catalog.tsv'
with p.open(encoding='utf-8', newline='') as f:
    rd = csv.DictReader(f, delimiter='\t')
    fields = list(rd.fieldnames)
    rows = list(rd)

for extra in ['类别', 'LICENSE实取']:
    if extra not in fields:
        fields.append(extra)

audit = {r['repo']: r for r in json.loads((ROOT / 'docs/batch5_license_audit.json').read_text(encoding='utf-8'))}
inv = json.loads((ROOT / 'docs/batch5_zip_inventory.json').read_text(encoding='utf-8'))
CROSS = {'lwtmusou/touhoukill', 'feisuzhu/thbattle', 'a11034/genshinEnhanced',
         'Antarctics/GirlsBand-Noname-Expansion', 'Mushi1212/ShuiPoNiangShan', 'RIsiSky/noname-yys',
         'Xixingsiuuz/noname-genshin', 'roxysunrise/noname-mushoku', 'cvlunicorn/Rkill_heroes',
         'WindySmile512/Touhou-Project', 'OneorTwoSmallFruits/ThunderAndFire',
         'watcher145/qunyousheji', 'aaxzzxa/noname-extensionWarehouse', '1TheLeaderOne/WhichWay'}

DENY_REASON = {
    '1TheLeaderOne/WhichWay': 'README L21-23「所有角色素材版权归鹰角网络所有；仅供学习交流；如涉及版权问题请联系作者删除」→ 作者自写版权归官方/侵权即删，排除分发',
    'libccy/noname-extension': '无 LICENSE、无 README、网页无许可证链接；仅作版式/覆盖率对标',
    'nonameShijian/noname-android-extension': '仅 146 字符构建说明 README，无 LICENSE 与授权声明',
    'chenbenkong/sanguosha-cards': 'README L209「原画/技能文案/语音及角色形象版权归游卡桌游及相应权利人；仅个人学习、不提供下载打包分发；异议即下架」；仅作语音覆盖率对标',
    'Alisa3028/sanguosha-heroes': 'README「立绘与语音版权归原游戏及原作者所有」，无 LICENSE 与授权声明',
    'lolisix/Sanguoshatuchuang': 'README 为图床更新日志，无 LICENSE 与作者授权声明',
    'holynova/sanguosha_hero_images': 'README 为图片索引，无 LICENSE 与作者授权声明',
    'huoshullll/sanguosha-heroes': 'README 为第三方站点本地副本，无 LICENSE 与授权声明',
    'Xixingsiuuz/noname-genshin': 'README「角色及相关美术、语音素材权利归各自权利人所有」，无 LICENSE 与授权声明',
    'roxysunrise/noname-mushoku': '无 LICENSE、无 README、网页无许可证链接',
    'cvlunicorn/Rkill_heroes': '无 LICENSE、无 README、网页无许可证链接',
    'WindySmile512/Touhou-Project': 'README 仅 33 字符「无名杀扩展：东方Project」，无 LICENSE 与授权声明',
    'OneorTwoSmallFruits/ThunderAndFire': 'README L166-170「版权归原作者及相应权利人；仅供学习交流」，无 LICENSE',
    'watcher145/qunyousheji': 'README 为设计者索引，无 LICENSE 与作者授权声明',
    'aaxzzxa/noname-extensionWarehouse': 'README 为 Vue 模板说明，无 LICENSE 与授权声明',
}

SPECIAL = {
    'xincheng213618/sanguosha-dotnet': 'MIT LICENSE(1088B) 仅授权原创代码/脚本/文档；README L88 与 THIRD_PARTY_NOTICES.md 明确第三方图片/音频/商标不在授权内 → 仅代码层纳入，媒体层排除',
    'lwtmusou/touhoukill': 'LICENSE(757B) GPL-3.0-or-later ＋ MCFR 非商业限制；本项目免费非商业，纳入并署名',
    'YiZiyang321/noname-guozhan': 'GPL-3.0 全文；README 引上游非商业署名说明，非侵权即删条款，纳入并署名',
}

NEW_ROWS = [
    ('ZhuYing-official/diy_noname', 'ZhuYing-official', 'GPL-3.0', '按目录全量', '7919 图/10742 音', '0 .skel / 0 .atlas', '1806.7MB(zip)/1911.3MB(解压)', '纳入'),
    ('Ethereal1679/DIY-NoName-Genuine', 'Ethereal1679', 'GPL-3.0', '按目录全量', '5066 图/9668 音', '146 .skel / 147 .atlas', '1332.5MB(zip)/1450.2MB(解压)', '纳入'),
    ('dark789g-ux/noname_agent', 'dark789g-ux', 'GPL-3.0', '按目录全量', '4793 图/9326 音', '0 .skel / 0 .atlas', '1125.8MB(zip)/1213.4MB(解压)', '纳入'),
    ('xincheng213618/sanguosha-dotnet', 'xincheng213618', 'MIT', '仅代码层', '2723 图/221 音(媒体排除)', '0', '1334.5MB(zip)/1406.6MB(解压)', '纳入(仅代码层)'),
    ('fossifer/noname-sgs', 'fossifer', 'GPL-3.0', '按目录全量', '4118 图/2816 音', '0', '691.1MB(zip)/740.2MB(解压)', '纳入'),
    ('yusanshi/noname', 'yusanshi', 'GPL-3.0', '按目录全量', '2680 图/4596 音', '0', '526.1MB(zip)/567.7MB(解压)', '纳入'),
    ('zhuhongd/sanguosha', 'zhuhongd', 'GPL-3.0', '按目录全量', '4741 图/9123 音', '0', '1098.0MB(zip)/1182.3MB(解压)', '纳入'),
    ('TypeThe0ry/NoName-Plus', 'TypeThe0ry', 'GPL-3.0', '按目录全量', '4055 图/9033 音', '0', '1037.9MB(zip)/1116.8MB(解压)', '纳入'),
    ('YiZiyang321/noname-guozhan', 'YiZiyang321', 'GPL-3.0', '按目录全量', '4966 图/9789 音', '0', '1173.0MB(zip)/1266.1MB(解压)', '纳入'),
    ('WuXiaTux/noname-for-dummies', 'WuXiaTux', 'GPL-3.0', '按目录全量', '4009 图/7751 音', '0', '928.2MB(zip)/1002.7MB(解压)', '纳入'),
    ('RancherJie/noname_xingbei_extension', 'RancherJie', 'GPL-3.0', '按目录全量', '511 图/8 音', '0', '206.9MB(zip)/264.5MB(解压)', '纳入'),
    ('yaozongchao/colin-sanguosha', 'yaozongchao', 'GPL-3.0', '按目录全量', '3334 图/6483 音', '0', '706.2MB(zip)/774.6MB(解压)', '纳入'),
    ('karimvern/YongYe-kar', 'karimvern', 'GPL-3.0', '按目录全量', '843 图/2349 音', '0', '515.2MB(zip)/552.0MB(解压)', '纳入'),
    ('Ysky114/yzs_Extension', 'Ysky114', 'GPL-3.0', '按目录全量', '390 图/765 音', '0', '579.4MB(zip)/585.9MB(解压)', '纳入'),
    ('steveeyre/SGSOffline', 'steveeyre', 'GPL-3.0', '按目录全量', '765 图/0 音', '0', '88.3MB(zip)/125.0MB(解压)', '纳入'),
    ('lwtmusou/touhoukill', 'lwtmusou', 'GPL-3.0-or-later', '按目录全量(跨IP)', '3072 图/177 音', '0', '328.5MB(zip)/379.5MB(解压)', '纳入'),
    ('feisuzhu/thbattle', 'feisuzhu', 'GPL-3.0', '按目录全量(跨IP)', '51 图/0 音', '0', '4.4MB(zip)/8.7MB(解压)', '纳入'),
    ('a11034/genshinEnhanced', 'a11034', 'GPL-3.0', '按目录全量(跨IP)', '180 图/579 音', '0', '324.1MB(zip)/334.7MB(解压)', '纳入'),
    ('Antarctics/GirlsBand-Noname-Expansion', 'Antarctics', 'GPL-3.0', '按目录全量(跨IP)', '114 图/193 音', '0', '210.6MB(zip)/215.9MB(解压)', '纳入'),
    ('Mushi1212/ShuiPoNiangShan', 'Mushi1212', 'GPL-3.0', '按目录全量(跨IP)', '165 图/614 音', '0', '88.9MB(zip)/93.0MB(解压)', '纳入'),
    ('RIsiSky/noname-yys', 'RIsiSky', 'GPL-3.0', '按目录全量(跨IP)', '107 图/21 音', '0', '50.3MB(zip)/50.8MB(解压)', '纳入'),
]
D = '2026-12-30(五批)'
for repo, author, lic, chars, imgs, skel, size, verdict in NEW_ROWS:
    info = inv[repo]
    if repo in SPECIAL:
        reason = SPECIAL[repo]
    else:
        reason = '实取 %s 核验；README 无 AI 生成素材源、无版权归官方/侵权即删条款；按包自身许可证纳入并三处同源署名' % (
            ','.join(audit[repo]['licenseFiles'].keys()) or 'LICENSE')
    rows.append(dict(zip(fields, (
        repo, author, lic, chars, imgs, skel, size, info['zip_sha256'], D, verdict, reason,
        'https://github.com/' + repo, 'crossover' if repo in CROSS else 'sanguosha',
        ','.join(audit[repo]['licenseFiles'].keys()) or 'NONE',
    ))))
for repo, reason in DENY_REASON.items():
    a = audit.get(repo, {})
    sha = '未落盘·排除分发'
    if repo in inv:
        sha = inv[repo]['zip_sha256']
    rows.append(dict(zip(fields, (
        repo, repo.split('/')[0], a.get('spdx', ['无'])[0] if a.get('licenseFiles') else '无',
        '未纳入', '未纳入', '未纳入', '未落盘(仅声明核验)', sha, D, '排除分发', reason,
        'https://github.com/' + repo, 'crossover' if repo in CROSS else 'sanguosha',
        ','.join(a.get('licenseFiles', {}).keys()) or 'NONE',
    ))))
# 为既有行补类别与 LICENSE实取
for r in rows:
    if r.get('类别') not in ('sanguosha', 'crossover'):
        r['类别'] = 'crossover' if r['仓库'] in CROSS else 'sanguosha'
    if not r.get('LICENSE实取'):
        r['LICENSE实取'] = 'LICENSE(已核)' if not r['纳入/排除'].startswith('排除') else 'NONE'
with p.open('w', encoding='utf-8', newline='') as f:
    w = csv.DictWriter(f, fieldnames=fields, delimiter='\t', lineterminator='\n')
    w.writeheader()
    w.writerows(rows)
print('catalog', len(rows), 'inc', sum(1 for r in rows if r['纳入/排除'].startswith('纳入')),
      'exc', sum(1 for r in rows if r['纳入/排除'].startswith('排除')),
      'cols', len(fields))
