import json, sys
from playwright.sync_api import sync_playwright

MOCK = r"""
(function(){
  var state = { list: [], status: { installed: 0, enabled: 0, usedBytes: 0, lastInstallAt: 0 } };
  var probe = { prefix: '30G手杀懒人包/', items: [
    { name: '十周年UI', files: 25488, bytes: 17160000000, hasEntry: true, installed: false },
    { name: '皮肤切换', files: 1812, bytes: 360000000, hasEntry: true, installed: false },
    { name: '缺入口', files: 3, bytes: 100, hasEntry: false, installed: false }
  ] };
  window.__mock = { calls: [], state: state };
  window.GeweishaBridge = {
    extState: function(){ return JSON.stringify(state); },
    extPickZip: function(){ window.__mock.calls.push('pick'); window.Geweisha.onExt({ type: 'probe', data: probe }); },
    extInstall: function(csv){
      window.__mock.calls.push('install:' + csv);
      window.Geweisha.onExt({ type: 'progress', data: { name: '皮肤切换', done: 100, total: 400, files: 1, totalFiles: 4 } });
      window.Geweisha.onExt({ type: 'progress', data: { name: '皮肤切换', done: 400, total: 400, files: 4, totalFiles: 4 } });
      var names = csv.split(',');
      var now = 1798740000000;
      state.list = names.map(function(n, i){
        var it = probe.items.filter(function(x){ return x.name === n; })[0] || { bytes: 0, files: 0 };
        return { name: n, source: 'yeyu.zip', installedAt: now, files: it.files, bytes: it.bytes, hasEntry: true, enabled: false, order: i, rollback: false };
      });
      state.status = { installed: state.list.length, enabled: 0, usedBytes: state.list.reduce(function(a,b){return a + b.bytes;}, 0), lastInstallAt: now };
      window.Geweisha.onExt({ type: 'done', data: { installed: names, skipped: [], failed: [], cancelled: false, bytesWritten: 400 } });
      window.Geweisha.onExt({ type: 'state', data: state });
    },
    extSetEnabled: function(name, on){
      window.__mock.calls.push('enable:' + name + ':' + on);
      state.list.forEach(function(e){ if(e.name === name) e.enabled = !!on; });
      state.status.enabled = state.list.filter(function(e){ return e.enabled; }).length;
      window.Geweisha.onExt({ type: 'state', data: state });
    },
    extMove: function(name, d){
      window.__mock.calls.push('move:' + name + ':' + d);
      var i = state.list.findIndex(function(e){ return e.name === name; });
      var j = i + d;
      if(i >= 0 && j >= 0 && j < state.list.length){
        var t = state.list[i]; state.list[i] = state.list[j]; state.list[j] = t;
      }
      window.Geweisha.onExt({ type: 'state', data: state });
    },
    extUninstall: function(name){
      window.__mock.calls.push('uninstall:' + name);
      state.list = state.list.filter(function(e){ return e.name !== name; });
      state.status.installed = state.list.length;
      state.status.enabled = state.list.filter(function(e){ return e.enabled; }).length;
      window.Geweisha.onExt({ type: 'state', data: state });
    },
    extRollback: function(name){ window.__mock.calls.push('rollback:' + name); },
    extCancel: function(){ window.__mock.calls.push('cancel'); },
    getCodexJson: function(){ return '[]'; },
    resourceCheck: function(){ return 'ok'; }
  };
})();
"""

with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page(viewport={"width": 2400, "height": 1080})
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.add_init_script(MOCK)
    pg.goto("http://127.0.0.1:8899/orig_guofeng/index.html", wait_until="load")
    pg.wait_for_timeout(800)

    # 打开更多 → 找到扩展管理
    pg.evaluate("""()=>{document.querySelectorAll('#stage1 .bb-item').forEach(a=>{if(a.textContent.indexOf('更多')>=0)a.click();});}""")
    pg.wait_for_timeout(300)
    found = pg.evaluate("""()=>{var g=document.querySelector('#stage2 .mp-grid');if(!g)return false;return Array.from(g.querySelectorAll('.g-item')).some(a=>a.textContent.indexOf('扩展管理')>=0);}""")
    print("more panel has ext entry:", found)
    pg.evaluate("""()=>{document.querySelectorAll('#stage2 .mp-grid .g-item').forEach(a=>{if(a.textContent.indexOf('扩展管理')>=0)a.click();});}""")
    pg.wait_for_timeout(400)
    print("stageExt visible:", pg.evaluate("()=>document.getElementById('stageExt').style.display"))
    print("status init:", pg.inner_text("#extStatus"))
    print("list empty text:", pg.inner_text("#extList")[:30])
    pg.screenshot(path="/workspace/docs/shots/v5/ext_empty_2400.png")

    # 选择 ZIP → 探测清单
    pg.click("#extPick")
    pg.wait_for_timeout(300)
    print("probe items:", pg.evaluate("()=>document.querySelectorAll('#extProbeList .ext-item').length"))
    print("probe sum:", pg.inner_text("#extProbeSum"))
    print("probe disabled count:", pg.evaluate("()=>document.querySelectorAll('#extProbeList .ext-check:disabled').length"))
    pg.screenshot(path="/workspace/docs/shots/v5/ext_probe_2400.png")

    # 全选 → 取消第三项（缺 extension.js 已 disabled）→ 安装
    pg.click("#extAll")
    pg.wait_for_timeout(200)
    sel = pg.evaluate("()=>Array.from(document.querySelectorAll('#extProbeList .ext-check')).map(c=>[c.getAttribute('data-ext-probe'),c.checked])")
    print("after select all:", sel)
    pg.click("#extInstall")
    pg.wait_for_timeout(400)
    print("calls:", pg.evaluate("()=>window.__mock.calls"))
    print("installed rows:", pg.evaluate("()=>document.querySelectorAll('#extList .ext-item').length"))
    print("status after:", pg.inner_text("#extStatus"))
    pg.screenshot(path="/workspace/docs/shots/v5/ext_installed_2400.png")

    # 启用第一个
    pg.evaluate("()=>document.querySelector('#extList [data-ext-act=toggle]').click()")
    pg.wait_for_timeout(250)
    print("toggle label:", pg.inner_text("#extList .ext-switch"))
    # 下移
    pg.evaluate("()=>document.querySelectorAll('#extList [data-ext-act=down]')[0].click()")
    pg.wait_for_timeout(200)
    print("order after move:", pg.evaluate("()=>Array.from(document.querySelectorAll('#extList .ext-name')).map(x=>x.textContent)"))
    # 删除需要两次点击
    pg.evaluate("()=>document.querySelector('#extList [data-ext-act=uninstall]').click()")
    pg.wait_for_timeout(150)
    print("del label first:", pg.inner_text("#extList [data-ext-act=uninstall]"))
    pg.evaluate("()=>document.querySelector('#extList [data-ext-act=uninstall]').click()")
    pg.wait_for_timeout(250)
    print("rows after delete:", pg.evaluate("()=>document.querySelectorAll('#extList .ext-item').length"))
    print("calls final:", pg.evaluate("()=>window.__mock.calls"))
    print("errors:", errs)
    b.close()
