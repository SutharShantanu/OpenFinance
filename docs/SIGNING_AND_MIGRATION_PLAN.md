# Signing and distribution plan

2027-01-01. **Strategy conditionally approved by the owner.** The key itself is not approved yet. No production key exists, and nothing here has been set up. Evidence for the update rules: [SIGNING_ROTATION_REHEARSAL.md](SIGNING_ROTATION_REHEARSAL.md).

## The two paths

| | Direct APK | Google Play |
|---|---|---|
| Build | `release` | `play`: no SMS access, no in-app updater |
| Updates from | GitHub, inside the app | Google Play |
| Signed with | Old key **and** new key, joined by a lineage | New key only |
| What a phone checks | Android 7 to 12: old key. Android 13 and later: new key | New key. Android 17 and later: a hybrid pair instead, **if** Play adds one |
| Application ID | `com.aistudio.openfinance.k7m9xp` | The same |

A phone accepts an update only when the application ID matches, the certificate matches or is joined by a valid lineage, and the version code is not lower. Changing the channel is therefore a migration, not an update.

## The six questions

**1. Which certificate signs the direct APK?**
Both. The present key (certificate SHA-256 `27089c67…dcbeaf9`) stays the signer for Android 7 to 12. The new production key signs for Android 13 and later. The lineage file proves that the old key approved the new one. Every later direct APK needs both keys and the lineage, for as long as Android 7 to 12 is supported.

**2. Which certificate signs the APKs that Play delivers?**
The new production key, handed to Play App Signing as our own key. It must not be a key Google generates: then no direct user on any Android version could ever change to Play without a reinstall. Uploads are signed with a separate upload key, which Google can reset.

