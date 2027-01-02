const B = window.GeweishaBridge;
let lastProbe = null, busy = false;
const $ = id => document.getElementById(id);
function esc(s){return String(s==null?'':s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));}
function fmt(b){b=Number(b)||0;if(b>=1073741824)return (b/1073741824).toFixed(2)+' GB';if(b>=1048576)return (b/1048576).toFixed(1)+' MB';if(b>=1024)return (b/1024).toFixed(1)+' KB';return b+' B';}
function toast(msg, err){const t=$('toast');t.textContent=msg;t.className=err?'msg err':'msg';}

function refresh(){
  if(!B){$('stat').textContent='浏览器预览模式（无原生桥）';return;}
  try{
    const d=JSON.parse(B.extState());
    const s=d.status||{}, list=d.list||[];
    $('stat').innerHTML='已安装 <b>'+(s.installed||0)+'</b> · 已启用 <b>'+(s.enabled||0)+'</b> · 占用 <b>'+fmt(s.usedBytes)+'</b>';
    if($('srcPreset'))$('srcPreset').textContent=d.preset?('已合入 '+d.preset.keys+' 键 / 键位 '+d.preset.keybindCount+' 项'):'随包自动识别「无名杀 - 数据」base64 JSON';
    if($('srcTarget'))$('srcTarget').textContent='应用私有目录 noname/extension/ · 已安装 '+(s.installed||0)+' 项';
    if($('pickSavedDir'))$('pickSavedDir').disabled=!d.savedTree;
    if($('dirHint'))$('dirHint').innerHTML=d.savedTree
      ?'已记住上次授权的文件夹：点「直接进」免选目录重新探测；也可「直接勾选扩展包文件」或重新选目录。'
      :'夜雨懒人包 APK / 扩展 ZIP / 设置预设均可直接勾选；文件夹请进入 <b>Download / 迁移2</b> 等具体子目录（系统隐私策略禁止授权手机根目录 SLY-AL00）。';
    if(d.preset){
      $('presetInfo').textContent='设置预设已合入：'+d.preset.keys+' 键 / 键位 '+d.preset.keybindCount+' 项 / 扩展清单 '+d.preset.extensions+' 项';
    }
    if(!list.length){$('installedBox').textContent='暂无已安装扩展。';return;}
    let h='<table><tr><th>扩展</th><th>体积</th><th>文件数</th><th>启用</th><th>操作</th></tr>';
    for(const e of list){
      h+='<tr><td>'+esc(e.name)+'</td><td>'+fmt(e.bytes)+'</td><td>'+e.files+'</td><td>'+(e.enabled?'已启用':'停用')+'</td><td>'
        +'<button data-en="'+esc(e.name)+'" data-on="'+(e.enabled?'0':'1')+'">'+(e.enabled?'停用':'启用')+'</button> '
        +'<button data-del="'+esc(e.name)+'">删除</button></td></tr>';
    }
    $('installedBox').innerHTML=h+'</table>';
  }catch(e){$('stat').textContent='状态读取失败：'+e.message;}
}

/* ==================== M40 多源勾选批量导入 UI ==================== */
let lastBatch = null, batchBusy = false; const openSids = new Set(); let batchRows = [];
const KIND_LABEL = { apk: '懒人包 APK', zip: 'ZIP 包', dir: '文件夹', preset: '键位预设' };

function renderBatch(d) {
  lastBatch = d;
  const srcs = d.sources || [];
  $('srcPickName').textContent = srcs.length
    ? '待导入清单 · ' + srcs.length + ' 个来源' + (d.busy ? ' · 导入中' : '')
    : '未添加来源';
  $('bsSources').textContent = (d.selectedSources || 0) + ' / ' + srcs.length;
  $('bsExts').textContent = String(d.selectedExts || 0);
  $('bsDelta').textContent = fmt(d.deltaBytes || 0);
  if (d.freeKnown) {
    $('bsFree').textContent = fmt(d.freeBytes || 0) + (d.lackBytes > 0 ? '（缺 ' + fmt(d.lackBytes) + '）' : '');
    $('bsFree').className = 'bv ' + (d.lackBytes > 0 ? 'danger' : 'jade');
  } else {
    $('bsFree').textContent = '宿主未提供查询';
    $('bsFree').className = 'bv';
  }
  $('bsPresetMode').textContent = d.presetMode === 'overwrite' ? '覆盖（以预设为准）'
    : ('合入（保留本地' + (d.presetConflictKeys ? ' · ' + d.presetConflictKeys + ' 项冲突' : '') + '）');
  $('batchPresetModeBtn').textContent = '预设冲突：' + (d.presetMode === 'overwrite' ? '覆盖' : '合入');
  $('install').disabled = !!(d.busy || !d.selectedExts || d.lackBytes > 0);
  $('cancel').disabled = !d.busy;
  $('install').textContent = d.lackBytes > 0 ? ('空间不足，缺 ' + fmt(d.lackBytes)) : '开始批量导入';

  if (!srcs.length) {
    $('batchList').innerHTML = '<div class="batch-empty">尚未添加来源。点上方「添加来源」，或一键「夜雨整包预设」。</div>';
    return;
  }
  let h = '';
  for (const s of srcs) {
    const checked = (s.items || []).some(it => it.checked);
    const stTag = s.status === 'ready'
      ? '<span class="tag jade">解析完成</span>'
      : (s.status === 'parsing' ? '<span class="tag">解析中…</span>'
        : '<span class="tag danger">' + esc(s.error || '解析失败') + '</span>');
    const prio = '<span class="tag">' + esc(s.priorityLabel || '') + '</span>';
    const bodyTag = s.bodySkipped ? '<span class="tag jade">本体段已跳过，不覆盖官网本体</span>' : '';
    const kindTag = '<span class="tag">' + (KIND_LABEL[s.kind] || esc(s.kind)) + '</span>';
    h += '<div class="bsrc' + (checked ? ' selected' : '') + (s.status === 'ready' ? ' ready' : '') + (s.status === 'invalid' || s.status === 'error' ? ' invalid error' : '') + '" data-sid="' + esc(s.id) + '" draggable="true">'
      + '<div class="bsrc-head">'
      + '<input type="checkbox" class="bsrc-check" data-sid="' + esc(s.id) + '" ' + (checked ? 'checked' : '') + ' ' + (s.status === 'ready' ? '' : 'disabled') + '>'
      + '<span class="bsrc-seq">' + String(s.seq).padStart(2, '0') + '</span>'
      + '<span class="bsrc-name" title="' + esc(s.name) + '">' + esc(s.name) + '</span>'
      + kindTag + prio
      + '<span class="bsrc-meta">' + fmt(s.size) + ' · 落盘 +' + fmt(s.deltaBytes || 0) + '</span>'
      + stTag
      + '<div class="bsrc-acts">'
      + '<button class="sm" data-bup="' + esc(s.id) + '" title="上移执行顺序">↑</button>'
      + '<button class="sm" data-bdown="' + esc(s.id) + '" title="下移执行顺序">↓</button>'
      + '<button class="sm" data-btoggle="' + esc(s.id) + '">' + (s._open ? '收起' : '展开') + '</button>'
      + '<button class="sm danger" data-bdel="' + esc(s.id) + '">移除</button>'
      + '</div></div>'
      + '<div class="bsrc-body' + (s._open ? ' open' : '') + '">'
      + '<div class="bsrc-status">' + bodyTag
      + (s.bodySegments && s.bodySegments.length ? '<span class="bsrc-meta">剔除段：' + esc(s.bodySegments.slice(0, 6).join(' / ')) + '</span>' : '')
      + (s.items.length > 4 ? '<span class="bsrc-meta">共 ' + s.items.length + ' 项</span>' : '') + '</div>'
      + '<div class="bitems">';
    for (const it of s.items) {
      const desc = it.key === 'preset'
        ? '键位与设置预设 · 自动合入'
        : fmt(it.bytes) + ' · ' + it.files + ' 文件 · ' + (it.hasEntry ? 'extension.js ✓' : '增量补充文件');
      const tag = it.coveredBy
        ? '<span class="tag cinnabar">已被后续包覆盖</span>'
        : (it.autoMerge ? '<span class="tag jade">自动合入</span>'
          : (it.installed ? '<span class="tag">覆盖已装</span>' : '<span class="tag jade">新安装</span>'));
      h += '<label class="bitem' + (it.checked ? ' on' : '') + (it.coveredBy ? ' covered' : '') + '">'
        + '<input type="checkbox" class="bitem-check" data-sid="' + esc(s.id) + '" data-key="' + esc(it.key) + '" '
        + (it.checked ? 'checked' : '') + ' ' + (!it.coveredBy && s.status === 'ready' ? '' : 'disabled') + '>'
        + '<span class="bi-name" title="' + esc(it.name) + '">' + esc(it.name) + '</span>'
        + '<span class="bi-meta">' + esc(desc) + '</span>' + tag + '</label>';
    }
    h += '</div>';
    if ((s.coverage || []).length) {
      h += '<div class="bcover">冲突合并：' + s.coverage.map(c => esc(c.name) + ' ← ' + esc(c.overwrites)).join('；') + '</div>';
    }
    h += '</div></div>';
  }
  $('batchList').innerHTML = h;
  const retry = (d.results || []).some(r => r.status === 'failed');
  $('batchRetry').style.display = retry && !d.busy ? '' : 'none';
}

function chainStep(n) {
  const ch = $('batchChain').querySelectorAll('.ch');
  ch.forEach((el, i) => el.classList.toggle('on', i < n));
}

function renderBatchResults(rows) {
  if (!rows || !rows.length) { $('batchResults').innerHTML = ''; return; }
  let h = '<div class="note" style="margin-bottom:6px">执行清单（单包失败不回滚已成功包）</div>';
  for (const r of rows) {
    const cls = r.status === 'done' ? 'jade' : (r.status === 'failed' ? 'danger' : '');
    h += '<div class="bsrc-status"><span class="tag ' + cls + '">'
      + (r.status === 'done' ? '已完成' : r.status === 'failed' ? '失败' : '已跳过') + '</span>'
      + '<span>' + esc(r.name) + '</span>'
      + '<span class="bsrc-meta">' + ((r.installed || []).length ? esc((r.installed || []).join('、')) : esc(r.error || ''))
      + (r.files ? ' · 落盘 '+r.files+' 文件 / 去重 '+r.dedupHits+' / 剔除本体 '+r.bodySkipped+' / '+(r.elapsedMs/1000).toFixed(1)+'s' : '') + '</span></div>';
  }
  $('batchResults').innerHTML = h;
}

function renderProbe(pr){
  lastProbe=pr;
  if($('srcPickName'))$('srcPickName').textContent='已选来源 · '+((pr.items||[]).length)+' 个扩展'+(pr.prefix?'（前缀 '+pr.prefix+'）':'');
  const items=pr.items||[];
  $('probeMeta').textContent=items.length?'（识别 '+items.length+' 个 · 前缀 '+(pr.prefix||'无')+'）':'';
  if(!pr.hasExtensionSection||!items.length){$('probeBox').textContent='未发现 extension/<名>/extension.js：不是无名杀扩展包，未写入任何文件。';$('probeActions').style.display='none';return;}
  let h='<table><tr><th></th><th>扩展</th><th>体积</th><th>文件数</th><th>入口</th><th>状态</th></tr>';
  for(const it of items){
    h+='<tr><td><input type="checkbox" class="pick" value="'+esc(it.name)+'" '+(it.hasEntry?'checked':'disabled')+'></td>'
      +'<td>'+esc(it.name)+'</td><td>'+fmt(it.bytes)+'</td><td>'+it.files+'</td>'
      +'<td>'+(it.hasEntry?'✓':'✗')+'</td><td>'+(it.installed?'已安装·覆盖':'新安装')+'</td></tr>';
  }
  $('probeBox').innerHTML=h+'</table>';
  $('probeActions').style.display='flex';
}

