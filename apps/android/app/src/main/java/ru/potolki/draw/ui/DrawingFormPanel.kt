package ru.potolki.draw.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ru.potolki.draw.R
import ru.potolki.draw.document.EURO_KRAAB_MAX_SIDE_CM
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.ui.theme.PotolkiTheme

private val formGroups = listOf(
    "Углы" to listOf(FormKind.Round, FormKind.Chamfer, FormKind.Notch, FormKind.Extension, FormKind.Remove, FormKind.AntiLens),
    "Стены" to listOf(FormKind.Arc, FormKind.Point, FormKind.Shift, FormKind.Kraab),
    "Вырезы" to listOf(FormKind.RectHole, FormKind.Circle, FormKind.Ellipse, FormKind.PolygonHole),
    "Дополнительные формы" to listOf(FormKind.Rectangle, FormKind.Level, FormKind.Combine),
)

@Composable
internal fun FormPicker(modifier: Modifier, close: () -> Unit, history: (() -> Unit)?, pick: (FormKind) -> Unit) {
    Surface(modifier) {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Формы", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (history != null) TextButton(history) { Text("История") }
                IconButton(close) { Icon(painterResource(R.drawable.ic_close), "Закрыть формы") }
            }
            LazyVerticalGrid(GridCells.Adaptive(164.dp), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                formGroups.forEach { (group, kinds) ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(group, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    }
                    items(kinds) { kind ->
                        val title = when (kind) {
                            FormKind.RectHole -> "Прямоугольник"
                            FormKind.Circle -> "Круг"
                            FormKind.Ellipse -> "Эллипс"
                            FormKind.PolygonHole -> "Многоугольник"
                            else -> kind.title
                        }
                        FormPickerTile(title, formIcon(kind.title)) { pick(kind) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FormPickerTile(title: String, icon: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.heightIn(min = 60.dp).padding(10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(icon), null, Modifier.size(24.dp))
            Text(title, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun DrawingFormPanel(
    modifier: Modifier, edit: FormEditing, input: FormInput, problem: String?, notice: String?,
    change: (FormInput) -> Unit, chooseAnchor: (Boolean) -> Unit,
    choosePosition: () -> Unit, choosingPosition: Boolean,
    cancel: () -> Unit, done: () -> Unit, onDelete: (() -> Unit)? = null,
    materialFields: (@Composable () -> Unit)? = null,
) {
    val kind = input.kind
    val editingExisting = onDelete != null
    Surface(modifier, color = if (editingExisting) PotolkiTheme.drawingPanels.panel else MaterialTheme.colorScheme.surface) {
        Column {
            if (editingExisting) {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    MeasurementHeader(kind.title, cancel)
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = if (editingExisting) 12.dp else 16.dp, vertical = if (editingExisting) 4.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (editingExisting) 8.dp else 12.dp)) {
                if (!editingExisting) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                            Icon(painterResource(formIcon(kind.title)), null, Modifier.padding(10.dp).size(24.dp))
                        }
                        Text(kind.title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        TextButton(cancel) { Text("Отмена") }
                    }
                }
                if (notice == "Угол между стенами должен быть не менее 10°") {
                    Text(notice, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (kind.anchor == FormAnchor.Wall || kind.anchor == FormAnchor.Corner) {
                    val wall = kind.anchor == FormAnchor.Wall
                    val start = edit.names[input.index]
                    val selection = when {
                        wall && input.index < 0 -> "Выбрать стену"
                        wall -> {
                            val end = edit.names[(input.index + 1) % edit.contour.vertices.size] ?: "—"
                            "Стена ${start ?: "—"}–$end"
                        }
                        kind == FormKind.Level && start == null -> "Выбрать начальную вершину"
                        kind == FormKind.Level -> "Начальная вершина $start"
                        start == null -> "Выбрать вершину"
                        else -> "Вершина $start"
                    }
                    OutlinedButton({ chooseAnchor(false) }, Modifier.fillMaxWidth()) { Text(selection) }
                    if (kind == FormKind.Level) {
                        val end = edit.names[input.end]
                        OutlinedButton({ chooseAnchor(true) }, Modifier.fillMaxWidth()) {
                            Text(if (end == null) "Выбрать конечную вершину" else "Конечная вершина $end")
                        }
                    }
                }
                if (kind.anchor == FormAnchor.Source && edit.sources.isNotEmpty()) {
                    val source = edit.sources.find { it.id == input.sourceId }
                    EditorChoice("Потолок заказа", source?.title ?: "Выберите потолок", edit.sources, { it.title }) {
                        change(edit.selectSource(input, it))
                    }
                }
                kind.firstLabel?.let { label ->
                    EditorNumberField(label, input.first, { change(input.copy(first = it)) },
                        signed = kind in listOf(FormKind.Arc, FormKind.Shift, FormKind.Kraab))
                }
                kind.secondLabel?.let { label -> EditorNumberField(label, input.second, { change(input.copy(second = it)) }) }
                if (kind in wallPositionedKinds) {
                    val sides = edit.contour.objectWalls()
                    val firstWall = sides.firstOrNull { it.index == input.index }
                    val secondWall = sides.firstOrNull { it.index == input.end }
                    OutlinedButton({ chooseAnchor(false) }, Modifier.fillMaxWidth()) {
                        Text(firstWall?.let { "Стена ${it.label}" } ?: "Выбрать первую стену")
                    }
                    EditorNumberField("Расстояние до первой стены, см", input.wallDistance1,
                        { change(input.copy(wallDistance1 = it)) })
                    OutlinedButton({ chooseAnchor(true) }, Modifier.fillMaxWidth()) {
                        Text(secondWall?.let { "Стена ${it.label}" } ?: "Выбрать вторую стену")
                    }
                    EditorNumberField("Расстояние до второй стены, см", input.wallDistance2,
                        { change(input.copy(wallDistance2 = it)) })
                }
                if ((kind.anchor == FormAnchor.Centre && kind !in wallPositionedKinds) || (kind.anchor == FormAnchor.Source && input.sourceId != null)) {
                    Text(if (kind.anchor == FormAnchor.Centre) "Центр на чертеже" else "Положение вершины A относительно A текущего потолка",
                        style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(choosePosition) {
                        Text(if (choosingPosition) formCanvasHint(kind, false) else "Выбрать положение на чертеже")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorNumberField("X, см", input.x, { change(input.copy(x = it)) }, Modifier.weight(1f), signed = true)
                        EditorNumberField("Y, см", input.y, { change(input.copy(y = it)) }, Modifier.weight(1f), signed = true)
                    }
                    if (kind.anchor == FormAnchor.Source) {
                        EditorNumberField("Поворот, °", input.angle, { change(input.copy(angle = it)) }, signed = true)
                    }
                }
                if (kind == FormKind.Kraab) Text(if (input.index in edit.contour.vertices.indices && edit.contour.sides.firstOrNull { it.from == input.index }?.let { (it.measuredCm ?: it.computedCm) > EURO_KRAAB_MAX_SIDE_CM } == true)
                    "Сторона длиннее ${fmt(EURO_KRAAB_MAX_SIDE_CM)} см. Проверьте ручную поправку с цехом. В PDF она войдёт в длину для раскроя."
                    else "Ручная поправка меняет длину для раскроя в PDF.",
                    style = MaterialTheme.typography.bodySmall)
                if (kind == FormKind.AntiLens) Text("Предварительная геометрия. Для раскроя требуется сверка с эталоном.",
                    style = MaterialTheme.typography.bodySmall)
                notice?.takeUnless { it == "Угол между стенами должен быть не менее 10°" }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                materialFields?.invoke()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (onDelete != null) TextButton(onDelete) {
                        Text("Удалить форму", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(done, enabled = edit.hasRequiredAnchors(input) && problem == null,
                        colors = aprioriButtonColors()) { Text("Готово") }
                }
            }
        }
    }
}
