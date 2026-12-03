package ru.potolki.draw.ui.theme

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DistinctDrawingPanelsTest {
    @Test
    fun neighbouringPanelsHaveDistinctReadableColours() {
        val contrast = ThemeContrastTest()
        for (palette in listOf(Palette.Light, Palette.Dark)) {
            val backgrounds = listOf(palette.drawingToolbar, palette.drawingHeader, palette.drawingPanel)
            for (background in backgrounds) {
                for (foreground in listOf(palette.onSurface, palette.onSurfaceVariant, palette.primary, palette.error)) {
                    assertTrue(contrast.ratio(foreground, background) >= 4.5)
                }
                assertTrue(contrast.ratio(background, palette.canvasPaper) >= 1.1)
            }
            assertNotEquals(palette.drawingToolbar, palette.drawingHeader)
            assertNotEquals(palette.drawingHeader, palette.drawingPanel)
            assertTrue(contrast.ratio(palette.drawingToolbar, palette.drawingHeader) >= 1.07)
            assertTrue(contrast.ratio(palette.drawingPanel, palette.drawingHeader) >= 1.07)
        }
    }
}
