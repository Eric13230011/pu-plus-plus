// GET /api/admin/stats?days=30&channel=team-apk —— 客户端统计查询（需要后台登录 Cookie）
import { json, todayStr, addDays, isAuthed, CHANNELS } from '../../_lib/stats.js';

function num(v) {
  const n = Number(v);
  return Number.isFinite(n) ? n : 0;
}

function cmpVer(a, b) {
  return String(a).localeCompare(String(b), undefined, { numeric: true });
}

export async function onRequestGet({ request, env }) {
  const secret = env && env.ADMIN_PASSWORD;
  if (!secret) return json({ ok: false, error: 'not_configured' }, 503);
  if (!(await isAuthed(request, secret))) return json({ ok: false, error: 'unauthorized' }, 401);
  if (!env.DB) return json({ ok: false, error: 'db_missing' }, 500);

  const url = new URL(request.url);
  const daysRaw = Number(url.searchParams.get('days') || 30);
  const days = Number.isInteger(daysRaw) && daysRaw >= 1 && daysRaw <= 365 ? daysRaw : 30;
  const channel = url.searchParams.get('channel') || 'team-apk';
  if (!Object.prototype.hasOwnProperty.call(CHANNELS, channel)) {
    return json({ ok: false, error: 'bad_channel' }, 400);
  }

  const to = todayStr();
  const from = addDays(to, -(days - 1));

  let results;
  try {
    results = await env.DB.batch([
      env.DB.prepare(
        `SELECT COUNT(DISTINCT device_id) AS active,
                COALESCE(SUM(requests), 0) AS requests,
                COALESCE(SUM(server_errors), 0) AS serverErrors,
                COALESCE(SUM(client_errors), 0) AS clientErrors
         FROM daily WHERE channel = ? AND date >= ? AND date <= ?`
      ).bind(channel, from, to),
      env.DB.prepare(
        `SELECT COUNT(*) AS n FROM devices WHERE channel = ? AND first_date >= ? AND first_date <= ?`
      ).bind(channel, from, to),
      env.DB.prepare(
        `SELECT dev.version_name AS versionName, dev.version_code AS versionCode, dev.pkg AS pkg,
                COUNT(DISTINCT daily.device_id) AS devices,
                COALESCE(SUM(daily.requests), 0) AS requests
         FROM daily JOIN devices dev ON dev.device_id = daily.device_id
         WHERE daily.channel = ? AND daily.date >= ? AND daily.date <= ?
         GROUP BY dev.version_name, dev.version_code, dev.pkg`
      ).bind(channel, from, to),
      env.DB.prepare(
        `SELECT CASE WHEN dev.android <> '' THEN dev.android ELSE '未知' END AS androidVersion,
                dev.sdk AS sdk,
                COUNT(DISTINCT daily.device_id) AS devices
         FROM daily JOIN devices dev ON dev.device_id = daily.device_id
         WHERE daily.channel = ? AND daily.date >= ? AND daily.date <= ?
         GROUP BY androidVersion, dev.sdk`
      ).bind(channel, from, to),
      env.DB.prepare(
        `SELECT CASE WHEN dev.rom_name <> '' THEN dev.rom_name ELSE '未知' END AS romName,
                CASE WHEN dev.rom_ver <> '' THEN dev.rom_ver ELSE '' END AS romVer,
                COUNT(DISTINCT daily.device_id) AS devices
         FROM daily JOIN devices dev ON dev.device_id = daily.device_id
         WHERE daily.channel = ? AND daily.date >= ? AND daily.date <= ?
         GROUP BY romName, romVer`
      ).bind(channel, from, to),
      env.DB.prepare(
        `SELECT date, COUNT(DISTINCT device_id) AS active,
                COALESCE(SUM(requests), 0) AS requests,
                COALESCE(SUM(server_errors), 0) AS serverErrors,
                COALESCE(SUM(client_errors), 0) AS clientErrors
         FROM daily WHERE channel = ? AND date >= ? AND date <= ?
         GROUP BY date ORDER BY date ASC`
      ).bind(channel, from, to),
      env.DB.prepare(
        `SELECT first_date AS date, COUNT(*) AS n FROM devices
         WHERE channel = ? AND first_date >= ? AND first_date <= ?
         GROUP BY first_date`
      ).bind(channel, from, to),
      env.DB.prepare(
        `SELECT MIN(first_date) AS d FROM devices WHERE channel = ?`
      ).bind(channel)
    ]);
  } catch (e) {
    return json({ ok: false, error: 'query_failed' }, 500);
  }

  const rows = (i) => (results[i] && results[i].results) || [];

  const s = rows(0)[0] || {};
  const active = num(s.active);
  const requests = num(s.requests);
  const serverErrors = num(s.serverErrors);
  const clientErrors = num(s.clientErrors);
  const newDevices = num((rows(1)[0] || {}).n);

  const versions = rows(2)
    .map(r => {
      const devices = num(r.devices);
      return {
        versionName: r.versionName || '',
        versionCode: num(r.versionCode),
        pkg: r.pkg || '',
        devices,
        share: active ? devices / active : 0,
        requests: num(r.requests)
      };
    })
    .sort((a, b) => b.versionCode - a.versionCode || b.versionName.localeCompare(a.versionName));

  const android = rows(3)
    .map(r => {
      const devices = num(r.devices);
      return {
        android: r.androidVersion || '未知',
        sdk: num(r.sdk),
        devices,
        share: active ? devices / active : 0
      };
    })
    .sort((a, b) => b.sdk - a.sdk || Number(b.android) - Number(a.android));

  const romMap = new Map();
  for (const r of rows(4)) {
    const name = r.romName || '未知';
    let g = romMap.get(name);
    if (!g) {
      g = { name, devices: 0, versions: [] };
      romMap.set(name, g);
    }
    const devices = num(r.devices);
    g.devices += devices;
    g.versions.push({ version: r.romVer || '', devices });
  }
  const roms = [...romMap.values()]
    .map(g => ({
      name: g.name,
      devices: g.devices,
      share: active ? g.devices / active : 0,
      versions: g.versions
        .sort((a, b) => b.devices - a.devices || cmpVer(b.version, a.version))
        .map(v => ({
          version: v.version,
          devices: v.devices,
          share: g.devices ? v.devices / g.devices : 0
        }))
    }))
    .sort((a, b) => b.devices - a.devices || a.name.localeCompare(b.name));

  const dailyMap = new Map(rows(5).map(r => [r.date, r]));
  const newMap = new Map(rows(6).map(r => [r.date, num(r.n)]));
  const daily = [];
  for (let d = from; d <= to; d = addDays(d, 1)) {
    const r = dailyMap.get(d);
    daily.push({
      date: d,
      active: r ? num(r.active) : 0,
      newDevices: newMap.get(d) || 0,
      requests: r ? num(r.requests) : 0,
      serverErrors: r ? num(r.serverErrors) : 0,
      clientErrors: r ? num(r.clientErrors) : 0
    });
  }

  const firstDate = (rows(7)[0] && rows(7)[0].d) || null;

  return json({
    ok: true,
    channel,
    channelName: CHANNELS[channel],
    days,
    from,
    to,
    timezone: 'Asia/Shanghai',
    firstDate,
    summary: {
      activeDevices: active,
      newDevices,
      requests,
      serverErrors,
      clientErrors,
      failRate: requests ? serverErrors / requests : 0
    },
    versions,
    android,
    roms,
    daily
  });
}

export function onRequest() {
  return json({ ok: false, error: 'method_not_allowed' }, 405, { Allow: 'GET' });
}
