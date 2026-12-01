package ru.potolki.draw.ui

import ru.potolki.draw.geometry.AngleResidual
import ru.potolki.draw.geometry.MeasureKind
import ru.potolki.draw.geometry.Residual
import ru.potolki.draw.geometry.SketchGeometry
import ru.potolki.draw.geometry.fmt
import kotlin.math.abs

internal data class MeasurementIssue(val target: MeasureSelection, val delta: Double) {
    fun label(count: Int): String {
        val sign = if (delta < 0) "−" else "+"
        val unit = if (target.mode == MeasureMode.Angle) "°" else " см"
        return "${target.mode.title} ${target.targetLabel(count)} · $sign${fmt(abs(delta))}$unit"
    }
}

internal fun largestMeasurementIssue(
    lengths: List<Residual>,
    angles: List<AngleResidual>,
): MeasurementIssue? {
    val length = lengths.maxByOrNull { abs(it.deltaCm) }
        ?.takeIf { abs(it.deltaCm) > SketchGeometry.TOLERANCE_CM }
    val angle = angles.maxByOrNull { abs(it.deltaDeg) }
        ?.takeIf { abs(it.deltaDeg) > SketchGeometry.TOLERANCE_DEG }
    if (angle != null && (length == null ||
            abs(angle.deltaDeg) / SketchGeometry.TOLERANCE_DEG > abs(length.deltaCm) / SketchGeometry.TOLERANCE_CM)
    ) return MeasurementIssue(MeasureSelection(MeasureMode.Angle, angle.vertex), angle.deltaDeg)
    if (length == null) return null
    val target = when (length.kind) {
        MeasureKind.SIDE -> MeasureSelection(MeasureMode.Side, length.fromVertex)
        MeasureKind.DIAGONAL -> MeasureSelection(
            MeasureMode.Diagonal, minOf(length.fromVertex, length.toVertex), maxOf(length.fromVertex, length.toVertex),
        )
    }
    return MeasurementIssue(target, length.deltaCm)
}
