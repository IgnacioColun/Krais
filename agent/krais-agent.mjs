#!/usr/bin/env node
/**
 * Krais LAN Ping & Sync Agent (Node.js stdlib, cero dependencias npm).
 * Sirve la app Krais + ICMP Ping real + TCP Port Probe + Sync LAN.
 *
 * Uso:
 *   node agent/krais-agent.mjs --port 8787
 */
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import net from 'node:net';
import { execFile } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT_DIR = path.resolve(__dirname, '..');
const TEAM_FILE = path.join(ROOT_DIR, 'data', 'team-workspace.json');
const HOST_RE = /^[a-zA-Z0-9._:-]{2,253}$/;

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.webmanifest': 'application/manifest+json; charset=utf-8'
};

function parsePortArg() {
  const idx = process.argv.indexOf('--port');
  if (idx !== -1 && process.argv[idx + 1]) {
    const p = Number(process.argv[idx + 1]);
    if (p > 0 && p < 65536) return p;
  }
  return Number(process.env.PORT) || 8787;
}

function sendJson(res, status, obj) {
  const body = Buffer.from(JSON.stringify(obj), 'utf8');
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': body.length,
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, PUT, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type',
    'Access-Control-Allow-Private-Network': 'true',
    'Cache-Control': 'no-store'
  });
  res.end(body);
}

function singleIcmpPing(host, seq) {
  return new Promise((resolve) => {
    const isWin = process.platform === 'win32';
    const args = isWin ? ['-n', '1', '-w', '1500', host] : ['-c', '1', '-W', '2', host];
    const t0 = performance.now();
    execFile('ping', args, { timeout: 3000 }, (err, stdout, stderr) => {
      const out = (stdout || '') + '\n' + (stderr || '');
      if (!err) {
        const mTime = out.match(/(?:time|tiempo)[=<]\s*([\d.,]+)\s*ms/i);
        const rtt = mTime ? parseFloat(mTime[1].replace(',', '.')) : Math.round((performance.now() - t0) * 10) / 10;
        const mTtl = out.match(/ttl[=:]\s*(\d+)/i);
        const ttl = mTtl ? Number(mTtl[1]) : null;
        const mIp = out.match(/\b(\d{1,3}(?:\.\d{1,3}){3})\b/);
        resolve({
          seq,
          ok: true,
          rttMs: Math.round(rtt * 10) / 10,
          ttl,
          ip: mIp ? mIp[1] : host,
          status: 'ICMP Echo Reply'
        });
      } else {
        resolve({ seq, ok: false, rttMs: null, ttl: null, ip: host, status: 'Timeout / Unreachable' });
      }
    });
  });
}

async function runPing(host, count = 4) {
  if (!HOST_RE.test(host)) throw new Error('Host inválido');
  const n = Math.max(1, Math.min(10, Number(count) || 4));
  const samples = [];
  let resolvedIp = host;
  let ttlLast = null;

  for (let i = 1; i <= n; i++) {
    const s = await singleIcmpPing(host, i);
    if (s.ok) {
      resolvedIp = s.ip || resolvedIp;
      if (s.ttl != null) ttlLast = s.ttl;
    }
    samples.push({ seq: s.seq, ok: s.ok, rttMs: s.rttMs, ttl: s.ttl, status: s.status });
  }

  const rtts = samples.filter((s) => s.ok && s.rttMs != null).map((s) => s.rttMs);
  const recv = rtts.length;
  return {
    ok: recv > 0,
    host,
    resolvedIp,
    sent: n,
    received: recv,
    lossPct: Math.round(((n - recv) / n) * 100),
    minMs: recv ? Math.min(...rtts) : null,
    avgMs: recv ? Math.round((rtts.reduce((a, b) => a + b, 0) / recv) * 10) / 10 : null,
    maxMs: recv ? Math.max(...rtts) : null,
    ttl: ttlLast,
    samples
  };
}

function probeSingleTcp(host, port) {
  return new Promise((resolve) => {
    const t0 = performance.now();
    const sock = new net.Socket();
    let done = false;
    const finish = (open) => {
      if (done) return;
      done = true;
      sock.destroy();
      resolve({ port, open, ms: Math.round((performance.now() - t0) * 10) / 10 });
    };
    sock.setTimeout(800);
    sock.once('connect', () => finish(true));
    sock.once('timeout', () => finish(false));
    sock.once('error', () => finish(false));
    sock.connect(port, host);
  });
}

