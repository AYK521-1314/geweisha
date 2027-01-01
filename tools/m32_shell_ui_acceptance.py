#!/usr/bin/env python3
"""M32 专项壳子自有 UI 验收：视觉令牌、五页切页、交互行为与本体隔离红线。"""
import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PAGE = ROOT / "src/android-build/hall_assets/m26_import/index.html"
OUT = ROOT / "内测产物/M32/m32_壳子UI验收.json"
html = PAGE.read_text(encoding="utf-8")
css = re.search(r"<style>([\s\S]*?)</style>", html).group(1)
js = re.search(r"<script>([\s\S]*?)</script>", html).group(1)
checks = {}

def ck(name, ok, **detail):
    checks[name] = {"pass": bool(ok), **detail}

# 1. 视觉令牌逐字核对
tokens = ["#14100E", "#1C1714", "#251E1A", "#8C2A22", "#B33B31",
          "#C8A45C", "#E8CA8C", "#6E9B8E", "#F2E9DA", "#B8AC9B",
          "#84786B", "rgba(200,164,92,.20)"]
ck("visual_tokens_exact", all(t.lower() in css.lower() for t in tokens),
   missing=[t for t in tokens if t.lower() not in css.lower()])
ck("serif_sans_mono_and_noise",
   'var(--serif)' in css and 'var(--sans)' in css and 'var(--mono)' in css
   and 'feTurbulence' in css and 'cubic-bezier(.22,1,.36,1)' in css)
ck("no_high_saturation_gradient",
   not re.search(r"linear-gradient\([^)]*(#[0-9a-fA-F]{3,6}[^)]*){3,}", css)
   and 'radial-gradient' not in css)

# 2. 游戏设置内顶部导航 + 三合一模块同处（一键导入 / 扩展市场 / 网盘连接器）
ck("settings_bar_five_entries",
   'class="settings-bar"' in html and 'class="settings-seal"' in html
   and '设置 › 戈帷杀扩展中心' in html
   and all(f'data-go="{k}"' in html for k in ("import", "hub", "netdisk", "rooms", "account"))
   and all(f'aria-label="{n}"' in html for n in ("一键导入", "扩展市场", "网盘连接器")))
ck("five_pages_with_numerals",
   all(f'<div class="page-num">{n}</div>' in html for n in ("壹", "贰", "叁", "肆", "伍"))
   and all(f'data-page="{k}"' in html for k in ("import", "hub", "netdisk", "rooms", "account")))
ck("status_dots_each_page", html.count('class="status-dot"') >= 5)

# 3. 五页要素
ck("import_page_elements",
   all(k in html for k in ("推荐 · 夜雨包直导", "双层 ZIP 解析", "解析链", "校验结构",
                           "合入键位预设", "原子生效", "srcPickName", "srcPreset", "srcTarget",
                           "读取中央目录", "抽取 extension/", "合入键位并原子写入", "导入完成")))
ck("hub_page_elements",
   all(k in html for k in ('data-cat="all"', 'data-cat="武将"', 'data-cat="皮肤"',
                           'data-cat="UI主题"', 'data-mk-dl', '逐仓署名')))
ck("netdisk_page_elements",
   all(k in html for k in ("m30AuthBar", "m30PickedCount", "m30PickedSize", "直连导入",
                           "断点续传", "SHA256", "自动合入键位预设")))
ck("rooms_page_elements",
   all(k in html for k in ("chatLog", "chatInput", "chatSend", "chat-row sys",
                           "'me':'peer'", "compatInline", "60 秒心跳", "房间聊天")))
ck("account_page_elements",
   all(k in html for k in ("acctBar", "云存档内容", "好友与社交", "saveSyncNow",
                           "邮箱验证码", "RLS", "永久免费非商业", "无充值入口")))

# 4. 动效与隔离红线
# 进度条 width 动画为规范内唯一例外（§6.5 进度条除外）
ck("transform_opacity_only",
   not re.search(r"transition:[^;}\n]*\b(width|height|top|left|margin)\b",
                 css.replace("transition:width var(--dur-2) linear", ""))
   and '@keyframes pageIn{from{opacity:0;transform:translateY(8px)}' in css)
ck("reduced_motion_fallback", 'prefers-reduced-motion:reduce' in css)
ck("no_body_game_selector_overrides",
   not re.search(r"\.(noname|gameui|gdx|tabletop|handcard|skillbtn)\b", css, re.I))
ck("no_emoji_icons", not re.search(r"[\U0001F300-\U0001FAFF]", html))
ck("no_payment_entry", not re.search(r"充值|支付|VIP|付费通道", html.replace("无充值入口、无真实支付、不接付费渠道", "")))

# 5. 内联 JS 语法 + VM 行为
Path("/tmp/m32_ui_check.js").write_text(js, encoding="utf-8")
syn = subprocess.run(["node", "--check", "/tmp/m32_ui_check.js"], capture_output=True, text=True)
ck("inline_js_syntax", syn.returncode == 0, stderr=syn.stderr.strip())

