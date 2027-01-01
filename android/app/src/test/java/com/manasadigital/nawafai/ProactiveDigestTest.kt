package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveDigestTest {

    @Test
    fun classifiesArabicAndEnglishNotifications() {
        assertEquals(ProactiveDigest.AlertKind.BANK_DEBIT, ProactiveDigest.classify("com.bank", "بنك", "تم خصم 250 ريال من بطاقتك"))
        assertEquals(ProactiveDigest.AlertKind.BILL, ProactiveDigest.classify("com.util", "كهرباء", "فاتورة كهرباء مستحقة اليوم"))
        assertEquals(ProactiveDigest.AlertKind.REMINDER, ProactiveDigest.classify("com.cal", "تذكير", "موعد الدواء بعد 20 دقيقة"))
        assertEquals(ProactiveDigest.AlertKind.MISSED_CALL, ProactiveDigest.classify("com.google.android.dialer", "سامي", "مكالمة فائتة"))
        assertEquals(ProactiveDigest.AlertKind.OTP, ProactiveDigest.classify("com.bank", "OTP", "رمز التحقق 123456"))
        assertEquals(ProactiveDigest.AlertKind.UNANSWERED_MSG, ProactiveDigest.classify("com.whatsapp", "سامي", "وينك؟"))
    }

    @Test
    fun morningBriefingExcludesOtpAndRespectsWordCap() {
        val now = 1_000_000_000L
        val entries = listOf(
            ProactiveDigest.AlertEntry("1", "bank", "بنك", "خصم 250", ProactiveDigest.AlertKind.BANK_DEBIT, now - 1000),
            ProactiveDigest.AlertEntry("2", "bank", "OTP", "999111", ProactiveDigest.AlertKind.OTP, now - 1000),
            ProactiveDigest.AlertEntry("3", "util", "كهرباء", "فاتورة اليوم", ProactiveDigest.AlertKind.BILL, now - 2000),
            ProactiveDigest.AlertEntry("4", "cal", "موعد الدواء", "بعد 20 دقيقة", ProactiveDigest.AlertKind.REMINDER, now - 3000),
            ProactiveDigest.AlertEntry("5", "wa", "سامي", "وينك", ProactiveDigest.AlertKind.UNANSWERED_MSG, now - 4000),
        )
        val script = ProactiveDigest.buildMorningBriefing(entries, now)
        assertFalse(script.contains("999111"))
        assertTrue(script.contains("بنكية"))
        assertTrue(script.contains("فواتير"))
        assertTrue(script.split(Regex("""\s+""")).size <= ProactiveDigest.MAX_BRIEFING_WORDS)
    }
}
