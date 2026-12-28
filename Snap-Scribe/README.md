# SnapScribe 0.9 beta

[Download SnapScribe 0.9 Beta for Android](https://github.com/nocturnnnnn/Snap-Scribe/releases/download/v0.9-beta/SnapScribe-0.9-beta.apk) · [Release notes and checksum](https://github.com/nocturnnnnn/Snap-Scribe/releases/tag/v0.9-beta)

This directory contains the maintained Android application. The repository root also contains an older prototype. Build from this directory with the included Gradle wrapper, JDK 17 and Android SDK 37.

```sh
./gradlew --max-workers=1 testDebugUnitTest assembleRelease
```

The release task produces an unsigned APK. See [local verification](VERIFICATION.md) for the tested artifact and limitations.

## Try it offline

1. Start with no account. The optional local name only changes the profile display. Everyone using this installation shares a single Room database.
2. Select albums or deny photo access and choose individual pictures. Android 14+ supports selected photos. Revoking gallery access stops new reads, but previously indexed text and images explicitly imported as private copies remain. A missing source can be relinked in scan details.
3. Use the camera, Android image sharing or the gallery picker. For one image choose **Crop and straighten**, rotate first, then tap corners clockwise starting at top left. Choose contrast if needed. The adjustment applies to a copy. Cancel stops pending imports, keeping completed scans. A batch can retry failures.
4. Check OCR before relying on it. Open **Review and edit** to correct text, title, merchant, tags and receipt amount. The amount is in whole rupiah. Save to confirm. Retyping text clears stale boxes. Corrections update the index. Changing a receipt amount updates a matching generated title. Custom titles are preserved. Check older scans manually, including any title you edited separately. Ambiguous currency characters are normalized only in the amount parser. Check original codes manually.
5. Filter by category, source, merchant or tag, favorite, date range and amount. Dates are capture dates in the local time zone. Apply filters before starring or unstarring all matching results. Use collection checkboxes to group individual scans. This month’s overview uses confirmed receipt amounts and shows the top five merchants.
6. Use the category download button for CSV, text PDF or PDF with available images. Detected private records are skipped. Check the originals and destination before sharing. External apps and document providers may sync data. The calendar editor handles reminders.
7. Settings provides optional device unlock. Configure a system credential first. Android 11+ can also use a strong biometric. This locks the app interface. The local database remains unencrypted. Keep the device credential available. Sensitive scan detection is heuristic and may miss unlabeled secrets. Search history is disabled.

## Upgrade and recovery

Update over the signed 0.8 beta without uninstalling. Room upgrades schema 1 to 2, keeps IDs and user data and marks old auto-verified results as unconfirmed. Android backup and device transfer remain disabled. No hosted database, billing, authentication server, cloud sync or AI API is used. Dependencies may contribute network permissions.

Settings can export an encrypted snapshot of scan records, including text, fields, favorites and tags. Choose a local destination and a unique passphrase of at least 12 characters. There is no password recovery. Restore validates and merges records in one Room insert transaction, skipping existing IDs. Photos, source grants, collection membership, notes, settings and profiles are excluded. Relink original images separately. The encrypted file limit is 16 MiB. PDF and CSV are plaintext reports.

## Fonts

Bundled [Inter](https://github.com/google/fonts/tree/main/ofl/inter) and [Roboto Mono](https://github.com/google/fonts/tree/main/ofl/robotomono) are covered by their respective [SIL Open Font Licenses](app/src/main/assets/licenses). Neither needs a network connection.

## 👥 About This Project

### Development Team

Developed by **Kelompok SnapScribe**:

| No | Name | Student ID (NIM) | Role |
| :---: | :--- | :---: | :--- |
| 1 | **Zala Risky Pratama** | `2024150064` | Android Developer / System Architecture |
| 2 | **Daffa Mahibi Kusumawardani** | `2024150071` | Android Developer / UI & Accessibility |
| 3 | **Abdul Hamid** | `2024150068` | Android Developer / Database & On-Device ML |

### 🎓 Academic Context

This project is developed as the **Tugas Akhir (Final Project)** for the **Pemrograman Perangkat Bergerak (Mobile Device Programming)** course:
* **Academic Level**: Semester 5
* **Department**: Teknik Informatika (Informatics Engineering)
* **Institution**: **Universitas Sains Al-Qur'an (UNSIQ) Jawa Tengah di Wonosobo**

---

## 📄 License

This project is licensed under the **MIT License**.
