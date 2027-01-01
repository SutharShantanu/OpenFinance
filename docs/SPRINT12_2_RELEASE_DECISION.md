# Sprint 12.2: Release decision report

2027-01-01. Branch `stitch_revamp`, starting from `d64cb6f`.

## Decision: BLOCKED

The app passes every check that can be run without an account, a production key or a second phone. Nothing found in this sprint speaks against the code of the candidate. What stops a release are four decisions and sign-ups that only the owner can make, listed under [Blockers](#blockers).

| Channel | Status | Because of |
|---|---|---|
| Direct APK with the present key | BLOCKED | Google tests, Google verification, developer verification |
| Direct APK with a new key | BLOCKED | The same, and approval of the production key |
| Google Play | BLOCKED | All of it, and the store entry |

Statuses: PASS was run and succeeded. FAIL was run and did not. BLOCKED can't be run yet. NOT TESTED was not run. Nothing is called PASS because it should work.

## Candidate

| | Direct APK | Google Play build |
|---|---|---|
| Version | `1.0.53-rc7`, code 2053, minified | The same, build type `play` |
| APK size, SHA-256 | 22,432,417 bytes, `91b59fed4ba2bf49fd8220d525a4eedc277d6c9adebffff08fdbbfc8b23edd3c` | 22,415,825 bytes, `27f0bfc4c5c84b955ff4f0b8e154d20b13a1c4074556e43941e472ca341f48ad` |
| App bundle | Builds, 26.7 MB | Builds, 26.7 MB |
| Code | `b535308` | `b535308` |

Tests: 366 of 366. All 365 earlier tests are kept unchanged; one is new, for the Tab key. Lint: 0 errors, 107 warnings, 14 hints.

Not published, not tagged, not merged. The builds are signed with the development key and can't be uploaded to Google Play as they are.

## Gates

### Direct APK

Emulator with Android 16 and sample data. RC7 unless stated. "Equal" means every field of a JSON export was compared.

| Gate | Status | Result |
|---|---|---|
| Update from the released v1.0.52 | PASS | 512 fields equal. PIN and decoy PIN set in v1.0.52 work |
| Lock without use, decoy session | PASS | Locked after 32 s. ₹1,92,284.73 in the real session, −₹57,715.27 in the decoy |
| Database encrypted | PASS | Random header. No payee or PIN readable in the database, settings or key file |
| Unreadable key | PASS | Explained, file unchanged, works again with the right key |
| Restore: replace, merge | PASS | 1,113 fields equal in both, same PDF by MD5 |
| App wiped, own backup restored | PASS | 1,124 fields equal |
| Wrong passphrase, six damaged or unknown files | PASS | All refused, records unchanged |
| Restore stopped by force | PASS | At the first write: all 71 old records. After the write: the complete new set. On RC6 also in the middle: 1,113 old fields equal |
| Storage full, folder access withdrawn | PASS | Nothing written, records unchanged; shown with a way to fix it |
| Crash log | PASS | None in the gates above |
| Bank SMS: consent, permission, live import | PASS on RC6 | A test message became an entry of ₹431. RC7 differs only in layout and keyboard handling |
| Update check, balance request by SMS | PASS on RC6 | Check answers; the request is offered. It was not sent |
| Download and install of an update inside the app | NOT TESTED | No newer release exists. The certificate check was run against real files on Android 7 to 16 |
| Fingerprint, missing file picker, screen off, rotation, weekly reminder | PASS on RC1 to RC3, NOT TESTED on RC7 | |

### Google Play build

| Gate | Status | Result |
|---|---|---|
| Permissions in the finished APK | PASS | No `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `READ_PHONE_STATE` or `REQUEST_INSTALL_PACKAGES`, and no SMS receiver. Every other line of the manifest equals the direct build |
| Code in the finished APK | PASS | `scripts/check-play-build.sh` finds no SMS inbox, SMS sending, installer or GitHub check. The same script reports all of them on the direct build, so it does detect them |
| Dependencies | PASS | The same libraries as the direct build, none added. Native libraries are aligned to 16 KB |
| Pages on the emulator | PASS | Home, Settings, permissions, About, accounts, cards, automatic sync, Activity, balance request and EPF offer no SMS or update function |
| Backup from the direct build | PASS | 71 records and 2 documents, 1,113 fields equal, also after a sync |
| Declaration for SMS reading | NOT APPLICABLE | The build doesn't read SMS |
| Reading payment-app notifications | NOT TESTED | Kept. It accepts payment and bank apps and WhatsApp only, never an SMS app. Google forbids getting SMS content another way, so expect a question in review |
| Delivery and update by Google Play | BLOCKED | Needs the store entry and a key |

Removed with the SMS permissions: scanning the inbox, live import, sending a balance request, and the EPFO balance from SMS. Kept: pasting a message by hand, statements from Gmail, files, WhatsApp balance replies, and the dialer for a missed call.

### Accessibility

| Check | Status | Coverage |
|---|---|---|
| TalkBack with speech | PASS for 86 pages and dialogs | 25 new: goals, a goal, contribution, edit, simulator and delete; recovery, backup passphrase, restore preview, conflicts; delete records, reset; connected apps and adding one; payslip, library, entry by hand, comparison; opportunities, income, tax and tax profile; insurance and adding a policy; appearance. On long pages the walk covers the first part |
| TalkBack, the rest | NOT TESTED | AI key dialog, editors for rules and categories, receipt view, credit score, details of Gmail statements |
| Keyboard only | PASS for 12 pages | New: Planning, Activity, Insights, Settings, goal, contribution, delete records and the transaction form, where an entry was filled in and saved without touch. Other pages NOT TESTED |
| 175% text | PASS for 15 more pages | The same new areas, after the fixes below. In narrow dialogs the two-part switches still shorten their labels ("Probabil…"); TalkBack reads them in full |
| Daily user of a screen reader | NOT TESTED | |

### Google integrations

| Check | Status |
|---|---|
| Consent, upload, download, restore, token renewal, withdrawn access, disconnect and reconnect | BLOCKED until the owner signs in with the test account |
| Scope inventory and classes | PASS, in [GOOGLE_OAUTH_VERIFICATION.md](GOOGLE_OAUTH_VERIFICATION.md). Two of the scopes are restricted |
| Google's verification of the app | BLOCKED, not submitted |

### Signing

| Check | Status |
|---|---|
| Rehearsal with throwaway keys, Android 7.0, 8.1, 9, 10, 12, 13, 16 | PASS |
| Android 17 | PASS for 18 of 19 steps, one NOT TESTED because the emulator restarted |
| v1.0.52 with sample data to the rotated build, Android 16 | PASS, 512 fields equal |
| Real production key | BLOCKED, not approved and not created |
| Backup of the existing key | Unknown. The owner does it |

Matrix, limits and the path for each kind of user: [SIGNING_ROTATION_REHEARSAL.md](SIGNING_ROTATION_REHEARSAL.md).

### Payslips

Storage is unchanged and accepted for v1.0. The app's storage page and [RELEASE_NOTES.md](RELEASE_NOTES.md) name both the PDFs and the list with amounts. Plan for the first update: [PAYSLIP_ENCRYPTION_MIGRATION.md](PAYSLIP_ENCRYPTION_MIGRATION.md).

### Devices

| Check | Status |
|---|---|
| Second physical phone | **NOT TESTED**, none available |
| Any physical phone with this candidate | **NOT TESTED**. The owner's phone was not touched |

## Found and fixed

| Finding | Since | Build |
|---|---|---|
| On Android 9 and 10 the in-app updater refuses every download | Before v1.0.52 | Both |
| Keyboard users could not leave a notes field: Tab was typed into it, and Save was out of reach | Before this sprint | Both |
| Screen reader: edit and delete buttons without the name of the policy, rule or score; salary and tax tiles read in the wrong order | Before this sprint | Both |
| Large text: amounts cut off on the income and tax pages, a crushed label, cut explanations in lists, and a hard-to-read button in Insurance | Before this sprint | Both |
| The sync removed two entries of the sample data | This sprint, never released | Play |
| A new signing key in the release workflow would have cut off all users | Before this sprint | Workflow now stops with an explanation |

## Found, not changed: a decision for the owner

**The direct app can delete an entry the user typed.** Each time bank messages are synced, it removes manual entries whose description is exactly "Recurring payment", or ends in "EMI #" and a number and were paid by auto debit. The rule cleans up after a very old version. An entry someone types with those words fits it too, and disappears from the ledger and the balance without a message. It exists in v1.0.52. The Play build doesn't run it. It was left alone in the direct build because its behaviour was not to change. Recommended: limit the rule to entries created before 27 November 2026, the day that old version ended.

## Blockers

| # | What | Who | For |
|---|---|---|---|
| 1 | Back up the existing key offline | Owner | Both |
| 2 | Sign in with the test account, then run the Google tests | Owner, then testing | Both |
| 3 | Submit Gmail and Drive for Google's verification, which needs an own domain with a home page and a privacy policy. Until then 100 people in total can connect | Owner | Both |
| 4 | **New:** register the package name and its keys for Android developer verification. It goes worldwide during 2027, and then an unregistered APK neither installs nor updates on normal phones | Owner | Both |
| 5 | Approve a production key | Owner | Play |
| 6 | Create the store entry, with the data safety form | Owner | Play |

Not blocking: the clean-up rule above, and the checks marked NOT TESTED.

## Before any release

Don't merge into `master` before the release is accepted: that publishes a release by itself. Don't add `RELEASE_KEYSTORE_BASE64` before the workflow signs with both keys.
