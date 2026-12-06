package ru.potolki.draw.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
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
    fun targetLabel(count: Int): String = when (mode) {
        MeasureMode.Side -> "${vertexName(index)}–${vertexName((index + 1) % count)}"
        MeasureMode.Diagonal -> "${vertexName(index)}–${vertexName(other)}"
        else -> vertexName(index)
    }
}

private enum class MeasureConfirmation { Reset, Break }

private val sideSections = listOf("Размеры", "Профиль", "Гарпун")

internal fun diagonalPairs(count: Int): List<Pair<Int, Int>> = buildList {
    for (a in 0 until count) for (b in a + 2 until count) {
        if (a != 0 || b != count - 1) add(a to b)
    }
}

internal fun diagonalSelection(count: Int, first: Int, second: Int): MeasureSelection? {
    val pair = minOf(first, second) to maxOf(first, second)
    return if (pair in diagonalPairs(count)) MeasureSelection(MeasureMode.Diagonal, pair.first, pair.second) else null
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
    onCommit: (Double?) -> Boolean,
    onSet: (Double?) -> Unit,
    onClose: () -> Unit,
    showInitial: Boolean,
    choosingDiagonal: Boolean,
    diagonalStart: Int?,
    scrollState: ScrollState,
    onBreakSide: (() -> Unit)? = null,
    onAssignProfile: (() -> Unit)? = null,
    assignedProfile: String? = null,
    assignedHarpoon: String? = null,
    sideTab: Int = 0,
    onSideTab: (Int) -> Unit = {},
    onAssignHarpoon: (() -> Unit)? = null,
    onClearProfile: (() -> Unit)? = null,
    onClearHarpoon: (() -> Unit)? = null,
    scrollWholePanel: Boolean = false,
    error: String? = null,
    modifier: Modifier = Modifier,
) {
    val angular = selection.mode == MeasureMode.Angle
    val measuredText = measured?.let { BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() }
    var keypad by remember(measuredText) { mutableStateOf(KeypadState.of(measuredText)) }
    var confirmation by remember(selection) { mutableStateOf<MeasureConfirmation?>(null) }
    val value = keypad.value(angular)
    LaunchedEffect(confirmation) {
        if (confirmation != null) {
            withFrameNanos { }
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    LaunchedEffect(sideTab, scrollWholePanel) {
        if (scrollWholePanel) scrollState.scrollTo(0)
    }

    Surface(modifier, color = PotolkiTheme.drawingPanels.panel, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(
            Modifier.fillMaxWidth()
                .then(if (scrollWholePanel) Modifier.verticalScroll(scrollState) else Modifier)
                .padding(horizontal = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${selection.mode.title} ${selection.targetLabel(count)}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = onClose) {
                    Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = "Свернуть редактор", modifier = Modifier.rotate(-90f))
                }
            }
            val hasSections = selection.mode == MeasureMode.Side && onAssignProfile != null
            val content = if (scrollWholePanel) Modifier.fillMaxWidth() else Modifier.weight(1f, fill = false).fillMaxWidth()
            if (hasSections) SideSectionHeader(sideSections[sideTab])
            if (hasSections && sideTab != 0) {
                val profile = sideTab == 1
                val assigned = if (profile) assignedProfile else assignedHarpoon
                val materialScroll = rememberScrollState()
                Column(content.then(if (scrollWholePanel) Modifier else Modifier.verticalScroll(materialScroll)).padding(vertical = 8.dp)) {
                    OutlinedButton(onClick = { if (profile) onAssignProfile?.invoke() else onAssignHarpoon?.invoke() }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (profile) "Назначить профиль" else "Назначить гарпун")
                    }
                    assigned?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
                        TextButton(onClick = { if (profile) onClearProfile?.invoke() else onClearHarpoon?.invoke() }) {
                            Text(if (profile) "Очистить профиль" else "Очистить гарпун")
                        }
                    }
                }
            } else Column(content.then(if (scrollWholePanel) Modifier else Modifier.verticalScroll(scrollState)).padding(bottom = 4.dp)) {

                if (choosingDiagonal) Text(
                    if (diagonalStart == null) "Коснитесь первой вершины" else "Коснитесь второй вершины",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(4.dp))
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }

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
                                        onClick = { confirmation = null; keypad = keypad.preset(angle); onSet(angle) },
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
                    onPress = { confirmation = null; keypad = keypad.press(it) },
                    onAccept = {
                        keypad.value(angular)?.let { accepted ->
                            if (onCommit(accepted)) keypad = KeypadState.empty()
                        }
                    },
                    acceptEnabled = value != null,
                )

                Spacer(Modifier.height(24.dp))
                when (confirmation) {
                    null -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { confirmation = MeasureConfirmation.Reset },
                            enabled = keypad.text.isNotEmpty() || measured != null,
                        ) { Text("Сбросить") }
                        if (selection.mode == MeasureMode.Side && onBreakSide != null) {
                            TextButton(onClick = { confirmation = MeasureConfirmation.Break }) { Text("Разорвать") }
                        }
                    }
                    else -> Column {
                        Text(
                            when (confirmation) {
                                MeasureConfirmation.Reset -> when {
                                    selection.mode == MeasureMode.Diagonal && measured != null -> "Удалить диагональ?"
                                    selection.mode == MeasureMode.Angle && measured != null -> "Сбросить размер угла?"
                                    selection.mode == MeasureMode.Side && measured != null -> "Сбросить размер стороны?"
                                    else -> "Очистить ввод?"
                                }
                                else -> "Разорвать контур?"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                val action = confirmation
                                confirmation = null
                                when (action) {
                                    MeasureConfirmation.Reset -> {
                                        keypad = keypad.clear()
                                        if (measured != null) onSet(null)
                                        onClose()
                                    }
                                    MeasureConfirmation.Break -> onBreakSide?.invoke()
                                    null -> Unit
                                }
                            }) { Text("Подтвердить") }
                            TextButton(onClick = { confirmation = null }) { Text("Отмена") }
                        }
                    }
                }
            }
            if (hasSections) {
                sideSections.forEachIndexed { index, title ->
                    if (index != sideTab) SideSectionHeader(title) {
                        confirmation = null
                        onSideTab(index)
                    }
                }
            }
        }
    }
}

@Composable
private fun SideSectionHeader(title: String, onOpen: (() -> Unit)? = null) {
    if (onOpen != null) HorizontalDivider()
    Row(
        Modifier.fillMaxWidth()
            .then(if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpen))
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        Icon(
            painterResource(R.drawable.ic_chevron_down),
            contentDescription = null,
            modifier = Modifier.size(18.dp).rotate(if (onOpen == null) 180f else 0f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
