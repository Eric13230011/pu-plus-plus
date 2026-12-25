// POST /api/track —— 接收 Android 团队版匿名客户端统计上报
// 只接收匿名设备 ID、版本/系统信息、接口请求计数；不接收账号、token、学号、姓名、活动内容。
import { json, todayStr, CHANNELS } from '../_lib/stats.js';

function cleanStr(v, max) {
  if (typeof v !== 'string') return '';
  return v.replace(/[\u0000-\u001f\u007f]/g, '').trim().slice(0, max);
}
function safeToken(v, max) {
  return cleanStr(v, max * 2).replace(/[^0-9A-Za-z._-]/g, '').slice(0, max);
}
function safeText(v, max) {
  return cleanStr(v, max * 2).replace(/[^一-龥A-Za-z0-9 ._+-]/g, '').slice(0, max);
}
function toInt(v) {
  if (v === undefined || v === null || v === '') return 0;
  const n = typeof v === 'number' ? v : Number(v);
  return Number.isInteger(n) ? n : NaN;
}

export async function onRequestPost({ request, env }) {
  try {
    if (!env || !env.DB) return json({ ok: false, error: 'db_missing' }, 500);
    const text = await request.text();
    if (!text || text.length > 2048) return json({ ok: false, error: 'bad_size' }, 400);
    let body;
    try { body = JSON.parse(text); } catch (e) { return json({ ok: false, error: 'bad_json' }, 400); }
    if (!body || typeof body !== 'object' || Array.isArray(body)) {
      return json({ ok: false, error: 'bad_body' }, 400);
    }

    const id = typeof body.id === 'string' ? body.id : '';
    if (!/^[0-9a-f]{32}$/.test(id)) return json({ ok: false, error: 'bad_id' }, 400);

    const channel = typeof body.channel === 'string' ? body.channel : '';
    if (!Object.prototype.hasOwnProperty.call(CHANNELS, channel)) {
      return json({ ok: false, error: 'bad_channel' }, 400);
    }

    const pkg = safeToken(body.pkg, 64);
    const ver = safeToken(body.ver, 16);
    const vc = toInt(body.vc);
    const android = safeText(body.android, 16);
    const sdk = toInt(body.sdk);
    const rom = safeText(body.rom, 24);
    const romVer = safeText(body.romVer, 40);
    const requests = toInt(body.requests);
    const serverErrors = toInt(body.serverErrors);
    const clientErrors = toInt(body.clientErrors);

    const bad =
      !Number.isInteger(vc) || vc < 0 || vc > 1000000 ||
      !Number.isInteger(sdk) || sdk < 0 || sdk > 1000 ||
      !Number.isInteger(requests) || requests < 0 || requests > 10000 ||
      !Number.isInteger(serverErrors) || serverErrors < 0 || serverErrors > requests ||
      !Number.isInteger(clientErrors) || clientErrors < 0 || clientErrors > requests ||
      serverErrors + clientErrors > requests;
    if (bad) return json({ ok: false, error: 'bad_fields' }, 400);

    const now = Date.now();
    const date = todayStr(now);

    await env.DB.batch([
      env.DB.prepare(
        `INSERT INTO devices (device_id, channel, pkg, version_name, version_code, android, sdk, rom_name, rom_ver, first_seen, last_seen, first_date)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(device_id) DO UPDATE SET
           channel = excluded.channel,
           pkg = CASE WHEN excluded.pkg <> '' THEN excluded.pkg ELSE devices.pkg END,
           version_name = CASE WHEN excluded.version_code > 0 THEN excluded.version_name ELSE devices.version_name END,
           version_code = CASE WHEN excluded.version_code > 0 THEN excluded.version_code ELSE devices.version_code END,
           android = CASE WHEN excluded.android <> '' THEN excluded.android ELSE devices.android END,
           sdk = CASE WHEN excluded.sdk > 0 THEN excluded.sdk ELSE devices.sdk END,
           rom_name = CASE WHEN excluded.rom_name <> '' THEN excluded.rom_name ELSE devices.rom_name END,
           rom_ver = CASE WHEN excluded.rom_ver <> '' THEN excluded.rom_ver ELSE devices.rom_ver END,
           last_seen = excluded.last_seen`
      ).bind(id, channel, pkg, ver, vc, android, sdk, rom, romVer, now, now, date),
      env.DB.prepare(
        `INSERT INTO daily (date, device_id, channel, requests, server_errors, client_errors, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(date, device_id, channel) DO UPDATE SET
           requests = requests + excluded.requests,
           server_errors = server_errors + excluded.server_errors,
           client_errors = client_errors + excluded.client_errors,
           updated_at = excluded.updated_at`
      ).bind(date, id, channel, requests, serverErrors, clientErrors, now)
    ]);

    return json({ ok: true });
  } catch (e) {
    return json({ ok: false, error: 'server_error' }, 500);
  }
}

export function onRequest({ request }) {
  if (request.method !== 'POST') {
    return json({ ok: false, error: 'method_not_allowed' }, 405, { Allow: 'POST' });
  }
  return json({ ok: false, error: 'method_not_allowed' }, 405, { Allow: 'POST' });
}
