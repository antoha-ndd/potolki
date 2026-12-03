package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.*
import org.junit.Test

class DimensionLabelLayoutTest {
    @Test fun prefersLongPerpendicularLeaderThenShortensBeforeTilting() {
        val anchor = Offset(100f, 100f)
        val candidates = dimensionLabelCandidates(anchor, Offset(0f, -1f), 1f)
        assertEquals(Offset(100f, 36f), candidates.first())
        val bounds = Rect(0f, 0f, 200f, 200f)
        val obstacles = listOf(Rect(80f, 20f, 120f, 50f))
        val picked = findDrawingLabelPosition(Size(30f, 18f), bounds, candidates, obstacles, emptyList())!!
        assertEquals(100f, picked.x, 0.001f)
        assertTrue(picked.y > candidates.first().y)
    }

    @Test fun rejectsCandidatesThatCrossDrawingLines() {
        val candidates = listOf(Offset(100f, 60f), Offset(100f, 120f))
        val line = LabelLine(Offset(20f, 60f), Offset(180f, 60f))
        val picked = findDrawingLabelPosition(Size(40f, 20f), Rect(0f, 0f, 200f, 200f), candidates, emptyList(), listOf(line))
        assertEquals(candidates.last(), picked)
    }

    @Test fun ovalBorderIsReachedWithoutDrawingThroughText() {
        val center = Offset(100f, 100f)
        assertEquals(Offset(100f, 90f), ovalEdgeTowards(center, Size(60f, 20f), Offset(100f, 0f)))
        assertEquals(Offset(70f, 100f), ovalEdgeTowards(center, Size(60f, 20f), Offset(0f, 100f)))
    }
}
