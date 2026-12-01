package ru.potolki.draw.geometry

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class AngleResidual(val vertex: Int, val measuredDeg: Double, val computedDeg: Double) {
    val deltaDeg: Double get() = computedDeg - measuredDeg
}

data class SketchResult(
    val vertices: List<Vec2>,
    val interiorAnglesDeg: List<Double>,
    val areaCm2: Double,
    val perimeterCm: Double,
    val residuals: List<Residual>,
    val angleResiduals: List<AngleResidual>,
    val selfIntersecting: Boolean,
    /** Local freedom remaining after the measured constraints, excluding rigid motion. */
    val remainingDegreesOfFreedom: Int,
    /** Invalid sketch or input. Inconsistent measurements are represented by their residuals. */
    val problem: String? = null
) {
    val maxResidualCm: Double get() = residuals.maxOfOrNull { abs(it.deltaCm) } ?: 0.0
    val maxResidualDeg: Double get() = angleResiduals.maxOfOrNull { abs(it.deltaDeg) } ?: 0.0
}

object SketchGeometry {
    const val TOLERANCE_CM = ContourSolver.TOLERANCE_CM
    const val TOLERANCE_DEG = 1.0

    private const val RAD_TO_DEG = 180.0 / PI
    private const val GEOMETRY_EPS = 1e-9

    /** Interior angles of an ordered, simple closed polygon in either winding. */
    fun interiorAnglesDeg(vertices: List<Vec2>): List<Double> {
        if (vertices.size < 3) return emptyList()
        val local = vertices.map { it - vertices.first() }
        val area = twiceSignedArea(local)
        if (!area.isFinite() || area == 0.0) return emptyList()
        val winding = if (area > 0.0) 1.0 else -1.0
        return local.indices.map { interiorAngle(local, it, winding) * RAD_TO_DEG }
    }

