/* The account cards of the app as things: brushed metal with a chip, glass with a payment code, stitched leather.
   Measures and marks are those of ui/CardFace.kt, for the card on docs/images/site/home.png, which is 288 dp wide. */
import * as T from './three/three.module.min.js';
import { face, plate, sheet, dice } from './shape.js';

export const CARD_W = 3.172, CARD_H = 2;
const DP = 288, R = (20 / DP) * CARD_W, WIDE = 1440, HIGH = Math.round(WIDE / 1.586), U = WIDE / DP, HU = HIGH / U;
const INK = '#fafafa', QUIET = '#c9c9d1', RUPEE = 'rgba(250,250,250,.75)';
/* Invented, and the same as on the pictures of the app. */
const ACCOUNTS = {
  bank: { mark: 'SBI', name: 'SBI', kind: 'BANK', number: '•••• •••• •••• 4821', amount: '88,071' },
  pass: { name: 'Paytm', kind: 'WALLET', amount: '1,170' },
  cash: { name: 'Cash', kind: '', amount: '5,705' },
};

const texture = (canvas, aniso, colour) => {
  const t = new T.CanvasTexture(canvas);
  t.anisotropy = aniso;
  if (colour) t.colorSpace = T.SRGBColorSpace;
  return t;
};
const font = (size, weight) => `${weight} ${size}px Inter, system-ui, sans-serif`;

/** All that is written on a card, on nothing. Painted when the font has come. */
function words(aniso, a, icon) {
  const canvas = sheet(WIDE, HIGH, () => {}), t = texture(canvas, aniso, true), g = canvas.getContext('2d');
  const paint = () => {
    g.setTransform(U, 0, 0, U, 0, 0);
    g.clearRect(0, 0, DP, HU);
    g.textBaseline = 'middle';
    g.beginPath(); g.roundRect(16, 16, 32, 32, 10);
    g.fillStyle = 'rgba(255,255,255,.1)'; g.fill();
    g.strokeStyle = 'rgba(255,255,255,.2)'; g.lineWidth = 1; g.stroke();
    g.fillStyle = g.strokeStyle = INK;
    if (a.mark) { g.font = font(11, 700); g.letterSpacing = '0.6px'; g.textAlign = 'center'; g.fillText(a.mark, 32.3, 32.5); } else { g.lineWidth = 1.7; g.lineJoin = g.lineCap = 'round'; g.beginPath(); icon(g); g.stroke(); }
    g.textAlign = 'left';
    g.font = font(15, 600); g.letterSpacing = '0px'; g.fillText(a.name, 58, 32.5);
    g.fillStyle = QUIET;
    g.font = font(11, 500); g.letterSpacing = '0.66px'; g.textAlign = 'right'; g.fillText(a.kind, DP - 16, 32.5);
    g.textAlign = 'left';
    if (a.number) { g.font = '500 13px ui-monospace, Consolas, Menlo, monospace'; g.letterSpacing = '0.5px'; g.fillText(a.number, 16, 124); }
    // The sign is smaller and quieter than the figures, as in the app.
    g.textBaseline = 'alphabetic'; g.letterSpacing = '-0.6px';
    g.fillStyle = RUPEE; g.font = font(18.7, 600); g.fillText('₹', 15.5, 159.3);
    const sign = g.measureText('₹').width;
    g.fillStyle = INK; g.font = font(26, 700); g.letterSpacing = '-0.8px'; g.fillText(a.amount, 15.5 + sign, 159.3);
    t.needsUpdate = true;
  };
  return { map: t, paint };
}

/** The writing lies on the card as print does: it is lit by itself, so that it can be read from every side. */
const print = (map, opacity = 1) => new T.MeshBasicMaterial({ map, transparent: true, opacity, depthWrite: false, toneMapped: false });

function put(group, geometry, material, z, order = 0) {
  const m = new T.Mesh(geometry, material);
  m.position.z = z; m.renderOrder = order;
  group.add(m);
  return m;
}