window.Geweisha = {
  onExt(ev){
    const t=ev.type||'', d=ev.data||{};
    if(t.startsWith('batch')){
      if(t==='batchChange'){renderBatch(d);refresh();if(!batchBusy&&d.freeKnown&&d.lackBytes>0)toast('空间不足：预计落盘 '+fmt(d.deltaBytes)+'，剩余 '+fmt(d.freeBytes)+'，缺 '+fmt(d.lackBytes),true);}
      else if(t==='batchHint'){toast(d.message||'');}
      else if(t==='batchRun'){batchBusy=true;batchRows=[];chainStep(2);$('cancel').disabled=false;$('progressWrap').style.display='block';$('progressText').textContent='逐包处理 '+d.index+' / '+d.total+'：'+d.name;$('progressBar').style.width=Math.round((d.index-1)/d.total*100)+'%';}
      else if(t==='batchProgress'){
        batchBusy=true;
        const ph=d.phase||'处理中';
        const idx={'读取中央目录':1,'剔除本体段':3,'抽取 extension/':3,'冲突合并':4,'合入键位预设':5,'原子生效':6}[ph]||3;
        chainStep(idx);
        const pct=d.total?Math.min(100,Math.round((d.done||0)/(d.total||1)*100)):0;
        $('progressText').textContent=ph+' · '+(d.name?d.name+' · ':'')+(d.source||'')+' · '+pct+'%';
        $('progressBar').style.width=pct+'%';
      }
      else if(t==='batchResult'){batchRows.push(d);renderBatchResults(batchRows);}
      else if(t==='batchSpaceError'){toast('空间不足，未开始写入：需 '+fmt(d.need)+'，剩余 '+fmt(d.free)+'，缺 '+fmt(d.lack),true);}
      else if(t==='batchDone'){
        batchBusy=false;chainStep(6);$('cancel').disabled=true;$('progressBar').style.width='100%';
        const ok=(d.results||[]).filter(r=>r.status==='done');
        const fail=(d.results||[]).filter(r=>r.status==='failed');
        batchRows=d.results||[];renderBatchResults(batchRows);
        if(d.report){
          const r=d.report;
          $('pfImport').textContent='导入报告：'+r.sources+' 包 / '+r.files+' 文件 / 去重 '+r.dedupHits+' / 剔除本体 '+r.bodySkipped+' / '+Math.round(r.elapsedMs/1000)+'s';
          $('pfLastImport').textContent='上次导入：'+r.sources+' 包、'+r.files+' 文件落盘、去重命中 '+r.dedupHits+'、剔除本体段 '+r.bodySkipped+'、耗时 '+(r.elapsedMs/1000).toFixed(1)+'s。真机请用 Perfetto 抓启动与帧率、adb shell dumpsys meminfo 取内存峰值。';
          toast('导入完成：'+r.sources+' 包 / '+r.files+' 文件 / 去重 '+r.dedupHits+' / 剔除本体 '+r.bodySkipped+' / '+(r.elapsedMs/1000).toFixed(1)+'s');
        }
        else if(d.canceled)toast('已取消并清理 .tmp_* 暂存，零残留',true);
        else if(fail.length)toast('批量导入部分完成：成功 '+ok.length+' 项，失败 '+fail.length+' 项，可点「重试失败项」',true);
        else toast('批量导入完成：'+ok.length+' 个来源生效，本体段未改动；正在重载引擎…');
        refreshPerf();
        setTimeout(()=>{$('progressWrap').style.display='none';},1600);
      }
      else if(t==='batchRollback'){toast('已回退「'+d.name+'」到覆盖前备份');refresh();}
      return;
    }
    if(t==='perfStatus'){renderPerf(typeof d==='string'?JSON.parse(d):d);return;}
    else if(t==='upStatus'){renderUp(typeof d==='string'?JSON.parse(d):d);return;}
    else if(t==='publicStatus'){renderPublicStatus(typeof d==='string'?JSON.parse(d):d);return;}
    else if(t==='overlayStatus'){renderOverlayStatus(typeof d==='string'?JSON.parse(d):d);return;}
    else if(t==='perfTier'){refreshPerf();toast('已切换为「'+d.label+'」：只改 activation.json 与挂载，原文件不动');return;}
    else if(t==='perfGovernance'){refreshPerf();return;}
    else if(t==='perfCache'){refreshPerf();return;}
    else if(t==='perfMigrate'){renderMigrate(d);return;}
    if(t==='probe'){renderProbe(d);toast('探测完成：'+(d.items||[]).length+' 个扩展');}
    else if(t==='preset'){toast('设置预设已识别：'+d.keyCount+' 键 / 键位 '+d.keybindCount+' 项');refresh();}
    else if(t==='progress'){
      if(!busy){busy=true;$('cancel').disabled=false;$('progressWrap').style.display='block';$('install').disabled=true;}
      const pct=d.total?Math.min(100,Math.round(d.done/d.total*100)):0;
      const phase=d.total&&d.done>=d.total?'导入完成':(d.files>0?'合入键位并原子写入':(d.done>0?'抽取 extension/':'读取中央目录'));
      $('progressText').textContent=phase+' · '+d.name+' '+pct+'%（'+fmt(d.done)+' / '+fmt(d.total)+'）';
      $('progressBar').style.width=pct+'%';
    }
    else if(t==='done'){
      busy=false;$('cancel').disabled=true;$('install').disabled=false;$('progressWrap').style.display='none';
      const names=(d.installed||[]).join('、');
      toast('导入完成：'+(names||'无')+'；UI 扩展已默认启用，正在重载引擎…');
      refresh();
    }
    else if(t==='state'){refresh();}
    else if(t==='reloaded'){toast('引擎已重载，夜雨形态与键位生效');}
    else if(t==='market'){try{marketAccept(typeof d==='string'?JSON.parse(d):d);}catch(e){toast('清单解析失败：'+e.message,true);}}
    else if(t==='marketError'){toast('清单拉取失败，已显示本地缓存（若有）',true);}
    else if(t==='m30Status'||t==='m30Connected'){m30StatusAccept(typeof d==='string'?JSON.parse(d):d);ndRefreshSum();}
    else if(t==='m30Auth'){m30AuthShow(d);}
    else if(t==='m30List'){m30ListAccept(d);}
    else if(t==='m30Progress'){m30Progress(d);}
    else if(t==='m30Downloaded'){ND.busy=false;refreshM30Buttons();$('m30ProgBar').style.width='100%';toast('网盘文件已下载到本机私有目录：'+(d||[]).length+' 个');}
    else if(t==='m30Ready'){toast('网盘文件已衔接批量导入器：'+d.name+'，请在「待导入清单」勾选并点「开始批量导入」');}
    else if(t==='m30Probe'){ND.busy=false;refreshM30Buttons();renderProbe(d);toast('网盘扩展包探测完成：'+(d.items||[]).length+' 个扩展');}
    else if(t==='m30Preset'){toast('网盘设置预设已合入键位：'+d.keyCount+' 键 / 键位 '+d.keybindCount+' 项');refresh();}
    else if(t==='m32Account'){renderAccount(typeof d==='string'?JSON.parse(d):d);}
    else if(t==='m32AccountError'||t==='m32ChatError'){
      const m=typeof d==='string'?JSON.parse(d):d;toast(typeof m==='string'?m:'云端操作失败',true);
    }
    else if(t==='m32Synced'){toast('云存档已同步到 CloudBase');}
    else if(t==='m32Chat'){renderChat(typeof d==='string'?JSON.parse(d):d);}
    else if(t==='m30Error'){
      ND.busy=false;refreshM30Buttons();
      let msg=d;try{msg=typeof d==='string'?JSON.parse(d):d;}catch(e){}
      toast(typeof msg==='string'?msg:(msg&&msg.message||'网盘操作失败'),true);
    }
    else if(t==='error'){busy=false;$('install').disabled=false;$('progressWrap').style.display='none';toast(ev.message||'导入失败',true);}
  },
  onReturn(){refresh();}
};

$('pickZip').onclick=()=>B&&B.extBatchAdd('apk');
$('pickDir').onclick=()=>B&&B.extBatchAdd('dir');
$('pickSavedDir').onclick=()=>B&&B.extProbeSavedDir();
$('pickFiles').onclick=()=>B&&B.extBatchAdd('zip');
$('pickPreset').onclick=()=>B&&B.extBatchAdd('preset');
$('batchPresetBtn').onclick=()=>{if(B)B.extBatchPreset();toast('夜雨整包预设：按基础 → 全量 → 更新 → 键位排序');};
$('batchClearBtn').onclick=()=>{if(!B)return;(lastBatch&&lastBatch.sources||[]).forEach(s=>B.extBatchRemove(s.id));batchRows=[];renderBatchResults([]);};
$('batchPresetModeBtn').onclick=()=>{
  const next=(lastBatch&&lastBatch.presetMode==='overwrite')?'merge':'overwrite';
  if(B)B.extBatchPresetMode(next);
  toast(next==='overwrite'?'预设冲突将覆盖本地键位':'预设冲突默认合入，保留本地已有键位');
};
$('reload').onclick=()=>B&&B.extReload();
$('all').onclick=()=>{(lastBatch&&lastBatch.sources||[]).forEach(s=>B&&B.extBatchToggleSource(s.id,true));};
$('none').onclick=()=>{(lastBatch&&lastBatch.sources||[]).forEach(s=>B&&B.extBatchToggleSource(s.id,false));};
$('install').onclick=()=>{
  if(!B||!lastBatch||!lastBatch.selectedExts){toast('请先勾选至少一个扩展或预设',true);return;}
  chainStep(1);toast('开始批量导入：预计落盘 '+fmt(lastBatch.deltaBytes)+'…');
  B.extBatchStart();
};
$('batchRetry').onclick=()=>{chainStep(1);B&&B.extBatchRetryFailed();};
$('cancel').onclick=()=>{B&&B.extBatchCancel();toast('正在取消并清理暂存…');};
$('batchList').addEventListener('change',e=>{
  const t=e.target;
  if(t.classList.contains('bsrc-check'))B&&B.extBatchToggleSource(t.dataset.sid,t.checked);
  else if(t.classList.contains('bitem-check'))B&&B.extBatchToggle(t.dataset.sid,t.dataset.key,t.checked);
});
$('batchList').addEventListener('click',e=>{
  const b=e.target.closest('button');if(!b||!B)return;
  if(b.dataset.bdel)B.extBatchRemove(b.dataset.bdel);
  else if(b.dataset.bup)B.extBatchMove(b.dataset.bup,-1);
  else if(b.dataset.bdown)B.extBatchMove(b.dataset.bdown,1);
  else if(b.dataset.btoggle){
    const s=(lastBatch&&lastBatch.sources||[]).find(x=>x.id===b.dataset.btoggle);
    if(s){if(openSids.has(s.id))openSids.delete(s.id);else openSids.add(s.id);renderBatch(lastBatch);}
  }
});
let dragSid='';
$('batchList').addEventListener('dragstart',e=>{const row=e.target.closest('.bsrc');if(!row)return;dragSid=row.dataset.sid;row.classList.add('dragging');});
$('batchList').addEventListener('dragend',e=>{const row=e.target.closest('.bsrc');if(row)row.classList.remove('dragging');dragSid='';});
$('batchList').addEventListener('dragover',e=>{if(dragSid)e.preventDefault();});
$('batchList').addEventListener('drop',e=>{
  const row=e.target.closest('.bsrc');if(!row||!dragSid||!B)return;e.preventDefault();
  B.extBatchReorder(dragSid,row.dataset.sid);dragSid='';
});
$('installedBox').addEventListener('click',e=>{
  const b=e.target.closest('button');if(!b)return;
  if(b.dataset.en)B.extSetEnabled(b.dataset.en,b.dataset.on==='1');
  if(b.dataset.del&&confirm('确认删除扩展「'+b.dataset.del+'」？'))B.extUninstall(b.dataset.del);
});

