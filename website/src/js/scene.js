/* The 3D story of the home page. Everything is drawn in code; the only pictures are the app's own screens.

   Scrolling is the clock: the place on the page gives a "beat" (0 = the first chapter, 1.5 = half way from the second to
   the third), and every pose is worked out from it. Only the cards come in by themselves, once, when the page opens. After
   that nothing moves without the scroll or the pointer, and nothing is drawn while nothing changes.

   Places are parts of the window, so that they fit every shape: x and y go from -1 to 1, and size is the part of the
   height that a thing takes. */
import * as T from './three/three.module.min.js';
import { bankCard, passCard, cashCard, CARD_W } from './cards.js';
import { makePhone, SCREEN_W, SCREEN_H } from './phone.js';
import { room } from './room.js';
import { widgets } from './widgets.js';

const clamp = (x, a = 0, b = 1) => Math.min(Math.max(x, a), b);
const mix = (a, b, t) => a + (b - a) * t;
const smooth = (t) => { t = clamp(t); return t * t * t * (t * (t * 6 - 15) + 10); };
const part = (x, a, b) => smooth((x - a) / (b - a));
/** Goes a little too far and comes back, as a thing with weight does. */
const throwIt = (t) => { t = clamp(t); const c = 1.35 * 1.525; return t < 0.5 ? (Math.pow(2 * t, 2) * ((c + 1) * 2 * t - c)) / 2 : (Math.pow(2 * t - 2, 2) * ((c + 1) * (t * 2 - 2) + c) + 2) / 2; };
const lerp = (a, b, t) => a.map((v, i) => mix(v, b[i], t));
const TURN = Math.PI * 2;

/* Places in the pictures of docs/images/site, in pixels: left, top, right, bottom and the radius of the corners. If a
   picture changes, check these. */
const px = (l, t, r, b, c = 60) => [l / 1080, t / 2340, r / 1080, b / 2340, c / 1080];
/** The front account card on Home. The three cards of the story land there. */
const DOCK = px(108, 695, 972, 1240);
/* What leaves the screen in each chapter, and where it goes on a wide window and on a phone. */
const FLY = {
  2: [{ from: px(60, 1384, 1020, 1996), wide: [0.4, -0.6, 1.2, 0.05, -0.2, 0.03, 1.22], tall: [0.3, -0.62, 0.9, 0, -0.1, 0.02, 1.12] }],
  3: [{ from: px(96, 541, 984, 1237), wide: [-0.5, 0.42, 1.2, 0, 0.2, 0.04, 1.3], tall: [-0.55, 0.35, 0.9, 0, 0.15, 0.04, 1.2] }],
  4: [{ from: px(60, 312, 1020, 1792), shade: 0.35, wide: [0.42, -0.3, 1.25, 1.02, -0.16, -0.16, 0.56], tall: [0, 0.5, 0.95, 0.85, 0, -0.04, 0.7] }],
  5: [
    { from: px(60, 790, 1020, 995), wide: [-3.35, 0.95, 0.7, 0, 0.42, 0.07, 1.62], tall: [-0.72, 1.55, 1.1, 0, 0.2, 0.05, 1.02] },
    { from: px(60, 995, 1020, 1199), wide: [3.3, 0.35, 1.0, 0, -0.42, -0.05, 1.62], tall: [0.75, 0.62, 1.3, 0, -0.2, -0.04, 1.02] },
    { from: px(60, 1199, 1020, 1427), wide: [-3.1, -0.75, 1.2, 0, 0.36, -0.06, 1.62], tall: [-0.7, -0.5, 1.4, 0, 0.2, -0.05, 1.02] },
    { from: px(60, 312, 522, 718), wide: [3.2, 1.62, -0.3, 0, -0.3, 0.1, 1.5], tall: [-0.95, -1.62, 0.9, 0, 0.2, 0.08, 1.05] },
    { from: px(558, 312, 1020, 718), wide: [3.15, -1.15, 0.5, 0, -0.34, 0.08, 1.5], tall: [0.95, -1.75, 1.1, 0, -0.2, -0.07, 1.05] },
  ],
  6: [{ from: px(60, 276, 1020, 1250), wide: [0, 0.5, 1.1, -0.04, 0, 0, 1.22], tall: [0, 0.95, 0.9, 0, 0, 0, 1.12] }],
};
const ORDER = ['hero', 'how', 'balance', 'voice', 'plan', 'split', 'reports', 'privacy', 'download'];
const SHOWN = ['home', 'home', 'home', 'voice', 'plan', 'people', 'report', 'report', 'home'];

