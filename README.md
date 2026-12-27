# MoneyTrail

A personal money tracker for Android. It reads bank SMS, imports bank statements, records cash spending and tracks who owes whom. All data stays on the phone.

**Status:** planning. No app code yet. The next step is phase 0, the phone checks.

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
- Fixed rules read bank messages; an on-device model is only an optional fallback for voice
- Nothing from voice is saved without confirmation

## Planned stack

Kotlin, Jetpack Compose, Room with SQLCipher, Jetpack Glance, WorkManager and, optionally, Gemma through LiteRT-LM.

## Repository

```text
README.md        Overview
docs/PLAN.md     Requirements, architecture, data model, build phases and tests
.gitignore       Keeps build files, keys and private bank data out of Git
```

The Android project will be added at the repository root in phase 0.

## Start on another device

```bash
git clone https://github.com/snehangshu2002/moneytrail.git
```

Then open [docs/PLAN.md](docs/PLAN.md) and use **Prompt for the new session** in section 12.

## Private data

Never commit real SMS messages, statements, backups or signing keys. Put real test files in `private/`, which Git ignores. It must be copied between devices separately.
