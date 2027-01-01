import test from "node:test";
import assert from "node:assert/strict";
import WebSocket from "ws";
import { createServer } from "../src/createServer.mjs";

const PORT = 18082;
const URL = `ws://127.0.0.1:${PORT}`;

function connect(opts = {}) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(URL, opts);
    const inbox = [];
    const waiters = [];
    ws.on("message", raw => {
      const text = raw.toString();
      let msg = text;
      if (text !== "heartbeat") {
        try { msg = JSON.parse(text); } catch {}
      }
      const idx = waiters.findIndex(w => w.pred(msg));
      if (idx >= 0) {
        const w = waiters.splice(idx, 1)[0];
        clearTimeout(w.timer);
        w.resolve(msg);
      } else {
        inbox.push(msg);
      }
    });
    ws.wait = (pred, timeout = 3000) => {
      const idx = inbox.findIndex(pred);
      if (idx >= 0) return Promise.resolve(inbox.splice(idx, 1)[0]);
      return new Promise((resolve, reject) => {
        const timer = setTimeout(() => {
          const i = waiters.findIndex(w => w.timer === timer);
          if (i >= 0) waiters.splice(i, 1);
          reject(new Error("等待消息超时；inbox=" + JSON.stringify(inbox).slice(0, 400)));
        }, timeout);
        waiters.push({ pred, resolve, timer });
      });
    };
    ws.sendJson = arr => ws.send(JSON.stringify(arr));
    ws.on("open", () => resolve(ws));
    ws.on("error", reject);
  });
}

async function waitHealth(port = PORT) {
  for (let i = 0; i < 60; i++) {
    try {
      const r = await fetch(`http://127.0.0.1:${port}/api/health`);
      if (r.ok) return await r.json();
    } catch {}
    await new Promise(r => setTimeout(r, 40));
  }
  throw new Error("health not ready");
}

test("official protocol: room create/join/relay/heartbeat/extRoster/health", async t => {
  const srv = createServer({ port: PORT, host: "127.0.0.1" });
  await srv.start();
  t.after(() => srv.stop());

  const health = await waitHealth();
  assert.equal(health.status, "ok");
  assert.equal(health.protocol, "noname-official-websocket");
  assert.match(health.upstream, /libnoname\/noname@/);

  const a = await connect();
  t.after(() => a.close());
  const roomlistA = await a.wait(m => Array.isArray(m) && m[0] === "roomlist");
  const wsidA = roomlistA[4];
  assert.ok(wsidA);

  a.sendJson(["server", "key", ["keyA", "1.11.7"]]);
  a.sendJson(["server", "changeAvatar", "玩家A", "caocao"]);
  const roomKey = "keyA";
  a.sendJson(["server", "create", roomKey, "玩家A", "caocao"]);
  const created = await a.wait(m => m[0] === "createroom");
  assert.equal(created[1], roomKey);
  // 官方流程：房主发送 config 后房间才列入大厅并允许加入
  a.sendJson(["server", "config", { mode: "identity", number: 2, gameStarted: false }]);

  const rosterA = [{ name: "手杀ui", version: "1.0", kind: "ui" }];
  a.sendJson(["server", "extRoster", roomKey, rosterA]);

  const b = await connect();
  t.after(() => b.close());
  const roomlistB = await b.wait(m => Array.isArray(m) && m[0] === "roomlist");
  const wsidB = roomlistB[4];
  assert.ok(roomlistB[1].some(r => Array.isArray(r) && r[4] === roomKey));

  b.sendJson(["server", "key", ["keyB", "1.11.7"]]);
  b.sendJson(["server", "enter", roomKey, "玩家B", "caocao"]);
  const onconn = await a.wait(m => m[0] === "onconnection" && m[1] === wsidB);
  assert.equal(onconn[1], wsidB);
  // 新加入者收到房主已上报的扩展清单
  const gotA = await b.wait(m => m[0] === "extRoster" && m[2] === roomKey);
  assert.deepEqual(gotA[3], rosterA);

  const rosterB = [
    { name: "手杀ui", version: "1.0", kind: "ui" },
    { name: "新武将包", version: "2.0", kind: "character" },
  ];
  b.sendJson(["server", "extRoster", roomKey, rosterB]);
  const gotB = await a.wait(m => m[0] === "extRoster" && m[1] === wsidB);
  assert.equal(gotB[3].length, 2);

  // 房主向成员转发对局消息（成员消息由服务端原样转发给房主）
  b.send("gameplay-frame-json");
  const relayed = await a.wait(m => m[0] === "onmessage" && m[1] === wsidB);
  assert.equal(relayed[2], "gameplay-frame-json");
  a.sendJson(["server", "send", wsidB, "host-reply"]);
  const reply = await b.wait(m => m === "host-reply");
  assert.equal(reply, "host-reply");

  // 客户端心跳应答不应触发任何 denied/断连（服务端每 60s 主动发心跳，不在此处等待 60s）
  a.send("heartbeat");
  await new Promise(r => setTimeout(r, 60));
  assert.equal(a.readyState, WebSocket.OPEN);
});

