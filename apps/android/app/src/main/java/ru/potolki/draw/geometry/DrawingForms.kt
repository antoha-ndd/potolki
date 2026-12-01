package ru.potolki.draw.geometry

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Геометрия чертежа в сантиметрах. Замкнутые контуры не дублируют первую точку. */
object DrawingForms {
    enum class CornerOperation { ROUND, CHAMFER, NOTCH, EXTENSION }

    fun rectangle(widthCm: Double, heightCm: Double): List<Vec2> {
        requireSize(widthCm)
        requireSize(heightCm)
        return listOf(Vec2(0.0, 0.0), Vec2(widthCm, 0.0), Vec2(widthCm, heightCm), Vec2(0.0, heightCm))
    }

    /** [widthCm] и [heightCm] — полные оси эллипса. */
    fun ellipse(widthCm: Double, heightCm: Double, segments: Int = 48): List<Vec2> {
        requireSize(widthCm)
        requireSize(heightCm)
        require(segments in 4..MAX_SEGMENTS) { "Количество точек эллипса должно быть от 4 до $MAX_SEGMENTS" }
        return List(segments) { i ->
            val angle = 2.0 * PI * i / segments
            Vec2(widthCm * ((1.0 + cos(angle)) / 2.0), heightCm * ((1.0 + sin(angle)) / 2.0))
        }
    }

    /** Правильный многоугольник для начального эскиза; первая сторона горизонтальна. */
    fun regularPolygon(sides: Int, sideCm: Double): List<Vec2> {
        require(sides in 3..MAX_SEGMENTS) { "Количество вершин должно быть от 3 до $MAX_SEGMENTS" }
        requireSize(sideCm)
        val halfStep = PI / sides
        val radius = (sideCm / 2.0) / sin(halfStep)
        val center = Vec2(sideCm / 2.0, radius * cos(halfStep))
        return List(sides) { i ->
            when (i) {
                0 -> Vec2(0.0, 0.0)
                1 -> Vec2(sideCm, 0.0)
                else -> center + polar(2.0 * halfStep * i - PI / 2.0 - halfStep) * radius
            }
        }.also { points -> require(points.all { it.hasFiniteCoordinates() }) { "Слишком большая сторона многоугольника" } }
    }

    /**
     * Скругление использует радиус [sizeCm]. Для других форм размеры — отступы
     * от вершины вдоль предыдущей и следующей стороны соответственно.
     * Вырез уменьшает, а выступ увеличивает площадь при любом направлении обхода.
     */
    fun editCorner(
        points: List<Vec2>,
        vertexIndex: Int,
        operation: CornerOperation,
        sizeCm: Double,
        secondSizeCm: Double = sizeCm
    ): List<Vec2> {
        val originalArea = validateContour(points)
        require(vertexIndex in points.indices) { "Выберите вершину контура" }
        requireSize(sizeCm)
        if (operation != CornerOperation.ROUND) requireSize(secondSizeCm)

        val n = points.size
        val vertex = points[vertexIndex]
        val previousWall = points[(vertexIndex + n - 1) % n] - vertex
        val nextWall = points[(vertexIndex + 1) % n] - vertex
        val previous = previousWall.normalized()
        val next = nextWall.normalized()
        val turn = previous.cross(next)
        require(abs(turn) > Vec2.EPS) { "На выбранной вершине нет угла" }

        val angle = atan2(abs(turn), previous.dot(next))
        val previousOffset = if (operation == CornerOperation.ROUND) sizeCm / tan(angle / 2.0) else sizeCm
        val nextOffset = if (operation == CornerOperation.ROUND) previousOffset else secondSizeCm
        require(previousOffset < previousWall.length() - Vec2.EPS && nextOffset < nextWall.length() - Vec2.EPS) {
            "Форма выходит за пределы соседних стен"
        }

        val previousDelta = previous * previousOffset
        val nextDelta = next * nextOffset
        val start = vertex + previousDelta
        val end = vertex + nextDelta
        val replacement = when (operation) {
            CornerOperation.ROUND -> {
                val center = start + perpendicular(previous) * (if (turn > 0.0) sizeCm else -sizeCm)
                val startVector = start - center
                val endVector = end - center
                val sweep = atan2(startVector.cross(endVector), startVector.dot(endVector))
                val segmentCount = ceil(abs(sweep) / (PI / 24.0)).toInt().coerceAtLeast(2)
                sampleArc(start, end, segmentCount) { t ->
                    center + polar(atan2(startVector.y, startVector.x) + sweep * t) * sizeCm
                }
            }
            CornerOperation.CHAMFER -> listOf(start, end)
            CornerOperation.NOTCH, CornerOperation.EXTENSION -> {
                val convex = turn * originalArea < 0.0
                if (convex == (operation == CornerOperation.NOTCH)) {
                    listOf(start, vertex + previousDelta + nextDelta, end)
                } else {
                    listOf(
                        start,
                        start - nextDelta,
                        vertex - previousDelta - nextDelta,
                        end - previousDelta,
                        end
                    )
                }
            }
        }
        val result = points.take(vertexIndex) + replacement + points.drop(vertexIndex + 1)
        validateContour(result)
        return result
    }

