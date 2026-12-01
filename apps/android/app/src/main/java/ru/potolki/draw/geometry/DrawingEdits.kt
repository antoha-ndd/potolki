package ru.potolki.draw.geometry

import kotlin.math.abs

/** Edits closed contours in centimetres. The first vertex is not repeated at the end. */
object DrawingEdits {
    enum class CutoutShape { CIRCLE, ELLIPSE, RECTANGLE }

    /** Inserts a vertex at [distanceCm] from the start of the directed wall. */
    fun insertPoint(points: List<Vec2>, edgeIndex: Int, distanceCm: Double): List<Vec2> {
        validateContour(points)
        require(edgeIndex in points.indices) { "Выберите стену контура" }
        val start = points[edgeIndex]
        val wall = points[(edgeIndex + 1) % points.size] - start
        val length = wall.length()
        require(distanceCm.isFinite() && distanceCm > Vec2.EPS && distanceCm < length - Vec2.EPS) {
            "Расстояние должно быть больше нуля и меньше длины стены"
        }
        val index = edgeIndex + 1
        val result = points.take(index) + (start + wall * (distanceCm / length)) + points.drop(index)
        validateContour(result)
        return result
    }

    /** Removes the selected vertex and joins its two neighbours. */
    fun deleteCorner(points: List<Vec2>, vertexIndex: Int): List<Vec2> {
        validateContour(points)
        require(vertexIndex in points.indices) { "Выберите вершину контура" }
        require(points.size > 3) { "В контуре должно оставаться не менее трёх вершин" }
        val result = points.take(vertexIndex) + points.drop(vertexIndex + 1)
        validateContour(result)
        require((signedDoubleArea(result) > 0.0) == (signedDoubleArea(points) > 0.0)) {
            "Удаление вершины меняет направление обхода контура"
        }
        return result
    }

    /** Positive offsets move the wall inward. Its new ends meet the two adjacent wall lines. */
    fun shiftWall(points: List<Vec2>, edgeIndex: Int, offsetCm: Double): List<Vec2> {
        validateContour(points)
        require(edgeIndex in points.indices) { "Выберите стену контура" }
        require(offsetCm.isFinite()) { "Введите конечное смещение стены" }
        if (offsetCm == 0.0) return points.toList()

        val size = points.size
        val endIndex = (edgeIndex + 1) % size
        val start = points[edgeIndex]
        val end = points[endIndex]
        val previous = points[(edgeIndex + size - 1) % size]
        val next = points[(endIndex + 1) % size]
        val wallDirection = (end - start).normalized()
        val previousDirection = (start - previous).normalized()
        val nextDirection = (next - end).normalized()
        val area = signedDoubleArea(points)
        val winding = if (area > 0.0) 1.0 else -1.0
        val inward = Vec2(-wallDirection.y, wallDirection.x) * winding
        val offset = inward * offsetCm

        // Express each intersection relative to its original corner to avoid subtracting large coordinates.
        fun intersect(corner: Vec2, adjacent: Vec2): Vec2 {
            val denominator = adjacent.cross(wallDirection)
            require(abs(denominator) > Vec2.EPS) { "Стена параллельна одной из соседних стен" }
            return corner + adjacent * (offset.cross(wallDirection) / denominator)
        }

        val newStart = intersect(start, previousDirection)
        val newEnd = intersect(end, nextDirection)
        require((newStart - previous).dot(previousDirection) > Vec2.EPS &&
            (newEnd - newStart).dot(wallDirection) > Vec2.EPS &&
            (next - newEnd).dot(nextDirection) > Vec2.EPS) {
            "Смещение убирает стену или меняет её направление"
        }
        val result = points.toMutableList().apply {
            this[edgeIndex] = newStart
            this[endIndex] = newEnd
        }.toList()
        validateContour(result)
        require((signedDoubleArea(result) > 0.0) == (area > 0.0)) {
            "Смещение меняет направление обхода контура"
        }
        return result
    }

