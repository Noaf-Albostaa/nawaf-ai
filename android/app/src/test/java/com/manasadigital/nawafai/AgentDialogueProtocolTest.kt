package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AgentDialogueProtocolTest {

    @Test
    fun sharingPolicyDefaultsAllSensitiveFieldsOff() {
        val policy = AgentDialogueProtocol.SharingPolicy()
        assertTrue(policy.shareFreeTimeSlots)
        assertFalse(policy.shareBusyReasons)
        assertFalse(policy.shareLocation)
        assertFalse(policy.shareCalendarTitles)
        assertFalse(policy.shareContacts)
        assertFalse(policy.shareFinancialInfo)
        assertFalse(policy.sharePersonalNotes)

        val reloaded = AgentDialogueProtocol.SharingPolicy.fromJson(policy.toJson().toString())
        assertEquals(policy, reloaded)
    }

    @Test
    fun firstMessageAlwaysIncludesAiDisclosure() {
        val out = AgentDialogueProtocol.ensureAiDisclosure("أحمد فاضي الساعة 5؟", ownerName = "نواف", language = "ar")
        assertTrue(out.contains("ذكاء اصطناعي"))
        assertTrue(out.contains("نواف"))

        val already = AgentDialogueProtocol.ensureAiDisclosure("أنا مساعد ذكاء اصطناعي، مرحباً", ownerName = "نواف")
        assertEquals("أنا مساعد ذكاء اصطناعي، مرحباً", already)
    }

    @Test
    fun roundLimitPreventsInfiniteLoopsAndRespectsTerminalStates() {
        assertEquals(
            AgentDialogueProtocol.Status.ACTIVE,
            AgentDialogueProtocol.nextStatus(currentRound = 2, maxRounds = 8, requested = AgentDialogueProtocol.Status.ACTIVE),
        )
        assertEquals(
            AgentDialogueProtocol.Status.NEEDS_HUMAN,
            AgentDialogueProtocol.nextStatus(currentRound = 8, maxRounds = 8, requested = AgentDialogueProtocol.Status.ACTIVE),
        )
        assertEquals(
            AgentDialogueProtocol.Status.AGREED,
            AgentDialogueProtocol.nextStatus(currentRound = 3, maxRounds = 8, requested = AgentDialogueProtocol.Status.AGREED),
        )
        assertEquals(
            AgentDialogueProtocol.Status.UNABLE,
            AgentDialogueProtocol.nextStatus(currentRound = 3, maxRounds = 8, requested = AgentDialogueProtocol.Status.UNABLE),
        )
        assertEquals(
            AgentDialogueProtocol.Status.DECLINED,
            AgentDialogueProtocol.nextStatus(currentRound = 1, maxRounds = 8, requested = AgentDialogueProtocol.Status.DECLINED),
        )
    }

    @Test
    fun historyStorePersistsAndDeletesDialogues() {
        val tmp = Files.createTempFile("dialogues-test", ".json").toFile()
        tmp.deleteOnExit()
        val store = AgentDialogueProtocol.DialogueHistoryStore(tmp)
        val msg = AgentDialogueProtocol.DialogueMessage(
            sessionId = "s1",
            senderId = "u1",
            senderLabel = "مساعد نواف",
            isMine = true,
            goal = "اتفق على موعد بكرا",
            text = "أنا مساعد ذكاء اصطناعي أتحدث نيابةً عن نواف.",
            round = 1,
            status = AgentDialogueProtocol.Status.AGREED,
        )
        val session = AgentDialogueProtocol.DialogueSession(
            id = "s1",
            friendId = "f1",
            friendName = "أحمد",
            goal = "اتفق على موعد بكرا",
            status = AgentDialogueProtocol.Status.AGREED,
            messages = listOf(msg),
            agreedSummary = "موعد غداً الساعة 5 مساءً",
        )
        store.upsert(session)
        val loaded = store.loadAll()
        assertEquals(1, loaded.size)
        assertEquals("موعد غداً الساعة 5 مساءً", loaded.first().agreedSummary)
        assertTrue(store.delete("s1"))
        assertTrue(store.loadAll().isEmpty())
    }
}
