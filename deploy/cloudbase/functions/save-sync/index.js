// M32 CloudBase 云函数：云存档（战绩 / 设置 / 扩展启用列表）读写，按 uid+key 隔离

const tcb = require("@cloudbase/node-sdk");
const app = tcb.init({ env: tcb.SYMBOL_CURRENT_ENV });
const db = app.database();

const MAX_BYTES = 512 * 1024; // 单份存档上限，防免费额度被滥用

exports.main = async (event) => {
  const uid = String(event.uid || "").trim();
  const key = String(event.key || "default").trim();
  if (!uid) return { ok: false, error: "缺少 uid" };
  const where = { uid, key };

  if (event.data !== undefined) {
    const raw = JSON.stringify(event.data);
    if (raw && Buffer.byteLength(raw, "utf8") > MAX_BYTES) {
      return { ok: false, error: "存档超过 512 KB 上限" };
    }
    await db.collection("saves").where(where).update({
      uid, key, data: event.data, updated_at: new Date().toISOString(),
    });
    return { ok: true, uid, key, written: true };
  }

  const r = await db.collection("saves").where(where).limit(1).get();
  const row = r.data && r.data[0];
  return { ok: true, uid, key, data: row ? row.data : null, updated_at: row ? row.updated_at : null };
};
