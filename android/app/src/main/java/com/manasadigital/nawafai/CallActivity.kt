package com.manasadigital.nawafai

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * «اتصل بالمساعد» — شاشة مكالمة صوتية حية بهوية Manasa Digital (نواف إي آي).
 * تعمل فوق شاشة القفل (API 27+) وترتبط مباشرة بمحرك الصوت الكامل (Gemini Live / OpenAI Realtime / AgentService).
 */
class CallActivity : Activity() {
    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private val handler = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var muted = false
    private var speakerOn = true
    private var prevSpeakerOn = false
    private var speakerChanged = false
    private var pulseAnim: ValueAnimator? = null

    private lateinit var timerText: TextView
    private lateinit var stateText: TextView
    private lateinit var pulseOrb: View
    private lateinit var muteBtn: Button
    private lateinit var speakerBtn: Button
    private lateinit var modeBar: LinearLayout

    private val tick = object : Runnable {
        override fun run() {
            val sec = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(0L)
            timerText.text = "%02d:%02d".format(sec / 60, sec % 60)
            stateText.text = when {
                AgentService.instance == null -> "فعّل خدمة نواف إي آي من إمكانية الوصول"
                muted -> "الميكروفون مكتوم"
                AgentService.instance?.sessionOn == true -> "يسمعك الآن — احكي أو اقطعه بأي لحظة"
                else -> "جاري الاتصال…"
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        applyLightEdgeToEdge(this)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        startedAt = System.currentTimeMillis()

        setContentView(buildUi())
        startPulse()
        startCallSession()
        handler.post(tick)
    }

    private fun buildUi(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(24f), dp(56f), dp(24f), dp(42f))
        }

        // Top label
        root.addView(TextView(this).apply {
            text = "مكالمة صوتية مباشرة"
            textSize = 14f
            setTextColor(NawafPalette.MUTED)
            typeface = NawafType.body(this@CallActivity, bold = false)
            gravity = Gravity.CENTER
        })

        root.addView(TextView(this).apply {
            text = "noaf.ai"
            textSize = 36f
            setTextColor(NawafPalette.INK)
            typeface = NawafType.heading(this@CallActivity, extraBold = true)
            gravity = Gravity.CENTER
            setPadding(0, dp(8f), 0, dp(4f))
        })

        timerText = TextView(this).apply {
            text = "00:00"
            textSize = 18f
            setTextColor(NawafPalette.INK)
            typeface = NawafType.heading(this@CallActivity, extraBold = false)
            gravity = Gravity.CENTER
        }
        root.addView(timerText)

        // Spacer
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        // Central Manasa pulsing orb
        pulseOrb = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(NawafPalette.SOFT_PINK)
                setStroke(dp(3f), NawafPalette.MANASA_RED)
            }
        }
        root.addView(pulseOrb, LinearLayout.LayoutParams(dp(168f), dp(168f)))

        stateText = TextView(this).apply {
            text = "جاري الاتصال…"
            textSize = 16f
            setTextColor(NawafPalette.MUTED)
            typeface = NawafType.body(this@CallActivity, bold = false)
            gravity = Gravity.CENTER
            setPadding(0, dp(24f), 0, 0)
        }
        root.addView(stateText)

        // Spacer
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        // Live translation mode selector (#5: Arabic <-> EN / DE)
        modeBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        renderModeBar()
        root.addView(modeBar, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12f) })

        // Controls row (Mute + Speaker)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        muteBtn = roundControl("كتم الصوت") {
            muted = !muted
            val am = getSystemService(AudioManager::class.java)
            am?.isMicrophoneMute = muted
            muteBtn.text = if (muted) "إلغاء الكتم" else "كتم الصوت"
            muteBtn.background = GradientDrawable().apply {
                cornerRadius = dp(999f).toFloat()
                setColor(if (muted) NawafPalette.INK else NawafPalette.SOFT_PINK)
            }
            muteBtn.setTextColor(if (muted) Color.WHITE else NawafPalette.INK)
        }
        speakerBtn = roundControl("مكبر الصوت") {
            speakerOn = !speakerOn
            val am = getSystemService(AudioManager::class.java)
            @Suppress("DEPRECATION")
            am?.isSpeakerphoneOn = speakerOn
            speakerBtn.text = if (speakerOn) "مكبر الصوت" else "سماعة الأذن"
            speakerBtn.background = GradientDrawable().apply {
                cornerRadius = dp(999f).toFloat()
                setColor(if (speakerOn) NawafPalette.SOFT_PINK else Color.WHITE)
                setStroke(dp(1f), NawafPalette.HAIRLINE)
            }
            speakerBtn.setTextColor(NawafPalette.INK)
        }
        controls.addView(muteBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8f) })
        controls.addView(speakerBtn, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8f) })
        root.addView(controls, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(20f) })

        // Single bold red Manasa CTA: End Call
        val endBtn = Button(this).apply {
            text = "إنهاء المكالمة"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = NawafType.heading(this@CallActivity, extraBold = true)
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = dp(999f).toFloat()
                setColor(NawafPalette.MANASA_RED)
            }
            setPadding(0, dp(16f), 0, dp(16f))
            setOnClickListener { endCall() }
        }
        root.addView(endBtn, LinearLayout.LayoutParams(-1, -2))
        return root
    }

    private fun renderModeBar() {
        modeBar.removeAllViews()
        val current = Prefs(this).callMode
        val modes = listOf(
            "assistant" to "مساعد",
            "translate_ar_en" to "عربي ↔ EN",
            "translate_ar_de" to "عربي ↔ DE",
        )
        modes.forEachIndexed { idx, (id, label) ->
            val active = current == id
            val btn = Button(this).apply {
                text = label
                textSize = 13f
                isAllCaps = false
                setTextColor(if (active) Color.WHITE else NawafPalette.INK)
                typeface = NawafType.heading(this@CallActivity, extraBold = active)
                background = GradientDrawable().apply {
                    cornerRadius = dp(999f).toFloat()
                    setColor(if (active) NawafPalette.INK else NawafPalette.SOFT_PINK)
                }
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                setOnClickListener {
                    Prefs(this@CallActivity).callMode = id
                    renderModeBar()
                    stateText.text = when (id) {
                        "translate_ar_en" -> "وضع الترجمة الحية: عربي ↔ إنجليزي"
                        "translate_ar_de" -> "وضع الترجمة الحية: عربي ↔ ألماني"
                        else -> "وضع المساعد الصوتي المباشر"
                    }
                }
            }
            modeBar.addView(btn, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (idx > 0) marginStart = dp(6f)
            })
        }
    }

    private fun roundControl(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f
        setTextColor(NawafPalette.INK)
        typeface = NawafType.heading(this@CallActivity, extraBold = false)
        isAllCaps = false
        background = GradientDrawable().apply {
            cornerRadius = dp(999f).toFloat()
            setColor(NawafPalette.SOFT_PINK)
        }
        setPadding(dp(12f), dp(14f), dp(12f), dp(14f))
        setOnClickListener { onClick() }
    }

    private fun startPulse() {
        pulseAnim = ValueAnimator.ofFloat(0.94f, 1.08f).apply {
            duration = 1100L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                val s = it.animatedValue as Float
                pulseOrb.scaleX = s
                pulseOrb.scaleY = s
            }
            start()
        }
    }

    private fun startCallSession() {
        val svc = AgentService.instance ?: run {
            Toast.makeText(this, "فعّل خدمة نواف إي آي من إمكانية الوصول أولاً", Toast.LENGTH_LONG).show()
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            return
        }
        if (!Prefs(this).hasActiveCredentials) {
            Toast.makeText(this, "اختر مزوّد ذكاء اصطناعي من الإعدادات أولاً", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java))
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
        am?.isSpeakerphoneOn = speakerOn
        speakerChanged = true
        svc.startSession(listenNow = true)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 77 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startCallSession()
        }
    }

    private fun endCall() {
        val am = getSystemService(AudioManager::class.java)
        am?.isMicrophoneMute = false
        AgentService.instance?.endSession("user_hung_up")
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        pulseAnim?.cancel()
        val am = getSystemService(AudioManager::class.java)
        am?.isMicrophoneMute = false
        if (speakerChanged) {
            @Suppress("DEPRECATION")
            am?.isSpeakerphoneOn = prevSpeakerOn
        }
        super.onDestroy()
    }
}
