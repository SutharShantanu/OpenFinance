# OpenFinance — Personal Finance Manager (Android)

OpenFinance is an offline-first, privacy-focused personal finance manager for Android tailored for an India-first financial workflow in INR. It unifies manual ledger accounting, Play-safe automated transaction detection, credit card and EMI management, salary tracking, budgeting, financial health analytics, and optional BYOK AI insights inside a bright, modern Material 3 experience.

## User Review & Critical Decisions

> [!IMPORTANT]
> All Phase 1 preferences have been locked into this blueprint. Review the scope and architectural trade-offs below before approving execution.

- **Confirmed Release Scope**: Full **V1 Core + V2 Automation + V3 Financial Intelligence** delivered together in a cohesive app.
- **Confirmed Brand & Aesthetic**: **OpenFinance** — Bright Modern Material 3 with Dynamic Color support, light/dark/system modes, and selectable accent palettes.
- **Confirmed Detection Strategy (Play-Safe)**: **NotificationListenerService + CSV/Statement Import + SMS/Alert Paste Parser** (no `READ_SMS` or broad storage permissions requested).
- **Confirmed First-Launch Experience**: Clean empty state with a prominent **one-tap "Load Realistic INR Demo Data"** toggle alongside immediate manual account/transaction creation.
- **Architectural Note (Single `:app` Module with Clean Layer Packages)**: Instead of splitting into 20+ Gradle subprojects, Clean Architecture layers (`core`, `domain`, `data`, `ui/feature`) will be structured as strict packages with constructor-injected repositories and use cases to keep builds fast and deterministic while preserving full modularity.

---

## 1. Overview & Core Concept

- **What It Does**: Gives a single individual a complete, offline-first financial command center—tracking bank accounts, cash, wallets, UPI/card spends, credit card cycles, loans & EMIs, salary appraisals, budgets, savings goals, recurring bills, net worth, cash-flow forecasts, and optional encrypted backups.
- **Target Audience / Persona**: An individual in India managing multiple savings accounts, UPI apps, credit cards, education/home/vehicle EMIs, monthly salary deductions (PF/tax), and savings milestones without sharing banking credentials or requiring a subscription.
- **Key Value**:
  - **Zero-error integer accounting**: Every balance and calculation uses integer minor units (`Long` paise) so rounding errors never occur.
  - **Strict accounting separation**: Internal transfers never inflate income/expenses; credit card purchases count as expenses at swipe time while bill payments reduce liability without double-counting; refunds link to original transactions; reversals cancel spend impact.
  - **Transparent provenance**: Every balance indicates whether it is *Calculated* from opening balance + ledger, *Manually Entered*, or *Reconciled*.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **First Launch & Onboarding Empty State**
   - Opens to the **Home** dashboard in a clean empty state explaining local-first privacy.
   - Offers two clear immediate actions: **"Load Realistic INR Demo Data"** (populates sample Indian banks, UPI transactions, credit cards, an EMI loan, salary record, budgets, and goals—and can be cleared anytime in Settings) or **"Add First Account"** to start fresh.
2. **Daily Expense / Income / Transfer Entry**
   - Tap the quick-add FAB (`+`) on Home or Activity to open the unified Transaction Entry sheet supporting *Expense*, *Income*, *Transfer*, *Refund*, *Reversal*, and *Adjustment* with INR keypad formatting, account/card selector, category chips, payment method (UPI, Card, NetBanking, Cash), optional receipt photo attachment (via zero-permission Android Photo Picker), and linked original transaction picker for refunds.
3. **Play-Safe Automated Detection & Review Queue**
   - Users optionally enable **Notification Access** in Settings and toggle supported Indian payment/bank apps (e.g., GPay, PhonePe, Paytm, HDFC, ICICI, SBI, Axis, Kotak).
   - Incoming payment notifications, imported CSV/bank statements (via Storage Access Framework), or pasted bank SMS alerts run through the local parser + duplicate detector, receive a confidence score (**High 90–100%**, **Medium 70–89%**, **Low <70%**), and land in the **Pending Review Queue** (unless the user explicitly opts into auto-posting high-confidence detections).
