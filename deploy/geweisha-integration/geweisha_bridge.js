/* ============================================================================
 * 戈帷杀 · JS 能力桥（一体包版 M39）
 * ----------------------------------------------------------------------------
 * 背景：M38 一体包基于上游 libnoname/noname v1.11.7 的 Capacitor Android 壳，
 * dex 中不存在旧薄壳的 GeweishaBridge 原生类，扩展中心因此只能显示
 * 「浏览器预览模式（无原生桥）」，所有按钮无响应。
 *
 * 本文件在「无原生桥 + 宿主具备 Capacitor 官方插件」时，提供与
 * window.GeweishaBridge 完全一致的 API：
 *   - 文件读写：Capacitor Filesystem 插件（Directory.DOCUMENTS = 应用私有目录，
 *     与 M38 启动补丁的 IosFileSystem 同一目录，零 SAF 授权弹窗）；
 *   - 网络请求：Capacitor Http 内核插件（原生 HTTP，无 CORS 限制，支持自定义 UA）；
 *   - 选取文件：系统文件选择器（<input type=file>，走 WebChromeClient 原生回调）；
 *   - ZIP / ZIP64 / 懒人包 APK（双层内嵌 zip，支持 STORE 零拷贝）解包：
 *     JS 侧只按需读切片，不整体载入内存；DEFLATE 用原生 DecompressionStream，
 *     不可用时回退内置 puff 纯 JS 解压；
 *   - 扩展启停 / 删除 / 重载：调用同源父窗口的引擎对象 lib.config.extensions /
 *     game.saveConfig / game.removeExtension / game.reload（同一套引擎配置存储）。
 *
 * 旧薄壳（自带原生 GeweishaBridge）直接 return，不受影响。
 * 仅使用公开 API 与用户授权，不含任何逆向 / Cookie / 破解逻辑。
 * ============================================================================ */
