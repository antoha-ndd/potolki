package ru.potolki.draw.ui

import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.geometry.DrawingEdits
import ru.potolki.draw.geometry.SketchGeometry
import ru.potolki.draw.geometry.SketchResult
import ru.potolki.draw.geometry.fmt

internal data class DrawingMeasurements(
    val contour: DrawingContour?,
    val solved: SketchResult?,
    val cutoutsValid: Boolean,
    val areaCm2: Double?,
    val perimeterCm: Double,
) {
    val conflict: Boolean
        get() = solved != null && (solved.maxResidualCm > SketchGeometry.TOLERANCE_CM ||
            solved.maxResidualDeg > SketchGeometry.TOLERANCE_DEG)

    val ready: Boolean
        get() = solved != null && solved.problem == null && !solved.selfIntersecting &&
            (contour?.fixedGeometry == true || solved.remainingDegreesOfFreedom == 0) &&
            !conflict && cutoutsValid

    val unconfirmedSideIndices: List<Int>
        get() = contour?.let { base ->
            base.vertices.indices.filter { it !in base.curvedEdges && (it !in base.measuredSides || it in base.unconfirmedSides) }
        }.orEmpty()

    private val confirmedSolution: SketchResult? by lazy {
        contour?.takeIf { it.closed && it.vertices.size >= 3 }?.let { base ->
            SketchGeometry.solve(base.vertices, base.measuredSides.filterKeys { it !in base.unconfirmedSides },
                base.diagonals + curveShapeConstraints(base),
                base.measuredAngles.filterKeys { base.isCorner(it) && it !in base.unconfirmedAngles })
        }
    }

    val confirmedReady: Boolean
        get() = solved != null && solved.problem == null && !solved.selfIntersecting &&
            !conflict && cutoutsValid && unconfirmedSideIndices.isEmpty() && confirmedSolution?.let {
            it.problem == null && !it.selfIntersecting && it.remainingDegreesOfFreedom == 0 &&
                it.maxResidualCm <= SketchGeometry.TOLERANCE_CM && it.maxResidualDeg <= SketchGeometry.TOLERANCE_DEG
        } == true

    val readyLabel: String? get() = if (confirmedReady) "Чертёж готов" else null

    val suggestion: MeasureSelection?
        get() {
            val base = contour ?: return null
            if (confirmedReady || solved == null || solved.problem != null || solved.selfIntersecting ||
                conflict || !cutoutsValid || base.curvedEdges.isNotEmpty()
            ) return null
            return missingMeasurements(base, MeasureMode.Side).firstOrNull()
                ?: missingMeasurements(base, MeasureMode.Diagonal).firstOrNull()
                ?: missingMeasurements(base, MeasureMode.Angle).firstOrNull()
        }

    val areaLabel: String?
        get() = if (confirmedReady) areaCm2?.let { "${fmt(it / 10_000.0)} м²" } else null

    val perimeterLabel: String?
        get() = if (confirmedReady) "${fmt(perimeterCm / 100.0)} м" else null

    val statusLabel: String
        get() = when {
            conflict -> "Промеры не сходятся"
            solved == null -> "Черновик"
            solved.problem != null || solved.selfIntersecting -> "Проверьте контур"
            !cutoutsValid -> "Проверьте вырезы"
            unconfirmedSideIndices.isNotEmpty() -> contour?.let { base ->
                val side = MeasureSelection(MeasureMode.Side, unconfirmedSideIndices.first())
                "Укажите размер стороны ${side.targetLabel(base.vertices.size, base.constructionVertexNames)}"
            } ?: "Укажите размеры сторон"
            confirmedSolution?.remainingDegreesOfFreedom?.let { it > 0 } == true -> "Добавьте диагональ или угол"
            else -> "Не хватает промеров"
        }
}

internal fun drawingMeasurements(base: DrawingContour?, contours: List<DrawingContour>): DrawingMeasurements {
    val solved = base?.takeIf { it.closed && it.vertices.size >= 3 }?.let {
        SketchGeometry.solve(it.vertices, it.measuredSides.filterKeys { index -> index !in it.unconfirmedSides },
            it.diagonals, it.measuredAngles.filterKeys { index -> it.isCorner(index) && index !in it.unconfirmedAngles })
    }
    val contour = if (base != null && solved != null) base.copy(vertices = solved.vertices) else base
    val holes = contours.filter { it.isCutout }
    val cutoutsValid = holes.isEmpty() || runCatching {
        DrawingEdits.validateCutouts(contour?.vertices.orEmpty(), holes.map { it.vertices })
    }.isSuccess
    return DrawingMeasurements(
        contour = contour,
        solved = solved,
        cutoutsValid = cutoutsValid,
        areaCm2 = contour?.let { (it.areaCm2 - holes.sumOf { hole -> hole.areaCm2 }).coerceAtLeast(0.0) },
        perimeterCm = (contour?.perimeterCm ?: 0.0) + holes.sumOf { it.perimeterCm },
    )
}

internal class OrderMeasurements(ceilings: List<DrawingDocument>, private val requireConfirmed: Boolean = false) {
    private val byCeiling = ceilings.associate { ceiling ->
        ceiling.id to lazy(LazyThreadSafetyMode.NONE) { drawingMeasurements(ceiling.base, ceiling.contours) }
    }

    operator fun get(ceiling: DrawingDocument): DrawingMeasurements = byCeiling.getValue(ceiling.id).value

    private val readyAreas by lazy(LazyThreadSafetyMode.NONE) {
        ceilings.mapNotNull { ceiling ->
            this[ceiling].takeIf { if (requireConfirmed) it.confirmedReady else it.ready }?.areaCm2
        }
    }

    val areaM2: Double?
        get() = readyAreas.takeIf { it.isNotEmpty() }?.sum()?.div(10_000.0)

    val allReady: Boolean get() = readyAreas.size == byCeiling.size

    val areaLabel: String
        get() {
            val area = areaM2 ?: return "Черновик"
            val label = "${fmt(area)} м²"
            return if (allReady) label else "Готовые · $label"
        }
}

internal fun nextUnmeasured(contour: DrawingContour, current: MeasureSelection): MeasureSelection? {
    if (current.mode == MeasureMode.Diagonal) return null
    val missing = missingMeasurements(contour, current.mode)
    return missing.firstOrNull {
        it.index > current.index || (it.index == current.index && it.other > current.other)
    } ?: missing.firstOrNull()
}

private fun missingMeasurements(contour: DrawingContour, mode: MeasureMode): List<MeasureSelection> =
    when (mode) {
        MeasureMode.Side -> contour.vertices.indices.filter { it !in contour.curvedEdges && (it !in contour.measuredSides || it in contour.unconfirmedSides) }
            .map { MeasureSelection(mode, it) }
        MeasureMode.Diagonal -> {
            val measured = contour.diagonals.map { minOf(it.from, it.to) to maxOf(it.from, it.to) }.toSet()
            diagonalPairs(contour.vertices.size).filterNot { it in measured }
                .map { (from, to) -> MeasureSelection(mode, from, to) }
        }
        MeasureMode.Angle, MeasureMode.Steps -> contour.vertices.indices.filter { contour.isCorner(it) && (it !in contour.measuredAngles || it in contour.unconfirmedAngles) }
            .map { MeasureSelection(mode, it) }
    }
