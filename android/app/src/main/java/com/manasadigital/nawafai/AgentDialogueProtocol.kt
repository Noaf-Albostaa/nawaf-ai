package com.manasadigital.nawafai

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * noaf.ai — Agent-to-Agent Dialogue Protocol.
 * Structured JSON protocol for text-based dialogue between two users' AI assistants.
 * Zero phone calls, zero SIM, zero paid server. Speech is rendered locally on each device.
 *
 * Keeps GPLv3 license and PhoneDive / Omar Altamimi attribution intact (see NOTICE.md).
 */
object AgentDialogueProtocol {

    const val DEFAULT_MAX_ROUNDS = 8
    const val AI_DISCLOSURE_AR = "أنا مساعد ذكاء اصطناعي أتحدث نيابةً عن"
    const val AI_DISCLOSURE_EN = "I am an AI assistant speaking on behalf of"

    enum class Status {
        PENDING_APPROVAL,
        ACTIVE,
        AGREED,
        UNABLE,
        NEEDS_HUMAN,
        STOPPED,
        DECLINED;

        val isTerminal: Boolean
            get() = this == AGREED || this == UNABLE || this == NEEDS_HUMAN || this == STOPPED || this == DECLINED
    }

    /** Privacy sharing policy: every sensitive field is strictly OFF by default. */
    data class SharingPolicy(
        val shareFreeTimeSlots: Boolean = true,
        val shareBusyReasons: Boolean = false,
        val shareLocation: Boolean = false,
        val shareCalendarTitles: Boolean = false,
        val shareContacts: Boolean = false,
        val shareFinancialInfo: Boolean = false,
        val sharePersonalNotes: Boolean = false,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("shareFreeTimeSlots", shareFreeTimeSlots)
            .put("shareBusyReasons", shareBusyReasons)
            .put("shareLocation", shareLocation)
            .put("shareCalendarTitles", shareCalendarTitles)
            .put("shareContacts", shareContacts)
            .put("shareFinancialInfo", shareFinancialInfo)
            .put("sharePersonalNotes", sharePersonalNotes)

        fun promptRulesArabic(): String = buildString {
            append("قواعد الخصوصية الصارمة:\n")
            append("- مشاركة الأوقات الفاضية فقط: ${if (shareFreeTimeSlots) "مسموح" else "ممنوع"}\n")
            append("- كشف سبب الانشغال: ${if (shareBusyReasons) "مسموح" else "ممنوع تماماً"}\n")
            append("- كشف الموقع: ${if (shareLocation) "مسموح" else "ممنوع تماماً"}\n")
            append("- كشف عناوين التقويم: ${if (shareCalendarTitles) "مسموح" else "ممنوع تماماً"}\n")
            append("- كشف جهات الاتصال: ${if (shareContacts) "مسموح" else "ممنوع تماماً"}\n")
            append("- كشف المعلومات المالية: ${if (shareFinancialInfo) "مسموح" else "ممنوع تماماً"}\n")
            append("- كشف الملاحظات الشخصية: ${if (sharePersonalNotes) "مسموح" else "ممنوع تماماً"}")
        }

        companion object {
            fun fromJson(raw: String?): SharingPolicy {
                if (raw.isNullOrBlank()) return SharingPolicy()
                return runCatching {
                    val o = JSONObject(raw)
                    SharingPolicy(
                        shareFreeTimeSlots = o.optBoolean("shareFreeTimeSlots", true),
                        shareBusyReasons = o.optBoolean("shareBusyReasons", false),
                        shareLocation = o.optBoolean("shareLocation", false),
                        shareCalendarTitles = o.optBoolean("shareCalendarTitles", false),
                        shareContacts = o.optBoolean("shareContacts", false),
                        shareFinancialInfo = o.optBoolean("shareFinancialInfo", false),
                        sharePersonalNotes = o.optBoolean("sharePersonalNotes", false),
                    )
                }.getOrDefault(SharingPolicy())
            }
        }
    }

