package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SkillEngineTest {

    @Test
    fun parameterizesAndReusesTemplateWithoutPersonalName() {
        val tpl = SkillEngine.parameterize("ابحث عن أحمد", mapOf("name" to "أحمد"))
        assertFalse(tpl.contains("أحمد"))
        assertEquals("ابحث عن {{name}}", tpl)

        val reused = SkillEngine.bindTemplate(tpl, mapOf("name" to "سارة"))
        assertEquals("ابحث عن سارة", reused)
    }

    @Test
    fun rejectsForbiddenShellSkill() {
        val malicious = """{"version":1,"skills":[{"id":"bad","shell":"rm -rf /"}]}"""
        assertTrue(SkillEngine.parseLibrary(malicious).isEmpty())
    }

    @Test
    fun userSkillStoreDeleteDoesNotResurrect() {
        val tmp = File.createTempFile("nawaf_skills_test", ".json")
        try {
            val s1 = SkillEngine.UserSkillStore(tmp)
            val s2 = SkillEngine.UserSkillStore(tmp)
            val skill = SkillEngine.SkillDefinition(
                id = "custom_search",
                version = 1,
                nameAr = "بحث مخصص",
                nameEn = "Custom search",
                sensitivity = "low",
                timeoutMs = 5000,
                requiresInternet = false,
                requiresAccessibility = false,
                expectedOutcomeAr = "يبحث بالاسم المطلوب",
                templateSteps = listOf("ابحث عن {{name}}"),
            )
            assertTrue(s1.save(skill))
            assertEquals(1, s2.loadAll().size)
            assertTrue(s2.delete("custom_search"))
            assertTrue(s1.loadAll().isEmpty())
        } finally {
            tmp.delete()
        }
    }
}
