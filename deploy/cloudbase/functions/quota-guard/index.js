// M32 CloudBase 云函数：免费个人版额度监控与基础防滥用限流
// 阈值通过环境变量配置（QUOTA_ROOMS / QUOTA_CHATS_24H / QUOTA_WARN_PERCENT），接近额度提前告警。

const tcb = require("@cloudbase/node-sdk");
const app = tcb.init({ env: tcb.SYMBOL_CURRENT_ENV });
const db = app.database();

function num(name, fallback) {
  const v = Number(process.env[name]);
  return Number.isFinite(v) && v > 0 ? v : fallback;
}

exports.main = async () => {
  const quotaRooms = num("QUOTA_ROOMS", 48);
  const quotaChats = num("QUOTA_CHATS_24H", 10000);
  const warnPct = num("QUOTA_WARN_PERCENT", 80);
  const since = new Date(Date.now() - 24 * 3600 * 1000).toISOString();

  const rooms = await db.collection("rooms").count();
  const chats = await db.collection("room_chats").where({ created_at: db.command.gte(since) }).count();
  const roomCount = rooms.total || 0;
  const chatCount = chats.total || 0;
  const roomPct = Math.round(roomCount * 1000 / quotaRooms) / 10;
  const chatPct = Math.round(chatCount * 1000 / quotaChats) / 10;
  const warnings = [];
  if (roomPct >= warnPct) warnings.push(`房间数 ${roomCount}/${quotaRooms}（${roomPct}%）`);
  if (chatPct >= warnPct) warnings.push(`24h 聊天 ${chatCount}/${quotaChats}（${chatPct}%）`);
  return {
    ok: true,
    quotaRooms, quotaChats, warnPct,
    roomCount, chatCount, roomPct, chatPct,
    warn: warnings.length > 0,
    warnings,
    allowNewRoom: roomCount < quotaRooms,
    allowChat: chatCount < quotaChats,
  };
};
