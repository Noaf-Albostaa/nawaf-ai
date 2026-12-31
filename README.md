# نواف إي آي (Nawaf AI)

مساعد هاتف ذكي مستقل باللغة العربية (**RTL**) بهوية **Manasa Digital** — يتحدث معك، يفهم الشاشة، ينفّذ المهام داخل التطبيقات، ويوفر التكلفة عبر التوجيه الذكي.

## الهوية البصرية (Manasa Digital)
- **اللون الأساسي**: أحمر Manasa `#E31E24` (لمسة واحدة بارزة في كل شاشة)
- **النصوص والعناوين**: حبر أسود `#111111`
- **الخلفية الغالبة**: أبيض `#FFFFFF`
- **البطاقات والتنبيهات**: وردي ناعم `#FDECEC`
- **النصوص الثانوية**: رمادي `#6B7280`
- **الخطوط**: `Cairo` (700/800) للعناوين والأزرار والأرقام والإنجليزية، و`Almarai` (400/700) للنصوص والفقرات

## المزايا الرئيسية
- **بناء مستقل 100%** مباشرة عبر GitHub Actions (لا يعتمد على سحب أي مستودع خارجي)
- **وضع سريع وتوفير تكلفة (`CostOptimizer`)**: يوجّه المهام بين التنفيذ المحلي الفوري (`0ms`)، القراءة النصية للشاشة بدون صورة لتوفير التوكنز، والتصعيد للرؤية فقط عند الحاجة
- **مقابلة تعارف (`OnboardingActivity`)** + **واجهة رئيسية مخصصة (`NawafHomeActivity`)** + **أوامر أوفلاين (`NawafOffline`)**
- **إدارة اعتمادات حديثة**: Gradle Version Catalog (`android/gradle/libs.versions.toml`)
- **دعم متعدد لمزودي الذكاء الاصطناعي**: Gemini Live، OpenAI Realtime، OpenRouter، ChatGPT، DeepSeek، Gemini Flash، وClaude Bridge

## التنزيل والتثبيت
1. افتح تبويب **[Actions](https://github.com/Noaf-Albostaa/nawaf-ai/actions)** في المستودع.
2. اختر أحدث تشغيل ناجح لـ **Build Nawaf AI APK**.
3. حمّل **`NawafAI-android-...`** من قسم **Artifacts** وثبّت **`NawafAI.apk`** على هاتف أندرويد (Android 11+).

## هيكل المستودع
```text
nawaf-ai/
├── .github/workflows/build.yml   # بناء تلقائي مستقل لـ NawafAI.apk
├── android/                      # تطبيق Android (Kotlin + Manasa UI + CostOptimizer + Fonts)
├── bridge/                       # جسر Claude المحلي الاختياري
└── tools/                        # أدوات مساعدة
```
