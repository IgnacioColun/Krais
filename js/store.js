/**
 * Krais Persistence & Workspace Store
 * IndexedDB primary storage (supports high-res rack images) + localStorage fallback
 * + LAN Agent Sync + JSON import/export + mobile camera image compression.
 */
(function (global) {
  'use strict';

  const DB_NAME = 'krais_rack_lens_db';
  const DB_VERSION = 1;
  const STORE_STATE = 'workspace';
  const STATE_KEY = 'krais_main_v1';
  const LS_BACKUP_KEY = 'krais_workspace_fallback_v1';

  const DEFAULT_SETTINGS = {
    pingMode: 'auto', // 'auto' | 'agent' | 'browser' | 'demo'
    agentUrl: '',
    defaultPingCount: 4,
    theme: 'dark', // 'dark' | 'daylight'
    colorBy: 'status', // 'status' | 'vlan'
    showPortLabels: true,
    allowDemoPingOnDemoRacks: true
  };

  function withTimeout(promise, ms, label) {
    return Promise.race([
      promise,
      new Promise((_, reject) => setTimeout(() => reject(new Error(label || 'Timeout')), ms))
    ]);
  }

  function openDB() {
    return withTimeout(
      new Promise((resolve, reject) => {
        if (!('indexedDB' in global)) {
          reject(new Error('IndexedDB unavailable'));
          return;
        }
        try {
          const req = indexedDB.open(DB_NAME, DB_VERSION);
          req.onupgradeneeded = () => {
            const db = req.result;
            if (!db.objectStoreNames.contains(STORE_STATE)) {
              db.createObjectStore(STORE_STATE);
            }
          };
          req.onsuccess = () => resolve(req.result);
          req.onerror = () => reject(req.error || new Error('IndexedDB open error'));
          req.onblocked = () => reject(new Error('IndexedDB blocked'));
        } catch (err) {
          reject(err);
        }
      }),
      900,
      'IndexedDB timeout'
    );
  }

  async function idbGet(key) {
    const db = await openDB();
    return withTimeout(
      new Promise((resolve, reject) => {
        const tx = db.transaction(STORE_STATE, 'readonly');
        const store = tx.objectStore(STORE_STATE);
        const req = store.get(key);
        req.onsuccess = () => resolve(req.result || null);
        req.onerror = () => reject(req.error);
      }),
      900,
      'IndexedDB read timeout'
    );
  }

  async function idbSet(key, value) {
    const db = await openDB();
    return withTimeout(
      new Promise((resolve, reject) => {
        const tx = db.transaction(STORE_STATE, 'readwrite');
        const store = tx.objectStore(STORE_STATE);
        const req = store.put(value, key);
        req.onsuccess = () => resolve(true);
        req.onerror = () => reject(req.error);
      }),
      1200,
      'IndexedDB write timeout'
    );
  }

  async function loadDemoDataset() {
    try {
      const resp = await fetch('./data/demo-racks.json', { cache: 'no-cache' });
      if (resp.ok) {
        const data = await resp.json();
        if (data && Array.isArray(data.racks) && data.racks.length > 0) {
          return data;
        }
      }
    } catch (_) {
      // Fallback for file:// origin or offline boot
    }
    if (global.KRAIS_DEMO_SEED && Array.isArray(global.KRAIS_DEMO_SEED.racks)) {
      return JSON.parse(JSON.stringify(global.KRAIS_DEMO_SEED));
    }
    return { version: '1.0.0', app: 'Krais', racks: [] };
  }

  function normalizeState(raw) {
    const settings = Object.assign({}, DEFAULT_SETTINGS, (raw && raw.settings) || {});
    const racks = Array.isArray(raw && raw.racks) ? raw.racks : [];
    const activeRackId =
      raw && raw.activeRackId && racks.some((r) => r.id === raw.activeRackId)
        ? raw.activeRackId
        : racks[0]
          ? racks[0].id
          : null;
    return {
      version: '1.0.0',
      app: 'Krais',
      updatedAt: (raw && raw.updatedAt) || new Date().toISOString(),
      settings,
      activeRackId,
      racks
    };
  }

  async function loadWorkspace() {
    let saved = null;
    try {
      saved = await idbGet(STATE_KEY);
    } catch (_) {
      try {
        const str = global.localStorage.getItem(LS_BACKUP_KEY);
        if (str) saved = JSON.parse(str);
      } catch (__) {}
    }

    if (saved && Array.isArray(saved.racks) && saved.racks.length > 0) {
      return normalizeState(saved);
    }

    const demo = await loadDemoDataset();
    const initial = normalizeState({
      racks: demo.racks || [],
      settings: DEFAULT_SETTINGS
    });
    await saveWorkspace(initial);
    return initial;
  }

  async function saveWorkspace(state) {
    const clean = normalizeState(state);
    clean.updatedAt = new Date().toISOString();
    try {
      await idbSet(STATE_KEY, clean);
    } catch (_) {
      try {
        global.localStorage.setItem(LS_BACKUP_KEY, JSON.stringify(clean));
      } catch (__) {}
    }
    return clean;
  }

  async function resetToDemo() {
    const demo = await loadDemoDataset();
    const current = await loadWorkspace();
    const next = normalizeState({
      racks: demo.racks || [],
      settings: current.settings
    });
    return saveWorkspace(next);
  }

  function compressImageFile(file, maxDim = 2000, quality = 0.86) {
    return new Promise((resolve, reject) => {
      if (!file) {
        reject(new Error('No se seleccionó imagen'));
        return;
      }
      const reader = new FileReader();
      reader.onerror = () => reject(new Error('No se pudo leer el archivo'));
      reader.onload = () => {
        const dataUrl = reader.result;
        // Keep SVGs directly without rasterizing
        if (file.type === 'image/svg+xml' || String(dataUrl).startsWith('data:image/svg+xml')) {
          resolve(dataUrl);
          return;
        }
        const img = new Image();
        img.onerror = () => reject(new Error('Formato de imagen no compatible'));
        img.onload = () => {
          let w = img.naturalWidth || img.width;
          let h = img.naturalHeight || img.height;
          if (w > maxDim || h > maxDim) {
            const ratio = Math.min(maxDim / w, maxDim / h);
            w = Math.round(w * ratio);
            h = Math.round(h * ratio);
          }
          const canvas = document.createElement('canvas');
          canvas.width = w;
          canvas.height = h;
          const ctx = canvas.getContext('2d');
          ctx.drawImage(img, 0, 0, w, h);
          try {
            const webp = canvas.toDataURL('image/webp', quality);
            if (webp.startsWith('data:image/webp')) {
              resolve(webp);
              return;
            }
          } catch (_) {}
          resolve(canvas.toDataURL('image/jpeg', quality));
        };
        img.src = dataUrl;
      };
      reader.readAsDataURL(file);
    });
  }

  function exportJsonBlob(state, rackId = null) {
    const payload = rackId
      ? {
          version: '1.0.0',
          app: 'Krais',
          exportedAt: new Date().toISOString(),
          racks: state.racks.filter((r) => r.id === rackId)
        }
      : {
          version: '1.0.0',
          app: 'Krais',
          exportedAt: new Date().toISOString(),
          racks: state.racks
        };
    return new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
  }

  function validateImportedData(parsed) {
    if (!parsed || typeof parsed !== 'object') {
      throw new Error('Archivo JSON inválido');
    }
    const racks = Array.isArray(parsed.racks)
      ? parsed.racks
      : parsed.id && Array.isArray(parsed.ports)
        ? [parsed]
        : null;
    if (!racks || racks.length === 0) {
      throw new Error('El JSON no contiene racks válidos');
    }
    return racks.map((r, idx) => ({
      id: String(r.id || 'rack-' + Date.now() + '-' + idx),
      name: String(r.name || 'Rack Importado ' + (idx + 1)),
      code: String(r.code || 'RACK-' + (idx + 1)),
      location: String(r.location || 'Sin ubicación'),
      description: String(r.description || ''),
      nfcTagId: String(r.nfcTagId || ''),
      image: String(r.image || 'assets/demo/rack-mdf-core.svg'),
      ports: Array.isArray(r.ports) ? r.ports : []
    }));
  }

  async function syncWithAgent(agentBaseUrl, mode = 'pull', state = null) {
    const base = String(agentBaseUrl || '').replace(/\/+$/, '');
    if (!base) throw new Error('URL del Agente LAN no configurada');
    const url = base + '/api/workspace';
    if (mode === 'push') {
      const resp = await fetch(url, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ racks: state.racks, updatedAt: new Date().toISOString() })
      });
      if (!resp.ok) throw new Error('Error HTTP ' + resp.status + ' al subir al Agente');
      return resp.json();
    }
    const resp = await fetch(url, { cache: 'no-store' });
    if (!resp.ok) throw new Error('Error HTTP ' + resp.status + ' al leer del Agente');
    return resp.json();
  }

  global.KraisStore = {
    DEFAULT_SETTINGS,
    loadWorkspace,
    saveWorkspace,
    resetToDemo,
    compressImageFile,
    exportJsonBlob,
    validateImportedData,
    syncWithAgent
  };
})(window);
