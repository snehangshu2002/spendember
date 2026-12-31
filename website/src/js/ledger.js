/* The example ledger behind the parts of the page that can be tried. Invented amounts, the same as in the pictures.
   Whole paise only, the rules of docs/PLAN.md, and nothing is stored: a reload starts again.

   An entry is one of
     { kind: 'spent',    title, category, account, paise, people: { Amit: 30000 } }   people: what they owe you of it
     { kind: 'lent',     title, account, paise, person }
     { kind: 'received', title, account, paise, person }      somebody pays you back
     { kind: 'moved',    title, account, to, paise }          between your own accounts
     { kind: 'budget',   title, category, paise }             the limit for a month
   All figures are worked out again from the start and the entries, so Undo can take away any of them. */
const START = {
  accounts: [{ id: 'SBI', kind: 'Bank', paise: 8807100 }, { id: 'Cash', kind: 'Cash', paise: 570500 }, { id: 'Paytm', kind: 'Wallet', paise: 117000 }],
  dues: [{ name: 'Rahul', paise: 100000, late: true }, { name: 'Amit', paise: 30000 }, { name: 'Riya', paise: 30000 }],
  today: 36500, month: 1523300,
  spent: { Food: 119000 }, budgets: { Food: 140000 },
  plan: { owe: 24000, repeating: 700000, days: 5 },
};
const KINDS = ['spent', 'lent', 'received', 'moved', 'budget'];
const whole = (n) => { if (!Number.isSafeInteger(n) || n < 0) throw new RangeError(`not a sum in paise: ${n}`); return n; };

/** An equal split to the paisa. What cannot be divided goes to the first ones, one paisa each. You are the first. */
export function divide(paise, names) {
  const each = Math.floor(whole(paise) / names.length), extra = paise - each * names.length;
  return names.map((name, i) => ({ name, paise: each + (i < extra ? 1 : 0) }));
}

/** What can be spent each day, in whole rupees. Money owed to you is not counted, because it may come late. */
export function safeToSpend({ available, owe, repeating, days }) {
  const left = available - owe - repeating;
  return { left, perDay: Math.max(Math.floor(left / Math.max(days, 1) / 100) * 100, 0), part: available > 0 ? Math.min(Math.max(left / available, 0), 1) : 0 };
}

const inr = (digits) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: digits, maximumFractionDigits: digits });
const RUPEES = inr(0), PAISE = inr(2);
/** ₹1,170 or, with paise, ₹128.58. */
export const money = (paise) => (paise % 100 ? PAISE : RUPEES).format(paise / 100).replace('-', '−');

export function openBook() {
  let entries = [], plan = { ...START.plan }, next = 1, view = null;
  const readers = new Set();
  function work() {
    const accounts = START.accounts.map((a) => ({ ...a })), dues = new Map(START.dues.map((d) => [d.name, { late: false, ...d }]));
    const spent = { ...START.spent }, budgets = { ...START.budgets };
    let { today, month } = START;
    const account = (id) => { const a = accounts.find((x) => x.id === id); if (!a) throw new RangeError(`no account ${id}`); return a; };
    const owes = (name, paise) => { const d = dues.get(name) || { name, paise: 0, late: false }; d.paise += paise; if (d.paise <= 0) dues.delete(name); else dues.set(name, d); };
    for (const e of entries) {
      if (e.kind === 'budget') { budgets[e.category] = e.paise; continue; }
      account(e.account).paise += e.kind === 'received' ? e.paise : -e.paise;
      if (e.kind === 'moved') account(e.to).paise += e.paise;
      if (e.kind === 'lent') owes(e.person, e.paise);
      if (e.kind === 'received') owes(e.person, -e.paise);
      if (e.kind === 'spent') { // only your own share counts as spending
        const others = Object.entries(e.people || {});
        others.forEach(([name, paise]) => owes(name, paise));
        const mine = e.paise - others.reduce((sum, [, paise]) => sum + paise, 0);
        today += mine; month += mine; spent[e.category] = (spent[e.category] || 0) + mine;
      }
    }
    const available = accounts.reduce((sum, a) => sum + a.paise, 0);
    const people = [...dues.values()];
    return { accounts, available, dues: people, toReceive: people.reduce((sum, d) => sum + d.paise, 0), today, month, spent, budgets, plan: { ...plan }, safe: safeToSpend({ available, ...plan }), entries: entries.map((e) => ({ ...e })).reverse() };
  }
  const tell = (why) => { view = work(); readers.forEach((f) => f(view, why)); return view; };
  view = work();
  const book = {
    /** The figures now. Newest entry first. */
    get: () => view,
    /** Calls back after each change with the figures and what happened: { did, id }. Gives a function that stops it. */
    on(f) { readers.add(f); return () => readers.delete(f); },
    add(entry) {
      if (!KINDS.includes(entry.kind)) throw new RangeError(`no kind ${entry.kind}`);
      whole(entry.paise);
      const others = Object.values(entry.people || {}).reduce((sum, n) => sum + whole(n), 0);
      if (others > entry.paise) throw new RangeError('the shares are more than the bill');
      if (entry.kind === 'received') { const due = view.dues.find((d) => d.name === entry.person); if (!due || entry.paise > due.paise) throw new RangeError('more than is owed'); }
      const id = next++, before = entries;
      entries = [...entries, { ...entry, id }];
      try { tell({ did: 'add', id }); } catch (e) { entries = before; view = work(); throw e; }
      return id;
    },
    /** Takes away one entry. A payment back that no longer has a due behind it goes too. */
    undo(id) {
      if (!entries.some((e) => e.id === id)) return false;
      entries = entries.filter((e) => e.id !== id);
      const left = new Map(START.dues.map((d) => [d.name, d.paise])), plus = (n, p) => left.set(n, (left.get(n) || 0) + p);
      entries = entries.filter((e) => {
        if (e.kind === 'lent') plus(e.person, e.paise);
        if (e.kind === 'spent') Object.entries(e.people || {}).forEach(([n, p]) => plus(n, p));
        if (e.kind !== 'received') return true;
        if ((left.get(e.person) || 0) < e.paise) return false;
        plus(e.person, -e.paise); return true;
      });
      tell({ did: 'undo', id });
      return true;
    },
    /** Changes what is owed, what repeats before the salary, or the days until it: { owe, repeating, days }. */
    plan(change) {
      const to = { ...plan, ...change };
      whole(to.owe); whole(to.repeating);
      if (!Number.isInteger(to.days) || to.days < 1 || to.days > 31) throw new RangeError('days: 1 to 31');
      plan = to; tell({ did: 'plan' });
    },
    reset() { entries = []; plan = { ...START.plan }; tell({ did: 'reset' }); },
  };
  return book;
}
/** The one ledger that all parts of the page share. */
export const book = openBook();
