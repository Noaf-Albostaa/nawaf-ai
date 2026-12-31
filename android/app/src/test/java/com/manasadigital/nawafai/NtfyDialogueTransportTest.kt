package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NtfyDialogueTransportTest {

    @Test
    fun topicIsDeterministicRegardlessOfPartyOrder() {
        val t1 = NtfyDialogueTransport.topicForSession("sess-1", "AAAA1111", "BBBB2222")
        val t2 = NtfyDialogueTransport.topicForSession("sess-1", "BBBB2222", "AAAA1111")
        val t3 = NtfyDialogueTransport.topicForSession("sess-2", "AAAA1111", "BBBB2222")
        assertEquals(t1, t2)
        assertNotEquals(t1, t3)
        assertTrue(t1.startsWith("noaf-"))
        assertTrue(t1.length >= 20)
    }
}
