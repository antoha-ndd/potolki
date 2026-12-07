package ru.potolki.draw.production

import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind
import ru.potolki.draw.geometry.*
import kotlin.math.*

data class Fabric(
    val id: String,
    val article: String,
    val finish: String,
    val rollWidthCm: Double,
    val stretchedWidthCm: Double,
    val shrinkAlongPercent: Double,
    val shrinkAcrossPercent: Double,
) {
    val valid: Boolean get() = article.isNotBlank() && finish.isNotBlank() &&
        rollWidthCm.isFinite() && rollWidthCm > 0 && stretchedWidthCm.isFinite() && stretchedWidthCm > 0 &&
        shrinkAlongPercent >= 0 && shrinkAlongPercent < 100 && shrinkAcrossPercent >= 0 && shrinkAcrossPercent < 100
}

data class CeilingProfile(
    val id: String,
    val name: String,
    val minimumDropCm: Double,
    val minimumGapCm: Double? = null,
    val maximumGapCm: Double? = null,
) {
    val valid: Boolean get() = name.isNotBlank() && minimumDropCm.isFinite() && minimumDropCm >= 0 &&
        if (minimumGapCm == null || maximumGapCm == null) minimumGapCm == null && maximumGapCm == null
        else minimumGapCm.isFinite() && maximumGapCm.isFinite() && minimumGapCm >= 0 && maximumGapCm >= minimumGapCm
}

/** Offsets are measured across the roll, from the lowest projection of the room outline. */
data class ManualSeams(val directionDeg: Double, val offsetsCm: List<Double>)

/** Catalogue values are copied at selection time so catalogue edits do not change saved drawings. */
data class CutSpec(
    val fabric: Fabric? = null,
    val profile: CeilingProfile? = null,
    val alongAllowanceCm: Double = 0.0,
    val acrossAllowanceCm: Double = 0.0,
    val dropCm: Double? = null,
    val gapCm: Double? = null,
    val manual: ManualSeams? = null,
    val materials: List<MaterialAssignment> = emptyList(),
    val clearedMaterials: Set<String> = emptySet(),
)

internal data class CutStrip(val widthCm: Double, val lengthCm: Double)

internal data class CutPlan(
    val fabric: Fabric,
    val directionDeg: Double,
    val acrossSpanCm: Double,
    val offsetsCm: List<Double>,
    val strips: List<CutStrip>,
    val seams: List<SeamSegment>,
) {
    val rollLengthCm: Double get() = strips.sumOf { it.lengthCm }
    val rollAreaCm2: Double get() = rollLengthCm * fabric.rollWidthCm
}

internal enum class CutProblem { Fabric, Geometry, Allowance, Offset, RollWidth, SeamZone }
internal data class CutResult(val plan: CutPlan? = null, val problem: CutProblem? = null, val objectId: String? = null)

private const val EPS = 1e-6
private const val MAX_STRIPS = 256
private val forbiddenSeamKinds = setOf(DrawingObjectKind.LIGHT_LINE, DrawingObjectKind.TRACK, DrawingObjectKind.CONTOUR_LIGHT)
private val planOrder = compareBy<CutPlan> { it.strips.size }.thenBy { it.rollAreaCm2 }.thenBy { it.rollLengthCm }

internal fun recommendCut(
    vertices: List<Vec2>, holes: List<List<Vec2>>, spec: CutSpec, fabrics: List<Fabric>,
    objects: List<DrawingObject> = emptyList(),
): CutPlan? = fabrics.asSequence().mapNotNull { fabric ->
    calculateCut(vertices, holes, spec.copy(fabric = fabric, manual = null), objects).plan
}.minWithOrNull(planOrder)

