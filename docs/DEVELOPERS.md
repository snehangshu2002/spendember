# Spendember for developers

This page explains how Spendember is built, where things are in the code, and which rules a change must keep. Spendember is an Android money tracker for one user on one phone. It has no server and no account. For how to use the app, see the [user guide](GUIDE.md). For the design, see [PLAN.md](PLAN.md). Where a document and the code differ, trust the code.

## 1. Requirements and first build

You need:

- Java 21. Android Studio brings its own copy.
- The Android SDK with platform 36, and NDK 28.2.13676358 (**SDK Manager > SDK Tools > NDK**).
- [Rust](https://rustup.rs), with `cargo` on the path. It gets the right version by itself at the first build.
- Git.

The app runs on Android 12 (API 31) and newer. The Gradle wrapper is in the project. Library versions are in [libs.versions.toml](../gradle/libs.versions.toml).

Get the code:

```powershell
git clone https://github.com/snehangshu2002/spendember.git
cd spendember
```

Create a file named `local.properties` in the project folder, with the path of your SDK. Git ignores this file.

```properties
sdk.dir=C:/Users/you/AppData/Local/Android/Sdk
```

### Build on Windows

```powershell
tools\gw.cmd testDebugUnitTest
tools\gw.cmd assembleDebug
tools\gw.cmd installDebug
```

[gw.cmd](../tools/gw.cmd) runs Gradle with the Java inside Android Studio, and changes no system setting. It looks in `C:\Program Files\Android\Android Studio\jbr`. Set `MT_JDK` to use another JDK.

### Build on other systems

Use the wrapper with Java 21:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew installDebug
```

The debug build has the id `com.spendember.app.debug`. It installs next to a release build and has its own data. It also adds a second icon, **Spendember checks**, for speech and widget checks on a new phone. See [the notes for these checks](../app/src/debug/README.md).

## 2. Project map

There is one Gradle module, `app`. All packages below are in `app/src/main/java/com/spendember/app/`.

| Package | What it does | Start with |
|---|---|---|
| (root) | Starts the app and creates the shared objects | [AppGraph.kt](../app/src/main/java/com/spendember/app/AppGraph.kt), [SpendemberApp.kt](../app/src/main/java/com/spendember/app/SpendemberApp.kt), [MainActivity.kt](../app/src/main/java/com/spendember/app/MainActivity.kt) |
| `core` | Money, the database key, stored secrets | [Money.kt](../app/src/main/java/com/spendember/app/core/Money.kt), [DatabaseKeyManager.kt](../app/src/main/java/com/spendember/app/core/crypto/DatabaseKeyManager.kt) |
| `data` | Room tables, migrations, storage | [Entities.kt](../app/src/main/java/com/spendember/app/data/db/Entities.kt), [RoomLedgerStore.kt](../app/src/main/java/com/spendember/app/data/RoomLedgerStore.kt) |
| `ledger` | All money rules, in plain Kotlin | [LedgerWriter.kt](../app/src/main/java/com/spendember/app/ledger/LedgerWriter.kt), [Balances.kt](../app/src/main/java/com/spendember/app/ledger/Balances.kt) |
| `voice` | Speech, reading rules, online providers | [VoiceParser.kt](../app/src/main/java/com/spendember/app/voice/VoiceParser.kt), [Words.kt](../app/src/main/java/com/spendember/app/voice/Words.kt) |
| `ui` | Compose screens and their view models | [SpendemberRoot.kt](../app/src/main/java/com/spendember/app/ui/SpendemberRoot.kt), [Components.kt](../app/src/main/java/com/spendember/app/ui/Components.kt) |
| `widget` | Widgets and the quick entry box | [WidgetUi.kt](../app/src/main/java/com/spendember/app/widget/WidgetUi.kt), [WidgetLogic.kt](../app/src/main/java/com/spendember/app/widget/WidgetLogic.kt) |
| `backup` | Backup files and restore | [BackupService.kt](../app/src/main/java/com/spendember/app/backup/BackupService.kt), [DatabaseSwap.kt](../app/src/main/java/com/spendember/app/backup/DatabaseSwap.kt) |
| `lock` | The app lock | [AppLock.kt](../app/src/main/java/com/spendember/app/lock/AppLock.kt), [LockState.kt](../app/src/main/java/com/spendember/app/lock/LockState.kt) |
| `report` | Report text, PDF and saving files | [ReportExporter.kt](../app/src/main/java/com/spendember/app/report/ReportExporter.kt) |
| `reminder` | The daily check for notices | [Reminders.kt](../app/src/main/java/com/spendember/app/reminder/Reminders.kt) |
| `update` | Looks for new releases on GitHub | [Releases.kt](../app/src/main/java/com/spendember/app/update/Releases.kt) |

`AppGraph` creates each shared object once per process.

## 3. How data flows

Entries from screens, widgets and voice take the same path:

```text
Screens, widgets, voice
        |
        v
CandidateEntry          what someone wants to save
        |
        v
LedgerWriter            checks it, one transaction for each call
        |
        v
Room and SQLCipher      the encrypted database
        |
        v
LedgerSnapshot          the whole ledger, sent again after each change
        |
        v
Balances                every total, calculated from one snapshot
        |
        v
Screens, widgets, reports
```

- **`CandidateEntry`** holds the account, time, amount, direction, source and parts. A move between two accounts uses `TransferRequest` instead.
- **`LedgerWriter`** is the only code that may change the ledger. [DefaultLedgerWriter.kt](../app/src/main/java/com/spendember/app/ledger/DefaultLedgerWriter.kt) does the work. If a check fails, it returns a `LedgerError` and saves nothing.
- **`RefreshingLedgerWriter`** wraps the writer and redraws the widgets after a change that they show.
- **`LedgerStore`** is raw storage. Screens may read its `snapshot`, but must not call its write methods.
- **`LedgerView`** adds what the screens need, such as names and dates. It is built in [LedgerView.kt](../app/src/main/java/com/spendember/app/ui/LedgerView.kt).

An entry can carry an `idempotencyKey`. The key is unique in the database, so a double tap cannot save the same entry twice. Voice entries are refused unless `userConfirmed` is true.

## 4. Accounting rules

### Money is whole paise

`Money` holds a `Long` number of paise. ₹12.50 is `1250`. Never use `Double` or `Float` for money. `Money.splitEvenly` gives leftover paise to the first parts, so nothing is lost.

### Split types

Money that leaves an account is not always spending. Each entry has one or more parts, called splits, and each split has a type. The parts must add up to the full amount.

| Type | Meaning | Counts as spending? |
|---|---|---|
| `EXPENSE`, money out | Something bought | Yes |
| `EXPENSE`, money in | A refund | Yes, it reduces spending |
| `TRANSFER` | A move between the user's own accounts | No |
| `LENT` | Money that someone must pay back | No, it creates a due to receive |
| `BORROWED`, with an account | A cash loan the user got | No, it creates a due to pay |
| `BORROWED`, without an account | A friend paid for the user | Yes, and it creates a due to pay |
| `REPAYMENT` | Money paid back, in either direction | No, it reduces a due |
| `INCOME` | Salary and other money received | No |
| `UNCLEAR` | Not known yet | No, it is shown separately |

This is the rule in `Balances.kt`:

```kotlin
/** How much one split counts as spending. */
fun spending(entry: Entry, split: Split): Money = when {
    split.type == SplitType.EXPENSE && entry.direction == Direction.OUT -> split.amount
    split.type == SplitType.EXPENSE -> -split.amount // refund
    // A friend paid for me: my share is spending. A cash loan has an account, so it is not.
    split.type == SplitType.BORROWED && entry.accountId == null -> split.amount
    else -> Money.ZERO
}
```

### Other rules

- **Available now** is the sum of all accounts that are not archived. **After dues** adds what is to receive and takes away what is to pay. The two are always separate figures.
- What is left of a due is calculated from its settlements. It is never stored.
- A repayment settles the oldest dues of that person first, unless it names one due. It cannot be larger than what is due.
- A transfer is two linked entries, one for each account.
- Deleting is soft: `deletedAt` is set, and the entry can be restored.
- An entry dated before its account was opened appears in lists but does not change the balance.

## 5. Data model

The database file is `spendember.db`. Its version is 4, set in [MoneyDatabase.kt](../app/src/main/java/com/spendember/app/data/db/MoneyDatabase.kt). Amounts are paise, times are epoch milliseconds, dates are ISO text and enums are stored by name.

| Table | Holds |
|---|---|
| `account` | Bank, cash and wallet accounts, with the opening balance |
| `entry` | One movement of money |
| `split` | The parts of an entry |
| `person` | People |
| `due` | Money to receive or to pay, linked to the split that made it |
| `settlement` | Which repayment paid how much of which due |
| `category` | Spending categories |
| `balance_check` | Cash counts |
| `budget` | A monthly limit for a category |
| `repeating` | Repeating payments and their next date |
| `quick_button` | The user's widget buttons |
| `setting` | Small values that belong to the ledger, such as the salary day |
| `account_key` | Account digits that mean one account |
| `import_batch` | One imported statement file |
| `import_item` | One statement row and what became of it |
| `payee_rule` | What payments to one payee are |
| `statement_layout` | Which column is which in a kind of file |
| `refused_match` | Pairs that must not be joined again |

The last six tables are for statement import, which has no screens yet.

### The database key

SQLCipher encrypts the database with a random 32-byte key. A key in the Android Keystore encrypts that key. If the database exists but its key cannot be read, the app says so and offers a restore. It does not delete the old file.

### Change the database

1. Change the entities and raise `SCHEMA_VERSION`.
2. Add a migration in [Migrations.kt](../app/src/main/java/com/spendember/app/data/db/Migrations.kt). Never use destructive migration.
3. Build. Room writes the new schema file to `app/schemas/`. Commit it.
4. Add a test in [MigrationTest.kt](../app/src/androidTest/java/com/spendember/app/data/MigrationTest.kt).
5. If you add a table, add it to the list in `RoomLedgerStore.snapshot`. If not, screens do not see its changes.

## 6. Voice

A sentence is spoken or typed. Then:

1. **Hear.** Android's on-device recogniser turns speech into text. If the user chose a provider to hear, that provider gets the recording instead. If the user got the speech model, [SpeechModel.kt](../app/src/main/java/com/spendember/app/voice/SpeechModel.kt) hears on the phone.
2. **Sort.** [Commands.kt](../app/src/main/java/com/spendember/app/voice/Commands.kt) decides if the sentence is a question, a change, or something to add.
3. **Read.** `VoiceParser` finds amounts, people, accounts and dates. [Events.kt](../app/src/main/java/com/spendember/app/voice/Events.kt) makes one event for each amount, and keeps a shared bill as one event.
4. **Ask a provider, only if needed.** This happens only if the user chose a model. It is asked when the rules are not sure, or when spending has no category.
5. **Confirm.** Each event becomes a card. Nothing is saved or changed without a tap.

The model never supplies an amount. The rules read every amount from the sentence. The model may only say what kind of event it was, which spoken words matter, or which category from the list fits. A person that was not said is dropped. If the provider fails or takes more than 25 seconds, the rules work alone.

The model can also write the summary on Home. The app counts the figures first, and refuses text with a number that is not among them. Questions are answered by the app itself, in [Answers.kt](../app/src/main/java/com/spendember/app/ui/voice/Answers.kt).

### Teach the app a word

1. Add the word to the right set in [Words.kt](../app/src/main/java/com/spendember/app/voice/Words.kt). Sets hold English, Bengali in English letters, and Bengali. Words of questions and changes are in the `Orders` object in `Commands.kt`.
2. Add a `Case` with the sentence to [VoiceParserTest.kt](../app/src/test/java/com/spendember/app/voice/VoiceParserTest.kt). A case has the sentence, the rupees, the kind and the person. Use `null` for what must stay open. For questions and changes, use [CommandsTest.kt](../app/src/test/java/com/spendember/app/voice/CommandsTest.kt).
3. Run `testDebugUnitTest`. Other sentences may use the same word in another way.

Use invented names and amounts.

## 7. Widgets

There are six widgets: Balance, Quick add, Say it or ask, Dues, Today and Needs review. All are written with Glance.

- Five of them extend `LedgerWidget` in `WidgetUi.kt`. It opens the ledger, follows the snapshot, and shows no figures if the ledger cannot be read. **Say it or ask** reads nothing from the ledger.
- Logic that needs no Android is in `WidgetLogic.kt`, so unit tests can cover it.
- [WidgetRefresh.kt](../app/src/main/java/com/spendember/app/widget/WidgetRefresh.kt) redraws these five after a ledger change. Add a new ledger widget to its list.
- A widget cannot have a text field. Typing and speaking open a small box over the home screen, [QuickEntryActivity.kt](../app/src/main/java/com/spendember/app/widget/QuickEntryActivity.kt) or [VoiceActivity.kt](../app/src/main/java/com/spendember/app/ui/voice/VoiceActivity.kt).
- The balance is hidden until the user taps **Show**. It hides again after 30 seconds.
- `hiddenByLock` is true by default. Set it to false only if the widget hides private data by itself.

## 8. Backup and restore

### The file

A backup is a `.mtbak` file. [BackupFormat.kt](../app/src/main/java/com/spendember/app/backup/BackupFormat.kt) writes it in this order:

| Part | Content |
|---|---|
| Header | Format version, database version, date, length, salts, and the data key locked twice |
| Header hash | SHA-256, to tell a damaged header from a wrong passphrase |
| Ledger | An SQLCipher database under a key made from the random data key |
| Checksum | HMAC-SHA256 over everything before it |

Either the passphrase or the spare code opens the data key. The passphrase goes through PBKDF2-HMAC-SHA256 with 600,000 rounds. The spare code holds 128 random bits. The phone keeps the two locking keys encrypted, but not the passphrase or the code. After saving, the app reads the file back and checks it.

API keys and settings outside the database are not in a backup.

### Restore and swap

1. The app copies the file to private storage, unlocks it and checks the checksum.
2. It runs the migrations on this copy, then integrity and foreign key checks. A file from a newer database version is refused.
3. The user sees what is in the backup and confirms.
4. The app writes a new database under this phone's own key, next to the live one, and restarts.
5. Before the database opens, `DatabaseSwap` puts the new file in place with renames only.

If the app stops during the swap, the next start finishes it. The old database stays until the user taps **Keep it** or **Go back** on Home. `DatabaseSwapTest` covers the steps.

## 9. App lock

The lock uses Android's prompt for a fingerprint, face or the phone's screen lock. It is off until the user turns it on. `LockState` has the timing rules without Android code, and `AppLock` connects them to the app.

- The user chooses when it locks: at once, after 1 minute or after 5 minutes. A new process always starts locked.
- It protects the screens, not the database key. Widgets must be able to add entries while the app is locked.
- While the lock is on, the Balance, Dues, Today and Needs review widgets show no data, even if the app is unlocked. Quick add keeps the user's own buttons and their prices.
- Voice can add while locked. Answers, changes and cards that depend on dues ask for the unlock first.
- Before you open a file picker, a permission box or the browser, call `startTrip()`. If you do not, the app may lock when the user comes back.

## 10. Reports

[Reports.kt](../app/src/main/java/com/spendember/app/ledger/Reports.kt) builds a report for a calendar month or from one salary day to the next. All spending comes from `Balances`, so a report and Home show the same figures. Unclear money is always apart from spending.

- [ReportCsv.kt](../app/src/main/java/com/spendember/app/ledger/ReportCsv.kt) writes one row for each split. Text that a spreadsheet could run as a formula is escaped.
- [ReportPdf.kt](../app/src/main/java/com/spendember/app/report/ReportPdf.kt) draws A4 pages with Android's `PdfDocument`.

These files are not encrypted.

## 11. Background work

| Work | When | What it does |
|---|---|---|
| `ReminderWorker` | Once a day, first planned for 9:00 | Tells about late dues, repeating entries and an old backup, each once |
| `UpdateWorker` | Once a day, only if the user turned it on | Asks GitHub for the newest release |
| `HideBalanceWorker` | About 30 seconds after **Show** | Hides the balance on the widget |

Android may run background work later than planned. The reminder check covers the days since it last ran. Notifications show no amounts. With the app lock on, they show no names.

The app does not read SMS. It has no permission for it.

## 12. Online providers

Online providers are off by default and need the user's own key. **Who hears** and **who understands** are two separate choices, in [Hearing.kt](../app/src/main/java/com/spendember/app/voice/Hearing.kt) and [SmartReader.kt](../app/src/main/java/com/spendember/app/voice/SmartReader.kt).

| Provider | Hears | Understands |
|---|---|---|
| Sarvam, OpenAI, Groq | Yes | Yes |
| Google Gemini, Anthropic Claude, OpenRouter | No | Yes |

Keys are encrypted with the Android Keystore. The list of entries, people and balances is never sent.

### The address check

[network_security_config.xml](../app/src/main/res/xml/network_security_config.xml) lists every address the app may use. No certificate is trusted for any other address, so the connection fails.

The build checks this file. `CheckNetworkTask` in [build.gradle.kts](../app/build.gradle.kts) has its own copy of the list. It stops the build if the lists differ, also in order, or if unencrypted connections are allowed. The tasks are `checkDebugNetwork` and `checkReleaseNetwork`. They run before `assemble` and `install`, but not before `testDebugUnitTest`:

```powershell
tools\gw.cmd checkDebugNetwork
```

### Add a provider

1. Add it to the `Provider` enum in [OnlineModels.kt](../app/src/main/java/com/spendember/app/voice/OnlineModels.kt), with its name, base address, key page and note. Give a `caution` if the provider may use the data in a way the user should know. Do not rename an enum value later, because its name is saved.
2. A provider with the same API shape as OpenAI needs no more code for understanding: `/models`, `/chat/completions` and a bearer key. If not, change `OnlineClient`.
3. If it can hear through `/audio/transcriptions`, give it a `Listener`. If not, it needs a client of its own, like [SarvamClient.kt](../app/src/main/java/com/spendember/app/voice/SarvamClient.kt).
4. Add its host to `network_security_config.xml` and to `CheckNetworkTask`, in the same order.
5. Add tests to [OnlineClientTest.kt](../app/src/androidTest/java/com/spendember/app/voice/OnlineClientTest.kt). They use a pretend connection. If the provider hears, also update [HearingTest.kt](../app/src/test/java/com/spendember/app/voice/HearingTest.kt).
6. Explain the new address in the pull request, and update the documents.

The provider then appears in Settings by itself.

## 13. Tests

### Unit tests

These run on your computer and need no phone. They are in `app/src/test`.

```powershell
tools\gw.cmd testDebugUnitTest
```

They cover the ledger rules, reports, statement matching, the backup format, the database swap, lock timing, voice and widget logic. Ledger tests use [InMemoryLedgerStore.kt](../app/src/test/java/com/spendember/app/ledger/InMemoryLedgerStore.kt) in place of Room.

To run one class:

```powershell
tools\gw.cmd testDebugUnitTest --tests "com.spendember.app.voice.VoiceParserTest"
```

### Tests on Android

Tests in `app/src/androidTest` need Android. They cover the encrypted database, migrations, backup and restore, stored secrets, reminders, PDF files, updates and the provider clients.

> Never run these tests on a phone with real data. Gradle uninstalls the app afterwards, and its data goes with it. Use an emulator.

Start an emulator and disconnect every phone. Check that `adb devices` lists only the emulator. Then run:

```powershell
tools\gw.cmd connectedDebugAndroidTest
```

GitHub does not run these tests. The only workflow is the release, and it runs the unit tests. Run both kinds yourself before a change to the database, backup or encryption.

### The speech model

[native/speech](../native/speech/src/lib.rs) is a small bridge in Rust to the TinyASR library, which is copied to [native/tinyasr](../native/tinyasr/ORIGIN.md). Gradle builds it for each processor. The model files are not in the APK: `SpeechModel.kt` downloads them from one fixed version and checks their SHA-256.

`SpeechModelTest` checks the download with invented files. Its last test uses the real model and runs only with `-e realModel true`.

## 14. Releases and signing

[release.yml](../.github/workflows/release.yml) builds a release. It starts from a pushed tag such as `v0.3.0`, or by hand from **Actions > Release APK > Run workflow**. It runs the unit tests, builds and signs the APKs, checks the signatures and publishes a GitHub release.

| File | For |
|---|---|
| `spendember-<version>.apk` | 64-bit phones (arm64) |
| `spendember-<version>-armeabi-v7a.apk` | Old 32-bit phones |

The app looks for these exact names when it checks for updates. If you change them, change `Releases.kt` too.

> The browser downloads updates, and this is on purpose. Installing them from inside the app needs the permission `REQUEST_INSTALL_PACKAGES`. Google Play Protect blocked both builds that had it, 0.3.1 and a test build of 0.5.1, as harmful. It did not block 0.5.0, which does not have it. The code for in-app updates is in commit `9ba5118`.

### The signing key

The owner of the repository runs [setup-signing.ps1](../tools/setup-signing.ps1) once. It makes the key and saves it as two GitHub secrets, `MT_KEYSTORE_BASE64` and `MT_KEYSTORE_PASSWORD`. It needs the `gh` command. Back up the key file and its password. Without the same key, a new version cannot update the installed app.

### Build a release yourself

```powershell
tools\gw.cmd assembleRelease -PsplitApks
```

`-PsplitApks` makes one APK for each processor type. The result is unsigned unless `MT_KEYSTORE_FILE` and `MT_KEYSTORE_PASSWORD` are set. `MT_VERSION_NAME` and `MT_VERSION_CODE` set the version.

## 15. What is not built

**Reading statement files is not built.** The app cannot open Excel, CSV or PDF statements, and has no import screens.

What exists is the part behind it, with unit tests:

- [Matching.kt](../app/src/main/java/com/spendember/app/ledger/Matching.kt) compares statement rows with saved entries. It answers: known, same, ask, different or new.
- [Imports.kt](../app/src/main/java/com/spendember/app/ledger/Imports.kt) has the types for rows, files and payee rules.
- `LedgerWriter` can save a whole file or nothing, join a row to an entry, and undo a join.

No screen calls this code yet. The plan for the next steps is in [NEXT.md](NEXT.md).

## 16. Contribute

Read [CONTRIBUTING.md](../CONTRIBUTING.md) first. For anything larger than a small fix, open an issue before you write code.

It lists the rules that every change must keep. The most important ones: nothing from voice is saved without a tap, nothing goes online unless the user chose it, private data is never logged, and the `ledger` package has no Android code.

Before you open a pull request:

```powershell
git switch -c short-name-of-the-change
tools\gw.cmd testDebugUnitTest assembleDebug
```

Say what changed, why, and how you tested it. Add a unit test for changed logic.

> Never put real statements, balances, names, account numbers or keys in the repository, an issue or a screenshot. Keep private test files in `private/`, which Git ignores.
