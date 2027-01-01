package com.manasadigital.nawafai.core

import java.io.File
import java.security.MessageDigest

/**
 * On-demand local model registry & integrity verifier (NO bloated weights inside the base APK!).
 *
 * Tracks optional Apache-2.0 models fetched only after explicit user approval:
 * - Gemma 4 E2B (LiteRT-LM) — optional local LLM from Hugging Face (`litert-community`)
 * - PaddleOCR PP-OCRv5 mobile (FP16) — local on-device screen text reading
 * - Google Research Speech Embedding (FP16) — commercial-safe Apache-2.0 wake-word replacement
 *   for the non-commercial CC-BY-NC-SA 4.0 `hey_jarvis_v0.1.onnx` notice flagged in audit #24.
 *
 * Explicitly EXCLUDES speaker voiceprints per user decision.
 */
object LocalModelManager {

    enum class InstallState(val labelAr: String) {
        NOT_INSTALLED("غير منزّل"),
        READY("مثبت وجاهز محلياً"),
        INSUFFICIENT_SPACE("مساحة التخزين غير كافية"),
        HASH_MISMATCH("فشل التحقق من سلامة الملف (SHA-256)");
    }

    data class OptionalModelSpec(
        val id: String,
        val titleAr: String,
        val license: String,
        val approxSizeMb: Long,
        val minFreeSpaceMb: Long,
        val relativeDir: String,
        val requiredFiles: List<String>,
        val purposeAr: String,
    )

    val catalog: List<OptionalModelSpec> = listOf(
        OptionalModelSpec(
            id = "paddle_ocr_v5_fp16",
            titleAr = "قراءة الشاشة محلياً (PP-OCRv5 FP16)",
            license = "Apache-2.0 (PaddlePaddle)",
            approxSizeMb = 7L,
            minFreeSpaceMb = 40L,
            relativeDir = "models/ocr",
            requiredFiles = listOf("det_fp16.onnx", "rec_fp16.onnx", "keys.txt"),
            purposeAr = "قراءة النصوص من الشاشة أو الصور محلياً بدون إرسالها لأي سحابة.",
        ),
        OptionalModelSpec(
            id = "speech_embedding_fp16",
            titleAr = "بديل التنبيه الصوتي التجاري (Speech Embedding FP16)",
            license = "Apache-2.0 (Google Research)",
            approxSizeMb = 1L,
            minFreeSpaceMb = 20L,
            relativeDir = "models/wake",
            requiredFiles = listOf("speech.onnx"),
            purposeAr = "بديل مفتوح ورخّص تجارياً لنموذج التنبيه الصوتي المحلي.",
        ),
        OptionalModelSpec(
            id = "gemma_4_e2b_litert",
            titleAr = "نموذج محلي اختياري (Gemma 4 E2B · LiteRT-LM)",
            license = "Apache-2.0 (Google LLC)",
            approxSizeMb = 1800L,
            minFreeSpaceMb = 2500L,
            relativeDir = "models/llm",
            requiredFiles = listOf("gemma4-e2b.litertlm"),
            purposeAr = "محادثة وفهم شامل على الجهاز مباشرة بدون إنترنت (يُنصح بهاتف 6GB+ RAM).",
        ),
    )

    fun stateOf(spec: OptionalModelSpec, filesDir: File, freeBytes: Long = filesDir.usableSpace): InstallState {
        val dir = File(filesDir, spec.relativeDir)
        val installed = spec.requiredFiles.all { File(dir, it).exists() }
        if (installed) return InstallState.READY
        val freeMb = freeBytes / (1024L * 1024L)
        return if (freeMb < spec.minFreeSpaceMb) InstallState.INSUFFICIENT_SPACE else InstallState.NOT_INSTALLED
    }

    /** Computes lowercase SHA-256 hex digest for integrity verification of any imported/downloaded model file. */
    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { inp ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifySha256(file: File, expectedHex: String): Boolean {
        if (!file.exists() || expectedHex.isBlank()) return false
        return sha256Hex(file).equals(expectedHex.trim(), ignoreCase = true)
    }

    fun removeModel(spec: OptionalModelSpec, filesDir: File): Boolean {
        val dir = File(filesDir, spec.relativeDir)
        return if (!dir.exists()) true else dir.deleteRecursively()
    }
}
