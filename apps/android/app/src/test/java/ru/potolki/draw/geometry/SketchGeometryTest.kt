package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class SketchGeometryTest {
    private val roughRoom = listOf(
        Vec2(0.0, 0.0), Vec2(44.0, 0.0), Vec2(38.0, 22.0),
        Vec2(27.0, 17.0), Vec2(22.0, 44.0), Vec2(-2.0, 36.0)
    )

    @Test
    fun `lengths can scale a rough sketch progressively`() {
        val preview = SketchGeometry.solve(roughRoom)
        assertEquals(roughRoom, preview.vertices)
        assertEquals(9, preview.remainingDegreesOfFreedom)

        val scaled = SketchGeometry.solve(roughRoom, sides = mapOf(0 to 400.0))
        assertNull(scaled.problem)
        assertEquals(8, scaled.remainingDegreesOfFreedom)
        assertEquals(400.0, scaled.vertices[0].dist(scaled.vertices[1]), 1e-6)
        assertEquals(preview.interiorAnglesDeg[3], scaled.interiorAnglesDeg[3], 1e-6)
        assertEquals(1, scaled.residuals.size)
    }

    @Test
    fun `arbitrary diagonals recover a concave room`() {
        val fitted = SketchGeometry.solve(
            roughRoom,
            sides = listOf(400.0, 200.0, 150.0, 200.0, 250.0, 400.0).withIndex()
                .associate { it.index to it.value },
            diagonals = listOf(
                Diagonal(3, 1, 250.0),
                Diagonal(3, 5, hypot(250.0, 200.0)),
                Diagonal(1, 5, hypot(400.0, 400.0))
            )
        )

        assertNull(fitted.problem)
        assertFalse(fitted.selfIntersecting)
        assertEquals(0, fitted.remainingDegreesOfFreedom)
        assertEquals(130_000.0, fitted.areaCm2, 0.1)
        assertEquals(1_600.0, fitted.perimeterCm, 0.001)
        assertEquals(270.0, fitted.interiorAnglesDeg[3], 0.001)
        assertTrue(fitted.maxResidualCm < 0.001)
    }

    @Test
    fun `fan diagonals from the tablet fixture preserve the concave branch`() {
        val sketch = listOf(
            Vec2(0.0, 0.0), Vec2(660.0, 0.0), Vec2(660.0, -240.0),
            Vec2(410.0, -240.0), Vec2(410.0, -440.0), Vec2(0.0, -440.0)
        )
        val result = SketchGeometry.solve(
            sketch,
            sides = listOf(400.0, 200.0, 150.0, 200.0, 250.0, 400.0).withIndex().associate { it.index to it.value },
            diagonals = listOf(Diagonal(0, 2, 447.3), Diagonal(0, 3, 320.2), Diagonal(0, 4, 471.7))
        )
        assertNull(result.problem)
        assertFalse(result.selfIntersecting)
        assertEquals(0, result.remainingDegreesOfFreedom)
        assertEquals(130_000.0, result.areaCm2, 150.0)
        assertEquals(1_600.0, result.perimeterCm, 0.01)
        assertEquals(270.0, result.interiorAnglesDeg[3], 0.2)
    }

    @Test
    fun `reflex angle is fitted in either winding`() {
        for (orientation in listOf(1.0, -1.0)) {
            val sketch = roughRoom.map { Vec2(100.0 - it.y * orientation, 50.0 + it.x) }
            val fitted = SketchGeometry.solve(
                sketch,
                sides = mapOf(0 to 400.0),
                angles = mapOf(1 to 90.0, 3 to 270.0)
            )

            assertNull(fitted.problem)
            assertEquals(sketch.first(), fitted.vertices.first())
            assertEquals(100.0, fitted.vertices[1].x, 1e-6)
            assertEquals(450.0, fitted.vertices[1].y, 1e-6)
            assertTrue((fitted.vertices[2].x - 100.0) * orientation < 0.0)
            assertEquals(6, fitted.remainingDegreesOfFreedom)
            assertEquals(90.0, fitted.interiorAnglesDeg[1], 0.001)
            assertEquals(270.0, fitted.interiorAnglesDeg[3], 0.001)
            assertTrue(fitted.maxResidualDeg < 0.001)
        }
    }

    @Test
    fun `angle only measurements preserve unspecified scale freedom`() {
        val fitted = SketchGeometry.solve(
            listOf(Vec2(0.0, 0.0), Vec2(300.0, 0.0), Vec2(310.0, 200.0), Vec2(0.0, 230.0)),
            angles = (0..3).associateWith { 90.0 }
        )

        assertNull(fitted.problem)
        assertTrue(fitted.maxResidualDeg < 0.001)
        // The fourth angle duplicates information from the first three and the angle sum.
        assertEquals(2, fitted.remainingDegreesOfFreedom)
    }

    @Test
    fun `measured reflex angle can correct a convex corner in the sketch`() {
        val sketch = listOf(Vec2(0.0, 0.0), Vec2(4.0, 0.0), Vec2(4.0, 4.0), Vec2(0.0, 3.0))
        val preview = SketchGeometry.solve(sketch)
        val fitted = SketchGeometry.solve(sketch, angles = mapOf(2 to 210.0))

        assertTrue(preview.interiorAnglesDeg[2] < 180.0)
        assertNull(fitted.problem)
        assertFalse(fitted.selfIntersecting)
        assertEquals(210.0, fitted.interiorAnglesDeg[2], 0.001)
    }

    @Test
    fun `conflicting measurements report the fitted length and angle errors`() {
        val sketch = listOf(Vec2(0.0, 0.0), Vec2(3.0, 0.0), Vec2(3.0, 4.0))
        val fitted = SketchGeometry.solve(
            sketch,
            sides = mapOf(0 to 300.0, 1 to 400.0, 2 to 500.0),
            angles = mapOf(1 to 110.0)
        )

        assertNull(fitted.problem)
        assertFalse(fitted.selfIntersecting)
        assertEquals(0, fitted.remainingDegreesOfFreedom)
        assertTrue(fitted.maxResidualDeg > SketchGeometry.TOLERANCE_DEG)
        assertTrue(fitted.maxResidualCm > SketchGeometry.TOLERANCE_CM)
        val angle = fitted.angleResiduals.single()
        assertEquals(fitted.interiorAnglesDeg[1], angle.computedDeg, 1e-8)
        assertEquals(angle.computedDeg - 110.0, angle.deltaDeg, 1e-8)
        assertEquals(abs(angle.deltaDeg), fitted.maxResidualDeg, 1e-8)
        for (residual in fitted.residuals) {
            assertEquals(fitted.vertices[residual.fromVertex].dist(fitted.vertices[residual.toVertex]), residual.computedCm, 1e-8)
        }
    }

    @Test
    fun `touching the inside of another side is invalid`() {
        val result = SketchGeometry.solve(listOf(
            Vec2(0.0, 0.0), Vec2(4.0, 0.0), Vec2(4.0, 4.0), Vec2(2.0, 0.0), Vec2(0.0, 4.0)
        ))

        assertTrue(result.selfIntersecting)
        assertNotNull(result.problem)
    }
}
