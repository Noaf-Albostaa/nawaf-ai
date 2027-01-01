package com.manasadigital.nawafai.core

import com.manasadigital.nawafai.LocalIntentModel
import com.manasadigital.nawafai.LongTermMemory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Unified transactional repository interface for conversations, messages, structured memory facts,
 * tasks, deletion tombstones, and usage records.
 *
 * Designed so JVM unit tests run identically against the real persistence logic without Robolectric.
 */
interface ChatMemoryStore {
    fun currentWipeEpoch(): Long
    fun wipeAllLocalData(): Long

    // Conversations
    fun createConversation(title: String = "محادثة جديدة", projectScope: String = "global", isEphemeral: Boolean = false): Conversation
    fun listConversations(includeArchived: Boolean = false, query: String = ""): List<Conversation>
    fun getConversation(id: String): Conversation?
    fun updateConversation(id: String, title: String? = null, pinned: Boolean? = null, archived: Boolean? = null, summary: String? = null): Conversation?
    fun deleteConversation(id: String, deleteDerivedMemories: Boolean): Boolean

    // Messages
    fun appendMessage(msg: ChatMessage, expectedWipeEpoch: Long = currentWipeEpoch()): Boolean
    fun listMessages(conversationId: String): List<ChatMessage>
    fun updateMessageStatus(messageId: String, status: MessageStatus, newContent: String? = null): Boolean

    // Memory Facts
    fun saveFact(fact: MemoryFact, expectedWipeEpoch: Long = currentWipeEpoch()): MemoryFact?
    fun correctFactBySlot(slotKey: String, newText: String, kind: MemoryKind, scope: String = "global", sourceMessageId: String? = null, conversationId: String? = null): MemoryFact?
    fun listFacts(kind: MemoryKind? = null, includeInactive: Boolean = false, query: String = ""): List<MemoryFact>
    fun deleteFact(id: String): Boolean
    fun retrieveRelevantFacts(query: String, scope: String = "global", limit: Int = 5): List<MemoryFact>

    // Tasks
    fun upsertTask(task: TaskRecord, expectedWipeEpoch: Long = currentWipeEpoch()): Boolean
    fun listTasks(status: TaskStatus? = null): List<TaskRecord>
    fun updateTaskStatus(taskId: String, status: TaskStatus, stepNote: String = ""): Boolean

    // Usage
    fun recordUsage(record: UsageRecord)
    fun listUsage(): List<UsageRecord>

    // Migration & Export
    fun migrateLegacyLongTermMemory(legacyFile: File): Int
    fun exportJson(): String
    fun importJson(json: String): Int
}

/**
 * Guards against saving passwords, OTP codes, API keys, or card numbers as long-term memory.
 */
object MemorySafetyGuard {
    private val secretKeywords = Regex(
        """(كلمه\s*المرور|الباسورد|باسوورد|password|passwd|رمز\s*التحقق|كود\s*التفعيل|\botp\b|pin|cvv|api\s*key|secret|bearer|رقم\s*البطاقه)""",
        RegexOption.IGNORE_CASE,
    )
    private val apiKeyLike = Regex("""(AIza[0-9A-Za-z\-_]{12,}|sk-[0-9A-Za-z\-_]{10,}|ghp_[0-9A-Za-z]{20,})""")
    private val cardLike = Regex("""(?<!\d)(?:\d[ -]?){13,19}(?!\d)""")

    fun isSafeToPersistAsMemory(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val norm = LocalIntentModel.normalizeArabic(clean)
        if (secretKeywords.containsMatchIn(clean) || secretKeywords.containsMatchIn(norm)) return false
        if (apiKeyLike.containsMatchIn(clean)) return false
        if (cardLike.containsMatchIn(clean)) return false
        return true
    }
}

/**
 * Atomic, process-locked, tombstone-protected persistent store (`filesDir/nawaf_memory_v2.json`).
 *
 * Guarantees:
 * - Ephemeral conversations live ONLY in RAM (never written to disk, index, or export).
 * - Deletion tombstones & wipeEpoch prevent stale writers or late API responses from resurrecting deleted data.
 * - Fact corrections mark old facts SUPERSEDED and invalidate affected conversation summaries.
 * - One-time idempotent migration from legacy `long_term_memory.json`.
 */
