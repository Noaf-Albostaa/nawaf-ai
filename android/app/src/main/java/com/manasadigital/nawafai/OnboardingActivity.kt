package com.manasadigital.nawafai

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/*
 * مقابلة التعارف بأول تثبيت — قلب فكرة نواف AI.
 * منسأل: شو اسمك؟ شو مهامك اليومية؟ قديش عمرك؟ شو ثقافتك واهتماماتك؟
 * وشو أكثر شي بتستخدم موبايلك مشانه؟ ومن الجواب بيكيّف التطبيق حاله فوراً.
 */
class OnboardingActivity : Activity() {

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    private val ink = NawafPalette.INK              // #111111
    private val muted = NawafPalette.MUTED          // #6B7280
    private val accent = NawafPalette.MANASA_RED    // #E31E24
    private val fieldBg = NawafPalette.SOFT_PINK    // #FDECEC

    private lateinit var nameInput: EditText
    private lateinit var ageInput: EditText
    private lateinit var tasksInput: EditText
    private lateinit var cultureInput: EditText
    private lateinit var interestsInput: EditText
    private lateinit var mainUseInput: EditText
    private lateinit var preview: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLightEdgeToEdge(this)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val old = NawafProfileStore.load(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(22f), dp(40f), dp(22f), dp(32f))
        }

        root.addView(TextView(this).apply {
            text = "أهلاً فيك بـ noaf.ai"
            textSize = 32f
            setTextColor(ink)
            typeface = NawafType.heading(this@OnboardingActivity, extraBold = true)
        })
        root.addView(TextView(this).apply {
            text = "أنا مساعدك على الموبايل، بحكي عربي وبنفّذ عنك. قبل ما نبلّش، خلّيني أتعرّف عليك حتى أظبط حالي على قدّك. كل شي بتكتبه بيضل على جهازك."
            textSize = 16f
            setTextColor(muted)
            typeface = NawafType.body(this@OnboardingActivity, bold = false)
            setPadding(0, dp(8f), 0, dp(18f))
        })

        nameInput = field(root, "شو اسمك؟", "مثال: أبو أحمد", old.name)
        ageInput = field(root, "قديش عمرك؟", "مثال: 65", if (old.age > 0) old.age.toString() else "", numeric = true)
        tasksInput = field(root, "شو مهامك اليومية؟", "مثال: تجارة وزبائن، أو دراسة، أو تدريس", old.dailyTasks)
        cultureInput = field(root, "شو ثقافتك أو خلفيتك؟", "مثال: بحب التقنية والأخبار، أو بفضّل الكلام البسيط", old.culture)
        interestsInput = field(root, "شو اهتماماتك؟", "مثال: رياضة، طبخ، ذكاء اصطناعي، محتوى", old.interests)
        mainUseInput = field(root, "شو أكثر شي بتستخدم موبايلك مشانه؟", "مثال: واتساب ومكالمات، أو شغل وتصوير", old.mainUse)

        // أزرار سريعة بتعبّي الحقول بنقرة وحدة، خصوصاً لكبار السن.
        root.addView(TextView(this).apply {
            text = "أو اختر بنقرة:"
            textSize = 14f
            setTextColor(muted)
            setPadding(0, dp(6f), 0, dp(6f))
        })
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("تجارة وزبائن", "طالب ودراسة", "تقنية ومحتوى", "مكالمات وواتساب").forEach { label ->
            chips.addView(Button(this).apply {
                text = label
                textSize = 13f
                setTextColor(ink)
                isAllCaps = false
                typeface = NawafType.heading(this@OnboardingActivity, extraBold = false)
                background = GradientDrawable().apply {
                    cornerRadius = dp(999f).toFloat()
                    setColor(Color.WHITE)
                    setStroke(dp(1f), 0x1A111111)
                }
                setOnClickListener {
                    tasksInput.setText(label)
                    refreshPreview()
                }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4f) })
        }
        root.addView(chips)

        preview = TextView(this).apply {
            textSize = 15f
            setTextColor(ink)
            typeface = NawafType.body(this@OnboardingActivity, bold = false)
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            background = GradientDrawable().apply {
                cornerRadius = dp(14f).toFloat()
                setColor(fieldBg)
                setStroke(dp(1f), 0x1AE31E24)
            }
        }
        root.addView(preview, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(16f)
            bottomMargin = dp(16f)
        })

        val save = Button(this).apply {
            text = "هيك تمام، بلّشنا"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = NawafType.heading(this@OnboardingActivity, extraBold = true)
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = dp(999f).toFloat()
                setColor(accent)
            }
            setPadding(0, dp(16f), 0, dp(16f))
            setOnClickListener { saveAndFinish() }
        }
        root.addView(save, LinearLayout.LayoutParams(-1, -2))

        root.addView(TextView(this).apply {
            text = "تخطّي هلا، بعبّيها بعدين"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(muted)
            typeface = NawafType.body(this@OnboardingActivity, bold = false)
            setPadding(0, dp(14f), 0, 0)
            setOnClickListener {
                NawafProfileStore.save(this@OnboardingActivity, NawafProfileStore.load(this@OnboardingActivity))
                goHome()
            }
        })

        // المعاينة الحية: أول ما يكتب عمره بيشوف التكييف بعينه.
        listOf(nameInput, ageInput, tasksInput, interestsInput).forEach { input ->
            input.addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable?) = refreshPreview()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        refreshPreview()
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            addView(root)
        })
    }

    private fun field(
        parent: LinearLayout,
        label: String,
        hint: String,
        value: String,
        numeric: Boolean = false,
    ): EditText {
        parent.addView(TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(ink)
            typeface = NawafType.heading(this@OnboardingActivity, extraBold = false)
            setPadding(0, dp(10f), 0, dp(4f))
        })
        val input = EditText(this).apply {
            this.hint = hint
            setText(value)
            textSize = 16f
            setTextColor(ink)
            setHintTextColor(muted)
            typeface = NawafType.body(this@OnboardingActivity, bold = false)
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            background = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(fieldBg)
                setStroke(dp(1f), 0x1A111111)
            }
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
        }
        parent.addView(input, LinearLayout.LayoutParams(-1, -2))
        return input
    }

    private fun currentProfile(): NawafProfile = NawafProfile(
        done = true,
        name = nameInput.text.toString(),
        age = ageInput.text.toString().filter { it.isDigit() }.toIntOrNull()?.coerceIn(0, 120) ?: 0,
        dailyTasks = tasksInput.text.toString(),
        culture = cultureInput.text.toString(),
        interests = interestsInput.text.toString(),
        mainUse = mainUseInput.text.toString(),
    )

    private fun refreshPreview() {
        val p = currentProfile()
        val who = if (p.name.isNotBlank()) "يا ${p.name.trim()}" else "فيك"
        val adapt = when {
            p.elderly -> "عمرك فوق الستين، فكبّرت الخط والأزرار وبسّطت الكلام عليك."
            p.age in 50..59 -> "كبّرت الخط شوي حتى يريح عينك."
            p.compact -> "واجهتك سريعة ومختصرة مع اختصارات جاهزة."
            else -> "واجهتك متوازنة وواضحة."
        }
        preview.text = "أهلاً $who. $adapt\nاقتراحاتي إلك: ${p.suggestions().joinToString("، ")}"
        preview.textSize = 15f * p.fontScale
    }

    private fun saveAndFinish() {
        val p = currentProfile()
        NawafProfileStore.save(this, p)
        // عربي أولاً: لغة الواجهة والصوت من أول تشغيل.
        val prefs = Prefs(this)
        prefs.appLanguage = "ar"
        prefs.languageMode = "ar"
        if (p.elderly) prefs.ttsMode = "system"
        Toast.makeText(
            this,
            if (p.name.isNotBlank()) "تمام يا ${p.name.trim()}، ظبطت حالي على قدّك" else "تمام، ظبطت حالي على قدّك",
            Toast.LENGTH_LONG,
        ).show()
        goHome()
    }

    private fun goHome() {
        startActivity(Intent(this, NawafHomeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        })
        finish()
    }
}