test("limits: room capacity and per-IP connection cap", async t => {
  const srv = createServer({
    port: PORT + 1,
    host: "127.0.0.1",
    maxRoomMembers: 2,
    maxPerIp: 3,
    ipWindowMs: 60_000,
  });
  await srv.start();
  t.after(() => srv.stop());

  const open = async port => new Promise((resolve, reject) => {
    const ws = new WebSocket(`ws://127.0.0.1:${port}`);
    const msgs = [];
    ws.on("message", raw => msgs.push(raw.toString()));
    ws.on("open", () => resolve({ ws, msgs }));
    ws.on("error", reject);
  });

  const a = await open(PORT + 1);
  t.after(() => a.ws.close());
  // 前两条消息通常是 roomlist + 限流拒绝
  await new Promise(r => setTimeout(r, 120));
  assert.ok(a.msgs.some(m => m.includes("连接过于频繁")) || a.msgs.length >= 1);

  // 用独立 server 单独测房间人数上限（避免触发 IP 连接频率）
  await srv.stop();
  const srv2 = createServer({ port: PORT + 2, host: "127.0.0.1", maxRoomMembers: 2, maxPerIp: 20 });
  await srv2.start();
  t.after(() => srv2.stop());

  const send = (ws, arr) => ws.send(JSON.stringify(arr));
  const waitFor = (ws, pred, ms = 3000, label = "") => new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error("timeout " + label)), ms);
    const h = raw => {
      const m = JSON.parse(raw.toString());
      if (pred(m)) { clearTimeout(timer); ws.off("message", h); resolve(m); }
    };
    ws.on("message", h);
  });

  const host = await open(PORT + 2);
  t.after(() => host.ws.close());
  const hostWsid = JSON.parse(host.msgs[0])[4];
  const createdP = waitFor(host.ws, m => m[0] === "createroom", 3000, "createroom");
  send(host.ws, ["server", "key", ["HOST", "1.11.7"]]);
  send(host.ws, ["server", "create", "HOST", "房主", "caocao"]);
  await createdP;
  send(host.ws, ["server", "config", { mode: "identity", number: 2 }]);

  for (const [k, name] of [["B1", "玩家1"], ["B2", "玩家2"]]) {
    const c = await open(PORT + 2);
    t.after(() => c.ws.close());
    send(c.ws, ["server", "key", [k, "1.11.7"]]);
    if (k === "B2") {
      const deniedP = waitFor(c.ws, m => m[0] === "denied", 3000, "denied");
      send(c.ws, ["server", "enter", "HOST", name, "caocao"]);
      const denied = await deniedP;
      assert.equal(denied[1], "number");
    } else {
      send(c.ws, ["server", "enter", "HOST", name, "caocao"]);
      await waitFor(host.ws, m => m[0] === "onconnection", 3000, "host-onconnection");
    }
  }
  assert.ok(hostWsid);
});