**Hybrid signing for Android 17.** For a new app Play turns on hybrid signing with keys that Google generates. That default must be changed: Play Console → App signing → **Change key**, before the first open test or production release. Google's pages don't say whether Play adds a hybrid pair on top of a key we provide. The [rehearsal](SIGNING_ROTATION_REHEARSAL.md#quantum-ready-hybrid-signing-on-android-17) covers both cases:

| Play signs | Direct to Play | Play back to direct |
|---|---|---|
| With our key only | In place, Android 13 and later | In place, Android 13 and later |
| With our key, plus a hybrid pair that descends from it | The same | Android 13 to 16 in place. **Android 17: reinstall with backup** |
| With Google's keys, hybrid or not | Never | Never |

So: provide our key, read in the console what Android 17 will get, and **don't ask for a hybrid upgrade** until the direct channel is given up or Google offers the rollback right. The direct APK stays classical. Its own hybrid pair would work, but adds two keys to guard and no benefit for users now.

**3. Can direct users update normally in the direct channel?**
Yes, on every version tested from Android 7 to 17, with data kept. Android 9 and 10: people with v1.0.52 or older must download this one update in the browser, because the updater in those versions refuses every file there.

**4. What happens when a direct user wants to move to Play?**

| Installed | Android 7 to 12 | Android 13 and later |
|---|---|---|
| v1.0.52 or older | Reinstall with backup | First the rotated direct version, then Play can update it. Or reinstall with backup |
| Rotated direct version | Reinstall with backup | Play can update it in place |

"Play can update it" was shown with the package installer and our throwaway keys. That the Play Store app itself offers the update to such an install is **NOT TESTED**; it needs a store entry. The move to Play also takes away bank SMS and the in-app updater. Entries that came from SMS stay.

**5. Can an encrypted backup carry everything into the Play installation?**
Records and documents, yes. Tested with throwaway keys on Android 16: the Play build over the direct one was refused; then backup in the direct app, uninstall, Play build, restore. 71 records, 1,113 fields equal, the payslip PDF identical by hash, the receipt present.

| Carried in `.ofbak` | Not carried, set up again |
|---|---|
| All records: accounts, cards, loans, entries, splits, budgets, goals, bills, salary, income, payslip records, PF, investments, money lent | App PIN, decoy PIN, fingerprint |
| Payslip PDFs that were imported, and receipts | PDFs found in Google Drive: read again after connecting Drive |
| Category rules, insurance policies, tax inputs | Google and Splitup connections, AI keys, passphrases |
| | Android permissions, backup folder and schedule, widgets |
| | The records of the decoy profile. Open it with the decoy PIN and back it up separately |

The **Google Drive backup is not enough** for this move: it holds the records without the documents. The guide below uses a file.

**6. What if a signing key is lost?**

| Lost | Effect | Recovery |
|---|---|---|
| Old key, before the rotation | No lineage can be made. Every direct install is stranded | None for updates. Publish under the new key, tell users to back up and reinstall. **This is why the backup of the present key comes first** |
| Old key, after the rotation | The next direct APK can't be signed for Android 7 to 12. Android 13 and later go on with the new key | Keep the last APK for those versions, or reinstall with backup |
| New key, held by us | Direct updates end for Android 13 and later. Play goes on, because Google has its copy | There is no download of the key from Play. Direct users on Android 13 and later can move to Play in place; others reinstall |
| Lineage file | It can be made again from the two keys | Run `apksigner rotate` again |
| Upload key | No user notices | Create a new one and request a reset in Play Console |
| A key is stolen | Someone could sign an update that phones accept | Direct: rotate to another key for Android 13 and later and warn users. Play: request a key upgrade |

Developer verification adds one thing: a lost key can't be registered, so unregistered builds signed with it stop installing on normal phones.

## Keeping the keys

For each of the old key, the new key and the lineage:

1. Two encrypted copies on two media, in two places, neither on the development machine nor in a cloud that the same Google account opens.
2. Passwords in a password manager, and once on paper, apart from the media.
3. Test each copy when it is made: list the certificate and compare the SHA-256 with the value noted here. Repeat once a year.
4. The CI secret is a working copy, not a backup. It can't be read back.

## Guide for a user who changes to Play

1. Update the direct app to the newest version first.
2. Settings → Backup & data → Create backup now. Include everything, choose a folder outside the app such as Downloads, and write down the passphrase. **Without it the backup is lost.**
3. Check that the app says "Backup saved and checked", and note the number of records.
4. With a decoy profile: open it and repeat steps 2 and 3.
5. Uninstall. This deletes all data of the app, its documents and its database key.
6. Install from Google Play. Choose "Restore or import existing data", open the file, enter the passphrase, choose **Replace**.
7. Compare the number of records, one balance, one payslip and one receipt.
8. Set the PIN and permissions, and connect Google again. Delete the file when everything is right, or keep it in a safe place.

The same steps work in the other direction.

## Order

1. Owner's backup of the present key is made and tested.
2. Register the package name for developer verification with the present certificate.
3. Owner approves the key. Create the production key and the upload key offline, back both up, make the lineage, and add the new certificate to the registration.
4. Add the new certificates to the Google sign-in project, or Gmail and Drive fail in those builds. With hybrid signing these are three for Play, not one.
5. Change the release workflow to sign with both keys and the lineage, and check the result with `apksigner verify`. The workflow stops on purpose until then.
6. Repeat the rehearsal once with the real keys on test devices, unpublished.
7. Only then publish the direct APK. Play follows after its closed test.

## Decisions for the owner

| | Recommended |
|---|---|
| New key from Android 13 (default) or from Android 9 | Android 13. The other can't be undone |
| Our key for Play, or Google's | Ours |
| One application ID for both channels | Yes. A second ID would allow both apps side by side, but then nobody can change in place, and it needs its own Google sign-in and registration |
| When to create the key | After the present key is backed up and the package name is registered with it |

The owner agreed on 2027-01-01 to one application ID for both channels, the new key shared with Play, a separate upload key, and the old key and lineage kept for good.
