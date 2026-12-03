package ru.potolki.draw.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AprioriColorMapTest {
    @Test
    fun lightAndDarkTokensMatchProvidedColorMap() {
        val light = Palette.Light
        val dark = Palette.Dark
        assertEquals(0xFFF1F3F7, light.background)
        assertEquals(0xFF181F2B, dark.background)
        assertEquals(0xFF2C3954, light.primary)
        assertEquals(0xFFA6B8D5, dark.primary)
        assertEquals(0xFF2C3954, light.brand)
        assertEquals(0xFFEBF0F8, dark.onBrand)
        assertEquals(0xFFF4F6FA, light.form)
        assertEquals(0xFF1B2534, dark.form)
        assertEquals(0xFFE2E8F2, light.drawingToolbar)
        assertEquals(0xFF253247, dark.drawingPanel)
        assertEquals(0xFFEEF2F8, light.canvasAreaFill)
        assertEquals(0xFF243044, dark.canvasAreaFill)
        assertEquals(0xFF596983, light.dimensionLine)
        assertEquals(0xFFA8B6CD, dark.dimensionLine)
        assertEquals(0xFF838FA4, light.fieldOutline)
        assertEquals(0xFF77869F, dark.fieldOutline)
        assertEquals(0xFF8C4550, light.error)
        assertEquals(0xFFF2CDD5, dark.onErrorContainer)
        assertEquals(0xFF3B6459 to 0xFFE0EBE6, OrderStatusColors.light.getValue("Завершён"))
        assertEquals(0xFFE3CCA7 to 0xFF423725, OrderStatusColors.dark.getValue("Монтаж"))
    }

    @Test
    fun textAndImportantLinesMeetReferenceContrastTargets() {
        val contrast = ThemeContrastTest()
        for (p in listOf(Palette.Light, Palette.Dark)) {
            for ((foreground, background) in listOf(
                p.onSurface to p.surface, p.onSurfaceVariant to p.form, p.onBrand to p.brand,
                p.onPrimary to p.primary, p.onPrimaryContainer to p.primaryContainer,
                p.onErrorContainer to p.errorContainer, p.canvasInk to p.canvasAreaFill,
            )) assertTrue(contrast.ratio(foreground, background) >= 4.5)
            assertTrue(contrast.ratio(p.dimensionLine, p.canvasAreaFill) >= 3.0)
            assertTrue(contrast.ratio(p.fieldOutline, p.form) >= 3.0)
        }
    }
}
