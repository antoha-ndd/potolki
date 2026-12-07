package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.Vec2

class MaterialOutlineTest {
    @Test fun highlightsOnlyTheSelectedCutoutOrWelds() {
        val cutout = DrawingContour(id = "hole", closed = true, isCutout = true,
            vertices = listOf(Vec2(0.0, 0.0), Vec2(1.0, 0.0), Vec2(1.0, 1.0)))
        val seam = DrawingSeam(start = Vec2(4.0, 0.0), end = Vec2(4.0, 2.0))
        val doc = DrawingDocument(contours = listOf(cutout))
        assertEquals(cutout.vertices, materialOutlines("contour:hole", doc, null, emptyList(), listOf(seam)).single().vertices)
        assertEquals(listOf(seam.start, seam.end), materialOutlines("welds", doc, null, emptyList(), listOf(seam)).single().vertices)
        assertTrue(materialOutlines("object:deleted", doc, null, emptyList(), listOf(seam)).isEmpty())
    }
}
