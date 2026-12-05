/**
 * Renders the ad's 3D props offline: a small SDF raymarcher with a procedural
 * studio environment, soft shadows and GGX-ish specular, written straight to
 * PNG (zlib + CRC are in Node, so there is no dependency to install).
 *
 * Run: `node tools/render-props.mjs [prop] [size]`
 *
 * The point is real volume: properly shaded chrome, gold enamel and glass with
 * actual highlights and environment reflections, so the props that fly through
 * the film are lit objects rather than flat emoji with a drop shadow.
 */
import { deflateSync } from "node:zlib";
import { writeFileSync, mkdirSync } from "node:fs";
import { Worker, isMainThread, parentPort, workerData } from "node:worker_threads";
import os from "node:os";

const SIZE = Number(process.argv[3] || 1000);
const SS = 2;
const W = SIZE * SS;
const H = SIZE * SS;

/* ---------- math ---------- */
const clamp = (x, a, b) => Math.min(b, Math.max(a, x));
const mix = (a, b, t) => a + (b - a) * t;
const smoothstep = (a, b, x) => {
  const t = clamp((x - a) / (b - a), 0, 1);
  return t * t * (3 - 2 * t);
};
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const add = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
const mul = (a, s) => [a[0] * s, a[1] * s, a[2] * s];
const len = (a) => Math.hypot(a[0], a[1], a[2]);
const norm = (a) => {
  const l = len(a) || 1;
  return [a[0] / l, a[1] / l, a[2] / l];
};
const reflect = (i, n) => sub(i, mul(n, 2 * dot(i, n)));

const rotY = (p, a) => {
  const c = Math.cos(a);
  const s = Math.sin(a);
  return [c * p[0] - s * p[2], p[1], s * p[0] + c * p[2]];
};
const rotX = (p, a) => {
  const c = Math.cos(a);
  const s = Math.sin(a);
  return [p[0], c * p[1] - s * p[2], s * p[1] + c * p[2]];
};
const rotZ = (p, a) => {
  const c = Math.cos(a);
  const s = Math.sin(a);
  return [c * p[0] - s * p[1], s * p[0] + c * p[1], p[2]];
};

/* ---------- primitives ---------- */
const sdSphere = (p, r) => len(p) - r;
function sdCapsule(p, a, b, r) {
  const pa = sub(p, a);
  const ba = sub(b, a);
  const h = clamp(dot(pa, ba) / dot(ba, ba), 0, 1);
  return len(sub(pa, mul(ba, h))) - r;
}
/** Cylinder along X with a rounded rim. */
function sdCylX(p, radius, halfLen, round) {
  const d = Math.hypot(p[1], p[2]) - radius + round;
  const w = Math.abs(p[0]) - halfLen + round;
  return Math.min(Math.max(d, w), 0) + Math.hypot(Math.max(d, 0), Math.max(w, 0)) - round;
}
function sdTorus(p, R, r) {
  const q = Math.hypot(p[0], p[2]) - R;
  return Math.hypot(q, p[1]) - r;
}
const dot2 = (a, b) => a[0] * b[0] + a[1] * b[1];
function sdPolygon2D(p, points) {
  let d = dot2(sub(p, points[0]), sub(p, points[0]));
  let s = 1;
  for (let i = 0, j = points.length - 1; i < points.length; j = i, i++) {
    const e = sub(points[j], points[i]);
    const w = sub(p, points[i]);
    const b = sub(w, mul(e, clamp(dot2(w, e) / dot2(e, e), 0, 1)));
    d = Math.min(d, dot2(b, b));
    const c1 = p[1] >= points[i][1];
    const c2 = p[1] < points[j][1];
    const c3 = e[0] * w[1] > e[1] * w[0];
    if ((c1 && c2 && c3) || (!c1 && !c2 && !c3)) s = -s;
  }
  return s * Math.sqrt(d);
}
function starPoints(spikes, outer, inner) {
  const pts = [];
  for (let i = 0; i < spikes * 2; i++) {
    const a = (i / (spikes * 2)) * Math.PI * 2 - Math.PI / 2;
    const r = i % 2 === 0 ? outer : inner;
    pts.push([Math.cos(a) * r, Math.sin(a) * r]);
  }
  return pts;
}
const STAR_POINTS = starPoints(5, 0.5, 0.205);

/* ---------- materials: 0 chrome, 1 gold enamel, 2 rubber, 3 glass ---------- */
const brass = [1.0, 0.63, 0.22];
const chrome = [0.96, 0.95, 0.93];
const rubber = [0.1, 0.09, 0.085];

