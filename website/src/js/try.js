/* "Try it before you install it": the controls beside the phone, and what a touch in the phone does. All figures come
   from the ledger that the page shares, so the parts below this one can change them too, and this one follows.
   try-phone.js draws the screens, try-say.js has the sentences. */
import { book, divide, money } from './ledger.js';
import { SAID, dateIn, saidAs, sentence } from './try-say.js';
import { BAR, budgetText, draw, h, icon, key } from './try-phone.js';

const $ = (id) => document.getElementById(id);
const box = $('say'), phone = $('t-phone'), ctl = $('t-ctl'), side = $('t-side'), foot = $('t-foot'), live = $('t-live');
const wide = matchMedia('(min-width:1100px)'), still = matchMedia('(prefers-reduced-motion:reduce)');
const NAMES = ['Amit', 'Riya', 'Rahul', 'Tapas'];
const BILL = [['Mutton biriyani, 2', 56000], ['Chicken chaap', 22000], ['Firni, 2', 12000]], DINNER = 90000, DRINKS = 10000;

const st = { tab: 'say', screen: 'card', side: 'notes', said: 0, account: SAID[0].entry.account, names: NAMES, table: ['Amit', 'Riya'], drinks: false, filter: 'All', find: '', front: 'SBI' };
let v = book.get(), change = null, timer = 0;
const bill = () => DINNER + (st.drinks ? DRINKS : 0);
const count = (n, one, many = one + 's') => `${n} ${n === 1 ? one : many}`;

/* ---------- What changed ---------- */
/** Every figure that an entry can move, as it is written: key, name, text, and the screen that shows it. */
function figures(x) {
  const f = new Map([['avail', ['Available now', money(x.available), 'home']]]);
  x.accounts.forEach((a) => f.set('acc:' + a.id, [a.id, money(a.paise), 'accounts']));
  const due = new Map(x.dues.map((d) => [d.name, d.paise]));
  [...new Set([...NAMES, ...due.keys()])].forEach((n) => f.set('due:' + n, [`${n} owes you`, money(due.get(n) || 0), 'people']));
  f.set('today', ['Spent today', money(x.today), 'home']);
  f.set('budget', ['Food budget', budgetText(x), 'plan']);
  f.set('safe', ['Safe to spend a day', money(x.safe.perDay), 'plan']);
  f.set('receive', ['', money(x.toReceive)]); // only marked in the phone
  return f;
}
function changed(from, to, why) {
  const a = figures(from), b = figures(to), was = new Map(), rows = [];
  for (const [k, [name, text, screen]] of b) if (a.get(k)[1] !== text) { was.set(k, a.get(k)[1]); if (name) rows.push({ k, name, from: a.get(k)[1], to: text, screen }); }
  const gone = from.entries.filter((e) => !to.entries.some((n) => n.id === e.id)), e = why.did === 'add' ? to.entries.find((x) => x.id === why.id) : gone[0];
  return { did: why.did, id: why.id, entry: e, was, rows };
}
const was = (k) => st.side === 'change' && change && change.was.has(k) && h('small.t-was', null, 'was ', change.was.get(k));
const entryName = (e) => (e.kind === 'lent' ? `Lent to ${e.person}` : e.kind === 'received' ? `${e.person} paid back` : e.title);

/* ---------- The phone ---------- */
const top = h('div.p-top'), body = h('div.p-body'), footer = h('div.p-foot'), bar = h('div.p-bar', { role: 'group', 'aria-label': 'Sections of the app' }), scrim = h('div.p-over', { role: 'group', 'aria-label': 'Voice box' });
const shot = h('div.p-screen', null, h('div.p-status', { 'aria-hidden': 'true' }, h('span', null, '9:30'), h('i')), top, body, footer, bar, scrim, h('i.p-grip', { 'aria-hidden': 'true' }));
BAR.forEach(([id, label]) => bar.append(h('button', { type: 'button', class: id === 'add' ? 'p-add' : '', 'data-to': id, onclick: () => act.bar(id) }, h('span', null, icon({ add: 'plus', voice: 'mic' }[id] || id)), label)));
phone.replaceChildren(shot);
phone.removeAttribute('inert');
phone.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && !scrim.hidden) act.close();
  const group = e.target.closest('[role=radiogroup]'), way = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[e.key];
  if (!group || !way) return;
  e.preventDefault();
  const all = [...group.children], next = all[(all.indexOf(e.target) + way + all.length) % all.length];
  next.focus({ preventScroll: true }); next.click();
});

