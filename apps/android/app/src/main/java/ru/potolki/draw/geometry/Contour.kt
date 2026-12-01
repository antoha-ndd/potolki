package ru.potolki.draw.geometry

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Точка на плоскости. Единицы — сантиметры, как принято в отрасли. */
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(k: Double) = Vec2(x * k, y * k)

    fun dist(o: Vec2): Double = hypot(x - o.x, y - o.y)
    fun length(): Double = hypot(x, y)
    fun normalized(): Vec2 {
        val l = length()
        return if (l < EPS) Vec2(0.0, 0.0) else Vec2(x / l, y / l)
    }

    fun cross(o: Vec2): Double = x * o.y - y * o.x
    fun dot(o: Vec2): Double = x * o.x + y * o.y

    companion object {
        const val EPS = 1e-9
    }
}

/** Диагональ между вершинами с индексами 0-based (from < to). */
data class Diagonal(val from: Int, val to: Int, val lengthCm: Double)

/**
 * Входные данные замера.
 *
 * [sides] — длины сторон по часовой стрелке: sides[i] = |V[i] → V[(i+1) % n]|.
 * [diagonals] — избыточные промеры; для определённости нужно ровно n − 3.
 */
data class ContourSpec(
    val sides: List<Double>,
    val diagonals: List<Diagonal> = emptyList()
) {
    val vertexCount: Int get() = sides.size

    /** Диагоналей не хватает до n − 3 — фигура не определена. */
    val missingDiagonals: Int get() = max(0, (sides.size - 3) - diagonals.size)
}

/** Вид измерения, по которому считается невязка. */
enum class MeasureKind { SIDE, DIAGONAL }

/** Расхождение между введённым размером и тем, что получился на построенном контуре. */
data class Residual(
    val kind: MeasureKind,
    val fromVertex: Int,
    val toVertex: Int,
    val measuredCm: Double,
    val computedCm: Double
) {
    val deltaCm: Double get() = computedCm - measuredCm

    fun label(): String = if (kind == MeasureKind.SIDE) {
        "сторона ${vertexName(fromVertex)}-${vertexName(toVertex)}"
    } else {
        "диагональ ${vertexName(fromVertex)}-${vertexName(toVertex)}"
    }

    fun describe(): String {
        val sign = if (deltaCm >= 0) "+" else "−"
        return "${label()}: введено ${fmt(measuredCm)}, получено ${fmt(computedCm)} ($sign${fmt(abs(deltaCm))} см)"
    }
}

sealed interface ContourResult {
    /** Контур восстановлен. */
    data class Built(
        val vertices: List<Vec2>,
        /** Внутренние углы в градусах, по одному на вершину. */
        val interiorAnglesDeg: List<Double>,
        val areaCm2: Double,
        val perimeterCm: Double,
        val residuals: List<Residual>,
        val selfIntersecting: Boolean,
        /** Наибольшая невязка по модулю, см. */
        val maxResidualCm: Double,
        /** Углы, отклонившиеся от 90° сильнее допуска (индекс вершины → отклонение). */
        val nonRightAngles: Map<Int, Double>
    ) : ContourResult

    /** Данных недостаточно: перечислены диагонали, которые нужно домерить. */
    data class NeedsMoreMeasurements(
        val required: List<Pair<Int, Int>>,
        val reason: String
    ) : ContourResult

    /** Введённые размеры несовместимы (не выполняется неравенство треугольника и т.п.). */
    data class Inconsistent(val reason: String) : ContourResult
}

/** Русские имена вершин: A, B, C … Z, затем A1, B1 … */
fun vertexName(index: Int): String {
    val letter = ('A' + (index % 26))
    val cycle = index / 26
    return if (cycle == 0) letter.toString() else "$letter$cycle"
}

internal fun fmt(v: Double): String {
    val rounded = Math.round(v * 10.0) / 10.0
    return if (abs(rounded - Math.round(rounded).toDouble()) < 1e-9) {
        Math.round(rounded).toString()
    } else {
        val s = String.format("%.1f", rounded)
        s.replace('.', ',')
    }
}

object ContourSolver {

    /** Допуск на невязку: 0,5 см — верхняя граница регламентной точности замера. */
    const val TOLERANCE_CM = 0.5

    /** Порог «пьяного угла»: отклонение от 90°, после которого стоит предупредить. */
    const val NON_RIGHT_THRESHOLD_DEG = 2.0

