package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2

class ExistingFormEditingTest {
    private val base = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true, fixedGeometry = true)

    @Test fun existingOpeningRetainsIdAndUndoRestoresOriginal() {
        val history = DrawingHistory(DrawingDocument(base = base))
        val added = FormEditing(history, base, true, emptyList())
        val old = added.apply(added.initial(FormKind.Circle).copy(first = "40"))
        val opening = old.document.contours.single()
        val edit = requireNotNull(existingContourEditor(old, base, opening, true, emptyList()))
        val changed = edit.first.apply(edit.second.copy(first = "60"))
        assertEquals(opening.id, changed.document.contours.single().id)
        assertEquals(60.0, changed.document.contours.single().vertices.let { it.maxOf { p -> p.x } - it.minOf { p -> p.x } }, 0.01)
        assertEquals(old.document, changed.undo().document)
    }

    @Test fun lastRoundingCanBeReopenedAndChanged() {
        val history = DrawingHistory(DrawingDocument(base = base))
        val created = FormEditing(history, base, true, emptyList())
        val old = created.apply(created.initial(FormKind.Round).copy(first = "40"))
        val arc = old.document.base!!.vertices
        val point = arc[2]
        val (edit, input) = requireNotNull(existingRoundingEditor(old, true, emptyList(), point, 0.1))
        assertEquals(40.0, input.first.toDouble(), 0.01)
        val changed = edit.apply(input.copy(first = "60"))
        assertEquals(old.document, changed.undo().document)
        assertEquals(1, changed.document.formHistory.size)
        assertNotEquals(old.document.base, changed.document.base)
    }

    @Test fun cornerFormsRestoreBothMeasurements() {
        for (kind in listOf(FormKind.Chamfer, FormKind.Notch, FormKind.Extension)) {
            val history = DrawingHistory(DrawingDocument(base = base))
            val editor = FormEditing(history, base, true, emptyList())
            val old = editor.apply(editor.initial(kind).copy(first = "40", second = "60"))
            val points = old.document.base!!.vertices
            val point = (points[0] + points[1]) * 0.5
            val (edit, input) = requireNotNull(existingRoundingEditor(old, true, emptyList(), point, 0.1))
            assertEquals(kind, input.kind)
            assertEquals(40.0, input.first.toDouble(), 0.01)
            assertEquals(60.0, input.second.toDouble(), 0.01)
            assertEquals(old.document, edit.apply(input.copy(first = "30")).undo().document)
        }
    }

    @Test fun levelRetainsIdAndCoordinatesOnHeightChange() {
        val level = DrawingLevel(base.vertices[0], base.vertices[2], 15.0)
        val history = DrawingHistory(DrawingDocument(base = base, levels = listOf(level)))
        val (edit, input) = requireNotNull(existingLevelEditor(history, base, level, true, emptyList()))
        val next = edit.apply(input.copy(first = "30"))
        assertEquals(level.copy(heightCm = 30.0), next.document.levels.single())
        assertEquals(history.document, next.undo().document)
    }
}
