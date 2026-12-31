package com.manasadigital.nawafai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.projection.MediaProjection

/**
 * noaf.ai — Internal App Audio Capture Config (Google Meet / Zoom / YouTube / Lectures).
 * Uses Android 10+ AudioPlaybackCapture (API 29+, already covered by minSdk = 30) with zero extra dependencies.
 * Captures internal playback cleanly without speakerphone; respects apps declaring ALLOW_CAPTURE_BY_NONE.
 */
object MeetingAudioConfig {
    const val SAMPLE_RATE_HZ = 16_000
    const val CHANNEL_MASK = AudioFormat.CHANNEL_IN_MONO
    const val ENCODING = AudioFormat.ENCODING_PCM_16BIT

    fun isMeetingOrMediaPackage(pkg: String): Boolean = pkg in setOf(
        "com.google.android.apps.meetings",
        "com.google.android.apps.tachyon",
        "us.zoom.videomeetings",
        "com.microsoft.teams",
        "com.google.android.youtube",
        "com.android.chrome",
        "org.telegram.messenger",
    )

    fun buildCaptureConfiguration(projection: MediaProjection): AudioPlaybackCaptureConfiguration =
        AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()

    fun buildAudioFormat(): AudioFormat = AudioFormat.Builder()
        .setEncoding(ENCODING)
        .setSampleRate(SAMPLE_RATE_HZ)
        .setChannelMask(CHANNEL_MASK)
        .build()
}
