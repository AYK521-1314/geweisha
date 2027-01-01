#!/usr/bin/env python3
"""M27 本地可复跑验收：官方联机服务端 + 双客户端建房/加入/对牌转发/扩展一致性/限流/薄壳产物。

说明：Render 云端部署、Supabase 云端初始化与双真机（含鸿蒙）验收需凭据与实机，
本脚本不冒称已执行；输出报告会明确列出未实测项。
"""
import json
import os
import re
import subprocess
import sys
import time
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SERVER = ROOT / "deploy/noname-server"
TMP = Path("/root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1dac-207517528000/m27/acceptance")
APK = ROOT / "内测产物/M27/geweisha-M27-联机薄壳.apk"
REPORT = ROOT / "内测产物/M27/m27_验收报告.json"

NODE_E2E = r"""
import WebSocket from 'ws';
const PORT = 18092;
const URL = `ws://127.0.0.1:${PORT}`;
function open() {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(URL);
    const inbox = [];
    const waiters = [];
    ws.on('message', raw => {
      const t = raw.toString();
      let m = t;
      if (t !== 'heartbeat') { try { m = JSON.parse(t); } catch {} }
      const i = waiters.findIndex(w => w.pred(m));
      if (i >= 0) { const w = waiters.splice(i,1)[0]; clearTimeout(w.timer); w.resolve(m); }
      else inbox.push(m);
    });
    ws.wait = (pred, ms=4000, label='') => {
      const i = inbox.findIndex(pred);
      if (i >= 0) return Promise.resolve(inbox.splice(i,1)[0]);
      return new Promise((resolve, reject) => {
        const timer = setTimeout(() => reject(new Error('wait timeout: '+label)), ms);
        waiters.push({pred, resolve, timer});
      });
    };
    ws.sendJson = a => ws.send(JSON.stringify(a));
    ws.on('open', () => resolve(ws));
    ws.on('error', reject);
  });
}
const send = (ws, a) => ws.send(JSON.stringify(a));
const run = async () => {
  const out = {};
  const health = await (await fetch(`http://127.0.0.1:${PORT}/api/health`)).json();
  out.health = health;
  const A = await open();
  const rlA = await A.wait(m => m[0] === 'roomlist', 4000, 'roomlistA');
  out.wsidA = rlA[4];
  send(A, ['server','key',['KEY_A','1.11.7']]);
  send(A, ['server','changeAvatar','玩家A','caocao']);
  const createdP = A.wait(m => m[0] === 'createroom', 4000, 'createroom');
  send(A, ['server','create','KEY_A','玩家A','caocao',{mode:'identity',number:8},'identity']);
  const created = await createdP;
  out.roomCode = created[1];
  send(A, ['server','config',{mode:'identity',number:8,gameStarted:false}]);
  const rosterA = [{name:'标准武将',version:'1.0',kind:'gameplay'},{name:'手杀ui',version:'1.0',kind:'cosmetic'}];
  send(A, ['server','extRoster','KEY_A',rosterA]);
  await new Promise(r => setTimeout(r, 80));

  const B = await open();
  const rlB = await B.wait(m => m[0] === 'roomlist', 4000, 'roomlistB');
  out.wsidB = rlB[4];
  out.roomVisible = rlB[1].some(r => Array.isArray(r) && r[4] === out.roomCode && r[3] === 1);
  send(B, ['server','key',['KEY_B','1.11.7']]);
  const onconnP = A.wait(m => m[0] === 'onconnection' && m[1] === out.wsidB, 4000, 'onconnection');
  send(B, ['server','enter',out.roomCode,'玩家B','caocao']);
  await onconnP;
  const gotA = await B.wait(m => m[0] === 'extRoster' && m[2] === out.roomCode, 4000, 'peerRosterToB');
  out.rosterAReceived = gotA[3];

  const rosterB = [
    {name:'标准武将',version:'2.0',kind:'gameplay'},
    {name:'新武将包',version:'3.1',kind:'gameplay'},
    {name:'语音包',version:'1.0',kind:'cosmetic'},
  ];
  send(B, ['server','extRoster',out.roomCode,rosterB]);
  const gotB = await A.wait(m => m[0] === 'extRoster' && m[1] === out.wsidB, 4000, 'peerRosterToA');
  out.rosterBReceived = gotB[3];

  // 对牌/选将消息原样转发（走官方协议 onmessage / send）
  B.send('gameplay-select-general-json');
  const relayed = await A.wait(m => m[0] === 'onmessage' && m[1] === out.wsidB, 4000, 'gameplayRelay');
  out.gameplayRelay = relayed[2];
  send(A, ['server','send',out.wsidB,'gameplay-host-reply']);
  const reply = await B.wait(m => m === 'gameplay-host-reply', 4000, 'hostReply');
  out.hostReply = reply;

  // 满员限流（maxRoomMembers=2 含房主 + B，第三个应收到 denied number）
  const C = await open();
  send(C, ['server','key',['KEY_C','1.11.7']]);
  const deniedP = C.wait(m => m[0] === 'denied', 4000, 'roomFullDenied');
  send(C, ['server','enter',out.roomCode,'玩家C','caocao']);
  out.roomFullDenied = (await deniedP)[1];
  C.close();

  A.send('heartbeat'); B.send('heartbeat');
  await new Promise(r => setTimeout(r, 80));
  out.aliveAfterHeartbeat = A.readyState === 1 && B.readyState === 1;
  A.close(); B.close();
  await new Promise(r => setTimeout(r, 60));
  console.log(JSON.stringify(out));
};
run().catch(e => { console.error(e); process.exit(1); });
"""


