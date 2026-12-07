# Release & Deployment Guide / دليل الإصدار والنشر

## English

### A. Release Keystore Location & Security Rule
The official production release keystore must reside **OUTSIDE** the project repository at:
`C:\Users\denti\keystores\ao-clinic-release.jks`

**CRITICAL RULE:** Never commit the release keystore, `.jks` files, or passwords to version control.

### B. Creating `keystore.properties`
Release signing configuration is loaded exclusively from an external file located outside the repository:
`C:\Users\denti\keystores\keystore.properties`

Create this file with the required properties:
```properties
storeFile=C:/Users/denti/keystores/ao-clinic-release.jks
storePassword=YourReleaseKeystorePassword
keyAlias=ao-clinic
keyPassword=YourReleaseKeystorePassword
```

### C. Build Guard Enforcement Rules
The build system strictly enforces signing security and will fail release builds (`assembleRelease`, `bundleRelease`, `packageRelease`, `validateSigningRelease`) if any of the following occur:
1. `keystore.properties` is missing or missing required credentials (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).
2. `RELEASE_STORE_FILE` / `storeFile` resolves to or points to the debug keystore (`debug.keystore`).
3. The SHA-256 fingerprint of the release keystore equals the SHA-256 fingerprint of the debug keystore.
4. `RELEASE_STORE_FILE` / `storeFile` is located inside the repository working tree.

### D. Release Build Command & Output
- Build Command:
  `.\gradlew.bat assembleRelease --console=plain`
- Output Path:
  `app/build/outputs/apk/release/app-release.apk`

---

## العربية

### أ. موقع مفتاح التوقيع وقواعد الأمان
يجب أن يقع مفتاح التوقيع الرسمي للإنتاج **خارج** مستودع المشروع في:
`C:\Users\denti\keystores\ao-clinic-release.jks`

**قاعدة حرجة:** يُحظر تماماً رفع مفتاح التوقيع أو ملفات `.jks` أو كلمات المرور إلى نظام التحكم في الإصدارات.

### ب. إنشاء ملف `keystore.properties`
يتم تحميل إعدادات التوقيع حصرياً من ملف خارجي موجود خارج المستودع في:
`C:\Users\denti\keystores\keystore.properties`

أنشئ هذا الملف بالخصائص المطلوبة:
```properties
storeFile=C:/Users/denti/keystores/ao-clinic-release.jks
storePassword=YourReleaseKeystorePassword
keyAlias=ao-clinic
keyPassword=YourReleaseKeystorePassword
```

### ج. قواعد حماية البناء (Build Guard)
يقوم نظام البناء برفض بناء الإصدار وإيقافه فوراً في الحالات التالية:
1. غياب ملف `keystore.properties` أو نقص أي من البيانات الاعتمادية المطلوبة.
2. إشارة `RELEASE_STORE_FILE` إلى مفتاح التطوير (`debug.keystore`).
3. تطابق بصمة SHA-256 لمفتاح الإصدار مع بصمة مفتاح التطوير.
4. وجود مفتاح التوقيع داخل مجلد مستودع المشروع.
