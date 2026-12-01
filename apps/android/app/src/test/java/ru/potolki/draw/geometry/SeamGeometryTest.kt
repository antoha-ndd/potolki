package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeamGeometryTest {
    private val rectangle = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0))

    @Test fun `drawing axes place seams through the centre of an ellipse without wall anchors`() {
        val ellipse = DrawingForms.ellipse(400.0, 150.0).map { it + Vec2(100.0, -30.0) }
        val horizontal = requireNotNull(SeamGeometry.preview(ellipse, SeamSettings(SeamReference.Axis.X, listOf(0.0, -25.0))))
        val vertical = requireNotNull(SeamGeometry.preview(ellipse, SeamSettings(SeamReference.Axis.Y, listOf(0.0))))
        assertEquals(0.0, horizontal.centerOffsetCm, 0.0)
        assertEquals(0.0, vertical.centerOffsetCm, 0.0)
        assertEquals(400.0, horizontal.offsets[0].segments.single().let { it.start.dist(it.end) }, 1e-8)
        assertEquals(20.0, horizontal.offsets[1].segments.single().start.y, 1e-8)
        assertEquals(150.0, vertical.fitted.seamLengthCm, 1e-8)
        assertEquals(300.0, vertical.segments.single().start.x, 1e-8)
    }

    @Test fun `parallel offsets use centimetres and shrink independently along and across reference`() {
        val settings = SeamSettings(offsetsCm = listOf(50.0, 100.0, 50.0), shrinkXPercent = 10.0, shrinkYPercent = 20.0)
        val preview = requireNotNull(SeamGeometry.preview(rectangle, settings))
        assertEquals(listOf(SeamSegment(Vec2(0.0, 50.0), Vec2(400.0, 50.0)),
            SeamSegment(Vec2(0.0, 100.0), Vec2(400.0, 100.0))), preview.segments)
        assertEquals(400.0, preview.fitted.widthCm, 1e-6)
        assertEquals(300.0, preview.fitted.heightCm, 1e-6)
        assertEquals(120_000.0, preview.fitted.areaCm2, 1e-6)
        assertEquals(360.0, preview.shrunk.widthCm, 1e-6)
        assertEquals(240.0, preview.shrunk.heightCm, 1e-6)
        assertEquals(86_400.0, preview.shrunk.areaCm2, 1e-6)
        assertEquals(720.0, preview.shrunk.seamLengthCm, 1e-6)
        assertEquals(150.0, preview.centerOffsetCm, 1e-6)

        val defaults = requireNotNull(SeamGeometry.preview(rectangle, SeamSettings()))
        assertTrue(defaults.segments.isEmpty())
        assertEquals(372.0, defaults.shrunk.widthCm, 1e-6)
        assertEquals(279.0, defaults.shrunk.heightCm, 1e-6)
    }

    @Test fun `clockwise winding offsets a closing wall to the polygon interior`() {
        val vertices = listOf(rectangle[1], rectangle[0], rectangle[3], rectangle[2])
        val settings = SeamSettings(reference = SeamReference.Wall(3), offsetsCm = listOf(50.0))
        val segment = requireNotNull(SeamGeometry.preview(vertices, settings)).segments.single()
        assertEquals(SeamSegment(Vec2(350.0, 300.0), Vec2(350.0, 0.0)), segment)
    }

    @Test fun `diagonal accepts zero and signed offsets and preserves direction`() {
        val settings = SeamSettings(SeamReference.Diagonal(0, 2), listOf(0.0, 30.0, -30.0))
        val preview = requireNotNull(SeamGeometry.preview(rectangle, settings))
        assertEquals(500.0, preview.offsets[0].segments.single().let { it.start.dist(it.end) }, 1e-6)
        val axis = (rectangle[2] - rectangle[0]).normalized()
        for (offset in preview.offsets) {
            val segment = offset.segments.single()
            assertEquals(offset.offsetCm, axis.cross(segment.start), 1e-6)
            assertEquals(offset.offsetCm, axis.cross(segment.end), 1e-6)
            assertTrue(axis.dot(segment.end - segment.start) > 0.0)
        }
    }

    @Test fun `concave polygons clip to separated interior segments and exclude boundary overlap`() {
        val uShape = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(300.0, 300.0),
            Vec2(300.0, 100.0), Vec2(100.0, 100.0), Vec2(100.0, 300.0), Vec2(0.0, 300.0))
        val settings = SeamSettings(offsetsCm = listOf(200.0, 100.0, 0.0, 300.0, 350.0))
        val preview = requireNotNull(SeamGeometry.preview(uShape, settings))
        for ((offset, segments) in preview.offsets.take(2)) {
            assertEquals(listOf(SeamSegment(Vec2(0.0, offset), Vec2(100.0, offset)),
                SeamSegment(Vec2(300.0, offset), Vec2(400.0, offset))), segments)
        }
        assertTrue(preview.offsets.drop(2).all { it.segments.isEmpty() })
    }

    @Test fun `corner crossing can be an endpoint but isolated corner touch is not a seam`() {
        val triangle = listOf(Vec2(0.0, 0.0), Vec2(200.0, 0.0), Vec2(100.0, 100.0))
        val preview = requireNotNull(SeamGeometry.preview(triangle, SeamSettings(offsetsCm = listOf(50.0, 100.0))))
        assertEquals(listOf(SeamSegment(Vec2(50.0, 50.0), Vec2(150.0, 50.0))), preview.segments)
        assertTrue(preview.offsets.last().segments.isEmpty())
        val diamond = listOf(Vec2(0.0, 0.0), Vec2(50.0, 50.0), Vec2(100.0, 0.0), Vec2(50.0, -50.0))
        val diagonal = requireNotNull(SeamGeometry.preview(diamond, SeamSettings(SeamReference.Diagonal(0, 2), listOf(0.0))))
        assertEquals(100.0, diagonal.fitted.seamLengthCm, 1e-6)
    }

    @Test fun `seams stop at cutouts and shrink uses net material area`() {
        val cutout = listOf(Vec2(150.0, 100.0), Vec2(250.0, 100.0), Vec2(250.0, 200.0), Vec2(150.0, 200.0))
        val preview = requireNotNull(SeamGeometry.preview(rectangle, SeamSettings(offsetsCm = listOf(100.0, 150.0)), listOf(cutout)))
        for ((offset, segments) in preview.offsets) {
            assertEquals(listOf(SeamSegment(Vec2(0.0, offset), Vec2(150.0, offset)),
                SeamSegment(Vec2(250.0, offset), Vec2(400.0, offset))), segments)
        }
        assertEquals(110_000.0, preview.fitted.areaCm2, 1e-6)
        assertEquals(95_139.0, preview.shrunk.areaCm2, 1e-6)
        assertEquals(600.0, preview.fitted.seamLengthCm, 1e-6)
    }

    @Test fun `rejects invalid contours references and numeric values`() {
        assertNull(SeamGeometry.preview(rectangle.take(2), SeamSettings()))
        assertNull(SeamGeometry.preview(listOf(rectangle[0], rectangle[2], rectangle[1], rectangle[3]), SeamSettings()))
        assertNull(SeamGeometry.preview(rectangle, SeamSettings(SeamReference.Wall(4))))
        assertNull(SeamGeometry.preview(rectangle, SeamSettings(SeamReference.Diagonal(0, 3))))
        assertNull(SeamGeometry.preview(rectangle, SeamSettings(offsetsCm = listOf(-1.0))))
        assertNull(SeamGeometry.preview(rectangle, SeamSettings(offsetsCm = listOf(Double.NaN))))
        assertNull(SeamGeometry.preview(rectangle, SeamSettings(shrinkXPercent = 100.0)))
        assertNull(SeamGeometry.preview(rectangle, SeamSettings(shrinkYPercent = -1.0)))
        assertNotNull(SeamGeometry.preview(rectangle, SeamSettings(SeamReference.Diagonal(2, 0))))
    }
}
