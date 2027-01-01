package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPolicyTest {

    @Test
    fun localOnlyBlocksNetworkAndScreenshots() {
        LocalDiagnostics.reset()
        LocalPolicyGuard.activeMode = ExecutionMode.LOCAL_ONLY

        val netBlocked = runCatching { LocalPolicyGuard.requireNetworkAiAllowed("test_planner") }.isFailure
        val shotBlocked = runCatching { LocalPolicyGuard.requireScreenshotAllowed("test_capture") }.isFailure
        val micBlocked = runCatching { LocalPolicyGuard.requireMicAllowed(isTextRequest = true, userPressedTalk = false) }.isFailure

        assertTrue(netBlocked)
        assertTrue(shotBlocked)
        assertTrue(micBlocked)
        assertEquals(1, LocalDiagnostics.blockedNetworkAttempts.get())
        assertEquals(1, LocalDiagnostics.blockedScreenshotAttempts.get())
        assertEquals(1, LocalDiagnostics.blockedMicAttempts.get())
        assertEquals(0, LocalDiagnostics.externalRequests.get())
        assertEquals(0, LocalDiagnostics.screenshotsCaptured.get())
    }

    @Test
    fun cloudTextOnlyAllowsNetworkButBlocksScreenshots() {
        LocalDiagnostics.reset()
        LocalPolicyGuard.activeMode = ExecutionMode.CLOUD_TEXT_ONLY

        LocalPolicyGuard.requireNetworkAiAllowed("test_text_planner")
        val shotBlocked = runCatching { LocalPolicyGuard.requireScreenshotAllowed("test_capture") }.isFailure

        assertTrue(shotBlocked)
        assertEquals(1, LocalDiagnostics.externalRequests.get())
        assertEquals(0, LocalDiagnostics.screenshotsCaptured.get())
        assertEquals(1, LocalDiagnostics.blockedScreenshotAttempts.get())
    }

    @Test
    fun epochRotationInvalidatesStaleResults() {
        val e1 = LocalPolicyGuard.rotateEpoch()
        assertTrue(LocalPolicyGuard.isEpochCurrent(e1))
        val e2 = LocalPolicyGuard.rotateEpoch()
        assertFalse(LocalPolicyGuard.isEpochCurrent(e1))
        assertTrue(LocalPolicyGuard.isEpochCurrent(e2))
    }

    @Test
    fun logSanitizerMasksKeysBearerAndOtps() {
        val raw = "token=Bearer abcdefghijklmnop key=AIzaSyDummySecret1234567890 otp=482910"
        val clean = LocalPolicyGuard.sanitizeLog(raw)
        assertFalse(clean.contains("abcdefghijklmnop"))
        assertFalse(clean.contains("AIzaSyDummySecret"))
        assertFalse(clean.contains("482910"))
    }
}
