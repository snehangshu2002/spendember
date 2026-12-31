/* The app's screens in HTML, copied from the pictures in docs/images and the sizes in its source. One pixel here is one
   dp there. The screens only show the ledger; what a touch does is in try.js. */
import { money, divide } from './ledger.js';
import { dateIn, sentence } from './try-say.js';

/** Makes an element: h('p.a.b', { id: 'x', class: 'c', onclick: f }, child, 'text'). class adds to the classes of the name;
    children that are false or null are left out. The classes of the phone start with p-, those beside it with t-. */
export function h(tag, attrs, ...children) {
  const [name, ...classes] = tag.split('.'), e = document.createElement(name);
  if (classes.length) e.className = classes.join(' ');
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === false || v == null) continue;
    if (k === 'class') e.classList.add(...v.split(' ').filter(Boolean)); else if (k.startsWith('on')) e[k] = v; else e.setAttribute(k, v === true ? '' : v);
  }
  e.append(...children.flat().filter((c) => c !== false && c != null));
  return e;
}
/* The app's own icons, from ui/Icons.kt. */
const ICONS = {
  home: 'M4 11l8-7 8 7v9h-5v-6H9v6H4z', entries: 'M4 6h16M4 12h16M4 18h10', plan: 'M4 6h16v14H4zM4 11h16M8.5 3.5V8M15.5 3.5V8',
  people: 'M9 4.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7zM2.5 20c0-4 3-5.5 6.5-5.5s6.5 1.5 6.5 5.5M16 5a3.5 3.5 0 0 1 0 6.2M18.5 15c2 .8 3 2.6 3 5',
  accounts: 'M4 8h16v12H4zM4 8l12-4v4M15.5 14h.5', cash: 'M3 7h18v10H3zM12 9.8a2.2 2.2 0 1 0 0 4.4a2.2 2.2 0 1 0 0-4.4M6.5 12h.01M17.5 12h.01',
  in: 'M17 7L7 17M7 9v8h8', out: 'M7 17L17 7M9 7h8v8', swap: 'M7 4L4 7l3 3M4 7h14M17 14l3 3-3 3M20 17H6', reports: 'M5 20v-7M12 20V4M19 20v-11',
  back: 'M19 12H5M11 6l-6 6 6 6', forward: 'M9 6l6 6-6 6', plus: 'M12 5v14M5 12h14', close: 'M6 6l12 12M18 6L6 18', check: 'M5 12.5l4.5 4.5L19 7.5',
  mic: 'M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3',
  settings: 'M4 7h9M17 7h3M15 5a2 2 0 1 0 0 4a2 2 0 1 0 0-4zM4 17h3M11 17h9M9 15a2 2 0 1 0 0 4a2 2 0 1 0 0-4z',
  sun: 'M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M18.7 5.3l-1.4 1.4M6.7 17.3l-1.4 1.4',
  moon: 'M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z',
};
export function svg(box, inner, cls) {
  const holder = document.createElement('div');
  holder.innerHTML = `<svg viewBox="0 0 ${box}" aria-hidden="true"${cls ? ` class="${cls}"` : ''}>${inner}</svg>`;
  return holder.firstChild;
}
export const icon = (name, cls) => svg('24 24', `<path d="${ICONS[name]}"/>`, 'p-i' + (cls ? ' p-' + cls : ''));

/** An amount with a smaller, quieter rupee sign, as the app writes its large figures. */
const big = (text) => { const at = text.indexOf('₹'); return [text.slice(0, at), h('i.p-rs', null, '₹'), text.slice(at + 1)]; };
const minus = (paise) => (paise ? '−' : '') + money(paise);
const plus = (paise) => (paise ? '+' : '') + money(paise);
const days = (n) => (n === 1 ? '1 day' : `${n} days`);
/** The letter that ties a field to its words. */
export const key = (letter) => letter && h('i.t-key', { 'aria-hidden': 'true' }, letter);

