# Design requirements for missing and incomplete screens

*Read-only audit, 2027-01-02. Original app: commit `faefebe` (v1.0.52, 2026-12-28). Current app: `9ecb450` on `stitch_revamp`.*

> **Update, 2027-01-03:** the archive was replaced by one with 224 folders. This report describes the earlier one with 204, all of which are still included. See [the review](STITCH_UPDATE_REVIEW.md).

**80 entries:** 51 with no design and 29 with a partial one. They need **39 new designs**, **33 additions to other designs** and **8 uses of one shared confirmation design**.

Everything below exists in the app today. These are designs for existing functions: nothing here asks for a new feature.

## Rules for every design

**Look**
- Follow `openfinance_design_system.md` from the archive: Albert Sans for titles and amounts, Commissioner for text, Source Code Pro for account digits and IDs.
- Use layout, space and 1 px lines before cards. No gradients, blur, glass or shadows.
- Amounts in Indian grouping with equal-width digits, for example ₹12,50,000.
- Phone first, with a wide layout for tablets.

**Light theme:** background `#FAF9F5`, text `#171A17`, primary `#0F3D2E`, surface `#F3F2EC`, lime `#C9E86B` only for small highlights, error `#A62626`.

**Dark theme:** background `#121413`, text `#ECEDE8`, primary `#7CD4A7`, surface `#181B19`, error `#F28B82`. Never pure black. Draw both themes for every design.

**Accessibility**
- Touch areas of at least 48 dp; text contrast of at least 4.5 to 1.
- Nothing may be cut off at 200% text size; side-by-side tiles stack.
- Never use colour alone: add a word, icon or sign.
- Each icon button needs a name that says what it acts on. Titles are headings. Errors are announced.

**States:** draw every state named in the entry. Forms also need their error, saving and filled state.

**Behaviour that must not change**
- Transfers and card repayments are not spending. Loan principal and interest, gross and net pay, and employee EPF, employer EPF and EPS stay separate.
- Goals are set-aside amounts, not separate money. Schedules change no balance until paid. Money lent is owed to the user; money borrowed is owed by the user.
- Archiving keeps history. Every amount can be hidden.
- Navigation stays Home, Activity, Insights, Planning, Settings.

**Google Play build:** it has no SMS reading and no in-app updates. Designs with SMS rows need a version without them.

## Suggested order

| Package | Entries | New designs | Additions | Shared |
|---|---|---|---|---|
| 1. AI assistant | 4 | 4 | 0 | 0 |
| 2. Tax, career and holdings | 7 | 4 | 3 | 0 |
| 3. Insurance | 2 | 2 | 0 | 0 |
| 4. Gmail statements and card statements | 6 | 3 | 3 | 0 |
| 5. Connected apps | 4 | 4 | 0 | 0 |
| 6. Review queue, rules and entries | 9 | 5 | 4 | 0 |
| 7. Payments, loans, goals and credit score | 10 | 6 | 4 | 0 |
| 8. Budgets, bills, cards, calendar and salary | 9 | 0 | 9 | 0 |
| 9. Settings | 10 | 3 | 7 | 0 |
| 10. Home, accounts, updates and widgets | 11 | 8 | 3 | 0 |
| 11. Confirmations | 8 | 0 | 0 | 8 |
| **Total** | 80 | 39 | 33 | 8 |

## 1. AI assistant

### AIC-01 AI chat

- **Needed:** new design (MISSING, sheet)
- **Opened from:** AI button on any tab
- **Purpose and actions to keep:** Ask; attach camera photo, photo, file or Splitup balances; copy, retry, edit, delete a turn; apply or dismiss a proposed change; settings
- **Must show:** Header with status and provider; welcome with four suggestions; question and answer bubbles; "Estimate, verify key numbers"; model used; proposed change with Apply and Dismiss; attachment chip; + menu with Camera, Photos, Files, Splitup balances; follow-up suggestions; copy, retry, edit, delete; no-key, reading, thinking and failed states
- **States:** No key, empty with suggestions, reading attachment, thinking, answer, answer with a proposed change, failed
- **Security and permissions:** Say what leaves the phone. A proposed change is never applied by itself
- **Use as reference:** `insights`, `financial_opportunities`
- **Why it is listed:** The archive has no AI screen at all

### AIC-02 Chat history drawer

- **Needed:** new design (MISSING, sheet)
- **Opened from:** AI chat → menu
- **Purpose and actions to keep:** Search, open and delete earlier chats; new chat
- **Must show:** New chat, search, rows with title, turns and time, selected chat, delete, empty and no-match
- **States:** No chats, no match
- **Security and permissions:** Chats stay on the phone
- **Use as reference:** `backup_history`
- **Why it is listed:** Not drawn

### SET-09 AI assistant settings

- **Needed:** new design (MISSING, screen)
- **Opened from:** Settings → AI Assistant
- **Purpose and actions to keep:** What is read automatically; status of the private AI; open key setup
- **Must show:** What the app reads by itself; AI row with Off, On and provider, fallback count
- **States:** Off, on, fallback keys
- **Security and permissions:** Say that AI is optional
- **Use as reference:** `privacy_preferences`
- **Why it is listed:** No AI design

### SET-18 AI keys and sharing

- **Needed:** new design (MISSING, sheet)
- **Opened from:** AI settings → Private AI; chat → settings
- **Purpose and actions to keep:** Assistant on or off; key for each of six providers; order; consent and three sharing switches; wipe all keys
- **Must show:** Assistant switch; row per provider (Google Gemini, OpenAI, Anthropic Claude, OpenRouter, Groq, Custom) with No key, asked first or fallback; add, replace, remove key; custom address; consent and three sharing switches; Save; wipe all
- **States:** No key, saved, asked first, fallback, no consent, custom address
- **Security and permissions:** Keys are masked and stored encrypted. Consent is required
- **Use as reference:** `privacy_preferences`, `backup_encryption_setup`
- **Why it is listed:** Not drawn

