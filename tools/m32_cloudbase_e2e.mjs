#!/usr/bin/env node
// M32 CloudBase 真环境端到端联调（只读验收 + 自清理写入，不落任何密码/Token）
// 用法：GEWEISHA_TEST_USER=xxx GEWEISHA_TEST_PASS=xxx node tools/m32_cloudbase_e2e.mjs
// 凭据仅走运行时环境变量；测试写入在 finally 中复原/删除。

import { writeFileSync, mkdirSync } from "node:fs";
import { CloudBaseAdapter } from "../deploy/backend-adapter/src/CloudBaseAdapter.mjs";

const ROOT = new URL("../", import.meta.url);
const user = process.env.GEWEISHA_TEST_USER;
const pass = process.env.GEWEISHA_TEST_PASS;
const checks = {};
const cb = new CloudBaseAdapter({});
const uidExpected = "2138926701387784193";

function set(name, passOk, detail) {
  checks[name] = { pass: !!passOk, ...detail };
}

async function cleanChat(id) {
  if (!id) return;
  try { await cb._call(`/v1/rdb/rest/room_messages?id=eq.${encodeURIComponent(id)}`, { method: "DELETE" }); } catch { /* 尽力清理 */ }
}

async function main() {
  set("credentials_from_env", !!(user && pass), { note: "凭据仅从环境变量读取，不入库" });
  if (!user || !pass) throw new Error("缺少 GEWEISHA_TEST_USER / GEWEISHA_TEST_PASS");

  // 1. 联机 WSS 真连
  const probe = await cb.probe();
  set("wss_probe", probe.ok && probe.verified === "roomlist", {
    latencyMs: probe.latencyMs, verified: probe.verified, wssUrl: probe.wssUrl,
  });

  // 2. 用户名密码登录（HTTP API /auth/v1/signin）
  const login = await cb.login("username", { username: user, password: pass });
  set("login", login.ok && login.uid === uidExpected && !!cb.accessToken, {
    uid: login.uid, expectedUid: uidExpected, loginProvider: login.loginProvider, expiresIn: login.expiresIn,
  });

  // 3. profiles 本人资料
  const profiles = await cb._call("/v1/rdb/rest/profiles?select=*&limit=10");
  const me = Array.isArray(profiles) ? profiles.find(r => r.id === login.uid) : null;
  set("profiles", !!me, { found: !!me, nickname: me ? me.nickname : null });

  // 4~6. 云存档整包读写与复原（不得破坏原有 lv/hero 等键）
  const key = "m32_live_probe";
  const before = await cb.saveGet(login.uid, key);
  const originalBundle = before.bundle || {};
  const originalUpdatedAt = before.updated_at;
  const probePayload = { ok: true, marker: "m32_e2e", at: new Date().toISOString() };
  let restored = false;
  try {
    await cb.savePut(login.uid, key, probePayload);
    const after = await cb.saveGet(login.uid, key);
    set("save_put_get", after.data && after.data.marker === "m32_e2e"
      && after.bundle.lv === originalBundle.lv && after.bundle.hero === originalBundle.hero,
      { originalKeys: Object.keys(originalBundle), readbackMarker: after.data && after.data.marker });
  } finally {
    // 用 PATCH 精确还原原整包与原 updated_at，再移除测试 key
    const clean = { ...originalBundle };
    delete clean[key];
    await cb._call(`/v1/rdb/rest/saves?user_id=eq.${encodeURIComponent(login.uid)}`, {
      method: "PATCH",
      headers: { Prefer: "return=representation" },
      body: JSON.stringify({ data: clean, updated_at: originalUpdatedAt }),
    });
    const verify = await cb.saveGet(login.uid, key);
    restored = verify.data === null && JSON.stringify(verify.bundle) === JSON.stringify(clean);
    set("save_restored", restored, { remainingKeys: Object.keys(verify.bundle || {}) });
  }

  // 7. 房间只读查询
  const join = await cb.roomSync("R_LIVE_PROBE", "join", { uid: login.uid });
  const state = await cb.roomSync("R_LIVE_PROBE", "state", { uid: login.uid });
  set("room_state", join.ok && state.ok && Array.isArray(state.messages), {
    roomExists: join.exists, messageCount: state.messages.length,
  });

  // 8. 聊天写入默认跳过：实测 RLS 只给测试账号 SELECT/INSERT，DELETE 被静默过滤（返回 204 但行仍在），
  //    故默认只读验证，避免重复运行污染线上表。显式设 GEWEISHA_E2E_WRITE_CHAT=1 才写测（需管理员清理）。
  if (process.env.GEWEISHA_E2E_WRITE_CHAT === "1") {
    let chatId = null;
    try {
      const chat = await cb.roomSync("R_LIVE_PROBE", "chat", {
        uid: login.uid, senderName: "联机测试号", content: "M32 E2E 探针",
      });
      chatId = chat.rows && chat.rows[0] && chat.rows[0].id;
      set("chat_insert", !!chatId, { insertedId: chatId ? String(chatId) : null });
    } catch (e) {
      set("chat_insert", false, { reason: e.message });
    } finally {
      await cleanChat(chatId);
    }
  } else {
    set("chat_write_policy", true, {
      note: "RLS 未授予测试账号 DELETE；默认只读避免污染 room_messages，写测需管理员清理",
    });
  }

  // 9. RLS 越权读他人数据应返回 0 条
  const other = await cb._call("/v1/rdb/rest/saves?user_id=eq.999999999999&select=data");
  set("rls_isolation", Array.isArray(other) && other.length === 0, { otherUserRows: Array.isArray(other) ? other.length : -1 });

  // 10. 双客户端同时握手与 key 协议 / heartbeat 回发
  const pair = await new Promise(resolve => {
    const ws1 = new WebSocket(cb.wssUrl), ws2 = new WebSocket(cb.wssUrl);
    const out = { a: false, b: false, keySent: false, heartbeatEcho: false, denied: false };
    let n = 0;
    const done = () => { if (++n >= 2) { try { ws1.close(); ws2.close(); } catch {} resolve(out); } };
    [ws1, ws2].forEach((ws, idx) => {
      const flag = idx === 0 ? "a" : "b";
      ws.onopen = () => {
        out[flag] = true;
        try { ws.send(JSON.stringify(["server", "key", [`gw-e2e-${idx}`, "1.11.7"]])); if (idx === 0) out.keySent = true; } catch {}
        try { ws.send("heartbeat"); } catch {}
      };
      ws.onmessage = (ev) => {
        const s = String(ev.data || "");
        if (s === "heartbeat" || s === '["heartbeat"]') out.heartbeatEcho = true;
        if (s.startsWith('["denied"')) out.denied = true;
        if (s.startsWith('["roomlist"')) done();
      };
      ws.onerror = done;
      setTimeout(done, 4000);
    });
  });
  // 服务端心跳为 60s 周期，短时 E2E 不等待；heartbeatEcho 仅作观察项，
  // 客户端回发心跳逻辑已在 m26_import/index.html 与官方协议对接中实现。
  set("dual_wss_handshake", pair.a && pair.b && pair.keySent && !pair.denied, {
    ...pair, note: "heartbeatEcho 为 60s 周期观察项，不作为短时验收条件",
  });
}

main()
  .catch(e => { checks.fatal = { pass: false, error: String(e && e.message || e) }; })
  .finally(() => {
    const report = {
      PASS: Object.values(checks).every(c => c.pass),
      envId: cb.envId, uid: checks.login && checks.login.uid,
      checks,
      secretsStored: false,
    };
    const p = new URL("内测产物/M32/m32_cloudbase_E2E报告.json", ROOT);
    mkdirSync(new URL("内测产物/M32/", ROOT), { recursive: true });
    writeFileSync(p, JSON.stringify(report, null, 2) + "\n", "utf8");
    console.log(JSON.stringify(report, null, 2));
    process.exit(report.PASS ? 0 : 1);
  });
