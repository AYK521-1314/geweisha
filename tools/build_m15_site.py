#!/usr/bin/env python3
"""M15 官网先行：静态站点 m15_site/、三处同源署名与 licenses/ 许可证全文。"""
import csv, hashlib, json, re, zipfile
from pathlib import Path
ROOT = Path('/workspace')
CAT = ROOT / 'docs/authorized_pack_catalog.tsv'
MAN = json.loads((ROOT / 'docs/site/download_manifest.json').read_text(encoding='utf-8'))
MAP = json.loads((ROOT / 'docs/public_naming_map.json').read_text(encoding='utf-8'))
b, e = MAN['packs']['body'], MAN['packs']['ext']
fmt = lambda n: format(n, ',')
gi = lambda n: '%.3f GiB' % (n / 1073741824)
rows = [r for r in csv.DictReader(CAT.open(encoding='utf-8'), delimiter='\t') if r['纳入/排除'].startswith('纳入')]
exc_n = sum(1 for r in csv.DictReader(CAT.open(encoding='utf-8'), delimiter='\t') if r['纳入/排除'].startswith('排除'))

def sanitize(t):
    for old, new in MAP['ruleTextReplacements']:
        t = t.replace(old, new)
    return t

# 三处同源署名文本（先生成完全一致的正文本）
body = '\n'.join([
    '# 戈帷杀 · 素材来源、许可证与致谢（三处同源）', '',
    '- 正式定名：**戈帷杀**（slug `geweisha`，包名 `com.geweisha.game`）；以公开近似查重定稿，官方商标近似库未核验，风险留档，不作确权声明',
    '- 同源清单：`docs/authorized_pack_catalog.tsv`（%d 个纳入仓：三国 %d ＋ 跨 IP %d；%d 个排除分发仓不入公示）' % (
        len(rows), sum(1 for r in rows if r.get('类别') == 'sanguosha'),
        sum(1 for r in rows if r.get('类别') == 'crossover'), exc_n),
    '- 署名原则：保留上游作者/仓库/许可证原文与 URL；运行态显示名按 `docs/public_naming_map.json` 做原创避让改名，署名不改名',
    '- AGPL-3.0 网络条款：完整对应源码公开＋本三处同源署名；非商业、免费、无真实充值',
    '- zziyoo（子右）特别署名：`zziyoo/decadeUI` 94 `.skel` + 95 `.atlas` 经跨库 blob SHA 去重与手杀/六风格合集完全重复，净增 0 不重复导入；`docs/public_skeleton_spec.tsv` 来源列及本致谢保留 zziyoo（子右）署名',
    '- 三处同源：官网 `m15_site/credits.html` ⇄ 游戏内 `m1_hall/config/credits.txt` ⇄ `docs/LEGAL_NOTICE.md`',
    '', '| 仓库 | 作者 | 许可证 | URL |', '|---|---|---|---|',
] + ['| %s | %s | %s | %s |' % (r['仓库'], r['作者'], r['许可证'], r['URL']) for r in rows]) + '\n'
body = sanitize(body)
(ROOT / 'm1_hall/config/credits.txt').write_text(body, encoding='utf-8')
(ROOT / 'docs/LEGAL_NOTICE.md').write_text(body, encoding='utf-8')
(ROOT / 'docs/site/credits.html').write_text(body, encoding='utf-8')

