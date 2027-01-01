package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CostOptimizerTest {

    @Test
    fun routesLocalShortcutToZeroCost() {
        val decision = CostOptimizer.route(
            CostOptimizer.RoutingInput(
                hasLocalMatch = true,
                visibleElementCount = 12,
                labeledElementCount = 12,
                isVisualApp = false,
                consecutiveFailures = 0,
            ),
        )
        assertEquals(CostOptimizer.Tier.LOCAL_0MS, decision.tier)
        assertFalse(decision.sendScreenshot)
        assertEquals(0, decision.maxImageWidthPx)
    }

    @Test
    fun skipsScreenshotWhenAccessibilityTreeIsClear() {
        val decision = CostOptimizer.route(
            CostOptimizer.RoutingInput(
                hasLocalMatch = false,
                visibleElementCount = 10,
                labeledElementCount = 9,
                isVisualApp = false,
                consecutiveFailures = 0,
            ),
        )
        assertEquals(CostOptimizer.Tier.TEXT_ONLY_LIGHT, decision.tier)
        assertFalse(decision.sendScreenshot)
    }

    @Test
    fun escalatesToStrongVisionAfterTwoFailures() {
        val decision = CostOptimizer.route(
            CostOptimizer.RoutingInput(
                hasLocalMatch = false,
                visibleElementCount = 10,
                labeledElementCount = 10,
                isVisualApp = false,
                consecutiveFailures = 2,
            ),
        )
        assertEquals(CostOptimizer.Tier.VISION_STRONG, decision.tier)
        assertTrue(decision.sendScreenshot)
    }

    @Test
    fun compactScreenDiffDetectsUnchangedAndShrinksMinorUpdates() {
        val prev = listOf(
            "#1 Button Settings",
            "#2 Switch Wi-Fi ON",
            "#3 Text Battery 84%",
            "#4 Button Bluetooth",
            "#5 Button Display",
        )
        assertEquals("[UNCHANGED]", CostOptimizer.compactScreenDiff(prev, prev))

        val next = listOf(
            "#1 Button Settings",
            "#2 Switch Wi-Fi OFF",
            "#3 Text Battery 84%",
            "#4 Button Bluetooth",
            "#5 Button Display",
        )
        val diff = CostOptimizer.compactScreenDiff(prev, next)
        assertTrue(diff.contains("[-]\n#2 Switch Wi-Fi ON"))
        assertTrue(diff.contains("[+]\n#2 Switch Wi-Fi OFF"))
        assertTrue(diff.length < next.joinToString("\n").length)
    }

    @Test
    fun budgetGuardStopsRunawayCost() {
        val guard = CostOptimizer.BudgetGuard(maxTaskCostUsd = 0.01, maxSteps = 5)
        assertTrue(guard.isWithinBudget())
        assertNull(guard.budgetExceededReason())

        guard.record(inputTokens = 100_000, outputTokens = 20_000, inputPricePerMillionUsd = 0.15, outputPricePerMillionUsd = 0.60)
        assertFalse(guard.isWithinBudget())
        assertNotNull(guard.budgetExceededReason())
    }
}
