package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawingHitTest {
    private val points = listOf(Offset(0f, 0f), Offset(200f, 0f), Offset(200f, 200f), Offset(0f, 200f))

    private fun hit(at: Offset, diagonals: List<Pair<Int, Int>>) = drawingGeometryHit(
        points, true, at, 1f, points.indices.toSet(), emptySet(), diagonals,
    )

    @Test
    fun tappingVisibleDiagonalSelectsItsEndpoints() {
        assertEquals(SketchHit.Diagonal(0, 2), hit(Offset(80f, 82f), listOf(0 to 2)))
        assertEquals(SketchHit.Diagonal(1, 3), hit(Offset(150f, 50f), listOf(0 to 2, 1 to 3)))
        assertEquals(SketchHit.Blank, hit(Offset(80f, 82f), emptyList()))
    }

    @Test
    fun verticesAndSidesKeepPriorityNearDiagonalEndpoints() {
        assertEquals(SketchHit.Vertex(0), hit(Offset(1f, 1f), listOf(0 to 2)))
        assertEquals(SketchHit.Side(0), hit(Offset(100f, 2f), listOf(0 to 2)))
    }

    @Test
    fun invalidDiagonalEndpointsAreIgnored() {
        assertEquals(SketchHit.Blank, hit(Offset(80f, 82f), listOf(-1 to 2, 0 to 4, 2 to 2)))
    }
}