const scene = {
  dumbbell(p) {
    let d = sdCapsule(p, [-0.52, 0, 0], [0.52, 0, 0], 0.06);
    let m = 0;
    for (const sx of [-1, 1]) {
      const plate = sdCylX([p[0] - sx * 0.6, p[1], p[2]], 0.31, 0.072, 0.036);
      if (plate < d) {
        d = plate;
        m = 1;
      }
      const collar = sdCylX([p[0] - sx * 0.455, p[1], p[2]], 0.112, 0.045, 0.018);
      if (collar < d) {
        d = collar;
        m = 1;
      }
    }
    const grip = sdCapsule(p, [-0.2, 0, 0], [0.2, 0, 0], 0.08);
    if (grip < d) {
      d = grip;
      m = 2;
    }
    return [d, m];
  },
  star(p) {
    const q = rotZ(rotX(p, -0.14), 0.08);
    const flat = sdPolygon2D([q[0], q[1]], STAR_POINTS);
    const w = Math.abs(q[2]) - 0.09;
    const d =
      Math.min(Math.max(flat, w), 0) +
      Math.hypot(Math.max(flat, 0), Math.max(w, 0)) -
      0.032;
    return [d, 1];
  },
  ring(p) {
    const q = rotX(rotY(p, 0.5), -0.55);
    return [sdTorus(q, 0.32, 0.108), 1];
  },
  orb(p) {
    return [sdSphere(p, 0.42), 3];
  },
};

/* ---------- environment ---------- */
function env(dir, mat) {
  const y = dir[1];
  const top = smoothstep(-0.4, 0.9, y);
  const base = mix(0.05, 0.62, top);
  const keyDir = norm([-0.55, 0.72, 0.42]);
  const key = Math.pow(Math.max(dot(dir, keyDir), 0), 18) * 2.9;
  const kickDir = norm([0.78, 0.22, -0.5]);
  const kick = Math.pow(Math.max(dot(dir, kickDir), 0), 9) * 1.5;
  const horizon = Math.exp(-Math.pow((y - 0.02) * 9, 2)) * 0.26;
  const lum = base + key + kick + horizon;
  if (mat === 1) return [lum * 1.06, lum * 0.74, lum * 0.4];
  if (mat === 3) return [lum * 1.0, lum * 0.9, lum * 0.84];
  return [lum * 1.02, lum, lum * 0.97];
}

const LIGHTS = [
  { dir: norm([-0.6, 0.75, 0.5]), color: [1.0, 0.96, 0.9], power: 3.0 },
  { dir: norm([0.72, 0.2, -0.35]), color: [1.0, 0.66, 0.34], power: 1.9 },
  { dir: norm([0.1, -0.55, 0.8]), color: [0.5, 0.56, 0.7], power: 0.65 },
];

function sceneMap(p, which) {
  return scene[which](p);
}

function getNormal(p, which) {
  const e = 0.0011;
  return norm([
    sceneMap([p[0] + e, p[1], p[2]], which)[0] - sceneMap([p[0] - e, p[1], p[2]], which)[0],
    sceneMap([p[0], p[1] + e, p[2]], which)[0] - sceneMap([p[0], p[1] - e, p[2]], which)[0],
    sceneMap([p[0], p[1], p[2] + e], which)[0] - sceneMap([p[0], p[1], p[2] - e], which)[0],
  ]);
}

function ambientOcclusion(p, n, which) {
  let occ = 0;
  let sca = 1;
  for (let i = 0; i < 4; i++) {
    const h = 0.025 + 0.11 * i;
    occ += (h - sceneMap(add(p, mul(n, h)), which)[0]) * sca;
    sca *= 0.7;
  }
  return clamp(1 - 2.4 * occ, 0, 1);
}

function softShadow(p, which) {
  const l = LIGHTS[0].dir;
  let res = 1;
  let t = 0.06;
  for (let i = 0; i < 20; i++) {
    const h = sceneMap(add(p, mul(l, t)), which)[0];
    res = Math.min(res, (8 * h) / t);
    t += clamp(h, 0.03, 0.22);
    if (res < 0.01 || t > 1.8) break;
  }
  return clamp(res, 0, 1);
}

