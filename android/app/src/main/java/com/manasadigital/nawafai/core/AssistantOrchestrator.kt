package com.manasadigital.nawafai.core

import com.manasadigital.nawafai.ExecutionMode
import com.manasadigital.nawafai.LocalIntentModel
import com.manasadigital.nawafai.LocalPolicyGuard
import com.manasadigital.nawafai.LongTermMemory
import com.manasadigital.nawafai.ScamGuard
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Optional isolated interface for local LLM runtimes (e.g. LiteRT-LM in an optional flavor/module).
 * Keeps the base API-first APK tiny with zero mandatory model download.
 */
interface LocalModelAdapter {
    val adapterName: String
    val isAvailable: Boolean
    val statusNoteAr: String
    fun generate(systemPrompt: String, userText: String): Result<String>
}

/** Honest placeholder marking LiteRT-LM as experimental/optional until bundled in a dedicated module. */
object LiteRtLmExperimentalStub : LocalModelAdapter {
    override val adapterName: String = "LiteRT-LM (اختياري / تجريبي)"
    override val isAvailable: Boolean = false
    override val statusNoteAr: String = "غير مضمّن في البناء الأساسي للحفاظ على حجم APK صغيراً (26.8 MB). يعمل حالياً بمصنّف الأوامر المحلي أو مزوّد API."
    override fun generate(systemPrompt: String, userText: String): Result<String> =
        Result.failure(UnsupportedOperationException("LiteRT-LM optional module not installed"))
}

data class ChatCompletionRequest(
    val providerId: String,
    val modelId: String,
    val apiKey: String,
    val systemPrompt: String,
    val messages: List<ChatMessage>,
)

data class ChatCompletionResponse(
    val text: String,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val latencyMs: Long = 0L,
)

/**
 * Single replaceable transport interface for LLM chat providers (and future JetBrains Koog 1.5.0 adapter).
 */
interface ChatProviderTransport {
    fun complete(req: ChatCompletionRequest): Result<ChatCompletionResponse>
}

/**
 * Real OpenAI-compatible HTTP chat transport (supports OpenRouter, DeepSeek, Meta Muse Spark official API).
 * Strictly enforces LocalPolicyGuard before sending any bytes!
 */
class OpenAiCompatibleChatTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build(),
) : ChatProviderTransport {

    private fun endpointFor(providerId: String): String? = when (providerId) {
        "openrouter" -> "https://openrouter.ai/api/v1/chat/completions"
        "deepseek" -> "https://api.deepseek.com/v1/chat/completions"
        "meta_muse_spark" -> "https://api.meta.ai/v1/chat/completions"
        else -> null
    }

    override fun complete(req: ChatCompletionRequest): Result<ChatCompletionResponse> {
        val startMs = System.currentTimeMillis()
        return runCatching {
            val endpoint = endpointFor(req.providerId)
                ?: throw IllegalArgumentException(
                    "المزوّد «${req.providerId}» غير مدعوم في محرك الشات النصي هذا. لم يُرسل مفتاحك لأي عنوان آخر."
                )
            LocalPolicyGuard.requireNetworkAiAllowed("chat:${req.providerId}")
            val msgsJson = JSONArray()
            if (req.systemPrompt.isNotBlank()) {
                msgsJson.put(JSONObject().put("role", "system").put("content", req.systemPrompt))
            }
            for (m in req.messages) {
                val role = when (m.role) {
                    MessageRole.USER -> "user"
                    MessageRole.ASSISTANT -> "assistant"
                    MessageRole.TOOL -> "user"
                }
                msgsJson.put(JSONObject().put("role", role).put("content", m.content))
            }
            val bodyJson = JSONObject()
                .put("model", req.modelId)
                .put("messages", msgsJson)
                .toString()

            val httpReq = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer ${req.apiKey}")
                .header("Content-Type", "application/json")
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(httpReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}: ${raw.take(180)}")
                }
                val root = JSONObject(raw)
                val choice = root.getJSONArray("choices").getJSONObject(0)
                val content = choice.getJSONObject("message").getString("content").trim()
                val usage = root.optJSONObject("usage")
                ChatCompletionResponse(
                    text = content,
                    promptTokens = usage?.optInt("prompt_tokens", -1)?.takeIf { it >= 0 },
                    completionTokens = usage?.optInt("completion_tokens", -1)?.takeIf { it >= 0 },
                    latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L),
                )
            }
        }
    }
}

