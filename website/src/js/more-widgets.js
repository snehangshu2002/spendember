/* The six widgets on the home screen. They do what docs/GUIDE.md, part 8, says, with the ledger that the page shares.
   Only Needs review keeps to itself: that ledger has no unclear entry. */
import { book, money } from './ledger.js';

const $ = (s, from = document) => from.querySelector(s), $$ = (s, from = document) => [...from.querySelectorAll(s)];
const make = (tag, props = {}, ...kids) => { const e = Object.assign(document.createElement(tag), props); e.append(...kids); return e; };
const calm = matchMedia('(prefers-reduced-motion: reduce)');
const home = $('#w-home'), say = (text) => { $('#w-say').textContent = text; };

/** An amount with a smaller rupee sign, as large as fits. A figure that changes is seen to change. */
function amount(e, text) {
  if (e.dataset.now === text) return;
  const at = text.indexOf('₹') + 1, first = e.dataset.now === undefined;
  e.dataset.now = text;
  e.style.setProperty('--n', Math.max(text.length, 5));
  e.replaceChildren(make('i', { textContent: text.slice(0, at) }), text.slice(at));
  if (!first && !calm.matches) e.animate([{ opacity: 0.25 }, { opacity: 1 }], { duration: 260, easing: 'ease-out' });
}

/* ---------- Which widget is meant, and what it does ---------- */
const rows = $$('#w-list li'), line = $('#w-line'), wides = matchMedia('(min-width:1280px)');
const widget = (name) => $(`.w[data-w=${name}]`);
function choose(name) {
  rows.forEach((li) => { const on = li.dataset.for === name; li.classList.toggle('on', on); $('button', li).setAttribute('aria-expanded', String(on)); });
  const li = rows.find((r) => r.dataset.for === name);
  line.replaceChildren(make('b', { textContent: $('button', li).textContent }), ' ', $('p', li).textContent);
}
// On a phone that line stays under the bar at the top. Only there does it need a ground of its own.
new IntersectionObserver(([e]) => line.classList.toggle('stuck', e.intersectionRatio < 1 && e.boundingClientRect.top < innerHeight / 2), { rootMargin: '-61px 0px 0px', threshold: [0.5, 1] }).observe(line);
let soon = 0;
$$('.w').forEach((w) => {
  w.addEventListener('pointerover', (e) => { if (e.pointerType === 'mouse') { clearTimeout(soon); soon = setTimeout(choose, 110, w.dataset.w); } });
  w.addEventListener('pointerleave', () => clearTimeout(soon));
  w.addEventListener('focusin', () => choose(w.dataset.w));
  w.addEventListener('pointerdown', () => choose(w.dataset.w));
});
rows.forEach((li) => {
  const name = li.dataset.for, b = $('button', li), light = (on) => widget(name).classList.toggle('lit', on);
  let off = 0;
  b.addEventListener('click', () => { choose(name); turn(widget(name).parentElement); light(true); clearTimeout(off); off = setTimeout(light, 1600, false); });
  b.addEventListener('pointerenter', (e) => { if (e.pointerType === 'mouse') { clearTimeout(off); light(true); } });
  b.addEventListener('focus', () => { if (b.matches(':focus-visible')) { clearTimeout(off); light(true); } });
  ['pointerleave', 'blur'].forEach((t) => b.addEventListener(t, () => light(false)));
});

/* ---------- The two pages, where they are not side by side ---------- */
const pages = $$('.hp', home), turns = $$('#w-pager button'), dots = $$('.dots i');
function turn(page) {
  if (wides.matches) return;
  home.scrollTo({ left: pages.indexOf(page) * home.clientWidth, behavior: calm.matches ? 'instant' : 'smooth' });
}
turns.forEach((b, i) => b.addEventListener('click', () => turn(pages[i])));
let page = 0;
function where() {
  const at = wides.matches ? 0 : Math.round(home.scrollLeft / Math.max(home.clientWidth, 1));
  if (at !== page) { page = at; if (!$(`.w[data-w=${$('#w-list .on').dataset.for}]`, pages[at])) choose($('.w', pages[at]).dataset.w); }
  turns.forEach((b, i) => { b.setAttribute('aria-pressed', String(i === at)); dots[i].classList.toggle('on', i === at); });
}
home.addEventListener('scroll', where, { passive: true });
wides.addEventListener('change', where);

