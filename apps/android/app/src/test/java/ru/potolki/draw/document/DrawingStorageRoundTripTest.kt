package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.ObjectOutlineKind
import ru.potolki.draw.geometry.SeamReference
import ru.potolki.draw.geometry.SeamSettings
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.geometry.onWall
import ru.potolki.draw.geometry.outlineKind
import ru.potolki.draw.geometry.widthCm
import ru.potolki.draw.geometry.wallPlacement
import ru.potolki.draw.geometry.withDimensions

/**
 * Storage format round trip. Uses the reference org.json implementation from libs-test, because
 * the Android unit test stub returns defaults and cannot prove that anything was stored.
 */
class DrawingStorageRoundTripTest {
    private fun roundTrip(document: DrawingDocument): DrawingDocument {
        val library = DrawingLibrary(listOf(document))
        val restored = DrawingLibraryJson.decode(DrawingLibraryJson.encode(library))
        return restored.current
    }

    private fun fullDocument(): DrawingDocument {
        val rectangle = DrawingContour(
            vertices = DrawingForms.rectangle(400.0, 300.0),
            closed = true,
            measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0),
            diagonals = listOf(Diagonal(0, 2, 500.0)),
            measuredAngles = mapOf(0 to 90.0, 1 to 90.0),
        )
        val wall = rectangle.objectWalls().first { it.index == 2 }
        val cornice = DrawingObject(kind = DrawingObjectKind.CORNICE, position = Vec2(0.0, 0.0))
            .withDimensions(180.0, 12.0)
            .onWall(wall, 200.0, 10.0)
        val cutout = DrawingContour(
            name = "Вырез",
            vertices = DrawingForms.ellipse(60.0, 40.0).map { it + Vec2(150.0, 120.0) },
            closed = true,
            isCutout = true,
            curvedEdges = (0 until 48).toSet(),
        )
        return DrawingDocument(
            title = "Кухня на объекте",
            base = rectangle.copy(curvedEdges = setOf(3), hasPreliminaryCompensation = true),
            contours = listOf(cutout),
            objects = listOf(cornice),
            notes = listOf(DrawingNote(position = Vec2(20.0, 30.0), text = "Проверить шов")),
            seams = listOf(DrawingSeam(start = Vec2(0.0, 100.0), end = Vec2(400.0, 100.0))),
            seamSettings = SeamSettings(SeamReference.Axis.X, listOf(0.0, 100.0), 6.0, 8.0),
            formHistory = listOf(ContourChange("Дуга", rectangle, rectangle.copy(curvedEdges = setOf(3)))),
            levels = listOf(DrawingLevel(Vec2(0.0, 0.0), Vec2(400.0, 300.0), 25.0)),
            euroKraabMarks = listOf(EuroKraabMark(rectangle.id, 1, 2, compensationCm = -2.0)),
        )
    }

    @Test
    fun `a full drawing survives the round trip unchanged`() {
        val original = fullDocument()
        assertEquals(original, roundTrip(original))
    }

    @Test
    fun `measurements curves and flags are preserved`() {
        val restored = roundTrip(fullDocument())
        val base = requireNotNull(restored.base)
        assertEquals(mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0), base.measuredSides)
        assertEquals(mapOf(0 to 90.0, 1 to 90.0), base.measuredAngles)
        assertEquals(listOf(Diagonal(0, 2, 500.0)), base.diagonals)
        assertEquals(setOf(3), base.curvedEdges)
        assertTrue(base.hasPreliminaryCompensation)
        assertEquals(4, base.vertices.size)
    }

    @Test
    fun `object wall attachments and euro kraab corrections are preserved`() {
        val restored = roundTrip(fullDocument())
        val cornice = restored.objects.single()
        assertEquals(DrawingObjectKind.CORNICE, cornice.kind)
        assertEquals(2, cornice.wallPlacement?.wallIndex)
        assertEquals(200.0, requireNotNull(cornice.wallPlacement).alongCm, 1e-6)
        assertEquals(10.0, requireNotNull(cornice.wallPlacement).offsetCm, 1e-6)
        assertEquals(180.0, cornice.widthCm, 1e-6)
        assertEquals(ObjectOutlineKind.RECTANGLE, cornice.outlineKind)
        assertEquals(-2.0, restored.euroKraabMarks.single().compensationCm, 1e-9)
    }

    @Test
    fun `cutouts seams levels and notes survive`() {
        val restored = roundTrip(fullDocument())
        assertEquals(1, restored.contours.count { it.isCutout })
        assertEquals(48, restored.contours.single().curvedEdges.size)
        assertEquals(1, restored.seams.size)
        assertEquals(1, restored.levels.size)
        assertEquals(25.0, restored.levels.single().heightCm, 1e-9)
        assertEquals("Проверить шов", restored.notes.single().text)
        assertEquals(SeamReference.Axis.X, restored.seamSettings.reference)
        assertEquals(listOf(0.0, 100.0), restored.seamSettings.offsetsCm)
    }

    @Test
    fun `geometry is identical after reload`() {
        val original = requireNotNull(fullDocument().base)
        val restored = requireNotNull(roundTrip(fullDocument()).base)
        assertEquals(original.areaCm2, restored.areaCm2, 1e-9)
        assertEquals(original.perimeterCm, restored.perimeterCm, 1e-9)
        assertEquals(original.vertices, restored.vertices)
    }

    @Test
    fun `several drawings keep their order titles and active id`() {
        val base = DrawingLibrary(
            listOf(
                DrawingDocument(title = "Первый"),
                fullDocument(),
                DrawingDocument(title = "Третий"),
            )
        )
        // Activate the middle drawing so the selection, not just the order, is checked.
        val library = base.select(base.drawings[1].id)
        val restored = DrawingLibraryJson.decode(DrawingLibraryJson.encode(library))
        assertEquals(listOf("Первый", "Кухня на объекте", "Третий"), restored.drawings.map { it.title })
        assertEquals(library.activeId, restored.activeId)
        assertEquals("Кухня на объекте", restored.current.title)
    }

    @Test
    fun `one unreadable drawing is skipped and the rest load`() {
        // Encode a good library, then damage a single entry the way a bad write would.
        val good = DrawingLibrary(listOf(DrawingDocument(title = "Целый"), DrawingDocument(title = "Тоже целый")))
        val encoded = DrawingLibraryJson.encode(good)
        val damaged = encoded.replace("\"kind\":\"SPOTLIGHT\"", "\"kind\":\"NOT_A_KIND\"")
        // Corruption here affects nothing, so the library must still load completely.
        assertEquals(2, DrawingLibraryJson.decode(damaged).drawings.size)

        val brokenEntry = encoded.replaceFirst("\"title\":\"Целый\"", "\"title\":null")
        val restored = DrawingLibraryJson.decode(brokenEntry)
        assertEquals("одна битая запись не должна стоить остальных", 1, restored.drawings.size)
        assertEquals("Тоже целый", restored.drawings.single().title)
    }

    @Test
    fun `a fully unreadable library is rejected instead of silently emptied`() {
        assertThrows(org.json.JSONException::class.java) { DrawingLibraryJson.decode("{not json") }
        assertThrows(org.json.JSONException::class.java) { DrawingLibraryJson.decode("{\"drawings\":[]}") }
    }

    @Test
    fun `an unknown active id falls back to the first drawing`() {
        val library = DrawingLibrary(listOf(DrawingDocument(title = "Первый"), DrawingDocument(title = "Второй")))
        // Replace only the activeId field: a global replace would rename the drawing itself.
        val encoded = DrawingLibraryJson.encode(library)
            .replace("\"activeId\":\"${library.activeId}\"", "\"activeId\":\"потерянный\"")
        val restored = DrawingLibraryJson.decode(encoded)
        assertEquals("Первый", restored.current.title)
        assertNotNull(restored.current.id)
        assertNull(restored.drawings.firstOrNull { it.id == "потерянный" })
    }
}
