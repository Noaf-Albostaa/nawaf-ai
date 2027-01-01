package com.manasadigital.nawafai.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manasadigital.nawafai.AgentService
import com.manasadigital.nawafai.Prefs
import kotlinx.coroutines.delay

/**
 * Pure Jetpack Compose + Material 3 voice call & live translation screen for noaf.ai v2.1.0.
 */
class CallComposeActivity : ComponentActivity() {
    private var prevSpeakerOn = false
    private var speakerChanged = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        enableEdgeToEdge()
        startCallSession()
        setContent {
            NawafComposeTheme {
                CallComposeScreen(
                    onToggleMute = { muted ->
                        getSystemService(AudioManager::class.java)?.isMicrophoneMute = muted
                    },
                    onToggleSpeaker = { speakerOn ->
                        val am = getSystemService(AudioManager::class.java)
                        if (!speakerChanged) {
                            @Suppress("DEPRECATION")
                            prevSpeakerOn = am?.isSpeakerphoneOn ?: false
                            speakerChanged = true
                        }
                        @Suppress("DEPRECATION")
                        am?.isSpeakerphoneOn = speakerOn
                    },
                    onSelectMode = { mode -> Prefs(this).callMode = mode },
                    initialMode = Prefs(this).callMode,
                    onEnd = { endCall() },
                )
            }
        }
    }

    private fun startCallSession() {
        val svc = AgentService.instance ?: run {
            Toast.makeText(this, "فعّل خدمة noaf.ai من إمكانية الوصول أولاً", Toast.LENGTH_LONG).show()
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            return
        }
        if (!Prefs(this).hasActiveCredentials) {
            Toast.makeText(this, "اختر مزوّد ذكاء وأضف مفتاحه من الإعدادات أولاً", Toast.LENGTH_LONG).show()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 77)
            return
        }
        val am = getSystemService(AudioManager::class.java)
        @Suppress("DEPRECATION")
        prevSpeakerOn = am?.isSpeakerphoneOn ?: false
        @Suppress("DEPRECATION")
        am?.isSpeakerphoneOn = true
        speakerChanged = true
        svc.startSession(listenNow = true)
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 77 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startCallSession()
    }

    private fun endCall() {
        AgentService.instance?.endSession("user_hung_up")
        finish()
    }

    override fun onDestroy() {
        val am = getSystemService(AudioManager::class.java)
        am?.isMicrophoneMute = false
        if (speakerChanged) {
            @Suppress("DEPRECATION")
            am?.isSpeakerphoneOn = prevSpeakerOn
        }
        super.onDestroy()
    }
}

@Composable
private fun CallComposeScreen(
    initialMode: String,
    onToggleMute: (Boolean) -> Unit,
    onToggleSpeaker: (Boolean) -> Unit,
    onSelectMode: (String) -> Unit,
    onEnd: () -> Unit,
) {
    var seconds by remember { mutableLongStateOf(0L) }
    var muted by remember { mutableStateOf(false) }
    var speakerOn by remember { mutableStateOf(true) }
    var mode by remember { mutableStateOf(initialMode) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            // Only advance timer while a live session is genuinely active.
            if (AgentService.instance?.sessionOn == true) seconds++
        }
    }

    val pulse = rememberInfiniteTransition(label = "orb")
    val scale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "scale",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ManasaColors.White)
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("مكالمة صوتية مباشرة", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Text("noaf.ai", style = MaterialTheme.typography.displaySmall)
        Text("%02d:%02d".format(seconds / 60, seconds % 60), fontFamily = CairoFont, fontSize = 18.sp, color = ManasaColors.Ink)

        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(176.dp)
                .scale(scale)
                .background(ManasaColors.SoftPink, CircleShape)
                .border(3.dp, ManasaColors.Red, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            NoafBrandMark(size = 76.dp)
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = when {
                AgentService.instance == null -> "فعّل إمكانية الوصول لتعمل المكالمة"
                muted -> "الميكروفون مكتوم"
                mode == "translate_ar_en" -> "ترجمة حية: عربي ↔ إنجليزي"
                mode == "translate_ar_de" -> "ترجمة حية: عربي ↔ ألماني"
                else -> "يسمعك الآن — احكي أو اقطعه بأي لحظة"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = ManasaColors.Muted,
        )
        Spacer(Modifier.weight(1f))

        // Live translation mode pills
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("assistant" to "مساعد", "translate_ar_en" to "عربي ↔ EN", "translate_ar_de" to "عربي ↔ DE").forEach { (id, label) ->
                val active = mode == id
                OutlinedButton(
                    onClick = { mode = id; onSelectMode(id) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (active) ManasaColors.Ink else ManasaColors.SoftPink,
                        contentColor = if (active) ManasaColors.White else ManasaColors.Ink,
                    ),
                ) { Text(label, fontFamily = CairoFont, fontSize = 12.sp, maxLines = 1) }
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { muted = !muted; onToggleMute(muted) },
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (muted) ManasaColors.Ink else ManasaColors.SoftPink,
                    contentColor = if (muted) ManasaColors.White else ManasaColors.Ink,
                ),
            ) { Text(if (muted) "إلغاء الكتم" else "كتم الصوت", fontFamily = CairoFont) }
            OutlinedButton(
                onClick = { speakerOn = !speakerOn; onToggleSpeaker(speakerOn) },
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (speakerOn) ManasaColors.SoftPink else ManasaColors.White,
                    contentColor = ManasaColors.Ink,
                ),
            ) { Text(if (speakerOn) "مكبر الصوت" else "سماعة الأذن", fontFamily = CairoFont) }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onEnd,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ManasaColors.Red),
        ) {
            Text("إنهاء المكالمة", fontFamily = CairoFont, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ManasaColors.White)
        }
    }
}