/* ---------- Parts ---------- */
const line = (label, value, o = {}) => h('div.p-line' + (o.cls || ''), null, h('span.p-l', null, label, key(o.from)), h('b.p-v', { 'data-n': o.n, lang: o.lang }, value, o.was));
const mark = (what, tone = '') => h('span.p-mark' + tone, { 'aria-hidden': 'true' }, what.length === 1 ? what : icon(what));
/** A row of a list: the round mark, two lines, the amount. */
function row(o) {
  const inner = [mark(o.mark, o.markTone), h('span.p-two', null, h('b', { lang: o.lang }, o.title, o.tag), h('small', { class: o.tone }, o.detail), o.more && h('small', { class: o.tone }, o.more)),
    o.go ? icon('forward', 'go') : h('span.p-amt', { class: o.amountTone }, o.amount, o.was)];
  return o.go ? h('button.p-row', { type: 'button', onclick: o.go, 'data-f': o.f }, inner) : h('div.p-row', { role: 'listitem', 'data-changed': o.changed }, inner);
}

const RINGS = [0, 34].flatMap((x) => [27.2, 21.8, 16.3, 10.9].map((r) => `<circle cx="${207.8 + x}" cy="138.4" r="${r}"/>`)).join('');
const square = ([x, y]) => `<rect x="${201.4 + x * 7.63}" y="${95 + y * 7.63}" width="6.1" height="6.1" rx="1.8"/>`;
const CODE = [[0, 0], [6, 0], [0, 6]].map(([x, y]) => `<rect class="p-o" x="${202.2 + x * 7.63}" y="${95.8 + y * 7.63}" width="19.8" height="19.8" rx="5.3"/>` + square([x + 1, y + 1])).join('') +
  [[4, 0], [4, 2], [0, 4], [2, 4], [4, 4], [6, 4], [8, 4], [5, 5], [7, 6], [4, 7], [6, 7], [8, 8], [5, 8], [8, 6]].map(square).join('');
const NOTE = '<rect class="p-st" x="7" y="7" width="274" height="167.6" rx="14"/><rect x="189.7" y="114.2" width="76.3" height="45.4" rx="4"/><circle cx="227.9" cy="136.9" r="11.8"/><circle class="p-d" cx="202" cy="136.9" r="1.4"/><circle class="p-d" cx="253.8" cy="136.9" r="1.4"/>';
const CHIP = '<rect class="p-g" width="36" height="27" rx="6"/><path d="M12.2 9.5a3 3 0 0 1 3-3h5.6a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3h-5.6a3 3 0 0 1-3-3zM0 9.5h12.2M0 17.5h12.2M23.8 9.5H36M23.8 17.5H36M18 0v6.5M18 20.5V27"/>';
const WAVES = '<path d="M3.5 7.2a4.5 4.5 0 0 1 0 5.6M6.7 4.8a8.5 8.5 0 0 1 0 10.4M9.8 2.4a12.5 12.5 0 0 1 0 15.2M13 0a16.5 16.5 0 0 1 0 20"/>';
/** An account as the thing it stands for: a bank card, a wallet pass, leather for cash. */
function face(a, was) {
  const bank = a.kind === 'Bank';
  return h('span.p-face.p-' + a.kind.toLowerCase(), null,
    svg('288 181.6', bank ? RINGS : a.kind === 'Wallet' ? CODE : NOTE, 'p-art-l'),
    h('span.p-f-top', null, h('span.p-f-badge', null, bank ? a.id : icon(a.kind === 'Cash' ? 'cash' : 'accounts')), h('b', null, a.id), a.kind !== a.id && h('small', null, a.kind.toUpperCase())),
    bank && h('span.p-f-chip', null, svg('36 27', CHIP, 'p-chip'), svg('16 20', WAVES, 'p-waves')),
    bank && h('span.p-f-no', { 'aria-hidden': 'true' }, '•••• •••• •••• 4821'),
    h('b.p-f-sum', null, big(money(a.paise)), was));
}

/** The half circle: how much of the money is left, and the amount for each day in it. */
let shown = 0;
function gauge(safe, was) {
  const g = svg('272 146', '<defs><linearGradient id="t-gg" gradientUnits="userSpaceOnUse" x1="0" x2="272"><stop stop-color="#f97316"/><stop offset="1" stop-color="#f59e0b"/></linearGradient></defs>' +
    '<path class="p-g-rest" d="M12 136a124 124 0 0 1 248 0"/><path class="p-g-now" pathLength="100" d="M12 136a124 124 0 0 1 248 0"/><g class="p-g-tip"><circle cx="12" cy="136" r="5.5"/><circle class="p-g-hole" cx="12" cy="136" r="2.4"/></g>');
  const set = (part) => { g.style.setProperty('--dash', part * 100); g.style.setProperty('--turn', part * 180 + 'deg'); g.classList.toggle('p-none', !part); };
  set(shown); // it goes on from where it stood
  shown = safe.part;
  requestAnimationFrame(() => requestAnimationFrame(() => set(safe.part)));
  return h('div.p-gauge', null, g, h('div.p-g-in', null, h('b.p-sum', { class: safe.left > 0 ? '' : 'p-late', 'data-n': 'day' }, big(money(safe.perDay))), h('span', null, 'a day'), was));
}

