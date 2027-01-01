package com.manasadigital.nawafai.core

import java.util.UUID

enum class MemoryKind(val id: String, val labelAr: String) {
    PERSONAL("personal", "عني"),
    PROJECT("project", "مشاريعي"),
    TASK("task", "مهامي"),
    PREFERENCE("preference", "تفضيلاتي");

    companion object {
        fun fromId(id: String?): MemoryKind = entries.firstOrNull { it.id == id } ?: PERSONAL
    }
}

enum class MemorySource(val id: String, val labelAr: String) {
    USER_STATED("user_stated", "صرّحت بها"),
    USER_CONFIRMED("user_confirmed", "وافقت على حفظها"),
    MIGRATED("migrated", "منقولة من الإصدار السابق");

    companion object {
        fun fromId(id: String?): MemorySource = entries.firstOrNull { it.id == id } ?: USER_STATED
    }
}

enum class MemoryStatus(val id: String) {
    ACTIVE("active"),
    SUPERSEDED("superseded"),
    DELETED("deleted");

    companion object {
        fun fromId(id: String?): MemoryStatus = entries.firstOrNull { it.id == id } ?: ACTIVE
    }
}

data class MemoryFact(
    val id: String = UUID.randomUUID().toString(),
    val kind: MemoryKind,
    val scope: String = "global", // "global" | project id | conversation id
    val slotKey: String = "",     // e.g. "user.name", "user.reply_style" for deterministic correction
    val text: String,
    val language: String = "ar",
    val source: MemorySource = MemorySource.USER_STATED,
    val sourceMessageId: String? = null,
    val sourceConversationId: String? = null,
    val status: MemoryStatus = MemoryStatus.ACTIVE,
    val supersedesId: String? = null,
    val expiresAtMs: Long? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = createdAtMs,
)

enum class MessageRole(val id: String) {
    USER("user"),
    ASSISTANT("assistant"),
    TOOL("tool");

    companion object {
        fun fromId(id: String?): MessageRole = entries.firstOrNull { it.id == id } ?: USER
    }
}

enum class MessageStatus(val id: String) {
    SENDING("sending"),
    STREAMING("streaming"),
    COMPLETED("completed"),
    STOPPED("stopped"),
    FAILED("failed");

    companion object {
        fun fromId(id: String?): MessageStatus = entries.firstOrNull { it.id == id } ?: COMPLETED
    }
}

data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "محادثة جديدة",
    val projectScope: String = "global",
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val isEphemeral: Boolean = false,
    val summary: String = "",
    val summaryInvalidatedAtMs: Long = 0L,
    val lastProviderId: String = "local_only",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = createdAtMs,
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val role: MessageRole,
    val content: String,
    val providerId: String = "local_only",
    val modelId: String = "",
    val status: MessageStatus = MessageStatus.COMPLETED,
    val toolName: String? = null,
    val toolCallId: String? = null,
    val usedMemoryIds: List<String> = emptyList(),
    val attachmentSummary: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

enum class TaskStatus(val id: String, val labelAr: String) {
    AWAITING_APPROVAL("awaiting_approval", "بانتظار موافقتك"),
    RUNNING("running", "قيد التنفيذ"),
    PAUSED("paused", "متوقفة مؤقتاً"),
    COMPLETED("completed", "مكتملة"),
    FAILED("failed", "تعذّرت"),
    CANCELLED("cancelled", "أُلغيت");

    companion object {
        fun fromId(id: String?): TaskStatus = entries.firstOrNull { it.id == id } ?: AWAITING_APPROVAL
    }
}

data class TaskRecord(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String? = null,
    val title: String,
    val goal: String,
    val status: TaskStatus = TaskStatus.AWAITING_APPROVAL,
    val lastConfirmedStep: String = "",
    val requiresUserAction: String = "",
    val sideEffect: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = createdAtMs,
)

data class UsageRecord(
    val id: String = UUID.randomUUID().toString(),
    val requestId: String,
    val providerId: String,
    val modelId: String,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val latencyMs: Long = 0L,
    val toolCalls: Int = 0,
    val failed: Boolean = false,
    val recordedAtMs: Long = System.currentTimeMillis(),
)

data class ProviderCapabilities(
    val id: String,
    val title: String,
    val supportsText: Boolean,
    val supportsStreaming: Boolean,
    val supportsTools: Boolean,
    val supportsImages: Boolean,
    val supportsVideo: Boolean,
    val supportsAudioInput: Boolean,
    val requiresNetwork: Boolean,
    val supportsTextOnlyScreen: Boolean,
    val noteAr: String,
)
