package ru.potolki.draw.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.DrawingEdits
import ru.potolki.draw.geometry.SketchGeometry
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.vertexName

internal data class GuidedConstruction(
    val points: List<Vec2>,
    val anchor: Int = 1,
    private val previous: GuidedConstruction? = null,
) {
    init { require(points.size >= 3 && anchor in 1 until points.lastIndex) }
    val indices: List<Int> get() = listOf(anchor, 0, anchor + 1)
    val triangle: List<Vec2> get() = indices.map(points::get)
    val hasNext: Boolean get() = anchor + 1 < points.lastIndex
    val canGoBack: Boolean get() = previous != null

    fun advance() = copy(anchor = anchor + 1, previous = this)

    fun back(): GuidedConstruction? = previous

    fun alternate(): GuidedConstruction {
        val origin = points.first()
        val axis = (points[anchor] - origin).normalized()
        if (axis.length() < Vec2.EPS) return this
        return copy(points = points.mapIndexed { i, point ->
            if (i <= anchor) point else {
                val offset = point - origin
                origin + axis * (2.0 * axis.dot(offset)) - offset
            }
        })
    }

    fun completionProblem(contour: DrawingContour, cutouts: List<List<Vec2>>): String? {
        val original = SketchGeometry.solve(points)
        original.problem?.let { return it }
        val fitted = SketchGeometry.solve(points, contour.measuredSides, contour.diagonals, contour.measuredAngles)
        fitted.problem?.let { return it }
        if (fitted.maxResidualCm > SketchGeometry.TOLERANCE_CM || fitted.maxResidualDeg > SketchGeometry.TOLERANCE_DEG) {
            return "Выбранные направления не сходятся с промерами. Проверьте размеры или вернитесь к предыдущему треугольнику."
        }
        fun branch(vertices: List<Vec2>, i: Int): Int {
            val a = vertices[i] - vertices.first()
            val b = vertices[i + 1] - vertices.first()
            val turn = a.normalized().cross(b.normalized())
            return when {
                turn > 1e-7 -> 1
                turn < -1e-7 -> -1
                else -> 0
            }
        }
        if ((1 until points.lastIndex).any { branch(points, it) != branch(fitted.vertices, it) }) {
            return "Промеры меняют выбранное направление треугольника. Вернитесь к предыдущему шагу."
        }
        return try {
            if (cutouts.isNotEmpty()) DrawingEdits.validateCutouts(fitted.vertices, cutouts)
            null
        } catch (error: IllegalArgumentException) {
            error.message ?: "Проверьте положение вырезов"
        }
    }
}

@Composable
internal fun GuidedConstructionPanel(guide: GuidedConstruction, problem: String?, onAnswer: (Boolean) -> Unit, onBack: () -> Unit, onCancel: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Пошаговое построение", style = MaterialTheme.typography.titleMedium)
            Text("Треугольник ${guide.indices.joinToString("") { vertexName(it) }}. Построено верно?")
            if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ onAnswer(true) }, Modifier.weight(1f), colors = aprioriButtonColors()) { Text("Да") }
                OutlinedButton({ onAnswer(false) }, Modifier.weight(1f)) { Text("Нет") }
                if (guide.canGoBack) TextButton(onBack) { Text("Назад") }
                TextButton(onCancel) { Text("Отмена") }
            }
        }
    }
}
