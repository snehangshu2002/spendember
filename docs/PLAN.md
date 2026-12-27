# Personal money tracker for Android: end-to-end plan

Working name: **MoneyTrail**. Personal use, one user, one Android phone, all data on the phone.

## 1. What the app must do

| # | Requirement |
|---|---|
| R1 | Show how much money I have now: every bank account plus cash |
| R2 | Read bank SMS and save each credit or debit automatically |
| R3 | Import a bank statement and correct anything the SMS missed |
| R4 | Record cash spending by hand, day by day |
| R5 | Track who owes me, whom I owe, and what has been paid back |
| R6 | Accept voice notes in mixed Bengali and English, such as "gave Rahul 3000" |
| R7 | Show where money went, by day, month, salary cycle, category and person |
| R8 | Work from home screen widgets without opening the full app |
| R9 | Keep everything local: no server, no account, no analytics |

**Not in version 1:** iPhone, multiple users, cloud sync, making payments, investment tracking, Play Store release.

## 2. Main decisions

| Topic | Decision | Reason |
|---|---|---|
| App type | Native Kotlin with Jetpack Compose | SMS, widgets, speech and the on-device model are all native Android features. Flutter is installed on the laptop, but it would need native code for each of these. |
| Widgets | Jetpack Glance (1.2.0 was the latest stable release found) | Written in a Compose style |
| Database | Room (SQLite), encrypted with SQLCipher, key protected by Android Keystore | Reliable local queries and tested migrations |
| Background work | WorkManager | Catch-up SMS scans and backup reminders |
| SMS reading | Fixed rules (regex) per bank | Predictable. A model could invent an amount. |
| Voice parsing | Rules first, small Gemma model only when rules fail | Fast and accurate for normal sentences |
| Internet | **No `INTERNET` permission in the manifest** | Android itself then stops the app from opening network connections |
| Money values | Whole paise in a `Long`, never `Double` | No rounding errors |
| Installation | Installed directly from the laptop with `adb` | Google Play restricts SMS permissions |

## 3. The accounting rule that matters most

**Money leaving an account is not automatically spending.** Each entry, or each part of a split entry, gets one type:

| Type | Example | Counts as spending? |
|---|---|---|
| Expense | Food, shopping, my share of rent, a phone instalment | Yes |
| Transfer | Bank to bank, ATM withdrawal, UPI swapped for cash | No |
| Lent / to receive | A friend's share of a movie ticket | No, creates a due |
| Borrowed / to pay | A friend paid for me | My share is spending, and I owe it |
| Repayment | A friend pays me back | No, reduces the due |
| Income | Salary, interest | No |
| Unclear | Unknown payee | Shown separately until I answer |

One payment often needs a **split**. Example: a ₹10,000 rent payment for five people becomes ₹2,000 expense and ₹8,000 to receive. The parts must always add up to the original payment.

**Balances shown**

- **Available now** = bank balances + cash
- **After dues** = available now + to receive - to pay

These are always two separate numbers. Money not yet received is never shown as money in hand.

## 4. Structure

```text
  Bank SMS ----> SMS parser --------+
  Statement ---> Statement reader --+
  Voice -------> Speech to text ----+--> Candidate --> Duplicate --> Confirm --> Encrypted
                 -> rules -> Gemma  |    entry         check         if needed   database
  Manual/widget --------------------+                                               |
                                                                                    v
                                                      App screens, widgets, reports, backup
```

All sources create the same `CandidateEntry`. Only one component writes to the ledger, so duplicate checks and validation cannot be bypassed.

### Project layout

Start with one Gradle app module and clear packages. Split into modules only if it becomes necessary.

```text
app/src/main/java/.../
  core/        Money, dates, encryption, common types
  data/        Room entities, DAOs, migrations, repositories
  ledger/      Posting, splits, balances, dues (plain Kotlin, no Android code)
  ingest/
    sms/       Receiver, inbox scan, one parser per bank
    statement/ File readers, column mapping, reconciliation
    voice/     Speech recogniser, rule parser, model fallback
  dedupe/      Matching between sources
  classify/    Payee rules and categories
  widget/      Glance widgets and quick-entry activity
  ui/          Compose screens
  backup/      Encrypted export and restore
app/src/test/  Parser, ledger, dedupe and golden-file tests
```

