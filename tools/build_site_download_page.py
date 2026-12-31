#!/usr/bin/env python3
"""从官网下载清单实测值生成官网下载区 docs/site/index.html（不写死体积）。"""
import json
from pathlib import Path

ROOT = Path('/workspace')
m = json.loads((ROOT / 'docs/site/download_manifest.json').read_text(encoding='utf-8'))
b = m['packs']['body']
e = m['packs']['ext']


def gb(v):
    return '%.3f GiB（%s B）' % (v / 1073741824, format(v, ','))


rec = m.get('reconciliation', {})
ex = m['excludedAllSources']
sh = m['sharedAuthorizedKept']
html = f'''<!doctype html>
<html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>公开线下载区</title>
<style>
body{{font-family:system-ui,sans-serif;max-width:1000px;margin:40px auto;padding:0 20px;line-height:1.7}}
.card{{border:1px solid #d5c9a8;border-radius:10px;padding:16px 20px;margin:16px 0;background:#fffdf7}}
code{{word-break:break-all}} .muted{{color:#666;font-size:.9em}}
</style>
<h1>公开线下载区（两次到位）</h1>
<p class="muted">M15 启动前实测回填：{m['policy']}；数据来源 {m['sourceCatalog']}。</p>
<p class="muted"><b>当前实测值，随授权源并入按实测回填</b>；按 2,661 角色分母尚未达到「全角色＋全配音＋全动皮」收齐口径，逐将缺项见 <code>docs/public_character_gap.tsv</code>，不得视为收齐。</p>
<div class="card">
<h2>① 本体包</h2>
<p>体积：<b>{gb(b['zip_bytes'])}</b>；条目 {b['entries']} 个（内容字节 {format(b['content_bytes'], ',')} B）。</p>
<p>包含核心程序（Java core 379 池）＋ libGDX 1.14.2 原生表现层（Android/iOS 横屏 16:9~21:9、120Hz）＋ 默认掌中群英大厅四主题 UI ＋ 全武将静态立绘与皮肤 ＋ 基础音效 ＋ 大厅/PVE/活动/代金券/将灵/官阶/会员闭环 ＋ M10 免费联机与时间基准。</p>
<p>SHA256：<code>{b['sha256']}</code></p>
<p>文件：<code>{b['file']}</code></p>
</div>
<div class="card">
<h2>② 完整扩展包（本体以外全部资源，一次性打包）</h2>
<p>体积：<b>{gb(e['zip_bytes'])}</b>；条目 {e['entries']} 个（内容字节 {format(e['content_bytes'], ',')} B）。</p>
<p>包含骨骼动画、动态皮肤、技能特效、语音包与其余全部大厅/UI 风格扩展包（含三国规则层与跨 IP 扩展角色，可在游戏设置内切换）；附总体积与 SHA256，经 M6 manifest 与 <code>tools/public_pack_import.py</code> 一键导入，支持开关/排序/热重启/回退。</p>
<p>SHA256：<code>{e['sha256']}</code></p>
<p>文件：<code>{e['file']}</code></p>
</div>
<div class="card">
<h2>实测口径与差额公示</h2>
<ul>
<li>{rec.get('note', '按授权仓跨库 blob SHA 去重实测')}</li>
<li>仅当全部来源仓/来源条目都在排除名单才排除：{ex['blobs']} blob / {format(ex['bytes'], ',')} B（{ex['basis']}）；跨仓共享的同 SHA 授权素材 {sh['blobs']} blob / {format(sh['bytes'], ',')} B 已保留。</li>
<li>两包合计 zip {format(m['totalZipBytes'], ',')} B（{gb(m['totalZipBytes'])}），不含 30+ GB 单包；按角色/按包细粒度仅作可选通道。</li>
</ul>
<p>致谢与许可证公示见 <a href="credits.html">credits.html</a>（官网致谢页、游戏内致谢、包内 NOTICE 三处同源署名）。</p>
</div>
</html>
'''
(ROOT / 'docs/site/index.html').write_text(html, encoding='utf-8')
print('written', ROOT / 'docs/site/index.html', len(html))