(function () {
  'use strict';
  if (window.GeweishaBridge) return; // 旧薄壳原生桥优先

  var P = window;
  try { if (window.parent && window.parent !== window) P = window.parent; } catch (e) { P = window; }

  function capPlugins() {
    try { if (P && P.Capacitor && P.Capacitor.Plugins) return P.Capacitor.Plugins; } catch (e) {}
    try { if (window.Capacitor && window.Capacitor.Plugins) return window.Capacitor.Plugins; } catch (e) {}
    return null;
  }
  var CAP = capPlugins();
  if (!CAP || !CAP.Filesystem) return; // 非应用宿主（桌面浏览器调试）：保持「无原生桥」提示

  var DIRECTORY = 'DOCUMENTS';
  var MANIFEST_URL = 'https://af87faa5b813cc9b7.app.workbuddy.host/market_manifest.json?sharecode=ZHPO33QJMH';
  var MANIFEST_FALLBACK = 'https://raw.githubusercontent.com/AYK521-1314/geweisha/main/m15_site/market_manifest.json';
  var CLOUDBASE_API = 'https://relative-catshark-d8d9pidcf8c875.api.tcloudbasegateway.com';
  var DEFAULT_WS = 'wss://noname-server-377465-6-1564448086.sh.run.tcloudbase.com/';
  var LS_SERVER = 'geweisha_online_server';
  var LS_M30 = 'geweisha_m30_creds';

  /* ======================= 基础工具 ======================= */
  function emit(type, data, message) {
    var ev = { type: type };
    if (typeof data !== 'undefined') ev.data = data;
    if (typeof message !== 'undefined') ev.message = message;
    try {
      if (window.Geweisha && typeof window.Geweisha.onExt === 'function') window.Geweisha.onExt(ev);
    } catch (e) { /* 忽略渲染侧异常，避免阻断导入 */ }
  }
  function fail(msg) { emit('error', null, String(msg && msg.message ? msg.message : msg)); }

  function b64enc(u8) {
    var CH = 0x8000, out = '';
    for (var i = 0; i < u8.length; i += CH) {
      out += String.fromCharCode.apply(null, u8.subarray(i, Math.min(u8.length, i + CH)));
    }
    return btoa(out);
  }
  function b64dec(str) {
    var bin = atob(String(str).replace(/\s+/g, ''));
    var u8 = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) u8[i] = bin.charCodeAt(i);
    return u8;
  }
  function utf8enc(s) { return new TextEncoder().encode(s); }
  function utf8dec(u8) { return new TextDecoder('utf-8').decode(u8); }
  function toBytes(x) {
    if (x == null) return new Uint8Array(0);
    if (x instanceof Uint8Array) return x;
    if (x instanceof ArrayBuffer) return new Uint8Array(x);
    if (ArrayBuffer.isView(x)) return new Uint8Array(x.buffer, x.byteOffset, x.byteLength);
    if (typeof x === 'string') return b64dec(x);
    throw new Error('无法识别的二进制数据');
  }
  function fmtBytes(b) {
    b = Number(b) || 0;
    if (b >= 1073741824) return (b / 1073741824).toFixed(2) + ' GB';
    if (b >= 1048576) return (b / 1048576).toFixed(1) + ' MB';
    if (b >= 1024) return (b / 1024).toFixed(1) + ' KB';
    return b + ' B';
  }
  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }
  function errMsg(e) { return String(e && e.message ? e.message : e); }

  /* ======================= 网络（原生 CapacitorHttp 优先） ======================= */
  function httpNative() {
    try { if (CAP && CAP.CapacitorHttp && typeof CAP.CapacitorHttp.request === 'function') return CAP.CapacitorHttp; } catch (e) {}
    return null;
  }
  /* 原生 request：返回 {status, headers, data, url}；responseType 缺省 JSON */
  function nativeRequest(opts) {
    var h = httpNative();
    if (!h) return Promise.reject(new Error('宿主未提供 CapacitorHttp 插件'));
    return h.request(opts).then(function (res) {
      if (!res) throw new Error('原生 HTTP 无响应');
      var status = Number(res.status) || 0;
      return res;
    });
  }
  function parseData(res) {
    var d = res && res.data;
    if (typeof d === 'string') {
      try { return JSON.parse(d); } catch (e) { return d; }
    }
    return d;
  }
  /* 文本请求：先 fetch（站点支持 CORS 时可用且可流出进度），失败回退原生 HTTP */
  async function httpText(url, opts) {
    opts = opts || {};
    var method = (opts.method || 'GET').toUpperCase();
    var headers = opts.headers || {};
    var timeout = opts.timeout || 20000;
    if (!opts.nativeOnly) {
      try {
        var ctl = typeof AbortController === 'function' ? new AbortController() : null;
        var tmr = ctl ? setTimeout(function () { ctl.abort(); }, timeout) : null;
        var r = await fetch(url, { method: method, headers: headers, body: opts.body, signal: ctl ? ctl.signal : undefined });
        if (tmr) clearTimeout(tmr);
        if (r.ok) return await r.text();
        if (r.status >= 400 && r.status < 500) throw new Error('HTTP ' + r.status + '：' + (await r.text()).slice(0, 200));
      } catch (e) {
        if (String(e && e.message || '').indexOf('HTTP 4') === 0) throw e;
        /* 网络/CORS 失败 → 走原生 */
      }
    }
    var res = await nativeRequest({
      url: url, method: method, headers: headers,
      data: opts.body ? (typeof opts.body === 'string' ? safeJson(opts.body) : opts.body) : undefined,
      connectTimeout: timeout, readTimeout: opts.readTimeout || Math.max(timeout, 30000)
    });
    var status = Number(res.status) || 0;
    var text = typeof res.data === 'string' ? res.data : JSON.stringify(res.data == null ? '' : res.data);
    if (status < 200 || status >= 300) throw new Error('HTTP ' + status + '：' + String(text).slice(0, 220));
    return text;
  }
  function safeJson(s) {
    try { var o = JSON.parse(s); if (o && typeof o === 'object') return o; } catch (e) {}
    return s;
  }
  /* 二进制下载：原生 HTTP（无 CORS 限制）；fetch 可流式时优先并回报进度 */
  async function httpBytes(url, headers, onProgress) {
    var hdrs = headers || {};
    var total = 0, loaded = 0;
    try {
      var r = await fetch(url, { headers: hdrs });
      if (!r.ok) throw new Error('HTTP ' + r.status);
      total = Number(r.headers.get('content-length')) || 0;
      if (r.body && typeof r.body.getReader === 'function') {
        var reader = r.body.getReader(), chunks = [], got = 0;
        for (;;) {
          var step = await reader.read();
          if (step.done) break;
          if (step.value) { chunks.push(step.value); got += step.value.length; if (onProgress) onProgress(got, total); }
        }
        var out = new Uint8Array(got), off = 0;
        for (var i = 0; i < chunks.length; i++) { out.set(chunks[i], off); off += chunks[i].length; }
        return out;
      }
      var ab = await r.arrayBuffer();
      return new Uint8Array(ab);
    } catch (e) {
      /* 回退原生 HTTP（如 GitHub Release 资源不带 CORS 头） */
      if (onProgress) onProgress(0, 0);
      var tick = onProgress ? setInterval(function () { onProgress(loaded, total); }, 400) : null;
      try {
        var res = await nativeRequest({ url: url, method: 'GET', headers: hdrs, responseType: 'arraybuffer', connectTimeout: 20000, readTimeout: 600000 });
        var status = Number(res.status) || 0;
        if (status < 200 || status >= 300) throw new Error('HTTP ' + status);
        var bytes = toBytes(res.data);
        loaded = total = bytes.length;
        if (onProgress) onProgress(loaded, total);
        return bytes;
      } finally {
        if (tick) clearInterval(tick);
      }
    }
  }

  /* ======================= 文件系统（Capacitor Filesystem · Documents） ======================= */
  function fs() { return CAP.Filesystem; }
  function normPath(p) {
    return String(p || '').replace(/\\/g, '/').split('/').filter(function (s) { return s && s !== '.' && s !== '..'; }).join('/');
  }
  function normEntries(res) {
    var out = [];
    if (!res) return out;
    var folders = res.folders || [];
    var files = res.files || [];
    for (var i = 0; i < folders.length; i++) {
      var f = folders[i];
      out.push(typeof f === 'string' ? { name: f, type: 'directory', size: 0 } : { name: f.name, type: 'directory', size: 0 });
    }
    for (var j = 0; j < files.length; j++) {
      var x = files[j];
      if (typeof x === 'string') out.push({ name: x, type: 'file', size: null });
      else out.push({ name: x.name, type: x.type === 'directory' ? 'directory' : 'file', size: typeof x.size === 'number' ? x.size : null });
    }
    return out;
  }
  async function fsReaddir(path) {
    try {
      var r = await fs().readdir({ path: normPath(path), directory: DIRECTORY });
      return normEntries(r);
    } catch (e) {
      return [];
    }
  }
  async function fsStat(path) {
    try {
      var s = await fs().stat({ path: normPath(path), directory: DIRECTORY });
      return { type: s.type === 'directory' ? 'directory' : 'file', size: Number(s.size) || 0 };
    } catch (e) {
      return null;
    }
  }
  async function fsMkdir(path) {
    try { await fs().mkdir({ path: normPath(path), directory: DIRECTORY, recursive: true }); } catch (e) { /* 已存在 */ }
  }
  var WRITE_CHUNK = 3 * 1024 * 1024;
  async function fsWrite(path, bytes) {
    var p = normPath(path);
    var u8 = toBytes(bytes);
    if (u8.length <= WRITE_CHUNK) {
      await fs().writeFile({ path: p, directory: DIRECTORY, data: b64enc(u8), recursive: true });
      return;
    }
    await fs().writeFile({ path: p, directory: DIRECTORY, data: b64enc(u8.subarray(0, WRITE_CHUNK)), recursive: true });
    for (var off = WRITE_CHUNK; off < u8.length; off += WRITE_CHUNK) {
      var part = u8.subarray(off, Math.min(u8.length, off + WRITE_CHUNK));
      await fs().appendFile({ path: p, directory: DIRECTORY, data: b64enc(part) });
    }
  }
  async function fsRemove(path) {
    try { await fs().rmdir({ path: normPath(path), directory: DIRECTORY, recursive: true }); return true; } catch (e) { return false; }
  }
  async function dirAggregate(path) {
    /* 递归统计文件数与字节数，并确认根目录下存在 extension.js */
    var agg = { files: 0, bytes: 0, hasEntry: false };
    var queue = [{ rel: '', abs: path }];
    while (queue.length) {
      var cur = queue.shift();
      var entries = await fsReaddir(cur.abs);
      for (var i = 0; i < entries.length; i++) {
        var en = entries[i];
        if (en.name.charAt(0) === '.') continue;
        if (en.type === 'directory') {
          queue.push({ rel: cur.rel + en.name + '/', abs: cur.abs + '/' + en.name });
        } else {
          if (!cur.rel && en.name === 'extension.js') agg.hasEntry = true;
          agg.files++;
          var size = en.size;
          if (size == null) {
            var st = await fsStat(cur.abs + '/' + en.name);
            size = st ? st.size : 0;
          }
          agg.bytes += Number(size) || 0;
        }
      }
    }
    return agg;
  }

  /* ======================= ZIP / ZIP64 读取器 ======================= */
  var LBASE = [3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258];
  var LEXTRA = [0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0];
  var DBASE = [1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577];
  var DEXTRA = [0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13];
  var CLORDER = [16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15];

  /* 纯 JS 解压（puff 算法移植，仅在无 DecompressionStream 时兜底） */
  function inflateRawJS(src, usize) {
    var pos = 0, tag = 0, bitcount = 0;
    function bits(need) {
      var val = tag;
      while (bitcount < need) {
        if (pos >= src.length) throw new Error('解压失败：数据截断');
        val |= src[pos++] << bitcount;
        bitcount += 8;
      }
      tag = val >>> need;
      bitcount -= need;
      return val & ((1 << need) - 1);
    }
    function buildHuff(lengths, offset, n) {
      var count = new Uint16Array(16), offs = new Uint16Array(16), symbols = new Uint16Array(n);
      var i;
      for (i = 0; i < n; i++) count[lengths[offset + i]]++;
      count[0] = 0;
      for (i = 1; i < 16; i++) offs[i] = offs[i - 1] + count[i - 1];
      for (i = 0; i < n; i++) { var l = lengths[offset + i]; if (l) symbols[offs[l]++] = i; }
      return { count: count, symbols: symbols };
    }
    function decode(h) {
      var code = 0, first = 0, index = 0, len, count;
      for (len = 1; len <= 15; len++) {
        code |= bits(1);
        count = h.count[len];
        if (code - count < first) return h.symbols[index + (code - first)];
        index += count;
        first += count;
        first <<= 1;
        code <<= 1;
      }
      throw new Error('解压失败：霍夫曼编码损坏');
    }
    var out = new Uint8Array(usize > 0 ? usize : Math.max(1024, src.length * 3));
    var olen = 0;
    function grow(n) {
      if (olen + n > out.length) {
        var nb = new Uint8Array(Math.max(out.length * 2, olen + n));
        nb.set(out.subarray(0, olen));
        out = nb;
      }
    }
    function block(lencode, distcode) {
      for (;;) {
        var sym = decode(lencode);
        if (sym < 256) { grow(1); out[olen++] = sym; }
        else if (sym === 256) return;
        else {
          sym -= 257;
          if (sym >= 29) throw new Error('解压失败：无效长度码');
          var len = LBASE[sym] + bits(LEXTRA[sym]);
          var dsym = decode(distcode);
          if (dsym >= 30) throw new Error('解压失败：无效距离码');
          var dist = DBASE[dsym] + bits(DEXTRA[dsym]);
          if (dist > olen || dist <= 0) throw new Error('解压失败：距离越界');
          grow(len);
          for (var k = 0; k < len; k++) { out[olen] = out[olen - dist]; olen++; }
        }
      }
    }
    var fixedLit = null, fixedDist = null, last;
    do {
      last = bits(1);
      var type = bits(2);
      if (type === 0) {
        var drop = bitcount % 8;
        if (drop) { tag >>>= drop; bitcount -= drop; }
        var len0 = bits(16), nlen = bits(16);
        if (((~len0) & 0xffff) !== nlen) throw new Error('解压失败：存储块长度校验失败');
        grow(len0);
        for (var i = 0; i < len0; i++) out[olen++] = bits(8);
      } else if (type === 1) {
        if (!fixedLit) {
          var fl = new Uint8Array(288), j;
          for (j = 0; j < 144; j++) fl[j] = 8;
          for (; j < 256; j++) fl[j] = 9;
          for (; j < 280; j++) fl[j] = 7;
          for (; j < 288; j++) fl[j] = 8;
          var fd = new Uint8Array(30);
          for (j = 0; j < 30; j++) fd[j] = 5;
          fixedLit = buildHuff(fl, 0, 288);
          fixedDist = buildHuff(fd, 0, 30);
        }
        block(fixedLit, fixedDist);
      } else if (type === 2) {
        var hlit = bits(5) + 257, hdist = bits(5) + 1, hclen = bits(4) + 4;
        var order = new Uint8Array(19), k2;
        for (k2 = 0; k2 < hclen; k2++) order[CLORDER[k2]] = bits(3);
        var clCode = buildHuff(order, 0, 19);
        var total = hlit + hdist, lens = new Uint8Array(total), idx = 0;
        while (idx < total) {
          var s = decode(clCode);
          if (s < 16) lens[idx++] = s;
          else if (s === 16) {
            if (idx === 0) throw new Error('解压失败：长度表损坏');
            var prev = lens[idx - 1], rep = 3 + bits(2);
            while (rep-- && idx < total) lens[idx++] = prev;
          } else if (s === 17) {
            var rep2 = 3 + bits(3);
            while (rep2-- && idx < total) lens[idx++] = 0;
          } else {
            var rep3 = 11 + bits(7);
            while (rep3-- && idx < total) lens[idx++] = 0;
          }
        }
        block(buildHuff(lens, 0, hlit), buildHuff(lens, hlit, hdist));
      } else {
        throw new Error('解压失败：无效块类型');
      }
    } while (!last);
    return out.subarray(0, usize > 0 ? Math.min(olen, usize) : olen);
  }
  async function inflateRaw(data, usize) {
    if (typeof DecompressionStream === 'function') {
      try {
        var ds = new DecompressionStream('deflate-raw');
        var stream = new Blob([data]).stream().pipeThrough(ds);
        var buf = await new Response(stream).arrayBuffer();
        var out = new Uint8Array(buf);
        if (usize > 0 && out.length !== usize) { /* 以实际解压结果为准 */ }
        return out;
      } catch (e) { /* 回退纯 JS */ }
    }
    return inflateRawJS(data, usize);
  }

  function blobSource(blob) {
    return {
      size: blob.size,
      read: async function (off, len) {
        if (len <= 0) return new Uint8Array(0);
        return new Uint8Array(await blob.slice(off, off + len).arrayBuffer());
      }
    };
  }
  function memSource(u8) {
    return {
      size: u8.length,
      read: async function (off, len) {
        if (len <= 0) return new Uint8Array(0);
        return u8.subarray(off, Math.min(u8.length, off + len));
      }
    };
  }
  function subSource(src, base, len) {
    return {
      size: len,
      read: async function (off, l) { return src.read(base + off, l); }
    };
  }

  function dvOf(u8) { return new DataView(u8.buffer, u8.byteOffset, u8.byteLength); }

  async function parseZip(source) {
    var size = source.size;
    if (size < 22) throw new Error('文件过小，不是有效的 ZIP / APK');
    var tailLen = Math.min(size, 65557);
    var tailOff = size - tailLen;
    var tail = await source.read(tailOff, tailLen);
    var eocdPos = -1;
    for (var i = tail.length - 22; i >= 0; i--) {
      if (tail[i] === 0x50 && tail[i + 1] === 0x4b && tail[i + 2] === 0x05 && tail[i + 3] === 0x06) {
        var commentLen = (tail[i + 20] | (tail[i + 21] << 8));
        if (i + 22 + commentLen === tail.length) { eocdPos = i; break; }
      }
    }
    if (eocdPos < 0) throw new Error('未找到 ZIP 结束记录（不是有效的 ZIP / APK）');
    var dt = dvOf(tail);
    var entries = dt.getUint16(eocdPos + 10, true);
    var cdSize = dt.getUint32(eocdPos + 12, true);
    var cdOff = dt.getUint32(eocdPos + 16, true);
    if (entries === 0xffff || cdSize === 0xffffffff || cdOff === 0xffffffff) {
      /* ZIP64：定位 ZIP64 EOCD 定位器（EOCD 前 20 字节） */
      var locPos = eocdPos - 20;
      if (locPos >= 0 && dt.getUint32(locPos, true) === 0x07064b50) {
        var z64off = Number(dt.getBigUint64(locPos + 8, true));
        var z64 = await source.read(z64off, 56);
        var dz = dvOf(z64);
        if (dz.getUint32(0, true) !== 0x06064b50) throw new Error('ZIP64 结束记录损坏');
        entries = Number(dz.getBigUint64(32, true));
        cdSize = Number(dz.getBigUint64(40, true));
        cdOff = Number(dz.getBigUint64(48, true));
      } else {
        /* 分卷/异常 EOCD：尝试读全部中央目录 */
        if (cdOff === 0xffffffff || cdOff === 0xffffffffffff) throw new Error('ZIP64 定位器缺失');
      }
    }
    if (cdOff + cdSize > size) throw new Error('ZIP 中央目录越界');
    var cd = await source.read(cdOff, cdSize);
    var dvc = dvOf(cd);
    var list = [], byName = new Map(), pos = 0;
    var utf8 = new TextDecoder('utf-8');
    var gbk = null;
    try { gbk = new TextDecoder('gbk'); } catch (e) {}
    for (var n = 0; n < entries && pos + 46 <= cd.length; n++) {
      if (dvc.getUint32(pos, true) !== 0x02014b50) break;
      var flags = dvc.getUint16(pos + 8, true);
      var method = dvc.getUint16(pos + 10, true);
      var csize = dvc.getUint32(pos + 20, true);
      var usize = dvc.getUint32(pos + 24, true);
      var nameLen = dvc.getUint16(pos + 28, true);
      var extraLen = dvc.getUint16(pos + 30, true);
      var cmtLen = dvc.getUint16(pos + 32, true);
      var localOff = dvc.getUint32(pos + 42, true);
      var nameBytes = cd.subarray(pos + 46, pos + 46 + nameLen);
      var name;
      if (flags & 0x800) name = utf8.decode(nameBytes);
      else {
        name = utf8.decode(nameBytes);
        if (name.indexOf('\ufffd') >= 0 && gbk) name = gbk.decode(nameBytes);
      }
      /* ZIP64 扩展字段 */
      var ex = cd.subarray(pos + 46 + nameLen, pos + 46 + nameLen + extraLen);
      if (usize === 0xffffffff || csize === 0xffffffff || localOff === 0xffffffff) {
        var ep = 0;
        while (ep + 4 <= ex.length) {
          var eid = ex[ep] | (ex[ep + 1] << 8);
          var esz = ex[ep + 2] | (ex[ep + 3] << 8);
          if (eid === 0x0001) {
            var q = ep + 4, edv = dvOf(ex);
            if (usize === 0xffffffff && q + 8 <= ex.length) { usize = Number(edv.getBigUint64(q, true)); q += 8; }
            if (csize === 0xffffffff && q + 8 <= ex.length) { csize = Number(edv.getBigUint64(q, true)); q += 8; }
            if (localOff === 0xffffffff && q + 8 <= ex.length) { localOff = Number(edv.getBigUint64(q, true)); q += 8; }
            break;
          }
          ep += 4 + esz;
        }
      }
      var entry = { name: name, method: method, csize: csize, usize: usize, localOff: localOff, flags: flags, isDir: /\/$/.test(name) };
      list.push(entry);
      if (!byName.has(name)) byName.set(name, entry);
      pos += 46 + nameLen + extraLen + cmtLen;
    }
    var zip = {
      source: source, size: size, entries: list, byName: byName,
      read: async function (entry) {
        var lh = await source.read(entry.localOff, 30);
        if (lh.length < 30) throw new Error('ZIP 本地头损坏：' + entry.name);
        var dlv = dvOf(lh);
        if (dlv.getUint32(0, true) !== 0x04034b50) throw new Error('ZIP 本地头签名错误：' + entry.name);
        var nl = dlv.getUint16(26, true), el = dlv.getUint16(28, true);
        var dataStart = entry.localOff + 30 + nl + el;
        var comp = await source.read(dataStart, entry.csize);
        if (entry.method === 0) return comp;
        if (entry.method === 8) return await inflateRaw(comp, entry.usize);
        throw new Error('不支持的 ZIP 压缩方式（method=' + entry.method + '）：' + entry.name);
      },
      dataStart: async function (entry) {
        var lh = await source.read(entry.localOff, 30);
        var dlv = dvOf(lh);
        return entry.localOff + 30 + dlv.getUint16(26, true) + dlv.getUint16(28, true);
      }
    };
    return zip;
  }

  /* 打开来源：普通 ZIP / 懒人包 APK（APK 内嵌 assets/*.zip，STORE 零拷贝，DEFLATE 兜底还原） */
  function isPresetName(name) {
    if (!name) return false;
    var n = String(name).trim().toLowerCase();
    var base = n.slice(n.lastIndexOf('/') + 1);
    if (n.indexOf('无名杀 - 数据') === 0 || n.indexOf('无名杀-数据') === 0 || n.indexOf('无名杀_数据') === 0 || n.indexOf('noname - 数据') === 0) return true;
    return base.endsWith('.noname_data') || base.endsWith('.noname-preset') || (n.indexOf('无名杀') >= 0 && n.indexOf('数据') >= 0);
  }
  function isApkName(name) { return /\.apk$/i.test(String(name || '')); }

  async function openPackage(src) {
    var outer = await parseZip(src.source);
    var nested = null, nestedEntry = null;
    if (isApkName(src.name)) {
      var best = null;
      for (var i = 0; i < outer.entries.length; i++) {
        var e = outer.entries[i];
        var low = e.name.toLowerCase();
        if (/^assets\/[^\/]+\.(zip|obb)$/.test(low)) {
          if (!best || /noname-decade\.zip$/.test(low)) best = e;
        }
      }
      if (best) {
        nestedEntry = best;
        if (best.method === 0) {
          var ds = await outer.dataStart(best);
          nested = await parseZip(subSource(src.source, ds, best.csize));
        } else if (best.method === 8) {
          if (best.usize > 1.4 * 1024 * 1024 * 1024) {
            throw new Error('内嵌资源包为 DEFLATE 且超过 1.4 GB，无法在设备内零拷贝解析；请改用「扩展 ZIP」来源导入');
          }
          var raw = await outer.read(best);
          nested = await parseZip(memSource(raw));
        }
      }
    }
    return { outer: outer, nested: nested, nestedEntry: nestedEntry };
  }

  /* 在 zip 中定位 extension/ 段 */
  function scanExtension(zip) {
    var items = new Map(), prefix = null;
    for (var i = 0; i < zip.entries.length; i++) {
      var e = zip.entries[i];
      if (e.isDir) continue;
      var m = /(^|\/)extension\/([^\/]+)\/extension\.js$/.exec(e.name);
      if (!m) continue;
      var pre = e.name.slice(0, e.name.indexOf('extension/'));
      var nm = m[2];
      if (!nm || nm.charAt(0) === '.') continue;
      if (prefix === null) prefix = pre;
      var it = items.get(nm);
      if (!it) { it = { name: nm, bytes: 0, files: 0, hasEntry: true }; items.set(nm, it); }
      if (it.prefix === undefined) it.prefix = pre;
    }
    var out = [];
    items.forEach(function (it) {
      var base = (it.prefix || '') + 'extension/' + it.name + '/';
      for (var i = 0; i < zip.entries.length; i++) {
        var e = zip.entries[i];
        if (e.isDir) continue;
        if (e.name.indexOf(base) === 0 && e.name.length > base.length) {
          it.bytes += e.usize || 0;
          it.files++;
        }
      }
      out.push(it);
    });
    out.sort(function (a, b) { return a.name < b.name ? -1 : 1; });
    return { prefix: prefix == null ? '' : prefix, items: out, hasExtension: out.length > 0 };
  }

  function findPresetInZips(zips) {
    for (var z = 0; z < zips.length; z++) {
      var zip = zips[z];
      if (!zip) continue;
      for (var i = 0; i < zip.entries.length; i++) {
        var e = zip.entries[i];
        if (e.isDir) continue;
        if (isPresetName(e.name)) return { zip: zip, entry: e };
      }
    }
    return null;
  }

  /* ======================= 引擎桥（同源父窗口 lib / game） ======================= */
  function engine() { return { game: P && P.game, lib: P && P.lib }; }
  function enabledList() {
    try {
      var l = P && P.lib;
      if (!l || !l.config) return [];
      var a = l.config.extensions;
      if (!a) return [];
      var out = [];
      for (var i = 0; i < a.length; i++) out.push(String(a[i]));
      return out;
    } catch (e) { return []; }
  }
  function installedNamesFromCache() {
    return cache.list.map(function (x) { return x.name; });
  }
  function saveExtensions(arr) {
    var en = engine();
    if (!en.lib || !en.lib.config) throw new Error('未找到游戏引擎（lib.config 不可用），无法写入扩展启用列表');
    en.lib.config.extensions = arr;
    if (en.game && typeof en.game.saveConfig === 'function') en.game.saveConfig('extensions', arr);
  }

  /* ======================= 状态缓存 ======================= */
  var cache = { status: { installed: 0, enabled: 0, usedBytes: 0 }, list: [], preset: null, savedTree: false };
  var stateDirty = false;
  async function refreshState() {
    var enabled = enabledList();
    var dirs = await fsReaddir('extension');
    var list = [], used = 0;
    for (var i = 0; i < dirs.length; i++) {
      var d = dirs[i];
      if (d.type !== 'directory') continue;
      if (d.name.charAt(0) === '.') continue;
      var agg = await dirAggregate('extension/' + d.name);
      if (!agg.hasEntry) continue;
      var item = { name: d.name, bytes: agg.bytes, files: agg.files, enabled: enabled.indexOf(d.name) >= 0 };
      list.push(item);
      used += agg.bytes;
    }
    list.sort(function (a, b) { return a.name < b.name ? -1 : 1; });
    cache.list = list;
    cache.status = {
      installed: list.length,
      enabled: list.filter(function (x) { return x.enabled; }).length,
      usedBytes: used
    };
    stateDirty = false;
    emit('state', cache);
  }
  function scheduleRefresh() {
    if (stateDirty) return;
    stateDirty = true;
    refreshState().catch(function () { stateDirty = false; });
  }

  /* ======================= 选中来源 / 探测 ======================= */
  var ctx = { zip: null, nested: null, extraZips: [], prefix: '', items: [], preset: null, name: '', busy: false, cancel: false };

  function pickFiles(accept) {
    return new Promise(function (resolve) {
      var inp = document.createElement('input');
      inp.type = 'file';
      inp.multiple = true;
      if (accept) inp.accept = accept;
      inp.style.cssText = 'position:fixed;left:-9999px;top:0;width:1px;height:1px;opacity:0';
      document.body.appendChild(inp);
      var done = false;
      function finish(files) { if (done) return; done = true; try { inp.remove(); } catch (e) {} resolve(files); }
      inp.addEventListener('change', function () { finish(Array.prototype.slice.call(inp.files || [])); });
      inp.addEventListener('cancel', function () { finish([]); });
      setTimeout(function () { if (!done) { /* 若用户取消且无事件，延迟释放 */ } }, 60000);
      inp.click();
    });
  }

  async function probeFile(file) {
    var src = { name: file.name, source: blobSource(file) };
    var pkg = await openPackage(src);
    var zips = [pkg.nested, pkg.outer].filter(Boolean);
    ctx.extraZips = zips;
    var scanZip = pkg.nested || pkg.outer;
    var pre = scanExtension(scanZip);
    if (!pre.hasExtension && scanZip !== pkg.outer) pre = scanExtension(pkg.outer);
    var installed = installedNamesFromCache();
    var items = pre.items.map(function (it) {
      return { name: it.name, bytes: it.bytes, files: it.files, hasEntry: !!it.hasEntry, installed: installed.indexOf(it.name) >= 0 };
    });
    ctx.zip = scanZip;
    ctx.prefix = pre.prefix || '';
    ctx.items = items;
    ctx.multi = null;
    ctx.name = file.name || '';
    ctx.preset = findPresetInZips(zips);
    return { hasExtensionSection: !!items.length, prefix: ctx.prefix, items: items, preset: cache.preset || null };
  }

  async function chooseAndProbe(kind) {
    if (ctx.busy) { fail('正在导入中，请先等待完成或取消'); return; }
    var accept;
    if (kind === 'preset') accept = '.json,.noname_data,.noname-preset,text/plain,application/json';
    else if (kind === 'dir') accept = '.zip,.apk,application/zip,application/vnd.android.package-archive';
    else accept = '.zip,.apk,application/zip,application/vnd.android.package-archive';
    var files = await pickFiles(accept);
    if (!files.length) return;
    var presets = [], packages = [];
    files.forEach(function (f) {
      if (isPresetName(f.name) || (kind === 'preset' && /\.json$/i.test(f.name))) presets.push(f);
      else if (kind === 'preset' && !/\.(zip|apk)$/i.test(f.name)) presets.push(f);
      else packages.push(f);
    });
    for (var pi = 0; pi < presets.length; pi++) {
      try { await applyPresetFromBlob(presets[pi]); } catch (e) { fail('设置预设读取失败：' + errMsg(e)); }
    }
    if (!packages.length) {
      if (presets.length) scheduleRefresh();
      return;
    }
    try {
      if (packages.length === 1) {
        var pr = await probeFile(packages[0]);
        emit('probe', pr);
        return;
      }
      /* 多选：逐个探测合并展示，安装时按勾选名回溯来源 */
      var all = [], prefixes = {}, multi = [];
      for (var i = 0; i < packages.length; i++) {
        var f = packages[i];
        var pkg = await openPackage({ name: f.name, source: blobSource(f) });
        var zips = [pkg.nested, pkg.outer].filter(Boolean);
        var scanZip = pkg.nested || pkg.outer;
        var pre2 = scanExtension(scanZip);
        var inst = installedNamesFromCache();
        pre2.items.forEach(function (it) {
          all.push({ name: it.name, bytes: it.bytes, files: it.files, hasEntry: !!it.hasEntry, installed: inst.indexOf(it.name) >= 0, _file: f, _prefix: it.prefix || '', _zip: scanZip });
        });
        multi.push({ name: f.name, source: blobSource(f), pkg: pkg, zips: zips });
        prefixes[pre2.prefix || ''] = true;
      }
      ctx.multi = multi;
      ctx.items = all;
      ctx.prefix = Object.keys(prefixes)[0] || '';
      emit('probe', { hasExtensionSection: all.length > 0, prefix: ctx.prefix, items: all, preset: cache.preset || null });
    } catch (e) {
      fail('探测失败：' + errMsg(e));
    }
  }

  /* ======================= 设置预设合入 ======================= */
  function parseMaybe(v) {
    if (typeof v !== 'string') return v;
    try { return JSON.parse(v); } catch (e) { return v; }
  }
  function isKeybindKey(k) {
    if (k === 'key' || k === 'noname_inited') return false;
    var low = String(k).toLowerCase();
    return low.indexOf('keybind') >= 0 || low.indexOf('keymap') >= 0 || low.indexOf('hotkey') >= 0
      || low.indexOf('keyboard') >= 0 || /_key$/.test(low) || low.indexOf('键位') >= 0 || low.indexOf('快捷键') >= 0;
  }
  async function applyPresetText(text) {
    if (!text) throw new Error('设置预设为空');
    if (text.charCodeAt(0) === 0xFEFF) text = text.slice(1);
    text = text.trim();
    var obj;
    if (text.charAt(0) === '{') {
      obj = JSON.parse(text);
    } else {
      var clean = text.replace(/\s+/g, '');
      var bin = atob(clean);
      var bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      obj = JSON.parse(utf8dec(bytes).trim());
    }
    if (!obj || typeof obj !== 'object') throw new Error('设置预设根节点不是对象');
    var flat = {};
    if (obj.config && typeof obj.config === 'object' && obj.data && typeof obj.data === 'object') {
      Object.keys(obj.config).forEach(function (k) {
        var key = k.indexOf('noname_0.9_') === 0 ? k : 'noname_0.9_' + k;
        flat[key] = typeof obj.config[k] === 'string' ? obj.config[k] : JSON.stringify(obj.config[k]);
      });
    } else {
      Object.keys(obj).forEach(function (k) {
        flat[k] = typeof obj[k] === 'string' ? obj[k] : JSON.stringify(obj[k]);
      });
    }
    var en = engine();
    if (!en.game || typeof en.game.saveConfig !== 'function') throw new Error('引擎尚未就绪，无法合入设置预设');
    var keys = 0, keybinds = 0, exts = 0;
    var installedSet = {};
    installedNamesFromCache().forEach(function (n) { installedSet[n] = true; });
    var countKey = function (ck) { keys++; if (isKeybindKey(ck)) keybinds++; };
    Object.keys(flat).forEach(function (k) {
      if (k === 'noname_0.9_config' || k === 'config') {
        var cfg = parseMaybe(flat[k]);
        if (cfg && typeof cfg === 'object') {
          Object.keys(cfg).forEach(function (ck) {
            if (ck === 'extensions') {
              var arr = cfg[ck];
              if (Array.isArray(arr)) {
                var keep = arr.filter(function (n) { return installedSet[String(n)] || enabledList().indexOf(String(n)) >= 0; });
                if (keep.length) { saveExtensions(Array.from(new Set(enabledList().concat(keep)))); exts = keep.length; }
              }
              return;
            }
            if (ck === 'key' || ck === 'noname_inited') return;
            try { en.game.saveConfig(ck, cfg[ck]); countKey(ck); } catch (e) {}
          });
        }
        return;
      }
      if (k.indexOf('noname_0.9_') === 0) {
        var ck2 = k.slice('noname_0.9_'.length);
        if (ck2 === 'key' || ck2 === 'noname_inited') return;
        try { en.game.saveConfig(ck2, parseMaybe(flat[k])); countKey(ck2); } catch (e) {}
      }
    });
    cache.preset = { keys: keys, keybindCount: keybinds, extensions: exts };
    emit('preset', { keyCount: keys, keybindCount: keybinds, extensions: exts });
  }
  async function applyPresetFromBlob(blob) {
    if (blob.size > 16 * 1024 * 1024) throw new Error('设置预设超过 16 MB 上限');
    var text = await blob.text();
    await applyPresetText(text);
  }
  async function applyPresetFromEntry(zip, entry) {
    if (entry.usize > 16 * 1024 * 1024) throw new Error('设置预设超过 16 MB 上限');
    var bytes = await zip.read(entry);
    await applyPresetText(utf8dec(bytes));
  }

  /* ======================= 安装 ======================= */
  function safeRel(rel) {
    rel = String(rel || '').replace(/\\/g, '/');
    if (!rel || rel.charAt(0) === '/' || rel.indexOf('..') >= 0) return null;
    return rel;
  }
  async function extractExtension(zip, prefix, name, prog) {
    var base = (prefix || '') + 'extension/' + name + '/';
    var entries = zip.entries.filter(function (e) { return !e.isDir && e.name.indexOf(base) === 0 && e.name.length > base.length; });
    if (!entries.length) throw new Error('来源中找不到扩展目录：' + name);
    for (var i = 0; i < entries.length; i++) {
      if (ctx.cancel) throw new Error('用户已取消导入');
      var e = entries[i];
      var rel = safeRel(e.name.slice(base.length));
      if (!rel) continue;
      var dest = 'extension/' + name + '/' + rel;
      var bytes = await zip.read(e);
      await fsMkdir(dest.slice(0, dest.lastIndexOf('/')));
      await fsWrite(dest, bytes);
      prog.done += e.usize || bytes.length;
      prog.files++;
      if (prog.onStep) prog.onStep();
    }
    return entries.length;
  }
  function registerExtension(name) {
    if (!name) return;
    var arr = enabledList();
    if (arr.indexOf(name) < 0) arr.push(name);
    saveExtensions(arr);
    var en = engine();
    try { if (en.game && typeof en.game.saveConfig === 'function') en.game.saveConfig('extension_' + name + '_enable', true); } catch (e) {}
  }

  async function doInstall(namesCsv) {
    var names = String(namesCsv || '').split(',').map(function (s) { return s.trim(); }).filter(Boolean);
    if (!names.length) { fail('请先勾选至少一个扩展'); return; }
    if (ctx.busy) { fail('正在导入中，请稍候'); return; }
    ctx.busy = true; ctx.cancel = false;
    try {
      var plan = [];
      if (ctx.multi && ctx.multi.length) {
        names.forEach(function (nm) {
          for (var i = 0; i < ctx.multi.length; i++) {
            var m = ctx.multi[i];
            var z = m.pkg.nested || m.pkg.outer;
            var pre = scanExtension(z);
            var hit = pre.items.filter(function (x) { return x.name === nm; })[0];
            if (hit) { plan.push({ name: nm, zip: z, prefix: hit.prefix || pre.prefix || '' }); return; }
            if (!m.pkg.nested) {
              var pre3 = scanExtension(m.pkg.outer);
              var hit3 = pre3.items.filter(function (x) { return x.name === nm; })[0];
              if (hit3) plan.push({ name: nm, zip: m.pkg.outer, prefix: hit3.prefix || pre3.prefix || '' });
            }
          }
        });
      } else {
        if (!ctx.zip) { fail('请先在上方选择扩展包（ZIP / 懒人包 APK）'); return; }
        names.forEach(function (nm) {
          plan.push({ name: nm, zip: ctx.zip, prefix: ctx.prefix || '' });
        });
      }
      if (!plan.length) { fail('勾选的扩展不在当前来源中，请重新选择来源'); return; }
      var total = 0;
      plan.forEach(function (p) {
        var it = ctx.items.filter(function (x) { return x.name === p.name; })[0];
        total += it ? (it.bytes || 0) : 0;
      });
      emit('progress', { name: plan[0].name, done: 0, total: total, files: 0 });
      var prog = {
        done: 0, files: 0,
        onStep: function () {
          if (prog._last && Date.now() - prog._last < 120) return;
          prog._last = Date.now();
          emit('progress', { name: plan[0].name, done: prog.done, total: total, files: prog.files });
        }
      };
      for (var i = 0; i < plan.length; i++) {
        if (ctx.cancel) throw new Error('用户已取消导入');
        emit('progress', { name: plan[i].name, done: prog.done, total: total, files: 0 });
        await extractExtension(plan[i].zip, plan[i].prefix, plan[i].name, prog);
        registerExtension(plan[i].name);
        prog.onStep();
      }
      /* 设置预设（随包附带则自动合入） */
      var presetRec = ctx.preset || findPresetInZips(ctx.extraZips || []);
      var installedAll = names.slice();
      var presetInfo = null;
      if (presetRec) {
        emit('progress', { name: '设置预设', done: prog.done, total: total, files: prog.files });
        try { await applyPresetFromEntry(presetRec.zip, presetRec.entry); presetInfo = cache.preset; } catch (e) { fail('设置预设合入失败：' + errMsg(e)); }
      }
      cache.preset = presetInfo || cache.preset;
      emit('progress', { name: plan[0].name, done: total, total: total, files: prog.files });
      emit('done', { installed: installedAll });
      ctx.busy = false;
      await refreshState();
      setTimeout(function () { reloadEngine(); }, 1400);
    } catch (e) {
      ctx.busy = false;
      fail(errMsg(e));
    }
  }

  function reloadEngine() {
    try {
      if (P && P.game && typeof P.game.reload === 'function') { P.game.reload(); return; }
    } catch (e) {}
    try { if (P && P.location && typeof P.location.reload === 'function') { P.location.reload(); return; } } catch (e) {}
    try { if (window.location && typeof window.location.reload === 'function') window.location.reload(); } catch (e) {}
  }

  /* ======================= 扩展市场 ======================= */
  async function marketFetch() {
    var urls = [MANIFEST_URL, MANIFEST_FALLBACK];
    var lastErr = null;
    for (var i = 0; i < urls.length; i++) {
      try {
        var txt = await httpText(urls[i], { timeout: 15000 });
        var data = JSON.parse(txt);
        if (!data || !Array.isArray(data.items)) throw new Error('清单格式错误');
        emit('market', data);
        return;
      } catch (e) { lastErr = e; }
    }
    emit('marketError', { message: errMsg(lastErr) });
  }
  async function marketDownload(url) {
    if (!/^https?:\/\//i.test(String(url || ''))) { fail('下载地址无效：' + url); return; }
    if (ctx.busy) { fail('正在导入中，请稍候'); return; }
    var base = String(url).split('?')[0];
    var nm = base.slice(base.lastIndexOf('/') + 1) || '扩展包';
    ctx.busy = true; ctx.cancel = false;
    try {
      emit('progress', { name: nm, done: 0, total: 0, files: 0 });
      var bytes = await httpBytes(url, {}, function (done, total) {
        emit('progress', { name: nm, done: done, total: total || 0, files: 0 });
      });
      if (ctx.cancel) throw new Error('用户已取消下载');
      var pkg = await openPackage({ name: /\.apk$/i.test(nm) ? nm : nm + '.zip', source: memSource(bytes) });
      var zips = [pkg.nested, pkg.outer].filter(Boolean);
      var scanZip = pkg.nested || pkg.outer;
      var pre = scanExtension(scanZip);
      if (!pre.hasExtension && scanZip !== pkg.outer) pre = scanExtension(pkg.outer);
      if (!pre.items.length) throw new Error('该下载地址不是可导入的无名杀扩展包（未找到 extension/<名>/extension.js）');
      ctx.zip = scanZip; ctx.prefix = pre.prefix || ''; ctx.items = pre.items; ctx.extraZips = zips;
      ctx.preset = findPresetInZips(zips); ctx.multi = null; ctx.name = nm;
      var installed = installedNamesFromCache();
      var names = pre.items.map(function (x) { return x.name; });
      ctx.items = pre.items.map(function (it) { return { name: it.name, bytes: it.bytes, files: it.files, hasEntry: true, installed: installed.indexOf(it.name) >= 0 }; });
      ctx.busy = false;
      await doInstall(names.join(','));
    } catch (e) {
      ctx.busy = false;
      fail(errMsg(e));
    }
  }
  function marketCopy(text) {
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(String(text));
        return 'ok';
      }
    } catch (e) {}
    try {
      var ta = document.createElement('textarea');
      ta.value = String(text);
      ta.style.cssText = 'position:fixed;left:-9999px;top:0';
      document.body.appendChild(ta); ta.select();
      var ok = document.execCommand('copy');
      ta.remove();
      return ok ? 'ok' : 'fail';
    } catch (e) { return 'fail'; }
  }

  /* ======================= 联机辅助 ======================= */
  function extRoster() {
    var out = [];
    var en = engine();
    var packs = (en.lib && en.lib.extensionPack) || {};
    enabledList().forEach(function (n) {
      var ver = packs[n] && packs[n].version ? String(packs[n].version) : '1.0';
      var kind = /皮肤|语音|音效|立绘|背景|主题|外观|skin|voice|audio|bgm|sound|theme|ui/i.test(n) ? 'cosmetic' : 'content';
      out.push({ name: n, version: ver, kind: kind });
    });
    return JSON.stringify(out);
  }
  function onlineInfo() {
    var key = '', server = '';
    try { key = P.localStorage.getItem('noname_0.9_key') || ''; } catch (e) {}
    try { server = P.localStorage.getItem(LS_SERVER) || ''; } catch (e) {}
    if (!key) { key = 'gw' + Math.random().toString(36).slice(2, 14); try { P.localStorage.setItem('noname_0.9_key', key); } catch (e) {} }
    return JSON.stringify({ onlineKey: key, server: server || DEFAULT_WS, bodyInstalled: true });
  }
  function cosmeticName(n) {
    return /皮肤|语音|音效|立绘|背景|主题|外观|skin|voice|audio|bgm|sound|theme|ui/i.test(String(n || ''));
  }
  function extOnlineDiff(remoteRosterJson) {
    var local = [];
    try { local = JSON.parse(extRoster()); } catch (e) {}
    var remote = [];
    try { remote = typeof remoteRosterJson === 'string' ? JSON.parse(remoteRosterJson) : (remoteRosterJson || []); } catch (e) {}
    var lm = new Map(), rm = new Map();
    (local || []).forEach(function (x) { lm.set(x.name, x); });
    (remote || []).forEach(function (x) { if (x && x.name) rm.set(x.name, x); });
    var onlyLocal = [], onlyRemote = [], ver = [], ignored = [], warn = false;
    lm.forEach(function (l, n) {
      var r = rm.get(n);
      if (!r) { if (cosmeticName(n)) ignored.push(n); else { onlyLocal.push(n + '@' + l.version); warn = true; } }
      else if (!cosmeticName(n)) { if (l.version !== r.version) { ver.push(n + '（本地 ' + l.version + ' / 对方 ' + r.version + '）'); warn = true; } }
      else ignored.push(n);
    });
    rm.forEach(function (r, n) {
      if (!lm.has(n)) { if (cosmeticName(n)) ignored.push(n); else { onlyRemote.push(n + '@' + r.version); warn = true; } }
    });
    var message = '';
    if (warn) {
      message = '双方扩展不同，武将可能无法互选';
      if (onlyLocal.length) message += '\n仅本端有：' + onlyLocal.join('、');
      if (onlyRemote.length) message += '\n仅对方有：' + onlyRemote.join('、');
      if (ver.length) message += '\n版本不同：' + ver.join('、');
    }
    return JSON.stringify({ warn: warn, message: message, onlyLocal: onlyLocal, onlyRemote: onlyRemote, versionMismatch: ver, ignoredCosmetic: ignored });
  }

  /* ======================= M30 网盘连接器（百度网盘官方 OAuth 设备码） ======================= */
  var ND = {
    access: '', refresh: '', expires: 0, deviceCode: '', interval: 5, pollTimer: null,
    authorizing: false, creds: { ak: '', sk: '' }, dir: '/', tmpBytes: 0
  };
  var BAIDU_UA = 'pan.baidu.com';
  function ndLoadCreds() {
    try { var s = P.localStorage.getItem(LS_M30); if (s) ND.creds = JSON.parse(s); } catch (e) {}
    try { var t = P.localStorage.getItem(LS_M30 + '_token'); if (t) { var o = JSON.parse(t); ND.access = o.access || ''; ND.refresh = o.refresh || ''; ND.expires = o.expires || 0; } } catch (e) {}
  }
  function ndSaveCreds() { try { P.localStorage.setItem(LS_M30, JSON.stringify(ND.creds)); } catch (e) {} }
  function ndSaveToken() { try { P.localStorage.setItem(LS_M30 + '_token', JSON.stringify({ access: ND.access, refresh: ND.refresh, expires: ND.expires }));
    /* M30：token 仅落地在本机应用私有 WebView 存储，不写入任何远程服务 */ } catch (e) {} }
  function ndClearToken() { ND.access = ''; ND.refresh = ''; ND.expires = 0; try { P.localStorage.removeItem(LS_M30 + '_token'); } catch (e) {} }
  function ndStatus() {
    return JSON.stringify({
      connected: !!ND.access && Date.now() < ND.expires,
      authorizing: ND.authorizing,
      configured: !!ND.access,
      credentialsConfigured: !!(ND.creds && ND.creds.ak && ND.creds.sk),
      scopes: 'basic,netdisk',
      notice: '文件内容归其所有者，本功能仅为用户自用下载通道；仅读取你授权范围内的文件，不经过、不缓存、不上传到我们的任何服务器；我们不分发、不镜像任何网盘内容。只用官方开放平台 API 与用户主动 OAuth 授权，不收集账号密码、不存储 Cookie、不做任何破解。'
    });
  }
  async function baiduGet(url, params, raw) {
    var u = new URL(url);
    Object.keys(params || {}).forEach(function (k) { if (params[k] != null) u.searchParams.set(k, String(params[k])); });
    var txt = await httpText(u.toString(), { headers: { 'User-Agent': BAIDU_UA, 'Accept': 'application/json' }, nativeOnly: !raw });
    try { return JSON.parse(txt); } catch (e) { return txt; }
  }
  function ndClassify(name) {
    var low = String(name || '').toLowerCase();
    if (low.endsWith('.zip')) return 'zip';
    if (low.endsWith('.apk')) return 'apk';
    if (low.endsWith('.7z')) return '7z';
    if (isPresetName(name) || low.endsWith('.json')) return 'preset';
    return 'other';
  }
  function ndCancel() {
    ND.authorizing = false;
    if (ND.pollTimer) { clearTimeout(ND.pollTimer); ND.pollTimer = null; }
  }
  async function ndConnect() {
    if (!ND.creds.ak || !ND.creds.sk) { emit('error', null, '请先填写并保存百度网盘开放平台的 AppKey 与 SecretKey'); return; }
    ndCancel();
    ND.authorizing = true;
    try {
      var r = await baiduGet('https://openapi.baidu.com/oauth/2.0/device/code', {
        response_type: 'device_code', client_id: ND.creds.ak, scope: 'basic,netdisk'
      }, true);
      if (r.error) throw new Error(r.error_description || r.error);
      ND.deviceCode = r.device_code || '';
      ND.interval = Math.max(2, Number(r.interval) || 5);
      if (!ND.deviceCode) throw new Error('设备码响应缺少 device_code');
      emit('m30Auth', {
        userCode: r.user_code || '', verificationUrl: r.verification_url || 'https://openapi.baidu.com/oauth/2.0/device',
        qrcodeUrl: r.qrcode_url || ''
      });
      ndPoll();
    } catch (e) {
      ND.authorizing = false;
      emit('error', null, '申请设备码失败：' + errMsg(e));
    }
  }
  function ndPoll() {
    if (!ND.authorizing) return;
    ND.pollTimer = setTimeout(async function () {
      if (!ND.authorizing) return;
      try {
        var r = await baiduGet('https://openapi.baidu.com/oauth/2.0/token', {
          grant_type: 'device_token', code: ND.deviceCode, client_id: ND.creds.ak, client_secret: ND.creds.sk
        }, true);
        if (r && r.access_token) {
          ND.access = r.access_token;
          ND.refresh = r.refresh_token || '';
          ND.expires = Date.now() + Math.max(60, Number(r.expires_in) || 2592000) * 1000;
          ND.authorizing = false;
          ndSaveToken();
          emit('m30Connected', JSON.parse(ndStatus()));
          return;
        }
        var err = r && r.error;
        if (err === 'authorization_pending' || err === 'slow_down' || err === 'expired_token') {
          if (err === 'slow_down') ND.interval += 2;
          if (err === 'expired_token') { ND.authorizing = false; emit('error', null, '授权已过期，请重新点击连接'); return; }
          ndPoll(); return;
        }
        ND.authorizing = false;
        emit('error', null, '授权失败：' + (r && (r.error_description || r.error) || '未知错误'));
      } catch (e) {
        ND.authorizing = false;
        emit('error', null, '轮询授权失败：' + errMsg(e));
      }
    }, ND.interval * 1000);
  }
  async function ndRefresh() {
    if (!ND.refresh || !ND.creds.ak || !ND.creds.sk) return false;
    try {
      var r = await baiduGet('https://openapi.baidu.com/oauth/2.0/token', {
        grant_type: 'refresh_token', refresh_token: ND.refresh, client_id: ND.creds.ak, client_secret: ND.creds.sk
      }, true);
      if (r && r.access_token) {
        ND.access = r.access_token;
        if (r.refresh_token) ND.refresh = r.refresh_token;
        ND.expires = Date.now() + Math.max(60, Number(r.expires_in) || 2592000) * 1000;
        ndSaveToken();
        return true;
      }
    } catch (e) {}
    return false;
  }
  async function ndEnsure() {
    if (!ND.access || Date.now() > ND.expires - 60000) {
      if (ND.refresh) { if (await ndRefresh()) return true; }
      ndClearToken();
      return false;
    }
    return true;
  }
  function ndEntryFromDiag(m) {
    var name = String(m.server_filename || m.filename || '');
    var dir = Number(m.isdir) === 1;
    var kind = dir ? 'folder' : ndClassify(name);
    var importable = kind === 'zip' || kind === 'apk' || kind === 'preset';
    return { id: String(m.fs_id || ''), name: name, path: String(m.path || (ND.dir.replace(/\/$/, '') + '/' + name)), size: Number(m.size) || 0, dir: dir, kind: kind, importable: importable };
  }
  async function ndBrowse(dir, keyword, start) {
    try {
      if (!(await ndEnsure())) { emit('error', null, '尚未连接百度网盘，请先完成授权'); return; }
      var path = dir || '/';
      if (path.charAt(0) !== '/') path = '/' + path;
      var r, hasMore = false;
      if (keyword) {
        r = await baiduGet('https://pan.baidu.com/rest/2.0/xpan/file', {
          method: 'search', access_token: ND.access, dir: path, keyword: keyword, page: 1
        });
      } else {
        r = await baiduGet('https://pan.baidu.com/rest/2.0/xpan/file', {
          method: 'list', access_token: ND.access, dir: path, order: 'name', desc: 0, start: Math.max(0, Number(start) || 0), limit: 200
        });
      }
      if (r && r.errno && Number(r.errno) !== 0) {
        if (Number(r.errno) === -6) { ndClearToken(); emit('error', null, '授权已失效，请重新连接网盘'); return; }
        throw new Error('百度网盘返回错误码 ' + r.errno + (r.errmsg ? '：' + r.errmsg : ''));
      }
      var list = (r && r.list) || [];
      var entries = list.map(ndEntryFromDiag);
      entries.sort(function (a, b) { if (a.dir !== b.dir) return a.dir ? -1 : 1; return a.name < b.name ? -1 : 1; });
      hasMore = !keyword && Number(r && r.has_more) === 1;
      ND.dir = path;
      emit('m30List', { dir: path, entries: entries, hasMore: hasMore });
    } catch (e) {
      emit('m30Error', errMsg(e));
    }
  }
  async function ndDownload(itemsJson, cleanAfter) {
    var items;
    try { items = typeof itemsJson === 'string' ? JSON.parse(itemsJson) : itemsJson; } catch (e) { items = []; }
    if (!Array.isArray(items) || !items.length) { emit('m30Error', '请先勾选至少一个可导入文件'); return; }
    try {
      if (!(await ndEnsure())) { emit('m30Error', '尚未连接百度网盘，请先完成授权'); return; }
      var ids = items.map(function (x) { return String(x.id || '').replace(/[^0-9]/g, ''); }).filter(Boolean);
      if (!ids.length) throw new Error('所选文件缺少 fs_id');
      var meta = await baiduGet('https://pan.baidu.com/rest/2.0/xpan/multimedia', {
        method: 'filemetas', access_token: ND.access, fsids: JSON.stringify(ids.map(Number)), dlink: 1
      });
      if (meta && meta.errno && Number(meta.errno) !== 0) throw new Error('获取下载地址失败：错误码 ' + meta.errno);
      var links = {};
      (meta && meta.list || []).forEach(function (e) { links[String(e.fs_id)] = String(e.dlink || ''); });
      var doneAll = 0, totalAll = 0;
      items.forEach(function (it) { totalAll += Number(it.size) || 0; });
      var lastPicked = null;
      for (var i = 0; i < items.length; i++) {
        var it = items[i];
        var name = String(it.name || 'file');
        var kind = ndClassify(name);
        if (kind === '7z') { emit('m30Progress', { phase: '7z-need-unpack', name: name }); continue; }
        if (kind === 'other') { emit('m30Progress', { phase: 'unsupported', name: name }); continue; }
        var dlink = links[String(it.id)];
        if (!dlink) throw new Error('未取到官方下载直链：' + name);
        var url = dlink + (dlink.indexOf('?') >= 0 ? '&' : '?') + 'access_token=' + encodeURIComponent(ND.access);
        var total = Number(it.size) || 0;
        emit('m30Progress', { phase: 'downloading', name: name, done: doneAll, total: totalAll, doneAll: doneAll, totalAll: totalAll });
        var bytes;
        if (kind === 'preset') {
          bytes = await httpBytes(url, { 'User-Agent': BAIDU_UA }, function (d) {
            emit('m30Progress', { phase: 'downloading', name: name, done: doneAll + d, total: totalAll, doneAll: doneAll + d, totalAll: totalAll });
          });
          var txt = utf8dec(bytes);
          await applyPresetText(txt);
          emit('m30Preset', { keyCount: cache.preset ? cache.preset.keys : 0, keybindCount: cache.preset ? cache.preset.keybindCount : 0 });
          doneAll += total || bytes.length;
          continue;
        }
        bytes = await httpBytes(url, { 'User-Agent': BAIDU_UA }, function (d) {
          emit('m30Progress', { phase: 'downloading', name: name, done: doneAll + d, total: totalAll, doneAll: doneAll + d, totalAll: totalAll });
        });
        doneAll += total || bytes.length;
        ND.tmpBytes += bytes.length;
        emit('m30Downloaded', [name]);
        var pkg = await openPackage({ name: /\.apk$/i.test(name) ? name : name + '.zip', source: memSource(bytes) });
        var zips = [pkg.nested, pkg.outer].filter(Boolean);
        var scanZip = pkg.nested || pkg.outer;
        var pre = scanExtension(scanZip);
        if (!pre.hasExtension && scanZip !== pkg.outer) pre = scanExtension(pkg.outer);
        if (!pre.items.length) { emit('m30Progress', { phase: 'unsupported', name: name }); continue; }
        var installed = installedNamesFromCache();
        ctx.zip = scanZip; ctx.prefix = pre.prefix || ''; ctx.extraZips = zips; ctx.multi = null; ctx.name = name;
        ctx.preset = findPresetInZips(zips);
        ctx.items = pre.items.map(function (x) { return { name: x.name, bytes: x.bytes, files: x.files, hasEntry: true, installed: installed.indexOf(x.name) >= 0 }; });
        lastPicked = { name: name, items: pre.items };
        emit('m30Probe', { hasExtensionSection: true, prefix: ctx.prefix, items: ctx.items, preset: cache.preset || null });
        emit('m30Ready', { name: name, path: 'memory://' + name, deleteAfterImport: !!cleanAfter });
        return;
      }
      emit('m30Progress', { phase: 'done', name: lastPicked ? lastPicked.name : '', done: totalAll, total: totalAll, doneAll: totalAll, totalAll: totalAll });
    } catch (e) {
      emit('m30Error', errMsg(e));
    }
  }
  function ndDisconnect() {
    ndCancel();
    ndClearToken();
    emit('m30Status', JSON.parse(ndStatus()));
  }

  /* ======================= M32 云账号 / 云存档 / 房间聊天 ======================= */
  var ACCT = { session: null, info: { loggedIn: false } };
  async function cbCall(method, path, token, body, prefer) {
    var headers = { 'Accept': 'application/json', 'Content-Type': 'application/json' };
    if (token) headers['Authorization'] = 'Bearer ' + token;
    if (prefer) headers['Prefer'] = prefer;
    var txt = await httpText(CLOUDBASE_API + path, {
      method: method, headers: headers, body: body == null ? undefined : JSON.stringify(body), timeout: 15000
    });
    if (!txt) return null;
    try { return JSON.parse(txt); } catch (e) { return txt; }
  }
  async function m32RefreshAccount() {
    var s = ACCT.session;
    if (!s) {
      ACCT.info = { loggedIn: false };
      emit('m32Account', ACCT.info);
      return;
    }
    try {
      var q = 'select=*&limit=20';
      var out = { loggedIn: true, uid: s.uid };
      out.profiles = await cbCall('GET', '/v1/rdb/rest/profiles?select=*&limit=1', s.token);
      out.saves = await cbCall('GET', '/v1/rdb/rest/saves?select=*&limit=1', s.token);
      out.matches = await cbCall('GET', '/v1/rdb/rest/matches?select=*&limit=20', s.token);
      out.friends = await cbCall('GET', '/v1/rdb/rest/friends?select=*&limit=20', s.token);
      ['profiles', 'saves', 'matches', 'friends'].forEach(function (k) { if (!Array.isArray(out[k])) out[k] = []; });
      ACCT.info = out;
    } catch (e) {
      ACCT.info = { loggedIn: true, uid: s.uid, error: errMsg(e), profiles: [], saves: [], matches: [], friends: [] };
    }
    emit('m32Account', ACCT.info);
  }
  async function m32SignIn(user, pass) {
    try {
      if (!user || !pass) throw new Error('请输入用户名 / 邮箱与密码');
      var r = await cbCall('POST', '/auth/v1/signin', null, { username: String(user).trim(), password: String(pass) });
      if (!r || r.error || r.error_description) throw new Error('登录失败：' + String(r && (r.error_description || r.error)));
      if (!r.access_token) throw new Error('登录响应缺少 access_token');
      ACCT.session = { uid: String(r.sub || ''), token: String(r.access_token), expires: Date.now() + Math.max(60, Number(r.expires_in) || 2592000) * 1000 };
      await m32RefreshAccount();
    } catch (e) {
      emit('m32AccountError', errMsg(e));
    }
  }
  async function m32SaveSync() {
    try {
      var s = ACCT.session;
      if (!s) throw new Error('请先登录 CloudBase');
      var en = engine();
      var now = Date.now();
      var keybinds = {};
      try {
        Object.keys(en.lib.config || {}).forEach(function (k) {
          if (isKeybindKey(k)) keybinds[k] = en.lib.config[k];
        });
      } catch (e) {}
      var data = { enabledExtensions: enabledList(), keybinds: JSON.stringify(keybinds) };
      await cbCall('POST', '/v1/rdb/rest/saves', s.token,
        { user_id: s.uid, data: data, updated_at: now }, 'resolution=merge-duplicates,return=representation');
      await cbCall('POST', '/v1/rdb/rest/profiles', s.token,
        { user_id: s.uid, last_sync: now }, 'resolution=merge-duplicates,return=representation');
      await m32RefreshAccount();
      emit('m32Synced', { at: now });
    } catch (e) {
      emit('m32AccountError', errMsg(e));
    }
  }
  async function m32ChatFetch(roomKey) {
    try {
      var s = ACCT.session;
      if (!s) throw new Error('请先登录 CloudBase 后拉取聊天');
      var rk = String(roomKey || '').trim();
      var q = rk ? ('select=*&room_id=eq.' + encodeURIComponent(JSON.stringify(rk)) + '&order=created_at.asc&limit=50')
        : 'select=*&order=created_at.asc&limit=50';
      var rows = await cbCall('GET', '/v1/rdb/rest/room_messages?' + q, s.token);
      emit('m32Chat', Array.isArray(rows) ? rows : []);
    } catch (e) {
      emit('m32ChatError', errMsg(e));
    }
  }
  async function m32ChatSend(roomKey, text) {
    try {
      var s = ACCT.session;
      if (!s) throw new Error('请先登录 CloudBase 后发送聊天');
      var rk = String(roomKey || '').trim(), msg = String(text || '').trim();
      if (!rk || !msg) throw new Error('请输入房号与消息内容');
      await cbCall('POST', '/v1/rdb/rest/room_messages', s.token,
        { room_id: rk, sender_id: s.uid, sender_name: '戈帷玩家', content: msg }, 'return=representation');
      await m32ChatFetch(rk);
    } catch (e) {
      emit('m32ChatError', errMsg(e));
    }
  }

  /* ======================= 对外 API（与旧薄壳原生桥 1:1） ======================= */
  ndLoadCreds();
  var api = {
    extState: function () { return JSON.stringify(cache); },
    extPickZip: function () { chooseAndProbe('zip'); },
    extPickDir: function () { chooseAndProbe('dir'); },
    extProbeSavedDir: function () { emit('state', cache); },
    extPickFiles: function () { chooseAndProbe('zip'); },
    extPickPreset: function () { chooseAndProbe('preset'); },
    extInstall: function (csv) { doInstall(csv); },
    extCancel: function () { ctx.cancel = true; ndCancel(); },
    extSetEnabled: function (name, on) {
      try {
        var arr = enabledList();
        var i = arr.indexOf(String(name));
        if (on) { if (i < 0) arr.push(String(name)); }
        else if (i >= 0) arr.splice(i, 1);
        saveExtensions(arr);
        var en = engine();
        try { if (en.game && typeof en.game.saveConfig === 'function') en.game.saveConfig('extension_' + name + '_enable', !!on); } catch (e) {}
        refreshState().then(function () { emit('state', cache); });
      } catch (e) { fail(e); }
    },
    extMove: function () {},
    extUninstall: async function (name) {
      try {
        var en = engine();
        if (en.game && typeof en.game.removeExtension === 'function') {
          await en.game.removeExtension(String(name), false);
        } else {
          await fsRemove('extension/' + name);
          var arr = enabledList().filter(function (n) { return n !== name; });
          saveExtensions(arr);
        }
        await refreshState();
        emit('state', cache);
      } catch (e) { fail(e); }
    },
    extRollback: function () {},
    extReload: function () { reloadEngine(); },
    extOpenPanel: function () {},
    extReturn: function () {},
    extLaunchNoname: function () { reloadEngine(); },
    extRoster: function () { return extRoster(); },
    extOnlineInfo: function () { return onlineInfo(); },
    extOnlineSetServer: function (url) { try { P.localStorage.setItem(LS_SERVER, String(url || '')); } catch (e) {} },
    extOnlineDiff: function (json) { return extOnlineDiff(json); },
    marketManifestUrl: function () { return MANIFEST_URL; },
    marketFetch: function () { marketFetch(); },
    marketDownload: function (url) { marketDownload(url); },
    marketCopy: function (text) { return marketCopy(text); },
    m30Status: function () { return ndStatus(); },
    m30SetCredentials: function (ak, sk) {
      ND.creds = { ak: String(ak || '').trim(), sk: String(sk || '').trim() };
      ndSaveCreds();
      emit('m30Status', JSON.parse(ndStatus()));
    },
    m30Connect: function () { ndConnect(); },
    m30CancelAuth: function () { ndCancel(); emit('m30Status', JSON.parse(ndStatus())); },
    m30Browse: function (dir, keyword, start) { ndBrowse(dir, keyword, start); },
    m30Download: function (itemsJson, clean) { ndDownload(itemsJson, clean); },
    m30Disconnect: function () { ndDisconnect(); },
    m30CleanCache: function () { ND.tmpBytes = 0; },
    m32AccountStatus: function () { return JSON.stringify(ACCT.info || { loggedIn: false }); },
    m32SignIn: function (u, p) { m32SignIn(u, p); },
    m32SignOut: function () { ACCT.session = null; ACCT.info = { loggedIn: false }; emit('m32Account', ACCT.info); },
    m32SaveSync: function () { m32SaveSync(); },
    m32ChatFetch: function (rk) { m32ChatFetch(rk); },
    m32ChatSend: function (rk, t) { m32ChatSend(rk, t); }
  };
  window.GeweishaBridge = api;

  /* 首次进入：异步读目录 → 推送状态 → 首屏从「无原生桥」切换为真实状态 */
  setTimeout(function () {
    refreshState().catch(function (e) { try { emit('error', null, '读取已安装扩展失败：' + errMsg(e)); } catch (x) {} });
  }, 60);
})();