    fun solve(spec: ContourSpec): ContourResult {
        val n = spec.vertexCount
        if (n < 3) {
            return ContourResult.NeedsMoreMeasurements(
                required = emptyList(),
                reason = "Контур должен иметь минимум 3 вершины"
            )
        }
        if (spec.sides.any { it <= 0.0 }) {
            return ContourResult.Inconsistent("Длины сторон должны быть больше нуля")
        }

        val dist = DistanceIndex(spec)
        val placed = arrayOfNulls<Vec2>(n)

        // Вершины A и B фиксируют систему координат: A в начале, B по оси X.
        placed[0] = Vec2(0.0, 0.0)
        placed[1] = Vec2(spec.sides[0], 0.0)

        for (i in 2 until n) {
            val candidate = placeVertex(i, n, placed, dist)
                ?: return ContourResult.NeedsMoreMeasurements(
                    required = requiredDiagonalsFor(i, n, dist),
                    reason = "Для вершины ${vertexName(i)} не хватает промера"
                )
            placed[i] = candidate
        }

        val vertices = placed.map { it!! }
        val residuals = buildResiduals(spec, vertices)
        val selfIntersecting = isSelfIntersecting(vertices)
        val angles = interiorAngles(vertices)
        val nonRight = angles.withIndex()
            .filter { abs(it.value - 90.0) > NON_RIGHT_THRESHOLD_DEG }
            .associate { it.index to (it.value - 90.0) }

        return ContourResult.Built(
            vertices = vertices,
            interiorAnglesDeg = angles,
            areaCm2 = polygonArea(vertices),
            perimeterCm = spec.sides.sum(),
            residuals = residuals,
            selfIntersecting = selfIntersecting,
            maxResidualCm = residuals.maxOfOrNull { abs(it.deltaCm) } ?: 0.0,
            nonRightAngles = nonRight
        )
    }

    /**
     * Размещает вершину [i] как пересечение двух окружностей: от предыдущей вершины
     * (длина стороны) и от ранее размещённой вершины (длина диагонали).
     * Для последней вершины вторая окружность — замыкающая сторона от вершины A.
     */
    private fun placeVertex(
        i: Int,
        n: Int,
        placed: Array<Vec2?>,
        dist: DistanceIndex
    ): Vec2? {
        val isLast = i == n - 1

        val anchorA = i - 1
        val radiusA = dist.between(anchorA, i) ?: return null
        val pointA = placed[anchorA] ?: return null

        // Вторая опора: для последней вершины — замыкающая сторона, иначе диагональ.
        val anchorB: Int
        val radiusB: Double
        if (isLast) {
            anchorB = 0
            radiusB = dist.between(0, i) ?: return null
        } else {
            val diag = dist.diagonalTo(i, before = i - 1)
                ?: dist.anyDiagonalTo(i, exclude = i - 1)
                ?: return null
            anchorB = diag.first
            radiusB = diag.second
        }
        val pointB = placed[anchorB] ?: return null

        val candidates = circleIntersect(pointA, radiusA, pointB, radiusB)
        if (candidates.isEmpty()) {
            return null
        }
        if (candidates.size == 1) return candidates[0]

        // Зеркальная неоднозначность двух окружностей: правильный вариант тот,
        // при котором новые рёбра не пересекают уже построенную часть контура.
        val existingEdges = (0 until i - 1).map { k -> placed[k]!! to placed[k + 1]!! }

        fun edgesFor(cand: Vec2): List<Pair<Vec2, Vec2>> = buildList {
            add(placed[i - 1]!! to cand)
            if (isLast) add(cand to placed[0]!!)
        }

        fun selfCrosses(cand: Vec2): Boolean =
            edgesFor(cand).any { (p, q) ->
                existingEdges.any { (r, s) -> segmentsIntersect(p, q, r, s) }
            }

        val clean = candidates.firstOrNull { !selfCrosses(it) }
        return clean ?: candidates[0]
    }

    private fun requiredDiagonalsFor(
        i: Int,
        n: Int,
        dist: DistanceIndex
    ): List<Pair<Int, Int>> {
        if (i == n - 1) return emptyList()
        val needed = mutableListOf<Pair<Int, Int>>()
        for (j in 0 until i - 1) {
            if (dist.between(j, i) == null) needed += (j to i)
        }
        if (needed.isEmpty()) needed += (0 to i)
        return needed
    }

    private fun buildResiduals(spec: ContourSpec, vertices: List<Vec2>): List<Residual> {
        val n = vertices.size
        val out = mutableListOf<Residual>()
        for (i in 0 until n) {
            val j = (i + 1) % n
            out += Residual(
                kind = MeasureKind.SIDE,
                fromVertex = i,
                toVertex = j,
                measuredCm = spec.sides[i],
                computedCm = vertices[i].dist(vertices[j])
            )
        }
        for (d in spec.diagonals) {
            if (d.from !in 0 until n || d.to !in 0 until n) continue
            out += Residual(
                kind = MeasureKind.DIAGONAL,
                fromVertex = d.from,
                toVertex = d.to,
                measuredCm = d.lengthCm,
                computedCm = vertices[d.from].dist(vertices[d.to])
            )
        }
        return out
    }

