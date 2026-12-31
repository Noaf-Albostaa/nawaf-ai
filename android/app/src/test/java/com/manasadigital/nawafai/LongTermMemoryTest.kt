package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class LongTermMemoryTest {

    @Test
    fun normalizesArabicForSearchAndDeduplication() {
        val tmp = Files.createTempFile("ltm-norm", ".json").toFile()
        tmp.deleteOnExit()
        val mem = LongTermMemory(tmp) { 1_000_000L }
        mem.save("عِيدُ ميلاد أبو علي يوم 15 أبريل", tags = listOf("عائلة"))
        val hits = mem.search("عيد ميلاد ابو علي")
        assertEquals(1, hits.size)
        assertTrue(mem.promptBlock("ابو علي").contains("15"))
    }

    @Test
    fun expiresNotesOlderThanOneYearAndPersistsAcrossReload() {
        val tmp = Files.createTempFile("ltm-exp", ".json").toFile()
        tmp.deleteOnExit()
        var now = 1_000_000_000L
        val m1 = LongTermMemory(tmp) { now }
        m1.save("ملاحظة قديمة جداً")
        now += LongTermMemory.YEAR_AGE_MS + 1_000L
        val m2 = LongTermMemory(tmp) { now }
        assertTrue(m2.all().isEmpty())
    }

    @Test
    fun deleteAndClearWork() {
        val tmp = Files.createTempFile("ltm-del", ".json").toFile()
        tmp.deleteOnExit()
        val mem = LongTermMemory(tmp) { 10_000L }
        val note = mem.save("صفقة الشغل الأسبوع الماضي")
        assertTrue(mem.delete(note.id))
        assertTrue(mem.all().isEmpty())
        mem.save("تجربة")
        mem.clear()
        assertTrue(mem.all().isEmpty())
    }
}