/** Fits roll blanks to the given assembled contour. Openings clip weld lines but do not reduce the blank. */
internal fun calculateCut(
    vertices: List<Vec2>, holes: List<List<Vec2>>, spec: CutSpec, objects: List<DrawingObject> = emptyList(),
): CutResult {
    val fabric = spec.fabric?.takeIf { it.valid } ?: return CutResult(problem = CutProblem.Fabric)
    if (vertices.size < 3 || vertices.any { !it.x.isFinite() || !it.y.isFinite() }) return CutResult(problem = CutProblem.Geometry)
    val contour = SketchGeometry.solve(vertices)
    if (contour.problem != null || contour.selfIntersecting || !contour.areaCm2.isFinite() ||
        holes.isNotEmpty() && runCatching { DrawingEdits.validateCutouts(vertices, holes) }.isFailure
    ) return CutResult(problem = CutProblem.Geometry)
    if (!spec.alongAllowanceCm.isFinite() || spec.alongAllowanceCm < 0 ||
        !spec.acrossAllowanceCm.isFinite() || spec.acrossAllowanceCm < 0
    ) return CutResult(problem = CutProblem.Allowance)
    val acrossScale = 1 - fabric.shrinkAcrossPercent / 100
    val maxSpan = min(fabric.stretchedWidthCm, (fabric.rollWidthCm - 2 * spec.acrossAllowanceCm) / acrossScale)
    if (maxSpan <= EPS) return CutResult(problem = CutProblem.RollWidth)

    val zones = objects.filter { it.kind in forbiddenSeamKinds }
    val manual = spec.manual
    if (manual != null) {
        if (!manual.directionDeg.isFinite() || manual.offsetsCm.size >= MAX_STRIPS) return CutResult(problem = CutProblem.Offset)
        val frame = CutFrame(vertices, direction(manual.directionDeg))
        return frame.evaluate(holes, zones, spec, fabric, maxSpan, manual.offsetsCm)
    }

    val angles = buildList {
        addAll(objects.filter { it.kind == DrawingObjectKind.WINDOW }.map { it.rotationDeg }.filter { it.isFinite() })
        add(0.0)
        add(90.0)
        vertices.forEachIndexed { index, point ->
            val edge = vertices[(index + 1) % vertices.size] - point
            if (edge.length() > EPS) add(Math.toDegrees(atan2(edge.y, edge.x)))
        }
    }.map(::direction).distinctBy { (it * 1000).roundToInt() }

    var best: CutPlan? = null
    var obstruction: CutResult? = null
    for (angle in angles) {
        val frame = CutFrame(vertices, angle)
        val count = ceil((frame.span - EPS).coerceAtLeast(EPS) / maxSpan).toInt().coerceAtLeast(1)
        if (count > MAX_STRIPS || count > (best?.strips?.size ?: MAX_STRIPS)) continue
        for (offsets in frame.automaticOffsets(count, maxSpan, zones)) {
            val candidate = frame.evaluate(holes, zones, spec, fabric, maxSpan, offsets)
            val plan = candidate.plan
            if (plan != null && (best == null || planOrder.compare(plan, best) < 0)) best = plan
            if (candidate.problem == CutProblem.SeamZone) obstruction = candidate
        }
    }
    return best?.let { CutResult(plan = it) } ?: obstruction ?: CutResult(problem = CutProblem.RollWidth)
}

private fun direction(degrees: Double): Double = ((degrees % 180) + 180) % 180

private class CutFrame(vertices: List<Vec2>, private val angle: Double) {
    private val origin = vertices.first()
    private val radians = Math.toRadians(angle)
    private val xAxis = Vec2(cos(radians), sin(radians))
    private val yAxis = Vec2(-xAxis.y, xAxis.x)
    private val polygon = vertices.map(::project)
    private val start = polygon.minOf { it.y }
    private val end = polygon.maxOf { it.y }
    val span = end - start

    private fun project(point: Vec2): Vec2 {
        val relative = point - origin
        return Vec2(relative.dot(xAxis), relative.dot(yAxis))
    }

    private fun restore(point: Vec2) = origin + xAxis * point.x + yAxis * point.y

    fun automaticOffsets(count: Int, maximum: Double, zones: List<DrawingObject>): List<List<Double>> {
        if (count <= 1) return listOf(emptyList())
        val equal = (1 until count).map { span * it / count }
        val spread = (maximum - span / count).coerceAtLeast(0.0)
        val offsets = mutableListOf(equal)
        if (spread > EPS) {
            offsets += equal.map { it + spread }
            offsets += equal.map { it - spread }
        }
        if (zones.isNotEmpty()) {
            val limits = zones.map { zone ->
                val projected = zone.outlineVertices().map(::project)
                (projected.minOf { it.y } - start)..(projected.maxOf { it.y } - start)
            }
            for (shift in listOf(-1, 1)) {
                offsets += equal.map { offset ->
                    val touched = limits.firstOrNull { offset in it }
                    when {
                        touched == null -> offset
                        shift < 0 -> touched.start - 2 * EPS
                        else -> touched.endInclusive + 2 * EPS
                    }
                }
            }
            val packed = mutableListOf<Double>()
            var previous = 0.0
            val rightToLeft = limits.sortedByDescending { it.endInclusive }
            while (span - previous > maximum + EPS && packed.size < MAX_STRIPS - 1) {
                var next = previous + maximum
                rightToLeft.forEach { if (next in it) next = it.start - 2 * EPS }
                if (next <= previous + EPS) break
                packed += next
                previous = next
            }
            if (span - previous <= maximum + EPS) offsets += packed
        }
        return offsets.distinct()
    }

