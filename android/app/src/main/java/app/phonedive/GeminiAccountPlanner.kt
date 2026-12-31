package app.phonedive

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * Gemini planner authenticated with the user's own Google Account (OAuth 2.0 PKCE, no API key).
 * Uses Cloud Code Assist endpoints:
 *   1. POST https://cloudcode-pa.googleapis.com/v1internal:loadCodeAssist -> resolve project id
 *   2. POST https://cloudcode-pa.googleapis.com/v1internal:streamGenerateContent?alt=sse
 */
class GeminiAccountPlanner(
    private val auth: GeminiAccountAuth,
    private val model: String,
) : Planner {
    override val name = "gemini_account:$model"

    companion object {
        private const val BASE_URL = "https://cloudcode-pa.googleapis.com/v1internal"
        private const val LOAD_CODE_ASSIST_URL = "$BASE_URL:loadCodeAssist"
        private const val STREAM_URL = "$BASE_URL:streamGenerateContent?alt=sse"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        internal fun parseProjectId(jsonRaw: String): String? = runCatching {
            val obj = JSONObject(jsonRaw)
            val companion = obj.opt("cloudaicompanionProject")
            when (companion) {
                is String -> companion.takeIf { it.isNotBlank() }
                is JSONObject -> companion.optString("id").takeIf { it.isNotBlank() }
                else -> obj.optString("projectId").takeIf { it.isNotBlank() }
            }
        }.getOrNull()

        internal fun extractSseText(sseJson: String): String? = runCatching {
            val root = JSONObject(sseJson)
            val payload = root.optJSONObject("response") ?: root
            val partsArr = payload.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return null
            buildString {
                for (i in 0 until partsArr.length()) {
                    val p = partsArr.getJSONObject(i)
                    if (!p.optBoolean("thought", false)) {
                        p.optStringOrNull("text")?.let { append(it) }
                    }
                }
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    override suspend fun stream(turn: Turn, onText: (String) -> Unit) {
        var token = auth.bearerToken()
        var projectId = ensureProjectId(token, allowRetryOn401 = true)
        val body = buildRequestBody(projectId, turn)
        try {
            executeStream(token, body, onText)
        } catch (e: UnauthorizedException) {
            // Auto-refresh once on expired token, then retry cleanly.
            token = auth.forceRefresh()
            projectId = ensureProjectId(token, allowRetryOn401 = false)
            executeStream(token, buildRequestBody(projectId, turn), onText)
        }
    }

    private class UnauthorizedException : Exception()

    private suspend fun ensureProjectId(initialToken: String, allowRetryOn401: Boolean): String {
        auth.cachedProjectId()?.let { return it }
        var token = initialToken
        repeat(if (allowRetryOn401) 2 else 1) { attempt ->
            val payload = JSONObject()
                .put("metadata", JSONObject()
                    .put("ideType", "IDE_UNSPECIFIED")
                    .put("platform", "PLATFORM_UNSPECIFIED")
                    .put("pluginType", "GEMINI"))
                .toString()
            val req = Request.Builder()
                .url(LOAD_CODE_ASSIST_URL)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            try {
                val resPair = withContext(Dispatchers.IO) {
                    val call = Http.cloud.newCall(req)
                    val reg = coroutineContext.job.invokeOnCompletion { runCatching { call.cancel() } }
                    try {
                        call.execute().use { res -> res.code to res.body?.string().orEmpty() }
                    } finally {
                        reg.dispose()
                    }
                }
                val (code, raw) = resPair
                if (code == 401 && attempt == 0 && allowRetryOn401) {
                    token = auth.forceRefresh()
                    return@repeat
                }
                if (code == 401) throw PlannerError("انتهت جلسة Google — سجّل الدخول مرة أخرى")
                if (code == 429) throw PlannerError("تجاوزت حصة الاستخدام (Quota) لحساب Google — حاول لاحقاً")
                if (code !in 200..299) {
                    throw PlannerError("Gemini Account loadCodeAssist HTTP $code: ${raw.take(200)}".trim())
                }
                val pid = parseProjectId(raw)
                    ?: throw PlannerError("لم يتم العثور على project id لحساب Google هذا")
                auth.saveProjectId(pid)
                return pid
            } catch (e: PlannerError) {
                throw e
            } catch (e: IOException) {
                throw PlannerError("خطأ شبكة أثناء الاتصال بحساب Google: ${e.message ?: "network error"}")
            }
        }
        throw PlannerError("تعذّر جلب project id من Google")
    }

    private fun buildRequestBody(projectId: String, turn: Turn): String {
        val parts = JSONArray().put(JSONObject().put("text", turn.text))
        turn.image?.let {
            parts.put(JSONObject().put("inlineData", JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", it)))
        }
        val genCfg = JSONObject()
            .put("temperature", 0.15)
            .put("maxOutputTokens", if (turn.thinking) 1600 else 700)
        val innerRequest = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", turn.system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", genCfg)
        return JSONObject()
            .put("project", projectId)
            .put("model", model)
            .put("request", innerRequest)
            .toString()
    }

    private suspend fun executeStream(token: String, body: String, onText: (String) -> Unit) {
        val req = Request.Builder()
            .url(STREAM_URL)
            .header("Authorization", "Bearer $token")
            .header("Accept", "text/event-stream")
            .post(body.toRequestBody(JSON_MEDIA))
            .build()
        try {
            withContext(Dispatchers.IO) {
                val call = Http.cloud.newCall(req)
                val reg = coroutineContext.job.invokeOnCompletion { runCatching { call.cancel() } }
                try {
                    call.execute().use { res ->
                        when (res.code) {
                            401 -> throw UnauthorizedException()
                            429 -> throw PlannerError("تجاوزت حصة الاستخدام (Quota) لحساب Google — حاول لاحقاً")
                        }
                        if (!res.isSuccessful) {
                            val err = res.body?.string()?.take(300).orEmpty()
                            throw PlannerError("Gemini Account HTTP ${res.code} $err".trim())
                        }
                        val reader = res.body?.charStream()?.buffered() ?: return@use
                        while (true) {
                            coroutineContext.ensureActive()
                            val line = reader.readLine() ?: break
                            if (!line.startsWith("data:")) continue
                            val data = line.substring(5).trim()
                            if (data.isEmpty() || data == "[DONE]") continue
                            val text = extractSseText(data)
                            if (!text.isNullOrEmpty()) onText(text)
                        }
                    }
                } finally {
                    reg.dispose()
                }
            }
        } catch (e: UnauthorizedException) {
            throw e
        } catch (e: PlannerError) {
            throw e
        } catch (e: IOException) {
            throw PlannerError("انقطع الاتصال بخدمة Gemini (Google account): ${e.message ?: "network error"}")
        }
    }
}