    /**
     * Fits an ordered closed sketch using any subset of side, diagonal and interior-angle
     * measurements. Side i joins vertex i to its successor, including the closing side.
     * The first point and first side's direction define the coordinate frame. The sketch
     * supplies an initial scale estimate, winding and a weak prior for unconstrained shape.
     */
    fun solve(
        sketch: List<Vec2>,
        sides: Map<Int, Double> = emptyMap(),
        diagonals: List<Diagonal> = emptyList(),
        angles: Map<Int, Double> = emptyMap()
    ): SketchResult {
        val n = sketch.size
        val variables = max(0, 2 * n - 3)
        fun invalid(reason: String, crossing: Boolean = false) = SketchResult(
            sketch, emptyList(), 0.0, 0.0, emptyList(), emptyList(), crossing, variables, reason
        )
        if (n < 3) return invalid("Добавьте не менее трёх вершин")
        if (sketch.any { !it.x.isFinite() || !it.y.isFinite() }) {
            return invalid("Координаты вершин должны быть конечными числами")
        }
        if (sides.any { (i, length) -> i !in sketch.indices || !validLength(length) } ||
            diagonals.any {
                it.from !in sketch.indices || it.to !in sketch.indices ||
                    it.from == it.to || (it.from + 1) % n == it.to || (it.to + 1) % n == it.from ||
                    !validLength(it.lengthCm)
            }
        ) return invalid("Проверьте длины и вершины сторон и диагоналей")
        if (angles.any { (i, angle) -> i !in sketch.indices || !(angle > 0.0 && angle < 360.0) }) {
            return invalid("Внутренний угол должен быть больше 0° и меньше 360°")
        }

        val distances = sides.toSortedMap().map { (i, length) ->
            Distance(MeasureKind.SIDE, i, (i + 1) % n, length)
        } + diagonals.map { Distance(MeasureKind.DIAGONAL, it.from, it.to, it.lengthCm) }
        val edgeLengths = sketch.indices.map { sketch[it].dist(sketch[(it + 1) % n]) }
        val sketchUnit = median(edgeLengths)
        if (!validLength(sketchUnit) || edgeLengths.any { !it.isFinite() || it / sketchUnit <= GEOMETRY_EPS }) {
            return invalid("Соседние вершины контура совпадают")
        }
        val origin = sketch[0]
        val axis = (sketch[1] - origin) * (1.0 / edgeLengths[0])
        val local = sketch.map { point ->
            val offset = (point - origin) * (1.0 / sketchUnit)
            Vec2(axis.dot(offset), axis.cross(offset))
        }
        if (local.any { !it.x.isFinite() || !it.y.isFinite() }) return invalid("Проверьте координаты вершин")
        if (selfIntersects(local)) return invalid("Рёбра контура пересекаются или касаются", crossing = true)
        val area = twiceSignedArea(local)
        if (abs(area) <= GEOMETRY_EPS) return invalid("Контур должен иметь ненулевую площадь")
        val winding = if (area > 0.0) 1.0 else -1.0

        val unitCm = if (distances.isEmpty()) sketchUnit else median(distances.map {
            it.lengthCm / local[it.from].dist(local[it.to])
        })
        if (!validLength(unitCm) || distances.any { !validLength(it.lengthCm / unitCm) }) {
            return invalid("Размеры выходят за пределы точности расчёта")
        }

        val prior = DoubleArray(variables)
        prior[0] = local[1].x
        for (i in 2 until n) {
            prior[xIndex(i)] = local[i].x
            prior[yIndex(i)] = local[i].y
        }
        val measurements = Measurements(n, winding, unitCm, distances, angles.toSortedMap())
        // During the first pass, protect clear bends inferred from the sketch. An angle
        // supplied at that vertex takes precedence. If the shape still conflicts with
        // the measurements, allow bends to change while retaining a simple polygon.
        val bends = local.indices.map { i ->
            val angle = interiorAngle(local, i, winding) * RAD_TO_DEG
            when {
                i in angles -> 0
                angle < 172.0 -> -1
                angle > 188.0 -> 1
                else -> 0
            }
        }
        var fitted = prior
        if (distances.isNotEmpty() || angles.isNotEmpty()) {
            fitted = fit(prior, prior, measurements, bends)
            if (bends.any { it != 0 } && !measurements.withinTolerance(points(fitted, n))) {
                val alternatives = listOf(fitted, prior).map { fit(it, prior, measurements, emptyList()) }
                fitted = (alternatives + listOf(fitted)).minBy { measurements.cost(it, prior) }
            }
        }

        val normalized = points(fitted, n)
        val vertices = if (distances.isEmpty() && angles.isEmpty()) sketch else normalized.map { p ->
            origin + (axis * p.x + Vec2(-axis.y, axis.x) * p.y) * unitCm
        }
        val calculatedAngles = normalized.indices.map { interiorAngle(normalized, it, winding) * RAD_TO_DEG }
        val residuals = distances.map {
            Residual(it.kind, it.from, it.to, it.lengthCm, normalized[it.from].dist(normalized[it.to]) * unitCm)
        }
        val angleResiduals = angles.toSortedMap().map { (i, angle) -> AngleResidual(i, angle, calculatedAngles[i]) }
        return SketchResult(
            vertices = vertices,
            interiorAnglesDeg = calculatedAngles,
            areaCm2 = abs(twiceSignedArea(normalized)) * 0.5 * unitCm * unitCm,
            perimeterCm = normalized.indices.sumOf { normalized[it].dist(normalized[(it + 1) % n]) } * unitCm,
            residuals = residuals,
            angleResiduals = angleResiduals,
            selfIntersecting = false,
            remainingDegreesOfFreedom = variables - rank(measurements.rows(normalized).map { it.gradient }, variables)
        )
    }

    private data class Distance(val kind: MeasureKind, val from: Int, val to: Int, val lengthCm: Double)
    private data class Row(val residual: Double, val gradient: DoubleArray)

    private class Measurements(
        val n: Int,
        val winding: Double,
        private val unitCm: Double,
        private val distances: List<Distance>,
        private val angles: Map<Int, Double>
    ) {
        private val angleWeight = if (distances.isEmpty()) 1.0 else
            RAD_TO_DEG * (TOLERANCE_CM / TOLERANCE_DEG) / unitCm
        private val variables = 2 * n - 3

        fun rows(vertices: List<Vec2>): List<Row> = buildList {
            for (d in distances) {
                val offset = vertices[d.to] - vertices[d.from]
                val actual = offset.length()
                val direction = offset * (1.0 / max(actual, GEOMETRY_EPS))
                val gradient = DoubleArray(variables)
                addGradient(gradient, d.to, direction)
                addGradient(gradient, d.from, direction * -1.0)
                add(Row(actual - d.lengthCm / unitCm, gradient))
            }
            for ((i, degrees) in angles) {
                val prev = (i + n - 1) % n
                val next = (i + 1) % n
                val u = vertices[prev] - vertices[i]
                val v = vertices[next] - vertices[i]
                val gradPrev = Vec2(-u.y, u.x) * (winding * angleWeight / u.dot(u))
                val gradNext = Vec2(-v.y, v.x) * (-winding * angleWeight / v.dot(v))
                val gradient = DoubleArray(variables)
                addGradient(gradient, prev, gradPrev)
                addGradient(gradient, next, gradNext)
                addGradient(gradient, i, (gradPrev + gradNext) * -1.0)
                add(Row((interiorAngle(vertices, i, winding) - degrees / RAD_TO_DEG) * angleWeight, gradient))
            }
        }

        fun cost(values: DoubleArray, prior: DoubleArray): Double {
            val vertices = points(values, n)
            val distanceCost = distances.sumOf { square(vertices[it.from].dist(vertices[it.to]) - it.lengthCm / unitCm) }
            val angleCost = angles.entries.sumOf { (i, degrees) ->
                square((interiorAngle(vertices, i, winding) - degrees / RAD_TO_DEG) * angleWeight)
            }
            return distanceCost + angleCost + PRIOR_WEIGHT * values.indices.sumOf { square(values[it] - prior[it]) }
        }

        fun withinTolerance(vertices: List<Vec2>): Boolean =
            distances.all { abs(vertices[it.from].dist(vertices[it.to]) * unitCm - it.lengthCm) <= TOLERANCE_CM } &&
                angles.all { (i, degrees) -> abs(interiorAngle(vertices, i, winding) * RAD_TO_DEG - degrees) <= TOLERANCE_DEG }
    }