/* ---------- Screens ---------- */
/** The late part of a due. Money that comes back clears the oldest first, so what was added here is never late. */
const latePart = (v, d) => {
  const added = v.entries.reduce((sum, e) => sum + (e.kind === 'lent' && e.person === d.name ? e.paise : (e.people && e.people[d.name]) || 0), 0);
  return d.late ? Math.max(d.paise - added, 0) : 0;
};
const budgetLeft = (v) => v.budgets.Food - v.spent.Food; // the app shows it so too: what is left, or over
export const budgetText = (v) => (budgetLeft(v) < 0 ? `${money(-budgetLeft(v))} over` : `${money(budgetLeft(v))} left`);
const budgetTone = (v) => (budgetLeft(v) < 0 ? 'p-late' : v.spent.Food * 100 >= v.budgets.Food * 80 ? 'p-warn' : '');

function home(c) {
  const { v, was, act } = c, tone = budgetTone(v);
  const late = v.dues.map((d) => [d.name, latePart(v, d)]).filter(([, p]) => p > 0);
  const order = ['Cash', 'SBI', 'Paytm'].map((id) => v.accounts.find((a) => a.id === id));
  const fan = h('div.p-fan', { role: 'group', 'aria-label': 'Account cards', tabindex: '0' }, order.map((a) => h('button.p-f-card', { type: 'button', 'data-id': a.id, 'aria-label': `${a.id}, ${money(a.paise)}. Open accounts`, tabindex: '-1', onclick: (e) => act.card(a.id, e.currentTarget) }, face(a, was('acc:' + a.id)))));
  return [
    h('div.p-have', null, h('small.p-caps', null, 'Available now'), h('b.p-sum', null, big(money(v.available))), was('avail'),
      h('p.p-spent', null, `${money(v.today)} spent today, ${money(v.month)} this month`)),
    fan, h('div.p-dots', { 'aria-hidden': 'true' }, order.map(() => h('i'))),
    (late.length > 0 || tone) && h('div.p-slab.p-rows', null,
      late.map(([name, p]) => row({ go: () => act.open('people'), f: 'late', mark: 'people', markTone: '.p-bad', title: `${name} is late with ${money(p)}`, detail: `Expected by ${dateIn(-11)}`, tone: 'p-late' })),
      tone && row({ go: () => act.open('plan'), f: 'food', mark: 'reports', markTone: tone === 'p-late' ? '.p-bad' : '.p-warnm', title: tone === 'p-late' ? 'Food is over budget' : 'Food budget is almost used', detail: tone === 'p-late' ? `${money(-budgetLeft(v))} more than ${money(v.budgets.Food)} this month` : `${money(budgetLeft(v))} left of ${money(v.budgets.Food)} this month`, tone })),
    h('div.p-slab', null, h('h4', null, 'Safe to spend'), gauge(v.safe, was('safe')),
      h('p.p-hint', null, v.safe.left > 0 ? `Lasts ${days(v.plan.days)}, until your salary on ${dateIn(v.plan.days)}. ${money(v.safe.left)} is left after dues and repeating payments.` : `What you owe and your coming bills use up everything until ${dateIn(v.plan.days)}`)),
  ];
}

