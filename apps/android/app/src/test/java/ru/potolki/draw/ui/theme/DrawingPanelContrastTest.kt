package ru.potolki.draw.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingPanelContrastTest {
    @Test
    fun panelTextAndControlsRemainReadableInBothThemes() {
        val ratio = ThemeContrastTest()
        for (palette in listOf(Palette.Light, Palette.Dark)) {
            for (foreground in listOf(palette.onSurface, palette.onSurfaceVariant, palette.primary, palette.error)) {
                assertTrue("Текст панели должен оставаться читаемым", ratio.ratio(foreground, palette.surfaceVariant) >= 4.5)
            }
            assertTrue("Панель должна отличаться от поля чертежа", ratio.ratio(palette.surfaceVariant, palette.canvasPaper) >= 1.1)
        }
    }
}
