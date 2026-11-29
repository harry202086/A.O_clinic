# Release & Deployment Guide / دليل الإصدار والنشر

## English

### A. Debug Keystore Location
Android Studio's debug keystore on Windows is located at:
`C:\Users\<user>\.android\debug.keystore`
- Default Key Alias: `androiddebugkey`
- Default Password: `android`
- *Note:* These are standard public debug values used for local development.

### B. Configuring local.properties
Add the following 4 lines to `local.properties`:
```properties
RELEASE_STORE_FILE=C:\\Users\\<user>\\.android\\debug.keystore
RELEASE_STORE_PASSWORD=android
RELEASE_KEY_ALIAS=androiddebugkey
RELEASE_KEY_PASSWORD=android
```

### C. Release Build Command & Output
- Build Command:
  `.\gradlew.bat assembleRelease`
- Output Path:
  `app/build/outputs/apk/release/`

### D. Verifying Signing SHA-1
To print the signing SHA-1 fingerprint of the built APK:
`keytool -printcert -jarfile app/build/outputs/apk/release/app-release.apk`
or:
`apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`

### E. Deployment to Assistant's Phone
1. Copy the APK file (`app-release.apk`) to the assistant's phone via USB cable or private cloud link.
2. Open the APK file on the phone.
3. Allow "Install unknown apps" for that file app once if prompted.
4. Tap **Install** over the existing app. **NEVER Uninstall** the existing app.
5. Open the app and verify the patient list.

### F. Version Code Rule
Always increment `versionCode` in `app/build.gradle.kts` before creating a new release.

### G. Signature Conflict Rule
If "signature conflict" or "app not installed" occurs, **STOP**, do **NOT** uninstall the app, and report immediately.

### H. Keystore Backup Rule
Copy `debug.keystore` to a USB drive and a private cloud drive. **NEVER** commit keystores or passwords to GitHub.

### I. Key Swap Schedule
key swap planned at phase Z2.

---

## العربية

### أ. موقع مفتاح التوقيع التجريبي (Debug Keystore)
موقع مفتاح التوقيع التجريبي لـ Android Studio على نظام ويندوز:
`C:\Users\<user>\.android\debug.keystore`
- اسم المفتاح (Alias): `androiddebugkey`
- كلمة المرور: `android`
- *ملاحظة:* هذه القيم هي القيم المعتادة العامة للتطوير المحلي.

### ب. إعدادات local.properties
أضف الأسطر الأربعة التالية إلى ملف `local.properties`:
```properties
RELEASE_STORE_FILE=C:\\Users\\<user>\\.android\\debug.keystore
RELEASE_STORE_PASSWORD=android
RELEASE_KEY_ALIAS=androiddebugkey
RELEASE_KEY_PASSWORD=android
```

### ج. أمر بناء الإصدار ومسار الناتج
- أمر البناء:
  `.\gradlew.bat assembleRelease`
- مسار الملف الناتج:
  `app/build/outputs/apk/release/`

### د. التحقق من بصمة SHA-1
لطباعة بصمة التوقيع SHA-1 لتطبيق APK:
`keytool -printcert -jarfile app/build/outputs/apk/release/app-release.apk`

### هـ. خطوات التثبيت على هاتف المساعد
1. انسخ ملف APK إلى هاتف المساعد عبر الكابل أو رابط سحابي خاص.
2. افتح ملف APK على الهاتف.
3. اسمح بـ "تثبيت التطبيقات من مصادر مجهولة" مرة واحدة.
4. اضغط **تحديث/تثبيت (Install)** فوق التطبيق الحالي. **لا تقم بإلغاء تثبيت (Uninstall)** التطبيق السابق مطلقًا.
5. افتح التطبيق وتحقق من قائمة المرضى.

### و. قاعدة رقم الإصدار
قم برفع `versionCode` في ملف `app/build.gradle.kts` قبل كل إصدار جديد.

### ز. قاعدة تعارض التوقيع
في حالة ظهور خطأ "تعارض في التوقيع" أو "لم يتم تثبيت التطبيق"، **توقف فورًا**، ولا تقم بإلغاء التثبيت، وأبلغ عن المشكلة.

### ح. قاعدة الحفظ الاحتياطي للمفتاح
احفظ نسخة من `debug.keystore` على وحدة USB وسحابة خاصة. **يُحظر تمامًا** رفع المفاتيح على GitHub.

### ط. جدولة استبدال المفتاح
key swap planned at phase Z2.