class PersistentChatMemoryStore(
    private val storeFile: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ChatMemoryStore {

    companion object {
        private val fileLocks = ConcurrentHashMap<String, Any>()
        private fun lockFor(f: File): Any =
            fileLocks.computeIfAbsent(runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)) { Any() }
    }

    // Ephemeral state stays strictly in RAM and vanishes when cleared or process ends.
    private val ephemeralConvs = ConcurrentHashMap<String, Conversation>()
    private val ephemeralMsgs = ConcurrentHashMap<String, MutableList<ChatMessage>>()

    private data class Snapshot(
        var wipeEpoch: Long = 1L,
        var migratedLegacyLtm: Boolean = false,
        val conversations: LinkedHashMap<String, Conversation> = LinkedHashMap(),
        val messages: LinkedHashMap<String, ChatMessage> = LinkedHashMap(),
        val facts: LinkedHashMap<String, MemoryFact> = LinkedHashMap(),
        val tombstones: LinkedHashSet<String> = LinkedHashSet(),
        val tasks: LinkedHashMap<String, TaskRecord> = LinkedHashMap(),
        val usage: ArrayList<UsageRecord> = ArrayList(),
    )

    private fun readLocked(): Snapshot {
        val s = Snapshot()
        if (!storeFile.exists()) return s
        runCatching {
            val o = JSONObject(storeFile.readText(Charsets.UTF_8))
            s.wipeEpoch = o.optLong("wipeEpoch", 1L)
            s.migratedLegacyLtm = o.optBoolean("migratedLegacyLtm", false)
            o.optJSONArray("tombstones")?.let { arr ->
                for (i in 0 until arr.length()) s.tombstones.add(arr.getString(i))
            }
            o.optJSONArray("conversations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val c = convFromJson(arr.getJSONObject(i))
                    if (c.id !in s.tombstones) s.conversations[c.id] = c
                }
            }
            o.optJSONArray("messages")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val m = msgFromJson(arr.getJSONObject(i))
                    if (m.id !in s.tombstones && m.conversationId !in s.tombstones) s.messages[m.id] = m
                }
            }
            o.optJSONArray("facts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val f = factFromJson(arr.getJSONObject(i))
                    if (f.id !in s.tombstones) s.facts[f.id] = f
                }
            }
            o.optJSONArray("tasks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val t = taskFromJson(arr.getJSONObject(i))
                    if (t.id !in s.tombstones) s.tasks[t.id] = t
                }
            }
            o.optJSONArray("usage")?.let { arr ->
                for (i in 0 until arr.length()) s.usage.add(usageFromJson(arr.getJSONObject(i)))
            }
        }
        return s
    }

    private fun writeLocked(s: Snapshot) {
        storeFile.parentFile?.mkdirs()
        val o = JSONObject()
            .put("version", 2)
            .put("wipeEpoch", s.wipeEpoch)
            .put("migratedLegacyLtm", s.migratedLegacyLtm)
            .put("tombstones", JSONArray(s.tombstones.toList().takeLast(5000)))
            .put("conversations", JSONArray().apply { s.conversations.values.forEach { put(convToJson(it)) } })
            .put("messages", JSONArray().apply { s.messages.values.forEach { put(msgToJson(it)) } })
            .put("facts", JSONArray().apply { s.facts.values.forEach { put(factToJson(it)) } })
            .put("tasks", JSONArray().apply { s.tasks.values.forEach { put(taskToJson(it)) } })
            .put("usage", JSONArray().apply { s.usage.takeLast(1000).forEach { put(usageToJson(it)) } })
        val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
        tmp.writeText(o.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(storeFile)) {
            storeFile.writeText(o.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    override fun currentWipeEpoch(): Long = synchronized(lockFor(storeFile)) { readLocked().wipeEpoch }

    override fun wipeAllLocalData(): Long = synchronized(lockFor(storeFile)) {
        ephemeralConvs.clear()
        ephemeralMsgs.clear()
        val prev = readLocked()
        val fresh = Snapshot(wipeEpoch = prev.wipeEpoch + 1L, migratedLegacyLtm = true)
        writeLocked(fresh)
        fresh.wipeEpoch
    }

    override fun createConversation(title: String, projectScope: String, isEphemeral: Boolean): Conversation {
        val now = clock()
        val conv = Conversation(title = title.trim().ifBlank { "محادثة جديدة" }, projectScope = projectScope, isEphemeral = isEphemeral, createdAtMs = now, updatedAtMs = now)
        if (isEphemeral) {
            ephemeralConvs[conv.id] = conv
            ephemeralMsgs[conv.id] = mutableListOf()
            return conv
        }
        synchronized(lockFor(storeFile)) {
            val s = readLocked()
            s.conversations[conv.id] = conv
            writeLocked(s)
        }
        return conv
    }

    fun closeEphemeral(conversationId: String) {
        ephemeralConvs.remove(conversationId)
        ephemeralMsgs.remove(conversationId)
    }

    override fun listConversations(includeArchived: Boolean, query: String): List<Conversation> {
        val qNorm = LocalIntentModel.normalizeArabic(query)
        val all = synchronized(lockFor(storeFile)) {
            readLocked().conversations.values.toList()
        }
        return all
            .filter { includeArchived || !it.archived }
            .filter { qNorm.isBlank() || LocalIntentModel.normalizeArabic(it.title).contains(qNorm) }
            .sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.updatedAtMs })
    }

    override fun getConversation(id: String): Conversation? {
        ephemeralConvs[id]?.let { return it }
        return synchronized(lockFor(storeFile)) { readLocked().conversations[id] }
    }

    override fun updateConversation(id: String, title: String?, pinned: Boolean?, archived: Boolean?, summary: String?): Conversation? {
        ephemeralConvs[id]?.let { cur ->
            val upd = cur.copy(
                title = title?.trim()?.ifBlank { cur.title } ?: cur.title,
                pinned = pinned ?: cur.pinned,
                archived = archived ?: cur.archived,
                summary = summary ?: cur.summary,
                updatedAtMs = clock(),
            )
            ephemeralConvs[id] = upd
            return upd
        }
        return synchronized(lockFor(storeFile)) {
            val s = readLocked()
            val cur = s.conversations[id] ?: return@synchronized null
            val upd = cur.copy(
                title = title?.trim()?.ifBlank { cur.title } ?: cur.title,
                pinned = pinned ?: cur.pinned,
                archived = archived ?: cur.archived,
                summary = summary ?: cur.summary,
                updatedAtMs = clock(),
            )
            s.conversations[id] = upd
            writeLocked(s)
            upd
        }
    }

    override fun deleteConversation(id: String, deleteDerivedMemories: Boolean): Boolean {
        if (ephemeralConvs.remove(id) != null) {
            ephemeralMsgs.remove(id)
            return true
        }
        return synchronized(lockFor(storeFile)) {
            val s = readLocked()
            if (!s.conversations.containsKey(id)) return@synchronized false
            s.conversations.remove(id)
            s.tombstones.add(id)
            val msgIds = s.messages.values.filter { it.conversationId == id }.map { it.id }
            msgIds.forEach {
                s.messages.remove(it)
                s.tombstones.add(it)
            }
            if (deleteDerivedMemories) {
                val factIds = s.facts.values.filter { it.sourceConversationId == id }.map { it.id }
                factIds.forEach {
                    s.facts.remove(it)
                    s.tombstones.add(it)
                }
            }
            writeLocked(s)
            true
        }
    }

    override fun appendMessage(msg: ChatMessage, expectedWipeEpoch: Long): Boolean {
        ephemeralMsgs[msg.conversationId]?.let { list ->
            synchronized(list) {
                if (list.none { it.id == msg.id }) list.add(msg)
            }
            return true
        }
        return synchronized(lockFor(storeFile)) {
            val s = readLocked()
            if (s.wipeEpoch != expectedWipeEpoch) return@synchronized false
            if (msg.id in s.tombstones || msg.conversationId in s.tombstones) return@synchronized false
            val conv = s.conversations[msg.conversationId] ?: return@synchronized false
            if (conv.isEphemeral) return@synchronized false
            s.messages[msg.id] = msg
            s.conversations[conv.id] = conv.copy(lastProviderId = msg.providerId, updatedAtMs = clock())
            writeLocked(s)
            true
        }
    }

    override fun listMessages(conversationId: String): List<ChatMessage> {
        ephemeralMsgs[conversationId]?.let { list -> synchronized(list) { return list.toList() } }
        return synchronized(lockFor(storeFile)) {
            readLocked().messages.values
                .filter { it.conversationId == conversationId }
                .sortedBy { it.createdAtMs }
        }
    }

    override fun updateMessageStatus(messageId: String, status: MessageStatus, newContent: String?): Boolean {
        ephemeralMsgs.values.forEach { list ->
            synchronized(list) {
                val idx = list.indexOfFirst { it.id == messageId }
                if (idx >= 0) {
                    val cur = list[idx]
                    list[idx] = cur.copy(status = status, content = newContent ?: cur.content)
                    return true
                }
            }
        }
        return synchronized(lockFor(storeFile)) {
            val s = readLocked()
            val cur = s.messages[messageId] ?: return@synchronized false
            s.messages[messageId] = cur.copy(status = status, content = newContent ?: cur.content)
            writeLocked(s)
            true
        }
    }

    override fun saveFact(fact: MemoryFact, expectedWipeEpoch: Long): MemoryFact? {
        if (!MemorySafetyGuard.isSafeToPersistAsMemory(fact.text)) return null
        return synchronized(lockFor(storeFile)) {
            val s = readLocked()
            if (s.wipeEpoch != expectedWipeEpoch) return@synchronized null
            if (fact.id in s.tombstones) return@synchronized null
            if (fact.sourceConversationId != null && fact.sourceConversationId in s.tombstones) return@synchronized null
            if (fact.sourceConversationId != null && ephemeralConvs.containsKey(fact.sourceConversationId)) return@synchronized null
            val now = clock()
            val saved = fact.copy(updatedAtMs = now)
            s.facts[saved.id] = saved
            invalidateAllSummariesLocked(s, now)
            writeLocked(s)
            saved
        }
    }

    override fun correctFactBySlot(
        slotKey: String,
        newText: String,
        kind: MemoryKind,
        scope: String,
        sourceMessageId: String?,
        conversationId: String?,
    ): MemoryFact? {
        if (!MemorySafetyGuard.isSafeToPersistAsMemory(newText)) return null
        return synchronized(lockFor(storeFile)) {
            val s = readLocked()
            val now = clock()
            var lastSupersededId: String? = null
            val existing = s.facts.values.filter {
                it.status == MemoryStatus.ACTIVE && it.slotKey == slotKey && it.scope == scope
            }
            for (old in existing) {
                s.facts[old.id] = old.copy(status = MemoryStatus.SUPERSEDED, updatedAtMs = now)
                lastSupersededId = old.id
            }
            val next = MemoryFact(
                id = UUID.randomUUID().toString(),
                kind = kind,
                scope = scope,
                slotKey = slotKey,
                text = newText.trim(),
                source = MemorySource.USER_STATED,
                sourceMessageId = sourceMessageId,
                sourceConversationId = conversationId,
                status = MemoryStatus.ACTIVE,
                supersedesId = lastSupersededId,
                createdAtMs = now,
                updatedAtMs = now,
            )
            s.facts[next.id] = next
            invalidateAllSummariesLocked(s, now)
            writeLocked(s)
            next
        }
    }

    private fun invalidateAllSummariesLocked(s: Snapshot, now: Long) {
        s.conversations.keys.toList().forEach { id ->
            val c = s.conversations[id] ?: return@forEach
            if (c.summary.isNotEmpty()) {
                s.conversations[id] = c.copy(summary = "", summaryInvalidatedAtMs = now)
            }
        }
    }

    override fun listFacts(kind: MemoryKind?, includeInactive: Boolean, query: String): List<MemoryFact> {
        val now = clock()
        val qNorm = LocalIntentModel.normalizeArabic(query)
        return synchronized(lockFor(storeFile)) {
            readLocked().facts.values
                .filter { kind == null || it.kind == kind }
                .filter { includeInactive || (it.status == MemoryStatus.ACTIVE && (it.expiresAtMs == null || it.expiresAtMs > now)) }
                .filter { qNorm.isBlank() || LocalIntentModel.normalizeArabic(it.text).contains(qNorm) }
                .sortedByDescending { it.updatedAtMs }
        }
    }

    override fun deleteFact(id: String): Boolean = synchronized(lockFor(storeFile)) {
        val s = readLocked()
        if (!s.facts.containsKey(id)) return@synchronized false
        s.facts.remove(id)
        s.tombstones.add(id)
        invalidateAllSummariesLocked(s, clock())
        writeLocked(s)
        true
    }

    override fun retrieveRelevantFacts(query: String, scope: String, limit: Int): List<MemoryFact> {
        val now = clock()
        val qNorm = LocalIntentModel.normalizeArabic(query)
        val tokens = qNorm.split(' ').filter { it.length >= 2 }
        return synchronized(lockFor(storeFile)) {
            readLocked().facts.values
                .filter { it.status == MemoryStatus.ACTIVE && (it.expiresAtMs == null || it.expiresAtMs > now) }
                .filter { it.scope == "global" || it.scope == scope }
                .map { fact ->
                    val fNorm = LocalIntentModel.normalizeArabic(fact.text)
                    var score = when {
                        fact.kind == MemoryKind.PERSONAL || fact.kind == MemoryKind.PREFERENCE -> 4
                        fact.scope == scope && scope != "global" -> 5
                        else -> 1
                    }
                    if (qNorm.isNotBlank() && fNorm.contains(qNorm)) score += 10
                    for (tok in tokens) if (fNorm.contains(tok)) score += 3
                    score to fact
                }
                .filter { (score, fact) ->
                    // Never pull an unrelated project fact into a different scope!
                    fact.kind != MemoryKind.PROJECT || fact.scope == scope || score >= 4
                }
                .sortedWith(compareByDescending<Pair<Int, MemoryFact>> { it.first }.thenByDescending { it.second.updatedAtMs })
                .take(limit)
                .map { it.second }
        }
    }

    override fun upsertTask(task: TaskRecord, expectedWipeEpoch: Long): Boolean = synchronized(lockFor(storeFile)) {
        val s = readLocked()
        if (s.wipeEpoch != expectedWipeEpoch || task.id in s.tombstones) return@synchronized false
        s.tasks[task.id] = task.copy(updatedAtMs = clock())
        writeLocked(s)
        true
    }

    override fun listTasks(status: TaskStatus?): List<TaskRecord> = synchronized(lockFor(storeFile)) {
        readLocked().tasks.values
            .filter { status == null || it.status == status }
            .sortedByDescending { it.updatedAtMs }
    }

    override fun updateTaskStatus(taskId: String, status: TaskStatus, stepNote: String): Boolean = synchronized(lockFor(storeFile)) {
        val s = readLocked()
        val cur = s.tasks[taskId] ?: return@synchronized false
        s.tasks[taskId] = cur.copy(
            status = status,
            lastConfirmedStep = stepNote.ifBlank { cur.lastConfirmedStep },
            updatedAtMs = clock(),
        )
        writeLocked(s)
        true
    }

    override fun recordUsage(record: UsageRecord) {
        synchronized(lockFor(storeFile)) {
            val s = readLocked()
            s.usage.add(record)
            writeLocked(s)
        }
    }

    override fun listUsage(): List<UsageRecord> = synchronized(lockFor(storeFile)) {
        readLocked().usage.toList()
    }

    override fun migrateLegacyLongTermMemory(legacyFile: File): Int = synchronized(lockFor(storeFile)) {
        val s = readLocked()
        if (s.migratedLegacyLtm) return@synchronized 0
        s.migratedLegacyLtm = true
        if (!legacyFile.exists()) {
            writeLocked(s)
            return@synchronized 0
        }
        val legacyNotes = runCatching { LongTermMemory(legacyFile, clock).all() }.getOrDefault(emptyList())
        var count = 0
        for (n in legacyNotes) {
            if (!MemorySafetyGuard.isSafeToPersistAsMemory(n.text)) continue
            if (n.id in s.tombstones || s.facts.containsKey(n.id)) continue
            s.facts[n.id] = MemoryFact(
                id = n.id,
                kind = MemoryKind.PERSONAL,
                text = n.text,
                source = MemorySource.MIGRATED,
                status = MemoryStatus.ACTIVE,
                createdAtMs = n.createdAtMs,
                updatedAtMs = n.createdAtMs,
            )
            count++
        }
        writeLocked(s)
        count
    }

    override fun exportJson(): String = synchronized(lockFor(storeFile)) {
        val s = readLocked()
        JSONObject()
            .put("version", 2)
            .put("exportedAtMs", clock())
            .put("facts", JSONArray().apply {
                s.facts.values.filter { it.status == MemoryStatus.ACTIVE }.forEach { put(factToJson(it)) }
            })
            .put("conversations", JSONArray().apply {
                s.conversations.values.forEach { put(convToJson(it)) }
            })
            .toString(2)
    }

    override fun importJson(json: String): Int = synchronized(lockFor(storeFile)) {
        val o = JSONObject(json)
        val s = readLocked()
        var imported = 0
        o.optJSONArray("facts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val f = factFromJson(arr.getJSONObject(i))
                if (f.id in s.tombstones || !MemorySafetyGuard.isSafeToPersistAsMemory(f.text)) continue
                s.facts[f.id] = f
                imported++
            }
        }
        writeLocked(s)
        imported
    }

    // ---- JSON helpers ----
    private fun convToJson(c: Conversation) = JSONObject()
        .put("id", c.id).put("title", c.title).put("projectScope", c.projectScope)
        .put("pinned", c.pinned).put("archived", c.archived).put("summary", c.summary)
        .put("summaryInvalidatedAtMs", c.summaryInvalidatedAtMs)
        .put("lastProviderId", c.lastProviderId).put("createdAtMs", c.createdAtMs).put("updatedAtMs", c.updatedAtMs)

    private fun convFromJson(o: JSONObject) = Conversation(
        id = o.getString("id"), title = o.optString("title", "محادثة"),
        projectScope = o.optString("projectScope", "global"), pinned = o.optBoolean("pinned", false),
        archived = o.optBoolean("archived", false), isEphemeral = false,
        summary = o.optString("summary", ""), summaryInvalidatedAtMs = o.optLong("summaryInvalidatedAtMs", 0L),
        lastProviderId = o.optString("lastProviderId", "local_only"),
        createdAtMs = o.optLong("createdAtMs", 0L), updatedAtMs = o.optLong("updatedAtMs", 0L),
    )

    private fun msgToJson(m: ChatMessage) = JSONObject()
        .put("id", m.id).put("conversationId", m.conversationId).put("role", m.role.id)
        .put("content", m.content).put("providerId", m.providerId).put("modelId", m.modelId)
        .put("status", m.status.id).put("toolName", m.toolName ?: "").put("toolCallId", m.toolCallId ?: "")
        .put("usedMemoryIds", JSONArray(m.usedMemoryIds)).put("attachmentSummary", m.attachmentSummary ?: "")
        .put("createdAtMs", m.createdAtMs)

    private fun msgFromJson(o: JSONObject): ChatMessage {
        val memArr = o.optJSONArray("usedMemoryIds")
        val memIds = if (memArr == null) emptyList() else (0 until memArr.length()).map { memArr.getString(it) }
        return ChatMessage(
            id = o.getString("id"), conversationId = o.getString("conversationId"),
            role = MessageRole.fromId(o.optString("role")), content = o.optString("content", ""),
            providerId = o.optString("providerId", "local_only"), modelId = o.optString("modelId", ""),
            status = MessageStatus.fromId(o.optString("status")),
            toolName = o.optString("toolName").ifBlank { null },
            toolCallId = o.optString("toolCallId").ifBlank { null },
            usedMemoryIds = memIds,
            attachmentSummary = o.optString("attachmentSummary").ifBlank { null },
            createdAtMs = o.optLong("createdAtMs", 0L),
        )
    }

    private fun factToJson(f: MemoryFact) = JSONObject()
        .put("id", f.id).put("kind", f.kind.id).put("scope", f.scope).put("slotKey", f.slotKey)
        .put("text", f.text).put("language", f.language).put("source", f.source.id)
        .put("sourceMessageId", f.sourceMessageId ?: "").put("sourceConversationId", f.sourceConversationId ?: "")
        .put("status", f.status.id).put("supersedesId", f.supersedesId ?: "")
        .put("expiresAtMs", f.expiresAtMs ?: -1L).put("createdAtMs", f.createdAtMs).put("updatedAtMs", f.updatedAtMs)

    private fun factFromJson(o: JSONObject) = MemoryFact(
        id = o.getString("id"), kind = MemoryKind.fromId(o.optString("kind")),
        scope = o.optString("scope", "global"), slotKey = o.optString("slotKey", ""),
        text = o.optString("text", ""), language = o.optString("language", "ar"),
        source = MemorySource.fromId(o.optString("source")),
        sourceMessageId = o.optString("sourceMessageId").ifBlank { null },
        sourceConversationId = o.optString("sourceConversationId").ifBlank { null },
        status = MemoryStatus.fromId(o.optString("status")),
        supersedesId = o.optString("supersedesId").ifBlank { null },
        expiresAtMs = o.optLong("expiresAtMs", -1L).takeIf { it > 0L },
        createdAtMs = o.optLong("createdAtMs", 0L), updatedAtMs = o.optLong("updatedAtMs", 0L),
    )

    private fun taskToJson(t: TaskRecord) = JSONObject()
        .put("id", t.id).put("conversationId", t.conversationId ?: "").put("title", t.title)
        .put("goal", t.goal).put("status", t.status.id).put("lastConfirmedStep", t.lastConfirmedStep)
        .put("requiresUserAction", t.requiresUserAction).put("sideEffect", t.sideEffect)
        .put("createdAtMs", t.createdAtMs).put("updatedAtMs", t.updatedAtMs)

    private fun taskFromJson(o: JSONObject) = TaskRecord(
        id = o.getString("id"), conversationId = o.optString("conversationId").ifBlank { null },
        title = o.optString("title", ""), goal = o.optString("goal", ""),
        status = TaskStatus.fromId(o.optString("status")),
        lastConfirmedStep = o.optString("lastConfirmedStep", ""),
        requiresUserAction = o.optString("requiresUserAction", ""),
        sideEffect = o.optBoolean("sideEffect", false),
        createdAtMs = o.optLong("createdAtMs", 0L), updatedAtMs = o.optLong("updatedAtMs", 0L),
    )

    private fun usageToJson(u: UsageRecord) = JSONObject()
        .put("id", u.id).put("requestId", u.requestId).put("providerId", u.providerId)
        .put("modelId", u.modelId).put("promptTokens", u.promptTokens ?: -1)
        .put("completionTokens", u.completionTokens ?: -1).put("latencyMs", u.latencyMs)
        .put("toolCalls", u.toolCalls).put("failed", u.failed).put("recordedAtMs", u.recordedAtMs)

    private fun usageFromJson(o: JSONObject) = UsageRecord(
        id = o.getString("id"), requestId = o.optString("requestId", ""),
        providerId = o.optString("providerId", ""), modelId = o.optString("modelId", ""),
        promptTokens = o.optInt("promptTokens", -1).takeIf { it >= 0 },
        completionTokens = o.optInt("completionTokens", -1).takeIf { it >= 0 },
        latencyMs = o.optLong("latencyMs", 0L), toolCalls = o.optInt("toolCalls", 0),
        failed = o.optBoolean("failed", false), recordedAtMs = o.optLong("recordedAtMs", 0L),
    )
}
