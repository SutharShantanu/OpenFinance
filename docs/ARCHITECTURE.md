# OpenFinance — Architecture & Module Map

## Overview

OpenFinance is an **offline-first, privacy-first** Android personal finance application built with:

- **Language:** Kotlin 2.2.10
- **UI:** Jetpack Compose + Material 3 `1.5.0` (Expressive API), single-activity (`MainActivity`)
- **Pattern:** Clean Architecture boundaries with MVVM (`ViewModel` + `StateFlow`)
- **Navigation:** Navigation Compose `2.8.9` with `@Serializable` type-safe routes (`OpenFinanceRoute`)
- **Persistence:** Room `2.7.0` + SQLCipher `4.21.0` (`SupportOpenHelperFactory`), schema v9
- **Preferences:** DataStore Preferences `1.1.7` (isolated primary & decoy stores)
- **Async:** Kotlin Coroutines & Flow
- **Background work:** WorkManager `2.10.0`
- **Widgets:** Glance AppWidget `1.1.1`
- **DI:** Manual constructor injection via `AppContainer` + `OpenFinanceViewModelFactory` (see [ADR-0001](ADR-0001-module-and-di-strategy.md))

## Module / Package Map

OpenFinance currently ships as a single `:app` Gradle module with strict package boundaries aligned to the recommended architecture:

| Logical Boundary | Repository Package | Responsibility |
|---|---|---|
| `app` | `com.example` | `OpenFinanceApp`, `AppContainer`, `MainActivity` |
| `core:common` | `com.example.core.util` | `MoneyFormatter` (paise-safe INR lakh/crore), `DateUtils` |
| `core:designsystem` | `com.example.ui.theme` | Stitch light/dark color schemes, `FinancialColors`, `OpenFinanceTypography` (`>= 12sp`, `tnum`), `ExpressiveTokens` |
| `core:ui` | `com.example.ui.components` | `AmountText`, `Charts`, `ExpressiveComponents`, `StateComponents` (loading/empty/error/offline/permission-denied) |
| `core:navigation` | `com.example.ui.navigation` | `OpenFinanceRoute`, `TOP_LEVEL_DESTINATIONS` (`Home`, `Activity`, `Insights`, `Planning`, `Settings`) |
| `core:database` | `com.example.data.local` | `OpenFinanceDatabase` (v9), `OpenFinanceDao`, `DatabaseEncryptionMigrator`, `DatabaseIntegrityChecker`, Room entities |
| `core:datastore` | `com.example.data.preferences` | `UserPreferencesRepository` (theme, privacy masking, PIN hash & monotonic lockout, SMS consent, encrypted secrets) |
| `core:security` | `com.example.core.security` | `DatabaseKeyManager`, `KeystoreCryptoManager`, `PinHasher`, `OfbakArchiveManager`, `BackupCryptoManager`, `ReceiptCryptoManager` |
| `domain:models` / `domain:ledger` / `domain:validation` | `com.example.domain.engine` | `AccountingEngine`, `AccountEngine`, `CreditCardEngine`, `LoanEngine`, `BudgetEngine`, `SavingsGoalsEngine`, `RecurringPaymentsEngine`, `FinancialCalendarEngine`, `IouEngine`, `SalaryEngine`, `IncomeEngine`, `SalaryReconciliationEngine`, `EpfEpsEngine`, `AnnualIncomeSummaryEngine`, `FinancialIntelligenceEngine`, `LedgerValidator`, `LoanEmiCalculator`, `SalaryCalculator`, `AnalyticsEngine`, `ReportEngine`, `TaxEngine`, `CareerEngine`, `InvestmentEngine` |
| `domain:sms` | `com.example.domain.sms` | `SmsParserPipeline`, `BankSmsParserAdapter`, `SmsReviewCandidate`, `SmsParseOutcome` |
| `platform` | `com.example.platform.*` | `SmsInbox` / `BankSmsReceiver`, `OpenFinanceNotificationListener`, `DriveBackup`, `GmailStatements`, `SalarySlips`, `EpfoSms`, `LocalMcpServer`, `OpenFinanceWidgets`, `AppUpdater` |
| `feature:home` | `com.example.ui.screens.home` | Home dashboard & ViewModel |
| `feature:transactions` | `com.example.ui.screens.activity` | Activity ledger, review queue, categories, debts |
| `feature:insights` | `com.example.ui.screens.insights` | Analytics, investments, tax, career/EPF, BYOK AI chat |
| `feature:planning` | `com.example.ui.screens.{planning}` | Budgets, credit cards, loans, salary, savings goals, recurring bills |
| `feature:settings` / `backup` / `sms` | `com.example.ui.screens.settings` | Accounts, permissions, security, backups, sync, connected apps, about |
| `core:testing` | `app/src/test` & `app/src/androidTest` | JUnit + Robolectric + Compose UI tests |

## Single-Activity Navigation

Primary top-level destinations (`OpenFinanceRoute`):
1. `Home` — net cash, debt coverage, monthly cash flow, upcoming bills
2. `Activity` — transaction ledger, search/filter, SMS review queue, categories, debts
3. `Insights` — spending analytics, health score, investments, tax, career/EPF, AI chat
4. `Planning` — budgets, credit cards, loans & EMIs, salary, savings goals, recurring items
5. `Settings` — accounts, security & App Lock, `.ofbak` / Drive backups, SMS consent & permissions, appearance, about

On compact widths (`< 600dp`), navigation renders as a `ShortNavigationBar`. On wider screens (`>= 600dp`), it transitions to a collapsible `WideNavigationRail`.

## Design System Tokens

Aligned with `stitch_openfinance_android_redesign.zip` (`openfinance_design_system.md`):
- **Light:** Warm ivory `#FAF9F5`, Forest green `#0F3D2E`, Muted sage `#EAECE4`, Restrained lime `#C9E86B`
- **Dark:** Charcoal `#121413`, Layered graphite (`#0D0F0E`, `#181B19`, `#1F2320`, `#282D29`, `#323833`), Emerald `#7CD4A7`
- **Offline Typography (SIL OFL bundled in `app/src/main/res/font/`):**
  - `Albert Sans` (`albert_sans.ttf`) — display, headlines, titles
  - `Commissioner` (`commissioner.ttf`) — body, navigation, labels
  - `Source Code Pro` (`source_code_pro.ttf`) — tabular numerals, masked account refs, telemetry
  - Legacy choices (`Google Sans Flex`, `JetBrains Mono`) remain available in Appearance settings.
- **Numerals:** Tabular lining numerals (`tnum`), INR lakh/crore grouping (`MoneyFormatter`)
- **Typography floor:** Minimum `12sp` across all Material 3 and expressive styles; touch targets `>= 48dp`
- **Privacy masking:** Restored `hideBalances` DataStore preference masks all monetary displays (`₹ •••••`) and widgets.
