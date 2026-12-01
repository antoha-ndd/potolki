package ru.potolki.draw.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every text pair the interface actually uses must stay readable. The palette is fixed in the
 * spec (`docs/design/ui-redesign-spec.md`, §3.1), so a colour edit that drops the ratio below
 * the WCAG AA floor fails here instead of on a tablet in a client's flat.
 *
 * Pure Kotlin: no Android types, so it runs on the JVM without a device.
 */
class ThemeContrastTest {

    private fun channel(value: Int): Double {
        val c = value / 255.0
        return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    private fun luminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    /** WCAG 2.1 contrast ratio: (lighter + 0.05) / (darker + 0.05). */
    internal fun ratio(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun assertPair(name: String, fg: Long, bg: Long, floor: Double) {
        val value = ratio(fg, bg)
        assertTrue(
            "$name: контраст %.2f:1 ниже порога %.1f:1".format(value, floor),
            value >= floor,
        )
    }

    @Test
    fun `light theme text stays above the AA floor`() {
        val p = Palette.Light
        for ((name, fg, bg) in listOf(
            Triple("onSurface / surface", p.onSurface, p.surface),
            Triple("onSurface / background", p.onSurface, p.background),
            Triple("onSurfaceVariant / surface", p.onSurfaceVariant, p.surface),
            Triple("onSurfaceVariant / background", p.onSurfaceVariant, p.background),
            Triple("primary / surface", p.primary, p.surface),
            Triple("primary / background", p.primary, p.background),
            Triple("onPrimary / primary", p.onPrimary, p.primary),
            Triple("onPrimaryContainer / primaryContainer", p.onPrimaryContainer, p.primaryContainer),
            Triple("error / surface", p.error, p.surface),
            Triple("error / background", p.error, p.background),
        )) {
            assertPair("Светлая, $name", fg, bg, 4.5)
        }
    }

    @Test
    fun `dark theme text stays above the AA floor`() {
        val p = Palette.Dark
        for ((name, fg, bg) in listOf(
            Triple("onSurface / surface", p.onSurface, p.surface),
            Triple("onSurface / background", p.onSurface, p.background),
            Triple("onSurfaceVariant / surface", p.onSurfaceVariant, p.surface),
            Triple("onSurfaceVariant / background", p.onSurfaceVariant, p.background),
            Triple("primary / surface", p.primary, p.surface),
            Triple("primary / background", p.primary, p.background),
            Triple("onPrimary / primary", p.onPrimary, p.primary),
            Triple("onPrimaryContainer / primaryContainer", p.onPrimaryContainer, p.primaryContainer),
            Triple("error / surface", p.error, p.surface),
            Triple("error / background", p.error, p.background),
        )) {
            assertPair("Тёмная, $name", fg, bg, 4.5)
        }
    }

    @Test
    fun `outline reads as a border only, so it needs no text floor`() {
        // The outline sits ≥ 1.4:1 against its surface: enough to see a divider, never used for text.
        assertTrue(ratio(Palette.Light.outline, Palette.Light.surface) >= 1.4)
        assertTrue(ratio(Palette.Dark.outline, Palette.Dark.surface) >= 1.4)
    }

    @Test
    fun `order status pills are readable in both themes`() {
        OrderStatusColors.light.forEach { (stage, colors) ->
            assertPair("Светлая, статус $stage", colors.first, colors.second, 4.5)
        }
        OrderStatusColors.dark.forEach { (stage, colors) ->
            assertPair("Тёмная, статус $stage", colors.first, colors.second, 4.5)
        }
    }

    @Test
    fun `the canvas keeps its drawing legible on paper`() {
        val light = Palette.Light
        val dark = Palette.Dark
        assertPair("Светлая, контур на бумаге", light.canvasOutline, light.canvasPaper, 4.5)
        assertPair("Светлая, цифры на бумаге", light.canvasInk, light.canvasPaper, 4.5)
        assertPair("Светлая, диагональ", light.canvasDiagonal, light.canvasPaper, 4.5)
        assertPair("Светлая, шов", light.canvasSeam, light.canvasPaper, 3.0)
        assertPair("Светлая, объект", light.canvasObject, light.canvasPaper, 3.0)
        assertPair("Светлая, фокус", light.canvasFocus, light.canvasPaper, 3.0)
        assertPair("Тёмная, контур на бумаге", dark.canvasOutline, dark.canvasPaper, 4.5)
        assertPair("Тёмная, цифры на бумаге", dark.canvasInk, dark.canvasPaper, 4.5)
        assertPair("Тёмная, диагональ", dark.canvasDiagonal, dark.canvasPaper, 4.5)
        assertPair("Тёмная, шов", dark.canvasSeam, dark.canvasPaper, 3.0)
        assertPair("Тёмная, объект", dark.canvasObject, dark.canvasPaper, 3.0)
        assertPair("Тёмная, фокус", dark.canvasFocus, dark.canvasPaper, 3.0)
    }

    @Test
    fun `summary chip over the canvas stays readable where it sits`() {
        // The corner block is a semi-transparent surface over paper; at 92 % its worst case is the
        // paper itself, so the ink-to-paper pair is the real floor.
        assertPair("Светлая, сводка", Palette.Light.onSurface, Palette.Light.canvasPaper, 4.5)
        assertPair("Тёмная, сводка", Palette.Dark.onSurface, Palette.Dark.canvasPaper, 4.5)
    }

    @Test
    fun `the disabled tool keeps a visible shape`() {
        // Disabled icons are onSurfaceVariant at 38 % over surface: no text floor, but the icon
        // must not vanish. 38 % of the variant over white still clears 1.4:1.
        val blend = blend(Palette.Light.onSurfaceVariant, Palette.Light.surface, 0.38)
        assertTrue(ratio(blend, Palette.Light.surface) >= 1.4)
        val blendDark = blend(Palette.Dark.onSurfaceVariant, Palette.Dark.surface, 0.38)
        assertTrue(ratio(blendDark, Palette.Dark.surface) >= 1.4)
    }

    private fun blend(fg: Long, bg: Long, alpha: Double): Long {
        fun mix(shift: Int): Long {
            val f = (fg shr shift) and 0xFF
            val b = (bg shr shift) and 0xFF
            return Math.round(f * alpha + b * (1 - alpha))
        }
        return (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
}
