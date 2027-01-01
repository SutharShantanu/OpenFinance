# Sprint 12.3: Final release closure

2027-01-01. Branch `stitch_revamp`, starting from `0f4b55c`. Replaces [SPRINT12_2_RELEASE_DECISION.md](SPRINT12_2_RELEASE_DECISION.md) where they differ.

## Decision: BLOCKED

The data-loss defect is fixed and the candidate has no known open fault. A release still needs the owner's sign-in for the Google tests, Google's verification of the app, developer verification, and decisions on signing.

PASS was run and succeeded. FAIL was run and did not. BLOCKED can't be run yet. NOT TESTED was not run. N/A doesn't apply.

## The data-loss defect

**What happened.** Each sync of bank messages deleted typed entries described as "Recurring payment", and auto-debit entries ending in "EMI #" and a number. Released in v1.0.52. **Looking for more of the same kind found a second one:** reading a card statement deleted a card EMI loan the user had typed, if its amount was within ₹100 of a plan on the statement.

**What happens now, in both builds**

| Case | Result |
|---|---|
| Anything the user typed, old or new, whatever its description | Never removed or changed by a sync |
| A bank debit that is the same payment (amount, direction, within 15 minutes, payee or account) | Skipped, as before |
| A bank debit with the amount of a typed recurring or auto-debit entry, within 3 days | Waits in Activity → Review as a possible duplicate. The user adds or skips it |
| Anything else | Posted, as before |
| A loan that the message scan itself created, untouched and without payments, when a statement brings the exact plan | Replaced by the plan. Recognised by its own identifier, not by its text |

**What this means for existing users.** Entries a build before 27 November 2026 invented can't be told from typed ones, so they stay too. If one is a real double, the user has to delete it. A loan copy made by the scan of an older version stays as well. Entries the defect deleted earlier are not brought back by this update. They are still in the database, marked as deleted, but look the same as entries the user deleted on purpose. A page that lists them for the user to choose from would be possible; that is a new feature and needs approval.

**Evidence.** Six new tests: legacy and new entries, repeated sync, duplicate messages, changed descriptions, partial matches, bills and loans. Five of them fail on the old code; the sixth guards behaviour that was right before. On the emulator with real messages: both sample EMI entries stayed, 1,113 old fields compared with only the bank balance changed as its message says, a message sent twice counted once, and a next-day debit went to review, was skipped, and did not return.

## Candidate

| | Direct APK | Google Play build |
|---|---|---|
| Version | `1.0.53-rc8`, code 2053, minified | The same |
| Size, SHA-256 | 22,432,417 bytes, `abb75e6cbd3113bb43978786e7dc8f1011fa94070ab707355010102d9320393d` | 22,415,829 bytes, `d384628a4f519a43afc9af25f39ad2629adbc19e6f1c932dd67d310aa8667f1c` |
| App bundle | Builds | Builds |
| Code | `40cd75a` | `40cd75a` |

Development key, not published.

## Gates

| Gate | Status | Result on RC8 |
|---|---|---|
| Tests | PASS | 372 of 372. The 366 earlier ones are unchanged |
| Lint | PASS | 0 errors, 107 warnings, 14 hints |
| Update from v1.0.52, with database migration | PASS | 512 fields equal, PIN and decoy PIN work |
| Lock without use, decoy session | PASS | |
| Encryption, unreadable key | PASS | File unchanged, opens again with the right key |
| Restore: replace, merge, undo copy | PASS | 1,113 fields equal |
| Wrong passphrase, six damaged files | PASS | All refused, records unchanged |
| Restore stopped by force, storage full | PASS | All 72 old records, 1,113 fields equal |
| Bank SMS: consent, live import, balance | PASS | |
| Play build: permissions, code, manifest | PASS | No SMS access, no installer |
| **Direct app to Play build with a different key** | PASS | Refused as an update. By backup: 1,113 fields equal, same PDF |
| Withdrawn folder access; wipe with own backup in the same channel | PASS on RC7 | Code unchanged since |
| Updater, balance request by SMS | PASS on RC6 | Code unchanged since |
| Fingerprint, missing file picker, screen off, rotation, weekly reminder | PASS on RC1 to RC3, NOT TESTED on RC8 | |
| Signing rehearsal, Android 7 to 17 | PASS | The missing Android 17 step passed twice. [Matrix](SIGNING_ROTATION_REHEARSAL.md) |
| Production signing key | BLOCKED | Not approved, not created |
| Signing and migration plan | Written, waits for a decision | [Plan](SIGNING_AND_MIGRATION_PLAN.md) |
| Developer verification | BLOCKED | Only the owner can register. [Checklist](DEVELOPER_VERIFICATION_CHECKLIST.md) |
| Play store entry | BLOCKED | Draft ready, no account used. [Draft](PLAY_STORE_DRAFT.md) |
| Update offered by the Play Store itself | NOT TESTED | Needs a store entry |
| Gmail and Drive with a real account | BLOCKED | Needs the owner's sign-in |
| Google's verification of the app | BLOCKED | [Requirements](GOOGLE_OAUTH_VERIFICATION.md) |
| Upload of payslips to Drive | N/A | The app only reads them |
| Second physical phone | **NOT TESTED** | None available |

## Accessibility of the critical journeys

| Journey | TalkBack | Keyboard alone | 175% text |
|---|---|---|---|
| First start and setup | PASS | NOT TESTED | PASS |
| Set a PIN, unlock | PASS | PASS | PASS |
| Record an entry | PASS | PASS | PASS |
| Make a backup | PASS for the first page, NOT TESTED for the steps | PASS | NOT TESTED |
| Restore: open, compare, conflicts | PASS | NOT TESTED; choosing the file happens in Android's picker | PASS for the first page, NOT TESTED for the rest |
| Delete records, reset | PASS | PASS for the page with the choices | PASS |
| Permissions, SMS consent | PASS for the page, NOT TESTED for the consent dialog | NOT TESTED | PASS |
| Possible duplicates | NOT TESTED | NOT TESTED | NOT TESTED |

"PASS" means walked and operable, not certified. In all, 87 pages and dialogs were walked with TalkBack; on long ones only the first part. Not walked: AI key dialog, rule and category editors, receipt view, credit score, Gmail details. No daily user of a screen reader has tried the app. **This is not full coverage.**

One small thing was seen and left: after "Continue" in PIN setup the keyboard focus starts at the top of the next page, so Tab is needed to reach the field.

## Disk space

Seven Android images downloaded on the same day for the rehearsal were deleted: `android-24`, `27`, `28`, `29`, `30`, `31` and `33`, each `default;x86_64`. No emulator used them. They held 25.1 GB of files; **12.0 GB came free**, because the disk compresses. The images for 34, 36 and 37, all emulators and the SDK are untouched.

## Blockers

| # | What | Who |
|---|---|---|
| 1 | Back up the present signing key and test the copy | Owner |
| 2 | Sign in with the Google test account, then the real tests | Owner, then testing |
| 3 | Developer verification: account, identity, package name, present certificate | Owner |
| 4 | Domain with home page and privacy policy, then Google's verification | Owner |
| 5 | Decide the signing plan; only then create a key | Owner |
| 6 | Create the Play app, closed test with 12 people for 14 days | Owner, for Play only |

Don't merge into `master` before the release is accepted: that publishes a release by itself.
