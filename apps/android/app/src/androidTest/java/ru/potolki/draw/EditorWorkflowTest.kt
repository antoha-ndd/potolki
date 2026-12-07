package ru.potolki.draw

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.test.InstrumentationTestCase
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.room.Room
import ru.potolki.draw.document.*
import ru.potolki.draw.document.db.*
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.production.MaterialCatalog
import ru.potolki.draw.ui.SketchEditor
import ru.potolki.draw.ui.theme.PotolkiTheme
import java.io.File

@Suppress("DEPRECATION")
class EditorWorkflowTest : InstrumentationTestCase() {
    private val context get() = instrumentation.targetContext

    fun testUnreadableRoomRowsSurviveRepeatedOpening() {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = RoomProjectRepository(context, db)
            val project = repo.loadProject().project
            val row = db.ceilingDao().all().single()
            db.ceilingDao().upsert(row.copy(data = "{"))
            repeat(2) { assertTrue(repo.loadProject().readOnly) }
            assertEquals("{", db.ceilingDao().all().single().data)
            assertEquals(project.current.id, db.orderDao().all().single().id)
        } finally { db.close() }
    }

    fun testLargeOrderCommentLeavesCeilingRowsUntouched() {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = RoomProjectRepository(context, db)
            val order = Order(ceilings = List(100) { DrawingDocument(title = "Потолок " + it) })
            val before = Project(listOf(order))
            repo.saveProject(before, null)
            for (event in listOf("UPDATE", "INSERT", "DELETE")) {
                db.openHelper.writableDatabase.execSQL("CREATE TRIGGER guard_" + event + " BEFORE " + event +
                    " ON ceilings BEGIN SELECT RAISE(ABORT, 'unexpected ceiling write'); END")
            }
            val started = SystemClock.elapsedRealtime()
            repeat(50) { repo.updateComment(order.id, "а".repeat(it + 1)) }
            val elapsed = SystemClock.elapsedRealtime() - started
            assertEquals("а".repeat(50), db.orderDao().byId(order.id)!!.comment)
            repo.saveProject(before.save(order.copy(comment = "Готово")), before)
            assertEquals(100, db.ceilingDao().all().size)
            android.util.Log.i("AprioriChecks", "100 ceilings, 50 comment writes: " + elapsed + " ms (in-memory Room)")
        } finally { db.close() }
    }

    fun testBackupScreenCreatesPreviewsAndRestoresLocalCopy() {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dir = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "backups-").toFile()
        val isolated = object : android.content.ContextWrapper(context) {
            override fun getNoBackupFilesDir(): File = dir
        }
        val repo = RoomProjectRepository(isolated, db)
        val store = DrawingStore(isolated, repo)
        val first = BusinessBackup(1000L, Project().newOrder(), MaterialCatalog())
        repo.restoreBackup(first)
        store.loadProject()
        val restored = java.util.concurrent.CountDownLatch(1)
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        try {
            instrumentation.runOnMainSync {
                activity.setContent {
                    PotolkiTheme(darkTheme = false) {
                        ru.potolki.draw.ui.BackupsScreen(store, false, null) { backup ->
                            store.restoreBackup(backup, preserveRaw = false)
                            restored.countDown()
                        }
                    }
                }
            }
            click("Создать копию на устройстве")
            click("Выбрать копию на устройстве")
            val newer = first.project.newOrder()
            store.saveProject(newer)
            click("Отмена")
            assertEquals(newer, store.loadProject())
            click("Выбрать копию на устройстве")
            click("Заменить данные и восстановить")
            assertTrue(restored.await(10, java.util.concurrent.TimeUnit.SECONDS))
            assertEquals(first.project, store.loadProject())
            val before = BusinessBackup.decode(store.backupFiles.read(store.previousBackupSlot()!!))
            assertEquals(newer, before.project)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
            db.close()
            dir.deleteRecursively()
        }
    }

    fun testBackupRestoresExactProjectAndCatalogAndRollsBackOnFailure() {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = RoomProjectRepository(context, db)
            val snapshot = BusinessBackup(1000L, Project().newOrder(), MaterialCatalog(
                items = listOf(ru.potolki.draw.production.CatalogItem("part", "Монтаж", "Кольцо"))))
            repo.restoreBackup(snapshot, BackupFiles.Slot.BeforeRestore)
            val original = repo.captureBackup()
            assertEquals(snapshot.project, original.project)
            assertEquals(snapshot.catalog, original.catalog)
            val other = BusinessBackup(2000L, Project(), MaterialCatalog())
            db.openHelper.writableDatabase.execSQL("CREATE TRIGGER stop_restore BEFORE UPDATE ON meta BEGIN SELECT RAISE(ABORT, 'test'); END")
            assertTrue(runCatching { repo.restoreBackup(other, BackupFiles.Slot.Alternate) }.isFailure)
            assertEquals(BackupFiles.Slot.BeforeRestore, repo.previousBackupSlot())
            assertEquals(snapshot.project, repo.captureBackup().project)
            assertEquals(snapshot.catalog, repo.captureBackup().catalog)
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER stop_restore")
            repo.restoreBackup(other, BackupFiles.Slot.Alternate)
            assertEquals(BackupFiles.Slot.Alternate, repo.previousBackupSlot())
            assertEquals(other.project, repo.loadProject().project)
            assertEquals(other.catalog, repo.captureBackup().catalog)
        } finally { db.close() }
    }

    fun testImportedCeilingCanMoveBetweenOrders() {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val repo = RoomProjectRepository(context, db)
            val a = Order(number = 1)
            val b = Order(number = 2).addCeiling("Переносимый потолок")
            val before = Project(listOf(a, b))
            repo.saveProject(before, null)
            val moved = b.current
            val after = before.save(a.save(moved)).save(b.removeCeiling(moved.id))
            repo.saveProject(after, before)
            val loaded = repo.loadProject()
            assertFalse(loaded.readOnly)
            assertEquals(after, loaded.project)
        } finally { db.close() }
    }

    fun testDraftSurvivesReopeningAndPreservesSavedDrawing() {
        val base = DrawingDocument(title = "Сохранённый потолок")
        val edited = base.copy(title = "Черновой потолок")
        val drafts = DrawingDrafts(context)
        drafts.write(base, edited)
        assertEquals(edited, DrawingDrafts(context).read(base))
        assertNull(drafts.read(base.copy(title = "Другая сохранённая версия")))
        drafts.discard(base.id)
        assertNull(drafts.read(base))
    }

    fun testPdfOrientationOnAsymmetricCeiling() {
        val points = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0),
            Vec2(200.0, 300.0), Vec2(200.0, 150.0), Vec2(0.0, 150.0))
        val doc = DrawingDocument(base = DrawingContour(vertices = points, closed = true, fixedGeometry = true))
        val file = File.createTempFile("plan", ".pdf", context.cacheDir)
        try {
            file.outputStream().use { DrawingPdfExport.write(doc, points, it) }
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                renderer.openPage(0).use { page ->
                    val image = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    assertEquals(Color.WHITE, image.getPixel(180, 215))
                    assertEquals(Color.rgb(242, 247, 253), image.getPixel(180, 380))
                    image.recycle()
                }
            }
        } finally { file.delete() }
    }

    fun testAddFormSaveReopenAndExport() {
        val store = DrawingStore(context)
        val project = store.loadProject()
        val contour = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true, fixedGeometry = true)
        val doc = DrawingDocument(title = "Тест формы", base = contour)
        val order = Order(ceilings = listOf(doc))
        val start = project.save(order)
        store.saveProject(start)
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        try {
            instrumentation.runOnMainSync {
                activity.setContent {
                    PotolkiTheme(darkTheme = false) {
                        SketchEditor(doc, listOf(doc), MaterialCatalog(), { true }, { updated ->
                            store.saveProject(start.save(order.save(updated)))
                            true
                        }, { _, _ -> false }, {})
                    }
                }
            }
            click("Формы")
            click("Срез")
            setFirstDimension("45")
            if (find("Свернуть параметры") != null) {
                click("Свернуть параметры")
                click("Развернуть параметры")
            }
            click("Готово")
            click("Объекты")
            click("Люстра")
            click("Готово")
            click("Сохранить")
            instrumentation.waitForIdleSync()
            val saved = DrawingStore(context).loadProject().orders.single { it.id == order.id }.current
            assertEquals(5, saved.base!!.vertices.size)
            assertEquals(1, saved.formHistory.size)
            assertEquals(1, saved.objects.size)
            val output = java.io.ByteArrayOutputStream()
            DrawingPdfExport.write(saved, saved.base!!.vertices, output)
            assertTrue(output.size() > 100)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
            store.saveProject(store.loadProject().remove(order.id))
        }
    }

    private fun setFirstDimension(value: String) {
        val deadline = SystemClock.uptimeMillis() + 8_000
        while (SystemClock.uptimeMillis() < deadline) {
            val root = instrumentation.uiAutomation.rootInActiveWindow
            val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
            if (root != null) queue.add(root)
            while (!queue.isEmpty()) {
                val node = queue.removeFirst()
                if (node.isEditable && node.isVisibleToUser) {
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    val args = android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
                    assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args))
                    instrumentation.waitForIdleSync()
                    return
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
            }
            SystemClock.sleep(120)
        }
        fail("Поле размера не найдено")
    }

    private fun find(label: String): AccessibilityNodeInfo? {
        val root = instrumentation.uiAutomation.rootInActiveWindow ?: return null
        fun visit(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (node.isVisibleToUser && (node.text?.toString() == label || node.contentDescription?.toString() == label)) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it) }?.let { return it }
            return null
        }
        return visit(root)
    }

    private fun click(label: String) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < deadline) {
            var node = find(label)
            while (node != null) {
                if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    instrumentation.waitForIdleSync()
                    return
                }
                node = node.parent
            }
            SystemClock.sleep(120)
        }
        fail("Команда не найдена: " + label)
    }
}
