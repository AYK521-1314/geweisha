// M32：腾讯云 CloudBase 主实现（按已部署环境 relative-catshark-d8d9pidcf8c875 对接）
// 原生 Android App 不使用 CloudBase SDK，统一走官方 HTTP API：
//   POST /auth/v1/signin            -> access_token (sub = uid)
//   GET/POST /v1/rdb/rest/{table}   -> PostgreSQL 6 表（Bearer <access_token>）
// 联机对局不走 HTTP API / SDK：直连 CloudRun WSS，采用无名杀 v1.11.7 官方 WebSocket 协议。
// 不内置任何 SecretKey；SecretId/SecretKey 仅用于云端管理，严禁写入客户端。

import { readFileSync } from "node:fs";
import { BackendAdapter, RateLimiter } from "./BackendAdapter.mjs";

const ENV_FILE = new URL("../../cloudbase/cloudbase_env.json", import.meta.url);
const DEPLOYED = JSON.parse(readFileSync(ENV_FILE, "utf8"));

export class CloudBaseAdapter extends BackendAdapter {
  constructor(opts = {}) {
    super("cloudbase", { region: "ap-shanghai", ...opts });
    this.envId = opts.envId || DEPLOYED.envId;
    this.baseUrl = opts.baseUrl || DEPLOYED.endpoints.httpApiBase;
    this.wssUrl = opts.wssUrl || DEPLOYED.gameServer.wssUrl;
    this.accessToken = opts.accessToken || "";
    this.refreshToken = opts.refreshToken || "";
    this.uid = opts.uid || "";
    // 默认使用运行时全局 fetch（Android WebView / Node 22 均可用）；离线单测可注入 transport
    this.transport = opts.transport || ((url, init) => globalThis.fetch(url, init));
    this.wsFactory = opts.wsFactory; // 仅用于离线单测注入
    this.probeOverride = opts.probe; // 仅用于离线单测注入
    this.rate = new RateLimiter(this.limits);
    this.failures = 0;
  }

  async _call(path, init = {}) {
    if (!this.baseUrl) throw new Error("CloudBase 环境未配置");
    const headers = {
      "Content-Type": "application/json",
      ...(this.accessToken ? { Authorization: "Bearer " + this.accessToken } : {}),
      ...(init.headers || {}),
    };
    const res = await this.transport(this.baseUrl + path, { ...init, headers });
    if (!res || !res.ok) {
      this.failures++;
      throw new Error(`CloudBase ${path} HTTP ${res ? res.status : "no-response"}`);
    }
    this.failures = 0;
    if (res.status === 204) return {};
    return res.json ? await res.json() : {};
  }

  _rdb(table, query = "") {
    return "/v1/rdb/rest/" + table + (query ? "?" + query : "");
  }

  /** 健康检查：实测 CloudRun WSS 握手与 roomlist 首帧（无需凭据，≤2s）。 */
  async probe() {
    if (this.probeOverride) return this.probeOverride();
    const t0 = Date.now();
    const wsUrl = this.wssUrl;
    const WS = this.wsFactory || globalThis.WebSocket;
    if (!WS || !wsUrl) {
      return { ok: false, backend: "cloudbase", reason: "WSS 环境未配置", latencyMs: Date.now() - t0 };
    }
    try {
      const got = await new Promise((resolve, reject) => {
        const ws = new WS(wsUrl);
        let settled = false;
        const finish = (ok, reason) => {
          if (settled) return;
          settled = true;
          clearTimeout(timer);
          try { ws.close(); } catch { /* ignore */ }
          ok ? resolve(true) : reject(new Error(reason));
        };
        const timer = setTimeout(() => finish(false, "WSS 握手超时"), Math.max(this.timeoutMs, 2000));
        ws.onopen = () => {
          // 官方文档要求连上后 2s 内发 key；探针用一次性随机 key，不入房不建房
          try { ws.send(JSON.stringify(["server", "key", ["gw-probe-" + Math.random().toString(36).slice(2, 10), "1.11.7"]])); } catch { /* ignore */ }
        };
        ws.onmessage = (ev) => {
          const raw = String(ev && ev.data !== undefined ? ev.data : ev);
          if (raw.startsWith('["roomlist"') || raw.startsWith('["updaterooms"')) finish(true);
        };
        ws.onerror = () => finish(false, "WSS 连接失败");
        ws.onclose = () => finish(false, "WSS 提前关闭");
      });
      return got
        ? { ok: true, backend: "cloudbase", latencyMs: Date.now() - t0, region: this.region, wssUrl: wsUrl, verified: "roomlist" }
        : { ok: false, backend: "cloudbase", reason: "未收到 roomlist", latencyMs: Date.now() - t0 };
    } catch (e) {
      return { ok: false, backend: "cloudbase", reason: e.message, latencyMs: Date.now() - t0 };
    }
  }

