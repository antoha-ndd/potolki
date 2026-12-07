package ru.potolki.draw.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.potolki.draw.document.BackupFiles.Slot
import ru.potolki.draw.document.BusinessBackup
import ru.potolki.draw.document.DrawingStore
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun BackupsScreen(store: DrawingStore, readOnly: Boolean, restoreResult: String?, onRestore: (BusinessBackup) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val files = store.backupFiles
    var manual by remember { mutableStateOf(files.exists(Slot.Manual)) }
    val previous by produceState<Slot?>(null, store) {
        value = withContext(Dispatchers.IO) { runCatching { store.previousBackupSlot() }.getOrNull() }
    }
    val original = remember { files.exists(Slot.Recovery) }
    var selected by remember { mutableStateOf<BusinessBackup?>(null) }
    var message by remember { mutableStateOf(restoreResult) }
    var busy by remember { mutableStateOf(false) }

    fun runJob(block: suspend () -> String?) {
        if (busy) return
        busy = true
        selected = null
        message = null
        scope.launch {
            try { message = block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val cause = (e as? java.util.concurrent.ExecutionException)?.cause ?: e
                message = "Не удалось выполнить операцию. " + when (cause) {
                    is IllegalArgumentException -> cause.message.orEmpty()
                    is org.json.JSONException -> "Файл неполный или имеет неверный формат."
                    else -> "Проверьте доступ к файлу и свободное место."
                }
            } finally { busy = false }
        }
    }

    fun preview(slot: Slot) = runJob {
        selected = withContext(Dispatchers.IO) { BusinessBackup.decode(files.read(slot)) }
        null
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runJob {
            withContext(Dispatchers.IO) {
                val raw = store.captureBackup().encode()
                requireNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use { it.write(raw) }
            }
            "Резервная копия сохранена в файл"
        }
    }
    val exportOriginal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runJob {
            withContext(Dispatchers.IO) {
                requireNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use { it.write(files.read(Slot.Recovery)) }
            }
            "Исходные записи сохранены в файл"
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runJob {
            selected = withContext(Dispatchers.IO) {
                requireNotNull(resolver.openInputStream(uri)).bufferedReader(Charsets.UTF_8).use { BusinessBackup.decode(it.readText()) }
            }
            null
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Резервные копии", style = MaterialTheme.typography.titleLarge)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Text(it) }
        val backup = selected
        if (backup != null) {
            val date = Instant.ofEpochMilli(backup.createdAt).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
            Text("Копия от $date", style = MaterialTheme.typography.titleMedium)
            Text("Заказов: ${backup.project.orders.size} · потолков: ${backup.project.orders.sumOf { it.ceilings.size }} · клиентов: ${backup.project.clients.clients.size}")
            Text("Полотен: ${backup.catalog.fabrics.size} · профилей: ${backup.catalog.profiles.size} · прочих материалов: ${backup.catalog.items.size}")
            backup.photos?.let { Text("Фотографий: ${it.size}") }
            Text(if (backup.photos != null) "Копия заменит сохранённые заказы, чертежи, клиентов, материалы и фотографии."
                else "Копия заменит сохранённые заказы, чертежи, клиентов и материалы.")
            Text(if (readOnly) "Перед заменой приложение сохранит исходные записи для выгрузки."
                 else "Текущее состояние будет доступно в разделе «До восстановления».")
            Button({ onRestore(backup) }, enabled = !busy) { Text("Заменить данные и восстановить") }
            TextButton({ selected = null }, enabled = !busy) { Text("Отмена") }
        } else {
            if (!readOnly) {
                Text("Сохранить копию", style = MaterialTheme.typography.titleMedium)
                Text("В копию входят сохранённые заказы, чертежи, фотографии, клиенты и справочник материалов.")
                Button({ runJob {
                    withContext(Dispatchers.IO) { files.write(Slot.Manual, store.captureBackup().encode()) }
                    manual = true
                    "Копия на устройстве сохранена"
                } }, enabled = !busy) { Text(if (manual) "Обновить копию на устройстве" else "Создать копию на устройстве") }
                OutlinedButton({
                    val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
                    export.launch("Априори-копия-$time.json")
                }, enabled = !busy) { Text("Сохранить копию в файл") }
                HorizontalDivider()
            }
            Text("Восстановить данные", style = MaterialTheme.typography.titleMedium)
            if (manual) OutlinedButton({ preview(Slot.Manual) }, enabled = !busy) { Text("Выбрать копию на устройстве") }
            OutlinedButton({ open.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, enabled = !busy) { Text("Выбрать файл копии") }
            previous?.let { slot -> OutlinedButton({ preview(slot) }, enabled = !busy) { Text("До восстановления") } }
            if (original) OutlinedButton({ exportOriginal.launch("Априори-исходные-записи.json") }, enabled = !busy) {
                Text("Выгрузить исходные записи")
            }
        }
    }
}
