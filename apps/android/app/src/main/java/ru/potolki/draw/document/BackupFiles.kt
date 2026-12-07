package ru.potolki.draw.document

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal class BackupFiles(private val directory: File) {
    enum class Slot(val filename: String) {
        Manual("manual.json"), BeforeRestore("before-restore.json"), Alternate("before-restore-alt.json"), Recovery("original-records.json")
    }

    fun exists(slot: Slot) = File(directory, slot.filename).isFile
    fun read(slot: Slot): String = File(directory, slot.filename).readText(Charsets.UTF_8)

    fun write(slot: Slot, data: String) {
        Files.createDirectories(directory.toPath())
        val pending = File.createTempFile("writing-", ".tmp", directory)
        try {
            pending.outputStream().use { out ->
                out.write(data.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            Files.move(pending.toPath(), File(directory, slot.filename).toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { pending.delete() }
    }
}
