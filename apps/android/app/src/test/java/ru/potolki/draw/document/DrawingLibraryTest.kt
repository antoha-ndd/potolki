package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.DrawingForms

class DrawingLibraryTest {
    private fun libraryOf(vararg titles: String): DrawingLibrary {
        var library = DrawingLibrary(listOf(DrawingDocument(title = titles.first())))
        for (title in titles.drop(1)) library = library.newDrawing(title)
        return library
    }

    @Test
    fun `creating a drawing appends and activates it`() {
        val library = libraryOf("Первый").newDrawing("Кухня")
        assertEquals(2, library.drawings.size)
        assertEquals("Кухня", library.current.title)
        assertEquals(library.drawings.last().id, library.activeId)
    }

    @Test
    fun `switching keeps every drawing untouched`() {
        val library = libraryOf("A", "B", "C")
        val first = library.drawings.first()
        val switched = library.select(first.id)
        assertEquals(first.id, switched.activeId)
        assertEquals(3, switched.drawings.size)
        assertEquals(library.drawings, switched.drawings)
        // An unknown id must not move the selection.
        assertEquals(switched.activeId, switched.select("missing").activeId)
    }

    @Test
    fun `renaming replaces only the title`() {
        val library = libraryOf("Старое")
        val id = library.activeId
        val renamed = library.rename(id, "  Гостиная  ")
        assertEquals("Гостиная", renamed.current.title)
        assertEquals(id, renamed.current.id)
        assertEquals(library.current.base, renamed.current.base)
        // Blank titles and unknown drawings are ignored.
        assertEquals(renamed, renamed.rename(id, "   "))
        assertEquals(renamed, renamed.rename("missing", "Другое"))
    }

    @Test
    fun `renaming keeps the title within a sane length`() {
        val library = libraryOf("A")
        val renamed = library.rename(library.activeId, "я".repeat(200))
        assertEquals(80, renamed.current.title.length)
    }

    @Test
    fun `removing the active drawing selects a neighbour`() {
        val library = libraryOf("A", "B", "C")
        val middle = library.drawings[1]
        val onMiddle = library.select(middle.id)
        val removed = onMiddle.remove(middle.id)
        assertEquals(2, removed.drawings.size)
        assertTrue(removed.drawings.none { it.id == middle.id })
        assertNotEquals(middle.id, removed.activeId)
        assertTrue(removed.drawings.any { it.id == removed.activeId })
    }

    @Test
    fun `removing a background drawing does not change the active one`() {
        val library = libraryOf("A", "B")
        val active = library.activeId
        val background = library.drawings.first { it.id != active }
        val removed = library.remove(background.id)
        assertEquals(active, removed.activeId)
        assertEquals(1, removed.drawings.size)
    }

    @Test
    fun `the last drawing cannot be removed`() {
        val library = libraryOf("Единственный")
        val removed = library.remove(library.activeId)
        assertEquals(1, removed.drawings.size)
        assertEquals(library.activeId, removed.activeId)
        assertEquals(library, removed)
        // An unknown id is also a no-op.
        assertEquals(library, library.remove("missing"))
    }

    @Test
    fun `saving edits into a stored drawing keeps the library consistent`() {
        // Saving replaces the matching drawing in place and does not move the selection.
        val library = libraryOf("A", "B")
        val other = library.drawings.first { it.id != library.activeId }
        val activeBefore = library.activeId
        val edited = other.copy(
            title = "С правкой",
            base = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true),
        )
        val saved = library.save(edited)
        assertEquals(2, saved.drawings.size)
        assertEquals("выбор не должен меняться", activeBefore, saved.activeId)
        val stored = saved.drawings.first { it.id == other.id }
        assertEquals("С правкой", stored.title)
        assertEquals(12.0, stored.base!!.areaCm2 / 10_000.0, 0.005)
    }

    @Test
    fun `saving a new document appends it and switches to it`() {
        val library = libraryOf("A")
        val fresh = DrawingDocument(title = "Новый")
        val saved = library.save(fresh)
        assertEquals(2, saved.drawings.size)
        assertEquals(fresh.id, saved.activeId)
        assertEquals("Новый", saved.current.title)
    }

    /**
     * Storage round trip is exercised on the device: the JVM test stub of android.org.json
     * returns defaults instead of storing values, so encoding cannot be checked here.
     */
}
