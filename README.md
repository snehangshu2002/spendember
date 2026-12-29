<p align="center">
  <img src="docs/images/icon.png" width="112" alt="Spendember icon: a cream rupee coin on orange">
</p>

<h1 align="center">Spendember</h1>

<p align="center">
  A private, offline-first money tracker for Android.<br>
  Record spending in seconds, know who owes whom, and see what is safe to spend until the next salary.
</p>

<p align="center">
  <a href="docs/GUIDE.md"><b>How to use the app: the user guide</b></a>
</p>

<p align="center">
  <b>Android 12+</b> · <b>Kotlin</b> · <b>Jetpack Compose</b> · <b>No account, no server, no analytics</b>
</p>

<p align="center">
  <img src="docs/images/home.png" width="24%" alt="Home: money available, spent today and this month, a late due and the safe daily amount">
  <img src="docs/images/voice-confirm.png" width="24%" alt="Voice: a spoken shared bill shown as a card to confirm">
  <img src="docs/images/plan.png" width="24%" alt="Plan: safe to spend per day and budgets">
  <img src="docs/images/home-dark.png" width="24%" alt="Home in dark colours">
</p>

<p align="center"><sub>Real screenshots of the app, filled with invented data.</sub></p>

## Contents

- [Status](#status)
- [Features](#features)
- [Screens](#screens)
- [Privacy](#privacy)
- [Voice and AI](#voice-and-ai)
- [Build and test](#build-and-test)
- [Project structure](#project-structure)
- [Release](#release)
- [Documentation](#documentation)
- [Contributing](#contributing)
- [Licence](#licence)

## Status

Spendember is in active development.

| Area | State |
|---|---|
| Encrypted ledger, accounts, split bills, dues and repayments | Working |
| Budgets, salary day, repeating entries and due reminders | Working |
| Voice entry, questions and changes in Bengali and English | Working |
| Home screen widgets | Working |
| Encrypted backup and restore | Working |
| App lock | Working |
| Spending reports, with CSV and PDF export | Working |
| Bank statement import | Next. The matching behind it is built, but files cannot be read yet |

> [!WARNING]
> Your data is only on your phone until you save a backup. Go to **Settings > Backup**, and keep the file somewhere other than the phone. If you lose both the passphrase and the spare code, nobody can open it.

## Features

- **One clear balance.** Money available now, across bank accounts, wallets and cash. Money owed to you is always shown apart from it.
- **Fast entry.** Type it, say it, or tap a button on the home screen.
- **Shared bills and loans.** Split a payment, record who owes what, and settle dues in full or in part.
- **Safe to spend.** A daily amount that lasts until the next salary, after dues and repeating payments.
- **Budgets and reminders.** Monthly limits by category, repeating payments, and a notice when a due is late.
- **Reports.** Spending by category, by calendar month or from salary to salary, next to the periods before. Save it as CSV or PDF.
- **Backup.** One locked file, saved where you choose. It opens with your passphrase, or a spare code on paper.
- **App lock.** Fingerprint, face or the phone's PIN. Widgets hide your balance, spending, dues and names, and can still add.
- **Ask your ledger.** "How much did I spend on food this month?" is answered by the app from your own entries.
- **Mixed Bengali and English.** "Biryani 900, Amit er kache 300 pabo" becomes a shared bill with a due.
- **Remembers your account.** A new entry starts with the account you used last.
- **Nothing is saved without a tap.** Everything from voice is shown as a card first.

## Screens

| Entries | People | Accounts | Settings |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/entries.png" width="200" alt="Entries with search and filters"> | <img src="docs/images/people.png" width="200" alt="People: what to receive and what to pay"> | <img src="docs/images/accounts.png" width="200" alt="Accounts: cash, bank and wallet"> | <img src="docs/images/settings.png" width="200" alt="Settings: app updates, voice entry and online providers"> |

### Ask a question

<img src="docs/images/voice-answer.png" width="240" alt="An answer: food spending this month, compared with last month, with the entries behind it">

The answer shows the entries behind each figure, so it can be checked.

### Widgets

| Balance | Quick add | Dues |
|:---:|:---:|:---:|
| <img src="docs/images/widget-balance.png" width="240" alt="Balance widget with the amount shown"> | <img src="docs/images/widget-quick-add.png" width="240" alt="Quick add widget with buttons for tea, lunch and auto"> | <img src="docs/images/widget-dues.png" width="240" alt="Dues widget with a Received button for each person"> |

There are also **Today**, **Needs review** and **Say it or ask** widgets. The balance stays hidden until you tap **Show**. With the app lock on, widgets hide your balances, spending, dues and names. **Quick add** still shows your own buttons and their prices.

## Privacy

- **All saved data stays on the phone.** The database is encrypted with SQLCipher, and its key is protected by the Android Keystore.
- **Backups are encrypted** before they leave the app. API keys and app settings are not in them. A report saved as CSV or PDF is **not** encrypted, and the app says so first.
- **The app lock protects the screens.** The database stays usable while locked, so that widgets can add.
- **Online providers are off by default.** They work only with your own key, and the app says what will be sent before you enter it.
- **App updates come from GitHub**, only when you tap **Check for updates** or turn on **Check for updates every day**. Nothing about you is sent. After version 0.5.0 the app downloads a new version when you tap **Update to version …**, checks it, and Android asks you before it installs. In version 0.5.0 your browser downloads the file.
- **Your list of entries, people and balances is never sent** to anyone.
- **The app never goes online by itself**, unless you turned on the daily check for updates, or let a provider understand you. Then a new summary on Home is sent to that provider when you open the app. If the phone cannot hear you, it says so instead of switching to an online service.
- **Allowed addresses are fixed.** They are listed in [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml), and the build fails if the list changes unnoticed.
- **Amounts are read by fixed rules**, never by a model, so an amount that was not said cannot be added.

## Voice and AI

Voice works without any setup: Android's own recogniser hears you on the phone, and fixed rules read the sentence. This is free and sends nothing.

Many phones do not know Bengali offline. Then type the sentence, or tap the microphone on your keyboard. That is also free, but the maker of the keyboard may get your voice.

An online provider is an extra, with your own key. Once a key is saved, **Settings** offers two separate choices:

| Choice | Options | Default |
|---|---|---|
| **Who hears you** | Android, Sarvam, OpenAI or Groq | Android, on the phone |
| **Who understands you** | Fixed rules, or a model at a provider | Fixed rules |

They can be mixed, for example Sarvam for hearing Bengali and Claude for understanding. Versions up to 0.3.2 could also run a language model on the phone. That code is kept in the `local-llm` branch.

### Online providers

| Provider | Hears | Understands |
|---|:---:|:---:|
| Sarvam, OpenAI, Groq | Yes | Yes |
| Google Gemini, Anthropic Claude, OpenRouter | No | Yes |

- A provider that **hears** you gets each voice recording and its language. A recording holds whatever names and amounts you say.
- A provider that **understands** you gets the sentences the rules are not sure about, spending without a category, and the totals, categories and largest payment for your summary.
- Keys are stored encrypted on the phone. Never put one in the code or in Git.
- Each provider charges your own account. Sarvam may use what you send to improve its models unless you turn that off in your account there.

## Build and test

**You need:** Android Studio with its bundled Java 21, and the Android SDK with platform 36. Create `local.properties` with `sdk.dir` set to your SDK folder.

```powershell
git clone https://github.com/snehangshu2002/spendember.git
cd spendember
tools\gw.cmd testDebugUnitTest
tools\gw.cmd installDebug
```

`tools\gw.cmd` runs Gradle on Windows with the Java that comes with Android Studio. On other systems, use `./gradlew` with Java 21.

> [!CAUTION]
> Do not run `connectedDebugAndroidTest` on a phone with real data. Gradle uninstalls the app afterwards, and its data goes with it. Use an emulator.

Checks for a new phone are described in [app/src/debug/README.md](app/src/debug/README.md).

### Built with

| Part | Used for |
|---|---|
| Kotlin and Jetpack Compose | The app and its screens |
| Room and SQLCipher | The encrypted ledger |
| Jetpack Glance | Home screen widgets |
| WorkManager | Reminders |
| Android's BiometricPrompt | The app lock |

## Project structure

```text
app/src/main/java/com/spendember/app/
  backup/     Locked backups and restoring them
  core/       Money and encryption
  data/       Database, migrations and storage
  ledger/     Posting, splits, balances, dues, plans, reports and matching (plain Kotlin)
  lock/       The app lock
  reminder/   Notices for late dues, repeating entries and old backups
  report/     Reports as text, PDF and CSV files
  ui/         Compose screens
  update/     Newer versions from GitHub releases
  voice/      Speech, rules and providers
  widget/     Home screen widgets and quick entry
docs/         Plan, images and font licences
tools/        Build and signing helpers
```

## Release

1. Once only: run `tools\setup-signing.ps1`, then back up the key file and its password.
2. On GitHub, open **Actions > Release APK > Run workflow** and enter a version, or push a tag such as `v0.3.0`.
3. Install `spendember-<version>.apk` from the **Releases** page. Old 32-bit phones need `spendember-<version>-armeabi-v7a.apk` instead. For later versions, use **Settings > App updates** in the app. Version 0.5.0 and older open the download in your browser. Newer ones download it in the app.

Updates in the app need this repository to be public, and a release with these two files, which the workflow makes. The app picks the right one. To build them yourself, run `gradlew assembleRelease -PsplitApks`.

Every release must use the same key, or it cannot update the installed app. Debug builds install next to it as "Spendember debug".

## Documentation

- **[User guide](docs/GUIDE.md): how to install and use every feature, in simple English**
- [Voice phrasebook](docs/VOICE.md): what you can say or type, in Bengali and English
- [Privacy and security](docs/PRIVACY.md): what is stored, what is sent, and how backups and the app lock work
- [For developers](docs/DEVELOPERS.md): how to build, understand and extend the app
- [Plan](docs/PLAN.md): requirements, accounting rules, architecture, data model, build order and tests
- [Next steps](docs/NEXT.md): backup, app lock, reports and statement import, with what is built and what is not
- [Phone checks](app/src/debug/README.md): offline speech and widget checks in debug builds

Never commit real statements, backups or signing keys. Put real test files in `private/`, which Git ignores.

## Contributing

Reports, corrections and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first, and never include real financial data.

## Licence

Copyright (C) 2026 snehangshu2002

Spendember is free software under the [GNU General Public License, version 3](LICENSE) (GPL-3.0-only). You may use, study, change and share it. If you give a changed version to others, you must also give them its source code under the same licence. It comes with no warranty.

The bundled fonts are under the SIL Open Font License; see [docs/licenses](docs/licenses). Models you download have their own licences.