    /**
     * Круговая дуга через концы хорды, включая обе точки. Положительная стрела
     * откладывается влево от направления [start] → [end] в координатах чертежа.
     * Стрела больше половины хорды задаёт дугу больше полуокружности.
     */
    fun wallArc(start: Vec2, end: Vec2, sagittaCm: Double, segments: Int = 16): List<Vec2> {
        require(segments in 2..MAX_SEGMENTS) { "Количество отрезков дуги должно быть от 2 до $MAX_SEGMENTS" }
        require(start.hasFiniteCoordinates() && end.hasFiniteCoordinates()) { "Неверные координаты стены" }
        require(sagittaCm.isFinite()) { "Введите конечную стрелу дуги" }
        val chord = end - start
        val distance = chord.length()
        require(distance.isFinite() && distance > Vec2.EPS) { "Концы стены должны различаться" }
        if (abs(sagittaCm) <= Vec2.EPS) return listOf(start, end)

        val tangent = chord * (1.0 / distance)
        val normal = perpendicular(tangent)
        val halfChord = distance / 2.0
        val midpoint = start + chord * 0.5
        val height = abs(sagittaCm)
        val direction = if (sagittaCm > 0.0) 1.0 else -1.0
        val halfSweep = 2.0 * atan2(height, halfChord)
        val radius = height / 2.0 + (halfChord / 2.0) * (halfChord / height)
        require(radius.isFinite()) { "Невозможно построить дугу с такой стрелой" }

        return sampleArc(start, end, segments) { t ->
            val angleFromMiddle = (2.0 * t - 1.0) * halfSweep
            val halfSine = sin(angleFromMiddle / 2.0)
            // Эквивалентно R(cos(angleFromMiddle) − 1), устойчиво для пологой дуги.
            val altitude = height - (radius * halfSine) * (2.0 * halfSine)
            midpoint + tangent * (radius * sin(angleFromMiddle)) + normal * (direction * altitude)
        }.also { points -> require(points.all { it.hasFiniteCoordinates() }) { "Неверные координаты дуги" } }
    }

    /** Заменяет ребро [edgeIndex] → следующее, в том числе последнее замыкающее ребро. */
    fun bendWall(points: List<Vec2>, edgeIndex: Int, sagittaCm: Double, segments: Int = 16): List<Vec2> {
        validateContour(points)
        require(edgeIndex in points.indices) { "Выберите стену контура" }
        val arc = wallArc(points[edgeIndex], points[(edgeIndex + 1) % points.size], sagittaCm, segments)
        val split = edgeIndex + 1
        val result = points.take(split) + arc.subList(1, arc.lastIndex) + points.drop(split)
        validateContour(result)
        return result
    }

