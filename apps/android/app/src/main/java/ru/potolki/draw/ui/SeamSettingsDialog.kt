package ru.potolki.draw.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.potolki.draw.geometry.SeamGeometry
import ru.potolki.draw.geometry.SeamMetrics
import ru.potolki.draw.geometry.SeamPreview
import ru.potolki.draw.geometry.SeamReference
import ru.potolki.draw.geometry.SeamSettings
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.geometry.vertexName
import kotlin.math.round

@Composable
fun SeamSettingsDialog(
    vertices: List<Vec2>,
    settings: SeamSettings,
    cutouts: List<List<Vec2>>,
    vertexNames: Map<Int, String>,
    curvedEdges: Set<Int>,
    netAreaCm2: Double?,
    onDismiss: () -> Unit,
    onApply: (SeamSettings) -> Unit
) {
    val originalReference = settings.reference.takeIf { reference ->
        reference is SeamReference.Axis || reference.vertexPair(vertices.size)?.let { (a, b) ->
            when (reference) {
                is SeamReference.Wall -> a !in curvedEdges
                is SeamReference.Diagonal -> a in vertexNames && b in vertexNames
                is SeamReference.Axis -> true
            }
        } == true
    } ?: vertices.indices.firstOrNull { it !in curvedEdges }?.let { SeamReference.Wall(it) } ?: SeamReference.Axis.X
    val originalPair = originalReference.vertexPair(vertices.size) ?: (0 to 0)
    var useDiagonal by rememberSaveable(settings) { mutableStateOf(originalReference is SeamReference.Diagonal) }
    var axis by rememberSaveable(settings) { mutableStateOf((originalReference as? SeamReference.Axis)?.name) }
    var from by rememberSaveable(settings) { mutableStateOf(originalPair.first) }
    var to by rememberSaveable(settings) { mutableStateOf(originalPair.second) }
    var offsetText by rememberSaveable(settings, originalReference) {
        mutableStateOf(ArrayList(settings.offsetsCm.filter { originalReference == settings.reference }.map { it.seamInput() }))
    }
    var shrinkXText by rememberSaveable(settings) { mutableStateOf(settings.shrinkXPercent.seamInput()) }
    var shrinkYText by rememberSaveable(settings) { mutableStateOf(settings.shrinkYPercent.seamInput()) }
    val reference = axis?.let(SeamReference.Axis::valueOf) ?: if (useDiagonal) SeamReference.Diagonal(from, to) else SeamReference.Wall(from)
    val signedOffset = reference !is SeamReference.Wall

    val shrinkX = shrinkXText.seamNumber()?.takeIf { it >= 0.0 && it < 100.0 }
    val shrinkY = shrinkYText.seamNumber()?.takeIf { it >= 0.0 && it < 100.0 }
    val offsets = offsetText.map { text -> text.seamNumber()?.takeIf { signedOffset || it >= 0.0 } }
    val proposed = if (shrinkX != null && shrinkY != null) {
        SeamSettings(reference, offsets.filterNotNull(), shrinkX, shrinkY)
    } else null
    val preview = remember(vertices, proposed, cutouts, netAreaCm2) {
        proposed?.let { SeamGeometry.preview(vertices, it, cutouts, netAreaCm2) }
    }
    val misses = preview?.offsets.orEmpty().filter { it.segments.isEmpty() }.map { it.offsetCm }.toSet()

    val walls = remember(vertices.size, curvedEdges) { vertices.indices.filterNot { it in curvedEdges }.map { SeamReference.Wall(it) } }
    val diagonals = remember(vertices.size, vertexNames) {
        buildList {
            for (a in vertices.indices) for (b in a + 2 until vertices.size) {
                val candidate = SeamReference.Diagonal(a, b)
                if (a in vertexNames && b in vertexNames && candidate.vertexPair(vertices.size) != null) add(candidate)
            }
        }
    }
    fun select(value: SeamReference) {
        if (value is SeamReference.Axis) { axis = value.name; return }
        val (a, b) = value.vertexPair(vertices.size) ?: return
        axis = null
        useDiagonal = value is SeamReference.Diagonal
        from = a
        to = b
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки шва") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SeamReferenceMenu("Сторона для шва", walls, reference, vertices.size, vertexNames, Modifier.weight(1f), ::select)
                    SeamReferenceMenu("Диагонали", diagonals, reference, vertices.size, vertexNames, Modifier.weight(1f), ::select)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SeamReferenceMenu("Оси чертежа", SeamReference.Axis.entries, reference, vertices.size, vertexNames, Modifier.weight(1f), ::select)
                }
                Text(
                    when (reference) {
                        is SeamReference.Axis -> "Отступы от центра габаритов, перпендикулярно выбранной оси (±)."
                        is SeamReference.Diagonal -> "Отступы по перпендикуляру к диагонали, в любую сторону (±)."
                        is SeamReference.Wall -> "Отступы по перпендикуляру от выбранной стороны внутрь контура."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                if (offsetText.isEmpty()) Text("Без швов", style = MaterialTheme.typography.bodyMedium)
                offsetText.forEachIndexed { index, text ->
                    val offset = offsets[index]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { value -> offsetText = ArrayList(offsetText).apply { set(index, value) } },
                            label = { Text("Отступ ${index + 1}, см") }, singleLine = true,
                            isError = offset == null || offset in misses,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f), colors = aprioriTextFieldColors()
                        )
                        if (signedOffset) TextButton(onClick = {
                            offsetText = ArrayList(offsetText).apply {
                                set(index, if (text.startsWith('-')) text.substring(1) else "-$text")
                            }
                        }) { Text("±") }
                        TextButton(onClick = { offsetText = ArrayList(offsetText).apply { removeAt(index) } }) {
                            Text("Убрать")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                     TextButton(onClick = { offsetText = ArrayList(offsetText + "") }) { Text("Добавить шов") }
                     TextButton(enabled = preview != null, onClick = {
                        val center = preview?.centerOffsetCm ?: return@TextButton
                        val rounded = round(center * 1000.0) / 1000.0
                        val value = if (rounded == 0.0) center else rounded
                        val empty = offsetText.indexOfFirst { it.isBlank() }
                        if (value !in offsets) offsetText = ArrayList(offsetText).apply {
                            if (empty == -1) add(value.seamInput()) else set(empty, value.seamInput())
                        }
                    }) { Text("По центру") }
                }
                if (misses.isNotEmpty()) Text(
                    "Шов с таким отступом не проходит внутри контура.", color = MaterialTheme.colorScheme.error
                )
                // Without this the apply button is simply dead and nothing says why.
                if (offsets.any { it == null }) Text(
                    "Впишите отступ или уберите пустое поле.", color = MaterialTheme.colorScheme.error
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        shrinkXText, { shrinkXText = it }, Modifier.weight(1f), singleLine = true,
                        label = { Text("Усадка X, %") }, isError = shrinkX == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = aprioriTextFieldColors()
                    )
                    OutlinedTextField(
                        shrinkYText, { shrinkYText = it }, Modifier.weight(1f), singleLine = true,
                        label = { Text("Усадка Y, %") }, isError = shrinkY == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = aprioriTextFieldColors()
                    )
                }
                Text("X — вдоль выбранной линии, Y — поперёк.", style = MaterialTheme.typography.bodySmall)
                when {
                    proposed == null -> Text("Укажите усадку от 0 до 100 % (не включая 100 %).", color = MaterialTheme.colorScheme.error)
                    preview == null -> Text("Для расчёта нужен корректный замкнутый контур.", color = MaterialTheme.colorScheme.error)
                    else -> {
                        SeamPlan(vertices, preview)
                        SeamDimensions("По замеру", preview.fitted)
                        SeamDimensions("С усадкой", preview.shrunk)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = proposed != null && preview != null && offsets.none { it == null } && misses.isEmpty(),
                onClick = { if (proposed != null) onApply(proposed.copy(offsetsCm = proposed.offsetsCm.distinct())) }
            ) { Text("Применить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
private fun SeamReferenceMenu(
    label: String,
    options: List<SeamReference>,
    selected: SeamReference,
    vertexCount: Int,
    vertexNames: Map<Int, String>,
    modifier: Modifier,
    onSelect: (SeamReference) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    fun names(value: SeamReference): String {
        if (value is SeamReference.Axis) return "Ось ${value.name}"
        val (from, to) = value.vertexPair(vertexCount) ?: return ""
        return "${vertexNames[from] ?: vertexName(from)}–${vertexNames[to] ?: vertexName(to)}"
    }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, enabled = options.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            val selection = if (selected in options) "\n${names(selected)}" else ""
            Text("$label$selection")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 300.dp)) {
            for (option in options) DropdownMenuItem(
                text = { Text(names(option)) },
                onClick = { onSelect(option); expanded = false }
            )
        }
    }
}

@Composable
private fun SeamPlan(vertices: List<Vec2>, preview: SeamPreview) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = "Контур помещения и линии швов" }) {
        val left = vertices.minOf { it.x }
        val top = vertices.minOf { it.y }
        val width = vertices.maxOf { it.x } - left
        val height = vertices.maxOf { it.y } - top
        val padding = 10.dp.toPx()
        val scale = minOf((size.width - 2 * padding) / width, (size.height - 2 * padding) / height)
        if (!scale.isFinite() || scale <= 0.0) return@Canvas
        fun point(v: Vec2) = Offset(
            center.x + ((v.x - left - width / 2.0) * scale).toFloat(),
            center.y + ((v.y - top - height / 2.0) * scale).toFloat()
        )
        val path = Path().apply {
            val origin = point(vertices.first())
            moveTo(origin.x, origin.y)
            vertices.drop(1).forEach { vertex -> point(vertex).let { lineTo(it.x, it.y) } }
            close()
        }
        drawPath(path, colors.surfaceVariant)
        drawPath(path, colors.outline, style = Stroke(1.5.dp.toPx()))
        for (segment in preview.segments) drawLine(colors.primary, point(segment.start), point(segment.end), 2.dp.toPx())
    }
}

@Composable
private fun SeamDimensions(label: String, metrics: SeamMetrics) {
    val area = String.format(java.util.Locale.ROOT, "%.2f", metrics.areaCm2 / 10_000.0).replace('.', ',')
    Text("$label: ${fmt(metrics.widthCm)} × ${fmt(metrics.heightCm)} см · $area м²", style = MaterialTheme.typography.bodySmall)
    if (metrics.seamLengthCm > 0) Text("Длина швов: ${fmt(metrics.seamLengthCm)} см", style = MaterialTheme.typography.bodySmall)
}

private fun String.seamNumber(): Double? = trim().replace(',', '.').replace('−', '-').toDoubleOrNull()?.takeIf { it.isFinite() }
private fun Double.seamInput(): String = toString().removeSuffix(".0").replace('.', ',')
