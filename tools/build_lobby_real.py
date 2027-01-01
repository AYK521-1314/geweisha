#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
build_lobby_real.py — 默认大厅正式构建：直接用 tangyeyu/shousha-ui-wumingsha 真实大厅（A 类）

口径（M22 纠偏）：用户明确「用人家的游戏大厅，只要不是三国杀官方的都可以用，
自己的 UI 直接删除」。本脚本构建 A 类产物（GPL-3.0 代码 + 大厅 UI 真图真字/主题/modeb/字体），
B 类三国杀官方版权素材（皮肤/立绘/卡面/动画/语音）0 进包，换 88 仓授权池。

输出：src/android-build/hall_assets/shousha_lobby/
附带：游戏内首启致谢弹窗（可跳过，设置→关于可再次查看，88 仓名单与 INDEX.tsv 同源）
"""
import json
import shutil
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import build_lobby_placeholder as ph

SRC = ph.SRC
OUT = Path('/workspace/src/android-build/hall_assets/shousha_lobby')
LOBBY = SRC / 'assets/lobby'
ROOT = Path('/workspace')


def load_credits():
    idx = ROOT / 'licenses/INDEX.tsv'
    rows = []
    if idx.exists():
        for l in idx.read_text(encoding='utf-8').splitlines()[1:]:
            p = l.split('\t')
            if len(p) >= 2 and p[0].strip():
                rows.append({'repo': p[0].strip(), 'lic': p[1].strip(),
                             'note': (p[4].strip() if len(p) >= 5 else '')})
    return rows


THANKS_HTML = r'''
<div id="gw-thanks" style="display:none;position:fixed;inset:0;z-index:99999;background:rgba(10,7,5,.88);
     align-items:center;justify-content:center;font-family:'shousha','KaiTi',serif;color:#F0E4C8">
  <div style="width:min(780px,92vw);max-height:86vh;overflow:auto;padding:26px 30px;border:1px solid #C8A45C;
       border-radius:12px;background:linear-gradient(160deg,#2b1f16,#140e0a);box-shadow:0 18px 60px rgba(0,0,0,.7)">
    <h2 style="margin:0 0 14px;font-size:28px;color:#F5DFAE;letter-spacing:.06em">开源致谢</h2>
    <p style="line-height:1.8;font-size:16px">本项目基于无名杀（<b>libnoname/noname</b>，GPL-3.0）与开源社区大厅
      （<b>tangyeyu/shousha-ui-wumingsha</b>，GPL-3.0）构建，武将、皮肤、扩展内容来自开源社区<b>逐仓贡献</b>。</p>
    <p style="line-height:1.7;font-size:14px;color:#b8a78a">本弹窗仅在首次启动与版本大更新后出现一次，可跳过；
      随时可通过「设置 → 关于 · 致谢」再次查看完整名单。</p>
    <div style="display:flex;gap:12px;flex-wrap:wrap;margin:18px 0 12px">
      <button id="gw-thanks-start" style="padding:10px 22px;border:1px solid #C8A45C;border-radius:6px;background:linear-gradient(160deg,#F5DFAE,#C8A45C);color:#2b1a0b;font-weight:700;font-family:inherit;cursor:pointer">知道了 · 开始游戏</button>
      <button id="gw-thanks-list" style="padding:10px 22px;border:1px solid rgba(200,164,92,.55);border-radius:6px;background:rgba(20,13,9,.9);color:#EBD09A;font-family:inherit;cursor:pointer">完整致谢名单（88 仓）</button>
    </div>
    <div id="gw-thanks-body" style="display:none;max-height:46vh;overflow:auto;border-top:1px solid rgba(200,164,92,.25);padding-top:10px"></div>
  </div>
</div>
'''

THANKS_JS = r'''
<script>window.__GW_CREDITS = __CREDITS__;</script>
<script>
(function(){
  function esc(s){ return String(s||'').replace(/[&<>]/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;'}[c];}); }
  function renderCredits(){
    var box=document.getElementById('gw-thanks-body'); if(!box) return;
    var d=window.__GW_CREDITS||[];
    var h='<table style="width:100%;border-collapse:collapse;font-size:14px"><tr style="color:#C8A45C">'+
      '<th style="text-align:left;padding:5px">#</th><th style="text-align:left;padding:5px">仓库</th>'+
      '<th style="text-align:left;padding:5px">许可证</th><th style="text-align:left;padding:5px">说明</th></tr>';
    d.forEach(function(c,i){
      h+='<tr><td style="padding:4px 5px;border-top:1px solid rgba(200,164,92,.18)">'+(i+1)+'</td>'+
        '<td style="padding:4px 5px;border-top:1px solid rgba(200,164,92,.18)">'+esc(c.repo)+'</td>'+
        '<td style="padding:4px 5px;border-top:1px solid rgba(200,164,92,.18)">'+esc(c.lic)+'</td>'+
        '<td style="padding:4px 5px;border-top:1px solid rgba(200,164,92,.18);color:#a99778">'+esc(c.note)+'</td></tr>';
    });
    box.innerHTML=h+'</table>';
  }
  function showThanks(){
    renderCredits();
    var t=document.getElementById('gw-thanks');
    t.style.display='flex';
  }
  function closeThanks(){
    document.getElementById('gw-thanks').style.display='none';
    try{ localStorage.setItem('geweisha_thanks_seen_v0_1_0', String(Date.now())); }catch(e){}
  }
  document.getElementById('gw-thanks-start').addEventListener('click', closeThanks);
  document.getElementById('gw-thanks-list').addEventListener('click', function(){
    var b=document.getElementById('gw-thanks-body');
    b.style.display=(b.style.display==='none')?'block':'none';
    renderCredits();
  });
  window.Geweisha = {
    onReturn: function(){},
    openThanks: showThanks,
    toast: function(m){ console.log('[geweisha]',m); }
  };
  try{
    if(!localStorage.getItem('geweisha_thanks_seen_v0_1_0')) setTimeout(showThanks, 600);
  }catch(e){}
})();
</script>
'''


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    OUT.mkdir(parents=True)

    ph.OUT = OUT
    ph.copy_code()
    shutil.copytree(LOBBY, OUT / 'assets/lobby')
    fonts_dir = OUT / 'fonts'
    fonts_dir.mkdir(exist_ok=True)
    for f in (SRC / 'ui/assets/fonts').glob('*.woff2'):
        shutil.copy2(f, fonts_dir / f.name)
    ph.write_shell()

    idx = OUT / 'index.html'
    t = idx.read_text(encoding='utf-8')
    face = "<style>@font-face{font-family:'shousha';src:url('./fonts/FZLSFT.woff2') format('woff2');font-display:swap}</style>\n"
    t = t.replace('</head>', face + '</head>', 1)
    t = t.replace('</body>', THANKS_HTML + '\n' + '</body>', 1)
    t = t.replace('</body>', THANKS_JS.replace('__CREDITS__', json.dumps(load_credits(), ensure_ascii=False)) + '\n</body>', 1)
    idx.write_text(t, encoding='utf-8')

    bad = [p for p in OUT.rglob('*') if p.is_file()
           and ('skins-index' in str(p.relative_to(OUT)) or '/skins/' in str(p.relative_to(OUT)))]
    print('  皮肤目录口径:', 'CLEAN' if not bad else bad)
    total = sum(p.stat().st_size for p in OUT.rglob('*') if p.is_file())
    print(f'== done: {OUT}, {total/1024/1024:.2f} MiB, credits={len(load_credits())} ==')


if __name__ == '__main__':
    main()
