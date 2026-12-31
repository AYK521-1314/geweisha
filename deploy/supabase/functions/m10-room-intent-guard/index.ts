// Supabase Edge Function: m10-room-intent-guard
// 自建账号轻量事务校验：验证用户 JWT（auth/v1/user）+ 房间成员身份 + OperationIntent 契约后写入 match_logs。
// 特权 key 只在 Edge 服务端环境变量中读取；不记录任何 Authorization 或 body 原文。

declare const Deno: any;

const ALLOWED_TYPES = new Set(['PLAY_CARD', 'PASS_TURN', 'TRUSTEE_ACTION', 'READY', 'SELECT_HERO']);

function reply(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

Deno.serve(async (req: Request) => {
  if (req.method !== 'POST') return reply({ ok: false, error: 'METHOD' }, 405);
  const auth = req.headers.get('Authorization') || '';
  if (!auth.startsWith('Bearer ')) return reply({ ok: false, error: 'NO_JWT' }, 401);

  const sbUrl = (Deno.env.get('SUPABASE_URL') || '').replace(/\/+$/, '');
  const anonKey = Deno.env.get('SUPABASE_ANON_KEY') || '';
  const serviceKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') || '';
  if (!sbUrl || !anonKey || !serviceKey) return reply({ ok: false, error: 'ENV_MISSING' }, 500);

  try {
    // 1) 用 anon key + 用户 JWT 到 Supabase Auth 校验用户身份
    const uRes = await fetch(`${sbUrl}/auth/v1/user`, {
      headers: { apikey: anonKey, Authorization: auth },
      signal: AbortSignal.timeout(8_000),
    });
    if (!uRes.ok) return reply({ ok: false, error: 'JWT_INVALID' }, 401);
    const user = await uRes.json();
    const uid = String(user.id || '');
    if (!uid) return reply({ ok: false, error: 'NO_USER_ID' }, 401);

    const body = await req.json();
    const roomId = String(body.room_id || '');
    const intent = body.intent || {};
    const type = String(intent.type || '');
    const seq = Number(intent.seq);
    if (!roomId || !ALLOWED_TYPES.has(type) || !Number.isInteger(seq) || seq < 1) {
      return reply({ ok: false, error: 'INTENT_SCHEMA_REJECTED' }, 400);
    }
    const encoded = JSON.stringify(intent);
    if (encoded.includes('handCards') || encoded.includes('drawPile') || encoded.length > 4_096) {
      return reply({ ok: false, error: 'FULL_STATE_FORBIDDEN' }, 400);
    }

    // 2) 服务端校验房间成员身份（RLS 对直接客户端 INSERT 已关闭，统一经服务端）
    const svcHeaders = { apikey: serviceKey, Authorization: `Bearer ${serviceKey}` };
    const mRes = await fetch(
      `${sbUrl}/rest/v1/room_members?room_id=eq.${encodeURIComponent(roomId)}&user_id=eq.${encodeURIComponent(uid)}&select=user_id`,
      { headers: svcHeaders },
    );
    if (!mRes.ok) return reply({ ok: false, error: 'MEMBER_QUERY_FAILED' }, 502);
    const members = await mRes.json();
    if (!Array.isArray(members) || members.length === 0) {
      return reply({ ok: false, error: 'NOT_ROOM_MEMBER' }, 403);
    }

    // 3) 写入 match_logs（唯一约束 room_code+seq 防重复 seq 重放）
    const ins = await fetch(`${sbUrl}/rest/v1/match_logs`, {
      method: 'POST',
      headers: { ...svcHeaders, 'Content-Type': 'application/json', Prefer: 'return=minimal' },
      body: JSON.stringify({
        room_id: roomId, room_code: String(body.room_code || ''), seq,
        actor_id: uid, intent_json: intent,
      }),
    });
    if (ins.status === 409) return reply({ ok: true, deduplicated: true });
    if (!ins.ok) return reply({ ok: false, error: 'LOG_INSERT_HTTP_' + ins.status }, 502);
    return reply({ ok: true, seq, verifiedUserId: uid });
  } catch (_e) {
    return reply({ ok: false, error: 'GUARD_RUNTIME_FAILED' }, 500);
  }
});
