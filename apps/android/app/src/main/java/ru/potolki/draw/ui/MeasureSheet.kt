package ru.potolki.draw.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ru.potolki.draw.R
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.geometry.vertexName
import ru.potolki.draw.ui.components.Keypad
import ru.potolki.draw.ui.components.KeypadState
import ru.potolki.draw.ui.theme.NumericText
import ru.potolki.draw.ui.theme.PotolkiTheme

internal enum class MeasureMode(val title: String) {
    Side("Сторона"), Diagonal("Диагональ"), Angle("Угол"), Steps("По шагам")
}

internal data class MeasureSelection(val mode: MeasureMode, val index: Int = 0, val other: Int = 2) {
    fun targetLabel(count: Int, names: Map<Int, String> = emptyMap()): String {
        fun name(i: Int) = names[i] ?: vertexName(i)
        return when (mode) {
            MeasureMode.Side -> "${name(index)}–${name((index + 1) % count)}"
            MeasureMode.Diagonal -> "${name(index)}–${name(other)}"
            else -> name(index)
        }
    }
}

internal fun diagonalPairs(count: Int): List<Pair<Int, Int>> = buildList {
    for (a in 0 until count) for (b in a + 2 until count) {
        if (a != 0 || b != count - 1) add(a to b)
    }
}

internal fun diagonalSelection(count: Int, first: Int, second: Int): MeasureSelection? {
    val start = minOf(first, second)
    val end = maxOf(first, second)
    if (start < 0 || end >= count || end - start < 2 || start == 0 && end == count - 1) return null
    return MeasureSelection(MeasureMode.Diagonal, start, end)
}

internal fun diagonalCreationStart(
    selection: MeasureSelection?, closed: Boolean, count: Int,
    hasCurves: Boolean, guided: Boolean, placing: Boolean,
): Int? = selection?.takeIf {
    it.mode == MeasureMode.Angle && it.index in 0 until count && closed && count >= 4 &&
        !hasCurves && !guided && !placing
}?.index

@Composable
internal fun MeasureSheet(
    selection: MeasureSelection,
    count: Int,
    measured: Double?,
    actual: Double?,
    onCommit: (Double?) -> Unit,
    onSet: (Double?) -> Unit,
    onClose: () -> Unit,
    showInitial: Boolean,
    choosingDiagonal: Boolean,
    scrollState: ScrollState,
    onDeleteSide: (() -> Unit)? = null,
    onDeleteVertex: (() -> Unit)? = null,
    onToggleDiagonal: (() -> Unit)? = null,
    materialFields: (@Composable () -> Unit)? = null,
    vertexNames: Map<Int, String> = emptyMap(),
    modifier: Modifier = Modifier,
) {
    val angular = selection.mode == MeasureMode.Angle
    val measuredText = measured?.fieldText()
    var keypad by remember(measuredText) { mutableStateOf(KeypadState.of(measuredText)) }
    var confirmingReset by remember(selection) { mutableStateOf(false) }
    val value = keypad.value(angular)
    LaunchedEffect(confirmingReset) {
        if (confirmingReset) {
            withFrameNanos { }
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Surface(modifier, color = PotolkiTheme.drawingPanels.panel, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            MeasurementHeader("${selection.mode.title} ${selection.targetLabel(count, vertexNames)}", onClose)
            if (choosingDiagonal && onToggleDiagonal != null) {
                DiagonalSelection(onToggleDiagonal)
                return@Column
            }
            Column(Modifier.verticalScroll(scrollState).padding(bottom = 4.dp)) {
                Spacer(Modifier.height(4.dp))

                // Показ введённого значения и построенного.
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                        Text(keypad.text.ifEmpty { "—" }, style = NumericText.large)
                        Text(if (angular) "°" else " см", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    if (actual != null) {
                        Text(
                            "${if (showInitial) "По эскизу" else "По построению"} ${fmt(actual)}${if (angular) "°" else " см"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (angular) {
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(listOf(30.0, 45.0, 60.0), listOf(90.0, 120.0, 135.0)).forEach { angles ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                angles.forEach { angle ->
                                    OutlinedButton(
                                        onClick = { confirmingReset = false; keypad = keypad.preset(angle); onSet(angle) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
                                    ) { Text("${angle.toInt()}°") }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Keypad(
                    onPress = { key ->
                        confirmingReset = false
                        val next = keypad.press(key)
                        if (acceptsTenths(next.text)) keypad = next
                    },
                    onAccept = {
                        keypad.value(angular)?.let { accepted ->
                            keypad = KeypadState.empty()
                            onCommit(accepted)
                        }
                    },
                    acceptEnabled = value != null,
                )

                Spacer(Modifier.height(12.dp))
                materialFields?.invoke()

                Spacer(Modifier.height(24.dp))
                if (!confirmingReset) {
                    val reset = if (keypad.text.isNotEmpty() || measured != null) ({ confirmingReset = true }) else null
                    if (onDeleteVertex != null) VertexActions(reset, onDeleteVertex)
                    else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { reset?.invoke() },
                                enabled = reset != null,
                            ) { Text("Сбросить") }
                            if (selection.mode == MeasureMode.Side && onDeleteSide != null) {
                                TextButton(onClick = onDeleteSide) { Text("Удалить отрезок") }
                            }
                        }
                    }
                } else {
                    Column {
                        Text(
                            when {
                                selection.mode == MeasureMode.Diagonal && measured != null -> "Удалить диагональ?"
                                selection.mode == MeasureMode.Angle && measured != null -> "Сбросить размер угла?"
                                selection.mode == MeasureMode.Side && measured != null -> "Сбросить размер стороны?"
                                else -> "Очистить ввод?"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                confirmingReset = false
                                keypad = keypad.clear()
                                if (measured != null) onSet(null)
                                onClose()
                            }) { Text("Подтвердить") }
                            TextButton(onClick = { confirmingReset = false }) { Text("Отмена") }
                        }
                    }
                }
                if (!confirmingReset && onToggleDiagonal != null) {
                    DiagonalButton("Создать диагональ", onToggleDiagonal)
                }
            }
        }
    }
}

@Composable
internal fun VertexSheet(
    name: String,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    choosingDiagonal: Boolean,
    onToggleDiagonal: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(modifier, color = PotolkiTheme.drawingPanels.panel, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            MeasurementHeader("Вершина $name", onClose)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 4.dp)) {
                if (choosingDiagonal && onToggleDiagonal != null) {
                    DiagonalSelection(onToggleDiagonal)
                } else {
                    VertexActions(onReset = null, onDelete = onDelete)
                    if (onToggleDiagonal != null) DiagonalButton("Создать диагональ", onToggleDiagonal)
                }
            }
        }
    }
}

@Composable
internal fun MeasurementHeader(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = "Свернуть редактор", modifier = Modifier.rotate(-90f))
        }
    }
}

@Composable
private fun VertexActions(onReset: (() -> Unit)?, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onReset?.invoke() }, enabled = onReset != null) { Text("Сбросить") }
        TextButton(onClick = onDelete) { Text("Удалить вершину", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun DiagonalSelection(onCancel: () -> Unit) {
    Text("Выберите вторую вершину на чертеже", style = MaterialTheme.typography.bodySmall)
    DiagonalButton("Отменить создание диагонали", onCancel)
}

@Composable
private fun DiagonalButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(label) }
}
