/* ============================================================================
 * 戈帷杀 · 纯鸿蒙 Capacitor 垫片（M44）
 * 构造 window.Capacitor.Plugins.Filesystem + CapacitorHttp，
 * 转发到 ArkWeb registerJavaScriptProxy 注入的 window.__gwNative。
 * 现有 geweisha_bridge.js / runtime.js / settings.html 零改动直接运行。
 * ============================================================================ */
(function () {
  'use strict';
  if (window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.Filesystem) return;
  if (!window.__gwNative) return;

  function call(method, args) {
    var raw = window.__gwNative.invoke(method, JSON.stringify(args || {}));
    var r = typeof raw === 'string' ? JSON.parse(raw) : raw;
    if (!r || !r.ok) throw new Error((r && r.error) || ('原生桥 ' + method + ' 调用失败'));
    return r.data;
  }

  var Filesystem = {
    readFile: async function (o) { return call('readFile', o); },
    writeFile: async function (o) { return call('writeFile', o); },
    appendFile: async function (o) { return call('appendFile', o); },
    mkdir: async function (o) { return call('mkdir', o); },
    readdir: async function (o) { return call('readdir', o); },
    stat: async function (o) { return call('stat', o); },
    rename: async function (o) { return call('rename', o); },
    deleteFile: async function (o) { return call('deleteFile', o); },
    rmdir: async function (o) { return call('rmdir', o); },
    getUri: async function (o) { return call('getUri', o); },
    getFreeSpace: async function (o) { return call('getFreeSpace', o); }
  };

  var seq = 1, pending = Object.create(null);
  window.__gwNativeCallback = function (id, json) {
    var p = pending[id];
    if (!p) return;
    delete pending[id];
    try {
      var r = typeof json === 'string' ? JSON.parse(json) : json;
      if (r && r.ok) p.resolve(r.data);
      else p.reject(new Error((r && r.error) || '原生异步调用失败'));
    } catch (e) { p.reject(e); }
  };

  function callAsync(method, args) {
    return new Promise(function (resolve, reject) {
      var id = 'cb_' + (seq++);
      pending[id] = { resolve: resolve, reject: reject };
      try { window.__gwNative.invokeAsync(method, JSON.stringify(args || {}), id); }
      catch (e) { delete pending[id]; reject(e); }
    });
  }

  var CapacitorHttp = {
    request: function (o) { return callAsync('httpRequest', o); }
  };

  window.Capacitor = {
    Plugins: { Filesystem: Filesystem, CapacitorHttp: CapacitorHttp },
    platform: 'harmonyos',
    isNativePlatform: function () { return true; },
    getPlatform: function () { return 'harmonyos'; }
  };
  window.__gwPlatform = 'harmonyos';
  window.__gwImportDir = function (uri) { return callAsync('importDir', { uri: uri }); };
})();
