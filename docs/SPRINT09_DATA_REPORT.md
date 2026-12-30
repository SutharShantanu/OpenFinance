# Sprint 9: Backup, import, export and reports

Branch `stitch_revamp`, debug build, Android emulator 1080×2400, sample data only. The sprint is built in four parts. This file covers part A; B (import), C (export and reports) and D (data management) follow.

## Part A: Backup and restore (2026-12-31)

22 Stitch screens are built and 20 were seen on the emulator, 7 of them also in dark mode. "Seen" means same structure, type and colours, with the differences listed; it is not pixel parity.

### What changed for the user's data

- An `.ofbak` file now also holds payslip PDFs, receipts, learned payee rules, insurance policies, tax inputs and balance times. Before, these were silently missing.
- A backup counts as done only after the written file was read back, its SHA-256 matched, and it opened with the passphrase and held the same number of records. A failed or cancelled backup leaves no file behind.
- Before every restore an encrypted safety copy of this phone's data is made. "Undo the last restore" brings it back.
- A Replace compares every record and account balance with the backup inside the database transaction. Any difference rolls everything back.
- A Merge keeps the newer version of each record unless the user picks the other one.
- Users can leave out groups. A backup without all records can only be merged, and older app versions refuse it.
- Scheduled backups to this phone, weekly or monthly, keep the newest five automatic files and never delete manual ones.
- PINs, passphrases, tokens and API keys are never in a backup.

Google Drive backups and `.pwbackup` exports work as before and hold records only.

### Screens

| Stitch screen | Compose | Path | Light | Dark | Screenshots | Differences |
|---|---|---|---|---|---|---|
| `backup_restore_overview` | BackupPages.kt (BackupOverviewPage) | Settings → Backup & data | Yes | Yes | backup_restore_overview_light.png, backup_restore_overview_dark.png | CSV, JSON and .pwbackup actions and the Drive link kept here; undo row after a restore; no "supporting states" list |
| `create_backup` | BackupPages.kt (CreateBackupPage) | Backup & data → Create backup now | Yes | Yes | create_backup_light.png, create_backup_dark.png | Size is an estimate and says so |
| `backup_data_selection` | BackupPages.kt (IncludePage) | Create backup → Included data | Yes | No | backup_data_selection_light.png | Six groups instead of five: investments and IOUs are their own group |
| `backup_destination_selection` | BackupPages.kt (DestinationPage) | Create backup → Destination | Yes | No | backup_destination_selection_light.png | "Save as one file" instead of a separate SD card row; the system picker covers SD cards |
| `backup_encryption_setup` | BackupPages.kt (PasswordPage) | Create backup → Continue | Yes | Yes | backup_encryption_setup_light.png, backup_encryption_setup_dark.png | Show and remember switches; choice of the saved passphrase |
| `backup_password_confirmation` | RestorePages.kt (UnlockPage) | Restore → choose a backup | Yes | No | backup_password_confirmation_light.png | "Forgot passphrase" is a sentence, since nothing can recover it |
| `backup_progress` | BackupPages.kt (ProgressPage) | Start encrypted backup | Yes | No | backup_progress_light.png | Four real stages, no invented percentage; cancel, no pause |
| `backup_verification` | BackupPages.kt (ProgressPage) | After a backup | Yes | No | backup_verification_light.png | Lists only checks that are really made |
| `backup_history` | BackupPages.kt (HistoryPage) | Backup & data → Backup history | Yes | No | backup_history_light.png | No resume: an interrupted backup is removed, not kept |
| `backup_details` | BackupPages.kt (BackupDetailsPage) | Backup history → backup | Yes | No | backup_details_light.png | Delete added |
| `manage_backup_files` | BackupPages.kt (ManageFilesPage) | Backup history → Delete old files | Yes | No | manage_backup_files_light.png | The newest good backup can be deleted, after a warning |
| `backup_storage_details` | BackupPages.kt (BackupStoragePage) | Backup & data → Backup storage | Yes | No | backup_storage_details_light.png | Automatic files: newest five kept, not three |
| `backup_preferences` | BackupPages.kt (BackupPreferencesPage) | Backup & data → Preferences | Yes | No | backup_preferences_light.png | No reminder row: backup reminders are not built |
| `automatic_backup_settings` | BackupPages.kt (SchedulePage) | Backup & data → Scheduled backups | Yes | Yes | automatic_backup_settings_light.png, automatic_backup_settings_dark.png | No battery or Wi-Fi switches: the file is local and Android already defers the work |
| `backup_security_settings` | BackupPages.kt (BackupSecurityPage) | Backup & data → Encryption | Yes | No | backup_security_settings_light.png | Recovery and privacy notes shown in place instead of on more pages |
| `restore_overview` | RestorePages.kt (RestoreOverviewPage) | Backup & data → Restore & recovery | Yes | No | restore_overview_light.png | none found |
| `select_backup_to_restore` | RestorePages.kt (SelectBackupPage) | Restore → Choose a backup | Yes | No | select_backup_to_restore_light.png | none found |
| `restore_preview` | RestorePages.kt (RestorePreviewPage) | Restore → unlock | Yes | Yes | restore_preview_light.png, restore_preview_dark.png | Merge or Replace is chosen here; counts per record type added |
| `restore_confirmation` | RestorePages.kt (ConfirmRestorePage) | Preview → Continue | Yes | Yes | restore_confirmation_light.png, restore_confirmation_dark.png | Lists what is removed; red button for Replace |
| `restore_complete` | RestorePages.kt (RestoringPage) | After a restore | Yes | No | restore_complete_light.png | Goes back to Backup & data instead of Home |
| `restore_conflict_resolution` | RestorePages.kt (ConflictsPage) | Preview → Review changes | No | No | none | Newer version preselected instead of always "keep current". Covered by a UI test, not seen on the emulator |
| `restore_progress` | RestorePages.kt (RestoringPage) | During a restore | No | No | none | No percentage. Too quick to capture with the sample data |

