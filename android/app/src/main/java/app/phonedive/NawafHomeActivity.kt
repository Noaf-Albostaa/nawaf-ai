package app.phonedive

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
 * نواف AI — الشاشة الرئيسية الجديدة (v2).
 * خفيفة عن قصد: ما بتبني واجهة الإعدادات الضخمة ولا بتشغّل نماذج أو مزوّدين
 * عند الفتح. كل شي ثقيل بينتظر أول استخدام فعلي.
 * الهوية: أبيض وأسود وأحمر #E31E24، عربي RTL، خط النظام.
 */
class NawafHomeActivity : Activity() {

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private val ink = Color.rgb(17, 17, 17)
    private val muted = Color.rgb(105, 105, 105)
    private val red = Color.rgb(227, 30, 36) // #E31E24
    private val cardBg = Color.rgb(247, 247, 247)
    private val line = Color.rgb(232, 232, 232)

    private lateinit var status: TextView
    private lateinit var commandInput: EditText
    private var fontScale = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    private fun text(s: String, size: Float, color: Int = ink, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size * fontScale
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
        background = GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat()
            setColor(cardBg)
            setStroke(dp(1f), line)
        }
    }

    private fun chip(label: String, onTap: () -> Unit) = Button(this).apply {
        text = label
        textSize = 14f * fontScale
        setTextColor(ink)
        isAllCaps = false
        background = GradientDrawable().apply {
            cornerRadius = dp(999f).toFloat()
            setColor(Color.WHITE)
            setStroke(dp(1f), line)
        }
        setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
        setOnClickListener { onTap() }
    }

    private fun buildHome(profile: NawafProfile): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20f), dp(36f), dp(20f), dp(28f))
        }

        // الترويسة بهوية نواف: شريط أسود وشعار أحمر.
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18f), dp(18f), dp(18f), dp(18f))
            background = GradientDrawable().apply {
                cornerRadius = dp(20f).toFloat()
                setColor(ink)
            }
        }
        header.addView(text("نواف AI", 30f, Color.WHITE, bold = true))
        val who = if (profile.name.isNotBlank()) "أهلاً يا ${profile.name.trim()}" else "أهلاً فيك"
        header.addView(text("$who، أنا مساعدك على الموبايل. احكي أو اكتب، وبنفّذ عنك.", 15f, Color.rgb(220, 220, 220)))
        root.addView(header)

        status = text("", 13f, muted).apply { setPadding(0, dp(12f), 0, dp(4f)) }
        root.addView(status)
        refreshStatus()

        // زر الصوت الكبير: قلب التجربة.
        val voice = Button(this).apply {
            text = "🎙  احكي معي"
            textSize = 22f * fontScale
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = dp(999f).toFloat()
                setColor(red)
            }
            setPadding(0, dp(18f), 0, dp(18f))
            setOnClickListener { startVoice() }
        }
        root.addView(voice, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(14f)
            bottomMargin = dp(16f)
        })

        // أمر مكتوب.
        val writeCard = card()
        writeCard.addView(text("أو اكتب أمرك", 16f, ink, bold = true))
        commandInput = EditText(this).apply {
            hint = "مثال: افتح واتساب، أو مؤقت خمس دقايق"
            textSize = 16f * fontScale
            setTextColor(ink)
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
            setTypeface(typeface, Typeface.BOLD)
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
        root.addView(text("جرّب بنقرة وحدة", 16f, ink, bold = true).apply {
            setPadding(0, dp(20f), 0, dp(8f))
        })
        val chips = (profile.suggestions() + listOf("شغّل الفلاش", "مؤقت خمس دقايق", "كبّر الصوت")).distinct().take(6)
        var row: LinearLayout? = null
        chips.forEachIndexed { i, label ->
            if (i % 2 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                root.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8f) })
            }
            row?.addView(chip(label) { runCommand(label) },
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        }
        root.addView(text("الأوامر المجانية بتشتغل فوراً بلا مفتاح وبلا إنترنت.", 12f, muted))

        // المفاتيح: معلّم، خصوصية، سرعة.
        val toggles = card().apply {
            (layoutParams as? LinearLayout.LayoutParams)?.topMargin = dp(18f)
        }
        toggles.addView(toggleRow("وضع المعلّم", "بيشرح بالعربي وهو بينفّذ",
            NawafProfileStore.teacherMode(this)) { NawafProfileStore.setTeacherMode(this, it) })
        toggles.addView(toggleRow("درع الخصوصية", "بيطمس كلمات السر والأرقام قبل إرسال الشاشة",
            NawafProfileStore.privacyShield(this)) { NawafProfileStore.setPrivacyShield(this, it) })
        toggles.addView(toggleRow("وضع السرعة", "بيقرأ الشاشة نصياً وبيصوّر بس عند الحاجة",
            NawafProfileStore.fastMode(this)) { NawafProfileStore.setFastMode(this, it) })
        root.addView(toggles, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18f) })

        // روابط سريعة.
        val links = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        links.addView(chip("عدّل ملفي") {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        links.addView(chip("شارك إنجازي") { NawafShare.shareLastTask(this) },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6f) })
        links.addView(chip("الإعدادات المتقدمة") {
            startActivity(Intent(this, MainActivity::class.java))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(links, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18f) })

        root.addView(text("نواف AI من تطوير نواف البوسطة — مبني على PhoneDive لعمر التميمي (GPLv3).",
            11f, muted).apply {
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
            setPadding(0, dp(6f), 0, dp(6f))
        }
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text(title, 15f, ink, bold = true))
        labels.addView(text(sub, 12f, muted))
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
        val svc = AgentService.instance ?: run {
            Toast.makeText(this, "فعّل خدمة نواف AI من إمكانية الوصول أولاً", Toast.LENGTH_LONG).show()
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            return
        }
        if (!Prefs(this).hasActiveCredentials) {
            Toast.makeText(this, "ضيف مفتاحك المجاني من الإعدادات المتقدمة أولاً", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java))
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        svc.startSession(listenNow = true)
        moveTaskToBack(true)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startVoice()
    }

    /** الأوامر المجانية أولاً وفوراً، والباقي بيروح لمحرك الذكاء. */
    private fun runCommand(cmd: String) {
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
