package com.manasadigital.nawafai

import android.content.Context

/*
 * نواف AI — ملف تعريف المستخدم.
 * الفكرة بسيطة: أول ما يثبّت الواحد التطبيق، منسأله مين هو وشو بيحتاج،
 * ومن هالجواب بيكيّف التطبيق حاله: خط أكبر لكبار السن، اقتراحات على قد شغله.
 * كل شي بينحفظ على الجهاز نفسه، ما بيطلع لبرا.
 */
data class NawafProfile(
    val done: Boolean = false,
    val name: String = "",
    val age: Int = 0,
    val dailyTasks: String = "",
    val culture: String = "",
    val interests: String = "",
    val mainUse: String = "",
) {
    /** فوق الستين: واجهة أبسط وخط أكبر وكلام أوضح. */
    val elderly: Boolean get() = age >= 60

    /** صغير ومهتم بالتقنية: واجهة سريعة ومختصرة. */
    val compact: Boolean get() = age in 1..35

    /** معامل تكبير الخط حسب العمر. */
    val fontScale: Float get() = when {
        age >= 70 -> 1.45f
        age >= 60 -> 1.3f
        age >= 50 -> 1.15f
        else -> 1f
    }

    private fun has(vararg words: String): Boolean {
        val all = "$dailyTasks $culture $interests $mainUse".lowercase()
        return words.any { it in all }
    }

    /** اقتراحات أوامر جاهزة على قد شغل المستخدم واهتماماته. */
    fun suggestions(): List<String> {
        val out = ArrayList<String>()
        when {
            has("تجارة", "بيع", "محل", "زبائن", "زباين", "متجر", "شغل حر", "فواتير") -> {
                out += "افتح واتساب"
                out += "حط مؤقت 10 دقايق"
                out += "قديش البطارية"
            }
            has("دراسة", "طالب", "جامعة", "مدرسة", "تعليم", "تدريس", "مدرب") -> {
                out += "افتح الملاحظات"
                out += "حط مؤقت 25 دقيقة"
                out += "شو التاريخ اليوم"
            }
            has("تقنية", "برمجة", "ذكاء", "كمبيوتر", "تصميم", "محتوى", "سوشيال") -> {
                out += "افتح يوتيوب وابحث عن ذكاء اصطناعي"
                out += "افتح الإعدادات"
                out += "قديش ضايل مساحة"
            }
            elderly -> {
                out += "افتح الهاتف"
                out += "كبّر الصوت"
                out += "شغّل الفلاش"
            }
            else -> {
                out += "افتح واتساب"
                out += "شغّل الفلاش"
                out += "قديش الساعة"
            }
        }
        if (elderly && "شغّل الفلاش" !in out) out += "شغّل الفلاش"
        return out.distinct().take(4)
    }

    /** سطر تعريفي قصير بينحط بسياق النموذج حتى يخاطب المستخدم على قده. */
    fun promptLine(): String {
        if (!done) return ""
        val bits = ArrayList<String>()
        if (name.isNotBlank()) bits += "اسمه $name"
        if (age > 0) bits += "عمره $age"
        if (dailyTasks.isNotBlank()) bits += "مهامه اليومية: $dailyTasks"
        if (interests.isNotBlank()) bits += "اهتماماته: $interests"
        if (elderly) bits += "خاطبه بكلام بسيط وواضح وبخطوات قصيرة"
        return if (bits.isEmpty()) "" else "ملف المستخدم: " + bits.joinToString("، ") + "."
    }
}

object NawafProfileStore {
    private const val FILE = "nawaf_ai_profile"

    fun load(ctx: Context): NawafProfile {
        val sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return NawafProfile(
            done = sp.getBoolean("done", false),
            name = sp.getString("name", "") ?: "",
            age = sp.getInt("age", 0),
            dailyTasks = sp.getString("tasks", "") ?: "",
            culture = sp.getString("culture", "") ?: "",
            interests = sp.getString("interests", "") ?: "",
            mainUse = sp.getString("main_use", "") ?: "",
        )
    }

    fun save(ctx: Context, p: NawafProfile) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean("done", true)
            .putString("name", p.name.trim())
            .putInt("age", p.age)
            .putString("tasks", p.dailyTasks.trim())
            .putString("culture", p.culture.trim())
            .putString("interests", p.interests.trim())
            .putString("main_use", p.mainUse.trim())
            .apply()
    }

    // مفاتيح نواف AI الإضافية (وضع المعلّم ودرع الخصوصية) بنفس الملف.
    fun teacherMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("teacher_mode", false)

    fun setTeacherMode(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("teacher_mode", on).apply()
    }

    fun privacyShield(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("privacy_shield", true)

    fun setPrivacyShield(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("privacy_shield", on).apply()
    }

    /** وضع السرعة: قراءة الشاشة نصياً، ولقطة بس عند الحاجة. مفعّل افتراضياً. */
    fun fastMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("fast_mode", true)

    fun setFastMode(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("fast_mode", on).apply()
    }

    fun lastTask(ctx: Context): String =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("last_task", "") ?: ""

    fun setLastTask(ctx: Context, task: String) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("last_task", task).apply()
    }
}
