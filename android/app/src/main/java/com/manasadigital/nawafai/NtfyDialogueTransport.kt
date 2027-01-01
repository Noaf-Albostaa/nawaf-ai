package com.manasadigital.nawafai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest

/**
 * noaf.ai — Zero-Setup Free Relay using open-source ntfy.sh over existing OkHttp.
 * - Zero account required, zero API keys, zero paid server ($0 developer cost).
 * - Adds ~0 bytes of dependency bloat (reuses OkHttp already bundled in the app).
 * - Uses a deterministic, opaque high-entropy topic hash per session.
 */
object NtfyDialogueTransport {

    private const val BASE_URL = "https://ntfy.sh"
    private val JSON_MEDIA = "text/plain; charset=utf-8".toMediaType()

    /** Builds a private-by-obscurity, deterministic topic name for a dialogue session. */
    fun topicForSession(sessionId: String, ownerCode: String, friendCode: String): String {
        val pair = listOf(ownerCode.trim().uppercase(), friendCode.trim().uppercase()).sorted().joinToString("-")
        val seed = "noaf-ai-dlg|$sessionId|$pair"
        val hash = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val hex = hash.take(12).joinToString("") { "%02x".format(it) }
        return "noaf-$hex"
    }

    suspend fun sendMessage(
        topic: String,
        msg: AgentDialogueProtocol.DialogueMessage,
    ): AgentDialogueTransport.Result<Unit> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$BASE_URL/$topic")
            .header("Title", "noaf.ai dialogue")
            .post(msg.toJson().toString().toRequestBody(JSON_MEDIA))
            .build()
        try {
            Http.cloud.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    AgentDialogueTransport.Result.Ok(Unit)
                } else {
                    AgentDialogueTransport.Result.Err(
                        AgentDialogueTransport.ErrorCode.SERVER_ERROR,
                        "تعذّر الإرسال عبر ntfy.sh (HTTP ${res.code})",
                    )
                }
            }
        } catch (e: IOException) {
            AgentDialogueTransport.Result.Err(
                AgentDialogueTransport.ErrorCode.NETWORK_ERROR,
                "انقطع الاتصال بالإنترنت: ${e.message ?: "network error"}",
            )
        }
    }

    suspend fun fetchMessages(
        topic: String,
    ): AgentDialogueTransport.Result<List<AgentDialogueProtocol.DialogueMessage>> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$BASE_URL/$topic/json?poll=1&since=all")
            .get()
            .build()
        try {
            Http.cloud.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext AgentDialogueTransport.Result.Err(
                        AgentDialogueTransport.ErrorCode.SERVER_ERROR,
                        "تعذّر جلب الرسائل عبر ntfy.sh (HTTP ${res.code})",
                    )
                }
                val raw = res.body?.string().orEmpty()
                val out = ArrayList<AgentDialogueProtocol.DialogueMessage>()
                for (line in raw.lineSequence()) {
                    if (line.isBlank()) continue
                    runCatching {
                        val ev = JSONObject(line)
                        if (ev.optString("event") != "message") return@runCatching
                        val payload = ev.optString("message")
                        if (payload.isBlank()) return@runCatching
                        out += AgentDialogueProtocol.DialogueMessage.fromJson(JSONObject(payload))
                    }
                }
                AgentDialogueTransport.Result.Ok(out)
            }
        } catch (e: IOException) {
            AgentDialogueTransport.Result.Err(
                AgentDialogueTransport.ErrorCode.NETWORK_ERROR,
                "لا يوجد اتصال بالإنترنت: ${e.message ?: "network error"}",
            )
        }
    }
}
