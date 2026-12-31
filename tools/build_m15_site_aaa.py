#!/usr/bin/env python3
"""生成戈帷杀高质感游戏官网 m15_site/index.html（大厂氛围版）。

输入：当前 m15_site/index.html（保留 88 仓致谢表 + 开源义务表，幂等重生成）
      docs/site/apk_release.json（CI 最新 APK 实测体积与 SHA256）
      m15_site/assets/*.webp（Agnes 原创氛围图，零官方素材、零残留）
输出：覆盖 m15_site/index.html；其余站点文件完全不动。
Design Spec：docs/m15_site_design_spec.md
"""
import hashlib
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SITE = ROOT / 'm15_site'
SRC = SITE / 'index.html'
REL = ROOT / 'docs' / 'site' / 'apk_release.json'


def clean_attrs(html_fragment):
    return re.sub(r'\s+data-(?:page-node-id|pnid[^=]*)="[^"]*"', '', html_fragment)


def extract_assets():
    text = SRC.read_text(encoding='utf-8')
    tables = re.findall(r'<table\b[^>]*>(.*?)</table>', text, re.S)
    if len(tables) < 2:
        raise RuntimeError('88 仓致谢表或开源义务表缺失')
    def body_rows(table_html):
        body = re.search(r'<tbody\b[^>]*>(.*?)</tbody>', table_html, re.S)
        scope = body.group(1) if body else table_html
        return ['<tr>' + clean_attrs(row) + '</tr>'
                for row in re.findall(r'<tr\b[^>]*>(.*?)</tr>', scope, re.S)]
    credits_rows = body_rows(tables[0])
    licenses_rows = body_rows(tables[1])
    if len(credits_rows) < 88:
        raise RuntimeError('88 仓致谢行不足：%d' % len(credits_rows))
    return '\n'.join(credits_rows), '\n'.join(licenses_rows)


