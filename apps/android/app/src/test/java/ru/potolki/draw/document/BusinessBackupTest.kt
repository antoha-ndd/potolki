package ru.potolki.draw.document

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.production.CatalogItem
import ru.potolki.draw.production.MaterialCatalog

class BusinessBackupTest {
    private val sample = BusinessBackup(1735689600000L, Project().newOrder(),
        MaterialCatalog(items = listOf(CatalogItem("ring", "Монтаж", "Кольцо")), details = mapOf("ring" to mapOf("цена" to "25"))))

    @Test fun preservesActiveOrderAndCatalog() {
        assertEquals(sample, BusinessBackup.decode(sample.encode()))
    }

    @Test fun alteredPayloadAndUnsupportedVersionAreRejected() {
        val raw = JSONObject(sample.encode())
        raw.put("data", raw.getString("data").replace("Кольцо", "Ошибка"))
        assertTrue(runCatching { BusinessBackup.decode(raw.toString()) }.isFailure)
        assertTrue(runCatching { BusinessBackup.decode(JSONObject(sample.encode()).put("version", 200).toString()) }.isFailure)
    }

    @Test fun localCopyPersistsAcrossReopenAndCanBeUpdated() {
        val dir = java.nio.file.Files.createTempDirectory("apriori-copies").toFile()
        try {
            val files = BackupFiles(dir)
            files.write(BackupFiles.Slot.Manual, sample.encode())
            assertEquals(sample, BusinessBackup.decode(BackupFiles(dir).read(BackupFiles.Slot.Manual)))
            val updated = sample.copy(project = sample.project.newOrder())
            files.write(BackupFiles.Slot.Manual, updated.encode())
            assertEquals(updated, BusinessBackup.decode(files.read(BackupFiles.Slot.Manual)))
            assertEquals(1, dir.listFiles()!!.size)
        } finally { dir.listFiles()?.forEach { it.delete() }; dir.delete() }
    }

    @Test fun orderExchangeIsNotAFullBackup() {
        assertTrue(runCatching { BusinessBackup.decode(ProjectArchive.encode(sample.project)) }.isFailure)
    }
}
