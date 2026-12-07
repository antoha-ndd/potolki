package ru.potolki.draw.ui

import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2
import kotlin.math.abs

internal fun diagonalsMatchConstruction(vertices: List<Vec2>, diagonals: List<Diagonal>): Boolean =
    diagonals.all { diagonal ->
        val start = vertices.getOrNull(diagonal.from)
        val end = vertices.getOrNull(diagonal.to)
        start != null && end != null && diagonal.lengthCm.isFinite() &&
            abs(start.dist(end) - diagonal.lengthCm) <= 1.0
    }

internal fun diagonalMeasurementProblem(
    contour: DrawingContour,
    contours: List<DrawingContour>,
    from: Int,
    to: Int,
    length: Double,
): String? {
    val candidate = contour.copy(
        fixedGeometry = false,
        diagonals = contour.diagonals.filterNot {
            minOf(it.from, it.to) == minOf(from, to) && maxOf(it.from, it.to) == maxOf(from, to)
        } + Diagonal(from, to, length),
    )
    val result = drawingMeasurements(candidate, contours)
    if (result.solved == null || result.solved.problem != null || result.solved.selfIntersecting || result.conflict ||
        !result.cutoutsValid || !diagonalsMatchConstruction(result.solved.vertices, candidate.diagonals)) {
        return "Диагональ несовместима с размерами или нарушает контур. Проверьте значение."
    }
    return null
}