TEMPLATE = r'''<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta http-equiv="Cache-Control" content="no-cache, no-store, must-revalidate">
<meta http-equiv="Pragma" content="no-cache">
<meta http-equiv="Expires" content="0">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#090A0E">
<meta name="description" content="戈帷杀 — 兵戈为骨、帷幄为谋、杀牌为局。Java + libGDX 1.14.2 横屏原生开源同人卡牌，手机端完整核心本体 APK，电脑端全量资源包，88 仓逐仓署名，免费非商业。">
<meta property="og:title" content="戈帷杀 · 兵戈帷幄 · 开源同人卡牌">
<meta property="og:description" content="手机端主入口 / 仅电脑端资源包；88 仓授权署名与开源义务公示。">
<meta property="og:type" content="website">
<link rel="icon" href="favicon.ico">
<title>戈帷杀 · 兵戈帷幄 · 开源同人卡牌</title>
<style>
:root{
  --bg:#090A0E; --bg2:#0C0F16; --panel:#121622; --panel2:#171C2A;
  --gold:#D8B476; --gold-hi:#F4DCA9; --gold-dim:#8F7446;
  --red:#B64533; --jade:#63B89C;
  --fg:#EFEAE0; --muted:#A7A094; --soft:#736E65;
  --line:rgba(216,180,118,.22); --line2:rgba(216,180,118,.48);
  --serif:"Songti SC","STSong","Noto Serif CJK SC","Source Han Serif SC","SimSun",serif;
  --sans:system-ui,-apple-system,"PingFang SC","Noto Sans CJK SC","Microsoft YaHei",sans-serif;
  --mono:ui-monospace,SFMono-Regular,Menlo,Consolas,monospace;
  --r-1:6px; --r-2:12px;
  --dur-1:120ms; --dur-2:180ms; --dur-3:240ms; --dur-4:320ms; --dur-5:420ms;
  --ease:cubic-bezier(.22,1,.36,1);
  --nav-h:68px; --py:0px;
}
*{box-sizing:border-box}
html{scroll-behavior:smooth;scroll-padding-top:calc(var(--nav-h) + 24px)}
body{margin:0;background:var(--bg);color:var(--fg);font-family:var(--sans);font-size:16px;line-height:1.72;-webkit-font-smoothing:antialiased;overflow-x:clip}
a{color:var(--gold);text-decoration:none;transition:color var(--dur-2) var(--ease)}
a:hover{color:var(--gold-hi)}
a:focus-visible,button:focus-visible{outline:2px solid var(--gold);outline-offset:3px}
code,.num{font-family:var(--mono);font-variant-numeric:tabular-nums;word-break:break-all}
code{font-size:.84em;color:var(--gold-hi)}
.wrap{position:relative;z-index:3;max-width:1440px;margin:0 auto;padding:0 56px}
p{margin:0 0 16px;max-width:75ch}
.small{font-size:13px;line-height:1.65}.muted{color:var(--muted)}

/* 顶栏：首屏透明压于主视觉，滚动后实底（唯一 top:0 sticky） */
.nav{position:sticky;top:0;z-index:50;height:var(--nav-h);background:linear-gradient(180deg,rgba(9,10,14,.72),rgba(9,10,14,.08));border-bottom:1px solid rgba(216,180,118,.14);transition:background var(--dur-4) var(--ease),border-color var(--dur-4) var(--ease)}
body.scrolled .nav{background:rgba(9,10,14,.96);border-bottom-color:var(--line);backdrop-filter:blur(14px)}
.nav-in{max-width:1440px;margin:0 auto;padding:0 56px;height:100%;display:flex;align-items:center;gap:32px}
.brand{display:flex;align-items:center;gap:12px;color:var(--fg);flex:0 0 auto}
.brand:hover{color:var(--fg)}
.seal{width:36px;height:36px;flex:0 0 36px;display:grid;place-items:center;border:1px solid var(--line2);color:var(--gold-hi);font-family:var(--serif);font-size:21px;font-weight:700;line-height:1;background:linear-gradient(135deg,rgba(182,69,51,.34),rgba(216,180,118,.12))}
.brand-name{font-family:var(--serif);font-size:21px;letter-spacing:.12em;line-height:1}
.brand-sub{font-family:var(--mono);font-size:10px;letter-spacing:.18em;color:var(--gold-dim);display:block;margin-top:4px}
.nav-links{display:flex;gap:24px;align-items:center;flex:1;overflow-x:auto;scrollbar-width:none;white-space:nowrap}
.nav-links::-webkit-scrollbar{display:none}
.nav-links a{color:var(--muted);font-size:14px;padding:8px 0;border-bottom:1px solid transparent;transition:color var(--dur-2) var(--ease),border-color var(--dur-2) var(--ease)}
.nav-links a:hover,.nav-links a.active{color:var(--gold-hi);border-color:var(--gold)}
.btn-primary{position:relative;overflow:hidden}
.btn-primary::after{content:"";position:absolute;top:0;left:-60%;width:45%;height:100%;background:linear-gradient(110deg,transparent,rgba(255,255,255,.34),transparent);transform:translate3d(0,0,0);transition:transform 420ms var(--ease);pointer-events:none}
.btn-primary:hover::after{transform:translate3d(320%,0,0)}
.btn{display:inline-flex;align-items:center;justify-content:center;gap:8px;min-height:46px;padding:0 22px;border-radius:var(--r-1);border:1px solid var(--line2);color:var(--gold-hi);background:rgba(9,10,14,.55);font-family:var(--sans);font-size:14px;font-weight:500;white-space:nowrap;cursor:pointer;transition:transform var(--dur-2) var(--ease),background var(--dur-2) var(--ease),border-color var(--dur-2) var(--ease),box-shadow var(--dur-2) var(--ease)}
.btn:hover{transform:translateY(-2px);background:rgba(216,180,118,.14);border-color:var(--gold);color:var(--gold-hi)}
.btn:active{transform:scale(.97)}
.btn:disabled{opacity:.45;pointer-events:none}
.btn-primary{background:linear-gradient(135deg,#E2C48B,#C69B5C);border-color:var(--gold);color:#17120B;font-weight:700;box-shadow:0 0 0 1px rgba(244,220,169,.24) inset,0 8px 28px rgba(216,180,118,.16)}
.btn-primary:hover{background:linear-gradient(135deg,#F4DCA9,#D8B476);border-color:var(--gold-hi);color:#17120B;box-shadow:0 0 0 1px var(--gold-hi) inset,0 10px 34px rgba(216,180,118,.28)}
.btn-sm{min-height:38px;padding:0 16px;font-size:13px}

/* 通用分区背景与光感 */
.bg-layer{position:absolute;inset:-8% 0;background-size:cover;background-position:center;pointer-events:none;will-change:transform;transform:translate3d(0,var(--py),0)}
.veil{position:absolute;inset:0;pointer-events:none}
.sec{position:relative;padding:120px 0;overflow:hidden;border-top:1px solid rgba(216,180,118,.14)}
.sec-head{display:flex;align-items:baseline;gap:18px;margin:0 0 44px;flex-wrap:wrap}
.eyebrow{font-family:var(--mono);font-size:12px;letter-spacing:.22em;color:var(--gold);text-transform:uppercase}
.sec-title{font-family:var(--serif);font-size:clamp(33px,3.4vw,52px);line-height:1.24;letter-spacing:-.01em;margin:0}
.h3{font-family:var(--serif);font-size:clamp(21px,1.9vw,26px);line-height:1.32;margin:0 0 12px}
.tag{display:inline-flex;align-items:center;gap:6px;font-family:var(--mono);font-size:11px;letter-spacing:.12em;padding:4px 10px;border:1px solid var(--line2);border-radius:var(--r-1);color:var(--gold-hi);margin-bottom:16px}
.tag.mob{border-color:var(--gold);background:rgba(216,180,118,.12)}
.tag.pc{border-color:rgba(167,160,148,.35);color:var(--muted);background:rgba(167,160,148,.06)}
.note-box{margin-top:20px;padding:14px 16px;border-left:2px solid var(--gold-dim);background:rgba(216,180,118,.05);font-size:13px;color:var(--muted)}

/* 动效令牌：仅 transform/opacity，reduced-motion 全关 */
@keyframes kenburns{0%{transform:scale(1.03) translate3d(0,0,0)}100%{transform:scale(1.12) translate3d(-1.6%,-1.2%,0)}}
@keyframes glowBreath{0%{opacity:.55}100%{opacity:1}}
@keyframes heroIn{from{opacity:0;transform:translate3d(0,20px,0)}to{opacity:1;transform:none}}
.progress-line{position:absolute;left:0;bottom:0;width:100%;height:2px;background:linear-gradient(90deg,var(--gold-dim),var(--gold-hi));transform-origin:left center;transform:scaleX(var(--prog,0));pointer-events:none}

/* Hero：全出血电影主视觉 + 7:5 非对称 + 动态推镜/光晕/粒子光感 */
.hero{position:relative;min-height:calc(100svh - var(--nav-h));min-height:calc(100dvh - var(--nav-h));display:flex;align-items:center;overflow:hidden;background:var(--bg)}
.hero .bg-layer{background-image:url('assets/hero-warroom.webp?__ART_VER__');background-position:68% 38%;animation:kenburns 22s ease-in-out infinite alternate;will-change:transform}
.hero .veil{background:linear-gradient(96deg,rgba(9,10,14,.90) 0%,rgba(9,10,14,.72) 32%,rgba(9,10,14,.16) 66%,rgba(9,10,14,.42) 100%),linear-gradient(0deg,var(--bg) 0%,transparent 22%)}
.hero::after{content:"";position:absolute;inset:0;pointer-events:none;background:radial-gradient(42% 48% at 74% 26%,rgba(216,180,118,.18),transparent 70%);animation:glowBreath 7s ease-in-out infinite alternate}
.hero-kicker,.hero h1,.hero-en,.hero-claim,.hero-lead,.hero-cta,.hero-side{animation:heroIn 420ms var(--ease) both}
.hero-kicker{animation-delay:60ms}.hero h1{animation-delay:140ms}.hero-en{animation-delay:210ms}
.hero-claim{animation-delay:280ms}.hero-lead{animation-delay:350ms}.hero-cta{animation-delay:420ms}.hero-side{animation-delay:480ms}
.embers{position:absolute;inset:0;width:100%;height:100%;pointer-events:none;z-index:2}
.hero-grid{position:relative;z-index:3;width:100%;display:grid;grid-template-columns:7fr 5fr;gap:48px;align-items:end;padding-top:96px;padding-bottom:72px}
.hero-kicker{font-family:var(--mono);font-size:12px;letter-spacing:.24em;color:var(--gold);margin-bottom:24px;text-shadow:0 2px 12px rgba(0,0,0,.85)}
.hero h1{font-family:var(--serif);font-size:clamp(68px,8.4vw,120px);line-height:1.18;letter-spacing:.08em;margin:0 0 6px;color:var(--fg);text-shadow:0 4px 40px rgba(0,0,0,.6)}
.hero-en{font-family:var(--mono);font-size:12px;letter-spacing:.34em;color:var(--gold-dim);margin-bottom:28px}
.hero-claim{font-family:var(--serif);font-size:clamp(21px,2.1vw,32px);line-height:1.36;color:var(--gold-hi);margin:0 0 20px}
.hero-lead{max-width:46ch;color:var(--fg);font-size:16px;margin-bottom:32px}
.hero-cta{display:flex;gap:12px;flex-wrap:wrap}
.hero-side{border-left:1px solid var(--line);padding-left:32px;background:linear-gradient(90deg,rgba(9,10,14,.35),transparent)}
.kv{display:grid;grid-template-columns:auto 1fr;gap:8px 20px;font-size:14px;padding:9px 0;border-bottom:1px solid rgba(216,180,118,.12)}
.kv dt{color:var(--muted)}.kv dd{margin:0;text-align:right;color:var(--fg)}
.scroll-cue{font-family:var(--mono);font-size:11px;letter-spacing:.2em;color:var(--gold-dim);margin-top:32px;display:inline-block}

/* 三字之义：右侧沙盘实景 + 编辑式大字 */
.triad .bg-layer{background-image:url('assets/strategy-map.webp?__ART_VER__');background-position:82% 50%;opacity:.34}
.triad .veil{background:linear-gradient(90deg,var(--bg) 0%,rgba(9,10,14,.94) 48%,rgba(9,10,14,.58) 100%)}
.triad{display:grid;grid-template-columns:7fr 5fr;gap:48px;align-items:start}
.triad-lead{font-family:var(--serif);font-size:clamp(31px,3vw,49px);line-height:1.3;letter-spacing:-.02em;margin:0}
.triad-list{display:flex;flex-direction:column}
.triad-item{display:grid;grid-template-columns:44px 1fr;gap:16px;padding:24px 0;border-top:1px solid var(--line)}
.triad-item:last-child{border-bottom:1px solid var(--line)}
.triad-no{font-family:var(--mono);font-size:13px;color:var(--gold-dim);padding-top:6px}

/* 下载分流：手机主入口叠冷兵器光感，电脑端安静克制 */
.download .bg-layer{background-image:url('assets/blade-light.webp?__ART_VER__');background-position:18% 40%;opacity:.24}
.download .veil{background:linear-gradient(180deg,rgba(9,10,14,.85),rgba(9,10,14,.96))}
.download-grid{display:grid;grid-template-columns:7fr 5fr;gap:32px;align-items:stretch}
.panel{background:rgba(18,22,34,.92);border:1px solid var(--line);border-radius:var(--r-2);padding:32px;transition:transform var(--dur-3) var(--ease),border-color var(--dur-3) var(--ease),box-shadow var(--dur-3) var(--ease)}
.panel:hover{transform:translateY(-3px);border-color:var(--line2);box-shadow:0 16px 40px -24px rgba(0,0,0,.8)}
.panel-mobile{border-color:var(--line2);background:linear-gradient(155deg,rgba(216,180,118,.10),rgba(18,22,34,.96) 46%)}
.dl-title{font-family:var(--serif);font-size:clamp(25px,2.4vw,39px);line-height:1.25;margin:0 0 8px}
.dl-name{font-family:var(--mono);font-size:13px;color:var(--gold-hi);margin-bottom:20px}
.dl-meta{display:grid;grid-template-columns:1fr 1fr;gap:12px 24px;margin:20px 0;padding:20px 0;border-top:1px solid var(--line);border-bottom:1px solid var(--line)}
.dl-meta .l{display:block;font-size:12px;color:var(--muted);margin-bottom:4px}
.dl-meta .v{font-size:14px;color:var(--fg)}
.pack-block{padding:20px 0;border-top:1px solid var(--line)}
.pack-block:first-of-type{border-top:0;padding-top:0}
.pack-title{font-family:var(--serif);font-size:20px;margin:0 0 8px;display:flex;align-items:center;gap:10px;flex-wrap:wrap}
.pack-metrics{font-size:13px;color:var(--muted);margin-bottom:6px}

/* 大厅实景：左图右文，全幅背景 */
.hall .bg-layer{background-image:url('assets/hall-codex.webp?__ART_VER__');background-position:36% 50%;opacity:.46}
.hall .veil{background:linear-gradient(90deg,rgba(9,10,14,.52) 0%,rgba(9,10,14,.86) 44%,rgba(9,10,14,.96) 100%)}
.style-grid{display:grid;grid-template-columns:5fr 7fr;gap:32px;align-items:start}
.style-pills{display:flex;flex-wrap:wrap;gap:8px;margin-top:20px}
.pill{font-family:var(--mono);font-size:12px;padding:7px 12px;border:1px solid var(--line);border-radius:var(--r-1);color:var(--muted);background:rgba(9,10,14,.55)}
.pill.hi{border-color:var(--gold);color:var(--gold-hi);background:rgba(216,180,118,.12)}
.bullets{margin:0;padding:0 0 0 20px}.bullets li{margin:8px 0;color:var(--fg)}

/* 实测数字：右对齐等宽列 */
.metrics{display:grid;grid-template-columns:repeat(4,1fr);gap:1px;background:var(--line);border:1px solid var(--line);border-radius:var(--r-2);overflow:hidden}
.metric{background:rgba(18,22,34,.94);padding:24px}
.metric .n{font-family:var(--mono);font-variant-numeric:tabular-nums;font-size:clamp(25px,2.6vw,39px);line-height:1.2;color:var(--gold-hi);display:block}
.metric .l{font-size:13px;color:var(--muted);display:block;margin-top:8px}
.metric .s{font-size:12px;color:var(--soft);display:block;margin-top:4px}
.two-col{display:grid;grid-template-columns:1fr 1fr;gap:32px}

/* 表格：细分隔线情报列表 */
.table-wrap{overflow-x:auto;border:1px solid var(--line);border-radius:var(--r-2);background:rgba(18,22,34,.94)}
table{width:100%;border-collapse:collapse;font-size:13px}
th,td{text-align:left;padding:12px 16px;border-bottom:1px solid rgba(216,180,118,.12);vertical-align:top}
th{font-family:var(--mono);font-size:11px;letter-spacing:.1em;color:var(--gold);background:var(--panel2);white-space:nowrap;position:sticky;top:0}
tbody tr:hover{background:rgba(216,180,118,.05)}
tbody tr:last-child td{border-bottom:0}
td a{word-break:break-all}
table td:nth-child(2),table td:nth-child(3){max-width:280px;word-break:break-word}

/* 页尾：牌局实景 + 最终 CTA */
.footer{position:relative;overflow:hidden;border-top:1px solid var(--line);padding:96px 0 48px;background:var(--bg2)}
.footer .bg-layer{background-image:url('assets/card-table.webp?__ART_VER__');background-position:50% 62%;opacity:.32}
.footer .veil{background:linear-gradient(180deg,var(--bg) 0%,rgba(9,10,14,.62) 42%,rgba(9,10,14,.94) 100%)}
.footer-cta{display:flex;justify-content:space-between;align-items:center;gap:32px;flex-wrap:wrap;margin-bottom:56px}
.footer-cta h2{font-family:var(--serif);font-size:clamp(33px,3.4vw,52px);line-height:1.24;margin:0}
.footer-meta{display:flex;gap:24px;flex-wrap:wrap;font-size:12px;color:var(--soft);font-family:var(--mono);border-top:1px solid var(--line);padding-top:24px}

/* 实景画廊：让生成的大气画面真正被看见 */
.gallery-grid{display:grid;grid-template-columns:1.3fr 1fr 1fr;gap:20px}
.gcard{position:relative;overflow:hidden;border:1px solid var(--line);border-radius:var(--r-2);aspect-ratio:4/3;transition:transform var(--dur-3) var(--ease),border-color var(--dur-3) var(--ease)}
.gcard-bg{position:absolute;inset:0;background-size:cover;background-position:center;transition:transform 480ms var(--ease);will-change:transform}
.gcard:hover{transform:translateY(-4px);border-color:var(--line2)}
.gcard:hover .gcard-bg{transform:scale(1.08)}
.gcard::after{content:"";position:absolute;inset:0;background:linear-gradient(0deg,rgba(9,10,14,.92) 0%,rgba(9,10,14,.12) 56%,transparent 100%)}
.gcard .cap{position:absolute;left:20px;right:20px;bottom:18px;z-index:2}
.gcard h3{font-family:var(--serif);font-size:20px;margin:0 0 4px;line-height:1.3}
.gcard p{font-size:12px;color:var(--muted);margin:0;line-height:1.5}

.reveal{opacity:0;transform:translate3d(0,24px,0);transition:opacity var(--dur-5) var(--ease),transform var(--dur-5) var(--ease)}
.reveal.in{opacity:1;transform:none}
@media (max-width:1024px){
  .wrap,.nav-in{padding:0 24px}
  .hero-grid,.triad,.download-grid,.style-grid{grid-template-columns:1fr;gap:32px}
  .hero-side{border-left:0;border-top:1px solid var(--line);padding-left:0;padding-top:24px}
  .metrics{grid-template-columns:repeat(2,1fr)}.two-col{grid-template-columns:1fr}
  .sec,.footer{padding:72px 0}
}
@media (max-width:640px){
  .wrap,.nav-in{padding:0 18px}
  .nav-links{gap:14px}.nav-in .btn-sm{display:none}
  .brand-name{font-size:18px}.seal{width:32px;height:32px;flex-basis:32px;font-size:18px}
  /* Hero：上半 52svh 完整露出主视觉，下半承载标题与 CTA */
  .hero{align-items:flex-end}
  .hero .bg-layer{inset:0 0 auto;height:52svh;background-position:62% 34%;animation-duration:18s}
  .hero .veil{background:linear-gradient(0deg,var(--bg) 0%,rgba(9,10,14,.80) 14%,rgba(9,10,14,.12) 62%,rgba(9,10,14,.26) 100%)}
  .hero::after{background:radial-gradient(60% 42% at 62% 26%,rgba(216,180,118,.20),transparent 72%)}
  .hero-grid{display:block;padding-top:calc(52svh - var(--nav-h) - 28px);padding-bottom:36px}
  .hero-kicker{font-size:10px;letter-spacing:.14em;margin-bottom:14px}
  .hero h1{font-size:54px;letter-spacing:.06em;margin-bottom:4px}
  .hero-en{font-size:10px;letter-spacing:.20em;margin-bottom:16px}
  .hero-claim{font-size:21px;margin-bottom:12px}
  .hero-lead{font-size:14px;line-height:1.65;margin-bottom:22px}
  .scroll-cue{display:none}
  .hero-side{margin-top:28px;padding:16px 0 0;border-left:0;border-top:1px solid var(--line);background:none}
  .hero-side .eyebrow{font-size:11px;margin-bottom:8px}
  .kv{font-size:13px;padding:7px 0}
  .sec{padding:64px 0}
  .sec-head{gap:10px;margin-bottom:28px}
  .eyebrow{font-size:10px;letter-spacing:.16em}
  .sec-title{font-size:28px;line-height:1.28}
  .triad-lead{font-size:22px;line-height:1.45;margin-bottom:24px}
  .triad .bg-layer{inset:0;opacity:.42;background-position:76% 50%}
  .triad .veil{background:linear-gradient(180deg,rgba(9,10,14,.86),rgba(9,10,14,.94))}
  .triad-item{padding:18px 0;grid-template-columns:32px 1fr;gap:10px}
  .h3{font-size:20px}
  /* 实景画廊：手机端横滑大图，画面完整可见 */
  .gallery-grid{display:flex;overflow-x:auto;gap:14px;scroll-snap-type:x mandatory;margin:0 -18px;padding:0 18px 8px}
  .gallery-grid::-webkit-scrollbar{display:none}
  .gcard{flex:0 0 84%;aspect-ratio:4/3;scroll-snap-align:start}
  .gcard h3{font-size:18px}
  /* 下载 / 大厅 / 页尾：顶部实景图带，避免整屏压黑 */
  .download .bg-layer,.hall .bg-layer{inset:0 0 auto;height:210px;opacity:.72}
  .download .veil,.hall .veil{background:linear-gradient(180deg,rgba(9,10,14,.24) 0%,rgba(9,10,14,.80) 58%,var(--bg) 100%)}
  .style-grid{display:block}
  .style-grid .panel{margin-bottom:24px}
  .panel{padding:20px}
  .dl-title{font-size:24px}
  .dl-meta{grid-template-columns:1fr;gap:10px;margin:16px 0;padding:14px 0}
  .metrics{grid-template-columns:1fr 1fr}
  .metric{padding:16px}
  .metric .n{font-size:24px}
  .two-col{grid-template-columns:1fr}
  .footer{padding:64px 0 36px}
  .footer .bg-layer{inset:0 0 auto;height:220px;opacity:.55}
  .footer .veil{background:linear-gradient(180deg,rgba(9,10,14,.30),var(--bg2) 100%)}
  .footer-cta h2{font-size:28px}
  body{padding-bottom:env(safe-area-inset-bottom)}
}
@media (prefers-reduced-motion:reduce){
  *,*::before,*::after{animation-duration:.01ms!important;animation-iteration-count:1!important;transition-duration:.01ms!important;scroll-behavior:auto!important}
  .reveal{opacity:1;transform:none}.embers{display:none}.bg-layer,.hero .bg-layer{animation:none!important;transform:none!important}
  .hero-kicker,.hero h1,.hero-en,.hero-claim,.hero-lead,.hero-cta,.hero-side{animation:none!important;opacity:1;transform:none}
}
</style>
</head>
<body>
<header class="nav">
  <div class="nav-in">
    <a class="brand" href="#top" aria-label="戈帷杀首页"><span class="seal" aria-hidden="true">戈</span><span><span class="brand-name">戈帷杀</span><span class="brand-sub">GEWEISHA · OPEN SOURCE</span></span></a>
    <nav class="nav-links" aria-label="页面导航">
      <a href="#name">释义</a><a href="#download">下载</a><a href="#hall">大厅</a><a href="#metrics">实数</a><a href="#downloader">下载器</a><a href="#credits">致谢名单</a><a href="#license">开源义务</a>
    </nav>
    <a class="btn btn-primary btn-sm" href="__APK_URL__">Android 下载 ↓</a>
  </div>
  <div class="progress-line" aria-hidden="true"></div>
</header>

<main id="top">
<section class="hero" aria-label="戈帷杀首屏">
  <div class="bg-layer" aria-hidden="true"></div><div class="veil" aria-hidden="true"></div>
  <canvas class="embers" aria-hidden="true"></canvas>
  <div class="wrap hero-grid">
    <div>
      <div class="hero-kicker">JAVA + LIBGDX 1.14.2 · 横屏原生 · 开源同人卡牌</div>
      <h1>戈帷杀</h1>
      <div class="hero-en">GEWEISHA · BINGE WEIWO · KAIYUAN TONGREN</div>
      <p class="hero-claim">兵戈为骨 · 帷幄为谋 · 杀牌为局</p>
      <p class="hero-lead">手机端主入口：完整核心本体 APK，装完即可进入原生大厅、切换大厅视觉；其余 16 GiB 素材由 App 内分片续传下载器按需/一键拉取，完整对局逻辑 Android 适配中，全程不需要电脑、不需要手动合并分卷。</p>
      <div class="hero-cta">
        <a class="btn btn-primary" href="#download">手机端主入口 · Android 下载 ↓</a>
        <a class="btn" href="#credits">88 仓致谢名单</a>
      </div>
      <span class="scroll-cue">SCROLL TO EXPLORE · 01 / 08</span>
    </div>
    <div class="hero-side">
      <div class="eyebrow" style="margin-bottom:16px">CURRENT RELEASE</div>
      <dl style="margin:0">
        <div class="kv"><dt>客户端</dt><dd>Java + libGDX 1.14.2</dd></div>
        <div class="kv"><dt>包名</dt><dd><code>com.geweisha.game</code></dd></div>
        <div class="kv"><dt>核心 APK</dt><dd class="num">__APK_MB__ MB</dd></div>
        <div class="kv"><dt>授权署名</dt><dd class="num">88 纳入 / 59 排除</dd></div>
        <div class="kv"><dt>许可</dt><dd>GPL-3.0 源码全公开</dd></div>
        <div class="kv"><dt>原则</dt><dd>免费非商业 · 0 官方素材</dd></div>
      </dl>
      <p class="small muted" style="margin-top:20px">公开仓 <a href="https://github.com/AYK521-1314/geweisha">AYK521-1314/geweisha</a> · 由 GitHub Actions 从 <code>main</code> 的 <code>m15_site/</code> 目录发布 · 域名 <code>geweisha.online</code></p>
    </div>
  </div>
</section>

<section class="sec triad" id="name">
  <div class="bg-layer" aria-hidden="true"></div><div class="veil" aria-hidden="true"></div>
  <div class="wrap">
    <div class="sec-head"><span class="eyebrow">01 / THE NAME</span><h2 class="sec-title reveal">三字之义，即一局之形</h2></div>
    <div class="triad reveal">
      <p class="triad-lead">不是对既有名称的复刻，而是从「兵、戈、帷、幄、杀」拆出一套开源同人卡牌自己的语气：以器载骨，以谋定势，以牌成局。</p>
      <div class="triad-list">
        <div class="triad-item"><span class="triad-no">01</span><div><h3 class="h3">兵戈为骨</h3><p class="muted small">横屏原生、逻辑 60Hz 固定步长与帧间姿态插值，规则层与渲染层分离，所有判定可复现。</p></div></div>
        <div class="triad-item"><span class="triad-no">02</span><div><h3 class="h3">帷幄为谋</h3><p class="muted small">默认掌中群英大厅＋名将谱风格优先，七套 UI 风格按需切换，信息层次清晰可读。</p></div></div>
        <div class="triad-item"><span class="triad-no">03</span><div><h3 class="h3">杀牌为局</h3><p class="muted small">核心对局与常用牌堆完整内嵌手机 APK；88 仓逐仓署名，59 排除分发仓不列入。</p></div></div>
      </div>
    </div>
  </div>
</section>

<section class="sec" id="gallery">
  <div class="wrap">
    <div class="sec-head"><span class="eyebrow">ATMOSPHERE / 视觉实景</span><h2 class="sec-title reveal">兵戈、帷幄与牌局</h2></div>
    <div class="gallery-grid reveal">
      <div class="gcard reveal"><div class="gcard-bg" style="background-image:url('assets/hall-codex.webp?__ART_VER__')"></div><div class="cap"><h3>名将谱 · 殿宇</h3><p>默认掌中群英大厅与名将谱风格的东方军谋氛围</p></div></div>
      <div class="gcard reveal"><div class="gcard-bg" style="background-image:url('assets/blade-light.webp?__ART_VER__')"></div><div class="cap"><h3>兵戈为骨</h3><p>冷冽青铜与暗红旌旗，规则层与渲染层分离</p></div></div>
      <div class="gcard reveal"><div class="gcard-bg" style="background-image:url('assets/card-table.webp?__ART_VER__')"></div><div class="cap"><h3>杀牌为局</h3><p>常用牌堆与牌局光影，核心资源随 APK 内嵌</p></div></div>
    </div>
  </div>
</section>

<section class="sec download" id="download">
  <div class="bg-layer" aria-hidden="true"></div><div class="veil" aria-hidden="true"></div>
  <canvas class="embers" aria-hidden="true"></canvas>
  <div class="wrap">
    <div class="sec-head"><span class="eyebrow">02 / DOWNLOAD · 端别分流</span><h2 class="sec-title reveal">手机装本体，电脑取全量</h2></div>
    <div class="download-grid">
      <div class="panel panel-mobile reveal">
        <span class="tag mob">手机端主入口 · 直接安装，无需电脑</span>
        <h3 class="dl-title">Android 完整核心本体</h3>
        <div class="dl-name">__APK_FILE__ · 包名 com.geweisha.game</div>
        <p>内含核心程序 JAR、<b>默认掌中群英大厅全套 UI</b>、基础立绘 / 卡牌框 / 字体 / 音效 / 常用牌堆与 88 仓署名，手机装完即可进入原生大厅并切换大厅视觉（完整对局逻辑 Android 适配中）。其余 16 GiB 资源由 App 内分片续传下载器按需或一键拉取。</p>
        <div class="dl-meta">
          <div><span class="l">APK 体积</span><span class="v num">__APK_BYTES__ B（__APK_MB__ MB）</span></div>
          <div><span class="l">签名模式</span><span class="v">固定公开自签（可覆盖升级）</span></div>
          <div><span class="l">版本栈</span><span class="v">libGDX 1.14.2 · AGP 9.5.3 · minSdk 24</span></div>
          <div><span class="l">资源上限</span><span class="v">远小于 Releases 2 GiB 单资产上限</span></div>
        </div>
        <div style="margin-bottom:12px"><span class="small muted">APK SHA256</span><br><code>__APK_SHA__</code></div>
        <div class="hero-cta" style="margin-top:20px">
          <a class="btn btn-primary" href="__APK_URL__">下载 Android APK ↓</a>
          <a class="btn" href="__RELEASE_URL__">Release 页</a>
        </div>
        <div class="note-box">正式安全签名可在仓库 Secrets 配置 <code>ANDROID_KEYSTORE_BASE64</code> 等 4 项后自动启用；当前公开自签证书固定不轮换，安装需在手机端允许未知来源。iOS IPA 尚未产出，本页不挂直链；真机 30 分钟 120fps 验收：未执行。</div>
      </div>
      <div class="panel reveal">
        <span class="tag pc">仅电脑端资源包 · 手机端无需下载</span>
        <h3 class="dl-title">全量离线资源包</h3>
        <p class="muted small">供电脑端离线整合与二次分发核验；手机端请直接使用左侧 APK＋App 内下载器，不要手动合并分卷。</p>
        <div class="pack-block">
          <h4 class="pack-title">① 本体包 <span class="tag pc" style="margin:0">仅电脑端</span></h4>
          <div class="pack-metrics num">9,445,494,357 B（8.797 GiB）· 48,546 条目</div>
          <code>d716ca53ebaa6ee7be206d481435a2793b9765d220329c0f6f06eae2f371fe2a</code>
        </div>
        <div class="pack-block">
          <h4 class="pack-title">② 完整扩展包 <span class="tag pc" style="margin:0">仅电脑端</span></h4>
          <div class="pack-metrics num">7,668,814,455 B（7.142 GiB）· 95,548 条目</div>
          <code>c9283c16890c23a5c9c1f623beea5ee8893bd45cf538a9e40cafb23d6808ce82</code>
        </div>
        <div class="pack-block">
          <h4 class="pack-title">③ 合并单包 ZIP64 <span class="tag pc" style="margin:0">可选 · M20C</span></h4>
          <div class="pack-metrics num">__M20C_BYTES__ B · __M20C_ENTRIES__ 条目 · __M20C_CHUNKS__ 个按需分包</div>
          <code>__M20C_SHA__</code>
          <p class="small muted" style="margin:8px 0 0">合并前两包锚点 <code>d716ca53…</code> / <code>c9283c16…</code> 原样保留作溯源；合并仅重建统一 ZIP64 中央目录，单包 SHA256 按实测回填。默认安装<b>不触发全量下载</b>：按本体/武将/皮肤/语音/骨骼/UI 主题分 __M20C_CHUNKS__ 个连续区间分包，单次几十～几百 MB，标准档 __M20C_STD_BYTES__ B，高清档 __M20C_HD_BYTES__ B 可选；版本更新按 1 MiB 块只传差异。</p>
        </div>
        <p class="small muted">两包合计 <span class="num">17,114,308,812 B（15.939 GiB）</span>；当前实测值，随授权源并入按实测回填，不写死体积、不隐藏差额。不含无授权整合包素材。分层免费分发：L1 国内高速镜像 → L1b 免费香港 ECS → L2 Cloudflare R2 不限人数兜底，全部 0 元流量费；不可用时自动回落并提示「免费慢速通道，可只下所需分包」，不拒绝任何下载者。付费满速源留作有赞助后的可选项。</p>
        <div class="pack-block" style="margin-top:14px">
          <h4 class="pack-title">L1 免费单包镜像 <span class="tag" style="margin:0">__M20C_L1_STATE__</span></h4>
          <p class="small muted" style="margin:8px 0 0">__M20C_L1_DESC__</p>
          <a class="btn btn-sm" style="margin-top:10px" href="__M20C_L1_URL__" rel="nofollow noopener">打开 L1 镜像与按需分包索引 ↗</a>
        </div>
        <a class="btn btn-sm" style="margin-top:12px" href="https://github.com/AYK521-1314/geweisha/releases">前往 GitHub Releases ↗</a>
      </div>
    </div>
  </div>
</section>

<section class="sec hall" id="hall">
  <div class="bg-layer" aria-hidden="true"></div><div class="veil" aria-hidden="true"></div>
  <div class="wrap">
    <div class="sec-head"><span class="eyebrow">03 / HALL &amp; VISUALS</span><h2 class="sec-title reveal">大厅视觉与动皮分层</h2></div>
    <div class="style-grid reveal">
      <div class="panel">
        <h3 class="h3">名将谱风格（HeroCodexEdition）优先</h3>
        <p class="muted">官网与大堂视觉优先展示名将谱风格，运行态显示名按公开命名映射做原创避让改名，作者与仓库署名不改名。默认大厅为掌中群英大厅 <code>palm_hall</code>，其余六套在设置内切换：</p>
        <div class="style-pills">
          <span class="pill hi">palm_hall · 默认</span><span class="pill">classic_table</span><span class="pill">hero_codex</span>
          <span class="pill">online_table</span><span class="pill">tenyear_hall</span><span class="pill">multi_hall</span><span class="pill">spirit_hall</span>
        </div>
      </div>
      <div>
        <ul class="bullets">
          <li><b>授权池实有 295 套骨骼动皮</b>：重分类后 <b>276 武将＋19 将灵</b>（精确命中 15 名将灵 / 19 套），对应三国 <b>180 名角色</b>有骨骼；原 25 套 Q 版专用目录骨骼与 57 官方将灵 0 命中，不混算。</li>
          <li><b>官方动皮已核验下界 154 套</b>（11 篇官方公告纯文本，整体分母 <b>unresolved</b>）；其中官方动皮真缺口含将灵 <b>20 人 / 38 套</b>（57 将灵全量核对，另 22 人无动皮文本证据或跨 IP 联动，不摊派缺口）。</li>
          <li><b>骨骼动效不全处统一标注「自研等效表现覆盖」</b>，不冒充官方动皮；全维度<b>尚未收齐、分母 unresolved</b>，不作全量结论。</li>
          <li>原生端采用「原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值）」，禁补帧/帧复制/MEMC；真机 30 分钟 120fps 验收：未执行。</li>
        </ul>
        <p class="small muted">离线元数据沿用 <a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/gap_ledger.tsv">docs/gap_ledger.tsv</a>、<a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/public_character_gap.tsv">docs/public_character_gap.tsv</a>、<a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/dynamic_skin_existence_index.tsv">docs/dynamic_skin_existence_index.tsv</a>。</p>
      </div>
    </div>
  </div>
</section>

<section class="sec" id="metrics">
  <div class="wrap">
    <div class="sec-head"><span class="eyebrow">04 / VERIFIED COUNTS</span><h2 class="sec-title reveal">全维度实测实数</h2></div>
    <div class="metrics reveal">
      <div class="metric"><span class="n">3,371</span><span class="l">角色 / 规则层</span><span class="s">三国 2,282 ＋ 跨 IP 1,089</span></div>
      <div class="metric"><span class="n">2,207</span><span class="l">官方并集条目</span><span class="s">1,515 历史人物</span></div>
      <div class="metric"><span class="n">14,631</span><span class="l">立绘</span><span class="s">覆盖 2,601 角色</span></div>
      <div class="metric"><span class="n">8,789</span><span class="l">静态皮肤</span><span class="s">覆盖 1,015 角色</span></div>
      <div class="metric"><span class="n">28,117</span><span class="l">语音</span><span class="s">覆盖 1,746 角色</span></div>
      <div class="metric"><span class="n">295</span><span class="l">授权池骨骼动皮</span><span class="s">276 武将＋19 将灵</span></div>
      <div class="metric"><span class="n">88 / 59</span><span class="l">纳入 / 排除分发仓</span><span class="s">147 行同源清单</span></div>
      <div class="metric"><span class="n">0</span><span class="l">官方素材 / 零残留命中</span><span class="s">官方 3,544 索引 0 命中</span></div>
    </div>
    <p class="small muted" style="margin-top:24px">本页数值均为当前实测值，随授权源并入按实测回填，不写死体积、不隐藏差额。</p>
  </div>
</section>

<section class="sec" id="downloader">
  <div class="wrap">
    <div class="sec-head"><span class="eyebrow">05 / IN-APP DOWNLOADER</span><h2 class="sec-title reveal">App 内分片续传资源下载器</h2></div>
    <div class="two-col reveal">
      <div class="panel">
        <h3 class="h3">资源五层，基础层随 APK</h3>
        <ul class="bullets small">
          <li><code>BASE</code> 基础层：核心 JAR＋默认掌中群英大厅全套 UI＋基础立绘/卡牌框/字体/音效/常用牌堆＋88 仓署名（随 APK）</li>
          <li><code>HALLS_UI</code> 大厅 / UI 风格（按需增量）</li>
          <li><code>PORTRAITS</code> 立绘 · <code>STATIC_SKINS</code> 静态皮肤</li>
          <li><code>SKELETON_SKINS</code> 骨骼动皮 · <code>VOICES</code> 语音</li>
          <li><b>默认安装零远程下载</b>；用到哪个拉哪个，单次几十～几百 MB，全量 15.939 GiB 降级为可选入口，不首启强下</li>
          <li>支持按角色/风格/类别增量与「一键下载全部」，全程不需要电脑、不需要手动合并分卷</li>
        </ul>
      </div>
      <div class="panel">
        <h3 class="h3">传输、校验与分层免费调度</h3>
        <ul class="bullets small">
          <li>HTTP Range 分片（8 MiB）、SQLite 断点续传、5 次指数退避重试、Wi-Fi 提示、前台服务后台下载、进度与剩余量展示</li>
          <li><b>L1</b> 免费国内单包镜像（Range 206）→ <b>L1b</b> 免费香港 ECS → <b>L2</b> Cloudflare R2 不限人数兜底；自动回落并提示「免费慢速通道」，不弹下载失败中断；<b>L3</b> 满速付费源待有赞助再启用</li>
          <li>逐分包 SHA256 ＋ 合并总 SHA256 对齐实测单包 <code>__M20C_SHA_SHORT__</code>（溯源锚点 <code>d716ca53…</code> / <code>c9283c16…</code> 不动）</li>
          <li>1 MiB 块级增量更新只传差异块；流式解压、ETC2/ASTC 纹理与 LRU 缓存，不保留分卷与 zip 副本，避免解压导致存储翻倍</li>
        </ul>
        <a class="btn btn-sm" style="margin-top:16px" href="https://github.com/AYK521-1314/geweisha/blob/main/docs/m17_resource_downloader_design.md">查看下载器方案 ↗</a>
        <a class="btn btn-sm" style="margin-top:16px" href="https://github.com/AYK521-1314/geweisha/blob/main/docs/m20c_release_report.json">查看 M20C 实测报告 ↗</a>
      </div>
    </div>
  </div>
</section>

<section class="sec" id="credits">
  <div class="wrap">
    <div class="sec-head"><span class="eyebrow">06 / ATTRIBUTION</span><h2 class="sec-title reveal">88 个纳入仓致谢名单</h2></div>
    <p class="muted">88 个纳入仓三处同源署名（<a href="credits.html">官网致谢页</a> ⇄ <code>m1_hall/config/credits.txt</code> ⇄ <code>docs/LEGAL_NOTICE.md</code>）逐仓保留作者、仓库、许可证与原始链接；逐仓许可证全文见 <a href="https://github.com/AYK521-1314/geweisha/tree/main/licenses">licenses/</a> 与 <a href="https://github.com/AYK521-1314/geweisha/blob/main/licenses/INDEX.tsv">licenses/INDEX.tsv</a>。<b>59 个排除分发仓不列致谢</b>、不进公开包。</p>
    <div class="table-wrap reveal">
      <table>
        <thead><tr><th>#</th><th>上游仓库</th><th>作者</th><th>许可证</th><th>原始链接</th></tr></thead>
        <tbody>
__TABLE_CREDITS__
        </tbody>
      </table>
    </div>
  </div>
</section>

<section class="sec" id="license">
  <div class="wrap">
    <div class="sec-head"><span class="eyebrow">07 / OPEN SOURCE OBLIGATIONS</span><h2 class="sec-title reveal">开源义务与源码公开清单</h2></div>
    <p class="muted">本仓库自研代码与构建脚本采用 GNU GPL v3.0（见根目录 <a href="https://github.com/AYK521-1314/geweisha/blob/main/LICENSE">LICENSE</a>，全文复制自项目既有许可证文件）；各纳入仓素材按其自身许可证与作者声明使用，完整清单见 <a href="https://github.com/AYK521-1314/geweisha/blob/main/docs/authorized_pack_catalog.tsv">docs/authorized_pack_catalog.tsv</a>（147 行＝88 纳入 / 59 排除）与 <code>licenses/</code>。AGPL-3.0 仓按网络条款公开完整对应源码并保留三处同源署名。</p>
    <div class="table-wrap reveal">
      <table>
        <thead><tr><th>许可证</th><th>仓数</th><th>本项目履行方式</th></tr></thead>
        <tbody>
__TABLE_LICENSE__
        </tbody>
      </table>
    </div>
    <div class="note-box" style="margin-top:32px">
      <b>边界与合规声明</b>：非商业、免费、无真实充值；不含任何官方原资产，不接入官方服务；四重零残留官方 3,544 索引 0 命中；zziyoo（子右）署名保留于 <code>docs/public_skeleton_spec.tsv</code> 来源列与三处同源致谢；正式名称以公开近似查重定稿，官方商标近似库未核验、风险留档，不作确权声明，最终以国家知识产权局商标局审查结论为准；真机 30 分钟 120fps 验收未执行；iOS IPA 尚未产出，不挂直链。
    </div>
  </div>
</section>
</main>

<footer class="footer">
  <div class="bg-layer" aria-hidden="true"></div><div class="veil" aria-hidden="true"></div>
  <div class="wrap">
    <div class="footer-cta reveal">
      <div><span class="eyebrow">08 / THE ENDGAME</span><h2>兵戈帷幄 · 一局见真章</h2></div>
      <a class="btn btn-primary" href="__APK_URL__">下载 Android 完整核心本体 ↓</a>
    </div>
    <div class="footer-meta">
      <span>戈帷杀 · GEWEISHA · com.geweisha.game</span>
      <span>Java + libGDX 1.14.2 横屏原生</span>
      <span>GPL-3.0</span>
      <span>88 纳入 / 59 排除</span>
      <span>BUILD __ART_VER__ · V4 实景版</span>
      <a href="https://github.com/AYK521-1314/geweisha">GitHub ↗</a>
      <a href="manifest.json">manifest.json</a>
      <a href="credits.html">致谢页</a>
    </div>
  </div>
</footer>
<script>
(function(){
  var reduce=matchMedia('(prefers-reduced-motion: reduce)').matches;
  var root=document.documentElement,ticking=false;
  function onScroll(){
    var y=window.scrollY,max=Math.max(1,document.documentElement.scrollHeight-innerHeight);
    document.body.classList.toggle('scrolled',y>40);
    root.style.setProperty('--prog',(y/max).toFixed(4));
    if(!reduce){
      var py=Math.min(innerWidth>1024?110:48,y*(innerWidth>1024?0.08:0.05));
      root.style.setProperty('--py',py+'px');
    }
    ticking=false;
  }
  addEventListener('scroll',function(){if(!ticking){ticking=true;requestAnimationFrame(onScroll)}},{passive:true});
  addEventListener('resize',onScroll,{passive:true});
  onScroll();
  // 章节导航高亮：滚动到哪一区，顶部对应锚点点亮
  if('IntersectionObserver'in window){
    var navs={},links=document.querySelectorAll('.nav-links a');
    links.forEach(function(a){navs[a.getAttribute('href').slice(1)]=a});
    var so=new IntersectionObserver(function(es){
      es.forEach(function(e){if(e.isIntersecting){
        links.forEach(function(a){a.classList.remove('active')});
        if(navs[e.target.id])navs[e.target.id].classList.add('active');
      }});
    },{rootMargin:'-35% 0px -55% 0px'});
    document.querySelectorAll('main section[id]').forEach(function(s){so.observe(s)});
  }
  var nodes=document.querySelectorAll('.reveal');
  if(!('IntersectionObserver'in window)||reduce){nodes.forEach(function(n){n.classList.add('in')});}
  else{
    var io=new IntersectionObserver(function(es){
      es.forEach(function(e,i){if(e.isIntersecting){e.target.style.transitionDelay=(Math.min(i,6)*70)+'ms';e.target.classList.add('in');io.unobserve(e.target);}});
    },{threshold:0.02,rootMargin:'0px 0px 120px 0px'});
    nodes.forEach(function(n){io.observe(n)});
    // 兜底：快速滚动/跳锚点时，接近视口的节点立即显示，避免出现空白屏
    function revealVisible(){
      nodes.forEach(function(n){
        if(n.classList.contains('in'))return;
        var r=n.getBoundingClientRect();
        if(r.top<innerHeight+140&&r.bottom>-140)n.classList.add('in');
      });
    }
    addEventListener('scroll',revealVisible,{passive:true});
    setTimeout(revealVisible,1200);
  }
  if(!reduce){
    var canvases=document.querySelectorAll('canvas.embers');
    var dpr=Math.min(2,devicePixelRatio||1),count=innerWidth>1024?56:32;
    var particles=[];
    for(var i=0;i<count;i++)particles.push({x:Math.random(),y:Math.random(),r:1.2+Math.random()*2.2,vy:0.00024+Math.random()*0.00052,vx:(Math.random()-.5)*0.00022,a:0.35+Math.random()*0.5,p:Math.random()*6.283,ember:(i%7===0)});
    var start=performance.now(),visible=true;
    document.addEventListener('visibilitychange',function(){visible=!document.hidden});
    function frame(now){
      requestAnimationFrame(frame);
      if(!visible)return;
      var t=(now-start)*0.001;
      canvases.forEach(function(c){
        var rect=c.getBoundingClientRect();
        if(rect.bottom<0||rect.top>innerHeight)return;
        var w=c.width=Math.max(1,Math.floor(rect.width*dpr)),h=c.height=Math.max(1,Math.floor(rect.height*dpr));
        var ctx=c.getContext('2d');ctx.clearRect(0,0,w,h);
        for(var k=0;k<particles.length;k++){
          var q=particles[k];
          var y=((q.y-t*q.vy)%1+1)%1,x=((q.x+t*q.vx+Math.sin(t*0.7+q.p)*0.004)%1+1)%1;
          var alpha=q.a*(0.55+0.45*Math.sin(t*1.4+q.p));
          ctx.beginPath();ctx.arc(x*w,y*h,q.r*dpr,0,6.283);
          ctx.fillStyle=(q.ember?'rgba(224,107,82,':'rgba(216,180,118,')+alpha.toFixed(3)+')';ctx.fill();
        }
      });
    }
    requestAnimationFrame(frame);
  }
})();
// Service Worker：强制网络优先（绕过 HTTP max-age=600），清理历史缓存
if('serviceWorker' in navigator){
  navigator.serviceWorker.register('sw.js',{updateViaCache:'none'}).then(function(reg){
    reg.update();
  }).catch(function(){});
  if(window.caches){
    caches.keys().then(function(ks){ks.filter(function(k){return k!=='geweisha-site-v1'}).forEach(function(k){caches.delete(k)})}).catch(function(){});
  }
}
</script>
</body>
</html>
'''