## 2. Tax, career and holdings

### INS-04 Tax planner

- **Needed:** new design (MISSING, screen)
- **Opened from:** Insights → Tax
- **Purpose and actions to keep:** Old and new regime side by side, deductions against their caps, full breakdown, edit inputs
- **Must show:** Recommended regime and yearly difference; regime switch; two comparison tiles; each deduction against its cap with progress; rebate; breakdown with gross, deductions, taxable, rebate, total with cess; Edit inputs; no-salary state
- **States:** No salary yet, rebate applies, hidden amounts
- **Security and permissions:** An estimate, not tax advice. Keep the present rules and sections; add none
- **Use as reference:** `salary_breakdown`, `financial_health_details`
- **Why it is listed:** Nothing about income tax regimes in the archive

### INS-09 Tax inputs

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Tax → Edit
- **Purpose and actions to keep:** Regime, income override, 80C, 80CCD(1B), 80D, 24(b), senior citizen
- **Must show:** Regime; income override with "blank uses salary"; for the old regime 80C, 80CCD(1B), 80D, 24(b); senior citizen switch; note of the new-regime rules; Calculate
- **States:** Blank income uses salary
- **Security and permissions:** Figures stay on the phone
- **Use as reference:** `salary_configuration`
- **Why it is listed:** Not drawn

### INS-05 Career, CTC and EPFO

- **Needed:** new design (MISSING, screen)
- **Opened from:** Insights → Career
- **Purpose and actions to keep:** CTC split, bank credit against CTC chart, EPFO corpus and passbook, projections, pay timeline; import passbook PDF
- **Must show:** Yearly CTC, role and hike; take-home ratio; where each rupee goes; bank credit against CTC chart with a month tooltip; EPFO corpus with own, employer and pension share kept apart; passbook entries and claims; 1, 5 and 10-year estimates; 5-year CTC projection; pay timeline; import and update passbook; no-data state
- **States:** No salary, no passbook, estimated PF, hidden amounts
- **Security and permissions:** Never show a full UAN. Passbook is read on the phone
- **Use as reference:** `salary_history`, `salary_breakdown`, `epf_overview`
- **Why it is listed:** salary_breakdown, salary_history and the epf screens touch single figures; no screen joins CTC, take-home ratio, projection and passbook

### INS-07 EPFO holding form

- **Needed:** add to an existing design (PARTIAL, dialog)
- **Opened from:** Net worth → Add or edit
- **Purpose and actions to keep:** Name, institution, corpus, rate, own and employer monthly amounts
- **Must show:** Account name, institution, corpus, rate, own and employer monthly amounts, errors
- **States:** Invalid amounts
- **Security and permissions:** Never show a full UAN
- **Use as reference:** `add_edit_pf_information`
- **Why it is listed:** The Stitch form has UAN digits, opening balance and establishment; not rate or monthly amounts

### INS-08 Savings interest rate

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Net worth → interest row
- **Purpose and actions to keep:** Yearly rate per account
- **Must show:** Account name, percent a year, Save, Cancel, error
- **States:** Invalid rate
- **Security and permissions:** None
- **Use as reference:** `add_edit_account`
- **Why it is listed:** Not drawn

### INS-03 Net worth and investments

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Insights → Net Worth
- **Purpose and actions to keep:** Assets and debts, EPF holdings with add, edit, delete, bank interest estimates, trend, three-month forecast
- **Must show:** Yearly and quarterly interest estimate per account with edit; maturity estimate on a holding; import EPFO passbook; three-month forecast marked as an estimate
- **States:** No EPF holding
- **Security and permissions:** Estimates are never added to balances
- **Use as reference:** `net_worth_overview`, `asset_liability_details`
- **Why it is listed:** Net worth, trend and holdings are drawn. Interest estimates, maturity projection and the forecast are not

### INS-01 Overview

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Insights → Overview
- **Purpose and actions to keep:** Six-month cash flow, comparison with last month, daily spending, payment methods, year in review, exports
- **Must show:** "How you paid" list with count and amount; year in review with income, spending, peak month, best month, top category, top payee, goals completed
- **States:** No trends yet
- **Security and permissions:** Hidden amounts
- **Use as reference:** `cash_flow_overview`, `spending_overview`
- **Why it is listed:** Cash flow and spending are drawn; the payment-method mix and the year in review are not

## 3. Insurance

### SET-06 Insurance vault

- **Needed:** new design (MISSING, screen)
- **Opened from:** Settings → Insurance Vault
- **Purpose and actions to keep:** Health cover total, premiums, renewals; add, import PDF, edit, delete, call the helpline
- **Must show:** Health cover total, policy count, yearly premium, renewals due; policy row with type, insurer, cover, premium, renewal, members, exclusions; call helpline; edit, delete; Add, Import PDF; reading and empty states
- **States:** No policies, reading PDF, renewing soon
- **Security and permissions:** Mask policy numbers
- **Use as reference:** `asset_liability_breakdown`, `document_management`
- **Why it is listed:** No insurance design

### SET-34 Insurance policy form

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Insurance → Add, Edit or after a PDF
- **Purpose and actions to keep:** Type, insurer, policy, number, cover, premium, renewal, helpline, members, exclusions
- **Must show:** Type (Health, Super top-up, Term life, Motor, Other), insurer, policy, number, cover, premium, renewal date, helpline, members, exclusions; "review details read from the PDF"; errors
- **States:** No insurer, wrong date, filled from a PDF
- **Security and permissions:** Policy number is optional and masked elsewhere
- **Use as reference:** `add_edit_loan`
- **Why it is listed:** Not drawn

## 4. Gmail statements and card statements

### SET-07 Gmail statements

