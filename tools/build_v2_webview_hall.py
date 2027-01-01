#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把上传的原创国风大厅样张 v2 原样装进 Android WebView（v3）。

- 样张 <style> 与 #stage1/#stage2/#stage3 DOM 逐字原样提取，不做「照着坐标重画」。
- 追加：@font-face、宽屏铺满/紧凑布局、武将谱、皮肤原画页、离线功能页与交互脚本。
- 大厅所有入口都在本页内可用；皮肤页展示真正的皮肤原画（skins/*.webp）。
"""
from pathlib import Path
import re
import sys

SRC = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(
    "/root/uploads/1798722458052189960-戈帷杀_原创国风大厅样张_v2_20261231.html"
)
OUT = Path("src/android-build/hall_assets/orig_guofeng/index.html")

# ---- M22 致谢数据：licenses/INDEX.tsv 注入为 window.__GW_CREDITS（与官网致谢区同源）----
def _load_credits():
    idx = Path("licenses/INDEX.tsv")
    rows = []
    if idx.exists():
        lines = idx.read_text(encoding="utf-8").splitlines()
        for l in lines[1:]:
            parts = l.split("\t")
            if len(parts) >= 2 and parts[0].strip():
                rows.append({
                    "repo": parts[0].strip(),
                    "lic": parts[1].strip(),
                    "note": (parts[4].strip() if len(parts) >= 5 else ""),
                })
    return rows

CREDITS_JSON = __import__("json").dumps(_load_credits(), ensure_ascii=False)

text = SRC.read_text(encoding="utf-8")

css_start = text.index("<style")
css_end = text.index("</style>", css_start) + len("</style>")
css = text[css_start:css_end]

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

EXTRA_CSS = r"""
/* ============ 以下为 APK 内嵌追加：不改动上方任何一行样张 CSS ============ */
@font-face{font-family:"GeweishaSerif";src:url("../font/NotoSerifSC-GB2312.otf") format("opentype");
  font-weight:100 900;font-style:normal;font-display:block}
