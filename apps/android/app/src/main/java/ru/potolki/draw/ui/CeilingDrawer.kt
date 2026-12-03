package ru.potolki.draw.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.potolki.draw.R
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.RoomNames

private enum class NameMode { New, Rename }

@Composable
internal fun CeilingDrawer(
    open: Boolean,
    current: DrawingDocument,
    currentMeasurements: DrawingMeasurements,
    ceilings: List<DrawingDocument>,
    dirty: Boolean,
    onClose: () -> Unit,
    onMove: (CeilingDestination, DrawingDocument?) -> Boolean,
    onRename: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    var pending by remember { mutableStateOf<CeilingDestination?>(null) }
    var nameMode by remember { mutableStateOf<NameMode?>(null) }
    var name by remember { mutableStateOf("") }
    var commercial by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }

    LaunchedEffect(open) {
        if (!open) {
            pending = null
            nameMode = null
            error = false
        }
    }

    fun back() {
        focus.clearFocus()
        error = false
        when {
            pending != null -> pending = null
            nameMode != null -> nameMode = null
            else -> onClose()
        }
    }

    fun editName(mode: NameMode) {
        error = false
        name = if (mode == NameMode.Rename) current.title else ""
        commercial = false
        nameMode = mode
    }

    fun move(destination: CeilingDestination, edited: DrawingDocument?) {
        if (moving) return
        moving = true
        if (!onMove(destination, edited)) {
            moving = false
            error = true
        }
    }

    fun request(destination: CeilingDestination) {
        focus.clearFocus()
        error = false
        if (dirty) pending = destination else move(destination, null)
    }

    BackHandler(enabled = open) { back() }
    ModalDrawerSheet {
        Column(Modifier.fillMaxHeight().imePadding().padding(horizontal = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when {
                        pending != null -> "Несохранённые правки"
                        nameMode == NameMode.New -> "Новый потолок"
                        nameMode == NameMode.Rename -> "Название потолка"
                        else -> "Потолки заказа"
                    },
                    Modifier.weight(1f).padding(start = 4.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton({ back() }) {
                    Text(if (pending == null && nameMode == null) "Закрыть" else "Назад")
                }
            }
            if (error) {
                Text(
                    "Не удалось открыть потолок. Попробуйте ещё раз.",
                    Modifier.padding(4.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            val destination = pending
            when {
                destination != null -> LazyColumn {
                    item {
                        Text(
                            "Сохранить правки в потолке «${current.title}» перед переходом?",
                            Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        )
                        Button({ move(destination, current) }, Modifier.fillMaxWidth(), colors = aprioriButtonColors()) { Text("Сохранить и перейти") }
                        TextButton({ move(destination, null) }, Modifier.fillMaxWidth()) {
                            Text("Перейти без сохранения")
                        }
                    }
                }
                nameMode != null -> {
                    val renaming = nameMode == NameMode.Rename
                    CeilingNameEditor(
                        name, { name = it.take(80); error = false },
                        commercial, { commercial = it },
                        placeholder = "Потолок ${ceilings.size + 1}",
                        create = !renaming,
                        onConfirm = {
                            focus.clearFocus()
                            if (renaming) {
                                onRename(name.trim())
                                nameMode = null
                            } else {
                                request(CeilingDestination.New(name))
                            }
                        },
                    )
                }
                else -> {
                    FilledTonalButton({ editName(NameMode.New) }, Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                        Text("Добавить потолок")
                    }
                    LazyColumn(Modifier.weight(1f)) {
                        items(ceilings, key = { it.id }) { saved ->
                            val selected = current.id == saved.id
                            val ceiling = if (selected) current else saved
                            val measured = if (selected) currentMeasurements else remember(saved.base, saved.contours) {
                                drawingMeasurements(saved.base, saved.contours)
                            }
                            NavigationDrawerItem(
                                selected = selected,
                                onClick = {
                                    if (selected) onClose() else request(CeilingDestination.Existing(saved.id))
                                },
                                icon = { CeilingThumbnail(ceiling, measured, Modifier.width(48.dp).height(36.dp)) },
                                label = {
                                    Column {
                                        Text(ceiling.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            measured.areaLabel?.let { "Готов · $it" } ?: measured.statusLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                },
                            )
                            if (selected) {
                                TextButton({ editName(NameMode.Rename) }, Modifier.padding(start = 12.dp)) {
                                    Text("Переименовать текущий потолок")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CeilingNameEditor(
    name: String,
    onNameChange: (String) -> Unit,
    commercial: Boolean,
    onCommercialChange: (Boolean) -> Unit,
    placeholder: String,
    create: Boolean,
    onConfirm: () -> Unit,
) {
    Column {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                OutlinedTextField(
                    name, onNameChange, Modifier.fillMaxWidth(),
                    label = { Text("Название комнаты") }, placeholder = { Text(placeholder) }, singleLine = true, colors = aprioriTextFieldColors(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!commercial, { onCommercialChange(false) }, { Text("Жилое") })
                    FilterChip(commercial, { onCommercialChange(true) }, { Text("Коммерческое") })
                }
            }
            items(RoomNames.matching(if (create) name else "", commercial).chunked(2)) { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { room ->
                        OutlinedButton({ onNameChange(room) }, Modifier.weight(1f)) {
                            Text(room, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Button(onConfirm, Modifier.fillMaxWidth(), enabled = create || name.isNotBlank(), colors = aprioriButtonColors()) {
            Text(if (create) "Добавить и открыть" else "Применить название")
        }
    }
}
