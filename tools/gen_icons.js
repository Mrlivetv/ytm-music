#!/usr/bin/env node
/*
 * Generates YTM's logo and all Android launcher icons with pure JavaScript.
 * No ImageMagick, Python or native image libraries are needed — only `pngjs`.
 *
 *   cd tools && npm i pngjs && node gen_icons.js
 *
 * Outputs:
 *   assets/logo.png                                  (1024px showcase logo with "YTM" wordmark)
 *   assets/icon.png                                  (512px app icon)
 *   app/src/main/res/mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher.png
 *   app/src/main/res/mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher_foreground.png (adaptive foreground)
 */
const fs = require('fs');
const path = require('path');
const { PNG } = require('pngjs');

const ROOT = path.resolve(__dirname, '..');
const RES = path.join(ROOT, 'app', 'src', 'main', 'res');
const ASSETS = path.join(ROOT, 'assets');

// ---------------------------------------------------------------------------------------------
// Small helpers
// ---------------------------------------------------------------------------------------------
const clamp = (x, a = 0, b = 1) => (x < a ? a : x > b ? b : x);
const mix = (a, b, t) => a + (b - a) * t;
const mix3 = (a, b, t) => [mix(a[0], b[0], t), mix(a[1], b[1], t), mix(a[2], b[2], t)];

const RED_TOP = [1.0, 0.33, 0.26];   // #FF5442
const RED_MID = [1.0, 0.1, 0.1];     // #FF1A1A
const RED_DARK = [0.66, 0.015, 0.05]; // #A8040D

/** Straight-alpha "source over" composite into dst = [r,g,b,a]. */
function over(dst, r, g, b, a) {
  if (a <= 0) return;
  if (a > 1) a = 1;
  const da = dst[3];
  const oa = a + da * (1 - a);
  if (oa <= 0) return;
  dst[0] = (r * a + dst[0] * da * (1 - a)) / oa;
  dst[1] = (g * a + dst[1] * da * (1 - a)) / oa;
  dst[2] = (b * a + dst[2] * da * (1 - a)) / oa;
  dst[3] = oa;
}

// ---------------------------------------------------------------------------------------------
// Signed distance functions (negative = inside)
// ---------------------------------------------------------------------------------------------
function sdRoundBox(x, y, cx, cy, hw, hh, r) {
  const dx = Math.abs(x - cx) - hw + r;
  const dy = Math.abs(y - cy) - hh + r;
  const ox = Math.max(dx, 0);
  const oy = Math.max(dy, 0);
  return Math.hypot(ox, oy) + Math.min(Math.max(dx, dy), 0) - r;
}

function sdSegment(x, y, ax, ay, bx, by) {
  const pax = x - ax, pay = y - ay;
  const bax = bx - ax, bay = by - ay;
  const denom = bax * bax + bay * bay;
  let h = 0;
  if (denom > 1e-12) h = clamp((pax * bax + pay * bay) / denom, 0, 1);
  return Math.hypot(pax - bax * h, pay - bay * h);
}

function sdTriangle(px, py, p0x, p0y, p1x, p1y, p2x, p2y) {
  const e0x = p1x - p0x, e0y = p1y - p0y;
  const e1x = p2x - p1x, e1y = p2y - p1y;
  const e2x = p0x - p2x, e2y = p0y - p2y;
  const v0x = px - p0x, v0y = py - p0y;
  const v1x = px - p1x, v1y = py - p1y;
  const v2x = px - p2x, v2y = py - p2y;

  let t0 = clamp((v0x * e0x + v0y * e0y) / (e0x * e0x + e0y * e0y), 0, 1);
  let t1 = clamp((v1x * e1x + v1y * e1y) / (e1x * e1x + e1y * e1y), 0, 1);
  let t2 = clamp((v2x * e2x + v2y * e2y) / (e2x * e2x + e2y * e2y), 0, 1);
  const q0x = v0x - e0x * t0, q0y = v0y - e0y * t0;
  const q1x = v1x - e1x * t1, q1y = v1y - e1y * t1;
  const q2x = v2x - e2x * t2, q2y = v2y - e2y * t2;
  const s = Math.sign(e0x * e2y - e0y * e2x) || 1;

  let dx = q0x * q0x + q0y * q0y;
  let dy = s * (v0x * e0y - v0y * e0x);
  const c1x = q1x * q1x + q1y * q1y;
  const c1y = s * (v1x * e1y - v1y * e1x);
  if (c1x < dx) { dx = c1x; dy = c1y; }
  const c2x = q2x * q2x + q2y * q2y;
  const c2y = s * (v2x * e2y - v2y * e2x);
  if (c2x < dx) { dx = c2x; dy = c2y; }
  return -Math.sqrt(dx) * Math.sign(dy);
}

