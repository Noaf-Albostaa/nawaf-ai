package app.phonedive

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Google Account OAuth 2.0 PKCE authentication for Gemini (Cloud Code Assist API).
 * No API key and no hardcoded client secret — uses only the user/app OAuth client_id.
 */
class GeminiAccountAuth(private val prefs: Prefs) {
    companion object {
        private const val AUTHORIZE = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val TOKEN = "https://oauth2.googleapis.com/token"
        private const val REVOKE = "https://oauth2.googleapis.com/revoke"
        private const val USERINFO = "https://www.googleapis.com/oauth2/v2/userinfo"
        private const val SCOPE = "openid email profile https://www.googleapis.com/auth/cloud-platform"
        private const val CALLBACK_PATH = "/auth/callback"
        const val DEFAULT_MODEL = "gemini-2.5-flash"
        val DEFAULT_MODELS = listOf("gemini-2.5-flash", "gemini-2.5-pro")
    }

    private fun b64url(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    private fun randomToken() = b64url(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private fun sha256(s: String) = b64url(MessageDigest.getInstance("SHA-256").digest(s.toByteArray()))
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /**
     * Launches Chrome Custom Tabs for Google OAuth 2.0 PKCE sign-in, waits on 127.0.0.1 loopback callback,
     * exchanges the code for access_token + refresh_token, stores them encrypted in Prefs, and fetches user email.
     */
    suspend fun signIn(context: Context): String = withContext(Dispatchers.IO) {
        val clientId = prefs.geminiAccountClientId.orEmpty().trim()
        if (clientId.isBlank()) {
            throw PlannerError("أدخل OAuth Client ID أولاً في إعدادات Gemini (Google account)")
        }

        val verifier = randomToken()
        val state = randomToken()

        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            val callback = "http://127.0.0.1:${server.localPort}$CALLBACK_PATH"
            val authUrl = buildString {
                append(AUTHORIZE).append('?')
                append("response_type=code")
                append("&client_id=").append(enc(clientId))
                append("&redirect_uri=").append(enc(callback))
                append("&scope=").append(enc(SCOPE))
                append("&state=").append(enc(state))
                append("&code_challenge=").append(enc(sha256(verifier)))
                append("&code_challenge_method=S256")
                append("&access_type=offline")
                append("&prompt=consent")
            }

            withContext(Dispatchers.Main) {
                val tabs = CustomTabsIntent.Builder().setShowTitle(true).build()
                tabs.launchUrl(context, Uri.parse(authUrl))
            }

            val code = awaitCallback(server, state)
                ?: throw PlannerError("Google sign-in cancelled or timed out")

            val tokenBody = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("code_verifier", verifier)
                .add("client_id", clientId)
                .add("redirect_uri", callback)
                .build()
            val tokenJson = postForm(TOKEN, tokenBody)
            saveTokens(tokenJson)
            prefs.geminiAccountProjectId = null

            val email = runCatching { fetchEmail() }.getOrNull().orEmpty()
            if (email.isNotBlank()) prefs.geminiAccountEmail = email
            email.ifBlank { "Google account" }
        }
    }

    /** Returns a valid bearer token, transparently refreshing if within 45s of expiry. */
    @Synchronized
    fun bearerToken(): String {
        val current = prefs.geminiAccountAccessToken
        val clientId = prefs.geminiAccountClientId
        if (current.isNullOrBlank() || clientId.isNullOrBlank()) {
            throw PlannerError("سجّل الدخول بحساب Google أولاً")
        }
        val now = System.currentTimeMillis() / 1000
        if (now + 45 < prefs.geminiAccountExpiresAt) return current
        return forceRefresh()
    }

    /** Forces a refresh_token exchange and updates encrypted stored tokens. */
    @Synchronized
    fun forceRefresh(): String {
        val clientId = prefs.geminiAccountClientId?.takeIf { it.isNotBlank() }
            ?: throw PlannerError("OAuth Client ID مفقود — أعد تسجيل الدخول")
        val refresh = prefs.geminiAccountRefreshToken?.takeIf { it.isNotBlank() }
            ?: run {
                prefs.clearGeminiAccountTokens()
                throw PlannerError("انتهت جلسة Google — سجّل الدخول مرة أخرى")
            }
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refresh)
            .add("client_id", clientId)
            .build()
        val json = try {
            postForm(TOKEN, form)
        } catch (_: Exception) {
            prefs.clearGeminiAccountTokens()
            throw PlannerError("فشل تجديد جلسة Google — سجّل الدخول مرة أخرى")
        }
        saveTokens(json)
        return prefs.geminiAccountAccessToken ?: throw PlannerError("Google access token missing")
    }

