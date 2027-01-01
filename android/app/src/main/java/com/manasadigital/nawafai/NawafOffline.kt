package com.manasadigital.nawafai

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings

/*
 * أوامر نواف AI المجانية: بتشتغل على الجهاز نفسه، بلا مفتاح وبلا إنترنت.
 * هاي الطبقة الأولى قبل أي مزوّد ذكاء اصطناعي، وبتغطي الاستخدام اليومي:
 * فلاش، صوت، مؤقّت، إعدادات الواي فاي والبلوتوث، واتصال برقم.
 * فتح التطبيقات والبحث والحسابات موجودة أصلاً بمحرك Instant وTeleport وLocalTools.
 */
object NawafOffline {

    private var torchOn = false

    /** بيرجع رد عربي إذا نفّذ الأمر، أو null إذا مو من اختصاصه. */
    fun run(ctx: Context, raw: String): String? {
        val t = LocalTools.arabicDigitsToLatin(raw).trim()
        val n = Words.norm(t)
        val profile = NawafProfileStore.load(ctx)
        val who = if (profile.name.isNotBlank()) " يا ${profile.name.trim()}" else ""

        // الفلاش
        if (n.contains("فلاش") || n.contains("الكشاف") || n.contains("flashlight") || n.contains("torch")) {
            val turnOff = listOf("طفي", "اطفي", "سكر", "سكّر", "وقف", "off").any { it in n }
            return setTorch(ctx, !turnOff, who)
        }

        // الصوت
        if (listOf("كبر الصوت", "كبّر الصوت", "علي الصوت", "علّي الصوت", "ارفع الصوت", "volume up").any { it in n }) {
            adjustVolume(ctx, up = true)
            return "كبّرت الصوت$who"
        }
        if (listOf("صغر الصوت", "وطي الصوت", "خفف الصوت", "نزل الصوت", "volume down").any { it in n }) {
            adjustVolume(ctx, up = false)
            return "خفّفت الصوت$who"
        }
        if (listOf("اسكت", "كتم الصوت", "mute").any { n == it || n.startsWith("$it ") }) {
            val am = ctx.getSystemService(AudioManager::class.java)
            am?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            return "كتمت الصوت$who"
        }

        // إعدادات سريعة: لوحات النظام الرسمية، بلا صلاحيات إضافية.
        if (listOf("اعدادات الواي فاي", "إعدادات الواي فاي", "افتح الواي فاي", "wifi settings").any { it in t || it in n }) {
            openPanel(ctx, Settings.Panel.ACTION_WIFI)
            return "فتحت إعدادات الواي فاي$who، اختر الشبكة من عندك"
        }
        if (listOf("البلوتوث", "bluetooth").any { it in n } && listOf("افتح", "شغل", "اعدادات", "إعدادات").any { it in n }) {
            openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS)
            return "فتحت إعدادات البلوتوث$who"
        }
        if (listOf("وضع الطيران", "الطيران").any { it in n }) {
            openSettings(ctx, Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            return "فتحت وضع الطيران$who، فعّله من الزر قدامك"
        }
        if (listOf("سطوع", "اضاءه الشاشه", "إضاءة الشاشة", "brightness").any { it in n }) {
            openSettings(ctx, Settings.ACTION_DISPLAY_SETTINGS)
            return "فتحت إعدادات الشاشة$who، حرّك مؤشر السطوع"
        }

        // مؤقّت بأرقام عربية أو مكتوبة أو مركّبة أو كسور: "مؤقت خمس عشرة دقيقة"، "دقيقة ونص"، "نص ساعة"
        parseTimerSeconds(n)?.let { secs ->
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, secs)
                putExtra(AlarmClock.EXTRA_MESSAGE, "noaf.ai")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                ctx.startActivity(intent)
                "فتحت شاشة إعداد المؤقّت (${humanDuration(secs)})$who — تأكد من بدئه في تطبيق الساعة."
            } catch (e: Exception) {
                "ما لقيت تطبيق ساعة يدعم المؤقّت$who."
            }
        }

        // اتصال برقم مكتوب: منفتح لوحة الاتصال والرقم جاهز، والضغطة الأخيرة إلك.
        val callMatch = Regex("(?:اتصل|اتّصل|دق|call)\\s*(?:على|ب|to)?\\s*([+0-9][0-9\\s-]{5,})").find(t)
        if (callMatch != null) {
            val number = callMatch.groupValues[1].replace(" ", "").replace("-", "")
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                ctx.startActivity(intent)
                "جهّزت الرقم $number$who، اضغط زر الاتصال"
            } catch (e: Exception) {
                null
            }
        }

        return null
    }

    private fun setTorch(ctx: Context, on: Boolean, who: String): String {
        return try {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val id = cm?.cameraIdList?.firstOrNull { camId ->
                cm.getCameraCharacteristics(camId)
                    .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "ما لقيت فلاش بهالجهاز$who"
            cm.setTorchMode(id, on)
            torchOn = on
            if (on) "شغّلت الفلاش$who" else "طفّيت الفلاش$who"
        } catch (e: Exception) {
            "ما قدرت أوصل للفلاش$who"
        }
    }

    private fun adjustVolume(ctx: Context, up: Boolean) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        repeat(2) {
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                AudioManager.FLAG_SHOW_UI,
            )
        }
    }

    private fun openPanel(ctx: Context, action: String) {
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching {
                ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            }
        }
        openSettings(ctx, Settings.ACTION_WIFI_SETTINGS)
    }

    private fun openSettings(ctx: Context, action: String) {
        runCatching {
            ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private val unitWords = setOf(
        "دقيقه", "دقائق", "دقايق", "دقيقتين", "ساعه", "ساعات", "ساعتين",
        "ثانيه", "ثواني", "ثانيتين", "minute", "minutes", "min", "second", "seconds", "sec", "hour", "hours",
    )

    private val numberWords = mapOf(
        "واحد" to 1, "واحده" to 1, "وحده" to 1,
        "تنين" to 2, "اثنين" to 2, "اثنان" to 2,
        "تلات" to 3, "ثلاث" to 3, "ثلاثه" to 3, "تلاته" to 3,
        "اربع" to 4, "اربعه" to 4,
        "خمس" to 5, "خمسه" to 5,
        "ست" to 6, "سته" to 6,
        "سبع" to 7, "سبعه" to 7,
        "ثمان" to 8, "ثمانيه" to 8, "تمانيه" to 8,
        "تسع" to 9, "تسعه" to 9,
        "عشر" to 10, "عشره" to 10,
        "احد عشر" to 11, "حداشر" to 11,
        "اثنا عشر" to 12, "اطناشر" to 12,
        "ثلاثه عشر" to 13, "تلتعشر" to 13,
        "اربعه عشر" to 14, "اربعطشر" to 14,
        "خمس عشرة" to 15, "خمس عشره" to 15, "خمسه عشر" to 15, "خمستعشر" to 15, "خمستاشر" to 15,
        "عشرين" to 20, "ثلاثين" to 30, "تلاتين" to 30, "اربعين" to 40, "خمسين" to 50,
    )

    /**
     * Pure testable Arabic + English timer duration parser.
     * Supports Arabic/Latin digits, compound numbers ("خمس عشرة دقيقة" -> 900s),
     * duals ("دقيقتين" -> 120s), and fractions ("دقيقة ونص" -> 90s, "نص ساعة" -> 1800s, "ربع ساعة" -> 900s).
     */
    fun parseTimerSeconds(raw: String): Int? {
        val n = Words.norm(LocalTools.arabicDigitsToLatin(raw))
        if (!listOf("موقت", "مؤقت", "تايمر", "timer", "منبه بعد").any { it in n }) return null

        // Special whole-phrase fractions for hours
        if (n.contains("نص ساعه") || n.contains("نصف ساعه")) return 1800
        if (n.contains("ربع ساعه")) return 900
        if (n.contains("ساعتين")) return 7200
        if (n.contains("ثانيتين")) return 2
        if (n.contains("دقيقتين")) return 120

        val unit = when {
            listOf("ساعه", "ساعات", "hour").any { it in n } -> 3600
            listOf("ثانيه", "ثواني", "sec", "second").any { it in n } -> 1
            else -> 60
        }
        val hasHalf = n.contains("ونص") || n.contains("ونصف")

        // Remove unit words before reading number tokens so "دقيقة" never collides with "واحد".
        val stripped = n.split(' ').filterNot { it in unitWords }.joinToString(" ")

        // 1. Compound Arabic words (check longest phrases first!)
        var amount: Int? = null
        val digit = Regex("(\\d+)").find(stripped)?.groupValues?.get(1)?.toIntOrNull()
        if (digit != null) {
            amount = digit
        } else {
            val sortedKeys = numberWords.keys.sortedByDescending { it.length }
            for (k in sortedKeys) {
                if (Regex("""(^|\s)${Regex.escape(k)}(\s|$)""").containsMatchIn(stripped)) {
                    amount = numberWords[k]
                    break
                }
            }
        }
        // Implicit singular ("مؤقت ساعة", "مؤقت دقيقة ونص", "timer for a minute")
        if (amount == null) {
            if (listOf("ساعه", "دقيقه", "ثانيه", "hour", "minute", "second").any { it in n }) {
                amount = 1
            } else {
                return null
            }
        }
        val secs = amount * unit + if (hasHalf) unit / 2 else 0
        return if (secs in 1..86400) secs else null
    }

    private fun humanDuration(secs: Int): String = when {
        secs % 3600 == 0 -> "${secs / 3600} ساعة"
        secs % 60 == 0 -> "${secs / 60} دقيقة"
        else -> "$secs ثانية"
    }
}

/** نص مشاركة جاهز بعد المهمة: لحظة الانتشار على السوشيال. */
object NawafShare {
    fun shareLastTask(ctx: Context) {
        val task = NawafProfileStore.lastTask(ctx)
        val profile = NawafProfileStore.load(ctx)
        val who = if (profile.name.isNotBlank()) "أنا ${profile.name.trim()}، " else ""
        val body = if (task.isNotBlank()) {
            "${who}قلت لنواف AI: «$task» ونفّذها عني على موبايلي بالعربي.\nنواف AI — مساعد عربي بيتحكم بموبايلك بصوتك، من تطوير نواف البوسطة."
        } else {
            "${who}عم جرّب نواف AI، مساعد عربي بيتحكم بموبايلي بصوتي وبينفّذ عني.\nمن تطوير نواف البوسطة."
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
            putExtra(Intent.EXTRA_SUBJECT, "نواف AI")
        }
        ctx.startActivity(Intent.createChooser(intent, "شارك مع نواف AI"))
    }
}