    /**
     * Circular compensation at a corner. The arc replaces the corner between the capture points
     * and bulges toward the vertex, which removes the lens-shaped piece at a convex corner and
     * adds one at a reflex corner. EasyCeiling offers the same form on ordinary rectangle corners,
     * so both kinds are accepted; the capture and depth limits below keep the result simple.
     */
    fun antiLens(points: List<Vec2>, index: Int, captureCm: Double, depthCm: Double): List<Vec2> {
        val winding = validateContour(points)
        require(index in points.indices) { "Выберите угол контура" }
        requireSize(captureCm)
        requireSize(depthCm)
        val corner = points[index]
        val previous = points[(index + points.lastIndex) % points.size] - corner
        val next = points[(index + 1) % points.size] - corner
        require(abs(previous.normalized().cross(next.normalized())) > 1e-6) { "На выбранной вершине нет угла" }
        require(captureCm < minOf(previous.length(), next.length()) - Vec2.EPS) { "Захват должен быть короче обеих прилегающих сторон" }
        val start = corner + previous.normalized() * captureCm
        val end = corner + next.normalized() * captureCm
        val chord = end - start
        require(depthCm <= chord.length() / 2.0) { "Глубина не должна превышать половину хорды" }
        val signedDepth = if (chord.cross(corner - start) > 0.0) depthCm else -depthCm
        val outline = points.take(index) + wallArc(start, end, signedDepth, 32) + points.drop(index + 1)
        validateContour(outline)
        return outline
    }

    private fun validateContour(points: List<Vec2>): Double {
        require(points.size >= 3) { "Контур должен иметь минимум 3 вершины" }
        require(points.all { it.hasFiniteCoordinates() }) { "Неверные координаты контура" }
        val origin = points.first()
        var signedDoubleArea = 0.0
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            require(a.dist(b) > Vec2.EPS) { "Соседние точки контура совпадают" }
            signedDoubleArea += (a - origin).cross(b - origin)
        }
        require(signedDoubleArea.isFinite() && abs(signedDoubleArea) > Vec2.EPS) { "Площадь контура должна быть больше нуля" }
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            val previous = points[(i + points.lastIndex) % points.size]
            require(!pointOnSegment(b, previous, a) && !pointOnSegment(previous, a, b)) {
                "Форма накладывается на соседнюю стену"
            }
            for (j in i + 2 until points.size) {
                if (i == 0 && j == points.lastIndex) continue
                val c = points[j]
                val d = points[(j + 1) % points.size]
                require(!ContourSolver.segmentsIntersect(a, b, c, d) &&
                    !pointOnSegment(a, c, d) && !pointOnSegment(b, c, d) &&
                    !pointOnSegment(c, a, b) && !pointOnSegment(d, a, b)) {
                    "Форма пересекает контур"
                }
            }
        }
        return signedDoubleArea
    }

    private fun pointOnSegment(point: Vec2, a: Vec2, b: Vec2): Boolean {
        val direction = (b - a).normalized()
        val delta = point - a
        val along = delta.dot(direction)
        return abs(delta.cross(direction)) <= Vec2.EPS && along >= -Vec2.EPS && along <= a.dist(b) + Vec2.EPS
    }

    private inline fun sampleArc(start: Vec2, end: Vec2, segments: Int, point: (Double) -> Vec2): List<Vec2> =
        List(segments + 1) { i ->
            when (i) {
                0 -> start
                segments -> end
                else -> point(i.toDouble() / segments)
            }
        }

    private fun Vec2.hasFiniteCoordinates() = x.isFinite() && y.isFinite()
    private fun perpendicular(vector: Vec2) = Vec2(-vector.y, vector.x)
    private fun polar(angle: Double) = Vec2(cos(angle), sin(angle))

    private fun requireSize(size: Double) {
        require(size.isFinite() && size > Vec2.EPS) { "Размер должен быть больше нуля" }
    }

    private const val MAX_SEGMENTS = 720
}
