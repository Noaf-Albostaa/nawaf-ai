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

        // مؤقّت بأرقام عربية مكتوبة أو منطوقة ببساطة: "مؤقت خمس دقايق"
        timerSeconds(n)?.let { secs ->
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, secs)
                putExtra(AlarmClock.EXTRA_MESSAGE, "نواف AI")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return try {
                ctx.startActivity(intent)
                "حطّيت مؤقّت ${humanDuration(secs)}$who"
            } catch (e: Exception) {
                null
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

    private val wordNumbers = mapOf(
        "واحد" to 1, "وحده" to 1, "دقيقه" to 1, "ثانيه" to 1,
        "تنين" to 2, "اثنين" to 2, "دقيقتين" to 2,
        "تلات" to 3, "ثلاث" to 3, "اربع" to 4, "أربع" to 4,
        "خمس" to 5, "خمسه" to 5, "ست" to 6, "سبع" to 7, "ثمان" to 8,
        "تسع" to 9, "عشر" to 10, "عشره" to 10, "نص ساعه" to 30,
    )

    private fun timerSeconds(n: String): Int? {
        if (!listOf("موقت", "مؤقت", "تايمر", "timer", "منبه بعد").any { it in n }) return null
        val digit = Regex("(\\d+)").find(n)?.groupValues?.get(1)?.toIntOrNull()
        val amount = digit ?: wordNumbers.entries.firstOrNull { it.key in n }?.value ?: return null
        val unit = when {
            listOf("ساعه", "ساعات", "hour").any { it in n } -> 3600
            listOf("ثانيه", "ثواني", "second").any { it in n } -> 1
            else -> 60 // الافتراضي دقائق، هيك الناس بتحكي
        }
        val secs = amount * unit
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
