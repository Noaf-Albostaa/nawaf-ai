package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AutomationRulesTest {

    @Test
    fun parsesDailyArabicMessagingRuleAndForcesConfirm() {
        val rule = AutomationRules.parse("كل يوم ٧ الصبح ابعت لأمي: صباح الخير")
        assertNotNull(rule)
        assertEquals(AutomationRules.TriggerType.DAILY_TIME, rule!!.triggerType)
        assertEquals(7, rule.hour)
        assertEquals(0, rule.minute)
        assertEquals("امي", rule.recipient)
        assertEquals("صباح الخير", rule.payload)
        assertTrue(rule.requireConfirm)
    }

    @Test
    fun parsesNotificationKeywordRuleForLogging() {
        val rule = AutomationRules.parse("لما توصلني رسالة فيها كلمة راتب سجّلها")
        assertNotNull(rule)
        assertEquals(AutomationRules.TriggerType.NOTIFICATION_KEYWORD, rule!!.triggerType)
        assertEquals("راتب", rule.keyword)
        assertEquals(AutomationRules.ActionType.LOG_NOTE, rule.actionType)
        assertFalse(rule.requireConfirm)
    }

    @Test
    fun matcherEnforcesCooldownAndIgnoresSelfPackage() {
        val rule = AutomationRules.parse("لما توصلني رسالة فيها كلمة راتب سجّلها")!!.copy(lastTriggeredAt = 10_000L)
        assertFalse(AutomationRules.matchesNotification(rule, "com.manasadigital.nawafai", "com.manasadigital.nawafai", "بنك", "تم إيداع راتب", 100_000L))
        assertFalse(AutomationRules.matchesNotification(rule, "com.bank", "com.manasadigital.nawafai", "بنك", "تم إيداع راتب", 20_000L))
        assertTrue(AutomationRules.matchesNotification(rule, "com.bank", "com.manasadigital.nawafai", "بنك", "تم إيداع راتب", 100_000L))
    }

    @Test
    fun ruleStoreRoundTripPersists() {
        val tmp = Files.createTempFile("rules-test", ".json").toFile()
        tmp.deleteOnExit()
        val store = AutomationRules.RuleStore(tmp)
        val rule = AutomationRules.parse("كل يوم 7 الصبح ابعت لأمي صباح الخير")!!
        store.saveAll(listOf(rule))
        val loaded = store.loadAll()
        assertEquals(1, loaded.size)
        assertEquals(rule.id, loaded.first().id)
        assertEquals(rule.triggerType, loaded.first().triggerType)
    }
}
