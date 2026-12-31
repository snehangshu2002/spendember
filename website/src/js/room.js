/* What metal and glass reflect: a dark room with a few long lamps. Working out its soft reflections takes a graphics chip
   about a second, so that was done once: img/room.bin.gz. To change the lamps, edit build() and open the page with
   ?room, which works it out again and offers the new file. */
import * as T from './three/three.module.min.js';

function build(renderer) {
  const room = new T.Scene();
  const lamp = (w, h, x, y, z, power, tint = 0xffffff) => {
    const m = new T.Mesh(new T.PlaneGeometry(w, h), new T.MeshBasicMaterial({ color: new T.Color(tint).multiplyScalar(power), side: T.DoubleSide }));
    m.position.set(x, y, z); m.lookAt(0, 0, 0); room.add(m);
  };
  room.add(new T.Mesh(new T.SphereGeometry(20, 16, 12), new T.MeshBasicMaterial({ color: 0x1c1c20, side: T.BackSide })));
  lamp(9, 2.2, 0, 9, 3, 9); lamp(1.3, 9, -8, 1, 4, 7); lamp(0.7, 10, 8, 0, 3, 8);
  lamp(8, 0.8, 1, -7, 5, 3.4); lamp(5, 5, 3, 3, 11, 1.1); lamp(2, 7, -6, 2, -8, 5);
  const maker = new T.PMREMGenerator(renderer), target = maker.fromScene(room, 0.03, 0.1, 100, { size: 128 });
  maker.dispose();
  return target;
}

/** Three small numbers with one size for all, as the graphics chip knows them (RGB9_E5). */
function pack(r, g, b) {
  const top = Math.max(r, g, b, 1e-9); let e = Math.max(-16, Math.floor(Math.log2(top))) + 16;
  let unit = 2 ** (e - 24); if (Math.round(top / unit) === 512) { e++; unit *= 2; }
  return ((e << 27) | (Math.round(b / unit) << 18) | (Math.round(g / unit) << 9) | Math.round(r / unit)) >>> 0;
}

export async function room(renderer) {
  if (!new URLSearchParams(location.search).has('room')) {
    try {
      const file = await fetch('img/room.bin.gz');
      if (!file.ok) throw new Error(file.status);
      const data = new Uint32Array(await new Response(file.body.pipeThrough(new DecompressionStream('gzip'))).arrayBuffer());
      const t = new T.DataTexture(data.subarray(2), data[0], data[1], T.RGBFormat, T.UnsignedInt5999Type, T.CubeUVReflectionMapping, T.ClampToEdgeWrapping, T.ClampToEdgeWrapping, T.LinearFilter, T.LinearFilter);
      t.generateMipmaps = false; t.needsUpdate = true;
      return t;
    } catch (e) { console.warn('The room is worked out here:', e); }
    return build(renderer).texture;
  }
  const target = build(renderer), w = target.width, h = target.height, half = new Uint16Array(w * h * 4), out = new Uint32Array(w * h + 2);
  renderer.readRenderTargetPixels(target, 0, 0, w, h, half);
  out[0] = w; out[1] = h;
  for (let i = 0; i < w * h; i++) out[i + 2] = pack(...[0, 1, 2].map((k) => Math.max(T.DataUtils.fromHalfFloat(half[i * 4 + k]), 0)));
  const blob = await new Response(new Blob([out]).stream().pipeThrough(new CompressionStream('gzip'))).blob(), link = document.createElement('a');
  link.href = URL.createObjectURL(blob); link.download = 'room.bin.gz'; window.spRoom = blob; link.click();
  return target.texture;
}
