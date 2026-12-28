# Contributing to Spendember

Thank you for helping. Spendember handles people's money and private data, so correctness and privacy come before new features.

## Before you start

- **A small fix**, such as a typo or a clear bug: open a pull request.
- **Anything larger:** open an issue first and describe the problem. It avoids work that does not fit the [plan](docs/PLAN.md).

## Reporting a problem

Say what you did, what you expected and what happened, with the app version, phone model and Android version.

> [!IMPORTANT]
> Never post real bank messages, statements, balances, names, account numbers or API keys. Use invented ones, also in screenshots.

If you found a way to reach someone's data or keys, do not describe it in a public issue. Use **Security > Report a vulnerability** on GitHub if it is offered, or open an issue that only asks for a private contact.

### A sentence that was read wrongly

This is one of the most useful reports. Give the sentence, with invented names and amounts, and what it should have meant. To fix it yourself, add the words to `voice/Words.kt` and the sentence to `VoiceParserTest`.

## Setting up

Follow [Build and test](README.md#build-and-test) in the README. Then create a branch from `main`:

```powershell
git switch -c short-name-of-the-change
```

## Rules that must hold

1. **Nothing from voice is saved or changed without a tap.**
2. **Amounts are read by fixed rules**, never by a model.
3. **Nothing goes online unless the user chose it**, and the app says what is sent first.
4. **Keys, recordings, sentences, messages and amounts are never logged.**
5. **Only `LedgerWriter` changes the ledger.** Money is whole paise in a `Long`, never a `Double`.
6. **The `ledger` package is plain Kotlin**, with no Android code.
7. **A new internet address needs a reason in the pull request.** Add it to `network_security_config.xml` and to `CheckNetworkTask` in `app/build.gradle.kts`, in the same order.
8. **A database change needs a migration and a test for it.** Existing data must survive an update.

## Style

- Follow the code around you. Prefer small, clear changes.
- Comments say why, not what.
- Text in the app is short, plain English. Say what happened and what to do next.
- Reuse the parts in `ui/Components.kt`. Check light and dark colours, and a large font.

## Testing

Run this before you open a pull request:

```powershell
tools\gw.cmd testDebugUnitTest assembleDebug
```

- Add a unit test for changed logic.
- Run tests in `app/src/androidTest` on an **emulator**. Gradle uninstalls the app afterwards, and with it any real data.
- For a change to a screen or widget, add a screenshot with invented data.

## Pull requests

- One subject for each pull request.
- Say what changed, why, and how you tested it. Also say what you could not test.
- Write commit titles as an order, such as "Add a budget warning".
- Update `README.md` and `docs/PLAN.md` when behaviour changes.

## Licence

By contributing, you agree that your work is released under the [GNU General Public License, version 3](LICENSE), like the rest of this project.