    private const val PRIOR_WEIGHT = 1e-9

    /** Damped least squares with analytic derivatives and validity checks on every accepted step. */
    private fun fit(
        initial: DoubleArray,
        prior: DoubleArray,
        measurements: Measurements,
        bends: List<Int>
    ): DoubleArray {
        var values = initial
        var cost = measurements.cost(values, prior)
        var damping = 1e-3
        val variables = values.size
        repeat(120) {
            val rows = measurements.rows(points(values, measurements.n))
            val normal = Array(variables) { DoubleArray(variables) }
            val rhs = DoubleArray(variables)
            for ((error, gradient) in rows) {
                for (i in gradient.indices) {
                    if (gradient[i] == 0.0) continue
                    rhs[i] -= gradient[i] * error
                    for (j in 0..i) normal[i][j] += gradient[i] * gradient[j]
                }
            }
            for (i in 0 until variables) {
                val curvature = normal[i][i] + PRIOR_WEIGHT
                normal[i][i] = curvature + damping * max(curvature, 1e-6)
                rhs[i] -= PRIOR_WEIGHT * (values[i] - prior[i])
            }
            val step = solvePositiveDefinite(normal, rhs)
            if (step == null) {
                damping *= 10.0
                return@repeat
            }
            if (step.maxOf { abs(it) } <= 1e-10) return values

            val trial = DoubleArray(variables) { values[it] + step[it] }
            if (validTrial(trial, measurements, bends)) {
                val trialCost = measurements.cost(trial, prior)
                if (trialCost < cost) {
                    values = trial
                    cost = trialCost
                    damping = max(1e-10, damping * 0.3)
                    return@repeat
                }
            }
            damping *= 5.0
            if (damping > 1e12) return values
        }
        return values
    }

    private fun validTrial(values: DoubleArray, measurements: Measurements, bends: List<Int>): Boolean {
        if (values[0] <= GEOMETRY_EPS || values.any { !it.isFinite() }) return false
        val vertices = points(values, measurements.n)
        if (twiceSignedArea(vertices) * measurements.winding <= GEOMETRY_EPS || selfIntersects(vertices)) return false
        return bends.indices.all { i ->
            if (bends[i] == 0) true else {
                val angle = interiorAngle(vertices, i, measurements.winding)
                (angle - PI) * bends[i] >= -GEOMETRY_EPS
            }
        }
    }

    /** Cholesky factorization of the lower triangle, then forward and back substitution. */
    private fun solvePositiveDefinite(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
        for (i in matrix.indices) {
            for (j in 0..i) {
                var entry = matrix[i][j]
                for (k in 0 until j) entry -= matrix[i][k] * matrix[j][k]
                if (i == j) {
                    if (entry <= 0.0 || !entry.isFinite()) return null
                    matrix[i][i] = sqrt(entry)
                } else {
                    matrix[i][j] = entry / matrix[j][j]
                }
            }
        }
        for (i in rhs.indices) {
            for (j in 0 until i) rhs[i] -= matrix[i][j] * rhs[j]
            rhs[i] /= matrix[i][i]
        }
        for (i in rhs.indices.reversed()) {
            for (j in i + 1 until rhs.size) rhs[i] -= matrix[j][i] * rhs[j]
            rhs[i] /= matrix[i][i]
        }
        return rhs
    }