- **Needed:** new design (MISSING, screen)
- **Opened from:** Settings → Gmail Statements
- **Purpose and actions to keep:** Connect, sync, disconnect; unlock details; card alerts; a password recipe for each bank
- **Must show:** Not connected with an explanation of read-only access; connected with last result; syncing; unlock details row; card alerts switch; row per bank with Locked or Ready; Sync and Disconnect; offline disconnect warning
- **States:** Not connected, connected, syncing, locked PDF, ready
- **Security and permissions:** Read-only Gmail. PDFs are read on the phone
- **Use as reference:** `payslip_discovery`, `document_management`
- **Why it is listed:** payslip_discovery names Gmail for payslips only. Statement import by e-mail is not drawn

### SET-25 Statement unlock details

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Gmail statements → PDF Unlock Identity
- **Purpose and actions to keep:** Name as on the card and date of birth, kept encrypted
- **Must show:** Name as on the card, date of birth, why it is needed, Save
- **States:** Nothing saved yet
- **Security and permissions:** Stored encrypted, never uploaded
- **Use as reference:** `add_edit_pf_information`
- **Why it is listed:** Not drawn

### SET-26 Date of birth

- **Needed:** add to an existing design (MISSING, picker)
- **Opened from:** Statement unlock details → date
- **Purpose and actions to keep:** Pick a date
- **Must show:** Material date picker in the app colours, part of SET-25
- **Security and permissions:** Personal data
- **Use as reference:** SET-25
- **Why it is listed:** Not drawn for this use; a Material date picker

### SET-27 Statement password recipe

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Gmail statements → a bank
- **Purpose and actions to keep:** Card or account; build the pattern from tokens; preview
- **Must show:** Card or account; token chips; recipe with clear; preview; states Empty, No details saved, Preview; Save and unlock
- **States:** Empty, no identity, preview
- **Security and permissions:** The preview can show a real password: hide it until asked
- **Use as reference:** `backup_encryption_setup`
- **Why it is listed:** Not drawn

### SET-19 Card statement

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Card → Latest statement
- **Purpose and actions to keep:** Total, minimum, dates, limit, EMI plans
- **Must show:** EMI plans in the statement with EMIs left; Generated and Due marks; History
- **States:** Due soon, overdue
- **Security and permissions:** Last four digits only
- **Use as reference:** `card_statements_billing`
- **Why it is listed:** Figures are drawn; the EMI plans in the statement are not

### SET-20 Card statement history

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Card → Statement history
- **Purpose and actions to keep:** Count, monthly average, highest, chart, list
- **Must show:** Count, monthly average, highest; bar chart by month; Latest mark
- **States:** No statements
- **Security and permissions:** Hidden amounts
- **Use as reference:** `card_statements_billing`, `budget_history`
- **Why it is listed:** The list and empty state are drawn; average, highest and the chart are not

## 5. Connected apps

### SET-10 Connected apps

- **Needed:** new design (MISSING, screen)
- **Opened from:** Settings → Connected apps
- **Purpose and actions to keep:** Splitup balances by person and group; other MCP apps with read-only items; sync, disconnect
- **Must show:** Splitup: connect with token, totals each way, People and Groups, settled, last sync; other apps: status, read-only items, hidden-items note; sync, disconnect
- **States:** Not connected, syncing, no balances, unreadable, hidden items
- **Security and permissions:** Tokens are stored encrypted and never shown again
- **Use as reference:** `payslip_discovery`, `person_details`
- **Why it is listed:** No Splitup or MCP design

### SET-11 Local MCP server

- **Needed:** new design (MISSING, screen)
- **Opened from:** Connected apps, first card
- **Purpose and actions to keep:** Turn the read-only server on or off; what it shares; address, token and config to copy; new token
- **Must show:** Server switch and status; three sharing choices; address with copy; token hidden, shown, copied; Copy config; New token; note on reach
- **States:** Stopped, listening with call count, token hidden or shown
- **Security and permissions:** Off by default. Read only, same Wi-Fi, needs a token
- **Use as reference:** `privacy_security_overview`
- **Why it is listed:** Not drawn

### SET-32 Add an MCP app

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Connected apps → +
- **Purpose and actions to keep:** Link and token, with a trust warning
- **Must show:** Link, optional token, trust warning, connecting, failed, Connect, Cancel
- **States:** Connecting, failed
- **Security and permissions:** Only links the user trusts; token stored encrypted
- **Use as reference:** `backup_password_confirmation`
- **Why it is listed:** Not drawn

### SET-33 MCP item result

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Connected app → an item
- **Purpose and actions to keep:** Read the returned text
- **Must show:** Item name, loading, scrolling text, failed, Close
- **States:** Loading, failed
- **Security and permissions:** Treat returned text as untrusted
- **Use as reference:** `payslip_document_preview`
- **Why it is listed:** Not drawn

## 6. Review queue, rules and entries

### ACT-02 Review queue

- **Needed:** new design (PARTIAL, screen)
- **Opened from:** Activity → Review
- **Purpose and actions to keep:** Approve, edit or dismiss detected entries; pick a category or mark as transfer
- **Must show:** Card for each detected entry: source, time, amount, payee, confidence, suggested category; Approve, Edit, Dismiss; group "Needs your category" with Pick category and Transfer; pending entries; clear state with Paste SMS
- **States:** Queue clear, category needed, confidence, pending
- **Security and permissions:** Never show raw SMS with full account numbers
- **Use as reference:** `transaction_sources`, `duplicate_records_review`
- **Why it is listed:** Stitch has the "awaiting confirmation" banner, source counts and the duplicate page, but not the queue itself

### ACT-08 Approve a detected entry

- **Needed:** new design (MISSING, sheet)
- **Opened from:** Review → Edit or Pick category
- **Purpose and actions to keep:** Payee, type, account or card, category, then post to the ledger
- **Must show:** Payee; expense, income, transfer or refund; account or card chips; category list that follows the type; Post to ledger, disabled until complete
- **States:** Category missing, account missing
- **Security and permissions:** None
- **Use as reference:** `record_transaction`, `transaction_categories`
- **Why it is listed:** No approval form in the archive

