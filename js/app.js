/**
 * Krais Application Controller
 * Ties together Store, Interactive Rack Lens, Ping Engine, NFC/QR, and Mobile/Desktop UI.
 */
(function (global) {
  'use strict';

  const $ = (id) => document.getElementById(id);

  const STATUS_LABELS = {
    active: 'ACTIVO',
    down: 'CAÍDO',
    trunk: 'TRUNK',
    reserved: 'LIBRE'
  };

  const state = {
    workspace: null,
    activeFilter: 'all',
    selectedPortId: null,
    mode: 'field', // 'field' | 'editor'
    editorTool: 'select',
    pingRunning: false,
    pingContinuous: false,
    pingHistory: [],
    agentOnline: false,
    agentBaseUrl: null,
    pendingRackImage: null,
    editingRackId: null,
    stopQrScan: null,
    stopNfcScan: null,
    deferredInstallPrompt: null
  };

  let lens = null;

  function toast(msg, kind = 'info') {
    const box = $('toastContainer');
    const el = document.createElement('div');
    el.className = 'toast ' + (kind === 'ok' ? 'ok' : kind === 'err' ? 'err' : '');
    el.textContent = msg;
    box.appendChild(el);
    setTimeout(() => {
      el.style.opacity = '0';
      el.style.transition = 'opacity 200ms ease';
      setTimeout(() => el.remove(), 220);
    }, 2800);
  }

  function getActiveRack() {
    if (!state.workspace) return null;
    return state.workspace.racks.find((r) => r.id === state.workspace.activeRackId) || state.workspace.racks[0] || null;
  }

  function getSelectedPort() {
    const rack = getActiveRack();
    if (!rack || !state.selectedPortId) return null;
    return rack.ports.find((p) => p.id === state.selectedPortId) || null;
  }

  async function persist() {
    if (!state.workspace) return;
    state.workspace = await KraisStore.saveWorkspace(state.workspace);
  }

  function applyTheme(theme) {
    document.documentElement.setAttribute('data-theme', theme === 'daylight' ? 'daylight' : 'dark');
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) metaTheme.setAttribute('content', theme === 'daylight' ? '#FFFFFF' : '#0F172A');
  }

  function updateAgentBadge(online, baseUrl) {
    state.agentOnline = online;
    state.agentBaseUrl = baseUrl;
    const badge = $('agentStatusBadge');
    const txt = $('agentStatusText');
    if (online) {
      badge.classList.add('is-online');
      txt.textContent = 'Agente LAN';
      badge.title = 'Agente Krais LAN conectado en ' + baseUrl;
    } else {
      badge.classList.remove('is-online');
      txt.textContent = 'Web';
      badge.title = 'Sin Agente LAN (usando Sonda Web / Demo)';
    }
  }

  async function refreshAgentHealth() {
    const url = state.workspace && state.workspace.settings ? state.workspace.settings.agentUrl : '';
    const health = await KraisPing.checkAgentHealth(url);
    updateAgentBadge(health.available, health.baseUrl);
    updatePingEngineLabel();
  }

  function updatePingEngineLabel() {
    const el = $('pingEngineLabel');
    if (!el || !state.workspace) return;
    const mode = state.workspace.settings.pingMode || 'auto';
    if (state.agentOnline && (mode === 'auto' || mode === 'agent')) {
      el.textContent = 'Agente LAN conectado · ICMP + TCP real';
    } else if (mode === 'demo') {
      el.textContent = 'Modo Demo simulado';
    } else if (mode === 'browser') {
      el.textContent = 'Sonda HTTP/HTTPS desde navegador';
    } else {
      const rack = getActiveRack();
      const isDemo = rack && (rack.id === 'rack-mdf-core' || rack.id === 'rack-idf-bodega');
      el.textContent = isDemo
        ? 'Auto · Demo interactivo (sin Agente LAN)'
        : 'Auto · Sonda Web directa';
    }
  }

  function updateCountsAndFilters() {
    const rack = getActiveRack();
    const ports = rack ? rack.ports : [];
    const counts = { all: ports.length, active: 0, down: 0, trunk: 0, reserved: 0 };
    const matched = new Set();

    for (const p of ports) {
      if (counts[p.status] !== undefined) counts[p.status]++;
      if (state.activeFilter === 'all' || p.status === state.activeFilter) {
        matched.add(p.id);
      }
    }

    $('countAll').textContent = counts.all;
    $('countActive').textContent = counts.active;
    $('countDown').textContent = counts.down;
    $('countTrunk').textContent = counts.trunk;
    $('countReserved').textContent = counts.reserved;

    lens.setOptions({
      matchedPortIds: state.activeFilter === 'all' ? null : matched
    });
  }

  function renderRackHeader() {
    const rack = getActiveRack();
    if (!rack) return;
    $('activeRackCode').textContent = rack.code || rack.name;
    $('rackInfoName').textContent = rack.name;
    const activeCnt = rack.ports.filter((p) => p.status === 'active').length;
    const downCnt = rack.ports.filter((p) => p.status === 'down').length;
    $('rackInfoLocation').textContent = `${rack.location || 'Sin ubicación'} · ${activeCnt} activos${downCnt ? ' · ' + downCnt + ' caídos' : ''}`;
  }

  function loadActiveRackIntoView(focusPortId = null) {
    const rack = getActiveRack();
    if (!rack) return;
    state.selectedPortId = null;
    stopContinuousPing();
    renderRackHeader();
    lens.setRack(rack);
    updateCountsAndFilters();
    closeInspector();
    updatePingEngineLabel();

    if (focusPortId) {
      const targetPort = rack.ports.find((p) => p.id === focusPortId);
      if (targetPort) {
        setTimeout(() => selectPort(targetPort.id, true), 260);
      }
    }
  }

  function openInspector() {
    $('inspectorPanel').classList.add('is-open');
    $('inspectorEmpty').hidden = true;
  }

  function closeInspector() {
    stopContinuousPing();
    state.selectedPortId = null;
    lens.setOptions({ selectedPortId: null });
    $('inspectorPanel').classList.remove('is-open');
    $('inspectorContent').hidden = true;
    $('portEditorForm').hidden = true;
    $('inspectorEmpty').hidden = false;
    $('editorNudgeRow').hidden = true;
  }

  function selectPort(portId, shouldZoom = false) {
    const rack = getActiveRack();
    if (!rack) return;
    const port = rack.ports.find((p) => p.id === portId);
    if (!port) return;

    stopContinuousPing();
    state.selectedPortId = portId;
    state.pingHistory = [];
    $('pingResultsBox').hidden = true;
    $('tcpResults').hidden = true;

    lens.setOptions({ selectedPortId: portId });
    if (shouldZoom) lens.focusPort(port);

    if (state.mode === 'editor') {
      $('editorNudgeRow').hidden = false;
      $('btnEditorEditSelected').textContent = `✏️ Editar ${port.label}`;
      renderPortInspector(port);
      if (shouldZoom || window.innerWidth >= 960) {
        openInspector();
      } else {
        $('inspectorPanel').classList.remove('is-open');
      }
      return;
    }

    renderPortInspector(port);
    openInspector();
  }

  function renderPortInspector(port) {
    const rack = getActiveRack();
    $('portEditorForm').hidden = true;
    $('inspectorContent').hidden = false;

    $('detPortLabel').textContent = port.label || 'Puerto';
    $('detDeviceGroup').textContent = port.deviceGroup || rack.code;

    const stPill = $('detStatusPill');
    stPill.textContent = STATUS_LABELS[port.status] || port.status;
    stPill.className = 'status-pill is-' + (port.status || 'reserved');

    const vlanColor = KraisLens.getVlanColor(port.vlan);
    $('detVlanDot').style.background = vlanColor;
    $('detVlanText').textContent = port.vlan && port.vlan !== '0'
      ? `VLAN ${port.vlan}${port.vlanName ? ' · ' + port.vlanName : ''}`
      : 'Sin VLAN';

    $('detDevice').textContent = port.device || 'Sin equipo asignado';
    $('detOffice').textContent = port.office || 'Sin ubicación';
    $('detIp').textContent = port.ip || 'Sin IP';
    $('detCable').textContent = port.cable || '—';
    $('detPoeSpeed').textContent = [port.poe && port.poe !== 'No' ? port.poe : null, port.speed].filter(Boolean).join(' · ') || '—';
    $('detMac').textContent = port.mac || '—';

    if (port.notes) {
      $('detNotesCard').hidden = false;
      $('detNotes').textContent = port.notes;
    } else {
      $('detNotesCard').hidden = true;
    }

    const jumpBtn = $('btnJumpLinked');
    if (port.linkedPort && rack.ports.some((p) => p.id === port.linkedPort)) {
      const lp = rack.ports.find((p) => p.id === port.linkedPort);
      jumpBtn.hidden = false;
      jumpBtn.textContent = `🔀 Ir a ${lp.label}`;
    } else {
      jumpBtn.hidden = true;
    }

    $('pingTargetInput').value = port.ip || '';
    updatePingEngineLabel();
  }

  function stepPort(delta) {
    const rack = getActiveRack();
    if (!rack || !rack.ports.length) return;
    const idx = rack.ports.findIndex((p) => p.id === state.selectedPortId);
    const nextIdx = (idx + delta + rack.ports.length) % rack.ports.length;
    selectPort(rack.ports[nextIdx].id, true);
  }

  /* ---------- PING ENGINE ---------- */
  function stopContinuousPing() {
    state.pingContinuous = false;
    $('btnPingContinuous').classList.remove('is-on');
    $('btnPingContinuous').textContent = 'Continuo: OFF';
  }

  async function runPingBurst(isLoopPass = false) {
    const host = $('pingTargetInput').value.trim();
    if (!KraisPing.isValidHost(host)) {
      toast('Ingresa una IP o hostname válido para hacer ping', 'err');
      return;
    }
    if (state.pingRunning) return;

    state.pingRunning = true;
    $('btnRunPing').classList.add('is-running');
    $('btnRunPingText').textContent = 'Sondeando…';

    try {
      const rack = getActiveRack();
      const port = getSelectedPort();
      const count = isLoopPass ? 1 : (state.workspace.settings.defaultPingCount || 4);
      const res = await KraisPing.executePing({
        host,
        count,
        port,
        rack,
        settings: state.workspace.settings
      });

      if (!isLoopPass) state.pingHistory = [];
      for (const s of res.samples || []) {
        state.pingHistory.push(s);
        if (state.pingHistory.length > 30) state.pingHistory.shift();
      }
      renderPingResult(res, state.pingHistory);
    } catch (err) {
      $('pingResultsBox').hidden = false;
      const banner = $('pingStatusBanner');
      banner.className = 'ping-status-banner fail';
      banner.textContent = err.message || 'Error al ejecutar Ping';
      stopContinuousPing();
    } finally {
      state.pingRunning = false;
      $('btnRunPing').classList.remove('is-running');
      $('btnRunPingText').textContent = state.pingContinuous ? 'Detener' : 'Hacer Ping';
      if (state.pingContinuous) {
        setTimeout(() => {
          if (state.pingContinuous && getSelectedPort()) runPingBurst(true);
        }, 900);
      }
    }
  }

  function renderPingResult(res, history) {
    $('pingResultsBox').hidden = false;
    const banner = $('pingStatusBanner');
    const tag = res.simulated ? ' [SIMULACIÓN DEMO]' : res.mode === 'agent' ? ' [ICMP REAL]' : ' [SONDA WEB]';

    if (res.ok) {
      banner.className = 'ping-status-banner ok';
      banner.textContent = `ONLINE · ${res.host} respondió (${res.avgMs ?? '—'} ms prom)${tag}`;
    } else if (res.blockedMixedContent) {
      banner.className = 'ping-status-banner warn';
      banner.textContent = (res.note || 'Bloqueado por HTTPS Mixed Content.') + tag;
    } else {
      banner.className = 'ping-status-banner fail';
      banner.textContent = `SIN RESPUESTA · ${res.host} (${res.lossPct}% pérdida)${tag}`;
    }

    const rtts = history.filter((s) => s.ok && s.rttMs != null).map((s) => s.rttMs);
    const sent = history.length;
    const recv = rtts.length;
    const loss = sent ? Math.round(((sent - recv) / sent) * 100) : 0;
    const avg = recv ? Math.round((rtts.reduce((a, b) => a + b, 0) / recv) * 10) / 10 : null;
    const min = recv ? Math.min(...rtts) : null;
    const max = recv ? Math.max(...rtts) : null;

    $('pStatSent').textContent = sent;
    $('pStatRecv').textContent = recv;
    $('pStatLoss').textContent = loss + '%';
    $('pStatAvg').textContent = avg != null ? avg + ' ms' : '—';
    $('pStatMinMax').textContent = min != null ? `${min}/${max}` : '—';

    $('pingSparkWrap').innerHTML = KraisPing.renderSparklineSvg(history.map((s) => (s.ok ? s.rttMs : null)));

    const logLines = history.slice(-12).reverse().map((s, idx) => {
      const seqLabel = `seq=${sent - idx}`;
      if (s.ok) {
        return `${seqLabel} ${res.host}: ${s.status || 'OK'} ${s.ttl ? 'ttl=' + s.ttl + ' ' : ''}tiempo=${s.rttMs} ms`;
      }
      return `${seqLabel} ${res.host}: ${s.status || 'Timeout'}`;
    });
    if (res.note) logLines.push(`# ${res.note}`);
    $('pingLog').textContent = logLines.join('\n');
  }

  async function runTcpCheck() {
    const host = $('pingTargetInput').value.trim();
    if (!KraisPing.isValidHost(host)) {
      toast('Ingresa una IP o host válido', 'err');
      return;
    }
    if (!state.agentOnline || !state.agentBaseUrl) {
      toast('Test de puertos TCP requiere Agente Krais LAN conectado', 'err');
      openModal('modalSettings');
      return;
    }
    try {
      const res = await KraisPing.tcpCheckViaAgent(state.agentBaseUrl, host, [22, 80, 443, 3389, 8080]);
      $('pingResultsBox').hidden = false;
      const tcpBox = $('tcpResults');
      tcpBox.hidden = false;
      tcpBox.innerHTML = (res.ports || [])
        .map((p) => `<span class="tcp-badge ${p.open ? 'open' : 'closed'}">:${p.port} ${p.open ? 'ABIERTO (' + p.ms + 'ms)' : 'CERRADO'}</span>`)
        .join('');
    } catch (err) {
      toast('Error en sonda TCP: ' + err.message, 'err');
    }
  }

  /* ---------- PORT EDITOR & MATRIX GENERATOR ---------- */
  function openPortEditor(port) {
    const rack = getActiveRack();
    if (!rack || !port) return;
    $('inspectorContent').hidden = true;
    $('portEditorForm').hidden = false;
    $('editorFormTitle').textContent = `Editar ${port.label}`;

    $('edLabel').value = port.label || '';
    $('edGroup').value = port.deviceGroup || '';
    $('edStatus').value = port.status || 'active';
    $('edType').value = port.type || 'rj45';
    $('edVlan').value = port.vlan || '';
    $('edVlanName').value = port.vlanName || '';
    $('edIp').value = port.ip || '';
    $('edOffice').value = port.office || '';
    $('edDevice').value = port.device || '';
    $('edCable').value = port.cable || '';
    $('edPoe').value = port.poe || '';
    $('edSpeed').value = port.speed || '';
    $('edMac').value = port.mac || '';
    $('edNotes').value = port.notes || '';

    const linkSel = $('edLinkedPort');
    linkSel.innerHTML = '<option value="">Ninguno</option>' +
      rack.ports
        .filter((p) => p.id !== port.id)
        .map((p) => `<option value="${p.id}">${p.label} — ${p.deviceGroup || ''}</option>`)
        .join('');
    linkSel.value = port.linkedPort || '';
  }

  async function savePortFromEditor(e) {
    e.preventDefault();
    const port = getSelectedPort();
    if (!port) return;

    port.label = $('edLabel').value.trim() || port.label;
    port.deviceGroup = $('edGroup').value.trim();
    port.status = $('edStatus').value;
    port.type = $('edType').value;
    port.vlan = $('edVlan').value.trim() || '0';
    port.vlanName = $('edVlanName').value.trim();
    port.ip = $('edIp').value.trim();
    port.office = $('edOffice').value.trim();
    port.device = $('edDevice').value.trim();
    port.cable = $('edCable').value.trim();
    port.poe = $('edPoe').value.trim();
    port.speed = $('edSpeed').value.trim();
    port.mac = $('edMac').value.trim();
    port.linkedPort = $('edLinkedPort').value;
    port.notes = $('edNotes').value.trim();

    await persist();
    lens.renderPorts();
    updateCountsAndFilters();
    renderRackHeader();
    renderPortInspector(port);
    toast(`Puerto ${port.label} guardado`, 'ok');
  }

  async function deleteSelectedPort() {
    const rack = getActiveRack();
    const port = getSelectedPort();
    if (!rack || !port) return;
    if (!confirm(`¿Eliminar la zona del puerto "${port.label}"?`)) return;
    rack.ports = rack.ports.filter((p) => p.id !== port.id);
    await persist();
    closeInspector();
    lens.setRack(rack);
    updateCountsAndFilters();
    renderRackHeader();
    toast('Puerto eliminado', 'ok');
  }

  async function handlePlacePortAt(xPct, yPct) {
    const rack = getActiveRack();
    if (!rack) return;
    const nextNum = rack.ports.length + 1;
    const newPort = {
      id: 'p-' + Date.now() + '-' + Math.random().toString(36).slice(2, 6),
      label: 'P' + String(nextNum).padStart(2, '0'),
      deviceGroup: rack.code || 'Switch',
      type: 'rj45',
      status: 'active',
      vlan: '10',
      vlanName: 'Corporativa',
      ip: '',
      mac: '',
      device: '',
      office: '',
      cable: '',
      poe: 'No',
      speed: '1 Gbps',
      linkedPort: '',
      notes: '',
      x: Math.round(Math.max(0, xPct - 1.6) * 1000) / 1000,
      y: Math.round(Math.max(0, yPct - 2.2) * 1000) / 1000,
      w: 3.2,
      h: 4.4
    };
    rack.ports.push(newPort);
    await persist();
    lens.renderPorts();
    updateCountsAndFilters();
    renderRackHeader();
    setEditorTool('select');
    selectPort(newPort.id, false);
    openPortEditor(newPort);
    toast(`Zona ${newPort.label} agregada`, 'ok');
  }

  async function applyMatrixPorts() {
    const rack = getActiveRack();
    if (!rack) return;
    const slots = lens.computeMatrixSlots();
    const cfg = lens.matrixConfig;
    const created = slots.map((s, idx) => ({
      id: `mtx-${Date.now()}-${idx}`,
      label: s.label,
      deviceGroup: cfg.deviceGroup || 'Switch',
      type: 'rj45',
      status: 'reserved',
      vlan: cfg.vlan || '10',
      vlanName: cfg.vlan ? `VLAN ${cfg.vlan}` : 'Sin Asignar',
      ip: '',
      mac: '',
      device: 'Disponible / Por asignar',
      office: '',
      cable: '',
      poe: 'No',
      speed: '-',
      linkedPort: '',
      notes: '',
      x: s.x,
      y: s.y,
      w: s.w,
      h: s.h
    }));
    rack.ports.push(...created);
    await persist();
    setEditorTool('select');
    lens.renderPorts();
    updateCountsAndFilters();
    renderRackHeader();
    toast(`${created.length} puertos generados sobre la foto`, 'ok');
  }

  async function nudgeSelectedPort(dir) {
    const port = getSelectedPort();
    if (!port) return;
    const step = 0.25;
    if (dir === 'left') port.x = Math.max(0, port.x - step);
    if (dir === 'right') port.x = Math.min(100 - port.w, port.x + step);
    if (dir === 'up') port.y = Math.max(0, port.y - step);
    if (dir === 'down') port.y = Math.min(100 - port.h, port.y + step);
    if (dir === 'w-') port.w = Math.max(1.2, port.w - step);
    if (dir === 'w+') port.w = Math.min(100 - port.x, port.w + step);
    if (dir === 'h-') port.h = Math.max(1.5, port.h - step);
    if (dir === 'h+') port.h = Math.min(100 - port.y, port.h + step);
    lens.renderPorts();
    await persist();
  }

  function setMode(mode) {
    state.mode = mode;
    const isEd = mode === 'editor';
    $('btnToggleMode').classList.toggle('is-editor', isEd);
    $('modeToggleLabel').textContent = isEd ? 'Editor ON' : 'Terreno';
    $('editorBar').hidden = !isEd;
    $('editorNudgeRow').hidden = !(isEd && state.selectedPortId);
    if (!isEd) {
      setEditorTool('select');
    }
    lens.setOptions({ mode, editorTool: state.editorTool });
  }

  function setEditorTool(tool) {
    state.editorTool = tool;
    document.querySelectorAll('.editor-tool-btn[data-tool]').forEach((b) => {
      b.classList.toggle('is-active', b.dataset.tool === tool);
    });
    $('matrixPanel').hidden = tool !== 'matrix';
    lens.setOptions({ editorTool: tool });
  }

  /* ---------- MODALS ---------- */
  function openModal(id) {
    $(id).hidden = false;
  }

  function closeModal(id) {
    $(id).hidden = true;
    if (id === 'modalNfc') {
      stopAllScanners();
    }
  }

  function stopAllScanners() {
    if (state.stopQrScan) { state.stopQrScan(); state.stopQrScan = null; }
    if (state.stopNfcScan) { state.stopNfcScan(); state.stopNfcScan = null; }
    $('qrVideoWrap').hidden = true;
  }

  function renderRackListModal() {
    const list = $('rackList');
    const activeId = state.workspace.activeRackId;
    list.innerHTML = state.workspace.racks.map((r) => `
      <div class="rack-item-card ${r.id === activeId ? 'is-current' : ''}">
        <img src="${r.image}" alt="${r.code}" class="rack-thumb">
        <div class="rack-item-meta">
          <strong>${r.code} · ${r.name}</strong>
          <small>${r.location || 'Sin ubicación'} · ${r.ports.length} puertos</small>
        </div>
        <div class="rack-item-actions">
          <button type="button" class="btn-primary-sm" data-open-rack="${r.id}">Abrir</button>
          <button type="button" class="btn-ghost-sm" data-edit-rack="${r.id}">Editar</button>
          <button type="button" class="btn-ghost-sm" data-del-rack="${r.id}">🗑️</button>
        </div>
      </div>
    `).join('');
  }

  function startEditRack(rackId) {
    const r = state.workspace.racks.find((x) => x.id === rackId);
    if (!r) return;
    state.editingRackId = r.id;
    state.pendingRackImage = r.image;
    $('rackFormHeading').textContent = `✏️ Editando ${r.code}`;
    $('rkName').value = r.name || '';
    $('rkCode').value = r.code || '';
    $('rkLocation').value = r.location || '';
    $('rkNfcId').value = r.nfcTagId || '';
    $('rkDesc').value = r.description || '';
    $('rkPhotoStatus').textContent = 'Foto actual lista (puedes reemplazarla si deseas)';
    $('btnCancelRackEdit').hidden = false;
    $('btnSaveRack').textContent = 'Guardar Cambios del Rack';
  }

  function resetRackForm() {
    state.editingRackId = null;
    state.pendingRackImage = null;
    $('newRackForm').reset();
    $('rackFormHeading').textContent = '➕ Agregar Nuevo Rack o Switch desde Foto';
    $('rkPhotoStatus').textContent = 'Sin foto cargada aún';
    $('btnCancelRackEdit').hidden = true;
    $('btnSaveRack').textContent = 'Crear Rack y Mapear Puertos';
  }

  async function handleRackPhotoFile(file) {
    if (!file) return;
    $('rkPhotoStatus').textContent = 'Optimizando imagen para móvil…';
    try {
      const dataUrl = await KraisStore.compressImageFile(file, 2000, 0.86);
      state.pendingRackImage = dataUrl;
      $('rkPhotoStatus').textContent = '✅ Foto lista (' + Math.round(dataUrl.length / 1024) + ' KB)';
    } catch (err) {
      $('rkPhotoStatus').textContent = '❌ ' + err.message;
    }
  }

  async function submitRackForm(e) {
    e.preventDefault();
    const name = $('rkName').value.trim();
    const code = $('rkCode').value.trim();
    if (!name || !code) return;

    if (state.editingRackId) {
      const r = state.workspace.racks.find((x) => x.id === state.editingRackId);
      if (r) {
        r.name = name;
        r.code = code;
        r.location = $('rkLocation').value.trim();
        r.nfcTagId = $('rkNfcId').value.trim();
        r.description = $('rkDesc').value.trim();
        if (state.pendingRackImage) r.image = state.pendingRackImage;
        state.workspace.activeRackId = r.id;
      }
      await persist();
      resetRackForm();
      closeModal('modalRacks');
      loadActiveRackIntoView();
      toast('Rack actualizado', 'ok');
      return;
    }

    if (!state.pendingRackImage) {
      toast('Toma una foto o selecciona una imagen del rack primero', 'err');
      return;
    }

    const newRack = {
      id: 'rack-' + code.toLowerCase().replace(/[^a-z0-9]+/g, '-') + '-' + Date.now().toString(36).slice(-4),
      name,
      code,
      location: $('rkLocation').value.trim() || 'Sin ubicación',
      description: $('rkDesc').value.trim(),
      nfcTagId: $('rkNfcId').value.trim() || 'KRAIS-' + code.toUpperCase(),
      image: state.pendingRackImage,
      ports: []
    };

    state.workspace.racks.push(newRack);
    state.workspace.activeRackId = newRack.id;
    await persist();
    resetRackForm();
    closeModal('modalRacks');
    loadActiveRackIntoView();
    setMode('editor');
    setEditorTool('matrix');
    toast('Rack creado. Usa "Tira Rápida" o "Tocar para Boca" para marcar puertos.', 'ok');
  }

  function openNfcModal(portId = null) {
    const rack = getActiveRack();
    if (!rack) return;
    const url = KraisNfc.buildRackUrl(rack.id, portId);
    $('nfcLabelRackCode').textContent = portId ? `${rack.code} · Puerto` : `${rack.code} · ${rack.name}`;
    $('nfcLabelUrlText').textContent = url;
    try {
      $('qrPreviewContainer').innerHTML = KraisQR.toSvg(url, { size: 176, quiet: 2 });
    } catch (err) {
      $('qrPreviewContainer').textContent = err.message;
    }
    $('nfcCompatHint').textContent = KraisNfc.hasWebNfc()
      ? 'Web NFC disponible en este dispositivo: puedes leer y grabar etiquetas NTAG213/215 directo desde Krais.'
      : 'En iPhone (iOS) o escritorio, copia el Link Directo y grábalo en tu tag NFC con "NFC Tools"; al acercar el iPhone al gabinete abrirá este rack automáticamente.';
    $('scanStatusMsg').textContent = '';
    openModal('modalNfc');
  }

  function renderGlobalSearch(query) {
    const q = String(query || '').trim().toLowerCase();
    const list = $('globalSearchResults');
    const hits = [];

    for (const r of state.workspace.racks) {
      for (const p of r.ports) {
        const hay = `${r.code} ${r.name} ${p.label} ${p.deviceGroup} ${p.ip} ${p.vlan} ${p.vlanName} ${p.device} ${p.office} ${p.cable} ${p.notes}`.toLowerCase();
        if (!q || hay.includes(q)) {
          hits.push({ rack: r, port: p });
        }
        if (hits.length >= 45) break;
      }
      if (hits.length >= 45) break;
    }

    if (hits.length === 0) {
      list.innerHTML = '<p class="helper-note">No se encontraron puertos que coincidan con la búsqueda.</p>';
      return;
    }

    list.innerHTML = hits.map(({ rack, port }) => `
      <button type="button" class="search-hit" data-hit-rack="${rack.id}" data-hit-port="${port.id}">
        <div>
          <strong>${port.label} · ${port.device || 'Sin equipo'}</strong>
          <small>${rack.code} · ${port.office || 'Sin oficina'} · ${port.ip || 'Sin IP'} · VLAN ${port.vlan || '0'}</small>
        </div>
        <span class="status-pill is-${port.status}">${STATUS_LABELS[port.status] || port.status}</span>
      </button>
    `).join('');
  }

  function populateSettingsModal() {
    const s = state.workspace.settings;
    $('setPingMode').value = s.pingMode || 'auto';
    $('setAgentUrl').value = s.agentUrl || '';
  }

  function bindUiEvents() {
    // Filter Chips
    $('filterChips').addEventListener('click', (e) => {
      const btn = e.target.closest('[data-filter]');
      if (!btn) return;
      state.activeFilter = btn.dataset.filter;
      document.querySelectorAll('.filter-chip').forEach((c) => c.classList.toggle('is-active', c === btn));
      updateCountsAndFilters();
    });

    $('btnColorBy').addEventListener('click', async () => {
      const next = state.workspace.settings.colorBy === 'status' ? 'vlan' : 'status';
      state.workspace.settings.colorBy = next;
      $('colorByLabel').textContent = next === 'vlan' ? 'VLAN' : 'Estado';
      lens.setOptions({ colorBy: next });
      await persist();
    });

    $('btnToggleLabels').addEventListener('click', async () => {
      const next = !state.workspace.settings.showPortLabels;
      state.workspace.settings.showPortLabels = next;
      $('btnToggleLabels').classList.toggle('is-on', next);
      lens.setOptions({ showLabels: next });
      await persist();
    });

    // Zoom
    $('btnZoomIn').addEventListener('click', () => lens.zoomByStep(1.25));
    $('btnZoomOut').addEventListener('click', () => lens.zoomByStep(1 / 1.25));
    $('btnZoomFit').addEventListener('click', () => lens.fitToScreen(true));

    // Mode & Editor Tools
    $('btnToggleMode').addEventListener('click', () => setMode(state.mode === 'field' ? 'editor' : 'field'));
    $('btnEditorEditSelected').addEventListener('click', () => {
      const p = getSelectedPort();
      if (p) {
        renderPortInspector(p);
        openPortEditor(p);
        openInspector();
      }
    });
    document.querySelectorAll('.editor-tool-btn[data-tool]').forEach((btn) => {
      btn.addEventListener('click', () => setEditorTool(btn.dataset.tool));
    });
    document.querySelectorAll('[data-nudge]').forEach((btn) => {
      btn.addEventListener('click', () => nudgeSelectedPort(btn.dataset.nudge));
    });

    // Matrix inputs live preview
    const syncMatrixCfg = () => {
      lens.matrixConfig = {
        count: Number($('mtxCount').value) || 24,
        layout: $('mtxLayout').value,
        blocks: Number($('mtxBlocks').value) || 1,
        prefix: $('mtxPrefix').value,
        startNum: Number($('mtxStart').value) || 1,
        deviceGroup: $('mtxGroup').value,
        vlan: $('mtxVlan').value
      };
      lens.renderMatrixOverlay();
    };
    ['mtxCount', 'mtxLayout', 'mtxBlocks', 'mtxPrefix', 'mtxStart', 'mtxGroup', 'mtxVlan'].forEach((id) => {
      $(id).addEventListener('input', syncMatrixCfg);
      $(id).addEventListener('change', syncMatrixCfg);
    });
    $('btnApplyMatrix').addEventListener('click', applyMatrixPorts);

    // Inspector actions
    $('btnCloseInspector').addEventListener('click', closeInspector);
    $('sheetHandleBar').addEventListener('click', closeInspector);
    $('btnPrevPort').addEventListener('click', () => stepPort(-1));
    $('btnNextPort').addEventListener('click', () => stepPort(1));
    $('btnEditPort').addEventListener('click', () => openPortEditor(getSelectedPort()));
    $('btnCancelPortEdit').addEventListener('click', () => renderPortInspector(getSelectedPort()));
    $('portEditorForm').addEventListener('submit', savePortFromEditor);
    $('btnDeletePort').addEventListener('click', deleteSelectedPort);

    $('btnCopyIp').addEventListener('click', async () => {
      const p = getSelectedPort();
      if (!p || !p.ip) { toast('Este puerto no tiene IP asignada', 'err'); return; }
      await navigator.clipboard.writeText(p.ip).catch(() => {});
      toast(`IP ${p.ip} copiada`, 'ok');
    });

    $('btnSharePortLink').addEventListener('click', () => {
      const p = getSelectedPort();
      openNfcModal(p ? p.id : null);
    });

    $('btnJumpLinked').addEventListener('click', () => {
      const p = getSelectedPort();
      if (p && p.linkedPort) selectPort(p.linkedPort, true);
    });

    // Ping controls
    $('btnRunPing').addEventListener('click', () => {
      if (state.pingContinuous) {
        stopContinuousPing();
        return;
      }
      runPingBurst(false);
    });

    $('btnPingContinuous').addEventListener('click', () => {
      state.pingContinuous = !state.pingContinuous;
      $('btnPingContinuous').classList.toggle('is-on', state.pingContinuous);
      $('btnPingContinuous').textContent = state.pingContinuous ? 'Continuo: ON' : 'Continuo: OFF';
      if (state.pingContinuous) runPingBurst(true);
    });

    $('btnRunTcp').addEventListener('click', runTcpCheck);
    $('btnCopyCliPing').addEventListener('click', async () => {
      const host = $('pingTargetInput').value.trim();
      if (!host) return;
      await navigator.clipboard.writeText(`ping ${host}`).catch(() => {});
      toast(`Comando "ping ${host}" copiado`, 'ok');
    });

    // Topbar & Empty state actions
    $('btnOpenRacks').addEventListener('click', () => { renderRackListModal(); openModal('modalRacks'); });
    $('btnEmptyAddRack').addEventListener('click', () => { renderRackListModal(); openModal('modalRacks'); });
    $('btnOpenNfc').addEventListener('click', () => openNfcModal(null));
    $('btnEmptyScanNfc').addEventListener('click', () => {
      openNfcModal(null);
      document.querySelector('[data-nfc-tab="scan"]').click();
    });

    $('btnGlobalSearch').addEventListener('click', () => {
      openModal('modalSearch');
      renderGlobalSearch('');
      setTimeout(() => $('globalSearchInput').focus(), 60);
    });
    $('globalSearchInput').addEventListener('input', (e) => renderGlobalSearch(e.target.value));
    $('globalSearchResults').addEventListener('click', (e) => {
      const hit = e.target.closest('[data-hit-rack]');
      if (!hit) return;
      closeModal('modalSearch');
      const rId = hit.dataset.hitRack;
      const pId = hit.dataset.hitPort;
      if (state.workspace.activeRackId !== rId) {
        state.workspace.activeRackId = rId;
        persist();
        loadActiveRackIntoView(pId);
      } else {
        selectPort(pId, true);
      }
    });

    // Rack Modal
    $('rackList').addEventListener('click', async (e) => {
      const openBtn = e.target.closest('[data-open-rack]');
      const editBtn = e.target.closest('[data-edit-rack]');
      const delBtn = e.target.closest('[data-del-rack]');
      if (openBtn) {
        state.workspace.activeRackId = openBtn.dataset.openRack;
        await persist();
        closeModal('modalRacks');
        loadActiveRackIntoView();
      } else if (editBtn) {
        startEditRack(editBtn.dataset.editRack);
      } else if (delBtn) {
        if (state.workspace.racks.length <= 1) {
          toast('Debe quedar al menos un rack en el espacio de trabajo', 'err');
          return;
        }
        const id = delBtn.dataset.delRack;
        if (!confirm('¿Eliminar este rack y todos sus puertos?')) return;
        state.workspace.racks = state.workspace.racks.filter((r) => r.id !== id);
        if (state.workspace.activeRackId === id) {
          state.workspace.activeRackId = state.workspace.racks[0].id;
        }
        await persist();
        renderRackListModal();
        loadActiveRackIntoView();
        toast('Rack eliminado', 'ok');
      }
    });

    $('rkCameraInput').addEventListener('change', (e) => handleRackPhotoFile(e.target.files[0]));
    $('rkFileInput').addEventListener('change', (e) => handleRackPhotoFile(e.target.files[0]));
    $('btnCancelRackEdit').addEventListener('click', resetRackForm);
    $('newRackForm').addEventListener('submit', submitRackForm);

    // NFC / QR Modal tabs & actions
    document.querySelectorAll('[data-nfc-tab]').forEach((tab) => {
      tab.addEventListener('click', () => {
        const target = tab.dataset.nfcTab;
        document.querySelectorAll('[data-nfc-tab]').forEach((t) => t.classList.toggle('is-active', t === tab));
        $('nfcTabLabel').hidden = target !== 'label';
        $('nfcTabScan').hidden = target !== 'scan';
        if (target === 'label') stopAllScanners();
      });
    });

    $('btnCopyDeepLink').addEventListener('click', async () => {
      const url = $('nfcLabelUrlText').textContent;
      await navigator.clipboard.writeText(url).catch(() => {});
      toast('Enlace NFC/QR copiado al portapapeles', 'ok');
    });

    $('btnDownloadLabelPng').addEventListener('click', () => {
      const rack = getActiveRack();
      const url = $('nfcLabelUrlText').textContent;
      if (rack) KraisNfc.downloadCabinetLabelPng(rack, url);
    });

    $('btnWriteNfcTag').addEventListener('click', async () => {
      const url = $('nfcLabelUrlText').textContent;
      try {
        toast('Acerca la etiqueta NFC al teléfono para grabarla…');
        await KraisNfc.writeNfcUrl(url);
        toast('✅ Etiqueta NFC grabada correctamente', 'ok');
      } catch (err) {
        toast(err.message, 'err');
      }
    });

    $('btnStartNfcScan').addEventListener('click', async () => {
      stopAllScanners();
      try {
        state.stopNfcScan = await KraisNfc.scanNfcOnce({
          racks: state.workspace.racks,
          onStatus: (msg) => { $('scanStatusMsg').textContent = msg; },
          onMatch: (target) => {
            closeModal('modalNfc');
            navigateToDeepTarget(target);
            toast('Etiqueta NFC detectada', 'ok');
          },
          onError: (err) => { $('scanStatusMsg').textContent = err.message; }
        });
      } catch (err) {
        $('scanStatusMsg').textContent = err.message;
      }
    });

    $('btnStartQrScan').addEventListener('click', async () => {
      stopAllScanners();
      $('qrVideoWrap').hidden = false;
      $('scanStatusMsg').textContent = 'Apunta la cámara al código QR del gabinete…';
      try {
        state.stopQrScan = await KraisNfc.startQrCameraScan(
          $('qrVideo'),
          state.workspace.racks,
          (target) => {
            closeModal('modalNfc');
            navigateToDeepTarget(target);
            toast('QR leído correctamente', 'ok');
          },
          (err) => { $('scanStatusMsg').textContent = err.message; }
        );
      } catch (err) {
        $('qrVideoWrap').hidden = true;
        $('scanStatusMsg').textContent = err.message;
      }
    });

    $('btnStopQrScan').addEventListener('click', stopAllScanners);
    $('btnGoManualNfc').addEventListener('click', () => {
      const raw = $('manualNfcInput').value.trim();
      const target = KraisNfc.resolveUrlOrCodeToTarget(raw, state.workspace.racks);
      if (!target) {
        toast('No coincide con ningún rack o etiqueta registrada', 'err');
        return;
      }
      closeModal('modalNfc');
      navigateToDeepTarget(target);
    });

    // Settings Modal
    $('btnOpenSettings').addEventListener('click', () => { populateSettingsModal(); openModal('modalSettings'); });
    $('setPingMode').addEventListener('change', async (e) => {
      state.workspace.settings.pingMode = e.target.value;
      await persist();
      updatePingEngineLabel();
    });
    $('setAgentUrl').addEventListener('change', async (e) => {
      state.workspace.settings.agentUrl = e.target.value.trim();
      await persist();
      await refreshAgentHealth();
    });
    $('btnTestAgent').addEventListener('click', async () => {
      state.workspace.settings.agentUrl = $('setAgentUrl').value.trim();
      await persist();
      await refreshAgentHealth();
      toast(state.agentOnline ? '✅ Agente LAN conectado (' + state.agentBaseUrl + ')' : '❌ No se detectó Agente LAN en esa URL', state.agentOnline ? 'ok' : 'err');
    });

    $('btnSyncPull').addEventListener('click', async () => {
      const base = state.agentBaseUrl || $('setAgentUrl').value.trim();
      try {
        const data = await KraisStore.syncWithAgent(base, 'pull');
        if (data && Array.isArray(data.racks) && data.racks.length > 0) {
          state.workspace.racks = KraisStore.validateImportedData(data);
          state.workspace.activeRackId = state.workspace.racks[0].id;
          await persist();
          loadActiveRackIntoView();
          closeModal('modalSettings');
          toast('Racks cargados desde el Agente LAN', 'ok');
        } else {
          toast('El Agente LAN aún no tiene un workspace guardado', 'err');
        }
      } catch (err) {
        toast(err.message, 'err');
      }
    });

    $('btnSyncPush').addEventListener('click', async () => {
      const base = state.agentBaseUrl || $('setAgentUrl').value.trim();
      try {
        await KraisStore.syncWithAgent(base, 'push', state.workspace);
        toast('✅ Workspace respaldado en el Agente LAN', 'ok');
      } catch (err) {
        toast(err.message, 'err');
      }
    });

    $('btnThemeDark').addEventListener('click', async () => {
      state.workspace.settings.theme = 'dark';
      applyTheme('dark');
      await persist();
    });
    $('btnThemeDay').addEventListener('click', async () => {
      state.workspace.settings.theme = 'daylight';
      applyTheme('daylight');
      await persist();
    });

    $('btnExportAll').addEventListener('click', () => {
      const blob = KraisStore.exportJsonBlob(state.workspace);
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = `krais-workspace-${new Date().toISOString().slice(0, 10)}.json`;
      a.click();
      setTimeout(() => URL.revokeObjectURL(a.href), 1500);
      toast('Workspace exportado en JSON', 'ok');
    });

    $('importJsonInput').addEventListener('change', async (e) => {
      const file = e.target.files[0];
      if (!file) return;
      try {
        const txt = await file.text();
        const parsed = JSON.parse(txt);
        const importedRacks = KraisStore.validateImportedData(parsed);
        state.workspace.racks = importedRacks;
        state.workspace.activeRackId = importedRacks[0].id;
        await persist();
        loadActiveRackIntoView();
        closeModal('modalSettings');
        toast(`Importados ${importedRacks.length} rack(s)`, 'ok');
      } catch (err) {
        toast('Error al importar JSON: ' + err.message, 'err');
      }
      e.target.value = '';
    });

    $('btnResetDemo').addEventListener('click', async () => {
      if (!confirm('¿Restaurar los 2 racks demo originales? Se perderán cambios no exportados.')) return;
      state.workspace = await KraisStore.resetToDemo();
      loadActiveRackIntoView();
      closeModal('modalSettings');
      toast('Racks demo restaurados', 'ok');
    });

    // Modal close buttons & backdrop click
    document.querySelectorAll('[data-close-modal]').forEach((btn) => {
      btn.addEventListener('click', () => closeModal(btn.dataset.closeModal));
    });
    document.querySelectorAll('.modal-backdrop').forEach((bg) => {
      bg.addEventListener('click', (e) => {
        if (e.target === bg) closeModal(bg.id);
      });
    });

    // PWA install prompt
    window.addEventListener('beforeinstallprompt', (e) => {
      e.preventDefault();
      state.deferredInstallPrompt = e;
      $('btnInstallPrompt').hidden = false;
    });
    $('btnInstallPrompt').addEventListener('click', async () => {
      if (!state.deferredInstallPrompt) return;
      state.deferredInstallPrompt.prompt();
      await state.deferredInstallPrompt.userChoice;
      state.deferredInstallPrompt = null;
      $('btnInstallPrompt').hidden = true;
    });
  }

  function navigateToDeepTarget(target) {
    if (!target || !state.workspace) return;
    let rack = null;
    if (target.rack) {
      rack = state.workspace.racks.find((r) => r.id === target.rack || r.code === target.rack);
    }
    if (!rack && target.nfc) {
      rack = state.workspace.racks.find((r) => (r.nfcTagId || '').toLowerCase() === target.nfc.toLowerCase());
    }
    if (!rack) return;
    state.workspace.activeRackId = rack.id;
    persist();
    loadActiveRackIntoView(target.port || null);
  }

  async function init() {
    if ('serviceWorker' in navigator && (location.protocol === 'https:' || location.protocol === 'http:')) {
      navigator.serviceWorker.register('./sw.js').catch(() => {});
    }

    state.workspace = await KraisStore.loadWorkspace();
    applyTheme(state.workspace.settings.theme);
    $('colorByLabel').textContent = state.workspace.settings.colorBy === 'vlan' ? 'VLAN' : 'Estado';
    $('btnToggleLabels').classList.toggle('is-on', state.workspace.settings.showPortLabels !== false);

    lens = new KraisLens.RackLens({
      viewport: $('lensViewport'),
      stage: $('lensStage'),
      img: $('rackImage'),
      overlay: $('portOverlay'),
      matrixLayer: $('matrixLayer'),
      onSelectPort: (portId) => selectPort(portId, state.mode === 'field'),
      onPlacePortAt: handlePlacePortAt,
      onUpdatePortRect: async () => { await persist(); },
      onZoomChange: (s) => { $('zoomReadout').textContent = Math.round(s * 100) + '%'; }
    });

    lens.setOptions({
      colorBy: state.workspace.settings.colorBy || 'status',
      showLabels: state.workspace.settings.showPortLabels !== false
    });

    bindUiEvents();

    // Check URL deep link (?rack=...&port=... or ?nfc=...)
    const dl = KraisNfc.parseDeepLink();
    if (dl.rack || dl.nfc) {
      navigateToDeepTarget(dl);
    } else {
      loadActiveRackIntoView();
    }

    refreshAgentHealth();
  }

  document.addEventListener('DOMContentLoaded', () => {
    init().catch((err) => {
      console.error('[Krais init error]', err);
      toast('Error al iniciar Krais: ' + (err && err.message ? err.message : err), 'err');
    });
  });
})(window);
