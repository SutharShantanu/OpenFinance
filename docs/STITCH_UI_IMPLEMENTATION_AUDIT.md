# OpenFinance — Google Stitch UI Implementation Audit

**Audit date:** 2026-12-30  
**Mode:** Read-only UI audit. No app source files, resources, database code, or screens were changed. Only this report and evidence files under `docs/` were added.  
**Complete matrix:** [STITCH_UI_IMPLEMENTATION_MATRIX_204.md](STITCH_UI_IMPLEMENTATION_MATRIX_204.md)  
**Emulator evidence:** [stitch_audit/EMULATOR_EVIDENCE.md](stitch_audit/EMULATOR_EVIDENCE.md)

---

## 1. Executive verdict

> **0 of 204 Stitch screens are implemented with visual parity in the installed Android app.**

The app is a working finance application, but the Stitch redesign has **not reached the screen layer**. Only the global theme tokens were ported; every reachable screen still uses the legacy Material 3 Expressive shell.

| Finding | Result |
|---|---:|
| Stitch screens with verified visual parity | **0 / 204** |
| Stitch screens with no visual parity (PNG present) | **203** |
| Stitch screens unverifiable (HTML only, no Stitch PNG) | **1** |
| Functional equivalent reachable in legacy UI (`Legacy UI`) | **65** (31.9%) |
| Partial functional coverage in legacy tabs/dialogs (`Partial`) | **81** (39.7%) |
| No corresponding UI found (`Missing`) | **57** (27.9%) |
| Unverifiable (`backup_portability_states_openfinance`) | **1** (0.5%) |

**The important distinction:** `Legacy UI` means the function is reachable somewhere in the current app. It does **not** mean the Stitch screen design is implemented. In this audit, **zero** rows pass visual parity.

### Why the new Stitch UI is not visible

1. **Only theme tokens were ported.** `Color.kt`, `Type.kt`, and `Theme.kt` carry Stitch palette/font choices, but the app still wraps everything in `MaterialExpressiveTheme` with Expressive shapes and components.
2. **The navigation shell is unchanged.** The app still has **five NavHost routes** (`Home`, `Activity`, `Insights`, `Planning`, `Settings`), `TopAppBar`s, `ShortNavigationBar`, floating action buttons, and the floating AI assistant button (`MainActivity.kt:433`, `MainActivity.kt:625`). Stitch defines 204 screens/flow states with flat editorial headers and flat bottom navigation.
3. **`HomeScreen.kt` and `OpenFinanceRoutes.kt` are unchanged from `master`.** The recent sprint work added business logic and dialogs inside existing legacy screens; it did not replace screen layouts.
4. **The Stitch state components were never adopted.** `StateComponents.kt` was added (+222 lines) but has **zero call sites** outside itself (`OpenFinanceLoadingState`, `OpenFinanceEmptyState`, `OpenFinanceErrorState`, `OpenFinanceOfflineState`, `OpenFinancePermissionDeniedState`).
5. **Onboarding is a 4-step `AlertDialog`, not Stitch's onboarding sequence.** `OnboardingIntroDialog.kt:46-136` contains four steps in an `AlertDialog`, opened from Settings → About → "Getting started guide" (captured in evidence).
6. **Missing screens were treated as "matches" in the earlier audit.** The prior audit's 72 "Core Match" rows counted legacy functionality or M3 Expressive adaptations as Stitch parity. That is corrected in this audit.

**Implication:** passing builds/tests says nothing about Stitch UI completion. This app currently demonstrates strong functional progress inside an old UI shell, not implementation of the Stitch designs.

---

## 2. What was audited

| Item | Audited value |
|---|---|
| Source branch | `stitch_revamp`, HEAD `6791c6a` (Sprint 0–3 commit) plus uncommitted Sprint 4–7 changes; two new UI files are untracked (`OnboardingIntroDialog.kt`, `SalaryIncomeSprint4Section.kt`) |
| Installed package | `com.aistudio.openfinance.k7m9xp` |
| Installed version | `1.0.53-rc` (versionCode `2053`), lastUpdateTime `2026-12-30 15:29:03` |
| APK inspected | `app/build/outputs/apk/release/app-release.apk` (built 15:17; 22,050,125 bytes; SHA-256 `271ff20b8fa99e868e4b61af7d7c2f40af53b31f2051403b3a3cd31a8ae1df3f`) |
| Device | `openfinance_qa` emulator, `sdk_gphone64_x86_64`, Android 16 (API 36), 1080×2400 @ 420 dpi |
| Stitch archive | `stitch_openfinance_android_redesign.zip` → 204 screen directories: 204 `code.html`, 203 `screen.png`, 1 design-system document |
| Live captures | 42 real emulator screenshots in [`docs/stitch_audit/screenshots/`](stitch_audit/screenshots/) — not Compose previews |
| Evidence boards | 7 comparison/contact sheets in [`docs/stitch_audit/comparisons/`](stitch_audit/comparisons/) |

