package ru.potolki.draw.document

/**
 * One row of the drawings table on the order screen: the numbers that matter for work.
 * Area and perimeter are null while the contour is not a closed polygon, so the table
 * shows a dash instead of a misleading zero.
 */
data class DrawingSummary(
    val name: String,
    val areaM2: Double?,
    val perimeterM: Double?,
    val vertexCount: Int,
    val measurementCount: Int,
)

/** Summary of a ceiling drawing, computed from the same model that feeds the editor and PDF. */
fun drawingSummary(document: DrawingDocument): DrawingSummary {
    val base = document.base
    val measurable = base != null && base.closed && base.vertices.size >= 3
    return DrawingSummary(
        name = document.title,
        areaM2 = if (measurable) document.netAreaCm2 / 10_000.0 else null,
        perimeterM = if (measurable) document.netPerimeterCm / 100.0 else null,
        vertexCount = base?.vertices?.size ?: 0,
        measurementCount = base?.let {
            it.measuredSides.size + it.diagonals.size + it.measuredAngles.size
        } ?: 0,
    )
}
