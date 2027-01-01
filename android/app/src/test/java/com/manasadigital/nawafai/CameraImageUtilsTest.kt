package com.manasadigital.nawafai

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraImageUtilsTest {

    @Test
    fun downscalesLandscapeAndPortraitPreservingAspect() {
        assertEquals(1280 to 720, CameraImageUtils.computeScaledSize(1920, 1080, 1280))
        assertEquals(720 to 1280, CameraImageUtils.computeScaledSize(1080, 1920, 1280))
        assertEquals(800 to 600, CameraImageUtils.computeScaledSize(800, 600, 1280))
    }
}
