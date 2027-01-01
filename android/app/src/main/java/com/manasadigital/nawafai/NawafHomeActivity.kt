package com.manasadigital.nawafai

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/*
 * نواف إي آي (Nawaf AI) — الشاشة الرئيسية (v2) بهوية Manasa Digital.
 * أبيض غالب (#FFFFFF)، حبر أسود (#111111)، وردي ناعم (#FDECEC)، رمادي (#6B7280)،
 * وأحمر Manasa (#E31E24) للمسة الأساسية الواحدة في الشاشة.
 * الخطوط: Cairo (700/800) للعناوين والأزرار، وAlmarai (400/700) للنصوص والفقرات.
 */
class NawafHomeActivity : Activity() {

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private val ink = NawafPalette.INK              // #111111
    private val muted = NawafPalette.MUTED          // #6B7280
    private val red = NawafPalette.MANASA_RED       // #E31E24
    private val cardBg = NawafPalette.SOFT_PINK     // #FDECEC
    private val line = 0x1A111111

    private lateinit var status: TextView
    private lateinit var commandInput: EditText
    private var fontScale = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLightEdgeToEdge(this)
        // مقابلة التعارف أول شي، ولحالها: ما منبني أي واجهة ثقيلة وراها.
        val profile = NawafProfileStore.load(this)
        if (!profile.done) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        fontScale = profile.fontScale
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            addView(buildHome(profile))
        })
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) refreshStatus()
    }

    private fun text(s: String, size: Float, color: Int = ink, bold: Boolean = false, heading: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size * fontScale
        setTextColor(color)
        typeface = if (heading) {
            NawafType.heading(this@NawafHomeActivity, extraBold = bold)
        } else {
            NawafType.body(this@NawafHomeActivity, bold = bold)
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
        background = GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat()
            setColor(cardBg)
            setStroke(dp(1f), 0x1AE31E24)
        }
    }

    private fun chip(label: String, onTap: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f * fontScale
        setTextColor(ink)
        typeface = NawafType.heading(this@NawafHomeActivity, extraBold = false)
        isAllCaps = false
        background = GradientDrawable().apply {
            cornerRadius = dp(999f).toFloat()
            setColor(Color.WHITE)
            setStroke(dp(1f), line)
        }
        setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
        setOnClickListener { onTap() }
    }

    private fun buildHome(profile: NawafProfile): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20f), dp(36f), dp(20f), dp(28f))
        }

        // الترويسة بهوية Manasa Digital: أبيض غالب وعنوان أسود بخط Cairo.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(4f), dp(6f), dp(4f), dp(10f))
        }
        header.addView(text("noaf.ai", 34f, ink, bold = true, heading = true))
        val who = if (profile.name.isNotBlank()) "أهلاً يا ${profile.name.trim()}" else "أهلاً فيك"
        header.addView(text("$who، أنا مساعدك على الموبايل. احكي أو اكتب، وبنفّذ عنك.", 16f, muted))
        root.addView(header)

        status = text("", 14f, muted).apply { setPadding(dp(4f), dp(6f), dp(4f), dp(4f)) }
        root.addView(status)
        refreshStatus()

        // زر الصوت الكبير: لمسة الأحمر الأساسية الوحيدة في الشاشة (#E31E24).
        val voice = Button(this).apply {
            text = "احكي معي"
            textSize = 20f * fontScale
            setTextColor(Color.WHITE)
            typeface = NawafType.heading(this@NawafHomeActivity, extraBold = true)
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = dp(999f).toFloat()
                setColor(red)
            }
            setPadding(0, dp(16f), 0, dp(16f))
            setOnClickListener { startVoice() }
        }
        root.addView(voice, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(14f)
            bottomMargin = dp(16f)
        })

        // أمر مكتوب داخل بطاقة #FDECEC ناعمة.
        val writeCard = card()
        writeCard.addView(text("أو اكتب أمرك", 18f, ink, bold = true, heading = true))
        commandInput = EditText(this).apply {
            hint = "مثال: افتح واتساب، أو مؤقت خمس دقايق"
            textSize = 16f * fontScale
            setTextColor(ink)
            setHintTextColor(muted)
            typeface = NawafType.body(this@NawafHomeActivity, bold = false)
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            background = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1f), line)
            }
        }
        writeCard.addView(commandInput, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8f) })
        writeCard.addView(Button(this).apply {
            text = "نفّذ"
            textSize = 16f * fontScale
            setTextColor(Color.WHITE)
            typeface = NawafType.heading(this@NawafHomeActivity, extraBold = true)
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(ink)
            }
            setOnClickListener {
                val cmd = commandInput.text.toString().trim()
                if (cmd.isNotEmpty()) runCommand(cmd)
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10f) })
        root.addView(writeCard)

        // اقتراحات على قد ملفه + أوامر مجانية فورية.
        root.addView(text("جرّب بنقرة وحدة", 22f, ink, bold = true, heading = true).apply {
            setPadding(0, dp(22f), 0, dp(10f))
        })
        val chips = (listOf("ملخص الصباح", "ذاكرتي") + profile.suggestions() + listOf("شغّل الفلاش", "مؤقت خمس دقايق")).distinct().take(6)
        var row: LinearLayout? = null
        chips.forEachIndexed { i, label ->
            if (i % 2 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                root.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8f) })
            }
            row?.addView(chip(label) { runCommand(label) },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        }
        root.addView(text("الأوامر المجانية بتشتغل فوراً بلا مفتاح وبلا إنترنت.", 13f, muted))

        // المفاتيح: معلّم، خصوصية، سرعة.
        val toggles = card()
        toggles.addView(toggleRow("وضع المعلّم", "بيشرح بالعربي وهو بينفّذ",
            NawafProfileStore.teacherMode(this)) { NawafProfileStore.setTeacherMode(this, it) })
        toggles.addView(toggleRow("درع الخصوصية", "بيطمس كلمات السر والأرقام قبل إرسال الشاشة",
            NawafProfileStore.privacyShield(this)) { NawafProfileStore.setPrivacyShield(this, it) })
        toggles.addView(toggleRow("وضع السرعة", "بيقرأ الشاشة نصياً وبيصوّر بس عند الحاجة",
            NawafProfileStore.fastMode(this)) { NawafProfileStore.setFastMode(this, it) })
        root.addView(toggles, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18f) })

        // روابط سريعة.
        val links = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        links.addView(chip("حوار وكيل") {
            startActivity(Intent(this, AgentDialogueActivity::class.java))
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        links.addView(chip("عدّل ملفي") {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        links.addView(chip("الإعدادات") {
            startActivity(Intent(this, MainActivity::class.java))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(links, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18f) })

        root.addView(text("noaf.ai — تطوير نواف البوسطة · Manasa Digital", 13f, muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(22f), 0, 0)
        })
        return root
    }

    private fun toggleRow(title: String, sub: String, initial: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8f), 0, dp(8f))
        }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text(title, 16f, ink, bold = true, heading = true))
        labels.addView(text(sub, 13f, muted))
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Switch(this).apply {
            isChecked = initial
            setOnCheckedChangeListener { _, on -> onChange(on) }
        })
        return row
    }

    private fun refreshStatus() {
        val svc = AgentService.instance
        status.text = when {
            svc == null -> "خدمة التحكم مو مفعّلة بعد — فعّل «نواف AI» من إعدادات إمكانية الوصول حتى أقدر أنفّذ على موبايلك."
            !Prefs(this).hasActiveCredentials -> "الأوامر المجانية جاهزة. للمهام الذكية ضيف مفتاحك المجاني من الإعدادات المتقدمة."
            svc.sessionOn -> "أنا شغال وسامعك."
            else -> "جاهز. اضغط «احكي معي» أو اكتب أمرك."
        }
    }

    private fun startVoice() {
        startActivity(Intent(this, CallActivity::class.java))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startVoice()
    }

    /** الأوامر المجانية أولاً وفوراً (ذاكرة + ملخص الصباح + حامي الاحتيال + أتمتة + أوفلاين)، والباقي لمحرك الذكاء. */
    private fun runCommand(cmd: String) {
        val norm = LongTermMemory.normalizeArabic(cmd)
        val ltm = LongTermMemory(LongTermMemory.storeFile(filesDir))

        // Feature #2: 30s Arabic Morning Briefing
        if (norm.contains("ملخص الصباح") || norm.contains("شو فاتني") || norm.contains("بريفينج")) {
            val brief = PhoneBrain.morningBriefing()
            status.text = brief
            Toast.makeText(this, brief, Toast.LENGTH_LONG).show()
            return
        }

        // Feature #3: Long-Term Local Memory (save & search)
        if (norm == "ذاكرتي" || norm.startsWith("شو حفظت") || norm.startsWith("ابحث بالذاكره")) {
            val q = norm.removePrefix("ذاكرتي").removePrefix("شو حفظت عن").removePrefix("شو حفظت").removePrefix("ابحث بالذاكره").trim()
            val hits = ltm.search(q, limit = 5)
            val msg = if (hits.isEmpty()) "الذاكرة فاضية حالياً — شارك أي نص أو اكتب: تذكّر …"
            else hits.joinToString("\n• ", prefix = "من ذاكرتك:\n• ") { it.text.take(90) }
            status.text = msg
            return
        }
        if (norm.startsWith("تذكر ") || norm.startsWith("احفظ ")) {
            val body = cmd.substringAfter(' ').trim()
            if (body.isNotEmpty()) {
                ltm.save(body, source = "voice")
                val msg = "حفظتها بذاكرتك: $body"
                status.text = msg
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                return
            }
        }

        // Feature #4: Voice Automation Rules
        AutomationRules.parse(cmd)?.let { rule ->
            val store = AutomationRules.RuleStore(java.io.File(filesDir, "rules.json"))
            val updated = store.loadAll() + rule
            store.saveAll(updated)
            val note = if (rule.requireConfirm) {
                "تم حفظ القاعدة (مع تأكيدك قبل أي إرسال): ${rule.rawArabic}"
            } else {
                "تم تفعيل القاعدة بالخلفية: ${rule.rawArabic}"
            }
            status.text = note
            Toast.makeText(this, note, Toast.LENGTH_LONG).show()
            return
        }

        // Feature #6: Scam Guard quick check
        if (norm.contains("احتيال") || norm.contains("مشبوهه") || norm.contains("http://") || norm.contains("https://")) {
            val verdict = ScamGuard.formatArabicVerdict(ScamGuard.analyze(cmd))
            status.text = verdict
            Toast.makeText(this, verdict, Toast.LENGTH_LONG).show()
            if (!norm.startsWith("افتح ")) return
        }

        NawafOffline.run(this, cmd)?.let { answer ->
            NawafProfileStore.setLastTask(this, cmd)
            status.text = answer
            Toast.makeText(this, answer, Toast.LENGTH_SHORT).show()
            return
        }
        val svc = AgentService.instance ?: run {
            Toast.makeText(this, "فعّل خدمة نواف AI من إمكانية الوصول أولاً", Toast.LENGTH_LONG).show()
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            return
        }
        if (!svc.sessionOn) svc.startSession(listenNow = false)
        if (svc.sessionOn) {
            moveTaskToBack(true)
            svc.agent.handle(cmd)
        } else {
            // ما في مفتاح بعد: startSession فتحت الإعدادات، ومنشرح له هون كمان.
            status.text = "هالأمر بده ذكاء اصطناعي — ضيف مفتاحك المجاني من الإعدادات المتقدمة، أو جرّب الأوامر المجانية."
        }
    }
}