/* ---------- Poses: x y z, turns x y z, size ---------- */
const WIDE = {
  // Bank, wallet, cash.
  hero: [[0.33, 0.47, -0.8, -0.28, -0.42, 0.13, 0.31], [0.6, -0.03, 0.6, -0.3, -0.46, 0.09, 0.29], [0.29, -0.52, -0.2, -0.33, -0.4, 0.14, 0.31]],
  how: [[[-0.62, 0.24, 0.2, -0.22, 0.42, 0.06, 0.31], [0.0, 0.31, -0.6, -0.2, 0.0, -0.03, 0.31], [0.63, 0.22, 0.2, -0.22, -0.42, -0.06, 0.31]],
        [[-0.6, 0.18, 0.5, -0.1, 0.2, 0.03, 0.32], [0.0, 0.23, 0.1, -0.1, 0.0, 0.02, 0.32], [0.61, 0.16, 0.5, -0.1, -0.2, -0.03, 0.32]]],
  2: [[-0.47, -0.07, 0, 0.05, 0.52, -0.05, 0.81], [-0.43, -0.07, 0.3, 0.03, 0.34, -0.03, 0.81]],
  3: [[0.47, -0.07, 0, -0.05, -0.55, 0.06, 0.81], [0.43, -0.07, 0.3, -0.03, -0.36, 0.03, 0.81]],
  4: [[0.3, -0.62, 1.0, -1.16, 0.0, 0.42, 1.5], [0.24, -0.5, 1.9, -1.1, 0.0, 0.24, 1.5]],
  5: [[0, 0.16, 0, 0.06, -0.24, 0, 0.63], [0, 0.16, 0.3, 0.03, 0.2, 0, 0.63]],
  6: [[0, -0.45, 0.4, -0.06, -0.1, 0, 0.76], [0, -0.43, 0.6, -0.04, 0.1, 0, 0.76]],
  7: [[-0.48, 0, 0, 0.02, Math.PI + 0.5, 0.05, 0.84], [-0.46, 0, 0.2, 0, Math.PI + 0.22, 0.02, 0.84]],
  8: [[0.46, -0.03, 0.2, 0.03, -0.32, 0.03, 0.8], [0.46, -0.03, 0.2, 0.03, -0.32, 0.03, 0.8]],
  row: [[-0.4, -0.34, -1.2, 0, 0.3, 0.05, 0.68], [0.4, -0.34, -1.2, 0, -0.3, -0.05, 0.68], [-0.8, -0.44, -2.6, 0, 0.5, 0.1, 0.7], [0.8, -0.44, -2.6, 0, -0.5, -0.1, 0.7]],
};
/* On a phone x still changes sides. y and size come from the room that the text leaves. */
const TALL = {
  // For the cards, y and size are parts of the room above the text.
  hero: [[-0.3, 0.3, -0.7, -0.26, -0.36, 0.12, 0.33], [0.32, 0, 0.4, -0.28, -0.4, 0.08, 0.32], [-0.3, -0.3, -0.2, -0.3, -0.36, 0.13, 0.32]],
  how: [[[-0.26, 0.33, 0, -0.2, 0.42, 0.1, 0.29], [0.26, 0, 0.1, -0.2, -0.36, -0.08, 0.29], [-0.22, -0.33, 0.2, -0.2, 0.4, 0.08, 0.29]],
        [[-0.16, 0.335, 0.1, -0.12, 0.2, 0.05, 0.3], [0.16, 0, 0.2, -0.12, -0.18, -0.04, 0.3], [-0.12, -0.335, 0.3, -0.12, 0.2, 0.04, 0.3]]],
  2: [[-0.34, 0, 0, 0.05, 0.5, -0.07, 1], [-0.24, 0, 0.2, 0.03, 0.32, -0.04, 1]],
  3: [[0.36, 0, 0, -0.05, -0.52, 0.08, 1], [0.26, 0, 0.2, -0.03, -0.34, 0.04, 1]],
  4: [[0.1, -0.24, 0.4, -1.02, 0, 0.34, 1.35], [0.04, -0.14, 0.8, -0.96, 0, 0.2, 1.35]],
  5: [[0, 0, 0, 0.06, -0.2, 0, 0.94], [0, 0, 0.2, 0.03, 0.16, 0, 0.94]],
  6: [[0, 0, 0.3, -0.05, -0.1, 0, 0.98], [0, 0, 0.5, -0.03, 0.1, 0, 0.98]],
  7: [[-0.3, 0, 0, 0.02, Math.PI + 0.45, 0.07, 1], [-0.22, 0, 0.2, 0, Math.PI + 0.24, 0.03, 1]],
  8: [[0.26, 0, 0, 0.03, -0.3, 0.05, 0.96], [0.26, 0, 0, 0.03, -0.3, 0.05, 0.96]],
  row: [[-0.62, 0, -1.4, 0, 0.35, 0.08, 0.8], [0.62, 0, -1.4, 0, -0.35, -0.08, 0.8], [-1.1, 0, -3, 0, 0.5, 0.14, 0.76], [1.1, 0, -3, 0, -0.5, -0.14, 0.76]],
};
/* How it gets from one chapter to the next. No two are alike. bow: the arc, at its highest in the middle. spin: whole
   turns on the way. bank: how it leans into the curve. */