### Data model

| Table | Main fields |
|---|---|
| `account` | id, name, kind (bank/cash/wallet), last 4 digits, opening balance, opening date |
| `entry` | id, account, time, amount in paise, direction, payee, reference number, source, status |
| `split` | id, entry, amount, type, category, person, note |
| `person` | id, name, alternative spellings, UPI handles |
| `due` | id, person, direction, original amount, expected date, origin split |
| `settlement` | id, due, repayment split, amount |
| `category` | id, name, icon, parent |
| `payee_rule` | id, match text, type, category, person, priority |
| `raw_sms` | id, sender, time, body, content hash, parser version, parse result |
| `import_batch` | id, file hash, account, date range, opening and closing balance, status |
| `statement_row` | id, batch, row number, date, description, amount, balance, matched entry |
| `balance_check` | id, account, time, balance reported by SMS, statement or cash count |

Rules enforced in code and tested:

1. Splits of an entry add up to the entry amount.
2. A transfer between my own accounts has two linked sides.
3. A due's remaining amount is calculated from settlements, never typed over.
4. Deletes are soft and can be undone.
5. An import either completes fully or changes nothing.

## 5. How each input works

### 5.1 Bank SMS

1. A receiver gets the new message (`RECEIVE_SMS`).
2. The sender is checked against a list of known bank sender IDs.
3. OTPs, offers, failed payments, payment requests and "will be debited" notices are rejected.
4. The bank's parser extracts amount, direction, account digits, date, payee, reference number and available balance.
5. A clean result is saved automatically. A bank message that cannot be read goes to **Needs review**; it is never silently dropped.
6. If the message gives an available balance, the app compares it with its own balance and shows any gap.

A daily inbox scan (`READ_SMS`) catches messages missed while the phone was off or the app was stopped. The first run can also import old messages from a date I choose.

**Known limit:** a bank may not send an SMS for every small payment. Statement import must fill that gap.

### 5.2 Statement import

1. Pick a file with Android's file picker. Support CSV and XLSX first, then PDF.
2. Detect the columns. If unsure, ask once and remember the mapping for that bank.
3. Check that every row fits the running balance and that opening + credits - debits = closing.
4. Match rows against existing entries.
5. Preview: **already recorded**, **new**, **different**, **in app but not in statement**.
6. Save only after confirmation. Importing the same file again must add nothing.

Test with a real SBI export early. Files may be password protected, and a file named `.xls` may really be plain text.

### 5.3 Duplicate check

| Order | Test | Result |
|---|---|---|
| 1 | Same account, reference number, direction and amount | Same payment, link automatically |
| 2 | No reference: same account, direction, amount and near date, with one possible match | Link and mark as "matched by amount" |
| 3 | Several possible matches | Ask me |
| 4 | Same payee and amount, but different references | Two real payments, keep both |

The statement is the authority for bank amounts and dates. My categories, splits and notes are kept when it updates an entry.

### 5.4 Voice

1. Tap the microphone in the app or on a widget.
2. Android's **on-device** recogniser turns speech into text.
3. Rules look for amount, person, direction and purpose. They understand "3000", "3 হাজার", "teen hajar", "dilam", "pelam", "gave" and "got".
4. If the rules fail, Gemma returns a fixed JSON shape.
5. Safety checks: the amount must exist in the original words, a new person must be confirmed, and missing information stays blank.
6. A confirmation card appears. **Nothing from voice is saved without a tap.**

| Spoken | Suggested entry |
|---|---|
| "Rahul ke 3000 taka dilam, January te debe" | Lent ₹3,000 to Rahul, expected in January |
| "Biriyani 900, Amit er kache 300 pabo" | ₹600 food expense, ₹300 to receive from Amit |
| "Cash e cha 20 taka" | ₹20 food expense from cash |

