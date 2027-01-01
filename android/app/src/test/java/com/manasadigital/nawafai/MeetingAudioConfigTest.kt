package com.manasadigital.nawafai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingAudioConfigTest {

    @Test
    fun recognizesSupportedMeetingAndMediaPackages() {
        assertTrue(MeetingAudioConfig.isMeetingOrMediaPackage("com.google.android.apps.meetings"))
        assertTrue(MeetingAudioConfig.isMeetingOrMediaPackage("us.zoom.videomeetings"))
        assertTrue(MeetingAudioConfig.isMeetingOrMediaPackage("com.google.android.youtube"))
        assertFalse(MeetingAudioConfig.isMeetingOrMediaPackage("com.example.unknown"))
    }
}
