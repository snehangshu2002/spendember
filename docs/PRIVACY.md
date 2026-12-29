# Privacy and security

This page says what Spendember keeps, what it sends, and what it cannot protect. Exact technical details are in [part 10](#10-technical-details). The page describes the code on the `main` branch, and says where version 0.5.0 is different.

## 1. The short version

- What you save stays on your phone, in an encrypted database.
- There is no account, no server of ours, no ads and no analytics.
- With the settings it starts with, the app goes online only when you tap **Check for updates** or **Update to version …**.
- Online providers for voice are off until you enter your own key and choose one.
- Backup files are encrypted. CSV and PDF files are not.
- The app does not read SMS or bank accounts. It cannot send money.

## 2. What is stored, and where

| What | Where | Encrypted by the app |
|---|---|---|
| Accounts, entries, people, dues, budgets, repeating payments, widget buttons | Database in the app's private storage | Yes |
| Keys for online providers | Separate files in private storage | Yes |
| The two keys that lock your backups | Separate file in private storage | Yes |
| App lock setting, whether the light colours were set, voice language, provider and model choice, update check, dates of the last backup and reminder check | Small settings files in private storage | No |
| A downloaded update, until it is installed. Not in version 0.5.0 | A file in private storage | No. It is the public app file |

The settings files hold no entries, amounts or people.

**Deleted entries stay in the encrypted database**, so that you can bring them back. They are also in later backups. The app has no button that removes them for good.

The app does not save voice recordings to a file.

Android's own cloud backup and phone-to-phone copy are turned off for all app data. To move to a new phone, use a [Spendember backup](GUIDE.md#10-backup-and-restore).

## 3. Permissions

Android asks you about three permissions. The app works without them.

| Permission | Why | Does Android ask you? |
|---|---|---|
| Microphone (`RECORD_AUDIO`) | To hear a sentence that you say | Yes |
| Notifications (`POST_NOTIFICATIONS`) | Late dues, repeating payments, old backups and new versions | Yes, on Android 13 and newer |
| Install apps (`REQUEST_INSTALL_PACKAGES`) | To hand a new version of Spendember to Android's installer. Not in version 0.5.0 | Yes, at the first update in the app |
| Internet (`INTERNET`) | Updates and online providers | No |
| Biometrics (`USE_BIOMETRIC`) | The app lock. Android checks your finger or face, and the app only learns if it passed | No |

The finished app has five more entries that you do not see in [the app's own manifest](../app/src/main/AndroidManifest.xml). Libraries add them:

| Permission | Why |
|---|---|
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE` | Come with WorkManager, the Android library that runs the daily reminder and update checks |
| `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | The app's own permission. It keeps other apps from sending it certain internal messages |

The app does **not** ask for SMS, contacts, location, camera, calls or storage. When you save or open a file, Android's file picker gives the app only the file that you choose.

## 4. When the app goes online

### Updates

The app asks GitHub for the newest release when you tap **Check for updates**. If you turn on **Check for updates every day**, it also asks once a day. This is off at the start.

The request holds the address of the project and the name "Spendember". It holds nothing from your entries, and not your phone model.

If you tap **Update to version …**, the app downloads the file from GitHub. The request is just as small. GitHub sees your internet address, as with every download. The app never downloads an update without your tap.

Before anything is installed:

1. The app checks that the file is complete and has the checksum that GitHub gives for it.
2. It checks that the file is Spendember, and newer than what you have.
3. Android asks you. It refuses a file that is not signed with the same key as your app.

The permission lets the app open Android's installer. It cannot install anything without your tap. You can take the permission back in the settings of your phone, under **Install unknown apps**. With **Use the browser instead** you do not need it.

**In version 0.5.0** your browser does the download, and the app has no permission to install apps.

### Online providers

A provider is a company such as Sarvam or OpenAI. You need your own key. [How to set one up](GUIDE.md#online-providers-only-if-you-want-one) is in the guide. **Who hears you** and **Who understands you** are separate choices.

| When | What is sent |
|---|---|
| You set it up | A request for its list of models, and a test question: "Say yes." |
| The provider **hears** you | Each recording, with all names and amounts you say, and its language |
| It **understands** you, and the rules are not sure about a sentence | That sentence, up to 400 characters |
| It **understands** you, and spending has no known category | The words you said or typed about it, up to 300 characters, and the names of the categories |
| It **understands** you, and **Home** shows a new summary | Total spent, the difference from the period before, up to three top categories with amounts, the category that rose most, and the name and amount of the largest payment |

> The summary is sent when you open **Home**, without another tap. The name of the largest payment is what you said or typed, so it can be the name of a shop or a person.

Each request also carries fixed instructions or settings, and your key. The key links the request to your account there. The app does not hide the phone model and Android version that Android normally adds to requests. The provider also sees your internet address, and decides itself what it keeps. Sarvam may use what you send to improve its models, unless you turn that off in your account there.

To stop, choose **Android, on this phone** and **Only the rules** in **Settings**. **Remove the key from this phone** deletes the key here. It does not cancel the key at the provider or delete what you already sent.

### Allowed addresses

| Address | Used for |
|---|---|
| `api.github.com` | Update check |
| `github.com`, `release-assets.githubusercontent.com` | Download of an update. Not in version 0.5.0 |
| `api.sarvam.ai` | Sarvam |
| `api.openai.com` | OpenAI |
| `generativelanguage.googleapis.com` | Google Gemini |
| `api.anthropic.com` | Anthropic Claude |
| `api.groq.com` | Groq |
| `openrouter.ai` | OpenRouter |

For any other address the app trusts no certificate, so a secure connection fails. Connections without encryption are not allowed.

### Other apps have their own rules

- **Android, on this phone** uses the speech service of your phone in its offline mode. That service is not part of Spendember.
- If you speak with the microphone of your keyboard, its maker may get your voice.

## 5. What is never sent

The app has no code that sends these to anyone:

- your whole list of entries
- your list of people, or who owes what
- your account balances
- your backup passphrase or spare code
- crash reports or usage statistics

A sentence that goes to a provider can still hold a name, a debt or a balance, if you say it.

## 6. Backups

A backup is one `.mtbak` file, saved where you choose. The app never makes one by itself.

**In the file:** the whole database. **Not in the file:** provider keys, the app lock and other settings. The guide has [the full list](GUIDE.md#what-is-in-a-backup).

The file opens with your passphrase **or** your spare code. The passphrase needs at least 10 characters. Choose one that is hard to guess, because someone who has the file can try many. The app does not store the passphrase or the code. It keeps two keys made from them, encrypted, so that you need not type them for each backup.

> If you lose both the passphrase and the spare code, we cannot open the file. There is no reset.

If you can still open the app, tap **Change passphrase and code** and make a new backup. Old files need the old ones.

Anybody who has the file can see when it was made and how big it is, without opening it.

After a restore, the old data stays on the phone, still encrypted, until you tap **Keep it**.

## 7. The app lock

The [app lock](GUIDE.md#11-app-lock) asks for the fingerprint, face or screen lock of your phone. It is off at the start.

**It protects the screens, not the database key.** The app can open the database without your fingerprint, so that widgets can add while it is locked.

| With the app lock on | |
|---|---|
| The app's own screens | Hidden until you unlock |
| **Balance**, **Today**, **Dues** and **Needs review** widgets | No amounts and no names, also after you unlock |
| **Quick add** widget | Still shows your buttons and prices, and still adds |
| Adding by typing or voice from a widget | Still works. It can show names of accounts and categories, but not your saved people |
| Questions and changes by voice | Ask for the unlock first |
| Notifications about dues | No names. They can say how many are due |
| Recent apps | The picture of the app is hidden on Android 13 and newer. On Android 12 it can still be seen, except in version 0.5.0, which hides it there too |

Good to know:

- Anybody who knows the PIN of your phone can open the app lock.
- The app stays open for the time you chose: **At once**, **1 minute** or **5 minutes**. Turning off the screen counts as leaving.
- If the app sends you to a file picker, permission box, browser or installer, you have up to 10 minutes to come back without a lock.
- If you remove the screen lock of your phone, the app lock turns itself off and tells you.
- With the app lock **off**, a notification can name a person who is late. Amounts are never in it.

### Screenshots

The code on `main` allows screenshots and screen recording everywhere, also with the app lock on. This includes the spare code. **Version 0.5.0 still blocks them** while the app lock is on. It also always blocks them in the boxes that widgets open and while the spare code is shown.

## 8. CSV and PDF files

**These files are not encrypted.** The app says **This file is not locked** before you save one.

A CSV file has every entry of the period, with people, shops and notes. A PDF has the totals and categories. Anybody who gets the file can read it.

## 9. What this cannot protect

### If someone has your unlocked phone

- **App lock off:** they can read, change and delete everything in the app. They can save a CSV or PDF, and set a new passphrase and save a backup that they can open.
- **App lock on, app locked:** they can still see your **Quick add** buttons, add wrong entries, and undo what was just added from the widget. They can uninstall the app, which deletes your data.
- **They know your phone's PIN:** the app lock does not stop them.

Harmful software or a rooted phone may get around these protections.

### If you uninstall the app

Android deletes the app's private storage: the database, the keys and the settings. We have no copy. Backup, CSV and PDF files that you saved elsewhere stay there. You can restore a backup after you install the app again.

## 10. Technical details

### Database on the phone

- SQLCipher for Android 4.22.0, with its default cipher settings. See [DatabaseFactory.kt](../app/src/main/java/com/spendember/app/data/DatabaseFactory.kt).
- The key is 32 random bytes (256 bits) from `SecureRandom`. It is used as a raw key, without a passphrase.
- The key is stored encrypted with AES-256-GCM, with a 12-byte nonce and a 128-bit tag. The key that wraps it is made in the Android Keystore. See [DatabaseKeyManager.kt](../app/src/main/java/com/spendember/app/core/crypto/DatabaseKeyManager.kt).
- The Keystore key does not require user authentication, because widgets write while the app is locked. The app does not check if your phone has secure hardware for it.
- Provider keys and backup lock keys use AES-256-GCM too, each with a Keystore key of its own. See [SecretFile.kt](../app/src/main/java/com/spendember/app/core/crypto/SecretFile.kt).

### Backup file

| Part | Detail |
|---|---|
| Data key | 32 new random bytes for each backup |
| Contents | An SQLCipher database, with a key made from the data key by HMAC-SHA256 |
| Passphrase | PBKDF2 with HMAC-SHA256, 600,000 rounds, 16-byte random salt, 256-bit result |
| Spare code | 128 random bits, as 26 characters and 2 check characters. HMAC-SHA256 with its own 16-byte salt |
| Locking | The data key is encrypted twice with AES-256-GCM, once for the passphrase and once for the code |
| Damage and changes | HMAC-SHA256 over the whole file, with another key made from the data key |

The salts stay the same until you choose a new passphrase and code. After saving, the app reads the file back and checks it. See [BackupFormat.kt](../app/src/main/java/com/spendember/app/backup/BackupFormat.kt) and [BackupKeys.kt](../app/src/main/java/com/spendember/app/backup/BackupKeys.kt).

### Network

- Only the certificates that come with Android are trusted, and only for the seven addresses. Certificates that a user adds are not trusted.
- Requests that carry a provider key do not follow redirects.
- The app lock uses Android's `BiometricPrompt`. It accepts biometrics of the "weak" class or better, or the phone's screen lock.

## 11. Check for yourself

Spendember is open source under the [GNU GPL, version 3](../LICENSE) (GPL-3.0-only).

- Read [the list of allowed addresses](../app/src/main/res/xml/network_security_config.xml).
- Read [the build check](../app/build.gradle.kts), named `CheckNetworkTask`. The build of an app file fails if the list is different from the one in the check.
- Read what is sent to providers in [OnlineModels.kt](../app/src/main/java/com/spendember/app/voice/OnlineModels.kt) and [SarvamClient.kt](../app/src/main/java/com/spendember/app/voice/SarvamClient.kt).

### Report a problem

For a normal mistake, write in the public [list of issues](https://github.com/snehangshu2002/spendember/issues). Use invented names and amounts, also in pictures.

If you found a way to reach somebody's data or keys, do not describe it there. Use **Security > Report a vulnerability** on the [GitHub page](https://github.com/snehangshu2002/spendember), if GitHub offers it. If not, open an issue that only asks for a private contact.
