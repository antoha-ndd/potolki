package ru.potolki.draw.document

import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2

/**
 * Guards against pathological recomputation. The document properties are derived values and
 * several of them call curve measurement, which fits a circle over every sample. A contour a
 * surveyor can actually draw must stay fast enough for the editor to redraw while dragging.
 */
class DrawingPerformanceTest {
    private fun elapsedMillis(block: () -> Unit): Long {
        // One warm-up run, then measure: the JVM needs a pass to compile the hot path.
        block()
        val start = System.nanoTime()
        repeat(5) { block() }
        return (System.nanoTime() - start) / 5_000_000
    }

    private fun denseEllipse(): DrawingContour {
        val points = DrawingForms.ellipse(800.0, 600.0, 96)
        return DrawingContour(vertices = points, closed = true, curvedEdges = points.indices.toSet())
    }

    @Test
    fun `a dense fully curved contour stays fast`() {
        val contour = denseEllipse()
        // A surveyor never draws 96 samples, but templates do; one read must not stall the UI.
        val perRead = elapsedMillis { contour.areaCm2; contour.perimeterCm }
        assertTrue("площадь и периметр считаются ${perRead}мс — слишком медленно для отрисовки", perRead < 250)
    }

    @Test
    fun `angles of a dense contour stay fast`() {
        val contour = denseEllipse()
        val perRead = elapsedMillis { contour.angles }
        assertTrue("углы считаются ${perRead}мс — слишком медленно", perRead < 250)
    }

    @Test
    fun `a many sided straight contour stays fast`() {
        // 60 vertices is far beyond a real room but cheap insurance against O(n^3) surprises.
        val points = DrawingForms.regularPolygon(60, 40.0)
        val contour = DrawingContour(vertices = points, closed = true)
        val perRead = elapsedMillis {
            contour.areaCm2
            contour.perimeterCm
            contour.angles
            contour.tangentJoints
        }
        assertTrue("контур из 60 вершин обрабатывается ${perRead}мс", perRead < 250)
    }

    @Test
    fun `repeated reads during a drag do not multiply cost`() {
        // The editor recomposes while the finger moves, so a single drag can trigger many reads.
        val contour = denseEllipse()
        val perDrag = elapsedMillis {
            repeat(20) {
                contour.areaCm2
                contour.perimeterCm
            }
        }
        assertTrue("двадцать перерисовок стоят ${perDrag}мс", perDrag < 400)
    }

    @Test
    fun `a curved contour with a cutout stays fast`() {
        val base = denseEllipse()
        val cutout = DrawingContour(
            vertices = DrawingForms.ellipse(100.0, 80.0).map { it + Vec2(300.0, 250.0) },
            closed = true,
            isCutout = true,
            curvedEdges = (0 until 48).toSet(),
        )
        val perRead = elapsedMillis {
            (base.areaCm2 - cutout.areaCm2)
            base.perimeterCm + cutout.perimeterCm
        }
        assertTrue("расчёт с вырезом занимает ${perRead}мс", perRead < 250)
    }
}
