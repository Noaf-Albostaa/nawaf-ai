package com.manasadigital.nawafai

/** Text helpers for English and Jordanian Arabic speech. */
object Words {
    private val tashkeel = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val punctuation = Regex("[\\p{Punct}،؟؛«»“”…]")

    /** Lowercase, no punctuation, one space, and one spelling for each Arabic letter form. */
    fun norm(text: String): String = text.lowercase()
        .replace(tashkeel, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
        .replace(punctuation, " ")
        .split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    fun hasArabic(text: String) = text.any { it in '\u0600'..'\u06FF' }

    private val stop = setOf("stop", "stop stop", "stop it", "cancel", "وقف", "اوقف", "بس", "خلص", "خلاص",
        "الغي", "وقف وقف", "استنى", "ستوب")
    /** The whole utterance is a stop command. "بس افتح" (but open) is not. */
    fun isStop(text: String) = norm(text) in stop

    private val yes = setOf("yes", "yeah", "yep", "yup", "ok", "okay", "sure", "do it", "go", "go ahead", "confirm",
        "approve", "install", "send", "send it", "اه", "ايوه", "ايوا", "نعم", "اكيد", "تمام", "ماشي", "يلا", "موافق",
        "ابعث", "ابعت", "ارسل", "اوكي", "طبعا", "ثبت", "ثبتها", "نزل", "نزلها")
    private val no = setOf("no", "nope", "don't", "dont", "not", "never", "cancel", "stop", "abort", "skip", "nevermind", "never mind",
        "لا", "لاء", "مش", "مو", "ما", "بلاش", "الغي", "الغاء", "كنسل", "الغيها", "كنسلها", "وقف", "اترك", "اتركها")
    private val hesitateOrDelay = setOf("wait", "hold", "later", "maybe", "but",
        "استني", "استنى", "اصبر", "شوي", "بس", "لحظه", "بعدين", "دقيقه", "خليك", "مو متاكد", "مش متاكد")
    private val questionStarts = setOf("is", "are", "should", "shall", "can", "could", "will", "would", "do", "did",
        "هل", "شو", "ايش", "ليش", "كيف", "متي", "وين", "يعني")

    /**
     * true, false, or null when the reply is ambiguous/question/delayed.
     * Rules (strict safety order):
     * 1. Questions ("هل أرسل؟", "should I send?") -> null (clarify, never approve)
     * 2. Negation anywhere ("مش موافق", "مو موافق", "لا ترسل", "موافق بس لا تبعت") -> false
     * 3. Delay / hesitation ("تمام بس استنى", "wait") -> null
     * 4. Explicit affirmative -> true
     */
    fun yesNo(text: String): Boolean? {
        val raw = text.trim()
        if (raw.isEmpty()) return null
        val t = norm(raw)
        if (t.isEmpty()) return null
        val words = t.split(' ')
        // Negation ALWAYS wins immediately (even if a question mark is present alongside "لا").
        if (t in no || no.any { t.startsWith("$it ") } || words.any { it in no } ||
            t.contains("مش موافق") || t.contains("مو موافق") || t.contains("لا ترسل") || t.contains("لا تبعت") || t.contains("لا تبعث")
        ) return false
        // Questions never grant consent.
        if (raw.contains('?') || raw.contains('؟') || words.firstOrNull() in questionStarts) return null
        // Hesitation / condition / delay ("تمام بس استنى") never grants consent.
        if (words.any { it in hesitateOrDelay } || hesitateOrDelay.any { t.contains(" $it ") }) return null
        if (t in yes || yes.any { t.startsWith("$it ") } || words.any { it in yes }) return true
        return null
    }

    private val strictYes = setOf(
        "yes", "yeah", "yep", "ok", "okay", "sure", "confirm", "go ahead", "do it",
        "yes please", "send", "send it", "delete", "delete it", "proceed",
        "نعم", "اه", "ايوه", "ايوا", "اكيد", "تمام", "ماشي", "موافق", "اوكي", "يلا",
        "نعم نعم", "اه اه", "ابعث", "ابعت", "ابعثها", "ابعتها", "ارسل", "ارسلها",
        "احذف", "احذفها", "امسح", "امسحها", "حذف", "ارسال", "كمل"
    )

    /** Strict spoken confirmation for Live mode (negation, questions, and delay never approve). */
    fun strictSpokenConfirm(text: String): Boolean? {
        val verdict = yesNo(text)
        if (verdict == false) return false
        if (verdict == null) return null
        val t = norm(text)
        if (t in strictYes) return true
        val parts = t.split(' ')
        if (parts.size <= 3 && parts.firstOrNull() in strictYes) return true
        return null
    }

    private val resume = setOf("continue", "go on", "resume", "كمل", "كملي", "كمل كمل", "يلا كمل")
    fun isResume(text: String) = norm(text) in resume
}
