# Sprint 12.1: Release blocker closure

2027-01-01. Branch `stitch_revamp`, starting from `75991fe`. Distribution target: Google Play and direct APK.

## Release decision: BLOCKED

The build passes every critical check that can be run without an account or a new key. It does not qualify as a release candidate for acceptance yet, because of the signing identity, the Google integrations and, for Google Play, permissions that Play does not allow as they are. See [Remaining blockers](#remaining-blockers).

## Build

| | |
|---|---|
| Artifact | Minified `1.0.53-rc4`, version code 2053, built locally, not published |
| Size, SHA-256 | 22,432,413 bytes, `788efe4f6153db0bc5260c70953cf6aeeb73e0862cab0184ac8a128c85775d78` |
| App bundle | Builds (26.7 MB). Not uploaded anywhere |
| Tests | 365 of 365 |
| Change since RC3 | One row of text that says how payslip PDFs are stored |

Lint was last run on the Sprint 12 code: 0 errors, 106 warnings, 14 hints.

## A. Signing audit

Read only. No key was created, changed, copied or exported.

| | v1.0.52 | RC4 | Existing keystore |
|---|---|---|---|
| Certificate SHA-256 | `27089c67…dcbeaf9` | same | same |
| Name | `CN=Android Debug` | same | same |
| Key | RSA 2048, SHA256withRSA | same | same |
| Valid | | | 2026-10-15 to 2056-10-07 |

**Result:** the release key is a standard debug key, made by the Android tools, with their default protection. The key itself is random and not publicly known. The certificate and the name are exactly what the tools create, so it is not a custom key with an unlucky alias. This corrects the Sprint 12 report, which placed the file in the project folder; there is none.

| Question | Finding |
|---|---|
| In Git, now or earlier | No. Ignore rules cover it |
| Backup | No second copy found on the development machine. Since CI releases carry the same certificate, the CI secret very likely holds it, but a secret can't be read back. A backup elsewhere is known to the owner only |
| Length of validity | Enough; Play asks for a date after 22 October 2033 |
| Accepted by Google Play | No. Android's documentation says most stores, Play included, don't accept apps signed with a debug certificate |
| Existing users | Direct downloads: 104 in total over all releases, 3 of v1.0.52 |

### What each choice means

| Choice | Existing installs | Google Play |
|---|---|---|
| Keep the debug key | Update normally | Not possible |
| New key without a link to the old one | **Can never update.** They would have to back up, uninstall and install again | Possible |
| New key with proof of rotation (signing lineage) | Update normally. The old key signs for Android 7 to 12, the new one for Android 13 and later | Possible with the new key |

### Recommendation

1. The owner makes an encrypted offline backup of the existing keystore. This comes first and applies to every choice.
2. Create one dedicated production signing key and a separate upload key, both with strong passwords and backed up offline. **Needs approval.**
3. Direct APK: sign with the old and the new key and a lineage.
4. Google Play: give Play the same new production key when setting up Play App Signing, before the first open or production release. Let Play not generate its own key, or the two channels would never match.
5. Rehearse with throwaway keys before the real ones are used: v1.0.52 to a rotated build on Android 9, 12 and 13 or later. **Needs approval**, because it creates keys.
6. Register both certificates for Google sign-in.

The updater inside v1.0.52 compares the whole certificate history, so by its code it accepts a rotated build. That has to be proven in the rehearsal.

**Limit:** on Android 7 to 12 an installed direct APK keeps the old key, so Play can't update it. Those users stay with the direct download, or move by backup and restore.

### Two traps in the release workflow

- **A merge into `master` publishes a release by itself.** The debug build on `master` starts the release workflow. Don't merge before the release is accepted.
- **Adding the secret `RELEASE_KEYSTORE_BASE64` switches the key without a lineage.** Every existing install would lose its updates. The workflow has to sign with the lineage first.

## B. Payslip documents

Read only audit, with one wording change in the app.

| Area | Finding | Status |
|---|---|---|
| Place | App's private storage, in two folders: imported PDFs and PDFs from Google Drive | PASS |
| Permissions | Folder open to the app only, files readable by the app only; another user ID and the shell are refused | PASS |
| Phone storage | Encrypted by Android until the first unlock after a start | PASS |
| Cache and temporary copies | None found; pages are drawn in memory | PASS |
| Logs | No file names or contents. The one exception was removed in Sprint 12 | PASS |
| Sharing | Only "Save a copy" to a place the user picks. The app's file sharing does not include these folders | PASS |
| Android backup and device transfer | Turned off for all app data | PASS |
| `.ofbak` backup | PDFs are encrypted inside; an altered file is refused | PASS |
| Restore on another device | Identical file | PASS |
| Deletion | Deleting a payslip deletes its PDF | PASS, by source |
| Drive payslip list | A small file beside the Drive PDFs holds net, gross and PF amounts per month **without encryption of its own** | Accepted risk, see below |
| Disclosure | The storage page did not say that PDFs are not encrypted separately. It does now | Fixed |

**Who could read them:** someone with root access or a forensic copy of an unlocked phone. Other apps, a lost locked phone, a cloud backup and an exported `.ofbak` don't expose them. The database key sits in the same place, protected by the Keystore, so against an attacker who runs code as the app, file encryption adds little.

**Encrypting them** would close the gap for copies of the storage. The app already does this for receipts, with AES-GCM and a Keystore key, and backups already decrypt and encrypt again for the new phone, so `.ofbak` would not change. The cost is a migration of existing files that must survive an interruption, a decrypted view for the PDF page, and the risk that a lost key also loses the PDFs.

**Recommendation:** keep the present storage for v1.0 with the disclosure. Encrypt the PDFs and the Drive list together in the first update after it, reusing the receipt code. The owner has to accept this risk.

## C. Google integrations: BLOCKED

Both the Gmail and the Drive page need a signed-in account. With this build "Connect Gmail" opens Google's own sign-in page, and cancelling returns to the app. Nothing beyond that was tested.

### Procedure

The owner signs in on the isolated emulator with a test account, in Android's own window. No password or code is given to anyone.

| Step | Pass when |
|---|---|
| 1. Put two payslip PDFs in a Drive folder named "Salary Slips"; send a card statement PDF to the test mailbox | Prepared |
| 2. Salary → Payslips → Find in Google Drive | Both found, read and shown offline |
| 3. Settings → Security & Backups → Google Drive backup → Back up now | Time of backup shown |
| 4. Wipe the app, restore from Drive | Every field equal. PDFs are not part of this backup |
| 5. Gmail Statements → Connect | Statement found, amount and due date right |
| 6. Airplane mode during each of them, then again online | Clear message, nothing lost, works on the next try |
| 7. Remove the app's access in the Google account | The app asks to connect again and keeps its records |
| 8. Disconnect in the app, connect again | Stored statements gone, then read again |
| 9. Wait more than an hour, run the daily tasks | Works without a new sign-in |

Uploading payslips is NOT APPLICABLE: the app only reads Drive. Only its own encrypted backup is uploaded.

### Found while preparing this

The app asks for `gmail.readonly` and `drive.readonly`. Google lists both as **restricted** permissions. For a public app this means:

- Google has to verify the app first, which it says can take several weeks. Until then users see a warning, and at most 100 accounts can ever connect.
- A yearly security assessment is required if the data reaches a server. Google's pages disagree on whether an app that keeps it on the phone is free of it. The AI assistant can send figures to a provider the user chooses, which has to be declared.
- Payslips could do without the restricted permission if the user picked the files one by one. That would change a feature and needs approval.

## D. Backup on a second device

A new emulator with its own storage and Keystore, RC4. Comparisons read every field of a JSON export, not only counts.

| Check | Status | Result |
|---|---|---|
| Backup from the first device, Replace on a device already in use | PASS | 71 records, 1,113 fields equal, 2 documents, same PDF (MD5) |
| Export and read-back | PASS | 72 of 72 records |
| Merge | PASS | The extra record stays, nothing else changes |
| Undo | PASS | 1,124 fields as before |
| App wiped, own backup restored | PASS | 1,124 fields equal |
| Wrong passphrase | PASS | Refused |
| Empty, truncated, altered in the middle, altered at the end, two unknown versions | PASS | All six refused |
| Second physical phone | NOT TESTED | None available |

## E. Accessibility

| Check | Status | Coverage |
|---|---|---|
| TalkBack with speech | PASS for 61 screens and dialogs, NOT TESTED for the rest | 14 in Sprint 11, 14 in Sprint 12, 33 now. All controls had a name and a sensible order. No new defect |
| Keyboard only | PASS for 4 pages, NOT TESTED for the rest | Lending form and checklist earlier; PIN page and backup passphrase now: fields and buttons are reached, digits can be typed |
| 175% text | PASS for the pages looked at | 8 more now: Home, Activity, transaction form, calendar, Settings, salary, payslips, PF. Nothing cut off |
| Tablet 2560×1600 | PASS for the pages looked at | 6 more now: Home, Activity, Planning, calendar, spending, Settings with salary beside it |
| Daily user of a screen reader | NOT TESTED | |

New with TalkBack, on RC3: review queue, categories, transaction, transaction form, card, loan, loan form, bills, bill form, calendar, Insights, health, savings, debt, salary month, payslips, reconciliation, provident fund, salary setup, backup home, report, backup preferences, scheduled backups, personal data, import, security home, notification privacy, terminology, AI assistant, person, repayment form, delete dialog, Gmail statements.

Not walked: goal page, a single payslip, restore preview and conflicts, deletion and reset, connected apps, opportunities, career and tax pages, and smaller dialogs.

## F. RC4 on the emulator

Android 16, sample data.

| Gate | Status | Result |
|---|---|---|
| Update from the released v1.0.52 | PASS | 60 records, 512 fields, none changed; PIN and decoy PIN set in the old version work |
| Lock without use | PASS | Locked after 32 s |
| Decoy session | PASS | ₹1,92,284.73 real, −₹57,715.27 decoy, same process |
| Database encrypted | PASS | Random header; no payee or PIN in the database, settings or key file |
| Unreadable key | PASS | Explained, file unchanged, works again with the right key |
| Restore stopped by force | PASS | Twice inside the write: all 72 old records complete |
| Storage full | PASS | Backup and restore refused, records unchanged |
| Folder access withdrawn | PASS | Shown with a way to fix it |
| Start and navigation | PASS | No crash in the log |
| Fingerprint, missing file picker, typing in dialogs, screen off, rotation, weekly reminder | PASS on RC1 to RC3 | Not repeated on RC4, which differs in one text row |
| Google integrations | BLOCKED | See C |

## Remaining blockers

| # | Blocker | Who |
|---|---|---|
| 1 | Back up the existing key; decide on the production key and the rotation rehearsal | Owner |
| 2 | Real Google account tests | Owner signs in, then testing |
| 3 | Google verification of the app for Gmail and Drive, before more than 100 people connect | Owner |
| 4 | **Google Play only:** the in-app updater. Play apps must not update themselves another way, so the Play build has to go without it and without `REQUEST_INSTALL_PACKAGES` | Needs approval: a second build variant |
| 5 | **Google Play only:** SMS. Budget apps can apply to read SMS, with a form and a review. Sending SMS, used for balance requests, is not covered by that exception | Owner, and the same variant |
| 6 | Accept the payslip storage risk for v1.0 | Owner |

Not blocking, kept visible: second physical phone, and the screens listed as not tested.

A direct release needs 1, 2, 3 and 6. Google Play needs all.

## Sources

- [Sign your app](https://developer.android.com/studio/publish/app-signing), [apksigner](https://developer.android.com/tools/apksigner), [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756)
- [Restricted scope verification](https://developers.google.com/identity/protocols/oauth2/production-readiness/restricted-scope-verification), [Gmail scopes](https://developers.google.com/workspace/gmail/api/auth/scopes), [Drive scopes](https://developers.google.com/workspace/drive/api/guides/api-specific-auth), [verification FAQ](https://support.google.com/cloud/answer/9110914)
- [SMS permissions on Play](https://support.google.com/googleplay/android-developer/answer/10208820), [REQUEST_INSTALL_PACKAGES on Play](https://support.google.com/googleplay/android-developer/answer/12085295)
