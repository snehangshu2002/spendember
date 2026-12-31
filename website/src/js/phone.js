/* The phone: a metal frame with the app's own pictures on its screen. Its back is in back.js. */
import * as T from './three/three.module.min.js';
import { face, plate } from './shape.js';
import { makeBack } from './back.js';

export const SCREEN_H = 4.2, SCREEN_W = (SCREEN_H * 1080) / 2340;
const EDGE = 0.055, DEPTH = 0.2, BODY_W = SCREEN_W + EDGE * 2 + 0.05, BODY_H = SCREEN_H + EDGE * 2 + 0.05, CORNER = 0.2; // small enough for the clock in the corner of the pictures

/* The pictures are shown exactly as they are: no light, no tone mapping. */
const VERTEX = 'varying vec2 at; void main(){ at = vec2(uv.x, 1.0 - uv.y); gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }';
const BOX = `
  float box(vec2 p, vec2 half_, float r){ vec2 q = abs(p) - half_ + r; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r; }`;
const SCREEN = `
  uniform sampler2D a, b; uniform float hasA, hasB, go, dim; uniform float ups[5]; uniform vec4 rects[5]; uniform float corner; varying vec2 at;
  const vec2 SIZE = vec2(${SCREEN_W.toFixed(4)}, ${SCREEN_H.toFixed(4)});
  ${BOX}
  void main(){
    vec3 dark = vec3(0.035, 0.035, 0.043);
    float line = 1.0 - go;
    vec3 c;
    if (go > 0.0 && at.x > line) c = mix(dark, texture2D(b, vec2(at.x - line, 1.0 - at.y)).rgb, hasB);
    else c = mix(dark, texture2D(a, vec2(at.x + go * 0.3, 1.0 - at.y)).rgb, hasA) * (1.0 - go * 0.55);
    // Where a piece came out: its place is empty, and its shadow lies around it.
    for (int i = 0; i < 5; i++) {
      if (ups[i] <= 0.0) continue;
      vec2 mid = (rects[i].xy + rects[i].zw) * 0.5, half_ = (rects[i].zw - rects[i].xy) * 0.5;
      float d = box((at - mid - vec2(0.0, 0.012 * ups[i])) * SIZE, half_ * SIZE, corner);
      c *= 1.0 - min(ups[i], 1.0) * 0.85 * (1.0 - smoothstep(-0.05, 0.05 + 0.3 * ups[i], d));
    }
    c *= dim;
    gl_FragColor = vec4(c, 1.0);
  }`;
const PIECE = `
  uniform sampler2D a; uniform vec4 rect; uniform float corner, up, seen; varying vec2 at;
  const vec2 SIZE = vec2(${SCREEN_W.toFixed(4)}, ${SCREEN_H.toFixed(4)});
  ${BOX}
  void main(){
    vec2 p = mix(rect.xy, rect.zw, at), half_ = (rect.zw - rect.xy) * 0.5 * SIZE;
    float d = box((at - 0.5) * half_ * 2.0, half_, corner), w = fwidth(d);
    vec3 c = texture2D(a, vec2(p.x, 1.0 - p.y)).rgb * (1.0 + 0.18 * up);
    c += vec3(0.16) * up * smoothstep(-0.014 - w, -0.014 + w, d) * (1.4 - at.y);
    gl_FragColor = vec4(c, seen * (1.0 - smoothstep(-w, w, d)));
  }`;
/* A thin light that runs over the glass while the phone turns. At rest it is at the edge, never over the text. */
const GLINT = `
  uniform float place, power; varying vec2 at;
  void main(){
    float x = at.x + (at.y - 0.5) * 0.35 - place;
    gl_FragColor = vec4(vec3(power) * vec3(0.10 * smoothstep(0.05, 0.0, abs(x)) + 0.05 * smoothstep(0.012, 0.0, abs(x - 0.085))), 1.0);
  }`;