/* ================= M27 好友同局联机（官方 WebSocket 协议） ================= */
const ON = {
  ws:null, wsid:'', key:'', roomKey:'', seat:'', roster:[], peers:new Map(), hb:null, server:'',
};
const DEFAULT_ADDR = 'wss://noname-server-377465-6-1564448086.sh.run.tcloudbase.com/';
function wsUrl(input){
  let s=String(input||'').normalize('NFKC').replace(/\s+/g,'');
  if(!s)return null;
  let href;
  const m=/^([a-zA-Z][a-zA-Z0-9+.-]*):\/\//.exec(s);
  if(m){
    const p=m[1].toLowerCase(), rest=s.slice(m[0].length);
    if(p==='http')href='ws://'+rest;
    else if(p==='https')href='wss://'+rest;
    else if(p==='ws'||p==='wss')href=p+'://'+rest;
    else return null;
  }else href='wss://'+s;
  try{const u=new URL(href);if(u.protocol!=='ws:'&&u.protocol!=='wss:')return null;return u.href;}
  catch{return null;}
}
function onlineSend(arr){
  if(ON.ws&&ON.ws.readyState===1){ON.ws.send(JSON.stringify(arr));return true;}
  return false;
}
function refreshRoster(){
  ON.roster = (B&&B.extRoster)?JSON.parse(B.extRoster()||'[]'):[];
  const txt=ON.roster.length?ON.roster.map(x=>x.name+'@'+x.version+(x.kind==='cosmetic'?'（外观）':'')).join('、'):'（未导入扩展，纯本体武将）';
  $('localRoster').textContent=txt;
  return ON.roster;
}
function cosmeticName(n){
  const s=String(n||'').toLowerCase();
  return /皮肤|语音|音效|立绘|背景|主题|外观|skin|voice|audio|bgm|sound|theme|ui/.test(s);
}
function jsDiff(local,remote){
  const lm=new Map((local||[]).map(x=>[x.name,x])), rm=new Map((remote||[]).map(x=>[x.name,x]));
  const onlyLocal=[],onlyRemote=[],ver=[],ignored=[];let warn=false;
  for(const [n,l] of lm){
    const r=rm.get(n);
    if(!r){ if(cosmeticName(n))ignored.push(n); else {onlyLocal.push(n+'@'+l.version);warn=true;} }
    else if(!cosmeticName(n)){ if(l.version!==r.version){ver.push(n+'（本地 '+l.version+' / 对方 '+r.version+'）');warn=true;} }
    else ignored.push(n);
  }
  for(const [n,r] of rm)if(!lm.has(n)){if(cosmeticName(n))ignored.push(n);else{onlyRemote.push(n+'@'+r.version);warn=true;}}
  let message='';
  if(warn){
    message='双方扩展不同，武将可能无法互选';
    if(onlyLocal.length)message+='\n仅本端有：'+onlyLocal.join('、');
    if(onlyRemote.length)message+='\n仅对方有：'+onlyRemote.join('、');
    if(ver.length)message+='\n版本不同：'+ver.join('、');
  }
  return {warn,message,onlyLocal,onlyRemote,versionMismatch:ver,ignoredCosmetic:ignored};
}
function renderCompat(diff,peerRoster){
  const w=$('compatWarn'), ok=$('compatOk');
  if(diff&&diff.warn){
    w.style.display='block';w.textContent='⚠ '+diff.message;ok.style.display='none';
  }else{
    w.style.display='none';
    ok.style.display='block';
    ok.textContent='✓ 双方武将/规则扩展一致'+(diff&&diff.ignoredCosmetic&&diff.ignoredCosmetic.length?'（已忽略皮肤/语音差异：'+diff.ignoredCosmetic.map(x=>typeof x==='string'?x:x.name).join('、')+'）':'');
  }
  if(peerRoster)$('peerRoster').textContent='对端清单：'+peerRoster.map(x=>x.name+'@'+x.version+(cosmeticName(x.name)?'（外观）':'')).join('、')||'对端清单：（无扩展）';
}
function renderRooms(list){
  const box=$('roomsBox');
  if(!list||!list.length){box.textContent='当前无房间。';return;}
  let h='房间列表（点房号加入）：<br>';
  for(const r of list){
    if(r==='server'||!Array.isArray(r))continue;
    const [nick,avatar,cfg,count,key]=r;
    h+='<button data-room="'+esc(key)+'" style="margin:3px 4px 0 0;padding:5px 10px;font-size:12px">'+esc(key)+' · '+esc(nick)+' · '+count+'/'+(cfg&&cfg.number?cfg.number:8)+' 座</button>';
  }
  box.innerHTML=h;
}
$('roomsBox').addEventListener('click',e=>{
  const b=e.target.closest('button[data-room]');if(!b)return;
  $('joinCode').value=b.dataset.room;
  if(ON.ws&&ON.ws.readyState===1)doJoin();
});
function publishRoster(roomKey){
  if(!roomKey||!onlineSend(['server','extRoster',roomKey,refreshRoster()]))return;
}
function onSocketMessage(ev){
  const raw=ev.data;
  if(raw==='heartbeat'){if(ON.ws)ON.ws.send('heartbeat');return;}
  let m;try{m=JSON.parse(raw);}catch{return;}
  if(!Array.isArray(m))return;
  const t=m[0];
  if(t==='roomlist'){
    ON.wsid=m[4];
    renderRooms(m[1]||[]);
    onlineSend(['server','key',[ON.key,'1.11.7']]);
    onlineSend(['server','changeAvatar',$('onlineNick').value.trim()||'戈帷玩家','caocao']);
    if(ON.roomKey)publishRoster(ON.roomKey);
    $('onlineStat').innerHTML='已连接 <b>'+esc(ON.server)+'</b> · 服务端 ID '+esc(ON.wsid);
  }else if(t==='updaterooms'){
    renderRooms(m[1]||[]);
  }else if(t==='createroom'){
    ON.roomKey=m[1];ON.seat='房主';
    onlineSend(['server','config',{mode:'identity',number:8,gameStarted:false}]);
    publishRoster(ON.roomKey);
    $('roomInfo').innerHTML='<b>房号：'+esc(ON.roomKey)+'</b> · 座位：房主（最多 8 人）· 把房号发给好友，双方用同一服务端地址进入。';
    if(typeof renderAccount==='function')renderAccount(ACCT);
    toast('建房成功，房号 '+ON.roomKey);
  }else if(t==='onconnection'){
    ON.seat='房间成员';
    publishRoster(ON.roomKey);
    toast('好友已加入房间，正在比对扩展…');
  }else if(t==='extRoster'){
    const peerRoster=m[3]||[];
    let diff;
    if(B&&B.extOnlineDiff)diff=JSON.parse(B.extOnlineDiff(JSON.stringify(peerRoster)));
    else diff=jsDiff(ON.roster,peerRoster);
    renderCompat(diff,peerRoster);
    if(diff.warn)toast('⚠ '+diff.message,true);
  }else if(t==='denied'){
    toast('服务端拒绝：'+String(m[1]||''),true);
  }else if(t==='enterroomfailed'){
    toast('加入失败：房号不存在或已开局',true);
  }else if(t==='selfclose'){
    toast('房主断开，房间已关闭',true);
  }
}
function doConnect(){
  const url=wsUrl($('onlineAddr').value||DEFAULT_ADDR);
  if(!url){toast('联机地址无效，请输入 wss:// 或 ws:// 地址',true);return;}
  ON.server=url;
  if(B&&B.extOnlineSetServer)B.extOnlineSetServer(url);
  try{
    if(ON.ws){ON.ws._manual=true;ON.ws.close();}
    const ws=new WebSocket(url);
    ON.ws=ws;
    ws.onopen=()=>{
      clearInterval(ON.hb);
      ON.hb=setInterval(()=>{if(ws.readyState===1)ws.send('heartbeat');},55000);
      $('onlineConnect').disabled=true;$('onlineDisconnect').disabled=false;
      $('onlineCreate').disabled=false;$('onlineJoin').disabled=false;
      toast('已连接 '+url);
    };
    ws.onmessage=onSocketMessage;
    ws.onerror=()=>toast('连接失败：请确认 CloudBase 云托管服务正常且地址正确',true);
    ws.onclose=()=>{
      clearInterval(ON.hb);
      ON.ws=null;ON.roomKey='';
      $('onlineConnect').disabled=false;$('onlineDisconnect').disabled=true;
      $('onlineCreate').disabled=true;$('onlineJoin').disabled=true;
      if(!ws._manual)toast('联机连接已断开');
    };
  }catch(e){toast('无法创建 WebSocket：'+e.message,true);}
}
function doCreate(){
  if(!onlineSend(['server','create',ON.key,$('onlineNick').value.trim()||'戈帷玩家','caocao'])){
    toast('请先连接服务端',true);return;
  }
}
function doJoin(){
  const code=$('joinCode').value.trim();
  if(!code){toast('请输入房号',true);return;}
  if(!onlineSend(['server','enter',code,$('onlineNick').value.trim()||'戈帷玩家','caocao'])){
    toast('请先连接服务端',true);return;
  }
  ON.roomKey=code;ON.seat='房间成员';
  publishRoster(code);
  $('roomInfo').innerHTML='<b>房号：'+esc(code)+'</b> · 座位：房间成员 · 等待房主开局…';
  if(typeof renderAccount==='function')renderAccount(ACCT);
}
$('onlineConnect').onclick=doConnect;
$('onlineDisconnect').onclick=()=>{if(ON.ws){ON.ws._manual=true;ON.ws.close();}};
$('onlineCreate').onclick=doCreate;
$('onlineJoin').onclick=doJoin;
$('onlineLaunch').onclick=()=>B&&B.extLaunchNoname&&B.extLaunchNoname();

