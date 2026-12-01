package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.DrawingForms

class EuroKraabTest {
    private val rectangle = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true)

    @Test
    fun `correction applies to a real side and leaves the contour unchanged`() {
        val mark = EuroKraabMark(rectangle.id, 0, 1, compensationCm = -2.0)
        val application = requireNotNull(rectangle.euroKraabApplications(listOf(mark)).singleOrNull())

        assertEquals(0, application.sideIndex)
        assertEquals(400.0, application.nominalCm, 1e-9)
        assertEquals(398.0, application.productionCm, 1e-9)
        // The documented 25 cm limit is a threshold for automatic application, not a clamp.
        assertFalse(application.withinDocumentedLimit)
        assertEquals(120_000.0, rectangle.areaCm2, 1e-9)
    }

    @Test
    fun `a mark between non adjacent vertices corrects nothing`() {
        val diagonalMark = EuroKraabMark(rectangle.id, 0, 2, compensationCm = 5.0)
        assertTrue(rectangle.euroKraabApplications(listOf(diagonalMark)).isEmpty())
    }

    @Test
    fun `marks from another contour and out of range vertices are ignored`() {
        assertTrue(rectangle.euroKraabApplications(listOf(EuroKraabMark("other", 0, 1))).isEmpty())
        assertTrue(rectangle.euroKraabApplications(listOf(EuroKraabMark(rectangle.id, 0, 9))).isEmpty())
    }

    @Test
    fun `closing side is a real side`() {
        val closing = EuroKraabMark(rectangle.id, 3, 0, compensationCm = 1.5)
        val application = requireNotNull(rectangle.euroKraabApplications(listOf(closing)).singleOrNull())
        assertEquals(300.0, application.nominalCm, 1e-9)
        assertEquals(301.5, application.productionCm, 1e-9)
    }

    @Test
    fun `zero correction keeps the mark but does not change the reported length`() {
        val mark = EuroKraabMark(rectangle.id, 0, 1)
        val application = requireNotNull(rectangle.euroKraabApplications(listOf(mark)).singleOrNull())
        assertEquals(0.0, application.compensationCm, 0.0)
        assertEquals(application.nominalCm, application.productionCm, 0.0)
    }

    /**
     * The JVM test stub of android.org.json returns defaults instead of storing values, so the
     * correction is persisted round trip is checked on the device instead of here.
     */
}