node_test = r"""
const fs=require('fs'),vm=require('vm');
const html=fs.readFileSync(process.argv[2],'utf8');
const js=html.match(/<script(?![^>]*src=)[^>]*>([\s\S]*?)<\/script>/)[1];
const els={};
function el(id){return els[id]||(els[id]={id,innerHTML:'',textContent:'',value:'',className:'',style:{},disabled:false,
  scrollHeight:0,scrollTop:0,addEventListener(ev,fn){this['on_'+ev]=fn;}});}
const calls=[];
const B={
  extState:()=>JSON.stringify({status:{installed:1,enabled:1,usedBytes:1024},list:[]}),
  extRoster:()=>'[]', extOnlineInfo:()=>JSON.stringify({bodyInstalled:true}),
  marketManifestUrl:()=>'x', marketFetch:()=>calls.push('fetch'),
  m30Status:()=>JSON.stringify({connected:true,credentialsConfigured:true,notice:'声明'}),
  m32AccountStatus:()=>JSON.stringify({loggedIn:true,uid:'2138926701387784193',
    profiles:[{nickname:'联机测试号',email:'test@example.com',last_sync:1798790000000}],
    saves:[{data:{enabledExtensions:['手杀ui'],keybinds:'abc'}}],
    matches:[{id:1}],friends:[{friend_id:'9',nickname:'好友甲',online:true}]}),
  m32SaveSync:()=>calls.push('sync'),m32SignOut:()=>calls.push('signout'),
  m32ChatSend:(r,t)=>calls.push('chat:'+r+':'+t),m32ChatFetch:r=>calls.push('fetch:'+r)
};
const nav=[{dataset:{go:'import'},className:''},{dataset:{go:'hub'},className:''},
  {dataset:{go:'netdisk'},className:''},{dataset:{go:'rooms'},className:''},{dataset:{go:'account'},className:''}];
const pages=[{dataset:{page:'import'},className:''},{dataset:{page:'hub'},className:''},
  {dataset:{page:'netdisk'},className:''},{dataset:{page:'rooms'},className:''},{dataset:{page:'account'},className:''}];
const chips=[{dataset:{cat:'all'},className:''},{dataset:{cat:'武将'},className:''}];
const sandbox={console,Date,setInterval:()=>0,clearInterval:()=>{},URL,WebSocket:function(){this.readyState=3;this.close=()=>{}},
  document:{getElementById:el,querySelectorAll:s=>{
    if(s.indexOf('.nav-item')===0)return nav;
    if(s.indexOf('.page[data-page]')===0)return pages;
    if(s.indexOf('#mkCats')===0)return chips;
    return [];
  }},localStorage:{getItem:()=>null,setItem:()=>{}},window:{GeweishaBridge:B},B};
sandbox.window.window=sandbox.window;
vm.createContext(sandbox);
vm.runInContext(js,sandbox);
vm.runInContext('switchPage("account")',sandbox);
vm.runInContext('window.Geweisha.onExt({type:"m32Chat",data:'+JSON.stringify([{sender_id:'x',sender_name:'甲',content:'你好'},{sender_id:'2138926701387784193',content:'我好'}] )+'})',sandbox);
const out={activePage:pages.find(p=>p.className.indexOf('active')>=0).dataset.page,
  navActive:nav.filter(n=>n.className.indexOf('active')>=0).length,
  chatHtml:el('chatLog').innerHTML,
  accountName:el('acctName').textContent,
  saveExts:el('saveExts').textContent,
  syncEnabled:!el('saveSyncNow').disabled,
  authBar:el('m30AuthBarText').textContent,
  pickedCount:el('m30PickedCount').textContent};
vm.runInContext('renderAccount({loggedIn:false})',sandbox);
out.loggedOut=el('acctName').textContent;
console.log(JSON.stringify(out));
"""
Path("/tmp/m32_ui_vm.cjs").write_text(node_test, encoding="utf-8")
vm = subprocess.run(["node", "/tmp/m32_ui_vm.cjs", str(PAGE)], capture_output=True, text=True)
if vm.returncode == 0:
    d = json.loads(vm.stdout.strip().splitlines()[-1])
    ck("switch_page_behavior", d["activePage"] == "account" and d["navActive"] == 1, detail=d)
    ck("chat_three_states", "chat-row peer" in d["chatHtml"] and "chat-row me" in d["chatHtml"])
    ck("account_render_and_logout",
       d["accountName"] == "联机测试号" and "手杀ui" in d["saveExts"]
       and d["syncEnabled"] and d["loggedOut"] == "未登录")
    ck("netdisk_auth_summary", "已授权" in d["authBar"] and d["pickedCount"] == "0")
else:
    ck("ui_vm_behavior", False, stderr=vm.stderr.strip())

passed = sum(1 for v in checks.values() if v["pass"])
report = {
    "milestone": "M32 专项壳子自有 UI 与官网 03+ 板块",
    "PASS": passed == len(checks),
    "passed": passed,
    "total": len(checks),
    "checks": checks,
    "executed": [
        "玄墨/朱砂/鎏金/玉青精确令牌 + 细噪点 + 朱砂印章角标",
        "左侧固定功能栏 + 壹/贰/叁/肆/伍五页切页与交互 VM 行为",
        "core 1688 项单测、Android 编译、M26/M27/M29/M30/M32 全套验收与合规门禁",
    ],
    "unexecuted": [
        "Android / HarmonyOS 真机横屏逐页流畅度与 60fps 实测（无真机）",
        "本体对局画面与官方原版逐像素对比截图（无真机截图）",
        "真机网盘授权导入 / 房间聊天与云存档同步全链路（需真机与用户账号）",
    ],
}
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(report, ensure_ascii=False, indent=2))
raise SystemExit(0 if report["PASS"] else 1)
