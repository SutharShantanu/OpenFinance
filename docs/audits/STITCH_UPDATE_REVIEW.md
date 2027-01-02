# Review of the updated Stitch archive

*2027-01-03. `stitch_openfinance_android_redesign.zip`, 224 folders. It replaces the archive of 2026-12-29 with 204.*

**The update can replace the old archive: nothing was lost.** It draws 10 of the 39 missing designs. None of the 10 covers every existing function yet, so they are a base to extend, not pages to build as they are.

## What changed

| | Count |
|---|---:|
| Earlier designs kept | 204 |
| Of these, changed | 4 |
| New app screens | 10 |
| New explorations of the header and Home | 10 |
| Earlier designs missing | 0 |

`backup_portability_states` now has a picture, so every folder has one. The design system is unchanged.

## New screens against the requirements

"Missing" lists functions the app has today. "Extra" lists what the design shows but the app doesn't have; building it would be a new feature.

| ID | Folder | Missing | Extra or wrong |
|---|---|---|---|
| AIC-01 | `aic_01_ai_chat` | Attachments (camera, photos, files, Splitup balances); proposed change with Apply and Dismiss; copy, retry, edit, delete; empty, no-key, thinking and failed states; "Estimate, verify key numbers" | Change list with a source line and a link. Header says "masked context" |
| AIC-02 | `aic_02_chat_history` | Empty and no-match states, selected chat | "Included in backups" is wrong: chats aren't backed up |
| SET-09 | `set_09_ai_assistant_settings` | OpenRouter and Groq, order of keys, off state, consent | "On-device summary" provider; switches for masking and for salary, tax and EPF |
| SET-18 | `set_18_ai_keys_sharing` | OpenAI, Anthropic, OpenRouter and Groq keys; first choice and fallback; replace and remove; consent; the three sharing switches; wipe all keys | "Verify" button. The list of what is never sent doesn't fit attachments, which go to the provider as they are |
| INS-04 | `ins_04_tax_planner` | Deductions against their caps, 87A rebate, estimate note, no-salary state | TDS paid and remaining, slab table. The sample tax doesn't follow from its own slabs |
| INS-09 | `ins_09_tax_inputs` | Regime choice, 24(b) home loan interest, senior citizen, "blank uses salary" | HRA and TDS fields |
| INS-05 | `ins_05_career_ctc_epfo` | Where each rupee goes, bank credit against CTC chart, passbook entries and import, 1, 5 and 10-year estimates, CTC projection, no-data state | None. It shows eight UAN digits; the app keeps four |
| INS-08 | `ins_08_savings_interest_rate` | Error state | Payout cycle, interest earned this year, next credit |
| SET-06 | `set_06_insurance_vault` | PDF import, edit and delete, helpline call, covered members, exclusions, empty state | 80D amount. It adds life, health and motor cover together; the app totals health cover only |
| SET-34 | `set_34_insurance_policy_form` | Super top-up and other types, helpline, members, exclusions, error and "read from PDF" states | Nominee, home policy |

## Changed screens

| Folder | Change | Meets the open requirement? |
|---|---|---|
| `add_edit_pf_information` | VPF amount and a wage cap switch | No. Both are new features; rate, own and employer amounts are still missing |
| `cash_flow_overview` | 6M range, share saved | No. The year in review is still missing |
| `net_worth_overview` | Holdings with a yearly return | No. Interest estimates, maturity and forecast are still missing; the app has no XIRR |
| `spending_overview` | Share of budget | No. The payment-method mix is still missing |

## Header and Home explorations

Six headers and three Home layouts, with a comparison page that recommends header 5, "Premium Dashboard". They are alternatives: at most one can be used. None of them shows the restored "Savings and debt" section, the month arrows or the AI button, and only header 4 has the alert bell. Nothing is chosen yet.

## What is still to be designed

| | Required | Drawn, needs additions | Not started |
|---|---:|---:|---:|
| New designs | 39 | 10 | 29 |
| Additions to existing designs | 33 | 0 | 33 |
| Shared confirmation design, used 8 times | 1 | 0 | 1 |

Packages 1 to 3 of [the requirements](MISSING_STITCH_DESIGN_REQUIREMENTS.md) are begun; 4 to 11 are open.

## Prompt to correct the ten screens

```text
Update these existing screens. Keep their layout and the OpenFinance design system. Draw light and dark.
Show only functions listed here or already correct on the screen. Add no new features.

aic_01_ai_chat: add a + menu (Camera, Photos, Files, Splitup balances) and an attachment chip; a proposed change with Apply and Dismiss; copy, retry, edit and delete on a message; "Estimate, verify key numbers" and the model name under each answer. Add states: no API key, empty with four suggestions, thinking, failed. Replace "masked context" with the provider name.
aic_02_chat_history: add empty and no-match states. Replace the last note with "Chats stay on this phone and are not part of backups."
set_09_ai_assistant_settings: providers are Google Gemini, OpenAI, Anthropic Claude, OpenRouter, Groq and Custom. Show Off, and On with provider and number of fallback keys. Remove "On-device summary" and the masking and salary switches.
set_18_ai_keys_sharing: one row per provider above with No key, Asked first or Fallback; add, replace and remove a key; address only for Custom; a required consent; switches for category totals, budgets and goals, card and loan debt; "Turn off and wipe all keys". Remove Verify. Say that attached files are sent to the provider as they are.
ins_04_tax_planner: add each deduction against its cap, the 87A rebate, "An estimate, not tax advice" and a state without salary. Remove TDS, remaining tax and HRA. Make the sample sums correct.
ins_09_tax_inputs: fields are regime, yearly income override (blank uses salary), 80C, 80CCD(1B), 80D, 24(b) home loan interest and a senior citizen switch. Remove HRA and TDS.
ins_05_career_ctc_epfo: add a split of each rupee of CTC, a chart of bank credit against CTC, passbook entries with import, 1, 5 and 10-year EPF estimates, a 5-year CTC projection and a no-data state. Show only the last four UAN digits.
ins_08_savings_interest_rate: keep the yearly rate, estimated interest, Save and Cancel, and add an error state. Remove payout cycle, interest earned and next credit.
set_06_insurance_vault: total health cover only. Add Import PDF, edit, delete, Call helpline, covered members, exclusions and an empty state. Remove the 80D amount.
set_34_insurance_policy_form: types are Health, Super top-up, Term life, Motor and Other. Add helpline, covered members, exclusions, error messages and "Check the details read from the PDF". Remove Nominee and Home.
```
