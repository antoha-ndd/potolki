package ru.potolki.draw.production

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.geometry.Vec2

class SideProfilesTest {
    @Test fun sideProfileOverridesPerimeterAndTracksRemoval() {
        val contour = DrawingContour(id = "room", closed = true,
            vertices = listOf(Vec2(0.0, 0.0), Vec2(100.0, 0.0), Vec2(100.0, 100.0)))
        val document = DrawingDocument(base = contour)
        val targets = materialTargets(document, contour, true)
        val catalog = MaterialCatalog()
        val common = MaterialProduct("common", "profiles", "Общий", "м")
        val local = MaterialProduct("local", "profiles", "Локальный", "м")
        val withCommon = document.assignMaterial(targets.first { it.key == "perimeter" }, common, catalog)
        assertEquals(common, withCommon.sideProfile(0))
        val withLocal = withCommon.assignMaterial(targets.first { it.sideStart == 0 }, local, catalog)
        assertEquals(local, withLocal.sideProfile(0))
        assertEquals(common, withLocal.sideProfile(1))
        assertEquals(common, withLocal.removeMaterial(withLocal.materialRows().first { it.product.id == "local" }).sideProfile(0))
        assertNull(document.sideProfile(0))
        assertNull(withCommon.sideProfile(8))
    }
}
