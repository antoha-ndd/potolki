package ru.potolki.draw.photo

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.BusinessBackup
import ru.potolki.draw.document.Project
import ru.potolki.draw.production.MaterialCatalog

class PhotoLinksTest {
    @Test fun selectingDrawingReplacesOnlyTheDrawingForThisOrder() {
        val links = PhotoLinks().toggleDrawing("first", "old").toggleDrawing("second", "keep")
        val selected = links.selectDrawing("first", "new")
        assertEquals(setOf("first"), selected.orders)
        assertEquals(setOf(PhotoDrawing("first", "new"), PhotoDrawing("second", "keep")), selected.drawings)
    }

    @Test fun drawingLinksAlsoMakeThePhotoVisibleOnTheParentOrder() {
        val links = PhotoLinks().toggleOrder("first").toggleDrawing("second", "ceiling")
        assertTrue(links.belongsTo("first"))
        assertTrue(links.belongsTo("second"))
        assertTrue(links.belongsTo("second", "ceiling"))
        assertFalse(links.belongsTo("second", "other"))
        assertFalse(links.toggleDrawing("second", "ceiling").belongsTo("second"))
        assertEquals(links, PhotoLinks.decode(links.encode()))
    }

    @Test fun missingOrdersAndDrawingsAreHiddenUntilTheyReturn() {
        val links = PhotoLinks().toggleOrder("removed").toggleDrawing("order", "removed").toggleDrawing("order", "present")
        val visible = links.forExistingTargets(mapOf("order" to setOf("present")))
        assertEquals(PhotoLinks(drawings = setOf(PhotoDrawing("order", "present"))), visible)
        assertTrue(links.belongsTo("removed"))
        assertTrue(links.belongsTo("order", "removed"))
    }

    @Test fun photoBytesAndRelationshipsRoundTripInABusinessBackup() {
        val photo = OrderPhoto("image", 123, PhotoLinks().toggleOrder("order").toggleDrawing("order", "drawing"), "Замер кухни")
        val snapshot = PhotoBackup.fromJpeg(photo, byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte()))
        val backup = BusinessBackup(123, Project(), MaterialCatalog(), listOf(snapshot))
        val restored = BusinessBackup.decode(backup.encode())
        assertEquals(listOf(snapshot), restored.photos)
        assertArrayEquals(snapshot.jpeg(), restored.photos!!.single().jpeg())
        assertNull(BusinessBackup.decode(backup.copy(photos = null).encode()).photos)
    }
}
