# 0.9 beta · local checkpoint

Branch dev/0.9-beta, application source dcc71e7. Main and checkpoint/0.8-beta remain at eb94f58. No publishing or key changes. Both previous signed APK checksums matched before and after testing.

**APK** — `/home/nocturn/SnapScribe-builds/0.9-beta/SnapScribe-0.9-beta.apk`

- Package com.genius.snapscribe, version 0.9-beta (5), min 26, target 37. Verified v2 and v3 signatures with build tools 36.0.0. Certificate SHA-256 matches 0.8, d38eac362ea802fd4289983ecab8ba83f1566ff8b0e9b5693d2f389016df6289.
- APK SHA-256 c41397545ac571ff452d724617ac0cbf4db28c14e828cf5270e89f6723924bd4. The artifact directory includes checksums, package and signature reports, build log, lint, test XML and synthetic UI hierarchy extracts.
- Same Gradle tasks and limits as below. Final build passed in 6m31s. Temperature guard paused Gradle at 78°C and resumed below 70°C. Final build peak sample 80.25°C, post-signing reading 81.9°C. No concurrent build and emulator.
- 28 JVM tests in 9 suites, no failures, errors or skips. Includes encrypted record round-trip, rejection of wrong password and tampering, private previews, compound filters and mixed currency, code and Indonesian date parsing. Debug lint passed with 33 warnings, zero errors. Android tests compiled only.
- Source permission and gate checks passed. ID and EN string key sets match. Inter and Roboto Mono validated with fc-scan. Original font license files preserved verbatim.
- Host SQLite 3.55.0, checks/search09.py, 10,000 synthetic rows and 200 lookups per query. Amount median/p95 2.90/5.09 µs, tracking 14.21/19.12 µs. Both used indexes. Migration SQL and FTS correction passed on the synthetic schema. These numbers exclude Room and rendering.
- Isolated Android 17 API 37 emulator at 720×1600. Seeded signed 0.8 with synthetic gallery data and full image access. Installed 0.9 over it with adb install -r and cold launched. Workshop remained visible and the second receipt was indexed. Corrected its amount to 45000, confirmed, force-stopped, relaunched and searched 45000. One match showed Rp 45.000. No personal device, gallery, or live user emulator accessed.

## Before 1.0

- The synthetic receipt had OCR output `TOTAL Rp 45. 000`. The parser selected tendered cash Rp 50.000. A manual amount correction did not update the independent title. Check and edit both. Add a spaced-thousands regression and reconcile auto-generated titles.
- Thermal throttling coincided with Android system service timeouts and one SnapScribe not-responding dialog. The emulator recovered after Wait. Cause undetermined. Repeat cold starts on physical hardware.
- Still unverified on device: biometric and credential gate behavior, backup/restore and duplicate merge, permission denial, selection and revocation, camera, crop and batch sharing, duplicate suppression, PDF/CSV output, clipboard, tags, bulk actions, calendar and accessibility. UI hierarchy checks do not establish visual quality. Private detection is heuristic. Do not rely on it to redact every export.
- Backup covers scan records only. No automatic remote recovery. No searchable image PDF guarantee for missing sources. The indexer checkpoints processed IDs and skipped files but still enumerates the media cursor. Large archives need device performance tests.
- Stopped at this verified milestone to preserve the requested usage reserve.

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
