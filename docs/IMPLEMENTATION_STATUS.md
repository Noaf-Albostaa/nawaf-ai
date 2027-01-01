# حالة التنفيذ والمتابعة (`feat/local-first-core`)

> **ملاحظة بيئة البناء:** لا يتوفر Android SDK محلياً على هذا الجهاز (`ANDROID_HOME=UNSET`)، لذلك نُفّذت الاختبارات المتاحة عبر `Node.js v22.23.1` وأُضيفت اختبارات JUnit حقيقية لتشغيلها عبر `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` عند توفر Android SDK أو على CI بعد إذنك بالرفع.

| الميزة / الإصلاح | الحالة | الدليل | ما تبقى |
|---|---|---|---|
| سياسة الوضع المحلي وقفل الخصوصية (`LOCAL_ONLY` افتراضياً) | مُنفّذ وموصول بالواجهة | `LocalPolicy.kt`, `Prefs.kt`, `LocalPolicyTest.kt` | تشغيل JUnit + اختبار فعلي على هاتف |
| مصنّف المقاصد العربي/الإنجليزي المحلي (حقيقي) | مُدرّب ومُصدّر وموصول | `tools/train_local_intent_model.mjs`, `assets/local_intent_model.json` (366.6 KB, دقة 86.4%), `LocalIntentModel.kt`, `LocalIntentModelTest.kt` | توسيع مجموعة البيانات لللهجات + قياس P95 على هاتف ضعيف |
| بروتوكول فروق الشاشة `v1` + التنقية + منع الغموض | مُنفّذ وموثق | `ScreenDiffV1.kt`, `ScreenDiffV1Test.kt` | ربطه مباشرةً بمسار `Agent.kt` بعد فحص الجهاز |
| محرك المهارات والمكتبة العامة + أداة التحقق | مُنفّذ ومختبر | `SkillEngine.kt`, `assets/public_skills.json` (13 مهارة صالحة), `tools/validate_skills.mjs`, `fixtures/malicious_skill.json` (مرفوض exit 1) | واجهة تسجيل الخطوات الكاملة («علّمني مهمة») داخل Compose |
| إصلاح التأكيد العربي (`Words.yesNo` / `strictSpokenConfirm`) | مُنفّذ | `Words.kt`, `WordsConfirmationTest.kt` | إعادة تشغيل اختبارات Gradle |
| إصلاح محلل المؤقّت العربي (`خمس عشرة دقيقة`، `دقيقة ونص`، `نص ساعة`) | مُنفّذ | `NawafOffline.kt`, `NawafOfflineTimerTest.kt` | إعادة تشغيل اختبارات Gradle + تجربة تطبيق الساعة |
| إصلاح قفل وتنظيف الذاكرة الطويلة | مُنفّذ | `LongTermMemory.kt` | إعادة تشغيل اختبارات Gradle |
| إصلاح `ScamGuard` (نص فارغ = `UNKNOWN`) و`ProactiveDigest` (تمييز غياب الصلاحية) | مُنفّذ | `ScamGuard.kt`, `ProactiveDigest.kt`, `ScamGuardTest.kt` | إعادة تشغيل اختبارات Gradle |
| إخفاء المفاتيح في `LOCAL_ONLY` + عزل مسودات `ProvidersScreen` + منع التنفيذ الصامت في `ShareComposeActivity` + ربط مؤقت `CallComposeActivity` | مُنفّذ | `NawafComposeApp.kt`, `ProvidersScreen.kt`, `ShareComposeActivity.kt`, `CallComposeActivity.kt` | اختبار بصري + TalkBack على هاتف حقيقي |
| تقليص السجلات الحساسة (`L.kt`) | مُنفّذ | `L.kt`, `LocalPolicyTest.kt` | اختبار Release APK عبر `logcat` |
| تحسين تباين الألوان على الوردي `#FDECEC` | مُنفّذ | `NawafComposeTheme.kt` (`#4B5563`, `#B9171C`) | فحص بصري + خط 200% |
| التوقيع الثابت للإصدارات (نقطة #01 من التقرير) | يحتاج قرار المستخدم | لا يوجد keystore في المستودع | إنشاء release keystore وإضافته لـ GitHub Secrets |
| مراجعة ترخيص نموذج `hey_jarvis_v0.1.onnx` (`CC-BY-NC-SA 4.0`) | يحتاج قرار قانوني | `assets/` | استبداله أو مراجعته قبل أي استخدام تجاري |
| حوار وكيل لوكيل (نقاط #10–#12: دعوة واحدة، مهلة، E2EE) | مؤجّل للمرحلة التالية | — | تنفيذ بعد اختبار المسار المحلي على هاتفين |