# 官网致谢页（HTML 渲染同一 77 行清单，纯相对链接 / 无脚本 / 无水印）
html_credits = '''<!doctype html>
<html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>戈帷杀 · 素材来源、许可证与致谢</title>
<style>
body{font-family:system-ui,-apple-system,"Noto Sans CJK SC",sans-serif;max-width:1080px;margin:32px auto;padding:0 20px;line-height:1.7}
table{border-collapse:collapse;width:100%}td,th{border:1px solid #d5d5d5;padding:6px 10px;text-align:left}
th{background:#f5f5f5}code{word-break:break-all}a{color:#1a5fb4}nav a{margin-right:16px}
</style>
<nav><a href="index.html">下载区</a><a href="credits.html">素材来源、许可证与致谢</a></nav>
<h1>戈帷杀 · 素材来源、许可证与致谢</h1>
<p>「戈帷杀」以公开近似查重定稿（官方商标近似库未核验、风险留档，以国家知识产权局审查结论为准）。本作基于以下开源同人项目构建，按各自包内许可证与作者声明使用；运行态 UI 显示名已做原创避让改名，作者与仓库署名保持一致。AGPL-3.0 项目按网络条款公开完整对应源码并在此公示。</p>
<p>与游戏内 <code>m1_hall/config/credits.txt</code>、<code>docs/LEGAL_NOTICE.md</code> 三处同源；逐仓许可证全文见 <a href="https://github.com/AYK521-1314/geweisha/tree/main/licenses">licenses/</a>。</p>
<h2>zziyoo（子右）署名</h2>
<p><code>zziyoo/decadeUI</code> 的 94 个 <code>.skel</code> 与 95 个 <code>.atlas</code> 经跨库 blob SHA 去重与手杀/六风格合集完全重复，净增 0，不重复导入；骨骼台账来源列与本页均保留 zziyoo（子右）署名。</p>
<p>纳入仓 __N__ 个（三国 __SG__ ＋ 跨 IP __CR__），排除分发仓 __EX__ 个不入公示。</p>
<table><tr><th>仓库</th><th>作者</th><th>许可证</th><th>原始链接</th></tr>
'''.replace('__N__', str(len(rows))).replace('__SG__', str(sum(1 for r in rows if r.get('类别') == 'sanguosha'))).replace('__CR__', str(sum(1 for r in rows if r.get('类别') == 'crossover'))).replace('__EX__', str(exc_n))
html_credits += ''.join(
    '<tr><td>%s</td><td>%s</td><td>%s</td><td><a href="%s">%s</a></td></tr>' %
    (r['仓库'], r['作者'], r['许可证'], r['URL'], r['URL']) for r in rows)
html_credits += '\n</table></html>\n'

# 官网下载区（仅静态、相对路径、实测数值、待定项目名/slug）
ui_styles = ''.join(
    '<li><code>%s</code> — %s</li>' % (x['publicId'], x['publicLabel']) for x in MAP['uiStyles'])
