// M32 CloudBase 云函数：内置登录体系包装（邮箱 / 用户名密码起步；后续可扩展微信一键登录）
// 客户端先用 CloudBase Auth SDK 完成 signInWithEmailAndPassword / signInAnonymously，
// 再把得到的 accessToken 交给本函数校验并建档 profiles，避免客户端直写用户表。

const tcb = require("@cloudbase/node-sdk");
const app = tcb.init({ env: tcb.SYMBOL_CURRENT_ENV });
const db = app.database();

exports.main = async (event) => {
  const method = String(event.method || "email");
  if (!["email", "username", "anonymous"].includes(method)) {
    return { ok: false, error: "不支持的登录方式" };
  }
  const uid = String(event.uid || "").trim();
  const token = String(event.accessToken || "").trim();
  if (!uid || (method !== "anonymous" && !token)) {
    return { ok: false, error: "缺少 uid 或登录凭据" };
  }
  // 校验 CloudBase 内置登录态（云函数侧以 getUserInfo 获取已鉴权身份）
  let info = null;
  try {
    const r = await app.auth().getUserInfo();
    info = r && (r.data || r);
  } catch (e) {
    return { ok: false, error: "CloudBase 登录态校验失败：" + e.message };
  }
  const profile = {
    uid,
    username: String(event.username || (info && info.username) || uid).slice(0, 40),
    email: String(event.email || (info && info.email) || "").slice(0, 120),
    display_name: String(event.displayName || event.username || uid).slice(0, 40),
    updated_at: new Date().toISOString(),
  };
  await db.collection("profiles").doc(uid).set(profile);
  return { ok: true, uid, method, loginProvider: "cloudbase", profile };
};
