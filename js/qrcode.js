/**
 * Krais Pure-JS QR Code Encoder (ISO/IEC 18004 Byte Mode, Error Correction M)
 * Self-contained zero-dependency encoder for offline PWA & field cabinet labels.
 */
(function (global) {
  'use strict';

  const GF_EXP = new Array(512);
  const GF_LOG = new Array(256);
  (function initGalois() {
    let x = 1;
    for (let i = 0; i < 255; i++) {
      GF_EXP[i] = x;
      GF_LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11d;
    }
    for (let i = 255; i < 512; i++) GF_EXP[i] = GF_EXP[i - 255];
  })();

  function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return GF_EXP[GF_LOG[a] + GF_LOG[b]];
  }

  function rsGeneratorPoly(ecCount) {
    let poly = [1];
    for (let i = 0; i < ecCount; i++) {
      const next = new Array(poly.length + 1).fill(0);
      const factor = GF_EXP[i];
      for (let j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], factor);
      }
      poly = next;
    }
    return poly;
  }

  function rsEncode(data, ecCount) {
    const gen = rsGeneratorPoly(ecCount);
    const res = data.concat(new Array(ecCount).fill(0));
    for (let i = 0; i < data.length; i++) {
      const coef = res[i];
      if (coef !== 0) {
        for (let j = 0; j < gen.length; j++) {
          res[i + j] ^= gfMul(gen[j], coef);
        }
      }
    }
    return res.slice(data.length);
  }

  // Error Correction Level M specs for Versions 1..12:
  // [totalCodewords, ecPerBlock, [[numBlocks, dataCodewordsPerBlock], ...]]
  const VERSION_SPECS_M = {
    1:  [26,  10, [[1, 16]]],
    2:  [44,  16, [[1, 28]]],
    3:  [70,  26, [[1, 44]]],
    4:  [100, 18, [[2, 32]]],
    5:  [134, 24, [[2, 43]]],
    6:  [172, 16, [[4, 27]]],
    7:  [196, 18, [[4, 31]]],
    8:  [242, 22, [[2, 38], [2, 39]]],
    9:  [292, 22, [[3, 36], [2, 37]]],
    10: [346, 26, [[4, 43], [1, 44]]],
    11: [404, 30, [[1, 50], [4, 51]]],
    12: [466, 22, [[6, 36], [2, 37]]]
  };

  const ALIGNMENT_POS = {
    1: [],
    2: [6, 18],
    3: [6, 22],
    4: [6, 26],
    5: [6, 30],
    6: [6, 34],
    7: [6, 22, 38],
    8: [6, 24, 42],
    9: [6, 26, 46],
    10: [6, 28, 50],
    11: [6, 30, 54],
    12: [6, 32, 58]
  };

  function getTotalDataCapacity(ver) {
    const groups = VERSION_SPECS_M[ver][2];
    let total = 0;
    for (const [count, dc] of groups) total += count * dc;
    return total;
  }

  function pickVersion(byteLen) {
    for (let v = 1; v <= 12; v++) {
      const charCountBits = v < 10 ? 8 : 16;
      const overheadBits = 4 + charCountBits;
      const neededBytes = Math.ceil((overheadBits + byteLen * 8) / 8);
      if (neededBytes <= getTotalDataCapacity(v)) return v;
    }
    throw new Error('URL demasiado larga para QR (máx ~285 bytes)');
  }

  function buildDataCodewords(bytes, ver) {
    const totalData = getTotalDataCapacity(ver);
    const bits = [];
    const pushBits = (val, len) => {
      for (let i = len - 1; i >= 0; i--) bits.push((val >> i) & 1);
    };

    pushBits(0b0100, 4); // Byte mode
    pushBits(bytes.length, ver < 10 ? 8 : 16);
    for (const b of bytes) pushBits(b, 8);

    const maxBits = totalData * 8;
    const terminator = Math.min(4, maxBits - bits.length);
    for (let i = 0; i < terminator; i++) bits.push(0);
    while (bits.length % 8 !== 0) bits.push(0);

    const out = [];
    for (let i = 0; i < bits.length; i += 8) {
      let val = 0;
      for (let j = 0; j < 8; j++) val = (val << 1) | bits[i + j];
      out.push(val);
    }
    const padBytes = [0xec, 0x11];
    let padIdx = 0;
    while (out.length < totalData) {
      out.push(padBytes[padIdx % 2]);
      padIdx++;
    }
    return out;
  }

  function buildFinalMessage(dataBytes, ver) {
    const [, ecLen, groups] = VERSION_SPECS_M[ver];
    const blocks = [];
    const ecBlocks = [];
    let offset = 0;
    for (const [count, dc] of groups) {
      for (let i = 0; i < count; i++) {
        const block = dataBytes.slice(offset, offset + dc);
        offset += dc;
        blocks.push(block);
        ecBlocks.push(rsEncode(block, ecLen));
      }
    }
    const result = [];
    const maxDataLen = Math.max(...blocks.map((b) => b.length));
    for (let i = 0; i < maxDataLen; i++) {
      for (const b of blocks) if (i < b.length) result.push(b[i]);
    }
    for (let i = 0; i < ecLen; i++) {
      for (const ec of ecBlocks) result.push(ec[i]);
    }
    return result;
  }

  function createMatrix(ver) {
    const size = ver * 4 + 17;
    const modules = Array.from({ length: size }, () => new Array(size).fill(null));
    const reserved = Array.from({ length: size }, () => new Array(size).fill(false));

    const setMod = (r, c, val, isFunc = true) => {
      if (r < 0 || c < 0 || r >= size || c >= size) return;
      modules[r][c] = val;
      if (isFunc) reserved[r][c] = true;
    };

    const drawFinder = (top, left) => {
      for (let r = -1; r <= 7; r++) {
        for (let c = -1; c <= 7; c++) {
          const rr = top + r, cc = left + c;
          if (rr < 0 || cc < 0 || rr >= size || cc >= size) continue;
          const inOuter = r >= 0 && r <= 6 && c >= 0 && c <= 6;
          const onBorder = r === 0 || r === 6 || c === 0 || c === 6;
          const inInner = r >= 2 && r <= 4 && c >= 2 && c <= 4;
          setMod(rr, cc, inOuter && (onBorder || inInner));
        }
      }
    };

    drawFinder(0, 0);
    drawFinder(0, size - 7);
    drawFinder(size - 7, 0);

    // Timing patterns
    for (let i = 8; i < size - 8; i++) {
      const bit = i % 2 === 0;
      setMod(6, i, bit);
      setMod(i, 6, bit);
    }

    // Alignment patterns
    const pos = ALIGNMENT_POS[ver] || [];
    for (const r of pos) {
      for (const c of pos) {
        if ((r <= 8 && c <= 8) || (r <= 8 && c >= size - 9) || (r >= size - 9 && c <= 8)) continue;
        for (let dr = -2; dr <= 2; dr++) {
          for (let dc = -2; dc <= 2; dc++) {
            const onEdge = Math.abs(dr) === 2 || Math.abs(dc) === 2 || (dr === 0 && dc === 0);
            setMod(r + dr, c + dc, onEdge);
          }
        }
      }
    }

    // Reserve format info areas & dark module
    for (let i = 0; i < 9; i++) {
      if (i !== 6) {
        reserved[8][i] = true;
        reserved[i][8] = true;
      }
    }
    for (let i = size - 8; i < size; i++) {
      reserved[8][i] = true;
      reserved[i][8] = true;
    }
    setMod(4 * ver + 9, 8, true);

    // Version info for >= 7
    if (ver >= 7) {
      let rem = ver << 12;
      for (let i = 5; i >= 0; i--) {
        if ((rem >> (i + 12)) & 1) rem ^= 0x1f25 << i;
      }
      const verBits = (ver << 12) | rem;
      for (let i = 0; i < 18; i++) {
        const bit = ((verBits >> i) & 1) === 1;
        const a = Math.floor(i / 3);
        const b = (i % 3) + size - 11;
        setMod(a, b, bit);
        setMod(b, a, bit);
      }
    }

    return { size, modules, reserved };
  }

  function placeData(matrix, msgBytes) {
    const { size, modules, reserved } = matrix;
    let bitIndex = 0;
    const totalBits = msgBytes.length * 8;
    let upward = true;

    for (let col = size - 1; col > 0; col -= 2) {
      if (col === 6) col--;
      for (let i = 0; i < size; i++) {
        const row = upward ? size - 1 - i : i;
        for (let dc = 0; dc < 2; dc++) {
          const c = col - dc;
          if (!reserved[row][c]) {
            let bit = false;
            if (bitIndex < totalBits) {
              bit = ((msgBytes[bitIndex >> 3] >> (7 - (bitIndex & 7))) & 1) === 1;
              bitIndex++;
            }
            modules[row][c] = bit;
          }
        }
      }
      upward = !upward;
    }
  }

  function applyMaskAndFormat(matrix, maskId) {
    const { size, modules, reserved } = matrix;
    const copy = modules.map((row) => row.slice());
    const maskFn = [
      (r, c) => (r + c) % 2 === 0,
      (r) => r % 2 === 0,
      (_, c) => c % 3 === 0,
      (r, c) => (r + c) % 3 === 0,
      (r, c) => (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0,
      (r, c) => ((r * c) % 2) + ((r * c) % 3) === 0,
      (r, c) => (((r * c) % 2) + ((r * c) % 3)) % 2 === 0,
      (r, c) => (((r + c) % 2) + ((r * c) % 3)) % 2 === 0
    ][maskId];

    for (let r = 0; r < size; r++) {
      for (let c = 0; c < size; c++) {
        if (!reserved[r][c] && maskFn(r, c)) {
          copy[r][c] = !copy[r][c];
        }
      }
    }

    // Format info for EC Level M (00) + maskId
    const data5 = (0b00 << 3) | maskId;
    let rem = data5 << 10;
    for (let i = 4; i >= 0; i--) {
      if ((rem >> (i + 10)) & 1) rem ^= 0x537 << i;
    }
    const formatBits = ((data5 << 10) | rem) ^ 0x5412;

    for (let i = 0; i <= 5; i++) copy[8][i] = ((formatBits >> i) & 1) === 1;
    copy[8][7] = ((formatBits >> 6) & 1) === 1;
    copy[8][8] = ((formatBits >> 7) & 1) === 1;
    copy[7][8] = ((formatBits >> 8) & 1) === 1;
    for (let i = 9; i < 15; i++) copy[14 - i][8] = ((formatBits >> i) & 1) === 1;

    for (let i = 0; i < 8; i++) copy[size - 1 - i][8] = ((formatBits >> i) & 1) === 1;
    for (let i = 8; i < 15; i++) copy[8][size - 15 + i] = ((formatBits >> i) & 1) === 1;

    return copy;
  }

  function penaltyScore(grid) {
    const n = grid.length;
    let score = 0;
    // Rule 1: runs >= 5
    for (let r = 0; r < n; r++) {
      let run = 1;
      for (let c = 1; c < n; c++) {
        if (grid[r][c] === grid[r][c - 1]) run++;
        else { if (run >= 5) score += 3 + (run - 5); run = 1; }
      }
      if (run >= 5) score += 3 + (run - 5);
    }
    for (let c = 0; c < n; c++) {
      let run = 1;
      for (let r = 1; r < n; r++) {
        if (grid[r][c] === grid[r - 1][c]) run++;
        else { if (run >= 5) score += 3 + (run - 5); run = 1; }
      }
      if (run >= 5) score += 3 + (run - 5);
    }
    // Rule 2: 2x2 blocks
    for (let r = 0; r < n - 1; r++) {
      for (let c = 0; c < n - 1; c++) {
        const v = grid[r][c];
        if (grid[r][c + 1] === v && grid[r + 1][c] === v && grid[r + 1][c + 1] === v) score += 3;
      }
    }
    // Rule 4: dark ratio
    let dark = 0;
    for (let r = 0; r < n; r++) for (let c = 0; c < n; c++) if (grid[r][c]) dark++;
    const pct = (dark * 100) / (n * n);
    score += Math.floor(Math.abs(pct - 50) / 5) * 10;
    return score;
  }

  function encodeMatrix(text) {
    const bytes = Array.from(new TextEncoder().encode(text));
    const ver = pickVersion(bytes.length);
    const dataCw = buildDataCodewords(bytes, ver);
    const msg = buildFinalMessage(dataCw, ver);
    const matrix = createMatrix(ver);
    placeData(matrix, msg);

    let bestGrid = null;
    let bestScore = Infinity;
    for (let m = 0; m < 8; m++) {
      const candidate = applyMaskAndFormat(matrix, m);
      const s = penaltyScore(candidate);
      if (s < bestScore) {
        bestScore = s;
        bestGrid = candidate;
      }
    }
    return bestGrid;
  }

  function toSvg(text, options = {}) {
    const sizePx = options.size || 220;
    const fg = options.fg || '#090D16';
    const bg = options.bg || '#FFFFFF';
    const quiet = options.quiet != null ? options.quiet : 3;
    const grid = encodeMatrix(text);
    const n = grid.length;
    const total = n + quiet * 2;
    let paths = '';
    for (let r = 0; r < n; r++) {
      for (let c = 0; c < n; c++) {
        if (grid[r][c]) {
          paths += `M${c + quiet},${r + quiet}h1v1h-1z`;
        }
      }
    }
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${total} ${total}" width="${sizePx}" height="${sizePx}" shape-rendering="crispEdges"><rect width="${total}" height="${total}" fill="${bg}"/><path d="${paths}" fill="${fg}"/></svg>`;
  }

  global.KraisQR = { encodeMatrix, toSvg };
})(window);
