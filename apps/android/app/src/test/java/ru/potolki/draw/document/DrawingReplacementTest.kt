package ru.potolki.draw.document

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.geometry.*

class DrawingReplacementTest {
    @Test fun `replacement drops dependent geometry and undo restores the entire document`() {
        val rectangle = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true)
        val current = DrawingDocument(
            title = "Кухня",
            base = rectangle,
            contours = listOf(rectangle.copy(isCutout = true)),
            objects = listOf(DrawingObject(kind = DrawingObjectKind.SPOTLIGHT, position = Vec2(10.0, 10.0))),
            notes = listOf(DrawingNote(position = Vec2(10.0, 20.0), text = "Проверить")),
            seamSettings = SeamSettings(offsetsCm = listOf(100.0)),
            formHistory = listOf(ContourChange("Дуга", rectangle, rectangle)),
            levels = listOf(DrawingLevel(Vec2(0.0, 0.0), Vec2(400.0, 300.0), 20.0)),
            euroKraabMarks = listOf(EuroKraabMark(rectangle.id, 0, 1)),
        )
        val ellipse = DrawingContour(vertices = DrawingForms.ellipse(400.0, 150.0), closed = true)
        val history = DrawingHistory(current).edit { it.replaceDrawingContent(ellipse) }
        assertEquals(DrawingDocument(id = current.id, title = current.title, base = ellipse), history.document)
        assertEquals(current, history.undo().document)
        assertEquals(history.document, history.undo().redo().document)
        assertFalse(history.document.replaceDrawingContent().hasDrawingContent)
        assertTrue(DrawingDocument(seamSettings = SeamSettings(shrinkXPercent = 3.0)).hasDrawingContent)
    }
}
