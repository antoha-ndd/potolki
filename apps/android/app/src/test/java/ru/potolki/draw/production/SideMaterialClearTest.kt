package ru.potolki.draw.production

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.Vec2

class SideMaterialClearTest {
    @Test fun clearInheritedMaterialOnlyOnOneSideAndRestoreIt() {
        val contour = DrawingContour(id = "room", closed = true, fixedGeometry = true,
            vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)))
        val initial = DrawingDocument(base = contour)
        val targets = materialTargets(initial, contour, true)
        val catalog = MaterialCatalog()
        for (category in listOf("profiles", "harpoons")) {
            val product = MaterialProduct(category, category, "Материал", "м")
            val common = initial.assignMaterial(targets.first { it.key == "perimeter" }, product, catalog)
            val cleared = common.clearSideMaterial(0, category)
            assertNull(cleared.sideMaterial(0, category))
            assertEquals(product, cleared.sideMaterial(1, category))
            assertEquals(10.0, materialQuantity(cleared.materialRows().single(), targets.first { it.key == "perimeter" }, targets, cleared.materialRows(), cleared.cutSpec!!.clearedMaterials))
            assertEquals(cleared.cutSpec, JSONObject(cleared.cutSpec!!.toJson().toString()).toCutSpec())
            val restored = cleared.assignMaterial(targets.first { it.sideStart == 0 }, product, catalog)
            assertEquals(product, restored.sideMaterial(0, category))
        }
    }

    @Test fun harpoonOfferChecksOnlyOtherHarpoons() {
        val contour = DrawingContour(id = "r", closed = true, vertices = listOf(Vec2(0.0,0.0), Vec2(5.0,0.0), Vec2(5.0,5.0)))
        val doc = DrawingDocument(base = contour)
        val targets = materialTargets(doc, contour, true)
        val profile = MaterialProduct("p", "profiles", "Профиль", "м")
        val harpoon = MaterialProduct("h", "harpoons", "Гарпун", "м")
        val withProfile = doc.assignMaterial(targets.first { it.sideStart == 1 }, profile, MaterialCatalog())
        assertTrue(withProfile.shouldOfferPerimeterMaterial(0, "harpoons"))
        val first = withProfile.assignMaterial(targets.first { it.sideStart == 0 }, harpoon, MaterialCatalog())
        val all = first.assignMaterialToPerimeter(0, harpoon, MaterialCatalog())
        assertEquals(harpoon, all.sideMaterial(2, "harpoons"))
        assertEquals(profile, all.sideProfile(1))
    }

    @Test fun clearedSideFollowsWallWhenASeparateCornerIsInserted() {
        val contour = DrawingContour(id = "r", closed = true, vertices = listOf(Vec2(0.0,0.0), Vec2(400.0,0.0), Vec2(400.0,300.0), Vec2(0.0,300.0)))
        val doc = DrawingDocument(base = contour)
        val product = MaterialProduct("h", "harpoons", "Гарпун", "м")
        val common = doc.assignMaterial(materialTargets(doc, contour, true).first { it.key == "perimeter" }, product, MaterialCatalog())
        val cleared = common.clearSideMaterial(1, "harpoons")
        val after = contour.copy(id = "next", vertices = listOf(contour.vertices[0], Vec2(200.0,0.0)) + contour.vertices.drop(1))
        val changed = cleared.copy(base = after, formHistory = listOf(ContourChange("Вставка точки", contour, after))).pruneMaterialAssignments(cleared)
        assertNull(changed.sideMaterial(2, "harpoons"))
        assertEquals(product, changed.sideMaterial(1, "harpoons"))
    }
}
