/**
 * Krais NFC, QR & Deep-Link Field Navigation Helper
 * - Deep-links: ?rack=<id>&port=<id> or ?nfc=<tagId>
 * - Web NFC (NDEFReader) read & write on Android Chrome
 * - Camera QR scan via BarcodeDetector API
 * - Printable Rack Cabinet Label (QR + NFC Tag + Rack Code)
 */
(function (global) {
  'use strict';

  function hasWebNfc() {
    return typeof global.NDEFReader === 'function';
  }

  function hasQrBarcodeDetector() {
    return typeof global.BarcodeDetector === 'function' && !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia);
  }

  function getCanonicalBaseUrl() {
    if (global.location.protocol === 'file:') {
      return 'https://ignaciocolun.github.io/Krais/';
    }
    return global.location.origin + global.location.pathname;
  }

  function buildRackUrl(rackId, portId = null) {
    const base = getCanonicalBaseUrl();
    const url = new URL(base);
    url.searchParams.set('rack', rackId);
    if (portId) url.searchParams.set('port', portId);
    return url.toString();
  }

  function parseDeepLink(search = global.location.search, hash = global.location.hash) {
    const params = new URLSearchParams(search || '');
    let rack = params.get('rack') || null;
    let port = params.get('port') || null;
    let nfc = params.get('nfc') || null;

    if (!rack && hash && hash.includes('rack=')) {
      const hp = new URLSearchParams(hash.replace(/^#/, ''));
      rack = hp.get('rack') || rack;
      port = hp.get('port') || port;
      nfc = hp.get('nfc') || nfc;
    }
    return { rack, port, nfc };
  }

  function resolveUrlOrCodeToTarget(rawText, racks) {
    const text = String(rawText || '').trim();
    if (!text) return null;

    // Try URL parsing
    try {
      const parsed = new URL(text);
      const dl = parseDeepLink(parsed.search, parsed.hash);
      if (dl.rack || dl.nfc) return dl;
    } catch (_) {}

    // Try matching rack code, rack id, or nfcTagId directly
    const lower = text.toLowerCase();
    const hit = (racks || []).find(
      (r) =>
        r.id.toLowerCase() === lower ||
        (r.code && r.code.toLowerCase() === lower) ||
        (r.nfcTagId && r.nfcTagId.toLowerCase() === lower)
    );
    if (hit) return { rack: hit.id, port: null, nfc: hit.nfcTagId || null };
    return null;
  }

  async function scanNfcOnce({ racks, onStatus, onMatch, onError }) {
    if (!hasWebNfc()) {
      throw new Error('Web NFC requiere Chrome en Android (HTTPS). En iOS acerca el teléfono al tag URI con la app abierta o cerrada.');
    }
    const ndef = new global.NDEFReader();
    const ctrl = new AbortController();
    await ndef.scan({ signal: ctrl.signal });
    if (onStatus) onStatus('Acerca el teléfono a la etiqueta NFC del gabinete...');

    ndef.onreadingerror = () => {
      if (onError) onError(new Error('No se pudo leer la etiqueta NFC. Intenta acercar más el celular.'));
    };

    ndef.onreading = (event) => {
      const decoder = new TextDecoder();
      let foundText = '';
      if (event.message && Array.isArray(event.message.records)) {
        for (const rec of event.message.records) {
          if (rec.recordType === 'url' || rec.recordType === 'text') {
            foundText = decoder.decode(rec.data);
            const target = resolveUrlOrCodeToTarget(foundText, racks);
            if (target) {
              ctrl.abort();
              if (onMatch) onMatch(target, foundText, event.serialNumber);
              return;
            }
          }
        }
      }
      if (event.serialNumber) {
        const serialMatch = resolveUrlOrCodeToTarget(event.serialNumber, racks);
        if (serialMatch) {
          ctrl.abort();
          if (onMatch) onMatch(serialMatch, event.serialNumber, event.serialNumber);
          return;
        }
      }
      ctrl.abort();
      if (onError) {
        onError(new Error(foundText ? `Etiqueta leída ("${foundText}") pero no coincide con ningún rack.` : 'Etiqueta NFC vacía o sin URL Krais.'));
      }
    };

    return () => ctrl.abort();
  }

  async function writeNfcUrl(url) {
    if (!hasWebNfc()) {
      throw new Error('Grabar NFC directo requiere Chrome en Android sobre HTTPS. También puedes copiar la URL y grabarla con la app NFC Tools (iOS/Android).');
    }
    const ndef = new global.NDEFReader();
    await ndef.write({
      records: [{ recordType: 'url', data: url }]
    });
    return true;
  }

  async function startQrCameraScan(videoEl, racks, onDetected, onError) {
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      throw new Error('Cámara no disponible en este navegador o contexto.');
    }
    if (typeof global.BarcodeDetector !== 'function') {
      throw new Error('Tu navegador no soporta BarcodeDetector nativo. Puedes usar la cámara nativa del celular para abrir el QR directamente.');
    }
    const detector = new global.BarcodeDetector({ formats: ['qr_code'] });
    const stream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: { ideal: 'environment' } },
      audio: false
    });
    videoEl.srcObject = stream;
    await videoEl.play();

    let stopped = false;
    let timer = null;

    const stop = () => {
      stopped = true;
      if (timer) clearTimeout(timer);
      stream.getTracks().forEach((t) => t.stop());
      videoEl.srcObject = null;
    };

    const tick = async () => {
      if (stopped) return;
      try {
        if (videoEl.readyState >= 2) {
          const codes = await detector.detect(videoEl);
          if (codes && codes.length > 0) {
            const raw = codes[0].rawValue;
            const target = resolveUrlOrCodeToTarget(raw, racks);
            if (target) {
              stop();
              onDetected(target, raw);
              return;
            }
          }
        }
      } catch (err) {
        if (onError) onError(err);
      }
      timer = setTimeout(tick, 260);
    };
    tick();

    return stop;
  }

  function escapeXml(str) {
    return String(str || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function buildCabinetLabelSvg(rack, deepUrl) {
    const qrSvg = global.KraisQR.toSvg(deepUrl, { size: 170, fg: '#090D16', bg: '#FFFFFF', quiet: 2 });
    const innerQr = qrSvg.replace(/^<svg[^>]*>/, '').replace(/<\/svg>$/, '');
    const viewBoxMatch = qrSvg.match(/viewBox="0 0 (\d+) (\d+)"/);
    const qrVb = viewBoxMatch ? Number(viewBoxMatch[1]) : 35;

    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 640 280" width="640" height="280">
  <rect width="640" height="280" rx="18" fill="#FFFFFF" stroke="#0F172A" stroke-width="4"/>
  <rect x="0" y="0" width="640" height="58" rx="14" fill="#0F172A"/>
  <rect x="0" y="40" width="640" height="18" fill="#0F172A"/>
  <text x="26" y="37" fill="#38BDF8" font-family="ui-monospace, monospace" font-size="20" font-weight="bold">KRAIS · INTERACTIVE RACK LENS</text>
  <text x="614" y="37" fill="#10B981" font-family="ui-monospace, monospace" font-size="15" font-weight="bold" text-anchor="end">NFC + QR</text>

  <g transform="translate(26, 78)">
    <rect x="-4" y="-4" width="184" height="184" rx="10" fill="#FFFFFF" stroke="#CBD5E1" stroke-width="2"/>
    <svg x="0" y="0" width="176" height="176" viewBox="0 0 ${qrVb} ${qrVb}">${innerQr}</svg>
  </g>

  <text x="234" y="106" fill="#0F172A" font-family="system-ui, sans-serif" font-size="24" font-weight="800">${escapeXml(rack.code || rack.name)}</text>
  <text x="234" y="134" fill="#334155" font-family="system-ui, sans-serif" font-size="16" font-weight="600">${escapeXml(rack.name)}</text>
  <text x="234" y="160" fill="#475569" font-family="system-ui, sans-serif" font-size="14">${escapeXml(rack.location || 'Gabinete de Red')}</text>

  <rect x="234" y="178" width="380" height="44" rx="8" fill="#F1F5F9" stroke="#CBD5E1" stroke-width="1.5"/>
  <text x="248" y="198" fill="#0F172A" font-family="ui-monospace, monospace" font-size="12" font-weight="bold">TAG NFC: ${escapeXml(rack.nfcTagId || rack.id)}</text>
  <text x="248" y="214" fill="#475569" font-family="ui-monospace, monospace" font-size="11">${escapeXml(deepUrl.slice(0, 52))}${deepUrl.length > 52 ? '…' : ''}</text>

  <text x="234" y="250" fill="#10B981" font-family="system-ui, sans-serif" font-size="13" font-weight="700">Escanea el QR o acerca tu celular al tag NFC para ver puertos y hacer Ping</text>
</svg>`;
  }

  function downloadCabinetLabelPng(rack, deepUrl) {
    const svg = buildCabinetLabelSvg(rack, deepUrl);
    const blob = new Blob([svg], { type: 'image/svg+xml;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const img = new Image();
    img.onload = () => {
      const canvas = document.createElement('canvas');
      canvas.width = 1280;
      canvas.height = 560;
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = '#FFFFFF';
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
      URL.revokeObjectURL(url);
      canvas.toBlob((pngBlob) => {
        if (!pngBlob) return;
        const a = document.createElement('a');
        a.href = URL.createObjectURL(pngBlob);
        a.download = `krais-etiqueta-${(rack.code || rack.id).toLowerCase()}.png`;
        a.click();
        setTimeout(() => URL.revokeObjectURL(a.href), 1500);
      }, 'image/png');
    };
    img.src = url;
  }

  global.KraisNfc = {
    hasWebNfc,
    hasQrBarcodeDetector,
    buildRackUrl,
    parseDeepLink,
    resolveUrlOrCodeToTarget,
    scanNfcOnce,
    writeNfcUrl,
    startQrCameraScan,
    buildCabinetLabelSvg,
    downloadCabinetLabelPng
  };
})(window);
