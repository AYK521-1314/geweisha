/* 戈帷杀 · 首启致谢与开源义务弹窗（GPL-3.0 上游内核 libnoname/noname v1.11.7）
   仅注入一体包私有产区；不请求网络、不收集信息、不含任何官方 B 类素材。 */
(function () {
  "use strict";
  var SEEN = "geweisha_credits_seen_v1";
  var STYLE_ID = "geweisha-credits-style";
  var CSS = [
    "#gw-credits-mask{position:fixed;inset:0;z-index:2147483000;display:flex;align-items:center;justify-content:center;",
    "background:rgba(8,11,18,.88);backdrop-filter:blur(10px);font-family:'Barlow',system-ui,-apple-system,'PingFang SC','Noto Sans CJK SC',sans-serif}",
    "#gw-credits-card{position:relative;width:min(720px,92vw);max-height:88vh;overflow:auto;background:linear-gradient(155deg,#1C2435,#101521);",
    "color:#F4EFE6;border:1px solid rgba(232,202,140,.48);padding:30px 34px;box-shadow:0 24px 72px rgba(0,0,0,.75),inset 0 0 0 5px rgba(11,14,22,.6),inset 0 0 0 6px rgba(200,164,92,.18);",
    "clip-path:polygon(0 0,calc(100% - 18px) 0,100% 18px,100% 100%,18px 100%,0 calc(100% - 18px))}",
    "#gw-credits-card .gw-seal{display:inline-grid;place-items:center;width:40px;height:40px;background:linear-gradient(145deg,#C84639,#A6342B);",
    "border:1px solid rgba(232,202,140,.52);color:#FFF3E4;font:500 22px/1 'Songti SC','Noto Serif CJK SC',serif;",
    "clip-path:polygon(0 0,calc(100% - 7px) 0,100% 7px,100% 100%,7px 100%,0 calc(100% - 7px))}",
    "#gw-credits-card h2{margin:12px 0 4px;font:500 24px/1.3 'Songti SC','Noto Serif CJK SC',serif;color:#E8CA8C;letter-spacing:.06em}",
    "#gw-credits-card .gw-sub{font:500 10px/1.5 ui-monospace,Menlo,monospace;letter-spacing:.22em;color:#8C7245}",
    "#gw-credits-card .gw-rule{height:1px;background:linear-gradient(90deg,rgba(232,202,140,.45),transparent);margin:16px 0}",
    "#gw-credits-card p{margin:9px 0;font-size:13px;line-height:1.8;color:#B9C1CE}",
    "#gw-credits-card b{color:#F4EFE6;font-weight:500} #gw-credits-card .gw-gold{color:#E8CA8C} #gw-credits-card .gw-jade{color:#62B5A3}",
    "#gw-credits-card ul{margin:8px 0;padding-left:18px;font-size:12px;line-height:1.85;color:#B9C1CE}",
    "#gw-credits-card a{color:#E8CA8C;text-decoration:none;border-bottom:1px solid rgba(232,202,140,.42)}",
    "#gw-credits-ok{margin-top:20px;border:1px solid rgba(232,202,140,.52);background:linear-gradient(135deg,#C84639,#A6342B);color:#FFF3E4;",
    "padding:11px 26px;font:500 13px/1.2 inherit;letter-spacing:.06em;cursor:pointer;",
    "clip-path:polygon(0 0,calc(100% - 8px) 0,100% 8px,100% 100%,8px 100%,0 calc(100% - 8px))}",
    "#gw-credits-ok:hover{background:linear-gradient(135deg,#D45142,#C84639)}"
  ].join("");

  function injectStyle() {
    if (document.getElementById(STYLE_ID)) return;
    var s = document.createElement("style");
    s.id = STYLE_ID;
    s.textContent = CSS;
    (document.head || document.documentElement).appendChild(s);
  }

  function buildCard() {
    var mask = document.createElement("div");
    mask.id = "gw-credits-mask";
    var card = document.createElement("div");
    card.id = "gw-credits-card";
    card.innerHTML =
      '<div class="gw-seal" aria-hidden="true">戈</div>' +
      '<h2>致谢与开源义务</h2>' +
      '<div class="gw-sub">GEWEISHA · OPEN SOURCE NOTICE · FIRST LAUNCH</div>' +
      '<div class="gw-rule"></div>' +
      '<p><b>戈帷杀</b>是独立开源同人项目，以 <b class="gw-gold">libnoname/noname v1.11.7</b>（GPL-3.0）为上游内核，' +
      '仅在外层挂接「设置 → 扩展管理 → 戈帷杀扩展中心」与首启声明，<b>不是上游官方客户端、不冒充任何官方身份、不提供充值或真实支付；不连三国杀官方（游卡）服务器与商业服务；本体上游为 libnoname/noname（GPL-3.0），上游官方更新在游戏内直接检测并更新</b>。</p>' +
      '<p><b>开源义务（GPL-3.0）：</b>本派生版本与改动部分以 GPL-3.0 公开源码；完整保留上游版权声明、许可证原文与作者署名；' +
      '不以本项目名义暗示原作者背书，不删除或篡改上游许可与署名信息。</p>' +
      '<ul>' +
      '<li>启动即进入游戏本体，无需先导入扩展包；对局界面、武将技能、判定与结算规则、联机协议均沿用上游原生实现。</li>' +
      '<li>扩展中心内容归各仓库原作者所有，按各自原许可证聚合展示并逐仓署名，非本项目原创、非官方内容。</li>' +
      '<li>功能永久免费非商业；导入与下载只走用户主动选择与官方开放接口，文件仅落本机应用私有目录。</li>' +
      '</ul>' +
      '<p><span class="gw-jade">完整 88 仓逐仓署名与许可证清单：</span>' +
      '<a href="https://github.com/AYK521-1314/geweisha#credits" target="_blank" rel="noopener">查看致谢名单 ↗</a></p>' +
      '<button id="gw-credits-ok" type="button">已知悉，进入游戏</button>';
    mask.appendChild(card);
    mask.querySelector("#gw-credits-ok").onclick = function () {
      try { localStorage.setItem(SEEN, "1"); } catch (e) {}
      mask.remove();
    };
    return mask;
  }

  function show(force) {
    injectStyle();
    if (!force) {
      try { if (localStorage.getItem(SEEN) === "1") return; } catch (e) {}
    }
    if (document.getElementById("gw-credits-mask")) return;
    (document.body || document.documentElement).appendChild(buildCard());
  }

  window.geweishaShowCredits = function () { show(true); };
  function boot() {
    if (!document.body) { setTimeout(boot, 30); return; }
    show(false);
  }
  boot();
})();