// ---------------------------------------------------------------------------------------------
// Layers
// ---------------------------------------------------------------------------------------------

/** Dark squircle background with a soft red aura, top sheen and gradient rim. */
function drawBackground(dst, u, v, cfg) {
  const sd = sdRoundBox(u, v, 0.5, 0.5, cfg.half, cfg.half, cfg.radius);
  if (sd > 0) return;

  // vertical gradient #1b1b22 -> #050507
  const t = clamp((v - 0.02) / 0.96);
  const col = mix3([0.105, 0.105, 0.135], [0.02, 0.02, 0.028], t);

  // red aura behind the emblem
  const gd = Math.hypot(u - 0.5, v - 0.4) / 0.66;
  const glow = Math.pow(clamp(1 - gd), 2) * cfg.glow;
  col[0] += 0.6 * glow;
  col[1] += 0.045 * glow;
  col[2] += 0.075 * glow;

  // soft top-left sheen
  const sh = Math.pow(clamp(1 - Math.hypot(u - 0.16, v - 0.06) / 0.8), 3) * 0.1;
  col[0] += sh;
  col[1] += sh;
  col[2] += sh;

  // rim highlight: gradient from red (top-left) to grey (bottom-right)
  if (cfg.rim > 0 && sd > -cfg.rim) {
    const k = clamp((sd + cfg.rim) / (cfg.rim * 0.6));
    const rt = clamp((u + v) / 2 * 1.35);
    const rc = mix3([1.0, 0.2, 0.16], [0.3, 0.3, 0.35], rt);
    const out = mix3(col, rc, k * 0.8);
    over(dst, out[0], out[1], out[2], 1);
    return;
  }
  over(dst, col[0], col[1], col[2], 1);
}

/** Red glossy disc with a soft halo. */
function drawDisc(dst, u, v, cx, cy, r, halo) {
  const dx = u - cx, dy = v - cy;
  const d = Math.hypot(dx, dy);

  if (halo > 0 && d < r + halo) {
    const h = clamp(1 - (d - r) / halo);
    over(dst, 1.0, 0.14, 0.12, h * h * 0.4);
  }
  if (d > r) return;

  const t = clamp(0.5 + 0.5 * (dx * 0.6 + dy * 0.8) / r);
  let col = t < 0.5 ? mix3(RED_TOP, RED_MID, t * 2) : mix3(RED_MID, RED_DARK, (t - 0.5) * 2);

  // specular highlight, top-left
  const hd = Math.hypot(dx + r * 0.36, dy + r * 0.56) / (r * 1.15);
  const hl = Math.pow(clamp(1 - hd), 3) * 0.26;
  col[0] = mix(col[0], 1, hl);
  col[1] = mix(col[1], 1, hl);
  col[2] = mix(col[2], 1, hl);
  over(dst, col[0], col[1], col[2], 1);

  // inner rim light along the top edge
  if (d > r * 0.92) {
    const k = (d - r * 0.92) / (r * 0.08);
    const topness = clamp((-dy + r * 0.25) / (r * 1.25));
    over(dst, 1, 1, 1, k * topness * 0.22);
  }
  // inner shadow along the bottom edge
  if (d > r * 0.76) {
    const k = (d - r * 0.76) / (r * 0.24);
    const bottomness = clamp((dy + r * 0.12) / (r * 1.12));
    over(dst, 0.07, 0.0, 0.0, k * bottomness * 0.3);
  }
}

