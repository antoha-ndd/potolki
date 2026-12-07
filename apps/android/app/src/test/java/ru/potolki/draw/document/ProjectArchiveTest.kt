package ru.potolki.draw.document

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ProjectArchiveTest {
    @Test fun archiveRestoresOrdersAndKeepsLocalChangesOnConflict() {
        val client = Client(lastName = "Петров")
        val drawing = DrawingDocument(title = "Кухня", notes = listOf(DrawingNote(position = ru.potolki.draw.geometry.Vec2(45.0, 60.0), text = "Вентиляция")))
        val order = Order(number = 12, clientId = client.id, ceilings = listOf(drawing))
        val original = Project(listOf(order), clients = ClientDirectory(listOf(client)))
        val imported = ProjectArchive.decode(ProjectArchive.encode(original))
        assertEquals(original, imported)
        val edited = original.save(original.current.copy(comment = "Новый замер"))
        assertEquals(edited, ProjectArchive.merge(edited, imported, false))
        assertEquals(original, ProjectArchive.merge(edited, imported, true))
    }

    @Test fun damagedCeilingRejectsWholeImport() {
        val json = JSONObject(ProjectArchive.encode(Project()))
        json.getJSONObject("project").getJSONArray("orders").getJSONObject(0)
            .getJSONArray("ceilings").put("повреждено")
        assertTrue(runCatching { ProjectArchive.decode(json.toString()) }.isFailure)
    }

    @Test fun migrationFallsBackToIntactCopy() {
        val p = Project()
        val backup = ProjectJson.encode(p)
        assertEquals(p, readLegacyProject("{}", backup)?.first)
        assertTrue(readLegacyProject(null, backup)!!.second)
        assertNull(readLegacyProject("broken", null))
    }

    @Test fun pdfUsesTopLeftOrigin() {
        assertTrue(pdfPlanY(225.0, 300.0, 100.0, 2.0) < pdfPlanY(25.0, 300.0, 100.0, 2.0))
    }
}
