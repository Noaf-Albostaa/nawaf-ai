package com.manasadigital.nawafai.ui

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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manasadigital.nawafai.ExecutionMode
import com.manasadigital.nawafai.Prefs

private data class SimpleProvider(val id: String, val title: String, val subtitle: String, val hint: String)

/**
 * Clean, simple Jetpack Compose replacement for MainActivity's provider/key settings.
 */
@Composable
fun ProvidersScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var activeProvider by remember { mutableStateOf(prefs.provider) }
    // Isolated draft per provider so switching cards never leaks or carries over another provider's key.
    val keyDrafts = remember { mutableStateMapOf<String, String>() }

    val providers = remember {
        listOf(
            SimpleProvider("gemini_live", "Gemini Live", "صوت ورؤية حية · مجاني بمفتاح Google", "AIza..."),
            SimpleProvider("gemini_flash", "Gemini Flash", "سريع للصور والأوامر · مجاني", "AIza..."),
            SimpleProvider("openai_realtime", "OpenAI Realtime", "صوت مباشر 24kHz", "sk-..."),
            SimpleProvider("chatgpt", "ChatGPT", "تسجيل دخول حساب OpenAI", ""),
            SimpleProvider("deepseek", "DeepSeek Flash", "رخيص جداً وسريع", "sk-..."),
            SimpleProvider("openrouter", "OpenRouter", "أكثر من 100 موديل بمفتاح واحد", "sk-or-v1-..."),
            SimpleProvider("claude", "Claude", "عبر الجسر المحلي", "http://127.0.0.1:8765"),
            SimpleProvider("skydive", "Skydive", "تحكم فيديو مباشر WebRTC", ""),
        )
    }

    fun hasKey(id: String) = prefs.hasCredentialsFor(id)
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

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("مزودو الذكاء", style = MaterialTheme.typography.headlineSmall)
        OutlinedButton(onClick = onBack, shape = RoundedCornerShape(999.dp)) {
            Text("رجوع", fontFamily = CairoFont, color = ManasaColors.Ink)
        }
    }
    Text(
        "اختر مزوداً واحداً وأدخل مفتاحه. كل المفاتيح تُحفظ مشفّرة على جهازك فقط.",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
    )

    providers.forEach { p ->
        val selected = activeProvider == p.id
        val ready = hasKey(p.id)
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = if (selected) ManasaColors.SoftPink else ManasaColors.White),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium)
                        Text(p.subtitle, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            if (!hasKey(p.id)) {
                                activeProvider = p.id
                                Toast.makeText(ctx, "أدخل مفتاح ${p.title} أولاً قبل التفعيل", Toast.LENGTH_SHORT).show()
                                return@OutlinedButton
                            }
                            activeProvider = p.id
                            prefs.provider = p.id
                            if (prefs.executionMode == ExecutionMode.LOCAL_ONLY) {
                                prefs.executionMode = ExecutionMode.CLOUD_TEXT_ONLY
                            }
                            Toast.makeText(ctx, "تم تفعيل ${p.title} (وضع نص الشاشة فقط)", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected && ready) ManasaColors.Ink else ManasaColors.White,
                            contentColor = if (selected && ready) ManasaColors.White else ManasaColors.Ink,
                        ),
                    ) {
                        Text(if (selected && ready) "مفعّل" else if (ready) "تفعيل" else "أضف مفتاحاً", fontFamily = CairoFont, fontWeight = FontWeight.Bold)
                    }
                }
                if (selected) {
                    val draft = keyDrafts[p.id].orEmpty()
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { keyDrafts[p.id] = it },
                        placeholder = { Text(if (ready) "مفتاح محفوظ · الصق للتحديث" else p.hint) },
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
                                    Toast.makeText(ctx, "تم حفظ المفتاح بأمان على جهازك", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.RedDark),
                        ) { Text("حفظ المفتاح", fontFamily = CairoFont, color = ManasaColors.White) }
                        if (ready) {
                            OutlinedButton(
                                onClick = {
                                    saveKey(p.id, "")
                                    keyDrafts[p.id] = ""
                                    Toast.makeText(ctx, "تم حذف المفتاح", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(999.dp),
                            ) { Text("حذف", fontFamily = CairoFont, color = ManasaColors.Ink) }
                        }
                    }
                }
            }
        }
    }
}
