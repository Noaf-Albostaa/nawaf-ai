# إعداد مفتاح توقيع ثابت لتحديثات `noaf.ai` (مرة واحدة فقط)

عند غياب مفتاح التوقيع الثابت في GitHub Secrets، يُوقّع كل Release بمفتاح Debug عشوائي مختلف، مما يمنع تحديث التطبيق فوق النسخة السابقة مباشرةً.

## الخطوات
1. أنشئ مفتاحاً خاصاً على جهازك (احتفظ بنسخة احتياطية آمنة ولا ترفعه إلى Git أبداً):
   ```bash
   keytool -genkeypair -v -keystore nawaf-release.jks -alias nawaf -keyalg RSA -keysize 2048 -validity 10000
   ```
2. حوّل الملف إلى Base64 (على PowerShell):
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("nawaf-release.jks")) | Set-Clipboard
   ```
3. افتح المستودع على GitHub ← **Settings** ← **Secrets and variables** ← **Actions** ← أضف الأسرار الأربعة:
   - `SIGNING_KEYSTORE_BASE64`: النص المنسوخ في الخطوة 2.
   - `SIGNING_STORE_PASSWORD`: كلمة مرور ملف `nawaf-release.jks`.
   - `SIGNING_KEY_ALIAS`: `nawaf`
   - `SIGNING_KEY_PASSWORD`: كلمة مرور المفتاح.
4. بعدها كل Release جديد سيُوقّع بنفس الشهادة الثابتة، ويمكن للمستخدمين التحديث فوق النسخة السابقة مباشرةً **دون حذف التطبيق أو فقدان البيانات**.
