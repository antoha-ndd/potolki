package ru.potolki.draw.ui

import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal

/** Reapplying a form regenerates its geometry. Retain the field measurements added since then. */
internal fun DrawingContour.withSubsequentMeasurements(
    recorded: DrawingContour, current: DrawingContour,
): DrawingContour {
    val updated = this
    val vertexMap = current.vertices.map { point -> vertices.indexOfFirst { it.dist(point) < 1e-6 } }
    val sides = measuredSides.toMutableMap()
    for (from in recorded.measuredSides.keys + current.measuredSides.keys) {
        val value = current.measuredSides[from]
        if (value == recorded.measuredSides[from] || from !in vertexMap.indices) continue
        val mapped = vertexMap[from]
        val to = vertexMap[(from + 1) % vertexMap.size]
        if (mapped >= 0 && to == (mapped + 1) % vertices.size && mapped !in curvedEdges) {
            if (value == null) sides.remove(mapped) else sides[mapped] = value
        }
    }

    val angles = measuredAngles.toMutableMap()
    fun direction(contour: DrawingContour, from: Int, step: Int) =
        (contour.vertices[(from + contour.vertices.size + step) % contour.vertices.size] - contour.vertices[from]).normalized()
    for (from in recorded.measuredAngles.keys + current.measuredAngles.keys) {
        val value = current.measuredAngles[from]
        if (value == recorded.measuredAngles[from] || from !in vertexMap.indices) continue
        val mapped = vertexMap[from]
        if (isCorner(mapped) && listOf(-1, 1).all { direction(current, from, it).dist(direction(updated, mapped, it)) < 1e-6 }) {
            if (value == null) angles.remove(mapped) else angles[mapped] = value
        }
    }

    fun Diagonal.endpoints() = minOf(from, to) to maxOf(from, to)
    val originalDiagonals = recorded.diagonals.associateBy { it.endpoints() }
    val currentDiagonals = current.diagonals.associateBy { it.endpoints() }
    val resultDiagonals = diagonals.associateBy { it.endpoints() }.toMutableMap()
    for ((from, to) in originalDiagonals.keys + currentDiagonals.keys) {
        val value = currentDiagonals[from to to]
        if (value == originalDiagonals[from to to]) continue
        val a = vertexMap.getOrNull(from) ?: continue
        val b = vertexMap.getOrNull(to) ?: continue
        val target = diagonalSelection(vertices.size, a, b) ?: continue
        val key = target.index to target.other
        if (value == null) resultDiagonals.remove(key)
        else resultDiagonals[key] = value.copy(from = vertexMap[value.from], to = vertexMap[value.to])
    }
    return copy(
        measuredSides = sides,
        measuredAngles = angles,
        diagonals = resultDiagonals.values.toList(),
        fixedGeometry = if (current.fixedGeometry == recorded.fixedGeometry) fixedGeometry else current.fixedGeometry,
    )
}
