package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.DrawingForms

class FormHighlightTest {
    @Test fun historicalArcHighlightsTheWholeMatchedSpanOnTheCurrentContour() {
        val rectangle = DrawingContour(vertices = DrawingForms.rectangle(100.0, 80.0), closed = true, fixedGeometry = true)
        val editor = FormEditing(DrawingHistory(DrawingDocument(base = rectangle)), rectangle, true, emptyList())
        val arc = editor.apply(editor.initial(FormKind.Arc, edge = 0).copy(first = "5"))
        val arcContour = arc.document.base!!
        val corner = arcContour.vertices.indexOf(rectangle.vertices[2])
        val later = FormEditing(arc, arcContour, true, emptyList())
        val changed = later.apply(later.initial(FormKind.Chamfer, vertex = corner).copy(first = "10", second = "10"))
        val outline = changed.document.base!!
        val arcMidpoint = curveDimensions(outline).single().anchor
        val (selected, input) = requireNotNull(existingContourLineEditor(changed, true, emptyList(), arcMidpoint, 0.1))
        assertEquals(FormKind.Arc, input.kind)
        assertEquals(outline.curves.single().let { (it.from..it.to).toList() }, selected.openedLine)
    }

    @Test fun aWrappingArcHighlightsItsEndpointAfterTheFinalSample() {
        val rectangle = DrawingContour(vertices = DrawingForms.rectangle(100.0, 80.0), closed = true)
        val editor = FormEditing(DrawingHistory(DrawingDocument(base = rectangle)), rectangle, true, emptyList())
        val input = editor.initial(FormKind.Arc, edge = 3).copy(first = "5")
        val result = editor.apply(input).document.base!!
        assertEquals((3..result.vertices.lastIndex).toList() + 0, editor.previewLine(input, result))
    }
}
