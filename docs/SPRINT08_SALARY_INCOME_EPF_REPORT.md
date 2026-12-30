# Sprint 8: Salary, Income, Payslips and EPF/EPS

Date: 2026-12-31. Branch `stitch_revamp`, debug build, Android emulator 1080×2400. Sample data only.

## Result

28 Stitch screens are built. 27 were checked on the emulator, 22 of them in light and dark. One, salary credit matching, is covered by a unit test but was not seen on the emulator because the sample data has no matching credit. "Checked" means same structure, type and colours, with the differences listed; it is not pixel parity.

Tests: 259 passed before the work and 281 pass after it. The debug build succeeds.

## Screens

Screenshots are in [stitch_audit/sprint8_salary](stitch_audit/sprint8_salary/). All paths start at Settings → Salary & Income. The shortcuts from Insights and Planning still open it.

| Stitch screen | Compose | Path | Light | Dark | Screenshots | Differences |
|---|---|---|---|---|---|---|
| `salary_overview` | SalaryPages.kt (SalaryOverviewPage) | Settings → Salary & Income | Yes | Yes | overview_light.png, overview_dark.png | Extra rows for structure, revisions and annual summary; status names come from the reconciliation engine |
| `salary_breakdown` | SalaryPages.kt (SalaryStructurePage) | Salary → Salary structure & CTC | Yes | Yes | structure_light.png, structure_dark.png | EPS shown apart from employer EPF; one-time pay and a growth estimate added; archive and delete added |
| `salary_history` | SalaryPages.kt (SalaryHistoryPage) | Salary → Salary history | Yes | Yes | history_light.png, history_dark.png | Year tabs appear only for years with records |
| `monthly_salary_details` | SalaryPages.kt (SalaryMonthPage) | Salary → Monthly salary details | Yes | Yes | month_light.png, month_dark.png | Component lines come from the salary setup and say so; payslips do not store them |
| `salary_comparison` | SalaryPages.kt (ComparePage) | Salary → Compare months | Yes | Yes | compare_light.png, compare_dark.png | Months are chosen from lists; EPF and EPS compared separately |
| `salary_configuration` | SalaryForms.kt (SalaryFormSheet) | Salary → Configure | Yes | No | salary_form_components.png | Free list of components instead of six fixed boxes; monthly and yearly CTC entry kept. No salary account field: the data model has none |
| `income_sources` | IncomePages.kt (IncomePage) | Salary → Income sources | Yes | Yes | income_light.png, income_dark.png | One list instead of recurring and other; expected, partial, overdue and received entries added |
| `add_edit_income_source` | SalaryForms.kt (IncomeSourceForm) | Income sources → Add, or source → Edit | Yes | No | income_source_form.png | Nine income types and four frequencies in lists instead of tiles; there is no one-time frequency in the data model |
| `additional_income_details` | IncomePages.kt (IncomeSourcePage) | Income sources → source | Yes | Yes | source_light.png, source_dark.png | No TDS line: not stored, and tax is out of scope |
| `annual_financial_summary` | IncomePages.kt (AnnualPage) | Salary → Annual summary | Yes | Yes | annual_light.png, annual_dark.png | Month list added; employee EPF, employer EPF and EPS listed separately |
| `income_analytics` | IncomePages.kt (IncomeAnalyticsPage) | Income sources → Income analytics | Yes | Yes | analytics_light.png, analytics_dark.png | Six-month list added; no Savings link |
| `payslips_overview` | PayslipPages.kt (PayslipsPage) | Salary → Payslips & documents | Yes | Yes | payslips_light.png, payslips_dark.png | Several missing months can show; manual entry added |
| `payslip_library` | PayslipPages.kt (PayslipLibraryPage) | Payslips → Full library | Yes | Yes | library_light.png, library_dark.png | No file size |
| `payslip_details` | PayslipPages.kt (PayslipPage) | Payslips → payslip | Yes | Yes | payslip_light.png, payslip_dark.png | Totals only: payslip earning lines, employee ID and PAN are not read or stored |
| `payslip_comparison` | SalaryPages.kt (ComparePage, payslips only) | Payslips → Compare payslips | Yes | Yes | payslipcompare_light.png, payslipcompare_dark.png | Compares stored totals; no HRA or TDS lines |
| `payslip_discovery` | PayslipPages.kt (PayslipDiscoveryPage) | Payslips → Find in Google Drive | Yes | Yes | discover_light.png, discover_dark.png | No Gmail source: the app does not read payslips from Gmail |
| `import_payslip` | SalaryForms.kt (PayslipForm) | Payslips → Import a PDF | Yes | No | payslip_import_form.png | Opens after the system file picker; figures can be edited before saving; password step added |
| `payslip_document_preview` | PayslipPages.kt (PayslipPreview) | Payslip → Open document | Yes | No | payslip_preview.png | Shows the real PDF pages, not a redrawn payslip; password-protected PDFs open only outside the app |
| `salary_reconciliation` | ReconciliationPages.kt (ReconciliationPage) | Salary → Salary reconciliation | Yes | Yes | reconcile_light.png, reconcile_dark.png | none found |
| `salary_credit_matching` | ReconciliationPages.kt (MatchPage, suggestions) | Reconciliation → month → Could one of these be it? | No | No | none | Section of the match page; no match percentage, the reason is written out. Not seen on the emulator: the sample data has no such credit. Covered by a unit test |
| `reconciliation_details` | ReconciliationPages.kt (MatchPage) | Reconciliation → month | Yes | Yes | match_light.png, match_dark.png | “Mark difference as checked” instead of confirm and reject; needs a saved payslip |
| `reconciliation_history` | ReconciliationPages.kt (ReconciliationLogPage) | Reconciliation → History | Yes | Yes | log_light.png, log_dark.png | Grouped by financial year; no date of matching, since it is not stored |
| `epf_overview` | EpfPages.kt (EpfPage) | Salary → Provident fund | Yes | Yes | epf_light.png, epf_dark.png | EPS never added to the balance; missing months shown |
| `epf_account_details` | EpfPages.kt (EpfAccountPage) | Provident fund → EPF account details | Yes | Yes | epfaccount_light.png, epfaccount_dark.png | No member ID; EPFO SMS balance, missed call and withdrawals kept here |
| `epf_contribution_history` | EpfPages.kt (EpfHistoryPage) | Provident fund → Contribution history | Yes | Yes | epfhistory_light.png, epfhistory_dark.png | No combined monthly amount: the three parts are never added together |
| `epf_contribution_details` | EpfPages.kt (EpfMonthPage) | Contribution history → month | Yes | Yes | epfmonth_light.png, epfmonth_dark.png | No total of all parts; edit, delete and note added; no document link |
| `annual_pf_summary` | EpfPages.kt (EpfAnnualPage) | Provident fund → Annual PF summary | Yes | Yes | epfannual_light.png, epfannual_dark.png | Withdrawals, missing months and EPS added; closing balance is on the overview |
| `add_edit_pf_information` | SalaryForms.kt (PfAccountForm) | Provident fund → Edit | Yes | No | pf_form.png | Balance date added; saved digits are never shown again |

