package com.manasadigital.nawafai

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Explicit execution mode and single-source privacy lock for noaf.ai.
 *
 * - LOCAL_ONLY: Default for fresh installs. Zero external AI calls, zero screenshots,
 *   zero Live/WebSocket/WebRTC, zero automatic updates or ntfy traffic during session.
 * - CLOUD_TEXT_ONLY: Sends sanitized structured screen text only (zero screenshots).
 * - CLOUD_VISION: Explicit user opt-in for screenshots / Live video streaming.
 */
enum class ExecutionMode(val id: String, val labelAr: String) {
    LOCAL_ONLY("local_only", "محلي فقط (على جهازي)"),
    CLOUD_TEXT_ONLY("cloud_text_only", "نص الشاشة فقط (سحابي)"),
    CLOUD_VISION("cloud_vision", "رؤية كاملة / مباشر (سحابي)");

    val allowsNetworkAi: Boolean get() = this != LOCAL_ONLY
    val allowsScreenshots: Boolean get() = this == CLOUD_VISION
    val allowsLiveMedia: Boolean get() = this == CLOUD_VISION

    companion object {
        fun fromId(id: String?): ExecutionMode =
            entries.firstOrNull { it.id == id } ?: LOCAL_ONLY
    }
}

/** Exception thrown whenever a restricted operation is attempted under the active LocalPolicy. */
class PolicyViolationException(val kind: String, message: String) : SecurityException(message)

/** Real, privacy-safe counters for the "تشخيص محلي" (Local Diagnostics) screen and acceptance tests. */
object LocalDiagnostics {
    val modelCalls = AtomicInteger(0)
    val ruleFallbacks = AtomicInteger(0)
    val screenshotsCaptured = AtomicInteger(0)
    val externalRequests = AtomicInteger(0)
    val blockedNetworkAttempts = AtomicInteger(0)
    val blockedScreenshotAttempts = AtomicInteger(0)
    val blockedMicAttempts = AtomicInteger(0)
    val lastInferenceMs = AtomicLong(0L)

    private val latencies = ArrayList<Long>()

    @Synchronized
    fun recordInferenceMs(ms: Long) {
        val safe = ms.coerceAtLeast(0L)
        lastInferenceMs.set(safe)
        latencies += safe
        if (latencies.size > 200) latencies.removeAt(0)
    }

    @Synchronized
    fun p95InferenceMs(): Long {
        if (latencies.isEmpty()) return 0L
        val sorted = latencies.sorted()
        val idx = ((sorted.size - 1) * 0.95).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }

    @Synchronized
    fun reset() {
        modelCalls.set(0)
        ruleFallbacks.set(0)
        screenshotsCaptured.set(0)
        externalRequests.set(0)
        blockedNetworkAttempts.set(0)
        blockedScreenshotAttempts.set(0)
        blockedMicAttempts.set(0)
        lastInferenceMs.set(0L)
        latencies.clear()
    }
}

/**
 * Single policy gate checked before any network AI request, screenshot capture,
 * Live session start, or mic activation on text-only requests.
 */
object LocalPolicyGuard {
    @Volatile
    var activeMode: ExecutionMode = ExecutionMode.LOCAL_ONLY

    @Volatile
    var activeSessionEpoch: Long = 0L

    /** Increments session epoch to invalidate any stale async response after mode switch or stop. */
    fun rotateEpoch(): Long = synchronized(this) {
        activeSessionEpoch += 1L
        activeSessionEpoch
    }

    fun isEpochCurrent(epoch: Long): Boolean = epoch == activeSessionEpoch

    fun requireNetworkAiAllowed(contextLabel: String, mode: ExecutionMode = activeMode) {
        if (!mode.allowsNetworkAi) {
            LocalDiagnostics.blockedNetworkAttempts.incrementAndGet()
            throw PolicyViolationException("network", "Blocked external AI call in LOCAL_ONLY mode: $contextLabel")
        }
        LocalDiagnostics.externalRequests.incrementAndGet()
    }

    fun requireScreenshotAllowed(contextLabel: String, mode: ExecutionMode = activeMode) {
        if (!mode.allowsScreenshots) {
            LocalDiagnostics.blockedScreenshotAttempts.incrementAndGet()
            throw PolicyViolationException("screenshot", "Blocked screenshot/capture in ${mode.id} mode: $contextLabel")
        }
        LocalDiagnostics.screenshotsCaptured.incrementAndGet()
    }

    fun requireMicAllowed(isTextRequest: Boolean, userPressedTalk: Boolean) {
        if (isTextRequest && !userPressedTalk) {
            LocalDiagnostics.blockedMicAttempts.incrementAndGet()
            throw PolicyViolationException("mic", "Blocked automatic microphone start for text/share request")
        }
    }

    fun sanitizeLog(message: String): String {
        var out = message
        // Redact likely API keys / bearer tokens / 4-8 digit OTP-like standalone codes
        out = out.replace(Regex("""AIza[0-9A-Za-z\-_]{12,}"""), "[KEY_REDACTED]")
        out = out.replace(Regex("""sk-[0-9A-Za-z\-_]{10,}"""), "[KEY_REDACTED]")
        out = out.replace(Regex("""(?i)bearer\s+[0-9A-Za-z.\-_]{10,}"""), "Bearer [REDACTED]")
        out = out.replace(Regex("""(?<!\d)\d{4,8}(?!\d)"""), "[NUM]")
        return out
    }
}
