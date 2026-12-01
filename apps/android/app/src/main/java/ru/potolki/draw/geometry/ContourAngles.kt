package ru.potolki.draw.geometry

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Verified circle recovered from sampled points, with the traversal direction of the sweep. */
internal data class SampledCircle(
    val center: Vec2,
    val radius: Double,
    /** Sign of the accumulated sweep along the sampled order. */
    val sweepSign: Double,
) {
    /**
     * Unit tangent in the direction of travel at [point] taken from this circle.
     * Positive sweep turns counter-clockwise, so the tangent is rotated by the sweep sign.
     */
    fun tangentAt(point: Vec2): Vec2? {
        val relative = point - center
        if (relative.length() <= Vec2.EPS) return null
        return Vec2(-relative.y, relative.x) * (sweepSign / relative.length())
    }

    /** Point reached after rotating [degrees] around the centre, in the traversal direction. */
    fun pointAt(angleRad: Double): Vec2 = Vec2(
        center.x + radius * cos(angleRad),
        center.y + radius * sin(angleRad),
    )
}

/**
 * Recovers the circle behind sampled points. Returns null unless every sample lies on it,
 * so a tessellated polyline that is not circular is never reported as an arc.
 */
internal fun fitSampledCircle(points: List<Vec2>): SampledCircle? {
    if (points.size < 3) return null
    val origin = points.first()
    val local = points.map { it - origin }
    val u = local[local.size / 3]
    val v = local[local.size * 2 / 3]
    val determinant = 2 * u.cross(v)
    if (!determinant.isFinite() || abs(determinant) <= 1e-10 * u.length() * v.length()) return null
    val center = Vec2(
        (u.dot(u) * v.y - v.dot(v) * u.y) / determinant,
        (u.x * v.dot(v) - v.x * u.dot(u)) / determinant,
    )
    val radius = center.length()
    if (!radius.isFinite() || radius <= Vec2.EPS) return null
    if (local.any { abs(it.dist(center) - radius) > maxOf(1e-7, radius * 1e-10) }) return null

    val steps = (0 until local.lastIndex).map { i ->
        val a = local[i] - center
        val b = local[i + 1] - center
        atan2(a.cross(b), a.dot(b))
    }
    // A single sample cannot define a direction and opposed turns mean this is not one arc.
    if (steps.isEmpty() || steps.any { abs(it) >= PI - 1e-9 }) return null
    val sweep = steps.sum()
    if (!sweep.isFinite() || abs(sweep) <= 1e-12) return null
    val sign = if (sweep > 0) 1.0 else -1.0
    if (steps.any { it * sign <= 0 }) return null
    return SampledCircle(center + origin, radius, sign)
}

/**
 * Interior angle where a straight wall meets a circular arc, measured against the arc's tangent.
 *
 * [tangentIn] is the direction of travel arriving at the joint, [tangentOut] the direction
 * leaving it. [windingSign] is the sign of the true signed area of the whole contour.
 * Returns null for a degenerate or reversed joint.
 */
internal fun tangentJointAngleDeg(tangentIn: Vec2, tangentOut: Vec2, windingSign: Double): Double? {
    if (windingSign == 0.0) return null
    if (abs(tangentIn.length() - 1.0) > 1e-6 || abs(tangentOut.length() - 1.0) > 1e-6) return null
    val cross = tangentIn.cross(tangentOut)
    val dot = tangentIn.dot(tangentOut)
    if (!cross.isFinite() || !dot.isFinite()) return null
    val turn = atan2(cross, dot)
    // A full reversal has no single interior angle.
    if (abs(abs(turn) - PI) <= 1e-9) return null
    val interior = PI - windingSign * turn
    return Math.toDegrees(interior).takeIf { it.isFinite() && it > 0.0 && it < 360.0 }
}

/**
 * Sector of a joint as screen degrees, for a canvas whose vertical axis points down.
 *
 * The rays are the reverse of the arriving direction and the departing direction, so the
 * filled sector is the interior one. The caller draws an arc from [first] by [second] degrees.
 */
internal fun jointSectorScreen(tangentIn: Vec2, tangentOut: Vec2): Pair<Float, Float>? {
    if (abs(tangentIn.length() - 1.0) > 1e-6 || abs(tangentOut.length() - 1.0) > 1e-6) return null
    fun screenDegrees(vector: Vec2): Double = Math.toDegrees(atan2(-vector.y, vector.x))
    val start = screenDegrees(Vec2(-tangentIn.x, -tangentIn.y))
    val end = screenDegrees(tangentOut)
    var sweep = ((end - start) % 360.0 + 360.0) % 360.0
    if (sweep > 180.0) sweep -= 360.0
    if (!sweep.isFinite()) return null
    return start.toFloat() to sweep.toFloat()
}
