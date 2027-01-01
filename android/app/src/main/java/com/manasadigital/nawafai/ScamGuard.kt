package com.manasadigital.nawafai

/**
 * noaf.ai — Scam Guard (#6).
 * 0ms, zero-network local heuristic analyzer for phishing URLs, shortened links,
 * punycode/IP hosts, urgent money/OTP lures, and sender anomalies (Arabic + English).
 */
object ScamGuard {

    enum class Level { UNKNOWN, SAFE, SUSPICIOUS, HIGH_RISK }

    data class ScamResult(
        val score: Int,
        val level: Level,
        val reasons: List<String>,
        val urls: List<String>,
    )

    private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val rawIpHostRegex = Regex("""^https?://\d{1,3}(\.\d{1,3}){3}([:/]|$)""", RegexOption.IGNORE_CASE)
    private val shortenedHosts = setOf(
        "bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "rebrand.ly",
        "rb.gy", "shorturl.at", "ow.ly", "buff.ly", "goo.gl", "tiny.cc",
    )
    private val suspiciousTlds = setOf(".xyz", ".top", ".click", ".zip", ".loan", ".gq", ".tk", ".ml", ".cf")

    private val urgentPatterns = listOf(
        Regex("""ايقاف\s*(حساب|البطاق|بطاقت)|تجميد\s*الحساب|تحديث\s*البيانات|حظر\s*حسابك"""),
        Regex("""\b(suspended|verify now|urgent action|account locked|act immediately|click immediately)\b""", RegexOption.IGNORE_CASE),
    )
    private val moneyLures = listOf(
        Regex("""تحويل\s*(مبلغ|فوري|عاجل)|ربحت\s*(جائزه|مليون|مال)|ادفع\s*الرسوم|استلم\s*جائزتك"""),
        Regex("""\b(wire transfer|won a prize|claim your prize|processing fee|gift card|crypto giveaway)\b""", RegexOption.IGNORE_CASE),
    )
    private val otpStealLures = listOf(
        Regex("""(ارسل|ابعت|أرسل|اعطني|أعطني|زودني|زوّدني|شارك).{0,24}(رمز\s*التحقق|كود|otp|كلمة\s*المرور|الباسورد)"""),
        Regex("""\b(send|share|reply with|enter)\b.{0,20}\b(otp|verification code|pin|password)\b""", RegexOption.IGNORE_CASE),
    )
    private val benignOtpNotice = Regex("""(لا\s*تشارك|do\s*not\s*share|never\s*share)""", RegexOption.IGNORE_CASE)
    private val brandTerms = listOf("bank", "بنك", "paypal", "amazon", "apple", "dhl", "aramex", "ارامكس", "stc", "zain", "زين")

    fun analyze(text: String, sender: String? = null): ScamResult {
        val cleaned = LocalTools.arabicDigitsToLatin(text).trim()
        if (cleaned.isBlank()) {
            return ScamResult(0, Level.UNKNOWN, listOf("لم يُدخَل أي نص أو رابط للفحص"), emptyList())
        }
        val norm = normalizeForScan(cleaned)
        val urls = urlRegex.findAll(cleaned).map { it.value.trimEnd('.', ',', ';', ')', ']') }.distinct().toList()

        var score = 0
        val reasons = ArrayList<String>()

        for (url in urls) {
            val lowerUrl = url.lowercase()
            val host = lowerUrl.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':')
            if (rawIpHostRegex.containsMatchIn(lowerUrl)) {
                score += 45
                reasons += "رابط بعنوان IP مباشر (مريب جداً)"
            }
            if (host.contains("xn--")) {
                score += 40
                reasons += "رابط بنطاق مموّه (punycode)"
            }
            if (shortenedHosts.any { host == it || host.endsWith(".$it") }) {
                score += 30
                reasons += "رابط مختصر يخفي الوجهة الحقيقية ($host)"
            }
            if (suspiciousTlds.any { host.endsWith(it) }) {
                score += 25
                reasons += "نطاق منخفض الموثوقية ($host)"
            }
            if (lowerUrl.startsWith("http://")) {
                score += 15
                reasons += "رابط غير مشفّر (HTTP)"
            }
        }

        if (urgentPatterns.any { it.containsMatchIn(norm) || it.containsMatchIn(cleaned) }) {
            score += 25
            reasons += "لغة تهديد أو استعجال لإيقاف الحساب"
        }
        if (moneyLures.any { it.containsMatchIn(norm) || it.containsMatchIn(cleaned) }) {
            score += 30
            reasons += "إغراء مالي أو طلب تحويل فوري"
        }
        val asksOtp = otpStealLures.any { it.containsMatchIn(norm) || it.containsMatchIn(cleaned) }
        val warnsNotToShare = benignOtpNotice.containsMatchIn(norm) || benignOtpNotice.containsMatchIn(cleaned)
        if (asksOtp && !warnsNotToShare) {
            score += 45
            reasons += "يطلب إرسال رمز تحقق (OTP) أو كلمة مرور"
        }

        val senderClean = sender?.trim().orEmpty()
        if (senderClean.isNotEmpty()) {
            val senderLower = senderClean.lowercase()
            val numericSender = senderClean.count { it.isDigit() } >= 8
            val claimsBrand = brandTerms.any { norm.contains(it) }
            if (numericSender && claimsBrand && !urls.isEmpty()) {
                score += 25
                reasons += "رسالة باسم جهة رسمية من رقم شخصي مع رابط"
            }
            if (claimsBrand && senderLower.contains("gmail.com")) {
                score += 30
                reasons += "انتحال جهة رسمية عبر بريد مجاني"
            }
        }

        val capped = score.coerceIn(0, 100)
        val level = when {
            capped >= 60 -> Level.HIGH_RISK
            capped >= 25 -> Level.SUSPICIOUS
            else -> Level.SAFE
        }
        return ScamResult(capped, level, reasons.distinct(), urls)
    }

    private fun normalizeForScan(s: String): String = LongTermMemory.normalizeArabic(s)

    fun formatArabicVerdict(result: ScamResult): String = when (result.level) {
        Level.UNKNOWN -> "أدخل نصاً أو رابطاً أولاً لإجراء الفحص المحلي."
        Level.SAFE -> "لم نجد مؤشرات احتيال واضحة محلياً (${result.score}/100) — الفحص محلي ولا يضمن سلامة الروابط المجهولة 100%."
        Level.SUSPICIOUS -> "مشبوه (${result.score}/100): ${result.reasons.joinToString(" · ")}"
        Level.HIGH_RISK -> "خطر مرتفع (${result.score}/100) — لا تضغط الرابط! ${result.reasons.joinToString(" · ")}"
    }
}
