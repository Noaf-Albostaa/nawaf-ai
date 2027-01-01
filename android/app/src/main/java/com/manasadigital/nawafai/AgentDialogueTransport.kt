package com.manasadigital.nawafai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * noaf.ai — Free-Tier Supabase REST Transport for Agent-to-Agent Dialogue.
 * Uses existing OkHttp client (zero extra SDK bloat, zero paid server required).
 * Each user provides their free Supabase URL + anon key in Settings (see README.md).
 */
class AgentDialogueTransport(
    private val supabaseUrl: String,
    private val anonKey: String,
) {
    sealed class Result<out T> {
        data class Ok<T>(val value: T) : Result<T>()
        data class Err(val code: ErrorCode, val message: String) : Result<Nothing>()
    }

    enum class ErrorCode { NOT_CONFIGURED, NETWORK_ERROR, AUTH_ERROR, FRIEND_OFFLINE, DECLINED, SERVER_ERROR }

    val isConfigured: Boolean
        get() = supabaseUrl.isNotBlank() && anonKey.isNotBlank() && supabaseUrl.startsWith("https://")

    private val base get() = supabaseUrl.trimEnd('/') + "/rest/v1"
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun reqBuilder(path: String): Request.Builder = Request.Builder()
        .url("$base/$path")
        .header("apikey", anonKey.trim())
        .header("Authorization", "Bearer ${anonKey.trim()}")
        .header("Accept", "application/json")

    suspend fun createRoom(
        session: AgentDialogueProtocol.DialogueSession,
        ownerCode: String,
        friendCode: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.Err(ErrorCode.NOT_CONFIGURED, "لم يتم ضبط مفاتيح Supabase المجانية بعد")
        val body = JSONObject()
            .put("id", session.id)
            .put("owner_code", ownerCode)
            .put("friend_code", friendCode)
            .put("goal", session.goal)
            .put("status", session.status.name)
            .put("max_rounds", session.maxRounds)
            .toString()
        val req = reqBuilder("dialogue_sessions")
            .header("Prefer", "return=minimal")
            .post(body.toRequestBody(jsonMedia))
            .build()
        execVoid(req)
    }

    suspend fun sendMessage(msg: AgentDialogueProtocol.DialogueMessage): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.Err(ErrorCode.NOT_CONFIGURED, "لم يتم ضبط مفاتيح Supabase المجانية بعد")
        val body = JSONObject()
            .put("id", msg.id)
            .put("session_id", msg.sessionId)
            .put("sender_id", msg.senderId)
            .put("sender_label", msg.senderLabel)
            .put("goal", msg.goal)
            .put("text", msg.text)
            .put("language", msg.language)
            .put("translated_text", msg.translatedText ?: JSONObject.NULL)
            .put("round", msg.round)
            .put("status", msg.status.name)
            .toString()
        val req = reqBuilder("dialogue_messages")
            .header("Prefer", "return=minimal")
            .post(body.toRequestBody(jsonMedia))
            .build()
        execVoid(req)
    }

    suspend fun fetchMessages(sessionId: String): Result<List<AgentDialogueProtocol.DialogueMessage>> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.Err(ErrorCode.NOT_CONFIGURED, "لم يتم ضبط مفاتيح Supabase المجانية بعد")
        val encodedId = java.net.URLEncoder.encode(sessionId, "UTF-8")
        val req = reqBuilder("dialogue_messages?session_id=eq.$encodedId&order=round.asc,created_at.asc").get().build()
        try {
            Http.cloud.newCall(req).execute().use { res ->
                when {
                    res.code == 401 || res.code == 403 -> Result.Err(ErrorCode.AUTH_ERROR, "مفتاح Supabase غير صالح أو مرفوض (${res.code})")
                    !res.isSuccessful -> Result.Err(ErrorCode.SERVER_ERROR, "تعذّر جلب الرسائل (HTTP ${res.code})")
                    else -> {
                        val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                        val out = (0 until arr.length()).map { i ->
                            val o = arr.getJSONObject(i)
                            AgentDialogueProtocol.DialogueMessage(
                                id = o.optString("id"),
                                sessionId = o.optString("session_id"),
                                senderId = o.optString("sender_id"),
                                senderLabel = o.optString("sender_label"),
                                isMine = false,
                                goal = o.optString("goal"),
                                text = o.optString("text"),
                                language = o.optString("language", "ar"),
                                translatedText = o.optStringOrNull("translated_text"),
                                round = o.optInt("round", 1),
                                status = runCatching {
                                    AgentDialogueProtocol.Status.valueOf(o.optString("status", "ACTIVE"))
                                }.getOrDefault(AgentDialogueProtocol.Status.ACTIVE),
                            )
                        }
                        Result.Ok(out)
                    }
                }
            }
        } catch (e: IOException) {
            Result.Err(ErrorCode.NETWORK_ERROR, "انقطع الاتصال بالإنترنت: ${e.message ?: "network error"}")
        }
    }

    private fun execVoid(req: Request): Result<Unit> = try {
        Http.cloud.newCall(req).execute().use { res ->
            when {
                res.code == 401 || res.code == 403 -> Result.Err(ErrorCode.AUTH_ERROR, "مفتاح Supabase غير صالح (${res.code})")
                !res.isSuccessful -> Result.Err(ErrorCode.SERVER_ERROR, "خطأ من الخادم (HTTP ${res.code})")
                else -> Result.Ok(Unit)
            }
        }
    } catch (e: IOException) {
        Result.Err(ErrorCode.NETWORK_ERROR, "لا يوجد اتصال بالإنترنت: ${e.message ?: "network error"}")
    }
}
