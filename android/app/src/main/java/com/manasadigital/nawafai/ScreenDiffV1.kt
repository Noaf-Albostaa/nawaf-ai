package com.manasadigital.nawafai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Versioned (v1) compact screen representation & verifiable delta protocol.
 * Zero screenshots. Sanitizes passwords, OTP codes, and payment fields before building snapshots.
 */
object ScreenDiffV1 {

    data class CompactNode(
        val id: String,
        val role: String,
        val label: String,
        val viewId: String = "",
        val clickable: Boolean = false,
        val editable: Boolean = false,
    ) {
        fun toJsonArray(): JSONArray = JSONArray().apply {
            put(id)
            put(role)
            put(label)
            if (viewId.isNotEmpty() || clickable || editable) {
                put(viewId)
                put(clickable)
                put(editable)
            }
        }

        companion object {
            fun fromJsonArray(arr: JSONArray): CompactNode = CompactNode(
                id = arr.getString(0),
                role = arr.getString(1),
                label = arr.optString(2, ""),
                viewId = arr.optString(3, ""),
                clickable = arr.optBoolean(4, false),
                editable = arr.optBoolean(5, false),
            )
        }
    }

    data class Snapshot(
        val session: String,
        val window: String,
        val rev: Int,
        val app: String,
        val keyboardOpen: Boolean = false,
        val nodes: List<CompactNode>,
    ) {
        fun toCompactJson(): String {
            val arr = JSONArray()
            nodes.forEach { arr.put(it.toJsonArray()) }
            return JSONObject()
                .put("v", 1)
                .put("session", session)
                .put("window", window)
                .put("rev", rev)
                .put("app", app)
                .put("kb", keyboardOpen)
                .put("nodes", arr)
                .toString()
        }
    }

    data class Diff(
        val session: String,
        val window: String,
        val base: Int,
        val rev: Int,
        val remove: List<String>,
        val upsert: List<CompactNode>,
    ) {
        fun toCompactJson(): String {
            val rem = JSONArray().apply { remove.forEach { put(it) } }
            val ups = JSONArray().apply { upsert.forEach { put(it.toJsonArray()) } }
            return JSONObject()
                .put("v", 1)
                .put("session", session)
                .put("window", window)
                .put("base", base)
                .put("rev", rev)
                .put("remove", rem)
                .put("upsert", ups)
                .toString()
        }
    }

    data class ByteMeasurement(
        val fullBytes: Int,
        val diffBytes: Int,
        val savedBytes: Int,
        val useDiff: Boolean,
    )

    sealed class TargetMatch {
        data class Unique(val node: CompactNode) : TargetMatch()
        data class Ambiguous(val candidates: List<CompactNode>) : TargetMatch()
        object NotFound : TargetMatch()
    }

    private val sensitiveFieldRegex = Regex(
        """(password|passwd|pin|otp|cvv|card\s*number|verification|رمز\s*التحقق|كلمه\s*المرور|الباسورد|رقم\s*البطاقه)""",
        RegexOption.IGNORE_CASE,
    )

    /** Strips secrets from labels before serialization, diffing, or sending to any planner. */
    fun sanitizeLabel(raw: String, isPasswordField: Boolean = false, role: String = ""): String {
        if (isPasswordField) return "[REDACTED_FIELD]"
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (sensitiveFieldRegex.containsMatchIn(trimmed) || sensitiveFieldRegex.containsMatchIn(role)) {
            return "[REDACTED_SENSITIVE]"
        }
        return trimmed
            .replace(Regex("""(?<!\d)\d{4,19}(?!\d)"""), "[NUM]")
            .take(120)
    }

    /** Computes a verifiable delta between two snapshots of the same session/window, or null if full snapshot is required. */
    fun computeDiff(prev: Snapshot, curr: Snapshot): Diff? {
        if (prev.session != curr.session || prev.window != curr.window || prev.app != curr.app) return null
        val prevById = prev.nodes.associateBy { it.id }
        val currById = curr.nodes.associateBy { it.id }
        val remove = prevById.keys.filter { it !in currById }
        val upsert = curr.nodes.filter { node -> prevById[node.id] != node }
        return Diff(
            session = curr.session,
            window = curr.window,
            base = prev.rev,
            rev = curr.rev,
            remove = remove,
            upsert = upsert,
        )
    }

    /**
     * Applies a diff onto [prev]. Returns null if base rev / window / session do not match
     * (caller must request a fresh full snapshot).
     */
    fun applyDiff(prev: Snapshot, diff: Diff): Snapshot? {
        if (prev.session != diff.session || prev.window != diff.window || prev.rev != diff.base) return null
        val map = LinkedHashMap<String, CompactNode>()
        prev.nodes.forEach { map[it.id] = it }
        diff.remove.forEach { map.remove(it) }
        diff.upsert.forEach { map[it.id] = it }
        return prev.copy(rev = diff.rev, nodes = map.values.toList())
    }

    fun measure(full: Snapshot, diff: Diff?): ByteMeasurement {
        val fullBytes = full.toCompactJson().toByteArray(Charsets.UTF_8).size
        if (diff == null) return ByteMeasurement(fullBytes, fullBytes, 0, useDiff = false)
        val diffBytes = diff.toCompactJson().toByteArray(Charsets.UTF_8).size
        return ByteMeasurement(fullBytes, diffBytes, (fullBytes - diffBytes).coerceAtLeast(0), useDiff = diffBytes < fullBytes)
    }

    /**
     * Practical, safe target resolution:
     * 1. Exact resource viewId
     * 2. Exact normalized label (if duplicated, returns Ambiguous instead of guessing!)
     */
    fun resolveTarget(snapshot: Snapshot, labelQuery: String, viewIdQuery: String = ""): TargetMatch {
        if (viewIdQuery.isNotBlank()) {
            val byId = snapshot.nodes.filter { it.viewId == viewIdQuery }
            if (byId.size == 1) return TargetMatch.Unique(byId.first())
            if (byId.size > 1) return TargetMatch.Ambiguous(byId)
        }
        val qNorm = LocalIntentModel.normalizeArabic(labelQuery)
        if (qNorm.isEmpty()) return TargetMatch.NotFound
        val exact = snapshot.nodes.filter { LocalIntentModel.normalizeArabic(it.label) == qNorm }
        return when {
            exact.size == 1 -> TargetMatch.Unique(exact.first())
            exact.size > 1 -> TargetMatch.Ambiguous(exact)
            else -> TargetMatch.NotFound
        }
    }
}
