# Signing key rotation: rehearsal with throwaway keys

2027-01-01. No real key was opened, copied, changed or created for this. Three disposable keys signed copies of the released v1.0.52 and of `1.0.53-rc4` on the development machine. They are of no use for anything else.

## Builds

| Name here | App | Signed with |
|---|---|---|
| **v1.0.52** | v1.0.52, code 2052 | Old key |
| **Old** | RC4, code 2053 | Old key only, as today |
| **Rotated 13+** | RC4 | Old and new key with lineage, `apksigner` default: new key from Android 13, old key below |
| **Rotated 9+** | RC4 | The same with `--rotation-min-sdk-version 28`: new key from Android 9, old key below |
| **New** | RC4 | New key only. This is what Google Play delivers if it holds our new key |
| **Foreign** | RC4 | A key without any link. This is what Google Play delivers if Google generates the key |

Each step ran on a fresh emulator with `adb install -r`. A file placed in the app's private storage showed whether data survived. Android 8.1 stands for 8, 12 for 12L, and 13 and 16 for 13 to 16; 8.0, 11, 12L, 14 and 15 were not run.

## Results

`OK` updates and keeps the data. `no` is refused with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`; the installed app and its data stay as they were.

| Installed → new build | 7.0 | 8.1 | 9 | 10 | 12 | 13 | 16 | 17 |
|---|---|---|---|---|---|---|---|---|
| Fresh install of each build | OK | OK | OK | OK | OK | OK | OK | OK |
| v1.0.52 → Old | OK | OK | OK | OK | OK | OK | OK | OK |
| **v1.0.52 → Rotated 13+** | OK | OK | OK | OK | OK | OK | OK | OK |
| **v1.0.52 → Rotated 9+** | OK | OK | OK | OK | OK | OK | OK | OK |
| v1.0.52 → New (straight to Play, our key) | no | no | no | no | no | no | no | no |
| v1.0.52 → Foreign (straight to Play, Google's key) | no | no | no | no | no | no | no | no |
| Rotated 13+ → Old | OK | OK | OK | OK | OK | no | no | no |
| Rotated 9+ → Old | OK | OK | no | no | no | no | no | no |
| **Rotated 13+ → New** (direct to Play) | no | no | no | no | no | OK | OK | OK |
| **Rotated 9+ → New** (direct to Play) | no | no | OK | OK | OK | OK | OK | OK |
| New → Rotated 13+ (Play to direct) | no | no | no | no | no | OK | OK | OK |
| New → Rotated 9+ (Play to direct) | no | no | OK | OK | OK | OK | OK | OK |
| New → Old | no | no | no | no | no | no | no | no |
| Rotated 13+ → Rotated 9+ | OK | OK | OK | OK | OK | OK | OK | OK |
| Rotated 9+ → Rotated 13+ | OK | OK | **no** | **no** | **no** | OK | OK | OK |
| Older version over newer, right key | refused | refused | refused | refused | refused | refused | refused | refused |

The last row ends with `INSTALL_FAILED_VERSION_DOWNGRADE` in every case.

On Android 17 the step New → Rotated 13+ was interrupted by a restart of the emulator in the first run. It was repeated twice on a new emulator and passed both times, with data kept. On Android 7.0 two steps timed out in the first run and were repeated on a new emulator with the result shown.

## Quantum-ready hybrid signing on Android 17

Added later the same day. Google Play signs **new apps by default** with a hybrid pair for Android 17 and later: a classical key and an ML-DSA-65 key, joined in APK signature scheme v3.2, both separate from the key for older versions. Three throwaway builds of RC8 imitate what Play could deliver, made with `apksigner` 37 and disposable ML-DSA-65 keys.

| Name here | Android 7 to 16 | Android 17 |
|---|---|---|
| **New + hybrid** | New key | Hybrid pair, with the new key as its ancestor |
| **New + hybrid, way back open** | New key | The same, and the ancestor keeps the right to roll back |
| **Foreign + hybrid** | Google's key | Hybrid pair without any link to ours. **This is Play's default** |

| Installed → new build | 16 | 17 |
|---|---|---|
| v1.0.52 → New + hybrid | no | not completed |
| v1.0.52 or rotated direct → Foreign + hybrid | no | no |
| **Rotated 13+ → New + hybrid** (direct to Play) | OK | OK |
| New → New + hybrid | OK | OK |
| **New + hybrid → Rotated 13+** (Play to direct) | OK | **no** |
| New + hybrid → New | OK | **no** |
| New + hybrid, way back open → Rotated 13+, or New | OK | OK |
| v1.0.52 → a direct APK with old key, new key and hybrid | OK | OK |
| That direct APK → Rotated 13+ | OK | **no**, unless the way back is open |

`apksigner` accepts every hybrid build for Android 7 to 17. Android 13 to 15 use the same code path as 16 and were not run. "Not completed": the old version could not be installed in time on the slow emulator. The result is expected to be *no*, because the hybrid lineage doesn't name the old key, but it is not a tested one.

**Meaning.** Hybrid signing by itself does not break the plan, as long as its lineage starts at our new key. It makes the move to Play a one-way street on Android 17: such a phone can't go back to a direct APK without a reinstall, unless the lineage allows a rollback. Play's default with Google's own keys cuts off every direct user on every version.

## The updater inside the app

The app compares certificates itself before it opens Android's installer. The same calls were run against the same files.

| Android | v1.0.52 accepts Rotated 13+ and 9+ | New, Foreign |
|---|---|---|
| 7.0, 11, 12, 13, 16 | Yes | Refused, correctly |
| **9, 10** | **No. It refuses every download, also one signed with the old key alone** | Refused |

On Android 9 and 10, Android returns no certificates for a downloaded file when it is asked the way v1.0.52 asks. The message is "Downloaded APK has no valid signing certificate". **This is an old defect and has nothing to do with the rotation.** It is fixed in the source now, by asking with both flags; with the fix all three builds are accepted and wrong keys are still refused. People with v1.0.52 on Android 9 or 10 must download this one update in the browser. Android 8.1 and 17 were not probed.

The complete path, with the download from GitHub, was not run, because no rotated build may be published.

## Who has to do what

| User | Path |
|---|---|
| v1.0.52, stays with the direct APK, any Android | Installs the rotated build over the old one. Nothing is lost. On Android 9 and 10: download in the browser |
| v1.0.52, wants Google Play | Never directly. First the rotated direct build, then Play, on Android 13+ (or 9+ with *Rotated 9+*) |
| Android 7 or 8, wants Google Play | Encrypted backup, uninstall, install from Play, restore |
| Android 9 to 12, wants Google Play | As above with *Rotated 13+*; a plain switch with *Rotated 9+* |
| Play user, wants the direct APK | Same limits as the other way round. Each channel then offers its own updates, and the newer version code wins |
| Anyone, if Google generates the Play key | Always backup, uninstall, restore. The two channels never match |
| A rotated or Play build is withdrawn | No way back to the old key once a phone has moved to the new one. Repairs must be newer versions with the new key |

Uninstalling deletes all data, payslips and the database key. Google Drive backup and `.ofbak` work in both channels; `.ofbak` also holds the documents.

## Recommendation

1. **Use the default, *Rotated 13+*, for the direct APK.** It updated v1.0.52 on every version tested, and it is the setting Google chose as the default. *Rotated 9+* also passed everything here and lets Android 9 to 12 change channels, but **it is a one-way choice**: after it, no build signed the default way installs on Android 9 to 12. With 104 direct downloads in all, the gain is small.
2. Hand our own new key to Play App Signing. Google's own key would cut the two channels apart.
3. Never publish a direct APK with the new key alone. It strands every v1.0.52 user, and with *Rotated 13+* everyone on Android 7 to 12 for good.
4. Keep the old key for as long as Android 7 to 12 is supported. Every later direct APK needs both keys and the lineage.
5. Fix the release workflow first. Today it would sign with the new key alone as soon as `RELEASE_KEYSTORE_BASE64` exists.

## New outside condition: Android developer verification

Found during the rehearsal, and not in the earlier reports. Google started to require that apps are registered by a verified developer. It began on 30 September 2026 in four countries, goes worldwide from January 2027 and is to cover **all sources, including APKs from a web page**, during 2027. Google gives no date for India. It applies to certified phones with Android 8 and later.

- Package name **and each signing certificate** are registered. Both the old and the new key are needed. A lost key can't be registered.
- Without it, people need a one-time "advanced" setting with a day of waiting. **Updates of an installed app fail as well.**
- Installing with `adb` stays free, so nothing in this rehearsal shows the effect.
- A full account costs 25 US dollars and needs identity papers. A Play Console account covers both channels.

The owner has to do this. The existing key, a debug-type certificate, should be registered too; whether Google accepts it is unknown until tried.

## Not tested

Real phones, a real Play delivery, Google's key change inside Play, and Google sign-in with the new certificate, which needs its own OAuth client.

Sources: [apksigner](https://developer.android.com/tools/apksigner), [developer verification](https://developer.android.com/developer-verification/guides/faq), [time line](https://developer.android.com/developer-verification/guides/distributor-resources).