    /** Площадь по формуле шнурков (shoelace), см². */
    fun polygonArea(v: List<Vec2>): Double {
        if (v.size < 3) return 0.0
        var acc = 0.0
        for (i in v.indices) {
            val a = v[i]
            val b = v[(i + 1) % v.size]
            acc += a.x * b.y - b.x * a.y
        }
        return abs(acc) / 2.0
    }

    /** Внутренние углы в градусах для каждой вершины. */
    fun interiorAngles(v: List<Vec2>): List<Double> {
        val n = v.size
        return (0 until n).map { i ->
            val prev = v[(i - 1 + n) % n]
            val cur = v[i]
            val next = v[(i + 1) % n]
            val u = (prev - cur).normalized()
            val w = (next - cur).normalized()
            var ang = Math.toDegrees(atan2(u.cross(w), u.dot(w)))
            if (ang < 0) ang += 360.0
            // Угол между векторами к соседям — это внутренний угол для обхода по контуру.
            ang
        }
    }

    /** Проверка самопересечения несмежных рёбер. */
    fun isSelfIntersecting(v: List<Vec2>): Boolean {
        val n = v.size
        if (n < 4) return false
        for (i in 0 until n) {
            val a1 = v[i]
            val a2 = v[(i + 1) % n]
            for (j in i + 1 until n) {
                // Пропускаем смежные рёбра.
                if (j == i || (j + 1) % n == i || (i + 1) % n == j) continue
                val b1 = v[j]
                val b2 = v[(j + 1) % n]
                if (segmentsIntersect(a1, a2, b1, b2)) return true
            }
        }
        return false
    }

    fun segmentsIntersect(p1: Vec2, p2: Vec2, p3: Vec2, p4: Vec2): Boolean {
        val d1 = (p2 - p1).cross(p3 - p1)
        val d2 = (p2 - p1).cross(p4 - p1)
        val d3 = (p4 - p3).cross(p1 - p3)
        val d4 = (p4 - p3).cross(p2 - p3)
        return ((d1 > Vec2.EPS && d2 < -Vec2.EPS) || (d1 < -Vec2.EPS && d2 > Vec2.EPS)) &&
            ((d3 > Vec2.EPS && d4 < -Vec2.EPS) || (d3 < -Vec2.EPS && d4 > Vec2.EPS))
    }

    /**
     * Пересечение двух окружностей. Возвращает 0, 1 или 2 точки.
     */
    fun circleIntersect(a: Vec2, ra: Double, b: Vec2, rb: Double): List<Vec2> {
        val d = a.dist(b)
        if (d < Vec2.EPS) return emptyList()
        if (d > ra + rb + 1e-7) return emptyList()
        if (d < abs(ra - rb) - 1e-7) return emptyList()

        val x = (d * d + ra * ra - rb * rb) / (2 * d)
        val hSq = ra * ra - x * x
        val h = if (hSq <= 0.0) 0.0 else sqrt(hSq)

        val ex = (b - a).normalized()
        val base = a + ex * x
        val perp = Vec2(-ex.y, ex.x)

        return if (h < 1e-7) listOf(base) else listOf(base + perp * h, base - perp * h)
    }
}

/** Индекс известных расстояний между вершинами: стороны и диагонали. */
internal class DistanceIndex(private val spec: ContourSpec) {
    private val n = spec.sides.size

    /** Длина промера между вершинами (сторона или диагональ), если известна. */
    fun between(i: Int, j: Int): Double? {
        if (i == j) return 0.0
        val lo = min(i, j)
        val hi = max(i, j)
        // Замыкающая сторона многоугольника: sides[n-1] соединяет V[n-1] и V[0].
        if (lo == 0 && hi == n - 1) return spec.sides[n - 1]
        // Обычная сторона многоугольника.
        if (hi - lo == 1) return spec.sides[lo]
        return spec.diagonals.firstOrNull { it.from == lo && it.to == hi }?.lengthCm
    }

    /** Диагональ, ведущая в вершину [i] из любой более ранней вершины, кроме [exclude]. */
    fun diagonalTo(i: Int, before: Int): Pair<Int, Double>? =
        spec.diagonals
            .filter { it.to == i && it.from == before }
            .firstOrNull()
            ?.let { it.from to it.lengthCm }

    fun anyDiagonalTo(i: Int, exclude: Int): Pair<Int, Double>? =
        spec.diagonals
            .filter { it.to == i && it.from != exclude }
            .minByOrNull { it.from }
            ?.let { it.from to it.lengthCm }
}
