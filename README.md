# Spendember

A personal money tracker for Android. It reads bank SMS, imports bank statements, records cash spending and tracks who owes whom. All saved data stays on the phone. Nothing is sent anywhere unless you choose an online provider in Settings.

**Status:** the encrypted ledger, voice entry, budgets, repeating entries, due reminders and home screen widgets work. Reading bank SMS and importing statements are not built yet. Encrypted backup is next, so do not rely on the app for real data yet.

## What it will do

- Show the money available now, across bank accounts and cash
- Save bank credits and debits from SMS automatically
- Import statements and reconcile them without counting a payment twice
- Track shared bills, loans and repayments
- Accept voice notes in mixed Bengali and English
- Show what is safe to spend each day until the next salary, and warn before a budget runs out
- Suggest repeating entries such as rent, and remind about late dues
- Offer home screen widgets for balance, quick add, today's spending, dues and items to review

## Principles

- No Spendember server, account or analytics
- Everything online is off by default and needs your own key. You choose apart who **hears** you and who **understands** you
- If Sarvam, OpenAI or Groq hears you, each voice recording and its language go there. The recording holds whatever you say
- If Sarvam, OpenAI, Gemini, Claude, Groq or OpenRouter understands you, it gets sentences the app is not sure about, spending without a category, and the totals for your summary
- Your list of entries, people and balances is never sent
- Money leaving an account is not automatically spending
- Fixed rules read bank messages. For voice, Google's Gemma model can help on phones with enough memory. It runs on the phone, sends nothing, and can never add an amount that was not said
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

The app has the `INTERNET` permission for the online providers and model downloads. `app/src/main/res/xml/network_security_config.xml` lists the only addresses it trusts, and the build fails if that changes (`checkDebugNetwork` and `checkReleaseNetwork`). For the phone checks, see [app/src/debug/README.md](app/src/debug/README.md).

## Smart reading

Tap the settings button at the top of the app, or **Settings for voice and AI** in the voice box. The app checks your phone and lists the models that fit, from 1 GB to 3.5 GB. Tap **Download** and it is used when it is ready. You can also bring the file yourself:

1. Get `gemma-4-E2B-it.litertlm` (2.5 GB, Apache 2.0) from [litert-community on Hugging Face](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm).
2. In the app open **Settings > I already have the file**. Any file that is not on the list is refused.

Each recording is heard twice. If the two amounts differ, the card asks for the amount.

## Online providers

For phones that cannot run a model, or cannot turn Bengali into text offline. In **Settings**, under **Online, with your own key**, tap a provider, read what it gets, and enter your key. One key serves both uses:

| Provider | Hears you | Understands you |
|---|---|---|
| Sarvam, OpenAI, Groq | Yes | Yes |
| Gemini, Claude, OpenRouter | No | Yes |

You can mix them, for example Sarvam for hearing Bengali and a Qwen model on the phone for understanding. **Automatic** hearing always stays on the phone. Keys are stored encrypted on the phone. Never put one in the code or in Git.

Sarvam may use what you send to improve its models unless you turn that off in your account there. Each provider charges your own account.

## Release

1. Once only: run `tools\setup-signing.ps1`, then back up the key file and its password.
2. On GitHub, open **Actions > Release APK > Run workflow** and enter a version, or push a tag such as `v0.2.0`.
3. Install the APK from the **Releases** page.

Every release must use the same key, or it cannot update the installed app. Debug builds install next to it as "Spendember debug".

## Start on another device

```bash
git clone https://github.com/snehangshu2002/moneytrail.git
```

Then read [docs/PLAN.md](docs/PLAN.md). Create `local.properties` with `sdk.dir=` set to your Android SDK folder.

## Private data

Never commit real SMS messages, statements, backups or signing keys. Put real test files in `private/`, which Git ignores. It must be copied between devices separately.
