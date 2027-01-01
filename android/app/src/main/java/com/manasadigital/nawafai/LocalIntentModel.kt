package com.manasadigital.nawafai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Real on-device Arabic + English intent classifier (TF-IDF word/char-ngram + Softmax Logistic Regression).
 * Runs 100% locally with zero network calls and zero extra native dependencies.
 * Weights are trained reproducibly by `tools/train_local_intent_model.mjs`.
 */
class LocalIntentModel private constructor(
    val version: String,
    val languages: List<String>,
    val license: String,
    val minConfidence: Double,
    val minMargin: Double,
    val heldOutAccuracy: Double,
    private val labels: List<String>,
    private val vocabIndex: Map<String, Int>,
    private val idf: DoubleArray,
    private val bias: DoubleArray,
    private val weights: Array<Array<Pair<Int, Double>>>,
) {
    data class Prediction(
        val skillId: String,
        val confidence: Double,
        val margin: Double,
        val alternatives: List<Pair<String, Double>>,
        val accepted: Boolean,
        val isOutOfScope: Boolean,
        val inferenceMs: Long,
        val source: String = "local_model",
    )

    fun predict(rawText: String): Prediction {
        val startNs = System.nanoTime()
        val feats = extractFeatures(rawText)
        val normPairs = ArrayList<Pair<Int, Double>>(feats.size)
        var normSq = 0.0
        for ((k, tf) in feats) {
            val idx = vocabIndex[k] ?: continue
            val v = tf * idf[idx]
            normPairs += idx to v
            normSq += v * v
        }
        val norm = sqrt(normSq).takeIf { it > 0.0 } ?: 1.0

        val k = labels.size
        val logits = DoubleArray(k)
        var maxLogit = Double.NEGATIVE_INFINITY
        for (c in 0 until k) {
            var s = bias[c]
            val wc = weights[c]
            if (normPairs.isNotEmpty() && wc.isNotEmpty()) {
                // Convert active features to a tiny lookup map for O(|feats|) sparse dot product
                val featMap = HashMap<Int, Double>(normPairs.size * 2)
                for ((i, v) in normPairs) featMap[i] = v / norm
                for ((wi, wv) in wc) {
                    val fv = featMap[wi] ?: continue
                    s += wv * fv
                }
            }
            logits[c] = s
            if (s > maxLogit) maxLogit = s
        }

        val probs = DoubleArray(k)
        var sum = 0.0
        for (c in 0 until k) {
            val e = exp(logits[c] - maxLogit)
            probs[c] = e
            sum += e
        }
        val ranked = (0 until k)
            .map { labels[it] to (probs[it] / sum) }
            .sortedByDescending { it.second }

        val top1 = ranked.firstOrNull() ?: ("out_of_scope" to 0.0)
        val top2 = ranked.getOrNull(1) ?: ("out_of_scope" to 0.0)
        val margin = (top1.second - top2.second).coerceAtLeast(0.0)
        val isOos = top1.first == "out_of_scope"
        val allowed = top1.first in ALLOWED_SKILLS
        val accepted = allowed && !isOos && top1.second >= minConfidence && margin >= minMargin

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        LocalDiagnostics.modelCalls.incrementAndGet()
        LocalDiagnostics.recordInferenceMs(elapsedMs)

        return Prediction(
            skillId = top1.first,
            confidence = top1.second,
            margin = margin,
            alternatives = ranked.take(3),
            accepted = accepted,
            isOutOfScope = isOos,
            inferenceMs = elapsedMs,
        )
    }

    companion object {
        const val ASSET_NAME = "local_intent_model.json"

        val ALLOWED_SKILLS = setOf(
            "set_timer", "set_alarm", "open_app", "open_settings",
            "search_maps", "search_youtube", "dial_number", "calendar_draft",
            "share_text", "whatsapp_draft", "flashlight", "volume", "scam_check",
        )

        fun normalizeArabic(raw: String): String {
            var s = LocalTools.arabicDigitsToLatin(raw).lowercase()
            s = s.replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
            s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
                .replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
            s = s.replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            return s.replace(Regex("\\s+"), " ").trim()
        }

        fun extractFeatures(raw: String): Map<String, Double> {
            val n = normalizeArabic(raw)
            val feats = HashMap<String, Double>()
            if (n.isEmpty()) return feats
            val words = n.split(' ').filter { it.isNotEmpty() }
            for (w in words) {
                val wk = "w:$w"
                feats[wk] = (feats[wk] ?: 0.0) + 1.0
                val pw = "<$w>"
                if (pw.length >= 3) {
                    for (len in 3..4) {
                        if (pw.length < len) continue
                        for (i in 0..(pw.length - len)) {
                            val ck = "c:${pw.substring(i, i + len)}"
                            feats[ck] = (feats[ck] ?: 0.0) + 0.5
                        }
                    }
                }
            }
            for (i in 0 until words.size - 1) {
                val bk = "b:${words[i]}_${words[i + 1]}"
                feats[bk] = (feats[bk] ?: 0.0) + 1.0
            }
            return feats
        }

        fun fromJson(json: String): LocalIntentModel {
            val obj = JSONObject(json)
            val version = obj.getString("version")
            val license = obj.optString("license", "")
            val minConfidence = obj.optDouble("minConfidence", 0.22)
            val minMargin = obj.optDouble("minMargin", 0.05)
            val eval = obj.optJSONObject("evaluation")
            val accuracy = eval?.optDouble("heldOutAccuracy", 0.0) ?: 0.0

            val langsArr = obj.optJSONArray("languages") ?: JSONArray()
            val languages = (0 until langsArr.length()).map { langsArr.getString(it) }

            val labelsArr = obj.getJSONArray("labels")
            val labels = (0 until labelsArr.length()).map { labelsArr.getString(it) }

            val vocabArr = obj.getJSONArray("vocab")
            val vocabIndex = HashMap<String, Int>(vocabArr.length() * 2)
            for (i in 0 until vocabArr.length()) vocabIndex[vocabArr.getString(i)] = i

            val idfArr = obj.getJSONArray("idf")
            val idf = DoubleArray(idfArr.length()) { idfArr.getDouble(it) }

            val biasArr = obj.getJSONArray("bias")
            val bias = DoubleArray(biasArr.length()) { biasArr.getDouble(it) }

            val weightsArr = obj.getJSONArray("weights")
            val weights = Array(weightsArr.length()) { c ->
                val row = weightsArr.getJSONArray(c)
                Array(row.length()) { j ->
                    val pair = row.getJSONArray(j)
                    pair.getInt(0) to pair.getDouble(1)
                }
            }
            require(labels.isNotEmpty() && weights.size == labels.size && bias.size == labels.size) {
                "Corrupted local intent model dimensions"
            }
            return LocalIntentModel(
                version = version,
                languages = languages,
                license = license,
                minConfidence = minConfidence,
                minMargin = minMargin,
                heldOutAccuracy = accuracy,
                labels = labels,
                vocabIndex = vocabIndex,
                idf = idf,
                bias = bias,
                weights = weights,
            )
        }

        fun loadFromAssets(ctx: Context): LocalIntentModel? = runCatching {
            ctx.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { fromJson(it.readText()) }
        }.getOrNull()
    }
}