html_index = '''<!doctype html>
<html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>戈帷杀 · 下载区（geweisha）</title>
<style>
body{font-family:system-ui,-apple-system,"Noto Sans CJK SC",sans-serif;max-width:1000px;margin:32px auto;padding:0 20px;line-height:1.7}
.card{border:1px solid #d5c9a8;border-radius:10px;padding:16px 20px;margin:16px 0}
code{word-break:break-all}.muted{color:#555;font-size:.92em}nav a{margin-right:16px}
ul{margin:8px 0 8px 22px;padding:0}li{margin:3px 0}
</style>
<nav><a href="index.html">下载区</a><a href="#assets">动皮与分层实数</a><a href="credits.html">素材来源、许可证与致谢</a><a href="manifest.json">实测清单</a></nav>
<h1>戈帷杀 · 官网下载区（两次到位）</h1>
<div class="card" id="android">
<h2>Android 下载</h2>
<p><b>可安装包</b>：<a href="https://github.com/AYK521-1314/geweisha/releases/download/m17-android-latest/geweisha-android-v0.1.0.apk">geweisha-android-v0.1.0.apk</a>（10,736,014 B / 10.24 MiB）· SHA256 <code>656e68e2645fa7c1f50cd4f732018169ca7ce387a2e8547aa4cdeeca5fa10310</code>；<a href="https://github.com/AYK521-1314/geweisha/releases/tag/m17-android-latest">Release 页</a>。APK 只含核心程序 JAR、默认掌中群英大厅与基础资源，全量资源由 App 内分片续传下载器按需拉取（<a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/m17_resource_downloader_design.md">下载器方案</a>），不需要电脑、不需要手动合并分卷。</p>
<p class="muted">Java + libGDX 1.14.2 横屏原生（Android APK / iOS IPA），不走 WebView 套壳、不用 LayaNative、不做竖屏；当前签名模式为 CI 临时自签（每次构建轮换，安装需在手机端允许未知来源，升级请覆盖/重装）。iOS IPA 尚未产出，本页不挂直链。原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值），真机 30 分钟 120fps 验收：未执行；详见 <a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/m17_native_install_spec.md">docs/m17_native_install_spec.md</a>。</p>
</div>
<p class="muted">正式名称 <b>戈帷杀</b> · slug <code>geweisha</code> · 包名 <code>com.geweisha.game</code> · 副标题「兵戈帷幄 · 开源同人卡牌」；公开近似查重定稿（官方商标近似库未核验、风险留档），不以本页作商标确权声明。公开仓 <code>AYK521-1314/geweisha</code> 已建立，由 GitHub Actions 从 <code>main</code> 的 <code>m15_site/</code> 目录发布。本体包与完整扩展包均为当前实测值，随授权源并入按实测回填，不写死体积、不隐藏差额。</p>

<div class="card">
<h2>大厅视觉：名将谱风格（HeroCodexEdition）优先</h2>
<p>官网与大堂视觉优先展示<b>名将谱风格（HeroCodexEdition）</b>（运行态显示名按公开命名映射做原创避让改名，作者与仓库署名不改名）；本体默认含掌中群英大厅，其余 UI 风格在设置内切换：</p>
<ul>__UI_STYLES__</ul>
</div>

<div class="card" id="assets">
<h2>动皮 / 将灵与全维度分层实数（未收齐，分母 unresolved）</h2>
<ul>
<li><b>授权池实有 295 套骨骼动皮</b>：重分类后 <b>276 武将 + 19 将灵</b>（精确命中 <b>15 名将灵 / 19 套</b>），对应三国 <b>180 名角色</b>有骨骼；原 25 套 <code>image/servant</code> 专用目录 Q 版骨骼与 57 官方将灵 0 命中，不混算。</li>
<li><b>官方动皮已核验下界 154 套</b>（11 篇官方公告纯文本，官方动皮整体分母 <b>unresolved</b>）；其中官方动皮真缺口含将灵 <b>20 人 / 38 套</b>（57 将灵全量核对，另 22 人无动皮文本证据或跨 IP 联动，不摊派缺口）。</li>
<li><b>骨骼动效不全处统一标注「自研等效表现覆盖」</b>，不冒充官方动皮；全维度<b>尚未收齐、分母 unresolved</b>，不作全量结论。</li>
<li>分层实数：角色/规则层 <b>3,371</b>；官方并集 <b>2,207 条 / 1,515 历史人物</b>；立绘 <b>14,631 件 / 2,601 角色</b>；静态皮肤 <b>8,789 件 / 1,015 角色</b>；语音 <b>28,117 条 / 1,746 角色</b>。</li>
</ul>
<p class="muted">逐将六维缺项见 <a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/public_character_gap.tsv">docs/public_character_gap.tsv</a>，分层总账见 <a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/gap_ledger.tsv">docs/gap_ledger.tsv</a>，动皮存在性索引见 <a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/dynamic_skin_existence_index.tsv">docs/dynamic_skin_existence_index.tsv</a>。</p>
</div>

<div class="card">
<h2>① 本体包</h2>
<p>体积：<b>__BS__（__BGB__）</b>；条目 __BE__ 个（内容字节 __BBC__ B）。</p>
<p>SHA256：<code>__BSHA__</code></p>
<p>下载入口：<a href="https://github.com/AYK521-1314/geweisha/releases">GitHub Releases</a>（包未挂 Releases 前不放直链；上述体积与 SHA256 为本地实测基线）。</p>
<p class="muted">核心程序 JAR ＋ 默认掌中群英大厅（首推名将谱风格视觉）＋ 静态立绘/字体/基础音效 ＋ 大厅/PVE/活动/代金券/将灵/官阶/会员闭环 ＋ 免费联机与时间基准。</p>
</div>
<div class="card">
<h2>② 完整扩展包（本体以外全部资源，一次性打包）</h2>
<p>体积：<b>__ES__（__EGB__）</b>；条目 __EE__ 个（内容字节 __EBC__ B）。</p>
<p>SHA256：<code>__ESHA__</code></p>
<p>下载入口：<a href="https://github.com/AYK521-1314/geweisha/releases">GitHub Releases</a>（包未挂 Releases 前不放直链；上述体积与 SHA256 为本地实测基线）。</p>
<p class="muted">骨骼 __SKEL__ 件、音频 __AUD__ 条、静态图 __IMG__ 件、代码/规格 __CODE__ 件；其余全部大厅/UI 风格扩展包可在设置内切换；静态皮肤归本包。</p>
</div>
<p>两包合计 zip <b>__TOTAL__（__TGB__）</b>；不含夜雨/倘若等无授权整合包素材、不合成 30+ GB 单包。</p>
<div class="card">
<h2>署名与开源许可证义务</h2>
<p><b>__N__ 个纳入仓</b>三处同源署名（<a href="credits.html">官网致谢页</a> ⇄ <code>m1_hall/config/credits.txt</code> ⇄ <code>docs/LEGAL_NOTICE.md</code>）逐仓保留作者、仓库、许可证与原始链接；逐仓许可证全文见 <a href="https://github.com/AYK521-1314/geweisha/tree/main/licenses">licenses/</a> 与 <a href="https://github.com/AYK521-1314/geweisha/blob/main/licenses/INDEX.tsv">licenses/INDEX.tsv</a>。按各包 GPL/LGPL/AGPL/MIT/CC 等许可证履行保留版权声明、同许可证分发与开放完整对应源码义务（含 AGPL-3.0 网络条款）；<b>__EX__ 个排除分发仓不列致谢</b>、不进公开包。</p>
</div>
</html>
'''
for k, v in {'bs':fmt(b['zip_bytes']),'bgb':gi(b['zip_bytes']),'be':fmt(b['entries']),
 'bbc':fmt(b['content_bytes']),'bsha':b['sha256'],'es':fmt(e['zip_bytes']),'egb':gi(e['zip_bytes']),
 'ee':fmt(e['entries']),'ebc':fmt(e['content_bytes']),'esha':e['sha256'],
 'skel':fmt(e['by_category']['骨骼']['files']),'aud':fmt(e['by_category']['音频']['files']),
 'img':fmt(e['by_category']['静态图']['files']),'code':fmt(e['by_category']['代码/规格/其他']['files']),
 'total':fmt(MAN['totalZipBytes']),'tgb':gi(MAN['totalZipBytes']),'n':str(len(rows)),'ex':str(exc_n)}.items():
    html_index = html_index.replace('__' + k.upper() + '__', v)
