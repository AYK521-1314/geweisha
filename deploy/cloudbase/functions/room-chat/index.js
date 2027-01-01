// M32 CloudBase 云函数：房间状态同步与文字聊天（实时推送由 CloudBase 数据库变更触发）

const tcb = require("@cloudbase/node-sdk");
const app = tcb.init({ env: tcb.SYMBOL_CURRENT_ENV });
const db = app.database();

const MAX_CHAT = 500;
const MAX_PER_SEC = 5;

exports.main = async (event) => {
  const roomCode = String(event.roomCode || "").trim();
  const op = String(event.op || "chat");
  const uid = String(event.uid || "").trim();
  if (!roomCode || !uid) return { ok: false, error: "缺少房号或 uid" };

  if (op === "chat") {
    const content = String(event.content || "").trim();
    if (!content || content.length > MAX_CHAT) return { ok: false, error: "消息长度须为 1-500 字" };
    const since = Date.now() - 1000;
    const recent = await db.collection("room_chats")
      .where({ room_code: roomCode, uid, created_at: db.command.gte(new Date(since).toISOString()) })
      .count();
    if ((recent.total || 0) >= MAX_PER_SEC) return { ok: false, error: "聊天频率超限" };
    const doc = {
      room_code: roomCode, uid, content, created_at: new Date().toISOString(),
    };
    const r = await db.collection("room_chats").add(doc);
    return { ok: true, op, id: r.id, roomCode, content };
  }

  if (op === "join") {
    const room = await db.collection("rooms").where({ code: roomCode }).limit(1).get();
    if (!room.data || !room.data[0]) return { ok: false, error: "房间不存在" };
    const r = room.data[0];
    const members = await db.collection("room_members").where({ room_id: r._id }).get();
    if ((members.data || []).length >= (r.max_players || 8)) return { ok: false, error: "房间已满" };
    await db.collection("room_members").add({
      room_id: r._id, uid, seat: (members.data || []).length + 1,
      ready: false, ext_roster: Array.isArray(event.extRoster) ? event.extRoster : [],
      joined_at: new Date().toISOString(),
    });
    return { ok: true, op, roomCode, roomId: r._id, onlineServer: r.online_server || "" };
  }

  if (op === "state") {
    const room = await db.collection("rooms").where({ code: roomCode }).limit(1).get();
    const r = (room.data && room.data[0]) || null;
    const members = r ? await db.collection("room_members").where({ room_id: r._id }).get() : { data: [] };
    return { ok: true, op, roomCode, status: r ? r.status : "CLOSED", members: members.data || [] };
  }
  return { ok: false, error: "不支持的房间操作" };
};
