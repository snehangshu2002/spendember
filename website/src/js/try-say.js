/* The six sentences and what the app makes of them. They are cases of the app's own tests, so the words and the results
   stay as they are.

   words:  the sentence in pieces. A piece with a letter is one that matters, and the letter stands again at its field.
   lines:  the fields of the card. from is the letter, note says how the field came about when nobody said it.
   entry:  what "Yes, save it" puts into the ledger. */
const day = (d) => new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }).format(d);
const now = new Date(), january = new Date(now.getFullYear() + (now.getMonth() ? 1 : 0), 0, 31);
/** 5 Jan 2027, so many days from today. */
export const dateIn = (days) => day(new Date(now.getFullYear(), now.getMonth(), now.getDate() + days));

const NOT_SAID = 'Not said. You can change it';
export const SAID = [
  {
    words: [['Biriyani', 'A'], ' ', ['900', 'B'], ', ', ['Amit er kache 300 pabo', 'C']],
    means: 'A bill of 900, and Amit will give me 300 of it.',
    title: { text: 'Shared bill', note: 'Amit owes a part of it' }, amount: 'B',
    lines: [
      { label: 'Name', value: 'Biriyani', from: 'A' },
      { label: 'For', value: 'Food', note: 'The app knows that biriyani is food' },
      { label: 'Your share', paise: 60000, note: 'The bill without Amit’s part' },
      { label: 'Amit owes you', paise: 30000, from: 'C' },
      { label: 'Account', account: true, note: NOT_SAID },
    ],
    entry: { kind: 'spent', title: 'Biriyani', category: 'Food', account: 'SBI', paise: 90000, people: { Amit: 30000 } },
  },
  {
    lang: 'bn',
    words: ['আজ ', ['বাজারে', 'A'], ' ', ['৪৫০ টাকা', 'B'], ' ', ['খরচ হলো', 'C']],
    means: 'Spent 450 taka at the market today.',
    title: { text: 'Spent on Groceries', from: 'C', note: 'was spent' }, amount: 'B',
    lines: [
      { label: 'Name', value: 'বাজার', lang: 'bn', from: 'A', note: 'the market' },
      { label: 'Account', account: true, note: NOT_SAID },
    ],
    entry: { kind: 'spent', title: 'বাজার', lang: 'bn', category: 'Groceries', account: 'Cash', paise: 45000 },
  },
  {
    words: [['Rahul ke', 'A'], ' ', ['3000 taka', 'B'], ' ', ['dilam', 'A'], ', ', ['January te debe', 'C']],
    means: 'Gave Rahul 3000 taka. He will return it in January.',
    title: { text: 'Lent to Rahul', from: 'A', note: 'gave to Rahul' }, amount: 'B',
    lines: [
      { label: 'Account', account: true, note: NOT_SAID },
      { label: 'Expected back by', value: day(january), from: 'C' },
    ],
    entry: { kind: 'lent', title: 'Rahul', account: 'SBI', paise: 300000, person: 'Rahul' },
  },
  {
    words: [['paid', 'A'], ' ', ['electricity bill', 'B'], ' ', ['900', 'C']],
    means: 'An ordinary payment.',
    title: { text: 'Spent on Bills', from: 'A' }, amount: 'C',
    lines: [
      { label: 'Name', value: 'Electricity bill', from: 'B' },
      { label: 'Account', account: true, note: NOT_SAID },
    ],
    entry: { kind: 'spent', title: 'Electricity bill', category: 'Bills', account: 'SBI', paise: 90000 },
  },
  {
    words: [['SBI', 'A'], ' ', ['ATM', 'C'], ' theke ', ['2000', 'B'], ' ', ['tullam', 'C']],
    means: 'Took 2000 out of the SBI cash machine.',
    title: { text: 'Moved between your accounts', note: 'Not counted as spending' }, amount: 'B',
    lines: [
      { label: 'From', value: 'SBI', from: 'A' },
      { label: 'To', value: 'Cash', from: 'C', note: 'took out' },
    ],
    entry: { kind: 'moved', title: 'SBI to Cash', account: 'SBI', to: 'Cash', paise: 200000 },
  },
  {
    words: ['Set ', ['food budget', 'A'], ' to ', ['3000', 'B']],
    means: 'Changes a limit. It is not a payment.',
    title: { text: 'Food budget', from: 'A' },
    lines: [
      { label: 'Now', budget: true, note: 'From the entries so far' },
      { then: 'Will become' },
      { label: 'New', paise: 300000, monthly: true, from: 'B' },
    ],
    yes: 'Yes, set it', again: 'No, say it again',
    entry: { kind: 'budget', title: 'Food budget', category: 'Food', paise: 300000 },
  },
];
/** The words of a letter, as they were said: “Rahul ke … dilam”. */
export const saidAs = (said, letter) => '“' + said.words.filter((w) => w[1] === letter && Array.isArray(w)).map((w) => w[0]).join(' … ') + '”';
export const sentence = (said) => said.words.map((w) => (Array.isArray(w) ? w[0] : w)).join('');