export function bankCard(aniso) {
  const group = new T.Group(), roll = dice(7), d = 0.034;
  // Fine lines from side to side, as a brush leaves them.
  const brushed = sheet(1024, 646, (g, w, h) => {
    g.fillStyle = '#808080'; g.fillRect(0, 0, w, h);
    for (let i = 0; i < 5200; i++) {
      const v = roll() > 0.5 ? 255 : 0;
      g.fillStyle = `rgba(${v},${v},${v},${0.03 + roll() * 0.09})`;
      g.fillRect(roll() * w - 300, roll() * h, 200 + roll() * 900, 1);
    }
  });
  const colour = sheet(1024, 646, (g, w, h) => {
    const base = g.createLinearGradient(0, 0, w, h);
    base.addColorStop(0, '#1f5e70'); base.addColorStop(0.55, '#113f4c'); base.addColorStop(1, '#0a2731');
    g.fillStyle = base; g.fillRect(0, 0, w, h);
    g.globalAlpha = 0.22; g.globalCompositeOperation = 'overlay'; g.drawImage(brushed, 0, 0);
    g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
    // Two linked rings, where a bank card has the mark of its network.
    const u = w / DP, r = HU * 0.15;
    g.lineWidth = u; g.strokeStyle = 'rgba(214,244,255,.34)';
    [0, r * 1.25].forEach((x) => { for (let i = 0; i < 4; i++) { g.beginPath(); g.arc((DP - r * 2.5 - 12 + x) * u, h - (r + 16) * u, r * (1 - i * 0.2) * u, 0, 7); g.stroke(); } });
  });
  const lines = texture(brushed, aniso);
  const metal = new T.MeshPhysicalMaterial({
    map: texture(colour, aniso, true), metalness: 0.92, roughness: 0.62, roughnessMap: lines, bumpMap: lines, bumpScale: 0.35,
    anisotropy: 0.7, clearcoat: 0.5, clearcoatRoughness: 0.16,
  });
  const edge = new T.MeshStandardMaterial({ color: 0x5f9fb2, metalness: 1, roughness: 0.28 });
  put(group, plate(CARD_W, CARD_H, R, d, 0.008), edge, 0);
  const front = face(CARD_W - 0.012, CARD_H - 0.012, R - 0.006);
  put(group, front, metal, d / 2 + 0.001);
  // The back, with its magnetic stripe.
  put(group, front, metal, -d / 2 - 0.001).rotation.y = Math.PI;
  const stripe = put(group, new T.PlaneGeometry(CARD_W - 0.02, 0.36), new T.MeshStandardMaterial({ color: 0x0a0d10, roughness: 0.35 }), -d / 2 - 0.003);
  stripe.rotation.y = Math.PI; stripe.position.y = 0.6;

  // The chip: worn gold, a little higher than the card, with cuts between its pads.
  const cw = 36, ch = 27, k = CARD_W / DP;
  const cuts = (g, w, h, line) => {
    const u = w / cw, pw = cw * 0.32, ph = ch * 0.46, x = (cw - pw) / 2, y = (ch - ph) / 2;
    g.setTransform(u, 0, 0, u, 0, 0); g.strokeStyle = line; g.lineWidth = 1.1;
    g.beginPath(); g.roundRect(x, y, pw, ph, 3);
    [0.18, 0.82].forEach((s) => { g.moveTo(0, y + ph * s); g.lineTo(x, y + ph * s); g.moveTo(x + pw, y + ph * s); g.lineTo(cw, y + ph * s); });
    g.moveTo(cw / 2, 0); g.lineTo(cw / 2, y); g.moveTo(cw / 2, y + ph); g.lineTo(cw / 2, ch); g.stroke();
  };
  const gold = sheet(320, 240, (g, w, h) => {
    const m = g.createLinearGradient(0, 0, w, h);
    ['#f6e6bb', '#cfae6b', '#ecd6a0', '#a6854a'].forEach((c, i) => m.addColorStop(i / 3, c));
    g.fillStyle = m; g.fillRect(0, 0, w, h); cuts(g, w, h, 'rgba(50,34,10,.75)');
  });
  const deep = sheet(320, 240, (g, w, h) => { g.fillStyle = '#fff'; g.fillRect(0, 0, w, h); cuts(g, w, h, '#000'); });
  const chip = new T.Group();
  put(chip, plate(cw * k, ch * k, 6 * k, 0.014, 0.004), new T.MeshStandardMaterial({ color: 0xb8965a, metalness: 1, roughness: 0.3 }), 0);
  put(chip, face(cw * k - 0.008, ch * k - 0.008, 6 * k - 0.004), new T.MeshStandardMaterial({ map: texture(gold, aniso, true), bumpMap: texture(deep, aniso), bumpScale: 2, metalness: 0.85, roughness: 0.32 }), 0.008);
  chip.position.set((16 + cw / 2 - DP / 2) * k, (HU / 2 - 60 - ch / 2) * k, d / 2 + 0.006);
  group.add(chip);
  const waves = sheet(128, 160, (g) => {
    g.scale(6, 6); g.strokeStyle = INK; g.lineWidth = 1.6; g.lineCap = 'round';
    for (let i = 0; i < 4; i++) { g.beginPath(); g.arc(1, 13.3, 4.5 + i * 4, -0.66, 0.66); g.stroke(); }
  });
  const pay = put(group, new T.PlaneGeometry((128 / 6) * k, (160 / 6) * k), print(texture(waves, aniso, true), 0.75), d / 2 + 0.003, 2);
  pay.position.x = (62 + 64 / 6 - DP / 2) * k; pay.position.y = (HU / 2 - 73.5) * k;

  const text = words(aniso, ACCOUNTS.bank);
  put(group, front, print(text.map), d / 2 + 0.003, 2);
  group.userData.paint = text.paint;
  return group;
}

