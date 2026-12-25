// PU++ 客户端统计后端公共工具（Pages Functions）
// 仅服务端使用；不要放进 pu-tool/ 静态目录。

export const CHANNELS = {
  'team-apk': 'Android 团队版'
};

export const TZ_OFFSET_MS = 8 * 3600 * 1000; // Asia/Shanghai
export const COOKIE_NAME = 'pu_admin';
export const SESSION_TTL = 7 * 86400; // 7 天

export function json(data, status = 200, headers = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff',
      ...headers
    }
  });
}

export function todayStr(now = Date.now()) {
  return new Date(now + TZ_OFFSET_MS).toISOString().slice(0, 10);
}

export function addDays(dateStr, delta) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateStr);
  const t = Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3])) + delta * 86400000;
  return new Date(t).toISOString().slice(0, 10);
}

const encoder = new TextEncoder();

function toB64Url(bytes) {
  let bin = '';
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function sha256(text) {
  return new Uint8Array(await crypto.subtle.digest('SHA-256', encoder.encode(String(text))));
}

// 固定时间比较（先各自做 SHA-256，长度一致）
export async function safeEqual(a, b) {
  const x = await sha256(a);
  const y = await sha256(b);
  let d = 0;
  for (let i = 0; i < x.length; i++) d |= x[i] ^ y[i];
  return d === 0;
}

function safeEqualStr(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

async function hmac(secret, msg) {
  const key = await crypto.subtle.importKey(
    'raw', encoder.encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']
  );
  const sig = await crypto.subtle.sign('HMAC', key, encoder.encode(msg));
  return toB64Url(new Uint8Array(sig));
}

export async function makeSession(secret) {
  const payload = 'v1.' + (Math.floor(Date.now() / 1000) + SESSION_TTL);
  return payload + '.' + (await hmac(secret, payload));
}

export function sessionCookie(value, maxAge) {
  return `${COOKIE_NAME}=${value}; HttpOnly; Path=/api/admin; Secure; SameSite=Strict; Max-Age=${maxAge}`;
}

export async function isAuthed(request, secret) {
  if (!secret) return false;
  const cookie = request.headers.get('Cookie') || '';
  const m = new RegExp('(?:^|;\\s*)' + COOKIE_NAME + '=([^;]+)').exec(cookie);
  if (!m) return false;
  const parts = m[1].split('.');
  if (parts.length !== 3 || parts[0] !== 'v1') return false;
  const exp = Number(parts[1]);
  if (!Number.isFinite(exp) || exp * 1000 <= Date.now()) return false;
  const expect = await hmac(secret, parts[0] + '.' + parts[1]);
  return safeEqualStr(parts[2], expect);
}
