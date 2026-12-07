package ru.potolki.draw.production

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.*
import ru.potolki.draw.geometry.Vec2

class DrawingMaterialsTest {
    private val base = DrawingContour(id = "room", closed = true, fixedGeometry = true,
        vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)))
    private val vent = DrawingObject(id = "fan", kind = DrawingObjectKind.VENT, position = Vec2(50.0, 50.0))
    private val doc = DrawingDocument(base = base, objects = listOf(vent))
    private val fan = MaterialProduct("v", "ventilation", "Вентилятор", "шт.")
    private fun targets(d: DrawingDocument) = materialTargets(d, d.base, true)
    private fun target(d: DrawingDocument, key: String) = targets(d).first { it.key == key }

    @Test fun objectKitChecksCategoriesAndSurvivesReopening() {
        val node = target(doc, "object:fan")
        val fitted = doc.assignMaterial(node, fan, MaterialCatalog())
        assertEquals(fitted, fitted.assignMaterial(node, fan, MaterialCatalog()))
        assertEquals(fitted, fitted.assignMaterial(node, fan.copy(category = "curtains"), MaterialCatalog()))
        val spec = fitted.cutSpec!!
        assertEquals(spec, JSONObject(spec.toJson().toString()).toCutSpec())
        assertTrue(JSONObject().toCutSpec().materials.isEmpty())
        assertEquals(1.0, materialQuantity(spec.materials.single(), node, targets(doc), spec.materials))
    }

    @Test fun perimeterUsesRemainingWallsAndNoGuessedFastenerPitch() {
        val profile = MaterialProduct("p", "profiles", "Стеновой профиль", "м")
        val perimeter = target(doc, "perimeter")
        val side = targets(doc).first { it.sideStart == 0 }
        val standard = doc.assignMaterial(perimeter, profile, MaterialCatalog())
        val changed = standard.assignMaterial(side, profile.copy(id = "shadow"), MaterialCatalog())
        val rows = changed.cutSpec!!.materials
        assertEquals(10.0, materialQuantity(rows.first(), perimeter, targets(changed), rows))
        assertEquals(4.0, materialQuantity(rows.last(), side, targets(changed), rows))
        val screw = MaterialAssignment(side.key, MaterialProduct("s", "fasteners", "Саморез", "шт."))
        assertNull(materialQuantity(screw, side, targets(doc), rows))
        assertEquals(24.0, materialQuantity(screw.copy(quantity = 24.0), side, targets(doc), rows))
        assertNull(materialQuantity(rows.last(), side.copy(lengthCm = null), targets(doc), rows))
    }

    @Test fun changingCanvasKeepsCuttingAndBillInAgreement() {
        val fabric = Fabric("configured", "F1", "Мат", 300.0, 320.0, 5.0, 5.0)
        val catalog = MaterialCatalog(fabrics = listOf(fabric))
        val canvas = target(doc, "canvas")
        val fitted = doc.assignMaterial(canvas, catalog.materialProducts().single(), catalog)
        assertEquals(fabric, fitted.cutSpec!!.fabric)
        val generic = fitted.assignMaterial(canvas, MaterialProduct("plain", "fabrics", "Полотно", "пог. м"), catalog)
        assertNull(generic.cutSpec!!.fabric)
        assertEquals("plain", generic.materialRows().single().product.id)
        val legacy = doc.copy(cutSpec = CutSpec(fabric = fabric))
        assertEquals("configured", legacy.materialRows().single().product.id)
        assertTrue(legacy.removeMaterial(legacy.materialRows().single()).materialRows().isEmpty())
    }

    @Test fun changedTopologyAndDeletedObjectsCannotInheritOldAssignments() {
        val side = targets(doc).first { it.sideStart == 0 }
        val original = doc.assignMaterial(side, MaterialProduct("p", "profiles", "Багет", "м"), MaterialCatalog())
            .assignMaterial(target(doc, "object:fan"), fan, MaterialCatalog())
        val changed = original.copy(objects = emptyList(), base = base.copy(vertices = base.vertices.drop(1)))
        assertTrue(changed.pruneMaterialAssignments(original).materialRows().isEmpty())
        assertEquals(2, DrawingHistory(original).edit(changed.pruneMaterialAssignments(original)).undo().document.materialRows().size)
    }

    @Test fun copiedObjectGetsAnIndependentKitAndManualQuantity() {
        val original = doc.assignMaterial(target(doc, "object:fan"), fan, MaterialCatalog())
        val set = original.withMaterialQuantity(original.materialRows().single(), 2.0)
        val copies = set.addMaterialObjectCopies(vent.id, listOf(vent.copy(id = "copy")))
        val second = copies.materialRows().single { it.target == "object:copy" }
        assertEquals(2.0, second.quantity)
        assertEquals(set.materialRows(), copies.removeMaterial(second).materialRows())
    }

    @Test fun repeatingKitKeepsUnrelatedRowsAndExistingObjectQuantities() {
        val pair = doc.copy(objects = listOf(vent, vent.copy(id = "next")))
        val source = target(pair, "object:fan")
        val other = target(pair, "object:next")
        val catalog = MaterialCatalog()
        val both = pair.assignMaterial(source, fan, catalog).assignMaterial(other, fan, catalog)
        val custom = both.withMaterialQuantity(both.materialRows().last(), 3.0)
        val kit = custom.assignMaterial(source, MaterialProduct("r", "rings", "Рамка", "шт."), catalog)
        val applied = kit.repeatMaterialKit(source, targets(kit))
        assertEquals(2, applied.materialRows().count { it.target == other.key })
        assertEquals(3.0, applied.materialRows().single { it.target == other.key && it.product == fan }.quantity)
        assertEquals(applied, applied.repeatMaterialKit(source, targets(applied)))
    }

    @Test fun preparedFabricUsesTheActualRollAndChangingItInCuttingUpdatesTheBill() {
        val a = Fabric("a", "A", "Мат", 350.0, 360.0, 3.0, 3.0)
        val b = a.copy(id = "b", article = "B")
        val catalog = MaterialCatalog(fabrics = listOf(a, b))
        val fitted = doc.assignMaterial(target(doc, "canvas"), catalog.materialProducts().first(), catalog)
        val drawing = fitted.copy(cutSpec = fitted.cutSpec!!.copy(fabric = b)).pruneMaterialAssignments(fitted)
        val row = drawing.materialRows().single()
        val plan = calculateCut(base.vertices, emptyList(), drawing.cutSpec!!).plan!!
        val elements = materialTargets(drawing, base, true, plan)
        assertEquals("b", row.product.id)
        assertEquals(plan.rollLengthCm / 100, materialQuantity(row, elements.first(), elements, listOf(row)))
    }

    @Test fun shiftingWallPreservesItsProductAndRecalculatesLength() {
        val source = targets(doc).first { it.sideStart == 0 }
        val fitted = doc.assignMaterial(source, MaterialProduct("p", "profiles", "Профиль", "м"), MaterialCatalog())
        val wider = base.copy(id = "changed", vertices = listOf(Vec2(0.0, 0.0), Vec2(500.0, 0.0), Vec2(500.0, 300.0), Vec2(0.0, 300.0)))
        val moved = fitted.copy(base = wider, formHistory = listOf(ContourChange("Сдвиг стены", base, wider))).pruneMaterialAssignments(fitted)
        val row = moved.materialRows().single()
        val wall = target(moved, row.target)
        assertEquals(5.0, materialQuantity(row, wall, targets(moved), listOf(row)))
    }

    @Test fun quantityAcceptsFractionalMetresAndWholePieces() {
        assertFalse(validMaterialQuantity("шт.", 1.5))
        assertFalse(validMaterialQuantity("м", Double.NaN))
        assertFalse(validMaterialQuantity("м", 0.0))
        assertTrue(validMaterialQuantity("м", 1.5))
        assertTrue(validMaterialQuantity("шт.", 3.0))
    }

    @Test fun insertingAPointPreservesUnchangedWallsAndReleasesTheDividedWall() {
        val product = MaterialProduct("p", "profiles", "Профиль", "м")
        val sides = targets(doc).filter { it.sideStart != null }
        val fitted = sides.fold(doc) { drawing, wall -> drawing.assignMaterial(wall, product, MaterialCatalog()) }
        val after = base.copy(id = "changed", vertices = listOf(base.vertices[0], Vec2(200.0, 0.0)) + base.vertices.drop(1))
        val changed = fitted.copy(base = after, formHistory = listOf(ContourChange("Вставка точки", base, after))).pruneMaterialAssignments(fitted)
        assertEquals(setOf("wall:changed:2", "wall:changed:3", "wall:changed:4"), changed.materialRows().map { it.target }.toSet())
    }

    @Test fun upgradingTheSameCatalogProfileUsesItsNewUnitAndDropsOldPieceCount() {
        val plain = MaterialProduct("p", "profiles", "Багет", "шт.")
        val fitted = doc.assignMaterial(target(doc, "perimeter"), plain, MaterialCatalog())
        val counted = fitted.withMaterialQuantity(fitted.materialRows().single(), 6.0)
        val configured = CeilingProfile("p", "Багет 22", 2.2)
        val upgraded = counted.copy(cutSpec = counted.cutSpec!!.copy(profile = configured)).pruneMaterialAssignments(counted)
        assertEquals("м", upgraded.materialRows().single().product.unit)
        assertNull(upgraded.materialRows().single().quantity)
    }
}
