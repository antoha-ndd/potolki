package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import kotlin.math.PI
import kotlin.math.abs

class ContourAnglesTest {
    /** Contour from the independent review: straight wall, one arc, two joined walls. */
    /** The reviewed contour: one arc, then two straight walls. */
    private fun bend(sagitta: Double, segments: Int): DrawingContour {
        val arc = DrawingForms.wallArc(Vec2(0.0, 0.0), Vec2(200.0, 0.0), sagitta, segments)
        val points = arc + listOf(Vec2(200.0, -300.0), Vec2(0.0, -300.0))
        return DrawingContour(vertices = points, closed = true, curvedEdges = (0 until arc.lastIndex).toSet())
    }

    private fun jointAngles(contour: DrawingContour): List<Double> = contour.tangentJoints.values.toList()

    @Test
    fun `major arc joints reproduce the reviewed interior angles`() {
        val contour = bend(200.0, 16)
        val circle = requireNotNull(fitSampledCircle(contour.vertices.subList(0, 17)))
        assertEquals(100.0, circle.center.x, 1e-9)
        assertEquals(75.0, circle.center.y, 1e-9)
        assertEquals(125.0, circle.radius, 1e-9)
        assertEquals(-1.0, circle.sweepSign, 0.0)

        val angles = jointAngles(contour)
        assertEquals(2, angles.size)
        angles.forEach { assertEquals(216.8698976458, it, 1e-8) }
    }

    @Test
    fun `minor arc joints reproduce the reviewed interior angles`() {
        val angles = jointAngles(bend(50.0, 16))
        assertEquals(2, angles.size)
        angles.forEach { assertEquals(143.1301023542, it, 1e-8) }
    }

    @Test
    fun `segmentation reversal shift and rotation preserve the joint angles`() {
        val reference = jointAngles(bend(200.0, 16)).sorted()
        for (segments in listOf(2, 8, 40)) {
            val angles = jointAngles(bend(200.0, segments)).sorted()
            angles.zip(reference).forEach { (a, b) -> assertEquals(b, a, 1e-8) }
        }
        // Cyclic shift moves the sampled start without changing the geometry.
        val base = bend(200.0, 16)
        val shift = 3
        val moved = base.vertices.drop(shift) + base.vertices.take(shift)
        val n = base.vertices.size
        val movedCurves = base.curvedEdges.map { (it - shift + n) % n }.toSet()
        val shiftAngles = jointAngles(base.copy(vertices = moved, curvedEdges = movedCurves)).sorted()
        shiftAngles.zip(reference).forEach { (a, b) -> assertEquals(b, a, 1e-8) }
        // Rotation and reflection keep the same measure.
        val turned = base.copy(vertices = base.vertices.map { Vec2(-it.y, it.x) })
        jointAngles(turned).sorted().zip(reference).forEach { (a, b) -> assertEquals(b, a, 1e-8) }
        val mirrored = base.copy(vertices = base.vertices.map { Vec2(-it.x, it.y) })
        jointAngles(mirrored).sorted().zip(reference).forEach { (a, b) -> assertEquals(b, a, 1e-8) }
    }

    @Test
    fun `tangent fillet yields a straight continuation`() {
        val rectangle = DrawingForms.rectangle(400.0, 300.0)
        val rounded = DrawingForms.editCorner(rectangle, 1, DrawingForms.CornerOperation.ROUND, 50.0)
        val inserted = rounded.size - rectangle.size
        val contour = DrawingContour(
            vertices = rounded,
            closed = true,
            curvedEdges = (1 until 1 + inserted).toSet(),
        )
        val joints = contour.tangentJoints.values.sorted()
        assertEquals(2, joints.size)
        joints.forEach { assertEquals(180.0, it, 1e-7) }
        // The rounded corner is smooth, so only the three untouched corners remain corners.
        assertEquals(3, rounded.indices.count(contour::isCorner))
    }

    @Test
    fun `non circular samples and degenerate joints are rejected`() {
        val ellipse = DrawingForms.ellipse(400.0, 150.0, 12).take(5)
        assertNull(fitSampledCircle(ellipse))
        assertNull(fitSampledCircle(listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0), Vec2(20.0, 0.0))))
        assertNull(fitSampledCircle(listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0))))
        // A full reversal and a zero-winding contour have no single interior angle.
        assertNull(tangentJointAngleDeg(Vec2(1.0, 0.0), Vec2(-1.0, 0.0), 1.0))
        assertNull(tangentJointAngleDeg(Vec2(1.0, 0.0), Vec2(0.0, 1.0), 0.0))
        assertNull(tangentJointAngleDeg(Vec2(2.0, 0.0), Vec2(0.0, 1.0), 1.0))
    }

    @Test
    fun `straight joints keep their right angle when the wall turns`() {
        val w = 1.0
        assertEquals(90.0, requireNotNull(tangentJointAngleDeg(Vec2(1.0, 0.0), Vec2(0.0, 1.0), w)), 1e-9)
        assertEquals(270.0, requireNotNull(tangentJointAngleDeg(Vec2(1.0, 0.0), Vec2(0.0, -1.0), w)), 1e-9)
        assertEquals(270.0, requireNotNull(tangentJointAngleDeg(Vec2(1.0, 0.0), Vec2(0.0, 1.0), -w)), 1e-9)
    }

    /**
     * The number printed for a joint and the sector drawn on the canvas must agree.
     * The canvas mirrors Y, so the sector is derived from the same tangents in screen degrees.
     */
    @Test
    fun `drawn sector matches the reported joint angle`() {
        val contour = bend(20.0, 16)
        val joints = contour.jointMeasures
        assertEquals(2, joints.size)
        joints.forEach { (index, measure) ->
            val sector = requireNotNull(jointSectorScreen(measure.tangentIn, measure.tangentOut))
            assertEquals(
                "стык $index: число и сектор должны совпадать",
                measure.angleDeg.toFloat(),
                abs(sector.second),
                1e-4f,
            )
        }
    }

    @Test
    fun `sector mirrors consistently for a known right angle`() {
        // Straight wall along +X turning to +Y in drawing coordinates is a left turn.
        val sector = requireNotNull(jointSectorScreen(Vec2(1.0, 0.0), Vec2(0.0, 1.0)))
        assertEquals(90f, abs(sector.second), 1e-4f)
        val other = requireNotNull(jointSectorScreen(Vec2(1.0, 0.0), Vec2(0.0, -1.0)))
        assertEquals(90f, abs(other.second), 1e-4f)
    }
}
