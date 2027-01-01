package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalIntentModelTest {

    private fun loadModel(): LocalIntentModel {
        val candidates = listOf(
            File("src/main/assets/${LocalIntentModel.ASSET_NAME}"),
            File("app/src/main/assets/${LocalIntentModel.ASSET_NAME}"),
            File("android/app/src/main/assets/${LocalIntentModel.ASSET_NAME}"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate ${LocalIntentModel.ASSET_NAME} from ${File(".").absolutePath}")
        return LocalIntentModel.fromJson(file.readText(Charsets.UTF_8))
    }

    @Test
    fun predictsRealArabicAndEnglishIntentsWithoutNetwork() {
        val model = loadModel()
        assertTrue(model.heldOutAccuracy >= 0.80)

        val timer = model.predict("محتاج تايمر خمس عشرة دقيقة")
        assertEquals("set_timer", timer.skillId)
        assertTrue(timer.accepted)

        val torch = model.predict("ولع الكشاف بسرعة")
        assertEquals("flashlight", torch.skillId)
        assertTrue(torch.accepted)

        val vol = model.predict("lower the volume please")
        assertEquals("volume", vol.skillId)
        assertTrue(vol.accepted)

        val scam = model.predict("هل هذه الرسالة نصب واحتيال")
        assertEquals("scam_check", scam.skillId)
        assertTrue(scam.accepted)
    }

    @Test
    fun rejectsOutOfScopeCommands() {
        val model = loadModel()
        val oos = model.predict("احكي لي قصة قصيرة قبل النوم")
        assertFalse(oos.accepted)
    }
}
