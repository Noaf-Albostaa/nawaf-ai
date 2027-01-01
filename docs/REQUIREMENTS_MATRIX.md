# مصفوفة متطلبات المرحلة (`feat/chat-memory-core`)

| المتطلب | الحالة | الملفات | دليل الاختبار | ما تبقى |
|---|---|---|---|---|
| ذاكرة شخصية/مشاريع/مهام/تفضيلات دائمة بعد قتل العملية | مُنفّذ | `core/CoreModels.kt`, `core/ChatMemoryStore.kt` | `ChatMemoryAcceptanceTest.memoryPersistsAcrossProcessRestartAndExcludesUnrelatedProject` | تشغيل Gradle/CI |
| تصحيح الحقائق (`أحمد` ← `محمود`) وإبطال الملخصات | مُنفّذ | `core/ChatMemoryStore.kt`, `core/AssistantOrchestrator.kt` | `ChatMemoryAcceptanceTest.correctingNameSupersedesOldFactAndInvalidatesSummary` | تشغيل Gradle/CI |
| منع إحياء المحذوف أثناء طلب API معلّق (`wipeEpoch`) | مُنفّذ | `core/ChatMemoryStore.kt`, `core/AssistantOrchestrator.kt` | `ChatMemoryAcceptanceTest.wipeDuringPendingApiCallPreventsResurrection` | تشغيل Gradle/CI |
| محادثة مؤقتة وحظر حفظ الأسرار/OTP | مُنفّذ | `core/ChatMemoryStore.kt` (`MemorySafetyGuard`) | `ChatMemoryAcceptanceTest.ephemeralConversationAndSecretsLeaveZeroTrace` | تشغيل Gradle/CI |
| تبديل المزوّد مع الحفاظ على التاريخ والذاكرة | مُنفّذ | `core/AssistantOrchestrator.kt`, `core/ProviderCapabilitiesCatalog.kt` | `ChatMemoryAcceptanceTest.providerSwitchKeepsHistoryAndMemory` | اختبار بمفتاح حقيقي |
| نسيان المعلومة (`انسَ`) والترحيل لمرة واحدة من `long_term_memory.json` | مُنفّذ | `core/AssistantOrchestrator.kt`, `core/ChatMemoryStore.kt` | `forgetCommandRemovesFactAndPreventsRecall`, `legacyMigrationRunsExactlyOnce` | تشغيل Gradle/CI |
| شات + مهام + مركز ذاكرة + إعدادات بـ Compose (4 تبويبات) | مُنفّذ | `ui/NawafChatMemoryApp.kt`, `ui/NawafComposeActivity.kt` | موصول بالمدخل الرئيسي `LAUNCHER` | اختبار بصري + TalkBack على هاتف |
| عدادات الاستهلاك الفعلية (`غير متاح` عند غياب التوكنز) | مُنفّذ | `ui/NawafChatMemoryApp.kt`, `core/CoreModels.kt` | مربوط بـ `UsageRecord` و`LocalDiagnostics` | اختبار API فعلي |
| Koog `1.5.0` / `LiteRT-LM` / `Meta Muse Spark` | موثّق ومعزول | `docs/INTEGRATIONS.md`, `core/AssistantOrchestrator.kt` | واجهات قابلة للاستبدال بلا تضخيم APK | وصل Koog بعد تفويض CI |
