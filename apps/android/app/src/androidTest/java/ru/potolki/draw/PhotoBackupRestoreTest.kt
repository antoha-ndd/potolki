package ru.potolki.draw

import android.test.InstrumentationTestCase
import androidx.room.Room
import ru.potolki.draw.document.BusinessBackup
import ru.potolki.draw.document.Project
import ru.potolki.draw.document.db.AppDatabase
import ru.potolki.draw.document.db.PhotoEntity
import ru.potolki.draw.document.db.RoomProjectRepository
import ru.potolki.draw.photo.OrderPhoto
import ru.potolki.draw.photo.PhotoBackup
import ru.potolki.draw.photo.PhotoLinks
import ru.potolki.draw.production.MaterialCatalog

@Suppress("DEPRECATION")
class PhotoBackupRestoreTest : InstrumentationTestCase() {
    fun testRestoreReplacesPhotoRowsAndOlderBackupsKeepThem() {
        val context = instrumentation.targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repository = RoomProjectRepository(context, db)
            val project = Project()
            val order = project.current
            val photo = OrderPhoto("saved", 1, PhotoLinks().toggleDrawing(order.id, order.activeCeilingId))
            val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte())
            val saved = PhotoBackup.fromJpeg(photo, jpeg)
            val backup = BusinessBackup(1, project, MaterialCatalog(), listOf(saved))

            db.photoDao().insert(PhotoEntity("previous", 0, PhotoLinks().encode(), jpeg))
            repository.restoreBackup(BusinessBackup.decode(backup.encode()))
            assertEquals(listOf(photo), db.photoDao().headers().map { it.toPhoto() })
            assertTrue(jpeg.contentEquals(requireNotNull(db.photoDao().jpeg(photo.id))))
            assertEquals(listOf(saved), repository.captureBackup().photos)

            repository.restoreBackup(backup.copy(photos = null))
            assertEquals(listOf(photo), db.photoDao().headers().map { it.toPhoto() })
        } finally { db.close() }
    }
}
