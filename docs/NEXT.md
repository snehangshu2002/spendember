# Next: backup, imports, lock and reports

The plan for the three open rows in the README, made on 28 December 2026. Steps 1, 2, 3 and 6 are built. Reading statement files (steps 4 and 5) waits for samples. [PLAN.md](PLAN.md) still holds the accounting rules; where the two differ, this file wins.

## 1. What was decided

| Question | Answer |
|---|---|
| Who uses it | The author and other people, who download it from GitHub |
| Banks | SBI, PNB and any other bank, so no fixed list |
| Same payment typed and in a statement | Joined, with Undo. If two entries could fit, the app asks |
| ATM withdrawal | Moved from the bank to Cash, not spending |
| Statement files | Excel, CSV and PDF |
| Statement and app disagree | Both amounts are shown, then fixed. Category and notes stay |
| Backup | Only on a tap, with a passphrase and a spare code |
| Lock | Fingerprint, asked again after a time the user chooses |
| Widgets while locked | Adding works, amounts are hidden |
| Reports | By category, month against month, salary to salary, export as PDF and CSV |

## 2. Order

| Step | Build | Needs first |
|---|---|---|
| 1 | Backup and restore | Built |
| 2 | App lock | Built |
| 3 | Import base: matching, joining, payee rules | Built, without screens. The review list comes with step 4 |
| 4 | Excel and CSV statements | A sample statement |
| 5 | PDF statements | Step 4 and a sample PDF |
| 6 | Reports and export | Built |

Backup is first because every later step changes the database. The lock comes before statements, which fill the app with bank data. Each step is one release.

## 3. Backup and restore

**The user sees:** Settings > Backup. The first time: choose a passphrase, then write down a spare code and type part of it back. After that, "Back up now" asks only where to save. If the last backup is over 7 days old and the ledger has changed since, Home and one notification say so.

**The file** (`spendember-2026-12-28.mtbak`, already ignored by Git):

1. A header: format version, database version, salts, and the data key locked twice, once by the passphrase and once by the spare code. Either opens it.
2. The ledger as an SQLCipher database under that random data key, so no readable copy is ever written to storage.
3. A checksum over the whole file (HMAC-SHA256, with a key derived from the data key), so a damaged or changed file is refused.

- The passphrase is stretched with PBKDF2-HMAC-SHA256, 600,000 rounds. It is built into Android, so no new library is needed.
- The spare code is 128 random bits, written as grouped letters and digits with two check characters.
- The two locking keys are kept with `SecretFile`, so later backups need no typing. The passphrase itself is not stored. A new passphrase or code applies to new backups only; old files keep their old ones.
- The copy is made with `sqlcipher_export`. It does not copy `user_version`, so that must be set by hand, or Room treats the file as the wrong version.
- After saving, the file is read back and checked before the app says "Backed up".

**Included:** every ledger table. **Not included:** API keys, downloaded models, and settings kept outside the database.

**Restore:**

1. Pick the file, then enter the passphrase or spare code.
2. Check the checksum, then open a private copy and let the normal migrations upgrade it. Run SQLite's integrity and foreign key checks.
3. Show the date, number of entries and each balance next to what is on the phone now.
4. On confirmation, write a new database under **this phone's** key, restart the app, and swap the files before the database opens. The old one is kept until the user confirms the result looks right.

- A backup from a newer app is refused with "Update the app first".
- Restore is offered on first start, and on the "Your data cannot be opened" screen. There the unreadable database and its key are kept, not replaced.
- If the app stops at any point, the old ledger is still whole.

**Code:** new `backup/` package; small changes to `DatabaseFactory`, `AppGraph`, `StartupViewModel` and `Reminders`.

**Done when:** a backup from one emulator restores on a clean one with identical balances, dues and budgets; wrong passphrase, cut-off file, changed byte and full storage each fail without touching the ledger; and version 1 and 2 databases restore into the current app.

## 4. App lock

- Android's own `BiometricPrompt`: fingerprint or face, with the phone's PIN as the way back in. No separate app PIN, so there is nothing more to forget and no new library.
- Off until turned on in Settings. Turning it on or off asks for the fingerprint. Choices: at once, 1 minute, 5 minutes. After a restart the app is always locked.
- It protects the **screens**. The database key stays usable without a fingerprint, because widgets must write while the app is locked. Settings says this in one line.
- While it is on, the app's screens are hidden from the recent apps view, on Android 13 and newer. Screenshots and screen recording are allowed everywhere.
- Picking a backup or statement file leaves the app for a moment. That trip must not lock it.
- If the phone's own screen lock was removed, the app opens, turns its lock off and says so. Otherwise the user would be shut out.

