# Sprint 12.4: Identity, recovery and release decision

2027-01-02. Branch `stitch_revamp`, starting from `4b41584`. Replaces [SPRINT12_3_FINAL_REPORT.md](SPRINT12_3_FINAL_REPORT.md) where they differ.

**Later:** RC13 replaces RC11 and RC12. The tables further down describe RC11.

## RC13

Code `bba80bb`. Adds to RC11 a correction for card limits in statements and three fixes from the [local Google tests](RC12_GOOGLE_LOCAL_TESTS.md), one of them serious: "Restore" could replace the backup in Drive. RC12 has that fault and is superseded.

| | Direct APK | Google Play build |
|---|---|---|
| Version | `1.0.53-rc13`, code 2053, minified | The same |
| Size | 22,448,801 bytes | 22,432,213 bytes |
| SHA-256 | `93cec93cb5431538a7accc4d2672bd0b325ab6928707eff436b3323f367db083` | `5767c8a0f2f18ac936c3270553295ab9b30a356e3c05edf77d8d0ab971bb8ef6` |
| App bundle | Builds | Builds |

| Gate | Status |
|---|---|
| Tests | PASS, 400 of 400 |
| Lint | PASS, 0 errors, 107 warnings, 14 hints |
| Restore stays a restore during Google's permission page | PASS, imitated Google |
| Failed payslip downloads, Gmail without SMS access: honest messages | PASS, imitated Google |
| Certificate | PASS, `27089c67…dcbeaf9`, as in v1.0.52 |
| Keystore file | PASS, size, rights and time unchanged |
| Play build without SMS access and updater | PASS |
| RC13 on the emulator | PASS, with gaps in the Google parts: [report](RC13_EMULATOR_REPORT.md) |
| RC13 on a physical phone | **NOT TESTED** |
| Live Gmail and Drive | DEFERRED |

## Decision: BLOCKED

Not by a known fault in the app. Open are the owner's key backup, both registrations, the Google tests and verification, and the production key.

PASS was run and succeeded. FAIL was run and did not. BLOCKED can't be run yet. NOT TESTED was not run. N/A doesn't apply.

## Identity

| | Source | RC and Play build | Released v1.0.52 |
|---|---|---|---|
| Application ID | `com.aistudio.openfinance.k7m9xp` | The same | The same |
| Certificate SHA-256 | | `27089c67…dcbeaf9` | The same |

The owner has confirmed the ID as final. `scripts/ownership-proof.sh` builds the APK for Google's proof of ownership. It was tried with a made-up text: right package name, present certificate, text in place, and nothing left behind in the project. The real text comes from the owner's console.

## Signing for Android 17

Play's default for new apps is a pair of a classical and a post-quantum key, made by Google. Rehearsed with throwaway keys on Android 16 and 17, [results](SIGNING_ROTATION_REHEARSAL.md#quantum-ready-hybrid-signing-on-android-17):

- **With Google's keys** nobody with the direct app can ever change to Play in place, on any version.
- **With our key**, alone or with a hybrid pair below it, the rotated direct app changes to Play in place on Android 13 to 17.
- **The way back** from a hybrid Play build to the direct app is closed on Android 17, unless Play grants a rollback right.

So the approved strategy holds, with one condition: change Play's default before the first open test. [Plan](SIGNING_AND_MIGRATION_PLAN.md).

**Not known:** whether Play adds a hybrid pair to a key we provide. Google's pages don't say. It has to be read in the console, and both answers are covered.

## Recovery of deleted entries

### What the database can prove

Deleted entries are still stored, with the time of deletion. There is an action log, but it is off unless a hidden switch is on, so it rarely helps.

| Evidence | Says |
|---|---|
| The entry fits the faulty rule exactly: typed by hand, and described as "Recurring payment", or paid by auto debit and ending in "EMI #" and a number | It can be a case |
| Its time of deletion is, to the millisecond, the time a live bank entry was last changed by the sync | **Proof.** The faulty run stamped both |
| A card plan was created or changed at that same millisecond | **Proof** for a typed loan |
| Two deleted entries share one time | Nothing. Deleting several at once does that too |
| Deleted after this version was first opened | Not a case. The user did it |
| Logged by the user's own action | Not a case |

**The proof will be rare.** It exists only when the same run also corrected an older bank entry, and is lost when that entry is changed later. In the reproduction with v1.0.52 there was none. Most findings are therefore shown as "Not certain". That is the honest limit of the data.

### What was built

- Home shows "Check for missing entries" once, only if there are any. The list stays under Backup & data → Storage & personal data.
- Two groups, "Deleted by the fault" and "Not certain", each with amount, date, account, description, receipt and time of removal. Nothing is ticked beforehand.
- An entry that looks like one in the ledger, and a loan that a statement's plan covers, carry a warning that restoring counts both.
- Restoring brings back the same record with its identifier, splits, receipt, tags and links. Nothing else is written or replaced.
- The faulty version had moved the balance, so it moves back. A balance from a bank message, or one the user set after the deletion, is right already and stays.
- Before restoring, a question names the entries and says if one may count twice or may have been deleted by the user.
- The last restore can be undone. An entry changed since then stays.