export function passCard(aniso) {
  const group = new T.Group(), d = 0.075;
  const tint = sheet(512, 323, (g, w, h) => {
    const base = g.createLinearGradient(0, 0, w, h);
    base.addColorStop(0, '#3f78d6'); base.addColorStop(0.5, '#1f4690'); base.addColorStop(1, '#142c60');
    g.fillStyle = base; g.fillRect(0, 0, w, h);
  });
  // Real glass would need the scene drawn twice. This lets what is behind through, and shines like glass.
  const glass = new T.MeshPhysicalMaterial({ map: texture(tint, aniso, true), roughness: 0.1, metalness: 0, transparent: true, opacity: 0.66, specularIntensity: 0.45 });
  const rim = new T.MeshPhysicalMaterial({ color: 0x86b4ff, emissive: 0x2c62c8, emissiveIntensity: 0.55, roughness: 0.12, transparent: true, opacity: 0.8, clearcoat: 1 });
  const body = plate(CARD_W, CARD_H, R, d, 0.02);
  put(group, body, [new T.MeshBasicMaterial({ visible: false }), rim], 0, 1);
  const front = face(CARD_W - 0.04, CARD_H - 0.04, R - 0.02);
  put(group, front, new T.MeshStandardMaterial({ color: 0x0b1b3c, roughness: 0.5, transparent: true, opacity: 0.55 }), -d / 2 - 0.001, 0);
  // A few squares of a payment code, on the back of the glass. It means nothing and cannot be scanned.
  const code = sheet(384, 384, (g, w) => {
    const c = w / 9;
    g.strokeStyle = g.fillStyle = '#bcd6ff'; g.lineWidth = c * 0.45;
    [[0, 0], [6, 0], [0, 6]].forEach(([x, y]) => { g.beginPath(); g.roundRect((x + 0.25) * c, (y + 0.25) * c, c * 2.5, c * 2.5, c * 0.7); g.stroke(); g.fillRect((x + 1.05) * c, (y + 1.05) * c, c * 0.9, c * 0.9); });
    [[4, 0], [4, 2], [0, 4], [2, 4], [4, 4], [6, 4], [8, 4], [5, 5], [7, 6], [4, 7], [6, 7], [8, 8], [5, 8], [8, 6]].forEach(([x, y]) => { g.beginPath(); g.roundRect(x * c, y * c, c * 0.82, c * 0.82, c * 0.25); g.fill(); });
  });
  const mark = put(group, new T.PlaneGeometry(0.76, 0.76), print(texture(code, aniso, true), 0.5), -d / 2 + 0.004, 1);
  mark.position.x = CARD_W / 2 - 0.58; mark.position.y = -CARD_H / 2 + 0.58;
  put(group, front, glass, d / 2 + 0.001, 2);
  put(group, front, glass, -d / 2 - 0.002, 2).rotation.y = Math.PI;
  const text = words(aniso, ACCOUNTS.pass, (g) => { g.roundRect(24, 27, 16, 12.5, 2.5); g.moveTo(24, 29.5); g.lineTo(35.5, 24.6); g.lineTo(35.5, 27); g.moveTo(36, 33.3); g.lineTo(36.5, 33.3); });
  put(group, front, print(text.map), d / 2 + 0.004, 3);
  group.userData.paint = text.paint;
  return group;
}

