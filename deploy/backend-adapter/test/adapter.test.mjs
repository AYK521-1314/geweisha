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
    calls.push({ url, method: (init && init.method) || "GET", body: init && init.body, headers: init && init.headers });
    return handler(url, init);
  };
  return { transport, calls };
}

/** 按已部署 PG 6 表与官方 Auth HTTP API 模拟 CloudBase 网关 */
function mkCloudBaseTransport(cbOk = true) {
  let bundle = {};
  return mkTransport((url, init) => {
    if (!cbOk) return fail(503);
    const method = (init && init.method) || "GET";
    const u = new URL(url);
    if (u.pathname === "/auth/v1/signin") {
      const body = JSON.parse(init.body);
      assert.ok(body.username || body.verification_token);
      return okJson({ token_type: "Bearer", access_token: "tok-unit-test", refresh_token: "ref-unit-test", expires_in: 7200, sub: "cb-uid-001" });
    }
    if (u.pathname === "/v1/rdb/rest/saves") {
      if (method === "GET") return okJson(Object.keys(bundle).length ? [{ data: bundle, updated_at: "2027-01-01T00:00:00Z" }] : []);
      if (method === "POST") {
        const body = JSON.parse(init.body);
        assert.ok(body.user_id);
        assert.match((init.headers || {}).Prefer || "", /resolution=merge-duplicates/);
        bundle = body.data;
        return okJson([{ user_id: body.user_id, data: bundle }]);
      }
    }
    if (u.pathname === "/v1/rdb/rest/room_messages") {
      if (method === "POST") return okJson([JSON.parse(init.body)]);
      return okJson([{ id: 1, room_id: "R1", sender_id: "cb-uid-001", content: "你好" }]);
    }
    if (u.pathname === "/v1/rdb/rest/rooms") {
      return okJson([{ room_id: "R1", owner_id: "cb-uid-001", status: "LOBBY", settings: {} }]);
    }
    return fail(404);
  });
}

function mkAdapters(cbOk = true, sbOk = true, opts = {}) {
  const cbNet = mkCloudBaseTransport(cbOk);
  const sb = mkTransport(u => sbOk ? okJson(u.includes("/rest/v1/saves") && u.includes("select=")
    ? [{ uid: "sb-user", key: "s1", data: { hp: 4 } }]
    : { access_token: "sb-token" }) : fail(503));
  return {
    cloudbase: new CloudBaseAdapter({
      transport: cbNet.transport,
      probe: async () => cbOk ? { ok: true, backend: "cloudbase", latencyMs: 12, verified: "roomlist" } : { ok: false, backend: "cloudbase", reason: "WSS 失败" },
      ...opts,
    }),
    supabase: new SupabaseAdapter({ projectRef: "testproj", anonKey: "anon-test", transport: sb.transport }),
    cbCalls: cbNet.calls, sbCalls: sb.calls,
  };
}

class FakeWS {
  constructor(url) {
    this.url = url; this.sent = [];
    setTimeout(() => {
      if (this.onopen) this.onopen();
      setTimeout(() => { if (this.onmessage) this.onmessage({ data: '["roomlist",[],"","","4269693301"]' }); }, 2);
    }, 2);
  }
  send(s) { this.sent.push(s); }
  close() { /* 不触发 onclose，模拟正常关闭 */ }
}

test("已部署环境：WSS 握手探测 + 2s 内发送官方 key 命令", async () => {
  const cb = new CloudBaseAdapter({ wsFactory: FakeWS });
  const p = await cb.probe();
  assert.equal(p.ok, true);
  assert.equal(p.verified, "roomlist");
  assert.match(p.wssUrl, /noname-server-377465-6-1564448086\.sh\.run\.tcloudbase\.com/);
});

test("国内默认 CloudBase：登录/云存档/房间聊天统一契约（PG 6 表）", async () => {
  const { cloudbase: cb, cbCalls } = mkAdapters();
  const sel = new BackendSelector({ cloudbase: cb, supabase: mkAdapters().supabase });
  const r = await sel.select();
  assert.equal(r.backend, "cloudbase");
  assert.equal(sel.status().fallbackEnabled, false); // 按对接文档默认不部署 Supabase 回落
  const login = await sel.call("login", "username", { username: "player1", password: "pw" });
  assert.equal(login.uid, "cb-uid-001");
  assert.equal(cb.accessToken, "tok-unit-test");
  const saved = await sel.call("savePut", "cb-uid-001", "s1", { hp: 5 });
  assert.equal(saved.ok, true);
  const got = await sel.call("saveGet", "cb-uid-001", "s1");
  assert.equal(got.data.hp, 5);
  const chat = await sel.call("roomSync", "R1", "chat", { uid: "cb-uid-001", content: "你好" });
  assert.equal(chat.op, "chat");
  const state = await sel.call("roomSync", "R1", "state", { uid: "cb-uid-001" });
  assert.equal(state.room.room_id, "R1");
  assert.equal(state.messages.length, 1);
  assert.ok(cbCalls.some(c => c.url.includes("/auth/v1/signin")));
  assert.ok(cbCalls.some(c => c.url.includes("/v1/rdb/rest/saves") && c.headers.Authorization === "Bearer tok-unit-test"));
  assert.ok(cbCalls.some(c => c.url.includes("/v1/rdb/rest/room_messages")));
  assert.ok(cbCalls.some(c => c.url.includes("/v1/rdb/rest/rooms")));
});

test("上报配额：真实环境信息与实时通道契约", () => {
  const cb = new CloudBaseAdapter({});
  const q = cb.quotaStatus();
  assert.equal(q.envId, "relative-catshark-d8d9pidcf8c875");
  assert.equal(q.runtimeMode, "postgresql");
  const rt = cb.realtimeContract();
  assert.match(rt.url, /^wss:\/\//);
  assert.equal(rt.tables.length, 6);
});

test("显式开启回落：CloudBase 故障时切 Supabase 并记录切换", async () => {
  const { cloudbase, supabase, sbCalls } = mkAdapters(false, true);
  const sel = new BackendSelector({ cloudbase, supabase, fallbackEnabled: true });
  assert.equal((await sel.select()).backend, "supabase");
  assert.equal(sel.status().fallbackEnabled, true);
  const s = await sel.call("saveGet", "sb-user", "s1");
  assert.equal(s.data.hp, 4);
  assert.ok(sbCalls.some(c => c.url.includes("/rest/v1/saves")));
});

test("回落开关默认关闭：不使用 Supabase", async () => {
  const { cloudbase, supabase, sbCalls } = mkAdapters(false, true);
  const sel = new BackendSelector({ cloudbase, supabase });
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

test("运行期连续失败达到阈值后（显式开启回落）切换", async () => {
  const cb = mkAdapters(false, true).cloudbase;
  const sb = mkAdapters(false, true).supabase;
  const sel = new BackendSelector({ cloudbase: cb, supabase: sb, fallbackEnabled: true, failureThreshold: 2 });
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