    data class Friend(
        val id: String,
        val displayName: String,
        val inviteCode: String,
        val language: String = "ar",
        val addedAtMs: Long = System.currentTimeMillis(),
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("id", id)
            .put("displayName", displayName)
            .put("inviteCode", inviteCode)
            .put("language", language)
            .put("addedAtMs", addedAtMs)

        companion object {
            fun fromJson(o: JSONObject): Friend = Friend(
                id = o.getString("id"),
                displayName = o.optString("displayName", "صديق"),
                inviteCode = o.optString("inviteCode"),
                language = o.optString("language", "ar"),
                addedAtMs = o.optLong("addedAtMs", 0L),
            )
        }
    }

    data class DialogueMessage(
        val id: String = UUID.randomUUID().toString(),
        val sessionId: String,
        val senderId: String,
        val senderLabel: String,
        val isMine: Boolean,
        val goal: String,
        val text: String,
        val language: String = "ar",
        val translatedText: String? = null,
        val round: Int,
        val status: Status,
        val proposedSlotIso: String? = null,
        val createdAtMs: Long = System.currentTimeMillis(),
    ) {
        fun displayText(preferredLang: String): String =
            if (language != preferredLang && !translatedText.isNullOrBlank()) translatedText else text

        fun toJson(): JSONObject = JSONObject()
            .put("id", id)
            .put("sessionId", sessionId)
            .put("senderId", senderId)
            .put("senderLabel", senderLabel)
            .put("isMine", isMine)
            .put("goal", goal)
            .put("text", text)
            .put("language", language)
            .put("translatedText", translatedText ?: JSONObject.NULL)
            .put("round", round)
            .put("status", status.name)
            .put("proposedSlotIso", proposedSlotIso ?: JSONObject.NULL)
            .put("createdAtMs", createdAtMs)

        companion object {
            fun fromJson(o: JSONObject): DialogueMessage = DialogueMessage(
                id = o.optString("id", UUID.randomUUID().toString()),
                sessionId = o.getString("sessionId"),
                senderId = o.optString("senderId"),
                senderLabel = o.optString("senderLabel"),
                isMine = o.optBoolean("isMine", true),
                goal = o.optString("goal"),
                text = o.optString("text"),
                language = o.optString("language", "ar"),
                translatedText = o.optStringOrNull("translatedText"),
                round = o.optInt("round", 1),
                status = runCatching { Status.valueOf(o.optString("status", "ACTIVE")) }.getOrDefault(Status.ACTIVE),
                proposedSlotIso = o.optStringOrNull("proposedSlotIso"),
                createdAtMs = o.optLong("createdAtMs", 0L),
            )
        }
    }

    data class DialogueSession(
        val id: String = UUID.randomUUID().toString(),
        val friendId: String,
        val friendName: String,
        val goal: String,
        val maxRounds: Int = DEFAULT_MAX_ROUNDS,
        val status: Status = Status.PENDING_APPROVAL,
        val messages: List<DialogueMessage> = emptyList(),
        val agreedSummary: String? = null,
        val openItems: String? = null,
        val agreedSlotEpochMs: Long? = null,
        val createdAtMs: Long = System.currentTimeMillis(),
        val updatedAtMs: Long = System.currentTimeMillis(),
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("id", id)
            .put("friendId", friendId)
            .put("friendName", friendName)
            .put("goal", goal)
            .put("maxRounds", maxRounds)
            .put("status", status.name)
            .put("messages", JSONArray().apply { messages.forEach { put(it.toJson()) } })
            .put("agreedSummary", agreedSummary ?: JSONObject.NULL)
            .put("openItems", openItems ?: JSONObject.NULL)
            .put("agreedSlotEpochMs", agreedSlotEpochMs ?: JSONObject.NULL)
            .put("createdAtMs", createdAtMs)
            .put("updatedAtMs", updatedAtMs)

        companion object {
            fun fromJson(o: JSONObject): DialogueSession {
                val arr = o.optJSONArray("messages") ?: JSONArray()
                val msgs = (0 until arr.length()).map { DialogueMessage.fromJson(arr.getJSONObject(it)) }
                return DialogueSession(
                    id = o.getString("id"),
                    friendId = o.optString("friendId"),
                    friendName = o.optString("friendName"),
                    goal = o.optString("goal"),
                    maxRounds = o.optInt("maxRounds", DEFAULT_MAX_ROUNDS),
                    status = runCatching { Status.valueOf(o.optString("status", "ACTIVE")) }.getOrDefault(Status.ACTIVE),
                    messages = msgs,
                    agreedSummary = o.optStringOrNull("agreedSummary"),
                    openItems = o.optStringOrNull("openItems"),
                    agreedSlotEpochMs = if (o.isNull("agreedSlotEpochMs")) null else o.optLong("agreedSlotEpochMs"),
                    createdAtMs = o.optLong("createdAtMs", 0L),
                    updatedAtMs = o.optLong("updatedAtMs", 0L),
                )
            }
        }
    }