### ACT-09 Paste a bank SMS

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Activity → Paste bank SMS
- **Purpose and actions to keep:** Paste text, read it into the review queue
- **Must show:** Explanation, large text field, Parse SMS, Cancel, nothing-recognised message
- **States:** Nothing recognised
- **Security and permissions:** Text stays on the phone
- **Use as reference:** `record_transaction`
- **Why it is listed:** Not drawn

### ACT-03 Categories

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Activity → Categories
- **Purpose and actions to keep:** Expense and income categories; add, archive
- **Must show:** Management page with expense and income groups, Built-in tag, remove on own categories, add with name and type
- **States:** Built-in categories cannot be removed
- **Security and permissions:** None
- **Use as reference:** `transaction_categories`
- **Why it is listed:** The Stitch page is a picker with "Add custom category"; managing and archiving are not drawn

### ACT-04 Learned payee rules

- **Needed:** new design (MISSING, screen)
- **Opened from:** Activity → Categories, lower part
- **Purpose and actions to keep:** Search, edit and delete what the app remembers per UPI ID or merchant
- **Must show:** Search; row with UPI ID or merchant, category, tags, "UPI" or "Merchant", "You" or "AI"; edit and delete; empty and no-match
- **States:** No rules, no match, made by you or by AI
- **Security and permissions:** UPI IDs are personal data: keep them out of sample names that look real
- **Use as reference:** `transaction_categories`
- **Why it is listed:** No rules design

### ACT-11 Edit a payee rule

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Learned rules → edit
- **Purpose and actions to keep:** Clean name, tags, category
- **Must show:** Clean merchant name, comma-separated tags, category, Save rule, Cancel
- **States:** No category
- **Security and permissions:** None
- **Use as reference:** `edit_transaction`
- **Why it is listed:** Not drawn

### ACT-01 Transactions ledger

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Activity → Transactions
- **Purpose and actions to keep:** Search, filter by type, account, date, tag and sort; select several entries to mark reviewed or delete; AI auto-categorise; add
- **Must show:** Selection bar with count, Mark reviewed, Delete and close; AI categorise button, progress and Stop; "Needs category (n)" filter; tag filter; Split, Receipt and Warranty marks on rows
- **States:** No match, categorising with progress, selection mode, hidden amounts
- **Security and permissions:** AI runs only with consent and a saved key
- **Use as reference:** `activity`, `transaction_history`, `search_filters`
- **Why it is listed:** Ledger, search, filters, empty and loading states are drawn. Selection mode, AI categorising, tag filter, "Needs category" filter and the split, receipt and warranty marks are not

### ACT-06 Add or edit an entry

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Home and Activity → add; entry → Edit
- **Purpose and actions to keep:** Type, amount, payee, account or card, category, method, date, notes; split; card bill payment; refund or reversal linked to the original; pending; receipt; tags; warranty
- **Must show:** Split switch with lines, add, remove and the remaining sum; refund, repayment or reversal type with suggested originals and the net figure; "Pay card bill" on a transfer; pending switch; receipt photo or PDF with preview; tags with suggestions and own tag; warranty length
- **States:** Each field error, splits not adding up, attachment that cannot be encrypted
- **Security and permissions:** Receipts are encrypted on the phone; say so
- **Use as reference:** `record_transaction`, `edit_transaction`
- **Why it is listed:** Basic fields, duplicate warning and errors are drawn. Split lines, refund/reversal link, card bill payment, pending, receipt, tags and warranty are not

### ACT-07 Entry details

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Tap an entry
- **Purpose and actions to keep:** All details; file under a category; open receipt; track as IOU; edit; delete
- **Must show:** Split parts; encrypted receipt thumbnail with Open; warranty days left or expired; tags; linked original, refunded and net cost; Track IOU; Duplicate
- **States:** Uncategorised, split, receipt, warranty running or expired
- **Security and permissions:** None beyond hidden amounts
- **Use as reference:** `transaction_detail`
- **Why it is listed:** Details, source, edit and delete are drawn. Split, receipt, warranty, tags, linked original, net cost and IOU are not

## 7. Payments, loans, goals and credit score

### PLN-09 Pay a card bill

- **Needed:** new design (MISSING, sheet)
- **Opened from:** Card → Pay card bill
- **Purpose and actions to keep:** Choose statement, minimum or full amount; copy it; UPI ID; pay with any UPI app or open CRED, GPay, PhonePe or Paytm; link a payment already made
- **Must show:** Statement, Min due and Full due choices with amounts; editable amount with copy; optional UPI ID with its explanation; Pay via UPI; CRED, GPay, PhonePe, Paytm; "Already paid? Link payment"; errors
- **States:** Invalid amount or UPI ID, no UPI app
- **Security and permissions:** OpenFinance only opens another app. It never moves money and does not know whether payment succeeded
- **Use as reference:** `card_activity_payments`, `record_repayment`
- **Why it is listed:** Stitch has only a "Record bill payment" button and states that the app never starts payments. The handoff to a UPI app is not drawn

### PLN-17 Which payment was this?

- **Needed:** new design (MISSING, sheet)
- **Opened from:** Bill, EMI or card → Link
- **Purpose and actions to keep:** Choose the real bank entry that paid it; choose the EMI number
- **Must show:** Expected amount; EMI number menu for loans; entries with date, account and amount; "amount matches" and "linked" marks; one selected; Link button with the amount; empty state
- **States:** No entries, amount matches, already linked
- **Security and permissions:** Links an existing entry; creates none
- **Use as reference:** `salary_credit_matching`
- **Why it is listed:** salary_credit_matching shows the idea for salary only

### PLN-20 Credit score

- **Needed:** new design (MISSING, sheet)
- **Opened from:** Cards → Credit score
- **Purpose and actions to keep:** Score and band, trend, pay-down simulator, factors, history; log or import PDF; delete
- **Must show:** Score, band, bureau and date; trend; pay-down slider with the new utilisation; factors with Good or Watch; saved history with delete; Log score; Import PDF; no-score state
- **States:** No score, PDF without a score
- **Security and permissions:** Entered by the user or read from a PDF on the phone; no bureau connection
- **Use as reference:** `credit_utilization_analysis`, `financial_health_overview`
- **Why it is listed:** The only mention in the archive is a note that the health score is not a credit score

