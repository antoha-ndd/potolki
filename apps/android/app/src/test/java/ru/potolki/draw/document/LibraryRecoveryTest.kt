package ru.potolki.draw.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.geometry.DrawingForms

/**
 * Recovery policy for stored drawings. This is the part that decides whether a surveyor keeps
 * their work after a failed read, so it is checked here without touching Storage.
 */
class LibraryRecoveryTest {
    private val good = DrawingLibrary(
        listOf(
            DrawingDocument(title = "Кухня"),
            DrawingDocument(title = "Зал"),
        )
    )

    private fun decoder(map: Map<String, DrawingLibrary>): (String) -> DrawingLibrary = { raw ->
        map[raw] ?: throw IllegalStateException("не читается")
    }

    @Test
    fun `a readable primary is used as is`() {
        val load = chooseLibrary("good", "backup", decoder(mapOf("good" to good, "backup" to DrawingLibrary())))
        assertEquals(LibrarySource.PRIMARY, load.source)
        assertEquals(good, load.library)
        assertNull("предупреждать не о чем", load.warning)
    }

    @Test
    fun `an unreadable primary falls back to the previous copy`() {
        val load = chooseLibrary("broken", "backup", decoder(mapOf("backup" to good)))
        assertEquals(LibrarySource.BACKUP, load.source)
        assertEquals(good, load.library)
        assertNotNull("замерщик должен узнать про откат", load.warning)
    }

    @Test
    fun `unreadable data is preserved rather than replaced`() {
        val load = chooseLibrary("broken", null, decoder(emptyMap()))
        assertEquals(LibrarySource.EMPTY, load.source)
        assertTrue("испорченный текст нельзя затирать", load.preservedRejectedCopy)
        assertNotNull(load.warning)
    }

    @Test
    fun `an empty store opens a fresh library without alarming the user`() {
        val load = chooseLibrary(null, null, decoder(emptyMap()))
        assertEquals(LibrarySource.EMPTY, load.source)
        assertEquals(1, load.library.drawings.size)
        assertNull("пустое устройство — это не ошибка", load.warning)
        assertTrue(!load.preservedRejectedCopy)
    }

    @Test
    fun `a decoder that returns an empty library still counts as readable`() {
        // decode() only succeeds when at least one drawing was parsed, so an empty result here
        // means a genuinely empty but valid file, which must not trigger the backup path.
        val empty = DrawingLibrary()
        val load = chooseLibrary("valid", "backup", decoder(mapOf("valid" to empty, "backup" to good)))
        assertEquals(LibrarySource.PRIMARY, load.source)
        assertEquals(empty, load.library)
    }

    @Test
    fun `partial damage is reported with a count`() {
        val load = LibraryLoad(good, LibrarySource.PRIMARY, skippedDrawings = 2)
        assertNotNull(load.warning)
        assertTrue("в сообщении должно быть число", load.warning!!.contains("2"))
    }

    @Test
    fun `a skipped drawing count alone does not change the source`() {
        val load = LibraryLoad(good, LibrarySource.PRIMARY, skippedDrawings = 1)
        assertEquals(LibrarySource.PRIMARY, load.source)
        assertEquals(2, load.library.drawings.size)
    }

    @Test
    fun `an edited drawing keeps its place in the library after reload`() {
        // Saving an edit must not move the selection or drop the neighbour.
        val base = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true)
        val library = DrawingLibrary(listOf(DrawingDocument(title = "A", base = base), DrawingDocument(title = "B")))
        val edited = library.drawings.first().copy(title = "A после правки")
        val saved = library.save(edited)
        assertEquals(2, saved.drawings.size)
        assertEquals("A после правки", saved.drawings.first().title)
        assertEquals("B", saved.drawings.last().title)
    }
}