def run(cmd, cwd=None, env=None, timeout=120):
    p = subprocess.run(cmd, cwd=cwd, env=env, capture_output=True, text=True, timeout=timeout)
    return p.returncode, p.stdout, p.stderr


def main():
    TMP.mkdir(parents=True, exist_ok=True)
    checks = {}

    # 1. 服务端单元测试
    rc, out, err = run(["node", "--test", "test/server.test.mjs"], cwd=SERVER, timeout=60)
    checks["server_unit"] = {"pass": rc == 0 and "# pass 2" in out, "tap": out.strip().splitlines()[-4:]}

    # 2. 启动本地官方协议服务端并跑双客户端 E2E
    env = os.environ.copy()
    env.update({"PORT": "18092", "MAX_ROOM_MEMBERS": "2", "MAX_PER_IP": "20"})
    srv = subprocess.Popen(["node", "src/entry.mjs"], cwd=SERVER, env=env,
                           stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    try:
        ok_health = False
        for _ in range(60):
            try:
                import urllib.request
                with urllib.request.urlopen("http://127.0.0.1:18092/api/health", timeout=0.3) as r:
                    ok_health = r.status == 200
                    break
            except Exception:
                time.sleep(0.05)
        js_path = SERVER / "test/_m27_e2e.mjs"  # 与 ws 同包目录，确保 ESM 解析依赖
        js_path.write_text(NODE_E2E, encoding="utf-8")
        try:
            rc, out, err = run(["node", str(js_path)], cwd=SERVER, timeout=60)
        finally:
            js_path.unlink(missing_ok=True)
        e2e = json.loads(out.strip().splitlines()[-1]) if rc == 0 else {"error": err}
        checks["two_client_e2e"] = {
            "pass": rc == 0 and ok_health and e2e.get("roomVisible") and e2e.get("gameplayRelay") == "gameplay-select-general-json"
                    and e2e.get("hostReply") == "gameplay-host-reply" and e2e.get("roomFullDenied") == "number"
                    and e2e.get("aliveAfterHeartbeat"),
            "detail": e2e,
        }
    finally:
        srv.terminate()
        try:
            srv.wait(timeout=5)
        except subprocess.TimeoutExpired:
            srv.kill()

    # 3. Java 侧扩展一致性比对（gameplay 告警、cosmetic 忽略）
    cp = str(ROOT / "src/core/build/classes/java/main")
    local = json.dumps([{"name": "标准武将", "version": "1.0", "kind": "gameplay"}], ensure_ascii=False)
    remote = json.dumps(e2e.get("rosterBReceived", []), ensure_ascii=False)
    rc, out, err = run(["java", "-cp", cp, "com.sgsreplica.core.extslot.M27Cli", "diff", local, remote], timeout=30)
    diff = json.loads(out.strip()) if rc == 0 else {}
    rc2, out2, _ = run(["java", "-cp", cp, "com.sgsreplica.core.extslot.M27Cli", "diff",
                        json.dumps([{"name": "手杀ui", "version": "1.0", "kind": "cosmetic"}]),
                        json.dumps([{"name": "语音包", "version": "2.0", "kind": "cosmetic"}])], timeout=30)
    diff_cosmetic = json.loads(out2.strip()) if rc2 == 0 else {}
    checks["extension_compat"] = {
        "pass": diff.get("warn") is True and "双方扩展不同，武将可能无法互选" in diff.get("message", "")
                and "新武将包@3.1" in diff.get("message", "")
                and diff_cosmetic.get("warn") is False,
        "gameplay_diff": diff,
        "cosmetic_only_diff": diff_cosmetic,
    }

    # 4. 默认联机地址预填与不覆盖用户地址
    tmp_dir = TMP / "libconfig"
    tmp_dir.mkdir(parents=True, exist_ok=True)
    rc, out, _ = run(["java", "-cp", cp, "com.sgsreplica.core.extslot.M27Cli", "ensure", str(tmp_dir)], timeout=30)
    checks["default_server_prefill"] = {
        "pass": rc == 0 and out.strip() == "wss://geweisha-noname-server.onrender.com",
        "server": out.strip(),
    }

    # 5. 合规门禁与 M26 回归
    rc, out, _ = run(["python3", "tools/check_banned_assets.py"], cwd=ROOT, timeout=120)
    checks["banned_assets_gate"] = {"pass": rc == 0 and "PASS" in out, "tail": out.strip().splitlines()[-1:]}
    m26_report = ROOT / "内测产物/M26/m26_验收报告.json"
    m26 = json.loads(m26_report.read_text(encoding="utf-8")) if m26_report.exists() else {}
    checks["m26_regression"] = {"pass": bool(m26.get("PASS")), "mode": m26.get("mode")}

    # 6. APK 签名与 M27 入口资产
    apk_ok = False
    apk_info = {}
    if APK.exists():
        rc, out, _ = run(["/opt/android-sdk/build-tools/36.0.0/apksigner", "verify", "--print-certs", str(APK)], timeout=30)
        import hashlib
        import zipfile
        sha = hashlib.sha256(APK.read_bytes()).hexdigest()
        with zipfile.ZipFile(APK) as z:
            imp = z.read("assets/m26_import/index.html").decode("utf-8")
            hall = z.read("assets/shousha_lobby/index.html").decode("utf-8")
            lobby_js = z.read("assets/shousha_lobby/src/shousha/shoushaLobby.js").decode("utf-8")
        apk_info = {
            "bytes": APK.stat().st_size,
            "sha256": sha,
            "signed": "Signer #1" in out,
            "online_panel": "extRoster" in imp and "doCreate" in imp,
            "hall_entry": "gw-online-entry" in hall and "extOpenPanel" in hall and "好友同局联机" in lobby_js,
        }
        apk_ok = apk_info["signed"] and apk_info["online_panel"] and apk_info["hall_entry"]
    checks["thin_shell_apk"] = {"pass": apk_ok, "detail": apk_info}

    # 7. HTML / 内联 JS 语法
    html_ok = True
    for p in [ROOT / "src/android-build/hall_assets/m26_import/index.html",
              ROOT / "src/android-build/hall_assets/shousha_lobby/index.html"]:
        text = p.read_text(encoding="utf-8")
        class P(HTMLParser):
            pass
        try:
            P().feed(text)
        except Exception:
            html_ok = False
        scripts = re.findall(r"<script(?![^>]*src=)(?![^>]*importmap)[^>]*>(.*?)</script>", text, re.S)
        for i, js in enumerate(scripts):
            f = TMP / f"inline_{p.stem}_{i}.js"
            f.write_text(js, encoding="utf-8")
            rc, _, _ = run(["node", "--check", str(f)], timeout=20)
            if rc != 0:
                html_ok = False
    checks["html_js_syntax"] = {"pass": html_ok}

    all_pass = all(c["pass"] for c in checks.values())
    result = {
        "milestone": "M27",
        "mode": "local_acceptance",
        "PASS": all_pass,
        "checks": checks,
        "not_executed": [
            "Render 云端 Blueprint 部署与 wss://geweisha-noname-server.onrender.com 公网联通（缺 RENDER_API_KEY/部署凭据）",
            "Supabase 云端执行 m27_room_ext_roster.sql 与账号/云存档/房间聊天 E2E（缺 Supabase 凭据）",
            "两台真机（含一台鸿蒙）安装同一版本建房→加入→选将→对牌→结算回大厅",
            "对局中网络闪断后续局实测：本体自带 reconnect_info / 重连机制按上游能力实现，但未真机验证",
        ],
        "architecture": {
            "match_sync": "libnoname/noname v1.11.7 packages/server 官方 WebSocket 协议（Render 免费机）",
            "accounts_cloudsave_chat": "Supabase（沿用 M10/M23 免费后端）",
            "official_server": "不接入官方服务器、不破解官方联机",
        },
    }
    REPORT.parent.mkdir(parents=True, exist_ok=True)
    REPORT.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"PASS": all_pass, "checks": {k: v["pass"] for k, v in checks.items()}},
                     ensure_ascii=False, indent=2))
    return 0 if all_pass else 1


if __name__ == "__main__":
    sys.exit(main())
