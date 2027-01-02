# RC12 and RC13: Google features without a Google account

2027-01-02. Code `f841c69` (RC12), plus one fix made because of these tests. Live tests with Gmail and Drive are **deferred** until a dedicated test account exists.

## What this shows, and what it doesn't

The app's own code for sign-in, Drive and Gmail ran against an imitation of Google's answers inside the unit tests ([GoogleServicesTest](../app/src/test/java/com/example/platform/google/GoogleServicesTest.kt)). Nothing left the computer, and all documents were made up.

It shows how the app reacts to those answers. It **doesn't** show that Google gives them, that the permission pages work, or that the project is set up correctly in Google's console. The Android Keystore was replaced by an ordinary key.

## Results

| Area | Checked | Local result | With real Google |
|---|---|---|---|
| Permissions asked for | Exactly `openid`, `email`, `profile`, `drive.readonly`, `drive.appdata`, `gmail.readonly` | PASS | NOT TESTED |
| Sign-in and sign-out | Profile saved; refused, expired and offline sign-in save nothing | PASS | PASS on RC11 |
| Payslips from Drive | Folders inside folders, several pages, other folders and deleted files left out, amounts, no second download, only reading | PASS | List and download worked once on RC11. Permission page NOT TESTED |
| Payslip with a password | Locked, then opened | PASS | NOT TESTED |
| Drive backup | One file, encrypted before upload, the second replaces the first | PASS | NOT TESTED |
| Restore from Drive | Twice without duplicates, other passphrase, wrong passphrase, damaged file, no backup | PASS | NOT TESTED |
| Daily Drive backup | No request without access, tries again after a failure | PASS | NOT TESTED |
| Statement from Gmail | Becomes a card with due amount, date and limit; once; unknown senders left out; only reading | PASS | NOT TESTED |
| Statement with a password | Opens after name and birth date are added | PASS | NOT TESTED |
| Offline, expired or refused access, server error | A message, and saved data stays | PASS | Only "not on the test list" on RC11: PASS |
| Connecting again | Works after access is back | PASS | NOT TESTED |
| Disconnecting Gmail | Asks Google to end access, removes the statements, also offline | PASS | NOT TESTED |
| Decoy profile | Never contacts Google | PASS | N/A |
| Permission page interrupted by rotation | Restore stays restore | **FAIL on RC12**, PASS after the fix | NOT TESTED |

All 400 tests pass (382 before, unchanged), and lint has no errors.

The three synthetic documents prepared for the live test were also read along the same way, with the expected amounts.

## Fixed: "Restore" could replace the backup in Drive

Android may rebuild the page while Google's permission page is open, for example when the phone is rotated. The page then forgot what had been chosen and made a backup, even if the user had tapped "Restore from Google Drive". With a saved passphrase that replaced the only backup in Drive with what was on the phone.

The choice is now kept, and if it is ever missing nothing is uploaded. A test rebuilds the page during the permission step. It failed before the fix.

**The RC12 files don't contain this fix.** RC12 is superseded by RC13 and must not be used for release validation.

## Fixed after the first run

| What | Before | Now |
|---|---|---|
| Direct app without SMS access | "1 of 1 statements read", and no card appeared | The status adds that the statements were not added to the records, and to allow SMS access. Once it is allowed, the saved statement is added |
| A payslip fails to download | "Payslips up to date" | Says how many failed and how many are available. The others are kept, and the next sync tries again. A locked payslip no longer leaves the list |

Both have regression tests, and all three fixes are in RC13. The Google Play build's own way of adding statements without SMS access is NOT TESTED by these tests, which run the direct app's code.

## Known issue: disconnecting Gmail while offline

**Open, not fixed.** Disconnecting removes the statements from the phone and asks Google to end the access. Offline, that request fails, and the app doesn't say so or repeat it. OpenFinance stops reading Gmail, but the permission stays listed in the Google account.

- **Effect:** no data is lost or sent. Connecting again may not show the permission page.
- **For users:** remove OpenFinance under the Google account's third-party connections, or connect and disconnect again while online.
- **Possible fix:** say so when the request fails. Needs the owner's decision.

## Also open

One e-mail that can't be read because of a server error stops the whole Gmail check, and nothing from that check is saved. The status shows the error, and the next check starts again.
