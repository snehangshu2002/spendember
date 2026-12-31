/* The parts below "Try it": the home screen with the widgets, and the figures of "What it does". */
import { book, money } from './ledger.js';
import './more-widgets.js';

const fig = (name) => document.querySelector(`#scope [data-fig=${name}]`);
const row = ([name, sum, kind]) => {
  const e = document.createElement('div'), dt = document.createElement('dt'), dd = document.createElement('dd');
  if (kind) e.className = kind;
  dt.textContent = name; dd.textContent = sum; e.append(dt, dd);
  return e;
};
function draw(v) {
  fig('accounts').replaceChildren(...[...v.accounts.map((a) => [a.id, money(a.paise)]), ['Available now', money(v.available), 'sum']].map(row));
  const people = [...v.dues].sort((a, b) => b.paise - a.paise), more = people.length - 4;
  fig('dues').replaceChildren(...[...people.slice(0, 4).map((d) => [d.name, money(d.paise) + (d.late ? ' late' : ''), d.late && 'late']),
    ...(more > 0 ? [[`and ${more} more`, '']] : []), ['To receive', money(v.toReceive), 'sum']].map(row));
  const used = v.spent.Food, most = v.budgets.Food;
  fig('food').textContent = `${money(used)} of ${money(most)}`;
  fig('meter').style.width = Math.min((used / Math.max(most, 1)) * 100, 100) + '%';
  fig('meter').parentElement.classList.toggle('over', used > most);
  fig('repeating').textContent = money(v.plan.repeating);
  fig('month').textContent = money(v.month);
}
draw(book.get());
book.on(draw);
