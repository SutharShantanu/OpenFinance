<div align="center">

# OpenFinance

**Private, on-device personal finance for Android. Your bank SMS, card statements and payslips, tracked for you.**

OpenFinance reads the bank and card messages already on your phone, the e-statements in your Gmail
and the payslips in your Google Drive, and turns them into balances, card bills, EMIs, salary and PF
tracking. Nothing is sent to a server we run, because there isn't one.

[![Build](https://github.com/SutharShantanu/OpenFinance/actions/workflows/android.yml/badge.svg?branch=master)](https://github.com/SutharShantanu/OpenFinance/actions/workflows/android.yml)
[![Latest release](https://img.shields.io/github/v/release/SutharShantanu/OpenFinance?label=release)](https://github.com/SutharShantanu/OpenFinance/releases/latest)
![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Material 3](https://img.shields.io/badge/Material-3%20Expressive-6750A4)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

**[Download latest APK](https://github.com/SutharShantanu/OpenFinance/releases/latest)** &nbsp;·&nbsp;
[Nightly build](https://github.com/SutharShantanu/OpenFinance/releases/download/nightly/OpenFinance.apk) &nbsp;·&nbsp;
[All releases](https://github.com/SutharShantanu/OpenFinance/releases)

</div>

<p align="center">
  <img src="docs/screenshots/home.png" width="23%" alt="Home: cash, debt coverage and monthly totals" />
  <img src="docs/screenshots/planning-cards.png" width="23%" alt="Planning: credit cards with due badges and limit used" />
  <img src="docs/screenshots/planning-loans.png" width="23%" alt="Planning: loans and EMIs with paid and left" />
  <img src="docs/screenshots/insights.png" width="23%" alt="Insights: interactive charts" />
</p>
<p align="center">
  <img src="docs/screenshots/activity.png" width="23%" alt="Activity: transactions grouped by day" />
  <img src="docs/screenshots/home-dark.png" width="23%" alt="Home in dark theme" />
</p>
<p align="center"><sub>Screenshots use the app's built-in demo data.</sub></p>

---

## Install

1. Download `OpenFinance-vX.Y.Z.apk` from the **[latest release](https://github.com/SutharShantanu/OpenFinance/releases/latest)**.
2. Open it on your phone and allow installs from your browser when prompted.
3. Grant SMS access when asked. Everything else (Gmail, Drive, notifications) is optional and can be
   turned on later under **Settings → Permissions**.

Or from a computer with `adb`:

```bash
adb install -r OpenFinance-vX.Y.Z.apk
```

## Features

### Accounts and cards from SMS
- Bank accounts, balances and transactions detected from bank SMS, including the newer `.bank.in` senders.
- Credit cards with statement balance, minimum due, due date and unbilled spends.
- Balance check per account by SMS (SBI, ICICI, HDFC) or missed call; the bank's reply SMS updates the account.
  Limited to 2 checks per account in 24 hours, with a confirmation, so the bank doesn't flag the account.
- Card rows show **due in N days** and **bills in N days** badges, and **limit used** the way banks count it
  (current bill plus EMI balances blocked on the card).
- Payment-app notifications (UPI apps) are read too, so nothing is missed when a bank skips an SMS.

### Card and account statements from Gmail
- Finds e-statement PDFs in Gmail (read-only), unlocks them with your name/DOB/card digits, and reads totals,
  minimum due, due date and credit limit, including table-style layouts.
- Per-bank password recipes for banks with unusual password formats.
- **Card EMIs from statements** (SBI Card, ICICI): each running EMI plan becomes a loan with instalments paid
  and left, the balance to go, and the purchase it was converted from.

### Bills, EMIs and planning
- Bills grouped into **this month** and **next month**: card bills, EMIs and recurring payments, with the next
  card bill estimated from unbilled spends.
- Marking something paid always asks which transaction paid it, so nothing is marked paid on its own.
- Cards and loans expand into receipt-style details. Each loan has a payment history timeline with the
  principal and interest of every EMI, and EMIs found only by SMS can be completed with loan details.
- Budgets, goals and reminders for cards, EMIs, recurring bills, budgets, salary and goals.

### Salary, payslips and PF
- **Monthly pay**: one list per month, grouped by year, with the payslip's net, gross and PF, the salary
  credit that arrived for it (around the 3rd of the next month) and whether it matches, plus variable pay.
- Payslips sync automatically from a Google Drive folder named like "Salary Slips", including folders
  another account shared with you, and open inside the app.
- **PF**: EPFO balance via missed call (the reply SMS is read back), monthly contributions from EPFO SMS,
  and withdrawals (EPFO credits are filed as *PF Withdrawal* automatically).

### Health score and the Home card
- **Savings vs debt**: bank and cash plus money lent out, against card debt, all loans left and money
  borrowed. It's the biggest part of the financial health score, and the Home card shows how much of your
  debt your savings cover.
- Interactive charts: tap or drag for tooltips on income vs spend, daily spend, net worth and categories.

### Categories that learn
- Pick a category once for a merchant and its other and future transactions follow
  (e.g. a paan shop goes to Food & Dining, DMRC to Transport).
- Lending categories: *Money Lent*, *Money Borrowed* and *Settlement*, kept out of income and spending.
- With AI on, new payees the rules can't place are categorised by your own AI key; anything still unclear
  sends a notification asking you to pick the category.

### Privacy and security
- All data stays in an on-device Room database. No analytics, no backend.
- Android Auto Backup is turned off, so your data never goes to Google's device backup; use the app's own
  encrypted backups below.
- App lock with a 4-digit PIN (system keyboard) and an optional fingerprint button.
- Backups: Google Drive app-data folder (hidden, only this app can read it; daily automatic option) or an
  encrypted `.pwbackup` file you keep yourself.

### AI, bring your own key (optional)
- Gemini, OpenAI, Anthropic, OpenRouter, Groq or any OpenAI-compatible endpoint; add a key for as many as you like.
- Each question uses the newest model your key can reach. When its quota runs out it falls back to a free
  model, then to your other keys.
- Keys are stored encrypted with the Android Keystore and only ever sent to their provider. Only summary
  totals and payee names (with typical amount, tags and UPI handle such as `@okaxis`) are shared, never raw SMS.
- **AI chat** in Insights remembers the conversation (encrypted, on the phone) for follow-up questions,
  and you can attach a PDF or text document to ask about it; its text is read on the phone.

### Home-screen widgets
- **Cash and debt**: available cash, how much of your debt your savings cover, net position, and a sync button.
- **Upcoming bills**: next card bills, EMIs and bills with days left.
- **This month**: spent against income, and the net.
- **Next card bill**: the card due soonest, red when it's within 3 days.

Widgets use your wallpaper's Material You colours, follow **Hide balances**, and refresh after each SMS sync.

### Experience
- Material 3 Expressive: dynamic color, expressive shapes and motion, floating short navigation bar,
  connected button groups, segmented lists.
- Settings for accounts and cards, salary, statements, appearance, AI, import/export (CSV and JSON),
  security and backups, reminders, permissions and an About page with release notes.
- **Updates from GitHub Releases**: after you update, a sheet shows what's new; when a newer release is
  out, the app offers it with its changelog. Settings → About shows your version and recent changes.

## Google sign-in setup (for your own build)

Gmail statements, Drive backup and payslips use Google's `AuthorizationClient` with an **Android OAuth
client** in a Google Cloud project:

1. Create an Android OAuth client for package `com.aistudio.openfinance.k7m9xp` with your signing key's SHA-1
   (`keytool -list -v -keystore ~/.android/debug.keystore -storepass android`).
2. Enable **Gmail API** and **Google Drive API**.
3. Under **Data access** add the scopes `gmail.readonly`, `drive.appdata` and `drive.readonly`.
4. While the app is in *Testing*, add each Google account that signs in under **Audience → Test users**.

No client secret ships with the app; the Android client is matched by package name and SHA-1.

## Build

Requirements: JDK 21 and the Android SDK (compileSdk 37).

```bash
./gradlew :app:testDebugUnitTest   # unit tests (JUnit + Robolectric)
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest --tests '*ReadmeScreenshots'   # re-render docs screenshots into app/build/readme-screenshots
```

Debug builds sign with `./debug.keystore` when present, otherwise the standard Android debug key.
Release builds are shrunk with R8 and sign with `my-upload-key.jks` (`KEYSTORE_PATH`, `STORE_PASSWORD`,
`KEY_PASSWORD`) when provided, otherwise with the same debug key, so they install over debug builds.

### Distribution note

OpenFinance is built in two ways from the same code:

| | Direct APK (`release`) | Google Play (`play`) |
| :--- | :--- | :--- |
| Bank SMS: read, receive, send a balance enquiry | With consent | Not included, no SMS permission |
| Updates | In the app, from GitHub Releases | By Google Play |
| Everything else | Same | Same |

```bash
./gradlew :app:bundlePlay          # app/build/outputs/bundle/play/app-play.aab
./gradlew :app:assemblePlay && scripts/check-play-build.sh app/build/outputs/apk/play/app-play.apk
```

`BuildConfig.DIRECT` switches the features, `app/src/play/AndroidManifest.xml` removes the permissions.
Both share the application ID and the backup format, so an encrypted backup moves between them. Only the
direct APK is published so far.

## CI and releases

GitHub Actions (`.github/workflows`):

| Workflow | Trigger | Output |
| :--- | :--- | :--- |
| **Build Debug APK** (`android.yml`) | push / PR to `master`, manual | Unit tests, debug APK artifact, rolling **nightly** pre-release |
| **Publish Release** (`release.yml`) | after a green `master` build, `v*` tags, manual | Signed APK + AAB + `checksums.txt` as release `v1.0.<build>`, with "What's new" written from the commits since the last release |

Version code and name come from the CI run number, so nightly build *N* and release `v1.0.N` are the same commit.

Repository secrets:

| Secret | Purpose |
| :--- | :--- |
| `DEBUG_KEYSTORE_BASE64` | Stable signing key (base64). Keeps the SHA-1 registered for Google sign-in and lets updates install over earlier builds. |
| `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` | Optional release key. When set, releases sign with it instead. |

## Tech stack

Kotlin 2.2 · Jetpack Compose · Material 3 Expressive (material3 1.5) · Room · DataStore · WorkManager ·
OkHttp/Retrofit · Coil · PdfBox-Android · Google Play Services Identity (`AuthorizationClient`) ·
JUnit + Robolectric.

## Project layout

```
app/src/main/java/com/example/
  data/        Room entities and DAO, repository, preferences, BYOK AI service
  domain/      SMS and statement parsers, insight engine, bill planner
  platform/    SMS/notification detection, Gmail statements, Drive payslips and backup, EPFO, updates
  ui/          Compose screens (home, activity, insights, planning, settings), components, theme
```

## Contributing

Issues and pull requests are welcome. Please run `./gradlew :app:testDebugUnitTest` before opening a PR,
and never include real SMS, statements, payslips or account numbers in tests: use made-up values.

## License

OpenFinance is free software under the [GNU General Public License v3.0](LICENSE): you can use, study,
change and share it, and builds or forks you distribute must stay open under the same licence.