### PLN-21 Log a credit score

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Credit score → Log score
- **Purpose and actions to keep:** Bureau and score, 300 to 900
- **Must show:** Bureau choice, score 300 to 900, error, Save, Cancel
- **States:** Out of range
- **Security and permissions:** None
- **Use as reference:** `add_edit_card`
- **Why it is listed:** Not drawn

### PLN-15 Goal simulator

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Goal → Odds · Loan
- **Purpose and actions to keep:** Chance of reaching the goal from 1,000 runs; saving compared with a loan
- **Must show:** Two parts. Chance: monthly amount, return, volatility, percent, low, middle and high result, amount for about 85%. Saving or loan: rate, tenure, EMI, interest, difference
- **States:** Hidden amounts
- **Security and permissions:** A simulation, not advice; changes nothing
- **Use as reference:** `goal_details`, `loan_repayment_analysis`
- **Why it is listed:** Not drawn

### PLN-11 Schedule and prepayment simulator

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Loan → Schedule & prepay
- **Purpose and actions to keep:** Extra per month, lump sum, months and interest saved, full schedule
- **Must show:** Extra per month, lump sum, months and interest saved, new end date, principal and interest per EMI; invalid amount
- **States:** Invalid amounts
- **Security and permissions:** Simulation only, records nothing
- **Use as reference:** `repayment_schedule`, `loan_repayment_analysis`
- **Why it is listed:** The schedule is drawn, the simulator is not

### PLN-18 Loan payment history

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Loan → Payment history
- **Purpose and actions to keep:** Paid so far; next, coming, missing match, paid and start; unlink a payment
- **Must show:** Paid so far with progress; groups Next, Coming up, Missing payment match, Paid, How it started; principal and interest; Unlink payment
- **States:** Closed, no linked payment
- **Security and permissions:** Principal and interest stay separate
- **Use as reference:** `repayment_schedule`, `emi_details`
- **Why it is listed:** Paid and coming EMIs are drawn. Missing matches, how the loan started and unlinking are not

### PLN-23 Rename a card EMI

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Card EMI → Rename
- **Purpose and actions to keep:** Name
- **Must show:** Name field, Save, Cancel
- **Security and permissions:** None
- **Use as reference:** `add_edit_loan`
- **Why it is listed:** Not drawn

### PLN-03 Loans and EMIs

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Planning → Loans
- **Purpose and actions to keep:** Outstanding, EMI, interest left, progress; history, edit, simulator, remove
- **Must show:** "Tenure unknown" card with Add loan details; card EMI note that it is billed with the card; From statement or Estimated mark; interest left
- **States:** No loans; EMI found in SMS with unknown tenure; card EMI; verified or estimated balance
- **Security and permissions:** Hidden amounts
- **Use as reference:** `loans_overview`, `loan_details`
- **Why it is listed:** Loans are drawn. The EMI found in SMS that still needs details, and the verified or estimated mark, are not

### PLN-10 Loan form

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Loans → Add or Edit
- **Purpose and actions to keep:** Name, lender, type, principal, EMI or rate, tenure, first month, EMIs paid, due day, verified balance, account
- **Must show:** Loan type; EMI or rate, with the other worked out; first EMI month; EMIs already paid; due day; verified balance; linked account; each error
- **States:** Rate worked out from the EMI; field errors
- **Security and permissions:** None
- **Use as reference:** `add_edit_loan`
- **Why it is listed:** Drawn with principal, name, lender, rate, EMI, tenure and start date. Loan type, EMIs already paid, due day, verified balance, linked account and "leave the rate blank" are missing

## 8. Budgets, bills, cards, calendar and salary

### PLN-01 Budgets

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Planning → Budgets
- **Purpose and actions to keep:** Safe to spend, money set aside in budgets, each budget; add, delete
- **Must show:** Safe to spend with daily amount and days left; money set aside, unassigned or over-assigned; Rollover mark
- **States:** No budgets, near and over the limit, rollover
- **Security and permissions:** Hidden amounts
- **Use as reference:** `budgets_overview`, `planning`
- **Why it is listed:** Budgets and their states are drawn. Safe to spend, unassigned money and rollover are not

### PLN-07 Budget form

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Budgets → New
- **Purpose and actions to keep:** Name, limit, period, category or all, rollover, alert levels
- **Must show:** Name; "All expenses"; rollover switch; alerts at 50, 75, 90 and 100%
- **States:** Field errors
- **Security and permissions:** None
- **Use as reference:** `create_edit_budget`
- **Why it is listed:** Rollover, "All expenses" and four alert levels are missing from the design

### PLN-02 Credit cards

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Planning → Cards
- **Purpose and actions to keep:** Outstanding, limit used, bill, minimum, unbilled, EMIs on the card; pay, set limit, remove
- **Must show:** Unbilled spending; "New bill not received yet"; EMI share of the limit; credit score row
- **States:** No cards, bill not received yet, paid, due soon
- **Security and permissions:** Last four digits only
- **Use as reference:** `credit_cards_overview`, `credit_card_details`
- **Why it is listed:** Cards, EMIs, payments and the empty state are drawn. Unbilled spending, "New bill not received yet" and the credit score entry are not

### PLN-08 Credit card form

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Cards → Add
- **Purpose and actions to keep:** Bank, nickname, last four digits, limit, statement balance, billing and due day
- **Must show:** Optional current statement balance; "never enter the full number or CVV"
- **States:** Field errors
- **Security and permissions:** Last four digits only
- **Use as reference:** `add_edit_card`
- **Why it is listed:** Only the optional statement balance is missing