(function initOnline(){
  let info={};
  try{info=B&&B.extOnlineInfo?JSON.parse(B.extOnlineInfo()):{};}catch{}
  ON.key=info.onlineKey||('gw'+Math.random().toString(36).slice(2,14));
  ON.server=info.server||DEFAULT_ADDR;
  $('onlineAddr').value=ON.server;
  $('onlineLaunch').disabled=!(info.bodyInstalled);
  if(!info.bodyInstalled)$('roomInfo').innerHTML+='<br><span style="color:#e07b6d">未检测到无名杀本体 v1.11.7，选将对牌需先安装本体。</span>';
  refreshRoster();
})();
/* ================= M29 扩展市场：后台预分析 + 折叠详情 ================= */
const MK = {
  cacheKey:'geweisha_market_manifest_v1', ttl:30*60*1000,
  data:null, open:new Set(), category:'all',
  fallback:'https://af87faa5b813cc9b7.app.workbuddy.host/market_manifest.json?sharecode=ZHPO33QJMH'
};
function marketCacheRead(){
  try{
    const s=localStorage.getItem(MK.cacheKey);if(!s)return null;
    const o=JSON.parse(s);
    return (o&&o.data&&Date.now()-o.ts<MK.ttl)?o:null;
  }catch{return null;}
}
function marketCacheWrite(data){
  try{localStorage.setItem(MK.cacheKey,JSON.stringify({ts:Date.now(),version:data.manifestVersion,data}));}catch{}
}
function marketLoad(force){
  if(!force){const c=marketCacheRead();if(c&&c.data){marketAccept(c.data,true);return;}}
  if(B&&B.marketFetch){B.marketFetch();return;}
  const primary=(B&&B.marketManifestUrl)?B.marketManifestUrl():'https://raw.githubusercontent.com/AYK521-1314/geweisha/main/m15_site/market_manifest.json';
  fetch(primary).then(r=>{if(!r.ok)throw new Error('HTTP '+r.status);return r.json();})
    .then(d=>marketAccept(d,false))
    .catch(()=>fetch(MK.fallback).then(r=>r.json()).then(d=>marketAccept(d,false)))
    .catch(e=>toast('扩展市场清单读取失败：'+e.message,true));
}
function marketAccept(data,fromCache){
  if(!data||!Array.isArray(data.items))return;
  const oldVer=MK.data&&MK.data.manifestVersion;
  MK.data=data;
  if(!fromCache)marketCacheWrite(data);
  const dates=[...new Set(data.items.map(x=>x.scanDate).filter(Boolean))].sort();
  $('marketMeta').innerHTML='清单版本 <b>'+esc(data.manifestVersion||'—')+'</b> · 生成 <b>'+esc(data.generatedAt||'—')+'</b> · 统计日期 <b>'+esc(dates.slice(-1)[0]||'—')+'</b> · 条目 <b>'+data.items.length+'</b> · 缓存 <b>'+(data.cacheTtlMinutes||30)+'</b> 分钟'+(fromCache?'（本地缓存）':(oldVer&&oldVer!==data.manifestVersion?'（已更新）':''));
  marketRender();
  if(!fromCache&&oldVer&&oldVer!==data.manifestVersion)toast('扩展市场清单已更新至 '+data.manifestVersion);
}
function shareBar(c){
  const pct=Math.max(0,Math.min(100,Number(c.percent)||0));
  return '<div class="mk-share"><span style="min-width:64px">'+esc(c.name)+'</span><i style="width:'+(pct*2.4)+'px"></i><span>'+pct+'% · '+fmt(c.bytes)+'</span></div>';
}
function marketDetailHtml(it){
  const st=it.stats||{};
  let h='<div class="mk-detail'+(MK.open.has(it.id)?' open':'')+'" data-detail="'+esc(it.id)+'">';
  h+='<div class="mk-sec"><h3>内容统计</h3>';
  if(it.hasStats&&st.files!=null){
    h+='<div class="mk-kv">武将 <b>'+st.characters+'</b> 名 · 皮肤/立绘 <b>'+st.skins+'</b> 款 · 语音 <b>'+st.voices+'</b> 条'
      +' · 骨骼动画 <b>'+(st.skeletonAnimations?st.skeletonAnimations.pairedSets:0)+'</b> 套'
      +' · 字体 <b>'+st.fonts+'</b> 套<br>扩展名 <b>'+esc(st.extensionName||it.name)+'</b> · 解压体积 <b>'+fmt(st.bytes)+'</b> · 文件 <b>'+st.files+'</b> 个'
      +(st.nonameVersion&&st.nonameVersion!=='包元数据未声明'?' · 适配版本 <b>'+esc(st.nonameVersion)+'</b>':'')+'</div>';
    if(st.voiceFormats&&Object.keys(st.voiceFormats).length)h+='<div class="mk-kv">语音格式：'+esc(Object.entries(st.voiceFormats).map(([k,v])=>k+' '+v).join('、'))+'</div>';
    if(st.categoryShare&&st.categoryShare.length)h+='<div style="margin-top:6px">'+st.categoryShare.map(shareBar).join('')+'</div>';
  }else{
    h+='<div class="mk-kv"><b>暂无内容统计</b> · '+esc(it.statsStatus||'未提供打包内容统计')+'</div>';
    h+='<div class="mk-kv">README 摘要：'+esc(it.summary||'未提供 README 摘要')+'</div>';
  }
  if(it.factLine)h+='<div class="mk-fact">'+esc(it.factLine)+'</div>';
  h+='</div>';
  h+='<div class="mk-sec"><h3>来源</h3><div class="mk-kv">'
    +'仓库：<b>'+esc(it.repoUrl)+'</b><br>作者：<b>'+esc(it.author||'—')+'</b> · 许可证：<b>'+esc(it.license||'未标注')+'</b>'
    +' · 最近更新：<b>'+esc(it.updatedAt||'—')+'</b> · 统计日期：<b>'+esc(it.scanDate||'—')+'</b>'
    +' · 清单版本：<b>'+esc((MK.data&&MK.data.manifestVersion)||'—')+'</b>'
    +(it.releaseTag?'<br>Release：<b>'+esc(it.releaseTag)+'</b>'+(it.releaseBytes?' · 包体 '+fmt(it.releaseBytes):''):'')
    +'</div></div>';
  h+='<div class="mk-sec"><h3>提示</h3><div class="mk-kv">'
    +(it.hints&&it.hints.length?it.hints.map(x=>'· '+esc(x)).join('<br>'):'· 无可验证的额外提示')
    +'</div></div>';
  h+='<div class="mk-actions">'
    +'<button class="primary" data-mk-dl="'+esc(it.downloadUrl||it.repoUrl+'/releases')+'">下载到本机</button>'
    +'<button data-mk-copy="'+esc(it.repoUrl)+'">仅复制仓库地址</button>'
    +'</div></div>';
  return h;
}
function marketRender(){
  const q=($('marketSearch').value||'').trim().toLowerCase();
  const items=(MK.data&&MK.data.items)||[];
  const cat=MK.category||'all';
  const list=items.filter(it=>{
    if(cat!=='all'&&!String([it.name,it.summary,it.category,it.tags].join(' ')).includes(cat))return false;
    return !q||[it.name,it.id,it.license,it.summary,it.category].some(x=>String(x||'').toLowerCase().includes(q));
  });
  if(!list.length){$('marketList').innerHTML='<div class="note">无匹配条目。</div>';return;}
  let h='';
  for(const it of list){
    const st=it.stats||{};
    const meta=[st.bytes!=null?fmt(st.bytes):(it.releaseBytes?fmt(it.releaseBytes):'—'),
      '★'+(it.stars==null?'—':it.stars),esc(it.license||'未标注')].join(' · ');
    h+='<div class="mk-item"><div class="mk-head">'
      +'<span class="mk-name">'+esc(it.name)+'</span>'
      +'<span class="mk-meta">'+meta+'</span>'
      +'<span class="mk-sum">'+esc(it.summary||'')+'</span>'
      +'<button class="mk-toggle" data-mk-id="'+esc(it.id)+'">'+(MK.open.has(it.id)?'收起详情 ▴':'展开详情 ▾')+'</button>'
      +'</div>'+marketDetailHtml(it)+'</div>';
  }
  $('marketList').innerHTML=h;
}
$('marketList').addEventListener('click',e=>{
  const t=e.target.closest('button');if(!t)return;
  if(t.dataset.mkId){
    const id=t.dataset.mkId;
    if(MK.open.has(id))MK.open.delete(id);else MK.open.add(id);
    marketRender();
  }else if(t.dataset.mkDl){
    if(B&&B.marketDownload)B.marketDownload(t.dataset.mkDl);
    else window.open(t.dataset.mkDl,'_blank');
    toast('已调起系统下载器；下载完成后回到上方「选择 ZIP / 懒人包 APK」一键导入');
  }else if(t.dataset.mkCopy){
    const ok=(B&&B.marketCopy)?B.marketCopy(t.dataset.mkCopy)==='ok':false;
    toast(ok?'已复制仓库地址：'+t.dataset.mkCopy:'复制失败：'+t.dataset.mkCopy,!ok);
  }
});
$('marketSearch').addEventListener('input',marketRender);
$('marketRefresh').onclick=()=>{toast('正在刷新扩展市场清单…');marketLoad(true);};

/* ================= M30 网盘连接器（官方开放平台 OAuth，直连官方 API） ================= */
const ND={connected:false,authorizing:false,configured:false,busy:false,dir:'/',items:[]};
function ndCall(fn){return !!(B&&typeof B[fn]==='function');}
function refreshM30Buttons(){
  $('m30ConnectBtn').disabled=ND.busy||ND.connected||ND.authorizing||!ND.configured;
  $('m30CancelBtn').disabled=!ND.authorizing;
  $('m30DisconnectBtn').disabled=!ND.connected&&!ND.configured;
  $('m30Browse').disabled=ND.busy||!ND.connected;
  $('m30Up').disabled=ND.busy||!ND.connected;
  $('m30Find').disabled=ND.busy||!ND.connected;
  $('m30Download').disabled=ND.busy||!ND.connected||!document.querySelectorAll('.nd-pick:checked:not(:disabled)').length;
}
function m30StatusAccept(d){
  ND.connected=!!d.connected;ND.authorizing=!!d.authorizing;ND.configured=!!d.credentialsConfigured;if(!d.authorizing)ND.busy=false;
  if(d.notice)$('m30Notice').textContent=d.notice;
  $('m30Stat').textContent=ND.connected?'已连接 · 百度网盘（本机加密 token）':(ND.authorizing?'等待用户扫码授权…':(ND.configured?'凭据已存本机，未授权连接':'未连接 · 待填本机应用凭据'));
  if(d.scopes)$('m30Providers').innerHTML='<b>已接入：</b>百度网盘（官方开放平台 OAuth2.0 设备码，最小读取范围 '+esc(d.scopes)+'）<br><b>未接入（不显示连接按钮）：</b>夸克网盘（无面向个人第三方应用的开放平台 client_id / sign_key 授权资质，不使用私有接口或 Cookie 绕过）；阿里云盘（PDS 为企业级服务，非个人网盘 OAuth 开放接口）';
  if(!ND.connected){$('m30AuthBox').style.display='none';}
  refreshM30Buttons();
}
function m30AuthShow(d){
  const qr=d.qrcodeUrl?'<img src="'+esc(d.qrcodeUrl)+'" alt="授权二维码" style="max-width:140px;border-radius:8px;margin:6px 0">':'';
  $('m30AuthBox').style.display='block';
  $('m30AuthBox').innerHTML='<b>请用百度 App 扫码或打开授权页，输入用户码完成授权：</b><div style="font-size:22px;font-weight:700;letter-spacing:3px;margin:6px 0">'+esc(d.userCode||'')+'</div>'
    +qr+'<div class="row"><button id="m30OpenAuth">打开官方授权页</button><span class="note">授权链接：'+esc(d.verificationUrl||'')+'</span></div>';
  const btn=$('m30OpenAuth');
  if(btn)btn.onclick=()=>{if(d.verificationUrl)window.open(d.verificationUrl,'_blank');};
  refreshM30Buttons();
}
function m30ListAccept(d){
  ND.busy=false;ND.dir=d.dir||'/';ND.items=d.entries||[];$('m30Dir').value=ND.dir;
  $('m30ListMeta').textContent='目录 '+esc(ND.dir)+' · '+ND.items.length+' 项'+(d.hasMore?'（可继续浏览/搜索）':'');
  let h='';
  for(const it of ND.items){
    const data=esc(JSON.stringify({id:it.id,name:it.name,size:it.size,path:it.path}));
    const badge=it.dir?'目录':(it.kind==='preset'?'设置预设':(it.kind==='7z'?'7z（需解压）':(it.importable?it.kind.toUpperCase():'非扩展包')));
    const canPick=!it.dir&&(it.kind==='zip'||it.kind==='apk'||it.kind==='preset');
    h+='<div class="mk-item" style="padding:6px 8px"><div class="mk-head">'
      +(it.dir?'<button data-nd-dir="'+esc(it.path||it.name)+'">进入</button>':'<input type="checkbox" class="nd-pick" data-nd="'+data+'"'+(canPick?'':' disabled')+'>')
      +'<span class="mk-name">'+(it.dir?'<i class="dir-dot"></i>':'')+esc(it.name)+'</span>'
      +'<span class="mk-meta">'+esc(badge)+' · '+(it.size!=null?fmt(it.size):'—')+'</span>'
      +'</div></div>';
  }
  $('m30List').innerHTML=h||'<div class="note">该目录为空。</div>';
  refreshM30Buttons();
}
function m30Progress(d){
  ND.busy=true;refreshM30Buttons();
  const phase=d.phase||'',name=d.name||'';
  let tip='';
  if(phase==='7z-need-unpack')tip='已跳过 '+name+'：7z 需先解压为 ZIP 或用「从文件夹导入」';
  else if(phase==='unsupported')tip='已跳过非扩展包：'+name;
  else {
    const pct=d.total?Math.min(100,Math.round(d.done/d.total*100)):0;
    const all=d.totalAll?Math.min(100,Math.round(d.doneAll/d.totalAll*100)):pct;
    tip='网盘下载 '+name+' '+pct+'%（'+fmt(d.done)+' / '+fmt(d.total)+'）· 总进度 '+all+'%'
      +(phase==='downloading'?' · 支持断点续传':'');
    $('m30ProgBar').style.width=all+'%';
    $('m30ProgWrap').style.display='block';
  }
  $('m30ProgText').textContent=tip;
}
function m30Init(){
  if(!ndCall('m30Status')){
    $('m30Stat').textContent='浏览器预览模式 · 网盘连接器需在应用内使用';
    $('m30ConnectBtn').disabled=true;$('m30Browse').disabled=true;$('m30Download').disabled=true;
    return;
  }
  try{m30StatusAccept(JSON.parse(B.m30Status()));}catch(e){}
}
$('m30SaveCred').onclick=()=>{
  const k=$('m30AppKey').value.trim(),s=$('m30Secret').value.trim();
  if(!k||!s){toast('请填写百度网盘开放平台的 AppKey 与 SecretKey',true);return;}
  $('m30Secret').value='';
  B.m30SetCredentials(k,s);toast('应用凭据已 AES-GCM 加密保存到本机私有目录');
};
$('m30ConnectBtn').onclick=()=>{ND.busy=true;refreshM30Buttons();B.m30Connect();toast('正在申请官方设备码…');};
$('m30CancelBtn').onclick=()=>{B.m30CancelAuth();toast('已取消授权轮询');};
$('m30DisconnectBtn').onclick=()=>{
  if(!confirm('断开并清除本机加密 token？网盘侧授权需在网盘 App / 开放平台另行撤销。'))return;
  B.m30Disconnect();$('m30AuthBox').style.display='none';$('m30List').innerHTML='';toast('已清除本机 token');
};
$('m30Browse').onclick=()=>{ND.busy=true;refreshM30Buttons();B.m30Browse($('m30Dir').value.trim()||'/','',0);};
$('m30Up').onclick=()=>{
  const p=(ND.dir||'/').replace(/\/+$/,'');if(p===''||p==='/'){toast('已在根目录');return;}
  const up=p.substring(0,p.lastIndexOf('/'))||'/';B.m30Browse(up,'',0);
};
$('m30Find').onclick=()=>{
  const q=$('m30Search').value.trim();if(!q){toast('请输入文件名关键词',true);return;}
  ND.busy=true;refreshM30Buttons();B.m30Browse($('m30Dir').value.trim()||'/',q,0);
};
$('m30List').addEventListener('click',e=>{
  const btn=e.target.closest('button[data-nd-dir]');
  if(btn){const d=btn.dataset.ndDir;ND.busy=true;refreshM30Buttons();B.m30Browse(d,'',0);return;}
  const cb=e.target.closest('input.nd-pick');
  if(cb&&!cb.disabled)refreshM30Buttons();
});
$('m30Download').onclick=()=>{
  const items=[...document.querySelectorAll('.nd-pick:checked:not(:disabled)')].map(x=>JSON.parse(x.dataset.nd));
  if(!items.length){toast('请先勾选至少一个可导入文件',true);return;}
  ND.busy=true;$('m30ProgWrap').style.display='block';$('m30ProgBar').style.width='0%';
  $('m30ProgText').textContent='正在获取官方下载通道…';refreshM30Buttons();
  B.m30Download(JSON.stringify(items),!!$('m30Clean').checked);
};
$('m30CleanNow').onclick=()=>{if(ndCall('m30CleanCache')){B.m30CleanCache();toast('本机网盘下载缓存已清理');}};
$('m30All').onclick=()=>{document.querySelectorAll('.nd-pick:not(:disabled)').forEach(x=>x.checked=true);refreshM30Buttons();};
$('m30None').onclick=()=>{document.querySelectorAll('.nd-pick').forEach(x=>x.checked=false);refreshM30Buttons();};