### Evidence

Nine tests: the question on screen with cancel, restore and undo, what counts as proof, what must not be listed, splits and receipt kept, balances in each case, an entry changed after the restore, loans. On the emulator with the **released v1.0.52**: two typed entries described as "Recurring payment", one deleted by hand, the other left to its sync, which deleted it. After the update both were listed as not certain; the chosen one came back, its bank-confirmed balance stayed right, and undo removed it again.

## Candidate

| | Direct APK | Google Play build |
|---|---|---|
| Version | `1.0.53-rc11`, code 2053, minified | The same |
| Size, SHA-256 | 22,448,801 bytes, `6c4dc818ef37b876eabc117344d12911012c390a2fc8db9c5843a1dda4ad4bbc` | 22,415,829 bytes, `36742e7c2114532cc9277610323ead0cd2e35185940c4d049d1de5af69146f95` |
| App bundle | Builds | Builds |
| Code | `997a8f2` | `997a8f2` |

RC11 differs from RC10 in one thing: a question before removed entries are restored, which the owner asked for. "PASS on RC10" below means the code concerned is the same.

Development key, not published.

## Gates

| Gate | Status | Result on RC11 |
|---|---|---|
| Tests | PASS | 381 of 381. The 372 from before this sprint are unchanged |
| Lint | PASS | 0 errors, 107 warnings, 14 hints |
| Update from v1.0.52, with database migration | PASS | 512 fields equal, PIN and decoy PIN work |
| Lock without use, decoy session | PASS | |
| Encryption, unreadable key | PASS on RC10 | File unchanged, opens again with the right key |
| Restore: replace | PASS | 71 records, same PDF. Merge: PASS on RC10, 1,113 fields equal |
| Wrong passphrase | PASS | Refused. Six damaged files: PASS on RC10 |
| Restore stopped by force, storage full | PASS on RC10 | All 72 old records, 1,113 fields equal |
| Recovery: find, ask, cancel, restore, undo | PASS | With data from the released v1.0.52. App killed right after the restore: PASS on RC10 |
| Bank SMS live import | PASS on RC10 | |
| Play build: permissions and code | PASS | Backup of the direct app restored: PASS on RC10, 1,113 fields equal |
| Direct app to Play build with a different key | PASS on RC8 | Backup and signing code unchanged since |
| Possible duplicates in Review | PASS on RC8 | Code unchanged since |
| Wipe and own backup; withdrawn folder | PASS on RC7 | Code unchanged since |
| Updater page, balance request by SMS | PASS on RC6 | Code unchanged since |
| Fingerprint, missing file picker, screen off, rotation, weekly reminder | PASS on RC1 to RC3, NOT TESTED since | |
| Signing rehearsal, classical | PASS | Android 7 to 17 |
| Signing rehearsal, hybrid | PASS | Android 16 and 17; one Android 17 step not completed. 13 to 15 NOT TESTED |
| Production key | BLOCKED | Not approved, not created |
| Developer verification, Play app | BLOCKED | Owner's accounts |
| Gmail and Drive with a real account | BLOCKED | Owner's sign-in |
| Google's verification for Gmail and Drive | BLOCKED | |
| Update offered by the Play Store itself | NOT TESTED | Needs the Play app |
| Upload of payslips to Drive | N/A | The app only reads them |
| Second physical phone | **NOT TESTED** | None available |

## Accessibility

| Journey | TalkBack | Keyboard alone | 175% text |
|---|---|---|---|
| First start | PASS | PASS | PASS |
| Set a PIN, unlock | PASS | PASS | PASS |
| Record an entry | PASS | PASS | PASS |
| Make a backup | PASS | PASS | PASS |
| Restore | PASS | PASS, except choosing the file in Android's own picker | PASS for the first pages |
| Recover removed entries | PASS | PASS up to the entries | PASS |
| Delete records, reset | PASS | PASS for the page with the choices | PASS |
| Permissions, SMS consent | PASS | NOT TESTED | PASS for the page, NOT TESTED for the dialog |
| Possible duplicates | NOT TESTED | NOT TESTED | NOT TESTED |

93 pages and dialogs have been walked with TalkBack, the long ones only in their first part. Not walked: editors for rules and categories, receipt view, credit score, possible duplicates. No daily user of a screen reader has tried the app. **This is not full coverage.**

## Blockers

| # | What | Who |
|---|---|---|
| 1 | Back up the present signing key offline and test the copy | Owner |
| 2 | Play Console account, identity, then register the package name with the present certificate. Needs the text from the console for the proof APK | Owner, then agent, then owner |
| 3 | Sign in with the Google test account, then the real tests | Owner, then agent |
| 4 | Domain with home page and privacy policy, then Google's verification for Gmail and Drive | Owner |
| 5 | Approve the production key. After 1 and 2 | Owner |
| 6 | Create the Play app with **our** key instead of the default, then the closed test | Owner |

Don't merge into `master` before the release is accepted: that publishes a release by itself.
