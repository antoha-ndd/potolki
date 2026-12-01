package ru.potolki.draw.geometry

import kotlin.math.*

/** Correction from the sampled polyline to a verified circular arc or complete ellipse. */
internal data class CurveMetrics(val length: Double, val signedAreaCorrection: Double)

internal fun measureCurve(points: List<Vec2>, closed: Boolean): CurveMetrics {
    if (points.size < 2) return CurveMetrics(0.0, 0.0)
    val segments = points.zipWithNext() + if (closed) listOf(points.last() to points.first()) else emptyList()
    val fallback = CurveMetrics(segments.sumOf { (a, b) -> a.dist(b) }, 0.0)
    if (points.size < 4) return fallback
    val origin = points.first()
    val local = points.map { it - origin }

    if (closed) measureSampledEllipse(local)?.let { return it }

    val u = local[local.size / 3]
    val v = local[local.size * 2 / 3]
    val determinant = 2 * u.cross(v)
    if (abs(determinant) <= 1e-10 * u.length() * v.length()) return fallback
    val center = Vec2((u.dot(u) * v.y - v.dot(v) * u.y) / determinant,
        (u.x * v.dot(v) - v.x * u.dot(u)) / determinant)
    val radius = center.length()
    if (!radius.isFinite() || radius <= Vec2.EPS || local.any { abs(it.dist(center) - radius) > maxOf(1e-7, radius * 1e-10) }) return fallback
    val angles = segments.map { (a, b) ->
        val start = a - origin - center; val end = b - origin - center
        atan2(start.cross(end), start.dot(end))
    }
    val sweep = angles.sum()
    if (angles.any { it * sweep <= 0 } || abs(sweep) > 2 * PI + 1e-8 ||
        (closed && abs(abs(sweep) - 2 * PI) > 1e-8)) return fallback
    val correction = angles.sumOf { t ->
        val difference = if (abs(t) < 1e-3) t * t * t * (1.0 / 6 - t * t / 120) else t - sin(t)
        radius * radius / 2 * difference
    }
    return CurveMetrics(radius * abs(sweep), correction).takeIf { it.length.isFinite() && correction.isFinite() } ?: fallback
}

/** Templates sample equal parameter steps; rotation, winding and a new start do not change this. */
private fun measureSampledEllipse(points: List<Vec2>): CurveMetrics? {
    // Five samples at least: four rectangle corners alone cannot distinguish an ellipse.
    if (points.size < 5) return null
    val count = points.size
    val step = 2 * PI / count
    val center = Vec2(points.sumOf { it.x } / count, points.sumOf { it.y } / count)
    val u = points.first() - center
    val quarter = count / 4
    val angle = quarter * step
    val v = (points[quarter] - center - u * cos(angle)) * (1 / sin(angle))
    val cross = u.cross(v)
    val scale = maxOf(u.length(), v.length())
    if (!scale.isFinite() || !cross.isFinite() || abs(cross) <= Vec2.EPS * scale) return null
    if (points.indices.any { i -> points[i].dist(center + u * cos(i * step) + v * sin(i * step)) > scale * 1e-9 }) return null

    // Singular values of the two basis vectors give the semiaxes, independent of phase.
    val uu = u.dot(u); val vv = v.dot(v)
    val a = sqrt((uu + vv + hypot(uu - vv, 2 * u.dot(v))) / 2)
    val b = abs(cross) / a
    val n = 512
    val h = PI / (2 * n)
    val integral = (0..n).sumOf { i ->
        val t = i * h
        val weight = if (i == 0 || i == n) 1 else if (i % 2 == 0) 2 else 4
        weight * hypot(a * sin(t), b * cos(t))
    }
    val sampledArea = points.indices.sumOf { i -> points[i].cross(points[(i + 1) % count]) } / 2
    return CurveMetrics(4 * h * integral / 3, PI * cross - sampledArea)
        .takeIf { it.length.isFinite() && it.signedAreaCorrection.isFinite() }
}

/** Retains curve markings on surviving segments, even if an operation renumbers the vertices. */
internal fun carryCurveSegments(before: List<Vec2>, curved: Set<Int>, after: List<Vec2>): Set<Int> {
    if (before.isEmpty() || after.isEmpty()) return emptySet()
    val epsilon = 1e-5
    val segments = curved.filter { it in before.indices }.map { i ->
        before[i] to before[(i + 1) % before.size]
    }
    return after.indices.filterTo(mutableSetOf()) { i ->
        val a = after[i]
        val b = after[(i + 1) % after.size]
        segments.any { (start, end) ->
            val length = start.dist(end)
            val axis = (end - start).normalized()
            fun onSegment(point: Vec2): Boolean {
                val relative = point - start
                return kotlin.math.abs(axis.cross(relative)) <= epsilon && axis.dot(relative) in -epsilon..(length + epsilon)
            }
            length > epsilon && onSegment(a) && onSegment(b)
        }
    }
}
