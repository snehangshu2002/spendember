/* Home page: starts the 3D story. try.js and more.js are the parts below it. */
(function () {
  'use strict';
  const root = document.documentElement;
  const $ = (s) => document.querySelector(s);

  /* The page is complete without the story. If anything fails, it falls back to the still page. */
  if (root.classList.contains('live')) {
    const still = () => root.classList.remove('live');
    import('./scene.js').then((m) => m.start($('#stage'), $('#film'), still)).catch((e) => { console.warn('3D is off:', e); still(); });
    const io = new IntersectionObserver((all) => all.forEach((e) => { if (e.isIntersecting) { e.target.classList.add('in'); io.unobserve(e.target); } }), { rootMargin: '0px 0px -8% 0px' });
    document.querySelectorAll('[data-in]').forEach((e) => io.observe(e));
  }
})();
