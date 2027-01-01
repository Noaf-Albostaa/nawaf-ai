package com.manasadigital.nawafai.core

import com.manasadigital.nawafai.ExecutionMode
import com.manasadigital.nawafai.LongTermMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChatMemoryAcceptanceTest {

    private class FakeTransport(private val replyText: String = "رد تجريبي", private val onCall: (() -> Unit)? = null) : ChatProviderTransport {
        var lastRequest: ChatCompletionRequest? = null
        override fun complete(req: ChatCompletionRequest): Result<ChatCompletionResponse> {
            lastRequest = req
            onCall?.invoke()
            return Result.success(ChatCompletionResponse(text = replyText, promptTokens = 42, completionTokens = 12, latencyMs = 15))
        }
    }

    @Test
    fun memoryPersistsAcrossProcessRestartAndExcludesUnrelatedProject() {
        val file = File.createTempFile("nawaf_mem_test_1", ".json")
        try {
            val s1 = PersistentChatMemoryStore(file)
            val c1 = s1.createConversation("محادثة أولى")
            val orch1 = AssistantOrchestrator(s1, FakeTransport())
            orch1.handleUserTurn(c1, "اسمي أحمد", ExecutionMode.LOCAL_ONLY, "local_only", "", "")
            s1.saveFact(MemoryFact(kind = MemoryKind.PROJECT, scope = "proj_nawaf", text = "مشروع نواف"))
            s1.saveFact(MemoryFact(kind = MemoryKind.PROJECT, scope = "proj_other", text = "مشروع منفصل آخر"))

            // Simulate full process kill + reopen with a fresh store instance
            val s2 = PersistentChatMemoryStore(file)
            val c2 = s2.createConversation("محادثة جديدة", projectScope = "proj_nawaf")
            val ctx = ContextBuilder.build(s2, c2, "شو خطتنا لمشروع نواف؟")
            assertTrue(ctx.usedFacts.any { it.text.contains("أحمد") })
            assertTrue(ctx.usedFacts.any { it.text.contains("مشروع نواف") })
            assertFalse(ctx.usedFacts.any { it.text.contains("مشروع منفصل آخر") })
        } finally {
            file.delete()
        }
    }

    @Test
    fun correctingNameSupersedesOldFactAndInvalidatesSummary() {
        val file = File.createTempFile("nawaf_mem_test_2", ".json")
        try {
            val store = PersistentChatMemoryStore(file)
            val conv = store.createConversation("اختبار التصحيح")
            store.updateConversation(conv.id, summary = "ملخص قديم يذكر أحمد")
            val orch = AssistantOrchestrator(store, FakeTransport())

            orch.handleUserTurn(conv, "اسمي أحمد", ExecutionMode.LOCAL_ONLY, "local_only", "", "")
            orch.handleUserTurn(conv, "صحّح اسمي إلى محمود", ExecutionMode.LOCAL_ONLY, "local_only", "", "")

            val active = store.listFacts()
            assertEquals(1, active.size)
            assertTrue(active.first().text.contains("محمود"))
            assertFalse(active.first().text.contains("أحمد"))
            // Old summary invalidated immediately
            assertEquals("", store.getConversation(conv.id)?.summary)
        } finally {
            file.delete()
        }
    }

    @Test
    fun wipeDuringPendingApiCallPreventsResurrection() {
        val file = File.createTempFile("nawaf_mem_test_3", ".json")
        try {
            val store = PersistentChatMemoryStore(file)
            val conv = store.createConversation("معلق")
            val fake = FakeTransport(replyText = "رد متأخر بعد المسح") {
                // Simulate user pressing "امسح كل بياناتي المحلية" while request is in flight!
                store.wipeAllLocalData()
            }
            val orch = AssistantOrchestrator(store, fake)
            val result = orch.handleUserTurn(conv, "مرحبا", ExecutionMode.CLOUD_TEXT_ONLY, "openrouter", "openai/gpt-4o-mini", "dummy-key")
            assertTrue(result.droppedDueToWipe)
            assertTrue(store.listConversations().isEmpty())
            assertTrue(store.listMessages(conv.id).isEmpty())
            assertTrue(store.listFacts().isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test
    fun ephemeralConversationAndSecretsLeaveZeroTrace() {
        val file = File.createTempFile("nawaf_mem_test_4", ".json")
        try {
            val store = PersistentChatMemoryStore(file)
            val eph = store.createConversation("مؤقتة", isEphemeral = true)
            val orch = AssistantOrchestrator(store, FakeTransport())
            orch.handleUserTurn(eph, "تذكر هذه الملاحظة المؤقتة", ExecutionMode.LOCAL_ONLY, "local_only", "", "")
            store.closeEphemeral(eph.id)

            assertTrue(store.listConversations().isEmpty())
            assertTrue(store.listFacts().isEmpty())

            // Secrets/OTP/API keys must be rejected even in normal chats
            val normal = store.createConversation("عادية")
            assertNull(store.saveFact(MemoryFact(kind = MemoryKind.PERSONAL, text = "كلمة المرور 123456", sourceConversationId = normal.id)))
            assertNull(store.saveFact(MemoryFact(kind = MemoryKind.PERSONAL, text = "رمز التحقق OTP هو 482910", sourceConversationId = normal.id)))
            assertNull(store.saveFact(MemoryFact(kind = MemoryKind.PERSONAL, text = "AIzaSyDummySecret1234567890", sourceConversationId = normal.id)))
            assertTrue(store.listFacts().isEmpty())
        } finally {
            file.delete()
        }
    }

    @Test
    fun providerSwitchKeepsHistoryAndMemory() {
        val file = File.createTempFile("nawaf_mem_test_5", ".json")
        try {
            val store = PersistentChatMemoryStore(file)
            val conv = store.createConversation("تبديل مزوّد")
            val t1 = FakeTransport("رد من المزوّد الأول")
            val t2 = FakeTransport("رد من المزوّد الثاني")

            AssistantOrchestrator(store, t1).handleUserTurn(conv, "اسمي سارة", ExecutionMode.LOCAL_ONLY, "local_only", "", "")
            AssistantOrchestrator(store, t1).handleUserTurn(conv, "مرحبا", ExecutionMode.CLOUD_TEXT_ONLY, "deepseek", "deepseek-chat", "k1")
            AssistantOrchestrator(store, t2).handleUserTurn(conv, "هل تذكر اسمي؟", ExecutionMode.CLOUD_TEXT_ONLY, "openrouter", "openai/gpt-4o-mini", "k2")

            assertNotNull(t2.lastRequest)
            assertTrue(t2.lastRequest!!.systemPrompt.contains("سارة"))
            assertTrue(store.listMessages(conv.id).size >= 5)
        } finally {
            file.delete()
        }
    }

    @Test
    fun forgetCommandRemovesFactAndPreventsRecall() {
        val file = File.createTempFile("nawaf_mem_test_6", ".json")
        try {
            val store = PersistentChatMemoryStore(file)
            val conv = store.createConversation("نسيان")
            val orch = AssistantOrchestrator(store, FakeTransport())
            orch.handleUserTurn(conv, "تذكر إني أحب القهوة التركية", ExecutionMode.LOCAL_ONLY, "local_only", "", "")
            assertEquals(1, store.listFacts().size)

            orch.handleUserTurn(conv, "انسَ القهوة", ExecutionMode.LOCAL_ONLY, "local_only", "", "")
            assertTrue(store.listFacts().isEmpty())

            val recall = orch.handleUserTurn(conv, "ماذا تتذكر عني؟", ExecutionMode.LOCAL_ONLY, "local_only", "", "")
            assertFalse(recall.assistantMessage.content.contains("القهوة"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun legacyMigrationRunsExactlyOnce() {
        val legacyFile = File.createTempFile("nawaf_legacy_ltm", ".json")
        val newFile = File.createTempFile("nawaf_new_mem", ".json")
        try {
            val ltm = LongTermMemory(legacyFile)
            ltm.save("معلومة قديمة مهمة")
            val store = PersistentChatMemoryStore(newFile)
            assertEquals(1, store.migrateLegacyLongTermMemory(legacyFile))
            // Second call must be a no-op
            assertEquals(0, store.migrateLegacyLongTermMemory(legacyFile))
            assertEquals(1, store.listFacts().size)
        } finally {
            legacyFile.delete()
            newFile.delete()
        }
    }

    @Test
    fun unsupportedProviderIsRejectedWithoutFallbackToOpenRouter() {
        val transport = OpenAiCompatibleChatTransport()
        val req = ChatCompletionRequest(
            providerId = "gemini_live",
            modelId = "gemini-live-1",
            apiKey = "fake-gemini-key",
            systemPrompt = "",
            messages = emptyList(),
        )
        val res = transport.complete(req)
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is IllegalArgumentException)
    }
}