If a spoken entry matches a recent bank payment, the app offers to **add details to that payment** instead of creating a second one.

**Offline Bengali recognition is not confirmed for this phone.** Test it before building the voice screen. Fallbacks, in order: English or Hindi recognition, Gemma audio input, a bundled offline speech model, then typing one sentence.

### 5.5 Gemma model

- Google's page lists **Gemma 4 E2B at about 2.58 GB**, slightly above the 2 GB target. Test speed and memory on the phone.
- Use LiteRT-LM, which has a Kotlin API.
- The app has no internet, so download the model separately and import it with the file picker.
- Load it only when needed and release it afterwards.
- The app must work fully without it.
- Gemma may suggest a person, purpose or category. It never calculates balances or changes saved entries.

### 5.6 Cash

- An ATM withdrawal moves money from bank to cash. It is not spending.
- Cash spending comes from quick add, voice or a widget.
- **Count cash:** enter what is actually in the wallet. The app records the difference as "unexplained cash", so forgotten spending stays visible.

## 6. Widgets

| Widget | Shows | Actions |
|---|---|---|
| **Balance** | Bank, cash, to receive, last updated | Hide amounts, open app |
| **Quick add** | Favourites such as Tea ₹10, Metro ₹20, Lunch ₹80 | One tap saves a cash entry; custom amount; microphone |
| **Today** | Spent today and this month, top categories | Open today's list |
| **Dues** | People and remaining amounts | Mark received: full or partial |
| **Needs review** | Number of unclear payments and the newest one | Choose food, shopping, lent or other |

- Android widgets do not support a normal typing box or recording inside the widget. Custom amounts and voice open a **small pop-up over the home screen**, not the full app.
- One-tap entries show an Undo option.
- Amounts are hidden by default, because anyone holding the phone can see the home screen.
- Marking a due as received asks whether it came by cash or bank. For bank, it links to the bank credit so the money is not counted twice.
- Widgets read a small summary and refresh after every ledger change.

## 7. App screens

1. **Home:** available now, after dues, spent today and this month, items needing review
2. **Entries:** search and filter; edit, split, attach a person, undo
3. **Add:** amount pad, voice, or one typed sentence
4. **People:** balance and history for each person
5. **Reports:** calendar month or salary cycle; food, online shopping and other categories; unclear money always listed separately
6. **Import:** file, preview, reconciliation result
7. **Settings:** accounts, bank senders, categories, rules, widget favourites, model, lock, backup

## 8. Privacy and safety

- No `INTERNET` permission, analytics, crash uploader or ads. An automated check fails the build if a library adds the permission.
- Encrypted database, plus fingerprint or PIN lock.
- `allowBackup=false`, so Android does not copy the data to the cloud automatically.
- Speech recognition is done by a separate system service. Use only the on-device recogniser; if it is unavailable, do not switch silently to an online one.
- Never store OTP messages. Never write message bodies or amounts to logs.
- **Backup:** an encrypted file protected by a passphrase and saved where I choose. Losing both the phone and the backup, or forgetting the passphrase, means the data cannot be recovered.
- Real statements and SMS never go into Git. The repository uses invented samples; real test files stay in an ignored `private/` folder.

## 9. Build order

Each phase ends with something usable on the phone.

| Phase | Build | Done when |
|---|---|---|
| **0. Phone checks** | Tiny test app for SMS permission, offline Bengali speech, Gemma speed, widget pop-up | Each has a yes/no result on the real phone, and fallbacks are chosen |
| **1. Ledger** | Database, accounts, cash, entries, splits, people, dues, Home and Add screens | A day of cash and a five-way rent split give correct balances |
| **2. SMS** | Receiver, inbox scan, SBI parser, review list, then PNB parser | Sample messages parse correctly; OTPs and failed payments add nothing |
| **3. Statements** | CSV/XLSX, reconciliation, duplicate check, then PDF | The same month from SMS and statement is counted once and matches the bank's closing balance |
| **4. Widgets** | Balance and Quick add, then Dues, Today and Needs review | Tea can be added and a due settled without opening the full app |
| **5. Voice rules** | Speech, rule parser, confirmation card | A list of 50 real sentences is tested; no wrong amount is saved without confirmation |
| **6. Gemma** | Model import, fallback parsing, category suggestions | It improves the failed sentences from phase 5; otherwise leave it out |
| **7. Reports and safety** | Reports, app lock, encrypted backup and restore, database upgrade tests | A backup restores on a clean install with identical totals |