### Method

- Drove the installed app on the emulator using `agent-device` and captured PNGs of top-level routes, tabs, sub-tabs, scroll states, the transaction editor, the onboarding dialog, and all 13 Settings sections.
- Compared live screenshots against the corresponding Stitch PNGs side by side.
- Inspected Kotlin navigation, screen composables, dialogs, git diffs, and call sites to determine whether each Stitch screen was (a) reachable in legacy UI, (b) partially represented, (c) absent, or (d) unverifiable.
- Accounted for all 204 Stitch screen directories in the companion matrix.

### Limits

- Dark theme was not separately screenshot-captured; `home_dark_openfinance` is marked functional Legacy UI because dark mode is supported by theme preferences, not because dark visual parity was verified.
- The App Lock gate and recovery flow were verified from `AppLockOverlay.kt` and `MainActivity.kt`; the lock screen was not entered by setting a PIN during the audit.
- The fresh-install onboarding auto-trigger was verified from code; the 4-step dialog was opened from Settings → About → "Getting started guide" for a live capture.
- Stitch PNGs were systematically inspected through domain contact sheets and direct comparisons of the five core routes, ten sub-screens, and onboarding; every one of the 204 screen definitions is accounted for in the matrix.

---

## 3. Live evidence: Stitch vs installed app

### 3.1 The five primary destinations

![Five primary routes: Stitch left, emulator right](stitch_audit/comparisons/core_5_routes_stitch_vs_emulator.png)

| Route | Stitch reference | What the emulator actually shows |
|---|---|---|
| **Home** | Flat ivory editorial page: dot + `OpenFinance` wordmark, greeting, net-worth summary, cash-flow bars, commitments, recent activity, flat bottom nav, **no FAB** | Expressive `TopAppBar`, month selector, large dark-green "TOTAL AVAILABLE CASH" hero card with wavy progress, tonal cards, "Safe to spend" card, floating AI button and FAB. `HomeScreen.kt` unchanged from `master`. |
| **Activity** | Flat editorial "Activity" header, search, quiet filter chips, plain transaction rows, grouped by month | Large "Activity" title with three tonal icon buttons, dark-green/pill tabs (`Transactions`, `Review`, `Categories`, `IOUs`), expressive cards, **two overlapping FABs** (AI + `+`) covering transaction rows. Live screenshot shows the AI FAB obscuring the `Card bill` amount and `+` FAB covering the row below. |
| **Insights** | Editorial headline, net-worth summary, line chart, "Where it went", "Intelligence" rows | Month selector, six pill tabs (`Overview`, `Categories`, `Net Worth`, `Tax`, `Career`, `Health`), tonal hero cards, 6-month cash-flow wavy chart, inline Financial Intelligence card. |
| **Planning** | Flat budget list, thin progress bars, emergency-fund row, commitments/IOUs/cards rows, no floating FAB | Title, month selector, six pill tabs, green "SAFE TO SPEND THIS MONTH" hero card, envelope card, large empty-state card, **"New Budget" FAB covering the "Create Budget" button**, and AI FAB covering the empty-state text. |
| **Settings** | Flat editorial settings list with plain dividers, no AI FAB | Search field, dark-green "Sign in with Google" hero card, tonal list cards with flower-shaped icon seats, **AI FAB overlapping the "Connected apps (MCP)" row and chevron**. |

### 3.2 Functional sub-screens

![Sub-screens 1: Stitch left, emulator right](stitch_audit/comparisons/subscreens_1_stitch_vs_emulator.png)

![Sub-screens 2: Stitch left, emulator right](stitch_audit/comparisons/subscreens_2_stitch_vs_emulator.png)

- **Salary & Income:** six tabs exist (`Salary`, `Income`, `Payslips`, `Reconcile`, `EPF/EPS`, `Annual`), with real salary/income/EPF/reconciliation data visible. The layout is still legacy tabs + cards + full-width green buttons, not Stitch's flat editorial Salary & Income screens.
- **Planning tabs:** `Cards`, `Loans`, `Goals`, `Bills`, and `Calendar` all open and show data (card outstanding, loan EMI, goal progress, bill rows, calendar events). Their visual language remains Expressive cards, green hero blocks and FABs.
- **Transactions:** `Activity` shows 51 restored records and uncategorized items; Stitch's flat ledger layout, single bottom nav and clean hierarchy are absent.

