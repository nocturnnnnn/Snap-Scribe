# SnapScribe 1.0 · build 7

[Signed APK](https://github.com/nocturnnnnn/Snap-Scribe/releases/download/v1.0/SnapScribe-1.0.apk) · [Checksum](https://github.com/nocturnnnnn/Snap-Scribe/releases/download/v1.0/SHA256SUMS.txt)

- Android 8.0+, package `com.genius.snapscribe`. Build tools 36.0.0 verified the signature and certificate match with 0.9. Local files are in `~/SnapScribe-builds/1.0/`.
- SHA-256 `a6a538d70733991f77b0edd15e0d5b07ab56d8189af8e9103790b1f9b7e4e23a`
- Offline Gradle on JDK 17, one worker, with temperature monitoring. Tasks `testDebugUnitTest assembleRelease lintDebug` passed. All 32 tests in 10 suites passed with no skips. Lint reported 0 errors and 33 warnings. The offline permission and feature checks passed.
- APK inspection confirmed both adaptive icon resources and the receipt foreground. Launcher rendering, in-place installation, biometric unlock and physical device performance were not tested for this build. Device observations below apply to 0.9 only.

---

# SnapScribe 0.9 beta · build 6

[Download the signed APK](https://github.com/nocturnnnnn/Snap-Scribe/releases/download/v0.9-beta/SnapScribe-0.9-beta.apk) · [Checksum](https://github.com/nocturnnnnn/Snap-Scribe/releases/download/v0.9-beta/SHA256SUMS.txt)

Application source 9e67311. The local build and reports are in `~/SnapScribe-builds/0.9-beta/`. The signed package is `com.genius.snapscribe`, version 0.9-beta (6), min SDK 26 and target SDK 37. Build tools 36.0.0 verified v2 and v3 signatures and the same certificate as 0.8. The original 0.7 and 0.8 APKs matched their GitHub digests.

- APK SHA-256 `9f52ab94d8cdf7a32e47e8d8fed28e3d1fc1d85f04060ebf990409f9a28e2cdb`
- Certificate SHA-256 `d38eac362ea802fd4289983ecab8ba83f1566ff8b0e9b5693d2f389016df6289`

## Changes since the private preview

The currency parser accepts spaces around grouping separators and leaves the OCR transcription intact. Confirming a corrected amount also updates an unchanged, generated receipt title. Custom titles and existing stored scans are left alone. For an older scan, check both the title and amount in **Review and edit**.

Startup now loads the device gate and services off the UI thread. Home counts use one archive subscription, and row conversion, search processing and cache measurement run in the background. Foreground indexing waits until the app is resumed and unlocked. These changes reduce main-thread work. The cause of the preview's timeout has not been established.

## Checks

- Offline Gradle tasks `testDebugUnitTest assembleRelease compileDebugAndroidTestKotlin lintDebug` succeeded in 16m26s. All 30 tests in nine suites passed with no skips. Debug lint reported 0 errors and 33 warnings. Instrumentation tests were compiled only.
- `checks/offline.py` passed. The Indonesian and English string files have 281 matching keys.
- `checks/search09.py` passed on host SQLite 3.55.0 with 10,000 synthetic rows. Both queries used indexes. For 200 queries each, median/p95 times were 2.94/3.45 µs for amount and 14.25/22.74 µs for tracking. These exclude Android, Room and rendering. Migration and FTS correction checks passed.
- Gradle ran on one CPU with one worker and cooling pauses. Peak sample was 80.875°C during Gradle and 84.4°C immediately after signing. The emulator ran separately.

## Android upgrade and remaining risks

On a fresh isolated Android 17 (API 37) emulator, I installed signed 0.8, chose offline mode with full image access, and indexed the synthetic Workshop note. Installing the signed build 6 APK with `adb install -r` succeeded. Workshop remained. The new KOPI SENJA image produced raw text `TOTAL Rp 45. 000` and `Tunai Rp 50.000`. Home and detail showed Rp 45.000 and the review prompt remained. Changing only the amount to 46000 and confirming updated the generated title and amount. Both persisted after a force-stop and relaunch. Exact search for 46000 returned one matching receipt. A second copy of the image produced no additional visible row during the check. Completion of that scan was not independently established.

The emulator was severely throttled. System UI and launcher timeouts began on 0.8. System error dialogs were temporarily hidden on the isolated emulator, then restored. Android's event log showed a process kill when a Google Play services provider died during the first 0.9 session. Reopening worked. No SnapScribe crash or ANR event appeared in the inspected log. Two cold starts took 12.9 and 19.8 seconds, with the second exceeding the launch command's wait time. One fast automated input entered an extra digit. Clearing and typing individually worked. Check startup, rapid typing and OCR on physical hardware before 1.0.

Only synthetic images were used. These checks do not establish physical camera behavior, accessibility, biometric unlock, Android file backup or restore, limited photo access, revocation, batch sharing or export fidelity. Backup encryption and invalid-password handling were covered by JVM tests. Review the feature limits in the [app README](README.md).

---

# 0.9 beta · earlier private preview (build 5)

Branch dev/0.9-beta, application source dcc71e7. At this checkpoint main and checkpoint/0.8-beta were at eb94f58. This preview was never published. Both previous signed APK checksums matched before and after testing.

**APK** — `/home/nocturn/SnapScribe-builds/0.9-preview-5/SnapScribe-0.9-beta.apk`

- Package com.genius.snapscribe, version 0.9-beta (5), min 26, target 37. Verified v2 and v3 signatures with build tools 36.0.0. Certificate SHA-256 matches 0.8, d38eac362ea802fd4289983ecab8ba83f1566ff8b0e9b5693d2f389016df6289.
- APK SHA-256 c41397545ac571ff452d724617ac0cbf4db28c14e828cf5270e89f6723924bd4. The artifact directory includes checksums, package and signature reports, build log, lint, test XML and synthetic UI hierarchy extracts.
- Same Gradle tasks and limits as below. Final build passed in 6m31s. Temperature guard paused Gradle at 78°C and resumed below 70°C. Final build peak sample 80.25°C, post-signing reading 81.9°C. No concurrent build and emulator.
- 28 JVM tests in 9 suites, no failures, errors or skips. Includes encrypted record round-trip, rejection of wrong password and tampering, private previews, compound filters and mixed currency, code and Indonesian date parsing. Debug lint passed with 33 warnings, zero errors. Android tests compiled only.
- Source permission and gate checks passed. ID and EN string key sets match. Inter and Roboto Mono validated with fc-scan. Original font license files preserved verbatim.
- Host SQLite 3.55.0, checks/search09.py, 10,000 synthetic rows and 200 lookups per query. Amount median/p95 2.90/5.09 µs, tracking 14.21/19.12 µs. Both used indexes. Migration SQL and FTS correction passed on the synthetic schema. These numbers exclude Room and rendering.
- Isolated Android 17 API 37 emulator at 720×1600. Seeded signed 0.8 with synthetic gallery data and full image access. Installed 0.9 over it with adb install -r and cold launched. Workshop remained visible and the second receipt was indexed. Corrected its amount to 45000, confirmed, force-stopped, relaunched and searched 45000. One match showed Rp 45.000. No personal device, gallery, or live user emulator accessed.

## Findings from build 5

- The synthetic receipt had OCR output `TOTAL Rp 45. 000`. The parser selected tendered cash Rp 50.000. A manual amount correction did not update the independent title. Build 6 addresses both issues on new scans.
- Thermal throttling coincided with Android system service timeouts and one SnapScribe not-responding dialog. The emulator recovered after Wait. Cause undetermined. Repeat cold starts on physical hardware.
- Still unverified on device: biometric and credential gate behavior, backup/restore and duplicate merge, permission denial, selection and revocation, camera, crop and batch sharing, duplicate suppression, PDF/CSV output, clipboard, tags, bulk actions, calendar and accessibility. UI hierarchy checks do not establish visual quality. Private detection is heuristic. Do not rely on it to redact every export.
- Backup covers scan records only. No automatic remote recovery. No searchable image PDF guarantee for missing sources. The indexer checkpoints processed IDs and skipped files but still enumerates the media cursor. Large archives need device performance tests.

---

# Local 0.8 beta verification

Work is on dev/0.8-beta. The preserved source branch checkpoint/0.7-beta and GitHub tag v0.7-beta point to 9140a4b60298f6b4d49069ffdf0e7f1389c3faad. The original outer prototype and local editor settings were excluded from this change.

## Reproduction

Run from the nested Snap-Scribe directory. The build used the existing SDK 37, build tools 36.0.0 and Gradle wrapper 9.6.0 with one pinned CPU, one worker, offline resolution and in-process Kotlin. A local temperature monitor paused the single-use Gradle process during hot intervals. The first compile reached 82.5°C before the independent daemon was paused, and exposed a PDF resource cleanup error. The final run monitored the daemon separately.

```sh
python3 checks/offline.py
./gradlew --offline --no-daemon --max-workers=1 --no-parallel \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Dorg.gradle.jvmargs="-Xmx2048m -XX:ActiveProcessorCount=1 -XX:+UseSerialGC" \
  testDebugUnitTest assembleRelease compileDebugAndroidTestKotlin lintDebug --continue
```

- 24 JVM tests passed across 8 suites, with zero failures, errors or skips. Includes six new tests for guest/profile parity, old session JSON decoding, 128 collection records serialized and decoded, full/selected/denied media access logic, receipt total versus cash tendered with amount matching and CSV output, and spreadsheet escaping. Two obsolete purchase tests were retired.
- Source checks passed for paid routes, labels, feature gates, permissions and backup exclusion domains. The merged release manifest has backup disabled. Google transport-backend-cct 2.3.3 contributes INTERNET through dependency merging. The app has no cloud account or sync backend. Network traffic was not measured.
- Existing Room schema version 1 and DataStore names remain unchanged. Removed destructive database fallback. Legacy profiles use the original identity fields. No installed data was modified.
- No emulator or phone was used for this build. Repeated temperature excursions during single-core work ruled out adding an emulator workload. JVM tests cover logic and serialization, not device persistence, Android backup enforcement or the OS photo picker.
- For a later device test, use synthetic images on an isolated test device. Install 0.7, create sample scans, update in place and confirm scans and settings survive. Test full, selected and denied media access, repeat import, small printed text and a portrait receipt. Save a collection with notes, reopen after process restart and compare guest and profile screens. Save PDF and CSV locally, inspect page wrapping and totals, then cancel a second export. Check calendar handoff without saving personal events. No direct alarm, handwriting model, cloud restore or XLSX writer is supplied.

## Local artifacts

The preserved copies are under ~/SnapScribe-builds/0.7-beta/. All four APK hashes match local.sha256. The published SnapScribe-0.7-beta.apk matches the GitHub asset digest and SHA256SUMS.txt.

```
e9ba0a6a287e15286804821008b9bdb03d559b71ecbd78881c3908c3625e97d6  SnapScribe-0.7-beta.apk
```

The final signed artifact is ~/SnapScribe-builds/0.8-beta/SnapScribe-0.8-beta.apk. This directory also holds SHA256SUMS.txt, signature.txt, package.txt, final08.log, the lint report and JVM test XML.

- Package com.genius.snapscribe, versionName 0.8-beta, versionCode 4, minSdk 26, target 37. Same package and signing certificate as versionCode 3, so installation is an in-place upgrade, not a second installed app. No downgrade or uninstall was performed.
- The first debug lint pass found two Compose resource access errors. After correcting both, the full command passed in 6m 37s with 95 tasks, release assembly and Android test compilation successful, debug lint 0 errors and 21 warnings. The final temperature monitor recorded a peak of 79.75°C.
- Android build-tools 36.0.0 verified APK v2 and v3 signatures. The matching certificate SHA-256 is d38eac362ea802fd4289983ecab8ba83f1566ff8b0e9b5693d2f389016df6289.

```
2abdfd30ad83ebc782681fd2bb2002bc72e7dcba64cf5b13c98766479ff09d37  SnapScribe-0.8-beta.apk
```
