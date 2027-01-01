# Google sign-in: permissions and verification

Checked against Google's pages on 2027-01-01. Scopes read from the source, not from a plan.

## Permissions the app asks for

| Scope | Used for | Code | Google's class |
|---|---|---|---|
| `openid`, `email`, `profile` | "Google account" in Settings: name and address of the signed-in person | `platform/auth/GoogleAccount.kt` | Basic sign-in, no scope verification |
| `drive.appdata` | Google Drive backup, in the app's own hidden folder | `platform/backup/DriveBackup.kt` | **Non-sensitive**, no scope verification |
| `drive.readonly` | Find payslip PDFs in folders named like "Salary Slips" | `platform/drive/SalarySlips.kt` | **Restricted** |
| `gmail.readonly` | Read card and bank statements, and card alerts if turned on | `platform/email/GmailStatements.kt` | **Restricted** |

Each feature asks separately, when the user first uses it. Nothing asks for writing to Gmail or to the user's Drive files. Connected apps such as Splitup use their own sign-in, not Google's.

## What the classes mean for a release

| State of the Google project | What people get |
|---|---|
| Testing | Only listed test users, at most 100. **Access ends 7 days after consent** for Gmail and Drive; they have to connect again every week. Basic sign-in is not affected |
| In production, not verified | Anyone, after a warning page. **100 new users in total for the whole life of the project.** The counter can't be reset |
| Verified | No warning, no limit |

The number of people who may connect is independent of where the app comes from. It applies to the direct APK and to Google Play alike.

## Does each use fit Google's rules?

Restricted scopes are granted for listed kinds of apps only.

| Use | Listed kind it has to fit | Assessment |
|---|---|---|
| Gmail statements | "Applications that use information from emails to provide reporting or monitoring services for the benefit of users" | Arguable. Spending reports from statements are such a service |
| Drive payslips | Sync or backup of Drive files; productivity and education; reporting on how files are shared | **Weak.** Reading payslips into a ledger is close to none of them, and Google asks why a narrower scope is not enough |

Google names `drive.file` with its file picker as the narrower choice. It is non-sensitive. The user would pick the payslip files in Google's picker, and the app would see only those. The app would lose the automatic search for the folder, so this is a change of a feature and **needs the owner's approval**.

## Verification requirements

| Requirement | State |
|---|---|
| Home page on a domain the owner has verified in Search Console. It describes the app, is more than a sign-in page and links to the privacy policy | **Missing.** The repository page is not on an owned domain |
| Privacy policy on the same domain: what Google data is read, stored and shared. Same link on the consent screen | **Missing as a page.** The facts are listed below |
| App name and logo on the consent screen match the app | To be checked by the owner |
| Only the scopes that are used, each with a reason and why a narrower one doesn't work | Drafts below |
| Video, in English: sign-in, the full consent page with the app name and scopes, and each feature that uses them | To be recorded after the real tests pass |
| Android OAuth client for every signing certificate in use | Present for the current key only. A new production key and the key Google Play signs with each need their own |
| Yearly security assessment | Required if restricted data is stored on or sent through a server. The app has none. Google's pages don't state an exemption for apps that keep data on the phone; ask in the submission |
| Use of data limited to visible features; no advertising, no sale, no credit decisions | Met by design |

Google says verification of restricted scopes "can potentially take several weeks".

### Draft reasons

- **`gmail.readonly`**: "OpenFinance finds credit card and bank statements that banks send by e-mail, reads the amount due, the due date and the entries on the phone, and shows them in the user's ledger. It needs the message list and the PDF attachments. `gmail.metadata` gives neither the body nor attachments. Nothing is sent, changed or deleted, and no message reaches a server of ours."
- **`drive.readonly`**: "OpenFinance finds payslip PDFs that an employer or the user keeps in a shared folder, including new ones each month, and reads pay and provident fund on the phone. `drive.file` shows only files the user picks one by one, so a payslip added later would not be found."

### Facts for the privacy policy

- Statements and payslips are read on the phone and kept in the app's private storage. Payslip PDFs and the list of Drive payslips are not encrypted separately there.
- There is no OpenFinance server. Requests go from the phone to Google.
- The optional AI assistant sends summary figures, and payee names with typical amounts, to the provider whose key the user enters, after consent. Figures that came from Gmail can be part of them. **This has to be declared as a transfer of Google user data.**
- Disconnecting Gmail removes the stored statements and withdraws access. Access can also be withdrawn in the Google account.

## Real tests

Status on 2027-01-01: **BLOCKED**, waiting for the owner to sign in with the test account. The steps are in [SPRINT12_1_RELEASE_BLOCKER_CLOSURE.md](SPRINT12_1_RELEASE_BLOCKER_CLOSURE.md#procedure). Mocks are not counted.

## Sources

[Drive scopes](https://developers.google.com/workspace/drive/api/guides/api-specific-auth) · [Gmail scopes](https://developers.google.com/workspace/gmail/api/auth/scopes) · [Testing, limits and expiry](https://support.google.com/cloud/answer/15549945) · [Requirements](https://support.google.com/cloud/answer/13464321) · [Restricted scope verification](https://developers.google.com/identity/protocols/oauth2/production-readiness/restricted-scope-verification) · [Permitted kinds of apps](https://developers.google.com/workspace/workspace-api-user-data-developer-policy)