    /** Ensures the very first message of any dialogue always discloses AI identity. */
    fun ensureAiDisclosure(text: String, ownerName: String, language: String = "ar"): String {
        val clean = text.trim()
        val hasDisclosure = clean.contains("ذكاء اصطناعي") || clean.contains("AI assistant", ignoreCase = true)
        if (hasDisclosure) return clean
        val who = ownerName.ifBlank { if (language == "ar") "المستخدم" else "the user" }
        val prefix = if (language == "ar") "$AI_DISCLOSURE_AR $who. " else "$AI_DISCLOSURE_EN $who. "
        return prefix + clean
    }

    /** Applies the round-limit guard and transitions status safely so dialogues never loop forever. */
    fun nextStatus(currentRound: Int, maxRounds: Int, requested: Status): Status {
        if (requested.isTerminal) return requested
        return if (currentRound >= maxRounds) Status.NEEDS_HUMAN else Status.ACTIVE
    }

    /** Generates a clean, shareable 8-character invite code. */
    fun generateInviteCode(): String =
        UUID.randomUUID().toString().replace("-", "").take(8).uppercase()

    /** Atomic JSON persistence store for past dialogues with per-item delete support. */
    class DialogueHistoryStore(private val file: File) {
        @Synchronized
        fun loadAll(): List<DialogueSession> {
            if (!file.exists()) return emptyList()
            return runCatching {
                val arr = JSONArray(file.readText(Charsets.UTF_8))
                (0 until arr.length()).map { DialogueSession.fromJson(arr.getJSONObject(it)) }
                    .sortedByDescending { it.updatedAtMs }
            }.getOrDefault(emptyList())
        }

        @Synchronized
        fun upsert(session: DialogueSession) {
            val all = loadAll().filterNot { it.id == session.id }.toMutableList()
            all.add(0, session)
            saveAll(all.take(200))
        }

        @Synchronized
        fun delete(sessionId: String): Boolean {
            val current = loadAll()
            val next = current.filterNot { it.id == sessionId }
            if (next.size == current.size) return false
            saveAll(next)
            return true
        }

        @Synchronized
        private fun saveAll(sessions: List<DialogueSession>) {
            val parent = file.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            val arr = JSONArray().apply { sessions.forEach { put(it.toJson()) } }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(arr.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    /** Atomic JSON persistence store for friends list. */
    class FriendStore(private val file: File) {
        @Synchronized
        fun loadAll(): List<Friend> {
            if (!file.exists()) return emptyList()
            return runCatching {
                val arr = JSONArray(file.readText(Charsets.UTF_8))
                (0 until arr.length()).map { Friend.fromJson(arr.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        }

        @Synchronized
        fun addOrUpdate(friend: Friend) {
            val next = loadAll().filterNot { it.id == friend.id || it.inviteCode == friend.inviteCode }.toMutableList()
            next.add(0, friend)
            saveAll(next)
        }

        @Synchronized
        fun remove(friendId: String) = saveAll(loadAll().filterNot { it.id == friendId })

        @Synchronized
        private fun saveAll(list: List<Friend>) {
            val parent = file.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            val arr = JSONArray().apply { list.forEach { put(it.toJson()) } }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(arr.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