### PLN-05 Recurring bills

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Planning → Bills
- **Purpose and actions to keep:** Bills this and next month; link a payment, skip, pause, resume, remove; detected subscriptions; price rises
- **Must show:** Totals for this and next month; estimate mark; to confirm; overdue; Link payment; Skip; Detected subscriptions with Track and Ignore; price rise with old and new amount and Dismiss
- **States:** Nothing due, overdue, estimate, to confirm, paused
- **Security and permissions:** A schedule changes no balance
- **Use as reference:** `recurring_payments`
- **Why it is listed:** Bills and paused bills are drawn. Detected subscriptions (Track or Ignore) and price-rise notices are not

### PLN-19 Bill history

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Bill → History
- **Purpose and actions to keep:** Matching payments; skip, pause or resume
- **Must show:** Skip one cycle; resume; paused with history kept; no matching payments
- **States:** No payments
- **Security and permissions:** None
- **Use as reference:** `recurring_payment_details`
- **Why it is listed:** History and pause are drawn; skipping one cycle is not

### PLN-06 Calendar

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Planning → Calendar
- **Purpose and actions to keep:** Month with spending heat and due marks; tap a day for its entries and bills
- **Must show:** Spending heat per day with a legend; bill and salary marks; selected day with its entries and dues
- **States:** No events
- **Security and permissions:** Heat also needs text, not colour alone
- **Use as reference:** `financial_calendar`
- **Why it is listed:** The month and event list are drawn. Spending heat and the day details are not

### PLN-12 Salary record form

- **Needed:** add to an existing design (PARTIAL, sheet)
- **Opened from:** Salary → Add or edit; Career → Add
- **Purpose and actions to keep:** From yearly CTC with fixed share and variable schedule, or from monthly gross; PF, deductions, in-hand
- **Must show:** Start from yearly CTC or monthly gross; fixed share; variable schedule; PF; deductions; in-hand override; live monthly preview; errors
- **States:** Live monthly preview, field errors
- **Security and permissions:** Gross, deductions and net stay separate
- **Use as reference:** `salary_configuration`, `salary_breakdown`
- **Why it is listed:** The Stitch form lists components. Starting from CTC, fixed share and variable pay are not drawn

### SET-05 Provident fund

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Settings → Salary & Income → PF
- **Purpose and actions to keep:** Balance, monthly amount, contributions confirmed by EPFO SMS, withdrawals; missed call
- **Must show:** Missed-call row; contribution confirmed by SMS; less or more than expected; withdrawals list
- **States:** No SMS, less or more than expected, no withdrawals
- **Security and permissions:** Never show a full UAN
- **Use as reference:** `epf_overview`, `epf_contribution_history`, `epf_account_details`
- **Why it is listed:** Balance and history are drawn. The missed call, EPFO SMS as a source and withdrawals are not

## 9. Settings

### SET-01 Settings overview

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Settings tab
- **Purpose and actions to keep:** Google sign-in, search, a row with live status for each of the 13 areas
- **Must show:** Google account row signed in and out; search with no match; rows with live status for Salary, Insurance, Gmail statements, AI, Connected apps, Reminders, Automatic sync, Permissions and About
- **States:** Signed in or out, no search match
- **Security and permissions:** Show the e-mail address only here
- **Use as reference:** `settings`
- **Why it is listed:** Theme, security, backup, import and help are drawn. Google account, search and eight areas (salary, insurance, Gmail, AI, connected apps, reminders, automatic sync, about) are not

### SET-08 Appearance and motion

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Settings → Appearance & Motion
- **Purpose and actions to keep:** System, light or dark; wallpaper colours; haptics; four palettes; font
- **Must show:** Wallpaper colours switch; four palettes shown with name and colours; haptics switch; font choice; inactive palettes while wallpaper colours are on
- **States:** Palette inactive while wallpaper colours are on
- **Security and permissions:** None
- **Use as reference:** `personal_preferences`, `settings`
- **Why it is listed:** Only the theme choice is drawn. Wallpaper colours, palettes, haptics and font are not

### SET-14 Reminders

- **Needed:** new design (MISSING, screen)
- **Opened from:** Settings → Reminders
- **Purpose and actions to keep:** Nine switches, low-balance limit, test notifications
- **Must show:** Nine switches: card bill, EMI, bills, budgets, salary, goals, low balance, insurance, bank charges; low-balance choice with Custom; blocked banner; two test buttons
- **States:** Notifications blocked
- **Security and permissions:** Follow notification privacy
- **Use as reference:** `notification_privacy_settings`, `backup_reminder_settings`
- **Why it is listed:** add_edit_reminder is a single custom reminder and backup_reminder_settings covers backups. No page lists the nine kinds

### SET-30 Low-balance limit

- **Needed:** add to an existing design (MISSING, dialog)
- **Opened from:** Reminders → Custom
- **Purpose and actions to keep:** Amount
- **Must show:** Amount, Save, Cancel; part of SET-14
- **States:** Invalid amount
- **Security and permissions:** None
- **Use as reference:** `add_edit_account`
- **Why it is listed:** Not drawn

### SET-15 Automatic sync

- **Needed:** new design (MISSING, screen)
- **Opened from:** Settings → Automatic sync
- **Purpose and actions to keep:** Gmail, reminders and Drive backup: on or off, time, last result, run now
- **Must show:** What runs by itself; card per task with switch, next run, last result, time and Run now; off, queued, running, not set up
- **States:** Off, next run, queued for Wi-Fi, running, not set up
- **Security and permissions:** None
- **Use as reference:** `automatic_backup_settings`
- **Why it is listed:** automatic_backup_settings covers backups only

### SET-31 Daily run time

- **Needed:** add to an existing design (MISSING, dialog)
- **Opened from:** Automatic sync → time
- **Purpose and actions to keep:** Pick a time
- **Must show:** Material time picker in the app colours; part of SET-15
- **Security and permissions:** None
- **Use as reference:** `automatic_backup_settings`
- **Why it is listed:** Not drawn

