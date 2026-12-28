<p align="center">
  <img src="docs/images/icon.png" width="112" alt="Spendember icon: a cream rupee coin on orange">
</p>

<h1 align="center">Spendember</h1>

<p align="center">
  A private, offline-first money tracker for Android.<br>
  Record spending in seconds, know who owes whom, and see what is safe to spend until the next salary.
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
| Encrypted backup and restore | Next |
| Bank statement import | Planned |
| Reports and app lock | Planned |

> [!WARNING]
> There is no backup yet. If the phone is lost or the app is uninstalled, the data is gone. Do not rely on it as your only record.

## Features

- **One clear balance.** Money available now, across bank accounts, wallets and cash. Money owed to you is always shown apart from it.
- **Fast entry.** Type it, say it, or tap a button on the home screen.
- **Shared bills and loans.** Split a payment, record who owes what, and settle dues in full or in part.
- **Safe to spend.** A daily amount that lasts until the next salary, after dues and repeating payments.
- **Budgets and reminders.** Monthly limits by category, repeating payments, and a notice when a due is late.
- **Ask your ledger.** "How much did I spend on food this month?" is answered by the app from your own entries.
- **Mixed Bengali and English.** "Biryani 900, Amit er kache 300 pabo" becomes a shared bill with a due.
- **Nothing is saved without a tap.** Everything from voice is shown as a card first.

## Screens

| Entries | People | Accounts | Settings |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/entries.png" width="200" alt="Entries with search and filters"> | <img src="docs/images/people.png" width="200" alt="People: what to receive and what to pay"> | <img src="docs/images/accounts.png" width="200" alt="Accounts: cash, bank and wallet"> | <img src="docs/images/settings.png" width="200" alt="Settings: who hears you, who understands you, and models"> |

### Ask a question

<img src="docs/images/voice-answer.png" width="240" alt="An answer: food spending this month, compared with last month, with the entries behind it">

The answer shows the entries behind each figure, so it can be checked.

### Widgets

| Balance | Quick add | Dues |
|:---:|:---:|:---:|
| <img src="docs/images/widget-balance.png" width="240" alt="Balance widget with the amount shown"> | <img src="docs/images/widget-quick-add.png" width="240" alt="Quick add widget with buttons for tea, lunch and auto"> | <img src="docs/images/widget-dues.png" width="240" alt="Dues widget with a Received button for each person"> |

There are also **Today**, **Needs review** and **Say it or ask** widgets. The balance stays hidden until you tap **Show**.

## Privacy

- **All saved data stays on the phone.** The database is encrypted with SQLCipher, and its key is protected by the Android Keystore.
- **Online providers are off by default.** They work only with your own key, and the app says what will be sent before you enter it.
- **Models are downloaded only when you ask.** They come from Hugging Face, and nothing about you is sent.
- **App updates come from GitHub**, only when you tap **Check for updates** or turn on **Check for updates every day**. Nothing about you is sent. Your browser downloads the file, so the app has no permission to install apps.
- **Your list of entries, people and balances is never sent** to anyone.
- **The app never goes online by itself**, unless you turned on the daily check for updates. If the phone cannot hear you, it says so instead of switching to an online service.
- **Allowed addresses are fixed.** They are listed in [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml), and the build fails if the list changes unnoticed.
- **Amounts are read by fixed rules**, never by a model, so an amount that was not said cannot be added.

## Voice and AI

Open **Settings** from the button at the top of the app. Two choices are made separately:

| Choice | Options | Default |
|---|---|---|
| **Who hears you** | A phone model that hears, Android, Sarvam, OpenAI or Groq | Automatic: always on the phone |
| **Who understands you** | Fixed rules, a phone model, or a model at a provider | The phone model once downloaded, otherwise the rules |

They can be mixed, for example Sarvam for hearing Bengali and a phone model for understanding.

### Models on the phone

The app checks the phone's memory and storage, and lists the models that fit, from 1 GB to 3.5 GB. They are free, work without internet once downloaded, and send nothing. The app was built and tested with **Gemma 4 E2B** (2.5 GB). If you already have the file, use **I already have the file**; any file that is not on the list is refused.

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
> Do not run `connectedDebugAndroidTest` on a phone with real data. Gradle uninstalls the app afterwards, and its data and models go with it. Use an emulator.

Checks for a new phone are described in [app/src/debug/README.md](app/src/debug/README.md).

### Built with

| Part | Used for |
|---|---|
| Kotlin and Jetpack Compose | The app and its screens |
| Room and SQLCipher | The encrypted ledger |
| Jetpack Glance | Home screen widgets |
| WorkManager | Reminders |
| LiteRT-LM | Language models on the phone |

## Project structure

```text
app/src/main/java/com/spendember/app/
  core/       Money and encryption
  data/       Database, migrations and storage
  ledger/     Posting, splits, balances, dues and plans (plain Kotlin)
  reminder/   Notices for late dues and repeating entries
  ui/         Compose screens
  update/     Newer versions from GitHub releases
  voice/      Speech, rules, models and providers
  widget/     Home screen widgets and quick entry
docs/         Plan, images and font licences
tools/        Build and signing helpers
```

## Release

1. Once only: run `tools\setup-signing.ps1`, then back up the key file and its password.
2. On GitHub, open **Actions > Release APK > Run workflow** and enter a version, or push a tag such as `v0.3.0`.
3. Install `spendember-<version>.apk` from the **Releases** page. Old 32-bit phones need `spendember-<version>-armeabi-v7a.apk` instead. For later versions, **Settings > App updates** in the app opens the download in your browser.

Updates in the app need this repository to be public, and a release with these two files, which the workflow makes. The app picks the right one. To build them yourself, run `gradlew assembleRelease -PsplitApks`.

Every release must use the same key, or it cannot update the installed app. Debug builds install next to it as "Spendember debug".

## Documentation

- [Plan](docs/PLAN.md): requirements, accounting rules, architecture, data model, build order and tests
- [Phone checks](app/src/debug/README.md): offline speech and widget checks in debug builds

Never commit real statements, backups or signing keys. Put real test files in `private/`, which Git ignores.

## Contributing

Reports, corrections and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first, and never include real financial data.

## Licence

Copyright (C) 2026 snehangshu2002

Spendember is free software under the [GNU General Public License, version 3](LICENSE) (GPL-3.0-only). You may use, study, change and share it. If you give a changed version to others, you must also give them its source code under the same licence. It comes with no warranty.

The bundled fonts are under the SIL Open Font License; see [docs/licenses](docs/licenses). Models you download have their own licences.
