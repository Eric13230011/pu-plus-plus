// POST /api/admin/logout —— 清除管理后台登录 Cookie
import { json, sessionCookie } from '../../_lib/stats.js';

export async function onRequestPost() {
  return json({ ok: true }, 200, { 'Set-Cookie': sessionCookie('', 0) });
}

export function onRequest() {
  return json({ ok: false, error: 'method_not_allowed' }, 405, { Allow: 'POST' });
}