### SET-16 Permissions

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Settings → Permissions
- **Purpose and actions to keep:** SMS, notifications, payment-app notifications, Gmail, WhatsApp balance replies; Android settings
- **Must show:** SMS, notifications, payment-app notifications, Gmail, WhatsApp balance replies; each on, off or refused for good; open Android settings
- **States:** Each allowed or not, WhatsApp needs notification access
- **Security and permissions:** Explain before asking. The Google Play build has no SMS row
- **Use as reference:** `permission_status`, `application_permissions_manager`
- **Why it is listed:** The list style is drawn. SMS, payment-app notifications, Gmail and WhatsApp are not

### SET-17 About and version history

- **Needed:** new design (MISSING, screen)
- **Opened from:** Settings → About
- **Purpose and actions to keep:** Version, privacy facts, update check and install, past releases, GitHub
- **Must show:** Version, where data lives, what is read, AI, backups, source; update states Checking, Up to date, Available, Cannot check; list of past releases
- **States:** Checking, up to date, update found, cannot check
- **Security and permissions:** Google Play build points to the store
- **Use as reference:** `data_ownership_overview`
- **Why it is listed:** Stitch shows one version line in Settings

### SET-13 Security and backups

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Settings → Security & Backups
- **Purpose and actions to keep:** PIN, decoy PIN, fingerprint, screenshots; Drive backup now or daily, passphrase, restore; offline backup file and restore
- **Must show:** Decoy PIN row; Google Drive backup: on or off, last backup, Back up now, daily switch, passphrase, Restore, signed out, interrupted
- **States:** No fingerprint enrolled, no PIN, never backed up, signed out
- **Security and permissions:** Passphrase cannot be recovered. The decoy must not reveal itself
- **Use as reference:** `app_lock_preferences`, `backup_restore_overview`, `automatic_backup_settings`
- **Why it is listed:** Lock, screenshots and offline backups are drawn. Google Drive backup and the decoy PIN are not

### SET-24 Set decoy PIN

- **Needed:** add to an existing design (MISSING, dialog)
- **Opened from:** Security → decoy PIN
- **Purpose and actions to keep:** Choose, repeat, remove
- **Must show:** Choose, repeat, must differ from the real PIN, remove; what the decoy opens
- **States:** Same as the real PIN, no app PIN yet
- **Security and permissions:** Keep wording neutral on the lock screen
- **Use as reference:** `create_app_pin`, `confirm_app_pin`
- **Why it is listed:** No decoy design

## 10. Home, accounts, updates and widgets

### HOM-01 Home dashboard

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Home tab
- **Purpose and actions to keep:** Cash, debt and month figures; alerts, bank SMS sync, month change, quick add, accounts carousel, budgets, upcoming bills, goals, recent entries; sample data on first run
- **Must show:** Month arrows; bell with a count; a strip for entries awaiting review; sync in progress; pull to refresh. Decide whether "savings cover X% of debt", net after debt and the Splitup note return
- **States:** Empty/first run, syncing, detections awaiting review, hidden balances, pull to refresh
- **Security and permissions:** Every amount can be hidden
- **Use as reference:** `home`, `home_dark`, `first_run_home_dashboard`
- **Why it is listed:** Stitch has net worth, cash flow, commitments and recent activity. It has no month change, alerts or sync action, safe to spend, budgets, goals, or debt, loan and lent figures

### HOM-02 Financial alerts

- **Needed:** new design (MISSING, sheet)
- **Opened from:** Home → bell
- **Purpose and actions to keep:** List of overdue, over-budget and low-balance alerts
- **Must show:** Title, one row per alert with icon, title, explanation and severity, tap to the related page, all-clear state
- **States:** None: "Everything looks healthy"
- **Security and permissions:** Hide amounts with the rest of the app
- **Use as reference:** `budget_alerts`
- **Why it is listed:** No alert centre in the archive; budget_alerts covers budgets only

### SET-02 Bank accounts

- **Needed:** add to an existing design (PARTIAL, screen)
- **Opened from:** Settings → Accounts & Cards → Bank accounts
- **Purpose and actions to keep:** Balances and where they come from; scan SMS; check balance with the bank, a UPI app or *99#; archive
- **Must show:** Scan SMS and Sync all; where each balance comes from; Check balance with bank, in a UPI app or with *99#; WhatsApp source
- **States:** No accounts, from SMS, set earlier
- **Security and permissions:** Last four digits only. The Google Play build has no SMS actions
- **Use as reference:** `accounts_overview`, `account_details`
- **Why it is listed:** Accounts are drawn. Asking the bank for a balance, UPI app, *99# and the SMS scan are not

### SET-28 Check balance with the bank

- **Needed:** new design (MISSING, dialog)
- **Opened from:** Bank account → refresh
- **Purpose and actions to keep:** Explains WhatsApp, SMS or missed call and checks left, then hands over
- **Must show:** Method used (WhatsApp, SMS or missed call), what happens next, checks left, continue, Cancel
- **States:** Each method
- **Security and permissions:** Costs an SMS or a call
- **Use as reference:** `record_repayment`
- **Why it is listed:** Not drawn

### SET-29 Balance check limit reached

- **Needed:** add to an existing design (MISSING, dialog)
- **Opened from:** Bank account → refresh
- **Purpose and actions to keep:** When the next check is possible
- **Must show:** Why, and when the next check is possible; a state of SET-28
- **Security and permissions:** None
- **Use as reference:** SET-28
- **Why it is listed:** Not drawn

### UPD-01 What's new

- **Needed:** new design (MISSING, sheet)
- **Opened from:** First start after an update
- **Purpose and actions to keep:** Release notes of the versions since the last one; Got it
- **Must show:** "Updated to" version, release name and date, formatted notes that scroll, Got it
- **States:** None on a first install
- **Security and permissions:** None
- **Use as reference:** `restore_complete`
- **Why it is listed:** No update or release-note design

### UPD-02 Update available

