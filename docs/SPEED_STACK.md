# حزمة السرعة والنماذج الاختيارية (`feat/piaaz-speed-stack`)

تم استخلاص الأفكار المعمارية من مراجعة قراءة-فقط لملف `NOTICE.txt` وبنية `Piaaz-v1.0.apk` **دون نسخ أي كود أو استخراج أي ملفات ثنائية** من التطبيق.

## 1. الإضافات المنفذة (MIT / Apache-2.0 فقط — بدون بصمة صوت)
- **صلاحيات النظام (`AndroidManifest.xml`):**
  - `MODIFY_AUDIO_SETTINGS`
  - `ACCESS_NOTIFICATION_POLICY`
  - `SCHEDULE_EXACT_ALARM`
  - `RECEIVE_BOOT_COMPLETED`
- **تسريع الإقلاع (`android/app/src/main/baseline-prof.txt`):**
  - Baseline Profile يغطي المسارات الساخنة (`NawafComposeActivity`, `NawafChatMemoryRoot`, `PersistentChatMemoryStore`, `ContextBuilder`, `LocalIntentModel`, `NawafOffline`, `Prefs`).
- **محرك القراءة المحلي (`ocr/LocalOcrEngine.kt`):**
  - موجه لأوزان **PaddleOCR PP-OCRv5 mobile (FP16)** الرسمية (**Apache-2.0**) في `filesDir/models/ocr/` (`det_fp16.onnx`, `rec_fp16.onnx`, `keys.txt`).
  - يستخدم `onnxruntime-android` الموجود أصلاً في المشروع — صفر مكتبات إضافية.
- **مدير النماذج الاختيارية عند الطلب (`core/LocalModelManager.kt`):**
  - `paddle_ocr_v5_fp16` (~7 MB، Apache-2.0)
  - `speech_embedding_fp16` (~1 MB، Apache-2.0 — بديل تجاري آمن لـ `hey_jarvis_v0.1.onnx`)
  - `gemma_4_e2b_litert` (~1.8 GB، Apache-2.0 — عبر LiteRT-LM **عند الطلب فقط**، لا يزيد حجم APK الأساسي).
  - تحقق من المساحة المتاحة ومن سلامة الملفات (`SHA-256`).
- **مستبعد بناءً على قرار صاحب المشروع:** بصمة الصوت (`ReDimNet2`).

## 2. أسباب حجم APK الصغير
- البقاء على `arm64-v8a` فقط + `jniLibs/dex useLegacyPackaging = true`.
- عدم تضمين Gemma 4 E2B أو أوزان خارجية ضخمة داخل APK.
- ملاحظة: `WebRTC` لا يزال موجوداً للحفاظ على `Skydive`. إزالته اختيارياً لاحقاً توفّر ~10 MB إضافية.
