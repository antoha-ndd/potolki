package ru.potolki.draw.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2

class MeasurementAdvanceTest {
    private val contour = DrawingContour(
        vertices = listOf(Vec2(0.0, 0.0), Vec2(4.0, 0.0), Vec2(4.0, 3.0), Vec2(0.0, 3.0)),
        closed = true,
        measuredSides = mapOf(0 to 4.0),
        diagonals = listOf(Diagonal(0, 2, 5.0)),
    )

    @Test fun acceptingDiagonalDoesNotSelectAnother() {
        assertNull(nextUnmeasured(contour, MeasureSelection(MeasureMode.Diagonal, 0, 2)))
    }

    @Test fun acceptingSideStillSelectsNextMissingSide() {
        assertEquals(MeasureSelection(MeasureMode.Side, 1), nextUnmeasured(contour, MeasureSelection(MeasureMode.Side, 0)))
    }
}
