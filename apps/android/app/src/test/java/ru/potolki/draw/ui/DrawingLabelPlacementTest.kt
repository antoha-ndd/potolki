package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DrawingLabelPlacementTest {
    private val viewport = Rect(0f, 0f, 200f, 140f)
    private val label = Size(50f, 20f)

    @Test
    fun keepsPreferredPositionWhenClear() {
        val preferred = Offset(100f, 70f)
        assertEquals(preferred, findDrawingLabelPosition(label, viewport, listOf(preferred), emptyList()))
    }

    @Test
    fun skipsObjectAndEarlierLabel() {
        val candidates = listOf(Offset(100f, 70f), Offset(100f, 38f), Offset(100f, 102f))
        val obstacles = listOf(Rect(88f, 58f, 112f, 82f), Rect(70f, 26f, 130f, 50f))
        val position = requireNotNull(findDrawingLabelPosition(label, viewport, candidates, obstacles))
        assertEquals(candidates.last(), position)
        obstacles.forEach { assertFalse(it.overlaps(Rect(position.x - 25f, position.y - 10f, position.x + 25f, position.y + 10f))) }
    }

    @Test
    fun skipsClippedPositionsAndReturnsNullWhenNoPositionFits() {
        val candidates = listOf(Offset(10f, 10f), Offset(80f, 40f))
        assertEquals(candidates.last(), findDrawingLabelPosition(label, viewport, candidates, emptyList()))
        assertNull(findDrawingLabelPosition(label, viewport, candidates, listOf(viewport)))
    }
}
