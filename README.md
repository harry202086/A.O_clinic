# A.O clinic (Offline + Encrypted Backup) - Kotlin/Compose

## Features (v1)
- Patients: add + search (name/phone)
- Patient profile: visits timeline
- New visit
- Universal dental chart (1-32): tap tooth -> Filling / RCT / Extraction
- Procedure detail forms
- Attach visit photos (saved to INTERNAL storage)
- Backup/Restore: single encrypted file (AES-GCM). Restore replaces all data.

## Build APK
1) Open this project in Android Studio (Giraffe+ recommended).
2) Let Gradle sync.
3) Build > Build Bundle(s) / APK(s) > Build APK(s)
4) APK output: app/build/outputs/apk/debug/app-debug.apk

## Backup file
- In Settings, tap "Backup Now".
- Choose where to save the .dcbk file.
- Password is NOT stored. You must remember it to restore.
