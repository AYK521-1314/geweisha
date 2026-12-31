#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把上传的原创国风大厅样张 v2 原样装进 Android WebView。

原则：
- 样张的 <style> 与 #stage1/#stage2/#stage3 DOM 逐字原样提取，不做「照着坐标重画」。
- 仅在末尾追加 @font-face（指向 APK 内置 OFL 思源宋体）、等比缩放容器与 JS 交互桥接。
- 交互通过 GeweishaBridge 调原生 core MatchSession / 资源校验 / 主题切换。
"""
from pathlib import Path
import re
import sys

SRC = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(
    "/root/uploads/1798722458052189960-戈帷杀_原创国风大厅样张_v2_20261231.html"
)
OUT = Path("src/android-build/hall_assets/orig_guofeng/index.html")

text = SRC.read_text(encoding="utf-8")

# 1) 原样 <style>
css_start = text.index("<style")
css_end = text.index("</style>", css_start) + len("</style>")
css = text[css_start:css_end]

# 2) 原样 SVG symbol 定义
sym_start = text.index('<svg data-page-node-id="svLhiG2AjAdpUkzqqcTOeu"')
sym_end = text.index("</svg>", sym_start) + len("</svg>")
svg_sym = text[sym_start:sym_end]


def extract_stage(stage_id: str) -> str:
    m = re.search(r'<div\b[^>]*\bid="' + stage_id + r'"[^>]*>', text)
    if not m:
        raise RuntimeError("missing stage " + stage_id)
    start = m.start()
    depth = 0
    for tag in re.finditer(r"<(/?)div\b[^>]*>", text[start:]):
        depth += -1 if tag.group(1) else 1
        if depth == 0:
            return text[start : start + tag.end()]
    raise RuntimeError("unclosed stage " + stage_id)


stage1 = extract_stage("stage1")
stage2 = extract_stage("stage2")
stage3 = extract_stage("stage3")

EXTRA_CSS = """
/* ============ 以下为 APK 内嵌追加：不改动上方任何一行样张 CSS ============ */
@font-face{font-family:"GeweishaSerif";src:url("../font/NotoSerifSC-GB2312.otf") format("opentype");
  font-weight:100 900;font-style:normal;font-display:block}
