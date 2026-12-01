package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CeilingUnionTest {
    @Test
    fun `overlapping rectangles lose the internal edges`() {
        val a = rectangle(0, 0, 4, 3)
        val b = rectangle(2, 1, 6, 4)
        val expected = polygon(0, 0, 4, 0, 4, 1, 6, 1, 6, 4, 2, 4, 2, 3, 0, 3)
        assertEquals(expected, CeilingUnion.combine(a, b.asReversed()))
        assertEquals(expected, CeilingUnion.combine(b, a.asReversed()))
    }

    @Test
    fun `convex polygons can cross along oblique sides without containing vertices`() {
        val square = rectangle(-2, -2, 2, 2)
        val diamond = polygon(-3, 0, 0, -3, 3, 0, 0, 3)
        val result = CeilingUnion.combine(square, diamond)
        assertEquals(16, result.size)
        assertEquals(20.0, area(result), 1e-9)
    }

    @Test
    fun `a partial shared wall split into segments disappears from a concave result`() {
        val a = polygon(0, 0, 4, 0, 4, 2, 4, 5, 0, 5)
        val b = rectangle(4, 1, 6, 4)
        assertEquals(
            polygon(0, 0, 4, 0, 4, 1, 6, 1, 6, 4, 4, 4, 4, 5, 0, 5),
            CeilingUnion.combine(a, b.asReversed())
        )
    }

    @Test
    fun `oblique shared wall makes one rectangle`() {
        val a = polygon(0, 0, 5, 0, 5, 5)
        val b = polygon(0, 0, 5, 5, 0, 5)
        assertEquals(rectangle(0, 0, 5, 5), CeilingUnion.combine(a, b))
    }

    @Test
    fun `same-direction collinear overlaps are neither cut out nor duplicated`() {
        val a = rectangle(0, 0, 4, 3)
        val b = rectangle(2, 0, 6, 3)
        assertEquals(rectangle(0, 0, 6, 3), CeilingUnion.combine(a, b))
    }

    @Test
    fun `concave outlines with overlapping interiors keep their visible concavities`() {
        val a = polygon(0, 0, 5, 0, 5, 2, 2, 2, 2, 5, 0, 5)
        val b = polygon(1, 1, 4, 1, 4, 4, 6, 4, 6, 6, 1, 6)
        assertEquals(
            polygon(0, 0, 5, 0, 5, 2, 4, 2, 4, 4, 6, 4, 6, 6, 1, 6, 1, 5, 0, 5),
            CeilingUnion.combine(a, b)
        )
    }

    @Test
    fun `contained and identical outlines leave just the outer contour`() {
        val outer = rectangle(0, 0, 8, 8)
        assertEquals(outer, CeilingUnion.combine(outer.asReversed(), rectangle(2, 2, 5, 5)))
        assertEquals(outer, CeilingUnion.combine(rectangle(0, 2, 5, 5), outer))
        assertEquals(outer, CeilingUnion.combine(outer, outer.asReversed() + outer.last()))
    }

    @Test
    fun `disjoint and point-only unions are rejected with different problems`() {
        val a = rectangle(0, 0, 4, 4)
        val disjoint = assertThrows(IllegalArgumentException::class.java) {
            CeilingUnion.combine(a, rectangle(5, 0, 8, 4))
        }
        val pointContact = assertThrows(IllegalArgumentException::class.java) {
            CeilingUnion.combine(a, rectangle(4, 4, 8, 8))
        }
        assertTrue(disjoint.message.orEmpty().contains("не пересекаются"))
        assertTrue(pointContact.message.orEmpty().contains("точке"))
        assertThrows(IllegalArgumentException::class.java) {
            CeilingUnion.combine(a, polygon(4, 2, 6, 1, 6, 3))
        }
    }

    @Test
    fun `bridging the opening of a concave polygon is rejected if it leaves a hole`() {
        val u = polygon(0, 0, 6, 0, 6, 6, 4, 6, 4, 2, 2, 2, 2, 6, 0, 6)
        val bridge = rectangle(0, 5, 6, 7)
        val error = assertThrows(IllegalArgumentException::class.java) { CeilingUnion.combine(u, bridge) }
        assertTrue(error.message.orEmpty().contains("отверстие"))
    }

    @Test
    fun `invalid input outlines are rejected`() {
        val a = rectangle(0, 0, 8, 8)
        for (invalid in listOf(
            polygon(0, 0, 4, 4, 4, 0, 0, 4), // crossing
            polygon(0, 0, 4, 0, 2, 0, 2, 3, 0, 3), // backtracking
            polygon(0, 0, 4, 0),
            a.drop(1) + Vec2(Double.NaN, 0.0)
        )) {
            assertThrows(IllegalArgumentException::class.java) { CeilingUnion.combine(a, invalid) }
        }
    }

    private fun area(polygon: List<Vec2>): Double = polygon.indices.sumOf { i ->
        polygon[i].cross(polygon[(i + 1) % polygon.size])
    } / 2.0

    private fun rectangle(x0: Int, y0: Int, x1: Int, y1: Int) = polygon(x0, y0, x1, y0, x1, y1, x0, y1)

    private fun polygon(vararg xy: Int) = xy.asList().chunked(2).map { (x, y) -> Vec2(x.toDouble(), y.toDouble()) }
}
