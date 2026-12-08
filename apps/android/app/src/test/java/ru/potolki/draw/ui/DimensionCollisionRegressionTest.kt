package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.*
import org.junit.Test

class DimensionCollisionRegressionTest {
    @Test fun findsSpaceWhenPreferredCandidatesHitDimensionsAndOtherLabels() {
        val viewport = Rect(0f, 0f, 300f, 200f)
        val size = Size(50f, 20f)
        val preferred = Offset(150f, 100f)
        val line = LabelLine(Offset(0f, 100f), Offset(300f, 100f))
        val obstacle = Rect(90f, 40f, 210f, 80f)
        val position = requireNotNull(findDrawingLabelPosition(size, viewport, listOf(preferred), listOf(obstacle), listOf(line)))
        val bounds = drawingLabelBounds(position, size)
        assertFalse(bounds.overlaps(obstacle))
        assertTrue(bounds.bottom < 100f || bounds.top > 100f)
    }

    @Test fun dimensionLineClearanceAccountsForThickness() {
        val size = Size(40f, 20f)
        val candidate = Offset(100f, 89f)
        val line = LabelLine(Offset(0f, 100f), Offset(200f, 100f))
        val position = requireNotNull(findDrawingLabelPosition(size, Rect(0f, 0f, 200f, 200f), listOf(candidate), emptyList(), listOf(line)))
        assertNotEquals(candidate, position)
    }
}
