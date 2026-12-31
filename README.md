<p align="center">
  <img src="docs/images/icon.png" width="112" alt="Spendember icon: a polished orange rupee coin on near-black">
</p>

<h1 align="center">Spendember</h1>

<p align="center">
  <b>A private, offline-first money tracker for Android.</b><br>
  Record spending in seconds, know who owes whom, and see what is safe to spend until the next salary.
</p>

<p align="center">
  <a href="https://github.com/snehangshu2002/spendember/releases/latest"><img src="https://img.shields.io/github/v/release/snehangshu2002/spendember?label=release&color=FF6B1A" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-14120E" alt="Android 12 or newer">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-14120E" alt="Kotlin and Jetpack Compose">
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-GPL--3.0-14120E" alt="Licence: GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://github.com/snehangshu2002/spendember/releases/latest"><b>Download</b></a> ·
  <a href="https://snehangshu2002.github.io/spendember/"><b>Website</b></a> ·
  <a href="docs/GUIDE.md"><b>User guide</b></a> ·
  <a href="docs/PRIVACY.md"><b>Privacy</b></a> ·
  <a href="docs/DEVELOPERS.md"><b>For developers</b></a>
</p>

<p align="center">
  <a href="https://snehangshu2002.github.io/spendember/"><img src="docs/images/readme/banner.webp" width="100%" alt="Five phones side by side with Home, Plan, Reports, People and a shared bill read from one sentence"></a>
</p>

<p align="center"><sub>Screenshots of the app with invented data. This design came after version 0.6.0. That version and older ones look different.</sub></p>

## Overview

Spendember keeps a complete record of your money on your own phone: accounts, spending, shared bills, loans and budgets. There is no account to create, no server, no advertising and no analytics. You can type an entry, say it in Bengali or English, or add it from the home screen.

## Features

| | |
|---|---|
| **Accounts and balance** | One balance across bank accounts, wallets and cash. **Home** shows each account as a card with its own balance, and you swipe to the next one. Money owed to you is always shown separately |
| **Shared bills and loans** | Split a payment, record who owes what, and settle in full or in part |
| **Safe to spend** | A daily amount that lasts until the next salary, after dues and repeating payments. A gauge shows which part of your money is left after them |
| **Budgets and reminders** | Monthly limits by category, repeating payments, and a notice when a due is late |
| **Voice in Bengali and English** | "Biryani 900, Amit er kache 300 pabo" becomes a shared bill with a due. You confirm every entry before it is saved |
| **Questions** | "How much did I spend on food this month?" is answered from your own entries, which are listed with the answer |
| **Reports** | Spending by month or from salary to salary, with six periods as bars and the categories as a ring and a list. CSV and PDF export |
| **Widgets** | Balance, Quick add, Dues, Today, Needs review, and Say it or ask. Dues marks who is late |
| **Encrypted backup** | One file, saved where you choose. It opens with your passphrase or a spare code |
| **App lock** | Fingerprint, face or the phone's screen lock. Widgets then hide your balances, spending, dues and names |

## Screenshots

The app is plain white, or near black in dark colours. It starts light, and the moon at the top changes it. Orange is only for the main action and for what is active. Red, amber, green and blue show how serious something is.

Each account looks like what it stands for: a bank card with a chip, a pass for a wallet, or leather for cash.

| Home | Say it | Check it | Safe to spend |
|:---:|:---:|:---:|:---:|
| <picture><source media="(prefers-color-scheme: light)" srcset="docs/images/readme/home-light.webp"><img src="docs/images/readme/home-dark.webp" width="195" alt="Home: money available, the account cards, and notices about a late due, a budget and an unclear entry"></picture> | <picture><source media="(prefers-color-scheme: light)" srcset="docs/images/readme/voice-box-light.webp"><img src="docs/images/readme/voice-box-dark.webp" width="195" alt="Say it or ask: language, microphone and a field to type"></picture> | <picture><source media="(prefers-color-scheme: light)" srcset="docs/images/readme/voice-light.webp"><img src="docs/images/readme/voice-dark.webp" width="195" alt="A shared biryani bill, read from one sentence, waiting for Yes, save it"></picture> | <picture><source media="(prefers-color-scheme: light)" srcset="docs/images/readme/plan-light.webp"><img src="docs/images/readme/plan-dark.webp" width="195" alt="Plan: a gauge with the safe amount for each day, and how it is worked out"></picture> |

| People | Entries | Accounts | Reports |
|:---:|:---:|:---:|:---:|
| <picture><source media="(prefers-color-scheme: light)" srcset="docs/images/readme/people-light.webp"><img src="docs/images/readme/people-dark.webp" width="195" alt="People: what to receive and what to pay"></picture> | <picture><source media="(prefers-color-scheme: light)" srcset="docs/images/readme/entries-light.webp"><img src="docs/images/readme/entries-dark.webp" width="195" alt="Entries with search and filters"></picture> | <picture><source media="(prefers-color-scheme: light)" srcset="docs/images/readme/accounts-light.webp"><img src="docs/images/readme/accounts-dark.webp" width="195" alt="Accounts: the total, with cash and bank as cards"></picture> | <picture><source media="(prefers-color-scheme: light)" srcset="docs/images/readme/report-light.webp"><img src="docs/images/readme/report-dark.webp" width="195" alt="Reports: six periods as bars, and spending by category as a ring"></picture> |

