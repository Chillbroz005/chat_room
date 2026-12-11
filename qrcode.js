// Lightweight self-hosted QR Code SVG generator (Byte mode, Versions 1-10, ECC Level L).
// Exposes window.QRCode compatible with new window.QRCode(container, { text, width, height }).
(function () {
  const EXP = new Uint8Array(512);
  const LOG = new Uint8Array(256);
  let x = 1;
  for (let i = 0; i < 255; i++) {
    EXP[i] = x;
    LOG[x] = i;
    x <<= 1;
    if (x & 0x100) x ^= 0x11d;
  }
  for (let i = 255; i < 512; i++) EXP[i] = EXP[i - 255];

  function gfMul(a, b) { return a && b ? EXP[LOG[a] + LOG[b]] : 0; }

  function rsPoly(ecLen) {
    let poly = [1];
    for (let i = 0; i < ecLen; i++) {
      const next = new Array(poly.length + 1).fill(0);
      const factor = EXP[i];
      for (let j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], factor);
      }
      poly = next;
    }
    return poly;
  }

  function rsEncode(data, ecLen) {
    const gen = rsPoly(ecLen);
    const res = new Uint8Array(data.length + ecLen);
    res.set(data);
    for (let i = 0; i < data.length; i++) {
      const coef = res[i];
      if (!coef) continue;
      for (let j = 0; j < gen.length; j++) res[i + j] ^= gfMul(gen[j], coef);
    }
    return res.slice(data.length);
  }

  // [version, dataCodewords, ecPerBlock, blocksGroup1, dataPerBlock1, blocksGroup2, dataPerBlock2, alignCoords]
  const VERSIONS = [
    null,
    [1, 19, 7, 1, 19, 0, 0, []],
    [2, 34, 10, 1, 34, 0, 0, [6, 18]],
    [3, 55, 15, 1, 55, 0, 0, [6, 22]],
    [4, 80, 20, 1, 80, 0, 0, [6, 26]],
    [5, 108, 26, 1, 108, 0, 0, [6, 30]],
    [6, 136, 18, 2, 68, 0, 0, [6, 34]],
    [7, 156, 20, 2, 78, 0, 0, [6, 22, 38]],
    [8, 194, 24, 2, 97, 0, 0, [6, 24, 42]],
    [9, 232, 30, 2, 116, 0, 0, [6, 26, 46]],
    [10, 274, 18, 2, 68, 2, 69, [6, 28, 50]]
  ];

  // Format info for ECC Level L (01) and masks 0..7 (pre-BCH + XOR 0x5412)
  const FORMAT_L = [0x77c4, 0x72f3, 0x7daa, 0x789d, 0x662f, 0x6318, 0x6c41, 0x6976];

  function encodeData(bytes) {
    let ver = 1;
    for (; ver < VERSIONS.length; ver++) {
      const cap = VERSIONS[ver][1];
      const lenBits = ver <= 9 ? 8 : 16;
      if (4 + lenBits + bytes.length * 8 <= cap * 8) break;
    }
    if (ver >= VERSIONS.length) throw new Error('QR data too long');
    const [, totalData, ecPerBlock, b1, d1, b2, d2] = VERSIONS[ver];
    const bits = [];
    const pushBits = (val, n) => { for (let i = n - 1; i >= 0; i--) bits.push((val >> i) & 1); };
    pushBits(0b0100, 4);
    pushBits(bytes.length, ver <= 9 ? 8 : 16);
    for (const b of bytes) pushBits(b, 8);
    const maxBits = totalData * 8;
    for (let i = 0; i < 4 && bits.length < maxBits; i++) bits.push(0);
    while (bits.length % 8) bits.push(0);
    const pads = [0xec, 0x11];
    let p = 0;
    while (bits.length < maxBits) { pushBits(pads[p++ % 2], 8); }

    const dataBytes = new Uint8Array(totalData);
    for (let i = 0; i < totalData; i++) {
      let val = 0;
      for (let j = 0; j < 8; j++) val = (val << 1) | bits[i * 8 + j];
      dataBytes[i] = val;
    }

    const blocks = [];
    const ecs = [];
    let offset = 0;
    for (let i = 0; i < b1; i++) {
      const slice = dataBytes.slice(offset, offset + d1);
      offset += d1;
      blocks.push(slice);
      ecs.push(rsEncode(slice, ecPerBlock));
    }
    for (let i = 0; i < b2; i++) {
      const slice = dataBytes.slice(offset, offset + d2);
      offset += d2;
      blocks.push(slice);
      ecs.push(rsEncode(slice, ecPerBlock));
    }

    const out = [];
    const maxD = Math.max(d1, d2);
    for (let i = 0; i < maxD; i++) for (const bl of blocks) if (i < bl.length) out.push(bl[i]);
    for (let i = 0; i < ecPerBlock; i++) for (const ec of ecs) out.push(ec[i]);
    return { ver, codewords: out };
  }

  function buildMatrix(ver, codewords) {
    const size = ver * 4 + 17;
    const mat = Array.from({ length: size }, () => new Int8Array(size).fill(-1));
    const fixed = Array.from({ length: size }, () => new Uint8Array(size));

    function setFixed(r, c, val) {
      if (r >= 0 && r < size && c >= 0 && c < size) {
        mat[r][c] = val;
        fixed[r][c] = 1;
      }
    }

    function finder(r0, c0) {
      for (let r = -1; r <= 7; r++) {
        for (let c = -1; c <= 7; c++) {
          const inBounds = r >= 0 && r <= 6 && c >= 0 && c <= 6;
          const border = r === 0 || r === 6 || c === 0 || c === 6;
          const center = r >= 2 && r <= 4 && c >= 2 && c <= 4;
          setFixed(r0 + r, c0 + c, inBounds && (border || center) ? 1 : 0);
        }
      }
    }
    finder(0, 0);
    finder(0, size - 7);
    finder(size - 7, 0);

    const align = VERSIONS[ver][7];
    for (const r of align) {
      for (const c of align) {
        if (fixed[r][c]) continue;
        for (let dr = -2; dr <= 2; dr++) {
          for (let dc = -2; dc <= 2; dc++) {
            setFixed(r + dr, c + dc, Math.abs(dr) === 2 || Math.abs(dc) === 2 || (dr === 0 && dc === 0) ? 1 : 0);
          }
        }
      }
    }

    for (let i = 8; i < size - 8; i++) {
      if (!fixed[6][i]) setFixed(6, i, i % 2 === 0 ? 1 : 0);
      if (!fixed[i][6]) setFixed(i, 6, i % 2 === 0 ? 1 : 0);
    }
    setFixed(size - 8, 8, 1);

    for (let i = 0; i < 15; i++) {
      setFixed(8, i < 6 ? i : i < 8 ? i + 1 : size - 15 + i, 0);
      setFixed(i < 7 ? size - 1 - i : i === 7 ? 8 : 14 - i, 8, 0);
    }

    const bits = [];
    for (const cw of codewords) for (let i = 7; i >= 0; i--) bits.push((cw >> i) & 1);
    let bitIdx = 0;
    let up = true;
    for (let col = size - 1; col > 0; col -= 2) {
      if (col === 6) col--;
      for (let i = 0; i < size; i++) {
        const r = up ? size - 1 - i : i;
        for (const c of [col, col - 1]) {
          if (!fixed[r][c]) {
            mat[r][c] = bitIdx < bits.length ? bits[bitIdx++] : 0;
          }
        }
      }
      up = !up;
    }

    const maskFn = (m, r, c) => [
      (r + c) % 2 === 0,
      r % 2 === 0,
      c % 3 === 0,
      (r + c) % 3 === 0,
      (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0,
      ((r * c) % 2) + ((r * c) % 3) === 0,
      (((r * c) % 2) + ((r * c) % 3)) % 2 === 0,
      (((r + c) % 2) + ((r * c) % 3)) % 2 === 0
    ][m];

    let bestMask = 0, bestScore = Infinity;
    for (let m = 0; m < 8; m++) {
      const test = mat.map((row, r) => row.map((v, c) => (fixed[r][c] ? v : v ^ (maskFn(m, r, c) ? 1 : 0))));
      const fmt = FORMAT_L[m];
      for (let i = 0; i < 15; i++) {
        const bit = (fmt >> i) & 1;
        if (i < 6) test[8][i] = bit;
        else if (i < 8) test[8][i + 1] = bit;
        else test[8][size - 15 + i] = bit;
        if (i < 7) test[size - 1 - i][8] = bit;
        else if (i === 7) test[size - 8][8] = 1;
        else test[14 - i][8] = bit;
        if (i === 7) test[7][8] = bit;
        if (i === 8) test[8][7] = bit;
      }
      let score = 0;
      for (let r = 0; r < size; r++) {
        let run = 1;
        for (let c = 1; c < size; c++) {
          if (test[r][c] === test[r][c - 1]) { run++; if (run === 5) score += 3; else if (run > 5) score++; }
          else run = 1;
        }
      }
      for (let c = 0; c < size; c++) {
        let run = 1;
        for (let r = 1; r < size; r++) {
          if (test[r][c] === test[r - 1][c]) { run++; if (run === 5) score += 3; else if (run > 5) score++; }
          else run = 1;
        }
      }
      if (score < bestScore) { bestScore = score; bestMask = m; }
    }

    const finalMat = mat.map((row, r) => row.map((v, c) => (fixed[r][c] ? v : v ^ (maskFn(bestMask, r, c) ? 1 : 0))));
    const fmt = FORMAT_L[bestMask];
    for (let i = 0; i < 15; i++) {
      const bit = (fmt >> i) & 1;
      if (i < 6) finalMat[8][i] = bit;
      else if (i < 8) finalMat[8][i + 1] = bit;
      else finalMat[8][size - 15 + i] = bit;
      if (i < 7) finalMat[size - 1 - i][8] = bit;
      else if (i === 7) finalMat[size - 8][8] = 1;
      else finalMat[14 - i][8] = bit;
      if (i === 7) finalMat[7][8] = bit;
      if (i === 8) finalMat[8][7] = bit;
    }
    return finalMat;
  }

  window.QRCode = function QRCode(container, opts) {
    const text = typeof opts === 'string' ? opts : String(opts?.text || '');
    const width = Number(opts?.width || 136);
    const height = Number(opts?.height || 136);
    const bytes = new TextEncoder().encode(text);
    const { ver, codewords } = encodeData(bytes);
    const mat = buildMatrix(ver, codewords);
    const size = mat.length;
    const quiet = 2;
    const total = size + quiet * 2;
    const rects = [];
    for (let r = 0; r < size; r++) {
      for (let c = 0; c < size; c++) {
        if (mat[r][c]) rects.push(`<rect x="${c + quiet}" y="${r + quiet}" width="1" height="1"/>`);
      }
    }
    container.innerHTML = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${total} ${total}" width="${width}" height="${height}" role="img" aria-label="QR code"><rect width="${total}" height="${total}" fill="#fff"/><g fill="#111">${rects.join('')}</g></svg>`;
  };
  window.QRCode.CorrectLevel = { L: 1, M: 0, Q: 3, H: 2 };
})();
