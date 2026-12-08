package ru.potolki.draw.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.potolki.draw.R
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.DrawingForms

internal enum class DrawingTemplateKind(val title: String, val icon: Int) {
    Rectangle("Прямоугольник", R.drawable.ic_form_rectangle),
    Ellipse("Эллипс", R.drawable.ic_form_cut_ellipse),
    Circle("Круг", R.drawable.ic_form_cut_circle),
    ByMeasurements("По размеру", R.drawable.ic_form_cut_polygon),
}

internal fun buildDrawingTemplate(kind: DrawingTemplateKind, first: String, second: String): DrawingContour {
    fun dimension(value: String): Double {
        val number = value.replace(',', '.').toDoubleOrNull()
        require(number != null && number.isFinite() && number > 0) { "Введите положительные размеры" }
        return number
    }

    val measured = kind != DrawingTemplateKind.ByMeasurements
    val points = when (kind) {
        DrawingTemplateKind.Rectangle -> DrawingForms.rectangle(dimension(first), dimension(second))
        DrawingTemplateKind.Ellipse -> DrawingForms.ellipse(dimension(first), dimension(second))
        DrawingTemplateKind.Circle -> dimension(first).let { DrawingForms.ellipse(it, it) }
        DrawingTemplateKind.ByMeasurements -> {
            val count = first.toIntOrNull()
            require(count != null && count in 3..36) { "Введите число углов от 3 до 36" }
            DrawingForms.regularPolygon(count, 100.0)
        }
    }
    return DrawingContour(
        vertices = points,
        closed = true,
        fixedGeometry = measured,
        measuredSides = if (measured) points.indices.associateWith { points[it].dist(points[(it + 1) % points.size]) } else emptyMap(),
        measuredAngles = if (kind == DrawingTemplateKind.Rectangle) points.indices.associateWith { 90.0 } else emptyMap(),
        curvedEdges = if (kind == DrawingTemplateKind.Circle || kind == DrawingTemplateKind.Ellipse) points.indices.toSet() else emptySet(),
        unconfirmedSides = if (kind == DrawingTemplateKind.Rectangle) setOf(2, 3) else emptySet(),
        unconfirmedAngles = if (kind == DrawingTemplateKind.Rectangle) points.indices.toSet() else emptySet(),
    )
}

@Composable
internal fun DrawingTemplatePanel(
    modifier: Modifier,
    close: () -> Unit,
    pendingReplacement: Boolean,
    cancelReplacement: () -> Unit,
    confirmReplacement: () -> Unit,
    build: (DrawingContour) -> Unit,
) {
    var selected by remember { mutableStateOf<DrawingTemplateKind?>(null) }
    val kind = selected
    Surface(modifier) {
        if (kind == null) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Фигура", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    IconButton(close) { Icon(painterResource(R.drawable.ic_close), "Закрыть фигуры") }
                }
                LazyVerticalGrid(GridCells.Adaptive(164.dp), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("Шаблоны", Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    }
                    items(DrawingTemplateKind.entries) { template ->
                        FormPickerTile(template.title, template.icon) { selected = template }
                    }
                }
            }
        } else {
            key(kind) {
                val byMeasurements = kind == DrawingTemplateKind.ByMeasurements
                val needsHeight = kind == DrawingTemplateKind.Rectangle || kind == DrawingTemplateKind.Ellipse
                var first by remember { mutableStateOf(if (byMeasurements) "4" else "") }
                var second by remember { mutableStateOf("") }
                var problem by remember { mutableStateOf<String?>(null) }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                            Icon(painterResource(kind.icon), null, Modifier.padding(10.dp).size(24.dp))
                        }
                        Text(kind.title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        TextButton(close) { Text("Отмена") }
                    }
                    TextButton({ cancelReplacement(); selected = null }) { Text("‹ Фигура") }
                    EditorNumberField(
                        when (kind) {
                            DrawingTemplateKind.ByMeasurements -> "Число углов"
                            DrawingTemplateKind.Circle -> "Диаметр, см"
                            else -> "Ширина, см"
                        },
                        first, { first = it.take(12); problem = null; cancelReplacement() },
                        keyboard = if (byMeasurements) KeyboardType.Number else KeyboardType.Decimal,
                    )
                    if (needsHeight) EditorNumberField("Высота, см", second, { second = it.take(12); problem = null; cancelReplacement() })
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    if (pendingReplacement) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text("Новая фигура заменит контур, вырезы, швы, объекты и заметки. Действие можно отменить.",
                                    style = MaterialTheme.typography.bodySmall)
                                Button(confirmReplacement, Modifier.align(Alignment.End), colors = aprioriButtonColors()) {
                                    Text("Заменить чертёж")
                                }
                            }
                        }
                    } else {
                        Button(onClick = {
                            problem = null
                            try {
                                build(buildDrawingTemplate(kind, first, second))
                            } catch (e: IllegalArgumentException) {
                                problem = e.message ?: "Фигура не построена"
                            }
                        }, modifier = Modifier.align(Alignment.End), colors = aprioriButtonColors()) { Text("Построить") }
                    }
                }
            }
        }
    }
}