`backup_portability_states` has no reference image. Its cases exist as messages in place: wrong passphrase, damaged file, newer version, folder access withdrawn, folder gone, storage full, too large, cancelled.

### Checks

| Check | Result | How |
|---|---|---|
| Full backup, wiped database, Replace, compare all records and files | PASS | Unit test |
| Same on the encrypted emulator database (75 records, 1 document), then undo to 77 | PASS | Emulator |
| Old `.ofbak`, `.pwbackup` and JSON files restore | PASS | Unit test, with files built in the old format |
| Wrong passphrase, cut file, changed byte, empty file, other file | PASS | Unit test; wrong passphrase also on the emulator |
| Partial backup can't replace | PASS | Unit test |
| Low space, full disk, withdrawn access, cancel at each stage | PASS | Unit test with simulated failures |
| Backup to a real folder; folder then moved away | PASS | Emulator |
| 20,000 transactions and a 12 MB document | PASS | Unit test on a PC; not measured on a phone |
| Scheduled backup through WorkManager | PASS | Emulator, started with Run now; the timed run was not awaited |
| Bank SMS sync after an undo adds no duplicates | PASS | Emulator, record count unchanged |
| 175% text, bottom navigation labels no longer cut off | PASS | Emulator |
| Folder permission withdrawn in Android settings | NOT TESTED on a device | Unit test only |
| TalkBack speech, tablet, second phone | NOT TESTED | |

Full suite on this code: 297 of 297 tests pass (285 before). Debug build succeeds.

### Known limits

- The archive is built in memory. Very large document collections can fail with a message to leave documents out; nothing is lost.
- Detected payments still waiting for review are not in a backup. Replace clears them, and the confirmation says so.
- Backup reminders are not built.

## Part B: Import (2026-12-31)

8 Stitch screens are built and 7 were seen on the emulator, 4 of them also in dark mode. The duplicate step also follows `duplicate_records_review`, which was already counted. `select_import_file` stays the system file picker.

### Problems fixed

| Before | Now |
|---|---|
| A statement with only a day, no time, missed entries already added from bank messages | Rows are matched by day, amount, direction and account. A payment posted a day later matches when the payee fits too |
| Rows with an unreadable date silently got today's date | They are listed with the line number and reason, and are not imported |
| 31/02 was read as 3 March, and 28/12/26 as the year 26 | Dates are strict; two-digit years work |
| A plus amount in a file with signed amounts counted as spending | It counts as money in |
| Quoted text over several lines, doubled quotes, semicolon or tab files, and bank lines above the table broke the import | All are read |
| Transfers in an own export came back as spending | They are listed as not importable, with the reason |
| A bank message about a payment already imported from a statement added it again | It is recognised, unless it is from another account |

Two equal payments on one day count as two: each entry already here answers for one row only.

### How it works now

Rows go to an account, a card, or the review queue as before. Everything is added in one step or not at all. If an account's balance is known, from the user or the bank, older rows do not change it. Each import can be undone.

### Screens

| Stitch screen | Compose | Path | Light | Dark | Screenshots | Differences |
|---|---|---|---|---|---|---|
| `data_import_overview` | ImportPages.kt (ImportOverviewPage) | Backup & data → Data import | Yes | Yes | data_import_overview_light.png, data_import_overview_dark.png | Backup files open Restore & recovery |
| `import_file_analysis` | ImportPages.kt (ImportFilePage) | Data import → Choose a CSV file | Yes | Yes | import_file_analysis_light.png, import_file_analysis_dark.png | Account is chosen here; currency is always INR and not shown |
| `import_data_mapping` | ImportPages.kt (ImportColumnsPage) | File analysis → Columns | Yes | No | import_data_mapping_light.png | Eight fields, each with an example from the file |
| `import_validation` | ImportPages.kt (ImportCheckPage) | File analysis → Check | Yes | Yes | import_validation_light.png, import_validation_dark.png | Totals and first rows added |
| `import_confirmation` | ImportPages.kt (ImportConfirmPage) | Validation → Continue | Yes | Yes | import_confirmation_light.png, import_confirmation_dark.png | Totals added |
| `import_complete` | ImportPages.kt (ImportDonePage) | After an import | Yes | No | import_complete_light.png | Balance before and after, and undo added |
| `import_progress` | ImportPages.kt (ImportDonePage) | During an import | No | No | none | No percentage: all rows are added in one step. Too quick to capture |
| `document_import_history` | ImportPages.kt (ImportHistoryPage) | Data import → History | Yes | No | document_import_history_light.png | Lists CSV imports. Payslip files are listed in the payslip library |

### Checks

| Check | Result | How |
|---|---|---|
| Date-only duplicates, equal payments on one day, posting a day late, other accounts | PASS | Unit test |
| Same file twice adds nothing; undo returns balances and entries exactly | PASS | Unit test |
| Import, balance before and after, history and undo | PASS | Emulator |
| Bank message after an import | PASS | Unit test |
| Excel, PDF, empty and Windows-encoded files | PASS | Unit test |
| Import into a card and into the review queue | PASS for cards in a unit test; review queue NOT TESTED on the emulator | |
| 175% text | PASS | Emulator |
| Statements from real banks | NOT TESTED | Column names follow common Indian formats |