:root{--serif:"GeweishaSerif","Noto Serif SC","Source Han Serif SC","Songti SC","STSong","SimSun",serif}
html,body{width:100%;height:100%;overflow:hidden;background:#070504;user-select:none;-webkit-user-select:none}
.viewport{position:fixed;inset:0;overflow:hidden;background:#070504}
.stage-wrap{position:absolute;left:0;top:0;width:1920px;height:var(--gwH,1080px);margin:0;padding:0;
  border-radius:0;box-shadow:none;transform-origin:top left;overflow:hidden}
.stage{display:none}
.stage.active{display:block}

/* ===== 宽屏铺满改造：宽度铺满视口、高度自适应、纵向锚边（不再 16:9 居中留黑边） ===== */
:root{--gwH:1080px}
.stage{width:1920px;height:var(--gwH,1080px)}
.lb-top{top:0}
.lb-bottom{top:auto;bottom:0}
.mode-tag{top:auto;bottom:288px}
.modes-bar{top:auto;bottom:182px}
.grow-card{bottom:126px}
.rr-bottom{bottom:122px}
/* 品牌区随高度轻微浮动，超宽屏时不贴死顶部 */
.brand-lock{top:max(126px,calc((var(--gwH,1080px) - 1080px) * .34 + 158px))}
/* 更多面板：宽屏下居中 + 整体缩放，保证任何高度不溢出 */
.more-panel{top:92px;height:805px;bottom:auto;left:50%;right:auto;margin-left:-680px;
  overflow:hidden;transform-origin:top center;transform:scale(var(--gwMoreScale,1))}
/* 主题页：标题/网格/操作条整体等比缩放并水平居中，不压底部操作条 */
.theme-head{left:50%;right:auto;width:1728px;top:112px;transform-origin:top center;
  transform:translateX(-50%) scale(var(--gwThemeScale,1))}
.theme-grid{left:50%;top:220px;transform-origin:top center;
  transform:translateX(-50%) scale(var(--gwThemeScale,1))}
.theme-ops{left:50%;right:auto;width:1728px;bottom:110px;transform-origin:bottom center;
  transform:translateX(-50%) scale(var(--gwThemeScale,1))}

/* 武将谱 / 皮肤鉴赏：沿用样原色板与 .lb-top/.lb-bottom/.more-panel 体系 */
.gw-overlay{position:absolute;inset:0;z-index:8;background:linear-gradient(160deg,rgba(20,16,14,.98),rgba(7,5,4,.98))}
.gw-head{position:absolute;left:0;top:0;width:1920px;height:96px;z-index:3;display:flex;align-items:center;
  padding:0 32px;gap:24px;background:linear-gradient(180deg,rgba(8,5,4,.96),rgba(8,5,4,.55) 70%,rgba(8,5,4,0));
  border-bottom:1px solid rgba(200,164,92,.18)}
.gw-head h2{font-size:40px;font-weight:800;letter-spacing:.12em;
  background:linear-gradient(180deg,#FFF1D0,#E3C27E 46%,#A47C3A);-webkit-background-clip:text;
  background-clip:text;color:transparent}
.gw-head .gw-sub{font-size:17px;color:#b3a284;letter-spacing:.08em;margin-left:8px}
.gw-back{margin-left:auto;height:48px;padding:0 26px;border-radius:6px;font-size:19px;letter-spacing:.12em;
  color:#2b1a0b;font-weight:700;background:linear-gradient(160deg,#F5DFAE,#C8A45C 55%,#9a7638);
  border:1px solid rgba(255,238,198,.55)}
.gw-body{position:absolute;left:48px;top:122px;right:48px;bottom:132px;display:flex;gap:28px}
.gw-grid{flex:0 0 1280px;display:grid;grid-template-columns:repeat(5,242px);grid-auto-rows:170px;gap:16px;
  overflow-y:auto;padding:4px 8px 12px 4px}
.gw-card{position:relative;border-radius:9px;overflow:hidden;cursor:pointer;padding:10px;
  background:linear-gradient(150deg,rgba(34,25,18,.95),rgba(13,9,7,.97));
  border:1px solid rgba(200,164,92,.26);display:flex;align-items:center;gap:10px}
.gw-card:hover,.gw-card.sel{border-color:rgba(235,208,154,.85);background:rgba(200,164,92,.1)}
.gw-card img{width:112px;height:146px;object-fit:cover;border-radius:6px;border:1px solid rgba(200,164,92,.45);
  background:#150e09}
.gw-card .gw-meta{display:flex;flex-direction:column;gap:7px;min-width:0}
.gw-card .gw-n{font-size:26px;font-weight:700;color:#F0E4C8;letter-spacing:.06em}
.gw-card .gw-f{font-size:15px;color:#d8bd88;letter-spacing:.06em}
.gw-card .gw-s{font-size:14px;color:#a99778;line-height:1.5}
.gw-detail{flex:1;border-radius:12px;padding:22px;display:flex;flex-direction:column;align-items:center;gap:16px;
  background:linear-gradient(160deg,rgba(30,22,16,.95),rgba(10,7,5,.98));
  border:1px solid rgba(200,164,92,.32);box-shadow:0 18px 44px rgba(0,0,0,.5);overflow:hidden}
.gw-detail .gw-art{width:100%;height:600px;object-fit:contain;border-radius:8px;
  border:1px solid rgba(200,164,92,.35);background:#0d0907}
.gw-detail .gw-title{font-size:36px;font-weight:700;color:#EBD09A;letter-spacing:.1em}
.gw-detail .gw-line{font-size:18px;color:#cbb894;letter-spacing:.06em;text-align:center;line-height:1.7}
.gw-detail .gw-skill{font-size:20px;color:#f0dcae;letter-spacing:.08em;text-align:center}
.gw-foot{position:absolute;left:0;bottom:0;width:1920px;height:96px;display:flex;align-items:center;
  justify-content:space-between;padding:0 36px;border-top:1px solid rgba(200,164,92,.18);
  background:linear-gradient(0deg,rgba(6,4,3,.98),rgba(12,8,6,.9) 72%,rgba(12,8,6,0));
  font-size:16px;color:#a49376;letter-spacing:.06em}
.gw-toast{position:absolute;left:50%;bottom:132px;transform:translateX(-50%);z-index:20;
  padding:14px 34px;border-radius:8px;font-size:20px;letter-spacing:.06em;color:#F0E4C8;
  background:rgba(20,14,10,.96);border:1px solid rgba(200,164,92,.55);
  box-shadow:0 12px 32px rgba(0,0,0,.6);opacity:0;pointer-events:none;transition:opacity .22s}
.gw-toast.on{opacity:1}
"""

EXTRA_HTML = """
<div class="gw-overlay" id="stageCodex" style="display:none">
  <header class="gw-head"><h2>武将谱</h2><span class="gw-sub">26 名标准武将 · 真实技能 · 授权开源立绘</span>
    <button class="gw-back" data-gw-back>返回大厅</button></header>
  <div class="gw-body"><div class="gw-grid" id="codexGrid"></div>
    <div class="gw-detail"><img class="gw-art" id="codexArt" alt=""><div class="gw-title" id="codexName"></div>
      <div class="gw-line" id="codexFaction"></div><div class="gw-skill" id="codexSkills"></div></div></div>
  <div class="gw-foot"><span>点击卡片查看立绘与技能</span><span>v0.1.0 · 免费非商业 · 88 仓开源资源署名</span></div>
</div>
<div class="gw-overlay" id="stageSkins" style="display:none">
  <header class="gw-head"><h2>皮肤鉴赏</h2><span class="gw-sub">26 套开源卡面原画 · 逐张可放大查看</span>
    <button class="gw-back" data-gw-back>返回大厅</button></header>
  <div class="gw-body"><div class="gw-grid" id="skinGrid"></div>
    <div class="gw-detail"><img class="gw-art" id="skinArt" alt=""><div class="gw-title" id="skinName"></div>
      <div class="gw-line" id="skinSub"></div></div></div>
  <div class="gw-foot"><span>卡面来自授权开源资源包，逐文件可溯源</span><span>v0.1.0 · 免费非商业</span></div>
</div>
<div class="gw-toast" id="gwToast"></div>
"""

JS = r"""
(function(){
  var BR = window.GeweishaBridge;
  var ids = ['stage1','stage2','stage3','stageCodex','stageSkins'];
  var cur = 'stage1';
  var toastTimer = null;

  function toast(msg){
    var t=document.getElementById('gwToast');
    t.textContent=msg; t.classList.add('on');
    clearTimeout(toastTimer);
    toastTimer=setTimeout(function(){t.classList.remove('on');}, 2600);
  }
  function show(id){
    if(ids.indexOf(id)<0) id='stage1';
    ids.forEach(function(x){
      var e=document.getElementById(x);
      if(!e) return;
      e.style.display = (x===id) ? 'block' : 'none';
      e.classList.toggle('active', x===id);
    });
    cur=id;
  }
  function fit(){
    var vw=window.innerWidth, vh=window.innerHeight;
    var s=vw/1920, H=vh/s;
    var minH=860, maxH=1500;
    if(H<minH){ H=minH; s=vh/H; }
    if(H>maxH){ H=maxH; s=vh/H; }
    var root=document.documentElement;
    root.style.setProperty('--gwH', H+'px');
    var w=1920*s, h=H*s;
    var ox=(vw-w)/2, oy=(vh-h)/2;
    var wrap=document.getElementById('stageWrap');
    wrap.style.width='1920px';
    wrap.style.height=H+'px';
    wrap.style.transform='translate('+ox+'px,'+oy+'px) scale('+s+')';
    root.style.setProperty('--gwMoreScale', Math.min(1,(H-132)/805));
    root.style.setProperty('--gwThemeScale', Math.min(1,(H-400)/668));
    root.style.setProperty('--gwHpx', H);
  }
  window.addEventListener('resize', fit);
  window.addEventListener('orientationchange', function(){ setTimeout(fit, 60); });
  fit();

  function call(name, args){
    try{ if(BR && typeof BR[name]==='function') return BR[name].apply(BR,args||[]); }
    catch(e){ toast('调用原生失败：'+e); }
    return null;
  }
  function textOf(el){ return (el && el.textContent || '').trim(); }

  // 模式页签 → 真实对局
  var s1=document.getElementById('stage1');
  var modes=s1.querySelectorAll('.modes-bar .mode-tab');
  var modeCount={'历练场':4,'玉璧场':5,'排位赛':5,'经典场':5};
  modes.forEach(function(a){
    a.addEventListener('click', function(e){
      e.stopPropagation();
      var name=textOf(a);
      if(name==='开房间'){ toast('离线版本不提供房间码联机，请选择左侧场次直接开局'); return; }
      call('startMatch',[name, modeCount[name]||5]);
    });
  });

  // 资源校验
  var fix=s1.querySelector('.tb-fix');
  if(fix) fix.addEventListener('click', function(e){
    e.stopPropagation();
    var r=call('resourceCheck',[]);
    toast(r || '资源校验完成');
  });

  // 底栏入口
  s1.querySelectorAll('.bb-item').forEach(function(a){
    a.addEventListener('click', function(e){
      e.stopPropagation();
      var name=textOf(a).replace(/[^\u4e00-\u9fa5]/g,'');
      if(name==='武将'){ showCodex(); }
      else if(name==='皮肤'){ showSkins(); }
      else if(name==='更多'){ show('stage2'); }
      else { toast(name+'：离线同人版本暂未开放此入口'); }
    });
  });
  s1.querySelector('.bb-chat').addEventListener('click', function(e){
    e.stopPropagation(); toast('离线版本无世界频道聊天');
  });

  // 左/右活动栏
  s1.querySelectorAll('.rail-item, .rr-btn, .rr-act, .rr-promo, .ling, .tb-shop, .tb-sm, .grow-card, .rr-bottom .acc').forEach(function(a){
    a.addEventListener('click', function(e){
      e.stopPropagation();
      var name=textOf(a);
      if(name.indexOf('将星录')>=0){ showCodex(); return; }
      toast(name.slice(0,16)+'：离线同人版本不含线上运营活动');
    });
  });

  // 双击大厅 → 主题页
  var dbl=0;
  s1.addEventListener('dblclick', function(){ show('stage3'); });

  // 更多面板
  var s2=document.getElementById('stage2');
  var mpc=s2.querySelector('.mpc');
  if(mpc) mpc.addEventListener('click', function(e){ e.stopPropagation(); show('stage1'); });
  s2.querySelectorAll('.g-item').forEach(function(a){
    a.addEventListener('click', function(e){
      e.stopPropagation();
      var n=textOf(a);
      if(n.indexOf('战绩')>=0 || n.indexOf('战功')>=0){ showCodex(); return; }
      toast(n+'：离线同人版本暂未开放');
    });
  });

  // 主题页：默认卡与原样 7 套开源主题
  var s3=document.getElementById('stage3');
  var cards=s3.querySelectorAll('.tcard');
  cards.forEach(function(c, i){
    c.style.cursor='pointer';
    c.addEventListener('click', function(e){
      e.stopPropagation();
      if(i===0){ call('selectTheme',['orig_guofeng']); show('stage1'); return; }
      var tn=textOf(c.querySelector('.tname'));
      call('selectTheme',[tn]);
    });
  });
  var defBtn=s3.querySelector('.btn-def');
  if(defBtn) defBtn.addEventListener('click', function(e){
    e.stopPropagation(); call('selectTheme',['orig_guofeng']); show('stage1');
  });

  // 武将谱 / 皮肤鉴赏数据（与原生 CodexView 同源）
  var heroes=null;
  function loadHeroes(){
    if(heroes) return heroes;
    var raw=call('getCodexJson',[]);
    if(raw){ try{ heroes=JSON.parse(raw); }catch(e){ heroes=[]; } }
    return heroes || [];
  }
  function fillGrid(kind){
    var data=loadHeroes();
    var grid=document.getElementById(kind==='skins'?'skinGrid':'codexGrid');
    grid.innerHTML='';
    if(!data.length){
      grid.innerHTML='<div style="grid-column:1/-1;padding:40px;font-size:22px;color:#bfb08f">未读取到武将资源</div>';
      return;
    }
    data.forEach(function(h, idx){
      var d=document.createElement('div');
      d.className='gw-card'+(idx===0?' sel':'');
      var img=document.createElement('img');
      img.src=kind==='skins'?h.card:h.avatar;
      img.alt=h.name;
      var m=document.createElement('div'); m.className='gw-meta';
      var n=document.createElement('div'); n.className='gw-n'; n.textContent=h.name;
      var f=document.createElement('div'); f.className='gw-f'; f.textContent=h.faction+' · 体力 '+h.hp;
      var s=document.createElement('div'); s.className='gw-s'; s.textContent=h.skills.join(' / ');
      m.appendChild(n); m.appendChild(f); m.appendChild(s);
      d.appendChild(img); d.appendChild(m);
      d.addEventListener('click', function(){
        grid.querySelectorAll('.gw-card').forEach(function(x){x.classList.remove('sel');});
        d.classList.add('sel');
        selectHero(kind,h);
      });
      grid.appendChild(d);
    });
    selectHero(kind,data[0]);
  }
  function selectHero(kind,h){
    if(!h) return;
    if(kind==='skins'){
      document.getElementById('skinArt').src=h.card||'';
      document.getElementById('skinName').textContent=h.name+' · 开源卡面';
      document.getElementById('skinSub').textContent=h.faction+' 势力 · 体力 '+h.hp+' · '+h.skills.join(' / ');
    }else{
      document.getElementById('codexArt').src=h.avatar||'';
      document.getElementById('codexName').textContent=h.name;
      document.getElementById('codexFaction').textContent=h.faction+' 势力 · 体力 '+h.hp;
      document.getElementById('codexSkills').textContent='技能：'+h.skills.join(' · ');
    }
  }
  function showCodex(){ fillGrid('codex'); show('stageCodex'); }
  function showSkins(){ fillGrid('skins'); show('stageSkins'); }
  document.querySelectorAll('[data-gw-back]').forEach(function(b){
    b.addEventListener('click', function(){ show('stage1'); });
  });

  // 原生返回大厅回调
  window.Geweisha = {
    onReturn: function(){ show('stage1'); },
    toast: toast,
    show: show
  };
  show('stage1');
})();
"""

html = (
    "<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n"
    "<meta charset=\"UTF-8\">\n"
    "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no\">\n"
    "<title>戈帷杀 · 原创国风大厅</title>\n"
    + css.replace("</style>", EXTRA_CSS + "\n</style>", 1)
    + "\n</head>\n<body>\n"
    + svg_sym
    + "\n<div class=\"viewport\"><div class=\"stage-wrap\" id=\"stageWrap\">\n"
    + stage1 + "\n" + stage2 + "\n" + stage3 + "\n" + EXTRA_HTML
    + "\n</div></div>\n<script>\n" + JS + "\n</script>\n</body>\n</html>\n"
)

OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(html, encoding="utf-8")
print("stage1 chars:", len(stage1), "stage2:", len(stage2), "stage3:", len(stage3))
print("css chars:", len(css), "output:", OUT, "bytes:", OUT.stat().st_size)
