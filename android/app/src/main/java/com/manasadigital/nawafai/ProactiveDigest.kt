package com.manasadigital.nawafai

/**
 * noaf.ai — Proactive Smart Alerts & 30-second Arabic Morning Briefing (#2).
 * Pure Kotlin classifier + script builder operating on PhoneBrain notifications (never exposes raw OTPs).
 */
object ProactiveDigest {

    enum class AlertKind { BANK_DEBIT, BILL, REMINDER, MISSED_CALL, UNANSWERED_MSG, OTP, OTHER }

    data class AlertEntry(
        val key: String,
        val app: String,
        val title: String,
        val text: String,
        val kind: AlertKind,
        val postedAtMs: Long,
    )

    const val DAY_MS = 24L * 3_600_000L
    const val MAX_BRIEFING_WORDS = 80

    private val otpRegex = Regex("""(رمز\s*التحقق|كود\s*التفعيل|\botp\b|verification\s*code|passcode)""", RegexOption.IGNORE_CASE)
    private val bankDebitRegex = Regex("""(خصم|سحب|تم\s*الدفع|عمليه\s*شراء|debited|withdrawn|charged|payment\s*of)""", RegexOption.IGNORE_CASE)
    private val currencyRegex = Regex("""(دينار|ريال|د\.أ|درهم|دولار|\bjod\b|\bsar\b|\baed\b|\busd\b|\beur\b)""", RegexOption.IGNORE_CASE)
    private val billRegex = Regex("""(فاتوره|استحقاق|موعد\s*السداد|\bbill\b|\binvoice\b|\bdue\s*date\b)""", RegexOption.IGNORE_CASE)
    private val reminderRegex = Regex("""(تذكير|موعد|تنبيه|تقويم|\breminder\b|\bappointment\b|\bcalendar\b|\bmeeting\b)""", RegexOption.IGNORE_CASE)
    private val missedCallRegex = Regex("""(مكالمه\s*فائته|لم\s*يرد|اتصال\s*فائت|\bmissed\s*call\b|\bmissed\s*voice\s*call\b)""", RegexOption.IGNORE_CASE)
    private val dialerPackages = setOf(
        "com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer", "com.android.incallui",
    )
    private val msgPackages = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.facebook.orca",
    )

    fun classify(pkg: String, title: String, text: String): AlertKind {
        val norm = LongTermMemory.normalizeArabic("$title $text")
        if (otpRegex.containsMatchIn(norm) || otpRegex.containsMatchIn("$title $text")) return AlertKind.OTP
        if (bankDebitRegex.containsMatchIn(norm) || (currencyRegex.containsMatchIn(norm) && norm.contains("بطاق"))) return AlertKind.BANK_DEBIT
        if (billRegex.containsMatchIn(norm)) return AlertKind.BILL
        if (missedCallRegex.containsMatchIn(norm) || (pkg in dialerPackages && norm.contains("فائت"))) return AlertKind.MISSED_CALL
        if (reminderRegex.containsMatchIn(norm)) return AlertKind.REMINDER
        if (pkg in msgPackages && (title.isNotBlank() || text.isNotBlank())) return AlertKind.UNANSWERED_MSG
        return AlertKind.OTHER
    }

    fun pruneAndDedupe(entries: List<AlertEntry>, nowMs: Long, maxItems: Int = 100): List<AlertEntry> {
        val cutoff = nowMs - DAY_MS
        val byKey = LinkedHashMap<String, AlertEntry>()
        for (e in entries.sortedByDescending { it.postedAtMs }) {
            if (e.kind == AlertKind.OTP) continue
            if (e.postedAtMs < cutoff) continue
            if (!byKey.containsKey(e.key)) byKey[e.key] = e
            if (byKey.size >= maxItems) break
        }
        return byKey.values.toList()
    }

    /** Builds a concise Arabic morning briefing (~30s spoken, strictly <= 80 words). */
    fun buildMorningBriefing(
        entries: List<AlertEntry>,
        nowMs: Long,
        permissionMissing: Boolean = false,
    ): String {
        if (permissionMissing) {
            return "تعذّرت قراءة التنبيهات لأن صلاحية الوصول للإشعارات غير مفعّلة. فعّلها من الإعدادات إذا أردت ملخص الصباح."
        }
        val fresh = pruneAndDedupe(entries, nowMs)
        val debits = fresh.filter { it.kind == AlertKind.BANK_DEBIT }
        val bills = fresh.filter { it.kind == AlertKind.BILL }
        val reminders = fresh.filter { it.kind == AlertKind.REMINDER }
        val missedCalls = fresh.filter { it.kind == AlertKind.MISSED_CALL }
        val msgs = fresh.filter { it.kind == AlertKind.UNANSWERED_MSG }

        if (debits.isEmpty() && bills.isEmpty() && reminders.isEmpty() && missedCalls.isEmpty() && msgs.isEmpty()) {
            return "صباح الخير! ما عندك تنبيهات مالية أو فواتير أو مكالمات فائتة أو مواعيد جديدة اليوم. يومك سعيد."
        }
        val parts = ArrayList<String>()
        parts += "صباح الخير، هذا ملخصك السريع:"
        if (missedCalls.isNotEmpty()) {
            val callers = missedCalls.mapNotNull { it.title.takeIf { t -> t.isNotBlank() } }.distinct().take(2)
            val detail = if (callers.isNotEmpty()) " من ${callers.joinToString(" و")}" else ""
            parts += "عندك ${missedCalls.size} مكالمات فائتة$detail."
        }
        if (debits.isNotEmpty()) parts += "عندك ${debits.size} تنبيهات بنكية أو خصومات."
        if (bills.isNotEmpty()) parts += "عندك ${bills.size} فواتير مستحقة."
        if (reminders.isNotEmpty()) {
            val first = reminders.first().title.ifBlank { reminders.first().text }.take(35)
            parts += "عندك ${reminders.size} مواعيد أو تذكيرات، أولها: $first."
        }
        if (msgs.isNotEmpty()) {
            val names = msgs.mapNotNull { it.title.takeIf { t -> t.isNotBlank() } }.distinct().take(2)
            val detail = if (names.isNotEmpty()) " من ${names.joinToString(" و")}" else ""
            parts += "عندك ${msgs.size} رسائل بانتظار ردك$detail."
        }
        val script = parts.joinToString(" ")
        val words = script.split(Regex("""\s+""")).filter { it.isNotBlank() }
        return if (words.size <= MAX_BRIEFING_WORDS) script else words.take(MAX_BRIEFING_WORDS).joinToString(" ")
    }
}