### Widgets

Six widgets for the home screen: Needs review, Quick add, Dues, Balance, Say it or ask, and Today.

<p align="center"><img src="docs/images/readme/widgets.webp" width="720" alt="The six widgets: an unclear payment to sort, quick add buttons, who owes you, the balance, one microphone, and spending today and this month"></p>

## Installation

Spendember needs **Android 12 or newer**. It is published on GitHub, not in the Play Store.

1. Open the [latest release](https://github.com/snehangshu2002/spendember/releases/latest) on your phone.
2. Download `spendember-<version>.apk`. Old 32-bit phones need `spendember-<version>-armeabi-v7a.apk`.
3. Open the file and confirm the installation.

The [user guide](docs/GUIDE.md#1-install-and-update) explains each step, and how to update later.

> [!WARNING]
> Your data exists only on your phone until you save a backup. Go to **Settings > Backup and restore**, and keep the file somewhere other than the phone. If you lose both the passphrase and the spare code, nobody can open it.

## Privacy

- **Your data stays on the phone.** The database is encrypted with SQLCipher, and its key is protected by the Android Keystore. Your list of entries, people and balances is never sent to anyone.
- **Online features are optional.** With the default settings, the app goes online only when you tap **Check for updates** or **Get the speech model**. Your browser downloads new versions of the app.
- **Online providers are off by default.** They need your own key. The app says what will be sent before you enter it.
- **Network access is restricted.** The app trusts only the addresses in [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml), and the build fails if that list changes unnoticed.
- **Amounts are read by fixed rules**, never by an AI model.
- **Exports are your responsibility.** Backups are encrypted. CSV and PDF reports are not, and the app says so first.

[Privacy and security](docs/PRIVACY.md) lists the permissions, everything that can be sent, and the limits of the protection.

## Voice and AI

Voice needs no setup. Android's own speech recogniser hears you on the phone, and fixed rules read the sentence. This is free and sends nothing. Many phones do not know Bengali offline. In that case you can get a small speech model (71 MB) in **Settings**. It hears Bengali and English on the phone, without internet. You can also type the sentence, or [choose another way](docs/GUIDE.md#if-your-phone-does-not-know-bengali).

If you want more, you can connect a provider with your own key. Hearing and understanding are separate choices.

| Provider | Hears | Understands |
|---|:---:|:---:|
| Sarvam, OpenAI, Groq | Yes | Yes |
| Google Gemini, Anthropic Claude, OpenRouter | No | Yes |

A provider that hears you receives your voice recordings. A provider that understands you receives sentences that the rules are not sure about, spending without a category, and the figures for the summary on **Home**. That summary is sent when you open the app. [Details](docs/PRIVACY.md#online-providers)

## Project status

Spendember is in active development. All the features above are available. **Bank statement import** is next: the matching is built, but the app cannot read statement files yet. See [Next steps](docs/NEXT.md).

## Development

**Requirements:** Java 21, which comes with Android Studio, the Android SDK with platform 36 and NDK 28.2.13676358, and [Rust](https://rustup.rs). Set `sdk.dir` in `local.properties` to your SDK folder.

```powershell
git clone https://github.com/snehangshu2002/spendember.git
cd spendember
tools\gw.cmd testDebugUnitTest
tools\gw.cmd installDebug
```

`tools\gw.cmd` runs Gradle on Windows with the Java from Android Studio. On other systems, use `./gradlew`. A debug build installs next to the released app as "Spendember debug", with its own data.

> [!CAUTION]
> Do not run `connectedDebugAndroidTest` on a phone with real data. Gradle uninstalls the app afterwards, and its data goes with it. Use an emulator.

| Technology | Used for |
|---|---|
| Kotlin and Jetpack Compose | The app and its screens |
| Room and SQLCipher | The encrypted database |
| Jetpack Glance | Home screen widgets |
| WorkManager | Reminders and the daily update check |
| Android BiometricPrompt | The app lock |

The [developer guide](docs/DEVELOPERS.md) covers the code structure, the tests, and how to [sign and publish a release](docs/DEVELOPERS.md#14-releases-and-signing).

## Documentation

| Document | Content |
|---|---|
| [User guide](docs/GUIDE.md) | How to install and use every feature |
| [Voice phrasebook](docs/VOICE.md) | What you can say or type, in Bengali and English |
| [Privacy and security](docs/PRIVACY.md) | What is stored, what is sent, and how it is protected |
| [Developer guide](docs/DEVELOPERS.md) | How to build, understand and extend the app |
| [Plan](docs/PLAN.md) | Requirements, accounting rules, architecture and data model |
| [Next steps](docs/NEXT.md) | What is built and what comes next |

## Contributing

Bug reports, corrections and pull requests are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) first. Never include real financial data, backups or signing keys.

To report a security problem, follow the [instructions for reporting](docs/PRIVACY.md#report-a-problem), and do not describe it in a public issue.

## Licence

Copyright (C) 2026 snehangshu2002

Spendember is free software under the [GNU General Public License, version 3](LICENSE) (GPL-3.0-only). You may use, study, change and share it. If you give a changed version to others, you must also give them its source code under the same licence. It comes with no warranty.

The speech model and its library, [TinyASR](https://huggingface.co/TelegramMessenger/TinyASR), are under the Apache License 2.0. The bundled font, Inter, is under the SIL Open Font License. See [docs/licenses](docs/licenses).