async function runTcp(host, portsRaw) {
  if (!HOST_RE.test(host)) throw new Error('Host inválido');
  const ports = (portsRaw || '22,80,443,3389,8080')
    .split(',')
    .map((s) => Number(s.trim()))
    .filter((p) => Number.isInteger(p) && p >= 1 && p <= 65535)
    .slice(0, 12);
  const list = ports.length ? ports : [22, 80, 443, 3389, 8080];
  const results = await Promise.all(list.map((p) => probeSingleTcp(host, p)));
  return { ok: true, host, ports: results };
}

const PORT = parsePortArg();

const server = http.createServer(async (req, res) => {
  if (req.method === 'OPTIONS') {
    res.writeHead(204, {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET, PUT, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type',
      'Access-Control-Allow-Private-Network': 'true'
    });
    res.end();
    return;
  }

  const u = new URL(req.url || '/', `http://127.0.0.1:${PORT}`);
  const p = u.pathname;

  if (p === '/api/health') {
    return sendJson(res, 200, {
      app: 'krais-agent',
      version: '1.0.0',
      platform: `node-${process.platform}`,
      hostname: os.hostname()
    });
  }

  if (p === '/api/ping') {
    try {
      const host = (u.searchParams.get('host') || '').trim();
      const count = u.searchParams.get('count') || '4';
      return sendJson(res, 200, await runPing(host, count));
    } catch (err) {
      return sendJson(res, 400, { error: err.message });
    }
  }

  if (p === '/api/tcp') {
    try {
      const host = (u.searchParams.get('host') || '').trim();
      const ports = u.searchParams.get('ports') || '';
      return sendJson(res, 200, await runTcp(host, ports));
    } catch (err) {
      return sendJson(res, 400, { error: err.message });
    }
  }

  if (p === '/api/workspace') {
    if (req.method === 'PUT') {
      const chunks = [];
      for await (const ch of req) chunks.push(ch);
      try {
        const parsed = JSON.parse(Buffer.concat(chunks).toString('utf8'));
        fs.mkdirSync(path.dirname(TEAM_FILE), { recursive: true });
        fs.writeFileSync(TEAM_FILE, JSON.stringify(parsed, null, 2), 'utf8');
        return sendJson(res, 200, { ok: true, saved: true });
      } catch (err) {
        return sendJson(res, 400, { error: err.message });
      }
    }
    if (fs.existsSync(TEAM_FILE)) {
      const data = JSON.parse(fs.readFileSync(TEAM_FILE, 'utf8'));
      return sendJson(res, 200, data);
    }
    return sendJson(res, 200, { racks: [] });
  }

  const rel = p === '/' ? 'index.html' : p.replace(/^\/+/, '');
  const fullPath = path.resolve(ROOT_DIR, rel);
  if (!fullPath.startsWith(ROOT_DIR) || !fs.existsSync(fullPath) || fs.statSync(fullPath).isDirectory()) {
    res.writeHead(404);
    res.end('404 Not Found');
    return;
  }

  const ext = path.extname(fullPath).toLowerCase();
  const mime = MIME_TYPES[ext] || 'application/octet-stream';
  const buf = fs.readFileSync(fullPath);
  res.writeHead(200, {
    'Content-Type': mime,
    'Content-Length': buf.length,
    'Access-Control-Allow-Origin': '*',
    'Cache-Control': 'no-store'
  });
  res.end(buf);
});

server.listen(PORT, '0.0.0.0', () => {
  console.log('\n==========================================================');
  console.log('  KRAIS LAN AGENT ACTIVO (Node.js)');
  console.log('==========================================================');
  console.log(`  Local : http://127.0.0.1:${PORT}`);
  const nets = os.networkInterfaces();
  for (const ifaces of Object.values(nets)) {
    for (const addr of ifaces || []) {
      if (addr.family === 'IPv4' && !addr.internal) {
        console.log(`  Celular / LAN : http://${addr.address}:${PORT}`);
      }
    }
  }
  console.log('  Presiona Ctrl+C para detener.\n');
});
