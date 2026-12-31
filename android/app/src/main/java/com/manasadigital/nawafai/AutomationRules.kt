package com.manasadigital.nawafai

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.UUID

/**
 * noaf.ai — Voice Automation Rules Engine (#4).
 * Zero heavy dependencies: pure Kotlin parser + matcher + atomic JSON store in filesDir/rules.json.
 * Safety rule: outbound messaging actions ALWAYS enforce requireConfirm = true.
 */
object AutomationRules {

    enum class TriggerType { DAILY_TIME, NOTIFICATION_KEYWORD }
    enum class ActionType { DRAFT_WHATSAPP, DRAFT_SMS, LOG_NOTE, SPEAK_ALERT, OPEN_APP }

    data class AutomationRule(
        val id: String,
        val rawArabic: String,
        val enabled: Boolean = true,
        val triggerType: TriggerType,
        val hour: Int? = null,
        val minute: Int? = null,
        val keyword: String? = null,
        val sourcePackage: String? = null,
        val actionType: ActionType,
        val recipient: String? = null,
        val payload: String? = null,
        val requireConfirm: Boolean = true,
        val lastTriggeredAt: Long = 0L,
    )

    const val MIN_COOLDOWN_MS = 60_000L

    private val dailyRegex = Regex(
        """كل\s*يوم\s*(?:الساعه\s*)?(\d{1,2})(?::(\d{2}))?\s*(الصبح|صباحا|المسا|مساء|بالليل)?\s*(?:ابعت|أبعت|ارسل|أرسل)\s*ل(?:ـ)?([^\s:]+)\s*:?\s*(.+)""",
    )
    private val notifLogRegex = Regex(
        """لما\s*(?:توصلني|يوصلني|تجيلي)\s*(?:رساله|إشعار|اشعار)\s*فيها\s*(?:كلمه\s*)?([^\s]+)\s*(سجلها|احفظها|نبهني|اقراها)""",
    )

    /** Parses natural Arabic voice automation commands into a safe AutomationRule. */
    fun parse(raw: String): AutomationRule? {
        val lat = LocalTools.arabicDigitsToLatin(raw).trim()
        val norm = LongTermMemory.normalizeArabic(lat)

        dailyRegex.find(norm)?.let { m ->
            var hour = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return null
            val minute = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
            val period = m.groupValues[3]
            if ((period == "المسا" || period == "مساء" || period == "بالليل") && hour in 1..11) hour += 12
            if ((period == "الصبح" || period == "صباحا") && hour == 12) hour = 0
            val recipient = m.groupValues[4].trim()
            val body = m.groupValues[5].trim()
            if (recipient.isEmpty() || body.isEmpty()) return null
            return AutomationRule(
                id = UUID.randomUUID().toString(),
                rawArabic = raw.trim(),
                triggerType = TriggerType.DAILY_TIME,
                hour = hour,
                minute = minute,
                actionType = ActionType.DRAFT_WHATSAPP,
                recipient = recipient,
                payload = body,
                requireConfirm = true, // outbound messaging NEVER auto-sends without confirmation
            )
        }

        notifLogRegex.find(norm)?.let { m ->
            val keyword = m.groupValues[1].trim()
            val verb = m.groupValues[2]
            if (keyword.isEmpty()) return null
            val action = if (verb == "نبهني" || verb == "اقراها") ActionType.SPEAK_ALERT else ActionType.LOG_NOTE
            return AutomationRule(
                id = UUID.randomUUID().toString(),
                rawArabic = raw.trim(),
                triggerType = TriggerType.NOTIFICATION_KEYWORD,
                keyword = keyword,
                actionType = action,
                requireConfirm = false, // safe local-only actions may run automatically
            )
        }

        return null
    }

    /** Returns true if a notification matches a rule while respecting cooldown and ignoring self-notifications. */
    fun matchesNotification(
        rule: AutomationRule,
        pkg: String,
        selfPkg: String,
        title: String,
        text: String,
        nowMs: Long,
    ): Boolean {
        if (!rule.enabled || rule.triggerType != TriggerType.NOTIFICATION_KEYWORD) return false
        if (pkg == selfPkg) return false
        if (rule.sourcePackage != null && rule.sourcePackage != pkg) return false
        if (nowMs - rule.lastTriggeredAt < MIN_COOLDOWN_MS) return false
        val kw = LongTermMemory.normalizeArabic(rule.keyword.orEmpty())
        if (kw.isEmpty()) return false
        val haystack = LongTermMemory.normalizeArabic("$title $text")
        return haystack.contains(kw)
    }

    /** Computes the next wall-clock epoch millis for a DAILY_TIME rule. */
    fun nextDailyTriggerMs(hour: Int, minute: Int, nowMs: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    class RuleStore(private val file: File) {
        @Synchronized
        fun loadAll(): List<AutomationRule> {
            if (!file.exists()) return emptyList()
            return runCatching {
                val arr = JSONArray(file.readText(Charsets.UTF_8))
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    AutomationRule(
                        id = o.getString("id"),
                        rawArabic = o.optString("rawArabic"),
                        enabled = o.optBoolean("enabled", true),
                        triggerType = TriggerType.valueOf(o.getString("triggerType")),
                        hour = if (o.isNull("hour")) null else o.optInt("hour"),
                        minute = if (o.isNull("minute")) null else o.optInt("minute"),
                        keyword = o.optStringOrNull("keyword"),
                        sourcePackage = o.optStringOrNull("sourcePackage"),
                        actionType = ActionType.valueOf(o.getString("actionType")),
                        recipient = o.optStringOrNull("recipient"),
                        payload = o.optStringOrNull("payload"),
                        requireConfirm = o.optBoolean("requireConfirm", true),
                        lastTriggeredAt = o.optLong("lastTriggeredAt", 0L),
                    )
                }
            }.getOrDefault(emptyList())
        }

        @Synchronized
        fun saveAll(rules: List<AutomationRule>) {
            val parent = file.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            val arr = JSONArray()
            for (r in rules) {
                arr.put(
                    JSONObject()
                        .put("id", r.id)
                        .put("rawArabic", r.rawArabic)
                        .put("enabled", r.enabled)
                        .put("triggerType", r.triggerType.name)
                        .put("hour", r.hour ?: JSONObject.NULL)
                        .put("minute", r.minute ?: JSONObject.NULL)
                        .put("keyword", r.keyword ?: JSONObject.NULL)
                        .put("sourcePackage", r.sourcePackage ?: JSONObject.NULL)
                        .put("actionType", r.actionType.name)
                        .put("recipient", r.recipient ?: JSONObject.NULL)
                        .put("payload", r.payload ?: JSONObject.NULL)
                        .put("requireConfirm", r.requireConfirm)
                        .put("lastTriggeredAt", r.lastTriggeredAt),
                )
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(arr.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