### 3.3 Onboarding

![Stitch onboarding vs actual 4-step AlertDialog](stitch_audit/comparisons/onboarding_stitch_vs_emulator.png)

Stitch provides a multi-screen onboarding sequence (welcome, introduction, privacy, permissions, first account/transaction/budget/goal, completion): 25 rows in the `Onboarding` domain plus 2 `Onboarding / Permissions` rows. The app provides a **single 4-step `AlertDialog`** (`OnboardingIntroDialog.kt`) that mentions privacy, SMS input, App Lock, and starting balances. All 27 onboarding rows are `Missing` or `Partial`.

---

## 4. Root cause: why the Stitch redesign is not visible

### 4.1 Theme tokens were implemented, screens were not

| Layer | Current state | Evidence |
|---|---|---|
| Color palette | Stitch Quiet Luxury colors exist in `EmeraldLightColorScheme` / `EmeraldDarkColorScheme` | `ui/theme/Color.kt` |
| Typography | Albert Sans, Commissioner, and Source Code Pro are bundled and default | `ui/theme/Type.kt`; `res/font/` |
| Theme wrapper | Still `MaterialExpressiveTheme` with Expressive motion/shapes | `ui/theme/Theme.kt:204-208` |
| Screen layouts | Legacy `TopAppBar` + `ShortNavigationBar` + Expressive cards + FABs | `MainActivity.kt:433`, `MainActivity.kt:625`; `HomeScreen.kt` unchanged; screenshots |
| Stitch state components | Added but unused (0 references) | `ui/components/StateComponents.kt` |
| Onboarding | 4-step `AlertDialog` | `ui/OnboardingIntroDialog.kt:46-137` |
| Dynamic color default | `false` in current preferences (stale prior audit claim) | `data/preferences/UserPreferencesRepository.kt:85` |

### 4.2 Architecture: 5 routes vs 204 Stitch screens

`ui/navigation/OpenFinanceRoutes.kt` (unchanged from `master`) defines exactly five destinations:

```text
OpenFinanceRoute.Home
OpenFinanceRoute.Activity
OpenFinanceRoute.Insights
OpenFinanceRoute.Planning
OpenFinanceRoute.Settings
```

Everything else is a tab, dialog, sheet, or `remember` state inside one of those five routes. Examples:

- `ActivityScreen.kt:160` — `subTab` switches four tabs.
- `InsightsScreen.kt:271-310` — `when` switch over six tabs.
- `PlanningScreen.kt:252` — `when` switch over six tabs.
- `SettingsScreen.kt:220` — `activeSection by remember { mutableStateOf<SettingsSection?>(null) }`; all 13 sections live inside one route.

Consequences:

- Stitch's standalone layouts (account details, account history, import wizard steps, backup history/progress, reports preview, data tools, onboarding steps, education guides) have nowhere to render because no routes/screens were built for them.
- There is no deep-link/back-stack mapping for most Stitch screens; many are modal state within a tab.
- Implementing "one Stitch screen" often requires introducing a route or a screen-level component, not just adjusting padding/color.

### 4.3 Sprints 4–7 added functionality, not visual redesign

`git diff --stat master -- app/src/main/java/com/example/ui app/src/main/java/com/example/MainActivity.kt` shows 20 changed/added files, +1,777 / −244 lines. The changes are concentrated in logic, tabs, dialogs, and new salary/security sections:

- `SettingsScreen.kt` +386 lines (Salary & Income integration, backup dialogs, permissions)
- `SettingsViewModel.kt` +297 lines
- `StateComponents.kt` +222 lines (unused)
- `Sprint01Dialogs.kt` +199 lines
- `MainActivity.kt` +117 lines
- `InsightsScreen.kt` +89 lines
- `PlanningScreen.kt` +81 lines
- `ActivityScreen.kt` +57 lines

Meanwhile:

- **`HomeScreen.kt`** — unchanged from `master`
- **`OpenFinanceRoutes.kt`** — unchanged from `master`
- `HomeScreen.kt` still renders `TOTAL AVAILABLE CASH` (`HomeScreen.kt:817`) inside `ExpressiveShapes.CardLarge` with `ExpressiveWavyProgressBar` (`HomeScreen.kt:864`)
- `MainActivity.kt:433` still renders `ShortNavigationBar`; `MainActivity.kt:625` still renders `FloatingAiButton`
- `PlanningScreen.kt:202` still renders `SmallExtendedFloatingActionButton`