/* ---------- What was saved last, and Undo ---------- */
let done = []; // the entries of these widgets that still stand, and the sorted payment as 'review'
const last = $('#w-last'), lastUndo = $('button', last);
const inCash = (v, id) => v.accounts.find((a) => a.id === id).paise;
function told(v) {
  const id = done.at(-1), e = v.entries.find((x) => x.id === id);
  let text;
  if (id === 'review') text = [`Unexplained cash, ₹120, is ${sorted}`, 'This one is only an example. The figures stay as they are.'];
  else if (e && e.kind === 'received') text = [`${e.person} paid back ${money(e.paise)}`, `${e.account} is now ${money(inCash(v, e.account))}. Still to receive: ${money(v.toReceive)}.`];
  else if (e) text = [`${e.title}, ${money(e.paise)} from ${e.account}`, `${e.account} is now ${money(inCash(v, e.account))}. Spent today: ${money(v.today)}.`];
  $('p', last).replaceChildren(...(text ? [make('b', { textContent: text[0] }), text[1]] : ['Tap a button on a widget. What it saves is written here.']));
  if (!text && document.activeElement === lastUndo) $('#w-own button').focus({ preventScroll: true });
  lastUndo.hidden = !text;
  lastUndo.setAttribute('aria-label', text ? `Undo: ${text[0]}` : 'Undo');
}
lastUndo.addEventListener('click', () => { const id = done.at(-1); if (id === 'review') sort(null); else if (id) book.undo(id); });
function save(entry) { const id = book.add(entry); done.push(id); told(book.get()); return id; }

/* ---------- Balance: hidden until Show, and again after 30 seconds ---------- */
const bal = $('#w-bal'), show = $('#w-show');
let shown = false, timer = 0;
function balance(v) {
  const text = shown ? money(v.available) : '₹••••••';
  amount(bal.firstElementChild, text);
  bal.style.setProperty('--n', text.length);
  bal.lastElementChild.textContent = shown ? text : 'Balance hidden';
  show.textContent = shown ? 'Hide' : 'Show';
  show.setAttribute('aria-label', shown ? 'Hide balance' : 'Show balance');
}
function reveal(on) {
  shown = on; clearTimeout(timer);
  if (on) timer = setTimeout(reveal, 30000, false);
  balance(book.get());
  say(on ? `Available now ${money(book.get().available)}` : 'Balance hidden');
}
show.addEventListener('click', () => reveal(!shown));
bal.addEventListener('click', () => reveal(!shown)); // as in the app; the button does the same for the keyboard

/* ---------- Quick add ---------- */
const own = $('#w-own'), often = $('#w-often'), added = $('#w-added');
const BUTTONS = {
  tea: { title: 'Tea', category: 'Food', paise: 2000 },
  auto: { title: 'Auto', category: 'Transport', paise: 4000 },
  lunch: { title: 'Lunch', category: 'Food', amounts: [80, 120, 150, 200] },
  bazar: { title: 'Bazar', category: 'Groceries', amounts: [150, 300, 450, 600] },
  custom: { amounts: [50, 100, 200, 500] },
};
let undo = 0, known = false; // the entry that Undo takes away, and whether Bazar is a button now
function quick(v) {
  const e = undo && v.entries.find((x) => x.id === undo);
  if (!e) undo = 0;
  const lost = !e && added.contains(document.activeElement);
  added.hidden = !e; often.hidden = !!e || known;
  if (e) { $('span', added).textContent = `${e.title} added`; $('button', added).setAttribute('aria-label', `Undo ${e.title}`); }
  if (lost) $('.wb', own).focus({ preventScroll: true });
}
$('button', added).addEventListener('click', () => book.undo(undo));
$('button', often).addEventListener('click', () => {
  known = true;
  const b = $('[data-b=bazar]', own);
  b.hidden = false; b.focus({ preventScroll: true });
  quick(book.get());
  say('Bazar is a button now');
});
$$('.w-quick [data-b]').forEach((b) => b.addEventListener('click', () => {
  const it = BUTTONS[b.dataset.b];
  if (it.paise) { undo = save({ kind: 'spent', title: it.title, category: it.category, account: 'Cash', paise: it.paise }); quick(book.get()); return; }
  undo = 0; quick(book.get()); // as in the app, the line with Undo goes when the box opens
  const groups = [{ name: 'account', label: 'Paid from', options: ['Cash', 'SBI', 'Paytm'] }];
  if (!it.title) groups.unshift({ name: 'category', label: 'Category', options: ['Food', 'Groceries', 'Transport', 'Shopping', 'Bills'] });
  open(b, { title: it.title || 'Quick add', amounts: it.amounts.map((n) => n * 100), groups }, (paise, f) => {
    const category = it.category || f.category;
    save({ kind: 'spent', title: it.title || category, category, account: f.account, paise });
  });
}));

