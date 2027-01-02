# Audit summary: original screens and the Stitch redesign

*Read-only audit, 2027-01-02. Original app: commit `faefebe` (v1.0.52, 2026-12-28). Current app: `9ecb450` on `stitch_revamp`.*

**Finishing the 204 Stitch screens did not cover the whole original app.** Of 115 original interfaces, 51 have no Stitch design and 29 are only partly drawn. 51 still have the older look, and 5 mix old and new.

**No original screen is gone.** One function is reduced on Home, described below.

## Counts

|  | Screens | Sheets | Dialogs | Pickers | Widgets | System | Total |
|---|---|---|---|---|---|---|---|
| MATCHED | 7 | 3 | 10 | 0 | 0 | 0 | 20 |
| PARTIAL | 17 | 11 | 1 | 0 | 0 | 0 | 29 |
| CONSOLIDATED | 1 | 0 | 3 | 2 | 0 | 0 | 6 |
| MISSING | 11 | 10 | 25 | 1 | 4 | 0 | 51 |
| NATIVE | 0 | 0 | 0 | 0 | 0 | 9 | 9 |
| DEFERRED | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| UNVERIFIED | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| **Total** | 36 | 24 | 39 | 3 | 4 | 9 | 115 |

| App status | Count |
|---|---|
| IMPLEMENTED AND VERIFIED | 38 |
| IMPLEMENTED, NOT VISUALLY VERIFIED | 12 |
| PARTIALLY IMPLEMENTED | 5 |
| LEGACY UI | 51 |
| NOT IMPLEMENTED | 0 |
| NOT APPLICABLE | 9 |
| UNVERIFIED | 0 |
| **Total** | 115 |

The earlier result of 197 of 204 verified Stitch screens stands. It answers a different question: whether each Stitch design was built, not whether each original screen was designed.

## Screens with no design

| ID | Screen | App status |
|---|---|---|
| ACT-04 | Learned payee rules | LEGACY UI |
| INS-04 | Tax planner | LEGACY UI |
| INS-05 | Career, CTC and EPFO | LEGACY UI |
| SET-06 | Insurance vault | LEGACY UI |
| SET-07 | Gmail statements | LEGACY UI |
| SET-09 | AI assistant settings | LEGACY UI |
| SET-10 | Connected apps | LEGACY UI |
| SET-11 | Local MCP server | LEGACY UI |
| SET-14 | Reminders | LEGACY UI |
| SET-15 | Automatic sync | LEGACY UI |
| SET-17 | About and version history | LEGACY UI |

The other 40 undesigned entries are sheets, dialogs, pickers and widgets. They are in the matrix.

## Important gaps

1. **AI, insurance, tax, connected apps and Gmail statements** have no design and keep the older look throughout.
2. **Settings looks mixed.** Its overview is new, but 11 of its 17 screens are still old.
3. **The review queue** is used daily, but the archive draws only the banner that leads to it.
4. **Home lost three figures** in the redesign: how much of the debt savings cover, net after debt, and the "Includes Splitup" note. The first two remain only in the balance widget. Money lent, loans and card debt moved to their own pages.
5. **One text is now wrong.** Connected apps still says Splitup balances are added to "Lent out" on Home, which Home no longer shows. They are still counted in net worth.
6. **Google Drive backup** still opens the old passphrase dialog, while offline backups use the new pages.
7. **Deleting an insurance policy, a payee rule or a credit score asks nothing.** This was already so in the original app.

Items 4 to 7 are findings only. Nothing was changed.

## Next steps

1. Decide whether the Home figures in item 4 should return.
2. Give `MISSING_STITCH_DESIGN_REQUIREMENTS.md` and the coverage matrix to ChatGPT to write the Stitch prompts. Work by package, in the order given.
3. Compare the new designs with the matrix before any of them is built.

These gaps are about appearance. By themselves they don't block a release; whether v1.0 waits for them is the owner's decision.

## Reports

- [Inventory](PRE_STITCH_APPLICATION_SCREEN_INVENTORY.md)
- [Coverage matrix](PRE_STITCH_TO_STITCH_COVERAGE_MATRIX.md)
- [Design requirements](MISSING_STITCH_DESIGN_REQUIREMENTS.md)
- [Evidence](PRE_STITCH_AUDIT_EVIDENCE.md)
