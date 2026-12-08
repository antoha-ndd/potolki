package ru.potolki.draw.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.production.sideMaterial

internal fun DrawingContour.materialEdgeStart(edge: Int): Int {
    if (edge !in curvedEdges || vertices.isEmpty()) return edge
    if (vertices.indices.all { it in curvedEdges }) return 0
    var start = edge
    while ((start + vertices.size - 1) % vertices.size in curvedEdges)
        start = (start + vertices.size - 1) % vertices.size
    return start
}

@Composable
internal fun ContourMaterialFields(document: DrawingDocument, side: Int, choose: (String) -> Unit, clear: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("profiles" to "Профиль", "harpoons" to "Гарпун").forEach { (category, title) ->
            val product = document.sideMaterial(side, category)
            Text(title, style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth()) {
                OutlinedButton({ choose(category) }, Modifier.weight(1f)) {
                    Text(product?.let { listOf(it.article, it.name).filter(String::isNotBlank).joinToString(" · ") } ?: "Выбрать")
                }
                if (product != null) TextButton({ clear(category) }) { Text("Сбросить") }
            }
        }
    }
}
