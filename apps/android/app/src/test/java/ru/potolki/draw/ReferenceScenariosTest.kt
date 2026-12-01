package ru.potolki.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.ContourSolver
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.SketchGeometry
import ru.potolki.draw.geometry.Vec2
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Numbers that were observed on the tablet, either in EasyCeiling Mobile 3.4.0 or in this editor,
 * and confirmed by hand calculation. They are repeated here so a later change cannot silently
 * move a value the shop already relies on.
 */
class ReferenceScenariosTest {

    /** EasyCeiling and this editor both show 12 m² and 14 m for this room. */
    @Test
    fun `rectangle 400 by 300 with one diagonal`() {
        val contour = DrawingContour(
            vertices = DrawingForms.rectangle(400.0, 300.0),
            closed = true,
            measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0),
            diagonals = listOf(Diagonal(0, 2, 500.0)),
        )
        assertEquals(12.00, contour.areaCm2 / 10_000.0, 0.005)
        assertEquals(14.00, contour.perimeterCm / 100.0, 0.005)
        assertEquals(4, contour.vertices.indices.count(contour::isCorner))
        assertEquals(4, contour.angles.count { kotlin.math.abs((it.computedDeg ?: 0.0) - 90.0) < 1e-6 })
    }

    /** The tablet's Г-shaped room: six sides and the three fan diagonals that close every triangle. */
    @Test
    fun `l shaped room with fan diagonals keeps 13 square metres and a 16 metre perimeter`() {
        val sketch = listOf(
            Vec2(0.0, 0.0), Vec2(660.0, 0.0), Vec2(660.0, -240.0),
            Vec2(410.0, -240.0), Vec2(410.0, -440.0), Vec2(0.0, -440.0),
        )
        val fitted = SketchGeometry.solve(
            sketch,
            sides = listOf(400.0, 200.0, 150.0, 200.0, 250.0, 400.0).withIndex().associate { it.index to it.value },
            diagonals = listOf(Diagonal(0, 2, 447.3), Diagonal(0, 3, 320.2), Diagonal(0, 4, 471.7)),
        )
        assertNull(fitted.problem)
        assertEquals(13.0, fitted.areaCm2 / 10_000.0, 0.02)
        assertEquals(16.0, fitted.perimeterCm / 100.0, 0.005)
        assertEquals(0, fitted.remainingDegreesOfFreedom)
    }

    /**
     * Wall arc A–B of the tablet drawing: 400 cm chord and 20 cm sagitta. The editor exported
     * 402,7 cm, matching the closed form below.
     */
    @Test
    fun `wall arc length matches the exported 402 comma 7 centimetres`() {
        val arc = DrawingForms.wallArc(Vec2(0.0, 0.0), Vec2(400.0, 0.0), 20.0, 32)
        val contour = DrawingContour(
            vertices = arc + listOf(Vec2(400.0, -240.0), Vec2(0.0, -440.0), Vec2(410.0, -440.0)),
            closed = true,
            curvedEdges = (0 until arc.lastIndex).toSet(),
        )
        val measured = contour.curves.single().computedCm
        val radius = (200.0 * 200.0 + 20.0 * 20.0) / (2.0 * 20.0)
        val expected = radius * 4.0 * atan2(20.0, 200.0)
        assertEquals(402.7, measured, 0.05)
        assertEquals(expected, measured, 1e-7)
    }

    /**
     * Joints of the tablet drawing read 101,4°. The arc tangent there is tilted away from the
     * chord by half the total sweep, so the straight corner grows by exactly that tilt.
     */
    @Test
    fun `arc to wall joints move the straight corner by the tangent tilt`() {
        val rectangle = DrawingForms.rectangle(400.0, 300.0)
        // The tangent departs from the chord by the half-angle at the circle centre.
        val radius = 20.0 / 2 + 200.0 * 200.0 / (2 * 20.0)
        val tilt = Math.toDegrees(Math.asin(200.0 / radius))
        assertEquals(11.42, tilt, 0.005)

        for (sign in listOf(-1.0, 1.0)) {
            val points = DrawingForms.bendWall(rectangle, 0, sign * 20.0, 32)
            val contour = DrawingContour(vertices = points, closed = true, curvedEdges = (0 until 32).toSet())
            val joints = contour.tangentJoints.values.sorted()
            assertEquals("у дуги два стыка", 2, joints.size)
            // Bulging inward narrows the corner, bulging outward widens it by the same angle.
            val expected = if (joints.first() > 90.0) 90.0 + tilt else 90.0 - tilt
            joints.forEach { assertEquals(expected, it, 1e-6) }
            if (expected > 90.0) {
                // This is the tablet reading: 90° + 11,42° = 101,42°, shown as 101,4°.
                joints.forEach { assertEquals(101.4, it, 0.05) }
            }
        }
    }

    /** AntiLens 50/10 on a 400 × 300 corner: the editor showed 11,9 m² and 13,7 m. */
    @Test
    fun `anti lens on a rectangle corner matches the hand calculation`() {
        val rectangle = DrawingForms.rectangle(400.0, 300.0)
        val result = DrawingForms.antiLens(rectangle, 0, 50.0, 10.0)
        val halfChord = 50.0 * hypot(1.0, 1.0) / 2.0
        val radius = 10.0 / 2 + halfChord * halfChord / (2 * 10.0)
        val sweep = 2 * Math.asin(halfChord / radius)
        val removed = 50.0 * 50.0 / 2 - radius * radius * (sweep - kotlin.math.sin(sweep)) / 2
        val area = ContourSolver.polygonArea(result)
        val perimeter = result.indices.sumOf { result[it].dist(result[(it + 1) % result.size]) }
        assertEquals(11.923, area / 10_000.0, 0.001)
        assertEquals(13.744, perimeter / 100.0, 0.001)
        // The published outline samples the arc, so it differs from the exact segment slightly.
        assertEquals(12.0 - removed / 10_000.0, area / 10_000.0, 1e-3)
    }

    /** An ellipse 400 × 150 shows 4,7 m² and 9,1 m on the tablet. */
    @Test
    fun `ellipse shows the observed area and perimeter`() {
        val points = DrawingForms.ellipse(400.0, 150.0)
        val contour = DrawingContour(vertices = points, closed = true, curvedEdges = points.indices.toSet())
        assertEquals(PI * 200 * 75, contour.areaCm2, 1e-6)
        assertEquals(4.7, contour.areaCm2 / 10_000.0, 0.05)
        assertEquals(9.1, contour.perimeterCm / 100.0, 0.05)
    }

    /** EUROKRAAB on side B–C: 200 cm nominal, 198 cm for production after −2 cm. */
    @Test
    fun `euro kraab correction changes only the production length`() {
        // Side B–C of this rectangle is the 200 cm wall from the tablet drawing.
        val contour = DrawingContour(vertices = DrawingForms.rectangle(400.0, 200.0), closed = true)
        val mark = ru.potolki.draw.document.EuroKraabMark(contour.id, 1, 2, compensationCm = -2.0)
        val application = requireNotNull(contour.euroKraabApplications(listOf(mark)).singleOrNull())
        assertEquals(200.0, application.nominalCm, 1e-9)
        assertEquals(198.0, application.productionCm, 1e-9)
        assertEquals("контур помещения не должен меняться", 1200.0, contour.perimeterCm, 1e-9)
    }
}
