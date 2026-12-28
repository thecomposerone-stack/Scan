# دليل تكامل البناء على GitHub — ماسح الأمان

يتضمّن المشروع ملفات تكامل مستمر (CI/CD) جاهزة لتشغيل البناء والاختبارات وإصدار نسخ APK وAAB تلقائيًا عبر **GitHub Actions**.

## الملفات المُضافة
- `.github/workflows/android-ci.yml`: يعمل عند كل `push` أو `pull_request` على فرع `main`/`master`، ويقوم بتشغيل:
  - اختبارات الوحدة (`:app:testDebugUnitTest`).
  - بناء نسخة **Debug APK** (`:app:assembleDebug`) ورفعها كـ Artifact (`safescanner-debug-apk`).
  - فحص **Android Lint** (`:app:lintDebug`) ورفع تقرير HTML/XML.
- `.github/workflows/android-release.yml`: يعمل عند رفع وسم إصدار يبدأ بحرف `v` (مثل `v1.0.0`) أو يدويًا من تبويب **Actions**، ويقوم ببناء:
  - نسخة موقّعة **Release APK** (`:app:assembleRelease`).
  - حزمة **Release AAB** لمتجر Google Play (`:app:bundleRelease`).
  - ملف التحقق `SHA256SUMS.txt` وإرفاقها تلقائيًا في **GitHub Release**.
- `.github/dependabot.yml`: تحديث شهري آمن لملفات GitHub Actions فقط (تم إيقاف تحديثات Gradle التلقائية لحماية توافق إصدارات AGP وKotlin وKSP وCompose).
- `.github/pull_request_template.md`: قالب جاهز لمراجعة طلبات الدمج (Pull Requests).

## الأسرار المطلوبة لبناء نسخة الإصدار (Release)
انتقل إلى:
`Repository Settings → Secrets and variables → Actions → New repository secret`

وأضف القيم التالية (متطابقة تمامًا مع `signingConfigs.release` في `app/build.gradle.kts`، مع اسم الـ alias: `upload`):

| اسم السر | الوصف |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | محتوى ملف `my-upload-key.jks` مشفّرًا بصيغة Base64 |
| `STORE_PASSWORD` | كلمة مرور ملف Keystore |
| `KEY_PASSWORD` | كلمة مرور المفتاح (`upload`) |

### تحويل ملف Keystore إلى Base64
- **Linux / macOS:**
  ```bash
  base64 -w 0 my-upload-key.jks
  ```
  (أو على macOS: `base64 -i my-upload-key.jks | tr -d '\n'`)
- **Windows (PowerShell):**
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks"))
  ```

> **ملاحظة أمنية:** لا ترفع ملف `my-upload-key.jks` أو كلمات المرور إلى مستودع Git مباشرةً؛ استخدم GitHub Secrets فقط.

## إنشاء إصدار جديد تلقائيًا
```bash
git tag v1.0.0
git push origin v1.0.0
```
بعد اكتمال المهمة ستجد ملفات `.apk` و`.aab` و`SHA256SUMS.txt` جاهزة للتنزيل داخل صفحة **Releases** في المستودع.
