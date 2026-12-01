package ru.potolki.draw.geometry

import kotlin.math.abs

/** A reference on the closed base contour; vertex and side indices are zero-based. */
sealed interface SeamReference {
    data class Wall(val sideIndex: Int) : SeamReference
    data class Diagonal(val from: Int, val to: Int) : SeamReference
    enum class Axis : SeamReference { X, Y }

    fun vertexPair(vertexCount: Int): Pair<Int, Int>? = when (this) {
        is Wall -> if (vertexCount >= 3 && sideIndex in 0 until vertexCount) {
            sideIndex to (sideIndex + 1) % vertexCount
        } else null
        is Diagonal -> if (from in 0 until vertexCount && to in 0 until vertexCount &&
            abs(from - to) in 2 until vertexCount - 1
        ) from to to else null
        is Axis -> null
    }
}

data class SeamSettings(
    val reference: SeamReference = SeamReference.Wall(0),
    /** Perpendicular distances in cm: inward for walls, signed left of a diagonal or drawing axis. */
    val offsetsCm: List<Double> = emptyList(),
    val shrinkXPercent: Double = 7.0,
    val shrinkYPercent: Double = 7.0
)

/** Points remain in the original drawing's centimetre coordinates. */
data class SeamSegment(val start: Vec2, val end: Vec2)

data class SeamOffsetPreview(val offsetCm: Double, val segments: List<SeamSegment>)

data class SeamMetrics(
    /** Bounding dimensions measured along and across the reference respectively. */
    val widthCm: Double,
    val heightCm: Double,
    val areaCm2: Double,
    val seamLengthCm: Double
)

data class SeamPreview(
    val offsets: List<SeamOffsetPreview>,
    val fitted: SeamMetrics,
    val shrunk: SeamMetrics,
    /** Signed offset at the midpoint of the contour's projected Y extent. */
    val centerOffsetCm: Double
) {
    val segments: List<SeamSegment> get() = offsets.flatMap { it.segments }
}

object SeamGeometry {
    /** Returns null when the settings cannot be interpreted or the polygon is not simple. */
    fun preview(
        vertices: List<Vec2>,
        settings: SeamSettings,
        cutouts: List<List<Vec2>> = emptyList(),
        netAreaCm2: Double? = null,
    ): SeamPreview? {
        val reference = settings.reference
        val pair = reference.vertexPair(vertices.size)
        if (pair == null && reference !is SeamReference.Axis) return null
        if (listOf(settings.shrinkXPercent, settings.shrinkYPercent).any { !(it >= 0.0 && it < 100.0) }) return null
        val wall = settings.reference is SeamReference.Wall
        if (settings.offsetsCm.any { !it.isFinite() || (wall && it < 0.0) }) return null
        val contour = SketchGeometry.solve(vertices)
        if (contour.problem != null || !contour.areaCm2.isFinite()) return null
        if (cutouts.isNotEmpty()) {
            try {
                DrawingEdits.validateCutouts(vertices, cutouts)
            } catch (_: IllegalArgumentException) {
                return null
            }
        }
        val materialArea = netAreaCm2 ?: (contour.areaCm2 - cutouts.sumOf(ContourSolver::polygonArea))

        val origin = if (pair != null) vertices[pair.first] else {
            Vec2(vertices.minOf { it.x } / 2 + vertices.maxOf { it.x } / 2,
                vertices.minOf { it.y } / 2 + vertices.maxOf { it.y } / 2)
        }
        val xAxis = when (reference) {
            SeamReference.Axis.X -> Vec2(1.0, 0.0)
            SeamReference.Axis.Y -> Vec2(0.0, 1.0)
            else -> (vertices[requireNotNull(pair).second] - origin).normalized()
        }
        if (xAxis.length() < Vec2.EPS) return null
        var yAxis = Vec2(-xAxis.y, xAxis.x)
        // The interior approaches every edge on the same side, determined by polygon winding.
        val winding = vertices.indices.sumOf { i ->
            (vertices[i] - origin).cross(vertices[(i + 1) % vertices.size] - origin)
        }
        if (wall && winding < 0.0) yAxis = yAxis * -1.0
        fun project(point: Vec2): Vec2 {
            val relative = point - origin
            return Vec2(relative.dot(xAxis), relative.dot(yAxis))
        }
        val local = vertices.map(::project)
        val localCutouts = cutouts.map { it.map(::project) }
        val minY = local.minOf { it.y }
        val maxY = local.maxOf { it.y }
        val width = local.maxOf { it.x } - local.minOf { it.x }
        val height = maxY - minY
        val epsilon = maxOf(1e-9, maxOf(width, height) * 1e-12)
        val offsets = settings.offsetsCm.map { if (it == 0.0) 0.0 else it }.distinct().map { offset ->
            val segments = if (offset < minY - epsilon || offset > maxY + epsilon) emptyList() else {
                clipHorizontal(local, localCutouts, offset, epsilon).map { (start, end) ->
                    SeamSegment(origin + xAxis * start + yAxis * offset, origin + xAxis * end + yAxis * offset)
                }
            }
            SeamOffsetPreview(offset, segments)
        }
        val length = offsets.sumOf { row -> row.segments.sumOf { it.start.dist(it.end) } }
        val xScale = 1.0 - settings.shrinkXPercent / 100.0
        val yScale = 1.0 - settings.shrinkYPercent / 100.0
        return SeamPreview(
            offsets = offsets,
            fitted = SeamMetrics(width, height, materialArea, length),
            shrunk = SeamMetrics(width * xScale, height * yScale, materialArea * xScale * yScale, length * xScale),
            centerOffsetCm = when (reference) {
                is SeamReference.Axis -> 0.0
                is SeamReference.Wall -> (minY + height / 2.0).coerceAtLeast(0.0)
                is SeamReference.Diagonal -> minY + height / 2.0
            },
        )
    }

