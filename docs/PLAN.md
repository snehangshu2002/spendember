# Spendember: product and engineering plan

Spendember is a private money tracker for Android: one user, one phone, all data on the phone. This document holds the requirements, accounting rules, architecture, build order and tests. For an overview with screenshots, see the [README](../README.md).

**Built so far:** the ledger, voice, widgets, budgets, repeating entries and reminders. **Not built yet:** backup, bank SMS, statement import, reports and app lock. Sections on those describe the plan, not the current app.

## 1. What the app must do

| # | Requirement |
|---|---|
| R1 | Show how much money is available now: every bank account plus cash |
| R2 | Read bank SMS and save each credit or debit automatically |
| R3 | Import a bank statement and correct anything the SMS missed |
| R4 | Record cash spending by hand, day by day |
| R5 | Track who owes the user, whom the user owes, and what has been paid back |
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
| Voice parsing | Fixed rules, with Gemma 4 E2B on the phone as an optional helper | The rules read every amount, so nothing is invented. The model hears Bengali offline and says what each event was. See 5.5 for the rest |
| Internet | **Off by default. Only for an online provider the user chose, downloading a model, or app updates from GitHub** | The phone may not recognise Bengali offline, and small phones cannot run a model. The network security config lists every address, and the build fails if that changes |
| Money values | Whole paise in a `Long`, never `Double` | No rounding errors |
| Installation | Installed directly from the laptop with `adb` | Google Play restricts SMS permissions |

## 3. The accounting rule that matters most

**Money leaving an account is not automatically spending.** Each entry, or each part of a split entry, gets one type:

| Type | Example | Counts as spending? |
|---|---|---|
| Expense | Food, shopping, the user's share of rent, a phone instalment | Yes |
| Transfer | Bank to bank, ATM withdrawal, UPI swapped for cash | No |
| Lent / to receive | A friend's share of a movie ticket | No, creates a due |
| Borrowed / to pay | A friend paid for the user | The user's share is spending, and is owed |
| Repayment | A friend pays the user back | No, reduces the due |
| Income | Salary, interest | No |
| Unclear | Unknown payee | Shown separately until the user answers |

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
                 -> rules           |    entry         check         if needed   database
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
    voice/     Speech recogniser, rule parser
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
| `budget` | category, monthly limit |
| `repeating` | id, name, amount, category, account, how often, first date, next date |
| `quick_button` | id, name, price (empty asks each time), category, account, place in the row |
| `setting` | name, value; holds the salary day, refused suggestions and the last summary |

Rules enforced in code and tested:

1. Splits of an entry add up to the entry amount.
2. A transfer between the user's own accounts has two linked sides.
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

A daily inbox scan (`READ_SMS`) catches messages missed while the phone was off or the app was stopped. The first run can also import old messages from a date the user chooses.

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
| 3 | Several possible matches | Ask the user |
| 4 | Same payee and amount, but different references | Two real payments, keep both |

The statement is the authority for bank amounts and dates. Categories, splits and notes are kept when it updates an entry.

### 5.4 Voice

1. Tap the microphone in the app or on a widget.
2. Android's **on-device** recogniser turns speech into text. With **smart reading**, Gemma does it on the phone. If the user chose an online provider to hear them, it does it instead.
3. Rules look for amount, person, direction and purpose. They understand "3000", "3 হাজার", "teen hajar", "dilam", "pelam", "gave" and "got".
4. If the rules fail, the app asks for the missing part or offers typing.
5. Safety checks: the amount must exist in the original words, a new person must be confirmed, and missing information stays blank.
6. A confirmation card appears for each event: "canteen 50, Ayan ke 50 dilam" gives two cards, and each can be skipped. **Nothing from voice is saved without a tap.**

| Spoken | Suggested entry |
|---|---|
| "Rahul ke 3000 taka dilam, January te debe" | Lent ₹3,000 to Rahul, expected in January |
| "Biriyani 900, Amit er kache 300 pabo" | ₹600 food expense, ₹300 to receive from Amit |
| "Cash e cha 20 taka" | ₹20 food expense from cash |

**The account is never guessed.** It is filled in only when the sentence names it; otherwise the card asks.

