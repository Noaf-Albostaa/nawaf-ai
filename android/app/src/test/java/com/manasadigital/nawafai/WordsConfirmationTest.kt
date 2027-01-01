package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordsConfirmationTest {

    @Test
    fun negationQuestionsAndDelayNeverApprove() {
        assertEquals(false, Words.yesNo("مش موافق"))
        assertEquals(false, Words.yesNo("مو موافق"))
        assertEquals(false, Words.yesNo("لا ترسل"))
        assertEquals(false, Words.yesNo("موافق بس لا تبعت"))
        assertNull(Words.yesNo("هل أرسل؟"))
        assertNull(Words.yesNo("تمام بس استنى"))

        assertEquals(false, Words.strictSpokenConfirm("مش موافق"))
        assertEquals(false, Words.strictSpokenConfirm("لا ترسل"))
        assertNull(Words.strictSpokenConfirm("هل أرسل؟"))
        assertNull(Words.strictSpokenConfirm("تمام بس استنى"))
    }

    @Test
    fun explicitShortAffirmativeApproves() {
        assertEquals(true, Words.yesNo("نعم"))
        assertEquals(true, Words.yesNo("أرسل"))
        assertEquals(true, Words.strictSpokenConfirm("نعم"))
        assertEquals(true, Words.strictSpokenConfirm("موافق"))
    }
}
