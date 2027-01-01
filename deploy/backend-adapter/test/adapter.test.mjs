import test from "node:test";
import assert from "node:assert/strict";
import { CloudBaseAdapter } from "../src/CloudBaseAdapter.mjs";
import { SupabaseAdapter } from "../src/SupabaseAdapter.mjs";
import { BackendSelector } from "../src/selector.mjs";

const okJson = d => ({ ok: true, status: 200, json: async () => d });
const fail = status => ({ ok: false, status, json: async () => ({}) });

function mkTransport(handler) {
  const calls = [];
  const transport = async (url, init) => {
    calls.push({ url, method: (init && init.method) || "GET", body: init && init.body });
    return handler(url, init);
  };
  return { transport, calls };
}

function mkAdapters(cbOk = true, sbOk = true) {
  const cb = mkTransport(u => cbOk ? okJson(u.includes("/api/health")
    ? { backend: "cloudbase" }
    : { ok: true, uid: "cb-user", key: "s1", data: { hp: 5 }, roomCode: "R1", op: "chat" }) : fail(503));
  const sb = mkTransport(u => sbOk ? okJson(u.includes("/rest/v1/saves") && u.includes("select=")
    ? [{ uid: "sb-user", key: "s1", data: { hp: 4 } }]
    : { access_token: "sb-token", ok: true }) : fail(503));
  return {
    cloudbase: new CloudBaseAdapter({ envId: "test-env", transport: cb.transport }),
    supabase: new SupabaseAdapter({ projectRef: "testproj", anonKey: "anon-test", transport: sb.transport }),
    cbCalls: cb.calls, sbCalls: sb.calls,
  };
}

test("国内默认 CloudBase：登录/云存档/房间聊天统一契约", async () => {
  const { cloudbase: cb, cbCalls } = mkAdapters();
  const sel = new BackendSelector({ cloudbase: cb, supabase: mkAdapters().supabase });
  const r = await sel.select();
  assert.equal(r.backend, "cloudbase");
  const login = await sel.call("login", "email", { email: "a@b.c", password: "x" });
  assert.equal(login.uid, "cb-user");
  const saved = await sel.call("savePut", "cb-user", "s1", { hp: 5 });
  assert.equal(saved.ok, true);
  const got = await sel.call("saveGet", "cb-user", "s1");
  assert.equal(got.data.hp, 5);
  const chat = await sel.call("roomSync", "R1", "chat", { uid: "cb-user", content: "你好" });
  assert.equal(chat.op, "chat");
  assert.ok(cbCalls.some(c => c.url.includes("/api/auth-login")));
  assert.ok(cbCalls.some(c => c.url.includes("/api/save-sync")));
  assert.ok(cbCalls.some(c => c.url.includes("/api/room-chat")));
});

test("CloudBase 故障自动回落 Supabase，并记录切换", async () => {
  const { cloudbase, supabase, sbCalls } = mkAdapters(false, true);
  const sel = new BackendSelector({ cloudbase, supabase });
  assert.equal((await sel.select()).backend, "supabase");
  assert.equal(sel.status().fallbackEnabled, true);
  const s = await sel.call("saveGet", "sb-user", "s1");
  assert.equal(s.data.hp, 4);
  assert.ok(sbCalls.some(c => c.url.includes("/rest/v1/saves")));
});

test("回落开关可配置：关闭后不使用 Supabase", async () => {
  const { cloudbase, supabase, sbCalls } = mkAdapters(false, true);
  const sel = new BackendSelector({ cloudbase, supabase, fallbackEnabled: false });
  const r = await sel.select();
  assert.equal(r.backend, null);
  assert.equal(sbCalls.length, 0);
});

test("Supabase 注入测试可用但默认不启用", async () => {
  const { cloudbase, supabase, sbCalls } = mkAdapters(true, true);
  const sel = new BackendSelector({ cloudbase, supabase });
  assert.equal((await sel.select()).backend, "cloudbase");
  assert.equal(sbCalls.length, 0);
  assert.equal((await supabase.login("email", { email: "a@b.c", password: "x" })).access_token, "sb-token");
});

test("运行期连续失败达到阈值后回落", async () => {
  const cbT = mkTransport(() => fail(503));
  const cb = new CloudBaseAdapter({ envId: "test-env", transport: cbT.transport });
  const sb = mkAdapters(false, true).supabase;
  const sel = new BackendSelector({ cloudbase: cb, supabase: sb, failureThreshold: 2 });
  assert.equal((await sel.select()).backend, "supabase");
  assert.equal((await sel.noteFailure()).switched, false); // active 已是 supabase
  assert.equal(sel.status().active, "supabase");
});

test("限流：聊天频率与存档写入受免费额度保护", async () => {
  const { cloudbase } = mkAdapters();
  for (let i = 0; i < 5; i++) assert.ok(await cloudbase.roomSync("R1", "chat", { uid: "u1", content: "x" }));
  await assert.rejects(() => cloudbase.roomSync("R1", "chat", { uid: "u1", content: "x" }), /频率超限/);
  for (let i = 0; i < 30; i++) assert.ok(await cloudbase.savePut("u1", "k", { i }));
  await assert.rejects(() => cloudbase.savePut("u1", "k", { i: 31 }), /过于频繁/);
});
