# ADR-0001: Single-Module Package Boundaries & Constructor DI Strategy

- **Status:** Accepted
- **Date:** 2026-12-29

## Context

The Sprint 0 specification lists 27 logical module boundaries (`app`, `core:*`, `domain:*`, `feature:*`) and recommends Hilt, while also explicitly instructing:

> "Adapt the module structure to the actual repository. Avoid unnecessary modularization."  
> "Preserve existing working functionality."  
> "Verify library compatibility before adding dependencies."

The existing OpenFinance repository (v1.0.52) is a mature single `:app` Gradle module built on:
- Gradle 9.3.1
- AGP 9.1.1
- Kotlin 2.2.10
- KSP 2.3.5
- Manual constructor DI (`AppContainer` + `OpenFinanceViewModelFactory`)

with 45+ passing unit/Robolectric tests and clean ~7s incremental test runs.

## Decision

1. **Keep the single `:app` module** in Sprint 0 while enforcing explicit package boundaries matching the logical architecture (`core/security`, `core/util`, `data/local`, `data/preferences`, `data/repository`, `domain/engine`, `domain/sms`, `platform/*`, `ui/theme`, `ui/components`, `ui/navigation`, `ui/screens/*`).
2. **Retain `AppContainer` + `OpenFinanceViewModelFactory`** instead of introducing Hilt during Sprint 0.
3. **Avoid destabilizing AGP 9.1.1 builds** with unverified plugin migrations or large-scale file moves that would invalidate git history and schema paths.

## Consequences

### Positive
- Zero regression to existing features, Room schemas (`app/schemas/`), CI workflows, or tests.
- Fast Gradle configuration cache and build times.
- Pure-Kotlin domain engines (`LedgerValidator`, `AccountingEngine`, `SmsParserPipeline`, `OfbakArchiveManager`) remain decoupled and directly unit-testable.
- Incremental extraction into physical Gradle modules (`:core:security`, `:domain:ledger`, etc.) remains straightforward later because dependencies already point inward.

### Trade-offs
- Compile-time module boundary enforcement is reviewed by package convention rather than Gradle project visibility until modules are extracted.
- If a future sprint adds multi-team feature isolation or dynamic feature delivery, migrating to Gradle subprojects + Hilt/Metro can be revisited with verified AGP 9.x compatibility.