**Money between two people clears what is due first.** If Amit owes ₹300 and gives ₹500, ₹300 clears the due and the card asks whether the other ₹200 was borrowed or received. Typed entries follow the same rule. If nothing is due, money received from a person is asked about, and money given to a person is a loan.

The words the rules know are in `voice/Words.kt`, and the test sentences are in `VoiceParserTest`. Add every sentence that was read wrongly to both.

Once SMS works: if a spoken entry matches a recent bank payment, the app offers to **add details to that payment** instead of creating a second one.

**Offline Bengali does not work on the tablet** (Acer Iconia Tab iM10-22): Bengali is not supported there, and English and Hindi are only available as downloads. The phone is not confirmed. Fallbacks, in order: smart reading, an online provider, English offline, then typing one sentence.

**Who hears and who understands** are two choices on the Settings page (`ui/settings/`, rules in `voice/Hearing.kt`):

| | Choices | Default |
|---|---|---|
| **Hears** | Automatic, the phone model if it hears, Android, Sarvam, OpenAI, Groq | Automatic: the phone model if it hears, otherwise Android. It never goes online |
| **Understands** | Only the rules, a phone model, or a model at any provider | The phone model once it is downloaded, otherwise the rules |

- They can be mixed, such as Sarvam for hearing Bengali and Qwen or Claude for understanding. A phone model can hear while a provider understands.
- If the phone model is missing or cannot start, Android hears instead, never a provider.
- The voice box holds only what is needed while speaking. It says where recordings and sentences go, and has one button that opens Settings.
- Before this was a choice, "online voice" meant Sarvam. An old setup with it on becomes "Sarvam hears", with the key that is already saved. A provider that heard goes on hearing.

**Choosing a model.** The app reads the phone's memory, free storage and chip, and lists the models from small to large (`voice/PhoneModels.kt`): Qwen 3.5 0.8B, 2B and 4B, Gemma 4 E2B and E4B. It suggests Gemma 4 E2B, the one it was tested with, or else the largest that fits.

- Android's download service fetches the file from Hugging Face, by Wi-Fi unless mobile data is allowed. It goes on when the app is closed, and one follower for the whole app checks and uses the finished file, whichever screen is open. The file is used only if its SHA-256 is right.
- Only the Gemma models take a recording. The Qwen models read words, so Android or a provider must hear.
- **Providers** work on any phone with the user's own key, one key for both uses: Sarvam, OpenAI, Gemini, Claude, Groq or OpenRouter. The app asks which models it has now, and uses one to understand only after it answered a test question. Sarvam, OpenAI and Groq also hear.
- A provider gets the sentences the rules are not sure about, spending without a category, and the facts of the summary. It gets recordings only if it was chosen to hear. Never the ledger. Settings says so before the key is entered. The app never switches to an online one by itself.

**Smart reading** uses the chosen model on the phone through LiteRT-LM. What follows was measured with Gemma 4 E2B:

- Each recording is heard twice, with numbers as words and as digits. If the amounts differ, the card asks. Both can still be wrong in the same way, so the card must be checked.
- The rules find every amount, and each amount becomes one event. The model only says what each event was. It cannot add or leave out an amount, and a name that was not said is dropped.
- If the model and the rules disagree about which way the money went, the card asks.
- The model loads when the voice box opens, and stays ready for 5 minutes after it closes unless the phone needs the memory. The box says whether it is loading, and whether it runs on the GPU or the processor. If the app stops twice in a row while it starts, it is turned off.
- To save time, hearing starts in the first short pause and is thrown away if the speaker goes on. The model is asked what happened only when the rules are not sure.
- On a POCO F7 the first start took 14 seconds and later ones about 5. The words show after 0.5 to 1 second, and the card is ready after 1 to 2 seconds.
- Multi-token prediction is off: it saved about a tenth of the time, but misspelled Bengali.

**Hearing by a provider** is optional and off by default:

- It gets the recording and its language, and nothing else. Saved entries, people and balances are never sent, but the recording holds whatever is said, such as names and amounts.
- It starts only after the user enters their own key and chooses it. The voice box says so while it is on.
- The key is encrypted with Android Keystore. The recording stays in memory, is never saved on the phone, and is dropped when the words are back.
- If nobody speaks, nothing is sent. Tapping to finish always sends what was recorded.
- Sarvam uses `saaras:v4` for hearing and its chat API (`/v2/chat/completions`) for understanding. It may use what is sent to improve its models unless that is turned off in the Sarvam account.