/** Rounded white "play" triangle centred on (cx, cy). */
function drawPlay(dst, u, v, cx, cy, ax, ay, round) {
  // Quick bounding-box reject.
  if (u < cx - ax - round - 0.005 || u > cx + ax + round + 0.005) return;
  if (v < cy - ay - round - 0.005 || v > cy + ay + round + 0.005) return;
  const sd = sdTriangle(u, v, cx - ax, cy - ay, cx - ax, cy + ay, cx + ax, cy) - round;
  if (sd > 0) return;
  const t = clamp((v - (cy - ay)) / (2 * ay));
  const col = mix3([1, 1, 1], [0.93, 0.93, 0.95], t);
  over(dst, col[0], col[1], col[2], 1);
}

/** Row of red equaliser bars centred on x = 0.5 at height cy. */
function drawWaveform(dst, u, v, cy, halfW, pitch, heights) {
  const n = heights.length;
  const start = 0.5 - ((n - 1) * pitch) / 2;
  for (let i = 0; i < n; i++) {
    const x = start + i * pitch;
    const h = heights[i];
    if (Math.abs(u - x) > halfW + 0.004 || Math.abs(v - cy) > h + 0.004) continue;
    const sd = sdRoundBox(u, v, x, cy, halfW, h, halfW);
    if (sd > 0) continue;
    const t = clamp((u - (start - halfW)) / (2 * halfW + (n - 1) * pitch));
    const k = 1 - Math.abs(t - 0.5) * 2;
    const col = mix3([0.95, 0.09, 0.09], [1.0, 0.46, 0.36], k * 0.85);
    over(dst, col[0], col[1], col[2], 1);
  }
}

/** Bold geometric "YTM" wordmark drawn from capsule strokes (Y and M white, T red). */
function drawWordmark(dst, u, v, top, bottom, stroke, gap) {
  const R = stroke / 2;
  const margin = 0.03;
  if (v < top - margin || v > bottom + margin) return;
  const wY = 0.145, wT = 0.145, wM = 0.185;
  const total = wY + wT + wM + 2 * gap;
  const x0 = 0.5 - total / 2;
  const xT = x0 + wY + gap;
  const xM = xT + wT + gap;
  if (u < x0 - margin || u > xM + wM + margin) return;

  const yTop = top + R;
  const yBot = bottom - R;
  const height = bottom - top;

  // Y
  const cxY = x0 + wY / 2;
  const join = top + height * 0.56;
  let d = Math.min(
    sdSegment(u, v, x0 + R, yTop, cxY, join),
    sdSegment(u, v, x0 + wY - R, yTop, cxY, join),
    sdSegment(u, v, cxY, join, cxY, yBot)
  );
  if (d <= R) over(dst, 1, 1, 1, 1);

  // T (red)
  const cxT = xT + wT / 2;
  d = Math.min(
    sdSegment(u, v, xT + R, yTop, xT + wT - R, yTop),
    sdSegment(u, v, cxT, yTop, cxT, yBot)
  );
  if (d <= R) {
    const t = clamp((v - top) / height);
    const c = mix3([1.0, 0.3, 0.24], [0.93, 0.075, 0.075], t);
    over(dst, c[0], c[1], c[2], 1);
  }

  // M
  const lx = xM + R, rx = xM + wM - R, mx = xM + wM / 2;
  const dip = top + height * 0.64;
  d = Math.min(
    sdSegment(u, v, lx, yTop, lx, yBot),
    sdSegment(u, v, rx, yTop, rx, yBot),
    sdSegment(u, v, lx, yTop, mx, dip),
    sdSegment(u, v, mx, dip, rx, yTop)
  );
  if (d <= R) over(dst, 1, 1, 1, 1);
}

