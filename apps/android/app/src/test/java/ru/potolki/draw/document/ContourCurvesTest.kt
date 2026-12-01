package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.carryCurveSegments
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.geometry.measureCurve
import ru.potolki.draw.geometry.Vec2
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class ContourCurvesTest {
    @Test fun `ellipse metrics survive rotation translation and reordering`() {
        val points = DrawingForms.ellipse(400.0, 150.0, 15)
        val contour = DrawingContour(vertices = points, closed = true, curvedEdges = points.indices.toSet())
        val angle = 0.713
        val transformed = points.map { p ->
            Vec2(p.x * cos(angle) - p.y * sin(angle) + 3250, p.x * sin(angle) + p.y * cos(angle) - 4900)
        }
        val reordered = (transformed.drop(5) + transformed.take(5)).reversed()
        val rotated = contour.copy(vertices = reordered)
        assertEquals(PI * 200 * 75, rotated.areaCm2, 1e-7)
        assertEquals(contour.perimeterCm, rotated.perimeterCm, 1e-7)
    }

    @Test fun `altered ellipse falls back to its sampled polyline`() {
        val points = DrawingForms.ellipse(400.0, 150.0).toMutableList()
        points[10] += Vec2(0.0, 5.0)
        val contour = DrawingContour(vertices = points, closed = true, curvedEdges = points.indices.toSet())
        assertEquals(0.0, measureCurve(points, closed = true).signedAreaCorrection, 0.0)
        assertEquals(contour.sides.sumOf { it.computedCm }, contour.perimeterCm, 1e-9)
    }

    @Test fun `ellipse has one closed curve and no labelled vertices`() {
        val points = DrawingForms.ellipse(400.0, 300.0)
        val contour = DrawingContour(vertices = points, closed = true, curvedEdges = points.indices.toSet())
        assertEquals(0, points.indices.count(contour::isConstructionVertex))
        assertEquals(0, points.indices.count(contour::isCorner))
        assertEquals(emptyList<String>(), contour.objectWalls().map { it.label })
        assertEquals(PI * 200 * 150, contour.areaCm2, 1e-7)
        val dense = DrawingForms.ellipse(400.0, 300.0, 96)
        assertEquals(contour.perimeterCm, contour.copy(vertices = dense, curvedEdges = dense.indices.toSet()).perimeterCm, 1e-7)
    }

    @Test fun `closing arc survives vertex renumbering and remains one curve`() {
        val points = DrawingForms.rectangle(400.0, 300.0)
        val bent = DrawingForms.bendWall(points, 3, 20.0)
        val edges = (3..bent.lastIndex).toSet()
        val shifted = bent.drop(5) + bent.take(5)
        val carried = carryCurveSegments(bent, edges, shifted)
        assertEquals(edges.size, carried.size)
        val before = DrawingContour(vertices = bent, closed = true, curvedEdges = edges)
        val after = before.copy(vertices = shifted, curvedEdges = carried)
        assertEquals(4, shifted.indices.count(after::isConstructionVertex))
        assertEquals(listOf("A", "B", "C", "D"), after.constructionVertexNames.values.toList())
        assertEquals(listOf("A–B", "B–C", "C–D"), after.objectWalls().map { it.label })
        assertEquals(before.curves.single().computedCm, after.curves.single().computedCm, 1e-9)
    }

    @Test fun `wall arc metrics are independent of tessellation and respect inward or outward bend`() {
        val rectangle = DrawingForms.rectangle(400.0, 300.0)
        val radius = (200.0 * 200 + 80.0 * 80) / (2 * 80.0)
        val sweep = 4 * atan2(80.0, 200.0)
        val capArea = radius * radius * (sweep - sin(sweep)) / 2
        for (segments in listOf(8, 40)) for (sign in listOf(1, -1)) {
            val points = DrawingForms.bendWall(rectangle, 0, sign * 80.0, segments)
            val contour = DrawingContour(vertices = points, closed = true, curvedEdges = (0 until segments).toSet())
            assertEquals(radius * sweep, contour.curves.single().computedCm, 1e-7)
            assertEquals(1000 + radius * sweep, contour.perimeterCm, 1e-7)
            assertEquals(120_000 - sign * capArea, contour.areaCm2, 1e-7)
        }
    }

    @Test fun `major arc keeps its full sweep and reverses the signed area correction`() {
        val points = DrawingForms.wallArc(Vec2(0.0, 0.0), Vec2(200.0, 0.0), 200.0, 16)
        val metrics = measureCurve(points, closed = false)
        val reversed = measureCurve(points.reversed(), closed = false)
        assertEquals(125 * 4 * atan2(200.0, 100.0), metrics.length, 1e-7)
        assertEquals(metrics.length, reversed.length, 1e-7)
        assertEquals(metrics.signedAreaCorrection, -reversed.signedAreaCorrection, 1e-7)
    }
}
