package com.manasadigital.nawafai.ui

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manasadigital.nawafai.AgentService
import com.manasadigital.nawafai.ChatGptAuth
import com.manasadigital.nawafai.ExecutionMode
import com.manasadigital.nawafai.Prefs
import com.manasadigital.nawafai.SkydiveAuth
import kotlinx.coroutines.launch

private data class SimpleProvider(
    val id: String,
    val title: String,
    val subtitle: String,
    val hint: String = "",
    val usesOAuth: Boolean = false,
)

/**
 * Clean Compose provider picker supporting BOTH:
 * - OAuth Sign-In for ChatGPT & Skydive (exactly like the original flow!)
 * - Encrypted API keys for Gemini Live/Flash, OpenAI Realtime, DeepSeek, OpenRouter, Claude
 */
@Composable
fun ProvidersScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity
    val prefs = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()
    val chatGptAuth = remember { ChatGptAuth(prefs) }
    val skydiveAuth = remember { SkydiveAuth(prefs) }

    var activeProvider by remember { mutableStateOf(prefs.provider) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var authBusy by remember { mutableStateOf(false) }
    val keyDrafts = remember { mutableStateMapOf<String, String>() }

    val providers = remember {
        listOf(
            SimpleProvider("chatgpt", "ChatGPT", "تسجيل دخول بحساب OpenAI (بدون API Key)", usesOAuth = true),
            SimpleProvider("skydive", "Skydive", "تحكم فيديو مباشر عبر تسجيل الدخول (بدون API Key)", usesOAuth = true),
            SimpleProvider("gemini_live", "Gemini Live", "صوت ورؤية حية · مجاني بمفتاح Google", "AIza..."),
            SimpleProvider("gemini_flash", "Gemini Flash", "ممتاز لمهام الإيجنت متعددة الخطوات", "AIza..."),
            SimpleProvider("openai_realtime", "OpenAI Realtime", "صوت مباشر 24kHz", "sk-..."),
            SimpleProvider("deepseek", "DeepSeek Flash", "رخيص جداً وسريع للإيجنت", "sk-..."),
            SimpleProvider("openrouter", "OpenRouter", "أكثر من 100 موديل بمفتاح واحد", "sk-or-v1-..."),
            SimpleProvider("claude", "Claude", "عبر الجسر المحلي", "http://127.0.0.1:8765"),
        )
    }

    fun hasCreds(id: String) = prefs.hasCredentialsFor(id)
    fun saveKey(id: String, value: String) {
        val v = value.trim().takeIf { it.isNotBlank() }
        when (id) {
            "gemini_live", "gemini_flash" -> prefs.geminiKey = v
            "openai_realtime" -> prefs.openaiKey = v
            "deepseek" -> prefs.deepseekKey = v
            "openrouter" -> prefs.openrouterKey = v
            "claude" -> prefs.bridgeUrl = v.orEmpty()
        }
    }

    fun activateProvider(id: String, title: String) {
        activeProvider = id
        prefs.provider = id
        if (prefs.executionMode == ExecutionMode.LOCAL_ONLY) {
            prefs.executionMode = ExecutionMode.CLOUD_VISION
        }
        AgentService.instance?.applySettings()
        refreshTick++
        Toast.makeText(ctx, "تم تفعيل $title", Toast.LENGTH_SHORT).show()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("مزودو الذكاء", style = MaterialTheme.typography.headlineSmall, color = Color(0xFF111111))
        OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) {
            Text("رجوع", fontFamily = CairoFont, color = Color(0xFF111111))
        }
    }
    Text(
        "ChatGPT وSkydive عبر تسجيل الدخول مباشرةً، وباقي المزوّدين بمفتاح API مشفّر على جهازك.",
        style = MaterialTheme.typography.bodyMedium,
        color = Color(0xFF374151),
        modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
    )

    providers.forEach { p ->
        val selected = activeProvider == p.id
        val ready = remember(refreshTick, p.id) { hasCreds(p.id) }
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFFFDECEC) else Color.White),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium, color = Color(0xFF111111))
                        Text(p.subtitle, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp, color = Color(0xFF374151))
                    }
                    OutlinedButton(
                        onClick = {
                            if (ready) {
                                activateProvider(p.id, p.title)
                            } else {
                                activeProvider = p.id
                                Toast.makeText(
                                    ctx,
                                    if (p.usesOAuth) "سجّل الدخول إلى ${p.title} بالأسفل" else "أضف مفتاح ${p.title} بالأسفل",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected && ready) Color(0xFF111111) else Color.White,
                            contentColor = if (selected && ready) Color.White else Color(0xFF111111),
                        ),
                    ) {
                        Text(
                            text = if (selected && ready) "مفعّل" else if (ready) "تفعيل" else if (p.usesOAuth) "دخول" else "مفتاح",
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.Bold,
                            color = if (selected && ready) Color.White else Color(0xFF111111),
                        )
                    }
                }

                if (selected) {
                    Spacer(Modifier.height(10.dp))
                    if (p.usesOAuth) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (activity == null) {
                                        Toast.makeText(ctx, "تعذّر فتح شاشة تسجيل الدخول", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    authBusy = true
                                    scope.launch {
                                        val res = runCatching {
                                            if (p.id == "chatgpt") chatGptAuth.signIn(activity) else skydiveAuth.signIn(activity)
                                        }
                                        authBusy = false
                                        res.onSuccess {
                                            activateProvider(p.id, p.title)
                                        }.onFailure { err ->
                                            Toast.makeText(ctx, err.message ?: "فشل تسجيل الدخول", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                enabled = !authBusy,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE31E24), contentColor = Color.White),
                            ) {
                                Text(
                                    text = if (authBusy) "جاري الفتح…" else if (ready) "إعادة تسجيل الدخول" else "تسجيل دخول ${p.title}",
                                    fontFamily = CairoFont,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                            if (ready) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            if (p.id == "chatgpt") chatGptAuth.signOut() else skydiveAuth.signOut()
                                            AgentService.instance?.applySettings()
                                            refreshTick++
                                            Toast.makeText(ctx, "تم تسجيل الخروج من ${p.title}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(999.dp),
                                ) { Text("خروج", fontFamily = CairoFont, color = Color(0xFF111111)) }
                            }
                        }
                    } else {
                        val draft = keyDrafts[p.id].orEmpty()
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { keyDrafts[p.id] = it },
                            placeholder = { Text(if (ready) "مفتاح محفوظ · الصق للتحديث" else p.hint, color = Color(0xFF4B5563)) },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (draft.isNotBlank()) {
                                        saveKey(p.id, draft)
                                        keyDrafts[p.id] = ""
                                        activateProvider(p.id, p.title)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE31E24), contentColor = Color.White),
                            ) { Text("حفظ وتفعيل", fontFamily = CairoFont, color = Color.White) }
                            if (ready) {
                                OutlinedButton(
                                    onClick = {
                                        saveKey(p.id, "")
                                        keyDrafts[p.id] = ""
                                        AgentService.instance?.applySettings()
                                        refreshTick++
                                        Toast.makeText(ctx, "تم حذف المفتاح", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                ) { Text("حذف", fontFamily = CairoFont, color = Color(0xFF111111)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
