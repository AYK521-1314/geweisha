// M32：腾讯云 CloudBase 主实现（国内节点直连）
// 云函数 HTTP 访问服务：/api/health、/api/auth-login、/api/save-sync、/api/room-chat
// CloudBase 内置登录（邮箱/用户名密码起步，后续可加微信一键登录）；数据库与实时推送由 CloudBase 承载。

import { BackendAdapter, RateLimiter } from "./BackendAdapter.mjs";

export class CloudBaseAdapter extends BackendAdapter {
  constructor(opts = {}) {
    super("cloudbase", opts);
    this.envId = opts.envId || process.env.CLOUDBASE_ENV_ID || "";
    this.baseUrl = opts.baseUrl || (this.envId ? `https://${this.envId}.service.tcloudbase.com` : "");
    this.appToken = opts.appToken || "";
    this.rate = new RateLimiter(this.limits);
    this.failures = 0;
  }

  async _call(path, init = {}) {
    if (!this.baseUrl) throw new Error("CloudBase 环境未配置（CLOUDBASE_ENV_ID）");
    const headers = { "Content-Type": "application/json", ...(init.headers || {}) };
    if (this.appToken) headers["X-Geweisha-Token"] = this.appToken;
    const res = await this.transport(this.baseUrl + path, { ...init, headers });
    if (!res || !res.ok) {
      this.failures++;
      throw new Error(`CloudBase ${path} HTTP ${res ? res.status : "no-response"}`);
    }
    this.failures = 0;
    return res.json ? await res.json() : {};
  }

  async probe() {
    const t0 = Date.now();
    try {
      const d = await this._call("/api/health");
      if (d && d.backend === "cloudbase") {
        return { ok: true, backend: "cloudbase", latencyMs: Date.now() - t0, region: this.region };
      }
      return { ok: false, backend: "cloudbase", reason: "健康检查返回非 CloudBase 服务", latencyMs: Date.now() - t0 };
    } catch (e) {
      return { ok: false, backend: "cloudbase", reason: e.message, latencyMs: Date.now() - t0 };
    }
  }

  async login(method = "email", payload = {}) {
    if (!["email", "username", "anonymous"].includes(method)) {
      throw new Error(`不支持的登录方式：${method}`);
    }
    return this._call("/api/auth-login", {
      method: "POST",
      body: JSON.stringify({ method, ...payload }),
    });
  }

  async saveGet(uid, key) {
    const q = new URLSearchParams({ uid, key });
    return this._call("/api/save-sync?" + q.toString());
  }

  async savePut(uid, key, data) {
    if (!this.rate.allow(`${uid}:${key}`, "savesPerMin")) {
      throw new Error("云存档写入过于频繁");
    }
    return this._call("/api/save-sync", {
      method: "POST",
      body: JSON.stringify({ uid, key, data, ts: Date.now() }),
    });
  }

  async roomSync(roomCode, op = "chat", payload = {}) {
    if (!["join", "state", "chat"].includes(op)) throw new Error(`不支持的房间操作：${op}`);
    if (op === "chat" && !this.rate.allow(`${roomCode}:${payload.uid || "anon"}`, "messagesPerSec")) {
      throw new Error("房间聊天频率超限");
    }
    return this._call("/api/room-chat", {
      method: "POST",
      body: JSON.stringify({ roomCode, op, ...payload }),
    });
  }

  realtimeContract() {
    return {
      provider: "CloudBase 实时数据推送",
      collections: ["rooms", "room_members", "room_chats"],
      endpoint: this.envId ? `wss://${this.envId}.service.tcloudbase.com/api/realtime` : "",
    };
  }
}