// ---------------------------------------------------------------------------------------------
// Compositions
// ---------------------------------------------------------------------------------------------
function sample(dst, u, v, style) {
  if (style === 'logo') {
    drawBackground(dst, u, v, { half: 0.486, radius: 0.215, glow: 0.36, rim: 0.008 });
    drawDisc(dst, u, v, 0.5, 0.365, 0.19, 0.075);
    drawPlay(dst, u, v, 0.5, 0.365, 0.072, 0.075, 0.014);
    drawWaveform(dst, u, v, 0.635, 0.008, 0.035,
      [0.013, 0.023, 0.033, 0.022, 0.04, 0.027, 0.043, 0.026, 0.036, 0.022, 0.015]);
    drawWordmark(dst, u, v, 0.705, 0.845, 0.038, 0.03);
  } else if (style === 'legacy') {
    drawBackground(dst, u, v, { half: 0.48, radius: 0.22, glow: 0.36, rim: 0.008 });
    drawDisc(dst, u, v, 0.5, 0.435, 0.255, 0.06);
    drawPlay(dst, u, v, 0.5, 0.435, 0.098, 0.1, 0.019);
    drawWaveform(dst, u, v, 0.79, 0.019, 0.07,
      [0.024, 0.04, 0.058, 0.042, 0.062, 0.038, 0.026]);
  } else if (style === 'foreground') {
    // Adaptive icon foreground: 108dp canvas, artwork kept inside the central 66dp safe circle.
    drawDisc(dst, u, v, 0.5, 0.45, 0.195, 0.055);
    drawPlay(dst, u, v, 0.5, 0.45, 0.0735, 0.0765, 0.0145);
    drawWaveform(dst, u, v, 0.715, 0.018, 0.056,
      [0.02, 0.03, 0.042, 0.032, 0.046, 0.03, 0.02]);
  }
}

function render(size, style) {
  const ss = size >= 1000 ? 3 : 4;
  const png = new PNG({ width: size, height: size });
  const inv = 1 / (size * ss);
  const n = ss * ss;
  for (let py = 0; py < size; py++) {
    for (let px = 0; px < size; px++) {
      let sr = 0, sg = 0, sb = 0, sa = 0;
      for (let sy = 0; sy < ss; sy++) {
        const v = (py * ss + sy + 0.5) * inv;
        for (let sx = 0; sx < ss; sx++) {
          const u = (px * ss + sx + 0.5) * inv;
          const dst = [0, 0, 0, 0];
          sample(dst, u, v, style);
          const a = dst[3];
          if (a > 0) {
            sr += dst[0] * a;
            sg += dst[1] * a;
            sb += dst[2] * a;
            sa += a;
          }
        }
      }
      const idx = (py * size + px) * 4;
      if (sa > 1e-6) {
        png.data[idx] = Math.round(clamp(sr / sa) * 255);
        png.data[idx + 1] = Math.round(clamp(sg / sa) * 255);
        png.data[idx + 2] = Math.round(clamp(sb / sa) * 255);
        png.data[idx + 3] = Math.round(clamp(sa / n) * 255);
      } else {
        png.data[idx] = 0;
        png.data[idx + 1] = 0;
        png.data[idx + 2] = 0;
        png.data[idx + 3] = 0;
      }
    }
  }
  return PNG.sync.write(png, { colorType: 6 });
}

// ---------------------------------------------------------------------------------------------
// Output
// ---------------------------------------------------------------------------------------------
function write(file, buffer) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, buffer);
  console.log('wrote', path.relative(ROOT, file), buffer.length, 'bytes');
}

console.log('rendering showcase logo (1024px)…');
write(path.join(ASSETS, 'logo.png'), render(1024, 'logo'));

console.log('rendering app icon (512px)…');
write(path.join(ASSETS, 'icon.png'), render(512, 'legacy'));

const densities = [
  ['mdpi', 1],
  ['hdpi', 1.5],
  ['xhdpi', 2],
  ['xxhdpi', 3],
  ['xxxhdpi', 4],
];

for (const [name, scale] of densities) {
  const dir = path.join(RES, 'mipmap-' + name);
  write(path.join(dir, 'ic_launcher.png'), render(Math.round(48 * scale), 'legacy'));
}
for (const [name, scale] of densities) {
  const dir = path.join(RES, 'mipmap-' + name);
  write(path.join(dir, 'ic_launcher_foreground.png'), render(Math.round(108 * scale), 'foreground'));
}
console.log('done.');