| While locked | |
|---|---|
| Quick add widget, adding by voice | Works |
| Balance, Today, Dues and Needs review widgets | No amounts and no names; a tap asks for the fingerprint |
| Questions and changes by voice | Ask for the fingerprint first, because answers show balances. So do "gave" and "got" with a person's name, which depend on what is owed |
| Widget links into the app, such as editing an entry | Ask for the fingerprint, then go on to that screen |

**Done when:** each row above is checked on the phone, also after rotation, a restart, and with every time choice.

## 5. Import base

What a statement needs before anything can be saved from it, so that a payment typed in earlier is counted once.

**New tables (database version 4):**

| Table | Holds |
|---|---|
| `account_key` | Account digits that mean one account. An account can have several, such as its debit card |
| `import_item` | One statement row: batch, row number, fingerprint, what was read, state (saved, joined, waiting, ignored), linked entry |
| `import_batch` | One statement file: hash, account, dates, opening and closing balance |
| `payee_rule` | "Payee X is Food", made when the user ticks "always" |
| `statement_layout` | Which column is which, remembered for that kind of file |

**Matching,** in this order:

1. Same account, reference number, direction and amount: the same payment.
2. Different reference numbers: two payments, always kept apart.
3. No reference on one side: same account, direction and amount, at most 3 days apart. One fit joins, several fits ask.
4. An entry already joined to a statement row cannot take a second one.

It works both ways: if the statement came first and the user then types the same payment, the app offers to add the details to it.

**Joining** keeps the typed category, splits, people and notes, and takes the bank's time, payee and reference number. The old values are kept, so Undo gives back two entries, and that pair is never joined again.

**Changes to `LedgerWriter`** (still the only code that writes): join and undo join; correct an amount or date from a statement; a reference number on transfers; and saving a whole batch or nothing. Correcting an amount resizes a single part. If the entry is split or part of a due was paid back, the app asks how to divide the difference.

**Known limit:** if a ₹20 tea was typed under the wrong account and the bank shows another ₹20 payment, they can be joined wrongly. The preview shows each join before it is saved, and Undo takes it back.

## 6. Statements

Any bank, without a fixed list: the app reads the columns and does not need to know the bank.

1. Pick the file with Android's file picker, then choose the account.
2. Find the header row and columns: date, description, debit, credit or amount, balance, reference. If unsure, ask once and remember.
3. Check each row against the running balance, and opening + credits - debits = closing. If this fails, show the first bad row and save nothing.
4. Preview in four groups: already there, new, different, and in the app but not in the statement. The last group is only shown, never deleted.
5. Save everything ticked, or nothing. The same file again adds nothing.

After saving, a payee rule fills in the category, otherwise the entry is Unclear. An ATM withdrawal becomes a transfer to Cash. A debit and a credit of the same amount in two of the user's own accounts are suggested as a transfer. Entries dated before an account's opening date show in lists but do not change its balance, and the preview says so.

- **CSV** and **XLSX** are read with small readers of our own. XLSX is a ZIP of XML files, and Apache POI is very large for a phone app.
- **`.xls`:** banks often export plain text or HTML under this name, which can be read. For the real old Excel format, the app asks for CSV or XLSX until a sample shows it is needed.
- **PDF** comes last, using a library that gives text with its position on the page (PdfBox-Android is the first to try; check its size and licence). The balance check decides whether the reading can be trusted. Scanned pages are not supported. Many bank PDFs have a password, so the app asks for it, uses it once and does not store it.

**Done when:** one real month from `private/` matches the bank's own row count, total debits, total credits and closing balance, and entries already typed in for that month are not counted twice.

## 7. Reports

The bottom bar is full with five sections, so reports open from the spending card on Home.

- Switch between calendar month and salary to salary. A salary day of 31 uses the last day of short months, as `nextPayday` already does.
- Total spent, then each category with its amount and share. A tap shows the entries behind it.
- The last six periods side by side, and the change from the one before. The current period is marked as unfinished.
- Unclear money is always on its own line. Transfers, loans and repayments are never counted as spending.
- Every figure comes from `Balances`, so a report can never disagree with Home.
- Export as CSV (entries) or PDF (the report), saved where the user chooses. The app warns that these files are not encrypted. Text starting with `=`, `+`, `-` or `@` is escaped in the CSV, so a spreadsheet does not run it as a formula.

**Done when:** tests cover refunds, splits, short months and both period types, and exported totals equal the screen.

## 8. Needed from the user

Put these in `private/`, which Git ignores. Change names, account digits and reference numbers, but keep the layout.

- [ ] One month's SBI statement as Excel or CSV
- [ ] One bank PDF

Steps 4 and 5 cannot be finished without them.

## 9. Still open

| Question | Used unless changed |
|---|---|
| Credit cards: buying with one does not take money from the bank, and the app has no card account | Credit card statements are not imported |
| How many old backups to keep | All of them; the user deletes the files |
