const root = new URL('./pu-tool/', import.meta.url);
const types = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon',
  '.apk': 'application/vnd.android.package-archive'
};
const port = Number(process.env.PORT) || 8787;

function clientIp(server, req) {
  try {
    const info = server.requestIP(req);
    if (!info || !info.address) return '-';
    return info.address.replace(/^::ffff:/, '');
  } catch (e) {
    return '-';
  }
}

const server = Bun.serve({
  port,
  hostname: '0.0.0.0',
  async fetch(req, server) {
    const started = Date.now();
    const u = new URL(req.url);
    // 只记录路径，不记录查询串，避免 ?token= 之类的敏感信息落进日志
    const path = u.pathname;
    const finish = (res) => {
      const t = new Date().toLocaleTimeString('zh-CN', { hour12: false });
      console.log(`${t} ${clientIp(server, req)} ${req.method} ${path} ${res.status} ${Date.now() - started}ms`);
      return res;
    };

    // 手机连通性自检：浏览器打开 /__ping 能看到 pong 就说明网络通
    if (path === '/__ping') {
      return finish(new Response(`pong ${clientIp(server, req)}`, {
        headers: { 'Content-Type': 'text/plain; charset=utf-8', 'Cache-Control': 'no-store' }
      }));
    }
    if (path === '/favicon.ico') return finish(new Response(null, { status: 204 }));

    let p;
    try {
      p = decodeURIComponent(path === '/' ? '/index.html' : path);
    } catch (e) {
      return finish(new Response('Bad Request', { status: 400 }));
    }
    if (p.includes('..')) return finish(new Response('Forbidden', { status: 403 }));

    const file = Bun.file(new URL('.' + p, root));
    if (!(await file.exists())) return finish(new Response('Not found', { status: 404 }));

    const ext = p.slice(p.lastIndexOf('.'));
    const headers = {
      'Content-Type': types[ext] || 'application/octet-stream',
      'X-Content-Type-Options': 'nosniff'
    };
    headers['Cache-Control'] = ext === '.html' || !types[ext] ? 'no-cache' : 'public, max-age=3600';
    if (req.method === 'HEAD') return finish(new Response(null, { headers }));
    return finish(new Response(file, { headers }));
  }
});

console.log(`serving http://localhost:${server.port}/`);
try {
  const nets = require('node:os').networkInterfaces();
  const lan = Object.values(nets).flat().filter(n => n && n.family === 'IPv4' && !n.internal).map(n => n.address);
  if (lan.length) {
    console.log(`手机/局域网访问: ${lan.map(ip => `http://${ip}:${server.port}/`).join('  ')}`);
    console.log('手机打不开时，先打开一遍 <局域网地址>/__ping，能显示 pong 说明网络是通的。');
  }
} catch (e) {}