const WAY = {
  1: { from: [-1.7, -1.5, 1.5, 0.9, -1.2, -1.3, 0.84], bow: [0, 0.35, 0], spin: [0, 0, 0], bank: -0.35 },      // swings up from below, left
  2: { bow: [0, 0.3, -2.6], spin: [0, 1, 0], bank: -0.6 },                                                       // over the page to the right, one full turn
  3: { bow: [-0.55, 0.1, -1.5], spin: [0, 0, 0], bank: 0.7 },                                                    // swings out left and falls on its back
  4: { bow: [-0.45, 0.1, -2.6], spin: [-1, 0, 0], bank: 0.5 },                                                   // a somersault towards the reader
  5: { bow: [0, -0.2, -0.8], spin: [0, 0, 1], bank: 0 },                                                         // far away and round like a wheel, comes back as five
  6: { bow: [0.62, -0.12, 0.5], spin: [0, 0, 0], bank: 0.9 },                                                    // out right, dives under the text, shows its back
};

/** Lets the page draw a picture between two pieces of work. */
const breath = () => new Promise((go) => { const c = new MessageChannel(); requestAnimationFrame(() => { c.port1.onmessage = go; c.port2.postMessage(0); }); });

export async function start(stage, film, still) {
  const canvas = stage.querySelector('canvas'), root = document.documentElement;
  const renderer = new T.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: 'high-performance' });
  renderer.debug.checkShaderErrors = false; // only prints, and makes the start slower
  renderer.toneMapping = T.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.05;
  const FAR = 14, HH = FAR * Math.tan((13 * Math.PI) / 180);
  const scene = new T.Scene(), camera = new T.PerspectiveCamera(26, 1, 0.5, 60), rig = new T.Group();
  camera.position.z = FAR;
  scene.add(rig);
  // Two lights from behind draw the edges of dark things on a dark page.
  const key = new T.DirectionalLight(0xffffff, 1.6), rims = [new T.DirectionalLight(0xffffff, 3), new T.DirectionalLight(0xffffff, 2)];
  key.position.set(-4, 6, 8); rims[0].position.set(7, 2, -4); rims[1].position.set(-7, 4, -5);
  scene.add(key, ...rims);

  const aniso = Math.min(renderer.capabilities.getMaxAnisotropy(), 8);
  let cards = [], phone, twins = [];

  /* The screens, made smaller once. They are the same files as the pictures in the page. */
  const pictures = {}, want = new Set(SHOWN);
  const small = () => innerWidth <= 860;
  async function load(name) {
    const file = await fetch(`img/site/${name}.png`);
    if (!file.ok) throw new Error(`${file.status} for ${name}`);
    const wide = small() ? 540 : 900;
    // Read, made smaller and turned over beside the page's own work, so that scrolling does not wait for it.
    const t = new T.Texture(await createImageBitmap(await file.blob(), { resizeWidth: wide, resizeHeight: Math.round((wide * SCREEN_H) / SCREEN_W), resizeQuality: 'high', imageOrientation: 'flipY' }));
    t.flipY = false; t.needsUpdate = true; t.anisotropy = aniso;
    t.colorSpace = T.NoColorSpace; // drawn as it is, see phone.js
    pictures[name] = t;
    renderer.initTexture(t);
    redraw();
  }

  const chapters = ORDER.map((id) => document.getElementById(id)), copies = chapters.map((c) => c.querySelector('.copy')), lay = widgets();

  // ---------- Where things are on the page ----------
  const sheet = document.getElementById('sheet');
  let W = 1, H = 1, HW = 1, P = WIDE, tops = [], ends = [], rooms = [], sheetTop = 0, sheetEnd = 0, quality = 1;
  function measure() {
    W = stage.clientWidth; H = stage.clientHeight; HW = (HH * W) / H;
    const y = scrollY;
    P = small() ? TALL : WIDE;
    tops = chapters.map((c) => c.getBoundingClientRect().top + y);
    ends = chapters.map((c, i) => tops[i] + c.offsetHeight - H);
    const r = sheet.getBoundingClientRect();
    sheetTop = r.top + y; sheetEnd = r.bottom + y;
    copies.forEach((c) => { c.style.transform = ''; });
    // The room that the text leaves on a phone, above it or below it: middle and height, as parts of the window.
    const boxes = copies.map((c) => { const kids = [...c.children]; return [Math.min(...kids.map((e) => e.offsetTop)), Math.max(...kids.map((e) => e.offsetTop + e.offsetHeight))]; });
    rooms = boxes.map(([a, b], i) => {
      const above = chapters[i].dataset.low !== 'top', from = above ? 62 : b + 6, to = above ? a - 8 : H - 8;
      return { y: 1 - (from + to) / H, k: Math.max(to - from, 150) / H };
    });
    camera.aspect = W / H;
    camera.updateProjectionMatrix();
    renderer.setPixelRatio(Math.min(devicePixelRatio, small() ? 2 : 1.75) * quality);
    renderer.setSize(W, H, false);
    redraw();
  }

  /** The chapter and how far it has gone. A chapter holds still for 0.75 of a screen; then the next one takes over. */
  const HOLD = 0.75;
  function beatAt(y) {
    for (let i = tops.length - 1; i >= 0; i--) {
      if (y + 1.5 < tops[i] && i) continue; // the browser rounds the place
      if (i === tops.length - 1) return { at: i, held: 0 };
      const held = clamp((y - tops[i]) / (H * HOLD)), left = Math.max(tops[i + 1] - tops[i] - H * HOLD, 1);
      return { at: i + clamp((y - tops[i] - H * HOLD) / left), held };
    }
    return { at: 0, held: 0 };
  }

  // ---------- Drawing ----------
  /** From parts of the window to places in the scene. */
  const real = (p, tall = 4.36) => [p[0] * HW, p[1] * HH, p[2], p[3], p[4], p[5], (p[6] * HH * 2) / tall];
  const put = (o, p) => { o.position.set(p[0], p[1], p[2]); o.rotation.set(p[3], p[4], p[5]); o.scale.setScalar(p[6]); };
  /** On a phone the place comes from the room beside the text. */
  const place = (i, end) => { const p = P[i][end].slice(); if (P === TALL) { p[1] = rooms[i].y + p[1] * rooms[i].k * 2; p[6] *= rooms[i].k * 0.96; } return p; };
  const dock = new T.Matrix4(), free = new T.Matrix4(), A = new T.Vector3(), Q = new T.Quaternion(), S = new T.Vector3(), A2 = new T.Vector3(), Q2 = new T.Quaternion(), S2 = new T.Vector3(), E = new T.Euler();
  /** The same for a card, whose y and size are parts of that room. */
  const spot = (p, i) => (P === TALL ? [p[0], rooms[i].y + p[1] * rooms[i].k * 2, p[2], p[3], p[4], p[5], p[6] * rooms[i].k] : p.slice());

  function drawPhone(i, f, held, back) {
    let p = null;
    if (i === 7) { // leaves upwards, away from the headline that comes from below, and comes back from the right after it
      const away = part((f * (tops[8] - tops[7] - H * HOLD)) / H, 0, 0.4); // gone before the first headline of the flat part comes
      p = back > 0 ? lerp([1.7, -0.7, 1.4, 0.5, -2.4, 0.9, P[8][0][6] * (P === TALL ? rooms[8].k : 1)], place(8, 0), throwIt(back)) : lerp(place(7, 1).map((v, k) => (f > 0 || k < 0 ? v : mix(place(7, 0)[k], v, held))), [-0.9, 2.2, 1.5, 0.6, Math.PI + 1.4, -0.7, P[7][1][6] * (P === TALL ? rooms[7].k : 1)], away);
      if (back <= 0 && away >= 1) p = null;
    } else if (i === 8) p = place(8, 0);
    else if (i > 0 && (i > 1 || f > 0)) {
      const w = WAY[i], a = i === 1 ? w.from.slice() : f > 0 ? place(i, 1) : lerp(place(i, 0), place(i, 1), held), t = f > 0 ? throwIt(f) : 0, hill = Math.sin(clamp(f) * Math.PI);
      if (i === 1 && P === TALL) a[6] = rooms[2].k;
      p = f > 0 ? lerp(a, place(i + 1, 0), t) : a;
      if (f > 0) {
        const turn = smooth(f) * TURN;
        p[0] += w.bow[0] * hill; p[1] += w.bow[1] * hill * (P === TALL ? 0.6 : 1); p[2] += w.bow[2] * hill;
        p[3] += w.spin[0] * turn; p[4] += w.spin[1] * turn; p[5] += w.spin[2] * turn + w.bank * hill;
      }
    }
    phone.group.visible = !!p;
    if (!p) return null;
    put(phone.group, real(p));
    phone.group.updateMatrix();
    return p;
  }

  function pose(b, held, intro) {
    const i = Math.min(Math.floor(b + 1e-6), 8), f = Math.max(b - i, 0);
    // The last change happens behind the flat part. It plays while that part leaves the screen.
    const back = i === 8 ? 1 : i === 7 ? clamp(1 - ((1 - f) * (tops[8] - tops[7] - H * HOLD)) / (H * 0.95)) : 0;
    const p = drawPhone(i, f, held, back);

    // The screen moves on to the next picture while the phone turns.
    const a = SHOWN[i], z = SHOWN[Math.min(i + 1, 8)];
    phone.show(pictures[a], pictures[z], part(f, 0.3, 0.7));
    const chap = f > 0.5 ? i + 1 : i, up = !FLY[chap] ? 0 : f > 0.5 ? part(f, 0.74, 1) : chap === 2 && f === 0 ? part(held, 0, 0.5) : 1 - part(f, 0, 0.26);
    phone.fly((FLY[chap] || []).map((o, k) => ({ from: o.from, to: P === TALL ? o.tall : o.wide, shade: o.shade || 1, up: chap === 2 && f > 0.5 ? 0 : clamp(up * 1.35 - k * 0.07) })), pictures[SHOWN[Math.min(chap, 8)]]);
    phone.cover(DOCK, i === 1 && pictures.home ? part(f, 0.9, 0.96) : 0);
    if (p) phone.glint(((p[4] + Math.PI) % TURN + TURN) % TURN - Math.PI, Math.sin(f * Math.PI));
    phone.lock(i > 5);
    phone.seal(i === 7 ? held : i < 7 ? 0 : 1);

    // Reports: four more phones come out from behind the first and close again like a fan.
    const open = i === 5 ? part(f, 0.52, 1) : i === 6 ? 1 - part(f, 0, 0.34) : 0;
    twins.forEach((t, k) => {
      t.group.visible = open > 0.002 && !!p;
      if (!t.group.visible) return;
      const own = P.row[k].slice(), sway = i === 6 ? (held - 0.5) * 0.12 : 0;
      if (P === TALL) { own[1] = rooms[6].y; own[6] *= rooms[6].k; }
      const from = p.slice(); from[2] -= 0.3 + k * 0.12;
      own[4] += sway; own[0] -= sway * 0.4;
      const late = throwIt(clamp(open * 1.25 - (k > 1 ? 0.25 : 0)));
      put(t.group, real(lerp(from, own, late)));
      t.show(pictures[['plan', 'people', 'home', 'voice'][k]], k > 1 ? 0.6 : 0.82);
    });

    // The cards: beside the first text, in a row across the page, then one deck that lands on Home. At the end they come round the phone and stay behind it.
    const swirl = i === 0 ? smooth(f) : 0;
    cards.forEach((card, k) => {
      let c = null;
      if (i === 0) {
        c = spot(P.hero[k], 0);
        c[1] += held * 0.05; c[2] += held * 0.5; c[4] += held * 0.35;
        if (intro < 1) c = lerp([[2.0, 1.4, 3, 1.5, 2.6, 1.2, c[6]], [1.9, -1.8, 5, -1.4, -2.4, -1.5, c[6]], [-2.1, -1.5, 4, 1.2, 2.8, 1.4, c[6]]][k], c, 1 - (1 - clamp(intro * 1.25 - k * 0.1)) ** 4);
        if (f > 0) {
          const round = Math.sin(f * Math.PI);
          c = lerp(c, spot(P.how[0][k], 1), throwIt(clamp(f * 1.2 - k * 0.09)));
          c[0] += round * [0.3, -0.7, -0.35][k]; c[1] += round * [-0.25, -0.15, 0.45][k]; c[2] += Math.sqrt(round) * [-3, 0, 2.2][k]; c[4] += swirl * TURN; c[5] += round * 0.5; // all the same way round, so that they never cut through each other
        }
      } else if (i === 1) {
        c = lerp(spot(P.how[0][k], 1), spot(P.how[1][k], 1), smooth(held));
        if (f > 0) c = lerp(c, [mix(c[0], -0.2, 0.75), c[1] * 0.4 + 0.12, 0.6 - k * 0.16, -0.3, -0.34, -0.12, c[6]], part(f, 0, 0.42));
      } else if (back > 0) {
        const turn = 3.6 + k + (1 - back) * 3.5, tall = P === TALL, c0 = place(8, 0);
        c = [c0[0] + Math.cos(turn) * (tall ? 0.5 : 0.31), c0[1] - Math.sin(turn) * (tall ? 0.22 : 0.5), Math.sin(turn) * (tall ? 1.4 : 2.4), -0.12, Math.cos(turn) * -0.7, 0.12 * (k - 1), (tall ? 0.13 : 0.21) * mix(0.7, 1, back)];
      }
      card.visible = !!c && c[6] > 0.002;
      if (!card.visible) return;
      put(card, real(c, 2));
      if (i === 1 && f > 0 && p) { // into the place of the front card on Home
        const t = part(f, 0.3, 0.95);
        card.visible = t < (k ? 0.75 : 0.999); // the others are behind the front one by then
        card.updateMatrix(); free.copy(card.matrix);
        const w = (DOCK[2] - DOCK[0]) * SCREEN_W;
        dock.makeTranslation(((DOCK[0] + DOCK[2]) / 2 - 0.5) * SCREEN_W, (0.5 - (DOCK[1] + DOCK[3]) / 2) * SCREEN_H, phone.front + 0.02 - k * 0.012).scale(S.set(w / CARD_W, w / CARD_W, 0.35)).premultiply(phone.group.matrix);
        free.decompose(A, Q, S); dock.decompose(A2, Q2, S2);
        card.position.copy(A.lerp(A2, t)); card.quaternion.copy(Q.slerp(Q2, t)); card.scale.copy(S.lerp(S2, t));
        card.position.z += Math.sin(t * Math.PI) * 0.9; // over the edge of the phone, not through it
        card.quaternion.multiply(Q.setFromEuler(E.set(0, Math.sin(t * Math.PI) * -0.45, 0)));
      }
    });

    // The light gets low while the phone has its back to you.
    const dark = i === 7 ? 1 - back : i === 6 ? smooth(f) : 0, day = root.dataset.theme === 'light';
    scene.environmentIntensity = mix(day ? 1.25 : 1, day ? 1 : 0.8, dark);
    key.intensity = mix(day ? 2.2 : 1.6, 0.7, dark);
  }

  // ---------- The text of the chapters ----------
  function drawText(b, y) {
    copies.forEach((copy, i) => {
      const d = b - i, here = i === 8 ? y > tops[8] - H * 0.4 : i === 7 && b > 7 ? y < tops[7] + H * (HOLD + 0.1) : d > -0.2 && d < 0.12;
      if (copy.here !== here) { copy.here = here; copy.classList.toggle('here', here); if (here) setTimeout(() => copy.classList.add('seen'), 500); }
      // It stays in its place although the page moves on.
      const stay = Math.abs(d) >= 1 || i === 8 ? 0 : y < tops[i] ? y - tops[i] : y > ends[i] ? y - ends[i] : 0;
      if (copy.stay !== stay) { copy.stay = stay; copy.style.transform = stay ? `translate3d(0,${stay.toFixed(1)}px,0)` : ''; }
    });
  }

  let dirty = true, running = false, ended = false, last = 0, at = -1, held = 0, born = 0, slow = 0;
  const aim = { x: 0, y: 0 }, turn = { x: 0, y: 0 };
  function redraw() { dirty = true; wake(); }
  function wake() { if (!running && !ended && !document.hidden) { running = true; last = performance.now(); requestAnimationFrame(frame); } }

  function frame(now) {
    try { step(now); } catch (e) { console.warn('3D is off:', e); running = true; stop(); }
  }
  function step(now) {
    if (ended) return;
    const dt = clamp(now - last, 0, 60); // the first time can lie before the call
    last = now;
    const y = scrollY;
    const goal = beatAt(y), was = at, wasHeld = held;
    // A mouse wheel moves in steps. This follows within about a tenth of a second, and a long jump goes straight there.
    const k = at < 0 || Math.abs(goal.at + goal.held * 0.4 - at - held * 0.4) > 1.2 ? 1 : 1 - Math.exp(-dt / 75);
    at = Math.abs(goal.at - at) < 0.0004 ? goal.at : mix(at, goal.at, k);
    // The hold belongs to one chapter. In between, the one that ends is held to its end.
    const hold = Math.floor(goal.at + 1e-6) === Math.floor(at + 1e-6) ? goal.held : goal.at > at ? 1 : 0;
    held = Math.floor(was + 1e-6) !== Math.floor(at + 1e-6) ? hold : Math.abs(hold - held) < 0.0008 ? hold : mix(held, hold, k);
    const moved = at !== was || held !== wasHeld, there = at === goal.at && held === hold;

    turn.x = mix(turn.x, aim.x, 1 - Math.exp(-dt / 140)); turn.y = mix(turn.y, aim.y, 1 - Math.exp(-dt / 140));
    const calmed = Math.abs(turn.x - aim.x) + Math.abs(turn.y - aim.y) < 0.002;
    if (!born && ready) born = now;
    const intro = scrollY > H * 0.3 && at > 0.2 ? 1 : born ? clamp((now - born) / 1500) : 0;

    lay(H);
    drawText(at, y);
    // Behind the flat part and after the end nothing of the scene is seen.
    const hidden = (y >= sheetTop + H * 0.25 && y + H <= sheetEnd - 20) || y > tops[8] + H;
    if (hidden) { stage.away = true; stage.style.visibility = 'hidden'; running = false; return; }
    if (stage.away) { stage.away = false; stage.style.visibility = ''; dirty = true; }
    // After the last chapter the scene leaves with its text, so that the text never runs over the phone.
    const past = Math.max(Math.round(y - tops[8]), 0);
    if (stage.past !== past) { stage.past = past; stage.style.transform = past ? `translateY(${-past}px)` : ''; }

    if (!ready) { if (there) running = false; else requestAnimationFrame(frame); return; }
    if (dirty || moved || !there || !calmed || intro < 1) {
      dirty = false;
      pose(at, held, intro);
      rig.rotation.set(turn.y * 0.05, turn.x * 0.07, 0);
      renderer.render(scene, camera);
      stage.classList.add('on');
      // A slow graphics chip gets fewer pixels, not fewer frames.
      if (intro === 1 && moved) {
        slow = dt > 26 ? slow + 1 : Math.max(slow - 0.5, 0);
        if (slow > 14 && quality > 0.5) { quality *= 0.78; slow = 0; measure(); }
      }
      requestAnimationFrame(frame);
    } else running = false;
  }

  let ready = false;
  addEventListener('scroll', wake, { passive: true });
  document.addEventListener('visibilitychange', wake);
  addEventListener('sp-theme', redraw);
  if (matchMedia('(hover: hover) and (pointer: fine)').matches) {
    addEventListener('pointermove', (e) => { aim.x = (e.clientX / W) * 2 - 1; aim.y = (e.clientY / H) * 2 - 1; wake(); }, { passive: true });
    root.addEventListener('pointerleave', () => { aim.x = aim.y = 0; wake(); });
  }
  // The text of a chapter that is not here is only unseen. When the keyboard reaches it, the page goes there.
  copies.forEach((c, i) => c.addEventListener('focusin', () => { if (!c.classList.contains('here')) scrollTo({ top: tops[i] + (i < 8 ? H * 0.3 : 0), behavior: 'instant' }); }));
  const ro = new ResizeObserver(measure);
  /** Back to the still page, for good. */
  function stop() {
    ro.disconnect(); ended = true; root.classList.remove('told');
    copies.forEach((c) => { c.style.transform = ''; });
    still();
  }
  ro.observe(film); ro.observe(stage);
  canvas.addEventListener('webglcontextlost', stop);
  matchMedia('(prefers-reduced-motion: reduce)').addEventListener('change', (e) => { if (e.matches) stop(); });

  measure();
  root.classList.add('told'); // from here on the text comes and goes with its chapter
  try {
    scene.environment = await room(renderer); await breath();
    for (const make of [bankCard, passCard, cashCard]) { cards.push(make(aniso)); await breath(); }
    phone = makePhone(aniso); twins = [0, 1, 2, 3].map(() => phone.twin());
    rig.add(phone.group, ...cards, ...twins.map((t) => t.group));
    await document.fonts.load('600 40px Inter', 'Spend ₹').catch(() => {}); // the cards are written in it
    for (const c of cards) { c.userData.paint(); await breath(); }
    // Everything is prepared now, while the canvas is still unseen, so that nothing stops when the phone first comes.
    phone.show(null, null, 0); phone.fly(FLY[5].map((o) => ({ from: o.from, to: o.wide, up: 1 })), new T.Texture()); phone.cover(DOCK, 1);
    rig.children.forEach((c) => { c.visible = true; });
    await renderer.compileAsync(scene, camera);
    const maps = new Set();
    scene.traverse((o) => { if (o.material) [o.material].flat().forEach((m) => Object.values(m).forEach((v) => { if (v && v.isTexture && v.image) maps.add(v); })); });
    let n = 0;
    for (const m of maps) { renderer.initTexture(m); if (++n % 3 === 0) await breath(); }
  } catch (e) { stop(); throw e; }
  ready = true;
  redraw();
  // Home now, and the others when somebody scrolls, in the order of the story.
  const moved = scrollY > 0 ? null : new Promise((go) => addEventListener('scroll', go, { once: true, passive: true }));
  [...want].reduce((before, name, i) => before.then(() => (i === 1 ? moved : null)).then(() => load(name)), Promise.resolve()).catch((e) => console.warn('A screen is missing:', e));
}
