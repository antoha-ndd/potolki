package ru.potolki.draw.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import ru.potolki.draw.document.NumberComponent
import ru.potolki.draw.document.NumberPeriod
import ru.potolki.draw.document.OrderNumberFormat

@Composable
internal fun OrderNumberingSettings(
    load: () -> OrderNumberFormat,
    save: (OrderNumberFormat) -> Boolean,
) {
    var format by remember { mutableStateOf(runCatching(load).getOrNull()) }
    var status by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf(false) }
    val current = format
    Text("Нумерация заказов", style = MaterialTheme.typography.titleLarge)
    if (current == null) {
        Text("Не удалось открыть настройки нумерации.", color = MaterialTheme.colorScheme.error)
        return
    }
    Text("Назначьте каждому планшету организации свой код.", style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = current.tabletCode,
        onValueChange = { format = current.copy(tabletCode = it.filter(Char::isDigit).take(8)); status = null },
        label = { Text("Код планшета") },
        supportingText = { Text("От 1 до 8 цифр. Код должен отличаться от кодов других планшетов.") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = aprioriTextFieldColors(),
    )
    Text("Компоненты и их порядок", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(NumberComponent.YEAR, NumberComponent.MONTH).forEach { component ->
            FilterChip(
                selected = component in current.components,
                onClick = {
                    val components = if (component in current.components) current.components - component else current.components + component
                    val separators = List(components.size - 1) { index -> current.separators.getOrElse(index) { "-" } }
                    format = current.copy(components = components, separators = separators)
                    status = null
                },
                label = { Text(component.label) },
            )
        }
    }
    current.components.forEachIndexed { index, component ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(component.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    TextButton(
                        enabled = index > 0,
                        modifier = Modifier.semantics { contentDescription = "Переместить ${component.label} выше" },
                        onClick = {
                            val reordered = current.components.toMutableList()
                            java.util.Collections.swap(reordered, index, index - 1)
                            format = current.copy(components = reordered)
                            status = null
                        },
                    ) { Text("↑") }
                    TextButton(
                        enabled = index < current.components.lastIndex,
                        modifier = Modifier.semantics { contentDescription = "Переместить ${component.label} ниже" },
                        onClick = {
                            val reordered = current.components.toMutableList()
                            java.util.Collections.swap(reordered, index, index + 1)
                            format = current.copy(components = reordered)
                            status = null
                        },
                    ) { Text("↓") }
                }
                if (component == NumberComponent.YEAR) {
                    Text("Формат года", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4, 2).forEach { width ->
                            FilterChip(current.yearWidth == width, { format = current.copy(yearWidth = width); status = null }, { Text(if (width == 4) "2026" else "26") })
                        }
                    }
                }
                if (component == NumberComponent.SEQUENCE) {
                    Text("Количество цифр номера заказа", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4).forEach { width ->
                            FilterChip(current.sequenceWidth == width, { format = current.copy(sequenceWidth = width); status = null }, { Text("5".padStart(width, '0')) })
                        }
                    }
                }
                if (index < current.components.lastIndex) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        Text("Разделитель после", Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodySmall)
                        listOf("-", "/", ".", "_").forEach { separator ->
                            FilterChip(
                                selected = current.separators[index] == separator,
                                onClick = {
                                    val separators = current.separators.toMutableList()
                                    separators[index] = separator
                                    format = current.copy(separators = separators)
                                    status = null
                                },
                                label = { Text(separator) },
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    val resetDescription = when (current.effectivePeriod) {
        NumberPeriod.CONTINUOUS -> "Номер увеличивается без сброса."
        NumberPeriod.YEAR -> "Нумерация начинается с 1 в начале каждого года."
        NumberPeriod.MONTH -> "Нумерация начинается с 1 в начале каждого месяца."
    }
    Text(resetDescription, style = MaterialTheme.typography.bodyMedium)
    if (current.effectivePeriod == NumberPeriod.MONTH && NumberComponent.YEAR !in current.components) {
        Text("Без года номера могут повторяться в том же месяце следующего года. Уже выданные номера будут пропущены.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    if (current.isValid()) {
        Text("Пример: №${current.format(LocalDate.now(), 5)}", style = MaterialTheme.typography.titleMedium)
    }
    Button(enabled = current.isValid(), onClick = {
        failure = !runCatching { save(current) }.getOrDefault(false)
        status = if (failure) "Не удалось сохранить настройки." else "Нумерация сохранена."
    }, colors = aprioriButtonColors()) { Text("Сохранить нумерацию") }
    status?.let { Text(it, color = if (failure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
}
