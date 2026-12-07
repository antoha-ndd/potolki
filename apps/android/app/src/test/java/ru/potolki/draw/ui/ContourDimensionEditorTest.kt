package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.DrawingForms

class ContourDimensionEditorTest {
    @Test fun roundingDimensionOpensItsEditorAfterAnotherFormIsAdded() {
        val rectangle = DrawingContour(vertices = DrawingForms.rectangle(100.0, 80.0), closed = true, fixedGeometry = true)
        val editor = FormEditing(DrawingHistory(DrawingDocument(base = rectangle)), rectangle, true, emptyList())
        val rounded = editor.apply(editor.initial(FormKind.Round, vertex = 0).copy(first = "10"))
        val rounding = rounded.document.base!!
        val opposite = rounding.vertices.indexOf(rectangle.vertices[2])
        val laterEditor = FormEditing(rounded, rounding, true, emptyList())
        val chamfered = laterEditor.apply(laterEditor.initial(FormKind.Chamfer, vertex = opposite).copy(first = "12", second = "14"))
        val current = chamfered.document.base!!
        val anchor = curveDimensions(current).single().anchor

        val (form, input) = requireNotNull(existingContourLineEditor(chamfered, true, emptyList(), anchor, 0.1))
        assertEquals(FormKind.Round, input.kind)
        assertEquals("10", input.first)
        assertEquals(chamfered.document.formHistory.first(), form.editedContour)
        val updated = form.apply(input.copy(first = "15"))
        assertEquals(listOf("Срез", "Скругление"), updated.document.formHistory.map { it.name })
        assertEquals(15.0, curveDimensions(updated.document.base!!).single().radiusCm!!, 1e-6)
        assertTrue(updated.document.base!!.vertices.containsAll(listOf(current.vertices[14], current.vertices[15])))
        assertEquals(chamfered.document, updated.undo().document)
    }
}
