/* Home page: coin run, sentence demo, safe to spend, shared bill, feature tour. */
(function () {
  'use strict';
  const $ = (s, el) => (el || document).querySelector(s);
  const $$ = (s, el) => [...(el || document).querySelectorAll(s)];
  const calm = matchMedia('(prefers-reduced-motion: reduce)');
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const rupees = (n) => '₹' + n.toLocaleString('en-IN');
  const make = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text) e.textContent = text; return e; };
  const onceSeen = (el, fn, threshold) => {
    const io = new IntersectionObserver((es) => { if (es[0].isIntersecting) { io.disconnect(); fn(); } }, { threshold: threshold || 0.35 });
    io.observe(el);
  };

  /* Pause: stops everything that moves on its own. */
  let paused = false;
  const pause = $('#pause');
  pause.addEventListener('click', () => {
    paused = !paused;
    document.documentElement.classList.toggle('still', paused);
    pause.setAttribute('aria-pressed', String(paused));
  });

  /* Hero: the salary rolls down three ramps as coins, and each coin drops into its jar. The places are those
     of parts/hero.html, where every coin already lies in its jar: that is also the picture without motion. */
  const scene = $('#scene'), replayHero = $('#replay-hero'), result = $('#result');
  const COIN = 2000, R = 15, EVERY = 250, JARS = [135, 265, 395];
  const rolls = (x, x1, y1, x2, y2) => y1 + ((x - x1) / (x2 - x1)) * (y2 - y1) - R - 1; // the middle of a coin on a ramp
  const ramp1 = (x) => rolls(x, 56, 126, 470, 176), ramp2 = (x) => rolls(x, 606, 226, 92, 282), track = (x) => rolls(x, 34, 334, 470, 354);
  const flaps = $$('.flap', scene).map((el) => ({ el, at: el.dataset.at }));
  const amounts = $$('.amount', scene);
  const coins = $$('.coin', scene).map((el, i) => {
    const jar = Number(el.dataset.jar), [, x, y] = el.getAttribute('transform').match(/([\d.]+) ([\d.]+)/).map(Number);
    const out = jar < 3 ? JARS[jar] : 474, legs = [];
    let from = [104, 84], at = i * EVERY;
    const leg = (to, ms, falls) => { legs.push({ from, to, at, ms, falls }); from = to; at += ms; };
    leg([104, ramp1(104)], 150, true);
    leg([474, ramp1(474)], 720);
    leg([552, ramp2(552)], 230, true);
    leg([88, ramp2(88)], 800);
    leg([60, track(60)], 220, true);
    leg([out, track(out)], 190 + (out - 60) * 1.45);
    const drop = at;
    leg([x, y], 300, true);
    return { el, jar, legs, start: i * EVERY, drop, end: at, home: [x, y] };
  });
  const END = Math.max(...coins.map((c) => c.end));
  const door = (t) => Math.min(Math.max(Math.min((t + 50) / 70, (260 - t) / 90), 0), 1); // opens for a coin, then closes
  let heroRun = 0;
  function drawHero(t) {
    coins.forEach((c) => {
      const l = c.legs.find((k) => t < k.at + k.ms) || c.legs[c.legs.length - 1];
      const p = Math.min(Math.max((t - l.at) / l.ms, 0), 1), along = l.falls ? p : p ** 1.25;
      const x = l.from[0] + (l.to[0] - l.from[0]) * along;
      let y = l.from[1] + (l.to[1] - l.from[1]) * (l.falls ? p * p : along);
      const landed = t - c.end;
      if (landed > 0 && landed < 200) y -= 7 * Math.sin((landed / 200) * Math.PI);
      // A coin turns as far as it rolls, and lies straight in its jar.
      const left = Math.max(c.end - t, 0);
      const turn = left ? ((x - c.home[0]) / R) * 57.3 : 0;
      c.el.setAttribute('transform', `translate(${x.toFixed(1)} ${y.toFixed(1)}) rotate(${turn.toFixed(0)})`);
      c.el.style.opacity = t < c.start ? 0 : 1;
    });
    flaps.forEach((f, j) => {
      const open = Math.max(...coins.filter((c) => c.jar === j).map((c) => door(t - c.drop)));
      f.el.setAttribute('transform', `rotate(${(open * 74).toFixed(0)} ${f.at})`);
    });
    amounts.forEach((el, j) => {
      const text = rupees(COIN * coins.filter((c) => c.jar === j && t >= c.end).length);
      if (el.textContent !== text) {
        el.textContent = text;
        if (t < END + 50) el.animate([{ transform: 'scale(1.28)' }, { transform: 'none' }], { duration: 260, easing: 'ease-out' });
      }
    });
  }
  function playHero() {
    const run = ++heroRun;
    replayHero.classList.remove('on');
    result.classList.remove('wait', 'pop');
    if (calm.matches) return;
    result.classList.add('wait');
    let t = -500, last = performance.now();
    drawHero(t);
    const frame = (now) => {
      if (run !== heroRun) return;
      // A tab in the background goes on where it was, and Pause holds everything.
      if (!paused) t += Math.min(now - last, 50);
      last = now;
      drawHero(Math.min(t, END + 200));
      if (t < END + 200) { requestAnimationFrame(frame); return; }
      result.classList.replace('wait', 'pop');
      replayHero.classList.add('on');
    };
    requestAnimationFrame(frame);
  }
  replayHero.addEventListener('click', playHero);
  playHero();

  /* Sentences and the card the app makes of them. They are cases of the app's own tests. */
  const SAID = [
    ['Biriyani 900, Amit er kache 300 pabo', 'Shared bill', '₹900', [['Name', 'Biriyani'], ['For', 'Food'], ['Your share', '₹600'], ['Amit owes you', '₹300'], ['Account', 'SBI']], 'Yes, save it'],
    ['আজ বাজারে ৪৫০ টাকা খরচ হলো', 'Spent on Groceries', '₹450', [['Name', 'বাজার'], ['Account', 'Cash']], 'Yes, save it'],
    ['Rahul ke 3000 taka dilam, January te debe', 'Lent to Rahul', '₹3,000', [['Account', 'SBI'], ['Expected back by', '31 Jan ' + (new Date().getFullYear() + (new Date().getMonth() ? 1 : 0))]], 'Yes, save it'],
    ['paid electricity bill 900', 'Spent on Bills', '₹900', [['Name', 'Electricity bill'], ['Account', 'SBI']], 'Yes, save it'],
    ['SBI ATM theke 2000 tullam', 'Moved between your accounts', '₹2,000', [['From', 'SBI'], ['To', 'Cash']], 'Yes, save it'],
    ['Set food budget to 3000', 'Food budget', '', [['Now', 'Not set'], ['New', '₹3,000 a month']], 'Yes, set it'],
  ];
  const chips = $('#chips'), heard = $('#heard'), card = $('#card'), mic = $('#mic');
  let sayRun = 0;
  function showCard([, title, amount, lines, button]) {
    const box = make('div', 'made');
    box.append(make('b', 'made-t', title));
    if (amount) box.append(make('span', 'made-a', amount)); // a change shows only its lines
    lines.forEach(([k, v]) => { const p = make('p'); p.append(make('span', '', k), make('b', '', v)); box.append(p); });
    const ok = make('span', 'btn btn-accent', button); // a picture of the button, not a control
    ok.setAttribute('aria-hidden', 'true');
    card.replaceChildren(box, ok);
  }
  async function say(i) {
    const run = ++sayRun, item = SAID[i];
    $$('button', chips).forEach((b, k) => b.setAttribute('aria-pressed', String(k === i)));
    card.replaceChildren();
    if (calm.matches) { heard.textContent = item[0]; showCard(item); return; }
    mic.classList.add('on');
    heard.textContent = '';
    // Whole letters, so that Bengali signs do not appear on their own.
    const letters = 'Segmenter' in Intl ? [...new Intl.Segmenter('bn').segment(item[0])].map((s) => s.segment) : [...item[0]];
    for (const l of letters) {
      while (paused && run === sayRun) await sleep(200);
      if (run !== sayRun) return;
      heard.textContent += l;
      await sleep(38);
    }
    await sleep(320);
    if (run !== sayRun) return;
    mic.classList.remove('on');
    showCard(item);
  }
  SAID.forEach((item, i) => {
    const b = make('button', '', item[0]);
    b.type = 'button';
    b.setAttribute('aria-pressed', 'false');
    b.addEventListener('click', () => say(i));
    chips.append(b);
  });
  if (calm.matches) say(0); else onceSeen($('#say'), () => { if (!sayRun) say(0); });

  /* Safe to spend: the same sum as in the app, in whole rupees, rounded down. */
  const slider = (k) => $('#s-' + k), bars = ['owe', 'bills', 'left'].map((k) => $('.b-' + k));
  function safe() {
    const [have, owe, bills, days] = ['have', 'owe', 'bills', 'days'].map((k) => Number(slider(k).value));
    const left = Math.max(have - owe - bills, 0);
    $('#v-have').textContent = rupees(have); $('#v-owe').textContent = rupees(owe);
    $('#v-bills').textContent = rupees(bills); $('#v-days').textContent = String(days);
    $('#safe-day').textContent = rupees(Math.floor(left / days));
    const all = Math.max(owe + bills + left, 1);
    [owe, bills, left].forEach((n, i) => { bars[i].style.flexGrow = String(n / all); });
  }
  ['have', 'owe', 'bills', 'days'].forEach((k) => slider(k).addEventListener('input', safe));
  safe();

  /* Shared bill: an equal split, as the app does it, down to the paisa. */
  const BILL = 90000, people = $('#people'), pie = $('#pie'), shares = $('#shares');
  const names = ['Amit', 'Riya', 'Rahul', 'Tapas'], chosen = new Set(['Amit', 'Riya']);
  const NS = 'http://www.w3.org/2000/svg';
  const paise = (p) => '₹' + (p / 100).toLocaleString('en-IN', p % 100 ? { minimumFractionDigits: 2 } : {});
  function drawBill() {
    const all = ['You', ...names.filter((n) => chosen.has(n))], n = all.length;
    const each = Math.floor(BILL / n), extra = BILL - each * n;
    const part = (i) => each + (i < extra ? 1 : 0);
    pie.replaceChildren(...all.map((name, i) => {
      const a = (i / n) * 2 * Math.PI - Math.PI / 2, b = ((i + 1) / n) * 2 * Math.PI - Math.PI / 2, m = (a + b) / 2, out = n > 1 ? 5 : 0;
      const el = document.createElementNS(NS, n > 1 ? 'path' : 'circle');
      if (n > 1) el.setAttribute('d', `M100 100L${100 + 84 * Math.cos(a)} ${100 + 84 * Math.sin(a)}A84 84 0 ${b - a > Math.PI ? 1 : 0} 1 ${100 + 84 * Math.cos(b)} ${100 + 84 * Math.sin(b)}Z`);
      else { el.setAttribute('cx', 100); el.setAttribute('cy', 100); el.setAttribute('r', 84); }
      el.setAttribute('class', 's' + (name === 'You' ? 0 : names.indexOf(name) + 1));
      el.style.setProperty('--x', out * Math.cos(m) + 'px'); el.style.setProperty('--y', out * Math.sin(m) + 'px');
      return el;
    }));
    shares.replaceChildren(...all.map((name, i) => {
      const li = make('li', name === 'You' ? 'mine' : '');
      li.append(make('span', '', name === 'You' ? 'Your share' : name + ' owes you'), make('b', '', paise(part(i))));
      return li;
    }));
  }
  names.forEach((name) => {
    const b = make('button', '', name);
    b.type = 'button';
    b.setAttribute('aria-pressed', String(chosen.has(name)));
    b.addEventListener('click', () => {
      chosen.has(name) ? chosen.delete(name) : chosen.add(name);
      b.setAttribute('aria-pressed', String(chosen.has(name)));
      drawBill();
    });
    people.append(b);
  });
  drawBill();

  /* Feature tour: standard tabs, arrow keys included. */
  const tabs = $$('#tour [role=tab]'), panels = $$('#tour [role=tabpanel]');
  const pick = (i, focusIt) => {
    tabs.forEach((t, k) => { t.setAttribute('aria-selected', String(k === i)); t.tabIndex = k === i ? 0 : -1; });
    panels.forEach((p, k) => { p.hidden = k !== i; p.classList.toggle('show', k === i); });
    if (focusIt) tabs[i].focus();
  };
  tabs.forEach((t, i) => {
    t.addEventListener('click', () => pick(i));
    t.addEventListener('keydown', (e) => {
      const n = tabs.length, to = { ArrowRight: (i + 1) % n, ArrowLeft: (i + n - 1) % n, Home: 0, End: n - 1 }[e.key];
      if (to !== undefined) { e.preventDefault(); pick(to, true); }
    });
  });

  /* FAQ: one answer open at a time. */
  const faqs = $$('.faq details');
  faqs.forEach((d) => d.addEventListener('toggle', () => { if (d.open) faqs.forEach((o) => { if (o !== d) o.open = false; }); }));
})();
