package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.*

class NewFormSelectionTest {
    private val base = DrawingContour(
        vertices = DrawingForms.rectangle(400.0, 300.0), closed = true, fixedGeometry = true,
        diagonals = listOf(Diagonal(0, 2, 500.0), Diagonal(1, 3, 500.0)),
    )

    @Test fun contourFormsWaitForExplicitAnchorSelection() {
        val history = DrawingHistory(DrawingDocument(base = base))
        val edit = FormEditing(history, base, true, emptyList())
        for (kind in listOf(FormKind.Round, FormKind.Chamfer, FormKind.Arc, FormKind.Level)) {
            val input = edit.newInput(kind)
            assertFalse(edit.hasRequiredAnchors(input))
            assertSame(history, edit.apply(input))
        }
        val level = edit.newInput(FormKind.Level).withStartVertex(0)
        assertFalse(edit.hasRequiredAnchors(level))
        assertTrue(edit.hasRequiredAnchors(level.copy(end = 2)))
    }

    @Test fun chamferDropsOnlyDiagonalsFromTheReplacedVertexAndUndoRestoresThem() {
        val history = DrawingHistory(DrawingDocument(base = base))
        val edit = FormEditing(history, base, true, emptyList())
        val changed = edit.apply(edit.newInput(FormKind.Chamfer).withStartVertex(0))
        assertEquals(listOf(Diagonal(2, 4, 500.0)), changed.document.base!!.diagonals)
        assertEquals(base.diagonals, changed.undo().document.base!!.diagonals)
    }

    @Test fun createdWallArcReopensWithItsSignedSagitta() {
        val history = DrawingHistory(DrawingDocument(base = base))
        val edit = FormEditing(history, base, true, emptyList())
        val changed = edit.apply(edit.newInput(FormKind.Arc).withStartVertex(0).copy(first = "-24"))
        val midpoint = changed.document.base!!.vertices[8]
        val (reopened, input) = requireNotNull(existingContourLineEditor(changed, true, emptyList(), midpoint, 0.1))
        assertEquals(FormKind.Arc, input.kind)
        assertEquals(0, input.index)
        assertEquals(-24.0, input.first.toDouble(), 0.01)
        assertEquals(changed.document, reopened.apply(input.copy(first = "-32")).undo().document)
    }
}