4. **Planning & Debt Control**
   - Dedicated **Planning** hub lets users inspect credit card utilization gauges (Statement Balance vs. Current Outstanding vs. Unbilled), record card payments, view full EMI amortization schedules and early-repayment savings, track salary CTC vs. in-hand appraisals, manage multi-threshold budgets (50%/75%/90%/100%), track savings goals, confirm recurring bills, and browse the Financial Calendar.
5. **Insights, Financial Health & Optional AI**
   - **Insights** visualizes monthly income vs. expense, daily burn rate, category breakdowns, payment method splits, net worth trajectory, 6-month cash-flow forecast, and an explainable/configurable **Financial Health Score** (savings rate, debt-to-income, emergency fund months, credit utilization, budget adherence, payment discipline).
   - If the user configures a **BYOK AI Provider** (Google Gemini or OpenAI-compatible key encrypted via Android Keystore) and grants explicit data-scope consent, an optional Insights Assistant answers natural-language questions (e.g., *"How much did I spend on food?"*, *"Can I afford a ₹10,000 purchase?"*) using summarized aggregates only—never raw SMS or notification payloads.

### Visual Identity & Theme

- **Aesthetic Direction**: **Bright Modern Material 3** — crisp, airy fintech surfaces with high legibility, confident numeric hierarchy, and purposeful color-coding (emerald for inflows/savings, coral-crimson for outflows/high utilization, indigo/teal accents for planning).
- **Color Palette & Mood**:
  - Supports **Android 12+ Dynamic Color** (`dynamicLightColorScheme` / `dynamicDarkColorScheme`) by default, plus **System / Light / Dark** mode switching and curated static accent palettes (Electric Teal, Indigo Mint, Warm Terracotta) when Dynamic Color is toggled off.
  - Surface hierarchy uses M3 `surface`, `surfaceContainerLow`, and `surfaceContainerHigh` with subtle tonal elevation—avoiding noisy gradients or cluttered cards.
- **Typography & Hierarchy**:
  - Local bundled Google Fonts via `font-util`: **Plus Jakarta Sans** for clean geometric UI headings/body, **Outfit** for bold hero balance figures, and **JetBrains Mono** for tabular INR amounts, last-4 card digits, and EMI schedules so numbers align cleanly across rows.
- **Component Styling & Layout**:
  - **5 Primary Destinations** (`Home`, `Activity`, `Insights`, `Planning`, `Settings`) rendered in a Material 3 `NavigationBar` on compact phones and a `NavigationRail` on medium/expanded tablets/foldables, with `enableEdgeToEdge()` and proper `WindowInsets` handling.
  - **Privacy Eye Toggle**: Persistent visibility toggle on the dashboard and overview headers that masks all monetary figures (`₹ •••••`) instantaneously.
  - **Motion & States**: Spring-based transitions for expandable cards and balance masking, purposeful empty states with tips, explicit confirmation dialogs for destructive edits/deletions, and minimum `48.dp` interactive touch targets.

---

## 3. Key Product Decisions & Trade-Offs

- **Play-Safe Auto-Detection Without `READ_SMS`**
  - *Chosen Approach*: Combine `NotificationListenerService` (strictly package-filtered), Storage Access Framework CSV/statement import, and an in-app **Paste Bank SMS / Alert** parser workbench.
  - *Why*: Complies strictly with Google Play's restricted SMS permission policies while still giving users fast automated capture and bank-format parsing rules.
  - *Alternatives Considered*: Requesting `READ_SMS` runtime permission, which triggers Play policy rejection for non-default SMS handlers.
- **Integer Minor Units (`Long` Paise) Everywhere**
  - *Chosen Approach*: Store and compute every monetary value as `Long` paise (`₹100.50` = `10050L`) with explicit formatting/parsing utilities.
  - *Why*: Eliminates IEEE-754 floating-point drift across loan amortizations, tax/PF calculations, and multi-year net worth sums.
- **Local-First Room Database + Sync Outbox + Encrypted SAF Backup**
  - *Chosen Approach*: Room as the single source of truth with UUID primary keys, `revision`, `updatedAt`, soft-delete tombstones, and a local `SyncOutboxEntity`, paired with AES-GCM passphrase-encrypted backup/restore and CSV/JSON export via SAF.
  - *Why*: Guarantees full offline functionality, zero mandatory cloud accounts, and conflict-safe future sync readiness.
