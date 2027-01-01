package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScamGuardTest {

    @Test
    fun blankInputReturnsUnknownNotSafe() {
        val res = ScamGuard.analyze("   ")
        assertEquals(ScamGuard.Level.UNKNOWN, res.level)
    }

    @Test
    fun safeMessageReturnsSafe() {
        val res = ScamGuard.analyze("مرحبا أحمد، نتلاقى اليوم الساعة 5 بالقهوة؟")
        assertEquals(ScamGuard.Level.SAFE, res.level)
        assertEquals(0, res.score)
    }

    @Test
    fun shortenedUrlAndUrgentArabicLureIsHighRisk() {
        val res = ScamGuard.analyze("عاجل تم إيقاف حسابك البنكي اضغط هنا فوراً http://bit.ly/3xyzabc لإعادة التفعيل وتحويل مبلغ")
        assertEquals(ScamGuard.Level.HIGH_RISK, res.level)
        assertTrue(res.urls.isNotEmpty())
        assertTrue(res.reasons.isNotEmpty())
    }

    @Test
    fun punycodeAndRawIpAreFlagged() {
        val res = ScamGuard.analyze("تحقق من حسابك http://192.168.1.9/login أو https://xn--pple-43d.com")
        assertEquals(ScamGuard.Level.HIGH_RISK, res.level)
    }

    @Test
    fun legitOtpNoticeWithWarningScoresLowerThanOtpStealLure() {
        val legit = ScamGuard.analyze("رمز التحقق 482910 لا تشاركه مع أحد")
        val steal = ScamGuard.analyze("أرسل لي رمز التحقق OTP فوراً حتى لا يتم إيقاف حسابك")
        assertTrue(steal.score > legit.score)
        assertEquals(ScamGuard.Level.SAFE, legit.level)
    }
}
