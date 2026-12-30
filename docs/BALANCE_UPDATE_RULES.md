# How bank messages change account balances

One set of rules decides this for the SMS scan, WhatsApp balance replies and one-tap approval: `domain/engine/AccountMatcher.kt`.

## Matching

| Situation | Result |
|---|---|
| Same bank, same digits | Match |
| Different bank, same digits | No match. The other bank gets its own account |
| Same bank, only the last three of four digits agree | No match |
| Message shows three digits and two accounts at that bank fit | No change to either |
| Account has digits but no bank name | Never matched. The form asks for the bank when digits are entered |
| Duplicate rows that SMS created for one account | Merged, and the history is kept |
| Two accounts the user typed in | Never merged |

One bank's UPI app can report a payment from another bank's account. Such an entry can be filed to an account found through SMS, never to one the user typed in. It never carries a balance.

## Which balance wins

The newest one. "Newest" compares the time of the bank message with the time the balance was typed in or corrected.

- A message older than the typed or corrected balance is ignored, even when it is read later.
- Older entries found by a later scan are filed but don't shift that balance.
- With **Update balance from bank messages** off, the balance never follows bank messages. Entries are still filed and move it.
- Correcting a balance adds a dated entry; it never rewrites earlier ones.

The account page shows the source and time: "Entered by you", "Corrected by you", "Kept manual since" or "From a bank message".

## Checks

`AccountBalanceSourceTest` covers accounts typed in by hand and accounts found through SMS. On the emulator (2026-12-30), an SBI message for digits 4821 left the HDFC account ending 4821 unchanged, an HDFC message updated it, and a third HDFC message was ignored after switching updates off.

## Known limits

- The time of the last bank message is kept in app settings, not in the database, so it is missing after a restore on a new device. The typed or corrected time is in the database and still protects those balances.
- CSV rows approved by the user do change the balance, whatever their date.