/* ================= M32 自有 UI：五页切页 + 账号云存档 + 房间聊天 ================= */
let ACCT={loggedIn:false};
function switchPage(key){
  if(typeof document.querySelectorAll!=='function')return;
  document.querySelectorAll('.nav-item[data-go]').forEach(b=>{b.className='nav-item'+(b.dataset.go===key?' active':'');});
  document.querySelectorAll('.page[data-page]').forEach(p=>{p.className='page'+(p.dataset.page===key?' active':'');});
  if(key==='hub'&&MK.data)marketRender();
  if(key==='rooms')refreshRoster();
  if(key==='netdisk')ndRefreshSum();
  if(key==='perf')refreshPerf();
  if(key==='update')refreshUp();
  if(key==='public')refreshPublic();
}

/* ===================== M42 双通道更新中心 ===================== */
let UPD=null;
function upFmtDur(s){s=Math.max(0,Math.round(s||0));return s>=3600?Math.floor(s/3600)+'时'+Math.floor(s%3600/60)+'分':(s>=60?Math.floor(s/60)+'分'+s%60+'秒':s+'秒');}
function upDate(x){if(!x)return '—';try{return new Date(x).toLocaleDateString('zh-CN',{year:'numeric',month:'2-digit',day:'2-digit'});}catch(e){return x;}}
function renderUp(s){
  UPD=s;
  const R=(id,v)=>{const el=$(id);if(el)el.textContent=v;};
  const kv=s.local||{}, rv=s.remote||{};
  R('upKv','libnoname/noname v'+(kv.version||'—')+(kv.updated?'（已从上游官方更新）':'（上游官方，GPL-3.0）'));
  R('upSv','戈帷杀 '+(s.shellVersion||'M42（第三方增量）'));
  R('upLocalV','v'+(kv.version||'—')+(kv.updated?'（已从上游官方更新）':'')+(kv.from?' · 来源 '+kv.from:''));
  if(rv&&rv.tag){
    R('upRemoteV','v'+rv.version+(rv.hasUpdate?'（可更新）':'（已是最新）'));
    R('upPubAt',upDate(rv.publishedAt));
    R('upSrcUsed',s.sourceUsed||rv.sourceId||'—');
    R('upAssets',[(rv.coreZip&&rv.coreZip.size?fmt(rv.coreZip.size)+'（core.zip）':null),(rv.fullZip&&rv.fullZip.size?fmt(rv.fullZip.size)+'（full.zip）':null)].filter(Boolean).join(' · ')||'—');
    R('upCompat',rv.hasUpdate?'待确认：更新前壳层会校验注入钩子基线，失配自动关闭注入并回退原版内核行为':'与当前壳层兼容');
    const lk=$('upLink');if(lk)lk.innerHTML=rv.htmlUrl?'<a href="'+esc(rv.htmlUrl)+'" target="_blank" style="color:#a9d8cc">GitHub Release 页</a>':'—';
    if(rv.body)$('upLog').textContent=rv.body;
    $('upApplyBtn').disabled=!rv.hasUpdate||s.running;
    $('upLaterBtn').disabled=!rv.hasUpdate;
    $('upIgnoreBtn').disabled=!rv.hasUpdate;
  }else{
    R('upRemoteV','未检查'+(s.phase==='check-failed'?'（多源均失败：'+(s.lastError||'')+'，已静默记日志）':''));
  }
  R('upShRemoteV',s.shellRemote?('v'+s.shellRemote.version):'未检查（检查上游更新时会一并获取第三方清单）');
  if(s.shellRemote&&Array.isArray(s.shellRemote.items)){
    R('upShItems',s.shellRemote.items.map(i=>('【'+(i.category||'更新')+'】'+i.path)).join('；'));
    R('upShSize',fmt(s.shellRemote.items.reduce((a,i)=>a+(i.size||0),0)));
    $('upShApplyBtn').disabled=s.running;
  }else R('upShSize','—');
  /* 进度条 */
  const p=s.progress||{},prog=$('upProg');
  const show=s.running&&['downloading','planning','confirm'].includes(s.phase);
  prog.className='up-prog'+(show?' on':'');
  const pct=p.totalBytes?Math.min(100,Math.round(p.doneBytes/p.totalBytes*100)):(s.phase==='done'||s.phase==='shell-done'?100:0);
  $('upBarFill').style.width=pct+'%';
  R('upProgFile',(s.channel==='upstream'?'上游本体':'第三方壳层')+' · '+(p.currentFile||'—')+' · '+(p.fileIndex||0)+'/'+(p.fileCount||0));
  R('upProgBytes',fmt(p.doneBytes)+' / '+fmt(p.totalBytes));
  R('upProgSpeed',fmt(p.speedBps)+'/s');
  R('upProgEta',p.speedBps>0?'剩余 '+upFmtDur(p.etaSec):'剩余 —');
  $('upPauseBtn').textContent=s.paused?'继续':'暂停';
  /* 消息行 */
  let msg='';
  if(s.phase==='done')msg='上游本体更新完成：重启游戏生效（可在顶部「重载引擎」或退出重进，不强制）。';
  else if(s.phase==='shell-done')msg='第三方壳层更新完成：重启游戏生效，不强制重启。';
  else if(s.phase==='failed')msg='更新失败：'+(s.lastError||'')+'。已整批回滚，游戏仍可正常进入。';
  else if(s.phase==='cancelled')msg='已取消：已落盘部分回滚，游戏仍可正常进入。';
  else if(s.phase==='paused')msg='已暂停：进度已保存，可断点续传。';
  else if(s.phase==='uptodate')msg='本地已是该版本，无需更新。';
  else if(s.phase==='restored')msg='已还原到 v1.11.7 上游本体（APK 内置基线）；.bak_upstream 备份保留。';
  else if(s.phase==='checking')msg='正在多源检查上游官方更新…';
  else if(s.phase==='planning')msg='正在读取官方 release 压缩包中央目录，与本地逐文件 SHA256 差量比对…';
  else if(s.phase==='shell-uptodate')msg='第三方壳层已是最新。';
  else if(s.lastError)msg=s.lastError;
  R('upMsg',msg);
  $('upRestoreBtn').disabled=s.running;
  $('upCheckBtn').disabled=s.running;
  /* 自动检查与源选择 */
  const ac=$('upAutoChk');if(ac)ac.checked=s.autoCheck!==false;
  const sel=$('upSrcSel');
  if(sel&&!sel.options.length&&(s.sources||[]).forEach((x,i)=>{const o=document.createElement('option');o.value=i;o.textContent=x.label+'（'+x.id+'）';sel.appendChild(o);}));
}
async function refreshUp(){
  if(!upCall('extUpStatus'))return;
  try{renderUp(JSON.parse(B.extUpStatus()));}catch(e){}
  if(!UPD||!UPD.remote){try{if(upCall('extUpCheck'))B.extUpCheck('force');}catch(e){}}
}
function upCall(m){return B&&typeof B[m]==='function';}
function bindUp(){
  $('upCheckBtn').onclick=()=>{if(!upCall('extUpCheck'))return toast('更新中心需在应用内使用',true);toast('正在检查上游官方更新…');B.extUpCheck('force');};
  $('upApplyBtn').onclick=()=>{
    if(!upCall('extUpApply'))return;
    const r=UPD&&UPD.remote;
    const risk=(r&&r.tag&&upSemverMajor(r.version,(UPD.local&&UPD.local.version)||''))?'⚠ 上游为大版本更新，可能与当前壳层不兼容（确认后壳层钩子失配会自动关闭注入并回退原版内核行为）。':'本次将只更新 libnoname/noname 本体文件，不动 extension/、键位预设、云存档与用户素材；更新前整批备份、失败整批回滚。';
    if(!confirm('立即更新上游本体到 '+(r?r.tag:'')+'？\n\n'+risk))return;
    B.extUpApply(JSON.stringify({channel:'upstream'}));
  };
  $('upLaterBtn').onclick=()=>toast('已选择稍后提醒，本次会话不再自动弹出。');
  $('upIgnoreBtn').onclick=()=>{if(UPD&&UPD.remote&&upCall('extUpIgnore')){B.extUpIgnore(UPD.remote.tag);toast('已忽略 '+UPD.remote.tag+'，可再次点击「检查上游更新」恢复提示。');}};
  $('upRestoreBtn').onclick=()=>{
    if(!upCall('extUpRestore'))return;
    if(!confirm('一键还原到 v1.11.7 上游本体？\n\n将删除更新内核副本并回退 APK 内置基线；extension/、存档、键位与用户素材不受影响；.bak_upstream 备份保留。'))return;
    B.extUpRestore();
  };
  $('upShCheckBtn').onclick=()=>{if(upCall('extUpCheck')){B.extUpCheck('force');toast('正在检查第三方更新清单…');}};
  $('upShApplyBtn').onclick=()=>{
    if(!upCall('extUpApply'))return;
    if(!confirm('更新戈帷杀第三方壳层？\n\n仅覆盖壳层自有文件，独立备份 .bak_update/、独立回滚，与上游官方更新通道完全隔离。'))return;
    B.extUpApply(JSON.stringify({channel:'shell'}));
  };
  $('upPauseBtn').onclick=()=>{if(upCall('extUpPause'))B.extUpPause(!(UPD&&UPD.paused)?'1':'0');};
  $('upCancelBtn').onclick=()=>{if(confirm('取消本次更新？已落盘部分将回滚。')&&upCall('extUpCancel'))B.extUpCancel();};
  const ac=$('upAutoChk');
  if(ac)ac.onchange=()=>{if(upCall('extUpAutoSet'))B.extUpAutoSet(ac.checked?'1':'0');};
  $('upSrcSave').onclick=()=>{
    if(!upCall('extUpSetSource'))return;
    const api=($('upSrcApi').value||'').trim(),dl=($('upSrcDl').value||'').trim(),shell=($('upSrcShell').value||'').trim();
    B.extUpSetSource(JSON.stringify(api?{api,dl,shell}:{}, null));
    toast(api?'自定义更新源已保存，多源切换时优先尝试。':'自定义更新源已清除，恢复默认多源。');
  };
}
function upSemverMajor(a,b){const pa=String(a).split('.'),pb=String(b).split('.');return +pa[0]>+pb[0]||(+pa[0]===+pb[0]&&+pa[1]>+pb[1]);}
function ndRefreshSum(){
  if(typeof document.querySelectorAll!=='function')return;
  const picks=[...document.querySelectorAll('.nd-pick:checked:not(:disabled)')];
  let bytes=0;picks.forEach(x=>{try{bytes+=Number(JSON.parse(x.dataset.nd).size)||0;}catch(e){}});
  $('m30PickedCount').textContent=String(picks.length);
  $('m30PickedSize').textContent=fmt(bytes);
  if(ND.connected){
    $('m30AuthBar').className='auth-bar';
    $('m30AuthBarText').textContent='已授权 · 百度网盘官方 OAuth 只读（仅读取你授权范围内的文件，不代存、不转存、不上传）';
    $('m30Dot').textContent='已授权 · 本机加密 token';
  }else{
    $('m30AuthBar').className='auth-bar off';
    $('m30AuthBarText').textContent='未授权 · 仅读取你授权范围内的文件，不代存、不转存、不上传';
    $('m30Dot').textContent='官方 OAuth';
  }
}
function renderAccount(d){
  ACCT=d||{loggedIn:false};
  const on=!!ACCT.loggedIn;
  if(!on){
    $('acctName').textContent='未登录';
    $('acctMail').textContent='登录后可跨设备恢复设置、键位与启用扩展列表';
    $('acctTag').textContent='本地模式';
    $('saveExts').textContent='—';$('saveKeys').textContent='—';$('saveMatches').textContent='—';$('saveSyncAt').textContent='—';
    $('friendList').textContent='登录后可查看好友在线状态并邀请同局。';
    $('saveSyncNow').disabled=true;$('acctLogout').disabled=true;$('acctLogin').disabled=false;
    return;
  }
  const prof=(ACCT.profiles||[])[0]||{}, save=(ACCT.saves||[])[0]||{};
  const data=save.data||{};
  $('acctName').textContent=prof.nickname||prof.username||'CloudBase 用户';
  $('acctMail').textContent=prof.email||('UID '+ACCT.uid);
  $('acctTag').textContent='云同步已开启';
  $('saveExts').textContent=(data.enabledExtensions&&data.enabledExtensions.length)?data.enabledExtensions.join('、'):'（尚无云端列表）';
  $('saveKeys').textContent=data.keybinds?('已保存 '+String(data.keybinds).length+' 字符'):'（尚无云端键位）';
  $('saveMatches').textContent=(ACCT.matches||[]).length+' 条对局记录';
  $('saveSyncAt').textContent=prof.last_sync?new Date(Number(prof.last_sync)).toLocaleString('zh-CN'):'尚未同步';
  const fr=ACCT.friends||[];
  $('friendList').innerHTML=fr.length?fr.map(f=>'<div class="friend-row"><i class="dot'+((f.online||f.status==='online')?'':' off')+'"></i>'
    +esc(f.nickname||f.friend_id||'好友')+'<button data-invite="'+esc(f.friend_id||'')+'">邀请同局</button></div>').join(''):'暂无好友记录（可在联机房间邀请同局）';
  $('saveSyncNow').disabled=false;$('acctLogout').disabled=false;$('acctLogin').disabled=true;
  const canChat=!!(typeof ON!=='undefined'&&ON.roomKey);
  $('chatSend').disabled=!canChat;$('chatRefresh').disabled=!canChat;
}
function renderChat(rows){
  const box=$('chatLog');
  if(!Array.isArray(rows)||!rows.length){box.innerHTML='<div class="chat-row sys">系统：暂无房间消息。</div>';return;}
  box.innerHTML=rows.slice(-50).map(r=>{
    const cls=!r.sender_id?'sys':(ACCT.loggedIn&&String(r.sender_id)===String(ACCT.uid)?'me':'peer');
    const who=cls==='peer'?'<span class="who">'+esc(r.sender_name||'玩家')+'</span>':'';
    return '<div class="chat-row '+cls+'">'+who+esc(r.content||'')+'</div>';
  }).join('');
  box.scrollTop=box.scrollHeight;
}
/* ================= M37 流畅化治理 UI ================= */
function refreshPerf(){
  if(!B||typeof B.extPerfStatus!=='function')return;
  try{renderPerf(JSON.parse(B.extPerfStatus()));}catch(e){}
}
function renderPerf(d){
  if(!d)return;
  $('pfKernel').textContent='内核 v'+esc(d.kernel||'1.11.7')+' · '+(d.activation&&d.activation.kernel===d.kernel?'注入校验通过':'回退原版');
  $('pfTier').textContent=esc(d.tierLabel||d.tier||'—');
  $('pfActive').textContent=(d.activeExts||0)+' / '+(d.installed||0);
  $('pfDisk').textContent=fmt(d.diskBytes||0);
  $('pfIndex').textContent=String(d.indexFiles||0)+' (v'+(d.indexVersion||2)+')';
  $('pfHit').textContent=d.cacheHitRate?Math.round(d.cacheHitRate*100)+'%':'—';
  $('pfDedup').textContent='去重率 '+((d.dedupRate||0)*100).toFixed(1)+'% · 命中 '+(d.dedupedFiles||0)+' 文件';
  $('pfMount').textContent='清单挂载 · 全量库 '+esc(d.poolRoot||'geweisha_pool')+'（零复制）';
  if(d.lastImport){
    const r=d.lastImport;
    $('pfImport').textContent='导入报告：'+r.sources+' 包 / '+r.files+' 文件 / 去重 '+r.dedupHits+' / 剔除本体 '+r.bodySkipped+' / '+Math.round(r.elapsedMs/1000)+'s';
    $('pfLastImport').textContent='上次导入：'+r.sources+' 包、'+r.files+' 文件落盘、去重命中 '+r.dedupHits+'、剔除本体段 '+r.bodySkipped+'、耗时 '+(r.elapsedMs/1000).toFixed(1)+'s。真机请用 Perfetto 抓启动与帧率、adb shell dumpsys meminfo 取内存峰值。';
  }
  document.querySelectorAll('#pfTiers .tier-card').forEach(c=>c.classList.toggle('on',c.dataset.tier===d.tier));
  const g=d.governance||{};
  $('pfGovToggle').checked=!!g.enabled;
  $('pfGovRun').disabled=!g.enabled;
  $('pfGovStat').textContent='治理'+(g.enabled?'已开启':'关闭')+' · 节省 '+fmt(g.savedBytes||0)+' · 转码 '+(g.converted||0)+' · 去重 '+(g.deduped||0)+' · 跳过 '+(g.failed||0)+(g.audioNote?' · '+g.audioNote:'');
  /* SW 注册探针/降级状态 */
  const sw=d.sw||{};
  const swLabel=sw.mode==='sw-active'?'SW 路由：已接管（'+esc(sw.protocol||'')+'，路由探针通过）'
    :(sw.mode==='sw-pending'?'SW 路由：已注册待接管（下次导航生效）'
    :(sw.mode==='fallback'?'SW 路由：已降级为纯清单挂载（'+esc(sw.fallbackReason||'未知')+'）':'SW 探针：检测中…'));
  $('pfSw').textContent=swLabel;
  $('pfProto').textContent='协议 '+(sw.protocol||'—')+' · '+(sw.secure?'安全上下文':'非安全上下文');
  $('pfSwNote').textContent='SW 注册探针：'+(sw.mode||'probing')+' · registered='+(!!sw.registered)+' active='+(!!sw.active)+' controlled='+(!!sw.controlled)+' probeAck='+(!!sw.probeAck)+' routeOk='+(!!sw.routeOk)
    +(sw.mode==='fallback'?'。已自动降级：activation.json + wrapFs 清单挂载继续生效，内核仍零改动，不影响进入游戏。':'。');
  const pl=d.preload||{};
  const ps=pl.stats||{};
  $('pfPreload').textContent='预加载：P0 '+(ps.p0||0)+' · P1 '+(ps.p1||0)+' · P2 '+(ps.p2||0)+' · 空闲 '+(pl.idleWarmed||0);
  const act=d.activation||{};
  const dv=d.device||{};
  if($('pfIdleLimit')&&document.activeElement!==$('pfIdleLimit'))$('pfIdleLimit').value=String(act.idleWarmLimit!=null?act.idleWarmLimit:24);
  if($('pfLruCap')&&document.activeElement!==$('pfLruCap'))$('pfLruCap').value=String(Math.max(64,Math.round((act.lruBytes||268435456)/1048576)));
  $('pfAutoDowngrade').textContent='内存压力自动降档：'+(act.autoDowngrade===false?'已关闭':'已启用')+'；当前 LRU 上限 '+Math.round((act.lruBytes||268435456)/1048576)+' MB，空闲预取 '+(act.idleWarmLimit!=null?act.idleWarmLimit:24)+' 项（可调）'+(dv.lastAutoDowngrade?'；已自动降档 '+esc(dv.lastAutoDowngrade.from)+'→'+esc(dv.lastAutoDowngrade.to)+'（'+esc(dv.lastAutoDowngrade.reason)+'）':'');
  /* 真机埋点（仅应用内可采集部分，不替代 Perfetto/dumpsys） */
  $('pfCold').textContent=dv.coldStartMs?dv.coldStartMs+' ms'+(dv.coldStartMs<=3000?' ✓':' ✗'):'—';
  $('pfP95').textContent=dv.poolP95Ms!=null?dv.poolP95Ms+' ms（'+(dv.poolFrames||0)+' 帧）':'—';
  $('pfLong').textContent=dv.longTasks!=null?String(dv.longTasks):'—';
  $('pfDecode').textContent=dv.maxConcurrentDecodes!=null?String(dv.maxConcurrentDecodes):'—';
  $('pfLru').textContent=(dv.decodedImages||0)+' 张 / 复用 '+(dv.decodeReuse||0)+(dv.decodedBytes?' · '+fmt(dv.decodedBytes):'');
  renderMigrate(d.migrate);
}
function parentRt(){
  try{ if(window.parent&&window.parent!==window&&window.parent.GeweishaRuntime)return window.parent.GeweishaRuntime; }catch(e){}
  try{ if(window.GeweishaRuntime)return window.GeweishaRuntime; }catch(e){}
  return null;
}
function renderMigrate(m){
  if(!m)return;
  const ph=m.phase||'idle';
  const label={idle:'空闲',scan:'扫描旧目录',running:'迁移中',partial:'部分失败可重试',done:'迁移完成',failed:'迁移失败'}[ph]||ph;
  $('pfMigratePhase').textContent=label;
  let txt='旧版目录 '+ (m.legacy||0) +' 个扩展 · 全量库 '+(m.pool||0)+' 个';
  if(m.total) txt+=' · 本次 '+m.done+'/'+m.total+' 成功 · 失败 '+m.failed+' · '+fmt(m.bytes||0);
  if((m.backedUp||[]).length) txt+=' · 迁移前已备份：'+m.backedUp.join('、');
  if(m.lastError) txt+=' · 最近错误：'+m.lastError;
  if(m.running) txt+=' · 已自动扫描并开始迁移，请稍候…';
  if(m.linkSupported) txt+=' · 同分区硬链接可用'+(m.linkCount?'（已链接 '+m.linkCount+' 文件）':'');
  else txt+=' · 硬链接不可用，使用原子 rename / 失败才复制（rename '+m.renameCount+' / 复制 '+m.copyCount+'）';
  if(m.conflictPending) txt+=' · 待处置冲突 '+m.conflictPending+' 项（见下方）';
  $('pfMigrateStat').textContent=txt;
  renderMigrateConflicts(m);
}
function renderMigrateConflicts(m){
  const box=$('pfMigrateConflictsBox'), list=$('pfMigrateConflictList');
  if(!box||!list)return;
  const confs=(m&&Array.isArray(m.conflicts)?m.conflicts:[]).filter(c=>!c.decision||c.decision==='pending');
  const pend=(m&&m.conflictPending!=null)?m.conflictPending:confs.length;
  box.style.display=pend>0?'block':'none';
  if(!pend)return;
  $('pfMigrateConflictHint').innerHTML='<b>发现迁移冲突（'+pend+' 项）：</b>旧版 extension/ 与私有全量库存在同名不同内容文件。请逐项选择「保留新（全量库）/ 保留旧（旧目录）/ 手动选择」；未决项默认保留新并把旧文件另存 <span class="mono">.bak_migrate_legacy_&lt;名&gt;/</span>，旧目录暂不删除。';
  list.innerHTML=confs.slice(0,30).map(c=>'<div class="row" style="justify-content:space-between;border-bottom:1px solid var(--gold-line);padding:6px 0"><span class="mono" style="font-size:11px">'+esc(c.name+'/'+c.rel)+' <small>旧 '+fmt(c.legacyBytes||0)+' / 新 '+fmt(c.poolBytes||0)+'</small></span>'+
    '<span><button class="secondary" data-mig-id="'+esc(c.id)+'" data-mig-dec="keep_new">保留新</button> '+
    '<button class="secondary" data-mig-id="'+esc(c.id)+'" data-mig-dec="keep_old">保留旧</button> '+
    '<button class="secondary" data-mig-id="'+esc(c.id)+'" data-mig-dec="manual">手动选择</button></span></div>').join('');
}
function resolveMigrate(spec,msg){
  if(typeof B.extMigrateConflictResolve!=='function'){toast('当前桥接版本不支持冲突处置',true);return;}
  B.extMigrateConflictResolve(spec);toast(msg||'已提交迁移冲突处置，正在续迁…');
  setTimeout(refreshPerf,1200);
}
function bindPerf(){
  if(!B)return;
  document.querySelectorAll('#pfTiers .tier-card').forEach(c=>c.onclick=()=>{
    if(typeof B.extTierSet!=='function')return;
    B.extTierSet(c.dataset.tier);toast('正在切换画质档位：仅改激活清单与挂载，不搬文件…');
  });
  $('pfGovToggle').onchange=e=>{
    const on=!!e.target.checked;
    B.extGovernanceToggle(on);
    $('pfGovRun').disabled=!on;
    toast(on?'资产治理已开启（默认关闭，原图保留可回退）':'资产治理已关闭');
  };
  $('pfGovRun').onclick=()=>{toast('正在治理资产：失败文件跳过并记日志…');B.extGovernanceRun();};
  $('pfGovRollback').onclick=()=>{if(confirm('确认用备份还原原始素材并清理 assetInfo.json？'))B.extGovernanceRollback();};
  $('pfCacheClear').onclick=()=>{B.extCacheClear();toast('已清理图片缓存并按 .index.json 重建 assetInfo.json');};
  $('pfBench').onclick=()=>{
    const R=parentRt();
    if(!R||!R.startPoolSampler){toast('当前环境不支持将池采样（需在应用内打开将池）',true);return;}
    R.startPoolSampler();
    toast('已开始将池 60 帧滚动采样：请打开将池并连续滚动，采样结果回显在本页');
    setTimeout(refreshPerf,1200);
  };
  $('pfSwProbe').onclick=()=>{
    if(typeof B.extSwReprobe==='function')B.extSwReprobe();
    toast('正在重新执行 SW 注册探针…');
    setTimeout(refreshPerf,1600);
  };
  $('pfMigrateBtn').onclick=()=>{
    if(typeof B.extMigrateLegacy!=='function'){toast('当前桥接版本不支持迁移',true);return;}
    B.extMigrateLegacy();toast('开始迁移旧版 extension/ 到私有全量库（不重导 30G，失败可重试）');
    setTimeout(refreshPerf,900);
  };
  $('pfMigrateScan').onclick=()=>{
    if(typeof B.extMigrateRescan==='function')B.extMigrateRescan();
    toast('正在重新扫描旧版目录…');setTimeout(refreshPerf,900);
  };
  $('pfPerfCfgSave').onclick=()=>{
    if(typeof B.extPerfConfigSet!=='function'){toast('当前桥接版本不支持性能配置',true);return;}
    const idle=Math.max(0,Math.min(200,parseInt($('pfIdleLimit').value,10)||0));
    const lru=Math.max(64,Math.min(1024,parseInt($('pfLruCap').value,10)||256));
    B.extPerfConfigSet(JSON.stringify({idleWarmLimit:idle,lruMB:lru}));
    toast('已保存：空闲预取 '+idle+' 项、LRU 上限 '+lru+' MB');
    setTimeout(refreshPerf,700);
  };
  $('pfMigKeepAllNew').onclick=()=>resolveMigrate('all:keep_new','已选择全部保留新（全量库），旧文件另存备份，正在续迁…');
  $('pfMigKeepAllOld').onclick=()=>resolveMigrate('all:keep_old','已选择全部保留旧（旧目录），旧全量库文件已备份，正在续迁…');
  const cl=$('pfMigrateConflictList');
  if(cl)cl.addEventListener('click',e=>{
    const btn=e.target&&e.target.closest?e.target.closest('button[data-mig-id]'):null;
    if(!btn)return;
    const id=btn.getAttribute('data-mig-id'),dec=btn.getAttribute('data-mig-dec');
    if(dec==='manual'){
      const manualRel=prompt('手动选择：输入保留到全量库的目标相对路径（可填 pool 保留新 / legacy 保留旧 / 自定义相对路径）','');
      if(manualRel==null)return;
      const norm=String(manualRel).trim();
      if(norm==='pool'||norm==='legacy')resolveMigrate(JSON.stringify([{id:id,decision:norm==='pool'?'keep_new':'keep_old'}]));
      else resolveMigrate(JSON.stringify([{id:id,decision:'manual',manualRel:norm}]));
    }else resolveMigrate(JSON.stringify([{id:id,decision:dec}]));
  });
}
function initShell(){
  if(typeof document.querySelectorAll!=='function')return;
  bindPerf();
  bindUp();
  bindPublic();
  document.querySelectorAll('.nav-item[data-go]').forEach(b=>b.onclick=()=>switchPage(b.dataset.go));
  document.querySelectorAll('.src-card[data-src]').forEach(c=>c.onclick=()=>{
    document.querySelectorAll('.src-card').forEach(x=>x.className='src-card'+(x===c?' active':''));
    const k=c.dataset.src;
    $('srcPickName').textContent=k==='apk'?'懒人包 APK（推荐 · 夜雨包直导）':(k==='zip'?'扩展 ZIP':'文件夹（直达可授权子目录）');
    if(ndCall('extPickZip')&&(k==='apk'||k==='zip'))B.extPickZip();
    else if(ndCall('extPickDir')){
      const saved=$('pickSavedDir')&&!$('pickSavedDir').disabled;
      if(saved&&ndCall('extProbeSavedDir'))B.extProbeSavedDir();
      else B.extPickDir();
    }
  });
  document.querySelectorAll('#mkCats .chip').forEach(c=>c.onclick=()=>{
    document.querySelectorAll('#mkCats .chip').forEach(x=>x.className='chip'+(x===c?' on':''));
    MK.category=c.dataset.cat;marketRender();
  });
  $('chatSend').onclick=()=>{
    const t=($('chatInput').value||'').trim();if(!t){toast('请输入消息内容',true);return;}
    if(!ndCall('m32ChatSend')){toast('房间聊天需在应用内登录后使用',true);return;}
    $('chatInput').value='';B.m32ChatSend(ON.roomKey||'',t);
  };
  $('chatRefresh').onclick=()=>{if(ndCall('m32ChatFetch'))B.m32ChatFetch(ON.roomKey||'');};
  $('acctLogin').onclick=()=>{
    const u=($('acctUser').value||'').trim(),p=$('acctPass').value||'';
    if(!u||!p){toast('请输入用户名 / 邮箱与密码',true);return;}
    $('acctPass').value='';
    if(ndCall('m32SignIn'))B.m32SignIn(u,p);else toast('账号云存档需在应用内使用',true);
  };
  $('acctLogout').onclick=()=>{if(ndCall('m32SignOut'))B.m32SignOut();};
  $('saveSyncNow').onclick=()=>{if(ndCall('m32SaveSync'))B.m32SaveSync();};
}
initShell();
marketLoad(false);
refresh();
m30Init();
ndRefreshSum();
try{renderAccount(JSON.parse(B.m32AccountStatus()));}catch(e){}
try{if(upCall('extUpStatus'))renderUp(JSON.parse(B.extUpStatus()));}catch(e){}
try{if(pbCall('extPublicCatalog'))renderPublic(JSON.parse(B.extPublicCatalog()));}catch(e){}
try{if(pbCall('extOverlayStatus'))renderOverlayStatus(JSON.parse(B.extOverlayStatus()));}catch(e){}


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
      if ($('dirHint')) $('dirHint').innerHTML = '可一次勾选 3.9G 懒人包 APK、29G 全量资源包、3.05G 更新包与「无名杀-数据」键位预设；<b>仅安装 extension/ 段</b>，本体段不进清单不落盘，全程应用私有目录。';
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

  /* M40：批量清单由 geodes_settings.js 的 renderBatch 独占渲染，不覆写 */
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