/**
 * Single-agent orchestrator unifying memory commands, local intent model, privacy locks,
 * wipe-epoch cancellation, and API chat completion (no second competing phone-tapping loop!).
 */
class AssistantOrchestrator(
    private val store: ChatMemoryStore,
    private val transport: ChatProviderTransport,
    private val localModel: LocalIntentModel? = null,
) {
    data class TurnResult(
        val assistantMessage: ChatMessage,
        val usedFacts: List<MemoryFact>,
        val memoryChanged: Boolean = false,
        val droppedDueToWipe: Boolean = false,
    )

    fun handleUserTurn(
        conversation: Conversation,
        rawText: String,
        mode: ExecutionMode,
        providerId: String,
        modelId: String,
        apiKey: String,
        memoryEnabled: Boolean = true,
    ): TurnResult {
        val text = rawText.trim()
        val wipeEpoch = store.currentWipeEpoch()
        val requestId = UUID.randomUUID().toString()

        val userMsg = ChatMessage(
            conversationId = conversation.id,
            role = MessageRole.USER,
            content = text,
            providerId = if (mode == ExecutionMode.LOCAL_ONLY) "local_only" else providerId,
            modelId = modelId,
            status = MessageStatus.COMPLETED,
        )
        store.appendMessage(userMsg, wipeEpoch)

        // 1. Handle explicit Arabic memory commands locally first (zero API spend!)
        val norm = LongTermMemory.normalizeArabic(text)
        when {
            norm.startsWith("صحح اسمي الي ") || norm.startsWith("اسمي اصبح ") -> {
                val newName = text.substringAfterLast("إلى").substringAfterLast("الي").substringAfterLast("أصبح").trim()
                if (newName.isNotEmpty() && !conversation.isEphemeral) {
                    val corrected = store.correctFactBySlot(
                        slotKey = "user.name",
                        newText = "اسم المستخدم: $newName",
                        kind = MemoryKind.PERSONAL,
                        sourceMessageId = userMsg.id,
                        conversationId = conversation.id,
                    )
                    if (corrected != null) {
                        val reply = ChatMessage(
                            conversationId = conversation.id,
                            role = MessageRole.ASSISTANT,
                            content = "تم تحديث اسمك إلى «$newName» وإبطال المعلومة القديمة من الذاكرة والملخصات.",
                            providerId = "local_only",
                            usedMemoryIds = listOf(corrected.id),
                        )
                        store.appendMessage(reply, wipeEpoch)
                        return TurnResult(reply, listOf(corrected), memoryChanged = true)
                    }
                }
            }
            norm.startsWith("اسمي ") && !conversation.isEphemeral -> {
                val name = text.substringAfter(" ").trim()
                if (name.isNotEmpty() && name.length <= 40) {
                    val saved = store.correctFactBySlot(
                        slotKey = "user.name",
                        newText = "اسم المستخدم: $name",
                        kind = MemoryKind.PERSONAL,
                        sourceMessageId = userMsg.id,
                        conversationId = conversation.id,
                    )
                    if (saved != null) {
                        val reply = ChatMessage(
                            conversationId = conversation.id,
                            role = MessageRole.ASSISTANT,
                            content = "تشرفنا يا $name! حفظت اسمك في ذاكرتك المحلية.",
                            providerId = "local_only",
                            usedMemoryIds = listOf(saved.id),
                        )
                        store.appendMessage(reply, wipeEpoch)
                        return TurnResult(reply, listOf(saved), memoryChanged = true)
                    }
                }
            }
            norm.startsWith("تذكر ") -> {
                val memo = text.substringAfter(" ").trim()
                if (conversation.isEphemeral) {
                    val reply = ChatMessage(
                        conversationId = conversation.id,
                        role = MessageRole.ASSISTANT,
                        content = "هذه محادثة مؤقتة — لا أكتب فيها أي ذاكرة دائمة.",
                        providerId = "local_only",
                    )
                    store.appendMessage(reply, wipeEpoch)
                    return TurnResult(reply, emptyList())
                }
                val saved = store.saveFact(
                    MemoryFact(
                        kind = MemoryKind.PERSONAL,
                        text = memo,
                        sourceMessageId = userMsg.id,
                        sourceConversationId = conversation.id,
                    ),
                    expectedWipeEpoch = wipeEpoch,
                )
                val body = if (saved != null) {
                    "حفظت هذه المعلومة في ذاكرتك المحلية: «$memo»"
                } else {
                    "لم أحفظ هذا النص لأنه يحتوي على بيانات حساسة (مثل كلمة مرور أو رمز تحقق أو مفتاح)."
                }
                val reply = ChatMessage(
                    conversationId = conversation.id,
                    role = MessageRole.ASSISTANT,
                    content = body,
                    providerId = "local_only",
                    usedMemoryIds = if (saved != null) listOf(saved.id) else emptyList(),
                )
                store.appendMessage(reply, wipeEpoch)
                return TurnResult(reply, listOfNotNull(saved), memoryChanged = saved != null)
            }
            norm.contains("ماذا تتذكر عني") || norm.contains("شو بتتذكر عني") -> {
                val facts = store.listFacts()
                val body = if (facts.isEmpty()) {
                    "لا توجد ذكريات محفوظة عنك حالياً."
                } else {
                    "الذكريات الفعّالة حالياً:\n" + facts.take(10).joinToString("\n") { "• ${it.text}" }
                }
                val reply = ChatMessage(
                    conversationId = conversation.id,
                    role = MessageRole.ASSISTANT,
                    content = body,
                    providerId = "local_only",
                    usedMemoryIds = facts.take(10).map { it.id },
                )
                store.appendMessage(reply, wipeEpoch)
                return TurnResult(reply, facts.take(10))
            }
            norm.startsWith("انسي ") || norm.startsWith("انس ") || norm.startsWith("احذف معلومه ") -> {
                val target = norm.substringAfter(" ").trim()
                val matches = store.listFacts(query = target)
                var removed = 0
                for (f in matches) if (store.deleteFact(f.id)) removed++
                val body = if (removed > 0) {
                    "تم نسيان $removed معلومة مطابقة وحذفها من الذاكرة والملخصات."
                } else {
                    "لم أجد معلومة محفوظة مطابقة لـ «$target»."
                }
                val reply = ChatMessage(
                    conversationId = conversation.id,
                    role = MessageRole.ASSISTANT,
                    content = body,
                    providerId = "local_only",
                )
                store.appendMessage(reply, wipeEpoch)
                return TurnResult(reply, emptyList(), memoryChanged = removed > 0)
            }
            norm.contains("http://") || norm.contains("https://") || norm.contains("احتيال") -> {
                val verdict = ScamGuard.formatArabicVerdict(ScamGuard.analyze(text))
                val reply = ChatMessage(
                    conversationId = conversation.id,
                    role = MessageRole.ASSISTANT,
                    content = verdict,
                    providerId = "local_only",
                )
                store.appendMessage(reply, wipeEpoch)
                return TurnResult(reply, emptyList())
            }
        }

        // 2. Build strictly budgeted context with active, non-expired relevant memories.
        val ctx = ContextBuilder.build(
            store = store,
            conversation = conversation,
            latestUserText = text,
            memoryEnabled = memoryEnabled,
        )

        // 3. LOCAL_ONLY mode: zero external network calls, ever!
        if (mode == ExecutionMode.LOCAL_ONLY) {
            val pred = localModel?.predict(text)
            val replyText = if (pred != null && pred.accepted) {
                "فهمت طلبك محلياً (${pred.skillId} · ثقة ${(pred.confidence * 100).toInt()}%). لم يُرسل أي شيء خارج جهازك."
            } else {
                "أنا في الوضع المحلي (مصنّف أوامر فقط بلا شبكة). لحوار نصي شامل، اختر مزوّد API من الإعدادات."
            }
            val reply = ChatMessage(
                conversationId = conversation.id,
                role = MessageRole.ASSISTANT,
                content = replyText,
                providerId = "local_only",
                usedMemoryIds = ctx.usedFacts.map { it.id },
            )
            store.appendMessage(reply, wipeEpoch)
            return TurnResult(reply, ctx.usedFacts)
        }

        // 4. API chat mode (only when user explicitly chose a cloud mode + configured a key)
        if (apiKey.isBlank()) {
            val reply = ChatMessage(
                conversationId = conversation.id,
                role = MessageRole.ASSISTANT,
                content = "لم يتم ضبط مفتاح لـ $providerId بعد. أضف المفتاح من تبويب الإعدادات.",
                providerId = providerId,
                status = MessageStatus.FAILED,
            )
            store.appendMessage(reply, wipeEpoch)
            return TurnResult(reply, emptyList())
        }

        val resp = transport.complete(
            ChatCompletionRequest(
                providerId = providerId,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = ctx.systemPrompt,
                messages = ctx.messages,
            )
        )

        // CRITICAL: Never resurrect deleted/wiped data if wipeAllLocalData() ran while request was in flight!
        if (store.currentWipeEpoch() != wipeEpoch) {
            val dropped = ChatMessage(
                conversationId = conversation.id,
                role = MessageRole.ASSISTANT,
                content = "تم إلغاء الرد لأنك مسحت البيانات المحلية أثناء الانتظار.",
                providerId = providerId,
                status = MessageStatus.STOPPED,
            )
            return TurnResult(dropped, emptyList(), droppedDueToWipe = true)
        }

        return resp.fold(
            onSuccess = { ok ->
                if (!conversation.isEphemeral) {
                    store.recordUsage(
                        UsageRecord(
                            requestId = requestId,
                            providerId = providerId,
                            modelId = modelId,
                            promptTokens = ok.promptTokens,
                            completionTokens = ok.completionTokens,
                            latencyMs = ok.latencyMs,
                            failed = false,
                        )
                    )
                }
                val reply = ChatMessage(
                    conversationId = conversation.id,
                    role = MessageRole.ASSISTANT,
                    content = ok.text,
                    providerId = providerId,
                    modelId = modelId,
                    status = MessageStatus.COMPLETED,
                    usedMemoryIds = ctx.usedFacts.map { it.id },
                )
                store.appendMessage(reply, wipeEpoch)
                TurnResult(reply, ctx.usedFacts)
            },
            onFailure = { err ->
                if (!conversation.isEphemeral) {
                    store.recordUsage(
                        UsageRecord(
                            requestId = requestId,
                            providerId = providerId,
                            modelId = modelId,
                            failed = true,
                        )
                    )
                }
                val reply = ChatMessage(
                    conversationId = conversation.id,
                    role = MessageRole.ASSISTANT,
                    content = "تعذّر الحصول على رد من $providerId: ${err.message?.take(120)}",
                    providerId = providerId,
                    modelId = modelId,
                    status = MessageStatus.FAILED,
                )
                store.appendMessage(reply, wipeEpoch)
                TurnResult(reply, emptyList())
            }
        )
    }
}