function shade(p, rd, which) {
  const [, mat] = sceneMap(p, which);
  const n = getNormal(p, which);
  const view = mul(rd, -1);
  const fres = Math.pow(1 - clamp(dot(n, view), 0, 1), 4);
  const baseCol = mat === 1 ? brass : mat === 2 ? rubber : chrome;
  const rough = mat === 2 ? 0.5 : mat === 3 ? 0.06 : 0.14;
  const metal = mat === 3 ? 0.15 : 1;
  const refl = reflect(rd, n);
  const envCol = env(refl, mat);
  const occ = ambientOcclusion(p, n, which);
  const shadow = softShadow(p, which);

  let col = [0, 0, 0];
  const ndv = clamp(dot(n, view), 0, 1);

  if (mat === 1) {
    // Gold enamel: a lit body colour carries the flat faces, while the bevels
    // pick up the mirrored environment - that contrast is what reads as metal
    // instead of a dark plate with a gold rim.
    let body = [0, 0, 0];
    for (const L of LIGHTS) {
      const ndl = clamp(dot(n, L.dir), 0, 1);
      const sh = L === LIGHTS[0] ? shadow : 1;
      body = add(body, mul(L.color, L.power * (ndl * 0.34 + 0.12) * sh * 0.5));
    }
    body = [body[0] * brass[0], body[1] * brass[1], body[2] * brass[2]];
    col = add(col, body);
    col = add(col, mul(envCol, 0.3 + 0.9 * fres));
  } else {
    const diffuseGain = mat === 3 ? 0.14 : (1 - metal) * 0.5;
    for (const L of LIGHTS) {
      const ndl = clamp(dot(n, L.dir), 0, 1);
      const sh = L === LIGHTS[0] ? shadow : 1;
      col = add(col, mul(L.color, L.power * ndl * sh * diffuseGain));
    }
    col = [col[0] * baseCol[0], col[1] * baseCol[1], col[2] * baseCol[2]];
    const envWeight = metal * (0.52 + 0.48 * fres);
    col = add(col, mul(envCol, envWeight * (1 - rough * 0.6)));
  }

  if (mat === 3) {
    col = add(col, mul(envCol, 0.55 + 0.75 * fres));
    // A warm core so the gem glows from inside instead of reading as a grey ball.
    const core = Math.pow(clamp(1 - fres, 0, 1), 3) * 0.5;
    col = add(col, [core * 1.0, core * 0.62, core * 0.3]);
    col = [col[0], col[1] * 0.97, col[2] * 0.9];
  }

  for (const L of LIGHTS) {
    const h = norm(add(L.dir, view));
    const spec = Math.pow(Math.max(dot(n, h), 0), mix(6, 220, 1 - rough));
    col = add(col, mul(L.color, spec * L.power * (mat === 2 ? 0.2 : 0.85)));
  }

  const rim = Math.pow(1 - clamp(dot(n, view), 0, 1), 3);
  col = add(col, [rim * 0.2, rim * 0.15, rim * 0.1]);
  const topRim = Math.pow(clamp(n[1], 0, 1), 2.4) * 0.26;
  col = add(col, [topRim * 0.85, topRim * 0.72, topRim * 0.55]);

  col = mul(col, occ);
  const tone = (x) => 1 - Math.exp(-x * 1.45);
  return [tone(col[0]), tone(col[1]), tone(col[2])];
}

/* ---------- march ---------- */
// Per-prop camera pull-back: the dumbbell is wide, the rest are compact.
const CAM_Z = { dumbbell: 3.75, star: 2.85, ring: 2.85, orb: 2.85 };
const FOV = 0.5;
const BOUND = 0.98;

function march(which, sx, sy, width, height) {
  const CAM = [0, 0.05, CAM_Z[which]];
  // Camera sits on +Z and looks at the origin, so the view axis is -Z.
  const dir = norm([(sx / width - 0.5) * 2 * FOV, -(sy / height - 0.5) * 2 * FOV, -1.6]);
  // Analytic bounding-sphere reject: most pixels are empty and cost nothing.
  const b = dot(CAM, dir);
  const c = dot(CAM, CAM) - BOUND * BOUND;
  const disc = b * b - c;
  if (disc < 0) return [0, 0, 0, 0];
  const root = Math.sqrt(disc);
  let t = Math.max(0.2, -b - root);
  const tEnd = -b + root;
  const dbg = process.env.PROP_DEBUG && sx === W / 2 && sy === H / 2;
  for (let i = 0; i < 110; i++) {
    const p = add(CAM, mul(dir, t));
    const d = sceneMap(p, which)[0];
    if (dbg && i < 8) console.log("   step", i, t.toFixed(3), d.toFixed(4), p.map((v) => v.toFixed(3)));
    if (d < 0.0007) {
      const [r, g, bl] = shade(p, dir, which);
      return [r, g, bl, 1];
    }
    t += d * 0.9;
    if (t > tEnd) break;
  }
  return [0, 0, 0, 0];
}

