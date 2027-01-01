// M32：后端抽象接口（CloudBase 主实现 / Supabase 备用实现）
// 统一契约：probe / login / saveGet / savePut / roomSync / quotaStatus
// 不内置任何密钥；传输层通过构造参数注入，便于离线验收与真机替换。

export const CAPABILITIES = Object.freeze([
  "auth",
  "cloudSave",
  "roomState",
  "roomChat",
  "realtime",
  "quota",
]);

/**
 * 后端适配器基类。子类实现 Underlying transport 即可接入任意云厂商。
 * @abstract
 */
export class BackendAdapter {
  constructor(name, opts = {}) {
    this.name = name;
    this.region = opts.region || "domestic";
    this.timeoutMs = opts.timeoutMs || 2000;
    this.transport = opts.transport; // (url, init) => Promise<Response-like>
    this.limits = opts.limits || { roomsPerUser: 2, messagesPerSec: 5, savesPerMin: 30 };
  }

  async probe() {
    throw new Error(`${this.name}: probe 未实现`);
  }
  async login(_method, _payload) {
    throw new Error(`${this.name}: login 未实现`);
  }
  async saveGet(_uid, _key) {
    throw new Error(`${this.name}: saveGet 未实现`);
  }
  async savePut(_uid, _key, _data) {
    throw new Error(`${this.name}: savePut 未实现`);
  }
  async roomSync(_roomCode, _op, _payload) {
    throw new Error(`${this.name}: roomSync 未实现`);
  }
  quotaStatus() {
    return { backend: this.name, limits: this.limits, warnPercent: Number(process.env.QUOTA_WARN_PERCENT || 80) };
  }
}

/** 简易限流：用于云存档写入与房间聊天频率，近似免费额度保护。 */
export class RateLimiter {
  constructor(limits = {}) {
    this.limits = limits;
    this.buckets = new Map();
  }
  allow(key, bucketName, now = Date.now()) {
    const max = this.limits[bucketName] || 30;
    const windowMs = bucketName === "messagesPerSec" ? 1000 : 60000;
    const slot = Math.floor(now / windowMs);
    const k = `${bucketName}:${key}:${slot}`;
    const used = this.buckets.get(k) || 0;
    if (used >= max) return false;
    this.buckets.set(k, used + 1);
    if (this.buckets.size > 2000) {
      for (const [bk] of this.buckets) if (!bk.endsWith(`:${slot}`)) this.buckets.delete(bk);
    }
    return true;
  }
}