/* What was in the ledger before the visitor came, as in the pictures. */
const OLD = [
  ['Today', [['Biryani', 'Spent and shared, Cash, 1:20 PM', 90000, 'Spent Lent'], ['Tea', 'Spent, Cash, 9:10 AM', 2000, 'Spent'], ['Auto', 'Spent, Cash, 8:20 AM', 4500, 'Spent']]],
  ['Yesterday', [['Lunch', 'Spent, Cash, 1:15 PM', 15000, 'Spent'], ['Tea', 'Spent, Cash, 9:10 AM', 2000, 'Spent']]],
];
const FILTERS = ['All', 'Spent', 'Received', 'Lent', 'Borrowed', 'Paid back', 'Transfer', 'Unclear'];
function entryRow(e, isNew) {
  const shared = e.kind === 'spent' && Object.keys(e.people || {}).length > 0, from = e.account;
  const kind = { spent: shared ? 'Spent and shared' : 'Spent', lent: 'Lent', received: 'Paid back to you', moved: 'Transfer' }[e.kind];
  return { kinds: { spent: shared ? 'Spent Lent' : 'Spent', lent: 'Lent', received: 'Paid back', moved: 'Transfer' }[e.kind],
    mark: { spent: 'out', lent: 'out', received: 'in', moved: 'swap' }[e.kind], markTone: e.kind === 'received' ? '.p-good' : e.kind === 'moved' ? '.p-quiet' : '',
    title: e.kind === 'moved' ? `${e.account} to ${e.to}` : e.kind === 'lent' || e.kind === 'received' ? e.person : e.title, lang: e.lang,
    tag: isNew && h('i.t-tag', null, 'new'), changed: isNew,
    detail: e.kind === 'moved' ? `${kind}, now` : `${kind}, ${from}, now`,
    amount: (e.kind === 'moved' ? '' : e.kind === 'received' ? '+' : '−') + money(e.paise), amountTone: e.kind === 'received' ? 'p-good' : e.kind === 'moved' ? 'p-quiet' : '' };
}
function entries({ v, st, act, fresh }) {
  const fits = (r) => (st.filter === 'All' || r.kinds.includes(st.filter)) && r.title.toLowerCase().includes(st.find.trim().toLowerCase());
  const mine = v.entries.filter((e) => e.kind !== 'budget').map((e) => entryRow(e, e.id === fresh));
  const parts = OLD.map(([when, list], i) => [when, [...(i ? [] : mine), ...list.map(([title, detail, paise, kinds]) => ({ title, detail, kinds, mark: 'out', amount: '−' + money(paise) }))].filter(fits)]).filter(([, l]) => l.length);
  return [
    h('div.p-narrow-off', null,
      h('input.p-field', { type: 'search', name: 'find', 'aria-label': 'Search entries', placeholder: 'Search name, note or category', autocomplete: 'off', value: st.find, 'data-f': 'find', oninput: (e) => act.find(e.target.value) }),
      h('div.p-filters', { role: 'group', 'aria-label': 'Show' }, FILTERS.map((f) => h('button.p-pill' + (f === 'Unclear' ? '.p-info' : ''), { type: 'button', 'aria-pressed': String(st.filter === f), 'data-f': 'f-' + f, onclick: () => act.filter(f) }, f)))),
    parts.length ? parts.map(([when, list]) => [h('h4.p-day', null, when), h('div.p-slab.p-rows', { role: 'list' }, list.map(row))]) : h('p.p-hint.p-none', null, 'Nothing matches this search and filter.'),
  ];
}

function plan({ v, was, act }) {
  const { safe, plan: p } = v, tone = budgetTone(v);
  return [
    h('div.p-slab', null, h('h4', null, 'Safe to spend'), h('p.p-hint', null, `Salary on ${dateIn(p.days)}`), gauge(safe, was('safe')),
      h('div.p-sums', null, line('Available now', money(v.available), { n: 'have', was: was('avail') }), line('What you owe', minus(p.owe), { n: 'owe' }), line('Repeating before your salary', minus(p.repeating), { n: 'rep' }),
        line(`Left for ${days(p.days)}`, money(safe.left), { n: 'left', cls: '.p-main' + (safe.left > 0 ? '' : '.p-late') })),
      h('p.p-hint', null, h('span', { 'data-n': 'not' }, 'Money still owed to you is not counted.')),
      h('button.p-pillb.p-fit', { type: 'button', 'data-f': 'salary', onclick: act.salary }, 'Change salary day')),
    h('h4.p-day', { id: 't-budgets' }, 'Budgets this month'),
    h('div.p-slab', { 'data-budget': '' }, h('div.p-line.p-main', null, h('span.p-l', null, 'Food'), h('b.p-v', { class: tone }, budgetText(v), was('budget'))),
      h('div.p-prog', { 'aria-hidden': 'true' }, h('i', { class: tone, style: `width:${Math.min((v.spent.Food / Math.max(v.budgets.Food, 1)) * 100, 100)}%` })),
      h('p.p-hint', null, `${money(v.spent.Food)} spent of ${money(v.budgets.Food)}`)),
  ];
}

