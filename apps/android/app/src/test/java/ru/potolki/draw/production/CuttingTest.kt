package ru.potolki.draw.production

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingLibraryJson
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.withDimensions

class CuttingTest {
    private val fabric = Fabric("a", "М-01", "Мат", 350.0, 360.0, 5.0, 8.0)
    private val profile = CeilingProfile("p", "Теневой", 4.0, 0.5, 0.7)
    private fun rectangle(length: Double, width: Double) =
        listOf(Vec2(100.0, 200.0), Vec2(100 + length, 200.0), Vec2(100 + length, 200 + width), Vec2(100.0, 200 + width))

    @Test
    fun choosesRollAndDirectionBySeamsAndConsumption() {
        val wideRoll = fabric.copy(id = "w", rollWidthCm = 500.0, stretchedWidthCm = 520.0)
        val plan = recommendCut(rectangle(400.0, 300.0), emptyList(), CutSpec(), listOf(wideRoll, fabric))!!
        assertEquals(fabric.id, plan.fabric.id)
        assertEquals(1, plan.strips.size)
        assertEquals(276.0, plan.strips.single().widthCm, 0.001)
        assertEquals(380.0, plan.rollLengthCm, 0.001)
        assertEquals(133_000.0, plan.rollAreaCm2, 0.001)
    }

    @Test
    fun manualSeamRecalculatesBlanksAndRejectsAnOversizeStrip() {
        val contour = rectangle(500.0, 600.0)
        val spec = CutSpec(fabric = fabric, alongAllowanceCm = 2.0, acrossAllowanceCm = 1.0,
            manual = ManualSeams(0.0, listOf(300.0)))
        val centered = calculateCut(contour, emptyList(), spec)
        assertEquals(2, centered.plan!!.strips.size)
        assertEquals(479.0, centered.plan.strips.first().lengthCm, 0.001)
        assertEquals(278.0, centered.plan.strips.first().widthCm, 0.001)
        val moved = calculateCut(contour, emptyList(), spec.copy(manual = ManualSeams(0.0, listOf(320.0))))
        assertEquals(296.4, moved.plan!!.strips.first().widthCm, 0.001)
        assertEquals(CutProblem.RollWidth, calculateCut(contour, emptyList(), spec.copy(manual = ManualSeams(0.0, listOf(400.0)))).problem)
    }

    @Test
    fun concaveStripsHaveTheirOwnLengthsAndSeamsSkipOpenings() {
        val polygon = listOf(Vec2(0.0, 0.0), Vec2(500.0, 0.0), Vec2(500.0, 250.0),
            Vec2(250.0, 250.0), Vec2(250.0, 600.0), Vec2(0.0, 600.0))
        val hole = listOf(Vec2(50.0, 280.0), Vec2(100.0, 280.0), Vec2(100.0, 320.0), Vec2(50.0, 320.0))
        val plan = calculateCut(polygon, listOf(hole), CutSpec(fabric = fabric, manual = ManualSeams(0.0, listOf(300.0)))).plan!!
        assertEquals(listOf(475.0, 237.5), plan.strips.map { it.lengthCm })
        assertEquals(2, plan.seams.size)
        val moved = calculateCut(polygon, listOf(hole), CutSpec(fabric = fabric, manual = ManualSeams(0.0, listOf(240.0)))).plan!!
        assertTrue(moved.rollLengthCm > plan.rollLengthCm)
    }

    @Test
    fun checksFitLightsAndClearanceAndNamesTheObjectToFix() {
        val light = DrawingObject(id = "light", kind = DrawingObjectKind.SPOTLIGHT, position = Vec2(200.0, 300.0))
        val window = DrawingObject(id = "window", kind = DrawingObjectKind.WINDOW, position = Vec2(101.0, 240.0),
            attributes = mapOf(OpeningClearance to "3"))
        val spec = CutSpec(fabric = fabric, profile = profile, dropCm = 6.0, gapCm = 0.6)
        val issues = installationIssues(spec, emptyList(), listOf(light, window))
        assertEquals(listOf("light", "window"), issues.map { it.objectId })
        assertEquals(0, installationIssues(spec, emptyList(), listOf(
            light.copy(attributes = mapOf(BackingConfirmed to "true")),
            window.copy(attributes = mapOf(OpeningClearance to "10")),
        )).size)
    }

    @Test
    fun refusesManualSeamThroughTrack() {
        val track = DrawingObject(id = "track", kind = DrawingObjectKind.TRACK, position = Vec2(300.0, 500.0))
            .withDimensions(100.0, 10.0)
        val result = calculateCut(rectangle(500.0, 600.0), emptyList(),
            CutSpec(fabric = fabric, manual = ManualSeams(0.0, listOf(300.0))), listOf(track))
        assertEquals(CutProblem.SeamZone, result.problem)
        assertEquals("track", result.objectId)
    }

    @Test
    fun individualProfileKeepsItsOwnDropAndGapRequirements() {
        val own = profile.copy(minimumDropCm = 9.0)
        val node = DrawingObject(id = "node", kind = DrawingObjectKind.PROFILE, position = Vec2(200.0, 300.0),
            attributes = mapOf(ProfileAtNode to own.toJson().toString(), MountDrop to "8", GapAtNode to "1"))
        val spec = CutSpec(profile = profile, dropCm = 6.0, gapCm = 0.6)
        assertEquals(listOf("node", "node"), installationIssues(spec, emptyList(), listOf(node)).map { it.objectId })
        assertTrue(installationIssues(spec, emptyList(), listOf(
            node.copy(attributes = node.attributes + mapOf(MountDrop to "9", GapAtNode to "0.6")),
        )).isEmpty())
    }

    @Test
    fun persistsMaterialSnapshotAndManualSeamInTheDrawing() {
        val saved = DrawingDocument(cutSpec = CutSpec(fabric, profile, 2.0, 1.0, 6.0, 0.6,
            ManualSeams(90.0, listOf(120.0, 230.0))))
        with(DrawingLibraryJson) {
            assertEquals(saved, saved.toJson().toDrawing())
            assertNull(DrawingDocument().toJson().toDrawing().cutSpec)
        }
    }

    @Test
    fun neverCalculatesAnInvalidContourOrAnOutOfBoundsOpening() {
        val points = rectangle(400.0, 300.0)
        val spec = CutSpec(fabric = fabric)
        val collinear = listOf(Vec2(0.0, 0.0), Vec2(100.0, 100.0), Vec2(200.0, 200.0))
        assertEquals(CutProblem.Geometry, calculateCut(collinear, emptyList(), spec).problem)
        assertEquals(CutProblem.Geometry, calculateCut(listOf(points[0], points[2], points[1], points[3]), emptyList(), spec).problem)
        assertEquals(CutProblem.Geometry, calculateCut(points, listOf(points.map { it + Vec2(500.0, 0.0) }), spec).problem)
    }
}