This is why the palette/fonts feel different from `master` but the product does **not** look like the Stitch designs: the visual identity changed at the token level while the information architecture and components stayed legacy.

### 4.4 Prior audit was describing functionality, not Stitch parity

The previous report's counts (`72 Core Match`, `93 Partial`, `38 Missing` + 1 unverified) used labels such as **"Core Match (Expressive)"**, **"Core Match (Code)"**, and **"Core Match (Live Export)"**. Those categories explicitly included legacy M3 Expressive screens and backend-only features. In this audit they are separated:

- **Stitch UI parity:** 0 implemented
- **Legacy UI reachable:** 65
- **Partial:** 81
- **Missing:** 57
- **Unverifiable:** 1

Specific corrections to the earlier documents (left untouched as historical artifacts):

| Earlier claim | Current finding | Evidence |
|---|---|---|
| 72 Core Match screens | **0 visual matches**; 65 screens have a reachable legacy equivalent, 81 partial, 57 missing, 1 unverified | `STITCH_UI_IMPLEMENTATION_MATRIX_204.md`; live screenshots |
| "All 5 primary Stitch destinations match 1:1" | Labels/routes exist, but none visually match Stitch | Core five-route comparison board |
| "Reset/clear confirmation exists" (`Settings / Reset` Partial) | No reset-application, wipe, or clear-cache UI found in current code; only individual record/account deletes, backup restore, and AI-key wipe | `SettingsScreen.kt` sections; `STITCH_UI_IMPLEMENTATION_MATRIX_204.md` rows 53, 63, 64, 71, 166, 191, 192 |
| "Dynamic Color default `true` (P1 gap)" | Current default is `false` (`UserPreferencesRepository.kt:85`) and `MainActivity.kt:224` passes the stored preference | `UserPreferencesRepository.kt:85`; `MainActivity.kt:224` |
| "AiChatSheet touch targets are 26dp (P1)" | Current code uses `Modifier.size(48.dp)` at lines 1080, 1083, 1202 | `screens/insights/AiChatSheet.kt:1080,1083,1202` |
| "Onboarding is implemented as a concise Stitch-aligned guide" | It is a 4-step `AlertDialog`, not the Stitch onboarding sequence; 27 onboarding rows (25 Onboarding + 2 Onboarding/Permissions) are 7 Partial and 20 Missing | `OnboardingIntroDialog.kt`; onboarding comparison board |

---

## 5. Gaps and technical issues

### 5.1 Missing implementation by area

Selected areas from the 204-row matrix:

| Area | Legacy UI | Partial | Missing | Unverifiable |
|---|---:|---:|---:|---:|
| Onboarding (25) + Onboarding / Permissions (2) | 0 | 7 | 20 | 0 |
| Import / Export (17) | 0 | 6 | 11 | 0 |
| Backup & Restore (23) | 8 | 8 | 6 | 1 |
| Education (8) | 0 | 1 | 7 | 0 |
| Settings / Data (5) + Settings / Reset (3) | 0 | 1 | 7 | 0 |
| Core five routes + Home dark | 6 | 0 | 0 | 0 |
| Salary / Income / Payslips / EPF / Reconcile / Annual (27) | 16 | 10 | 1 | 0 |

Largest concrete missing flows:

- **Onboarding sequence:** first account, first budget, first goal, currency/locale setup, import choice, setup progress/summary, privacy/offline/permission explanations, completion summary.
- **Import wizard:** file analysis, field mapping, validation, duplicate review, confirmation, progress, completion, document history/management. Current UI only launches a SAF picker and calls `importCsvText` directly.
- **Export flows:** preview, configuration/configurable options, progress, completion. Current UI has fixed CSV/JSON/backup actions only.
- **Backup management:** data selection, backup history, progress, storage details, backup verification screen, restore progress/completion, backup reminders, backup file manager.
- **Data & reset tools:** cache clear, storage usage/cleanup, diagnostics, personal data management screen, mass delete/reset.
- **Reports:** report preview screen (PDF export is generated and opened externally; no in-app preview).
- **Education guides:** all five `Understanding *` guides, terminology guide, getting-started checklist.

### 5.2 Visual and interaction defects confirmed on the emulator

