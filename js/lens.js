/**
 * Krais Interactive Rack Lens Engine
 * - Smooth 1-finger pan + 2-finger pinch-to-zoom + wheel zoom
 * - Percentage-based port hotspots (resolution-independent)
 * - Editor mode: Tap-to-place, Drag-to-move, Resize handle, Fine nudge, and Row/Matrix Batch Generator
 */
(function (global) {
  'use strict';

  const VLAN_PALETTE = {
    '10': '#3B82F6',
    '20': '#8B5CF6',
    '30': '#06B6D4',
    '40': '#F59E0B',
    '50': '#EC4899',
    '99': '#10B981',
    '0': '#64748B'
  };

  function getVlanColor(vlan) {
    const key = String(vlan || '0').split(',')[0].trim();
    if (VLAN_PALETTE[key]) return VLAN_PALETTE[key];
    let hash = 0;
    for (let i = 0; i < key.length; i++) hash = key.charCodeAt(i) + ((hash << 5) - hash);
    const palette = ['#3B82F6', '#8B5CF6', '#06B6D4', '#F59E0B', '#EC4899', '#10B981', '#F97316'];
    return palette[Math.abs(hash) % palette.length];
  }

  function getStatusColor(status) {
    switch (status) {
      case 'active': return '#10B981';
      case 'trunk': return '#F59E0B';
      case 'down': return '#EF4444';
      case 'reserved':
      default: return '#64748B';
    }
  }

  class RackLens {
    constructor(opts) {
      this.viewport = opts.viewport;
      this.stage = opts.stage;
      this.img = opts.img;
      this.overlay = opts.overlay;
      this.matrixLayer = opts.matrixLayer;
      this.onSelectPort = opts.onSelectPort || (() => {});
      this.onPlacePortAt = opts.onPlacePortAt || (() => {});
      this.onUpdatePortRect = opts.onUpdatePortRect || (() => {});
      this.onZoomChange = opts.onZoomChange || (() => {});

      this.scale = 1;
      this.minScale = 0.5;
      this.maxScale = 6;
      this.tx = 0;
      this.ty = 0;
      this.imgW = 1200;
      this.imgH = 820;

      this.mode = 'field'; // 'field' | 'editor'
      this.editorTool = 'select'; // 'select' | 'place' | 'matrix'
      this.colorBy = 'status'; // 'status' | 'vlan'
      this.showLabels = true;
      this.selectedPortId = null;
      this.ports = [];
      this.matchedPortIds = null; // Set or null

      this.pointers = new Map();
      this.gesture = null;
      this.matrixBox = { x: 18, y: 32, w: 64, h: 12 };
      this.matrixConfig = {
        count: 24,
        layout: '2x-zigzag', // '1x' | '2x-zigzag' | '2x-seq'
        blocks: 2,
        prefix: 'Gi1/0/',
        startNum: 1,
        deviceGroup: 'Switch Nuevo',
        vlan: '10',
        vlanName: 'Corporativa',
        status: 'active',
        type: 'rj45'
      };

      this._bindEvents();
    }

    _bindEvents() {
      this.img.addEventListener('load', () => {
        let nw = this.img.naturalWidth || 1200;
        let nh = this.img.naturalHeight || 820;
        // Guard against SVGs without explicit width/height reporting 300px intrinsic width
        if (nw > 0 && nw < 600 && nh > 0) {
          const factor = 1200 / nw;
          nw = 1200;
          nh = Math.round(nh * factor);
        }
        this.imgW = nw;
        this.imgH = nh;
        this.stage.style.width = this.imgW + 'px';
        this.stage.style.height = this.imgH + 'px';
        this.fitToScreen(false);
      });

      window.addEventListener('resize', () => {
        this._clampTranslation();
        this._applyTransform(false);
      });

      this.viewport.addEventListener('wheel', (e) => {
        e.preventDefault();
        const rect = this.viewport.getBoundingClientRect();
        const cx = e.clientX - rect.left;
        const cy = e.clientY - rect.top;
        const factor = e.deltaY < 0 ? 1.15 : 1 / 1.15;
        this.zoomAt(cx, cy, this.scale * factor, false);
      }, { passive: false });

      this.viewport.addEventListener('pointerdown', (e) => this._onPointerDown(e));
      window.addEventListener('pointermove', (e) => this._onPointerMove(e));
      window.addEventListener('pointerup', (e) => this._onPointerUp(e));
      window.addEventListener('pointercancel', (e) => this._onPointerUp(e));
    }

    _clientToStagePercent(clientX, clientY) {
      const rect = this.stage.getBoundingClientRect();
      const xPct = ((clientX - rect.left) / rect.width) * 100;
      const yPct = ((clientY - rect.top) / rect.height) * 100;
      return {
        x: Math.max(0, Math.min(100, xPct)),
        y: Math.max(0, Math.min(100, yPct))
      };
    }

    _onPointerDown(e) {
      if (e.button !== undefined && e.button !== 0 && e.pointerType === 'mouse') return;

      const handleEl = e.target.closest('[data-handle]');
      const portEl = e.target.closest('.port-hotspot');
      const matrixEl = e.target.closest('.matrix-box');

      this.pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });

      // Two-finger pinch zoom
      if (this.pointers.size === 2) {
        const pts = Array.from(this.pointers.values());
        const dist = Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y);
        const midX = (pts[0].x + pts[1].x) / 2;
        const midY = (pts[0].y + pts[1].y) / 2;
        this.gesture = {
          kind: 'pinch',
          startDist: dist || 1,
          startScale: this.scale,
          startTx: this.tx,
          startTy: this.ty,
          midX,
          midY
        };
        return;
      }

      // Editor Matrix Box drag/resize
      if (this.mode === 'editor' && this.editorTool === 'matrix' && matrixEl) {
        e.stopPropagation();
        this.gesture = {
          kind: handleEl ? 'matrix-resize' : 'matrix-move',
          startX: e.clientX,
          startY: e.clientY,
          origBox: Object.assign({}, this.matrixBox)
        };
        return;
      }

      // Editor Port Resize / Move
      if (this.mode === 'editor' && this.editorTool === 'select' && portEl) {
        const pid = portEl.dataset.portId;
        const port = this.ports.find((p) => p.id === pid);
        if (port && (handleEl || pid === this.selectedPortId)) {
          this.gesture = {
            kind: handleEl ? 'port-resize' : 'port-move',
            portId: pid,
            startX: e.clientX,
            startY: e.clientY,
            origRect: { x: port.x, y: port.y, w: port.w, h: port.h },
            moved: false
          };
          return;
        }
      }

      // Default: tap port or pan canvas (or place port in editor place mode)
      this.gesture = {
        kind: 'pan',
        startX: e.clientX,
        startY: e.clientY,
        startTx: this.tx,
        startTy: this.ty,
        moved: false,
        tappedPortId: portEl ? portEl.dataset.portId : null
      };
    }

    _onPointerMove(e) {
      if (!this.pointers.has(e.pointerId)) return;
      this.pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (!this.gesture) return;

      if (this.gesture.kind === 'pinch' && this.pointers.size === 2) {
        const pts = Array.from(this.pointers.values());
        const dist = Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y);
        const curMidX = (pts[0].x + pts[1].x) / 2;
        const curMidY = (pts[0].y + pts[1].y) / 2;
        const rect = this.viewport.getBoundingClientRect();
        const localMidX = this.gesture.midX - rect.left;
        const localMidY = this.gesture.midY - rect.top;

        const nextScale = Math.max(this.minScale, Math.min(this.maxScale, this.gesture.startScale * (dist / this.gesture.startDist)));
        const ratio = nextScale / this.gesture.startScale;
        this.scale = nextScale;
        this.tx = localMidX - (localMidX - this.gesture.startTx) * ratio + (curMidX - this.gesture.midX);
        this.ty = localMidY - (localMidY - this.gesture.startTy) * ratio + (curMidY - this.gesture.midY);
        this._applyTransform(false);
        this.onZoomChange(this.scale);
        return;
      }

      const dx = e.clientX - this.gesture.startX;
      const dy = e.clientY - this.gesture.startY;
      if (Math.hypot(dx, dy) > 5) this.gesture.moved = true;

      if (this.gesture.kind === 'pan') {
        if (this.gesture.moved) {
          this.tx = this.gesture.startTx + dx;
          this.ty = this.gesture.startTy + dy;
          this._clampTranslation();
          this._applyTransform(false);
        }
        return;
      }

      const stageRect = this.stage.getBoundingClientRect();
      const dxPct = (dx / stageRect.width) * 100;
      const dyPct = (dy / stageRect.height) * 100;

      if (this.gesture.kind === 'matrix-move') {
        const o = this.gesture.origBox;
        this.matrixBox.x = Math.max(0, Math.min(100 - o.w, o.x + dxPct));
        this.matrixBox.y = Math.max(0, Math.min(100 - o.h, o.y + dyPct));
        this.renderMatrixOverlay();
      } else if (this.gesture.kind === 'matrix-resize') {
        const o = this.gesture.origBox;
        this.matrixBox.w = Math.max(6, Math.min(100 - o.x, o.w + dxPct));
        this.matrixBox.h = Math.max(3, Math.min(100 - o.y, o.h + dyPct));
        this.renderMatrixOverlay();
      } else if (this.gesture.kind === 'port-move' && this.gesture.moved) {
        const o = this.gesture.origRect;
        const port = this.ports.find((p) => p.id === this.gesture.portId);
        if (port) {
          port.x = Math.round(Math.max(0, Math.min(100 - o.w, o.x + dxPct)) * 1000) / 1000;
          port.y = Math.round(Math.max(0, Math.min(100 - o.h, o.y + dyPct)) * 1000) / 1000;
          this._syncPortDomRect(port);
        }
      } else if (this.gesture.kind === 'port-resize') {
        const o = this.gesture.origRect;
        const port = this.ports.find((p) => p.id === this.gesture.portId);
        if (port) {
          port.w = Math.round(Math.max(1.2, Math.min(100 - o.x, o.w + dxPct)) * 1000) / 1000;
          port.h = Math.round(Math.max(1.5, Math.min(100 - o.y, o.h + dyPct)) * 1000) / 1000;
          this._syncPortDomRect(port);
        }
      }
    }

    _onPointerUp(e) {
      this.pointers.delete(e.pointerId);
      if (!this.gesture) return;
      const g = this.gesture;
      if (this.pointers.size === 0) this.gesture = null;

      if ((g.kind === 'port-move' || g.kind === 'port-resize') && g.moved) {
        const port = this.ports.find((p) => p.id === g.portId);
        if (port) this.onUpdatePortRect(port);
        return;
      }

      if ((g.kind === 'pan' || g.kind === 'port-move') && !g.moved) {
        if (this.mode === 'editor' && this.editorTool === 'place') {
          const pt = this._clientToStagePercent(e.clientX, e.clientY);
          this.onPlacePortAt(pt.x, pt.y);
          return;
        }
        if (g.tappedPortId || g.portId) {
          this.onSelectPort(g.tappedPortId || g.portId);
        }
      }
    }

    _syncPortDomRect(port) {
      const el = this.overlay.querySelector(`[data-port-id="${CSS.escape(port.id)}"]`);
      if (!el) return;
      el.style.left = port.x + '%';
      el.style.top = port.y + '%';
      el.style.width = port.w + '%';
      el.style.height = port.h + '%';
    }

    fitToScreen(animate = true) {
      const rect = this.viewport.getBoundingClientRect();
      if (!rect.width || !rect.height) return;
      const pad = 16;
      const sx = (rect.width - pad * 2) / this.imgW;
      const sy = (rect.height - pad * 2) / this.imgH;
      const fitScale = Math.max(0.2, Math.min(sx, sy, 2.0));
      this.minScale = Math.min(0.4, fitScale * 0.7);
      this.scale = fitScale;
      this.tx = (rect.width - this.imgW * this.scale) / 2;
      this.ty = (rect.height - this.imgH * this.scale) / 2;
      this._applyTransform(animate);
      this.onZoomChange(this.scale);
    }

    zoomAt(cx, cy, nextScale, animate = true) {
      const clamped = Math.max(this.minScale, Math.min(this.maxScale, nextScale));
      const ratio = clamped / this.scale;
      this.tx = cx - (cx - this.tx) * ratio;
      this.ty = cy - (cy - this.ty) * ratio;
      this.scale = clamped;
      this._clampTranslation();
      this._applyTransform(animate);
      this.onZoomChange(this.scale);
    }

    zoomByStep(factor) {
      const rect = this.viewport.getBoundingClientRect();
      this.zoomAt(rect.width / 2, rect.height / 2, this.scale * factor, true);
    }

    focusPort(port) {
      if (!port) return;
      const rect = this.viewport.getBoundingClientRect();
      const targetScale = Math.max(this.scale, Math.min(2.6, (rect.width / this.imgW) * 2.15));
      const pxCenter = ((port.x + port.w / 2) / 100) * this.imgW;
      const pyCenter = ((port.y + port.h / 2) / 100) * this.imgH;

      // On mobile keep port slightly above center so bottom sheet doesn't cover it
      const targetY = rect.width < 900 ? rect.height * 0.32 : rect.height * 0.45;
      this.scale = Math.max(this.minScale, Math.min(this.maxScale, targetScale));
      this.tx = rect.width * 0.5 - pxCenter * this.scale;
      this.ty = targetY - pyCenter * this.scale;
      this._clampTranslation();
      this._applyTransform(true);
      this.onZoomChange(this.scale);
    }

    _clampTranslation() {
      const rect = this.viewport.getBoundingClientRect();
      const sw = this.imgW * this.scale;
      const sh = this.imgH * this.scale;
      const margin = 80;
      if (sw <= rect.width) {
        this.tx = Math.max(-margin, Math.min(rect.width - sw + margin, this.tx));
      } else {
        this.tx = Math.max(rect.width - sw - margin, Math.min(margin, this.tx));
      }
      if (sh <= rect.height) {
        this.ty = Math.max(-margin, Math.min(rect.height - sh + margin, this.ty));
      } else {
        this.ty = Math.max(rect.height - sh - margin, Math.min(margin, this.ty));
      }
    }

    _applyTransform(animate) {
      this.stage.style.transition = animate ? 'transform 220ms cubic-bezier(0.22, 1, 0.36, 1)' : 'none';
      this.stage.style.transform = `translate3d(${this.tx.toFixed(1)}px, ${this.ty.toFixed(1)}px, 0) scale(${this.scale.toFixed(4)})`;
    }

    setRack(rack) {
      this.ports = rack && Array.isArray(rack.ports) ? rack.ports : [];
      this.selectedPortId = null;
      const currentSrc = this.img.getAttribute('src') || '';
      const targetSrc = rack ? rack.image : '';
      if (currentSrc !== targetSrc) {
        this.img.src = targetSrc;
      } else {
        this.fitToScreen(false);
      }
      this.renderPorts();
      this.renderMatrixOverlay();
    }

    setOptions(opts) {
      Object.assign(this, opts);
      this.renderPorts();
      this.renderMatrixOverlay();
    }

    renderPorts() {
      this.overlay.innerHTML = '';
      const frag = document.createDocumentFragment();
      for (const p of this.ports) {
        const el = document.createElement('button');
        el.type = 'button';
        el.className = 'port-hotspot';
        el.dataset.portId = p.id;
        el.setAttribute('aria-label', `${p.label} ${p.device || ''}`);
        el.style.left = p.x + '%';
        el.style.top = p.y + '%';
        el.style.width = p.w + '%';
        el.style.height = p.h + '%';

        const color = this.colorBy === 'vlan' ? getVlanColor(p.vlan) : getStatusColor(p.status);
        el.style.setProperty('--port-color', color);

        if (p.id === this.selectedPortId) el.classList.add('is-selected');
        if (this.matchedPortIds && !this.matchedPortIds.has(p.id)) {
          el.classList.add('is-dimmed');
        }
        if (this.mode === 'editor') el.classList.add('is-editable');

        if (this.showLabels) {
          const lbl = document.createElement('span');
          lbl.className = 'port-hotspot-tag';
          const shortMatch = String(p.label || '').match(/(\d+)$/);
          const compact = p.label && p.label.length > 5 && shortMatch ? shortMatch[1] : p.label;
          lbl.dataset.short = compact || '';
          lbl.dataset.full = p.label || '';
          lbl.textContent = p.id === this.selectedPortId ? (p.label || '') : (compact || '');
          el.appendChild(lbl);
        }

        if (this.mode === 'editor' && p.id === this.selectedPortId) {
          const handle = document.createElement('span');
          handle.className = 'port-resize-handle';
          handle.dataset.handle = 'resize';
          handle.title = 'Arrastrar para redimensionar';
          el.appendChild(handle);
        }

        frag.appendChild(el);
      }
      this.overlay.appendChild(frag);
    }

    computeMatrixSlots() {
      const cfg = this.matrixConfig;
      const box = this.matrixBox;
      const count = Math.max(1, Math.min(48, Number(cfg.count) || 24));
      const isTwoRow = cfg.layout === '2x-zigzag' || cfg.layout === '2x-seq';
      const rows = isTwoRow ? 2 : 1;
      const cols = Math.ceil(count / rows);
      const blocks = Math.max(1, Math.min(cols, Number(cfg.blocks) || 1));
      const blockGapPct = blocks > 1 ? 1.4 : 0;
      const totalGapW = (blocks - 1) * blockGapPct;
      const colSpanW = (box.w - totalGapW) / cols;
      const portW = colSpanW * 0.84;
      const rowGap = isTwoRow ? box.h * 0.14 : 0;
      const portH = (box.h - rowGap) / rows;
      const colsPerBlock = Math.ceil(cols / blocks);

      const slots = [];
      for (let i = 0; i < count; i++) {
        let col, row;
        if (cfg.layout === '2x-zigzag') {
          col = Math.floor(i / 2);
          row = i % 2;
        } else if (cfg.layout === '2x-seq') {
          row = i < cols ? 0 : 1;
          col = row === 0 ? i : i - cols;
        } else {
          row = 0;
          col = i;
        }
        const blkIdx = Math.floor(col / colsPerBlock);
        const x = box.x + col * colSpanW + blkIdx * blockGapPct;
        const y = box.y + row * (portH + rowGap);
        const num = (Number(cfg.startNum) || 1) + i;
        const padNum = cfg.prefix === 'P' && num < 10 ? '0' + num : String(num);
        slots.push({
          label: `${cfg.prefix}${padNum}`,
          x: Math.round(x * 1000) / 1000,
          y: Math.round(y * 1000) / 1000,
          w: Math.round(portW * 1000) / 1000,
          h: Math.round(portH * 1000) / 1000
        });
      }
      return slots;
    }

    renderMatrixOverlay() {
      this.matrixLayer.innerHTML = '';
      if (!(this.mode === 'editor' && this.editorTool === 'matrix')) {
        this.matrixLayer.hidden = true;
        return;
      }
      this.matrixLayer.hidden = false;
      const box = document.createElement('div');
      box.className = 'matrix-box';
      box.style.left = this.matrixBox.x + '%';
      box.style.top = this.matrixBox.y + '%';
      box.style.width = this.matrixBox.w + '%';
      box.style.height = this.matrixBox.h + '%';

      const slots = this.computeMatrixSlots();
      for (const s of slots) {
        const cell = document.createElement('div');
        cell.className = 'matrix-preview-cell';
        const relX = ((s.x - this.matrixBox.x) / this.matrixBox.w) * 100;
        const relY = ((s.y - this.matrixBox.y) / this.matrixBox.h) * 100;
        const relW = (s.w / this.matrixBox.w) * 100;
        const relH = (s.h / this.matrixBox.h) * 100;
        cell.style.left = relX + '%';
        cell.style.top = relY + '%';
        cell.style.width = relW + '%';
        cell.style.height = relH + '%';
        cell.textContent = s.label;
        box.appendChild(cell);
      }

      const handle = document.createElement('div');
      handle.className = 'matrix-resize-handle';
      handle.dataset.handle = 'matrix-resize';
      box.appendChild(handle);
      this.matrixLayer.appendChild(box);
    }
  }

  global.KraisLens = {
    RackLens,
    getVlanColor,
    getStatusColor
  };
})(window);
