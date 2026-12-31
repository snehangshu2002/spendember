/* Shared by the home page and the documentation: theme, menu, copying. */
(function () {
  'use strict';
  const root = document.documentElement;
  const $ = (s) => document.querySelector(s);

  const themeBtn = $('#theme'), tint = $('meta[name=theme-color]');
  if (themeBtn) {
    const label = () => themeBtn.setAttribute('aria-label', root.dataset.theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme');
    label();
    themeBtn.addEventListener('click', () => {
      root.dataset.theme = root.dataset.theme === 'dark' ? 'light' : 'dark';
      try { localStorage.setItem('sp-theme', root.dataset.theme); } catch (_) { /* private mode */ }
      if (tint) tint.content = root.dataset.theme === 'dark' ? '#09090b' : '#f4f4f5';
      label();
      dispatchEvent(new Event('sp-theme'));
    });
  }

  const menuBtn = $('#menu'), menu = $('#nav-links');
  if (menuBtn && menu) {
    const open = (on) => { menu.classList.toggle('open', on); menuBtn.setAttribute('aria-expanded', String(on)); };
    const narrow = matchMedia('(max-width:480px)'), home = themeBtn.parentElement, after = themeBtn.nextElementSibling;
    const settle = () => { if (narrow.matches) menu.append(themeBtn); else home.insertBefore(themeBtn, after); };
    narrow.addEventListener('change', settle); settle();
    menuBtn.addEventListener('click', () => open(!menu.classList.contains('open')));
    menu.addEventListener('click', (e) => { if (e.target.closest('a')) open(false); });
    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape' && menu.classList.contains('open')) { open(false); menuBtn.focus(); }
    });
    document.addEventListener('click', (e) => { if (!e.target.closest('.nav')) open(false); });
  }

  const nav = $('.nav');
  const onScroll = () => nav.classList.toggle('scrolled', scrollY > 12);
  addEventListener('scroll', onScroll, { passive: true });
  onScroll();

  /* Copies text; answers whether it worked, so that a button never claims a copy that failed. */
  window.spCopy = async (text) => {
    try { await navigator.clipboard.writeText(text); return true; } catch (_) { /* file:// or refused */ }
    const ta = document.createElement('textarea');
    ta.value = text; ta.style.cssText = 'position:fixed;opacity:0';
    document.body.append(ta); ta.select();
    let ok = false;
    try { ok = document.execCommand('copy'); } catch (_) { /* reported below */ }
    ta.remove();
    return ok;
  };
})();
