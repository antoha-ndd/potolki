package ru.potolki.draw.ui

import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal

/** Internal constraints preserve each generated curved run as a rigid shape. */
internal fun curveShapeConstraints(contour: DrawingContour): List<Diagonal> {
    val count = contour.vertices.size
    val curved = contour.curvedEdges.filter { it in 0 until count }.toSet()
    if (count < 4 || curved.isEmpty()) return emptyList()
    val starts = if (curved.size == count) listOf(0)
    else curved.filter { (it + count - 1) % count !in curved }
    val measured = contour.diagonals.map { minOf(it.from, it.to) to maxOf(it.from, it.to) }.toSet()
    return buildList {
        for (start in starts) {
            var edge = start
            for (step in 0 until count - 1) {
                if (edge !in curved) break
                edge = (edge + 1) % count
                val a = minOf(start, edge)
                val b = maxOf(start, edge)
                if (b - a > 1 && !(a == 0 && b == count - 1) && (a to b) !in measured) {
                    val distance = contour.vertices[start].dist(contour.vertices[edge])
                    if (distance > 0) add(Diagonal(start, edge, distance))
                }
            }
        }
    }
}