## Financial year

- `FinancialYear` covers 1 April to 31 March and works on the phone's local date.
- Annual income, payslip totals, salary history, reconciliation counts and EPF/EPS totals use it.
- The old calendar-year functions remain in the engines, and their tests are unchanged.
- "Year in Review" and its PDF in Insights stay on the calendar year, because they review a calendar year.
- Cash counts in the month it arrived; payslips and EPF in the month worked. A March salary paid in April is therefore in the next year's cash but this year's payslips. The annual page says so.
- No stored record changed. Years without records are not shown.

## PF opening balance and UAN digits

- New table `pf_accounts`; rules are in [EPF_EPS_SPEC.md](EPF_EPS_SPEC.md).
- The balance shown is worked out on the PF page only. Net worth still uses the EPF entry under Investments, as before, so nothing is counted twice.
- UAN digits: exactly four or none, masked, excluded from plain exports, the sync outbox and `toString`. A search of the emulator log for the test digits found nothing.

## Database and backups

- Forward-only migration 9 → 10; schema snapshot `10.json` added. The existing encrypted v9 database on the emulator upgraded in place.
- `.ofbak` and other encrypted backups carry the new fields. The backup format number is unchanged and the fields are optional.
- Tested: replace, merge, backups without the fields, and a plain export, which has no digits and does not erase the ones stored.
- The restore preview now also counts income, payslips and EPF months.

## Defects fixed

| Defect | Fix |
|---|---|
| Editing a payslip, income or EPF amount dropped the paise | Every form uses exact paise |
| Payslip and EPFO SMS amounts were read through floating point and could lose a paisa | Read as exact decimals |
| Changing only the employer name could recalculate the CTC | Stored yearly figures change only when pay changes |
| Interest, dividends, rent, reimbursements and other income used categories that did not exist | See [INCOME_ENGINE_SPEC.md](INCOME_ENGINE_SPEC.md) |
| One bank entry could be linked to two expected payments | Refused |
| A new income source silently took the first account | The user chooses it |
| A file that is not a PDF could be stored as a payslip | Refused with the reason; nothing is left behind |
| Month grouping kept the time zone the app started in | Uses the current one |
| Amounts broke mid-number at large text sizes | Label and value stack from 140% on, in all screens that use these rows |

## Financial rules checked

| Rule | Check |
|---|---|
| Gross, deductions and net stay separate | Separate rows and fields; emulator |
| A salary setup creates no income entry | UI test |
| Employee EPF, employer EPF and EPS are never added together | UI and unit tests |
| Expected income becomes received only by the user | Existing engine test |
| A partial payment keeps the rest due | UI test |
| Reconciliation adds nothing; a bank credit is linked, not repeated | UI test |
| One-time pay is not monthly | Unit test |
| A revision leaves the earlier record unchanged | UI test |
| Opening balance is not a contribution | Unit test |

"Mark difference as checked" writes a note on the payslip record, tied to the exact difference. If the figures change, the month returns for review.

## Accessibility

| Check | Result |
|---|---|
| On-screen keyboard | EPF form checked: fields scroll above the keyboard, Save stays reachable |
| Text at 175% | Overview, reconciliation, PF, EPF form and salary form checked; broken amounts fixed. Bottom navigation labels are cut off |
| Contrast | Lowest 5.6:1 for text, both themes |
| Touch size | No control under 48 dp on the overview, payslips and PF pages or the salary and PF forms |
| Labels | No unlabelled control on those pages |
| Tablet, 2560×1600 | Two panes work. Forms use the full width |
| TalkBack | Not run with speech |

## Open

- TalkBack speech, focus order by listening, and the keyboard on the other forms.
- Google Drive payslips need a signed-in account and were not run.
- A credit is matched to the month before it arrives. Employers who pay within the same month, such as on the 25th, appear one month early. This is existing behaviour and was not changed.
- A payment made in several parts keeps a link to the last bank entry only.
- Bottom navigation labels at large text sizes.
- Release checks are tracked separately in [SPRINT07_RELEASE_READINESS.md](SPRINT07_RELEASE_READINESS.md). This milestone does not make the app ready for release.