function people({ v, was }) {
  const owe = v.plan.owe, names = v.dues.map((d) => d.name);
  if (owe && !names.includes('Riya')) names.push('Riya');
  const rows = names.sort().map((name) => {
    const d = v.dues.find((x) => x.name === name), late = d && latePart(v, d) > 0, both = d && owe && name === 'Riya', changed = was('due:' + name);
    if (both) return { mark: name[0], title: name, detail: `Owes you ${plus(d.paise)}`, more: `You owe ${minus(owe)}`, tone: 'p-warn', amount: '', was: changed, changed };
    return d ? { mark: name[0], title: name, detail: late ? 'Owes you, late' : 'Owes you', tone: late ? 'p-late' : '', amount: plus(d.paise), amountTone: late ? 'p-late' : 'p-good', was: changed, changed }
      : { mark: name[0], title: name, detail: 'You owe', amount: minus(owe), amountTone: 'p-warn', was: changed, changed };
  });
  return [
    h('div.p-pair', null, h('div.p-slab', null, mark('in', '.p-good'), h('span.p-l', null, 'To receive'), h('b.p-sum', { class: 'p-good' }, big(plus(v.toReceive))), was('receive')),
      h('div.p-slab', null, mark('out', owe ? '.p-warnk' : '.p-quiet'), h('span.p-l', null, 'To pay'), h('b.p-sum', { class: owe ? 'p-warn' : 'p-quiet' }, big(minus(owe))))),
    rows.length > 0 && h('div.p-slab.p-rows', { role: 'list' }, rows.map(row)),
  ];
}

const accounts = ({ v, was }) => [
  h('div.p-have', null, h('small.p-caps', null, `All your money, in ${v.accounts.length} accounts`), h('b.p-sum', null, big(money(v.available))), was('avail')),
  ['Cash', 'SBI', 'Paytm'].map((id) => h('div.p-slab.p-acc', { 'data-acc': id }, face(v.accounts.find((a) => a.id === id), was('acc:' + id)), h('p.p-hint', null, 'Opened 1 Sep 2026'))),
];

/** The form for a new entry, filled in for the dinner. */
function split({ st, act, bill }) {
  const shares = divide(bill, ['You', ...st.table]), alone = !st.table.length;
  const choice = (text, on, f, role) => h('button.p-choice', { type: 'button', role, tabindex: role === 'radio' && !on ? '-1' : null, 'aria-checked': String(on), 'data-f': text, onclick: f }, on && icon('check'), text);
  return [
    h('div.p-amount', null, h('small', null, 'Amount'), h('b.p-sum', { 'data-n': 'bill' }, big(money(bill)))),
    h('div.p-narrow-off', null, h('p.p-lab', { id: 't-sharing' }, 'Sharing'), h('div.p-two-up', { role: 'radiogroup', 'aria-labelledby': 't-sharing' }, choice('Don’t split', alone, () => act.nobody(), 'radio'), choice('Split equally', !alone, () => act.somebody(), 'radio')),
      h('p.p-lab', { id: 't-who' }, 'People'), h('p.p-hint', null, 'Your own share is included.'),
      h('div.p-wrap-up', { role: 'group', 'aria-labelledby': 't-who' }, st.names.map((n) => choice(n, st.table.includes(n), () => act.toggle(n), 'checkbox')))),
    !alone && h('div.p-slab.p-result', null, h('h4', null, 'Split result'),
      shares.map((s, i) => h('div.p-line' + (i ? '.p-owes' : '.mine'), null, h('span.p-l', null, i ? `${s.name} owes you` : 'Your share'), h('b.p-v', { 'data-n': 's-' + s.name }, money(s.paise)))),
      h('p.p-ok', null, h('span', { 'data-n': 'all' }, `The parts add up to ${money(bill)}`))),
  ];
}