Phases 1 to 4 are the useful first version. **Before relying on the app with real data, bring encrypted backup forward from phase 7.**

## 10. Testing

- **Ledger:** splits, partial repayments, transfers, edits, undo and month boundaries
- **SMS:** anonymised samples for every known format, including messages that must be rejected
- **Duplicates:** SMS then statement, statement then SMS, same file twice, two equal payments on one day
- **Voice:** fixed sentence list with expected amount, person and type
- **Phone:** restart, app stopped, battery saver, no network, full storage
- **Real check:** import one real monthly statement from the ignored `private/` folder. Row count, total debits, total credits and closing balance must match the bank's own summary exactly.

The existing `bank-statement-expense-analysis` skill is a useful reference for balance checks and classification rules.

## 11. Main risks

| Risk | What to do |
|---|---|
| Android blocks SMS permission for a directly installed app | Test in phase 0. If blocked: App info > three-dot menu > **Allow restricted settings**, then grant SMS |
| New Android developer verification rules affect installation | Check the current rules for India before phase 1. Google has described free limited accounts for hobbyists and an advanced installation option. |
| The bank changes its SMS format | Unread messages go to review; add a sample and update the parser; statements remain the final check |
| Battery saver stops background work | Daily inbox scan, plus a scan each time the app opens |
| The model is too slow or large | Keep it optional; rules and manual entry still work |
| Scope grows too large | Finish phases 1 to 4 before starting voice or Gemma |

## 12. Starting point

**Laptop:** Java 17, Android SDK (platforms 34, 35, 36 and 37), `adb` and Flutter are installed. Android Studio was not found in the usual locations. It is optional, because Gradle can build from the command line.

**Default choices, changeable before phase 1**

- Name: MoneyTrail
- App language: English; voice: mixed Bengali and English
- Minimum version: Android 12 (API 31), needed for the on-device speech API
- Banks: SBI first, PNB second
- Reports: salary cycle by default, with calendar month available

**Needed from me**

1. Phone model, Android version, RAM and free storage
2. About 10 to 20 SBI and PNB messages with names, account digits and references changed, covering debit, credit, ATM and failed payments
3. One SBI Excel or CSV export
4. Whether PNB sends SMS to the same phone

### Prompt for the new session

> Read `README.md` and `docs/PLAN.md` fully. Create a new Android project in this repository using Kotlin, Compose, Room and Glance. Do phase 0 only: build a small test app that checks SMS permission, on-device Bengali speech, Gemma loading and a widget that opens a small pop-up. Do not add the INTERNET permission. Ask me to connect the phone by USB when you are ready to install. Report each check as pass or fail, recommend fallbacks, then stop before phase 1.

## Sources

- [Gemma 4 on LiteRT-LM](https://developers.google.com/edge/litert-lm/models/gemma-4)
- [LiteRT-LM overview](https://developers.google.com/edge/litert-lm/overview)
- [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer)
- [Jetpack Glance releases](https://developer.android.com/jetpack/androidx/releases/glance)
- [Android developer verification](https://android-developers.googleblog.com/2026/03/android-developer-verification.html)
- [Google Play SMS permission policy](https://support.google.com/googleplay/android-developer/answer/10208820?hl=en)
- [SMS permission reports on Android 16](https://community.appinventor.mit.edu/t/sendmessagedirect-messagereceived-setting-sms-permissions-on-android-16/173745) (user reports, not official documentation)