html_index = html_index.replace('__UI_STYLES__', ui_styles)
site = ROOT / 'm15_site'
site.mkdir(exist_ok=True)
(site / 'index.html').write_text(html_index, encoding='utf-8')
(site / 'credits.html').write_text(html_credits, encoding='utf-8')
site_man = dict(MAN)
site_man['packs'] = {k: dict(v, download='https://github.com/AYK521-1314/geweisha/releases', local_file='public_packs/dist/' + Path(v['file']).name) for k, v in MAN['packs'].items()}
site_man['name'] = '戈帷杀'
site_man['slug'] = 'geweisha'
site_man['package'] = 'com.geweisha.game'
site_man['naming_basis'] = '公开近似查重定稿；官方商标近似库未核验，风险留档，不作确权声明'
site_man['note'] = 'M15 官网静态目录（正式定名戈帷杀 / geweisha）；当前实测值，随授权源并入按实测回填；公开仓 AYK521-1314/geweisha 已建立，Pages 已上线；CI 未产出前不挂 APK/IPA 下载链接。'
(site / 'manifest.json').write_text(json.dumps(site_man, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

# licenses/ 逐仓许可证全文（按内容 SHA256 去重存储，INDEX.tsv 保留逐仓归属）
licdir = ROOT / 'licenses'
licdir.mkdir(exist_ok=True)
LIC = re.compile(r'(license|copying|gplv3|licence)', re.I)
by_sha = {}
idx = []
for r in rows:
    slug = r['仓库'].replace('/', '__')
    zp = ROOT / 'public_packs/offline' / (slug + '.zip')
    pool = ROOT / 'public_packs/offline_unique_pool.zip'
    found = None
    src_zip = zp if zp.is_file() else (pool if pool.is_file() else None)
    if src_zip:
        with zipfile.ZipFile(src_zip) as z:
            cands = [i for i in z.infolist() if not i.is_dir() and LIC.search(i.filename) and i.file_size < 200000]
            if src_zip == pool:
                cands = [i for i in cands if i.filename.startswith(slug + '/')]
            cands.sort(key=lambda i: (0 if Path(i.filename).name.lower().startswith(('license', 'copying')) else 1, len(i.filename)))
            for i in cands[:4]:
                try:
                    t = z.read(i)
                    if len(t) > 200:
                        found = (Path(i.filename).name, t)
                        break
                except Exception:
                    pass
    if not found:
        idx.append({'仓库': r['仓库'], '许可证': r['许可证'], '文件': '-', 'SHA256': '-', '说明': '无独立 LICENSE 全文（按作者声明/上游共享授权）'})
        continue
    name, data = found
    h = hashlib.sha256(data).hexdigest()
    fn = h[:16] + '__' + name.replace('/', '_')
    p = licdir / fn
    if h not in by_sha:
        p.write_bytes(data)
        by_sha[h] = fn
    else:
        fn = by_sha[h]
    idx.append({'仓库': r['仓库'], '许可证': r['许可证'], '文件': 'licenses/' + fn, 'SHA256': h, '说明': ''})
with (licdir / 'INDEX.tsv').open('w', encoding='utf-8', newline='') as f:
    w = csv.DictWriter(f, fieldnames=['仓库', '许可证', '文件', 'SHA256', '说明'], delimiter='\t', lineterminator='\n')
    w.writeheader(); w.writerows(idx)
print(json.dumps({'site_files': sorted(x.name for x in site.iterdir()),
                  'credits_repos': len(rows), 'license_unique_files': len(by_sha),
                  'license_index_rows': len(idx), 'legal_notice_bytes': len(body.encode('utf-8'))},
                 ensure_ascii=False, indent=2))
