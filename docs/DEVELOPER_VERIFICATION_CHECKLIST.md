# Android developer verification: checklist

Google's pages as of 2027-01-01. **Nothing has been registered.** Every step that creates an account, shows an identity document, pays or accepts terms is the owner's.

## What it changes

- Started on 30 September 2026 in Brazil, Indonesia, Singapore and Thailand, for selected stores. It begins worldwide in January 2027 with seven stores, Google Play among them, and is to cover every country and every source during 2027. Google gives no date for India or for APKs from a web page.
- It applies to certified phones with Android 8 and later. Phones without Google services and installs with `adb` are not affected.
- An unregistered APK can then be installed or **updated** only by people who have turned on Google's advanced flow once, which takes a day of waiting.

## Which console

| Distribution | Registered by |
|---|---|
| Google Play build | Play Console, automatically when the app is created there |
| Direct APK | By hand: Play Console → Android developer verification → Register package name. Its certificates are not Play's, so the automatic registration doesn't cover them |

One Play Console account can do both. The separate Android Developer Console is for developers without Play. **Use one of them, not both.** Since a Play entry is planned: Play Console.

A limited account, free and without identity papers, is not suitable: it allows 50 devices.

## Needed from the owner

| | Who |
|---|---|
| Decide: person or organisation. An organisation also needs a D-U-N-S number, which can take up to 28 days, and a verified website | Owner |
| Google account to own the apps for good, with 2-step verification. Not the test account | Owner |
| Government photo ID and proof of address. Name and address must match the payments profile | Owner |
| Private e-mail address and phone number, confirmed by a code | Owner |
| Fee of 25 US dollars, once | Owner |
| Application ID `com.aistudio.openfinance.k7m9xp`: **confirmed by the owner on 2027-01-01.** It can never be changed or used again | Done |
| Decide which name, address and e-mail address the store shows in public | Owner |

Don't send documents, codes or passwords to the agent.

## Steps

| # | Step | Who | State |
|---|---|---|---|
| 1 | Back up the present signing key and test the copy | Owner | Open |
| 2 | Create the account and verify the identity | Owner | Open |
| 3 | Register package name: enter the ID and the present certificate | Owner | Ready, value below |
| 4 | Prove the key. Google shows a short text. `scripts/ownership-proof.sh snippet.txt proof.apk` builds the APK with it, signs it like every local build with the present key, checks it, and removes the text again. The APK is uploaded there | Agent builds from the text the owner gives; owner uploads | Ready |
| 5 | Wait for "Registered" | Google | Open |
| 6 | Add the new certificate when the production key exists | Owner | Waits for the key |
| 7 | Create the Play app and check that its package name is linked | Owner | Waits, see [PLAY_STORE_DRAFT.md](PLAY_STORE_DRAFT.md) |
| 8 | Install the direct APK from a browser on a normal phone | Owner | NOT TESTED |

The text in step 4 isn't secret, but it belongs to the account. The file stays out of Git and out of released builds unless Google asks for it there.

**Order matters: 3 before 7.** If several keys use one package name, the key with more than half of the known installs comes first, else any key with 50 or more. All known direct installs carry the present key. Registering it first secures the name before a second key appears.

## Certificate to register now

```
Package name  com.aistudio.openfinance.k7m9xp
SHA-256       27:08:9C:67:ED:CE:2A:26:87:AC:02:C8:82:4A:A5:89:1B:54:C3:69:F4:5E:02:D7:B4:FB:90:9A:8D:CB:EA:F9
```

Read from the published v1.0.52, so it is public already.

## Unknown

- Whether Google accepts a certificate named "Android Debug". The key is not shared with anyone, but the name may be refused. If it is: ask for a review, and until then v1.0.52 users depend on the rotated build.
- How many installs Google counts for the key. GitHub shows 104 downloads in all.

## Sources

[Overview](https://developer.android.com/developer-verification/guides) · [Play Console](https://developer.android.com/developer-verification/guides/google-play-console) · [Android Developer Console and name rules](https://developer.android.com/developer-verification/guides/android-developer-console) · [Open source apps](https://developer.android.com/developer-verification/guides/open-source-app-registration) · [Documents](https://developer.android.com/developer-verification/guides/full-distribution) · [Questions](https://developer.android.com/developer-verification/guides/faq) · [Time line](https://developer.android.com/developer-verification/guides/distributor-resources)
