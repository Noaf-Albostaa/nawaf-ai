package com.manasadigital.nawafai

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * «اسأل / شارك إلى نواف إي آي»
 * يدعم:
 * 1. تحديد أي نص داخل أي تطبيق (ACTION_PROCESS_TEXT)
 * 2. زر «مشاركة / Share» لأي نص، رابط، صورة أو PDF (ACTION_SEND)
 */
class TextActionActivity : Activity() {
    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val action = intent?.action.orEmpty()

        if (action == Intent.ACTION_PROCESS_TEXT) {
            val selected = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
            if (selected.isEmpty()) { finish(); return }
            dispatchPrompt(selected, mode = "explain")
            finish()
            return
        }

        if (action == Intent.ACTION_SEND) {
            val mime = intent?.type.orEmpty().lowercase()
            val isMedia = mime.startsWith("audio/") || mime.startsWith("video/")
            val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val subject = intent?.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
            val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent?.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent?.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            val combined = buildString {
                if (subject.isNotBlank()) append(subject).append("\n")
                if (sharedText.isNotBlank()) append(sharedText)
                if (isEmpty() && streamUri != null) {
                    append(if (isMedia) "ملف صوت/فيديو (رسالة صوتية أو تسجيل اجتماع): " else "ملف تمت مشاركته: ")
                    append(streamUri.lastPathSegment ?: streamUri.toString())
                }
            }.trim()
            if (combined.isEmpty()) { finish(); return }
            showShareCard(combined, isMedia = isMedia)
            return
        }

        finish()
    }

    private fun showShareCard(content: String, isMedia: Boolean = false) {
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(20f), dp(20f), dp(18f))
            background = GradientDrawable().apply {
                cornerRadius = dp(22f).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1f), NawafPalette.HAIRLINE)
            }
        }
        card.addView(TextView(this).apply {
            text = "شارك إلى نواف إي آي"
            textSize = 20f
            setTextColor(NawafPalette.INK)
            typeface = NawafType.heading(this@TextActionActivity, extraBold = true)
        })
        card.addView(TextView(this).apply {
            text = if (content.length > 180) content.take(180) + "…" else content
            textSize = 14f
            setTextColor(NawafPalette.MUTED)
            typeface = NawafType.body(this@TextActionActivity, bold = false)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            background = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(NawafPalette.SOFT_PINK)
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10f); bottomMargin = dp(14f) })

        val scam = ScamGuard.analyze(content)
        val badgeColor = when (scam.level) {
            ScamGuard.Level.UNKNOWN -> NawafPalette.MUTED
            ScamGuard.Level.SAFE -> NawafPalette.INK
            ScamGuard.Level.SUSPICIOUS -> 0xFFB45309.toInt()
            ScamGuard.Level.HIGH_RISK -> NawafPalette.MANASA_RED
        }
        card.addView(TextView(this).apply {
            text = ScamGuard.formatArabicVerdict(scam)
            textSize = 13f
            setTextColor(badgeColor)
            typeface = NawafType.heading(this@TextActionActivity, extraBold = scam.level == ScamGuard.Level.SUSPICIOUS || scam.level == ScamGuard.Level.HIGH_RISK)
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            background = GradientDrawable().apply {
                cornerRadius = dp(10f).toFloat()
                setColor(NawafPalette.SOFT_PINK)
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12f) })

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val primaryLabel = if (isMedia) "فرّغ ولخّص" else "لخّص"
        val primaryMode = if (isMedia) "transcribe_summarize" else "summarize"
        row1.addView(actionBtn(primaryLabel, primary = true) {
            dispatchPrompt(content, primaryMode); finish()
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        row1.addView(actionBtn("احفظ بالذاكرة", primary = false) {
            LongTermMemory(LongTermMemory.storeFile(filesDir)).save(content, source = "share")
            Toast.makeText(this@TextActionActivity, "تم الحفظ في ذاكرة noaf.ai", Toast.LENGTH_SHORT).show()
            finish()
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6f) })
        card.addView(row1, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8f) })

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(actionBtn("ترجم للعربية", primary = false) {
            dispatchPrompt(content, "translate"); finish()
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        row2.addView(actionBtn("فحص احتيال AI", primary = false) {
            dispatchPrompt(content, "scam_check"); finish()
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6f) })
        card.addView(row2, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8f) })

        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row3.addView(actionBtn("اشرح ببساطة", primary = false) {
            dispatchPrompt(content, "explain"); finish()
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        row3.addView(actionBtn("إلغاء", primary = false) { finish() },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6f) })
        card.addView(row3)

        val wrapper = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20f), dp(20f), dp(20f), dp(20f))
            setBackgroundColor(0x66000000)
            setOnClickListener { finish() }
            addView(card, LinearLayout.LayoutParams(-1, -2))
        }
        setContentView(wrapper)
    }

    private fun actionBtn(label: String, primary: Boolean, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f
        isAllCaps = false
        setTextColor(if (primary) Color.WHITE else NawafPalette.INK)
        typeface = NawafType.heading(this@TextActionActivity, extraBold = primary)
        background = GradientDrawable().apply {
            cornerRadius = dp(999f).toFloat()
            setColor(if (primary) NawafPalette.MANASA_RED else NawafPalette.SOFT_PINK)
        }
        setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
        setOnClickListener { onClick() }
    }

    private fun dispatchPrompt(text: String, mode: String) {
        val prefs = Prefs(this)
        val res = Strings.of(this, prefs)
        val local = if (mode == "explain") LocalTools.answer(this, text) else null
        val svc = AgentService.instance
        if (svc != null) {
            if (!svc.sessionOn) svc.startSession(listenNow = false)
            if (local != null) {
                svc.overlay.showAnswer("$text\n$local", anchorBounds = null, onFollowUp = { svc.agent.sendFollowUp(it) })
            } else {
                val prompt = when (mode) {
                    "transcribe_summarize" -> "هذا ملف صوتي أو تسجيل اجتماع/رسالة صوتية تمت مشاركته:\n$text\nأعطني ملخصاً واضحاً للنقاط الأساسية وأي مهام أو مواعيد مذكورة فيه بالعربية."
                    "summarize" -> "لخّص هذا المحتوى بإيجاز ووضوح بالعربية:\n$text"
                    "translate" -> "ترجم هذا المحتوى إلى العربية الطبيعية:\n$text"
                    "scam_check" -> "افحص هذه الرسالة أو الرابط وأخبرني باختصار هل هي احتيال أم آمنة ولماذا:\n$text"
                    else -> {
                        val promptLang = when (prefs.languageMode) {
                            "ar" -> Strings.LANG_AR
                            "en" -> Strings.LANG_EN
                            else -> if (Words.hasArabic(text)) Strings.LANG_AR else Strings.LANG_EN
                        }
                        Strings.localizedContext(this, promptLang).getString(R.string.text_action_explain_fmt, text)
                    }
                }
                svc.agent.handle(prompt)
            }
        } else {
            Toast.makeText(this, local ?: res.getString(R.string.toast_turn_on_controls_first), Toast.LENGTH_LONG).show()
        }
    }
}
