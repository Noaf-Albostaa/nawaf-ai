package com.manasadigital.nawafai

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * noaf.ai — Long-Term Local Memory (#3).
 * Stores up to 2,000 notes for 365 days in filesDir/long_term_memory.json using atomic temp-file writes.
 */
class LongTermMemory(
    private val storeFile: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    data class MemoryNote(
        val id: String,
        val text: String,
        val tags: List<String>,
        val source: String,
        val createdAtMs: Long,
    )

    companion object {
        const val YEAR_AGE_MS = 365L * 86_400_000L
        const val MAX_NOTES = 2000
        const val MAX_TEXT_CHARS = 2000
        const val MAX_PROMPT_CHARS = 1200

        fun storeFile(filesDir: File): File = File(filesDir, "long_term_memory.json")

        fun normalizeArabic(s: String): String = buildString(s.length) {
            for (c in s.lowercase()) {
                when (c) {
                    in '\u064B'..'\u065F', '\u0670', '\u0640' -> Unit // strip tashkeel & tatweel
                    'أ', 'إ', 'آ' -> append('ا')
                    'ة' -> append('ه')
                    'ى' -> append('ي')
                    else -> append(c)
                }
            }
        }.replace(Regex("""\s+"""), " ").trim()
    }

    private val notes = ArrayList<MemoryNote>()
    private var loaded = false

    @Synchronized
    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        if (!storeFile.exists()) return
        runCatching {
            val arr = JSONArray(storeFile.readText(Charsets.UTF_8))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val tagsArr = o.optJSONArray("tags")
                val tags = if (tagsArr == null) emptyList() else (0 until tagsArr.length()).map { tagsArr.getString(it) }
                notes += MemoryNote(
                    id = o.getString("id"),
                    text = o.getString("text"),
                    tags = tags,
                    source = o.optString("source", "manual"),
                    createdAtMs = o.optLong("createdAtMs", 0L),
                )
            }
        }
        pruneAndTrimLocked()
    }

    @Synchronized
    private fun pruneAndTrimLocked() {
        val cutoff = clock() - YEAR_AGE_MS
        notes.removeAll { it.createdAtMs < cutoff }
        if (notes.size > MAX_NOTES) {
            notes.sortByDescending { it.createdAtMs }
            while (notes.size > MAX_NOTES) notes.removeAt(notes.lastIndex)
        }
    }

    @Synchronized
    private fun persistLocked() {
        val parent = storeFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val arr = JSONArray()
        for (n in notes) {
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("text", n.text)
                    .put("tags", JSONArray(n.tags))
                    .put("source", n.source)
                    .put("createdAtMs", n.createdAtMs),
            )
        }
        val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(storeFile)) {
            storeFile.writeText(arr.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    @Synchronized
    fun save(rawText: String, source: String = "manual", tags: List<String> = emptyList()): MemoryNote {
        ensureLoaded()
        val text = rawText.trim().take(MAX_TEXT_CHARS)
        val normNew = normalizeArabic(text)
        val existingIdx = notes.indexOfFirst { normalizeArabic(it.text) == normNew }
        val now = clock()
        val note = MemoryNote(
            id = if (existingIdx >= 0) notes[existingIdx].id else UUID.randomUUID().toString(),
            text = text,
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            source = source,
            createdAtMs = now,
        )
        if (existingIdx >= 0) notes[existingIdx] = note else notes.add(0, note)
        pruneAndTrimLocked()
        persistLocked()
        return note
    }

    @Synchronized
    fun all(): List<MemoryNote> {
        ensureLoaded()
        pruneAndTrimLocked()
        return notes.sortedByDescending { it.createdAtMs }
    }

    @Synchronized
    fun search(query: String, limit: Int = 10): List<MemoryNote> {
        ensureLoaded()
        pruneAndTrimLocked()
        val qNorm = normalizeArabic(query)
        if (qNorm.isBlank()) return all().take(limit)
        val tokens = qNorm.split(' ').filter { it.length >= 2 }
        return notes.mapNotNull { note ->
            val tNorm = normalizeArabic(note.text)
            val tagsNorm = note.tags.map { normalizeArabic(it) }
            var score = 0
            if (tNorm.contains(qNorm)) score += 10
            for (tok in tokens) {
                if (tNorm.contains(tok)) score += 3
                if (tagsNorm.any { it.contains(tok) }) score += 5
            }
            if (score > 0) (score to note) else null
        }
            .sortedWith(compareByDescending<Pair<Int, MemoryNote>> { it.first }.thenByDescending { it.second.createdAtMs })
            .take(limit)
            .map { it.second }
    }

    @Synchronized
    fun delete(id: String): Boolean {
        ensureLoaded()
        val removed = notes.removeAll { it.id == id }
        if (removed) persistLocked()
        return removed
    }

    @Synchronized
    fun clear() {
        loaded = true
        notes.clear()
        val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
        if (tmp.exists()) tmp.delete()
        if (storeFile.exists()) storeFile.delete()
    }

    @Synchronized
    fun promptBlock(query: String): String {
        val matches = search(query, limit = 5)
        if (matches.isEmpty()) return ""
        val sb = StringBuilder("ذكريات المستخدم المحفوظة:\n")
        for (m in matches) {
            val line = "- ${m.text.replace('\n', ' ').take(220)}\n"
            if (sb.length + line.length > MAX_PROMPT_CHARS) break
            sb.append(line)
        }
        return sb.toString().trimEnd()
    }
}
