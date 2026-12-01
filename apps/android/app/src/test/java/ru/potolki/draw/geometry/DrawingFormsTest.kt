package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.DrawingForms.CornerOperation
import kotlin.math.PI

class DrawingFormsTest {
    private val tolerance = 1e-6
    private val rectangle = DrawingForms.rectangle(120.0, 100.0)
    private val concave = listOf(
        Vec2(0.0, 0.0), Vec2(200.0, 0.0), Vec2(200.0, 100.0),
        Vec2(100.0, 100.0), Vec2(100.0, 200.0), Vec2(0.0, 200.0)
    )

    @Test
    fun `anti lens uses equal wall capture and chord depth in either winding`() {
        val result = DrawingForms.antiLens(concave, 3, 50.0, 10.0)
        val start = Vec2(150.0, 100.0)
        val end = Vec2(100.0, 150.0)
        val midpoint = result[19]
        assertEquals(start, result[3])
        assertEquals(end, result[35])
        assertEquals(10.0, midpoint.dist((start + end) * 0.5), tolerance)
        assertTrue(midpoint.dist(concave[3]) < ((start + end) * 0.5).dist(concave[3]))
        val reversed = DrawingForms.antiLens(concave.reversed(), 2, 50.0, 10.0).reversed()
        result.zip(reversed).forEach { (a, b) -> assertEquals(0.0, a.dist(b), tolerance) }
    }

    @Test
    fun `anti lens rejects incompatible dimensions and flat joints`() {
        assertThrows(IllegalArgumentException::class.java) { DrawingForms.antiLens(concave, 3, 100.0, 10.0) }
        assertThrows(IllegalArgumentException::class.java) { DrawingForms.antiLens(concave, 3, 50.0, 40.0) }
        // A straight run of three points has no corner to compensate.
        val flat = listOf(Vec2(0.0, 0.0), Vec2(100.0, 0.0), Vec2(200.0, 0.0), Vec2(100.0, 50.0))
        assertThrows(IllegalArgumentException::class.java) { DrawingForms.antiLens(flat, 0, 40.0, 10.0) }
    }

    @Test
    fun `anti lens applies to an ordinary rectangle corner and cuts the corner away`() {
        // EasyCeiling offers the form on every rectangle corner, not only re-entrant ones.
        val before = ContourSolver.polygonArea(rectangle)
        val result = DrawingForms.antiLens(rectangle, 0, 40.0, 10.0)
        val start = Vec2(0.0, 40.0)
        val end = Vec2(40.0, 0.0)
        assertEquals(start, result[0])
        assertEquals(1, result.count { it == end })
        // The arc bulges toward the removed corner, so the corner is cut and the joint rounded.
        assertTrue(ContourSolver.polygonArea(result) < before)
        // Every sample stays inside the rectangle, so the outline remains a simple polygon.
        assertTrue(result.all { it.x >= -1e-9 && it.y >= -1e-9 })
        assertFalse(ContourSolver.isSelfIntersecting(result))
    }

    @Test
    fun `anti lens on a rectangle keeps its winding and stays simple`() {
        for (index in rectangle.indices) {
            val result = DrawingForms.antiLens(rectangle, index, 30.0, 8.0)
            assertFalse(ContourSolver.isSelfIntersecting(result))
            val signed = result.indices.sumOf { i ->
                result[i].cross(result[(i + 1) % result.size])
            }
            assertTrue("обход должен сохраниться на вершине $index", signed > 0)
        }
    }

    @Test
    fun `templates have the requested dimensions and no duplicate closing point`() {
        assertEquals(12_000.0, ContourSolver.polygonArea(rectangle), tolerance)

        val ellipse = DrawingForms.ellipse(120.0, 60.0)
        assertEquals(120.0, ellipse.maxOf { it.x } - ellipse.minOf { it.x }, tolerance)
        assertEquals(60.0, ellipse.maxOf { it.y } - ellipse.minOf { it.y }, tolerance)
        assertEquals(PI * 60.0 * 30.0, ContourSolver.polygonArea(ellipse), 17.0)

        for (count in listOf(3, 4, 5, 16)) {
            val polygon = DrawingForms.regularPolygon(count, 70.0)
            assertEquals(count, polygon.size)
            polygon.indices.forEach { i ->
                assertEquals(70.0, polygon[i].dist(polygon[(i + 1) % count]), tolerance)
            }
        }
    }

    @Test
    fun `unequal chamfer offsets follow the two adjoining walls`() {
        val beveled = DrawingForms.editCorner(rectangle, 0, CornerOperation.CHAMFER, 20.0, 30.0)
        assertEquals(listOf(Vec2(0.0, 20.0), Vec2(30.0, 0.0)) + rectangle.drop(1), beveled)
        assertEquals(11_700.0, ContourSolver.polygonArea(beveled), tolerance)

        val beveledReflex = DrawingForms.editCorner(concave, 3, CornerOperation.CHAMFER, 20.0, 30.0)
        assertEquals(listOf(Vec2(120.0, 100.0), Vec2(100.0, 130.0)), beveledReflex.subList(3, 5))
        assertEquals(30_300.0, ContourSolver.polygonArea(beveledReflex), tolerance)
    }

