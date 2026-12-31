// Supabase Edge Function: m10-calendar-sync
// 由 Supabase Cron (pg_net) / GitHub Actions 免费兜底 / 手动请求触发；0 元 Render Cron 依赖。
// 密钥全部来自 Edge Function 环境变量；严禁 console.log 任何 token、Authorization 或请求头。

declare const Deno: any;

interface WindowRow {
  id: string;
  title: string;
  start_epoch_ms: number;
  end_epoch_ms: number;
  daily_start: string;
  daily_end: string;
  source_url: string;
  source_date: string;
  calendar_version: string;
}

const ANCHORS: WindowRow[] = [
  { id: 'act_xiangdong', title: '祥冬', start_epoch_ms: Date.parse('2026-12-27T00:00:00+08:00'), end_epoch_ms: Date.parse('2026-12-31T23:59:59+08:00'), daily_start: '00:00:00', daily_end: '23:59:59', source_url: 'https://x.sanguosha.com/news/20261225_7940_0812.html', source_date: '2026-12-25', calendar_version: '' },
  { id: 'act_dongzhi', title: '冬至', start_epoch_ms: Date.parse('2026-12-19T00:00:00+08:00'), end_epoch_ms: Date.parse('2026-12-26T23:59:59+08:00'), daily_start: '00:00:00', daily_end: '23:59:59', source_url: 'https://x.sanguosha.com/news/20261218_8832_5814.html', source_date: '2026-12-18', calendar_version: '' },
  { id: 'act_nianzhong', title: '年终盛典', start_epoch_ms: Date.parse('2026-12-05T00:00:00+08:00'), end_epoch_ms: Date.parse('2026-12-14T23:59:59+08:00'), daily_start: '00:00:00', daily_end: '23:59:59', source_url: 'https://x.sanguosha.com/news/20261203_8893_5511.html', source_date: '2026-12-03', calendar_version: '' },
  { id: 'act_tongque', title: '铜雀夺袍', start_epoch_ms: Date.parse('2026-12-18T00:00:00+08:00'), end_epoch_ms: Date.parse('2027-01-28T23:59:59+08:00'), daily_start: '00:00:00', daily_end: '23:59:59', source_url: 'https://x.sanguosha.com/news/20261216_6264_2019.html', source_date: '2026-12-16', calendar_version: '' },
];

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function anchorId(label: string): string | null {
  if (label.includes('祥冬')) return 'act_xiangdong';
  if (label.includes('冬至')) return 'act_dongzhi';
  if (label.includes('年终盛典')) return 'act_nianzhong';
  if (label.includes('铜雀')) return 'act_tongque';
  return null;
}

function parseMs(y: string, mo: string, d: string, h: string, mi: string, se: string): number {
  const pad = (v: string, def: string) => (v || def).padStart(2, '0');
  const iso = `${y}-${pad(mo, '0')}-${pad(d, '0')}T${pad(h, '00')}:${pad(mi, '00')}:${pad(se, '00')}+08:00`;
  return Date.parse(iso);
}

async function sha256Hex16(text: string): Promise<string> {
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
  return Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, '0')).join('').slice(0, 24);
}

function extractWindows(label: string, html: string, url: string): WindowRow[] {
  const text = String(html || '').replace(/<[^>]+>/g, ' ').replace(/&nbsp;/g, ' ').replace(/\s+/g, ' ');
  const re = /(\d{4})[年/-](\d{1,2})[月/-](\d{1,2})日?\s*(?:(\d{1,2}):(\d{2})(?::(\d{2}))?)?\s*(?:~|～|至)\s*(\d{4})[年/-](\d{1,2})[月/-](\d{1,2})日?\s*(?:(\d{1,2}):(\d{2})(?::(\d{2}))?)?/g;
  const out: WindowRow[] = [];
  let m: RegExpExecArray | null;
  while ((m = re.exec(text)) !== null) {
    const prefix = text.slice(Math.max(0, m.index - 12), m.index);
    if (!prefix.includes('活动时间') && !prefix.includes('开启时间') && !label.includes('活动')) continue;
    const st = parseMs(m[1], m[2], m[3], m[4] || '0', m[5] || '0', m[6] || '0');
    const en = parseMs(m[7], m[8], m[9], m[10] || '23', m[11] || '59', m[12] || '59');
    if (!(en >= st) || Number.isNaN(st) || Number.isNaN(en)) continue;
    const aid = anchorId(label) || `act_${(awaitDigestStub(label + st + en))}`;
    out.push({ id: aid, title: label.slice(0, 80), start_epoch_ms: st, end_epoch_ms: en, daily_start: '00:00:00', daily_end: '23:59:59', source_url: url, source_date: '', calendar_version: '' });
  }
  return out;
}

function awaitDigestStub(s: string): string {
  let h = 0x811c9dc5;
  for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 0x01000193); }
  return (h >>> 0).toString(16).padStart(8, '0');
}

Deno.serve(async (req: Request) => {
  if (req.method !== 'POST') return jsonResponse({ ok: false, error: 'METHOD' }, 405);
  const expectedToken = Deno.env.get('CRON_TRIGGER_TOKEN') || '';
  const auth = req.headers.get('Authorization') || '';
  if (!expectedToken || auth !== `Bearer ${expectedToken}`) {
    return jsonResponse({ ok: false, error: 'CRON_TOKEN_INVALID' }, 401);
  }
  const sbUrl = (Deno.env.get('SUPABASE_URL') || '').replace(/\/+$/, '');
  const serviceKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') || '';
  if (!sbUrl || !serviceKey) return jsonResponse({ ok: false, error: 'ENV_MISSING' }, 500);

  try {
    const upstream = await fetch('https://yjcmgg.sanguosha.com/api/list', {
      headers: { 'User-Agent': 'Supabase-Edge-M10-CalendarSync/1.0' },
      signal: AbortSignal.timeout(20_000),
    });
    if (!upstream.ok) return jsonResponse({ ok: false, error: 'UPSTREAM_HTTP_' + upstream.status }, 502);
    const raw = await upstream.json();
    const items = Array.isArray(raw) ? raw : Array.isArray(raw.data) ? raw.data : [];
    const byId = new Map<string, WindowRow>();
    for (const a of ANCHORS) byId.set(a.id, { ...a });
    for (const item of items) {
      for (const w of extractWindows(String(item.label || ''), String(item.announcement || ''), 'https://yjcmgg.sanguosha.com/api/list')) {
        byId.set(w.id, w);
      }
    }
    const rows = Array.from(byId.values()).sort((a, b) => a.id.localeCompare(b.id));
    const canonical = JSON.stringify(rows.map((r) => [r.id, r.start_epoch_ms, r.end_epoch_ms]));
    const version = await sha256Hex16(canonical);
    for (const r of rows) r.calendar_version = version;
    const headers = {
      apikey: serviceKey,
      Authorization: `Bearer ${serviceKey}`,
      'Content-Type': 'application/json',
      Prefer: 'resolution=merge-duplicates',
    };
    const res = await fetch(`${sbUrl}/rest/v1/activity_calendar?on_conflict=id`, {
      method: 'POST', headers, body: JSON.stringify(rows),
    });
    if (!res.ok) return jsonResponse({ ok: false, error: 'DB_UPSERT_HTTP_' + res.status }, 502);
    return jsonResponse({ ok: true, version, upserted: rows.length, trigger: 'supabase_edge_cron' });
  } catch (_e) {
    // 不回显异常原文，避免上游 URL/请求上下文意外输出
    return jsonResponse({ ok: false, error: 'SYNC_RUNTIME_FAILED' }, 502);
  }
});
