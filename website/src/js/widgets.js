/* The way in of the six widgets: they come from outside and lie down in their places. Where the screen is in the window
   says how far they are, so nothing plays by itself. What they do is in more.js. */
const clamp = (x, a = 0, b = 1) => Math.min(Math.max(x, a), b), out = (t) => 1 - (1 - t) ** 3;

/* From where each one comes, in parts of the screen, and how it is turned: never from above, where there is text. */
const FROM = { balance: [-1.6, 0.5, -40], quick: [0.2, 1.5, 25], dues: [1.7, 0.7, 50], today: [1.9, 0.6, -35], review: [-1.8, 0.9, 45], ask: [-0.2, 1.7, -60] };

export function widgets() {
  const holder = document.getElementById('dev'), page = document.getElementById('w-home');
  const parts = [...holder.querySelectorAll('.w')].map((e) => ({ e, from: FROM[e.dataset.w] }));
  let last = -1;
  return (H) => {
    const box = holder.getBoundingClientRect(), t = clamp((H * 1.05 - box.top) / (H * 0.75));
    if (t === last) return;
    last = t;
    const far = page.scrollWidth > page.clientWidth + 1 ? 0.3 : 0.6; // on a phone the screen cuts them off
    parts.forEach(({ e, from: [x, y, z] }, i) => {
      const k = 1 - out(clamp((t - i * 0.055) / 0.7));
      e.style.transform = k < 0.001 ? '' : `perspective(1200px) translate3d(${(x * k * box.width * far).toFixed(1)}px,${(y * k * box.height * 0.55).toFixed(1)}px,${(k * 320).toFixed(0)}px) rotate(${(z * k).toFixed(1)}deg) rotateY(${(x * k * -50).toFixed(1)}deg)`;
      e.style.opacity = k < 0.001 ? '' : clamp(1.3 - k * 1.2).toFixed(3);
    });
  };
}