  /**
   * CloudBase 内置登录（HTTP API /auth/v1/signin）。
   * username/password：用户名或邮箱作为 username；verification_token：邮箱/短信验证码登录。
   * 响应 sub 即 uid；access_token 仅保存在内存，不写盘、不入库。
   */
  async login(method = "username", payload = {}) {
    if (!["email", "username", "verification"].includes(method)) {
      throw new Error(`不支持的登录方式：${method}（匿名登录需 Publishable Key，暂未启用）`);
    }
    const body = method === "verification"
      ? { verification_token: String(payload.verificationToken || payload.verification_token || "").trim() }
      : {
          username: String(payload.username || payload.email || "").trim(),
          password: String(payload.password || ""),
        };
    if (Object.values(body).some(v => !v)) throw new Error("缺少登录凭据");
    const d = await this._call("/auth/v1/signin", {
      method: "POST",
      body: JSON.stringify(body),
    });
    const uid = String(d.sub || d.uid || "").trim();
    if (!uid || !d.access_token) throw new Error("CloudBase 登录响应缺少 uid/access_token");
    this.accessToken = d.access_token;
    this.refreshToken = d.refresh_token || "";
    this.uid = uid;
    return {
      ok: true, uid, method, loginProvider: "cloudbase",
      tokenType: d.token_type || "Bearer", expiresIn: d.expires_in || 7200,
    };
  }

  /** 云存档读：saves 表按 user_id 唯一，data(JSONB) 为整包，按 key 取命名空间。 */
  async saveGet(uid, key = "default") {
    const q = `user_id=eq.${encodeURIComponent(uid)}&select=data,updated_at&limit=1`;
    const rows = await this._call(this._rdb("saves", q));
    const row = Array.isArray(rows) ? rows[0] : (rows && rows.data && rows.data[0]);
    const bundle = (row && row.data && typeof row.data === "object") ? row.data : {};
    return { ok: true, uid, key, data: Object.prototype.hasOwnProperty.call(bundle, key) ? bundle[key] : null,
      bundle, updated_at: row ? row.updated_at : null };
  }

  /** 云存档写：先读整包合并，再按 user_id 整包 upsert（Prefer: resolution=merge-duplicates）。 */
  async savePut(uid, key = "default", data) {
    if (!this.rate.allow(`${uid}:${key}`, "savesPerMin")) {
      throw new Error("云存档写入过于频繁");
    }
    const before = await this.saveGet(uid, key);
    const bundle = { ...(before.bundle || {}) };
    bundle[key] = data;
    await this._call(this._rdb("saves"), {
      method: "POST",
      headers: { Prefer: "resolution=merge-duplicates,return=representation" },
      body: JSON.stringify({ user_id: uid, data: bundle, updated_at: new Date().toISOString() }),
    });
    return { ok: true, uid, key, written: true };
  }

  /** 房间/聊天：PG rooms 与 room_messages；实时对局通道仍为 WSS 直连。 */
  async roomSync(roomCode, op = "chat", payload = {}) {
    if (!["join", "state", "chat"].includes(op)) throw new Error(`不支持的房间操作：${op}`);
    const rid = `room_id=eq.${encodeURIComponent(roomCode)}`;
    if (op === "chat") {
      if (!this.rate.allow(`${roomCode}:${payload.uid || "anon"}`, "messagesPerSec")) {
        throw new Error("房间聊天频率超限");
      }
      const content = String(payload.content || "").trim();
      if (!content || content.length > 500) throw new Error("消息长度须为 1-500 字");
      const rows = await this._call(this._rdb("room_messages"), {
        method: "POST",
        headers: { Prefer: "return=representation" },
        body: JSON.stringify({
          room_id: roomCode,
          sender_id: String(payload.uid || ""),
          sender_name: String(payload.senderName || payload.nickname || payload.uid || "").slice(0, 40),
          content,
        }),
      });
      return { ok: true, op, roomCode, content, rows };
    }
    const rooms = await this._call(this._rdb("rooms", rid + "&select=*&limit=1"));
    const room = Array.isArray(rooms) ? rooms[0] : null;
    if (op === "join") return { ok: true, op, roomCode, exists: !!room, room };
    const msgs = await this._call(this._rdb("room_messages", rid + "&select=*&order=created_at.asc&limit=100"));
    return { ok: true, op, roomCode, room, messages: Array.isArray(msgs) ? msgs : [] };
  }

  realtimeContract() {
    return {
      provider: "CloudRun WSS 直连（libnoname/noname v1.11.7 官方联机协议）",
      url: this.wssUrl,
      firstMessage: '["server","key",[联网key]]（2s 内）',
      heartbeat: "heartbeat（60s）",
      tables: DEPLOYED.tables,
    };
  }

  quotaStatus() {
    return {
      ...super.quotaStatus(),
      envId: this.envId,
      region: this.region,
      runtimeMode: DEPLOYED.runtimeMode,
      migration: DEPLOYED.migration,
    };
  }
}
