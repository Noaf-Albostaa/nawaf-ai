package app.phonedive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeminiAccountPlannerTest {

    @Test
    fun parsesProjectIdFromStringOrObject() {
        assertEquals(
            "my-project-123",
            GeminiAccountPlanner.parseProjectId("""{"cloudaicompanionProject":"my-project-123"}"""),
        )
        assertEquals(
            "nested-proj-456",
            GeminiAccountPlanner.parseProjectId("""{"cloudaicompanionProject":{"id":"nested-proj-456"}}"""),
        )
        assertNull(GeminiAccountPlanner.parseProjectId("""{"metadata":{}}"""))
    }

    @Test
    fun extractsTextFromWrappedAndUnwrappedSseIgnoringThoughts() {
        val wrapped = """{"response":{"candidates":[{"content":{"parts":[{"text":"thinking...","thought":true},{"text":"tap #1"}]}}]}}"""
        assertEquals("tap #1", GeminiAccountPlanner.extractSseText(wrapped))

        val unwrapped = """{"candidates":[{"content":{"parts":[{"text":"open settings"}]}}]}"""
        assertEquals("open settings", GeminiAccountPlanner.extractSseText(unwrapped))

        val thoughtOnly = """{"response":{"candidates":[{"content":{"parts":[{"text":"hmm","thought":true}]}}]}}"""
        assertNull(GeminiAccountPlanner.extractSseText(thoughtOnly))
    }
}
