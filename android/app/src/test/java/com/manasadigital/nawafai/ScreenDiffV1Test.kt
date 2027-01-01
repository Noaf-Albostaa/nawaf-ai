package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenDiffV1Test {

    @Test
    fun applyingDiffProducesExactSameSnapshot() {
        val s1 = ScreenDiffV1.Snapshot(
            session = "s1",
            window = "w1",
            rev = 10,
            app = "demo.chat",
            nodes = listOf(
                ScreenDiffV1.CompactNode("a", "button", "بحث", clickable = true),
                ScreenDiffV1.CompactNode("b", "list", "المحادثات"),
            ),
        )
        val s2 = s1.copy(
            rev = 11,
            nodes = listOf(
                ScreenDiffV1.CompactNode("a", "button", "بحث", clickable = true),
                ScreenDiffV1.CompactNode("c", "field", "ابحث عن اسم", editable = true),
            ),
        )
        val diff = ScreenDiffV1.computeDiff(s1, s2)
        assertNotNull(diff)
        val applied = ScreenDiffV1.applyDiff(s1, diff!!)
        assertEquals(s2, applied)
    }

    @Test
    fun mismatchedBaseRevisionReturnsNull() {
        val s1 = ScreenDiffV1.Snapshot("s1", "w1", rev = 10, app = "demo.chat", nodes = emptyList())
        val badDiff = ScreenDiffV1.Diff("s1", "w1", base = 9, rev = 11, remove = emptyList(), upsert = emptyList())
        assertNull(ScreenDiffV1.applyDiff(s1, badDiff))
    }

    @Test
    fun duplicateContactNamesReturnAmbiguousInsteadOfGuessing() {
        val snap = ScreenDiffV1.Snapshot(
            session = "s1",
            window = "w1",
            rev = 1,
            app = "demo.chat",
            nodes = listOf(
                ScreenDiffV1.CompactNode("1", "button", "أحمد", clickable = true),
                ScreenDiffV1.CompactNode("2", "button", "أحمد", clickable = true),
            ),
        )
        val res = ScreenDiffV1.resolveTarget(snap, labelQuery = "أحمد")
        assertTrue(res is ScreenDiffV1.TargetMatch.Ambiguous)
        assertEquals(2, (res as ScreenDiffV1.TargetMatch.Ambiguous).candidates.size)
    }

    @Test
    fun sanitizerMasksPasswordsAndOtpNumbers() {
        assertEquals("[REDACTED_FIELD]", ScreenDiffV1.sanitizeLabel("Secret123", isPasswordField = true))
        val clean = ScreenDiffV1.sanitizeLabel("كود التفعيل 482910")
        assertFalse(clean.contains("482910"))
    }
}
