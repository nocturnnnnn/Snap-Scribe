# SnapScribe 0.8 beta

This directory contains the maintained Android application. The repository root also contains an older prototype. Build from this directory with the included Gradle wrapper, JDK 17 and Android SDK 37.

```sh
./gradlew --max-workers=1 testDebugUnitTest assembleRelease
```

The release task produces an unsigned APK. See [local verification](VERIFICATION.md) for the tested artifact and limitations.

## Try it offline

1. Skip account setup or choose offline mode. Profiles are optional local demos. Use example credentials only. They do not authenticate users or isolate data.
2. Choose which albums to index. Android 14 and later can restrict access to selected images. Use Settings to reselect photos or the system picker for one image. Revoking access stops future reads but does not erase previously indexed text.
3. Scan a printed document with CameraX. Review the on-device ML Kit text and check amounts before using them. Dedicated handwriting recognition is unavailable.
4. Under Folders, tap **+ Folder**, enter a unique name, add notes and select scans with the checkboxes. Tap a saved collection to edit it or open a scan. Removing a collection keeps the original scans.
5. Open a category and filter the results. Use the download button for a PDF text report or a spreadsheet-compatible UTF-8 CSV. The reports contain OCR text, potentially including passwords. Select a trusted local destination. Reports cannot restore the database.
6. From a scan, open the calendar editor and choose a date, alert and calendar. Save the event in that app. SnapScribe does not schedule background alarms.

## Data and upgrades

Room schema 1, settings and local profile identities are retained. Older paid-state flags are ignored. All actions work without a purchase. The app requests no billing or cloud service. No new sign-in is required.

App backup and device transfer are disabled. Keep the installed app when updating. Uninstalling, clearing app storage or moving to another phone can lose scans, collections and notes. The app cannot retract backups made previously. Exports, calendar, sharing and voice recognition use external providers that may sync or process data elsewhere. Original gallery photos remain under the control of the gallery app.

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
