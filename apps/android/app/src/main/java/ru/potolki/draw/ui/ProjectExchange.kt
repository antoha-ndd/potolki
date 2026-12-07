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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.potolki.draw.document.Project
import ru.potolki.draw.document.ProjectArchive

@Composable
internal fun ProjectExchange(project: Project, readOnly: Boolean, recovery: () -> String, save: (Project) -> Boolean) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var incoming by remember { mutableStateOf<Project?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun job(block: suspend () -> String) {
        busy = true
        scope.launch {
            try { message = block() } catch (e: Exception) {
                message = "Не удалось выполнить операцию. " + (e.localizedMessage ?: "Проверьте выбранный файл.")
            } finally { busy = false }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) job {
            withContext(Dispatchers.IO) {
                val data = if (readOnly) recovery() else ProjectArchive.encode(project)
                requireNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use { it.write(data) }
            }
            "Файл сохранён"
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) job {
            incoming = withContext(Dispatchers.IO) {
                requireNotNull(resolver.openInputStream(uri)).bufferedReader(Charsets.UTF_8).use { ProjectArchive.decode(it.readText()) }
            }
            "Проверьте состав архива перед импортом"
        }
    }
    fun acceptArchive(archive: Project, replace: Boolean) = job {
        val merged = ProjectArchive.merge(project, archive, replace)
        if (save(merged)) { incoming = null; "Архив импортирован" } else "Не удалось записать заказы"
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Обмен данными", style = MaterialTheme.typography.titleLarge)
        if (readOnly) Text("Доступна копия исходных записей для восстановления.")
        else Text("Архив содержит заказы, клиентов и чертежи всех потолков.")
        Button({ export.launch(if (readOnly) "Априори-восстановление.json" else "Априори-заказы.json") }, enabled = !busy) {
            Text(if (readOnly) "Сохранить исходные записи" else "Сохранить архив")
        }
        if (!readOnly) OutlinedButton({ incoming = null; open.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, enabled = !busy) {
            Text("Открыть архив")
        }
        message?.let { Text(it) }
        incoming?.let { archive ->
            val ids = project.orders.map { it.id }.toSet()
            val clients = project.clients.clients.map { it.id }.toSet()
            val matching = archive.orders.count { it.id in ids }
            val matchingClients = archive.clients.clients.count { it.id in clients }
            Text("Заказов в архиве: ${archive.orders.size}, потолков: ${archive.orders.sumOf { it.ceilings.size }}, клиентов: ${archive.clients.clients.size}.")
            Text("Совпадают по идентификатору: заказов — $matching, клиентов — $matchingClients.")
            Button({ acceptArchive(archive, false) }, enabled = !busy) { Text("Добавить новые записи") }
            if (matching + matchingClients > 0) OutlinedButton({ acceptArchive(archive, true) }, enabled = !busy) { Text("Добавить новые и заменить совпавшие") }
            TextButton({ incoming = null; message = null }, enabled = !busy) { Text("Отмена") }
        }
    }
}
