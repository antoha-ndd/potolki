package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.DrawingForms

class FormEditingTest {
    private val room = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true, fixedGeometry = true)
    private val original = DrawingDocument(base = room)
    private fun session(doc: DrawingDocument = original, sources: List<DrawingDocument> = emptyList()) =
        FormEditing(DrawingHistory(doc), requireNotNull(doc.base), true, sources)

    @Test fun changingAnAddedCutoutKeepsItsIdAndUsesOneUndoStep() {
        val edit = session()
        val input = edit.initial(FormKind.Circle)
        val added = edit.apply(input).document.contours.single()
        val updated = edit.apply(input.copy(first = "32,5"))
        val hole = updated.document.contours.single()
        assertTrue(hole.isCutout)
        assertEquals(added.id, hole.id)
        assertEquals(32.5, hole.vertices.maxOf { it.x } - hole.vertices.minOf { it.x }, 1e-8)
        assertEquals(original, updated.undo().document)
    }

    @Test fun newCutoutAvoidsTheOneAlreadyAtTheCentre() {
        val firstEdit = session()
        val next = session(firstEdit.apply(firstEdit.initial(FormKind.RectHole)).document)
        assertEquals(2, next.apply(next.initial(FormKind.Circle)).document.contours.size)
    }

    @Test fun cornerEditsAlwaysUseTheSelectedOriginalVertex() {
        val edit = session()
        val input = edit.initial(FormKind.Chamfer, vertex = 2)
        assertEquals(2, input.index)
        val first = edit.apply(input)
        val second = edit.apply(input.copy(first = "12"))
        assertEquals(5, second.document.base!!.vertices.size)
        assertEquals(first.document.base!!.id, second.document.base!!.id)
        assertEquals(1, second.document.formHistory.size)
        assertEquals(original, second.undo().document)
        assertThrows(IllegalArgumentException::class.java) { edit.apply(input.copy(first = "-1")) }
    }

    @Test fun allFormsProduceAnInitialEditWithASuitableSource() {
        val source = DrawingDocument(base = room.copy(vertices = DrawingForms.rectangle(40.0, 30.0)))
        val edit = session(sources = listOf(source))
        for (kind in FormKind.entries) {
            assertTrue(kind.title, edit.apply(edit.initial(kind)).canUndo)
        }
    }

    @Test fun missingSourceLeavesTheOriginalAvailable() {
        val edit = session()
        assertThrows(IllegalArgumentException::class.java) { edit.apply(edit.initial(FormKind.PolygonHole)) }
        assertSame(original, edit.origin.document)
    }
}
