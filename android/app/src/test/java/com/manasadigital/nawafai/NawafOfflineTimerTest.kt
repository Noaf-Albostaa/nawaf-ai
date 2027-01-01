package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Test

class NawafOfflineTimerTest {

    @Test
    fun parsesArabicWrittenCompoundAndFractionDurations() {
        assertEquals(300, NawafOffline.parseTimerSeconds("مؤقت خمس دقائق"))
        assertEquals(900, NawafOffline.parseTimerSeconds("مؤقت خمس عشرة دقيقة"))
        assertEquals(90, NawafOffline.parseTimerSeconds("مؤقت دقيقة ونص"))
        assertEquals(1800, NawafOffline.parseTimerSeconds("مؤقت نص ساعة"))
        assertEquals(3600, NawafOffline.parseTimerSeconds("مؤقت ساعة"))
        assertEquals(900, NawafOffline.parseTimerSeconds("مؤقت ربع ساعة"))
        assertEquals(120, NawafOffline.parseTimerSeconds("مؤقت دقيقتين"))
        assertEquals(900, NawafOffline.parseTimerSeconds("مؤقت ١٥ دقيقة"))
        assertEquals(1800, NawafOffline.parseTimerSeconds("مؤقت 30 دقيقة"))
    }
}
