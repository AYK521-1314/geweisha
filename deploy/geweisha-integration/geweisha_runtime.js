/* ============================================================================
 * 戈帷杀 · M37 壳层运行时（清单挂载 / 激活档位 / 将池虚拟化 / 版本闸门）
 * ----------------------------------------------------------------------------
 * 只新增壳层脚本，不修改 noname.js、内核规则引擎、对局界面或对局内任何样式。
 *   - 全量资源库位于应用私有 Documents/geweisha_pool/extension/<名>/；
 *   - 内核可见的 extension/ 通过 extension/.index.json + activation.json
 *     清单挂载暴露（读路由改向全量库），切换档位只改 activation.json，不搬文件；
 *   - 将池仅在非对局界面做可视区头像懒挂载与离屏位图回收；
 *   - 启动时校验内核版本 v1.11.7，失配自动关闭覆盖注入并回退原版行为。
 * ============================================================================ */
(function () {
  'use strict';
  var KERNEL = '1.11.7';
  var POOL = 'geweisha_pool/extension';
  var ACT = 'extension/activation.json';
  var IDX = 'extension/.index.json';
  var INFO = 'extension/assetInfo.json';
  var INTERNAL = {
    'extension/.index.json': 1, 'extension/activation.json': 1,
    'extension/.import_checkpoint.json': 1, 'extension/.governance.log': 1,
    'extension/assetInfo.json': 1
  };
  var st = {
    activation: null, index: null, assetInfo: null, nativeBase: '',
    kernelOk: true, disabled: false, virtual: null, cache: { hits: 0, misses: 0, evictions: 0 },
    bootStart: Date.now(), indexMs: 0, activateMs: 0
  };
  window.__gwPerf = {
    kernel: KERNEL, kernelOk: true, overlayActive: true,
    bootStart: st.bootStart, indexMs: 0, activateMs: 0,
    cacheHits: 0, cacheMisses: 0, cacheEvictions: 0,
    tier: 'original', activeExts: 0, virtualizedNodes: 0
  };

  function norm(p) {
    return String(p || '').replace(/\\/g, '/').split('/')
      .filter(function (s) { return s && s !== '.' && s !== '..'; }).join('/');
  }
  function cap() {
    try { return window.Capacitor && window.Capacitor.Plugins; } catch (e) { return null; }
  }
  function b64enc(u8) {
    var out = '', CH = 0x8000;
    for (var i = 0; i < u8.length; i += CH) {
      out += String.fromCharCode.apply(null, u8.subarray(i, Math.min(u8.length, i + CH)));
    }
    return btoa(out);
  }
  function b64dec(s) {
    var bin = atob(String(s).replace(/^data:[^,]*,/, '').replace(/\s+/g, ''));
    var u8 = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) u8[i] = bin.charCodeAt(i);
    return u8;
  }
  function bytesOf(x) {
    if (x == null) return new Uint8Array(0);
    if (x instanceof Uint8Array) return x;
    if (x instanceof ArrayBuffer) return new Uint8Array(x);
    if (ArrayBuffer.isView(x)) return new Uint8Array(x.buffer, x.byteOffset, x.byteLength);
    return b64dec(x);
  }
  async function docRead(path) {
    var c = cap();
    if (!c || !c.Filesystem) return null;
    try {
      var r = await c.Filesystem.readFile({ path: norm(path), directory: 'DOCUMENTS' });
      return r && r.data != null ? r.data : null;
    } catch (e) { return null; }
  }
  async function docStat(path) {
    var c = cap();
    if (!c || !c.Filesystem) return null;
    try { return await c.Filesystem.stat({ path: norm(path), directory: 'DOCUMENTS' }); }
    catch (e) { return null; }
  }
  async function docReaddir(path) {
    var c = cap();
    if (!c || !c.Filesystem) return [];
    try {
      var r = await c.Filesystem.readdir({ path: norm(path), directory: 'DOCUMENTS' });
      return (r && (r.files || r.folders)) || [];
    } catch (e) { return []; }
  }
  function decodeText(x) {
    if (typeof x !== 'string') return new TextDecoder().decode(bytesOf(x));
    if (/^[A-Za-z0-9+/]+={0,2}$/.test(x) && x.length >= 4 && x.length % 4 === 0) {
      try { return new TextDecoder().decode(b64dec(x)); } catch (e) {}
    }
    return x;
  }
  async function loadJson(path) {
    var txt = await docRead(path);
    if (txt == null) return null;
    try { return JSON.parse(decodeText(txt)); } catch (e) { return null; }
  }
  function detectKernel() {
    var found = '';
    try {
      if (window.lib && window.lib.config && window.lib.config.version) found = String(window.lib.config.version);
      if (window.noname_package && window.noname_package.version) found = String(window.noname_package.version);
      if (window.GeweishaBridge && typeof window.GeweishaBridge.extPerfStatus === 'function') {
        var o = JSON.parse(window.GeweishaBridge.extPerfStatus());
        if (o && o.kernel) found = String(o.kernel);
      }
    } catch (e) {}
    var ok = !found || found.indexOf(KERNEL) >= 0;
    st.kernelOk = ok;
    window.__gwPerf.kernelOk = ok;
    window.__gwPerf.overlayActive = ok && !st.disabled;
    return ok;
  }
  function activeNames() {
    if (!st.activation || !Array.isArray(st.activation.extWhitelist)) return [];
    return st.activation.extWhitelist;
  }
  function isActiveExt(nm) {
    return activeNames().indexOf(nm) >= 0;
  }
  function parseExt(p) {
    var m = /^extension\/([^\/]+)(?:\/(.*))?$/.exec(norm(p));
    if (!m) return null;
    return { name: m[1], rel: m[2] || '' };
  }
  function resolveCanonical(extName, rel) {
    var key = extName + '/' + rel;
    var table = st.assetInfo && st.assetInfo.dedupeTable;
    if (table && table[key]) {
      var target = parseExt(String(table[key]));
      if (target) return { name: target.name, rel: target.rel };
    }
    return { name: extName, rel: rel };
  }
  function realPoolPath(p) {
    var x = parseExt(p);
    if (!x) return null;
    var canon = resolveCanonical(x.name, x.rel);
    return POOL + '/' + canon.name + (canon.rel ? '/' + canon.rel : '');
  }
  function visible(p) {
    if (!st.kernelOk || st.disabled) return false;
    var x = parseExt(p);
    if (!x) return false;
    if (INTERNAL[p]) return false;
    if (!x.name || x.name.charAt(0) === '.' || x.name.indexOf('.bak_') === 0 || x.name.indexOf('.tmp_') === 0) return false;
    return isActiveExt(x.name);
  }

  /* ---------- 清单挂载：包裹 IosFileSystem，仅暴露激活项，读路由改向全量库 ---------- */
  function wrapFs(base) {
    var w = {
      BundledBaseUrl: '',
      statEntry: async function (o) {
        await st.ready;
        var p = norm(o && o.entryName);
        if (p.indexOf('extension/') === 0) {
          if (!visible(p)) return { type: 'none' };
          var s = await docStat(realPoolPath(p));
          return { type: s && s.type === 'directory' ? 'directory' : (s ? 'file' : 'none') };
        }
        return base.statEntry(o);
      },
      exists: async function (p0) {
        await st.ready;
        var p = norm(p0);
        if (p.indexOf('extension/') === 0) return visible(p) && !!(await docStat(realPoolPath(p)));
        return base.exists(p0);
      },
      getFileList: async function (o) {
        await st.ready;
        var p = norm(o && o.dir);
        if (p === 'extension' || p === 'extension/') {
          return { folders: activeNames().slice(), files: [] };
        }
        if (p.indexOf('extension/') === 0) {
          var x = parseExt(p);
          if (!x || !isActiveExt(x.name)) return { folders: [], files: [] };
          var es = await docReaddir(p === 'extension/' + x.name ? POOL + '/' + x.name : realPoolPath(p));
          var folders = [], files = [];
          es.forEach(function (e) {
            if (!e || !e.name || e.name.charAt(0) === '.') return;
            if (e.type === 'directory') folders.push(e.name); else files.push(e.name);
          });
          return { folders: folders, files: files };
        }
        return base.getFileList(o);
      },
      readFile: async function (o) {
        await st.ready;
        var p = norm(o && o.fileName);
        if (p.indexOf('extension/') === 0) {
          if (!visible(p)) throw new Error('扩展未激活：' + p);
          var d = await docRead(realPoolPath(p));
          if (d == null) return base.readFile(o);
          return { data: typeof d === 'string' ? d : b64enc(bytesOf(d)) };
        }
        return base.readFile(o);
      },
      readFileAsText: async function (o) {
        await st.ready;
        var p = norm(o && o.fileName);
        if (p.indexOf('extension/') === 0) {
          if (!visible(p)) throw new Error('扩展未激活：' + p);
          var d = await docRead(realPoolPath(p));
          if (d == null) return base.readFileAsText(o);
          return { data: decodeText(d) };
        }
        return base.readFileAsText(o);
      },
      writeFile: async function (o) {
        var p = norm(o && o.path);
        if (p.indexOf('extension/') === 0) return base.writeFile(o);
        return base.writeFile(o);
      },
      createDir: function (o) { return base.createDir(o); },
      removeFile: function (o) { return base.removeFile(o); },
      removeDir: function (o) { return base.removeDir(o); }
    };
    return w;
  }

  /* ---------- 将池虚拟化（只作用于将池/角色选择，不触碰对局界面） ---------- */
  function installVirtual() {
    if (st.virtual) return st.virtual;
    if (!st.kernelOk || st.disabled || !(st.activation && st.activation.virtualize)) return null;
    var seen = new WeakSet(), observer = null, io = null, count = 0;
    function scan() {
      if (!document.body) return;
      var nodes = document.querySelectorAll('.dialog, .menu, .menubg, [class*=character], [class*=pool]');
      for (var i = 0; i < nodes.length; i++) {
        var el = nodes[i];
        if (seen.has(el)) continue;
        /* 仅处理角色选择类容器，跳过对局 #arena / #window .player */
        var cls = String(el.className || '');
        if (!/character|pool|dialog/i.test(cls) || /arena|player|card|hp|hand/i.test(cls)) continue;
        seen.add(el);
        el.style.contentVisibility = 'auto';
        el.style.containIntrinsicSize = 'auto 68px';
        var bg = el.querySelectorAll('[style*=background-image], img');
        for (var j = 0; j < bg.length; j++) {
          var node = bg[j];
          if (seen.has(node)) continue;
          seen.add(node);
          count++;
          if (!io) {
            io = new IntersectionObserver(function (entries) {
              entries.forEach(function (en) {
                var t = en.target;
                if (en.isIntersecting) {
                  var orig = t.getAttribute('data-gw-bg');
                  if (orig) { t.style.backgroundImage = orig; t.removeAttribute('data-gw-bg'); }
                  if (t.tagName === 'IMG' && t.getAttribute('data-gw-src')) {
                    t.src = t.getAttribute('data-gw-src'); t.removeAttribute('data-gw-src');
                  }
                } else {
                  if (t.style && t.style.backgroundImage && t.style.backgroundImage !== 'none') {
                    t.setAttribute('data-gw-bg', t.style.backgroundImage);
                    t.style.backgroundImage = 'none'; /* 离屏释放位图内存 */
                  }
                  if (t.tagName === 'IMG' && t.src) {
                    t.setAttribute('data-gw-src', t.src); t.removeAttribute('src');
                  }
                }
              });
            }, { rootMargin: '160px' });
          }
          io.observe(node);
        }
      }
      window.__gwPerf.virtualizedNodes = count;
    }
    observer = new MutationObserver(function () {
      if (window.__gwVirtualPending) return;
      window.__gwVirtualPending = true;
      setTimeout(function () { window.__gwVirtualPending = false; scan(); }, 80);
    });
    if (document.body) observer.observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['style', 'class'] });
    scan();
    st.virtual = { scan: scan, stop: function () { observer.disconnect(); if (io) io.disconnect(); st.virtual = null; } };
    return st.virtual;
  }
  function syncVirtual() {
    if (st.kernelOk && st.activation && st.activation.virtualize) installVirtual();
    else if (st.virtual) { st.virtual.stop(); window.__gwPerf.virtualizedNodes = 0; }
  }

  /* ---------- Service Worker 激活态同步 ---------- */
  async function syncSW() {
    var msg = {
      type: 'gw-activate', activation: st.activation, nativeBase: st.nativeBase,
      kernelOk: st.kernelOk, disabled: st.disabled, indexNames: activeNames()
    };
    try {
      if (navigator.serviceWorker) {
        var reg = await navigator.serviceWorker.getRegistration();
        var target = (navigator.serviceWorker.controller || (reg && reg.active));
        if (target) target.postMessage(msg);
      }
    } catch (e) {}
  }

  async function waitCap() {
    for (var i = 0; i < 40; i++) {
      var c = cap();
      if (c && c.Filesystem) return c;
      await new Promise(function (r) { setTimeout(r, 100); });
    }
    return cap();
  }
  async function loadManifests() {
    await waitCap();
    var t0 = Date.now();
    st.activation = await loadJson(ACT);
    st.index = await loadJson(IDX);
    st.assetInfo = await loadJson(INFO);
    st.indexMs = Date.now() - t0;
    window.__gwPerf.indexMs = st.indexMs;
    window.__gwPerf.tier = st.activation ? st.activation.tier : 'original';
    window.__gwPerf.activeExts = activeNames().length;
    var c = cap();
    if (c && c.Filesystem && typeof c.Filesystem.getUri === 'function') {
      try {
        var u = await c.Filesystem.getUri({ path: '', directory: 'DOCUMENTS' });
        st.nativeBase = String(u && u.uri || '').replace(/^file:\/\//, '').replace(/\/+$/, '');
      } catch (e) {}
    }
    if (!st.nativeBase) st.nativeBase = '/data/user/0/com.geweisha.game/files/Documents';
    detectKernel();
    if (st.activation) {
      var t1 = Date.now();
      await syncSW();
      syncVirtual();
      st.activateMs = Date.now() - t1;
      window.__gwPerf.activateMs = st.activateMs;
    }
    return st;
  }

  function applyActivation(act, idx) {
    var t0 = Date.now();
    st.activation = act || st.activation;
    if (idx) st.index = idx;
    st.assetInfo = null;
    loadJson(INFO).then(function (info) { st.assetInfo = info; });
    st.activateMs = Date.now() - t0;
    window.__gwPerf.tier = st.activation ? st.activation.tier : 'original';
    window.__gwPerf.activeExts = activeNames().length;
    window.__gwPerf.activateMs = st.activateMs;
    detectKernel();
    syncSW();
    syncVirtual();
    window.dispatchEvent(new CustomEvent('gw-activate', { detail: { activation: st.activation } }));
  }
  async function clearCache() {
    try {
      if (navigator.serviceWorker) {
        var reg = await navigator.serviceWorker.getRegistration();
        var target = navigator.serviceWorker.controller || (reg && reg.active);
        if (target) target.postMessage({ type: 'gw-clear-cache' });
      }
    } catch (e) {}
    if (window.caches && caches.delete) await caches.delete('gw-assets-v1');
    st.cache = { hits: 0, misses: 0, evictions: 0 };
  }

  /* ---------- SW 注册改道：加载叠加 worker（内部原样 import 上游 service-worker.js） ---------- */
  if (typeof navigator !== 'undefined' && navigator.serviceWorker && navigator.serviceWorker.register) {
    var origRegister = navigator.serviceWorker.register.bind(navigator.serviceWorker);
    navigator.serviceWorker.register = function (url, opts) {
      var s = String(url || '');
      var o = Object.assign({}, opts || {});
      if (/service-worker\.js(?:[?#].*)?$/.test(s)) {
        if (/\/geweisha_sw\.js$/.test(s)) return origRegister(s, o);
        s = s.replace(/service-worker\.js(?=[?#]|$)/, 'geweisha_sw.js');
        o.type = 'module';
      }
      return origRegister(s, o);
    };
    navigator.serviceWorker.addEventListener('message', function (ev) {
      var d = ev && ev.data;
      if (!d || d.type !== 'gw-cache') return;
      st.cache = { hits: d.hits || 0, misses: d.misses || 0, evictions: d.evictions || 0 };
      window.__gwPerf.cacheHits = st.cache.hits;
      window.__gwPerf.cacheMisses = st.cache.misses;
      window.__gwPerf.cacheEvictions = st.cache.evictions;
      if (window.Geweisha) {
        try { window.Geweisha.onExt({ type: 'perfCache', data: st.cache }); } catch (e) {}
      }
    });
  }

  window.GeweishaRuntime = {
    kernel: KERNEL, wrapFs: wrapFs, loadManifests: loadManifests,
    applyActivation: applyActivation, clearCache: clearCache,
    visible: visible, realPoolPath: realPoolPath, activeNames: activeNames,
    state: st, detectKernel: detectKernel
  };
  /* 尽早读取清单；上游 preload.js 初始化文件系统前会调用 wrapFs */
  st.ready = loadManifests().catch(function () {
    /* Capacitor 插件尚未注册时，等待一次宿主就绪后再读 */
    return new Promise(function (r) { setTimeout(r, 300); }).then(loadManifests).catch(function () {});
  });
})();