### 5.5 Where a language model may help

SMS and statements are read by fixed rules. The model chosen under "Who understands you", on the phone or at a provider, may do four things:

- **Sort a sentence:** something to add, a question, or a change. It is asked only when the rules in `voice/Commands.kt` are not sure, and answers with a kind and words from the sentence. A word or amount that was not said is dropped.
- **Find a category** for spending that neither the rules nor older entries know. It must be one from the list, and the card shows it.
- **Questions** are answered by the app itself (`ui/voice/Answers.kt`), in English, with the entries behind each figure. The model never sees the ledger.
- **Write the weekly or monthly summary** on Home from sentences the app counted (`ledger/Summary.kt`). Text holding a number that is not in those facts is refused, and the app's own sentences stay. It is written once, when the app is opened.

**Changes by voice** cover entries, widget buttons, budgets, the salary day and repeating payments. Each shows what is there now and what it will become, offers other entries that fit, and waits for a tap. Without a model, the rules still understand the usual sentences.

### 5.6 Cash

- An ATM withdrawal moves money from bank to cash. It is not spending.
- Cash spending comes from quick add, voice or a widget.
- **Count cash:** enter what is actually in the wallet. The app records the difference as "unexplained cash", so forgotten spending stays visible.

### 5.7 Budgets, salary day and repeating entries

- **Budget:** a limit for one category in a calendar month. Home warns at 80% and when it is used up.
- **Safe to spend per day:** money available, minus what the user owes, minus repeating entries due before the next salary, divided by the days left. Money owed to the user is not counted, because it may come late.
- **Repeating entries:** suggested on their date and saved only when the user confirms. Each missed date is suggested separately.
- **Due reminders:** a due can have an expected date. Once a day the app checks for dues that became late and repeating entries that fall due, and notifies once for each. Notifications never show amounts, and show no names on a locked screen.

## 6. Widgets

| Widget | Shows | Actions |
|---|---|---|
| **Balance** | Bank, cash, to receive, last updated | Hide amounts, microphone |
| **Quick add** | The user's own buttons, and one thing often bought that has no button yet | One tap saves a button with a price, others ask the amount; add the suggested button; custom; microphone |
| **Say it or ask** | A microphone, and nothing from the ledger | Speak or type to add, ask or change |
| **Today** | Spent today and this month, top categories | Open the app, microphone |
| **Dues** | People and remaining amounts | Mark received: full or partial; microphone |
| **Needs review** | Number of unclear payments and the newest one | Choose the payee's usual category, the most used one, lent or other |

- Android widgets do not support a normal typing box or recording inside the widget. Custom amounts and voice open a **small pop-up over the home screen**, not the full app.
- Buttons are made in the app under Plan, from Custom, by voice, or from the widget's own settings. Anything saved three times in 60 days is suggested.
- One-tap entries show an Undo option.
- Amounts are hidden by default, because anyone holding the phone can see the home screen.
- Marking a due as received asks whether it came by cash or bank. For bank, it links to the bank credit so the money is not counted twice.
- Widgets read a small summary and refresh after every ledger change.

## 7. App screens

The look is warm paper by day and near black by night, with orange for main actions. Cards are soft fills without lines; only main buttons have an outline and a hard shadow. It follows the phone's light or dark setting until the switch on the top bar is used. Shared parts are in `ui/Components.kt`, `ui/InputField.kt` and `ui/theme/`.

1. **Home:** available now, after dues, spent today and this month, items needing review
2. **Entries:** search and filter; edit, split, attach a person, undo
3. **Add:** amount pad, voice, or one typed sentence
4. **Plan:** safe to spend, budgets, repeating entries
5. **People:** balance and history for each person
6. **Reports:** calendar month or salary cycle; food, online shopping and other categories; unclear money always listed separately
7. **Import:** file, preview, reconciliation result
8. **Settings:** opened by a button on the top bar and from the voice box. Now: who hears, who understands, phone models, and providers with their keys. Later: bank senders, rules, lock, backup

## 8. Privacy and safety

