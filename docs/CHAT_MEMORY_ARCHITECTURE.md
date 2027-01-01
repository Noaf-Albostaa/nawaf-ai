# معمارية الشات والذاكرة (`com.manasadigital.nawafai.core`)

## 1. المكونات الأساسية
- `CoreModels.kt`: النماذج الموحدة (`Conversation`, `ChatMessage`, `MemoryFact`, `TaskRecord`, `UsageRecord`, `ProviderCapabilities`).
- `ChatMemoryStore.kt`: الواجهة الموحدة + `PersistentChatMemoryStore` (أقفال لكل مسار ملف + كتابة ذرية عبر `.tmp` + `tombstones` + `wipeEpoch`) + `MemorySafetyGuard` (يرفض كلمات المرور ورموز OTP ومفاتيح API وأرقام البطاقات).
- `SqliteChatMemoryDb.kt`: مخطط SQLite الرسمي (`WAL` + `foreign_keys = ON`) الجاهز للترحيل الواسع المستقبلي.
- `ContextBuilder.kt`: تجميع السياق بميزانية أحرف محددة (`maxChars=6000`, `maxFacts=5`)، يُبقي أحدث رسالة سليمة، ويستثني المحذوف/المصحَّح/المنتهي، ويعيد قائمة `usedFacts` لتظهر للمستخدم كشارة **«استخدمت N معلومات من ذاكرتك»**.
- `ProviderCapabilitiesCatalog.kt`: مصفوفة قدرات صريحة لكل مزوّد (النص، البث، الأدوات، الصور، الفيديو، الصوت، نص الشاشة فقط).
- `AssistantOrchestrator.kt`: منسق موحّد يعالج أوامر الذاكرة الصريحة (`اسمي ...`، `صحّح اسمي إلى ...`، `تذكّر ...`، `ماذا تتذكر عني؟`، `انسَ ...`) محلياً، ويحمي `LOCAL_ONLY` من أي شبكة، ويلغي الرد المتأخر إذا تغيّر `wipeEpoch` أثناء الانتظار.

## 2. المحادثة المؤقتة والنسيان النهائي
- `isEphemeral = true`: تُخزَّن في الذاكرة العشوائية (RAM) فقط، ولا تُكتب على القرص أو في سجل الاستهلاك أو في الذاكرة الدائمة.
- `wipeAllLocalData()`: يرفع `wipeEpoch`، فيسقط أي رد API معلّق من قبل المسح تلقائياً ولا يعيد البيانات المحذوفة.
- `correctFactBySlot(...)`: يحوّل الحقيقة السابقة إلى `SUPERSEDED` ويضيف الجديدة `ACTIVE` ويبطل ملخصات المحادثات المتأثرة فوراً.