/* ===================== M43 上游公开扩展源 + 分层定向合成 ===================== */
function pbCall(fn){return typeof B!=='undefined'&&B&&typeof B[fn]==='function';}
let PB={data:null,plan:null,lastTask:null,busy:false};
function pbEsc(s){return esc(String(s==null?'':s));}
function renderPublic(cat){
  PB.data=cat;
  const el=$('pbList');if(!el)return;
  const items=cat.items||[];
  el.innerHTML=items.map(it=>{
    const pulled=it.pulled;
    return '<div class="pb-card" data-pb="'+pbEsc(it.id)+'">'
      +'<h4>'+pbEsc(it.name)+'</h4>'
      +'<div class="src">'+pbEsc((it.author||'未知作者')+' · '+String(it.repo||'').replace(/^https?:\/\//,''))+'</div>'
      +'<div class="pb-kv">'
      +'<span class="k">原作者</span><span class="v">'+pbEsc(it.author)+'</span>'
      +'<span class="k">原仓库</span><span class="v"><a href="'+pbEsc(it.repo)+'" target="_blank">'+pbEsc(it.repo)+'</a></span>'
      +'<span class="k">许可证</span><span class="v">'+pbEsc(it.license)+'</span>'
      +'<span class="k">版本号</span><span class="v">'+pbEsc(it.version)+'</span>'
      +'<span class="k">精确大小</span><span class="v" data-pbsize="'+pbEsc(it.id)+'">'+pbEsc(it.sizeNote)+'</span>'
      +'<span class="k">来源声明</span><span class="v">社区公开第三方扩展 · 仅登记来源与索引 · 由玩家自行获取 · 素材版权归原作者</span>'
      +'<span class="k">本机状态</span><span class="v">'+(pulled?('已拉取 → '+pbEsc(pulled.extName)+'（'+fmt(pulled.bytes||0)+'，默认未激活）'):'未拉取')+'</span>'
      +'</div>'
      +'<div class="pb-compat">'+pbEsc(it.compat)+'：'+pbEsc(it.note)+'</div>'
      +'<div class="pb-actions">'
      +'<button class="secondary" data-pbprev="'+pbEsc(it.id)+'">查看拉取预览</button>'
      +'<button class="primary" data-pbpull="'+pbEsc(it.id)+'"'+(pulled?' disabled':'')+'>从原仓库拉取</button>'
      +'<button class="secondary" data-pbopen="'+pbEsc(it.id)+'">打开原仓库</button>'
      +'</div></div>';
  }).join('')||'<p class="note">目录为空。</p>';
  el.querySelectorAll('[data-pbprev]').forEach(b=>b.onclick=()=>pbPreview(b.dataset.pbprev));
  el.querySelectorAll('[data-pbpull]').forEach(b=>b.onclick=()=>pbPull(b.dataset.pbpull,b));
  el.querySelectorAll('[data-pbopen]').forEach(b=>b.onclick=()=>{
    const it=(PB.data.items||[]).filter(x=>x.id===b.dataset.pbopen)[0];
    if(it)window.open(it.repo,'_blank');
  });
  renderOverlaySelects();
}
async function pbPreview(id){
  if(!pbCall('extPublicPreview')){toast('预览需在应用内使用',true);return;}
  try{
    const p=JSON.parse(B.extPublicPreview(id));
    toast('预览：'+p.name+' · '+(p.sizeBytes!=null?fmt(p.sizeBytes):p.sizeNote)+' · '+p.license+' · '+p.version);
    const el=document.querySelector('[data-pbsize="'+id+'"]');
    if(el)el.textContent=p.sizeBytes!=null?fmt(p.sizeBytes):p.sizeNote;
  }catch(e){toast('预览失败：'+e.message,true);}
}
function pbPull(id,btn){
  if(!pbCall('extPublicPull')){toast('拉取需在应用内使用',true);return;}
  if(PB.busy)return;
  PB.busy=true;if(btn)btn.disabled=true;
  try{B.extPublicPull(id);}catch(e){PB.busy=false;if(btn)btn.disabled=false;toast('拉取失败：'+e.message,true);}
}
function renderPublicStatus(d){
  PB.busy=false;
  if(d.phase==='pulled'){
    toast('已拉取：'+(d.extName||'')+'（'+fmt(d.bytes||0)+'，默认未激活）；已登记 .index.json layer=L2 与来源信息');
    refreshPublic();
  }else if(d.phase==='failed')toast('拉取失败：'+(d.error||''),true);
  else if(d.phase==='pulling')toast('正在从原仓库拉取：'+(d.name||d.id||'')+' …');
}
function refreshPublic(){
  if(!pbCall('extPublicCatalog'))return;
  try{renderPublic(JSON.parse(B.extPublicCatalog()));}catch(e){}
}
function renderOverlaySelects(){
  const l2sel=$('ovL2'),l1sel=$('ovL1');
  if(!l2sel||!l1sel)return;
  let names=[];
  if(pbCall('extInstalledNames')){
    try{names=JSON.parse(B.extInstalledNames())||[];}catch(e){}
  }
  if(!names.length){
    try{names=(JSON.parse(B.extRoster()||'[]')||[]).map(x=>x.name);}catch(e){}
  }
  const isL2=n=>/decadeui|10thjl|一将|原十周年/i.test(n);
  const l2n=names.filter(isL2),l1n=names.filter(n=>!isL2(n));
  const opt=(a,ph)=>a.length?a.map(n=>'<option value="'+pbEsc(n)+'">'+pbEsc(n)+'</option>').join(''):('<option value="">'+ph+'</option>');
  l2sel.innerHTML=opt(l2n,'（尚未拉取公开扩展）');
  l1sel.innerHTML=opt(l1n.length?l1n:names.filter(n=>!l2n.includes(n)),'（尚无已导入扩展）');
}
function ovPlan(){
  if(!pbCall('extOverlayPlan')){toast('定向合成需在应用内使用',true);return;}
  const l2=$('ovL2').value,t1=$('ovL1').value;
  if(!l2||!t1){toast('请先选择 L2 UI 扩展与目标 L1 扩展',true);return;}
  try{
    const p=JSON.parse(B.extOverlayPlan(JSON.stringify({l2:l2,targets:[t1]})));
    PB.plan={l2:l2,targets:[t1],raw:p};
    const pl=p.plan||{};
    $('ovCols').style.display='grid';
    $('ovN1').textContent=(pl.overlay||[]).length+' 项';
    $('ovB1').textContent=fmt((pl.overlay||[]).reduce((a,x)=>a+(x.size||0),0));
    $('ovN2').textContent=(pl.add||[]).length+' 项';
    $('ovB2').textContent=fmt((pl.add||[]).reduce((a,x)=>a+(x.size||0),0));
    $('ovN3').textContent=(pl.keep||[]).length+' 项';
    $('ovB3').textContent='白名单外与冲突保留项均不动';
    const det=[];
    det.push('【覆盖】'+((pl.overlay||[]).map(x=>x.target+'/'+x.rel).join('\n')||'无'));
    det.push('【补充】'+((pl.add||[]).map(x=>x.target+'/'+x.rel).join('\n')||'无'));
    det.push('【冲突待选·默认保留L1】'+((pl.conflicts||[]).map(x=>x.target+'/'+x.rel+'（原 '+String(x.oldSha256||'').slice(0,8)+' / 新 '+String(x.newSha256||'').slice(0,8)+'）').join('\n')||'无'));
    det.push('【跳过·SHA相同】'+((pl.skip||[]).length)+' 项');
    det.push('【排除·白名单外保留】'+((pl.excluded||[]).length)+' 项');
    $('ovDetail').textContent=det.join('\n\n');
    $('ovDetail').style.display='block';
    $('ovConfRow').style.display=(pl.conflicts||[]).length?'flex':'none';
    $('ovApplyBtn').disabled=!((pl.overlay||[]).length||(pl.add||[]).length);
    $('ovMsg').textContent='预览完成：'+p.summary['覆盖']+' · '+p.summary['补充']+' · '+p.summary['保留不动']+' · '+p.summary['冲突待选'];
  }catch(e){toast('预览失败：'+e.message,true);}
}
function ovApply(){
  if(!pbCall('extOverlayApply'))return;
  if(!PB.plan){toast('请先生成三栏预览',true);return;}
  const takeNew=$('ovTakeNew')&&$('ovTakeNew').checked;
  const pl=PB.plan.raw.plan;
  const decisions={};
  if(takeNew)(pl.conflicts||[]).forEach(c=>{decisions[c.rel]='new';});
  try{
    B.extOverlayApply(JSON.stringify({l2:PB.plan.l2,targets:PB.plan.targets,decisions:decisions}));
    $('ovApplyBtn').disabled=true;
    toast('正在执行定向覆盖（.tmp 原子写 + 整批可回滚）…');
  }catch(e){toast('执行失败：'+e.message,true);}
}
function renderOverlayStatus(d){
  if(d.phase==='done'){
    PB.lastTask=d.taskId;$('ovUndoBtn').disabled=false;
    toast('定向覆盖完成：覆盖 '+(d.overlay||0)+' 项 / 补充 '+(d.add||0)+' 项 / 冲突保留 '+(d.conflicts||0)+' 项；已清理 SW 缓存');
    refreshPublic();$('ovSwitchBtn').disabled=false;
  }else if(d.phase==='failed')toast('定向覆盖失败（已整批回滚恢复 L1 原状）：'+(d.error||''),true);
  else if(d.phase==='undone'){toast('已撤销：恢复 '+d.restored+' 项，夜雨原 UI 与被覆盖文件 SHA256 已还原');$('ovUndoBtn').disabled=true;refreshPublic();}
  else if(d.phase==='switched'){toast('已切换激活 UI：'+(d.ui||'')+'（只换激活清单与挂载，不搬文件、不重导 30G）');}
  else if(d.phase==='planning'||d.phase==='applying'||d.phase==='undo')toast('定向合成进行中：'+d.phase);
}
function ovUndo(){
  if(!pbCall('extOverlayUndo'))return;
  try{B.extOverlayUndo(PB.lastTask||'');}catch(e){toast('撤销失败：'+e.message,true);}
}
function ovSwitch(){
  if(!pbCall('extOverlaySwitchUi'))return;
  const name=$('ovL2').value;
  if(!name){toast('请选择要前置激活的 UI 扩展',true);return;}
  try{
    const r=JSON.parse(B.extOverlaySwitchUi(JSON.stringify({name:name})));
    toast('已切换：'+r.ui+' 前置激活（白名单 '+r.whitelist.length+' 项）');
  }catch(e){toast('切换失败：'+e.message,true);}
}
function renderOverlayTables(st){
  const el=$('ovAdv');if(!el)return;
  el.textContent='白名单（允许覆盖）：'+(st.allow||[]).join('、')
    +'\n排除表（默认不覆盖）：'+(st.exclude||[]).join('、')
    +'\n特例放行文件：'+(st.extraFiles||[]).join('、')
    +'\n高级编辑：localStorage geweisha.overlayAllow / geweisha.overlayExclude（JSON 数组，改后重开设置页生效）；默认规则保守。';
}
function bindPublic(){
  const plan=$('ovPlanBtn');if(plan)plan.onclick=ovPlan;
  const app=$('ovApplyBtn');if(app)app.onclick=ovApply;
  const undo=$('ovUndoBtn');if(undo)undo.onclick=ovUndo;
  const sw=$('ovSwitchBtn');if(sw)sw.onclick=ovSwitch;
  const adv=$('ovAdvBtn');if(adv)adv.onclick=()=>{
    if(!pbCall('extOverlayStatus'))return;
    try{
      const st=JSON.parse(B.extOverlayStatus());
      renderOverlayTables(st);
      $('ovAdv').style.display='block';
      PB.lastTask=PB.lastTask||st.lastTask;
      if(PB.lastTask)$('ovUndoBtn').disabled=false;
    }catch(e){toast('读取白名单失败：'+e.message,true);}
  };
}