    fun evaluate(
        holes: List<List<Vec2>>, zones: List<DrawingObject>, spec: CutSpec, fabric: Fabric,
        maxSpan: Double, offsets: List<Double>,
    ): CutResult {
        if (!span.isFinite() || span <= EPS) return CutResult(problem = CutProblem.Geometry)
        if (offsets.any { !it.isFinite() || it <= EPS || it >= span - EPS }) return CutResult(problem = CutProblem.Offset)
        val boundaries = listOf(0.0) + offsets.sorted() + span
        val widths = boundaries.zipWithNext { a, b -> b - a }
        if (widths.any { it <= EPS }) return CutResult(problem = CutProblem.Offset)
        if (widths.any { it > maxSpan + EPS }) return CutResult(problem = CutProblem.RollWidth)
        val strips = boundaries.zipWithNext { low, high ->
            val extent = xExtent(polygon, low + start, high + start) ?: return CutResult(problem = CutProblem.Offset)
            CutStrip(
                (high - low) * (1 - fabric.shrinkAcrossPercent / 100) + 2 * spec.acrossAllowanceCm,
                (extent.endInclusive - extent.start) * (1 - fabric.shrinkAlongPercent / 100) + 2 * spec.alongAllowanceCm,
            )
        }
        if (strips.any { !it.lengthCm.isFinite() || it.lengthCm <= EPS } ||
            !(strips.sumOf { it.lengthCm } * fabric.rollWidthCm).isFinite()
        ) return CutResult(problem = CutProblem.Geometry)

        val sorted = offsets.sorted()
        val intervals = if (sorted.isEmpty()) emptyList() else {
            val center = (end + start) / 2
            val preview = SeamGeometry.preview(
                polygon,
                SeamSettings(reference = SeamReference.Axis.X, offsetsCm = sorted.map { it + start - center }),
                holes.map { it.map(::project) },
            ) ?: return CutResult(problem = CutProblem.Geometry)
            if (preview.offsets.any { it.segments.isEmpty() }) return CutResult(problem = CutProblem.Offset)
            // SeamGeometry returns the projected polygon's coordinates, with its bounding midpoint
            // used only internally to interpret the offsets.
            preview.segments
        }
        val blocked = zones.firstOrNull { item ->
            val footprint = item.outlineVertices().map(::project)
            intervals.any { seam ->
                val at = xExtent(footprint, seam.start.y, seam.start.y)
                at != null && at.start <= max(seam.start.x, seam.end.x) + EPS &&
                    at.endInclusive >= min(seam.start.x, seam.end.x) - EPS
            }
        }
        if (blocked != null) return CutResult(problem = CutProblem.SeamZone, objectId = blocked.id)
        return CutResult(plan = CutPlan(
            fabric, angle, span, sorted, strips,
            intervals.map { SeamSegment(restore(it.start), restore(it.end)) },
        ))
    }
}

/** Extrema of a polygon intersected with a horizontal band, including edge crossings. */
private fun xExtent(polygon: List<Vec2>, low: Double, high: Double): ClosedFloatingPointRange<Double>? {
    var left = Double.POSITIVE_INFINITY
    var right = Double.NEGATIVE_INFINITY
    fun include(x: Double) {
        left = minOf(left, x)
        right = maxOf(right, x)
    }
    for ((index, point) in polygon.withIndex()) {
        if (point.y >= low - EPS && point.y <= high + EPS) include(point.x)
        val next = polygon[(index + 1) % polygon.size]
        for (limit in listOf(low, high)) {
            if ((point.y < limit && next.y > limit) || (next.y < limit && point.y > limit)) {
                include(point.x + (next.x - point.x) * ((limit - point.y) / (next.y - point.y)))
            }
        }
    }
    return if (left.isFinite() && right.isFinite()) left..right else null
}
