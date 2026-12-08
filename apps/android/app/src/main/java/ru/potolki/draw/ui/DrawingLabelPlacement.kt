package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.sqrt

internal data class LabelLine(val start: Offset, val end: Offset)

internal const val DIMENSION_OFFSET_PREFS = "drawing_display"
internal const val DIMENSION_OFFSET_KEY = "dimension_offset_dp"
internal const val DEFAULT_DIMENSION_OFFSET = 64

internal fun dimensionLabelCandidates(anchor: Offset, outward: Offset, density: Float, preferredOffset: Float = 64f): List<Offset> {
    val tangent = Offset(-outward.y, outward.x)
    fun candidates(distancesDp: List<Float>): List<Offset> {
        val distances = distancesDp.map { it * density }
        return distances.map { anchor + outward * it } +
            distances.map { anchor - outward * it } +
            listOf(-1f, 1f).flatMap { side ->
                listOf(-1f, 1f).flatMap { direction ->
                    distances.map { distance -> anchor + outward * (distance * side) + tangent * (distance * 0.6f * direction) }
                }
            }
    }
    val shift = preferredOffset - 64f
    return candidates(listOf(64f, 52f, 40f, 28f).map { (it + shift).coerceAtLeast(12f) }) +
        candidates(listOf(84f + shift, 104f + shift))
}

internal fun ovalEdgeTowards(center: Offset, size: Size, target: Offset): Offset {
    val direction = target - center
    val rx = size.width / 2f
    val ry = size.height / 2f
    if (rx <= 0f || ry <= 0f || direction.getDistanceSquared() == 0f) return center
    val divisor = sqrt(direction.x * direction.x / (rx * rx) + direction.y * direction.y / (ry * ry))
    return center + direction / divisor
}

internal fun roundedLabelEdgeTowards(center: Offset, size: Size, target: Offset): Offset {
    val delta = target - center
    val distance = delta.getDistance()
    if (distance == 0f || size.width <= 0f || size.height <= 0f) return center
    val direction = delta / distance
    val halfWidth = size.width / 2f
    val radius = minOf(size.width, size.height) / 2f
    val halfHeight = size.height / 2f
    val flatHalfWidth = halfWidth - radius
    val topDistance = if (direction.y == 0f) Float.POSITIVE_INFINITY else halfHeight / kotlin.math.abs(direction.y)
    if (kotlin.math.abs(direction.x * topDistance) <= flatHalfWidth) {
        return center + direction * topDistance
    }
    val roundCenter = Offset(if (direction.x < 0f) -flatHalfWidth else flatHalfWidth, 0f)
    val projection = direction.x * roundCenter.x
    val discriminant = (projection * projection - roundCenter.getDistanceSquared() + radius * radius).coerceAtLeast(0f)
    return center + direction * (projection + sqrt(discriminant))
}

private fun lineIntersectsRect(line: LabelLine, rect: Rect): Boolean {
    val delta = line.end - line.start
    var low = 0f
    var high = 1f
    fun clip(origin: Float, direction: Float, min: Float, max: Float): Boolean {
        if (kotlin.math.abs(direction) < 0.0001f) return origin in min..max
        val first = (min - origin) / direction
        val second = (max - origin) / direction
        low = maxOf(low, minOf(first, second))
        high = minOf(high, maxOf(first, second))
        return low <= high
    }
    return clip(line.start.x, delta.x, rect.left, rect.right) &&
        clip(line.start.y, delta.y, rect.top, rect.bottom)
}

internal fun dimensionSourceVisible(viewport: Rect, lines: List<LabelLine>, bounds: Rect?): Boolean {
    if (bounds != null && !bounds.overlaps(viewport)) return false
    return lines.isEmpty() || lines.any { lineIntersectsRect(it, viewport) }
}

internal fun drawingLabelBounds(center: Offset, size: Size): Rect {
    val halfWidth = size.width / 2f
    val halfHeight = size.height / 2f
    return Rect(center.x - halfWidth, center.y - halfHeight, center.x + halfWidth, center.y + halfHeight)
}

internal fun findDrawingLabelPosition(
    size: Size,
    viewport: Rect,
    candidates: List<Offset>,
    obstacles: List<Rect>,
    lines: List<LabelLine> = emptyList(),
    leaderAnchor: Offset? = null,
    lineClearance: Float = 2f,
): Offset? {
    fun fits(center: Offset): Boolean {
    val bounds = drawingLabelBounds(center, size)
    val leader = leaderAnchor?.let { LabelLine(it, roundedLabelEdgeTowards(center, size, it)) }
    return bounds.left >= viewport.left && bounds.right <= viewport.right &&
        bounds.top >= viewport.top && bounds.bottom <= viewport.bottom &&
        obstacles.none { it.overlaps(bounds) } &&
        lines.none { lineIntersectsRect(it, bounds.inflate(lineClearance)) } &&
        (leader == null || obstacles.none { !it.contains(leader.start) && lineIntersectsRect(leader, it) })
    }
    candidates.firstOrNull(::fits)?.let { return it }
    if (viewport.width < size.width || viewport.height < size.height) return null
    val origin = leaderAnchor ?: candidates.firstOrNull() ?: return null
    val minX = viewport.left + size.width / 2f
    val maxX = viewport.right - size.width / 2f
    val minY = viewport.top + size.height / 2f
    val maxY = viewport.bottom - size.height / 2f
    val columns = minOf(24, maxOf(1, ((maxX - minX) / maxOf(12f, size.width / 2f)).toInt() + 1))
    val rows = minOf(24, maxOf(1, ((maxY - minY) / maxOf(12f, size.height / 2f)).toInt() + 1))
    val fallback = buildList {
        for (row in 0 until rows) for (column in 0 until columns) {
            val x = if (columns == 1) (minX + maxX) / 2f else minX + (maxX - minX) * column / (columns - 1)
            val y = if (rows == 1) (minY + maxY) / 2f else minY + (maxY - minY) * row / (rows - 1)
            add(Offset(x, y))
        }
    }
    return fallback.sortedBy { (it - origin).getDistanceSquared() }.firstOrNull(::fits)
}