1. **Content occlusion by FABs**
   - `planning.png`: "New Budget" FAB covers the "Create Budget" button; AI FAB covers empty-state helper text.
   - `activity.png`: AI FAB covers the `Card bill` amount; `+` FAB covers the row below.
   - `settings.png`: AI FAB covers part of the "Connected apps (MCP)" card/chevron.
   - These are not solved by the Sprint 6 note about Calendar/Annual only; the overlap is systematic across top-level screens.
2. **Two competing FABs** on Activity (`+` and AI) and Planning (`New Budget` and AI) compete for the same bottom-right space; the Stitch references inspected for these routes have **no floating action buttons**.
3. **Information hierarchy mismatch:** Stitch uses typographic hierarchy, hairline dividers and flat subdued cards; the app uses large colored hero containers, tonal cards, pill tabs and decorative icon seats.
4. **Navigation incompleteness:** only 5 routes; settings sub-section state uses `remember` (not saveable/deep-linkable), so screen-level state is not robust across process recreation. No account/card/budget/goal detail routes.
5. **Unused state framework:** `StateComponents.kt` is dead code today; screen-level loading/empty/offline/permission-denied states remain ad hoc legacy components.
6. **Onboarding mismatch:** a modal dialog cannot support Stitch's full-screen onboarding, permissions, and first-account/transaction setup steps.
7. **Dark mode unverified:** dark theme exists in preferences and color tokens, but no dark emulator capture was produced in this audit; parity is not claimed.

---

## 6. Prioritized remediation roadmap

**Guiding rule:** preserve the existing data layer, ViewModels, security, and working flows. Convert the UI in controlled phases; do not rewrite business logic or delete legacy functionality until the replacement screen passes regression and screenshot checks.

### P0 — Baseline and shared shell (do first)

| Step | Scope | Why / acceptance criteria |
|---|---|---|
| **0. Freeze baseline** | Commit/tag the current working tree and preserve the audited APK; add screenshot regression checklist for the 42 captured states | Current shipped UI lives partly in uncommitted changes; without a baseline, controlled redesign work cannot be compared or reverted safely. |
| **1. Build Stitch shell + primitives** | Replace the shared shell: journal-style header (wordmark/dot + theme/eye controls), flat bottom navigation, no content-overlapping FABs; create flat card/row/divider/tab/button primitives; adopt or delete `StateComponents`; move AI entry to a header icon/sheet trigger | Fixes the root cause for **all** screens. Acceptance: no FAB covers content on Home/Activity/Insights/Planning/Settings; bottom nav matches Stitch; existing top-level navigation and every existing action remain reachable. |

### P1 — Finish the five primary routes

| Phase | Targets (matrix rows) | Acceptance gate |
|---|---|---|
| **2A. Home + Home dark + first-run state** | 105, 104, 99 | Side-by-side Stitch parity; zero FAB overlap; real balances still masked; empty-state still works. |
| **2B. Activity + transaction flows** | 5, 196, 195, 158, 75, 184, 70, 194, 125, 146, 156, 157, 74, 197 | Layout and hierarchy match Stitch; add/edit/delete/filter/review/IOU flows preserved; FAB collision eliminated. |
| **2C. Insights** | 118, 50, 48, 49, 51, 52, 129, 128, 22, 23, 92, 91, 193, 124, 190 | Charts/cards/rows match Stitch; all six tabs and existing intelligence data remain; empty/loading states use one system. |
| **2D. Planning** | 149, 45, 43, 44, 57, 60, 59, 47, 46, 61, 121, 119, 120, 76, 163, 183, 102, 58, 162, 161, 89, 90 | Budgets/Cards/Loans/Goals/Bills/Calendar visual parity; remove overlapping FAB/button; keep every existing action. |
| **2E. Settings hub + Salary & Income** | 188, 95, 148, 131, 187, 180, 175, 177, 114, 15, 143, 142, 139, 141, 154, 155, 178, 80, 79, 17, 16 | Flat Settings rows and Salary & Income screens match Stitch; all 13 Settings sections + six salary tabs stay reachable; dark mode captured and passed. |

### P1 — Close high-value missing detail and recovery flows

