// M32：国内默认 CloudBase；按对接文档 Supabase 备用适配器不部署，仅保留代码层接口，
// 因此默认关闭回落。需要时显式设 GEWEISHA_BACKEND_FALLBACK=1 或构造参数 fallbackEnabled=true。

export class BackendSelector {
  constructor(opts = {}) {
    this.mode = opts.mode || process.env.GEWEISHA_BACKEND_MODE || "auto"; // auto | cloudbase | supabase
    this.fallbackEnabled = opts.fallbackEnabled !== undefined
      ? Boolean(opts.fallbackEnabled)
      : (process.env.GEWEISHA_BACKEND_FALLBACK === "1");
    this.failureThreshold = opts.failureThreshold || 3;
    this.cloudbase = opts.cloudbase;
    this.supabase = opts.supabase;
    this.active = null;
    this.reason = "";
    this.switches = [];
    this.consecutiveFailures = 0;
  }

  async select() {
    const order = this.mode === "supabase"
      ? [this.supabase, this.cloudbase]
      : this.mode === "cloudbase"
        ? [this.cloudbase]
        : [this.cloudbase, this.supabase];

    for (let i = 0; i < order.length; i++) {
      const a = order[i];
      if (!a) continue;
      if (i > 0 && !this.fallbackEnabled) break;
      const p = await a.probe();
      if (p.ok) {
        this.active = a.name;
        this.reason = i === 0 ? `${a.name} 探测成功（国内默认）` : `${a.name} 回落启用（主后端不可用：${this.lastPrimaryReason || "未知"}）`;
        return { backend: a.name, reason: this.reason, probe: p };
      }
      if (i === 0) this.lastPrimaryReason = p.reason;
    }
    this.active = null;
    this.reason = "所有后端探测失败：" + (this.lastPrimaryReason || "未配置");
    return { backend: null, reason: this.reason };
  }

  /** 运行中失败计数：达到阈值时按可配置策略切换，并记录切换原因。 */
  async noteFailure() {
    this.consecutiveFailures++;
    if (this.active === "cloudbase" && this.consecutiveFailures >= this.failureThreshold) {
      if (!this.fallbackEnabled) return { switched: false, reason: "回落已关闭" };
      const p = this.supabase ? await this.supabase.probe() : { ok: false };
      if (p.ok) {
        this.switches.push({ from: "cloudbase", to: "supabase", at: Date.now(), reason: "连续失败达到阈值" });
        this.active = "supabase";
        this.consecutiveFailures = 0;
        this.reason = "连续失败回落 Supabase";
        return { switched: true, backend: "supabase" };
      }
    }
    return { switched: false };
  }

  async call(method, ...args) {
    if (!this.active) await this.select();
    const a = this.active === "supabase" ? this.supabase : this.cloudbase;
    if (!a) throw new Error("无可用后端");
    try {
      const out = await a[method](...args);
      this.consecutiveFailures = 0;
      return out;
    } catch (e) {
      await this.noteFailure();
      throw e;
    }
  }

  status() {
    return {
      mode: this.mode,
      active: this.active,
      fallbackEnabled: this.fallbackEnabled,
      reason: this.reason,
      switches: this.switches,
      quota: this.active === "supabase" ? this.supabase?.quotaStatus() : this.cloudbase?.quotaStatus(),
    };
  }
}
