package ru.potolki.draw.ui

import kotlin.math.abs
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Vec2

internal fun ellipseDimensions(contour: DrawingContour): Pair<Double, Double>? {
    val points = contour.vertices
    if (!contour.closed || points.size < 8 || contour.curvedEdges.size != points.size) return null
    val left = points.minOf { it.x }; val right = points.maxOf { it.x }
    val top = points.minOf { it.y }; val bottom = points.maxOf { it.y }
    val width = right - left; val height = bottom - top
    if (!width.isFinite() || !height.isFinite() || width <= 0 || height <= 0) return null
    val cx = (left + right) / 2; val cy = (top + bottom) / 2
    if (points.any { point ->
            val x = (point.x - cx) * 2 / width; val y = (point.y - cy) * 2 / height
            abs(x * x + y * y - 1) > 0.001
        }) return null
    return width to height
}

internal fun resizeEllipse(contour: DrawingContour, width: Double, height: Double): DrawingContour? {
    val (oldWidth, oldHeight) = ellipseDimensions(contour) ?: return null
    if (!width.isFinite() || !height.isFinite() || width <= 0 || height <= 0) return null
    val cx = (contour.vertices.minOf { it.x } + contour.vertices.maxOf { it.x }) / 2
    val cy = (contour.vertices.minOf { it.y } + contour.vertices.maxOf { it.y }) / 2
    val points = contour.vertices.map { Vec2(cx + (it.x - cx) * width / oldWidth, cy + (it.y - cy) * height / oldHeight) }
    if (points.any { !it.x.isFinite() || !it.y.isFinite() }) return null
    return contour.copy(vertices = points, measuredSides = points.indices.associateWith { points[it].dist(points[(it + 1) % points.size]) }, fixedGeometry = true)
}
