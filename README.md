# MoneyTrail

A personal money tracker for Android. It reads bank SMS, imports bank statements, records cash spending and tracks who owes whom. All data stays on the phone.

**Status:** the encrypted ledger, terminal-style screens and home screen widgets work. Phone checks are ready to run on the phone. Encrypted backup is next, so do not rely on the app for real data yet.

## What it will do

- Show the money available now, across bank accounts and cash
- Save bank credits and debits from SMS automatically
- Import statements and reconcile them without counting a payment twice
- Track shared bills, loans and repayments
- Accept voice notes in mixed Bengali and English
- Offer home screen widgets for balance, quick add, today's spending, dues and items to review

## Principles

- No `INTERNET` permission, server, account or analytics
- Money leaving an account is not automatically spending
- Fixed rules read bank messages and voice; there is no LLM
- Nothing from voice is saved without confirmation

## Stack

Kotlin, Jetpack Compose, Room with SQLCipher, Jetpack Glance and WorkManager.

## Repository

```text
app/             Android app
tools/gw.cmd     Runs Gradle with the right Java
README.md        Overview
docs/PLAN.md     Requirements, architecture, data model, build phases and tests
.gitignore       Keeps build files, keys and private bank data out of Git
```

## Build and test

Run these from the repository root. `tools\gw.cmd` uses the Java bundled with Android Studio.

```powershell
tools\gw.cmd testDebugUnitTest
tools\gw.cmd installDebug
```

The build fails if anything asks for the `INTERNET` permission. For the phone checks, see [app/src/debug/README.md](app/src/debug/README.md).

## Release

1. Once only: run `tools\setup-signing.ps1`, then back up the key file and its password.
2. On GitHub, open **Actions > Release APK > Run workflow** and enter a version, or push a tag such as `v0.2.0`.
3. Install the APK from the **Releases** page.

Every release must use the same key, or it cannot update the installed app. Debug builds install next to it as "MoneyTrail debug".

## Start on another device

```bash
git clone https://github.com/snehangshu2002/moneytrail.git
```

Then read [docs/PLAN.md](docs/PLAN.md). Create `local.properties` with `sdk.dir=` set to your Android SDK folder.

## Private data

Never commit real SMS messages, statements, backups or signing keys. Put real test files in `private/`, which Git ignores. It must be copied between devices separately.
