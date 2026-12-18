/**
 * Krais Network Ping & TCP Reachability Engine
 * Supports:
 *  1) Krais LAN Agent (real OS ICMP ping + TCP port probe via HTTP API)
 *  2) Direct Browser HTTP/HTTPS Timing Probe (zero backend)
 *  3) Explicit Demo Simulation (clearly marked, for offline/showcase demo racks)
 */
(function (global) {
  'use strict';

  const DEMO_RACK_IDS = new Set(['rack-mdf-core', 'rack-idf-bodega']);

  function isValidHost(host) {
    if (!host || typeof host !== 'string') return false;
    const h = host.trim();
    if (h.length < 2 || h.length > 253) return false;
    return /^[a-zA-Z0-9._:-]+$/.test(h);
  }

  function isPrivateOrLocalIp(host) {
    const h = String(host || '').trim();
    return (
      h === 'localhost' ||
      h === '127.0.0.1' ||
      /^10\./.test(h) ||
      /^192\.168\./.test(h) ||
      /^172\.(1[6-9]|2\d|3[01])\./.test(h) ||
      /^169\.254\./.test(h) ||
      /\.local$/i.test(h)
    );
  }

  async function checkAgentHealth(agentUrl) {
    const candidates = [];
    if (agentUrl) candidates.push(String(agentUrl).replace(/\/+$/, ''));
    if (global.location.protocol !== 'file:') {
      candidates.push(global.location.origin);
    }
    for (const base of candidates) {
      try {
        const ctrl = new AbortController();
        const timer = setTimeout(() => ctrl.abort(), 1400);
        const resp = await fetch(base + '/api/health', { cache: 'no-store', signal: ctrl.signal });
        clearTimeout(timer);
        if (resp.ok) {
          const data = await resp.json();
          if (data && data.app === 'krais-agent') {
            return { available: true, baseUrl: base, info: data };
          }
        }
      } catch (_) {}
    }
    return { available: false, baseUrl: null, info: null };
  }

  async function pingViaAgent(baseUrl, host, count = 4) {
    const url = `${baseUrl}/api/ping?host=${encodeURIComponent(host)}&count=${encodeURIComponent(count)}`;
    const resp = await fetch(url, { cache: 'no-store' });
    if (!resp.ok) {
      const errText = await resp.text().catch(() => '');
      throw new Error(errText || `Error HTTP ${resp.status} en Agente LAN`);
    }
    const data = await resp.json();
    return Object.assign({}, data, {
      mode: 'agent',
      simulated: false
    });
  }

  async function tcpCheckViaAgent(baseUrl, host, ports = [22, 80, 443, 3389, 8080]) {
    const url = `${baseUrl}/api/tcp?host=${encodeURIComponent(host)}&ports=${encodeURIComponent(ports.join(','))}`;
    const resp = await fetch(url, { cache: 'no-store' });
    if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
    return resp.json();
  }

  async function singleBrowserHttpProbe(host, timeoutMs = 2200) {
    const isHttpsPage = global.location.protocol === 'https:';
    const protocols = isHttpsPage ? ['https'] : ['http', 'https'];
    let lastErr = null;

    for (const proto of protocols) {
      const url = `${proto}://${host}/?_krais_probe=${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      const ctrl = new AbortController();
      const timer = setTimeout(() => ctrl.abort(), timeoutMs);
      const t0 = performance.now();
      try {
        await fetch(url, {
          method: 'GET',
          mode: 'no-cors',
          cache: 'no-store',
          signal: ctrl.signal
        });
        clearTimeout(timer);
        const dt = Math.max(0.4, performance.now() - t0);
        return {
          ok: true,
          rttMs: Math.round(dt * 10) / 10,
          protocol: proto.toUpperCase(),
          status: `${proto.toUpperCase()} OK`
        };
      } catch (err) {
        clearTimeout(timer);
        lastErr = err;
      }
    }

    const isTimeout = lastErr && lastErr.name === 'AbortError';
    return {
      ok: false,
      rttMs: null,
      protocol: isHttpsPage ? 'HTTPS' : 'HTTP',
      blockedMixedContent: isHttpsPage && isPrivateOrLocalIp(host),
      status: isTimeout ? 'TIMEOUT' : 'UNREACHABLE'
    };
  }

  async function pingViaBrowser(host, count = 4) {
    const samples = [];
    let blockedMixed = false;

    for (let i = 1; i <= count; i++) {
      const res = await singleBrowserHttpProbe(host, 2000);
      if (res.blockedMixedContent) blockedMixed = true;
      samples.push({
        seq: i,
        ok: res.ok,
        rttMs: res.rttMs,
        ttl: null,
        status: res.status
      });
      if (i < count) await new Promise((r) => setTimeout(r, 180));
    }

    const rtts = samples.filter((s) => s.ok && s.rttMs != null).map((s) => s.rttMs);
    const received = rtts.length;
    const sent = samples.length;
    const lossPct = Math.round(((sent - received) / sent) * 100);

    return {
      ok: received > 0,
      host,
      resolvedIp: host,
      mode: 'browser',
      simulated: false,
      blockedMixedContent: blockedMixed && received === 0,
      sent,
      received,
      lossPct,
      minMs: rtts.length ? Math.min(...rtts) : null,
      avgMs: rtts.length ? Math.round((rtts.reduce((a, b) => a + b, 0) / rtts.length) * 10) / 10 : null,
      maxMs: rtts.length ? Math.max(...rtts) : null,
      ttl: null,
      samples,
      note:
        received > 0
          ? 'Sonda HTTP/HTTPS desde navegador (sin ICMP nativo).'
          : blockedMixed
            ? 'El navegador bloquea HTTP local desde HTTPS (Mixed Content) o el nodo no expone web. Activa Agente Krais LAN para ICMP real.'
            : 'Sin respuesta HTTP/HTTPS (el host puede responder solo a ICMP o estar caído). Conecta Agente Krais LAN para ping ICMP real.'
    };
  }

  async function pingSimulatedDemo(port, host, count = 4) {
    const isDown = port && port.status === 'down';
    const isTrunk = port && port.status === 'trunk';
    const baseLatency = isTrunk ? 1.1 : port && port.type === 'sfp' ? 1.5 : 3.2;
    const samples = [];

    for (let i = 1; i <= count; i++) {
      await new Promise((r) => setTimeout(r, 160));
      if (isDown) {
        samples.push({ seq: i, ok: false, rttMs: null, ttl: null, status: 'Request timed out' });
      } else {
        const jitter = (Math.sin(i * 2.1 + host.length) * 0.6 + 0.7);
        const rtt = Math.round((baseLatency + jitter) * 10) / 10;
        samples.push({ seq: i, ok: true, rttMs: rtt, ttl: 64, status: 'ICMP Echo Reply (Demo)' });
      }
    }

    const rtts = samples.filter((s) => s.ok).map((s) => s.rttMs);
    const sent = samples.length;
    const received = rtts.length;

    return {
      ok: received > 0,
      host,
      resolvedIp: host,
      mode: 'demo',
      simulated: true,
      sent,
      received,
      lossPct: Math.round(((sent - received) / sent) * 100),
      minMs: rtts.length ? Math.min(...rtts) : null,
      avgMs: rtts.length ? Math.round((rtts.reduce((a, b) => a + b, 0) / rtts.length) * 10) / 10 : null,
      maxMs: rtts.length ? Math.max(...rtts) : null,
      ttl: received > 0 ? 64 : null,
      samples,
      note: 'Simulación educativa sobre rack demo. Para ping ICMP real en tu red ejecuta el Agente Krais LAN.'
    };
  }

  async function executePing({ host, count = 4, port = null, rack = null, settings = {} }) {
    const cleanHost = String(host || '').trim();
    if (!isValidHost(cleanHost)) {
      throw new Error('Dirección IP o hostname inválido o vacío');
    }

    const mode = settings.pingMode || 'auto';
    const isDemoRack = rack && DEMO_RACK_IDS.has(rack.id);

    if (mode === 'demo') {
      return pingSimulatedDemo(port, cleanHost, count);
    }

    if (mode === 'agent' || mode === 'auto') {
      const health = await checkAgentHealth(settings.agentUrl);
      if (health.available) {
        return pingViaAgent(health.baseUrl, cleanHost, count);
      }
      if (mode === 'agent') {
        throw new Error('Agente Krais LAN no accesible. Verifica que krais-agent esté ejecutándose y la URL en Ajustes.');
      }
    }

    if (mode === 'auto' && isDemoRack && settings.allowDemoPingOnDemoRacks !== false) {
      return pingSimulatedDemo(port, cleanHost, count);
    }

    return pingViaBrowser(cleanHost, count);
  }

  function renderSparklineSvg(values, width = 260, height = 46) {
    if (!values || values.length === 0) {
      return `<svg viewBox="0 0 ${width} ${height}" width="100%" height="${height}"></svg>`;
    }
    const valid = values.filter((v) => v != null && isFinite(v));
    const maxVal = valid.length ? Math.max(...valid, 5) : 10;
    const minVal = 0;
    const padX = 6;
    const padY = 6;
    const usableW = width - padX * 2;
    const usableH = height - padY * 2;
    const step = values.length > 1 ? usableW / (values.length - 1) : 0;

    let path = '';
    let dots = '';
    values.forEach((v, idx) => {
      const x = padX + idx * step;
      if (v == null || !isFinite(v)) {
        dots += `<circle cx="${x.toFixed(1)}" cy="${height - padY}" r="3.2" fill="#EF4444"/>`;
      } else {
        const norm = (v - minVal) / (maxVal - minVal || 1);
        const y = padY + usableH - norm * usableH;
        path += (path ? ' L ' : 'M ') + `${x.toFixed(1)} ${y.toFixed(1)}`;
        dots += `<circle cx="${x.toFixed(1)}" cy="${y.toFixed(1)}" r="2.8" fill="#10B981"/>`;
      }
    });

    return `
      <svg viewBox="0 0 ${width} ${height}" width="100%" height="${height}" class="ping-sparkline">
        <line x1="0" y1="${height - padY}" x2="${width}" y2="${height - padY}" stroke="rgba(148,163,184,0.16)" stroke-width="1"/>
        ${path ? `<path d="${path}" fill="none" stroke="#38BDF8" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>` : ''}
        ${dots}
      </svg>
    `;
  }

  global.KraisPing = {
    isValidHost,
    checkAgentHealth,
    executePing,
    tcpCheckViaAgent,
    renderSparklineSvg
  };
})(window);
