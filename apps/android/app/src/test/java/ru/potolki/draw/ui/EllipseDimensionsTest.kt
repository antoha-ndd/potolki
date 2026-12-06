package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.DrawingForms

class EllipseDimensionsTest {
    @Test fun resizesEllipseAroundItsCenter() {
        val points = DrawingForms.ellipse(200.0, 100.0)
        val contour = DrawingContour(vertices = points, closed = true, fixedGeometry = true, curvedEdges = points.indices.toSet())
        assertEquals(200.0, ellipseDimensions(contour)!!.first, 1e-6)
        val changed = resizeEllipse(contour, 300.0, 120.0)!!
        val dimensions = ellipseDimensions(changed)!!
        assertEquals(300.0, dimensions.first, 1e-6)
        assertEquals(120.0, dimensions.second, 1e-6)
        assertEquals(100.0, (changed.vertices.maxOf { it.x } + changed.vertices.minOf { it.x }) / 2, 1e-6)
        assertEquals(changed.vertices.size, changed.measuredSides.size)
    }

    @Test fun rejectsInvalidSizesAndNonEllipses() {
        val points = DrawingForms.rectangle(200.0, 100.0)
        val contour = DrawingContour(vertices = points, closed = true, curvedEdges = points.indices.toSet())
        assertNull(ellipseDimensions(contour))
        assertNull(resizeEllipse(contour, -1.0, 100.0))
    }
}
