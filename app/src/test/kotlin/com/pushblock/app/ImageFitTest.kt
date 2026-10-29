package com.pushblock.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageFitTest {
    @Test fun letterbox_vertical() {
        val f = ImageFit.fitCenter(1000f, 1000f, 640f, 480f)
        assertEquals(1.5625f, f.scale, 1e-4f)
        assertEquals(0f, f.offsetX, 1e-3f)
        assertEquals(125f, f.offsetY, 1e-3f)
        assertEquals(1000f, f.mapX(640f), 1e-2f)
        assertEquals(125f, f.mapY(0f), 1e-2f)
    }

    @Test fun letterbox_horizontal() {
        val f = ImageFit.fitCenter(1000f, 400f, 480f, 640f)
        assertEquals(0.625f, f.scale, 1e-4f)
        assertEquals(350f, f.offsetX, 1e-2f)
        assertEquals(0f, f.offsetY, 1e-3f)
    }
}