/* ---------- The voice box ---------- */
const head = (title, close) => h('div.p-s-top', null, h('h3', { tabindex: '-1' }, title), h('button.p-round', { type: 'button', 'aria-label': 'Close', 'data-f': 'close', onclick: close }, icon('close')));
function voiceBox({ st, act, said }) {
  const hears = st.screen === 'hear';
  return [head('Say it or ask', act.close),
    h('div.p-langs', { 'aria-hidden': 'true' }, h('span.p-pill', { lang: 'bn', 'data-on': said.lang === 'bn' }, 'বাংলা'), h('span.p-pill', { 'data-on': said.lang !== 'bn' }, 'English')),
    h('button.p-mic', { type: 'button', class: hears ? 'p-on' : '', 'aria-label': hears ? 'Listening' : 'Say the chosen sentence', 'data-f': 'mic', onclick: () => act.say(st.said) }, icon(hears ? 'check' : 'mic')),
    h('p.p-heard', { lang: hears && said.lang }, hears ? sentence(said) : 'Tap and speak'),
    !hears && h('p.p-hint', null, 'Here the microphone stays off. It says the sentence that you chose.')];
}
function card({ v, st, act, said }) {
  const { entry } = said, same = entry.kind === 'budget' && v.budgets.Food === entry.paise;
  const value = (l) => (l.account ? st.account : l.budget ? money(v.budgets.Food) + ' a month' : l.paise ? money(l.paise) + (l.monthly ? ' a month' : '') : l.value);
  return [head('Is this right?', act.close),
    h('p.p-quote', { lang: said.lang }, '“', said.words.map((w) => (Array.isArray(w) ? h('mark', { 'data-k': w[1] }, w[0], key(w[1])) : w)), '”'),
    h('div.p-slab.p-made', null, h('h4', null, h('span', { 'data-n': 'title' }, said.title.text), key(said.title.from)),
      said.amount && h('b.p-sum', null, h('span', { 'data-n': 'amount' }, big(money(entry.paise))), key(said.amount)),
      said.lines.map((l) => (l.then ? h('h4.p-then', null, l.then) : line(l.label, value(l), { n: l.label, from: l.from, lang: l.lang })))),
    said.lines.some((l) => l.account) && h('div.p-which', null, h('p.p-lab', { id: 't-acc' }, 'From which account'),
      h('div.p-two-up', { role: 'radiogroup', 'aria-labelledby': 't-acc' }, ['Cash', 'SBI', 'Paytm'].map((a) => h('button.p-choice', { type: 'button', role: 'radio', tabindex: st.account === a ? null : '-1', 'aria-checked': String(st.account === a), 'data-f': 'a-' + a, onclick: () => act.account(a) }, st.account === a && icon('check'), a)))),
    same ? h('p.p-bad-note', null, 'It is already like that.') : h('button.p-main-b', { type: 'button', 'data-f': 'save', 'data-n': 'save', onclick: act.save }, said.yes || 'Yes, save it'),
    h('button.p-pillb', { type: 'button', 'data-f': 'again', onclick: act.again }, said.again || 'Say it again')];
}

const SCREENS = { home, entries, plan, people, accounts, split };
const TITLES = { entries: 'Entries', plan: 'Plan', people: 'People', accounts: 'Accounts', split: 'New entry' };
/** The parts of the phone that change: the header, the page, and the voice box over it. */
export function draw(c) {
  const { st, act } = c, over = ['voice', 'hear', 'card'].includes(st.screen), page = over ? 'home' : st.screen;
  const title = page === 'home' ? h('h3.p-word', { tabindex: '-1' }, 'spend', h('span', null, 'ember')) : h('h3', { tabindex: '-1' }, TITLES[page]);
  return {
    page, over,
    top: page === 'split' ? [h('button.p-round', { type: 'button', 'aria-label': 'Back', 'data-f': 'back', onclick: act.close }, icon('back')), title]
      : [title, h('span.p-round', { 'aria-hidden': 'true' }, icon('settings')), h('button.p-round', { type: 'button', 'aria-label': 'Change between light and dark colours', 'data-f': 'theme', onclick: act.theme }, icon('sun', 'l-sun'), icon('moon', 'l-moon'))],
    body: SCREENS[page](c),
    foot: page === 'split' ? h('button.p-main-b', { type: 'button', 'data-f': 'save', onclick: act.save }, 'Save') : null,
    sheet: over ? (st.screen === 'card' ? card(c) : voiceBox(c)) : null,
  };
}
export const BAR = [['home', 'Home'], ['entries', 'Entries'], ['plan', 'Plan'], ['add', 'Add'], ['people', 'People'], ['accounts', 'Accounts'], ['voice', 'Voice']];
