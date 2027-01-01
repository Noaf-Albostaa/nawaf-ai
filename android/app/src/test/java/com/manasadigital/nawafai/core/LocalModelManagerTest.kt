package com.manasadigital.nawafai.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalModelManagerTest {

    @Test
    fun catalogExcludesVoiceprintsAndListsApacheModels() {
        assertTrue(LocalModelManager.catalog.none { it.id.contains("voiceprint") || it.id.contains("redim") })
        assertTrue(LocalModelManager.catalog.all { it.license.contains("Apache-2.0") })
    }

    @Test
    fun detectsInsufficientSpaceAndVerifiesSha256() {
        val dir = Files.createTempDirectory("nawaf_model_mgr").toFile()
        try {
            val llm = LocalModelManager.catalog.first { it.id == "gemma_4_e2b_litert" }
            assertEquals(
                LocalModelManager.InstallState.INSUFFICIENT_SPACE,
                LocalModelManager.stateOf(llm, dir, freeBytes = 100L * 1024L * 1024L),
            )
            assertEquals(
                LocalModelManager.InstallState.NOT_INSTALLED,
                LocalModelManager.stateOf(llm, dir, freeBytes = 10_000L * 1024L * 1024L),
            )

            val f = File(dir, "sample.bin").apply { writeText("noaf-test") }
            val hash = LocalModelManager.sha256Hex(f)
            assertTrue(LocalModelManager.verifySha256(f, hash))
            assertFalse(LocalModelManager.verifySha256(f, "0000"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
