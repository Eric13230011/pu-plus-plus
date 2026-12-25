// POST /api/admin/login —— 管理后台登录（密码来自 Cloudflare Secret ADMIN_PASSWORD）
import { json, safeEqual, makeSession, sessionCookie, SESSION_TTL } from '../../_lib/stats.js';

export async function onRequestPost({ request, env }) {
  const secret = env && env.ADMIN_PASSWORD;
  if (!secret) return json({ ok: false, error: 'not_configured' }, 503);
  let body;
  try { body = await request.json(); } catch (e) { return json({ ok: false, error: 'bad_json' }, 400); }
  const pw = body && typeof body.password === 'string' ? body.password : '';
  if (!pw || pw.length > 200 || !(await safeEqual(pw, secret))) {
    await new Promise(r => setTimeout(r, 500));
    return json({ ok: false, error: 'bad_password' }, 401);
  }
  const token = await makeSession(secret);
  return json({ ok: true }, 200, { 'Set-Cookie': sessionCookie(token, SESSION_TTL) });
}

export function onRequest() {
  return json({ ok: false, error: 'method_not_allowed' }, 405, { Allow: 'POST' });
}
