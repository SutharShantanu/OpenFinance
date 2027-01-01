# Google Play: draft store entry

2027-01-01. Text to paste into Play Console. **No app was created, no file uploaded, no terms accepted.** That needs the owner's account, which has to be verified first.

## Stop before "Create app"

Creating the app asks for the package name and for acceptance of the Play App Signing terms. Google calls package names "unique and permanent": they can't be deleted or used again. So confirm first:

- [ ] The application ID `com.aistudio.openfinance.k7m9xp` is final. It works, but shows its origin in AI Studio, in the store link and in Android's settings. **Changing it is only possible now, and it costs:** every direct user would get a second, empty app and no updates, and sign-in and verification start over. Recommended: keep it
- [ ] The name "OpenFinance" is free to use. Search the store and trademark registers; the name is also a common term
- [ ] The present certificate is registered for developer verification ([checklist](DEVELOPER_VERIFICATION_CHECKLIST.md), step 3)

Creating the app doesn't fix the signing key yet. **The key is settled with the first bundle and can be changed only until the first open test or production release.** Don't upload a bundle, and don't accept a Google-generated key, before the [signing plan](SIGNING_AND_MIGRATION_PLAN.md) is decided.

## Fields

| Field | Draft | Can be changed |
|---|---|---|
| App name (30) | OpenFinance | Yes |
| Package name | `com.aistudio.openfinance.k7m9xp` | **Never** |
| Default language | English (India), en-IN | Not stated by Google; treat it as fixed |
| App or game | App | Yes |
| Free or paid | Free | Google doesn't say here; a free app is generally understood to stay free |
| Category | Finance | Yes |
| E-mail for users | Owner decides. It is public | Yes |
| Website, privacy policy | **Missing.** The policy is required. It can share the domain that Google's OAuth verification needs | Yes |

### Short description (80)

> Private money tracker for India. Your accounts, bills and salary stay on phone.

### Full description (4000)

> OpenFinance keeps your money in one place, on your own phone. There is no account to create, no advertising and no OpenFinance server.
>
> TRACK
> • Accounts, cash, cards and UPI spending in one ledger
> • Budgets, savings goals, bills and a calendar of what is due
> • Loans and EMIs with principal, interest and what is left
> • Money lent and borrowed
>
> SALARY AND PROVIDENT FUND
> • Salary, payslips and the bank credit compared month by month
> • EPF and pension contributions
> • Old and new tax regime side by side, as an estimate
>
> READ WHAT YOU ALREADY HAVE, IF YOU WANT
> • Card and bank statements from your Gmail, read-only
> • Payslips from a folder in your Google Drive, read-only
> • Bank statements as CSV, payslips as PDF
> • Alerts from payment apps, if you allow it
> Each of these is off until you turn it on.
>
> PRIVATE BY DESIGN
> • The database is encrypted on your phone
> • App lock with PIN and fingerprint, hidden balances, blocked screenshots
> • Encrypted backups with your own passphrase, as a file or in your own Drive
> • Export everything as CSV, JSON or PDF at any time
>
> OPTIONAL ASSISTANT
> Ask questions about your money with your own key for an AI provider. Totals and payee names then go to that provider. Without a key, nothing is sent.
>
> GOOD TO KNOW
> OpenFinance is not a bank. It doesn't move money, lend, or give financial or tax advice. Payslip PDFs are kept in the app's private storage without separate encryption. This version doesn't read SMS.
>
> Open source under GPL-3.0.

Every line was checked against the Play build. Bank SMS and in-app updates are left out because that build has neither.

### Pictures

| | Needs | State |
|---|---|---|
| Icon | 512 × 512 PNG | [Draft](play/icon-512.png) from the app's icon |
| Feature graphic | 1024 × 500 | [Draft](play/feature-1024x500.png) |
| Phone screenshots | 2 to 8, at most twice as long as wide | [Drafts](play/) from the Play build with sample data |

## Declarations

Answers from the code. The owner has to confirm and submit them, because they are legal statements.

| Form | Draft answer |
|---|---|
| Privacy policy | Link. Facts are in [GOOGLE_OAUTH_VERIFICATION.md](GOOGLE_OAUTH_VERIFICATION.md#facts-for-the-privacy-policy) |
| Ads | No |
| App access | Everything opens without an account. Gmail and Drive need the reviewer's own Google account |
| Content rating | Questionnaire: no violence, no gambling, no user content shared. Expect "Everyone" |
| Target age | 18 and over |
| Financial features | Budgeting and expense tracking, and a loan calculator for the user's own loans. **No** loans offered, no payments, no trading, no advice |
| Government app, news, health | No |
| SMS and call log | Not applicable: no such permission |
| `REQUEST_INSTALL_PACKAGES`, all files, all packages | Not applicable: not used |
| Foreground service | No foreground service type is used by the app. Confirm on the form: a library adds the plain permission |
| Notification access | Not a form today. Explain in the review notes: reads payment apps, bank apps and bank chats in WhatsApp only after the user allows it, and never an SMS app |

### Data safety

| Data | Leaves the phone | Draft answer |
|---|---|---|
| Ledger, salary, documents | No | On the phone only, not "collected" |
| Google Drive backup | Yes, encrypted with the user's passphrase, to the user's own Drive | Not readable by us or Google, so not "collected" |
| Assistant: totals, payee names with amounts, what the user types or attaches | Yes, to the provider the user picks, with their key, after consent | **Declare**: Financial info (other) and Messages (other in-app messages), and Photos or Files if attached; optional; for app functionality. Careful reading of Google's words; the user-initiated exception may apply to sharing, not to collecting |
| Google account name and e-mail | Read from Google and shown | Stays on the phone |
| Splitup and other connected apps | Requests with the user's token | User starts it. Declare only if the owner runs that service: then it isn't a third party |
| Fund prices | The fund's number | Not personal |
| Encrypted on the way | | Yes. The local MCP server is the exception: plain HTTP inside the home network, off by default |
| Deletion | | In the app, without an account |

## After the account exists

New personal accounts need a closed test with at least **12 testers for 14 days in a row** before production. Plan three weeks or more from the first upload, plus Google's OAuth verification.

## Not done

Uploading a bundle, choosing a signing key, publishing, and anything that needs a sign-in.
