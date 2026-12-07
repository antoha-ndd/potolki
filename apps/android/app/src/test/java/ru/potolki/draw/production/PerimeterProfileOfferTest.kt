package ru.potolki.draw.production

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.Vec2

class PerimeterProfileOfferTest {
    private val contour = DrawingContour(id = "room", closed = true, fixedGeometry = true,
        vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)))
    private val doc = DrawingDocument(base = contour)
    private val catalog = MaterialCatalog()
    private val product = MaterialProduct("p", "profiles", "Профиль", "м")
    private val targets = materialTargets(doc, contour, true)

    @Test fun offerOnlyWhenOtherSidesHaveNoProfile() {
        assertTrue(doc.shouldOfferPerimeterProfile(0))
        val onOther = doc.assignMaterial(targets.first { it.sideStart == 1 }, product, catalog)
        assertFalse(onOther.shouldOfferPerimeterProfile(0))
        val common = doc.assignMaterial(targets.first { it.key == "perimeter" }, product, catalog)
        assertFalse(common.shouldOfferPerimeterProfile(0))
        assertFalse(doc.shouldOfferPerimeterProfile(20))
    }

    @Test fun applyingToPerimeterDoesNotDoubleCountSelectedSide() {
        val onSide = doc.assignMaterial(targets.first { it.sideStart == 0 }, product, catalog)
        val applied = onSide.assignProfileToPerimeter(0, product, catalog)
        assertTrue(contour.vertices.indices.all { applied.sideProfile(it) == product })
        val rows = applied.materialRows()
        assertEquals(1, rows.count { it.product.category == "profiles" })
        assertEquals(14.0, materialQuantity(rows.single(), targets.first { it.key == "perimeter" }, targets, rows))
        assertEquals(onSide, DrawingHistory(onSide).edit(applied).undo().document)
    }
}