let page = '', sheetWas = '';
function drawPhone() {
  const focus = phone.contains(document.activeElement) && document.activeElement !== body ? document.activeElement : null, at = focus && (focus.dataset.f || (focus.dataset.to && 'bar'));
  const p = draw({ v, st, act, was, said: SAID[st.said], bill: bill(), fresh: change && change.did === 'add' ? change.id : 0 });
  const same = page === p.page, stood = body.scrollTop, sheetStood = scrim.firstChild ? scrim.firstChild.scrollTop : 0;
  top.replaceChildren(...p.top);
  body.replaceChildren(...p.body.flat(2).filter(Boolean));
  footer.replaceChildren(...(p.foot ? [p.foot] : []));
  footer.hidden = !p.foot;
  bar.hidden = p.page === 'split';
  bar.querySelectorAll('button').forEach((b) => { if (b.dataset.to === p.page) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current'); });
  scrim.hidden = !p.over;
  [top, body, bar].forEach((e) => { e.inert = p.over; });
  scrim.replaceChildren(...(p.sheet ? [h('div.p-sheet', null, p.sheet)] : []));
  const now = st.screen + st.said;
  if (p.sheet && sheetWas === now) scrim.firstChild.scrollTop = sheetStood;
  phone.classList.toggle('p-turned', !same);
  sheetWas = now; page = p.page;
  body.scrollTop = same ? stood : 0;
  setFan();
  if (focus && at !== 'bar') {
    const next = [...phone.querySelectorAll('[data-f]')].find((e) => e.dataset.f === at && !e.closest('[inert]')) || (p.over ? scrim : top).querySelector('h3');
    next.focus({ preventScroll: true });
    if (next.name === 'find') next.setSelectionRange(next.value.length, next.value.length);
  }
}
/** The account cards slide sideways. The one in front lies flat, the others look in from the sides. */
function setFan() {
  const fan = body.querySelector('.p-fan');
  if (!fan) return;
  const cards = [...fan.children], dots = [...body.querySelectorAll('.p-dots i')];
  const turn = () => {
    const front = Math.round(fan.scrollLeft / Math.max(cards[0].offsetWidth, 1));
    cards.forEach((c, i) => { c.dataset.at = String(Math.sign(i - front)); });
    dots.forEach((d, i) => d.classList.toggle('p-on', i === front));
    if (cards[front]) st.front = cards[front].dataset.id;
  };
  fan.scrollLeft = cards.findIndex((c) => c.dataset.id === st.front) * cards[0].offsetWidth;
  fan.addEventListener('scroll', turn, { passive: true });
  turn();
}
/** The words go from the sentence into their fields, once. The letters stay in both places. */
function fly() {
  if (still.matches) return;
  scrim.querySelectorAll('.p-made .t-key').forEach((k) => {
    const field = k.closest('.p-line,.p-sum,h4').querySelector('[data-n]'), word = scrim.querySelector(`mark[data-k="${k.textContent}"]`);
    const a = word.getBoundingClientRect(), b = field.getBoundingClientRect();
    field.animate([{ transform: `translate(${a.left - b.left}px,${a.top - b.top}px)`, opacity: 0.4 }, { transform: 'none', opacity: 1 }], { duration: 380, easing: 'cubic-bezier(.2,.8,.2,1)' });
  });
}

/* ---------- What a touch does ---------- */
const act = {
  /** Shows a sentence in the voice box as it is heard, then the card. */
  say(i) {
    clearTimeout(timer);
    Object.assign(st, { tab: 'say', side: 'notes', screen: 'hear', said: i, account: SAID[i].entry.account });
    render();
    timer = setTimeout(() => { st.screen = 'card'; render(); fly(); tell(readCard()); }, still.matches ? 250 : 650);
  },
  account(a) { st.account = a; render(); },
  save() {
    if (st.screen === 'split') {
      const [, ...others] = divide(bill(), ['You', ...st.table]);
      add({ kind: 'spent', title: 'Dinner', category: 'Food', account: 'SBI', paise: bill(), ...(others.length && { people: Object.fromEntries(others.map((o) => [o.name, o.paise])) }) }, others.length ? 'people' : 'home');
    } else {
      const { entry } = SAID[st.said];
      add({ ...entry, ...('to' in entry || entry.kind === 'budget' ? {} : { account: st.account }), said: st.said }, entry.kind === 'budget' ? 'plan' : 'home');
    }
  },
  again() { clearTimeout(timer); st.screen = 'voice'; render(); },
  close() { clearTimeout(timer); act.open('home'); },
  /** Another screen of the app, for looking. */
  open(screen) { clearTimeout(timer); Object.assign(st, { screen, side: 'change' }); render(); },
  bar(id) {
    if (id === 'plan') act.tab('plan');
    else if (id === 'add') act.tab('split');
    else if (id === 'voice') { Object.assign(st, { tab: 'say', side: 'notes' }); act.again(); focusSheet(); } else act.open(id);
  },
  tab(tab) { clearTimeout(timer); Object.assign(st, { tab, side: 'notes', screen: { say: 'card', plan: 'plan', split: 'split' }[tab] }); render(); },
  card(id, e) {
    if (id === st.front) act.open('accounts');
    else e.parentElement.scrollTo({ left: e.offsetLeft - e.parentElement.firstChild.offsetLeft, behavior: still.matches ? 'auto' : 'smooth' });
  },
  toggle(name) { const at = new Set(st.table); if (!at.delete(name)) at.add(name); st.table = NAMES.filter((n) => at.has(n)); render(); tell(readSplit()); },
  nobody() { st.table = []; render(); },
  somebody() { if (!st.table.length) st.table = ['Amit', 'Riya']; render(); },
  drinks(on) { st.drinks = on; render(); tell(readSplit()); },
  filter(f) { st.filter = f; render(); },
  find(text) { st.find = text; render(); },
  salary() { const days = ctl.querySelector('#t-days'); days.focus({ preventScroll: wide.matches }); },
  theme() { const b = $('theme'); if (b) b.click(); },
};
const focusSheet = () => { const t = scrim.querySelector('h3'); if (t) t.focus({ preventScroll: true }); };
function add(entry, screen) {
  if (entry.kind !== 'budget') st.front = entry.account;
  Object.assign(st, { side: 'change', screen, filter: 'All', find: '' });
  book.add(entry);
  if (entry.kind === 'budget') { const b = body.querySelector('[data-budget]'); body.scrollTop = b.offsetTop - body.clientHeight / 2; }
}

/* ---------- Beside the phone, left ---------- */
const tabs = [...document.querySelectorAll('#t-tabs [role=tab]')];
tabs.forEach((t, i) => {
  t.addEventListener('click', () => act.tab(t.dataset.tab));
  t.addEventListener('keydown', (e) => {
    const to = { ArrowRight: i + 1, ArrowLeft: i - 1, Home: 0, End: tabs.length - 1 }[e.key];
    if (to === undefined) return;
    e.preventDefault();
    const next = tabs[(to + tabs.length) % tabs.length];
    next.focus({ preventScroll: true }); act.tab(next.dataset.tab);
  });
});

const sayers = SAID.map((s, i) => h('button.t-said', { type: 'button', onclick: () => act.say(i) }, h('span', { lang: s.lang }, sentence(s)), h('small', null, h('span', null, s.means), h('b'))));
const slider = (id, label, max, step, set) => {
  const out = h('output', { for: id }), input = h('input', { type: 'range', id, name: id.slice(2), min: 0, max, step, oninput: (e) => set(Number(e.target.value)) });
  return { input, out, row: h('div.t-slide', null, h('label', { for: id }, label), out, input) };
};
const owe = slider('t-owe', 'What you owe', 2000000, 4000, (n) => book.plan({ owe: n }));
const rep = slider('t-rep', 'Repeating before your salary', 6000000, 50000, (n) => book.plan({ repeating: n }));
const cells = Array.from({ length: 32 }, () => h('i'));
const days = { input: h('input', { type: 'range', id: 't-days', name: 'days', min: 1, max: 31, step: 1, oninput: (e) => book.plan({ days: Number(e.target.value) }) }), out: h('output', { for: 't-days' }), end: h('span'), each: h('p.t-each') };
const have = h('b');
const drinks = h('input', { type: 'checkbox', id: 't-drinks', name: 'drinks', onchange: (e) => act.drinks(e.target.checked) });
const total = h('b'), strip = h('div.t-strip', { 'aria-hidden': 'true' });
const seats = NAMES.map((n) => h('li', null, h('label', null, h('input', { type: 'checkbox', name: n, onchange: () => act.toggle(n) }), n))), cut = h('p.t-each.t-cut');
const parts = ['You', ...NAMES].map((n) => h('span', { 'data-who': n }, h('small', null, n), h('b')));
strip.append(...parts);

const panel = (id, ...inside) => h('div', { id: 't-p-' + id, role: 'tabpanel', 'aria-labelledby': 't-t-' + id, class: 't-panel' }, inside);
const panels = {
  say: panel('say', h('p.t-lead', null, 'Choose a sentence. The app shows what it understood, and asks before it saves.'), h('div.t-list', null, sayers)),
  plan: panel('plan', h('p.t-lead', null, 'Move a slider. The sum in the phone is worked out again.'),
    h('div.t-fixed', null, h('span', null, 'Available now', h('small', null, 'Your accounts together. Only an entry changes it.')), have), owe.row, rep.row,
    h('div.t-slide', null, h('label', { for: 't-days' }, 'Days until your salary'), days.out, h('div.t-row', null, cells, days.input), h('p.t-ends', { 'aria-hidden': 'true' }, h('span', null, 'Today'), days.end)), days.each),
  split: panel('split', h('p.t-lead', null, 'You paid for dinner. Say who was at the table.'),
    h('div.t-bill', null, h('table', null, h('caption.sr', null, 'The dinner bill'), h('tbody', null, BILL.map(([n, p]) => h('tr', null, h('th', { scope: 'row' }, n), h('td', null, money(p)))))),
      h('label.t-more', null, drinks, h('span', null, 'Soft drinks came too'), h('span', null, money(DRINKS))),
      h('p.t-total', null, h('span', null, 'You paid, from SBI'), total)),
    h('p.t-who', { 'aria-hidden': 'true' }, 'Who was there with you?'), h('ul.t-seats', { 'aria-label': 'Who was there with you?' }, seats), strip, cut),
};
ctl.replaceChildren(...Object.values(panels));

function drawControls() {
  tabs.forEach((t) => { const on = t.dataset.tab === st.tab; t.setAttribute('aria-selected', String(on)); t.tabIndex = on ? 0 : -1; });
  Object.entries(panels).forEach(([id, p]) => { p.hidden = id !== st.tab; });
  sayers.forEach((b, i) => {
    const n = v.entries.filter((e) => e.said === i).length;
    b.setAttribute('aria-pressed', String(i === st.said));
    b.querySelector('b').textContent = n ? (n > 1 ? `Saved ${n} times` : 'Saved') : '';
  });
  const p = v.plan;
  have.textContent = money(v.available);
  [[owe, p.owe, 2000000], [rep, p.repeating, 6000000]].forEach(([s, n, max]) => {
    s.input.value = n; s.input.style.setProperty('--p', Math.min(n / max, 1)); s.out.textContent = (n ? '−' : '') + money(n); s.input.setAttribute('aria-valuetext', money(n));
  });
  days.input.value = p.days; days.out.textContent = count(p.days, 'day'); days.end.textContent = 'Salary on ' + dateIn(p.days);
  days.input.setAttribute('aria-valuetext', `${count(p.days, 'day')}, salary on ${dateIn(p.days)}`);
  cells.forEach((c, i) => { c.className = i < p.days ? 'p-on' : i === p.days ? 't-pay' : ''; });
  days.each.replaceChildren(h('b', null, money(v.safe.perDay)), p.days === 1 ? ' for the one day that is left' : ` for each of these ${p.days} days`);
  drinks.checked = st.drinks; total.textContent = money(bill());
  const shares = new Map(divide(bill(), ['You', ...st.table]).map((s) => [s.name, money(s.paise)]));
  ['You', ...NAMES].forEach((n, i) => {
    const on = shares.has(n);
    parts[i].classList.toggle('t-off', !on); if (on) parts[i].querySelector('b').textContent = shares.get(n);
    if (i) seats[i - 1].querySelector('input').checked = on;
  });
  const odd = [...shares.values()].filter((x) => x !== shares.get(st.table.at(-1) || 'You')).length;
  cut.textContent = !st.table.length ? 'All of it is yours.' : `${money(bill())} ÷ ${shares.size}.` + (!odd ? ' It divides evenly.' : odd === 1 ? ' One paisa is left over, and you take it.' : ` ${odd} paise are left over, one each for the first ${odd}.`);
}

/* ---------- Beside the phone, right ---------- */
/** A note to a row of the phone: n is the row, name what it is called, said or why where it comes from. */
const note = (n, name, o) => h('li', { 'data-to': n, class: o.letter ? 't-from' : '' }, h('span.t-name', null, name), h('span.t-why', null, key(o.letter), o.said && h('b', { lang: o.lang }, o.said), o.said && o.why ? ', ' : '', o.why));
function notes() {
  if (st.tab === 'plan') {
    const p = v.plan, s = v.safe;
    return ['Where the amount comes from', 'Each line of the sum in the phone, explained.', [
      note('day', 'A day', { why: s.left > 0 ? `${money(s.left)} ÷ ${count(p.days, 'day')}, rounded down` : 'Nothing is left to spend' }),
      note('have', 'Available now', { why: v.accounts.map((a) => `${a.id} ${money(a.paise)}`).join(', ') }),
      note('owe', 'What you owe', { why: p.owe ? 'To Riya. It is under People too' : 'You owe nobody' }),
      note('rep', 'Repeating before your salary', { why: p.repeating ? 'Rent and recharge, still to come' : 'Nothing more to come' }),
      note('left', `Left for ${count(p.days, 'day')}`, { why: 'What the days share' }),
      note('not', 'Not counted', { why: v.toReceive ? `${v.dues.map((d) => d.name).join(', ')}: ${money(v.toReceive)} in all` : 'Nobody owes you now' })]];
  }
  if (st.tab === 'split') {
    const shares = divide(bill(), ['You', ...st.table]);
    return ['Where each part goes', st.table.length ? 'Only your own share counts as spending. The rest waits under People.' : 'With nobody to share with, all of it is your spending.', [
      note('bill', 'The bill', { why: `Leaves SBI in full: ${money(bill())}` }),
      ...(st.table.length ? shares.map((s, i) => { const due = v.dues.find((d) => d.name === s.name); return note('s-' + s.name, i ? s.name : 'Your share', { why: !i ? 'Your spending today' : due ? `Already owes you ${money(due.paise)}` : 'Will be new under People' }); }) : []),
      ...(st.table.length ? [note('all', 'Check', { why: `${count(shares.length, 'part')}, to the paisa` })] : [])]];
  }
  const said = SAID[st.said];
  if (st.screen !== 'card') return ['How it is read', st.screen === 'hear' ? 'Reading the sentence…' : 'Tap the microphone, or choose a sentence.', []];
  const from = (letter, why, lang) => ({ letter, said: saidAs(said, letter), why, lang: lang || said.lang });
  return ['How it was read', 'A letter ties the words to the field that they became.', [
    note('title', 'What happened', said.title.from ? from(said.title.from, said.title.note) : { why: said.title.note }),
    ...(said.amount ? [note('amount', 'Amount', from(said.amount))] : []),
    ...said.lines.filter((l) => l.label).map((l) => note(l.label, l.label, l.from ? from(l.from, l.note) : l.account && st.account !== said.entry.account ? { why: 'You chose it' } : { why: l.note })),
    note('save', said.yes || 'Yes, save it', { why: 'Nothing is saved before you press this' })]];
}
function changeTable() {
  const c = change, rows = c ? c.rows : [...figures(v)].filter(([k, f]) => f[0] && k !== 'budget' && (!k.startsWith('due:') || f[1] !== money(0))).map(([k, f]) => ({ k, name: f[0], to: f[1], screen: f[2] }));
  const title = !c ? 'The figures now' : (c.did === 'undo' ? 'Undone: ' : 'Saved: ') + entryName(c.entry);
  return [h('h3', { tabindex: '-1' }, title),
    h('p.t-lead', null, !c ? 'Nothing is changed yet. Choose a name to see it in the phone.' : rows.length ? 'What changed. Choose a name to see it in the phone.' : 'No figure is different.'),
    rows.length > 0 && h('table.t-diff', null, h('caption.sr', null, title), h('thead', null, h('tr', null, h('th', { scope: 'col' }, h('span.sr', null, 'Figure')), c && h('th', { scope: 'col' }, 'Before'), h('th', { scope: 'col' }, 'Now'))),
      h('tbody', null, rows.map((r) => h('tr', null, h('th', { scope: 'row' }, h('button', { type: 'button', 'data-k': r.k, onclick: () => { if (r.k.startsWith('acc:')) st.front = r.k.slice(4); act.open(r.screen); show(r.k); } }, r.name)), c && h('td', null, r.from), h('td', null, h('b', null, r.to)))))),
    c && c.entry && c.entry.kind === 'moved' && h('p.t-lead', null, `The money only moved. Available now is still ${money(v.available)}.`),
    c && c.entry && c.entry.kind !== 'budget' && c.did === 'add' && h('p.t-lead', null, 'It is also the first one in ', h('button.t-link', { type: 'button', onclick: () => act.open('entries') }, 'Entries'), '.')];
}
/** Brings what a name stands for into view inside the phone. The page itself stays where it is. */
function show(k) {
  const e = body.querySelector(k === 'budget' ? '[data-budget]' : k.startsWith('acc:') ? `[data-acc="${k.slice(4)}"]` : ':scope > :first-child');
  if (e) body.scrollTop = e.offsetTop - 12;
}
function drawSide() {
  const k = side.contains(document.activeElement) && document.activeElement.dataset.k;
  if (st.side === 'change') side.replaceChildren(...changeTable().filter(Boolean));
  else { const [title, lead, list] = notes(); side.replaceChildren(h('h3', null, title), h('p.t-lead', null, lead), h('ul.t-notes', null, list)); }
  if (k) { const b = [...side.querySelectorAll('[data-k]')].find((x) => x.dataset.k === k); if (b) b.focus({ preventScroll: true }); }
  place();
}
/** On a wide page each note stands level with its row, and a line leads to it. */
function place() {
  const list = side.querySelector('.t-notes');
  if (!list) return;
  list.classList.toggle('t-level', wide.matches);
  if (!wide.matches) return;
  const s = side.getBoundingClientRect(), view = (scrim.hidden ? body : scrim.firstChild).getBoundingClientRect(), end = !scrim.hidden || bar.hidden ? view.bottom : bar.getBoundingClientRect().top;
  for (const li of list.children) {
    const to = shot.querySelector(`[data-n="${li.dataset.to}"]`), r = to && to.getBoundingClientRect(), y = r && r.top + r.height / 2;
    li.hidden = !r || y < view.top + 6 || y > end - 6;
    if (r) { li.style.top = y - s.top + 'px'; const k = to.nextElementSibling, from = k && k.matches('.t-key') ? k.getBoundingClientRect().right : r.right; li.style.setProperty('--w', s.left - from - 12 + 'px'); }
  }
}

/* ---------- Below: undo and start again ---------- */
const kept = h('p'), undo = h('button.btn', { type: 'button', onclick: () => { st.side = 'change'; if (['card', 'hear', 'voice', 'split'].includes(st.screen)) st.screen = 'home'; book.undo(v.entries[0].id); focusFoot(undo); } }),
  reset = h('button.btn', { type: 'button', onclick: () => { book.reset(); focusFoot(reset); } }, 'Start again'), back = h('button.btn.t-back', { type: 'button', onclick: () => { act.tab(st.tab); } });
foot.replaceChildren(kept, h('div', null, back, undo, reset));
/** A button that is gone gives the focus to the tab, not to the top of the page. */
function focusFoot(b) { if (b.hidden) tabs.find((t) => t.tabIndex === 0).focus({ preventScroll: true }); }
const START = JSON.stringify(v.plan);
function drawFoot() {
  const n = v.entries.length;
  kept.textContent = n ? `${count(n, 'change')} saved here. The amounts are invented, and a reload clears them.` : 'The amounts are invented, and nothing is stored.';
  undo.hidden = !n;
  if (n) undo.replaceChildren('Undo', h('span', null, entryName(v.entries[0]))); if (n) undo.setAttribute('aria-label', 'Undo ' + entryName(v.entries[0]));
  reset.hidden = !n && JSON.stringify(v.plan) === START;
  back.textContent = { say: 'Another sentence', plan: 'Back to the plan', split: 'Back to the bill' }[st.tab];
}

/* ---------- Together ---------- */
function tell(text) { live.textContent = text; }
function readCard() {
  const s = SAID[st.said];
  return `Is this right? ${s.title.text}${s.amount ? ', ' + money(s.entry.paise) : ''}. ${s.lines.filter((l) => l.label).map((l) => `${l.label}: ${l.account ? st.account : l.budget ? money(v.budgets.Food) : l.paise ? money(l.paise) : l.value}`).join('. ')}. Press “${s.yes || 'Yes, save it'}” in the phone to save it.`;
}
const readSplit = () => divide(bill(), ['You', ...st.table]).map((s) => `${s.name}: ${money(s.paise)}`).join(', ');
function render() {
  box.dataset.tab = st.tab; box.dataset.side = st.side === 'change' && change ? 'change' : 'notes';
  drawControls(); drawPhone(); drawFoot(); drawSide();
}
book.on((now, why) => {
  const before = v;
  v = now;
  change = why.did === 'plan' ? null : changed(before, now, why);
  if (why.did === 'reset') change = null;
  render();
  if (why.did === 'plan') return;
  tell(!change ? 'Back to the start.' : `${change.did === 'undo' ? 'Undone' : 'Saved'}: ${entryName(change.entry)}. ` + change.rows.map((r) => `${r.name}: ${r.to}`).join('. '));
});
body.addEventListener('scroll', () => { if (st.side === 'notes') place(); }, { passive: true });
scrim.addEventListener('scroll', () => place(), { passive: true, capture: true });
new ResizeObserver(() => { setFan(); place(); }).observe(box);
wide.addEventListener('change', render);
if (document.fonts) document.fonts.ready.then(place);
render();