export function makePhone(aniso) {
  const group = new T.Group();
  const add = (geometry, material, z = 0, parent = group) => { const m = new T.Mesh(geometry, material); m.position.z = z; parent.add(m); return m; };
  const metal = new T.MeshPhysicalMaterial({ color: 0x9a9ba3, metalness: 1, roughness: 0.3 });
  const body = add(plate(BODY_W, BODY_H, CORNER, DEPTH, 0.045), metal);
  const glassFace = face(BODY_W - 0.07, BODY_H - 0.07, CORNER - 0.035), front = DEPTH / 2;
  const black = new T.MeshBasicMaterial({ color: 0x030304 });
  add(glassFace, black, front + 0.002);
  const blank = new T.Texture(), screenFace = face(SCREEN_W, SCREEN_H, CORNER - 0.085);
  const lit = () => ({ a: { value: blank }, b: { value: blank }, hasA: { value: 0 }, hasB: { value: 0 }, go: { value: 0 }, dim: { value: 1 }, ups: { value: [0, 0, 0, 0, 0] }, rects: { value: [0, 1, 2, 3, 4].map(() => new T.Vector4()) }, corner: { value: 0.1 } });
  const uniforms = lit();
  add(screenFace, new T.ShaderMaterial({ uniforms, vertexShader: VERTEX, fragmentShader: SCREEN, toneMapped: false }), front + 0.006);
  add(new T.CircleGeometry(0.038, 24), new T.MeshBasicMaterial({ color: 0x000000 }), front + 0.009).position.y = SCREEN_H / 2 - 0.1;
  const place = { value: 9 }, power = { value: 0 };
  add(screenFace, new T.ShaderMaterial({ uniforms: { place, power }, vertexShader: VERTEX, fragmentShader: GLINT, blending: T.AdditiveBlending, transparent: true, depthWrite: false, toneMapped: false }), front + 0.011).renderOrder = 1;
  const flat = new T.PlaneGeometry(1, 1);
  const cut = () => add(flat, new T.ShaderMaterial({ uniforms: { a: uniforms.a, up: { value: 0 }, seen: { value: 1 }, corner: { value: 0.1 }, rect: { value: new T.Vector4() } }, vertexShader: VERTEX, fragmentShader: PIECE, transparent: true, toneMapped: false, side: T.DoubleSide }), front);
  const pieces = [0, 1, 2, 3, 4].map(cut), cover = cut();
  pieces.forEach((m, i) => { m.renderOrder = 4 + i; }); cover.renderOrder = 10;
  const lay = (mesh, [l, t, r, b, c], z, big) => {
    const u = mesh.material.uniforms;
    u.rect.value.set(l, t, r, b); u.corner.value = c * SCREEN_W;
    mesh.position.set(((l + r) / 2 - 0.5) * SCREEN_W, (0.5 - (t + b) / 2) * SCREEN_H, z);
    mesh.scale.set((r - l) * SCREEN_W * big, (b - t) * SCREEN_H * big, 1);
    mesh.rotation.set(0, 0, 0);
  };
  // Buttons.
  [[0.62, 0.34], [0.1, 0.52]].forEach(([y, h]) => { const b = add(plate(0.05, h, 0.02, 0.07, 0.01), metal); b.position.x = BODY_W / 2 + 0.008; b.position.y = y + 0.3; });

  const { back, lock, seal } = makeBack(BODY_W - 0.075, BODY_H - 0.075, CORNER - 0.0375, front);
  back.rotation.y = Math.PI;
  group.add(back);

  return {
    group,
    front,
    /** Picture x moves out to the left while y comes in, as in the app. t is how far. */
    show(x, y, t) {
      const whole = t >= 1 ? y : x;
      uniforms.go.value = t > 0 && t < 1 && x !== y ? t : 0;
      uniforms.a.value = whole || blank; uniforms.hasA.value = whole ? 1 : 0;
      uniforms.b.value = y || blank; uniforms.hasB.value = y ? 1 : 0;
    },
    /** Panels that leave the screen. Each has its place in the picture, how far it is out, and where it goes: x y z,
        turns x y z and size, seen from the middle of the phone. */
    fly(list, picture) {
      pieces.forEach((m, i) => {
        const one = list[i], up = one && picture ? one.up : 0;
        m.visible = up > 0.001;
        uniforms.ups.value[i] = m.visible ? up * one.shade : 0;
        if (!m.visible) return;
        const [x, y, z, rx, ry, rz, big] = one.to, bow = Math.sin(Math.min(up, 1) * Math.PI) * 0.5;
        uniforms.rects.value[i].set(...one.from.slice(0, 4)); uniforms.corner.value = one.from[4] * SCREEN_W;
        m.material.uniforms.up.value = Math.min(up, 1);
        lay(m, one.from, front + 0.014, 1 + (big - 1) * up);
        m.position.x += (x - m.position.x) * up; m.position.y += (y - m.position.y) * up; m.position.z += (z - m.position.z) * up + bow;
        m.rotation.set(rx * up, ry * up, rz * up);
      });
    },
    dim(v) { uniforms.dim.value = v; },
    /** Another phone of the same parts, only with a picture. */
    twin() {
      const g = new T.Group(), own = lit();
      add(body.geometry, metal, 0, g); add(glassFace, black, front + 0.002, g);
      add(screenFace, new T.ShaderMaterial({ uniforms: own, vertexShader: VERTEX, fragmentShader: SCREEN, toneMapped: false }), front + 0.006, g);
      return { group: g, show(x, dim) { own.a.value = x || blank; own.hasA.value = x ? 1 : 0; own.dim.value = dim; } };
    },
    /** The picture of the account card over the real one that has just landed on it, so that nobody sees them change. */
    cover(where, seen) {
      cover.visible = seen > 0;
      cover.material.uniforms.seen.value = seen;
      if (cover.visible) lay(cover, where, front + 0.036, 1);
    },
    /** How far the phone is turned, for the light on its glass, and how fast it moves: no light while it is read. */
    glint(turn, fast) { place.value = 0.5 + turn * 1.9; power.value = fast; },
    lock(seen) { lock.visible = seen; },
    seal,
  };
}
