package com.manasadigital.nawafai.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manasadigital.nawafai.AgentService
import com.manasadigital.nawafai.LocalTools
import com.manasadigital.nawafai.LongTermMemory
import com.manasadigital.nawafai.Prefs
import com.manasadigital.nawafai.ScamGuard

/**
 * Pure Jetpack Compose Share & Text-Selection handler for noaf.ai v2.1.0.
 */
class ShareComposeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent?.action.orEmpty()
        // Never auto-dispatch PROCESS_TEXT silently — always show preview card first!
        val isProcessText = action == Intent.ACTION_PROCESS_TEXT
        val mime = intent?.type.orEmpty().lowercase()
        val isMedia = mime.startsWith("audio/") || mime.startsWith("video/")
        val sharedText = (if (isProcessText) {
            intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        } else {
            intent?.getStringExtra(Intent.EXTRA_TEXT)
        })?.trim().orEmpty()
        val subject = intent?.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        val content = buildString {
            if (subject.isNotBlank()) append(subject).append("\n")
            if (sharedText.isNotBlank()) append(sharedText)
            if (isEmpty() && streamUri != null) {
                append(if (isMedia) "ملف صوت/فيديو: " else "ملف مشارك: ")
                append(streamUri.lastPathSegment ?: streamUri.toString())
            }
        }.trim()
        if (content.isEmpty()) { finish(); return }

        setContent {
            NawafComposeTheme {
                val scam = remember(content) { ScamGuard.analyze(content) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x66000000))
                        .clickable { finish() }
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable(enabled = false) {},
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = ManasaColors.White),
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NoafBrandMark(size = 32.dp)
                                Spacer(Modifier.padding(start = 10.dp))
                                Text("شارك إلى noaf.ai", style = MaterialTheme.typography.headlineSmall, fontSize = 20.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (content.length > 160) content.take(160) + "…" else content,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ManasaColors.SoftPink, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = ScamGuard.formatArabicVerdict(scam),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (scam.level == ScamGuard.Level.HIGH_RISK) ManasaColors.Red else ManasaColors.Ink,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { dispatchPrompt(content, if (isMedia) "transcribe_summarize" else "summarize"); finish() },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
                                ) { Text(if (isMedia) "فرّغ ولخّص" else "لخّص", fontFamily = CairoFont) }
                                OutlinedButton(
                                    onClick = {
                                        LongTermMemory(LongTermMemory.storeFile(filesDir)).save(content, source = "share")
                                        Toast.makeText(this@ShareComposeActivity, "تم الحفظ بالذاكرة", Toast.LENGTH_SHORT).show()
                                        finish()
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp),
                                ) { Text("احفظ بالذاكرة", fontFamily = CairoFont, color = ManasaColors.Ink) }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { dispatchPrompt(content, "translate"); finish() },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp),
                                ) { Text("ترجم", fontFamily = CairoFont, color = ManasaColors.Ink) }
                                OutlinedButton(
                                    onClick = { dispatchPrompt(content, "scam_check"); finish() },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp),
                                ) { Text("فحص احتيال AI", fontFamily = CairoFont, color = ManasaColors.Ink) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun dispatchPrompt(text: String, mode: String) {
        val local = if (mode == "explain") LocalTools.answer(this, text) else null
        val svc = AgentService.instance
        if (svc != null) {
            if (!svc.sessionOn) svc.startSession(listenNow = false)
            if (local != null) {
                svc.overlay.showAnswer("$text\n$local", anchorBounds = null, onFollowUp = { svc.agent.sendFollowUp(it) })
            } else {
                val prompt = when (mode) {
                    "transcribe_summarize" -> "لخّص هذا الملف الصوتي/المرئي واستخرج النقاط والمهام بالعربية:\n$text"
                    "summarize" -> "لخّص هذا المحتوى بإيجاز بالعربية:\n$text"
                    "translate" -> "ترجم هذا المحتوى إلى العربية الطبيعية:\n$text"
                    "scam_check" -> "افحص هذه الرسالة أو الرابط وأخبرني هل هي احتيال أم آمنة ولماذا:\n$text"
                    else -> "اشرح هذا النص باختصار ووضوح بالعربية:\n$text"
                }
                svc.agent.handle(prompt)
            }
        } else {
            Toast.makeText(this, local ?: "فعّل خدمة noaf.ai من إمكانية الوصول أولاً", Toast.LENGTH_LONG).show()
        }
    }
}
