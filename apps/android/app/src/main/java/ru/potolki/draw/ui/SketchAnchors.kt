package ru.potolki.draw.ui

import androidx.compose.ui.geometry.Offset
import ru.potolki.draw.geometry.Vec2

/** The original, stable contour to which an in-progress form is attached. */
internal data class SketchAnchors(
    val vertices: List<Vec2>,
    val vertexNames: Map<Int, String> = emptyMap(),
    val walls: Set<Int> = emptySet(),
    val selectedVertex: Int? = null,
    val otherVertex: Int? = null,
    val selectedWall: Int? = null,
) {
    fun hit(project: (Vec2) -> Offset, touch: Offset, density: Float): SketchHit =
        drawingGeometryHit(vertices.map(project), true, touch, density, vertexNames.keys,
            vertices.indices.filterNot { it in walls }.toSet(), emptyList())
}

internal fun formCanvasHint(kind: FormKind, selectEnd: Boolean): String = when (kind.anchor) {
    FormAnchor.Wall -> "Коснитесь нужной стены на чертеже"
    FormAnchor.Corner -> when {
        kind != FormKind.Level -> "Коснитесь нужного угла на чертеже"
        selectEnd -> "Коснитесь конечной вершины на чертеже"
        else -> "Коснитесь начальной вершины на чертеже"
    }
    FormAnchor.Centre -> "Коснитесь чертежа, чтобы задать центр"
    FormAnchor.Source -> "Коснитесь чертежа, чтобы поставить вершину A второго потолка"
}