    /**
     * Intersections bracket open intervals that are either inside or outside; classify each
     * midpoint instead of pairing raw crossings, which is ambiguous at vertices and on walls.
     */
    private fun clipHorizontal(outer: List<Vec2>, cutouts: List<List<Vec2>>, y: Double, eps: Double): List<Pair<Double, Double>> {
        val hits = buildList {
            for (polygon in listOf(outer) + cutouts) for (i in polygon.indices) {
                val a = polygon[i]
                val b = polygon[(i + 1) % polygon.size]
                if (abs(a.y - y) <= eps) add(a.x)
                if (abs(b.y - y) <= eps) add(b.x)
                if ((a.y < y - eps && b.y > y + eps) || (a.y > y + eps && b.y < y - eps)) {
                    add(a.x + (b.x - a.x) * ((y - a.y) / (b.y - a.y)))
                }
            }
        }.sorted()
        val unique = mutableListOf<Double>()
        for (x in hits) if (unique.isEmpty() || x - unique.last() > eps) unique.add(x)

        val result = mutableListOf<Pair<Double, Double>>()
        for ((start, end) in unique.zipWithNext()) {
            val midpoint = Vec2(start + (end - start) / 2.0, y)
            if (locate(outer, midpoint, eps) != Location.Inside || cutouts.any { locate(it, midpoint, eps) != Location.Outside }) continue
            val previous = result.lastOrNull()
            if (previous != null && abs(previous.second - start) <= eps) {
                result[result.lastIndex] = previous.first to end
            } else {
                result.add(start to end)
            }
        }
        return result
    }

    private enum class Location { Outside, Boundary, Inside }

    private fun locate(polygon: List<Vec2>, p: Vec2, eps: Double): Location {
        var inside = false
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[(i + 1) % polygon.size]
            val edge = b - a
            val displacement = p - a
            val direction = edge.normalized()
            if (abs(direction.cross(displacement)) <= eps &&
                direction.dot(displacement) in -eps..(edge.length() + eps)
            ) return Location.Boundary

            if ((a.y > p.y) != (b.y > p.y)) {
                val x = a.x + edge.x * ((p.y - a.y) / edge.y)
                if (p.x < x) inside = !inside
            }
        }
        return if (inside) Location.Inside else Location.Outside
    }
}
