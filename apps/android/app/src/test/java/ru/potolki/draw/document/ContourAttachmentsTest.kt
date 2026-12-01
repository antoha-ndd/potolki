package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.potolki.draw.geometry.*

class ContourAttachmentsTest {
    private val original = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true)

    @Test fun `inserting a point keeps attachments on the corresponding walls and undo restores them`() {
        val walls = original.objectWalls()
        val cornice = DrawingObject(kind = DrawingObjectKind.CORNICE, position = Vec2(0.0, 0.0))
            .withDimensions(50.0, 10.0).onWall(walls[0], 300.0, 10.0)
        val window = DrawingObject(kind = DrawingObjectKind.WINDOW, position = Vec2(0.0, 0.0))
            .withDimensions(50.0, 10.0).onWall(walls[1], 100.0, 0.0)
        val profile = DrawingObject(kind = DrawingObjectKind.PROFILE, position = Vec2(0.0, 0.0))
            .onWholeWall(walls[0], 0.0)
        val settings = SeamSettings(SeamReference.Diagonal(0, 2), listOf(40.0))
        val doc = DrawingDocument(base = original, objects = listOf(cornice, window, profile), seamSettings = settings)
        val after = DrawingContour(vertices = DrawingEdits.insertPoint(original.vertices, 0, 100.0), closed = true)

        val edited = doc.withContourEdit("Добавить точку", original, after, sameVertexOrder = false)

        assertEquals(1, edited.objects[0].wallPlacement?.wallIndex)
        assertEquals(200.0, requireNotNull(edited.objects[0].wallPlacement).alongCm, 1e-6)
        assertEquals(cornice.position, edited.objects[0].position)
        assertEquals(2, edited.objects[1].wallPlacement?.wallIndex)
        assertEquals(window.position, edited.objects[1].position)
        assertNull(edited.objects[2].wallPlacement)
        assertEquals(profile.position, edited.objects[2].position)
        assertEquals(SeamReference.Diagonal(0, 3), edited.seamSettings.reference)
        assertEquals(doc, edited.removeLastContourEdit(edited.formHistory.last()))
    }

    @Test fun `wall movement carries the fixture and retains its offset`() {
        val fixture = DrawingObject(kind = DrawingObjectKind.SPOTLIGHT, position = Vec2(0.0, 0.0))
            .onWall(original.objectWalls()[0], 120.0, 25.0)
        val doc = DrawingDocument(base = original, objects = listOf(fixture))
        val after = DrawingContour(vertices = DrawingEdits.shiftWall(original.vertices, 0, 20.0), closed = true)

        val edited = doc.withContourEdit("Сдвиг стены", original, after, sameVertexOrder = true)

        assertEquals(Vec2(120.0, 45.0), edited.objects.single().position)
        assertEquals(fixture.wallPlacement, edited.objects.single().wallPlacement)
        assertEquals(doc, edited.removeLastContourEdit(edited.formHistory.last()))
    }

    @Test fun `missing seam reference clears offsets and retains shrink settings`() {
        val settings = SeamSettings(SeamReference.Wall(0), listOf(40.0), 6.0, 8.0)
        val doc = DrawingDocument(base = original, seamSettings = settings)
        val after = DrawingContour(vertices = DrawingEdits.deleteCorner(original.vertices, 0), closed = true)
        val edited = doc.withContourEdit("Удалить угол", original, after, sameVertexOrder = false)

        assertEquals(settings.copy(offsetsCm = emptyList()), edited.seamSettings)
        assertEquals(settings, edited.removeLastContourEdit(edited.formHistory.last()).seamSettings)
    }

    @Test fun `shortened wall detaches an opening too wide to fit`() {
        val window = DrawingObject(kind = DrawingObjectKind.WINDOW, position = Vec2(0.0, 0.0))
            .withDimensions(250.0, 10.0).onWall(original.objectWalls()[1], 150.0, 0.0)
        val doc = DrawingDocument(base = original, objects = listOf(window))
        val after = DrawingContour(vertices = DrawingEdits.shiftWall(original.vertices, 0, 100.0), closed = true)

        val edited = doc.withContourEdit("Сдвиг стены", original, after, sameVertexOrder = true)

        assertNull(edited.objects.single().wallPlacement)
        assertEquals(window.position, edited.objects.single().position)
        assertEquals(doc, edited.removeLastContourEdit(edited.formHistory.last()))
    }
}
