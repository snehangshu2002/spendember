# How to use Spendember

This guide is for people who use the app. You do not need to know anything about computers or code.

Words in **bold** are the names you see in the app. The pictures come from the real app, filled with invented names and amounts. They show the design that came after version 0.6.0. That version and older ones look different.

## Quick start

1. **Install the app.** Download it from the [newest release](https://github.com/snehangshu2002/spendember/releases/latest) and open the file. [More help](#1-install-and-update)
2. **Say what you have.** Tap **Accounts**. Tap **Edit** on **Cash** and enter the cash you have. Then tap **Add account** and add your bank.
3. **Add your first payment.** Tap **Add**, enter the amount, choose a category and tap **Save**.
4. **Set your salary day.** On **Home**, tap **Set salary day**, then **Set salary day** again on the next screen, and choose the day. Now the app can show what is safe to spend each day.
5. **Save a backup.** Open **Settings** (the button with two sliders at the top) and tap **Back up now**. Your data is only on your phone until you do this.

## Contents

1. [Install and update](#1-install-and-update)
2. [Find your way around](#2-find-your-way-around)
3. [Accounts](#3-accounts)
4. [Add, find and change entries](#4-add-find-and-change-entries)
5. [People and dues](#5-people-and-dues)
6. [Plan: salary day, budgets and repeating payments](#6-plan-salary-day-budgets-and-repeating-payments)
7. [Say it or type it](#7-say-it-or-type-it)
8. [Home screen widgets](#8-home-screen-widgets)
9. [Reports](#9-reports)
10. [Backup and restore](#10-backup-and-restore)
11. [App lock](#11-app-lock)
12. [Settings, colours and notifications](#12-settings-colours-and-notifications)
13. [Privacy in plain words](#13-privacy-in-plain-words)
14. [What the app cannot do yet](#14-what-the-app-cannot-do-yet)
15. [Problems and questions](#15-problems-and-questions)

---

## 1. Install and update

You need a phone or tablet with **Android 12 or newer**. The app is not in the Play Store. There is no iPhone version.

### Which file to download

Open the [newest release](https://github.com/snehangshu2002/spendember/releases/latest) on your phone. Under **Assets** you see two app files:

| File | Who needs it |
|---|---|
| `spendember-0.5.0.apk` | Nearly everyone |
| `spendember-0.5.0-armeabi-v7a.apk` | Only old 32-bit phones |

The number changes with each version. Try the first file. If Android says the app does not fit your phone, use the second one.

### Install

The words on these screens come from your phone, so they can be a little different.

1. Tap the file on the release page. Your browser downloads it.
2. Open the downloaded file.
3. Android may say that your browser is not allowed to install apps. Tap **Settings** in that message and turn on **Allow from this source**. Then go back.
4. Tap **Install**, then **Open**.

After that you can turn **Allow from this source** off again.

Only install Spendember from its [GitHub page](https://github.com/snehangshu2002/spendember).

### The first start

The app opens on **Home**. There is no account to make and nothing to sign in to. One account, **Cash**, is there already, with ₹0.

- New user: go to [Accounts](#3-accounts) and enter what you have.
- Moving from an old phone: scroll down on **Home** and tap **Restore a backup**. See [Restore](#restore-a-backup).

### Update

1. Open **Settings** and go to **App updates**.
2. Tap **Check for updates**.
3. If there is a new version, tap **Download version …**. Your browser downloads the file.
4. Open the file and tap **Update** or **Install**.

Your entries stay. Do not uninstall the old version first, because that deletes your data.

If you want the app to look by itself, turn on **Check for updates every day**. It then tells you about each new version once. It never installs anything by itself.

---

## 2. Find your way around

<img src="images/guide/home.png" width="280" alt="Home: available now, spent today, this month, and notices about a late due, a budget and an unclear entry">

The bar at the bottom has five sections. Tap a name, or swipe left and right.

| Section | What it is for |
|---|---|
| **Home** | What you have, what you spent, and what needs a look |
| **Entries** | Everything you saved, with search and filters |
| **Plan** | Safe to spend, budgets, repeating payments and widget buttons |
| **People** | Who owes whom |
| **Accounts** | Your bank, cash and wallets |

These buttons are on all five sections:

- **Add**, the orange button in the middle of the bar, opens a new entry.
- The **microphone**, at the right end of the bar with the name **Voice**, opens the box where you speak or type a sentence.
- The **sliders** at the top open **Settings**.
- The **moon** or **sun** at the top changes between light and dark colours.

### What the figures on Home mean

- **Available now** is the money in all your accounts together. Money that others owe you is never in it.
- The line below it says what you **spent today** and **this month**. It counts only real spending. Tap it to open the [reports](#9-reports).
- **The cards** are your accounts with their balances. Swipe to see the next one, and tap the one in front to open **Accounts**. With a large font setting, they are a list.
- **Your dues** shows **To receive** (others owe you), **To pay** (you owe others) and **After dues** (what you would have if everybody paid back today).
- **Last week**, or last month in the first days of a month, is a short summary. Tap **Got it** to close it.

> **What counts as spending?** Only money that is really gone. Moving money between your own accounts is not spending. Lending is not spending, because it comes back. Paying back a loan is not spending. If a friend pays for you, your share is spending on that day, even though you pay the friend later.

---

## 3. Accounts

An account is a place where you keep money. There are three kinds: **Bank**, **Cash** and **Wallet**.

<img src="images/guide/accounts.png" width="280" alt="Accounts: the total, then each account as a card, here Cash and SBI">

### Add an account

1. Tap **Accounts**, then **Add account**.
2. Enter a name, for example SBI.
3. Choose the **Kind**.
4. If you like, enter the **Last 4 digits**. This is only a help for you.
5. Enter the **Opening balance**: what the account held at the start of the opening date.
6. Choose the **Opening date**. It is today unless you change it.
7. Tap **Save**.

<img src="images/guide/account-new.png" width="280" alt="New account with a name, kind, opening balance and opening date">

**About the opening date.** An entry before this date is kept in your list, but it does not change the balance. If you want to add older payments, choose an earlier opening date and enter what you had on that day.

### Change an account

Tap **Edit** on the account, change what is wrong and tap **Save**.

### Count your cash

Small cash payments are easy to forget. Count your cash now and then:

1. Tap **Accounts**, then **Count cash** on your cash account.
2. The app shows how much it expects. Count your real cash and enter it.
3. Tap **Save count**, then **Done**.

If there is a difference, the balance is corrected. The difference is saved as **Unexplained cash**, an [Unclear entry](#unclear-entries). If you remember later what it was, you can say so there.

<img src="images/guide/count-cash.png" width="280" alt="Count cash: the expected amount, the counted amount and the difference">

---

## 4. Add, find and change entries

### Add an entry

1. Tap **Add**.
2. Enter the **Amount**.
3. Under **What happened**, choose one of the six kinds.
4. Fill in the rest. Anything marked **optional** can stay empty.
5. Tap **Save**.

<img src="images/guide/entry-new.png" width="280" alt="New entry: amount, what happened, who paid and what it was">

| Choose | When |
|---|---|
| **Spent** | You bought or paid for something |
| **Received** | Salary, a gift, interest or other money that is yours |
| **Lent** | You gave money that should come back |
| **Borrowed** | You got money that you must give back |
| **Paid back** | A loan was paid back, by them or by you |
| **Transfer** | You moved your own money, for example from the bank to cash at an ATM |

A new entry starts with the account you used last. Change it if that is wrong.

**Category.** There are ten: Food, Groceries, Transport, Rent, Shopping, Bills, Health, Phone instalment, Entertainment and Other. Tap the chosen one again to clear it. Without a category the money still counts, but reports show it under **No category**.

**Date and time.** A new entry has the time of now. Tap **Date** or **Time** to change it.

**Note.** Write anything here. Search finds it later.

### Share a bill that you paid

You paid for others too, and they will give you their share.

1. Tap **Add** and enter the **full** amount of the bill.
2. Keep **Spent** and **I paid**.
3. Under **Sharing**, choose one:
   - **Split equally**: tap the names of the people. For somebody new, enter **New person's name** and tap **Add person**. Your own share is included.
   - **Split into parts**: give each part an amount. Choose **My spending** for your share, or **Someone owes me** and a name. **Add another part** makes one more. **Use remaining** fills in what is left.
4. Look at **Split result**. It must say that the parts add up to the full amount.
5. Tap **Save**.

Only your own share counts as spending. The rest is money that people owe you. You find it under **People**.

<img src="images/guide/split-equal.png" width="280" alt="Split equally between you, Amit and Riya, with the split result">

### Somebody else paid for you

1. Tap **Add** and enter **your share** as the amount.
2. Keep **Spent** and choose **Someone else paid**.
3. Enter who paid.
4. Tap **Save**.

It counts as your spending now, and you owe it to that person. No account changes until you pay them back.

### Find an entry

<img src="images/guide/entries.png" width="280" alt="Entries with the search field, the filters and a list by day">

1. Tap **Entries**.
2. Type in the search field. It looks at the name, note, category and person.
3. Or tap a filter, for example **Lent** or **Unclear**. **All** shows everything again.

Search and filter work together. If nothing fits, tap **Show all entries**.

### Change an entry

1. Tap the entry.
2. Tap **Edit**.
3. Change it and tap **Save**.

<img src="images/guide/entry-details.png" width="280" alt="Entry details with the buttons Edit and Delete">

Two things are different:

- **A transfer** cannot be edited. Delete it and add it again.
- **A loan or shared bill that was already paid back, in full or in part.** You can change the note, but not the amount or the person, and you cannot delete it. The app says **Part of this has been paid back. Remove the repayment first**. Delete the repayment entry, change the loan, then add the repayment again.

### Delete an entry, and bring it back

1. Tap the entry, then **Delete**. The app does not ask again.
2. A line at the bottom says **Entry deleted**. Tap **Undo** to bring it back.

**Undo** is there only for some seconds. After that the entry cannot be brought back in the app.

### Unclear entries

An **Unclear** entry is money that moved, but the app does not know why. In this version they come from **Count cash**. They change your balance, but they do not count as spending.

To sort one:

1. On **Home**, tap **1 entry needs review** (the number can be different). Or tap **Entries** and then **Unclear**.
2. Tap the entry, then **Edit**.
3. Choose what it was, for example **Spent**, and a category.
4. Tap **Save**.

You can also leave it unclear. That is better than a guess.

---

## 5. People and dues

A **due** is money that somebody owes. People appear here by themselves when you lend, borrow or share a bill. You cannot add a person without an entry.

<img src="images/guide/people.png" width="280" alt="People: total to receive and to pay, and each person with an amount">

Tap a person to see:

- what was lent or borrowed at first, what was paid and what is left
- the date you expect it back, if you set one
- the history of every entry with this person

<img src="images/guide/person.png" width="280" alt="Rahul owes you: original, paid and left, with a late notice and the history">

### Lend or borrow

1. Tap **Add** and enter the amount.
2. Choose **Lent** or **Borrowed**.
3. Choose the account and enter the name.
4. If you like, set **Expected back by**. If somebody has not paid you by then, **Home** shows it and you get a [notification](#notifications).
5. Tap **Save**.

Always use the same name for the same person. "Rahul" and "Rahul Das" are two people for the app. Tap a saved name to be sure.

### When money is paid back

1. Tap **People**, then the person.
2. Tap **Mark paid back** if they paid you. Tap **Mark that you paid back** if you paid them.
3. The full amount is filled in. If only a part was paid, enter that part. The rest stays due.
4. Choose the account and tap **Save**.

<img src="images/guide/paid-back.png" width="280" alt="Mark paid back: a smaller amount for a part, with the full amount that is due">

If the amount is **more** than what was due, the app asks what the rest was. If they paid you too much, choose **Borrowed** (you must give it back) or **Received** (it is yours). If you paid too much, choose **Lent** or **Spent**.

If somebody owes you for several things, a payment clears the oldest one first.

---

## 6. Plan: salary day, budgets and repeating payments

<img src="images/guide/plan.png" width="280" alt="Plan: safe to spend each day and how it is worked out">

### Salary day and safe to spend

1. Tap **Plan**, then **Set salary day**.
2. Tap the day of the month. If you choose 31, a shorter month uses its last day.

The app then works out an amount for each day until your next salary:

> Available now − what you owe − repeating payments before your salary, divided by the days that are left

Money that others owe you is not counted, because it may come late. To change the day, tap **Change salary day**. There you can also tap **Remove salary day**.

### Budgets

A budget is the most you want to spend on one category in a calendar month.

1. Tap **Plan**. Under **Budgets**, tap a category, for example **Food**.
2. Enter the amount and tap **Save**.

**Home** warns you when 80% is used, and again when you go over. Nothing is blocked. Each month starts at zero. To stop, tap the budget and then **Remove budget**.

### Repeating payments

For rent, recharge or subscriptions.

1. Tap **Plan**, then **Add repeating entry**.
2. Enter the amount and a name.
3. Choose **Every week**, **Every month** or **Every year**, and the **Next date**.
4. If it is always paid from the same account, choose it. If not, the app asks each time.
5. Tap **Save**.

On that day, a card on **Home** asks you:

- **I paid it** saves the entry.
- **Skip** saves nothing and waits for the next date.

The app never saves a repeating payment by itself, and it never pays anything. To end one, tap it under **Plan** and then **Stop repeating**.

<img src="images/guide/repeat-due.png" width="280" alt="A repeating payment that is due today, with the buttons I paid it and Skip">

### Widget buttons

These are your own buttons on the [Quick add widget](#quick-add), for things you often buy.

1. Tap **Plan**. Under **Widget buttons**, tap **Add your first button** or **Change buttons**.
2. Tap **Add a button**.
3. Enter a name, for example Tea.
4. Enter a price if it is always the same. Then one tap on the widget saves it. Leave the price empty to be asked each time.
5. Choose the category and the account, and tap **Save**.

<img src="images/guide/buttons.png" width="280" alt="Widget buttons with names, accounts and prices">

If you save the same thing three times, the app suggests a button under **You often buy**. Tap **Add button** or **Not this**. Tap a saved button to change it, to use **Move earlier** and **Move later**, or to remove it with **Remove button**.

---

## 7. Say it or type it

Tap the **microphone** in the app or on a widget. In the box you can **add** something, **ask** a question or **change** something.

<img src="images/guide/voice-box.png" width="280" alt="Say it or ask: language, microphone and a field to type">

1. Choose **বাংলা** or **English**. The app remembers it.
2. The first time, tap the big microphone and allow it. Later, the box starts to listen when it opens.
3. Speak. Tap the button when you are done.
4. Or write the sentence in **Or type it** and tap **Read it**. This always works, also with no internet.
5. Check the card. Tap **Yes, save it**. If a name is new, the button says **Save and add** with that name. Check the spelling first.

**Nothing is saved before you tap.** If something is missing, the card asks for it. Tap **Change details** to change everything by hand, or **Say it again** to start again.

<img src="images/guide/voice-card.png" width="280" alt="A shared biryani bill, read from one sentence, waiting for Yes, save it">

You can mix Bengali and English, and write Bengali in English letters or in Bengali letters. The [voice phrasebook](VOICE.md) has many more sentences.

> [!IMPORTANT]
> **With version 0.5.0, say one payment at a time.** In later versions you can say several, such as "Lunch 120, chai 10, metro 25", and check a card for each one. Version 0.5.0 has a mistake with such sentences. It saves the first one, then shows it again and forgets the others. If this happens, tap the **X**, look at **Entries**, and add the missing ones one by one. A shared bill, such as "Biriyani 900, Amit er kache 300 pabo", is one payment and works.

### Add something

| Say or type | The app understands |
|---|---|
| Cash e cha 20 taka | Spent ₹20 on tea, from Cash |
| আজ বাজারে ৪৫০ টাকা খরচ হলো | Spent ₹450 on groceries |
| paid electricity bill 900 | Spent ₹900 on bills |
| sare tin hajar taka bhara dilam | Spent ₹3,500 on rent |
| Salary পেলাম 25,000 টাকা | Received ₹25,000 |
| SBI ATM theke 2000 tullam | Moved ₹2,000 from SBI to Cash |
| Rahul ke 3000 taka dilam, January te debe | Lent Rahul ₹3,000, expected back by the end of January |
| রিয়ার কাছ থেকে দেড় হাজার টাকা ধার নিলাম | Borrowed ₹1,500 from Riya |
| Amit paid me back 300 | Amit paid back ₹300, if Amit owes you money. If not, the card asks what happened |
| I owe Amit 300 | Amit paid ₹300 for you |
| Biriyani 900, Amit er kache 300 pabo | A bill of ₹900. Your share is ₹600 and Amit owes you ₹300 |
| split 900 with Rahul and Amit | A bill of ₹900, shared equally by three |

Tips:

- Name the account if it is not the one you used last: "SBI theke 500 taka bazar".
- Name the day if it was not today: "got 500 from Amit yesterday", "5 tarikh bhara 5000 dilam".
- "Rahul ke 3000 taka dilam" means that you pay Rahul back, if you owe Rahul money. If not, it is a loan. The card shows which one, so look at it.
- "paid Rahul 500" can mean many things. The card asks you what happened.

### Ask something

| Ask | You see |
|---|---|
| How much did I spend on food this month? | Food this month, and last month up to the same day |
| ajke koto khoroch holo | What you spent today |
| এই মাসে কত খরচ হয়েছে | What you spent this month |
| where did my money go last month | Last month by category |
| what was my biggest expense this week | The largest payments |
| when did I last pay for a haircut | The last time |
| Rahul er kache koto pabo | What Rahul owes you |
| who owes me money | All dues |
| amar kache koto taka ache | Your balance |
| how much is left in SBI | The balance of one account |
| how much food budget is left | What is left of a budget |
| can I afford a phone for 5000 | What stays for each day after you buy it |

The app counts every answer itself, from your own entries. The entries are listed below many answers, so you can check them. A shared bill is listed with its full amount, but only your share is counted.

<img src="images/guide/voice-answer.png" width="280" alt="An answer about food this month with the entries behind it">

### Change something

| Say or type | What it does |
|---|---|
| Delete the last tea | Deletes that entry |
| kalker cha ta delete koro | Deletes yesterday's tea |
| change the last tea to 15 | New amount |
| move the last tea to shopping | New category |
| change the last tea to SBI | New account |
| Add a button coffee 30 | New widget button |
| Set food budget to 3000 | New budget |
| my salary comes on the 5th | New salary day |
| Netflix 199 every month on the 12th | New repeating payment |
| stop the gym | Ends the repeating payment called Gym |

You always see what will change, and must confirm it. If the app chose the wrong entry, tap the right one under **Another one?**. After deleting, you can tap **Undo**.

<img src="images/guide/voice-change.png" width="280" alt="A change that waits to be confirmed: the entry now, and what it will become">

### If your phone does not know Bengali

Many phones cannot understand Bengali without internet. The app then says **This language is not on your phone yet** or **Your phone does not know this language offline**. You can:

- get the speech model, see below
- tap **Get বাংলা for offline use**, if the app shows this button
- type the sentence
- tap **Or type it** and use the microphone of your keyboard. This is free, but the maker of the keyboard may get your voice
- use an online provider with your own key, see below

### The speech model (Bengali and English without internet)

TinyASR is a small, free model that turns speech into text on your phone. Your recordings never leave it.

1. Use Wi-Fi if you can. The download is 71 MB, and takes about 81 MB on the phone.
2. Open **Settings** and scroll to **Speech model, on this phone**.
3. Tap **Get the speech model**. Keep the app open until it is done.

The app then uses it by itself. Under **Who hears you** you can go back to **Android, on this phone** at any time. **Remove the speech model** gives the storage back.

Choose **বাংলা** or **English** before you speak. The words come when you have finished, not while you speak. The model can mishear, most of all short words and English words in a Bengali sentence. Look at the amount before you save.

### Online providers (only if you want one)

You do not need this. It is off until you set it up. An online provider is a company whose computers can hear your voice or read an unusual sentence. You need your own account there, and that company can charge you money.

| Provider | Can hear you | Can understand you |
|---|:---:|:---:|
| Sarvam, OpenAI, Groq | Yes | Yes |
| Google Gemini, Anthropic Claude, OpenRouter | No | Yes |

To set one up:

1. Open **Settings** and scroll to **Online AI, if you want it**.
2. Tap a provider. Read what will be sent to it.
3. Make a key on the provider's website. The app shows the address.
4. Enter the key.
5. To let it hear you, tap **Let Sarvam hear me** (with the name of your provider).
6. To let it understand you, tap **Choose a model to understand me**, then tap a model.

<img src="images/guide/online-provider.png" width="280" alt="Settings for an online provider, with the warnings about what is sent">

Then **Settings** shows two choices, **Who hears you** and **Who understands you**. You can change each one at any time. To stop everything, choose **Android, on this phone** and **Only the rules**. To delete the key, tap the provider and then **Remove the key from this phone**.

**What is sent:**

| If the provider… | It gets |
|---|---|
| hears you | Every voice recording and its language, with all names and amounts you say |
| understands you | Sentences the app is not sure about, spending without a category together with the names of the categories, and for the summary on **Home** the totals, categories and largest payment of that week or month. This summary is sent when you open **Home**, without another tap |

Every request also has your key and, as Android adds it, the model of your phone and its Android version. Your list of entries, your people and your balances are never sent. Sarvam may use what you send to improve its models. You can turn that off in your account at Sarvam.

---

## 8. Home screen widgets

Widgets let you add and look without opening the app.

<img src="images/guide/widgets.png" width="320" alt="Spendember widgets on a home screen">

### Put a widget on your home screen

The words can be a little different on your phone.

1. Touch and hold an empty place on the home screen.
2. Tap **Widgets**.
3. Find **Spendember** and open it.
4. Touch and hold a widget, move it to a free place and let go.

To change the size, touch and hold the widget, let go, and pull its edges. A taller widget shows more. To remove it, touch and hold it and pull it to **Remove**.

### The six widgets

| Widget | What it does |
|---|---|
| **Balance** | Shows **Available now**. It is hidden until you tap **Show**, and hides again after 30 seconds |
| **Quick add** | Your own buttons, **Custom** and **Speak** |
| **Say it or ask** | Opens the voice box. A wide one also has **Type** |
| **Dues** | Who owes you, and who is late. Tap **Received** when somebody pays you |
| **Today** | What you spent today and this month |
| **Needs review** | Your newest [Unclear entry](#unclear-entries), with buttons to sort it |

All widgets except **Needs review** have a microphone or a **Speak** button.

### Quick add

- **A button with a price**, such as "Tea ₹20", saves at once. The widget then says **Tea added** with an **Undo** button.
- **A button with …** asks for the amount first.
- **Custom** opens a small box for any other spending. Enter the amount and what it was, and scroll down for the category and the account. Or write one line, such as "Biryani 180 from bank", and tap the tick. Turn on **Save as a widget button** to keep it as a button.

You need a cash account for this widget. The app makes one at the start.

<img src="images/guide/quick-add-box.png" width="280" alt="The Quick add box: the amount, the number pad, one line to type or say, and what it was">

You make the buttons under [Plan](#widget-buttons). On some phones you can also touch and hold the widget and tap the small pencil.

### Dues

Tap **Received** next to a name. The amount that is due is filled in. Enter less if only a part was paid, choose the account and tap **Save**. Only bank and cash accounts can be chosen here. For a wallet, use **People** in the app.

---

## 9. Reports

Open **Home** and tap the line that says what you spent today and this month. In version 0.6.0 and older, tap **See reports**.

<img src="images/guide/report.png" width="280" alt="Report for a month: spent so far, the unclear line and six months as bars">

1. Choose **Month** (from the 1st) or **Salary to salary**. The second one needs a [salary day](#salary-day-and-safe-to-spend).
2. Tap the arrows to go to an earlier or later time. Or tap one of the six bars.
3. Under **By category**, tap a part of the ring to see its name, amount and share.
4. Tap a category in the list below to see the entries behind it.

<img src="images/guide/report-categories.png" width="280" alt="Spending by category with amounts and shares, and the buttons to save a copy">

What you see:

- **Spent** is only real spending, as on **Home**. Lending, transfers and paying back are not in it.
- The app compares with the time before. While a month is not over, it says so and shows **so far**.
- **Unclear** is money that is not sorted yet. It is **not** in the total. Tap the line to see the entries. When you sort them, the report becomes complete.
- **No category** is spending without a category.

### Save a report as a file

1. Go to the month you want.
2. Under **Save a copy**, tap **Save as CSV** or **Save as PDF**.
3. The app says **This file is not locked**. Tap **Choose where to save**.
4. Choose a place and save it.

- **CSV** has every entry of that time. You can open it in Excel or Google Sheets.
- **PDF** has the report itself: the total, categories and six periods.

> [!WARNING]
> These files are **not encrypted**. Anybody who has the file can read it, with the names in it. They are also **not backups**: the app cannot read them back.

---

## 10. Backup and restore

Your data is only on your phone. If the phone is lost or broken, or you delete the app, everything is gone. Only a backup helps. Android's own backup does not include Spendember.

### The first backup

1. Open **Settings** and tap **Back up now**.
2. Think of a passphrase with at least 10 characters. Enter it twice and tap **Continue**. A few words that only you know are good.
3. The app shows a **spare code**. Write it on paper. Do not keep a screenshot of it: a picture can be lost with the phone, or seen by others.
4. Tap **I wrote it down**.
5. Enter the last 4 characters from your paper and tap **Finish**.
6. Choose where to save the file and save it. Its name is like `spendember-2026-12-28.mtbak`.
7. Wait for **Backed up. The file was read back and checked.**

> [!WARNING]
> The passphrase **or** the spare code opens the file. If you lose **both**, nobody can open it, not even the makers of the app. Keep the paper at home, not with the phone.

<img src="images/guide/backup-done.png" width="280" alt="Back up: the file was read back and checked">

### Keep the file outside the phone

A backup that is only on the phone is lost with the phone. When you save it, choose Google Drive or another cloud place, if your phone offers it. Or save it on the phone and copy it to your computer. The file is encrypted, so others cannot read it.

### Later backups

Open **Settings** and tap **Back up now**. You only choose where to save. You do not enter the passphrase again. The app never makes a backup by itself. If the last one is older than a week and something has changed, **Home** and one notification tell you. The same happens if you have used the app for a week without any backup.

To use a new passphrase, tap **Change passphrase and code**. You also get a new spare code. Old files still open only with the **old** passphrase and code.

### Restore a backup

On a new phone, install the app first and copy the `.mtbak` file to the phone, or to your cloud place.

1. On **Home**, scroll down and tap **Restore a backup**. If you already have entries, it is under **Settings**.
2. Tap **Choose the file**, find your backup and tap its name.
3. Choose **Passphrase** or **Spare code**, enter it and tap **Open**. For the code, small or capital letters and the lines between the groups do not matter.
4. The app shows the date, the number of entries and each balance, in the backup and on this phone. Nothing has changed yet.
5. Tap **Replace what is on this phone**. The app starts again.

<img src="images/guide/restore-preview.png" width="280" alt="Restore: entries and balances in the backup next to those on this phone">

> A restore **replaces** everything in the app. It does not mix the two.

### Keep it or go back

After a restore, **Home** asks **Does everything look right?**

- **Keep it**: you are happy with it. The old data is deleted for good.
- **Go back**: you get back what was on the phone before. Anything you added after the restore is lost.

Look at your balances first, then choose. Until you choose, you cannot restore another file.

<img src="images/guide/restored.png" width="280" alt="Home after a restore, with the buttons Keep it and Go back">

### What is in a backup

| In the file | Not in the file |
|---|---|
| Accounts, entries, people and dues | Keys for online providers |
| Budgets, salary day and repeating payments | App lock and other settings |
| Widget buttons | Light or dark colours, and the widgets on your home screen |

On a new phone, set up a passphrase again before the first new backup.

---

## 11. App lock

The app lock keeps other people out of Spendember when they have your phone in their hand. It uses the fingerprint, face or PIN of your phone. There is no extra password to remember.

### Turn it on

1. Your phone must have a screen lock. If not, set one in the settings of Android first.
2. Open **Settings**. Under **App lock**, tap **Lock with fingerprint or PIN**.
3. Use your fingerprint or PIN.
4. Choose **Lock after leaving the app**: **At once**, **1 minute** or **5 minutes**. It starts with 1 minute.

To turn it off, tap **Lock with fingerprint or PIN** again.

When you come back after that time, the app shows only its name and **Unlock**. After the phone starts again, the app is always locked. Turning off the screen counts as leaving.

### While the app lock is on

| | |
|---|---|
| **Quick add** widget | Your buttons, **Custom** and **Undo** still work, and the names and prices of your buttons stay visible. New buttons are not suggested |
| **Balance**, **Today**, **Dues** and **Needs review** widgets | No amounts and no names, only **Locked. Tap to open**. This stays, even after you unlock the app |
| Adding by voice | Works. The card does not show your saved names |
| Questions and changes by voice | Ask for your fingerprint or PIN first |
| Sentences that need your dues, such as "Rahul ke 500 dilam" | Also ask first, because the answer shows who owes money |
| Notifications | Only say that something is due, without a name |
| List of recent apps | Hides what is in Spendember. After version 0.5.0, this works only on Android 13 and newer |

Version 0.5.0 blocks screenshots while the lock is on. Later versions allow them.

The app lock protects the **screens**. If you remove the screen lock of your phone, the app lock turns off and the app tells you.

---

## 12. Settings, colours and notifications

Open **Settings** with the button with two sliders at the top.

<img src="images/guide/settings.png" width="280" alt="Settings: app lock, backup and updates">

| Part | What you find there |
|---|---|
| **App lock** | [Lock the app](#11-app-lock) |
| **Backup and restore** | [Save and bring back your data](#10-backup-and-restore) |
| **App updates** | Your version, and [new versions](#update) |
| **Voice entry**, or **Who hears you** and **Who understands you** | How your voice is used |
| **Online AI, if you want it** | [Providers with your own key](#online-providers-only-if-you-want-one) |

### Dark colours

Tap the **moon** at the top to use dark colours. Tap the **sun** for light ones. The app starts light, also when your phone is dark, and remembers what you tap. Version 0.5.0 and older start with the colours of your phone. The widgets follow the colours of your phone.

<img src="images/guide/home-dark.png" width="280" alt="Home in dark colours">

### Notifications

The app asks for permission when you set an expected date, save a repeating payment, tap **Back up now** or turn on the daily look for updates. It looks once a day, in the morning at about 9. Your phone can make this later to save battery. It tells you when:

- somebody is late paying you back
- a repeating payment is due
- your backup is older than a week, or there is none after a week
- a new version is out, if you turned that on

Each thing is told only once. When **you** are late paying somebody, only **Home** shows it. The notification never shows an amount, and names are not shown while the phone is locked.

If you see no notifications, open the settings of Android, then **Apps**, **Spendember** and **Notifications**, and allow them.

---

## 13. Privacy in plain words

- Everything you save stays on your phone, in an encrypted form. There is no account and no server of ours.
- There are no ads, and nobody counts what you do in the app.
- The app does not go online by itself. It goes online only when you look for updates, turn on the daily look for updates, get the speech model, or set up an online provider. More in [Privacy and security](PRIVACY.md).
- The app does **not** read your SMS, your bank account or your other apps. It cannot send money.
- It asks for only two permissions: the microphone, for your voice, and notifications. The app works without both.
- Backup files are encrypted. **CSV and PDF files are not.**

---

## 14. What the app cannot do yet

- **It cannot read bank statements.** You cannot open a PDF, Excel or CSV file from your bank. Work on this has started, but there is nothing to use on the screen yet. A payment that you do not enter is not in the app.
- It cannot connect to your bank or read bank messages.
- It has no credit card account.
- You cannot add your own categories.
- You cannot delete an account, or rename or remove a person.
- It cannot read CSV files, also not its own.
- It does not make backups by itself, and it cannot use the same data on two phones.
- The screens are in English only. You can speak and type in Bengali.
- The only currency is the rupee (₹).

---

## 15. Problems and questions

**The balance is not the same as in my bank.**
A payment is missing or was entered twice. Compare **Entries** with your bank. Also look at the **Opening balance** and **Opening date** of the account. Entries before the opening date do not change the balance. For cash, use [Count cash](#count-your-cash).

**What is "Unexplained cash", and why is something Unclear?**
You counted your cash and it was different from the app. Say what it was, or leave it. See [Unclear entries](#unclear-entries).

**I lent money. Why did my spending not go up?**
Lending is not spending, because the money should come back. It is under **To receive**.

**A friend will never pay me back. What can I do?**
Open the loan under **Entries**, tap **Edit** and change it to **Spent**. If a part was paid back, you must delete that repayment first.

**I deleted something by mistake.**
Tap **Undo** at once. When the line is gone, add the entry again.

**The app does not understand my Bengali.**
Many phones do not know Bengali offline. Type the sentence, or see [If your phone does not know Bengali](#if-your-phone-does-not-know-bengali).

**The microphone is not allowed.**
Tap **Open app settings** in the voice box and allow the microphone. You can also type.

**The app heard more than one amount.**
Enter the right one on the card.

**I forgot my passphrase.**
Use the spare code from your paper. If you still have the app with your data, tap **Change passphrase and code** in **Settings** and make a new backup. If the phone **and** the passphrase **and** the code are gone, nobody can open the file.

**My backup does not open.**

| The app says | Do this |
|---|---|
| That does not open this file | Check the passphrase or the code. A file from before you changed the passphrase needs the old one |
| This is not a Spendember backup | Choose the file that ends in `.mtbak` |
| The file is not complete | Copy the file again |
| The file is damaged or was changed | Use another copy |
| This backup was made by a newer version | Update the app first |
| First say on Home whether to keep what you restored last | Tap **Keep it** or **Go back** on **Home** |

**The app says "Your data cannot be opened".**
The key that opens your data is no longer on the phone. This is rare. Nothing was deleted. Do **not** uninstall the app and do **not** clear its storage. Tap **Restore a backup** and choose your backup file. Without a backup, the data cannot be read.

**The app says "Spendember could not start".**
Nothing was deleted. Close the app and open it again. Start the phone again if this does not help.

**A widget says "Locked. Tap to open".**
The [app lock](#11-app-lock) is on. Widgets then show no amounts, even when the app is open.

**A widget says "Open Spendember".**
The widget could not read your data. Tap it to open the app.

**Nothing happens when I look for updates.**
You need internet. If the app says that GitHub got too many requests, try again in an hour.

**Android does not install the update.**
Download the file from the [official page](https://github.com/snehangshu2002/spendember/releases/latest) and use the same kind of file as before. Make a backup before you try anything else. Uninstalling deletes your data.

**I found a mistake in the app.**
Write to us in the [list of issues](https://github.com/snehangshu2002/spendember/issues). Everybody can read it, so do not put real names, amounts or screenshots with your own data in it.
