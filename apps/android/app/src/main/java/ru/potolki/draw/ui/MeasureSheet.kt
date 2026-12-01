package ru.potolki.draw.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import ru.potolki.draw.geometry.fmt
import ru.potolki.draw.geometry.vertexName
import ru.potolki.draw.ui.components.Keypad
import ru.potolki.draw.ui.components.KeypadState
import ru.potolki.draw.ui.components.ModeSwitch
import ru.potolki.draw.ui.theme.NumericText

internal enum class MeasureMode(val title: String) {
    Side("Сторона"), Diagonal("Диагональ"), Angle("Угол"), Steps("По шагам")
}

internal data class MeasureSelection(val mode: MeasureMode, val index: Int = 0, val other: Int = 2) {
    fun targetLabel(count: Int): String = when (mode) {
        MeasureMode.Side -> "${vertexName(index)}–${vertexName((index + 1) % count)}"
        MeasureMode.Diagonal -> "${vertexName(index)}–${vertexName(other)}"
        else -> vertexName(index)
    }

    fun measurePrompt(count: Int): String = when (mode) {
        MeasureMode.Side -> "Измерить сторону ${targetLabel(count)}"
        MeasureMode.Diagonal -> "Измерить диагональ ${targetLabel(count)}"
        else -> "Измерить угол ${targetLabel(count)}"
    }
}

internal fun diagonalPairs(count: Int): List<Pair<Int, Int>> = buildList {
    for (a in 0 until count) for (b in a + 2 until count) {
        if (a != 0 || b != count - 1) add(a to b)
    }
}

@Composable
internal fun MeasureSheet(
    selection: MeasureSelection,
    count: Int,
    measured: Double?,
    actual: Double?,
    onSelect: (MeasureSelection) -> Unit,
    onCommit: (Double?) -> Unit,
    onSet: (Double?) -> Unit,
    onClose: () -> Unit,
    showInitial: Boolean,
    onShowInitial: (Boolean) -> Unit,
    savedValue: (MeasureSelection) -> Double?,
    onRangefinder: () -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val angular = selection.mode == MeasureMode.Angle
    val measuredText = measured?.let { BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() }
    var keypad by remember(measuredText) { mutableStateOf(KeypadState.of(measuredText)) }
    val value = keypad.value(angular)

    val modes = MeasureMode.entries.filter { it != MeasureMode.Steps && (it != MeasureMode.Diagonal || count >= 4) }
    val modeIndex = modes.indexOf(selection.mode).coerceAtLeast(0)

    Surface(modifier) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${selection.mode.title} ${selection.targetLabel(count)}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClose) { Text("Свернуть") }
            }
            Column(Modifier.verticalScroll(scrollState).padding(bottom = 4.dp)) {

                // Режим: сторона / диагональ / угол.
                ModeSwitch(
                    options = modes.map { it.title },
                    selectedIndex = modeIndex,
                    onSelect = { index ->
                        val mode = modes[index]
                        onSelect(MeasureSelection(mode))
                    },
                )
                Spacer(Modifier.height(4.dp))

                // Лента целей режима.
                val targets = remember(selection.mode, count) {
                    if (selection.mode == MeasureMode.Diagonal) diagonalPairs(count).map { (a, b) ->
                        MeasureSelection(MeasureMode.Diagonal, a, b)
                    } else (0 until count).map { i ->
                        MeasureSelection(selection.mode, i)
                    }
                }
                val strip = rememberLazyListState()
                val activeIndex = targets.indexOf(selection)
                LaunchedEffect(activeIndex, selection.mode) {
                    if (activeIndex >= 0 && strip.layoutInfo.visibleItemsInfo.none {
                            it.index == activeIndex && it.offset >= strip.layoutInfo.viewportStartOffset &&
                                it.offset + it.size <= strip.layoutInfo.viewportEndOffset
                        }
                    ) strip.scrollToItem(activeIndex)
                }
                LazyRow(Modifier.fillMaxWidth(), state = strip, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(targets) { target ->
                        val saved = savedValue(target)?.let(::fmt) ?: "—"
                        FilterChip(target == selection, { onSelect(target) }, { Text("${target.targetLabel(count)} · $saved") })
                    }
                }
                Spacer(Modifier.height(4.dp))

                // Показ введённого значения и построенного.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                        Text(keypad.text.ifEmpty { "—" }, style = NumericText.display)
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
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(45.0, 90.0, 135.0, 270.0).forEach { angle ->
                            OutlinedButton({
                                keypad = keypad.preset(angle)
                                onSet(angle)
                            }) { Text("${angle.toInt()}°") }
                        }
                        OutlinedButton({
                            keypad = keypad.clear()
                            onSet(null)
                        }) { Text("Угол неизвестен") }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Keypad(
                    onPress = { keypad = keypad.press(it) },
                    onAccept = {
                        keypad.value(angular)?.let { accepted ->
                            keypad = KeypadState.empty()
                            onCommit(accepted)
                        }
                    },
                    acceptEnabled = value != null,
                )

                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { keypad = keypad.clear(); onSet(null) }, enabled = measured != null) { Text("Убрать размер") }
                    FilterChip(showInitial, { onShowInitial(!showInitial) }, { Text("Эскиз") })
                    if (!angular) TextButton(onClick = onRangefinder) {
                        Text("Дальномер")
                    }
                }
            }
        }
    }
}