/* ---------- PNG ---------- */
let CRC_TABLE = null;
function crc32(buf) {
  if (!CRC_TABLE) {
    CRC_TABLE = new Int32Array(256);
    for (let n = 0; n < 256; n++) {
      let c = n;
      for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
      CRC_TABLE[n] = c;
    }
  }
  let crc = -1;
  for (let i = 0; i < buf.length; i++) crc = (crc >>> 8) ^ CRC_TABLE[(crc ^ buf[i]) & 0xff];
  return (crc ^ -1) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type, "ascii"), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, crc]);
}
function encodePNG(width, height, rgba) {
  const stride = width * 4 + 1;
  const raw = Buffer.alloc(stride * height);
  for (let y = 0; y < height; y++) {
    rgba.copy(raw, y * stride + 1, y * width * 4, (y + 1) * width * 4);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk("IHDR", ihdr),
    chunk("IDAT", deflateSync(raw, { level: 9 })),
    chunk("IEND", Buffer.alloc(0)),
  ]);
}

/* ---------- worker / main ---------- */
function renderBand(which, y0, y1, width, height) {
  const band = new Float32Array((y1 - y0) * width * 4);
  for (let y = y0; y < y1; y++) {
    for (let x = 0; x < W; x++) {
      const px = march(which, x + 0.5, y + 0.5, width, height);
      const i = ((y - y0) * width + x) * 4;
      band[i] = px[0];
      band[i + 1] = px[1];
      band[i + 2] = px[2];
      band[i + 3] = px[3];
    }
  }
  return band;
}

async function renderProp(name, outFile) {
  const workers = Math.min(os.cpus().length, 16);
  const rowsPer = Math.ceil(H / workers);
  const bands = new Array(workers);
  await Promise.all(
    Array.from({ length: workers }, (_, i) => {
      const y0 = i * rowsPer;
      const y1 = Math.min(H, y0 + rowsPer);
      return new Promise((resolve, reject) => {
        const w = new Worker(new URL(import.meta.url), {
          // Workers do not inherit argv, so the resolution travels in workerData.
          workerData: { which: name, y0, y1, width: W, height: H },
        });
        w.once("message", (data) => {
          bands[i] = data;
          resolve();
        });
        w.once("error", reject);
      });
    }),
  );

  const hi = new Float32Array(W * H * 4);
  bands.forEach((band, i) => hi.set(band, i * rowsPer * W * 4));

  let hits = 0;
  for (let i = 3; i < hi.length; i += 4) if (hi[i] > 0) hits++;
  const out = Buffer.alloc(SIZE * SIZE * 4);
  if (process.env.PROP_DEBUG) {
    console.log("  hits:", hits, "center:", march(name, W / 2, H / 2, W, H), {
      W,
      H,
    });
  }
  const n = SS * SS;
  for (let y = 0; y < SIZE; y++) {
    for (let x = 0; x < SIZE; x++) {
      let r = 0, g = 0, b = 0, a = 0;
      for (let dy = 0; dy < SS; dy++) {
        for (let dx = 0; dx < SS; dx++) {
          const i = ((y * SS + dy) * W + x * SS + dx) * 4;
          r += hi[i];
          g += hi[i + 1];
          b += hi[i + 2];
          a += hi[i + 3];
        }
      }
      const alpha = a / n;
      const o = (y * SIZE + x) * 4;
      const un = (v) => (alpha > 0.001 ? Math.round(255 * clamp(v / n / alpha, 0, 1) * alpha) : 0);
      out[o] = un(r);
      out[o + 1] = un(g);
      out[o + 2] = un(b);
      out[o + 3] = Math.round(255 * alpha);
    }
  }
  writeFileSync(outFile, encodePNG(SIZE, SIZE, out));
  console.log("wrote", outFile);
}

if (!isMainThread) {
  parentPort.postMessage(
    renderBand(
      workerData.which,
      workerData.y0,
      workerData.y1,
      workerData.width,
      workerData.height,
    ),
  );
} else {
  mkdirSync("public/props", { recursive: true });
  const only = process.argv[2];
  const names = Object.keys(scene).filter((n) => !only || n === only);
  for (const name of names) {
    const t0 = Date.now();
    await renderProp(name, `public/props/${name}.png`);
    console.log(`  ${name} in ${((Date.now() - t0) / 1000).toFixed(1)}s`);
  }
}
