package ru.potolki.draw.ui

import kotlin.math.abs
import kotlin.math.atan2
import ru.potolki.draw.document.ContourChange
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.SampledCircle
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.fitSampledCircle

internal data class CurveDimension(
    val anchor: Vec2,
    val outward: Vec2,
    val radiusCm: Double?,
    val lengthCm: Double,
    val hit: SketchHit? = null,
    val visiblePoints: List<Vec2> = emptyList(),
    val edgeStart: Int? = null,
)

internal fun curveDimensions(
    contour: DrawingContour,
    stored: DrawingContour = contour,
    recorded: List<ContourChange> = emptyList(),
): List<CurveDimension> {
    val source = stored.takeIf {
        it.vertices.size == contour.vertices.size && it.curvedEdges == contour.curvedEdges
    } ?: contour
    val sameVertices = source.vertices == contour.vertices
    return source.curves.map { curve ->
        val closed = curve.from == curve.to
        val samples = source.vertices.curveSamples(curve.from, curve.to)
        val visible = if (sameVertices) samples else contour.vertices.curveSamples(curve.from, curve.to)
        val middle = visible[visible.size / 2]
        val circle = fitSampledCircle(if (closed) samples.dropLast(1) else samples)
        val savedArc = if (circle == null && !closed) recordedArc(samples, recorded) else null
        val center = if (sameVertices) circle?.center else null
        val outward = (middle - (center ?: visibleCenter(visible, closed))).normalized()
        val length = circle?.arcLength(samples) ?: savedArc?.second ?: curve.computedCm
        CurveDimension(middle, outward, circle?.radius ?: savedArc?.first, length, visiblePoints = visible, edgeStart = curve.from)
    }
}

internal fun formOutlineHighlight(contour: DrawingContour, edge: Int?): List<Vec2> {
    val points = contour.vertices
    if (points.size < 2) return emptyList()
    if (edge == null) return if (contour.closed) points + points.first() else points
    val count = if (contour.closed) points.size else points.lastIndex
    if (edge !in 0 until count) return emptyList()
    val curve = contour.curves.firstOrNull {
        when {
            it.from == it.to -> true
            it.from < it.to -> edge in it.from until it.to
            else -> edge >= it.from || edge < it.to
        }
    }
    return if (curve != null) points.curveSamples(curve.from, curve.to)
    else listOf(points[edge], points[(edge + 1) % points.size])
}

private fun List<Vec2>.curveSamples(from: Int, to: Int): List<Vec2> = buildList {
    var index = from
    add(this@curveSamples[index])
    do {
        index = (index + 1) % this@curveSamples.size
        add(this@curveSamples[index])
    } while (index != to)
}

private fun visibleCenter(points: List<Vec2>, closed: Boolean): Vec2 =
    if (closed) Vec2(points.map { it.x }.average(), points.map { it.y }.average())
    else (points.first() + points.last()) * 0.5

private fun recordedArc(
    samples: List<Vec2>,
    changes: List<ContourChange>,
): Pair<Double, Double>? {
    // A later operation can move the samples of an older arc. Match its original span
    // by sample order and location to recover the authored dimensions.
    for (change in changes.asReversed()) {
        val contour = change.after
        for (arc in contour.curves) {
            if (arc.from == arc.to) continue
            val original = contour.vertices.curveSamples(arc.from, arc.to)
            if (samples.size != original.size) continue
            val maxMovement = arc.computedCm * 0.2
            if (samples.indices.any { samples[it].dist(original[it]) > maxMovement }) continue
            val circle = fitSampledCircle(original) ?: continue
            return circle.radius to circle.arcLength(original)
        }
    }
    return null
}

private fun SampledCircle.arcLength(samples: List<Vec2>): Double =
    radius * samples.zipWithNext().sumOf { (from, to) ->
        val a = from - center
        val b = to - center
        abs(atan2(a.cross(b), a.dot(b)))
    }