/* ---------- Dues: the largest first, as many as there is room for ---------- */
const list = $('#w-dues');
function dues(v) {
  const box = list.closest('.wc'), fits = Math.min(Math.max(Math.floor((box.clientHeight - 32 - 48) / 54), 1), 7);
  const people = [...v.dues].sort((a, b) => b.paise - a.paise || a.name.localeCompare(b.name)), more = people.length - fits;
  const had = list.contains(document.activeElement);
  list.replaceChildren(...people.slice(0, fits).map((d) => {
    const b = make('button', { type: 'button', className: 'wb', textContent: 'Received' });
    b.setAttribute('aria-label', `Received from ${d.name}`);
    b.dataset.person = d.name;
    return make('li', { className: d.late ? 'late' : '' }, make('p', {}, d.name, make('b', { textContent: money(d.paise) + (d.late ? ' late' : '') })), b);
  }));
  const note = $('#w-more');
  note.hidden = people.length > 0 && more <= 0;
  note.textContent = people.length ? `and ${more} more` : 'No dues';
  if (had) (list.querySelector('button') || $('.w-dues .mic')).focus({ preventScroll: true });
}
list.addEventListener('click', (e) => {
  const b = e.target.closest('button'), who = b && b.dataset.person;
  if (!who) return;
  const due = book.get().dues.find((d) => d.name === who);
  open(() => $(`[data-person="${who}"]`, list) || $('button', list) || $('.w-dues .mic'), {
    title: 'Received', who: `Received from ${who}`, due, amount: due.paise,
    groups: [{ name: 'account', label: 'Into which account', options: ['SBI', 'Cash'] }], // a wallet is chosen under People, in the app
  }, (paise, f) => save({ kind: 'received', title: 'Paid back', person: who, account: f.account, paise }));
});
new ResizeObserver(() => dues(book.get())).observe(list.closest('.w'));

/* ---------- Today ---------- */
const RENT = 700000; // what the picture of the app says. The ledger here knows only what was spent on food before.
function today(v) {
  amount($('#w-today'), money(v.today)); amount($('#w-month'), money(v.month));
  const n = Math.max(money(v.today).length, money(v.month).length); // both as large as the longer one can be
  ['#w-today', '#w-month'].forEach((s) => $(s).style.setProperty('--n', n));
  const [name, most] = Object.entries(v.spent).reduce((a, b) => (b[1] > a[1] ? b : a), ['Rent', RENT]);
  $('#w-most').textContent = name === 'Rent' || name === 'Food' ? `Most on ${name} ${money(most)}` : '';
}

/* ---------- Needs review ---------- */
let sorted = '';
function sort(as) {
  const from = document.activeElement;
  done = done.filter((id) => id !== 'review');
  if (as) { sorted = as; done.push('review'); }
  $('#w-todo').hidden = !!as;
  $('#w-state').textContent = as ? 'All clear' : '1 unclear';
  $('#w-state').parentElement.classList.toggle('clear', !!as);
  told(book.get());
  if (as && from && from.closest('#w-todo')) lastUndo.focus({ preventScroll: true });
}
$$('#w-todo [data-r]').forEach((b) => b.addEventListener('click', () => {
  const as = b.dataset.r, back = () => ($('#w-todo').hidden ? lastUndo : b);
  if (as === 'Lent') open(back, { title: 'Lent', who: 'Unexplained cash, ₹120', groups: [{ name: 'to', label: 'To whom', options: ['Amit', 'Rahul', 'Riya'] }] }, (_, f) => sort(`lent to ${f.to}`));
  else if (as === 'Other') open(back, { title: 'Spent', who: 'Unexplained cash, ₹120', groups: [{ name: 'as', label: 'Category', options: ['Food', 'Groceries', 'Transport', 'Rent', 'Shopping', 'Bills', 'Health', 'Phone instalment', 'Entertainment', 'Other'], first: 'Other' }] }, (_, f) => sort(`spent on ${f.as}`));
  else sort(`spent on ${as}`);
}));

