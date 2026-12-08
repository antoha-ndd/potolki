package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test

class DimensionVisibilityTest {
    private val viewport = Rect(0f, 0f, 200f, 100f)

    @Test fun lineRemainsVisibleWhileAnyPartIntersectsTheViewport() {
        assertTrue(dimensionSourceVisible(viewport, listOf(LabelLine(Offset(-30f, 50f), Offset(30f, 50f))), null))
        assertFalse(dimensionSourceVisible(viewport, listOf(LabelLine(Offset(-30f, 50f), Offset(-1f, 50f))), null))
    }

    @Test fun hiddenObjectSuppressesSizeEvenWhenDimensionLineCrossesScreen() {
        val line = LabelLine(Offset(20f, 50f), Offset(250f, 50f))
        assertFalse(dimensionSourceVisible(viewport, listOf(line), Rect(240f, 40f, 260f, 60f)))
        assertTrue(dimensionSourceVisible(viewport, listOf(line), Rect(190f, 40f, 210f, 60f)))
    }
}