:root{--serif:"GeweishaSerif","Noto Serif SC","Source Han Serif SC","Songti SC","STSong","SimSun",serif;--gwH:1080px}
html,body{width:100%;height:100%;overflow:hidden;background:#070504;user-select:none;-webkit-user-select:none}
.viewport{position:fixed;inset:0;overflow:hidden;background:#070504}
.stage-wrap{position:absolute;left:0;top:0;width:1920px;height:var(--gwH,1080px);margin:0;padding:0;
  border-radius:0;box-shadow:none;transform-origin:top left;overflow:hidden}
.stage{display:none}
.stage.active{display:block}

/* ===== 宽屏铺满：宽度满屏、高度自适应、纵向锚边 ===== */
.stage{width:1920px;height:var(--gwH,1080px)}
.lb-top{top:0}
.lb-bottom{top:auto;bottom:0}
.mode-tag{top:auto;bottom:288px}
.modes-bar{top:auto;bottom:182px}
.grow-card{bottom:126px}
.rr-bottom{bottom:122px}
.brand-lock{top:max(126px,calc((var(--gwH,1080px) - 1080px) * .34 + 158px))}
.more-panel{top:92px;height:805px;bottom:auto;left:50%;right:auto;margin-left:-680px;overflow:hidden;transform:none}
.theme-head{left:50%;right:auto;width:1728px;top:112px;transform:translateX(-50%)}
.theme-grid{left:50%;top:220px;transform:translateX(-50%)}
.theme-ops{left:50%;right:auto;width:1728px;bottom:110px;transform:translateX(-50%)}
/* 紧凑模式（逻辑高度 < 1000）：缩卡片高度与间距，不缩字号 */
html.compact .more-panel{top:80px;bottom:44px;height:auto;overflow-y:auto}
html.compact .more-panel .g-item{height:104px}
html.compact .more-panel .g-item .gi{width:44px;height:44px}
html.compact .more-panel .g-item .gi b{font-size:20px}
html.compact .more-panel .g-item em{font-size:16px}
html.compact .mp-sec{margin-top:12px}
html.compact .theme-head{top:92px}
html.compact .theme-head h2{font-size:44px}
html.compact .theme-head .sub{font-size:16px;margin-top:8px;max-width:1400px;white-space:normal}
html.compact .theme-grid{top:206px}
html.compact .tcard{height:236px}
html.compact .tcard .thumb{height:146px}
html.compact .theme-ops{bottom:48px}
html.compact .gw-grid{grid-auto-rows:130px}
html.compact .gw-card{height:130px}
html.compact .gw-card img{width:86px;height:114px;flex:0 0 86px}
html.compact .gw-detail .gw-art{height:300px;flex:0 0 300px}
html.compact .skin-big{height:300px;flex:0 0 300px}
html.compact .gw-head{height:80px}
html.compact .gw-toolbar{top:88px;height:70px}
html.compact .gw-body{top:168px;bottom:80px}
html.compact .gw-foot{height:68px}
html.compact .gw-detail{padding:12px 16px}
html.compact .gw-detail.skinpane .skin-thumbs{min-height:74px}
html.compact .skin-thumb{width:60px;height:72px}

/* 武将谱 / 皮肤 / 功能页 */
.gw-overlay{position:absolute;inset:0;z-index:8;background:linear-gradient(160deg,rgba(20,16,14,.985),rgba(7,5,4,.985))}
.gw-head{position:absolute;left:0;top:0;width:1920px;height:88px;z-index:3;display:flex;align-items:center;
  padding:0 48px;gap:24px;background:linear-gradient(180deg,rgba(8,5,4,.96),rgba(8,5,4,.55) 70%,rgba(8,5,4,0));
  border-bottom:1px solid rgba(200,164,92,.18)}
.gw-head h2{font-size:38px;font-weight:800;letter-spacing:.12em;margin:0;
  background:linear-gradient(180deg,#FFF1D0,#E3C27E 46%,#A47C3A);-webkit-background-clip:text;
  background-clip:text;color:transparent}
.gw-head .gw-sub{font-size:17px;color:#b3a284;letter-spacing:.06em;margin-left:4px}
.gw-back{margin-left:auto;height:50px;padding:0 26px;border-radius:6px;font-size:19px;letter-spacing:.12em;
  color:#2b1a0b;font-weight:700;background:linear-gradient(160deg,#F5DFAE,#C8A45C 55%,#9a7638);
  border:1px solid rgba(255,238,198,.55);cursor:pointer;font-family:var(--serif)}
.gw-toolbar{position:absolute;left:48px;right:48px;top:98px;height:78px;display:flex;align-items:center;gap:14px;z-index:3}
.gw-search{width:400px;height:50px;border-radius:8px;padding:0 18px;font-size:18px;color:#f0e4c8;outline:none;
  background:rgba(20,14,10,.92);border:1px solid rgba(200,164,92,.36);font-family:var(--serif);letter-spacing:.04em}
.gw-search::placeholder{color:#8f7f65}
.gw-chips{display:flex;gap:8px;flex-wrap:nowrap}
.gw-chip{height:42px;padding:0 16px;border-radius:21px;font-size:16px;letter-spacing:.06em;color:#d6c091;
  border:1px solid rgba(200,164,92,.34);background:rgba(200,164,92,.07);cursor:pointer;display:flex;align-items:center;
  font-family:var(--serif);white-space:nowrap}
.gw-chip.on{color:#2b1a0b;font-weight:700;background:linear-gradient(160deg,#F5DFAE,#C8A45C 60%,#9a7638);
  border-color:rgba(255,238,198,.55)}
.gw-count{margin-left:auto;font-size:17px;color:#cbb894;letter-spacing:.06em;white-space:nowrap}
.gw-body{position:absolute;left:48px;top:186px;right:48px;bottom:88px;display:flex;gap:22px}
.gw-grid{flex:1;min-width:0;display:grid;grid-template-columns:repeat(5,minmax(0,1fr));grid-auto-rows:150px;gap:12px;
  overflow-y:auto;padding:4px 12px 14px 4px;align-content:start}
.gw-card{position:relative;height:150px;border-radius:9px;overflow:hidden;cursor:pointer;padding:8px;
  background:linear-gradient(150deg,rgba(34,25,18,.95),rgba(13,9,7,.97));
  border:1px solid rgba(200,164,92,.26);display:flex;align-items:center;gap:10px}
.gw-card:hover,.gw-card.sel{border-color:rgba(235,208,154,.85);background:rgba(200,164,92,.1)}
.gw-card.sel{box-shadow:0 0 0 2px rgba(235,208,154,.28) inset}
.gw-card img{width:98px;height:132px;flex:0 0 98px;object-fit:cover;border-radius:6px;border:1px solid rgba(200,164,92,.45);
  background:#150e09}
.gw-card .gw-meta{display:flex;flex-direction:column;gap:5px;min-width:0;flex:1}
.gw-card .gw-n{font-size:24px;font-weight:700;color:#F0E4C8;letter-spacing:.04em;line-height:1.2;
  white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.gw-card .gw-f{font-size:15px;color:#d8bd88;letter-spacing:.04em;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.gw-card .gw-s{font-size:14px;color:#a99778;line-height:1.45;display:-webkit-box;-webkit-line-clamp:2;
  -webkit-box-orient:vertical;overflow:hidden}
.gw-detail{flex:0 0 520px;border-radius:12px;padding:18px 20px;display:flex;flex-direction:column;align-items:center;gap:10px;
  background:linear-gradient(160deg,rgba(30,22,16,.95),rgba(10,7,5,.98));
  border:1px solid rgba(200,164,92,.32);box-shadow:0 18px 44px rgba(0,0,0,.5);overflow-y:auto}
.gw-detail .gw-art{width:100%;height:398px;flex:0 0 398px;object-fit:contain;border-radius:8px;
  border:1px solid rgba(200,164,92,.35);background:#0d0907}
.gw-detail .gw-title{font-size:32px;font-weight:700;color:#EBD09A;letter-spacing:.1em;line-height:1.2;text-align:center}
.gw-detail .gw-line{font-size:17px;color:#cbb894;letter-spacing:.06em;text-align:center;line-height:1.6}
.gw-skills{width:100%;display:flex;flex-direction:column;gap:8px;text-align:left;margin-top:2px}
.gw-sk{font-size:15px;line-height:1.62;color:#c3b08c}
.gw-sk b{color:#EBD09A;font-size:18px;letter-spacing:.06em;margin-right:6px;font-weight:700}
.gw-foot{position:absolute;left:0;bottom:0;width:1920px;height:76px;display:flex;align-items:center;
  justify-content:space-between;padding:0 48px;border-top:1px solid rgba(200,164,92,.18);
  background:linear-gradient(0deg,rgba(6,4,3,.98),rgba(12,8,6,.9) 72%,rgba(12,8,6,0));
  font-size:16px;color:#a49376;letter-spacing:.06em}
.gw-pager{display:flex;align-items:center;gap:12px;font-size:17px;color:#d8bd88}
.gw-pg{height:40px;padding:0 18px;border-radius:6px;font-size:16px;letter-spacing:.08em;cursor:pointer;
  color:#EBD09A;background:rgba(22,15,10,.92);border:1px solid rgba(200,164,92,.42);font-family:var(--serif)}
.gw-pg:disabled{opacity:.35;cursor:default}
.gw-pg:not(:disabled):hover{background:rgba(200,164,92,.2)}
.gw-toast{position:absolute;left:50%;bottom:132px;transform:translateX(-50%);z-index:20;
  padding:14px 34px;border-radius:8px;font-size:20px;letter-spacing:.06em;color:#F0E4C8;
  background:rgba(20,14,10,.96);border:1px solid rgba(200,164,92,.55);
  box-shadow:0 12px 32px rgba(0,0,0,.6);opacity:0;pointer-events:none;transition:opacity .22s}
.gw-toast.on{opacity:1}
.gw-btn{height:48px;padding:0 28px;border-radius:8px;font-size:19px;font-weight:700;letter-spacing:.1em;
  color:#2b1a0b;background:linear-gradient(160deg,#F5DFAE,#C8A45C 55%,#9a7638);
  border:1px solid rgba(255,238,198,.55);cursor:pointer;font-family:var(--serif)}
.gw-btn.ghost{background:rgba(20,13,9,.85);color:#EBD09A;border-color:rgba(200,164,92,.45)}
.gw-btn.off{opacity:.5}
/* 皮肤页 */
.gw-detail.skinpane{gap:8px;padding:14px 18px}
.gw-detail.skinpane .gw-title{font-size:26px}
.skin-big{width:100%;height:404px;flex:0 0 404px;object-fit:contain;border-radius:10px;
  border:1px solid rgba(200,164,92,.35);background:#0d0907}
.skin-thumbs{display:flex;gap:10px;align-items:center;justify-content:center;min-height:86px}
.skin-thumb{width:72px;height:86px;border-radius:7px;object-fit:cover;cursor:pointer;
  border:1px solid rgba(200,164,92,.35);background:#150e09}
.skin-thumb.on{border-color:#EBD09A;box-shadow:0 0 0 3px rgba(235,208,154,.28)}
.gw-empty{grid-column:1/-1;padding:40px;font-size:22px;color:#bfb08f;text-align:center}
/* 功能页 */
.fn-scroll{flex:1;overflow-y:auto;padding:6px 10px 20px 4px}
.fn-hero{display:flex;gap:18px;flex-wrap:wrap;margin-bottom:16px}
.fn-card{border:1px solid rgba(200,164,92,.26);border-radius:10px;padding:18px 22px;
  background:linear-gradient(160deg,rgba(34,25,18,.95),rgba(13,9,7,.97));min-width:300px;flex:1}
.fn-card h3{font-size:24px;color:#EBD09A;letter-spacing:.08em;margin:0 0 8px;font-weight:700}
.fn-card p{font-size:17px;color:#cbb894;line-height:1.7;margin:0 0 10px}
.fn-big{font-size:30px;color:#F0E4C8;font-weight:700;letter-spacing:.04em}
.fn-row{display:flex;align-items:center;justify-content:space-between;gap:16px;padding:12px 4px;
  border-bottom:1px dashed rgba(200,164,92,.18);font-size:19px;color:#e6d5b2}
.fn-row .t{display:flex;flex-direction:column;gap:4px}
.fn-row small{font-size:15px;color:#a99778}
.fn-empty{font-size:18px;color:#a49376;padding:16px 4px}
.fn-bar{height:10px;border-radius:5px;background:rgba(255,255,255,.08);overflow:hidden;margin:8px 0}
.fn-bar i{display:block;height:100%;background:linear-gradient(90deg,#C8A45C,#EBD09A)}
.fn-btns{display:flex;gap:12px;flex-wrap:wrap;margin-top:12px}

/* ===== V1 扩展插槽：扩展管理 ===== */
.ext-status{margin:104px 48px 0;height:54px;display:flex;align-items:center;gap:18px;font-size:18px;
  color:#d8bd88;letter-spacing:.05em;border-bottom:1px dashed rgba(200,164,92,.2)}
.ext-body{position:absolute;left:48px;right:48px;top:170px;bottom:92px;display:flex;flex-direction:column;
  gap:14px;overflow-y:auto;padding-right:8px}
.ext-pane h3{font-size:22px;color:#EBD09A;letter-spacing:.08em;margin:4px 0 10px;font-weight:700}
.ext-list{display:flex;flex-direction:column;gap:10px}
.ext-item{display:flex;align-items:center;gap:14px;padding:14px 18px;border-radius:10px;
  border:1px solid rgba(200,164,92,.26);background:linear-gradient(150deg,rgba(34,25,18,.95),rgba(13,9,7,.97))}
.ext-item .ext-name{font-size:22px;font-weight:700;color:#F0E4C8;letter-spacing:.04em;min-width:220px;
  white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.ext-item .ext-meta{display:flex;flex-direction:column;gap:2px;font-size:15px;color:#a99778;min-width:210px}
.ext-item .ext-src{font-size:14px;color:#8f7f65}
.ext-item .ext-ops{margin-left:auto;display:flex;gap:8px;flex-wrap:wrap;justify-content:flex-end;align-items:center}
.ext-item .ext-ops .gw-btn{height:40px;padding:0 16px;font-size:16px}
.ext-switch{height:40px;padding:0 18px;border-radius:20px;font-size:16px;cursor:pointer;font-family:var(--serif);
  border:1px solid rgba(200,164,92,.42);background:rgba(20,13,9,.85);color:#EBD09A}
.ext-switch.on{background:linear-gradient(160deg,#F5DFAE,#C8A45C 60%,#9a7638);color:#2b1a0b;font-weight:700}
.ext-check{width:26px;height:26px;accent-color:#C8A45C;cursor:pointer}
.ext-import{margin-top:18px;display:flex;align-items:center;gap:16px;flex-wrap:wrap}
.ext-hint{font-size:15px;color:#a49376;line-height:1.6;max-width:1180px}
.ext-probe-head{display:flex;align-items:center;gap:14px;margin-bottom:8px}
.ext-progress{margin-top:10px;padding:14px 18px;border:1px solid rgba(200,164,92,.3);border-radius:10px;
  background:rgba(20,14,10,.9)}
.ext-progress .fn-bar{margin:10px 0}
html.compact .ext-status{margin-top:92px;height:46px;font-size:16px}
html.compact .ext-body{top:150px;bottom:80px}
html.compact .ext-item{padding:10px 14px}
"""

EXTRA_HTML = """
<div class="gw-overlay" id="stageCodex" style="display:none">
  <header class="gw-head"><h2>武将谱</h2><span class="gw-sub" id="codexSub">全部武将 · 真实技能与立绘</span>
    <button class="gw-back" data-gw-back>返回大厅</button></header>
  <div class="gw-toolbar">
    <input class="gw-search" id="codexSearch" placeholder="搜索武将名 / 技能 / 拼音 ID" autocomplete="off">
    <div class="gw-chips" id="codexFac"></div>
    <span class="gw-count" id="codexCount"></span>
  </div>
  <div class="gw-body"><div class="gw-grid" id="codexGrid"></div>
    <div class="gw-detail"><img class="gw-art" id="codexArt" alt="">
      <div class="gw-title" id="codexName"></div>
      <div class="gw-line" id="codexFaction"></div>
      <div class="gw-skills" id="codexSkills"></div></div></div>
  <div class="gw-foot"><span>点击卡片查看立绘与技能</span>
    <div class="gw-pager"><button class="gw-pg" id="codexPrev">上一页</button>
      <span id="codexPage">1 / 1</span><button class="gw-pg" id="codexNext">下一页</button></div>
    <span>v0.1.0 · 免费非商业</span></div>
</div>
<div class="gw-overlay" id="stageSkins" style="display:none">
  <header class="gw-head"><h2>皮肤鉴赏</h2><span class="gw-sub" id="skinSubTop">皮肤原画立绘 · 非手牌卡面</span>
    <button class="gw-back" data-gw-back>返回大厅</button></header>
  <div class="gw-toolbar">
    <input class="gw-search" id="skinSearch" placeholder="搜索武将名 / 拼音 ID" autocomplete="off">
    <div class="gw-chips" id="skinChips"></div>
    <span class="gw-count" id="skinCount"></span>
  </div>
  <div class="gw-body"><div class="gw-grid" id="skinHeroGrid"></div>
    <div class="gw-detail skinpane">
      <img class="skin-big" id="skinBig" alt="">
      <div class="gw-title" id="skinName"></div>
      <div class="gw-line" id="skinLine"></div>
      <div class="skin-thumbs" id="skinThumbs"></div>
      <button class="gw-btn" id="skinEquip">设为当前皮肤</button>
    </div></div>
  <div class="gw-foot"><span>皮肤为皮肤原画立绘；手牌卡面在「武将谱」中查看</span>
    <div class="gw-pager"><button class="gw-pg" id="skinPrev">上一页</button>
      <span id="skinPage">1 / 1</span><button class="gw-pg" id="skinNext">下一页</button></div>
    <span>v0.1.0 · 免费非商业</span></div>
</div>
<div class="gw-overlay" id="stageFn" style="display:none">
  <header class="gw-head"><h2 id="fnTitle">功能</h2><span class="gw-sub" id="fnSub"></span>
    <button class="gw-back" data-gw-back>返回大厅</button></header>
  <div class="gw-body"><div class="fn-scroll" id="fnBody"></div></div>
  <div class="gw-foot"><span id="fnFoot">本地存档 · 离线同人版本</span><span>v0.1.0 · 免费非商业</span></div>
</div>
<div class="gw-overlay" id="stageExt" style="display:none">
  <header class="gw-head"><h2>扩展管理</h2><span class="gw-sub" id="extSub">无名杀扩展格式导入 · 只存本机 · 安装后不自动启用</span>
    <button class="gw-back" data-gw-back>返回大厅</button></header>
  <div class="ext-status" id="extStatus">已启用 0 个 / 已安装 0 个 / 已用空间 0 B</div>
  <div class="ext-body">
    <div class="ext-pane">
      <h3>已安装扩展</h3>
      <div id="extList" class="ext-list"></div>
      <div class="ext-import">
        <button class="gw-btn" id="extPick">导入扩展包（ZIP / 懒人包 APK）</button>
        <button class="gw-btn ghost" id="extPickDir">从文件夹导入</button>
        <span class="ext-hint" id="extHint">三源一等入口：ZIP / 29G 全量包、懒人包 APK（APK=ZIP，自动双层解析抽 assets 内嵌包，只读两份中央目录、STORE 直取零拷贝、不安装不运行 APK）、文件夹（SAF 目录树，只复制 extension/ 段）。只解压 extension/&lt;扩展名&gt;/（自动剥外层壳，跳过 game/character 等主体目录）；临时目录原子改名，覆盖前备份可回滚；.7z 资源包请先解压出 extension/ 目录用「从文件夹导入」。安装后默认不启用，启用后重进对局生效。</span>
        <div id="extEnableBar" style="display:none;width:100%">
          <span class="ext-hint">刚安装的扩展尚未启用。</span>
          <button class="ext-switch on" id="extEnableAll">立即启用全部新装扩展</button>
          <button class="gw-btn ghost" id="extEnableLater">稍后手动启用</button>
        </div>
      </div>
    </div>
    <div class="ext-pane" id="extProbePane" style="display:none">
      <h3 id="extProbeTitle">选择要安装的扩展</h3>
      <div class="ext-probe-head"><button class="gw-btn ghost" id="extAll">全选 / 取消</button>
        <span class="ext-hint" id="extProbeSum"></span></div>
      <div id="extProbeList" class="ext-list"></div>
      <div class="ext-import">
        <button class="gw-btn" id="extInstall">安装所选</button>
        <button class="gw-btn ghost" id="extProbeCancel">取消</button>
      </div>
    </div>
    <div class="ext-progress" id="extProgressBox" style="display:none">
      <div id="extProgressText">正在安装…</div>
      <div class="fn-bar"><i id="extProgressBar" style="width:0%"></i></div>
      <button class="gw-btn ghost" id="extProgressCancel">取消安装</button>
    </div>
  </div>
  <div class="gw-foot"><span>扩展属用户自备内容：只落本机、不上传、不分发、不连官服</span><span>v0.1.0 · V1 扩展插槽</span></div>
</div>
<div class="gw-overlay" id="stageThanks" style="display:none">
  <header class="gw-head"><h2>开源致谢</h2><span class="gw-sub">基于开源社区逐仓贡献构建</span>
    <button class="gw-back" id="thanksClose">关闭</button></header>
  <div class="gw-body">
    <div class="fn-card"><h3>致谢</h3>
      <p>本项目基于无名杀（<a href="https://github.com/libnoname/noname" rel="noopener" target="_blank">libnoname/noname</a>，GPL-3.0）
        与开源社区大厅（<a href="https://github.com/tangyeyu/shousha-ui-wumingsha" rel="noopener" target="_blank">shousha-ui-wumingsha</a>，GPL-3.0）构建，
        武将、皮肤、扩展内容来自开源社区<b>逐仓贡献</b>。</p>
      <p style="color:#a49376">本弹窗仅在首次启动与版本大更新后出现一次；可随时在 功能 → 「关于 · 致谢」 再次查看完整名单。</p>
      <div class="fn-btns">
        <button class="gw-btn" id="thanksStart">知道了 · 开始游戏</button>
        <button class="gw-btn ghost" id="thanksList">完整致谢名单（88 仓）</button>
      </div>
    </div>
    <div class="fn-card" id="thanksListBox" style="display:none"><h3>完整致谢名单（与官网致谢区、licenses/INDEX.tsv 同源）</h3>
      <div id="thanksListBody" style="max-height:52vh;overflow:auto"></div></div>
  </div>
  <div class="gw-foot"><span>免费非商业 · 开源对应源码全公开</span><span>v0.1.0 · M22 致谢弹窗</span></div>
</div>
<div class="gw-toast" id="gwToast"></div>
"""

JS = r"""
(function(){
  var BR = window.GeweishaBridge;
  var ids = ['stage1','stage2','stage3','stageCodex','stageSkins','stageFn','stageExt','stageThanks'];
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
    root.classList.toggle('compact', H < 1000);
    var w=1920*s, h=H*s;
    var wrap=document.getElementById('stageWrap');
    wrap.style.width='1920px';
    wrap.style.height=H+'px';
    wrap.style.transform='translate('+((vw-w)/2)+'px,'+((vh-h)/2)+'px) scale('+s+')';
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
  function clean(s){ return (s||'').replace(/[^\u4e00-\u9fa5A-Za-z0-9]/g,''); }

  // ================= 本地存档 =================
  var SAVE_KEY='geweisha_save_v1';
  function defState(){
    return {
      coins:15505, jade:89, soul:0, tokens:0, level:12, exp:60, stars:0,
      guildContribution:0, loginDays:1, giftCount:0, lastSalary:'',
      mail:[
        {id:1, from:'运营', title:'开服贺礼', text:'欢迎来到戈帷杀原创国风大厅，附件为开服礼包。', coins:800, soul:10, claimed:false},
        {id:2, from:'系统', title:'资源校验提示', text:'点击顶栏「资源校验」可随时核对内置资源完整性。', coins:200, soul:0, claimed:false}
      ],
      records:[], claimed:{}, skins:{}, owned:{}, recruits:0, lastRecruit:''
    };
  }
  var S = null;
  try{ S = JSON.parse(localStorage.getItem(SAVE_KEY)||'null'); }catch(e){ S = null; }
  if(!S){ S = defState(); }
  var d0 = defState();
  for(var dk in d0){ if(S[dk]===undefined) S[dk]=d0[dk]; }
  function save(){ try{ localStorage.setItem(SAVE_KEY, JSON.stringify(S)); }catch(e){} }
  function fmt(n){ return (n||0).toLocaleString('en-US'); }
  function syncTop(){
    var spans=document.querySelectorAll('#stage1 .tb-right .cur span');
    if(spans.length>=3){
      spans[0].textContent=fmt(S.coins);
      spans[1].textContent=fmt(S.jade);
      spans[2].textContent=fmt(S.soul);
    }
  }
  save(); syncTop();

  // ================= 武将/皮肤数据 =================
  var heroes=null;
  function loadHeroes(){
    if(heroes) return heroes;
    var core=[];
    var raw=call('getCodexJson',[]);
    if(raw){ try{ core=JSON.parse(raw)||[]; }catch(e){ core=[]; } }
    var lib=(window.__GW_HEROES && window.__GW_HEROES.length) ? window.__GW_HEROES : [];
    heroes=core.concat(lib);
    return heroes;
  }
  function heroArt(h){
    if(!h) return '';
    if(h.skins && h.skins.length) return h.skins[0].file||'';
    return h.art||h.avatar||'';
  }
  function buildChips(el, items, cur, onPick){
    el.innerHTML='';
    items.forEach(function(name){
      var b=document.createElement('button');
      b.className='gw-chip'+(name===cur?' on':'');
      b.textContent=name;
      b.addEventListener('click', function(){ onPick(name); });
      el.appendChild(b);
    });
  }
  function matchHero(h,q,fac){
    if(fac && fac!=='全部' && (h.faction||'').indexOf(fac)<0) return false;
    if(!q) return true;
    return (h.name||'').toLowerCase().indexOf(q)>=0 || String(h.id||'').toLowerCase().indexOf(q)>=0
      || (h.skills||[]).join('/').toLowerCase().indexOf(q)>=0;
  }

  // ---- 武将谱（全库分页 + 搜索 + 势力筛选）----
  var CODEX_PAGE=40, codexState={q:'',fac:'全部',page:0}, codexCur=null;
  function renderCodex(){
    var data=loadHeroes();
    var q=(codexState.q||'').trim().toLowerCase();
    var list=data.filter(function(h){ return matchHero(h,q,codexState.fac); });
    var pages=Math.max(1,Math.ceil(list.length/CODEX_PAGE));
    if(codexState.page<0) codexState.page=0;
    if(codexState.page>=pages) codexState.page=pages-1;
    document.getElementById('codexCount').textContent=
      '共 '+list.length.toLocaleString('en-US')+' 名武将 · 总库 '+data.length.toLocaleString('en-US');
    var grid=document.getElementById('codexGrid'); grid.innerHTML='';
    var slice=list.slice(codexState.page*CODEX_PAGE, codexState.page*CODEX_PAGE+CODEX_PAGE);
    if(!slice.length) grid.innerHTML='<div class="gw-empty">没有匹配的武将，换个关键字或势力试试</div>';
    slice.forEach(function(h){
      var d=document.createElement('div');
      d.className='gw-card'+(codexCur && codexCur.id===h.id?' sel':'');
      var img=document.createElement('img'); img.src=heroArt(h); img.alt=h.name; img.loading='lazy';
      var m=document.createElement('div'); m.className='gw-meta';
      var n=document.createElement('div'); n.className='gw-n'; n.textContent=h.name;
      var f=document.createElement('div'); f.className='gw-f'; f.textContent=(h.faction||'')+' · 体力 '+(h.hp||4);
      var s=document.createElement('div'); s.className='gw-s'; s.textContent=(h.skills||[]).join(' / ')||'无技能';
      m.appendChild(n); m.appendChild(f); m.appendChild(s);
      d.appendChild(img); d.appendChild(m);
      d.addEventListener('click', function(){
        grid.querySelectorAll('.gw-card').forEach(function(x){x.classList.remove('sel');});
        d.classList.add('sel');
        selectHero(h);
      });
      grid.appendChild(d);
    });
    document.getElementById('codexPage').textContent=(codexState.page+1)+' / '+pages;
    document.getElementById('codexPrev').disabled=codexState.page<=0;
    document.getElementById('codexNext').disabled=codexState.page>=pages-1;
    if(!codexCur && slice.length) codexCur=slice[0];
    if(codexCur) selectHero(codexCur);
    grid.scrollTop=0;
  }
  function selectHero(h){
    if(!h) return;
    codexCur=h;
    var img=document.getElementById('codexArt');
    img.onerror=function(){ img.onerror=null; if(h.avatar && img.getAttribute('src')!==h.avatar) img.src=h.avatar; };
    img.src=heroArt(h); img.alt=h.name;
    document.getElementById('codexName').textContent=h.name;
    document.getElementById('codexFaction').textContent=
      (h.faction||'')+' 势力 · 体力 '+(h.hp||4)+' · '+(h.id||'');
    var sk=document.getElementById('codexSkills'); sk.innerHTML='';
    var names=h.skills||[], desc=h.desc||[];
    if(!names.length){ sk.innerHTML='<div class="gw-sk">该武将暂无技能数据</div>'; return; }
    names.forEach(function(nm,i){
      var row=document.createElement('div'); row.className='gw-sk';
      var b=document.createElement('b'); b.textContent='【'+nm+'】';
      row.appendChild(b);
      row.appendChild(document.createTextNode(desc[i]||''));
      sk.appendChild(row);
    });
  }
  function codexFacet(){
    var data=loadHeroes();
    var order=['全部','魏','蜀','吴','群','晋','神','幻','西','魔'];
    var have={}; data.forEach(function(h){ (h.faction||'').split('/').forEach(function(x){ have[x]=1; }); });
    var items=order.filter(function(x){ return x==='全部'||have[x]; });
    buildChips(document.getElementById('codexFac'), items, codexState.fac, function(name){
      codexState.fac=name; codexState.page=0; codexFacet(); renderCodex();
    });
  }
  function showCodex(){
    loadHeroes();
    codexFacet();
    renderCodex();
    show('stageCodex');
  }
  document.getElementById('codexSearch').addEventListener('input', function(){
    codexState.q=this.value; codexState.page=0; renderCodex();
  });
  document.getElementById('codexPrev').addEventListener('click', function(){
    if(codexState.page>0){ codexState.page--; renderCodex(); }
  });
  document.getElementById('codexNext').addEventListener('click', function(){
    codexState.page++; renderCodex();
  });

  // ---- 皮肤页（全库皮肤原画 + 多皮肤筛选 + 分页）----
  var SKIN_PAGE=24, skinState={q:'',multi:false,page:0}, skinCur=null, skinIdx=0;
  function skinFiltered(data){
    var q=(skinState.q||'').trim().toLowerCase();
    return data.filter(function(h){
      if(skinState.multi && !((h.skins||[]).length>1)) return false;
      if(!q) return true;
      return (h.name||'').toLowerCase().indexOf(q)>=0 || String(h.id||'').toLowerCase().indexOf(q)>=0;
    });
  }
  function renderSkinGrid(){
    var data=loadHeroes();
    var list=skinFiltered(data);
    var pages=Math.max(1,Math.ceil(list.length/SKIN_PAGE));
    if(skinState.page<0) skinState.page=0;
    if(skinState.page>=pages) skinState.page=pages-1;
    document.getElementById('skinCount').textContent=
      '共 '+list.length.toLocaleString('en-US')+' 名武将 · 总库 '+data.length.toLocaleString('en-US');
    var grid=document.getElementById('skinHeroGrid'); grid.innerHTML='';
    var slice=list.slice(skinState.page*SKIN_PAGE, skinState.page*SKIN_PAGE+SKIN_PAGE);
    if(!slice.length) grid.innerHTML='<div class="gw-empty">没有匹配的武将</div>';
    slice.forEach(function(h){
      var d=document.createElement('div');
      d.className='gw-card'+(skinCur && skinCur.id===h.id?' sel':'');
      var img=document.createElement('img'); img.src=heroArt(h); img.alt=h.name; img.loading='lazy';
      var m=document.createElement('div'); m.className='gw-meta';
      var n=document.createElement('div'); n.className='gw-n'; n.textContent=h.name;
      var f=document.createElement('div'); f.className='gw-f';
      f.textContent=((h.skins||[]).length>1)?(h.skins.length+' 款皮肤'):'经典立绘';
      m.appendChild(n); m.appendChild(f);
      d.appendChild(img); d.appendChild(m);
      d.addEventListener('click', function(){
        grid.querySelectorAll('.gw-card').forEach(function(x){x.classList.remove('sel');});
        d.classList.add('sel');
        skinCur=h; skinIdx=0; renderSkinDetail();
      });
      grid.appendChild(d);
    });
    document.getElementById('skinPage').textContent=(skinState.page+1)+' / '+pages;
    document.getElementById('skinPrev').disabled=skinState.page<=0;
    document.getElementById('skinNext').disabled=skinState.page>=pages-1;
    if(!skinCur && slice.length){ skinCur=slice[0]; skinIdx=0; }
    renderSkinDetail();
    grid.scrollTop=0;
  }
  function renderSkinDetail(){
    var h=skinCur;
    var big=document.getElementById('skinBig');
    var thumbs=document.getElementById('skinThumbs');
    var equipBtn=document.getElementById('skinEquip');
    if(!h) return;
    thumbs.innerHTML='';
    var list=h.skins||[];
    if(!list.length){
      big.src=h.avatar||'';
      document.getElementById('skinName').textContent=h.name;
      document.getElementById('skinLine').textContent='该武将暂无皮肤原画';
      equipBtn.style.display='none';
      return;
    }
    if(skinIdx>=list.length) skinIdx=0;
    equipBtn.style.display='';
    var curSkin=list[skinIdx];
    big.src=curSkin.file;
    document.getElementById('skinName').textContent=h.name+' · '+curSkin.label;
    var equipped=(S.skins[h.id]===skinIdx);
    document.getElementById('skinLine').textContent=(h.faction||'')+' 势力 · 第 '+(skinIdx+1)+'/'+list.length+' 款';
    equipBtn.textContent=equipped?'已装配当前皮肤':'设为当前皮肤';
    equipBtn.className='gw-btn'+(equipped?' off':'');
    list.forEach(function(sk,i){
      var t=document.createElement('img');
      t.className='skin-thumb'+(i===skinIdx?' on':'');
      t.src=sk.file; t.alt=sk.label||'';
      t.addEventListener('click', function(){ skinIdx=i; renderSkinDetail(); });
      thumbs.appendChild(t);
    });
  }
  function skinChips(){
    buildChips(document.getElementById('skinChips'), ['全部','多皮肤'], skinState.multi?'多皮肤':'全部', function(name){
      skinState.multi=(name==='多皮肤'); skinState.page=0; skinChips(); renderSkinGrid();
    });
  }
  function showSkins(){
    loadHeroes();
    skinChips();
    renderSkinGrid();
    show('stageSkins');
  }
  document.getElementById('skinSearch').addEventListener('input', function(){
    skinState.q=this.value; skinState.page=0; renderSkinGrid();
  });
  document.getElementById('skinPrev').addEventListener('click', function(){
    if(skinState.page>0){ skinState.page--; renderSkinGrid(); }
  });
  document.getElementById('skinNext').addEventListener('click', function(){
    skinState.page++; renderSkinGrid();
  });
  document.getElementById('skinEquip').addEventListener('click', function(){
    var h=skinCur;
    if(!h||!(h.skins||[]).length) return;
    S.skins[h.id]=skinIdx; save(); renderSkinDetail();
    toast(h.name+' 已装配皮肤：'+h.skins[skinIdx].label);
  });

  // ================= 功能页 =================
  var FN_NAMES = [
    ['赛季','season'],['回归礼','regift'],['全民赛','arena'],['将星录','codex'],['年度战报','warbook'],
    ['累计馈赠','gift'],['觅贤','recruit'],['活动','activity'],['帷幄礼','weiwo'],['将令','ling'],
    ['月俸','salary'],['信件','mail'],['商城','shop'],['官阶','rank'],['将灵','spirit'],
    ['招募','recruit'],['公会','guild'],['包裹','package'],['成长','growth'],['新途','growth'],
    ['聊天','chat'],['开房间','room'],['关于','about'],['设置','about']
  ];
  function fnKeyOf(txt){
    var s=clean(txt);
    for(var i=0;i<FN_NAMES.length;i++){
      if(s.indexOf(FN_NAMES[i][0])>=0) return FN_NAMES[i][1];
    }
    return '';
  }
  function todayKey(){ var d=new Date(); return d.getFullYear()+'-'+(d.getMonth()+1)+'-'+d.getDate(); }

  var FN_TITLES = {
    recruit:['招募','消耗游戏内货币招募武将与皮肤'],
    package:['包裹','货币、道具与已收集内容'],
    records:['战绩','最近对局记录（本地）'],
    warbook:['年度战报','对局与收集统计'],
    rank:['官阶','军阶进度与奖励'],
    spirit:['将灵','将灵培养（将魂）'],
    guild:['公会','戈帷盟 · 离线同人公会'],
    salary:['月俸','每日领取'],
    mail:['信件','系统邮件与附件'],
    shop:['商城','使用游戏内货币兑换（无充值）'],
    activity:['活动','活动列表与领取'],
    gift:['累计馈赠','累计登录馈赠'],
    weiwo:['帷幄礼','限定外观礼包'],
    season:['赛季','当前赛季与奖励'],
    regift:['回归礼','回归玩家礼包'],
    arena:['全民赛','全民赛事'],
    growth:['成长之路','等级与经验'],
    ling:['将令','将令等级与奖励'],
    chat:['世界频道','离线同人无联网频道'],
    room:['开房间','本地 AI 对局'],
    codex:['将星录','查看全部武将'],
    about:['关于 · 致谢','开源致谢与 88 仓逐仓署名']
  };

  function card(title, body, btns){
    return '<div class="fn-card"><h3>'+title+'</h3>'+body+
      (btns?'<div class="fn-btns">'+btns+'</div>':'')+'</div>';
  }
  function btn(act, label, arg, ghost){
    return '<button class="gw-btn'+(ghost?' ghost':'')+'" data-act="'+act+'"'+(arg?' data-arg="'+arg+'"':'')+'>'+label+'</button>';
  }
  function renderFn(key){
    var body=document.getElementById('fnBody');
    var t=FN_TITLES[key]||['功能',''];
    document.getElementById('fnTitle').textContent=t[0];
    document.getElementById('fnSub').textContent=t[1];
    document.getElementById('fnFoot').textContent='铜钱 '+fmt(S.coins)+' · 玉璧 '+fmt(S.jade)+' · 将魂 '+fmt(S.soul)+' · 招募令 '+fmt(S.tokens);
    var html='';
    if(key==='recruit'){
      html += '<div class="fn-hero">'+
        card('铜钱招募','<p>消耗 <b>600 铜钱</b> 随机获得一名武将或一款皮肤。</p><div class="fn-big">'+fmt(S.coins)+' 铜钱</div>',
             btn('recruitCoin','招募一次')+btn('shop','去商城买招募令',null,true))+
        card('玉璧招募','<p>消耗 <b>10 玉璧</b> 必得皮肤原画。</p><div class="fn-big">'+fmt(S.jade)+' 玉璧</div>',
             btn('recruitJade','招募一次（必出皮肤）'))+
        card('招募令','<p>消耗 <b>1 枚招募令</b> 招募一次。</p><div class="fn-big">'+fmt(S.tokens)+' 枚</div>',
             btn('recruitToken','使用招募令'))+
        '</div>';
      html += '<div class="fn-card"><h3>招募结果</h3><p>'+(S.lastRecruit||'尚未招募')+'</p>'+
        '<p>累计招募 '+fmt(S.recruits)+' 次</p></div>';
    } else if(key==='package'){
      html += '<div class="fn-hero">'+
        card('货币','<div class="fn-big">铜钱 '+fmt(S.coins)+'</div><div class="fn-big">玉璧 '+fmt(S.jade)+'</div><div class="fn-big">将魂 '+fmt(S.soul)+'</div>')+
        card('道具','<div class="fn-big">招募令 '+fmt(S.tokens)+'</div><p>道具随活动与邮件发放。</p>')+
        card('收集','<p>已装配皮肤 '+Object.keys(S.skins).length+' 名武将</p><p>累计招募 '+fmt(S.recruits)+' 次</p>',
             btn('goSkins','查看皮肤',null,true)+btn('goCodex','查看武将',null,true))+
        '</div>';
    } else if(key==='records' || key==='warbook'){
      var rec=S.records||[];
      if(key==='warbook'){
        html += '<div class="fn-hero">'+
          card('总览','<p>累计对局 <b>'+rec.length+'</b> 场</p><p>累计招募 <b>'+fmt(S.recruits)+'</b> 次</p><p>已装配皮肤 <b>'+Object.keys(S.skins).length+'</b> 套</p>')+
          card('最近战绩','<p>最近一局：'+(rec.length?rec[rec.length-1].mode+' · '+rec[rec.length-1].players+' 人局':'暂无')+'</p>')+
          '</div>';
      }
      html += '<div class="fn-card"><h3>对局记录</h3>';
      if(!rec.length) html += '<div class="fn-empty">暂无记录，选择场次开局后会自动记录在这里。</div>';
      for(var i=rec.length-1;i>=0 && i>=rec.length-20;i--){
        var r=rec[i];
        html += '<div class="fn-row"><div class="t"><span>'+r.mode+' · '+r.players+' 人身份局</span><small>'+r.time+'</small></div><span>'+r.state+'</span></div>';
      }
      html += btn('goArena','去打一局')+'</div>';
    } else if(key==='rank'){
      html += '<div class="fn-hero">'+
        card('当前官阶','<div class="fn-big">校尉 · '+(1+(S.stars||0))+' 星</div><p>完成对局可积累将星，提升官阶。</p>'+
             '<div class="fn-bar"><i style="width:'+Math.min(100,(S.stars||0)*10)+'%"></i></div>'+
             '<p>将星 '+fmt(S.stars||0)+' / 10</p>', btn('rankReward','领取官阶奖励'))+
        card('说明','<p>官阶只展示本地进度，离线同人不计线上排名。</p>', btn('goArena','开始排位赛',null,true))+
        '</div>';
    } else if(key==='spirit'){
      html += '<div class="fn-hero">'+
        card('将灵 · 玄甲','<p>等级 '+ (1+Math.floor(S.soul/20)) +' · 消耗将魂提升</p><p>当前将魂：'+fmt(S.soul)+'</p>',
             btn('spiritUp','消耗 20 将魂升级'))+
        card('将灵 · 青鸾','<p>等级 1 · 提升谋略加成</p><p>升级需要将魂 20</p>')+
        card('将灵 · 白泽','<p>等级 1 · 提升摸牌加成</p><p>升级需要将魂 20</p>')+
        '</div>';
    } else if(key==='guild'){
      var signed = S.claimed['guild']===todayKey();
      html += '<div class="fn-hero">'+
        card('戈帷盟','<p>会长：旅人（离线同人）</p><p>成员：旅人、离线幕僚 ×3</p><p>公会等级 3 · 贡献 '+fmt(S.guildContribution||0)+'</p>',
             btn('guildSign', signed?'今日已签到':'公会签到 +100 铜钱', null, signed))+
        card('公会玩法','<p>离线版本提供签到与贡献展示。</p>', btn('goArena','参加公会赛',null,true))+
        '</div>';
    } else if(key==='salary'){
      var got = S.claimed['salary']===todayKey();
      html += '<div class="fn-hero">'+
        card('今日月俸','<p>每日可领取 <b>500 铜钱 + 5 玉璧</b></p><p>上次领取：'+(S.lastSalary||'尚未领取')+'</p>',
             btn('salary', got?'今日已领取':'领取月俸', null, got))+
        card('累计登录','<p>累计登录天数 '+fmt(S.loginDays||1)+' 天</p>')+
        '</div>';
    } else if(key==='mail'){
      html += '<div class="fn-hero">';
      (S.mail||[]).forEach(function(m){
        html += card(m.from+' · '+m.title, '<p>'+m.text+'</p><p>附件：铜钱 '+fmt(m.coins)+' · 将魂 '+fmt(m.soul)+'</p>',
          m.claimed ? '<span class="fn-empty">已领取</span>' : btn('mail', '领取附件', String(m.id)));
      });
      html += '</div>';
    } else if(key==='shop'){
      html += '<div class="fn-hero">'+
        card('招募令','<p>单价 500 铜钱</p><p>当前拥有 '+fmt(S.tokens)+' 枚</p>', btn('buyToken','购买 1 枚'))+
        card('将魂','<p>10 玉璧 = 50 将魂</p><p>当前 '+fmt(S.soul)+' 将魂</p>', btn('buySoul','兑换 50 将魂'))+
        card('铜钱袋','<p>5 玉璧 = 2000 铜钱</p><p>当前 '+fmt(S.coins)+' 铜钱</p>', btn('buyCoin','兑换 2000 铜钱'))+
        '</div><p class="fn-empty">商城仅使用游戏内货币，不提供任何充值渠道。</p>';
    } else if(key==='activity'){
      var acts=[['每日签到','100 铜钱','sign'],['活动场 · 2v2','300 铜钱','act2v2'],['周末双倍','10 将魂','weekend']];
      html += '<div class="fn-hero">';
      acts.forEach(function(a){
        var done=S.claimed[a[2]]===todayKey();
        html += card(a[0], '<p>奖励：'+a[1]+'</p>', btn('act', done?'今日已领取':'领取', a[2], done));
      });
      html += '</div>';
    } else if(key==='gift'){
      var g=S.claimed['gift']===todayKey();
      html += '<div class="fn-hero">'+
        card('累计馈赠','<p>累计领取进度：'+fmt(S.giftCount||0)+' / 7</p><div class="fn-bar"><i style="width:'+Math.min(100,((S.giftCount||0)/7)*100)+'%"></i></div>',
             btn('gift', g?'今日已领取':'领取今日馈赠', null, g))+
        '</div>';
    } else if(key==='weiwo'){
      var bought=S.claimed['weiwo']===todayKey();
      html += '<div class="fn-hero">'+
        card('帷幄礼 · 限定外观','<p>内含 3 款皮肤体验与 500 铜钱，每日可领一次。</p>',
             btn('weiwo', bought?'今日已领取':'领取帷幄礼', null, bought))+
        card('已装配皮肤','<p>'+Object.keys(S.skins).length+' 名武将已装配皮肤</p>', btn('goSkins','去换皮肤',null,true))+
        '</div>';
    } else if(key==='season'){
      var s=S.claimed['season']===todayKey();
      html += '<div class="fn-hero">'+
        card('S1 · 帷幄争锋','<p>赛季时间：12月30日 - 1月17日</p><p>当前段位：校尉</p>', btn('season', s?'今日已领取':'领取赛季奖励', null, s))+
        card('赛季奖励','<p>每日可领 10 玉璧 + 200 铜钱</p>')+
        '</div>';
    } else if(key==='regift'){
      var r=S.claimed['regift']===todayKey();
      html += '<div class="fn-hero">'+
        card('回归礼','<p>回归玩家每日可领 300 铜钱 + 5 将魂</p>', btn('regift', r?'今日已领取':'领取回归礼', null, r))+
        '</div>';
    } else if(key==='arena'){
      html += '<div class="fn-hero">'+
        card('全民赛','<p>自由报名，4 人身份局，可随时开局。</p>', btn('startArena','进入全民赛对局'))+
        card('排位赛','<p>5 人身份局，计入官阶将星。</p>', btn('startRank','开始排位赛',null,true))+
        '</div>';
    } else if(key==='growth'){
      html += '<div class="fn-hero">'+
        card('成长之路','<p>等级 '+S.level+' · 经验 '+S.exp+' / 100</p><div class="fn-bar"><i style="width:'+Math.min(100,S.exp)+'%"></i></div>',
             btn('growth','领取成长奖励'))+
        card('升级说明','<p>完成对局增加经验，升级获得将魂与铜钱。</p>', btn('goArena','去完成对局',null,true))+
        '</div>';
    } else if(key==='ling'){
      html += '<div class="fn-hero">'+
        card('将令','<p>将令等级 '+Math.max(1,Math.floor((S.records||[]).length/3)+1)+'</p><p>完成对局提升将令经验。</p>',
             btn('ling','领取将令奖励'))+
        '</div>';
    } else if(key==='chat'){
      html += '<div class="fn-card"><h3>世界频道</h3><p>离线同人版本不连接服务器，聊天为本地演示。</p>'+
        '<div class="fn-row"><div class="t"><span>旅人：有人在排位吗？</span><small>刚刚</small></div></div>'+
        '<div class="fn-row"><div class="t"><span>离线幕僚：全民赛随时可开局。</span><small>1 分钟前</small></div></div>'+
        btn('goArena','去打一局')+'</div>';
    } else if(key==='room'){
      html += '<div class="fn-hero">'+
        card('开房间','<p>离线版本不提供房间码联机，可直接开本地 AI 对局。</p>', btn('startRoom','开始本地 5 人局'))+
        '</div>';
    } else if(key==='about'){
      html += '<div class="fn-hero">'+
        card('开源致谢','<p>本项目基于无名杀（libnoname/noname，GPL-3.0）与开源社区大厅（tangyeyu/shousha-ui-wumingsha，GPL-3.0）构建，武将、皮肤、扩展内容来自开源社区逐仓贡献。</p><p>完整名单与官网致谢区、licenses/INDEX.tsv 同源。</p>',
             btn('openThanks','查看完整致谢名单（88 仓）'))+
        '</div>';
    } else {
      html += '<div class="fn-card"><h3>'+t[0]+'</h3><p>离线同人版本暂未提供该模块。</p></div>';
    }
    body.innerHTML=html;
  }
  var curFnKey='activity';
  function openFn(key){
    if(key==='codex'){ showCodex(); return; }
    if(!FN_TITLES[key]) key='activity';
    curFnKey=key;
    renderFn(key);
    show('stageFn');
  }
  function addRecord(mode, players){
    var d=new Date();
    var pad=function(n){return n<10?'0'+n:''+n;};
    S.records.push({mode:mode, players:players, time:(d.getMonth()+1)+'/'+d.getDate()+' '+pad(d.getHours())+':'+pad(d.getMinutes()), state:'进行中'});
    if(S.records.length>30) S.records.shift();
    S.exp=Math.min(100,S.exp+10);
    if(S.exp>=100){ S.exp=0; S.level++; S.soul+=5; S.coins+=200; }
    save();
  }

  document.getElementById('fnBody').addEventListener('click', function(e){
    var b=e.target.closest('[data-act]'); if(!b) return;
    doAct(b.getAttribute('data-act'), b.getAttribute('data-arg'));
  });
  function doAct(act, arg){
    var msg='';
    if(act==='recruitCoin'){
      if(S.coins<600){ toast('铜钱不足（需要 600）'); return; }
      S.coins-=600; msg=doRecruit(false);
    } else if(act==='recruitJade'){
      if(S.jade<10){ toast('玉璧不足（需要 10）'); return; }
      S.jade-=10; msg=doRecruit(true);
    } else if(act==='recruitToken'){
      if(S.tokens<1){ toast('招募令不足，可在商城购买'); return; }
      S.tokens-=1; msg=doRecruit(false);
    } else if(act==='shop'){ openFn('shop'); return; }
    else if(act==='buyToken'){
      if(S.coins<500){ toast('铜钱不足'); return; }
      S.coins-=500; S.tokens+=1; msg='获得招募令 ×1';
    } else if(act==='buySoul'){
      if(S.jade<10){ toast('玉璧不足'); return; }
      S.jade-=10; S.soul+=50; msg='获得将魂 ×50';
    } else if(act==='buyCoin'){
      if(S.jade<5){ toast('玉璧不足'); return; }
      S.jade-=5; S.coins+=2000; msg='获得铜钱 ×2000';
    } else if(act==='salary'){
      if(S.claimed['salary']===todayKey()){ toast('今日已领取月俸'); return; }
      S.claimed['salary']=todayKey(); S.coins+=500; S.jade+=5; S.lastSalary=todayKey(); msg='领取月俸：铜钱 500 · 玉璧 5';
    } else if(act==='guildSign'){
      if(S.claimed['guild']===todayKey()){ toast('今日已签到'); return; }
      S.claimed['guild']=todayKey(); S.coins+=100; S.guildContribution=(S.guildContribution||0)+100; msg='公会签到：铜钱 100 · 贡献 100';
    } else if(act==='mail'){
      var mm=(S.mail||[]).filter(function(x){return String(x.id)===String(arg);})[0];
      if(!mm||mm.claimed){ toast('该邮件已领取'); return; }
      mm.claimed=true; S.coins+=mm.coins; S.soul+=mm.soul; msg='领取邮件：铜钱 '+mm.coins+' · 将魂 '+mm.soul;
    } else if(act==='act'){
      if(S.claimed[arg]===todayKey()){ toast('今日已领取'); return; }
      S.claimed[arg]=todayKey();
      if(arg==='act2v2'){ S.coins+=300; msg='领取活动奖励：铜钱 300'; }
      else if(arg==='weekend'){ S.soul+=10; msg='领取周末奖励：将魂 10'; }
      else { S.coins+=100; msg='签到成功：铜钱 100'; }
    } else if(act==='gift'){
      if(S.claimed['gift']===todayKey()){ toast('今日已领取'); return; }
      S.claimed['gift']=todayKey(); S.giftCount=(S.giftCount||0)+1; S.coins+=200; msg='累计馈赠 +1：铜钱 200';
    } else if(act==='weiwo'){
      if(S.claimed['weiwo']===todayKey()){ toast('今日已领取'); return; }
      S.claimed['weiwo']=todayKey(); S.coins+=500; msg='帷幄礼：铜钱 500 · 限定外观体验已开启';
    } else if(act==='season'){
      if(S.claimed['season']===todayKey()){ toast('今日已领取'); return; }
      S.claimed['season']=todayKey(); S.jade+=10; S.coins+=200; msg='赛季奖励：玉璧 10 · 铜钱 200';
    } else if(act==='regift'){
      if(S.claimed['regift']===todayKey()){ toast('今日已领取'); return; }
      S.claimed['regift']=todayKey(); S.coins+=300; S.soul+=5; msg='回归礼：铜钱 300 · 将魂 5';
    } else if(act==='growth'){
      if(S.claimed['growth']===todayKey()){ toast('今日已领取'); return; }
      S.claimed['growth']=todayKey(); S.soul+=10; msg='成长奖励：将魂 10';
    } else if(act==='ling'){
      if(S.claimed['ling']===todayKey()){ toast('今日已领取'); return; }
      S.claimed['ling']=todayKey(); S.coins+=300; msg='将令奖励：铜钱 300';
    } else if(act==='rankReward'){
      if(S.claimed['rank']===todayKey()){ toast('今日已领取'); return; }
      S.claimed['rank']=todayKey(); S.stars=(S.stars||0)+1; S.coins+=300; msg='官阶奖励：将星 +1 · 铜钱 300';
    } else if(act==='spiritUp'){
      if(S.soul<20){ toast('将魂不足（需要 20）'); return; }
      S.soul-=20; msg='将灵升级成功';
    } else if(act==='startArena'){ doStart('全民赛',4); return; }
    else if(act==='startRank'){ doStart('排位赛',5); return; }
    else if(act==='startRoom'){ doStart('开房间',5); return; }
    else if(act==='goArena'){ openFn('arena'); return; }
    else if(act==='goCodex'){ showCodex(); return; }
    else if(act==='goSkins'){ showSkins(); return; }
    else if(act==='openThanks'){ openThanks(); return; }
    save(); syncTop();
    if(msg){
      if(act.indexOf('recruit')===0){ S.lastRecruit=msg; save(); }
      toast(msg);
    }
    renderFn(curFnKey);
  }
  function doRecruit(guaranteeSkin){
    var data=loadHeroes();
    if(!data.length) return '未读取到武将数据';
    S.recruits=(S.recruits||0)+1;
    var skinHeroes=data.filter(function(h){ return (h.skins||[]).length>0; });
    if(guaranteeSkin && skinHeroes.length){
      var h=skinHeroes[Math.floor(Math.random()*skinHeroes.length)];
      var si=Math.floor(Math.random()*(h.skins.length));
      S.owned[String(h.id)+'_'+si]=1;
      return '获得皮肤：'+h.name+' · '+h.skins[si].label;
    }
    var h2=data[Math.floor(Math.random()*data.length)];
    if(!S.owned[h2.id]){
      S.owned[h2.id]=1;
      if(!guaranteeSkin){ S.soul+=5; return '获得武将：'+h2.name+'（'+h2.faction+'）· 附赠将魂 5'; }
      return '获得武将：'+h2.name+'（'+h2.faction+'）';
    }
    S.coins+=100;
    return '重复武将：'+h2.name+' → 转化为铜钱 100';
  }
  function doStart(mode, players){
    addRecord(mode, players);
    call('startMatch',[mode, players]);
  }

  // ================= 大厅入口绑定 =================
  var s1=document.getElementById('stage1');

  s1.querySelectorAll('.modes-bar .mode-tab').forEach(function(a){
    a.addEventListener('click', function(e){
      e.stopPropagation();
      var name=clean(textOf(a));
      if(name==='开房间'){ openFn('room'); return; }
      var cnt = name==='历练场' ? 4 : 5;
      doStart(name, cnt);
    });
  });

  var fix=s1.querySelector('.tb-fix');
  if(fix) fix.addEventListener('click', function(e){
    e.stopPropagation();
    var r=call('resourceCheck',[]);
    toast(r || '资源校验完成');
  });

  s1.querySelectorAll('.bb-item').forEach(function(a){
    a.addEventListener('click', function(e){
      e.stopPropagation();
      var name=clean(textOf(a));
      if(name==='武将'){ showCodex(); return; }
      if(name==='皮肤'){ showSkins(); return; }
      if(name==='更多'){ show('stage2'); return; }
      var k=fnKeyOf(name);
      if(k){ openFn(k); return; }
      toast(name+'：离线同人版本暂未提供');
    });
  });
  var chat=s1.querySelector('.bb-chat');
  if(chat) chat.addEventListener('click', function(e){ e.stopPropagation(); openFn('chat'); });

  s1.querySelectorAll('.rail-item, .rr-btn, .rr-act, .rr-promo, .ling, .tb-shop, .tb-sm, .grow-card, .rr-bottom .acc').forEach(function(a){
    a.addEventListener('click', function(e){
      e.stopPropagation();
      var k=fnKeyOf(textOf(a));
      if(k){ openFn(k); return; }
      toast(clean(textOf(a)).slice(0,10)+'：离线同人版本暂未提供');
    });
  });
  s1.querySelectorAll('.tb-right .cur').forEach(function(a){
    a.addEventListener('click', function(e){ e.stopPropagation(); openFn('package'); });
  });
  s1.querySelectorAll('.tb-right .cur .plus').forEach(function(a){
    a.addEventListener('click', function(e){ e.stopPropagation(); openFn('shop'); });
  });

  s1.addEventListener('dblclick', function(){ show('stage3'); });

  var s2=document.getElementById('stage2');
  var mpc=s2.querySelector('.mpc');
  if(mpc) mpc.addEventListener('click', function(e){ e.stopPropagation(); show('stage1'); });
  s2.querySelectorAll('.g-item').forEach(function(a){
    a.addEventListener('click', function(e){
      e.stopPropagation();
      var n=clean(textOf(a));
      var fk=fnKeyOf(n);
      if(n.indexOf('武将')>=0){ showCodex(); return; }
      if(n.indexOf('皮肤')>=0){ showSkins(); return; }
      if(fk){ openFn(fk); return; }
      openFn('activity');
    });
  });

  var s3=document.getElementById('stage3');
  s3.querySelectorAll('.tcard').forEach(function(c, i){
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

  document.querySelectorAll('[data-gw-back]').forEach(function(b){
    b.addEventListener('click', function(){ show('stage1'); syncTop(); });
  });

  // ================= V1 扩展插槽：扩展管理 =================
  var EXT = { list:[], status:{}, probe:null, sel:{}, busy:false, delArm:'' };
  function extFmt(b){
    b=+b||0;
    if(b>=1073741824) return (b/1073741824).toFixed(2)+' GB';
    if(b>=1048576) return (b/1048576).toFixed(2)+' MB';
    if(b>=1024) return (b/1024).toFixed(1)+' KB';
    return b+' B';
  }
  function extTime(ms){
    if(!ms) return '—';
    var d=new Date(+ms);
    function p(n){ return n<10?'0'+n:''+n; }
    return d.getFullYear()+'-'+p(d.getMonth()+1)+'-'+p(d.getDate())+' '+p(d.getHours())+':'+p(d.getMinutes());
  }
  function extRender(){
    var L=EXT.list||[], st=EXT.status||{};
    var sb=document.getElementById('extStatus');
    if(sb) sb.textContent='已启用 '+(st.enabled||0)+' 个 / 已安装 '+(st.installed||L.length)+' 个 / 已用空间 '+extFmt(st.usedBytes)+' / 上次导入 '+(st.lastInstallAt?extTime(st.lastInstallAt):'—');
    var box=document.getElementById('extList');
    if(!box) return;
    if(!L.length){
      box.innerHTML='<div class="fn-empty">尚未安装任何扩展。点击下方「导入扩展包」，选择你自备的无名杀扩展 ZIP；只解压 extension/ 段，进入列表后由你决定是否启用。</div>';
      return;
    }
    var h='';
    L.forEach(function(e){
      h+='<div class="ext-item"><span class="ext-name" title="'+e.name+'">'+e.name+'</span>'+
        '<span class="ext-meta"><span>'+extFmt(e.bytes)+' · '+e.files+' 文件</span>'+
        '<span class="ext-src">来源：'+(e.source||'本机')+' · 导入 '+extTime(e.installedAt)+'</span></span>'+
        '<span class="ext-ops">'+
        '<button class="ext-switch'+(e.enabled?' on':'')+'" data-ext-act="toggle" data-arg="'+e.name+'">'+(e.enabled?'已启用':'已停用')+'</button>'+
        '<button class="gw-btn ghost" data-ext-act="up" data-arg="'+e.name+'">上移</button>'+
        '<button class="gw-btn ghost" data-ext-act="down" data-arg="'+e.name+'">下移</button>'+
        (e.rollback?'<button class="gw-btn ghost" data-ext-act="rollback" data-arg="'+e.name+'">恢复上一版</button>':'')+
        '<button class="gw-btn ghost" data-ext-act="uninstall" data-arg="'+e.name+'">'+(EXT.delArm===e.name?'再点一次确认':'删除')+'</button>'+
        '</span></div>';
    });
    box.innerHTML=h;
  }
  function extRenderProbe(){
    var pr=EXT.probe; if(!pr) return;
    var h='', sum=0, n=0;
    (pr.items||[]).forEach(function(it){
      if(EXT.sel[it.name]){ sum+=it.bytes; n++; }
      h+='<div class="ext-item"><input class="ext-check" type="checkbox" data-ext-probe="'+it.name+'"'+
        (EXT.sel[it.name]?' checked':'')+(it.hasEntry?'':' disabled')+'>'+
        '<span class="ext-name">'+it.name+(it.installed?' <small style="color:#c98a7a">（已安装·覆盖）</small>':'')+'</span>'+
        '<span class="ext-meta"><span>'+extFmt(it.bytes)+' · '+it.files+' 文件</span>'+
        (it.hasEntry?'':'<span class="ext-src" style="color:#c98a7a">缺少 extension.js（不可安装）</span>')+'</span></div>';
    });
    document.getElementById('extProbeList').innerHTML=h;
    document.getElementById('extProbeSum').textContent='已选 '+n+' 个 · 需 '+extFmt(sum)+' · 识别前缀：'+(pr.prefix||'无')+'（自动剥壳）';
  }
  function extOpenProbe(){
    var pr=EXT.probe; if(!pr||!pr.items) return;
    document.getElementById('extProbePane').style.display='block';
    document.getElementById('extProbeTitle').textContent='选择要安装的扩展（'+pr.items.length+' 个）';
    EXT.sel={};
    extRenderProbe();
    document.getElementById('extPick').style.display='none';
  }
  function openExt(){
    show('stageExt');
    document.getElementById('extProbePane').style.display='none';
    document.getElementById('extProgressBox').style.display='none';
    document.getElementById('extPick').style.display='inline-block';
    EXT.probe=null; EXT.delArm='';
    document.getElementById('extEnableBar').style.display='none';
    extRender();
    if(!BR){
      document.getElementById('extHint').innerHTML='当前为桌面预览：仅 Android 客户端支持调用系统文件选择器导入扩展（接口已按 extPickZip / extState / extInstall 就绪）。';
      return;
    }
    try{
      var s=call('extState',[]);
      if(s){ var d=JSON.parse(s); EXT.list=d.list||[]; EXT.status=d.status||{}; extRender(); }
    }catch(e){}
  }
  function extAct(act, arg){
    if(act==='toggle'){
      var e=(EXT.list||[]).filter(function(x){ return x.name===arg; })[0];
      if(e){
        if(BR){ call('extSetEnabled',[arg, !e.enabled]); return; }
        e.enabled=!e.enabled; extRender(); return;
      }
    }
    if(act==='up'){ if(BR){ call('extMove',[arg,-1]); return; } extLocalMove(arg,-1); return; }
    if(act==='down'){ if(BR){ call('extMove',[arg,1]); return; } extLocalMove(arg,1); return; }
    if(act==='uninstall'){
      if(EXT.delArm!==arg){ EXT.delArm=arg; extRender(); setTimeout(function(){ if(EXT.delArm===arg){ EXT.delArm=''; extRender(); } },2600); return; }
      EXT.delArm='';
      if(BR){ call('extUninstall',[arg]); return; }
      EXT.list=(EXT.list||[]).filter(function(x){ return x.name!==arg; }); extRender(); return;
    }
    if(act==='rollback'){ if(BR) call('extRollback',[arg]); return; }
  }
  function extLocalMove(name, delta){
    var i=-1, L=EXT.list||[];
    for(var k=0;k<L.length;k++){ if(L[k].name===name){ i=k; break; } }
    var j=i+delta;
    if(i<0||j<0||j>=L.length) return;
    var t=L[i]; L[i]=L[j]; L[j]=t; extRender();
  }
  (function bindExt(){
    var se=document.getElementById('stageExt');
    if(!se) return;
    se.addEventListener('click', function(e){
      var t=e.target;
      if(t.id==='extPick'){ if(!BR){ toast('桌面预览不支持导入，请在 Android 客户端使用'); return; } call('extPickZip',[]); return; }
      if(t.id==='extPickDir'){ if(!BR){ toast('桌面预览不支持目录导入，请在 Android 客户端使用'); return; } call('extPickDir',[]); return; }
      if(t.id==='extEnableAll'){
        var L=EXT.lastInstalled||[];
        if(!L.length){ toast('没有刚安装的扩展'); return; }
        L.forEach(function(nm){ call('extSetEnabled',[nm,true]); });
        document.getElementById('extEnableBar').style.display='none';
        toast('已启用 '+L.length+' 个扩展：'+L.join('、')+'（重进对局生效）');
        return;
      }
      if(t.id==='extEnableLater'){ document.getElementById('extEnableBar').style.display='none'; return; }
      if(t.id==='extInstall'){
        var names=Object.keys(EXT.sel||{});
        if(!names.length){ toast('请先勾选要安装的扩展'); return; }
        if(EXT.busy){ toast('正在导入中…'); return; }
        EXT.busy=true;
        document.getElementById('extProgressBox').style.display='block';
        document.getElementById('extProgressText').textContent='正在安装 '+names.length+' 个扩展…';
        document.getElementById('extProgressBar').style.width='0%';
        call('extInstall',[names.join(',')]);
        return;
      }
      if(t.id==='extAll'){
        var pr=EXT.probe; if(!pr) return;
        var all=(pr.items||[]).filter(function(x){ return x.hasEntry; });
        var allOn=all.length>0 && all.every(function(x){ return EXT.sel[x.name]; });
        EXT.sel={};
        if(!allOn) all.forEach(function(x){ EXT.sel[x.name]=true; });
        extRenderProbe(); return;
      }
      if(t.id==='extProbeCancel'){
        EXT.probe=null;
        document.getElementById('extProbePane').style.display='none';
        document.getElementById('extPick').style.display='inline-block';
        return;
      }
      if(t.id==='extProgressCancel'){ call('extCancel',[]); toast('正在取消安装并清理临时目录…'); return; }
      var ab=t.closest?t.closest('[data-ext-act]'):null;
      if(ab){ extAct(ab.getAttribute('data-ext-act'), ab.getAttribute('data-arg')); return; }
      if(t.getAttribute&&t.getAttribute('data-ext-probe')){
        var nm=t.getAttribute('data-ext-probe');
        if(t.checked) EXT.sel[nm]=true; else delete EXT.sel[nm];
        extRenderProbe();
      }
    });
    se.addEventListener('change', function(e){
      var t=e.target;
      if(t&&t.getAttribute&&t.getAttribute('data-ext-probe')){
        var nm=t.getAttribute('data-ext-probe');
        if(t.checked) EXT.sel[nm]=true; else delete EXT.sel[nm];
        extRenderProbe();
      }
    });
    // 更多面板追加「扩展管理」入口
    var s2=document.getElementById('stage2');
    var grid=s2?s2.querySelector('.mp-grid'):null;
    if(grid){
      var it=document.createElement('a');
      it.className='g-item'; it.href='javascript:void(0)';
      it.innerHTML='<span class="gi"><b>扩</b></span><em>扩展管理</em>';
      it.addEventListener('click', function(e){ e.stopPropagation(); openExt(); });
      grid.appendChild(it);
    }
  })();

  window.Geweisha = {
    onReturn: function(){ show('stage1'); syncTop(); },
    toast: toast,
    show: show,
    onExt: function(ev){
      if(!ev) return;
      if(ev.type==='probe'){ EXT.probe=ev.data||{items:[]}; extOpenProbe(); return; }
      if(ev.type==='state'){
        var d=ev.data||{}; EXT.list=d.list||[]; EXT.status=d.status||{}; extRender(); return;
      }
      if(ev.type==='progress'){
        var p=ev.data||{};
        document.getElementById('extProgressBox').style.display='block';
        var pct=p.total>0?Math.min(100,Math.round(p.done*100/p.total)):0;
        document.getElementById('extProgressBar').style.width=pct+'%';
        document.getElementById('extProgressText').textContent='正在安装：'+(p.name||'准备中')+' · '+extFmt(p.done)+' / '+extFmt(p.total)+' · '+(p.files||0)+'/'+(p.totalFiles||0)+' 文件';
        return;
      }
      if(ev.type==='done'){
        var r=ev.data||{};
        document.getElementById('extProgressBox').style.display='none';
        EXT.busy=false; EXT.probe=null; EXT.sel={};
        document.getElementById('extProbePane').style.display='none';
        document.getElementById('extPick').style.display='inline-block';
        if(r.cancelled){ toast('已取消安装，临时目录已清理'); }
        else {
          var msg=(r.installed||[]).length?('安装完成：'+(r.installed||[]).join('、')):'未安装任何扩展';
          if((r.failed||[]).length) msg+='；失败：'+(r.failed||[]).join('；');
          if((r.skipped||[]).length) msg+='；已拒绝非法条目 '+(r.skipped||[]).length+' 个';
          toast(msg);
          EXT.lastInstalled=r.installed||[];
          if(EXT.lastInstalled.length){
            document.getElementById('extEnableBar').style.display='flex';
          }
        }
        extRender();
        return;
      }
      if(ev.type==='error'){
        document.getElementById('extProgressBox').style.display='none';
        EXT.busy=false;
        toast(ev.message||'操作失败');
      }
    }
  };
  show('stage1');
  syncTop();

  // ================= M22 开源致谢弹窗 =================
  function renderCredits(){
    var box=document.getElementById('thanksListBody'); if(!box) return;
    var data=window.__GW_CREDITS||[];
    if(!data.length){ box.innerHTML='<div class="fn-empty">致谢名单数据缺失。</div>'; return; }
    var h='<table style="width:100%;border-collapse:collapse;font-size:15px;color:#e6dcc4">';
    h+='<tr style="color:#C8A45C"><th style="text-align:left;padding:6px 8px">#</th>'+
       '<th style="text-align:left;padding:6px 8px">仓库</th><th style="text-align:left;padding:6px 8px">许可证</th>'+
       '<th style="text-align:left;padding:6px 8px">说明</th></tr>';
    data.forEach(function(c,i){
      h+='<tr><td style="padding:5px 8px;border-top:1px solid rgba(200,164,92,.2)">'+(i+1)+'</td>'+
         '<td style="padding:5px 8px;border-top:1px solid rgba(200,164,92,.2)">'+c.repo+'</td>'+
         '<td style="padding:5px 8px;border-top:1px solid rgba(200,164,92,.2)">'+c.lic+'</td>'+
         '<td style="padding:5px 8px;border-top:1px solid rgba(200,164,92,.2);color:#a99778">'+(c.note||'')+'</td></tr>';
    });
    box.innerHTML=h+'</table>';
  }
  function openThanks(){
    renderCredits();
    show('stageThanks');
  }
  function closeThanks(){ show('stage1'); syncTop(); }
  // 首次启动弹一次、大版本更新后再弹一次（localStorage 记录按版本号区分）
  function maybeShowThanks(){
    try{
      var key='geweisha_thanks_seen_v0_1_0';
      if(!localStorage.getItem(key)){
        localStorage.setItem(key, String(Date.now()));
        setTimeout(openThanks, 500);
      }
    }catch(e){}
  }
  document.getElementById('thanksClose').addEventListener('click', closeThanks);
  document.getElementById('thanksStart').addEventListener('click', closeThanks);
  document.getElementById('thanksList').addEventListener('click', function(){
    var b=document.getElementById('thanksListBox');
    b.style.display = (b.style.display==='none' || !b.style.display) ? 'block' : 'none';
  });
  maybeShowThanks();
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
    + "\n</div></div>\n<script src=\"../heroes/index.js\"></script>\n"
    + "<script>window.__GW_CREDITS=" + CREDITS_JSON + ";</script>\n"
    + "<script>\n" + JS + "\n</script>\n</body>\n</html>\n"
)

OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(html, encoding="utf-8")
print("stage1 chars:", len(stage1), "stage2:", len(stage2), "stage3:", len(stage3))
print("css chars:", len(css), "output:", OUT, "bytes:", OUT.stat().st_size)
