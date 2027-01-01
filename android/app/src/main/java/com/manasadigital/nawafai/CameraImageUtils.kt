package com.manasadigital.nawafai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * noaf.ai — Zero-bloat image downscaler for Camera2 / See & Act (#7).
 * Keeps uploaded frames <= 1280px aspect-preserving JPEG without adding CameraX/ML Kit APK bloat.
 */
object CameraImageUtils {
    fun computeScaledSize(width: Int, height: Int, maxEdgePx: Int = 1280): Pair<Int, Int> {
        if (width <= 0 || height <= 0 || maxEdgePx <= 0) return width to height
        val longest = max(width, height)
        if (longest <= maxEdgePx) return width to height
        val scale = maxEdgePx.toDouble() / longest.toDouble()
        return max(1, (width * scale).toInt()) to max(1, (height * scale).toInt())
    }

    fun downscaleJpeg(jpegBytes: ByteArray, maxEdgePx: Int = 1280, quality: Int = 78): ByteArray {
        val raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return jpegBytes
        val (tw, th) = computeScaledSize(raw.width, raw.height, maxEdgePx)
        val scaled = if (tw == raw.width && th == raw.height) raw else Bitmap.createScaledBitmap(raw, tw, th, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), out)
        if (scaled !== raw) scaled.recycle()
        raw.recycle()
        return out.toByteArray()
    }
}
