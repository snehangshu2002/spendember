/* The back of the phone: matt graphite in the metal frame. The camera lies in a short slot, as a card lies in a wallet.
   Below are the mark of the app, tone on tone, and the padlock that closes in the privacy chapter. */
import * as T from './three/three.module.min.js';
import { rounded, face, plate, sheet, dice } from './shape.js';

const GRAPHITE = 0x505158;
const SLOT = { x: -0.42, y: 1.7, w: 0.96, h: 0.34, r: 0.09 };

function hollow(w, h, r) {
  const s = rounded(w, h, r), hole = new T.Path();
  hole.setFromPoints(rounded(SLOT.w, SLOT.h, SLOT.r).getPoints(14).map((p) => new T.Vector2(p.x + SLOT.x, p.y + SLOT.y)));
  s.holes.push(hole);
  return s;
}

/** w, h, r: the size of the back inside the frame. z: where the frame ends. */
export function makeBack(w, h, r, z) {
  const back = new T.Group();
  const add = (geometry, material, at = [0, 0, 0], parent = back) => { const m = new T.Mesh(geometry, material); m.position.set(...at); parent.add(m); return m; };
  const paint = (canvas, colour) => { const t = new T.CanvasTexture(canvas); t.anisotropy = 4; if (colour) t.colorSpace = T.SRGBColorSpace; return t; };

  // The surface: fine as blasted metal, so it takes light softly and mirrors nothing. A little lighter at the top.
  const roll = dice(23), grain = paint(sheet(256, 256, (g, s) => {
    const d = g.createImageData(s, s);
    for (let i = 0; i < d.data.length; i += 4) { d.data[i] = d.data[i + 1] = d.data[i + 2] = 96 + roll() * 64; d.data[i + 3] = 255; }
    g.putImageData(d, 0, 0);
  }));
  grain.wrapS = grain.wrapT = T.RepeatWrapping; grain.repeat.set(5, 11);
  const shade = paint(sheet(64, 256, (g, a, b) => {
    const f = g.createLinearGradient(0, 0, a * 0.8, b);
    f.addColorStop(0, '#ffffff'); f.addColorStop(0.5, '#a8a8ab'); f.addColorStop(1, '#5e5e62');
    g.fillStyle = f; g.fillRect(0, 0, a, b);
  }), true);
  const thick = 0.034, bevel = 0.012, body = new T.ExtrudeGeometry(hollow(w - bevel * 2, h - bevel * 2, r - bevel), { depth: thick - bevel, bevelThickness: bevel, bevelSize: bevel, bevelSegments: 3, curveSegments: 20 });
  const p = body.attributes.position, uv = body.attributes.uv;
  for (let i = 0; i < p.count; i++) uv.setXY(i, p.getX(i) / w + 0.5, p.getY(i) / h + 0.5);
  // The softened edges are a bit smoother, and draw a thin line of light around the back and the slot.
  add(body, [
    new T.MeshPhysicalMaterial({ color: GRAPHITE, map: shade, bumpMap: grain, bumpScale: 1.4, metalness: 0, roughness: 0.82, specularIntensity: 0.3 }),
    new T.MeshPhysicalMaterial({ color: 0x8a8c94, metalness: 0.85, roughness: 0.36 }),
  ], [0, 0, z - 0.006]);
  const top = z - 0.006 + thick;

  // The camera: two lenses of different size and a small lamp, all level with the back.
  const slot = new T.Group(); slot.position.set(SLOT.x, SLOT.y, 0); back.add(slot);
  add(face(SLOT.w + 0.02, SLOT.h + 0.02, SLOT.r), new T.MeshStandardMaterial({ color: 0x0b0b0d, roughness: 0.7 }), [0, 0, z + 0.003], slot);
  const rim = new T.MeshStandardMaterial({ color: 0x6b6d74, metalness: 1, roughness: 0.35 });
  const glass = new T.MeshPhysicalMaterial({ color: 0x000000, roughness: 0.05, specularIntensity: 0.6, transparent: true, blending: T.AdditiveBlending, depthWrite: false });
  const inside = paint(sheet(256, 256, (g, s) => {
    const m = s / 2, disc = (q, c) => { g.beginPath(); g.arc(m, m, q * m, 0, 7); g.fillStyle = c; g.fill(); };
    disc(1, '#050506'); disc(0.8, '#101116'); disc(0.74, '#07070a'); disc(0.56, '#14161d'); disc(0.5, '#050507');
    const f = g.createRadialGradient(m * 0.8, m * 0.75, 2, m, m, m * 0.46); f.addColorStop(0, '#26304a'); f.addColorStop(0.5, '#0e1220'); f.addColorStop(1, '#030305');
    disc(0.4, f);
  }), true);
  [[-0.27, 0.128], [0.06, 0.098]].forEach(([x, q]) => {
    add(new T.RingGeometry(q * 0.9, q, 48), rim, [x, 0, top - 0.002], slot);
    add(new T.CircleGeometry(q * 0.92, 48), new T.MeshBasicMaterial({ map: inside }), [x, 0, z + 0.006], slot);
    // A little domed, so that it catches a point of light and no flat grey.
    const dome = add(new T.SphereGeometry(q * 0.92, 40, 12, 0, Math.PI * 2, 0, Math.PI / 2), glass, [x, 0, top - 0.012], slot);
    dome.rotation.x = Math.PI / 2; dome.scale.y = 0.16; dome.renderOrder = 2;
  });
  add(new T.CircleGeometry(0.036, 32), new T.MeshStandardMaterial({ color: 0xcfc8b6, roughness: 0.5 }), [0.3, 0, z + 0.008], slot);
  add(new T.RingGeometry(0.036, 0.045, 32), rim, [0.3, 0, top - 0.004], slot);

  // The mark of the app, let into the back: the same grey, only smoother.
  const mark = paint(sheet(192, 192, (g, s) => {
    g.scale(s / 48, s / 48); g.fillStyle = '#fff'; g.beginPath(); g.roundRect(1, 1, 46, 46, 13); g.fill();
    g.globalCompositeOperation = 'destination-out'; g.lineWidth = 3.1; g.lineJoin = 'round';
    g.stroke(new Path2D('M17.4 15.8h13.2M17.4 21.4h13.2M17.4 15.8h4a5.6 5.6 0 0 1 0 11.2h-3l8.6 7.2'));
  }));
  add(new T.PlaneGeometry(0.25, 0.25), new T.MeshStandardMaterial({ color: 0x4a4b51, map: mark, metalness: 0.15, roughness: 0.6, transparent: true, depthWrite: false }), [0, -1.62, top + 0.001]).renderOrder = 1;

  // The padlock. Its shadow lies on the back, so that it sits there and does not float.
  const lock = new T.Group(); lock.position.set(0, -0.12, top); back.add(lock);
  const soft = paint(sheet(256, 256, (g, s) => {
    g.filter = 'blur(20px)'; g.fillStyle = 'rgba(0,0,0,.95)'; g.beginPath(); g.roundRect(s * 0.27, s * 0.33, s * 0.46, s * 0.4, 26); g.fill();
  }), true);
  add(new T.PlaneGeometry(1.16, 1.16), new T.MeshBasicMaterial({ map: soft, transparent: true, depthWrite: false, toneMapped: false }), [0.02, -0.07, 0.002], lock).renderOrder = 1;
  const brushed = paint(sheet(512, 512, (g, s) => {
    g.fillStyle = '#808080'; g.fillRect(0, 0, s, s);
    for (let i = 0; i < 7000; i++) { const v = roll() > 0.5 ? 255 : 0; g.fillStyle = `rgba(${v},${v},${v},${0.03 + roll() * 0.07})`; g.fillRect(roll() * s - 60, roll() * s, 40 + roll() * 180, 1); }
  }));
  const D = 0.13, ember = { color: 0xf0670b, metalness: 0.4, roughness: 0.54, specularIntensity: 0.35 };
  add(plate(0.6, 0.47, 0.085, D, 0.022), new T.MeshPhysicalMaterial(ember), [0, 0, D / 2], lock);
  add(face(0.556, 0.426, 0.065), new T.MeshPhysicalMaterial({ ...ember, bumpMap: brushed, bumpScale: 0.45 }), [0, 0, D + 0.001], lock);
  const dark = new T.MeshStandardMaterial({ color: 0x160802, roughness: 0.8 });
  add(new T.CircleGeometry(0.036, 28), dark, [0, 0.028, D + 0.003], lock);
  add(new T.ShapeGeometry(rounded(0.028, 0.11, 0.013)), dark, [0, -0.032, D + 0.003], lock);
  const Q = 0.165, bow = new T.CurvePath(), arc = [];
  bow.add(new T.LineCurve3(new T.Vector3(-Q, -0.16, 0), new T.Vector3(-Q, 0.17, 0)));
  for (let i = 0; i <= 24; i++) arc.push(new T.Vector3(-Q * Math.cos((i / 24) * Math.PI), 0.17 + Q * Math.sin((i / 24) * Math.PI), 0));
  bow.add(new T.CatmullRomCurve3(arc));
  bow.add(new T.LineCurve3(new T.Vector3(Q, 0.17, 0), new T.Vector3(Q, 0.0, 0)));
  const shackle = new T.Group(); shackle.position.set(-Q, 0.2, D / 2); lock.add(shackle);
  add(new T.TubeGeometry(bow, 90, 0.036, 16), new T.MeshStandardMaterial({ color: 0x5b5d64, metalness: 1, roughness: 0.34 }), [Q, 0, 0], shackle);

  const ease = (t) => 1 - (1 - Math.min(Math.max(t, 0), 1)) ** 3;
  return {
    back, lock,
    /** 0 is an open padlock, 1 a closed one. */
    seal(t) { shackle.position.y = 0.2 + 0.13 * (1 - ease((t - 0.35) / 0.45)); shackle.rotation.y = -0.85 * (1 - ease(t / 0.45)); },
  };
}
