# OpenFinance — Google Stitch vs Android UI Audit Report

**Date:** 2026-12-30  
**Scope:** Visual fidelity, screen completeness, design-system compliance, accessibility, responsiveness, and states.  
**Reference:** `stitch_openfinance_android_redesign.zip` (`204` screen directories, `204` HTML, `203` PNGs, `openfinance_design_system.md`).  
**Complete 204-row mapping:** [STITCH_UI_AUDIT_204_MATRIX.md](STITCH_UI_AUDIT_204_MATRIX.md)

## 1. Executive Summary (All 204 Screens Accounted For)

| Bucket | Count | % | Meaning |
|---|---:|---:|---|
| **Core Match** (Live / Code / Expressive M3 / Polish Fixed) | **72** | 35.3% | Functionality and UI exist via M3 Expressive screens, tabs, or dialogs; 20 live-verified on A009P |
| **Partial / Consolidated** | **93** | 45.6% | Capabilities live inside tabs/sheets/dialogs rather than separate standalone routes, or have minor pending polish/dark-mode verification |
| **Missing (Standalone / Optional)** | **38** | 18.6% | Dedicated multi-step Onboarding wizard (24), educational `Understanding *` guides (8), cache/storage diagnostics (5), `financial_opportunities` (1) |
| **Unverified (No Stitch PNG)** | **1** | 0.5% | `backup_portability_states_openfinance` has HTML only in the Stitch archive |
| **Total** | **204** | **100%** | **0 unmapped screens** |

## 2. Design-System & Static Compliance Audit

| Check | Stitch Spec | Android Implementation | Status |
|---|---|---|---|
| Light palette (`#FAF9F5`, `#0F3D2E`, `#EAECE4`, `#C9E86B`) | Exact hex tokens | Exact match in `EmeraldLightColorScheme` (`Color.kt`) | **Pass** (overridden when Dynamic Color is on) |
| Dark palette (`#121413`, layered graphite, `#7CD4A7`) | Exact hex tokens | Exact match in `EmeraldDarkColorScheme` (`Color.kt`); `amoledBlack` forced `false` | **Pass** |
| **Default theme on Android 12+** | Quiet Luxury ivory/green | `UserPreferencesRepository.kt:84` defaults **`dynamicColorEnabled = true`** | **Gap (P1)** — wallpaper overrides brand palette on first run |
| Typography families | Albert Sans, Commissioner, Source Code Pro | All 3 bundled offline (SIL OFL TTFs) in `app/src/main/res/font/` and wired in `Type.kt` | **Pass** |
| Type scale sizes | `display-lg-mobile 32sp`, `headline-lg 24sp`, `title-lg 18sp` | M3 spec scale (`displayLarge 57sp`, `headlineLarge 32sp`, `titleLarge 22sp`, `numeralLarge 36sp`) | **Intentional M3 delta** |
| Minimum label size (`>= 12sp`) | `12px` floor | **0** `< 12.sp` font sizes across `app/src/main/java/com/example/ui/` | **Pass** |
| Tabular numerals (`tnum`) & INR lakh/crore | Required | Enabled on display/numeral styles & `MoneyFormatter` | **Pass** |
| Hardcoded colors outside `ui/theme/` | Forbidden | **0** `Color(0x...)` literals outside `ui/theme/` | **Pass** |
| Privacy masking (`hideBalances`) | Required | **0** screen-level hardcoded `masked = false` leaks (fixed `PfPanel` & `MonthlyPaySection` in Sprint 4) | **Pass** |
| `LazyColumn` stable `key =` | Performance | **0** `items(...)` calls missing `key` | **Pass** |
| `IconButton` content descriptions | Accessibility | **0** missing `contentDescription` | **Pass** |
| **Minimum touch target (`48dp`)** | Required everywhere | **3 hits in `AiChatSheet.kt` (`1080`, `1083`, `1202`) use `Modifier.size(26.dp)`** | **Fail (P1)** — fix in Sprint 6 |

## 3. Side-by-Side Visual Comparison (Actual Stitch PNGs vs A009P Screenshots)

Compared extracted PNGs (`home_openfinance.png`, `home_dark_openfinance.png`, `insights_openfinance.png`, `salary_overview_openfinance.png`) against live screenshots from `Nothing A009P`:

1. **Brand Restraint vs M3 Expressive:**
   - *Stitch* uses an ultra-flat editorial canvas (hairline `1px` dividers, compact top bar with eye + theme toggles, flat white bottom nav, zero floating FAB).
   - *Android* uses Material 3 Expressive tonal container cards, wavy progress bars, month-selector pill bar, and a **floating AI assistant FAB**. This is a cohesive, intentional M3 Expressive adaptation, not broken styling.
2. **Floating AI FAB Overlap (Confirmed Visually on A009P):**
   - `Planning → Calendar`: slightly overlaps the 4th scheduled event amount (`₹13,398`).
   - `Salary & Income → Annual`: slightly overlaps the 1st monthly breakdown row's trailing amount (`₹1,06,000`).
   - *Fix:* Add bottom padding / hide AI FAB on sub-screens where trailing monetary columns sit in the lower-right corner.
3. **Header & Navigation Fidelity:**
   - All 5 primary Stitch destinations match 1:1 (`Home`, `Activity`, `Insights`, `Planning`, `Settings`).
   - `Activity`, `Insights`, `Planning`, and `Salary & Income` use scrollable pill tabs to consolidate related Stitch sub-screens cleanly without route sprawl.
4. **Honesty & Data Fidelity:**
   - `Salary & Income → Reconcile` matched real demo numbers (`2026-09 Shortfall · Δ ₹6,500`) and `Annual` showed real sum `₹3,31,000` with no synthetic YoY percentage.
   - `EPF/EPS` kept Employee EPF, Employer EPF, and EPS visually separate with honest zero/empty states.

## 4. Prioritized Sprint 6 UI Quality Backlog

1. **P1 — Fix `26dp` touch targets** in [AiChatSheet.kt](../app/src/main/java/com/example/ui/screens/insights/AiChatSheet.kt) lines `1080`, `1083`, `1202` (`minimumInteractiveComponentSize()` / `48.dp`).
2. **P1 — Decide default `dynamicColorEnabled`:** Keep `true` for Material You users, or switch default to `false` so first-run launches display the exact Stitch warm-ivory / forest-green brand identity.
3. **P1 — Resolve floating AI FAB overlap** on `Planning → Calendar` and `Salary & Income → Annual` (bottom inset or context-aware hiding).
4. **P2 — Dark-mode live visual pass** once `Nothing A009P` is unlocked (`Home`, `Insights → Overview/Health`, `ReconciliationTab` multi-line text, `SalaryComponentsDialog`, and `PayslipReviewDialog` unlock flow).
5. **P2 — Optional standalone Onboarding Wizard** (only if desired for v1.0 Play Store first-run polish — currently 24 of the 38 missing Stitch screens are multi-step onboarding cards).
6. **P3 — Optional educational `Understanding *` sheets** (8 Stitch reference guides) and cache/storage diagnostics sub-screens (5).
