/* ============================================================================
 * 戈帷杀 · 大厅直通选项与扩展（M41）
 * ----------------------------------------------------------------------------
 * 上游「选项」系统栏只在进入对局后的 ui.create.game() 中创建；大厅（菜单的
 * 「开始」页，含第三方主题把它渲染成竖排模式卡时）没有入口，用户必须先选模式
 * 进入对局才能打开 选项 → 扩展 → 戈帷杀扩展中心。
 *
 * 本脚本为壳层增量，不改任何内核源文件：
 *   - 大厅/菜单可见时，在右上角注入「选项」悬浮入口（玄墨/朱砂/鎏金样式）；
 *   - 点开是统一的「选项」面板：游戏选项 / 扩展管理 / 武将 / 卡牌 / 其它
 *     直接切到原生菜单对应页签（兼容主题隐藏页签栏的情况）；
 *   - 「戈帷杀扩展中心」直接全屏打开 geweisha_settings.html，一键导入 /
 *     扩展市场 / 网盘连接器 / 联机 / 云存档 / 流畅化治理均可直达；
 *   - 对局中系统栏保持不变，不重复打扰。
 * ============================================================================ */
(function () {
  'use strict';
  if (window.__gwLobbyBooted) return;
  window.__gwLobbyBooted = true;

  var STYLE_ID = 'gw-lobby-style';
  var FAB_ID = 'gw-lobby-fab';
  var SHEET_ID = 'gw-lobby-sheet';
  var BACKDROP_ID = 'gw-lobby-backdrop';
  var CONSOLE_ID = 'gw-lobby-console';
  var TOAST_ID = 'gw-lobby-toast';

  var CSS = [
    ':host{all:initial}',
    '*,*::before,*::after{box-sizing:border-box}',
    '@font-face{font-family:"gw-lobby-calli";src:url("./font/shousha.woff2") format("woff2");font-display:swap}',
    '#' + FAB_ID + '{pointer-events:auto;position:fixed;top:calc(10px + env(safe-area-inset-top,0px));right:calc(12px + env(safe-area-inset-right,0px));',
    'z-index:2147482000;display:none;align-items:center;gap:7px;min-height:38px;padding:0 14px;border-radius:10px;',
    'background:linear-gradient(160deg,rgba(30,22,18,.94),rgba(14,11,10,.94));color:#f0d9a4;',
    'border:1px solid rgba(200,164,92,.6);box-shadow:0 10px 28px rgba(0,0,0,.55),inset 0 1px 0 rgba(255,226,185,.14);',
    'font-family:"gw-lobby-calli","Songti SC","STSong","Noto Serif CJK SC",serif;font-size:20px;line-height:1;',
    'letter-spacing:.12em;cursor:pointer;user-select:none;-webkit-user-select:none;-webkit-tap-highlight-color:transparent;touch-action:manipulation}',
    '#' + FAB_ID + '.show{display:inline-flex}',
    '#' + FAB_ID + ':active{transform:scale(.96)}',
    '#' + FAB_ID + ' svg{width:15px;height:15px;flex:none;opacity:.82}',
    '#' + FAB_ID + ' .g-dot{width:5px;height:5px;border-radius:50%;background:#6e9b8e;box-shadow:0 0 0 3px rgba(110,155,142,.16);flex:none}',
    '#' + BACKDROP_ID + '{pointer-events:auto;position:fixed;inset:0;z-index:2147482100;display:none;background:rgba(6,5,4,.62);',
    'backdrop-filter:blur(5px);-webkit-backdrop-filter:blur(5px)}',
    '#' + BACKDROP_ID + '.show{display:block}',
    '#' + SHEET_ID + '{pointer-events:auto;position:fixed;left:50%;top:50%;transform:translate(-50%,-50%) scale(.96);z-index:2147482200;',
    'display:none;width:min(520px,calc(100vw - 28px));max-height:calc(100vh - 24px);overflow:auto;box-sizing:border-box;',
    'padding:18px 18px 16px;border-radius:16px;color:#f2ebdf;',
    'background:radial-gradient(420px 220px at 92% -8%,rgba(140,42,34,.28),transparent 62%),linear-gradient(165deg,#1e1714 0%,#120e0c 62%,#0e0b0a 100%);',
    'border:1px solid rgba(200,164,92,.5);box-shadow:0 26px 80px rgba(0,0,0,.7),inset 0 0 0 4px rgba(10,8,7,.55),inset 0 0 0 5px rgba(200,164,92,.12);',
    'font-family:system-ui,-apple-system,"PingFang SC","Noto Sans SC","Microsoft YaHei",sans-serif;opacity:0;',
    'transition:opacity .16s ease,transform .16s ease}',
    '#' + SHEET_ID + '.show{display:block;opacity:1;transform:translate(-50%,-50%) scale(1)}',
    '#' + SHEET_ID + ' *{box-sizing:border-box}',
    '.gw-lb-head{display:flex;align-items:center;gap:11px;padding-bottom:12px;border-bottom:1px solid rgba(200,164,92,.16)}',
    '.gw-lb-seal{width:38px;height:38px;flex:none;border-radius:9px;display:grid;place-items:center;',
    'background:linear-gradient(145deg,#a83a30,#6d1c17);border:1px solid rgba(240,217,164,.55);color:#fff1dc;',
    'font:600 20px/1 "Songti SC","STSong",serif;box-shadow:0 8px 20px rgba(0,0,0,.45),inset 0 1px 0 rgba(255,225,190,.2)}',
    '.gw-lb-title{flex:1;min-width:0}',
    '.gw-lb-title h2{margin:0;font:600 21px/1.25 "Songti SC","STSong","Noto Serif CJK SC",serif;color:#f0d9a4;letter-spacing:.16em}',
    '.gw-lb-title p{margin:3px 0 0;font-size:11.5px;line-height:1.5;color:#a99c89;letter-spacing:.03em}',
    '.gw-lb-x{width:34px;height:34px;flex:none;border-radius:9px;border:1px solid rgba(200,164,92,.28);background:rgba(200,164,92,.06);',
    'color:#d8c7a9;font-size:15px;line-height:1;cursor:pointer;-webkit-tap-highlight-color:transparent}',
    '.gw-lb-x:hover{background:rgba(200,164,92,.15);color:#f0d9a4}',
    '.gw-lb-sect{margin:14px 0 8px;display:flex;align-items:center;gap:8px;font-size:11px;letter-spacing:.16em;color:#c8a45c;text-transform:uppercase}',
    '.gw-lb-sect::after{content:"";height:1px;flex:1;background:linear-gradient(90deg,rgba(200,164,92,.34),transparent)}',
    '.gw-lb-grid{display:grid;grid-template-columns:1fr 1fr;gap:8px}',
    '.gw-lb-item{display:flex;flex-direction:column;align-items:flex-start;gap:3px;padding:11px 12px;border-radius:11px;text-align:left;',
    'border:1px solid rgba(200,164,92,.2);background:linear-gradient(165deg,rgba(38,29,24,.82),rgba(20,16,14,.82));color:#f2ebdf;',
    'cursor:pointer;-webkit-tap-highlight-color:transparent;transition:border-color .15s,background .15s,transform .12s;font-family:inherit}',
    '.gw-lb-item:hover,.gw-lb-item:focus-visible{border-color:rgba(240,217,164,.62);background:rgba(200,164,92,.11);outline:none}',
    '.gw-lb-item:active{transform:scale(.985)}',
    '.gw-lb-item b{display:flex;align-items:center;gap:7px;font:500 15px/1.35 "Songti SC","STSong","Noto Serif CJK SC",serif;color:#f6e6c8;letter-spacing:.08em}',
    '.gw-lb-item b::before{content:"";width:5px;height:5px;border-radius:50%;background:#6e9b8e;flex:none}',
    '.gw-lb-item span{font-size:11px;line-height:1.45;color:#a99c89;letter-spacing:.02em}',
    '.gw-lb-main{width:100%;margin-top:10px;display:flex;align-items:center;gap:12px;padding:13px 14px;border-radius:12px;text-align:left;',
    'border:1px solid rgba(200,164,92,.55);background:linear-gradient(135deg,rgba(140,42,34,.42),rgba(34,18,15,.9));',
    'box-shadow:0 12px 28px rgba(0,0,0,.34),inset 0 1px 0 rgba(255,225,190,.1);cursor:pointer;-webkit-tap-highlight-color:transparent;',
    'color:#fff6e6;font-family:inherit;transition:border-color .15s,transform .12s}',
    '.gw-lb-main:hover{border-color:#f0d9a4;transform:translateY(-1px)}',
    '.gw-lb-main:active{transform:scale(.99)}',
    '.gw-lb-main-ico{width:38px;height:38px;flex:none;border-radius:10px;display:grid;place-items:center;',
    'background:linear-gradient(145deg,#c8a45c,#8d7340);color:#1a120e;font:700 20px/1 "Songti SC","STSong",serif}',
    '.gw-lb-main-txt{flex:1;min-width:0;display:flex;flex-direction:column;gap:3px}',
    '.gw-lb-main-txt b{font:600 16.5px/1.3 "Songti SC","STSong","Noto Serif CJK SC",serif;color:#fbeacb;letter-spacing:.07em}',
    '.gw-lb-main-txt em{font-style:normal;font-size:11px;line-height:1.5;color:#cbb395;letter-spacing:.02em}',
    '.gw-lb-arrow{flex:none;font:400 24px/1 serif;color:#f0d9a4;opacity:.85}',
    '.gw-lb-hint{margin:12px 0 0;font-size:11px;line-height:1.65;color:#8f8473}',
    '#' + CONSOLE_ID + '{pointer-events:auto;position:fixed;inset:0;z-index:2147482400;display:none;background:#0e0b0a}',
    '#' + CONSOLE_ID + '.show{display:flex;flex-direction:column}',
    '.gw-lb-console-bar{flex:none;display:flex;align-items:center;justify-content:space-between;gap:10px;height:46px;padding:0 10px;',
    'background:linear-gradient(180deg,#1b1411,#120e0c);border-bottom:1px solid rgba(200,164,92,.34);',
    'font-family:system-ui,-apple-system,"PingFang SC",sans-serif;position:relative;z-index:2}',
    '.gw-lb-console-bar button{height:32px;padding:0 12px;border-radius:8px;border:1px solid rgba(200,164,92,.34);',
    'background:rgba(200,164,92,.07);color:#f0d9a4;font-size:12.5px;letter-spacing:.04em;cursor:pointer;-webkit-tap-highlight-color:transparent}',
    '.gw-lb-console-bar button:hover{background:rgba(200,164,92,.16);border-color:#f0d9a4}',
    '.gw-lb-console-title{font:500 14px/1 "Songti SC","STSong","Noto Serif CJK SC",serif;color:#e7cf9f;letter-spacing:.12em;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}',
    '#' + CONSOLE_ID + ' iframe{flex:1;display:block;width:100%;min-height:0;border:0;background:#100c0a}',
    '#' + TOAST_ID + '{pointer-events:none;position:fixed;left:50%;bottom:calc(26px + env(safe-area-inset-bottom,0px));transform:translate(-50%,12px);z-index:2147482500;',
    'opacity:0;pointer-events:none;padding:9px 16px;border-radius:999px;font-size:12.5px;color:#e9f5f0;',
    'background:rgba(20,32,29,.94);border:1px solid rgba(110,155,142,.5);box-shadow:0 12px 34px rgba(0,0,0,.5);',
    'font-family:system-ui,-apple-system,"PingFang SC",sans-serif;transition:opacity .18s,transform .18s;max-width:86vw;text-align:center}',
    '#' + TOAST_ID + '.show{opacity:1;transform:translate(-50%,0)}',
    '@media(max-width:560px){#' + SHEET_ID + '{padding:15px 14px 13px}.gw-lb-item{padding:10px}.gw-lb-title h2{font-size:19px}}',
    '@media(max-height:520px){#' + SHEET_ID + '{padding:12px 14px 11px}.gw-lb-head{padding-bottom:8px}.gw-lb-seal{width:34px;height:34px;font-size:18px}.gw-lb-title h2{font-size:18px}.gw-lb-title p{margin-top:1px;font-size:10.5px}.gw-lb-sect{margin:9px 0 6px}.gw-lb-grid{gap:6px}.gw-lb-item{padding:8px 10px;gap:2px}.gw-lb-item b{font-size:14px}.gw-lb-item span{font-size:10px;line-height:1.35}.gw-lb-main{margin-top:7px;padding:9px 11px;gap:10px}.gw-lb-main-ico{width:32px;height:32px;font-size:17px}.gw-lb-main-txt b{font-size:15px}.gw-lb-main-txt em{font-size:10px;line-height:1.4}.gw-lb-hint{margin-top:7px;font-size:10px;line-height:1.5}}',
    '@media(prefers-reduced-motion:reduce){#' + SHEET_ID + '{transition:none}#' + FAB_ID + ',.gw-lb-main,.gw-lb-item{transition:none}}'
  ].join('');

  var fab = null, sheet = null, backdrop = null, consoleEl = null, toastEl = null, toastTimer = null;
  var sheetOpen = false, consoleOpen = false;
  var host = null, shadow = null;

  /* 游戏内核样式会把普通 div 设为绝对定位，必须用 Shadow DOM 彻底隔离 */
  function ensureRoot() {
    if (shadow) return shadow;
    host = document.createElement('div');
    host.id = 'gw-lobby-root';
    host.style.cssText = 'all:initial !important;position:fixed !important;left:0 !important;top:0 !important;width:0 !important;height:0 !important;pointer-events:none !important;z-index:2147482000 !important;';
    shadow = host.attachShadow ? host.attachShadow({ mode: 'open' }) : host;
    var style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent = CSS;
    shadow.appendChild(style);
    document.documentElement.appendChild(host);
    return shadow;
  }

  function ensureToast() {
    if (!toastEl) {
      ensureRoot();
      toastEl = document.createElement('div');
      toastEl.id = TOAST_ID;
      toastEl.setAttribute('role', 'status');
      shadow.appendChild(toastEl);
    }
    return toastEl;
  }
  function toast(msg) {
    ensureToast();
    toastEl.textContent = msg;
    toastEl.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { toastEl.classList.remove('show'); }, 2000);
  }

  function menuEl() {
    return document.querySelector('.menu-container');
  }
  function menuVisible() {
    var mc = menuEl();
    if (!mc) return false;
    if (mc.classList.contains('hidden')) return false;
    try {
      var cs = getComputedStyle(mc);
      if (cs.display === 'none' || cs.visibility === 'hidden' || cs.opacity === '0') return false;
    } catch (e) {}
    var r = mc.getBoundingClientRect();
    return r.width > 20 && r.height > 20;
  }

  function ensureFab() {
    if (fab) return fab;
    ensureRoot();
    fab = document.createElement('button');
    fab.id = FAB_ID;
    fab.type = 'button';
    fab.setAttribute('aria-label', '选项与扩展');
    fab.innerHTML = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3.2"/><path d="M19.4 15a1.7 1.7 0 0 0 .34 1.87l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.7 1.7 0 0 0-1.87-.34 1.7 1.7 0 0 0-1.03 1.56V21a2 2 0 1 1-4 0v-.09a1.7 1.7 0 0 0-1.1-1.56 1.7 1.7 0 0 0-1.87.34l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06A1.7 1.7 0 0 0 4.6 15a1.7 1.7 0 0 0-1.56-1.03H3a2 2 0 1 1 0-4h.09A1.7 1.7 0 0 0 4.65 8.9a1.7 1.7 0 0 0-.34-1.87l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.7 1.7 0 0 0 1.87.34h.08A1.7 1.7 0 0 0 10.12 3V3a2 2 0 1 1 4 0v.09a1.7 1.7 0 0 0 1.03 1.56 1.7 1.7 0 0 0 1.87-.34l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.7 1.7 0 0 0-.34 1.87v.08c.14.5.55.88 1.05 1.03H21a2 2 0 1 1 0 4h-.09a1.7 1.7 0 0 0-1.51 1.03z"/></svg><span>选项</span><i class="g-dot"></i>';
    fab.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      openSheet();
    });
    shadow.appendChild(fab);
    return fab;
  }

  function ensureBackdrop() {
    if (backdrop) return backdrop;
    ensureRoot();
    backdrop = document.createElement('div');
    backdrop.id = BACKDROP_ID;
    backdrop.addEventListener('click', function () { closeSheet(); });
    shadow.appendChild(backdrop);
    return backdrop;
  }

  function closeBtn(html) {
    var b = document.createElement('button');
    b.type = 'button';
    b.className = 'gw-lb-x';
    b.setAttribute('aria-label', '关闭');
    b.innerHTML = html || '✕';
    return b;
  }

  function ensureSheet() {
    if (sheet) return sheet;
    ensureBackdrop();
    sheet = document.createElement('div');
    sheet.id = SHEET_ID;
    sheet.setAttribute('role', 'dialog');
    sheet.setAttribute('aria-modal', 'true');
    sheet.setAttribute('aria-label', '选项与扩展');

    var head = document.createElement('div');
    head.className = 'gw-lb-head';
    var seal = document.createElement('div');
    seal.className = 'gw-lb-seal';
    seal.textContent = '杀';
    var title = document.createElement('div');
    title.className = 'gw-lb-title';
    title.innerHTML = '<h2>选项</h2><p>无需进入对局 · 直接管理设置与扩展</p>';
    var x = closeBtn();
    x.addEventListener('click', closeSheet);
    head.appendChild(seal); head.appendChild(title); head.appendChild(x);
    sheet.appendChild(head);

    var sect1 = document.createElement('div');
    sect1.className = 'gw-lb-sect';
    sect1.textContent = '游戏菜单';
    sheet.appendChild(sect1);

    var grid = document.createElement('div');
    grid.className = 'gw-lb-grid';
    var items = [
      ['选项', '游戏选项', '常规 · 外观 · 布局 · 音乐'],
      ['扩展', '扩展管理', '原生扩展列表 · 启停'],
      ['武将', '武将', '可用武将 · 禁用名单'],
      ['卡牌', '卡牌', '牌堆与卡牌替换'],
      ['其它', '其它设置', '重置隐藏 · 关于与向导'],
      ['开始', '模式大厅', '返回模式选择']
    ];
    items.forEach(function (it) {
      var b = document.createElement('button');
      b.type = 'button';
      b.className = 'gw-lb-item';
      b.setAttribute('data-gw-tab', it[0]);
      b.innerHTML = '<b>' + it[1] + '</b><span>' + it[2] + '</span>';
      b.addEventListener('click', function (e) {
        e.preventDefault();
        gotoNativeTab(it[0]);
      });
      grid.appendChild(b);
    });
    sheet.appendChild(grid);

    var main = document.createElement('button');
    main.type = 'button';
    main.className = 'gw-lb-main';
    main.setAttribute('data-gw-console', 'hub');
    main.innerHTML = '<span class="gw-lb-main-ico">戈</span><span class="gw-lb-main-txt"><b>戈帷杀扩展中心</b><em>一键导入 · 扩展市场 · 网盘连接器 · 联机 · 云存档 · 流畅化治理</em></span><span class="gw-lb-arrow">›</span>';
    main.addEventListener('click', function (e) {
      e.preventDefault();
      openConsole('hub');
    });
    sheet.appendChild(main);

    var hint = document.createElement('p');
    hint.className = 'gw-lb-hint';
    hint.textContent = '扩展与导入无需先进入对局；导入完成后按扩展提示重启，或返回大厅在「扩展管理」中启用。';
    sheet.appendChild(hint);

    sheet.addEventListener('click', function (e) { e.stopPropagation(); });
    shadow.appendChild(sheet);
    return sheet;
  }

  function openSheet() {
    if (consoleOpen) return;
    ensureSheet();
    sheetOpen = true;
    backdrop.classList.add('show');
    sheet.classList.add('show');
    if (fab) fab.blur();
  }
  function closeSheet() {
    sheetOpen = false;
    if (backdrop) backdrop.classList.remove('show');
    if (sheet) sheet.classList.remove('show');
  }

  function ensureConsole() {
    if (consoleEl) return consoleEl;
    ensureRoot();
    consoleEl = document.createElement('div');
    consoleEl.id = CONSOLE_ID;
    consoleEl.setAttribute('role', 'dialog');
    consoleEl.setAttribute('aria-label', '戈帷杀扩展中心');
    var bar = document.createElement('div');
    bar.className = 'gw-lb-console-bar';
    var back = document.createElement('button');
    back.type = 'button';
    back.id = 'gw-lobby-console-back';
    back.textContent = '‹ 返回大厅';
    back.addEventListener('click', closeConsole);
    var title = document.createElement('div');
    title.className = 'gw-lb-console-title';
    title.textContent = '戈帷杀 · 扩展中心';
    var x = document.createElement('button');
    x.type = 'button';
    x.id = 'gw-lobby-console-close';
    x.textContent = '关闭 ✕';
    x.addEventListener('click', closeConsole);
    bar.appendChild(back); bar.appendChild(title); bar.appendChild(x);
    var frame = document.createElement('iframe');
    frame.id = 'gw-lobby-console-frame';
    frame.title = '戈帷杀扩展中心';
    frame.setAttribute('allow', 'clipboard-write');
    consoleEl.appendChild(bar);
    consoleEl.appendChild(frame);
    shadow.appendChild(consoleEl);
    return consoleEl;
  }

  function openConsole(page) {
    closeSheet();
    ensureConsole();
    consoleOpen = true;
    if (fab) fab.classList.remove('show');
    var frame = consoleEl.querySelector('iframe');
    var want = page || 'hub';
    frame.onload = function () {
      try {
        var doc = frame.contentDocument || frame.contentWindow.document;
        var nav = doc.querySelector('.nav-item[data-go="' + want + '"]');
        if (nav) nav.click();
      } catch (e) {}
    };
    frame.src = './geweisha_settings.html?from=lobby&page=' + encodeURIComponent(want) + '&t=' + Date.now();
    consoleEl.classList.add('show');
  }

  function closeConsole() {
    consoleOpen = false;
    if (consoleEl) {
      consoleEl.classList.remove('show');
      var frame = consoleEl.querySelector('iframe');
      if (frame) frame.src = 'about:blank';
    }
    refreshFab();
  }

  function findNativeTab(name) {
    var tabs = document.querySelectorAll('.menu-tab > div');
    for (var i = 0; i < tabs.length; i++) {
      if ((tabs[i].textContent || '').trim() === name) return tabs[i];
    }
    return null;
  }

  function openNativeMenu() {
    var mc = menuEl();
    if (mc && !mc.classList.contains('hidden')) return true;
    /* 菜单隐藏时尝试点对局左上角的原生「选项」按钮打开菜单 */
    var sys = document.querySelectorAll('#system1 > div, #system2 > div, #system > div');
    for (var i = 0; i < sys.length; i++) {
      var t = (sys[i].textContent || '').trim();
      if (t === '选项') {
        try { sys[i].click(); } catch (e) {}
        return true;
      }
    }
    return false;
  }

  function gotoNativeTab(name) {
    closeSheet();
    openNativeMenu();
    setTimeout(function () {
      var tab = findNativeTab(name);
      if (tab) {
        try { tab.click(); } catch (e) {}
        toast('已切换到「' + name + '」');
        return;
      }
      if (name === '扩展' || name === '选项') {
        openConsole(name === '扩展' ? 'hub' : 'perf');
        return;
      }
      toast('当前大厅主题未提供「' + name + '」面板，可从戈帷杀扩展中心进入');
    }, 90);
  }

  function creditsVisible() {
    var m = document.getElementById('gw-credits-mask');
    return !!(m && m.offsetParent !== null);
  }

  function refreshFab() {
    if (!document.body) return;
    var show = menuVisible() && !consoleOpen && !creditsVisible();
    if (show) {
      ensureFab();
      fab.classList.add('show');
    } else if (fab) {
      fab.classList.remove('show');
    }
  }

  function onKey(e) {
    if (e.key !== 'Escape' && e.key !== 'Esc') return;
    if (sheetOpen) {
      e.preventDefault(); e.stopPropagation();
      closeSheet();
    } else if (consoleOpen) {
      e.preventDefault(); e.stopPropagation();
      closeConsole();
    }
  }

  function boot() {
    if (!document.body) { setTimeout(boot, 40); return; }
    ensureRoot();
    ensureToast();
    window.addEventListener('keydown', onKey, true);
    document.addEventListener('keydown', onKey, true);
    refreshFab();
    setInterval(refreshFab, 320);
    /* 菜单显隐切换时立即刷新，不依赖固定轮询间隔 */
    try {
      var mo = new MutationObserver(function () {
        if (fab) refreshFab();
      });
      mo.observe(document.body, { childList: true, subtree: false, attributes: true, attributeFilter: ['class', 'style'] });
    } catch (e) {}
    document.addEventListener('visibilitychange', refreshFab);
  }

  window.__gwLobby = {
    openSheet: openSheet,
    closeSheet: closeSheet,
    openConsole: openConsole,
    closeConsole: closeConsole,
    gotoNativeTab: gotoNativeTab,
    visible: function () { return !!(fab && fab.classList.contains('show')); },
    menuVisible: menuVisible
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot);
  } else {
    boot();
  }
})();
