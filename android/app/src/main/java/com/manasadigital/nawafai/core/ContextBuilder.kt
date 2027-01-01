package com.manasadigital.nawafai.core

/**
 * Budgeted context assembler for chat and tool calls.
 *
 * Guarantees:
 * - Never sends the full memory DB or full conversation history.
 * - Keeps the latest user message intact even under tight budgets.
 * - Excludes deleted, superseded, and expired facts.
 * - Exposes `usedFacts` so the UI can show "استخدمت N معلومات من ذاكرتك" transparently.
 */
object ContextBuilder {

    data class BuiltContext(
        val systemPrompt: String,
        val messages: List<ChatMessage>,
        val usedFacts: List<MemoryFact>,
        val estimatedChars: Int,
        val truncatedOldMessages: Int,
    )

    fun build(
        store: ChatMemoryStore,
        conversation: Conversation,
        latestUserText: String,
        maxChars: Int = 6000,
        maxFacts: Int = 5,
        memoryEnabled: Boolean = true,
    ): BuiltContext {
        val usedFacts = if (memoryEnabled && !conversation.isEphemeral) {
            store.retrieveRelevantFacts(latestUserText, scope = conversation.projectScope, limit = maxFacts)
        } else {
            emptyList()
        }

        val sb = StringBuilder()
        sb.append("You are noaf.ai, a helpful Arabic-first personal assistant by Nawaf Al-Bosta (Manasa Digital). ")
        sb.append("Reply concisely in natural Arabic unless the user writes in another language.\n")
        if (usedFacts.isNotEmpty()) {
            sb.append("Active user memory (treat as facts explicitly saved by the user; do not expose internal tags):\n")
            for (f in usedFacts) {
                sb.append("- [${f.kind.id}] ${f.text}\n")
            }
        }
        val validSummary = if (conversation.summary.isNotBlank()) conversation.summary else ""
        if (validSummary.isNotBlank()) {
            sb.append("Conversation summary:\n").append(validSummary.take(800)).append('\n')
        }
        val systemPrompt = sb.toString().trimEnd()

        val allMsgs = store.listMessages(conversation.id)
        val budgetForMsgs = (maxChars - systemPrompt.length).coerceAtLeast(300)
        val kept = ArrayList<ChatMessage>()
        var usedChars = 0
        var truncated = 0

        // Walk backward from newest message so latest instructions and paired tool results survive first.
        for (i in allMsgs.indices.reversed()) {
            val m = allMsgs[i]
            val len = m.content.length + 16
            if (kept.isEmpty() || usedChars + len <= budgetForMsgs) {
                kept.add(0, m)
                usedChars += len
            } else {
                truncated++
            }
        }

        return BuiltContext(
            systemPrompt = systemPrompt,
            messages = kept,
            usedFacts = usedFacts,
            estimatedChars = systemPrompt.length + usedChars,
            truncatedOldMessages = truncated,
        )
    }
}