| Phase | Targets | Acceptance gate |
|---|---|---|
| **3A. Detail/form routes** | Accounts 1–4, 7; Cards 8, 46, 47, 59; Budgets 42–44; Goals 57, 58, 102; Bills 12, 13, 161, 36; Loans 69, 76, 119, 120 | Account details/history, card detail/statements, budget details/edit, goal edit, recurring edit, and reminder editing exist as real screens/routes; no dead-end buttons. |
| **3B. Backup & restore completeness** | 25, 27–40, 56, 123, 167–172, 185 (plus row 33 HTML-only state design) | Whole-vault selection, history, progress, verification, restore completion, and backup management screens implemented with existing `.ofbak`/Drive security preserved. |
| **3C. Import/export wizard and reports** | 65–87, 106–112, 186, 126, 164, 165 | Staged import (analysis → mapping → validation/duplicate review → confirmation → progress → complete), export preview/completion, and in-app report preview; direct CSV import remains as fallback. |
| **3D. Data/reset safety** | 53, 63, 64, 71, 147, 166, 191, 192 | Cache/storage/diagnostics and delete/reset flows with explicit confirmation and re-auth where appropriate; currently absent, so do not claim coverage until built. |

### P2 — Onboarding and permissions

| Phase | Targets | Acceptance gate |
|---|---|---|
| **4. Onboarding sequence** | 14, 18, 62, 81, 94, 97, 98, 99, 100, 115, 116, 122, 132, 133, 134, 135, 136, 137, 151, 159, 173, 174, 189, 203, 204; permissions 88, 130 | Full-screen Stitch onboarding replaces the 4-step modal. Consolidate the 27 Stitch onboarding rows into the ~7 high-value steps actually needed (welcome/privacy → permissions → first account → first transaction → budget → goal → completion) unless every state is deliberately required; keep manual/offline path working. |

### P2/P3 — Polish and optional completeness

| Phase | Scope | Acceptance gate |
|---|---|---|
| **5. State/dark/accessibility completion** | 117 plus all legacy rows after conversion; dark variants | All empty/loading/offline/error/permission states use adopted components; light + dark emulator screenshots signed off; no overlap or clipped text. |
| **6. Education and secondary analytics** | 96, 101, 103, 198–202, 93, 113, 182 | Add `Understanding *` guides, checklist, terminology guide, financial opportunities, and dedicated analytics screens only after core flows are complete. |
| **7. Verification gate before release** | Re-run 204-row matrix | Each row may move to `Legacy UI`/`Partial`/`Missing` only with screenshot and code evidence; `Stitch UI parity` becomes `Yes` only when the live screen matches its Stitch reference and all actions work. |

### Suggested first implementation slice (why this order)

1. **Sprint A (P0):** shell + primitives + remove FAB collisions + adopt `StateComponents`.
2. **Sprint B (P1):** Home + Activity (highest traffic, worst confirmed overlaps).
3. **Sprint C (P1):** Planning + Insights (largest visible gaps and many sub-screens).
4. **Sprint D (P1):** Settings + Salary & Income (13 sections + 6 tabs; fixes Settings AI overlap).
5. **Sprint E (P1):** detail routes, then backup/import/report flows.
6. **Sprint F (P2):** onboarding, data/reset safety, education.

---

## 7. Evidence index

| Artifact | Location |
|---|---|
| Corrected 204-screen implementation matrix | [STITCH_UI_IMPLEMENTATION_MATRIX_204.md](STITCH_UI_IMPLEMENTATION_MATRIX_204.md) |
| 42 real emulator screenshots | [stitch_audit/screenshots/](stitch_audit/screenshots/) |
| Five-route side-by-side board | [stitch_audit/comparisons/core_5_routes_stitch_vs_emulator.png](stitch_audit/comparisons/core_5_routes_stitch_vs_emulator.png) |
| Sub-screen comparison boards | [subscreens_1](stitch_audit/comparisons/subscreens_1_stitch_vs_emulator.png), [subscreens_2](stitch_audit/comparisons/subscreens_2_stitch_vs_emulator.png) |
| Onboarding comparison board | [stitch_audit/comparisons/onboarding_stitch_vs_emulator.png](stitch_audit/comparisons/onboarding_stitch_vs_emulator.png) |
| Emulator screenshot contact sheets | [1](stitch_audit/comparisons/emulator_screens_1.png), [2](stitch_audit/comparisons/emulator_screens_2.png), [3](stitch_audit/comparisons/emulator_screens_3.png) |
| Device, build, capture manifest and per-screenshot mapping | [stitch_audit/EMULATOR_EVIDENCE.md](stitch_audit/EMULATOR_EVIDENCE.md) |

**Historical files left unchanged:** `docs/STITCH_UI_AUDIT_REPORT.md` and `docs/STITCH_UI_AUDIT_204_MATRIX.md`. Their status counts should not be used for release sign-off; use the matrix linked above.