- **BYOK AI Provider Abstraction Encrypted in Android Keystore**
  - *Chosen Approach*: Disabled by default; supports user-supplied Google Gemini or OpenAI-compatible API keys encrypted via Android Keystore (`AES/GCM/NoPadding`), sending only user-approved aggregate financial summaries over Retrofit/OkHttp.
  - *Why*: Honors strict privacy boundaries (no raw notifications/SMS transmitted, no hardcoded keys, no AI dependency for core math).
- **Custom Jetpack Compose Canvas Charts**
  - *Chosen Approach*: Build crisp, responsive Compose `Canvas` bar, line, donut, and gauge charts tailored to `MaterialTheme.colorScheme` and `Size`-aware `DrawScope`.
  - *Why*: Avoids dependency bloat or Compose BOM mismatches while matching Bright Modern Material 3 styling seamlessly.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌───────────────────────────────────────────────────────────────────────────┐
│                         UI LAYER (Jetpack Compose M3)                     │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌───────────┐  ┌────────────┐  │
│  │   Home   │  │ Activity │  │ Insights │  │ Planning  │  │  Settings  │  │
│  └────┬─────┘  └────┬─────┘  └────┬─────┘  └─────┬─────┘  └─────┬──────┘  │
│       └─────────────┴─────────────┴──────────────┴──────────────┘         │
│                          │  StateFlow / UI Events                         │
├──────────────────────────▼────────────────────────────────────────────────┤
│                       DOMAIN & ENGINE LAYER                               │
│  • AccountingEngine (balances, transfers, CC liabilities, refunds)        │
│  • LoanEmiCalculator (amortization, principal/interest, prepayment)       │
│  • SalaryCalculator (CTC, fixed/variable, PF/deductions, projections)     │
│  • Analytics & HealthScoreEngine (net worth, cashflow forecast, 6 metrics)│
│  • DetectionPipeline (bank/UPI regex rules, duplicate check, confidence)  │
│  • ByokAiOrchestrator (consent gate, summary builder, Gemini/OpenAI HTTP) │
├──────────────────────────┬────────────────────────────────────────────────┤
│                        DATA & PLATFORM LAYER                              │
│  ┌───────────────────┐ ┌────────────────────┐ ┌────────────────────────┐  │
│  │   Room Database   │ │ DataStore +        │ │ Android Platform       │  │
│  │ • Accounts        │ │ Android Keystore   │ │ • NotificationListener │  │
│  │ • Transactions    │ │ • Theme / Privacy  │ │ • SAF CSV/JSON/Backup  │  │
│  │ • Categories      │ │ • App Lock PIN     │ │ • Photo Picker         │  │
│  │ • CreditCards     │ │ • Encrypted AI Key │ │ • WorkManager Alerts   │  │
│  │ • Loans / EMIs    │ └────────────────────┘ │ • NotificationManager  │  │
│  │ • SalaryRecords   │                        └────────────────────────┘  │
│  │ • Budgets & Goals │                                                    │
│  │ • RecurringBills  │                                                    │
│  │ • DetectionQueue  │                                                    │
│  │ • SyncOutbox      │                                                    │
│  └───────────────────┘                                                    │
└───────────────────────────────────────────────────────────────────────────┘
```

### Data Model & State

- **Accounts (`AccountEntity`)**: UUID, name, type (`SAVINGS`, `CURRENT`, `CASH`, `DIGITAL_WALLET`, `OTHER_ASSET`), institution, opening balance (paise), reconciliation offset (paise), balance provenance (`CALCULATED`, `MANUAL`, `RECONCILED`), archived flag, revision/timestamps, tombstone.
- **Transactions (`TransactionEntity`)**: UUID, amount (paise), type (`INCOME`, `EXPENSE`, `TRANSFER`, `REFUND`, `REVERSAL`, `ADJUSTMENT`), timestamp, source/destination account IDs, credit card ID (optional), category ID, merchant, description, payment method (`UPI`, `CARD`, `NET_BANKING`, `CASH`, `AUTO_DEBIT`, `OTHER`), source (`MANUAL`, `NOTIFICATION`, `CSV_IMPORT`, `SMS_PASTE`), status (`CONFIRMED`, `PENDING`, `REVERSED`), linked transaction ID, receipt URI, reviewed flag, notes.
- **Credit Cards (`CreditCardEntity`) & Statements**: Bank name, nickname, last 4 digits only, credit limit (paise), billing day, due day, statement balance, minimum due, current outstanding, unbilled total, plus card payment links.
- **Loans & EMIs (`LoanEntity`, `LoanInstallmentEntity`)**: Loan name, lender, type (`EDUCATION`, `PERSONAL`, `VEHICLE`, `HOME`, `CONSUMER_EMI`, `CREDIT_CARD_EMI`, `OTHER`), original principal, outstanding principal, interest rate (basis points), rate type (`FIXED`, `VARIABLE`), EMI amount, tenure months, remaining installments, next due date, verification status (`VERIFIED`, `ESTIMATED`).
- **Salary & Career (`SalaryRecordEntity`)**: Employer, designation, effective date, monthly gross, fixed pay, variable pay, annual CTC, actual in-hand, employee deductions, PF contribution, increment percentage.
- **Budgets (`BudgetEntity`), Goals (`SavingsGoalEntity`, `GoalContributionEntity`), Recurring (`RecurringPaymentEntity`)**: Period type, spending limits, rollover toggle, customizable alert thresholds (50/75/90/100%), goal targets/deadlines, recurring frequencies/confirmations.
- **Detection & Sync (`DetectionRecordEntity`, `SyncOutboxEntity`)**: Raw source metadata (never synced externally), parsed fields, confidence percentage, duplicate match candidate ID, review status (`PENDING`, `APPROVED`, `DISMISSED`), and outbox mutation log with revision conflict tracking.

### Interactive Component & State Mapping

- **Bottom Nav / Rail Shell (`OpenFinanceApp`)**: Manages `@Serializable` Navigation Compose destinations across the 5 primary hubs + sub-screens, global privacy masking state, and theme/dynamic-color preferences.
- **Dashboard (`HomeScreen`)**: Combines reactive `Flow` streams for selected month metrics, upcoming 14-day obligations (EMIs + CC bills + recurring bills), top budget progress bars, savings goal snapshot, alert banners, and one-tap Demo Data seeding/clearing.
- **Activity & Review Queue (`ActivityScreen`)**: Hosts live search, filter chips, sort toggle, transaction detail/edit sheets, Category CRUD manager, and the Pending Detection Review Queue (Approve, Edit & Approve, Link as Duplicate, Dismiss).
- **Insights & Optional AI (`InsightsScreen`)**: Tabs for *Overview*, *Categories*, *Net Worth & Forecast*, *Health Score*, and *Reports / AI Assistant* (strictly gated behind user opt-in consent and Keystore-stored BYOK key).
- **Planning (`PlanningScreen`)**: Segmented sub-views for *Budgets*, *Credit Cards*, *Loans & EMIs*, *Salary*, *Savings Goals*, *Recurring*, and *Financial Calendar*.
- **Settings (`SettingsScreen`)**: Houses *Accounts*, *Detection Sources & Parser Test Bench*, *Notifications & Reminders*, *BYOK AI Config*, *AES-GCM Backup / JSON & CSV Export / Sync Outbox*, *Theme & Dynamic Color*, *Privacy & PIN App Lock*, and *About*.

### Key Sequences & Integrations

- **Automated Detection Flow**: `NotificationListenerService` (filtered by user-enabled financial package allowlist) or SAF CSV/Paste Parser → `TransactionParserEngine` (extracts INR amount in paise, debit/credit direction, merchant, last-4 account/card digits, available balance) → `DuplicateDetector` (checks amount + direction + ±15 min window + merchant/account) → `DetectionRepository` (auto-posts if ≥90% and auto-approve enabled, otherwise queues for review).
- **Scheduled Reminders**: `WorkManager` periodic daily check scans upcoming EMI due dates, credit card payment due dates, recurring bills, and budget thresholds, dispatching categorized notifications via `NotificationManager` (respecting user notification preferences and Android 13+ `POST_NOTIFICATIONS` permission).
- **Encrypted Backup**: Derives an AES-256-GCM key from user passphrase (PBKDF2WithHmacSHA256 + random salt + IV) to serialize/restore all Room entities via SAF `.pwbackup` files, with explicit warning that lost passphrases cannot be recovered.