    private fun rank(rows: List<DoubleArray>, columns: Int): Int {
        // Normalize to remove the unit conversion between the distance and angle rows.
        val basis = mutableListOf<DoubleArray>()
        for (gradient in rows) {
            val length = sqrt(gradient.sumOf(::square))
            if (length == 0.0 || !length.isFinite()) continue
            val row = DoubleArray(columns) { gradient[it] / length }
            // Reorthogonalization limits the effect of rounding near dependent constraints.
            repeat(2) {
                for (unit in basis) {
                    var dot = 0.0
                    for (j in 0 until columns) dot += row[j] * unit[j]
                    for (j in 0 until columns) row[j] -= dot * unit[j]
                }
            }
            val norm = sqrt(row.sumOf(::square))
            if (norm > 1e-7) basis.add(DoubleArray(columns) { row[it] / norm })
            if (basis.size == columns) break
        }
        return basis.size
    }

    private fun points(values: DoubleArray, n: Int): List<Vec2> = List(n) { i ->
        when (i) {
            0 -> Vec2(0.0, 0.0)
            1 -> Vec2(values[0], 0.0)
            else -> Vec2(values[xIndex(i)], values[yIndex(i)])
        }
    }

    private fun addGradient(gradient: DoubleArray, vertex: Int, direction: Vec2) {
        if (vertex > 0) gradient[xIndex(vertex)] += direction.x
        if (vertex > 1) gradient[yIndex(vertex)] += direction.y
    }

    private fun xIndex(vertex: Int): Int = max(0, 2 * vertex - 3)
    private fun yIndex(vertex: Int): Int = xIndex(vertex) + 1

    private fun interiorAngle(vertices: List<Vec2>, i: Int, winding: Double): Double {
        val u = vertices[(i + vertices.size - 1) % vertices.size] - vertices[i]
        val v = vertices[(i + 1) % vertices.size] - vertices[i]
        val angle = -winding * atan2(u.cross(v), u.dot(v))
        return if (angle < 0.0) angle + 2.0 * PI else angle
    }

    private fun twiceSignedArea(vertices: List<Vec2>): Double =
        vertices.indices.sumOf { vertices[it].cross(vertices[(it + 1) % vertices.size]) }

    private fun selfIntersects(vertices: List<Vec2>): Boolean {
        val n = vertices.size
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % n]
            val u = b - a
            val v = vertices[(i + 2) % n] - b
            if (u.length() <= GEOMETRY_EPS) return true
            // Adjacent sides may be collinear but must not retrace one another.
            if (abs(u.cross(v)) <= GEOMETRY_EPS * u.length() * v.length() && u.dot(v) < 0.0) return true
            for (j in i + 2 until n) {
                if (i == 0 && j == n - 1) continue
                if (segmentsMeet(a, b, vertices[j], vertices[(j + 1) % n])) return true
            }
        }
        return false
    }

    private fun segmentsMeet(a: Vec2, b: Vec2, c: Vec2, d: Vec2): Boolean {
        fun orientation(p: Vec2, q: Vec2, r: Vec2): Int {
            val edge = q - p
            val cross = edge.cross(r - p)
            val epsilon = GEOMETRY_EPS * edge.length()
            return when {
                cross > epsilon -> 1
                cross < -epsilon -> -1
                else -> 0
            }
        }
        fun inBounds(p: Vec2, q: Vec2, r: Vec2): Boolean =
            r.x >= min(p.x, q.x) - GEOMETRY_EPS && r.x <= max(p.x, q.x) + GEOMETRY_EPS &&
                r.y >= min(p.y, q.y) - GEOMETRY_EPS && r.y <= max(p.y, q.y) + GEOMETRY_EPS

        val abc = orientation(a, b, c)
        val abd = orientation(a, b, d)
        val cda = orientation(c, d, a)
        val cdb = orientation(c, d, b)
        return (abc * abd < 0 && cda * cdb < 0) ||
            (abc == 0 && inBounds(a, b, c)) || (abd == 0 && inBounds(a, b, d)) ||
            (cda == 0 && inBounds(c, d, a)) || (cdb == 0 && inBounds(c, d, b))
    }

    private fun validLength(value: Double): Boolean = value.isFinite() && value > 0.0
    private fun square(value: Double): Double = value * value

    private fun median(values: List<Double>): Double {
        val ordered = values.sorted()
        val middle = ordered.size / 2
        return if (ordered.size % 2 == 0) ordered[middle - 1] * 0.5 + ordered[middle] * 0.5 else ordered[middle]
    }
}
