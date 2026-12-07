package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.DrawingForms

class VertexEditorSelectionTest {
    private val contour = DrawingContour(vertices = DrawingForms.rectangle(100.0, 80.0), closed = true)

    @Test fun actionsFollowTheAngleCurrentlyShownByTheEditor() {
        assertEquals(2, drawingVertexEditorIndex(contour, 0, MeasureSelection(MeasureMode.Angle, 2)))
        assertNull(drawingVertexEditorIndex(contour, 0, MeasureSelection(MeasureMode.Side, 2)))
        assertNull(drawingVertexEditorIndex(contour, 0, MeasureSelection(MeasureMode.Diagonal, 0, 2)))
    }

    @Test fun arcJointHasVertexActionsWithoutAnAngleMeasurement() {
        val editor = FormEditing(DrawingHistory(DrawingDocument(base = contour)), contour, true, emptyList())
        val rounded = editor.apply(editor.initial(FormKind.Round, vertex = 0).copy(first = "15")).document.base!!
        val joint = rounded.curves.single().from
        val sample = joint + 1
        assertFalse(rounded.isCorner(joint))
        assertEquals(joint, drawingVertexEditorIndex(rounded, joint, null))
        assertNotNull(drawingDiagonalStart(rounded, joint, blocked = false))
        assertNull(drawingVertexEditorIndex(rounded, sample, null))
    }
}