/* ---------- The small box over the home screen ---------- */
const box = $('#w-box');
let close = () => {}, keys = false;
box.addEventListener('keydown', () => { keys = true; }, true);
box.addEventListener('pointerdown', () => { keys = false; }, true);
/** Whole paise from what was typed, or null. */
function paiseOf(text) {
  const m = /^(\d{1,7})(?:\.(\d{1,2}))?$/.exec(text.replace(/[,\s₹]/g, ''));
  const n = m ? Number(m[1]) * 100 + Number((m[2] || '').padEnd(2, '0')) : 0;
  return n || null;
}
const plain = (paise) => (paise % 100 ? (paise / 100).toFixed(2) : String(paise / 100));

function open(opener, { title, who, due, amount: start, amounts, groups }, done) {
  close(); keys = false;
  const back = typeof opener === 'function' ? opener : () => opener;
  const err = make('p', { className: 'err', id: 'w-err' }); err.setAttribute('role', 'alert');
  const x = make('button', { type: 'button', className: 'wb mic', innerHTML: '<svg aria-hidden="true"><use href="#i-close"/></svg>' });
  x.setAttribute('aria-label', 'Close');
  const form = make('form', { noValidate: true, autocomplete: 'off', tabIndex: -1 }, make('div', { className: 'top' }, make('h3', { id: 'w-box-h', textContent: title }), x));
  form.setAttribute('role', 'dialog'); form.setAttribute('aria-labelledby', 'w-box-h');
  if (who) form.append(make('p', { className: 'to' }, who, ...(due ? [make('b', { className: due.late ? 'late' : '', textContent: money(due.paise) + (due.late ? ' late' : ' due') })] : [])));
  let input;
  if (start || amounts) {
    input = make('input', { id: 'w-amount', name: 'amount', type: 'text', inputMode: 'decimal', value: start ? plain(start) : '', placeholder: '0', maxLength: 10 });
    input.setAttribute('aria-label', 'Amount in rupees'); input.setAttribute('aria-describedby', 'w-err');
    form.append(make('div', { className: 'sum' }, make('span', { textContent: '₹', ariaHidden: 'true' }), input));
  }
  if (amounts) {
    const set = amounts.map((n) => { const b = make('button', { type: 'button', textContent: money(n) }); b.addEventListener('click', () => { input.value = plain(n); mark(); }); return b; });
    const mark = () => { const now = paiseOf(input.value); set.forEach((b, i) => b.setAttribute('aria-pressed', String(amounts[i] === now))); wrong(''); };
    const row = make('div', { className: 'opts set' }, ...set); row.setAttribute('role', 'group'); row.setAttribute('aria-label', 'Set amounts');
    form.append(row); input.addEventListener('input', mark); set.forEach((b) => b.setAttribute('aria-pressed', 'false'));
  } else if (input) input.addEventListener('input', () => wrong(''));
  function wrong(text) { err.textContent = text; if (input) input.setAttribute('aria-invalid', String(!!text)); }
  groups.forEach((g) => form.append(make('fieldset', {}, make('legend', { textContent: g.label }), make('div', { className: 'opts' },
    ...g.options.map((o, i) => make('label', {}, make('input', { type: 'radio', name: g.name, value: o, checked: g.first ? o === g.first : !i }), make('span', { textContent: o })))))));
  form.append(err, make('button', { type: 'submit', className: 'btn btn-accent', textContent: 'Save' }));

  const away = (e) => { if (e.key === 'Escape') { e.stopPropagation(); close(); } };
  close = () => {
    close = () => {};
    const had = box.contains(document.activeElement);
    box.hidden = true; home.inert = false; box.replaceChildren();
    if (had) back().focus({ preventScroll: !keys }); // the page moves only for the keyboard
  };
  x.addEventListener('click', () => close());
  form.addEventListener('keydown', away);
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const paise = input ? paiseOf(input.value) : 0, now = due && book.get().dues.find((d) => d.name === due.name);
    if (due && !now) return close();
    if (input && !paise) { wrong('Enter an amount, such as 120 or 120.50.'); return input.focus(); }
    if (due && paise > now.paise) { wrong(`${due.name} owes you ${money(now.paise)}. Enter that or less.`); return input.focus(); }
    done(paise, Object.fromEntries(new FormData(form)));
    close();
  });
  box.replaceChildren(form); box.hidden = false; home.inert = true;
  form.focus({ preventScroll: true });
}
box.addEventListener('pointerdown', (e) => { if (e.target === box) { e.preventDefault(); close(); } });

/* ---------- Follows the ledger, whoever changes it ---------- */
function draw(v) {
  done = done.filter((id) => id === 'review' || v.entries.some((e) => e.id === id));
  balance(v); quick(v); dues(v); today(v); told(v);
}
draw(book.get());
book.on(draw);
choose('balance');