def main():
    rel = json.loads(REL.read_text(encoding='utf-8'))
    credits, licenses = extract_assets()
    art = json.loads((SITE / 'assets' / 'assets_manifest.json').read_text(encoding='utf-8'))
    # 版本号由图片内容 SHA256 自动派生：内容不变则不变，图片更新则自动变化，无需手工维护后缀
    art_ver = hashlib.sha256(''.join(sorted(v['sha256'] for v in art['items'].values())).encode('utf-8')).hexdigest()[:8]
    size = int(rel['bytes'])
    m20c_path = ROOT / 'docs' / 'm20c_release_report.json'
    m20c = json.loads(m20c_path.read_text(encoding='utf-8')) if m20c_path.exists() else {}
    merged = m20c.get('merged', {})
    m20c_sha = merged.get('sha256', '待实测')
    dl_cfg = json.loads((ROOT / 'docs' / 'resource_downloader_config.json').read_text(encoding='utf-8'))
    l1 = next((s for s in dl_cfg['sources']['list'] if s.get('id') == 'l1-workbuddy-mirror'), {})
    l1_online = bool(l1.get('enabled') and l1.get('shareLink'))
    l1_state = '已上线 · Range 206' if l1_online else '待发布'
    l1_url = l1.get('shareLink') or 'https://github.com/AYK521-1314/geweisha/releases'
    l1_file = l1.get('mirrorFile', 'geweisha_full.bin')
    l1_desc = (
        f'镜像文件 <code>{l1_file}</code> 与上方合并单包逐字节一致（SHA256 相同），HTTP Range 206 已实测通过；'
        '供 App 内下载器按需拉取，默认安装远程流量 0 B。免费通道不作唯一源，不可用时自动回落。'
        if l1_online else '免费单包镜像待发布；当前按 L1b / L2 顺序回落。'
    )
    html = (TEMPLATE
            .replace('__ART_VER__', art_ver)
            .replace('__TABLE_CREDITS__', credits)
            .replace('__TABLE_LICENSE__', licenses)
            .replace('__APK_FILE__', rel['file'])
            .replace('__APK_BYTES__', format(size, ','))
            .replace('__APK_MB__', '%.2f' % (size / 1e6))
            .replace('__APK_SHA__', rel['sha256'])
            .replace('__APK_URL__', rel['url'])
            .replace('__RELEASE_URL__', rel['release_url'])
            .replace('__M20C_SHA__', m20c_sha)
            .replace('__M20C_SHA_SHORT__', m20c_sha[:16] + '…' if len(m20c_sha) > 16 else m20c_sha)
            .replace('__M20C_BYTES__', format(merged['bytes'], ',') if 'bytes' in merged else '待实测')
            .replace('__M20C_ENTRIES__', format(m20c['verifiedZipEntries'], ',') if 'verifiedZipEntries' in m20c else '待实测')
            .replace('__M20C_CHUNKS__', str(m20c.get('chunkCount', '待实测')))
            .replace('__M20C_STD_BYTES__', format(m20c['standardTierBytes'], ',') if 'standardTierBytes' in m20c else '待实测')
            .replace('__M20C_HD_BYTES__', format(m20c['hdTierBytes'], ',') if 'hdTierBytes' in m20c else '待实测')
            .replace('__M20C_L1_STATE__', l1_state)
            .replace('__M20C_L1_URL__', l1_url)
            .replace('__M20C_L1_DESC__', l1_desc))
    # 2027-01-01 官网首页 UI 改版（三线并行下载 + 88 仓致谢 + 开源义务）：index.html 成为唯一真源。
    # 检测到改版标记时不再用旧模板覆盖 index.html / enter-v3.html，只在文件缺失时回填旧版兜底页。
    if 'id="trinity"' in (SITE / 'index.html').read_text(encoding='utf-8'):
        made = []
        for name in ('index.html', 'enter-v3.html'):
            if not (SITE / name).exists():
                (SITE / name).write_text(html, encoding='utf-8')
                made.append(name)
        print('kept redesigned index.html as source of truth', ('; backfilled ' + ', '.join(made)) if made else '')
        return
    (SITE / 'index.html').write_text(html, encoding='utf-8')
    # M18 同步入口（随 apk_release.json 自动更新下载区）
# 全新路径入口：绕过个别浏览器/代理对根路径的旧缓存（忽略 query 的中间层也能命中新页）；每次部署自动同步
    (SITE / 'enter-v3.html').write_text(html, encoding='utf-8')
    print('generated index.html + enter-v3.html', len(html), 'chars, APK', size, 'B, sha', rel['sha256'][:16])


if __name__ == '__main__':
    main()
