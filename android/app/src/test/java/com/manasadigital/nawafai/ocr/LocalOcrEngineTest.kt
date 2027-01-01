package com.manasadigital.nawafai.ocr

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalOcrEngineTest {

    @Test
    fun ctcGreedyDecoderCollapsesDuplicatesAndBlanks() {
        val alphabet = listOf("a", "b", "c")
        val decoded = LocalOcrEngine.decodeCtcGreedy(
            indices = intArrayOf(0, 1, 1, 0, 2, 3, 3, 0),
            alphabet = alphabet,
        )
        assertEquals("abc", decoded)
    }

    @Test
    fun filtersNoiseAndSortsRightToLeftPerLine() {
        val boxes = listOf(
            LocalOcrEngine.OcrBox(0, 10, 40, 30, score = 0.9f),     // left word line 1
            LocalOcrEngine.OcrBox(100, 10, 160, 30, score = 0.95f), // right word line 1
            LocalOcrEngine.OcrBox(0, 80, 100, 100, score = 0.9f),   // line 2
            LocalOcrEngine.OcrBox(0, 0, 2, 2, score = 0.99f),       // tiny noise box
            LocalOcrEngine.OcrBox(0, 50, 80, 70, score = 0.2f),     // low-confidence noise
        )
        val sorted = LocalOcrEngine.filterAndSortBoxes(boxes, minScore = 0.5f, minArea = 64)
        assertEquals(3, sorted.size)
        assertEquals(160, sorted[0].right) // right-most on line 1 first
        assertEquals(40, sorted[1].right)
        assertEquals(80, sorted[2].top)
    }

    @Test
    fun reportsMissingWeightsHonestly() {
        val tempDir = Files.createTempDirectory("nawaf_ocr_test").toFile()
        try {
            assertEquals(LocalOcrEngine.Status.WEIGHTS_NOT_INSTALLED, LocalOcrEngine.checkStatus(tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