- No analytics, crash uploader or ads. The `INTERNET` permission is for the online providers, model downloads and app updates from GitHub. The network security config lists the only addresses that are trusted, and an automated check fails the build if that changes.
- Encrypted database, plus fingerprint or PIN lock.
- `allowBackup=false`, so Android does not copy the data to the cloud automatically.
- Offline speech recognition is done by a separate system service, and only the on-device recogniser is used. If it is unavailable, never switch silently to a provider (see 5.4). Never log a key, recordings, spoken words or what the model writes.
- Never store OTP messages. Never write message bodies or amounts to logs.
- **Backup:** an encrypted file protected by a passphrase and saved where the user chooses. Losing both the phone and the backup, or forgetting the passphrase, means the data cannot be recovered.
- Real statements and SMS never go into Git. The repository uses invented samples; real test files stay in an ignored `private/` folder.

## 9. Build order

Each phase ends with something usable on the phone.

| Phase | Build | Done when |
|---|---|---|
| **0. Phone checks** | Tiny test app for SMS permission, offline Bengali speech, widget pop-up | Each has a yes/no result on the real phone, and fallbacks are chosen |
| **1. Ledger** | Database, accounts, cash, entries, splits, people, dues, Home and Add screens | A day of cash and a five-way rent split give correct balances |
| **Backup** | Encrypted export and restore | A backup restores on a clean install with identical totals |
| **2. SMS** | Receiver, inbox scan, SBI parser, review list, then PNB parser | Sample messages parse correctly; OTPs and failed payments add nothing |
| **3. Statements** | CSV/XLSX, reconciliation, duplicate check, then PDF | The same month from SMS and statement is counted once and matches the bank's closing balance |
| **4. Widgets** (built early) | Balance and Quick add, then Dues, Today and Needs review | Tea can be added and a due settled without opening the full app |
| **5. Voice rules** | Speech, rule parser, confirmation card | A list of 50 real sentences is tested; no wrong amount is saved without confirmation |
| **6. Reports and safety** | Reports, app lock, database upgrade tests | Totals exclude transfers and dues, and an upgrade keeps all data |

Phases 1 to 4 are the useful first version. **Do not rely on the app with real data before the backup step is done.**

## 10. Testing

- **Ledger:** splits, partial repayments, transfers, edits, undo and month boundaries
- **SMS:** anonymised samples for every known format, including messages that must be rejected
- **Duplicates:** SMS then statement, statement then SMS, same file twice, two equal payments on one day
- **Voice:** fixed sentence list with expected amount, person and type; real answers and hearings from Gemma, mistakes included (`EventsTest`); who hears for each choice and what an old setup becomes (`HearingTest`, `SmartReaderTest`); a download finished once (`ModelDownloadsTest`); what is sent to each provider and each failure message, using a pretend connection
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
| Scope grows too large | Finish phases 1 to 4 before starting voice |

## 12. Starting point

**Phone:** POCO F7, 12 GB RAM, HyperOS. Lower-end phones come later.

**Laptop:** Android Studio with its bundled Java 21, Android SDK platforms 35 and 36, and `adb`. Build with `tools\gw.cmd`, which sets Java for that command only. The installed Android Studio is too old to open this project, so build from the command line or update it.

**Default choices, changeable before phase 1**

- Name: Spendember
- App language: English; voice: mixed Bengali and English
- Minimum version: Android 12 (API 31), needed for the on-device speech API
- Banks: SBI first, PNB second
- Reports: salary cycle by default, with calendar month available

**Needed from the user**

1. Phone model, Android version, RAM and free storage
2. About 10 to 20 SBI and PNB messages with names, account digits and references changed, covering debit, credit, ATM and failed payments
3. One SBI Excel or CSV export
4. Whether PNB sends SMS to the same phone

## Sources

- [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer)
- [Jetpack Glance releases](https://developer.android.com/jetpack/androidx/releases/glance)
- [Android developer verification](https://android-developers.googleblog.com/2026/03/android-developer-verification.html)
- [Google Play SMS permission policy](https://support.google.com/googleplay/android-developer/answer/10208820?hl=en)
- [SMS permission reports on Android 16](https://community.appinventor.mit.edu/t/sendmessagedirect-messagereceived-setting-sms-permissions-on-android-16/173745) (user reports, not official documentation)
