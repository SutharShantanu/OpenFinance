# Payslip encryption: migration plan for the first update after v1.0

Status: **planned, not built.** v1.0 keeps payslips as they are. The owner accepted that on 2027-01-01, on condition that the app and the release notes say so.

## What is stored without its own encryption in v1.0

| Data | Place in the app's private storage | Content |
|---|---|---|
| Imported payslips | `files/payslips_local/<id>.pdf` | The PDF as imported |
| Payslips from Google Drive | `files/salary_slips/<Drive id>.pdf` | The PDF as downloaded |
| List of Drive payslips | `files/salary_slips/index.json` | File name, month, net, gross and PF amount, locked or not |

Everything else with amounts is encrypted already: the database, receipts, stored statements and backups.

Users are told in [RELEASE_NOTES.md](RELEASE_NOTES.md), which the release workflow adds to every release, and in the app under How local storage works.

## Target

- PDFs become `<id>.pdf.enc`, the list becomes `index.enc`. Both use the AES-256-GCM Keystore key that receipts use (`KeystoreCryptoManager`). No new key, library or setting.
- `localFilePath` in the database keeps the old name ending in `.pdf`. One helper finds the real file. So the database stays at version 11, and a record never points to a file that a stopped migration hasn't made yet.

```
read(file):   file.enc exists and opens → that; else file → that; else missing
write(file):  file.enc.tmp, sync, rename to file.enc
```

## Places that change

| Place | Change |
|---|---|
| `SettingsViewModel.importLocalPayslipDraft`, `discardPayslipDraft` | Write and delete through the helper |
| `SalarySlips.fetch`, `pdfFile`, `cached` | PDF and list through the helper |
| `LocalBackups.payslipFiles`, `attachments`, `restoreAttachment` | Read decrypted bytes, encrypt when restoring. Receipts already work this way |
| `AppStorage.usage`, `deleteLeftovers`, `delete` | Count and remove `.enc`, and never list an `.enc` of a known record as unused |
| `PayslipPreview` | `PdfRenderer` needs a file it can jump around in. From Android 8: `StorageManager.openProxyFileDescriptor` over the decrypted bytes, nothing written. Android 7: a temporary file that is deleted right after opening |
| "Save a copy" | Write decrypted bytes |

## Migration of existing files

At start, in the background, after the database has opened, one file at a time:

1. Skip the file when `<name>.enc` exists and opens; then only step 4 is left.
2. Encrypt to `<name>.enc.tmp`, sync to disk, and rename to `<name>.enc`.
3. Read it back, decrypt it and compare it with the original, byte by byte.
4. Delete the original only after the comparison passes.

| Event | Result |
|---|---|
| App or phone stops at any step | Original or verified copy is there. The next start goes on. `.tmp` files are removed |
| Not enough space (needs the size of the largest file) | Nothing changes, next start tries again. Reading still works |
| Keystore fails | Originals stay and stay readable. No file is deleted |
| The Keystore key is lost later | Encrypted payslips can't be opened, like receipts today. The app says so and keeps the figures. Drive payslips are downloaded again; imported ones come back from an `.ofbak` |
| Decoy session | No migration. It starts only in the real one |

There is no step back to v1.0: Android refuses an older version over a newer one. A backup made before or after the migration restores in either version.

## Backup compatibility

`.ofbak` holds the decrypted PDF inside its own encryption today and keeps doing so. Payload versions 3 and 4 and the archive format don't change. The Drive list isn't in backups and stays out.

## Has to pass before release

1. v1.0 with imported and Drive payslips, updated: every PDF equal by hash, every list entry equal, no readable PDF or amount left in the app's storage.
2. Stop by force in steps 2, 3 and 4: nothing lost, and the next start finishes.
3. Full storage and a failing Keystore: nothing deleted.
4. `.ofbak` from v1.0 into the update and the other way round.
5. Preview, save a copy, delete, clear unused files, on Android 7, 8 and the newest version.
6. Time and memory with 120 payslips of 2 MB.

Deleting a file doesn't wipe the flash memory under it. Old plain copies can remain there until overwritten, protected by Android's storage encryption. The release notes of the update should not promise more.
