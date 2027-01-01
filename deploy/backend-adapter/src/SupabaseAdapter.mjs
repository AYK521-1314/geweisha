// M32：Supabase 海外备用实现（保留不删除，默认不启用；异常回落或注入测试时使用）

import { BackendAdapter, RateLimiter } from "./BackendAdapter.mjs";

export class SupabaseAdapter extends BackendAdapter {
  constructor(opts = {}) {
    super("supabase", { ...opts, region: opts.region || "overseas" });
    this.projectRef = opts.projectRef || process.env.SUPABASE_PROJECT_REF || "";
    this.anonKey = opts.anonKey || process.env.SUPABASE_ANON_KEY || "";
    this.baseUrl = opts.baseUrl || (this.projectRef ? `https://${this.projectRef}.supabase.co` : "");
    this.rate = new RateLimiter(this.limits);
  }

  async _call(path, init = {}) {
    if (!this.baseUrl || !this.anonKey) throw new Error("Supabase 备用源未配置");
    const headers = { apikey: this.anonKey, "Content-Type": "application/json", ...(init.headers || {}) };
    const res = await this.transport(this.baseUrl + path, { ...init, headers });
    if (!res || !res.ok) throw new Error(`Supabase ${path} HTTP ${res ? res.status : "no-response"}`);
    return res.json ? await res.json() : {};
  }

  async probe() {
    const t0 = Date.now();
    try {
      await this._call("/rest/v1/");
      return { ok: true, backend: "supabase", latencyMs: Date.now() - t0, region: this.region };
    } catch (e) {
      return { ok: false, backend: "supabase", reason: e.message, latencyMs: Date.now() - t0 };
    }
  }

  async login(method = "email", payload = {}) {
    if (method === "username") method = "email"; // Supabase Auth 以邮箱/密码起步
    return this._call("/auth/v1/token?grant_type=password", {
      method: "POST",
      body: JSON.stringify({ email: payload.email || payload.username, password: payload.password }),
    });
  }

  async saveGet(uid, key) {
    const q = new URLSearchParams({ uid: `eq.${uid}`, key: `eq.${key}`, select: "*", limit: "1" });
    const rows = await this._call("/rest/v1/saves?" + q.toString());
    return Array.isArray(rows) ? rows[0] || null : rows;
  }

  async savePut(uid, key, data) {
    if (!this.rate.allow(`${uid}:${key}`, "savesPerMin")) throw new Error("云存档写入过于频繁");
    return this._call("/rest/v1/saves?on_conflict=uid,key", {
      method: "POST",
      headers: { Prefer: "resolution=merge-duplicates" },
      body: JSON.stringify([{ uid, key, data, updated_at: new Date().toISOString() }]),
    });
  }

  async roomSync(roomCode, op = "chat", payload = {}) {
    if (op !== "chat") return this._call(`/rest/v1/rooms?code=eq.${encodeURIComponent(roomCode)}`);
    if (!this.rate.allow(`${roomCode}:${payload.uid || "anon"}`, "messagesPerSec")) {
      throw new Error("房间聊天频率超限");
    }
    return this._call("/rest/v1/room_chats", {
      method: "POST",
      headers: { Prefer: "return=representation" },
      body: JSON.stringify({ room_code: roomCode, content: payload.content || "", created_at: new Date().toISOString() }),
    });
  }
}
