package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2

class FormCanvasSelectionTest {
    private val room = DrawingContour(
        vertices = DrawingForms.rectangle(400.0, 300.0).map { it + Vec2(100.0, -50.0) },
        closed = true,
        fixedGeometry = true,
    )
    private val editor = FormEditing(DrawingHistory(DrawingDocument(base = room)), room, true, emptyList())

    @Test fun changingStartToExistingEndSwapsEndpointsAndKeepsHeight() {
        val input = editor.initial(FormKind.Level).copy(index = 0, end = 2, first = "35")
        val changed = input.withStartVertex(2)
        assertEquals(2, changed.index)
        assertEquals(0, changed.end)
        assertEquals("35", changed.first)
    }

    @Test fun movingMultiroomSourceUsesRelativeCoordinatesAndKeepsRotation() {
        val input = editor.initial(FormKind.Combine).copy(angle = "20")
        val point = Vec2(180.0, 10.0)
        val moved = editor.placeOnCanvas(input, point)
        assertEquals("80", moved.x)
        assertEquals("60", moved.y)
        assertEquals("20", moved.angle)
        assertEquals(point, editor.canvasPosition(moved))
    }

    @Test fun movingAFreeCutoutUsesWorldCoordinates() {
        val input = editor.initial(FormKind.Circle)
        val p = Vec2(280.0, 140.0)
        val moved = editor.placeOnCanvas(input, p)
        assertEquals(p, editor.canvasPosition(moved))
        assertEquals(input.first, moved.first)
    }
}
