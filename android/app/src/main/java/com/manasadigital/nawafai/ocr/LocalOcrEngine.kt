package com.manasadigital.nawafai.ocr

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File

/**
 * Local on-device OCR engine targeting official Apache-2.0 **PaddleOCR PP-OCRv5 mobile (FP16)** models.
 *
 * - Runs completely on-device using the existing `onnxruntime-android` dependency (zero network, zero API cost).
 * - Does NOT bundle third-party proprietary APK assets; users/builds supply official Apache-2.0 weights in
 *   `filesDir/models/ocr/` (`det_fp16.onnx` + `rec_fp16.onnx` + `keys.txt`).
 * - Pure JVM helpers (CTC greedy decoder + box NMS/filtering) are unit-testable without an Android device.
 */
object LocalOcrEngine {

    enum class Status(val labelAr: String) {
        READY("جاهز للعمل محلياً بلا إنترنت"),
        WEIGHTS_NOT_INSTALLED("الأوزان الرسمية (PP-OCRv5 FP16) غير مثبتة بعد"),
        LOAD_ERROR("تعذّر تحميل محرك القراءة المحلي");
    }

    data class OcrBox(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val score: Float,
    ) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
        val area: Int get() = width * height
    }

    data class OcrModelFiles(
        val detModel: File,
        val recModel: File,
        val dictFile: File,
    ) {
        val allExist: Boolean get() = detModel.exists() && recModel.exists() && dictFile.exists()
        val totalBytes: Long get() = listOf(detModel, recModel, dictFile).sumOf { if (it.exists()) it.length() else 0L }
    }

    const val MODEL_LICENSE = "Apache-2.0 (PaddleOCR PP-OCRv5 mobile)"
    const val DEFAULT_DET_NAME = "det_fp16.onnx"
    const val DEFAULT_REC_NAME = "rec_fp16.onnx"
    const val DEFAULT_DICT_NAME = "keys.txt"

    fun modelFiles(filesDir: File): OcrModelFiles {
        val dir = File(filesDir, "models/ocr")
        return OcrModelFiles(
            detModel = File(dir, DEFAULT_DET_NAME),
            recModel = File(dir, DEFAULT_REC_NAME),
            dictFile = File(dir, DEFAULT_DICT_NAME),
        )
    }

    fun checkStatus(filesDir: File): Status {
        val files = modelFiles(filesDir)
        return if (files.allExist) Status.READY else Status.WEIGHTS_NOT_INSTALLED
    }

    /**
     * Pure CTC greedy decoder (blank index = 0) mapping class argmax indices to recognized text.
     * Collapses consecutive duplicates and strips blank tokens.
     */
    fun decodeCtcGreedy(indices: IntArray, alphabet: List<String>, blankIndex: Int = 0): String {
        val sb = StringBuilder()
        var prev = -1
        for (idx in indices) {
            if (idx != blankIndex && idx != prev && idx > 0) {
                val charIdx = idx - 1
                if (charIdx in alphabet.indices) sb.append(alphabet[charIdx])
            }
            prev = idx
        }
        return sb.toString().trim()
    }

    /** Filters tiny noise boxes and sorts remaining text lines top-to-bottom, right-to-left (Arabic friendly). */
    fun filterAndSortBoxes(boxes: List<OcrBox>, minScore: Float = 0.5f, minArea: Int = 64): List<OcrBox> =
        boxes
            .filter { it.score >= minScore && it.area >= minArea }
            .sortedWith(compareBy<OcrBox> { it.top / 16 }.thenByDescending { it.right })

    /**
     * Safely validates that ONNX Runtime can load the official detection & recognition sessions on arm64-v8a.
     * Uses FP16-friendly session optimization level (`ALL_OPT`).
     */
    fun verifyLoadable(files: OcrModelFiles): Result<Unit> = runCatching {
        require(files.allExist) { "OCR model files missing" }
        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply {
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setIntraOpNumThreads(2)
        }
        env.createSession(files.detModel.absolutePath, opts).use { /* verified */ }
        env.createSession(files.recModel.absolutePath, opts).use { /* verified */ }
    }
}
