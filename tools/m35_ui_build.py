#!/usr/bin/env python3
"""M35：合成「戈帷杀」大型游戏级扩展中心单文件 UI。

保留 M34 全部原生桥接与事件契约（91 个 DOM id + window.Geweisha.onExt），
通过末尾渲染覆盖层把导入库 / 探测结果 / 市场 / 网盘列表升级为商业游戏级卡片与快速查看。
"""
import json
import os
import re
import subprocess
import sys

ROOT = "/workspace"
INTEG = os.path.join(ROOT, "deploy", "geweisha-integration")
TPL = os.path.join(INTEG, "geweisha_settings.tpl.html")
JS = os.path.join(INTEG, "geweisha_settings.js")
OUT = os.path.join(INTEG, "geweisha_settings.html")
ANDROID_COPY = os.path.join(ROOT, "src", "android-build", "hall_assets", "m26_import", "index.html")

ENHANCE_JS = r"""
/* ==================== M35 · 商业大作级渲染覆盖层 ====================
   不改动上方任何原生桥接调用与事件处理；仅覆写四个渲染函数与快捷键。 */
(function () {
  const $ = id => document.getElementById(id);
  const put = (id, val) => { const el = $(id); if (el) el.innerHTML = val; };

  /* 已装扩展库：藏品卡网格，一键启停 / 删除，停用灰显 */
  window.refresh = function () {
    if (!B) { put('stat', '浏览器预览模式（无原生桥）'); return; }
    try {
      const d = JSON.parse(B.extState());
      const s = d.status || {}, list = d.list || [];
      const statLine = '已安装 <b>' + (s.installed || 0) + '</b> · 已启用 <b>' + (s.enabled || 0) + '</b> · 占用 <b>' + fmt(s.usedBytes) + '</b>';
      put('stat', statLine);
      put('hubStat', statLine);
      put('coreImportState', '已装 ' + (s.installed || 0) + ' 项');
      if ($('srcPreset')) $('srcPreset').textContent = d.preset
        ? ('已合入 ' + d.preset.keys + ' 键 / 键位 ' + d.preset.keybindCount + ' 项')
        : '随包自动识别设置预设';
      if ($('srcTarget')) $('srcTarget').textContent = '应用私有目录 noname/extension/ · 已安装 ' + (s.installed || 0) + ' 项';
      if ($('pickSavedDir')) $('pickSavedDir').disabled = !d.savedTree;
      if ($('dirHint')) $('dirHint').innerHTML = d.savedTree
        ? '已记住上次授权的文件夹：点「直接进」免选目录重新探测；也可「直接勾选扩展包文件」或重新选目录。'
        : '懒人包 APK / 扩展 ZIP / 设置预设均可直接勾选；文件夹请进入 <b>Download / 迁移2</b> 等具体子目录（系统隐私策略禁止授权手机根目录）。';
      if ($('presetInfo') && d.preset) {
        $('presetInfo').textContent = '设置预设已合入：' + d.preset.keys + ' 键 / 键位 ' + d.preset.keybindCount + ' 项 / 扩展清单 ' + d.preset.extensions + ' 项';
      }
      if (!list.length) { put('installedBox', '<div class="note">暂无已安装扩展。选择上方来源即可一键导入。</div>'); return; }
      let h = '<div class="ext-grid">';
      for (const e of list) {
        h += '<div class="ext-tile' + (e.enabled ? '' : ' off') + '">'
          + '<div class="et-head"><span class="et-name" title="' + esc(e.name) + '">' + esc(e.name) + '</span>'
          + '<span class="tag' + (e.enabled ? ' jade' : '') + '">' + (e.enabled ? '已启用' : '已停用') + '</span></div>'
          + '<div class="et-meta">' + fmt(e.bytes) + ' · ' + e.files + ' FILES</div>'
          + '<div class="et-act">'
          + '<button class="sm ' + (e.enabled ? '' : 'secondary') + '" data-en="' + esc(e.name) + '" data-on="' + (e.enabled ? '0' : '1') + '">' + (e.enabled ? '停用' : '启用') + '</button>'
          + '<button class="sm danger" data-del="' + esc(e.name) + '">删除</button>'
          + '</div></div>';
      }
      put('installedBox', h + '</div>');
    } catch (e) { put('stat', '状态读取失败：' + esc(e.message)); }
  };

  /* 探测结果：勾选卡，保留 .pick checkbox 与原安装按钮逻辑 */
  window.renderProbe = function (pr) {
    lastProbe = pr;
    if ($('srcPickName')) $('srcPickName').textContent = '已选来源 · ' + ((pr.items || []).length) + ' 个扩展' + (pr.prefix ? '（前缀 ' + pr.prefix + '）' : '');
    const items = pr.items || [];
    put('probeMeta', items.length ? ('识别 ' + items.length + ' 个 · 前缀 ' + (pr.prefix || '无')) : '');
    if (!pr.hasExtensionSection || !items.length) {
      put('probeBox', '<div class="warnbox">未发现 extension/&lt;名&gt;/extension.js：不是可导入的扩展包，未写入任何文件。</div>');
      put('probeActions', '');
      if ($('probeActions')) $('probeActions').style.display = 'none';
      return;
    }
    let h = '<div class="ext-grid">';
    for (const it of items) {
      h += '<label class="ext-tile" style="display:block;cursor:pointer">'
        + '<div class="et-head"><input type="checkbox" class="pick" value="' + esc(it.name) + '" ' + (it.hasEntry ? 'checked' : 'disabled') + '>'
        + '<span class="et-name" title="' + esc(it.name) + '">' + esc(it.name) + '</span>'
        + '<span class="tag' + (it.hasEntry ? ' jade' : ' danger') + '">' + (it.hasEntry ? '入口有效' : '无入口') + '</span></div>'
        + '<div class="et-meta">' + fmt(it.bytes) + ' · ' + it.files + ' FILES · ' + (it.installed ? '已安装 · 覆盖' : '新安装') + '</div>'
        + '</label>';
    }
    put('probeBox', h + '</div>');
    if ($('probeActions')) $('probeActions').style.display = 'flex';
  };

  /* 扩展市场：Steam 工坊式藏品网格卡 + 快速查看 */
  MK.qvIndex = -1;
  function qvIds() {
    const q = ($('marketSearch').value || '').trim().toLowerCase();
    const cat = MK.category || 'all';
    return ((MK.data && MK.data.items) || []).filter(it => {
      if (cat !== 'all' && !String([it.name, it.summary, it.category, it.tags].join(' ')).includes(cat)) return false;
      return !q || [it.name, it.id, it.license, it.summary, it.category].some(x => String(x || '').toLowerCase().includes(q));
    });
  }
  function qvOpen(idx) {
    const list = qvIds();
    if (!list.length) return;
    MK.qvIndex = (idx + list.length) % list.length;
    const it = list[MK.qvIndex];
    put('qvKicker', 'QUICK VIEW · ' + (MK.qvIndex + 1) + ' / ' + list.length + ' · ' + esc(it.author || 'COMMUNITY'));
    put('qvTitle', it.name);
    put('qvBody', marketDetailHtml(it));
    const mask = $('mkQuickView');
    if (mask) mask.classList.add('open');
  }
  function qvClose() { const m = $('mkQuickView'); if (m) m.classList.remove('open'); }
  window.marketRender = function () {
    const list = qvIds();
    if (!list.length) { put('marketList', '<div class="note" style="grid-column:1/-1">无匹配条目。</div>'); return; }
    let h = '';
    list.forEach((it, idx) => {
      const st = it.stats || {};
      const size = st.bytes != null ? fmt(st.bytes) : (it.releaseBytes ? fmt(it.releaseBytes) : '—');
      const cnt = st.characters != null ? (st.characters + ' 武将') : '统计未提供';
      h += '<article class="mk-card" data-mk-card="' + idx + '">'
        + '<div class="mk-band"><span>' + String(idx + 1).padStart(2, '0') + ' / WORKSHOP</span>'
        + '<span>' + (it.hasStats ? '<span class="tag jade">已预分析</span>' : '<span class="tag">清单收录</span>') + '</span></div>'
        + '<h3 title="' + esc(it.name) + '">' + esc(it.name) + '</h3>'
        + '<div class="mk-summary">' + esc(it.summary || '社区扩展内容，详情见快速查看。') + '</div>'
        + '<div class="mk-foot"><span>' + esc(size) + ' · ★' + (it.stars == null ? '—' : it.stars) + '</span>'
        + '<span>' + esc(it.license || '未标注') + '</span></div>'
        + '<button class="quick" data-mk-qv="' + idx + '" title="快速查看">⌕</button>'
        + '</article>';
    });
    if (MK.open.size) {
      const first = list.find(x => MK.open.has(x.id));
      if (first) h += '<div class="mk-detail-wrap">' + marketDetailHtml(first) + '</div>';
    }
    put('marketList', h);
  };
  /* 卡片点击打开快速查看；详情按钮/下载/复制保持原委托 */
  $('marketList').addEventListener('click', e => {
    const qv = e.target.closest('button[data-mk-qv]');
    if (qv) { e.stopPropagation(); qvOpen(Number(qv.dataset.mkQv)); return; }
    const card = e.target.closest('[data-mk-card]');
    if (card && !e.target.closest('button')) qvOpen(Number(card.dataset.mkCard));
  });
  $('mkQuickView').addEventListener('click', e => {
    const t = e.target.closest('button');
    if (!t) return;
    if (t.id === 'qvClose') qvClose();
    else if (t.id === 'qvPrev') qvOpen(MK.qvIndex - 1);
    else if (t.id === 'qvNext') qvOpen(MK.qvIndex + 1);
    else if (t.dataset.mkDl) {
      if (B && B.marketDownload) B.marketDownload(t.dataset.mkDl); else window.open(t.dataset.mkDl, '_blank');
      toast('已调起系统下载器；下载完成后回到「一键导入」安装');
    } else if (t.dataset.mkCopy) {
      const ok = (B && B.marketCopy) ? B.marketCopy(t.dataset.mkCopy) === 'ok' : false;
      toast(ok ? '已复制仓库地址：' + t.dataset.mkCopy : '复制失败：' + t.dataset.mkCopy, !ok);
    }
  });
  $('mkQuickView').addEventListener('click', e => { if (e.target.id === 'mkQuickView') qvClose(); });

  /* 网盘文件浏览：卡槽行，保留 .nd-pick 与 data-nd 契约 */
  window.m30ListAccept = function (d) {
    ND.busy = false;
    ND.dir = d.dir || '/'; ND.items = d.entries || []; $('m30Dir').value = ND.dir;
    $('m30ListMeta').textContent = '目录 ' + ND.dir + ' · ' + ND.items.length + ' 项' + (d.hasMore ? '（可继续浏览/搜索）' : '');
    let h = '';
    for (const it of ND.items) {
      const data = esc(JSON.stringify({ id: it.id, name: it.name, size: it.size, path: it.path }));
      const badge = it.dir ? '目录' : (it.kind === 'preset' ? '设置预设' : (it.kind === '7z' ? '7z（需解压）' : (it.importable ? it.kind.toUpperCase() : '非扩展包')));
      const canPick = !it.dir && (it.kind === 'zip' || it.kind === 'apk' || it.kind === 'preset');
      h += '<div class="nd-row">'
        + (it.dir ? '<button class="sm secondary" data-nd-dir="' + esc(it.path || it.name) + '">进入</button>'
                  : '<input type="checkbox" class="nd-pick" data-nd="' + data + '"' + (canPick ? '' : ' disabled') + '>')
        + '<span class="nm">' + (it.dir ? '<i class="dir-dot"></i>' : '') + esc(it.name) + '</span>'
        + '<span class="tag' + (canPick || it.dir ? ' jade' : '') + '">' + esc(badge) + '</span>'
        + '<span class="mono note">' + (it.size != null ? fmt(it.size) : '—') + '</span>'
        + '</div>';
    }
    put('m30List', h || '<div class="note">该目录为空。</div>');
    refreshM30Buttons();
    ndRefreshSum();
  };

  /* 市场清单就绪后联动首屏角标 */
  const origMarketAccept = window.marketAccept;
  window.marketAccept = function (data, fromCache) {
    origMarketAccept(data, fromCache);
    put('coreMarketState', (data.items || []).length + ' 仓已收录');
  };

  /* 游戏式快捷操作：1–6 分页 / ESC 关闭浮层或返回发现 / Q 快速查看 */
  document.addEventListener('keydown', e => {
    if (e.target && /^(INPUT|TEXTAREA)$/.test(e.target.tagName)) return;
    if (e.key === 'Escape') {
      if ($('mkQuickView') && $('mkQuickView').classList.contains('open')) qvClose();
      else switchPage('hub');
    } else if (e.key >= '1' && e.key <= '6') {
      const keys = ['hub', 'import', 'market', 'netdisk', 'rooms', 'cloud'];
      switchPage(keys[Number(e.key) - 1]);
    } else if ((e.key === 'q' || e.key === 'Q') && $('marketSearch')) {
      qvOpen(Math.max(0, MK.qvIndex));
    }
  });
})();
"""


