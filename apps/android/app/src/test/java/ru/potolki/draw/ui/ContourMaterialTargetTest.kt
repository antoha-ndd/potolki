package ru.potolki.draw.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingLibrary
import ru.potolki.draw.document.DrawingLibraryJson
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.production.*

class ContourMaterialTargetTest {
    @Test fun sampledCurveUsesOneMaterialTargetIncludingAcrossClosingEdge() {
        val contour = DrawingContour(vertices = listOf(Vec2(0.0, 0.0), Vec2(1.0, 0.0), Vec2(2.0, 0.0), Vec2(0.0, 1.0)),
            closed = true, curvedEdges = setOf(3, 0))
        assertEquals(3, contour.materialEdgeStart(0))
        assertEquals(3, contour.materialEdgeStart(3))
        assertEquals(1, contour.materialEdgeStart(1))
        assertEquals(0, contour.copy(curvedEdges = setOf(0, 1, 2, 3)).materialEdgeStart(2))
    }

    @Test fun curveAssignmentsSurviveSavingAndApplyToTheWholeCurve() {
        val contour = DrawingContour(vertices = listOf(Vec2(0.0, 0.0), Vec2(1.0, 0.0), Vec2(2.0, 0.0), Vec2(0.0, 1.0)),
            closed = true, curvedEdges = setOf(3, 0))
        val doc = DrawingDocument(base = contour)
        val target = materialTargets(doc, contour, false).first { it.sideStart == 3 }
        val profile = MaterialProduct("profile", "profiles", "Профиль", "м")
        val harpoon = MaterialProduct("harpoon", "harpoons", "Гарпун", "м")
        val assigned = doc.assignMaterial(target, profile, MaterialCatalog()).assignMaterial(target, harpoon, MaterialCatalog())
        val restored = DrawingLibraryJson.decode(DrawingLibraryJson.encode(DrawingLibrary(listOf(assigned)))).current
        assertEquals(profile, restored.sideMaterial(contour.materialEdgeStart(0), "profiles"))
        assertEquals(harpoon, restored.sideMaterial(contour.materialEdgeStart(3), "harpoons"))
    }

    @Test fun materialAssignmentSurvivesContinuingToEditForm() {
        val contour = DrawingContour(vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)),
            closed = true, fixedGeometry = true)
        val initial = DrawingHistory(DrawingDocument(base = contour))
        val editing = FormEditing(initial, contour, true, emptyList())
        val formed = editing.apply(editing.initial(FormKind.Round, vertex = 0))
        val curve = formed.document.base!!.curves.first()
        val point = formed.document.base!!.vertices[(curve.from + 1) % formed.document.base!!.vertices.size]
        val (editor, input) = requireNotNull(existingContourLineEditor(formed, true, emptyList(), point, 0.1))
        val target = materialTargets(formed.document, formed.document.base, false).first { it.sideStart == curve.from }
        val profile = MaterialProduct("profile", "profiles", "Профиль", "м")
        val assigned = formed.document.assignMaterial(target, profile, MaterialCatalog())
        val changed = editor.withMaterials(assigned).apply(input.copy(first = "25")).document
        assertEquals(profile, changed.sideMaterial(curve.from, "profiles"))
    }

    @Test fun perimeterOfferCoversCurvesAndStraightSidesForBothMaterials() {
        val contour = DrawingContour(vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)),
            closed = true, fixedGeometry = true)
        for (kind in listOf(FormKind.Round, FormKind.Arc)) {
            val editor = FormEditing(DrawingHistory(DrawingDocument(base = contour)), contour, true, emptyList())
            val doc = editor.apply(editor.initial(kind, vertex = 0, edge = 0)).document
            val curved = doc.base!!.curves.first().from
            val targets = materialTargets(doc, doc.base, false).filter { it.sideStart != null }
            assertTrue(targets.size > 1)
            for (category in listOf("profiles", "harpoons")) {
                assertTrue(doc.shouldOfferPerimeterMaterial(curved, category))
                val product = MaterialProduct(category, category, "Материал", "м")
                val local = doc.assignMaterial(targets.first { it.sideStart == curved }, product, MaterialCatalog())
                val assigned = local.assignMaterialToPerimeter(curved, product, MaterialCatalog())
                targets.forEach { assertEquals(product, assigned.sideMaterial(it.sideStart!!, category)) }
            }
        }
    }
}
