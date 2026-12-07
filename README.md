# A.O Clinic
Offline-first dental clinic app (Kotlin, Compose, Room + SQLCipher, optional Firestore sync): patients, visits, dental chart, procedures, appointments, expenses, lab orders, ledger payments in EGP, reports, encrypted backup. Arabic and English.
## Build
Open in Android Studio, let Gradle sync, then Build > Build APK(s). Output: app/build/outputs/apk/debug/app-debug.apk
## Backup
A manual backup writes one encrypted file; its password is not stored, so remember it to restore that file. If Auto Backup is on, the app keeps that password on the device encrypted with an Android Keystore key so scheduled backups can run unattended.