    @Test
    fun `rounding produces a tangent circular fillet for convex and reflex corners`() {
        val rounded = DrawingForms.editCorner(rectangle, 0, CornerOperation.ROUND, 20.0)
        val convexArc = rounded.dropLast(rectangle.size - 1)
        assertPoint(Vec2(0.0, 20.0), convexArc.first())
        assertPoint(Vec2(20.0, 0.0), convexArc.last())
        convexArc.forEach { assertEquals(20.0, it.dist(Vec2(20.0, 20.0)), tolerance) }

        val roundedReflex = DrawingForms.editCorner(concave, 3, CornerOperation.ROUND, 20.0)
        val reflexArc = roundedReflex.drop(3).dropLast(2)
        assertPoint(Vec2(120.0, 100.0), reflexArc.first())
        assertPoint(Vec2(100.0, 120.0), reflexArc.last())
        reflexArc.forEach { assertEquals(20.0, it.dist(Vec2(120.0, 120.0)), tolerance) }
    }

    @Test
    fun `notches remove area and extensions add area independent of winding`() {
        for ((contour, index) in listOf(rectangle to 0, concave to 3)) {
            val area = ContourSolver.polygonArea(contour)
            val notch = DrawingForms.editCorner(contour, index, CornerOperation.NOTCH, 20.0, 30.0)
            val extension = DrawingForms.editCorner(contour, index, CornerOperation.EXTENSION, 20.0, 30.0)
            assertTrue(ContourSolver.polygonArea(notch) < area)
            assertTrue(ContourSolver.polygonArea(extension) > area)

            val reversed = contour.reversed()
            for (operation in CornerOperation.entries) {
                val original = DrawingForms.editCorner(contour, index, operation, 20.0, 30.0)
                val mirrored = DrawingForms.editCorner(reversed, reversed.lastIndex - index, operation, 30.0, 20.0)
                if (operation != CornerOperation.ROUND) {
                    assertEquals(original, mirrored.reversed())
                } else {
                    val reversedRound = DrawingForms.editCorner(reversed, reversed.lastIndex - index, operation, 20.0)
                    reversedRound.reversed().zip(original).forEach { (a, b) -> assertPoint(a, b) }
                    assertEquals(original.size, reversedRound.size)
                }
            }
        }
    }

    @Test
    fun `sagitta defines minor major and mirrored circular arcs`() {
        val start = Vec2(0.0, 0.0)
        val end = Vec2(100.0, 0.0)
        for (height in listOf(0.00001, 25.0, 50.0, 100.0, -25.0)) {
            val arc = DrawingForms.wallArc(start, end, height)
            val center = Vec2(50.0, (height * height - 2_500.0) / (2.0 * height))
            assertEquals(start, arc.first())
            assertEquals(end, arc.last())
            assertPoint(Vec2(50.0, height), arc[arc.size / 2])
            arc.forEach { assertEquals(start.dist(center), it.dist(center), tolerance) }
            val reverse = DrawingForms.wallArc(end, start, -height)
            reverse.reversed().zip(arc).forEach { (a, b) -> assertPoint(a, b) }
        }
        assertTrue(DrawingForms.wallArc(start, end, 100.0).any { it.x < 0.0 || it.x > 100.0 })
        assertEquals(listOf(start, end), DrawingForms.wallArc(start, end, 0.0))
    }

    @Test
    fun `wall arcs preserve vertices including on closing wall`() {
        val bent = DrawingForms.bendWall(rectangle, rectangle.lastIndex, -25.0)
        assertEquals(rectangle, bent.take(rectangle.size))
        assertEquals(rectangle.size + 15, bent.size)
        assertPoint(Vec2(-25.0, 50.0), bent[rectangle.size + 7])
        assertTrue(ContourSolver.polygonArea(bent) > ContourSolver.polygonArea(rectangle))
    }

    @Test
    fun `invalid sizes and contours are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { DrawingForms.ellipse(0.0, 10.0) }
        assertThrows(IllegalArgumentException::class.java) { DrawingForms.regularPolygon(2, 10.0) }
        assertThrows(IllegalArgumentException::class.java) {
            DrawingForms.editCorner(rectangle, 0, CornerOperation.ROUND, 120.0)
        }
        assertThrows(IllegalArgumentException::class.java) { DrawingForms.bendWall(rectangle, 0, 100.0) }
        assertThrows(IllegalArgumentException::class.java) { DrawingForms.bendWall(rectangle, 0, 105.0) }
        assertThrows(IllegalArgumentException::class.java) {
            DrawingForms.wallArc(rectangle[0], rectangle[0], 25.0)
        }
    }

    private fun assertPoint(expected: Vec2, actual: Vec2) {
        assertEquals(expected.x, actual.x, tolerance)
        assertEquals(expected.y, actual.y, tolerance)
    }
}
