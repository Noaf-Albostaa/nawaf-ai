package com.manasadigital.nawafai.core

/**
 * Honest capability flags for every supported provider and optional API preview.
 */
object ProviderCapabilitiesCatalog {

    val all: List<ProviderCapabilities> = listOf(
        ProviderCapabilities(
            id = "local_only",
            title = "على جهازي فقط (محلي)",
            supportsText = true, supportsStreaming = false, supportsTools = true,
            supportsImages = false, supportsVideo = false, supportsAudioInput = false,
            requiresNetwork = false, supportsTextOnlyScreen = true,
            noteAr = "يعمل بلا مفتاح API وبلا شبكة وبلا التقاط صور (مصنّف أوامر محلي + قواعد).",
        ),
        ProviderCapabilities(
            id = "openrouter",
            title = "OpenRouter",
            supportsText = true, supportsStreaming = true, supportsTools = true,
            supportsImages = true, supportsVideo = false, supportsAudioInput = false,
            requiresNetwork = true, supportsTextOnlyScreen = true,
            noteAr = "مفتاح واحد لمئات الموديلات النصية والرؤية (حسب الموديل المختار).",
        ),
        ProviderCapabilities(
            id = "deepseek",
            title = "DeepSeek",
            supportsText = true, supportsStreaming = true, supportsTools = true,
            supportsImages = false, supportsVideo = false, supportsAudioInput = false,
            requiresNetwork = true, supportsTextOnlyScreen = true,
            noteAr = "ممتاز للشات السريع وتكلفة منخفضة، نص الشاشة فقط.",
        ),
        ProviderCapabilities(
            id = "gemini_flash",
            title = "Gemini Flash",
            supportsText = true, supportsStreaming = true, supportsTools = true,
            supportsImages = true, supportsVideo = false, supportsAudioInput = false,
            requiresNetwork = true, supportsTextOnlyScreen = true,
            noteAr = "سريع للنص والصور المنتقاة ونص الشاشة فقط.",
        ),
        ProviderCapabilities(
            id = "gemini_live",
            title = "Gemini Live",
            supportsText = true, supportsStreaming = true, supportsTools = true,
            supportsImages = true, supportsVideo = true, supportsAudioInput = true,
            requiresNetwork = true, supportsTextOnlyScreen = true,
            noteAr = "صوت حي مباشر مع مقاطعة + صور/فيديو اختياري.",
        ),
        ProviderCapabilities(
            id = "openai_realtime",
            title = "OpenAI Realtime",
            supportsText = true, supportsStreaming = true, supportsTools = true,
            supportsImages = true, supportsVideo = false, supportsAudioInput = true,
            requiresNetwork = true, supportsTextOnlyScreen = true,
            noteAr = "صوت مباشر 24kHz ومقاطعة فورية + نص الشاشة.",
        ),
        ProviderCapabilities(
            id = "skydive",
            title = "Skydive (فيديو WebRTC)",
            supportsText = false, supportsStreaming = true, supportsTools = true,
            supportsImages = true, supportsVideo = true, supportsAudioInput = true,
            requiresNetwork = true, supportsTextOnlyScreen = false,
            noteAr = "يتطلب مشاركة الشاشة فيديو — معطّل في وضع النص فقط.",
        ),
        ProviderCapabilities(
            id = "meta_muse_spark",
            title = "Meta Muse Spark (API اختياري)",
            supportsText = true, supportsStreaming = true, supportsTools = true,
            supportsImages = true, supportsVideo = false, supportsAudioInput = false,
            requiresNetwork = true, supportsTextOnlyScreen = true,
            noteAr = "متوافق مع صيغة OpenAI عبر api.meta.ai/v1 — يتطلب مفتاح حساب رسمي من Meta.",
        ),
    )

    fun get(id: String): ProviderCapabilities =
        all.firstOrNull { it.id == id } ?: all.first()
}
