package com.manasadigital.nawafai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Reusable, parameterized Skill Engine with explicit state machine and safe public library validation.
 * Zero arbitrary code/shell execution inside skills.
 */
object SkillEngine {

    enum class State {
        IDLE, UNDERSTANDING, CLARIFYING, PREVIEW, AWAITING_CONFIRM,
        EXECUTING, VERIFYING, COMPLETED, FAILED, CANCELLED
    }

    data class SkillParam(
        val name: String,
        val type: String,
        val required: Boolean = true,
    )

    data class SkillDefinition(
        val id: String,
        val version: Int,
        val nameAr: String,
        val nameEn: String,
        val sensitivity: String,
        val timeoutMs: Long,
        val requiresInternet: Boolean,
        val requiresAccessibility: Boolean,
        val expectedOutcomeAr: String,
        val params: List<SkillParam> = emptyList(),
        val templateSteps: List<String> = emptyList(),
    )

    /**
     * Binds runtime arguments into a skill template WITHOUT ever persisting the user's values
     * (e.g. learn search for "أحمد" once -> reuse with "سارة").
     */
    fun bindTemplate(template: String, values: Map<String, String>): String {
        var out = template
        for ((k, v) in values) {
            out = out.replace("{{$k}}", v)
        }
        return out
    }

    /** Creates a reusable template by replacing sensitive/person example values with named placeholders. */
    fun parameterize(stepText: String, exampleValues: Map<String, String>): String {
        var out = stepText
        for ((paramName, rawValue) in exampleValues) {
            if (rawValue.isNotBlank()) out = out.replace(rawValue, "{{$paramName}}")
        }
        return out
    }

    fun loadPublicLibrary(ctx: Context): List<SkillDefinition> = runCatching {
        val raw = ctx.assets.open("public_skills.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        parseLibrary(raw)
    }.getOrDefault(emptyList())

    fun parseLibrary(json: String): List<SkillDefinition> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("skills") ?: return emptyList()
        val seen = HashSet<String>()
        val list = ArrayList<SkillDefinition>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optString("id")
            if (id.isBlank() || !seen.add(id)) continue
            if (o.has("shell") || o.has("script") || o.has("exec") || o.has("eval")) continue
            val paramsArr = o.optJSONArray("params") ?: JSONArray()
            val params = (0 until paramsArr.length()).map { j ->
                val p = paramsArr.getJSONObject(j)
                SkillParam(p.getString("name"), p.optString("type", "string"), p.optBoolean("required", true))
            }
            list += SkillDefinition(
                id = id,
                version = o.optInt("version", 1),
                nameAr = o.optString("nameAr", id),
                nameEn = o.optString("nameEn", id),
                sensitivity = o.optString("sensitivity", "low"),
                timeoutMs = o.optLong("timeoutMs", 5000L).coerceIn(1000L, 60_000L),
                requiresInternet = o.optBoolean("requiresInternet", false),
                requiresAccessibility = o.optBoolean("requiresAccessibility", false),
                expectedOutcomeAr = o.optString("expectedOutcomeAr", ""),
                params = params,
            )
        }
        return list
    }

    /** Atomic local store for user-taught parameterized skills (separate from history/logs). */
    class UserSkillStore(private val file: File) {
        companion object {
            private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()
            private fun lockFor(file: File): Any = locks.computeIfAbsent(file.canonicalPath) { Any() }
        }

        fun loadAll(): List<SkillDefinition> = synchronized(lockFor(file)) {
            if (!file.exists()) return emptyList()
            runCatching { parseLibrary(file.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
        }

        fun save(skill: SkillDefinition): Boolean = synchronized(lockFor(file)) {
            val current = loadAll().filterNot { it.id == skill.id } + skill
            writeAllLocked(current)
        }

        fun delete(id: String): Boolean = synchronized(lockFor(file)) {
            val current = loadAll()
            val next = current.filterNot { it.id == id }
            if (next.size == current.size) return false
            writeAllLocked(next)
        }

        private fun writeAllLocked(skills: List<SkillDefinition>): Boolean = runCatching {
            file.parentFile?.mkdirs()
            val arr = JSONArray()
            for (s in skills) {
                arr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("version", s.version)
                        .put("nameAr", s.nameAr)
                        .put("nameEn", s.nameEn)
                        .put("sensitivity", s.sensitivity)
                        .put("timeoutMs", s.timeoutMs)
                        .put("requiresInternet", s.requiresInternet)
                        .put("requiresAccessibility", s.requiresAccessibility)
                        .put("expectedOutcomeAr", s.expectedOutcomeAr)
                        .put("steps", JSONArray(s.templateSteps))
                )
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(JSONObject().put("version", 1).put("skills", arr).toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }
}