    fun cachedProjectId(): String? = prefs.geminiAccountProjectId?.takeIf { it.isNotBlank() }
    fun saveProjectId(projectId: String) {
        prefs.geminiAccountProjectId = projectId.trim().takeIf { it.isNotBlank() }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val tokenToRevoke = prefs.geminiAccountRefreshToken ?: prefs.geminiAccountAccessToken
        prefs.clearGeminiAccountTokens()
        if (!tokenToRevoke.isNullOrBlank()) {
            runCatching {
                val form = FormBody.Builder().add("token", tokenToRevoke).build()
                postForm(REVOKE, form)
            }
        }
    }

    private fun fetchEmail(): String {
        val token = bearerToken()
        val req = Request.Builder()
            .url(USERINFO)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        Http.auth.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return ""
            val body = res.body?.string().orEmpty()
            return runCatching { JSONObject(body).optString("email") }.getOrDefault("")
        }
    }

    private fun saveTokens(json: JSONObject) {
        val at = json.optString("access_token").takeIf { it.isNotBlank() }
            ?: throw PlannerError("Missing access_token")
        val rt = json.optString("refresh_token").takeIf { it.isNotBlank() }
        val exp = json.optLong("expires_in", 3600L).coerceIn(60L, 86400L)
        prefs.geminiAccountAccessToken = at
        if (rt != null) prefs.geminiAccountRefreshToken = rt
        prefs.geminiAccountExpiresAt = System.currentTimeMillis() / 1000 + exp
    }

    private fun postForm(url: String, body: FormBody): JSONObject {
        val req = Request.Builder().url(url).post(body).header("Accept", "application/json").build()
        Http.auth.newCall(req).execute().use { res ->
            val txt = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw PlannerError("Google Auth HTTP ${res.code}: ${txt.take(200)}")
            return if (txt.isBlank()) JSONObject() else JSONObject(txt)
        }
    }

    private fun awaitCallback(server: ServerSocket, expectedState: String): String? {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(150)
        while (!server.isClosed) {
            val rem = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
            if (rem <= 0) return null
            server.soTimeout = rem.toInt()
            server.accept().use { peer ->
                peer.soTimeout = 2000
                val line = peer.getInputStream().bufferedReader().readLine() ?: return@use
                if (!line.startsWith("GET $CALLBACK_PATH?")) return@use
                val query = line.removePrefix("GET ").substringBefore(' ').substringAfter('?', "")
                val params = HashMap<String, String>()
                for (pair in query.split('&')) {
                    if (pair.isEmpty()) continue
                    params[URLDecoder.decode(pair.substringBefore('='), "UTF-8")] =
                        URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8")
                }
                val html = "<html><body dir='rtl' style='background:#fff;color:#111;font-family:sans-serif;text-align:center;padding:60px'>" +
                    "<h2 style='color:#E31E24'>تم ربط حساب Google بنجاح!</h2><p>يمكنك العودة إلى نواف إي آي الآن.</p></body></html>"
                val bytes = html.toByteArray()
                val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\n" +
                    "Connection: close\r\nContent-Length: ${bytes.size}\r\n\r\n"
                runCatching { peer.getOutputStream().write(resp.toByteArray() + bytes) }
                if (params["state"] != expectedState || params.containsKey("error")) return null
                return params["code"]?.takeIf { it.isNotBlank() }
            }
        }
        return null
    }
}
