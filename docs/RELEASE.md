# Release & Deployment Guide / دليل الإصدار والنشر

## English

### A. Release Keystore Location & Security Rule
The official production release keystore is stored **OUTSIDE** the project repository at:
`C:\Users\denti\keystores\ao-clinic-release.jks`

**CRITICAL RULE:** NEVER commit keystores, `.jks` files, or passwords to GitHub or version control.

### B. Creating `keystore.properties`
Release signing configuration is loaded exclusively from an external file located outside the repository:
`C:\Users\denti\keystores\keystore.properties`

Create this file with the following keys:
```properties
storeFile=C:/Users/denti/keystores/ao-clinic-release.jks
storePassword=<RELEASE_KEYSTORE_PASSWORD>
keyAlias=ao-clinic
keyPassword=<RELEASE_KEYSTORE_PASSWORD>
```

### C. Build Guard Enforcement Rules
The build system strictly enforces signing security and will fail release builds if any of the following conditions occur:
1. `keystore.properties` is missing or missing required credentials (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
2. `storeFile` points to or resolves to the debug keystore (`debug.keystore`).
3. The SHA-256 fingerprint of `storeFile` equals the debug keystore SHA-256 fingerprint.
4. `storeFile` is located inside the repository working tree.

### D. Release Build Command & Output
- Build Command:
  `.\gradlew.bat assembleRelease`
- Output Path:
  `app/build/outputs/apk/release/app-release.apk`

### E. Verifying Signing SHA-1 & SHA-256
To print the signing fingerprint of the built release APK:
`apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`

### F. Deployment to Assistant's Phone
1. Copy the APK file (`app-release.apk`) to the assistant's phone via USB cable or private cloud link.
2. Open the APK file on the phone.
3. Allow "Install unknown apps" for that file app once if prompted.
4. Tap **Install** over the existing app. **NEVER Uninstall** the existing app.
5. Open the app and verify the patient list.

### G. Version Code Rule
Always increment `versionCode` in `app/build.gradle.kts` before creating a new release.

### H. Signature Conflict Rule
If "signature conflict" or "app not installed" occurs, **STOP**, do **NOT** uninstall the app, and report immediately.

---

## العربية

### أ. موقع مفتاح التوقيع والقواعد الأمنية
مفتاح التوقيع الخاص بالإصدار النهائي يقع **خارج** مستودع المشروع في:
`C:\Users\denti\keystores\ao-clinic-release.jks`

**قاعدة هامة جداً:** يُحظر تماماً رفع مفاتيح التوقيع أو كلمات المرور إلى GitHub.

### ب. إنشاء ملف `keystore.properties`
يتم تحميل إعدادات التوقيع حصرية من ملف خارجي خارج مستودع الكود:
`C:\Users\denti\keystores\keystore.properties`

أنشئ هذا الملف بالقيم التالية:
```properties
storeFile=C:/Users/denti/keystores/ao-clinic-release.jks
storePassword=<RELEASE_KEYSTORE_PASSWORD>
keyAlias=ao-clinic
keyPassword=<RELEASE_KEYSTORE_PASSWORD>
```

### ج. قواعد حماية البناء (Build Guard)
نظام البناء يرفض عملية البناء ويوقف العمل فوراً في الحالات التالية:
1. عدم وجود ملف `keystore.properties` أو نقص أي من المفاتيح المطلوبة.
2. إشارة `storeFile` إلى مفتاح التطوير (`debug.keystore`).
3. تطابق بصمة SHA-256 لمفتاح الإصدار مع بصمة مفتاح التطوير.
4. وجود ملف المفتاح داخل مجلد المستودع الخاص بالفيجوال/الجيتباد.

### د. أمر بناء الإصدار ومسار الناتج
- أمر البناء:
  `.\gradlew.bat assembleRelease`
- مسار الناتج:
  `app/build/outputs/apk/release/app-release.apk`