    /** Places an axis-aligned cutout at [center]. A circle uses [widthCm] as its diameter. */
    fun placeCutout(
        points: List<Vec2>,
        shape: CutoutShape,
        center: Vec2,
        widthCm: Double,
        heightCm: Double = widthCm,
        existingCutouts: List<List<Vec2>> = emptyList()
    ): List<Vec2> {
        require(center.x.isFinite() && center.y.isFinite()) { "Неверные координаты центра выреза" }
        val height = if (shape == CutoutShape.CIRCLE) widthCm else heightCm
        val outline = when (shape) {
            CutoutShape.CIRCLE, CutoutShape.ELLIPSE -> DrawingForms.ellipse(widthCm, height)
            CutoutShape.RECTANGLE -> DrawingForms.rectangle(widthCm, height)
        }
        val origin = center - Vec2(widthCm / 2.0, height / 2.0)
        val result = outline.map { origin + it }
        validateCutouts(points, existingCutouts + listOf(result))
        return result
    }

    /** Each cutout must lie strictly inside the outer contour and be disjoint from every other cutout. */
    fun validateCutouts(points: List<Vec2>, cutouts: List<List<Vec2>>) {
        validateContour(points)
        cutouts.forEachIndexed { index, cutout ->
            validateContour(cutout)
            // One vertex plus disjoint boundaries is sufficient for two simple closed polygons.
            require(isInside(cutout.first(), points) && !boundariesMeet(points, cutout)) {
                "Вырез должен целиком находиться внутри контура и не касаться стен"
            }
            for (otherIndex in 0 until index) {
                val other = cutouts[otherIndex]
                require(!boundariesMeet(other, cutout) && !isInside(cutout.first(), other) &&
                    !isInside(other.first(), cutout)) {
                    "Вырезы не должны пересекаться, касаться или находиться один внутри другого"
                }
            }
        }
    }

    private fun validateContour(points: List<Vec2>) {
        val result = SketchGeometry.solve(points)
        require(result.problem == null) { result.problem.orEmpty() }
        require(result.areaCm2.isFinite() && result.areaCm2 > 0.0 && result.perimeterCm.isFinite()) {
            "Размеры контура выходят за пределы точности расчёта"
        }
    }

    private fun signedDoubleArea(points: List<Vec2>): Double {
        val origin = points.first()
        return points.indices.sumOf { i ->
            (points[i] - origin).cross(points[(i + 1) % points.size] - origin)
        }
    }

    private fun isInside(point: Vec2, polygon: List<Vec2>): Boolean {
        var inside = false
        for (i in polygon.indices) {
            val a = polygon[i] - point
            val b = polygon[(i + 1) % polygon.size] - point
            if ((a.y > 0.0) != (b.y > 0.0)) {
                val fraction = -a.y / (b.y - a.y)
                val crossingX = a.x + (b.x - a.x) * fraction
                if (crossingX > 0.0) inside = !inside
            }
        }
        return inside
    }

    private fun boundariesMeet(first: List<Vec2>, second: List<Vec2>): Boolean = first.indices.any { i ->
        val a = first[i]
        val b = first[(i + 1) % first.size]
        second.indices.any { j ->
            segmentsMeet(a, b, second[j], second[(j + 1) % second.size])
        }
    }

    private fun segmentsMeet(a: Vec2, b: Vec2, c: Vec2, d: Vec2): Boolean {
        fun orientation(start: Vec2, end: Vec2, point: Vec2): Int {
            val edge = end - start
            val distance = (edge * (1.0 / edge.length())).cross(point - start)
            return when {
                distance > Vec2.EPS -> 1
                distance < -Vec2.EPS -> -1
                else -> 0
            }
        }

        fun inBounds(start: Vec2, end: Vec2, point: Vec2): Boolean =
            point.x >= minOf(start.x, end.x) - Vec2.EPS && point.x <= maxOf(start.x, end.x) + Vec2.EPS &&
                point.y >= minOf(start.y, end.y) - Vec2.EPS && point.y <= maxOf(start.y, end.y) + Vec2.EPS

        val abc = orientation(a, b, c)
        val abd = orientation(a, b, d)
        val cda = orientation(c, d, a)
        val cdb = orientation(c, d, b)
        return (abc * abd < 0 && cda * cdb < 0) ||
            (abc == 0 && inBounds(a, b, c)) || (abd == 0 && inBounds(a, b, d)) ||
            (cda == 0 && inBounds(c, d, a)) || (cdb == 0 && inBounds(c, d, b))
    }
}