def main():
    tpl = open(TPL, encoding="utf8").read()
    js = open(JS, encoding="utf8").read()
    combined = js + "\n" + ENHANCE_JS
    html = tpl.replace("/*__GEWEISHA_JS__*/", combined)
    if "/*__GEWEISHA_JS__*/" in html:
        raise SystemExit("模板占位符未替换")

    # 校验：原 JS 依赖的全部 DOM id 与额外新 id 都存在
    html_part = html[: html.index("<script>")]
    needed = set(re.findall(r"\$\('([^']+)'\)", js))
    have = set(re.findall(r'id="([^"]+)"', html_part))
    dynamic_ids = {"m30OpenAuth"}  # m30AuthShow() 运行时注入
    missing = sorted(needed - have - dynamic_ids)
    if missing:
        raise SystemExit("缺失 DOM id: " + ", ".join(missing))

    # 校验内联 JS 语法
    chk = subprocess.run(["node", "--check"], input=combined, text=True, capture_output=True)
    if chk.returncode != 0:
        raise SystemExit("JS 语法错误:\n" + chk.stderr)

    for p in (OUT, ANDROID_COPY):
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w", encoding="utf8") as f:
            f.write(html)

    print(json.dumps({
        "output": OUT,
        "androidCopy": ANDROID_COPY,
        "bytes": len(html.encode("utf8")),
        "domIdsVerified": len(needed),
        "jsSyntax": "PASS",
        "bridgeCalls": sorted(set(re.findall(r"\bB\.([A-Za-z0-9_]+)\b", js))),
        "onExtTypes": sorted(set(re.findall(r"t==='([a-zA-Z0-9_]+)'", js))),
    }, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