export function cashCard(aniso) {
  const group = new T.Group(), roll = dice(11), d = 0.07;
  // Small folds with dark lines between them.
  const grain = sheet(256, 256, (g, w) => {
    g.fillStyle = '#6a6a6a'; g.fillRect(0, 0, w, w);
    for (let i = 0; i < 1500; i++) {
      const x = roll() * w, y = roll() * w, r = 3 + roll() * 6, v = 95 + roll() * 110;
      for (const ox of [-w, 0, w]) for (const oy of [-w, 0, w]) {
        if (x + ox < -9 || x + ox > w + 9 || y + oy < -9 || y + oy > w + 9) continue;
        g.beginPath(); g.ellipse(x + ox, y + oy, r, r * (0.55 + roll() * 0.1), i * 1.7, 0, 7);
        g.fillStyle = `rgb(${v},${v},${v})`; g.fill(); g.strokeStyle = 'rgba(0,0,0,.55)'; g.lineWidth = 1.1; g.stroke();
      }
    }
  });
  const W = 1024, H = 646, u = W / DP;
  const seam = (g, colour, width, shift) => {
    g.beginPath(); g.roundRect(7 * u, 7 * u + shift, W - 14 * u, H - 14 * u, 14 * u);
    g.setLineDash([4.6 * u, 3.4 * u]); g.lineCap = 'round'; g.lineWidth = width * u; g.strokeStyle = colour; g.stroke(); g.setLineDash([]);
  };
  const note = (g, colour, shift) => {
    const nw = 76 * u, nh = 45 * u, x = W - nw - 22 * u, y = H - nh - 22 * u + shift;
    g.strokeStyle = g.fillStyle = colour; g.lineWidth = 1.4 * u;
    g.beginPath(); g.roundRect(x, y, nw, nh, 5 * u); g.stroke();
    g.beginPath(); g.arc(x + nw / 2, y + nh / 2, nh * 0.26, 0, 7); g.stroke();
    [0.15, 0.85].forEach((s) => { g.beginPath(); g.arc(x + nw * s, y + nh / 2, 1.8 * u, 0, 7); g.fill(); });
  };
  const tiled = (g) => { const p = g.createPattern(grain, 'repeat'); p.setTransform(new DOMMatrix().scale(0.42)); g.fillStyle = p; g.fillRect(0, 0, W, H); };
  const colour = sheet(W, H, (g) => {
    const base = g.createLinearGradient(0, 0, W, H);
    base.addColorStop(0, '#69472d'); base.addColorStop(0.6, '#493221'); base.addColorStop(1, '#302117');
    g.fillStyle = base; g.fillRect(0, 0, W, H);
    g.globalCompositeOperation = 'multiply'; g.globalAlpha = 0.45; tiled(g); g.globalAlpha = 1; g.globalCompositeOperation = 'source-over';
    seam(g, 'rgba(0,0,0,.5)', 2.6, 2); seam(g, '#cda67a', 1.3, 0);
    note(g, 'rgba(0,0,0,.45)', 0);
  });
  const height = sheet(W, H, (g) => { tiled(g); seam(g, '#1a1a1a', 3.8, 0); seam(g, '#fff', 1.5, 0); note(g, '#000', 0); });
  const leather = new T.MeshPhysicalMaterial({ map: texture(colour, aniso, true), bumpMap: texture(height, aniso), bumpScale: 2.2, roughness: 0.58, clearcoat: 0.12, clearcoatRoughness: 0.5 });
  put(group, plate(CARD_W, CARD_H, R, d, 0.026), new T.MeshStandardMaterial({ color: 0x3a2416, roughness: 0.75 }), 0);
  const front = face(CARD_W - 0.05, CARD_H - 0.05, R - 0.025);
  put(group, front, leather, d / 2 + 0.001);
  put(group, front, leather, -d / 2 - 0.001).rotation.y = Math.PI;
  const text = words(aniso, ACCOUNTS.cash, (g) => { g.roundRect(24, 27.2, 16, 9.8, 1.5); g.moveTo(34, 32.1); g.arc(32, 32.1, 2, 0, 7); });
  put(group, front, print(text.map), d / 2 + 0.004, 2);
  group.userData.paint = text.paint;
  return group;
}