- **Needed:** new design (MISSING, sheet)
- **Opened from:** App start when a newer release exists
- **Purpose and actions to keep:** Read notes, download and install, allow installs, or Not now
- **Must show:** Installed and new version, notes, one button that reads Download and install, Allow installing updates, Downloading with percent, Install update or Open release; Not now; error line
- **States:** Downloading with progress, ready to install, failed, no APK
- **Security and permissions:** Direct build only. Android asks before installing
- **Use as reference:** `backup_progress`
- **Why it is listed:** No update design

### WID-01 Balance and debt widget

- **Needed:** new design (MISSING, widget)
- **Opened from:** Android widget picker
- **Purpose and actions to keep:** Available cash, savings against debt, net position; opens the app
- **Must show:** Small and tall size; cash, coverage bar, net, card and loan debt
- **States:** App Lock on: amounts hidden; small and tall sizes
- **Security and permissions:** App Lock on hides figures and shows "tap to view"
- **Use as reference:** `home`
- **Why it is listed:** No widget design

### WID-02 Upcoming bills widget

- **Needed:** new design (MISSING, widget)
- **Opened from:** Android widget picker
- **Purpose and actions to keep:** Next bills with due labels; opens Planning
- **Must show:** Up to a few bills with name, amount and due label; nothing due
- **States:** App Lock on, nothing due, overdue
- **Security and permissions:** As above
- **Use as reference:** `recurring_payments`
- **Why it is listed:** No widget design

### WID-03 This month widget

- **Needed:** new design (MISSING, widget)
- **Opened from:** Android widget picker
- **Purpose and actions to keep:** Spent, income and net this month
- **Must show:** Spent large, income and net below
- **States:** App Lock on
- **Security and permissions:** As above
- **Use as reference:** `cash_flow_overview`
- **Why it is listed:** No widget design

### WID-04 Card due widget

- **Needed:** new design (MISSING, widget)
- **Opened from:** Android widget picker
- **Purpose and actions to keep:** Next card bill and due day
- **Must show:** Card name with last four digits, amount, due label; no bill due
- **States:** App Lock on, no card bill due
- **Security and permissions:** As above
- **Use as reference:** `credit_cards_overview`
- **Why it is listed:** No widget design

## 11. Confirmations

### CNF-03 Remove category

- **Needed:** shared confirmation design (MISSING, dialog)
- **Opened from:** Categories → remove
- **Purpose and actions to keep:** Archive; entries stay
- **Must show:** Archive a category; its entries stay. Title with the item name, one sentence on the effect, the action, Cancel
- **Security and permissions:** Destructive action in the error colour and in words
- **Use as reference:** `delete_confirmation`, `transaction_detail`
- **Why it is listed:** Not drawn

### CNF-04 Remove investment

- **Needed:** shared confirmation design (MISSING, dialog)
- **Opened from:** Net worth → delete
- **Purpose and actions to keep:** Confirm or cancel
- **Must show:** Removes the holding from net worth. Title with the item name, one sentence on the effect, the action, Cancel
- **Security and permissions:** Destructive action in the error colour and in words
- **Use as reference:** `delete_confirmation`, `transaction_detail`
- **Why it is listed:** Not drawn

### CNF-05 Delete chat

- **Needed:** shared confirmation design (MISSING, dialog)
- **Opened from:** Chat history → delete
- **Purpose and actions to keep:** Confirm or cancel
- **Must show:** Removes the chat from the phone. Title with the item name, one sentence on the effect, the action, Cancel
- **Security and permissions:** Destructive action in the error colour and in words
- **Use as reference:** `delete_confirmation`, `transaction_detail`
- **Why it is listed:** Not drawn

### CNF-06 Delete budget

- **Needed:** shared confirmation design (MISSING, dialog)
- **Opened from:** Budget → delete
- **Purpose and actions to keep:** Confirm or cancel
- **Must show:** Entries are not affected. Title with the item name, one sentence on the effect, the action, Cancel
- **Security and permissions:** Destructive action in the error colour and in words
- **Use as reference:** `delete_confirmation`, `transaction_detail`
- **Why it is listed:** budget_details has no delete

### CNF-10 Remove bill

- **Needed:** shared confirmation design (MISSING, dialog)
- **Opened from:** Bill → remove
- **Purpose and actions to keep:** Stop tracking
- **Must show:** Tracking stops; past entries stay. Title with the item name, one sentence on the effect, the action, Cancel
- **Security and permissions:** Destructive action in the error colour and in words
- **Use as reference:** `delete_confirmation`, `transaction_detail`
- **Why it is listed:** The Stitch bill page offers only pause

### CNF-12 Delete salary record

- **Needed:** shared confirmation design (MISSING, dialog)
- **Opened from:** Salary record → delete
- **Purpose and actions to keep:** Confirm or cancel
- **Must show:** Payslips and bank credits stay. Title with the item name, one sentence on the effect, the action, Cancel
- **Security and permissions:** Destructive action in the error colour and in words
- **Use as reference:** `delete_confirmation`, `transaction_detail`
- **Why it is listed:** Not drawn

### CNF-13 Turn off screenshot protection

- **Needed:** shared confirmation design (MISSING, dialog)
- **Opened from:** Security → screenshots
- **Purpose and actions to keep:** What others could then capture
- **Must show:** Warning with Turn off and Keep on. Title with the item name, one sentence on the effect, the action, Cancel
- **Security and permissions:** Destructive action in the error colour and in words
- **Use as reference:** `delete_confirmation`, `transaction_detail`
- **Why it is listed:** sensitive_content_protection has the switch without a warning

### CNF-14 Disconnect an app

- **Needed:** shared confirmation design (MISSING, dialog)
- **Opened from:** Connected app → disconnect
- **Purpose and actions to keep:** What is removed from the phone
- **Must show:** Says what leaves the phone and that nothing changes in the other app. Title with the item name, one sentence on the effect, the action, Cancel
- **Security and permissions:** Destructive action in the error colour and in words
- **Use as reference:** `delete_confirmation`, `transaction_detail`
- **Why it is listed:** Not drawn
