package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.geometry.Vec2

class DrawingTemplatePanelTest {
    @Test fun rectangularTemplateUsesMeasuredDimensionsAndRightAngles() {
        val contour = buildDrawingTemplate(DrawingTemplateKind.Rectangle, "100,5", "80")
        assertEquals(Vec2(100.5, 80.0), contour.vertices[2])
        assertEquals(listOf(100.5, 80.0, 100.5, 80.0), contour.measuredSides.values.toList())
        assertEquals(List(4) { 90.0 }, contour.measuredAngles.values.toList())
        assertTrue(contour.fixedGeometry)
    }

    @Test fun circleAndEllipseUseCurvedBoundaries() {
        for (kind in listOf(DrawingTemplateKind.Circle, DrawingTemplateKind.Ellipse)) {
            val contour = buildDrawingTemplate(kind, "100", "80")
            assertEquals(contour.vertices.indices.toSet(), contour.curvedEdges)
            assertTrue(contour.closed)
        }
    }

    @Test fun aShapeByMeasurementsStartsWithUnmeasuredSides() {
        val contour = buildDrawingTemplate(DrawingTemplateKind.ByMeasurements, "6", "")
        assertEquals(6, contour.vertices.size)
        assertTrue(contour.measuredSides.isEmpty())
        assertFalse(contour.fixedGeometry)
        assertThrows(IllegalArgumentException::class.java) {
            buildDrawingTemplate(DrawingTemplateKind.ByMeasurements, "37", "")
        }
    }
}
